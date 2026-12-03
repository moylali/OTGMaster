package app.fayaz.otgmaster.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.fayaz.otgmaster.MountedDrive
import app.fayaz.otgmaster.OtgMasterState
import app.fayaz.otgmaster.backup.Format
import app.fayaz.otgmaster.backup.Paths
import app.fayaz.otgmaster.backup.SafFileTree
import app.fayaz.otgmaster.provider.VeraCryptDocumentProvider
import app.fayaz.otgmaster.recovery.DeletedFile
import app.fayaz.otgmaster.recovery.ExFatRecovery
import app.fayaz.otgmaster.recovery.FatRecovery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * "Recover deleted files…" in the engine (2b step 2, slice 5a). The dialog used to hold the
 * mounted drive's block device and run the scan, the previews and the copies itself, which a
 * screen in ":ui" cannot: the device is the engine's. Now the dialog opens a session by drive id
 * ([start]) and asks through the door for its state, the list, a preview, and the copy to a
 * folder it picked; everything that reads the drive runs here, under the drive's provider lock as
 * before. Nothing is written to the partition being recovered.
 */
object RecoveryJobs {
    /** Extensions a preview is made for; the dialog's kind filters use the same set. */
    val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")

    private const val MAX_PDF_BYTES = 20L * 1024 * 1024
    private const val EXIF_BYTES = 128L * 1024
    private const val MAX_DECODE_BYTES = 16L * 1024 * 1024
    private const val THUMB_PX = 160

    fun canRecover(drive: MountedDrive): Boolean =
        drive.blockDevice != null && (drive.filesystemName.equals("FAT32", true) || drive.filesystemName.equals("exFAT", true))

    private interface Scanner {
        fun scan(cancel: () -> Boolean, progress: (Int, Int) -> Unit): List<DeletedFile>
        fun read(f: DeletedFile, out: OutputStream, limit: Long = Long.MAX_VALUE)
    }

    private fun scannerFor(drive: MountedDrive): Scanner {
        val dev = drive.blockDevice ?: throw IllegalStateException("no block device")
        return if (drive.filesystemName.equals("exFAT", true)) ExFatRecovery(dev).let { r ->
            object : Scanner {
                override fun scan(cancel: () -> Boolean, progress: (Int, Int) -> Unit) = r.scan(cancel, progress)
                override fun read(f: DeletedFile, out: OutputStream, limit: Long) = r.read(f, out, limit)
            }
        } else FatRecovery(dev).let { r ->
            object : Scanner {
                override fun scan(cancel: () -> Boolean, progress: (Int, Int) -> Unit) = r.scan(cancel, progress)
                override fun read(f: DeletedFile, out: OutputStream, limit: Long) = r.read(f, out, limit)
            }
        }
    }

    /** What a session has got to; the dialog shows it. */
    data class State(
        val folders: Int = 0,
        val found: Int = 0,
        /** The scan has finished; [RecoveryJobs.files] has the list. */
        val scanned: Boolean = false,
        val stopped: Boolean = false,
        val error: String? = null,
        /** Copying file [copyIndex] of [copyTotal]. */
        val copying: Boolean = false,
        val copyIndex: Int = 0,
        val copyTotal: Int = 0,
        /** The last copy: how many of how many reached which folder. */
        val copied: Copied? = null,
    )

    data class Copied(val ok: Int, val total: Int, val folder: String)

    private class Session(val driveId: String, val driveName: String, val scanner: Result<Scanner>) {
        val cancel = AtomicBoolean(false)
        @Volatile var state = State()
        @Volatile var files: List<DeletedFile>? = null
        val lockId get() = "$driveId:/"
    }

    private val sessions = ConcurrentHashMap<String, Session>()

