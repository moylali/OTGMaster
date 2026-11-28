package app.fayaz.otgmaster.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import app.fayaz.otgmaster.OtgMasterState
import androidx.compose.runtime.State
import androidx.compose.material3.Button
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.fayaz.otgmaster.R
import app.fayaz.otgmaster.backup.BackupDelays
import app.fayaz.otgmaster.backup.BackupJob
import app.fayaz.otgmaster.backup.BackupPrompts
import app.fayaz.otgmaster.backup.BackupScheduler
import app.fayaz.otgmaster.backup.BackupSecrets
import app.fayaz.otgmaster.backup.Endpoint
import app.fayaz.otgmaster.backup.Format
import app.fayaz.otgmaster.engine.BackupClient
import app.fayaz.otgmaster.backup.JobType
import app.fayaz.otgmaster.backup.VolumeInfo
import app.fayaz.otgmaster.backup.waitingOnUser
import app.fayaz.otgmaster.extension.ExtensionContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The tree URI of a mounted partition's root, as a backup endpoint names it. */
fun driveTreeUri(driveId: String): Uri = DocumentsContract.buildTreeDocumentUri(ExtensionContract.AUTHORITY, "$driveId:/")

/** Jobs that use the partition [driveId] at either end. */
fun jobsForDrive(jobs: List<BackupJob>, driveId: String): List<BackupJob> =
    jobs.filter { VolumeInfo.otgDriveId(Uri.parse(it.destination.uri)) == driveId || VolumeInfo.otgDriveId(Uri.parse(it.source.uri)) == driveId }

/** Where a backup reads from and writes to, each in a box of its own color with its device and folder. */
@Composable
fun BackupEnds(job: BackupJob) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FromBox(VolumeInfo.summary(job.source.info), VolumeInfo.folderInside(Uri.parse(job.source.uri)))
        ToBox(VolumeInfo.summary(job.destination.info), VolumeInfo.folderInside(Uri.parse(job.destination.uri), job.destinationFolder))
    }
}

/** A restore runs the other way. Only a restore into the job's own source has a known target: other targets are not recorded. */
@Composable
fun RestoreEnds(job: BackupJob, intoSource: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FromBox(VolumeInfo.summary(job.destination.info), VolumeInfo.folderInside(Uri.parse(job.destination.uri), job.destinationFolder))
        if (intoSource) ToBox(VolumeInfo.summary(job.source.info), VolumeInfo.folderInside(Uri.parse(job.source.uri)))
    }
}

@Composable
private fun FromBox(device: String, folder: String?) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    EndBox(R.string.backup_from, if (dark) Color(0xFF12375E) else Color(0xFFDCEBFB), if (dark) Color(0xFFBBDEFB) else Color(0xFF0D47A1), device, folder)
}

@Composable
private fun ToBox(device: String, folder: String?) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    EndBox(R.string.backup_to, if (dark) Color(0xFF17401F) else Color(0xFFDFF2E1), if (dark) Color(0xFFC8E6C9) else Color(0xFF1B5E20), device, folder)
}

