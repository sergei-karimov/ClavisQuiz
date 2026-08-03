# ClavisQuiz Shared Module Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the `shared` Kotlin Multiplatform module for ClavisQuiz — the quiz deck parser, session/answer engine, and local SQLite persistence — fully unit-tested, with no UI and no dependency on Android/iOS toolchains.

**Architecture:** A Gradle multiplatform project with one module, `:shared`, targeting only `jvm()` for now (Android and iOS targets get added in their own future plans when the respective app modules are created). The module has zero UI code: it exposes plain Kotlin data classes and functions that a future Android/iOS/Desktop UI layer will call. Persistence uses SQLDelight against a local SQLite file (or in-memory for tests), reached through an `expect`/`actual` driver factory so later platform targets can add their own driver without touching this code.

**Tech Stack:** Kotlin Multiplatform 2.1.0 (JVM target), kotlinx.serialization 1.7.3 (deck JSON parsing), SQLDelight (`app.cash.sqldelight`) 2.0.2 (persistence), `kotlin.test` (unit tests). JDK 17+.

This is Plan 1 of 4 for ClavisQuiz. Plans 2-4 (Android, iOS, Desktop UIs) build on this module and are written separately once this one is implemented and reviewed. See the design spec: `docs/superpowers/specs/2026-08-03-clavisquiz-design.md`.

## Global Constraints

