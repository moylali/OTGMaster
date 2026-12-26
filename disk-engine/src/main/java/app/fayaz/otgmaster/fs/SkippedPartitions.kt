package app.fayaz.otgmaster.fs

import app.fayaz.otgmaster.veracrypt.ContainerType
import app.fayaz.otgmaster.veracrypt.VolumeCandidate

/**
 * One app-log line for each partition a scan found but neither mounted nor offered.
 *
 * The unlock form lists only partitions it can act on, and plain ones with a supported
 * filesystem are mounted straight away. Everything else used to vanish silently: a
 * partition with an unsupported filesystem was mentioned only if someone tried to mount
 * it, and one the probe could not identify never at all. A user looking at a drive with
 * "missing" partitions, and a report sent from it, had nothing to go on.
 */
object SkippedPartitions {

    /**
     * [candidates] are everything the probe found; [mountedPlain] the start blocks of the
     * plain partitions being mounted; [detect] reads a plain partition's filesystem.
     */
    fun lines(
        candidates: List<VolumeCandidate>,
        mountedPlain: Set<Long>,
        blockSize: Int,
        formatSize: (Long) -> String,
        detect: (VolumeCandidate) -> DetectedFilesystem,
    ): List<String> = candidates.mapNotNull { c ->
        if (c.startBlock in mountedPlain) return@mapNotNull null
        val size = c.blockCount?.let { " (${formatSize(it * blockSize)})" } ?: ""
        when (c.containerType) {
            ContainerType.UNENCRYPTED -> when (val fs = detect(c)) {
                is DetectedFilesystem.Unsupported ->
                    "${c.label}$size: not mounted, ${fs.displayName} is not supported (${fs.reason})"
                is DetectedFilesystem.Supported -> null // mounted elsewhere, or about to be
                DetectedFilesystem.Unknown ->
                    "${c.label}$size: not mounted, no filesystem the app recognises"
            }
            ContainerType.UNKNOWN ->
                "${c.label}$size: not offered, it could not be read or identified"
            else -> null // offered in the unlock form
        }
    }

    /**
     * One app-log line for each partition offered in the unlock form only because nothing
     * at its start was recognised ([ContainerType.VERACRYPT] is the probe's residual guess:
     * a VeraCrypt header cannot be told from random data without the password).
     *
     * Issue #294: an 8 GB drive the reporter called NTFS showed the password form, and the
     * log said only "Probed new USB drive(s)". The line says what the first sector holds, so
     * a report shows whether the partition is plausibly VeraCrypt or is unformatted or
     * damaged. It never prints the sector's bytes: on a real VeraCrypt volume they are the
     * header's salt. [firstSector] reads the partition's first sector, or returns null.
     */
    fun guessed(
        candidates: List<VolumeCandidate>,
        blockSize: Int,
        formatSize: (Long) -> String,
        firstSector: (VolumeCandidate) -> ByteArray?,
    ): List<String> = candidates.filter { it.containerType == ContainerType.VERACRYPT }.map { c ->
        val size = c.blockCount?.let { " (${formatSize(it * blockSize)})" } ?: ""
        "${c.label}$size: offered for unlock, " + describeFirstSector(firstSector(c))
    }

    /** What a guessed partition's first sector looks like, as the end of a log line. */
    fun describeFirstSector(sector: ByteArray?): String {
        if (sector == null || sector.size < 512) return "though its first sector could not be read"
        val s = sector.copyOf(512)
        if (s.all { it == 0.toByte() }) {
            return "but it is probably not encrypted: its first sector is all zeros, as on a partition never formatted"
        }
        if (s.all { it == 0xFF.toByte() }) {
            return "but it is probably not encrypted: its first sector is all 0xFF bytes, as on erased flash"
        }
        val oem = s.copyOfRange(3, 11)
            .takeIf { b -> b.all { it in 0x20..0x7E } }
            ?.toString(Charsets.US_ASCII)?.trim()?.takeIf { it.isNotEmpty() }
        val bootSignature = s[510] == 0x55.toByte() && s[511] == 0xAA.toByte()
        if (bootSignature || oem != null) {
            val what = listOfNotNull(
                if (bootSignature) "a boot signature (55 AA)" else null,
                oem?.let { "the formatter name \"$it\"" },
            ).joinToString(" and ")
            // A VeraCrypt header has these only by chance (about 1 in 2,500 for the name).
            return "but it may not be encrypted: its first sector has $what, " +
                "yet no filesystem the app recognises, so it may be damaged"
        }
        return "as no filesystem was found at its start and its first sector looks random, like a VeraCrypt header"
    }
}
