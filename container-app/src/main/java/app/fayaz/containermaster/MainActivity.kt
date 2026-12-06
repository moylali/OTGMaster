package app.fayaz.containermaster

import android.os.Environment
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import android.widget.Toast
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.fayaz.otgmaster.applySystemBarAppearance
import app.fayaz.otgmaster.feedback.FeedbackActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Container Master's screen, laid out the way OTG Master's is: a top bar with the open
 * containers (a badge with their count) and Settings; below it, choose a file, the form for
 * the format the file turns out to be, Unlock, and the log with Report issue, Clear and Copy.
 * The open containers, with Lock and Lock all, are in a panel from the top bar's icon, as OTG
 * Master's mounted drives are. Every control carries a content description, which the E2E
 * suite finds it by.
 */
class MainActivity : FragmentActivity() {
    /** A file handed over by Open with, until the screen has taken it. */
    private val incoming = mutableStateOf<Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewedUri(intent)?.let { incoming.value = it }
    }

    private fun viewedUri(intent: Intent?): Uri? = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val prefs = ContainerMasterApp.prefs(this)
        incoming.value = viewedUri(intent)
        setContent {
            var theme by remember { mutableStateOf(prefs.getString(ContainerMasterApp.THEME, "SYSTEM") ?: "SYSTEM") }
            val dark = when (theme) { "LIGHT" -> false; "DARK" -> true; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) { applySystemBarAppearance(dark) }
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Screen(theme, incoming.value, { incoming.value = null }) { t -> theme = t; prefs.edit().putString(ContainerMasterApp.THEME, t).apply() }
                }
            }
        }
    }
}

/** Formats that open without a password: an Open button, and Open with mounts them at once. */
/**
 * Files that are part of a backup folder: a restic repository's config (its contents are
 * encrypted, so only its name tells), and a macOS sparse bundle's Info.plist, Info.bckup and token.
 */
private val BACKUP_FOLDER_FILES = setOf("config", "Info.plist", "Info.bckup", "token")

/**
 * Where the folder picker starts for a backup folder whose [file] was chosen: the file's folder
 * when the document ID says it, else null (the picker opens where it was last).
 *
 * Path-shaped IDs (the phone's storage, "primary:Download/cm-restic/config"; OTG Master's drives;
 * the Downloads root's "raw:/storage/emulated/0/Download/…") give the folder itself. The Downloads
 * root otherwise hands out MediaStore IDs ("msf:37331", on Android 11, 16 and 17) that hold no path,
 * and nothing tells an app their folder: MediaStore hides other apps' files from the query,
 * MediaStore.getMediaUri refuses the Downloads provider, and its findDocumentPath needs
 * MANAGE_DOCUMENTS. Every file it lists is under Download, so the picker starts there, one tap from
 * the folder.
 */
private fun parentFolder(file: Uri): Uri? = runCatching {
    val id = DocumentsContract.getDocumentId(file)
    when {
        id.startsWith("raw:") -> storageFolder(java.io.File(id.removePrefix("raw:")).parent)
        '/' in id -> DocumentsContract.buildDocumentUri(file.authority, id.substringBeforeLast('/'))
        file.authority == "com.android.providers.downloads.documents" ->
            DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_DOCUMENTS, "primary:" + Environment.DIRECTORY_DOWNLOADS)
        else -> null
    }
}.getOrNull()

private const val EXTERNAL_STORAGE_DOCUMENTS = "com.android.externalstorage.documents"

/** A raw path under the phone's own storage as that folder's document in the storage provider. */
private fun storageFolder(path: String?): Uri? {
    val base = "/storage/emulated/0/"
    if (path == null || !path.startsWith(base)) return null
    return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_DOCUMENTS, "primary:" + path.removePrefix(base))
}

private val NO_PASSWORD = setOf(ContainerFormat.ZIP, ContainerFormat.ISO, ContainerFormat.TAR, ContainerFormat.TARGZ)

private fun Modifier.desc(d: String) = this.semantics { contentDescription = d }.testTag(d)

private data class Picked(val uri: Uri, val name: String, val format: ContainerFormat, val passwordId: String?,
                          /** A VeraCrypt file's hidden volume opens under its own ID. */
                          val hiddenPasswordId: String? = null)

