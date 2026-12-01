package app.fayaz.otgmaster.partition

import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.block.SlicedBlockDevice
import app.fayaz.otgmaster.disk.DiskMounter
import app.fayaz.otgmaster.partition.DiskImageLayout.Scheme
import me.jahnen.libaums.core.fs.FileSystem
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.random.Random

/**
 * Raw disk images in Container Master (architecture proposal F20, Milestone 6). The evidence the
 * proposal asks for:
 * - single-volume and two-partition fixtures, with partitions at nonzero starts;
 * - invalid and overlapping ranges listed but never opened;
 * - stable IDs for each slice;
 * - one slice closed while its sibling is still readable.
 * Also covered: VeraCrypt files, which are random from byte 0, are never taken for an image.
 *
 * Images are made with mkfs and sfdisk where the host has them. The tables are written by hand
 * where a tool cannot make them: 4096-byte GPT sectors, overlaps, ranges past the end.
 */
class DiskImageLayoutTest {

    /** A file as 512-byte blocks, like ChannelBlockDevice over a picked file's descriptor. */
    private class FileDevice(file: File, mode: String = "r") : RawBlockDevice {
        private val raf = RandomAccessFile(file, mode)
        override val blockSize = 512
        override val blockCount = file.length() / 512
        override fun readBlocks(startBlock: Long, blockCount: Int): ByteArray {
            require(startBlock >= 0 && startBlock + blockCount <= this.blockCount) { "read past the end" }
            return ByteArray(blockCount * 512).also { raf.seek(startBlock * 512); raf.readFully(it) }
        }
        override fun writeBlocks(startBlock: Long, data: ByteArray) { raf.seek(startBlock * 512); raf.write(data) }
        override fun close() = raf.close()
    }

    private val temp = mutableListOf<File>()

    @After
    fun cleanUp() = temp.forEach { it.delete() }

    private fun run(vararg cmd: String): Pair<Int, String> {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        return p.waitFor() to out
    }

    private fun tool(name: String) = assumeTrue("$name not available", run("sh", "-c", "command -v $name").first == 0)

    private fun file(bytes: Long): File = File.createTempFile("diskimage", ".img").also {
        temp += it
        RandomAccessFile(it, "rw").use { f -> f.setLength(bytes) }
    }

    /** A FAT32 volume of [mib] MiB holding [files], written through the app's own FAT32 driver. */
    private fun fat32(mib: Int, label: String, files: Map<String, ByteArray>): File {
        tool("mkfs.vfat")
        val f = file(mib.toLong() shl 20)
        val (rc, out) = run("mkfs.vfat", "-F", "32", "-n", label, f.path)
        assertEquals("mkfs.vfat failed:\n$out", 0, rc)
        FileDevice(f, "rw").use { dev ->
            val fs = DiskMounter.mount(dev, readOnly = false)
            for ((name, data) in files) fs.rootDirectory.createFile(name).apply { write(0, ByteBuffer.wrap(data)); close() }
        }
        return f
    }

    private fun ext4(mib: Int): File {
        tool("mkfs.ext4")
        val f = file(mib.toLong() shl 20)
        val (rc, out) = run("mkfs.ext4", "-q", "-F", "-L", "LINUX", f.path)
        assertEquals("mkfs.ext4 failed:\n$out", 0, rc)
        return f
    }

    private fun place(image: File, at: Long, volume: File) = RandomAccessFile(image, "rw").use { r ->
        r.seek(at * 512); r.write(volume.readBytes())
    }

    /** Writes an MBR into [image]: (type, first sector, sector count) for each entry, up to 4. */
    private fun mbr(image: File, vararg entries: Triple<Int, Long, Long>) = RandomAccessFile(image, "rw").use { r ->
        val s = ByteArray(512)
        val b = ByteBuffer.wrap(s).order(ByteOrder.LITTLE_ENDIAN)
        entries.forEachIndexed { i, (type, first, count) ->
            val o = 446 + i * 16
            s[o + 4] = type.toByte()
            b.putInt(o + 8, first.toInt()); b.putInt(o + 12, count.toInt())
        }
        s[510] = 0x55; s[511] = 0xAA.toByte()
        r.seek(0); r.write(s)
    }

    private fun layout(image: File) = FileDevice(image).use { DiskImageLayout.read(it) }

