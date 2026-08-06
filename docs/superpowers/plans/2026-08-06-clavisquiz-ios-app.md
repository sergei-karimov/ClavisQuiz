# ClavisQuiz iOS App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

> **⚠️ macOS + Xcode required.** Every task in this plan produces Kotlin/Native (iOS) code, which can only be compiled, run, and verified on macOS with Xcode installed — Kotlin/Native's iOS targets and the Xcode toolchain do not exist on Windows or Linux. This plan was written and self-reviewed on a Windows machine with no ability to compile or run any of it. The Kotlin code follows the same patterns already proven to compile and run correctly in Plans 1-2 (same shared-module APIs, same Compose Multiplatform/`androidx.lifecycle` versions, same architecture), and the Xcode-side setup follows JetBrains' standard, documented Compose Multiplatform iOS integration — but treat every "Expected:" line in this plan as a prediction, not a guarantee, and read the hedge notes marked **(verify on Mac)** carefully. Where a generated API's exact shape is version-sensitive, the note says so explicitly.

**Goal:** Build the iOS app for ClavisQuiz — the same six screens as the Android app (Home, Question, Results, History, Session Detail, Load Error), in Compose Multiplatform running on iOS, consuming the already-merged `shared` Kotlin Multiplatform module for all business logic and persistence.

**Architecture:** A new `:iosApp` Gradle module (Kotlin Multiplatform, iOS targets only) contains all UI code — screens, ViewModels, navigation, theme — written in Kotlin using Compose Multiplatform, compiled to a native framework (`ComposeApp.framework`). A minimal, mostly-boilerplate native Xcode project (created via Xcode's own "New Project" wizard, not hand-authored) hosts that framework behind a single `UIViewControllerRepresentable`. `:iosApp` owns 100% of its own UI code — no UI is shared with `:androidApp`. The `:shared` module gains iOS targets (`iosX64`, `iosArm64`, `iosSimulatorArm64`) and a `NativeSqliteDriver`-based `actual DatabaseDriverFactory`, extending the same expect/actual boundary Plan 1 left open and Plan 2 already extended once for Android. Since this module has no OS-native navigation controller to lean on (no Jetpack Navigation Compose equivalent is used here — that library is Android-only), navigation is a small hand-rolled Kotlin back-stack (`MutableList<Screen>`), with explicit on-screen back buttons for any pushed screen, styled to read as iOS ("‹ Back", large titles) rather than copying Android's Material chrome verbatim.

**Tech Stack:** Kotlin Multiplatform 2.1.0, Compose Multiplatform 1.7.3 (iOS targets), `androidx.lifecycle:lifecycle-viewmodel-compose` 2.8.7 (multiplatform-published since 2.8.0, including iOS targets), SQLDelight (`app.cash.sqldelight`) 2.0.2 with `native-driver`, Compose Multiplatform resources for bundling the deck JSON. iOS deployment target 15.0+. Xcode (latest stable) required to build.

This is Plan 3 of 4 for ClavisQuiz (iOS). Plan 4 (Desktop) builds its own UI on the same `shared` module later. Design spec: `docs/superpowers/specs/2026-08-03-clavisquiz-design.md`. Plan 2 (Android, already merged to `master`) is the closest sibling — this plan mirrors its screen set and business-logic wiring, adapted for iOS's toolchain and navigation model, and **deliberately bakes in two fixes Plan 2 only discovered in its own final review**: a try/catch + in-memory fallback around `HistoryRepository.recordSession` from the start (Task 5, not bolted on afterward), and a `Modifier.weight` on every scrollable list inside a `Column` from the start (Tasks 5-7).

## Global Constraints

- Minimum quiz session length is **10 questions**; Home's session-length control adapts its minimum down to the deck size if smaller (deck is 20 here, so this won't trigger, but the code must not assume `deckSize >= 10`).
- Manual-entry selection and answer shuffling are entirely `QuizSessionFactory`'s job (shared module); manual-entry correctness checking is entirely `AnswerMatcher.isCorrect`'s job — never reimplement either in `:iosApp`.
- Persistence is local-only SQLite — no network, no accounts, no sync. If a `HistoryRepository.recordSession` write fails, the session must still complete and show Results from an in-memory result, not crash (see Task 5).
- No shared UI code with `:androidApp` — this plan's composables live only under `iosApp/`.
- Visual style: calm-minimal — the exact same sage-green/cream palette and typography as the Android app (this is one visual design system across platforms), with iOS-flavored navigation chrome (large titles, "‹ Back" text buttons) rather than Android's Material top bars, since there is no OS-provided navigation bar in a hand-rolled Compose backstack.
- All 6 spec screens required: Home, Question, Results, History, Session Detail, Load Error. Navigation: Home → Question (loop) → Results → (New session → Question, or Home). History reachable from Home, returns to Home; Session Detail reachable from History, returns to History.

**Shared module API this plan consumes (from `master`, unchanged since Plan 1/2 — do not modify these signatures):**
```kotlin
// com.clavisquiz.model
data class Question(val id: String, val text: String, val answers: List<String>, val correctIndex: Int)
enum class QuestionMode { MULTIPLE_CHOICE, MANUAL_ENTRY }
data class SessionQuestion(val question: Question, val mode: QuestionMode, val shuffledAnswers: List<String>? = null, val correctShuffledIndex: Int? = null)
data class QuizSession(val questions: List<SessionQuestion>)

// com.clavisquiz.deck
sealed class DeckParseResult {
    data class Success(val questions: List<Question>) : DeckParseResult()
    data class Failure(val reason: String) : DeckParseResult()
}
object DeckParser { fun parse(jsonText: String): DeckParseResult }

// com.clavisquiz.engine
object QuizSessionFactory { fun create(deck: List<Question>, sessionLength: Int, random: Random = Random.Default): QuizSession }
object AnswerMatcher { fun isCorrect(userAnswer: String, correctAnswer: String): Boolean }

// com.clavisquiz.data
data class MissedAnswer(val questionId: String, val questionText: String, val userAnswer: String, val correctAnswer: String)
data class SessionResult(val completedAt: Long, val totalQuestions: Int, val correctCount: Int, val missed: List<MissedAnswer>)
data class SessionHistoryEntry(val id: Long, val completedAt: Long, val totalQuestions: Int, val correctCount: Int)
class HistoryRepository(driverFactory: DatabaseDriverFactory) {
    fun recordSession(result: SessionResult): Long
    fun getSessionHistory(): List<SessionHistoryEntry>  // newest first
    fun getMissedQuestions(sessionId: Long): List<MissedAnswer>
}
expect class DatabaseDriverFactory { fun createDriver(): SqlDriver }  // no constructor declared — each platform's actual defines its own
```

**Environment note:** this machine (Windows) cannot run any build/verify step in this plan. Every "Build/verify" step must be executed on a Mac with Xcode installed. `./gradlew` commands are cross-platform (use `./gradlew` not `./gradlew.bat` on macOS).

---

