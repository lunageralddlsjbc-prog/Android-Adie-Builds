package com.adie.pixelforgestudio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

// ============================================================================
// 1. ORIGINAL BRANDING & STUDIO THEME
// ============================================================================

object StudioColors {
    val BgRoot = Color(0xFF13151A)
    val BgPanel = Color(0xFF1C1F26)
    val BgElevated = Color(0xFF252932)
    val Border = Color(0xFF333947)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentIndigo = Color(0xFF6366F1)
    val AccentTeal = Color(0xFF2DD4BF)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFF9CA3AF)
    val Danger = Color(0xFFEF4444)
}

private val PixelForgeDarkScheme = darkColorScheme(
    primary = StudioColors.AccentCyan,
    onPrimary = Color(0xFF08121E),
    secondary = StudioColors.AccentIndigo,
    onSecondary = Color.White,
    background = StudioColors.BgRoot,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.BgPanel,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.BgElevated,
    onSurfaceVariant = StudioColors.TextSecondary,
    outline = StudioColors.Border
)

@Composable
fun PixelForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PixelForgeDarkScheme,
        content = content
    )
}

@Composable
fun PixelForgeLogo(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = w * 0.22f

        // Outer dark metallic badge
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF1E293B), Color(0xFF0F172A)),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Glowing cyan-indigo border frame
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(StudioColors.AccentCyan, StudioColors.AccentIndigo),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = w * 0.065f)
        )

        // Geometric "PF" prism forge emblem
        val prismPath = Path().apply {
            moveTo(w * 0.27f, h * 0.74f)
            lineTo(w * 0.27f, h * 0.26f)
            lineTo(w * 0.58f, h * 0.26f)
            lineTo(w * 0.72f, h * 0.40f)
            lineTo(w * 0.58f, h * 0.54f)
            lineTo(w * 0.27f, h * 0.54f)
        }
        drawPath(
            path = prismPath,
            brush = Brush.linearGradient(
                colors = listOf(StudioColors.AccentCyan, StudioColors.AccentTeal)
            ),
            style = Stroke(
                width = w * 0.085f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Pixel forge spark accents
        val px = w * 0.11f
        drawRect(
            color = StudioColors.AccentIndigo,
            topLeft = Offset(w * 0.63f, h * 0.62f),
            size = Size(px, px)
        )
        drawRect(
            color = StudioColors.AccentCyan,
            topLeft = Offset(w * 0.51f, h * 0.66f),
            size = Size(px * 0.85f, px * 0.85f)
        )
    }
}

// ============================================================================
// 2. DOCUMENT FOUNDATION MODELS (PORTABLE FOR PHASE 15 WEB ARCHITECTURE)
// ============================================================================

enum class CanvasBackgroundType(val label: String) {
    TRANSPARENT("Transparent"),
    DARK("Studio Dark"),
    WHITE("Pure White")
}

data class CanvasPreset(
    val name: String,
    val width: Int,
    val height: Int
)

data class StudioDocumentPreview(
    val id: String,
    val title: String,
    val width: Int,
    val height: Int,
    val background: CanvasBackgroundType,
    val sourceUri: String? = null,
    val previewBitmap: Bitmap? = null,
    val layerCount: Int = 1
)

private val DefaultPresets = listOf(
    CanvasPreset("Square HD", 1080, 1080),
    CanvasPreset("Full HD", 1920, 1080),
    CanvasPreset("Portrait 4:5", 1080, 1350),
    CanvasPreset("4K Ultra", 3840, 2160)
)

// ============================================================================
// 3. ACTIVITY ENTRY POINT
// ============================================================================

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            PixelForgeTheme {
                PixelForgeFoundationScreen()
            }
        }
    }
}

// ============================================================================
// 4. PHASE 2 FOUNDATION & PROJECT HUB UI
// ============================================================================

