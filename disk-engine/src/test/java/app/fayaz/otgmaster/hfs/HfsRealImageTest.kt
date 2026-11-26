package app.fayaz.otgmaster.hfs

import app.fayaz.otgmaster.block.RawBlockDevice
import me.jahnen.libaums.core.fs.UsbFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * HfsFileSystem (libfshfs) against an HFS+ volume a Mac made: the HFS+ partition of an hdiutil
 * disk image, extracted raw (7z x -tdmg), and the checksums the Mac took of the files it holds.
 * Set HFS_PARTITION to the partition and HFS_SHA256 to `shasum -a 256` output ("<hash>  ./path").
 * Skipped otherwise: the images are the owner's, not in the repository.
 */
class HfsRealImageTest {

    companion object {
        private val repo: File = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "scripts/build_host_native.sh").exists() }

        private var ready = false

        @BeforeClass
        @JvmStatic
        fun buildHostLibrary() {
            val gcc = ProcessBuilder("sh", "-c", "command -v gcc && command -v g++").start().waitFor() == 0
            if (!gcc) return
            val lib = File(repo, "disk-engine/build/host-native/libotg-host.so")
            val p = ProcessBuilder(File(repo, "scripts/build_host_native.sh").path, lib.path).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            if (p.waitFor() != 0) throw AssertionError("host build of the native code failed:\n$out")
            System.setProperty("otg.native.hostlib", lib.absolutePath)
            ready = true
        }
    }

    private class ImageDevice(file: File) : RawBlockDevice {
        private val raf = RandomAccessFile(file, "r")
        override val blockSize = 512
        override val blockCount = file.length() / blockSize
        override fun readBlocks(startBlock: Long, blockCount: Int): ByteArray =
            ByteArray(blockCount * blockSize).also { raf.seek(startBlock * blockSize); raf.readFully(it) }
        override fun writeBlocks(startBlock: Long, data: ByteArray) = throw IOException("read-only")
        override fun close() = raf.close()
    }

    private fun sha(f: UsbFile): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteBuffer.allocate(1 shl 20)
        var off = 0L
        while (off < f.length) {
            buf.clear(); buf.limit(minOf(buf.capacity().toLong(), f.length - off).toInt())
            f.read(off, buf); buf.flip()
            md.update(buf); off += buf.limit()
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    @Test
    fun `every file a Mac put on HFS+ reads with the hash the Mac took`() {
        assumeTrue("no host toolchain", ready)
        val part = System.getenv("HFS_PARTITION")?.let(::File)
        val sums = System.getenv("HFS_SHA256")?.let(::File)
        assumeTrue("HFS_PARTITION and HFS_SHA256 are not set", part?.exists() == true && sums?.exists() == true)
        ImageDevice(part!!).use { dev ->
            val fs = HfsFileSystem.mount(dev)
            try {
                println("volume ${fs.volumeLabel}: ${fs.capacity} bytes, ${fs.freeSpace} free, HFSX ${fs.isHfsx}")
                assertTrue(fs.capacity > 0)
                var checked = 0
                for (line in sums!!.readLines().filter { it.isNotBlank() }) {
                    val hash = line.substringBefore(' ')
                    val path = line.substringAfter("  ").removePrefix("./")
                    val f = fs.rootDirectory.search(path) ?: throw AssertionError("$path not found")
                    assertEquals(path, hash, sha(f))
                    checked++
                }
                println("$checked files match")
                assertTrue(checked > 0)
                assertThrows(IOException::class.java) { fs.rootDirectory.createFile("x") }
            } finally {
                fs.unmount()
            }
        }
    }
}
