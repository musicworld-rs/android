package rs.musicworld.android.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rs.musicworld.android.R
import rs.musicworld.android.storage.AppPrefs
import rs.musicworld.android.storage.AssetStore
import rs.musicworld.android.storage.InstalledAssets
import rs.musicworld.android.storage.ScaleMode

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
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var showAbout by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    fun runImport(label: String, task: () -> Result<String>) {
        scope.launch {
            busyLabel = label
            val res = withContext(Dispatchers.IO) { task() }
            busyLabel = null
            onAssetsChanged()
            snackbar.showSnackbar(res.fold({ it }, { it.message ?: "Import failed" }))
        }
    }

    val pickPxo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runImport("Validating PXO4…") { store.importPxo(uri) }
    }
    val pickAudioFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runImport("Copying FLAC audio…") { store.importAudioFolder(uri) }
    }
    val pickSf2 = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runImport("Importing SoundFont…") { store.importSoundfont(uri) }
    }
    val importSave = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runImport("Importing save…") { store.importSave(uri) }
    }
    val exportSave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) runImport("Exporting save…") { store.exportSave(uri) }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Music World",
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "musicworld-rs · Clean-Room Engine",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    FilledTonalIconButton(onClick = { showAbout = true }) {
                        Icon(Icons.Rounded.Info, contentDescription = "About & Credits")
                    }
                    Spacer(Modifier.width(8.dp))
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Expressive Hero Launch Card
            item {
                HeroPlayCard(
                    assets = assets,
                    prefs = prefs,
                    busyLabel = busyLabel,
                    onPickPxo = { pickPxo.launch(arrayOf("*/*")) },
                    onPlay = onLaunchGame,
                )
            }

            // 2. Bring Your Own Files Section
            item {
                SectionHeader("Game Files (Bring Your Own)")
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column {
                        AssetRow(
                            icon = Icons.Rounded.Album,
                            title = "MusicWorld.pxo",
                            subtitle = if (assets.isReady) {
                                "${assets.pxoName ?: "MusicWorld.pxo"} · Verified"
                            } else {
                                "Required · compressed or uncompressed PXO4"
                            },
                            ready = assets.isReady,
                            onPick = { pickPxo.launch(arrayOf("*/*")) },
                            onClear = null,
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        AssetRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = "Hardware FLAC Soundtrack",
                            subtitle = if (assets.flacCount > 0 || assets.soundsCount > 0) {
                                "${assets.flacCount} FLAC track(s), ${assets.soundsCount} SFX WAV(s)"
                            } else {
                                "Optional · pick FLAC/ or Music World/ folder for 100% phone audio"
                            },
                            ready = assets.flacCount > 0,
                            onPick = { pickAudioFolder.launch(null) },
                            onClear = if (assets.flacCount > 0 || assets.soundsCount > 0) {
                                {
                                    store.clearFlacAudio()
                                    onAssetsChanged()
                                }
                            } else {
                                null
                            },
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        AssetRow(
                            icon = Icons.Rounded.AudioFile,
                            title = "General MIDI SoundFont (.sf2)",
                            subtitle = if (assets.sf2File != null) {
                                assets.sf2Name ?: "soundfont.sf2"
                            } else {
                                "Optional · pure-Rust MIDI synthesis fallback"
                            },
                            ready = assets.sf2File != null,
                            onPick = { pickSf2.launch(arrayOf("*/*")) },
                            onClear = if (assets.sf2File != null) {
                                {
                                    store.clearSoundfont()
                                    onAssetsChanged()
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            // 3. Playback & Display Options
            item {
                SectionHeader("Playback & Display")
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Music Source",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = !prefs.midiOnly,
                                    onClick = { onPrefsChanged(prefs.copy(midiOnly = false)) },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                    label = { Text("Hardware FLAC") },
                                )
                                SegmentedButton(
                                    selected = prefs.midiOnly,
                                    onClick = { onPrefsChanged(prefs.copy(midiOnly = true)) },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                    label = { Text("SoundFont MIDI") },
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Viewport Scaling",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = prefs.scaleMode == ScaleMode.FIT_SCREEN,
                                    onClick = { onPrefsChanged(prefs.copy(scaleMode = ScaleMode.FIT_SCREEN)) },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                    icon = { Icon(Icons.Rounded.AspectRatio, null, Modifier.size(18.dp)) },
                                    label = { Text("Fit Screen") },
                                )
                                SegmentedButton(
                                    selected = prefs.scaleMode == ScaleMode.INTEGER_PIXEL,
                                    onClick = { onPrefsChanged(prefs.copy(scaleMode = ScaleMode.INTEGER_PIXEL)) },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                    label = { Text("Integer Pixel") },
                                )
                            }
                        }

                        HorizontalDivider()

                        ToggleRow(
                            icon = Icons.Rounded.LockOpen,
                            title = "Unlock All Modes & Songs",
                            subtitle = "Non-destructive override (same as --unlock-all)",
                            checked = prefs.unlockAll,
                            onCheckedChange = { onPrefsChanged(prefs.copy(unlockAll = it)) },
                        )
                        ToggleRow(
                            icon = Icons.Rounded.Vibration,
                            title = "Hardware Haptics",
                            subtitle = "Trigger phone vibration when in-game Vibration is ON",
                            checked = prefs.hapticsEnabled,
                            onCheckedChange = { onPrefsChanged(prefs.copy(hapticsEnabled = it)) },
                        )
                        ToggleRow(
                            icon = Icons.Rounded.LightMode,
                            title = "Keep Screen On",
                            subtitle = "Prevent sleep during songs and cutscenes",
                            checked = prefs.keepScreenOn,
                            onCheckedChange = { onPrefsChanged(prefs.copy(keepScreenOn = it)) },
                        )
                    }
                }
            }

            // 4. Binary-Compatible Save Manager
            item {
                SectionHeader("Save Data (MusicWorld.txt)")
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Save,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (assets.saveExists) "4,096-byte save active" else "Fresh save (starts on launch)",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "100% binary-compatible with desktop and LG GS290 saves",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { importSave.launch(arrayOf("*/*")) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Upload, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import")
                            }
                            FilledTonalButton(
                                onClick = { exportSave.launch("MusicWorld.txt") },
                                enabled = assets.saveExists,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export")
                            }
                            OutlinedButton(
                                onClick = { showResetConfirm = true },
                                enabled = assets.saveExists,
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Reset save", Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset save data?") },
            text = { Text("This permanently deletes your local MusicWorld.txt high scores and Story Mode progress.") },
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
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showAbout) {
        AboutBottomSheet(onDismiss = { showAbout = false })
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroPlayCard(
    assets: InstalledAssets,
    prefs: AppPrefs,
    busyLabel: String?,
    onPickPxo: () -> Unit,
    onPlay: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (assets.isReady) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        label = "heroColor",
    )
    val contentColor by animateColorAsState(
        targetValue = if (assets.isReady) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        label = "heroContentColor",
    )

    ElevatedCard(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.elevatedCardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(64.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.app_logo),
                        contentDescription = "Music World RS logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (assets.isReady) "Ready to Play" else "Add MusicWorld.pxo",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (assets.isReady) {
                            when {
                                !prefs.midiOnly && assets.flacCount > 0 ->
                                    "Hardware FLAC audio (${assets.flacCount} tracks) active"
                                assets.sf2File != null ->
                                    "Pure-Rust SoundFont MIDI active"
                                else ->
                                    "PXO WAV SFX active · add FLACs or .sf2 for music"
                            }
                        } else {
                            "No copyrighted files are bundled. Select your own LG GS290 MusicWorld.pxo to start."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (assets.isReady) {
                val chipColors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    leadingIconContentColor = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {},
                        label = { Text("PXO4 OK", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp)) },
                        colors = chipColors,
                        border = null,
                    )
                    if (assets.flacCount > 0) {
                        AssistChip(
                            onClick = {},
                            label = { Text("${assets.flacCount} FLACs", fontWeight = FontWeight.SemiBold) },
                            colors = chipColors,
                            border = null,
                        )
                    }
                    if (prefs.unlockAll) {
                        AssistChip(
                            onClick = {},
                            label = { Text("Unlocked", fontWeight = FontWeight.SemiBold) },
                            colors = chipColors,
                            border = null,
                        )
                    }
                }
            }

            if (busyLabel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(vertical = 6.dp),
                ) {
                    LoadingIndicator(modifier = Modifier.size(32.dp))
                    Text(busyLabel, style = MaterialTheme.typography.titleMedium)
                }
            } else {
                Button(
                    onClick = if (assets.isReady) onPlay else onPickPxo,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    Icon(
                        if (assets.isReady) Icons.Rounded.PlayArrow else Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (assets.isReady) "Play Music World" else "Select MusicWorld.pxo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
    )
}

@Composable
private fun AssetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    ready: Boolean,
    onPick: () -> Unit,
    onClear: (() -> Unit)?,
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Surface(
                shape = CircleShape,
                color = if (ready) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (ready) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = if (ready) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        },
        headlineContent = { Text(title, fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(subtitle) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onClear != null) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove")
                    }
                }
                FilledTonalButton(onClick = onPick) {
                    Text(if (ready) "Change" else "Select")
                }
            }
        },
    )
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutBottomSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(48.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.app_logo),
                        contentDescription = "Music World RS logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text(
                    text = "About musicworld-rs",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = "An unofficial, open-source clean-room Rust rewrite of Music World (Com2uS, 2007, LG Cookie / Cookie Fresh GS290), licensed under Apache-2.0.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "Credits:\n• Original Game: Com2uS (Mingyu Kim, Jiyoung Shin, Hyungun Cho, Sarah Choi)\n• Preservation, RE & FLAC Recordings: Buu342 (github.com/buu342)\n• LG GS290 SoundFont: William B. Santos",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Note: Some gameplay mechanics may occasionally behave slightly differently from original LG GS290 hardware — please report any quirks on GitHub Issues!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Disclaimer: Not affiliated with or endorsed by Com2uS or LG Electronics. Zero copyrighted assets are bundled.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/musicworld-rs"))
                    context.startActivity(intent)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape),
            ) {
                Text("Visit github.com/musicworld-rs")
            }
        }
    }
}
