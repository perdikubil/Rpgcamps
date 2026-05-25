package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalAnimationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CampBuddyRPGScreen(
    viewModel: GameViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    var showStatAllocationSheet by remember { mutableStateOf(false) }

    // Edge to edge container with custom forest-theme color schemes
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFE8F5E9)) // Light minty forest background
    ) {
        if (!state.gameActive) {
            // Character selection/Lobby menu
            CharacterSelectionUi(
                state = state,
                onSelectBuddy = { viewModel.selectCharacter(it) },
                onStartGame = { viewModel.startGame() },
                onResetStats = { viewModel.resetSavedStats() },
                onReadSideStory = { viewModel.startSideStory(it) }
            )
        } else {
            // Dynamic Game Arena Viewport
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val viewWidth = maxWidth
                val viewHeight = maxHeight

                // Screen shake offset calculation
                val screenShake = state.screenShakeAmount
                val shakeOffset = if (screenShake > 0.1f) {
                    Offset(
                        (kotlin.random.Random.nextFloat() * 2f - 1f) * screenShake,
                        (kotlin.random.Random.nextFloat() * 2f - 1f) * screenShake
                    )
                } else {
                    Offset(0f, 0f)
                }

                // Primary Game canvas (renders 2.5D world, player, camp, badgers, slimes)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset(x = shakeOffset.x.dp, y = shakeOffset.y.dp)
                ) {
                    GameCanvas(
                        state = state,
                        viewWidth = viewWidth,
                        viewHeight = viewHeight,
                        decorations = viewModel.decorations
                    )

                    // On-screen HUD elements details, stats
                    HudOverlay(
                        state = state,
                        onOpenStats = { showStatAllocationSheet = true }
                    )

                    // Directional controls Overlay
                    ControlsOverlay(
                        onJoystickInput = { viewModel.updateJoystickInput(it) },
                        onAttack = { viewModel.triggerAttack() },
                        onDodge = { viewModel.triggerDodge() }
                    )

                    // Boss Alert Overlay
                    BossAlertBanner(state = state)

                    // Game Over or Defeat panel
                    if (state.playerActionState == PlayerState.DEFEATED) {
                        DefeatedOverlay(
                            state = state,
                            onRetry = { viewModel.startGame() },
                            onReturnToMenu = { viewModel.stopGame() }
                        )
                    }
                }
            }
        }

        // Stats allocation drawer/modal
        if (showStatAllocationSheet && state.gameActive) {
            StatAllocationModal(
                state = state,
                onAllocateAtk = { viewModel.allocateStat("ATK") },
                onAllocateDef = { viewModel.allocateStat("DEF") },
                onDismiss = { showStatAllocationSheet = false }
            )
        }

        // Welcome Popup Dialogue on first run
        if (!state.firstLaunchDialogDismissed) {
            AlertDialog(
                onDismissRequest = { /* force action click dismiss */ },
                confirmButton = {
                    Button(
                        onClick = { viewModel.dismissFirstLaunchDialog() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("MULAI PERMAINAN 🏕️", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                title = {
                    Text(
                        text = "🏕️ SELAMAT DATANG! 🏕️",
                        fontWeight = FontWeight.Black,
                        color = Color(0xFFE65100),
                        fontSize = 18.sp
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "Halo Scout! Siapkan tendamu dan masuki petualangan seru bersama karakter chibi favoritmu.",
                            fontSize = 14.sp,
                            color = Color(0xFF424242),
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFFFF8E1), RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFFFFD54F), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Game ini dibuat oleh Perdi Dev sebagai wujud karya sepenuh hati! ✨\nSelamat bersenang-senang!",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE65100),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                },
                containerColor = Color.White,
                shape = RoundedCornerShape(24.dp)
            )
        }

        // Animated Dialogue Visual Novel Side Story overlay
        if (state.activeStoryBuddy != null) {
            val buddy = state.activeStoryBuddy!!
            val storyPages = viewModel.getStoryDialogue(buddy)
            val currentPage = storyPages.getOrNull(state.storyIndex) ?: storyPages[0]

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = when (buddy) {
                                BuddyType.KEITARO -> listOf(Color(0xFFE8F5E9), Color(0xFFC8E6C9), Color(0xFF81C784))
                                BuddyType.HIRO -> listOf(Color(0xFFFFF3E0), Color(0xFFFFE0B2), Color(0xFFFFB74D))
                                BuddyType.YOICHI -> listOf(Color(0xFFECEFF1), Color(0xFFCFD8DC), Color(0xFF90A4AE))
                                BuddyType.NATSUMI -> listOf(Color(0xFFE0F7FA), Color(0xFFB2EBF2), Color(0xFF4DD0E1))
                            }
                        )
                    )
            ) {
                // Background artistic circles
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(color = Color(0x22FFFFFF), radius = 300f, center = Offset(size.width * 0.2f, size.height * 0.3f))
                    drawCircle(color = Color(0x11FFB300), radius = 200f, center = Offset(size.width * 0.8f, size.height * 0.7f))
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Title Header Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xCCFFFFFF)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .border(1.dp, Color(0xFFFFB74D), RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = when (buddy) {
                                BuddyType.KEITARO -> "📖 KEITARO: JEJAK LENSA MEMORI"
                                BuddyType.HIRO -> "📖 HIRO: RESEP PERSAHABATAN"
                                BuddyType.YOICHI -> "📖 YOICHI: PELINDUNG SUNYI"
                                BuddyType.NATSUMI -> "📖 NATSUMI: LUKISAN ANGIN"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFE65100),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }

                    // Portrait box displaying massive chibi
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(240.dp)
                                .background(Color.White.copy(alpha = 0.5f), CircleShape)
                                .padding(16.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawChibiCharacter(
                                    type = buddy,
                                    state = PlayerState.IDLE,
                                    facingLeft = false,
                                    animationFrame = (state.storyIndex * 20f),
                                    scale = 2.4f,
                                    isHurt = false
                                )
                            }
                        }
                    }

                    // Bottom Visual Novel dialog card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(24.dp),
                        elevation = CardDefaults.cardElevation(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .border(2.5.dp, buddy.hairColor, RoundedCornerShape(24.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp)
                        ) {
                            // Speaker wooden tags
                            Box(
                                modifier = Modifier
                                    .background(buddy.hairColor, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = currentPage.speaker,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Subtitle text dialogue
                            Text(
                                text = currentPage.text,
                                color = Color(0xFF334155),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 21.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 66.dp)
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // Progress indicator & Action Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "HALAMAN ${state.storyIndex + 1} / ${storyPages.size}",
                                    color = Color(0xFF757575),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel.exitSideStory() },
                                        border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text("BATAL", color = Color(0xFF64748B), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                                    }

                                    Button(
                                        onClick = { viewModel.nextSideStory() },
                                        colors = ButtonDefaults.buttonColors(containerColor = buddy.hairColor),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = if (state.storyIndex >= storyPages.size - 1) "KLAIM HADIAH 🎁" else "LANJUT ▶",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 11.sp,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CharacterSelectionUi(
    state: GameUIState,
    onSelectBuddy: (BuddyType) -> Unit,
    onStartGame: () -> Unit,
    onResetStats: () -> Unit,
    onReadSideStory: (BuddyType) -> Unit
) {
    var showConfirmReset by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFE8F5E9), // Light Mint Green
                        Color(0xFFC8E6C9)  // Soft Emerald Green
                    )
                )
            )
    ) {
        // Decorative background particles/tree shapes in CSS/Canvas aesthetics
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Draw stylized ambient camp trees with light soft green tones
            drawCircle(color = Color(0x33A5D6A7), radius = 300f, center = Offset(100f, 200f))
            drawCircle(color = Color(0x2281C784), radius = 450f, center = Offset(600f, 900f))
            drawCircle(color = Color(0x33A5D6A7), radius = 200f, center = Offset(800f, 300f))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Text(
                    text = "🏕️ CAMP BUDDY 🏕️",
                    style = MaterialTheme.typography.displaySmall.copy(
                        color = Color(0xFFE65100), // Vibrant Dark Orange
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        fontFamily = FontFamily.Serif
                    ),
                    modifier = Modifier.testTag("app_title")
                )
                Text(
                    text = "CHIBI PROGRESSIVE RPG",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = Color(0xFF2E7D32), // Vibrant Green
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                        textAlign = TextAlign.Center
                    ),
                    modifier = Modifier.padding(top = 4.dp)
                )
                
                Spacer(modifier = Modifier.height(10.dp))
                // Beautiful heartfelt Dev Perdi ribbon banner
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFFFFF9C4), Color(0xFFFFECB3))
                            ),
                            RoundedCornerShape(12.dp)
                        )
                        .border(1.5.dp, Color(0xFFFFB74D), RoundedCornerShape(12.dp))
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Filled.Favorite,
                            contentDescription = "Created by Perdi",
                            tint = Color(0xFFD32F2F),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Game ini dibuat sepenuh hati oleh dev kita Perdi",
                            color = Color(0xFFE65100),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // 2. Swiper selection row
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Select Your Scout Chibi Team:",
                    color = Color(0xFF1B5E20), // Deep Forest Green for high readability
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(BuddyType.values()) { buddy ->
                        val isSelected = state.selectedBuddy == buddy
                        val outlineColor = if (isSelected) Color(0xFFFF9800) else Color(0xFFC8E6C9)
                        val elevation = if (isSelected) 8.dp else 2.dp
                        val scaleY = if (isSelected) 1.05f else 0.95f

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) Color.White else Color(0xBBFFFFFF)
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = elevation),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .width(230.dp)
                                .height(310.dp)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = outlineColor,
                                    shape = RoundedCornerShape(24.dp)
                                )
                                .clickable { onSelectBuddy(buddy) }
                                .testTag("char_card_${buddy.id.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Mini chibi drawing inside character select
                                Box(
                                    modifier = Modifier
                                        .size(110.dp)
                                        .background(Color(0xFFE8F5E9), CircleShape) // Fresh green background circle
                                        .padding(8.dp)
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawChibiCharacter(
                                            type = buddy,
                                            state = PlayerState.IDLE,
                                            facingLeft = false,
                                            animationFrame = 0f,
                                            scale = 1.3f,
                                            isHurt = false
                                        )
                                    }
                                }

                                Text(
                                    text = buddy.nickName,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        color = if (isSelected) Color(0xFFE65100) else Color(0xFF212121),
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                )

                                Text(
                                    text = buddy.description,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color(0xFF555555),
                                        textAlign = TextAlign.Center,
                                        lineHeight = 15.sp
                                    ),
                                    maxLines = 3,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )

                                Badge(
                                    containerColor = Color(0xFFE8F5E9),
                                    contentColor = Color(0xFF2E7D32),
                                    modifier = Modifier.padding(bottom = 2.dp)
                                ) {
                                    Text(
                                        text = "SP: ${buddy.specialty}",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Stats and Launch button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (state.selectedBuddy != null && state.databaseStats != null) {
                    val savedStats = state.databaseStats
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xCCFFFFFF)), // Glassmorphic white backing
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .border(1.dp, Color(0xFFC8E6C9), RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("LEVEL", fontSize = 11.sp, color = Color(0xFF555555), fontWeight = FontWeight.Bold)
                                Text("${savedStats.level}", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color(0xFFE65100))
                            }
                            Divider(modifier = Modifier.width(1.dp).height(30.dp), color = Color(0xFFC8E6C9))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("ATTACK", fontSize = 11.sp, color = Color(0xFF555555), fontWeight = FontWeight.Bold)
                                Text("${savedStats.baseAtk + savedStats.allocatedAtkPoints * 3}", fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color(0xFFFF5722))
                            }
                            Divider(modifier = Modifier.width(1.dp).height(30.dp), color = Color(0xFFC8E6C9))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("DEFENSE", fontSize = 11.sp, color = Color(0xFF555555), fontWeight = FontWeight.Bold)
                                Text("${savedStats.baseDef + savedStats.allocatedDefPoints * 2}", fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color(0xFF1976D2))
                            }
                            Divider(modifier = Modifier.width(1.dp).height(30.dp), color = Color(0xFFC8E6C9))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("MAX HP", fontSize = 11.sp, color = Color(0xFF555555), fontWeight = FontWeight.Bold)
                                Text("${savedStats.maxHp}", fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color(0xFF388E3C))
                            }
                        }
                    }

                    // Display active rare item rewards and completed story indicator
                    if (state.selectedBuddy != null && state.completedStories.contains(state.selectedBuddy.id)) {
                        val rareItemText = when (state.selectedBuddy) {
                            BuddyType.KEITARO -> "📷 Kamera Emas Keitaro (+15 ATK, +30 HP)"
                            BuddyType.HIRO -> "🍳 Panci Abadi Hiro (+25 ATK)"
                            BuddyType.YOICHI -> "🧭 Kompas Emas Yoichi (+18 DEF, +20 HP)"
                            BuddyType.NATSUMI -> "🎨 Kanvas Surgawi Natsumi (+12 ATK, +1.5 Speed)"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .padding(bottom = 12.dp)
                                .background(Color(0xFFFFF8E1), RoundedCornerShape(12.dp))
                                .border(1.5.dp, Color(0xFFFFD54F), RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.Star,
                                        contentDescription = "Rare Item Active",
                                        tint = Color(0xFFFFB300),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "🏆 CERITA SAMPINGAN SELESAI & ITEM AKTIF 🏆",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFFF8F00)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = rareItemText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF4E342E),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onStartGame,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800)), // Bright Orange Button
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(56.dp)
                            .testTag("start_adventure_btn")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "START ADVENTURE!",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Wide, beautiful Indonesian side-story selector button
                    Button(
                        onClick = { onReadSideStory(state.selectedBuddy) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)), // Forest Green Button
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(50.dp)
                            .testTag("side_story_btn")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "BACA ALUR CERITA SAMPINGAN [DUB INDO]",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = {},
                        enabled = false,
                        colors = ButtonDefaults.buttonColors(disabledContainerColor = Color(0x33000000)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(56.dp)
                    ) {
                        Text("CHOOSE A CHARACTER", fontSize = 16.sp, color = Color(0xFF757575))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Reset option
                if (showConfirmReset) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reset all statistics?", color = Color(0xFFD32F2F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "YES",
                            color = Color.White,
                            modifier = Modifier
                                .clickable {
                                    onResetStats()
                                    showConfirmReset = false
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .background(Color(0xFFD32F2F), RoundedCornerShape(4.dp)),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "NO",
                            color = Color.White,
                            modifier = Modifier
                                .clickable { showConfirmReset = false }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .background(Color(0xFF757575), RoundedCornerShape(4.dp)),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { showConfirmReset = true }
                            .padding(8.dp)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = Color(0xFF757575), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "RESET ALL PROGRESS",
                            fontSize = 11.sp,
                            color = Color(0xFF757575),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GameCanvas(
    state: GameUIState,
    viewWidth: Dp,
    viewHeight: Dp,
    decorations: List<Decoration>
) {
    val infiniteTransition = rememberInfiniteTransition()
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    // Run frame updates
    val animationFrame by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 100f,
        animationSpec = infiniteRepeatable(
            animation = tween(5000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("game_field")
    ) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f

        // Camera Offset shifts everything so player remains at viewport core center
        val camX = centerX - state.playerPos.x
        val camY = centerY - state.playerPos.y

        // 1. Draw Forest campsite grass with isometric 3D grid line perspective
        drawGrassGround(camX, camY)

        // Compile all sortable elements: player, enemies, tents, trees, rocks
        // For classic 2.5D depth, we sort ALL draw operations based on their bottom Y coordinate!
        val drawQueue = mutableListOf<DrawUnit>()

        // Add camp decorations
        for (dec in decorations) {
            val drawY = dec.position.y
            drawQueue.add(
                DrawUnit(
                    sortY = drawY,
                    drawBlock = {
                        translate(camX + dec.position.x, camY + dec.position.y) {
                            renderCampDecoration(dec.type, pulse, animationFrame)
                        }
                    }
                )
            )
        }

        // Add Enemies to sorted draw queue
        for (enemy in state.enemies) {
            val drawY = enemy.position.y
            drawQueue.add(
                DrawUnit(
                    sortY = drawY,
                    drawBlock = {
                        translate(camX + enemy.position.x, camY + enemy.position.y) {
                            renderChibiMonster(enemy, animationFrame)
                        }
                    }
                )
            )
        }

        // Add Active Player to sorted draw queue
        if (state.selectedBuddy != null) {
            val pY = state.playerPos.y
            drawQueue.add(
                DrawUnit(
                    sortY = pY,
                    drawBlock = {
                        translate(camX + state.playerPos.x, camY + state.playerPos.y) {
                            // Player shadow
                            drawOval(
                                color = Color(0x38000000),
                                topLeft = Offset(-18f, 15f),
                                size = Size(36f, 12f)
                            )

                            // Render character
                            drawChibiCharacter(
                                type = state.selectedBuddy,
                                state = state.playerActionState,
                                facingLeft = state.playerFacingLeft,
                                animationFrame = animationFrame,
                                scale = 1.0f,
                                isHurt = state.playerActionState == PlayerState.HURT
                            )

                            // Campfire healing aura overhead
                            if (state.isCampfireHealing && state.currentHp < state.maxHp) {
                                drawCircle(
                                    color = Color(0x2281C784),
                                    radius = 28f + pulse * 6f,
                                    center = Offset(0f, -20f),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)
                                )
                            }
                        }
                    }
                )
            )
        }

        // Execute drawing in depth-sorted order (y-sorted)
        drawQueue.sortBy { it.sortY }
        for (unit in drawQueue) {
            unit.drawBlock(this)
        }

        // Draw HUD Particle and visual floating texts on the absolute top visual layer (unsorted)
        for (part in state.particles) {
            translate(camX + part.position.x, camY + part.position.y) {
                if (part.isText) {
                    drawContext.canvas.nativeCanvas.save()
                    val paint = android.graphics.Paint().apply {
                        color = part.color.toArgb()
                        textSize = part.size
                        textAlign = android.graphics.Paint.Align.CENTER
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }

                    // Shadow outline
                    val strokePaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.BLACK
                        textSize = part.size
                        textAlign = android.graphics.Paint.Align.CENTER
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = 4f
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }

                    drawContext.canvas.nativeCanvas.drawText(
                        part.text,
                        0f,
                        0f,
                        strokePaint
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        part.text,
                        0f,
                        0f,
                        paint
                    )
                    drawContext.canvas.nativeCanvas.restore()
                } else {
                    // Splat colored circle / particle spark
                    drawCircle(
                        color = part.color.copy(alpha = (1f - (part.lifetime / part.maxLifetime)).coerceIn(0f, 1f)),
                        radius = part.size * (1f - (part.lifetime / part.maxLifetime)),
                        center = Offset(0f, 0f)
                    )
                }
            }
        }
    }
}

