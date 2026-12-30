package com.tingjian.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class SpeakerColorStyle(
    val cardBg: Color,
    val borderColor: Color,
    val badgeBg: Color,
    val badgeText: Color,
    val bodyText: Color
)

object TingJianColors {
    val PrimaryGreen = Color(0xFF15803D)
    val PrimaryGreenBright = Color(0xFF16A34A)
    val WeChatGreen = Color(0xFF07C160)
    val WarmOrange = Color(0xFFEA580C)
    val SelfBlue = Color(0xFF0369A1)
    val DangerRed = Color(0xFFDC2626)

    val LightBg = Color(0xFFF8FAFC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightInk = Color(0xFF0F172A)
    val LightMuted = Color(0xFF475569)

    val DarkBg = Color(0xFF000000)
    val DarkSurface = Color(0xFF111827)
    val DarkInk = Color(0xFFFFFFFF)
    val DarkMuted = Color(0xFFCBD5E1)

    fun speakerStyle(isSelf: Boolean, colorIndex: Int, dark: Boolean): SpeakerColorStyle {
        if (isSelf) {
            return if (dark) {
                SpeakerColorStyle(
                    cardBg = Color(0xFF0C2340),
                    borderColor = Color(0xFF38BDF8),
                    badgeBg = Color(0xFF0284C7),
                    badgeText = Color.White,
                    bodyText = Color(0xFFE0F2FE)
                )
            } else {
                SpeakerColorStyle(
                    cardBg = Color(0xFFE0F2FE),
                    borderColor = Color(0xFF0284C7),
                    badgeBg = Color(0xFF0369A1),
                    badgeText = Color.White,
                    bodyText = Color(0xFF0C4A6E)
                )
            }
        }

        val slot = ((colorIndex - 1).coerceAtLeast(0)) % 5
        return if (dark) {
            when (slot) {
                0 -> SpeakerColorStyle(Color(0xFF052E16), Color(0xFF4ADE80), Color(0xFF15803D), Color.White, Color(0xFFFEF9C3))
                1 -> SpeakerColorStyle(Color(0xFF431407), Color(0xFFFB923C), Color(0xFFC2410C), Color.White, Color.White)
                2 -> SpeakerColorStyle(Color(0xFF2E1065), Color(0xFFC084FC), Color(0xFF7E22CE), Color.White, Color.White)
                3 -> SpeakerColorStyle(Color(0xFF042F2E), Color(0xFF2DD4BF), Color(0xFF0F766E), Color.White, Color.White)
                else -> SpeakerColorStyle(Color(0xFF4C0519), Color(0xFFFB7185), Color(0xFFBE123C), Color.White, Color.White)
            }
        } else {
            when (slot) {
                0 -> SpeakerColorStyle(Color(0xFFECFDF5), Color(0xFF16A34A), Color(0xFF15803D), Color.White, Color(0xFF0F172A))
                1 -> SpeakerColorStyle(Color(0xFFFFF7ED), Color(0xFFEA580C), Color(0xFFC2410C), Color.White, Color(0xFF0F172A))
                2 -> SpeakerColorStyle(Color(0xFFFAF5FF), Color(0xFF9333EA), Color(0xFF7E22CE), Color.White, Color(0xFF0F172A))
                3 -> SpeakerColorStyle(Color(0xFFF0FDFA), Color(0xFF0D9488), Color(0xFF0F766E), Color.White, Color(0xFF0F172A))
                else -> SpeakerColorStyle(Color(0xFFFFF1F2), Color(0xFFE11D48), Color(0xFFBE123C), Color.White, Color(0xFF0F172A))
            }
        }
    }
}

private val LightColors = lightColorScheme(
    primary = TingJianColors.PrimaryGreen,
    onPrimary = Color.White,
    secondary = TingJianColors.SelfBlue,
    onSecondary = Color.White,
    background = TingJianColors.LightBg,
    onBackground = TingJianColors.LightInk,
    surface = TingJianColors.LightSurface,
    onSurface = TingJianColors.LightInk,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF334155),
    error = TingJianColors.DangerRed,
    onError = Color.White
)

private val HighContrastDarkColors = darkColorScheme(
    primary = Color(0xFF22C55E),
    onPrimary = Color.Black,
    secondary = Color(0xFF38BDF8),
    onSecondary = Color.Black,
    background = TingJianColors.DarkBg,
    onBackground = TingJianColors.DarkInk,
    surface = TingJianColors.DarkSurface,
    onSurface = TingJianColors.DarkInk,
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = TingJianColors.DarkMuted,
    error = Color(0xFFF87171),
    onError = Color.Black
)

private val ElderlyTypography = Typography(
    titleLarge = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp),
    titleMedium = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp),
    bodyLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Normal, lineHeight = 28.sp),
    bodyMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Normal, lineHeight = 24.sp),
    labelLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
)

@Composable
fun TingJianTheme(
    highContrastDark: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (highContrastDark) HighContrastDarkColors else LightColors,
        typography = ElderlyTypography,
        content = content
    )
}
