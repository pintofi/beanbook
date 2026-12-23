package io.github.pintofi.beanbook.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The type scale: two voices, set deliberately.
 *
 * A ledger has exactly two kinds of content and they want opposite things. **Prose** -- payee,
 * narration, account, the sentence explaining what a screen does -- wants a humanist sans and
 * generous line height. **Figures** -- amounts, dates, file positions, Beancount syntax --
 * want a face where every digit is the same width, because the whole point of a column of
 * money is that the decimal points line up. So the scale below is the prose voice, and
 * [LedgerType] is the figure voice, and nothing in the app is left to fall between them.
 *
 * This is not Material's default scale with a new palette. The differences are all in service of
 * density: headings follow Material 3 Expressive so a screen's subject leads it (57sp only for one
 * hero on a wide screen), the body sizes are a step larger than the defaults because they are read for
 * minutes at a time, and labels are sentence case at a readable size rather than the tracked-out
 * capitals that every dashboard uses for its eyebrows.
 *
 * No font files are bundled. The device's own sans and monospace are used, so there is no
 * licence to audit, nothing added to the APK, and no runtime fetch -- and the app inherits the
 * user's font settings, which is what an Android app should do.
 */
private val ProseTypography = Typography(
    // Reserved for the one figure that is the subject of a screen. Tight tracking, because at
    // this size the default spacing reads as a gap rather than a word.
    displayLarge = TextStyle(
        fontSize = 57.sp,
        lineHeight = 64.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.02).em,
    ),
    displayMedium = TextStyle(
        fontSize = 45.sp,
        lineHeight = 52.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.02).em,
    ),
    displaySmall = TextStyle(
        fontSize = 36.sp,
        lineHeight = 44.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.015).em,
    ),

    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium),

    // The workhorse: screen and section titles. Medium rather than Bold -- a ledger does not
    // shout, and the rules already separate one section from the next.
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.05.sp,
    ),

    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, letterSpacing = 0.05.sp),

    // Sentence case, not capitals. A tracked-out capital label is the commonest tell of a
    // generated interface, and it reads more slowly than the words it replaces.
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
    ),
)

/**
 * The scale the theme installs: the prose voice above, with the Expressive emphasized styles
 * derived from it.
 *
 * Derived, not taken from Material: the same size, line height and tracking, one weight
 * heavier. Used
 * sparingly -- a heading the app speaks in, the chosen item of a set -- and never on a figure:
 * the figure voice is [LedgerType], and its weight is part of how a column lines up.
 */
internal val BeancountTypography: Typography = with(ProseTypography) {
    Typography(
        displayLarge = displayLarge,
        displayMedium = displayMedium,
        displaySmall = displaySmall,
        headlineLarge = headlineLarge,
        headlineMedium = headlineMedium,
        headlineSmall = headlineSmall,
        titleLarge = titleLarge,
        titleMedium = titleMedium,
        titleSmall = titleSmall,
        bodyLarge = bodyLarge,
        bodyMedium = bodyMedium,
        bodySmall = bodySmall,
        labelLarge = labelLarge,
        labelMedium = labelMedium,
        labelSmall = labelSmall,
        displayLargeEmphasized = displayLarge.emphasized(),
        displayMediumEmphasized = displayMedium.emphasized(),
        displaySmallEmphasized = displaySmall.emphasized(),
        headlineLargeEmphasized = headlineLarge.emphasized(),
        headlineMediumEmphasized = headlineMedium.emphasized(),
        headlineSmallEmphasized = headlineSmall.emphasized(),
        titleLargeEmphasized = titleLarge.emphasized(),
        titleMediumEmphasized = titleMedium.emphasized(),
        titleSmallEmphasized = titleSmall.emphasized(),
        bodyLargeEmphasized = bodyLarge.emphasized(),
        bodyMediumEmphasized = bodyMedium.emphasized(),
        bodySmallEmphasized = bodySmall.emphasized(),
        labelLargeEmphasized = labelLarge.emphasized(),
        labelMediumEmphasized = labelMedium.emphasized(),
        labelSmallEmphasized = labelSmall.emphasized(),
    )
}

