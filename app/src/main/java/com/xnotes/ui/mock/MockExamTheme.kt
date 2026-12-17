package com.xnotes.ui.mock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.nested
import com.xnotes.ui.theme.toComposeColor

/**
 * Design tokens for Mock Tests derived directly from Nitepad's active [LocalPalette] so every
 * appearance (Light, Dark, OLED, system dynamic color, and custom accents) stays cohesive with
 * Nitepad and its ExamSIDE pane. Semantic colors are kept strictly for exam states and grading.
 */
@Immutable
internal data class MockPalette(
    val isDark: Boolean,
    val canvas: Color,
    val header: Color,
    val headerCompact: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val chipFill: Color,
    val track: Color,
    val border: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val ink: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val accent: Color,
    val onAccent: Color,
    val selBg: Color,
    val selFg: Color,
    val selBorder: Color,
    val rowTint: Color,
    val positive: Color,
    val warning: Color,
    val danger: Color,
    val review: Color,
    val badgeAnswered: Color,
    val badgeUnanswered: Color,
    val badgeMarked: Color,
    val badgeMarkedDot: Color,
    val seriesPhysics: Color,
    val seriesChemistry: Color,
    val seriesMath: Color,
)

@Composable
@ReadOnlyComposable
internal fun mockColors(): MockPalette {
    val p = LocalPalette.current
    val m = p.materialColors
    val dark = p.isDark
    val accent = p.accent.toComposeColor()
    val border = p.border.toComposeColor()
    val textDim = p.textDim.toComposeColor()
    return MockPalette(
        isDark = dark,
        canvas = p.desk.toComposeColor(),
        header = p.menuBg.toComposeColor(),
        headerCompact = p.panel.toComposeColor(),
        surface = p.menuBg.toComposeColor(),
        surfaceSubtle = (if (dark) p.surface else p.bg).toComposeColor(),
        chipFill = p.chipFill.toComposeColor(),
        track = (if (dark) p.surfaceHi else m.surfaceContainerHighest).toComposeColor(),
        border = border,
        borderSubtle = border.copy(alpha = if (dark) 0.65f else 0.72f),
        borderStrong = m.outline.toComposeColor().copy(alpha = if (dark) 0.65f else 0.55f),
        ink = p.text.toComposeColor(),
        inkMuted = textDim,
        inkSubtle = textDim.copy(alpha = 0.78f),
        accent = accent,
        onAccent = p.onAccent.toComposeColor(),
        selBg = p.selectionBackground.toComposeColor(),
        selFg = p.selectionForeground.toComposeColor(),
        selBorder = if (dark) accent.copy(alpha = 0.48f) else accent,
        rowTint = accent.copy(alpha = if (dark) 0.09f else 0.05f),
        positive = if (dark) Color(0xFF6DD58C) else Color(0xFF1B7A43),
        warning = if (dark) Color(0xFFE5B567) else Color(0xFF9A6700),
        danger = p.danger.toComposeColor(),
        review = if (dark) Color(0xFFB69DF8) else Color(0xFF6750A4),
        badgeAnswered = Color(0xFF1E7E45),
        badgeUnanswered = Color(0xFFC0392B),
        badgeMarked = Color(0xFF6750A4),
        badgeMarkedDot = Color(0xFF6DD58C),
        seriesPhysics = m.primary.toComposeColor(),
        seriesChemistry = m.tertiary.toComposeColor(),
        seriesMath = m.secondary.toComposeColor(),
    )
}

internal fun subjectSeriesColor(subject: JeeSubject, c: MockPalette): Color = when (subject) {
    JeeSubject.PHYSICS -> c.seriesPhysics
    JeeSubject.CHEMISTRY -> c.seriesChemistry
    JeeSubject.MATHEMATICS -> c.seriesMath
}

/** Quiet, flat section heading sitting above a grouped [MockCard]. */
@Composable
internal fun MockSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = mockColors()
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            color = c.inkMuted,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) trailing()
    }
}

