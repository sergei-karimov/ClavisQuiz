# ClavisQuiz Android App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the Android app for ClavisQuiz — Home, Question, Results, History, Session Detail, and Load Error screens in Jetpack Compose (via the Compose Multiplatform Gradle plugin), consuming the already-merged `shared` Kotlin Multiplatform module for all business logic and persistence.

**Architecture:** A new `:androidApp` Gradle module (`com.android.application` + Compose Multiplatform) owns 100% of its own UI code — no shared composables with future iOS/Desktop plans. It depends on `:shared` for `DeckParser`, `QuizSessionFactory`, `AnswerMatcher`, and `HistoryRepository`. The `:shared` module gains an `androidTarget()` and an `AndroidSqliteDriver`-based `actual DatabaseDriverFactory`, extending the expect/actual boundary that Plan 1 deliberately left open for this. Screens are plain `@Composable` functions backed by small `ViewModel`s holding Compose `State`; navigation is Jetpack Navigation Compose with string routes.

**Tech Stack:** Kotlin Multiplatform 2.1.0, Compose Multiplatform 1.7.3 (Android target only, for now), AGP 8.7.2, Jetpack Navigation Compose 2.8.4, `androidx.lifecycle:lifecycle-viewmodel-compose` 2.8.7, SQLDelight (`app.cash.sqldelight`) 2.0.2 with `android-driver`. `compileSdk`/`targetSdk` 35, `minSdk` 26, JDK 17+.

This is Plan 2 of 4 for ClavisQuiz (Android). Plans 3-4 (iOS, Desktop) build their own UI on the same `shared` module later. Design spec: `docs/superpowers/specs/2026-08-03-clavisquiz-design.md`. Plan 1 (already merged to `master`) built the `shared` module — its public API is summarized in Global Constraints below since this plan's tasks consume it directly.

## Global Constraints

- Minimum quiz session length is **10 questions**, but the Home screen's session-length control must adapt its minimum down to the deck size if the deck has fewer than 10 questions (it won't here — the bundled deck has 20 — but the code must not assume `deckSize >= 10`).
- Manual-entry question count and answer shuffling are entirely handled by `QuizSessionFactory` (Plan 1) — the Android app never re-implements this logic, only renders `SessionQuestion.mode`.
- Manual-entry correctness checking is entirely handled by `AnswerMatcher.isCorrect(userAnswer, correctAnswer)` (Plan 1) — never re-implement normalization in the app.
- Persistence is **local-only** SQLite via SQLDelight — no network calls, no accounts, no sync.
- No shared UI code with other platform app modules — this plan's composables live only under `androidApp/`.
- Visual style: calm-minimal — sage green accents, cream/off-white light background, soft rounded cards, generous whitespace. A desaturated dark variant follows system theme by default, with a manual override.
- Screens required by the spec: Home, Question, Results, History, Session Detail, Load Error. Navigation: Home → Question (loop) → Results → (New session → Question, or Home). History reachable from Home, returns to Home.

**Shared module API this plan consumes (from `master`, already built and tested in Plan 1 — do not modify these signatures):**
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

