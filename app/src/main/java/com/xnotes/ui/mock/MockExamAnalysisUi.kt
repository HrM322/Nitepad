package com.xnotes.ui.mock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import java.util.Locale

private val SubjectPhysicsColor = Color(0xFF1E88E5)
private val SubjectChemistryColor = Color(0xFF00897B)
private val SubjectMathColor = Color(0xFF8E24AA)

internal fun subjectColor(subject: JeeSubject): Color = when (subject) {
    JeeSubject.PHYSICS -> SubjectPhysicsColor
    JeeSubject.CHEMISTRY -> SubjectChemistryColor
    JeeSubject.MATHEMATICS -> SubjectMathColor
}

private fun priorityColor(level: PriorityLevel): Color = when (level) {
    PriorityLevel.HIGH -> NtaRed
    PriorityLevel.MEDIUM -> NtaAmber
    PriorityLevel.LOW -> NtaGreen
}

private fun bandColor(band: String, accent: Color): Color = when (band) {
    "Top Tier" -> NtaGreen
    "Strong" -> accent
    "Solid Progress" -> SubjectChemistryColor
    "Building Up" -> NtaAmber
    else -> NtaRed
}

/**
 * Full post-mock Analysis tab: overall performance diagnosis, negative-marking & pacing breakdown,
 * actionable insights, comparison & trend chart vs previous mocks, adaptive subject priorities
 * (highlighting priority increases + study-time split + 1-tap drill), and section/chapter tables.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MockAnalysisTab(
    analytics: MockAnalytics,
    session: MockExamSession,
    compactPane: Boolean,
    accent: Color,
    onOpenAnswerKey: () -> Unit,
    onReviewPending: () -> Unit,
    onReviewWrong: () -> Unit,
    onRetryWrong: () -> Unit,
    onOpenSolutions: () -> Unit,
    onDrillSubject: (JeeSubject, Set<String>) -> Unit,
    onDrillChapters: (Set<String>) -> Unit,
) {
    val es = examSideColors()
    val textCol = es.ink
    val dimCol = es.inkSubtle
    val borderCol = es.border
    val report = analytics.report
    val attempt = analytics.attempt
    val comp = analytics.comparison
    val bColor = bandColor(analytics.performanceBand, accent)

    Column(
        Modifier
            .fillMaxSize()
            .background(es.canvas)
            .verticalScroll(rememberScrollState())
            .padding(if (compactPane) 12.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.fillMaxWidth().widthIn(max = 940.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Hero overall performance card
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(es.surface)
                    .border(1.dp, borderCol, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.mock_total_score), color = dimCol, fontSize = 12.sp)
                            MiniTag(analytics.performanceBand, bColor)
                            MiniTag(attempt.difficulty.label, difficultyColor(attempt.difficulty, es))
                            if (comp.isNewBest) {
                                MiniTag(stringResource(R.string.mock_new_best), NtaGreen)
                            }
                        }
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(report.totalMarks.toString(), color = accent, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                            Text("/ ${report.maxMarks}", color = dimCol, fontSize = 16.sp, modifier = Modifier.padding(bottom = 6.dp))
                            comp.deltaMarksVsPrev?.let { dm ->
                                val dc = if (dm > 0) NtaGreen else if (dm < 0) NtaRed else dimCol
                                Text(
                                    "${MockExamAnalytics.formatSignedInt(dm)} vs last",
                                    color = dc,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 7.dp),
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            String.format(Locale.US, "%.1f%%", report.scorePct),
                            color = textCol,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        comp.deltaScorePctVsPrev?.let { dp ->
                            val dc = if (dp > 0.05) NtaGreen else if (dp < -0.05) NtaRed else dimCol
                            Text(
                                MockExamAnalytics.formatSignedDelta(dp),
                                color = dc,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        val acc = report.accuracyPct?.let { String.format(Locale.US, "Acc %.1f%%", it) } ?: "Not yet graded"
                        Text(acc, color = NtaGreen, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                LinearProgressIndicator(
                    progress = { (report.scorePct / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = bColor,
                    trackColor = borderCol,
                )

                Text(analytics.bandSummary, color = dimCol, fontSize = 12.5.sp, lineHeight = 17.sp)

                // Gross earned vs negative-marking loss
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(es.surfaceMuted)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.mock_marks_earned_fmt, analytics.grossPositiveMarks),
                        color = NtaGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.mock_marks_lost_fmt, analytics.negativeMarksLost),
                        color = if (analytics.negativeMarksLost > 0) NtaRed else dimCol,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.mock_attempt_rate_fmt, String.format(Locale.US, "%.0f%%", analytics.attemptRatePct)),
                        color = textCol,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniTag("Correct ${report.correct}", NtaGreen)
                    if (report.partial > 0) MiniTag("Partial ${report.partial}", NtaAmber)
                    MiniTag("Wrong ${report.wrong}", NtaRed)
                    MiniTag("Skipped ${report.unattempted}", dimCol)
                    if (report.pendingKey > 0) MiniTag("Needs key ${report.pendingKey}", NtaPurple)
                    MiniTag("Time ${MockExamEngine.formatDurationShort(report.totalSpentSeconds)}", accent)
                    if (report.attempted > 0) {
                        MiniTag("Avg ${MockExamEngine.formatDurationShort(analytics.avgSecondsPerAttempt)}/Q", SubjectPhysicsColor)
                    }
                    if (analytics.avgSecondsCorrect != null && analytics.avgSecondsWrong != null) {
                        MiniTag(
                            "✓ ${MockExamEngine.formatDurationShort(analytics.avgSecondsCorrect)} · ✗ ${MockExamEngine.formatDurationShort(analytics.avgSecondsWrong)}",
                            if (analytics.avgSecondsWrong >= analytics.avgSecondsCorrect + 30) NtaAmber else dimCol,
                        )
                    }
                }

                // Quick jump actions
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(stringResource(R.string.mock_review_answer_key), filled = false, color = accent, onClick = onOpenAnswerKey)
                    if (report.wrong > 0) {
                        PillButton(stringResource(R.string.mock_review_wrong_fmt, report.wrong), filled = false, color = NtaRed, onClick = onReviewWrong)
                        PillButton(stringResource(R.string.mock_retry_wrong_fmt, report.wrong), filled = false, color = accent, onClick = onRetryWrong)
                    }
                    PillButton(stringResource(R.string.mock_review_solutions), filled = true, color = accent, onClick = onOpenSolutions)
                }
            }

            // 2. Difficulty-wise accuracy breakdown
            if (analytics.byDifficulty.isNotEmpty()) {
                SectionCard(stringResource(R.string.mock_difficulty_breakdown)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (b in analytics.byDifficulty) {
                            val tier = b.key.toIntOrNull() ?: 2
                            val col = difficultyTierColor(tier, es)
                            val accText = b.accuracyPct?.let { String.format(Locale.US, "%.0f%%", it) } ?: "—"
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(es.surfaceMuted)
                                    .border(1.dp, es.border, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(Modifier.size(7.dp).clip(CircleShape).background(col))
                                    Text(b.label, color = es.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(accText, color = col, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    "${b.correct}✓ ${b.wrong}✗ / ${b.total} Q",
                                    color = es.inkSubtle,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // 3. Pending keys banner
            if (report.pendingKey > 0) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NtaPurple.copy(alpha = 0.12f))
                        .border(1.dp, NtaPurple.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.mock_pending_keys_banner, report.pendingKey),
                        color = textCol,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (session.refreshingKeys) {
                        val prog = session.keysFetchProgress
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = NtaPurple)
                            if (prog != null) {
                                Text("${prog.first}/${prog.second}", color = NtaPurple, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        FilterChipPill(stringResource(R.string.mock_fetch_keys), false, NtaPurple) {
                            session.refreshMissingKeys(includeUnattempted = false)
                        }
                    }
                    FilterChipPill(stringResource(R.string.mock_review_now), true, NtaPurple, onClick = onReviewPending)
                }
            }

            // 3. Priority-increased callout banner (when any subject moved up in priority vs last mock)
            if (analytics.raisedPriorities.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NtaRed.copy(alpha = if (es.isDark) 0.16f else 0.08f))
                        .border(1.dp, NtaRed.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.mock_priority_raised_title),
                        color = NtaRed,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    for (sa in analytics.raisedPriorities) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "↑ ${sa.subject.label}: ${sa.previousPriority?.shortLabel ?: "Prev"} → ${sa.priority.shortLabel} (${sa.studySharePct}% study time)",
                                    color = textCol,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(sa.reason, color = dimCol, fontSize = 11.5.sp)
                            }
                            FilterChipPill(
                                stringResource(R.string.mock_drill_subject_fmt, sa.subject.shortLabel),
                                selected = true,
                                accent = NtaRed,
                            ) { onDrillSubject(sa.subject, sa.weakChapterKeys) }
                        }
                    }
                }
            }

            // 4. Overall actionable insights ("How you're doing")
            if (analytics.insights.isNotEmpty()) {
                SectionCard(stringResource(R.string.mock_overall_insights)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (ins in analytics.insights) {
                            val ic = when (ins.tone) {
                                InsightTone.POSITIVE -> NtaGreen
                                InsightTone.WARNING -> NtaAmber
                                InsightTone.ACTION -> accent
                                InsightTone.NEUTRAL -> dimCol
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ic.copy(alpha = if (es.isDark) 0.12f else 0.07f))
                                    .border(1.dp, ic.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(
                                    Modifier
                                        .padding(top = 5.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ic),
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(ins.title, color = textCol, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text(ins.detail, color = dimCol, fontSize = 11.5.sp, lineHeight = 16.sp)
                                }
                            }
                        }
                    }
                }
            }

            // 5. Comparison with previous mocks + visual trend chart
            SectionCard(stringResource(R.string.mock_comparison_title, attempt.exam.label)) {
                PreviousComparisonBody(
                    exam = attempt.exam,
                    comparison = comp,
                    accent = accent,
                )
            }

            // 6. Subject-wise analysis & adaptive study priorities
            SectionCard(stringResource(R.string.mock_subject_priorities_title)) {
                SubjectPrioritiesBody(
                    subjects = analytics.subjects,
                    onDrillSubject = onDrillSubject,
                )
            }

            // 7. Section-wise breakdown
            if (report.bySection.size > 1) {
                SectionCard(stringResource(R.string.mock_section_breakdown)) {
                    BreakdownTable(rows = report.bySection)
                }
            }

            // 8. Chapter-wise breakdown (weakest first)
            val isRealChapterTest = attempt.questions.any { ':' !in it.id }
            if (isRealChapterTest && report.byChapter.isNotEmpty()) {
                SectionCard(stringResource(R.string.mock_chapter_breakdown)) {
                    val weakKeys = remember(report.byChapter, attempt.exam) {
                        report.byChapter
                            .filter { it.wrong > 0 || (it.attempted > 0 && it.marks < it.maxMarks) }
                            .take(6)
                            .map { "${attempt.exam.id}/${it.key}" }
                            .filter { MockSyllabus.chapterByKey(it) != null }
                            .toSet()
                    }
                    if (weakKeys.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                            PillButton(stringResource(R.string.mock_practice_weak, weakKeys.size), filled = false, color = accent) {
                                onDrillChapters(weakKeys)
                            }
                        }
                    }
                    BreakdownTable(rows = report.byChapter)
                }
            }
        }
    }
}

@Composable
internal fun PreviousComparisonBody(
    exam: JeeExam,
    comparison: PreviousComparison,
    accent: Color,
) {
    val palette = LocalPalette.current
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()

    if (comparison.priorCount == 0) {
        Text(
            stringResource(R.string.mock_comparison_first_note, exam.label),
            color = dimCol,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Delta summary row
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val dp = comparison.deltaScorePctVsPrev ?: 0.0
            StatBox(
                label = stringResource(R.string.mock_vs_last),
                value = MockExamAnalytics.formatSignedDelta(dp),
                color = if (dp > 0.05) NtaGreen else if (dp < -0.05) NtaRed else dimCol,
                modifier = Modifier.weight(1f),
            )
            val da = comparison.deltaScorePctVsAvg ?: 0.0
            StatBox(
                label = stringResource(R.string.mock_vs_avg),
                value = MockExamAnalytics.formatSignedDelta(da),
                color = if (da > 0.05) NtaGreen else if (da < -0.05) NtaRed else dimCol,
                modifier = Modifier.weight(1f),
            )
            StatBox(
                label = stringResource(R.string.mock_personal_best),
                value = String.format(Locale.US, "%.1f%%", comparison.bestScorePct ?: 0.0),
                color = NtaPurple,
                modifier = Modifier.weight(1f),
            )
            StatBox(
                label = stringResource(R.string.mock_avg_score),
                value = String.format(Locale.US, "%.1f%%", comparison.averageScorePct ?: 0.0),
                color = accent,
                modifier = Modifier.weight(1f),
            )
        }

        // Visual score trend bars
        if (comparison.trend.size >= 2) {
            ScoreTrendChart(points = comparison.trend, accent = accent)
        }

        // Compact comparison table (last 5 mocks, newest first)
        val recent = comparison.trend.takeLast(5).reversed()
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text("Mock", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(2.1f))
                Text("Score", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1.0f))
                Text("%", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(0.75f))
                Text("Acc", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(0.75f))
                Text("Δ", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
            }
            HorizontalDivider(color = borderCol)
            for (pt in recent) {
                val rowBg = if (pt.isCurrent) accent.copy(alpha = 0.09f) else Color.Transparent
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(rowBg)
                        .padding(vertical = 5.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (pt.isCurrent) "${pt.title} (current)" else pt.title,
                        color = if (pt.isCurrent) accent else textCol,
                        fontSize = 11.5.sp,
                        fontWeight = if (pt.isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(2.1f),
                    )
                    Text("${pt.marks}/${pt.maxMarks}", color = textCol, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.weight(1.0f))
                    Text(String.format(Locale.US, "%.1f%%", pt.scorePct), color = textCol, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(0.75f))
                    Text(pt.accuracyPct?.let { String.format(Locale.US, "%.0f%%", it) } ?: "—", color = dimCol, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(0.75f))
                    val dStr = pt.deltaPctFromPrior?.let { MockExamAnalytics.formatSignedDelta(it) } ?: "—"
                    val dCol = when {
                        pt.deltaPctFromPrior == null -> dimCol
                        pt.deltaPctFromPrior > 0.05 -> NtaGreen
                        pt.deltaPctFromPrior < -0.05 -> NtaRed
                        else -> dimCol
                    }
                    Text(dStr, color = dCol, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                }
                HorizontalDivider(color = borderCol.copy(alpha = 0.35f))
            }
        }
    }
}

@Composable
internal fun ScoreTrendChart(points: List<MockTrendPoint>, accent: Color) {
    val palette = LocalPalette.current
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()
    val maxPct = maxOf(100.0, points.maxOfOrNull { it.scorePct } ?: 100.0)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.menuBg.toComposeColor())
            .border(1.dp, borderCol.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(R.string.mock_score_trend_label, points.size),
            color = dimCol,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        Row(
            Modifier.fillMaxWidth().height(110.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (pt in points) {
                val frac = (pt.scorePct.coerceAtLeast(0.0) / maxPct).toFloat().coerceIn(0.06f, 1f)
                val barColor = when {
                    pt.isCurrent -> accent
                    pt.scorePct < 0 -> NtaRed
                    else -> accent.copy(alpha = 0.45f)
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        String.format(Locale.US, "%.0f%%", pt.scorePct),
                        color = if (pt.isCurrent) accent else dimCol,
                        fontSize = 10.sp,
                        fontWeight = if (pt.isCurrent) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier
                                .widthIn(max = 32.dp)
                                .fillMaxWidth(0.72f)
                                .fillMaxHeight(frac)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(barColor),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        pt.shortLabel,
                        color = if (pt.isCurrent) textCol else dimCol,
                        fontSize = 10.sp,
                        fontWeight = if (pt.isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectPrioritiesBody(
    subjects: List<SubjectAnalysis>,
    onDrillSubject: (JeeSubject, Set<String>) -> Unit,
) {
    val palette = LocalPalette.current
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()

    if (subjects.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Recommended study-time split bar
        if (subjects.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.mock_study_split_caption),
                    color = dimCol,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(borderCol),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for (sa in subjects) {
                        val w = sa.studySharePct.coerceAtLeast(1).toFloat()
                        Box(
                            Modifier
                                .weight(w)
                                .fillMaxHeight()
                                .background(subjectColor(sa.subject)),
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (sa in subjects) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(subjectColor(sa.subject)))
                            Text(
                                "${sa.subject.shortLabel} ${sa.studySharePct}%",
                                color = textCol,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // Individual subject cards (ordered highest priority first)
        for ((idx, sa) in subjects.withIndex()) {
            val sCol = subjectColor(sa.subject)
            val pCol = priorityColor(sa.priority)
            val cardBorder = if (sa.priorityShift == PriorityShift.INCREASED) NtaRed.copy(alpha = 0.55f) else borderCol
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.menuBg.toComposeColor())
                    .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(sCol))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "#${idx + 1} ${sa.subject.label}",
                            color = textCol,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "${sa.statusLabel} · ${sa.studySharePct}% revision share",
                            color = dimCol,
                            fontSize = 11.sp,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "${sa.stats.marks}/${sa.stats.maxMarks} (${String.format(Locale.US, "%.1f%%", sa.scorePct)})",
                            color = textCol,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        sa.deltaPctVsPrev?.let { dp ->
                            val dc = if (dp > 0.05) NtaGreen else if (dp < -0.05) NtaRed else dimCol
                            Text(
                                "${MockExamAnalytics.formatSignedDelta(dp)} vs last",
                                color = dc,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniTag(sa.priority.label, pCol)
                    if (sa.priorityShift == PriorityShift.INCREASED) {
                        MiniTag("↑ Increased", NtaRed)
                    } else if (sa.priorityShift == PriorityShift.DECREASED) {
                        MiniTag("↓ Eased", NtaGreen)
                    }
                    val accText = sa.stats.accuracyPct?.let { String.format(Locale.US, "Acc %.0f%%", it) } ?: "Acc —"
                    MiniTag(accText, if ((sa.stats.accuracyPct ?: 0.0) >= 75.0) NtaGreen else dimCol)
                    MiniTag("✓${sa.stats.correct} P${sa.stats.partial} ✗${sa.stats.wrong} –${sa.stats.unattempted}", dimCol)
                    if (sa.negativeMarksLost > 0) {
                        MiniTag("−${sa.negativeMarksLost} neg", NtaRed)
                    }
                    if (sa.stats.attempted > 0) {
                        MiniTag("${MockExamEngine.formatDurationShort(sa.avgSecondsPerAttempt)}/Q", sCol)
                    }
                }

                LinearProgressIndicator(
                    progress = { (sa.scorePct / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = sCol,
                    trackColor = borderCol,
                )

                Text(sa.reason, color = dimCol, fontSize = 11.5.sp, lineHeight = 16.sp)

                if (sa.weakChapters.isNotEmpty()) {
                    Text(
                        stringResource(
                            R.string.mock_focus_chapters_fmt,
                            sa.weakChapters.take(3).joinToString(", ") { it.label },
                        ),
                        color = textCol,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    val btnLabel = if (sa.weakChapterKeys.isNotEmpty()) {
                        stringResource(R.string.mock_drill_subject_ch_fmt, sa.subject.shortLabel, sa.weakChapterKeys.size)
                    } else {
                        stringResource(R.string.mock_drill_subject_fmt, sa.subject.shortLabel)
                    }
                    FilterChipPill(btnLabel, selected = sa.priority == PriorityLevel.HIGH, accent = pCol) {
                        onDrillSubject(sa.subject, sa.weakChapterKeys)
                    }
                }
            }
        }
    }
}

/**
 * Filterable Answer Key sheet listing every question with your response, official key, marks, and
 * time spent. Tapping any row jumps directly to its live ExamSIDE solution.
 */