    /** Opens a session on drive [driveId] and starts its scan; null when that drive is not mounted. */
    fun start(driveId: String): String? {
        val drive = OtgMasterState.mountedDrives.firstOrNull { it.id == driveId } ?: return null
        val token = java.util.UUID.randomUUID().toString()
        val s = Session(driveId, drive.name, runCatching { scannerFor(drive) })
        sessions[token] = s
        OtgMasterState.appScope.launch(Dispatchers.IO) {
            val result = runCatching {
                VeraCryptDocumentProvider.onDrive(s.lockId, "recover-scan") {
                    var last = 0L
                    s.scanner.getOrThrow().scan({ s.cancel.get() }) { folders, found ->
                        val now = System.currentTimeMillis()
                        if (now - last > 200) { last = now; s.state = s.state.copy(folders = folders, found = found) }
                    }
                }
            }
            result.onSuccess { list ->
                s.files = list
                s.state = s.state.copy(scanned = true, found = list.size)
                OtgMasterState.log("Recovery scan of ${s.driveName}: ${list.size} deleted file(s), " +
                    "${list.count { it.state == DeletedFile.State.RECOVERABLE }} recoverable")
            }.onFailure {
                if (it is java.util.concurrent.CancellationException) {
                    s.state = s.state.copy(stopped = true)
                    OtgMasterState.log("Recovery scan of ${s.driveName} stopped after ${s.state.folders} folder(s)")
                } else {
                    s.state = s.state.copy(error = "${it.javaClass.simpleName}: ${it.message}")
                    OtgMasterState.logFailure("recovery", "Recovery scan of ${s.driveName} failed", it)
                }
            }
        }
        return token
    }

    fun state(token: String): State? = sessions[token]?.state

    /** The deleted files the scan found, once it has finished. */
    fun files(token: String): List<DeletedFile>? = sessions[token]?.files

    /** Stops the scan, or the copy, at the next file. */
    fun cancel(token: String) { sessions[token]?.cancel?.set(true) }

    /** The dialog closed: stops what runs and forgets the session. */
    fun close(token: String) { sessions.remove(token)?.cancel?.set(true) }