### Task 1: iOS targets for `:shared`, `:iosApp` module scaffold, and the native Xcode project

**Files:**
- Modify: `settings.gradle.kts`
- Modify: `gradle/libs.versions.toml`
- Modify: `shared/build.gradle.kts`
- Create: `shared/src/iosMain/kotlin/com/clavisquiz/data/DatabaseDriverFactory.kt`
- Test: `shared/src/iosTest/kotlin/com/clavisquiz/data/DatabaseDriverFactoryIosTest.kt`
- Create: `iosApp/build.gradle.kts`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/MainViewController.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt` (placeholder version — Task 4 replaces it with real navigation)
- Create (via Xcode, not by hand): `iosApp/iosApp.xcodeproj/`, `iosApp/iosApp/iOSApp.swift`, `iosApp/iosApp/ContentView.swift`, `iosApp/iosApp/Info.plist`

**Interfaces:**
- Consumes: `expect class DatabaseDriverFactory { fun createDriver(): SqlDriver }` (commonMain, unchanged) and `HistoryRepository` (shared module).
- Produces: `actual class DatabaseDriverFactory(databaseName: String)` on the iOS target, matching the JVM/Android actuals' pattern (own constructor, no `actual constructor` keyword). Produces a working `:iosApp` module + Xcode project that builds and runs a placeholder screen — later tasks replace `App()`'s body with real content without touching the Xcode project again.

- [ ] **Step 1: Add the iOS-specific catalog entries — modify `gradle/libs.versions.toml`**

Add this one line to the `[libraries]` section (versions/plugins are all already present from Plan 2):

```toml
sqldelight-native-driver = { module = "app.cash.sqldelight:native-driver", version.ref = "sqldelight" }
```

- [ ] **Step 2: Add `:iosApp` to `settings.gradle.kts`**

```kotlin
pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ClavisQuiz"

include(":shared")
include(":androidApp")
include(":iosApp")
```

- [ ] **Step 3: Add iOS targets to `:shared` — modify `shared/build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.android.library)
}

kotlin {
    jvm()
    androidTarget()
    iosX64()
    iosArm64()
    iosSimulatorArm64()

    jvmToolchain(17)

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.sqldelight.runtime)
        }
        jvmMain.dependencies {
            implementation(libs.sqldelight.jdbc.driver)
        }
        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
        }
        iosMain.dependencies {
            implementation(libs.sqldelight.native.driver)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        val androidInstrumentedTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.androidx.test.ext.junit)
                implementation(libs.androidx.test.runner)
                implementation(libs.androidx.test.core)
            }
        }
    }
}

android {
    namespace = "com.clavisquiz.shared"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

`iosMain` here is created automatically by Kotlin's default hierarchy template (active since Kotlin 1.9.20, and this project has not disabled it) the moment `iosX64()`/`iosArm64()`/`iosSimulatorArm64()` are declared — no manual `sourceSets { val iosMain by creating { ... } }` wiring is needed, matching how `androidMain`/`jvmMain` are already referenced directly elsewhere in this file.

- [ ] **Step 4: Implement the iOS actual driver — `shared/src/iosMain/kotlin/com/clavisquiz/data/DatabaseDriverFactory.kt`**

```kotlin
package com.clavisquiz.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.clavisquiz.db.ClavisQuizDatabase

actual class DatabaseDriverFactory(private val databaseName: String) {
    actual fun createDriver(): SqlDriver =
        NativeSqliteDriver(ClavisQuizDatabase.Schema, databaseName)
}
```

**(verify on Mac)** `NativeSqliteDriver`'s exact constructor overloads have varied across SQLDelight releases (some versions expose `NativeSqliteDriver(schema, name)`, others additionally take a `maxReaderConnections` or a `DatabaseConfiguration`). If this two-argument form doesn't resolve, check Xcode/IntelliJ's autocomplete on `NativeSqliteDriver(` for the 2.0.2 artifact and adjust — this mirrors the SQLDelight generated-name friction already handled in Plan 1.

- [ ] **Step 5: Write the iOS test — `shared/src/iosTest/kotlin/com/clavisquiz/data/DatabaseDriverFactoryIosTest.kt`**

```kotlin
package com.clavisquiz.data

import kotlin.test.Test
import kotlin.test.assertEquals

class DatabaseDriverFactoryIosTest {
    @Test
    fun recordsAndReadsBackASession() {
        val repository = HistoryRepository(DatabaseDriverFactory("clavisquiz_test.db"))
        val sessionId = repository.recordSession(
            SessionResult(
                completedAt = 1_700_000_000_000,
                totalQuestions = 10,
                correctCount = 7,
                missed = listOf(MissedAnswer("q1", "question text", "wrong", "right")),
            )
        )

        val history = repository.getSessionHistory()
        assertEquals(1, history.size)
        assertEquals(7, history[0].correctCount)

        val missed = repository.getMissedQuestions(sessionId)
        assertEquals(1, missed.size)
        assertEquals("q1", missed[0].questionId)
    }
}
```

- [ ] **Step 6: Build and test the shared module's new iOS target**

```bash
export JAVA_HOME=<your JDK 17 path>
./gradlew :shared:iosSimulatorArm64Test
```
Expected: BUILD SUCCESSFUL, 1 test passed, running on the iOS Simulator's test runner. If `iosSimulatorArm64Test` isn't the right task name for your Xcode/Kotlin version, run `./gradlew :shared:tasks --all | grep -i ios` to find the correct one (Apple Silicon Macs use `iosSimulatorArm64Test`; Intel Macs may need `iosX64Test`).

- [ ] **Step 7: Create `iosApp/build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    iosX64()
    iosArm64()
    iosSimulatorArm64()

    targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget> {
        binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.androidx.lifecycle.viewmodel.compose)
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "com.clavisquiz.ios.generated"
}
```

**(verify on Mac)** `compose.resources { }` is the Compose Multiplatform Gradle DSL for the resources plugin, active because `compose.components.resources` is on the classpath via the `org.jetbrains.compose` plugin already applied above — no separate plugin alias is needed. If IntelliJ reports this block as unresolved, check whether this Compose Multiplatform version needs an explicit `alias(libs.plugins.compose.multiplatform)`'s resources sub-plugin instead (unlikely at 1.7.3, but version-dependent).

- [ ] **Step 8: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt` (placeholder for this task only)**

```kotlin
package com.clavisquiz.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun App() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Text("ClavisQuiz")
        }
    }
}
```

- [ ] **Step 9: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/MainViewController.kt`**

```kotlin
package com.clavisquiz.ios

import androidx.compose.ui.window.ComposeUIViewController

fun MainViewController() = ComposeUIViewController { App() }
```

- [ ] **Step 10: Create the native Xcode project — do this in Xcode, not by hand**

