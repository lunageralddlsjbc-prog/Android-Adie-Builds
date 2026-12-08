package com.adie.adiestarterapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

// ============================================================================
// SECTION 1: DOMAIN MODELS
// ============================================================================

enum class AppTab(val label: String) {
    HOME("Home"),
    SEARCH("Search"),
    MY_SONGS("My Songs"),
    STUDIO("Studio"),
    SETTINGS("Settings")
}

enum class ThemeMode(val label: String) {
    DARK("Studio Dark"),
    LIGHT("Studio Light")
}

enum class SongSourceType(val label: String) {
    PUBLIC_DOMAIN("Public Domain"),
    ONLINE_CATALOG("Online Catalog"),
    USER_CREATED("User Created"),
    IMPORTED_CHORDPRO("Imported ChordPro")
}

enum class SongDifficulty(val label: String) {
    BEGINNER("Beginner"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Advanced"),
    UNRATED("Unrated")
}

@Immutable
data class Song(
    val id: String,
    val catalogId: String? = null,
    val title: String,
    val artist: String,
    val album: String = "",
    val genre: String = "",
    val language: String = "",
    val originalKey: String = "C",
    val tempoBpm: Int? = null,
    val capo: Int = 0,
    val difficulty: SongDifficulty = SongDifficulty.UNRATED,
    val chordProContent: String = "",
    val notes: String = "",
    val sourceType: SongSourceType = SongSourceType.USER_CREATED,
    val isDownloaded: Boolean = false,
    val isFavorite: Boolean = false,
    val chordVerified: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long? = null
)

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val keepScreenOn: Boolean = true,
    val leftHandedMode: Boolean = false,
    val defaultLyricSizeSp: Float = 17f,
    val defaultChordSizeSp: Float = 15f,
    val defaultScrollSpeed: Float = 1.0f,
    val tunerReferenceHz: Float = 440.0f,
    val dailyPracticeGoalMinutes: Int = 20
)

@Immutable
data class SystemDiagnostics(
    val packageName: String,
    val isNetworkOnline: Boolean,
    val hasMicPermission: Boolean,
    val privateLibraryPath: String,
    val savedFileCount: Int
)

// ============================================================================
// SECTION 2: STUDIO THEME & SEMANTIC COLORS
// ============================================================================

@Immutable
data class StudioPalette(
    val chordAccent: Color,
    val inTuneGreen: Color,
    val flatBlue: Color,
    val sharpRed: Color,
    val verifiedBadge: Color,
    val warningAmber: Color,
    val fretboardWood: Color,
    val fretWire: Color
)

private val DarkStudioPalette = StudioPalette(
    chordAccent = Color(0xFFFFB74D),
    inTuneGreen = Color(0xFF2EE59D),
    flatBlue = Color(0xFF56CCF2),
    sharpRed = Color(0xFFFF5A65),
    verifiedBadge = Color(0xFF2EC4B6),
    warningAmber = Color(0xFFF5A623),
    fretboardWood = Color(0xFF251B16),
    fretWire = Color(0xFF9EA7B3)
)

private val LightStudioPalette = StudioPalette(
    chordAccent = Color(0xFFB85D00),
    inTuneGreen = Color(0xFF0E8F5B),
    flatBlue = Color(0xFF1976D2),
    sharpRed = Color(0xFFD32F2F),
    verifiedBadge = Color(0xFF00796B),
    warningAmber = Color(0xFFC77700),
    fretboardWood = Color(0xFF3A2820),
    fretWire = Color(0xFF707882)
)

