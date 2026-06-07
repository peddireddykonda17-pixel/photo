package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// --- Response Models ---

data class StoryboardScene(
    @Json(name = "timeCode") val timeCode: String,
    @Json(name = "visualDescription") val visualDescription: String,
    @Json(name = "cameraMovement") val cameraMovement: String,
    @Json(name = "audioEffect") val audioEffect: String,
    @Json(name = "subtitle") val subtitle: String
)

data class MediaGenerationResult(
    @Json(name = "title") val title: String,
    @Json(name = "prompt_used") val promptUsed: String,
    @Json(name = "ai_thoughts") val aiThoughts: List<String>,
    @Json(name = "storyboard") val storyboard: List<StoryboardScene>,
    @Json(name = "soundtrack_suggestion") val soundtrackSuggestion: String,
    @Json(name = "suggested_hashtags") val suggestedHashtags: String,
    @Json(name = "viral_caption") val viralCaption: String,
    @Json(name = "primary_color_hex") val primaryColorHex: String?,
    @Json(name = "secondary_color_hex") val secondaryColorHex: String?
)

// --- Gemini API Specific Models ---

data class GeminiPart(
    @Json(name = "text") val text: String
)

data class GeminiContent(
    @Json(name = "parts") val parts: List<GeminiPart>
)

data class PropertySchema(
    @Json(name = "type") val type: String,
    @Json(name = "description") val description: String? = null,
    @Json(name = "items") val items: PropertySchema? = null,
    @Json(name = "properties") val properties: Map<String, PropertySchema>? = null,
    @Json(name = "required") val required: List<String>? = null
)

data class SchemaResponse(
    @Json(name = "type") val type: String,
    @Json(name = "properties") val properties: Map<String, PropertySchema>,
    @Json(name = "required") val required: List<String>
)

data class Configuration(
    @Json(name = "responseMimeType") val responseMimeType: String,
    @Json(name = "responseSchema") val responseSchema: SchemaResponse
)

data class GeminiRequestPayload(
    @Json(name = "contents") val contents: List<GeminiContent>,
    @Json(name = "generationConfig") val generationConfig: Configuration
)

data class GeminiCandidatePart(
    @Json(name = "text") val text: String?
)

data class GeminiCandidateContent(
    @Json(name = "parts") val parts: List<GeminiCandidatePart>
)

data class GeminiCandidate(
    @Json(name = "content") val content: GeminiCandidateContent
)

data class GeminiResponsePayload(
    @Json(name = "candidates") val candidates: List<GeminiCandidate>?
)

// --- Retrofit API Interface ---

interface GeminiApiService {
    @POST("v1beta/models/gemini-2.5-flash:generateContent")
    suspend fun generateMediaMetadata(
        @Query("key") apiKey: String,
        @Body payload: GeminiRequestPayload
    ): Response<GeminiResponsePayload>
}

// --- Singleton Client Creator ---

