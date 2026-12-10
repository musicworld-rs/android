package rs.musicworld.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rs.musicworld.android.R
import rs.musicworld.android.engine.NativeEngine
import rs.musicworld.android.storage.AppPrefs
import rs.musicworld.android.storage.AssetStore
import rs.musicworld.android.storage.InstalledAssets

/** Something long-running on the home screen: [progress] is 0..1, or null while it can't be measured. */
private data class Busy(val label: String, val progress: Float? = null, val note: String? = null)

/** One plain-language line saying which music the game will play. */
internal fun musicSummary(assets: InstalledAssets, prefs: AppPrefs): String = when {
    prefs.midiOnly && assets.sf2File != null -> "SoundFont music"
    assets.phoneTrackCount > 0 -> "Phone-exact music from your firmware"
    assets.recordedTrackCount > 0 -> "Recorded music (${assets.recordedTrackCount} tracks)"
    assets.sf2File != null -> "SoundFont music"
    else -> "Sound effects only. Add music below."
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    store: AssetStore,
    assets: InstalledAssets,
    prefs: AppPrefs,
    onAssetsChanged: () -> Unit,
    onPrefsChanged: (AppPrefs) -> Unit,
    onLaunchGame: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val context = LocalContext.current
    var busy by remember { mutableStateOf<Busy?>(null) }
    var showGuide by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var reportToShow by remember { mutableStateOf<String?>(null) }
    val mascots by produceState<MascotSprites?>(null, assets.pxoFile, assets.pxoFile?.lastModified()) {
        val file = assets.pxoFile
        value = if (file == null) {
            null
        } else {
            withContext(Dispatchers.Default) {
                MascotSprites.decode(NativeEngine.nativeMascotSprites(file.absolutePath))
            }
        }
    }

    fun runImport(label: String, task: () -> Result<String>) {
        scope.launch {
            busy = Busy(label)
            val res = withContext(Dispatchers.IO) { task() }
            busy = null
            onAssetsChanged()
            snackbar.showSnackbar(res.fold({ it }, { it.message ?: "Import failed" }))
        }
    }

    fun runFirmwareImport(uris: List<Uri>) {
        scope.launch {
            busy = Busy("Reading firmware…")
            val poll = launch {
                while (true) {
                    delay(500)
                    val p = NativeEngine.nativeImportProgress()
                    if (p > 0) {
                        busy = Busy(
                            label = "Rendering the phone's music · ${p / 10}%",
                            progress = p / 1000f,
                            note = "This takes a few minutes. Keep the app open.",
                        )
                    }
                }
            }
            val (ok, report) = withContext(Dispatchers.IO) { store.importFirmware(uris, renderMusic = true) }
            poll.cancel()
            busy = null
            onAssetsChanged()
            reportToShow = report
            snackbar.showSnackbar(if (ok) "Game imported from your firmware" else "Couldn't get the game from those files")
        }
    }

    val pickFirmware = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) runFirmwareImport(uris)
    }
    val pickPxo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runImport("Checking MusicWorld.pxo…") { store.importPxo(uri) }
    }
    val pickAudioFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runImport("Copying recordings…") { store.importAudioFolder(uri) }
    }
    val pickSf2 = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runImport("Adding SoundFont…") { store.importSoundfont(uri) }
    }
    val importSave = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runImport("Importing save…") { store.importSave(uri) }
    }
    val exportSave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) runImport("Exporting save…") { store.exportSave(uri) }
    }
    val importFirmware = { pickFirmware.launch(arrayOf("*/*")) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumTopAppBar(
                title = { Text("Music World", fontWeight = FontWeight.ExtraBold) },
                actions = {
                    IconButton(onClick = { showGuide = true }) {
                        Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = "Help & guide")
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            item {
                HeroCard(
                    mascots = mascots.takeIf { assets.isReady && busy == null },
                    assets = assets,
                    prefs = prefs,
                    busy = busy,
                    onPlay = onLaunchGame,
                    onImportFirmware = importFirmware,
                    onPickPxo = { pickPxo.launch(arrayOf("*/*")) },
                    onOpenGuide = { showGuide = true },
                )
            }

            if (assets.isReady) {
                item {
                    Section("Your files") {
                        FileRow(
                            icon = Icons.Rounded.Album,
                            title = "Game",
                            subtitle = when {
                                assets.pxoName == null -> "MusicWorld.pxo"
                                assets.pxoName.endsWith("(from firmware)") -> "From your phone firmware"
                                else -> assets.pxoName
                            },
                            ready = true,
                        ) {
                            TextButton(onClick = { pickPxo.launch(arrayOf("*/*")) }, enabled = busy == null) {
                                Text("Change")
                            }
                        }
                        RowDivider()
                        FileRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = "Music",
                            subtitle = when {
                                assets.phoneTrackCount > 0 -> "Phone-exact · ${assets.phoneTrackCount} tracks"
                                assets.recordedTrackCount > 0 -> "Recordings · ${assets.recordedTrackCount} tracks"
                                else -> "Optional · a folder of FLAC recordings"
                            },
                            ready = assets.flacCount > 0,
                        ) {
                            if (assets.flacCount > 0) {
                                IconButton(onClick = {
                                    store.clearFlacAudio()
                                    onAssetsChanged()
                                }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove music")
                                }
                            } else {
                                TextButton(onClick = { pickAudioFolder.launch(null) }, enabled = busy == null) {
                                    Text("Add")
                                }
                            }
                        }
                        RowDivider()
                        FileRow(
                            icon = Icons.Rounded.AudioFile,
                            title = "SoundFont",
                            subtitle = assets.sf2Name?.takeIf { assets.sf2File != null }
                                ?: "Optional · plays the game's MIDI music",
                            ready = assets.sf2File != null,
                        ) {
                            if (assets.sf2File != null) {
                                IconButton(onClick = {
                                    store.clearSoundfont()
                                    onAssetsChanged()
                                }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove SoundFont")
                                }
                            } else {
                                TextButton(onClick = { pickSf2.launch(arrayOf("*/*")) }, enabled = busy == null) {
                                    Text("Add")
                                }
                            }
                        }
                        RowDivider()
                        FileRow(
                            icon = Icons.Rounded.Save,
                            title = "Save data",
                            subtitle = if (assets.saveExists) "Progress saved" else "Created when you play",
                            ready = assets.saveExists,
                        ) {
                            SaveMenu(
                                saveExists = assets.saveExists,
                                onImport = { importSave.launch(arrayOf("*/*")) },
                                onExport = { exportSave.launch("MusicWorld.txt") },
                                onReset = { showResetConfirm = true },
                            )
                        }
                    }
                }

                item {
                    Section("Phone firmware") {
                        LinkRow(
                            icon = Icons.Rounded.Memory,
                            title = "Import from phone firmware",
                            subtitle = "Gets the game and phone-exact music",
                            enabled = busy == null,
                            onClick = importFirmware,
                        )
                        RowDivider()
                        LinkRow(
                            icon = Icons.AutoMirrored.Rounded.HelpOutline,
                            title = "Help & guide",
                            subtitle = "Where to find the files, and what each step does",
                            onClick = { showGuide = true },
                        )
                        assets.firmwareReport?.let { report ->
                            RowDivider()
                            LinkRow(
                                icon = Icons.Rounded.Description,
                                title = "Last import report",
                                subtitle = "Copy it into a GitHub issue",
                                onClick = { reportToShow = report },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset save data?") },
            text = { Text("This deletes your high scores and Story Mode progress on this device. It can't be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        store.resetSave()
                        onAssetsChanged()
                        showResetConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } },
        )
    }

    reportToShow?.let { report ->
        AlertDialog(
            onDismissRequest = { reportToShow = null },
            title = { Text("Firmware import report") },
            text = {
                Text(
                    report,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Music World firmware report", report))
                    reportToShow = null
                    scope.launch { snackbar.showSnackbar("Report copied. Paste it into a GitHub issue.") }
                }) { Text("Copy report") }
            },
            dismissButton = { TextButton(onClick = { reportToShow = null }) { Text("Close") } },
        )
    }

    if (showGuide) {
        FirmwareGuideSheet(
            onDismiss = { showGuide = false },
            onImport = if (busy == null) {
                {
                    showGuide = false
                    importFirmware()
                }
            } else {
                null
            },
        )
    }
    if (showSettings) {
        SettingsSheet(
            assets = assets,
            prefs = prefs,
            onPrefsChanged = onPrefsChanged,
            onOpenAbout = {
                showSettings = false
                showAbout = true
            },
            onDismiss = { showSettings = false },
        )
    }
    if (showAbout) {
        AboutSheet(onDismiss = { showAbout = false })
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroCard(
    mascots: MascotSprites?,
    assets: InstalledAssets,
    prefs: AppPrefs,
    busy: Busy?,
    onPlay: () -> Unit,
    onImportFirmware: () -> Unit,
    onPickPxo: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    // The Tuneys stand on the card's top edge, drawn after it so they sit in front.
    val perchHeight = mascots?.perchHeight() ?: 0.dp
    Box {
    ElevatedCard(
        modifier = Modifier.padding(top = if (mascots != null) perchHeight - 6.dp else 0.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(64.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.app_logo),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (assets.isReady) "Ready to play" else "Add your game",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (assets.isReady) {
                            musicSummary(assets, prefs) + if (prefs.unlockAll) " · All songs unlocked" else ""
                        } else {
                            "No game files come with this app. Use your own phone's."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            when {
                busy != null -> BusyBlock(busy)
                assets.isReady -> Button(
                    onClick = onPlay,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Play", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onImportFirmware,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import phone firmware", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Gets the game, and the phone's own music, from your phone's firmware files.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    val onCard = LocalContentColor.current
                    OutlinedButton(
                        onClick = onPickPxo,
                        shape = CircleShape,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = onCard),
                        border = BorderStroke(1.dp, onCard.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("I already have MusicWorld.pxo")
                    }
                    TextButton(
                        onClick = onOpenGuide,
                        colors = ButtonDefaults.textButtonColors(contentColor = onCard),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("How do I get these files?", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    mascots?.let { PerchedTuneys(it, height = perchHeight) }
    }
}

@Composable
private fun BusyBlock(busy: Busy) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        Text(busy.label, style = MaterialTheme.typography.titleMedium)
        if (busy.progress != null) {
            LinearProgressIndicator(progress = { busy.progress }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        busy.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp),
        )
        ElevatedCard(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) { content() }
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 72.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}

@Composable
private fun RowIcon(icon: ImageVector, highlighted: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun FileRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    ready: Boolean,
    trailing: @Composable () -> Unit,
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { RowIcon(icon, highlighted = ready) },
        headlineContent = { Text(title, fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(subtitle) },
        trailingContent = trailing,
    )
}

@Composable
private fun LinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { RowIcon(icon, highlighted = false) },
        headlineContent = { Text(title, fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null) },
    )
}

@Composable
private fun SaveMenu(
    saveExists: Boolean,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onReset: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Save data options")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Import save…") },
                leadingIcon = { Icon(Icons.Rounded.Upload, contentDescription = null) },
                onClick = {
                    open = false
                    onImport()
                },
            )
            DropdownMenuItem(
                text = { Text("Export save…") },
                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                enabled = saveExists,
                onClick = {
                    open = false
                    onExport()
                },
            )
            DropdownMenuItem(
                text = { Text("Reset save…") },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                enabled = saveExists,
                onClick = {
                    open = false
                    onReset()
                },
            )
        }
    }
}
