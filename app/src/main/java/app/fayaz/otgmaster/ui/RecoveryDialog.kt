package app.fayaz.otgmaster.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.fayaz.otgmaster.R
import app.fayaz.otgmaster.backup.Format
import app.fayaz.otgmaster.backup.Paths
import app.fayaz.otgmaster.backup.VolumeInfo
import app.fayaz.otgmaster.engine.DriveSnapshot
import app.fayaz.otgmaster.engine.OtgEngineClient
import app.fayaz.otgmaster.engine.RecoveryJobs
import app.fayaz.otgmaster.recovery.DeletedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Whether [drive]'s filesystem can be scanned for deleted files; null if it can, else why not. */
fun recoveryUnavailable(drive: DriveSnapshot, notSupported: String): String? = if (drive.canRecover) null else notSupported

private val IMAGE_EXT = RecoveryJobs.IMAGE_EXT
private val VIDEO_EXT = setOf("mp4", "mov", "3gp", "mkv", "webm", "avi")
private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus")
private val DOC_EXT = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "ods", "odp", "rtf", "csv", "md")

/** The filter chips: what a person looking for a lost file thinks in. */
private enum class Kind(val label: Int) {
    ALL(R.string.recovery_kind_all), PHOTOS(R.string.recovery_kind_photos), VIDEOS(R.string.recovery_kind_videos),
    DOCUMENTS(R.string.recovery_kind_documents), OTHER(R.string.recovery_kind_other);

    fun matches(path: String): Boolean = when (this) {
        ALL -> true
        PHOTOS -> ext(path) in IMAGE_EXT
        VIDEOS -> ext(path) in VIDEO_EXT
        DOCUMENTS -> ext(path) in DOC_EXT
        OTHER -> ext(path).let { it !in IMAGE_EXT && it !in VIDEO_EXT && it !in DOC_EXT }
    }
}
private fun ext(path: String) = path.substringAfterLast('.', "").lowercase()

