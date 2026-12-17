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
import androidx.compose.material3.Checkbox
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
import com.xnotes.ui.theme.toComposeColor
import androidx.compose.ui.res.stringResource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HubTab { BUILDER, HISTORY }

internal fun mockAccent(isDark: Boolean): Color =
    if (isDark) Color(0xFF60A5FA) else Color(0xFF1565C0)

internal val NtaGreen = Color(0xFF2E7D32)
internal val NtaRed = Color(0xFFD84315)
internal val NtaPurple = Color(0xFF6A1B9A)
internal val NtaPurpleDot = Color(0xFF00E676)
internal val NtaAmber = Color(0xFFEF6C00)

/**
 * Built-in JEE Main & JEE Advanced CBT Mock Tests pane powered by live PYQs from ExamSIDE.com.
 * Used full-screen from the Home sidebar ([compactPane] = false) and docked beside an open note
 * ([compactPane] = true) as a split-screen rough-work setup.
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
    val deskArgb = palette.desk.toComposeColor().toArgb()
    LaunchedEffect(palette.isDark, deskArgb) {
        session.syncTheme(palette.isDark, deskArgb)
    }
    SideEffect {
        session.onMessage = onMessage
    }

    val frameShape = MaterialTheme.shapes.large
    val containerMod = if (compactPane) {
        modifier.fillMaxSize().background(palette.desk.toComposeColor())
    } else {
        modifier
            .fillMaxSize()
            .clip(frameShape)
            .background(palette.desk.toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), frameShape)
    }

    Box(containerMod) {
        val attempt = session.currentAttempt
        when {
            attempt == null -> MockHubScreen(
                session = session,
                compactPane = compactPane,
                sidebarOpen = sidebarOpen,
                onShowSidebar = onShowSidebar,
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
    onSwapSides: (() -> Unit)?,
    onExpand: (() -> Unit)?,
    onClose: (() -> Unit)?,
) {
    val palette = LocalPalette.current
    val headerBg = (if (compactPane) palette.panel else palette.menuBg).toComposeColor()
    val accent = mockAccent(palette.isDark)
    var tab by remember { mutableStateOf(HubTab.BUILDER) }
    val cfg = session.config

    LaunchedEffect(cfg.mode, cfg.exam) {
        if (cfg.mode == MockSourceMode.PAST_PAPER) {
            session.refreshPastPapers(cfg.exam)
        }
    }

    Column(Modifier.fillMaxSize()) {
        // --- Top header ---
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .background(headerBg)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!compactPane && !sidebarOpen && onShowSidebar != null) {
                Tooltip(stringResource(R.string.show_sidebar)) {
                    IconButton(onClick = onShowSidebar) {
                        Icon(XnotesIcons.menu, stringResource(R.string.show_sidebar), tint = palette.text.toComposeColor(), modifier = Modifier.size(22.dp))
                    }
                }
            }
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(XnotesIcons.clipboardCheck, null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.mock_tests),
                    color = palette.text.toComposeColor(),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compactPane) {
                    Text(
                        stringResource(R.string.mock_source_subtitle),
                        color = palette.textDim.toComposeColor(),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // New / History toggle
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
        HorizontalDivider(color = palette.border.toComposeColor(), thickness = 1.dp)

        if (tab == HubTab.HISTORY) {
            MockHistoryContent(
                history = session.history,
                onOpen = { session.openHistoryAttempt(it) },
                onRetake = { session.retakeAttempt(it) },
                onDelete = { session.deleteHistoryAttempt(it.attemptId) },
                onDrillSubject = { exam, subj, keys ->
                    session.focusSubjectPriority(exam, subj, keys)
                    tab = HubTab.BUILDER
                },
                onDrillTopPriority = { plan ->
                    val top = plan.subjects.firstOrNull()
                    if (plan.recommendedChapterKeys.isNotEmpty()) {
                        session.focusWeakChapters(plan.exam, plan.recommendedChapterKeys)
                    } else if (top != null) {
                        session.focusSubjectPriority(plan.exam, top.subject, top.weakChapterKeys)
                    }
                    tab = HubTab.BUILDER
                },
                onStartNew = { tab = HubTab.BUILDER },
            )
        } else {
            MockBuilderContent(session = session, compactPane = compactPane, accent = accent)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MockBuilderContent(
    session: MockExamSession,
    compactPane: Boolean,
    accent: Color,
) {
    val palette = LocalPalette.current
    val cfg = session.config
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val panelCol = palette.panel.toComposeColor()
    val borderCol = palette.border.toComposeColor()

    val sections = remember(cfg) { MockExamEngine.resolveSections(cfg) }
    val targetChapters = remember(cfg) { MockExamEngine.resolveTargetChapters(cfg) }
    val activeSubjectCount = remember(targetChapters, cfg.mode) {
        if (cfg.mode == MockSourceMode.FULL_SYLLABUS) 3
        else JeeSubject.entries.count { s -> targetChapters.any { it.subject == s } }
    }
    val estQuestions = sections.sumOf { it.count } * activeSubjectCount
    val estMaxAttempt = sections.sumOf { it.maxAttempt } * activeSubjectCount
    val estMarks = sections.sumOf { it.maxMarks } * activeSubjectCount
    val estDuration = when {
        cfg.useCustomCounts -> cfg.customDurationMinutes
        cfg.mode == MockSourceMode.FULL_SYLLABUS -> cfg.pattern.durationMinutes
        else -> MockExamEngine.recommendedDurationMinutes(cfg.exam, estQuestions)
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (compactPane) 12.dp else 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.fillMaxWidth().widthIn(max = 980.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // --- Resume unfinished test banner ---
                session.resumableAttempt?.let { saved ->
                    val answered = saved.questions.count { it.isAnswered }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NtaAmber.copy(alpha = if (palette.isDark) 0.16f else 0.10f))
                            .border(1.dp, NtaAmber.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(XnotesIcons.clock, null, tint = NtaAmber, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.mock_resume_title, saved.title),
                                color = textCol,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${answered}/${saved.questions.size} answered · ${MockExamEngine.formatClock(saved.remainingSeconds)} left",
                                color = dimCol,
                                fontSize = 12.sp,
                            )
                        }
                        PillButton(stringResource(R.string.mock_resume), filled = true, color = NtaAmber) {
                            session.resumeExam()
                        }
                        ExplorerIcon(XnotesIcons.trash, stringResource(R.string.mock_discard)) {
                            session.discardResumable()
                        }
                    }
                }

                // --- Adaptive subject-priority focus strip (appears once ≥1 mock for this exam exists) ---
                val priorityPlan = remember(cfg.exam, session.history) {
                    MockExamAnalytics.computeLatestPriorityPlan(cfg.exam, session.history)
                }
                if (priorityPlan != null) {
                    PriorityPlanBanner(
                        plan = priorityPlan,
                        accent = accent,
                        onDrillTopPriority = {
                            val top = priorityPlan.subjects.firstOrNull()
                            if (priorityPlan.recommendedChapterKeys.isNotEmpty()) {
                                session.focusWeakChapters(priorityPlan.exam, priorityPlan.recommendedChapterKeys)
                            } else if (top != null) {
                                session.focusSubjectPriority(priorityPlan.exam, top.subject, top.weakChapterKeys)
                            }
                        },
                        onDrillSubject = { subj, keys ->
                            session.focusSubjectPriority(priorityPlan.exam, subj, keys)
                        },
                    )
                }

                // --- Exam toggle (JEE Main / JEE Advanced) ---
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val narrow = maxWidth < 520.dp
                    if (narrow) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExamToggleRow(cfg.exam, accent) { session.selectExam(it) }
                            ModeToggleRow(cfg.mode, accent) { m -> session.updateConfig { it.copy(mode = m) } }
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExamToggleRow(cfg.exam, accent) { session.selectExam(it) }
                            Spacer(Modifier.weight(1f))
                            ModeToggleRow(cfg.mode, accent) { m -> session.updateConfig { it.copy(mode = m) } }
                        }
                    }
                }

                if (cfg.mode == MockSourceMode.PAST_PAPER) {
                    PastPaperPicker(session = session, accent = accent)
                } else {
                    // --- Exam Pattern selection ---
                    SectionCard(stringResource(R.string.mock_pattern_heading)) {
                        val patterns = remember(cfg.exam) { ExamPatterns.forExam(cfg.exam) }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (p in patterns) {
                                val sel = cfg.pattern.id == p.id
                                Column(
                                    Modifier
                                        .widthIn(min = 185.dp, max = 280.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (sel) accent.copy(alpha = 0.14f) else panelCol)
                                        .border(if (sel) 1.5.dp else 1.dp, if (sel) accent else borderCol, RoundedCornerShape(12.dp))
                                        .clickable(role = Role.RadioButton) {
                                            session.updateConfig { it.copy(pattern = p) }
                                        }
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(p.title, color = textCol, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        if (sel) Icon(XnotesIcons.check, null, tint = accent, modifier = Modifier.size(16.dp))
                                    }
                                    Text(p.subtitle, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(p.note, color = dimCol, fontSize = 11.sp, lineHeight = 14.5.sp)
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        // Per-subject section breakdown summary pills
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (s in sections) {
                                val countLabel = if (s.isOptional) "${s.maxAttempt}/${s.count}" else "${s.count}"
                                Text(
                                    "${s.code}: $countLabel ${s.kind.shortLabel} (${s.marking.compactSummary()})",
                                    color = textCol,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.menuBg.toComposeColor())
                                        .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.mock_custom_counts_toggle), color = textCol, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(stringResource(R.string.mock_custom_counts_hint), color = dimCol, fontSize = 11.5.sp)
                            }
                            Switch(
                                checked = cfg.useCustomCounts,
                                onCheckedChange = { on ->
                                    session.updateConfig { cur ->
                                        val s = if (cur.exam == JeeExam.MAIN) 10 else 4
                                        val mu = if (cur.exam == JeeExam.MAIN) 0 else 4
                                        val n = if (cur.exam == JeeExam.MAIN) 5 else 4
                                        val subjCnt = activeSubjectCount.coerceAtLeast(1)
                                        cur.copy(
                                            useCustomCounts = on,
                                            customSinglePerSubject = s,
                                            customMultiPerSubject = mu,
                                            customNumericalPerSubject = n,
                                            customMatchPerSubject = 0,
                                            customDurationMinutes = MockExamEngine.recommendedDurationMinutes(cur.exam, (s + mu + n) * subjCnt),
                                        )
                                    }
                                },
                            )
                        }

                        if (cfg.useCustomCounts) {
                            Spacer(Modifier.height(8.dp))
                            CustomCountsEditor(
                                cfg = cfg,
                                activeSubjects = activeSubjectCount.coerceAtLeast(1),
                                accent = accent,
                                onChange = { session.updateConfig(it) },
                            )
                        }
                    }

                    // --- Custom Chapter Picker ---
                    if (cfg.mode == MockSourceMode.CUSTOM_CHAPTERS) {
                        ChapterPickerCard(session = session, accent = accent)
                    }

                    // --- PYQ Quality & Exam Rules ---
                    SectionCard(stringResource(R.string.mock_options_heading)) {
                        Text(stringResource(R.string.mock_year_range), color = dimCol, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (yf in YearFilter.entries) {
                                FilterChipPill(yf.label, cfg.yearFilter == yf, accent) {
                                    session.updateConfig { it.copy(yearFilter = yf) }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.mock_sampling_label), color = dimCol, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChipPill(stringResource(R.string.mock_sampling_weighted), cfg.samplingMode == SamplingMode.WEIGHTED, accent) {
                                session.updateConfig { it.copy(samplingMode = SamplingMode.WEIGHTED) }
                            }
                            FilterChipPill(stringResource(R.string.mock_sampling_balanced), cfg.samplingMode == SamplingMode.BALANCED, accent) {
                                session.updateConfig { it.copy(samplingMode = SamplingMode.BALANCED) }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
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
                        if (cfg.exam == JeeExam.MAIN && cfg.mode == MockSourceMode.FULL_SYLLABUS) {
                            OptionSwitchRow(
                                title = stringResource(R.string.mock_include_deleted),
                                subtitle = stringResource(R.string.mock_include_deleted_hint),
                                checked = cfg.includeOutOfSyllabus,
                                onCheckedChange = { on -> session.updateConfig { it.copy(includeOutOfSyllabus = on) } },
                            )
                        }
                    }
                }

                // Error banner
                session.buildError?.let { err ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NtaRed.copy(alpha = 0.12f))
                            .border(1.dp, NtaRed.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(XnotesIcons.info, null, tint = NtaRed, modifier = Modifier.size(18.dp))
                        Text(err, color = textCol, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                    }
                }

                // Attribution note
                Text(
                    stringResource(R.string.mock_attribution_note),
                    color = dimCol.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
        }

        // --- Sticky Generate / Progress Footer ---
        val progress = session.buildProgress
        HorizontalDivider(color = borderCol, thickness = 1.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .background(palette.menuBg.toComposeColor())
                .padding(horizontal = if (compactPane) 12.dp else 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (progress != null) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.mock_building_progress, progress.label, progress.completed, progress.total),
                        color = textCol,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val frac = if (progress.total <= 0) 0f else (progress.completed.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                        color = accent,
                        trackColor = borderCol,
                    )
                }
                PillButton(stringResource(R.string.cancel), filled = false, color = dimCol) {
                    session.cancelBuild()
                }
            } else if (cfg.mode != MockSourceMode.PAST_PAPER) {
                val qLabel = if (estMaxAttempt < estQuestions) "$estQuestions Q (attempt $estMaxAttempt)" else "$estQuestions Q"
                Column(Modifier.weight(1f)) {
                    Text(
                        "$qLabel · $estMarks marks · $estDuration min",
                        color = textCol,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        when {
                            cfg.mode == MockSourceMode.FULL_SYLLABUS ->
                                "${targetChapters.size} chapters · ${cfg.pattern.title}"
                            targetChapters.isEmpty() -> stringResource(R.string.mock_select_at_least_one)
                            else -> "${targetChapters.size} chapters across $activeSubjectCount subject(s)"
                        },
                        color = dimCol,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val canStart = targetChapters.isNotEmpty() && estQuestions > 0
                PillButton(
                    label = stringResource(R.string.mock_generate_cta),
                    filled = true,
                    color = if (canStart) accent else dimCol.copy(alpha = 0.35f),
                    enabled = canStart,
                ) { session.startBuild() }
            } else {
                Text(
                    stringResource(R.string.mock_pick_paper_footer),
                    color = dimCol,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ExamToggleRow(selected: JeeExam, accent: Color, onSelect: (JeeExam) -> Unit) {
    SegmentedRow(
        options = listOf(JeeExam.MAIN to JeeExam.MAIN.label, JeeExam.ADVANCED to JeeExam.ADVANCED.label),
        selected = selected,
        onSelect = onSelect,
        accent = accent,
    )
}

@Composable
private fun ModeToggleRow(selected: MockSourceMode, accent: Color, onSelect: (MockSourceMode) -> Unit) {
    SegmentedRow(
        options = listOf(
            MockSourceMode.FULL_SYLLABUS to stringResource(R.string.mock_mode_full),
            MockSourceMode.CUSTOM_CHAPTERS to stringResource(R.string.mock_mode_chapters),
            MockSourceMode.PAST_PAPER to stringResource(R.string.mock_mode_papers),
        ),
        selected = selected,
        onSelect = onSelect,
        accent = accent,
    )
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
    val palette = LocalPalette.current
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.menuBg.toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, color = palette.textDim.toComposeColor(), fontSize = 11.5.sp)
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable(enabled = value > range.first) { onChange((value - step).coerceIn(range)) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(XnotesIcons.minus, null, tint = palette.text.toComposeColor().copy(alpha = if (value > range.first) 1f else 0.35f), modifier = Modifier.size(14.dp))
        }
        Text(
            value.toString(),
            color = palette.text.toComposeColor(),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.widthIn(min = 24.dp),
            textAlign = TextAlign.Center,
        )
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable(enabled = value < range.last) { onChange((value + step).coerceIn(range)) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(XnotesIcons.plus, null, tint = palette.text.toComposeColor().copy(alpha = if (value < range.last) 1f else 0.35f), modifier = Modifier.size(14.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChapterPickerCard(session: MockExamSession, accent: Color) {
    val palette = LocalPalette.current
    val cfg = session.config
    var activeSubject by remember(cfg.exam) { mutableStateOf(JeeSubject.PHYSICS) }
    var query by remember(cfg.exam) { mutableStateOf("") }
    var showDeleted by remember(cfg.exam) { mutableStateOf(false) }

    val allForSubject = remember(cfg.exam, activeSubject, showDeleted) {
        MockSyllabus.chaptersFor(cfg.exam, activeSubject, includeOutOfSyllabus = showDeleted)
    }
    val filtered = remember(allForSubject, query) {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) allForSubject
        else allForSubject.filter { q in it.title.lowercase(Locale.US) || q in it.unit.lowercase(Locale.US) }
    }
    val units = remember(filtered) { filtered.groupBy { it.unit } }
    val selected = cfg.selectedChapterKeys

    SectionCard(stringResource(R.string.mock_chapters_heading)) {
        // Subject tabs with selection counts
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (s in JeeSubject.entries) {
                val subjList = MockSyllabus.chaptersFor(cfg.exam, s, includeOutOfSyllabus = true)
                val cnt = subjList.count { it.key in selected }
                val label = if (cnt > 0) "${s.label} ($cnt)" else s.label
                FilterChipPill(label, activeSubject == s, accent) { activeSubject = s }
            }
        }

        Spacer(Modifier.height(10.dp))
        // Search box
        Row(
            Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.menuBg.toComposeColor())
                .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(XnotesIcons.search, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(16.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(stringResource(R.string.mock_search_chapters), color = palette.textDim.toComposeColor().copy(alpha = 0.7f), fontSize = 13.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = palette.text.toComposeColor(), fontSize = 13.sp),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    XnotesIcons.close,
                    stringResource(R.string.mock_clear),
                    tint = palette.textDim.toComposeColor(),
                    modifier = Modifier.size(16.dp).clickable { query = "" },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        // Quick selection pills
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChipPill(stringResource(R.string.mock_select_all), false, accent) {
                val keys = allForSubject.map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys + keys) }
            }
            FilterChipPill(stringResource(R.string.mock_clear_subject), false, accent) {
                val keys = MockSyllabus.chaptersFor(cfg.exam, activeSubject, true).map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys - keys) }
            }
            FilterChipPill(stringResource(R.string.mock_high_weightage), false, accent) {
                val threshold = if (cfg.exam == JeeExam.MAIN) 4.0 else 5.0
                val keys = allForSubject.filter { it.weight2026 >= threshold }.map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys + keys) }
            }
            FilterChipPill("Class 11", false, accent) {
                val keys = allForSubject.filter { it.classLevel == 11 }.map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys + keys) }
            }
            FilterChipPill("Class 12", false, accent) {
                val keys = allForSubject.filter { it.classLevel == 12 }.map { it.key }.toSet()
                session.updateConfig { it.copy(selectedChapterKeys = it.selectedChapterKeys + keys) }
            }
            if (cfg.exam == JeeExam.MAIN) {
                FilterChipPill(stringResource(R.string.mock_show_deleted), showDeleted, NtaAmber) {
                    showDeleted = !showDeleted
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        // Grouped chapter list (bounded inside parent scroll — never nested LazyColumn)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((unit, chapters) in units) {
                val unitKeys = chapters.map { it.key }.toSet()
                val allChecked = chapters.isNotEmpty() && unitKeys.all { it in selected }
                val checkedCount = chapters.count { it.key in selected }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.menuBg.toComposeColor())
                        .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(10.dp))
                        .padding(vertical = 4.dp),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                session.updateConfig { cur ->
                                    val next = if (allChecked) cur.selectedChapterKeys - unitKeys else cur.selectedChapterKeys + unitKeys
                                    cur.copy(selectedChapterKeys = next)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            unit.uppercase(Locale.US),
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "$checkedCount/${chapters.size}",
                            color = palette.textDim.toComposeColor(),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    HorizontalDivider(color = palette.border.toComposeColor().copy(alpha = 0.55f))
                    for (ch in chapters) {
                        val isChecked = ch.key in selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Checkbox) {
                                    session.updateConfig { cur ->
                                        val next = if (isChecked) cur.selectedChapterKeys - ch.key else cur.selectedChapterKeys + ch.key
                                        cur.copy(selectedChapterKeys = next)
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = null,
                                modifier = Modifier.size(36.dp),
                            )
                            Column(Modifier.weight(1f).padding(end = 6.dp)) {
                                Text(
                                    ch.title,
                                    color = if (ch.status == SyllabusStatus.OUT_OF_SYLLABUS) palette.textDim.toComposeColor()
                                    else palette.text.toComposeColor(),
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Cls ${ch.classLevel}", color = palette.textDim.toComposeColor(), fontSize = 10.5.sp)
                                    if (ch.status == SyllabusStatus.REDUCED) {
                                        MiniTag("Reduced", NtaAmber)
                                    } else if (ch.status == SyllabusStatus.OUT_OF_SYLLABUS) {
                                        MiniTag("Deleted", NtaRed)
                                    }
                                }
                            }
                            if (ch.weight2026 > 0.0) {
                                val hi = ch.weight2026 >= (if (cfg.exam == JeeExam.MAIN) 4.0 else 5.0)
                                MiniTag(
                                    String.format(Locale.US, "%.1f%%", ch.weight2026),
                                    if (hi) NtaGreen else palette.textDim.toComposeColor(),
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                }
            }
            if (units.isEmpty()) {
                Text(
                    stringResource(R.string.mock_no_chapters_match),
                    color = palette.textDim.toComposeColor(),
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PastPaperPicker(session: MockExamSession, accent: Color) {
    val palette = LocalPalette.current
    val exam = session.config.exam
    val allPapers = session.papersFor(exam)
    var yearFilter by remember(exam) { mutableStateOf<Int?>(null) }
    val years = remember(allPapers) { allPapers.mapNotNull { it.year.takeIf { y -> y > 0 } }.distinct().sortedDescending() }
    val shown = remember(allPapers, yearFilter) {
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
                color = palette.textDim.toComposeColor(),
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            if (session.loadingPapers) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = accent)
            } else {
                FilterChipPill(stringResource(R.string.mock_refresh_list), false, accent) {
                    session.refreshPastPapers(exam, force = true)
                }
            }
        }
        if (years.size > 1) {
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChipPill("All", yearFilter == null, accent) { yearFilter = null }
                for (y in years.take(12)) {
                    FilterChipPill(y.toString(), yearFilter == y, accent) { yearFilter = y }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (paper in shown) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.menuBg.toComposeColor())
                        .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(paper.title, color = palette.text.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        val meta = buildString {
                            if (paper.dateLabel.isNotEmpty()) append(paper.dateLabel)
                            else if (paper.year > 0) append(paper.year)
                            append(" · ")
                            append(if (exam == JeeExam.MAIN) "3 hrs · 300 marks" else "3 hrs · 180 marks")
                        }
                        Text(meta, color = palette.textDim.toComposeColor(), fontSize = 11.5.sp)
                    }
                    PillButton(
                        label = stringResource(R.string.mock_start_paper),
                        filled = true,
                        color = accent,
                        enabled = session.buildProgress == null,
                    ) { session.startBuild(overridePaper = paper) }
                }
            }
        }
    }
}

@Composable
private fun MockHistoryContent(
    history: List<MockAttempt>,
    onOpen: (MockAttempt) -> Unit,
    onRetake: (MockAttempt) -> Unit,
    onDelete: (MockAttempt) -> Unit,
    onDrillSubject: (JeeExam, JeeSubject, Set<String>) -> Unit,
    onDrillTopPriority: (StudyPriorityPlan) -> Unit,
    onStartNew: () -> Unit,
) {
    val palette = LocalPalette.current
    val accent = mockAccent(palette.isDark)
    val fmt = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()) }

    if (history.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(XnotesIcons.clipboardCheck, null, tint = palette.textDim.toComposeColor().copy(alpha = 0.5f), modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.mock_history_empty_title), color = palette.text.toComposeColor(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.mock_history_empty_body), color = palette.textDim.toComposeColor(), fontSize = 12.5.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            PillButton(stringResource(R.string.mock_create_first), filled = true, color = accent, onClick = onStartNew)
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
                    FilterChipPill(stringResource(R.string.mock_all_subjects), examFilter == null, accent) { examFilter = null }
                    for (ex in JeeExam.entries) {
                        FilterChipPill(ex.label, examFilter == ex, accent) { examFilter = ex }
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
                        .background(palette.panel.toComposeColor())
                        .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(12.dp))
                        .clickable { onOpen(att) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        Modifier
                            .widthIn(min = 66.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("${rep.totalMarks}/${rep.maxMarks}", color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(String.format(Locale.US, "%.0f%%", rep.scorePct), color = palette.textDim.toComposeColor(), fontSize = 11.sp)
                    }
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            MiniTag(att.exam.shortLabel, accent)
                            Text(
                                att.title,
                                color = palette.text.toComposeColor(),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        val acc = rep.accuracyPct?.let { String.format(Locale.US, " · %.0f%% acc", it) } ?: ""
                        val whenStr = fmt.format(Date(att.submittedAtMs ?: att.createdAtMs))
                        Text(
                            "${rep.correct}✓ ${rep.wrong}✗ ${rep.unattempted}–$acc · ${MockExamEngine.formatDurationShort(rep.totalSpentSeconds)} · $whenStr",
                            color = palette.textDim.toComposeColor(),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
    val palette = LocalPalette.current
    val accent = mockAccent(palette.isDark)
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()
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

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .background(palette.menuBg.toComposeColor())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExplorerIcon(XnotesIcons.prev, stringResource(R.string.back), onClick = onBack)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.mock_instructions_title), color = textCol, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(attempt.title, color = dimCol, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MiniTag(attempt.exam.label, accent)
        }
        HorizontalDivider(color = borderCol)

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
                    StatBox("Subjects", attempt.subjects.size.toString(), NtaAmber, Modifier.weight(1f))
                }

                if (attempt.warnings.isNotEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NtaAmber.copy(alpha = 0.12f))
                            .border(1.dp, NtaAmber.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (w in attempt.warnings) {
                            Text("• $w", color = textCol, fontSize = 12.sp)
                        }
                    }
                }

                SectionCard(stringResource(R.string.mock_marking_scheme_heading)) {
                    for ((code, title, pair) in sectionSummary) {
                        val (cnt, sample) = pair
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("$code — $title", color = textCol, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                val sub = if (sample.maxAttemptInSection < cnt) "$cnt Q shown (attempt any ${sample.maxAttemptInSection}) per subject"
                                else "$cnt Q per subject"
                                Text(sub, color = dimCol, fontSize = 11.5.sp)
                            }
                            Text(
                                sample.marking.compactSummary(),
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        HorizontalDivider(color = borderCol.copy(alpha = 0.45f))
                    }
                    if (hasPartial) {
                        val multiPenalty = attempt.questions.firstOrNull { it.marking.hasPartial }?.marking?.wrongDisplay() ?: "−1"
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.mock_partial_marking_rules, multiPenalty),
                            color = dimCol,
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
                        color = dimCol,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }

        HorizontalDivider(color = borderCol)
        Row(
            Modifier
                .fillMaxWidth()
                .background(palette.menuBg.toComposeColor())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        ) {
            PillButton(stringResource(R.string.back), filled = false, color = dimCol, onClick = onBack)
            PillButton(stringResource(R.string.mock_begin_exam), filled = true, color = NtaGreen, onClick = onStart)
        }
    }
}

// --- Shared lightweight UI atoms ---

@Composable
internal fun SectionCard(title: String, content: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.panel.toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Text(
            title,
            color = palette.text.toComposeColor(),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
internal fun StatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.panel.toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = palette.textDim.toComposeColor(), fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
internal fun <T> SegmentedRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    accent: Color,
) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .clip(CircleShape)
            .background(palette.panel.toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), CircleShape)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((value, label) in options) {
            val active = value == selected
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (active) accent else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (active) Color.White else palette.text.toComposeColor(),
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
    val palette = LocalPalette.current
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) accent.copy(alpha = 0.16f) else palette.menuBg.toComposeColor())
            .border(1.dp, if (selected) accent else palette.border.toComposeColor(), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) accent else palette.text.toComposeColor(),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
    onClick: () -> Unit,
) {
    val bg = if (filled) color else Color.Transparent
    val border = if (filled) color else color.copy(alpha = 0.55f)
    val fg = if (filled) Color.White else color
    Box(
        Modifier
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(if (enabled) bg else bg.copy(alpha = 0.5f))
            .border(1.dp, if (enabled) border else border.copy(alpha = 0.4f), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (enabled) fg else fg.copy(alpha = 0.6f), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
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
            .background(color.copy(alpha = 0.14f))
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
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = palette.textDim.toComposeColor(), fontSize = 11.5.sp)
        }
        if (trailingLabel != null && onTrailing != null) {
            Text(
                trailingLabel,
                color = mockAccent(palette.isDark),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onTrailing).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