1. Open Xcode → **File → New → Project… → iOS → App**.
2. Product Name: `iosApp`. Interface: **SwiftUI**. Language: **Swift**. Uncheck "Use Core Data" and "Include Tests" (not needed).
3. **Save location: the existing `iosApp/` folder at the repo root** (the same folder that now contains `build.gradle.kts` and `src/` from Steps 7-9). Xcode will create `iosApp/iosApp.xcodeproj` and `iosApp/iosApp/` (containing `iOSApp.swift`, `ContentView.swift`, `Assets.xcassets`, `Info.plist`) alongside the Gradle module's own files — they coexist fine since Gradle only looks at `build.gradle.kts`/`src/` and Xcode only looks inside `iosApp.xcodeproj`/`iosApp/`.
4. Select the **iosApp** project in the navigator → the **iosApp** target → **General** tab → set **Minimum Deployments** to **iOS 15.0**.
5. Select the target → **Build Phases** tab → click **+** → **New Run Script Phase**. Drag the new phase to run **before** "Compile Sources". Name it "Compile Kotlin Framework" and paste:
   ```bash
   cd "$SRCROOT/.."
   ./gradlew :iosApp:embedAndSignAppleFrameworkForXcode
   ```
6. Replace the contents of `iosApp/iosApp/ContentView.swift`:
   ```swift
   import SwiftUI
   import ComposeApp

   struct ComposeView: UIViewControllerRepresentable {
       func makeUIViewController(context: Context) -> UIViewController {
           MainViewControllerKt.MainViewController()
       }
       func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
   }

   struct ContentView: View {
       var body: some View {
           ComposeView()
               .ignoresSafeArea(.keyboard)
       }
   }
   ```
7. Leave `iOSApp.swift` as Xcode generated it (it should already just reference `ContentView()`).

**(verify on Mac)** `MainViewControllerKt.MainViewController()` is Kotlin/Native's standard top-level-function-to-Swift naming convention (a top-level Kotlin function `MainViewController()` in a file `MainViewController.kt` becomes `MainViewControllerKt.MainViewController()` in Swift). If Xcode's autocomplete shows a different generated name after the first successful build, use that instead.

- [ ] **Step 11: Build and run**

In Xcode, select an iOS Simulator (e.g. "iPhone 16") as the run destination and press **Run** (⌘R).
Expected: the app launches in the simulator showing a plain screen with the text "ClavisQuiz" visible — confirming the Kotlin framework built, embedded, and rendered correctly end-to-end.

- [ ] **Step 12: Commit**

```bash
git add settings.gradle.kts gradle/libs.versions.toml shared/build.gradle.kts shared/src/iosMain shared/src/iosTest iosApp
git commit -m "feat: add iOS target to shared module and scaffold iosApp"
```

---

### Task 2: Calm-minimal theme (shared visual system, iOS-flavored chrome)

**Files:**
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/Color.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/Type.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/Theme.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/ThemePreference.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/CupertinoTopBar.kt`
- Modify: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`

**Interfaces:**
- Produces: `com.clavisquiz.ios.theme.ClavisQuizTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)`; `ThemePreference` enum (`SYSTEM`, `LIGHT`, `DARK`); `CupertinoTopBar(title: String, onBack: () -> Unit)` for later screens (History, Session Detail) that need an explicit back affordance, since this app's hand-rolled navigation has no OS-level back gesture.

- [ ] **Step 1: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/Color.kt`**

Identical palette to the Android app — this is one visual design system across platforms.

```kotlin
package com.clavisquiz.ios.theme

import androidx.compose.ui.graphics.Color

val LightPrimary = Color(0xFF4F6B52)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFE3E8DF)
val LightOnPrimaryContainer = Color(0xFF1B2A1D)
val LightBackground = Color(0xFFFDFDFB)
val LightOnBackground = Color(0xFF2B2B2B)
val LightSurface = Color(0xFFF5F4EF)
val LightOnSurface = Color(0xFF2B2B2B)
val LightSurfaceVariant = Color(0xFFE8E6DF)
val LightOnSurfaceVariant = Color(0xFF4A4A46)
val LightError = Color(0xFFB3261E)
val LightOnError = Color(0xFFFFFFFF)

val DarkPrimary = Color(0xFFA3C2A8)
val DarkOnPrimary = Color(0xFF1B2A1D)
val DarkPrimaryContainer = Color(0xFF344337)
val DarkOnPrimaryContainer = Color(0xFFDCE8DD)
val DarkBackground = Color(0xFF1B1D1A)
val DarkOnBackground = Color(0xFFE4E3DE)
val DarkSurface = Color(0xFF242722)
val DarkOnSurface = Color(0xFFE4E3DE)
val DarkSurfaceVariant = Color(0xFF33362F)
val DarkOnSurfaceVariant = Color(0xFFC5C6BE)
val DarkError = Color(0xFFF2B8B5)
val DarkOnError = Color(0xFF601410)
```

- [ ] **Step 2: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/Type.kt`**

```kotlin
package com.clavisquiz.ios.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val ClavisQuizTypography = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 26.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
)
```

- [ ] **Step 3: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/Theme.kt`**

```kotlin
package com.clavisquiz.ios.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    error = LightError,
    onError = LightOnError,
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    error = DarkError,
    onError = DarkOnError,
)

@Composable
fun ClavisQuizTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ClavisQuizTypography,
        content = content,
    )
}
```

- [ ] **Step 4: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/ThemePreference.kt`**

```kotlin
package com.clavisquiz.ios.theme

enum class ThemePreference { SYSTEM, LIGHT, DARK }
```

- [ ] **Step 5: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme/CupertinoTopBar.kt`**

A large-title header with a leading text-style back button, standing in for iOS's native navigation bar since this app doesn't use `UINavigationController`.

```kotlin
package com.clavisquiz.ios.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun CupertinoTopBar(title: String, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp, top = 8.dp)) {
            Text("‹ Back", style = MaterialTheme.typography.bodyLarge)
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}
```

- [ ] **Step 6: Wrap `App()`'s placeholder content in the new theme — modify `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`**

```kotlin
package com.clavisquiz.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.clavisquiz.ios.theme.ClavisQuizTheme

@Composable
fun App() {
    ClavisQuizTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Text("ClavisQuiz")
        }
    }
}
```

- [ ] **Step 7: Build and run, verify light and dark**

Run in Xcode (⌘R) with the Simulator's appearance set to Light (Simulator menu → Features → Toggle Appearance, or Settings app inside the simulator). Expected: cream/off-white background, dark text. Toggle to Dark appearance and re-check: dark warm-gray background (`#1B1D1A`), light text — not pure black.

- [ ] **Step 8: Commit**

```bash
git add iosApp/src/commonMain/kotlin/com/clavisquiz/ios/theme iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt
git commit -m "feat: add calm-minimal theme and Cupertino-style top bar"
```

---

### Task 3: Deck bundling and app-level loading

**Files:**
- Create: `iosApp/src/commonMain/composeResources/files/deck.json`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/DeckLoader.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/AppContainer.kt`
- Modify: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`