/** One step heavier: Normal becomes Medium, Medium becomes SemiBold, anything heavier stays. */
private fun TextStyle.emphasized(): TextStyle = copy(
    fontWeight = when (fontWeight ?: FontWeight.Normal) {
        FontWeight.Normal -> FontWeight.Medium
        FontWeight.Medium -> FontWeight.SemiBold
        else -> fontWeight
    },
)

/**
 * The figure voice: everything that is read down a column rather than along a line.
 *
 * Four sizes, one alignment rule. Amounts in a column are right-aligned and monospaced for the
 * same reason: the eye follows the decimal point down the page, and a proportional face makes
 * "111.00" visibly narrower than "999.00" so the points stop lining up exactly where lining up
 * is the point.
 *
 * Deliberately **not** applied to account names or narrations, which are prose and read worse
 * in monospace -- and not applied to dates inside sentences, only to dates in a column.
 */
object LedgerType {

    private const val EQUAL_WIDTH_DIGITS = "tnum"

    /** The figure a screen is about: one per surface, never two. */
    private val displayBase = TextStyle(
        fontFamily = FontFamily.Default,
        fontFeatureSettings = EQUAL_WIDTH_DIGITS,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.02).em,
        textAlign = TextAlign.Start,
        textDirection = TextDirection.Ltr,
    )

    /** A figure that heads a group: a section total, a card's own number. */
    private val figureBase = TextStyle(
        fontFamily = FontFamily.Default,
        fontFeatureSettings = EQUAL_WIDTH_DIGITS,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.02).em,
        textAlign = TextAlign.End,
        textDirection = TextDirection.Ltr,
    )

    /** A figure in a list, beside its account. The most common one in the app. */
    private val rowBase = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.01).em,
        textAlign = TextAlign.End,
        textDirection = TextDirection.Ltr,
    )

    /** Secondary figures: a date in a column, a lot, a file position. */
    private val smallBase = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        textAlign = TextAlign.Start,
        textDirection = TextDirection.Ltr,
    )

    val display: TextStyle @Composable @ReadOnlyComposable get() = scaled(displayBase)
    val figure: TextStyle @Composable @ReadOnlyComposable get() = scaled(figureBase)
    val row: TextStyle @Composable @ReadOnlyComposable get() = scaled(rowBase)
    val small: TextStyle @Composable @ReadOnlyComposable get() = scaled(smallBase)

    /** Beancount source, where the file's own spacing is the meaning. */
    val source: TextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        lineHeight = 20.sp,
        textAlign = TextAlign.Start,
        textDirection = TextDirection.Ltr,
    )

    /** [base], a size larger when the reader asked for larger figures. */
    @Composable
    @ReadOnlyComposable
    private fun scaled(base: TextStyle): TextStyle =
        if (LocalComfort.current.largeFigures) {
            base.copy(fontSize = base.fontSize * LARGE_FIGURE_SCALE, lineHeight = base.lineHeight * LARGE_FIGURE_SCALE)
        } else {
            base
        }
}

/** This style set as money: in [AmountTextStyle]'s face unless it names its own. */
fun TextStyle.asAmount(): TextStyle = merge(AmountTextStyle.copy(fontFamily = fontFamily ?: AmountTextStyle.fontFamily))

/**
 * Tabular figures for anything the user compares vertically.
 *
 * Deliberately carries **no size**, so it can be merged over whichever scale style a surface
 * calls for: a headline figure on Home and a posting in the journal are then the same face at
 * two sizes rather than two hand-rolled treatments. [LedgerType] is the preferred entry point
 * now; this remains because it is what every existing amount composable merges.
 *
 * Always left to right: in a right-to-left layout "-92.00 USD" was drawn as "USD 92.00-".
 */
val AmountTextStyle: TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    letterSpacing = (-0.01).em,
    // Amounts are right-aligned for the same reason they are monospaced: the decimal point is
    // the thing the eye follows down the column.
    textAlign = TextAlign.End,
    textDirection = TextDirection.Ltr,
)
