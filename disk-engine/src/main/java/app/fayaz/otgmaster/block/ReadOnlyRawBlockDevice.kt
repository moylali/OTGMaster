package app.fayaz.otgmaster.block

import java.io.IOException

/**
 * The raw device a filesystem mounted read-only reads through (architecture proposal F3, N1).
 *
 * [DiskMounter][app.fayaz.otgmaster.disk.DiskMounter] hands exFAT, ext, NTFS and APFS the
 * cached raw device directly, with no libaums byte layer in between. So the guard that
 * [ReadOnlyBlockDeviceDriver] gives on the byte route has to exist on the raw route too. Every
 * write is refused here, whatever the driver does: during the mount, in housekeeping, and at
 * close. The drivers also get `readOnly = true`, so they do not try those writes at all.
 *
 * Closing this does not close [inner]. The mount's owner closes the device it opened.
 */
class ReadOnlyRawBlockDevice(private val inner: RawBlockDevice) : RawBlockDevice {
    override val blockSize: Int get() = inner.blockSize
    override val blockCount: Long get() = inner.blockCount
    override val reservedBlocks: List<LongRange> get() = inner.reservedBlocks

    override fun readBlocks(startBlock: Long, blockCount: Int): ByteArray = inner.readBlocks(startBlock, blockCount)

    override fun writeBlocks(startBlock: Long, data: ByteArray) {
        throw IOException("volume is mounted read-only")
    }

    override fun close() {}
}