**Interfaces:**
- Consumes: `DeckParser.parse(jsonText: String): DeckParseResult`, `HistoryRepository`, `DatabaseDriverFactory` (iOS actual from Task 1).
- Produces: `suspend fun readDeckJson(): String`; `object AppContainer { val historyRepository: HistoryRepository }`; `sealed class DeckLoadState` used by `App()` and consumed by later tasks.

- [ ] **Step 1: Create the bundled deck — `iosApp/src/commonMain/composeResources/files/deck.json`**

Same 20-question deck already shipped in the Android app.

```json
{
  "deck": [
    {"id": "term_001", "question": "What does \"ubiquitous\" mean?", "answers": ["Present everywhere", "Rare and unusual", "Hidden or secret", "Temporary"], "correctIndex": 0},
    {"id": "term_002", "question": "What does \"arbitrary\" mean?", "answers": ["Based on random choice, not reason", "Carefully planned", "Urgent", "Final and unchangeable"], "correctIndex": 0},
    {"id": "term_003", "question": "What does \"candid\" mean?", "answers": ["Honest and direct", "Hidden", "Slow to respond", "Overly formal"], "correctIndex": 0},
    {"id": "term_004", "question": "What does \"diligent\" mean?", "answers": ["Careful and hard-working", "Lazy", "Angry", "Shy"], "correctIndex": 0},
    {"id": "term_005", "question": "What does \"eloquent\" mean?", "answers": ["Fluent and persuasive in speech", "Confused", "Quiet", "Brief"], "correctIndex": 0},
    {"id": "term_006", "question": "What does \"frugal\" mean?", "answers": ["Careful with money", "Wasteful", "Generous", "Wealthy"], "correctIndex": 0},
    {"id": "term_007", "question": "What does \"gregarious\" mean?", "answers": ["Sociable, enjoys company", "Shy", "Angry", "Tired"], "correctIndex": 0},
    {"id": "term_008", "question": "What does \"hostile\" mean?", "answers": ["Unfriendly, antagonistic", "Friendly", "Neutral", "Curious"], "correctIndex": 0},
    {"id": "term_009", "question": "What does \"immense\" mean?", "answers": ["Huge", "Tiny", "Average", "Brief"], "correctIndex": 0},
    {"id": "term_010", "question": "What does \"jubilant\" mean?", "answers": ["Joyful, triumphant", "Sad", "Tired", "Angry"], "correctIndex": 0},
    {"id": "term_011", "question": "What does \"lucid\" mean?", "answers": ["Clear and easy to understand", "Confusing", "Loud", "Ancient"], "correctIndex": 0},
    {"id": "term_012", "question": "What does \"meticulous\" mean?", "answers": ["Very careful and precise", "Careless", "Fast", "Loud"], "correctIndex": 0},
    {"id": "term_013", "question": "What does \"novice\" mean?", "answers": ["A beginner", "An expert", "A leader", "A critic"], "correctIndex": 0},
    {"id": "term_014", "question": "What does \"obsolete\" mean?", "answers": ["No longer in use", "Brand new", "Expensive", "Popular"], "correctIndex": 0},
    {"id": "term_015", "question": "What does \"pragmatic\" mean?", "answers": ["Practical, focused on results", "Idealistic", "Emotional", "Careless"], "correctIndex": 0},
    {"id": "term_016", "question": "What does \"resilient\" mean?", "answers": ["Able to recover quickly", "Fragile", "Slow", "Stubborn"], "correctIndex": 0},
    {"id": "term_017", "question": "What does \"subtle\" mean?", "answers": ["Not obvious, delicate", "Loud", "Obvious", "Harsh"], "correctIndex": 0},
    {"id": "term_018", "question": "What does \"tenacious\" mean?", "answers": ["Persistent, holding firm", "Easily discouraged", "Careless", "Shy"], "correctIndex": 0},
    {"id": "term_019", "question": "What does \"vivid\" mean?", "answers": ["Bright and clear", "Dull", "Faint", "Blurry"], "correctIndex": 0},
    {"id": "term_020", "question": "What does \"zealous\" mean?", "answers": ["Very enthusiastic", "Indifferent", "Tired", "Calm"], "correctIndex": 0}
  ]
}
```

- [ ] **Step 2: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/DeckLoader.kt`**

```kotlin
package com.clavisquiz.ios

import com.clavisquiz.ios.generated.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi

@OptIn(ExperimentalResourceApi::class)
suspend fun readDeckJson(): String {
    val bytes = Res.readBytes("files/deck.json")
    return bytes.decodeToString()
}
```

**(verify on Mac)** `com.clavisquiz.ios.generated.resources.Res` is generated by the Compose Multiplatform resources plugin based on the `packageOfResClass = "com.clavisquiz.ios.generated"` set in Task 1's `iosApp/build.gradle.kts`. After the first Gradle sync in Xcode/IntelliJ, use autocomplete on `Res.` to confirm the exact generated function name and path argument shape (`readBytes(path: String)` reading from `files/<name>` is the current convention as of Compose Multiplatform 1.7.x, but this has changed across versions — adjust if autocomplete shows something different).

- [ ] **Step 3: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/AppContainer.kt`**

```kotlin
package com.clavisquiz.ios

import com.clavisquiz.data.DatabaseDriverFactory
import com.clavisquiz.data.HistoryRepository

object AppContainer {
    val historyRepository: HistoryRepository by lazy {
        HistoryRepository(DatabaseDriverFactory("clavisquiz.db"))
    }
}
```

- [ ] **Step 4: Wire deck loading into `App()` — modify `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`**

```kotlin
package com.clavisquiz.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.clavisquiz.deck.DeckParseResult
import com.clavisquiz.deck.DeckParser
import com.clavisquiz.ios.theme.ClavisQuizTheme
import com.clavisquiz.model.Question

sealed class DeckLoadState {
    data object Loading : DeckLoadState()
    data class Loaded(val deck: List<Question>) : DeckLoadState()
    data class Failed(val reason: String) : DeckLoadState()
}

@Composable
fun App() {
    var deckState by remember { mutableStateOf<DeckLoadState>(DeckLoadState.Loading) }

    LaunchedEffect(Unit) {
        val jsonText = readDeckJson()
        deckState = when (val result = DeckParser.parse(jsonText)) {
            is DeckParseResult.Success -> DeckLoadState.Loaded(result.questions)
            is DeckParseResult.Failure -> DeckLoadState.Failed(result.reason)
        }
    }

    ClavisQuizTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            when (val state = deckState) {
                is DeckLoadState.Loading -> {}
                is DeckLoadState.Failed -> Text("Error: ${state.reason}")
                is DeckLoadState.Loaded -> Text("Loaded ${state.deck.size} questions")
            }
        }
    }
}
```

- [ ] **Step 5: Build and run, verify the deck loaded**

Run in Xcode (⌘R). Expected: "Loaded 20 questions" (not an error, not a blank/loading screen after a moment).

- [ ] **Step 6: Commit**

```bash
git add iosApp/src/commonMain/composeResources iosApp/src/commonMain/kotlin/com/clavisquiz/ios/DeckLoader.kt iosApp/src/commonMain/kotlin/com/clavisquiz/ios/AppContainer.kt iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt
git commit -m "feat: bundle deck.json and load it at app startup"
```