object GeminiClient {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        OkHttpClient.Builder()
            .connectTimeout(45, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "aistudio-build")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    val apiService: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApiService::class.java)
    }

    /**
     * Sends a request to Gemini 2.5 Flash with structured JSON schema
     * to obtain AI media generation steps, thoughts, storyboards, and export details.
     */
    suspend fun fetchMediaGeneration(
        prompt: String,
        mediaType: String, // "video" or "photo"
        durationSeconds: Int, // e.g., 30, 15, 10, 5
        aspectRatio: String, // "9:16", "1px", "16:9"
        stylePreset: String, // "Cinematic", "Anime", "3D Render", etc.
        audioTrack: String // "Synthwave Pulse", "Retro Beats", etc.
    ): MediaGenerationResult? {
        val apiKey = com.example.BuildConfig.GEMINI_API_KEY
        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            // No valid API key provided yet, return fallback mock
            return generateMockResult(prompt, mediaType, durationSeconds, aspectRatio, stylePreset, audioTrack)
        }

        val promptDescriptor = if (mediaType == "video") {
            "a highly engaging $durationSeconds-second video presentation with aspect ratio $aspectRatio in $stylePreset style with $audioTrack soundtrack support"
        } else {
            "a high-detail $stylePreset style photo with aspect ratio $aspectRatio"
        }

        val systemInstruction = """
            You are an advanced creative AI director, cinematic designer, and social media trendsetter.
            The user wants to generate AI content based on: '$prompt'. Title it creatively.
            This media is $promptDescriptor.
            
            Provide a deep thinking process showing your 'ai_thoughts' step-by-step (approx 4-6 robust thoughts).
            Format:
            1. 'Analyzing atmospheric elements and lighting parameters...'
            2. 'Determining frame ratios for $aspectRatio...'
            3. 'Calculating keyframe pacing and duration vectors to fill exactly $durationSeconds seconds...'
            4. 'Synthesizing creative subtitles...'
            
            Based on the duration ($durationSeconds seconds), partition the video into appropriate storyboard scene segments. 
            For e.g., if duration is 30s, do 6 scenes of 5 seconds each, or 5 scenes of 6 seconds.
            If duration is 5s, do 1 or 2 scenes.
            If mediaType is photo, provide exactly 1 scenic storyboard block with timeCode 'Static'.
            For each scene inside the storyboard, define:
            - timeCode: e.g. '0:00 - 0:05'
            - visualDescription: High-quality visual depiction of what is playing.
            - cameraMovement: specific motion e.g., 'Dynamic orbital sweep', 'Slow macro tilt', 'Infinite zoom'.
            - audioEffect: synchronized beat or effect prompt matching $audioTrack.
            - subtitle: suitable high-engagement voiceover or subtitle text overlay.
            
            Also suggest matching color hex codes in 'primary_color_hex' and 'secondary_color_hex' that fit the prompt and preset style mood (e.g. neon colors for cyberpunk, warm bronze for cinematic).
            
            Then write a high-converting social media caption starting with viral hooks, followed by suggested hashtags (e.g., #AIArt #Cinematic #TikTokTech).
        """.trimIndent()

        val jsonPayload = GeminiRequestPayload(
            contents = listOf(
                GeminiContent(
                    parts = listOf(
                        GeminiPart(text = "Prompt: $prompt\nStyle: $stylePreset\nFormat: $mediaType\nDuration: $durationSeconds seconds\nRatio: $aspectRatio")
                    )
                )
            ),
            generationConfig = Configuration(
                responseMimeType = "application/json",
                responseSchema = SchemaResponse(
                    type = "OBJECT",
                    required = listOf(
                        "title", "prompt_used", "ai_thoughts", "storyboard",
                        "soundtrack_suggestion", "suggested_hashtags", "viral_caption"
                    ),
                    properties = mapOf(
                        "title" to PropertySchema(type = "STRING", description = "Creative catchy visual title"),
                        "prompt_used" to PropertySchema(type = "STRING", description = "Final highly precise engineering style prompt"),
                        "soundtrack_suggestion" to PropertySchema(type = "STRING", description = "Soundtrack sound style recommendation"),
                        "suggested_hashtags" to PropertySchema(type = "STRING", description = "Hashtags separated by spaces"),
                        "viral_caption" to PropertySchema(type = "STRING", description = "Ready-to-copy highly viral description"),
                        "primary_color_hex" to PropertySchema(type = "STRING", description = "Primary accent color hex (e.g. #FF007F) representing this media's style"),
                        "secondary_color_hex" to PropertySchema(type = "STRING", description = "Secondary color hex (e.g. #00FFFF)"),
                        "ai_thoughts" to PropertySchema(
                            type = "ARRAY",
                            description = "Step-by-step AI Creative Director thinking process",
                            items = PropertySchema(type = "STRING")
                        ),
                        "storyboard" to PropertySchema(
                            type = "ARRAY",
                            description = "Timeline segments partitioning the exact requested duration",
                            items = PropertySchema(
                                type = "OBJECT",
                                required = listOf("timeCode", "visualDescription", "cameraMovement", "audioEffect", "subtitle"),
                                properties = mapOf(
                                    "timeCode" to PropertySchema(type = "STRING", description = "Start and end time e.g., 0:00 - 0:05"),
                                    "visualDescription" to PropertySchema(type = "STRING", description = "Detailed description of the visuals"),
                                    "cameraMovement" to PropertySchema(type = "STRING", description = "Specific camera direction, glide or tilt"),
                                    "audioEffect" to PropertySchema(type = "STRING", description = "Background sound effects or tempo sync cues"),
                                    "subtitle" to PropertySchema(type = "STRING", description = "Active dialogue, narration or caption overlay")
                                )
                            )
                        )
                    )
                )
            )
        )

        return try {
            val response = apiService.generateMediaMetadata(apiKey, jsonPayload)
            if (response.isSuccessful) {
                val responseBody = response.body()
                val textResponse = responseBody?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!textResponse.isNullOrBlank()) {
                    // Parse text response using Moshi
                    moshi.adapter(MediaGenerationResult::class.java).fromJson(textResponse)
                } else {
                    generateMockResult(prompt, mediaType, durationSeconds, aspectRatio, stylePreset, audioTrack)
                }
            } else {
                generateMockResult(prompt, mediaType, durationSeconds, aspectRatio, stylePreset, audioTrack)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            generateMockResult(prompt, mediaType, durationSeconds, aspectRatio, stylePreset, audioTrack)
        }
    }

    /**
     * Generates extremely detailed, highly customizable mock results in case of connection failure,
     * timeout, or missing/invalid API key. This satisfies the offline/fallbacks design principle 
     * while preserving rich interactivity.
     */
    fun generateMockResult(
        prompt: String,
        mediaType: String,
        durationSeconds: Int,
        aspectRatio: String,
        stylePreset: String,
        audioTrack: String
    ): MediaGenerationResult {
        val safePrompt = if (prompt.isBlank()) "Cosmic Exploration of uncharted worlds" else prompt
        val title = when (stylePreset) {
            "Cyberpunk" -> "NEO-GRID: REDEMPTION"
            "Anime" -> "Komorebi Memories"
            "Cinematic" -> "THE LAST HORIZON"
            "Retro Synthwave" -> "CHRONO TRIGGER '88"
            "Watercolor" -> "Whispering Echoes"
            "3D Render" -> "POLYGONAL SPHERE"
            else -> "SPECTRA OF EMERGENCE"
        }

        val primaryColor = when (stylePreset) {
            "Cyberpunk" -> "#FF007F" // Neon Pink
            "Anime" -> "#4BA3E3" // Sky Blue
            "Cinematic" -> "#FFB300" // Golden hour yellow
            "Retro Synthwave" -> "#8F00FF" // Deep violet
            "Watercolor" -> "#4ECCA3" // Mint emerald
            "3D Render" -> "#00E5FF" // Neon cyan
            else -> "#7C4DFF"
        }

        val secondaryColor = when (stylePreset) {
            "Cyberpunk" -> "#00FFFF" // Cyan
            "Anime" -> "#FF9E80" // Soft coral
            "Cinematic" -> "#37474F" // Slate blue
            "Retro Synthwave" -> "#FF3D00" // Neon orange
            "Watercolor" -> "#FFE082" // Soft gold
            "3D Render" -> "#E040FB" // Light pink
            else -> "#03A9F4"
        }

        val thoughts = listOf(
            "Initializing Media Generator core pipeline (Ready for $durationSeconds second output)...",
            "Atmosphere analyzer: Matching visual profile to your requested preset: $stylePreset.",
            "Structuring pacing sequences for $aspectRatio widescreen representation.",
            "Temporal planning: Aligning storyboard blocks with the selected duration block of exactly $durationSeconds seconds.",
            "Directing audio sequence: Syncing audio beats to '$audioTrack' theme parameters.",
            "Generating export metadata, subtitles, and high-engagement social media descriptors..."
        )

        val storyboard = mutableListOf<StoryboardScene>()
        if (mediaType == "photo") {
            storyboard.add(
                StoryboardScene(
                    timeCode = "Static Frame",
                    visualDescription = "A highly detailed $stylePreset masterwork capturing '$safePrompt'. Illuminated with striking $primaryColor and $secondaryColor rim lighting and deep volumetric shadow depths.",
                    cameraMovement = "Static composition with subtle micro-aperture focus breath",
                    audioEffect = "Faint low-frequency soundscape with sparkling highs",
                    subtitle = "Behold, the creative synthesis of $safePrompt, a fully styled digital art asset."
                )
            )
        } else {
            // Video: Create logical scene splits to fit the user's duration
            val sceneDuration = when {
                durationSeconds <= 5 -> 5
                durationSeconds <= 12 -> 4
                durationSeconds <= 20 -> 5
                else -> 5 // 30s has six 5s scenes
            }
            val numScenes = durationSeconds / sceneDuration
            val remainder = durationSeconds % sceneDuration

            val themes = listOf(
                "Establishing shot: Opening viewport into '$safePrompt'. Panoramic view, lighting up with glowing particles.",
                "Detail shot: Zooming in. Revealing intricate structural geometries bathed in a $primaryColor haze.",
                "Action sequence: Dramatic motion sweeps across. Swirling elements catch the secondary highlights of $secondaryColor.",
                "Atmospheric shift: Volumetric fog or shadow depths engulf the visual plane, creating deep cinematic shadows.",
                "Climax frame: High-frequency camera vibration or quick focus shifts capture the peak state of the animation.",
                "Resolving/Ending sequence: Golden hours fade, pulling back to establish final credits.",
            )

            val motions = listOf(
                "Slow orbital sweep of 120 degrees",
                "Deep dynamic focal zoom in towards center",
                "Wide panoramic drone slide left to right",
                "Steady crane raise from bottom with tilt down",
                "Subtle handheld camera shake with high-speed macro slide",
                "Hyperspeed hyperlapse pulling backward"
            )

            val audios = listOf(
                "Swell of low synthesizers and clean dynamic drum beats",
                "Faint vocal echoes mixing with crisp digital snare cuts",
                "Rising electronic arpeggio synchronized to movement",
                "Soft strings resolving into deep rhythmic low bass hits",
                "Glitch audio pulse panning across channels",
                "Harmonious closing pad fade with sub-bass drone"
            )

            val subs = listOf(
                "Step into a realm of unprecedented visual fusion...",
                "Where abstract geometry meets detailed environmental rendering.",
                "A vivid collision of light and shadow, dancing in cinematic harmony.",
                "Details shimmer, reflecting the custom stylistic choices of $stylePreset.",
                "Feel the kinetic speed pulsing through every volumetric frame parameter.",
                "Art in motion, completed exactly for the selected $durationSeconds duration."
            )

            for (i in 0 until numScenes) {
                val start = i * sceneDuration
                var end = start + sceneDuration
                if (i == numScenes - 1) {
                    end += remainder
                }
                val themeIdx = i % themes.size
                storyboard.add(
                    StoryboardScene(
                        timeCode = "0:${String.format("%02d", start)} - 0:${String.format("%02d", end)}",
                        visualDescription = themes[themeIdx],
                        cameraMovement = motions[i % motions.size],
                        audioEffect = audios[i % audios.size],
                        subtitle = subs[themeIdx]
                    )
                )
            }
        }

        return MediaGenerationResult(
            title = title,
            promptUsed = "Final Optimized Prompt: A professional highly detailed $stylePreset style render of $safePrompt, crisp 8k resolution, volumetric atmosphere, $primaryColor secondary light accents, cinematic shadows, realistic octane texture render.",
            aiThoughts = thoughts,
            storyboard = storyboard,
            soundtrackSuggestion = "$audioTrack Soundtrack Protocol (Synced 120BPM)",
            suggestedHashtags = "#AIArt #AIInovator #$stylePreset #ViralCreation #CreativeAI #SocialExport",
            viralCaption = "🚨 REVEALED: The complete synthetic rendition of '$safePrompt' created in high fidelity. Visual style: $stylePreset. Audio track: $audioTrack. Experience the full 30s narrative journey live! 🔥\n\nDrop your thoughts below!",
            primaryColorHex = primaryColor,
            secondaryColorHex = secondaryColor
        )
    }
}