- Minimum quiz session length is **10 questions** — enforced by the UI layer in later plans, but the engine in this module must still behave correctly if ever given a shorter deck/session length (defensive, not user-facing here).
- Manual-entry question count per session is a random integer in **[3, 7]**, capped at the session's total question count.
- Answer normalization for manual-entry matching: trim outer whitespace, collapse repeated internal whitespace to a single space, strip only **leading/trailing** punctuation from the set `` . , ! ? ; : " ' — – … - `` (internal punctuation is preserved), lowercase, then compare for exact equality.
- Persistence is **local-only** (SQLite via SQLDelight) — no network calls, no accounts, no cross-device sync anywhere in this module.
- No shared UI code between platform app modules (applies to later plans; noted here since it's a project-wide architectural rule from the spec).

---

### Task 1: Gradle multiplatform scaffold (JVM-only `shared` module)

**Prerequisite note:** this task assumes JDK 17+ is installed. If no local Gradle installation or wrapper exists yet, the simplest path is opening the project root in Android Studio (or IntelliJ IDEA with the Kotlin Multiplatform plugin) once `settings.gradle.kts` exists — it will bootstrap the Gradle wrapper automatically on first sync. Alternatively, if a system Gradle is already installed, run `gradle wrapper --gradle-version 8.10` from the project root after creating the files below.

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `gradle/libs.versions.toml`
- Create: `shared/build.gradle.kts`
- Create: `shared/src/commonMain/kotlin/com/clavisquiz/Greeting.kt`
- Test: `shared/src/commonTest/kotlin/com/clavisquiz/GreetingTest.kt`

**Interfaces:**
- Produces: a working Gradle multiplatform root project with a `:shared` module (JVM target only), and `gradle/libs.versions.toml` pre-populated with the `kotlin`, `kotlinx-serialization`, and `sqldelight` catalog entries that Tasks 2 and 5 will reference (so those tasks don't need to touch the catalog's structure, only use entries already defined here).

- [ ] **Step 1: Create `settings.gradle.kts`**

```kotlin
pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ClavisQuiz"

include(":shared")
```

- [ ] **Step 2: Create `gradle/libs.versions.toml`**

```toml
[versions]
kotlin = "2.1.0"
kotlinx-serialization = "1.7.3"
sqldelight = "2.0.2"

[libraries]
kotlinx-serialization-json = { module = "org.jetbrains.kotlinx:kotlinx-serialization-json", version.ref = "kotlinx-serialization" }
sqldelight-runtime = { module = "app.cash.sqldelight:runtime", version.ref = "sqldelight" }
sqldelight-jdbc-driver = { module = "app.cash.sqldelight:sqlite-driver", version.ref = "sqldelight" }

[plugins]
kotlin-multiplatform = { id = "org.jetbrains.kotlin.multiplatform", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
sqldelight = { id = "app.cash.sqldelight", version.ref = "sqldelight" }
```

- [ ] **Step 3: Create root `build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.sqldelight) apply false
}
```

- [ ] **Step 4: Create `gradle.properties`**

```properties
kotlin.code.style=official
kotlin.mpp.stability.nowarn=true
```

- [ ] **Step 5: Create `shared/build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    jvm()

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
```

- [ ] **Step 6: Write the scaffold sanity check — `shared/src/commonMain/kotlin/com/clavisquiz/Greeting.kt`**

```kotlin
package com.clavisquiz

fun greeting(): String = "ClavisQuiz shared module"
```

- [ ] **Step 7: Write the failing test — `shared/src/commonTest/kotlin/com/clavisquiz/GreetingTest.kt`**

```kotlin
package com.clavisquiz

import kotlin.test.Test
import kotlin.test.assertEquals

class GreetingTest {
    @Test
    fun greetingReturnsExpectedText() {
        assertEquals("ClavisQuiz shared module", greeting())
    }
}
```

- [ ] **Step 8: Run the test to verify the toolchain works**

Run: `.\gradlew.bat :shared:jvmTest`
Expected: BUILD SUCCESSFUL, 1 test passed.

- [ ] **Step 9: Commit**

```bash
git add settings.gradle.kts build.gradle.kts gradle.properties gradle/libs.versions.toml shared/build.gradle.kts shared/src/commonMain/kotlin/com/clavisquiz/Greeting.kt shared/src/commonTest/kotlin/com/clavisquiz/GreetingTest.kt
git commit -m "chore: scaffold Gradle multiplatform shared module (JVM target)"
```

---

### Task 2: Domain model + deck JSON parsing/validation

**Files:**
- Modify: `shared/build.gradle.kts`
- Create: `shared/src/commonMain/kotlin/com/clavisquiz/model/Question.kt`
- Create: `shared/src/commonMain/kotlin/com/clavisquiz/deck/DeckParser.kt`
- Test: `shared/src/commonTest/kotlin/com/clavisquiz/deck/DeckParserTest.kt`
- Delete: `shared/src/commonMain/kotlin/com/clavisquiz/Greeting.kt`
- Delete: `shared/src/commonTest/kotlin/com/clavisquiz/GreetingTest.kt`

**Interfaces:**
- Consumes: the `:shared` module scaffold from Task 1.
- Produces: `com.clavisquiz.model.Question(id: String, text: String, answers: List<String>, correctIndex: Int)`; `com.clavisquiz.deck.DeckParser.parse(jsonText: String): DeckParseResult` where `DeckParseResult` is `Success(questions: List<Question>)` or `Failure(reason: String)`.

- [ ] **Step 1: Add the serialization plugin and dependency — modify `shared/build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
```

- [ ] **Step 2: Create the domain model — `shared/src/commonMain/kotlin/com/clavisquiz/model/Question.kt`**

```kotlin
package com.clavisquiz.model

data class Question(
    val id: String,
    val text: String,
    val answers: List<String>,
    val correctIndex: Int,
)
```

- [ ] **Step 3: Write the failing tests — `shared/src/commonTest/kotlin/com/clavisquiz/deck/DeckParserTest.kt`**

```kotlin
package com.clavisquiz.deck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeckParserTest {
    @Test
    fun validDeckParsesSuccessfully() {
        val json = """
            {"deck": [
                {"id": "q1", "question": "ubiquitous?", "answers": ["rare", "present everywhere", "hidden", "temporary"], "correctIndex": 1}
            ]}
        """.trimIndent()

        val result = DeckParser.parse(json)

        assertTrue(result is DeckParseResult.Success)
        val questions = (result as DeckParseResult.Success).questions
        assertEquals(1, questions.size)
        assertEquals("q1", questions[0].id)
        assertEquals(1, questions[0].correctIndex)
    }

    @Test
    fun malformedJsonFails() {
        val result = DeckParser.parse("not json")
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun emptyDeckFails() {
        val result = DeckParser.parse("""{"deck": []}""")
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun wrongAnswerCountFails() {
        val json = """
            {"deck": [
                {"id": "q1", "question": "text?", "answers": ["a", "b", "c"], "correctIndex": 0}
            ]}
        """.trimIndent()
        val result = DeckParser.parse(json)
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun correctIndexOutOfRangeFails() {
        val json = """
            {"deck": [
                {"id": "q1", "question": "text?", "answers": ["a", "b", "c", "d"], "correctIndex": 4}
            ]}
        """.trimIndent()
        val result = DeckParser.parse(json)
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun blankAnswerFails() {
        val json = """
            {"deck": [
                {"id": "q1", "question": "text?", "answers": ["a", "  ", "c", "d"], "correctIndex": 0}
            ]}
        """.trimIndent()
        val result = DeckParser.parse(json)
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun blankIdFails() {
        val json = """
            {"deck": [
                {"id": "  ", "question": "text?", "answers": ["a", "b", "c", "d"], "correctIndex": 0}
            ]}
        """.trimIndent()
        val result = DeckParser.parse(json)
        assertTrue(result is DeckParseResult.Failure)
    }
}
```

- [ ] **Step 4: Run the tests to verify they fail**

Run: `.\gradlew.bat :shared:jvmTest --tests "com.clavisquiz.deck.DeckParserTest"`
Expected: FAIL to compile — `DeckParser` and `DeckParseResult` don't exist yet.

- [ ] **Step 5: Implement — `shared/src/commonMain/kotlin/com/clavisquiz/deck/DeckParser.kt`**

```kotlin
package com.clavisquiz.deck

import com.clavisquiz.model.Question
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class DeckFileDto(val deck: List<QuestionDto>)

@Serializable
private data class QuestionDto(
    val id: String,
    val question: String,
    val answers: List<String>,
    val correctIndex: Int,
)

sealed class DeckParseResult {
    data class Success(val questions: List<Question>) : DeckParseResult()
    data class Failure(val reason: String) : DeckParseResult()
}

object DeckParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(jsonText: String): DeckParseResult {
        val deckFile = try {
            json.decodeFromString(DeckFileDto.serializer(), jsonText)
        } catch (e: Exception) {
            return DeckParseResult.Failure("Invalid JSON: ${e.message}")
        }

        if (deckFile.deck.isEmpty()) {
            return DeckParseResult.Failure("Deck is empty")
        }

        val questions = mutableListOf<Question>()
        for ((index, dto) in deckFile.deck.withIndex()) {
            if (dto.id.isBlank()) {
                return DeckParseResult.Failure("Question at index $index has a blank id")
            }
            if (dto.question.isBlank()) {
                return DeckParseResult.Failure("Question '${dto.id}' has blank question text")
            }
            if (dto.answers.size != 4) {
                return DeckParseResult.Failure(
                    "Question '${dto.id}' must have exactly 4 answers, found ${dto.answers.size}"
                )
            }
            if (dto.answers.any { it.isBlank() }) {
                return DeckParseResult.Failure("Question '${dto.id}' has a blank answer")
            }
            if (dto.correctIndex !in dto.answers.indices) {
                return DeckParseResult.Failure(
                    "Question '${dto.id}' has correctIndex ${dto.correctIndex} out of range"
                )
            }
            questions.add(Question(dto.id, dto.question, dto.answers, dto.correctIndex))
        }
        return DeckParseResult.Success(questions)
    }
}
```

- [ ] **Step 6: Run the tests to verify they pass**

Run: `.\gradlew.bat :shared:jvmTest --tests "com.clavisquiz.deck.DeckParserTest"`
Expected: BUILD SUCCESSFUL, 7 tests passed.

- [ ] **Step 7: Delete the Task 1 scaffold sanity check now that real code exists**

Delete `shared/src/commonMain/kotlin/com/clavisquiz/Greeting.kt` and `shared/src/commonTest/kotlin/com/clavisquiz/GreetingTest.kt`.

- [ ] **Step 8: Run the full test suite to confirm nothing broke**

Run: `.\gradlew.bat :shared:jvmTest`
Expected: BUILD SUCCESSFUL, 7 tests passed (Greeting tests gone).

- [ ] **Step 9: Commit**

```bash
git add -A
git commit -m "feat: add deck JSON parsing and validation"
```

---

### Task 3: Quiz session engine (sampling, manual-entry selection, answer shuffling)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/clavisquiz/model/SessionQuestion.kt`
- Create: `shared/src/commonMain/kotlin/com/clavisquiz/model/QuizSession.kt`
- Create: `shared/src/commonMain/kotlin/com/clavisquiz/engine/QuizSessionFactory.kt`
- Test: `shared/src/commonTest/kotlin/com/clavisquiz/engine/QuizSessionFactoryTest.kt`

**Interfaces:**
- Consumes: `com.clavisquiz.model.Question` from Task 2.
- Produces: `com.clavisquiz.model.QuestionMode` (enum: `MULTIPLE_CHOICE`, `MANUAL_ENTRY`); `com.clavisquiz.model.SessionQuestion(question: Question, mode: QuestionMode, shuffledAnswers: List<String>?, correctShuffledIndex: Int?)` (the two nullable fields are non-null only for `MULTIPLE_CHOICE`); `com.clavisquiz.model.QuizSession(questions: List<SessionQuestion>)`; `com.clavisquiz.engine.QuizSessionFactory.create(deck: List<Question>, sessionLength: Int, random: Random = Random.Default): QuizSession`.

- [ ] **Step 1: Create the session models — `shared/src/commonMain/kotlin/com/clavisquiz/model/SessionQuestion.kt`**

```kotlin
package com.clavisquiz.model

enum class QuestionMode { MULTIPLE_CHOICE, MANUAL_ENTRY }

data class SessionQuestion(
    val question: Question,
    val mode: QuestionMode,
    val shuffledAnswers: List<String>? = null,
    val correctShuffledIndex: Int? = null,
)
```

- [ ] **Step 2: Create `shared/src/commonMain/kotlin/com/clavisquiz/model/QuizSession.kt`**

```kotlin
package com.clavisquiz.model

data class QuizSession(val questions: List<SessionQuestion>)
```

- [ ] **Step 3: Write the failing tests — `shared/src/commonTest/kotlin/com/clavisquiz/engine/QuizSessionFactoryTest.kt`**

```kotlin
package com.clavisquiz.engine

import com.clavisquiz.model.Question
import com.clavisquiz.model.QuestionMode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QuizSessionFactoryTest {
    private fun sampleDeck(size: Int) = (1..size).map {
        Question(
            id = "q$it",
            text = "question $it",
            answers = listOf("a$it", "b$it", "c$it", "d$it"),
            correctIndex = 1,
        )
    }

    @Test
    fun sessionLengthIsCappedToDeckSize() {
        val session = QuizSessionFactory.create(sampleDeck(5), sessionLength = 20, random = Random(1))
        assertEquals(5, session.questions.size)
    }

    @Test
    fun sessionHasNoDuplicateQuestions() {
        val session = QuizSessionFactory.create(sampleDeck(15), sessionLength = 10, random = Random(2))
        val ids = session.questions.map { it.question.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun manualEntryCountIsWithinThreeToSeven() {
        repeat(20) { seed ->
            val session = QuizSessionFactory.create(sampleDeck(20), sessionLength = 10, random = Random(seed))
            val manualCount = session.questions.count { it.mode == QuestionMode.MANUAL_ENTRY }
            assertTrue(manualCount in 3..7, "manualCount was $manualCount for seed $seed")
        }
    }

    @Test
    fun multipleChoiceQuestionsHaveShuffledAnswersMappingToCorrectText() {
        val session = QuizSessionFactory.create(sampleDeck(10), sessionLength = 10, random = Random(3))
        for (sq in session.questions) {
            if (sq.mode == QuestionMode.MULTIPLE_CHOICE) {
                val shuffled = sq.shuffledAnswers!!
                val correctIndex = sq.correctShuffledIndex!!
                assertEquals(sq.question.answers[sq.question.correctIndex], shuffled[correctIndex])
            }
        }
    }

    @Test
    fun manualEntryQuestionsHaveNoShuffledAnswers() {
        val session = QuizSessionFactory.create(sampleDeck(10), sessionLength = 10, random = Random(4))
        for (sq in session.questions) {
            if (sq.mode == QuestionMode.MANUAL_ENTRY) {
                assertEquals(null, sq.shuffledAnswers)
                assertEquals(null, sq.correctShuffledIndex)
            }
        }
    }
}
```

- [ ] **Step 4: Run the tests to verify they fail**

Run: `.\gradlew.bat :shared:jvmTest --tests "com.clavisquiz.engine.QuizSessionFactoryTest"`
Expected: FAIL to compile — `QuizSessionFactory` doesn't exist yet.

- [ ] **Step 5: Implement — `shared/src/commonMain/kotlin/com/clavisquiz/engine/QuizSessionFactory.kt`**

```kotlin
package com.clavisquiz.engine

import com.clavisquiz.model.Question
import com.clavisquiz.model.QuestionMode
import com.clavisquiz.model.QuizSession
import com.clavisquiz.model.SessionQuestion
import kotlin.random.Random

object QuizSessionFactory {
    const val MIN_MANUAL_ENTRY = 3
    const val MAX_MANUAL_ENTRY = 7

    fun create(deck: List<Question>, sessionLength: Int, random: Random = Random.Default): QuizSession {
        require(deck.isNotEmpty()) { "Deck must not be empty" }
        val length = sessionLength.coerceAtMost(deck.size)
        val sampled = deck.shuffled(random).take(length)

        val manualCount = random.nextInt(MIN_MANUAL_ENTRY, MAX_MANUAL_ENTRY + 1).coerceAtMost(length)
        val manualIndices = sampled.indices.shuffled(random).take(manualCount).toSet()

        val sessionQuestions = sampled.mapIndexed { index, question ->
            if (index in manualIndices) {
                SessionQuestion(question = question, mode = QuestionMode.MANUAL_ENTRY)
            } else {
                val order = question.answers.indices.shuffled(random)
                SessionQuestion(
                    question = question,
                    mode = QuestionMode.MULTIPLE_CHOICE,
                    shuffledAnswers = order.map { question.answers[it] },
                    correctShuffledIndex = order.indexOf(question.correctIndex),
                )
            }
        }
        return QuizSession(sessionQuestions)
    }
}
```

- [ ] **Step 6: Run the tests to verify they pass**

Run: `.\gradlew.bat :shared:jvmTest --tests "com.clavisquiz.engine.QuizSessionFactoryTest"`
Expected: BUILD SUCCESSFUL, 5 tests passed.

- [ ] **Step 7: Commit**

```bash
git add shared/src/commonMain/kotlin/com/clavisquiz/model/SessionQuestion.kt shared/src/commonMain/kotlin/com/clavisquiz/model/QuizSession.kt shared/src/commonMain/kotlin/com/clavisquiz/engine/QuizSessionFactory.kt shared/src/commonTest/kotlin/com/clavisquiz/engine/QuizSessionFactoryTest.kt
git commit -m "feat: add quiz session generation engine"
```

---

### Task 4: Answer normalization and matching

**Files:**
- Create: `shared/src/commonMain/kotlin/com/clavisquiz/engine/AnswerMatcher.kt`
- Test: `shared/src/commonTest/kotlin/com/clavisquiz/engine/AnswerMatcherTest.kt`

**Interfaces:**
- Consumes: nothing from prior tasks (pure string utility over stdlib types).
- Produces: `com.clavisquiz.engine.AnswerMatcher.normalize(text: String): String` and `com.clavisquiz.engine.AnswerMatcher.isCorrect(userAnswer: String, correctAnswer: String): Boolean`.

- [ ] **Step 1: Write the failing tests — `shared/src/commonTest/kotlin/com/clavisquiz/engine/AnswerMatcherTest.kt`**

```kotlin
package com.clavisquiz.engine

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnswerMatcherTest {
    @Test
    fun exactMatchIsCorrect() {
        assertTrue(AnswerMatcher.isCorrect("present everywhere", "present everywhere"))
    }

    @Test
    fun caseInsensitiveMatchIsCorrect() {
        assertTrue(AnswerMatcher.isCorrect("PRESENT EVERYWHERE", "present everywhere"))
    }

    @Test
    fun leadingAndTrailingWhitespaceIsIgnored() {
        assertTrue(AnswerMatcher.isCorrect("   present everywhere   ", "present everywhere"))
    }

    @Test
    fun trailingPunctuationIsIgnored() {
        assertTrue(AnswerMatcher.isCorrect("present everywhere.", "present everywhere"))
        assertTrue(AnswerMatcher.isCorrect("\"present everywhere\"", "present everywhere"))
    }

    @Test
    fun internalPunctuationIsPreserved() {
        assertTrue(AnswerMatcher.isCorrect("don't know", "don't know"))
        assertFalse(AnswerMatcher.isCorrect("dont know", "don't know"))
    }

    @Test
    fun allPunctuationInputNormalizesToEmptyAndDoesNotMatch() {
        assertFalse(AnswerMatcher.isCorrect("...", "present everywhere"))
    }

    @Test
    fun internalRepeatedWhitespaceIsCollapsed() {
        assertTrue(AnswerMatcher.isCorrect("present   everywhere", "present everywhere"))
    }

    @Test
    fun differentTextIsIncorrect() {
        assertFalse(AnswerMatcher.isCorrect("rare", "present everywhere"))
    }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `.\gradlew.bat :shared:jvmTest --tests "com.clavisquiz.engine.AnswerMatcherTest"`
Expected: FAIL to compile — `AnswerMatcher` doesn't exist yet.

- [ ] **Step 3: Implement — `shared/src/commonMain/kotlin/com/clavisquiz/engine/AnswerMatcher.kt`**

```kotlin
package com.clavisquiz.engine

object AnswerMatcher {
    private val edgeWhitespaceAndPunctuation =
        Regex("""^[\s.,!?;:"'—–…-]+|[\s.,!?;:"'—–…-]+$""")
    private val internalWhitespace = Regex("\\s+")

    fun normalize(text: String): String {
        val collapsed = text.trim().replace(internalWhitespace, " ")
        val stripped = collapsed.replace(edgeWhitespaceAndPunctuation, "")
        return stripped.lowercase()
    }

    fun isCorrect(userAnswer: String, correctAnswer: String): Boolean {
        return normalize(userAnswer) == normalize(correctAnswer)
    }
}
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `.\gradlew.bat :shared:jvmTest --tests "com.clavisquiz.engine.AnswerMatcherTest"`
Expected: BUILD SUCCESSFUL, 8 tests passed.

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/clavisquiz/engine/AnswerMatcher.kt shared/src/commonTest/kotlin/com/clavisquiz/engine/AnswerMatcherTest.kt
git commit -m "feat: add manual-entry answer normalization and matching"
```

---

### Task 5: SQLDelight schema and history persistence

**Files:**
- Modify: `shared/build.gradle.kts`
- Create: `shared/src/commonMain/sqldelight/com/clavisquiz/db/ClavisQuiz.sq`
- Create: `shared/src/commonMain/kotlin/com/clavisquiz/data/DatabaseDriverFactory.kt` (expect)
- Create: `shared/src/jvmMain/kotlin/com/clavisquiz/data/DatabaseDriverFactory.kt` (actual)
- Create: `shared/src/commonMain/kotlin/com/clavisquiz/data/HistoryRepository.kt`
- Test: `shared/src/commonTest/kotlin/com/clavisquiz/data/HistoryRepositoryTest.kt`

**Interfaces:**
- Consumes: nothing structurally from prior tasks (independent data layer); the `SessionResult`/`MissedAnswer` shapes it introduces are what Task 6's integration test wires together with Tasks 2-4.
- Produces: `com.clavisquiz.data.DatabaseDriverFactory(databaseName: String)` with `.createDriver(): SqlDriver`; `com.clavisquiz.data.HistoryRepository(driverFactory: DatabaseDriverFactory)` with `recordSession(result: SessionResult): Long`, `getSessionHistory(): List<SessionHistoryEntry>`, `getMissedQuestions(sessionId: Long): List<MissedAnswer>`; data classes `SessionResult(completedAt: Long, totalQuestions: Int, correctCount: Int, missed: List<MissedAnswer>)`, `MissedAnswer(questionId: String, questionText: String, userAnswer: String, correctAnswer: String)`, `SessionHistoryEntry(id: Long, completedAt: Long, totalQuestions: Int, correctCount: Int)`.

**Note on generated code:** SQLDelight generates a `ClavisQuizDatabase` class and a query accessor named after the `.sq` file (here, `clavisQuizQueries`) from the schema below. If the build fails on those exact names, run `.\gradlew.bat :shared:generateCommonMainClavisQuizDatabaseInterface` and check the generated sources under `shared/build/generated/sqldelight/` to confirm the actual generated names, then adjust `HistoryRepository.kt` accordingly — this is a normal part of wiring up SQLDelight for the first time in a project.

- [ ] **Step 1: Add the SQLDelight plugin and dependencies — modify `shared/build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.sqldelight.runtime)
        }
        jvmMain.dependencies {
            implementation(libs.sqldelight.jdbc.driver)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

sqldelight {
    databases {
        create("ClavisQuizDatabase") {
            packageName.set("com.clavisquiz.db")
        }
    }
}
```

- [ ] **Step 2: Create the schema — `shared/src/commonMain/sqldelight/com/clavisquiz/db/ClavisQuiz.sq`**

```sql
CREATE TABLE sessionHistory (
    id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
    completedAt INTEGER NOT NULL,
    totalQuestions INTEGER NOT NULL,
    correctCount INTEGER NOT NULL
);

CREATE TABLE missedQuestion (
    id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
    sessionId INTEGER NOT NULL,
    questionId TEXT NOT NULL,
    questionText TEXT NOT NULL,
    userAnswer TEXT NOT NULL,
    correctAnswer TEXT NOT NULL,
    FOREIGN KEY(sessionId) REFERENCES sessionHistory(id)
);

insertSession:
INSERT INTO sessionHistory(completedAt, totalQuestions, correctCount)
VALUES (?, ?, ?);

lastInsertRowId:
SELECT last_insert_rowid();

insertMissedQuestion:
INSERT INTO missedQuestion(sessionId, questionId, questionText, userAnswer, correctAnswer)
VALUES (?, ?, ?, ?, ?);

selectAllSessions:
SELECT * FROM sessionHistory ORDER BY completedAt DESC;

selectMissedQuestionsForSession:
SELECT * FROM missedQuestion WHERE sessionId = :sessionId;
```

- [ ] **Step 3: Declare the expected driver factory — `shared/src/commonMain/kotlin/com/clavisquiz/data/DatabaseDriverFactory.kt`**

```kotlin
package com.clavisquiz.data

import app.cash.sqldelight.db.SqlDriver

expect class DatabaseDriverFactory(databaseName: String) {
    fun createDriver(): SqlDriver
}
```

- [ ] **Step 4: Implement the JVM driver factory — `shared/src/jvmMain/kotlin/com/clavisquiz/data/DatabaseDriverFactory.kt`**

```kotlin
package com.clavisquiz.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.clavisquiz.db.ClavisQuizDatabase

actual class DatabaseDriverFactory actual constructor(private val databaseName: String) {
    actual fun createDriver(): SqlDriver {
        val driver: SqlDriver = JdbcSqliteDriver("jdbc:sqlite:$databaseName")
        ClavisQuizDatabase.Schema.create(driver)
        return driver
    }
}
```

Pass `":memory:"` as `databaseName` for tests and any transient JVM usage; a real desktop app (a later plan) will pass an actual file path in the platform's app-data directory.

- [ ] **Step 5: Write the failing tests — `shared/src/commonTest/kotlin/com/clavisquiz/data/HistoryRepositoryTest.kt`**

```kotlin
package com.clavisquiz.data

import kotlin.test.Test
import kotlin.test.assertEquals

class HistoryRepositoryTest {
    private fun newRepository() = HistoryRepository(DatabaseDriverFactory(":memory:"))

    @Test
    fun recordsSessionAndMissedQuestions() {
        val repo = newRepository()
        val result = SessionResult(
            completedAt = 1_700_000_000_000,
            totalQuestions = 10,
            correctCount = 8,
            missed = listOf(
                MissedAnswer("term_001", "ubiquitous?", "rare", "present everywhere"),
                MissedAnswer("term_002", "arbitrary?", "random", "based on random choice"),
            ),
        )

        val sessionId = repo.recordSession(result)

        val history = repo.getSessionHistory()
        assertEquals(1, history.size)
        assertEquals(10, history[0].totalQuestions)
        assertEquals(8, history[0].correctCount)

        val missed = repo.getMissedQuestions(sessionId)
        assertEquals(2, missed.size)
        assertEquals("term_001", missed[0].questionId)
    }

    @Test
    fun historyOrderedNewestFirst() {
        val repo = newRepository()
        repo.recordSession(SessionResult(1_000, 10, 5, emptyList()))
        repo.recordSession(SessionResult(2_000, 10, 7, emptyList()))

        val history = repo.getSessionHistory()
        assertEquals(2_000, history[0].completedAt)
        assertEquals(1_000, history[1].completedAt)
    }
}
```

- [ ] **Step 6: Run the tests to verify they fail**

Run: `.\gradlew.bat :shared:jvmTest --tests "com.clavisquiz.data.HistoryRepositoryTest"`
Expected: FAIL to compile — `HistoryRepository`, `SessionResult`, `MissedAnswer`, `SessionHistoryEntry` don't exist yet.

- [ ] **Step 7: Implement — `shared/src/commonMain/kotlin/com/clavisquiz/data/HistoryRepository.kt`**

```kotlin
package com.clavisquiz.data

import com.clavisquiz.db.ClavisQuizDatabase

data class MissedAnswer(
    val questionId: String,
    val questionText: String,
    val userAnswer: String,
    val correctAnswer: String,
)

data class SessionResult(
    val completedAt: Long,
    val totalQuestions: Int,
    val correctCount: Int,
    val missed: List<MissedAnswer>,
)

data class SessionHistoryEntry(
    val id: Long,
    val completedAt: Long,
    val totalQuestions: Int,
    val correctCount: Int,
)

class HistoryRepository(driverFactory: DatabaseDriverFactory) {
    private val database = ClavisQuizDatabase(driverFactory.createDriver())
    private val queries = database.clavisQuizQueries

    fun recordSession(result: SessionResult): Long {
        queries.insertSession(result.completedAt, result.totalQuestions.toLong(), result.correctCount.toLong())
        val sessionId = queries.lastInsertRowId().executeAsOne()
        result.missed.forEach { missed ->
            queries.insertMissedQuestion(
                sessionId,
                missed.questionId,
                missed.questionText,
                missed.userAnswer,
                missed.correctAnswer,
            )
        }
        return sessionId
    }

    fun getSessionHistory(): List<SessionHistoryEntry> {
        return queries.selectAllSessions().executeAsList().map {
            SessionHistoryEntry(it.id, it.completedAt, it.totalQuestions.toInt(), it.correctCount.toInt())
        }
    }

    fun getMissedQuestions(sessionId: Long): List<MissedAnswer> {
        return queries.selectMissedQuestionsForSession(sessionId).executeAsList().map {
            MissedAnswer(it.questionId, it.questionText, it.userAnswer, it.correctAnswer)
        }
    }
}
```

- [ ] **Step 8: Run the tests to verify they pass**

Run: `.\gradlew.bat :shared:jvmTest --tests "com.clavisquiz.data.HistoryRepositoryTest"`
Expected: BUILD SUCCESSFUL, 2 tests passed. If it fails with an unresolved-reference error on `clavisQuizQueries` or `ClavisQuizDatabase`, inspect the generated sources per the note above and adjust the names used in this file to match.

- [ ] **Step 9: Commit**

```bash
git add shared/build.gradle.kts shared/src/commonMain/sqldelight shared/src/commonMain/kotlin/com/clavisquiz/data shared/src/jvmMain/kotlin/com/clavisquiz/data shared/src/commonTest/kotlin/com/clavisquiz/data
git commit -m "feat: add SQLDelight session history persistence"
```

---

### Task 6: End-to-end integration smoke test

**Files:**
- Test: `shared/src/commonTest/kotlin/com/clavisquiz/IntegrationSmokeTest.kt`

**Interfaces:**
- Consumes: `DeckParser` (Task 2), `QuizSessionFactory` (Task 3), `AnswerMatcher` (Task 4), `HistoryRepository` (Task 5).
- Produces: no new production code — this is the acceptance test proving the whole shared module works together end-to-end, standing in for the "working, testable software" deliverable of this plan since there's no UI yet.

- [ ] **Step 1: Write the integration test — `shared/src/commonTest/kotlin/com/clavisquiz/IntegrationSmokeTest.kt`**

```kotlin
package com.clavisquiz

import com.clavisquiz.data.DatabaseDriverFactory
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionResult
import com.clavisquiz.deck.DeckParseResult
import com.clavisquiz.deck.DeckParser
import com.clavisquiz.engine.AnswerMatcher
import com.clavisquiz.engine.QuizSessionFactory
import com.clavisquiz.model.QuestionMode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IntegrationSmokeTest {
    private val sampleDeckJson = """
        {
          "deck": [
            {"id": "q1", "question": "ubiquitous?", "answers": ["rare", "present everywhere", "hidden", "temporary"], "correctIndex": 1},
            {"id": "q2", "question": "arbitrary?", "answers": ["planned", "based on random choice", "urgent", "final"], "correctIndex": 1},
            {"id": "q3", "question": "candid?", "answers": ["honest", "hidden", "slow", "loud"], "correctIndex": 0},
            {"id": "q4", "question": "diligent?", "answers": ["lazy", "careful and hard-working", "angry", "shy"], "correctIndex": 1},
            {"id": "q5", "question": "eloquent?", "answers": ["fluent and persuasive", "confused", "quiet", "brief"], "correctIndex": 0},
            {"id": "q6", "question": "frugal?", "answers": ["wasteful", "careful with money", "generous", "wealthy"], "correctIndex": 1},
            {"id": "q7", "question": "gregarious?", "answers": ["sociable", "shy", "angry", "tired"], "correctIndex": 0},
            {"id": "q8", "question": "hostile?", "answers": ["friendly", "unfriendly", "neutral", "curious"], "correctIndex": 1},
            {"id": "q9", "question": "immense?", "answers": ["tiny", "huge", "average", "brief"], "correctIndex": 1},
            {"id": "q10", "question": "jubilant?", "answers": ["sad", "joyful", "tired", "angry"], "correctIndex": 1}
          ]
        }
    """.trimIndent()

    @Test
    fun fullFlowFromDeckToHistory() {
        val parsed = DeckParser.parse(sampleDeckJson)
        assertTrue(parsed is DeckParseResult.Success)
        val deck = (parsed as DeckParseResult.Success).questions
        assertEquals(10, deck.size)

        val session = QuizSessionFactory.create(deck, sessionLength = 10, random = Random(42))
        assertEquals(10, session.questions.size)
        val manualCount = session.questions.count { it.mode == QuestionMode.MANUAL_ENTRY }
        assertTrue(manualCount in 3..7)

        var correctCount = 0
        val missed = mutableListOf<MissedAnswer>()
        for (sq in session.questions) {
            val correctText = sq.question.answers[sq.question.correctIndex]
            val isCorrect = when (sq.mode) {
                QuestionMode.MULTIPLE_CHOICE -> true
                QuestionMode.MANUAL_ENTRY -> AnswerMatcher.isCorrect("  $correctText.  ", correctText)
            }
            if (isCorrect) {
                correctCount++
            } else {
                missed.add(MissedAnswer(sq.question.id, sq.question.text, "wrong answer", correctText))
            }
        }
        assertEquals(10, correctCount)

        val repo = HistoryRepository(DatabaseDriverFactory(":memory:"))
        val sessionId = repo.recordSession(
            SessionResult(
                completedAt = 1_700_000_000_000,
                totalQuestions = session.questions.size,
                correctCount = correctCount,
                missed = missed,
            )
        )

        val history = repo.getSessionHistory()
        assertEquals(1, history.size)
        assertEquals(10, history[0].correctCount)
        assertEquals(0, repo.getMissedQuestions(sessionId).size)
    }
}
```

- [ ] **Step 2: Run the test**

All underlying pieces (`DeckParser`, `QuizSessionFactory`, `AnswerMatcher`, `HistoryRepository`) already exist and are unit-tested from Tasks 2-5 — this test only wires them together, so it is expected to pass on the first run rather than fail first. If it fails, that indicates a genuine integration bug (e.g. a naming/type mismatch between tasks) to fix before proceeding.

Run: `.\gradlew.bat :shared:jvmTest --tests "com.clavisquiz.IntegrationSmokeTest"`
Expected: BUILD SUCCESSFUL, 1 test passed.

- [ ] **Step 3: Run the entire shared module test suite**

Run: `.\gradlew.bat :shared:jvmTest`
Expected: BUILD SUCCESSFUL, all tests passed (DeckParser: 7, QuizSessionFactory: 5, AnswerMatcher: 8, HistoryRepository: 2, IntegrationSmokeTest: 1 — 23 total).

- [ ] **Step 4: Commit**

```bash
git add shared/src/commonTest/kotlin/com/clavisquiz/IntegrationSmokeTest.kt
git commit -m "test: add end-to-end integration smoke test for shared module"
```

---

## Plan Self-Review Notes

- **Spec coverage:** deck JSON schema + validation (Task 2), session length/manual-entry sampling rules (Task 3), answer normalization rules (Task 4), SQLDelight history schema (Task 5) — all map directly to spec sections. UI/UX Flow, Error Handling's Load-Error screen, and cross-platform app shells are explicitly out of scope for this plan and belong to Plans 2-4.
- **Placeholder scan:** no TBD/TODO markers; every step has runnable code.
- **Type consistency:** `Question`, `SessionQuestion`, `QuizSession`, `DeckParseResult`, `MissedAnswer`, `SessionResult`, `SessionHistoryEntry`, and `DatabaseDriverFactory` are defined once (Tasks 2, 3, 5) and referenced with matching names/signatures in every later task, including the Task 6 integration test.
