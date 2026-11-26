package app.fayaz.otgmaster.hfs

import app.fayaz.otgmaster.block.RawBlockDevice
import me.jahnen.libaums.core.fs.FileSystem
import me.jahnen.libaums.core.fs.UsbFile
import java.io.IOException
import java.nio.ByteBuffer
import java.text.Normalizer
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * HFS+ (Mac OS Extended) and HFSX through libfshfs, read-only: what most macOS disk images and
 * older Time Machine disks hold. The shape of [app.fayaz.otgmaster.apfs.ApfsFileSystem]: the
 * native side holds no per-file state, an [HfsFile] is a catalog node ID plus cached attributes,
 * and every libfshfs call is serialised.
 *
 * Capacity and free space come from the volume header (byte 1024: block size, total and free
 * blocks), which libfshfs does not expose.
 */
class HfsFileSystem private constructor(
    private val device: RawBlockDevice,
    private val handle: Long,
    private val header: Header,
) : FileSystem {

    /** Always set: libfshfs has no write support. */
    val readOnlyReason: String = READ_ONLY_REASON

    private val lock = ReentrantLock()

    @Volatile
    var isUnmounted = false
        private set

    /** HFSX ("HX") can be case-sensitive; plain HFS+ never is. */
    val isHfsx: Boolean get() = header.hfsx

    internal fun <T> withNative(body: (Long) -> T): T = lock.withLock {
        if (isUnmounted) throw IOException("HFS+ filesystem is unmounted")
        body(handle)
    }

    internal fun error(what: String, rc: Int = -HfsNative.lastErrno()): Nothing =
        throw IOException("$what: ${errnoName(-rc)}")

    internal fun readOnly(): Nothing = throw IOException("HFS+ volume is read-only: $readOnlyReason")

    /** Folder listings by catalog node ID; the volume is read-only, so they never go stale. */
    private val dirCache = object : LinkedHashMap<Long, Array<HfsNode>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Array<HfsNode>>) = size > 64
    }

    internal fun listDir(id: Long): Array<HfsNode> = withNative { h ->
        dirCache[id] ?: (HfsNative.readDir(h, id) ?: error("HFS+ folder listing failed"))
            .also { dirCache[id] = it }
    }

    /**
     * The entry called [name] among [entries]: an exact match first, then as HFS+ compares
     * names, insensitive to Unicode normalization (HFS+ stores decomposed names) and to case.
     */
    internal fun match(entries: Array<HfsNode>, name: String): HfsNode? {
        entries.firstOrNull { it.name == name }?.let { return it }
        val want = Normalizer.normalize(name, Normalizer.Form.NFD)
        return entries.firstOrNull {
            val have = Normalizer.normalize(it.name, Normalizer.Form.NFD)
            if (header.hfsx) have == want else have.equals(want, ignoreCase = true)
        }
    }

    private val rootNode: HfsNode by lazy {
        withNative { h -> HfsNative.root(h) } ?: error("HFS+ root folder unreadable")
    }

    override val rootDirectory: UsbFile get() = HfsFile(this, null, rootNode)

    override val volumeLabel: String get() = withNative { h -> HfsNative.volumeLabel(h) }

    override val capacity: Long get() = header.blockSize * header.totalBlocks

    override val freeSpace: Long get() = header.blockSize * header.freeBlocks

    override val occupiedSpace: Long get() = (capacity - freeSpace).coerceAtLeast(0L)

    override val chunkSize: Int get() = header.blockSize.toInt().coerceAtLeast(512)

    override val type: Int get() = 0xAF   // the MBR type Apple uses for HFS/HFS+

    fun unmount() {
        lock.withLock {
            if (isUnmounted) return
            isUnmounted = true
            dirCache.clear()
            HfsNative.unmount(handle)
        }
    }

    /** The volume header's numbers this class uses. */
    class Header(val hfsx: Boolean, val blockSize: Long, val totalBlocks: Long, val freeBlocks: Long)

    companion object {
        const val READ_ONLY_REASON = "OTG Master reads HFS+ but cannot write to it"

        /**
         * What HFS+ keeps at the root for itself and Finder never shows: the folders holding the
         * targets of hard links (to files, and to folders, which Time Machine uses), the
         * journal's files, and the volume's metadata.
         */
        val HIDDEN_AT_ROOT = setOf(
            // The file hard links' folder is named with four NULs, which libfshfs renders as
            // U+2400 (the visible "␀"); both spellings are hidden.
            "\u0000\u0000\u0000\u0000HFS+ Private Data", "\u2400\u2400\u2400\u2400HFS+ Private Data",
            ".HFS+ Private Directory Data\r",
            ".journal", ".journal_info_block", ".HFS+ Private Directory Data",
        )

        /** The volume header at byte 1024, or null if [device] does not start an HFS+ or HFSX volume. */
        fun header(device: RawBlockDevice): Header? {
            val bs = device.blockSize
            val first = 1024L / bs
            val bytes = device.readBlocks(first, ((1024 + 512 + bs - 1) / bs - first).toInt().coerceAtLeast(1))
            val b = ByteBuffer.wrap(bytes, (1024 - first * bs).toInt(), 512).slice()
            val sig = b.getShort(0).toInt() and 0xFFFF
            if (sig != 0x482B && sig != 0x4858) return null   // "H+" or "HX"
            return Header(sig == 0x4858, b.getInt(40).toLong() and 0xFFFFFFFFL,
                b.getInt(44).toLong() and 0xFFFFFFFFL, b.getInt(48).toLong() and 0xFFFFFFFFL)
        }

        /**
         * Mounts the HFS+ or HFSX volume on [device], read-only.
         *
         * @throws IOException if there is no such volume or libfshfs cannot open it.
         */
        fun mount(device: RawBlockDevice): HfsFileSystem {
            val header = header(device) ?: throw IOException("not an HFS+ volume: no H+ or HX signature at byte 1024")
            val handle = HfsNative.mount(device, device.blockCount * device.blockSize)
            if (handle == 0L) throw IOException("HFS+ mount failed: ${errnoName(HfsNative.lastErrno())}")
            return HfsFileSystem(device, handle, header)
        }

        internal fun errnoName(errno: Int): String = when (errno) {
            2 -> "no such file or folder (ENOENT)"
            5 -> "I/O error (EIO)"
            12 -> "out of memory (ENOMEM)"
            20 -> "not a folder (ENOTDIR)"
            22 -> "not an HFS+ volume libfshfs can read (EINVAL)"
            else -> "errno $errno"
        }
    }
}
