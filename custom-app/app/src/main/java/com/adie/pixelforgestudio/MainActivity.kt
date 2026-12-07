package com.adie.pixelforgestudio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.view.Window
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ============================================================================
// 1. BRANDING, THEME & ORIGINAL VECTOR TOOLBAR ICONS
// ============================================================================

object StudioColors {
    val BgRoot = Color(0xFF111318)
    val BgMenu = Color(0xFF171A21)
    val BgPanel = Color(0xFF1D212A)
    val BgElevated = Color(0xFF262B36)
    val Border = Color(0xFF343B4A)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentIndigo = Color(0xFF6366F1)
    val AccentTeal = Color(0xFF2DD4BF)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFF9CA3AF)
    val Danger = Color(0xFFEF4444)
    val Warning = Color(0xFFF59E0B)
}

private val PixelForgeDarkScheme = darkColorScheme(
    primary = StudioColors.AccentCyan,
    onPrimary = Color(0xFF07131E),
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
    MaterialTheme(colorScheme = PixelForgeDarkScheme, content = content)
}

@Composable
fun PixelForgeLogo(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = w * 0.22f
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A))),
            cornerRadius = CornerRadius(corner, corner)
        )
        drawRoundRect(
            brush = Brush.linearGradient(listOf(StudioColors.AccentCyan, StudioColors.AccentIndigo)),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = w * 0.07f)
        )
        val prism = Path().apply {
            moveTo(w * 0.28f, h * 0.74f)
            lineTo(w * 0.28f, h * 0.26f)
            lineTo(w * 0.58f, h * 0.26f)
            lineTo(w * 0.72f, h * 0.40f)
            lineTo(w * 0.58f, h * 0.54f)
            lineTo(w * 0.28f, h * 0.54f)
        }
        drawPath(
            path = prism,
            brush = Brush.linearGradient(listOf(StudioColors.AccentCyan, StudioColors.AccentTeal)),
            style = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val px = w * 0.12f
        drawRect(StudioColors.AccentIndigo, Offset(w * 0.62f, h * 0.62f), Size(px, px))
    }
}

@Composable
fun ToolVectorIcon(tool: ToolType, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val s = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tool) {
            ToolType.MOVE -> {
                val p = Path().apply {
                    moveTo(w * 0.25f, h * 0.15f)
                    lineTo(w * 0.25f, h * 0.80f)
                    lineTo(w * 0.45f, h * 0.63f)
                    lineTo(w * 0.60f, h * 0.86f)
                    lineTo(w * 0.71f, h * 0.80f)
                    lineTo(w * 0.56f, h * 0.57f)
                    lineTo(w * 0.80f, h * 0.54f)
                    close()
                }
                drawPath(p, tint, style = s)
            }
            ToolType.SELECTION -> {
                drawRect(
                    color = tint,
                    topLeft = Offset(w * 0.18f, h * 0.22f),
                    size = Size(w * 0.64f, h * 0.56f),
                    style = Stroke(
                        width = w * 0.09f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.16f, w * 0.12f))
                    )
                )
            }
            ToolType.CROP -> {
                drawLine(tint, Offset(w * 0.28f, h * 0.12f), Offset(w * 0.28f, h * 0.72f), s.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.28f, h * 0.72f), Offset(w * 0.88f, h * 0.72f), s.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.12f, h * 0.28f), Offset(w * 0.72f, h * 0.28f), s.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.72f, h * 0.28f), Offset(w * 0.72f, h * 0.88f), s.width, StrokeCap.Round)
            }
            ToolType.BRUSH -> {
                drawLine(tint, Offset(w * 0.78f, h * 0.18f), Offset(w * 0.38f, h * 0.58f), w * 0.14f, StrokeCap.Round)
                drawCircle(tint, w * 0.15f, Offset(w * 0.27f, h * 0.71f))
            }
            ToolType.PENCIL -> {
                drawLine(tint, Offset(w * 0.75f, h * 0.20f), Offset(w * 0.24f, h * 0.71f), w * 0.11f, StrokeCap.Round)
                val tip = Path().apply {
                    moveTo(w * 0.18f, h * 0.82f)
                    lineTo(w * 0.22f, h * 0.66f)
                    lineTo(w * 0.34f, h * 0.78f)
                    close()
                }
                drawPath(tip, tint)
            }
            ToolType.ERASER -> {
                val p = Path().apply {
                    moveTo(w * 0.38f, h * 0.78f)
                    lineTo(w * 0.18f, h * 0.58f)
                    lineTo(w * 0.58f, h * 0.18f)
                    lineTo(w * 0.82f, h * 0.42f)
                    lineTo(w * 0.46f, h * 0.78f)
                    close()
                }
                drawPath(p, tint, style = s)
                drawLine(tint, Offset(w * 0.20f, h * 0.82f), Offset(w * 0.82f, h * 0.82f), s.width, StrokeCap.Round)
            }
            ToolType.CLONE_STAMP -> {
                drawCircle(tint, w * 0.16f, Offset(w * 0.50f, h * 0.30f), style = s)
                drawLine(tint, Offset(w * 0.50f, h * 0.46f), Offset(w * 0.50f, h * 0.66f), s.width)
                drawRect(tint, Offset(w * 0.22f, h * 0.66f), Size(w * 0.56f, h * 0.16f), style = s)
            }
            ToolType.HEALING -> {
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.34f), Size(w * 0.64f, h * 0.32f), CornerRadius(w * 0.16f), style = s)
                drawLine(tint, Offset(w * 0.50f, h * 0.42f), Offset(w * 0.50f, h * 0.58f), s.width)
                drawLine(tint, Offset(w * 0.42f, h * 0.50f), Offset(w * 0.58f, h * 0.50f), s.width)
            }
            ToolType.BLUR -> {
                val drop = Path().apply {
                    moveTo(w * 0.50f, h * 0.14f)
                    cubicTo(w * 0.78f, h * 0.48f, w * 0.78f, h * 0.82f, w * 0.50f, h * 0.84f)
                    cubicTo(w * 0.22f, h * 0.82f, w * 0.22f, h * 0.48f, w * 0.50f, h * 0.14f)
                }
                drawPath(drop, tint, style = s)
            }
            ToolType.SHARPEN -> {
                val tri = Path().apply {
                    moveTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.82f, h * 0.80f)
                    lineTo(w * 0.18f, h * 0.80f)
                    close()
                }
                drawPath(tri, tint, style = s)
            }
            ToolType.SMUDGE -> {
                drawLine(tint, Offset(w * 0.22f, h * 0.76f), Offset(w * 0.52f, h * 0.32f), w * 0.13f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.52f, h * 0.32f), Offset(w * 0.78f, h * 0.24f), w * 0.08f, StrokeCap.Round)
            }
            ToolType.DODGE -> {
                drawCircle(tint, w * 0.22f, Offset(w * 0.50f, h * 0.50f), style = s)
                drawLine(tint, Offset(w * 0.50f, h * 0.12f), Offset(w * 0.50f, h * 0.20f), s.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.80f), Offset(w * 0.50f, h * 0.88f), s.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.12f, h * 0.50f), Offset(w * 0.20f, h * 0.50f), s.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.80f, h * 0.50f), Offset(w * 0.88f, h * 0.50f), s.width, StrokeCap.Round)
            }
            ToolType.BURN -> {
                drawCircle(tint, w * 0.25f, Offset(w * 0.50f, h * 0.55f), style = s)
                drawCircle(tint, w * 0.11f, Offset(w * 0.50f, h * 0.55f))
            }
            ToolType.PEN -> {
                val nib = Path().apply {
                    moveTo(w * 0.50f, h * 0.15f)
                    lineTo(w * 0.74f, h * 0.54f)
                    lineTo(w * 0.62f, h * 0.82f)
                    lineTo(w * 0.38f, h * 0.82f)
                    lineTo(w * 0.26f, h * 0.54f)
                    close()
                }
                drawPath(nib, tint, style = s)
                drawLine(tint, Offset(w * 0.50f, h * 0.15f), Offset(w * 0.50f, h * 0.50f), s.width)
            }
            ToolType.TEXT -> {
                drawLine(tint, Offset(w * 0.22f, h * 0.24f), Offset(w * 0.78f, h * 0.24f), w * 0.11f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.24f), Offset(w * 0.50f, h * 0.82f), w * 0.11f, StrokeCap.Round)
            }
            ToolType.SHAPE -> {
                drawRect(tint, Offset(w * 0.18f, h * 0.18f), Size(w * 0.42f, h * 0.42f), style = s)
                drawCircle(tint, w * 0.22f, Offset(w * 0.64f, h * 0.64f), style = s)
            }
            ToolType.GRADIENT -> {
                drawRect(
                    brush = Brush.horizontalGradient(listOf(tint, tint.copy(alpha = 0.12f))),
                    topLeft = Offset(w * 0.16f, h * 0.22f),
                    size = Size(w * 0.68f, h * 0.56f)
                )
                drawRect(tint, Offset(w * 0.16f, h * 0.22f), Size(w * 0.68f, h * 0.56f), style = s)
            }
            ToolType.BUCKET -> {
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.48f)
                    lineTo(w * 0.54f, h * 0.20f)
                    lineTo(w * 0.78f, h * 0.44f)
                    lineTo(w * 0.48f, h * 0.72f)
                    close()
                }
                drawPath(p, tint, style = s)
                drawCircle(tint, w * 0.09f, Offset(w * 0.78f, h * 0.76f))
            }
            ToolType.EYEDROPPER -> {
                drawLine(tint, Offset(w * 0.76f, h * 0.24f), Offset(w * 0.28f, h * 0.72f), w * 0.10f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.56f, h * 0.22f), Offset(w * 0.78f, h * 0.44f), s.width, StrokeCap.Round)
                drawCircle(tint, w * 0.08f, Offset(w * 0.22f, h * 0.78f))
            }
            ToolType.ZOOM -> {
                drawCircle(tint, w * 0.26f, Offset(w * 0.42f, h * 0.42f), style = s)
                drawLine(tint, Offset(w * 0.62f, h * 0.62f), Offset(w * 0.84f, h * 0.84f), w * 0.11f, StrokeCap.Round)
            }
            ToolType.HAND -> {
                drawRoundRect(tint, Offset(w * 0.24f, h * 0.42f), Size(w * 0.52f, h * 0.40f), CornerRadius(w * 0.14f), style = s)
                drawLine(tint, Offset(w * 0.34f, h * 0.42f), Offset(w * 0.34f, h * 0.20f), s.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.42f), Offset(w * 0.50f, h * 0.16f), s.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.66f, h * 0.42f), Offset(w * 0.66f, h * 0.22f), s.width, StrokeCap.Round)
            }
        }
    }
}

// ============================================================================
// 2. PORTABLE ENGINE & DOCUMENT MODELS (READY FOR PHASE 15 WEB PORT)
// ============================================================================

enum class TopMenuCategory(val label: String) {
    FILE("File"), EDIT("Edit"), IMAGE("Image"), LAYER("Layer"),
    SELECT("Select"), FILTER("Filter"), VIEW("View"), WINDOW("Window"), HELP("Help")
}

enum class ToolType(val label: String) {
    MOVE("Move"), SELECTION("Select"), CROP("Crop"), BRUSH("Brush"), PENCIL("Pencil"),
    ERASER("Eraser"), CLONE_STAMP("Clone"), HEALING("Heal"), BLUR("Blur"),
    SHARPEN("Sharpen"), SMUDGE("Smudge"), DODGE("Dodge"), BURN("Burn"),
    PEN("Pen"), TEXT("Text"), SHAPE("Shape"), GRADIENT("Gradient"),
    BUCKET("Bucket"), EYEDROPPER("Picker"), ZOOM("Zoom"), HAND("Hand")
}

enum class SelectionMode(val label: String) {
    RECTANGULAR("Rectangular Marquee"),
    ELLIPTICAL("Elliptical Marquee"),
    LASSO("Freehand Lasso"),
    POLYGONAL("Polygonal Lasso"),
    MAGIC_WAND("Magic Wand"),
    QUICK_SELECT("Quick Selection")
}

enum class ShapeKind(val label: String) {
    RECTANGLE("Rectangle"), ROUNDED_RECT("Rounded Rect"), CIRCLE("Circle"),
    ELLIPSE("Ellipse"), LINE("Line"), POLYGON("Polygon"), STAR("Star")
}

enum class LayerKind(val label: String) {
    RASTER("Raster"), TEXT("Text"), SHAPE("Shape"), GROUP("Group")
}

enum class BlendModeType(val label: String) {
    NORMAL("Normal"), MULTIPLY("Multiply"), SCREEN("Screen"), OVERLAY("Overlay"),
    DARKEN("Darken"), LIGHTEN("Lighten"), ADD("Linear Dodge"),
    DIFFERENCE("Difference"), SOFT_LIGHT("Soft Light")
}

enum class RightPanelTab(val label: String) {
    LAYERS("Layers"), PROPERTIES("Props"), COLOR("Color"),
    SWATCHES("Swatches"), HISTORY("History"), TOOL_SETTINGS("Tool")
}

enum class TextAlignOption(val label: String) { LEFT("Left"), CENTER("Center"), RIGHT("Right") }

enum class CanvasBackgroundType(val label: String) {
    TRANSPARENT("Transparent"), DARK("Studio Dark"), WHITE("White")
}

enum class ExportFormat(val label: String, val mime: String, val ext: String) {
    PNG("PNG (Transparent)", "image/png", "png"),
    JPG("JPG", "image/jpeg", "jpg"),
    WEBP("WEBP", "image/webp", "webp")
}

enum class FilterKind(val label: String) {
    GAUSSIAN_BLUR("Gaussian Blur"), MOTION_BLUR("Motion Blur"), RADIAL_BLUR("Radial Blur"),
    SHARPEN("Sharpen"), UNSHARP_MASK("Unsharp Mask"), NOISE("Add Noise"),
    GRAIN("Film Grain"), VIGNETTE("Vignette"), PIXELATE("Pixelate"),
    EMBOSS("Emboss"), EDGE_DETECT("Edge Detection"), COLOR_POSTERIZE("Color Posterize")
}

data class LayerAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val exposure: Float = 0f,
    val saturation: Float = 0f,
    val hue: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val vibrance: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val gamma: Float = 1f,
    val levelsBlack: Float = 0f,
    val levelsWhite: Float = 255f,
    val curvesMid: Float = 0f,
    val colorBalanceR: Float = 0f,
    val colorBalanceG: Float = 0f,
    val colorBalanceB: Float = 0f,
    val grayscale: Boolean = false,
    val sepia: Boolean = false,
    val invert: Boolean = false
) {
    fun isIdentity(): Boolean = this == LayerAdjustments()
}

data class TextLayerData(
    val text: String = "PixelForge",
    val fontFamily: String = "Sans",
    val fontSizeSp: Float = 72f,
    val bold: Boolean = true,
    val italic: Boolean = false,
    val align: TextAlignOption = TextAlignOption.CENTER,
    val colorArgb: Int = android.graphics.Color.WHITE,
    val shadowEnabled: Boolean = true,
    val outlineEnabled: Boolean = false,
    val outlineColorArgb: Int = android.graphics.Color.BLACK
)

data class ShapeLayerData(
    val kind: ShapeKind = ShapeKind.ROUNDED_RECT,
    val fillArgb: Int = 0xFF38BDF8.toInt(),
    val strokeArgb: Int = android.graphics.Color.WHITE,
    val strokeWidth: Float = 6f,
    val filled: Boolean = true,
    val sides: Int = 6,
    val normLeft: Float = 0.2f,
    val normTop: Float = 0.25f,
    val normRight: Float = 0.8f,
    val normBottom: Float = 0.75f
)

data class StudioLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: LayerKind = LayerKind.RASTER,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val blendMode: BlendModeType = BlendModeType.NORMAL,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
    val groupId: String? = null,
    val clippingMask: Boolean = false,
    val maskEnabled: Boolean = false,
    val maskBitmap: Bitmap? = null,
    val bitmap: Bitmap? = null,
    val textData: TextLayerData? = null,
    val shapeData: ShapeLayerData? = null,
    val adjustments: LayerAdjustments = LayerAdjustments()
)

data class SelectionState(
    val active: Boolean = false,
    val maskBitmap: Bitmap? = null,
    val featherPx: Float = 0f
)

data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val width: Int,
    val height: Int,
    val layers: List<StudioLayer>,
    val activeLayerId: String?
)

data class StudioDocument(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled-1",
    val width: Int = 1080,
    val height: Int = 1080,
    val background: CanvasBackgroundType = CanvasBackgroundType.TRANSPARENT,
    val layers: List<StudioLayer>,
    val activeLayerId: String? = layers.lastOrNull()?.id,
    val selection: SelectionState = SelectionState()
)

