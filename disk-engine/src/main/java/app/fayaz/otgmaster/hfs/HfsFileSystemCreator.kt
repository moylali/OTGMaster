package app.fayaz.otgmaster.hfs

import app.fayaz.otgmaster.block.ByteDriverRawView
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.block.ReadOnlyRawBlockDevice
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.fs.FileSystem
import me.jahnen.libaums.core.fs.FileSystemCreator
import me.jahnen.libaums.core.partition.PartitionTableEntry

/**
 * libaums' hook for HFS+ and HFSX, and [mount] for DiskMounter's direct route (F3). It accepts
 * a volume whose header at byte 1024 says "H+" or "HX". HFS+ is always read-only: the device it
 * is handed refuses every write.
 */
class HfsFileSystemCreator : FileSystemCreator {

    /** The libaums factory route, over the byte device's blocks. */
    override fun read(entry: PartitionTableEntry, blockDevice: BlockDeviceDriver): FileSystem? =
        mount(ByteDriverRawView(blockDevice))

    companion object {
        /** The HFS+ or HFSX volume on [device], read-only; null when it is not one. */
        fun mount(device: RawBlockDevice): HfsFileSystem? {
            if (HfsFileSystem.header(device) == null) return null
            return HfsFileSystem.mount(ReadOnlyRawBlockDevice(device))
        }
    }
}
