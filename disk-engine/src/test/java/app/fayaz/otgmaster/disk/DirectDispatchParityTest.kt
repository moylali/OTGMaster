package app.fayaz.otgmaster.disk

import app.fayaz.otgmaster.apfs.ApfsFileSystem
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.block.RawBlockDeviceAdapter
import app.fayaz.otgmaster.block.ReadOnlyBlockDeviceDriver
import app.fayaz.otgmaster.block.SlicedBlockDevice
import app.fayaz.otgmaster.exfat.ExFatFileSystem
import app.fayaz.otgmaster.ext4.Ext4FileSystem
import app.fayaz.otgmaster.ntfs.NtfsFileSystem
import app.fayaz.otgmaster.partition.GptParser
import me.jahnen.libaums.core.driver.ByteBlockDevice
import me.jahnen.libaums.core.fs.FileSystem
import me.jahnen.libaums.core.fs.FileSystemFactory
import me.jahnen.libaums.core.fs.UsbFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.random.Random

/**
 * F3 step 2: [DiskMounter.mount] hands each driver the raw device directly, where the libaums
 * factory route ([DiskMounter.mountThroughFactory]) went raw → byte → raw. The switch must not
 * change what any volume looks like. Before the app moved to the direct route, this compares
 * the two on real images of every filesystem the engine mounts, at 512- and 4096-byte blocks:
 *
 * - the same driver accepts the volume, with the same label and read-only reason;
 * - every file and folder lists the same, and every file reads the same bytes;
 * - the same blocks are read from the device, to the block;
 * - mounted read-only, not one write reaches the device, counted where the write enters it,
 *   through mount, listing, reads, an attempted create and the unmount; the image's hash does
 *   not change;
 * - a file written through the direct route reads back through the old one, and the
 *   filesystem's own checker passes afterwards.
 *
 * The native drivers (exFAT, NTFS, APFS) run on the host, built by scripts/build_host_native.sh.
 */
class DirectDispatchParityTest {

    /** A disk image, counting what reaches it: blocks read, and every write attempted. */
    private class CountingDevice(file: File, override val blockSize: Int) : RawBlockDevice {
        private val raf = RandomAccessFile(file, "rw")
        override val blockCount: Long = file.length() / blockSize
        var blocksRead = 0L
            private set
        var writeAttempts = 0
            private set

        override fun readBlocks(startBlock: Long, blockCount: Int): ByteArray {
            blocksRead += blockCount
            val out = ByteArray(blockCount * blockSize)
            raf.seek(startBlock * blockSize); raf.readFully(out); return out
        }

        override fun writeBlocks(startBlock: Long, data: ByteArray) {
            writeAttempts++
            raf.seek(startBlock * blockSize); raf.write(data)
        }

        override fun close() = raf.close()
    }

