package rs.musicworld.android.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import rs.musicworld.android.engine.AudioThread
import rs.musicworld.android.engine.NativeEngine
import rs.musicworld.android.storage.AppPrefs
import rs.musicworld.android.storage.InstalledAssets
import rs.musicworld.android.storage.ScaleMode
import java.nio.ByteBuffer
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun GameScreen(
    assets: InstalledAssets,
    prefs: AppPrefs,
    onExitToLauncher: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity

    // Hide system bars & optionally keep screen awake while playing
    DisposableEffect(activity, prefs.keepScreenOn) {
        val window = activity?.window
        if (window != null) {
            val ctrl = WindowCompat.getInsetsController(window, window.decorView)
            ctrl.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
            if (prefs.keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            if (window != null) {
                val ctrl = WindowCompat.getInsetsController(window, window.decorView)
                ctrl.show(WindowInsetsCompat.Type.systemBars())
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    val engineHandle = remember(assets, prefs.unlockAll, prefs.midiOnly) {
        val pxo = assets.pxoFile?.absolutePath ?: return@remember 0L
        NativeEngine.nativeCreate(
            pxoPath = pxo,
            sf2Path = assets.sf2File?.absolutePath,
            musicDir = assets.flacDir.takeIf { assets.flacCount > 0 }?.absolutePath,
            soundsDir = assets.soundsDir.takeIf { assets.soundsCount > 0 }?.absolutePath,
            savePath = assets.saveFile.absolutePath,
            unlockAll = prefs.unlockAll,
            midiOnly = prefs.midiOnly,
        )
    }

    DisposableEffect(engineHandle) {
        val audio = if (engineHandle != 0L) AudioThread(engineHandle).also { it.start() } else null
        onDispose {
            audio?.stop()
            if (engineHandle != 0L) {
                NativeEngine.nativeDestroy(engineHandle)
            }
        }
    }

    if (engineHandle == 0L) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Could not start Music World engine.", color = Color.White)
                Button(onClick = onExitToLauncher) { Text("Back to Launcher") }
            }
        }
        return
    }

    val rgb565Bytes = remember { ByteArray(NativeEngine.RGB565_BYTES) }
    val bitmap = remember {
        Bitmap.createBitmap(
            NativeEngine.SCREEN_WIDTH,
            NativeEngine.SCREEN_HEIGHT,
            Bitmap.Config.RGB_565,
        )
    }
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var frameCounter by remember { mutableLongStateOf(0L) }
    var isPaused by remember { mutableStateOf(false) }
    var isGameplay by remember { mutableStateOf(false) }
    var volume by remember { mutableIntStateOf(6) }
    var showOverlay by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val vibrator = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    BackHandler {
        if (isGameplay && !isPaused) {
            NativeEngine.nativeTogglePause(engineHandle)
        }
        showOverlay = !showOverlay
    }

    LaunchedEffect(engineHandle, prefs.hapticsEnabled) {
        var lastNanos = 0L
        while (true) {
            val now = withFrameNanos { it }
            val dtMs = if (lastNanos == 0L) 16.667 else (now - lastNanos) / 1_000_000.0
            lastNanos = now

            val flags = NativeEngine.nativeStepAndRenderRgb565(engineHandle, dtMs, rgb565Bytes)
            bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(rgb565Bytes))
            frameCounter++

            isPaused = (flags and NativeEngine.FLAG_IS_PAUSED) != 0
            isGameplay = (flags and NativeEngine.FLAG_IS_GAMEPLAY) != 0
            volume = (flags ushr 8) and 0x7

            if (prefs.hapticsEnabled && (flags and NativeEngine.FLAG_VIBRATE_PULSE) != 0) {
                vibrator?.vibrate(VibrationEffect.createOneShot(18L, 140))
            }
            if ((flags and NativeEngine.FLAG_EXIT_REQUESTED) != 0) {
                onExitToLauncher()
                break
            }
        }
    }

    fun computeViewport(viewW: Int, viewH: Int): Pair<IntOffset, IntSize> {
        if (viewW <= 0 || viewH <= 0) return IntOffset.Zero to IntSize.Zero
        val gw = NativeEngine.SCREEN_WIDTH.toFloat()
        val gh = NativeEngine.SCREEN_HEIGHT.toFloat()
        val scale = when (prefs.scaleMode) {
            ScaleMode.FIT_SCREEN -> minOf(viewW / gw, viewH / gh)
            ScaleMode.INTEGER_PIXEL -> maxOf(1f, floor(minOf(viewW / gw, viewH / gh)))
        }
        val dstW = (gw * scale).roundToInt()
        val dstH = (gh * scale).roundToInt()
        val ox = (viewW - dstW) / 2
        val oy = (viewH - dstH) / 2
        return IntOffset(ox, oy) to IntSize(dstW, dstH)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { canvasSize = it },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(engineHandle, canvasSize, prefs.scaleMode) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: continue
                            val (offset, dstSize) = computeViewport(canvasSize.width, canvasSize.height)
                            if (dstSize.width <= 0 || dstSize.height <= 0) continue

                            val gx = (((change.position.x - offset.x) / dstSize.width) * NativeEngine.SCREEN_WIDTH)
                                .toInt()
                                .coerceIn(0, NativeEngine.SCREEN_WIDTH - 1)
                            val gy = (((change.position.y - offset.y) / dstSize.height) * NativeEngine.SCREEN_HEIGHT)
                                .toInt()
                                .coerceIn(0, NativeEngine.SCREEN_HEIGHT - 1)

                            when (event.type) {
                                PointerEventType.Press -> {
                                    NativeEngine.nativeTouch(engineHandle, NativeEngine.TOUCH_DOWN, gx, gy)
                                    change.consume()
                                }
                                PointerEventType.Move -> {
                                    if (change.pressed) {
                                        NativeEngine.nativeTouch(engineHandle, NativeEngine.TOUCH_MOVE, gx, gy)
                                        change.consume()
                                    }
                                }
                                PointerEventType.Release -> {
                                    NativeEngine.nativeTouch(engineHandle, NativeEngine.TOUCH_UP, gx, gy)
                                    change.consume()
                                }
                            }
                        }
                    }
                },
        ) {
            // Read frameCounter so Compose redraws every frame
            val tick = frameCounter
            if (tick >= 0L) {
                val (dstOffset, dstSize) = computeViewport(size.width.toInt(), size.height.toInt())
                if (dstSize.width > 0 && dstSize.height > 0) {
                    drawImage(
                        image = imageBitmap,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        filterQuality = FilterQuality.None,
                    )
                }
            }
        }

        // Expressive floating quick-controls overlay (toggled via Android Back gesture)
        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp),
        ) {
            ElevatedCard(shape = CircleShape) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isGameplay) {
                        FilledTonalIconButton(
                            onClick = { NativeEngine.nativeTogglePause(engineHandle) },
                        ) {
                            Icon(
                                if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (isPaused) "Resume" else "Pause",
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = {
                            NativeEngine.nativeSetVolume(engineHandle, (volume - 1).coerceAtLeast(0))
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = "Volume down")
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "$volume/7",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    FilledTonalIconButton(
                        onClick = {
                            NativeEngine.nativeSetVolume(engineHandle, (volume + 1).coerceAtMost(7))
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Volume up")
                    }
                    Button(
                        onClick = onExitToLauncher,
                        shape = CircleShape,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ExitToApp, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Launcher")
                    }
                    FilledTonalIconButton(onClick = { showOverlay = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                    }
                }
            }
        }
    }
}
