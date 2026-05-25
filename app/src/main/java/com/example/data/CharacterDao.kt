package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CharacterDao {
    @Query("SELECT * FROM character_stats WHERE characterName = :name")
    fun getCharacterStatsFlow(name: String): Flow<CharacterStats?>

    @Query("SELECT * FROM character_stats")
    fun getAllCharacterStatsFlow(): Flow<List<CharacterStats>>

    @Query("SELECT * FROM character_stats WHERE characterName = :name")
    suspend fun getCharacterStats(name: String): CharacterStats?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCharacterStats(stats: CharacterStats)

    @Query("DELETE FROM character_stats")
    suspend fun resetAllStats()
}
