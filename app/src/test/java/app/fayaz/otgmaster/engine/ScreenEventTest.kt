package app.fayaz.otgmaster.engine

import app.fayaz.otgmaster.veracrypt.ContainerType
import app.fayaz.otgmaster.veracrypt.VolumeCandidate
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the engine tells the screen crosses the door as it went in, in order (2b step 2, slice 4h). */
class ScreenEventTest {
    @Test
    fun `every kind of event round trips, in order`() {
        val device = DeviceSnapshot("5451:4102:071C", "PNY USB 3.2.1 FD",
            listOf(VolumeCandidate("Partition 1", 2048, 100, ContainerType.LUKS1)), hiddenPartitions = 2, connection = 7)
        val events = listOf(
            ScreenEvent.Toast("Unmounted: PNY · Partition 1", true),
            ScreenEvent.DrivesChanged,
            ScreenEvent.DevicesChanged,
            ScreenEvent.UsbAttached,
            ScreenEvent.UserPresent,
            ScreenEvent.HiddenProtection("Outer \"quoted\" · 😀"),
            ScreenEvent.DrivesMounted(listOf("75ae54f70f", "b"), listOf("PNY")),
            ScreenEvent.DrivesMounted(listOf("mtp1"), emptyList()),
            ScreenEvent.AutoMount(listOf(device)),
            ScreenEvent.Log("12:00:01 Unlocked. Detecting filesystem…"),
            ScreenEvent.Toast("Mount failed: x", false),
        )
        assertEquals(events, ScreenEvent.decode(ScreenEvent.encode(events)))
    }

    @Test
    fun `no events is an empty list`() {
        assertEquals(emptyList<ScreenEvent>(), ScreenEvent.decode(ScreenEvent.encode(emptyList())))
    }
}