@Composable
private fun EndBox(label: Int, background: Color, content: Color, device: String, folder: String?) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = background, contentColor = content) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(stringResource(label), Modifier.width(40.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            Column {
                Text(device, style = MaterialTheme.typography.bodySmall)
                folder?.let { Text(stringResource(R.string.backup_folder_at, it), style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

/** Where one end of a backup can be: the phone's own storage, or a mounted partition. */
data class BackupDevice(val driveId: String?, val title: String, val readOnly: Boolean = false) {
    val isPhone: Boolean get() = driveId == null

    /** Where the folder picker opens: the device's top level. */
    fun rootUri(): Uri = if (driveId == null) PHONE_ROOT else DocumentsContract.buildDocumentUri(ExtensionContract.AUTHORITY, "$driveId:/")

    companion object {
        val PHONE_ROOT: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:")

        /** The phone's storage, then every mounted partition except other mounted backups. */
        fun available(context: Context): List<BackupDevice> =
            listOf(BackupDevice(null, context.getString(R.string.backup_device_phone))) +
                app.fayaz.otgmaster.engine.OtgEngineClient(context).drives()
                    .filterNot { it.isBackup }
                    .map { BackupDevice(it.id, "${it.sourceDeviceDisplayName ?: it.name} · ${it.partitionLabel} (${it.filesystemName})", it.isReadOnly) }
    }
}

/** One end of a backup as the form holds it: a device, and the folder chosen on it. */
private data class End(val device: BackupDevice, val folder: Uri? = null)

/**
 * "Back up" on a mounted partition: two ends, **source** and **target**, each a device (the
 * phone's storage or any mounted partition) and a folder on it chosen in the Files app;
 * a swap exchanges them, so the same form backs a drive up to the phone. The partition the
 * action was started from is the target by default.
 *
 * The backup goes into a folder named after it inside the target folder. Plain makes a
 * dated full copy each time; Incremental keeps snapshots, with Learn more for what that
 * means (it is a restic repository; the option itself does not say so).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupSetupDialog(driveId: String, driveTitle: String, title: Int = R.string.backup_setup_title_new, allowManual: Boolean = true, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val devices = remember { BackupDevice.available(context) }
    val backups = remember { BackupClient.get(context) }
    val here = devices.firstOrNull { it.driveId == driveId } ?: BackupDevice(driveId, driveTitle)
    var source by remember { mutableStateOf(End(devices.first())) }
    var target by remember { mutableStateOf(End(here)) }
    var name by remember { mutableStateOf("") }
    var incremental by remember { mutableStateOf(true) }
    var remindersInfo by remember { mutableStateOf(false) }
    var passwordInfo by remember { mutableStateOf(false) }
    var learnMore by remember { mutableStateOf(false) }
    var intervalHours by remember { mutableStateOf(24) }
    // A generated password fills both fields: there is nothing to retype, only to save.
    var password by remember { mutableStateOf(BackupSecrets.generate()) }
    var confirm by remember { mutableStateOf(password) }
    var saved by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf<String?>(null) }
    // A backup already in the target that this one continues: its name, and whether its password has been checked.
    var existing by remember { mutableStateOf<String?>(null) }
    var existingChecked by remember { mutableStateOf(false) }
    fun startNew() {
        existing = null
        existingChecked = false
        name = ""
        password = BackupSecrets.generate()
        confirm = password
        saved = false
    }
    val pickExisting = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val into = target.folder
        if (uri == null || into == null) return@rememberLauncherForActivityResult
        error = null
        checking = true
        scope.launch {
            val found = withContext(Dispatchers.IO) { backups.findExisting(into, uri) }
            checking = false
            val problem = when (found) {
                is BackupClient.Existing.Found -> {
                    existing = found.name
                    existingChecked = false
                    name = found.name
                    incremental = true
                    password = ""
                    confirm = ""
                    null
                }
                BackupClient.Existing.NotInTarget -> context.getString(R.string.backup_existing_not_in_target, VolumeInfo.displayPath(context, into))
                BackupClient.Existing.NoBackup -> context.getString(R.string.backups_browse_none)
                BackupClient.Existing.Unreadable -> context.getString(R.string.backup_target_unreadable, VolumeInfo.displayPath(context, uri))
            }
            if (problem != null) {
                app.fayaz.otgmaster.engine.OtgEngineClient(context).log("Select existing: $problem")
                error = problem
            }
        }
    }

    val pickFolder = rememberLauncherForActivityResult(object : ActivityResultContracts.OpenDocumentTree() {
        override fun createIntent(context: Context, input: Uri?): Intent =
            super.createIntent(context, input).addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }) { uri ->
        val which = picking
        picking = null
        if (uri == null || which == null) return@rememberLauncherForActivityResult
        // Read and write, whichever end it is now: a swap turns a source into a target.
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }.recoverCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.onFailure { app.fayaz.otgmaster.engine.OtgEngineClient(context).logFailure("backup-grant", "Could not keep access to the chosen folder", it) }
        // The folder decides the device: the picker lets the user wander to another one.
        val id = VolumeInfo.otgDriveId(uri)
        val device = devices.firstOrNull { it.driveId == id } ?: if (id == null) devices.first() else BackupDevice(id, VolumeInfo.displayPath(context, uri))
        if (which == "source") {
            source = End(device, uri)
            if (name.isBlank()) name = VolumeInfo.displayPath(context, uri).substringAfterLast('/').ifEmpty { "Backup" }
        } else {
            target = End(device, uri)
            if (existing != null) startNew()
        }
    }

    @Composable
    fun EndPicker(title: String, tag: String, end: End, onDevice: (BackupDevice) -> Unit) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Picker(stringResource(R.string.backup_device), end.device, devices, { it.title }, "backup_${tag}_device", onPick = onDevice)
        OutlinedButton(
            onClick = { picking = tag; pickFolder.launch(end.device.rootUri()) },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "backup_${tag}_location" },
        ) {
            Text(end.folder?.let { VolumeInfo.displayPath(context, it) } ?: stringResource(R.string.backup_choose_location),
                maxLines = 2)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EndPicker(stringResource(R.string.backup_source), "source", source) { if (it != source.device) source = End(it) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = { val s = source; source = target; target = s },
                        modifier = Modifier.semantics { contentDescription = "backup_swap" }) {
                        Text(stringResource(R.string.backup_swap))
                    }
                }
                EndPicker(stringResource(R.string.backup_target), "target", target) { if (it != target.device) { target = End(it); if (existing != null) startNew() } }
                if (target.device.readOnly) Text(stringResource(R.string.backup_target_read_only), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.backup_name)) },
                    enabled = existing == null,
                    supportingText = { Text(stringResource(R.string.backup_name_help)) }, singleLine = true,
                    modifier = Modifier.semantics { contentDescription = "backup_name" })
                if (existing == null) TextButton(enabled = target.folder != null && !checking, onClick = { pickExisting.launch(target.folder) },
                    modifier = Modifier.semantics { contentDescription = "backup_select_existing" }) { Text(stringResource(R.string.backup_select_existing)) }
                else TextButton(onClick = ::startNew, modifier = Modifier.semantics { contentDescription = "backup_start_new" }) { Text(stringResource(R.string.backup_start_new)) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // A backup that exists is Incremental: Plain cannot continue one.
                    FilterChip(!incremental, { incremental = false }, { Text(stringResource(R.string.backup_type_plain)) }, enabled = existing == null,
                        modifier = Modifier.semantics { contentDescription = "backup_type_plain" })
                    FilterChip(incremental, { incremental = true }, { Text(stringResource(R.string.backup_type_incremental)) },
                        modifier = Modifier.semantics { contentDescription = "backup_type_incremental" })
                    androidx.compose.material3.IconButton(onClick = { learnMore = true },
                        modifier = Modifier.semantics { contentDescription = "backup_learn_more" }) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Info,
                            contentDescription = stringResource(R.string.backup_learn_more))
                    }
                }
                Text(stringResource(if (incremental) R.string.backup_type_incremental_short else R.string.backup_type_plain_short),
                    style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.backup_reminders), style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { contentDescription = "backup_reminders_heading" })
                    androidx.compose.material3.IconButton(onClick = { remindersInfo = true }) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Info,
                            contentDescription = stringResource(R.string.cd_backup_reminders_info))
                    }
                }
                BackupFrequencyPicker(intervalHours, "backup_interval", allowManual) { intervalHours = it }
                if (incremental) {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            PasswordField(password, stringResource(R.string.backup_password), "backup_password",
                                newPassword = existing == null, enabled = !existingChecked) { password = it; saved = false }
                        }
                        androidx.compose.material3.IconButton(onClick = { passwordInfo = true }) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Info,
                                contentDescription = stringResource(R.string.cd_backup_password_info))
                        }
                    }
                    if (existing != null) {
                        // Asked once: the backup itself says whether it is right, so there is nothing to retype or save.
                        if (existingChecked) Text(stringResource(R.string.backup_existing_checked), style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.semantics { contentDescription = "backup_existing_checked" })
                        else TextButton(enabled = password.isNotEmpty() && !checking, onClick = {
                            val into = target.folder ?: return@TextButton
                            val folder = existing ?: return@TextButton
                            error = null
                            checking = true
                            scope.launch {
                                val opens = withContext(Dispatchers.IO) { backups.opensExisting(into, folder, password.toCharArray()) }
                                checking = false
                                if (opens) { existingChecked = true; confirm = password; saved = true }
                                else {
                                    error = context.getString(R.string.backup_target_wrong_password, folder)
                                    app.fayaz.otgmaster.engine.OtgEngineClient(context).log("Select existing: ${error}")
                                }
                            }
                        }, modifier = Modifier.semantics { contentDescription = "backup_existing_check" }) { Text(stringResource(R.string.backup_existing_check)) }
                    } else {
                    PasswordField(confirm, stringResource(R.string.encrypt_password_confirm), "backup_password_confirm") { confirm = it; saved = false }
                    if (confirm != password) Text(stringResource(R.string.encrypt_passwords_differ), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { copy(context, password) }, modifier = Modifier.semantics { contentDescription = "backup_copy_password" }) {
                            Text(stringResource(R.string.backup_copy_password)) }
                        Checkbox(saved, { saved = it }, modifier = Modifier.semantics { contentDescription = "backup_password_saved" })
                        Text(stringResource(R.string.backup_password_saved), style = MaterialTheme.typography.bodySmall)
                    }
                    }
                }
            }
            // Under the scrolling part, beside the button: on the long form a refusal at the end of
            // the list stayed below the fold, and Back up now looked as if it had done nothing.
            if (checking) CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = "backup_create_checking" })
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp).semantics { contentDescription = "backup_create_error" })
            }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !checking && source.folder != null && target.folder != null && !target.device.readOnly && name.isNotBlank() &&
                    (if (existing != null) existingChecked else !incremental || (password.length >= 8 && password == confirm && saved)),
                onClick = {
                    val src = source.folder!!
                    val dst = target.folder!!
                    error = null
                    checking = true
                    scope.launch {
                        // The engine checks the target against the other jobs, then saves the job and starts it.
                        error = withContext(Dispatchers.IO) {
                            backups.create(src, source.device.title, dst, target.device.title, name, incremental, intervalHours, password.toCharArray())
                        }
                        checking = false
                        if (error == null) onDismiss()
                    }
                },
                modifier = Modifier.semantics { contentDescription = "backup_create" },
            ) { Text(stringResource(R.string.backup_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (passwordInfo) AlertDialog(
        onDismissRequest = { passwordInfo = false },
        title = { Text(stringResource(R.string.backup_password)) },
        text = { Text(stringResource(R.string.backup_password_help), modifier = Modifier.semantics { contentDescription = "backup_password_info" }) },
        confirmButton = { TextButton(onClick = { passwordInfo = false }, modifier = Modifier.semantics { contentDescription = "backup_password_info_close" }) {
            Text(stringResource(R.string.close)) } },
    )
    if (remindersInfo) AlertDialog(
        onDismissRequest = { remindersInfo = false },
        title = { Text(stringResource(R.string.backup_reminders)) },
        text = {
            Text(stringResource(R.string.backup_reminders_info) + if (allowManual) " " + stringResource(R.string.backup_reminders_info_manual) else "",
                modifier = Modifier.semantics { contentDescription = "backup_reminders_info" })
        },
        confirmButton = { TextButton(onClick = { remindersInfo = false }, modifier = Modifier.semantics { contentDescription = "backup_reminders_info_close" }) {
            Text(stringResource(R.string.close)) } },
    )
    if (learnMore) BackupTypesInfoDialog { learnMore = false }
}

/** The choices of how often a backup comes due, in hours, with their labels. Monthly is 30 days. */
/** How often a backup comes due, as a dropdown. [id] is the field's test handle, and `[id]_<hours>` each option's. */
@Composable
fun BackupFrequencyPicker(hours: Int, id: String, allowManual: Boolean = false, onPick: (Int) -> Unit) {
    val options = (if (allowManual) listOf(0 to R.string.backup_manual) else emptyList()) + BACKUP_INTERVALS
    val names = options.associate { (h, label) -> h to stringResource(label) }
    Picker(stringResource(R.string.backup_frequency), hours, options.map { it.first }, { names[it] ?: "$it h" }, id, { "${id}_$it" }, onPick)
}

val BACKUP_INTERVALS = listOf(24 to R.string.backup_daily, 168 to R.string.backup_weekly, 720 to R.string.backup_monthly)

/** Learn more: what Plain and Incremental each give, and what each costs. */
@Composable
fun BackupTypesInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_learn_more_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_type_plain), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.backup_learn_plain), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.backup_type_incremental), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.backup_learn_incremental), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.semantics { contentDescription = "backup_learn_more_close" }) {
            Text(stringResource(R.string.close)) } },
    )
}

