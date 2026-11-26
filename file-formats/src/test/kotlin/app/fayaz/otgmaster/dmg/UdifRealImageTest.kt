package app.fayaz.otgmaster.dmg

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.security.MessageDigest

/**
 * The UDIF reader against disk images a Mac made with hdiutil (UDZO, zlib), when they are at hand:
 * set CM_SAMPLES to their folder. Each partition the image lists must read as 7-Zip extracts it.
 * Skipped otherwise; the images are the owner's, not in the repository.
 */
class UdifRealImageTest {
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test
    fun `hdiutil's zlib image reads as 7-Zip extracts it`() {
        val dir = System.getenv("CM_SAMPLES")?.let(::File)
        assumeTrue("CM_SAMPLES is not set", dir != null)
        val dmg = File(dir, "cm-hfs-zlib.dmg")
        assumeTrue("no cm-hfs-zlib.dmg in $dir", dmg.exists())
        val out = Files.createTempDirectory("udifreal").toFile()
        val p = ProcessBuilder("7z", "x", "-tdmg", "-y", dmg.path).directory(out).redirectErrorStream(true).start()
        p.inputStream.readBytes(); p.waitFor()
        val extracted = out.listFiles()!!.filter { it.isFile }.associateBy { it.name }
        RandomAccessFile(dmg, "r").use { raf ->
            val img = UdifImage.open(raf.channel)
            var compared = 0
            for ((i, part) in img.partitions.withIndex()) {
                val f = extracted.values.firstOrNull { it.name.startsWith("$i.") } ?: continue
                val mine = img.readBlocks(part.firstSector, Math.toIntExact(part.sectorCount))
                assertArrayEquals("partition $i (${part.name})", f.readBytes(), mine)
                println("partition $i ${part.name}: ${mine.size} bytes, ${sha(mine).take(16)}… matches 7-Zip")
                compared++
            }
            assertTrue("no partition compared", compared > 0)
        }
    }
}