val LocalStudioPalette = staticCompositionLocalOf { DarkStudioPalette }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFF5A623),
    onPrimary = Color(0xFF1A1200),
    primaryContainer = Color(0xFF3E2A08),
    onPrimaryContainer = Color(0xFFFFDFA6),
    secondary = Color(0xFF2EC4B6),
    onSecondary = Color(0xFF00201D),
    secondaryContainer = Color(0xFF123734),
    onSecondaryContainer = Color(0xFFA7F3EB),
    tertiary = Color(0xFF6B9EFF),
    background = Color(0xFF0F1217),
    onBackground = Color(0xFFEDEFF4),
    surface = Color(0xFF151921),
    onSurface = Color(0xFFEDEFF4),
    surfaceVariant = Color(0xFF1F2633),
    onSurfaceVariant = Color(0xFFA6B0C3),
    outline = Color(0xFF333D4F),
    error = Color(0xFFFF5A65)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFFC77700),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE5BD),
    onPrimaryContainer = Color(0xFF2F1A00),
    secondary = Color(0xFF00796B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC7EFE9),
    onSecondaryContainer = Color(0xFF002621),
    tertiary = Color(0xFF2962FF),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF141820),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141820),
    surfaceVariant = Color(0xFFE8EDF4),
    onSurfaceVariant = Color(0xFF4F5A6E),
    outline = Color(0xFFCFD7E3),
    error = Color(0xFFD32F2F)
)

private val StudioTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun FretCraftTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val studioPalette = if (darkTheme) DarkStudioPalette else LightStudioPalette

    CompositionLocalProvider(LocalStudioPalette provides studioPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudioTypography,
            content = content
        )
    }
}

// ============================================================================
// SECTION 3: PERSISTENT SETTINGS REPOSITORY
// ============================================================================

class SettingsRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadSettings(): AppSettings {
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name) ?: ThemeMode.DARK.name
        val themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.DARK)

        return AppSettings(
            themeMode = themeMode,
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
            leftHandedMode = prefs.getBoolean(KEY_LEFT_HANDED, false),
            defaultLyricSizeSp = prefs.getFloat(KEY_LYRIC_SIZE, 17f).coerceIn(12f, 30f),
            defaultChordSizeSp = prefs.getFloat(KEY_CHORD_SIZE, 15f).coerceIn(11f, 28f),
            defaultScrollSpeed = prefs.getFloat(KEY_SCROLL_SPEED, 1.0f).coerceIn(0.25f, 4.0f),
            tunerReferenceHz = prefs.getFloat(KEY_TUNER_REF_HZ, 440.0f).coerceIn(432.0f, 446.0f),
            dailyPracticeGoalMinutes = prefs.getInt(KEY_PRACTICE_GOAL, 20).coerceIn(5, 180)
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putBoolean(KEY_KEEP_SCREEN_ON, settings.keepScreenOn)
            .putBoolean(KEY_LEFT_HANDED, settings.leftHandedMode)
            .putFloat(KEY_LYRIC_SIZE, settings.defaultLyricSizeSp)
            .putFloat(KEY_CHORD_SIZE, settings.defaultChordSizeSp)
            .putFloat(KEY_SCROLL_SPEED, settings.defaultScrollSpeed)
            .putFloat(KEY_TUNER_REF_HZ, settings.tunerReferenceHz)
            .putInt(KEY_PRACTICE_GOAL, settings.dailyPracticeGoalMinutes)
            .apply()
    }

    fun resetToDefaults(): AppSettings {
        val defaults = AppSettings()
        saveSettings(defaults)
        return defaults
    }

    private companion object {
        const val PREFS_NAME = "fretcraft_studio_prefs"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_LEFT_HANDED = "left_handed_mode"
        const val KEY_LYRIC_SIZE = "default_lyric_size"
        const val KEY_CHORD_SIZE = "default_chord_size"
        const val KEY_SCROLL_SPEED = "default_scroll_speed"
        const val KEY_TUNER_REF_HZ = "tuner_reference_hz"
        const val KEY_PRACTICE_GOAL = "daily_practice_goal"
    }
}

// ============================================================================
// SECTION 4: MAIN ACTIVITY ENTRY POINT
// ============================================================================

class MainActivity : ComponentActivity() {

    private lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        settingsRepository = SettingsRepository(this)