/**
 * "Recover deleted files…": lists the files this partition's filesystem has deleted (only
 * those: files still on the drive are browsed in the Files app as usual), with photos
 * previewed, and copies the chosen ones to a folder somewhere else. Nothing is written to
 * this partition: writing here could land on the very clusters being recovered.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RecoveryDialog(drive: DriveSnapshot, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val engine = remember { OtgEngineClient(context) }
    var files by remember { mutableStateOf<List<DeletedFile>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val thumbs = remember { ConcurrentHashMap<String, Bitmap>() }
    var progress by remember { mutableStateOf(0 to 0) }
    var stopped by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(Kind.ALL) }
    // The engine's session (slice 5a): it reads the drive; this asks and shows.
    var token by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { token?.let { t -> Thread { engine.recoveryClose(t) }.start() } } }

    LaunchedEffect(Unit) {
        val t = withContext(Dispatchers.IO) { engine.recoveryStart(drive.id) }
        if (t == null) { error = context.getString(R.string.recovery_not_supported); return@LaunchedEffect }
        token = t
        while (true) {
            val st = withContext(Dispatchers.IO) { engine.recoveryState(t) } ?: break
            progress = st.folders to st.found
            when {
                st.error != null -> { error = st.error; break }
                st.stopped -> { stopped = true; break }
                st.scanned -> {
                    val list = withContext(Dispatchers.IO) { engine.recoveryFiles(t) }.orEmpty()
                    files = list
                    selected = list.filter { it.state == DeletedFile.State.RECOVERABLE }.map { it.path }.toSet()
                    break
                }
            }
            delay(250)
        }
    }

    // A copy under way: its progress, then what it did.
    LaunchedEffect(busy) {
        val t = token ?: return@LaunchedEffect
        while (busy) {
            delay(250)
            val st = withContext(Dispatchers.IO) { engine.recoveryState(t) } ?: break
            if (st.copying) status = context.getString(R.string.recovery_progress, st.copyIndex, st.copyTotal)
            st.copied?.takeIf { !st.copying }?.let {
                status = context.getString(R.string.recovery_done, it.ok, it.total, it.folder)
                busy = false
            }
        }
    }

    val pickTarget = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (VolumeInfo.otgDriveId(uri) == drive.id) {
            status = context.getString(R.string.recovery_same_drive)
            return@rememberLauncherForActivityResult
        }
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        val t = token ?: return@rememberLauncherForActivityResult
        val chosen = files.orEmpty().filter { it.path in selected }.map { it.path }
        busy = true
        Thread { if (!engine.recoveryCopy(t, chosen, uri)) busy = false }.start()
    }

    // Full screen, so a long list and long paths are never cut off.
    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.recovery_title, drive.name), style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f))
                    IconButton(enabled = !busy, onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.close)) }
                }
                val list = files
                when {
                    error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                    stopped -> Text(stringResource(R.string.recovery_stopped))
                    list == null -> {
                        Text(stringResource(R.string.recovery_scanning))
                        Text(stringResource(R.string.recovery_scan_progress, progress.first, progress.second),
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                        TextButton(onClick = { token?.let { t -> Thread { engine.recoveryCancel(t) }.start() } }) { Text(stringResource(R.string.recovery_stop)) }
                    }
                    list.isEmpty() -> {
                        Text(stringResource(R.string.recovery_none), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.recovery_none_why), style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                    else -> {
                        Text(stringResource(R.string.recovery_help), style = MaterialTheme.typography.bodySmall)
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Kind.entries.forEach { k ->
                                val n = list.count { k.matches(it.path) }
                                if (k == Kind.ALL || n > 0) androidx.compose.material3.FilterChip(kind == k, { kind = k },
                                    { Text("${stringResource(k.label)} ($n)") })
                            }
                        }
                        val shown = list.filter { kind.matches(it.path) }
                        val selectable = shown.filter { it.state != DeletedFile.State.OVERWRITTEN }.map { it.path }.toSet()
                        val allOn = selectable.isNotEmpty() && selected.containsAll(selectable)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.recovery_count, selected.size, list.size),
                                style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            TextButton(enabled = !busy, onClick = { selected = if (allOn) selected - selectable else selected + selectable },
                                modifier = Modifier.semantics { contentDescription = "recovery_select_all" }) {
                                Text(stringResource(if (allOn) R.string.recovery_select_none else R.string.recovery_select_all))
                            }
                        }
                        HorizontalDivider()
                        LazyColumn(Modifier.weight(1f)) {
                            items(shown, key = { it.path }) { f ->
                                val canSelect = f.state != DeletedFile.State.OVERWRITTEN
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().clickable(enabled = canSelect && !busy) {
                                        selected = if (f.path in selected) selected - f.path else selected + f.path
                                    }.padding(vertical = 6.dp),
                                ) {
                                    Checkbox(f.path in selected, null, enabled = canSelect)
                                    Preview(f, thumbs, engine, token)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(Paths.name(f.path), style = MaterialTheme.typography.bodyMedium)
                                        Paths.parent(f.path).takeIf { it.isNotEmpty() }?.let {
                                            Text("/$it", style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(listOfNotNull(Format.bytes(f.size), f.modifiedMillis?.let { Format.dateTime(it) },
                                            when (f.state) {
                                                DeletedFile.State.RECOVERABLE -> null
                                                DeletedFile.State.PARTLY_OVERWRITTEN -> stringResource(R.string.recovery_partly)
                                                DeletedFile.State.OVERWRITTEN -> stringResource(R.string.recovery_overwritten)
                                            }).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                status?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                Button(enabled = !busy && selected.isNotEmpty(), onClick = { pickTarget.launch(null) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { contentDescription = "recovery_recover" }) {
                    Text(stringResource(R.string.recovery_recover, selected.size))
                }
            }
        }
    }
}

/** The photo's thumbnail once the engine has read it (cached per path), else an icon for the file's kind. */
@Composable
private fun Preview(f: DeletedFile, cache: ConcurrentHashMap<String, Bitmap>, engine: OtgEngineClient, token: String?) {
    val bitmap by produceState(cache[f.path], f.path, token) {
        if (value == null && token != null && (ext(f.path) in IMAGE_EXT || ext(f.path) == "pdf")) {
            value = withContext(Dispatchers.IO) {
                runCatching { engine.recoveryThumbnail(token, f.path)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
                    .getOrNull()?.also { cache[f.path] = it }
            }
        }
    }
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) Image(b.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(when (ext(f.path)) {
            in IMAGE_EXT -> Icons.Default.ImageIcon
            in VIDEO_EXT -> Icons.Default.Movie
            in AUDIO_EXT -> Icons.Default.MusicNote
            else -> Icons.Default.Description
        }, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
