package app.fayaz.otgmaster.engine

import app.fayaz.otgmaster.UsbDeviceCandidate
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.veracrypt.ContainerType
import app.fayaz.otgmaster.veracrypt.VolumeCandidate
import org.junit.Assert.assertEquals
import org.junit.Test

/** Auto mount's choice, moved from MainActivity to the engine unchanged (2b step 2, slice 3d). */
class AutoMountChoiceTest {
    private object NoDevice : RawBlockDevice {
        override val blockSize = 512
        override val blockCount = 0L
        override fun readBlocks(startBlock: Long, blockCount: Int) = ByteArray(0)
        override fun writeBlocks(startBlock: Long, data: ByteArray) {}
        override fun close() {}
    }

    private fun drive(key: String, vararg starts: Long) = UsbDeviceCandidate(
        key, key, NoDevice, starts.map { VolumeCandidate("p$it", it, 100, ContainerType.LUKS2) }, emptyList(), 0)

    private val a = drive("a", 2048, 4096)
    private val b = drive("b", 2048)
    /** Saved passwords: a's second partition only, and b's. */
    private val saved = setOf("a" to 4096L, "b" to 2048L)

    private fun choose(
        candidates: List<UsbDeviceCandidate> = listOf(a, b),
        enabled: Boolean = true,
        excluded: Set<String> = emptySet(),
        attempted: Set<String> = emptySet(),
        manuallyUnmounted: Set<String> = emptySet(),
        sessionKeys: Set<String> = emptySet(),
    ) = AutoMountChoice.choose(candidates, enabled, excluded, attempted, manuallyUnmounted, sessionKeys) { k, s -> (k to s) in saved }
        .map { it.deviceName }

    @Test
    fun `drives with a saved password on any partition are chosen`() {
        assertEquals(listOf("a", "b"), choose())
        assertEquals(emptyList<String>(), choose(candidates = listOf(drive("c", 2048))))
    }

    @Test
    fun `nothing is chosen with auto mount off`() {
        assertEquals(emptyList<String>(), choose(enabled = false))
    }

    @Test
    fun `tried, unmounted by hand, typed this session or excluded drives are left alone`() {
        assertEquals(listOf("b"), choose(attempted = setOf("a")))
        assertEquals(listOf("a"), choose(manuallyUnmounted = setOf("b")))
        assertEquals(listOf("b"), choose(sessionKeys = setOf("a")))
        assertEquals(listOf("a"), choose(excluded = setOf("b")))
    }
}