---

### Task 4: Navigation scaffold, Home screen, Load Error screen

**Files:**
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/navigation/Screen.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/home/HomeViewModel.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/home/HomeScreen.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/loaderror/LoadErrorScreen.kt`
- Modify: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`

**Interfaces:**
- Consumes: `DeckLoadState` (Task 3).
- Produces: `sealed class Screen` (all 5 non-error destinations Tasks 4-7 will add to); `HomeScreen(deckSize: Int, themePreference: ThemePreference, onToggleTheme: () -> Unit, onStart: (Int) -> Unit, onOpenHistory: () -> Unit)`; `LoadErrorScreen(reason: String)`.

- [ ] **Step 1: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/navigation/Screen.kt`**

Unlike Android's string-based Navigation Compose routes, this hand-rolled backstack passes real Kotlin objects — so a screen that needs data (like Results needing an in-memory fallback result) can just carry it as a field, no serialization needed.

```kotlin
package com.clavisquiz.ios.navigation

import com.clavisquiz.data.SessionResult

sealed class Screen {
    data object Home : Screen()
    data class Question(val sessionLength: Int) : Screen()
    data class Results(val sessionId: Long?, val sessionLength: Int, val inMemoryResult: SessionResult?) : Screen()
    data object History : Screen()
    data class HistoryDetail(val sessionId: Long) : Screen()
}
```

- [ ] **Step 2: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/home/HomeViewModel.kt`**

Uses a private backing field + public getter for `sessionLength` (not `var ... private set` alongside a same-named setter function) — Plan 2's Android app hit a JVM platform-declaration clash doing it the other way; this avoids it from the start.

```kotlin
package com.clavisquiz.ios.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

class HomeViewModel(deckSize: Int) : ViewModel() {
    val minSessionLength: Int = minOf(10, deckSize)
    val maxSessionLength: Int = deckSize

    private var _sessionLength by mutableIntStateOf(minSessionLength)
    val sessionLength: Int get() = _sessionLength

    fun setSessionLength(value: Int) {
        _sessionLength = value.coerceIn(minSessionLength, maxSessionLength)
    }
}
```

- [ ] **Step 3: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/home/HomeScreen.kt`**

```kotlin
package com.clavisquiz.ios.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.clavisquiz.ios.theme.ThemePreference

@Composable
fun HomeScreen(
    deckSize: Int,
    themePreference: ThemePreference,
    onToggleTheme: () -> Unit,
    onStart: (sessionLength: Int) -> Unit,
    onOpenHistory: () -> Unit,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer { HomeViewModel(deckSize) }
        }
    )

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ClavisQuiz", style = MaterialTheme.typography.headlineMedium)
                TextButton(onClick = onToggleTheme) {
                    Text(
                        when (themePreference) {
                            ThemePreference.SYSTEM -> "Theme: Auto"
                            ThemePreference.LIGHT -> "Theme: Light"
                            ThemePreference.DARK -> "Theme: Dark"
                        }
                    )
                }
            }
            Text(
                "Study $deckSize terms",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp, bottom = 32.dp),
            )
            Text("Session length: ${viewModel.sessionLength}", style = MaterialTheme.typography.titleLarge)
            Slider(
                value = viewModel.sessionLength.toFloat(),
                onValueChange = { viewModel.setSessionLength(it.toInt()) },
                valueRange = viewModel.minSessionLength.toFloat()..viewModel.maxSessionLength.toFloat(),
                steps = (viewModel.maxSessionLength - viewModel.minSessionLength - 1).coerceAtLeast(0),
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            )
            Button(onClick = { onStart(viewModel.sessionLength) }, modifier = Modifier.fillMaxWidth()) {
                Text("Start")
            }
            TextButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("History")
            }
        }
    }
}
```

- [ ] **Step 4: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/loaderror/LoadErrorScreen.kt`**

```kotlin
package com.clavisquiz.ios.ui.loaderror

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun LoadErrorScreen(reason: String) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Couldn't load the quiz deck", style = MaterialTheme.typography.titleLarge)
            Text(reason, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
```

- [ ] **Step 5: Wire navigation and the theme toggle — replace `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`**

```kotlin
package com.clavisquiz.ios

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.clavisquiz.deck.DeckParseResult
import com.clavisquiz.deck.DeckParser
import com.clavisquiz.ios.navigation.Screen
import com.clavisquiz.ios.theme.ClavisQuizTheme
import com.clavisquiz.ios.theme.ThemePreference
import com.clavisquiz.ios.ui.home.HomeScreen
import com.clavisquiz.ios.ui.loaderror.LoadErrorScreen
import com.clavisquiz.model.Question

sealed class DeckLoadState {
    data object Loading : DeckLoadState()
    data class Loaded(val deck: List<Question>) : DeckLoadState()
    data class Failed(val reason: String) : DeckLoadState()
}

@Composable
fun App() {
    var deckState by remember { mutableStateOf<DeckLoadState>(DeckLoadState.Loading) }

    LaunchedEffect(Unit) {
        val jsonText = readDeckJson()
        deckState = when (val result = DeckParser.parse(jsonText)) {
            is DeckParseResult.Success -> DeckLoadState.Loaded(result.questions)
            is DeckParseResult.Failure -> DeckLoadState.Failed(result.reason)
        }
    }

    var themePreference by remember { mutableStateOf(ThemePreference.SYSTEM) }
    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    ClavisQuizTheme(darkTheme = darkTheme) {
        Surface(modifier = Modifier.fillMaxSize()) {
            when (val state = deckState) {
                is DeckLoadState.Loading -> {}
                is DeckLoadState.Failed -> LoadErrorScreen(reason = state.reason)
                is DeckLoadState.Loaded -> {
                    val backStack = remember { mutableStateListOf<Screen>(Screen.Home) }

                    when (val current = backStack.last()) {
                        is Screen.Home -> HomeScreen(
                            deckSize = state.deck.size,
                            themePreference = themePreference,
                            onToggleTheme = {
                                themePreference = when (themePreference) {
                                    ThemePreference.SYSTEM -> ThemePreference.LIGHT
                                    ThemePreference.LIGHT -> ThemePreference.DARK
                                    ThemePreference.DARK -> ThemePreference.SYSTEM
                                }
                            },
                            onStart = { sessionLength -> backStack.add(Screen.Question(sessionLength)) },
                            onOpenHistory = { backStack.add(Screen.History) },
                        )
                        is Screen.Question -> {} // wired in Task 5
                        is Screen.Results -> {} // wired in Task 6
                        is Screen.History -> {} // wired in Task 7
                        is Screen.HistoryDetail -> {} // wired in Task 7
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 6: Build and run, verify Home renders and the theme toggle cycles**

Run in Xcode (⌘R). Expected: "ClavisQuiz" title, "Study 20 terms", a "Theme: Auto" button top-right, a slider, a "Start" button, a "History" text button — on the calm-minimal cream background. Tap "Theme: Auto" and confirm it cycles to "Theme: Light", then "Theme: Dark", then back to "Theme: Auto".

- [ ] **Step 7: Commit**

```bash
git add iosApp/src/commonMain/kotlin/com/clavisquiz/ios/navigation iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/home iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/loaderror iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt
git commit -m "feat: add navigation scaffold, Home screen, Load Error screen"
```

---

### Task 5: Question screen and quiz engine wiring

**Files:**
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/PlatformTime.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/question/QuestionViewModel.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/question/QuestionScreen.kt`
- Modify: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`

**Interfaces:**
- Consumes: `QuizSessionFactory.create`, `AnswerMatcher.isCorrect`, `HistoryRepository.recordSession`, `SessionResult`, `MissedAnswer` (shared module); `Screen.Question`, `Screen.Results` (Task 4).
- Produces: `QuestionScreen(deck: List<Question>, sessionLength: Int, historyRepository: HistoryRepository, onSessionComplete: (sessionId: Long?, result: SessionResult) -> Unit)`. `sessionId` is `null` if the write to `HistoryRepository` failed — Task 6's Results screen must handle that by rendering from the passed-through `SessionResult` instead of querying the database (this is baked in from the start, unlike Plan 2's Android app which added it in a final-review fix wave).

- [ ] **Step 1: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/PlatformTime.kt`**

