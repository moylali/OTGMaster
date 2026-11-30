package app.fayaz.otgmaster.ext4

import app.fayaz.otgmaster.block.ByteDriverRawView
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.block.ReadOnlyBlockDeviceDriver
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.fs.FileSystem
import me.jahnen.libaums.core.fs.FileSystemCreator
import me.jahnen.libaums.core.partition.PartitionTableEntry

/**
 * The ext2/3/4 driver's entry for libaums' FileSystemFactory, and [mount] for the direct route.
 *
 * Detection: reads the first 4 sectors (covering the superblock at offset 1024) and checks
 * for the ext magic 0xEF53.
 */
class Ext4FileSystemCreator : FileSystemCreator {

    /** The libaums factory route: [mount] over the byte device's blocks. */
    override fun read(entry: PartitionTableEntry, blockDevice: BlockDeviceDriver): FileSystem? =
        mount(ByteDriverRawView(blockDevice), readOnly = blockDevice is ReadOnlyBlockDeviceDriver)

    companion object {
        /** ext2/3/4 on [device], or null if it has no ext superblock or would not mount (logged). */
        fun mount(device: RawBlockDevice, readOnly: Boolean): FileSystem? = try {
            if (!Ext4FileSystem.hasExtMagic(device.readBlocks(0, 4))) null
            else Ext4FileSystem.create(device, readOnly = readOnly)
        } catch (e: Exception) {
            android.util.Log.e("Ext4", "Failed to mount ext filesystem", e)
            // Swallowed here, so the caller only knew "no filesystem accepted it".
            app.fayaz.otgmaster.core.EngineLog.log("ext: mount failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }
}
