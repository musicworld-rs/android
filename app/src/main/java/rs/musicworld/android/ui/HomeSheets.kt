package rs.musicworld.android.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import rs.musicworld.android.R
import rs.musicworld.android.engine.HapticStyle
import rs.musicworld.android.engine.defaultVibrator
import rs.musicworld.android.engine.playHit
import rs.musicworld.android.storage.AppPrefs
import rs.musicworld.android.storage.InstalledAssets
import rs.musicworld.android.storage.ScaleMode

private const val ISSUES_URL = "https://github.com/musicworld-rs/core/issues"
private const val COMPATIBILITY_URL = "https://github.com/musicworld-rs/core/blob/main/docs/COMPATIBILITY.md"

@Composable
private fun SheetTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
}

@Composable
private fun GuideHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun GuideText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun GuideStep(number: Int, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "$number",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            GuideText(body)
        }
    }
}

/** How to import from phone firmware: where the files come from, the steps, and what to do when it fails. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirmwareGuideSheet(onDismiss: () -> Unit, onImport: (() -> Unit)?) {
    val context = LocalContext.current
    fun open(url: String) = context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetTitle("Import from phone firmware")
            GuideText(
                "Music World came built into some LG phones, such as the GS290 Cookie Fresh. A phone's firmware has " +
                    "the game, and the synth that plays its music. This app reads both from your own copy, so " +
                    "nothing copyrighted ships with the app.",
            )

            GuideHeading("What you need")
            GuideText(
                "Two files from your phone's firmware. On the GS290 and similar LG phones they are:\n" +
                    "• MPEH.fls: the phone's code, including its music synth\n" +
                    "• The CUST .dfat: the phone's built-in files, including the game " +
                    "(named something like COOKIE2_…_CUST.dfat)\n" +
                    "Not sure which files your phone has? Select every file from the package: the app finds them.",
            )

            GuideHeading("Steps")
            GuideStep(
                1,
                "Get your phone's firmware",
                "LG firmware downloads come as a .kdz file. Use one that matches your phone model.",
            )
            GuideStep(
                2,
                "Unpack the .kdz on a computer",
                "The .kdz is encrypted, so this app can't open it. Unpack it with a community KDZ extractor. " +
                    "You'll get several files (on the GS290: MPEH.fls, the CUST .dfat and a few more).",
            )
            GuideStep(
                3,
                "Copy the files to this phone",
                "Your Download folder is fine. Extra files don't hurt: the app picks what it needs.",
            )
            GuideStep(
                4,
                "Tap Import phone firmware",
                "Select the firmware files. To pick more than one, press and hold the first file, then tap the second.",
            )
            GuideStep(
                5,
                "Wait for the music",
                "Getting the game takes seconds. The music is then played through the phone's own synth, which " +
                    "takes a few minutes. Keep the app open. You only do this once.",
            )

            GuideHeading("What you get")
            GuideText(
                "The game, plus its 15 music tracks exactly as the phone plays them. You don't need recordings " +
                    "or a SoundFont.",
            )

            GuideHeading("Which phones work")
            GuideText(
                "The LG GS290 is tested and supported. Other phones that shipped Music World are experimental: the " +
                    "import warns you and carries on, and finds the game by its contents. Phone-exact music needs " +
                    "a synth the app recognises, so on other phones that step may fail while the game still works. " +
                    "Please report how it went, either way.",
            )
            TextButton(onClick = { open(COMPATIBILITY_URL) }) { Text("See the compatibility list") }

            GuideHeading("If something goes wrong")
            GuideText(
                "Each step reports PASS, WARN or FAIL. If a music step fails, the game still plays; you can add " +
                    "recordings or a SoundFont instead. Copy the report and open a GitHub issue. Please don't " +
                    "attach any firmware or game files.",
            )
            TextButton(onClick = { open(ISSUES_URL) }) { Text("Open GitHub issues") }

            GuideHeading("Privacy")
            GuideText(
                "Everything runs on this phone, and nothing is uploaded. The app reads only the game's folder and " +
                    "the version text. The report holds the phone model, versions and step results, with no files " +
                    "or personal data. The music it makes is for your own use: please don't share it.",
            )

            if (onImport != null) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = onImport, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Import phone firmware", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            SettingLabel(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.size(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    assets: InstalledAssets,
    prefs: AppPrefs,
    onPrefsChanged: (AppPrefs) -> Unit,
    onOpenAbout: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val vibrator = remember(context) { context.defaultVibrator() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SheetTitle("Settings")

            // Only a real choice when both kinds of music are installed.
            if (assets.flacCount > 0 && assets.sf2File != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingLabel("Music")
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !prefs.midiOnly,
                            onClick = { onPrefsChanged(prefs.copy(midiOnly = false)) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            label = { Text(if (assets.phoneTrackCount > 0) "Phone-exact" else "Recordings") },
                        )
                        SegmentedButton(
                            selected = prefs.midiOnly,
                            onClick = { onPrefsChanged(prefs.copy(midiOnly = true)) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            label = { Text("SoundFont") },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingLabel("Screen size")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = prefs.scaleMode == ScaleMode.FIT_SCREEN,
                        onClick = { onPrefsChanged(prefs.copy(scaleMode = ScaleMode.FIT_SCREEN)) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        label = { Text("Fill screen") },
                    )
                    SegmentedButton(
                        selected = prefs.scaleMode == ScaleMode.INTEGER_PIXEL,
                        onClick = { onPrefsChanged(prefs.copy(scaleMode = ScaleMode.INTEGER_PIXEL)) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        label = { Text("Sharp pixels") },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingLabel("Vibration")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    HapticStyle.entries.forEachIndexed { i, style ->
                        SegmentedButton(
                            selected = prefs.hapticStyle == style,
                            onClick = {
                                onPrefsChanged(prefs.copy(hapticStyle = style))
                                vibrator?.playHit(style) // a sample of how hits will feel
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, HapticStyle.entries.size),
                            label = { Text(style.label, maxLines = 1) },
                        )
                    }
                }
                Text(
                    prefs.hapticStyle.description + if (prefs.hapticStyle != HapticStyle.OFF) {
                        ". Plays on note hits when the game's own Vibration option is on."
                    } else {
                        "."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column {
                SwitchRow(
                    "Unlock all songs",
                    "Play every mode and song. Your save isn't changed.",
                    prefs.unlockAll,
                ) { onPrefsChanged(prefs.copy(unlockAll = it)) }
                SwitchRow(
                    "Keep screen on",
                    "Stop the screen sleeping while you play",
                    prefs.keepScreenOn,
                ) { onPrefsChanged(prefs.copy(keepScreenOn = it)) }
            }

            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAbout)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.size(16.dp))
                Text("About & credits", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                SheetTitle("About musicworld-rs")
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
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/musicworld-rs"))) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Visit github.com/musicworld-rs")
            }
        }
    }
}
