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
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.SessionResult
import com.clavisquiz.model.Question
import com.clavisquiz.model.QuestionMode

@Composable
fun QuestionScreen(
    deck: List<Question>,
    sessionLength: Int,
    historyRepository: HistoryRepository,
    onSessionComplete: (sessionId: Long, inMemoryFallback: SessionResult?) -> Unit,
) {
    val viewModel: QuestionViewModel = viewModel(
        factory = viewModelFactory {
            initializer { QuestionViewModel(deck, sessionLength, historyRepository) }
        }
    )

    LaunchedEffect(viewModel.completedSessionId) {
        viewModel.completedSessionId?.let { onSessionComplete(it, viewModel.inMemoryFallback) }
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
