package app.fayaz.otgmaster.disk

import app.fayaz.otgmaster.apfs.ApfsFileSystem
import app.fayaz.otgmaster.apfs.ApfsFileSystemCreator
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.block.RawBlockDeviceAdapter
import app.fayaz.otgmaster.block.ReadOnlyBlockDeviceDriver
import app.fayaz.otgmaster.block.ReadOnlyRawBlockDevice
import app.fayaz.otgmaster.exfat.ExFatFileSystemCreator
import app.fayaz.otgmaster.ext4.Ext4FileSystemCreator
import app.fayaz.otgmaster.hfs.HfsFileSystemCreator
import app.fayaz.otgmaster.ntfs.NtfsFileSystemCreator
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.driver.ByteBlockDevice
import me.jahnen.libaums.core.fs.FileSystem
import me.jahnen.libaums.core.fs.FileSystemFactory
import me.jahnen.libaums.core.fs.fat32.Fat32FileSystem
import me.jahnen.libaums.core.partition.PartitionTableEntry

/**
 * Mounts the filesystem on a device with the engine's drivers (architecture proposal, F3).
 *
 * [mount] dispatches directly. exFAT, ext2/3/4, NTFS, APFS and HFS+ read the (cached, decrypted) raw
 * device they are given, block for block. Before, each read went raw → libaums byte device →
 * raw again, through FileSystemFactory. Only FAT32 still goes through libaums' byte adapter,
 * because its driver is libaums' own and reads bytes.
 *
 * The order is the factory's: FAT32, exFAT, ext, NTFS, APFS, HFS+. Each driver keeps its own way of
 * declining. FAT32, exFAT, ext and HFS+ return nothing, so the next one is tried. NTFS and APFS
 * throw once their signature matched, so the caller can log why that volume would not mount.
 *
 * Read-only is enforced twice. The driver mounts read-only, so it skips housekeeping writes
 * (exFAT's dirty flag, ext's journal and orphan handling). And the device itself refuses every
 * write, for the whole mount: [ReadOnlyRawBlockDevice] on the raw route,
 * [ReadOnlyBlockDeviceDriver] on FAT32's byte route, which has no read-only mode of its own.
 *
 * [mountThroughFactory] is the route this replaced, kept so tests can compare the two.
 */
object DiskMounter {

    private var registered = false

    /** The creators this object has registered with libaums: 5, however often it is asked. */
    @Volatile
    internal var registrations = 0
        private set

    /** Registers the engine's drivers with libaums, the first time only (for [mountThroughFactory]). */
    @Synchronized
    fun ensureRegistered() {
        if (registered) return
        FileSystemFactory.registerFileSystem(ExFatFileSystemCreator(), 1)
        FileSystemFactory.registerFileSystem(Ext4FileSystemCreator(), 2)
        FileSystemFactory.registerFileSystem(NtfsFileSystemCreator(), 2)
        FileSystemFactory.registerFileSystem(ApfsFileSystemCreator(), 2)
        FileSystemFactory.registerFileSystem(HfsFileSystemCreator(), 2)
        registrations += 5
        registered = true
    }

    /**
     * The filesystem on [device], from the first driver that accepts it. With [readOnly],
     * nothing is written to [device] by the mount, by reads, or at unmount.
     *
     * [device] is not closed by the mount or by the filesystem; its owner closes it.
     *
     * @throws FileSystemFactory.UnsupportedFileSystemException if no driver accepts it
     */
    fun mount(device: RawBlockDevice, readOnly: Boolean): FileSystem {
        fat32(device, readOnly)?.let { return it }
        val raw = if (readOnly) ReadOnlyRawBlockDevice(device) else device
        ExFatFileSystemCreator.mount(raw, readOnly)?.let { return it }
        Ext4FileSystemCreator.mount(raw, readOnly)?.let { return it }
        NtfsFileSystemCreator.mount(raw, readOnly)?.let { return it }
        if (ApfsFileSystem.hasSignature(raw.readBlocks(0, 1))) return ApfsFileSystemCreator.mount(raw, password = null)
        HfsFileSystemCreator.mount(raw)?.let { return it }
        throw FileSystemFactory.UnsupportedFileSystemException()
    }

    /**
     * APFS volume [volumeIndex] on [device], unlocked with [password] when it is encrypted.
     * Always read-only.
     */
    fun mountApfs(device: RawBlockDevice, password: String?, volumeIndex: Int = 0): ApfsFileSystem =
        ApfsFileSystemCreator.mount(device, password, volumeIndex)

    /** libaums' FAT32 over the byte adapter, or null when [device] is not FAT32. */
    private fun fat32(device: RawBlockDevice, readOnly: Boolean): FileSystem? {
        val blocks = device as? BlockDeviceDriver ?: RawBlockDeviceAdapter(device)
        val bytes = ByteBlockDevice(blocks)
        return Fat32FileSystem.read(if (readOnly) ReadOnlyBlockDeviceDriver(bytes) else bytes)
    }

    /**
     * The route [mount] replaced: libaums' FileSystemFactory over a byte device, with the
     * engine's creators registered once. Kept for the parity tests.
     *
     * @throws FileSystemFactory.UnsupportedFileSystemException if no driver accepts it
     */
    fun mountThroughFactory(device: BlockDeviceDriver): FileSystem {
        ensureRegistered()
        return FileSystemFactory.createFileSystem(PartitionTableEntry(0, 0, 0), device)
    }
}
