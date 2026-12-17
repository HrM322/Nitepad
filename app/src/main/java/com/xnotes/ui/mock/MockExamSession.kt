package com.xnotes.ui.mock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xnotes.R
import com.xnotes.ui.ExamSideUrl
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

private const val BRIDGE_NAME = "NitepadMock"
private const val INDEX_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
private const val MAX_HISTORY_ENTRIES = 40
private const val MAX_SEEN_IDS = 5000
private const val MAX_HTML_BYTES = 4 * 1024 * 1024
private const val MAX_REDIRECTS = 4
private const val FULL_SYLLABUS_CHAPTERS_PER_SUBJECT = 16
private const val MAX_CONCURRENT_FETCHES = 3
private const val FETCH_PACE_MS = 90L
private const val REVEAL_FALLBACK_DELAY_MS = 2400L
private const val WEBVIEW_FETCH_TIMEOUT_MS = 14_000L
private const val INVERT_STYLE_ID = "nitepad-mock-invert"

/**
 * Origin-checked JavaScript bridge exposed strictly to the mock-exam [WebView].
 * Kept via ProGuard rule in `app/proguard-rules.pro`.
 */
class MockExamBridge(
    private val isTrustedOrigin: () -> Boolean,
    private val onReady: (String) -> Unit,
    private val onHtmlCaptured: (Int, String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onQuestionReady(payloadJson: String) {
        if (payloadJson.length > 262_144) return
        main.post {
            if (isTrustedOrigin()) onReady(payloadJson)
        }
    }

    @JavascriptInterface
    fun onPageHtml(token: Int, html: String) {
        if (html.length > MAX_HTML_BYTES) return
        main.post {
            if (isTrustedOrigin()) onHtmlCaptured(token, html)
        }
    }
}

/**
 * Holds mock-test configuration, active attempt state, countdown timer, history persistence,
 * polite on-device ExamSIDE index fetching (with 24h disk cache and automatic WebView fallback),
 * and a single reusable spoiler-free Exam Mode [WebView] shared across full-screen and split-screen
 * rough-work mode.
 */
@Stable
class MockExamSession(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val storeDir = File(appContext.filesDir, "mock_tests").apply { mkdirs() }
    private val cacheDir = File(appContext.cacheDir, "mock_index").apply { mkdirs() }
    private val activeFile = File(storeDir, "active.json")
    private val historyFile = File(storeDir, "history.json")
    private val seenFile = File(storeDir, "seen.json")

    var config by mutableStateOf(MockConfig())
        private set

    /** The attempt currently open on screen (Instructions, Running, Paused, or Submitted review). */
    var currentAttempt by mutableStateOf<MockAttempt?>(null)
        private set

    /** Saved unfinished attempt shown on the Builder's Resume banner when [currentAttempt] is null. */
    var resumableAttempt by mutableStateOf<MockAttempt?>(null)
        private set

    var history by mutableStateOf<List<MockAttempt>>(emptyList())
        private set

    var seenIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var papersMain by mutableStateOf(MockSyllabus.SEEDED_MAIN_PAPERS)
        private set
    var papersAdvanced by mutableStateOf(MockSyllabus.SEEDED_ADVANCED_PAPERS)
        private set
    var loadingPapers by mutableStateOf(false)
        private set

    var buildProgress by mutableStateOf<BuildProgress?>(null)
        private set
    var buildError by mutableStateOf<String?>(null)
        private set
    var refreshingKeys by mutableStateOf(false)
        private set
    var keysFetchProgress by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    /** Draft selection while viewing the current question (commits on Save & Next / Mark / Nav). */
    var draftResponse by mutableStateOf(UserResponse())
        private set

    // --- Exam Mode WebView state ---
    var questionLoading by mutableStateOf(false)
        private set
    var questionError by mutableStateOf<String?>(null)
        private set
    var questionReady by mutableStateOf(false)
        private set
    var nightInvert by mutableStateOf(false)
        private set
    internal var viewGeneration by mutableIntStateOf(0)
        private set
    internal var webViewAlive by mutableStateOf(false)
        private set

    private var webView: WebView? = null
    private var loaderWebView: WebView? = null
    private val webViewFetchMutex = Mutex()
    private var loaderTokenSeq = AtomicInteger(1)
    private var loaderPending: Pair<Int, CompletableDeferred<String?>>? = null
    private var hostToken = 0
    private var loadedUrl: String = ""
    private var loadedReveal: Boolean = false
    private var loadedHideMeta: Boolean = true
    private var loadedQuestionId: String = ""
    private var darkTheme = true
    private var bgArgb = 0xFF000000.toInt()
    private var nightInvertInitialized = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private var timerJob: Job? = null
    private var buildJob: Job? = null
    private var refreshKeysJob: Job? = null
    private var revealJob: Job? = null
    private var persistTickCounter = 0

    internal var onMessage: ((String) -> Unit)? = null

    init {
        loadPersistedState()
    }

    private fun loadPersistedState() {
        scope.launch(Dispatchers.IO) {
            val savedActive = runCatching {
                if (activeFile.isFile) MockExamParser.decodeAttempt(JSONObject(activeFile.readText())) else null
            }.getOrNull()?.takeIf { it.phase != AttemptPhase.SUBMITTED && it.questions.isNotEmpty() }

            val savedHistory = runCatching {
                if (historyFile.isFile) MockExamParser.decodeHistory(historyFile.readText()) else emptyList()
            }.getOrDefault(emptyList())

            val savedSeen = runCatching {
                if (!seenFile.isFile) emptySet()
                else {
                    val arr = JSONArray(seenFile.readText())
                    LinkedHashSet<String>(arr.length()).apply {
                        for (i in 0 until arr.length()) add(arr.optString(i))
                    }
                }
            }.getOrDefault(emptySet())

            withContext(Dispatchers.Main.immediate) {
                if (currentAttempt == null) resumableAttempt = savedActive
                history = savedHistory
                seenIds = savedSeen
            }
        }
    }

    fun updateConfig(transform: (MockConfig) -> MockConfig) {
        buildError = null
        config = transform(config)
    }

    fun selectExam(exam: JeeExam) {
        val pattern = ExamPatterns.defaultFor(exam)
        buildError = null
        config = config.copy(
            exam = exam,
            pattern = pattern,
            selectedChapterKeys = emptySet(),
            selectedPaper = null,
            includeOutOfSyllabus = false,
            customSinglePerSubject = if (exam == JeeExam.MAIN) 10 else 4,
            customMultiPerSubject = if (exam == JeeExam.MAIN) 0 else 4,
            customNumericalPerSubject = if (exam == JeeExam.MAIN) 5 else 4,
            customMatchPerSubject = 0,
            customDurationMinutes = MockExamEngine.recommendedDurationMinutes(
                exam,
                (if (exam == JeeExam.MAIN) 15 else 12) * 3,
            ),
        )
    }

    fun papersFor(exam: JeeExam): List<PastPaperRef> =
        if (exam == JeeExam.MAIN) papersMain else papersAdvanced

    fun refreshPastPapers(exam: JeeExam, force: Boolean = false) {
        if (loadingPapers) return
        val existing = papersFor(exam)
        if (!force && existing.size > MockSyllabus.seededPapersFor(exam).size) return
        loadingPapers = true
        scope.launch {
            try {
                val html = fetchExamSideHtml(exam.yearWiseIndexUrl, cacheKey = "papers_${exam.id}", forceRefresh = force)
                if (html != null) {
                    val parsed = withContext(Dispatchers.Default) { MockExamParser.parseYearWiseIndex(html, exam) }
                    if (parsed.isNotEmpty()) {
                        val merged = LinkedHashMap<String, PastPaperRef>()
                        for (p in parsed) merged[p.slug] = p
                        for (p in MockSyllabus.seededPapersFor(exam)) merged.putIfAbsent(p.slug, p)
                        val list = merged.values.sortedWith(compareByDescending<PastPaperRef> { it.year })
                        if (exam == JeeExam.MAIN) papersMain = list else papersAdvanced = list
                    }
                }
            } finally {
                loadingPapers = false
            }
        }
    }

    fun focusWeakChapters(exam: JeeExam, chapterKeys: Set<String>) {
        if (chapterKeys.isEmpty()) return
        val pattern = ExamPatterns.defaultFor(exam)
        val countPerSubj = if (exam == JeeExam.MAIN) 10 else 4
        val numPerSubj = if (exam == JeeExam.MAIN) 5 else 3
        val multiPerSubj = if (exam == JeeExam.MAIN) 0 else 3
        val subjs = MockSyllabus.chaptersFor(exam).filter { it.key in chapterKeys }.map { it.subject }.distinct().size.coerceAtLeast(1)
        val totalQ = (countPerSubj + numPerSubj + multiPerSubj) * subjs
        config = config.copy(
            exam = exam,
            pattern = pattern,
            mode = MockSourceMode.CUSTOM_CHAPTERS,
            selectedChapterKeys = chapterKeys,
            samplingMode = SamplingMode.BALANCED,
            useCustomCounts = true,
            customSinglePerSubject = countPerSubj,
            customMultiPerSubject = multiPerSubj,
            customNumericalPerSubject = numPerSubj,
            customMatchPerSubject = 0,
            customDurationMinutes = MockExamEngine.recommendedDurationMinutes(exam, totalQ),
        )
        closeCurrentAttemptToHub()
    }

    /**
     * Opens the Builder pre-loaded with a focused drill for [subject] (using [weakChapterKeys]
     * from a chapter mock, or falling back to top-weightage in-syllabus chapters for past papers).
     */
    fun focusSubjectPriority(exam: JeeExam, subject: JeeSubject, weakChapterKeys: Set<String>) {
        val valid = weakChapterKeys.filter { MockSyllabus.chapterByKey(it) != null }.toSet()
        val chosen = valid.ifEmpty {
            MockSyllabus.chaptersFor(exam)
                .filter { it.subject == subject && it.status != SyllabusStatus.OUT_OF_SYLLABUS }
                .sortedByDescending { it.weight2026 }
                .take(5)
                .map { it.key }
                .toSet()
        }
        focusWeakChapters(exam, chosen)
    }

    fun cancelBuild() {
        buildJob?.cancel()
        buildJob = null
        buildProgress = null
    }

    fun startBuild(overridePaper: PastPaperRef? = null) {
        buildJob?.cancel()
        buildError = null
        val snap = if (overridePaper != null) {
            config.copy(exam = overridePaper.exam, mode = MockSourceMode.PAST_PAPER, selectedPaper = overridePaper)
        } else {
            config
        }
        buildJob = scope.launch {
            try {
                if (snap.mode == MockSourceMode.PAST_PAPER) {
                    val paper = snap.selectedPaper ?: run {
                        buildError = appContext.getString(R.string.mock_err_pick_paper)
                        return@launch
                    }
                    buildPastPaper(snap, paper)
                } else {
                    buildChapterMock(snap)
                }
            } finally {
                buildProgress = null
                buildJob = null
            }
        }
    }

    private suspend fun buildPastPaper(snap: MockConfig, paper: PastPaperRef) {
        buildProgress = BuildProgress(0, 1, paper.title)
        val html = fetchExamSideHtml(paper.url, cacheKey = "paper_${paper.exam.id}_${paper.slug}")
        if (html == null) {
            buildError = appContext.getString(R.string.mock_err_network)
            return
        }
        val items = withContext(Dispatchers.Default) { MockExamParser.parseYearWisePaper(html, paper) }
        if (items.isEmpty()) {
            buildError = appContext.getString(R.string.mock_err_no_questions)
            return
        }
        val questions = withContext(Dispatchers.Default) { MockExamEngine.assemblePastPaper(paper, items) }
        val pattern = when {
            paper.exam == JeeExam.MAIN && paper.year in 2021..2024 -> ExamPatterns.JEE_MAIN_LEGACY
            paper.exam == JeeExam.MAIN -> ExamPatterns.JEE_MAIN_2026
            paper.slug.contains("paper-2", true) -> ExamPatterns.JEE_ADV_2026_P2
            paper.year == 2025 -> ExamPatterns.JEE_ADV_2025_P1
            else -> ExamPatterns.JEE_ADV_2026_P1
        }
        val durationSec = pattern.durationMinutes * 60
        openFreshAttempt(
            MockAttempt(
                attemptId = UUID.randomUUID().toString(),
                title = paper.title,
                exam = paper.exam,
                patternId = pattern.id,
                patternTitle = pattern.title,
                createdAtMs = System.currentTimeMillis(),
                submittedAtMs = null,
                durationSeconds = durationSec,
                remainingSeconds = durationSec,
                hideMetaDuringTest = snap.hideMetaDuringTest,
                phase = AttemptPhase.INSTRUCTIONS,
                currentIndex = 0,
                questions = questions,
                warnings = listOf(appContext.getString(R.string.mock_paper_auto_detect_note)),
            ),
        )
    }

    private suspend fun buildChapterMock(snap: MockConfig) {
        val targetChapters = MockExamEngine.resolveTargetChapters(snap)
        if (targetChapters.isEmpty()) {
            buildError = appContext.getString(R.string.mock_err_pick_chapters)
            return
        }
        val toFetch = if (snap.mode == MockSourceMode.FULL_SYLLABUS) {
            MockSyllabus.chooseChaptersToFetch(targetChapters, FULL_SYLLABUS_CHAPTERS_PER_SUBJECT, snap.samplingMode)
        } else {
            targetChapters
        }

        val total = toFetch.size
        val done = AtomicInteger(0)
        val sem = Semaphore(MAX_CONCURRENT_FETCHES)
        val pool = LinkedHashMap<String, List<IndexedPyq>>()
        var anyFailed = 0

        buildProgress = BuildProgress(0, total, toFetch.first().title)

        val fetchedPairs = coroutineScope {
            toFetch.map { ch ->
                async {
                    sem.withPermit {
                        val cached = readCachedChapterIndex(ch.key)
                        val items = if (cached != null) {
                            cached
                        } else {
                            delay(FETCH_PACE_MS)
                            val html = fetchExamSideHtml(ch.url, cacheKey = null)
                            if (html != null) {
                                val parsed = withContext(Dispatchers.Default) { MockExamParser.parseChapterPage(html, ch) }
                                if (parsed.isNotEmpty()) writeCachedChapterIndex(ch.key, parsed)
                                parsed
                            } else {
                                null
                            }
                        }
                        val count = done.incrementAndGet()
                        withContext(Dispatchers.Main.immediate) {
                            buildProgress = BuildProgress(count, total, ch.title)
                        }
                        ch.key to items
                    }
                }
            }.awaitAll()
        }

        for ((key, items) in fetchedPairs) {
            if (items == null) anyFailed++ else pool[key] = items
        }

        val totalFound = pool.values.sumOf { it.size }
        if (totalFound == 0) {
            buildError = appContext.getString(
                if (anyFailed > 0) R.string.mock_err_network else R.string.mock_err_no_questions,
            )
            return
        }

        val (questions, baseWarnings) = withContext(Dispatchers.Default) {
            MockExamEngine.assembleCustomPaper(snap, toFetch, pool, seenIds)
        }
        if (questions.isEmpty()) {
            buildError = appContext.getString(R.string.mock_err_no_questions)
            return
        }

        val warnings = baseWarnings.toMutableList()
        if (anyFailed > 0) {
            warnings.add(appContext.resources.getQuantityString(R.plurals.mock_warn_chapters_failed, anyFailed, anyFailed))
        }

        val durationMin = when {
            snap.useCustomCounts -> snap.customDurationMinutes.coerceIn(10, 240)
            snap.mode == MockSourceMode.FULL_SYLLABUS -> snap.pattern.durationMinutes
            else -> MockExamEngine.recommendedDurationMinutes(snap.exam, questions.size)
        }
        val durationSec = durationMin * 60
        openFreshAttempt(
            MockAttempt(
                attemptId = UUID.randomUUID().toString(),
                title = MockExamEngine.defaultTitle(snap),
                exam = snap.exam,
                patternId = snap.pattern.id,
                patternTitle = snap.pattern.title,
                createdAtMs = System.currentTimeMillis(),
                submittedAtMs = null,
                durationSeconds = durationSec,
                remainingSeconds = durationSec,
                hideMetaDuringTest = snap.hideMetaDuringTest,
                phase = AttemptPhase.INSTRUCTIONS,
                currentIndex = 0,
                questions = questions,
                warnings = warnings,
            ),
        )
    }

    private fun openFreshAttempt(attempt: MockAttempt) {
        stopTimer()
        loadedUrl = ""
        loadedQuestionId = ""
        currentAttempt = attempt
        resumableAttempt = attempt
        draftResponse = UserResponse()
        persistActiveAsync(attempt)
    }

    fun beginExam() {
        val a = currentAttempt ?: return
        if (a.questions.isEmpty()) return
        val idx = a.currentIndex.coerceIn(0, a.questions.lastIndex)
        val updated = a.questions.toMutableList()
        updated[idx] = updated[idx].copy(visited = true)
        val next = a.copy(phase = AttemptPhase.RUNNING, currentIndex = idx, questions = updated)
        currentAttempt = next
        resumableAttempt = next
        draftResponse = updated[idx].response
        persistActiveAsync(next)
        startTimer()
        ensureQuestionLoaded(next, idx, reveal = false)
    }

    fun pauseExam() {
        val a = currentAttempt ?: return
        if (a.phase != AttemptPhase.RUNNING) return
        stopTimer()
        val next = a.copy(phase = AttemptPhase.PAUSED)
        currentAttempt = next
        resumableAttempt = next
        persistActiveAsync(next)
    }

    fun resumeExam() {
        val a = currentAttempt ?: resumableAttempt ?: return
        if (a.phase == AttemptPhase.SUBMITTED) {
            currentAttempt = a
            return
        }
        val idx = a.currentIndex.coerceIn(0, (a.questions.size - 1).coerceAtLeast(0))
        val updated = a.questions.toMutableList()
        if (updated.isNotEmpty() && a.phase != AttemptPhase.INSTRUCTIONS) {
            updated[idx] = updated[idx].copy(visited = true)
        }
        val targetPhase = if (a.phase == AttemptPhase.INSTRUCTIONS) AttemptPhase.INSTRUCTIONS else AttemptPhase.RUNNING
        val next = a.copy(phase = targetPhase, currentIndex = idx, questions = updated)
        currentAttempt = next
        resumableAttempt = next
        draftResponse = updated.getOrNull(idx)?.response ?: UserResponse()
        persistActiveAsync(next)
        if (targetPhase == AttemptPhase.RUNNING) {
            startTimer()
            ensureQuestionLoaded(next, idx, reveal = false)
        }
    }

    fun onAppPause() {
        pauseExam()
        webView?.onPause()
        loaderWebView?.onPause()
    }

    fun onAppResume() {
        webView?.onResume()
    }

    fun saveAndPauseToHub() {
        pauseExam()
        currentAttempt = null
    }

    fun closeCurrentAttemptToHub() {
        val a = currentAttempt
        if (a != null && a.phase == AttemptPhase.RUNNING) {
            pauseExam()
        }
        stopTimer()
        currentAttempt = null
    }

    fun discardResumable() {
        stopTimer()
        if (currentAttempt?.phase != AttemptPhase.SUBMITTED) {
            currentAttempt = null
        }
        resumableAttempt = null
        scope.launch(Dispatchers.IO) { activeFile.delete() }
    }

    fun openHistoryAttempt(attempt: MockAttempt) {
        stopTimer()
        loadedUrl = ""
        loadedQuestionId = ""
        currentAttempt = attempt
        if (attempt.questions.isNotEmpty()) {
            ensureQuestionLoaded(attempt, attempt.currentIndex.coerceIn(0, attempt.questions.lastIndex), reveal = true)
        }
    }

    fun deleteHistoryAttempt(attemptId: String) {
        val next = history.filterNot { it.attemptId == attemptId }
        history = next
        if (currentAttempt?.attemptId == attemptId && currentAttempt?.phase == AttemptPhase.SUBMITTED) {
            currentAttempt = null
        }
        persistHistoryAsync(next)
    }

    fun retakeAttempt(source: MockAttempt) {
        val resetQs = source.questions.map {
            it.copy(
                visited = false,
                markedForReview = false,
                response = UserResponse(),
                spentSeconds = 0,
                manualOverride = ManualOverride.NONE,
            )
        }
        openFreshAttempt(
            source.copy(
                attemptId = UUID.randomUUID().toString(),
                createdAtMs = System.currentTimeMillis(),
                submittedAtMs = null,
                remainingSeconds = source.durationSeconds,
                phase = AttemptPhase.INSTRUCTIONS,
                currentIndex = 0,
                questions = resetQs,
            ),
        )
    }

    fun clearSeenHistory() {
        seenIds = emptySet()
        scope.launch(Dispatchers.IO) { seenFile.delete() }
        onMessage?.invoke(appContext.getString(R.string.mock_seen_cleared))
    }

    // --- Live question response & navigation ---

    fun toggleOption(letter: String) {
        val a = currentAttempt ?: return
        val q = a.questions.getOrNull(a.currentIndex) ?: return
        val upper = letter.uppercase(Locale.US)
        draftResponse = when (q.kind) {
            QuestionKind.MULTI_MCQ -> {
                val next = draftResponse.selectedOptions.toMutableSet()
                if (!next.add(upper)) next.remove(upper)
                UserResponse(selectedOptions = next)
            }
            QuestionKind.SINGLE_MCQ, QuestionKind.MATCH_LIST -> {
                val next = if (upper in draftResponse.selectedOptions) emptySet() else setOf(upper)
                UserResponse(selectedOptions = next)
            }
            QuestionKind.NUMERICAL -> draftResponse
        }
    }

    fun appendNumericChar(ch: Char) {
        val cur = draftResponse.numericalText
        val next = when (ch) {
            '-' -> if (cur.startsWith('-')) cur.removePrefix("-") else "-$cur"
            '.' -> if ('.' in cur) cur else if (cur.isEmpty() || cur == "-") "${cur}0." else "$cur."
            in '0'..'9' -> if (cur.length < 12) "$cur$ch" else cur
            else -> cur
        }
        draftResponse = UserResponse(numericalText = next)
    }

    fun backspaceNumeric() {
        val cur = draftResponse.numericalText
        if (cur.isNotEmpty()) {
            draftResponse = UserResponse(numericalText = cur.dropLast(1))
        }
    }

    fun setNumericText(raw: String) {
        val filtered = buildString {
            var dot = false
            for ((i, c) in raw.trim().replace(',', '.').replace('−', '-').withIndex()) {
                when {
                    c == '-' && i == 0 -> append(c)
                    c == '.' && !dot -> {
                        dot = true
                        append(c)
                    }
                    c in '0'..'9' && length < 12 -> append(c)
                }
            }
        }
        draftResponse = UserResponse(numericalText = filtered)
    }

    fun clearResponse() {
        val a = currentAttempt ?: return
        val idx = a.currentIndex.takeIf { it in a.questions.indices } ?: return
        draftResponse = UserResponse()
        val updated = a.questions.toMutableList()
        updated[idx] = updated[idx].copy(response = UserResponse(), visited = true)
        commitAttempt(a.copy(questions = updated))
    }

    fun saveAndNext() {
        val a = currentAttempt ?: return
        val idx = a.currentIndex.takeIf { it in a.questions.indices } ?: return
        if (!draftResponse.isBlank && !MockExamEngine.canSaveAnswerInSection(a, idx)) {
            val q = a.questions[idx]
            onMessage?.invoke(appContext.getString(R.string.mock_section_cap_reached, q.maxAttemptInSection, q.sectionCode))
            return
        }
        val updated = a.questions.toMutableList()
        updated[idx] = updated[idx].copy(
            response = draftResponse,
            markedForReview = false,
            visited = true,
        )
        val nextIdx = (idx + 1) % updated.size
        jumpInternal(a.copy(questions = updated), nextIdx, saveDraft = false)
    }

    fun markForReviewAndNext() {
        val a = currentAttempt ?: return
        val idx = a.currentIndex.takeIf { it in a.questions.indices } ?: return
        val canSave = draftResponse.isBlank || MockExamEngine.canSaveAnswerInSection(a, idx)
        if (!canSave) {
            val q = a.questions[idx]
            onMessage?.invoke(appContext.getString(R.string.mock_section_cap_reached, q.maxAttemptInSection, q.sectionCode))
            return
        }
        val updated = a.questions.toMutableList()
        updated[idx] = updated[idx].copy(
            response = draftResponse,
            markedForReview = true,
            visited = true,
        )
        val nextIdx = (idx + 1) % updated.size
        jumpInternal(a.copy(questions = updated), nextIdx, saveDraft = false)
    }

    fun goPrevious() {
        val a = currentAttempt ?: return
        if (a.questions.isEmpty()) return
        val prev = (a.currentIndex - 1 + a.questions.size) % a.questions.size
        jumpInternal(a, prev, saveDraft = true)
    }

    fun goNextWithoutSaving() {
        val a = currentAttempt ?: return
        if (a.questions.isEmpty()) return
        val next = (a.currentIndex + 1) % a.questions.size
        jumpInternal(a, next, saveDraft = true)
    }

    fun jumpTo(index: Int) {
        val a = currentAttempt ?: return
        if (index !in a.questions.indices) return
        jumpInternal(a, index, saveDraft = a.phase == AttemptPhase.RUNNING)
    }

    fun jumpToSubject(subject: JeeSubject) {
        val a = currentAttempt ?: return
        val idx = a.questions.indexOfFirst { it.subject == subject }
        if (idx >= 0) jumpTo(idx)
    }

    fun jumpToSection(subject: JeeSubject, sectionIndex: Int) {
        val a = currentAttempt ?: return
        val idx = a.questions.indexOfFirst { it.subject == subject && it.sectionIndex == sectionIndex }
        if (idx >= 0) jumpTo(idx)
    }

    private fun jumpInternal(base: MockAttempt, targetIndex: Int, saveDraft: Boolean) {
        val updated = base.questions.toMutableList()
        val cur = base.currentIndex
        if (saveDraft && base.phase == AttemptPhase.RUNNING && cur in updated.indices && draftResponse != updated[cur].response) {
            if (draftResponse.isBlank || MockExamEngine.canSaveAnswerInSection(base, cur)) {
                updated[cur] = updated[cur].copy(response = draftResponse, visited = true)
            }
        }
        val reveal = base.phase == AttemptPhase.SUBMITTED
        if (!reveal) {
            updated[targetIndex] = updated[targetIndex].copy(visited = true)
        }
        val next = base.copy(currentIndex = targetIndex, questions = updated)
        if (reveal) {
            currentAttempt = next
        } else {
            commitAttempt(next)
            draftResponse = updated[targetIndex].response
        }
        ensureQuestionLoaded(next, targetIndex, reveal = reveal)
    }

    fun submitExam(autoSubmitted: Boolean = false) {
        val a = currentAttempt ?: return
        if (a.phase == AttemptPhase.SUBMITTED) return
        stopTimer()
        val updated = a.questions.toMutableList()
        val cur = a.currentIndex
        if (cur in updated.indices && draftResponse != updated[cur].response) {
            if (draftResponse.isBlank || MockExamEngine.canSaveAnswerInSection(a, cur)) {
                updated[cur] = updated[cur].copy(response = draftResponse, visited = true)
            }
        }
        val submitted = a.copy(
            phase = AttemptPhase.SUBMITTED,
            submittedAtMs = System.currentTimeMillis(),
            questions = updated,
        )
        currentAttempt = submitted
        resumableAttempt = null

        val newSeen = LinkedHashSet(seenIds).apply {
            updated.forEach { if (it.id.isNotBlank()) add(it.id) }
        }
        val trimmedSeen = if (newSeen.size > MAX_SEEN_IDS) newSeen.toList().takeLast(MAX_SEEN_IDS).toSet() else newSeen
        seenIds = trimmedSeen
        persistSeenAsync(trimmedSeen)

        val nextHistory = (listOf(submitted) + history.filterNot { it.attemptId == submitted.attemptId })
            .take(MAX_HISTORY_ENTRIES)
        history = nextHistory
        scope.launch(Dispatchers.IO) { activeFile.delete() }
        persistHistoryAsync(nextHistory)

        if (autoSubmitted) {
            onMessage?.invoke(appContext.getString(R.string.mock_time_up_submitted))
        }
        if (submitted.questions.isNotEmpty()) {
            ensureQuestionLoaded(submitted, submitted.currentIndex.coerceIn(0, submitted.questions.lastIndex), reveal = true)
        }
        // Automatically harvest keys for any attempted question that wasn't parsed yet.
        if (submitted.questions.any { it.isAnswered && it.answerKey == null }) {
            refreshMissingKeys()
        }
    }

    fun setManualOverride(questionIndex: Int, override: ManualOverride) {
        val a = currentAttempt ?: return
        if (questionIndex !in a.questions.indices) return
        val updated = a.questions.toMutableList()
        updated[questionIndex] = updated[questionIndex].copy(manualOverride = override)
        val next = a.copy(questions = updated)
        commitAttempt(next)
    }

    fun refreshMissingKeys(includeUnattempted: Boolean = false) {
        val a = currentAttempt ?: return
        if (a.phase != AttemptPhase.SUBMITTED || refreshingKeys) return
        val targets = a.questions.mapIndexedNotNull { i, q ->
            val eligible = if (includeUnattempted) true else q.isAnswered
            if (eligible && q.answerKey == null && q.manualOverride == ManualOverride.NONE) i to q else null
        }
        if (targets.isEmpty()) return
        refreshingKeys = true
        keysFetchProgress = 0 to targets.size
        val targetAttemptId = a.attemptId
        val done = AtomicInteger(0)
        refreshKeysJob?.cancel()
        refreshKeysJob = scope.launch {
            try {
                val sem = Semaphore(MAX_CONCURRENT_FETCHES)
                val found = coroutineScope {
                    targets.map { (idx, q) ->
                        async {
                            sem.withPermit {
                                delay(FETCH_PACE_MS)
                                val html = fetchExamSideHtml(q.url, cacheKey = null, allowWebViewFallback = false)
                                val meta = html?.let {
                                    withContext(Dispatchers.Default) { MockExamParser.extractFirstQuestionFromHtml(it, q.kind) }
                                }
                                keysFetchProgress = done.incrementAndGet() to targets.size
                                idx to meta
                            }
                        }
                    }.awaitAll()
                }
                val live = currentAttempt?.takeIf { it.attemptId == targetAttemptId }
                    ?: history.firstOrNull { it.attemptId == targetAttemptId }
                if (live != null) {
                    val updated = live.questions.toMutableList()
                    var count = 0
                    for ((idx, meta) in found) {
                        val key = meta?.answerKey ?: continue
                        if (idx in updated.indices && updated[idx].answerKey == null) {
                            updated[idx] = updated[idx].copy(answerKey = key, keyAutoDetected = true)
                            count++
                        }
                    }
                    if (count > 0) {
                        val merged = live.copy(questions = updated)
                        if (currentAttempt?.attemptId == targetAttemptId) {
                            commitAttempt(merged)
                        } else {
                            val nextHistory = history.map { if (it.attemptId == targetAttemptId) merged else it }
                            history = nextHistory
                            persistHistoryAsync(nextHistory)
                        }
                    }
                }
            } finally {
                refreshingKeys = false
                keysFetchProgress = null
                refreshKeysJob = null
            }
        }
    }

    private fun commitAttempt(next: MockAttempt) {
        currentAttempt = next
        if (next.phase == AttemptPhase.SUBMITTED) {
            val nextHistory = history.map { if (it.attemptId == next.attemptId) next else it }
            history = nextHistory
            persistHistoryAsync(nextHistory)
        } else {
            resumableAttempt = next
            persistActiveAsync(next)
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        persistTickCounter = 0
        timerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                val a = currentAttempt ?: break
                if (a.phase != AttemptPhase.RUNNING) break
                val nextRem = (a.remainingSeconds - 1).coerceAtLeast(0)
                val idx = a.currentIndex
                val updated = a.questions.toMutableList()
                if (idx in updated.indices) {
                    updated[idx] = updated[idx].copy(spentSeconds = updated[idx].spentSeconds + 1)
                }
                val next = a.copy(remainingSeconds = nextRem, questions = updated)
                currentAttempt = next
                resumableAttempt = next
                if (nextRem == 0) {
                    submitExam(autoSubmitted = true)
                    break
                }
                if (++persistTickCounter >= 10) {
                    persistTickCounter = 0
                    persistActiveAsync(next)
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun persistActiveAsync(attempt: MockAttempt) {
        val json = runCatching { MockExamParser.encodeAttempt(attempt).toString() }.getOrNull() ?: return
        scope.launch(Dispatchers.IO) { runCatching { activeFile.writeText(json) } }
    }

    private fun persistHistoryAsync(list: List<MockAttempt>) {
        val json = runCatching { MockExamParser.encodeHistory(list) }.getOrNull() ?: return
        scope.launch(Dispatchers.IO) { runCatching { historyFile.writeText(json) } }
    }

    private fun persistSeenAsync(set: Set<String>) {
        val json = runCatching { JSONArray(set.toList()).toString() }.getOrNull() ?: return
        scope.launch(Dispatchers.IO) { runCatching { seenFile.writeText(json) } }
    }

    // --- Live Exam Mode WebView ---

    internal fun syncTheme(isDark: Boolean, backgroundArgb: Int) {
        if (!nightInvertInitialized) {
            nightInvertInitialized = true
            nightInvert = isDark
        }
        if (darkTheme == isDark && bgArgb == backgroundArgb) return
        darkTheme = isDark
        bgArgb = backgroundArgb
        webView?.let { wv ->
            wv.setBackgroundColor(backgroundArgb)
            applyInvertCss(wv, nightInvert)
        }
    }

    fun toggleNightInvert() {
        nightInvert = !nightInvert
        webView?.let { applyInvertCss(it, nightInvert) }
    }

    fun reloadCurrentQuestion() {
        val a = currentAttempt ?: return
        val idx = a.currentIndex.takeIf { it in a.questions.indices } ?: return
        questionError = null
        loadedUrl = ""
        ensureQuestionLoaded(a, idx, reveal = a.phase == AttemptPhase.SUBMITTED, force = true)
    }

    internal fun acquire(context: Context): Pair<Int, View> {
        val wv = webView ?: runCatching { buildExamWebView(context) }.onFailure {
            webViewAlive = false
            questionLoading = false
            questionError = appContext.getString(R.string.webview_unavailable)
        }.getOrNull()?.also {
            webView = it
            webViewAlive = true
        } ?: return 0 to View(context)
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        wv.visibility = View.VISIBLE
        wv.translationX = 0f
        wv.translationY = 0f
        wv.scaleX = 1f
        wv.scaleY = 1f
        wv.alpha = if (questionReady && questionError == null) 1f else 0f
        wv.onResume()
        val token = ++hostToken
        mainHandler.post {
            if (hostToken != token || webView !== wv) return@post
            currentAttempt?.let { a ->
                if ((a.phase == AttemptPhase.RUNNING || a.phase == AttemptPhase.SUBMITTED) && a.questions.isNotEmpty()) {
                    ensureQuestionLoaded(a, a.currentIndex.coerceIn(0, a.questions.lastIndex), reveal = a.phase == AttemptPhase.SUBMITTED)
                }
            }
        }
        return token to wv
    }

    internal fun release(token: Int) {
        if (token != 0 && hostToken == token) {
            val wv = webView ?: return
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.onPause()
        }
    }

    internal fun ensureQuestionLoaded(attempt: MockAttempt, index: Int, reveal: Boolean, force: Boolean = false) {
        val q = attempt.questions.getOrNull(index) ?: return
        val wv = webView ?: return
        val hideMeta = attempt.hideMetaDuringTest && !reveal
        if (!force && loadedUrl == q.url && questionError == null) {
            if (loadedReveal != reveal || loadedHideMeta != hideMeta || loadedQuestionId != q.id) {
                loadedReveal = reveal
                loadedHideMeta = hideMeta
                loadedQuestionId = q.id
                injectExamMode(wv, reveal, hideMeta)
            } else if (questionReady) {
                wv.alpha = 1f
            }
            return
        }
        loadedUrl = q.url
        loadedReveal = reveal
        loadedHideMeta = hideMeta
        loadedQuestionId = q.id
        questionError = null
        questionLoading = true
        questionReady = false
        revealJob?.cancel()
        // Hide the WebView behind the loading overlay until Exam Mode CSS strips answers & banners.
        wv.alpha = 0f
        wv.loadUrl(q.url)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildExamWebView(context: Context): WebView {
        val wv = WebView(context)
        with(wv.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            setSupportMultipleWindows(false)
        }
        wv.setBackgroundColor(bgArgb)
        wv.alpha = 0f
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(wv, false)
        }
        val bridge = MockExamBridge(
            isTrustedOrigin = {
                val host = runCatching { URI(wv.url.orEmpty()).host }.getOrNull()
                ExamSideUrl.isBrowseHost(host)
            },
            onReady = { payload -> handleQuestionReady(payload) },
            onHtmlCaptured = { token, html -> handleLoaderHtml(token, html) },
        )
        wv.addJavascriptInterface(bridge, BRIDGE_NAME)
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return true
                if (request.isForMainFrame) {
                    val norm = MockExamParser.normalizeExamSideUrl(url)
                    if (norm != null && norm == loadedUrl) return false
                    if (norm != null && request.isRedirect) {
                        loadedUrl = norm
                        return false
                    }
                    // During a live mock, keep navigation locked to the active question URL so accidental taps can't browse away.
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                questionLoading = true
                questionReady = false
                view?.alpha = 0f
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val target = view ?: return
                applyInvertCss(target, nightInvert)
                injectExamMode(target, loadedReveal, loadedHideMeta)
                revealJob?.cancel()
                revealJob = scope.launch {
                    delay(REVEAL_FALLBACK_DELAY_MS)
                    if (!questionReady && questionError == null) {
                        injectExamMode(target, loadedReveal, loadedHideMeta)
                        questionLoading = false
                        questionReady = true
                        target.alpha = 1f
                    }
                }
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    revealJob?.cancel()
                    questionLoading = false
                    questionReady = false
                    questionError = error?.description?.toString()?.takeIf { it.isNotBlank() } ?: ""
                }
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                if (view === webView) {
                    revealJob?.cancel()
                    webView = null
                    webViewAlive = false
                    questionLoading = false
                    questionReady = false
                    loadedUrl = ""
                    questionError = appContext.getString(R.string.webview_crashed)
                    (view?.parent as? ViewGroup)?.removeView(view)
                    runCatching { view?.destroy() }
                    hostToken++
                    viewGeneration++
                    return true
                }
                return false
            }
        }
        return wv
    }

    private fun handleQuestionReady(payloadJson: String) {
        revealJob?.cancel()
        val a = currentAttempt
        val parsed = runCatching { JSONObject(payloadJson) }.getOrNull()
        if (a != null && parsed != null) {
            val badge = parsed.optString("badge")
            val answerText = parsed.optString("answer")
            val explanationText = parsed.optString("explanation")
            val domOpts = ArrayList<String>()
            parsed.optJSONArray("options")?.let { arr ->
                for (i in 0 until arr.length()) domOpts.add(arr.optString(i))
            }
            val idx = a.questions.indexOfFirst { it.id == loadedQuestionId }.takeIf { it >= 0 } ?: a.currentIndex
            val q = a.questions.getOrNull(idx)
            if (q != null) {
                var updatedQ = q
                var changed = false
                // Refine kind & marking automatically for year-wise past-paper questions (`paperSlug:qid`) whose live badge is now known.
                if (':' in q.id) {
                    val detectedKind = MockExamParser.detectKindFromBadge(badge)
                    if (detectedKind != null && detectedKind != q.kind && !(q.kind == QuestionKind.MATCH_LIST && detectedKind == QuestionKind.SINGLE_MCQ)) {
                        val isAdv = a.exam == JeeExam.ADVANCED
                        val pair = MockExamParser.detectMarkingFromBadge(badge)
                        val newMarking = when {
                            isAdv && detectedKind == QuestionKind.MULTI_MCQ ->
                                if (pair != null && pair.second == -2) MarkingScheme.ADV_MULTI_2025 else MarkingScheme.ADV_MULTI_2026
                            pair != null -> MarkingScheme(pair.first, pair.second)
                            isAdv && detectedKind == QuestionKind.NUMERICAL -> MarkingScheme.ADV_NUMERICAL
                            isAdv -> MarkingScheme.ADV_SINGLE
                            else -> MarkingScheme.MAIN_STANDARD
                        }
                        updatedQ = updatedQ.copy(
                            kind = detectedKind,
                            sectionTitle = detectedKind.label,
                            marking = newMarking,
                        )
                        if (idx == a.currentIndex && updatedQ.response.isBlank) {
                            draftResponse = UserResponse()
                        }
                        changed = true
                    }
                }
                if (updatedQ.answerKey == null) {
                    val key = MockExamParser.parseAnswerKey(updatedQ.kind, domOpts, answerText, explanationText)
                    if (key != null) {
                        updatedQ = updatedQ.copy(answerKey = key, keyAutoDetected = true)
                        changed = true
                    }
                }
                if (changed) {
                    val list = a.questions.toMutableList()
                    list[idx] = updatedQ
                    commitAttempt(a.copy(questions = list))
                }
            }
        }
        questionLoading = false
        questionReady = true
        webView?.let { wv ->
            wv.scrollTo(0, 0)
            wv.alpha = 1f
        }
    }

    private fun injectExamMode(wv: WebView, revealSolution: Boolean, hideMeta: Boolean) {
        val script = "($EXAM_MODE_JS)(${if (revealSolution) "true" else "false"}, ${if (hideMeta) "true" else "false"});"
        wv.evaluateJavascript(script, null)
    }

    private fun applyInvertCss(wv: WebView, enabled: Boolean) {
        val js = if (enabled) {
            "(function(){var id='$INVERT_STYLE_ID';if(document.getElementById(id))return;var s=document.createElement('style');s.id=id;s.textContent='html{filter:invert(0.92) hue-rotate(180deg)!important;background:#fff!important;}video,picture{filter:invert(1) hue-rotate(180deg)!important;}';(document.head||document.documentElement).appendChild(s);})();"
        } else {
            "(function(){var e=document.getElementById('$INVERT_STYLE_ID');if(e)e.remove();})();"
        }
        wv.evaluateJavascript(js, null)
    }

    // --- Polite HTTP fetch + 24h disk cache + offscreen WebView fallback ---

    private fun chapterCacheFile(key: String): File {
        val safe = key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(cacheDir, "ch_$safe.json")
    }

    private suspend fun readCachedChapterIndex(key: String): List<IndexedPyq>? = withContext(Dispatchers.IO) {
        val f = chapterCacheFile(key)
        if (!f.isFile) return@withContext null
        MockExamParser.decodeIndexCache(f.readText(), System.currentTimeMillis(), INDEX_CACHE_TTL_MS)
    }

    private suspend fun writeCachedChapterIndex(key: String, items: List<IndexedPyq>) = withContext(Dispatchers.IO) {
        runCatching {
            chapterCacheFile(key).writeText(MockExamParser.encodeIndexCache(System.currentTimeMillis(), items))
        }
    }

    private suspend fun fetchExamSideHtml(
        url: String,
        cacheKey: String?,
        forceRefresh: Boolean = false,
        allowWebViewFallback: Boolean = true,
    ): String? {
        if (cacheKey != null && !forceRefresh) {
            val cached = withContext(Dispatchers.IO) {
                val f = File(cacheDir, "html_${cacheKey.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.txt")
                if (f.isFile && System.currentTimeMillis() - f.lastModified() <= INDEX_CACHE_TTL_MS) {
                    runCatching { f.readText() }.getOrNull()
                } else {
                    null
                }
            }
            if (!cached.isNullOrBlank()) return cached
        }

        val httpHtml = withContext(Dispatchers.IO) { httpGetExamSide(url) }
        val resolved = if (httpHtml != null && !looksLikeChallenge(httpHtml)) {
            httpHtml
        } else if (allowWebViewFallback) {
            fetchViaOffscreenWebView(url)
        } else {
            null
        }

        if (resolved != null && cacheKey != null) {
            withContext(Dispatchers.IO) {
                val f = File(cacheDir, "html_${cacheKey.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.txt")
                runCatching { f.writeText(resolved) }
            }
        }
        return resolved
    }

    private fun looksLikeChallenge(html: String): Boolean {
        val head = if (html.length > 6000) html.substring(0, 6000) else html
        val lower = head.lowercase(Locale.US)
        return ("just a moment" in lower && "cloudflare" in lower) || "cf-browser-verification" in lower
    }

    private fun httpGetExamSide(initialUrl: String): String? {
        val ua = runCatching { WebSettings.getDefaultUserAgent(appContext) }.getOrNull()
            ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
        var current = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            val uri = runCatching { URI(current) }.getOrNull() ?: return null
            if (!uri.scheme.equals("https", true) || !ExamSideUrl.isBrowseHost(uri.host)) return null
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", ua)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                    if (ExamSideUrl.shouldSendCookiesTo(uri.host)) {
                        val cookie = runCatching { CookieManager.getInstance().getCookie(current) }.getOrNull()
                        if (!cookie.isNullOrBlank()) setRequestProperty("Cookie", cookie)
                    }
                }
                val code = conn.responseCode
                if (code in 301..308 && code != 304) {
                    val loc = conn.getHeaderField("Location") ?: return null
                    current = runCatching { uri.resolve(loc).toString() }.getOrNull() ?: return null
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) return null
                val bytes = conn.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_HTML_BYTES) break
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
                return String(bytes, Charsets.UTF_8)
            } catch (_: Exception) {
                return null
            } finally {
                conn?.disconnect()
            }
        }
        return null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun fetchViaOffscreenWebView(url: String): String? = webViewFetchMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
        val token = loaderTokenSeq.incrementAndGet()
        val deferred = CompletableDeferred<String?>()
        loaderPending?.second?.cancel()
        loaderPending = token to deferred

        val wv = loaderWebView ?: runCatching {
            val created = WebView(appContext)
            with(created.settings) {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = false
                blockNetworkImage = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            val bridge = MockExamBridge(
                isTrustedOrigin = {
                    val host = runCatching { URI(created.url.orEmpty()).host }.getOrNull()
                    ExamSideUrl.isBrowseHost(host)
                },
                onReady = {},
                onHtmlCaptured = { t, html -> handleLoaderHtml(t, html) },
            )
            created.addJavascriptInterface(bridge, BRIDGE_NAME)
            created.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                    val activeToken = loaderPending?.first ?: return
                    val js = "(function(){try{window.$BRIDGE_NAME.onPageHtml($activeToken,document.documentElement?document.documentElement.outerHTML:'');}catch(e){window.$BRIDGE_NAME.onPageHtml($activeToken,'');}})();"
                    view?.evaluateJavascript(js, null)
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) {
                        loaderPending?.second?.complete(null)
                    }
                }

                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    loaderPending?.second?.complete(null)
                    loaderWebView = null
                    runCatching { view?.destroy() }
                    return true
                }
            }
            created
        }.getOrNull()?.also { loaderWebView = it } ?: return@withContext null

        wv.onResume()
        wv.loadUrl(url)
        val html = withTimeoutOrNull(WEBVIEW_FETCH_TIMEOUT_MS) { deferred.await() }
        wv.stopLoading()
        wv.onPause()
        html?.takeIf { it.isNotBlank() && !looksLikeChallenge(it) }
        }
    }

    private fun handleLoaderHtml(token: Int, html: String) {
        val pending = loaderPending
        if (pending != null && pending.first == token) {
            loaderPending = null
            pending.second.complete(html.takeIf { it.isNotBlank() })
        }
    }

    fun destroy() {
        stopTimer()
        buildJob?.cancel()
        refreshKeysJob?.cancel()
        revealJob?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        currentAttempt?.takeIf { it.phase == AttemptPhase.RUNNING || it.phase == AttemptPhase.PAUSED }?.let { a ->
            val paused = if (a.phase == AttemptPhase.RUNNING) a.copy(phase = AttemptPhase.PAUSED) else a
            runCatching { activeFile.writeText(MockExamParser.encodeAttempt(paused).toString()) }
        }
        scope.cancel()
        webView?.let { wv ->
            wv.stopLoading()
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        webView = null
        loaderWebView?.let { wv ->
            wv.stopLoading()
            wv.destroy()
        }
        loaderWebView = null
        webViewAlive = false
        onMessage = null
    }
}

