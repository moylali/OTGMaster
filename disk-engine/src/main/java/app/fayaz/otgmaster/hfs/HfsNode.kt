package app.fayaz.otgmaster.hfs

/**
 * One directory entry as libfshfs reported it.
 *
 * [id] is the HFS+ catalog node ID (the root folder is 2), and is all the native
 * side needs to find the file again. Times are milliseconds since the epoch.
 */
class HfsNode(
    val id: Long,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val createdAt: Long,
    val lastModified: Long,
    val lastAccessed: Long,
)
