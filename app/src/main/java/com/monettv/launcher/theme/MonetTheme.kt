package com.monettv.launcher.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.monettv.launcher.data.TextTone
import com.monettv.launcher.data.ThemeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object MonetPaletteExtractor {

    suspend fun extractSeedFromUri(context: Context, uriString: String): Long? =
        withContext(Dispatchers.IO) {
            runCatching {
                val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                val bitmap = if (uriString.startsWith("/")) {
                    val f = File(uriString)
                    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath, options) else null
                } else {
                    val uri = Uri.parse(uriString)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, options)
                    }
                } ?: return@runCatching null

                val palette = Palette.from(bitmap).maximumColorCount(16).generate()
                bitmap.recycle()

                val extracted = palette.getVibrantColor(
                    palette.getLightVibrantColor(
                        palette.getDominantColor(0xFFC5B4E3.toInt())
                    )
                )
                extracted.toLong() and 0xFFFFFFFFL
            }.getOrNull()
        }

    fun buildMonetScheme(seedColorLong: Long, isLight: Boolean): ColorScheme {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(seedColorLong.toInt(), hsl)
        val hue = hsl[0]
        val sat = hsl[1].coerceIn(0.32f, 0.78f)
        val tertiaryHue = (hue + 48f) % 360f

        fun tone(h: Float, s: Float, l: Float): Color =
            Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))

        return if (isLight) {
            lightColorScheme(
                primary = tone(hue, sat.coerceAtLeast(0.50f), 0.36f),
                onPrimary = Color.White,
                primaryContainer = tone(hue, (sat * 0.75f).coerceAtLeast(0.30f), 0.88f),
                onPrimaryContainer = tone(hue, sat, 0.14f),
                secondary = tone(hue, 0.32f, 0.40f),
                onSecondary = Color.White,
                secondaryContainer = tone(hue, 0.25f, 0.90f),
                onSecondaryContainer = tone(hue, 0.30f, 0.18f),
                tertiary = tone(tertiaryHue, 0.45f, 0.38f),
                onTertiary = Color.White,
                background = tone(hue, 0.12f, 0.96f),
                onBackground = tone(hue, 0.14f, 0.12f),
                surface = tone(hue, 0.14f, 0.94f),
                onSurface = tone(hue, 0.14f, 0.12f),
                surfaceVariant = tone(hue, 0.16f, 0.88f),
                onSurfaceVariant = tone(hue, 0.14f, 0.32f),
                outline = tone(hue, 0.16f, 0.52f)
            )
        } else {
            darkColorScheme(
                primary = tone(hue, sat.coerceAtLeast(0.55f), 0.78f),
                onPrimary = tone(hue, sat, 0.14f),
                primaryContainer = tone(hue, (sat * 0.75f).coerceAtLeast(0.28f), 0.24f),
                onPrimaryContainer = tone(hue, (sat * 0.85f).coerceAtLeast(0.45f), 0.92f),
                secondary = tone(hue, (sat * 0.42f).coerceAtLeast(0.20f), 0.76f),
                onSecondary = tone(hue, 0.25f, 0.16f),
                secondaryContainer = tone(hue, 0.26f, 0.22f),
                onSecondaryContainer = tone(hue, 0.35f, 0.90f),
                tertiary = tone(tertiaryHue, (sat * 0.65f).coerceAtLeast(0.42f), 0.78f),
                onTertiary = tone(tertiaryHue, 0.35f, 0.16f),
                tertiaryContainer = tone(tertiaryHue, 0.38f, 0.24f),
                onTertiaryContainer = tone(tertiaryHue, 0.50f, 0.92f),
                background = tone(hue, 0.14f, 0.06f),
                onBackground = tone(hue, 0.10f, 0.94f),
                surface = tone(hue, 0.16f, 0.10f),
                onSurface = tone(hue, 0.10f, 0.94f),
                surfaceVariant = tone(hue, 0.18f, 0.17f),
                onSurfaceVariant = tone(hue, 0.14f, 0.76f),
                outline = tone(hue, 0.18f, 0.42f)
            )
        }
    }
}

private val TvTypography = Typography(
    displayLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 92.sp,
        lineHeight = 96.sp,
        letterSpacing = (-3.0).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun ProvideTvScaledDensity(content: @Composable () -> Unit) {
    val configuration = LocalConfiguration.current
    val baseDensity = LocalDensity.current
    val minScreenDp = minOf(configuration.screenWidthDp, configuration.screenHeightDp)
    val tvScale = if (minScreenDp < 500) {
        (minScreenDp / 540f).coerceIn(0.62f, 1.0f)
    } else {
        1.0f
    }
    val scaledDensity = remember(baseDensity, tvScale) {
        Density(
            density = baseDensity.density * tvScale,
            fontScale = baseDensity.fontScale
        )
    }
    CompositionLocalProvider(LocalDensity provides scaledDensity, content = content)
}

@Composable
fun MonetTvTheme(
    themeSource: ThemeSource,
    isLightTheme: Boolean,
    activeSeedColor: Long,
    textTone: TextTone = TextTone.AUTO,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseScheme = when {
        themeSource == ThemeSource.SYSTEM_MONET && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isLightTheme) dynamicLightColorScheme(context) else dynamicDarkColorScheme(context)
        }
        else -> MonetPaletteExtractor.buildMonetScheme(activeSeedColor, isLightTheme)
    }

    val targetScheme = if (!isLightTheme && textTone.colorLong != null) {
        val customText = Color(textTone.colorLong)
        baseScheme.copy(onSurface = customText, onBackground = customText)
    } else {
        baseScheme
    }

    val animSpec = tween<Color>(durationMillis = 380)
    val primary by animateColorAsState(targetScheme.primary, animSpec, label = "primary")
    val primaryContainer by animateColorAsState(targetScheme.primaryContainer, animSpec, label = "primaryContainer")
    val onPrimaryContainer by animateColorAsState(targetScheme.onPrimaryContainer, animSpec, label = "onPrimaryContainer")
    val secondary by animateColorAsState(targetScheme.secondary, animSpec, label = "secondary")
    val background by animateColorAsState(targetScheme.background, animSpec, label = "background")
    val surface by animateColorAsState(targetScheme.surface, animSpec, label = "surface")
    val surfaceVariant by animateColorAsState(targetScheme.surfaceVariant, animSpec, label = "surfaceVariant")

    val animatedScheme = targetScheme.copy(
        primary = primary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        background = background,
        surface = surface,
        surfaceVariant = surfaceVariant
    )

    MaterialTheme(
        colorScheme = animatedScheme,
        typography = TvTypography,
        content = content
    )
}