/** The form's widest in landscape; OTG Master uses the same. */
private val LANDSCAPE_FORM_WIDTH = 640.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun Screen(theme: String, incoming: Uri?, onIncomingTaken: () -> Unit, onTheme: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The engine runs in another process (Milestone 2b): the screen holds copies, refreshed
    // whenever the engine announces a change.
    val engine = remember { EngineClient(context) }
    var state by remember { mutableStateOf(EngineClient.State(emptyList(), emptyList(), 15)) }
    LaunchedEffect(Unit) {
        engine.states().collect { state = withContext(Dispatchers.IO) { runCatching { engine.state() }.getOrDefault(state) } }
    }
    val open = state.open
    val logs = state.logs
    var picked by remember { mutableStateOf<Picked?>(null) }
    // A disk image's volumes (F20), read once it is picked; null until then.
    var slices by remember { mutableStateOf<List<EngineClient.Slice>?>(null) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var pim by remember { mutableStateOf("") }
    // VeraCrypt's options beyond password and PIM, as OTG Master's form has them.
    var vc by remember { mutableStateOf(VcFormState()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showOpen by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val prefs = remember { ContainerMasterApp.prefs(context) }
    val saved = remember { SavedPasswords(context) }
    var remember by remember { mutableStateOf(prefs.getBoolean(ContainerMasterApp.REMEMBER_PASSWORDS, false)) }
    var readOnly by remember { mutableStateOf(prefs.getBoolean(ContainerMasterApp.READ_ONLY, true)) }
    val savedWrong = stringResource(R.string.saved_password_wrong)
    val savedUnreadable = stringResource(R.string.saved_password_unreadable)
    val already = stringResource(R.string.already_open)
    val failed = stringResource(R.string.open_failed, "%s")

    fun openWithoutPassword(p: Picked) {
        busy = true; message = null
        SessionService.start(context)
        scope.launch {
            message = withContext(Dispatchers.IO) {
                when (val r = engine.open(p.format, p.uri, p.name)) {
                    is EngineClient.OpenResult.Ok -> null
                    EngineClient.OpenResult.AlreadyOpen -> already
                    EngineClient.OpenResult.WrongPassword -> failed.replace("%s", "wrong password")
                    is EngineClient.OpenResult.Failed -> failed.replace("%s", r.message)
                }
            }
            busy = false
            if (message == null) { picked = null; showOpen = true }
        }
    }

    // A file chosen with the button, or handed over by Open with ([handedOver]): its format, then
    // the saved password if there is one; a file handed over that needs no password opens at once.
    fun take(uri: Uri, handedOver: Boolean) {
            message = null
            // Options belong to one volume: keyfiles or protection set for the last file must
            // not carry over to the next one.
            vc = VcFormState()
            scope.launch {
                picked = withContext(Dispatchers.IO) {
                    // A picked folder's name is on its document, not on the tree URI.
                    val nameUri = if (DocumentsContract.isTreeUri(uri))
                        DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)) else uri
                    val name = runCatching { context.contentResolver.query(nameUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull() ?: uri.lastPathSegment ?: "container"
                    val d = runCatching { engine.detect(uri, name) }.getOrDefault(EngineClient.Detected(ContainerFormat.VERACRYPT, null))
                    if (d.problem != null) { message = d.problem; null } else Picked(uri, name, d.format, d.passwordId, d.hiddenPasswordId)
                }
                // A saved password for this container: the phone's lock, then open it with that.
                val p = picked
                // The outer volume's ID, or the hidden volume's: a password saved for either opens it.
                val savedId = if (p == null || !remember) null else withContext(Dispatchers.IO) {
                    listOfNotNull(p.passwordId, p.hiddenPasswordId).firstOrNull { saved.has(it) }
                }
                if (p != null && savedId != null) {
                    (context as? FragmentActivity)?.askPhoneLock(context.getString(R.string.saved_prompt_title), p.name) {
                        busy = true; message = null
                        SessionService.start(context)
                        scope.launch {
                            message = withContext(Dispatchers.IO) {
                                val s = runCatching { saved.load(savedId) }.getOrNull()
                                    ?: return@withContext savedUnreadable
                                val vc = if (p.format != ContainerFormat.VERACRYPT) null else EngineClient.VeraCryptForm(
                                    cipher = s.cipher ?: "AES", hash = s.hash ?: "SHA512", keyfiles = s.keyfiles.map(Uri::parse))
                                when (val r = engine.open(p.format, p.uri, p.name, s.password, s.pim, writable = !readOnly, veraCrypt = vc)) {
                                    is EngineClient.OpenResult.Ok -> null
                                    // The container's password was changed since: the saved one only fails now.
                                    EngineClient.OpenResult.WrongPassword -> { saved.forget(savedId); savedWrong }
                                    EngineClient.OpenResult.AlreadyOpen -> already
                                    is EngineClient.OpenResult.Failed -> failed.replace("%s", r.message)
                                }
                            }
                            busy = false
                            if (message == null) { picked = null; showOpen = true }
                        }
                    }
                }
                if (handedOver && p != null && p.format in NO_PASSWORD) openWithoutPassword(p)
            }
    }
    // A backup is a folder (a restic repository or a sparse bundle): read access kept, so its packs
    // or bands still read after the picker is gone.
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            take(uri, handedOver = false)
        }
    }
    // Keyfiles: the grant is kept, so a saved password's keyfiles still read on a later unlock.
    fun keep(uris: List<Uri>) = uris.onEach { u ->
        runCatching { context.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }.map { u -> u to (runCatching { context.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull() ?: u.lastPathSegment ?: "keyfile") }
    val pickKeyfiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vc = vc.copy(keyfiles = vc.keyfiles + keep(uris))
    }
    val pickHiddenKeyfiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vc = vc.copy(hiddenKeyfiles = vc.hiddenKeyfiles + keep(uris))
    }
    val chooseFolder = stringResource(R.string.choose_backup_folder)
    // One button for everything. A file chosen inside a backup folder gives access to that file
    // only, and a backup needs its whole folder, so the folder picker opens next, at that folder.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = runCatching { context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull()
        if (name in BACKUP_FOLDER_FILES) {
            Toast.makeText(context, chooseFolder, Toast.LENGTH_LONG).show()
            pickFolder.launch(parentFolder(uri))
        } else take(uri, handedOver = false)
    }
    LaunchedEffect(incoming) { incoming?.let { onIncomingTaken(); take(it, handedOver = true) } }
    LaunchedEffect(picked) {
        slices = null
        val p = picked ?: return@LaunchedEffect
        if (p.format != ContainerFormat.IMAGE) return@LaunchedEffect
        val (list, problem) = withContext(Dispatchers.IO) { runCatching { engine.slices(p.uri, p.name) }.getOrElse { emptyList<EngineClient.Slice>() to it.message } }
        slices = list
        if (problem != null) message = failed.replace("%s", problem)
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    actions = {
                        IconButton(onClick = { showOpen = true }, modifier = Modifier.desc("open_containers")) {
                            BadgedBox(badge = { if (open.isNotEmpty()) Badge { Text(open.size.toString()) } }) {
                                Icon(Icons.Default.Lock, contentDescription = stringResource(R.string.cd_open_containers, open.size))
                            }
                        }
                        IconButton(onClick = { showSettings = true }, modifier = Modifier.desc("settings")) {
                            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                        }
                    },
                )
            },
        ) { padding ->
            // In landscape the form is a centred column, with the rest of the width as margin, as in
            // OTG Master. Measured outside imePadding so the keyboard opening cannot flip it.
            BoxWithConstraints(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }.padding(padding)) {
                val landscape = maxWidth > maxHeight
                Column(
                    Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        (if (landscape) Modifier.widthIn(max = LANDSCAPE_FORM_WIDTH) else Modifier).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        var showTypes by remember { mutableStateOf(false) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.desc("choose_file")) {
                                Text(stringResource(R.string.choose_file))
                            }
                            IconButton(onClick = { showTypes = true }, modifier = Modifier.desc("supported_types")) {
                                Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.supported_types_title))
                            }
                        }
                        if (showTypes) SupportedTypesDialog { showTypes = false }
                        picked?.let { p ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(stringResource(R.string.chosen_file, p.name), Modifier.desc("chosen_file"))
                                    Text(stringResource(when (p.format) {
                                        ContainerFormat.VERACRYPT -> R.string.format_veracrypt
                                        ContainerFormat.LUKS -> R.string.format_luks_later
                                        ContainerFormat.ZIP -> R.string.format_zip_later
                                        ContainerFormat.ISO -> R.string.format_iso
                                        ContainerFormat.AESCRYPT -> R.string.format_aescrypt
                                        ContainerFormat.TAR -> R.string.format_tar
                                        ContainerFormat.TARGZ -> R.string.format_targz
                                        ContainerFormat.SEVENZIP -> R.string.format_7z
                                        ContainerFormat.RESTIC -> R.string.format_restic
                                        ContainerFormat.DMG -> R.string.format_dmg
                                        ContainerFormat.SPARSEBUNDLE -> R.string.format_sparsebundle
                                        ContainerFormat.IMAGE -> R.string.format_image
                                    }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.desc("format"))
                                }
                            }
                        }
                        // The form follows the chosen file's format. VeraCrypt: a password and a PIM.
                        // LUKS and ZIP are recognised and named, and come in later versions.
                        val isLuks = picked?.format == ContainerFormat.LUKS || picked?.format == ContainerFormat.AESCRYPT ||
                            picked?.format == ContainerFormat.SEVENZIP || picked?.format == ContainerFormat.RESTIC || picked?.format == ContainerFormat.DMG ||
                            picked?.format == ContainerFormat.SPARSEBUNDLE
                        val optionalPassword = picked?.format == ContainerFormat.SEVENZIP || picked?.format == ContainerFormat.DMG ||
                            picked?.format == ContainerFormat.SPARSEBUNDLE
                        if (picked == null || picked?.format == ContainerFormat.VERACRYPT || isLuks) {
                            OutlinedTextField(
                                value = password, onValueChange = { password = it },
                                label = { Text(stringResource(if (optionalPassword) R.string.password_if_any else R.string.password)) },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(if (showPassword) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = stringResource(R.string.cd_show_password))
                                    }
                                },
                                singleLine = true, modifier = Modifier.fillMaxWidth().desc("password"),
                            )
                            if (!isLuks) OutlinedTextField(
                                value = pim, onValueChange = { pim = it.filter(Char::isDigit) },
                                label = { Text(stringResource(R.string.pim)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true, modifier = Modifier.fillMaxWidth().desc("pim"),
                            )
                            if (!isLuks) VeraCryptOptionsSection(vc, readOnly, onChange = { vc = it },
                                onAddKeyfiles = { pickKeyfiles.launch(arrayOf("*/*")) },
                                onAddHiddenKeyfiles = { pickHiddenKeyfiles.launch(arrayOf("*/*")) })
                            val wrong = stringResource(R.string.wrong_password)
                            val pimInvalid = stringResource(R.string.pim_invalid)
                            val notSaved = stringResource(R.string.saved_password_no_lock)
                            Button(
                                enabled = picked != null && !busy,
                                modifier = Modifier.desc("unlock"),
                                onClick = {
                                    val p = picked ?: return@Button
                                    val pimValue = if (pim.isEmpty()) null else pim.toIntOrNull()
                                    if (pim.isNotEmpty() && pimValue == null) { message = pimInvalid; return@Button }
                                    val hiddenPimValue = if (vc.hiddenPim.isEmpty()) null else vc.hiddenPim.toIntOrNull()
                                    if (vc.protectHidden && vc.hiddenPim.isNotEmpty() && hiddenPimValue == null) { message = pimInvalid; return@Button }
                                    val chars = password.toCharArray()
                                    // Kept for saving: open() clears what it sends.
                                    val toSave = if (remember && p.passwordId != null) password.toCharArray() else null
                                    val form = if (p.format != ContainerFormat.VERACRYPT) null else EngineClient.VeraCryptForm(
                                        cipher = vc.cipher, hash = vc.hash, keyfiles = vc.keyfiles.map { it.first }, backupHeader = vc.backupHeader,
                                        hiddenPassword = if (vc.protectHidden && !readOnly) vc.hiddenPassword.toCharArray() else null,
                                        hiddenPim = hiddenPimValue, hiddenKeyfiles = vc.hiddenKeyfiles.map { it.first },
                                        hiddenCipher = vc.hiddenCipher, hiddenHash = vc.hiddenHash)
                                    busy = true; message = null
                                    // Started from the visible screen, before the key derivation (F4).
                                    SessionService.start(context)
                                    scope.launch {
                                        message = withContext(Dispatchers.IO) {
                                            try {
                                                when (val r = engine.open(p.format, p.uri, p.name, chars, pimValue, writable = !readOnly, veraCrypt = form)) {
                                                    is EngineClient.OpenResult.Ok ->
                                                        // Saved only once it has opened, so a typo is never kept; under the ID of
                                                        // what opened, the hidden volume's when its password was typed.
                                                        if (toSave != null && !saved.save(r.id ?: p.passwordId!!, toSave, pimValue,
                                                                form?.cipher, form?.hash, form?.keyfiles.orEmpty().map { it.toString() })) notSaved else null
                                                    EngineClient.OpenResult.WrongPassword -> wrong
                                                    EngineClient.OpenResult.AlreadyOpen -> already
                                                    is EngineClient.OpenResult.Failed -> failed.replace("%s", r.message)
                                                }
                                            } finally {
                                                toSave?.fill('\u0000')
                                            }
                                        }
                                        busy = false
                                        if (message == null || message == notSaved) { password = ""; pim = ""; vc = VcFormState(); picked = null; showOpen = true }
                                    }
                                },
                            ) { Text(stringResource(if (busy) R.string.unlocking else if (optionalPassword) R.string.open_archive else R.string.unlock)) }
                        }
                        if (picked?.format in NO_PASSWORD) {
                            Button(enabled = !busy, modifier = Modifier.desc("open_zip"), onClick = {
                                picked?.let { openWithoutPassword(it) }
                            }) { Text(stringResource(R.string.open_archive)) }
                        }
                        // A disk image: each volume opens on its own, read-only, and the list stays up so a
                        // sibling can be opened after it.
                        if (picked?.format == ContainerFormat.IMAGE) slices?.let { list ->
                            for (sl in list) {
                                Card(Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(sl.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.desc("slice_${sl.number}"))
                                            Text(stringResource(R.string.image_slice_details,
                                                android.text.format.Formatter.formatFileSize(context, sl.bytes), sl.fileSystem ?: sl.problem ?: ""),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (sl.problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.desc("slice_${sl.number}_details"))
                                        }
                                        Button(enabled = !busy && sl.problem == null && sl.fileSystem != null,
                                            modifier = Modifier.desc("open_slice_${sl.number}"), onClick = {
                                                val p = picked ?: return@Button
                                                busy = true; message = null
                                                SessionService.start(context)
                                                scope.launch {
                                                    message = withContext(Dispatchers.IO) {
                                                        when (val r = engine.openSlice(p.uri, p.name, sl.number)) {
                                                            is EngineClient.OpenResult.Ok -> null
                                                            EngineClient.OpenResult.AlreadyOpen -> already
                                                            EngineClient.OpenResult.WrongPassword -> failed.replace("%s", "wrong password")
                                                            is EngineClient.OpenResult.Failed -> failed.replace("%s", r.message)
                                                        }
                                                    }
                                                    busy = false
                                                    if (message == null) showOpen = true
                                                }
                                            }) { Text(stringResource(R.string.open_archive)) }
                                    }
                                }
                            }
                        }
                        message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.desc("message")) }

                        LogsSection(logs)
                    }
                }
            }
        }

        if (showOpen) SidePanel(stringResource(R.string.open_containers), "close_open_containers", { showOpen = false }) {
            if (open.isEmpty()) Text(stringResource(R.string.none_open), Modifier.desc("none_open"))
            for (s in open) {
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(s.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.desc("open_${s.id}"))
                        Text(stringResource(if (s.readOnly) R.string.open_details else R.string.open_details_writable,
                            if (s.format in setOf("ZIP", "ISO", "AES Crypt", "TAR", "TAR.GZ", "7z", "restic")) s.fileSystem else "${s.format}, ${s.fileSystem}"),
                            style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(onClick = {
                                scope.launch(Dispatchers.IO) { engine.lock(s.id) }
                            }, modifier = Modifier.desc("lock_${s.id}")) { Text(stringResource(R.string.lock)) }
                        }
                    }
                }
            }
            if (open.isNotEmpty()) {
                Button(onClick = {
                    scope.launch(Dispatchers.IO) { engine.lockAll() }
                }, modifier = Modifier.fillMaxWidth().desc("lock_all")) { Text(stringResource(R.string.lock_all)) }
            }
        }

        // Settings as OTG Master has them: one row per setting with its current value, each
        // opening a dialog with the rest, so no setting pushes the others down the panel.
        if (showSettings) SidePanel(stringResource(R.string.settings), "close_settings", { showSettings = false }) {
            val on = stringResource(R.string.on); val off = stringResource(R.string.off)
            val themeLabel = mapOf("SYSTEM" to R.string.theme_system, "LIGHT" to R.string.theme_light, "DARK" to R.string.theme_dark)
            SettingsDialogRow("theme", stringResource(R.string.theme), stringResource(themeLabel[theme] ?: R.string.theme_system)) {
                for ((value, label) in themeLabel) {
                    Row(Modifier.fillMaxWidth().clickable { onTheme(value) }.desc("theme_$value"), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = theme == value, onClick = { onTheme(value) })
                        Text(stringResource(label))
                    }
                }
            }
            var idle by remember(state.idleMinutes) { mutableStateOf(state.idleMinutes) }
            SettingsDialogRow("idle", stringResource(R.string.idle_lock),
                if (idle == 0) stringResource(R.string.idle_never) else pluralStringResource(R.plurals.idle_minutes, idle, idle)) {
                for (m in listOf(1, 5, 15, 30, 60, 0)) {
                    val pickIdle = {
                        idle = m
                        scope.launch(Dispatchers.IO) { engine.setIdle(m) }
                    }
                    Row(Modifier.fillMaxWidth().clickable { pickIdle() }.desc("idle_$m"), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = idle == m, onClick = { pickIdle() })
                        Text(if (m == 0) stringResource(R.string.idle_never) else pluralStringResource(R.plurals.idle_minutes, m, m))
                    }
                }
            }
            var screenOff by remember { mutableStateOf(prefs.getBoolean(ContainerMasterApp.LOCK_ON_SCREEN_OFF, false)) }
            SettingsDialogRow("screen_off", stringResource(R.string.lock_on_screen_off), if (screenOff) on else off) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.lock_on_screen_off), Modifier.weight(1f))
                    Switch(checked = screenOff, onCheckedChange = {
                        screenOff = it; prefs.edit().putBoolean(ContainerMasterApp.LOCK_ON_SCREEN_OFF, it).apply()
                    }, modifier = Modifier.desc("lock_on_screen_off"))
                }
            }
            SettingsDialogRow("read_only", stringResource(R.string.read_only_mode), if (readOnly) on else off) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.read_only_mode), Modifier.weight(1f))
                    Switch(checked = readOnly, onCheckedChange = {
                        readOnly = it; prefs.edit().putBoolean(ContainerMasterApp.READ_ONLY, it).apply()
                    }, modifier = Modifier.desc("read_only_mode"))
                }
                Text(stringResource(R.string.read_only_mode_description), style = MaterialTheme.typography.bodySmall)
            }
            SettingsDialogRow("remember", stringResource(R.string.remember_passwords), if (remember) on else off) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.remember_passwords), Modifier.weight(1f))
                    Switch(checked = remember, onCheckedChange = {
                        remember = it; prefs.edit().putBoolean(ContainerMasterApp.REMEMBER_PASSWORDS, it).apply()
                    }, modifier = Modifier.desc("remember_passwords"))
                }
                Text(stringResource(R.string.remember_passwords_description), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    saved.forgetAll()
                    Toast.makeText(context, R.string.saved_passwords_forgotten, Toast.LENGTH_SHORT).show()
                }, modifier = Modifier.desc("forget_passwords")) { Text(stringResource(R.string.forget_passwords)) }
            }
            val versionText = if (BuildConfig.GIT_COMMIT.isEmpty()) stringResource(R.string.version_label_release, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                else stringResource(R.string.version_label, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, BuildConfig.GIT_COMMIT)
            SettingsDialogRow("version", stringResource(R.string.app_version), versionText) {
                Row(Modifier.fillMaxWidth().clickable {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_version), versionText))
                }.padding(vertical = 4.dp).desc("version"), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(versionText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.cd_copy_version))
                }
            }
            val uriHandler = LocalUriHandler.current
            val donateUrl = stringResource(R.string.donate_url)
            val supportUrl = stringResource(R.string.support_page_url)
            SettingsDialogRow("donate", stringResource(R.string.donate_title), stringResource(R.string.donate_summary)) {
                // As OTG Master's: Ko-fi's own button, a sentence linking the site's Support section, and thanks.
                Image(
                    painter = painterResource(R.drawable.kofi_button),
                    contentDescription = stringResource(R.string.donate_kofi),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp).height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { uriHandler.openUri(donateUrl) }
                        .testTag("donate_kofi"),
                )
                val linkWord = stringResource(R.string.support_page_link)
                val sentence = stringResource(R.string.support_page_text, linkWord)
                val linkAt = sentence.indexOf(linkWord)
                val linkColor = MaterialTheme.colorScheme.primary
                Text(
                    buildAnnotatedString {
                        append(sentence)
                        if (linkAt >= 0) addLink(
                            LinkAnnotation.Url(supportUrl, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))),
                            linkAt, linkAt + linkWord.length,
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).testTag("donate_support_link"),
                )
                Text(stringResource(R.string.donate_thank_you), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

/**
 * One settings entry, as OTG Master's: the setting's name and its current value, and a chevron.
 * Tapping it opens a dialog with the rest. [id] names the row ("settings_row_<id>") and the dialog
 * ("settings_dialog_<id>") for tests; Close and tapping outside both come back to the list.
 */
@Composable
private fun SettingsDialogRow(id: String, title: String, summary: String, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingsLinkRow(id, title, summary) { open = true }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            // A dialog is its own window: the panel's testTagsAsResourceId does not reach into it.
            modifier = Modifier.semantics { contentDescription = "settings_dialog_$id"; testTagsAsResourceId = true },
            title = { Text(title) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { content() } },
            confirmButton = {
                TextButton(onClick = { open = false }, modifier = Modifier.desc("settings_dialog_close")) { Text(stringResource(R.string.close)) }
            },
        )
    }
}

