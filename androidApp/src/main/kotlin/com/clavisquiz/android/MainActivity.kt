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
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.clavisquiz.android.navigation.Routes
import com.clavisquiz.android.theme.ClavisQuizTheme
import com.clavisquiz.android.theme.ThemePreference
import com.clavisquiz.android.ui.home.HomeScreen
import com.clavisquiz.android.ui.loaderror.LoadErrorScreen
import com.clavisquiz.android.ui.question.QuestionScreen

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
                    }
                }
            }
        }
    }
}
