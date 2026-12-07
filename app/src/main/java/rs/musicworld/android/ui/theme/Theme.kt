package rs.musicworld.android.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val TuneyLightScheme = lightColorScheme(
    primary = Color(0xFF6B2CE0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9DDFF),
    onPrimaryContainer = Color(0xFF22005D),
    secondary = Color(0xFFC81E78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFD8E9),
    onSecondaryContainer = Color(0xFF3E0021),
    tertiary = Color(0xFF8C5A00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDEA8),
    onTertiaryContainer = Color(0xFF2D1900),
    background = Color(0xFFFCF7FF),
    onBackground = Color(0xFF1D1924),
    surface = Color(0xFFFCF7FF),
    onSurface = Color(0xFF1D1924),
    surfaceVariant = Color(0xFFEAE0F5),
    onSurfaceVariant = Color(0xFF4A4356),
)

private val TuneyDarkScheme = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF390093),
    primaryContainer = Color(0xFF5111B8),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFFFAED1),
    onSecondary = Color(0xFF640038),
    secondaryContainer = Color(0xFF8C0E54),
    onSecondaryContainer = Color(0xFFFFD8E9),
    tertiary = Color(0xFFFFC14D),
    onTertiary = Color(0xFF4A2E00),
    tertiaryContainer = Color(0xFF6B4300),
    onTertiaryContainer = Color(0xFFFFDEA8),
    background = Color(0xFF14101D),
    onBackground = Color(0xFFE8E0F0),
    surface = Color(0xFF14101D),
    onSurface = Color(0xFFE8E0F0),
    surfaceVariant = Color(0xFF2E263C),
    onSurfaceVariant = Color(0xFFCCC2D8),
)

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MusicWorldTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> TuneyDarkScheme
        else -> TuneyLightScheme
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = ExpressiveShapes,
        content = content,
    )
}