`System.currentTimeMillis()` isn't available outside the JVM; this module has only iOS targets, so it can call `NSDate` directly (no `expect`/`actual` needed since there's only one platform in this module).

```kotlin
package com.clavisquiz.ios

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.timeIntervalSince1970

fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

fun formatTimestamp(millis: Long): String {
    val date = NSDate(timeIntervalSince1970 = millis / 1000.0)
    val formatter = NSDateFormatter().apply {
        dateStyle = NSDateFormatterMediumStyle
        timeStyle = NSDateFormatterMediumStyle
    }
    return formatter.stringFromDate(date)
}
```

- [ ] **Step 2: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/question/QuestionViewModel.kt`**

`advance()` guards `historyRepository.recordSession(...)` in a try/catch: on success, `completedResult` carries the real `sessionId`; on failure, it carries `null` alongside the already-computed `SessionResult`, so Results can still render the user's actual score without ever touching the database for a session that was never written.

```kotlin
package com.clavisquiz.ios.ui.question

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionResult
import com.clavisquiz.engine.AnswerMatcher
import com.clavisquiz.engine.QuizSessionFactory
import com.clavisquiz.ios.currentTimeMillis
import com.clavisquiz.model.Question
import com.clavisquiz.model.SessionQuestion

sealed class AnswerFeedback {
    data object None : AnswerFeedback()
    data class Shown(val wasCorrect: Boolean, val correctAnswerText: String) : AnswerFeedback()
}

class QuestionViewModel(
    deck: List<Question>,
    sessionLength: Int,
    private val historyRepository: HistoryRepository,
) : ViewModel() {
    private val session = QuizSessionFactory.create(deck, sessionLength)
    private val missed = mutableListOf<MissedAnswer>()
    private var correctCount = 0

    var currentIndex by mutableStateOf(0)
        private set

    var feedback by mutableStateOf<AnswerFeedback>(AnswerFeedback.None)
        private set

    var completedResult by mutableStateOf<Pair<Long?, SessionResult>?>(null)
        private set

    val totalQuestions: Int = session.questions.size

    val currentQuestion: SessionQuestion
        get() = session.questions[currentIndex]

    fun submitMultipleChoice(selectedIndex: Int) {
        if (feedback != AnswerFeedback.None) return
        val question = currentQuestion
        val shuffledAnswers = question.shuffledAnswers!!
        val correctShuffledIndex = question.correctShuffledIndex!!
        val correctText = shuffledAnswers[correctShuffledIndex]
        val wasCorrect = selectedIndex == correctShuffledIndex
        recordAnswer(wasCorrect, correctText, userAnswer = shuffledAnswers[selectedIndex])
    }

    fun submitManualEntry(text: String) {
        if (feedback != AnswerFeedback.None) return
        val question = currentQuestion
        val correctText = question.question.answers[question.question.correctIndex]
        val wasCorrect = AnswerMatcher.isCorrect(text, correctText)
        recordAnswer(wasCorrect, correctText, userAnswer = text)
    }

    private fun recordAnswer(wasCorrect: Boolean, correctText: String, userAnswer: String) {
        val question = currentQuestion
        if (wasCorrect) {
            correctCount++
        } else {
            missed.add(
                MissedAnswer(
                    questionId = question.question.id,
                    questionText = question.question.text,
                    userAnswer = userAnswer,
                    correctAnswer = correctText,
                )
            )
        }
        feedback = AnswerFeedback.Shown(wasCorrect, correctText)
    }

    fun advance() {
        feedback = AnswerFeedback.None
        if (currentIndex < session.questions.lastIndex) {
            currentIndex++
        } else {
            val result = SessionResult(
                completedAt = currentTimeMillis(),
                totalQuestions = totalQuestions,
                correctCount = correctCount,
                missed = missed,
            )
            val sessionId = try {
                historyRepository.recordSession(result)
            } catch (e: Exception) {
                println("QuestionViewModel: failed to record session: $e")
                null
            }
            completedResult = sessionId to result
        }
    }
}
```

- [ ] **Step 3: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/question/QuestionScreen.kt`**

The multiple-choice answer list uses `Modifier.weight(1f, fill = false)` inside the outer `Column` — Plan 2's Android app shipped without this and the Next/Finish button could be pushed off-screen on some viewports; this bakes the fix in from the start.

```kotlin
package com.clavisquiz.ios.ui.question

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.SessionResult
import com.clavisquiz.model.Question
import com.clavisquiz.model.QuestionMode

@Composable
fun QuestionScreen(
    deck: List<Question>,
    sessionLength: Int,
    historyRepository: HistoryRepository,
    onSessionComplete: (sessionId: Long?, result: SessionResult) -> Unit,
) {
    val viewModel: QuestionViewModel = viewModel(
        factory = viewModelFactory {
            initializer { QuestionViewModel(deck, sessionLength, historyRepository) }
        }
    )

    LaunchedEffect(viewModel.completedResult) {
        viewModel.completedResult?.let { (sessionId, result) -> onSessionComplete(sessionId, result) }
    }

    val question = viewModel.currentQuestion
    var manualEntryText by remember(viewModel.currentIndex) { mutableStateOf("") }
    val feedback = viewModel.feedback

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Text(
                "Question ${viewModel.currentIndex + 1} of ${viewModel.totalQuestions}",
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(
                progress = { (viewModel.currentIndex + 1).toFloat() / viewModel.totalQuestions },
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            )
            Text(
                question.question.text,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = 16.dp),
            )

            if (question.mode == QuestionMode.MULTIPLE_CHOICE) {
                val shuffledAnswers = question.shuffledAnswers!!
                LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                    items(shuffledAnswers.size) { index ->
                        val answerText = shuffledAnswers[index]
                        Card(
                            onClick = { viewModel.submitMultipleChoice(index) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (feedback is AnswerFeedback.Shown && answerText == feedback.correctAnswerText) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            ),
                        ) {
                            Text(answerText, modifier = Modifier.padding(16.dp))
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = manualEntryText,
                    onValueChange = { manualEntryText = it },
                    label = { Text("Your answer") },
                    enabled = feedback == AnswerFeedback.None,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { viewModel.submitManualEntry(manualEntryText) },
                    enabled = feedback == AnswerFeedback.None,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    Text("Submit")
                }
            }

            if (feedback is AnswerFeedback.Shown) {
                Text(
                    if (feedback.wasCorrect) "Correct!" else "Correct answer: ${feedback.correctAnswerText}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 16.dp),
                )
                Button(onClick = { viewModel.advance() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text(if (viewModel.currentIndex < viewModel.totalQuestions - 1) "Next" else "Finish")
                }
            }
        }
    }
}
```