/** The VeraCrypt form's options, held by the screen; keyfiles with their display names. */
private data class VcFormState(
    val open: Boolean = false,
    val cipher: String = "AES", val hash: String = "SHA512",
    val keyfiles: List<Pair<Uri, String>> = emptyList(),
    val backupHeader: Boolean = false,
    val protectHidden: Boolean = false, val hiddenPassword: String = "", val hiddenPim: String = "",
    val hiddenKeyfiles: List<Pair<Uri, String>> = emptyList(), val hiddenCipher: String = "AES", val hiddenHash: String = "SHA512",
)

private val CIPHERS = app.fayaz.otgmaster.veracrypt.VeraCryptCipher.entries.filter { it.isSupported }.map { it.name to it.displayName }
private val HASHES = app.fayaz.otgmaster.veracrypt.VeraCryptHash.entries.filter { it.isSupported }.map { it.name to it.displayName }

/**
 * VeraCrypt's options, as OTG Master's form has them: encryption and hash (VeraCrypt's form asks
 * for them too; the defaults are its own, AES and SHA-512), keyfiles, the backup header, and, for
 * a container opened for writing, protection of its hidden volume. Folded away until asked for.
 */
@Composable
private fun VeraCryptOptionsSection(s: VcFormState, readOnly: Boolean, onChange: (VcFormState) -> Unit,
                                    onAddKeyfiles: () -> Unit, onAddHiddenKeyfiles: () -> Unit) {
    TextButton(onClick = { onChange(s.copy(open = !s.open)) }, modifier = Modifier.desc("vc_options")) {
        Text(stringResource(if (s.open) R.string.vc_fewer_options else R.string.vc_more_options))
    }
    if (!s.open) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(stringResource(R.string.vc_encryption), "vc_cipher", CIPHERS, s.cipher) { onChange(s.copy(cipher = it)) }
        Choice(stringResource(R.string.vc_hash), "vc_hash", HASHES, s.hash) { onChange(s.copy(hash = it)) }
        Keyfiles(s.keyfiles, "keyfiles", onAddKeyfiles) { onChange(s.copy(keyfiles = emptyList())) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.vc_backup_header), Modifier.weight(1f))
            Switch(checked = s.backupHeader, onCheckedChange = { onChange(s.copy(backupHeader = it)) }, modifier = Modifier.desc("backup_header"))
        }
        // Protection guards writes, so it is offered only with Read-only mode off.
        if (!readOnly) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.vc_protect_hidden), Modifier.weight(1f))
                Switch(checked = s.protectHidden, onCheckedChange = { onChange(s.copy(protectHidden = it)) }, modifier = Modifier.desc("protect_hidden"))
            }
            if (s.protectHidden) {
                Text(stringResource(R.string.vc_protect_hidden_description), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = s.hiddenPassword, onValueChange = { onChange(s.copy(hiddenPassword = it)) },
                    label = { Text(stringResource(R.string.vc_hidden_password)) }, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true,
                    modifier = Modifier.fillMaxWidth().desc("hidden_password"))
                OutlinedTextField(value = s.hiddenPim, onValueChange = { onChange(s.copy(hiddenPim = it.filter(Char::isDigit))) },
                    label = { Text(stringResource(R.string.vc_hidden_pim)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.fillMaxWidth().desc("hidden_pim"))
                Choice(stringResource(R.string.vc_hidden_encryption), "hidden_cipher", CIPHERS, s.hiddenCipher) { onChange(s.copy(hiddenCipher = it)) }
                Choice(stringResource(R.string.vc_hidden_hash), "hidden_hash", HASHES, s.hiddenHash) { onChange(s.copy(hiddenHash = it)) }
                Keyfiles(s.hiddenKeyfiles, "hidden_keyfiles", onAddHiddenKeyfiles) { onChange(s.copy(hiddenKeyfiles = emptyList())) }
            }
        }
    }
}

