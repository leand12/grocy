package io.github.leand12.grocy.client.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import io.github.leand12.grocy.client.ui.focusVisible

// Esquema Material 3 a partir de um verde-azeitona, o mesmo do protótipo. Não usa as cores
// dinâmicas do Android 12: a app fica igual em todos os telemóveis e na web.

private val LightColors = lightColorScheme(
    primary = Color(0xFF3F6837),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC0EFB0),
    onPrimaryContainer = Color(0xFF275020),
    secondary = Color(0xFF54634D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7E8CD),
    onSecondaryContainer = Color(0xFF3C4B37),
    tertiary = Color(0xFF386667),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBCEBEE),
    onTertiaryContainer = Color(0xFF1E4D50),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFF8FBF1),
    onBackground = Color(0xFF191D17),
    surface = Color(0xFFF8FBF1),
    onSurface = Color(0xFF191D17),
    surfaceVariant = Color(0xFFDFE4D7),
    onSurfaceVariant = Color(0xFF43483F),
    outline = Color(0xFF73796E),
    outlineVariant = Color(0xFFC3C8BC),
    inverseSurface = Color(0xFF2E322B),
    inverseOnSurface = Color(0xFFEFF2E8),
    inversePrimary = Color(0xFFA5D395),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F5EB),
    surfaceContainer = Color(0xFFECEFE5),
    surfaceContainerHigh = Color(0xFFE7E9E0),
    surfaceContainerHighest = Color(0xFFE1E4DA),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA5D395),
    onPrimary = Color(0xFF10380B),
    primaryContainer = Color(0xFF275020),
    onPrimaryContainer = Color(0xFFC0EFB0),
    secondary = Color(0xFFBBCBB2),
    onSecondary = Color(0xFF263422),
    secondaryContainer = Color(0xFF3C4B37),
    onSecondaryContainer = Color(0xFFD7E8CD),
    tertiary = Color(0xFFA0CFD1),
    onTertiary = Color(0xFF003739),
    tertiaryContainer = Color(0xFF1E4D50),
    onTertiaryContainer = Color(0xFFBCEBEE),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF11140F),
    onBackground = Color(0xFFE1E4DA),
    surface = Color(0xFF11140F),
    onSurface = Color(0xFFE1E4DA),
    surfaceVariant = Color(0xFF43483F),
    onSurfaceVariant = Color(0xFFC3C8BC),
    outline = Color(0xFF8D9387),
    outlineVariant = Color(0xFF43483F),
    inverseSurface = Color(0xFFE1E4DA),
    inverseOnSurface = Color(0xFF2E322B),
    inversePrimary = Color(0xFF3F6837),
    surfaceContainerLowest = Color(0xFF0C0F0A),
    surfaceContainerLow = Color(0xFF191D17),
    surfaceContainer = Color(0xFF1D211B),
    surfaceContainerHigh = Color(0xFF282B25),
    surfaceContainerHighest = Color(0xFF33362F),
)

/** As cores que o Material 3 não tem: o amarelo do "a acabar o prazo", como no protótipo. */
data class ExtraColors(val warnContainer: Color, val onWarnContainer: Color)

private val LightExtra = ExtraColors(warnContainer = Color(0xFFFFDEA6), onWarnContainer = Color(0xFF5D4200))
private val DarkExtra = ExtraColors(warnContainer = Color(0xFF5D4200), onWarnContainer = Color(0xFFFFDEA6))
private val LocalExtraColors = staticCompositionLocalOf { LightExtra }

// Uma propriedade de extensão: lê-se como MaterialTheme.extraColors, ao lado de MaterialTheme.colorScheme.
val MaterialTheme.extraColors: ExtraColors
    @Composable @ReadOnlyComposable get() = LocalExtraColors.current

// O anel com as cores do tema, e o mesmo transparente.
private val VisibleFocusRing = RippleConfiguration(focus = null)
private val HiddenFocusRing = RippleConfiguration(RippleConfiguration.Focus.InsetRing(Color.Transparent, Color.Transparent))

/**
 * O tema da app. O foco do teclado desenha o anel do Material (dois traços, secondary por fora e onSecondary por dentro),
 * em vez do realce de 10%, que mal se via, sobretudo no tema escuro (WCAG 2.4.7). Depois de um clique, o anel fica
 * transparente ([focusVisible]): na web, um clique também foca o botão, e o anel ficava em tudo o que se clicou. Trocar
 * a cor, e não o tipo de foco, chega a tempo: o botão focado pelo primeiro Tab depois de um clique ficava com o realce,
 * porque o tipo se lê quando o foco chega, e a cor só ao desenhar.
 */
@Composable
fun GrocyTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalExtraColors provides if (darkTheme) DarkExtra else LightExtra,
        LocalRippleThemeConfiguration provides RippleDefaults.InsetFocusRingThemeConfiguration,
        LocalRippleConfiguration provides if (focusVisible()) VisibleFocusRing else HiddenFocusRing,
    ) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
    }
}
