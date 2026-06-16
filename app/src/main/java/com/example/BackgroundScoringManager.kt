package com.example

import kotlinx.coroutines.flow.MutableStateFlow

object BackgroundScoringManager {
    // Shared state tracking whether MainActivity is currently visible/active in foreground
    val isActivityVisible = MutableStateFlow(false)
}
