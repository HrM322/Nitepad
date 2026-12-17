package com.xnotes.ui.mock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.ui.theme.LocalPalette

/**
 * Crisp ExamSIDE-inspired surface & accent palette supporting both Light and Dark Nitepad themes:
 * soft neutral canvas, pure crisp bordered cards, high-contrast active controls, and restrained
 * colored status dots (matching `questions.examside.com`).
 */
@Immutable
internal data class ExamSidePalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val border: Color,
    val borderStrong: Color,
    val ink: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val primary: Color,
    val onPrimary: Color,
    val brandBlue: Color,
    val brandBlueSoft: Color,
    val mainAccent: Color,
    val mainSoft: Color,
    val advAccent: Color,
    val advSoft: Color,
    val easy: Color,
    val medium: Color,
    val hard: Color,
    val normal: Color,
)

private val ExamSideLight = ExamSidePalette(
    isDark = false,
    canvas = Color(0xFFF3F4F6),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFF8F9FB),
    border = Color(0xFFE4E6EB),
    borderStrong = Color(0xFFCBD2DC),
    ink = Color(0xFF111827),
    inkMuted = Color(0xFF4B5563),
    inkSubtle = Color(0xFF6B7280),
    primary = Color(0xFF111827),
    onPrimary = Color(0xFFFFFFFF),
    brandBlue = Color(0xFF2563EB),
    brandBlueSoft = Color(0xFFEFF6FF),
    mainAccent = Color(0xFFEA580C),
    mainSoft = Color(0xFFFFF7ED),
    advAccent = Color(0xFF1D4ED8),
    advSoft = Color(0xFFEFF6FF),
    easy = Color(0xFF16A34A),
    medium = Color(0xFFD97706),
    hard = Color(0xFFDC2626),
    normal = Color(0xFF2563EB),
)

private val ExamSideDark = ExamSidePalette(
    isDark = true,
    canvas = Color(0xFF0C0E12),
    surface = Color(0xFF15181E),
    surfaceMuted = Color(0xFF1B1F27),
    border = Color(0xFF262B36),
    borderStrong = Color(0xFF394150),
    ink = Color(0xFFF3F4F6),
    inkMuted = Color(0xFFA1A9B8),
    inkSubtle = Color(0xFF7B8494),
    primary = Color(0xFFF3F4F6),
    onPrimary = Color(0xFF111827),
    brandBlue = Color(0xFF60A5FA),
    brandBlueSoft = Color(0xFF172554),
    mainAccent = Color(0xFFFB923C),
    mainSoft = Color(0xFF2C1810),
    advAccent = Color(0xFF60A5FA),
    advSoft = Color(0xFF13203B),
    easy = Color(0xFF4ADE80),
    medium = Color(0xFFFBBF24),
    hard = Color(0xFFF87171),
    normal = Color(0xFF60A5FA),
)

@Composable
@ReadOnlyComposable
internal fun examSideColors(): ExamSidePalette =
    if (LocalPalette.current.isDark) ExamSideDark else ExamSideLight

internal fun difficultyColor(level: DifficultyLevel, es: ExamSidePalette): Color = when (level) {
    DifficultyLevel.NORMAL -> es.normal
    DifficultyLevel.EASY -> es.easy
    DifficultyLevel.MEDIUM -> es.medium
    DifficultyLevel.HARD -> es.hard
}

internal fun difficultyTierColor(tier: Int, es: ExamSidePalette): Color = when (tier) {
    1 -> es.easy
    3 -> es.hard
    else -> es.medium
}

/** Crisp ExamSIDE-style card container with hairline neutral border. */
@Composable
internal fun EsCard(
    modifier: Modifier = Modifier,
    radius: Dp = 14.dp,
    padding: Dp = 16.dp,
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val es = examSideColors()
    val shape = RoundedCornerShape(radius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor ?: es.surface)
            .border(1.dp, borderColor ?: es.border, shape)
            .padding(padding),
        content = content,
    )
}

/** ExamSIDE-style rounded pill with a tiny colored status dot and optional trailing count. */
@Composable
internal fun EsDotPill(
    label: String,
    dotColor: Color,
    selected: Boolean,
    count: String? = null,
    onClick: () -> Unit,
) {
    val es = examSideColors()
    val bg = if (selected) es.primary else es.surface
    val fg = if (selected) es.onPrimary else es.ink
    val border = if (selected) es.primary else es.border
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!count.isNullOrEmpty()) {
            Text(
                text = count,
                color = if (selected) es.onPrimary.copy(alpha = 0.72f) else es.inkSubtle,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** Compact ExamSIDE-style outlined white/charcoal button. */
@Composable
internal fun EsActionButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val es = examSideColors()
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) es.primary else es.surface)
            .border(1.dp, if (selected) es.primary else es.borderStrong, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) es.onPrimary else es.ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