**Environment (already set up on this machine — verify, don't reinstall):** JDK 17 at `C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot`; Android SDK at `%LOCALAPPDATA%\Android\Sdk` (`compileSdk`/`platforms` 35 and 36 installed, `build-tools` 35.0.0/36.0.0, `platform-tools`, `emulator`); an AVD named `Medium_Phone` exists. Every task that runs Gradle or `adb` must set these explicitly in its shell (a fresh shell may not have inherited the system PATH/env changes):
```bash
export JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot"
export ANDROID_HOME="C:\Users\serge\AppData\Local\Android\Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
```
Check for a running emulator/device first with `adb devices`. If none is listed, boot one in the background and wait for it:
```bash
"$ANDROID_HOME/emulator/emulator.exe" -avd Medium_Phone -no-snapshot-load &
adb wait-for-device shell 'while [[ -z $(getprop sys.boot_completed) ]]; do sleep 1; done'
```

**Manual-verification technique used throughout this plan (screenshot):**
```bash
adb shell screencap -p /sdcard/screen.png
adb pull /sdcard/screen.png ./screen.png
```
Then use your Read tool on `./screen.png` to view it before reporting.

**Manual-verification technique used for interactive flows (Task 6 onward) — tap by finding text:**
```bash
adb shell uiautomator dump /sdcard/window_dump.xml
adb pull /sdcard/window_dump.xml ./window_dump.xml
```
Open `window_dump.xml`, find the node whose `text="..."` matches the label you want to tap, read its `bounds="[x1,y1][x2,y2]"` attribute, compute the center `((x1+x2)/2, (y1+y2)/2)`, then:
```bash
adb shell input tap <centerX> <centerY>
```
For typing into a text field: tap the field first, then `adb shell input text "yourword"` (use a single word or replace spaces with `%s` — avoid punctuation that the shell would need to escape).

---

### Task 1: Android app module scaffold

**Files:**
- Modify: `settings.gradle.kts`
- Modify: `build.gradle.kts`
- Modify: `gradle/libs.versions.toml`
- Create: `androidApp/build.gradle.kts`
- Create: `androidApp/src/main/AndroidManifest.xml`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`

**Interfaces:**
- Consumes: `:shared` module (Plan 1, already on `master`).
- Produces: a runnable `:androidApp` module with `com.clavisquiz.android.MainActivity`. Populates `gradle/libs.versions.toml` with every catalog entry (AGP, Compose Multiplatform, Kotlin Android/Compose-compiler plugins, `activity-compose`, `lifecycle-viewmodel-compose`, `navigation-compose`, `sqldelight-android-driver`, AndroidX test libs) that Tasks 2-8 will reference by alias, so later tasks only add dependency *usages*, not catalog *entries*.

- [ ] **Step 1: Replace `gradle/libs.versions.toml` with the full catalog for this plan**

```toml
[versions]
kotlin = "2.1.0"
kotlinx-serialization = "1.7.3"
sqldelight = "2.0.2"
agp = "8.7.2"
composeMultiplatform = "1.7.3"
activityCompose = "1.9.3"
lifecycleViewmodelCompose = "2.8.7"
navigationCompose = "2.8.4"
androidxTestExtJunit = "1.2.1"
androidxTestRunner = "1.6.2"
androidxTestCore = "1.6.1"

[libraries]
kotlinx-serialization-json = { module = "org.jetbrains.kotlinx:kotlinx-serialization-json", version.ref = "kotlinx-serialization" }
sqldelight-runtime = { module = "app.cash.sqldelight:runtime", version.ref = "sqldelight" }
sqldelight-jdbc-driver = { module = "app.cash.sqldelight:sqlite-driver", version.ref = "sqldelight" }
sqldelight-android-driver = { module = "app.cash.sqldelight:android-driver", version.ref = "sqldelight" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
androidx-lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycleViewmodelCompose" }
androidx-navigation-compose = { module = "androidx.navigation:navigation-compose", version.ref = "navigationCompose" }
androidx-test-ext-junit = { module = "androidx.test.ext:junit", version.ref = "androidxTestExtJunit" }
androidx-test-runner = { module = "androidx.test:runner", version.ref = "androidxTestRunner" }
androidx-test-core = { module = "androidx.test:core", version.ref = "androidxTestCore" }

[plugins]
kotlin-multiplatform = { id = "org.jetbrains.kotlin.multiplatform", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
sqldelight = { id = "app.cash.sqldelight", version.ref = "sqldelight" }
android-application = { id = "com.android.application", version.ref = "agp" }
android-library = { id = "com.android.library", version.ref = "agp" }
compose-multiplatform = { id = "org.jetbrains.compose", version.ref = "composeMultiplatform" }
compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
```

- [ ] **Step 2: Add `:androidApp` to `settings.gradle.kts`**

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
```

- [ ] **Step 3: Register the new plugins in the root `build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
}
```

- [ ] **Step 4: Create `androidApp/build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.clavisquiz.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.clavisquiz.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(libs.androidx.activity.compose)
}
```

- [ ] **Step 5: Create `androidApp/src/main/AndroidManifest.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application
        android:allowBackup="true"
        android:icon="@android:drawable/sym_def_app_icon"
        android:label="ClavisQuiz"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

- [ ] **Step 6: Create `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`**

```kotlin
package com.clavisquiz.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Text("ClavisQuiz")
                }
            }
        }
    }
}
```

- [ ] **Step 7: Build, install, and verify on the emulator**

```bash
export JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot"
export ANDROID_HOME="C:\Users\serge\AppData\Local\Android\Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
adb devices   # confirm a device is listed; if not, boot Medium_Phone as described in Global Constraints
./gradlew.bat :androidApp:installDebug
adb shell am start -n com.clavisquiz.android/.MainActivity
sleep 3
adb shell screencap -p /sdcard/screen.png
adb pull /sdcard/screen.png ./screen.png
```

Read `./screen.png`. Expected: a plain white screen with the text "ClavisQuiz" visible.

- [ ] **Step 8: Commit**

```bash
git add settings.gradle.kts build.gradle.kts gradle/libs.versions.toml androidApp
git commit -m "chore: scaffold Android app module"
```

---

### Task 2: Android target for `:shared` + AndroidSqliteDriver

**Files:**
- Modify: `shared/build.gradle.kts`
- Modify: `shared/src/commonMain/kotlin/com/clavisquiz/data/DatabaseDriverFactory.kt` (no change to content — confirm it still has no constructor; listed here because this task adds its Android sibling)
- Create: `shared/src/androidMain/kotlin/com/clavisquiz/data/DatabaseDriverFactory.kt`
- Test: `shared/src/androidInstrumentedTest/kotlin/com/clavisquiz/data/DatabaseDriverFactoryAndroidTest.kt`

**Interfaces:**
- Consumes: `expect class DatabaseDriverFactory { fun createDriver(): SqlDriver }` (commonMain, unchanged) and `HistoryRepository` (Plan 1).
- Produces: `actual class DatabaseDriverFactory(context: Context, databaseName: String)` on the Android target, matching the JVM actual's pattern of "its own constructor shape, no `actual constructor` keyword" established in Plan 1.

**Note on instrumented tests:** this is the first Android instrumented test in the project. `androidInstrumentedTest` is the Kotlin Multiplatform Android-target source set name (different from a plain `com.android.*` module's `androidTest`). The Gradle task is normally `:shared:connectedDebugAndroidTest` or `:shared:connectedAndroidTest`. If neither exact name works, run `./gradlew.bat :shared:tasks --all` and search the output for a task containing `connected` — this is expected first-time friction, similar to the SQLDelight generated-name friction handled in Plan 1.

- [ ] **Step 1: Add the Android target and driver dependency — modify `shared/build.gradle.kts`**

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
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        val androidInstrumentedTest by getting {
            dependencies {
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

- [ ] **Step 2: Write the failing instrumented test — `shared/src/androidInstrumentedTest/kotlin/com/clavisquiz/data/DatabaseDriverFactoryAndroidTest.kt`**

```kotlin
package com.clavisquiz.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class DatabaseDriverFactoryAndroidTest {
    @Test
    fun recordsAndReadsBackASessionOnARealDevice() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("clavisquiz_test.db")

        val repository = HistoryRepository(DatabaseDriverFactory(context, "clavisquiz_test.db"))
        val sessionId = repository.recordSession(
            SessionResult(
                completedAt = 1_700_000_000_000,
                totalQuestions = 10,
                correctCount = 7,
                missed = listOf(
                    MissedAnswer("q1", "question text", "wrong", "right"),
                ),
            )
        )

        val history = repository.getSessionHistory()
        assertEquals(1, history.size)
        assertEquals(7, history[0].correctCount)

        val missed = repository.getMissedQuestions(sessionId)
        assertEquals(1, missed.size)
        assertEquals("q1", missed[0].questionId)

        context.deleteDatabase("clavisquiz_test.db")
    }
}
```

- [ ] **Step 3: Run the test to verify it fails**

```bash
export JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot"
export ANDROID_HOME="C:\Users\serge\AppData\Local\Android\Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
adb devices   # confirm a device is listed
./gradlew.bat :shared:connectedDebugAndroidTest
```
Expected: FAILS to compile — `DatabaseDriverFactory(context, "...")` has no matching `actual` yet.

- [ ] **Step 4: Implement — `shared/src/androidMain/kotlin/com/clavisquiz/data/DatabaseDriverFactory.kt`**

```kotlin
package com.clavisquiz.data

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.clavisquiz.db.ClavisQuizDatabase

