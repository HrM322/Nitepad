package com.xnotes.ui.mock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.ExplorerIcon
import com.xnotes.ui.Tooltip
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HubTab { BUILDER, HISTORY }

internal fun mockAccent(isDark: Boolean): Color =
    if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

internal val NtaGreen = Color(0xFF16A34A)
internal val NtaRed = Color(0xFFDC2626)
internal val NtaPurple = Color(0xFF7C3AED)
internal val NtaPurpleDot = Color(0xFF22C55E)
internal val NtaAmber = Color(0xFFD97706)

private fun subjectDotColor(subject: JeeSubject): Color = when (subject) {
    JeeSubject.PHYSICS -> Color(0xFF2563EB)
    JeeSubject.CHEMISTRY -> Color(0xFF16A34A)
    JeeSubject.MATHEMATICS -> Color(0xFFD97706)
}

/**
 * Built-in JEE Main & JEE Advanced CBT Mock Tests pane powered by live PYQs from ExamSIDE.com,
 * styled cleanly after ExamSIDE's crisp neutral-canvas and hairline-card design language.
 */
@Composable
internal fun MockExamPane(
    session: MockExamSession,
    compactPane: Boolean,
    sidebarOpen: Boolean = true,
    onShowSidebar: (() -> Unit)? = null,
    onOpenRoughSheet: (() -> Unit)? = null,
    onOpenExamSideUrl: ((String) -> Unit)? = null,
    onSwapSides: (() -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    onMessage: ((String) -> Unit)? = null,
    mounted: Boolean = true,
    handleBack: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val es = examSideColors()
    val surfaceArgb = es.surface.toArgb()
    LaunchedEffect(palette.isDark, surfaceArgb) {
        session.syncTheme(palette.isDark, surfaceArgb)
    }
    SideEffect {
        session.onMessage = onMessage
    }

    val frameShape = MaterialTheme.shapes.large
    val containerMod = if (compactPane) {
        modifier.fillMaxSize().background(es.canvas)
    } else {
        modifier
            .fillMaxSize()
            .clip(frameShape)
            .background(es.canvas)
            .border(1.dp, es.border, frameShape)
    }

    Box(containerMod) {
        val attempt = session.currentAttempt
        when {
            attempt == null -> MockHubScreen(
                session = session,
                compactPane = compactPane,
                sidebarOpen = sidebarOpen,
                onShowSidebar = onShowSidebar,
                onOpenExamSideUrl = onOpenExamSideUrl,
                onSwapSides = onSwapSides,
                onExpand = onExpand,
                onClose = onClose,
            )
            attempt.phase == AttemptPhase.INSTRUCTIONS -> {
                BackHandler(enabled = handleBack) { session.closeCurrentAttemptToHub() }
                MockInstructionsScreen(
                    attempt = attempt,
                    onBack = { session.discardResumable() },
                    onStart = { session.beginExam() },
                )
            }
            attempt.phase == AttemptPhase.SUBMITTED -> {
                BackHandler(enabled = handleBack) { session.closeCurrentAttemptToHub() }
                MockReviewScreen(
                    session = session,
                    attempt = attempt,
                    compactPane = compactPane,
                    mounted = mounted,
                    onBack = { session.closeCurrentAttemptToHub() },
                    onRetake = { session.retakeAttempt(attempt) },
                    onOpenRoughSheet = onOpenRoughSheet,
                    onOpenExamSideUrl = onOpenExamSideUrl,
                    onSwapSides = onSwapSides,
                    onExpand = onExpand,
                    onClose = onClose,
                )
            }
            else -> MockRunnerScreen(
                session = session,
                attempt = attempt,
                compactPane = compactPane,
                mounted = mounted,
                handleBack = handleBack,
                onOpenRoughSheet = onOpenRoughSheet,
                onSwapSides = onSwapSides,
                onExpand = onExpand,
                onClose = onClose,
            )
        }
    }
}

@Composable
private fun MockHubScreen(
    session: MockExamSession,
    compactPane: Boolean,
    sidebarOpen: Boolean,
    onShowSidebar: (() -> Unit)?,
    onOpenExamSideUrl: ((String) -> Unit)?,
    onSwapSides: (() -> Unit)?,
    onExpand: (() -> Unit)?,
    onClose: (() -> Unit)?,
) {
    val es = examSideColors()
    val accent = es.brandBlue
    var tab by remember { mutableStateOf(HubTab.BUILDER) }
    val cfg = session.config

    LaunchedEffect(cfg.exam, cfg.mode) {
        if (cfg.mode == MockSourceMode.PAST_PAPER) {
            session.refreshPastPapers(cfg.exam)
        }
    }

    Column(Modifier.fillMaxSize().background(es.canvas)) {
        // ExamSIDE-style crisp top navbar: bold wordmark + soft blue badge + right tabs/actions.
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .background(es.surface)
                .padding(horizontal = if (compactPane) 10.dp else 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!compactPane && !sidebarOpen && onShowSidebar != null) {
                Tooltip(stringResource(R.string.show_sidebar)) {
                    IconButton(onClick = onShowSidebar) {
                        Icon(XnotesIcons.menu, stringResource(R.string.show_sidebar), tint = es.ink, modifier = Modifier.size(22.dp))
                    }
                }
            }
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.mock_tests),
                    color = es.ink,
                    fontSize = if (compactPane) 16.sp else 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(es.brandBlueSoft)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "JEE",
                        color = es.brandBlue,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                    )
                }
            }
            SegmentedRow(
                options = listOf(
                    HubTab.BUILDER to stringResource(R.string.mock_tab_new),
                    HubTab.HISTORY to if (session.history.isEmpty()) stringResource(R.string.mock_tab_history)
                    else "${stringResource(R.string.mock_tab_history)} (${session.history.size})",
                ),
                selected = tab,
                onSelect = { tab = it },
                accent = accent,
            )
            if (compactPane) {
                if (onSwapSides != null) ExplorerIcon(XnotesIcons.swapSides, stringResource(R.string.examside_swap_sides), onClick = onSwapSides)
                if (onExpand != null) ExplorerIcon(XnotesIcons.fullscreen, stringResource(R.string.examside_expand), onClick = onExpand)
                if (onClose != null) ExplorerIcon(XnotesIcons.close, stringResource(R.string.mock_close_pane), onClick = onClose)
            }
        }
        HorizontalDivider(color = es.border)

        when (tab) {
            HubTab.BUILDER -> MockBuilderTab(
                session = session,
                compactPane = compactPane,
                accent = accent,
                onOpenExamSideUrl = onOpenExamSideUrl,
            )
            HubTab.HISTORY -> MockHistoryTab(
                history = session.history,
                accent = accent,
                onOpen = { session.openHistoryAttempt(it) },
                onRetake = { session.retakeAttempt(it) },
                onDelete = { session.deleteHistoryAttempt(it.attemptId) },
                onDrillSubject = { exam, subj, keys ->
                    session.focusSubjectPriority(exam, subj, keys)
                    tab = HubTab.BUILDER
                },
                onDrillTopPriority = { plan ->
                    val top = plan.subjects.firstOrNull() ?: return@MockHistoryTab
                    if (plan.recommendedChapterKeys.isNotEmpty()) {
                        session.focusWeakChapters(plan.exam, plan.recommendedChapterKeys)
                    } else {
                        session.focusSubjectPriority(plan.exam, top.subject, top.weakChapterKeys)
                    }
                    tab = HubTab.BUILDER
                },
                onStartNew = { tab = HubTab.BUILDER },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MockBuilderTab(
    session: MockExamSession,
    compactPane: Boolean,
    accent: Color,
    onOpenExamSideUrl: ((String) -> Unit)?,
) {
    val es = examSideColors()
    val cfg = session.config
    val targetChapters = remember(cfg.exam, cfg.mode, cfg.selectedChapterKeys, cfg.includeOutOfSyllabus) {
        MockExamEngine.resolveTargetChapters(cfg)
    }
    val activeSubjects = remember(targetChapters) {
        JeeSubject.entries.count { s -> targetChapters.any { it.subject == s } }
    }
    val sections = remember(cfg) { MockExamEngine.resolveSections(cfg) }
    val plannedQuestions = sections.sumOf { it.count } * activeSubjects
    val plannedMaxMarks = sections.sumOf { it.maxAttempt * it.marking.full } * activeSubjects
    val plannedDuration = when {
        cfg.useCustomCounts -> cfg.customDurationMinutes
        cfg.mode == MockSourceMode.FULL_SYLLABUS -> cfg.pattern.durationMinutes
        else -> MockExamEngine.recommendedDurationMinutes(cfg.exam, plannedQuestions.coerceAtLeast(1))
    }

    val canGenerate = session.buildProgress == null && when (cfg.mode) {
        MockSourceMode.PAST_PAPER -> cfg.selectedPaper != null
        MockSourceMode.FULL_SYLLABUS -> true
        MockSourceMode.CUSTOM_CHAPTERS -> targetChapters.isNotEmpty() && plannedQuestions > 0
    }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (compactPane) 12.dp else 20.dp, vertical = if (compactPane) 12.dp else 20.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            val wide = maxWidth >= 620.dp
            val medium = maxWidth >= 420.dp
            val fourCols = maxWidth >= 780.dp
            Column(
                Modifier.fillMaxWidth().widthIn(max = 920.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Hero header (mirrors ExamSIDE homepage: eyebrow + bold dark title + muted subtitle).
                if (!compactPane) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.mock_hero_eyebrow),
                            color = es.inkSubtle,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                        )
                        Text(
                            text = stringResource(R.string.mock_hero_title),
                            color = es.ink,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.6).sp,
                            lineHeight = 31.sp,
                        )
                        Text(
                            text = stringResource(R.string.mock_hero_subtitle),
                            color = es.inkMuted,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                        )
                    }
                }

                // Resume unfinished mock banner.
                session.resumableAttempt?.let { saved ->
                    EsCard(
                        radius = 12.dp,
                        padding = 14.dp,
                        borderColor = NtaAmber.copy(alpha = 0.55f),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(NtaAmber.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(XnotesIcons.clock, null, tint = NtaAmber, modifier = Modifier.size(18.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.mock_resume_title, saved.title),
                                    color = es.ink,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val answered = saved.questions.count { it.isAnswered }
                                Text(
                                    "$answered/${saved.questions.size} answered · ${MockExamEngine.formatClock(saved.remainingSeconds)} left · ${saved.difficulty.shortLabel}",
                                    color = es.inkMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            PillButton(stringResource(R.string.mock_resume), filled = true, color = es.primary, contentColor = es.onPrimary) {
                                session.resumeExam()
                            }
                            ExplorerIcon(XnotesIcons.trash, stringResource(R.string.mock_discard)) {
                                session.discardResumable()
                            }
                        }
                    }
                }

                // Adaptive subject priority banner from latest completed mock.
                val priorityPlan = remember(cfg.exam, session.history) {
                    MockExamAnalytics.computeLatestPriorityPlan(cfg.exam, session.history)
                }
                if (priorityPlan != null) {
                    PriorityPlanBanner(
                        plan = priorityPlan,
                        accent = accent,
                        onDrillTopPriority = {
                            val top = priorityPlan.subjects.firstOrNull() ?: return@PriorityPlanBanner
                            if (priorityPlan.recommendedChapterKeys.isNotEmpty()) {
                                session.focusWeakChapters(priorityPlan.exam, priorityPlan.recommendedChapterKeys)
                            } else {
                                session.focusSubjectPriority(priorityPlan.exam, top.subject, top.weakChapterKeys)
                            }
                        },
                        onDrillSubject = { subj, keys ->
                            session.focusSubjectPriority(priorityPlan.exam, subj, keys)
                        },
                    )
                }

                // ExamSIDE-style Exam Cards (JEE Main & JEE Advanced with inline mode buttons).
                if (wide) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (exam in JeeExam.entries) {
                            ExamSideExamCard(
                                exam = exam,
                                selectedExam = cfg.exam == exam,
                                selectedMode = cfg.mode,
                                modifier = Modifier.weight(1f),
                                onSelect = { mode -> session.selectExamAndMode(exam, mode) },
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (exam in JeeExam.entries) {
                            ExamSideExamCard(
                                exam = exam,
                                selectedExam = cfg.exam == exam,
                                selectedMode = cfg.mode,
                                modifier = Modifier.fillMaxWidth(),
                                onSelect = { mode -> session.selectExamAndMode(exam, mode) },
                            )
                        }
                    }
                }

                // Difficulty Level Selector (Easy, Medium, Hard, Normal like JEE).
                if (cfg.mode != MockSourceMode.PAST_PAPER) {
                    DifficultySelectorCard(
                        selected = cfg.difficulty,
                        exam = cfg.exam,
                        twoColumns = medium,
                        fourColumns = fourCols,
                        onSelect = { lvl -> session.updateConfig { it.copy(difficulty = lvl) } },
                    )
                }

                // Pattern selector (Full Syllabus & Chapter-wise).
                if (cfg.mode != MockSourceMode.PAST_PAPER) {
                    val patterns = remember(cfg.exam) { ExamPatterns.forExam(cfg.exam) }
                    SectionCard(stringResource(R.string.mock_pattern_heading)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (p in patterns) {
                                val sel = cfg.pattern.id == p.id
                                val shape = RoundedCornerShape(10.dp)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(shape)
                                        .background(if (sel) es.surfaceMuted else es.surface)
                                        .border(if (sel) 1.5.dp else 1.dp, if (sel) es.primary else es.border, shape)
                                        .clickable(role = Role.RadioButton) {
                                            session.updateConfig { it.copy(pattern = p) }
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .padding(top = 2.dp)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(if (sel) es.primary else Color.Transparent)
                                            .border(1.5.dp, if (sel) es.primary else es.borderStrong, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (sel) {
                                            Icon(XnotesIcons.check, null, tint = es.onPrimary, modifier = Modifier.size(12.dp))
                                        }
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                p.title,
                                                color = es.ink,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                "${p.totalQuestions} Q · ${p.totalMarks} M · ${p.durationMinutes}m",
                                                color = es.inkMuted,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                        Text(p.subtitle, color = es.inkSubtle, fontSize = 12.sp)
                                        Spacer(Modifier.height(2.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            for (s in p.sectionsPerSubject) {
                                                val capNote = if (s.maxAttempt < s.count) " (any ${s.maxAttempt})" else ""
                                                MiniTag("${s.code}: ${s.count} ${s.kind.shortLabel}$capNote · ${s.marking.compactSummary()}", es.brandBlue)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (cfg.mode == MockSourceMode.CUSTOM_CHAPTERS) {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = es.border)
                            Spacer(Modifier.height(6.dp))
                            OptionSwitchRow(
                                title = stringResource(R.string.mock_custom_counts_toggle),
                                subtitle = stringResource(R.string.mock_custom_counts_hint),
                                checked = cfg.useCustomCounts,
                            ) { checked ->
                                session.updateConfig { cur ->
                                    if (checked) {
                                        val isAdv = cur.exam == JeeExam.ADVANCED
                                        val s = if (cur.customSinglePerSubject == 0 && cur.customNumericalPerSubject == 0) (if (isAdv) 4 else 10) else cur.customSinglePerSubject
                                        val mu = if (isAdv && cur.customMultiPerSubject == 0) 4 else cur.customMultiPerSubject
                                        val n = if (cur.customNumericalPerSubject == 0) (if (isAdv) 4 else 5) else cur.customNumericalPerSubject
                                        val tot = (s + mu + n + cur.customMatchPerSubject) * activeSubjects.coerceAtLeast(1)
                                        cur.copy(
                                            useCustomCounts = true,
                                            customSinglePerSubject = s,
                                            customMultiPerSubject = mu,
                                            customNumericalPerSubject = n,
                                            customDurationMinutes = MockExamEngine.recommendedDurationMinutes(cur.exam, tot.coerceAtLeast(5)),
                                        )
                                    } else {
                                        cur.copy(useCustomCounts = false)
                                    }
                                }
                            }
                            if (cfg.useCustomCounts) {
                                Spacer(Modifier.height(6.dp))
                                CustomCountsEditor(
                                    cfg = cfg,
                                    activeSubjects = activeSubjects.coerceAtLeast(1),
                                    accent = accent,
                                    onChange = { session.updateConfig(it) },
                                )
                            }
                        }
                    }
                }

                // Chapter Picker or Past Paper Picker.
                when (cfg.mode) {
                    MockSourceMode.CUSTOM_CHAPTERS -> ChapterPickerCard(
                        session = session,
                        twoColumns = wide,
                        accent = accent,
                    )
                    MockSourceMode.PAST_PAPER -> PastPaperPickerCard(
                        session = session,
                        accent = accent,
                    )
                    MockSourceMode.FULL_SYLLABUS -> Unit
                }

                // Sampling & Exam Options.
                if (cfg.mode != MockSourceMode.PAST_PAPER) {
                    SectionCard(stringResource(R.string.mock_options_heading)) {
                        Text(stringResource(R.string.mock_year_range), color = es.inkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (yf in YearFilter.entries) {
                                EsDotPill(
                                    label = yf.label,
                                    dotColor = es.brandBlue,
                                    selected = cfg.yearFilter == yf,
                                ) { session.updateConfig { it.copy(yearFilter = yf) } }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.mock_sampling_label), color = es.inkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            EsDotPill(stringResource(R.string.mock_sampling_weighted), NtaPurple, cfg.samplingMode == SamplingMode.WEIGHTED) {
                                session.updateConfig { it.copy(samplingMode = SamplingMode.WEIGHTED) }
                            }
                            EsDotPill(stringResource(R.string.mock_sampling_balanced), NtaGreen, cfg.samplingMode == SamplingMode.BALANCED) {
                                session.updateConfig { it.copy(samplingMode = SamplingMode.BALANCED) }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = es.border)
                        Spacer(Modifier.height(4.dp))
                        OptionSwitchRow(
                            title = stringResource(R.string.mock_skip_seen),
                            subtitle = if (session.seenIds.isEmpty()) stringResource(R.string.mock_skip_seen_hint)
                            else stringResource(R.string.mock_skip_seen_count, session.seenIds.size),
                            checked = cfg.skipSeen,
                            trailingLabel = if (session.seenIds.isNotEmpty()) stringResource(R.string.mock_reset) else null,
                            onTrailing = { session.clearSeenHistory() },
                            onCheckedChange = { on -> session.updateConfig { it.copy(skipSeen = on) } },
                        )
                        OptionSwitchRow(
                            title = stringResource(R.string.mock_hide_meta),
                            subtitle = stringResource(R.string.mock_hide_meta_hint),
                            checked = cfg.hideMetaDuringTest,
                            onCheckedChange = { on -> session.updateConfig { it.copy(hideMetaDuringTest = on) } },
                        )
                        if (cfg.mode == MockSourceMode.FULL_SYLLABUS && cfg.exam == JeeExam.MAIN) {
                            OptionSwitchRow(
                                title = stringResource(R.string.mock_include_deleted),
                                subtitle = stringResource(R.string.mock_include_deleted_hint),
                                checked = cfg.includeOutOfSyllabus,
                                onCheckedChange = { on -> session.updateConfig { it.copy(includeOutOfSyllabus = on) } },
                            )
                        }
                    }
                }

                // Error banner with 1-tap Open ExamSIDE & Try again actions.
                session.buildError?.let { err ->
                    EsCard(
                        radius = 12.dp,
                        padding = 14.dp,
                        borderColor = NtaRed.copy(alpha = 0.55f),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NtaRed.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(XnotesIcons.info, null, tint = NtaRed, modifier = Modifier.size(16.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(err, color = es.ink, fontSize = 12.5.sp, lineHeight = 18.sp)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (session.buildNeedsVerification && onOpenExamSideUrl != null) {
                                        PillButton(
                                            label = stringResource(R.string.mock_open_examside_btn),
                                            filled = true,
                                            color = es.brandBlue,
                                        ) { onOpenExamSideUrl(cfg.exam.chapterIndexUrl) }
                                    }
                                    PillButton(
                                        label = stringResource(R.string.mock_retry),
                                        filled = !session.buildNeedsVerification,
                                        color = es.primary,
                                        contentColor = if (!session.buildNeedsVerification) es.onPrimary else es.ink,
                                    ) { session.startBuild() }
                                }
                            }
                        }
                    }
                }

                Text(
                    stringResource(R.string.mock_attribution_note),
                    color = es.inkSubtle,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
        }

        // Sticky bottom Generate / live Progress bar.
        HorizontalDivider(color = es.border)
        val progress = session.buildProgress
        Row(
            Modifier
                .fillMaxWidth()
                .background(es.surface)
                .padding(horizontal = if (compactPane) 12.dp else 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (progress != null) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val pyqSuffix = if (progress.collectedCount > 0) " · ${progress.collectedCount} PYQs" else ""
                    Text(
                        "${progress.label} (${progress.completed}/${progress.total})$pyqSuffix",
                        color = es.ink,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val frac = if (progress.total <= 0) 0f else (progress.completed.toFloat() / progress.total).coerceIn(0f, 1f)
                    if (progress.completed == 0) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = es.primary,
                            trackColor = es.border,
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = es.primary,
                            trackColor = es.border,
                        )
                    }
                    if (progress.stage.isNotEmpty()) {
                        Text(progress.stage, color = es.inkSubtle, fontSize = 11.sp, maxLines = 1)
                    }
                }
                PillButton(stringResource(R.string.cancel), filled = false, color = es.inkMuted) {
                    session.cancelBuild()
                }
            } else if (cfg.mode != MockSourceMode.PAST_PAPER) {
                Column(Modifier.weight(1f)) {
                    val summary = when {
                        targetChapters.isEmpty() -> stringResource(R.string.mock_select_at_least_one)
                        else -> "$plannedQuestions Q · $plannedMaxMarks marks · $plannedDuration min"
                    }
                    Text(summary, color = es.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(difficultyColor(cfg.difficulty, es)),
                        )
                        Text(
                            "${cfg.difficulty.label} · ${cfg.pattern.title}",
                            color = es.inkSubtle,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                PillButton(
                    label = stringResource(R.string.mock_generate_cta),
                    filled = true,
                    color = es.primary,
                    contentColor = es.onPrimary,
                    enabled = canGenerate,
                ) { session.startBuild() }
            } else {
                Text(
                    stringResource(R.string.mock_pick_paper_footer),
                    color = es.inkSubtle,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** ExamSIDE-inspired exam card with emblem badge, meta line, and inline mode action buttons. */
@Composable
private fun ExamSideExamCard(
    exam: JeeExam,
    selectedExam: Boolean,
    selectedMode: MockSourceMode,
    modifier: Modifier = Modifier,
    onSelect: (MockSourceMode) -> Unit,
) {
    val es = examSideColors()
    val isMain = exam == JeeExam.MAIN
    val badgeBg = if (isMain) es.mainSoft else es.advSoft
    val badgeFg = if (isMain) es.mainAccent else es.advAccent
    val chapterCount = if (isMain) MockSyllabus.JEE_MAIN_CHAPTERS.size else MockSyllabus.JEE_ADVANCED_CHAPTERS.size
    val meta = if (isMain) "$chapterCount chapters · 75 Q · 300 marks" else "$chapterCount chapters · 48 Q · 180 marks"
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .clip(shape)
            .background(es.surface)
            .border(if (selectedExam) 1.5.dp else 1.dp, if (selectedExam) es.primary else es.border, shape)
            .clickable { onSelect(if (selectedExam) selectedMode else MockSourceMode.FULL_SYLLABUS) }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeBg)
                    .border(1.dp, badgeFg.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isMain) "JM" else "JA",
                    color = badgeFg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = exam.label,
                    color = es.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = meta,
                    color = es.inkSubtle,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
            if (selectedExam) {
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(es.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(XnotesIcons.check, null, tint = es.onPrimary, modifier = Modifier.size(12.dp))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            EsActionButton(
                label = stringResource(R.string.mock_mode_full),
                selected = selectedExam && selectedMode == MockSourceMode.FULL_SYLLABUS,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(MockSourceMode.FULL_SYLLABUS) },
            )
            EsActionButton(
                label = stringResource(R.string.mock_mode_chapters),
                selected = selectedExam && selectedMode == MockSourceMode.CUSTOM_CHAPTERS,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(MockSourceMode.CUSTOM_CHAPTERS) },
            )
            EsActionButton(
                label = stringResource(R.string.mock_mode_papers),
                selected = selectedExam && selectedMode == MockSourceMode.PAST_PAPER,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(MockSourceMode.PAST_PAPER) },
            )
        }
    }
}

/** 4-level Difficulty selector card: Normal (like JEE), Easy, Medium, Hard. */
@Composable
private fun DifficultySelectorCard(
    selected: DifficultyLevel,
    exam: JeeExam,
    twoColumns: Boolean,
    fourColumns: Boolean,
    onSelect: (DifficultyLevel) -> Unit,
) {
    val es = examSideColors()
    val levels = DifficultyLevel.entries

    EsCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.mock_difficulty_heading),
                color = es.ink,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(difficultyColor(selected, es)),
                )
                Text(
                    text = selected.label,
                    color = es.inkMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        val cols = when {
            fourColumns -> 4
            twoColumns -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in levels.chunked(cols)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (lvl in row) {
                        val active = lvl == selected
                        val dot = difficultyColor(lvl, es)
                        val shape = RoundedCornerShape(11.dp)
                        val desc = if (lvl == DifficultyLevel.NORMAL) {
                            if (exam == JeeExam.ADVANCED) "Real JEE mix: ~20% Easy, 45% Med, 35% Hard"
                            else "Real JEE mix: ~30% Easy, 50% Med, 20% Hard"
                        } else {
                            lvl.description
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(if (active) es.surfaceMuted else es.surface)
                                .border(if (active) 1.5.dp else 1.dp, if (active) es.primary else es.border, shape)
                                .clickable(role = Role.RadioButton) { onSelect(lvl) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                                Text(
                                    text = lvl.label,
                                    color = es.ink,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(dot.copy(alpha = 0.12f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = lvl.badge,
                                        color = dot,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Text(
                                text = desc,
                                color = es.inkSubtle,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.mock_difficulty_note),
            color = es.inkSubtle,
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomCountsEditor(
    cfg: MockConfig,
    activeSubjects: Int,
    accent: Color,
    onChange: ((MockConfig) -> MockConfig) -> Unit,
) {
    val isAdv = cfg.exam == JeeExam.ADVANCED
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            fun applyPreset(s: Int, mu: Int, n: Int, ma: Int) {
                val total = (s + mu + n + ma) * activeSubjects
                onChange {
                    it.copy(
                        customSinglePerSubject = s,
                        customMultiPerSubject = mu,
                        customNumericalPerSubject = n,
                        customMatchPerSubject = ma,
                        customDurationMinutes = MockExamEngine.recommendedDurationMinutes(it.exam, total),
                    )
                }
            }
            FilterChipPill("Quick", false, accent) { if (isAdv) applyPreset(3, 2, 2, 0) else applyPreset(8, 0, 2, 0) }
            FilterChipPill("Chapter Drill", false, accent) { if (isAdv) applyPreset(5, 4, 5, 2) else applyPreset(20, 0, 5, 0) }
            FilterChipPill("Half", false, accent) { if (isAdv) applyPreset(2, 2, 3, 1) else applyPreset(10, 0, 3, 0) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StepperTile("Single MCQ / subj", cfg.customSinglePerSubject, 0..60, 1) { v ->
                onChange { it.copy(customSinglePerSubject = v) }
            }
            if (isAdv) {
                StepperTile("Multi MCQ / subj", cfg.customMultiPerSubject, 0..40, 1) { v ->
                    onChange { it.copy(customMultiPerSubject = v) }
                }
            }
            StepperTile("Numerical / subj", cfg.customNumericalPerSubject, 0..40, 1) { v ->
                onChange { it.copy(customNumericalPerSubject = v) }
            }
            if (isAdv) {
                StepperTile("Match List / subj", cfg.customMatchPerSubject, 0..30, 1) { v ->
                    onChange { it.copy(customMatchPerSubject = v) }
                }
            }
            StepperTile("Duration (min)", cfg.customDurationMinutes, 10..240, 5) { v ->
                onChange { it.copy(customDurationMinutes = v) }
            }
        }
    }
}

@Composable
private fun StepperTile(label: String, value: Int, range: IntRange, step: Int, onChange: (Int) -> Unit) {
    val es = examSideColors()
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(es.surfaceMuted)
            .border(1.dp, es.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, color = es.inkMuted, fontSize = 12.sp)
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(es.surface)
                .border(1.dp, es.borderStrong, CircleShape)
                .clickable(enabled = value > range.first) { onChange((value - step).coerceIn(range)) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(XnotesIcons.minus, null, tint = es.ink.copy(alpha = if (value > range.first) 1f else 0.35f), modifier = Modifier.size(14.dp))
        }
        Text(
            value.toString(),
            color = es.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = 24.dp),
            textAlign = TextAlign.Center,
        )
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(es.surface)
                .border(1.dp, es.borderStrong, CircleShape)
                .clickable(enabled = value < range.last) { onChange((value + step).coerceIn(range)) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(XnotesIcons.plus, null, tint = es.ink.copy(alpha = if (value < range.last) 1f else 0.35f), modifier = Modifier.size(14.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChapterPickerCard(session: MockExamSession, twoColumns: Boolean, accent: Color) {
    val es = examSideColors()
    val cfg = session.config
    var activeSubject by remember(cfg.exam) { mutableStateOf(JeeSubject.PHYSICS) }
    var query by remember(cfg.exam) { mutableStateOf("") }
    var showDeleted by remember(cfg.exam) { mutableStateOf(false) }

    val allForExam = remember(cfg.exam) { MockSyllabus.chaptersFor(cfg.exam) }
    val forSubject = remember(allForExam, activeSubject) { allForExam.filter { it.subject == activeSubject } }
    val filtered = remember(forSubject, query, showDeleted) {
        val q = query.trim().lowercase(Locale.US)
        forSubject.filter { ch ->
            (showDeleted || ch.status != SyllabusStatus.OUT_OF_SYLLABUS) &&
                (q.isEmpty() || ch.title.lowercase(Locale.US).contains(q) || ch.unit.lowercase(Locale.US).contains(q))
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.unit } }
    val totalSelected = cfg.selectedChapterKeys.size

    EsCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.mock_chapters_heading),
                color = es.ink,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
            )
            if (totalSelected > 0) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(es.brandBlueSoft)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    Text(
                        "$totalSelected selected",
                        color = es.brandBlue,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // Subject dot pills (ExamSIDE style).
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (s in JeeSubject.entries) {
                val cnt = allForExam.count { it.subject == s && it.key in cfg.selectedChapterKeys }
                EsDotPill(
                    label = s.label,
                    dotColor = subjectDotColor(s),
                    selected = activeSubject == s,
                    count = if (cnt > 0) "$cnt" else null,
                ) { activeSubject = s }
            }
        }
        Spacer(Modifier.height(10.dp))

        // Crisp search box.
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(es.surfaceMuted)
                .border(1.dp, es.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(XnotesIcons.search, null, tint = es.inkSubtle, modifier = Modifier.size(16.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(stringResource(R.string.mock_search_chapters), color = es.inkSubtle, fontSize = 13.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = es.ink, fontSize = 13.sp),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    XnotesIcons.close,
                    stringResource(R.string.mock_clear),
                    tint = es.inkSubtle,
                    modifier = Modifier.size(16.dp).clickable { query = "" },
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        // Quick selection pills.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChipPill(stringResource(R.string.mock_select_all), false, accent) {
                val keys = filtered.filter { it.status != SyllabusStatus.OUT_OF_SYLLABUS }.map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys + keys) }
            }
            FilterChipPill(stringResource(R.string.mock_clear_subject), false, accent) {
                val keys = forSubject.map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys - keys) }
            }
            FilterChipPill(stringResource(R.string.mock_high_weightage), false, accent) {
                val keys = forSubject.filter { it.status != SyllabusStatus.OUT_OF_SYLLABUS && it.weight2026 >= 4.0 }
                    .ifEmpty { forSubject.sortedByDescending { it.weight2026 }.take(8) }
                    .map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys + keys) }
            }
            FilterChipPill("Class 11", false, accent) {
                val keys = forSubject.filter { it.classLevel == 11 && it.status != SyllabusStatus.OUT_OF_SYLLABUS }.map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys + keys) }
            }
            FilterChipPill("Class 12", false, accent) {
                val keys = forSubject.filter { it.classLevel == 12 && it.status != SyllabusStatus.OUT_OF_SYLLABUS }.map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys + keys) }
            }
            if (cfg.exam == JeeExam.MAIN && forSubject.any { it.status == SyllabusStatus.OUT_OF_SYLLABUS }) {
                FilterChipPill(stringResource(R.string.mock_show_deleted), showDeleted, NtaAmber) {
                    showDeleted = !showDeleted
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // Unit-grouped ExamSIDE-style 2-column chapter cards.
        val cols = if (twoColumns) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((unit, list) in grouped) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val unitKeys = list.filter { it.status != SyllabusStatus.OUT_OF_SYLLABUS }.map { it.key }.toSet()
                    val allUnitChecked = unitKeys.isNotEmpty() && unitKeys.all { it in cfg.selectedChapterKeys }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            unit,
                            color = es.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (allUnitChecked) "Clear unit" else "Select all (${list.size})",
                            color = es.brandBlue,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    session.updateConfig { cur ->
                                        val next = if (allUnitChecked) cur.selectedChapterKeys - unitKeys
                                        else cur.selectedChapterKeys + unitKeys
                                        cur.copy(selectedChapterKeys = next)
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    for (row in list.chunked(cols)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (ch in row) {
                                val checked = ch.key in cfg.selectedChapterKeys
                                val shape = RoundedCornerShape(10.dp)
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .clip(shape)
                                        .background(if (checked) es.surfaceMuted else es.surface)
                                        .border(if (checked) 1.5.dp else 1.dp, if (checked) es.primary else es.border, shape)
                                        .clickable(role = Role.Checkbox) {
                                            session.updateConfig { cur ->
                                                val next = if (checked) cur.selectedChapterKeys - ch.key else cur.selectedChapterKeys + ch.key
                                                cur.copy(selectedChapterKeys = next)
                                            }
                                        }
                                        .padding(horizontal = 11.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                ch.title,
                                                color = if (ch.status == SyllabusStatus.OUT_OF_SYLLABUS) es.inkSubtle else es.ink,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            when (ch.status) {
                                                SyllabusStatus.REDUCED -> MiniTag("Reduced", NtaAmber)
                                                SyllabusStatus.OUT_OF_SYLLABUS -> MiniTag("Deleted", NtaRed)
                                                SyllabusStatus.ACTIVE -> Unit
                                            }
                                        }
                                        val meta = if (ch.count2026 > 0 || ch.weight2026 > 0f) {
                                            "2026 · ${ch.count2026} Q · ${String.format(Locale.US, "%.1f%%", ch.weight2026)} weightage · Cl.${ch.classLevel}"
                                        } else {
                                            "Class ${ch.classLevel}"
                                        }
                                        Text(meta, color = es.inkSubtle, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Box(
                                        Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(if (checked) es.primary else Color.Transparent)
                                            .border(1.5.dp, if (checked) es.primary else es.borderStrong, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (checked) Icon(XnotesIcons.check, null, tint = es.onPrimary, modifier = Modifier.size(11.dp))
                                    }
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            if (grouped.isEmpty()) {
                Text(
                    stringResource(R.string.mock_no_chapters_match),
                    color = es.inkSubtle,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PastPaperPickerCard(session: MockExamSession, accent: Color) {
    val es = examSideColors()
    val exam = session.config.exam
    val allPapers = session.papersFor(exam)
    val years = remember(allPapers) { allPapers.mapNotNull { it.year.takeIf { y -> y > 0 } }.distinct().sortedDescending() }
    var yearFilter by remember(exam) { mutableStateOf<Int?>(null) }
    val visible = remember(allPapers, yearFilter) {
        if (yearFilter == null) allPapers else allPapers.filter { it.year == yearFilter }
    }

    SectionCard(stringResource(R.string.mock_papers_heading, exam.label)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.mock_papers_subtitle),
                color = es.inkSubtle,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            if (session.loadingPapers) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = es.primary)
            } else {
                FilterChipPill(stringResource(R.string.mock_refresh_list), false, accent) {
                    session.refreshPastPapers(exam, force = true)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EsDotPill("All", es.brandBlue, yearFilter == null, "${allPapers.size}") { yearFilter = null }
            for (y in years.take(15)) {
                EsDotPill(y.toString(), if (exam == JeeExam.MAIN) es.mainAccent else es.advAccent, yearFilter == y) {
                    yearFilter = y
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            for (paper in visible) {
                val shape = RoundedCornerShape(10.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(es.surfaceMuted)
                        .border(1.dp, es.border, shape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            paper.title,
                            color = es.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            paper.dateLabel.takeIf { it.isNotBlank() },
                            paper.year.takeIf { it > 0 && paper.dateLabel.isBlank() }?.toString(),
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(meta, color = es.inkSubtle, fontSize = 11.5.sp)
                        }
                    }
                    PillButton(
                        label = stringResource(R.string.mock_start_paper),
                        filled = true,
                        color = es.primary,
                        contentColor = es.onPrimary,
                        enabled = session.buildProgress == null,
                    ) { session.startBuild(overridePaper = paper) }
                }
            }
        }
    }
}

@Composable
private fun MockHistoryTab(
    history: List<MockAttempt>,
    accent: Color,
    onOpen: (MockAttempt) -> Unit,
    onRetake: (MockAttempt) -> Unit,
    onDelete: (MockAttempt) -> Unit,
    onDrillSubject: (JeeExam, JeeSubject, Set<String>) -> Unit,
    onDrillTopPriority: (StudyPriorityPlan) -> Unit,
    onStartNew: () -> Unit,
) {
    val es = examSideColors()
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault()) }

    if (history.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(XnotesIcons.clipboardCheck, null, tint = es.inkSubtle.copy(alpha = 0.55f), modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.mock_history_empty_title), color = es.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.mock_history_empty_body), color = es.inkMuted, fontSize = 12.5.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            PillButton(stringResource(R.string.mock_create_first), filled = true, color = es.primary, contentColor = es.onPrimary, onClick = onStartNew)
        }
        return
    }

    var examFilter by remember { mutableStateOf<JeeExam?>(null) }
    val hasBothExams = remember(history) { history.map { it.exam }.distinct().size > 1 }
    val visible = remember(history, examFilter) {
        if (examFilter == null) history else history.filter { it.exam == examFilter }
    }
    val reports = remember(visible) { visible.map { it to MockExamEngine.evaluate(it) } }
    val avgPct = if (reports.isEmpty()) 0.0 else reports.map { it.second.scorePct }.average()
    val bestPct = reports.maxOfOrNull { it.second.scorePct } ?: 0.0
    val totalSolved = reports.sumOf { it.second.attempted }

    val activeExam = examFilter ?: visible.firstOrNull()?.exam ?: JeeExam.MAIN
    val priorityPlan = remember(activeExam, history) {
        MockExamAnalytics.computeLatestPriorityPlan(activeExam, history)
    }
    val latestAnalytics = remember(activeExam, history) {
        val latest = history.filter { it.exam == activeExam }.maxByOrNull { it.submittedAtMs ?: it.createdAtMs }
        latest?.let { MockExamAnalytics.analyze(it, history) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.fillMaxWidth().widthIn(max = 920.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (hasBothExams) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EsDotPill(stringResource(R.string.mock_all_subjects), es.brandBlue, examFilter == null, "${history.size}") { examFilter = null }
                    for (ex in JeeExam.entries) {
                        val c = history.count { it.exam == ex }
                        EsDotPill(ex.label, if (ex == JeeExam.MAIN) es.mainAccent else es.advAccent, examFilter == ex, "$c") { examFilter = ex }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("Tests", visible.size.toString(), accent, Modifier.weight(1f))
                StatBox("Avg", String.format(Locale.US, "%.1f%%", avgPct), NtaGreen, Modifier.weight(1f))
                StatBox("Best", String.format(Locale.US, "%.1f%%", bestPct), NtaPurple, Modifier.weight(1f))
                StatBox("Attempted", totalSolved.toString(), NtaAmber, Modifier.weight(1f))
            }
            if (priorityPlan != null) {
                PriorityPlanBanner(
                    plan = priorityPlan,
                    accent = accent,
                    onDrillTopPriority = { onDrillTopPriority(priorityPlan) },
                    onDrillSubject = { subj, keys -> onDrillSubject(priorityPlan.exam, subj, keys) },
                )
            }
            if (latestAnalytics != null && latestAnalytics.comparison.trend.size >= 2) {
                SectionCard(stringResource(R.string.mock_history_trend_title, activeExam.label)) {
                    ScoreTrendChart(points = latestAnalytics.comparison.trend, accent = accent)
                }
            }
            for ((att, rep) in reports) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(es.surface)
                        .border(1.dp, es.border, RoundedCornerShape(12.dp))
                        .clickable { onOpen(att) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        Modifier
                            .widthIn(min = 68.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(es.brandBlueSoft)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "${rep.totalMarks}/${rep.maxMarks}",
                            color = es.brandBlue,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            String.format(Locale.US, "%.0f%%", rep.scorePct),
                            color = es.inkMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            att.title,
                            color = es.ink,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val whenStr = dateFmt.format(Date(att.submittedAtMs ?: att.createdAtMs))
                        val accStr = rep.accuracyPct?.let { String.format(Locale.US, " · %.0f%% acc", it) } ?: ""
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MiniTag(att.difficulty.shortLabel, difficultyColor(att.difficulty, es))
                            Text(
                                "${rep.correct}✓ ${rep.wrong}✗$accStr · $whenStr",
                                color = es.inkSubtle,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    ExplorerIcon(XnotesIcons.rotateRight, stringResource(R.string.mock_retake)) { onRetake(att) }
                    ExplorerIcon(XnotesIcons.trash, stringResource(R.string.mock_delete)) { onDelete(att) }
                }
            }
        }
    }
}

@Composable
private fun MockInstructionsScreen(
    attempt: MockAttempt,
    onBack: () -> Unit,
    onStart: () -> Unit,
) {
    val es = examSideColors()
    val accent = es.brandBlue
    val reportPreview = remember(attempt.questions) { MockExamEngine.evaluate(attempt) }
    val hasPartial = remember(attempt.questions) { attempt.questions.any { it.marking.hasPartial } }
    val sectionSummary = remember(attempt.questions) {
        val firstSubj = attempt.subjects.firstOrNull() ?: JeeSubject.PHYSICS
        attempt.questions
            .filter { it.subject == firstSubj }
            .groupBy { it.sectionIndex }
            .toSortedMap()
            .values
            .map { list ->
                val f = list.first()
                Triple(f.sectionCode, f.sectionTitle, list.size to f)
            }
    }

    Column(Modifier.fillMaxSize().background(es.canvas)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .background(es.surface)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExplorerIcon(XnotesIcons.prev, stringResource(R.string.back), onClick = onBack)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.mock_instructions_title), color = es.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(attempt.title, color = es.inkSubtle, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MiniTag(attempt.difficulty.label, difficultyColor(attempt.difficulty, es))
            MiniTag(attempt.exam.label, accent)
        }
        HorizontalDivider(color = es.border)

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.fillMaxWidth().widthIn(max = 780.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBox("Questions", attempt.questions.size.toString(), accent, Modifier.weight(1f))
                    StatBox("Max Marks", reportPreview.maxMarks.toString(), NtaGreen, Modifier.weight(1f))
                    StatBox("Duration", "${attempt.durationSeconds / 60} min", NtaPurple, Modifier.weight(1f))
                    StatBox("Difficulty", attempt.difficulty.shortLabel, difficultyColor(attempt.difficulty, es), Modifier.weight(1f))
                }

                if (attempt.warnings.isNotEmpty()) {
                    EsCard(radius = 12.dp, padding = 12.dp, borderColor = NtaAmber.copy(alpha = 0.5f)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (w in attempt.warnings) {
                                Text("• $w", color = es.inkMuted, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                        }
                    }
                }

                SectionCard(stringResource(R.string.mock_marking_scheme_heading)) {
                    for ((code, title, pair) in sectionSummary) {
                        val (cnt, sample) = pair
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("$code — $title", color = es.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                val sub = if (sample.maxAttemptInSection < cnt) "$cnt Q shown (attempt any ${sample.maxAttemptInSection}) per subject"
                                else "$cnt Q per subject"
                                Text(sub, color = es.inkSubtle, fontSize = 11.5.sp)
                            }
                            Text(
                                sample.marking.compactSummary(),
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        HorizontalDivider(color = es.border.copy(alpha = 0.6f))
                    }
                    if (hasPartial) {
                        val multiPenalty = attempt.questions.firstOrNull { it.marking.hasPartial }?.marking?.wrongDisplay() ?: "−1"
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.mock_partial_marking_rules, multiPenalty),
                            color = es.inkSubtle,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }

                SectionCard(stringResource(R.string.mock_palette_legend_heading)) {
                    PaletteLegendRows(counts = null, verbose = true)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.mock_instructions_footer_note),
                        color = es.inkSubtle,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }

        HorizontalDivider(color = es.border)
        Row(
            Modifier
                .fillMaxWidth()
                .background(es.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        ) {
            PillButton(stringResource(R.string.back), filled = false, color = es.inkMuted, onClick = onBack)
            PillButton(stringResource(R.string.mock_begin_exam), filled = true, color = NtaGreen, onClick = onStart)
        }
    }
}

// --- Shared lightweight UI atoms (styled with ExamSIDE palette) ---

@Composable
internal fun SectionCard(title: String, content: @Composable () -> Unit) {
    val es = examSideColors()
    EsCard {
        Text(
            title,
            color = es.ink,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
internal fun StatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val es = examSideColors()
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(es.surface)
            .border(1.dp, es.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = color, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(1.dp))
        Text(label, color = es.inkSubtle, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
internal fun <T> SegmentedRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    accent: Color,
) {
    val es = examSideColors()
    Row(
        Modifier
            .clip(CircleShape)
            .background(es.surfaceMuted)
            .border(1.dp, es.border, CircleShape)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((value, label) in options) {
            val active = value == selected
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (active) es.primary else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (active) es.onPrimary else es.inkMuted,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun FilterChipPill(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val es = examSideColors()
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) es.primary else es.surface)
            .border(1.dp, if (selected) es.primary else es.borderStrong, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) es.onPrimary else es.ink,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
internal fun PillButton(
    label: String,
    filled: Boolean,
    color: Color,
    enabled: Boolean = true,
    contentColor: Color? = null,
    onClick: () -> Unit,
) {
    val bg = if (filled) color else Color.Transparent
    val border = if (filled) color else color.copy(alpha = 0.5f)
    val fg = contentColor ?: if (filled) Color.White else color
    Box(
        Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) bg else bg.copy(alpha = 0.45f))
            .border(1.dp, if (enabled) border else border.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (enabled) fg else fg.copy(alpha = 0.65f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun MiniTag(label: String, color: Color) {
    Text(
        label,
        color = color,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.13f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        maxLines = 1,
    )
}

@Composable
private fun OptionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    trailingLabel: String? = null,
    onTrailing: (() -> Unit)? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val es = examSideColors()
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = es.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = es.inkSubtle, fontSize = 11.5.sp)
        }
        if (trailingLabel != null && onTrailing != null) {
            Text(
                trailingLabel,
                color = es.brandBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onTrailing).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