// Draw layer holder helper
data class DrawUnit(
    val sortY: Float,
    val drawBlock: DrawScope.() -> Unit
)

fun DrawScope.drawGrassGround(camX: Float, camY: Float) {
    // Scenic "Vibrant Palette" layout ground: sky blue transitioning through fresh mint into rich emerald
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFB3E5FC), // Sky Blue (sky-200)
                Color(0xFFE8F5E9), // Clean Mint (emerald-100)
                Color(0xFF66BB6A)  // Lush Meadow Green (emerald-400)
            )
        )
    )

    // Stylized coordinate line patterns to enhance "3D/perspective grid" vibe of the campo
    val gridSpacing = 80f
    val verticalLineCount = ((size.width / gridSpacing) + 6).toInt()
    val horizontalLineCount = ((size.height / gridSpacing) + 6).toInt()

    // Diagonal coordinate lines representing retro depth
    val startColX = ((camX % gridSpacing) - gridSpacing * 3)
    val startColY = ((camY % gridSpacing) - gridSpacing * 3)

    for (c in -10..verticalLineCount) {
        val currX = startColX + (c * gridSpacing)
        drawLine(
            color = Color(0x332E7D32), // Vibrant soft green lines
            start = Offset(currX - 1000f, -500f),
            end = Offset(currX + 1000f, size.height + 500f),
            strokeWidth = 2f
        )
    }

    for (r in -10..horizontalLineCount) {
        val currY = startColY + (r * gridSpacing)
        drawLine(
            color = Color(0x332E7D32), // Vibrant soft green lines
            start = Offset(-500f, currY + 400f),
            end = Offset(size.width + 500f, currY - 400f),
            strokeWidth = 2f
        )
    }

    // Fence border lines (visual indicator of campsites boundaries)
    val borderMinX = -380f
    val borderMaxX = 380f
    val borderMinY = -350f
    val borderMaxY = 350f

    // Draw boundary guidelines
    drawRoundRect(
        color = Color(0x77E65100), // Vibrant high-contrast scout orange dashed border
        topLeft = Offset(camX + borderMinX, camY + borderMinY),
        size = Size(borderMaxX - borderMinX, borderMaxY - borderMinY),
        cornerRadius = CornerRadius(20f, 20f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 15f), 0f))
    )
}