actual class DatabaseDriverFactory(
    private val context: Context,
    private val databaseName: String,
) {
    actual fun createDriver(): SqlDriver =
        AndroidSqliteDriver(ClavisQuizDatabase.Schema, context, databaseName)
}
```

- [ ] **Step 5: Run the test to verify it passes**

```bash
./gradlew.bat :shared:connectedDebugAndroidTest
```
Expected: BUILD SUCCESSFUL, 1 test passed. If the task name doesn't exist, run `./gradlew.bat :shared:tasks --all` and find the correct `connected*AndroidTest` task name, then use that.

- [ ] **Step 6: Run the full JVM suite too, to confirm nothing on the JVM target regressed**

```bash
./gradlew.bat :shared:jvmTest
```
Expected: BUILD SUCCESSFUL, 26 tests passed (same as Plan 1's final count).

- [ ] **Step 7: Commit**

```bash
git add shared/build.gradle.kts shared/src/androidMain shared/src/androidInstrumentedTest
git commit -m "feat: add Android target and AndroidSqliteDriver to shared module"
```

---

### Task 3: Calm-minimal theme (light + dark)

**Files:**
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/theme/Color.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/theme/Type.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/theme/Theme.kt`
- Modify: `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`

**Interfaces:**
- Produces: `com.clavisquiz.android.theme.ClavisQuizTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)`. Later tasks wrap all screen content in this instead of a bare `MaterialTheme`.

- [ ] **Step 1: Create `androidApp/src/main/kotlin/com/clavisquiz/android/theme/Color.kt`**

```kotlin
package com.clavisquiz.android.theme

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

- [ ] **Step 2: Create `androidApp/src/main/kotlin/com/clavisquiz/android/theme/Type.kt`**

```kotlin
package com.clavisquiz.android.theme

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

- [ ] **Step 3: Create `androidApp/src/main/kotlin/com/clavisquiz/android/theme/Theme.kt`**

```kotlin
package com.clavisquiz.android.theme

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

- [ ] **Step 4: Wrap `MainActivity`'s content in the new theme — modify `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`**

```kotlin
package com.clavisquiz.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import com.clavisquiz.android.theme.ClavisQuizTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ClavisQuizTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Text("ClavisQuiz")
                }
            }
        }
    }
}
```

- [ ] **Step 5: Build, install, and verify both light and dark render correctly**

```bash
export JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot"
export ANDROID_HOME="C:\Users\serge\AppData\Local\Android\Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
./gradlew.bat :androidApp:installDebug
adb shell cmd uimode night no
adb shell am start -n com.clavisquiz.android/.MainActivity
sleep 3
adb shell screencap -p /sdcard/screen_light.png
adb pull /sdcard/screen_light.png ./screen_light.png
adb shell cmd uimode night yes
sleep 1
adb shell screencap -p /sdcard/screen_dark.png
adb pull /sdcard/screen_dark.png ./screen_dark.png
adb shell cmd uimode night no
```

Read both `./screen_light.png` and `./screen_dark.png`. Expected: light shows a cream/off-white background; dark shows a dark warm-gray background (`#1B1D1A`) — not pure black or navy.

