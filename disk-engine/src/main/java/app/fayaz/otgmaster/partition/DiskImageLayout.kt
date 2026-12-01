package app.fayaz.otgmaster.partition

import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.block.SlicedBlockDevice
import app.fayaz.otgmaster.fs.DetectedFilesystem
import app.fayaz.otgmaster.fs.FilesystemDetector
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The volumes of a raw disk image (architecture proposal F20, Milestone 6). The image is either
 * one filesystem written straight to the file, or a whole disk with an MBR or a GPT.
 * Container Master offers each volume as a root of its own.
 *
 * Everything here comes from a file someone else made, so every range is checked against the
 * image. An entry that runs past the image's end, or overlaps another entry, is still listed
 * with the reason, but is never mounted. Reading a range that holds another partition's bytes
 * would show that partition's files under the wrong name.
 *
 * Only reads. The image is opened read-only, and nothing here writes.
 */
object DiskImageLayout {

    enum class Scheme { WHOLE, MBR, GPT }

    /**
     * One volume: [number] counts from 1 in table order (the MBR's or GPT's own entry number),
     * [firstBlock] and [blockCount] are in the image's 512-byte blocks. [problem] says why it
     * cannot be opened; when null, [fileSystem] names what is inside ("FAT32", "ext4", ...).
     */
    data class Slice(
        val number: Int,
        val name: String,
        val firstBlock: Long,
        val blockCount: Long,
        val fileSystem: String? = null,
        val problem: String? = null,
    ) {
        val openable: Boolean get() = problem == null && fileSystem != null
    }

    data class Layout(val scheme: Scheme, val slices: List<Slice>)

    /** Bytes [read] looks at first: enough for a GPT behind 4096-byte sectors. */
    const val HEAD_BYTES = 8192

    private const val BITLOCKER_OEM = "-FVE-FS-"
    private val LUKS_MAGIC = byteArrayOf(0x4C, 0x55, 0x4B, 0x53, 0xBA.toByte(), 0xBE.toByte())
    private val EXTENDED = setOf(0x05, 0x0F, 0x85)
    private const val MAX_GPT_ENTRIES = 1024

    /**
     * Whether [head], a file's first [HEAD_BYTES] (or fewer for a small file), looks like a disk
     * image: a GPT, an MBR whose four entries are well formed, or a filesystem or BitLocker
     * volume at byte 0. A VeraCrypt file starts with random bytes and fails each of these.
     */
    fun looksLikeDiskImage(head: ByteArray): Boolean =
        gptAt(head, 512) || gptAt(head, 4096) || startsWithVolume(head) || mbrEntries(head) != null

    /** The layout of [disk], whose blocks are 512 bytes; null when it is not a disk image. */
    fun read(disk: RawBlockDevice): Layout? {
        require(disk.blockSize == 512) { "a disk image is read in 512-byte blocks" }
        val head = disk.readBlocks(0, minOf(HEAD_BYTES / 512L, disk.blockCount).toInt())
        val raw = when {
            gptAt(head, 512) -> Layout(Scheme.GPT, gpt(disk, 1))
            gptAt(head, 4096) -> Layout(Scheme.GPT, gpt(disk, 8))
            startsWithVolume(head) -> Layout(Scheme.WHOLE, listOf(Slice(1, "Whole image", 0, disk.blockCount)))
            else -> mbrEntries(head)?.let { Layout(Scheme.MBR, mbr(it, disk.blockCount)) } ?: return null
        }
        return raw.copy(slices = withOverlaps(raw.slices).map { if (it.problem != null) it else classify(disk, it) })
    }

    /**
     * A volume at byte 0: BitLocker, LUKS, or a filesystem FilesystemDetector names. Only on
     * signatures random bytes all but never show. A VeraCrypt file is random from byte 0, and
     * FilesystemDetector takes ext from 2 bytes (0xEF53 at 1080) and HFS+ from 2 more, so 1
     * VeraCrypt file in about 65,536 would have been offered as a disk image and could not have
     * been unlocked. So ext needs a plausible superblock and HFS+ a plausible volume header, and
     * F2FS, which Container Master cannot read anyway, is not looked for.
     */
    private fun startsWithVolume(head: ByteArray): Boolean {
        if (head.size < 512) return false
        if (ascii(head, 3, 8) == BITLOCKER_OEM || startsWith(head, LUKS_MAGIC)) return true
        return when (val d = FilesystemDetector.detectFromBytes(head)) {
            is DetectedFilesystem.Supported -> when {
                d.displayName.startsWith("ext") -> plausibleExt(head)
                d.displayName == "HFS+" -> plausibleHfs(head)
                else -> true
            }
            is DetectedFilesystem.Unsupported -> d.displayName == "FAT16" || d.displayName == "FAT12"
            DetectedFilesystem.Unknown -> false
        }
    }

