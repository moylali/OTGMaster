package app.fayaz.otgmaster.block

import me.jahnen.libaums.core.driver.BlockDeviceDriver
import java.nio.ByteBuffer

/**
 * A libaums byte device seen as raw blocks: what each filesystem creator built inline when
 * libaums' FileSystemFactory was the only way in. It is kept for the factory route
 * ([app.fayaz.otgmaster.disk.DiskMounter.mountThroughFactory]), which the parity tests
 * compare the direct route against. Closing it closes nothing.
 */
class ByteDriverRawView(private val blockDevice: BlockDeviceDriver) : RawBlockDevice {
    override val blockSize: Int = blockDevice.blockSize
    override val blockCount: Long = blockDevice.blocks

    override fun readBlocks(startBlock: Long, blockCount: Int): ByteArray {
        val bytes = ByteArray(blockCount * blockSize)
        blockDevice.read(startBlock * blockSize, ByteBuffer.wrap(bytes))
        return bytes
    }

    override fun writeBlocks(startBlock: Long, data: ByteArray) {
        blockDevice.write(startBlock * blockSize, ByteBuffer.wrap(data))
    }

    override fun close() {}
}
