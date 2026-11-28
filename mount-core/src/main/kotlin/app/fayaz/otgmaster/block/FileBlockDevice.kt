package app.fayaz.otgmaster.block

import java.io.File
import java.io.RandomAccessFile

/**
 * A disk image, or a block device node, as a [RawBlockDevice].
 *
 * [writeThrough] opens it O_DSYNC ("rwd"), so each write has reached the device when it
 * returns, as a write over USB has. The app opens the emulator's drive, /dev/block/sda, this
 * way. Opened plainly, its writes sat in the emulator kernel's page cache, written back after
 * 30 s, and the E2E cases that pull the drive (QEMU device_del) sooner lost them: the backup
 * backup_due_prompt made and read back never reached the image, and once the writeback had
 * reached the FAT but not the directories, fsck.fat reclaimed 2304 clusters no file owned
 * (f264b64, 2026-11-28). Host tests on image files keep the faster buffered writes.
 */
class FileBlockDevice(file: File, writeThrough: Boolean = false) : RawBlockDevice {
    private val randomAccessFile = RandomAccessFile(file, if (writeThrough) "rwd" else "rw")
    
    override val blockSize: Int = 512
    override val blockCount: Long = run {
        var count = randomAccessFile.length() / blockSize
        if (count == 0L) {
            try {
                val sysfsSize = File("/sys/class/block/${file.name}/size").readText().trim().toLong()
                count = sysfsSize
            } catch (e: Exception) {
                count = 20480L // 10MB default for test images
            }
        }
        count
    }

    override fun readBlocks(startBlock: Long, blockCount: Int): ByteArray {
        val buffer = ByteArray(blockCount * blockSize)
        randomAccessFile.seek(startBlock * blockSize)
        randomAccessFile.readFully(buffer)
        return buffer
    }

    override fun writeBlocks(startBlock: Long, data: ByteArray) {
        randomAccessFile.seek(startBlock * blockSize)
        randomAccessFile.write(data)
    }

    override fun close() {
        randomAccessFile.close()
    }
}
