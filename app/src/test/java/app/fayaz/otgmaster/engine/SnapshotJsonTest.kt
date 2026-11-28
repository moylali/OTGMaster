package app.fayaz.otgmaster.engine

import app.fayaz.otgmaster.veracrypt.ContainerType
import app.fayaz.otgmaster.veracrypt.VolumeCandidate
import org.junit.Assert.assertEquals
import org.junit.Test

/** What crosses the engine's door comes out as it went in, nulls and all (2b step 2, slice 4). */
class SnapshotJsonTest {
    private val full = DriveSnapshot(
        id = "75ae54f70f", name = "PNY · Partition 1 (75ae54f70f)", sourceDeviceName = "5451:4102:071C",
        sourceDeviceDisplayName = "PNY USB 3.2.1 FD", isPlain = false, partitionLabel = "Partition 1",
        filesystemName = "ext2", containerType = ContainerType.LUKS1, readOnlyReason = "ext2 is read-only",
        isHiddenOrOuter = true, volumeTypeLabel = "Outer", partitionKey = "5451:4102:071C@2048",
        isBackup = false, browseOnly = false, needsJournalRecovery = true, canRecover = true,
        formatBlocker = DriveSnapshot.BLOCK_READ_ONLY, encryptBlocker = DriveSnapshot.BLOCK_SECTOR, partitionBytes = 5_598_000_000L,
    )
    private val sparse = full.copy(id = "b", sourceDeviceName = null, sourceDeviceDisplayName = null, isPlain = true,
        containerType = null, readOnlyReason = null, isHiddenOrOuter = false, volumeTypeLabel = null,
        isBackup = true, browseOnly = true, needsJournalRecovery = false, formatBlocker = null, encryptBlocker = null, partitionBytes = 0)

    @Test
    fun `drives round trip, with and without their optional values`() {
        val list = listOf(full, sparse)
        assertEquals(list, SnapshotJson.drives(SnapshotJson.drives(list)))
    }

    @Test
    fun `devices round trip with their partitions, an APFS volume and an unknown size`() {
        val d = DeviceSnapshot("qemu:/dev/block/sda", "QEMU test disk", listOf(
            VolumeCandidate("Partition 1", 2048, 100, ContainerType.VERACRYPT),
            VolumeCandidate("Data", 4096, null, ContainerType.APFS, apfsVolume = 2),
        ), hiddenPartitions = 1, connection = 123456)
        assertEquals(listOf(d), SnapshotJson.devices(SnapshotJson.devices(listOf(d))))
    }

    @Test
    fun `nothing mounted is an empty list`() {
        assertEquals(emptyList<DriveSnapshot>(), SnapshotJson.drives(SnapshotJson.drives(emptyList())))
    }
}