/**
 * A setting with a few values: a button showing the current one, opening a dialog with one radio
 * row per value. A dialog rather than a dropdown, so every value is in view (8 encryptions).
 */
@Composable
private fun Choice(label: String, desc: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().desc(desc)) {
        Text("$label: ${options.firstOrNull { it.first == selected }?.second ?: selected}", Modifier.weight(1f))
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        modifier = Modifier.semantics { contentDescription = "${desc}_dialog"; testTagsAsResourceId = true },
        title = { Text(label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for ((value, text) in options) {
                    Row(Modifier.fillMaxWidth().clickable { onSelect(value); open = false }.desc("${desc}_$value"),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value); open = false })
                        Text(text)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.close)) } },
    )
}

/** The keyfiles chosen so far, in order, with Add and Clear. */
@Composable
private fun Keyfiles(files: List<Pair<Uri, String>>, desc: String, onAdd: () -> Unit, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(if (files.isEmpty()) stringResource(R.string.vc_no_keyfiles) else stringResource(R.string.vc_keyfiles, files.joinToString(", ") { it.second }),
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.desc("${desc}_list"))
        Row {
            TextButton(onClick = onAdd, modifier = Modifier.desc("add_$desc")) { Text(stringResource(R.string.vc_add_keyfiles)) }
            if (files.isNotEmpty()) TextButton(onClick = onClear, modifier = Modifier.desc("clear_$desc")) { Text(stringResource(R.string.vc_clear_keyfiles)) }
        }
    }
}