- [ ] **Step 6: Commit**

```bash
git add androidApp/src/main/kotlin/com/clavisquiz/android/theme androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt
git commit -m "feat: add calm-minimal light/dark theme"
```

---

### Task 4: Deck bundling and app-level loading

**Files:**
- Create: `androidApp/src/main/assets/deck.json`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ClavisQuizApplication.kt`
- Modify: `androidApp/src/main/AndroidManifest.xml`
- Modify: `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`

**Interfaces:**
- Consumes: `DeckParser.parse(jsonText: String): DeckParseResult`, `HistoryRepository`, `DatabaseDriverFactory` (Android actual from Task 2).
- Produces: `ClavisQuizApplication` exposing `val deck: List<Question>`, `val deckLoadError: String?`, `val historyRepository: HistoryRepository` — later tasks read these via `(application as ClavisQuizApplication)`.

- [ ] **Step 1: Create the bundled deck — `androidApp/src/main/assets/deck.json`**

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

- [ ] **Step 2: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ClavisQuizApplication.kt`**

```kotlin
package com.clavisquiz.android

import android.app.Application
import com.clavisquiz.data.DatabaseDriverFactory
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.deck.DeckParseResult
import com.clavisquiz.deck.DeckParser
import com.clavisquiz.model.Question

class ClavisQuizApplication : Application() {
    lateinit var historyRepository: HistoryRepository
        private set

    var deck: List<Question> = emptyList()
        private set

    var deckLoadError: String? = null
        private set

    override fun onCreate() {
        super.onCreate()

        val deckJson = assets.open("deck.json").bufferedReader().use { it.readText() }
        when (val result = DeckParser.parse(deckJson)) {
            is DeckParseResult.Success -> deck = result.questions
            is DeckParseResult.Failure -> deckLoadError = result.reason
        }

        historyRepository = HistoryRepository(DatabaseDriverFactory(this, "clavisquiz.db"))
    }
}
```

- [ ] **Step 3: Register the Application class — modify `androidApp/src/main/AndroidManifest.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application
        android:name=".ClavisQuizApplication"
        android:allowBackup="true"
        android:icon="@android:drawable/sym_def_app_icon"
        android:label="ClavisQuiz"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

- [ ] **Step 4: Surface the load result on screen (temporary — Task 5 replaces this with real navigation) — modify `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`**

```kotlin
package com.clavisquiz.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import com.clavisquiz.android.theme.ClavisQuizTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ClavisQuizApplication
        setContent {
            ClavisQuizTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val message = app.deckLoadError?.let { "Error: $it" }
                        ?: "Loaded ${app.deck.size} questions"
                    Text(message)
                }
            }
        }
    }
}
```

- [ ] **Step 5: Build, install, and verify the deck loaded**

```bash
export JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot"
export ANDROID_HOME="C:\Users\serge\AppData\Local\Android\Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
./gradlew.bat :androidApp:installDebug
adb shell am start -n com.clavisquiz.android/.MainActivity
sleep 3
adb shell screencap -p /sdcard/screen.png
adb pull /sdcard/screen.png ./screen.png
```

Read `./screen.png`. Expected: "Loaded 20 questions" (not an error message).

- [ ] **Step 6: Commit**

```bash
git add androidApp/src/main/assets androidApp/src/main/kotlin/com/clavisquiz/android/ClavisQuizApplication.kt androidApp/src/main/AndroidManifest.xml androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt
git commit -m "feat: bundle deck.json and load it at app startup"
```

---

### Task 5: Navigation scaffold, Home screen, Load Error screen

**Files:**
- Modify: `androidApp/build.gradle.kts`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/navigation/Routes.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/home/HomeViewModel.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/home/HomeScreen.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/loaderror/LoadErrorScreen.kt`
- Modify: `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`

**Interfaces:**
- Consumes: `ClavisQuizApplication.deck`, `.deckLoadError` (Task 4).
- Produces: `Routes` object with route constants + builder functions that Tasks 6-8 will add to; `HomeScreen(deckSize: Int, themePreference: ThemePreference, onToggleTheme: () -> Unit, onStart: (Int) -> Unit, onOpenHistory: () -> Unit)`; `LoadErrorScreen(reason: String)`; `ThemePreference` enum (`SYSTEM`, `LIGHT`, `DARK`) defined in this task's `MainActivity.kt` changes.

- [ ] **Step 1: Add navigation and ViewModel dependencies — modify `androidApp/build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.clavisquiz.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.clavisquiz.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
}
```

- [ ] **Step 2: Create `androidApp/src/main/kotlin/com/clavisquiz/android/navigation/Routes.kt`**

