package app.fayaz.otgmaster.apfs

import app.fayaz.otgmaster.block.ByteDriverRawView
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.block.ReadOnlyRawBlockDevice
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.fs.FileSystem
import me.jahnen.libaums.core.fs.FileSystemCreator
import me.jahnen.libaums.core.partition.PartitionTableEntry

/**
 * The libfsapfs driver's entry for libaums' FileSystemFactory, for plain APFS, and [mount] for
 * the direct route.
 *
 * An encrypted volume needs its password, which the factory has no way to pass, so the unlock
 * form mounts those through [mount] directly. Through the factory an encrypted volume fails
 * with [ApfsFileSystem.WrongPasswordException], which says so. APFS is always read-only: the
 * device it is handed refuses every write.
 */
class ApfsFileSystemCreator : FileSystemCreator {

    /** The libaums factory route: a plain volume over the byte device's blocks. */
    override fun read(entry: PartitionTableEntry, blockDevice: BlockDeviceDriver): FileSystem? {
        val view = ByteDriverRawView(blockDevice)
        if (!ApfsFileSystem.hasSignature(view.readBlocks(0, 1))) return null
        return mount(view, password = null)
    }

    companion object {
        /** APFS volume [volumeIndex] of the container on [device], read-only. */
        fun mount(device: RawBlockDevice, password: String?, volumeIndex: Int = 0): ApfsFileSystem =
            ApfsFileSystem.mount(ReadOnlyRawBlockDevice(device), password, volumeIndex)
    }
}