    /**
     * A small preview of the deleted photo or PDF at [path], as PNG bytes, read from the drive
     * without writing to it: the EXIF thumbnail a camera stores in the first few kilobytes when
     * there is one, else the whole file decoded at a reduced size (photos up to
     * [MAX_DECODE_BYTES] only); a PDF's first page. Null when there is none. Blocking.
     */
    fun thumbnail(context: Context, token: String, path: String): ByteArray? {
        val s = sessions[token] ?: return null
        val scanner = s.scanner.getOrNull() ?: return null
        val f = s.files?.firstOrNull { it.path == path } ?: return null
        val bmp = runCatching { thumbnailOf(scanner, f, s.lockId, context.cacheDir) }.getOrNull() ?: return null
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun ext(path: String) = path.substringAfterLast('.', "").lowercase()

    private fun thumbnailOf(scanner: Scanner, f: DeletedFile, lockId: String, cacheDir: java.io.File): Bitmap? {
        if (f.state == DeletedFile.State.OVERWRITTEN || f.size == 0L) return null
        if (ext(f.path) == "pdf") return pdfThumbnail(scanner, f, lockId, cacheDir)
        if (ext(f.path) !in IMAGE_EXT) return null
        fun bytes(limit: Long) = ByteArrayOutputStream().also { o ->
            VeraCryptDocumentProvider.onDrive(lockId, "recover-thumb") { scanner.read(f, o, limit) }
        }.toByteArray()
        val head = bytes(EXIF_BYTES)
        runCatching {
            android.media.ExifInterface(java.io.ByteArrayInputStream(head)).thumbnailBitmap
        }.getOrNull()?.let { return it }
        if (f.size > MAX_DECODE_BYTES) return null
        val all = if (f.size <= EXIF_BYTES) head else bytes(f.size)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(all, 0, all.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= THUMB_PX && bounds.outHeight / (sample * 2) >= THUMB_PX) sample *= 2
        return BitmapFactory.decodeByteArray(all, 0, all.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /**
     * Page 1 of a deleted PDF. Android's renderer needs a seekable file, so the PDF is copied
     * into the app's private cache (never to the drive), rendered, and the copy deleted.
     */
    private fun pdfThumbnail(scanner: Scanner, f: DeletedFile, lockId: String, cacheDir: java.io.File): Bitmap? {
        if (f.size > MAX_PDF_BYTES) return null
        val tmp = java.io.File.createTempFile("recover", ".pdf", cacheDir)
        try {
            tmp.outputStream().use { o -> VeraCryptDocumentProvider.onDrive(lockId, "recover-thumb") { scanner.read(f, o) } }
            android.os.ParcelFileDescriptor.open(tmp, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                android.graphics.pdf.PdfRenderer(pfd).use { r ->
                    if (r.pageCount == 0) return null
                    r.openPage(0).use { page ->
                        val scale = THUMB_PX.toFloat() / maxOf(page.width, page.height)
                        val bmp = Bitmap.createBitmap(maxOf(1, (page.width * scale).toInt()), maxOf(1, (page.height * scale).toInt()), Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        return bmp
                    }
                }
            }
        } finally {
            tmp.delete()
        }
    }

    /**
     * Copies the files at [paths] into a new dated folder in the tree [target] the dialog picked
     * (the app holds its grant, in either process), and returns at once; [state] follows it.
     * False when the session is gone or a copy already runs.
     */
    fun recover(context: Context, token: String, paths: List<String>, target: Uri): Boolean {
        val s = sessions[token] ?: return false
        if (s.state.copying) return false
        val wanted = paths.toSet()
        val chosen = s.files.orEmpty().filter { it.path in wanted }
        s.state = s.state.copy(copying = true, copyIndex = 0, copyTotal = chosen.size, copied = null)
        val resolver = context.applicationContext.contentResolver
        Thread {
            val tree = SafFileTree(resolver, target)
            val folder = "Recovered ${Format.dateTime(System.currentTimeMillis()).replace(':', '.')}"
            var ok = 0
            val failed = ArrayList<String>()
            for ((i, f) in chosen.withIndex()) {
                if (s.cancel.get()) break
                s.state = s.state.copy(copyIndex = i + 1)
                runCatching {
                    tree.openWrite(Paths.join(folder, f.path)).use { out ->
                        VeraCryptDocumentProvider.onDrive(s.lockId, "recover-read") { s.scanner.getOrThrow().read(f, out) }
                    }
                }.onSuccess { ok++ }.onFailure { failed += f.path; OtgMasterState.logFailure("recovery", "Recovering a file failed", it) }
            }
            OtgMasterState.log("Recovered $ok of ${chosen.size} file(s) from ${s.driveName} to $folder" +
                if (failed.isNotEmpty()) "; ${failed.size} failed" else "")
            s.state = s.state.copy(copying = false, copied = Copied(ok, chosen.size, folder))
        }.start()
        return true
    }
}

/** [RecoveryJobs]' state and list as they cross the door. */
object RecoveryJson {
    fun state(s: RecoveryJobs.State): String = JSONObject()
        .put("folders", s.folders).put("found", s.found).put("scanned", s.scanned).put("stopped", s.stopped)
        .put("error", s.error ?: JSONObject.NULL)
        .put("copying", s.copying).put("copyIndex", s.copyIndex).put("copyTotal", s.copyTotal)
        .put("copied", s.copied?.let { JSONObject().put("ok", it.ok).put("total", it.total).put("folder", it.folder) } ?: JSONObject.NULL)
        .toString()

    fun state(text: String): RecoveryJobs.State {
        val o = JSONObject(text)
        return RecoveryJobs.State(
            folders = o.getInt("folders"), found = o.getInt("found"), scanned = o.getBoolean("scanned"),
            stopped = o.getBoolean("stopped"), error = if (o.isNull("error")) null else o.getString("error"),
            copying = o.getBoolean("copying"), copyIndex = o.getInt("copyIndex"), copyTotal = o.getInt("copyTotal"),
            copied = if (o.isNull("copied")) null else o.getJSONObject("copied").let {
                RecoveryJobs.Copied(it.getInt("ok"), it.getInt("total"), it.getString("folder"))
            },
        )
    }

    fun files(list: List<DeletedFile>): String = JSONArray(list.map { f ->
        JSONObject().put("path", f.path).put("size", f.size).put("firstCluster", f.firstCluster).put("state", f.state.name)
            .put("modified", f.modifiedMillis ?: JSONObject.NULL).put("contiguous", f.contiguous)
    }).toString()

    fun files(text: String): List<DeletedFile> {
        val a = JSONArray(text)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            DeletedFile(o.getString("path"), o.getLong("size"), o.getLong("firstCluster"),
                DeletedFile.State.valueOf(o.getString("state")),
                if (o.isNull("modified")) null else o.getLong("modified"), o.getBoolean("contiguous"))
        }
    }
}