```kotlin
package com.clavisquiz.android.navigation

object Routes {
    const val HOME = "home"
    const val LOAD_ERROR = "loadError"
    const val HISTORY = "history"
    const val QUESTION = "question/{sessionLength}"
    const val RESULTS = "results/{sessionId}/{sessionLength}"
    const val HISTORY_DETAIL = "historyDetail/{sessionId}"

    fun question(sessionLength: Int) = "question/$sessionLength"
    fun results(sessionId: Long, sessionLength: Int) = "results/$sessionId/$sessionLength"
    fun historyDetail(sessionId: Long) = "historyDetail/$sessionId"
}
```

- [ ] **Step 3: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/home/HomeViewModel.kt`**

```kotlin
package com.clavisquiz.android.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

class HomeViewModel(deckSize: Int) : ViewModel() {
    val minSessionLength: Int = minOf(10, deckSize)
    val maxSessionLength: Int = deckSize

    var sessionLength by mutableIntStateOf(minSessionLength)
        private set

    fun setSessionLength(value: Int) {
        sessionLength = value.coerceIn(minSessionLength, maxSessionLength)
    }
}
```

- [ ] **Step 4: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/home/HomeScreen.kt`**

```kotlin
package com.clavisquiz.android.ui.home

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
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.clavisquiz.android.theme.ThemePreference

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
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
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

            Text(
                "Session length: ${viewModel.sessionLength}",
                style = MaterialTheme.typography.titleLarge,
            )
            Slider(
                value = viewModel.sessionLength.toFloat(),
                onValueChange = { viewModel.setSessionLength(it.toInt()) },
                valueRange = viewModel.minSessionLength.toFloat()..viewModel.maxSessionLength.toFloat(),
                steps = (viewModel.maxSessionLength - viewModel.minSessionLength - 1).coerceAtLeast(0),
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            )

            Button(
                onClick = { onStart(viewModel.sessionLength) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Start")
            }

            TextButton(
                onClick = onOpenHistory,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text("History")
            }
        }
    }
}
```