@Composable
internal fun MockAnswerKeyTab(
    attempt: MockAttempt,
    report: AttemptReport,
    session: MockExamSession,
    accent: Color,
    onOpenQuestion: (Int) -> Unit,
) {
    val palette = LocalPalette.current
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()

    var subjFilter by remember(attempt.attemptId) { mutableStateOf<JeeSubject?>(null) }
    var outcomeFilter by remember(attempt.attemptId) { mutableStateOf<ReviewFilter>(ReviewFilter.ALL) }

    val availableSubjects = remember(attempt.questions) { attempt.questions.map { it.subject }.distinct() }
    val loadedCount = remember(attempt.questions) { attempt.questions.count { it.answerKey != null } }
    val missingCount = attempt.questions.size - loadedCount

    val rows = remember(report.byQuestion, subjFilter, outcomeFilter) {
        report.byQuestion.filter { qs ->
            (subjFilter == null || qs.question.subject == subjFilter) && matchesReviewFilter(qs, outcomeFilter)
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Key status + Load all keys bar
        Row(
            Modifier
                .fillMaxWidth()
                .background(palette.panel.toComposeColor())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.mock_keys_loaded_fmt, loadedCount, attempt.questions.size),
                    color = textCol,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.mock_answer_key_tap_hint),
                    color = dimCol,
                    fontSize = 11.sp,
                )
            }
            if (missingCount > 0) {
                if (session.refreshingKeys) {
                    val prog = session.keysFetchProgress
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = accent)
                        Text(
                            if (prog != null) "${prog.first}/${prog.second}" else stringResource(R.string.mock_loading_keys),
                            color = accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    FilterChipPill(
                        stringResource(R.string.mock_load_all_keys_fmt, missingCount),
                        selected = true,
                        accent = accent,
                    ) { session.refreshMissingKeys(includeUnattempted = true) }
                }
            }
        }
        HorizontalDivider(color = borderCol)

        // Subject + outcome filter bar
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (availableSubjects.size > 1) {
                FilterChipPill(stringResource(R.string.mock_all_subjects), subjFilter == null, accent) { subjFilter = null }
                for (s in availableSubjects) {
                    FilterChipPill(s.shortLabel, subjFilter == s, subjectColor(s)) { subjFilter = if (subjFilter == s) null else s }
                }
                Spacer(Modifier.width(4.dp))
            }
            for (f in listOf(ReviewFilter.ALL, ReviewFilter.WRONG, ReviewFilter.UNATTEMPTED, ReviewFilter.CORRECT, ReviewFilter.PARTIAL, ReviewFilter.PENDING)) {
                val cnt = report.byQuestion.count { (subjFilter == null || it.question.subject == subjFilter) && matchesReviewFilter(it, f) }
                if (f != ReviewFilter.ALL && cnt == 0) continue
                FilterChipPill("${f.label} ($cnt)", outcomeFilter == f, accent) { outcomeFilter = f }
            }
        }

        // Table header
        Row(
            Modifier
                .fillMaxWidth()
                .background(palette.menuBg.toComposeColor())
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Q#", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(38.dp))
            Text("Subj", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(46.dp))
            Text("Yours", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("Key", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("Marks", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(50.dp))
            Text("Time", color = dimCol, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
        }
        HorizontalDivider(color = borderCol)

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            if (rows.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.mock_no_matching_questions), color = dimCol, fontSize = 12.5.sp)
                }
            } else {
                for (qs in rows) {
                    val q = qs.question
                    val col = outcomeColor(qs.outcome, dimCol)
                    val markStr = when {
                        qs.outcome == GradeOutcome.PENDING_KEY -> "?"
                        qs.marks > 0 -> "+${qs.marks}"
                        else -> qs.marks.toString()
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clickable(role = Role.Button) { onOpenQuestion(qs.index) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(col.copy(alpha = 0.16f))
                                .border(1.dp, col, RoundedCornerShape(7.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(q.number.toString(), color = col, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            q.subject.shortLabel,
                            color = subjectColor(q.subject),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(46.dp),
                        )
                        Text(
                            if (q.isAnswered) q.response.display(q.kind) else "—",
                            color = if (q.isAnswered) col else dimCol,
                            fontSize = 12.sp,
                            fontWeight = if (q.isAnswered) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        val keyText = q.answerKey?.display() ?: when (q.manualOverride) {
                            ManualOverride.CORRECT -> "Marked ✓"
                            ManualOverride.WRONG -> "Marked ✗"
                            ManualOverride.SKIP -> "Skipped"
                            ManualOverride.NONE -> "Open →"
                        }
                        Text(
                            keyText,
                            color = if (q.answerKey != null) NtaGreen else dimCol,
                            fontSize = 12.sp,
                            fontWeight = if (q.answerKey != null) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            markStr,
                            color = col,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(50.dp),
                        )
                        Text(
                            if (q.spentSeconds > 0) MockExamEngine.formatDurationShort(q.spentSeconds) else "—",
                            color = dimCol,
                            fontSize = 11.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(52.dp),
                        )
                    }
                    HorizontalDivider(color = borderCol.copy(alpha = 0.35f))
                }
            }
        }
    }
}

/** Compact adaptive subject-priority banner shown in Builder & History when prior mocks exist. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PriorityPlanBanner(
    plan: StudyPriorityPlan,
    accent: Color,
    onDrillTopPriority: () -> Unit,
    onDrillSubject: (JeeSubject, Set<String>) -> Unit,
) {
    val palette = LocalPalette.current
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val hasRaised = plan.raisedSubjects.isNotEmpty()
    val tint = if (hasRaised) NtaRed else accent

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = if (palette.isDark) 0.14f else 0.08f))
            .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (hasRaised) stringResource(R.string.mock_plan_raised_header, plan.exam.label)
                    else stringResource(R.string.mock_plan_header, plan.exam.label),
                    color = if (hasRaised) NtaRed else textCol,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(R.string.mock_plan_sub_fmt, plan.basedOnTitle, plan.mockCount),
                    color = dimCol,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (plan.subjects.isNotEmpty()) {
                FilterChipPill(stringResource(R.string.mock_practice_priority), selected = true, accent = tint, onClick = onDrillTopPriority)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (sa in plan.subjects) {
                val arrow = when (sa.priorityShift) {
                    PriorityShift.INCREASED -> "↑ "
                    PriorityShift.DECREASED -> "↓ "
                    else -> ""
                }
                FilterChipPill(
                    "$arrow${sa.subject.shortLabel}: ${sa.priority.shortLabel} (${sa.studySharePct}%)",
                    selected = sa.priority == PriorityLevel.HIGH,
                    accent = priorityColor(sa.priority),
                ) { onDrillSubject(sa.subject, sa.weakChapterKeys) }
            }
        }
    }
}