object ProjectJsonCodec {
    fun encodeDocument(doc: StudioDocument): String {
        val root = JSONObject()
        root.put("schema", "pixelforge-studio-v1")
        root.put("portableWebCompatible", true)
        root.put("id", doc.id)
        root.put("title", doc.title)
        root.put("width", doc.width)
        root.put("height", doc.height)
        root.put("background", doc.background.name)
        root.put("activeLayerId", doc.activeLayerId ?: "")
        val arr = JSONArray()
        doc.layers.forEach { layer ->
            val obj = JSONObject()
            obj.put("id", layer.id)
            obj.put("name", layer.name)
            obj.put("kind", layer.kind.name)
            obj.put("visible", layer.visible)
            obj.put("locked", layer.locked)
            obj.put("opacity", layer.opacity.toDouble())
            obj.put("blendMode", layer.blendMode.name)
            obj.put("offsetX", layer.offsetX.toDouble())
            obj.put("offsetY", layer.offsetY.toDouble())
            obj.put("scaleX", layer.scaleX.toDouble())
            obj.put("scaleY", layer.scaleY.toDouble())
            obj.put("rotationDeg", layer.rotationDeg.toDouble())
            obj.put("groupId", layer.groupId ?: "")
            obj.put("clippingMask", layer.clippingMask)
            obj.put("maskEnabled", layer.maskEnabled)
            if (layer.bitmap != null) {
                val baos = ByteArrayOutputStream()
                layer.bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                obj.put("bitmapPngB64", Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
            }
            if (layer.maskBitmap != null) {
                val baos = ByteArrayOutputStream()
                layer.maskBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                obj.put("maskPngB64", Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
            }
            layer.textData?.let { td ->
                obj.put("textData", JSONObject().apply {
                    put("text", td.text); put("fontFamily", td.fontFamily)
                    put("fontSizeSp", td.fontSizeSp.toDouble()); put("bold", td.bold)
                    put("italic", td.italic); put("align", td.align.name)
                    put("colorArgb", td.colorArgb); put("shadowEnabled", td.shadowEnabled)
                    put("outlineEnabled", td.outlineEnabled); put("outlineColorArgb", td.outlineColorArgb)
                })
            }
            layer.shapeData?.let { sd ->
                obj.put("shapeData", JSONObject().apply {
                    put("kind", sd.kind.name); put("fillArgb", sd.fillArgb)
                    put("strokeArgb", sd.strokeArgb); put("strokeWidth", sd.strokeWidth.toDouble())
                    put("filled", sd.filled); put("sides", sd.sides)
                    put("normLeft", sd.normLeft.toDouble()); put("normTop", sd.normTop.toDouble())
                    put("normRight", sd.normRight.toDouble()); put("normBottom", sd.normBottom.toDouble())
                })
            }
            val adj = layer.adjustments
            obj.put("adjustments", JSONObject().apply {
                put("brightness", adj.brightness.toDouble()); put("contrast", adj.contrast.toDouble())
                put("exposure", adj.exposure.toDouble()); put("saturation", adj.saturation.toDouble())
                put("hue", adj.hue.toDouble()); put("temperature", adj.temperature.toDouble())
                put("tint", adj.tint.toDouble()); put("vibrance", adj.vibrance.toDouble())
                put("highlights", adj.highlights.toDouble()); put("shadows", adj.shadows.toDouble())
                put("gamma", adj.gamma.toDouble()); put("levelsBlack", adj.levelsBlack.toDouble())
                put("levelsWhite", adj.levelsWhite.toDouble()); put("curvesMid", adj.curvesMid.toDouble())
                put("colorBalanceR", adj.colorBalanceR.toDouble()); put("colorBalanceG", adj.colorBalanceG.toDouble())
                put("colorBalanceB", adj.colorBalanceB.toDouble()); put("grayscale", adj.grayscale)
                put("sepia", adj.sepia); put("invert", adj.invert)
            })
            arr.put(obj)
        }
        root.put("layers", arr)
        return root.toString()
    }

    fun decodeDocument(json: String): StudioDocument? {
        return try {
            val root = JSONObject(json)
            val width = root.getInt("width").coerceIn(16, 4096)
            val height = root.getInt("height").coerceIn(16, 4096)
            val bg = runCatching { CanvasBackgroundType.valueOf(root.optString("background", "TRANSPARENT")) }
                .getOrDefault(CanvasBackgroundType.TRANSPARENT)
            val arr = root.getJSONArray("layers")
            val layers = mutableListOf<StudioLayer>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val b64 = obj.optString("bitmapPngB64", "")
                val bmp = if (b64.isNotEmpty()) {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.copy(Bitmap.Config.ARGB_8888, true)
                } else null
                val mb64 = obj.optString("maskPngB64", "")
                val maskBmp = if (mb64.isNotEmpty()) {
                    val bytes = Base64.decode(mb64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.copy(Bitmap.Config.ARGB_8888, true)
                } else null
                val tdObj = obj.optJSONObject("textData")
                val td = tdObj?.let {
                    TextLayerData(
                        text = it.optString("text", "Text"),
                        fontFamily = it.optString("fontFamily", "Sans"),
                        fontSizeSp = it.optDouble("fontSizeSp", 72.0).toFloat(),
                        bold = it.optBoolean("bold", true),
                        italic = it.optBoolean("italic", false),
                        align = runCatching { TextAlignOption.valueOf(it.optString("align", "CENTER")) }.getOrDefault(TextAlignOption.CENTER),
                        colorArgb = it.optInt("colorArgb", android.graphics.Color.WHITE),
                        shadowEnabled = it.optBoolean("shadowEnabled", true),
                        outlineEnabled = it.optBoolean("outlineEnabled", false),
                        outlineColorArgb = it.optInt("outlineColorArgb", android.graphics.Color.BLACK)
                    )
                }
                val sdObj = obj.optJSONObject("shapeData")
                val sd = sdObj?.let {
                    ShapeLayerData(
                        kind = runCatching { ShapeKind.valueOf(it.optString("kind", "RECTANGLE")) }.getOrDefault(ShapeKind.RECTANGLE),
                        fillArgb = it.optInt("fillArgb", 0xFF38BDF8.toInt()),
                        strokeArgb = it.optInt("strokeArgb", android.graphics.Color.WHITE),
                        strokeWidth = it.optDouble("strokeWidth", 6.0).toFloat(),
                        filled = it.optBoolean("filled", true),
                        sides = it.optInt("sides", 6),
                        normLeft = it.optDouble("normLeft", 0.2).toFloat(),
                        normTop = it.optDouble("normTop", 0.25).toFloat(),
                        normRight = it.optDouble("normRight", 0.8).toFloat(),
                        normBottom = it.optDouble("normBottom", 0.75).toFloat()
                    )
                }
                val aObj = obj.optJSONObject("adjustments")
                val adj = if (aObj != null) {
                    LayerAdjustments(
                        brightness = aObj.optDouble("brightness", 0.0).toFloat(),
                        contrast = aObj.optDouble("contrast", 0.0).toFloat(),
                        exposure = aObj.optDouble("exposure", 0.0).toFloat(),
                        saturation = aObj.optDouble("saturation", 0.0).toFloat(),
                        hue = aObj.optDouble("hue", 0.0).toFloat(),
                        temperature = aObj.optDouble("temperature", 0.0).toFloat(),
                        tint = aObj.optDouble("tint", 0.0).toFloat(),
                        vibrance = aObj.optDouble("vibrance", 0.0).toFloat(),
                        highlights = aObj.optDouble("highlights", 0.0).toFloat(),
                        shadows = aObj.optDouble("shadows", 0.0).toFloat(),
                        gamma = aObj.optDouble("gamma", 1.0).toFloat(),
                        levelsBlack = aObj.optDouble("levelsBlack", 0.0).toFloat(),
                        levelsWhite = aObj.optDouble("levelsWhite", 255.0).toFloat(),
                        curvesMid = aObj.optDouble("curvesMid", 0.0).toFloat(),
                        colorBalanceR = aObj.optDouble("colorBalanceR", 0.0).toFloat(),
                        colorBalanceG = aObj.optDouble("colorBalanceG", 0.0).toFloat(),
                        colorBalanceB = aObj.optDouble("colorBalanceB", 0.0).toFloat(),
                        grayscale = aObj.optBoolean("grayscale", false),
                        sepia = aObj.optBoolean("sepia", false),
                        invert = aObj.optBoolean("invert", false)
                    )
                } else LayerAdjustments()
                layers.add(
                    StudioLayer(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        name = obj.optString("name", "Layer ${i + 1}"),
                        kind = runCatching { LayerKind.valueOf(obj.optString("kind", "RASTER")) }.getOrDefault(LayerKind.RASTER),
                        visible = obj.optBoolean("visible", true),
                        locked = obj.optBoolean("locked", false),
                        opacity = obj.optDouble("opacity", 1.0).toFloat(),
                        blendMode = runCatching { BlendModeType.valueOf(obj.optString("blendMode", "NORMAL")) }.getOrDefault(BlendModeType.NORMAL),
                        offsetX = obj.optDouble("offsetX", 0.0).toFloat(),
                        offsetY = obj.optDouble("offsetY", 0.0).toFloat(),
                        scaleX = obj.optDouble("scaleX", 1.0).toFloat(),
                        scaleY = obj.optDouble("scaleY", 1.0).toFloat(),
                        rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat(),
                        groupId = obj.optString("groupId", "").ifBlank { null },
                        clippingMask = obj.optBoolean("clippingMask", false),
                        maskEnabled = obj.optBoolean("maskEnabled", false),
                        maskBitmap = maskBmp,
                        bitmap = bmp,
                        textData = td,
                        shapeData = sd,
                        adjustments = adj
                    )
                )
            }
            if (layers.isEmpty()) return null
            StudioDocument(
                id = root.optString("id", UUID.randomUUID().toString()),
                title = root.optString("title", "Recovered Project"),
                width = width,
                height = height,
                background = bg,
                layers = layers,
                activeLayerId = root.optString("activeLayerId", "").ifBlank { layers.last().id }
            )
        } catch (_: Exception) {
            null
        }
    }
}
// ============================================================================
// 3. REAL GRAPHICS, LAYER COMPOSITING, SELECTION & PIXEL TOOL ENGINE
// ============================================================================

object PixelEngine {
    fun createBitmap(width: Int, height: Int, fillArgb: Int? = null): Bitmap {
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        if (fillArgb != null) bmp.eraseColor(fillArgb)
        return bmp
    }

    fun cloneLayer(layer: StudioLayer): StudioLayer = layer.copy(
        bitmap = layer.bitmap?.copy(Bitmap.Config.ARGB_8888, true),
        maskBitmap = layer.maskBitmap?.copy(Bitmap.Config.ARGB_8888, true)
    )

    fun cloneLayers(layers: List<StudioLayer>): List<StudioLayer> = layers.map { cloneLayer(it) }

    fun renderLayerContentBitmap(layer: StudioLayer, docWidth: Int, docHeight: Int): Bitmap {
        val out = createBitmap(docWidth, docHeight)
        val canvas = android.graphics.Canvas(out)
        when (layer.kind) {
            LayerKind.RASTER -> {
                layer.bitmap?.let { bmp ->
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
                    canvas.drawBitmap(bmp, 0f, 0f, paint)
                }
            }
            LayerKind.TEXT -> {
                val td = layer.textData ?: TextLayerData()
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = td.colorArgb
                    textSize = td.fontSizeSp * (docWidth / 720f).coerceIn(0.6f, 3.0f)
                    val style = when {
                        td.bold && td.italic -> Typeface.BOLD_ITALIC
                        td.bold -> Typeface.BOLD
                        td.italic -> Typeface.ITALIC
                        else -> Typeface.NORMAL
                    }
                    val baseFamily = when (td.fontFamily) {
                        "Serif" -> Typeface.SERIF
                        "Mono" -> Typeface.MONOSPACE
                        else -> Typeface.SANS_SERIF
                    }
                    typeface = Typeface.create(baseFamily, style)
                    textAlign = when (td.align) {
                        TextAlignOption.LEFT -> android.graphics.Paint.Align.LEFT
                        TextAlignOption.CENTER -> android.graphics.Paint.Align.CENTER
                        TextAlignOption.RIGHT -> android.graphics.Paint.Align.RIGHT
                    }
                    if (td.shadowEnabled) setShadowLayer(8f, 3f, 4f, android.graphics.Color.argb(180, 0, 0, 0))
                }
                val x = when (td.align) {
                    TextAlignOption.LEFT -> docWidth * 0.12f
                    TextAlignOption.CENTER -> docWidth * 0.5f
                    TextAlignOption.RIGHT -> docWidth * 0.88f
                }
                val lines = td.text.split("\n")
                val lineHeight = paint.fontSpacing
                var y = docHeight * 0.5f - ((lines.size - 1) * lineHeight) / 2f
                lines.forEach { line ->
                    if (td.outlineEnabled) {
                        val strokeP = android.graphics.Paint(paint).apply {
                            this.style = android.graphics.Paint.Style.STROKE
                            strokeWidth = max(3f, paint.textSize * 0.08f)
                            color = td.outlineColorArgb
                            clearShadowLayer()
                        }
                        canvas.drawText(line, x, y, strokeP)
                    }
                    canvas.drawText(line, x, y, paint)
                    y += lineHeight
                }
            }
            LayerKind.SHAPE -> {
                val sd = layer.shapeData ?: ShapeLayerData()
                val rect = RectF(
                    sd.normLeft * docWidth, sd.normTop * docHeight,
                    sd.normRight * docWidth, sd.normBottom * docHeight
                )
                val fillP = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.FILL
                    color = sd.fillArgb
                }
                val strokeP = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                    color = sd.strokeArgb
                    strokeWidth = sd.strokeWidth
                }
                fun drawShape(p: android.graphics.Paint) {
                    when (sd.kind) {
                        ShapeKind.RECTANGLE -> canvas.drawRect(rect, p)
                        ShapeKind.ROUNDED_RECT -> {
                            val r = min(rect.width(), rect.height()) * 0.14f
                            canvas.drawRoundRect(rect, r, r, p)
                        }
                        ShapeKind.CIRCLE -> {
                            val radius = min(rect.width(), rect.height()) / 2f
                            canvas.drawCircle(rect.centerX(), rect.centerY(), radius, p)
                        }
                        ShapeKind.ELLIPSE -> canvas.drawOval(rect, p)
                        ShapeKind.LINE -> canvas.drawLine(rect.left, rect.top, rect.right, rect.bottom, p)
                        ShapeKind.POLYGON -> {
                            val path = buildPolygonPath(rect.centerX(), rect.centerY(), min(rect.width(), rect.height()) / 2f, sd.sides.coerceIn(3, 12), false)
                            canvas.drawPath(path, p)
                        }
                        ShapeKind.STAR -> {
                            val path = buildPolygonPath(rect.centerX(), rect.centerY(), min(rect.width(), rect.height()) / 2f, sd.sides.coerceIn(4, 12), true)
                            canvas.drawPath(path, p)
                        }
                    }
                }
                if (sd.filled && sd.kind != ShapeKind.LINE) drawShape(fillP)
                if (sd.strokeWidth > 0f) drawShape(strokeP)
            }
            LayerKind.GROUP -> Unit
        }
        return out
    }

    private fun buildPolygonPath(cx: Float, cy: Float, radius: Float, sides: Int, star: Boolean): android.graphics.Path {
        val path = android.graphics.Path()
        val count = if (star) sides * 2 else sides
        for (i in 0 until count) {
            val r = if (star && i % 2 == 1) radius * 0.45f else radius
            val angle = -PI / 2.0 + i * (2.0 * PI / count)
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    fun applyAdjustmentsToBitmap(src: Bitmap, adj: LayerAdjustments): Bitmap {
        if (adj.isIdentity()) return src
        val w = src.width
        val h = src.height
        val out = src.copy(Bitmap.Config.ARGB_8888, true)

        val cm = ColorMatrix()
        if (adj.grayscale) {
            cm.setSaturation(0f)
        } else {
            val sat = (1f + adj.saturation / 100f).coerceIn(0f, 2f)
            cm.setSaturation(sat)
        }
        if (adj.sepia) {
            val sepia = ColorMatrix(floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.postConcat(sepia)
        }
        if (adj.hue != 0f) {
            val rad = adj.hue * PI.toFloat() / 180f
            val cosA = cos(rad)
            val sinA = sin(rad)
            val lumR = 0.213f; val lumG = 0.715f; val lumB = 0.072f
            val hueMat = ColorMatrix(floatArrayOf(
                lumR + cosA * (1 - lumR) + sinA * (-lumR), lumG + cosA * (-lumG) + sinA * (-lumG), lumB + cosA * (-lumB) + sinA * (1 - lumB), 0f, 0f,
                lumR + cosA * (-lumR) + sinA * 0.143f, lumG + cosA * (1 - lumG) + sinA * 0.140f, lumB + cosA * (-lumB) + sinA * (-0.283f), 0f, 0f,
                lumR + cosA * (-lumR) + sinA * (-(1 - lumR)), lumG + cosA * (-lumG) + sinA * lumG, lumB + cosA * (1 - lumB) + sinA * lumB, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.postConcat(hueMat)
        }
        val expScale = 2f.pow(adj.exposure)
        val conScale = (1f + adj.contrast / 100f).coerceIn(0.1f, 3f)
        val scale = expScale * conScale
        val brightOffset = adj.brightness * 2.55f + (1f - conScale) * 128f
        val tempR = adj.temperature * 0.8f + adj.colorBalanceR * 1.5f
        val tintG = -adj.tint * 0.6f + adj.colorBalanceG * 1.5f
        val tempB = -adj.temperature * 0.8f + adj.colorBalanceB * 1.5f
        val bcMat = ColorMatrix(floatArrayOf(
            scale, 0f, 0f, 0f, brightOffset + tempR,
            0f, scale, 0f, 0f, brightOffset + tintG,
            0f, 0f, scale, 0f, brightOffset + tempB,
            0f, 0f, 0f, 1f, 0f
        ))
        cm.postConcat(bcMat)
        if (adj.invert) {
            val invMat = ColorMatrix(floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.postConcat(invMat)
        }

        val c = android.graphics.Canvas(out)
        val p = android.graphics.Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        val tempBmp = out.copy(Bitmap.Config.ARGB_8888, false)
        out.eraseColor(android.graphics.Color.TRANSPARENT)
        c.drawBitmap(tempBmp, 0f, 0f, p)
        tempBmp.recycle()

        val needsPixelPass = adj.gamma != 1f || adj.levelsBlack > 0f || adj.levelsWhite < 255f ||
            adj.curvesMid != 0f || adj.vibrance != 0f || adj.highlights != 0f || adj.shadows != 0f
        if (needsPixelPass) {
            val pixels = IntArray(w * h)
            out.getPixels(pixels, 0, w, 0, 0, w, h)
            val lut = IntArray(256)
            val bLvl = adj.levelsBlack.coerceIn(0f, 200f)
            val wLvl = adj.levelsWhite.coerceIn(bLvl + 10f, 255f)
            val invGamma = 1f / adj.gamma.coerceIn(0.2f, 3f)
            for (i in 0..255) {
                var v = ((i - bLvl) / (wLvl - bLvl)).coerceIn(0f, 1f)
                v = v.pow(invGamma)
                if (adj.curvesMid != 0f) {
                    val midBoost = (adj.curvesMid / 100f) * 0.25f * sin(v * PI.toFloat())
                    v = (v + midBoost).coerceIn(0f, 1f)
                }
                if (adj.shadows != 0f && v < 0.5f) {
                    v = (v + (adj.shadows / 100f) * 0.28f * (1f - v * 2f)).coerceIn(0f, 1f)
                }
                if (adj.highlights != 0f && v > 0.5f) {
                    v = (v + (adj.highlights / 100f) * 0.28f * ((v - 0.5f) * 2f)).coerceIn(0f, 1f)
                }
                lut[i] = (v * 255f).roundToInt().coerceIn(0, 255)
            }
            val vib = adj.vibrance / 100f
            for (i in pixels.indices) {
                val px = pixels[i]
                val a = (px ushr 24) and 0xFF
                if (a == 0) continue
                var r = lut[(px ushr 16) and 0xFF]
                var g = lut[(px ushr 8) and 0xFF]
                var b = lut[px and 0xFF]
                if (vib != 0f) {
                    val avg = (r + g + b) / 3f
                    val mx = max(r, max(g, b)).toFloat()
                    val amt = ((mx - avg) / 128f).coerceIn(0f, 1f)
                    val factor = vib * (1f - amt)
                    r = (r + (r - avg) * factor).roundToInt().coerceIn(0, 255)
                    g = (g + (g - avg) * factor).roundToInt().coerceIn(0, 255)
                    b = (b + (b - avg) * factor).roundToInt().coerceIn(0, 255)
                }
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            out.setPixels(pixels, 0, w, 0, 0, w, h)
        }
        return out
    }

    fun compositeDocument(doc: StudioDocument): Bitmap {
        val out = createBitmap(doc.width, doc.height)
        val canvas = android.graphics.Canvas(out)
        when (doc.background) {
            CanvasBackgroundType.DARK -> canvas.drawColor(android.graphics.Color.rgb(24, 26, 32))
            CanvasBackgroundType.WHITE -> canvas.drawColor(android.graphics.Color.WHITE)
            CanvasBackgroundType.TRANSPARENT -> Unit
        }

        var prevLayerMaskForClip: Bitmap? = null
        doc.layers.forEach { layer ->
            if (layer.kind == LayerKind.GROUP || !layer.visible || layer.opacity <= 0.005f) {
                if (!layer.clippingMask) prevLayerMaskForClip = null
                return@forEach
            }
            var contentBmp = renderLayerContentBitmap(layer, doc.width, doc.height)
            contentBmp = applyAdjustmentsToBitmap(contentBmp, layer.adjustments)

            val transformed = createBitmap(doc.width, doc.height)
            val tCanvas = android.graphics.Canvas(transformed)
            val matrix = Matrix().apply {
                val cx = doc.width / 2f
                val cy = doc.height / 2f
                postTranslate(-cx, -cy)
                postScale(layer.scaleX, layer.scaleY)
                postRotate(layer.rotationDeg)
                postTranslate(cx + layer.offsetX, cy + layer.offsetY)
            }
            tCanvas.drawBitmap(contentBmp, matrix, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))

            if (layer.maskEnabled && layer.maskBitmap != null) {
                val mCanvas = android.graphics.Canvas(transformed)
                val maskPaint = android.graphics.Paint().apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                }
                mCanvas.drawBitmap(layer.maskBitmap, 0f, 0f, maskPaint)
            }

            if (layer.clippingMask && prevLayerMaskForClip != null) {
                val clipCanvas = android.graphics.Canvas(transformed)
                val clipPaint = android.graphics.Paint().apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                }
                clipCanvas.drawBitmap(prevLayerMaskForClip!!, 0f, 0f, clipPaint)
            } else {
                prevLayerMaskForClip = transformed.copy(Bitmap.Config.ARGB_8888, false)
            }

            val blendPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    blendMode = when (layer.blendMode) {
                        BlendModeType.NORMAL -> android.graphics.BlendMode.SRC_OVER
                        BlendModeType.MULTIPLY -> android.graphics.BlendMode.MULTIPLY
                        BlendModeType.SCREEN -> android.graphics.BlendMode.SCREEN
                        BlendModeType.OVERLAY -> android.graphics.BlendMode.OVERLAY
                        BlendModeType.DARKEN -> android.graphics.BlendMode.DARKEN
                        BlendModeType.LIGHTEN -> android.graphics.BlendMode.LIGHTEN
                        BlendModeType.ADD -> android.graphics.BlendMode.PLUS
                        BlendModeType.DIFFERENCE -> android.graphics.BlendMode.DIFFERENCE
                        BlendModeType.SOFT_LIGHT -> android.graphics.BlendMode.SOFT_LIGHT
                    }
                } else {
                    xfermode = PorterDuffXfermode(
                        when (layer.blendMode) {
                            BlendModeType.MULTIPLY -> PorterDuff.Mode.MULTIPLY
                            BlendModeType.SCREEN -> PorterDuff.Mode.SCREEN
                            BlendModeType.OVERLAY, BlendModeType.SOFT_LIGHT -> PorterDuff.Mode.OVERLAY
                            BlendModeType.DARKEN -> PorterDuff.Mode.DARKEN
                            BlendModeType.LIGHTEN -> PorterDuff.Mode.LIGHTEN
                            BlendModeType.ADD -> PorterDuff.Mode.ADD
                            BlendModeType.NORMAL, BlendModeType.DIFFERENCE -> PorterDuff.Mode.SRC_OVER
                        }
                    )
                }
            }
            canvas.drawBitmap(transformed, 0f, 0f, blendPaint)
        }
        return out
    }
}

object SelectionEngine {
    fun rectMask(width: Int, height: Int, r: RectF, elliptical: Boolean): Bitmap {
        val bmp = PixelEngine.createBitmap(width, height)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = android.graphics.Paint.Style.FILL
        }
        if (elliptical) c.drawOval(r, p) else c.drawRect(r, p)
        return bmp
    }

    fun lassoMask(width: Int, height: Int, pts: List<Offset>): Bitmap {
        val bmp = PixelEngine.createBitmap(width, height)
        if (pts.size < 3) return bmp
        val c = android.graphics.Canvas(bmp)
        val path = android.graphics.Path().apply {
            moveTo(pts.first().x, pts.first().y)
            pts.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = android.graphics.Paint.Style.FILL
        }
        c.drawPath(path, p)
        return bmp
    }

    fun magicWandMask(src: Bitmap, seedX: Int, seedY: Int, tolerance: Int, quickSelect: Boolean): Bitmap {
        val w = src.width
        val h = src.height
        val mask = PixelEngine.createBitmap(w, h)
        if (seedX !in 0 until w || seedY !in 0 until h) return mask
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        val visited = BooleanArray(w * h)
        val target = pixels[seedY * w + seedX]
        val tr = (target ushr 16) and 0xFF
        val tg = (target ushr 8) and 0xFF
        val tb = target and 0xFF
        val ta = (target ushr 24) and 0xFF
        val tol = if (quickSelect) (tolerance * 1.45f).roundToInt().coerceIn(5, 160) else tolerance.coerceIn(1, 160)

        val queue = IntArray(w * h)
        var head = 0
        var tail = 0
        val startIdx = seedY * w + seedX
        queue[tail++] = startIdx
        visited[startIdx] = true

        while (head < tail) {
            val idx = queue[head++]
            val px = pixels[idx]
            val dr = abs(((px ushr 16) and 0xFF) - tr)
            val dg = abs(((px ushr 8) and 0xFF) - tg)
            val db = abs((px and 0xFF) - tb)
            val da = abs(((px ushr 24) and 0xFF) - ta)
            if (max(max(dr, dg), max(db, da)) <= tol) {
                out[idx] = android.graphics.Color.WHITE
                val x = idx % w
                val y = idx / w
                if (x > 0 && !visited[idx - 1]) { visited[idx - 1] = true; queue[tail++] = idx - 1 }
                if (x + 1 < w && !visited[idx + 1]) { visited[idx + 1] = true; queue[tail++] = idx + 1 }
                if (y > 0 && !visited[idx - w]) { visited[idx - w] = true; queue[tail++] = idx - w }
                if (y + 1 < h && !visited[idx + w]) { visited[idx + w] = true; queue[tail++] = idx + w }
            }
        }
        mask.setPixels(out, 0, w, 0, 0, w, h)
        return mask
    }

    fun invertMask(mask: Bitmap): Bitmap {
        val w = mask.width; val h = mask.height
        val px = IntArray(w * h)
        mask.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val a = 255 - ((px[i] ushr 24) and 0xFF)
            px[i] = if (a > 0) (a shl 24) or 0xFFFFFF else 0
        }
        return PixelEngine.createBitmap(w, h).apply { setPixels(px, 0, w, 0, 0, w, h) }
    }

    fun morphMask(mask: Bitmap, expand: Boolean, radius: Int = 4): Bitmap {
        val w = mask.width; val h = mask.height
        val src = IntArray(w * h)
        mask.getPixels(src, 0, w, 0, 0, w, h)
        val dst = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var best = if (expand) 0 else 255
                for (dy in -radius..radius) {
                    val ny = (y + dy).coerceIn(0, h - 1)
                    for (dx in -radius..radius) {
                        val nx = (x + dx).coerceIn(0, w - 1)
                        val a = (src[ny * w + nx] ushr 24) and 0xFF
                        best = if (expand) max(best, a) else min(best, a)
                    }
                }
                dst[y * w + x] = if (best > 0) (best shl 24) or 0xFFFFFF else 0
            }
        }
        return PixelEngine.createBitmap(w, h).apply { setPixels(dst, 0, w, 0, 0, w, h) }
    }

    fun featherMask(mask: Bitmap, radius: Float): Bitmap {
        if (radius <= 0.5f) return mask.copy(Bitmap.Config.ARGB_8888, true)
        val out = PixelEngine.createBitmap(mask.width, mask.height)
        val c = android.graphics.Canvas(out)
        val p = android.graphics.Paint().apply {
            maskFilter = BlurMaskFilter(radius.coerceIn(1f, 50f), BlurMaskFilter.Blur.NORMAL)
        }
        c.drawBitmap(mask.extractAlpha(), 0f, 0f, p)
        val px = IntArray(out.width * out.height)
        out.getPixels(px, 0, out.width, 0, 0, out.width, out.height)
        for (i in px.indices) {
            val a = (px[i] ushr 24) and 0xFF
            px[i] = if (a > 0) (a shl 24) or 0xFFFFFF else 0
        }
        out.setPixels(px, 0, out.width, 0, 0, out.width, out.height)
        return out
    }
}

