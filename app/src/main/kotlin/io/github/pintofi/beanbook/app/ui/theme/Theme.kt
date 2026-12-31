package io.github.pintofi.beanbook.app.ui.theme

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.activity.enableEdgeToEdge

/** What the user asked for, which is not always what the system is doing. */
/**
 * What the user asked for, which is not always what the system is doing.
 *
 * Dynamic colour is deliberately *not* one of these. Material treats it as where a palette
 * comes from, not which mode is on — there is a `dynamicLightColorScheme` and a
 * `dynamicDarkColorScheme` — so it applies to every entry here and stays a switch of its
 * own. Listing it beside "Dark" would make the two look exclusive when they compose.
 *
 * BLACK is a dark mode, not a fourth palette: it is [DARK] with the ground taken to #000000
 * for OLED screens, and it composes with dynamic colour like the others.
 */
enum class ThemeChoice(val label: String) {
    SYSTEM("Follow the system"),
    LIGHT("Light"),
    DARK("Dark"),
    BLACK("AMOLED"),
    ;

    @Composable
    @ReadOnlyComposable
    fun isDark(): Boolean = when (this) {
        SYSTEM -> isSystemInDarkTheme()
        LIGHT -> false
        DARK, BLACK -> true
    }
}

private val LocalLedgerColours = staticCompositionLocalOf { LedgerColours.Light }

/** Colours for figures, and the band the header sits in. See [LedgerColours]. */
object BeancountTheme {
    val ledger: LedgerColours
        @Composable @ReadOnlyComposable get() = LocalLedgerColours.current
}

/**
 * The app's theme.
 *
 * Dark mode is first-class, not an afterthought: it follows the system by default and can be
 * overridden, because "follow the system" is wrong for the person who reads their ledger in
 * bed with the phone on light mode (docs/dev/ux.md 3).
 *
 * **Dynamic colour is the whole wallpaper set**, so the page and the accent never clash, with the light page set a
 * step down so cards stand off it. Red stays the app's own. A change of theme or colour fades across the screen.
 *
 * **Material 3 Expressive.** The theme is
 * [MaterialExpressiveTheme], so components take the expressive shapes, springs and type
 * where this app has not stated its own. The motion scheme is the expressive one while
 * animation is on and [StillMotionScheme] while it is off, so every Material component -- a
 * toggle button changing shape, a navigation indicator, a floating toolbar -- honours the
 * same switch the app's own motion does, rather than only the motion written here.
 */
@Composable
fun BeancountTheme(
    choice: ThemeChoice = ThemeChoice.SYSTEM,
    dynamicColour: Boolean = true,
    /** The accent when the wallpaper is not supplying one: dynamic colour off, or not supported. */
    accent: AccentPalette = AccentPalette.TEAL,
    comfort: Comfort = Comfort(),
    content: @Composable () -> Unit,
) {
    val dark = choice.isDark()
    val context = LocalContext.current
    val own = if (dark) DarkColours else LightColours

    val base: ColorScheme = when {
        dynamicColour && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val wallpaper =
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            // The whole set, so the page and the accent never clash. Red stays the app's own.
            (if (dark) wallpaper else wallpaper.separated()).withErrorFrom(own)
        }
        accent != AccentPalette.TEAL -> own.withAccent(accent, dark)
        else -> own
    }
    val apart = if (dark) base else base.apart()
    // Applied over whichever dark scheme won above, so pure black composes with the wallpaper
    // accents instead of cancelling them.
    val blacked = if (choice == ThemeChoice.BLACK) apart.onBlack() else apart
    val target = if (comfort.highContrast) blacked.withHigherContrast(dark) else blacked
    val still = !animationsEnabled() || comfort.reduceMotion
    val colours = faded(target, listOf(choice, dark, dynamicColour, accent, comfort.highContrast), still)

    // The rules follow the accent, so a wallpaper palette moves the whole page together
    // instead of leaving teal rules under a lilac button. Without dynamic colour this is the
    // app's own teal and nothing changes.
    val ledger = (if (dark) LedgerColours.Dark else LedgerColours.Light)
        .copy(rule = colours.primary)

    // Read once, here, rather than per composable: the animator duration scale is a
    // content-provider lookup, and a screen of animated rows asking individually is a screen
    // making one lookup per row.
    val motion = animationsEnabled() && !comfort.reduceMotion

    // The system bar icons follow the app's theme, not the phone's. `enableEdgeToEdge`
    // picks their colour from the system setting, so a person who chose "Dark" on a
    // phone in light mode got dark clock and battery icons on the dark band: there, but
    // unreadable. Set on every change of theme, against the window this content is in.
    val view = androidx.compose.ui.platform.LocalView.current
    // And the bars' own style, from the same choice (device audit 2026-10-10): the insets
    // controller alone was not enough on the phone -- Light on a dark phone still left white
    // clock and battery icons on the pale band -- because `enableEdgeToEdge()` with no
    // arguments re-derives the style from the *system* mode. Passing the app's mode settles it.
    val activity = view.context as? androidx.activity.ComponentActivity
    if (activity != null && !view.isInEditMode) {
        androidx.compose.runtime.LaunchedEffect(activity, dark) {
            val bars = if (dark) {
                androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                androidx.activity.SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                )
            }
            activity.enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        }
    }
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(
        LocalLedgerColours provides ledger,
        LocalMotionEnabled provides motion,
        LocalComfort provides comfort,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colours,
            motionScheme = ledgerMotionScheme(motion),
            typography = BeancountTypography,
            shapes = BeancountShapes,
            content = content,
        )
    }
}

