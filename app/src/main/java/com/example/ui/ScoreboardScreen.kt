package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MatchState
import kotlinx.coroutines.delay
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

@Composable
fun ScoreboardScreen(
    viewModel: MatchViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.matchState.collectAsStateWithLifecycle()
    val isTtsReady by viewModel.isTtsReady.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val connectedRemoteName by viewModel.connectedRemoteDeviceName.collectAsStateWithLifecycle()
    val systemVolume by viewModel.systemVolume.collectAsStateWithLifecycle()

    var showSettingsModal by remember { mutableStateOf(false) }
    var showEditTeamADialog by remember { mutableStateOf(false) }
    var showEditTeamBDialog by remember { mutableStateOf(false) }

    val launcher10 = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            viewModel.saveCustomAudio(it, "custom_ten_point_audio.mp3")
        }
    }

    val launcherWinner = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            viewModel.saveCustomAudio(it, "custom_winner_audio.mp3")
        }
    }

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    // Request focus on start to capture key events at the window/screen container level
    LaunchedEffect(Unit) {
        delay(300)
        focusRequester.requestFocus()
    }

    // Outer Court Background container with canvas markings
    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    viewModel.handlePhysicalKey(keyEvent.nativeKeyEvent.keyCode)
                } else false
            }
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                // Click anywhere outside the scoreboard triggers ring control (1 click = left, 2 click = right)
                viewModel.onRingPress()
            }
    ) {
        // Draw the Badminton Court Court Lines
        CourtLinesBackground()

        // Main Board Column
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Scoreboard Main Panel Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .semantics { contentDescription = "Scoreboard outer frame" }
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) {
                        // Click on scoreboard elements is handled inside; prevents click propagation to outer container
                    },
                shape = RoundedCornerShape(32.dp),
                color = Color.Black.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top Bar Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Reset Match Button
                        Button(
                            onClick = { viewModel.resetMatch() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFB13E3E),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .testTag("reset_match_button")
                                .height(44.dp),
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "RESET MATCH",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Settings Icon Gear Button
                        IconButton(
                            onClick = { showSettingsModal = true },
                            modifier = Modifier
                                .testTag("settings_button")
                                .size(44.dp)
                                .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(22.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(22.dp)),
                            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Configure Match Settings",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Panels row (Team A and Team B side by side)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Team A (Left / "My Team") Panel
                        TeamScoringPanel(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("team_a_panel"),
                            teamName = state.teamAName,
                            score = state.teamAScore,
                            isGamePoint = state.teamAScore >= 20 && state.teamAScore > state.teamBScore && !state.gameFinished,
                            gamePointLabel = "⚡ GAME POINT",
                            badgeColor = Color(0xFFFF9800),
                            onCardClick = { viewModel.addPointToTeamA() },
                            onEditClick = { showEditTeamADialog = true },
                            onDecreaseClick = { viewModel.decreasePointForTeamA() },
                            onIncreaseClick = { viewModel.addPointToTeamA() }
                        )

                        // Team B (Right / "Opponent") Panel
                        TeamScoringPanel(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("team_b_panel"),
                            teamName = state.teamBName,
                            score = state.teamBScore,
                            isGamePoint = state.teamBScore >= 20 && state.teamBScore > state.teamAScore && !state.gameFinished,
                            gamePointLabel = "⚠️ GAME POINT",
                            badgeColor = Color(0xFFE57373),
                            onCardClick = { viewModel.addPointToTeamB() },
                            onEditClick = { showEditTeamBDialog = true },
                            onDecreaseClick = { viewModel.decreasePointForTeamB() },
                            onIncreaseClick = { viewModel.addPointToTeamB() }
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Live Status Indicators bottom Column
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Voice synthesis feedback loop status LED is active
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(
                                            color = if (isTtsReady) Color(0xFF4CAF50) else Color(0xFF9E9E9E),
                                            shape = RoundedCornerShape(5.dp)
                                        )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isTtsReady) "Voice Ready" else "Initializing Voice...",
                                    color = Color(0xFFCFD8CF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Ring control helper hint
                            val clickerModeLabel = if (state.remoteControlMode == "single_button") {
                                "💍 1 click = Left | 2 = Right"
                            } else {
                                "💍 Up = Left | Down = Right"
                            }
                            Text(
                                text = clickerModeLabel,
                                color = Color(0xFFCFD8CF),
                                fontSize = 11.sp,
                                textAlign = TextAlign.End
                            )
                        }

                        // Connected Remote Indicator Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (connectedRemoteName != null) Icons.Default.CheckCircle else Icons.Default.Info,
                                    contentDescription = null,
                                    tint = if (connectedRemoteName != null) Color(0xFF81C784) else Color(0xFFE57373),
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (connectedRemoteName != null) "Remote: $connectedRemoteName" else "Remote: Disconnected",
                                    color = if (connectedRemoteName != null) Color(0xFFC8E6C9) else Color(0xFFFFCDD2),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            val maxVol = viewModel.maxSystemVolume
                            val percentage = if (maxVol > 0) ((systemVolume.toFloat() / maxVol.toFloat()) * 100).toInt() else 0
                            Text(
                                text = "🔊 Volume: $percentage%",
                                color = Color(0xFFCFD8CF),
                                fontSize = 11.sp,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }

        // --- WINNER / OVERLAY CONGRATULATIONS AND COMPLETED DIALOG BANNER ---
        if (state.gameFinished) {
            WinnerSplashBanner(
                winnerName = if (state.teamAScore > state.teamBScore) state.teamAName else state.teamBName,
                finalScore = "${state.teamAScore} - ${state.teamBScore}",
                onResetClick = { viewModel.resetMatch() }
            )
        }
    }

    // --- DIALOG MODALS ---

    // Team A Edit Dialog
    if (showEditTeamADialog) {
        EditNameDialog(
            title = "Edit Team A Name",
            initialName = state.teamAName,
            onDismiss = { showEditTeamADialog = false },
            onConfirm = { name ->
                viewModel.updateTeamAName(name)
                showEditTeamADialog = false
            }
        )
    }

    // Team B Edit Dialog
    if (showEditTeamBDialog) {
        EditNameDialog(
            title = "Edit Team B Name",
            initialName = state.teamBName,
            onDismiss = { showEditTeamBDialog = false },
            onConfirm = { name ->
                viewModel.updateTeamBName(name)
                showEditTeamBDialog = false
            }
        )
    }

    // Settings Modal Dialog
    if (showSettingsModal) {
        SettingsDialog(
            currentState = state,
            availableVoices = availableVoices,
            systemVolume = systemVolume,
            maxSystemVolume = viewModel.maxSystemVolume,
            connectedRemoteName = connectedRemoteName,
            isBluetoothEnabled = viewModel.isBluetoothEnabledStatus(),
            onDismiss = { showSettingsModal = false },
            onLanguageChange = { viewModel.setLanguage(it) },
            onMalayalamSlangStyleChange = { viewModel.setMalayalamSlangStyle(it) },
            onVoiceChange = { viewModel.setVoice(it) },
            onVoiceRateChange = { viewModel.setVoiceRate(it) },
            onTestClick = { viewModel.testVoice() },
            onReloadVoicesClick = { viewModel.reloadAvailableVoices() },
            onRemoteControlModeChange = { viewModel.setRemoteControlMode(it) },
            onUseVolumeKeysForScoringChange = { viewModel.setUseVolumeKeysForScoring(it) },
            onSystemVolumeChange = { viewModel.updateSystemVolume(it) },
            onUploadTenPointAudio = { launcher10.launch("audio/*") },
            onDeleteTenPointAudio = { viewModel.deleteCustomAudio("custom_ten_point_audio.mp3") },
            onPlayTenPointAudioPreview = { viewModel.playAudioPreview("custom_ten_point_audio.mp3") },
            onUploadWinnerAudio = { launcherWinner.launch("audio/*") },
            onDeleteWinnerAudio = { viewModel.deleteCustomAudio("custom_winner_audio.mp3") },
            onPlayWinnerAudioPreview = { viewModel.playAudioPreview("custom_winner_audio.mp3") }
        )
    }
}