/** Flat surface block framed by Nitepad's hairline border and active corner style. */
@Composable
internal fun MockCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    padding: Dp = 16.dp,
    backgroundColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = mockColors()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor ?: c.surface)
            .border(1.dp, borderColor ?: c.border, shape)
            .padding(padding),
        content = content,
    )
}

/** Flat notice strip with a restrained 3dp leading stripe instead of a bright tinted box. */
@Composable
internal fun MockCallout(
    stripeColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = mockColors()
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.border, shape),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(stripeColor),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** Single-row metric bar sharing one bordered container, separated by hairline dividers. */
@Composable
internal fun MockMetricStrip(
    items: List<Triple<String, String, Color?>>,
    modifier: Modifier = Modifier,
) {
    val c = mockColors()
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.border, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { idx, (label, value, tint) ->
            if (idx > 0) {
                VerticalDivider(
                    color = c.borderSubtle,
                    modifier = Modifier.fillMaxHeight().padding(vertical = 10.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp, vertical = 11.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = value,
                    color = tint ?: c.ink,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = label,
                    color = c.inkMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Compact segmented control matching Nitepad's explorer view switcher and preferences chips:
 * recessed hairline container with the active item filled using [MockPalette.selBg].
 */
@Composable
internal fun <T> MockSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
) {
    val c = mockColors()
    val outer = MaterialTheme.shapes.small
    val inner = outer.nested(2.dp, LocalDensity.current)
    Row(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(outer)
            .background(c.surfaceSubtle)
            .border(1.dp, c.border, outer)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((value, label) in options) {
            val active = value == selected
            Box(
                modifier = Modifier
                    .then(if (fillWidth) Modifier.weight(1f) else Modifier)
                    .heightIn(min = 30.dp)
                    .clip(inner)
                    .background(if (active) c.selBg else Color.Transparent)
                    .then(if (active && c.isDark) Modifier.border(1.dp, c.selBorder, inner) else Modifier)
                    .semantics { this.selected = active }
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (active) c.selFg else c.inkMuted,
                    fontSize = 12.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Filter / choice chip matching Nitepad's `PreferencesPane` chips. */
@Composable
internal fun MockChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = mockColors()
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(if (selected) c.selBg else c.chipFill)
            .border(1.dp, if (selected) c.selBorder else c.border, shape)
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) c.selFg else c.ink,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Primary filled or quiet outlined button aligned with Nitepad's shape and accent roles. */
@Composable
internal fun MockButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    horizontalPadding: Dp = 16.dp,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val c = mockColors()
    val shape = MaterialTheme.shapes.small
    val fill = if (primary) (tint ?: c.accent) else Color.Transparent
    val fg = when {
        primary -> if (tint != null) Color.White else c.onAccent
        tint != null -> tint
        else -> c.ink
    }
    val border = when {
        primary -> fill
        tint != null -> tint.copy(alpha = 0.45f)
        else -> c.borderStrong
    }
    Box(
        modifier = modifier
            .heightIn(min = if (compact) 34.dp else 38.dp)
            .clip(shape)
            .background(if (enabled) fill else fill.copy(alpha = 0.35f))
            .border(1.dp, if (enabled) border else border.copy(alpha = 0.3f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = if (compact) 6.dp else 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (enabled) fg else c.inkMuted.copy(alpha = 0.55f),
            fontSize = if (compact) 12.5.sp else 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Subtle flat inline label reserved sparingly for meaningful statuses (e.g. New best, outcome). */
@Composable
internal fun MockTag(
    label: String,
    color: Color? = null,
    modifier: Modifier = Modifier,
) {
    val c = mockColors()
    val fg = color ?: c.inkMuted
    val bg = if (color != null) color.copy(alpha = if (c.isDark) 0.14f else 0.09f) else c.surfaceSubtle
    val shape = MaterialTheme.shapes.extraSmall
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}