/**
 * A light wallpaper scheme with its page one step down, so that a white card stands off it. As the system hands it
 * over, page and card are all but the same tone.
 */
internal fun ColorScheme.separated(): ColorScheme = copy(
    background = surfaceContainerLow,
    surface = surfaceContainerLow,
    surfaceContainerLow = surfaceContainer,
    surfaceContainer = surfaceContainerHigh,
    surfaceContainerHigh = surfaceContainerHighest,
)

/**
 * Light mode's dialogs and tonal buttons, told apart: as designed by Material they are all but one shade, so the
 * dialog (and everything else on [ColorScheme.surfaceContainerHigh]) goes a step lighter and the tonal ground a
 * step deeper.
 */
internal fun ColorScheme.apart(): ColorScheme = copy(
    surfaceContainerHigh = surfaceContainerLow,
    secondaryContainer = lerp(secondaryContainer, secondary, TONAL_DEEPEN),
)

private const val TONAL_DEEPEN = 0.12f

private fun ColorScheme.withErrorFrom(own: ColorScheme): ColorScheme = copy(
    error = own.error,
    onError = own.onError,
    errorContainer = own.errorContainer,
    onErrorContainer = own.onErrorContainer,
)

/**
 * [target], reached by a fade from whatever was showing when [key] last changed, so a change of theme or colour
 * passes over the whole screen instead of jumping.
 */
@Composable
private fun faded(target: ColorScheme, key: Any, still: Boolean): ColorScheme {
    val shown = remember { arrayOf(target) }
    val from = remember(key) { shown[0] }
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(FADE_MILLIS)) }
    val now = if (still || progress.value >= 1f) target else from.towards(target, progress.value)
    shown[0] = now
    return now
}

private const val FADE_MILLIS = 350

private fun ColorScheme.towards(to: ColorScheme, at: Float): ColorScheme {
    fun mix(a: Color, b: Color) = lerp(a, b, at)
    return to.copy(
        primary = mix(primary, to.primary),
        onPrimary = mix(onPrimary, to.onPrimary),
        primaryContainer = mix(primaryContainer, to.primaryContainer),
        onPrimaryContainer = mix(onPrimaryContainer, to.onPrimaryContainer),
        inversePrimary = mix(inversePrimary, to.inversePrimary),
        secondary = mix(secondary, to.secondary),
        onSecondary = mix(onSecondary, to.onSecondary),
        secondaryContainer = mix(secondaryContainer, to.secondaryContainer),
        onSecondaryContainer = mix(onSecondaryContainer, to.onSecondaryContainer),
        tertiary = mix(tertiary, to.tertiary),
        onTertiary = mix(onTertiary, to.onTertiary),
        tertiaryContainer = mix(tertiaryContainer, to.tertiaryContainer),
        onTertiaryContainer = mix(onTertiaryContainer, to.onTertiaryContainer),
        background = mix(background, to.background),
        onBackground = mix(onBackground, to.onBackground),
        surface = mix(surface, to.surface),
        onSurface = mix(onSurface, to.onSurface),
        surfaceVariant = mix(surfaceVariant, to.surfaceVariant),
        onSurfaceVariant = mix(onSurfaceVariant, to.onSurfaceVariant),
        surfaceTint = mix(surfaceTint, to.surfaceTint),
        inverseSurface = mix(inverseSurface, to.inverseSurface),
        inverseOnSurface = mix(inverseOnSurface, to.inverseOnSurface),
        error = mix(error, to.error),
        onError = mix(onError, to.onError),
        errorContainer = mix(errorContainer, to.errorContainer),
        onErrorContainer = mix(onErrorContainer, to.onErrorContainer),
        outline = mix(outline, to.outline),
        outlineVariant = mix(outlineVariant, to.outlineVariant),
        scrim = mix(scrim, to.scrim),
        surfaceBright = mix(surfaceBright, to.surfaceBright),
        surfaceDim = mix(surfaceDim, to.surfaceDim),
        surfaceContainer = mix(surfaceContainer, to.surfaceContainer),
        surfaceContainerHigh = mix(surfaceContainerHigh, to.surfaceContainerHigh),
        surfaceContainerHighest = mix(surfaceContainerHighest, to.surfaceContainerHighest),
        surfaceContainerLow = mix(surfaceContainerLow, to.surfaceContainerLow),
        surfaceContainerLowest = mix(surfaceContainerLowest, to.surfaceContainerLowest),
        primaryFixed = mix(primaryFixed, to.primaryFixed),
        primaryFixedDim = mix(primaryFixedDim, to.primaryFixedDim),
        onPrimaryFixed = mix(onPrimaryFixed, to.onPrimaryFixed),
        onPrimaryFixedVariant = mix(onPrimaryFixedVariant, to.onPrimaryFixedVariant),
        secondaryFixed = mix(secondaryFixed, to.secondaryFixed),
        secondaryFixedDim = mix(secondaryFixedDim, to.secondaryFixedDim),
        onSecondaryFixed = mix(onSecondaryFixed, to.onSecondaryFixed),
        onSecondaryFixedVariant = mix(onSecondaryFixedVariant, to.onSecondaryFixedVariant),
        tertiaryFixed = mix(tertiaryFixed, to.tertiaryFixed),
        tertiaryFixedDim = mix(tertiaryFixedDim, to.tertiaryFixedDim),
        onTertiaryFixed = mix(onTertiaryFixed, to.onTertiaryFixed),
        onTertiaryFixedVariant = mix(onTertiaryFixedVariant, to.onTertiaryFixedVariant),
    )
}
