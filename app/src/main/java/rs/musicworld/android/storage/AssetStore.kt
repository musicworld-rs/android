package rs.musicworld.android.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import rs.musicworld.android.engine.HapticStyle
import rs.musicworld.android.engine.NativeEngine
import java.io.File

enum class ScaleMode {
    FIT_SCREEN,
    INTEGER_PIXEL,
}

data class AppPrefs(
    val unlockAll: Boolean = false,
    val midiOnly: Boolean = false,
    val hapticStyle: HapticStyle = HapticStyle.LIGHT,
    val keepScreenOn: Boolean = true,
    val scaleMode: ScaleMode = ScaleMode.FIT_SCREEN,
)

data class InstalledAssets(
    val pxoFile: File?,
    val pxoName: String?,
    val sf2File: File?,
    val sf2Name: String?,
    val flacDir: File,
    val soundsDir: File,
    /** All soundtrack files (recordings + phone renders); the engine plays whichever it finds. */
    val flacCount: Int,
    /** `.flac` recordings imported from a folder. */
    val recordedTrackCount: Int,
    /** `.wav` tracks rendered from the user's firmware with the phone's own synth. */
    val phoneTrackCount: Int,
    val soundsCount: Int,
    val firmwareReport: String?,
    val saveFile: File,
    val saveExists: Boolean,
) {
    val isReady: Boolean get() = pxoFile != null && pxoFile.isFile
}

class AssetStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("mw_prefs", Context.MODE_PRIVATE)

    val rootDir: File = File(context.filesDir, "mw_assets").apply { mkdirs() }
    val pxoFile: File = File(rootDir, "MusicWorld.pxo")
    val sf2File: File = File(rootDir, "soundfont.sf2")
    val flacDir: File = File(rootDir, "flac").apply { mkdirs() }
    val soundsDir: File = File(rootDir, "sounds").apply { mkdirs() }
    val saveDir: File = File(context.filesDir, "savedata").apply { mkdirs() }
    val saveFile: File = File(saveDir, "MusicWorld.txt")

    fun loadPrefs(): AppPrefs = AppPrefs(
        unlockAll = prefs.getBoolean("unlock_all", false),
        midiOnly = prefs.getBoolean("midi_only", false),
        // Older installs only stored on/off; "on" was the Light pulse.
        hapticStyle = prefs.getString("haptic_style", null)
            ?.let { name -> runCatching { HapticStyle.valueOf(name) }.getOrNull() }
            ?: if (prefs.getBoolean("haptics", true)) HapticStyle.LIGHT else HapticStyle.OFF,
        keepScreenOn = prefs.getBoolean("keep_screen_on", true),
        scaleMode = runCatching {
            ScaleMode.valueOf(prefs.getString("scale_mode", ScaleMode.FIT_SCREEN.name)!!)
        }.getOrDefault(ScaleMode.FIT_SCREEN),
    )

    fun savePrefs(p: AppPrefs) {
        prefs.edit()
            .putBoolean("unlock_all", p.unlockAll)
            .putBoolean("midi_only", p.midiOnly)
            .putString("haptic_style", p.hapticStyle.name)
            .putBoolean("keep_screen_on", p.keepScreenOn)
            .putString("scale_mode", p.scaleMode.name)
            .apply()
    }

    fun snapshot(): InstalledAssets {
        val tracks = flacDir.listFiles()?.filter { it.isFile }.orEmpty()
        val recorded = tracks.count { it.extension.equals("flac", ignoreCase = true) }
        val phone = tracks.count { it.extension.equals("wav", ignoreCase = true) }
        val soundsCount = soundsDir.listFiles()?.count {
            it.isFile && it.extension.equals("wav", ignoreCase = true)
        } ?: 0
        return InstalledAssets(
            pxoFile = pxoFile.takeIf { it.isFile },
            pxoName = prefs.getString("pxo_name", null),
            sf2File = sf2File.takeIf { it.isFile },
            sf2Name = prefs.getString("sf2_name", null),
            flacDir = flacDir,
            soundsDir = soundsDir,
            flacCount = recorded + phone,
            recordedTrackCount = recorded,
            phoneTrackCount = phone,
            soundsCount = soundsCount,
            firmwareReport = prefs.getString("firmware_report", null),
            saveFile = saveFile,
            saveExists = saveFile.isFile && saveFile.length() == 4096L,
        )
    }

    fun importPxo(uri: Uri): Result<String> = runCatching {
        val tmp = File(rootDir, "pxo_import.tmp")
        copyUriToFile(uri, tmp)
        val verdict = NativeEngine.nativeValidatePxo(tmp.absolutePath)
        if (!verdict.startsWith("OK:")) {
            tmp.delete()
            error("Invalid PXO4 file (${verdict.removePrefix("ERR:")})")
        }
        if (pxoFile.exists()) pxoFile.delete()
        if (!tmp.renameTo(pxoFile)) {
            tmp.copyTo(pxoFile, overwrite = true)
            tmp.delete()
        }
        val displayName = queryDisplayName(uri) ?: "MusicWorld.pxo"
        prefs.edit().putString("pxo_name", displayName).apply()
        "Imported $displayName (${verdict.removePrefix("OK:")} songs verified)"
    }

    /**
     * Extracts MusicWorld.pxo from the user's own phone firmware files (e.g. MPEH.fls and the
     * CUST .dfat) and, if [renderMusic], renders the game's music through the phone's own synth
     * into the soundtrack folder. Returns the import report (for a GitHub issue) either way.
     */
    fun importFirmware(uris: List<Uri>, renderMusic: Boolean): Pair<Boolean, String> {
        val work = File(context.cacheDir, "fw_import").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val paths = uris.mapIndexed { i, uri ->
                val f = File(work, "part$i.bin")
                copyUriToFile(uri, f)
                f.absolutePath
            }
            val out = File(work, "out")
            val result = NativeEngine.nativeImportFirmware(
                paths.toTypedArray(),
                out.absolutePath,
                flacDir.absolutePath,
                renderMusic,
            )
            val ok = result.startsWith("OK\n")
            val report = result.substringAfter('\n')
            val extracted = File(out, "MusicWorld.pxo")
            if (ok && extracted.isFile) {
                if (pxoFile.exists()) pxoFile.delete()
                extracted.copyTo(pxoFile, overwrite = true)
                prefs.edit().putString("pxo_name", "MusicWorld.pxo (from firmware)").apply()
            }
            prefs.edit().putString("firmware_report", report).apply()
            return ok to report
        } catch (e: Exception) {
            return false to (e.message ?: "Firmware import failed")
        } finally {
            work.deleteRecursively()
        }
    }

    fun importSoundfont(uri: Uri): Result<String> = runCatching {
        copyUriToFile(uri, sf2File)
        val displayName = queryDisplayName(uri) ?: "soundfont.sf2"
        prefs.edit().putString("sf2_name", displayName).apply()
        "Imported SoundFont: $displayName"
    }

    fun clearSoundfont() {
        sf2File.delete()
        prefs.edit().remove("sf2_name").apply()
    }

    /**
     * Imports `.flac` and `.wav` files from a user-selected directory (works whether the user
     * selects the `FLAC/` folder, `Sounds/` folder, or the top-level `Music World/` folder).
     */
    fun importAudioFolder(treeUri: Uri): Result<String> = runCatching {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: error("Could not read selected folder")
        var flacs = 0
        var wavs = 0

        fun visit(dir: DocumentFile, depth: Int) {
            if (depth > 3) return
            for (child in dir.listFiles()) {
                val name = child.name ?: continue
                if (child.isDirectory) {
                    visit(child, depth + 1)
                } else if (child.isFile) {
                    when {
                        name.endsWith(".flac", ignoreCase = true) -> {
                            copyUriToFile(child.uri, File(flacDir, name))
                            flacs++
                        }
                        name.equals("Game Over.wav", ignoreCase = true) ||
                            name.equals("Score Counting.wav", ignoreCase = true) ||
                            name.equals("Intro Attack.wav", ignoreCase = true) -> {
                            copyUriToFile(child.uri, File(soundsDir, name))
                            wavs++
                        }
                    }
                }
            }
        }
        visit(root, 0)
        if (flacs == 0 && wavs == 0) {
            error("No Music World .flac or MIDI-SFX .wav files found in that folder")
        }
        "Imported $flacs FLAC track(s) and $wavs SFX WAV(s)"
    }

    fun clearFlacAudio() {
        flacDir.listFiles()?.forEach { it.delete() }
        soundsDir.listFiles()?.forEach { it.delete() }
    }

    fun importSave(uri: Uri): Result<String> = runCatching {
        val tmp = File(saveDir, "import.tmp")
        copyUriToFile(uri, tmp)
        if (tmp.length() != 4096L) {
            tmp.delete()
            error("Expected a 4,096-byte MusicWorld.txt save file (got ${tmp.length()} bytes)")
        }
        tmp.copyTo(saveFile, overwrite = true)
        tmp.delete()
        "Imported MusicWorld.txt (4,096 bytes)"
    }

    fun exportSave(uri: Uri): Result<String> = runCatching {
        if (!saveFile.isFile) error("No save file exists yet")
        context.contentResolver.openOutputStream(uri)?.use { out ->
            saveFile.inputStream().use { inp -> inp.copyTo(out) }
        } ?: error("Could not write to selected location")
        "Exported MusicWorld.txt"
    }

    fun resetSave() {
        saveFile.delete()
    }

    private fun copyUriToFile(uri: Uri, dst: File) {
        dst.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { inp ->
            dst.outputStream().use { out -> inp.copyTo(out) }
        } ?: error("Unable to open selected file")
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) return c.getString(0)
            }
        return null
    }
}
