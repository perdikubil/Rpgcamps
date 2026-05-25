package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "character_stats")
data class CharacterStats(
    @PrimaryKey val characterName: String, // e.g. "Keitaro", "Hiro", "Yoichi", "Natsumi"
    val level: Int = 1,
    val exp: Int = 0,
    val maxHp: Int = 100,
    val currentHp: Int = 100,
    val baseAtk: Int = 10,
    val baseDef: Int = 5,
    val allocatedAtkPoints: Int = 0,
    val allocatedDefPoints: Int = 0,
    val statPointsAvailable: Int = 0,
    val highWave: Int = 1,
    val campfireCookedMatches: Int = 0
)
