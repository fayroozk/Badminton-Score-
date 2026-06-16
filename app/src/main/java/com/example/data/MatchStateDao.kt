package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MatchStateDao {
    @Query("SELECT * FROM match_state WHERE id = 1 LIMIT 1")
    fun getMatchStateFlow(): Flow<MatchState?>

    @Query("SELECT * FROM match_state WHERE id = 1 LIMIT 1")
    suspend fun getMatchState(): MatchState?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun updateMatchState(matchState: MatchState)
}
