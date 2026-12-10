package rs.musicworld.android.ui

import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Happy Tuney poses from the user's own game file, as returned by `nativeMascotSprites`:
 * a squinting crowd Tuney, four blushing ones, a cheering one, the results-screen laugh/jump pair,
 * and the gameplay Big Tuney (rest, squash, stretch).
 */
class MascotSprites(val frames: List<ImageBitmap>) {
    val squint: ImageBitmap? get() = frames.getOrNull(0)
    val smiles: List<ImageBitmap> get() = frames.drop(1).take(5)
    val bigLaugh: ImageBitmap? get() = frames.getOrNull(6)
    val bigJump: ImageBitmap? get() = frames.getOrNull(7)
    val bigTuney: ImageBitmap? get() = frames.getOrNull(8)
    val bigTuneySquash: ImageBitmap? get() = frames.getOrNull(9)
    val bigTuneyStretch: ImageBitmap? get() = frames.getOrNull(10)

    companion object {
        fun decode(packed: IntArray?): MascotSprites? {
            if (packed == null || packed.isEmpty()) return null
            val frames = mutableListOf<ImageBitmap>()
            var i = 1
            repeat(packed[0]) {
                if (i + 2 > packed.size) return@repeat
                val w = packed[i]
                val h = packed[i + 1]
                i += 2
                if (w <= 0 || h <= 0 || i + w * h > packed.size) return@repeat
                frames += Bitmap.createBitmap(packed, i, w, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
                i += w * h
            }
            return if (frames.size >= 6) MascotSprites(frames) else null
        }
    }
}

/** One game pixel on screen; the art is drawn with hard pixel edges, like the game. */
private val PIXEL = 1.25.dp

/** Where a Tuney stands and its frames: standing, in the air, and (optionally) squashed on landing. */
private data class Perch(
    val x: Float,
    val rest: ImageBitmap,
    val air: ImageBitmap,
    val land: ImageBitmap? = null,
    val hopScale: Float = 1f,
) {
    val frames get() = listOfNotNull(rest, air, land)
}

/** How tall [PerchedTuneys] needs to be for these sprites, plus room to hop. */
fun MascotSprites.perchHeight(): Dp = PIXEL * (frames.maxOfOrNull { it.height } ?: 40) + 4.dp

/**
 * Four Tuneys perched along the top edge of the card below, hopping now and then.
 * Tapping one makes it jump. [height] is how far above the card they reach.
 */
@Composable
fun PerchedTuneys(sprites: MascotSprites, height: Dp, modifier: Modifier = Modifier) {
    val perches = remember(sprites) {
        val smiles = sprites.smiles.shuffled()
        val squint = sprites.squint ?: smiles.first()
        val big = sprites.bigLaugh?.let { laugh -> sprites.bigJump?.let { jump -> laugh to jump } }
        val bigTuney = sprites.bigTuney
        buildList {
            add(Perch(0.12f, smiles[0], squint))
            if (big != null && Random.nextInt(3) == 0) {
                add(Perch(0.35f, big.first, big.second))
            } else {
                add(Perch(0.35f, smiles[1 % smiles.size], squint))
            }
            // The gameplay Big Tuney: stretches tall as it takes off, squashes wide when it lands.
            if (bigTuney != null) {
                add(
                    Perch(
                        0.62f,
                        rest = bigTuney,
                        air = sprites.bigTuneyStretch ?: bigTuney,
                        land = sprites.bigTuneySquash,
                        hopScale = 0.75f,
                    ),
                )
            }
            add(Perch(0.88f, smiles[2 % smiles.size], squint))
        }
    }
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val width = maxWidth
        perches.forEachIndexed { index, perch ->
            HoppingTuney(
                perch = perch,
                startDelayMs = 400L + index * 350L,
                autoHop = !reduceMotion,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = width * perch.x - PIXEL * perch.frames.maxOf { it.width } / 2),
            )
        }
    }
}

@Composable
private fun HoppingTuney(perch: Perch, startDelayMs: Long, autoHop: Boolean, modifier: Modifier) {
    val lift = remember { Animatable(0f) } // dp above the perch
    val scope = rememberCoroutineScope()
    var airborne by remember { mutableStateOf(false) }
    var landing by remember { mutableStateOf(false) }

    suspend fun hop(heightDp: Float) {
        airborne = true
        lift.animateTo(heightDp, tween(durationMillis = 170))
        lift.animateTo(0f, tween(durationMillis = 230))
        airborne = false
        if (perch.land != null) {
            landing = true
            delay(110)
            landing = false
        }
    }

    if (autoHop) {
        LaunchedEffect(perch) {
            delay(startDelayMs)
            while (true) {
                hop((10f + Random.nextFloat() * 6f) * perch.hopScale)
                if (Random.nextInt(3) == 0) hop(6f * perch.hopScale) // sometimes a quick double hop
                delay(900L + Random.nextLong(2200L))
            }
        }
    }

    val frame = when {
        airborne -> perch.air
        landing -> perch.land ?: perch.rest
        else -> perch.rest
    }
    Box(
        modifier = modifier
            .size(PIXEL * perch.frames.maxOf { it.width }, PIXEL * perch.frames.maxOf { it.height })
            .offset { IntOffset(0, -(lift.value.dp.toPx()).roundToInt()) }
            .pointerInput(perch) {
                detectTapGestures { scope.launch { if (!airborne && !landing) hop(22f * perch.hopScale) } }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Image(
            bitmap = frame,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            filterQuality = FilterQuality.None,
            modifier = Modifier.size(PIXEL * frame.width, PIXEL * frame.height),
        )
    }
}
