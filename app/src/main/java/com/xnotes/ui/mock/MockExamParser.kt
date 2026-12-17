package com.xnotes.ui.mock

import com.xnotes.ui.ExamSideUrl
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale

/**
 * Pure-Kotlin HTML/text parsers for `questions.examside.com` pages and forward-compatible JSON
 * codecs for mock test attempts, history, and the on-device chapter PYQ index cache.
 */
object MockExamParser {

    private val HTML_TOKEN_RE = Regex(
        """<(h[23])\b[^>]*>(.*?)</\1>|<a\b[^>]*\bhref\s*=\s*(?:"([^"]+)"|'([^']+)'|([^\s>]+))[^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val TAG_RE = Regex("""<[^>]+>""")
    private val SCRIPT_STYLE_RE = Regex("""<(script|style|noscript)\b[^>]*>.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val WS_RE = Regex("""\s+""")
    private val QUESTION_PATH_RE = Regex("""^/past-years/jee/question/([a-z0-9-]+)$""", RegexOption.IGNORE_CASE)
    private val PAPER_SLUG_RE = Regex("""^/past-years/year-wise/jee/(jee-main|jee-advanced)/([a-z0-9-]+)$""", RegexOption.IGNORE_CASE)
    private val MATCH_HINT_RE = Regex("""\bmatch\s+(?:the\s+)?(?:list|column)s?\b""", RegexOption.IGNORE_CASE)
    private val EXAM_LABEL_RE = Regex("""(?:JEE\s+(?:Main|Advanced)|IIT[- ]JEE)\s+(?:19|20)\d{2}[^\n<|]{0,55}""", RegexOption.IGNORE_CASE)
    private val YEAR_RE = Regex("""\b((?:19|20)\d{2})\b""")
    private val DATE_LABEL_RE = Regex("""\b(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\s+\d{1,2},\s+\d{4}\b""")

    private val BADGE_MARKING_RE = Regex("""\+\s*(\d+)\s*[-−–]\s*(\d+)""")
    private val NUM_RANGE_RE = Regex("""(-?\d+(?:\.\d+)?)\s*(?:to|–|—|\s-\s)\s*(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val NUM_ANSWER_RE = Regex(
        """(?:(?:correct\s+)?answer|ans\.?)\s*(?:is|=|:|-|−)\s*(-?\d+(?:\.\d+)?)(?!\s*(?:to|–|—))""",
        RegexOption.IGNORE_CASE,
    )
    private val NUM_BARE_RE = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*\.?\s*$""")

    private val OPT_CLAUSE_CAPTURE_RE = Regex(
        """(?:correct\s+(?:options?|answers?)\s*(?:is\s*\(?are\)?|are|is|:|=)|(?:answer|ans\.?)\s*(?:is|:|=)|(?:hence|therefore|thus),?\s*(?:the\s+)?options?)\s*([^\n.;!?]{1,42})""",
        RegexOption.IGNORE_CASE,
    )
    private val OPT_PAREN_RE = Regex("""\(([A-D])\)""")
    private val OPT_SINGLE_TRAILING_RE = Regex("""\boption\s*\(?([A-D])\)?\s*(?:is\s*(?:the\s*)?correct(?:\s*option)?|only)?\s*\.?\s*$""", RegexOption.IGNORE_CASE)
    private val OPT_IS_CORRECT_RE = Regex("""(?:hence|therefore|thus|so)?,?\s*(?:options?\s*)?\(([A-D])\)(?:\s*(?:,|and|&)\s*\(([A-D])\))*\s*(?:is|are)\s*(?:the\s*)?correct""", RegexOption.IGNORE_CASE)
    private val OPT_TOKEN_LIST_RE = Regex("""^(?:\s*(?:options?|only|and|,|&|\(|\)|\b[A-D]\b)\s*)+$""")
    private val OPT_LETTER_RE = Regex("""\b([A-D])\b""")

    private val FIRST_BADGE_RE = Regex(
        """(MCQ\s*\((?:Single|More than One|Multiple)[^)]*\)|Numerical|Integer)\s*(\+\s*\d+\s*[-−–]\s*\d+)?""",
        RegexOption.IGNORE_CASE,
    )
    private val ANSWER_SECTION_RE = Regex(
        """<h[234]\b[^>]*>\s*Answer\s*</h[234]>(.*?)(?:<h[234]\b|</section>|</article>|$)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val EXPLANATION_SECTION_RE = Regex(
        """<h[234]\b[^>]*>\s*Explanation\s*</h[234]>(.*?)(?:<h[23]\b|Recommended|Transform Your JEE|$)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    /**
     * Parses an ExamSIDE chapter page HTML into objective PYQ references grouped by their `<h2>`
     * question-type heading. Skips `Subjective`, `Fill in the Blanks`, `True or False`, the top
     * `Start practice` CTA, duplicates, and any link outside `questions.examside.com`.
     */
    fun parseChapterPage(html: String, chapter: SyllabusChapter): List<IndexedPyq> {
        val cleaned = SCRIPT_STYLE_RE.replace(html, " ")
        val out = ArrayList<IndexedPyq>()
        val seenUrls = HashSet<String>()
        var currentKind: QuestionKind? = null

        for (m in HTML_TOKEN_RE.findAll(cleaned)) {
            val headingTag = m.groupValues[1]
            if (headingTag.isNotEmpty()) {
                val headingText = plainText(m.groupValues[2])
                if (headingTag.equals("h2", ignoreCase = true)) {
                    currentKind = headingToQuestionKind(headingText)
                }
                continue
            }
            val kind = currentKind ?: continue
            val rawHref = m.groupValues[3].ifEmpty { m.groupValues[4] }.ifEmpty { m.groupValues[5] }
            val normalized = normalizeExamSideUrl(rawHref) ?: continue
            val path = runCatching { URI(normalized).path }.getOrNull()?.trimEnd('/') ?: continue
            val qMatch = QUESTION_PATH_RE.matchEntire(path) ?: continue
            if (!seenUrls.add(normalized)) continue

            val inner = plainText(m.groupValues[6])
            val resolvedKind = if (kind == QuestionKind.SINGLE_MCQ && MATCH_HINT_RE.containsMatchIn(inner)) {
                QuestionKind.MATCH_LIST
            } else {
                kind
            }
            val label = EXAM_LABEL_RE.find(inner)?.value?.trim()?.trimEnd('.', ',', ';') ?: ""
            val year = YEAR_RE.find(label)?.groupValues?.get(1)?.toIntOrNull()
                ?: YEAR_RE.find(qMatch.groupValues[1])?.groupValues?.get(1)?.toIntOrNull()
                ?: 0

            out.add(
                IndexedPyq(
                    id = extractQuestionId(qMatch.groupValues[1]),
                    url = normalized,
                    kind = resolvedKind,
                    subject = chapter.subject,
                    chapterSlug = chapter.slug,
                    chapterTitle = chapter.title,
                    examLabel = label,
                    year = year,
                ),
            )
        }
        return out
    }

    /** Parses an ExamSIDE year-wise index page (`/past-years/year-wise/jee/{exam}`). */
    fun parseYearWiseIndex(html: String, exam: JeeExam): List<PastPaperRef> {
        val cleaned = SCRIPT_STYLE_RE.replace(html, " ")
        val out = ArrayList<PastPaperRef>()
        val seenSlugs = HashSet<String>()

        for (m in HTML_TOKEN_RE.findAll(cleaned)) {
            if (m.groupValues[1].isNotEmpty()) continue
            val rawHref = m.groupValues[3].ifEmpty { m.groupValues[4] }.ifEmpty { m.groupValues[5] }
            val normalized = normalizeExamSideUrl(rawHref) ?: continue
            val path = runCatching { URI(normalized).path }.getOrNull()?.trimEnd('/') ?: continue
            val pm = PAPER_SLUG_RE.matchEntire(path) ?: continue
            if (!pm.groupValues[1].equals(exam.slug, ignoreCase = true)) continue
            val slug = pm.groupValues[2].lowercase(Locale.US)
            if (!seenSlugs.add(slug)) continue

            val inner = plainText(m.groupValues[6])
            val title = if (inner.length >= 12 && !inner.equals("practice questions", ignoreCase = true)) {
                inner
            } else {
                humanizeSlug(slug)
            }
            val year = YEAR_RE.find(slug)?.groupValues?.get(1)?.toIntOrNull()
                ?: YEAR_RE.find(title)?.groupValues?.get(1)?.toIntOrNull()
                ?: 0
            val date = DATE_LABEL_RE.find(inner)?.value ?: ""
            out.add(PastPaperRef(exam = exam, title = title, slug = slug, year = year, dateLabel = date))
        }
        return out.sortedByDescending { it.year }
    }

    /** Parses a single ExamSIDE year-wise paper page into ordered per-subject [IndexedPyq] entries. */
    fun parseYearWisePaper(html: String, paper: PastPaperRef): List<IndexedPyq> {
        val cleaned = SCRIPT_STYLE_RE.replace(html, " ")
        val prefix = "/past-years/year-wise/jee/${paper.exam.slug}/${paper.slug}/"
        val out = ArrayList<IndexedPyq>()
        val seenUrls = HashSet<String>()
        var currentSubject: JeeSubject? = null

        for (m in HTML_TOKEN_RE.findAll(cleaned)) {
            val headingTag = m.groupValues[1]
            if (headingTag.equals("h2", ignoreCase = true)) {
                val heading = plainText(m.groupValues[2])
                currentSubject = JeeSubject.fromHeading(heading)
                continue
            }
            val subject = currentSubject ?: continue
            val rawHref = m.groupValues[3].ifEmpty { m.groupValues[4] }.ifEmpty { m.groupValues[5] }
            val normalized = normalizeExamSideUrl(rawHref) ?: continue
            val path = runCatching { URI(normalized).path }.getOrNull()?.trimEnd('/') ?: continue
            val isPaperQ = path.startsWith(prefix, ignoreCase = true) && path.length > prefix.length
            val isGenericQ = QUESTION_PATH_RE.matches(path)
            if (!isPaperQ && !isGenericQ) continue
            if (!seenUrls.add(normalized)) continue

            val inner = plainText(m.groupValues[6])
            val tail = path.substringAfterLast('/')
            val kind = if (MATCH_HINT_RE.containsMatchIn(inner)) QuestionKind.MATCH_LIST else QuestionKind.SINGLE_MCQ
            out.add(
                IndexedPyq(
                    id = "${paper.slug}:$tail",
                    url = normalized,
                    kind = kind,
                    subject = subject,
                    chapterSlug = paper.slug,
                    chapterTitle = paper.title,
                    examLabel = paper.title,
                    year = paper.year,
                ),
            )
        }
        return out
    }

    /** Detects [QuestionKind] from an ExamSIDE chapter heading or question-card badge text. */
    fun detectKindFromBadge(text: String): QuestionKind? {
        val lower = text.lowercase(Locale.US)
        return when {
            "more than one" in lower || "multiple correct" in lower -> QuestionKind.MULTI_MCQ
            "single correct" in lower -> QuestionKind.SINGLE_MCQ
            "numerical" in lower || "integer" in lower -> QuestionKind.NUMERICAL
            "match" in lower && ("list" in lower || "column" in lower) -> QuestionKind.MATCH_LIST
            else -> null
        }
    }

    /** Parses `(+full, wrong)` marking from a badge like `+4−1`, `+4−2`, `+3−1`, or `+2−0`. */
    fun detectMarkingFromBadge(text: String): Pair<Int, Int>? {
        val m = BADGE_MARKING_RE.find(text) ?: return null
        val full = m.groupValues[1].toIntOrNull() ?: return null
        val pen = m.groupValues[2].toIntOrNull() ?: return null
        if (full !in 1..12 || pen !in 0..6) return null
        return full to -pen
    }

    /**
     * Extracts a verified [AnswerKey] from the signals reported for question #1 on an ExamSIDE page.
     * Returns `null` rather than guessing whenever the signal is ambiguous so the user can confirm
     * it against ExamSIDE's explanation on the review screen.
     */
    fun parseAnswerKey(
        kind: QuestionKind,
        domOptions: List<String>,
        answerText: String,
        explanationText: String,
    ): AnswerKey? {
        val cleanAnswer = answerText.trim()
        val expTail = explanationText.trim().let { if (it.length > 900) it.takeLast(900) else it }

        if (kind == QuestionKind.NUMERICAL) {
            parseNumericalFromText(cleanAnswer, allowBare = true)?.let { return it }
            parseNumericalFromText(expTail, allowBare = false)?.let { return it }
            return null
        }

        val domSet = domOptions
            .map { it.trim().uppercase(Locale.US) }
            .filter { it == "A" || it == "B" || it == "C" || it == "D" }
            .toSet()
        if (isValidOptionSet(kind, domSet)) {
            return AnswerKey.Options(domSet)
        }

        parseOptionsFromText(cleanAnswer, allowBare = true)
            ?.takeIf { isValidOptionSet(kind, it) }
            ?.let { return AnswerKey.Options(it) }

        parseOptionsFromText(expTail, allowBare = false)
            ?.takeIf { isValidOptionSet(kind, it) }
            ?.let { return AnswerKey.Options(it) }

        return null
    }

    /**
     * Fast SSR HTML extractor used during post-submit key refresh when an attempted question's key
     * wasn't already captured by the live WebView. Scans only the first question block.
     */
    fun extractFirstQuestionFromHtml(html: String, hintKind: QuestionKind): ExtractedQuestionMeta {
        val cleaned = SCRIPT_STYLE_RE.replace(html, " ")
        val plain = plainText(cleaned)
        val badgeMatch = FIRST_BADGE_RE.find(plain)
        val badgeText = badgeMatch?.value ?: ""
        val detectedKind = detectKindFromBadge(badgeText)
        val effectiveKind = detectedKind ?: hintKind
        val markingPair = detectMarkingFromBadge(badgeText)

        // Limit regex scanning to the first ~14 KB so sibling questions #2..#4 can't bleed in.
        val head = if (cleaned.length > 18_000) cleaned.substring(0, 18_000) else cleaned
        val answerRaw = ANSWER_SECTION_RE.find(head)?.groupValues?.get(1)?.let(::plainText).orEmpty()
        val expRaw = EXPLANATION_SECTION_RE.find(head)?.groupValues?.get(1)?.let(::plainText).orEmpty()
        val key = parseAnswerKey(effectiveKind, emptyList(), answerRaw, expRaw)
        return ExtractedQuestionMeta(detectedKind, markingPair, key)
    }

    data class ExtractedQuestionMeta(
        val kind: QuestionKind?,
        val marking: Pair<Int, Int>?,
        val answerKey: AnswerKey?,
    )

    private fun isValidOptionSet(kind: QuestionKind, set: Set<String>): Boolean = when (kind) {
        QuestionKind.SINGLE_MCQ, QuestionKind.MATCH_LIST -> set.size == 1
        QuestionKind.MULTI_MCQ -> set.size in 1..4
        QuestionKind.NUMERICAL -> false
    }

    private fun parseNumericalFromText(text: String, allowBare: Boolean): AnswerKey.Numerical? {
        if (text.isEmpty()) return null
        val normalized = text.replace('−', '-')
        NUM_RANGE_RE.findAll(normalized).lastOrNull()?.let { m ->
            val a = m.groupValues[1].toDoubleOrNull()
            val b = m.groupValues[2].toDoubleOrNull()
            if (a != null && b != null && a.isFinite() && b.isFinite()) {
                return AnswerKey.Numerical(minOf(a, b), maxOf(a, b))
            }
        }
        NUM_ANSWER_RE.findAll(normalized).lastOrNull()?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull()
            if (v != null && v.isFinite()) return AnswerKey.Numerical(v, v)
        }
        if (allowBare) {
            NUM_BARE_RE.matchEntire(normalized)?.let { m ->
                val v = m.groupValues[1].toDoubleOrNull()
                if (v != null && v.isFinite()) return AnswerKey.Numerical(v, v)
            }
        }
        return null
    }

    private fun parseOptionsFromText(text: String, allowBare: Boolean): Set<String>? {
        if (text.isEmpty()) return null
        val clauses = OPT_CLAUSE_CAPTURE_RE.findAll(text).toList()
        for (m in clauses.asReversed()) {
            val tail = m.groupValues[1].trim()
            val extracted = extractLettersFromClause(tail)
            if (extracted.isNotEmpty()) return extracted
        }
        OPT_IS_CORRECT_RE.findAll(text).lastOrNull()?.let { m ->
            val parens = OPT_PAREN_RE.findAll(m.value).map { it.groupValues[1].uppercase(Locale.US) }.toSet()
            if (parens.isNotEmpty()) return parens
        }
        OPT_SINGLE_TRAILING_RE.find(text)?.let { m ->
            return setOf(m.groupValues[1].uppercase(Locale.US))
        }
        if (allowBare) {
            val extracted = extractLettersFromClause(text)
            if (extracted.isNotEmpty()) return extracted
        }
        return null
    }

    private fun extractLettersFromClause(clause: String): Set<String> {
        val trimmed = clause.trim().trimEnd('.', ',', ';', ':')
        if (trimmed.isEmpty()) return emptySet()
        val parens = OPT_PAREN_RE.findAll(trimmed).map { it.groupValues[1].uppercase(Locale.US) }.toSet()
        if (parens.isNotEmpty()) return parens
        val upperCheck = trimmed.replace(Regex("""\b(options?|only|and)\b""", RegexOption.IGNORE_CASE), "")
        if (OPT_TOKEN_LIST_RE.matches(upperCheck)) {
            return OPT_LETTER_RE.findAll(upperCheck).map { it.groupValues[1] }.toSet()
        }
        return emptySet()
    }

    private fun headingToQuestionKind(heading: String): QuestionKind? {
        val lower = heading.lowercase(Locale.US)
        return when {
            "subjective" in lower || "fill in the blank" in lower || "true or false" in lower -> null
            "more than one" in lower || "multiple correct" in lower -> QuestionKind.MULTI_MCQ
            "single correct" in lower -> QuestionKind.SINGLE_MCQ
            "numerical" in lower || "integer" in lower -> QuestionKind.NUMERICAL
            else -> null
        }
    }

    fun normalizeExamSideUrl(rawHref: String): String? {
        val decoded = decodeEntities(rawHref.trim())
        if (decoded.isEmpty() || decoded.startsWith("#") || decoded.startsWith("javascript:", true)) return null
        val candidate = when {
            decoded.startsWith("https://", true) -> decoded
            decoded.startsWith("http://", true) -> "https://" + decoded.substring(7)
            decoded.startsWith("/") -> "$EXAMSIDE_ORIGIN$decoded"
            else -> return null
        }
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return null
        if (!ExamSideUrl.isBrowseHost(host)) return null
        if (!host.endsWith("examside.com")) return null
        val path = uri.rawPath?.trimEnd('/').orEmpty()
        if (path.isEmpty()) return null
        return "https://$host$path"
    }

    internal fun extractQuestionId(slug: String): String {
        val clean = slug.trim().trimEnd('/')
        val tail = clean.substringAfterLast('-')
        return if (tail.length >= 10 && tail.all { it.isLetterOrDigit() }) tail else clean.takeLast(64)
    }

    internal fun humanizeSlug(slug: String): String = slug
        .split('-')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { part ->
            when (part.lowercase(Locale.US)) {
                "jee" -> "JEE"
                "iit" -> "IIT"
                else -> part.replaceFirstChar { it.uppercase(Locale.US) }
            }
        }

    internal fun plainText(htmlFragment: String): String {
        val noTags = TAG_RE.replace(htmlFragment, " ")
        return WS_RE.replace(decodeEntities(noTags), " ").trim()
    }

    private fun decodeEntities(s: String): String = s
        .replace("&amp;", "&")
        .replace("&nbsp;", " ")
        .replace("&#160;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&minus;", "−")
        .replace("&#8722;", "−")
        .replace("&ndash;", "–")
        .replace("&mdash;", "—")

    // --- JSON serialization (R8-safe explicit string keys & enum ids) ---

    fun encodeAttempt(a: MockAttempt): JSONObject = JSONObject().apply {
        put("v", 1)
        put("attemptId", a.attemptId)
        put("title", a.title)
        put("exam", a.exam.id)
        put("patternId", a.patternId)
        put("patternTitle", a.patternTitle)
        put("createdAtMs", a.createdAtMs)
        if (a.submittedAtMs != null) put("submittedAtMs", a.submittedAtMs)
        put("durationSeconds", a.durationSeconds)
        put("remainingSeconds", a.remainingSeconds)
        put("hideMetaDuringTest", a.hideMetaDuringTest)
        put("phase", a.phase.id)
        put("currentIndex", a.currentIndex)
        put("warnings", JSONArray(a.warnings))
        put("questions", JSONArray().apply { a.questions.forEach { put(encodeQuestion(it)) } })
    }

    fun decodeAttempt(obj: JSONObject): MockAttempt? = runCatching {
        val qArr = obj.optJSONArray("questions") ?: return@runCatching null
        val questions = ArrayList<MockQuestion>(qArr.length())
        for (i in 0 until qArr.length()) {
            val q = decodeQuestion(qArr.getJSONObject(i)) ?: continue
            questions.add(q)
        }
        val warnArr = obj.optJSONArray("warnings")
        val warnings = ArrayList<String>()
        if (warnArr != null) {
            for (i in 0 until warnArr.length()) warnings.add(warnArr.optString(i))
        }
        val exam = JeeExam.fromId(obj.optString("exam"))
        val patternId = obj.optString("patternId", ExamPatterns.defaultFor(exam).id)
        val rawPhase = AttemptPhase.fromId(obj.optString("phase"))
        val safePhase = if (rawPhase == AttemptPhase.RUNNING) AttemptPhase.PAUSED else rawPhase
        MockAttempt(
            attemptId = obj.optString("attemptId").ifBlank { "att-${obj.optLong("createdAtMs")}" },
            title = obj.optString("title", "${exam.label} Mock"),
            exam = exam,
            patternId = patternId,
            patternTitle = obj.optString("patternTitle", ExamPatterns.byId(patternId)?.title ?: exam.label),
            createdAtMs = obj.optLong("createdAtMs", 0L),
            submittedAtMs = if (obj.has("submittedAtMs") && !obj.isNull("submittedAtMs")) obj.optLong("submittedAtMs") else null,
            durationSeconds = obj.optInt("durationSeconds", 180 * 60).coerceAtLeast(60),
            remainingSeconds = obj.optInt("remainingSeconds", 0).coerceAtLeast(0),
            hideMetaDuringTest = obj.optBoolean("hideMetaDuringTest", true),
            phase = safePhase,
            currentIndex = obj.optInt("currentIndex", 0).coerceIn(0, (questions.size - 1).coerceAtLeast(0)),
            questions = questions,
            warnings = warnings.filter { it.isNotBlank() },
        )
    }.getOrNull()

    private fun encodeQuestion(q: MockQuestion): JSONObject = JSONObject().apply {
        put("number", q.number)
        put("subject", q.subject.id)
        put("sectionIndex", q.sectionIndex)
        put("sectionCode", q.sectionCode)
        put("sectionTitle", q.sectionTitle)
        put("kind", q.kind.id)
        put("maxAttemptInSection", q.maxAttemptInSection)
        put("mFull", q.marking.full)
        put("mWrong", q.marking.wrong)
        put("mP3", q.marking.partial3)
        put("mP2", q.marking.partial2)
        put("mP1", q.marking.partial1)
        put("id", q.id)
        put("url", q.url)
        put("chapterSlug", q.chapterSlug)
        put("chapterTitle", q.chapterTitle)
        put("examLabel", q.examLabel)
        put("year", q.year)
        put("visited", q.visited)
        put("marked", q.markedForReview)
        put("spentSeconds", q.spentSeconds)
        put("override", q.manualOverride.id)
        put("keyAuto", q.keyAutoDetected)
        put("respOpts", JSONArray(q.response.selectedOptions.sorted()))
        put("respNum", q.response.numericalText)
        when (val k = q.answerKey) {
            is AnswerKey.Options -> {
                put("keyType", "opt")
                put("keyOpts", JSONArray(k.correct.sorted()))
            }
            is AnswerKey.Numerical -> {
                put("keyType", "num")
                put("keyMin", k.min)
                put("keyMax", k.max)
            }
            null -> Unit
        }
    }

    private fun decodeQuestion(o: JSONObject): MockQuestion? {
        val url = normalizeExamSideUrl(o.optString("url")) ?: return null
        val opts = LinkedHashSet<String>()
        o.optJSONArray("respOpts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim().uppercase(Locale.US)
                if (s in listOf("A", "B", "C", "D")) opts.add(s)
            }
        }
        val key: AnswerKey? = when (o.optString("keyType")) {
            "opt" -> {
                val ks = LinkedHashSet<String>()
                o.optJSONArray("keyOpts")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim().uppercase(Locale.US)
                        if (s in listOf("A", "B", "C", "D")) ks.add(s)
                    }
                }
                if (ks.isEmpty()) null else AnswerKey.Options(ks)
            }
            "num" -> {
                val lo = o.optDouble("keyMin", Double.NaN)
                val hi = o.optDouble("keyMax", Double.NaN)
                if (lo.isFinite() && hi.isFinite()) AnswerKey.Numerical(lo, hi) else null
            }
            else -> null
        }
        return MockQuestion(
            number = o.optInt("number", 1),
            subject = JeeSubject.fromId(o.optString("subject")),
            sectionIndex = o.optInt("sectionIndex", 0),
            sectionCode = o.optString("sectionCode", "Sec A"),
            sectionTitle = o.optString("sectionTitle", "Single Correct MCQ"),
            kind = QuestionKind.fromId(o.optString("kind")),
            maxAttemptInSection = o.optInt("maxAttemptInSection", 1).coerceAtLeast(1),
            marking = MarkingScheme(
                full = o.optInt("mFull", 4),
                wrong = o.optInt("mWrong", -1),
                partial3 = o.optInt("mP3", 0),
                partial2 = o.optInt("mP2", 0),
                partial1 = o.optInt("mP1", 0),
            ),
            id = o.optString("id"),
            url = url,
            chapterSlug = o.optString("chapterSlug"),
            chapterTitle = o.optString("chapterTitle"),
            examLabel = o.optString("examLabel"),
            year = o.optInt("year", 0),
            answerKey = key,
            visited = o.optBoolean("visited", false),
            markedForReview = o.optBoolean("marked", false),
            response = UserResponse(opts, o.optString("respNum")),
            spentSeconds = o.optInt("spentSeconds", 0).coerceAtLeast(0),
            manualOverride = ManualOverride.fromId(o.optString("override")),
            keyAutoDetected = o.optBoolean("keyAuto", false),
        )
    }

    fun encodeHistory(list: List<MockAttempt>): String =
        JSONArray().apply { list.forEach { put(encodeAttempt(it)) } }.toString()

    fun decodeHistory(raw: String): List<MockAttempt> = runCatching {
        val arr = JSONArray(raw)
        ArrayList<MockAttempt>(arr.length()).apply {
            for (i in 0 until arr.length()) {
                decodeAttempt(arr.getJSONObject(i))?.let(::add)
            }
        }
    }.getOrDefault(emptyList())

    fun encodeIndexCache(fetchedAtMs: Long, items: List<IndexedPyq>): String = JSONObject().apply {
        put("fetchedAtMs", fetchedAtMs)
        put("items", JSONArray().apply {
            items.forEach { q ->
                put(
                    JSONObject().apply {
                        put("id", q.id)
                        put("url", q.url)
                        put("kind", q.kind.id)
                        put("subject", q.subject.id)
                        put("chapterSlug", q.chapterSlug)
                        put("chapterTitle", q.chapterTitle)
                        put("examLabel", q.examLabel)
                        put("year", q.year)
                    },
                )
            }
        })
    }.toString()

    fun decodeIndexCache(raw: String, nowMs: Long, maxAgeMs: Long): List<IndexedPyq>? = runCatching {
        val obj = JSONObject(raw)
        val ts = obj.optLong("fetchedAtMs", 0L)
        if (ts <= 0L || nowMs - ts > maxAgeMs) return@runCatching null
        val arr = obj.optJSONArray("items") ?: return@runCatching null
        val out = ArrayList<IndexedPyq>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val url = normalizeExamSideUrl(o.optString("url")) ?: continue
            out.add(
                IndexedPyq(
                    id = o.optString("id"),
                    url = url,
                    kind = QuestionKind.fromId(o.optString("kind")),
                    subject = JeeSubject.fromId(o.optString("subject")),
                    chapterSlug = o.optString("chapterSlug"),
                    chapterTitle = o.optString("chapterTitle"),
                    examLabel = o.optString("examLabel"),
                    year = o.optInt("year", 0),
                ),
            )
        }
        out
    }.getOrNull()
}