// Drawing Campfire, Tents, Trees and visual assets in canvas
fun DrawScope.renderCampDecoration(type: DecorationType, pulse: Float, animationFrame: Float) {
    when (type) {
        DecorationType.FIREPLACE -> {
            // Shadow beneath pit
            drawCircle(color = Color(0x40000000), radius = 32f)

            // Log triangles
            drawRect(color = Color(0xFF5D4037), topLeft = Offset(-12f, -4f), size = Size(24f, 8f))
            rotate(40f, Offset(0f, 0f)) {
                drawRect(color = Color(0xFF4E342E), topLeft = Offset(-12f, -4f), size = Size(24f, 8f))
            }
            rotate(-40f, Offset(0f, 0f)) {
                drawRect(color = Color(0xFF4E342E), topLeft = Offset(-12f, -4f), size = Size(24f, 8f))
            }

            // Heated stones surrounding
            for (i in 0 until 8) {
                val angle = (i * PI / 4).toFloat()
                val sX = cos(angle) * 24f
                val sY = sin(angle) * 16f
                drawCircle(color = Color(0xFF78909C), radius = 5f, center = Offset(sX, sY))
            }

            // Blazing campfire fire!
            drawCircle(
                color = Color(0xFFFFCC00).copy(alpha = 0.9f),
                radius = 16f * pulse,
                center = Offset(0f, -8f)
            )
            drawCircle(
                color = Color(0xFFFF3D00).copy(alpha = 0.7f),
                radius = 10f * pulse,
                center = Offset(0f, -14f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = 6f * pulse,
                center = Offset(0f, -6f)
            )
        }
        DecorationType.TENT -> {
            // Tent base shadow
            drawOval(color = Color(0x35000000), topLeft = Offset(-60f, -5f), size = Size(120f, 25f))

            // Tent triangle (Khaki/Green color buddy campsite archetype)
            val path = Path().apply {
                moveTo(0f, -70f)
                lineTo(-55f, 5f)
                lineTo(55f, 5f)
                close()
            }
            drawPath(path = path, color = Color(0xFF7CB342)) // Outdoorsy Apple Green

            // Inner opening triangle shadow
            val doorPath = Path().apply {
                moveTo(0f, -30f)
                lineTo(-20f, 5f)
                lineTo(20f, 5f)
                close()
            }
            drawPath(path = doorPath, color = Color(0xFF2E4018))

            // Wooden camp pegs
            drawRect(color = Color(0xFF8D6E63), topLeft = Offset(-60f, 2f), size = Size(6f, 10f))
            drawRect(color = Color(0xFF8D6E63), topLeft = Offset(54f, 2f), size = Size(6f, 10f))
        }
        DecorationType.TREE -> {
            // Grass base shadow
            drawOval(color = Color(0x3F000000), topLeft = Offset(-28f, -2f), size = Size(56f, 16f))

            // Trunks
            drawRect(color = Color(0xFF5D4037), topLeft = Offset(-8f, -40f), size = Size(16f, 42f))

            // Pine leaves overlapping layering
            drawCircle(color = Color(0xFF2E7D32), radius = 38f, center = Offset(0f, -50f))
            drawCircle(color = Color(0xFF388E3C), radius = 32f, center = Offset(-15f, -70f))
            drawCircle(color = Color(0xFF388E3C), radius = 32f, center = Offset(15f, -70f))
            drawCircle(color = Color(0xFF4CAF50), radius = 24f, center = Offset(0f, -90f))
        }
        DecorationType.ROCK -> {
            drawOval(color = Color(0x33000000), topLeft = Offset(-20f, 0f), size = Size(40f, 12f))
            // Gray rock body
            val rockPath = Path().apply {
                moveTo(-18f, 5f)
                lineTo(-14f, -12f)
                lineTo(5f, -18f)
                lineTo(16f, -4f)
                lineTo(16f, 5f)
                close()
            }
            drawPath(path = rockPath, color = Color(0xFF90A4AE))
        }
        DecorationType.CAMP_CHAIR -> {
            drawOval(color = Color(0x22000000), topLeft = Offset(-16f, 2f), size = Size(32f, 10f))
            // Legs cross draw
            drawLine(color = Color(0xFF37474F), start = Offset(-10f, 10f), end = Offset(10f, -5f), strokeWidth = 3f)
            drawLine(color = Color(0xFF37474F), start = Offset(10f, 10f), end = Offset(-10f, -5f), strokeWidth = 3f)
            // Cloth seat
            drawRect(color = Color(0xFFD84315), topLeft = Offset(-14f, -12f), size = Size(28f, 8f)) // Red Orange campfire cushion
        }
        DecorationType.GRASS_TUFT -> {
            drawLine(color = Color(0x777CB342), start = Offset(0f, 2f), end = Offset(-8f, -10f), strokeWidth = 3f)
            drawLine(color = Color(0x777CB342), start = Offset(0f, 2f), end = Offset(0f, -14f), strokeWidth = 3f)
            drawLine(color = Color(0x777CB342), start = Offset(0f, 2f), end = Offset(8f, -9f), strokeWidth = 3f)
        }
    }
}

// High Quality procedural vector drawing for Chibi character state machines
fun DrawScope.drawChibiCharacter(
    type: BuddyType,
    state: PlayerState,
    facingLeft: Boolean,
    animationFrame: Float,
    scale: Float,
    isHurt: Boolean
) {
    val runCycle = animationFrame * 0.8f
    val isRunning = state == PlayerState.WALKING
    val isAttacking = state == PlayerState.ATTACKING
    val isDashing = state == PlayerState.DASHING
    val isInjured = state == PlayerState.HURT || isHurt

    // Bounce body animation
    val bobY = if (isRunning) {
        val rads = (runCycle % 2f * PI).toFloat()
        sin(rads) * 4f
    } else 0f

    val handAngle = if (isRunning) {
        val rads = (runCycle % 2f * PI).toFloat()
        cos(rads) * 35f
    } else if (isAttacking) {
        -70f
    } else 15f

    scale(if (facingLeft) -scale else scale, scale) {
        translate(0f, bobY) {

            // 1. SKIN & HEAD
            val headCenterY = -28f
            drawCircle(
                color = if (isInjured) Color(0xFFEF9A9A) else Color(0xFFFFD54F), // Skin tone (or hurt red flash tint)
                radius = 18f,
                center = Offset(0f, headCenterY)
            )

            // 2. FACE (Blushing cheeks, adorable eyes)
            val faceSideSign = 1f // always drawn forward
            // Big cute cartoon eyes
            drawCircle(color = Color(0xFF37474F), radius = 3f, center = Offset(6f * faceSideSign, headCenterY - 2f))
            drawCircle(color = Color.White, radius = 1f, center = Offset(7f * faceSideSign, headCenterY - 3f)) // gloss spark

            // Cute chibi blush on cheeks
            drawCircle(color = Color(0x66FF7043), radius = 2.5f, center = Offset(11f * faceSideSign, headCenterY + 4f))

            // Little smile
            val smilePath = Path().apply {
                addArc(
                    oval = Rect(5f * faceSideSign, headCenterY + 1f, 9f * faceSideSign, headCenterY + 5f),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = 180f
                )
            }
            drawPath(path = smilePath, color = Color(0xFFD84315), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))

            // 3. HAIR & HAIR ACCESSORIES (Keitaro band, cooks hat)
            drawHairAndHat(type, headCenterY, isInjured)

            // 4. BODY & Scout uniform shirt
            val neckY = -12f
            drawRoundRect(
                color = if (isInjured) Color(0xFFE57373) else Color(0xFF8D6E63), // Scout brown shirt
                topLeft = Offset(-11f, neckY),
                size = Size(22f, 18f),
                cornerRadius = CornerRadius(4f, 4f)
            )

            // Scout Red-Green Neckerchief scarf tie!
            val scarfPath = Path().apply {
                moveTo(-4f, neckY)
                lineTo(4f, neckY)
                lineTo(0f, neckY + 10f)
                close()
            }
            drawPath(path = scarfPath, color = Color(0xFFC62828)) // Red triangular scout scarf

            // Scout emblem badge
            drawCircle(color = Color(0xFFFFD54F), radius = 2f, center = Offset(-5f, neckY + 5f))

            // 5. ANIMATED FEET / BOOTS
            val leftLegY = if (isRunning) {
                val rads = (runCycle % 2f * PI).toFloat()
                sin(rads) * 5f
            } else 0f
            val rightLegY = if (isRunning) {
                val rads = (runCycle % 2f * PI).toFloat()
                cos(rads) * 5f
            } else 0f

            // Left shadow boot
            drawRoundRect(
                color = Color(0xFF3E2723), // Dark scouts leather boots
                topLeft = Offset(-10f, 6f + leftLegY),
                size = Size(8f, 10f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            // Right boot
            drawRoundRect(
                color = Color(0xFF3E2723),
                topLeft = Offset(2f, 6f + rightLegY),
                size = Size(8f, 10f),
                cornerRadius = CornerRadius(2f, 2f)
            )

            // 6. WEAPONS SWING & MOTION
            // Hand holding weapon
            val weaponX = 14f
            val weaponY = -4f

            rotate(degrees = handAngle, pivot = Offset(weaponX, weaponY)) {
                // Render specific specialty weapons
                renderWeapon(type, weaponX, weaponY, isInjured)
            }

            // Slice arc sweep visualizer
            if (isAttacking) {
                val alpha = (animationFrame % 25f) / 25f
                drawCircle(
                    color = type.hairColor.copy(alpha = 0.4f * (1f - alpha)),
                    radius = 45f,
                    center = Offset(25f, -10f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 8f),
                    alpha = (1f - alpha)
                )
            }
        }
    }
}

// Rendering distinct chibi cosmetic hair and headwear matching Camp Buddy cast
fun DrawScope.drawHairAndHat(type: BuddyType, headY: Float, isInjured: Boolean) {
    val hairColor = if (isInjured) Color(0xFFEF9A9A) else type.hairColor

    when (type) {
        BuddyType.KEITARO -> {
            // Full emerald green locks
            drawCircle(color = hairColor, radius = 9f, center = Offset(-13f, headY - 10f))
            drawCircle(color = hairColor, radius = 10f, center = Offset(13f, headY - 10f))
            drawCircle(color = hairColor, radius = 18f, center = Offset(0f, headY - 12f))

            // Scout Headband (Orange sash across green hair - quintessential Keitaro)
            drawRect(
                color = Color(0xFFFF8F00),
                topLeft = Offset(-17f, headY - 12f),
                size = Size(34f, 4.5f)
            )
            // Headband tied knot tail
            drawRect(
                color = Color(0xFFE65100),
                topLeft = Offset(-19f, headY - 10f),
                size = Size(6f, 11f)
            )
        }
        BuddyType.HIRO -> {
            // Bright Peach Orange anime fuzzy spikes
            drawCircle(color = hairColor, radius = 11f, center = Offset(-12f, headY - 8f))
            drawCircle(color = hairColor, radius = 11f, center = Offset(12f, headY - 8f))
            drawCircle(color = hairColor, radius = 17f, center = Offset(0f, headY - 10f))

            // White Chibi Baker/Chef's cute puffy hat!
            val cookHatPath = Path().apply {
                moveTo(-14f, headY - 15f)
                cubicTo(-24f, headY - 35f, -10f, headY - 45f, 0f, headY - 35f)
                cubicTo(10f, headY - 45f, 24f, headY - 35f, 14f, headY - 15f)
                close()
            }
            drawPath(path = cookHatPath, color = Color.White)
            // Cook hat band
            drawRect(color = Color(0xFFECEFF1), topLeft = Offset(-14f, headY - 18f), size = Size(28f, 4f))
        }
        BuddyType.YOICHI -> {
            // Wild Rebel Slate grey spiky wolf haircut
            drawCircle(color = hairColor, radius = 12f, center = Offset(-12f, headY - 6f))
            drawCircle(color = hairColor, radius = 12f, center = Offset(12f, headY - 6f))
            drawCircle(color = hairColor, radius = 18f, center = Offset(0f, headY - 12f))

            // Behind Rebel spiky locks pointers
            val spike1 = Path().apply {
                moveTo(-14f, headY - 8f)
                lineTo(-25f, headY - 18f)
                lineTo(-10f, headY - 18f)
                close()
            }
            drawPath(path = spike1, color = hairColor)

            // Cool backward red band cap visor
            drawRect(
                color = Color(0xFFD84315),
                topLeft = Offset(-16f, headY - 18f),
                size = Size(32f, 5f)
            )
        }
        BuddyType.NATSUMI -> {
            // Beautiful turquoise side pony tail & artist beret cap
            drawCircle(color = hairColor, radius = 18f, center = Offset(0f, headY - 11f))
            // Turquoise twin side bun
            drawCircle(color = hairColor, radius = 7f, center = Offset(-17f, headY - 12f))

            // Artistic mustard yellow painter's beret cap
            drawOval(
                color = Color(0xFFFBC02D),
                topLeft = Offset(-14f, headY - 25f),
                size = Size(28f, 10f)
            )
            drawCircle(
                color = Color(0xFFF85012),
                radius = 2f,
                center = Offset(0f, headY - 25f)
            )
        }
    }
}

// Weapons structures
fun DrawScope.renderWeapon(type: BuddyType, wX: Float, wY: Float, isInjured: Boolean) {
    when (type) {
        BuddyType.KEITARO -> {
            // Carved wood scout walking stick
            drawRect(color = Color(0xFF8D6E63), topLeft = Offset(wX - 2f, wY - 26f), size = Size(4f, 40f))
            // Top jewel lantern spark
            drawCircle(color = Color(0xFFFFF176), radius = 4f, center = Offset(wX, wY - 28f))
        }
        BuddyType.HIRO -> {
            // Frying pan (heavy, dark iron)
            drawRect(color = Color(0xFF263238), topLeft = Offset(wX - 2f, wY - 6f), size = Size(4f, 24f)) // handle
            drawCircle(color = Color(0xFF37474F), radius = 11f, center = Offset(wX, wY - 12f)) // pan bowl
            drawCircle(color = Color(0xFFCFD8DC), radius = 8f, center = Offset(wX, wY - 12f)) // inner silver metal coating
        }
        BuddyType.YOICHI -> {
            // Big stubby dark camp log
            drawRoundRect(
                color = Color(0xFF4E342E),
                topLeft = Offset(wX - 4f, wY - 24f),
                size = Size(8f, 32f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            // Wood rings details
            drawCircle(color = Color(0xFFD7CCC8), radius = 3f, center = Offset(wX, wY - 24f))
        }
        BuddyType.NATSUMI -> {
            // Straw sweeping broom
            drawRect(color = Color(0xFFFFD54F), topLeft = Offset(wX - 1.5f, wY - 22f), size = Size(3f, 36f)) // handle
            // Straw brush flare
            val strawPath = Path().apply {
                moveTo(wX - 1.5f, wY + 12f)
                lineTo(wX - 10f, wY + 28f)
                lineTo(wX + 10f, wY + 28f)
                lineTo(wX + 1.5f, wY + 12f)
                close()
            }
            drawPath(path = strawPath, color = Color(0xFFFFE082))
            drawRect(color = Color(0xFFD84315), topLeft = Offset(wX - 4f, wY + 14f), size = Size(8f, 3.5f)) // tied ribbon
        }
    }
}

// Procedural visual components for monsters: slime, boar, angry badger, guardian bear boss
fun DrawScope.renderChibiMonster(enemy: Enemy, animationFrame: Float) {
    val runCycle = animationFrame * 0.9f
    val isInjured = enemy.isHurt

    // 2.5D bottom shadow
    drawOval(
        color = Color(0x33000000),
        topLeft = Offset(-enemy.type.size * 0.8f, enemy.type.size * 0.3f),
        size = Size(enemy.type.size * 1.6f, enemy.type.size * 0.4f)
    )

    when (enemy.type) {
        EnemyType.SLIME -> {
            // Squishy bouncing body calculation
            val bounceY = sin(runCycle % 1f * PI * 2).toFloat() * 6f
            val squashX = if (bounceY < 0) 1.15f else 0.88f
            val squashY = if (bounceY < 0) 0.88f else 1.12f

            scale(squashX, squashY, Offset(0f, enemy.type.size / 2)) {
                // Cute round liquid blob
                drawCircle(
                    color = if (isInjured) Color(0xFFEF9A9A) else enemy.type.color,
                    radius = enemy.type.size,
                    center = Offset(0f, bounceY)
                )

                // Face cheeks & slime jelly eyes
                drawCircle(color = Color(0xFF1E521E), radius = 2.2f, center = Offset(-6f, -3f + bounceY))
                drawCircle(color = Color(0xFF1E521E), radius = 2.2f, center = Offset(6f, -3f + bounceY))
                // Blushes
                drawCircle(color = Color(0x77FF8A80), radius = 2f, center = Offset(-10f, 1f + bounceY))
                drawCircle(color = Color(0x77FF8A80), radius = 2f, center = Offset(10f, 1f + bounceY))
            }
        }
        EnemyType.BOAR -> {
            // Charging animations shaking
            val shakeX = if (animationFrame.toInt() % 2 == 0) -2f else 2f
            translate(shakeX, 0f) {
                // Fat wild pork trunk
                drawRoundRect(
                    color = if (isInjured) Color(0xFFEF9A9A) else enemy.type.color,
                    topLeft = Offset(-24f, -16f),
                    size = Size(48f, 32f),
                    cornerRadius = CornerRadius(10f, 10f)
                )

                // White sharp tusks pointing forward
                val leftTusk = Path().apply {
                    moveTo(16f, 6f)
                    lineTo(28f, -2f)
                    lineTo(20f, 10f)
                    close()
                }
                drawPath(path = leftTusk, color = Color.White)

                // Little red eyes of rage
                drawCircle(color = Color.Red, radius = 2.5f, center = Offset(14f, -6f))

                // Little dark snout nose
                drawCircle(color = Color(0xFF4E342E), radius = 4f, center = Offset(24f, 2f))
            }
        }
        EnemyType.BADGER -> {
            // Skurrying high speed zig zag
            val dashOffset = cos(animationFrame * 0.5f) * 4f
            translate(dashOffset, 0f) {
                // Badger stripes body
                drawRoundRect(
                    color = if (isInjured) Color(0xFFEF9A9A) else enemy.type.color,
                    topLeft = Offset(-18f, -12f),
                    size = Size(36f, 24f),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                // White horizontal stripe going across matching forest badgers
                drawRect(
                    color = Color.White,
                    topLeft = Offset(-18f, -4f),
                    size = Size(36f, 7f)
                )
                drawRect(
                    color = Color(0xFF212121),
                    topLeft = Offset(-10f, -4f),
                    size = Size(20f, 7f)
                )

                // Yellow warning sparks
                drawCircle(color = Color(0xFFFFEB3B), radius = 2f, center = Offset(10f, -3f))
            }
        }
        EnemyType.GUARDIAN_BEAR -> {
            // Epic Grizzly boss stomp cycle
            val stompY = abs(sin(runCycle % 1f * PI).toFloat()) * -12f
            
            translate(0f, stompY) {
                // Mammoth giant round bear chest
                drawCircle(
                    color = if (isInjured) Color(0xFFE57373) else enemy.type.color,
                    radius = enemy.type.size,
                    center = Offset(0f, -20f)
                )

                // Cute round ears
                drawCircle(color = enemy.type.color, radius = 12f, center = Offset(-35f, -65f))
                drawCircle(color = enemy.type.color, radius = 12f, center = Offset(35f, -65f))

                // Bright yellow gold scarf (just like Camp Buddy scouts badge!)
                val bossScarfPath = Path().apply {
                    moveTo(-18f, 12f)
                    lineTo(18f, 12f)
                    lineTo(0f, 36f)
                    close()
                }
                drawPath(path = bossScarfPath, color = Color(0xFFFFB300)) // Golden orange custom boss emblem

                // Angry white snarl fangs
                drawCircle(color = Color.White, radius = 18f, center = Offset(0f, -12f))
                drawCircle(color = Color(0xFF2D1800), radius = 4f, center = Offset(0f, -14f)) // master nose

                // Eyes with glowing crimson red fire orbits
                drawCircle(color = Color(0xFFD50000), radius = 4f, center = Offset(-12f, -28f))
                drawCircle(color = Color(0xFFD50000), radius = 4f, center = Offset(12f, -28f))

                // Visual claws hand sweeps
                drawCircle(color = enemy.type.color, radius = 10f, center = Offset(-42f, -8f))
                drawCircle(color = enemy.type.color, radius = 10f, center = Offset(42f, -8f))
            }
        }
    }
}

private fun abs(value: Float): Float = if (value < 0f) -value else value

@Composable
fun HudOverlay(
    state: GameUIState,
    onOpenStats: () -> Unit
) {
    val hpPercent = (state.currentHp.toFloat() / state.maxHp.toFloat()).coerceIn(0f, 1f)
    val expPercent = (state.exp.toFloat() / state.nextLevelExp.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        contentAlignment = Alignment.TopStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Left block: Player indicators
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Color(0xE6FFFFFF), RoundedCornerShape(16.dp)) // White Glassmorphic
                    .border(1.5.dp, Color(0xFFC8E6C9), RoundedCornerShape(16.dp)) // Emerald Border
                    .padding(8.dp)
            ) {
                // Mini Face Thumbnail
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(0xFFE8F5E9), CircleShape)
                        .padding(4.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (state.selectedBuddy != null) {
                            drawChibiCharacter(
                                type = state.selectedBuddy,
                                state = PlayerState.IDLE,
                                facingLeft = false,
                                animationFrame = 0f,
                                scale = 1.0f,
                                isHurt = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.selectedBuddy?.nickName ?: "Scout",
                            color = Color(0xFF1E293B), // Slate-900 High Legibility
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        // Level Badge
                        Box(
                            modifier = Modifier
                                .background(Color(0xFFFF9800), RoundedCornerShape(6.dp)) // Vibrant Orange Level Tag
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "LV ${state.level}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Player Health HP bar
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "HP",
                            color = Color(0xFFF43F5E), // Rose-500
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.width(14.dp)
                        )
                        LinearProgressIndicator(
                            progress = hpPercent,
                            color = Color(0xFFF43F5E), // Rose-500 vibrant HP
                            trackColor = Color(0xFFE2E8F0), // Slate-200 track
                            modifier = Modifier
                                .width(110.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${state.currentHp}/${state.maxHp}",
                            color = Color(0xFF475569), // Slate-600
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Exp bar
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "XP",
                            color = Color(0xFF3B82F6), // Blue-500 XP
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.width(14.dp)
                        )
                        LinearProgressIndicator(
                            progress = expPercent,
                            color = Color(0xFF3B82F6), // Blue-500 vibrant XP
                            trackColor = Color(0xFFE2E8F0), // Slate-200 track
                            modifier = Modifier
                                .width(110.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                }
            }

            // Right side HUD: Wave tracker, and Level Up point alerts
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // If they have stat allocation points, show glowing indicator
                if (state.statPoints > 0) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFFF9800), RoundedCornerShape(12.dp)) // Vibrant Orange badge
                            .clickable { onOpenStats() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("stat_points_badge")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "STATS UP (${state.statPoints})",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .background(Color(0xE6FFFFFF), RoundedCornerShape(12.dp)) // White Glassmorphic
                        .border(1.5.dp, Color(0xFFC8E6C9), RoundedCornerShape(12.dp)) // Emerald Border
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "WAVE ${state.currentWave}",
                        color = Color(0xFFE65100), // Rich orange highlight
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Score: ${state.score}",
                        color = Color(0xFF475569), // Slate-600 subtitle
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun ControlsOverlay(
    onJoystickInput: (Vector2) -> Unit,
    onAttack: () -> Unit,
    onDodge: () -> Unit
) {
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadiusRadius = 140f // size limit of joystick dragging boundary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            // LOWER LEFT side: Virtual analog joystick/d-pad
            Box(
                modifier = Modifier
                    .size(130.dp)
                    .background(Color(0xCCFFFFFF), CircleShape) // Light glassmorphic backing
                    .border(2.dp, Color(0xFFC8E6C9), CircleShape) // Clean emerald outline
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { dragOffset = Offset.Zero },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val nextX = dragOffset.x + dragAmount.x
                                val nextY = dragOffset.y + dragAmount.y
                                val currentLength = kotlin.math.sqrt(nextX * nextX + nextY * nextY)

                                if (currentLength <= maxRadiusRadius) {
                                    dragOffset = Offset(nextX, nextY)
                                } else {
                                    // Lock vector to circle radius limits
                                    dragOffset = Offset(
                                        (nextX / currentLength) * maxRadiusRadius,
                                        (nextY / currentLength) * maxRadiusRadius
                                    )
                                }

                                // Map vector coordinates into normalized speed ratios (-1.0f to 1.0f)
                                val finalVector = Vector2(
                                    dragOffset.x / maxRadiusRadius,
                                    dragOffset.y / maxRadiusRadius
                                )
                                onJoystickInput(finalVector)
                            },
                            onDragEnd = {
                                dragOffset = Offset.Zero
                                onJoystickInput(Vector2(0f, 0f))
                            },
                            onDragCancel = {
                                dragOffset = Offset.Zero
                                onJoystickInput(Vector2(0f, 0f))
                            }
                        )
                    }
                    .testTag("joystick_base"),
                contentAlignment = Alignment.Center
            ) {
                // Inner draggable thumb visualizer
                Box(
                    modifier = Modifier
                        .offset(x = (dragOffset.x / 2.5f).dp, y = (dragOffset.y / 2.5f).dp)
                        .size(54.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xFFFFA726), Color(0xFFE65100)) // Vibrant Orange Gradient
                            ),
                            CircleShape
                        )
                        .border(1.5.dp, Color.White, CircleShape)
                        .testTag("joystick_thumb")
                )
            }

            // LOWER RIGHT side: Action Buttons (SWING SWORD, EVADE)
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                // Dodge/Slide dash button (White Swift Style with Orange Outline)
                IconButton(
                    onClick = onDodge,
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color.White, CircleShape) // White base
                        .border(1.5.dp, Color(0xFFE65100), CircleShape) // Orange border
                        .testTag("dodge_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowForward,
                        contentDescription = "Dodge Dash",
                        tint = Color(0xFFE65100),
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Great big main Swing/Punch/Attack button (Warm campfire red-orange layout)
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xFFFFB74D), Color(0xFFE65100)) // Golden orange to dark campfire orange
                            ),
                            CircleShape
                        )
                        .border(2.5.dp, Color.White, CircleShape)
                        .clickable { onAttack() }
                        .testTag("attack_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Attack Strike",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun BossAlertBanner(state: GameUIState) {
    val isBossPresent = state.enemies.any { it.type.isBoss }

    AnimatedVisibility(
        visible = isBossPresent,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 100.dp)
                .background(Color(0xCCB71C1C)) // Dark bloody crimson alert banner
                .border(width = 1.5.dp, color = Color(0xFFFFB300))
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = Color(0xFFFFB300), modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "⚠️ GUARDIAN BOSS SPAWNED: BEWARE OF BEAR HEAVY STOMP! ⚠️",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

@Composable
fun StatAllocationModal(
    state: GameUIState,
    onAllocateAtk: () -> Unit,
    onAllocateDef: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Level Up Statistics Panel Up!",
                fontWeight = FontWeight.Black,
                color = Color(0xFFE65100) // Vibrant campfire Orange
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "You have ${state.statPoints} unallocated points remaining. Distribute them strategically to conquer other campground waves:",
                    fontSize = 13.sp,
                    color = Color(0xFF424242), // Dark slate text
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // Attack Point
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF9FBF9), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFC8E6C9), RoundedCornerShape(12.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Attack Power stats (+3 ATK / pt)", fontWeight = FontWeight.Bold, color = Color(0xFF212121), fontSize = 14.sp)
                        Text("Current Damage bonus: +${state.allocatedAtk * 3}", color = Color(0xFFFF5722), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onAllocateAtk,
                        enabled = state.statPoints > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800), disabledContainerColor = Color(0xFFE0E0E0)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("allocate_atk_btn")
                    ) {
                        Text("+1 POINT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Defense Point
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF9FBF9), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFC8E6C9), RoundedCornerShape(12.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Defense Resilience (+2 DEF / pt)", fontWeight = FontWeight.Bold, color = Color(0xFF212121), fontSize = 14.sp)
                        Text("Current Armor shield: +${state.allocatedDef * 2}", color = Color(0xFF1976D2), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onAllocateDef,
                        enabled = state.statPoints > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1976D2), disabledContainerColor = Color(0xFFE0E0E0)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("allocate_def_btn")
                    ) {
                        Text("+1 POINT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF757575)),
                modifier = Modifier.testTag("confirm_dismiss_btn")
            ) {
                Text("CLOSE", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = Color.White,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.testTag("stat_modal_dialog")
    )
}

@Composable
fun DefeatedOverlay(
    state: GameUIState,
    onRetry: () -> Unit,
    onReturnToMenu: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x88212121)), // Translucent modern dark overlay
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White), // Polished White Body container
            border = BorderStroke(2.dp, Color(0xFFD32F2F)), // Striking Red Border
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .width(310.dp)
                .padding(16.dp)
                .testTag("defeat_dialog")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "⚔️ DEFEATED ⚔️",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = Color(0xFFD32F2F), // Vibrant Red status alert
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Your chibi scout collapsed from over-exhaustion. The forest wilderness prevailed this time!",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color(0xFF555555), // Readable body text
                        textAlign = TextAlign.Center
                    ),
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // High metrics
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("LEVEL ACHIEVED", fontSize = 10.sp, color = Color(0xFF757575), fontWeight = FontWeight.Bold)
                        Text("${state.level}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFFE65100))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("FINAL SCORE", fontSize = 10.sp, color = Color(0xFF757575), fontWeight = FontWeight.Bold)
                        Text("${state.score}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFFFF9800))
                    }
                }

                Divider(color = Color(0xFFE0E0E0), modifier = Modifier.padding(bottom = 16.dp))

                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800)), // Vibrant Orange Try Again Button
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("retry_run_btn")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("TRY AGAIN", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onReturnToMenu,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF616161)),
                    border = BorderStroke(1.5.dp, Color(0xFFBDBDBD)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("exit_to_lobby_btn")
                ) {
                    Text("BACK TO LOBBY", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