/**
 * What Choose a file opens: every format, and for the two that are folders (a restic repository,
 * a macOS sparse bundle) which file in the folder to choose.
 */
@Composable
private fun SupportedTypesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { contentDescription = "supported_types_dialog"; testTagsAsResourceId = true },
        title = { Text(stringResource(R.string.supported_types_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (line in stringArrayResource(R.array.supported_types)) Text("• $line", style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.supported_folders_heading), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp))
                for (line in stringArrayResource(R.array.supported_folders)) Text("• $line", style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.desc("supported_types_close")) { Text(stringResource(R.string.close)) } },
    )
}

/** A settings row that does [onClick] itself: here, open its dialog. */
@Composable
private fun SettingsLinkRow(id: String, title: String, summary: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).desc("settings_row_$id").padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
        HorizontalDivider()
    }
}

@Composable
private fun LogsSection(logs: List<String>) {
    val context = LocalContext.current
    val engine = remember { EngineClient(context) }
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        val label = stringResource(R.string.logs)
        Text(label, style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { context.startActivity(Intent(context, FeedbackActivity::class.java)) },
                modifier = Modifier.desc("report_issue")) {
                Text(stringResource(app.fayaz.otgmaster.common.R.string.feedback_report_issue))
            }
            IconButton(onClick = { scope.launch(Dispatchers.IO) { engine.clearLogs() } }, modifier = Modifier.desc("clear_logs")) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_clear_logs))
            }
            IconButton(onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText(label, logs.joinToString("\n")))
            }, modifier = Modifier.desc("copy_logs")) {
                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.cd_copy_logs))
            }
        }
    }
    Card(Modifier.fillMaxWidth().height(180.dp)) {
        // Newest first, as in OTG Master, so the latest step shows without scrolling.
        LazyColumn(Modifier.padding(8.dp).desc("log")) {
            items(logs.asReversed()) { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** A panel sliding in from the end, over a scrim, like OTG Master's settings drawer. */
@Composable
private fun SidePanel(title: String, closeDesc: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).clickable(onClick = onDismiss))
        Surface(Modifier.fillMaxHeight().width(320.dp).align(Alignment.CenterEnd), tonalElevation = 4.dp) {
            Column(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                    .padding(16.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = onDismiss, modifier = Modifier.desc(closeDesc)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp)) { content() }
            }
        }
    }
}

/**
 * The phone's lock in front of a saved password: a fingerprint (class 3) or the screen lock,
 * as OTG Master's Auto mount asks. [onOk] runs on the main thread after it is given; the
 * keystore then releases the password key for [app.fayaz.otgmaster.security.AndroidLockKeys.WINDOW_SECONDS].
 * Cancelling leaves the form for typing the password.
 */
private fun FragmentActivity.askPhoneLock(title: String, subtitle: String, onOk: () -> Unit) {
    val prompt = androidx.biometric.BiometricPrompt(this, androidx.core.content.ContextCompat.getMainExecutor(this),
        object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) = onOk()
        })
    val info = androidx.biometric.BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle(subtitle)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        info.setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
            androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    } else {
        info.setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText(getString(R.string.saved_prompt_type_instead))
    }
    prompt.authenticate(info.build())
}