    companion object {
        private val repo: File = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "scripts/build_host_native.sh").exists() }
        private val apfsDir = File(repo, "testdata/apfs")

        private fun run(vararg cmd: String): Pair<Int, String> {
            val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            return p.waitFor() to out
        }

        private fun toolMissing(tool: String) = run("sh", "-c", "command -v $tool").first != 0

        private var nativeReady = false

        @BeforeClass
        @JvmStatic
        fun buildHostLibrary() {
            if (toolMissing("gcc") || toolMissing("g++")) return
            val lib = File(repo, "disk-engine/build/host-native/libotg-host.so")
            val (rc, out) = run(File(repo, "scripts/build_host_native.sh").path, lib.path)
            if (rc != 0) throw AssertionError("host build of the native code failed:\n$out")
            System.setProperty("otg.native.hostlib", lib.absolutePath)
            nativeReady = true
        }

        private val BLOCK_SIZES = listOf(512, 4096)
    }

    private val temp = mutableListOf<File>()

    @After
    fun cleanUp() = temp.forEach { it.deleteRecursively() }

    private val written = Random(7).nextBytes(300_000)

    // ── Images ───────────────────────────────────────────────────────────────

    private fun blank(sizeMiB: Long): File = File.createTempFile("parity", ".img").also {
        temp += it
        RandomAccessFile(it, "rw").use { f -> f.setLength(sizeMiB shl 20) }
    }

    private fun tree(): File {
        val dir = kotlin.io.path.createTempDirectory("paritytree").toFile().also { temp += it }
        File(dir, "Docs").mkdirs()
        File(dir, "Docs/a.bin").writeBytes(Random(1).nextBytes(200_000))
        File(dir, "Docs/small.txt").writeText("small\n")
        File(dir, "empty.txt").writeBytes(ByteArray(0))
        return dir
    }

    private fun mkfs(vararg cmd: String) {
        assumeTrue("${cmd[0]} not available", !toolMissing(cmd[0]))
        val (rc, out) = run(*cmd)
        assertEquals("${cmd.joinToString(" ")} failed:\n$out", 0, rc)
    }

    private fun fsck(img: File, vararg cmd: String) {
        assumeTrue("${cmd[0]} not available", !toolMissing(cmd[0]))
        val (rc, out) = run(*cmd, img.path)
        assertEquals("${cmd[0]} after the direct-route write:\n$out", 0, rc)
    }

    /**
     * Writes `written/w.bin` through the direct route, read-write, then runs [checker] on the
     * image: what the parity check below then reads includes a file the new route wrote.
     */
    private fun writeThroughDirectRoute(img: File, vararg checker: String) {
        val dev = CountingDevice(img, 512)
        try {
            val fs = DiskMounter.mount(dev, readOnly = false)
            val dir = fs.rootDirectory.createDirectory("written")
            dir.createFile("w.bin").apply { write(0, ByteBuffer.wrap(written)); flush(); close() }
            unmount(fs)
        } finally {
            dev.close()
        }
        fsck(img, *checker)
    }

    // ── What a mount looks like ──────────────────────────────────────────────

    private fun unmount(fs: FileSystem) {
        when (fs) {
            is ExFatFileSystem -> fs.unmount()
            is NtfsFileSystem -> fs.unmount()
            is ApfsFileSystem -> fs.unmount()
            is Ext4FileSystem -> fs.unmount()
        }
    }

    private fun readOnlyReason(fs: FileSystem): String? = when (fs) {
        is Ext4FileSystem -> fs.readOnlyReason
        is NtfsFileSystem -> fs.readOnlyReason
        is ApfsFileSystem -> fs.readOnlyReason
        else -> null
    }

    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun fileSha(f: File) = sha(f.readBytes())

    private fun UsbFile.bytes(): ByteArray {
        val out = ByteArray(length.toInt())
        if (out.isNotEmpty()) read(0, ByteBuffer.wrap(out))
        return out
    }

    /** Every entry under [dir], with each file's size and hash, in name order. */
    private fun walk(dir: UsbFile, path: String = ""): List<String> =
        dir.listFiles().sortedBy { it.name }.flatMap { f ->
            val p = "$path/${f.name}"
            if (f.isDirectory) listOf("$p/") + walk(f, p)
            else listOf("$p ${f.length} ${sha(f.bytes())}")
        }

    private data class Seen(val driver: String, val label: String, val readOnlyReason: String?, val entries: List<String>)

    private fun look(fs: FileSystem) =
        Seen(fs.javaClass.simpleName, fs.volumeLabel.trim(), readOnlyReason(fs), walk(fs.rootDirectory))

    // ── The comparison ───────────────────────────────────────────────────────

    /**
     * Mounts [device] read-only through both routes at each block size, and compares them.
     * [open] gives the device for a block size (APFS slices its partition out of a GPT disk).
     */
    private fun assertSameThroughBothRoutes(
        img: File,
        expectDriver: String,
        expectFiles: Map<String, ByteArray> = emptyMap(),
        open: (CountingDevice) -> RawBlockDevice = { it },
    ) {
        val before = fileSha(img)
        for (blockSize in BLOCK_SIZES) {
            val oldDev = CountingDevice(img, blockSize)
            val old = try {
                val fs = DiskMounter.mountThroughFactory(
                    ReadOnlyBlockDeviceDriver(ByteBlockDevice(RawBlockDeviceAdapter(open(oldDev)))))
                look(fs).also { unmount(fs) }
            } finally { oldDev.close() }

            val newDev = CountingDevice(img, blockSize)
            val new: Seen
            val newReads: Long
            try {
                val fs = DiskMounter.mount(open(newDev), readOnly = true)
                new = look(fs)
                newReads = newDev.blocksRead
                val create = runCatching {
                    fs.rootDirectory.createFile("must-not-exist.txt").apply {
                        write(0, ByteBuffer.wrap("x".toByteArray())); flush(); close()
                    }
                }
                assertTrue("$expectDriver at $blockSize: a create succeeded on a read-only mount", create.isFailure)
                unmount(fs)
                assertEquals("$expectDriver at $blockSize: writes that reached the device, mounted read-only",
                    0, newDev.writeAttempts)
            } finally { newDev.close() }

            assertEquals("$expectDriver at $blockSize: the driver that accepted it", expectDriver, new.driver)
            assertEquals("$expectDriver at $blockSize: what the two routes see", old, new)
            assertEquals("$expectDriver at $blockSize: blocks read, factory route vs direct", oldDev.blocksRead, newReads)
            assertEquals("$expectDriver at $blockSize: writes through the factory route, read-only", 0, oldDev.writeAttempts)
            for ((path, bytes) in expectFiles) {
                assertTrue("$expectDriver at $blockSize: $path with its bytes",
                    new.entries.any { it == "$path ${bytes.size} ${sha(bytes)}" })
            }
            println("$expectDriver at $blockSize-byte blocks: ${new.entries.size} entries, " +
                "${newReads} blocks read on both routes, 0 writes")
        }
        assertEquals("$expectDriver: the image after every read-only mount", before, fileSha(img))
    }

    @Test
    fun fat32() {
        val img = blank(64)
        mkfs("mkfs.vfat", "-F", "32", "-n", "PARITY", img.path)
        writeThroughDirectRoute(img, "fsck.vfat", "-n")
        assertSameThroughBothRoutes(img, "Fat32FileSystem", mapOf("/written/w.bin" to written))
    }

    @Test
    fun exfat() {
        assumeTrue("no host C toolchain", nativeReady)
        val img = blank(64)
        mkfs("mkfs.exfat", "-L", "PARITY", img.path)
        writeThroughDirectRoute(img, "fsck.exfat", "-n")
        assertSameThroughBothRoutes(img, "ExFatFileSystem", mapOf("/written/w.bin" to written))
    }

    @Test
    fun ntfs() {
        assumeTrue("no host C toolchain", nativeReady)
        val img = blank(64)
        mkfs("mkntfs", "-F", "-f", "-q", "-L", "PARITY", img.path)
        writeThroughDirectRoute(img, "ntfsfix", "-n")
        assertSameThroughBothRoutes(img, "NtfsFileSystem", mapOf("/written/w.bin" to written))
    }

    @Test
    fun ext4() {
        val img = blank(64)
        val src = tree()
        mkfs("mkfs.ext4", "-q", "-F", "-L", "PARITY", "-d", src.path, img.path)
        writeThroughDirectRoute(img, "e2fsck", "-fn")
        assertSameThroughBothRoutes(img, "Ext4FileSystem",
            mapOf("/written/w.bin" to written, "/Docs/a.bin" to File(src, "Docs/a.bin").readBytes()))
    }

    /** ext2 and ext3 mount read-only whatever is asked; the reason must survive the switch. */
    @Test
    fun ext2AndExt3() {
        for (kind in listOf("ext2", "ext3")) {
            val img = blank(64)
            val src = tree()
            mkfs("mkfs.$kind", "-q", "-F", "-L", "PARITY", "-d", src.path, img.path)
            assertSameThroughBothRoutes(img, "Ext4FileSystem",
                mapOf("/Docs/a.bin" to File(src, "Docs/a.bin").readBytes()))
        }
    }

    @Test
    fun apfs() {
        assumeTrue("no host C toolchain", nativeReady)
        assumeTrue("xz not available", !toolMissing("xz"))
        val case = File(apfsDir, "apfs_ci/test.img")
        if (!case.exists()) {
            val (rc, out) = run("tar", "--warning=no-unknown-keyword", "-xJf",
                File(apfsDir, "apfs-images.tar.xz").path, "-C", apfsDir.path)
            assertEquals("unpacking the APFS images failed:\n$out", 0, rc)
        }
        // A copy, so a write that got through would show in its hash and not touch the fixture.
        val img = File.createTempFile("parity-apfs", ".img").also { temp += it }
        case.copyTo(img, overwrite = true)
        val part = CountingDevice(img, 512).use { GptParser.parse(it).single() }
        // The partition in 512-byte units, so the slice is the same at either block size.
        val firstByte = part.firstLba * 512
        val bytes = part.sectorCount * 512
        assertSameThroughBothRoutes(img, "ApfsFileSystem") { dev ->
            SlicedBlockDevice(dev, firstByte / dev.blockSize, bytes / dev.blockSize)
        }
    }

    @Test
    fun aVolumeNoDriverAcceptsIsRefusedByBoth() {
        val img = blank(8)
        for (blockSize in BLOCK_SIZES) {
            CountingDevice(img, blockSize).use { dev ->
                assertThrows(FileSystemFactory.UnsupportedFileSystemException::class.java) {
                    DiskMounter.mountThroughFactory(ReadOnlyBlockDeviceDriver(ByteBlockDevice(RawBlockDeviceAdapter(dev))))
                }
                assertThrows(FileSystemFactory.UnsupportedFileSystemException::class.java) {
                    DiskMounter.mount(dev, readOnly = true)
                }
                assertEquals(0, dev.writeAttempts)
            }
        }
    }
}