    /**
     * An HFS+ or HFSX volume header at 1024 (big-endian): "H+" with version 4 or "HX" with
     * version 5, and an allocation block size that is a power of two from 512 bytes to 1 MiB.
     */
    private fun plausibleHfs(head: ByteArray): Boolean {
        if (head.size < 1024 + 44) return false
        val b = ByteBuffer.wrap(head).order(ByteOrder.BIG_ENDIAN)
        val signature = b.getShort(1024).toInt() and 0xFFFF
        val version = b.getShort(1026).toInt() and 0xFFFF
        val blockSize = b.getInt(1024 + 40)
        val signed = (signature == 0x482B && version == 4) || (signature == 0x4858 && version == 5)
        return signed && blockSize in 512..(1 shl 20) && blockSize and (blockSize - 1) == 0
    }

    /** An ext superblock at 1024 whose block size (2^(10+n), n ≤ 6), revision (0 or 1), state and error policy are valid. */
    private fun plausibleExt(head: ByteArray): Boolean {
        if (head.size < 1024 + 80) return false
        val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val logBlockSize = b.getInt(1024 + 24)
        val state = b.getShort(1024 + 58).toInt() and 0xFFFF
        val errors = b.getShort(1024 + 60).toInt() and 0xFFFF
        val revision = b.getInt(1024 + 76)
        return logBlockSize in 0..6 && state in 1..7 && errors in 1..3 && revision in 0..1
    }

    private fun gptAt(head: ByteArray, offset: Int) = head.size >= offset + 92 && ascii(head, offset, 8) == "EFI PART"

    /**
     * The MBR's four entries (status, type, first, count), or null when sector 0 is not an MBR:
     * no 55AA, a status byte other than 0x00 or 0x80, or no entry in use. Boot code and random
     * bytes fail the status check far more often than not.
     */
    private class MbrEntry(val index: Int, val type: Int, val first: Long, val count: Long)

    private fun mbrEntries(head: ByteArray): List<MbrEntry>? {
        if (head.size < 512 || head[510] != 0x55.toByte() || head[511] != 0xAA.toByte()) return null
        val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val entries = (0 until 4).map { i ->
            val o = 446 + i * 16
            val status = head[o].toInt() and 0xFF
            if (status != 0x00 && status != 0x80) return null
            // The first sector and the count are unsigned 32-bit.
            MbrEntry(i, head[o + 4].toInt() and 0xFF, b.getInt(o + 8).toLong() and 0xFFFFFFFFL,
                b.getInt(o + 12).toLong() and 0xFFFFFFFFL)
        }.filter { it.type != 0 && it.count != 0L }
        return entries.ifEmpty { null }
    }

    private fun mbr(entries: List<MbrEntry>, blocks: Long): List<Slice> =
        entries.map { e ->
            val number = e.index + 1
            val type = e.type
            val (first, count) = e.first to e.count
            val name = "Partition $number"
            when {
                type == 0xEE -> Slice(number, name, first, count, problem = "A protective entry for a GPT, but the GPT itself is missing or damaged")
                type in EXTENDED -> Slice(number, name, first, count, problem = "An extended partition. The partitions inside it are not read")
                else -> ranged(number, name, first, count, blocks)
            }
        }