@Composable
fun PixelForgeFoundationScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeDocument by remember { mutableStateOf<StudioDocumentPreview?>(null) }
    var recentDocuments by remember { mutableStateOf<List<StudioDocumentPreview>>(emptyList()) }
    var showNewCanvasDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("Ready • Studio Engine Initialized") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            statusMessage = "Decoding image..."
            scope.launch {
                val loaded = decodeDocumentFromUri(context, uri)
                if (loaded != null) {
                    activeDocument = loaded
                    recentDocuments = (listOf(loaded) + recentDocuments.filterNot { it.id == loaded.id }).take(6)
                    statusMessage = "Loaded ${loaded.title} (${loaded.width}×${loaded.height})"
                } else {
                    errorMessage = "Could not decode the selected image file."
                    statusMessage = "Image import failed"
                }
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.BgRoot)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        color = StudioColors.BgRoot
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Brand Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PixelForgeLogo(size = 46.dp)
                    Column {
                        Text(
                            text = "PixelForge Studio",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioColors.TextPrimary
                        )
                        Text(
                            text = "Professional Layer & Raster Workstation",
                            fontSize = 12.sp,
                            color = StudioColors.TextSecondary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StudioColors.BgElevated,
                    border = BorderStroke(1.dp, StudioColors.Border)
                ) {
                    Text(
                        text = "v1.0",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = StudioColors.AccentCyan
                    )
                }
            }

            HorizontalDivider(color = StudioColors.Border)

            // Primary Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { showNewCanvasDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.AccentCyan,
                        contentColor = Color(0xFF07131F)
                    )
                ) {
                    Text("New Canvas", fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = { imagePickerLauncher.launch(arrayOf("image/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, StudioColors.AccentIndigo),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = StudioColors.TextPrimary
                    )
                ) {
                    Text("Open Image", fontWeight = FontWeight.SemiBold)
                }
            }

            // Active Document Preview Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = StudioColors.BgPanel),
                border = BorderStroke(1.dp, StudioColors.Border)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ACTIVE PROJECT",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = StudioColors.AccentCyan
                        )
                        if (activeDocument != null) {
                            TextButton(
                                onClick = {
                                    activeDocument = null
                                    statusMessage = "Project closed"
                                },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Close", fontSize = 12.sp, color = StudioColors.Danger)
                            }
                        }
                    }

                    val doc = activeDocument
                    if (doc == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            CheckerboardBackground(modifier = Modifier.fillMaxSize())
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .background(
                                        StudioColors.BgRoot.copy(alpha = 0.85f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 20.dp, vertical = 14.dp)
                            ) {
                                Text(
                                    text = "No Document Open",
                                    fontWeight = FontWeight.SemiBold,
                                    color = StudioColors.TextPrimary
                                )
                                Text(
                                    text = "Create a new canvas or open a photo to begin",
                                    fontSize = 12.sp,
                                    color = StudioColors.TextSecondary
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            when (doc.background) {
                                CanvasBackgroundType.TRANSPARENT -> CheckerboardBackground(Modifier.fillMaxSize())
                                CanvasBackgroundType.DARK -> Box(Modifier.fillMaxSize().background(Color(0xFF181A20)))
                                CanvasBackgroundType.WHITE -> Box(Modifier.fillMaxSize().background(Color.White))
                            }
                            if (doc.previewBitmap != null) {
                                Image(
                                    bitmap = doc.previewBitmap.asImageBitmap(),
                                    contentDescription = doc.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Text(
                                    text = "${doc.width} × ${doc.height} px",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    color = if (doc.background == CanvasBackgroundType.WHITE) Color.Black else StudioColors.TextPrimary,
                                    modifier = Modifier
                                        .background(
                                            if (doc.background == CanvasBackgroundType.WHITE) Color.White.copy(alpha = 0.7f)
                                            else StudioColors.BgRoot.copy(alpha = 0.7f),
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = doc.title,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StudioColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${doc.width} × ${doc.height} px • ${doc.background.label} • ${doc.layerCount} Layer",
                                    fontSize = 12.sp,
                                    color = StudioColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Recent Projects Strip
            if (recentDocuments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "RECENT SESSION PROJECTS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = StudioColors.TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        recentDocuments.forEach { item ->
                            Surface(
                                modifier = Modifier
                                    .width(150.dp)
                                    .clickable {
                                        activeDocument = item
                                        statusMessage = "Switched to ${item.title}"
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = StudioColors.BgElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (activeDocument?.id == item.id) StudioColors.AccentCyan else StudioColors.Border
                                )
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = item.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = StudioColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${item.width}×${item.height}",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = StudioColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Engine & Status Footer
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = StudioColors.BgPanel),
                border = BorderStroke(1.dp, StudioColors.Border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "STATUS",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioColors.TextSecondary
                        )
                        Text(
                            text = statusMessage,
                            fontSize = 12.sp,
                            color = StudioColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = { showDiagnosticsDialog = true }) {
                        Text("Engine Info", color = StudioColors.AccentCyan)
                    }
                }
            }
        }
    }

    if (showNewCanvasDialog) {
        NewCanvasDialog(
            onDismiss = { showNewCanvasDialog = false },
            onCreate = { title, width, height, bg ->
                val newDoc = StudioDocumentPreview(
                    id = "doc_${System.currentTimeMillis()}",
                    title = title,
                    width = width,
                    height = height,
                    background = bg,
                    layerCount = 1
                )
                activeDocument = newDoc
                recentDocuments = (listOf(newDoc) + recentDocuments).take(6)
                statusMessage = "Created $title ($width×$height)"
                showNewCanvasDialog = false
            }
        )
    }

    if (showDiagnosticsDialog) {
        val runtime = Runtime.getRuntime()
        val maxMb = runtime.maxMemory() / (1024 * 1024)
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            containerColor = StudioColors.BgPanel,
            titleContentColor = StudioColors.TextPrimary,
            textContentColor = StudioColors.TextSecondary,
            title = { Text("PixelForge Engine Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("App: PixelForge Studio v1.0.0")
                    Text("Package: com.adie.pixelforgestudio")
                    Text("Android API: ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
                    Text("ABI: ${Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"}")
                    Text("Heap Used / Max: $usedMb MB / $maxMb MB")
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnosticsDialog = false }) {
                    Text("OK", color = StudioColors.AccentCyan)
                }
            }
        )
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            containerColor = StudioColors.BgPanel,
            title = { Text("Notice", color = StudioColors.TextPrimary) },
            text = { Text(errorMessage ?: "", color = StudioColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = { errorMessage = null }) {
                    Text("OK", color = StudioColors.AccentCyan)
                }
            }
        )
    }
}

@Composable
fun CheckerboardBackground(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val tile = 16.dp.toPx()
        val cols = (size.width / tile).toInt() + 1
        val rows = (size.height / tile).toInt() + 1
        val light = Color(0xFF2B303B)
        val dark = Color(0xFF20242D)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * tile, r * tile),
                    size = Size(tile, tile)
                )
            }
        }
    }
}

