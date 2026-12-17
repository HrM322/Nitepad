package com.xnotes.ui.mock

import com.xnotes.ui.ExamSideUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MockExamTest {

    @Test
    fun officialPatternsHaveExactQuestionAndMarkTotals() {
        assertEquals(75, ExamPatterns.JEE_MAIN_2026.totalQuestions)
        assertEquals(75, ExamPatterns.JEE_MAIN_2026.totalMaxAttempt)
        assertEquals(300, ExamPatterns.JEE_MAIN_2026.totalMarks)
        assertEquals(180, ExamPatterns.JEE_MAIN_2026.durationMinutes)

        assertEquals(90, ExamPatterns.JEE_MAIN_LEGACY.totalQuestions)
        assertEquals(75, ExamPatterns.JEE_MAIN_LEGACY.totalMaxAttempt)
        assertEquals(300, ExamPatterns.JEE_MAIN_LEGACY.totalMarks)

        assertEquals(48, ExamPatterns.JEE_ADV_2026_P1.totalQuestions)
        assertEquals(180, ExamPatterns.JEE_ADV_2026_P1.totalMarks)

        assertEquals(54, ExamPatterns.JEE_ADV_2026_P2.totalQuestions)
        assertEquals(180, ExamPatterns.JEE_ADV_2026_P2.totalMarks)

        assertEquals(51, ExamPatterns.JEE_ADV_2025_P1.totalQuestions)
        assertEquals(180, ExamPatterns.JEE_ADV_2025_P1.totalMarks)
    }

    @Test
    fun syllabusCatalogHasNoDuplicatesAndOnlyExamSideHttpsUrls() {
        for (exam in JeeExam.entries) {
            val all = MockSyllabus.chaptersFor(exam, includeOutOfSyllabus = true)
            assertTrue(all.size >= 75)
            val keys = all.map { it.key }
            assertEquals("Duplicate chapter key in $exam", keys.size, keys.toSet().size)
            for (subj in JeeSubject.entries) {
                val subjList = MockSyllabus.chaptersFor(exam, subj, includeOutOfSyllabus = false)
                assertTrue("Expected in-syllabus chapters for $exam/$subj", subjList.size >= 20)
            }
            for (ch in all) {
                assertTrue(ch.url.startsWith("https://questions.examside.com/past-years/jee/"))
                assertTrue(ExamSideUrl.isBrowseHost("questions.examside.com"))
                assertTrue(ch.classLevel == 11 || ch.classLevel == 12)
            }
        }
        assertEquals(95, MockSyllabus.JEE_MAIN_CHAPTERS.size)
        assertEquals(79, MockSyllabus.JEE_ADVANCED_CHAPTERS.size)
        assertTrue(MockSyllabus.chaptersFor(JeeExam.MAIN, includeOutOfSyllabus = false).size < 95)
    }

    @Test
    fun jeeMainAndAdvancedPartialMarkingScoresAccurately() {
        fun sample(kind: QuestionKind, marking: MarkingScheme, key: AnswerKey?, resp: UserResponse) =
            MockQuestion(
                number = 1,
                subject = JeeSubject.PHYSICS,
                sectionIndex = 0,
                sectionCode = "Sec 1",
                sectionTitle = kind.label,
                kind = kind,
                maxAttemptInSection = 5,
                marking = marking,
                id = "q1",
                url = "https://questions.examside.com/past-years/jee/question/sample-abcdefghijkl",
                chapterSlug = "rotational-motion",
                chapterTitle = "Rotational Motion",
                examLabel = "JEE Advanced 2026 Paper 1 Online",
                year = 2026,
                answerKey = key,
                response = resp,
            )

        // Single MCQ (+4 / -1)
        val sKey = AnswerKey.Options(setOf("B"))
        assertEquals(4, MockExamEngine.scoreQuestion(0, sample(QuestionKind.SINGLE_MCQ, MarkingScheme.MAIN_STANDARD, sKey, UserResponse(setOf("B")))).marks)
        assertEquals(-1, MockExamEngine.scoreQuestion(0, sample(QuestionKind.SINGLE_MCQ, MarkingScheme.MAIN_STANDARD, sKey, UserResponse(setOf("A")))).marks)
        assertEquals(0, MockExamEngine.scoreQuestion(0, sample(QuestionKind.SINGLE_MCQ, MarkingScheme.MAIN_STANDARD, sKey, UserResponse())).marks)

        // Multi MCQ 2026 (+4 / +3 / +2 / +1 / -1)
        val all4 = AnswerKey.Options(setOf("A", "B", "C", "D"))
        assertEquals(4, MockExamEngine.scoreQuestion(0, sample(QuestionKind.MULTI_MCQ, MarkingScheme.ADV_MULTI_2026, all4, UserResponse(setOf("A", "B", "C", "D")))).marks)
        val p3 = MockExamEngine.scoreQuestion(0, sample(QuestionKind.MULTI_MCQ, MarkingScheme.ADV_MULTI_2026, all4, UserResponse(setOf("A", "B", "C"))))
        assertEquals(GradeOutcome.PARTIAL, p3.outcome)
        assertEquals(3, p3.marks)
        assertEquals(2, MockExamEngine.scoreQuestion(0, sample(QuestionKind.MULTI_MCQ, MarkingScheme.ADV_MULTI_2026, all4, UserResponse(setOf("A", "D")))).marks)
        assertEquals(1, MockExamEngine.scoreQuestion(0, sample(QuestionKind.MULTI_MCQ, MarkingScheme.ADV_MULTI_2026, all4, UserResponse(setOf("C")))).marks)

        val threeCorrect = AnswerKey.Options(setOf("A", "B", "D"))
        assertEquals(2, MockExamEngine.scoreQuestion(0, sample(QuestionKind.MULTI_MCQ, MarkingScheme.ADV_MULTI_2026, threeCorrect, UserResponse(setOf("A", "D")))).marks)
        assertEquals(1, MockExamEngine.scoreQuestion(0, sample(QuestionKind.MULTI_MCQ, MarkingScheme.ADV_MULTI_2026, threeCorrect, UserResponse(setOf("B")))).marks)
        assertEquals(-1, MockExamEngine.scoreQuestion(0, sample(QuestionKind.MULTI_MCQ, MarkingScheme.ADV_MULTI_2026, threeCorrect, UserResponse(setOf("A", "C")))).marks)
        assertEquals(-2, MockExamEngine.scoreQuestion(0, sample(QuestionKind.MULTI_MCQ, MarkingScheme.ADV_MULTI_2025, threeCorrect, UserResponse(setOf("A", "C")))).marks)

        // Numerical exact & range
        val range = AnswerKey.Numerical(0.14, 0.16)
        assertEquals(2, MockExamEngine.scoreQuestion(0, sample(QuestionKind.NUMERICAL, MarkingScheme.ADV_NUMERICAL_SHORT, range, UserResponse(numericalText = "0.15"))).marks)
        assertEquals(2, MockExamEngine.scoreQuestion(0, sample(QuestionKind.NUMERICAL, MarkingScheme.ADV_NUMERICAL_SHORT, range, UserResponse(numericalText = "0.14"))).marks)
        assertEquals(0, MockExamEngine.scoreQuestion(0, sample(QuestionKind.NUMERICAL, MarkingScheme.ADV_NUMERICAL_SHORT, range, UserResponse(numericalText = "0.19"))).marks)

        val exact = AnswerKey.Numerical(12.0, 12.0)
        assertEquals(4, MockExamEngine.scoreQuestion(0, sample(QuestionKind.NUMERICAL, MarkingScheme.MAIN_STANDARD, exact, UserResponse(numericalText = "12"))).marks)
        assertEquals(-1, MockExamEngine.scoreQuestion(0, sample(QuestionKind.NUMERICAL, MarkingScheme.MAIN_STANDARD, exact, UserResponse(numericalText = "12.5"))).marks)
        assertEquals(GradeOutcome.PENDING_KEY, MockExamEngine.scoreQuestion(0, sample(QuestionKind.NUMERICAL, MarkingScheme.MAIN_STANDARD, null, UserResponse(numericalText = "12"))).outcome)

        // Manual override
        val overridden = sample(QuestionKind.SINGLE_MCQ, MarkingScheme.MAIN_STANDARD, null, UserResponse(setOf("A"))).copy(manualOverride = ManualOverride.CORRECT)
        assertEquals(4, MockExamEngine.scoreQuestion(0, overridden).marks)
    }

    @Test
    fun paletteStatesAndOptionalSectionCapWorkAsInRealJee() {
        val base = MockQuestion(
            number = 1,
            subject = JeeSubject.PHYSICS,
            sectionIndex = 1,
            sectionCode = "Sec B",
            sectionTitle = "Numerical",
            kind = QuestionKind.NUMERICAL,
            maxAttemptInSection = 5,
            marking = MarkingScheme.MAIN_STANDARD,
            id = "q",
            url = "https://questions.examside.com/past-years/jee/question/sample-abcdefghijkl",
            chapterSlug = "optics",
            chapterTitle = "Optics",
            examLabel = "",
            year = 2024,
        )
        assertEquals(PaletteState.NOT_VISITED, base.paletteState)
        assertEquals(PaletteState.NOT_ANSWERED, base.copy(visited = true).paletteState)
        assertEquals(PaletteState.ANSWERED, base.copy(visited = true, response = UserResponse(numericalText = "4")).paletteState)
        assertEquals(PaletteState.MARKED, base.copy(visited = true, markedForReview = true).paletteState)
        assertEquals(
            PaletteState.ANSWERED_AND_MARKED,
            base.copy(visited = true, markedForReview = true, response = UserResponse(numericalText = "4")).paletteState,
        )

        val qs = (1..10).map { i ->
            base.copy(
                number = i,
                id = "q$i",
                response = if (i <= 5) UserResponse(numericalText = "$i") else UserResponse(),
                answerKey = AnswerKey.Numerical(i.toDouble(), i.toDouble()),
            )
        }
        val attempt = MockAttempt(
            attemptId = "a1",
            title = "Legacy",
            exam = JeeExam.MAIN,
            patternId = ExamPatterns.JEE_MAIN_LEGACY.id,
            patternTitle = ExamPatterns.JEE_MAIN_LEGACY.title,
            createdAtMs = 1L,
            submittedAtMs = null,
            durationSeconds = 180 * 60,
            remainingSeconds = 100,
            hideMetaDuringTest = true,
            phase = AttemptPhase.RUNNING,
            currentIndex = 5,
            questions = qs,
        )
        assertTrue(MockExamEngine.canSaveAnswerInSection(attempt, 0))
        assertFalse(MockExamEngine.canSaveAnswerInSection(attempt, 5))

        val report = MockExamEngine.evaluate(attempt)
        assertEquals(20, report.maxMarks)
        assertEquals(20, report.totalMarks)
    }

    @Test
    fun chapterHtmlParserGroupsTypesAndRejectsUntrustedHosts() {
        val ch = MockSyllabus.JEE_ADVANCED_CHAPTERS.first { it.slug == "rotational-motion" }
        val html = """
            <html><body>
            <a href="/past-years/jee/question/start-cta-111111111111">Start practice</a>
            <h2>MCQ (Single Correct Answer) 2 questions</h2>
            <a href="/past-years/jee/question/pa-block-slides-jee-advanced-physics-aaaaaaaaaaaa">A block slides JEE Advanced 2025 Paper 1 Online</a>
            <a href="https://questions.examside.com/past-years/jee/question/match-list-i-with-list-ii-bbbbbbbbbbbb">Match List - I with List - II JEE Advanced 2024 Paper 1 Online</a>
            <a href="https://evil.example/past-years/jee/question/bad-cccccccccccc">Evil JEE Advanced 2026</a>
            <h2>MCQ (More than One Correct Answer) 1 question</h2>
            <a href="/past-years/jee/question/let-a-disc-dddddddddddd">Which are true JEE Advanced 2026 Paper 2 Online</a>
            <h2>Numerical 1 question</h2>
            <a href="/past-years/jee/question/find-height-eeeeeeeeeeee">The height is JEE Advanced 2026 Paper 2 Online</a>
            <h2>Subjective 1 question</h2>
            <a href="/past-years/jee/question/prove-that-ffffffffffff">Prove that IIT-JEE 1995</a>
            </body></html>
        """.trimIndent()
        val parsed = MockExamParser.parseChapterPage(html, ch)
        assertEquals(4, parsed.size)
        assertEquals(QuestionKind.SINGLE_MCQ, parsed[0].kind)
        assertEquals(2025, parsed[0].year)
        assertEquals(QuestionKind.MATCH_LIST, parsed[1].kind)
        assertEquals(QuestionKind.MULTI_MCQ, parsed[2].kind)
        assertEquals(QuestionKind.NUMERICAL, parsed[3].kind)
    }

    @Test
    fun answerKeyParserHandlesSingleMultiRangeAndAmbiguousText() {
        assertEquals(
            AnswerKey.Options(setOf("B")),
            MockExamParser.parseAnswerKey(QuestionKind.SINGLE_MCQ, emptyList(), "", "Solving gives x = 2. Hence, the correct option is (B)."),
        )
        assertEquals(
            AnswerKey.Options(setOf("A", "C")),
            MockExamParser.parseAnswerKey(QuestionKind.MULTI_MCQ, emptyList(), "", "Hence, the correct options are (A) and (C)."),
        )
        assertEquals(
            AnswerKey.Options(setOf("B", "C", "D")),
            MockExamParser.parseAnswerKey(QuestionKind.MULTI_MCQ, emptyList(), "", "Hence, the correct options are (B), (C) and (D)."),
        )
        assertEquals(
            AnswerKey.Numerical(0.14, 0.16),
            MockExamParser.parseAnswerKey(QuestionKind.NUMERICAL, emptyList(), "Correct answer is 0.14 to 0.16", ""),
        )
        assertEquals(
            AnswerKey.Numerical(-3.5, -3.5),
            MockExamParser.parseAnswerKey(QuestionKind.NUMERICAL, emptyList(), "Correct answer is -3.5", ""),
        )
        assertNull(
            MockExamParser.parseAnswerKey(QuestionKind.SINGLE_MCQ, emptyList(), "", "A particle moves along B to C."),
        )
        assertEquals(4 to -2, MockExamParser.detectMarkingFromBadge("MCQ (More than One Correct Answer)+4−2"))
        assertEquals(2 to 0, MockExamParser.detectMarkingFromBadge("Numerical+2−0"))
    }

    @Test
    fun assemblerRespectsCountsUnseenPreferenceAndJsonRoundTrip() {
        val ch = MockSyllabus.JEE_MAIN_CHAPTERS.first { it.slug == "electrostatics" }
        val pyqs = (1..30).map { i ->
            IndexedPyq(
                id = "id$i",
                url = "https://questions.examside.com/past-years/jee/question/elec-$i-abcdefghij$i",
                kind = if (i <= 22) QuestionKind.SINGLE_MCQ else QuestionKind.NUMERICAL,
                subject = JeeSubject.PHYSICS,
                chapterSlug = ch.slug,
                chapterTitle = ch.title,
                examLabel = "JEE Main 2025",
                year = if (i <= 26) 2025 else 2018,
            )
        }
        val cfg = MockConfig(
            exam = JeeExam.MAIN,
            pattern = ExamPatterns.JEE_MAIN_2026,
            mode = MockSourceMode.CUSTOM_CHAPTERS,
            selectedChapterKeys = setOf(ch.key),
            yearFilter = YearFilter.FRESH_2024,
            skipSeen = true,
            useCustomCounts = true,
            customSinglePerSubject = 8,
            customNumericalPerSubject = 3,
            customDurationMinutes = 30,
        )
        val seen = setOf("id1", "id2")
        val (questions, warnings) = MockExamEngine.assembleCustomPaper(cfg, listOf(ch), mapOf(ch.key to pyqs), seen, Random(42))
        assertEquals(11, questions.size)
        assertEquals(8, questions.count { it.kind == QuestionKind.SINGLE_MCQ })
        assertEquals(3, questions.count { it.kind == QuestionKind.NUMERICAL })
        assertTrue(questions.none { it.id in seen })
        assertEquals(11, questions.map { it.id }.toSet().size)
        assertTrue(warnings.isEmpty())

        val att = MockAttempt(
            attemptId = "roundtrip",
            title = "Test",
            exam = JeeExam.MAIN,
            patternId = cfg.pattern.id,
            patternTitle = cfg.pattern.title,
            createdAtMs = 1234L,
            submittedAtMs = 5678L,
            durationSeconds = 1800,
            remainingSeconds = 400,
            hideMetaDuringTest = true,
            phase = AttemptPhase.SUBMITTED,
            currentIndex = 2,
            questions = questions.mapIndexed { idx, q ->
                if (idx == 0) q.copy(answerKey = AnswerKey.Options(setOf("A")), response = UserResponse(setOf("A")), visited = true)
                else q
            },
        )
        val decoded = MockExamParser.decodeAttempt(MockExamParser.encodeAttempt(att))
        assertNotNull(decoded)
        assertEquals(att.title, decoded!!.title)
        assertEquals(att.questions.size, decoded.questions.size)
        assertEquals(AnswerKey.Options(setOf("A")), decoded.questions[0].answerKey)
        assertEquals(setOf("A"), decoded.questions[0].response.selectedOptions)
    }
}