@Composable
fun CourtLinesBackground() {
    // Elegant badminton court painted via Canvas on top of forest green gradient background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1E4D30),
                        Color(0xFF0F2618)
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            val strokeColor = Color.White.copy(alpha = 0.12f)
            val strokeWidth = 3.dp.toPx()

            // Outer court boundary lines (scaled somewhat inward)
            val insetX = width * 0.08f
            val insetY = height * 0.08f
            val courtW = width - (insetX * 2)
            val courtH = height - (insetY * 2)

            // Draw outer rectangle
            drawRect(
                color = strokeColor,
                topLeft = Offset(insetX, insetY),
                size = androidx.compose.ui.geometry.Size(courtW, courtH),
                style = Stroke(width = strokeWidth)
            )

            // Draw center lines vertical & horizontal divide
            drawLine(
                color = strokeColor,
                start = Offset(insetX, height / 2f),
                end = Offset(width - insetX, height / 2f),
                strokeWidth = strokeWidth
            )
            drawLine(
                color = strokeColor,
                start = Offset(width / 2f, insetY),
                end = Offset(width / 2f, height - insetY),
                strokeWidth = strokeWidth
            )

            // Additional background decoration representing court service courts grids
            drawRect(
                color = strokeColor,
                topLeft = Offset(insetX + courtW * 0.15f, insetY + courtH * 0.15f),
                size = androidx.compose.ui.geometry.Size(courtW * 0.7f, courtH * 0.7f),
                style = Stroke(width = strokeWidth * 0.7f)
            )
        }
    }
}

