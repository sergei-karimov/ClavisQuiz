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
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.SessionResult

@Composable
fun ResultsScreen(
    sessionId: Long,
    historyRepository: HistoryRepository,
    onNewSession: () -> Unit,
    onHome: () -> Unit,
    inMemoryResult: SessionResult? = null,
) {
    val viewModel: ResultsViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ResultsViewModel(sessionId, historyRepository, inMemoryResult) }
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
