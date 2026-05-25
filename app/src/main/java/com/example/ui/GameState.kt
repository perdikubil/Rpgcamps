package com.example.ui

import androidx.compose.ui.graphics.Color
import com.example.data.CharacterStats

// 2D Vector representation for our 2.5D movement
data class Vector2(val x: Float, val y: Float) {
    operator fun plus(other: Vector2) = Vector2(x + other.x, y + other.y)
    operator fun minus(other: Vector2) = Vector2(x - other.x, y - other.y)
    operator fun times(factor: Float) = Vector2(x * factor, y * factor)
    fun length(): Float = kotlin.math.sqrt(x * x + y * y)
    fun normalized(): Vector2 {
        val len = length()
        return if (len > 0) Vector2(x / len, y / len) else Vector2(0f, 0f)
    }
    fun distance(other: Vector2): Float = (this - other).length()
}

// Character specifications (Camp Buddy styles)
enum class BuddyType(
    val id: String,
    val nickName: String,
    val description: String,
    val hairColor: Color,
    val weaponName: String,
    val baseAtk: Int,
    val baseDef: Int,
    val baseSpeed: Float,
    val specialty: String
) {
    KEITARO(
        id = "Keitaro",
        nickName = "Keitaro Nagame",
        description = "Friendly & cheerful leader of the scout squad. He handles a trusty carved scout stick with balanced attributes.",
        hairColor = Color(0xFF43A047), // Emerald Green
        weaponName = "Scout Carved Wand",
        baseAtk = 12,
        baseDef = 6,
        baseSpeed = 7f,
        specialty = "+10% Critical Hit Chance"
    ),
    HIRO(
        id = "Hiro",
        nickName = "Hiro Akiba",
        description = "Lively, outgoing, foodie squad chef. Wields a hot heavy cast iron frying pan for powerful single hits.",
        hairColor = Color(0xFFFF8A65), // Bright Peach/Orange
        weaponName = "Chef's Heavy Pan",
        baseAtk = 18,
        baseDef = 4,
        baseSpeed = 6f,
        specialty = "High Base Attack Power"
    ),
    YOICHI(
        id = "Yoichi",
        nickName = "Yoichi Yukimura",
        description = "Cool rebel who secretly cares for everyone. Swings a huge stout campfire log with maximum health and defense.",
        hairColor = Color(0xFF78909C), // Slate Grey / Silver
        weaponName = "Heavy Campfire Log",
        baseAtk = 10,
        baseDef = 12,
        baseSpeed = 5.2f,
        specialty = "Sturdier Block & Defense"
    ),
    NATSUMI(
        id = "Natsumi",
        nickName = "Natsumi Minami",
        description = "Creative and artistic soul. Wields a bamboo cleaning broom with swift sweeping strikes and fast evasion dash.",
        hairColor = Color(0xFF00ACC1), // Vibrant Cyan / Turquoise
        weaponName = "Bamboo Swift Broom",
        baseAtk = 11,
        baseDef = 5,
        baseSpeed = 8.5f,
        specialty = "Longer Dodge & Fast Speed"
    )
}

enum class PlayerState {
    IDLE, WALKING, ATTACKING, DASHING, HURT, DEFEATED
}

// Combat or Environmental interactive models
enum class EnemyType(
    val label: String,
    val maxHp: Int,
    val speed: Float,
    val attack: Int,
    val defense: Int,
    val expReward: Int,
    val color: Color,
    val size: Float,
    val isBoss: Boolean = false
) {
    SLIME("Forest Slime", 40, 2.5f, 6, 2, 25, Color(0xFF66BB6A), 24f),
    BOAR("Wild Boar", 90, 4.5f, 15, 5, 60, Color(0xFF8D6E63), 32f),
    BADGER("Grumpy Badger", 60, 5.5f, 10, 3, 50, Color(0xFF5C6BC0), 22f),
    GUARDIAN_BEAR("Forest Guardian Bear", 350, 2.8f, 32, 15, 300, Color(0xFF4E342E), 52f, true)
}

data class Enemy(
    val id: String,
    val type: EnemyType,
    var position: Vector2,
    var currentHp: Int,
    var stateTime: Float = 0f,
    var isHurt: Boolean = false,
    var hurtCooldown: Float = 0f,
    var targetPushback: Vector2 = Vector2(0f, 0f)
)

data class Particle(
    val id: String,
    val position: Vector2,
    val velocity: Vector2,
    val color: Color,
    val size: Float,
    val maxLifetime: Float,
    var lifetime: Float = 0f,
    val text: String = "", // Used for damage overlays & floating Level Ups
    val isText: Boolean = false,
    val isCritical: Boolean = false
)

data class Decoration(
    val type: DecorationType,
    val position: Vector2
)

enum class DecorationType {
    TREE, TENT, FIREPLACE, ROCK, GRASS_TUFT, CAMP_CHAIR
}

data class GameUIState(
    val selectedBuddy: BuddyType? = null,
    val databaseStats: CharacterStats? = null,
    val gameActive: Boolean = false,
    val level: Int = 1,
    val currentHp: Int = 100,
    val maxHp: Int = 100,
    val exp: Int = 0,
    val nextLevelExp: Int = 100,
    val baseAtk: Int = 10,
    val baseDef: Int = 5,
    val allocatedAtk: Int = 0,
    val allocatedDef: Int = 0,
    val statPoints: Int = 0,
    val playerPos: Vector2 = Vector2(0f, 0f),
    val playerFacingLeft: Boolean = false,
    val playerActionState: PlayerState = PlayerState.IDLE,
    val enemies: List<Enemy> = emptyList(),
    val particles: List<Particle> = emptyList(),
    val currentWave: Int = 1,
    val killCount: Int = 0,
    val score: Int = 0,
    val screenShakeAmount: Float = 0f,
    val isCampfireHealing: Boolean = false,
    val activeStoryBuddy: BuddyType? = null,
    val storyIndex: Int = 0,
    val completedStories: Set<String> = emptySet(),
    val firstLaunchDialogDismissed: Boolean = false
)
