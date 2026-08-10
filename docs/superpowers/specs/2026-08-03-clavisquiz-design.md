# ClavisQuiz Design

## Overview

ClavisQuiz is a vocabulary/key-term study quiz app. It ships as three separate
applications — Android, iOS, and Desktop (JVM) — all built with Kotlin
Multiplatform and Compose Multiplatform. Business logic (quiz engine, data
loading, persistence) is shared in one Kotlin module; each platform owns its
own UI implementation so it can follow that platform's conventions while
sharing the same calm, modern visual language.

Questions come from a single JSON deck bundled with the app. Most questions
are answered multiple-choice; a random subset of each session is presented as
free-text manual entry instead, with lenient text matching (whitespace/
punctuation/case insensitive) so studying isn't derailed by formatting
nitpicks.

## Architecture & Modules

- **`shared` module** (Kotlin Multiplatform: Android, iOS, JVM targets) — no
  UI code. Contains:
  - Domain models (`Question`, `QuizSession`, `SessionResult`, etc.)
  - Deck loading & JSON parsing/validation (kotlinx.serialization)
  - Quiz session engine: question sampling, manual-entry selection, answer
    normalization/matching, scoring
  - SQLDelight persistence (session history + missed questions)
- **`androidApp`** — Jetpack Compose (via Compose Multiplatform), Material 3,
  own navigation/screens.
- **`iosApp`** — Compose Multiplatform compiled to iOS via the standard KMP
  iOS framework export; own navigation/screens styled with Cupertino-flavored
  spacing, typography, and navigation patterns.
- **`desktopApp`** — Compose Desktop (JVM); own navigation/screens, denser
  layout, keyboard-navigable.

No composables are shared between platform app modules — each platform's UI
is written and owned independently, but all consume the same `shared` module
for logic and data, and follow the same visual style direction (see UI/UX
Flow & Screens).

**Why this split:** the user wants three distinct, platform-native-feeling
UI implementations rather than one reused Compose UI skinned per platform,
while still keeping everything in Kotlin (no Swift/SwiftUI) since Compose
Multiplatform already runs on iOS.

## Data Model & JSON Schema

The bundled deck is a single JSON file, loaded as an app resource at startup:

```json
{
  "deck": [
    {
      "id": "term_001",
      "question": "Что означает слово «ubiquitous»?",
      "answers": ["Rare, unusual", "Present everywhere", "Hidden, secret", "Temporary"],
      "correctIndex": 1
    }
  ]
}
```

- `id` — stable string identifier. Used to reference a question from session
  history's "missed questions" records so history stays meaningful even if
  the deck changes later.
- `answers` — always exactly 4 strings.
- `correctIndex` — 0-based index into `answers` marking the correct option.

Shared-module domain model mirrors this:

```kotlin
data class Question(
    val id: String,
    val text: String,
    val answers: List<String>,
    val correctIndex: Int,
)
```

The deck is parsed once at startup and validated (exactly 4 answers per
question, `correctIndex` in range, no blank fields). Validation failure shows
a Load Error screen instead of crashing (see Error Handling).

## Business Logic (Quiz Engine)

**Session setup:**

1. User picks session length on the Home screen via a stepper, from a
   minimum of **10** up to the deck size (capped at deck size if the deck is
   smaller than 10 — see Error Handling).
2. The engine randomly samples that many questions from the deck without
   repeats, and shuffles their order.
3. Within the sampled set, questions are grouped into a repeating pattern:
   a block of **3 to 7** (inclusive, re-rolled for each block) consecutive
   multiple-choice questions, followed by exactly **one** manual-entry
   question — repeating until the session is full. If the final block would
   overrun the remaining questions, it is truncated to multiple-choice with
   no manual entry added at the very end. A session always starts with a
   multiple-choice block (manual-entry questions never appear first, and
   never appear back-to-back).
4. For multiple-choice questions, the 4 answer options are shuffled per
   question so the correct answer isn't always in the same position.

**Answering:**

- **Multiple-choice:** user taps one of 4 options → immediate correct/
  incorrect feedback; correct option is highlighted if the user picked
  wrong.
- **Manual-entry:** user types free text and submits → compared against the
  correct answer using the normalization rule below → immediate feedback.

**Answer normalization (manual-entry matching):**

Both the user's input and the correct answer are normalized before
comparing:

1. Trim leading/trailing whitespace; collapse repeated internal whitespace
   to a single space.