/**
 * Pure ES5 script (no dollar signs so Kotlin raw strings never interpolate) that isolates question
 * #1 on a live `questions.examside.com` page, strips site chrome & promo banners, hides answer
 * keys and explanations during an active test (`reveal = false`), and reports extracted key signals
 * back to [MockExamBridge.onQuestionReady].
 */
private val EXAM_MODE_JS = """
function(reveal, hideMeta) {
  try {
    var root = document.documentElement;
    var styleId = 'nitepad-mock-exam-style';
    var styleEl = document.getElementById(styleId);
    if (!styleEl) {
      styleEl = document.createElement('style');
      styleEl.id = styleId;
      styleEl.textContent = [
        'html, body { margin: 0 !important; padding: 0 !important; background: #ffffff !important; overflow-x: hidden !important; }',
        '.nitepad-mock-hidden { display: none !important; }',
        'html.nitepad-exam-locked .nitepad-exam-spoiler { display: none !important; }',
        'html.nitepad-exam-locked .nitepad-exam-nolick { pointer-events: none !important; user-select: text !important; }',
        'header, nav, footer, aside { display: none !important; }',
        '.nitepad-mock-card { max-width: 100% !important; width: 100% !important; margin: 0 !important; padding: 14px 16px 24px 16px !important; box-shadow: none !important; border: none !important; }',
        '.nitepad-mock-card img { max-width: 100% !important; height: auto !important; }',
        '.nitepad-mock-card table { max-width: 100% !important; overflow-x: auto !important; display: block !important; }'
      ].join('\n');
      (document.head || root).appendChild(styleEl);
    }

    if (reveal) {
      root.classList.remove('nitepad-exam-locked');
    } else {
      root.classList.add('nitepad-exam-locked');
    }

    var badgeRe = /(MCQ\s*\((?:Single|More than One|Multiple)[^)]*\)|Numerical|Integer)\s*(?:\+\s*\d+\s*[-−–]\s*\d+)?/i;
    var metaRe = /^(?:JEE\s+(?:Main|Advanced)|IIT[- ]JEE)\s+(?:19|20)\d{2}/i;
    var promoRe = /(Ultimate Online Test Series|Transform Your JEE|Plans start at|Start free trial|Check Out)/i;

    function clearClass(cls) {
      var list = document.querySelectorAll('.' + cls);
      for (var i = 0; i < list.length; i++) list[i].classList.remove(cls);
    }
    clearClass('nitepad-mock-hidden');
    clearClass('nitepad-exam-spoiler');
    clearClass('nitepad-exam-nolick');
    clearClass('nitepad-mock-card');

    function normText(el) {
      return (el && (el.innerText || el.textContent) || '').replace(/\s+/g, ' ').trim();
    }

    function countBadges(el) {
      var t = normText(el);
      var m = t.match(/MCQ\s*\((?:Single|More than One|Multiple)[^)]*\)|Numerical\s*\+\s*\d+/gi);
      return m ? m.length : 0;
    }

    var firstBadgeEl = null;
    var badgeText = '';
    var allEls = document.body ? document.body.querySelectorAll('div, span, p') : [];
    for (var i = 0; i < allEls.length; i++) {
      var el = allEls[i];
      if (el.children.length > 4) continue;
      var txt = normText(el);
      if (txt.length >= 6 && txt.length <= 72 && badgeRe.test(txt)) {
        firstBadgeEl = el;
        badgeText = txt;
        break;
      }
    }

    var card = null;
    if (firstBadgeEl) {
      var cur = firstBadgeEl.parentElement;
      while (cur && cur !== document.body) {
        var c = countBadges(cur);
        var len = normText(cur).length;
        if ((c === 1 || (c === 0 && cur.contains(firstBadgeEl))) && len >= 80 && len <= 22000) {
          card = cur;
        } else if (c > 1) {
          break;
        }
        cur = cur.parentElement;
      }
    }

    if (card) {
      card.classList.add('nitepad-mock-card');
      var walk = card;
      while (walk && walk !== document.body && walk.parentElement) {
        var parent = walk.parentElement;
        var kids = parent.children;
        for (var k = 0; k < kids.length; k++) {
          if (kids[k] !== walk) {
            kids[k].classList.add('nitepad-mock-hidden');
          }
        }
        parent.style.margin = '0';
        parent.style.padding = '0';
        parent.style.maxWidth = '100%';
        walk = parent;
      }
    }

    var scopeEl = card || document.body;
    var answerText = '';
    var explanationText = '';
    var domOptions = [];

    if (scopeEl) {
      var links = scopeEl.querySelectorAll('a[href*="room.examgoal.com"], a[href*="promotion_banner"]');
      for (var l = 0; l < links.length; l++) {
        var best = links[l];
        var box = links[l].parentElement;
        while (box && box !== scopeEl && box !== card && (!firstBadgeEl || !box.contains(firstBadgeEl)) && normText(box).length < 700) {
          best = box;
          box = box.parentElement;
        }
        best.classList.add('nitepad-mock-hidden');
      }

      var blocks = scopeEl.querySelectorAll('section, article, div, aside');
      for (var b = 0; b < blocks.length; b++) {
        var blk = blocks[b];
        if (blk === card || (firstBadgeEl && blk.contains(firstBadgeEl))) continue;
        var bt = normText(blk);
        if (bt.length > 0 && bt.length < 750 && promoRe.test(bt)) {
          blk.classList.add('nitepad-mock-hidden');
        }
      }

      var headings = scopeEl.querySelectorAll('h1, h2, h3, h4, h5');
      for (var h = 0; h < headings.length; h++) {
        var hd = headings[h];
        var ht = normText(hd).toLowerCase();
        if (ht === 'answer' || ht === 'correct answer' || ht === 'explanation' || ht === 'solution') {
          var sectionBox = hd.parentElement;
          var collected = '';
          if (sectionBox && sectionBox !== scopeEl && (!firstBadgeEl || !sectionBox.contains(firstBadgeEl)) && normText(sectionBox).length < 16000) {
            sectionBox.classList.add('nitepad-exam-spoiler');
            collected = normText(sectionBox);
          } else {
            hd.classList.add('nitepad-exam-spoiler');
            var sib = hd.nextElementSibling;
            while (sib) {
              var st = normText(sib);
              if (/^(answer|explanation|solution)/i.test(st) || badgeRe.test(st)) break;
              sib.classList.add('nitepad-exam-spoiler');
              collected += ' ' + st;
              sib = sib.nextElementSibling;
            }
          }
          if (ht.indexOf('answer') !== -1 && !answerText) answerText = collected;
          if ((ht === 'explanation' || ht === 'solution') && !explanationText) explanationText = collected;
        }
      }

      var seenOpt = {};
      var optNodes = scopeEl.querySelectorAll('button, label, li, [role="radio"], [role="checkbox"], [data-option], [data-correct]');
      var visibleCorrectOpts = [];
      for (var o = 0; o < optNodes.length; o++) {
        var on = optNodes[o];
        if (on.closest && on.closest('.nitepad-exam-spoiler')) continue;
        var ot = normText(on);
        if (ot.length < 1 || ot.length > 900) continue;
        var lead = ot.match(/^([A-D])(?:\s|\)|\.|:)/);
        var letter = lead ? lead[1] : (ot.length === 1 && /[A-D]/.test(ot) ? ot : null);
        if (!letter && on.getAttribute) {
          var attr = (on.getAttribute('data-option') || on.getAttribute('value') || '').toUpperCase();
          if (/^[A-D]$/.test(attr)) letter = attr;
        }
        if (letter) {
          if (!reveal) on.classList.add('nitepad-exam-nolick');
          var isMarked = on.getAttribute('data-correct') === 'true' ||
            on.getAttribute('data-is-correct') === 'true' ||
            on.getAttribute('aria-checked') === 'true';
          if (isMarked && !seenOpt[letter]) {
            seenOpt[letter] = true;
            visibleCorrectOpts.push(letter);
          }
        }
      }
      if (visibleCorrectOpts.length >= 1 && visibleCorrectOpts.length <= 4) {
        domOptions = visibleCorrectOpts;
      }

      var inputs = scopeEl.querySelectorAll('input, textarea');
      for (var ip = 0; ip < inputs.length; ip++) {
        var inp = inputs[ip];
        var wrap = inp.closest ? (inp.closest('form') || inp.parentElement) : inp.parentElement;
        (wrap && wrap !== scopeEl ? wrap : inp).classList.add('nitepad-exam-spoiler');
      }

      var micro = scopeEl.querySelectorAll('span, div, p');
      for (var m = 0; m < micro.length; m++) {
        var me = micro[m];
        if (me.children.length > 2) continue;
        var mt = normText(me);
        if (mt === 'Correct' || mt === 'Incorrect' || mt === 'Your answer' || mt === 'Your answer —' || mt === 'Your answer—') {
          me.classList.add('nitepad-exam-spoiler');
        } else if (hideMeta && !reveal && metaRe.test(mt) && mt.length <= 90) {
          me.classList.add('nitepad-exam-spoiler');
        }
      }
    }

    var payload = JSON.stringify({
      isolated: !!card,
      badge: badgeText.slice(0, 120),
      answer: answerText.slice(0, 500),
      explanation: explanationText.slice(-1400),
      options: domOptions
    });
    if (window.NitepadMock && window.NitepadMock.onQuestionReady) {
      window.NitepadMock.onQuestionReady(payload);
    }
  } catch (err) {
    try {
      if (window.NitepadMock && window.NitepadMock.onQuestionReady) {
        window.NitepadMock.onQuestionReady(JSON.stringify({ isolated: false, badge: '', answer: '', explanation: '', options: [] }));
      }
    } catch (e2) {}
  }
}
""".trimIndent()
