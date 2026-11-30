package app.fayaz.otgmaster.exfat

import app.fayaz.otgmaster.block.ByteDriverRawView
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.block.ReadOnlyBlockDeviceDriver
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.fs.FileSystem
import me.jahnen.libaums.core.fs.FileSystemCreator
import me.jahnen.libaums.core.partition.PartitionTableEntry

class ExFatFileSystemCreator : FileSystemCreator {
    /** The libaums factory route: [mount] over the byte device's blocks. */
    override fun read(entry: PartitionTableEntry, blockDevice: BlockDeviceDriver): FileSystem? =
        mount(ByteDriverRawView(blockDevice), readOnly = blockDevice is ReadOnlyBlockDeviceDriver)

    companion object {
        /**
         * exFAT on [device], or null if its boot sector is not exFAT's or libexfat refused it
         * (the reason is in the engine log). [readOnly] mounts with libexfat's `ro`, which
         * also skips the volume-dirty flag it would otherwise write.
         */
        fun mount(device: RawBlockDevice, readOnly: Boolean): FileSystem? {
            try {
                // "EXFAT   " starts at offset 3 of the boot sector.
                val boot = device.readBlocks(0, 1)
                if (String(boot, 3, 8, Charsets.ISO_8859_1) != "EXFAT   ") return null

                ExFatNative.takeMessages()  // drop anything left from an earlier volume
                val exfatPtr = ExFatNative.mount(device, readOnly)
                val mode = if (readOnly) "read-only mount" else "read-write mount"
                ExFatNative.reportMessages(mode)
                if (exfatPtr == 0L) {
                    app.fayaz.otgmaster.core.EngineLog.log("exFAT: libexfat refused the $mode (reason above, if it gave one)")
                    return null
                }
                return ExFatFileSystem(device, exfatPtr, readOnly)
            } catch (e: Exception) {
                e.printStackTrace()
                // Swallowed here, so the caller only knew "no filesystem accepted it".
                app.fayaz.otgmaster.core.EngineLog.log("exFAT: mount failed: ${e.javaClass.simpleName}: ${e.message}" +
                    (e.cause?.let { " (cause: ${it.javaClass.simpleName}: ${it.message})" } ?: ""))
                ExFatNative.reportMessages("mount")
                return null
            }
        }
    }
}