@Composable
private fun NewCanvasDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, width: Int, height: Int, bg: CanvasBackgroundType) -> Unit
) {
    var title by remember { mutableStateOf("Untitled-1") }
    var widthText by remember { mutableStateOf("1080") }
    var heightText by remember { mutableStateOf("1080") }
    var selectedBg by remember { mutableStateOf(CanvasBackgroundType.TRANSPARENT) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = StudioColors.AccentCyan,
        unfocusedBorderColor = StudioColors.Border,
        focusedTextColor = StudioColors.TextPrimary,
        unfocusedTextColor = StudioColors.TextPrimary,
        focusedLabelColor = StudioColors.AccentCyan,
        unfocusedLabelColor = StudioColors.TextSecondary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.BgPanel,
        title = {
            Text("New Canvas", color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Document Name") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Presets", fontSize = 12.sp, color = StudioColors.TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DefaultPresets.forEach { preset ->
                        FilterChip(
                            selected = widthText == preset.width.toString() && heightText == preset.height.toString(),
                            onClick = {
                                widthText = preset.width.toString()
                                heightText = preset.height.toString()
                            },
                            label = { Text(preset.name, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.22f),
                                selectedLabelColor = StudioColors.AccentCyan
                            )
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthText,
                        onValueChange = { widthText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Width (px)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightText,
                        onValueChange = { heightText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Height (px)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Background", fontSize = 12.sp, color = StudioColors.TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CanvasBackgroundType.entries.forEach { bg ->
                        FilterChip(
                            selected = selectedBg == bg,
                            onClick = { selectedBg = bg },
                            label = { Text(bg.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioColors.AccentIndigo.copy(alpha = 0.25f),
                                selectedLabelColor = StudioColors.TextPrimary
                            )
                        )
                    }
                }

                if (validationError != null) {
                    Text(validationError!!, color = StudioColors.Danger, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val w = widthText.toIntOrNull()
                    val h = heightText.toIntOrNull()
                    when {
                        title.isBlank() -> validationError = "Enter a document name."
                        w == null || h == null || w < 16 || h < 16 ->
                            validationError = "Width and height must be at least 16 px."
                        w > 4096 || h > 4096 ->
                            validationError = "Max canvas dimension is 4096 px."
                        else -> onCreate(title.trim(), w, h, selectedBg)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioColors.AccentCyan,
                    contentColor = Color(0xFF07131F)
                )
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = StudioColors.TextSecondary)
            }
        }
    )
}

// ============================================================================
// 5. MEMORY-SAFE IMAGE DECODING
// ============================================================================

private suspend fun decodeDocumentFromUri(
    context: android.content.Context,
    uri: Uri
): StudioDocumentPreview? = withContext(Dispatchers.IO) {
    try {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return@withContext null

        val maxSide = 2048
        var sample = 1
        while (max(origW / sample, origH / sample) > maxSide) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val displayName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: "Imported Image"

        StudioDocumentPreview(
            id = uri.toString(),
            title = displayName,
            width = origW,
            height = origH,
            background = CanvasBackgroundType.TRANSPARENT,
            sourceUri = uri.toString(),
            previewBitmap = bmp,
            layerCount = 1
        )
    } catch (_: Exception) {
        null
    }
}