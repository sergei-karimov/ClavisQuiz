package com.clavisquiz.android.ui.home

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
