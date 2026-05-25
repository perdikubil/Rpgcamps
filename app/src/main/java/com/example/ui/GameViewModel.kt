package com.example.ui

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.CharacterRepository
import com.example.data.CharacterStats
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import android.content.Context

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: CharacterRepository
    private val _uiState = MutableStateFlow(GameUIState())
    val uiState: StateFlow<GameUIState> = _uiState.asStateFlow()

    private val ttsHelper = TextToSpeechHelper(application)
    private val sharedPrefs = application.getSharedPreferences("camp_buddy_story_prefs", Context.MODE_PRIVATE)

    private var gameLoopJob: Job? = null
    private val fps = 60
    private val frameTimeMs = 1000L / fps
    private var lastTimeMs = 0L

    // Fixed decoration coordinates for 2.5D rendering
    val decorations = listOf(
        Decoration(DecorationType.FIREPLACE, Vector2(0f, 0f)), // Centered campfire
        Decoration(DecorationType.TENT, Vector2(-180f, -120f)),
        Decoration(DecorationType.CAMP_CHAIR, Vector2(-60f, -40f)),
        Decoration(DecorationType.CAMP_CHAIR, Vector2(70f, 40f)),
        Decoration(DecorationType.TREE, Vector2(-280f, -220f)),
        Decoration(DecorationType.TREE, Vector2(-340f, 50f)),
        Decoration(DecorationType.TREE, Vector2(250f, -240f)),
        Decoration(DecorationType.TREE, Vector2(300f, 180f)),
        Decoration(DecorationType.TREE, Vector2(-80f, 2900f)), // off limit tree
        Decoration(DecorationType.ROCK, Vector2(-150f, 120f)),
        Decoration(DecorationType.ROCK, Vector2(190f, -80f)),
        Decoration(DecorationType.GRASS_TUFT, Vector2(-120f, -60f)),
        Decoration(DecorationType.GRASS_TUFT, Vector2(100f, -120f)),
        Decoration(DecorationType.GRASS_TUFT, Vector2(-40f, 150f)),
        Decoration(DecorationType.GRASS_TUFT, Vector2(160f, 100f))
    )

    // Directional control state
    private var currentJoystickInput = Vector2(0f, 0f)

    // Cooldown trackers
    private var attackCooldownTicks = 0
    private var dodgeCooldownTicks = 0
    private var dodgeDurationTicks = 0
    private var campfireHealCooldownTicks = 0
    private var hurtCooldownTicks = 0

    init {
        val database = AppDatabase.getDatabase(application)
        repository = CharacterRepository(database.characterDao)

        // Load completed stories from Shared Preferences
        val completed = mutableSetOf<String>()
        BuddyType.values().forEach { buddy ->
            if (sharedPrefs.getBoolean("completed_story_${buddy.id}", false)) {
                completed.add(buddy.id)
            }
        }

        // Show welcome overlay if it hasn't been closed/dismissed yet
        val alreadyOpened = sharedPrefs.getBoolean("already_opened_app", false)

        _uiState.update { state ->
            state.copy(
                completedStories = completed,
                firstLaunchDialogDismissed = alreadyOpened
            )
        }
    }

    fun selectCharacter(buddy: BuddyType) {
        viewModelScope.launch {
            _uiState.update { it.copy(selectedBuddy = buddy) }
            
            // Fetch stats from Room, or initialize default stats if none exist
            repository.getCharacterStatsFlow(buddy.id).collect { savedStats ->
                val stats = savedStats ?: CharacterStats(
                    characterName = buddy.id,
                    level = 1,
                    exp = 0,
                    maxHp = 100 + buddy.baseDef * 10,
                    currentHp = 100 + buddy.baseDef * 10,
                    baseAtk = buddy.baseAtk,
                    baseDef = buddy.baseDef
                )
                
                if (savedStats == null) {
                    repository.saveCharacterStats(stats)
                }

                // Dynamic side story bonus calculation
                val isKeitaroCompleted = sharedPrefs.getBoolean("completed_story_Keitaro", false)
                val isHiroCompleted = sharedPrefs.getBoolean("completed_story_Hiro", false)
                val isYoichiCompleted = sharedPrefs.getBoolean("completed_story_Yoichi", false)
                val isNatsumiCompleted = sharedPrefs.getBoolean("completed_story_Natsumi", false)

                var hpBonus = 0
                var atkBonus = 0
                var defBonus = 0

                if (buddy == BuddyType.KEITARO && isKeitaroCompleted) {
                    atkBonus += 15
                    hpBonus += 30
                }
                if (buddy == BuddyType.HIRO && isHiroCompleted) {
                    atkBonus += 25
                }
                if (buddy == BuddyType.YOICHI && isYoichiCompleted) {
                    defBonus += 18
                    hpBonus += 20
                }
                if (buddy == BuddyType.NATSUMI && isNatsumiCompleted) {
                    atkBonus += 12
                }

                _uiState.update { state ->
                    state.copy(
                        databaseStats = stats,
                        level = stats.level,
                        exp = stats.exp,
                        nextLevelExp = stats.level * 100,
                        maxHp = stats.maxHp + hpBonus,
                        currentHp = stats.maxHp + hpBonus, // Full health on start
                        baseAtk = stats.baseAtk + atkBonus,
                        baseDef = stats.baseDef + defBonus,
                        allocatedAtk = stats.allocatedAtkPoints,
                        allocatedDef = stats.allocatedDefPoints,
                        statPoints = stats.statPointsAvailable,
                        completedStories = if (isKeitaroCompleted || isHiroCompleted || isYoichiCompleted || isNatsumiCompleted) {
                            val comps = mutableSetOf<String>()
                            if (isKeitaroCompleted) comps.add("Keitaro")
                            if (isHiroCompleted) comps.add("Hiro")
                            if (isYoichiCompleted) comps.add("Yoichi")
                            if (isNatsumiCompleted) comps.add("Natsumi")
                            comps
                        } else state.completedStories
                    )
                }
            }
        }
    }

    // High fidelity launch
    fun startGame() {
        val currentBuddy = uiState.value.selectedBuddy ?: return
        
        _uiState.update { state ->
            state.copy(
                gameActive = true,
                playerPos = Vector2(0f, 80f), // Spawn just below campfire
                playerActionState = PlayerState.IDLE,
                enemies = emptyList(),
                particles = emptyList(),
                currentWave = 1,
                killCount = 0,
                score = 0
            )
        }

        spawnWave(1)
        startEngine()
    }

    private fun startEngine() {
        gameLoopJob?.cancel()
        gameLoopJob = viewModelScope.launch {
            lastTimeMs = System.currentTimeMillis()
            while (uiState.value.gameActive) {
                val start = System.currentTimeMillis()
                tickFrame()
                val elapsed = System.currentTimeMillis() - start
                val delayTime = (frameTimeMs - elapsed).coerceAtLeast(1)
                delay(delayTime)
            }
        }
    }

    fun stopGame() {
        gameLoopJob?.cancel()
        _uiState.update { it.copy(gameActive = false) }
    }

    // Movement feed
    fun updateJoystickInput(input: Vector2) {
        currentJoystickInput = input
    }

    // Combat triggers
    fun triggerAttack() {
        val state = uiState.value
        if (!state.gameActive || state.playerActionState == PlayerState.DEFEATED || attackCooldownTicks > 0) return

        _uiState.update { it.copy(playerActionState = PlayerState.ATTACKING) }
        attackCooldownTicks = 20 // 0.33 seconds cooldown

        // Attack sweep calculation
        val range = 80f
        val facingLeft = state.playerFacingLeft
        val playerPos = state.playerPos

        val bonusCrit = if (state.selectedBuddy == BuddyType.KEITARO) 0.15f else 0.05f
        val calculatedAtkPower = state.baseAtk + (state.allocatedAtk * 3)

        val updatedEnemies = state.enemies.map { enemy ->
            val vectorToEnemy = enemy.position - playerPos
            val distance = vectorToEnemy.length()
            val correctHalf = if (facingLeft) vectorToEnemy.x < 15f else vectorToEnemy.x > -15f

            if (distance <= range && correctHalf) {
                // Determine CRIT!
                val isCrit = Random.nextFloat() < (0.15f + bonusCrit)
                val rawDamage = calculatedAtkPower + if (isCrit) Random.nextInt(10, 20) else Random.nextInt(2, 7)
                val damageDealt = (rawDamage - enemy.type.defense).coerceAtLeast(3)

                // Flash and push back enemy
                val pushDirection = vectorToEnemy.normalized() * 45f
                
                // Audio visual feedback: spawn sparkles & floating damage numbers
                spawnDamageText(enemy.position, "-$damageDealt HP", isCrit, Color(0xFFFFCC33))
                spawnSplatterParticles(enemy.position, enemy.type.color, count = 8)

                val nextHp = (enemy.currentHp - damageDealt).coerceAtLeast(0)
                enemy.copy(
                    currentHp = nextHp,
                    isHurt = true,
                    hurtCooldown = 0.2f,
                    targetPushback = pushDirection
                )
            } else {
                enemy
            }
        }

        // Apply visual screen shake on hit
        val hits = updatedEnemies.filterIndexed { index, enemy -> enemy.currentHp != state.enemies[index].currentHp }
        if (hits.isNotEmpty()) {
            val isBossHit = hits.any { it.type.isBoss }
            val shake = if (isBossHit) 12f else 6f
            _uiState.update { it.copy(screenShakeAmount = shake) }
        }

        _uiState.update { it.copy(enemies = updatedEnemies) }
    }

    fun triggerDodge() {
        val state = uiState.value
        if (!state.gameActive || state.playerActionState == PlayerState.DEFEATED || dodgeCooldownTicks > 0) return

        _uiState.update { it.copy(playerActionState = PlayerState.DASHING) }
        dodgeCooldownTicks = if (state.selectedBuddy == BuddyType.NATSUMI) 35 else 55 // Natsumi quick dodge
        dodgeDurationTicks = 12 // 0.20 seconds of dash speed and immunity

        // Spawn dash trails
        spawnSplatterParticles(state.playerPos, Color.White.copy(alpha = 0.5f), count = 6)
    }

    private fun tickFrame() {
        val state = uiState.value
        if (state.playerActionState == PlayerState.DEFEATED) return

        // 1. Tick Cooldowns
        if (attackCooldownTicks > 0) {
            attackCooldownTicks--
            if (attackCooldownTicks == 0 && _uiState.value.playerActionState == PlayerState.ATTACKING) {
                _uiState.update { it.copy(playerActionState = PlayerState.IDLE) }
            }
        }

        if (dodgeDurationTicks > 0) {
            dodgeDurationTicks--
            if (dodgeDurationTicks == 0 && _uiState.value.playerActionState == PlayerState.DASHING) {
                _uiState.update { it.copy(playerActionState = PlayerState.IDLE) }
            }
        }
        if (dodgeCooldownTicks > 0) dodgeCooldownTicks--
        if (campfireHealCooldownTicks > 0) campfireHealCooldownTicks--
        if (hurtCooldownTicks > 0) {
            hurtCooldownTicks--
            if (hurtCooldownTicks == 0 && _uiState.value.playerActionState == PlayerState.HURT) {
                _uiState.update { it.copy(playerActionState = PlayerState.IDLE) }
            }
        }

        // Dampen Screen Shake
        if (_uiState.value.screenShakeAmount > 0.5f) {
            _uiState.update { it.copy(screenShakeAmount = it.screenShakeAmount * 0.85f) }
        } else if (_uiState.value.screenShakeAmount > 0f) {
            _uiState.update { it.copy(screenShakeAmount = 0f) }
        }

        // 2. Player Movement
        var moveSpeed = state.selectedBuddy?.baseSpeed ?: 6f
        if (state.selectedBuddy == BuddyType.NATSUMI && state.completedStories.contains(BuddyType.NATSUMI.id)) {
            moveSpeed += 1.5f
        }
        if (state.playerActionState == PlayerState.DASHING) moveSpeed *= 2.5f

        val velocity = if (state.playerActionState == PlayerState.DASHING) {
            // Dash in facing direction or joystick direction
            val dir = if (currentJoystickInput.length() > 0.1f) currentJoystickInput.normalized() 
                      else if (state.playerFacingLeft) Vector2(-1f, 0f) else Vector2(1f, 0f)
            dir * moveSpeed
        } else {
            currentJoystickInput.normalized() * (currentJoystickInput.length() * moveSpeed)
        }

        var nextPlayerPos = state.playerPos + velocity
        // Contain player inside campsite fences / borders
        nextPlayerPos = Vector2(
            nextPlayerPos.x.coerceIn(-380f, 380f),
            nextPlayerPos.y.coerceIn(-350f, 350f)
        )

        // Set action state
        val nextActionState = when {
            state.playerActionState == PlayerState.HURT -> PlayerState.HURT
            state.playerActionState == PlayerState.ATTACKING -> PlayerState.ATTACKING
            state.playerActionState == PlayerState.DASHING -> PlayerState.DASHING
            velocity.length() > 0.1f -> PlayerState.WALKING
            else -> PlayerState.IDLE
        }

        val nextFacing = if (velocity.x < -0.1f) true else if (velocity.x > 0.1f) false else state.playerFacingLeft

        // 3. Campfire Healing Logic!
        val distToCampfire = nextPlayerPos.distance(Vector2(0f, 0f))
        val inCampfireHealZone = distToCampfire <= 85f
        if (inCampfireHealZone && campfireHealCooldownTicks <= 0 && state.currentHp < state.maxHp) {
            campfireHealCooldownTicks = 60 // Heal once a second
            val rawHeal = 4 + (state.level * 2)
            val healedHp = (state.currentHp + rawHeal).coerceAtMost(state.maxHp)
            _uiState.update { it.copy(currentHp = healedHp) }
            
            // Healing UI sparkles & nice green text
            spawnDamageText(nextPlayerPos - Vector2(0f, 30f), "+$rawHeal HP", false, Color(0xFF66BB6A))
            spawnSplatterParticles(Vector2(0f, 0f), Color(0xFF81C784), count = 5)
        }

        // Spawn ambient campfire embers
        if (Random.nextInt(5) == 0) {
            _uiState.update { s ->
                val embers = s.particles.toMutableList()
                embers.add(
                    Particle(
                        id = UUID.randomUUID().toString(),
                        position = Vector2(Random.nextFloat() * 20f - 10f, -20f),
                        velocity = Vector2(Random.nextFloat() * 1.5f - 0.75f, -Random.nextFloat() * 3f - 1.5f),
                        color = Color(0xFFFFB300).copy(alpha = 0.8f),
                        size = Random.nextFloat() * 5f + 3f,
                        maxLifetime = Random.nextFloat() * 0.8f + 0.4f
                    )
                )
                s.copy(particles = embers)
            }
        }

        // 4. Update Enemy Behaviors & Collisions
        val currentEnemies = state.enemies.toMutableList()
        val remainingEnemies = mutableListOf<Enemy>()
        var gainedExp = 0
        var bonusScore = 0
        var killsInFrame = 0

        for (enemy in currentEnemies) {
            if (enemy.currentHp <= 0) {
                // Enemy DEFEATED! Award EXP & High score
                gainedExp += enemy.type.expReward
                bonusScore += enemy.type.expReward * 10
                killsInFrame++

                // Death burst particles
                spawnSplatterParticles(enemy.position, enemy.type.color, count = 15)
                spawnDamageText(enemy.position, "+${enemy.type.expReward} EXP", false, Color(0xFF4FC3F7))
                continue
            }

            // Hurt recovery
            var nextIsHurt = enemy.isHurt
            var nextHurtCooldown = enemy.hurtCooldown
            var nextPushback = enemy.targetPushback
            if (enemy.isHurt) {
                nextHurtCooldown -= 1f / fps
                nextPushback *= 0.75f // Decelerate pushback
                if (nextHurtCooldown <= 0f) {
                    nextIsHurt = false
                    nextPushback = Vector2(0f, 0f)
                }
            }

            // Attack tracking - track player position
            val toPlayer = nextPlayerPos - enemy.position
            val distToPlayer = toPlayer.length()

            // AI movement
            var enemyVel = Vector2(0f, 0f)
            if (distToPlayer > 18f && !nextIsHurt) {
                enemyVel = toPlayer.normalized() * enemy.type.speed
            }

            // Apply pushback force + standard movement
            var nextEnemyPos = enemy.position + enemyVel + nextPushback

            // Keep enemies in bounds too
            nextEnemyPos = Vector2(
                nextEnemyPos.x.coerceIn(-480f, 480f),
                nextEnemyPos.y.coerceIn(-450f, 450f)
            )

            // Hit Player Logic
            if (distToPlayer < 24f && state.playerActionState != PlayerState.DEFEATED) {
                val isPlayerDashing = state.playerActionState == PlayerState.DASHING
                if (!isPlayerDashing && hurtCooldownTicks <= 0) {
                    // Player receives damage
                    val baseAtk = enemy.type.attack
                    val playerDefArmor = state.baseDef + (state.allocatedDef * 2)
                    val damageReceived = (baseAtk - playerDefArmor).coerceIn(1, 99)

                    val finalHp = (state.currentHp - damageReceived).coerceAtLeast(0)

                    _uiState.update { s ->
                        s.copy(
                            currentHp = finalHp,
                            playerActionState = if (finalHp <= 0) PlayerState.DEFEATED else PlayerState.HURT
                        )
                    }

                    hurtCooldownTicks = 25 // Hurt invulnerability
                    
                    // visual hit burst
                    spawnDamageText(nextPlayerPos, "-$damageReceived HP", true, Color(0xFFE53935))
                    spawnSplatterParticles(nextPlayerPos, Color.Red, count = 10)
                    _uiState.update { s -> s.copy(screenShakeAmount = 14f) }
                }
            }

            remainingEnemies.add(
                enemy.copy(
                    position = nextEnemyPos,
                    isHurt = nextIsHurt,
                    hurtCooldown = nextHurtCooldown,
                    targetPushback = nextPushback
                )
            )
        }

        // Apply Level Up evaluation
        if (gainedExp > 0) {
            var currExp = state.exp + gainedExp
            var currLevel = state.level
            var reqExp = currLevel * 100
            var leveledUp = false

            while (currExp >= reqExp) {
                currExp -= reqExp
                currLevel++
                reqExp = currLevel * 100
                leveledUp = true
            }

            if (leveledUp) {
                // LEVEL UP sequence
                val addedHpMultiplier = currLevel * 15
                val upgradedMaxHp = 100 + (state.selectedBuddy?.baseDef ?: 6) * 10 + addedHpMultiplier

                _uiState.update { s ->
                    s.copy(
                        level = currLevel,
                        exp = currExp,
                        nextLevelExp = reqExp,
                        maxHp = upgradedMaxHp,
                        currentHp = upgradedMaxHp, // Complete restore on Level Up!
                        statPoints = s.statPoints + 3, // 3 Allocatable Attribute Points!
                        screenShakeAmount = 25f
                    )
                }

                // Level up animations
                spawnDamageText(nextPlayerPos - Vector2(0f, 60f), "LEVEL UP!", true, Color(0xFFFFEB3B))
                spawnSplatterParticles(nextPlayerPos, Color(0xFFFFEB3B), count = 35)

                // Save stats progress database cleanly
                trySaveProgress()
            } else {
                _uiState.update { s ->
                    s.copy(
                        exp = currExp,
                        killCount = s.killCount + killsInFrame,
                        score = s.score + bonusScore
                    )
                }
            }
        } else {
            _uiState.update { s ->
                s.copy(
                    killCount = s.killCount + killsInFrame,
                    score = s.score + bonusScore
                )
            }
        }

        // 5. Update Particles
        val updatedParticles = state.particles.map { p ->
            val nextPos = p.position + p.velocity
            p.copy(
                position = nextPos,
                lifetime = p.lifetime + (1f / fps)
            )
        }.filter { it.lifetime < it.maxLifetime }

        // Update overall game view state
        _uiState.update { s ->
            s.copy(
                playerPos = nextPlayerPos,
                playerActionState = nextActionState,
                playerFacingLeft = nextFacing,
                enemies = remainingEnemies,
                particles = updatedParticles,
                isCampfireHealing = inCampfireHealZone
            )
        }

        // 6. Wave completed? Spawn next wave
        if (remainingEnemies.isEmpty() && state.gameActive) {
            val nextWaveNum = state.currentWave + 1
            _uiState.update { it.copy(currentWave = nextWaveNum) }
            spawnWave(nextWaveNum)
            
            // Save wave score
            trySaveProgress()
        }
    }

    private fun spawnWave(waveNumber: Int) {
        val count = 4 + (waveNumber * 2)
        val newEnemies = mutableListOf<Enemy>()

        // Select enemy pool based on current levels and boss thresholds
        val isBossWave = waveNumber % 5 == 0

        if (isBossWave) {
            // Boss spawn: Forest Guardian Bear!
            newEnemies.add(
                Enemy(
                    id = "boss-${System.currentTimeMillis()}",
                    type = EnemyType.GUARDIAN_BEAR,
                    position = Vector2(0f, -250f),
                    currentHp = EnemyType.GUARDIAN_BEAR.maxHp + (waveNumber * 25)
                )
            )
            spawnDamageText(Vector2(0f, -150f), "BOSS WAVE: GUARDIAN BEAR!", true, Color.Red)
        }

        val enemyAmount = if (isBossWave) count / 2 else count
        for (i in 0 until enemyAmount) {
            // Pick a random spawning angle outdoor limits
            val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
            val radius = 350f + Random.nextFloat() * 100f
            val spawnPos = Vector2(
                cos(angle) * radius,
                sin(angle) * radius
            )

            // Dynamic enemy selection logic
            val type = when {
                waveNumber == 1 -> EnemyType.SLIME
                waveNumber == 2 -> if (Random.nextBoolean()) EnemyType.SLIME else EnemyType.BADGER
                else -> {
                    val rolled = Random.nextInt(100)
                    when {
                        rolled < 30 -> EnemyType.SLIME
                        rolled < 75 -> EnemyType.BADGER
                        else -> EnemyType.BOAR
                    }
                }
            }

            newEnemies.add(
                Enemy(
                    id = "enemy-${waveNumber}-${i}-${System.currentTimeMillis()}-${Random.nextInt(1000)}",
                    type = type,
                    position = spawnPos,
                    currentHp = type.maxHp + (waveNumber * 8)
                )
            )
        }

        _uiState.update { it.copy(enemies = it.enemies + newEnemies) }
        spawnDamageText(Vector2(0f, 100f), "WAVE $waveNumber STARTED!", true, Color.White)
    }

    // Spend Stat Points inside UI Allocation Sheet
    fun allocateStat(type: String) {
        val state = uiState.value
        if (state.statPoints <= 0) return

        var nextAtk = state.allocatedAtk
        var nextDef = state.allocatedDef
        
        if (type == "ATK") {
            nextAtk++
        } else if (type == "DEF") {
            nextDef++
        }

        _uiState.update { s ->
            s.copy(
                allocatedAtk = nextAtk,
                allocatedDef = nextDef,
                statPoints = s.statPoints - 1
            )
        }

        // Instantly sync back up database persistence
        trySaveProgress()
    }

    private fun trySaveProgress() {
        val state = uiState.value
        val buddy = state.selectedBuddy ?: return
        viewModelScope.launch {
            val stats = CharacterStats(
                characterName = buddy.id,
                level = state.level,
                exp = state.exp,
                maxHp = state.maxHp,
                currentHp = state.currentHp,
                baseAtk = state.baseAtk,
                baseDef = state.baseDef,
                allocatedAtkPoints = state.allocatedAtk,
                allocatedDefPoints = state.allocatedDef,
                statPointsAvailable = state.statPoints,
                highWave = state.currentWave
            )
            repository.saveCharacterStats(stats)
        }
    }

    fun resetSavedStats() {
        viewModelScope.launch {
            repository.resetAllStats()
            // reload selected character
            val selected = uiState.value.selectedBuddy
            if (selected != null) {
                selectCharacter(selected)
            }
        }
    }

    // Dynamic clean particle generators
    private fun spawnDamageText(pos: Vector2, text: String, isCrit: Boolean, color: Color) {
        _uiState.update { s ->
            val parts = s.particles.toMutableList()
            parts.add(
                Particle(
                    id = UUID.randomUUID().toString(),
                    position = pos,
                    velocity = Vector2(Random.nextFloat() * 1.2f - 0.6f, -2.5f - Random.nextFloat() * 1.5f),
                    color = color,
                    size = if (isCrit) 24f else 16f,
                    maxLifetime = 1.2f,
                    text = text,
                    isText = true,
                    isCritical = isCrit
                )
            )
            s.copy(particles = parts)
        }
    }

    private fun spawnSplatterParticles(pos: Vector2, color: Color, count: Int) {
        _uiState.update { s ->
            val parts = s.particles.toMutableList()
            for (i in 0 until count) {
                val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
                val speed = Random.nextFloat() * 3f + 1.5f
                val vel = Vector2(
                    cos(angle) * speed,
                    sin(angle) * speed
                )
                parts.add(
                    Particle(
                        id = UUID.randomUUID().toString(),
                        position = pos,
                        velocity = vel,
                        color = color,
                        size = Random.nextFloat() * 6f + 3f,
                        maxLifetime = Random.nextFloat() * 0.6f + 0.3f
                    )
                )
            }
            s.copy(particles = parts)
        }
    }

    // Side story scene data structure
    data class StoryPage(
        val speaker: String,
        val text: String,
        val isLeftFacing: Boolean = false,
        val pitch: Float = 1.0f,
        val rate: Float = 1.0f
    )

    fun getStoryDialogue(buddy: BuddyType): List<StoryPage> {
        return when (buddy) {
            BuddyType.KEITARO -> listOf(
                StoryPage("Keitaro Nagame", "Halo teman! Senang sekali bisa berkumpul di dekat api unggun hangat ini. Aku ingin menceritakan kisah petualangan di balik kamera emas ini...", false, 1.25f, 1.0f),
                StoryPage("Keitaro Nagame", "Kamera emas ini adalah warisan berharga dari kakekku, pendiri awal perkemahan. Dia mengajarkan bahwa tugas scout sejati adalah menangkap senyuman tulus di dunia.", false, 1.25f, 1.0f),
                StoryPage("Keitaro Nagame", "Awalnya aku takut tersesat di hutan luas ini. Tapi saat melihat Hiro menyiapkan bento hangat, Yoichi menjaga malam, dan Natsumi melukis peta... aku merasa sangat berani!", false, 1.25f, 1.0f),
                StoryPage("Keitaro Nagame", "Kami tidak hanya dipersatukan oleh seragam pramuka hijau ini, tetapi oleh rasa saling menyayangi dan melindungi. Persahabatan adalah kompas sejati dalam kegelapan.", false, 1.20f, 1.0f),
                StoryPage("Keitaro Nagame", "Terima kasih banyak sudah mendengarkan ceritaku! Terimalah item langka 📷 'Kamera Emas Keitaro' berkekuatan penuh untuk meningkatkan petualanganmu berikutnya!", false, 1.30f, 1.0f)
            )
            BuddyType.HIRO -> listOf(
                StoryPage("Hiro Akiba", "Hei! Hei! Kamu pasti lapar ya? Kebetulan sekali, semangkuk sup hangat beraroma lezat buatanku siap disajikan! Cobalah sesendok!", false, 1.15f, 1.1f),
                StoryPage("Hiro Akiba", "Mungkin rasanya unik melihat koki squad membawa panci camp yang berat. Tapi hey, panci besi ini bisa memasak makanan bergizi sekaligus menggebuk monster hutan!", false, 1.15f, 1.1f),
                StoryPage("Hiro Akiba", "Dahulu sewaktu badai menerjang perkemahan, aku sangat ketakutan. Tapi Keitaro membantuku menyalakan api kayu, dan Yoichi melindungiku saat memotong wortel liar.", false, 1.10f, 1.05f),
                StoryPage("Hiro Akiba", "Natsumi menghias pondok sederhana ini dengan kelopak bunga pinus. Rahasia kelezatan masakan koki adalah kebersamaan! Kami selalu terhubung selamanya.", false, 1.15f, 1.1f),
                StoryPage("Hiro Akiba", "Ini dia, terimalah item langka 🍳 'Panci Abadi Hiro' legendaris! Gapai berlimpah energi serangan ATK yang berkobar tiada tanding!", false, 1.20f, 1.1f)
            )
            BuddyType.YOICHI -> listOf(
                StoryPage("Yoichi Yukimura", "Hm? Apa lihat-lihat? Pergi sana, aku sedang berjaga... Tapi... kalau kamu bersikeras duduk di sini, diamlah dan dengarkan baik-baik cerita perisai ini.", false, 0.75f, 0.85f),
                StoryPage("Yoichi Yukimura", "Kayu bakar raksasa ini bukan sekadar senjata berat biasa. Ini adalah janji perlindunganku. Aku bersumpah tidak akan membiarkan satu pun adik kelasku terluka.", false, 0.75f, 0.85f),
                StoryPage("Yoichi Yukimura", "Keitaro sering mengambil foto sembarangan tanpa sadar ada serigala, dan Hiro sering melamun membuat sup gurih. Jadi, akulah perisai garis depan yang menjaga agar mereka tetap hidup.", false, 0.75f, 0.85f),
                StoryPage("Yoichi Yukimura", "Natsumi diam-diam membawakan secangkir kopi jahe hangat untukku saat badai salju. Mereka berisik, tapi mereka adalah keluargaku yang wajib kupertahankan sampai mati.", false, 0.72f, 0.80f),
                StoryPage("Yoichi Yukimura", "Ambil item langka 🧭 'Kompas Emas Yoichi' dan dedikasi tamengku ini. Sekarang pertahananmu akan jauh lebih tangguh menghadapi musuh perkemahan!", false, 0.80f, 0.90f)
            )
            BuddyType.NATSUMI -> listOf(
                StoryPage("Natsumi Minami", "Ssst... coba rasakan desiran angin sepoi-sepoi yang bertiup romantis melewati danau ini. Aku sedang melukis tarian daun pinus di kanvasku, indah sekali...", false, 1.05f, 0.95f),
                StoryPage("Natsumi Minami", "Sapu bambuku serbaguna lho. Selain menjaga kebersihan perkemahan tercinta kita dari lumut, sapu ini sangat lincah untuk menyapu slime jahat yang merusak panorama alam!", false, 1.05f, 0.95f),
                StoryPage("Natsumi Minami", "Di sinilah aku menemukan warna kehidupan sejati. Senyum lebar Keitaro, aroma dapur Hiro, dan ketangguhan Yoichi di tengah badai malam... semuanya menyatu jadi lukisan murni di hatiku.", false, 1.05f, 0.95f),
                StoryPage("Natsumi Minami", "Kami semua saling melengkapi bagaikan paduan cat lukis di palet kayu. Bersama angan dan cinta hutan ini, kita mengukir sejarah pramuka tak terlupakan.", false, 1.10f, 0.95f),
                StoryPage("Natsumi Minami", "Terimalah item langka 🎨 'Kanvas Surgawi Natsumi'! Sapuan keajaiban seni ini akan mendongkrak kelajuan larimu dan mengasah daya ATK dalam sekejap!", false, 1.15f, 1.0f)
            )
        }
    }

    fun startSideStory(buddy: BuddyType) {
        _uiState.update { state ->
            state.copy(
                activeStoryBuddy = buddy,
                storyIndex = 0
            )
        }
        playStoryDialogueTts(buddy, 0)
    }

    fun nextSideStory() {
        val state = uiState.value
        val buddy = state.activeStoryBuddy ?: return
        val dialogueList = getStoryDialogue(buddy)
        val nextIndex = state.storyIndex + 1

        if (nextIndex >= dialogueList.size) {
            completeSideStory(buddy)
        } else {
            _uiState.update { it.copy(storyIndex = nextIndex) }
            playStoryDialogueTts(buddy, nextIndex)
        }
    }

    fun exitSideStory() {
        ttsHelper.stop()
        _uiState.update { it.copy(activeStoryBuddy = null, storyIndex = 0) }
    }

    private fun playStoryDialogueTts(buddy: BuddyType, index: Int) {
        val dialogues = getStoryDialogue(buddy)
        if (index in dialogues.indices) {
            val page = dialogues[index]
            ttsHelper.speak(page.text, pitch = page.pitch, speed = page.rate)
        }
    }

    private fun completeSideStory(buddy: BuddyType) {
        ttsHelper.stop()
        
        sharedPrefs.edit()
            .putBoolean("completed_story_${buddy.id}", true)
            .apply()

        val completed = uiState.value.completedStories.toMutableSet()
        completed.add(buddy.id)

        _uiState.update { state ->
            state.copy(
                completedStories = completed,
                activeStoryBuddy = null,
                storyIndex = 0
            )
        }

        // Re-calculate statistics for the current character
        selectCharacter(buddy)
    }

    fun dismissFirstLaunchDialog() {
        sharedPrefs.edit()
            .putBoolean("already_opened_app", true)
            .apply()
        _uiState.update { it.copy(firstLaunchDialogDismissed = true) }
    }

    override fun onCleared() {
        super.onCleared()
        gameLoopJob?.cancel()
        ttsHelper.shutdown()
    }
}