    private fun UsbFileBytes(fs: FileSystem, name: String): ByteArray {
        val f = fs.rootDirectory.search(name) ?: throw AssertionError("$name not found")
        return ByteArray(f.length.toInt()).also { f.read(0, ByteBuffer.wrap(it)); f.close() }
    }

    private fun sha(f: File) = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }

    private val one = Random(1).nextBytes(150_000)
    private val two = Random(2).nextBytes(90_000)

    /** Two FAT32 partitions, at sector 2048 and at an odd sector after a gap, with different files. */
    private fun twoPartitionMbr(): Triple<File, Long, Long> {
        val p1 = fat32(40, "FIRST", mapOf("one.bin" to one))
        val p2 = fat32(40, "SECOND", mapOf("two.bin" to two))
        val s1 = 2048L
        val s2 = s1 + p1.length() / 512 + 777
        val image = file((s2 + p2.length() / 512 + 100) * 512)
        place(image, s1, p1); place(image, s2, p2)
        mbr(image, Triple(0x0C, s1, p1.length() / 512), Triple(0x0C, s2, p2.length() / 512))
        return Triple(image, s1, s2)
    }

    @Test
    fun anMbrImageListsBothPartitionsAndEachOpensWithItsOwnFiles() {
        val (image, s1, s2) = twoPartitionMbr()
        val before = sha(image)
        val l = layout(image)!!
        assertEquals(Scheme.MBR, l.scheme)
        assertEquals(listOf(1, 2), l.slices.map { it.number })
        assertEquals(listOf(s1, s2), l.slices.map { it.firstBlock })
        assertEquals(listOf("FAT32", "FAT32"), l.slices.map { it.fileSystem })
        assertTrue(l.slices.all { it.openable })
        FileDevice(image).use { dev ->
            for ((slice, name, data, other) in listOf(
                Quad(l.slices[0], "one.bin", one, "two.bin"), Quad(l.slices[1], "two.bin", two, "one.bin"))) {
                val fs = DiskMounter.mount(SlicedBlockDevice(dev, slice.firstBlock, slice.blockCount), readOnly = true)
                assertArrayEquals(data, UsbFileBytes(fs, name))
                assertNull("partition ${slice.number} shows its sibling's file", fs.rootDirectory.search(other))
            }
        }
        assertEquals("reading the image changed it", before, sha(image))
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    @Test
    fun closingOneSliceLeavesItsSiblingReadable() {
        val (image, _, _) = twoPartitionMbr()
        val l = layout(image)!!
        // Container Master opens a descriptor of its own for each slice it mounts.
        val dev1 = FileDevice(image)
        val dev2 = FileDevice(image)
        val fs1 = DiskMounter.mount(SlicedBlockDevice(dev1, l.slices[0].firstBlock, l.slices[0].blockCount), readOnly = true)
        val fs2 = DiskMounter.mount(SlicedBlockDevice(dev2, l.slices[1].firstBlock, l.slices[1].blockCount), readOnly = true)
        assertArrayEquals(one, UsbFileBytes(fs1, "one.bin"))
        dev1.close()
        // The closed one reads nothing more; the other reads on, its file whole.
        assertThrows(Exception::class.java) { UsbFileBytes(fs1, "one.bin") }
        assertArrayEquals(two, UsbFileBytes(fs2, "two.bin"))
        dev2.close()
    }

    @Test
    fun aGptImageNamesItsPartitionsAndWhatIsInThem() {
        tool("sfdisk")
        val p1 = fat32(40, "DATA", mapOf("one.bin" to one))
        val p2 = ext4(16)
        val image = file(64L shl 20)
        val script = "label: gpt\nstart=2048, size=${p1.length() / 512}, name=\"Data\"\nsize=${p2.length() / 512}, name=\"Linux files\"\n"
        val p = ProcessBuilder("sfdisk", "-q", image.path).redirectErrorStream(true).start()
        p.outputStream.use { it.write(script.toByteArray()) }
        assertEquals(p.inputStream.bufferedReader().readText(), 0, p.waitFor())
        val l0 = layout(image)!!
        place(image, l0.slices[0].firstBlock, p1); place(image, l0.slices[1].firstBlock, p2)
        val l = layout(image)!!
        assertEquals(Scheme.GPT, l.scheme)
        assertEquals(listOf("Data", "Linux files"), l.slices.map { it.name })
        assertEquals(listOf("FAT32", "ext4"), l.slices.map { it.fileSystem })
        FileDevice(image).use { dev ->
            val s = l.slices[0]
            val fs = DiskMounter.mount(SlicedBlockDevice(dev, s.firstBlock, s.blockCount), readOnly = true)
            assertArrayEquals(one, UsbFileBytes(fs, "one.bin"))
        }
    }

    @Test
    fun aGptWith4096ByteSectorsIsReadInItsOwnUnits() {
        val vol = fat32(40, "BIG", mapOf("one.bin" to one))
        val firstLba = 256L      // 1 MiB in 4096-byte sectors
        val lbas = vol.length() / 4096
        val image = file((firstLba + lbas + 64) * 4096)
        RandomAccessFile(image, "rw").use { r ->
            val h = ByteBuffer.allocate(92).order(ByteOrder.LITTLE_ENDIAN)
            h.put("EFI PART".toByteArray()); h.putLong(72, 2); h.putInt(80, 128); h.putInt(84, 128)
            r.seek(4096); r.write(h.array())
            val e = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN)
            e.putLong(0, 0x4433221100L); e.putLong(8, 1)                 // any nonzero type GUID
            e.putLong(32, firstLba); e.putLong(40, firstLba + lbas - 1)
            "Big sectors".toByteArray(Charsets.UTF_16LE).copyInto(e.array(), 56)
            r.seek(2 * 4096); r.write(e.array())
        }
        place(image, firstLba * 8, vol)
        val l = layout(image)!!
        assertEquals(Scheme.GPT, l.scheme)
        val s = l.slices.single()
        assertEquals("Big sectors", s.name)
        assertEquals(firstLba * 8, s.firstBlock)
        assertEquals(lbas * 8, s.blockCount)
        assertEquals("FAT32", s.fileSystem)
    }

    @Test
    fun aFilesystemWrittenStraightToTheFileIsOneWholeSlice() {
        val vol = fat32(40, "WHOLE", mapOf("one.bin" to one))
        // A FAT32 boot sector ends in 55AA too; its boot code must not be read as a partition table.
        val l = layout(vol)!!
        assertEquals(Scheme.WHOLE, l.scheme)
        assertEquals(DiskImageLayout.Slice(1, "Whole image", 0, vol.length() / 512, fileSystem = "FAT32"), l.slices.single())
        assertEquals(Scheme.WHOLE, layout(ext4(16))!!.scheme)
    }

    @Test
    fun anHfsPlusVolumeWrittenStraightToTheFileIsOneWholeSlice() {
        tool("mkfs.hfsplus")
        val f = file(16L shl 20)
        val (rc, out) = run("mkfs.hfsplus", "-v", "MAC", f.path)
        assertEquals("mkfs.hfsplus failed:\n$out", 0, rc)
        val l = layout(f)!!
        assertEquals(Scheme.WHOLE, l.scheme)
        assertEquals("HFS+", l.slices.single().fileSystem)
    }

    @Test
    fun rangesPastTheEndOrOnTheTableAreListedAndNeverOpened() {
        val vol = fat32(40, "OK", mapOf("one.bin" to one))
        val blocks = vol.length() / 512
        val image = file((2048 + blocks + 100) * 512)
        place(image, 2048, vol)
        mbr(image, Triple(0x0C, 2048, blocks), Triple(0x0C, 2048 + blocks, 5000), Triple(0x83, 0, 100),
            Triple(0x83, 0xFFFFFF00L, 0x1000))
        val l = layout(image)!!
        assertEquals(listOf(true, false, false, false), l.slices.map { it.openable })
        assertEquals("It runs past the end of the image", l.slices[1].problem)
        assertEquals("It starts at sector 0, where the partition table is", l.slices[2].problem)
        assertEquals("It runs past the end of the image", l.slices[3].problem)
    }

    @Test
    fun overlappingPartitionsAreBothRefused() {
        val vol = fat32(40, "OK", mapOf("one.bin" to one))
        val blocks = vol.length() / 512
        val image = file((2048 + blocks + 100) * 512)
        place(image, 2048, vol)
        mbr(image, Triple(0x0C, 2048, blocks), Triple(0x0C, 2048 + blocks - 1, 50))
        val l = layout(image)!!
        assertEquals("It overlaps partition 2", l.slices[0].problem)
        assertEquals("It overlaps partition 1", l.slices[1].problem)
        // Touching end to start is not an overlap.
        mbr(image, Triple(0x0C, 2048, blocks), Triple(0x0C, 2048 + blocks, 50))
        assertNull(layout(image)!!.slices[0].problem)
    }

    @Test
    fun aProtectiveEntryWithoutItsGptAndAnExtendedPartitionSayWhy() {
        val image = file(8L shl 20)
        mbr(image, Triple(0xEE, 1, 16383))
        assertEquals("A protective entry for a GPT, but the GPT itself is missing or damaged", layout(image)!!.slices.single().problem)
        mbr(image, Triple(0x05, 2048, 4096))
        assertEquals("An extended partition. The partitions inside it are not read", layout(image)!!.slices.single().problem)
    }

    @Test
    fun aDamagedGptHeaderIsAnError() {
        val image = file(8L shl 20)
        RandomAccessFile(image, "rw").use { r -> r.seek(512); r.write("EFI PART".toByteArray()) }  // 0 entries
        assertThrows(IOException::class.java) { layout(image) }
    }

    @Test
    fun bitLockerAndLuksVolumesAreNamedNotOpened() {
        val bl = file(8L shl 20)
        RandomAccessFile(bl, "rw").use { r -> r.seek(3); r.write("-FVE-FS-".toByteArray()); r.seek(510); r.write(byteArrayOf(0x55, 0xAA.toByte())) }
        val whole = layout(bl)!!
        assertEquals(Scheme.WHOLE, whole.scheme)
        assertEquals("A BitLocker volume. Container Master does not open BitLocker inside disk images yet", whole.slices.single().problem)

        val image = file(8L shl 20)
        RandomAccessFile(image, "rw").use { r -> r.seek(2048L * 512); r.write(byteArrayOf(0x4C, 0x55, 0x4B, 0x53, 0xBA.toByte(), 0xBE.toByte(), 0, 2)) }
        mbr(image, Triple(0x83, 2048, 8192))
        assertEquals("A LUKS volume. Container Master does not open LUKS inside disk images yet", layout(image)!!.slices.single().problem)
    }

    /**
     * Anything unrecognised is offered as VeraCrypt, whose header is random bytes. None of 20,000
     * random heads may look like a disk image, also with the two-byte signatures a random file
     * hits once in 65,536: 0xEF53 at 1080 (ext), H+ at 1024 (HFS+) and 55AA at 510.
     */
    @Test
    fun randomBytesAreNeverTakenForADiskImage() {
        val r = Random(42)
        repeat(20_000) { i ->
            val head = r.nextBytes(DiskImageLayout.HEAD_BYTES)
            when (i % 4) {
                1 -> { head[1080] = 0x53; head[1081] = 0xEF.toByte() }
                2 -> { head[1024] = 0x48; head[1025] = 0x2B }
                3 -> { head[510] = 0x55; head[511] = 0xAA.toByte() }
            }
            assertFalse("random head $i taken for a disk image", DiskImageLayout.looksLikeDiskImage(head))
        }
    }

    @Test
    fun eachSliceHasAStableIdOfItsOwn() {
        val (image, _, _) = twoPartitionMbr()
        fun ids(f: File) = FileDevice(f).use { dev ->
            val head = dev.readBlocks(0, DiskImageLayout.ID_HEAD_BLOCKS)
            DiskImageLayout.read(dev)!!.slices.map { DiskImageLayout.sliceId(f.length(), head, it) }
        }
        val first = ids(image)
        assertEquals("the same image read again", first, ids(image))
        val copy = file(0).also { image.copyTo(it, overwrite = true) }
        assertEquals("a copy picked through another path", first, ids(copy))
        assertNotEquals(first[0], first[1])
        val other = twoPartitionMbr().first
        RandomAccessFile(other, "rw").use { it.seek(440); it.write(byteArrayOf(1, 2, 3, 4)) }   // another disk signature
        assertTrue("another image shares an ID", ids(other).none { it in first })
    }

    @Test
    fun theApfsFixtureIsAGptWithOneApfsSlice() {
        tool("xz")
        val repo = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "scripts/build_host_native.sh").exists() }
        val dir = File(repo, "testdata/apfs")
        val case = File(dir, "apfs_ci/test.img")
        if (!case.exists()) {
            val (rc, out) = run("tar", "--warning=no-unknown-keyword", "-xJf", File(dir, "apfs-images.tar.xz").path, "-C", dir.path)
            assertEquals("unpacking the APFS images failed:\n$out", 0, rc)
        }
        val l = layout(case)!!
        assertEquals(Scheme.GPT, l.scheme)
        assertEquals("APFS", l.slices.single().fileSystem)
    }
}