- [ ] **Step 4: Wire the Question screen — modify `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`**

Add this import alongside the existing ones:

```kotlin
import com.clavisquiz.ios.ui.question.QuestionScreen
```

Replace the `is Screen.Question -> {}` line with:

```kotlin
                        is Screen.Question -> QuestionScreen(
                            deck = state.deck,
                            sessionLength = current.sessionLength,
                            historyRepository = AppContainer.historyRepository,
                            onSessionComplete = { sessionId, result ->
                                backStack.removeAt(backStack.lastIndex)
                                backStack.add(Screen.Results(sessionId, current.sessionLength, if (sessionId == null) result else null))
                            },
                        )
```

(There is no `is Screen.Results ->` real rendering yet — that's Task 6. Until then, finishing a full session will show a blank screen at the Results step rather than crash, since `backStack.last()`'s `when` still has an empty `{}` branch for `Screen.Results`. Task 6 fills it in immediately after.)

- [ ] **Step 5: Build and run, verify one question end-to-end**

Run in Xcode (⌘R). Tap "Start". Expected: a Question screen ("Question 1 of N", a question, and either 4 answer cards or a text field). Answer it (tap a card, or type into the field and tap "Submit"). Expected: feedback appears ("Correct!" or "Correct answer: …") followed by a "Next"/"Finish" button.

- [ ] **Step 6: Commit**

```bash
git add iosApp/src/commonMain/kotlin/com/clavisquiz/ios/PlatformTime.kt iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/question iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt
git commit -m "feat: add Question screen and quiz session wiring"
```

---

### Task 6: Results screen

**Files:**
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/results/ResultsViewModel.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/results/ResultsScreen.kt`
- Modify: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`

**Interfaces:**
- Consumes: `HistoryRepository.getSessionHistory`, `.getMissedQuestions` (shared module); `Screen.Results`, `Screen.Question` (Task 4/5).
- Produces: `ResultsScreen(sessionId: Long?, inMemoryResult: SessionResult?, historyRepository: HistoryRepository, onNewSession: () -> Unit, onHome: () -> Unit)`.

- [ ] **Step 1: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/results/ResultsViewModel.kt`**

If `inMemoryResult` is non-null (the DB write failed in Task 5), render directly from it and never touch `historyRepository`. Otherwise look the session up by `sessionId` as normal.

```kotlin
package com.clavisquiz.ios.ui.results

import androidx.lifecycle.ViewModel
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionResult

data class ResultsUiState(
    val correctCount: Int,
    val totalQuestions: Int,
    val missed: List<MissedAnswer>,
)

class ResultsViewModel(
    sessionId: Long?,
    inMemoryResult: SessionResult?,
    historyRepository: HistoryRepository,
) : ViewModel() {
    val uiState: ResultsUiState? = when {
        inMemoryResult != null -> ResultsUiState(
            correctCount = inMemoryResult.correctCount,
            totalQuestions = inMemoryResult.totalQuestions,
            missed = inMemoryResult.missed,
        )
        sessionId != null -> historyRepository.getSessionHistory()
            .find { it.id == sessionId }
            ?.let { summary ->
                ResultsUiState(
                    correctCount = summary.correctCount,
                    totalQuestions = summary.totalQuestions,
                    missed = historyRepository.getMissedQuestions(sessionId),
                )
            }
        else -> null
    }
}
```

- [ ] **Step 2: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/results/ResultsScreen.kt`**

```kotlin
package com.clavisquiz.ios.ui.results

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.SessionResult

@Composable
fun ResultsScreen(
    sessionId: Long?,
    inMemoryResult: SessionResult?,
    historyRepository: HistoryRepository,
    onNewSession: () -> Unit,
    onHome: () -> Unit,
) {
    val viewModel: ResultsViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ResultsViewModel(sessionId, inMemoryResult, historyRepository) }
        }
    )
    val state = viewModel.uiState

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Text("Session complete", style = MaterialTheme.typography.headlineMedium)

            if (state != null) {
                Text(
                    "${state.correctCount}/${state.totalQuestions}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
                )
                if (state.missed.isNotEmpty()) {
                    Text("Missed", style = MaterialTheme.typography.titleLarge)
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        items(state.missed) { missed ->
                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(missed.questionText, style = MaterialTheme.typography.bodyLarge)
                                Text("Your answer: ${missed.userAnswer}", style = MaterialTheme.typography.bodyMedium)
                                Text("Correct: ${missed.correctAnswer}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            Button(onClick = onNewSession, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text("New session")
            }
            OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Home")
            }
        }
    }
}
```

- [ ] **Step 3: Wire the Results screen — modify `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`**

Add this import:

```kotlin
import com.clavisquiz.ios.ui.results.ResultsScreen
```

Replace the `is Screen.Results -> {}` line with:

```kotlin
                        is Screen.Results -> ResultsScreen(
                            sessionId = current.sessionId,
                            inMemoryResult = current.inMemoryResult,
                            historyRepository = AppContainer.historyRepository,
                            onNewSession = {
                                backStack.removeAt(backStack.lastIndex)
                                backStack.add(Screen.Question(current.sessionLength))
                            },
                            onHome = {
                                while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                            },
                        )
```

- [ ] **Step 4: Build and run, verify a full session reaches Results**

Run in Xcode (⌘R). Tap "Start", then repeatedly answer each question and tap "Next"/"Finish" until the session ends. Expected: "Session complete" with a score like "N/N", a missed-questions list (if any), "New session" and "Home" buttons. Tap "Home" and confirm you land back on the Home screen.

- [ ] **Step 5: Commit**

```bash
git add iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/results iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt
git commit -m "feat: add Results screen"
```

---

### Task 7: History and Session Detail screens

**Files:**
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/history/HistoryViewModel.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/history/HistoryScreen.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/historydetail/HistoryDetailViewModel.kt`
- Create: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/historydetail/HistoryDetailScreen.kt`
- Modify: `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`

