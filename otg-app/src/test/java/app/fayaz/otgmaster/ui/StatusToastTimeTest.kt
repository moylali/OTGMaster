package app.fayaz.otgmaster.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusToastTimeTest {
    @Test fun `a short note keeps 2,5 s`() = assertEquals(2500L, toastMillis("Mounted: SanDisk"))
    @Test fun `a long explanation gets time to be read`() = assertEquals(9500L, toastMillis("x".repeat(180)))
    @Test fun `no toast stays past 10 s`() = assertEquals(10_000L, toastMillis("x".repeat(1000)))
}