        setContent {
            var settings by remember { mutableStateOf(settingsRepository.loadSettings()) }
            var diagnostics by remember { mutableStateOf(collectDiagnostics()) }

            LaunchedEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            val updateSettings: (AppSettings) -> Unit = { updated ->
                settings = updated
                settingsRepository.saveSettings(updated)
            }

            FretCraftTheme(darkTheme = settings.themeMode == ThemeMode.DARK) {
                FretCraftApp(
                    settings = settings,
                    diagnostics = diagnostics,
                    onUpdateSettings = updateSettings,
                    onResetSettings = {
                        settings = settingsRepository.resetToDefaults()
                    },
                    onRefreshDiagnostics = {
                        diagnostics = collectDiagnostics()
                    }
                )
            }
        }
    }

    private fun collectDiagnostics(): SystemDiagnostics {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val capabilities = cm?.getNetworkCapabilities(network)
        val isOnline = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val savedFiles = filesDir.listFiles()?.size ?: 0

        return SystemDiagnostics(
            packageName = packageName,
            isNetworkOnline = isOnline,
            hasMicPermission = hasMic,
            privateLibraryPath = filesDir.absolutePath,
            savedFileCount = savedFiles
        )
    }
}

// ============================================================================
// SECTION 5: APP NAVIGATION SHELL & PHASE 1 SCREENS
// ============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FretCraftApp(
    settings: AppSettings,
    diagnostics: SystemDiagnostics,
    onUpdateSettings: (AppSettings) -> Unit,
    onResetSettings: () -> Unit,
    onRefreshDiagnostics: () -> Unit
) {
    var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "FretCraft Studio",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = currentTab.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    OutlinedButton(
                        onClick = {
                            val nextTheme = if (settings.themeMode == ThemeMode.DARK) {
                                ThemeMode.LIGHT
                            } else {
                                ThemeMode.DARK
                            }
                            onUpdateSettings(settings.copy(themeMode = nextTheme))
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            text = if (settings.themeMode == ThemeMode.DARK) "Light" else "Dark",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = tabIcon(tab),
                                contentDescription = tab.label
                            )
                        },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            when (currentTab) {
                AppTab.HOME -> PhaseOneHomeOverview(
                    diagnostics = diagnostics,
                    settings = settings,
                    onRefreshDiagnostics = onRefreshDiagnostics,
                    onOpenSettings = { currentTab = AppTab.SETTINGS }
                )
                AppTab.SEARCH -> PhasePendingScreen(
                    title = "1M+ Music Search Engine",
                    phaseNumber = 3,
                    description = "Connected catalog search (MusicBrainz + verified ChordPro seeds) will be built in Phase 3."
                )
                AppTab.MY_SONGS -> PhasePendingScreen(
                    title = "Offline Song Library",
                    phaseNumber = 5,
                    description = "Permanent SQLite & ChordPro file library, favorites, playlists, and folders will be built in Phase 5."
                )
                AppTab.STUDIO -> PhasePendingScreen(
                    title = "Guitar Practice Studio",
                    phaseNumber = 7,
                    description = "Real-time YIN Guitar Tuner, Karplus-Strong Chord Studio, Metronome, Strumming, and Scales will be built in Phases 7–10."
                )
                AppTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onResetSettings = onResetSettings
                )
            }
        }
    }
}

private fun tabIcon(tab: AppTab): ImageVector {
    return when (tab) {
        AppTab.HOME -> Icons.Filled.Home
        AppTab.SEARCH -> Icons.Filled.Search
        AppTab.MY_SONGS -> Icons.Filled.List
        AppTab.STUDIO -> Icons.Filled.Build
        AppTab.SETTINGS -> Icons.Filled.Settings
    }
}

