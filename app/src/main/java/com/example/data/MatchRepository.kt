package com.example.data

import kotlinx.coroutines.flow.Flow

class MatchRepository(private val dao: MatchStateDao) {
    fun getMatchStateFlow(): Flow<MatchState?> = dao.getMatchStateFlow()
    
    suspend fun getMatchState(): MatchState? = dao.getMatchState()
    
    suspend fun updateMatchState(state: MatchState) {
        dao.updateMatchState(state)
    }
}
