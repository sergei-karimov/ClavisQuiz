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
import androidx.lifecycle.viewmodel.viewModelFactory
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
