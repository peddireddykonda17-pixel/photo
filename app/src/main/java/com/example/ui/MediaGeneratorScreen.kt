package com.example.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GeminiClient
import com.example.data.MediaGenerationResult
import com.example.data.StoryboardScene
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// --- UI Configuration Data Structures ---

data class StylePreset(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val description: String,
    val sampleColorHex: String
)

data class RatioProfile(
    val id: String,
    val label: String,
    val platformHint: String,
    val widthRatio: Float,
    val heightRatio: Float
)

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun MediaGeneratorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    // --- Options Input States ---
    var prompt by remember { mutableStateOf("") }
    var selectedMediaType by remember { mutableStateOf("video") } // "video" or "photo"
    var durationSeconds by remember { mutableStateOf(30) } // 5, 10, 15, 30
    var selectedAspectRatio by remember { mutableStateOf("9:16") } // "9:16", "1:1", "16:9"
    var selectedStyle by remember { mutableStateOf("Cyberpunk") }
    var selectedAudioTrack by remember { mutableStateOf("Synthwave Pulse") }

    // --- App Lifecycle States ---
    var isGenerating by remember { mutableStateOf(false) }
    var currentThinkingStep by remember { mutableStateOf(0) }
    val displayedThinkingThoughts = remember { mutableStateListOf<String>() }
    var generatedResult by remember { mutableStateOf<MediaGenerationResult?>(null) }
    var statusMessage by remember { mutableStateOf("") }

    // --- Interactive Player States ---
    var isPlaying by remember { mutableStateOf(false) }
    var currentPlaybackSecs by remember { mutableStateOf(0f) }
    var currentActiveScene by remember { mutableStateOf<StoryboardScene?>(null) }
    var copyAlertVisible by remember { mutableStateOf(false) }

    // --- Advanced Editorial Post-Production States ---
    var brightnessVal by remember { mutableStateOf(1.0f) }
    var contrastVal by remember { mutableStateOf(1.0f) }
    var saturationVal by remember { mutableStateOf(1.0f) }
    var selectedFilter by remember { mutableStateOf("Original") }
    var selectedModelEngine by remember { mutableStateOf("Veo 3.1 Pro") } // "Veo 3.1 Pro" or "Google Nano Banana"

    // --- Procedural Canvas Playback Animations ---
    val playProgressAnim = remember { Animatable(0f) }
    val audioOscillation = rememberInfiniteTransition(label = "audioWave")
    val waveHeightMutator by audioOscillation.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(150, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "waveMutator"
    )

    // --- Style Presets ---
    val styles = listOf(
        StylePreset("Cyberpunk", "Cyberpunk", Icons.Default.Star, "Neon glows, electric wires, rainy streets", "#8F00FF"),
        StylePreset("Cinematic", "Cinematic", Icons.Default.PlayArrow, "Anamorphic bokeh, dramatic shadows", "#FFB300"),
        StylePreset("Anime", "Anime", Icons.Default.Favorite, "Komorebi lighting, pastel wind swirls", "#4BA3E3"),
        StylePreset("Retro Synthwave", "Synthwave", Icons.Default.Settings, "80s gridlines, chrome sunsets", "#FF3D00"),
        StylePreset("Watercolor", "Watercolor", Icons.Default.Info, "Fluid hand-inked aesthetic sweeps", "#4ECCA3"),
        StylePreset("3D Render", "3D Render", Icons.Default.Add, "Octane reflections, geometric clarity", "#00E5FF")
    )

    // --- Aspect Ratios ---
    val aspectRatios = listOf(
        RatioProfile("9:16", "9:16 Portrait", "TikTok, Reels, Shorts", 9f, 16f),
        RatioProfile("1:1", "1:1 Square", "Instagram Feed", 1f, 1f),
        RatioProfile("16:9", "16:9 Landscape", "YouTube, Cinematic", 16f, 9f)
    )

    // --- Custom Prompt Ideas ---
    val promptIdeas = listOf(
        "Submerged neon forest with bioluminescent particles, slow-motion fluid dynamics, 1970s anamorphic lens flare...",
        "An ancient mech covered in green vines holding a tiny golden flower",
        "A cyberpunk cat barista serving matcha in a rain-streaked alleyway",
        "Astronaut discovering an overgrown medieval library on Mars inside a glass dome",
        "Deep exploration cruise sailing into a sparkling binary star rift"
    )

    // Pulse animation for the LIVE viewport indicator
    val pulseTransition = rememberInfiniteTransition(label = "pulseTransition")
    val liveMarkerAlpha by pulseTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveAlpha"
    )

    // Sync playback seconds with scene boundaries
    LaunchedEffect(generatedResult, isPlaying, playProgressAnim.value) {
        if (generatedResult != null && isPlaying) {
            val totalSecs = if (selectedMediaType == "video") durationSeconds.toFloat() else 5f
            currentPlaybackSecs = playProgressAnim.value * totalSecs

            val scenes = generatedResult?.storyboard ?: emptyList()
            if (scenes.isNotEmpty()) {
                if (selectedMediaType == "photo") {
                    currentActiveScene = scenes.firstOrNull()
                } else {
                    // Decide active scene based on playback seconds
                    val sceneIndex = ((playProgressAnim.value * scenes.size).toInt()).coerceIn(0, scenes.size - 1)
                    currentActiveScene = scenes[sceneIndex]
                }
            }
        }
    }

    // Trigger sequential playback animation loop
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            val totalSecs = if (selectedMediaType == "video") durationSeconds else 5
            val currentProgress = playProgressAnim.value
            val remainingTimeMs = ((1f - currentProgress) * totalSecs * 1000).toLong()

            if (remainingTimeMs <= 100) {
                // reset if at end
                playProgressAnim.snapTo(0f)
            }

            val playOutcome = playProgressAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (currentProgress > 0f) remainingTimeMs.toInt() else totalSecs * 1000,
                    easing = LinearEasing
                )
            )

            // When animation reaches target boundary, stop playing
            if (playOutcome.endReason == AnimationEndReason.Finished) {
                isPlaying = false
                playProgressAnim.snapTo(0f)
                currentPlaybackSecs = 0f
            }
        } else {
            playProgressAnim.stop()
        }
    }

    // Trigger copy auto-dismissal
    LaunchedEffect(copyAlertVisible) {
        if (copyAlertVisible) {
            delay(2000)
            copyAlertVisible = false
        }
    }

    // Colors according to selected generation style config
    val themeColorAccent = Color(android.graphics.Color.parseColor(
        styles.find { it.id == selectedStyle }?.sampleColorHex ?: "#7C4DFF"
    ))

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color(0xFF0F0F11) // Editorial slate background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // --- TOP NAVIGATION BAR ---
            TopNavigationBar(userEmail = "peddireddykonda17@gmail.com")

            // --- RESPONSIVE MAIN WORKSPACE ---
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val isDesktop = maxWidth >= 800.dp

                if (isDesktop) {
                    // 3-Column Editorial Workspace (Left aside, Center Stage, Right thoughts)
                    Row(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Left Sidebar: Synthesis configuration
                        SynthesisPanelContent(
                            modifier = Modifier
                                .width(310.dp)
                                .fillMaxHeight()
                                .drawBehind {
                                    // Right vertical divider border-white/10
                                    drawLine(
                                        color = Color(0x1BFFFFFF),
                                        start = Offset(size.width, 0f),
                                        end = Offset(size.width, size.height),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                },
                            prompt = prompt,
                            onPromptChange = { prompt = it },
                            selectedMediaType = selectedMediaType,
                            onMediaTypeChange = { selectedMediaType = it },
                            durationSeconds = durationSeconds,
                            onDurationChange = { durationSeconds = it },
                            selectedAspectRatio = selectedAspectRatio,
                            onAspectRatioChange = { selectedAspectRatio = it },
                            selectedStyle = selectedStyle,
                            onStyleChange = { selectedStyle = it },
                            styles = styles,
                            aspectRatios = aspectRatios,
                            promptIdeas = promptIdeas,
                            selectedAudioTrack = selectedAudioTrack,
                            onAudioTrackChange = { selectedAudioTrack = it },
                            themeColorAccent = themeColorAccent,
                            isGenerating = isGenerating,
                            onGenerateClick = {
                                isGenerating = true
                                currentThinkingStep = 0
                                displayedThinkingThoughts.clear()
                                isPlaying = false

                                scope.launch {
                                    playProgressAnim.snapTo(0f)
                                    val simulatedThoughts = if (selectedModelEngine == "Google Nano Banana") {
                                        listOf(
                                            "● Google Nano Banana: Initializing high-speed conceptual synthesis pipeline...",
                                            "● Banana Engine: Scanning core latency matrices in milliseconds...",
                                            "● Concept Mapper: Projecting dynamic latent vectors for $selectedStyle visualizer...",
                                            "● temporal planner: Designing rapid frame layers at sub-second speeds...",
                                            "● copywriter pipeline: Synthesizing specialized social capture caption stream..."
                                        )
                                    } else {
                                        listOf(
                                            "● Veo 3.1 Director: Scheduling 4K spatial video frames with temporal pacing...",
                                            "● Veo Neural: Constructing $selectedAspectRatio lens distortion maps for cinematic perspective...",
                                            "● Sound Designer: Injecting high-fidelity '$selectedAudioTrack' soundtrack components...",
                                            "● volumetric solver: Rendering hyperrealistic atmospheric particles and lighting...",
                                            "● copywriter pipeline: Formatting optimized high-engagement metadata descriptors..."
                                        )
                                    }

                                    for (thought in simulatedThoughts) {
                                        displayedThinkingThoughts.add(thought)
                                        currentThinkingStep++
                                        delay(1000)
                                    }

                                    statusMessage = "Analyzing creative parameters with Gemini API..."
                                    val result = GeminiClient.fetchMediaGeneration(
                                        prompt = prompt,
                                        mediaType = selectedMediaType,
                                        durationSeconds = durationSeconds,
                                        aspectRatio = selectedAspectRatio,
                                        stylePreset = selectedStyle,
                                        audioTrack = selectedAudioTrack
                                    )

                                    if (result != null) {
                                        generatedResult = result
                                        displayedThinkingThoughts.add("● SUCCESS: Creation pipeline complete! Loaded ${result.storyboard.size} scenes.")
                                    } else {
                                        displayedThinkingThoughts.add("● WARNING: Model failed. Resolving fallback procedural renders...")
                                        generatedResult = GeminiClient.generateMockResult(prompt, selectedMediaType, durationSeconds, selectedAspectRatio, selectedStyle, selectedAudioTrack)
                                    }

                                    delay(600)
                                    isGenerating = false
                                }
                            },
                            selectedModelEngine = selectedModelEngine,
                            onModelEngineChange = { selectedModelEngine = it }
                        )

                        // Center Viewport Panel: Theater player viewport & Exports
                        CentralTheaterContent(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            selectedMediaType = selectedMediaType,
                            selectedAspectRatio = selectedAspectRatio,
                            selectedStyle = selectedStyle,
                            durationSeconds = durationSeconds,
                            generatedResult = generatedResult,
                            isPlaying = isPlaying,
                            playProgressAnim = playProgressAnim.value,
                            isPlayingChange = { isPlaying = it },
                            currentPlaybackSecs = currentPlaybackSecs,
                            currentActiveScene = currentActiveScene,
                            themeColorAccent = themeColorAccent,
                            waveHeightMutator = waveHeightMutator,
                            liveMarkerAlpha = liveMarkerAlpha,
                            aspectRatios = aspectRatios,
                            context = context,
                            clipboardManager = clipboardManager,
                            copyAlertVisible = copyAlertVisible,
                            onCopyAlertChange = { copyAlertVisible = it },
                            onRefreshClick = {
                                generatedResult = null
                                isPlaying = false
                            },
                            selectedModelEngine = selectedModelEngine,
                            brightnessVal = brightnessVal,
                            onBrightnessChange = { brightnessVal = it },
                            contrastVal = contrastVal,
                            onContrastChange = { contrastVal = it },
                            saturationVal = saturationVal,
                            onSaturationChange = { saturationVal = it },
                            selectedFilter = selectedFilter,
                            onFilterChange = { selectedFilter = it },
                            onAspectRatioChange = { selectedAspectRatio = it }
                        )

                        // Right Sidebar: AI stream, thoughts log or dynamic rendering progress meter
                        RightPanelContent(
                            modifier = Modifier
                                .width(310.dp)
                                .fillMaxHeight()
                                .drawBehind {
                                    // Left vertical divider border-white/10
                                    drawLine(
                                        color = Color(0x1BFFFFFF),
                                        start = Offset(0f, 0f),
                                        end = Offset(0f, size.height),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                },
                            generatedResult = generatedResult,
                            isGenerating = isGenerating,
                            displayedThinkingThoughts = displayedThinkingThoughts,
                            themeColorAccent = themeColorAccent,
                            currentActiveScene = currentActiveScene,
                            selectedMediaType = selectedMediaType,
                            durationSeconds = durationSeconds,
                            playProgressAnim = playProgressAnim.value,
                            onSceneClick = { idx, scene ->
                                if (selectedMediaType == "video") {
                                    isPlaying = false
                                    val progress = idx.toFloat() / (generatedResult?.storyboard?.size ?: 1)
                                    scope.launch {
                                        playProgressAnim.snapTo(progress)
                                        currentPlaybackSecs = progress * durationSeconds
                                        currentActiveScene = scene
                                    }
                                }
                            }
                        )
                    }
                } else {
                    // Mobile Portrait Panel: Scrollable linear structure containing cards
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (!isGenerating && generatedResult == null) {
                            SynthesisPanelContent(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight(),
                                prompt = prompt,
                                onPromptChange = { prompt = it },
                                selectedMediaType = selectedMediaType,
                                onMediaTypeChange = { selectedMediaType = it },
                                durationSeconds = durationSeconds,
                                onDurationChange = { durationSeconds = it },
                                selectedAspectRatio = selectedAspectRatio,
                                onAspectRatioChange = { selectedAspectRatio = it },
                                selectedStyle = selectedStyle,
                                onStyleChange = { selectedStyle = it },
                                styles = styles,
                                aspectRatios = aspectRatios,
                                promptIdeas = promptIdeas,
                                selectedAudioTrack = selectedAudioTrack,
                                onAudioTrackChange = { selectedAudioTrack = it },
                                themeColorAccent = themeColorAccent,
                                isGenerating = isGenerating,
                                onGenerateClick = {
                                    isGenerating = true
                                    currentThinkingStep = 0
                                    displayedThinkingThoughts.clear()
                                    isPlaying = false

                                    scope.launch {
                                        playProgressAnim.snapTo(0f)
                                        val simulatedThoughts = if (selectedModelEngine == "Google Nano Banana") {
                                            listOf(
                                                "● Google Nano Banana: Initializing high-speed conceptual synthesis pipeline...",
                                                "● Banana Engine: Scanning core latency matrices in milliseconds...",
                                                "● Concept Mapper: Projecting dynamic latent vectors for $selectedStyle visualizer...",
                                                "● temporal planner: Designing rapid frame layers at sub-second speeds...",
                                                "● copywriter pipeline: Synthesizing specialized social capture caption stream..."
                                            )
                                        } else {
                                            listOf(
                                                "● Veo 3.1 Director: Scheduling 4K spatial video frames with temporal pacing...",
                                                "● Veo Neural: Constructing $selectedAspectRatio lens distortion maps for cinematic perspective...",
                                                "● Sound Designer: Injecting high-fidelity '$selectedAudioTrack' soundtrack components...",
                                                "● volumetric solver: Rendering hyperrealistic atmospheric particles and lighting...",
                                                "● copywriter pipeline: Formatting optimized high-engagement metadata descriptors..."
                                            )
                                        }

                                        for (thought in simulatedThoughts) {
                                            displayedThinkingThoughts.add(thought)
                                            currentThinkingStep++
                                            delay(1000)
                                        }

                                        statusMessage = "Analyzing creative parameters with Gemini API..."
                                        val result = GeminiClient.fetchMediaGeneration(
                                            prompt = prompt,
                                            mediaType = selectedMediaType,
                                            durationSeconds = durationSeconds,
                                            aspectRatio = selectedAspectRatio,
                                            stylePreset = selectedStyle,
                                            audioTrack = selectedAudioTrack
                                        )

                                        if (result != null) {
                                            generatedResult = result
                                            displayedThinkingThoughts.add("● SUCCESS: Creation pipeline complete! Loaded ${result.storyboard.size} scenes.")
                                        } else {
                                            displayedThinkingThoughts.add("● WARNING: Model failed. Resolving fallback procedural renders...")
                                            generatedResult = GeminiClient.generateMockResult(prompt, selectedMediaType, durationSeconds, selectedAspectRatio, selectedStyle, selectedAudioTrack)
                                        }

                                        delay(600)
                                        isGenerating = false
                                    }
                                },
                                selectedModelEngine = selectedModelEngine,
                                onModelEngineChange = { selectedModelEngine = it }
                            )
                        } else if (isGenerating) {
                            RightPanelContent(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(380.dp),
                                generatedResult = generatedResult,
                                isGenerating = isGenerating,
                                displayedThinkingThoughts = displayedThinkingThoughts,
                                themeColorAccent = themeColorAccent,
                                currentActiveScene = currentActiveScene,
                                selectedMediaType = selectedMediaType,
                                durationSeconds = durationSeconds,
                                playProgressAnim = playProgressAnim.value,
                                onSceneClick = { _, _ -> }
                            )
                        } else {
                            // Generated Output Center for Mobile view
                            Column(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CentralTheaterContent(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .wrapContentHeight(),
                                    selectedMediaType = selectedMediaType,
                                    selectedAspectRatio = selectedAspectRatio,
                                    selectedStyle = selectedStyle,
                                    durationSeconds = durationSeconds,
                                    generatedResult = generatedResult,
                                    isPlaying = isPlaying,
                                    playProgressAnim = playProgressAnim.value,
                                    isPlayingChange = { isPlaying = it },
                                    currentPlaybackSecs = currentPlaybackSecs,
                                    currentActiveScene = currentActiveScene,
                                    themeColorAccent = themeColorAccent,
                                    waveHeightMutator = waveHeightMutator,
                                    liveMarkerAlpha = liveMarkerAlpha,
                                    aspectRatios = aspectRatios,
                                    context = context,
                                    clipboardManager = clipboardManager,
                                    copyAlertVisible = copyAlertVisible,
                                    onCopyAlertChange = { copyAlertVisible = it },
                                    onRefreshClick = {
                                        generatedResult = null
                                        isPlaying = false
                                    },
                                    selectedModelEngine = selectedModelEngine,
                                    brightnessVal = brightnessVal,
                                    onBrightnessChange = { brightnessVal = it },
                                    contrastVal = contrastVal,
                                    onContrastChange = { contrastVal = it },
                                    saturationVal = saturationVal,
                                    onSaturationChange = { saturationVal = it },
                                    selectedFilter = selectedFilter,
                                    onFilterChange = { selectedFilter = it },
                                    onAspectRatioChange = { selectedAspectRatio = it }
                                )

                                RightPanelContent(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .wrapContentHeight()
                                        .padding(vertical = 16.dp),
                                    generatedResult = generatedResult,
                                    isGenerating = isGenerating,
                                    displayedThinkingThoughts = displayedThinkingThoughts,
                                    themeColorAccent = themeColorAccent,
                                    currentActiveScene = currentActiveScene,
                                    selectedMediaType = selectedMediaType,
                                    durationSeconds = durationSeconds,
                                    playProgressAnim = playProgressAnim.value,
                                    onSceneClick = { idx, scene ->
                                        if (selectedMediaType == "video") {
                                            isPlaying = false
                                            val progress = idx.toFloat() / (generatedResult?.storyboard?.size ?: 1)
                                            scope.launch {
                                                playProgressAnim.snapTo(progress)
                                                currentPlaybackSecs = progress * durationSeconds
                                                currentActiveScene = scene
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // --- BOTTOM STATUS BAR FOOTER ---
            BottomStatusBar()
        }
    }
}

// --- SUB-COMPOSABLES REPLICATING THE EDITORIAL THEME ---

@Composable
fun TopNavigationBar(userEmail: String) {
    val userPrefix = userEmail.substringBefore("@")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(Color(0xFF0F0F11))
            .drawBehind {
                // border bottom border-white/10
                drawLine(
                    color = Color(0x1BFFFFFF),
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(48.dp)
        ) {
            Text(
                text = "Cinematography.AI",
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Normal,
                color = Color.White,
                fontSize = 22.sp,
                letterSpacing = (-0.8).sp
            )

            // Desktop tabs style metadata lines
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "STUDIO",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    modifier = Modifier.drawBehind {
                        drawLine(
                            color = Color.White,
                            start = Offset(0f, size.height + 6.dp.toPx()),
                            end = Offset(size.width, size.height + 6.dp.toPx()),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                )
                Text(
                    text = "ARCHIVE",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "NEURAL MODELS",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "SETTINGS",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF3F3F46), Color(0xFFA1A1AA))
                        )
                    )
                    .border(0.5.dp, Color(0x3BFFFFFF), CircleShape)
            )
            Text(
                text = "User.${userPrefix}",
                color = Color.White,
                fontSize = 10.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.sp
            )
        }
    }
}

@Composable
fun SynthesisPanelContent(
    modifier: Modifier = Modifier,
    prompt: String,
    onPromptChange: (String) -> Unit,
    selectedMediaType: String,
    onMediaTypeChange: (String) -> Unit,
    durationSeconds: Int,
    onDurationChange: (Int) -> Unit,
    selectedAspectRatio: String,
    onAspectRatioChange: (String) -> Unit,
    selectedStyle: String,
    onStyleChange: (String) -> Unit,
    styles: List<StylePreset>,
    aspectRatios: List<RatioProfile>,
    promptIdeas: List<String>,
    selectedAudioTrack: String,
    onAudioTrackChange: (String) -> Unit,
    themeColorAccent: Color,
    isGenerating: Boolean,
    onGenerateClick: () -> Unit,
    selectedModelEngine: String,
    onModelEngineChange: (String) -> Unit
) {
    Column(
        modifier = modifier
            .background(Color(0xFF0F0F11))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Text(
            text = "Synthesis",
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            fontSize = 32.sp,
            color = Color.White,
            modifier = Modifier.padding(bottom = 6.dp),
            letterSpacing = (-0.5).sp
        )

        // Neural Synthesis Engine Selector
        Column {
            Text(
                text = "NEURAL SYNTHESIS ENGINE",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = Color.White.copy(alpha = 0.4f),
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(
                    Pair("Veo 3.1 Pro", "Cinematic 4K temporal vectors"),
                    Pair("Google Nano Banana", "Ultra rapid concept mappings")
                ).forEach { model ->
                    val isSelected = selectedModelEngine == model.first
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                1.dp,
                                if (isSelected) Color.White else Color.White.copy(alpha = 0.1f),
                                RoundedCornerShape(4.dp)
                            )
                            .background(
                                if (isSelected) Color.White.copy(alpha = 0.05f) else Color.Transparent,
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { onModelEngineChange(model.first) }
                            .padding(10.dp)
                    ) {
                        Column {
                            Text(
                                text = model.first,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.5f),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Serif,
                                fontStyle = FontStyle.Italic
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = model.second,
                                color = Color.Gray,
                                fontSize = 8.sp,
                                lineHeight = 10.sp
                            )
                        }
                    }
                }
            }
        }

        // 1. Selector Field: Media Type
        Column {
            Text(
                text = "MODE SELECTION",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = Color.White.copy(alpha = 0.4f),
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .background(Color(0xFF0F0F11))
                    .border(1.dp, Color(0x2BFFFFFF))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (selectedMediaType == "video") Color.White else Color.Transparent)
                        .clickable { onMediaTypeChange("video") },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "VIDEO",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = if (selectedMediaType == "video") Color.Black else Color.White.copy(alpha = 0.5f)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (selectedMediaType == "photo") Color.White else Color.Transparent)
                        .clickable { onMediaTypeChange("photo") },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "PHOTO",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = if (selectedMediaType == "photo") Color.Black else Color.White.copy(alpha = 0.5f)
                    )
                }
            }
        }

        // 2. Custom Duration Selector (Only for Video format)
        if (selectedMediaType == "video") {
            Column {
                Text(
                    text = "TEMPORAL DURATION",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    color = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A0A0B))
                        .border(1.dp, Color(0x1BFFFFFF))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${String.format("%02d", durationSeconds)}.00s",
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 24.sp,
                        color = Color.White,
                        letterSpacing = (-0.5).sp
                    )
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF1F1F23))
                            .border(1.dp, Color(0x1BFFFFFF))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "FIXED",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = 1.2.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = durationSeconds.toFloat(),
                    onValueChange = { onDurationChange(it.toInt()) },
                    valueRange = 5f..30f,
                    steps = 25,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color(0x2BFFFFFF),
                        inactiveTickColor = Color.Transparent,
                        activeTickColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth().height(20.dp)
                )
            }
        }

        // 3. Aspect Ratio profile Configuration
        Column {
            Text(
                text = "ASPECT RATIO PROFILE",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = Color.White.copy(alpha = 0.4f),
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                aspectRatios.forEach { ratio ->
                    val isSelected = selectedAspectRatio == ratio.id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                1.dp,
                                if (isSelected) Color.White else Color(0x1BFFFFFF)
                            )
                            .background(if (isSelected) Color(0xFF141416) else Color(0xFF070708))
                            .clickable { onAspectRatioChange(ratio.id) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = ratio.id,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.5f),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = (-0.5).sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = ratio.label.substringAfter(" ").uppercase(),
                                color = if (isSelected) Color.White.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.3f),
                                fontSize = 7.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 4. Style presets selector
        Column {
            Text(
                text = "AESTHETIC STYLE FILTER",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = Color.White.copy(alpha = 0.4f),
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                styles.forEach { style ->
                    val isSelected = selectedStyle == style.id
                    Box(
                        modifier = Modifier
                            .background(if (isSelected) Color.White.copy(alpha = 0.12f) else Color(0xFF070708))
                            .border(
                                1.dp,
                                if (isSelected) Color.White else Color(0x1BFFFFFF)
                            )
                            .clickable { onStyleChange(style.id) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(Color(android.graphics.Color.parseColor(style.sampleColorHex)), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = style.name.uppercase(),
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.6f),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
            }
        }

        // 5. Soundtrack presets selection (only for video format)
        if (selectedMediaType == "video") {
            Column {
                Text(
                    text = "AESTHETIC SOUNDTRACK SUGGESTION",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    color = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    listOf("Synthwave Pulse", "Lo-Fi Chill", "Cinematic Strings", "Cyberbeats", "None").forEach { track ->
                        val isSelected = selectedAudioTrack == track
                        Box(
                            modifier = Modifier
                                .background(if (isSelected) Color.White.copy(alpha = 0.12f) else Color(0xFF070708))
                                .border(
                                    1.dp,
                                    if (isSelected) Color.White else Color(0x1BFFFFFF)
                                )
                                .clickable { onAudioTrackChange(track) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = track.uppercase(),
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.6f),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
            }
        }

        // 6. Primary Visual Prompt Input Field
        Column {
            Text(
                text = "VISUAL PROMPT",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = Color.White.copy(alpha = 0.4f),
                modifier = Modifier.padding(bottom = 8.dp)
            )

            OutlinedTextField(
                value = prompt,
                onValueChange = onPromptChange,
                placeholder = {
                    Text(
                        text = "Describe the dream...",
                        color = Color.White.copy(alpha = 0.3f),
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic,
                        fontFamily = FontFamily.Serif
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp),
                shape = RoundedCornerShape(0.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White.copy(alpha = 0.9f),
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color(0x1BFFFFFF),
                    focusedContainerColor = Color(0xFF050505),
                    unfocusedContainerColor = Color(0xFF050505)
                ),
                textStyle = LocalTextStyle.current.copy(
                    fontStyle = FontStyle.Italic,
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                maxLines = 4
            )

            // Dynamic Prompt pre-filled suggestions
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                promptIdeas.forEach { idea ->
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF141416))
                            .border(0.5.dp, Color(0x1BFFFFFF))
                            .clickable { onPromptChange(idea) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = idea,
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 7. Action trigger generate button
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onGenerateClick,
            enabled = !isGenerating,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
                disabledContainerColor = Color(0x3BFFFFFF),
                disabledContentColor = Color.White.copy(alpha = 0.4f)
            ),
            shape = RoundedCornerShape(0.dp)
        ) {
            Text(
                text = "Generate Sequence",
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp
            )
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun CentralTheaterContent(
    modifier: Modifier = Modifier,
    selectedMediaType: String,
    selectedAspectRatio: String,
    selectedStyle: String,
    durationSeconds: Int,
    generatedResult: MediaGenerationResult?,
    isPlaying: Boolean,
    playProgressAnim: Float,
    isPlayingChange: (Boolean) -> Unit,
    currentPlaybackSecs: Float,
    currentActiveScene: StoryboardScene?,
    themeColorAccent: Color,
    waveHeightMutator: Float,
    liveMarkerAlpha: Float,
    aspectRatios: List<RatioProfile>,
    context: Context,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager,
    copyAlertVisible: Boolean,
    onCopyAlertChange: (Boolean) -> Unit,
    onRefreshClick: () -> Unit,
    selectedModelEngine: String,
    brightnessVal: Float,
    onBrightnessChange: (Float) -> Unit,
    contrastVal: Float,
    onContrastChange: (Float) -> Unit,
    saturationVal: Float,
    onSaturationChange: (Float) -> Unit,
    selectedFilter: String,
    onFilterChange: (String) -> Unit,
    onAspectRatioChange: (String) -> Unit
) {
    Column(
        modifier = modifier
            .background(Color(0xFF050505)) // Beautiful core dark preview stage
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Live viewport header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .alpha(liveMarkerAlpha)
                        .background(Color(0xFFDC2626), CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "LIVE VIEWPORT // 4K RENDER",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.4f),
                    letterSpacing = 2.sp
                )
            }

            if (generatedResult != null) {
                IconButton(
                    onClick = onRefreshClick,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reset Setup",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Viewport Stage box container
        val ratioProfile = aspectRatios.find { it.id == selectedAspectRatio } ?: aspectRatios[0]
        
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratioProfile.widthRatio / ratioProfile.heightRatio)
                .background(Color(0xFF0F0F12))
                .border(1.dp, Color(0x1BFFFFFF))
                .padding(1.dp)
                .drawWithContent {
                    drawIntoCanvas { canvas ->
                        val paint = Paint().apply {
                            colorFilter = ColorFilter.colorMatrix(
                                calculateColorMatrix(brightnessVal, contrastVal, saturationVal, selectedFilter)
                            )
                        }
                        canvas.withSaveLayer(size.toRect(), paint) {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
        ) {
            if (generatedResult != null) {
                // Procedural canvas visuals synced with playState
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                ) {
                    val canvasWidth = size.width
                    val canvasHeight = size.height

                    // Ambient background gradient
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                themeColorAccent.copy(alpha = 0.12f),
                                Color(0xFF050506)
                            )
                        )
                    )

                    // Draw atmospheric aesthetic indicators
                    when (selectedStyle) {
                        "Cyberpunk" -> {
                            val numLines = 14
                            for (i in 0 until numLines) {
                                val x = (canvasWidth / numLines) * i + (playProgressAnim * 280f) % (canvasWidth / numLines)
                                val y = (playProgressAnim * canvasHeight + (i * 160)) % canvasHeight
                                drawLine(
                                    color = themeColorAccent.copy(alpha = 0.5f),
                                    start = Offset(x, y),
                                    end = Offset(x, y + 45f),
                                    strokeWidth = 1.5.dp.toPx()
                                )
                            }
                            drawCircle(
                                color = themeColorAccent.copy(alpha = 0.06f),
                                radius = 130.dp.toPx(),
                                center = Offset(canvasWidth / 2f, canvasHeight / 2f)
                            )
                        }
                        "Retro Synthwave" -> {
                            val horizonY = canvasHeight * 0.65f
                            // Sun
                            drawCircle(
                                color = Color(0xFFFF5252).copy(alpha = 0.75f),
                                radius = 75.dp.toPx(),
                                center = Offset(canvasWidth / 2f, horizonY - 10f)
                            )
                            // Sun stripes
                            for (i in 0..6) {
                                val divideY = horizonY - 50f + (i * 12f)
                                if (divideY < horizonY) {
                                    drawLine(
                                        color = Color(0xFF0F0F12),
                                        start = Offset(0f, divideY),
                                        end = Offset(canvasWidth, divideY),
                                        strokeWidth = 3.dp.toPx()
                                    )
                                }
                            }
                            // Horizon border
                            drawLine(
                                color = themeColorAccent.copy(alpha = 0.4f),
                                start = Offset(0f, horizonY),
                                end = Offset(canvasWidth, horizonY),
                                strokeWidth = 2.dp.toPx()
                            )
                            // Perspective grid
                            val gridsCount = 12
                            for (i in 0..gridsCount) {
                                val bX = (canvasWidth / gridsCount) * i
                                val tX = (canvasWidth * 0.25f) + (i * (canvasWidth * 0.5f / gridsCount))
                                drawLine(
                                    color = themeColorAccent.copy(alpha = 0.25f),
                                    start = Offset(tX, horizonY),
                                    end = Offset(bX, canvasHeight),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        }
                        "Anime" -> {
                            val swirls = 5
                            for (i in 0 until swirls) {
                                val path = Path()
                                val yBase = (canvasHeight / swirls) * i + 60f
                                path.moveTo(-50f, yBase)
                                path.cubicTo(
                                    canvasWidth * 0.35f, yBase - 50f,
                                    canvasWidth * 0.7f, yBase + 60f,
                                    canvasWidth + 50f, yBase
                                )
                                drawPath(
                                    path = path,
                                    color = themeColorAccent.copy(alpha = 0.4f),
                                    style = Stroke(
                                        width = 1.5.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(15f, 15f), playProgressAnim * 120f)
                                    )
                                )
                            }
                        }
                        "Cinematic" -> {
                            val fX = canvasWidth * 0.4f + (playProgressAnim * 100f)
                            val fY = canvasHeight * 0.4f
                            drawCircle(
                                color = Color(0xFFFFD54F).copy(alpha = 0.15f),
                                radius = 90.dp.toPx(),
                                center = Offset(fX, fY)
                            )
                            drawCircle(
                                color = themeColorAccent.copy(alpha = 0.1f),
                                radius = 140.dp.toPx(),
                                center = Offset(fX + 45f, fY - 30f)
                            )
                        }
                        "Watercolor" -> {
                            drawCircle(
                                color = themeColorAccent.copy(alpha = 0.18f),
                                radius = (120.dp.toPx() + playProgressAnim * 30f),
                                center = Offset(canvasWidth * 0.5f, canvasHeight * 0.5f)
                            )
                            drawCircle(
                                color = Color(0xFFF3A01C).copy(alpha = 0.12f),
                                radius = (90.dp.toPx() - playProgressAnim * 15f),
                                center = Offset(canvasWidth * 0.4f, canvasHeight * 0.45f)
                            )
                        }
                        else -> {
                            val sizeSq = 180f + (playProgressAnim * 60f)
                            val cX = canvasWidth / 2f
                            val cY = canvasHeight / 2f
                            drawRect(
                                color = themeColorAccent.copy(alpha = 0.35f),
                                topLeft = Offset(cX - sizeSq / 2f, cY - sizeSq / 2f),
                                size = Size(sizeSq, sizeSq),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                    }
                }

                // Centered large high-fashion title watermark "Aether"
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = generatedResult.title.takeIf { it.isNotBlank() } ?: "AETHER",
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.12f),
                        textAlign = TextAlign.Center,
                        letterSpacing = (-1.5).sp
                    )
                }

                // Subtitles overlay on bottom center
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                            )
                        )
                        .padding(vertical = 14.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AnimatedContent(
                        targetState = currentActiveScene,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) with fadeOut(animationSpec = tween(220))
                        },
                        label = "activeSceneTranslation"
                    ) { scene ->
                        if (scene != null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "[ ${scene.timeCode} ]",
                                    color = Color.White.copy(alpha = 0.4f),
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = scene.subtitle,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 17.sp,
                                    fontStyle = FontStyle.Italic,
                                    fontFamily = FontFamily.Serif
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "MOVE: ${scene.cameraMovement.uppercase()}",
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        } else {
                            Text(
                                text = "Press active play controller to compile storyboard visualizer...",
                                color = Color.White.copy(alpha = 0.4f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Frame indicators & metadata counters overlays
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.align(Alignment.TopStart),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .alpha(liveMarkerAlpha)
                                .background(Color(0xFFDC2626), CircleShape)
                        )
                        Text(
                            text = "LIVE VIEWPORT // ENGINE: ${selectedModelEngine.uppercase()} // STYLE: ${selectedStyle.uppercase()} // ASPECT: $selectedAspectRatio",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.sp
                        )
                    }

                    // Cinematic frame data
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "FRM: 0${(playProgressAnim * 899).toInt() + 100}",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "ISO: 400",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "LEN: 35MM",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    // Bottom timer tracker
                    Text(
                        text = "00:00:${String.format("%02d", currentPlaybackSecs.toInt())} / 00:00:${durationSeconds}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 74.dp) // Offset above subtitles card
                    )
                }
            } else {
                // Standby placeholder
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Aether",
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color.White.copy(alpha = 0.08f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "STUDIO RENDER ENGINE DEPLOYED // COMPILER WAITING",
                            fontSize = 9.sp,
                            color = Color.White.copy(alpha = 0.4f),
                            letterSpacing = 2.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Seek progress and controller operators
        if (generatedResult != null) {
            Spacer(modifier = Modifier.height(16.dp))

            // Thin delicate linear timeline tracker
            val totalSecs = if (selectedMediaType == "video") durationSeconds else 5
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "0:${String.format("%02d", currentPlaybackSecs.toInt())}",
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp)
                        .height(2.dp)
                        .background(Color(0x1BFFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(playProgressAnim)
                            .fillMaxHeight()
                            .background(Color.White)
                    )
                }

                Text(
                    text = "0:${String.format("%02d", totalSecs)}",
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Control & sound indicator panel
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { isPlayingChange(!isPlaying) },
                        modifier = Modifier
                            .background(Color.White, CircleShape)
                            .size(40.dp)
                    ) {
                        if (isPlaying) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.size(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.fillMaxHeight().width(3.dp).background(Color.Black))
                                Box(modifier = Modifier.fillMaxHeight().width(3.dp).background(Color.Black))
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Play Storyboard",
                                tint = Color.Black,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    // Audio visualizer bars
                    if (isPlaying && selectedMediaType == "video") {
                        Row(
                            modifier = Modifier.height(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(0.4f, 0.8f, 0.5f, 1f, 0.6f, 0.9f, 0.3f, 0.7f).forEach { scale ->
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .fillMaxHeight(scale * waveHeightMutator)
                                        .background(Color.White)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = generatedResult.soundtrackSuggestion.uppercase(),
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.sp
                        )
                    }
                }

                // Resolution watermark
                Text(
                    text = "RESERVED STATUS: 4K HIGH COMPILATION",
                    color = Color.White.copy(alpha = 0.25f),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }

            // --- Advanced Editorial Post-Production Controls ---
            Spacer(modifier = Modifier.height(24.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0C0C0E))
                    .border(1.dp, Color(0x11FFFFFF))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Title Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Post-Production Grading",
                                fontFamily = FontFamily.Serif,
                                fontStyle = FontStyle.Italic,
                                fontSize = 16.sp,
                                color = Color.White
                            )
                            Text(
                                text = "REAL-TIME COLOR MATRIX CORRECTIONS & ARTISTIC LUTS",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = Color.White.copy(alpha = 0.35f),
                                letterSpacing = 1.sp
                            )
                        }
                        
                        // Small reset button
                        Text(
                            text = "RESET MATRIX",
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier
                                .border(1.dp, Color(0x21FFFFFF), RoundedCornerShape(2.dp))
                                .clickable {
                                    onBrightnessChange(1.0f)
                                    onContrastChange(1.0f)
                                    onSaturationChange(1.0f)
                                    onFilterChange("Original")
                                }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x11FFFFFF))
                    )

                    // 1. Live Aspect Ratio Overrides
                    Column {
                        Text(
                            text = "ASPECT RATIO OVERRIDE",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Pair("landscape", "16:9 Cinema"),
                                Pair("square", "1:1 Square"),
                                Pair("portrait", "9:16 Vertical")
                            ).forEach { pair ->
                                val isOverriding = selectedAspectRatio == pair.first
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .border(
                                            1.dp,
                                            if (isOverriding) Color.White else Color.White.copy(alpha = 0.1f),
                                            RoundedCornerShape(3.dp)
                                        )
                                        .background(
                                            if (isOverriding) Color.White.copy(alpha = 0.05f) else Color.Transparent
                                        )
                                        .clickable { onAspectRatioChange(pair.first) }
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = pair.second.uppercase(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isOverriding) Color.White else Color.White.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                    }

                    // 2. Sliders Block
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Brightness
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "BRIGHTNESS",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color.White.copy(alpha = 0.5f)
                                )
                                Text(
                                    text = "${String.format("%.2f", brightnessVal)}x",
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            }
                            Slider(
                                value = brightnessVal,
                                onValueChange = onBrightnessChange,
                                valueRange = 0.5f..1.8f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color(0x1BFFFFFF)
                                )
                            )
                        }

                        // Contrast
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "CONTRAST",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color.White.copy(alpha = 0.5f)
                                )
                                Text(
                                    text = "${String.format("%.2f", contrastVal)}x",
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            }
                            Slider(
                                value = contrastVal,
                                onValueChange = onContrastChange,
                                valueRange = 0.5f..1.8f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color(0x1BFFFFFF)
                                )
                            )
                        }

                        // Saturation
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "SATURATION",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color.White.copy(alpha = 0.5f)
                                )
                                Text(
                                    text = "${String.format("%.2f", saturationVal)}x",
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            }
                            Slider(
                                value = saturationVal,
                                onValueChange = onSaturationChange,
                                valueRange = 0.0f..2.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color(0x1BFFFFFF)
                                )
                            )
                        }
                    }

                    // 3. Choice of Creative LUT Filters
                    Column {
                        Text(
                            text = "CREATIVE HIGH-FASHION LUTS",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Pair("Original", "Rec709 color spectrum"),
                                Pair("Vintage Kodak", "Classic high-contrast warm tint"),
                                Pair("Monochrome", "Surgical high contrast B&W"),
                                Pair("Warm Editorial", "Glamour magazine cream highlights"),
                                Pair("Cool Cinematic", "Teal shadows high dynamic movie vibe"),
                                Pair("Sepia Noir", "Deep romantic gold monochrome")
                            ).forEach { filter ->
                                val isSelected = selectedFilter == filter.first
                                Box(
                                    modifier = Modifier
                                        .border(
                                            1.dp,
                                            if (isSelected) Color.White else Color.White.copy(alpha = 0.1f),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .background(
                                            if (isSelected) Color.White.copy(alpha = 0.08f) else Color.Transparent,
                                            RoundedCornerShape(4.dp)
                                        )
                                        .clickable { onFilterChange(filter.first) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Column(horizontalAlignment = Alignment.Start) {
                                        Text(
                                            text = filter.first,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.5f),
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontStyle = FontStyle.Italic
                                        )
                                        Text(
                                            text = filter.second,
                                            color = Color.Gray,
                                            fontSize = 7.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // High fashion Export Buttons
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf(
                    Pair("REELS", "Save 9:16 portrait Reel format"),
                    Pair("TIKTOK", "Sync video sequence with TikTok meta vectors"),
                    Pair("4K MASTER", "Compile uncompressed high-resolution master")
                ).forEach { option ->
                    Button(
                        onClick = {
                            val shareIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_SUBJECT, generatedResult.title)
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "🎬 Cinematography.AI visual sequence: '${generatedResult.title}' designed for ${option.first}!\n\n" +
                                            generatedResult.viralCaption + "\n\n" + generatedResult.suggestedHashtags
                                )
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Save sequence to ${option.first}"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .border(1.dp, Color(0x3BFFFFFF), RoundedCornerShape(20.dp)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Export to ${option.first}",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Viral caption copy section styled elegantly
            Spacer(modifier = Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F0F12))
                    .border(1.dp, Color(0x1BFFFFFF))
                    .padding(14.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "NEURAL CAPTION VECTOR",
                            fontSize = 8.sp,
                            color = Color.White.copy(alpha = 0.4f),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        )

                        IconButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(generatedResult.viralCaption + "\n\n" + generatedResult.suggestedHashtags))
                                onCopyAlertChange(true)
                                Toast.makeText(context, "Copied viral caption layout!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Copy text logs",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = generatedResult.viralCaption,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontStyle = FontStyle.Italic,
                        fontFamily = FontFamily.Serif
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = generatedResult.suggestedHashtags,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.5.sp
                    )

                    // Compact dynamic overlay validation toast
                    AnimatedVisibility(visible = copyAlertVisible) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .background(Color(0xFF142417))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Synced",
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "SYSTEM COPY COMPILATION SYNCED",
                                color = Color(0xFF34D399),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RightPanelContent(
    modifier: Modifier = Modifier,
    generatedResult: MediaGenerationResult?,
    isGenerating: Boolean,
    displayedThinkingThoughts: List<String>,
    themeColorAccent: Color,
    currentActiveScene: StoryboardScene?,
    selectedMediaType: String,
    durationSeconds: Int,
    playProgressAnim: Float,
    onSceneClick: (Int, StoryboardScene) -> Unit
) {
    Column(
        modifier = modifier
            .background(Color(0xFF0F0F11))
            .padding(24.dp)
    ) {
        if (isGenerating) {
            // Live compiling stream panel
            Text(
                text = "NEURAL COGNITIVE STREAM",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                color = Color.White.copy(alpha = 0.3f),
                modifier = Modifier.padding(bottom = 20.dp)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                displayedThinkingThoughts.forEach { thought ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        pQuoteText(text = thought)
                        Text(
                            text = if (thought.contains("SUCCESS")) "Just now — Optimization System" else "Composing — Synthesis Pipeline",
                            color = Color.White.copy(alpha = 0.3f),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.padding(start = 14.dp)
                        )
                    }
                }
            }

            // Compact Rendering percentage bar matching compilation metric
            val percentVal = if (displayedThinkingThoughts.size >= 5) 92 else displayedThinkingThoughts.size * 18
            Column(
                modifier = Modifier
                    .height(64.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NEURAL DIRECTORY PROCESSING",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "$percentVal%",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color(0x1BFFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(percentVal / 100f)
                            .fillMaxHeight()
                            .background(Color.White)
                    )
                }
            }
        } else if (generatedResult != null) {
            // Narrative Storyboard compilation steps
            Text(
                text = "NEURAL STREAM & STORYBOARD",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                color = Color.White.copy(alpha = 0.3f),
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // Dynamic Scroll of story board nodes
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                generatedResult.storyboard.forEachIndexed { index, scene ->
                    val isActive = currentActiveScene?.timeCode == scene.timeCode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                if (isActive) {
                                    // Highlight accent left quote border
                                    drawLine(
                                        color = Color.White,
                                        start = Offset(0f, 0f),
                                        end = Offset(0f, size.height),
                                        strokeWidth = 2.dp.toPx()
                                    )
                                }
                            }
                            .clickable { onSceneClick(index, scene) }
                            .padding(
                                start = if (isActive) 12.dp else 10.dp,
                                top = 2.dp,
                                bottom = 2.dp
                            ),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "SCENE 0${index + 1} — ${scene.timeCode}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.4f),
                                    letterSpacing = 1.sp
                                )
                                if (scene.audioEffect.isNotBlank()) {
                                    Text(
                                        text = scene.audioEffect.uppercase(),
                                        fontSize = 8.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color.White.copy(alpha = 0.3f)
                                    )
                                }
                            }
                            Text(
                                text = scene.visualDescription,
                                color = if (isActive) Color.White else Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontStyle = FontStyle.Italic,
                                fontFamily = FontFamily.Serif
                            )
                        }
                    }
                }

                // AI Director Thought Log
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "AI DIRECTOR COMPILER MATRIX",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF070708))
                        .border(1.dp, Color(0x1BFFFFFF))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    generatedResult.aiThoughts.forEachIndexed { i, thought ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "CORE_${i}:",
                                color = themeColorAccent,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = thought,
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontStyle = FontStyle.Italic,
                                fontFamily = FontFamily.Serif
                            )
                        }
                    }
                }
            }

            // Fixed progress indicator at finished block
            Column(
                modifier = Modifier
                    .height(64.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RENDERING PROCESS METRICS",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "100%",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0x1BFFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(1.0f)
                            .fillMaxHeight()
                            .background(Color.White)
                    )
                }
            }
        } else {
            // Idle Stream state
            Text(
                text = "NEURAL COGNITIVE STREAM",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                color = Color.White.copy(alpha = 0.3f),
                modifier = Modifier.padding(bottom = 16.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Awaiting compilation trigger... Configure active parameters inside Left aside pane.",
                    color = Color.White.copy(alpha = 0.3f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
fun pQuoteText(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                // border-l-2
                drawLine(
                    color = Color(0x3BFFFFFF),
                    start = Offset(0f, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = 2.dp.toPx()
                )
            }
            .padding(start = 14.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Text(
            text = "\"${text.substringAfter("● ").substringAfter(": ")}\"",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontStyle = FontStyle.Italic,
            fontFamily = FontFamily.Serif
        )
    }
}

@Composable
fun BottomStatusBar() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .background(Color(0xFF0A0A0A)) // dark black status bottom bar
            .drawBehind {
                // border top
                drawLine(
                    color = Color(0x1BFFFFFF),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Engine: V-Neural 4.2 // Stability 0.98",
            color = Color.White.copy(alpha = 0.4f),
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
            fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(
                text = "GPU Load: 82%",
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Latency: 12ms",
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Cloud Sync: Active",
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// Utility mathematical color transformation engine mapped on Jetpack Compose ColorMatrix
fun calculateColorMatrix(
    brightness: Float,
    contrast: Float,
    saturation: Float,
    filter: String
): ColorMatrix {
    val matrix = ColorMatrix()
    
    // Start with predefined artistic lookup structures
    when (filter) {
        "Vintage Kodak" -> {
            // High fashion warm sepia-amber lookup
            matrix.setToScale(1.15f, 0.98f, 0.84f, 1.0f)
        }
        "Monochrome" -> {
            // Perfect human luminance gray coefficients
            val r = 0.299f
            val g = 0.587f
            val b = 0.114f
            matrix.set(
                ColorMatrix(
                    floatArrayOf(
                        r, g, b, 0f, 0f,
                        r, g, b, 0f, 0f,
                        r, g, b, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        "Warm Editorial" -> {
            // Cream undertones, highlight silver tones
            matrix.setToScale(1.12f, 1.04f, 0.90f, 1.0f)
        }
        "Cool Cinematic" -> {
            // Modern cyan-blue teal shadow palette
            matrix.setToScale(0.88f, 1.02f, 1.18f, 1.0f)
        }
        "Sepia Noir" -> {
            // Historic master sepia values
            matrix.set(
                ColorMatrix(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        else -> {
            matrix.reset()
        }
    }

    // Apply brightness multiply filter
    if (brightness != 1.0f) {
        val bMat = ColorMatrix().apply { setToScale(brightness, brightness, brightness, 1.0f) }
        matrix.timesAssign(bMat)
    }

    // Apply saturation blend matrix
    if (saturation != 1.0f) {
        val sMat = ColorMatrix().apply { setToSaturation(saturation) }
        matrix.timesAssign(sMat)
    }

    // Apply contrast curves
    if (contrast != 1.0f) {
        val t = 0.5f * (1.0f - contrast)
        val cMat = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, t,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.timesAssign(cMat)
    }

    return matrix
}

