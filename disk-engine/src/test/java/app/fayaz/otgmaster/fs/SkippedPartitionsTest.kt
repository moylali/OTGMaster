package app.fayaz.otgmaster.fs

import app.fayaz.otgmaster.veracrypt.ContainerType
import app.fayaz.otgmaster.veracrypt.VolumeCandidate
import org.junit.Assert.assertEquals
import org.junit.Test

class SkippedPartitionsTest {

    private val size: (Long) -> String = { "${it / (1024 * 1024)} MiB" }

    @Test
    fun `each partition neither mounted nor offered gets one line saying why`() {
        val candidates = listOf(
            VolumeCandidate("Partition 1", 2048, 2048, ContainerType.UNENCRYPTED),   // mounted
            VolumeCandidate("Partition 2", 4096, 4096, ContainerType.UNENCRYPTED),   // unsupported fs
            VolumeCandidate("Partition 3", 8192, 2048, ContainerType.UNENCRYPTED),   // nothing recognisable
            VolumeCandidate("Partition 4", 10240, 2048, ContainerType.VERACRYPT),    // offered in the form
            VolumeCandidate("Partition 5", 12288, null, ContainerType.UNKNOWN),      // unreadable
        )
        val fs = mapOf(
            4096L to DetectedFilesystem.Unsupported("HFS+", "no driver for it"),
            8192L to DetectedFilesystem.Unknown,
        )
        val lines = SkippedPartitions.lines(candidates, setOf(2048L), 512, size) { fs.getValue(it.startBlock) }
        assertEquals(
            listOf(
                "Partition 2 (2 MiB): not mounted, HFS+ is not supported (no driver for it)",
                "Partition 3 (1 MiB): not mounted, no filesystem the app recognises",
                "Partition 5: not offered, it could not be read or identified",
            ),
            lines,
        )
    }

    @Test
    fun `nothing is logged when every partition is mounted or offered`() {
        val candidates = listOf(
            VolumeCandidate("Partition 1", 2048, 2048, ContainerType.UNENCRYPTED),
            VolumeCandidate("Partition 2", 4096, 2048, ContainerType.LUKS2),
        )
        val lines = SkippedPartitions.lines(candidates, setOf(2048L), 512, size) { error("not read: ${it.label}") }
        assertEquals(emptyList<String>(), lines)
    }

    /**
     * #294: a partition offered for unlock only because nothing at its start was recognised
     * gets a line saying what its first sector holds. Before this, the log said nothing.
     */
    @Test
    fun `a partition offered on the VeraCrypt guess says what its first sector holds`() {
        val ntfsLike = ByteArray(512).also {
            "NTFS-ish".toByteArray(Charsets.US_ASCII).copyInto(it, 3)
            it[510] = 0x55; it[511] = 0xAA.toByte()
        }
        val random = ByteArray(512) { i -> ((i * 167 + 91) xor (i shr 2)).toByte() }.also {
            it[3] = 0x80.toByte() // not printable, as almost every random header's name bytes
        }
        val sectors = mapOf(
            2048L to ByteArray(512),
            4096L to ByteArray(512) { 0xFF.toByte() },
            8192L to ntfsLike,
            10240L to random,
            12288L to null,
        )
        val candidates = listOf(
            VolumeCandidate("Partition 1", 2048, 2048, ContainerType.VERACRYPT),
            VolumeCandidate("Partition 2", 4096, 2048, ContainerType.VERACRYPT),
            VolumeCandidate("Partition 3", 8192, 2048, ContainerType.VERACRYPT),
            VolumeCandidate("Partition 4", 10240, 2048, ContainerType.VERACRYPT),
            VolumeCandidate("Partition 5", 12288, null, ContainerType.VERACRYPT),
            VolumeCandidate("Partition 6", 14336, 2048, ContainerType.LUKS2),       // identified: no line
            VolumeCandidate("Partition 7", 16384, 2048, ContainerType.UNENCRYPTED), // SkippedPartitions.lines
        )
        val lines = SkippedPartitions.guessed(candidates, 512, size) { sectors.getValue(it.startBlock) }
        assertEquals(
            listOf(
                "Partition 1 (1 MiB): offered for unlock, but it is probably not encrypted: its first sector is all zeros, as on a partition never formatted",
                "Partition 2 (1 MiB): offered for unlock, but it is probably not encrypted: its first sector is all 0xFF bytes, as on erased flash",
                "Partition 3 (1 MiB): offered for unlock, but it may not be encrypted: its first sector has a boot signature (55 AA) and the formatter name \"NTFS-ish\", yet no filesystem the app recognises, so it may be damaged",
                "Partition 4 (1 MiB): offered for unlock, as no filesystem was found at its start and its first sector looks random, like a VeraCrypt header",
                "Partition 5: offered for unlock, though its first sector could not be read",
            ),
            lines,
        )
    }

    @Test
    fun `the line never carries the sector's bytes`() {
        // On a real VeraCrypt volume the first 64 bytes are the header's salt.
        val sector = ByteArray(512) { i -> (i * 37 + 11).toByte() }.also { it[3] = 0x90.toByte() }
        val line = SkippedPartitions.describeFirstSector(sector)
        val hex = sector.take(16).joinToString("") { "%02x".format(it) }
        assert(!line.lowercase().contains(hex.take(8))) { line }
        assert(line.none { it.isDigit() }) { line }
    }
}