@Composable
fun TeamScoringPanel(
    teamName: String,
    score: Int,
    isGamePoint: Boolean,
    gamePointLabel: String,
    badgeColor: Color,
    onCardClick: () -> Unit,
    onEditClick: () -> Unit,
    onDecreaseClick: () -> Unit,
    onIncreaseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
            .clickable { onCardClick() },
        shape = RoundedCornerShape(24.dp),
        color = Color.Black.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Team Name with Edit Action
            Row(
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(50.dp))
                    .clickable { onEditClick() }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = teamName.uppercase(),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit team name",
                    tint = Color(0xFFFFD54F),
                    modifier = Modifier.size(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Score with amber/golden gradient
            Text(
                text = score.toString(),
                style = TextStyle(
                    fontSize = 84.sp,
                    fontWeight = FontWeight.ExtraBold,
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White, Color(0xFFFFECB3))
                    ),
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Plus Minus buttons for manual edit
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Minus button
                IconButton(
                    onClick = { onDecreaseClick() },
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .testTag("decrease_btn_${teamName.lowercase().replace(" ", "_")}")
                ) {
                    Text(
                        text = "−",
                        color = Color(0xFFE57373),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                }

                // Plus button
                IconButton(
                    onClick = { onIncreaseClick() },
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .testTag("increase_btn_${teamName.lowercase().replace(" ", "_")}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Increase score for $teamName",
                        tint = Color(0xFF81C784),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Game Point indicator
            Box(
                modifier = Modifier.height(24.dp)
            ) {
                if (isGamePoint) {
                    Box(
                        modifier = Modifier
                            .background(badgeColor, RoundedCornerShape(50.dp))
                            .padding(horizontal = 12.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = gamePointLabel,
                            color = Color(0xFF1E2A1C),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WinnerSplashBanner(
    winnerName: String,
    finalScore: String,
    onResetClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Trophy decoration symbol
            Text(
                text = "🏆",
                fontSize = 80.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "GAME SET!",
                color = Color(0xFFFFD54F),
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$winnerName WINS",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Final score: $finalScore",
                color = Color.LightGray,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onResetClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF4CAF50),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .testTag("splash_reset_button")
                    .height(48.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "PLAY AGAIN",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun EditNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialName) }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                color = Color(0xFFFFECB3),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 20) text = it },
                    label = { Text("Name (max 20 chars)", color = Color.White.copy(alpha = 0.6f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFFFFD54F),
                        unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
                        focusedBorderColor = Color(0xFFFFD54F),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                        cursorColor = Color(0xFFFFD54F)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("name_edit_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFFD54F),
                    contentColor = Color(0xFF1E2A1C)
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
            ) {
                Text("Cancel")
            }
        },
        containerColor = Color(0xFF141E12),
        shape = RoundedCornerShape(24.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
    currentState: MatchState,
    availableVoices: List<VoiceInfo>,
    systemVolume: Int,
    maxSystemVolume: Int,
    connectedRemoteName: String?,
    isBluetoothEnabled: Boolean,
    onDismiss: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onMalayalamSlangStyleChange: (String) -> Unit,
    onVoiceChange: (String) -> Unit,
    onVoiceRateChange: (Float) -> Unit,
    onTestClick: () -> Unit,
    onReloadVoicesClick: () -> Unit,
    onRemoteControlModeChange: (String) -> Unit,
    onUseVolumeKeysForScoringChange: (Boolean) -> Unit,
    onSystemVolumeChange: (Int) -> Unit,
    onUploadTenPointAudio: () -> Unit,
    onDeleteTenPointAudio: () -> Unit,
    onPlayTenPointAudioPreview: () -> Unit,
    onUploadWinnerAudio: () -> Unit,
    onDeleteWinnerAudio: () -> Unit,
    onPlayWinnerAudioPreview: () -> Unit
) {
    var langDropdownExpanded by remember { mutableStateOf(false) }
    var voiceDropdownExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = Color(0xFFFFD54F),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Match Settings",
                        color = Color(0xFFFFECB3),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close Settings")
                }
            }
        },
        text = {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Language Selection Dropdown
                Column {
                    Text(
                        text = "🗣️ Language",
                        color = Color(0xFFFFECB3),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    ExposedDropdownMenuBox(
                        expanded = langDropdownExpanded,
                        onExpandedChange = { langDropdownExpanded = !langDropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = when (currentState.language) {
                                "ar" -> "Arabic (عربي)"
                                "ml" -> "Malayalam (മലയാളം)"
                                else -> "English"
                            },
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = langDropdownExpanded) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFFFFD54F),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                                .testTag("language_selector")
                        )

                        ExposedDropdownMenu(
                            expanded = langDropdownExpanded,
                            onDismissRequest = { langDropdownExpanded = false },
                            modifier = Modifier.background(Color(0xFF141E12))
                        ) {
                            DropdownMenuItem(
                                text = { Text("English", color = Color.White) },
                                onClick = {
                                    onLanguageChange("en")
                                    langDropdownExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Arabic (عربي)", color = Color.White) },
                                onClick = {
                                    onLanguageChange("ar")
                                    langDropdownExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Malayalam (മലയാളം)", color = Color.White) },
                                onClick = {
                                    onLanguageChange("ml")
                                    langDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                if (currentState.language == "ml") {
                    var slangDropdownExpanded by remember { mutableStateOf(false) }
                    Column {
                        Text(
                            text = "🎭 Malayalam slang style (മലയാളം ശൈലി)",
                            color = Color(0xFFFFECB3),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        ExposedDropdownMenuBox(
                            expanded = slangDropdownExpanded,
                            onExpandedChange = { slangDropdownExpanded = !slangDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = when (currentState.malayalamSlangStyle) {
                                    "malabar" -> "Malabar local style (മലബാർ ശൈലി)"
                                    "thrissur" -> "Thrissur style (തൃശ്ശൂർ മാസ്സ്)"
                                    "funny_commentary" -> "Live Commentary style (തമാശ കമന്ററി)"
                                    else -> "Standard / Formal (മലയാളം ഔദ്യോഗികം)"
                                },
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = slangDropdownExpanded) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFFFD54F),
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                                    .testTag("malayalam_slang_selector")
                            )

                            ExposedDropdownMenu(
                                expanded = slangDropdownExpanded,
                                onDismissRequest = { slangDropdownExpanded = false },
                                modifier = Modifier.background(Color(0xFF141E12))
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Standard / Formal (മലയാളം ഔദ്യോഗികം)", color = Color.White) },
                                    onClick = {
                                        onMalayalamSlangStyleChange("standard")
                                        slangDropdownExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Malabar local style (മലബാർ ശൈലി)", color = Color.White) },
                                    onClick = {
                                        onMalayalamSlangStyleChange("malabar")
                                        slangDropdownExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Thrissur style (തൃശ്ശൂർ മാസ്സ്)", color = Color.White) },
                                    onClick = {
                                        onMalayalamSlangStyleChange("thrissur")
                                        slangDropdownExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Live Commentary style (തമാശ കമന്ററി)", color = Color.White) },
                                    onClick = {
                                        onMalayalamSlangStyleChange("funny_commentary")
                                        slangDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Voice / Speaker Selection Dropdown
                Column {
                    Text(
                        text = "🎤 Voice (for selected language)",
                        color = Color(0xFFFFECB3),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    if (availableVoices.isEmpty()) {
                        Text(
                            text = "No custom voices loaded. Default system TTS speaker will be used.",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        )
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = voiceDropdownExpanded,
                            onExpandedChange = { voiceDropdownExpanded = !voiceDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = currentState.selectedVoiceName?.substringAfterLast(".")
                                    ?: "Default Speaker",
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = voiceDropdownExpanded) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFFFD54F),
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                                    .testTag("voice_selector")
                            )

                            ExposedDropdownMenu(
                                expanded = voiceDropdownExpanded,
                                onDismissRequest = { voiceDropdownExpanded = false },
                                modifier = Modifier.background(Color(0xFF141E12))
                            ) {
                                availableVoices.forEach { voice ->
                                    DropdownMenuItem(
                                        text = { Text(voice.name.substringAfterLast("."), color = Color.White) },
                                        onClick = {
                                            onVoiceChange(voice.name)
                                            voiceDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Button(
                        onClick = onReloadVoicesClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4A6FA5),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reload System Voices", fontSize = 12.sp)
                    }
                }

                // Voice Speech Speed Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "🐢 Voice Speed",
                            color = Color(0xFFFFECB3),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = String.format("%.2fx", currentState.voiceRate),
                            color = Color(0xFFFFECB3),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Slider(
                            value = currentState.voiceRate,
                            onValueChange = onVoiceRateChange,
                            valueRange = 0.5f..1.8f,
                            steps = 25,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFFFD54F),
                                activeTrackColor = Color(0xFFFFD54F),
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice_speed_slider")
                        )
                    }
                }

                // Audio Test Button
                Button(
                    onClick = onTestClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2C5F8A),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("test_voice_button")
                        .height(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Test Current Voice Setting", fontWeight = FontWeight.Bold)
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.15f))

                // Bluetooth & Volume Settings Section Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(16.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "📶 Bluetooth Clicker & Volume",
                        color = Color(0xFFFFD54F),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )

                    // Bluetooth Status Indicator Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Bluetooth Adapter State",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Box(
                            modifier = Modifier
                                .background(
                                    if (isBluetoothEnabled) Color(0xFFC8E6C9) else Color(0xFFFFCDD2),
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isBluetoothEnabled) "ENABLED / ON" else "DISABLED / OFF",
                                color = if (isBluetoothEnabled) Color(0xFF1B5E20) else Color(0xFFB71C1C),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Connected Remote Info Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Connected Remote Shutter",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Text(
                            text = connectedRemoteName ?: "No remote active",
                            color = if (connectedRemoteName != null) Color(0xFF81C784) else Color.LightGray,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Media Stream Volume Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "🔊 Stream Volume (Music & Speech)",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = String.format("%d / %d", systemVolume, maxSystemVolume),
                                color = Color(0xFFFFD54F),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Slider(
                            value = systemVolume.toFloat(),
                            onValueChange = { onSystemVolumeChange(it.toInt()) },
                            valueRange = 0f..maxSystemVolume.toFloat(),
                            steps = if (maxSystemVolume > 0) maxSystemVolume else 15,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFFFD54F),
                                activeTrackColor = Color(0xFFFFD54F),
                                inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Physical Volume Buttons scoring toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Use phone buttons for scoring",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "When off, physical side keys change volume",
                                color = Color.Gray,
                                fontSize = 10.sp
                            )
                        }
                        Switch(
                            checked = currentState.useVolumeKeysForScoring,
                            onCheckedChange = onUseVolumeKeysForScoringChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFFFFD54F),
                                checkedTrackColor = Color(0xFFFFD54F).copy(alpha = 0.5f),
                                uncheckedThumbColor = Color.LightGray,
                                uncheckedTrackColor = Color.Gray
                            )
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Clicking style mode: Single vs Two Button Mode
                    Column {
                        Text(
                            text = "🔘 Clicker Controller Mode",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        // Modes Radios
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Single button radio
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (currentState.remoteControlMode == "single_button") Color.White.copy(alpha = 0.08f) else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onRemoteControlModeChange("single_button") }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = currentState.remoteControlMode == "single_button",
                                    onClick = { onRemoteControlModeChange("single_button") },
                                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFFFD54F))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Column {
                                    Text("Single key", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("1 click = My, 2 = Opp", color = Color.LightGray, fontSize = 9.sp)
                                }
                            }

                            // Two buttons radio
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (currentState.remoteControlMode == "two_buttons") Color.White.copy(alpha = 0.08f) else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onRemoteControlModeChange("two_buttons") }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = currentState.remoteControlMode == "two_buttons",
                                    onClick = { onRemoteControlModeChange("two_buttons") },
                                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFFFD54F))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Column {
                                    Text("Two keys", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("Up = My, Down = Opp", color = Color.LightGray, fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.15f))

                // Custom Audios title
                Text(
                    text = "🎵 Custom Audio Alerts",
                    color = Color(0xFFFFD54F),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                // 10 points breakout audio card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "10 Points Reached Audio",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Plays when either team reaches exactly 10 points.",
                        color = Color.LightGray.copy(alpha = 0.8f),
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (currentState.hasCustomTenPointAudio) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "🟢 Audio uploaded & active",
                                color = Color(0xFF81C784),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = onPlayTenPointAudioPreview,
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFFD54F)),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text("Play", fontSize = 12.sp)
                                }
                                TextButton(
                                    onClick = onDeleteTenPointAudio,
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFE57373)),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text("Clear", fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "⚪ No custom audio (silent)",
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = onUploadTenPointAudio,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF4A6FA5),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Upload", fontSize = 12.sp)
                            }
                        }
                    }
                }

                // 21 points match winner audio card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "21 Points Finished Audio",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Plays when match finishes (after 21 points done).",
                        color = Color.LightGray.copy(alpha = 0.8f),
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (currentState.hasCustomWinnerAudio) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "🟢 Audio uploaded & active",
                                color = Color(0xFF81C784),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = onPlayWinnerAudioPreview,
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFFD54F)),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text("Play", fontSize = 12.sp)
                                }
                                TextButton(
                                    onClick = onDeleteWinnerAudio,
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFE57373)),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text("Clear", fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "⚪ No custom audio (silent)",
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = onUploadWinnerAudio,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF4A6FA5),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Upload", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            // Dismiss button sits as confirm because close takes care of it
        },
        containerColor = Color(0xFF141E12),
        shape = RoundedCornerShape(32.dp),
        modifier = Modifier.border(1.dp, Color(0xFFFFD966), RoundedCornerShape(32.dp))
    )
}
