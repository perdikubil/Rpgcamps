package com.example.data

import kotlinx.coroutines.flow.Flow

class CharacterRepository(private val characterDao: CharacterDao) {
    fun getCharacterStatsFlow(name: String): Flow<CharacterStats?> {
        return characterDao.getCharacterStatsFlow(name)
    }

    fun getAllCharacterStatsFlow(): Flow<List<CharacterStats>> {
        return characterDao.getAllCharacterStatsFlow()
    }

    suspend fun getCharacterStats(name: String): CharacterStats? {
        return characterDao.getCharacterStats(name)
    }

    suspend fun saveCharacterStats(stats: CharacterStats) {
        characterDao.saveCharacterStats(stats)
    }

    suspend fun resetAllStats() {
        characterDao.resetAllStats()
    }
}