object ToolPixelOps {
    fun drawStrokeSegment(
        target: Bitmap,
        selectionMask: Bitmap?,
        tool: ToolType,
        from: Offset,
        to: Offset,
        colorArgb: Int,
        secondaryArgb: Int,
        brushSize: Float,
        opacity: Float,
        hardness: Float,
        cloneOffset: Offset? = null,
        referenceBitmap: Bitmap? = null
    ) {
        val working = if (selectionMask != null) target.copy(Bitmap.Config.ARGB_8888, true) else target
        val canvas = android.graphics.Canvas(working)
        val radius = max(1f, brushSize / 2f)

        when (tool) {
            ToolType.BRUSH, ToolType.PENCIL -> {
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = colorArgb
                    alpha = (opacity.coerceIn(0.02f, 1f) * 255f).roundToInt()
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = brushSize
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    strokeJoin = android.graphics.Paint.Join.ROUND
                    if (tool == ToolType.BRUSH && hardness < 0.9f) {
                        val blur = (1f - hardness) * radius * 0.8f
                        if (blur > 0.5f) maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
                    }
                    if (tool == ToolType.PENCIL) isAntiAlias = false
                }
                canvas.drawLine(from.x, from.y, to.x, to.y, paint)
            }
            ToolType.ERASER -> {
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                    alpha = (opacity.coerceIn(0.05f, 1f) * 255f).roundToInt()
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = brushSize
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    strokeJoin = android.graphics.Paint.Join.ROUND
                }
                canvas.drawLine(from.x, from.y, to.x, to.y, paint)
            }
            ToolType.CLONE_STAMP, ToolType.HEALING -> {
                val srcBmp = referenceBitmap ?: working
                val delta = cloneOffset ?: Offset(-40f, -40f)
                val steps = max(1, (hypot(to.x - from.x, to.y - from.y) / max(2f, radius * 0.35f)).roundToInt())
                val rInt = radius.roundToInt().coerceIn(2, 80)
                val w = working.width; val h = working.height
                val dstPx = IntArray(w * h); working.getPixels(dstPx, 0, w, 0, 0, w, h)
                val srcPx = IntArray(w * h); srcBmp.getPixels(srcPx, 0, w, 0, 0, w, h)
                val healBlend = if (tool == ToolType.HEALING) 0.55f else 0.92f
                for (s in 0..steps) {
                    val t = s.toFloat() / steps
                    val cx = (from.x + (to.x - from.x) * t).roundToInt()
                    val cy = (from.y + (to.y - from.y) * t).roundToInt()
                    for (dy in -rInt..rInt) {
                        val py = cy + dy; if (py !in 0 until h) continue
                        for (dx in -rInt..rInt) {
                            val px = cx + dx; if (px !in 0 until w) continue
                            val dist = sqrt((dx * dx + dy * dy).toFloat())
                            if (dist > rInt) continue
                            val sx = (px + delta.x.roundToInt()).coerceIn(0, w - 1)
                            val sy = (py + delta.y.roundToInt()).coerceIn(0, h - 1)
                            val sp = srcPx[sy * w + sx]
                            val dp = dstPx[py * w + px]
                            val falloff = (1f - dist / rInt) * opacity * healBlend
                            dstPx[py * w + px] = lerpArgb(dp, sp, falloff)
                        }
                    }
                }
                working.setPixels(dstPx, 0, w, 0, 0, w, h)
            }
            ToolType.BLUR, ToolType.SHARPEN, ToolType.SMUDGE, ToolType.DODGE, ToolType.BURN -> {
                applyLocalRetouchAlongLine(working, tool, from, to, radius.roundToInt().coerceIn(2, 60), opacity)
            }
            else -> Unit
        }

        if (selectionMask != null) {
            val origPx = IntArray(target.width * target.height)
            val newPx = IntArray(target.width * target.height)
            val maskPx = IntArray(target.width * target.height)
            target.getPixels(origPx, 0, target.width, 0, 0, target.width, target.height)
            working.getPixels(newPx, 0, target.width, 0, 0, target.width, target.height)
            selectionMask.getPixels(maskPx, 0, target.width, 0, 0, target.width, target.height)
            for (i in origPx.indices) {
                val ma = ((maskPx[i] ushr 24) and 0xFF) / 255f
                if (ma > 0f) origPx[i] = lerpArgb(origPx[i], newPx[i], ma)
            }
            target.setPixels(origPx, 0, target.width, 0, 0, target.width, target.height)
            working.recycle()
        }
    }

    private fun applyLocalRetouchAlongLine(
        bmp: Bitmap,
        tool: ToolType,
        from: Offset,
        to: Offset,
        r: Int,
        opacity: Float
    ) {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val orig = px.clone()
        val steps = max(1, (hypot(to.x - from.x, to.y - from.y) / max(3f, r * 0.5f)).roundToInt())
        val dirX = (from.x - to.x).coerceIn(-6f, 6f).roundToInt()
        val dirY = (from.y - to.y).coerceIn(-6f, 6f).roundToInt()

        for (s in 0..steps) {
            val t = s.toFloat() / steps
            val cx = (from.x + (to.x - from.x) * t).roundToInt()
            val cy = (from.y + (to.y - from.y) * t).roundToInt()
            for (dy in -r..r) {
                val y = cy + dy; if (y !in 1 until h - 1) continue
                for (dx in -r..r) {
                    val x = cx + dx; if (x !in 1 until w - 1) continue
                    val dist = sqrt((dx * dx + dy * dy).toFloat())
                    if (dist > r) continue
                    val falloff = (1f - dist / r) * opacity * 0.5f
                    val idx = y * w + x
                    val cur = orig[idx]
                    val nextCol = when (tool) {
                        ToolType.BLUR -> {
                            val c1 = orig[idx - 1]; val c2 = orig[idx + 1]
                            val c3 = orig[idx - w]; val c4 = orig[idx + w]
                            val aa = (cur ushr 24) and 0xFF
                            val rr = (((c1 ushr 16) and 0xFF) + ((c2 ushr 16) and 0xFF) + ((c3 ushr 16) and 0xFF) + ((c4 ushr 16) and 0xFF)) / 4
                            val gg = (((c1 ushr 8) and 0xFF) + ((c2 ushr 8) and 0xFF) + ((c3 ushr 8) and 0xFF) + ((c4 ushr 8) and 0xFF)) / 4
                            val bb = ((c1 and 0xFF) + (c2 and 0xFF) + (c3 and 0xFF) + (c4 and 0xFF)) / 4
                            (aa shl 24) or (rr shl 16) or (gg shl 8) or bb
                        }
                        ToolType.SHARPEN -> {
                            val c1 = orig[idx - 1]; val c2 = orig[idx + 1]
                            val c3 = orig[idx - w]; val c4 = orig[idx + w]
                            val aa = (cur ushr 24) and 0xFF
                            val rr = (((cur ushr 16) and 0xFF) * 5 - ((c1 ushr 16) and 0xFF) - ((c2 ushr 16) and 0xFF) - ((c3 ushr 16) and 0xFF) - ((c4 ushr 16) and 0xFF)).coerceIn(0, 255)
                            val gg = (((cur ushr 8) and 0xFF) * 5 - ((c1 ushr 8) and 0xFF) - ((c2 ushr 8) and 0xFF) - ((c3 ushr 8) and 0xFF) - ((c4 ushr 8) and 0xFF)).coerceIn(0, 255)
                            val bb = ((cur and 0xFF) * 5 - (c1 and 0xFF) - (c2 and 0xFF) - (c3 and 0xFF) - (c4 and 0xFF)).coerceIn(0, 255)
                            (aa shl 24) or (rr shl 16) or (gg shl 8) or bb
                        }
                        ToolType.SMUDGE -> {
                            val sx = (x + dirX).coerceIn(0, w - 1)
                            val sy = (y + dirY).coerceIn(0, h - 1)
                            orig[sy * w + sx]
                        }
                        ToolType.DODGE -> {
                            val aa = (cur ushr 24) and 0xFF
                            val rr = (((cur ushr 16) and 0xFF) + 45).coerceAtMost(255)
                            val gg = (((cur ushr 8) and 0xFF) + 45).coerceAtMost(255)
                            val bb = ((cur and 0xFF) + 45).coerceAtMost(255)
                            (aa shl 24) or (rr shl 16) or (gg shl 8) or bb
                        }
                        ToolType.BURN -> {
                            val aa = (cur ushr 24) and 0xFF
                            val rr = (((cur ushr 16) and 0xFF) - 45).coerceAtLeast(0)
                            val gg = (((cur ushr 8) and 0xFF) - 45).coerceAtLeast(0)
                            val bb = ((cur and 0xFF) - 45).coerceAtLeast(0)
                            (aa shl 24) or (rr shl 16) or (gg shl 8) or bb
                        }
                        else -> cur
                    }
                    px[idx] = lerpArgb(px[idx], nextCol, falloff)
                }
            }
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }

    fun floodFill(target: Bitmap, selectionMask: Bitmap?, x: Int, y: Int, fillArgb: Int, tolerance: Int) {
        val w = target.width; val h = target.height
        if (x !in 0 until w || y !in 0 until h) return
        val px = IntArray(w * h); target.getPixels(px, 0, w, 0, 0, w, h)
        val maskPx = selectionMask?.let { IntArray(w * h).also { a -> it.getPixels(a, 0, w, 0, 0, w, h) } }
        val seed = px[y * w + x]
        if (seed == fillArgb) return
        val sr = (seed ushr 16) and 0xFF; val sg = (seed ushr 8) and 0xFF
        val sb = seed and 0xFF; val sa = (seed ushr 24) and 0xFF
        val tol = tolerance.coerceIn(0, 180)
        val visited = BooleanArray(w * h)
        val q = IntArray(w * h)
        var head = 0; var tail = 0
        val start = y * w + x
        q[tail++] = start; visited[start] = true
        while (head < tail) {
            val idx = q[head++]
            if (maskPx != null && ((maskPx[idx] ushr 24) and 0xFF) < 16) continue
            val c = px[idx]
            val dr = abs(((c ushr 16) and 0xFF) - sr)
            val dg = abs(((c ushr 8) and 0xFF) - sg)
            val db = abs((c and 0xFF) - sb)
            val da = abs(((c ushr 24) and 0xFF) - sa)
            if (max(max(dr, dg), max(db, da)) <= tol) {
                px[idx] = fillArgb
                val cx = idx % w; val cy = idx / w
                if (cx > 0 && !visited[idx - 1]) { visited[idx - 1] = true; q[tail++] = idx - 1 }
                if (cx + 1 < w && !visited[idx + 1]) { visited[idx + 1] = true; q[tail++] = idx + 1 }
                if (cy > 0 && !visited[idx - w]) { visited[idx - w] = true; q[tail++] = idx - w }
                if (cy + 1 < h && !visited[idx + w]) { visited[idx + w] = true; q[tail++] = idx + w }
            }
        }
        target.setPixels(px, 0, w, 0, 0, w, h)
    }

    fun applyGradient(target: Bitmap, selectionMask: Bitmap?, from: Offset, to: Offset, col1: Int, col2: Int, opacity: Float) {
        val working = if (selectionMask != null) target.copy(Bitmap.Config.ARGB_8888, true) else target
        val canvas = android.graphics.Canvas(working)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (opacity.coerceIn(0.05f, 1f) * 255f).roundToInt()
            shader = android.graphics.LinearGradient(from.x, from.y, to.x, to.y, col1, col2, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, working.width.toFloat(), working.height.toFloat(), p)
        if (selectionMask != null) {
            val origPx = IntArray(target.width * target.height)
            val newPx = IntArray(target.width * target.height)
            val maskPx = IntArray(target.width * target.height)
            target.getPixels(origPx, 0, target.width, 0, 0, target.width, target.height)
            working.getPixels(newPx, 0, target.width, 0, 0, target.width, target.height)
            selectionMask.getPixels(maskPx, 0, target.width, 0, 0, target.width, target.height)
            for (i in origPx.indices) {
                val ma = ((maskPx[i] ushr 24) and 0xFF) / 255f
                if (ma > 0f) origPx[i] = lerpArgb(origPx[i], newPx[i], ma)
            }
            target.setPixels(origPx, 0, target.width, 0, 0, target.width, target.height)
            working.recycle()
        }
    }

    private fun lerpArgb(c1: Int, c2: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val a1 = (c1 ushr 24) and 0xFF; val r1 = (c1 ushr 16) and 0xFF; val g1 = (c1 ushr 8) and 0xFF; val b1 = c1 and 0xFF
        val a2 = (c2 ushr 24) and 0xFF; val r2 = (c2 ushr 16) and 0xFF; val g2 = (c2 ushr 8) and 0xFF; val b2 = c2 and 0xFF
        val a = (a1 + (a2 - a1) * f).roundToInt().coerceIn(0, 255)
        val r = (r1 + (r2 - r1) * f).roundToInt().coerceIn(0, 255)
        val g = (g1 + (g2 - g1) * f).roundToInt().coerceIn(0, 255)
        val b = (b1 + (b2 - b1) * f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
{
  "block3": "object FilterEngine {\n    fun applyFilter(src: Bitmap, kind: FilterKind, strength: Float): Bitmap {\n        val s = strength.coerceIn(0f, 1f)\n        val w = src.width\n        val h = src.height\n        return when (kind) {\n            FilterKind.GAUSSIAN_BLUR -> boxBlur(src, (1 + (s * 14f).roundToInt()).coerceIn(1, 16))\n            FilterKind.MOTION_BLUR -> directionalBlur(src, (2 + (s * 18f).roundToInt()).coerceIn(2, 20))\n            FilterKind.RADIAL_BLUR -> radialBlur(src, s)\n            FilterKind.SHARPEN -> convolve3x3(src, floatArrayOf(0f, -s, 0f, -s, 1f + 4f * s, -s, 0f, -s, 0f))\n            FilterKind.UNSHARP_MASK -> {\n                val blurred = boxBlur(src, 3)\n                val p1 = IntArray(w * h)\n                val p2 = IntArray(w * h)\n                src.getPixels(p1, 0, w, 0, 0, w, h)\n                blurred.getPixels(p2, 0, w, 0, 0, w, h)\n                blurred.recycle()\n                val amt = 0.4f + s * 2.2f\n                for (i in p1.indices) {\n                    val a = (p1[i] ushr 24) and 0xFF\n                    val r = (((p1[i] ushr 16) and 0xFF) + amt * (((p1[i] ushr 16) and 0xFF) - ((p2[i] ushr 16) and 0xFF))).roundToInt().coerceIn(0, 255)\n                    val g = (((p1[i] ushr 8) and 0xFF) + amt * (((p1[i] ushr 8) and 0xFF) - ((p2[i] ushr 8) and 0xFF))).roundToInt().coerceIn(0, 255)\n                    val b = ((p1[i] and 0xFF) + amt * ((p1[i] and 0xFF) - (p2[i] and 0xFF))).roundToInt().coerceIn(0, 255)\n                    p1[i] = (a shl 24) or (r shl 16) or (g shl 8) or b\n                }\n                PixelEngine.createBitmap(w, h).apply { setPixels(p1, 0, w, 0, 0, w, h) }\n            }\n            FilterKind.NOISE, FilterKind.GRAIN -> {\n                val mono = kind == FilterKind.GRAIN\n                val px = IntArray(w * h)\n                src.getPixels(px, 0, w, 0, 0, w, h)\n                val amp = (s * 75f).roundToInt().coerceAtLeast(4)\n                val rng = Random(42)\n                for (i in px.indices) {\n                    val a = (px[i] ushr 24) and 0xFF\n                    if (a == 0) continue\n                    val n1 = rng.nextInt(-amp, amp + 1)\n                    val n2 = if (mono) n1 else rng.nextInt(-amp, amp + 1)\n                    val n3 = if (mono) n1 else rng.nextInt(-amp, amp + 1)\n                    val r = (((px[i] ushr 16) and 0xFF) + n1).coerceIn(0, 255)\n                    val g = (((px[i] ushr 8) and 0xFF) + n2).coerceIn(0, 255)\n                    val b = ((px[i] and 0xFF) + n3).coerceIn(0, 255)\n                    px[i] = (a shl 24) or (r shl 16) or (g shl 8) or b\n                }\n                PixelEngine.createBitmap(w, h).apply { setPixels(px, 0, w, 0, 0, w, h) }\n            }\n            FilterKind.VIGNETTE -> {\n                val px = IntArray(w * h)\n                src.getPixels(px, 0, w, 0, 0, w, h)\n                val cx = w / 2f\n                val cy = h / 2f\n                val maxD = hypot(cx, cy).coerceAtLeast(1f)\n                for (y in 0 until h) {\n                    for (x in 0 until w) {\n                        val idx = y * w + x\n                        val c = px[idx]\n                        val a = (c ushr 24) and 0xFF\n                        if (a == 0) continue\n                        val d = (hypot(x - cx, y - cy) / maxD).coerceIn(0f, 1f)\n                        val dark = (1f - s * 0.9f * d * d).coerceIn(0.08f, 1f)\n                        val r = (((c ushr 16) and 0xFF) * dark).roundToInt()\n                        val g = (((c ushr 8) and 0xFF) * dark).roundToInt()\n                        val b = ((c and 0xFF) * dark).roundToInt()\n                        px[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b\n                    }\n                }\n                PixelEngine.createBitmap(w, h).apply { setPixels(px, 0, w, 0, 0, w, h) }\n            }\n            FilterKind.PIXELATE -> {\n                val block = (3 + (s * 28f).roundToInt()).coerceIn(3, 36)\n                val px = IntArray(w * h)\n                src.getPixels(px, 0, w, 0, 0, w, h)\n                for (by in 0 until h step block) {\n                    for (bx in 0 until w step block) {\n                        var sumA = 0\n                        var sumR = 0\n                        var sumG = 0\n                        var sumB = 0\n                        var cnt = 0\n                        val yEnd = min(h, by + block)\n                        val xEnd = min(w, bx + block)\n                        for (y in by until yEnd) {\n                            for (x in bx until xEnd) {\n                                val c = px[y * w + x]\n                                sumA += (c ushr 24) and 0xFF\n                                sumR += (c ushr 16) and 0xFF\n                                sumG += (c ushr 8) and 0xFF\n                                sumB += c and 0xFF\n                                cnt++\n                            }\n                        }\n                        val col = ((sumA / cnt) shl 24) or ((sumR / cnt) shl 16) or ((sumG / cnt) shl 8) or (sumB / cnt)\n                        for (y in by until yEnd) {\n                            for (x in bx until xEnd) px[y * w + x] = col\n                        }\n                    }\n                }\n                PixelEngine.createBitmap(w, h).apply { setPixels(px, 0, w, 0, 0, w, h) }\n            }\n            FilterKind.EMBOSS -> convolve3x3(src, floatArrayOf(-2f * s, -s, 0f, -s, 1f, s, 0f, s, 2f * s), bias = 128f * s)\n            FilterKind.EDGE_DETECT -> sobelEdge(src, s)\n            FilterKind.COLOR_POSTERIZE -> {\n                val levels = (12 - (s * 9f).roundToInt()).coerceIn(2, 12)\n                val step = 255f / (levels - 1)\n                val px = IntArray(w * h)\n                src.getPixels(px, 0, w, 0, 0, w, h)\n                for (i in px.indices) {\n                    val c = px[i]\n                    val a = (c ushr 24) and 0xFF\n                    if (a == 0) continue\n                    val r = ((((c ushr 16) and 0xFF) / step).roundToInt() * step).roundToInt().coerceIn(0, 255)\n                    val g = ((((c ushr 8) and 0xFF) / step).roundToInt() * step).roundToInt().coerceIn(0, 255)\n                    val b = (((c and 0xFF) / step).roundToInt() * step).roundToInt().coerceIn(0, 255)\n                    px[i] = (a shl 24) or (r shl 16) or (g shl 8) or b\n                }\n                PixelEngine.createBitmap(w, h).apply { setPixels(px, 0, w, 0, 0, w, h) }\n            }\n        }\n    }\n\n    private fun boxBlur(src: Bitmap, radius: Int): Bitmap {\n        val w = src.width\n        val h = src.height\n        val px = IntArray(w * h)\n        src.getPixels(px, 0, w, 0, 0, w, h)\n        val tmp = IntArray(w * h)\n        val dst = IntArray(w * h)\n        val div = radius * 2 + 1\n        for (y in 0 until h) {\n            val row = y * w\n            for (x in 0 until w) {\n                var a = 0\n                var r = 0\n                var g = 0\n                var b = 0\n                for (dx in -radius..radius) {\n                    val c = px[row + (x + dx).coerceIn(0, w - 1)]\n                    a += (c ushr 24) and 0xFF\n                    r += (c ushr 16) and 0xFF\n                    g += (c ushr 8) and 0xFF\n                    b += c and 0xFF\n                }\n                tmp[row + x] = ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)\n            }\n        }\n        for (x in 0 until w) {\n            for (y in 0 until h) {\n                var a = 0\n                var r = 0\n                var g = 0\n                var b = 0\n                for (dy in -radius..radius) {\n                    val c = tmp[(y + dy).coerceIn(0, h - 1) * w + x]\n                    a += (c ushr 24) and 0xFF\n                    r += (c ushr 16) and 0xFF\n                    g += (c ushr 8) and 0xFF\n                    b += c and 0xFF\n                }\n                dst[y * w + x] = ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)\n            }\n        }\n        return PixelEngine.createBitmap(w, h).apply { setPixels(dst, 0, w, 0, 0, w, h) }\n    }\n\n    private fun directionalBlur(src: Bitmap, len: Int): Bitmap {\n        val w = src.width\n        val h = src.height\n        val px = IntArray(w * h)\n        src.getPixels(px, 0, w, 0, 0, w, h)\n        val dst = IntArray(w * h)\n        for (y in 0 until h) {\n            for (x in 0 until w) {\n                var a = 0\n                var r = 0\n                var g = 0\n                var b = 0\n                var cnt = 0\n                for (d in -len..len step 2) {\n                    val c = px[y * w + (x + d).coerceIn(0, w - 1)]\n                    a += (c ushr 24) and 0xFF\n                    r += (c ushr 16) and 0xFF\n                    g += (c ushr 8) and 0xFF\n                    b += c and 0xFF\n                    cnt++\n                }\n                dst[y * w + x] = ((a / cnt) shl 24) or ((r / cnt) shl 16) or ((g / cnt) shl 8) or (b / cnt)\n            }\n        }\n        return PixelEngine.createBitmap(w, h).apply { setPixels(dst, 0, w, 0, 0, w, h) }\n    }\n\n    private fun radialBlur(src: Bitmap, strength: Float): Bitmap {\n        val w = src.width\n        val h = src.height\n        val px = IntArray(w * h)\n        src.getPixels(px, 0, w, 0, 0, w, h)\n        val dst = IntArray(w * h)\n        val cx = w / 2f\n        val cy = h / 2f\n        val samples = 6\n        val factor = strength * 0.14f\n        for (y in 0 until h) {\n            for (x in 0 until w) {\n                val dx = x - cx\n                val dy = y - cy\n                var a = 0\n                var r = 0\n                var g = 0\n                var b = 0\n                for (s in 0 until samples) {\n                    val scale = 1f - factor * (s.toFloat() / samples)\n                    val sx = (cx + dx * scale).roundToInt().coerceIn(0, w - 1)\n                    val sy = (cy + dy * scale).roundToInt().coerceIn(0, h - 1)\n                    val c = px[sy * w + sx]\n                    a += (c ushr 24) and 0xFF\n                    r += (c ushr 16) and 0xFF\n                    g += (c ushr 8) and 0xFF\n                    b += c and 0xFF\n                }\n                dst[y * w + x] = ((a / samples) shl 24) or ((r / samples) shl 16) or ((g / samples) shl 8) or (b / samples)\n            }\n        }\n        return PixelEngine.createBitmap(w, h).apply { setPixels(dst, 0, w, 0, 0, w, h) }\n    }\n\n    private fun convolve3x3(src: Bitmap, k: FloatArray, bias: Float = 0f): Bitmap {\n        val w = src.width\n        val h = src.height\n        val px = IntArray(w * h)\n        src.getPixels(px, 0, w, 0, 0, w, h)\n        val dst = px.clone()\n        for (y in 1 until h - 1) {\n            for (x in 1 until w - 1) {\n                var r = bias\n                var g = bias\n                var b = bias\n                var ki = 0\n                for (dy in -1..1) {\n                    for (dx in -1..1) {\n                        val c = px[(y + dy) * w + (x + dx)]\n                        val kv = k[ki++]\n                        r += ((c ushr 16) and 0xFF) * kv\n                        g += ((c ushr 8) and 0xFF) * kv\n                        b += (c and 0xFF) * kv\n                    }\n                }\n                val a = (px[y * w + x] ushr 24) and 0xFF\n                dst[y * w + x] = (a shl 24) or (r.roundToInt().coerceIn(0, 255) shl 16) or (g.roundToInt().coerceIn(0, 255) shl 8) or b.roundToInt().coerceIn(0, 255)\n            }\n        }\n        return PixelEngine.createBitmap(w, h).apply { setPixels(dst, 0, w, 0, 0, w, h) }\n    }\n\n    private fun sobelEdge(src: Bitmap, strength: Float): Bitmap {\n        val w = src.width\n        val h = src.height\n        val px = IntArray(w * h)\n        src.getPixels(px, 0, w, 0, 0, w, h)\n        val dst = IntArray(w * h)\n        val gain = 0.6f + strength * 1.4f\n        fun lum(c: Int) = (((c ushr 16) and 0xFF) * 3 + ((c ushr 8) and 0xFF) * 6 + (c and 0xFF)) / 10\n        for (y in 1 until h - 1) {\n            for (x in 1 until w - 1) {\n                val gx = -lum(px[(y - 1) * w + x - 1]) + lum(px[(y - 1) * w + x + 1]) - 2 * lum(px[y * w + x - 1]) + 2 * lum(px[y * w + x + 1]) - lum(px[(y + 1) * w + x - 1]) + lum(px[(y + 1) * w + x + 1])\n                val gy = -lum(px[(y - 1) * w + x - 1]) - 2 * lum(px[(y - 1) * w + x]) - lum(px[(y - 1) * w + x + 1]) + lum(px[(y + 1) * w + x - 1]) + 2 * lum(px[(y + 1) * w + x]) + lum(px[(y + 1) * w + x + 1])\n                val mag = (sqrt((gx * gx + gy * gy).toFloat()) * gain).roundToInt().coerceIn(0, 255)\n                val a = (px[y * w + x] ushr 24) and 0xFF\n                dst[y * w + x] = (a shl 24) or (mag shl 16) or (mag shl 8) or mag\n            }\n        }\n        return PixelEngine.createBitmap(w, h).apply { setPixels(dst, 0, w, 0, 0, w, h) }\n    }\n}\n\nobject TransformEngine {\n    fun cropDocument(doc: StudioDocument, crop: RectF): StudioDocument {\n        val left = crop.left.roundToInt().coerceIn(0, doc.width - 16)\n        val top = crop.top.roundToInt().coerceIn(0, doc.height - 16)\n        val cw = crop.width().roundToInt().coerceIn(16, doc.width - left)\n        val ch = crop.height().roundToInt().coerceIn(16, doc.height - top)\n        val newLayers = doc.layers.map { l ->\n            val baked = if (l.kind == LayerKind.RASTER) {\n                val out = PixelEngine.createBitmap(cw, ch)\n                l.bitmap?.let { b -> android.graphics.Canvas(out).drawBitmap(b, -left.toFloat(), -top.toFloat(), null) }\n                out\n            } else l.bitmap\n            l.copy(\n                bitmap = baked,\n                maskBitmap = l.maskBitmap?.let { m -> PixelEngine.createBitmap(cw, ch).also { out -> android.graphics.Canvas(out).drawBitmap(m, -left.toFloat(), -top.toFloat(), null) } },\n                offsetX = if (l.kind == LayerKind.RASTER) 0f else l.offsetX - left,\n                offsetY = if (l.kind == LayerKind.RASTER) 0f else l.offsetY - top\n            )\n        }\n        return doc.copy(width = cw, height = ch, layers = newLayers, selection = SelectionState())\n    }\n\n    fun resizeDocument(doc: StudioDocument, newW: Int, newH: Int): StudioDocument {\n        val tw = newW.coerceIn(16, 4096)\n        val th = newH.coerceIn(16, 4096)\n        val sx = tw.toFloat() / doc.width\n        val sy = th.toFloat() / doc.height\n        val newLayers = doc.layers.map { l ->\n            l.copy(\n                bitmap = l.bitmap?.let { Bitmap.createScaledBitmap(it, tw, th, true) },\n                maskBitmap = l.maskBitmap?.let { Bitmap.createScaledBitmap(it, tw, th, true) },\n                offsetX = l.offsetX * sx,\n                offsetY = l.offsetY * sy\n            )\n        }\n        return doc.copy(width = tw, height = th, layers = newLayers, selection = SelectionState())\n    }\n\n    fun rotateDocument(doc: StudioDocument, degrees: Float): StudioDocument {\n        val swap = abs(degrees % 180f) == 90f\n        val nw = if (swap) doc.height else doc.width\n        val nh = if (swap) doc.width else doc.height\n        val newLayers = doc.layers.map { l ->\n            val src = PixelEngine.renderLayerContentBitmap(l, doc.width, doc.height)\n            val m = Matrix().apply {\n                postTranslate(-doc.width / 2f, -doc.height / 2f)\n                postRotate(degrees)\n                postTranslate(nw / 2f, nh / 2f)\n            }\n            val out = PixelEngine.createBitmap(nw, nh)\n            android.graphics.Canvas(out).drawBitmap(src, m, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))\n            l.copy(kind = LayerKind.RASTER, bitmap = out, offsetX = 0f, offsetY = 0f, rotationDeg = 0f, textData = null, shapeData = null)\n        }\n        return doc.copy(width = nw, height = nh, layers = newLayers, selection = SelectionState())\n    }\n\n    fun flipDocument(doc: StudioDocument, horizontal: Boolean): StudioDocument {\n        val newLayers = doc.layers.map { l ->\n            val src = PixelEngine.renderLayerContentBitmap(l, doc.width, doc.height)\n            val m = Matrix().apply { postScale(if (horizontal) -1f else 1f, if (horizontal) 1f else -1f, doc.width / 2f, doc.height / 2f) }\n            val out = PixelEngine.createBitmap(doc.width, doc.height)\n            android.graphics.Canvas(out).drawBitmap(src, m, null)\n            l.copy(kind = LayerKind.RASTER, bitmap = out, textData = null, shapeData = null)\n        }\n        return doc.copy(layers = newLayers)\n    }\n\n    fun perspectiveLayer(layer: StudioLayer, w: Int, h: Int, topInsetPx: Float, skewYPx: Float): StudioLayer {\n        val src = PixelEngine.renderLayerContentBitmap(layer, w, h)\n        val out = PixelEngine.createBitmap(w, h)\n        val srcPts = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())\n        val dstPts = floatArrayOf(\n            topInsetPx.coerceIn(-w * 0.35f, w * 0.35f), skewYPx.coerceIn(-h * 0.35f, h * 0.35f),\n            w - topInsetPx.coerceIn(-w * 0.35f, w * 0.35f), -skewYPx.coerceIn(-h * 0.35f, h * 0.35f),\n            w.toFloat(), h.toFloat(),\n            0f, h.toFloat()\n        )\n        val m = Matrix().apply { setPolyToPoly(srcPts, 0, dstPts, 0, 4) }\n        android.graphics.Canvas(out).drawBitmap(src, m, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))\n        return layer.copy(kind = LayerKind.RASTER, bitmap = out, textData = null, shapeData = null)\n    }\n}",
  "block4": "class MainActivity : ComponentActivity() {\n    override fun onCreate(savedInstanceState: Bundle?) {\n        super.onCreate(savedInstanceState)\n        requestWindowFeature(Window.FEATURE_NO_TITLE)\n        actionBar?.hide()\n        enableEdgeToEdge(\n            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),\n            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)\n        )\n        setContent {\n            PixelForgeTheme {\n                PixelForgeStudioRoot()\n            }\n        }\n    }\n}\n\nclass StudioController(private val context: Context) {\n    val openDocuments = mutableStateListOf<StudioDocument>()\n    var activeDocIndex by mutableIntStateOf(-1)\n    var compositeBitmap by mutableStateOf<Bitmap?>(null)\n    var renderVersion by mutableIntStateOf(0)\n\n    val undoStack = mutableStateListOf<HistoryEntry>()\n    val redoStack = mutableStateListOf<HistoryEntry>()\n\n    var activeTool by mutableStateOf(ToolType.BRUSH)\n    var selectionMode by mutableStateOf(SelectionMode.RECTANGULAR)\n    var shapeKind by mutableStateOf(ShapeKind.ROUNDED_RECT)\n    var activeRightTab by mutableStateOf(RightPanelTab.LAYERS)\n    var showLeftToolbar by mutableStateOf(true)\n    var showRightPanel by mutableStateOf(false)\n    var showGridOverlay by mutableStateOf(false)\n    var showBeforeAfter by mutableStateOf(false)\n    var beforeAfterRatio by mutableFloatStateOf(0.5f)\n    var beforeSnapshot by mutableStateOf<Bitmap?>(null)\n\n    var brushSize by mutableFloatStateOf(24f)\n    var brushOpacity by mutableFloatStateOf(1f)\n    var brushHardness by mutableFloatStateOf(0.75f)\n    var wandTolerance by mutableIntStateOf(32)\n    var primaryColor by mutableIntStateOf(0xFF38BDF8.toInt())\n    var secondaryColor by mutableIntStateOf(0xFF0F172A.toInt())\n\n    val swatches = mutableStateListOf(\n        0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF38BDF8.toInt(), 0xFF6366F1.toInt(),\n        0xFF2DD4BF.toInt(), 0xFF22C55E.toInt(), 0xFFF59E0B.toInt(), 0xFFEF4444.toInt(),\n        0xFFEC4899.toInt(), 0xFFA855F7.toInt(), 0xFF94A3B8.toInt(), 0xFF1E293B.toInt()\n    )\n\n    var zoomScale by mutableFloatStateOf(1f)\n    var panOffset by mutableStateOf(Offset.Zero)\n    var cloneSourceDocPt by mutableStateOf<Offset?>(null)\n    val penPoints = mutableStateListOf<Offset>()\n    val lassoPoints = mutableStateListOf<Offset>()\n    var activeCropRect by mutableStateOf<RectF?>(null)\n\n    var statusText by mutableStateOf(\"Ready • PixelForge Studio\")\n    var autosaveMessage by mutableStateOf(\"Autosave idle\")\n    val recentProjectNames = mutableStateListOf<String>()\n\n    var showNewDocDialog by mutableStateOf(false)\n    var showExportDialog by mutableStateOf(false)\n    var showAdjustmentsDialog by mutableStateOf(false)\n    var showFiltersDialog by mutableStateOf(false)\n    var showResizeDialog by mutableStateOf(false)\n    var showTransformDialog by mutableStateOf(false)\n    var showTextEditorDialog by mutableStateOf(false)\n    var showHelpDialog by mutableStateOf(false)\n    var showRecoveryDialog by mutableStateOf(false)\n\n    val currentDoc: StudioDocument?\n        get() = openDocuments.getOrNull(activeDocIndex)\n\n    val activeLayer: StudioLayer?\n        get() = currentDoc?.let { doc -> doc.layers.find { it.id == doc.activeLayerId } ?: doc.layers.lastOrNull() }\n\n    init {\n        createNewDocument(\"Untitled-1\", 1080, 1080, CanvasBackgroundType.TRANSPARENT)\n    }\n\n    fun recomposite() {\n        val doc = currentDoc ?: run { compositeBitmap = null; return }\n        compositeBitmap = PixelEngine.compositeDocument(doc)\n        renderVersion++\n    }\n\n    fun pushHistory(label: String) {\n        val doc = currentDoc ?: return\n        undoStack.add(\n            HistoryEntry(\n                label = label,\n                width = doc.width,\n                height = doc.height,\n                layers = PixelEngine.cloneLayers(doc.layers),\n                activeLayerId = doc.activeLayerId\n            )\n        )\n        if (undoStack.size > 20) undoStack.removeAt(0)\n        redoStack.clear()\n        saveAutosave()\n    }\n\n    fun updateCurrentDoc(transform: (StudioDocument) -> StudioDocument) {\n        val doc = currentDoc ?: return\n        openDocuments[activeDocIndex] = transform(doc)\n        recomposite()\n    }\n\n    fun undo() {\n        val doc = currentDoc ?: return\n        if (undoStack.isEmpty()) { statusText = \"Nothing to undo\"; return }\n        redoStack.add(\n            HistoryEntry(\n                label = \"Redo\",\n                width = doc.width,\n                height = doc.height,\n                layers = PixelEngine.cloneLayers(doc.layers),\n                activeLayerId = doc.activeLayerId\n            )\n        )\n        val prev = undoStack.removeAt(undoStack.lastIndex)\n        openDocuments[activeDocIndex] = doc.copy(\n            width = prev.width,\n            height = prev.height,\n            layers = PixelEngine.cloneLayers(prev.layers),\n            activeLayerId = prev.activeLayerId\n        )\n        recomposite()\n        statusText = \"Undid: ${prev.label}\"\n    }\n\n    fun redo() {\n        val doc = currentDoc ?: return\n        if (redoStack.isEmpty()) { statusText = \"Nothing to redo\"; return }\n        undoStack.add(\n            HistoryEntry(\n                label = \"Undo\",\n                width = doc.width,\n                height = doc.height,\n                layers = PixelEngine.cloneLayers(doc.layers),\n                activeLayerId = doc.activeLayerId\n            )\n        )\n        val next = redoStack.removeAt(redoStack.lastIndex)\n        openDocuments[activeDocIndex] = doc.copy(\n            width = next.width,\n            height = next.height,\n            layers = PixelEngine.cloneLayers(next.layers),\n            activeLayerId = next.activeLayerId\n        )\n        recomposite()\n        statusText = \"Redid step\"\n    }\n\n    fun jumpToHistory(index: Int) {\n        val doc = currentDoc ?: return\n        val target = undoStack.getOrNull(index) ?: return\n        pushHistory(\"History Jump\")\n        openDocuments[activeDocIndex] = doc.copy(\n            width = target.width,\n            height = target.height,\n            layers = PixelEngine.cloneLayers(target.layers),\n            activeLayerId = target.activeLayerId\n        )\n        recomposite()\n        statusText = \"Restored: ${target.label}\"\n    }\n\n    fun createNewDocument(title: String, width: Int, height: Int, bg: CanvasBackgroundType) {\n        val baseLayer = StudioLayer(name = \"Background\", kind = LayerKind.RASTER, bitmap = PixelEngine.createBitmap(width, height))\n        val doc = StudioDocument(title = title, width = width, height = height, background = bg, layers = listOf(baseLayer), activeLayerId = baseLayer.id)\n        openDocuments.add(doc)\n        activeDocIndex = openDocuments.lastIndex\n        undoStack.clear()\n        redoStack.clear()\n        zoomScale = 1f\n        panOffset = Offset.Zero\n        activeCropRect = RectF(width * 0.1f, height * 0.1f, width * 0.9f, height * 0.9f)\n        recomposite()\n        beforeSnapshot = compositeBitmap?.copy(Bitmap.Config.ARGB_8888, false)\n        recentProjectNames.remove(title)\n        recentProjectNames.add(0, title)\n        statusText = \"Created $title ($width×$height)\"\n    }\n\n    fun duplicateActiveDocument() {\n        val doc = currentDoc ?: return\n        val copyDoc = doc.copy(id = UUID.randomUUID().toString(), title = \"${doc.title} Copy\", layers = PixelEngine.cloneLayers(doc.layers))\n        openDocuments.add(copyDoc)\n        activeDocIndex = openDocuments.lastIndex\n        recomposite()\n        statusText = \"Duplicated document\"\n    }\n\n    fun closeActiveDocument() {\n        if (openDocuments.isEmpty()) return\n        openDocuments.removeAt(activeDocIndex)\n        activeDocIndex = if (openDocuments.isEmpty()) -1 else activeDocIndex.coerceAtMost(openDocuments.lastIndex)\n        recomposite()\n        statusText = if (currentDoc == null) \"No open document\" else \"Switched to ${currentDoc?.title}\"\n    }\n\n    fun ensureActiveRasterLayer(): StudioLayer? {\n        val layer = activeLayer ?: return null\n        if (layer.locked) { statusText = \"Layer '${layer.name}' is locked\"; return null }\n        if (layer.kind == LayerKind.RASTER && layer.bitmap != null) return layer\n        val doc = currentDoc ?: return null\n        val rasterized = PixelEngine.renderLayerContentBitmap(layer, doc.width, doc.height)\n        val updated = layer.copy(kind = LayerKind.RASTER, bitmap = rasterized, textData = null, shapeData = null)\n        updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) updated else it }) }\n        return updated\n    }\n\n    fun addLayer(kind: LayerKind, name: String? = null) {\n        val doc = currentDoc ?: return\n        pushHistory(\"Add ${kind.label} Layer\")\n        val layerName = name ?: \"${kind.label} ${doc.layers.size + 1}\"\n        val newLayer = when (kind) {\n            LayerKind.RASTER -> StudioLayer(name = layerName, kind = LayerKind.RASTER, bitmap = PixelEngine.createBitmap(doc.width, doc.height))\n            LayerKind.TEXT -> StudioLayer(name = layerName, kind = LayerKind.TEXT, textData = TextLayerData(colorArgb = primaryColor))\n            LayerKind.SHAPE -> StudioLayer(name = layerName, kind = LayerKind.SHAPE, shapeData = ShapeLayerData(kind = shapeKind, fillArgb = primaryColor, strokeArgb = secondaryColor))\n            LayerKind.GROUP -> StudioLayer(name = layerName, kind = LayerKind.GROUP)\n        }\n        updateCurrentDoc { d -> d.copy(layers = d.layers + newLayer, activeLayerId = newLayer.id) }\n        if (kind == LayerKind.TEXT) showTextEditorDialog = true\n        statusText = \"Added $layerName\"\n    }\n\n    fun deleteActiveLayer() {\n        val doc = currentDoc ?: return\n        if (doc.layers.size <= 1) { statusText = \"Cannot delete the last layer\"; return }\n        val targetId = activeLayer?.id ?: return\n        pushHistory(\"Delete Layer\")\n        val remaining = doc.layers.filterNot { it.id == targetId }\n        updateCurrentDoc { it.copy(layers = remaining, activeLayerId = remaining.lastOrNull()?.id) }\n        statusText = \"Deleted layer\"\n    }\n\n    fun duplicateActiveLayer() {\n        val doc = currentDoc ?: return\n        val layer = activeLayer ?: return\n        pushHistory(\"Duplicate Layer\")\n        val copy = PixelEngine.cloneLayer(layer).copy(id = UUID.randomUUID().toString(), name = \"${layer.name} Copy\")\n        val idx = doc.layers.indexOfFirst { it.id == layer.id }\n        val list = doc.layers.toMutableList().apply { add(idx + 1, copy) }\n        updateCurrentDoc { it.copy(layers = list, activeLayerId = copy.id) }\n        statusText = \"Duplicated ${layer.name}\"\n    }\n\n    fun moveActiveLayerOrder(up: Boolean) {\n        val doc = currentDoc ?: return\n        val idx = doc.layers.indexOfFirst { it.id == doc.activeLayerId }\n        if (idx < 0) return\n        val targetIdx = if (up) idx + 1 else idx - 1\n        if (targetIdx !in doc.layers.indices) return\n        pushHistory(\"Reorder Layer\")\n        val list = doc.layers.toMutableList()\n        val item = list.removeAt(idx)\n        list.add(targetIdx, item)\n        updateCurrentDoc { it.copy(layers = list) }\n    }\n\n    fun mergeDownActiveLayer() {\n        val doc = currentDoc ?: return\n        val idx = doc.layers.indexOfFirst { it.id == doc.activeLayerId }\n        if (idx <= 0) { statusText = \"Select a layer above another layer to merge\"; return }\n        pushHistory(\"Merge Down\")\n        val top = doc.layers[idx]\n        val bottom = doc.layers[idx - 1]\n        val tempDoc = doc.copy(layers = listOf(bottom, top))\n        val mergedBmp = PixelEngine.compositeDocument(tempDoc.copy(background = CanvasBackgroundType.TRANSPARENT))\n        val mergedLayer = StudioLayer(name = \"${bottom.name}+${top.name}\", kind = LayerKind.RASTER, bitmap = mergedBmp)\n        val list = doc.layers.toMutableList()\n        list.removeAt(idx)\n        list[idx - 1] = mergedLayer\n        updateCurrentDoc { it.copy(layers = list, activeLayerId = mergedLayer.id) }\n        statusText = \"Merged down\"\n    }\n\n    fun flattenAllLayers() {\n        val doc = currentDoc ?: return\n        pushHistory(\"Flatten Image\")\n        val flatBmp = PixelEngine.compositeDocument(doc)\n        val flatLayer = StudioLayer(name = \"Flattened\", kind = LayerKind.RASTER, bitmap = flatBmp)\n        updateCurrentDoc { it.copy(layers = listOf(flatLayer), activeLayerId = flatLayer.id) }\n        statusText = \"Flattened image\"\n    }\n\n    fun saveAutosave() {\n        val doc = currentDoc ?: return\n        try {\n            val file = File(context.filesDir, \"autosave_pixelforge.pfstudio.json\")\n            file.writeText(ProjectJsonCodec.encodeDocument(doc))\n            autosaveMessage = \"Autosaved (${doc.layers.size} layers)\"\n        } catch (_: Exception) {\n            autosaveMessage = \"Autosave skipped\"\n        }\n    }\n\n    fun hasAutosaveFile(): Boolean = File(context.filesDir, \"autosave_pixelforge.pfstudio.json\").exists()\n\n    fun recoverAutosave(): Boolean {\n        return try {\n            val file = File(context.filesDir, \"autosave_pixelforge.pfstudio.json\")\n            if (!file.exists()) return false\n            val recovered = ProjectJsonCodec.decodeDocument(file.readText()) ?: return false\n            openDocuments.add(recovered)\n            activeDocIndex = openDocuments.lastIndex\n            recomposite()\n            statusText = \"Recovered ${recovered.title}\"\n            true\n        } catch (_: Exception) {\n            false\n        }\n    }\n\n    suspend fun importImageAsProjectOrLayer(uri: Uri, asNewLayer: Boolean) = withContext(Dispatchers.IO) {\n        val resolver = context.contentResolver\n        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }\n        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }\n        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext\n        var sample = 1\n        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > 1600) sample *= 2\n        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }\n        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.copy(Bitmap.Config.ARGB_8888, true) ?: return@withContext\n        val name = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { \"Image\" } ?: \"Image\"\n        withContext(Dispatchers.Main) {\n            if (asNewLayer && currentDoc != null) {\n                val doc = currentDoc!!\n                pushHistory(\"Import Image Layer\")\n                val fitted = Bitmap.createScaledBitmap(bmp, doc.width, doc.height, true)\n                val layer = StudioLayer(name = name, kind = LayerKind.RASTER, bitmap = fitted)\n                updateCurrentDoc { it.copy(layers = it.layers + layer, activeLayerId = layer.id) }\n                statusText = \"Imported layer: $name\"\n            } else {\n                val layer = StudioLayer(name = \"Image Layer\", kind = LayerKind.RASTER, bitmap = bmp)\n                val doc = StudioDocument(title = name, width = bmp.width, height = bmp.height, background = CanvasBackgroundType.TRANSPARENT, layers = listOf(layer), activeLayerId = layer.id)\n                openDocuments.add(doc)\n                activeDocIndex = openDocuments.lastIndex\n                undoStack.clear()\n                redoStack.clear()\n                zoomScale = 1f\n                panOffset = Offset.Zero\n                activeCropRect = RectF(bmp.width * 0.1f, bmp.height * 0.1f, bmp.width * 0.9f, bmp.height * 0.9f)\n                recomposite()\n                beforeSnapshot = compositeBitmap?.copy(Bitmap.Config.ARGB_8888, false)\n                recentProjectNames.remove(name)\n                recentProjectNames.add(0, name)\n                statusText = \"Opened $name (${bmp.width}×${bmp.height})\"\n            }\n        }\n    }\n\n    suspend fun exportToUri(uri: Uri, format: ExportFormat, quality: Int, outWidth: Int, outHeight: Int): Boolean = withContext(Dispatchers.IO) {\n        val doc = currentDoc ?: return@withContext false\n        val base = PixelEngine.compositeDocument(doc)\n        val scaled = if (outWidth != doc.width || outHeight != doc.height) Bitmap.createScaledBitmap(base, outWidth.coerceIn(16, 4096), outHeight.coerceIn(16, 4096), true) else base\n        val compressFmt = when (format) {\n            ExportFormat.PNG -> Bitmap.CompressFormat.PNG\n            ExportFormat.JPG -> Bitmap.CompressFormat.JPEG\n            ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP\n        }\n        context.contentResolver.openOutputStream(uri)?.use { out -> scaled.compress(compressFmt, quality.coerceIn(10, 100), out) } ?: return@withContext false\n        true\n    }\n\n    suspend fun exportToGallery(format: ExportFormat, quality: Int, outWidth: Int, outHeight: Int): Boolean = withContext(Dispatchers.IO) {\n        val doc = currentDoc ?: return@withContext false\n        val base = PixelEngine.compositeDocument(doc)\n        val scaled = if (outWidth != doc.width || outHeight != doc.height) Bitmap.createScaledBitmap(base, outWidth.coerceIn(16, 4096), outHeight.coerceIn(16, 4096), true) else base\n        val fileName = \"${doc.title.replace(\" \", \"_\")}_${System.currentTimeMillis()}.${format.ext}\"\n        val values = ContentValues().apply {\n            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)\n            put(MediaStore.Images.Media.MIME_TYPE, format.mime)\n            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + \"/PixelForge Studio\")\n        }\n        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false\n        val compressFmt = when (format) {\n            ExportFormat.PNG -> Bitmap.CompressFormat.PNG\n            ExportFormat.JPG -> Bitmap.CompressFormat.JPEG\n            ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP\n        }\n        context.contentResolver.openOutputStream(uri)?.use { out -> scaled.compress(compressFmt, quality.coerceIn(10, 100), out) } ?: return@withContext false\n        true\n    }\n}"
}
{
  "block5": "@Composable\nfun PixelForgeStudioRoot() {\n    val context = LocalContext.current\n    val scope = rememberCoroutineScope()\n    val controller = remember { StudioController(context) }\n    var pendingExportFormat by remember { mutableStateOf(ExportFormat.PNG) }\n    var pendingExportQuality by remember { mutableIntStateOf(95) }\n    var pendingExportW by remember { mutableIntStateOf(1080) }\n    var pendingExportH by remember { mutableIntStateOf(1080) }\n\n    LaunchedEffect(Unit) {\n        if (controller.hasAutosaveFile()) {\n            controller.showRecoveryDialog = true\n        }\n    }\n\n    val openImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->\n        if (uri != null) {\n            scope.launch { controller.importImageAsProjectOrLayer(uri, asNewLayer = false) }\n        }\n    }\n    val importLayerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->\n        if (uri != null) {\n            scope.launch { controller.importImageAsProjectOrLayer(uri, asNewLayer = true) }\n        }\n    }\n    val saveProjectLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(\"application/json\")) { uri ->\n        val doc = controller.currentDoc\n        if (uri != null && doc != null) {\n            scope.launch(Dispatchers.IO) {\n                val json = ProjectJsonCodec.encodeDocument(doc)\n                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }\n                withContext(Dispatchers.Main) { controller.statusText = \"Saved project ${doc.title}.pfstudio.json\" }\n            }\n        }\n    }\n    val openProjectLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->\n        if (uri != null) {\n            scope.launch(Dispatchers.IO) {\n                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }\n                val decoded = text?.let { ProjectJsonCodec.decodeDocument(it) }\n                withContext(Dispatchers.Main) {\n                    if (decoded != null) {\n                        controller.openDocuments.add(decoded)\n                        controller.activeDocIndex = controller.openDocuments.lastIndex\n                        controller.recomposite()\n                        controller.statusText = \"Opened project ${decoded.title}\"\n                    } else {\n                        controller.statusText = \"Invalid project file\"\n                    }\n                }\n            }\n        }\n    }\n    val exportFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(\"image/*\")) { uri ->\n        if (uri != null) {\n            scope.launch {\n                val ok = controller.exportToUri(uri, pendingExportFormat, pendingExportQuality, pendingExportW, pendingExportH)\n                controller.statusText = if (ok) \"Exported ${pendingExportFormat.label}\" else \"Export failed\"\n            }\n        }\n    }\n\n    Surface(\n        modifier = Modifier\n            .fillMaxSize()\n            .background(StudioColors.BgRoot)\n            .windowInsetsPadding(WindowInsets.safeDrawing),\n        color = StudioColors.BgRoot\n    ) {\n        Column(modifier = Modifier.fillMaxSize()) {\n            TopStudioMenuBar(\n                controller = controller,\n                onOpenImage = { openImageLauncher.launch(arrayOf(\"image/*\")) },\n                onImportLayer = { importLayerLauncher.launch(arrayOf(\"image/*\")) },\n                onSaveProject = {\n                    val name = (controller.currentDoc?.title ?: \"project\").replace(\" \", \"_\") + \".pfstudio.json\"\n                    saveProjectLauncher.launch(name)\n                },\n                onOpenProject = { openProjectLauncher.launch(arrayOf(\"application/json\", \"*/*\")) }\n            )\n            OpenDocumentsStrip(controller = controller)\n            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {\n                if (controller.showLeftToolbar) {\n                    LeftToolsRail(controller = controller)\n                    VerticalDivider(color = StudioColors.Border)\n                }\n                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {\n                    StudioCanvasWorkspace(controller = controller)\n                }\n                if (controller.showRightPanel) {\n                    VerticalDivider(color = StudioColors.Border)\n                    RightStudioPanels(controller = controller)\n                }\n            }\n            BottomStatusBar(controller = controller)\n        }\n    }\n\n    StudioDialogsHost(\n        controller = controller,\n        onTriggerExportUri = { fmt, q, w, h ->\n            pendingExportFormat = fmt\n            pendingExportQuality = q\n            pendingExportW = w\n            pendingExportH = h\n            val title = (controller.currentDoc?.title ?: \"export\").replace(\" \", \"_\")\n            exportFileLauncher.launch(\"$title.${fmt.ext}\")\n        }\n    )\n}\n\n@Composable\nfun TopStudioMenuBar(\n    controller: StudioController,\n    onOpenImage: () -> Unit,\n    onImportLayer: () -> Unit,\n    onSaveProject: () -> Unit,\n    onOpenProject: () -> Unit\n) {\n    var expandedMenu by remember { mutableStateOf<TopMenuCategory?>(null) }\n    val scope = rememberCoroutineScope()\n\n    Surface(color = StudioColors.BgMenu, border = BorderStroke(1.dp, StudioColors.Border)) {\n        Row(\n            modifier = Modifier\n                .fillMaxWidth()\n                .horizontalScroll(rememberScrollState())\n                .padding(horizontal = 8.dp, vertical = 5.dp),\n            verticalAlignment = Alignment.CenterVertically,\n            horizontalArrangement = Arrangement.spacedBy(4.dp)\n        ) {\n            PixelForgeLogo(size = 24.dp)\n            Spacer(Modifier.width(4.dp))\n            TopMenuCategory.entries.forEach { cat ->\n                Box {\n                    Surface(\n                        modifier = Modifier.clickable { expandedMenu = cat },\n                        shape = RoundedCornerShape(6.dp),\n                        color = if (expandedMenu == cat) StudioColors.BgElevated else Color.Transparent\n                    ) {\n                        Text(\n                            text = cat.label,\n                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),\n                            fontSize = 12.sp,\n                            fontWeight = FontWeight.Medium,\n                            color = StudioColors.TextPrimary\n                        )\n                    }\n                    DropdownMenu(\n                        expanded = expandedMenu == cat,\n                        onDismissRequest = { expandedMenu = null },\n                        containerColor = StudioColors.BgPanel\n                    ) {\n                        when (cat) {\n                            TopMenuCategory.FILE -> {\n                                MenuOption(\"New Project\") { expandedMenu = null; controller.showNewDocDialog = true }\n                                MenuOption(\"Open Image\") { expandedMenu = null; onOpenImage() }\n                                MenuOption(\"Import as Layer\") { expandedMenu = null; onImportLayer() }\n                                MenuOption(\"Save Project (.pfstudio)\") { expandedMenu = null; controller.saveAutosave(); onSaveProject() }\n                                MenuOption(\"Open Project (.pfstudio)\") { expandedMenu = null; onOpenProject() }\n                                MenuOption(\"Export Image (PNG/JPG/WEBP)\") { expandedMenu = null; controller.showExportDialog = true }\n                                MenuOption(\"Duplicate Document\") { expandedMenu = null; controller.duplicateActiveDocument() }\n                                MenuOption(\"Close Document\") { expandedMenu = null; controller.closeActiveDocument() }\n                                MenuOption(\"Recover Autosave\") { expandedMenu = null; controller.recoverAutosave() }\n                            }\n                            TopMenuCategory.EDIT -> {\n                                MenuOption(\"Undo\") { expandedMenu = null; controller.undo() }\n                                MenuOption(\"Redo\") { expandedMenu = null; controller.redo() }\n                                MenuOption(\"Fill Primary Color\") {\n                                    expandedMenu = null\n                                    val doc = controller.currentDoc ?: return@MenuOption\n                                    val layer = controller.ensureActiveRasterLayer() ?: return@MenuOption\n                                    controller.pushHistory(\"Fill Color\")\n                                    val bmp = layer.bitmap ?: return@MenuOption\n                                    ToolPixelOps.floodFill(bmp, doc.selection.maskBitmap, doc.width / 2, doc.height / 2, controller.primaryColor, 255)\n                                    controller.recomposite()\n                                }\n                                MenuOption(\"Clear Layer / Selection\") {\n                                    expandedMenu = null\n                                    val doc = controller.currentDoc ?: return@MenuOption\n                                    val layer = controller.ensureActiveRasterLayer() ?: return@MenuOption\n                                    controller.pushHistory(\"Clear\")\n                                    val bmp = layer.bitmap ?: return@MenuOption\n                                    if (doc.selection.maskBitmap != null) {\n                                        val px = IntArray(bmp.width * bmp.height)\n                                        val m = IntArray(bmp.width * bmp.height)\n                                        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)\n                                        doc.selection.maskBitmap.getPixels(m, 0, bmp.width, 0, 0, bmp.width, bmp.height)\n                                        for (i in px.indices) if (((m[i] ushr 24) and 0xFF) > 32) px[i] = 0\n                                        bmp.setPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)\n                                    } else bmp.eraseColor(0)\n                                    controller.recomposite()\n                                }\n                                MenuOption(\"Free Transform / Perspective\") { expandedMenu = null; controller.showTransformDialog = true }\n                            }\n                            TopMenuCategory.IMAGE -> {\n                                MenuOption(\"Resize Image\") { expandedMenu = null; controller.showResizeDialog = true }\n                                MenuOption(\"Adjustments (17 Controls)\") { expandedMenu = null; controller.showAdjustmentsDialog = true }\n                                MenuOption(\"Rotate 90° CW\") {\n                                    expandedMenu = null\n                                    val doc = controller.currentDoc ?: return@MenuOption\n                                    controller.pushHistory(\"Rotate 90 CW\")\n                                    controller.updateCurrentDoc { TransformEngine.rotateDocument(doc, 90f) }\n                                }\n                                MenuOption(\"Rotate 90° CCW\") {\n                                    expandedMenu = null\n                                    val doc = controller.currentDoc ?: return@MenuOption\n                                    controller.pushHistory(\"Rotate 90 CCW\")\n                                    controller.updateCurrentDoc { TransformEngine.rotateDocument(doc, -90f) }\n                                }\n                                MenuOption(\"Rotate 180°\") {\n                                    expandedMenu = null\n                                    val doc = controller.currentDoc ?: return@MenuOption\n                                    controller.pushHistory(\"Rotate 180\")\n                                    controller.updateCurrentDoc { TransformEngine.rotateDocument(doc, 180f) }\n                                }\n                                MenuOption(\"Flip Horizontal\") {\n                                    expandedMenu = null\n                                    val doc = controller.currentDoc ?: return@MenuOption\n                                    controller.pushHistory(\"Flip H\")\n                                    controller.updateCurrentDoc { TransformEngine.flipDocument(doc, true) }\n                                }\n                                MenuOption(\"Flip Vertical\") {\n                                    expandedMenu = null\n                                    val doc = controller.currentDoc ?: return@MenuOption\n                                    controller.pushHistory(\"Flip V\")\n                                    controller.updateCurrentDoc { TransformEngine.flipDocument(doc, false) }\n                                }\n                                MenuOption(\"Flatten Image\") { expandedMenu = null; controller.flattenAllLayers() }\n                            }\n                            TopMenuCategory.LAYER -> {\n                                MenuOption(\"New Raster Layer\") { expandedMenu = null; controller.addLayer(LayerKind.RASTER) }\n                                MenuOption(\"New Text Layer\") { expandedMenu = null; controller.addLayer(LayerKind.TEXT) }\n                                MenuOption(\"New Shape Layer\") { expandedMenu = null; controller.addLayer(LayerKind.SHAPE) }\n                                MenuOption(\"New Layer Group\") { expandedMenu = null; controller.addLayer(LayerKind.GROUP) }\n                                MenuOption(\"Duplicate Layer\") { expandedMenu = null; controller.duplicateActiveLayer() }\n                                MenuOption(\"Delete Layer\") { expandedMenu = null; controller.deleteActiveLayer() }\n                                MenuOption(\"Merge Down\") { expandedMenu = null; controller.mergeDownActiveLayer() }\n                                MenuOption(\"Toggle Layer Mask\") {\n                                    expandedMenu = null\n                                    val doc = controller.currentDoc ?: return@MenuOption\n                                    val layer = controller.activeLayer ?: return@MenuOption\n                                    controller.pushHistory(\"Toggle Mask\")\n                                    val newMask = layer.maskBitmap ?: PixelEngine.createBitmap(doc.width, doc.height, android.graphics.Color.WHITE)\n                                    controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(maskEnabled = !it.maskEnabled, maskBitmap = newMask) else it }) }\n                                }\n                                MenuOption(\"Toggle Clipping Mask\") {\n                                    expandedMenu = null\n                                    val layer = controller.activeLayer ?: return@MenuOption\n                                    controller.pushHistory(\"Toggle Clipping\")\n                                    controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(clippingMask = !it.clippingMask) else it }) }\n                                }\n                            }\n                            TopMenuCategory.SELECT -> {\n                                SelectionMode.entries.forEach { m ->\n                                    MenuOption(m.label) {\n                                        expandedMenu = null\n                                        controller.activeTool = ToolType.SELECTION\n                                        controller.selectionMode = m\n                                        controller.statusText = \"Selection: ${m.label}\"\n                                    }\n                                }\n                                MenuOption(\"Invert Selection\") {\n                                    expandedMenu = null\n                                    val m = controller.currentDoc?.selection?.maskBitmap ?: return@MenuOption\n                                    controller.updateCurrentDoc { it.copy(selection = it.selection.copy(maskBitmap = SelectionEngine.invertMask(m))) }\n                                }\n                                MenuOption(\"Expand Selection (+4px)\") {\n                                    expandedMenu = null\n                                    val m = controller.currentDoc?.selection?.maskBitmap ?: return@MenuOption\n                                    controller.updateCurrentDoc { it.copy(selection = it.selection.copy(maskBitmap = SelectionEngine.morphMask(m, true))) }\n                                }\n                                MenuOption(\"Contract Selection (-4px)\") {\n                                    expandedMenu = null\n                                    val m = controller.currentDoc?.selection?.maskBitmap ?: return@MenuOption\n                                    controller.updateCurrentDoc { it.copy(selection = it.selection.copy(maskBitmap = SelectionEngine.morphMask(m, false))) }\n                                }\n                                MenuOption(\"Feather Selection (10px)\") {\n                                    expandedMenu = null\n                                    val m = controller.currentDoc?.selection?.maskBitmap ?: return@MenuOption\n                                    controller.updateCurrentDoc { it.copy(selection = it.selection.copy(maskBitmap = SelectionEngine.featherMask(m, 10f), featherPx = 10f)) }\n                                }\n                                MenuOption(\"Deselect\") {\n                                    expandedMenu = null\n                                    controller.lassoPoints.clear()\n                                    controller.updateCurrentDoc { it.copy(selection = SelectionState()) }\n                                }\n                            }\n                            TopMenuCategory.FILTER -> {\n                                MenuOption(\"Open Filter Studio (All 12)\") { expandedMenu = null; controller.showFiltersDialog = true }\n                                listOf(FilterKind.GAUSSIAN_BLUR, FilterKind.SHARPEN, FilterKind.VIGNETTE, FilterKind.EDGE_DETECT).forEach { fk ->\n                                    MenuOption(\"Quick ${fk.label}\") {\n                                        expandedMenu = null\n                                        val layer = controller.ensureActiveRasterLayer() ?: return@MenuOption\n                                        val bmp = layer.bitmap ?: return@MenuOption\n                                        controller.pushHistory(fk.label)\n                                        scope.launch(Dispatchers.Default) {\n                                            val filtered = FilterEngine.applyFilter(bmp, fk, 0.5f)\n                                            withContext(Dispatchers.Main) {\n                                                controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(bitmap = filtered) else it }) }\n                                                controller.statusText = \"Applied ${fk.label}\"\n                                            }\n                                        }\n                                    }\n                                }\n                            }\n                            TopMenuCategory.VIEW -> {\n                                MenuOption(\"Zoom In\") { expandedMenu = null; controller.zoomScale = (controller.zoomScale * 1.25f).coerceAtMost(8f) }\n                                MenuOption(\"Zoom Out\") { expandedMenu = null; controller.zoomScale = (controller.zoomScale * 0.8f).coerceAtLeast(0.25f) }\n                                MenuOption(\"Reset View (100%)\") { expandedMenu = null; controller.zoomScale = 1f; controller.panOffset = Offset.Zero }\n                                MenuOption(\"Toggle Grid Overlay\") { expandedMenu = null; controller.showGridOverlay = !controller.showGridOverlay }\n                                MenuOption(\"Toggle Before / After\") { expandedMenu = null; controller.showBeforeAfter = !controller.showBeforeAfter }\n                            }\n                            TopMenuCategory.WINDOW -> {\n                                MenuOption(\"Toggle Left Toolbar\") { expandedMenu = null; controller.showLeftToolbar = !controller.showLeftToolbar }\n                                MenuOption(\"Toggle Right Panel\") { expandedMenu = null; controller.showRightPanel = !controller.showRightPanel }\n                                RightPanelTab.entries.forEach { tab ->\n                                    MenuOption(\"Panel: ${tab.label}\") {\n                                        expandedMenu = null\n                                        controller.activeRightTab = tab\n                                        controller.showRightPanel = true\n                                    }\n                                }\n                            }\n                            TopMenuCategory.HELP -> {\n                                MenuOption(\"Gestures & Studio Guide\") { expandedMenu = null; controller.showHelpDialog = true }\n                            }\n                        }\n                    }\n                }\n            }\n        }\n    }\n}\n\n@Composable\nprivate fun MenuOption(label: String, onClick: () -> Unit) {\n    DropdownMenuItem(\n        text = { Text(label, fontSize = 13.sp, color = StudioColors.TextPrimary) },\n        onClick = onClick\n    )\n}\n\n@Composable\nfun OpenDocumentsStrip(controller: StudioController) {\n    Surface(color = StudioColors.BgPanel, border = BorderStroke(1.dp, StudioColors.Border)) {\n        Row(\n            modifier = Modifier\n                .fillMaxWidth()\n                .horizontalScroll(rememberScrollState())\n                .padding(horizontal = 6.dp, vertical = 4.dp),\n            verticalAlignment = Alignment.CenterVertically,\n            horizontalArrangement = Arrangement.spacedBy(6.dp)\n        ) {\n            controller.openDocuments.forEachIndexed { idx, doc ->\n                val selected = idx == controller.activeDocIndex\n                Surface(\n                    modifier = Modifier.clickable {\n                        controller.activeDocIndex = idx\n                        controller.recomposite()\n                    },\n                    shape = RoundedCornerShape(6.dp),\n                    color = if (selected) StudioColors.BgElevated else Color.Transparent,\n                    border = BorderStroke(1.dp, if (selected) StudioColors.AccentCyan else StudioColors.Border)\n                ) {\n                    Row(\n                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),\n                        verticalAlignment = Alignment.CenterVertically,\n                        horizontalArrangement = Arrangement.spacedBy(6.dp)\n                    ) {\n                        Text(\n                            text = doc.title,\n                            fontSize = 11.sp,\n                            color = if (selected) StudioColors.AccentCyan else StudioColors.TextSecondary,\n                            maxLines = 1,\n                            overflow = TextOverflow.Ellipsis\n                        )\n                        Text(\n                            text = \"×\",\n                            fontSize = 12.sp,\n                            color = StudioColors.TextSecondary,\n                            modifier = Modifier.clickable {\n                                controller.activeDocIndex = idx\n                                controller.closeActiveDocument()\n                            }\n                        )\n                    }\n                }\n            }\n            Spacer(Modifier.width(4.dp))\n            QuickActionChip(\"Undo\", controller.undoStack.isNotEmpty()) { controller.undo() }\n            QuickActionChip(\"Redo\", controller.redoStack.isNotEmpty()) { controller.redo() }\n            QuickActionChip(if (controller.showBeforeAfter) \"Compare: ON\" else \"Compare\", true, controller.showBeforeAfter) {\n                controller.showBeforeAfter = !controller.showBeforeAfter\n            }\n            QuickActionChip(if (controller.showRightPanel) \"Panels: ON\" else \"Panels\", true, controller.showRightPanel) {\n                controller.showRightPanel = !controller.showRightPanel\n            }\n        }\n    }\n}\n\n@Composable\nprivate fun QuickActionChip(label: String, enabled: Boolean, highlighted: Boolean = false, onClick: () -> Unit) {\n    Surface(\n        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),\n        shape = RoundedCornerShape(6.dp),\n        color = if (highlighted) StudioColors.AccentCyan.copy(alpha = 0.22f) else StudioColors.BgElevated,\n        border = BorderStroke(1.dp, if (highlighted) StudioColors.AccentCyan else StudioColors.Border)\n    ) {\n        Text(\n            text = label,\n            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),\n            fontSize = 11.sp,\n            color = when {\n                !enabled -> StudioColors.TextSecondary.copy(alpha = 0.4f)\n                highlighted -> StudioColors.AccentCyan\n                else -> StudioColors.TextPrimary\n            }\n        )\n    }\n}\n\n@Composable\nfun LeftToolsRail(controller: StudioController) {\n    Column(\n        modifier = Modifier\n            .width(54.dp)\n            .fillMaxHeight()\n            .background(StudioColors.BgMenu)\n            .verticalScroll(rememberScrollState())\n            .padding(vertical = 6.dp, horizontal = 4.dp),\n        horizontalAlignment = Alignment.CenterHorizontally,\n        verticalArrangement = Arrangement.spacedBy(4.dp)\n    ) {\n        ToolType.entries.forEach { tool ->\n            val active = controller.activeTool == tool\n            Surface(\n                modifier = Modifier\n                    .fillMaxWidth()\n                    .clickable {\n                        controller.activeTool = tool\n                        controller.statusText = \"Tool: ${tool.label}\"\n                        if (tool == ToolType.TEXT && controller.activeLayer?.kind == LayerKind.TEXT) {\n                            controller.showTextEditorDialog = true\n                        }\n                    },\n                shape = RoundedCornerShape(8.dp),\n                color = if (active) StudioColors.AccentCyan.copy(alpha = 0.2f) else Color.Transparent,\n                border = if (active) BorderStroke(1.dp, StudioColors.AccentCyan) else null\n            ) {\n                Column(\n                    modifier = Modifier.padding(vertical = 5.dp),\n                    horizontalAlignment = Alignment.CenterHorizontally\n                ) {\n                    ToolVectorIcon(tool = tool, tint = if (active) StudioColors.AccentCyan else StudioColors.TextPrimary)\n                    Text(\n                        text = tool.label,\n                        fontSize = 8.sp,\n                        color = if (active) StudioColors.AccentCyan else StudioColors.TextSecondary,\n                        maxLines = 1,\n                        overflow = TextOverflow.Clip\n                    )\n                }\n            }\n        }\n    }\n}\n\n@Composable\nfun BottomStatusBar(controller: StudioController) {\n    val doc = controller.currentDoc\n    Surface(color = StudioColors.BgMenu, border = BorderStroke(1.dp, StudioColors.Border)) {\n        Row(\n            modifier = Modifier\n                .fillMaxWidth()\n                .padding(horizontal = 10.dp, vertical = 6.dp),\n            horizontalArrangement = Arrangement.SpaceBetween,\n            verticalAlignment = Alignment.CenterVertically\n        ) {\n            Text(\n                text = if (doc != null) \"${doc.width}×${doc.height}px • ${(controller.zoomScale * 100).roundToInt()}%\" else \"No Document\",\n                fontSize = 11.sp,\n                fontFamily = FontFamily.Monospace,\n                color = StudioColors.AccentCyan\n            )\n            Text(\n                text = controller.statusText,\n                fontSize = 11.sp,\n                color = StudioColors.TextSecondary,\n                maxLines = 1,\n                overflow = TextOverflow.Ellipsis,\n                modifier = Modifier.padding(start = 8.dp)\n            )\n        }\n    }\n}",
  "block6": "@Composable\nfun StudioCanvasWorkspace(controller: StudioController) {\n    val doc = controller.currentDoc\n    val composite = controller.compositeBitmap\n    var boxSize by remember { mutableStateOf(IntSize.Zero) }\n    var strokeStartDoc by remember { mutableStateOf<Offset?>(null) }\n    var strokePrevDoc by remember { mutableStateOf<Offset?>(null) }\n    var dragPreviewRect by remember { mutableStateOf<RectF?>(null) }\n    var setCloneNextTap by remember { mutableStateOf(false) }\n    var cloneDelta by remember { mutableStateOf<Offset?>(null) }\n\n    if (doc == null || composite == null) {\n        Box(modifier = Modifier.fillMaxSize().background(StudioColors.BgRoot), contentAlignment = Alignment.Center) {\n            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {\n                PixelForgeLogo(size = 56.dp)\n                Text(\"No Active Document\", color = StudioColors.TextPrimary, fontWeight = FontWeight.SemiBold)\n                Button(\n                    onClick = { controller.showNewDocDialog = true },\n                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan, contentColor = Color(0xFF07131F))\n                ) {\n                    Text(\"Create Canvas\")\n                }\n            }\n        }\n        return\n    }\n\n    val fitScale = remember(boxSize, doc.width, doc.height) {\n        if (boxSize.width == 0 || boxSize.height == 0) 1f\n        else min((boxSize.width * 0.9f) / doc.width, (boxSize.height * 0.9f) / doc.height)\n    }\n    val totalScale = fitScale * controller.zoomScale\n    val leftPx = (boxSize.width - doc.width * totalScale) / 2f + controller.panOffset.x\n    val topPx = (boxSize.height - doc.height * totalScale) / 2f + controller.panOffset.y\n\n    fun screenToDoc(pt: Offset): Offset = Offset((pt.x - leftPx) / totalScale, (pt.y - topPx) / totalScale)\n\n    val displayBmp = remember(composite, controller.renderVersion, controller.showBeforeAfter, controller.beforeAfterRatio, controller.beforeSnapshot) {\n        val before = controller.beforeSnapshot\n        if (controller.showBeforeAfter && before != null) {\n            val out = PixelEngine.createBitmap(doc.width, doc.height)\n            val c = android.graphics.Canvas(out)\n            c.drawBitmap(composite, 0f, 0f, null)\n            val splitX = (doc.width * controller.beforeAfterRatio).roundToInt().coerceIn(0, doc.width)\n            c.save()\n            c.clipRect(0, 0, splitX, doc.height)\n            val scaledBefore = if (before.width != doc.width || before.height != doc.height) {\n                Bitmap.createScaledBitmap(before, doc.width, doc.height, true)\n            } else before\n            c.drawBitmap(scaledBefore, 0f, 0f, null)\n            c.restore()\n            out\n        } else composite\n    }\n\n    Box(\n        modifier = Modifier\n            .fillMaxSize()\n            .background(Color(0xFF0D0F13))\n            .clipToBounds()\n            .onSizeChanged { boxSize = it }\n            .pointerInput(doc.id, controller.activeTool, controller.selectionMode, controller.shapeKind, setCloneNextTap, totalScale, leftPx, topPx) {\n                awaitPointerEventScope {\n                    var activePointerId: Long? = null\n                    var dragging = false\n                    var gestureMoved = false\n                    while (true) {\n                        val event = awaitPointerEvent()\n                        val pressed = event.changes.filter { it.pressed }\n                        if (pressed.size >= 2) {\n                            val p0 = pressed[0].position\n                            val p1 = pressed[1].position\n                            val prev0 = pressed[0].previousPosition\n                            val prev1 = pressed[1].previousPosition\n                            val prevDist = hypot(prev1.x - prev0.x, prev1.y - prev0.y).coerceAtLeast(1f)\n                            val currDist = hypot(p1.x - p0.x, p1.y - p0.y).coerceAtLeast(1f)\n                            val prevC = Offset((prev0.x + prev1.x) / 2f, (prev0.y + prev1.y) / 2f)\n                            val currC = Offset((p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f)\n                            controller.zoomScale = (controller.zoomScale * (currDist / prevDist)).coerceIn(0.25f, 8f)\n                            controller.panOffset += (currC - prevC)\n                            pressed.forEach { it.consume() }\n                            dragging = false\n                            activePointerId = null\n                            continue\n                        }\n                        val ch = event.changes.firstOrNull() ?: continue\n                        val screenPt = ch.position\n                        val docPt = screenToDoc(screenPt)\n\n                        if (ch.pressed && !dragging) {\n                            activePointerId = ch.id.value\n                            dragging = true\n                            gestureMoved = false\n                            strokeStartDoc = docPt\n                            strokePrevDoc = docPt\n\n                            if (setCloneNextTap && (controller.activeTool == ToolType.CLONE_STAMP || controller.activeTool == ToolType.HEALING)) {\n                                controller.cloneSourceDocPt = docPt\n                                setCloneNextTap = false\n                                controller.statusText = \"Clone source set (${docPt.x.roundToInt()}, ${docPt.y.roundToInt()})\"\n                                ch.consume()\n                                continue\n                            }\n\n                            when (controller.activeTool) {\n                                ToolType.BRUSH, ToolType.PENCIL, ToolType.ERASER, ToolType.CLONE_STAMP, ToolType.HEALING,\n                                ToolType.BLUR, ToolType.SHARPEN, ToolType.SMUDGE, ToolType.DODGE, ToolType.BURN -> {\n                                    val layer = controller.ensureActiveRasterLayer()\n                                    if (layer?.bitmap != null) {\n                                        controller.pushHistory(controller.activeTool.label)\n                                        if (controller.activeTool == ToolType.CLONE_STAMP || controller.activeTool == ToolType.HEALING) {\n                                            val srcPt = controller.cloneSourceDocPt ?: Offset(docPt.x - 40f, docPt.y - 40f)\n                                            cloneDelta = srcPt - docPt\n                                        }\n                                        ToolPixelOps.drawStrokeSegment(\n                                            target = layer.bitmap,\n                                            selectionMask = doc.selection.maskBitmap,\n                                            tool = controller.activeTool,\n                                            from = docPt,\n                                            to = docPt,\n                                            colorArgb = controller.primaryColor,\n                                            secondaryArgb = controller.secondaryColor,\n                                            brushSize = controller.brushSize,\n                                            opacity = controller.brushOpacity,\n                                            hardness = controller.brushHardness,\n                                            cloneOffset = cloneDelta,\n                                            referenceBitmap = controller.compositeBitmap\n                                        )\n                                        controller.recomposite()\n                                    }\n                                }\n                                ToolType.MOVE -> controller.pushHistory(\"Move Layer\")\n                                ToolType.SELECTION -> {\n                                    if (controller.selectionMode == SelectionMode.LASSO) {\n                                        controller.lassoPoints.clear()\n                                        controller.lassoPoints.add(docPt)\n                                    }\n                                }\n                                else -> Unit\n                            }\n                            ch.consume()\n                        } else if (ch.pressed && dragging && ch.id.value == activePointerId) {\n                            val deltaScreen = ch.position - ch.previousPosition\n                            if (hypot(deltaScreen.x, deltaScreen.y) > 1.5f) gestureMoved = true\n                            val prevDoc = strokePrevDoc ?: docPt\n                            when (controller.activeTool) {\n                                ToolType.HAND -> controller.panOffset += deltaScreen\n                                ToolType.ZOOM -> {\n                                    val zFactor = (1f - deltaScreen.y * 0.005f).coerceIn(0.9f, 1.1f)\n                                    controller.zoomScale = (controller.zoomScale * zFactor).coerceIn(0.25f, 8f)\n                                }\n                                ToolType.MOVE -> {\n                                    val deltaDoc = deltaScreen / totalScale\n                                    val activeId = controller.activeLayer?.id\n                                    if (activeId != null && controller.activeLayer?.locked != true) {\n                                        controller.updateCurrentDoc { d ->\n                                            d.copy(layers = d.layers.map { if (it.id == activeId) it.copy(offsetX = it.offsetX + deltaDoc.x, offsetY = it.offsetY + deltaDoc.y) else it })\n                                        }\n                                    }\n                                }\n                                ToolType.BRUSH, ToolType.PENCIL, ToolType.ERASER, ToolType.CLONE_STAMP, ToolType.HEALING,\n                                ToolType.BLUR, ToolType.SHARPEN, ToolType.SMUDGE, ToolType.DODGE, ToolType.BURN -> {\n                                    val bmp = controller.activeLayer?.bitmap\n                                    if (bmp != null && controller.activeLayer?.locked != true) {\n                                        ToolPixelOps.drawStrokeSegment(\n                                            target = bmp,\n                                            selectionMask = doc.selection.maskBitmap,\n                                            tool = controller.activeTool,\n                                            from = prevDoc,\n                                            to = docPt,\n                                            colorArgb = controller.primaryColor,\n                                            secondaryArgb = controller.secondaryColor,\n                                            brushSize = controller.brushSize,\n                                            opacity = controller.brushOpacity,\n                                            hardness = controller.brushHardness,\n                                            cloneOffset = cloneDelta,\n                                            referenceBitmap = controller.compositeBitmap\n                                        )\n                                        controller.recomposite()\n                                    }\n                                }\n                                ToolType.SELECTION -> {\n                                    val st = strokeStartDoc ?: docPt\n                                    if (controller.selectionMode == SelectionMode.LASSO) {\n                                        controller.lassoPoints.add(docPt)\n                                    } else if (controller.selectionMode == SelectionMode.RECTANGULAR || controller.selectionMode == SelectionMode.ELLIPTICAL) {\n                                        dragPreviewRect = RectF(min(st.x, docPt.x), min(st.y, docPt.y), max(st.x, docPt.x), max(st.y, docPt.y))\n                                    }\n                                }\n                                ToolType.CROP -> {\n                                    val st = strokeStartDoc ?: docPt\n                                    val cr = RectF(\n                                        min(st.x, docPt.x).coerceIn(0f, doc.width.toFloat()),\n                                        min(st.y, docPt.y).coerceIn(0f, doc.height.toFloat()),\n                                        max(st.x, docPt.x).coerceIn(0f, doc.width.toFloat()),\n                                        max(st.y, docPt.y).coerceIn(0f, doc.height.toFloat())\n                                    )\n                                    controller.activeCropRect = cr\n                                }\n                                ToolType.SHAPE, ToolType.GRADIENT -> {\n                                    val st = strokeStartDoc ?: docPt\n                                    dragPreviewRect = RectF(st.x, st.y, docPt.x, docPt.y)\n                                }\n                                else -> Unit\n                            }\n                            strokePrevDoc = docPt\n                            ch.consume()\n                        } else if (!ch.pressed && dragging && ch.id.value == activePointerId) {\n                            val st = strokeStartDoc ?: docPt\n                            when (controller.activeTool) {\n                                ToolType.EYEDROPPER -> {\n                                    val pxX = docPt.x.roundToInt().coerceIn(0, composite.width - 1)\n                                    val pxY = docPt.y.roundToInt().coerceIn(0, composite.height - 1)\n                                    val picked = composite.getPixel(pxX, pxY)\n                                    controller.primaryColor = picked\n                                    if (!controller.swatches.contains(picked)) controller.swatches.add(0, picked)\n                                    controller.statusText = \"Picked color #${Integer.toHexString(picked).uppercase()}\"\n                                }\n                                ToolType.BUCKET -> {\n                                    val layer = controller.ensureActiveRasterLayer()\n                                    val bmp = layer?.bitmap\n                                    if (bmp != null) {\n                                        controller.pushHistory(\"Paint Bucket\")\n                                        ToolPixelOps.floodFill(bmp, doc.selection.maskBitmap, docPt.x.roundToInt(), docPt.y.roundToInt(), controller.primaryColor, controller.wandTolerance)\n                                        controller.recomposite()\n                                    }\n                                }\n                                ToolType.GRADIENT -> {\n                                    val layer = controller.ensureActiveRasterLayer()\n                                    val bmp = layer?.bitmap\n                                    if (bmp != null && gestureMoved) {\n                                        controller.pushHistory(\"Gradient\")\n                                        ToolPixelOps.applyGradient(bmp, doc.selection.maskBitmap, st, docPt, controller.primaryColor, controller.secondaryColor, controller.brushOpacity)\n                                        controller.recomposite()\n                                    }\n                                }\n                                ToolType.PEN -> {\n                                    controller.penPoints.add(docPt)\n                                    controller.statusText = \"Pen points: ${controller.penPoints.size}\"\n                                }\n                                ToolType.TEXT -> {\n                                    if (controller.activeLayer?.kind != LayerKind.TEXT) controller.addLayer(LayerKind.TEXT)\n                                    else controller.showTextEditorDialog = true\n                                }\n                                ToolType.SHAPE -> {\n                                    if (gestureMoved) {\n                                        val nl = (min(st.x, docPt.x) / doc.width).coerceIn(0f, 1f)\n                                        val nt = (min(st.y, docPt.y) / doc.height).coerceIn(0f, 1f)\n                                        val nr = (max(st.x, docPt.x) / doc.width).coerceIn(nl + 0.02f, 1f)\n                                        val nb = (max(st.y, docPt.y) / doc.height).coerceIn(nt + 0.02f, 1f)\n                                        controller.pushHistory(\"Draw ${controller.shapeKind.label}\")\n                                        val shapeLayer = StudioLayer(\n                                            name = controller.shapeKind.label,\n                                            kind = LayerKind.SHAPE,\n                                            shapeData = ShapeLayerData(\n                                                kind = controller.shapeKind,\n                                                fillArgb = controller.primaryColor,\n                                                strokeArgb = controller.secondaryColor,\n                                                normLeft = nl, normTop = nt, normRight = nr, normBottom = nb\n                                            )\n                                        )\n                                        controller.updateCurrentDoc { it.copy(layers = it.layers + shapeLayer, activeLayerId = shapeLayer.id) }\n                                    }\n                                }\n                                ToolType.SELECTION -> {\n                                    when (controller.selectionMode) {\n                                        SelectionMode.RECTANGULAR, SelectionMode.ELLIPTICAL -> {\n                                            dragPreviewRect?.let { r ->\n                                                if (r.width() > 4f && r.height() > 4f) {\n                                                    val mask = SelectionEngine.rectMask(doc.width, doc.height, r, controller.selectionMode == SelectionMode.ELLIPTICAL)\n                                                    controller.updateCurrentDoc { it.copy(selection = SelectionState(active = true, maskBitmap = mask)) }\n                                                }\n                                            }\n                                        }\n                                        SelectionMode.LASSO -> {\n                                            if (controller.lassoPoints.size >= 3) {\n                                                val mask = SelectionEngine.lassoMask(doc.width, doc.height, controller.lassoPoints.toList())\n                                                controller.updateCurrentDoc { it.copy(selection = SelectionState(active = true, maskBitmap = mask)) }\n                                            }\n                                        }\n                                        SelectionMode.POLYGONAL -> {\n                                            controller.lassoPoints.add(docPt)\n                                            controller.statusText = \"Poly vertices: ${controller.lassoPoints.size}\"\n                                        }\n                                        SelectionMode.MAGIC_WAND, SelectionMode.QUICK_SELECT -> {\n                                            val mask = SelectionEngine.magicWandMask(\n                                                composite,\n                                                docPt.x.roundToInt().coerceIn(0, doc.width - 1),\n                                                docPt.y.roundToInt().coerceIn(0, doc.height - 1),\n                                                controller.wandTolerance,\n                                                controller.selectionMode == SelectionMode.QUICK_SELECT\n                                            )\n                                            controller.updateCurrentDoc { it.copy(selection = SelectionState(active = true, maskBitmap = mask)) }\n                                        }\n                                    }\n                                }\n                                ToolType.ZOOM -> {\n                                    if (!gestureMoved) controller.zoomScale = (controller.zoomScale * 1.25f).coerceAtMost(8f)\n                                }\n                                else -> Unit\n                            }\n                            dragPreviewRect = null\n                            dragging = false\n                            activePointerId = null\n                            ch.consume()\n                        }\n                    }\n                }\n            }\n    ) {\n        Canvas(modifier = Modifier.fillMaxSize()) {\n            drawContext.canvas.save()\n            drawContext.transform.translate(left = leftPx, top = topPx)\n            drawContext.transform.scale(scaleX = totalScale, scaleY = totalScale, pivot = Offset.Zero)\n\n            val tile = 24f\n            val cols = (doc.width / tile).toInt() + 1\n            val rows = (doc.height / tile).toInt() + 1\n            for (r in 0 until rows) {\n                for (c in 0 until cols) {\n                    val cw = min(tile, doc.width - c * tile)\n                    val ch = min(tile, doc.height - r * tile)\n                    if (cw > 0f && ch > 0f) {\n                        drawRect(\n                            color = if ((r + c) % 2 == 0) Color(0xFF2B303B) else Color(0xFF20242D),\n                            topLeft = Offset(c * tile, r * tile),\n                            size = Size(cw, ch)\n                        )\n                    }\n                }\n            }\n\n            drawImage(image = displayBmp.asImageBitmap(), topLeft = Offset.Zero)\n\n            doc.selection.maskBitmap?.let { m ->\n                drawImage(image = m.asImageBitmap(), topLeft = Offset.Zero, alpha = 0.22f)\n            }\n\n            if (controller.showGridOverlay) {\n                val step = max(64f, doc.width / 10f)\n                var gx = step\n                while (gx < doc.width) {\n                    drawLine(Color.White.copy(alpha = 0.22f), Offset(gx, 0f), Offset(gx, doc.height.toFloat()), strokeWidth = 1f / totalScale)\n                    gx += step\n                }\n                var gy = step\n                while (gy < doc.height) {\n                    drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, gy), Offset(doc.width.toFloat(), gy), strokeWidth = 1f / totalScale)\n                    gy += step\n                }\n            }\n\n            if (controller.activeTool == ToolType.CROP) {\n                controller.activeCropRect?.let { cr ->\n                    drawRect(\n                        color = StudioColors.AccentCyan,\n                        topLeft = Offset(cr.left, cr.top),\n                        size = Size(cr.width(), cr.height()),\n                        style = Stroke(width = 2.5f / totalScale)\n                    )\n                }\n            }\n\n            dragPreviewRect?.let { r ->\n                if (controller.activeTool == ToolType.GRADIENT) {\n                    drawLine(StudioColors.AccentCyan, Offset(r.left, r.top), Offset(r.right, r.bottom), strokeWidth = 3f / totalScale)\n                } else {\n                    drawRect(\n                        color = StudioColors.AccentCyan,\n                        topLeft = Offset(min(r.left, r.right), min(r.top, r.bottom)),\n                        size = Size(abs(r.width()), abs(r.height())),\n                        style = Stroke(width = 2f / totalScale, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f / totalScale, 8f / totalScale)))\n                    )\n                }\n            }\n\n            if (controller.penPoints.isNotEmpty()) {\n                val p = Path().apply {\n                    moveTo(controller.penPoints.first().x, controller.penPoints.first().y)\n                    controller.penPoints.drop(1).forEach { lineTo(it.x, it.y) }\n                }\n                drawPath(p, StudioColors.AccentTeal, style = Stroke(width = 3f / totalScale))\n                controller.penPoints.forEach { pt -> drawCircle(StudioColors.AccentCyan, 6f / totalScale, pt) }\n            }\n\n            if (controller.lassoPoints.size >= 2 && controller.activeTool == ToolType.SELECTION) {\n                val p = Path().apply {\n                    moveTo(controller.lassoPoints.first().x, controller.lassoPoints.first().y)\n                    controller.lassoPoints.drop(1).forEach { lineTo(it.x, it.y) }\n                }\n                drawPath(p, StudioColors.Warning, style = Stroke(width = 2f / totalScale))\n            }\n\n            controller.cloneSourceDocPt?.let { sp ->\n                if (controller.activeTool == ToolType.CLONE_STAMP || controller.activeTool == ToolType.HEALING) {\n                    drawCircle(StudioColors.Warning, 12f / totalScale, sp, style = Stroke(width = 2f / totalScale))\n                }\n            }\n\n            if (controller.showBeforeAfter) {\n                val sx = doc.width * controller.beforeAfterRatio\n                drawLine(StudioColors.AccentCyan, Offset(sx, 0f), Offset(sx, doc.height.toFloat()), strokeWidth = 3f / totalScale)\n            }\n\n            drawRect(\n                color = StudioColors.Border,\n                topLeft = Offset.Zero,\n                size = Size(doc.width.toFloat(), doc.height.toFloat()),\n                style = Stroke(width = 1.5f / totalScale)\n            )\n            drawContext.canvas.restore()\n        }\n\n        Row(\n            modifier = Modifier\n                .align(Alignment.BottomCenter)\n                .padding(8.dp)\n                .horizontalScroll(rememberScrollState()),\n            horizontalArrangement = Arrangement.spacedBy(8.dp)\n        ) {\n            if (controller.activeTool == ToolType.CROP && controller.activeCropRect != null) {\n                CanvasFloatingPill(\"Apply Crop\") {\n                    controller.activeCropRect?.let { cr ->\n                        controller.pushHistory(\"Crop\")\n                        controller.updateCurrentDoc { TransformEngine.cropDocument(it, cr) }\n                        controller.activeCropRect = RectF(0f, 0f, (controller.currentDoc?.width ?: 100).toFloat(), (controller.currentDoc?.height ?: 100).toFloat())\n                    }\n                }\n            }\n            if (controller.activeTool == ToolType.PEN && controller.penPoints.size >= 2) {\n                CanvasFloatingPill(\"Stroke Pen\") {\n                    val layer = controller.ensureActiveRasterLayer()\n                    val bmp = layer?.bitmap\n                    if (bmp != null) {\n                        controller.pushHistory(\"Stroke Pen Path\")\n                        for (i in 0 until controller.penPoints.lastIndex) {\n                            ToolPixelOps.drawStrokeSegment(\n                                target = bmp,\n                                selectionMask = doc.selection.maskBitmap,\n                                tool = ToolType.BRUSH,\n                                from = controller.penPoints[i],\n                                to = controller.penPoints[i + 1],\n                                colorArgb = controller.primaryColor,\n                                secondaryArgb = controller.secondaryColor,\n                                brushSize = controller.brushSize,\n                                opacity = controller.brushOpacity,\n                                hardness = 0.9f\n                            )\n                        }\n                        controller.penPoints.clear()\n                        controller.recomposite()\n                    }\n                }\n                CanvasFloatingPill(\"Clear Pen\") { controller.penPoints.clear() }\n            }\n            if (controller.activeTool == ToolType.SELECTION && controller.selectionMode == SelectionMode.POLYGONAL && controller.lassoPoints.size >= 3) {\n                CanvasFloatingPill(\"Close Poly Selection\") {\n                    val mask = SelectionEngine.lassoMask(doc.width, doc.height, controller.lassoPoints.toList())\n                    controller.updateCurrentDoc { it.copy(selection = SelectionState(active = true, maskBitmap = mask)) }\n                    controller.lassoPoints.clear()\n                }\n            }\n            if (controller.activeTool == ToolType.CLONE_STAMP || controller.activeTool == ToolType.HEALING) {\n                CanvasFloatingPill(if (setCloneNextTap) \"Tap Canvas For Source...\" else \"Pick Clone Source\") {\n                    setCloneNextTap = true\n                }\n            }\n            if (controller.showBeforeAfter) {\n                Surface(shape = RoundedCornerShape(12.dp), color = StudioColors.BgPanel.copy(alpha = 0.92f), border = BorderStroke(1.dp, StudioColors.Border)) {\n                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {\n                        Text(\"Split\", fontSize = 11.sp, color = StudioColors.TextPrimary)\n                        Slider(\n                            value = controller.beforeAfterRatio,\n                            onValueChange = { controller.beforeAfterRatio = it },\n                            modifier = Modifier.width(120.dp),\n                            colors = SliderDefaults.colors(thumbColor = StudioColors.AccentCyan, activeTrackColor = StudioColors.AccentCyan)\n                        )\n                    }\n                }\n            }\n        }\n    }\n}\n\n@Composable\nprivate fun CanvasFloatingPill(label: String, onClick: () -> Unit) {\n    Button(\n        onClick = onClick,\n        shape = RoundedCornerShape(20.dp),\n        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),\n        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan, contentColor = Color(0xFF07131F))\n    ) {\n        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)\n    }\n}"
}
{
  "block7": "@Composable\nfun RightStudioPanels(controller: StudioController) {\n    Column(\n        modifier = Modifier\n            .width(210.dp)\n            .fillMaxHeight()\n            .background(StudioColors.BgPanel)\n    ) {\n        Row(\n            modifier = Modifier\n                .fillMaxWidth()\n                .horizontalScroll(rememberScrollState())\n                .background(StudioColors.BgMenu)\n                .padding(4.dp),\n            horizontalArrangement = Arrangement.spacedBy(4.dp)\n        ) {\n            RightPanelTab.entries.forEach { tab ->\n                val selected = controller.activeRightTab == tab\n                Surface(\n                    modifier = Modifier.clickable { controller.activeRightTab = tab },\n                    shape = RoundedCornerShape(6.dp),\n                    color = if (selected) StudioColors.AccentCyan.copy(alpha = 0.2f) else Color.Transparent,\n                    border = if (selected) BorderStroke(1.dp, StudioColors.AccentCyan) else null\n                ) {\n                    Text(\n                        text = tab.label,\n                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),\n                        fontSize = 11.sp,\n                        color = if (selected) StudioColors.AccentCyan else StudioColors.TextSecondary\n                    )\n                }\n            }\n        }\n        HorizontalDivider(color = StudioColors.Border)\n        Column(\n            modifier = Modifier\n                .weight(1f)\n                .fillMaxWidth()\n                .verticalScroll(rememberScrollState())\n                .padding(8.dp),\n            verticalArrangement = Arrangement.spacedBy(8.dp)\n        ) {\n            when (controller.activeRightTab) {\n                RightPanelTab.LAYERS -> LayersPanelContent(controller)\n                RightPanelTab.PROPERTIES -> PropertiesPanelContent(controller)\n                RightPanelTab.COLOR -> ColorPanelContent(controller)\n                RightPanelTab.SWATCHES -> SwatchesPanelContent(controller)\n                RightPanelTab.HISTORY -> HistoryPanelContent(controller)\n                RightPanelTab.TOOL_SETTINGS -> ToolSettingsPanelContent(controller)\n            }\n        }\n    }\n}\n\n@Composable\nprivate fun PanelBtn(label: String, onClick: () -> Unit) {\n    Surface(\n        modifier = Modifier.clickable(onClick = onClick),\n        shape = RoundedCornerShape(6.dp),\n        color = StudioColors.BgElevated,\n        border = BorderStroke(1.dp, StudioColors.Border)\n    ) {\n        Text(\n            text = label,\n            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),\n            fontSize = 10.sp,\n            color = StudioColors.TextPrimary\n        )\n    }\n}\n\n@Composable\nprivate fun LayersPanelContent(controller: StudioController) {\n    val doc = controller.currentDoc ?: return\n    val active = controller.activeLayer\n    var blendMenuOpen by remember { mutableStateOf(false) }\n    var renameText by remember(active?.id) { mutableStateOf(active?.name ?: \"\") }\n\n    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {\n        PanelBtn(\"+Raster\") { controller.addLayer(LayerKind.RASTER) }\n        PanelBtn(\"+Text\") { controller.addLayer(LayerKind.TEXT) }\n        PanelBtn(\"+Shape\") { controller.addLayer(LayerKind.SHAPE) }\n        PanelBtn(\"+Group\") { controller.addLayer(LayerKind.GROUP) }\n    }\n    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {\n        PanelBtn(\"Dup\") { controller.duplicateActiveLayer() }\n        PanelBtn(\"Del\") { controller.deleteActiveLayer() }\n        PanelBtn(\"Up\") { controller.moveActiveLayerOrder(true) }\n        PanelBtn(\"Dn\") { controller.moveActiveLayerOrder(false) }\n        PanelBtn(\"Merge\") { controller.mergeDownActiveLayer() }\n        PanelBtn(\"Flat\") { controller.flattenAllLayers() }\n    }\n\n    if (active != null) {\n        Text(\"Opacity: ${(active.opacity * 100).roundToInt()}%\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n        Slider(\n            value = active.opacity,\n            onValueChange = { v ->\n                controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == active.id) it.copy(opacity = v) else it }) }\n            },\n            colors = SliderDefaults.colors(thumbColor = StudioColors.AccentCyan, activeTrackColor = StudioColors.AccentCyan)\n        )\n        Box {\n            Surface(\n                modifier = Modifier.fillMaxWidth().clickable { blendMenuOpen = true },\n                shape = RoundedCornerShape(6.dp),\n                color = StudioColors.BgElevated,\n                border = BorderStroke(1.dp, StudioColors.Border)\n            ) {\n                Text(\"Blend: ${active.blendMode.label}\", modifier = Modifier.padding(8.dp), fontSize = 11.sp, color = StudioColors.TextPrimary)\n            }\n            DropdownMenu(expanded = blendMenuOpen, onDismissRequest = { blendMenuOpen = false }, containerColor = StudioColors.BgPanel) {\n                BlendModeType.entries.forEach { bm ->\n                    DropdownMenuItem(\n                        text = { Text(bm.label, fontSize = 12.sp, color = StudioColors.TextPrimary) },\n                        onClick = {\n                            blendMenuOpen = false\n                            controller.pushHistory(\"Blend ${bm.label}\")\n                            controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == active.id) it.copy(blendMode = bm) else it }) }\n                        }\n                    )\n                }\n            }\n        }\n        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {\n            PanelBtn(if (active.maskEnabled) \"Mask: ON\" else \"Mask: OFF\") {\n                controller.pushHistory(\"Toggle Mask\")\n                val m = active.maskBitmap ?: PixelEngine.createBitmap(doc.width, doc.height, android.graphics.Color.WHITE)\n                controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == active.id) it.copy(maskEnabled = !it.maskEnabled, maskBitmap = m) else it }) }\n            }\n            PanelBtn(if (active.clippingMask) \"Clip: ON\" else \"Clip: OFF\") {\n                controller.pushHistory(\"Toggle Clipping\")\n                controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == active.id) it.copy(clippingMask = !it.clippingMask) else it }) }\n            }\n        }\n        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {\n            OutlinedTextField(\n                value = renameText,\n                onValueChange = { renameText = it },\n                singleLine = true,\n                modifier = Modifier.weight(1f),\n                label = { Text(\"Rename\", fontSize = 10.sp) }\n            )\n            PanelBtn(\"Set\") {\n                if (renameText.isNotBlank()) {\n                    controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == active.id) it.copy(name = renameText.trim()) else it }) }\n                }\n            }\n        }\n    }\n\n    HorizontalDivider(color = StudioColors.Border)\n    doc.layers.asReversed().forEach { layer ->\n        val isSel = layer.id == doc.activeLayerId\n        Surface(\n            modifier = Modifier\n                .fillMaxWidth()\n                .clickable { controller.updateCurrentDoc { it.copy(activeLayerId = layer.id) } },\n            shape = RoundedCornerShape(8.dp),\n            color = if (isSel) StudioColors.AccentCyan.copy(alpha = 0.16f) else StudioColors.BgElevated,\n            border = BorderStroke(1.dp, if (isSel) StudioColors.AccentCyan else StudioColors.Border)\n        ) {\n            Row(\n                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),\n                verticalAlignment = Alignment.CenterVertically,\n                horizontalArrangement = Arrangement.SpaceBetween\n            ) {\n                Column(modifier = Modifier.weight(1f)) {\n                    Text(layer.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = StudioColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)\n                    Text(\n                        \"${layer.kind.label}${(if (layer.clippingMask) \" • Clip\" else \"\")}${(if (layer.maskEnabled) \" • Mask\" else \"\")}\",\n                        fontSize = 9.sp,\n                        color = StudioColors.TextSecondary\n                    )\n                }\n                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {\n                    PanelBtn(if (layer.visible) \"Eye\" else \"Off\") {\n                        controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(visible = !it.visible) else it }) }\n                    }\n                    PanelBtn(if (layer.locked) \"Lock\" else \"Open\") {\n                        controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(locked = !it.locked) else it }) }\n                    }\n                }\n            }\n        }\n    }\n}\n\n@Composable\nprivate fun PropertiesPanelContent(controller: StudioController) {\n    val layer = controller.activeLayer ?: run { Text(\"No active layer\", color = StudioColors.TextSecondary); return }\n    Text(layer.name, fontWeight = FontWeight.Bold, color = StudioColors.AccentCyan, fontSize = 13.sp)\n    Text(\"Type: ${layer.kind.label}\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Text(\"Scale: ${(layer.scaleX * 100).roundToInt()}%\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(\n        value = layer.scaleX,\n        onValueChange = { s -> controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(scaleX = s, scaleY = s) else it }) } },\n        valueRange = 0.2f..3f,\n        colors = SliderDefaults.colors(thumbColor = StudioColors.AccentCyan, activeTrackColor = StudioColors.AccentCyan)\n    )\n    Text(\"Rotation: ${layer.rotationDeg.roundToInt()}°\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(\n        value = layer.rotationDeg,\n        onValueChange = { r -> controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(rotationDeg = r) else it }) } },\n        valueRange = -180f..180f,\n        colors = SliderDefaults.colors(thumbColor = StudioColors.AccentCyan, activeTrackColor = StudioColors.AccentCyan)\n    )\n    Button(onClick = { controller.showAdjustmentsDialog = true }, modifier = Modifier.fillMaxWidth()) { Text(\"Adjustments (17)\", fontSize = 12.sp) }\n    OutlinedButton(onClick = { controller.showFiltersDialog = true }, modifier = Modifier.fillMaxWidth()) { Text(\"Filters (12)\", fontSize = 12.sp) }\n    OutlinedButton(onClick = { controller.showTransformDialog = true }, modifier = Modifier.fillMaxWidth()) { Text(\"Free Transform\", fontSize = 12.sp) }\n    if (layer.kind == LayerKind.TEXT) {\n        Button(onClick = { controller.showTextEditorDialog = true }, modifier = Modifier.fillMaxWidth()) { Text(\"Edit Text Style\", fontSize = 12.sp) }\n    }\n    OutlinedButton(\n        onClick = {\n            controller.pushHistory(\"Reset Transform\")\n            controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(offsetX = 0f, offsetY = 0f, scaleX = 1f, scaleY = 1f, rotationDeg = 0f) else it }) }\n        },\n        modifier = Modifier.fillMaxWidth()\n    ) { Text(\"Reset Layer Transform\", fontSize = 12.sp) }\n}\n\n@Composable\nprivate fun ColorPanelContent(controller: StudioController) {\n    val r = (controller.primaryColor ushr 16) and 0xFF\n    val g = (controller.primaryColor ushr 8) and 0xFF\n    val b = controller.primaryColor and 0xFF\n    val a = (controller.primaryColor ushr 24) and 0xFF\n    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {\n        Box(modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(Color(controller.primaryColor)).border(1.dp, Color.White, RoundedCornerShape(8.dp)))\n        Box(modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(controller.secondaryColor)).border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp)))\n        PanelBtn(\"Swap\") {\n            val tmp = controller.primaryColor\n            controller.primaryColor = controller.secondaryColor\n            controller.secondaryColor = tmp\n        }\n    }\n    Text(\"HEX #${Integer.toHexString(controller.primaryColor).uppercase()}\", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = StudioColors.AccentCyan)\n    Text(\"R: $r\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(value = r.toFloat(), onValueChange = { controller.primaryColor = android.graphics.Color.argb(a, it.roundToInt(), g, b) }, valueRange = 0f..255f)\n    Text(\"G: $g\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(value = g.toFloat(), onValueChange = { controller.primaryColor = android.graphics.Color.argb(a, r, it.roundToInt(), b) }, valueRange = 0f..255f)\n    Text(\"B: $b\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(value = b.toFloat(), onValueChange = { controller.primaryColor = android.graphics.Color.argb(a, r, g, it.roundToInt()) }, valueRange = 0f..255f)\n    Text(\"A: $a\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(value = a.toFloat(), onValueChange = { controller.primaryColor = android.graphics.Color.argb(it.roundToInt(), r, g, b) }, valueRange = 15f..255f)\n    Button(\n        onClick = { if (!controller.swatches.contains(controller.primaryColor)) controller.swatches.add(0, controller.primaryColor) },\n        modifier = Modifier.fillMaxWidth()\n    ) { Text(\"Save Swatch\", fontSize = 12.sp) }\n}\n\n@Composable\nprivate fun SwatchesPanelContent(controller: StudioController) {\n    Text(\"Tap to set Foreground Color\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    val rows = controller.swatches.chunked(4)\n    rows.forEach { rowColors ->\n        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {\n            rowColors.forEach { argb ->\n                Box(\n                    modifier = Modifier\n                        .size(38.dp)\n                        .clip(RoundedCornerShape(8.dp))\n                        .background(Color(argb))\n                        .border(2.dp, if (controller.primaryColor == argb) StudioColors.AccentCyan else StudioColors.Border, RoundedCornerShape(8.dp))\n                        .clickable { controller.primaryColor = argb }\n                )\n            }\n        }\n    }\n}\n\n@Composable\nprivate fun HistoryPanelContent(controller: StudioController) {\n    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {\n        PanelBtn(\"Undo\") { controller.undo() }\n        PanelBtn(\"Redo\") { controller.redo() }\n    }\n    Text(controller.autosaveMessage, fontSize = 10.sp, color = StudioColors.AccentTeal)\n    if (controller.undoStack.isEmpty()) {\n        Text(\"No history steps yet\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    } else {\n        controller.undoStack.asReversed().forEachIndexed { revIdx, entry ->\n            val realIdx = controller.undoStack.lastIndex - revIdx\n            Surface(\n                modifier = Modifier.fillMaxWidth().clickable { controller.jumpToHistory(realIdx) },\n                shape = RoundedCornerShape(6.dp),\n                color = StudioColors.BgElevated,\n                border = BorderStroke(1.dp, StudioColors.Border)\n            ) {\n                Text(\"${realIdx + 1}. ${entry.label}\", modifier = Modifier.padding(8.dp), fontSize = 11.sp, color = StudioColors.TextPrimary)\n            }\n        }\n    }\n}\n\n@Composable\nprivate fun ToolSettingsPanelContent(controller: StudioController) {\n    Text(\"Active: ${controller.activeTool.label}\", fontWeight = FontWeight.Bold, color = StudioColors.AccentCyan, fontSize = 12.sp)\n    Text(\"Size: ${controller.brushSize.roundToInt()} px\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(value = controller.brushSize, onValueChange = { controller.brushSize = it }, valueRange = 2f..150f)\n    Text(\"Opacity: ${(controller.brushOpacity * 100).roundToInt()}%\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(value = controller.brushOpacity, onValueChange = { controller.brushOpacity = it }, valueRange = 0.05f..1f)\n    Text(\"Hardness: ${(controller.brushHardness * 100).roundToInt()}%\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(value = controller.brushHardness, onValueChange = { controller.brushHardness = it }, valueRange = 0.05f..1f)\n    Text(\"Tolerance: ${controller.wandTolerance}\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(value = controller.wandTolerance.toFloat(), onValueChange = { controller.wandTolerance = it.roundToInt() }, valueRange = 4f..140f)\n    Text(\"Selection Mode\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    SelectionMode.entries.forEach { sm ->\n        FilterChip(\n            selected = controller.selectionMode == sm,\n            onClick = { controller.selectionMode = sm; controller.activeTool = ToolType.SELECTION },\n            label = { Text(sm.label, fontSize = 10.sp) }\n        )\n    }\n    Text(\"Shape Kind\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    ShapeKind.entries.forEach { sk ->\n        FilterChip(\n            selected = controller.shapeKind == sk,\n            onClick = { controller.shapeKind = sk; controller.activeTool = ToolType.SHAPE },\n            label = { Text(sk.label, fontSize = 10.sp) }\n        )\n    }\n}",
  "block8": "@Composable\nfun StudioDialogsHost(\n    controller: StudioController,\n    onTriggerExportUri: (ExportFormat, Int, Int, Int) -> Unit\n) {\n    val scope = rememberCoroutineScope()\n\n    if (controller.showNewDocDialog) {\n        NewDocDialog(\n            onDismiss = { controller.showNewDocDialog = false },\n            onCreate = { title, w, h, bg ->\n                controller.createNewDocument(title, w, h, bg)\n                controller.showNewDocDialog = false\n            }\n        )\n    }\n    if (controller.showExportDialog) {\n        val doc = controller.currentDoc\n        if (doc != null) {\n            ExportStudioDialog(\n                doc = doc,\n                onDismiss = { controller.showExportDialog = false },\n                onSaveGallery = { fmt, q, w, h ->\n                    controller.showExportDialog = false\n                    scope.launch {\n                        val ok = controller.exportToGallery(fmt, q, w, h)\n                        controller.statusText = if (ok) \"Saved ${fmt.label} to Pictures/PixelForge Studio\" else \"Gallery export failed\"\n                    }\n                },\n                onSaveAsFile = { fmt, q, w, h ->\n                    controller.showExportDialog = false\n                    onTriggerExportUri(fmt, q, w, h)\n                }\n            )\n        } else controller.showExportDialog = false\n    }\n    if (controller.showAdjustmentsDialog) {\n        val layer = controller.activeLayer\n        if (layer != null) {\n            AdjustmentsStudioDialog(\n                initial = layer.adjustments,\n                onDismiss = { controller.showAdjustmentsDialog = false },\n                onLiveChange = { adj ->\n                    controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(adjustments = adj) else it }) }\n                },\n                onCommit = { adj ->\n                    controller.pushHistory(\"Adjustments\")\n                    controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(adjustments = adj) else it }) }\n                    controller.showAdjustmentsDialog = false\n                }\n            )\n        } else controller.showAdjustmentsDialog = false\n    }\n    if (controller.showFiltersDialog) {\n        FiltersStudioDialog(\n            onDismiss = { controller.showFiltersDialog = false },\n            onApply = { kind, strength ->\n                val layer = controller.ensureActiveRasterLayer()\n                val bmp = layer?.bitmap\n                if (bmp != null) {\n                    controller.pushHistory(kind.label)\n                    controller.showFiltersDialog = false\n                    scope.launch(Dispatchers.Default) {\n                        val res = FilterEngine.applyFilter(bmp, kind, strength)\n                        withContext(Dispatchers.Main) {\n                            controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(bitmap = res) else it }) }\n                            controller.statusText = \"Applied ${kind.label}\"\n                        }\n                    }\n                }\n            }\n        )\n    }\n    if (controller.showResizeDialog) {\n        val doc = controller.currentDoc\n        if (doc != null) {\n            ResizeDocumentDialog(\n                doc = doc,\n                onDismiss = { controller.showResizeDialog = false },\n                onResize = { nw, nh ->\n                    controller.pushHistory(\"Resize ${nw}×${nh}\")\n                    controller.updateCurrentDoc { TransformEngine.resizeDocument(it, nw, nh) }\n                    controller.showResizeDialog = false\n                }\n            )\n        } else controller.showResizeDialog = false\n    }\n    if (controller.showTransformDialog) {\n        val layer = controller.activeLayer\n        val doc = controller.currentDoc\n        if (layer != null && doc != null) {\n            TransformLayerDialog(\n                layer = layer,\n                onDismiss = { controller.showTransformDialog = false },\n                onApply = { sx, sy, rot, topInset, skewY ->\n                    controller.pushHistory(\"Transform Layer\")\n                    val nextLayer = if (abs(topInset) > 1f || abs(skewY) > 1f) {\n                        TransformEngine.perspectiveLayer(layer.copy(scaleX = sx, scaleY = sy, rotationDeg = rot), doc.width, doc.height, topInset, skewY)\n                    } else layer.copy(scaleX = sx, scaleY = sy, rotationDeg = rot)\n                    controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) nextLayer else it }) }\n                    controller.showTransformDialog = false\n                }\n            )\n        } else controller.showTransformDialog = false\n    }\n    if (controller.showTextEditorDialog) {\n        val layer = controller.activeLayer\n        if (layer != null && layer.kind == LayerKind.TEXT) {\n            TextLayerEditorDialog(\n                initial = layer.textData ?: TextLayerData(),\n                onDismiss = { controller.showTextEditorDialog = false },\n                onApply = { td ->\n                    controller.pushHistory(\"Edit Text\")\n                    controller.updateCurrentDoc { d -> d.copy(layers = d.layers.map { if (it.id == layer.id) it.copy(textData = td, name = td.text.take(16).ifBlank { \"Text\" }) else it }) }\n                    controller.showTextEditorDialog = false\n                }\n            )\n        } else controller.showTextEditorDialog = false\n    }\n    if (controller.showRecoveryDialog) {\n        AlertDialog(\n            onDismissRequest = { controller.showRecoveryDialog = false },\n            containerColor = StudioColors.BgPanel,\n            title = { Text(\"Recover Autosaved Project?\", color = StudioColors.TextPrimary) },\n            text = { Text(\"An autosaved .pfstudio.json session was found. Restore it now?\", color = StudioColors.TextSecondary) },\n            confirmButton = {\n                Button(onClick = { controller.recoverAutosave(); controller.showRecoveryDialog = false }) { Text(\"Recover\") }\n            },\n            dismissButton = {\n                TextButton(onClick = { controller.showRecoveryDialog = false }) { Text(\"Skip\") }\n            }\n        )\n    }\n    if (controller.showHelpDialog) {\n        AlertDialog(\n            onDismissRequest = { controller.showHelpDialog = false },\n            containerColor = StudioColors.BgPanel,\n            title = { Text(\"PixelForge Studio Guide\", color = StudioColors.TextPrimary) },\n            text = {\n                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {\n                    Text(\"• Pinch with 2 fingers to Zoom & Pan anytime.\", color = StudioColors.TextSecondary, fontSize = 12.sp)\n                    Text(\"• Tap 'Panels' in the top strip to open Layers, Properties, Color, Swatches, History & Tool Settings.\", color = StudioColors.TextSecondary, fontSize = 12.sp)\n                    Text(\"• Clone/Heal: tap 'Pick Clone Source' pill then tap source point on canvas.\", color = StudioColors.TextSecondary, fontSize = 12.sp)\n                    Text(\"• Portable Projects: File -> Save Project exports .pfstudio.json compatible with the planned web version.\", color = StudioColors.TextSecondary, fontSize = 12.sp)\n                    if (controller.recentProjectNames.isNotEmpty()) {\n                        Text(\"Recent: ${controller.recentProjectNames.joinToString()}\", color = StudioColors.AccentCyan, fontSize = 11.sp)\n                    }\n                }\n            },\n            confirmButton = {\n                TextButton(onClick = { controller.showHelpDialog = false }) { Text(\"OK\", color = StudioColors.AccentCyan) }\n            }\n        )\n    }\n}\n\n@Composable\nprivate fun NewDocDialog(onDismiss: () -> Unit, onCreate: (String, Int, Int, CanvasBackgroundType) -> Unit) {\n    var title by remember { mutableStateOf(\"Untitled-2\") }\n    var wText by remember { mutableStateOf(\"1080\") }\n    var hText by remember { mutableStateOf(\"1080\") }\n    var bg by remember { mutableStateOf(CanvasBackgroundType.TRANSPARENT) }\n    AlertDialog(\n        onDismissRequest = onDismiss,\n        containerColor = StudioColors.BgPanel,\n        title = { Text(\"New Canvas\", color = StudioColors.TextPrimary) },\n        text = {\n            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {\n                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(\"Name\") }, singleLine = true)\n                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {\n                    listOf(\"1080×1080\" to (1080 to 1080), \"1920×1080\" to (1920 to 1080), \"1080×1350\" to (1080 to 1350), \"4K\" to (3840 to 2160)).forEach { (lbl, sz) ->\n                        FilterChip(selected = wText == sz.first.toString() && hText == sz.second.toString(), onClick = { wText = sz.first.toString(); hText = sz.second.toString() }, label = { Text(lbl, fontSize = 10.sp) })\n                    }\n                }\n                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {\n                    OutlinedTextField(value = wText, onValueChange = { wText = it.filter(Char::isDigit).take(4) }, label = { Text(\"W\") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))\n                    OutlinedTextField(value = hText, onValueChange = { hText = it.filter(Char::isDigit).take(4) }, label = { Text(\"H\") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))\n                }\n                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {\n                    CanvasBackgroundType.entries.forEach { b ->\n                        FilterChip(selected = bg == b, onClick = { bg = b }, label = { Text(b.label, fontSize = 10.sp) })\n                    }\n                }\n            }\n        },\n        confirmButton = {\n            Button(onClick = { onCreate(title.ifBlank { \"Untitled\" }, (wText.toIntOrNull() ?: 1080).coerceIn(16, 4096), (hText.toIntOrNull() ?: 1080).coerceIn(16, 4096), bg) }) { Text(\"Create\") }\n        },\n        dismissButton = { TextButton(onClick = onDismiss) { Text(\"Cancel\") } }\n    )\n}\n\n@Composable\nprivate fun ExportStudioDialog(doc: StudioDocument, onDismiss: () -> Unit, onSaveGallery: (ExportFormat, Int, Int, Int) -> Unit, onSaveAsFile: (ExportFormat, Int, Int, Int) -> Unit) {\n    var fmt by remember { mutableStateOf(ExportFormat.PNG) }\n    var quality by remember { mutableFloatStateOf(95f) }\n    var wText by remember { mutableStateOf(doc.width.toString()) }\n    var hText by remember { mutableStateOf(doc.height.toString()) }\n    AlertDialog(\n        onDismissRequest = onDismiss,\n        containerColor = StudioColors.BgPanel,\n        title = { Text(\"Export Image\", color = StudioColors.TextPrimary) },\n        text = {\n            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {\n                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {\n                    ExportFormat.entries.forEach { f ->\n                        FilterChip(selected = fmt == f, onClick = { fmt = f }, label = { Text(f.label, fontSize = 10.sp) })\n                    }\n                }\n                Text(\"Quality: ${quality.roundToInt()}%\", fontSize = 12.sp, color = StudioColors.TextSecondary)\n                Slider(value = quality, onValueChange = { quality = it }, valueRange = 10f..100f)\n                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {\n                    OutlinedTextField(value = wText, onValueChange = { wText = it.filter(Char::isDigit).take(4) }, label = { Text(\"Width\") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))\n                    OutlinedTextField(value = hText, onValueChange = { hText = it.filter(Char::isDigit).take(4) }, label = { Text(\"Height\") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))\n                }\n            }\n        },\n        confirmButton = {\n            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {\n                OutlinedButton(onClick = { onSaveAsFile(fmt, quality.roundToInt(), wText.toIntOrNull() ?: doc.width, hText.toIntOrNull() ?: doc.height) }) { Text(\"Save As\") }\n                Button(onClick = { onSaveGallery(fmt, quality.roundToInt(), wText.toIntOrNull() ?: doc.width, hText.toIntOrNull() ?: doc.height) }) { Text(\"Gallery\") }\n            }\n        },\n        dismissButton = { TextButton(onClick = onDismiss) { Text(\"Cancel\") } }\n    )\n}\n\n@Composable\nprivate fun AdjSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {\n    Text(\"$label: ${String.format(\"%.2f\", value)}\", fontSize = 11.sp, color = StudioColors.TextSecondary)\n    Slider(value = value, onValueChange = onChange, valueRange = range)\n}\n\n@Composable\nprivate fun AdjustmentsStudioDialog(initial: LayerAdjustments, onDismiss: () -> Unit, onLiveChange: (LayerAdjustments) -> Unit, onCommit: (LayerAdjustments) -> Unit) {\n    var adj by remember { mutableStateOf(initial) }\n    fun upd(next: LayerAdjustments) { adj = next; onLiveChange(next) }\n    AlertDialog(\n        onDismissRequest = { onLiveChange(initial); onDismiss() },\n        containerColor = StudioColors.BgPanel,\n        title = { Text(\"Adjustments (17 Controls)\", color = StudioColors.TextPrimary) },\n        text = {\n            Column(modifier = Modifier.height(360.dp).verticalScroll(rememberScrollState())) {\n                AdjSlider(\"Brightness\", adj.brightness, -100f..100f) { upd(adj.copy(brightness = it)) }\n                AdjSlider(\"Contrast\", adj.contrast, -100f..100f) { upd(adj.copy(contrast = it)) }\n                AdjSlider(\"Exposure\", adj.exposure, -2f..2f) { upd(adj.copy(exposure = it)) }\n                AdjSlider(\"Saturation\", adj.saturation, -100f..100f) { upd(adj.copy(saturation = it)) }\n                AdjSlider(\"Hue\", adj.hue, -180f..180f) { upd(adj.copy(hue = it)) }\n                AdjSlider(\"Temperature\", adj.temperature, -100f..100f) { upd(adj.copy(temperature = it)) }\n                AdjSlider(\"Tint\", adj.tint, -100f..100f) { upd(adj.copy(tint = it)) }\n                AdjSlider(\"Vibrance\", adj.vibrance, -100f..100f) { upd(adj.copy(vibrance = it)) }\n                AdjSlider(\"Highlights\", adj.highlights, -100f..100f) { upd(adj.copy(highlights = it)) }\n                AdjSlider(\"Shadows\", adj.shadows, -100f..100f) { upd(adj.copy(shadows = it)) }\n                AdjSlider(\"Gamma\", adj.gamma, 0.2f..3f) { upd(adj.copy(gamma = it)) }\n                AdjSlider(\"Levels Black\", adj.levelsBlack, 0f..120f) { upd(adj.copy(levelsBlack = it)) }\n                AdjSlider(\"Levels White\", adj.levelsWhite, 135f..255f) { upd(adj.copy(levelsWhite = it)) }\n                AdjSlider(\"Curves Mid\", adj.curvesMid, -100f..100f) { upd(adj.copy(curvesMid = it)) }\n                AdjSlider(\"Color Bal R\", adj.colorBalanceR, -50f..50f) { upd(adj.copy(colorBalanceR = it)) }\n                AdjSlider(\"Color Bal G\", adj.colorBalanceG, -50f..50f) { upd(adj.copy(colorBalanceG = it)) }\n                AdjSlider(\"Color Bal B\", adj.colorBalanceB, -50f..50f) { upd(adj.copy(colorBalanceB = it)) }\n                Row(verticalAlignment = Alignment.CenterVertically) {\n                    Checkbox(checked = adj.grayscale, onCheckedChange = { upd(adj.copy(grayscale = it)) }); Text(\"Grayscale\", fontSize = 12.sp)\n                    Checkbox(checked = adj.sepia, onCheckedChange = { upd(adj.copy(sepia = it)) }); Text(\"Sepia\", fontSize = 12.sp)\n                }\n                Row(verticalAlignment = Alignment.CenterVertically) {\n                    Checkbox(checked = adj.invert, onCheckedChange = { upd(adj.copy(invert = it)) }); Text(\"Invert\", fontSize = 12.sp)\n                }\n            }\n        },\n        confirmButton = {\n            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {\n                TextButton(onClick = { upd(LayerAdjustments()) }) { Text(\"Reset\") }\n                Button(onClick = { onCommit(adj) }) { Text(\"Apply\") }\n            }\n        },\n        dismissButton = { TextButton(onClick = { onLiveChange(initial); onDismiss() }) { Text(\"Cancel\") } }\n    )\n}\n\n@Composable\nprivate fun FiltersStudioDialog(onDismiss: () -> Unit, onApply: (FilterKind, Float) -> Unit) {\n    var selected by remember { mutableStateOf(FilterKind.GAUSSIAN_BLUR) }\n    var strength by remember { mutableFloatStateOf(0.5f) }\n    AlertDialog(\n        onDismissRequest = onDismiss,\n        containerColor = StudioColors.BgPanel,\n        title = { Text(\"Filters Studio\", color = StudioColors.TextPrimary) },\n        text = {\n            Column(modifier = Modifier.height(320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {\n                Text(\"Strength: ${(strength * 100).roundToInt()}%\", fontSize = 12.sp, color = StudioColors.AccentCyan)\n                Slider(value = strength, onValueChange = { strength = it }, valueRange = 0.05f..1f)\n                FilterKind.entries.forEach { fk ->\n                    FilterChip(selected = selected == fk, onClick = { selected = fk }, label = { Text(fk.label, fontSize = 11.sp) })\n                }\n            }\n        },\n        confirmButton = { Button(onClick = { onApply(selected, strength) }) { Text(\"Apply Filter\") } },\n        dismissButton = { TextButton(onClick = onDismiss) { Text(\"Cancel\") } }\n    )\n}\n\n@Composable\nprivate fun ResizeDocumentDialog(doc: StudioDocument, onDismiss: () -> Unit, onResize: (Int, Int) -> Unit) {\n    var wText by remember { mutableStateOf(doc.width.toString()) }\n    var hText by remember { mutableStateOf(doc.height.toString()) }\n    var lockRatio by remember { mutableStateOf(true) }\n    val aspect = doc.width.toFloat() / doc.height.coerceAtLeast(1)\n    AlertDialog(\n        onDismissRequest = onDismiss,\n        containerColor = StudioColors.BgPanel,\n        title = { Text(\"Resize Document\", color = StudioColors.TextPrimary) },\n        text = {\n            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {\n                OutlinedTextField(\n                    value = wText,\n                    onValueChange = { s ->\n                        val f = s.filter(Char::isDigit).take(4)\n                        wText = f\n                        if (lockRatio) f.toIntOrNull()?.let { w -> hText = (w / aspect).roundToInt().toString() }\n                    },\n                    label = { Text(\"Width\") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)\n                )\n                OutlinedTextField(\n                    value = hText,\n                    onValueChange = { s ->\n                        val f = s.filter(Char::isDigit).take(4)\n                        hText = f\n                        if (lockRatio) f.toIntOrNull()?.let { h -> wText = (h * aspect).roundToInt().toString() }\n                    },\n                    label = { Text(\"Height\") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)\n                )\n                Row(verticalAlignment = Alignment.CenterVertically) {\n                    Switch(checked = lockRatio, onCheckedChange = { lockRatio = it })\n                    Spacer(Modifier.width(8.dp))\n                    Text(\"Lock Aspect Ratio\", fontSize = 12.sp)\n                }\n            }\n        },\n        confirmButton = { Button(onClick = { onResize(wText.toIntOrNull() ?: doc.width, hText.toIntOrNull() ?: doc.height) }) { Text(\"Resize\") } },\n        dismissButton = { TextButton(onClick = onDismiss) { Text(\"Cancel\") } }\n    )\n}\n\n@Composable\nprivate fun TransformLayerDialog(layer: StudioLayer, onDismiss: () -> Unit, onApply: (Float, Float, Float, Float, Float) -> Unit) {\n    var sx by remember { mutableFloatStateOf(layer.scaleX) }\n    var sy by remember { mutableFloatStateOf(layer.scaleY) }\n    var rot by remember { mutableFloatStateOf(layer.rotationDeg) }\n    var topInset by remember { mutableFloatStateOf(0f) }\n    var skewY by remember { mutableFloatStateOf(0f) }\n    AlertDialog(\n        onDismissRequest = onDismiss,\n        containerColor = StudioColors.BgPanel,\n        title = { Text(\"Free Transform & Perspective\", color = StudioColors.TextPrimary) },\n        text = {\n            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {\n                AdjSlider(\"Scale X\", sx, 0.2f..3f) { sx = it }\n                AdjSlider(\"Scale Y\", sy, 0.2f..3f) { sy = it }\n                AdjSlider(\"Straighten / Rotate°\", rot, -180f..180f) { rot = it }\n                AdjSlider(\"Perspective Pinch\", topInset, -220f..220f) { topInset = it }\n                AdjSlider(\"Perspective Skew Y\", skewY, -220f..220f) { skewY = it }\n            }\n        },\n        confirmButton = { Button(onClick = { onApply(sx, sy, rot, topInset, skewY) }) { Text(\"Apply\") } },\n        dismissButton = { TextButton(onClick = onDismiss) { Text(\"Cancel\") } }\n    )\n}\n\n@Composable\nprivate fun TextLayerEditorDialog(initial: TextLayerData, onDismiss: () -> Unit, onApply: (TextLayerData) -> Unit) {\n    var td by remember { mutableStateOf(initial) }\n    AlertDialog(\n        onDismissRequest = onDismiss,\n        containerColor = StudioColors.BgPanel,\n        title = { Text(\"Edit Text Layer\", color = StudioColors.TextPrimary) },\n        text = {\n            Column(modifier = Modifier.height(320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {\n                OutlinedTextField(value = td.text, onValueChange = { td = td.copy(text = it) }, label = { Text(\"Text\") })\n                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {\n                    listOf(\"Sans\", \"Serif\", \"Mono\").forEach { f ->\n                        FilterChip(selected = td.fontFamily == f, onClick = { td = td.copy(fontFamily = f) }, label = { Text(f, fontSize = 11.sp) })\n                    }\n                }\n                AdjSlider(\"Size\", td.fontSizeSp, 16f..220f) { td = td.copy(fontSizeSp = it) }\n                Row(verticalAlignment = Alignment.CenterVertically) {\n                    Checkbox(checked = td.bold, onCheckedChange = { td = td.copy(bold = it) }); Text(\"Bold\", fontSize = 11.sp)\n                    Checkbox(checked = td.italic, onCheckedChange = { td = td.copy(italic = it) }); Text(\"Italic\", fontSize = 11.sp)\n                }\n                Row(verticalAlignment = Alignment.CenterVertically) {\n                    Checkbox(checked = td.shadowEnabled, onCheckedChange = { td = td.copy(shadowEnabled = it) }); Text(\"Shadow\", fontSize = 11.sp)\n                    Checkbox(checked = td.outlineEnabled, onCheckedChange = { td = td.copy(outlineEnabled = it) }); Text(\"Outline\", fontSize = 11.sp)\n                }\n                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {\n                    TextAlignOption.entries.forEach { al ->\n                        FilterChip(selected = td.align == al, onClick = { td = td.copy(align = al) }, label = { Text(al.label, fontSize = 10.sp) })\n                    }\n                }\n                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {\n                    listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF38BDF8.toInt(), 0xFFF59E0B.toInt(), 0xFFEF4444.toInt()).forEach { col ->\n                        Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(Color(col)).border(2.dp, if (td.colorArgb == col) StudioColors.AccentCyan else StudioColors.Border, CircleShape).clickable { td = td.copy(colorArgb = col) })\n                    }\n                }\n            }\n        },\n        confirmButton = { Button(onClick = { onApply(td) }) { Text(\"Apply\") } },\n        dismissButton = { TextButton(onClick = onDismiss) { Text(\"Cancel\") } }\n    )\n}"
}
{
  "phase": "PHASE 13 & 14: Save, Build & Test APK",
  "status": "All 8 blocks of MainActivity.kt have been provided. Not yet compiled or verified on device.",
  "build_steps": [
    "1. In Code Editor, make sure MainActivity.kt has Blocks 1 through 8 in exact order with no duplicate or partial lines.",
    "2. Tap 'Save File' in Code Editor.",
    "3. Open the 'APK Builder' tab at the bottom.",
    "4. Confirm App Name is 'PixelForge Studio', Package Name is 'com.adie.pixelforgestudio', and Minimum SDK is 26.",
    "5. Tap 'Build & Compile' (Debug APK), then tap 'Refresh Status' until the GitHub Actions build completes.",
    "6. Tap 'Install .APK File' when ready and launch PixelForge Studio."
  ],
  "test_checklist": [
    "Top 9-menu bar (File, Edit, Image, Layer, Select, Filter, View, Window, Help)",
    "21-tool left rail (Move, Select, Crop, Brush, Pencil, Eraser, Clone, Heal, Blur, Sharpen, Smudge, Dodge, Burn, Pen, Text, Shape, Gradient, Bucket, Picker, Zoom, Hand)",
    "2-finger pinch-to-zoom and pan on canvas",
    "Panels button -> Layers, Props, Color, Swatches, History, Tool settings",
    "Adjustments (17 controls), Filters (12 filters), and Free Transform / Perspective",
    "File -> Export Image (PNG, JPG, WEBP) and Save/Open .pfstudio.json project"
  ],
  "next_action": "If the build shows any compiler error, paste the exact error message or screenshot here and I will fix the exact line. Once it installs and runs, tell me and we will complete Phase 15 (laptop-compatible browser architecture)."
}
{
  "phase": "PHASE 14 Verification & PHASE 15 Laptop-Compatible Web Architecture",
  "phase14_verification": "Please confirm whether your APK Builder build succeeded and installed on your phone, or paste any compiler/runtime error if one appeared so we can fix it.",
  "laptop_compatibility_note": "An Android .apk file cannot directly run as a native Windows, macOS, or Linux application. Instead, PixelForge Studio uses the portable .pfstudio.json project format so you can share projects seamlessly between the Android app and a separate browser-based web version on Windows, macOS, and Linux.",
  "shared_project_schema": {
    "schema": "pixelforge-studio-v1",
    "portableWebCompatible": true,
    "supported_fields": [
      "id",
      "title",
      "width",
      "height",
      "background",
      "activeLayerId",
      "layers[].kind (RASTER, TEXT, SHAPE, GROUP)",
      "layers[].bitmapPngB64",
      "layers[].maskPngB64",
      "layers[].textData",
      "layers[].shapeData",
      "layers[].adjustments (17 controls)",
      "layers[].blendMode",
      "layers[].opacity",
      "layers[].offsetX/offsetY/scaleX/scaleY/rotationDeg"
    ]
  },
  "phase15_web_file_name": "pixelforge_web.html",
  "phase15_web_html": "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"UTF-8\">\n<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n<title>PixelForge Studio Web</title>\n<style>\nbody{margin:0;background:#111318;color:#f3f4f6;font-family:system-ui,sans-serif;display:flex;flex-direction:column;height:100vh}\nheader{background:#171a21;border-bottom:1px solid #343b4a;padding:8px 12px;display:flex;gap:8px;align-items:center;flex-wrap:wrap}\nbutton,input,select{background:#262b36;color:#f3f4f6;border:1px solid #343b4a;border-radius:6px;padding:6px 10px;font-size:12px;cursor:pointer}\nbutton.primary{background:#38bdf8;color:#07131f;font-weight:600;border-color:#38bdf8}\nmain{flex:1;display:flex;overflow:hidden}\naside{width:240px;background:#1d212a;border-left:1px solid #343b4a;padding:10px;overflow-y:auto;display:flex;flex-direction:column;gap:8px}\n#stage{flex:1;display:flex;align-items:center;justify-content:center;overflow:auto;background:#0d0f13;padding:16px}\ncanvas{background:repeating-conic-gradient(#2b303b 0% 25%,#20242d 0% 50%) 50%/24px 24px;border:1px solid #343b4a;max-width:100%;max-height:100%}\n.layer{background:#262b36;border:1px solid #343b4a;border-radius:6px;padding:6px;display:flex;justify-content:space-between;align-items:center;font-size:12px}\n.layer.active{border-color:#38bdf8}\nfooter{background:#171a21;border-top:1px solid #343b4a;padding:6px 12px;font-size:12px;color:#9ca3af;display:flex;justify-content:space-between}\n</style>\n</head>\n<body>\n<header>\n<strong style=\"color:#38bdf8\">PixelForge Studio Web</strong>\n<button class=\"primary\" onclick=\"newCanvas()\">New Canvas</button>\n<label><input type=\"file\" id=\"imgIn\" accept=\"image/*\" hidden><button onclick=\"document.getElementById('imgIn').click()\">Open Image</button></label>\n<label><input type=\"file\" id=\"projIn\" accept=\".json,.pfstudio.json\" hidden><button onclick=\"document.getElementById('projIn').click()\">Open .pfstudio.json</button></label>\n<button onclick=\"saveProject()\">Save .pfstudio.json</button>\n<button onclick=\"exportImg('image/png','png')\">Export PNG</button>\n<button onclick=\"exportImg('image/jpeg','jpg')\">Export JPG</button>\n<input type=\"color\" id=\"brushCol\" value=\"#38bdf8\">\n<input type=\"range\" id=\"brushSize\" min=\"2\" max=\"80\" value=\"18\" title=\"Brush Size\">\n</header>\n<main>\n<div id=\"stage\"><canvas id=\"view\" width=\"1080\" height=\"1080\"></canvas></div>\n<aside>\n<div style=\"display:flex;justify-content:space-between;align-items:center\"><strong>Layers</strong><button onclick=\"addRasterLayer()\">+ Layer</button></div>\n<div id=\"layerList\"></div>\n<hr style=\"border-color:#343b4a;width:100%\">\n<strong>Quick Adjustments</strong>\n<label>Brightness <input type=\"range\" id=\"adjBright\" min=\"-100\" max=\"100\" value=\"0\" oninput=\"render()\"></label>\n<label>Contrast <input type=\"range\" id=\"adjContrast\" min=\"-100\" max=\"100\" value=\"0\" oninput=\"render()\"></label>\n<label>Saturation <input type=\"range\" id=\"adjSat\" min=\"-100\" max=\"100\" value=\"0\" oninput=\"render()\"></label>\n</aside>\n</main>\n<footer><span id=\"dims\">1080 x 1080 px</span><span id=\"status\">Ready</span></footer>\n<script>\nconst view=document.getElementById('view'),ctx=view.getContext('2d');\nlet doc={schema:'pixelforge-studio-v1',portableWebCompatible:true,id:'web1',title:'Untitled-1',width:1080,height:1080,background:'TRANSPARENT',layers:[],activeLayerId:null};\nlet drawing=false,lastPt=null;\nfunction makeCanvas(w,h){const c=document.createElement('canvas');c.width=w;c.height=h;return c;}\nfunction newCanvas(){doc.width=1080;doc.height=1080;doc.title='Untitled-Web';doc.layers=[{id:'l1',name:'Background',kind:'RASTER',visible:true,opacity:1,blendMode:'NORMAL',canvas:makeCanvas(1080,1080)}];doc.activeLayerId='l1';view.width=doc.width;view.height=doc.height;refreshUI();render();}\nfunction addRasterLayer(){const id='l'+Date.now();doc.layers.push({id,name:'Layer '+(doc.layers.length+1),kind:'RASTER',visible:true,opacity:1,blendMode:'NORMAL',canvas:makeCanvas(doc.width,doc.height)});doc.activeLayerId=id;refreshUI();render();}\nfunction getActive(){return doc.layers.find(l=>l.id===doc.activeLayerId)||doc.layers[doc.layers.length-1];}\nfunction refreshUI(){const list=document.getElementById('layerList');list.innerHTML='';[...doc.layers].reverse().forEach(l=>{const div=document.createElement('div');div.className='layer'+(l.id===doc.activeLayerId?' active':'');div.innerHTML='<span>'+l.name+'</span><div><button onclick=\"toggleVis(\\''+l.id+'\\')\">'+(l.visible?'Eye':'Off')+'</button></div>';div.onclick=()=>{doc.activeLayerId=l.id;refreshUI();};list.appendChild(div);});document.getElementById('dims').textContent=doc.width+' x '+doc.height+' px';}\nwindow.toggleVis=function(id){const l=doc.layers.find(x=>x.id===id);if(l){l.visible=!l.visible;refreshUI();render();}};\nfunction render(){ctx.clearRect(0,0,view.width,view.height);if(doc.background==='WHITE'){ctx.fillStyle='#ffffff';ctx.fillRect(0,0,view.width,view.height);}else if(doc.background==='DARK'){ctx.fillStyle='#181a20';ctx.fillRect(0,0,view.width,view.height);}const br=100+Number(document.getElementById('adjBright').value);const co=100+Number(document.getElementById('adjContrast').value);const sa=100+Number(document.getElementById('adjSat').value);ctx.filter='brightness('+br+'%) contrast('+co+'%) saturate('+sa+'%)';doc.layers.forEach(l=>{if(!l.visible)return;ctx.globalAlpha=l.opacity??1;if(l.canvas)ctx.drawImage(l.canvas,0,0);});ctx.filter='none';ctx.globalAlpha=1;}\nfunction ptFromEv(e){const r=view.getBoundingClientRect();return {x:(e.clientX-r.left)*(view.width/r.width),y:(e.clientY-r.top)*(view.height/r.height)};}\nview.addEventListener('pointerdown',e=>{const l=getActive();if(!l||!l.canvas)return;drawing=true;lastPt=ptFromEv(e);});\nview.addEventListener('pointermove',e=>{if(!drawing)return;const l=getActive();if(!l||!l.canvas)return;const p=ptFromEv(e);const c=l.canvas.getContext('2d');c.strokeStyle=document.getElementById('brushCol').value;c.lineWidth=Number(document.getElementById('brushSize').value);c.lineCap='round';c.beginPath();c.moveTo(lastPt.x,lastPt.y);c.lineTo(p.x,p.y);c.stroke();lastPt=p;render();});\nwindow.addEventListener('pointerup',()=>{drawing=false;});\ndocument.getElementById('imgIn').addEventListener('change',e=>{const f=e.target.files[0];if(!f)return;const img=new Image();img.onload=()=>{doc.width=img.width;doc.height=img.height;view.width=img.width;view.height=img.height;const c=makeCanvas(img.width,img.height);c.getContext('2d').drawImage(img,0,0);doc.layers=[{id:'img1',name:f.name,kind:'RASTER',visible:true,opacity:1,blendMode:'NORMAL',canvas:c}];doc.activeLayerId='img1';refreshUI();render();};img.src=URL.createObjectURL(f);});\ndocument.getElementById('projIn').addEventListener('change',async e=>{const f=e.target.files[0];if(!f)return;const parsed=JSON.parse(await f.text());doc.title=parsed.title||'Project';doc.width=parsed.width||1080;doc.height=parsed.height||1080;doc.background=parsed.background||'TRANSPARENT';view.width=doc.width;view.height=doc.height;doc.layers=[];for(const l of(parsed.layers||[])){const c=makeCanvas(doc.width,doc.height);if(l.bitmapPngB64){await new Promise(res=>{const im=new Image();im.onload=()=>{c.getContext('2d').drawImage(im,0,0);res();};im.src='data:image/png;base64,'+l.bitmapPngB64;});}doc.layers.push({id:l.id,name:l.name,kind:l.kind,visible:l.visible!==false,opacity:l.opacity??1,blendMode:l.blendMode||'NORMAL',canvas:c});}doc.activeLayerId=parsed.activeLayerId||(doc.layers[doc.layers.length-1]?.id);refreshUI();render();document.getElementById('status').textContent='Loaded '+doc.title;});\nfunction saveProject(){const out={schema:'pixelforge-studio-v1',portableWebCompatible:true,id:doc.id,title:doc.title,width:doc.width,height:doc.height,background:doc.background,activeLayerId:doc.activeLayerId,layers:doc.layers.map(l=>({id:l.id,name:l.name,kind:l.kind,visible:l.visible,opacity:l.opacity,blendMode:l.blendMode,bitmapPngB64:l.canvas.toDataURL('image/png').split(',')[1]}))};const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([JSON.stringify(out)],{type:'application/json'}));a.download=(doc.title||'project')+'.pfstudio.json';a.click();}\nfunction exportImg(mime,ext){const a=document.createElement('a');a.href=view.toDataURL(mime,0.95);a.download=(doc.title||'export')+'.'+ext;a.click();}\nnewCanvas();\n</script>\n</body>\n</html>",
  "how_to_use_on_laptop": [
    "1. On Android PixelForge Studio, use File -> Save Project (.pfstudio) to export a .pfstudio.json file.",
    "2. Copy pixelforge_web.html and your .pfstudio.json file to any Windows, macOS, or Linux laptop.",
    "3. Double-click pixelforge_web.html to open it in Chrome, Edge, Safari, or Firefox (works completely offline).",
    "4. Click 'Open .pfstudio.json' to view, paint, adjust, or export the project on a laptop."
  ]
}