package com.xnotes.ui.mock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.ActionMode
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xnotes.R
import com.xnotes.platform.QuickSearchGuard
import com.xnotes.ui.ExamSideUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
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
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStreamReader
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream

private const val BRIDGE_NAME = "NitepadMock"
private const val INDEX_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
private const val MAX_HISTORY_ENTRIES = 40
private const val MAX_SEEN_IDS = 5000
private const val MAX_CACHE_FILE_BYTES = 2L * 1024L * 1024L
private const val MAX_BRIDGE_PAYLOAD_CHARS = 262_144
private const val MAX_REDIRECTS = 4
private const val FULL_SYLLABUS_CHAPTERS_PER_SUBJECT = 10
private const val FULL_SYLLABUS_RESERVE_PER_SUBJECT = 6
private const val FULL_SYLLABUS_MIN_CHAPTERS_BEFORE_EARLY_STOP = 5
private const val FULL_SYLLABUS_WEBVIEW_CAP_PER_SUBJECT = 4
private const val MAX_CONCURRENT_FETCHES = 2
private const val MAX_CONSECUTIVE_WEBVIEW_FAILURES = 3
private const val FETCH_PACE_MS = 80L
private const val RATE_LIMIT_BACKOFF_MS = 700L
private const val REVEAL_FALLBACK_DELAY_MS = 2400L
private const val REVEAL_HARD_TIMEOUT_MS = 3200L
private const val MAX_ISOLATION_RETRIES = 4
private const val CLOCK_JUMP_THRESHOLD_MS = 15_000L
private const val WEBVIEW_FETCH_TIMEOUT_MS = 10_000L
private const val INVERT_STYLE_ID = "nitepad-mock-invert"
private const val LOG_TAG = "MockExamSession"
private const val HTTP_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private sealed class StreamFetchResult<out T> {
    data class Ok<T>(val data: T) : StreamFetchResult<T>()
    data object Challenge : StreamFetchResult<Nothing>()
    data object RateLimited : StreamFetchResult<Nothing>()
    data object Failed : StreamFetchResult<Nothing>()
}

private enum class LoaderExtractMode {
    CHAPTER,
    PAPER,
    YEAR_INDEX,
}

/**
 * Origin-checked JavaScript bridge exposed strictly to the mock-exam [WebView].
 * Kept via ProGuard rule in `app/proguard-rules.pro`.
 */
class MockExamBridge(
    private val isTrustedOrigin: () -> Boolean,
    private val onReady: (String) -> Unit,
    private val onHtmlCaptured: (Int, String) -> Unit,
    private val onSecurity: (String, String) -> Unit = { _, _ -> },
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onQuestionReady(payloadJson: String) {
        if (payloadJson.length > MAX_BRIDGE_PAYLOAD_CHARS) return
        main.post {
            runCatching { if (isTrustedOrigin()) onReady(payloadJson) }
        }
    }

    @JavascriptInterface
    fun onPageHtml(token: Int, payload: String) {
        // Always resolve the pending deferred so the loader never stalls until timeout.
        val safe = if (payload.length > MAX_BRIDGE_PAYLOAD_CHARS) "" else payload
        main.post {
            runCatching { onHtmlCaptured(token, if (isTrustedOrigin()) safe else "") }
        }
    }

    @JavascriptInterface
    fun onSecurityEvent(kindId: String, detail: String) {
        val safeKind = kindId.take(40)
        val safeDetail = detail.take(180)
        main.post {
            runCatching { if (isTrustedOrigin()) onSecurity(safeKind, safeDetail) }
        }
    }
}

/** [WebView] subclass that suppresses Android's floating Copy/Share/Search action mode while an exam is locked. */
private class ProtectedExamWebView(context: Context) : WebView(context) {
    @Volatile
    var examLocked: Boolean = false

    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? =
        if (examLocked) null else super.startActionMode(callback)

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? =
        if (examLocked) null else super.startActionMode(callback, type)
}

/**
 * Holds mock-test configuration, active attempt state, countdown timer, history persistence,
 * memory-safe streaming ExamSIDE index fetching (with 24h JSON disk cache and lightweight compact-DOM
 * WebView fallback), and a single reusable spoiler-free Exam Mode [WebView] shared across
 * full-screen and split-screen rough-work mode.
 */
@Stable
class MockExamSession(context: Context) {
    private val appContext = context.applicationContext
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w(LOG_TAG, "Unhandled mock exam coroutine error", throwable)
        mainHandler.post {
            buildProgress = null
            buildJob = null
            loadingPapers = false
            refreshingKeys = false
            keysFetchProgress = null
            if (buildError == null) {
                buildError = appContext.getString(R.string.mock_err_unexpected)
            }
            destroyLoaderWebView()
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private val storeDir = File(appContext.filesDir, "mock_tests").apply { mkdirs() }
    private val cacheDir = File(appContext.cacheDir, "mock_index").apply { mkdirs() }
    private val activeFile = File(storeDir, "active.json")
    private val historyFile = File(storeDir, "history.json")
    private val seenFile = File(storeDir, "seen.json")
    private val prefs = appContext.getSharedPreferences("mock_tests_prefs", Context.MODE_PRIVATE)

    internal var themeStyle by mutableStateOf(MockThemeStyle.fromId(prefs.getString("theme_style", null)))
        private set

    internal fun setThemeStyle(style: MockThemeStyle) {
        if (themeStyle == style) return
        themeStyle = style
        runCatching { prefs.edit().putString("theme_style", style.id).apply() }
    }

    internal fun toggleThemeStyle() {
        setThemeStyle(themeStyle.next())
    }

    var config by mutableStateOf(MockConfig())
        private set

    var focusSubjectHint by mutableStateOf<JeeSubject?>(null)
        private set

    fun clearFocusSubjectHint() {
        focusSubjectHint = null
    }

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
    var buildNeedsVerification by mutableStateOf(false)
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
    var questionIsolationFailed by mutableStateOf(false)
        private set
    var questionNeedsChallenge by mutableStateOf(false)
        private set
    var nightInvert by mutableStateOf(false)
        private set
    internal var viewGeneration by mutableIntStateOf(0)
        private set
    internal var webViewAlive by mutableStateOf(false)
        private set

    // --- Exam Shield / anti-automation integrity state ---
    var securitySnapshot by mutableStateOf(EnvironmentSnapshot.EMPTY)
        private set
    var pendingHumanChallenge by mutableStateOf<HumanChallenge?>(null)
        private set
    var activeIntegrity by mutableStateOf(IntegrityReport.EMPTY)
        private set

    val isActivelyRunning: Boolean
        get() = currentAttempt?.phase == AttemptPhase.RUNNING

    val isSecurityLocked: Boolean
        get() = currentAttempt?.phase.let { it == AttemptPhase.RUNNING || it == AttemptPhase.PAUSED } == true

    private var webView: WebView? = null
    private var loaderWebView: WebView? = null
    private val webViewFetchMutex = Mutex()
    private var loaderTokenSeq = AtomicInteger(1)
    private var loaderExtractMode = LoaderExtractMode.CHAPTER
    private var loaderPaperPrefix = ""
    private var loaderExamSlug = "jee-main"
    private var loaderPending: Pair<Int, CompletableDeferred<String?>>? = null
    private var hostToken = 0
    private var loadSeq = 0
    private var loadedUrl: String = ""
    private var loadedReveal: Boolean = false
    private var loadedHideMeta: Boolean = true
    private var loadedQuestionId: String = ""
    private var darkTheme = true
    private var bgArgb = 0xFF000000.toInt()
    private var webTint = MockWebTint.NONE
    private var nightInvertInitialized = false
    private var isolationRetryCount = 0

    private var ledger: IntegrityLedger? = null
    private var questionShownAtMs: Long = 0L
    private var lastMultiWindow: Boolean = false
    private var lastInPip: Boolean = false
    private var lastTickElapsedRtMs: Long = 0L
    private var lastTickWallMs: Long = 0L
    private var challengeNonce: Long = 0L
    private var securityTickCounter = 0

    private val mainHandler = Handler(Looper.getMainLooper())
    private var timerJob: Job? = null
    private var buildJob: Job? = null
    private var refreshKeysJob: Job? = null
    private var revealJob: Job? = null
    private var isolationRetryJob: Job? = null
    private var hydrationGuardJob: Job? = null
    private var persistTickCounter = 0

    internal var onMessage: ((String) -> Unit)? = null

    init {
        loadPersistedState()
    }

    private fun loadPersistedState() {
        scope.launch(Dispatchers.IO) {
            // Reclaim any legacy raw-HTML or v1 cache files left by older app versions.
            runCatching {
                cacheDir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("html_") || f.name.startsWith("ch_")) f.delete()
                }
            }
            val savedActive = runCatching {
                readBoundedText(activeFile)?.let { MockExamParser.decodeAttempt(JSONObject(it)) }
            }.getOrNull()?.takeIf { it.phase != AttemptPhase.SUBMITTED && it.questions.isNotEmpty() }

            val savedHistory = runCatching {
                readBoundedText(historyFile)?.let { MockExamParser.decodeHistory(it) } ?: emptyList()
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
        buildNeedsVerification = false
        config = transform(config)
    }

    fun selectExam(exam: JeeExam) {
        selectExamAndMode(exam, config.mode)
    }

    fun selectExamAndMode(exam: JeeExam, mode: MockSourceMode) {
        val pattern = if (config.exam == exam) config.pattern else ExamPatterns.defaultFor(exam)
        val sameExam = config.exam == exam
        buildError = null
        buildNeedsVerification = false
        config = config.copy(
            exam = exam,
            mode = mode,
            pattern = pattern,
            selectedChapterKeys = if (sameExam) config.selectedChapterKeys else emptySet(),
            selectedPaper = if (sameExam) config.selectedPaper else null,
            includeOutOfSyllabus = if (sameExam) config.includeOutOfSyllabus else false,
            // Custom counts/timer apply only inside Custom Chapters; never leak a shorter drill
            // (e.g. 45 Q / 110 min) back into Full Syllabus or across exams.
            useCustomCounts = if (sameExam && mode == MockSourceMode.CUSTOM_CHAPTERS) config.useCustomCounts else false,
            customSinglePerSubject = if (sameExam) config.customSinglePerSubject else if (exam == JeeExam.MAIN) 10 else 4,
            customMultiPerSubject = if (sameExam) config.customMultiPerSubject else if (exam == JeeExam.MAIN) 0 else 4,
            customNumericalPerSubject = if (sameExam) config.customNumericalPerSubject else if (exam == JeeExam.MAIN) 5 else 4,
            customMatchPerSubject = if (sameExam) config.customMatchPerSubject else 0,
            customDurationMinutes = if (sameExam) config.customDurationMinutes else MockExamEngine.recommendedDurationMinutes(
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
                val cached = if (!force) readCachedPapers(exam) else null
                val parsed: List<PastPaperRef>? = if (!cached.isNullOrEmpty()) {
                    cached
                } else {
                    val outcome = withContext(Dispatchers.IO) {
                        streamExamSide(exam.yearWiseIndexUrl) { r -> MockExamParser.parseYearWiseIndexStream(r, exam) }
                    }
                    when (outcome) {
                        is StreamFetchResult.Ok -> outcome.data.takeIf { it.isNotEmpty() }
                        is StreamFetchResult.Challenge -> {
                            val json = fetchCompactJsonViaWebView(
                                url = exam.yearWiseIndexUrl,
                                mode = LoaderExtractMode.YEAR_INDEX,
                                examSlug = exam.slug,
                            )
                            json?.takeIf { it != "CF" }?.let {
                                withContext(Dispatchers.Default) { MockExamParser.parseExtractedYearIndexJson(it, exam) }
                            }?.takeIf { it.isNotEmpty() }
                        }
                        is StreamFetchResult.Failed, is StreamFetchResult.RateLimited -> null
                    }?.also { writeCachedPapers(exam, it) }
                }
                if (!parsed.isNullOrEmpty()) {
                    val merged = LinkedHashMap<String, PastPaperRef>()
                    for (p in parsed) merged[p.slug] = p
                    for (p in MockSyllabus.seededPapersFor(exam)) merged.putIfAbsent(p.slug, p)
                    val list = merged.values.sortedWith(compareByDescending<PastPaperRef> { it.year })
                    if (exam == JeeExam.MAIN) papersMain = list else papersAdvanced = list
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep seeded papers visible if network/parser fails.
            } finally {
                loadingPapers = false
                if (buildJob == null) destroyLoaderWebView()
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
        focusSubjectHint = subject
        focusWeakChapters(exam, chosen)
    }

    fun cancelBuild() {
        buildJob?.cancel()
        buildJob = null
        buildProgress = null
        destroyLoaderWebView()
    }

    fun startBuild(overridePaper: PastPaperRef? = null) {
        buildJob?.cancel()
        buildError = null
        buildNeedsVerification = false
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
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: OutOfMemoryError) {
                buildError = appContext.getString(R.string.mock_err_low_memory)
            } catch (t: Throwable) {
                Log.w(LOG_TAG, "Failed to build mock test (mode=${snap.mode}, exam=${snap.exam})", t)
                if (buildError == null) {
                    buildError = appContext.getString(R.string.mock_err_unexpected)
                }
            } finally {
                buildProgress = null
                buildJob = null
                if (!loadingPapers) destroyLoaderWebView()
            }
        }
    }

    private suspend fun buildPastPaper(snap: MockConfig, paper: PastPaperRef) {
        buildProgress = BuildProgress(0, 1, paper.title, stage = "Loading paper…")
        val cacheKey = "paper_${paper.exam.id}_${paper.slug}"
        val cached = readCachedIndexByFileKey(cacheKey)
        var sawChallenge = false
        val items: List<IndexedPyq>? = if (!cached.isNullOrEmpty()) {
            cached
        } else {
            val outcome = withContext(Dispatchers.IO) {
                streamExamSide(paper.url) { r -> MockExamParser.parseYearWisePaperStream(r, paper) }
            }
            when (outcome) {
                is StreamFetchResult.Ok -> outcome.data
                is StreamFetchResult.Challenge -> {
                    sawChallenge = true
                    buildProgress = BuildProgress(0, 1, paper.title, stage = "Verifying with ExamSIDE…")
                    val json = fetchCompactJsonViaWebView(
                        url = paper.url,
                        mode = LoaderExtractMode.PAPER,
                        paperPrefix = "/past-years/year-wise/jee/${paper.exam.slug}/${paper.slug}/",
                    )
                    if (json != null && json != "CF") {
                        sawChallenge = false
                        withContext(Dispatchers.Default) { MockExamParser.parseExtractedPaperLinksJson(json, paper) }
                    } else {
                        null
                    }
                }
                is StreamFetchResult.RateLimited -> {
                    delay(RATE_LIMIT_BACKOFF_MS)
                    when (
                        val retry = withContext(Dispatchers.IO) {
                            streamExamSide(paper.url) { r -> MockExamParser.parseYearWisePaperStream(r, paper) }
                        }
                    ) {
                        is StreamFetchResult.Ok -> retry.data
                        else -> null
                    }
                }
                is StreamFetchResult.Failed -> null
            }?.also { if (it.isNotEmpty()) writeCachedIndexByFileKey(cacheKey, it) }
        }
        if (items == null) {
            buildNeedsVerification = sawChallenge
            buildError = appContext.getString(if (sawChallenge) R.string.mock_err_verify_examside else R.string.mock_err_network)
            return
        }
        if (items.isEmpty()) {
            buildError = appContext.getString(R.string.mock_err_no_questions)
            return
        }
        buildProgress = BuildProgress(1, 1, paper.title, stage = "Assembling paper…", collectedCount = items.size)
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
                difficulty = DifficultyLevel.NORMAL,
            ),
        )
    }