- [ ] **Step 5: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/loaderror/LoadErrorScreen.kt`**

```kotlin
package com.clavisquiz.android.ui.loaderror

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
            Text(
                reason,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
```

- [ ] **Step 6: Wire navigation and the theme toggle — replace `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`**

```kotlin
package com.clavisquiz.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.clavisquiz.android.navigation.Routes
import com.clavisquiz.android.theme.ClavisQuizTheme
import com.clavisquiz.android.theme.ThemePreference
import com.clavisquiz.android.ui.home.HomeScreen
import com.clavisquiz.android.ui.loaderror.LoadErrorScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ClavisQuizApplication

        setContent {
            var themePreference by rememberSaveable { mutableStateOf(ThemePreference.SYSTEM) }
            val darkTheme = when (themePreference) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }

            ClavisQuizTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val navController = rememberNavController()
                    val startDestination = if (app.deckLoadError != null) Routes.LOAD_ERROR else Routes.HOME

                    NavHost(navController = navController, startDestination = startDestination) {
                        composable(Routes.LOAD_ERROR) {
                            LoadErrorScreen(reason = app.deckLoadError.orEmpty())
                        }
                        composable(Routes.HOME) {
                            HomeScreen(
                                deckSize = app.deck.size,
                                themePreference = themePreference,
                                onToggleTheme = {
                                    themePreference = when (themePreference) {
                                        ThemePreference.SYSTEM -> ThemePreference.LIGHT
                                        ThemePreference.LIGHT -> ThemePreference.DARK
                                        ThemePreference.DARK -> ThemePreference.SYSTEM
                                    }
                                },
                                onStart = { sessionLength ->
                                    navController.navigate(Routes.question(sessionLength))
                                },
                                onOpenHistory = {
                                    navController.navigate(Routes.HISTORY)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 7: Add `ThemePreference` to the theme package — create `androidApp/src/main/kotlin/com/clavisquiz/android/theme/ThemePreference.kt`**

```kotlin
package com.clavisquiz.android.theme

enum class ThemePreference { SYSTEM, LIGHT, DARK }
```

- [ ] **Step 8: Build, install, and verify Home renders and the theme toggle cycles**

```bash
export JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot"
export ANDROID_HOME="C:\Users\serge\AppData\Local\Android\Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
./gradlew.bat :androidApp:installDebug
adb shell am start -n com.clavisquiz.android/.MainActivity
sleep 3
adb shell screencap -p /sdcard/screen.png
adb pull /sdcard/screen.png ./screen.png
```

Read `./screen.png`. Expected: "ClavisQuiz" title, "Study 20 terms", a "Theme: Auto" button top-right, a slider, a "Start" button, a "History" text button — all on the calm-minimal cream background. Tap the "Theme: Auto" button using the uiautomator-dump-and-tap technique from Global Constraints, then screenshot again and confirm the label changed to "Theme: Light".

- [ ] **Step 9: Commit**

```bash
git add androidApp/build.gradle.kts androidApp/src/main/kotlin/com/clavisquiz/android
git commit -m "feat: add navigation scaffold, Home screen, Load Error screen"
```

---

### Task 6: Question screen and quiz engine wiring

**Files:**
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/question/QuestionViewModel.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/question/QuestionScreen.kt`
- Modify: `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`

**Interfaces:**
- Consumes: `QuizSessionFactory.create`, `AnswerMatcher.isCorrect`, `HistoryRepository.recordSession`, `SessionResult`, `MissedAnswer` (Plan 1); `Routes.QUESTION`, `Routes.results` (Task 5).
- Produces: `QuestionScreen(deck: List<Question>, sessionLength: Int, historyRepository: HistoryRepository, onSessionComplete: (sessionId: Long) -> Unit)`. Later tasks (Results) consume the `sessionId` this passes forward.

- [ ] **Step 1: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/question/QuestionViewModel.kt`**

```kotlin
package com.clavisquiz.android.ui.question

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionResult
import com.clavisquiz.engine.AnswerMatcher
import com.clavisquiz.engine.QuizSessionFactory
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

    var completedSessionId by mutableStateOf<Long?>(null)
        private set

    val totalQuestions: Int = session.questions.size

    val currentQuestion: SessionQuestion
        get() = session.questions[currentIndex]

    fun submitMultipleChoice(selectedIndex: Int) {
        if (feedback != AnswerFeedback.None) return
        val question = currentQuestion
        val correctText = question.shuffledAnswers!![question.correctShuffledIndex!!]
        val wasCorrect = selectedIndex == question.correctShuffledIndex
        recordAnswer(wasCorrect, correctText, userAnswer = question.shuffledAnswers[selectedIndex])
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
            val sessionId = historyRepository.recordSession(
                SessionResult(
                    completedAt = System.currentTimeMillis(),
                    totalQuestions = totalQuestions,
                    correctCount = correctCount,
                    missed = missed,
                )
            )
            completedSessionId = sessionId
        }
    }
}
```

- [ ] **Step 2: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/question/QuestionScreen.kt`**

```kotlin
package com.clavisquiz.android.ui.question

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
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.model.Question
import com.clavisquiz.model.QuestionMode

@Composable
fun QuestionScreen(
    deck: List<Question>,
    sessionLength: Int,
    historyRepository: HistoryRepository,
    onSessionComplete: (sessionId: Long) -> Unit,
) {
    val viewModel: QuestionViewModel = viewModel(
        factory = viewModelFactory {
            initializer { QuestionViewModel(deck, sessionLength, historyRepository) }
        }
    )

    LaunchedEffect(viewModel.completedSessionId) {
        viewModel.completedSessionId?.let { onSessionComplete(it) }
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
                LazyColumn {
                    items(question.shuffledAnswers!!.size) { index ->
                        val answerText = question.shuffledAnswers[index]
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
                Button(
                    onClick = { viewModel.advance() },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    Text(if (viewModel.currentIndex < viewModel.totalQuestions - 1) "Next" else "Finish")
                }
            }
        }
    }
}
```

- [ ] **Step 3: Wire the Question route — modify `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`**

Add these imports alongside the existing ones:

```kotlin
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.clavisquiz.android.ui.question.QuestionScreen
```

Add this `composable` block inside the `NavHost { ... }`, after the `Routes.HOME` block:

```kotlin
                        composable(
                            route = Routes.QUESTION,
                            arguments = listOf(navArgument("sessionLength") { type = NavType.IntType }),
                        ) { backStackEntry ->
                            val sessionLength = backStackEntry.arguments?.getInt("sessionLength") ?: app.deck.size
                            QuestionScreen(
                                deck = app.deck,
                                sessionLength = sessionLength,
                                historyRepository = app.historyRepository,
                                onSessionComplete = { sessionId ->
                                    navController.navigate(Routes.results(sessionId, sessionLength)) {
                                        popUpTo(Routes.HOME)
                                    }
                                },
                            )
                        }
```

(There is no `Routes.RESULTS` destination yet — that's Task 7. Until then, navigating past the last question will attempt to navigate to an undefined route and the app will crash; that's expected and is exactly what Step 4 exercises before Task 7 adds the destination. If you want the app to survive a full manual test in this task alone, you may temporarily comment out the `onSessionComplete` navigation call and verify by watching `feedback`/`correctCount` state instead — but the plan's next task adds the missing route immediately, so leaving it as-is and expecting a crash past the last question is also acceptable for this task's own scope.)

- [ ] **Step 4: Build, install, and verify one question end-to-end**

```bash
export JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot"
export ANDROID_HOME="C:\Users\serge\AppData\Local\Android\Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
./gradlew.bat :androidApp:installDebug
adb shell am start -n com.clavisquiz.android/.MainActivity
sleep 3
```

Tap "Start" using the uiautomator-dump-and-tap technique from Global Constraints. Screenshot and confirm you're on a Question screen (progress text "Question 1 of N", a question, and either 4 answer cards or a text field). If it's multiple-choice, tap one of the answer cards; if manual-entry, tap the text field, `adb shell input text "test"`, then tap "Submit". Screenshot again and confirm feedback appears ("Correct!" or "Correct answer: ...") followed by a "Next"/"Finish" button.

- [ ] **Step 5: Commit**

```bash
git add androidApp/src/main/kotlin/com/clavisquiz/android/ui/question androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt
git commit -m "feat: add Question screen and quiz session wiring"
```

---

### Task 7: Results screen

**Files:**
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/results/ResultsViewModel.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/results/ResultsScreen.kt`
- Modify: `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`

**Interfaces:**
- Consumes: `HistoryRepository.getSessionHistory`, `.getMissedQuestions` (Plan 1); `Routes.RESULTS`, `Routes.question` (Task 5); the `sessionId`/`sessionLength` pair navigated to from Task 6's `onSessionComplete`.
- Produces: `ResultsScreen(sessionId: Long, historyRepository: HistoryRepository, onNewSession: () -> Unit, onHome: () -> Unit)`.

- [ ] **Step 1: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/results/ResultsViewModel.kt`**

```kotlin
package com.clavisquiz.android.ui.results

import androidx.lifecycle.ViewModel
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionHistoryEntry

class ResultsViewModel(
    sessionId: Long,
    historyRepository: HistoryRepository,
) : ViewModel() {
    val summary: SessionHistoryEntry? = historyRepository.getSessionHistory().find { it.id == sessionId }
    val missed: List<MissedAnswer> = historyRepository.getMissedQuestions(sessionId)
}
```

- [ ] **Step 2: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/results/ResultsScreen.kt`**

```kotlin
package com.clavisquiz.android.ui.results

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
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.clavisquiz.data.HistoryRepository

@Composable
fun ResultsScreen(
    sessionId: Long,
    historyRepository: HistoryRepository,
    onNewSession: () -> Unit,
    onHome: () -> Unit,
) {
    val viewModel: ResultsViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ResultsViewModel(sessionId, historyRepository) }
        }
    )
    val summary = viewModel.summary

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Text("Session complete", style = MaterialTheme.typography.headlineMedium)
            if (summary != null) {
                Text(
                    "${summary.correctCount}/${summary.totalQuestions}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
                )
            }

            if (viewModel.missed.isNotEmpty()) {
                Text("Missed", style = MaterialTheme.typography.titleLarge)
                LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                    items(viewModel.missed) { missed ->
                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(missed.questionText, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Your answer: ${missed.userAnswer}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                "Correct: ${missed.correctAnswer}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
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

- [ ] **Step 3: Wire the Results route — modify `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`**

Add this import:

```kotlin
import com.clavisquiz.android.ui.results.ResultsScreen
```

Add this `composable` block inside the `NavHost { ... }`, after the `Routes.QUESTION` block:

```kotlin
                        composable(
                            route = Routes.RESULTS,
                            arguments = listOf(
                                navArgument("sessionId") { type = NavType.LongType },
                                navArgument("sessionLength") { type = NavType.IntType },
                            ),
                        ) { backStackEntry ->
                            val sessionId = backStackEntry.arguments?.getLong("sessionId") ?: 0L
                            val sessionLength = backStackEntry.arguments?.getInt("sessionLength") ?: app.deck.size
                            ResultsScreen(
                                sessionId = sessionId,
                                historyRepository = app.historyRepository,
                                onNewSession = {
                                    navController.navigate(Routes.question(sessionLength)) {
                                        popUpTo(Routes.HOME)
                                    }
                                },
                                onHome = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.HOME) { inclusive = true }
                                    }
                                },
                            )
                        }
```

- [ ] **Step 4: Build, install, and verify a full session reaches Results**

```bash
export JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot"
export ANDROID_HOME="C:\Users\serge\AppData\Local\Android\Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
./gradlew.bat :androidApp:installDebug
adb shell am start -n com.clavisquiz.android/.MainActivity
sleep 3
```

Using the dump-and-tap technique, tap "Start", then repeatedly answer each question (tap an answer card, or type+submit for manual entry) and tap "Next"/"Finish" until the session ends. Screenshot after the last "Finish" tap and confirm you're on a "Session complete" screen showing a score like "N/N", with "New session" and "Home" buttons. Tap "Home" and confirm you land back on the Home screen (screenshot).

- [ ] **Step 5: Commit**

```bash
git add androidApp/src/main/kotlin/com/clavisquiz/android/ui/results androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt
git commit -m "feat: add Results screen"
```

---

### Task 8: History and Session Detail screens

**Files:**
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/history/HistoryViewModel.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/history/HistoryScreen.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/historydetail/HistoryDetailViewModel.kt`
- Create: `androidApp/src/main/kotlin/com/clavisquiz/android/ui/historydetail/HistoryDetailScreen.kt`
- Modify: `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`

**Interfaces:**
- Consumes: `HistoryRepository.getSessionHistory`, `.getMissedQuestions` (Plan 1); `Routes.HISTORY`, `Routes.HISTORY_DETAIL`, `Routes.historyDetail` (Task 5).
- Produces: `HistoryScreen(historyRepository: HistoryRepository, onOpenSession: (Long) -> Unit)`; `HistoryDetailScreen(sessionId: Long, historyRepository: HistoryRepository, onBack: () -> Unit)`. This is the final task of the plan — after this, all six spec screens exist and are reachable.

- [ ] **Step 1: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/history/HistoryViewModel.kt`**

```kotlin
package com.clavisquiz.android.ui.history

import androidx.lifecycle.ViewModel
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.SessionHistoryEntry

class HistoryViewModel(historyRepository: HistoryRepository) : ViewModel() {
    val sessions: List<SessionHistoryEntry> = historyRepository.getSessionHistory()
}
```

- [ ] **Step 2: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/history/HistoryScreen.kt`**

```kotlin
package com.clavisquiz.android.ui.history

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
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.clavisquiz.data.HistoryRepository
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(
    historyRepository: HistoryRepository,
    onOpenSession: (sessionId: Long) -> Unit,
) {
    val viewModel: HistoryViewModel = viewModel(
        factory = viewModelFactory {
            initializer { HistoryViewModel(historyRepository) }
        }
    )

    Surface(modifier = Modifier.fillMaxSize()) {
        if (viewModel.sessions.isEmpty()) {
            Text(
                "No sessions yet",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                items(viewModel.sessions) { session ->
                    Card(
                        onClick = { onOpenSession(session.id) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    ) {
                        Text(
                            DateFormat.getDateTimeInstance().format(Date(session.completedAt)),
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
```

- [ ] **Step 3: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/historydetail/HistoryDetailViewModel.kt`**

```kotlin
package com.clavisquiz.android.ui.historydetail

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

- [ ] **Step 4: Create `androidApp/src/main/kotlin/com/clavisquiz/android/ui/historydetail/HistoryDetailScreen.kt`**

```kotlin
package com.clavisquiz.android.ui.historydetail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.clavisquiz.data.HistoryRepository
import java.text.DateFormat
import java.util.Date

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
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            if (summary != null) {
                Text(
                    DateFormat.getDateTimeInstance().format(Date(summary.completedAt)),
                    style = MaterialTheme.typography.bodyMedium,
                )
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
                            Text(
                                "Your answer: ${missed.userAnswer}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                "Correct: ${missed.correctAnswer}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            OutlinedButton(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) {
                Text("Back")
            }
        }
    }
}
```

- [ ] **Step 5: Wire the History and Session Detail routes — modify `androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt`**

Add these imports:

```kotlin
import com.clavisquiz.android.ui.history.HistoryScreen
import com.clavisquiz.android.ui.historydetail.HistoryDetailScreen
```

Add these two `composable` blocks inside the `NavHost { ... }`, after the `Routes.RESULTS` block:

```kotlin
                        composable(Routes.HISTORY) {
                            HistoryScreen(
                                historyRepository = app.historyRepository,
                                onOpenSession = { sessionId ->
                                    navController.navigate(Routes.historyDetail(sessionId))
                                },
                            )
                        }
                        composable(
                            route = Routes.HISTORY_DETAIL,
                            arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
                        ) { backStackEntry ->
                            val sessionId = backStackEntry.arguments?.getLong("sessionId") ?: 0L
                            HistoryDetailScreen(
                                sessionId = sessionId,
                                historyRepository = app.historyRepository,
                                onBack = { navController.popBackStack() },
                            )
                        }
```

- [ ] **Step 6: Build, install, and verify History and Session Detail**

```bash
export JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot"
export ANDROID_HOME="C:\Users\serge\AppData\Local\Android\Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
./gradlew.bat :androidApp:installDebug
adb shell am start -n com.clavisquiz.android/.MainActivity
sleep 3
```

From Home, tap "History" using the dump-and-tap technique. Screenshot and confirm a list of past sessions appears (there should be at least one, from Task 7's manual test), each showing a date and a score. Tap the first entry and screenshot again — confirm a detail screen with the same score and either "No missed questions" or a list of missed questions, plus a "Back" button. Tap "Back" and confirm you return to the History list.

- [ ] **Step 7: Commit**

```bash
git add androidApp/src/main/kotlin/com/clavisquiz/android/ui/history androidApp/src/main/kotlin/com/clavisquiz/android/ui/historydetail androidApp/src/main/kotlin/com/clavisquiz/android/MainActivity.kt
git commit -m "feat: add History and Session Detail screens"
```

---

## Plan Self-Review Notes

- **Spec coverage:** all six required screens (Home, Question, Results, History, Session Detail, Load Error) are built (Tasks 5-8); calm-minimal light/dark theme with a manual override (Task 3, toggle in Task 5); manual-entry vs multiple-choice rendering and answer checking delegate entirely to the `shared` module (Task 6); session history persistence goes through the real Android SQLite driver (Task 2); navigation matches the spec's flow (Home → Question loop → Results → New Session/Home; History reachable from Home, returns to Home). UI/UX Flow's screen list and navigation description are fully covered. iOS/Desktop UI, cross-device sync, and automated Compose UI tests are explicitly out of scope per the spec and Plan 1's "Out of Scope (v1)" section.
- **Placeholder scan:** no TBD/TODO markers. Every step has complete file content or a fully specified diff (exact import lines + exact block to insert, with the insertion point named). Task 6 Step 3's note about the app crashing past the last question until Task 7 adds the Results route is a deliberate, explained sequencing consequence, not a placeholder.
- **Type consistency:** `Routes` (Task 5) is defined once and its exact route-builder signatures (`question(Int)`, `results(Long, Int)`, `historyDetail(Long)`) are used unchanged in Tasks 6, 7, and 8. `ThemePreference` (Task 5) is referenced unchanged by `HomeScreen`. `HistoryRepository`, `SessionResult`, `MissedAnswer`, `SessionHistoryEntry`, `DatabaseDriverFactory` all match Plan 1's actual shipped signatures (re-verified by reading the merged source directly, not from memory of the original plan).