    /** The GPT's entries; [scale] is how many 512-byte blocks one of its sectors is (1 or 8). */
    private fun gpt(disk: RawBlockDevice, scale: Int): List<Slice> {
        val header = disk.readBlocks(scale.toLong(), scale)
        val h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val entriesLba = h.getLong(72)
        val n = h.getInt(80)
        val size = h.getInt(84)
        if (n !in 1..MAX_GPT_ENTRIES || size < 128 || size % 128 != 0 || size > 4096)
            throw java.io.IOException("The GPT header is damaged: $n entries of $size bytes")
        val bytes = n.toLong() * size
        val firstBlock = entriesLba * scale
        val blocks = (bytes + 511) / 512
        if (entriesLba < 2 || firstBlock + blocks > disk.blockCount)
            throw java.io.IOException("The GPT's entries lie outside the image")
        val table = disk.readBlocks(firstBlock, blocks.toInt())
        val b = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN)
        return (0 until n).mapNotNull { i ->
            val o = i * size
            if ((0 until 16).all { table[o + it].toInt() == 0 }) return@mapNotNull null
            val first = b.getLong(o + 32)
            val last = b.getLong(o + 40)
            val label = String(table, o + 56, 72, Charsets.UTF_16LE).substringBefore('\u0000').trim()
            val name = label.ifEmpty { "Partition ${i + 1}" }
            if (first < 1 || last < first) Slice(i + 1, name, first * scale, 0, problem = "Its start and end are not a valid range")
            else ranged(i + 1, name, first * scale, (last - first + 1) * scale, disk.blockCount)
        }
    }

    private fun ranged(number: Int, name: String, first: Long, count: Long, blocks: Long): Slice = when {
        first < 1 -> Slice(number, name, first, count, problem = "It starts at sector 0, where the partition table is")
        first >= blocks || count > blocks - first -> Slice(number, name, first, count, problem = "It runs past the end of the image")
        else -> Slice(number, name, first, count)
    }

    /** Marks every slice that shares a block with another valid one: neither is mounted. */
    private fun withOverlaps(slices: List<Slice>): List<Slice> = slices.map { s ->
        if (s.problem != null || s.blockCount == 0L) return@map s
        val other = slices.firstOrNull { o ->
            o !== s && o.problem == null && o.blockCount > 0 &&
                s.firstBlock < o.firstBlock + o.blockCount && o.firstBlock < s.firstBlock + s.blockCount
        }
        if (other == null) s else s.copy(problem = "It overlaps partition ${other.number}")
    }

    /** What is inside a slice whose range is valid. */
    private fun classify(disk: RawBlockDevice, s: Slice): Slice {
        val part = if (s.firstBlock == 0L && s.blockCount == disk.blockCount) disk else SlicedBlockDevice(disk, s.firstBlock, s.blockCount)
        val head = runCatching { part.readBlocks(0, minOf(4L, part.blockCount).toInt()) }.getOrElse {
            return s.copy(problem = "Its first sectors could not be read: ${it.message}")
        }
        if (head.size >= 11 && ascii(head, 3, 8) == BITLOCKER_OEM)
            return s.copy(problem = "A BitLocker volume. Container Master does not open BitLocker inside disk images yet")
        if (startsWith(head, LUKS_MAGIC))
            return s.copy(problem = "A LUKS volume. Container Master does not open LUKS inside disk images yet")
        return when (val d = FilesystemDetector.detectFromBytes(head)) {
            is DetectedFilesystem.Supported -> s.copy(fileSystem = d.displayName)
            is DetectedFilesystem.Unsupported -> s.copy(problem = d.reason)
            DetectedFilesystem.Unknown -> s.copy(problem = "No filesystem Container Master reads")
        }
    }

    /** How much of the image a slice's ID is taken from: 32 KiB, which holds an MBR, or a GPT's header and 128 entries. */
    const val ID_HEAD_BLOCKS = 64

    /**
     * The public ID of [slice], the first part of every document ID in its root: from the image's
     * length, its first [ID_HEAD_BLOCKS] blocks [head], and the slice's range. Taken from the
     * bytes, not the file's URI, because the picker can return a different URI for the same file.
     * So a client's grant on a folder resolves again after a lock and a fresh pick. Two slices of
     * one image get different IDs and can be open at once.
     */
    fun sliceId(imageLength: Long, head: ByteArray, slice: Slice): String =
        java.security.MessageDigest.getInstance("SHA-256").apply {
            update("disk-image:$imageLength:${slice.firstBlock}:${slice.blockCount}:".toByteArray())
            update(head)
        }.digest().joinToString("") { "%02x".format(it) }.take(10)

    private fun ascii(b: ByteArray, offset: Int, length: Int) =
        if (b.size < offset + length) "" else String(b, offset, length, Charsets.US_ASCII)

    private fun startsWith(b: ByteArray, p: ByteArray) = b.size >= p.size && p.indices.all { b[it] == p[it] }
}
