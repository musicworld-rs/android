package rs.musicworld.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import rs.musicworld.android.storage.AssetStore
import rs.musicworld.android.ui.GameScreen
import rs.musicworld.android.ui.HomeScreen
import rs.musicworld.android.ui.theme.MusicWorldTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val store = AssetStore(applicationContext)

        setContent {
            MusicWorldTheme {
                var assets by remember { mutableStateOf(store.snapshot()) }
                var prefs by remember { mutableStateOf(store.loadPrefs()) }
                var playing by remember { mutableStateOf(false) }

                Crossfade(targetState = playing, label = "screenTransition") { inGame ->
                    if (inGame && assets.isReady) {
                        GameScreen(
                            assets = assets,
                            prefs = prefs,
                            onExitToLauncher = {
                                playing = false
                                assets = store.snapshot()
                            },
                        )
                    } else {
                        HomeScreen(
                            store = store,
                            assets = assets,
                            prefs = prefs,
                            onAssetsChanged = { assets = store.snapshot() },
                            onPrefsChanged = { updated ->
                                prefs = updated
                                store.savePrefs(updated)
                            },
                            onLaunchGame = {
                                if (assets.isReady) playing = true
                            },
                        )
                    }
                }
            }
        }
    }
}
