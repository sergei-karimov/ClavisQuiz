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
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
