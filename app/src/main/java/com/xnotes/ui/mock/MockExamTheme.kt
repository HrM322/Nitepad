package com.xnotes.ui.mock

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.nested
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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

/** Selectable palette style for Mock Tests: ExamSIDE's slate-and-blue theme or the active app theme. */
internal enum class MockThemeStyle(val id: String) {
    EXAMSIDE("examside"),
    APP("app"),
    ;

    companion object {
        fun fromId(id: String?): MockThemeStyle = entries.firstOrNull { it.id == id } ?: EXAMSIDE
    }
}

internal val LocalMockThemeStyle = staticCompositionLocalOf { MockThemeStyle.EXAMSIDE }

private val ExamSideLightPalette = MockPalette(
    isDark = false,
    canvas = Color(0xFFF3F5F8),
    header = Color(0xFFFFFFFF),
    headerCompact = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFF8FAFC),
    chipFill = Color(0xFFFFFFFF),
    track = Color(0xFFE2E8F0),
    border = Color(0xFFE2E8F0),
    borderSubtle = Color(0xFFEAEEF4),
    borderStrong = Color(0xFFCBD5E1),
    ink = Color(0xFF0F172A),
    inkMuted = Color(0xFF475569),
    inkSubtle = Color(0xFF64748B),
    accent = Color(0xFF2563EB),
    onAccent = Color(0xFFFFFFFF),
    selBg = Color(0xFFDBEAFE),
    selFg = Color(0xFF1D4ED8),
    rowTint = Color(0xFFEFF6FF),
    positive = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    review = Color(0xFF7C3AED),
    badgeAnswered = Color(0xFF16A34A),
    badgeUnanswered = Color(0xFFDC2626),
    badgeMarked = Color(0xFF7C3AED),
    badgeMarkedDot = Color(0xFF4ADE80),
    seriesPhysics = Color(0xFF2563EB),
    seriesChemistry = Color(0xFF0D9488),
    seriesMath = Color(0xFFD97706),
)

private val ExamSideDarkPalette = MockPalette(
    isDark = true,
    canvas = Color(0xFF0B1120),
    header = Color(0xFF111827),
    headerCompact = Color(0xFF0F172A),
    surface = Color(0xFF151F32),
    surfaceSubtle = Color(0xFF1B2740),
    chipFill = Color(0xFF151F32),
    track = Color(0xFF1E293B),
    border = Color(0xFF24324A),
    borderSubtle = Color(0xFF1E2B40),
    borderStrong = Color(0xFF334155),
    ink = Color(0xFFF1F5F9),
    inkMuted = Color(0xFF94A3B8),
    inkSubtle = Color(0xFF64748B),
    accent = Color(0xFF3B82F6),
    onAccent = Color(0xFFFFFFFF),
    selBg = Color(0xFF1B355B),
    selFg = Color(0xFF93C5FD),
    rowTint = Color(0xFF172B4D),
    positive = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    review = Color(0xFFA78BFA),
    badgeAnswered = Color(0xFF16A34A),
    badgeUnanswered = Color(0xFFDC2626),
    badgeMarked = Color(0xFF7C3AED),
    badgeMarkedDot = Color(0xFF4ADE80),
    seriesPhysics = Color(0xFF60A5FA),
    seriesChemistry = Color(0xFF2DD4BF),
    seriesMath = Color(0xFFFBBF24),
)

private val ExamSideOledPalette = ExamSideDarkPalette.copy(
    canvas = Color(0xFF000000),
    header = Color(0xFF000000),
    headerCompact = Color(0xFF000000),
    surface = Color(0xFF0D1320),
    surfaceSubtle = Color(0xFF121A2B),
    chipFill = Color(0xFF0D1320),
    track = Color(0xFF162033),
    border = Color(0xFF1F2A3E),
    borderSubtle = Color(0xFF172031),
)

