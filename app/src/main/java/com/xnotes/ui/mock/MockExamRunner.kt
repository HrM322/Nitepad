package com.xnotes.ui.mock

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.xnotes.R
import com.xnotes.ui.ExplorerIcon
import com.xnotes.ui.SheetDialog
import com.xnotes.ui.Tooltip
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import java.util.Locale

private val OPTION_LETTERS = listOf("A", "B", "C", "D")

/** Live NTA JEE Main / IIT JEE Advanced CBT exam screen. */
@Composable
internal fun MockRunnerScreen(
    session: MockExamSession,
    attempt: MockAttempt,
    compactPane: Boolean,
    mounted: Boolean,
    handleBack: Boolean,
    onOpenRoughSheet: (() -> Unit)?,
    onSwapSides: (() -> Unit)?,
    onExpand: (() -> Unit)?,
    onClose: (() -> Unit)?,
) {
    val palette = LocalPalette.current
    val accent = mockAccent(palette.isDark)
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()
    val headerBg = (if (compactPane) palette.panel else palette.menuBg).toComposeColor()

    var paletteDrawerOpen by remember { mutableStateOf(false) }
    var showSubmitDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val q = attempt.questions.getOrNull(attempt.currentIndex) ?: return
    val isPaused = attempt.phase == AttemptPhase.PAUSED

    LaunchedEffect(attempt.attemptId, attempt.currentIndex, mounted) {
        if (mounted && attempt.phase == AttemptPhase.RUNNING) {
            session.ensureQuestionLoaded(attempt, attempt.currentIndex, reveal = false)
        }
    }

    BackHandler(enabled = handleBack) {
        when {
            paletteDrawerOpen -> paletteDrawerOpen = false
            showSubmitDialog -> showSubmitDialog = false
            showInfoDialog -> showInfoDialog = false
            showExitDialog -> showExitDialog = false
            else -> showExitDialog = true
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val showPinnedPalette = maxWidth >= 820.dp && !compactPane
        val narrow = maxWidth < 460.dp

        Column(Modifier.fillMaxSize()) {
            // --- Top CBT status & timer bar ---
            val timerColor = when {
                attempt.remainingSeconds <= 300 -> NtaRed
                attempt.remainingSeconds <= 900 -> NtaAmber
                else -> accent
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(headerBg)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ExplorerIcon(XnotesIcons.prev, stringResource(R.string.mock_exit_exam)) {
                    showExitDialog = true
                }
                if (!narrow) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            attempt.title,
                            color = textCol,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            attempt.patternTitle,
                            color = dimCol,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                // Live countdown pill
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(timerColor.copy(alpha = 0.14f))
                        .border(1.dp, timerColor.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(XnotesIcons.clock, null, tint = timerColor, modifier = Modifier.size(14.dp))
                    Text(
                        MockExamEngine.formatClock(attempt.remainingSeconds),
                        color = timerColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                ExplorerIcon(
                    icon = if (isPaused) XnotesIcons.play else XnotesIcons.pause,
                    desc = stringResource(if (isPaused) R.string.mock_resume else R.string.mock_pause),
                ) {
                    if (isPaused) session.resumeExam() else session.pauseExam()
                }

                if (!compactPane && onOpenRoughSheet != null) {
                    Tooltip(stringResource(R.string.mock_rough_sheet_hint)) {
                        Row(
                            Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.12f))
                                .border(1.dp, accent.copy(alpha = 0.3f), CircleShape)
                                .clickable(role = Role.Button, onClick = onOpenRoughSheet)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(XnotesIcons.split, null, tint = accent, modifier = Modifier.size(14.dp))
                            if (!narrow) {
                                Text(stringResource(R.string.mock_rough_sheet), color = textCol, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                if (!narrow) {
                    ExplorerIcon(
                        XnotesIcons.contrast,
                        stringResource(R.string.mock_night_invert),
                        tint = if (session.nightInvert) accent else textCol,
                    ) { session.toggleNightInvert() }
                    ExplorerIcon(XnotesIcons.info, stringResource(R.string.mock_instructions_title)) {
                        showInfoDialog = true
                    }
                }

                if (!showPinnedPalette) {
                    val answered = attempt.questions.count { it.isAnswered }
                    Row(
                        Modifier
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(palette.panel.toComposeColor())
                            .border(1.dp, borderCol, CircleShape)
                            .clickable(role = Role.Button) { paletteDrawerOpen = true }
                            .padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(XnotesIcons.list, null, tint = textCol, modifier = Modifier.size(14.dp))
                        Text("$answered/${attempt.questions.size}", color = textCol, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (compactPane) {
                    if (onSwapSides != null) ExplorerIcon(XnotesIcons.swapSides, stringResource(R.string.examside_swap_sides), onClick = onSwapSides)
                    if (onExpand != null) ExplorerIcon(XnotesIcons.fullscreen, stringResource(R.string.examside_expand), onClick = onExpand)
                    if (onClose != null) ExplorerIcon(XnotesIcons.close, stringResource(R.string.mock_close_pane), onClick = onClose)
                } else {
                    PillButton(stringResource(R.string.mock_submit), filled = true, color = NtaGreen) {
                        showSubmitDialog = true
                    }
                }
            }
            HorizontalDivider(color = borderCol)

            // --- Subject & Section strip ---
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(palette.panel.toComposeColor())
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (subj in attempt.subjects) {
                    val subjQs = attempt.questions.filter { it.subject == subj }
                    val ans = subjQs.count { it.isAnswered }
                    val active = q.subject == subj
                    FilterChipPill(
                        label = "${if (narrow) subj.shortLabel else subj.label} $ans/${subjQs.size}",
                        selected = active,
                        accent = accent,
                    ) { session.jumpToSubject(subj) }
                }
                val sections = attempt.questions
                    .filter { it.subject == q.subject }
                    .distinctBy { it.sectionIndex }
                    .sortedBy { it.sectionIndex }
                if (sections.size > 1) {
                    Box(Modifier.width(1.dp).height(18.dp).background(borderCol))
                    for (sec in sections) {
                        val active = q.sectionIndex == sec.sectionIndex
                        val secQs = attempt.questions.filter { it.sectionKey == sec.sectionKey }
                        val capHint = if (sec.maxAttemptInSection < secQs.size) {
                            val used = attempt.answeredCountInSection(sec.sectionKey)
                            " ($used/${sec.maxAttemptInSection})"
                        } else ""
                        FilterChipPill(
                            label = "${sec.sectionCode} · ${sec.kind.shortLabel}$capHint",
                            selected = active,
                            accent = NtaPurple,
                        ) { session.jumpToSection(q.subject, sec.sectionIndex) }
                    }
                }
            }
            HorizontalDivider(color = borderCol.copy(alpha = 0.7f))

            // --- Body: Question Pane (+ optional pinned right Palette) ---
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    // Question metadata strip
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(palette.desk.toComposeColor())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Q ${q.number}",
                            color = textCol,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        MiniTag("${q.sectionCode} · ${q.kind.label}", accent)
                        Text(
                            q.marking.compactSummary(),
                            color = NtaGreen,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                        )
                        Spacer(Modifier.weight(1f))
                        if (!attempt.hideMetaDuringTest && q.chapterTitle.isNotBlank() && !narrow) {
                            Text(
                                q.chapterTitle + if (q.year > 0) " · ${q.year}" else "",
                                color = dimCol,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 220.dp),
                            )
                        }
                        Text(
                            MockExamEngine.formatClock(q.spentSeconds),
                            color = dimCol,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                        ExplorerIcon(XnotesIcons.rotateRight, stringResource(R.string.examside_retry)) {
                            session.reloadCurrentQuestion()
                        }
                    }
                    HorizontalDivider(color = borderCol.copy(alpha = 0.5f))

                    // Live spoiler-free ExamSIDE WebView
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        MockQuestionWebView(
                            session = session,
                            mounted = mounted && !isPaused,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isPaused) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(palette.desk.toComposeColor().copy(alpha = 0.98f))
                                    .clickable(enabled = false) {},
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(24.dp),
                                ) {
                                    Icon(XnotesIcons.pause, null, tint = accent, modifier = Modifier.size(40.dp))
                                    Text(stringResource(R.string.mock_paused_title), color = textCol, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Text(stringResource(R.string.mock_paused_body), color = dimCol, fontSize = 13.sp, textAlign = TextAlign.Center)
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        PillButton(stringResource(R.string.mock_save_exit), filled = false, color = dimCol) {
                                            session.saveAndPauseToHub()
                                        }
                                        PillButton(stringResource(R.string.mock_resume), filled = true, color = accent) {
                                            session.resumeExam()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = borderCol)
                    // Native NTA/IIT response input bar
                    ResponseInputBar(
                        question = q,
                        draft = session.draftResponse,
                        accent = accent,
                        onToggleOption = session::toggleOption,
                        onAppendNumeric = session::appendNumericChar,
                        onBackspaceNumeric = session::backspaceNumeric,
                        onClearNumeric = { session.setNumericText("") },
                    )
                    HorizontalDivider(color = borderCol)

                    // Bottom NTA action buttons
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(headerBg)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PillButton(if (narrow) "Prev" else stringResource(R.string.mock_prev), filled = false, color = dimCol) {
                            session.goPrevious()
                        }
                        PillButton(
                            label = if (narrow) "Clear" else stringResource(R.string.mock_clear_response),
                            filled = false,
                            color = NtaRed,
                            enabled = !session.draftResponse.isBlank || q.isAnswered,
                        ) { session.clearResponse() }
                        Spacer(Modifier.weight(1f))
                        PillButton(
                            label = if (narrow) "Mark" else stringResource(R.string.mock_mark_next),
                            filled = false,
                            color = NtaPurple,
                        ) { session.markForReviewAndNext() }
                        PillButton(
                            label = if (narrow) "Save ›" else stringResource(R.string.mock_save_next),
                            filled = true,
                            color = NtaGreen,
                        ) { session.saveAndNext() }
                    }
                }

                if (showPinnedPalette) {
                    VerticalDivider(color = borderCol)
                    QuestionPalettePanel(
                        attempt = attempt,
                        activeSubject = q.subject,
                        onJump = { session.jumpTo(it) },
                        onSubmit = { showSubmitDialog = true },
                        onClose = null,
                        modifier = Modifier.width(256.dp).fillMaxHeight(),
                    )
                }
            }
        }

        // Slide-over Palette drawer for phones & split-screen
        AnimatedVisibility(
            visible = !showPinnedPalette && paletteDrawerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable { paletteDrawerOpen = false }) {
                QuestionPalettePanel(
                    attempt = attempt,
                    activeSubject = q.subject,
                    onJump = { idx ->
                        paletteDrawerOpen = false
                        session.jumpTo(idx)
                    },
                    onSubmit = {
                        paletteDrawerOpen = false
                        showSubmitDialog = true
                    },
                    onClose = { paletteDrawerOpen = false },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .widthIn(max = 300.dp)
                        .fillMaxWidth(0.86f)
                        .fillMaxHeight()
                        .clickable(enabled = false) {},
                )
            }
        }
    }

    if (showSubmitDialog) {
        SubmitConfirmDialog(
            attempt = attempt,
            onDismiss = { showSubmitDialog = false },
            onConfirm = {
                showSubmitDialog = false
                session.submitExam(autoSubmitted = false)
            },
        )
    }

    if (showExitDialog) {
        SheetDialog(
            title = stringResource(R.string.mock_exit_dialog_title),
            onDismiss = { showExitDialog = false },
            text = stringResource(R.string.mock_exit_dialog_body),
            width = 360.dp,
            action = {
                PillButton(stringResource(R.string.mock_discard), filled = false, color = NtaRed) {
                    showExitDialog = false
                    session.discardResumable()
                }
                Spacer(Modifier.width(6.dp))
                PillButton(stringResource(R.string.mock_save_pause), filled = true, color = accent) {
                    showExitDialog = false
                    session.saveAndPauseToHub()
                }
            },
        )
    }

    if (showInfoDialog) {
        SheetDialog(
            title = stringResource(R.string.mock_marking_scheme_heading),
            onDismiss = { showInfoDialog = false },
            width = 400.dp,
            action = {
                PillButton(stringResource(R.string.mock_close), filled = true, color = accent) { showInfoDialog = false }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(attempt.patternTitle, color = textCol, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Current: ${q.sectionCode} · ${q.kind.label} (${q.marking.compactSummary()})",
                    color = accent,
                    fontSize = 12.5.sp,
                )
                if (attempt.questions.any { it.marking.hasPartial }) {
                    val pen = attempt.questions.first { it.marking.hasPartial }.marking.wrongDisplay()
                    Text(stringResource(R.string.mock_partial_marking_rules, pen), color = dimCol, fontSize = 12.sp, lineHeight = 16.sp)
                }
                HorizontalDivider(color = borderCol)
                PaletteLegendRows(counts = attempt.countByState(), verbose = false)
            }
        }
    }
}

@Composable
private fun ResponseInputBar(
    question: MockQuestion,
    draft: UserResponse,
    accent: Color,
    onToggleOption: (String) -> Unit,
    onAppendNumeric: (Char) -> Unit,
    onBackspaceNumeric: () -> Unit,
    onClearNumeric: () -> Unit,
) {
    val palette = LocalPalette.current
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()

    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.panel.toComposeColor())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (question.kind == QuestionKind.NUMERICAL) {
            var keypadExpanded by remember { mutableStateOf(true) }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.mock_your_answer), color = dimCol, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Box(
                    Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.desk.toComposeColor())
                        .border(1.5.dp, if (draft.numericalText.isNotEmpty()) accent else borderCol, RoundedCornerShape(10.dp))
                        .clickable { keypadExpanded = !keypadExpanded }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        draft.numericalText.ifEmpty { stringResource(R.string.mock_numeric_placeholder) },
                        color = if (draft.numericalText.isEmpty()) dimCol.copy(alpha = 0.6f) else textCol,
                        fontSize = 15.sp,
                        fontWeight = if (draft.numericalText.isEmpty()) FontWeight.Normal else FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                FilterChipPill(if (keypadExpanded) "Hide pad" else "Keypad", keypadExpanded, accent) {
                    keypadExpanded = !keypadExpanded
                }
            }
            if (keypadExpanded) {
                val row1 = listOf("7", "8", "9", "4", "5", "6", "⌫")
                val row2 = listOf("1", "2", "3", "0", ".", "−", "C")
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (row in listOf(row1, row2)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (keyLabel in row) {
                                val isAction = keyLabel == "⌫" || keyLabel == "C"
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isAction) NtaRed.copy(alpha = 0.12f) else palette.menuBg.toComposeColor())
                                        .border(1.dp, if (isAction) NtaRed.copy(alpha = 0.4f) else borderCol, RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button) {
                                            when (keyLabel) {
                                                "⌫" -> onBackspaceNumeric()
                                                "C" -> onClearNumeric()
                                                "−" -> onAppendNumeric('-')
                                                else -> onAppendNumeric(keyLabel[0])
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        keyLabel,
                                        color = if (isAction) NtaRed else textCol,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val isMulti = question.kind == QuestionKind.MULTI_MCQ
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (isMulti) stringResource(R.string.mock_select_multi_hint)
                    else stringResource(R.string.mock_select_single_hint),
                    color = dimCol,
                    fontSize = 11.5.sp,
                )
                if (!draft.isBlank) {
                    Text(
                        "Selected: ${draft.display(question.kind)}",
                        color = accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (letter in OPTION_LETTERS) {
                    val checked = letter in draft.selectedOptions
                    val shape = if (isMulti) RoundedCornerShape(10.dp) else CircleShape
                    Row(
                        Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(shape)
                            .background(if (checked) accent else palette.menuBg.toComposeColor())
                            .border(if (checked) 1.5.dp else 1.dp, if (checked) accent else borderCol, shape)
                            .clickable(role = if (isMulti) Role.Checkbox else Role.RadioButton) {
                                onToggleOption(letter)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (isMulti && checked) {
                            Icon(XnotesIcons.check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            if (isMulti) letter else "($letter)",
                            color = if (checked) Color.White else textCol,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionPalettePanel(
    attempt: MockAttempt,
    activeSubject: JeeSubject,
    onJump: (Int) -> Unit,
    onSubmit: () -> Unit,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val accent = mockAccent(palette.isDark)
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()
    var showAllSubjects by remember { mutableStateOf(false) }
    val counts = remember(attempt.questions) { attempt.countByState() }

    Column(modifier.background(palette.menuBg.toComposeColor())) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.mock_palette_title),
                color = textCol,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (attempt.subjects.size > 1) {
                FilterChipPill(if (showAllSubjects) "All" else activeSubject.shortLabel, showAllSubjects, accent) {
                    showAllSubjects = !showAllSubjects
                }
            }
            if (onClose != null) {
                Spacer(Modifier.width(4.dp))
                ExplorerIcon(XnotesIcons.close, stringResource(R.string.mock_close), onClick = onClose)
            }
        }
        HorizontalDivider(color = borderCol)

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PaletteLegendRows(counts = counts, verbose = false)
            HorizontalDivider(color = borderCol.copy(alpha = 0.6f))

            val subjectsToShow = if (showAllSubjects) attempt.subjects else listOf(activeSubject)
            for (subj in subjectsToShow) {
                val indexed = attempt.questions.mapIndexedNotNull { i, q -> if (q.subject == subj) i to q else null }
                val bySection = indexed.groupBy { it.second.sectionIndex }.toSortedMap()
                for ((_, list) in bySection) {
                    val sample = list.first().second
                    Text(
                        if (showAllSubjects) "${subj.shortLabel} · ${sample.sectionCode}" else "${sample.sectionCode} — ${sample.kind.shortLabel}",
                        color = dimCol,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for ((idx, q) in list) {
                            PaletteBadgeTile(
                                state = q.paletteState,
                                label = q.number.toString(),
                                active = idx == attempt.currentIndex,
                                size = 38.dp,
                                onClick = { onJump(idx) },
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = borderCol)
        Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
            PillButton(stringResource(R.string.mock_submit_test), filled = true, color = NtaGreen, onClick = onSubmit)
        }
    }
}

@Composable
internal fun PaletteLegendRows(counts: Map<PaletteState, Int>?, verbose: Boolean) {
    val palette = LocalPalette.current
    val textCol = palette.text.toComposeColor()
    val entries = listOf(
        Triple(PaletteState.ANSWERED, "Answered", "You have answered the question."),
        Triple(PaletteState.NOT_ANSWERED, "Not Answered", "Visited, no answer saved yet."),
        Triple(PaletteState.NOT_VISITED, "Not Visited", "Not opened yet."),
        Triple(PaletteState.MARKED, "Marked", "Marked for review (no answer saved)."),
        Triple(PaletteState.ANSWERED_AND_MARKED, "Ans & Marked", "Answered & marked for review — evaluated on submit."),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((state, shortLabel, longLabel) in entries) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaletteBadgeTile(
                    state = state,
                    label = counts?.get(state)?.toString() ?: "1",
                    active = false,
                    size = 24.dp,
                    onClick = null,
                )
                Text(
                    if (verbose) "$shortLabel — $longLabel" else shortLabel,
                    color = textCol,
                    fontSize = if (verbose) 12.sp else 11.5.sp,
                    lineHeight = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun PaletteBadgeTile(
    state: PaletteState,
    label: String,
    active: Boolean,
    size: Dp,
    onClick: (() -> Unit)?,
) {
    val palette = LocalPalette.current
    val accent = mockAccent(palette.isDark)
    val bg = when (state) {
        PaletteState.NOT_VISITED -> palette.panel.toComposeColor()
        PaletteState.NOT_ANSWERED -> NtaRed
        PaletteState.ANSWERED -> NtaGreen
        PaletteState.MARKED -> NtaPurple
        PaletteState.ANSWERED_AND_MARKED -> NtaPurple
    }
    val fg = if (state == PaletteState.NOT_VISITED) palette.text.toComposeColor() else Color.White
    val shape = when (state) {
        PaletteState.MARKED, PaletteState.ANSWERED_AND_MARKED -> CircleShape
        PaletteState.ANSWERED -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
        PaletteState.NOT_ANSWERED -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
        PaletteState.NOT_VISITED -> RoundedCornerShape(6.dp)
    }
    val borderColor = when {
        active -> accent
        state == PaletteState.NOT_VISITED -> palette.border.toComposeColor()
        else -> bg
    }
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(bg)
            .border(if (active) 2.5.dp else 1.dp, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontSize = if (size >= 34.dp) 12.5.sp else 10.5.sp, fontWeight = FontWeight.Bold)
        if (state == PaletteState.ANSWERED_AND_MARKED) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .size(if (size >= 34.dp) 9.dp else 7.dp)
                    .clip(CircleShape)
                    .background(NtaPurpleDot)
                    .border(1.dp, Color.White, CircleShape),
            )
        }
    }
}

@Composable
private fun SubmitConfirmDialog(
    attempt: MockAttempt,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val palette = LocalPalette.current
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()

    SheetDialog(
        title = stringResource(R.string.mock_submit_dialog_title),
        onDismiss = onDismiss,
        width = 460.dp,
        text = stringResource(R.string.mock_submit_dialog_body, MockExamEngine.formatClock(attempt.remainingSeconds)),
        action = {
            PillButton(stringResource(R.string.mock_keep_going), filled = false, color = dimCol, onClick = onDismiss)
            Spacer(Modifier.width(8.dp))
            PillButton(stringResource(R.string.mock_submit_confirm), filled = true, color = NtaGreen, onClick = onConfirm)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth()) {
                TableCell("Subject", Modifier.weight(1.4f), bold = true, color = dimCol, align = TextAlign.Start)
                TableCell("Ans", Modifier.weight(0.7f), bold = true, color = NtaGreen)
                TableCell("Unans", Modifier.weight(0.8f), bold = true, color = NtaRed)
                TableCell("Mark", Modifier.weight(0.7f), bold = true, color = NtaPurple)
                TableCell("Left", Modifier.weight(0.7f), bold = true, color = dimCol)
            }
            HorizontalDivider(color = borderCol)
            for (subj in attempt.subjects) {
                val list = attempt.questions.filter { it.subject == subj }
                val ans = list.count { it.paletteState == PaletteState.ANSWERED || it.paletteState == PaletteState.ANSWERED_AND_MARKED }
                val unans = list.count { it.paletteState == PaletteState.NOT_ANSWERED }
                val marked = list.count { it.paletteState == PaletteState.MARKED }
                val notVis = list.count { it.paletteState == PaletteState.NOT_VISITED }
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    TableCell(subj.shortLabel, Modifier.weight(1.4f), color = textCol, align = TextAlign.Start)
                    TableCell(ans.toString(), Modifier.weight(0.7f), color = NtaGreen, bold = true)
                    TableCell(unans.toString(), Modifier.weight(0.8f), color = textCol)
                    TableCell(marked.toString(), Modifier.weight(0.7f), color = NtaPurple)
                    TableCell(notVis.toString(), Modifier.weight(0.7f), color = dimCol)
                }
            }
            val totalAns = attempt.questions.count { it.isAnswered }
            HorizontalDivider(color = borderCol)
            Text(
                "Total attempted (incl. Ans & Marked): $totalAns / ${attempt.questions.size}",
                color = textCol,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private enum class ReviewTab { SUMMARY, SOLUTIONS }
private enum class ReviewFilter(val label: String) {
    ALL("All"),
    WRONG("Wrong"),
    UNATTEMPTED("Skipped"),
    PARTIAL("Partial"),
    CORRECT("Correct"),
    MARKED("Marked"),
    PENDING("Needs key"),
}

/** Post-submission scorecard and live ExamSIDE solution review screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MockReviewScreen(
    session: MockExamSession,
    attempt: MockAttempt,
    compactPane: Boolean,
    mounted: Boolean,
    onBack: () -> Unit,
    onRetake: () -> Unit,
    onOpenRoughSheet: (() -> Unit)?,
    onOpenExamSideUrl: ((String) -> Unit)?,
    onSwapSides: (() -> Unit)?,
    onExpand: (() -> Unit)?,
    onClose: (() -> Unit)?,
) {
    val palette = LocalPalette.current
    val accent = mockAccent(palette.isDark)
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()

    val report = remember(attempt.questions) { MockExamEngine.evaluate(attempt) }
    var tab by remember(attempt.attemptId) { mutableStateOf(ReviewTab.SUMMARY) }
    var filter by remember(attempt.attemptId) { mutableStateOf(ReviewFilter.ALL) }
    var reviewIndex by remember(attempt.attemptId) { mutableIntStateOf(0) }

    LaunchedEffect(tab, reviewIndex, mounted) {
        if (mounted && tab == ReviewTab.SOLUTIONS && reviewIndex in attempt.questions.indices) {
            session.jumpTo(reviewIndex)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .background((if (compactPane) palette.panel else palette.menuBg).toComposeColor())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ExplorerIcon(XnotesIcons.prev, stringResource(R.string.back), onClick = onBack)
            Column(Modifier.weight(1f)) {
                Text(attempt.title, color = textCol, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${report.totalMarks} / ${report.maxMarks} · ${attempt.exam.label}", color = dimCol, fontSize = 11.sp, maxLines = 1)
            }
            SegmentedRow(
                options = listOf(
                    ReviewTab.SUMMARY to stringResource(R.string.mock_review_summary),
                    ReviewTab.SOLUTIONS to stringResource(R.string.mock_review_solutions),
                ),
                selected = tab,
                onSelect = { tab = it },
                accent = accent,
            )
            ExplorerIcon(XnotesIcons.rotateRight, stringResource(R.string.mock_retake), onClick = onRetake)
            if (!compactPane && onOpenRoughSheet != null) {
                ExplorerIcon(XnotesIcons.split, stringResource(R.string.mock_rough_sheet_hint), onClick = onOpenRoughSheet)
            }
            if (compactPane) {
                if (onSwapSides != null) ExplorerIcon(XnotesIcons.swapSides, stringResource(R.string.examside_swap_sides), onClick = onSwapSides)
                if (onExpand != null) ExplorerIcon(XnotesIcons.fullscreen, stringResource(R.string.examside_expand), onClick = onExpand)
                if (onClose != null) ExplorerIcon(XnotesIcons.close, stringResource(R.string.mock_close_pane), onClick = onClose)
            }
        }
        HorizontalDivider(color = borderCol)

        if (tab == ReviewTab.SUMMARY) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.fillMaxWidth().widthIn(max = 920.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Hero score card
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.panel.toComposeColor())
                            .border(1.dp, borderCol, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(stringResource(R.string.mock_total_score), color = dimCol, fontSize = 12.sp)
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(report.totalMarks.toString(), color = accent, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                                    Text("/ ${report.maxMarks}", color = dimCol, fontSize = 16.sp, modifier = Modifier.padding(bottom = 5.dp))
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    String.format(Locale.US, "%.1f%%", report.scorePct),
                                    color = textCol,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                val acc = report.accuracyPct?.let { String.format(Locale.US, "Accuracy %.1f%%", it) } ?: "No graded attempts"
                                Text(acc, color = NtaGreen, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (report.scorePct / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                            color = accent,
                            trackColor = borderCol,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiniTag("Correct ${report.correct}", NtaGreen)
                            if (report.partial > 0) MiniTag("Partial ${report.partial}", NtaAmber)
                            MiniTag("Wrong ${report.wrong}", NtaRed)
                            MiniTag("Skipped ${report.unattempted}", dimCol)
                            if (report.pendingKey > 0) MiniTag("Needs key ${report.pendingKey}", NtaPurple)
                            MiniTag("Time ${MockExamEngine.formatDurationShort(report.totalSpentSeconds)}", accent)
                        }
                    }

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
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = NtaPurple)
                            } else {
                                FilterChipPill(stringResource(R.string.mock_fetch_keys), false, NtaPurple) {
                                    session.refreshMissingKeys()
                                }
                            }
                            FilterChipPill(stringResource(R.string.mock_review_now), true, NtaPurple) {
                                filter = ReviewFilter.PENDING
                                reviewIndex = report.byQuestion.firstOrNull { it.outcome == GradeOutcome.PENDING_KEY }?.index ?: 0
                                tab = ReviewTab.SOLUTIONS
                            }
                        }
                    }

                    // Subject-wise breakdown
                    SectionCard(stringResource(R.string.mock_subject_breakdown)) {
                        BreakdownTable(rows = report.bySubject)
                    }

                    // Section-wise breakdown
                    if (report.bySection.size > 1) {
                        SectionCard(stringResource(R.string.mock_section_breakdown)) {
                            BreakdownTable(rows = report.bySection)
                        }
                    }

                    // Chapter-wise breakdown (weakest first)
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
                                        session.focusWeakChapters(attempt.exam, weakKeys)
                                    }
                                }
                            }
                            BreakdownTable(rows = report.byChapter)
                        }
                    }
                }
            }
        } else {
            // Solutions review tab
            val filtered = remember(report.byQuestion, filter) {
                report.byQuestion.filter { qs ->
                    when (filter) {
                        ReviewFilter.ALL -> true
                        ReviewFilter.WRONG -> qs.outcome == GradeOutcome.WRONG
                        ReviewFilter.UNATTEMPTED -> qs.outcome == GradeOutcome.UNATTEMPTED
                        ReviewFilter.PARTIAL -> qs.outcome == GradeOutcome.PARTIAL
                        ReviewFilter.CORRECT -> qs.outcome == GradeOutcome.CORRECT
                        ReviewFilter.MARKED -> qs.question.markedForReview
                        ReviewFilter.PENDING -> qs.outcome == GradeOutcome.PENDING_KEY
                    }
                }
            }
            val selectedScore = report.byQuestion.getOrNull(reviewIndex)
            Column(Modifier.weight(1f).fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (f in ReviewFilter.entries) {
                        val cnt = report.byQuestion.count { qs ->
                            when (f) {
                                ReviewFilter.ALL -> true
                                ReviewFilter.WRONG -> qs.outcome == GradeOutcome.WRONG
                                ReviewFilter.UNATTEMPTED -> qs.outcome == GradeOutcome.UNATTEMPTED
                                ReviewFilter.PARTIAL -> qs.outcome == GradeOutcome.PARTIAL
                                ReviewFilter.CORRECT -> qs.outcome == GradeOutcome.CORRECT
                                ReviewFilter.MARKED -> qs.question.markedForReview
                                ReviewFilter.PENDING -> qs.outcome == GradeOutcome.PENDING_KEY
                            }
                        }
                        if (f != ReviewFilter.ALL && cnt == 0) continue
                        FilterChipPill("${f.label} ($cnt)", filter == f, accent) {
                            filter = f
                            val first = report.byQuestion.firstOrNull { qs ->
                                when (f) {
                                    ReviewFilter.ALL -> true
                                    ReviewFilter.WRONG -> qs.outcome == GradeOutcome.WRONG
                                    ReviewFilter.UNATTEMPTED -> qs.outcome == GradeOutcome.UNATTEMPTED
                                    ReviewFilter.PARTIAL -> qs.outcome == GradeOutcome.PARTIAL
                                    ReviewFilter.CORRECT -> qs.outcome == GradeOutcome.CORRECT
                                    ReviewFilter.MARKED -> qs.question.markedForReview
                                    ReviewFilter.PENDING -> qs.outcome == GradeOutcome.PENDING_KEY
                                }
                            }
                            if (first != null) reviewIndex = first.index
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (qs in filtered) {
                        val col = outcomeColor(qs.outcome, dimCol)
                        val active = qs.index == reviewIndex
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) col else col.copy(alpha = 0.16f))
                                .border(if (active) 2.dp else 1.dp, col, RoundedCornerShape(8.dp))
                                .clickable { reviewIndex = qs.index },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                qs.question.number.toString(),
                                color = if (active) Color.White else col,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                HorizontalDivider(color = borderCol)

                if (selectedScore != null) {
                    val q = selectedScore.question
                    val col = outcomeColor(selectedScore.outcome, dimCol)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(palette.panel.toComposeColor())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Q ${q.number}", color = textCol, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            val markStr = if (selectedScore.marks > 0) "+${selectedScore.marks}" else selectedScore.marks.toString()
                            MiniTag("${selectedScore.outcome.name.replace('_', ' ')} ($markStr)", col)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${q.subject.shortLabel} · ${MockExamEngine.formatDurationShort(q.spentSeconds)}",
                                color = dimCol,
                                fontSize = 11.5.sp,
                            )
                            ExplorerIcon(
                                XnotesIcons.contrast,
                                stringResource(R.string.mock_night_invert),
                                tint = if (session.nightInvert) accent else textCol,
                            ) { session.toggleNightInvert() }
                            if (onOpenExamSideUrl != null) {
                                ExplorerIcon(XnotesIcons.externalLink, stringResource(R.string.mock_open_examside)) {
                                    onOpenExamSideUrl(q.url)
                                }
                            }
                        }
                        if (q.chapterTitle.isNotBlank() || q.examLabel.isNotBlank()) {
                            Text(
                                listOf(q.chapterTitle, q.examLabel).filter { it.isNotBlank() }.distinct().joinToString(" · "),
                                color = dimCol,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Yours: ${q.response.display(q.kind)}   Key: ${q.answerKey?.display() ?: "See solution"}",
                                color = textCol,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            FilterChipPill("✓ Mark right", q.manualOverride == ManualOverride.CORRECT, NtaGreen) {
                                session.setManualOverride(selectedScore.index, if (q.manualOverride == ManualOverride.CORRECT) ManualOverride.NONE else ManualOverride.CORRECT)
                            }
                            FilterChipPill("✗ Mark wrong", q.manualOverride == ManualOverride.WRONG, NtaRed) {
                                session.setManualOverride(selectedScore.index, if (q.manualOverride == ManualOverride.WRONG) ManualOverride.NONE else ManualOverride.WRONG)
                            }
                            if (q.manualOverride != ManualOverride.NONE) {
                                FilterChipPill("Auto", false, dimCol) {
                                    session.setManualOverride(selectedScore.index, ManualOverride.NONE)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = borderCol)
                    MockQuestionWebView(
                        session = session,
                        mounted = mounted,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownTable(rows: List<BucketStats>) {
    val palette = LocalPalette.current
    val textCol = palette.text.toComposeColor()
    val dimCol = palette.textDim.toComposeColor()
    val borderCol = palette.border.toComposeColor()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth()) {
            TableCell("Name", Modifier.weight(2.0f), bold = true, color = dimCol, align = TextAlign.Start)
            TableCell("Score", Modifier.weight(0.95f), bold = true, color = dimCol)
            TableCell("✓/P/✗", Modifier.weight(1.0f), bold = true, color = dimCol)
            TableCell("Acc", Modifier.weight(0.75f), bold = true, color = dimCol)
            TableCell("Time", Modifier.weight(0.85f), bold = true, color = dimCol)
        }
        HorizontalDivider(color = borderCol)
        for (r in rows) {
            val acc = r.accuracyPct?.let { String.format(Locale.US, "%.0f%%", it) } ?: "—"
            val cpx = if (r.partial > 0) "${r.correct}/${r.partial}/${r.wrong}" else "${r.correct}/0/${r.wrong}"
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                TableCell(r.label, Modifier.weight(2.0f), color = textCol, align = TextAlign.Start)
                TableCell("${r.marks}/${r.maxMarks}", Modifier.weight(0.95f), color = textCol, bold = true)
                TableCell(cpx, Modifier.weight(1.0f), color = if (r.wrong > r.correct) NtaRed else NtaGreen)
                TableCell(acc, Modifier.weight(0.75f), color = dimCol)
                TableCell(MockExamEngine.formatDurationShort(r.spentSeconds), Modifier.weight(0.85f), color = dimCol)
            }
            HorizontalDivider(color = borderCol.copy(alpha = 0.35f))
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    modifier: Modifier,
    color: Color,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Center,
) {
    Text(
        text = text,
        color = color,
        fontSize = 11.5.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        textAlign = align,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(horizontal = 2.dp),
    )
}

private fun outcomeColor(outcome: GradeOutcome, neutral: Color): Color = when (outcome) {
    GradeOutcome.CORRECT -> NtaGreen
    GradeOutcome.PARTIAL -> NtaAmber
    GradeOutcome.WRONG -> NtaRed
    GradeOutcome.PENDING_KEY -> NtaPurple
    GradeOutcome.UNATTEMPTED -> neutral
}

@Composable
internal fun MockQuestionWebView(
    session: MockExamSession,
    mounted: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val accent = mockAccent(palette.isDark)
    Box(modifier.background(palette.desk.toComposeColor())) {
        if (mounted && (session.webViewAlive || session.questionError == null)) {
            key(session.viewGeneration) {
                val tokenHolder = remember { intArrayOf(0) }
                AndroidView(
                    factory = { ctx ->
                        val (token, wv) = session.acquire(ctx)
                        tokenHolder[0] = token
                        wv
                    },
                    onRelease = { session.release(tokenHolder[0]) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        val err = session.questionError
        if (err != null) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(XnotesIcons.graduationCap, null, tint = NtaRed, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.mock_question_load_error), color = palette.text.toComposeColor(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (err.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(err, color = palette.textDim.toComposeColor(), fontSize = 12.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(12.dp))
                PillButton(stringResource(R.string.examside_retry), filled = true, color = accent) {
                    session.reloadCurrentQuestion()
                }
            }
        } else if (session.questionLoading || !session.questionReady) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = accent)
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.mock_loading_question),
                    color = palette.textDim.toComposeColor(),
                    fontSize = 12.5.sp,
                )
            }
        }
    }
}