**Interfaces:**
- Consumes: `HistoryRepository.getSessionHistory`, `.getMissedQuestions` (shared module); `Screen.History`, `Screen.HistoryDetail` (Task 4); `formatTimestamp` (Task 5).
- Produces: `HistoryScreen(historyRepository: HistoryRepository, onOpenSession: (Long) -> Unit, onBack: () -> Unit)`; `HistoryDetailScreen(sessionId: Long, historyRepository: HistoryRepository, onBack: () -> Unit)`. This is the final task of the plan — after this, all six spec screens exist and are reachable.

- [ ] **Step 1: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/history/HistoryViewModel.kt`**

```kotlin
package com.clavisquiz.ios.ui.history

import androidx.lifecycle.ViewModel
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.SessionHistoryEntry

class HistoryViewModel(historyRepository: HistoryRepository) : ViewModel() {
    val sessions: List<SessionHistoryEntry> = historyRepository.getSessionHistory()
}
```

- [ ] **Step 2: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/history/HistoryScreen.kt`**

Uses `CupertinoTopBar` for the back affordance, since this app's hand-rolled navigation has no OS-level back gesture.

```kotlin
package com.clavisquiz.ios.ui.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.ios.formatTimestamp
import com.clavisquiz.ios.theme.CupertinoTopBar

@Composable
fun HistoryScreen(
    historyRepository: HistoryRepository,
    onOpenSession: (sessionId: Long) -> Unit,
    onBack: () -> Unit,
) {
    val viewModel: HistoryViewModel = viewModel(
        factory = viewModelFactory {
            initializer { HistoryViewModel(historyRepository) }
        }
    )

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            CupertinoTopBar(title = "History", onBack = onBack)
            if (viewModel.sessions.isEmpty()) {
                Text("No sessions yet", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(24.dp))
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    items(viewModel.sessions) { session ->
                        Card(
                            onClick = { onOpenSession(session.id) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        ) {
                            Text(
                                formatTimestamp(session.completedAt),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                            Text(
                                "${session.correctCount}/${session.totalQuestions}",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 3: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/historydetail/HistoryDetailViewModel.kt`**

```kotlin
package com.clavisquiz.ios.ui.historydetail

import androidx.lifecycle.ViewModel
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionHistoryEntry

class HistoryDetailViewModel(
    sessionId: Long,
    historyRepository: HistoryRepository,
) : ViewModel() {
    val summary: SessionHistoryEntry? = historyRepository.getSessionHistory().find { it.id == sessionId }
    val missed: List<MissedAnswer> = historyRepository.getMissedQuestions(sessionId)
}
```

- [ ] **Step 4: Create `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/historydetail/HistoryDetailScreen.kt`**

```kotlin
package com.clavisquiz.ios.ui.historydetail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.ios.formatTimestamp
import com.clavisquiz.ios.theme.CupertinoTopBar

@Composable
fun HistoryDetailScreen(
    sessionId: Long,
    historyRepository: HistoryRepository,
    onBack: () -> Unit,
) {
    val viewModel: HistoryDetailViewModel = viewModel(
        factory = viewModelFactory {
            initializer { HistoryDetailViewModel(sessionId, historyRepository) }
        }
    )
    val summary = viewModel.summary

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            CupertinoTopBar(title = "Session Detail", onBack = onBack)
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                if (summary != null) {
                    Text(formatTimestamp(summary.completedAt), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${summary.correctCount}/${summary.totalQuestions}",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
                    )
                }
                if (viewModel.missed.isEmpty()) {
                    Text("No missed questions", style = MaterialTheme.typography.bodyLarge)
                } else {
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        items(viewModel.missed) { missed ->
                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(missed.questionText, style = MaterialTheme.typography.bodyLarge)
                                Text("Your answer: ${missed.userAnswer}", style = MaterialTheme.typography.bodyMedium)
                                Text("Correct: ${missed.correctAnswer}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 5: Wire the History and Session Detail screens — modify `iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt`**

Add these imports:

```kotlin
import com.clavisquiz.ios.ui.history.HistoryScreen
import com.clavisquiz.ios.ui.historydetail.HistoryDetailScreen
```

Replace the `is Screen.History -> {}` and `is Screen.HistoryDetail -> {}` lines with:

```kotlin
                        is Screen.History -> HistoryScreen(
                            historyRepository = AppContainer.historyRepository,
                            onOpenSession = { sessionId -> backStack.add(Screen.HistoryDetail(sessionId)) },
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                        )
                        is Screen.HistoryDetail -> HistoryDetailScreen(
                            sessionId = current.sessionId,
                            historyRepository = AppContainer.historyRepository,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                        )
```

- [ ] **Step 6: Build and run, verify History and Session Detail**

Run in Xcode (⌘R). Complete a session first if History is empty (repeat Task 6's Step 4). From Home, tap "History". Expected: a list of past sessions, each showing a date and score. Tap one. Expected: a detail screen with the same score and either "No missed questions" or a list of missed questions, plus a "‹ Back" button. Tap it and confirm you return to the History list; tap "‹ Back" again and confirm you return to Home.

- [ ] **Step 7: Commit**

```bash
git add iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/history iosApp/src/commonMain/kotlin/com/clavisquiz/ios/ui/historydetail iosApp/src/commonMain/kotlin/com/clavisquiz/ios/App.kt
git commit -m "feat: add History and Session Detail screens"
```

---

## Plan Self-Review Notes

- **Spec coverage:** all six required screens (Home, Question, Results, History, Session Detail, Load Error) are built (Tasks 4-7); calm-minimal theme with a manual light/dark override (Task 2, toggle in Task 4); manual-entry vs multiple-choice rendering and answer checking delegate entirely to the `shared` module (Task 5); session history persistence goes through the real iOS `NativeSqliteDriver` (Task 1); navigation matches the spec's flow. Two defects Plan 2 (Android) only found in its own final whole-branch review — the missing persistence-failure fallback and the missing `LazyColumn` weight modifier — are designed in from Task 5 onward here, not deferred. Desktop UI, cross-device sync, and automated UI tests remain explicitly out of scope per the spec's "Out of Scope (v1)" section.
- **Placeholder scan:** no TBD/TODO markers. Every "(verify on Mac)" note is an honest, scoped hedge about a specific version-sensitive generated API or constructor overload — never a stand-in for missing design work. Every step has complete file content or a fully specified diff.
- **Type consistency:** `Screen` (Task 4) is defined once and used unchanged by Tasks 5-7 (`Screen.Question`, `Screen.Results`, `Screen.History`, `Screen.HistoryDetail`). `HistoryRepository`, `SessionResult`, `MissedAnswer`, `SessionHistoryEntry`, `DatabaseDriverFactory` all match the shared module's actual shipped signatures (re-verified by reading the merged `master` source directly, not from memory). `AppContainer.historyRepository` (Task 3) is used identically by Tasks 5-7. `formatTimestamp`/`currentTimeMillis` (Task 5) are used unchanged by Task 7.