2. Lowercase (locale-aware, since deck content may be non-Latin).
3. Strip leading/trailing punctuation characters (e.g. `. , ! ? ; : " ' — -
   …`) — punctuation *inside* the answer is preserved (e.g. "don't" stays
   intact), only leading/trailing punctuation is stripped.
4. Compare the normalized strings for exact equality.

**Scoring:** running correct/incorrect count, shown as a summary at session
end (e.g. "8/10").

## Persistence (SQLDelight, local per device)

```sql
CREATE TABLE SessionHistory (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    completedAt INTEGER NOT NULL,   -- epoch millis
    totalQuestions INTEGER NOT NULL,
    correctCount INTEGER NOT NULL
);

CREATE TABLE MissedQuestion (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    sessionId INTEGER NOT NULL REFERENCES SessionHistory(id),
    questionId TEXT NOT NULL,       -- matches Question.id from the deck JSON
    questionText TEXT NOT NULL,     -- snapshotted, so history reads fine even if the deck changes later
    userAnswer TEXT NOT NULL,       -- what the user actually entered/selected
    correctAnswer TEXT NOT NULL
);
```

- Each completed session writes one `SessionHistory` row plus one
  `MissedQuestion` row per wrong answer.
- History is local per install only — no accounts, no network sync, works
  fully offline. Each device (phone, desktop) keeps independent history.
- A History screen lists past sessions (date, score) newest-first; selecting
  one shows its missed questions (user's answer vs. correct answer).

## UI/UX Flow & Screens

**Visual style:** calm-minimal — sage green accents, cream/off-white light
background, soft rounded cards, generous whitespace, large legible
typography. A dark variant uses a desaturated dark version of the same
palette. The app follows system theme by default, with a manual override
available from a settings affordance on Home.

**Screens** (same set on all three platforms, each with platform-appropriate
layout/navigation):

1. **Home** — deck loaded on app start; session-length stepper (min 10 /
   max deck size); "Start" button; entry point to History and theme
   settings.
2. **Question** — progress indicator ("Вопрос 6 из 10"); question text;
   either 4 tappable answer cards (multiple-choice) or a text input +
   submit (manual-entry); immediate correct/incorrect feedback before
   advancing to the next question.
3. **Results** — score summary (e.g. "8/10"); list of any questions missed
   in this session; buttons to start a new session or return Home.
4. **History** — list of past sessions (date, score), newest first.
5. **Session Detail** (from History) — missed questions for that past
   session: user's answer vs. correct answer.
6. **Load Error** — shown instead of Home if the bundled deck JSON fails
   validation at startup.

**Navigation:** Home → Question (loop) → Results → (New session → Question,
or → Home). History is reachable from Home and returns to Home.

## Error Handling

- **Malformed/invalid deck JSON at startup** (parse failure, wrong types,
  missing fields, a question without exactly 4 answers, or `correctIndex`
  out of range): shows the Load Error screen instead of Home; no crash.
  Since the deck is bundled (not user-supplied), this is a build-time safety
  net rather than an expected runtime case.
- **Deck smaller than the minimum session length (10):** the session-length
  stepper's minimum adapts down to the deck size. Treated as a build-time
  content concern, not something the end user needs to resolve.
- **Manual-entry empty submission:** treated as incorrect (an empty string
  won't match any real answer after normalization); no special-case
  blocking.
- **Persistence failures** (SQLDelight write error): the session still
  completes and shows Results in-memory; if saving history fails, it fails
  silently (logged), since losing one history entry isn't worth interrupting
  the study flow.

## Testing Strategy

- **Shared module** — unit tests in `commonTest`, run across all KMP
  targets:
  - Deck JSON parsing & validation (valid deck, malformed entries, edge
    cases)
  - Session generation (correct sample size; multiple-choice blocks always
    3-7 questions before each manual entry; no duplicate questions)
  - Answer normalization/matching (whitespace, punctuation stripping,
    case-insensitivity, all-punctuation input, etc.)
  - SQLDelight persistence (write/read round-trip for session history and
    missed questions)
- **UI** — no cross-platform UI test framework, given the separate-UI-per-
  platform architecture. Manual verification per platform for v1; basic
  Compose UI tests per app module (answering a question, completing a
  session) can be added later if desired, but are not required for v1.

## Out of Scope (v1)

- Cross-device history sync / accounts / backend
- Multiple decks or user-supplied JSON import
- Fuzzy/typo-tolerant manual-entry matching
- Session pause/resume or timers
- Automated UI tests
