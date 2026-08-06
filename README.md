# ClavisQuiz

A calm, minimal vocabulary and key-term study quiz app, built with Kotlin Multiplatform. Business logic (deck parsing, quiz session generation, answer checking, session history) is shared across all platforms; each platform gets its own native UI.

## How it works

- Questions and their four answer options are loaded from a bundled JSON deck at startup.
- Each study session has at least 10 questions. A random 3-7 of them are presented as free-text manual entry instead of multiple choice, with lenient matching (trimmed whitespace, stripped edge punctuation, case-insensitive) so typos in formatting don't cost you a right answer.
- Past sessions (score and missed questions) are saved locally on-device — no accounts, no network, no sync.

## Screens

Home · Question · Results · History · Session Detail · Load Error

## Architecture

```
ClavisQuiz/
├── shared/       Kotlin Multiplatform module — no UI.
│                 Deck parsing/validation, quiz session engine, answer
│                 matching, and local SQLite persistence (SQLDelight).
│                 Targets: JVM, Android.
└── androidApp/   Android UI (Jetpack Compose via Compose Multiplatform).
                  Consumes `shared`; owns all of its own screens/navigation.
```

iOS and Desktop apps are planned, each getting their own UI module on top of the same `shared` business logic — no UI code is ever shared between platforms, only the underlying data/logic layer.

### `shared` module

| Component | Responsibility |
|---|---|
| `com.clavisquiz.deck.DeckParser` | Parses and validates the deck JSON |
| `com.clavisquiz.engine.QuizSessionFactory` | Samples a session from the deck, picks manual-entry questions, shuffles answers |
| `com.clavisquiz.engine.AnswerMatcher` | Normalizes and checks manual-entry answers |
| `com.clavisquiz.data.HistoryRepository` | Records and reads back past session results (SQLDelight / SQLite) |
| `com.clavisquiz.data.DatabaseDriverFactory` | `expect`/`actual` SQLite driver — JVM (`JdbcSqliteDriver`) and Android (`AndroidSqliteDriver`) implementations, extended per platform without touching shared code |

## Tech stack

- Kotlin Multiplatform 2.1.0
- Compose Multiplatform 1.7.3 (Android target)
- Jetpack Navigation Compose 2.8.4
- SQLDelight (`app.cash.sqldelight`) 2.0.2
- kotlinx.serialization 1.7.3
- Android Gradle Plugin 8.7.2 · `compileSdk`/`targetSdk` 35 · `minSdk` 26
- JDK 17+

## Building and running

```bash
# Run the shared module's unit tests (JVM target)
./gradlew.bat :shared:jvmTest

# Run the shared module's Android instrumented tests (needs a connected device/emulator)
./gradlew.bat :shared:connectedDebugAndroidTest

# Build and install the Android app on a connected device/emulator
./gradlew.bat :androidApp:installDebug
```

## Docs

- [Design spec](docs/superpowers/specs/2026-08-03-clavisquiz-design.md)
- [Shared module implementation plan](docs/superpowers/plans/2026-08-03-clavisquiz-shared-module.md)
- [Android app implementation plan](docs/superpowers/plans/2026-08-03-clavisquiz-android-app.md)
