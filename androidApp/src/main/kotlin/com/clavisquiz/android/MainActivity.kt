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