    private suspend fun buildChapterMock(snap: MockConfig) {
        val targetChapters = MockExamEngine.resolveTargetChapters(snap)
        if (targetChapters.isEmpty()) {
            buildError = appContext.getString(R.string.mock_err_pick_chapters)
            return
        }
        val rawSelected = if (snap.mode == MockSourceMode.FULL_SYLLABUS) {
            MockSyllabus.chooseChaptersToFetch(targetChapters, FULL_SYLLABUS_CHAPTERS_PER_SUBJECT, snap.samplingMode)
        } else {
            targetChapters
        }
        // Interleave [P1, C1, M1, P2, C2, M2, ...] so every subject progresses together and early-stop stays balanced.
        val interleaved = interleaveBySubject(rawSelected)
        val sections = MockExamEngine.resolveSections(snap)

        val pool = ConcurrentHashMap<String, List<IndexedPyq>>()
        val fetchedPerSubject = ConcurrentHashMap<JeeSubject, AtomicInteger>()
        val collectedTotal = AtomicInteger(0)
        val failedCount = AtomicInteger(0)
        val doneCount = AtomicInteger(0)
        val consecutiveWebViewFails = AtomicInteger(0)
        val abortChallenge = AtomicBoolean(false)
        val useWebViewFallback = AtomicBoolean(false)
        val anyChallenge = AtomicBoolean(false)

        // Step 1: Read cached chapters first (instant, zero network).
        val uncached = ArrayList<SyllabusChapter>(interleaved.size)
        for (ch in interleaved) {
            val cached = readCachedChapterIndex(ch.key)
            if (cached != null && cached.isNotEmpty()) {
                pool[ch.key] = cached
                fetchedPerSubject.getOrPut(ch.subject) { AtomicInteger(0) }.incrementAndGet()
                collectedTotal.addAndGet(cached.size)
                doneCount.incrementAndGet()
            } else {
                uncached.add(ch)
            }
        }

        val initialTotal = interleaved.size
        buildProgress = BuildProgress(
            completed = doneCount.get(),
            total = initialTotal,
            label = uncached.firstOrNull()?.title ?: interleaved.first().title,
            stage = if (uncached.isEmpty()) "Loaded from cache" else "Connecting to ExamSIDE…",
            collectedCount = collectedTotal.get(),
        )

        fun matchesSection(pyq: IndexedPyq, sec: SectionTemplate): Boolean =
            pyq.kind == sec.kind ||
                (sec.kind == QuestionKind.MATCH_LIST && pyq.kind == QuestionKind.SINGLE_MCQ) ||
                (sec.kind == QuestionKind.SINGLE_MCQ && snap.exam == JeeExam.MAIN && pyq.kind == QuestionKind.MATCH_LIST)

        fun subjectHasMinimum(subject: JeeSubject, chapters: List<SyllabusChapter>): Boolean {
            val subjItems = chapters.asSequence()
                .filter { it.subject == subject }
                .flatMap { pool[it.key].orEmpty().asSequence() }
                .toList()
            return sections.all { sec ->
                sec.count <= 0 || subjItems.count { matchesSection(it, sec) } >= sec.count
            }
        }

        fun subjectHasEnough(subject: JeeSubject): Boolean {
            if (snap.mode != MockSourceMode.FULL_SYLLABUS) return false
            val cap = if (useWebViewFallback.get()) FULL_SYLLABUS_WEBVIEW_CAP_PER_SUBJECT else FULL_SYLLABUS_CHAPTERS_PER_SUBJECT
            val count = fetchedPerSubject[subject]?.get() ?: 0
            if (count >= cap) return true
            if (count < FULL_SYLLABUS_MIN_CHAPTERS_BEFORE_EARLY_STOP) return false
            val subjItems = interleaved.asSequence()
                .filter { it.subject == subject }
                .flatMap { pool[it.key].orEmpty().asSequence() }
                .filter { snap.yearFilter.minYear == 0 || it.year >= snap.yearFilter.minYear }
                .toList()
            return sections.all { sec ->
                sec.count <= 0 || subjItems.count { matchesSection(it, sec) } >= sec.count * 2
            }
        }

        suspend fun fetchOneChapter(ch: SyllabusChapter): List<IndexedPyq>? {
            if (!useWebViewFallback.get()) {
                var outcome = withContext(Dispatchers.IO) {
                    streamExamSide(ch.url) { r -> MockExamParser.parseChapterStream(r, ch) }
                }
                if (outcome is StreamFetchResult.RateLimited) {
                    delay(RATE_LIMIT_BACKOFF_MS)
                    outcome = withContext(Dispatchers.IO) {
                        streamExamSide(ch.url) { r -> MockExamParser.parseChapterStream(r, ch) }
                    }
                }
                when (outcome) {
                    is StreamFetchResult.Ok -> {
                        if (outcome.data.isNotEmpty()) {
                            writeCachedChapterIndex(ch.key, outcome.data)
                            consecutiveWebViewFails.set(0)
                            return outcome.data
                        }
                        // Only switch to the offscreen WebView if direct HTTP hasn't returned any
                        // questions yet; an isolated empty chapter should not slow down the run.
                        if (collectedTotal.get() > 0) return emptyList()
                        useWebViewFallback.set(true)
                    }
                    is StreamFetchResult.Challenge -> {
                        anyChallenge.set(true)
                        useWebViewFallback.set(true)
                    }
                    is StreamFetchResult.RateLimited, is StreamFetchResult.Failed -> return null
                }
            }
            if (abortChallenge.get()) return null
            val json = fetchCompactJsonViaWebView(url = ch.url, mode = LoaderExtractMode.CHAPTER)
            if (json == "CF" || json.isNullOrBlank()) {
                if (json == "CF") anyChallenge.set(true)
                if (consecutiveWebViewFails.incrementAndGet() >= MAX_CONSECUTIVE_WEBVIEW_FAILURES) {
                    abortChallenge.set(true)
                }
                return null
            }
            val parsed = withContext(Dispatchers.Default) { MockExamParser.parseExtractedLinksJson(json, ch) }
            if (parsed.isNotEmpty()) {
                consecutiveWebViewFails.set(0)
                writeCachedChapterIndex(ch.key, parsed)
            }
            return parsed
        }

        // Step 2: Probe the first uncached chapter before launching concurrency.
        val remaining = ArrayList<SyllabusChapter>()
        if (uncached.isNotEmpty()) {
            val probe = uncached.first()
            buildProgress = BuildProgress(
                completed = doneCount.get(),
                total = initialTotal,
                label = probe.title,
                stage = "Fetching ${probe.subject.shortLabel}…",
                collectedCount = collectedTotal.get(),
            )
            val probeItems = try {
                fetchOneChapter(probe)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(LOG_TAG, "Skipping probe chapter ${probe.key} after error", t)
                null
            }
            if (probeItems != null) {
                pool[probe.key] = probeItems
                if (probeItems.isNotEmpty()) {
                    fetchedPerSubject.getOrPut(probe.subject) { AtomicInteger(0) }.incrementAndGet()
                    collectedTotal.addAndGet(probeItems.size)
                }
            } else {
                failedCount.incrementAndGet()
            }
            doneCount.incrementAndGet()
            remaining.addAll(uncached.drop(1))
        }

        // Step 3: Fetch remaining chapters with bounded concurrency, early-stop, and WebView cap.
        if (remaining.isNotEmpty() && !abortChallenge.get()) {
            val sem = Semaphore(MAX_CONCURRENT_FETCHES)
            val displayTotal = if (useWebViewFallback.get() && snap.mode == MockSourceMode.FULL_SYLLABUS) {
                minOf(initialTotal, doneCount.get() + FULL_SYLLABUS_WEBVIEW_CAP_PER_SUBJECT * 3)
            } else {
                initialTotal
            }
            suspend fun markSkipped() {
                val done = doneCount.incrementAndGet()
                withContext(Dispatchers.Main.immediate) {
                    buildProgress = buildProgress?.copy(
                        completed = done.coerceAtMost(displayTotal),
                        total = displayTotal.coerceAtLeast(done),
                    )
                }
            }
            coroutineScope {
                remaining.map { ch ->
                    async {
                        sem.withPermit {
                            if (abortChallenge.get() || subjectHasEnough(ch.subject)) {
                                markSkipped()
                                return@withPermit
                            }
                            delay(FETCH_PACE_MS)
                            if (abortChallenge.get() || subjectHasEnough(ch.subject)) {
                                markSkipped()
                                return@withPermit
                            }
                            val items = try {
                                fetchOneChapter(ch)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                Log.w(LOG_TAG, "Skipping chapter ${ch.key} after error", t)
                                null
                            }
                            if (items != null) {
                                pool[ch.key] = items
                                if (items.isNotEmpty()) {
                                    fetchedPerSubject.getOrPut(ch.subject) { AtomicInteger(0) }.incrementAndGet()
                                    collectedTotal.addAndGet(items.size)
                                }
                            } else {
                                failedCount.incrementAndGet()
                            }
                            val done = doneCount.incrementAndGet()
                            withContext(Dispatchers.Main.immediate) {
                                buildProgress = BuildProgress(
                                    completed = done.coerceAtMost(displayTotal),
                                    total = displayTotal.coerceAtLeast(done),
                                    label = ch.title,
                                    stage = if (useWebViewFallback.get()) "Syncing via browser…" else "Fetching ${ch.subject.shortLabel}…",
                                    collectedCount = collectedTotal.get(),
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        // Step 4: If a full-syllabus subject is still strictly short of any section's target count
        // (e.g. a few chapters failed or lacked numericals), pull extra unfetched chapters so the
        // mock still fills every section (such as 20 MCQ + 5 Numerical per subject = 75 Q).
        val allChapters = rawSelected.toMutableList()
        if (snap.mode == MockSourceMode.FULL_SYLLABUS && !abortChallenge.get() && !useWebViewFallback.get()) {
            val shortSubjects = JeeSubject.entries.filter { s ->
                targetChapters.any { it.subject == s } && !subjectHasMinimum(s, allChapters)
            }
            if (shortSubjects.isNotEmpty()) {
                val chosenKeys = allChapters.mapTo(HashSet()) { it.key }
                val reserveCandidates = targetChapters.filter { it.subject in shortSubjects && it.key !in chosenKeys }
                val reserve = interleaveBySubject(
                    MockSyllabus.chooseChaptersToFetch(reserveCandidates, FULL_SYLLABUS_RESERVE_PER_SUBJECT, snap.samplingMode),
                )
                for (ch in reserve) {
                    if (abortChallenge.get() || useWebViewFallback.get()) break
                    if (subjectHasMinimum(ch.subject, allChapters)) continue
                    val cached = readCachedChapterIndex(ch.key)
                    val items = if (!cached.isNullOrEmpty()) {
                        cached
                    } else {
                        delay(FETCH_PACE_MS)
                        try {
                            fetchOneChapter(ch)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            Log.w(LOG_TAG, "Skipping reserve chapter ${ch.key} after error", t)
                            null
                        }
                    }
                    if (!items.isNullOrEmpty()) {
                        pool[ch.key] = items
                        allChapters.add(ch)
                        collectedTotal.addAndGet(items.size)
                    }
                }
            }
        }

        val totalFound = collectedTotal.get()
        if (totalFound == 0) {
            val challenge = anyChallenge.get()
            buildNeedsVerification = challenge
            buildError = appContext.getString(
                when {
                    challenge -> R.string.mock_err_verify_examside
                    failedCount.get() > 0 -> R.string.mock_err_network
                    else -> R.string.mock_err_no_questions
                },
            )
            return
        }

        buildProgress = BuildProgress(
            completed = initialTotal,
            total = initialTotal,
            label = "Selecting ${snap.difficulty.label} PYQs…",
            stage = "Building paper",
            collectedCount = totalFound,
        )
        val (questions, baseWarnings) = withContext(Dispatchers.Default) {
            MockExamEngine.assembleCustomPaper(snap, allChapters, pool, seenIds)
        }
        if (questions.isEmpty()) {
            buildError = appContext.getString(R.string.mock_err_no_questions)
            return
        }

        val warnings = baseWarnings.toMutableList()
        val anyFailed = failedCount.get()
        if (anyFailed > 0) {
            warnings.add(appContext.resources.getQuantityString(R.plurals.mock_warn_chapters_failed, anyFailed, anyFailed))
        }
        if (useWebViewFallback.get() && snap.mode == MockSourceMode.FULL_SYLLABUS) {
            warnings.add("Loaded a compact high-weightage chapter set while ExamSIDE requested browser verification.")
        }

        val durationMin = MockExamEngine.resolveDurationMinutes(snap, questions.size)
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
                difficulty = snap.difficulty,
            ),
        )
    }

    private fun interleaveBySubject(chapters: List<SyllabusChapter>): List<SyllabusChapter> {
        val buckets = JeeSubject.entries.map { s -> ArrayDeque(chapters.filter { it.subject == s }) }
        val out = ArrayList<SyllabusChapter>(chapters.size)
        while (out.size < chapters.size) {
            var added = false
            for (b in buckets) {
                val next = b.removeFirstOrNull()
                if (next != null) {
                    out.add(next)
                    added = true
                }
            }
            if (!added) break
        }
        return out
    }

    // --- Exam Shield lifecycle & security hooks ---

    private fun ensureLedger(attempt: MockAttempt): IntegrityLedger {
        val existing = ledger
        if (existing != null) return existing
        return IntegrityLedger(attempt.attemptId, attempt.integrity).also {
            ledger = it
            activeIntegrity = it.snapshot()
        }
    }

    private fun elapsedSecondsOf(a: MockAttempt): Int =
        (a.durationSeconds - a.remainingSeconds).coerceAtLeast(0)

    private fun currentQuestionNumber(a: MockAttempt?): Int =
        a?.questions?.getOrNull(a.currentIndex)?.number ?: 0

    private fun syncExamLockFlags() {
        val running = isActivelyRunning
        QuickSearchGuard.blockedForActiveExam = running
        QuickSearchGuard.onBlocked = if (running) {
            { mainHandler.post { onQuickSearchBlocked() } }
        } else {
            null
        }
        val lockWeb = isSecurityLocked && !loadedReveal
        webView?.let { wv ->
            (wv as? ProtectedExamWebView)?.examLocked = lockWeb
            MockExamSecurityProbe.applyWebViewProtection(wv, locked = lockWeb)
        }
    }

    private fun updateIntegrityOnCurrent(snap: IntegrityReport) {
        activeIntegrity = snap
        val a = currentAttempt ?: return
        if (a.integrity == snap) return
        val updated = a.copy(integrity = snap)
        currentAttempt = updated
        if (updated.phase == AttemptPhase.SUBMITTED) {
            val nextHistory = history.map { if (it.attemptId == updated.attemptId) updated else it }
            history = nextHistory
        } else {
            resumableAttempt = updated
        }
    }

    private fun queueHumanChallenge(reason: String, attempt: MockAttempt) {
        if (pendingHumanChallenge != null) return
        challengeNonce++
        pendingHumanChallenge = HumanChallenge.generate(
            seed = attempt.attemptId,
            reason = reason,
            nonce = System.currentTimeMillis() + challengeNonce,
        )
    }

    private fun recordEnvironmentFindings(a: MockAttempt, snapshot: EnvironmentSnapshot, isInitial: Boolean) {
        val l = ensureLedger(a)
        val now = System.currentTimeMillis()
        val elapsed = elapsedSecondsOf(a)
        val qNum = currentQuestionNumber(a)
        for (f in snapshot.findings) {
            val kind = when (f.code) {
                "MULTI_WINDOW" -> IntegrityEventKind.MULTI_WINDOW
                "VIRTUAL_DISPLAY" -> IntegrityEventKind.VIRTUAL_DISPLAY
                "AUTOMATION_SERVICE" -> IntegrityEventKind.AUTOMATION_SERVICE
                "ACCESSIBILITY_TOOL" -> IntegrityEventKind.ACCESSIBILITY_TOOL
                "DEBUGGER_ATTACHED" -> IntegrityEventKind.DEBUGGER_ATTACHED
                "ADB_ENABLED" -> IntegrityEventKind.ADB_ENABLED
                "EMULATOR_DETECTED" -> IntegrityEventKind.EMULATOR_DETECTED
                else -> continue
            }
            val cooldown = if (isInitial) 0L else if (f.blocking) 5_000L else 60_000L
            l.record(kind, now, elapsed, detail = f.detail, questionNumber = qNum, cooldownMs = cooldown)
        }
    }

    fun refreshSecurityEnvironment(
        isMultiWindow: Boolean = lastMultiWindow,
        isInPip: Boolean = lastInPip,
    ) {
        lastMultiWindow = isMultiWindow
        lastInPip = isInPip
        val wasBlocked = securitySnapshot.hasBlocker
        val snap = MockExamSecurityProbe.inspectEnvironment(appContext, isMultiWindow, isInPip)
        securitySnapshot = snap
        val a = currentAttempt ?: return
        if (a.phase == AttemptPhase.RUNNING) {
            recordEnvironmentFindings(a, snap, isInitial = false)
            val l = ensureLedger(a)
            if (snap.hasBlocker) {
                val reasons = snap.blockers.joinToString("; ") { it.title }
                l.record(
                    IntegrityEventKind.SHIELD_LOCK_TRIGGERED,
                    System.currentTimeMillis(),
                    elapsedSecondsOf(a),
                    detail = reasons,
                    questionNumber = currentQuestionNumber(a),
                    cooldownMs = 3_000L,
                )
                updateIntegrityOnCurrent(l.snapshot())
                pauseExam(recordLeave = false)
            } else {
                updateIntegrityOnCurrent(l.snapshot())
            }
        } else if (a.phase == AttemptPhase.PAUSED && wasBlocked && !snap.hasBlocker) {
            val l = ensureLedger(a)
            l.record(
                IntegrityEventKind.SHIELD_LOCK_CLEARED,
                System.currentTimeMillis(),
                elapsedSecondsOf(a),
                questionNumber = currentQuestionNumber(a),
                cooldownMs = 2_000L,
            )
            updateIntegrityOnCurrent(l.snapshot())
        }
    }

    fun onSecurityTouch(verdict: TouchVerdict) {
        val a = currentAttempt ?: return
        if (a.phase != AttemptPhase.RUNNING) return
        val kind = when (verdict) {
            TouchVerdict.OBSCURED -> IntegrityEventKind.OBSCURED_TOUCH
            TouchVerdict.SYNTHETIC -> IntegrityEventKind.SYNTHETIC_TOUCH
            TouchVerdict.OK -> return
        }
        val l = ensureLedger(a)
        val ev = l.record(
            kind = kind,
            nowMs = System.currentTimeMillis(),
            elapsedSec = elapsedSecondsOf(a),
            questionNumber = currentQuestionNumber(a),
            cooldownMs = 600L,
        ) ?: return
        val snap = l.snapshot()
        updateIntegrityOnCurrent(snap)
        onMessage?.invoke(appContext.getString(R.string.mock_shield_touch_blocked))
        if (snap.blockedTouches >= 2 && snap.blockedTouches % 2 == 0) {
            val reason = if (ev.kind == IntegrityEventKind.SYNTHETIC_TOUCH) {
                "Repeated synthetic/virtual touch events were detected."
            } else {
                "Repeated touches through a floating overlay were blocked."
            }
            l.record(
                IntegrityEventKind.HUMAN_CHECK_REQUIRED,
                System.currentTimeMillis(),
                elapsedSecondsOf(a),
                detail = reason,
                questionNumber = currentQuestionNumber(a),
            )
            val updatedSnap = l.snapshot()
            updateIntegrityOnCurrent(updatedSnap)
            queueHumanChallenge(reason, currentAttempt ?: a)
            pauseExam(recordLeave = false)
        }
    }

    fun onSecurityKey(reason: String) {
        val a = currentAttempt ?: return
        if (a.phase != AttemptPhase.RUNNING) return
        val l = ensureLedger(a)
        l.record(
            kind = IntegrityEventKind.BLOCKED_SHORTCUT,
            nowMs = System.currentTimeMillis(),
            elapsedSec = elapsedSecondsOf(a),
            detail = reason,
            questionNumber = currentQuestionNumber(a),
            cooldownMs = 800L,
        ) ?: return
        updateIntegrityOnCurrent(l.snapshot())
        onMessage?.invoke(appContext.getString(R.string.mock_shield_shortcut_blocked))
    }

    private fun onWebSecurityEvent(kindId: String, detail: String) {
        val a = currentAttempt ?: return
        if (a.phase != AttemptPhase.RUNNING) return
        val kind = if (kindId == IntegrityEventKind.BLOCKED_SHORTCUT.id) {
            IntegrityEventKind.BLOCKED_SHORTCUT
        } else {
            IntegrityEventKind.COPY_ATTEMPT
        }
        val l = ensureLedger(a)
        l.record(
            kind = kind,
            nowMs = System.currentTimeMillis(),
            elapsedSec = elapsedSecondsOf(a),
            detail = detail,
            questionNumber = currentQuestionNumber(a),
            cooldownMs = 1_200L,
        ) ?: return
        updateIntegrityOnCurrent(l.snapshot())
        onMessage?.invoke(appContext.getString(R.string.mock_shield_copy_blocked))
    }

    private fun onQuickSearchBlocked() {
        val a = currentAttempt ?: return
        if (a.phase != AttemptPhase.RUNNING) return
        val l = ensureLedger(a)
        l.record(
            kind = IntegrityEventKind.QUICK_SEARCH_BLOCKED,
            nowMs = System.currentTimeMillis(),
            elapsedSec = elapsedSecondsOf(a),
            questionNumber = currentQuestionNumber(a),
            cooldownMs = 1_500L,
        )
        updateIntegrityOnCurrent(l.snapshot())
        onMessage?.invoke(appContext.getString(R.string.mock_shield_search_blocked))
    }

    fun resolveHumanChallenge() {
        val a = currentAttempt
        pendingHumanChallenge = null
        if (a != null && a.phase != AttemptPhase.SUBMITTED) {
            val l = ensureLedger(a)
            l.record(
                IntegrityEventKind.HUMAN_CHECK_PASSED,
                System.currentTimeMillis(),
                elapsedSecondsOf(a),
                questionNumber = currentQuestionNumber(a),
            )
            val snap = l.snapshot()
            val updated = a.copy(integrity = snap)
            activeIntegrity = snap
            currentAttempt = updated
            resumableAttempt = updated
            persistActiveAsync(updated)
            if (updated.phase == AttemptPhase.PAUSED && !securitySnapshot.hasBlocker) {
                resumeExam()
            }
        }
    }

    private fun openFreshAttempt(attempt: MockAttempt) {
        stopTimer()
        revealJob?.cancel()
        isolationRetryJob?.cancel()
        hydrationGuardJob?.cancel()
        loadedUrl = ""
        loadedQuestionId = ""
        questionIsolationFailed = false
        questionNeedsChallenge = false
        pendingHumanChallenge = null
        ledger = null
        activeIntegrity = IntegrityReport.EMPTY
        currentAttempt = attempt
        resumableAttempt = attempt
        draftResponse = UserResponse()
        persistActiveAsync(attempt)
        syncExamLockFlags()
        refreshSecurityEnvironment()
    }

    fun beginExam() {
        val a = currentAttempt ?: return
        if (a.questions.isEmpty()) return
        val env = MockExamSecurityProbe.inspectEnvironment(appContext, lastMultiWindow, lastInPip)
        securitySnapshot = env
        if (env.hasBlocker) {
            onMessage?.invoke(appContext.getString(R.string.mock_shield_resolve_before_start))
            return
        }
        val idx = a.currentIndex.coerceIn(0, a.questions.lastIndex)
        val updated = a.questions.toMutableList()
        updated[idx] = updated[idx].copy(visited = true)
        val l = IntegrityLedger(a.attemptId)
        ledger = l
        l.record(IntegrityEventKind.SESSION_STARTED, System.currentTimeMillis(), 0, questionNumber = updated[idx].number)
        val nextBase = a.copy(phase = AttemptPhase.RUNNING, currentIndex = idx, questions = updated)
        recordEnvironmentFindings(nextBase, env, isInitial = true)
        val snap = l.snapshot()
        activeIntegrity = snap
        val next = nextBase.copy(integrity = snap)
        currentAttempt = next
        resumableAttempt = next
        draftResponse = updated[idx].response
        questionShownAtMs = System.currentTimeMillis()
        persistActiveAsync(next)
        syncExamLockFlags()
        startTimer()
        ensureQuestionLoaded(next, idx, reveal = false)
    }

    fun pauseExam(recordLeave: Boolean = false, leaveReason: String = "") {
        val a = currentAttempt ?: return
        if (a.phase != AttemptPhase.RUNNING) return
        stopTimer()
        var integrity = a.integrity
        if (recordLeave) {
            val l = ensureLedger(a)
            l.record(
                kind = IntegrityEventKind.PANE_SWITCH,
                nowMs = System.currentTimeMillis(),
                elapsedSec = elapsedSecondsOf(a),
                detail = leaveReason,
                questionNumber = currentQuestionNumber(a),
                cooldownMs = 1_500L,
            )
            integrity = l.snapshot()
            activeIntegrity = integrity
        }
        val next = a.copy(phase = AttemptPhase.PAUSED, integrity = integrity)
        currentAttempt = next
        resumableAttempt = next
        persistActiveAsync(next)
        syncExamLockFlags()
    }

    fun resumeExam() {
        val a = currentAttempt ?: resumableAttempt ?: return
        if (a.phase == AttemptPhase.SUBMITTED) {
            currentAttempt = a
            syncExamLockFlags()
            return
        }
        val idx = a.currentIndex.coerceIn(0, (a.questions.size - 1).coerceAtLeast(0))
        val updated = a.questions.toMutableList()
        if (updated.isNotEmpty() && a.phase != AttemptPhase.INSTRUCTIONS) {
            updated[idx] = updated[idx].copy(visited = true)
        }
        if (a.phase == AttemptPhase.INSTRUCTIONS) {
            val next = a.copy(phase = AttemptPhase.INSTRUCTIONS, currentIndex = idx, questions = updated)
            currentAttempt = next
            resumableAttempt = next
            draftResponse = updated.getOrNull(idx)?.response ?: UserResponse()
            syncExamLockFlags()
            refreshSecurityEnvironment()
            return
        }
        val l = IntegrityLedger(a.attemptId, a.integrity).also {
            if (ledger == null) ledger = it
        }
        val activeLedger = ledger ?: l
        val env = MockExamSecurityProbe.inspectEnvironment(appContext, lastMultiWindow, lastInPip)
        securitySnapshot = env
        if (env.hasBlocker || pendingHumanChallenge != null) {
            val paused = a.copy(phase = AttemptPhase.PAUSED, currentIndex = idx, questions = updated, integrity = activeLedger.snapshot())
            activeIntegrity = paused.integrity
            currentAttempt = paused
            resumableAttempt = paused
            draftResponse = updated.getOrNull(idx)?.response ?: UserResponse()
            persistActiveAsync(paused)
            syncExamLockFlags()
            return
        }
        val next = a.copy(phase = AttemptPhase.RUNNING, currentIndex = idx, questions = updated, integrity = activeLedger.snapshot())
        recordEnvironmentFindings(next, env, isInitial = false)
        val snap = activeLedger.snapshot()
        activeIntegrity = snap
        val committed = next.copy(integrity = snap)
        currentAttempt = committed
        resumableAttempt = committed
        draftResponse = updated.getOrNull(idx)?.response ?: UserResponse()
        questionShownAtMs = System.currentTimeMillis()
        persistActiveAsync(committed)
        syncExamLockFlags()
        startTimer()
        ensureQuestionLoaded(committed, idx, reveal = false)
    }

    fun onAppPause() {
        val a = currentAttempt
        if (a != null && a.phase == AttemptPhase.RUNNING) {
            stopTimer()
            val l = ensureLedger(a)
            l.record(
                kind = IntegrityEventKind.APP_SWITCH,
                nowMs = System.currentTimeMillis(),
                elapsedSec = elapsedSecondsOf(a),
                detail = "App moved to background",
                questionNumber = currentQuestionNumber(a),
                cooldownMs = 1_500L,
            )
            var snap = l.snapshot()
            if (snap.focusLosses >= 2) {
                val reason = "Left the app ${snap.focusLosses} times during this exam."
                l.record(
                    IntegrityEventKind.HUMAN_CHECK_REQUIRED,
                    System.currentTimeMillis(),
                    elapsedSecondsOf(a),
                    detail = reason,
                    questionNumber = currentQuestionNumber(a),
                    cooldownMs = 3_000L,
                )
                snap = l.snapshot()
                queueHumanChallenge(reason, a)
            }
            activeIntegrity = snap
            val paused = a.copy(phase = AttemptPhase.PAUSED, integrity = snap)
            currentAttempt = paused
            resumableAttempt = paused
            persistActiveAsync(paused)
            syncExamLockFlags()
        }
        webView?.onPause()
        loaderWebView?.onPause()
    }

    fun onAppResume() {
        webView?.onResume()
        refreshSecurityEnvironment()
    }

    fun saveAndPauseToHub() {
        pauseExam(recordLeave = false)
        currentAttempt = null
        syncExamLockFlags()
    }

    fun closeCurrentAttemptToHub() {
        val a = currentAttempt
        if (a != null && a.phase == AttemptPhase.RUNNING) {
            pauseExam(recordLeave = false)
        }
        stopTimer()
        currentAttempt = null
        pendingHumanChallenge = null
        syncExamLockFlags()
    }

    fun discardResumable() {
        stopTimer()
        if (currentAttempt?.phase != AttemptPhase.SUBMITTED) {
            currentAttempt = null
        }
        resumableAttempt = null
        pendingHumanChallenge = null
        ledger = null
        activeIntegrity = IntegrityReport.EMPTY
        syncExamLockFlags()
        scope.launch(Dispatchers.IO) { activeFile.delete() }
    }

    fun openHistoryAttempt(attempt: MockAttempt) {
        stopTimer()
        loadedUrl = ""
        loadedQuestionId = ""
        pendingHumanChallenge = null
        ledger = null
        activeIntegrity = attempt.integrity
        currentAttempt = attempt
        syncExamLockFlags()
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

    fun startMistakeDrill(source: MockAttempt, includeSkipped: Boolean = false): Boolean {
        val drill = MockExamEngine.buildMistakeAttempt(
            source = source,
            attemptId = UUID.randomUUID().toString(),
            nowMs = System.currentTimeMillis(),
            includeSkipped = includeSkipped,
        ) ?: return false
        openFreshAttempt(drill)
        return true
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
                integrity = IntegrityReport.EMPTY,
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
        if (a.phase != AttemptPhase.RUNNING || pendingHumanChallenge != null || securitySnapshot.hasBlocker) return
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

    private fun checkCadenceOnSave(a: MockAttempt, idx: Int, wasBlank: Boolean): Pair<IntegrityReport, String?> {
        val l = ledger ?: return a.integrity to null
        if (!wasBlank || draftResponse.isBlank || a.phase != AttemptPhase.RUNNING) {
            return l.snapshot() to null
        }
        val q = a.questions[idx]
        val res = l.recordAnswerSaved(
            nowMs = System.currentTimeMillis(),
            elapsedSec = elapsedSecondsOf(a),
            questionNumber = q.number,
            questionShownAtMs = questionShownAtMs,
            priorSpentSeconds = q.spentSeconds,
        )
        val snap = l.snapshot()
        activeIntegrity = snap
        return snap to if (res.requireHumanCheck) res.reason else null
    }

    fun saveAndNext() {
        val a = currentAttempt ?: return
        if (pendingHumanChallenge != null || securitySnapshot.hasBlocker) return
        val idx = a.currentIndex.takeIf { it in a.questions.indices } ?: return
        if (!draftResponse.isBlank && !MockExamEngine.canSaveAnswerInSection(a, idx)) {
            val q = a.questions[idx]
            onMessage?.invoke(appContext.getString(R.string.mock_section_cap_reached, q.maxAttemptInSection, q.sectionCode))
            return
        }
        val wasBlank = a.questions[idx].response.isBlank
        val (integritySnap, challengeReason) = checkCadenceOnSave(a, idx, wasBlank)
        val updated = a.questions.toMutableList()
        updated[idx] = updated[idx].copy(
            response = draftResponse,
            markedForReview = false,
            visited = true,
        )
        if (challengeReason != null) {
            val next = a.copy(questions = updated, integrity = integritySnap)
            commitAttempt(next)
            queueHumanChallenge(challengeReason, next)
            pauseExam(recordLeave = false)
            return
        }
        val nextIdx = (idx + 1) % updated.size
        jumpInternal(a.copy(questions = updated, integrity = integritySnap), nextIdx, saveDraft = false)
    }

    fun markForReviewAndNext() {
        val a = currentAttempt ?: return
        if (pendingHumanChallenge != null || securitySnapshot.hasBlocker) return
        val idx = a.currentIndex.takeIf { it in a.questions.indices } ?: return
        val canSave = draftResponse.isBlank || MockExamEngine.canSaveAnswerInSection(a, idx)
        if (!canSave) {
            val q = a.questions[idx]
            onMessage?.invoke(appContext.getString(R.string.mock_section_cap_reached, q.maxAttemptInSection, q.sectionCode))
            return
        }
        val wasBlank = a.questions[idx].response.isBlank
        val (integritySnap, challengeReason) = checkCadenceOnSave(a, idx, wasBlank)
        val updated = a.questions.toMutableList()
        updated[idx] = updated[idx].copy(
            response = draftResponse,
            markedForReview = true,
            visited = true,
        )
        if (challengeReason != null) {
            val next = a.copy(questions = updated, integrity = integritySnap)
            commitAttempt(next)
            queueHumanChallenge(challengeReason, next)
            pauseExam(recordLeave = false)
            return
        }
        val nextIdx = (idx + 1) % updated.size
        jumpInternal(a.copy(questions = updated, integrity = integritySnap), nextIdx, saveDraft = false)
    }

    fun goPrevious() {
        val a = currentAttempt ?: return
        if (a.questions.isEmpty()) return
        val prev = (a.currentIndex - 1 + a.questions.size) % a.questions.size
        jumpInternal(a, prev, saveDraft = true)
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
        if (base.phase == AttemptPhase.RUNNING && (pendingHumanChallenge != null || securitySnapshot.hasBlocker)) return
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
        val l = ensureLedger(a)
        l.record(
            kind = IntegrityEventKind.SESSION_SUBMITTED,
            nowMs = System.currentTimeMillis(),
            elapsedSec = elapsedSecondsOf(a),
            detail = if (autoSubmitted) "Time expired" else "User submitted",
            questionNumber = currentQuestionNumber(a),
        )
        val finalIntegrity = l.snapshot()
        activeIntegrity = finalIntegrity
        pendingHumanChallenge = null
        val submitted = a.copy(
            phase = AttemptPhase.SUBMITTED,
            submittedAtMs = System.currentTimeMillis(),
            questions = updated,
            integrity = finalIntegrity,
        )
        ledger = null
        currentAttempt = submitted
        resumableAttempt = null
        syncExamLockFlags()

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
                                val meta = withContext(Dispatchers.IO) {
                                    when (
                                        val res = streamExamSide(q.url) { r ->
                                            val m = MockExamParser.extractFirstQuestionFromStream(r, q.kind)
                                            MockExamParser.StreamParseResult(listOf(m), m.sawChallenge, 0)
                                        }
                                    ) {
                                        is StreamFetchResult.Ok -> res.data.firstOrNull()
                                        else -> null
                                    }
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
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Leave already-found keys intact if a network or parse error occurs.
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
        securityTickCounter = 0
        lastTickElapsedRtMs = SystemClock.elapsedRealtime()
        lastTickWallMs = System.currentTimeMillis()
        timerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                val a = currentAttempt ?: break
                if (a.phase != AttemptPhase.RUNNING) break
                val nowRt = SystemClock.elapsedRealtime()
                val nowWall = System.currentTimeMillis()
                val drift = kotlin.math.abs((nowWall - lastTickWallMs) - (nowRt - lastTickElapsedRtMs))
                lastTickElapsedRtMs = nowRt
                lastTickWallMs = nowWall
                if (drift > CLOCK_JUMP_THRESHOLD_MS) {
                    val l = ensureLedger(a)
                    l.record(
                        kind = IntegrityEventKind.CLOCK_ANOMALY,
                        nowMs = nowWall,
                        elapsedSec = elapsedSecondsOf(a),
                        detail = "Wall clock shifted by ${drift / 1000L}s",
                        questionNumber = currentQuestionNumber(a),
                        cooldownMs = 30_000L,
                    )
                    updateIntegrityOnCurrent(l.snapshot())
                }
                val live = currentAttempt ?: break
                if (live.phase != AttemptPhase.RUNNING) break
                val nextRem = (live.remainingSeconds - 1).coerceAtLeast(0)
                val idx = live.currentIndex
                val updated = live.questions.toMutableList()
                if (idx in updated.indices) {
                    updated[idx] = updated[idx].copy(spentSeconds = updated[idx].spentSeconds + 1)
                }
                val next = live.copy(remainingSeconds = nextRem, questions = updated)
                currentAttempt = next
                resumableAttempt = next
                if (nextRem == 0) {
                    submitExam(autoSubmitted = true)
                    break
                }
                if (++securityTickCounter >= 2) {
                    securityTickCounter = 0
                    refreshSecurityEnvironment()
                    if (currentAttempt?.phase != AttemptPhase.RUNNING) break
                }
                if (++persistTickCounter >= 10) {
                    persistTickCounter = 0
                    persistActiveAsync(currentAttempt ?: next)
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

    internal fun syncTheme(isDark: Boolean, backgroundArgb: Int, tint: MockWebTint = MockWebTint.NONE) {
        if (!nightInvertInitialized) {
            nightInvertInitialized = true
            nightInvert = isDark
        }
        if (darkTheme == isDark && bgArgb == backgroundArgb && webTint == tint) return
        darkTheme = isDark
        bgArgb = backgroundArgb
        webTint = tint
        webView?.let { wv ->
            wv.setBackgroundColor(backgroundArgb)
            applyInvertCss(wv, nightInvert, webTint)
        }
    }

    fun toggleNightInvert() {
        nightInvert = !nightInvert
        webView?.let { applyInvertCss(it, nightInvert, webTint) }
    }

    fun reloadCurrentQuestion() {
        val a = currentAttempt ?: return
        val idx = a.currentIndex.takeIf { it in a.questions.indices } ?: return
        questionError = null
        questionIsolationFailed = false
        questionNeedsChallenge = false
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
        val lockWeb = !reveal
        (wv as? ProtectedExamWebView)?.examLocked = lockWeb
        MockExamSecurityProbe.applyWebViewProtection(wv, locked = lockWeb)
        // Reload whenever `reveal` changes so spoilers scrubbed from the DOM during an active exam
        // return cleanly in post-submit Solutions mode.
        if (!force && loadedUrl == q.url && loadedReveal == reveal && questionError == null && !questionIsolationFailed && !questionNeedsChallenge) {
            if (loadedHideMeta != hideMeta || loadedQuestionId != q.id) {
                loadedHideMeta = hideMeta
                loadedQuestionId = q.id
                hydrationGuardJob?.cancel()
                injectExamMode(wv, reveal, hideMeta, lockWeb, loadSeq)
                scheduleHydrationGuard(wv, q.id, reveal, hideMeta, lockWeb, loadSeq)
                if (!questionLoading && questionReady) wv.alpha = 1f
            } else if (questionReady) {
                wv.alpha = 1f
            }
            return
        }
        val seq = ++loadSeq
        if (seq == Int.MAX_VALUE) loadSeq = 1
        loadedUrl = q.url
        loadedReveal = reveal
        loadedHideMeta = hideMeta
        loadedQuestionId = q.id
        isolationRetryCount = 0
        questionError = null
        questionIsolationFailed = false
        questionNeedsChallenge = false
        questionLoading = true
        questionReady = false
        revealJob?.cancel()
        isolationRetryJob?.cancel()
        hydrationGuardJob?.cancel()
        // Keep the WebView hidden until single-question isolation succeeds (never flash Q2–Q4 or answers).
        wv.alpha = 0f
        wv.loadUrl(q.url)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildExamWebView(context: Context): WebView {
        val wv = ProtectedExamWebView(context)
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
        val lockWeb = isSecurityLocked && !loadedReveal
        wv.examLocked = lockWeb
        MockExamSecurityProbe.applyWebViewProtection(wv, locked = lockWeb)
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
            onHtmlCaptured = { token, html -> handleLoaderPayload(token, html) },
            onSecurity = { kindId, detail -> onWebSecurityEvent(kindId, detail) },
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
                questionIsolationFailed = false
                questionNeedsChallenge = false
                isolationRetryCount = 0
                isolationRetryJob?.cancel()
                hydrationGuardJob?.cancel()
                view?.alpha = 0f
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val target = view ?: return
                val seq = loadSeq
                val reveal = loadedReveal
                val hideMeta = loadedHideMeta
                val lockWeb = !reveal
                val qId = loadedQuestionId
                applyInvertCss(target, nightInvert, webTint)
                injectExamMode(target, reveal, hideMeta, lockWeb, seq)
                scheduleHydrationGuard(target, qId, reveal, hideMeta, lockWeb, seq)
                revealJob?.cancel()
                revealJob = scope.launch {
                    delay(REVEAL_FALLBACK_DELAY_MS)
                    if (seq != loadSeq || webView !== target) return@launch
                    if (!questionReady && questionError == null && !questionNeedsChallenge && !questionIsolationFailed) {
                        injectExamMode(target, reveal, hideMeta, lockWeb, seq)
                    }
                    delay(REVEAL_HARD_TIMEOUT_MS)
                    if (seq != loadSeq || webView !== target) return@launch
                    if (!questionReady && questionError == null && !questionNeedsChallenge) {
                        // Never unhide an unisolated multi-question document during a mock test.
                        questionLoading = false
                        questionIsolationFailed = true
                        target.alpha = 0f
                    }
                }
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    revealJob?.cancel()
                    isolationRetryJob?.cancel()
                    hydrationGuardJob?.cancel()
                    questionLoading = false
                    questionReady = false
                    questionIsolationFailed = false
                    questionNeedsChallenge = false
                    questionError = error?.description?.toString()?.takeIf { it.isNotBlank() } ?: ""
                }
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                if (view === webView) {
                    revealJob?.cancel()
                    isolationRetryJob?.cancel()
                    hydrationGuardJob?.cancel()
                    webView = null
                    webViewAlive = false
                    questionLoading = false
                    questionReady = false
                    questionIsolationFailed = false
                    questionNeedsChallenge = false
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
        val parsed = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return
        val seq = parsed.optInt("seq", loadSeq)
        if (seq != loadSeq) return

        val challenge = parsed.optBoolean("challenge", false)
        if (challenge) {
            revealJob?.cancel()
            isolationRetryJob?.cancel()
            hydrationGuardJob?.cancel()
            questionLoading = false
            questionReady = false
            questionIsolationFailed = false
            questionNeedsChallenge = true
            webView?.alpha = 0f
            return
        }

        val isolated = parsed.optBoolean("isolated", false)
        if (!isolated) {
            val wv = webView ?: return
            if (isolationRetryCount < MAX_ISOLATION_RETRIES) {
                isolationRetryCount++
                val attemptSeq = loadSeq
                val waitMs = 550L * isolationRetryCount
                val reveal = loadedReveal
                val hideMeta = loadedHideMeta
                isolationRetryJob?.cancel()
                isolationRetryJob = scope.launch {
                    delay(waitMs)
                    if (attemptSeq == loadSeq && webView === wv && !questionReady && questionError == null && !questionNeedsChallenge) {
                        injectExamMode(wv, reveal, hideMeta, !reveal, attemptSeq)
                    }
                }
            } else {
                revealJob?.cancel()
                questionLoading = false
                questionReady = false
                questionIsolationFailed = true
                wv.alpha = 0f
            }
            return
        }

        revealJob?.cancel()
        isolationRetryJob?.cancel()
        val a = currentAttempt
        if (a != null) {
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
        val wasReady = questionReady
        questionIsolationFailed = false
        questionNeedsChallenge = false
        questionLoading = false
        questionReady = true
        if (!wasReady && !loadedReveal) {
            questionShownAtMs = System.currentTimeMillis()
        }
        webView?.let { wv ->
            if (!wasReady) wv.scrollTo(0, 0)
            wv.alpha = 1f
        }
    }

    private fun scheduleHydrationGuard(
        wv: WebView,
        questionId: String,
        reveal: Boolean,
        hideMeta: Boolean,
        lockInput: Boolean,
        seq: Int,
    ) {
        hydrationGuardJob?.cancel()
        val delays = if (reveal) longArrayOf(400L, 900L, 1400L) else longArrayOf(350L, 800L, 1400L)
        hydrationGuardJob = scope.launch {
            for (d in delays) {
                delay(d)
                if (seq != loadSeq || webView !== wv || loadedQuestionId != questionId || questionError != null || questionNeedsChallenge) {
                    break
                }
                injectExamMode(wv, reveal, hideMeta, lockInput, seq)
            }
        }
    }

    private fun injectExamMode(wv: WebView, revealSolution: Boolean, hideMeta: Boolean, lockInput: Boolean, seq: Int) {
        val script = "($EXAM_MODE_JS)(${if (revealSolution) "true" else "false"}, ${if (hideMeta) "true" else "false"}, ${if (lockInput) "true" else "false"}, $seq);"
        wv.evaluateJavascript(script, null)
    }

    private fun applyInvertCss(wv: WebView, enabled: Boolean, tint: MockWebTint) {
        val css = when {
            enabled -> "html{filter:invert(0.92) hue-rotate(180deg)!important;background:#fff!important;}video,picture{filter:invert(1) hue-rotate(180deg)!important;}"
            tint == MockWebTint.SEPIA -> "html{filter:sepia(0.24) brightness(0.97) contrast(0.98)!important;background:#fff!important;}"
            tint == MockWebTint.HIGH_CONTRAST -> "html{filter:contrast(1.18)!important;background:#fff!important;}"
            else -> ""
        }
        val js = if (css.isNotEmpty()) {
            "(function(){var id='$INVERT_STYLE_ID';var s=document.getElementById(id);if(!s){s=document.createElement('style');s.id=id;(document.head||document.documentElement).appendChild(s);}s.textContent='$css';})();"
        } else {
            "(function(){var e=document.getElementById('$INVERT_STYLE_ID');if(e)e.remove();})();"
        }
        wv.evaluateJavascript(js, null)
    }

    // --- Memory-safe streaming HTTP fetch + 24h JSON disk cache + compact-DOM WebView fallback ---

    private fun safeCacheFile(prefix: String, key: String): File {
        val safe = key.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(140)
        return File(cacheDir, "${prefix}_$safe.json")
    }

    private fun readBoundedText(file: File): String? {
        if (!file.isFile) return null
        val len = file.length()
        if (len <= 0L || len > MAX_CACHE_FILE_BYTES) {
            runCatching { file.delete() }
            return null
        }
        return runCatching { file.readText() }.onFailure { runCatching { file.delete() } }.getOrNull()
    }

    private suspend fun readCachedChapterIndex(key: String): List<IndexedPyq>? =
        readCachedIndexByFileKey("ch_$key")

    private suspend fun writeCachedChapterIndex(key: String, items: List<IndexedPyq>) =
        writeCachedIndexByFileKey("ch_$key", items)

    private suspend fun readCachedIndexByFileKey(key: String): List<IndexedPyq>? = withContext(Dispatchers.IO) {
        val f = safeCacheFile("idx", key)
        val raw = readBoundedText(f) ?: return@withContext null
        val decoded = MockExamParser.decodeIndexCache(raw, System.currentTimeMillis(), INDEX_CACHE_TTL_MS)
        if (decoded == null) runCatching { f.delete() }
        decoded
    }

    private suspend fun writeCachedIndexByFileKey(key: String, items: List<IndexedPyq>) = withContext(Dispatchers.IO) {
        runCatching {
            safeCacheFile("idx", key).writeText(MockExamParser.encodeIndexCache(System.currentTimeMillis(), items))
        }
    }

    private suspend fun readCachedPapers(exam: JeeExam): List<PastPaperRef>? = withContext(Dispatchers.IO) {
        val f = safeCacheFile("papers", exam.id)
        val raw = readBoundedText(f) ?: return@withContext null
        val decoded = MockExamParser.decodePapersCache(raw, System.currentTimeMillis(), INDEX_CACHE_TTL_MS)
        if (decoded == null) runCatching { f.delete() }
        decoded
    }

    private suspend fun writeCachedPapers(exam: JeeExam, papers: List<PastPaperRef>) = withContext(Dispatchers.IO) {
        runCatching {
            safeCacheFile("papers", exam.id).writeText(MockExamParser.encodePapersCache(System.currentTimeMillis(), papers))
        }
    }

    /**
     * Streams an HTTPS `questions.examside.com` response straight into [parse] using a small rolling
     * buffer (with gzip decompression) without buffering the full HTML document on the heap.
     */
    private fun <T> streamExamSide(
        initialUrl: String,
        parse: (Reader) -> MockExamParser.StreamParseResult<T>,
    ): StreamFetchResult<List<T>> {
        var current = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            if (Thread.currentThread().isInterrupted) return StreamFetchResult.Failed
            val uri = runCatching { URI(current) }.getOrNull() ?: return StreamFetchResult.Failed
            if (!uri.scheme.equals("https", true) || !ExamSideUrl.isBrowseHost(uri.host)) {
                return StreamFetchResult.Failed
            }
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 8_000
                    readTimeout = 12_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", HTTP_USER_AGENT)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                    setRequestProperty("Accept-Encoding", "gzip")
                    if (ExamSideUrl.shouldSendCookiesTo(uri.host)) {
                        val cookie = runCatching { CookieManager.getInstance().getCookie(current) }.getOrNull()
                        if (!cookie.isNullOrBlank()) setRequestProperty("Cookie", cookie)
                    }
                }
                val code = conn.responseCode
                if (code in 301..308 && code != 304) {
                    val loc = conn.getHeaderField("Location") ?: return StreamFetchResult.Failed
                    current = runCatching { uri.resolve(loc).toString() }.getOrNull() ?: return StreamFetchResult.Failed
                    continue
                }
                if (code == 429) {
                    return StreamFetchResult.RateLimited
                }
                if (code == 403 || code == 503) {
                    return StreamFetchResult.Challenge
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    return StreamFetchResult.Failed
                }
                val isGzip = conn.contentEncoding?.contains("gzip", ignoreCase = true) == true
                val rawStream = conn.inputStream ?: return StreamFetchResult.Failed
                val decodedStream = if (isGzip) GZIPInputStream(BufferedInputStream(rawStream, 16_384)) else BufferedInputStream(rawStream, 16_384)
                val parsed = BufferedReader(InputStreamReader(decodedStream, Charsets.UTF_8), 16_384).use { reader ->
                    parse(reader)
                }
                return if (parsed.sawChallenge && parsed.items.isEmpty()) {
                    StreamFetchResult.Challenge
                } else {
                    StreamFetchResult.Ok(parsed.items)
                }
            } catch (_: Throwable) {
                return StreamFetchResult.Failed
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        return StreamFetchResult.Failed
    }

    /**
     * Lightweight offscreen WebView fallback invoked only when Cloudflare blocks direct HTTP.
     * Extracts ONLY a tiny compact JSON array of `<h2>` + `<a href>` entries (~10–25 KB) rather
     * than copying multi-megabyte `outerHTML` across the JS bridge, and blocks extraneous assets.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun fetchCompactJsonViaWebView(
        url: String,
        mode: LoaderExtractMode,
        paperPrefix: String = "",
        examSlug: String = "jee-main",
    ): String? = webViewFetchMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            val token = loaderTokenSeq.incrementAndGet()
            val deferred = CompletableDeferred<String?>()
            loaderPending?.second?.cancel()
            loaderExtractMode = mode
            loaderPaperPrefix = paperPrefix
            loaderExamSlug = examSlug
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
                    cacheMode = WebSettings.LOAD_DEFAULT
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                }
                runCatching {
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    cm.setAcceptThirdPartyCookies(created, false)
                }
                val bridge = MockExamBridge(
                    isTrustedOrigin = {
                        val host = runCatching { URI(created.url.orEmpty()).host }.getOrNull()
                        ExamSideUrl.isBrowseHost(host)
                    },
                    onReady = {},
                    onHtmlCaptured = { t, payload -> handleLoaderPayload(t, payload) },
                )
                created.addJavascriptInterface(bridge, BRIDGE_NAME)
                created.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val reqUrl = request?.url ?: return null
                        if (request.isForMainFrame) return null
                        val host = reqUrl.host?.lowercase(Locale.US).orEmpty()
                        val path = reqUrl.path?.lowercase(Locale.US).orEmpty()
                        val isAllowedHost = ExamSideUrl.isBrowseHost(host) ||
                            host.endsWith(".cloudflare.com") || host == "challenges.cloudflare.com"
                        val isHeavyAsset = path.endsWith(".css") || path.endsWith(".woff") || path.endsWith(".woff2") ||
                            path.endsWith(".ttf") || path.endsWith(".png") || path.endsWith(".jpg") ||
                            path.endsWith(".jpeg") || path.endsWith(".webp") || path.endsWith(".gif") ||
                            path.endsWith(".svg") || path.endsWith(".mp4")
                        return if (!isAllowedHost || isHeavyAsset) {
                            WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        } else {
                            null
                        }
                    }

                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                        val activeToken = loaderPending?.first ?: return
                        if (finishedUrl.isNullOrBlank() || finishedUrl == "about:blank") return
                        val host = runCatching { URI(finishedUrl).host }.getOrNull()
                        if (!ExamSideUrl.isBrowseHost(host)) return
                        val w = view ?: return
                        dispatchLoaderExtract(w, activeToken, allowRetry = true)
                    }

                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                        if (request?.isForMainFrame == true) {
                            val pending = loaderPending
                            loaderPending = null
                            pending?.second?.complete(null)
                        }
                    }

                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                        val pending = loaderPending
                        loaderPending = null
                        pending?.second?.complete(null)
                        loaderWebView = null
                        runCatching { view?.destroy() }
                        return true
                    }
                }
                created
            }.getOrNull()?.also { loaderWebView = it } ?: return@withContext null

            try {
                wv.onResume()
                wv.loadUrl(url)
                withTimeoutOrNull(WEBVIEW_FETCH_TIMEOUT_MS) { deferred.await() }
            } finally {
                if (loaderPending?.first == token) loaderPending = null
                runCatching {
                    wv.stopLoading()
                    wv.onPause()
                }
            }
        }
    }

    private fun dispatchLoaderExtract(wv: WebView, token: Int, allowRetry: Boolean) {
        val script = when (loaderExtractMode) {
            LoaderExtractMode.CHAPTER -> "($EXTRACT_CHAPTER_LINKS_JS)();"
            LoaderExtractMode.PAPER -> "($EXTRACT_PAPER_LINKS_JS)(${JSONObject.quote(loaderPaperPrefix)});"
            LoaderExtractMode.YEAR_INDEX -> "($EXTRACT_YEAR_INDEX_JS)(${JSONObject.quote(loaderExamSlug)});"
        }
        runCatching {
            wv.evaluateJavascript(script) { raw ->
                val pending = loaderPending
                if (pending == null || pending.first != token) return@evaluateJavascript
                val decoded = runCatching {
                    if (raw.isNullOrBlank() || raw == "null") "" else JSONArray("[$raw]").optString(0, "")
                }.getOrDefault("")
                if ((decoded == "CF" || decoded == "[]") && allowRetry) {
                    mainHandler.postDelayed({
                        if (loaderPending?.first == token && loaderWebView === wv) {
                            dispatchLoaderExtract(wv, token, allowRetry = false)
                        }
                    }, 2200L)
                } else {
                    handleLoaderPayload(token, decoded)
                }
            }
        }.onFailure {
            handleLoaderPayload(token, "")
        }
    }

    private fun handleLoaderPayload(token: Int, payload: String) {
        val pending = loaderPending
        if (pending != null && pending.first == token) {
            loaderPending = null
            val safe = payload.takeIf { it.isNotBlank() && it.length <= MAX_BRIDGE_PAYLOAD_CHARS }
            pending.second.complete(safe)
        }
    }

    private fun destroyLoaderWebView() {
        val pending = loaderPending
        loaderPending = null
        pending?.second?.complete(null)
        val wv = loaderWebView ?: return
        loaderWebView = null
        runCatching {
            wv.stopLoading()
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
    }

    fun destroy() {
        stopTimer()
        buildJob?.cancel()
        refreshKeysJob?.cancel()
        revealJob?.cancel()
        isolationRetryJob?.cancel()
        hydrationGuardJob?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        QuickSearchGuard.blockedForActiveExam = false
        QuickSearchGuard.onBlocked = null
        currentAttempt?.takeIf { it.phase == AttemptPhase.RUNNING || it.phase == AttemptPhase.PAUSED }?.let { a ->
            val snap = ledger?.snapshot() ?: a.integrity
            val paused = if (a.phase == AttemptPhase.RUNNING) a.copy(phase = AttemptPhase.PAUSED, integrity = snap) else a.copy(integrity = snap)
            runCatching { activeFile.writeText(MockExamParser.encodeAttempt(paused).toString()) }
        }
        ledger = null
        scope.cancel()
        webView?.let { wv ->
            runCatching {
                wv.stopLoading()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
        }
        webView = null
        destroyLoaderWebView()
        webViewAlive = false
        onMessage = null
    }
}

/**
 * Pure ES5 script (no Kotlin template interpolation markers) that strictly isolates question #1
 * on a live `questions.examside.com` page across both nested-card and flat-sibling DOM layouts,
 * guards against Next.js hydration re-renders via a debounced `MutationObserver`, strips site
 * chrome & promo banners, hides (and in locked mode scrubs) answers & explanations during an
 * active test (`reveal = false`), blocks copy/selection/shortcut exfiltration (`lockInput = true`),
 * auto-expands solutions in review (`reveal = true`), and reports extracted key signals back to
 * [MockExamBridge.onQuestionReady]. Never falls back to revealing `document.body`.
 */
internal val EXAM_MODE_JS = """
function(reveal, hideMeta, lockInput, seq) {
  try {
    var root = document.documentElement;
    var styleId = 'nitepad-mock-exam-style';
    var styleEl = document.getElementById(styleId);
    if (!styleEl) {
      styleEl = document.createElement('style');
      styleEl.id = styleId;
      styleEl.textContent = [
        'html, body { margin: 0 !important; padding: 0 !important; background: #ffffff !important; overflow-x: hidden !important; }',
        'html.nitepad-exam-pending body { visibility: hidden !important; opacity: 0 !important; }',
        '.nitepad-mock-hidden, [data-np-hide="1"] { display: none !important; visibility: hidden !important; height: 0 !important; max-height: 0 !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; border: 0 !important; }',
        'html.nitepad-exam-locked .nitepad-exam-spoiler, html.nitepad-exam-locked [data-np-spoiler="1"] { display: none !important; visibility: hidden !important; }',
        'html.nitepad-exam-locked, html.nitepad-exam-locked * { -webkit-user-select: none !important; user-select: none !important; -webkit-touch-callout: none !important; }',
        'html.nitepad-exam-locked .nitepad-exam-nolick { pointer-events: none !important; }',
        'html.nitepad-exam-revealed .nitepad-exam-solution { display: block !important; visibility: visible !important; opacity: 1 !important; max-height: none !important; height: auto !important; overflow: visible !important; }',
        'html.nitepad-exam-revealed .nitepad-exam-stale, html.nitepad-exam-revealed [data-np-stale="1"] { display: none !important; }',
        'header, nav, footer, aside { display: none !important; }',
        '.nitepad-mock-card { max-width: 100% !important; width: 100% !important; margin: 0 !important; padding: 14px 16px 24px 16px !important; box-shadow: none !important; border: none !important; }',
        '.nitepad-mock-card img { max-width: 100% !important; height: auto !important; -webkit-user-drag: none !important; }',
        '.nitepad-mock-card table { max-width: 100% !important; overflow-x: auto !important; display: block !important; }'
      ].join('\n');
      (document.head || root).appendChild(styleEl);
    }

    var prevCfg = window.__npMockCfg;
    var cfg = {
      reveal: !!reveal,
      hideMeta: !!hideMeta,
      lockInput: lockInput === undefined ? !reveal : !!lockInput,
      seq: typeof seq === 'number' ? seq : (prevCfg ? prevCfg.seq : 0),
      lastSig: (prevCfg && prevCfg.seq === seq && prevCfg.reveal === !!reveal && prevCfg.hideMeta === !!hideMeta) ? prevCfg.lastSig : '',
      scrubbed: (prevCfg && prevCfg.seq === seq && prevCfg.reveal === !!reveal) ? prevCfg.scrubbed : false,
      scrubTimer: prevCfg ? prevCfg.scrubTimer : 0,
      lastSecAt: prevCfg ? prevCfg.lastSecAt : 0
    };
    window.__npMockCfg = cfg;

    function reportSec(kind, detail) {
      var now = Date.now ? Date.now() : 0;
      if (now && now - cfg.lastSecAt < 900) return;
      cfg.lastSecAt = now;
      try {
        if (window.NitepadMock && window.NitepadMock.onSecurityEvent) {
          window.NitepadMock.onSecurityEvent(String(kind), String(detail || '').slice(0, 120));
        }
      } catch (e) {}
    }

    if (!window.__npMockListenersInstalled && document.addEventListener) {
      window.__npMockListenersInstalled = true;
      var blockEv = function(e) {
        var c = window.__npMockCfg;
        if (!c || !c.lockInput) return;
        if (e.preventDefault) e.preventDefault();
        if (e.stopPropagation) e.stopPropagation();
        if (e.type !== 'selectstart') reportSec('copy_attempt', e.type);
        return false;
      };
      var evNames = ['copy', 'cut', 'contextmenu', 'dragstart', 'selectstart', 'beforecopy'];
      for (var ei = 0; ei < evNames.length; ei++) {
        document.addEventListener(evNames[ei], blockEv, true);
      }
      document.addEventListener('keydown', function(e) {
        var c = window.__npMockCfg;
        if (!c || !c.lockInput) return;
        var k = (e.key || '').toLowerCase();
        var mod = !!(e.ctrlKey || e.metaKey);
        var blocked = (k === 'f12' || k === 'printscreen') ||
          (mod && (k === 'c' || k === 'x' || k === 'a' || k === 'v' || k === 's' || k === 'p' || k === 'u' || k === 'f' || k === 'i' || k === 'j'));
        if (blocked) {
          if (e.preventDefault) e.preventDefault();
          if (e.stopPropagation) e.stopPropagation();
          reportSec('blocked_shortcut', 'web:' + k);
          return false;
        }
      }, true);
    }

    var MARK_TAIL = '(?:\\s*[\\(\\[]?\\s*[+\\uFF0B]\\s*\\d+(?:\\s*[-\\u2212\\u2013\\u2014,]\\s*\\d+)?\\s*[\\)\\]]?)?';
    var BADGE_CORE = '(?:MCQ\\s*\\((?:Single|More than One|Multiple|One or More)[^)]*\\)' +
      '|Single\\s+Correct(?:\\s+MCQ|\\s+Answer)?' +
      '|Multiple\\s+Correct(?:\\s+MCQ|\\s+Answer)?' +
      '|One\\s+or\\s+More\\s+Correct(?:\\s+MCQ|\\s+Answer)?' +
      '|Numerical(?:\\s+(?:Value|Type|Answer))?' +
      '|Integer(?:\\s+(?:Value|Type|Answer))?' +
      '|Match(?:ing)?\\s+(?:the\\s+)?(?:List|Column|Matrix)s?(?:\\s+MCQ|\\s+Type)?' +
      '|Matrix\\s+Match' +
      '|Paragraph(?:\\s+(?:Based|Type))?' +
      '|Comprehension(?:\\s+Type)?' +
      '|Assertion[\\s\\-&]+Reason(?:ing)?' +
      '|Fill\\s+in\\s+the\\s+Blank(?:s)?' +
      '|Subjective)';
    var strictBadgeRe = new RegExp('^' + BADGE_CORE + MARK_TAIL + '$', 'i');
    var hasMarkRe = /[+\uFF0B]\s*\d+/;
    var badgeExcludeTailRe = /(?:questions?|per\s+paper|series|subjects?|chapter\s+test|mock\s+test)$/i;
    var metaAnchorRe = /^(?:JEE\s+(?:Main|Advanced)|IIT[\s\-]+JEE|AIEEE)\s+(?:19|20)\d{2}(?:\s|$|\(|\-|:)/i;
    var metaExcludeRe = /(?:Test\s+Series|Ultimate\s+Online|ExamGOAL|Syllabus|subjects|Mock\s+Test|Plans\s+start|Access\s+valid|questions\s+per\s+paper)/i;
    var promoRe = /(?:Ultimate\s+Online\s+Test\s+Series|Transform\s+Your\s+JEE|Plans\s+start\s+at|Start\s+free\s+trial|Free\s+chapter\s+test|Test\s+yourself\s+on|Access\s+valid\s+till|Predictive\s+Percentile)/i;
    var stopHeadingRe = /^(?:Free\s+chapter\s+test|Test\s+yourself\s+on|Start\s+a\s+\d+-question\s+test|Similar\s+questions|Related\s+questions|More\s+questions|Recommended(?:\s+questions)?|Questions\s+Asked\s+from|Previous\s+Question|Next\s+Question|JEE\s+(?:Main|Advanced)\s+subjects|Browse\s+every\s+chapter|.+?\s+by\s+paper|(?:MCQ|Numerical|Integer|Match).*questions\s+per\s+paper)$/i;
    var expandBtnRe = /^(?:show|view|see|reveal|check|open)\s+(?:the\s+)?(?:answer|solution|explanation)(?:\s*(?:&|and)\s*(?:solution|explanation))?$/i;
    var structuralSkipTags = { SCRIPT: 1, STYLE: 1, LINK: 1, NOSCRIPT: 1, TEMPLATE: 1, META: 1 };

    function normText(el) {
      if (!el) return '';
      var raw = el.textContent;
      if (raw === undefined || raw === null) raw = el.innerText || '';
      return String(raw).replace(/\s+/g, ' ').trim();
    }

    function isHidden(el) {
      var cur = el;
      while (cur && cur !== root) {
        if (cur.getAttribute && cur.getAttribute('data-np-hide') === '1') return true;
        if (cur.classList && cur.classList.contains('nitepad-mock-hidden')) return true;
        cur = cur.parentElement;
      }
      return false;
    }

    function hideNode(el) {
      if (!el || el === document.body || el === root) return;
      if (structuralSkipTags[el.tagName]) return;
      if (el.classList) el.classList.add('nitepad-mock-hidden');
      if (el.setAttribute) el.setAttribute('data-np-hide', '1');
    }

    function clearMarks() {
      var clsList = ['nitepad-mock-hidden', 'nitepad-exam-spoiler', 'nitepad-exam-solution', 'nitepad-exam-stale', 'nitepad-exam-nolick', 'nitepad-mock-card'];
      for (var ci = 0; ci < clsList.length; ci++) {
        var nodes = document.querySelectorAll('.' + clsList[ci]);
        for (var ni = 0; ni < nodes.length; ni++) nodes[ni].classList.remove(clsList[ci]);
      }
      var attrs = ['data-np-hide', 'data-np-spoiler', 'data-np-stale'];
      for (var ai = 0; ai < attrs.length; ai++) {
        var an = document.querySelectorAll('[' + attrs[ai] + ']');
        for (var aj = 0; aj < an.length; aj++) an[aj].removeAttribute(attrs[ai]);
      }
    }

    function isChallengePage() {
      var ttl = (document.title || '').toLowerCase();
      if (ttl.indexOf('just a moment') >= 0 || ttl.indexOf('attention required') >= 0 || ttl.indexOf('checking your browser') >= 0) return true;
      if (document.getElementById('cf-browser-verification')) return true;
      if (document.querySelector('iframe[src*="challenges.cloudflare.com"], .cf-turnstile')) return true;
      return false;
    }

    function isInsideIgnoredChrome(el) {
      if (!el || !el.closest) return false;
      return !!el.closest('header, nav, footer, aside, script, style, noscript, svg, .katex, math, [data-np-promo="1"]');
    }

    function isBefore(a, b) {
      if (!a || !b || a === b) return false;
      if (a.compareDocumentPosition) {
        return (a.compareDocumentPosition(b) & 4) !== 0;
      }
      return false;
    }

    function findLCA(a, b) {
      if (!a || !b) return document.body;
      var cur = a;
      while (cur && cur !== root) {
        if (cur === b || (cur.contains && cur.contains(b))) return cur;
        cur = cur.parentElement;
      }
      return document.body;
    }

    function directChildContaining(parent, node) {
      if (!parent || !node) return null;
      var cur = node;
      while (cur && cur.parentElement && cur.parentElement !== parent) {
        cur = cur.parentElement;
      }
      return (cur && cur.parentElement === parent) ? cur : null;
    }

    function childIndex(parent, child) {
      var kids = parent.children;
      for (var i = 0; i < kids.length; i++) {
        if (kids[i] === child) return i;
      }
      return -1;
    }

    function hideAncestorsSiblings(el) {
      var walk = el;
      while (walk && walk !== document.body && walk.parentElement) {
        var parent = walk.parentElement;
        var kids = parent.children;
        for (var k = 0; k < kids.length; k++) {
          if (kids[k] !== walk) hideNode(kids[k]);
        }
        if (parent.style) {
          parent.style.margin = '0';
          parent.style.padding = '0';
          parent.style.maxWidth = '100%';
        }
        walk = parent;
      }
    }

    function hasBodyBeyond(container, hdr) {
      if (!container || !hdr) return false;
      var extra = normText(container).length - normText(hdr).length;
      if (extra >= 20) return true;
      var mediaSel = 'img, table, .katex, button, input, textarea, [role="radio"], [role="checkbox"], h2, h3';
      var mc = container.querySelectorAll ? container.querySelectorAll(mediaSel).length : 0;
      var hc = hdr.querySelectorAll ? hdr.querySelectorAll(mediaSel).length : 0;
      return mc > hc;
    }

    function containsPromoOrHeading(el, excludeEl) {
      if (!el || (excludeEl && el.contains && el.contains(excludeEl))) return false;
      if (el.tagName === 'H1') return true;
      if (el.querySelector && el.querySelector('h1, a[href*="room.examgoal.com"], a[href*="promotion_banner"], a[href*="/test?"]')) return true;
      var t = normText(el);
      return t.length > 0 && t.length < 1800 && promoRe.test(t);
    }

    function normPath(href) {
      if (!href) return '';
      var s = String(href).replace(/^https?:\/\/[^\/]+/i, '').split('#')[0].split('?')[0].replace(/\/+$/, '');
      return s.toLowerCase();
    }

    function hasAnswerHeading(el) {
      if (!el || !el.querySelectorAll) return false;
      var hs = el.querySelectorAll('h1, h2, h3, h4, h5');
      for (var i = 0; i < hs.length; i++) {
        var ht = normText(hs[i]).toLowerCase();
        if (ht === 'answer' || ht === 'correct answer' || ht === 'explanation' || ht === 'solution') return true;
      }
      return false;
    }

    function isInsidePromoBox(el) {
      if (promoRe.test(normText(el))) return true;
      var cur = el.parentElement;
      while (cur && cur !== document.body && cur.tagName !== 'MAIN' && cur.tagName !== 'ARTICLE') {
        var t = normText(cur);
        if (t.length >= 420) break;
        if (hasAnswerHeading(cur)) break;
        if (cur.querySelector && cur.querySelector('h1, [data-option], [role="radio"], [role="checkbox"], table')) break;
        var hasPromoLink = !!(cur.querySelector && cur.querySelector('a[href*="room.examgoal.com"], a[href*="promotion_banner"]'));
        var kidsLen = cur.children ? cur.children.length : 0;
        if (hasPromoLink && kidsLen <= 6) return true;
        if (kidsLen <= 5 && promoRe.test(t)) return true;
        cur = cur.parentElement;
      }
      return false;
    }

    function emit(obj) {
      var sig = [
        obj.isolated ? '1' : '0',
        obj.challenge ? '1' : '0',
        obj.pending ? '1' : '0',
        obj.badge || '',
        (obj.answer || '').length,
        (obj.explanation || '').length,
        (obj.options || []).join(','),
        obj.visibleMarkers || 0,
        cfg.reveal ? '1' : '0',
        cfg.hideMeta ? '1' : '0',
        cfg.seq
      ].join('|');
      if (sig === cfg.lastSig) return;
      cfg.lastSig = sig;
      obj.seq = cfg.seq;
      if (window.NitepadMock && window.NitepadMock.onQuestionReady) {
        window.NitepadMock.onQuestionReady(JSON.stringify(obj));
      }
    }

    function scheduleSpoilerScrub() {
      if (cfg.reveal || !cfg.lockInput || cfg.scrubbed) return;
      if (cfg.scrubTimer) clearTimeout(cfg.scrubTimer);
      cfg.scrubTimer = setTimeout(function() {
        var c = window.__npMockCfg;
        if (!c || c.reveal || !c.lockInput || c.scrubbed) return;
        window.__npMockApplying = true;
        try {
          c.scrubbed = true;
          var sp = document.querySelectorAll('[data-np-spoiler="1"]');
          for (var i = 0; i < sp.length; i++) {
            var node = sp[i];
            if (node.classList && node.classList.contains('nitepad-mock-card')) continue;
            if (node.setAttribute) node.setAttribute('aria-hidden', 'true');
            var kids = node.querySelectorAll ? node.querySelectorAll('*') : [];
            if (kids.length === 0) {
              node.textContent = '';
            } else {
              for (var j = 0; j < kids.length; j++) {
                if (!kids[j].children || kids[j].children.length === 0) {
                  kids[j].textContent = '';
                }
              }
            }
          }
        } finally {
          window.__npMockApplying = false;
        }
      }, 800);
    }

    function apply() {
      if (window.__npMockApplying) return;
      window.__npMockApplying = true;
      try {
        var c = window.__npMockCfg || cfg;
        if (c.reveal) {
          root.classList.remove('nitepad-exam-locked');
          root.classList.add('nitepad-exam-revealed');
        } else {
          root.classList.remove('nitepad-exam-revealed');
          root.classList.add('nitepad-exam-locked');
        }

        if (isChallengePage()) {
          root.classList.add('nitepad-exam-pending');
          emit({ isolated: false, challenge: true, pending: false, badge: '', answer: '', explanation: '', options: [], visibleMarkers: 0 });
          return;
        }

        clearMarks();

        var body = document.body;
        if (!body) {
          root.classList.add('nitepad-exam-pending');
          emit({ isolated: false, challenge: false, pending: true, badge: '', answer: '', explanation: '', options: [], visibleMarkers: 0 });
          return;
        }

        // 1. Collect raw question-start anchors (strict standalone badges & exam-shift lines).
        var rawAnchors = [];
        var badgeEls = [];
        var metaEls = [];
        var allEls = body.querySelectorAll('div, span, p, h1, h2, h3, h4, h5, li, section, article, button');
        for (var i = 0; i < allEls.length; i++) {
          var el = allEls[i];
          if (el.children && el.children.length > 8) continue;
          if (isInsideIgnoredChrome(el)) continue;
          if (el.closest && el.closest('a')) continue;
          var txt = normText(el);
          if (txt.length < 6 || txt.length > 108) continue;

          if (txt.length <= 96 && strictBadgeRe.test(txt) && !badgeExcludeTailRe.test(txt)) {
            if (!isInsidePromoBox(el)) badgeEls.push(el);
          }
          if (txt.length >= 12 && el.tagName !== 'H1' && metaAnchorRe.test(txt) && !metaExcludeRe.test(txt)) {
            if (!isInsidePromoBox(el)) metaEls.push(el);
          }
        }

        function keepDeepest(list) {
          var out = [];
          for (var a = 0; a < list.length; a++) {
            var item = list[a];
            var hasDesc = false;
            for (var b = 0; b < list.length; b++) {
              if (a !== b && item.contains && item.contains(list[b])) {
                hasDesc = true;
                break;
              }
            }
            if (!hasDesc) out.push(item);
          }
          return out;
        }

        var deepBadges = keepDeepest(badgeEls);
        var deepMetas = keepDeepest(metaEls);
        for (var bi = 0; bi < deepBadges.length; bi++) {
          var bel = deepBadges[bi];
          var btxt = normText(bel);
          // Include adjacent +4-1 marking if wrapped one level up in a tight badge row.
          var bParent = bel.parentElement;
          if (!hasMarkRe.test(btxt) && bParent && bParent !== body) {
            var ptxt = normText(bParent);
            if (ptxt.length <= 96 && strictBadgeRe.test(ptxt) && hasMarkRe.test(ptxt)) {
              btxt = ptxt;
              bel = bParent;
            }
          }
          rawAnchors.push({ type: 'badge', el: bel, text: btxt, hasMark: hasMarkRe.test(btxt) });
        }
        for (var mi = 0; mi < deepMetas.length; mi++) {
          rawAnchors.push({ type: 'meta', el: deepMetas[mi], text: normText(deepMetas[mi]), hasMark: false });
        }

        rawAnchors.sort(function(x, y) {
          if (x.el === y.el) return x.type === 'meta' ? -1 : 1;
          return isBefore(x.el, y.el) ? -1 : 1;
        });

        // 2. Coalesce adjacent (meta, badge) pairs belonging to the same question header.
        // Works for both wrapped headers (.q-header > [meta, badge]) and flat siblings (q > [meta, badge, stem]).
        function isAdjacentHeaderPair(nodeA, nodeB) {
          if (!nodeA || !nodeB) return { ok: false, tightLca: null };
          if (nodeA === nodeB || (nodeA.contains && nodeA.contains(nodeB)) || (nodeB.contains && nodeB.contains(nodeA))) {
            return { ok: true, tightLca: (nodeA.contains && nodeA.contains(nodeB)) ? nodeA : nodeB };
          }
          var lca = findLCA(nodeA, nodeB);
          if (!lca || lca === root) return { ok: false, tightLca: null };
          var b1 = directChildContaining(lca, nodeA);
          var b2 = directChildContaining(lca, nodeB);
          if (!b1 || !b2 || b1 === b2) return { ok: false, tightLca: null };
          var i1 = childIndex(lca, b1);
          var i2 = childIndex(lca, b2);
          if (i1 < 0 || i2 < 0) return { ok: false, tightLca: null };
          var lo = i1 < i2 ? i1 : i2;
          var hi = i1 < i2 ? i2 : i1;
          if (hi - lo > 2) return { ok: false, tightLca: null };
          var extra1 = normText(b1).length - normText(nodeA).length;
          var extra2 = normText(b2).length - normText(nodeB).length;
          if (extra1 > 24 || extra2 > 24) return { ok: false, tightLca: null };
          var kids = lca.children;
          for (var mid = lo + 1; mid < hi; mid++) {
            var midNode = kids[mid];
            if (midNode.tagName === 'P' || hasAnswerHeading(midNode)) return { ok: false, tightLca: null };
            if (normText(midNode).length > 20) return { ok: false, tightLca: null };
          }
          var lcaExtra = normText(lca).length - normText(b1).length - normText(b2).length;
          var isTight = lca !== body && lca.tagName !== 'MAIN' && lca.tagName !== 'ARTICLE' &&
            !hasAnswerHeading(lca) && lcaExtra <= 32 &&
            !(lca.querySelector && lca.querySelector('h1, [data-option], [role="radio"], [role="checkbox"], table'));
          return { ok: true, tightLca: isTight ? lca : null };
        }

        function containsAnyAnchor(box, marker) {
          if (!box || !box.contains || !marker) return false;
          if (marker.headerEl && box.contains(marker.headerEl)) return true;
          if (marker.metaEl && box.contains(marker.metaEl)) return true;
          if (marker.badgeEl && box.contains(marker.badgeEl)) return true;
          return false;
        }

        var markers = [];
        for (var ri = 0; ri < rawAnchors.length; ri++) {
          var ra = rawAnchors[ri];
          var last = markers.length > 0 ? markers[markers.length - 1] : null;
          var merged = false;
          if (last) {
            var diffType = (ra.type === 'badge' && !last.badgeEl) || (ra.type === 'meta' && !last.metaEl);
            var nestedSame = (last.headerEl.contains && last.headerEl.contains(ra.el)) ||
              (ra.el.contains && ra.el.contains(last.headerEl));
            if (diffType || nestedSame) {
              var adj = isAdjacentHeaderPair(last.headerEl, ra.el);
              if (adj.ok) {
                if (adj.tightLca) last.headerEl = adj.tightLca;
                if (ra.type === 'badge' && (!last.badgeEl || (ra.hasMark && !last.hasMark))) {
                  last.badgeEl = ra.el;
                  last.badgeText = ra.text;
                  last.hasMark = ra.hasMark;
                }
                if (ra.type === 'meta' && !last.metaEl) {
                  last.metaEl = ra.el;
                  last.metaText = ra.text;
                }
                last.paired = !!(last.badgeEl && last.metaEl);
                merged = true;
              }
            }
          }
          if (!merged) {
            markers.push({
              headerEl: ra.el,
              badgeEl: ra.type === 'badge' ? ra.el : null,
              metaEl: ra.type === 'meta' ? ra.el : null,
              badgeText: ra.type === 'badge' ? ra.text : '',
              metaText: ra.type === 'meta' ? ra.text : '',
              hasMark: ra.hasMark,
              paired: false
            });
          }
        }

        // 3. Pick M0 (first paired marker preferred, then marked badge, then meta, then standalone badge).
        var m0Idx = -1;
        for (var p1 = 0; p1 < markers.length; p1++) {
          if (markers[p1].paired) { m0Idx = p1; break; }
        }
        if (m0Idx < 0) {
          for (var p2 = 0; p2 < markers.length; p2++) {
            if (markers[p2].hasMark) { m0Idx = p2; break; }
          }
        }
        if (m0Idx < 0) {
          for (var p3 = 0; p3 < markers.length; p3++) {
            if (markers[p3].metaEl) { m0Idx = p3; break; }
          }
        }
        if (m0Idx < 0 && markers.length > 0) m0Idx = 0;

        if (m0Idx < 0) {
          root.classList.add('nitepad-exam-pending');
          emit({ isolated: false, challenge: false, pending: true, badge: '', answer: '', explanation: '', options: [], visibleMarkers: 0 });
          return;
        }

        var m0 = markers[m0Idx];
        var subsequentMarkers = [];
        for (var sm = m0Idx + 1; sm < markers.length; sm++) {
          var cand = markers[sm];
          if (m0.headerEl.contains && m0.headerEl.contains(cand.headerEl)) continue;
          if (cand.headerEl.contains && cand.headerEl.contains(m0.headerEl)) continue;
          if (isBefore(m0.headerEl, cand.headerEl)) {
            subsequentMarkers.push(cand);
          }
        }

        // 4. Collect trailing stop markers strictly after M0 (Q2+, Free chapter test, by paper, 2nd Answer/Explanation, other question links).
        var stops = [];
        function addStop(node) {
          if (!node || node === body || node === root) return;
          if (node === m0.headerEl || node === m0.metaEl || node === m0.badgeEl) return;
          if (containsAnyAnchor(node, m0)) return;
          if (m0.headerEl.contains && m0.headerEl.contains(node)) return;
          if (isBefore(m0.headerEl, node)) stops.push(node);
        }

        for (var si = 0; si < subsequentMarkers.length; si++) {
          addStop(subsequentMarkers[si].headerEl);
        }

        var testLinks = body.querySelectorAll('a[href*="/test?"]');
        for (var tl = 0; tl < testLinks.length; tl++) {
          addStop(testLinks[tl]);
        }

        var curPath = normPath((window.location && window.location.pathname) || '');
        var qLinks = body.querySelectorAll('a[href*="/past-years/jee/question/"]');
        for (var ql = 0; ql < qLinks.length; ql++) {
          var qp = normPath(qLinks[ql].getAttribute('href'));
          if (qp && qp !== curPath) addStop(qLinks[ql]);
        }

        var ansCount = 0;
        var expCount = 0;
        var allHeadings = body.querySelectorAll('h1, h2, h3, h4, h5, div, span, p');
        for (var hi = 0; hi < allHeadings.length; hi++) {
          var hn = allHeadings[hi];
          if (!isBefore(m0.headerEl, hn)) continue;
          if (hn.children && hn.children.length > 3) continue;
          if (isInsideIgnoredChrome(hn)) continue;
          var htxt = normText(hn);
          if (htxt.length < 4 || htxt.length > 200) continue;
          var hlow = htxt.toLowerCase();
          if (/^H[1-5]$/.test(hn.tagName)) {
            if (hlow === 'answer' || hlow === 'correct answer') {
              ansCount++;
              if (ansCount >= 2) addStop(hn);
            } else if (hlow === 'explanation' || hlow === 'solution') {
              expCount++;
              if (expCount >= 2) addStop(hn);
            }
          }
          if (stopHeadingRe.test(htxt)) {
            addStop(hn);
          }
        }

        var boundary = null;
        for (var st = 0; st < stops.length; st++) {
          if (!boundary || isBefore(stops[st], boundary)) {
            boundary = stops[st];
          }
        }

        // 5. Isolate strictly Q1 via LCA slice [q1Branch, boundaryBranch) or single-question wrapper.
        var card = null;
        var q1Branch = null;
        if (boundary) {
          var lcaRoot = findLCA(m0.headerEl, boundary);
          q1Branch = directChildContaining(lcaRoot, m0.headerEl);
          var bBranch = directChildContaining(lcaRoot, boundary);
          if (q1Branch && bBranch && q1Branch !== bBranch) {
            var q1Idx = childIndex(lcaRoot, q1Branch);
            var bIdx = childIndex(lcaRoot, bBranch);
            if (q1Idx >= 0 && bIdx > q1Idx) {
              var lKids = lcaRoot.children;
              for (var lk = 0; lk < lKids.length; lk++) {
                if (lk < q1Idx || lk >= bIdx) hideNode(lKids[lk]);
              }
              if (lcaRoot !== body) hideAncestorsSiblings(lcaRoot);
              card = (bIdx === q1Idx + 1) ? q1Branch : lcaRoot;
            }
          }
        } else {
          var cur = m0.headerEl;
          var cleanBest = null;
          var bodyBest = null;
          while (cur && cur !== body) {
            var clen = normText(cur).length;
            var hasBody = hasBodyBeyond(cur, m0.headerEl);
            if (clen <= 60000) {
              if (hasBody && !containsPromoOrHeading(cur, null)) cleanBest = cur;
              if (hasBody && !bodyBest) bodyBest = cur;
            }
            cur = cur.parentElement;
          }
          card = cleanBest || bodyBest || m0.headerEl;
          if (card && card !== body) {
            hideAncestorsSiblings(card);
            q1Branch = card;
          }
        }

        if (!card || card === body && !boundary) {
          root.classList.add('nitepad-exam-pending');
          emit({ isolated: false, challenge: false, pending: true, badge: '', answer: '', explanation: '', options: [], visibleMarkers: 0 });
          return;
        }

        if (card.classList) card.classList.add('nitepad-mock-card');

        // 6. Trim leading promos, chapter H1, and standalone "1" pill inside q1Branch before M0.
        if (q1Branch) {
          var leadWalk = m0.headerEl;
          while (leadWalk && leadWalk !== q1Branch.parentElement && leadWalk !== body) {
            var sibPrev = leadWalk.previousElementSibling;
            while (sibPrev) {
              var prevNext = sibPrev.previousElementSibling;
              var spTxt = normText(sibPrev);
              if (containsPromoOrHeading(sibPrev, m0.headerEl) ||
                (/^Q?\.?\s*1$/i.test(spTxt) && spTxt.length <= 4 && (!sibPrev.closest || !sibPrev.closest('.katex, math, table, button, li, p')))) {
                hideNode(sibPrev);
              }
              sibPrev = prevNext;
            }
            leadWalk = leadWalk.parentElement;
          }
        }

        // Also hide standalone "1" pill placed inside M0.headerEl before the meta/badge node.
        var firstAnchorNode = m0.metaEl || m0.badgeEl;
        if (firstAnchorNode && m0.headerEl) {
          var hdrKids = m0.headerEl.querySelectorAll('div, span, p');
          for (var hk = 0; hk < hdrKids.length; hk++) {
            var hkn = hdrKids[hk];
            if (hkn === firstAnchorNode || (hkn.contains && hkn.contains(firstAnchorNode))) continue;
            if (hkn.children && hkn.children.length > 0) continue;
            if (isBefore(hkn, firstAnchorNode) && /^Q?\.?\s*1$/i.test(normText(hkn))) {
              hideNode(hkn);
            }
          }
        }

        // 7. Defense-in-depth inside card: hide promo links/blocks, duplicate H1, and any surviving Q2+ stop nodes.
        var promoLinks = card.querySelectorAll('a[href*="room.examgoal.com"], a[href*="promotion_banner"], a[href*="/test?"]');
        for (var pl = 0; pl < promoLinks.length; pl++) {
          if (isHidden(promoLinks[pl])) continue;
          var best = promoLinks[pl];
          var box = promoLinks[pl].parentElement;
          while (box && box !== card && box !== body && !containsAnyAnchor(box, m0) && normText(box).length < 1800) {
            best = box;
            box = box.parentElement;
          }
          hideNode(best);
        }

        var blocks = card.querySelectorAll('section, article, div, aside, h1');
        for (var bl = 0; bl < blocks.length; bl++) {
          var blk = blocks[bl];
          if (blk === card || isHidden(blk)) continue;
          if (containsAnyAnchor(blk, m0)) continue;
          if (blk.tagName === 'H1') {
            hideNode(blk);
            continue;
          }
          var bt = normText(blk);
          if (bt.length > 0 && bt.length < 1200 && promoRe.test(bt)) {
            hideNode(blk);
          }
        }

        for (var ds = 0; ds < stops.length; ds++) {
          var sn = stops[ds];
          if (card.contains && card.contains(sn) && !isHidden(sn)) {
            var cut = sn;
            while (cut.parentElement && cut.parentElement !== card && !containsAnyAnchor(cut.parentElement, m0)) {
              cut = cut.parentElement;
            }
            var tail = cut;
            while (tail) {
              hideNode(tail);
              tail = tail.nextElementSibling;
            }
          }
        }

        // 8. Extract & guard Q1's own Answer, Explanation, and option signals (strictly visible subtree).
        var answerText = '';
        var explanationText = '';
        var domOptions = [];

        function markSolution(node) {
          if (!node || node === card || node === body || isHidden(node)) return;
          if (node.contains && node.contains(m0.headerEl)) return;
          node.classList.add('nitepad-exam-spoiler');
          node.classList.add('nitepad-exam-solution');
          if (node.setAttribute) {
            node.setAttribute('data-np-spoiler', '1');
            if (!c.reveal) node.setAttribute('aria-hidden', 'true');
          }
          if (c.reveal) {
            var anc = node;
            while (anc && anc !== card && anc !== body && !isHidden(anc)) {
              anc.classList.remove('hidden');
              if (anc.removeAttribute) anc.removeAttribute('hidden');
              if (anc.getAttribute && anc.getAttribute('aria-hidden') === 'true') anc.setAttribute('aria-hidden', 'false');
              anc = anc.parentElement;
            }
          }
        }

        var headings = card.querySelectorAll('h1, h2, h3, h4, h5');
        for (var h = 0; h < headings.length; h++) {
          var hd = headings[h];
          if (isHidden(hd)) continue;
          var ht = normText(hd).toLowerCase();
          if (ht === 'answer' || ht === 'correct answer' || ht === 'explanation' || ht === 'solution') {
            var sectionBox = hd.parentElement;
            var collected = '';
            if (sectionBox && sectionBox !== card && sectionBox !== body && (!sectionBox.contains || !sectionBox.contains(m0.headerEl)) && normText(sectionBox).length < 55000) {
              markSolution(sectionBox);
              collected = normText(sectionBox);
            } else {
              markSolution(hd);
              var sib = hd.nextElementSibling;
              while (sib) {
                if (isHidden(sib)) { sib = sib.nextElementSibling; continue; }
                var stTxt = normText(sib);
                if (/^(?:answer|correct answer|explanation|solution)$/i.test(stTxt) || strictBadgeRe.test(stTxt) || metaAnchorRe.test(stTxt)) break;
                markSolution(sib);
                collected += ' ' + stTxt;
                sib = sib.nextElementSibling;
              }
            }
            if (ht.indexOf('answer') !== -1 && !answerText) answerText = collected;
            if ((ht === 'explanation' || ht === 'solution') && !explanationText) explanationText = collected;
          }
        }

        var seenOpt = {};
        var optNodes = card.querySelectorAll('button, label, li, [role="radio"], [role="checkbox"], [data-option], [data-correct], [data-is-correct]');
        var visibleCorrectOpts = [];
        for (var o = 0; o < optNodes.length; o++) {
          var on = optNodes[o];
          if (isHidden(on)) continue;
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
            if (!c.reveal) on.classList.add('nitepad-exam-nolick');
            var isMarked = on.getAttribute && (
              on.getAttribute('data-correct') === 'true' ||
              on.getAttribute('data-is-correct') === 'true' ||
              on.getAttribute('aria-checked') === 'true'
            );
            if (isMarked && !seenOpt[letter]) {
              seenOpt[letter] = true;
              visibleCorrectOpts.push(letter);
            }
            if (!c.reveal && on.removeAttribute) {
              on.removeAttribute('data-correct');
              on.removeAttribute('data-is-correct');
              on.removeAttribute('aria-checked');
              on.removeAttribute('aria-selected');
            }
          }
        }
        if (visibleCorrectOpts.length >= 1 && visibleCorrectOpts.length <= 4) {
          domOptions = visibleCorrectOpts;
        }

        var inputs = card.querySelectorAll('input, textarea');
        for (var ip = 0; ip < inputs.length; ip++) {
          var inp = inputs[ip];
          if (isHidden(inp)) continue;
          var wrap = inp.closest ? (inp.closest('form') || inp.parentElement) : inp.parentElement;
          var target = (wrap && wrap !== card && wrap !== body && (!wrap.contains || !wrap.contains(m0.headerEl))) ? wrap : inp;
          target.classList.add('nitepad-exam-spoiler');
          if (target.setAttribute) target.setAttribute('data-np-spoiler', '1');
          var itype = (inp.getAttribute && (inp.getAttribute('type') || '') || '').toLowerCase();
          if (itype !== 'radio' && itype !== 'checkbox') {
            target.classList.add('nitepad-exam-stale');
            if (target.setAttribute) target.setAttribute('data-np-stale', '1');
          }
        }

        var micro = card.querySelectorAll('span, div, p');
        for (var m = 0; m < micro.length; m++) {
          var me = micro[m];
          if (isHidden(me) || (me.children && me.children.length > 2)) continue;
          var mt = normText(me);
          if (mt === 'Your answer' || mt === 'Your answer \u2014' || mt === 'Your answer\u2014' || mt === 'Your answer -' || mt === 'Your answer-') {
            me.classList.add('nitepad-exam-spoiler');
            me.classList.add('nitepad-exam-stale');
            if (me.setAttribute) {
              me.setAttribute('data-np-spoiler', '1');
              me.setAttribute('data-np-stale', '1');
            }
          } else if (mt === 'Correct' || mt === 'Incorrect' || mt === 'CorrectYour answer' || mt === 'Your answerCorrect' || mt === 'Correct Your answer' || mt === 'IncorrectYour answer' || mt === 'Incorrect Your answer') {
            me.classList.add('nitepad-exam-spoiler');
            if (me.setAttribute) me.setAttribute('data-np-spoiler', '1');
          } else if (c.hideMeta && !c.reveal && metaAnchorRe.test(mt) && mt.length <= 108 && (!m0.badgeEl || !me.contains || !me.contains(m0.badgeEl))) {
            me.classList.add('nitepad-exam-spoiler');
            if (me.setAttribute) me.setAttribute('data-np-spoiler', '1');
          }
        }

        if (c.reveal) {
          var dets = card.querySelectorAll('details');
          for (var d = 0; d < dets.length; d++) {
            if (!isHidden(dets[d])) dets[d].open = true;
          }
          var btns = card.querySelectorAll('button, [role="button"], summary');
          for (var bti = 0; bti < btns.length; bti++) {
            var btn = btns[bti];
            if (isHidden(btn)) continue;
            if (btn.getAttribute && btn.getAttribute('data-nitepad-expanded') === '1') continue;
            var btx = normText(btn);
            if (btx.length > 0 && btx.length <= 42 && expandBtnRe.test(btx)) {
              if (btn.setAttribute) btn.setAttribute('data-nitepad-expanded', '1');
              try { btn.click(); } catch (ce) {}
            }
          }
        }

        // Verify strictly 1 question marker remains visible.
        var visibleMarkers = 1;
        for (var vm = 0; vm < subsequentMarkers.length; vm++) {
          if (!isHidden(subsequentMarkers[vm].headerEl)) visibleMarkers++;
        }

        if (visibleMarkers > 1) {
          root.classList.add('nitepad-exam-pending');
          emit({ isolated: false, challenge: false, pending: false, badge: '', answer: '', explanation: '', options: [], visibleMarkers: visibleMarkers });
          return;
        }

        root.classList.remove('nitepad-exam-pending');
        var reportedBadge = m0.badgeText || m0.metaText || '';
        emit({
          isolated: true,
          challenge: false,
          pending: false,
          badge: reportedBadge.slice(0, 120),
          answer: answerText.trim().slice(0, 500),
          explanation: explanationText.trim().slice(-1400),
          options: domOptions,
          visibleMarkers: visibleMarkers
        });

        scheduleSpoilerScrub();
      } finally {
        window.__npMockApplying = false;
      }
    }

    apply();

    // Debounced MutationObserver keeps Q1 isolated across Next.js hydration and late DOM updates.
    if (!window.__npMockObserver && typeof MutationObserver !== 'undefined') {
      var obsTimer = 0;
      window.__npMockObserver = new MutationObserver(function() {
        if (window.__npMockApplying) return;
        if (obsTimer) clearTimeout(obsTimer);
        obsTimer = setTimeout(apply, 60);
      });
      window.__npMockObserver.observe(root, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['class', 'style', 'hidden', 'data-np-hide']
      });
    }
  } catch (err) {
    try {
      if (document && document.documentElement) document.documentElement.classList.add('nitepad-exam-pending');
      if (window.NitepadMock && window.NitepadMock.onQuestionReady) {
        window.NitepadMock.onQuestionReady(JSON.stringify({ isolated: false, challenge: false, pending: false, badge: '', answer: '', explanation: '', options: [], seq: typeof seq === 'number' ? seq : 0 }));
      }
    } catch (e2) {}
  }
}
""".trimIndent()

/** Compact pure-ES5 DOM walker for ExamSIDE chapter pages (returns `"CF"` on Cloudflare challenge). */
private val EXTRACT_CHAPTER_LINKS_JS = """
function() {
  try {
    var ttl = (document.title || '').toLowerCase();
    if (ttl.indexOf('just a moment') >= 0 || ttl.indexOf('attention required') >= 0 || document.getElementById('cf-browser-verification')) {
      return 'CF';
    }
    var nodes = document.querySelectorAll('h2, a[href*="/past-years/jee/question/"]');
    var heading = '';
    var out = [];
    var seen = {};
    var maxItems = 420;
    for (var i = 0; i < nodes.length && out.length < maxItems; i++) {
      var el = nodes[i];
      if (el.tagName === 'H2') {
        heading = (el.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 120);
        continue;
      }
      if (!heading) continue;
      var href = el.getAttribute('href') || '';
      if (!href || seen[href]) continue;
      seen[href] = 1;
      var txt = (el.textContent || '').replace(/\s+/g, ' ').trim();
      if (txt.length > 360) txt = txt.slice(0, 260) + ' ' + txt.slice(-90);
      out.push({
        h: heading,
        u: href,
        t: txt,
        im: !!el.querySelector('img'),
        tb: !!el.querySelector('table'),
        kx: el.querySelectorAll ? Math.min(el.querySelectorAll('.katex').length, 40) : 0
      });
    }
    return JSON.stringify(out);
  } catch (e) {
    return '[]';
  }
}
""".trimIndent()

/** Compact pure-ES5 DOM walker for ExamSIDE year-wise paper pages. */
private val EXTRACT_PAPER_LINKS_JS = """
function(prefix) {
  try {
    var ttl = (document.title || '').toLowerCase();
    if (ttl.indexOf('just a moment') >= 0 || ttl.indexOf('attention required') >= 0 || document.getElementById('cf-browser-verification')) {
      return 'CF';
    }
    var nodes = document.querySelectorAll('h2, a[href*="/past-years/"]');
    var heading = '';
    var out = [];
    var seen = {};
    for (var i = 0; i < nodes.length && out.length < 240; i++) {
      var el = nodes[i];
      if (el.tagName === 'H2') {
        heading = (el.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 80);
        continue;
      }
      if (!heading) continue;
      var href = el.getAttribute('href') || '';
      if (!href || seen[href]) continue;
      if (href.indexOf(prefix) < 0 && href.indexOf('/past-years/jee/question/') < 0) continue;
      seen[href] = 1;
      var txt = (el.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 240);
      out.push({
        h: heading,
        u: href,
        t: txt,
        im: !!el.querySelector('img'),
        tb: !!el.querySelector('table'),
        kx: el.querySelectorAll ? Math.min(el.querySelectorAll('.katex').length, 40) : 0
      });
    }
    return JSON.stringify(out);
  } catch (e) {
    return '[]';
  }
}
""".trimIndent()

/** Compact pure-ES5 DOM walker for ExamSIDE year-wise index pages. */
private val EXTRACT_YEAR_INDEX_JS = """
function(examSlug) {
  try {
    var ttl = (document.title || '').toLowerCase();
    if (ttl.indexOf('just a moment') >= 0 || ttl.indexOf('attention required') >= 0 || document.getElementById('cf-browser-verification')) {
      return 'CF';
    }
    var needle = '/past-years/year-wise/jee/' + examSlug + '/';
    var nodes = document.querySelectorAll('a[href*="' + needle + '"]');
    var out = [];
    var seen = {};
    for (var i = 0; i < nodes.length && out.length < 360; i++) {
      var el = nodes[i];
      var href = el.getAttribute('href') || '';
      if (!href || seen[href]) continue;
      seen[href] = 1;
      var txt = (el.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 140);
      out.push({ u: href, t: txt });
    }
    return JSON.stringify(out);
  } catch (e) {
    return '[]';
  }
}
""".trimIndent()