@Composable
@ReadOnlyComposable
internal fun mockColors(): MockPalette {
    val p = LocalPalette.current
    val dark = p.isDark
    if (LocalMockThemeStyle.current == MockThemeStyle.EXAMSIDE) {
        val oled = dark && p.bg.toComposeColor() == Color.Black
        return when {
            oled -> ExamSideOledPalette
            dark -> ExamSideDarkPalette
            else -> ExamSideLightPalette
        }
    }
    val m = p.materialColors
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
        rowTint = accent.copy(alpha = if (dark) 0.14f else 0.08f),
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
 * Borderless segmented control matching Nitepad's sliding tab-bar pill: a soft recessed track
 * with a filled pill that glides smoothly to the active option, avoiding harsh outline rings
 * and ripple flashes in dark and OLED themes.
 */
@Composable
internal fun <T> MockSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
    prominent: Boolean = false,
) {
    val c = mockColors()
    val density = LocalDensity.current
    val outer = MaterialTheme.shapes.small
    val inner = outer.nested(3.dp, density)
    val activeIndex = options.indexOfFirst { it.first == selected }
    val xs = remember(options.size) { FloatArray(options.size) }
    val ws = remember(options.size) { FloatArray(options.size) }
    var targetX by remember(options.size) { mutableFloatStateOf(0f) }
    var targetW by remember(options.size) { mutableFloatStateOf(0f) }
    var hasSnapped by remember(options.size) { mutableStateOf(false) }
    val pillX = remember(options.size) { Animatable(0f) }
    val pillW = remember(options.size) { Animatable(0f) }

    SideEffect {
        if (activeIndex in ws.indices && ws[activeIndex] > 0f) {
            targetX = xs[activeIndex]
            targetW = ws[activeIndex]
        }
    }

    LaunchedEffect(activeIndex, targetX, targetW) {
        if (targetW <= 0f) return@LaunchedEffect
        if (!hasSnapped) {
            pillX.snapTo(targetX)
            pillW.snapTo(targetW)
            hasSnapped = true
        } else {
            val spec = spring<Float>(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = Spring.DampingRatioNoBouncy,
            )
            launch { pillX.animateTo(targetX, spec) }
            launch { pillW.animateTo(targetW, spec) }
        }
    }

    val pillColor by animateColorAsState(
        targetValue = if (prominent) c.accent else c.selBg,
        animationSpec = tween(160),
        label = "segPill",
    )
    val activeFg = if (prominent) c.onAccent else c.selFg

    Box(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(outer)
            .background(c.track.copy(alpha = if (c.isDark) 0.78f else 0.68f))
            .padding(3.dp),
    ) {
        if (activeIndex >= 0 && hasSnapped && pillW.value > 0f) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .offset { IntOffset(pillX.value.roundToInt(), 0) }
                        .width(with(density) { pillW.value.toDp() })
                        .fillMaxHeight()
                        .clip(inner)
                        .background(pillColor),
                )
            }
        }
        Row(
            modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { idx, (value, label) ->
                val active = idx == activeIndex
                val textColor by animateColorAsState(
                    targetValue = if (active) activeFg else c.inkMuted,
                    animationSpec = tween(150),
                    label = "segFg",
                )
                Box(
                    modifier = Modifier
                        .then(if (fillWidth) Modifier.weight(1f) else Modifier)
                        .heightIn(min = 32.dp)
                        .clip(inner)
                        .then(if (active && !hasSnapped) Modifier.background(pillColor) else Modifier)
                        .onGloballyPositioned { coords ->
                            val x = coords.positionInParent().x
                            val w = coords.size.width.toFloat()
                            xs[idx] = x
                            ws[idx] = w
                            if (idx == activeIndex) {
                                targetX = x
                                targetW = w
                            }
                        }
                        .semantics { this.selected = active }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                        ) { onSelect(value) }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = textColor,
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
}

/** Borderless-when-selected filter / choice chip matching Nitepad's tonal selection fill. */
@Composable
internal fun MockChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = mockColors()
    val shape = MaterialTheme.shapes.small
    val bg by animateColorAsState(
        targetValue = if (selected) c.selBg else c.chipFill,
        animationSpec = tween(140),
        label = "chipBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) c.selFg else c.ink,
        animationSpec = tween(140),
        label = "chipFg",
    )
    Box(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(bg)
            .then(if (!selected) Modifier.border(1.dp, c.borderSubtle, shape) else Modifier)
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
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
        primary && tint != null -> if (tint.luminance() > 0.45f) Color(0xFF0E1410) else Color.White
        primary -> c.onAccent
        tint != null -> tint
        else -> c.ink
    }
    val border = when {
        primary -> Color.Transparent
        tint != null -> tint.copy(alpha = 0.45f)
        else -> c.borderStrong
    }
    Box(
        modifier = modifier
            .heightIn(min = if (compact) 34.dp else 38.dp)
            .clip(shape)
            .background(if (enabled) fill else fill.copy(alpha = 0.35f))
            .then(
                if (!primary) Modifier.border(1.dp, if (enabled) border else border.copy(alpha = 0.3f), shape)
                else Modifier
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = if (compact) 6.dp else 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (enabled) fg else c.inkMuted.copy(alpha = 0.55f),
            fontSize = if (compact) 12.5.sp else 13.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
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
