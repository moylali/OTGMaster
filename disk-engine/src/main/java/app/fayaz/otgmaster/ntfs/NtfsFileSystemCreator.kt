package app.fayaz.otgmaster.ntfs

import app.fayaz.otgmaster.block.ByteDriverRawView
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.block.ReadOnlyBlockDeviceDriver
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.fs.FileSystem
import me.jahnen.libaums.core.fs.FileSystemCreator
import me.jahnen.libaums.core.partition.PartitionTableEntry

/** The libntfs-3g driver's entry for libaums' FileSystemFactory, and [mount] for the direct route. */
class NtfsFileSystemCreator : FileSystemCreator {

    /** The libaums factory route: [mount] over the byte device's blocks. */
    override fun read(entry: PartitionTableEntry, blockDevice: BlockDeviceDriver): FileSystem? =
        mount(ByteDriverRawView(blockDevice), readOnly = blockDevice is ReadOnlyBlockDeviceDriver)

    companion object {
        /**
         * NTFS on [device], or null if its boot sector has no NTFS signature. A volume that has
         * the signature but will not mount throws, so the caller's log says why NTFS would not
         * mount instead of falling through to "unrecognised filesystem".
         */
        fun mount(device: RawBlockDevice, readOnly: Boolean): FileSystem? {
            if (!NtfsFileSystem.hasNtfsSignature(device.readBlocks(0, 1))) return null
            return NtfsFileSystem.mount(device, readOnly = readOnly)
        }
    }
}