/** "Backups" on a mounted partition: its jobs, with their state and actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupJobsDialog(driveId: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state by BackupClient.get(context).state.collectAsState()
    val jobs = jobsForDrive(state.jobs, driveId)
    val actions = rememberJobActions(onMounted = onDismiss)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_jobs_title)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (jobs.isEmpty()) Text(stringResource(R.string.backup_jobs_none))
                jobs.forEach { job ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(job.name, style = MaterialTheme.typography.titleMedium)
                        BackupEnds(job)
                        Text(stringResource(R.string.backup_last_success, Format.ago(job.lastSuccessAt)), style = MaterialTheme.typography.bodySmall)
                        job.lastMessage?.let { Text("${job.lastStatus?.lowercase() ?: ""}: $it", style = MaterialTheme.typography.bodySmall) }
                        SnapshotsLine(state.snapshots[job.id])
                        JobActionsRow(job, actions)
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Which of [jobs] can reach both ends right now; null until first checked. Reads the providers, so off the main thread. */
@Composable
fun rememberReachableJobs(jobs: List<BackupJob>): Set<String>? {
    val context = LocalContext.current
    val backups = remember { BackupClient.get(context) }
    val reachable by produceState<Set<String>?>(null, jobs) {
        while (true) {
            value = withContext(Dispatchers.IO) { backups.reachable(jobs.map { it.id }) }
            delay(2000)
        }
    }
    return reachable
}

