package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "match_state")
data class MatchState(
    @PrimaryKey val id: Int = 1,
    val teamAName: String = "MY TEAM",
    val teamBName: String = "OPPONENT",
    val teamAScore: Int = 0,
    val teamBScore: Int = 0,
    val gameFinished: Boolean = false,
    val language: String = "en",
    val voiceRate: Float = 0.95f,
    val selectedVoiceName: String? = null,
    val hasCustomTenPointAudio: Boolean = false,
    val hasCustomWinnerAudio: Boolean = false,
    val malayalamSlangStyle: String = "standard",
    val remoteControlMode: String = "single_button",
    val useVolumeKeysForScoring: Boolean = true
)
