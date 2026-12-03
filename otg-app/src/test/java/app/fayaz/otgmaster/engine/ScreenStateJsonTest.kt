package app.fayaz.otgmaster.engine

import app.fayaz.otgmaster.DisconnectEvent
import app.fayaz.otgmaster.DisconnectedDrive
import app.fayaz.otgmaster.ui.DriveOperation
import app.fayaz.otgmaster.veracrypt.ContainerType
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the main screen watches of the engine (5c) survives the crossing. */
class ScreenStateJsonTest {
    @Test
    fun `an idle engine round trips`() {
        val s = ScreenState()
        assertEquals(s, ScreenStateJson.decode(ScreenStateJson.encode(s)))
    }

    @Test
    fun `a busy engine round trips, with an operation, waits and disconnects`() {
        val e1 = DisconnectEvent(1_795_000_000_000L, 41, externalPower = false)
        val e2 = DisconnectEvent(1_794_000_000_000L, null, externalPower = true)
        val s = ScreenState(
            unlockingPartitions = setOf("5451:4102:071C@2048", "qemu:/dev/block/sda@4096"),
            devicesVersion = 17, usbHint = 0x7f120042,
            driveOperation = DriveOperation("Encrypting PNY · Partition 9", "Writing 3.1 of 5.5 GB", 0.56f),
            pendingEjects = setOf("5451:4102:071C"), pendingUnmounts = setOf("75ae54f70f"),
            disconnectedDrives = listOf(
                DisconnectedDrive("5451:4102:071C#2048", "PNY · Partition 1", "ext2", ContainerType.LUKS1, e1),
                DisconnectedDrive("x#Partition 2", "Card · Partition 2", "exFAT", null, e2),
            ),
            disconnectHistory = mapOf("5451:4102:071C#2048" to listOf(e1, e2), "x#Partition 2" to listOf(e2)),
            benchmarkRunning = true,
            sessionPartitions = mapOf("5451:4102:071C" to 2048L, "qemu:/dev/block/sda" to 0L),
        )
        assertEquals(s, ScreenStateJson.decode(ScreenStateJson.encode(s)))
        val done = s.copy(driveOperation = DriveOperation("Format", "Done", null, finished = true, error = "IOException: gone"))
        assertEquals(done, ScreenStateJson.decode(ScreenStateJson.encode(done)))
    }
}