@Composable
private fun PhaseOneHomeOverview(
    diagnostics: SystemDiagnostics,
    settings: AppSettings,
    onRefreshDiagnostics: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val studioPalette = LocalStudioPalette.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column {
                            Text(
                                text = "Phase 1: Core Architecture Ready",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Kotlin + Jetpack Compose + Material 3 Studio",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "The theme engine, 5-tab navigation shell, domain models, manifest permissions, and persistent settings layer are active.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live System Diagnostics",
                            style = MaterialTheme.typography.titleMedium
                        )
                        IconButton(onClick = onRefreshDiagnostics) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh diagnostics"
                            )
                        }
                    }
                    HorizontalDivider()
                    DiagnosticRow("Package", diagnostics.packageName)
                    DiagnosticRow(
                        "Network Status",
                        if (diagnostics.isNetworkOnline) "Online" else "Offline",
                        highlight = if (diagnostics.isNetworkOnline) {
                            studioPalette.inTuneGreen
                        } else {
                            studioPalette.warningAmber
                        }
                    )
                    DiagnosticRow(
                        "Microphone Permission",
                        if (diagnostics.hasMicPermission) "Granted" else "Not Requested Yet (Phase 7)"
                    )
                    DiagnosticRow("Theme Mode", settings.themeMode.label)
                    DiagnosticRow(
                        "Private Storage",
                        "${diagnostics.savedFileCount} files in app sandbox"
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Build Roadmap",
                        style = MaterialTheme.typography.titleMedium
                    )
                    RoadmapItem("Phase 1 — Architecture & Studio Theme", done = true)
                    RoadmapItem("Phase 2 — Full Home Dashboard & Navigation", done = false)
                    RoadmapItem("Phase 3 — SQLite & 1M+ Catalog Search", done = false)
                    RoadmapItem("Phase 4–6 — ChordPro Reader, Storage & Transposer", done = false)
                    RoadmapItem("Phase 7–10 — Tuner, Chord Synth, Metronome & Scales", done = false)
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onOpenSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Test Persistent Settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    highlight: Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = highlight ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun RoadmapItem(text: String, done: Boolean) {
    val palette = LocalStudioPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (done) Icons.Filled.Check else Icons.Filled.Info,
            contentDescription = null,
            tint = if (done) palette.inTuneGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PhasePendingScreen(
    title: String,
    phaseNumber: Int,
    description: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Scheduled for Phase $phaseNumber",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onResetSettings: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Appearance & Playability",
                        style = MaterialTheme.typography.titleMedium
                    )
                    SettingsSwitchRow(
                        title = "Studio Dark Mode",
                        subtitle = "High-contrast dark background for stage & night practice",
                        checked = settings.themeMode == ThemeMode.DARK,
                        onCheckedChange = { isDark ->
                            onUpdateSettings(
                                settings.copy(
                                    themeMode = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT
                                )
                            )
                        }
                    )
                    HorizontalDivider()
                    SettingsSwitchRow(
                        title = "Keep Screen Awake",
                        subtitle = "Prevent screen sleep while reading songs",
                        checked = settings.keepScreenOn,
                        onCheckedChange = { onUpdateSettings(settings.copy(keepScreenOn = it)) }
                    )
                    HorizontalDivider()
                    SettingsSwitchRow(
                        title = "Left-Handed Guitar Mode",
                        subtitle = "Mirror chord diagrams and fretboard layouts",
                        checked = settings.leftHandedMode,
                        onCheckedChange = { onUpdateSettings(settings.copy(leftHandedMode = it)) }
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Song Reader & Tuner Calibration",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        text = "Default Lyric Font Size: ${settings.defaultLyricSizeSp.roundToInt()} sp",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.defaultLyricSizeSp,
                        onValueChange = { onUpdateSettings(settings.copy(defaultLyricSizeSp = it)) },
                        valueRange = 12f..30f
                    )

                    Text(
                        text = "Default Chord Font Size: ${settings.defaultChordSizeSp.roundToInt()} sp",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.defaultChordSizeSp,
                        onValueChange = { onUpdateSettings(settings.copy(defaultChordSizeSp = it)) },
                        valueRange = 11f..28f
                    )

                    Text(
                        text = "Tuner A4 Calibration: ${settings.tunerReferenceHz.roundToInt()} Hz",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.tunerReferenceHz,
                        onValueChange = {
                            onUpdateSettings(settings.copy(tunerReferenceHz = it.roundToInt().toFloat()))
                        },
                        valueRange = 432f..446f
                    )

                    Text(
                        text = "Daily Practice Goal: ${settings.dailyPracticeGoalMinutes} min",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.dailyPracticeGoalMinutes.toFloat(),
                        onValueChange = {
                            onUpdateSettings(settings.copy(dailyPracticeGoalMinutes = it.roundToInt()))
                        },
                        valueRange = 5f..120f
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onResetSettings,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reset All Settings to Default")
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}