/**
 * One line saying where a job stands: Corrupted, a run in progress (a link to its dialog),
 * waiting for another run, due, or its next time.
 */
@Composable
fun JobStatusLine(job: BackupJob, reachable: Boolean?) {
    val backups = BackupClient.get(LocalContext.current)
    val state by backups.state.collectAsState()
    val busy = state.busy
    val runs = state.runs
    val now = System.currentTimeMillis()
    val small = MaterialTheme.typography.bodySmall
    val tag = "backup_status_${job.name}"
    when {
        job.corruptedAt != null -> Column(Modifier.semantics(mergeDescendants = true) { contentDescription = tag }) {
            Text(stringResource(R.string.backup_state_corrupted), style = small, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            job.corruptedReason?.let { Text(it, style = small, color = MaterialTheme.colorScheme.error) }
        }
        job.id in busy && runs[job.id]?.waiting == true -> Text(stringResource(R.string.backup_state_waiting), style = small,
            modifier = Modifier.semantics { contentDescription = tag })
        job.id in busy -> TextButton(onClick = { backups.showProgress(job.id) }, modifier = Modifier.semantics { contentDescription = tag }) {
            Text(stringResource(R.string.backup_state_in_progress), style = small)
        }
        job.schedule.isManual -> Unit
        job.isDue(now) -> Text(
            if (reachable == false && job.usesUsb) stringResource(R.string.backup_state_due_connect, BackupScheduler.driveNames(job))
            else stringResource(R.string.backup_state_due),
            style = small, modifier = Modifier.semantics { contentDescription = tag })
        else -> job.nextRunAt()?.let {
            Text(stringResource(R.string.backup_state_next, Format.whenAt(it, now)), style = small, modifier = Modifier.semantics { contentDescription = tag })
        }
    }
}

/** Everything a job's row can do, with the dialogs and pickers that needs. Compose once per screen. */
class JobActions(
    val restore: (BackupJob) -> Unit,
    val showPassword: (BackupJob) -> Unit,
    val remove: (BackupJob) -> Unit,
    val enterPassword: (BackupJob) -> Unit,
    val chooseFolder: (BackupJob) -> Unit,
    val mount: (BackupJob) -> Unit,
    /** The job whose mount is working: opening a repository reads its index, which takes seconds on a slow drive. */
    val mounting: State<String?>,
)

@Composable
fun rememberJobActions(onMounted: () -> Unit = {}): JobActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mounting = remember { mutableStateOf<String?>(null) }
    var mountProblem by remember { mutableStateOf<String?>(null) }
    val backups = remember { BackupClient.get(context) }
    var showPassword by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<BackupJob?>(null) }
    var restoring by remember { mutableStateOf<BackupJob?>(null) }
    var entering by remember { mutableStateOf<BackupJob?>(null) }
    var relinking by remember { mutableStateOf<BackupJob?>(null) }
    var refusal by remember { mutableStateOf<String?>(null) }

    val pickRestoreTarget = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val job = restoring ?: return@rememberLauncherForActivityResult
        restoring = null
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            .onFailure { app.fayaz.otgmaster.engine.OtgEngineClient(context).logFailure("backup-grant", "Could not keep access to the chosen folder", it) }
        backups.restoreLatest(job.id, uri)
    }
    val pickFolderAgain = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val job = relinking ?: return@rememberLauncherForActivityResult
        relinking = null
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            .onFailure { app.fayaz.otgmaster.engine.OtgEngineClient(context).logFailure("backup-grant", "Could not keep access to the chosen folder", it) }
        backups.relink(job.id, uri)
    }

    val actions = remember {
        JobActions(
            restore = { restoring = it; pickRestoreTarget.launch(null) },
            showPassword = { job ->
                withDeviceUnlock(context, context.getString(R.string.backup_password), onOk = {
                    // The dialog shows it as text, so a String it has to be; the copy that came over is cleared.
                    showPassword = backups.password(job.id)?.let { chars -> String(chars).also { chars.fill('\u0000') } } ?: ""
                }, onRefused = { refusal = it })
            },
            remove = { removing = it },
            enterPassword = { entering = it },
            chooseFolder = { relinking = it; pickFolderAgain.launch(null) },
            mount = { job ->
                mounting.value = job.id
                scope.launch {
                    val result = withContext(Dispatchers.IO) { backups.mount(job.id) }
                    mounting.value = null
                    when (result) {
                        BackupClient.MountResult.Mounted -> onMounted()
                        // The engine marked it damaged, and the offer to recreate it says what happened.
                        BackupClient.MountResult.Damaged -> Unit
                        is BackupClient.MountResult.Failed -> mountProblem = result.message
                    }
                }
            },
            mounting = mounting,
        )
    }

    mountProblem?.let { text ->
        AlertDialog(onDismissRequest = { mountProblem = null },
            title = { Text(stringResource(R.string.backups_mount)) },
            text = { Text(text, modifier = Modifier.semantics { contentDescription = "backup_mount_problem" }) },
            confirmButton = { TextButton(onClick = { mountProblem = null }) { Text(stringResource(R.string.close)) } })
    }
    refusal?.let { text ->
        AlertDialog(onDismissRequest = { refusal = null },
            title = { Text(stringResource(R.string.backup_password)) },
            text = { Text(text, modifier = Modifier.semantics { contentDescription = "backup_password_refused" }) },
            confirmButton = { TextButton(onClick = { refusal = null }) { Text(stringResource(R.string.close)) } })
    }
    showPassword?.let { pw ->
        AlertDialog(
            onDismissRequest = { showPassword = null },
            title = { Text(stringResource(R.string.backup_password)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.backup_password_desktop), style = MaterialTheme.typography.bodySmall)
                    SelectionContainer {
                        Text(pw.ifEmpty { stringResource(R.string.backup_password_missing) }, fontFamily = FontFamily.Monospace,
                            modifier = Modifier.semantics { contentDescription = "backup_password_shown" })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { copy(context, pw); showPassword = null }) { Text(stringResource(R.string.backup_copy_password)) } },
            dismissButton = { TextButton(onClick = { showPassword = null }, modifier = Modifier.semantics { contentDescription = "backup_password_close" }) { Text(stringResource(R.string.close)) } },
        )
    }
    removing?.let { job ->
        val incremental = job.type == JobType.INCREMENTAL
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.backup_delete_job_title, job.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (incremental) R.string.backup_delete_job_text else R.string.backup_delete_job_text_plain))
                    if (incremental) TextButton(onClick = { actions.showPassword(job) }, modifier = Modifier.semantics { contentDescription = "backup_remove_show_password" }) {
                        Text(stringResource(R.string.cd_show_password)) }
                }
            },
            confirmButton = { TextButton(onClick = {
                backups.remove(job.id)
                removing = null
            }, modifier = Modifier.semantics { contentDescription = "backup_remove_confirm" }) {
                Text(stringResource(if (job.schedule.isManual) R.string.backup_remove else R.string.backup_delete_job)) } },
            dismissButton = { TextButton(onClick = { removing = null }, modifier = Modifier.semantics { contentDescription = "backup_remove_cancel" }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    entering?.let { job -> EnterPasswordDialog(job) { entering = null } }
    return actions
}

/** A password for a backup this phone has none for, as after moving to a new phone. It has to open the repository before it is saved. */
@Composable
private fun EnterPasswordDialog(job: BackupJob, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_enter_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_enter_password_text, job.name), style = MaterialTheme.typography.bodySmall)
                PasswordField(password, stringResource(R.string.backup_password), "backup_enter_password_field", newPassword = false) { password = it; error = null }
                if (checking) CircularProgressIndicator(Modifier.size(24.dp))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { contentDescription = "backup_enter_password_error" }) }
            }
        },
        confirmButton = {
            TextButton(enabled = password.isNotEmpty() && !checking, onClick = {
                checking = true
                scope.launch {
                    // The engine opens the backup with it, and saves it only if it does.
                    val problem = withContext(Dispatchers.IO) { BackupClient.get(context).enterPassword(job.id, password.toCharArray()) }
                    checking = false
                    if (problem != null) error = problem else onDismiss()
                }
            }, modifier = Modifier.semantics { contentDescription = "backup_enter_password_save" }) { Text(stringResource(R.string.backup_enter_password_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun grantLost(context: Context, end: Endpoint): Boolean = end.kind != VolumeInfo.KIND_OTG &&
    context.contentResolver.persistedUriPermissions.none { it.uri.toString() == end.uri }

/**
 * Mount for an incremental backup, enabled while the target can be read: the repository is all a
 * mount needs, so the source can be away. A plain backup is ordinary folders, with nothing to mount.
 * Tapped when it is already mounted, it goes to its card.
 */
@Composable
fun BackupMountButton(job: BackupJob, actions: JobActions) {
    if (job.type != JobType.INCREMENTAL) return
    val context = LocalContext.current
    val targetHere by produceState(false, job.destination.uri) {
        while (true) {
            value = withContext(Dispatchers.IO) { VolumeInfo.isAvailable(context, Uri.parse(job.destination.uri)) }
            delay(2000)
        }
    }
    val mounting by actions.mounting
    Button(
        enabled = targetHere && mounting == null,
        onClick = { actions.mount(job) },
        modifier = Modifier.semantics { contentDescription = "backup_mount_${job.name}" },
    ) {
        if (mounting == job.id) CircularProgressIndicator(
            Modifier.size(18.dp).semantics { contentDescription = "backup_mount_progress_${job.name}" }, strokeWidth = 2.dp,
        ) else Text(stringResource(R.string.backups_mount))
    }
}

/**
 * Back up now and Cancel, Mount, whatever it needs to be put right, and More actions: Verify, Restore,
 * its password and Remove. As on a drive's card, the menu lists only what can be done right now,
 * and no menu shows when that is nothing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobActionsRow(job: BackupJob, actions: JobActions, runLabel: Int = R.string.backup_run_now) {
    val context = LocalContext.current
    val backups = remember { BackupClient.get(context) }
    val state by backups.state.collectAsState()
    val busy = job.id in state.busy
    val incremental = job.type == JobType.INCREMENTAL
    fun tag(s: String) = "backup_${s}_${job.name}"
    // The engine works this out when the password store changes, not on each recomposition:
    // opening the encrypted store is slow, and these rows redraw each second.
    val missingPassword = job.id in state.missingPassword
    // Keyed on the whole job: choosing the same folder again leaves its URI as it was.
    val folderLost = remember(job) { grantLost(context, job.source) || grantLost(context, job.destination) }
    if (missingPassword) Text(stringResource(R.string.backup_enter_password_hint), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { contentDescription = tag("password_missing") })
    if (folderLost) Text(stringResource(R.string.backup_folder_lost), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { contentDescription = tag("folder_lost") })
    val verifyLabel = stringResource(R.string.backup_check)
    val restoreLabel = stringResource(R.string.backup_restore_latest)
    val passwordLabel = stringResource(R.string.backup_show_password)
    val removeLabel = stringResource(if (job.schedule.isManual) R.string.backup_remove else R.string.backup_delete_job)
    val more = buildList {
        if (!busy) add(DriveAction(tag("verify"), verifyLabel) { backups.verify(job.id) })
        if (incremental) {
            if (!busy && (state.snapshots[job.id]?.count ?: 0) > 0) add(DriveAction(tag("restore"), restoreLabel) { actions.restore(job) })
            add(DriveAction(tag("show_password"), passwordLabel) { actions.showPassword(job) })
        }
        if (!busy) add(DriveAction(tag("remove"), removeLabel) { actions.remove(job) })
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (job.corruptedAt != null) Button(enabled = !busy, onClick = { backups.askRecreate(job.id) }, modifier = Modifier.semantics { contentDescription = tag("recreate") }) {
            Text(stringResource(R.string.backup_recreate)) }
        if (missingPassword) Button(onClick = { actions.enterPassword(job) }, modifier = Modifier.semantics { contentDescription = tag("enter_password") }) {
            Text(stringResource(R.string.backup_enter_password)) }
        if (folderLost) Button(onClick = { actions.chooseFolder(job) }, modifier = Modifier.semantics { contentDescription = tag("choose_folder") }) {
            Text(stringResource(R.string.backup_choose_folder_again)) }
        Button(enabled = !busy && job.corruptedAt == null, onClick = { backups.backup(job.id, "manual") }, modifier = Modifier.semantics { contentDescription = tag("run_now") }) {
            Text(stringResource(runLabel)) }
        if (busy) Button(onClick = { backups.cancel(job.id) }, modifier = Modifier.semantics { contentDescription = tag("cancel") }) { Text(stringResource(R.string.cancel)) }
        BackupMountButton(job, actions)
        if (more.isNotEmpty()) MoreActionsButton(more, tag("more"))
    }
}

/**
 * Fingerprint or the device's PIN first, for anything that shows a backup password. A phone
 * with no screen lock has nothing to check, so it refuses. Cancelling shows nothing.
 */
fun withDeviceUnlock(context: Context, title: String, onOk: () -> Unit, onRefused: (String) -> Unit) {
    val auth = androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
    var c: Context = context
    while (c is android.content.ContextWrapper && c !is androidx.fragment.app.FragmentActivity) c = c.baseContext
    val activity = c as? androidx.fragment.app.FragmentActivity
    val canCheck = androidx.biometric.BiometricManager.from(context).canAuthenticate(auth) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
    if (activity == null || !canCheck) {
        app.fayaz.otgmaster.engine.OtgEngineClient(context).log("Backup password not shown: this phone has no screen lock to check")
        onRefused(context.getString(R.string.backup_password_needs_lock))
        return
    }
    val prompt = androidx.biometric.BiometricPrompt(activity, androidx.core.content.ContextCompat.getMainExecutor(context),
        object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) = onOk()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                app.fayaz.otgmaster.engine.OtgEngineClient(context).log("Backup password not shown: $errString")
            }
        })
    prompt.authenticate(androidx.biometric.BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(auth).build())
}

/** The dialogs a run or a mount can raise by itself. On the main screen, and over Manage backups while that is open. */
@Composable
fun BackupPromptHost(onHideProgress: () -> Unit = {}) {
    val state by BackupClient.get(LocalContext.current).state.collectAsState()
    val due = state.due
    val progress = state.progress
    val corrupted = state.corrupted
    due?.let { BackupDueDialog(it) }
    progress?.let { BackupProgressDialog(it, onHideProgress) }
    if (progress == null) corrupted?.let { BackupCorruptedDialog(it) }
}

/** A run's progress: Hide leaves it running, with its notification; Cancel stops it. The result stays until closed. */
@Composable
fun BackupProgressDialog(jobId: String, onHide: () -> Unit) {
    val context = LocalContext.current
    val backups = remember { BackupClient.get(context) }
    val state by backups.state.collectAsState()
    val run = state.runs[jobId]
    if (run == null) {
        LaunchedEffect(jobId) { backups.showProgress(null) }
        return
    }
    val job = state.job(jobId)
    val corrupted = run.finished && job?.corruptedAt != null
    fun close() {
        backups.clearResult(jobId)
        backups.showProgress(null)
    }
    fun hide() {
        backups.showProgress(null)
        onHide()
    }
    AlertDialog(
        onDismissRequest = { if (run.finished) close() else hide() },
        title = { Text(run.title, modifier = Modifier.semantics { contentDescription = "backup_progress_title" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    corrupted -> {
                        Text(stringResource(R.string.backup_state_corrupted), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { contentDescription = "backup_progress_corrupted" })
                        run.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Text(stringResource(R.string.backup_corrupted_text), style = MaterialTheme.typography.bodySmall)
                    }
                    run.finished -> Text(run.message.orEmpty(), color = if (run.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { contentDescription = "backup_progress_result" })
                    run.waiting -> Text(stringResource(R.string.backup_state_waiting), modifier = Modifier.semantics { contentDescription = "backup_progress_waiting" })
                    else -> {
                        Text(run.phase, modifier = Modifier.semantics { contentDescription = "backup_progress_phase" })
                        val fraction = run.fraction
                        if (fraction != null) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            when {
                corrupted -> TextButton(onClick = { close(); backups.askRecreate(jobId) }, modifier = Modifier.semantics { contentDescription = "backup_progress_recreate" }) {
                    Text(stringResource(R.string.backup_recreate)) }
                run.finished -> TextButton(onClick = ::close, modifier = Modifier.semantics { contentDescription = "backup_progress_close" }) { Text(stringResource(R.string.close)) }
                else -> TextButton(onClick = ::hide, modifier = Modifier.semantics { contentDescription = "backup_progress_hide" }) { Text(stringResource(R.string.backup_progress_hide)) }
            }
        },
        dismissButton = {
            when {
                corrupted -> TextButton(onClick = ::close, modifier = Modifier.semantics { contentDescription = "backup_progress_close" }) { Text(stringResource(R.string.close)) }
                !run.finished -> TextButton(onClick = { backups.cancel(jobId) }, modifier = Modifier.semantics { contentDescription = "backup_progress_cancel" }) {
                    Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/**
 * The main screen's bell: how many backups are due, and the list of them. Choosing one opens its
 * dialog, which appears no other way apart from a tap on its notification.
 */
@Composable
fun BackupDueBell() {
    val context = LocalContext.current
    val backups = remember { BackupClient.get(context) }
    val state by backups.state.collectAsState()
    val jobs = state.jobs
    val busy = state.busy
    // Coming due changes nothing in the store, so the time has to move the list along.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000L)
            value = System.currentTimeMillis()
        }
    }
    val due = remember(jobs, busy, now) { jobs.waitingOnUser(busy, System.currentTimeMillis()) }
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            BadgedBox(badge = { if (due.isNotEmpty()) Badge { Text(due.size.toString()) } }) {
                Icon(Icons.Default.Notifications, contentDescription = stringResource(R.string.cd_backups_due, due.size))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (due.isEmpty()) DropdownMenuItem(
                text = { Text(stringResource(R.string.backups_due_none)) }, enabled = false, onClick = {},
                modifier = Modifier.semantics { contentDescription = "backup_due_none" })
            due.forEach { job ->
                val drive = BackupScheduler.driveNames(job)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(job.name, style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.backup_due_title, drive), style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    onClick = {
                        open = false
                        backups.askDue(BackupPrompts.Due(drive, listOf(job.id)))
                    },
                    modifier = Modifier.semantics { contentDescription = "backup_due_item_${job.name}" },
                )
            }
        }
    }
}

/** A backup is due: start now, after some minutes, or not now. Nothing starts unasked, and only a tap on the bell's list or the notification opens this. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupDueDialog(due: BackupPrompts.Due) {
    val context = LocalContext.current
    val backups = remember { BackupClient.get(context) }
    val state by backups.state.collectAsState()
    val jobs = due.jobIds.mapNotNull(state::job)
    val reachable = rememberReachableJobs(jobs)
    var choosingLater by remember(due) { mutableStateOf(due.laterFirst) }
    val ready = jobs.filter { reachable?.contains(it.id) == true }
    AlertDialog(
        onDismissRequest = { backups.answered() },
        title = { Text(stringResource(R.string.backup_due_title, due.driveName), modifier = Modifier.semantics { contentDescription = "backup_due_title" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                jobs.forEach { job ->
                    Text(job.name, style = MaterialTheme.typography.titleSmall)
                    if (reachable != null && job.id !in reachable) Text(
                        stringResource(R.string.backup_due_missing_end, missingEnds(backups, job.id, reachable)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { contentDescription = "backup_due_missing_${job.name}" })
                }
                if (choosingLater) {
                    Text(stringResource(R.string.backup_later_heading))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BackupDelays.CHOICES_MINUTES.forEach { m ->
                            OutlinedButton(enabled = ready.isNotEmpty(), onClick = {
                                backups.delay(ready.map { it.id }, m)
                                backups.answered()
                            }, modifier = Modifier.semantics { contentDescription = "backup_later_$m" }) {
                                Text(stringResource(R.string.backup_later_minutes, m)) }
                        }
                    }
                } else Text(stringResource(R.string.backup_due_question))
            }
        },
        confirmButton = {
            if (!choosingLater) TextButton(enabled = ready.isNotEmpty(), onClick = {
                ready.forEach { backups.backup(it.id, "manual", show = false) }
                backups.answered()
                ready.firstOrNull()?.let { backups.showProgress(it.id) }
            }, modifier = Modifier.semantics { contentDescription = "backup_due_start" }) { Text(stringResource(R.string.backup_due_start)) }
        },
        dismissButton = {
            Row {
                if (!choosingLater) TextButton(enabled = ready.isNotEmpty(), onClick = { choosingLater = true }, modifier = Modifier.semantics { contentDescription = "backup_due_later" }) {
                    Text(stringResource(R.string.backup_due_later)) }
                TextButton(onClick = {
                    backups.snooze(jobs.map { it.id })
                    backups.answered()
                }, modifier = Modifier.semantics { contentDescription = "backup_due_not_now" }) { Text(stringResource(R.string.backup_due_not_now)) }
            }
        },
    )
}

/** A backup found damaged: make it again from the source, if the source is here. */
@Composable
fun BackupCorruptedDialog(jobId: String) {
    val context = LocalContext.current
    val backups = remember { BackupClient.get(context) }
    val state by backups.state.collectAsState()
    val job = state.job(jobId)
    if (job == null || job.corruptedAt == null) {
        LaunchedEffect(jobId) { backups.askRecreate(null) }
        return
    }
    val reachable = rememberReachableJobs(listOf(job))
    AlertDialog(
        onDismissRequest = { backups.askRecreate(null) },
        title = { Text(stringResource(R.string.backup_corrupted_title, job.name), modifier = Modifier.semantics { contentDescription = "backup_corrupted_title" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                job.corruptedReason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text(stringResource(R.string.backup_corrupted_text))
                if (reachable != null && job.id !in reachable) Text(
                    stringResource(R.string.backup_corrupted_connect, missingEnds(backups, job.id, reachable)),
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { contentDescription = "backup_corrupted_connect" })
            }
        },
        confirmButton = {
            TextButton(enabled = reachable?.contains(job.id) == true, onClick = {
                backups.askRecreate(null)
                backups.recreate(job.id)
            }, modifier = Modifier.semantics { contentDescription = "backup_recreate_confirm" }) { Text(stringResource(R.string.backup_recreate)) }
        },
        dismissButton = {
            TextButton(onClick = { backups.askRecreate(null) }, modifier = Modifier.semantics { contentDescription = "backup_recreate_not_now" }) {
                Text(stringResource(R.string.backup_due_not_now)) }
        },
    )
}

/** What a job is missing, worked out by the engine. Reads the providers, so off the main thread. */
@Composable
private fun missingEnds(backups: BackupClient, jobId: String, reachable: Set<String>?): String {
    // Asked again each time the reachable set is, so it follows a drive coming or going.
    val text by produceState("", jobId, reachable) { value = withContext(Dispatchers.IO) { backups.missingEnds(jobId) } }
    return text
}

/** How many snapshots a job has, and when the newest was taken. */
@Composable
fun SnapshotsLine(snapshots: app.fayaz.otgmaster.engine.BackupDoor.Snapshots?) {
    val time = snapshots?.latestTime ?: return
    if (snapshots.count > 0) Text(stringResource(R.string.backup_snapshots, snapshots.count, Format.dateTime(time)), style = MaterialTheme.typography.bodySmall)
}

private fun copy(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("OTG Master backup password", text).apply {
        // Android 13+: keep it out of the clipboard preview and history, as password managers do.
        description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    })
}
