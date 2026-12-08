package com.adie.adiestarterapp

import android.Manifest
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.view.Window
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.regex.Pattern
import kotlin.math.*

// ============================================================================
// 1. NATIVE C++17 NDK AUDIO BRIDGE (+ Pure Kotlin Safe Fallback)
// ============================================================================
object NativeAudioBridge {
    private var loaded = false

    init {
        loaded = try {
            System.loadLibrary("native_core")
            true
        } catch (_: Throwable) {
            false
        }
    }

    external fun detectPitchYin(samples: ShortArray, sampleRate: Int): DoubleArray
    external fun synthesizeGuitarPluck(freqHz: Double, durationMs: Int, sampleRate: Int, brightness: Double): ShortArray

    fun isNativeActive(): Boolean = loaded

    fun detectPitchSafe(samples: ShortArray, sampleRate: Int): DoubleArray {
        if (loaded) {
            try { return detectPitchYin(samples, sampleRate) } catch (_: Throwable) { }
        }
        return detectPitchKotlinFallback(samples, sampleRate)
    }

    fun synthesizePluckSafe(freqHz: Double, durationMs: Int, sampleRate: Int, brightness: Double): ShortArray {
        if (loaded) {
            try { return synthesizeGuitarPluck(freqHz, durationMs, sampleRate, brightness) } catch (_: Throwable) { }
        }
        return synthesizePluckKotlinFallback(freqHz, durationMs, sampleRate, brightness)
    }

    private fun detectPitchKotlinFallback(samples: ShortArray, sampleRate: Int): DoubleArray {
        val n = samples.size
        if (n < 512) return doubleArrayOf(0.0, 0.0)
        val x = DoubleArray(n)
        var mean = 0.0
        for (i in 0 until n) {
            x[i] = samples[i] / 32768.0
            mean += x[i]
        }
        mean /= n
        var energy = 0.0
        for (i in 0 until n) {
            x[i] -= mean
            energy += x[i] * x[i]
        }
        if (sqrt(energy / n) < 0.008) return doubleArrayOf(0.0, 0.0)
        val half = n / 2
        val tauMin = max(2, sampleRate / 1200)
        val tauMax = min(half - 2, sampleRate / 58)
        val diff = DoubleArray(tauMax + 2)
        val cmnd = DoubleArray(tauMax + 2) { 1.0 }
        for (tau in 1..tauMax + 1) {
            var s = 0.0
            for (j in 0 until half) {
                val d = x[j] - x[j + tau]
                s += d * d
            }
            diff[tau] = s
        }
        var run = 0.0
        for (tau in 1..tauMax + 1) {
            run += diff[tau]
            cmnd[tau] = if (run > 1e-12) diff[tau] * tau / run else 1.0
        }
        var best = -1
        for (tau in tauMin..tauMax) {
            if (cmnd[tau] < 0.16) {
                var t = tau
                while (t + 1 <= tauMax && cmnd[t + 1] < cmnd[t]) t++
                best = t
                break
            }
        }
        if (best < 0) return doubleArrayOf(0.0, 0.0)
        return doubleArrayOf(sampleRate.toDouble() / best, (1.0 - cmnd[best]).coerceIn(0.0, 1.0))
    }

    private fun synthesizePluckKotlinFallback(freqHz: Double, durationMs: Int, sampleRate: Int, brightness: Double): ShortArray {
        val total = (sampleRate * durationMs.coerceIn(80, 4000)) / 1000
        val period = max(4, (sampleRate / freqHz.coerceIn(55.0, 1400.0)).roundToInt())
        val ring = DoubleArray(period)
        var seed = (0x13579BDF xor (freqHz * 100).toInt())
        for (i in 0 until period) {
            seed = seed xor (seed shl 13)
            seed = seed xor (seed ushr 17)
            seed = seed xor (seed shl 5)
            ring[i] = ((seed and 0xFFFF) / 32767.5) - 1.0
        }
        val pcm = ShortArray(total)
        val decay = (0.9988 - freqHz / 450000.0).coerceIn(0.992, 0.9988)
        val w = (0.35 + 0.45 * brightness).coerceIn(0.25, 0.85)
        var pos = 0
        for (i in 0 until total) {
            val nxt = (pos + 1) % period
            val cur = ring[pos]
            ring[pos] = decay * (w * cur + (1.0 - w) * ring[nxt])
            pos = nxt
            var s = tanh(cur * 1.15)
            if (i < sampleRate / 300) s *= i.toDouble() / (sampleRate / 300)
            if (i > total - sampleRate / 40) s *= (total - i).toDouble() / (sampleRate / 40)
            pcm[i] = (s * 24000.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }
}

// ============================================================================
// 2. STUDIO PALETTE & DATA MODELS
// ============================================================================
data class StudioPalette(
    val dark: Boolean,
    val bgPrimary: Color,
    val bgSurface: Color,
    val bgCard: Color,
    val bgElevated: Color,
    val accentPrimary: Color,
    val accentSoft: Color,
    val accentSecondary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val chordHighlight: Color,
    val chordUnknown: Color,
    val tunerGreen: Color,
    val tunerWarn: Color,
    val tunerRed: Color,
    val fretboardWood: Color,
    val fretboardWire: Color,
    val divider: Color,
    val onAccent: Color
)

fun studioPalette(dark: Boolean): StudioPalette = if (dark) {
    StudioPalette(
        dark = true, bgPrimary = Color(0xFF0B111A), bgSurface = Color(0xFF121A26),
        bgCard = Color(0xFF172130), bgElevated = Color(0xFF1F2B3D), accentPrimary = Color(0xFFF59E0B),
        accentSoft = Color(0xFF2D220D), accentSecondary = Color(0xFF38BDF8), textPrimary = Color(0xFFF1F5F9),
        textSecondary = Color(0xFF94A3B8), textMuted = Color(0xFF64748B), chordHighlight = Color(0xFFFBBF24),
        chordUnknown = Color(0xFFF87171), tunerGreen = Color(0xFF22C55E), tunerWarn = Color(0xFFF59E0B),
        tunerRed = Color(0xFFEF4444), fretboardWood = Color(0xFF2B1E1A), fretboardWire = Color(0xFF64748B),
        divider = Color(0xFF233044), onAccent = Color(0xFF0B111A)
    )
} else {
    StudioPalette(
        dark = false, bgPrimary = Color(0xFFF5F7FA), bgSurface = Color(0xFFFFFFFF),
        bgCard = Color(0xFFFFFFFF), bgElevated = Color(0xFFEDF1F7), accentPrimary = Color(0xFFD97706),
        accentSoft = Color(0xFFFEF3C7), accentSecondary = Color(0xFF0EA5E9), textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569), textMuted = Color(0xFF64748B), chordHighlight = Color(0xFFB45309),
        chordUnknown = Color(0xFFDC2626), tunerGreen = Color(0xFF16A34A), tunerWarn = Color(0xFFD97706),
        tunerRed = Color(0xFFDC2626), fretboardWood = Color(0xFF4E342E), fretboardWire = Color(0xFF94A3B8),
        divider = Color(0xFFE2E8F0), onAccent = Color(0xFFFFFFFF)
    )
}

data class Song(
    val id: Long = 0L,
    val catalogSourceId: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val genre: String = "",
    val musicalKey: String = "C",
    val capo: Int = 0,
    val bpm: Int = 100,
    val chordProContent: String = "",
    val sourceLabel: String = "Local",
    val verifiedArrangement: Boolean = false,
    val favorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis()
)

data class Playlist(val id: Long, val name: String, val songCount: Int, val createdAt: Long)

data class CatalogEntry(
    val sourceId: String,
    val sourceProvider: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationLabel: String,
    val chordProContent: String = "",
    val verifiedArrangement: Boolean = false,
    val savedOffline: Boolean = false
)

data class ChordVoicing(
    val chordName: String,
    val voicingLabel: String,
    val frets: IntArray,
    val fingers: IntArray,
    val baseFret: Int = 1,
    val barreFret: Int = 0,
    val verified: Boolean = true
)

data class TuningPreset(
    val id: String,
    val name: String,
    val noteNames: List<String>,
    val midiNotes: List<Int>
) {
    fun frequencyForString(index: Int, a4Hz: Double): Double {
        val midi = midiNotes[index.coerceIn(0, 5)]
        return a4Hz * 2.0.pow((midi - 69) / 12.0)
    }

    companion object {
        fun defaults(): List<TuningPreset> = listOf(
            TuningPreset("standard", "Standard (E A D G B E)", listOf("E2", "A2", "D3", "G3", "B3", "E4"), listOf(40, 45, 50, 55, 59, 64)),
            TuningPreset("drop_d", "Drop D (D A D G B E)", listOf("D2", "A2", "D3", "G3", "B3", "E4"), listOf(38, 45, 50, 55, 59, 64)),
            TuningPreset("open_g", "Open G (D G D G B D)", listOf("D2", "G2", "D3", "G3", "B3", "D4"), listOf(38, 43, 50, 55, 59, 62)),
            TuningPreset("open_d", "Open D (D A D F# A D)", listOf("D2", "A2", "D3", "F#3", "A3", "D4"), listOf(38, 45, 50, 54, 57, 62)),
            TuningPreset("dadgad", "DADGAD (D A D G A D)", listOf("D2", "A2", "D3", "G3", "A3", "D4"), listOf(38, 45, 50, 55, 57, 62)),
            TuningPreset("half_step", "Half-Step Down (Eb Ab Db Gb Bb Eb)", listOf("Eb2", "Ab2", "Db3", "Gb3", "Bb3", "Eb4"), listOf(39, 44, 49, 54, 58, 63))
        )
    }
}

data class StrumPattern(val name: String, val timeSignature: String, val steps: List<String>)

data class PitchReading(
    val frequencyHz: Double = 0.0,
    val confidence: Double = 0.0,
    val noteName: String = "--",
    val octave: Int = 0,
    val cents: Double = 0.0,
    val matchedStringIndex: Int = -1,
    val matchedStringLabel: String = ""
)

data class AppSettings(
    val darkTheme: Boolean = true,
    val leftHandedMode: Boolean = false,
    val a4CalibrationHz: Double = 440.0,
    val customTuningNotes: String = "E2,A2,D3,G3,B3,E4",
    val customTuningMidi: String = "40,45,50,55,59,64"
)

// ============================================================================
// 3. CHORD ENGINE, VERIFIED CHORD DICTIONARY, CHORDPRO, AUTO-CONVERTER & SCALES
// ============================================================================
object ChordEngine {
    private val SHARP_NOTES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val FLAT_NOTES  = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
    private val NOTE_INDEX = mapOf(
        "C" to 0, "B#" to 0, "C#" to 1, "Db" to 1, "D" to 2, "D#" to 3, "Eb" to 3,
        "E" to 4, "Fb" to 4, "F" to 5, "E#" to 5, "F#" to 6, "Gb" to 6, "G" to 7,
        "G#" to 8, "Ab" to 8, "A" to 9, "A#" to 10, "Bb" to 10, "B" to 11, "Cb" to 11
    )

    private val CHORD_PATTERN = Pattern.compile(
        "^([A-G][#b]?)" +
        "(maj13|maj11|maj9|maj7|maj|M7|M9|min11|min9|min7|min6|min|m13|m11|m9|m7b5|m7|m6|madd9|m|dim7|dim|aug7|aug|\\+|7sus4|7sus2|sus2|sus4|sus|add9|add11|6/9|6|7b9|7#9|7b5|7#5|7|9|11|13|5)?" +
        "(?:\\([^)]+\\))?" +
        "(?:/([A-G][#b]?))?$"
    )

    data class ParsedChord(val raw: String, val root: String, val quality: String, val bass: String, val valid: Boolean)

    fun parse(symbol: String?): ParsedChord {
        if (symbol.isNullOrBlank()) return ParsedChord("", "", "", "", false)
        val clean = symbol.trim().replace("♭", "b").replace("♯", "#")
        val m = CHORD_PATTERN.matcher(clean)
        if (!m.matches()) return ParsedChord(clean, "", "", "", false)
        return ParsedChord(clean, m.group(1) ?: "", m.group(2) ?: "", m.group(3) ?: "", true)
    }

    fun isValidChord(symbol: String?): Boolean = parse(symbol).valid
    fun noteToPitchClass(note: String): Int = NOTE_INDEX[note] ?: -1

    fun pitchClassToName(pc: Int, preferFlats: Boolean): String {
        val idx = ((pc % 12) + 12) % 12
        return if (preferFlats) FLAT_NOTES[idx] else SHARP_NOTES[idx]
    }

    fun transposeNote(note: String, semitones: Int, preferFlats: Boolean): String {
        val pc = noteToPitchClass(note)
        return if (pc < 0) note else pitchClassToName(pc + semitones, preferFlats)
    }

    fun transposeChord(symbol: String, semitones: Int, preferFlats: Boolean): String {
        if (semitones == 0) return symbol
        val p = parse(symbol)
        if (!p.valid) return symbol
        val newRoot = transposeNote(p.root, semitones, preferFlats)
        val newBass = if (p.bass.isNotEmpty()) "/" + transposeNote(p.bass, semitones, preferFlats) else ""
        return newRoot + p.quality + newBass
    }

    fun applyKeyAndCapo(symbol: String, transposeSteps: Int, capoFret: Int, preferFlats: Boolean): String =
        transposeChord(symbol, transposeSteps - capoFret, preferFlats)

    fun shouldPreferFlats(key: String?): Boolean {
        if (key.isNullOrBlank()) return false
        return key.contains("b") || key.equals("F", true) ||
            key.equals("Dm", true) || key.equals("Gm", true) || key.equals("Cm", true)
    }

    fun canonicalQuality(q: String): String = when (q) {
        "", "maj" -> ""
        "min" -> "m"
        "M7" -> "maj7"
        "+" -> "aug"
        "sus" -> "sus4"
        else -> q
    }

    fun diatonicChordsForKey(key: String): List<String> {
        val clean = key.trim()
        val isMinor = clean.endsWith("m") && !clean.endsWith("dim")
        val root = if (isMinor) clean.dropLast(1) else clean
        val pc = noteToPitchClass(root).let { if (it < 0) 0 else it }
        val flats = shouldPreferFlats(clean)
        return if (isMinor) {
            listOf(
                pitchClassToName(pc, flats) + "m",
                pitchClassToName(pc + 3, flats),
                pitchClassToName(pc + 5, flats) + "m",
                pitchClassToName(pc + 7, flats) + "m",
                pitchClassToName(pc + 7, flats) + "7",
                pitchClassToName(pc + 8, flats),
                pitchClassToName(pc + 10, flats)
            )
        } else {
            listOf(
                pitchClassToName(pc, flats),
                pitchClassToName(pc + 2, flats) + "m",
                pitchClassToName(pc + 4, flats) + "m",
                pitchClassToName(pc + 5, flats),
                pitchClassToName(pc + 7, flats),
                pitchClassToName(pc + 7, flats) + "7",
                pitchClassToName(pc + 9, flats) + "m"
            )
        }
    }
}

object ChordDictionary {
    private val db = linkedMapOf<String, MutableList<ChordVoicing>>()

    init {
        fun add(name: String, label: String, frets: IntArray, fingers: IntArray, base: Int = 1, barre: Int = 0) {
            db.getOrPut(name) { mutableListOf() }.add(ChordVoicing(name, label, frets, fingers, base, barre, true))
        }
        add("C", "Open C", intArrayOf(-1, 3, 2, 0, 1, 0), intArrayOf(0, 3, 2, 0, 1, 0))
        add("C", "C (G Bass)", intArrayOf(3, 3, 2, 0, 1, 0), intArrayOf(3, 4, 2, 0, 1, 0))
        add("Cmaj7", "Open Cmaj7", intArrayOf(-1, 3, 2, 0, 0, 0), intArrayOf(0, 3, 2, 0, 0, 0))
        add("C7", "Open C7", intArrayOf(-1, 3, 2, 3, 1, 0), intArrayOf(0, 3, 2, 4, 1, 0))
        add("Cadd9", "Open Cadd9", intArrayOf(-1, 3, 2, 0, 3, 0), intArrayOf(0, 2, 1, 0, 3, 0))
        add("C/G", "C/G Slash", intArrayOf(3, 3, 2, 0, 1, 0), intArrayOf(3, 4, 2, 0, 1, 0))

        add("D", "Open D", intArrayOf(-1, -1, 0, 2, 3, 2), intArrayOf(0, 0, 0, 1, 3, 2))
        add("Dm", "Open Dm", intArrayOf(-1, -1, 0, 2, 3, 1), intArrayOf(0, 0, 0, 2, 3, 1))
        add("D7", "Open D7", intArrayOf(-1, -1, 0, 2, 1, 2), intArrayOf(0, 0, 0, 2, 1, 3))
        add("Dmaj7", "Open Dmaj7", intArrayOf(-1, -1, 0, 2, 2, 2), intArrayOf(0, 0, 0, 1, 2, 3))
        add("Dm7", "Open Dm7", intArrayOf(-1, -1, 0, 2, 1, 1), intArrayOf(0, 0, 0, 2, 1, 1))
        add("Dsus2", "Open Dsus2", intArrayOf(-1, -1, 0, 2, 3, 0), intArrayOf(0, 0, 0, 1, 3, 0))
        add("Dsus4", "Open Dsus4", intArrayOf(-1, -1, 0, 2, 3, 3), intArrayOf(0, 0, 0, 1, 2, 3))
        add("Dadd9", "Open Dadd9", intArrayOf(-1, -1, 0, 2, 3, 0), intArrayOf(0, 0, 0, 1, 2, 0))
        add("D/F#", "D/F# Slash", intArrayOf(2, 0, 0, 2, 3, 2), intArrayOf(1, 0, 0, 2, 4, 3))

        add("E", "Open E", intArrayOf(0, 2, 2, 1, 0, 0), intArrayOf(0, 2, 3, 1, 0, 0))
        add("Em", "Open Em", intArrayOf(0, 2, 2, 0, 0, 0), intArrayOf(0, 2, 3, 0, 0, 0))
        add("E7", "Open E7", intArrayOf(0, 2, 0, 1, 0, 0), intArrayOf(0, 2, 0, 1, 0, 0))
        add("Em7", "Open Em7", intArrayOf(0, 2, 2, 0, 3, 0), intArrayOf(0, 2, 3, 0, 4, 0))
        add("Emaj7", "Open Emaj7", intArrayOf(0, 2, 1, 1, 0, 0), intArrayOf(0, 3, 1, 2, 0, 0))
        add("Esus4", "Open Esus4", intArrayOf(0, 2, 2, 2, 0, 0), intArrayOf(0, 2, 3, 4, 0, 0))

        add("F", "F Full Barre", intArrayOf(1, 3, 3, 2, 1, 1), intArrayOf(1, 3, 4, 2, 1, 1), 1, 1)
        add("F", "F Easy Compact", intArrayOf(-1, -1, 3, 2, 1, 1), intArrayOf(0, 0, 3, 2, 1, 1))
        add("Fmaj7", "Open Fmaj7", intArrayOf(-1, -1, 3, 2, 1, 0), intArrayOf(0, 0, 3, 2, 1, 0))
        add("Fm", "Fm Barre", intArrayOf(1, 3, 3, 1, 1, 1), intArrayOf(1, 3, 4, 1, 1, 1), 1, 1)
        add("F7", "F7 Barre", intArrayOf(1, 3, 1, 2, 1, 1), intArrayOf(1, 3, 1, 2, 1, 1), 1, 1)
        add("Fm7", "Fm7 Barre", intArrayOf(1, 3, 1, 1, 1, 1), intArrayOf(1, 3, 1, 1, 1, 1), 1, 1)

        add("G", "Open G", intArrayOf(3, 2, 0, 0, 0, 3), intArrayOf(2, 1, 0, 0, 0, 3))
        add("G", "G (4-Finger)", intArrayOf(3, 2, 0, 0, 3, 3), intArrayOf(2, 1, 0, 0, 3, 4))
        add("G7", "Open G7", intArrayOf(3, 2, 0, 0, 0, 1), intArrayOf(3, 2, 0, 0, 0, 1))
        add("Gmaj7", "Open Gmaj7", intArrayOf(3, 2, 0, 0, 0, 2), intArrayOf(3, 2, 0, 0, 0, 1))
        add("Gsus4", "Open Gsus4", intArrayOf(3, 3, 0, 0, 1, 3), intArrayOf(2, 3, 0, 0, 1, 4))
        add("Gadd9", "Open Gadd9", intArrayOf(3, 0, 0, 0, 0, 3), intArrayOf(2, 0, 0, 0, 0, 3))
        add("G/B", "G/B Slash", intArrayOf(-1, 2, 0, 0, 0, 3), intArrayOf(0, 1, 0, 0, 0, 4))

        add("A", "Open A", intArrayOf(-1, 0, 2, 2, 2, 0), intArrayOf(0, 0, 1, 2, 3, 0))
        add("Am", "Open Am", intArrayOf(-1, 0, 2, 2, 1, 0), intArrayOf(0, 0, 2, 3, 1, 0))
        add("A7", "Open A7", intArrayOf(-1, 0, 2, 0, 2, 0), intArrayOf(0, 0, 2, 0, 3, 0))
        add("Am7", "Open Am7", intArrayOf(-1, 0, 2, 0, 1, 0), intArrayOf(0, 0, 2, 0, 1, 0))
        add("Amaj7", "Open Amaj7", intArrayOf(-1, 0, 2, 1, 2, 0), intArrayOf(0, 0, 2, 1, 3, 0))
        add("Asus2", "Open Asus2", intArrayOf(-1, 0, 2, 2, 0, 0), intArrayOf(0, 0, 1, 2, 0, 0))
        add("Asus4", "Open Asus4", intArrayOf(-1, 0, 2, 2, 3, 0), intArrayOf(0, 0, 1, 2, 3, 0))
        add("Am/G", "Am/G Slash", intArrayOf(3, 0, 2, 2, 1, 0), intArrayOf(4, 0, 2, 3, 1, 0))

        add("B7", "Open B7", intArrayOf(-1, 2, 1, 2, 0, 2), intArrayOf(0, 2, 1, 3, 0, 4))
        add("E5", "Open E5", intArrayOf(0, 2, 2, -1, -1, -1), intArrayOf(0, 1, 2, 0, 0, 0))
        add("A5", "Open A5", intArrayOf(-1, 0, 2, 2, -1, -1), intArrayOf(0, 0, 1, 2, 0, 0))
        add("D5", "Open D5", intArrayOf(-1, -1, 0, 2, 3, -1), intArrayOf(0, 0, 0, 1, 3, 0))
        add("Cdim", "Cdim", intArrayOf(-1, 3, 4, 2, 4, -1), intArrayOf(0, 2, 3, 1, 4, 0), 2, 0)
        add("Ddim", "Ddim Open", intArrayOf(-1, -1, 0, 1, 3, 1), intArrayOf(0, 0, 0, 1, 4, 2))
        add("Caug", "Caug", intArrayOf(-1, 3, 2, 1, 1, 0), intArrayOf(0, 4, 3, 1, 2, 0))
        add("Gaug", "Gaug", intArrayOf(3, 2, 1, 0, 0, 3), intArrayOf(3, 2, 1, 0, 0, 4))
    }

    fun getVoicings(rawChord: String): List<ChordVoicing> {
        val p = ChordEngine.parse(rawChord)
        if (!p.valid) return emptyList()
        val q = ChordEngine.canonicalQuality(p.quality)
        val key = p.root + q + (if (p.bass.isNotEmpty()) "/${p.bass}" else "")
        val out = mutableListOf<ChordVoicing>()
        db[key]?.let { out.addAll(it) }

        val rootPc = ChordEngine.noteToPitchClass(p.root)
        if (rootPc >= 0 && p.bass.isEmpty()) {
            val sharp = ChordEngine.pitchClassToName(rootPc, false)
            val flat = ChordEngine.pitchClassToName(rootPc, true)
            val altKey = (if (p.root == sharp) flat else sharp) + q
            db[altKey]?.let { out.addAll(it) }
            addMovableBarres(out, key, rootPc, q)
        }
        return out
    }

    private fun addMovableBarres(out: MutableList<ChordVoicing>, name: String, rootPc: Int, q: String) {
        val eFret = ((rootPc - 4) % 12 + 12) % 12
        if (eFret in 1..10) {
            when (q) {
                "" -> out.add(ChordVoicing(name, "E-Shape Barre (Fret $eFret)", intArrayOf(eFret, eFret + 2, eFret + 2, eFret + 1, eFret, eFret), intArrayOf(1, 3, 4, 2, 1, 1), eFret, eFret))
                "m" -> out.add(ChordVoicing(name, "Em-Shape Barre (Fret $eFret)", intArrayOf(eFret, eFret + 2, eFret + 2, eFret, eFret, eFret), intArrayOf(1, 3, 4, 1, 1, 1), eFret, eFret))
                "7" -> out.add(ChordVoicing(name, "E7-Shape Barre (Fret $eFret)", intArrayOf(eFret, eFret + 2, eFret, eFret + 1, eFret, eFret), intArrayOf(1, 3, 1, 2, 1, 1), eFret, eFret))
                "m7" -> out.add(ChordVoicing(name, "Em7-Shape Barre (Fret $eFret)", intArrayOf(eFret, eFret + 2, eFret, eFret, eFret, eFret), intArrayOf(1, 3, 1, 1, 1, 1), eFret, eFret))
                "maj7" -> out.add(ChordVoicing(name, "Emaj7 Barre (Fret $eFret)", intArrayOf(eFret, -1, eFret + 1, eFret + 1, eFret, -1), intArrayOf(1, 0, 3, 4, 2, 0), eFret, 0))
                "5" -> out.add(ChordVoicing(name, "Power Chord (6th, Fret $eFret)", intArrayOf(eFret, eFret + 2, eFret + 2, -1, -1, -1), intArrayOf(1, 3, 4, 0, 0, 0), eFret, 0))
            }
        }
        val aFret = ((rootPc - 9) % 12 + 12) % 12
        if (aFret in 1..10) {
            when (q) {
                "" -> out.add(ChordVoicing(name, "A-Shape Barre (Fret $aFret)", intArrayOf(-1, aFret, aFret + 2, aFret + 2, aFret + 2, aFret), intArrayOf(0, 1, 2, 3, 4, 1), aFret, aFret))
                "m" -> out.add(ChordVoicing(name, "Am-Shape Barre (Fret $aFret)", intArrayOf(-1, aFret, aFret + 2, aFret + 2, aFret + 1, aFret), intArrayOf(0, 1, 3, 4, 2, 1), aFret, aFret))
                "7" -> out.add(ChordVoicing(name, "A7-Shape Barre (Fret $aFret)", intArrayOf(-1, aFret, aFret + 2, aFret, aFret + 2, aFret), intArrayOf(0, 1, 3, 1, 4, 1), aFret, aFret))
                "m7" -> out.add(ChordVoicing(name, "Am7-Shape Barre (Fret $aFret)", intArrayOf(-1, aFret, aFret + 2, aFret, aFret + 1, aFret), intArrayOf(0, 1, 3, 1, 2, 1), aFret, aFret))
                "maj7" -> out.add(ChordVoicing(name, "Amaj7 Barre (Fret $aFret)", intArrayOf(-1, aFret, aFret + 2, aFret + 1, aFret + 2, aFret), intArrayOf(0, 1, 3, 2, 4, 1), aFret, aFret))
                "sus2" -> out.add(ChordVoicing(name, "Asus2 Barre (Fret $aFret)", intArrayOf(-1, aFret, aFret + 2, aFret + 2, aFret, aFret), intArrayOf(0, 1, 3, 4, 1, 1), aFret, aFret))
                "sus4" -> out.add(ChordVoicing(name, "Asus4 Barre (Fret $aFret)", intArrayOf(-1, aFret, aFret + 2, aFret + 2, aFret + 3, aFret), intArrayOf(0, 1, 2, 3, 4, 1), aFret, aFret))
                "dim" -> out.add(ChordVoicing(name, "Dim Triad (5th, Fret $aFret)", intArrayOf(-1, aFret, aFret + 1, max(0, aFret - 1), aFret + 1, -1), intArrayOf(0, 2, 3, 1, 4, 0), max(1, aFret - 1), 0))
                "aug" -> out.add(ChordVoicing(name, "Aug Triad (5th, Fret $aFret)", intArrayOf(-1, aFret + 1, aFret, max(0, aFret - 1), max(0, aFret - 1), -1), intArrayOf(0, 4, 3, 1, 2, 0), max(1, aFret - 1), 0))
                "5" -> out.add(ChordVoicing(name, "Power Chord (5th, Fret $aFret)", intArrayOf(-1, aFret, aFret + 2, aFret + 2, -1, -1), intArrayOf(0, 1, 3, 4, 0, 0), aFret, 0))
            }
        }
    }

    val roots = listOf("C", "C#", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    val qualities = listOf("", "m", "7", "maj7", "m7", "sus2", "sus4", "add9", "dim", "aug", "5")
}

object ChordProParser {
    private val DIR = Pattern.compile("^\\{([a-zA-Z_]+)(?::\\s*(.*))?\\}$")
    private val TOK = Pattern.compile("\\[([^\\]]+)\\]")

    data class ChordPlacement(val charIndex: Int, val chord: String, val valid: Boolean, val verified: Boolean)
    enum class LineType { SECTION, LYRIC_WITH_CHORDS, EMPTY }
    data class ParsedLine(val type: LineType, val text: String, val chords: List<ChordPlacement>, val rawLineIndex: Int = -1)

    data class ParsedSong(
        var title: String = "",
        var artist: String = "",
        var key: String = "C",
        var capo: Int = 0,
        var bpm: Int = 100,
        val lines: MutableList<ParsedLine> = mutableListOf(),
        val unknownChords: MutableList<String> = mutableListOf(),
        val uniqueChords: LinkedHashSet<String> = linkedSetOf()
    )

    fun parse(text: String, transposeSteps: Int, capoFret: Int, fallbackKey: String = "C"): ParsedSong {
        val out = ParsedSong(key = fallbackKey.ifBlank { "C" })
        if (text.isBlank()) return out
        val rawLines = text.replace("\r\n", "\n").split("\n")

        // First scan key directive so flat/sharp spelling reflects the effective transposed+capo key
        for (line in rawLines) {
            val dm = DIR.matcher(line.trim())
            if (dm.matches()) {
                val tag = (dm.group(1) ?: "").lowercase(Locale.US)
                val valStr = (dm.group(2) ?: "").trim()
                if (tag == "key" && valStr.isNotEmpty()) out.key = valStr
            }
        }
        val effectivePlayKey = ChordEngine.applyKeyAndCapo(out.key, transposeSteps, capoFret, ChordEngine.shouldPreferFlats(out.key))
        val preferFlats = ChordEngine.shouldPreferFlats(effectivePlayKey)

        for ((lineIdx, line) in rawLines.withIndex()) {
            val t = line.trim()
            if (t.isEmpty()) {
                out.lines.add(ParsedLine(LineType.EMPTY, "", emptyList(), lineIdx))
                continue
            }
            val dm = DIR.matcher(t)
            if (dm.matches()) {
                val tag = (dm.group(1) ?: "").lowercase(Locale.US)
                val valStr = (dm.group(2) ?: "").trim()
                when (tag) {
                    "title", "t" -> out.title = valStr
                    "artist", "subtitle", "st" -> out.artist = valStr
                    "key" -> out.key = valStr
                    "capo" -> valStr.toIntOrNull()?.let { out.capo = it.coerceIn(0, 11) }
                    "tempo", "bpm" -> valStr.toIntOrNull()?.let { out.bpm = it.coerceIn(40, 240) }
                    "comment", "c", "soc", "sov" -> if (valStr.isNotEmpty()) {
                        out.lines.add(ParsedLine(LineType.SECTION, valStr, emptyList(), lineIdx))
                    }
                }
                continue
            }

            if (t.startsWith("[") && t.endsWith("]") && t.indexOf(']', 1) == t.length - 1) {
                val inner = t.substring(1, t.length - 1).trim()
                if (!ChordEngine.isValidChord(inner)) {
                    out.lines.add(ParsedLine(LineType.SECTION, inner, emptyList(), lineIdx))
                    continue
                }
            }

            val lyric = StringBuilder()
            val placements = mutableListOf<ChordPlacement>()
            val tm = TOK.matcher(line)
            var last = 0
            while (tm.find()) {
                lyric.append(line, last, tm.start())
                val rawChord = (tm.group(1) ?: "").trim()
                val valid = ChordEngine.isValidChord(rawChord)
                val display = if (valid) ChordEngine.applyKeyAndCapo(rawChord, transposeSteps, capoFret, preferFlats) else rawChord
                val verified = valid && ChordDictionary.getVoicings(display).isNotEmpty()
                if (!valid || !verified) {
                    if (!out.unknownChords.contains(display)) out.unknownChords.add(display)
                }
                out.uniqueChords.add(display)
                placements.add(ChordPlacement(lyric.length, display, valid, verified))
                last = tm.end()
            }
            if (last < line.length) lyric.append(line, last, line.length)
            out.lines.add(ParsedLine(LineType.LYRIC_WITH_CHORDS, lyric.toString(), placements, lineIdx))
        }
        return out
    }

    fun insertChordAtChar(chordProText: String, rawLineIndex: Int, visibleCharOffset: Int, chord: String): String {
        val lines = chordProText.replace("\r\n", "\n").split("\n").toMutableList()
        if (rawLineIndex !in lines.indices) return chordProText
        val line = lines[rawLineIndex]
        val sb = StringBuilder()
        var visCount = 0
        var inserted = false
        var i = 0
        while (i < line.length) {
            if (line[i] == '[') {
                val close = line.indexOf(']', i)
                if (close > i) {
                    sb.append(line, i, close + 1)
                    i = close + 1
                    continue
                }
            }
            if (!inserted && visCount >= visibleCharOffset) {
                sb.append("[").append(chord).append("]")
                inserted = true
            }
            sb.append(line[i])
            visCount++
            i++
        }
        if (!inserted) sb.append("[").append(chord).append("]")
        lines[rawLineIndex] = sb.toString()
        return lines.joinToString("\n")
    }

    fun buildDocument(title: String, artist: String, key: String, capo: Int, bpm: Int, body: String): String {
        val sb = StringBuilder()
        sb.append("{title: ").append(title.trim()).append("}\n")
        sb.append("{artist: ").append(artist.trim()).append("}\n")
        sb.append("{key: ").append(key.trim().ifEmpty { "C" }).append("}\n")
        if (capo > 0) sb.append("{capo: ").append(capo).append("}\n")
        sb.append("{tempo: ").append(bpm.coerceIn(40, 240)).append("}\n\n")
        for (line in body.replace("\r\n", "\n").split("\n")) {
            val tl = line.trim().lowercase(Locale.US)
            if (tl.startsWith("{title:") || tl.startsWith("{artist:") || tl.startsWith("{key:") ||
                tl.startsWith("{capo:") || tl.startsWith("{tempo:")) continue
            sb.append(line).append("\n")
        }
        return sb.toString().trim()
    }
}

object SmartChordConverter {
    private val SECTION_REGEX = Regex(
        "^(intro|verse(\\s*\\d+)?|chorus|pre-?chorus|bridge|outro|solo|instrumental|interlude|refrain|coda|tag)\\s*:?$",
        RegexOption.IGNORE_CASE
    )
    private val BRACKETED_CHORD = Regex("\\[[A-G][#b]?[^\\]]*\\]")

    fun autoConvertIfNeeded(rawText: String): String {
        if (rawText.isBlank()) return rawText
        if (BRACKETED_CHORD.containsMatchIn(rawText)) return rawText

        val lines = rawText.replace("\t", "    ").replace("\r\n", "\n").split("\n")
        val out = mutableListOf<String>()
        var i = 0
        while (i < lines.size) {
            val cur = lines[i]
            val trimmed = cur.trim()
            if (trimmed.isEmpty()) { out.add(""); i++; continue }
            if (SECTION_REGEX.matches(trimmed)) { out.add("[${trimmed.removeSuffix(":").trim()}]"); i++; continue }
            if (isChordLine(cur)) {
                val next = lines.getOrNull(i + 1)
                if (next != null && next.isNotBlank() && !isChordLine(next) && !SECTION_REGEX.matches(next.trim())) {
                    out.add(mergeChordAndLyricLine(cur, next)); i += 2
                } else {
                    out.add(formatStandaloneChordLine(cur)); i++
                }
            } else {
                out.add(cur); i++
            }
        }
        return out.joinToString("\n")
    }

    private fun isChordLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        val tokens = trimmed.split(Regex("\\s+"))
        var chordCount = 0; var nonIgnored = 0
        for (rawTok in tokens) {
            val tok = rawTok.trim(',', '|', '/', '-', '*', '(', ')')
            if (tok.isEmpty() || tok.equals("N.C.", true) || Regex("^x\\d+$", RegexOption.IGNORE_CASE).matches(tok)) continue
            nonIgnored++
            if (ChordEngine.isValidChord(tok)) chordCount++ else return false
        }
        if (nonIgnored == 0) return false
        if (nonIgnored == 1 && (trimmed == "A" || trimmed == "Am") && !line.startsWith(" ")) return false
        return chordCount == nonIgnored
    }

    private fun formatStandaloneChordLine(chordLine: String): String {
        return Regex("\\S+").findAll(chordLine).joinToString("   ") { m ->
            val clean = m.value.trim(',', '|')
            if (ChordEngine.isValidChord(clean)) "[$clean]" else m.value
        }
    }

    private fun mergeChordAndLyricLine(chordLine: String, lyricLine: String): String {
        val chordMatches = Regex("\\S+").findAll(chordLine)
            .mapNotNull { m ->
                val clean = m.value.trim(',', '|')
                if (ChordEngine.isValidChord(clean)) m.range.first to clean else null
            }.toList()
        if (chordMatches.isEmpty()) return lyricLine
        val sb = StringBuilder(lyricLine)
        val maxIdx = chordMatches.maxOf { it.first }
        while (sb.length < maxIdx) sb.append(' ')
        for ((idx, chord) in chordMatches.asReversed()) sb.insert(idx.coerceIn(0, sb.length), "[$chord]")
        return sb.toString()
    }
}

object ScaleTheoryEngine {
    val scales = linkedMapOf(
        "Major (Ionian)" to intArrayOf(0, 2, 4, 5, 7, 9, 11),
        "Natural Minor (Aeolian)" to intArrayOf(0, 2, 3, 5, 7, 8, 10),
        "Minor Pentatonic" to intArrayOf(0, 3, 5, 7, 10),
        "Major Pentatonic" to intArrayOf(0, 2, 4, 7, 9),
        "Blues Scale" to intArrayOf(0, 3, 5, 6, 7, 10),
        "Dorian Mode" to intArrayOf(0, 2, 3, 5, 7, 9, 10),
        "Mixolydian Mode" to intArrayOf(0, 2, 4, 5, 7, 9, 10),
        "Harmonic Minor" to intArrayOf(0, 2, 3, 5, 7, 8, 11)
    )

    val progressions = listOf(
        "Pop Classic (I - V - vi - IV)",
        "50s Doo-Wop (I - vi - IV - V)",
        "Acoustic Folk (I - IV - V - I)",
        "12-Bar Blues (I7 - IV7 - V7)",
        "Minor Ballad (i - VI - III - VII)",
        "Jazz ii-V-I (ii7 - V7 - Imaj7)"
    )

    val strumPresets = listOf(
        StrumPattern("Island / Pop Strum", "4/4", listOf("D", "-", "D", "U", "-", "U", "D", "U")),
        StrumPattern("Folk Boom-Chick", "4/4", listOf("D", "-", "D", "U", "D", "-", "D", "U")),
        StrumPattern("Rock 8th Drive", "4/4", listOf("D", "D", "D", "D", "D", "D", "D", "D")),
        StrumPattern("Percussive Chuck", "4/4", listOf("D", "U", "X", "U", "D", "U", "X", "U")),
        StrumPattern("Waltz Feel", "3/4", listOf("D", "-", "D", "U", "D", "U"))
    )

    fun getScaleNoteNames(root: String, scaleName: String): List<String> {
        val rootPc = max(0, ChordEngine.noteToPitchClass(root))
        val flats = ChordEngine.shouldPreferFlats(root)
        val iv = scales[scaleName] ?: intArrayOf(0, 2, 4, 5, 7, 9, 11)
        return iv.map { ChordEngine.pitchClassToName(rootPc + it, flats) }
    }

    fun isPitchInScale(pitchClass: Int, rootPc: Int, scaleName: String): Boolean {
        val rel = ((pitchClass - rootPc) % 12 + 12) % 12
        val iv = scales[scaleName] ?: return false
        return iv.any { it == rel }
    }

    fun buildProgressionChords(root: String, progName: String): List<String> {
        val rootPc = max(0, ChordEngine.noteToPitchClass(root))
        val flats = ChordEngine.shouldPreferFlats(root)
        val (steps, quals) = when {
            progName.contains("I - V - vi - IV") -> intArrayOf(0, 7, 9, 5) to arrayOf("", "", "m", "")
            progName.contains("I - vi - IV - V") -> intArrayOf(0, 9, 5, 7) to arrayOf("", "m", "", "")
            progName.contains("I - IV - V - I") -> intArrayOf(0, 5, 7, 0) to arrayOf("", "", "", "")
            progName.contains("Blues") -> intArrayOf(0, 5, 0, 7) to arrayOf("7", "7", "7", "7")
            progName.contains("Minor Ballad") -> intArrayOf(0, 8, 3, 10) to arrayOf("m", "", "", "")
            else -> intArrayOf(2, 7, 0, 0) to arrayOf("m7", "7", "maj7", "maj7")
        }
        return steps.indices.map { i -> ChordEngine.pitchClassToName(rootPc + steps[i], flats) + quals[i] }
    }
}

// ============================================================================
// 4. SQLITE OFFLINE SONGBOOK DATABASE + STORAGE CLEANER
// ============================================================================
object StorageCleaner {
    fun trimAppStorage(context: Context): Long {
        fun deleteDirContents(dir: File?) {
            if (dir == null || !dir.exists()) return
            dir.listFiles()?.forEach { child ->
                try { child.deleteRecursively() } catch (_: Throwable) { }
            }
        }
        deleteDirContents(context.cacheDir)
        deleteDirContents(context.codeCacheDir)
        // Remove leftover Chromium WebView storage so size stops growing
        val webViewDir = File(context.dataDir, "app_webview")
        if (webViewDir.exists()) {
            try { webViewDir.deleteRecursively() } catch (_: Throwable) { }
        }
        return getDatabaseSizeBytes(context)
    }

    fun getDatabaseSizeBytes(context: Context): Long {
        val dbFile = context.getDatabasePath("fretcraft_studio.db")
        val walFile = File(dbFile.path + "-wal")
        return (if (dbFile.exists()) dbFile.length() else 0L) + (if (walFile.exists()) walFile.length() else 0L)
    }
}

class SongbookDatabase(context: Context) : SQLiteOpenHelper(context, "fretcraft_studio.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE songs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                catalog_source_id TEXT DEFAULT '',
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT DEFAULT '',
                genre TEXT DEFAULT '',
                musical_key TEXT DEFAULT 'C',
                capo INTEGER DEFAULT 0,
                bpm INTEGER DEFAULT 100,
                chordpro_content TEXT NOT NULL,
                source_label TEXT DEFAULT 'Local',
                verified_arrangement INTEGER DEFAULT 0,
                favorite INTEGER DEFAULT 0,
                created_at INTEGER NOT NULL,
                last_opened_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_songs_title_artist ON songs(title, artist)")
        db.execSQL("CREATE TABLE playlists (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE playlist_songs (playlist_id INTEGER NOT NULL, song_id INTEGER NOT NULL, added_at INTEGER NOT NULL, PRIMARY KEY (playlist_id, song_id))")
        db.execSQL("CREATE TABLE app_prefs (pref_key TEXT PRIMARY KEY, pref_val TEXT NOT NULL)")
        seedVerifiedStarterSongs(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            seedAdditionalPublicDomainSongs(db)
        }
    }

    private fun seedVerifiedStarterSongs(db: SQLiteDatabase) {
        seedAdditionalPublicDomainSongs(db)
    }

    private fun seedAdditionalPublicDomainSongs(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        val starters = listOf(
            Song(catalogSourceId = "pd_amazing_grace", title = "Amazing Grace", artist = "John Newton (Traditional)", album = "Public Domain Hymns", genre = "Folk / Acoustic", musicalKey = "G", bpm = 84, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true, favorite = true,
                chordProContent = "{title: Amazing Grace}\n{artist: John Newton (Traditional)}\n{key: G}\n{tempo: 84}\n\n[Verse 1]\nA[G]mazing [G7]grace how [C]sweet the [G]sound\nThat saved a [Em]wretch like [D]me [D7]\nI [G]once was [G7]lost but [C]now am [G]found\nWas blind but [Em]now [D]I [G]see\n\n[Verse 2]\n'Twas [G]grace that [G7]taught my [C]heart to [G]fear\nAnd grace my [Em]fears re[D]lieved [D7]\nHow [G]precious [G7]did that [C]grace ap[G]pear\nThe hour I [Em]first [D]be[G]lieved"),
            Song(catalogSourceId = "pd_rising_sun", title = "House of the Rising Sun", artist = "Traditional American Folk", album = "Public Domain Folk", genre = "Folk Blues", musicalKey = "Am", bpm = 78, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true, favorite = true,
                chordProContent = "{title: House of the Rising Sun}\n{artist: Traditional American Folk}\n{key: Am}\n{tempo: 78}\n\n[Verse 1]\nThere [Am]is a [C]house in [D]New Or[F]leans\nThey [Am]call the [C]Rising [E]Sun [E7]\nAnd it's [Am]been the [C]ruin of [D]many a poor [F]boy\nAnd [Am]God I [E7]know I'm [Am]one"),
            Song(catalogSourceId = "pd_scarborough_fair", title = "Scarborough Fair", artist = "Traditional English Ballad", album = "Public Domain Ballads", genre = "Celtic / Folk", musicalKey = "Dm", bpm = 92, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Scarborough Fair}\n{artist: Traditional English Ballad}\n{key: Dm}\n{tempo: 92}\n\n[Verse 1]\nAre you [Dm]going to [C]Scarborough [Dm]Fair?\n[F]Parsley, [Dm]sage, rose[G]mary and [Dm]thyme\nRe[F]member me to [C]one who lives [Dm]there\nShe once [C]was a true [Dm]love of mine"),
            Song(catalogSourceId = "pd_greensleeves", title = "Greensleeves", artist = "Traditional 16th Century", album = "Public Domain Classics", genre = "Classical / Acoustic", musicalKey = "Am", bpm = 90, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Greensleeves}\n{artist: Traditional 16th Century}\n{key: Am}\n{tempo: 90}\n\n[Verse 1]\nA[Am]las, my [G]love, you [F]do me [E7]wrong\nTo [Am]cast me [C]off dis[G]courteously\nFor [Am]I have [G]loved you [F]oh so [E7]long\nDe[Am]lighting [E7]in your [Am]company\n\n[Chorus]\n[C]Greensleeves was [G]all my joy\n[Am]Greensleeves was [E7]my delight\n[C]Greensleeves was my [G]heart of gold\nAnd [Am]who but my [E7]Lady [Am]Greensleeves"),
            Song(catalogSourceId = "pd_auld_lang_syne", title = "Auld Lang Syne", artist = "Robert Burns (Traditional)", album = "Scottish Folk", genre = "Folk", musicalKey = "F", bpm = 88, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Auld Lang Syne}\n{artist: Robert Burns (Traditional)}\n{key: F}\n{tempo: 88}\n\n[Verse 1]\nShould [F]auld acquaintance [C]be forgot\nAnd [Dm]never brought to [Bb]mind?\nShould [F]auld acquaintance [C]be forgot\nAnd [Dm]auld [Bb]lang [F]syne?\n\n[Chorus]\nFor [F]auld lang [C]syne, my dear\nFor [Dm]auld lang [Bb]syne\nWe'll [F]tak' a cup o' [C]kindness yet\nFor [Dm]auld [Bb]lang [F]syne"),
            Song(catalogSourceId = "pd_danny_boy", title = "Danny Boy", artist = "Frederic Weatherly (Traditional)", album = "Irish Ballads", genre = "Celtic / Ballad", musicalKey = "C", bpm = 72, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Danny Boy}\n{artist: Frederic Weatherly (Traditional)}\n{key: C}\n{tempo: 72}\n\n[Verse 1]\nOh Danny [C]boy, the pipes, the pipes are [F]calling\nFrom glen to [C]glen, and down the mountain [G]side [G7]\nThe summer's [C]gone, and all the roses [F]falling\n'Tis you, 'tis [C]you must [G7]go and I must [C]bide"),
            Song(catalogSourceId = "pd_red_river_valley", title = "Red River Valley", artist = "Traditional Western Folk", album = "Public Domain Folk", genre = "Country / Folk", musicalKey = "G", bpm = 96, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Red River Valley}\n{artist: Traditional Western Folk}\n{key: G}\n{tempo: 96}\n\n[Verse 1]\nFrom this [G]valley they say you are [D7]going\nWe will [G]miss your bright eyes and sweet [C]smile\nFor they [D7]say you are taking the [G]sunshine\nThat has [D7]brightened our pathway a[G]while"),
            Song(catalogSourceId = "pd_banks_of_ohio", title = "Banks of the Ohio", artist = "Traditional Folk Ballad", album = "Public Domain Folk", genre = "Bluegrass / Folk", musicalKey = "G", bpm = 104, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Banks of the Ohio}\n{artist: Traditional Folk Ballad}\n{key: G}\n{tempo: 104}\n\n[Verse 1]\nI asked my [G]love to take a [D7]walk\nTo take a walk, just a little [G]walk\nDown beside where the waters [C]flow\nDown by the [G]banks of the [D7]Ohi[G]o"),
            Song(catalogSourceId = "pd_whiskey_in_the_jar", title = "Whiskey in the Jar", artist = "Traditional Irish Folk", album = "Irish Pub Classics", genre = "Celtic / Folk", musicalKey = "G", bpm = 124, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Whiskey in the Jar}\n{artist: Traditional Irish Folk}\n{key: G}\n{tempo: 124}\n\n[Verse 1]\nAs [G]I was going over the [Em]Cork and Kerry mountains\nI [C]saw Captain Farrell and his [G]money he was counting\nI [G]first produced my pistol and [Em]then produced my rapier\nI [C]said stand and deliver or the [G]devil he may take ya\n\n[Chorus]\n[D]Musha ring dum-a-do dum-a-da\n[C]Whack fol the daddy-o, [G]whack fol the daddy-o\nThere's [D]whiskey in the [G]jar"),
            Song(catalogSourceId = "pd_shenandoah", title = "Shenandoah", artist = "Traditional American Sea Shanty", album = "Public Domain Classics", genre = "Folk", musicalKey = "C", bpm = 76, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Shenandoah}\n{artist: Traditional American Sea Shanty}\n{key: C}\n{tempo: 76}\n\n[Verse 1]\nOh [C]Shenan[Am]doah, I [F]long to [C]see you\nA[Am]way, you [G]rolling [C]river\nOh [C]Shenan[Em]doah, I [F]long to [C]hear you\nA[G7]way, we're [C]bound a[F]way\nAcross the [C]wide Mis[G7]sou[C]ri"),
            Song(catalogSourceId = "pd_midnight_special", title = "The Midnight Special", artist = "Traditional Blues / Lead Belly", album = "Public Domain Blues", genre = "Folk Blues", musicalKey = "D", bpm = 112, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: The Midnight Special}\n{artist: Traditional Blues / Lead Belly}\n{key: D}\n{tempo: 112}\n\n[Chorus]\nLet the [D]Midnight [G]Special shine a [D]light on me\nLet the [A7]Midnight Special shine an ever-loving [D]light on me"),
            Song(catalogSourceId = "pd_silent_night", title = "Silent Night", artist = "Franz Xaver Gruber (Traditional)", album = "Public Domain Carols", genre = "Acoustic / Holiday", musicalKey = "C", bpm = 68, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Silent Night}\n{artist: Franz Xaver Gruber (Traditional)}\n{key: C}\n{tempo: 68}\n\n[Verse 1]\n[C]Silent night, holy night\n[G7]All is calm, [C]all is bright\n[F]Round yon virgin [C]mother and child\n[F]Holy infant so [C]tender and mild\n[G7]Sleep in heavenly [C]peace\n[G7]Sleep in heavenly [C]peace"),
            Song(catalogSourceId = "pd_will_circle_be_unbroken", title = "Will the Circle Be Unbroken", artist = "Ada R. Habershon (Traditional)", album = "Public Domain Gospel", genre = "Country / Gospel", musicalKey = "G", bpm = 108, sourceLabel = "Public Domain (Verified)", verifiedArrangement = true,
                chordProContent = "{title: Will the Circle Be Unbroken}\n{artist: Ada R. Habershon (Traditional)}\n{key: G}\n{tempo: 108}\n\n[Chorus]\nWill the [G]circle be unbroken\nBy and [C]by, Lord, by and [G]by\nThere's a better home a-waiting\nIn the [D7]sky, Lord, in the [G]sky")
        )
        for ((idx, s) in starters.withIndex()) {
            db.rawQuery("SELECT id FROM songs WHERE catalog_source_id = ? LIMIT 1", arrayOf(s.catalogSourceId)).use { c ->
                if (c.moveToFirst()) return@use
                val cv = ContentValues().apply {
                    put("catalog_source_id", s.catalogSourceId); put("title", s.title); put("artist", s.artist)
                    put("album", s.album); put("genre", s.genre); put("musical_key", s.musicalKey)
                    put("capo", s.capo); put("bpm", s.bpm); put("chordpro_content", s.chordProContent)
                    put("source_label", s.sourceLabel); put("verified_arrangement", 1)
                    put("favorite", if (s.favorite) 1 else 0)
                    put("created_at", now - idx * 1000L); put("last_opened_at", now - idx * 1000L)
                }
                db.insert("songs", null, cv)
            }
        }
    }

    private fun cursorToSong(c: Cursor): Song = Song(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        catalogSourceId = c.getString(c.getColumnIndexOrThrow("catalog_source_id")) ?: "",
        title = c.getString(c.getColumnIndexOrThrow("title")) ?: "",
        artist = c.getString(c.getColumnIndexOrThrow("artist")) ?: "",
        album = c.getString(c.getColumnIndexOrThrow("album")) ?: "",
        genre = c.getString(c.getColumnIndexOrThrow("genre")) ?: "",
        musicalKey = c.getString(c.getColumnIndexOrThrow("musical_key")) ?: "C",
        capo = c.getInt(c.getColumnIndexOrThrow("capo")),
        bpm = c.getInt(c.getColumnIndexOrThrow("bpm")),
        chordProContent = c.getString(c.getColumnIndexOrThrow("chordpro_content")) ?: "",
        sourceLabel = c.getString(c.getColumnIndexOrThrow("source_label")) ?: "Local",
        verifiedArrangement = c.getInt(c.getColumnIndexOrThrow("verified_arrangement")) == 1,
        favorite = c.getInt(c.getColumnIndexOrThrow("favorite")) == 1,
        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
        lastOpenedAt = c.getLong(c.getColumnIndexOrThrow("last_opened_at"))
    )

    fun getAllSongs(): List<Song> {
        val list = mutableListOf<Song>()
        readableDatabase.rawQuery("SELECT * FROM songs ORDER BY last_opened_at DESC, title ASC", null).use { c ->
            while (c.moveToNext()) list.add(cursorToSong(c))
        }
        return list
    }

    fun getSongById(id: Long): Song? {
        readableDatabase.rawQuery("SELECT * FROM songs WHERE id = ?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) cursorToSong(c) else null
        }
    }

    fun existsByCatalogOrTitleArtist(sourceId: String, title: String, artist: String): Song? {
        if (sourceId.isNotBlank()) {
            readableDatabase.rawQuery("SELECT * FROM songs WHERE catalog_source_id = ? LIMIT 1", arrayOf(sourceId)).use { c ->
                if (c.moveToFirst()) return cursorToSong(c)
            }
        }
        readableDatabase.rawQuery(
            "SELECT * FROM songs WHERE LOWER(title) = LOWER(?) AND LOWER(artist) = LOWER(?) LIMIT 1",
            arrayOf(title.trim(), artist.trim())
        ).use { c -> if (c.moveToFirst()) return cursorToSong(c) }
        return null
    }

    fun searchLocalSongs(query: String): List<Song> {
        val q = "%${query.trim()}%"
        val list = mutableListOf<Song>()
        readableDatabase.rawQuery(
            "SELECT * FROM songs WHERE title LIKE ? OR artist LIKE ? OR album LIKE ? OR genre LIKE ? OR chordpro_content LIKE ? ORDER BY favorite DESC, last_opened_at DESC",
            arrayOf(q, q, q, q, q)
        ).use { c -> while (c.moveToNext()) list.add(cursorToSong(c)) }
        return list
    }

    fun saveOrUpdateFromCatalog(entry: CatalogEntry, fullChordPro: String, verified: Boolean): Song {
        val existing = existsByCatalogOrTitleArtist(entry.sourceId, entry.title, entry.artist)
        val now = System.currentTimeMillis()
        if (existing != null) {
            val updated = existing.copy(
                lastOpenedAt = now,
                chordProContent = if (existing.chordProContent.length < fullChordPro.length) fullChordPro else existing.chordProContent
            )
            saveSong(updated)
            return updated
        }
        val newSong = Song(
            catalogSourceId = entry.sourceId, title = entry.title, artist = entry.artist,
            album = entry.album, genre = entry.genre, musicalKey = ChordProParser.parse(fullChordPro, 0, 0).key,
            chordProContent = fullChordPro, sourceLabel = entry.sourceProvider,
            verifiedArrangement = verified, createdAt = now, lastOpenedAt = now
        )
        val id = saveSong(newSong)
        return newSong.copy(id = id)
    }

    fun saveSong(song: Song): Long {
        val parsed = ChordProParser.parse(song.chordProContent, 0, 0, song.musicalKey)
        val cv = ContentValues().apply {
            put("catalog_source_id", song.catalogSourceId); put("title", song.title.trim())
            put("artist", song.artist.trim()); put("album", song.album.trim())
            put("genre", song.genre.trim()); put("musical_key", song.musicalKey.ifBlank { parsed.key })
            put("capo", song.capo.coerceIn(0, 11)); put("bpm", song.bpm.coerceIn(40, 240))
            put("chordpro_content", song.chordProContent); put("source_label", song.sourceLabel)
            put("verified_arrangement", if (song.verifiedArrangement) 1 else 0)
            put("favorite", if (song.favorite) 1 else 0)
            put("created_at", song.createdAt); put("last_opened_at", song.lastOpenedAt)
        }
        return if (song.id > 0L) {
            writableDatabase.update("songs", cv, "id = ?", arrayOf(song.id.toString()))
            song.id
        } else writableDatabase.insert("songs", null, cv)
    }

    fun deleteSong(songId: Long) {
        writableDatabase.delete("playlist_songs", "song_id = ?", arrayOf(songId.toString()))
        writableDatabase.delete("songs", "id = ?", arrayOf(songId.toString()))
    }

    fun toggleFavorite(songId: Long): Boolean {
        val s = getSongById(songId) ?: return false
        val next = !s.favorite
        val cv = ContentValues().apply { put("favorite", if (next) 1 else 0) }
        writableDatabase.update("songs", cv, "id = ?", arrayOf(songId.toString()))
        return next
    }

    fun touchLastOpened(songId: Long) {
        val cv = ContentValues().apply { put("last_opened_at", System.currentTimeMillis()) }
        writableDatabase.update("songs", cv, "id = ?", arrayOf(songId.toString()))
    }

    fun getPlaylists(): List<Playlist> {
        val list = mutableListOf<Playlist>()
        readableDatabase.rawQuery(
            "SELECT p.id, p.name, p.created_at, COUNT(ps.song_id) FROM playlists p LEFT JOIN playlist_songs ps ON p.id = ps.playlist_id GROUP BY p.id ORDER BY p.created_at DESC",
            null
        ).use { c -> while (c.moveToNext()) list.add(Playlist(c.getLong(0), c.getString(1), c.getInt(3), c.getLong(2))) }
        return list
    }

    fun createPlaylist(name: String): Long {
        val clean = name.trim()
        if (clean.isEmpty()) return -1L
        val cv = ContentValues().apply { put("name", clean); put("created_at", System.currentTimeMillis()) }
        return writableDatabase.insertWithOnConflict("playlists", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun deletePlaylist(playlistId: Long) {
        writableDatabase.delete("playlist_songs", "playlist_id = ?", arrayOf(playlistId.toString()))
        writableDatabase.delete("playlists", "id = ?", arrayOf(playlistId.toString()))
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        val cv = ContentValues().apply { put("playlist_id", playlistId); put("song_id", songId); put("added_at", System.currentTimeMillis()) }
        writableDatabase.insertWithOnConflict("playlist_songs", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun getSongsInPlaylist(playlistId: Long): List<Song> {
        val list = mutableListOf<Song>()
        readableDatabase.rawQuery(
            "SELECT s.* FROM songs s INNER JOIN playlist_songs ps ON s.id = ps.song_id WHERE ps.playlist_id = ? ORDER BY ps.added_at DESC",
            arrayOf(playlistId.toString())
        ).use { c -> while (c.moveToNext()) list.add(cursorToSong(c)) }
        return list
    }

    fun loadSettings(): AppSettings {
        val map = mutableMapOf<String, String>()
        readableDatabase.rawQuery("SELECT pref_key, pref_val FROM app_prefs", null).use { c ->
            while (c.moveToNext()) map[c.getString(0)] = c.getString(1)
        }
        return AppSettings(
            darkTheme = map["dark_theme"]?.toBooleanStrictOrNull() ?: true,
            leftHandedMode = map["left_handed"]?.toBooleanStrictOrNull() ?: false,
            a4CalibrationHz = map["a4_hz"]?.toDoubleOrNull() ?: 440.0,
            customTuningNotes = map["custom_notes"] ?: "E2,A2,D3,G3,B3,E4",
            customTuningMidi = map["custom_midi"] ?: "40,45,50,55,59,64"
        )
    }

    fun saveSettings(s: AppSettings) {
        fun put(k: String, v: String) {
            val cv = ContentValues().apply { put("pref_key", k); put("pref_val", v) }
            writableDatabase.insertWithOnConflict("app_prefs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
        put("dark_theme", s.darkTheme.toString()); put("left_handed", s.leftHandedMode.toString())
        put("a4_hz", s.a4CalibrationHz.toString()); put("custom_notes", s.customTuningNotes)
        put("custom_midi", s.customTuningMidi)
    }

    fun exportBackupJson(): String {
        val root = JSONObject()
        val songsArr = JSONArray()
        for (s in getAllSongs()) {
            songsArr.put(JSONObject().apply {
                put("catalogSourceId", s.catalogSourceId); put("title", s.title); put("artist", s.artist)
                put("album", s.album); put("genre", s.genre); put("musicalKey", s.musicalKey)
                put("capo", s.capo); put("bpm", s.bpm); put("chordProContent", s.chordProContent)
                put("sourceLabel", s.sourceLabel); put("verifiedArrangement", s.verifiedArrangement); put("favorite", s.favorite)
            })
        }
        root.put("app", "FretCraft Studio"); root.put("version", 1); root.put("songs", songsArr)
        return root.toString(2)
    }

    fun importBackupJson(json: String): Int {
        val arr = JSONObject(json).getJSONArray("songs")
        var imported = 0
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val title = o.optString("title", "").trim()
            val artist = o.optString("artist", "").trim()
            if (title.isEmpty() || existsByCatalogOrTitleArtist(o.optString("catalogSourceId", ""), title, artist) != null) continue
            saveSong(Song(
                catalogSourceId = o.optString("catalogSourceId", ""), title = title, artist = artist.ifEmpty { "Unknown Artist" },
                album = o.optString("album", ""), genre = o.optString("genre", ""), musicalKey = o.optString("musicalKey", "C"),
                capo = o.optInt("capo", 0), bpm = o.optInt("bpm", 100), chordProContent = o.optString("chordProContent", ""),
                sourceLabel = o.optString("sourceLabel", "Backup Restore"),
                verifiedArrangement = o.optBoolean("verifiedArrangement", false), favorite = o.optBoolean("favorite", false)
            ))
            imported++
        }
        return imported
    }

    fun importChordProText(rawText: String, fallbackTitle: String): Song {
        val converted = SmartChordConverter.autoConvertIfNeeded(rawText)
        val parsed = ChordProParser.parse(converted, 0, 0)
        val title = parsed.title.ifBlank { fallbackTitle.removeSuffix(".cho").removeSuffix(".txt").removeSuffix(".chordpro").ifBlank { "Imported Song" } }
        val artist = parsed.artist.ifBlank { "Imported Chart" }
        val song = Song(
            title = title, artist = artist, musicalKey = parsed.key, capo = parsed.capo, bpm = parsed.bpm,
            chordProContent = converted, sourceLabel = "Auto-Converted Import",
            verifiedArrangement = parsed.unknownChords.isEmpty() && parsed.uniqueChords.isNotEmpty()
        )
        val id = saveSong(song)
        return song.copy(id = id)
    }
}

// ============================================================================
// 5. REAL 1M+ EXPANDABLE MUSIC CATALOG + DIRECT CHORD LOOKUP (NO BROWSER)
// ============================================================================
object CatalogClient {
    data class SearchResponse(
        val entries: List<CatalogEntry>,
        val totalCatalogMatches: Long,
        val sourceSummary: String,
        val errorMessage: String? = null
    )

    private fun httpGetJson(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 9000; readTimeout = 10000
            setRequestProperty("User-Agent", "FretCraftStudio/1.0 (https://github.com/lunageralddlsjbc-prog)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (stream == null) throw IllegalStateException("HTTP $code")
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { br ->
                val sb = StringBuilder()
                var line: String?
                while (br.readLine().also { line = it } != null) sb.append(line)
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                return sb.toString()
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchLiveCatalogCount(): Long = withContext(Dispatchers.IO) {
        try {
            JSONObject(httpGetJson("https://musicbrainz.org/ws/2/recording/?query=guitar&fmt=json&limit=1")).optLong("count", 0L)
        } catch (_: Throwable) { 0L }
    }

    suspend fun tryFetchDirectAuthorizedChords(title: String, artist: String, existingLyrics: String): String? = withContext(Dispatchers.IO) {
        // 1. Check StartJamming public canonical Songbook API (zero browser, zero API key)
        try {
            val q = URLEncoder.encode(title.trim(), "UTF-8")
            val searchStr = httpGetJson("https://www.startjamming.com/api/songs/search?for=agent&q=$q&limit=5")
            val results = JSONObject(searchStr).optJSONArray("results") ?: JSONArray()
            for (i in 0 until results.length()) {
                val item = results.getJSONObject(i)
                val rTitle = item.optString("title", "")
                val id = item.optString("id", "")
                if (id.isNotBlank() && rTitle.equals(title.trim(), ignoreCase = true)) {
                    val fullJson = JSONObject(httpGetJson("https://www.startjamming.com/api/songs/$id/full?for=agent"))
                    val key = fullJson.optString("key", "G").ifBlank { "G" }
                    val lyrics = fullJson.optString("lyrics", existingLyrics).trim()
                    val sections = fullJson.optJSONArray("sections")
                    val chordSummary = StringBuilder()
                    if (sections != null) {
                        for (sIdx in 0 until sections.length()) {
                            val sec = sections.getJSONObject(sIdx)
                            val secName = sec.optString("name", "Section")
                            val chords = sec.optString("standard_chords", sec.optString("chords", "")).trim()
                            if (chords.isNotEmpty()) {
                                val tokens = chords.split(Regex("\\s+")).filter { it != "/" && it != "-" && it != "—" && ChordEngine.isValidChord(it) }
                                if (tokens.isNotEmpty()) {
                                    chordSummary.append("[").append(secName).append("]\n")
                                    chordSummary.append(tokens.joinToString("   ") { "[$it]" }).append("\n\n")
                                }
                            }
                        }
                    }
                    if (chordSummary.isNotEmpty()) {
                        return@withContext buildString {
                            append("{title: ").append(title).append("}\n")
                            append("{artist: ").append(artist).append("}\n")
                            append("{key: ").append(key).append("}\n")
                            append("{tempo: 100}\n\n")
                            append(chordSummary.toString())
                            if (lyrics.isNotEmpty()) {
                                append("[Lyrics]\n").append(lyrics)
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) { }
        null
    }

    suspend fun searchCatalog(query: String, searchMode: String, db: SongbookDatabase): SearchResponse = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext SearchResponse(emptyList(), 0L, "Enter a song, artist, genre, or chords")

        val combined = mutableListOf<CatalogEntry>()
        val seenKeys = hashSetOf<String>()
        var totalMatches = 0L

        for (s in db.searchLocalSongs(trimmed)) {
            val key = "${s.title.lowercase(Locale.US)}|${s.artist.lowercase(Locale.US)}"
            if (seenKeys.add(key)) {
                combined.add(CatalogEntry(
                    sourceId = s.catalogSourceId.ifBlank { "local_${s.id}" }, sourceProvider = s.sourceLabel,
                    title = s.title, artist = s.artist, album = s.album, genre = s.genre,
                    durationLabel = "${s.bpm} BPM", chordProContent = s.chordProContent,
                    verifiedArrangement = s.verifiedArrangement, savedOffline = true
                ))
            }
        }
        if (searchMode == "Chords") {
            return@withContext SearchResponse(combined, combined.size.toLong(), "Offline Verified Chord Search (${combined.size} matches)")
        }

        var mbError: String? = null
        try {
            val mbQuery = when (searchMode) {
                "Title" -> "recording:\"$trimmed\""
                "Artist" -> "artist:\"$trimmed\""
                "Album" -> "release:\"$trimmed\""
                "Genre" -> "tag:\"$trimmed\""
                else -> trimmed
            }
            val root = JSONObject(httpGetJson("https://musicbrainz.org/ws/2/recording/?query=${URLEncoder.encode(mbQuery, "UTF-8")}&fmt=json&limit=25"))
            totalMatches = root.optLong("count", 0L)
            val recs = root.optJSONArray("recordings") ?: JSONArray()
            for (i in 0 until recs.length()) {
                val r = recs.getJSONObject(i)
                val mbid = r.optString("id", "")
                val title = r.optString("title", "").trim()
                if (title.isEmpty()) continue
                val ac = r.optJSONArray("artist-credit")
                val artist = if (ac != null && ac.length() > 0) ac.getJSONObject(0).optString("name", "Unknown Artist").trim() else "Unknown Artist"
                val rel = r.optJSONArray("releases")
                val album = if (rel != null && rel.length() > 0) rel.getJSONObject(0).optString("title", "") else ""
                val tags = r.optJSONArray("tags")
                val genre = if (tags != null && tags.length() > 0) tags.getJSONObject(0).optString("name", "") else ""
                val ms = r.optLong("length", 0L)
                val dur = if (ms > 0L) String.format(Locale.US, "%d:%02d", (ms / 1000L) / 60, (ms / 1000L) % 60) else ""
                val key = "${title.lowercase(Locale.US)}|${artist.lowercase(Locale.US)}"
                if (seenKeys.add(key)) {
                    val existing = db.existsByCatalogOrTitleArtist("mb_$mbid", title, artist)
                    combined.add(CatalogEntry(
                        sourceId = "mb_$mbid", sourceProvider = "MusicBrainz Catalog", title = title, artist = artist,
                        album = album, genre = genre, durationLabel = dur,
                        chordProContent = existing?.chordProContent ?: "",
                        verifiedArrangement = existing?.verifiedArrangement ?: false, savedOffline = existing != null
                    ))
                }
            }
        } catch (t: Throwable) { mbError = t.message }

        if (combined.size < 8) {
            try {
                val entity = if (searchMode == "Album") "album" else "song"
                val arr = JSONObject(httpGetJson("https://itunes.apple.com/search?term=${URLEncoder.encode(trimmed, "UTF-8")}&media=music&entity=$entity&limit=15"))
                    .optJSONArray("results") ?: JSONArray()
                totalMatches = max(totalMatches, arr.length().toLong())
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val title = item.optString("trackName", item.optString("collectionName", "")).trim()
                    val artist = item.optString("artistName", "").trim()
                    if (title.isEmpty() || artist.isEmpty()) continue
                    val trackId = item.optLong("trackId", 0L)
                    val key = "${title.lowercase(Locale.US)}|${artist.lowercase(Locale.US)}"
                    if (seenKeys.add(key)) {
                        val existing = db.existsByCatalogOrTitleArtist("it_$trackId", title, artist)
                        val ms = item.optLong("trackTimeMillis", 0L)
                        val dur = if (ms > 0) String.format(Locale.US, "%d:%02d", (ms / 1000) / 60, (ms / 1000) % 60) else ""
                        combined.add(CatalogEntry(
                            sourceId = "it_$trackId", sourceProvider = "iTunes Music Catalog", title = title, artist = artist,
                            album = item.optString("collectionName", ""), genre = item.optString("primaryGenreName", ""),
                            durationLabel = dur, chordProContent = existing?.chordProContent ?: "",
                            verifiedArrangement = existing?.verifiedArrangement ?: false, savedOffline = existing != null
                        ))
                    }
                }
            } catch (_: Throwable) { }
        }
        val summary = if (totalMatches > 0L) "Catalog matches: %,d • Showing %d".format(Locale.US, totalMatches, combined.size) else "Offline/Local results: ${combined.size}"
        SearchResponse(combined, totalMatches, summary, if (combined.isEmpty()) mbError else null)
    }

    suspend fun fetchAndSaveSongOffline(entry: CatalogEntry, db: SongbookDatabase): Song = withContext(Dispatchers.IO) {
        val existing = db.existsByCatalogOrTitleArtist(entry.sourceId, entry.title, entry.artist)
        if (existing != null) { db.touchLastOpened(existing.id); return@withContext existing }
        if (entry.chordProContent.isNotBlank()) return@withContext db.saveOrUpdateFromCatalog(entry, entry.chordProContent, entry.verifiedArrangement)

        var authorizedLyrics = ""
        try {
            val lrc = httpGetJson("https://lrclib.net/api/get?track_name=${URLEncoder.encode(entry.title, "UTF-8")}&artist_name=${URLEncoder.encode(entry.artist, "UTF-8")}")
            authorizedLyrics = JSONObject(lrc).optString("plainLyrics", "").trim()
        } catch (_: Throwable) {
            try {
                val arr = JSONArray(httpGetJson("https://lrclib.net/api/search?q=${URLEncoder.encode("${entry.title} ${entry.artist}", "UTF-8")}"))
                if (arr.length() > 0) authorizedLyrics = arr.getJSONObject(0).optString("plainLyrics", "").trim()
            } catch (_: Throwable) { }
        }

        val directChords = tryFetchDirectAuthorizedChords(entry.title, entry.artist, authorizedLyrics)
        if (directChords != null) {
            return@withContext db.saveOrUpdateFromCatalog(entry, directChords, verified = true)
        }

        val doc = buildString {
            append("{title: ").append(entry.title).append("}\n")
            append("{artist: ").append(entry.artist).append("}\n")
            append("{key: C}\n{tempo: 100}\n\n")
            if (authorizedLyrics.isNotEmpty()) append(authorizedLyrics)
            else append("[Verse 1]\nLyrics not returned by lyrics API.\nTap 'Add Chords' or 'Edit' to attach chords offline.")
        }
        db.saveOrUpdateFromCatalog(entry, doc, verified = false)
    }
}

// ============================================================================
// 6. GUITAR AUDIO ENGINE (YIN Mic Tuner + Karplus-Strong Synth + Metronome)
// ============================================================================
enum class StrumMode { DOWN, UP, ARPEGGIO }

class GuitarAudioEngine {
    private val sampleRate = 44100
    private val tunerRunning = AtomicBoolean(false)
    private var tunerJob: Job? = null
    private val playbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun startTuner(
        tuning: TuningPreset, chromaticMode: Boolean, a4Hz: Double,
        onReading: (PitchReading) -> Unit, onError: (String) -> Unit
    ) {
        if (tunerRunning.getAndSet(true)) return
        tunerJob = playbackScope.launch {
            val frameSize = 4096
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) {
                tunerRunning.set(false)
                withContext(Dispatchers.Main) { onError("Microphone hardware unavailable.") }
                return@launch
            }
            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf * 2, frameSize * 2))
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    withContext(Dispatchers.Main) { onError("Could not initialize AudioRecord.") }
                    return@launch
                }
                recorder.startRecording()
                val buffer = ShortArray(frameSize)
                var smoothedHz = 0.0
                while (tunerRunning.get() && isActive) {
                    val read = recorder.read(buffer, 0, frameSize)
                    if (read >= 1024) {
                        val slice = if (read == frameSize) buffer else buffer.copyOf(read)
                        val res = NativeAudioBridge.detectPitchSafe(slice, sampleRate)
                        val freq = res[0]; val conf = res[1]
                        if (freq > 55.0 && conf > 0.65) {
                            smoothedHz = if (smoothedHz == 0.0 || abs(freq - smoothedHz) > smoothedHz * 0.08) freq else smoothedHz * 0.65 + freq * 0.35
                            val reading = computePitchReading(smoothedHz, conf, tuning, chromaticMode, a4Hz)
                            withContext(Dispatchers.Main) { onReading(reading) }
                        } else if (freq == 0.0) {
                            smoothedHz = 0.0
                            withContext(Dispatchers.Main) { onReading(PitchReading()) }
                        }
                    }
                }
            } catch (se: SecurityException) {
                withContext(Dispatchers.Main) { onError("Microphone permission denied.") }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) { onError(t.message ?: "Tuner audio error.") }
            } finally {
                tunerRunning.set(false)
                try { recorder?.stop() } catch (_: Throwable) {}
                try { recorder?.release() } catch (_: Throwable) {}
            }
        }
    }

    fun stopTuner() { tunerRunning.set(false); tunerJob?.cancel(); tunerJob = null }

    private fun computePitchReading(freqHz: Double, conf: Double, tuning: TuningPreset, chromaticMode: Boolean, a4Hz: Double): PitchReading {
        val noteNames = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
        val midiExact = 69.0 + 12.0 * log2(freqHz / a4Hz)
        val midiNearest = midiExact.roundToInt()
        var bestStr = 0; var bestDiff = Double.MAX_VALUE
        for (i in 0..5) {
            val d = abs(1200.0 * log2(freqHz / tuning.frequencyForString(i, a4Hz)))
            if (d < bestDiff) { bestDiff = d; bestStr = i }
        }
        val targetHz = if (chromaticMode) a4Hz * 2.0.pow((midiNearest - 69) / 12.0) else tuning.frequencyForString(bestStr, a4Hz)
        return PitchReading(
            frequencyHz = freqHz, confidence = conf,
            noteName = noteNames[((midiNearest % 12) + 12) % 12], octave = (midiNearest / 12) - 1,
            cents = (1200.0 * log2(freqHz / targetHz)).coerceIn(-50.0, 50.0),
            matchedStringIndex = bestStr, matchedStringLabel = tuning.noteNames[bestStr]
        )
    }

    fun playStringTone(freqHz: Double, durationMs: Int = 1400, brightness: Double = 0.65) {
        playbackScope.launch { playPcmBlocking(NativeAudioBridge.synthesizePluckSafe(freqHz, durationMs, sampleRate, brightness)) }
    }

    fun playVoicing(voicing: ChordVoicing, tuning: TuningPreset, a4Hz: Double, mode: StrumMode) {
        playbackScope.launch {
            val notes = (0..5).mapNotNull { s ->
                val f = voicing.frets[s]
                if (f >= 0) s to (tuning.frequencyForString(s, a4Hz) * 2.0.pow(f / 12.0)) else null
            }
            if (notes.isEmpty()) return@launch
            val ordered = if (mode == StrumMode.UP) notes.reversed() else notes
            val stepMs = when (mode) { StrumMode.DOWN -> 26; StrumMode.UP -> 20; StrumMode.ARPEGGIO -> 165 }
            val noteDur = if (mode == StrumMode.ARPEGGIO) 1100 else 1600
            val total = ((ordered.size - 1) * stepMs + noteDur) * sampleRate / 1000
            val mix = FloatArray(total)
            val bright = if (mode == StrumMode.UP) 0.78 else 0.62
            ordered.forEachIndexed { idx, (_, hz) ->
                val offset = (idx * stepMs * sampleRate) / 1000
                val pluck = NativeAudioBridge.synthesizePluckSafe(hz, noteDur, sampleRate, bright)
                for (i in pluck.indices) if (offset + i < total) mix[offset + i] += pluck[i] / 32768f * 0.42f
            }
            playPcmBlocking(ShortArray(total) { i -> (tanh(mix[i].toDouble()) * 28000.0).roundToInt().coerceIn(-32767, 32767).toShort() })
        }
    }

    fun playMutedChuck() {
        playbackScope.launch {
            val total = sampleRate / 12
            val pcm = ShortArray(total)
            var seed = 0x55AA1234; var lp = 0.0
            for (i in 0 until total) {
                seed = seed xor (seed shl 13); seed = seed xor (seed ushr 17); seed = seed xor (seed shl 5)
                lp = 0.78 * lp + 0.22 * (((seed and 0xFFFF) / 32767.5) - 1.0)
                pcm[i] = (lp * exp(-i / (sampleRate * 0.018)) * 18000.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
            playPcmBlocking(pcm)
        }
    }

    fun playMetronomeClick(accent: Boolean) {
        playbackScope.launch {
            val total = sampleRate / 35
            val freq = if (accent) 1180.0 else 840.0
            val pcm = ShortArray(total) { i ->
                val t = i.toDouble() / sampleRate
                val sig = sin(2.0 * PI * freq * t) + 0.35 * sin(2.0 * PI * freq * 1.52 * t)
                (sig * exp(-t * 165.0) * 19000.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
            playPcmBlocking(pcm)
        }
    }

    private fun playPcmBlocking(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L) / sampleRate + 30L)
        } catch (_: Throwable) {
        } finally {
            try { track?.stop() } catch (_: Throwable) {}
            try { track?.release() } catch (_: Throwable) {}
        }
    }

    fun shutdown() { stopTuner(); playbackScope.cancel() }
}
// ============================================================================
// 7. CUSTOM INTERACTIVE CANVAS COMPONENTS
// ============================================================================
@Composable
fun FretboardDiagramCanvas(
    voicing: ChordVoicing,
    palette: StudioPalette,
    leftHanded: Boolean,
    tuning: TuningPreset,
    a4Hz: Double,
    audioEngine: GuitarAudioEngine,
    modifier: Modifier = Modifier
) {
    val fretCount = 5
    val startFret = voicing.baseFret

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Canvas(
            modifier = Modifier
                .width(230.dp)
                .height(240.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.bgElevated)
                .pointerInput(voicing, leftHanded) {
                    detectTapGestures { offset ->
                        val padLeft = size.width * 0.16f
                        val padRight = size.width * 0.08f
                        val gridW = size.width - padLeft - padRight
                        val col = ((offset.x - padLeft) / (gridW / 5f)).roundToInt().coerceIn(0, 5)
                        val stringIdx = if (leftHanded) 5 - col else col
                        val fret = voicing.frets[stringIdx]
                        if (fret >= 0) {
                            val hz = tuning.frequencyForString(stringIdx, a4Hz) * 2.0.pow(fret / 12.0)
                            audioEngine.playStringTone(hz, 1400, 0.68)
                        }
                    }
                }
        ) {
            val padLeft = size.width * 0.16f
            val padRight = size.width * 0.08f
            val padTop = size.height * 0.18f
            val padBottom = size.height * 0.08f
            val gridW = size.width - padLeft - padRight
            val gridH = size.height - padTop - padBottom
            val strSpacing = gridW / 5f
            val fretSpacing = gridH / fretCount

            drawRoundRect(
                color = palette.fretboardWood,
                topLeft = Offset(padLeft - 6f, padTop),
                size = Size(gridW + 12f, gridH),
                cornerRadius = CornerRadius(8f, 8f)
            )

            if (startFret == 1) {
                drawLine(Color(0xFFF8FAFC), Offset(padLeft, padTop), Offset(padLeft + gridW, padTop), strokeWidth = 9f, cap = StrokeCap.Round)
            }

            for (f in 0..fretCount) {
                val y = padTop + f * fretSpacing
                drawLine(palette.fretboardWire, Offset(padLeft, y), Offset(padLeft + gridW, y), strokeWidth = if (f == 0 && startFret == 1) 8f else 2.5f)
            }

            for (col in 0..5) {
                val sIdx = if (leftHanded) 5 - col else col
                val x = padLeft + col * strSpacing
                drawLine(Color(0xFFCBD5E1), Offset(x, padTop), Offset(x, padTop + gridH), strokeWidth = 5.2f - sIdx * 0.55f)
            }

            if (voicing.barreFret > 0) {
                val relFret = voicing.barreFret - startFret + 1
                if (relFret in 1..fretCount) {
                    var minCol = 5; var maxCol = 0
                    for (col in 0..5) {
                        val sIdx = if (leftHanded) 5 - col else col
                        if (voicing.frets[sIdx] == voicing.barreFret) {
                            minCol = min(minCol, col); maxCol = max(maxCol, col)
                        }
                    }
                    if (maxCol > minCol) {
                        val y = padTop + (relFret - 0.5f) * fretSpacing
                        drawLine(palette.accentPrimary.copy(alpha = 0.85f), Offset(padLeft + minCol * strSpacing, y), Offset(padLeft + maxCol * strSpacing, y), strokeWidth = 22f, cap = StrokeCap.Round)
                    }
                }
            }

            for (col in 0..5) {
                val sIdx = if (leftHanded) 5 - col else col
                val x = padLeft + col * strSpacing
                val fret = voicing.frets[sIdx]
                if (fret < 0) {
                    val mY = padTop - 22f
                    drawLine(palette.tunerRed, Offset(x - 7f, mY - 7f), Offset(x + 7f, mY + 7f), 3.5f)
                    drawLine(palette.tunerRed, Offset(x + 7f, mY - 7f), Offset(x - 7f, mY + 7f), 3.5f)
                } else if (fret == 0) {
                    drawCircle(palette.accentSecondary, radius = 8f, center = Offset(x, padTop - 22f), style = Stroke(width = 3.5f))
                } else {
                    val rel = fret - startFret + 1
                    if (rel in 1..fretCount) {
                        drawCircle(palette.accentPrimary, radius = 14f, center = Offset(x, padTop + (rel - 0.5f) * fretSpacing))
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.width(210.dp)) {
            for (col in 0..5) {
                val sIdx = if (leftHanded) 5 - col else col
                val fret = voicing.frets[sIdx]
                val fNum = voicing.fingers[sIdx]
                val label = when {
                    fret < 0 -> "X"
                    fret == 0 -> "0"
                    fNum > 0 -> "f$fret($fNum)"
                    else -> "f$fret"
                }
                Text(label, color = if (fret < 0) palette.tunerRed else palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(
            text = if (startFret > 1) "Base Fret: $startFret • Tap strings to pluck" else "Tap any string on diagram to pluck",
            color = if (startFret > 1) palette.accentSecondary else palette.textMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
fun NeckScaleCanvas(
    rootNote: String,
    scaleName: String,
    tuning: TuningPreset,
    a4Hz: Double,
    palette: StudioPalette,
    audioEngine: GuitarAudioEngine
) {
    val rootPc = max(0, ChordEngine.noteToPitchClass(rootNote))
    val fretsToShow = 12
    val scroll = rememberScrollState()

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scroll)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.bgElevated)
                .padding(8.dp)
        ) {
            Box(modifier = Modifier.width(760.dp).height(195.dp)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(rootNote, scaleName, tuning) {
                            detectTapGestures { offset ->
                                val leftPad = 56f
                                val fretW = (size.width - leftPad - 16f) / (fretsToShow + 1)
                                val strH = (size.height - 34f) / 5f
                                val fret = ((offset.x - leftPad) / fretW).toInt().coerceIn(0, fretsToShow)
                                val row = ((offset.y - 16f) / strH).roundToInt().coerceIn(0, 5)
                                val stringIdx = 5 - row
                                val hz = tuning.frequencyForString(stringIdx, a4Hz) * 2.0.pow(fret / 12.0)
                                audioEngine.playStringTone(hz, 1200, 0.72)
                            }
                        }
                ) {
                    val leftPad = 56f; val topPad = 16f
                    val neckW = size.width - leftPad - 16f
                    val neckH = size.height - 34f
                    val fretW = neckW / (fretsToShow + 1)
                    val strH = neckH / 5f

                    drawRoundRect(palette.fretboardWood, Offset(leftPad, topPad), Size(neckW, neckH), CornerRadius(10f, 10f))

                    listOf(3, 5, 7, 9, 12).forEach { f ->
                        val cx = leftPad + (f + 0.5f) * fretW
                        if (f == 12) {
                            drawCircle(Color(0x44FFFFFF), 7f, Offset(cx, topPad + neckH * 0.28f))
                            drawCircle(Color(0x44FFFFFF), 7f, Offset(cx, topPad + neckH * 0.72f))
                        } else {
                            drawCircle(Color(0x44FFFFFF), 7f, Offset(cx, topPad + neckH * 0.5f))
                        }
                    }

                    for (f in 0..fretsToShow + 1) {
                        val x = leftPad + f * fretW
                        drawLine(if (f == 1) Color(0xFFF8FAFC) else palette.fretboardWire, Offset(x, topPad), Offset(x, topPad + neckH), strokeWidth = if (f == 1) 7f else 2.5f)
                    }

                    for (row in 0..5) {
                        val sIdx = 5 - row
                        val y = topPad + row * strH
                        drawLine(Color(0xFFCBD5E1), Offset(leftPad, y), Offset(leftPad + neckW, y), strokeWidth = 2f + row * 0.5f)
                        val openMidi = tuning.midiNotes[sIdx]
                        for (f in 0..fretsToShow) {
                            val pc = (openMidi + f) % 12
                            if (ScaleTheoryEngine.isPitchInScale(pc, rootPc, scaleName)) {
                                val isRoot = pc == rootPc
                                drawCircle(if (isRoot) palette.accentPrimary else palette.accentSecondary, if (isRoot) 13f else 10.5f, Offset(leftPad + (f + 0.5f) * fretW, y))
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxHeight().padding(top = 6.dp, bottom = 14.dp, start = 4.dp)) {
                    for (row in 0..5) Text(tuning.noteNames[5 - row], color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Row(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (f in 0..fretsToShow) Text("$f", color = palette.textMuted, fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Scroll horizontally • Tap any fret to play note (Amber = Root, Blue = Scale)", color = palette.textMuted, fontSize = 11.sp)
    }
}

@Composable
fun TunerGaugeCanvas(reading: PitchReading, palette: StudioPalette, modifier: Modifier = Modifier) {
    val hasSignal = reading.frequencyHz > 0.0
    val inTune = hasSignal && abs(reading.cents) <= 5.0
    val close = hasSignal && abs(reading.cents) <= 15.0
    val statusColor = when {
        !hasSignal -> palette.textMuted
        inTune -> palette.tunerGreen
        close -> palette.tunerWarn
        else -> palette.tunerRed
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.bgCard)
            .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("♭ FLAT", color = if (hasSignal && reading.cents < -5.0) palette.tunerWarn else palette.textMuted.copy(alpha = 0.4f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(if (inTune) "● IN TUNE" else if (hasSignal) "TUNING…" else "LISTENING", color = statusColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("SHARP ♯", color = if (hasSignal && reading.cents > 5.0) palette.tunerWarn else palette.textMuted.copy(alpha = 0.4f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))

        Canvas(modifier = Modifier.fillMaxWidth().height(135.dp)) {
            val cx = size.width / 2f
            val cy = size.height * 0.90f
            val r = min(size.width * 0.42f, size.height * 0.78f)
            drawArc(palette.bgElevated, 195f, 150f, false, Offset(cx - r, cy - r), Size(r * 2, r * 2), style = Stroke(18f, cap = StrokeCap.Round))
            drawArc(palette.tunerGreen.copy(alpha = 0.85f), 262.5f, 15f, false, Offset(cx - r, cy - r), Size(r * 2, r * 2), style = Stroke(18f, cap = StrokeCap.Round))

            for (c in -50..50 step 10) {
                val rad = Math.toRadians(270.0 + (c / 50.0) * 70.0)
                drawLine(
                    if (c == 0) palette.tunerGreen else palette.textMuted,
                    Offset((cx + (r - 20f) * cos(rad)).toFloat(), (cy + (r - 20f) * sin(rad)).toFloat()),
                    Offset((cx + (r + 14f) * cos(rad)).toFloat(), (cy + (r + 14f) * sin(rad)).toFloat()),
                    if (c == 0) 5f else 2.5f
                )
            }

            val centsClamped = if (hasSignal) reading.cents.coerceIn(-50.0, 50.0) else 0.0
            val needleRad = Math.toRadians(270.0 + (centsClamped / 50.0) * 70.0)
            drawLine(statusColor, Offset(cx, cy), Offset((cx + (r - 12f) * cos(needleRad)).toFloat(), (cy + (r - 12f) * sin(needleRad)).toFloat()), 6f, StrokeCap.Round)
            drawCircle(statusColor, 11f, Offset(cx, cy))
        }

        Text(if (hasSignal) "${reading.noteName}${reading.octave}" else "--", color = statusColor, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            text = if (hasSignal) String.format(Locale.US, "%.1f Hz  •  %+.1f cents  •  String: %s", reading.frequencyHz, reading.cents, reading.matchedStringLabel)
            else "Pluck a guitar string near your microphone",
            color = palette.textSecondary,
            fontSize = 13.sp
        )
    }
}

@Composable
fun ChordSheetLineView(
    line: ChordProParser.ParsedLine,
    palette: StudioPalette,
    fontScale: Float,
    taggingMode: Boolean = false,
    onChordClick: (String) -> Unit,
    onLyricCharTap: ((Int, Int) -> Unit)? = null
) {
    when (line.type) {
        ChordProParser.LineType.EMPTY -> Spacer(Modifier.height(10.dp))
        ChordProParser.LineType.SECTION -> {
            Surface(color = palette.accentSoft, shape = RoundedCornerShape(8.dp), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) {
                Text(line.text, color = palette.accentPrimary, fontSize = (13 * fontScale).sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
        ChordProParser.LineType.LYRIC_WITH_CHORDS -> {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                if (line.chords.isNotEmpty()) {
                    val annotated = buildAnnotatedString {
                        var cursor = 0
                        for (placement in line.chords) {
                            val targetCol = max(cursor, placement.charIndex)
                            while (cursor < targetCol) { append(' '); cursor++ }
                            val label = if (placement.valid && placement.verified) placement.chord else "${placement.chord}?"
                            pushStringAnnotation("CHORD", placement.chord)
                            withStyle(SpanStyle(color = if (placement.valid && placement.verified) palette.chordHighlight else palette.chordUnknown, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)) {
                                append(label)
                            }
                            pop()
                            cursor += label.length
                            append(' '); cursor++
                        }
                    }
                    @Suppress("DEPRECATION")
                    androidx.compose.foundation.text.ClickableText(
                        text = annotated,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = (14 * fontScale).sp),
                        onClick = { offset ->
                            annotated.getStringAnnotations("CHORD", offset, offset).firstOrNull()?.let { onChordClick(it.item) }
                        }
                    )
                }
                if (line.text.isNotEmpty()) {
                    var textLayout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                    Text(
                        text = line.text,
                        color = if (taggingMode) palette.accentSecondary else palette.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = (14 * fontScale).sp,
                        lineHeight = (20 * fontScale).sp,
                        onTextLayout = { textLayout = it },
                        modifier = if (taggingMode && onLyricCharTap != null && line.rawLineIndex >= 0) {
                            Modifier
                                .fillMaxWidth()
                                .background(palette.accentSecondary.copy(alpha = 0.06f), RoundedCornerShape(4.dp))
                                .pointerInput(line.rawLineIndex, line.text) {
                                    detectTapGestures { offset ->
                                        val charIdx = textLayout?.getOffsetForPosition(offset) ?: 0
                                        onLyricCharTap(line.rawLineIndex, charIdx)
                                    }
                                }
                        } else Modifier
                    )
                }
            }
        }
    }
}

// ============================================================================
// 8. SHARED UI COMPONENTS & CHORD INSPECTOR DIALOG
// ============================================================================
@Composable
fun StudioBadge(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
fun SongListItemCard(
    song: Song,
    palette: StudioPalette,
    onOpen: () -> Unit,
    onToggleFav: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.bgCard),
        border = BorderStroke(1.dp, palette.divider),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().clickable { onOpen() }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(song.title, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist + (if (song.album.isNotBlank()) " • ${song.album}" else ""), color = palette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    StudioBadge("Key: ${song.musicalKey}", palette.bgElevated, palette.textPrimary)
                    if (song.capo > 0) StudioBadge("Capo ${song.capo}", palette.accentSoft, palette.accentPrimary)
                    StudioBadge(
                        text = if (song.verifiedArrangement) "Verified Chords" else "Lyrics Only",
                        bg = if (song.verifiedArrangement) palette.tunerGreen.copy(alpha = 0.15f) else palette.tunerWarn.copy(alpha = 0.15f),
                        fg = if (song.verifiedArrangement) palette.tunerGreen else palette.tunerWarn
                    )
                    StudioBadge("Offline", palette.accentSecondary.copy(alpha = 0.15f), palette.accentSecondary)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onToggleFav, contentPadding = PaddingValues(4.dp)) {
                    Text(if (song.favorite) "★" else "☆", color = if (song.favorite) palette.accentPrimary else palette.textMuted, fontSize = 22.sp)
                }
                if (onAddToPlaylist != null || onDelete != null) {
                    Row {
                        if (onAddToPlaylist != null) TextButton(onClick = onAddToPlaylist, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("+List", color = palette.accentSecondary, fontSize = 11.sp) }
                        if (onDelete != null) TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Del", color = palette.tunerRed, fontSize = 11.sp) }
                    }
                }
            }
        }
    }
}

@Composable
fun ChordInspectorDialog(
    chordName: String,
    palette: StudioPalette,
    tuning: TuningPreset,
    initialLeftHanded: Boolean,
    a4Hz: Double,
    audioEngine: GuitarAudioEngine,
    onDismiss: () -> Unit
) {
    val voicings = remember(chordName) { ChordDictionary.getVoicings(chordName) }
    var voicingIdx by remember(chordName) { mutableIntStateOf(0) }
    var leftHanded by remember { mutableStateOf(initialLeftHanded) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = palette.bgCard, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, palette.divider), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(chordName, color = palette.chordHighlight, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    StudioBadge(
                        text = if (voicings.isNotEmpty()) "Verified Voicing" else "Unrecognized Chord",
                        bg = if (voicings.isNotEmpty()) palette.tunerGreen.copy(alpha = 0.16f) else palette.tunerRed.copy(alpha = 0.16f),
                        fg = if (voicings.isNotEmpty()) palette.tunerGreen else palette.tunerRed
                    )
                }
                Spacer(Modifier.height(10.dp))

                if (voicings.isEmpty()) {
                    Text("No verified guitar voicing exists in the chord dictionary for \"$chordName\".", color = palette.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
                } else {
                    val active = voicings[voicingIdx.coerceIn(0, voicings.lastIndex)]
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { voicingIdx = (voicingIdx - 1 + voicings.size) % voicings.size }, enabled = voicings.size > 1, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("<", color = palette.textPrimary) }
                        Text("${active.voicingLabel} (${voicingIdx + 1}/${voicings.size})", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        OutlinedButton(onClick = { voicingIdx = (voicingIdx + 1) % voicings.size }, enabled = voicings.size > 1, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(">", color = palette.textPrimary) }
                    }
                    Spacer(Modifier.height(10.dp))
                    FretboardDiagramCanvas(active, palette, leftHanded, tuning, a4Hz, audioEngine)
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { audioEngine.playVoicing(active, tuning, a4Hz, StrumMode.DOWN) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) { Text("Down", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        Button(onClick = { audioEngine.playVoicing(active, tuning, a4Hz, StrumMode.UP) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentSecondary, contentColor = palette.onAccent), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) { Text("Up", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        OutlinedButton(onClick = { audioEngine.playVoicing(active, tuning, a4Hz, StrumMode.ARPEGGIO) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) { Text("Arpeggio", color = palette.textPrimary, fontSize = 12.sp) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Left-Handed Diagram", color = palette.textSecondary, fontSize = 13.sp)
                        Switch(checked = leftHanded, onCheckedChange = { leftHanded = it })
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Close", color = palette.accentPrimary, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

// ============================================================================
// 9. HOME DASHBOARD SCREEN
// ============================================================================
@Composable
fun HomeDashboardScreen(
    palette: StudioPalette,
    songs: List<Song>,
    liveCatalogCount: Long,
    onOpenSong: (Song) -> Unit,
    onToggleFav: (Song) -> Unit,
    onNavigateTab: (Int, Int) -> Unit,
    onNewSong: () -> Unit
) {
    val favs = remember(songs) { songs.filter { it.favorite } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.bgPrimary).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 24.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("FretCraft Studio", color = palette.accentPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Guitar Songbook, Chord Engine & Tuner Studio", color = palette.textSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        StudioBadge("${songs.size} Offline Songs", palette.accentSecondary.copy(alpha = 0.15f), palette.accentSecondary)
                        StudioBadge(if (liveCatalogCount > 0L) String.format(Locale.US, "%,d+ Online Catalog", liveCatalogCount) else "Online Catalog Ready", palette.accentSoft, palette.accentPrimary)
                        StudioBadge(if (NativeAudioBridge.isNativeActive()) "C++17 DSP Active" else "Audio Engine Ready", palette.tunerGreen.copy(alpha = 0.15f), palette.tunerGreen)
                    }
                }
            }
        }

        item {
            Text("Quick Studio Launch", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onNavigateTab(3, 0) }, colors = ButtonDefaults.buttonColors(containerColor = palette.bgCard, contentColor = palette.textPrimary), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) { Text("Tuner", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                Button(onClick = { onNavigateTab(3, 1) }, colors = ButtonDefaults.buttonColors(containerColor = palette.bgCard, contentColor = palette.textPrimary), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) { Text("Chords", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                Button(onClick = { onNavigateTab(1, 0) }, colors = ButtonDefaults.buttonColors(containerColor = palette.bgCard, contentColor = palette.textPrimary), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) { Text("Catalog", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                Button(onClick = onNewSong, colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) { Text("+ Song", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        }

        if (favs.isNotEmpty()) {
            item {
                Text("Favorites", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(favs, key = { it.id }) { s ->
                        Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.accentPrimary.copy(alpha = 0.4f)), shape = RoundedCornerShape(14.dp), modifier = Modifier.width(190.dp).clickable { onOpenSong(s) }) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(s.title, color = palette.textPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.artist, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(6.dp))
                                StudioBadge("Key ${s.musicalKey} • ${s.bpm} BPM", palette.accentSoft, palette.accentPrimary)
                            }
                        }
                    }
                }
            }
        }

        item { Text("Recent & Offline Songbook", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        items(songs.take(15), key = { it.id }) { s ->
            SongListItemCard(s, palette, onOpen = { onOpenSong(s) }, onToggleFav = { onToggleFav(s) })
        }
    }
}

// ============================================================================
// 10. 1M+ CATALOG SEARCH SCREEN
// ============================================================================
@Composable
fun SearchCatalogScreen(
    palette: StudioPalette,
    db: SongbookDatabase,
    liveCatalogCount: Long,
    onSongSavedAndOpened: (Song) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf("All") }
    var isLoading by remember { mutableStateOf(false) }
    var summaryText by remember {
        mutableStateOf(
            if (liveCatalogCount > 0L) String.format(Locale.US, "Connected to MusicBrainz (%,d+ recordings) & Offline Library", liveCatalogCount)
            else "Search MusicBrainz, iTunes & Offline Verified Library"
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<CatalogEntry>>(emptyList()) }
    var savingId by remember { mutableStateOf<String?>(null) }
    val modes = listOf("All", "Title", "Artist", "Album", "Genre", "Chords")

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        isLoading = true; errorMsg = null
        scope.launch {
            val resp = CatalogClient.searchCatalog(q, searchMode, db)
            results = resp.entries; summaryText = resp.sourceSummary; errorMsg = resp.errorMessage
            isLoading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bgPrimary).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Text("Search Music Catalog", color = palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text(summaryText, color = palette.textSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Song, artist, album, genre, or chords…", fontSize = 13.sp) },
                singleLine = true, modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.divider, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
            )
            Button(
                onClick = { runSearch() },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)
            ) { Text("Go", fontWeight = FontWeight.Bold) }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            modes.forEach { m ->
                FilterChip(selected = searchMode == m, onClick = { searchMode = m; if (query.isNotBlank()) runSearch() }, label = { Text(m, fontSize = 12.sp) })
            }
        }

        if (isLoading) { Spacer(Modifier.height(12.dp)); LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.accentPrimary) }
        if (errorMsg != null) { Spacer(Modifier.height(6.dp)); Text("Network note: $errorMsg", color = palette.tunerWarn, fontSize = 12.sp) }

        Spacer(Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(results, key = { "${it.sourceId}_${it.title}_${it.artist}" }) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = palette.bgCard),
                    border = BorderStroke(1.dp, palette.divider),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (savingId != null) return@clickable
                        savingId = entry.sourceId
                        scope.launch {
                            val saved = CatalogClient.fetchAndSaveSongOffline(entry, db)
                            savingId = null
                            onSongSavedAndOpened(saved)
                        }
                    }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(buildString {
                                    append(entry.artist)
                                    if (entry.album.isNotBlank()) append(" • ").append(entry.album)
                                    if (entry.durationLabel.isNotBlank()) append(" • ").append(entry.durationLabel)
                                }, color = palette.textSecondary, fontSize = 13.sp)
                            }
                            if (savingId == entry.sourceId) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = palette.accentPrimary)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioBadge(entry.sourceProvider, palette.bgElevated, palette.textSecondary)
                            if (entry.genre.isNotBlank()) StudioBadge(entry.genre, palette.accentSoft, palette.accentPrimary)
                            if (entry.savedOffline) StudioBadge("Saved Offline", palette.accentSecondary.copy(alpha = 0.16f), palette.accentSecondary)
                            if (entry.verifiedArrangement) StudioBadge("Verified Chords", palette.tunerGreen.copy(alpha = 0.16f), palette.tunerGreen)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 11. MY SONGS, FAVORITES, PLAYLISTS & AUTO-CONVERTING IMPORT SCREEN
// ============================================================================
@Composable
fun LibraryScreen(
    palette: StudioPalette,
    db: SongbookDatabase,
    songs: List<Song>,
    playlists: List<Playlist>,
    onRefresh: () -> Unit,
    onOpenSong: (Song) -> Unit,
    onNewSong: () -> Unit
) {
    val context = LocalContext.current
    var subTab by remember { mutableIntStateOf(0) }
    var filterQuery by remember { mutableStateOf("") }
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var playlistPickerSong by remember { mutableStateOf<Song?>(null) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val importChordProLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                if (text.isNotBlank()) {
                    val imported = db.importChordProText(text, uri.lastPathSegment ?: "Imported Song")
                    onRefresh()
                    Toast.makeText(context, "Imported & auto-converted \"${imported.title}\"", Toast.LENGTH_SHORT).show()
                    onOpenSong(imported)
                }
            } catch (t: Throwable) {
                Toast.makeText(context, "Import failed: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val displayedSongs = remember(songs, subTab, filterQuery, selectedPlaylist) {
        val base = when {
            subTab == 1 -> songs.filter { it.favorite }
            subTab == 2 && selectedPlaylist != null -> db.getSongsInPlaylist(selectedPlaylist!!.id)
            else -> songs
        }
        val q = filterQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) base else base.filter {
            it.title.lowercase(Locale.US).contains(q) || it.artist.lowercase(Locale.US).contains(q) || it.chordProContent.lowercase(Locale.US).contains(q)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bgPrimary).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("My Offline Library", color = palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { importChordProLauncher.launch(arrayOf("text/*", "*/*")) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    Text("Import", color = palette.accentSecondary, fontSize = 12.sp)
                }
                Button(onClick = onNewSong, colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("+ New", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All (${songs.size})", "Favorites (${songs.count { it.favorite }})", "Playlists (${playlists.size})").forEachIndexed { idx, label ->
                FilterChip(selected = subTab == idx, onClick = { subTab = idx; if (idx != 2) selectedPlaylist = null }, label = { Text(label, fontSize = 12.sp) })
            }
        }

        if (subTab == 2 && selectedPlaylist == null) {
            Spacer(Modifier.height(8.dp))
            Button(onClick = { showNewPlaylistDialog = true }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentSecondary, contentColor = palette.onAccent), modifier = Modifier.fillMaxWidth()) {
                Text("+ Create Playlist", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(playlists, key = { it.id }) { pl ->
                    Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable { selectedPlaylist = pl }) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.name, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("${pl.songCount} songs", color = palette.textSecondary, fontSize = 12.sp)
                            }
                            TextButton(onClick = { db.deletePlaylist(pl.id); onRefresh() }) { Text("Delete", color = palette.tunerRed, fontSize = 12.sp) }
                        }
                    }
                }
            }
        } else {
            if (subTab == 2 && selectedPlaylist != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    TextButton(onClick = { selectedPlaylist = null }) { Text("< Back", color = palette.accentPrimary) }
                    Text(selectedPlaylist!!.name, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                }
            }
            OutlinedTextField(
                value = filterQuery, onValueChange = { filterQuery = it },
                placeholder = { Text("Filter offline songs or chords…", fontSize = 13.sp) },
                singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.divider, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(displayedSongs, key = { it.id }) { s ->
                    SongListItemCard(
                        song = s, palette = palette, onOpen = { onOpenSong(s) },
                        onToggleFav = { db.toggleFavorite(s.id); onRefresh() },
                        onAddToPlaylist = { playlistPickerSong = s },
                        onDelete = { db.deleteSong(s.id); onRefresh() }
                    )
                }
            }
        }
    }

    if (showNewPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            title = { Text("New Playlist") },
            text = { OutlinedTextField(value = newPlaylistName, onValueChange = { newPlaylistName = it }, label = { Text("Playlist Name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (newPlaylistName.isNotBlank()) { db.createPlaylist(newPlaylistName); newPlaylistName = ""; showNewPlaylistDialog = false; onRefresh() }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewPlaylistDialog = false }) { Text("Cancel") } }
        )
    }

    if (playlistPickerSong != null) {
        AlertDialog(
            onDismissRequest = { playlistPickerSong = null },
            title = { Text("Add \"${playlistPickerSong!!.title}\" to Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (playlists.isEmpty()) Text("No playlists yet. Create one in Playlists first.")
                    else playlists.forEach { pl ->
                        OutlinedButton(onClick = {
                            db.addSongToPlaylist(pl.id, playlistPickerSong!!.id)
                            playlistPickerSong = null; onRefresh()
                            Toast.makeText(context, "Added to ${pl.name}", Toast.LENGTH_SHORT).show()
                        }, modifier = Modifier.fillMaxWidth()) { Text(pl.name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { playlistPickerSong = null }) { Text("Done") } }
        )
    }
}

// ============================================================================
// 12. GUITAR STUDIO SCREEN (Tuner, Chord Studio, Strum+Metronome, Scales, Trainer)
// ============================================================================
@Composable
fun StudioScreen(
    palette: StudioPalette,
    settings: AppSettings,
    initialSubTab: Int,
    audioEngine: GuitarAudioEngine,
    onUpdateSettings: (AppSettings) -> Unit
) {
    val context = LocalContext.current
    var subTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }
    val allTunings = remember(settings.customTuningNotes, settings.customTuningMidi) {
        val notes = settings.customTuningNotes.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val midi = settings.customTuningMidi.split(",").mapNotNull { it.trim().toIntOrNull() }
        val custom = if (notes.size == 6 && midi.size == 6) TuningPreset("custom", "Custom (${notes.joinToString(" ")})", notes, midi)
        else TuningPreset("custom", "Custom (E A D G B E)", listOf("E2", "A2", "D3", "G3", "B3", "E4"), listOf(40, 45, 50, 55, 59, 64))
        TuningPreset.defaults() + custom
    }
    var selectedTuningIdx by remember { mutableIntStateOf(0) }
    val activeTuning = allTunings[selectedTuningIdx.coerceIn(0, allTunings.lastIndex)]

    var tunerActive by remember { mutableStateOf(false) }
    var chromaticMode by remember { mutableStateOf(false) }
    var pitchReading by remember { mutableStateOf(PitchReading()) }
    var showCustomTuningDialog by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            tunerActive = true
            audioEngine.startTuner(activeTuning, chromaticMode, settings.a4CalibrationHz, { pitchReading = it }, { msg ->
                tunerActive = false; Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            })
        } else Toast.makeText(context, "Microphone permission is needed for live tuning.", Toast.LENGTH_LONG).show()
    }

    DisposableEffect(Unit) { onDispose { audioEngine.stopTuner() } }

    var chordRoot by remember { mutableStateOf("C") }
    var chordQuality by remember { mutableStateOf("") }
    var customChordText by remember { mutableStateOf("C") }
    var chordVoicingIdx by remember { mutableIntStateOf(0) }

    var strumIdx by remember { mutableIntStateOf(0) }
    var strumChord by remember { mutableStateOf("G") }
    var bpm by remember { mutableIntStateOf(96) }
    var strumPlaying by remember { mutableStateOf(false) }
    var metronomePlaying by remember { mutableStateOf(false) }
    var activeBeatStep by remember { mutableIntStateOf(-1) }
    var activeMetroBeat by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    var scaleRoot by remember { mutableStateOf("A") }
    var scaleName by remember { mutableStateOf("Minor Pentatonic") }

    var progRoot by remember { mutableStateOf("G") }
    var progName by remember { mutableStateOf(ScaleTheoryEngine.progressions.first()) }
    var progPlaying by remember { mutableStateOf(false) }
    var activeProgIdx by remember { mutableIntStateOf(-1) }

    LaunchedEffect(strumPlaying, strumIdx, strumChord, bpm) {
        if (!strumPlaying) { activeBeatStep = -1; return@LaunchedEffect }
        val pat = ScaleTheoryEngine.strumPresets[strumIdx]
        val v = ChordDictionary.getVoicings(strumChord).firstOrNull()
        while (strumPlaying) {
            for (stepIdx in pat.steps.indices) {
                if (!strumPlaying) break
                activeBeatStep = stepIdx
                if (v != null) {
                    when (pat.steps[stepIdx]) {
                        "D" -> audioEngine.playVoicing(v, activeTuning, settings.a4CalibrationHz, StrumMode.DOWN)
                        "U" -> audioEngine.playVoicing(v, activeTuning, settings.a4CalibrationHz, StrumMode.UP)
                        "X" -> audioEngine.playMutedChuck()
                    }
                }
                delay(30000L / bpm.coerceIn(40, 220))
            }
        }
    }

    LaunchedEffect(metronomePlaying, bpm) {
        if (!metronomePlaying) { activeMetroBeat = 0; return@LaunchedEffect }
        var beat = 0
        while (metronomePlaying) {
            activeMetroBeat = (beat % 4) + 1
            audioEngine.playMetronomeClick(beat % 4 == 0)
            beat++
            delay(60000L / bpm.coerceIn(40, 220))
        }
    }

    LaunchedEffect(progPlaying, progRoot, progName, bpm) {
        if (!progPlaying) { activeProgIdx = -1; return@LaunchedEffect }
        val chords = ScaleTheoryEngine.buildProgressionChords(progRoot, progName)
        while (progPlaying) {
            for (i in chords.indices) {
                if (!progPlaying) break
                activeProgIdx = i
                ChordDictionary.getVoicings(chords[i]).firstOrNull()?.let { audioEngine.playVoicing(it, activeTuning, settings.a4CalibrationHz, StrumMode.DOWN) }
                delay((60000L / bpm.coerceIn(40, 220)) * 2L)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bgPrimary).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Text("Guitar Studio", color = palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            listOf("Tuner", "Chords", "Strum & Metro", "Scales", "Trainer").forEachIndexed { idx, label ->
                FilterChip(selected = subTab == idx, onClick = { subTab = idx }, label = { Text(label, fontSize = 12.sp) })
            }
        }
        Spacer(Modifier.height(10.dp))

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
            when (subTab) {
                0 -> {
                    TunerGaugeCanvas(pitchReading, palette)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (tunerActive) { audioEngine.stopTuner(); tunerActive = false; pitchReading = PitchReading() }
                            else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                tunerActive = true
                                audioEngine.startTuner(activeTuning, chromaticMode, settings.a4CalibrationHz, { pitchReading = it }, { tunerActive = false; Toast.makeText(context, it, Toast.LENGTH_LONG).show() })
                            } else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (tunerActive) palette.tunerRed else palette.accentPrimary, contentColor = if (tunerActive) Color.White else palette.onAccent),
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) { Text(if (tunerActive) "Stop Microphone Tuner" else "Start Real-Time Mic Tuner", fontWeight = FontWeight.Bold) }

                    Spacer(Modifier.height(10.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(14.dp)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Chromatic Mode (All 12 Notes)", color = palette.textPrimary, fontSize = 14.sp)
                                Switch(checked = chromaticMode, onCheckedChange = {
                                    chromaticMode = it
                                    if (tunerActive) { audioEngine.stopTuner(); audioEngine.startTuner(activeTuning, it, settings.a4CalibrationHz, { r -> pitchReading = r }, {}) }
                                })
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Tuning Preset", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                TextButton(onClick = { showCustomTuningDialog = true }) { Text("Edit Custom", color = palette.accentSecondary, fontSize = 12.sp) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                allTunings.forEachIndexed { idx, preset ->
                                    FilterChip(selected = selectedTuningIdx == idx, onClick = {
                                        selectedTuningIdx = idx
                                        if (tunerActive) { audioEngine.stopTuner(); audioEngine.startTuner(preset, chromaticMode, settings.a4CalibrationHz, { r -> pitchReading = r }, {}) }
                                    }, label = { Text(preset.name.substringBefore(" ("), fontSize = 12.sp) })
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("Reference String Tones (Tap to pluck)", color = palette.textSecondary, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (s in 0..5) {
                                    val match = pitchReading.frequencyHz > 0.0 && pitchReading.matchedStringIndex == s
                                    OutlinedButton(
                                        onClick = { audioEngine.playStringTone(activeTuning.frequencyForString(s, settings.a4CalibrationHz), 1800, 0.62) },
                                        border = BorderStroke(1.5.dp, if (match) palette.tunerGreen else palette.divider),
                                        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 2.dp), modifier = Modifier.weight(1f)
                                    ) { Text(activeTuning.noteNames[s], color = if (match) palette.tunerGreen else palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(value = customChordText, onValueChange = { customChordText = it }, label = { Text("Chord (D/F#, Cadd9, Fm7)") }, singleLine = true, modifier = Modifier.weight(1f))
                                Button(onClick = { chordVoicingIdx = 0 }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent)) { Text("Load") }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                ChordDictionary.roots.forEach { r -> FilterChip(selected = chordRoot == r, onClick = { chordRoot = r; customChordText = r + chordQuality; chordVoicingIdx = 0 }, label = { Text(r, fontSize = 12.sp) }) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                ChordDictionary.qualities.forEach { q -> FilterChip(selected = chordQuality == q, onClick = { chordQuality = q; customChordText = chordRoot + q; chordVoicingIdx = 0 }, label = { Text(if (q.isEmpty()) "Maj" else q, fontSize = 12.sp) }) }
                            }
                            val voicings = remember(customChordText) { ChordDictionary.getVoicings(customChordText) }
                            Spacer(Modifier.height(10.dp))
                            if (voicings.isEmpty()) {
                                Text("No verified voicing found for \"$customChordText\".", color = palette.tunerWarn, fontSize = 13.sp, textAlign = TextAlign.Center)
                            } else {
                                val v = voicings[chordVoicingIdx.coerceIn(0, voicings.lastIndex)]
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(onClick = { chordVoicingIdx = (chordVoicingIdx - 1 + voicings.size) % voicings.size }) { Text("<") }
                                    Text("${v.chordName} • ${v.voicingLabel}", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    OutlinedButton(onClick = { chordVoicingIdx = (chordVoicingIdx + 1) % voicings.size }) { Text(">") }
                                }
                                Spacer(Modifier.height(10.dp))
                                FretboardDiagramCanvas(v, palette, settings.leftHandedMode, activeTuning, settings.a4CalibrationHz, audioEngine)
                                Spacer(Modifier.height(12.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { audioEngine.playVoicing(v, activeTuning, settings.a4CalibrationHz, StrumMode.DOWN) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent), modifier = Modifier.weight(1f)) { Text("Downstroke", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                    Button(onClick = { audioEngine.playVoicing(v, activeTuning, settings.a4CalibrationHz, StrumMode.UP) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentSecondary, contentColor = palette.onAccent), modifier = Modifier.weight(1f)) { Text("Upstroke", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                    OutlinedButton(onClick = { audioEngine.playVoicing(v, activeTuning, settings.a4CalibrationHz, StrumMode.ARPEGGIO) }, modifier = Modifier.weight(1f)) { Text("Arpeggio", fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Tempo: $bpm BPM", color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            Slider(value = bpm.toFloat(), onValueChange = { bpm = it.roundToInt() }, valueRange = 40f..220f)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    val now = System.currentTimeMillis()
                                    if (lastTapMs in (now - 2000)..(now - 180)) bpm = (60000L / (now - lastTapMs)).toInt().coerceIn(40, 220)
                                    lastTapMs = now
                                }, modifier = Modifier.weight(1f)) { Text("Tap Tempo") }
                                Button(onClick = { strumPlaying = false; metronomePlaying = !metronomePlaying }, colors = ButtonDefaults.buttonColors(containerColor = if (metronomePlaying) palette.tunerRed else palette.accentSecondary, contentColor = Color.White), modifier = Modifier.weight(1f)) {
                                    Text(if (metronomePlaying) "Stop Metro" else "Start Metronome")
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                for (b in 1..4) {
                                    val lit = metronomePlaying && activeMetroBeat == b
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp).clip(CircleShape).background(if (lit) (if (b == 1) palette.accentPrimary else palette.tunerGreen) else palette.bgElevated)) {
                                        Text("$b", color = if (lit) palette.onAccent else palette.textSecondary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = palette.divider)
                            Text("Strumming Pattern Studio", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                ScaleTheoryEngine.strumPresets.forEachIndexed { idx, p -> FilterChip(selected = strumIdx == idx, onClick = { strumIdx = idx }, label = { Text(p.name, fontSize = 12.sp) }) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                listOf("G", "C", "D", "Em", "Am", "F").forEach { c -> FilterChip(selected = strumChord == c, onClick = { strumChord = c }, label = { Text("Chord: $c", fontSize = 12.sp) }) }
                            }
                            Spacer(Modifier.height(10.dp))
                            val pat = ScaleTheoryEngine.strumPresets[strumIdx]
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                pat.steps.forEachIndexed { i, step ->
                                    val active = strumPlaying && activeBeatStep == i
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp)).background(if (active) palette.accentPrimary else palette.bgElevated)) {
                                        Text(when (step) { "D" -> "↓"; "U" -> "↑"; "X" -> "✕"; else -> "·" }, color = if (active) palette.onAccent else palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { metronomePlaying = false; strumPlaying = !strumPlaying }, colors = ButtonDefaults.buttonColors(containerColor = if (strumPlaying) palette.tunerRed else palette.accentPrimary, contentColor = if (strumPlaying) Color.White else palette.onAccent), modifier = Modifier.fillMaxWidth()) {
                                Text(if (strumPlaying) "Stop Strum Pattern" else "Play Strumming Pattern ($strumChord)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                3 -> {
                    Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Guitar Scales & Fretboard Theory", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                ChordDictionary.roots.forEach { r -> FilterChip(selected = scaleRoot == r, onClick = { scaleRoot = r }, label = { Text(r, fontSize = 12.sp) }) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                ScaleTheoryEngine.scales.keys.forEach { name -> FilterChip(selected = scaleName == name, onClick = { scaleName = name }, label = { Text(name, fontSize = 12.sp) }) }
                            }
                            val notes = remember(scaleRoot, scaleName) { ScaleTheoryEngine.getScaleNoteNames(scaleRoot, scaleName) }
                            Spacer(Modifier.height(8.dp))
                            StudioBadge("Scale Notes: ${notes.joinToString(" - ")}", palette.accentSoft, palette.accentPrimary)
                            Spacer(Modifier.height(10.dp))
                            NeckScaleCanvas(scaleRoot, scaleName, activeTuning, settings.a4CalibrationHz, palette, audioEngine)
                        }
                    }
                }

                4 -> {
                    Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Chord Progression Trainer", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                listOf("C", "G", "D", "A", "E", "F", "Am", "Em").forEach { r -> FilterChip(selected = progRoot == r, onClick = { progRoot = r }, label = { Text("Key: $r", fontSize = 12.sp) }) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                ScaleTheoryEngine.progressions.forEach { p -> FilterChip(selected = progName == p, onClick = { progName = p }, label = { Text(p, fontSize = 12.sp) }) }
                            }
                            val chords = remember(progRoot, progName) { ScaleTheoryEngine.buildProgressionChords(progRoot, progName) }
                            Spacer(Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                chords.forEachIndexed { idx, ch ->
                                    val lit = progPlaying && activeProgIdx == idx
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = if (lit) palette.accentPrimary else palette.bgElevated),
                                        modifier = Modifier.weight(1f).clickable {
                                            ChordDictionary.getVoicings(ch).firstOrNull()?.let { audioEngine.playVoicing(it, activeTuning, settings.a4CalibrationHz, StrumMode.DOWN) }
                                        }
                                    ) { Text(ch, color = if (lit) palette.onAccent else palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)) }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("Tempo: $bpm BPM", color = palette.textSecondary, fontSize = 13.sp)
                            Slider(value = bpm.toFloat(), onValueChange = { bpm = it.roundToInt() }, valueRange = 50f..180f)
                            Button(onClick = { progPlaying = !progPlaying }, colors = ButtonDefaults.buttonColors(containerColor = if (progPlaying) palette.tunerRed else palette.accentPrimary, contentColor = if (progPlaying) Color.White else palette.onAccent), modifier = Modifier.fillMaxWidth()) {
                                Text(if (progPlaying) "Stop Progression Loop" else "Play Progression Loop", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomTuningDialog) {
        var notesText by remember { mutableStateOf(settings.customTuningNotes) }
        var midiText by remember { mutableStateOf(settings.customTuningMidi) }
        AlertDialog(
            onDismissRequest = { showCustomTuningDialog = false },
            title = { Text("Custom 6-String Tuning") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = notesText, onValueChange = { notesText = it }, label = { Text("6 Notes (Low->High)") })
                    OutlinedTextField(value = midiText, onValueChange = { midiText = it }, label = { Text("6 MIDI Numbers (e.g. 40,45,50,55,59,64)") })
                }
            },
            confirmButton = {
                TextButton(onClick = { onUpdateSettings(settings.copy(customTuningNotes = notesText, customTuningMidi = midiText)); showCustomTuningDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCustomTuningDialog = false }) { Text("Cancel") } }
        )
    }
}

// ============================================================================
// 13. SETTINGS SCREEN (Theme, Left-Handed, Calibration, Storage Cleaner, Backup)
// ============================================================================
@Composable
fun SettingsScreen(
    palette: StudioPalette,
    settings: AppSettings,
    db: SongbookDatabase,
    songsCount: Int,
    onUpdateSettings: (AppSettings) -> Unit,
    onLibraryRestored: () -> Unit
) {
    val context = LocalContext.current
    var dbSizeBytes by remember { mutableLongStateOf(StorageCleaner.getDatabaseSizeBytes(context)) }

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(db.exportBackupJson().toByteArray(Charsets.UTF_8)) }
                Toast.makeText(context, "Backup exported successfully!", Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                Toast.makeText(context, "Backup failed: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val count = db.importBackupJson(json)
                dbSizeBytes = StorageCleaner.getDatabaseSizeBytes(context)
                onLibraryRestored()
                Toast.makeText(context, "Restored $count songs from backup!", Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                Toast.makeText(context, "Restore failed: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(palette.bgPrimary).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings & Studio Preferences", color = palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)

        Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Dark Studio Theme", color = palette.textPrimary, fontWeight = FontWeight.Bold)
                        Text("Switch between Dark & Light interface", color = palette.textSecondary, fontSize = 12.sp)
                    }
                    Switch(checked = settings.darkTheme, onCheckedChange = { onUpdateSettings(settings.copy(darkTheme = it)) })
                }
                HorizontalDivider(color = palette.divider)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Left-Handed Fretboard Mode", color = palette.textPrimary, fontWeight = FontWeight.Bold)
                        Text("Mirror chord diagrams for left-handed players", color = palette.textSecondary, fontSize = 12.sp)
                    }
                    Switch(checked = settings.leftHandedMode, onCheckedChange = { onUpdateSettings(settings.copy(leftHandedMode = it)) })
                }
                HorizontalDivider(color = palette.divider)
                Text(String.format(Locale.US, "Tuner A4 Calibration: %.1f Hz", settings.a4CalibrationHz), color = palette.textPrimary, fontWeight = FontWeight.Bold)
                Slider(
                    value = settings.a4CalibrationHz.toFloat(),
                    onValueChange = { onUpdateSettings(settings.copy(a4CalibrationHz = (it * 2f).roundToInt() / 2.0)) },
                    valueRange = 432f..446f
                )
                OutlinedButton(onClick = { onUpdateSettings(settings.copy(a4CalibrationHz = 440.0)) }) {
                    Text("Reset to Standard 440.0 Hz", color = palette.accentSecondary)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Storage, Backup & Restore", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    String.format(Locale.US, "%d offline songs • Database size: %.2f MB (Cache auto-cleaned)", songsCount, dbSizeBytes / (1024.0 * 1024.0)),
                    color = palette.textSecondary, fontSize = 13.sp
                )
                OutlinedButton(onClick = {
                    dbSizeBytes = StorageCleaner.trimAppStorage(context)
                    Toast.makeText(context, "Cache & leftover WebView files cleared!", Toast.LENGTH_SHORT).show()
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Clear Cache Now", color = palette.tunerGreen, fontWeight = FontWeight.Bold)
                }
                Button(onClick = { exportBackupLauncher.launch("FretCraft_Backup.json") }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent), modifier = Modifier.fillMaxWidth()) {
                    Text("Export Full Backup (.json)", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "text/*", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Restore Backup (.json)", color = palette.accentSecondary, fontWeight = FontWeight.Bold)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = palette.bgCard), border = BorderStroke(1.dp, palette.divider), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Engine Status", color = palette.textPrimary, fontWeight = FontWeight.Bold)
                Text(
                    text = if (NativeAudioBridge.isNativeActive()) "Native C++17 DSP: YIN Tuner & Karplus-Strong Active" else "Kotlin DSP Fallback Active",
                    color = palette.tunerGreen, fontSize = 13.sp
                )
                Text("Catalog APIs: MusicBrainz + iTunes + LRCLIB + StartJamming (HTTPS)", color = palette.textSecondary, fontSize = 12.sp)
            }
        }
    }
}

// ============================================================================
// 14. SONG READER SCREEN (Live Key + Capo, Direct API Find Chords, 1-Tap Tagger)
// ============================================================================
@Composable
fun SongReaderScreen(
    song: Song,
    palette: StudioPalette,
    settings: AppSettings,
    audioEngine: GuitarAudioEngine,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleFav: () -> Unit,
    onUpdateSongMeta: (Song) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var transpose by remember(song.id) { mutableIntStateOf(0) }
    var capo by remember(song.id) { mutableIntStateOf(song.capo) }
    var fontScale by remember { mutableFloatStateOf(1.0f) }
    var autoScroll by remember { mutableStateOf(false) }
    var scrollSpeed by remember { mutableFloatStateOf(2.0f) }
    var metroActive by remember { mutableStateOf(false) }
    var inspectedChord by remember { mutableStateOf<String?>(null) }

    var lookingUpChords by remember { mutableStateOf(false) }
    var lookupStatus by remember { mutableStateOf<String?>(null) }
    var taggingMode by remember { mutableStateOf(false) }
    var selectedTagChord by remember { mutableStateOf("G") }
    var customTagInput by remember { mutableStateOf("") }

    val scrollState = rememberScrollState()
    val parsed = remember(song.chordProContent, transpose, capo, song.musicalKey) {
        ChordProParser.parse(song.chordProContent, transpose, capo, song.musicalKey)
    }
    val baseKey = parsed.key.ifBlank { song.musicalKey }
    val soundingKey = remember(baseKey, transpose) {
        ChordEngine.transposeChord(baseKey, transpose, ChordEngine.shouldPreferFlats(baseKey))
    }
    val playShapesKey = remember(baseKey, transpose, capo) {
        ChordEngine.applyKeyAndCapo(baseKey, transpose, capo, ChordEngine.shouldPreferFlats(soundingKey))
    }
    val paletteChords = remember(baseKey) { ChordEngine.diatonicChordsForKey(baseKey) }

    val exportChoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(song.chordProContent.toByteArray(Charsets.UTF_8)) }
                Toast.makeText(context, "ChordPro exported!", Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                Toast.makeText(context, "Export failed: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(autoScroll, scrollSpeed) {
        while (autoScroll) {
            delay(35L)
            val next = scrollState.value + scrollSpeed.roundToInt().coerceAtLeast(1)
            if (next <= scrollState.maxValue) scrollState.scrollTo(next) else autoScroll = false
        }
    }

    LaunchedEffect(metroActive, song.bpm) {
        if (!metroActive) return@LaunchedEffect
        var beat = 0
        while (metroActive) {
            audioEngine.playMetronomeClick(beat % 4 == 0)
            beat++
            delay(60000L / song.bpm.coerceIn(40, 240))
        }
    }

    val activeTuning = remember { TuningPreset.defaults().first() }

    Column(modifier = Modifier.fillMaxSize().background(palette.bgPrimary)) {
        Surface(color = palette.bgSurface, border = BorderStroke(1.dp, palette.divider)) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { metroActive = false; autoScroll = false; onBack() }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text("< Back", color = palette.accentPrimary, fontWeight = FontWeight.Bold)
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(song.title, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (capo > 0) "${song.artist} • Key: $soundingKey (Capo $capo → Play $playShapesKey shapes)"
                            else "${song.artist} • Key: $soundingKey",
                            color = palette.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onToggleFav, contentPadding = PaddingValues(4.dp)) {
                        Text(if (song.favorite) "★" else "☆", color = if (song.favorite) palette.accentPrimary else palette.textMuted, fontSize = 20.sp)
                    }
                    TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text("Edit", color = palette.accentSecondary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { transpose = (transpose - 1).coerceAtLeast(-11) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("Key -", fontSize = 11.sp, color = palette.textPrimary) }
                    StudioBadge("Key: $soundingKey (${if (transpose >= 0) "+$transpose" else "$transpose"})", palette.bgElevated, palette.textPrimary)
                    OutlinedButton(onClick = { transpose = (transpose + 1).coerceAtMost(11) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("Key +", fontSize = 11.sp, color = palette.textPrimary) }

                    OutlinedButton(onClick = { capo = (capo - 1).coerceAtLeast(0); onUpdateSongMeta(song.copy(capo = capo)) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("Capo -", fontSize = 11.sp, color = palette.textPrimary) }
                    StudioBadge("Capo: $capo", palette.accentSoft, palette.accentPrimary)
                    OutlinedButton(onClick = { capo = (capo + 1).coerceAtMost(11); onUpdateSongMeta(song.copy(capo = capo)) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("Capo +", fontSize = 11.sp, color = palette.textPrimary) }

                    FilterChip(selected = taggingMode, onClick = { taggingMode = !taggingMode }, label = { Text(if (taggingMode) "Done Chords" else "Add Chords", fontSize = 11.sp) })
                    FilterChip(selected = autoScroll, onClick = { autoScroll = !autoScroll }, label = { Text(if (autoScroll) "Scrolling…" else "Auto-Scroll", fontSize = 11.sp) })
                    FilterChip(selected = metroActive, onClick = { metroActive = !metroActive }, label = { Text("${song.bpm} BPM", fontSize = 11.sp) })

                    OutlinedButton(onClick = { fontScale = (fontScale - 0.1f).coerceAtLeast(0.8f) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("A-", fontSize = 11.sp, color = palette.textPrimary) }
                    OutlinedButton(onClick = { fontScale = (fontScale + 0.1f).coerceAtMost(1.5f) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("A+", fontSize = 11.sp, color = palette.textPrimary) }
                    OutlinedButton(onClick = {
                        val safeName = song.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "song" }
                        exportChoLauncher.launch("$safeName.cho")
                    }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("Export .cho", fontSize = 11.sp, color = palette.accentSecondary) }
                    OutlinedButton(onClick = {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "${song.title} - ${song.artist}")
                            putExtra(Intent.EXTRA_TEXT, song.chordProContent)
                        }
                        context.startActivity(Intent.createChooser(share, "Share ChordPro"))
                    }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("Share", fontSize = 11.sp, color = palette.textPrimary) }
                }

                if (autoScroll) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Scroll Speed", color = palette.textSecondary, fontSize = 11.sp)
                        Slider(value = scrollSpeed, onValueChange = { scrollSpeed = it }, valueRange = 1f..6f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                    }
                }
            }
        }

        if (taggingMode) {
            Surface(color = palette.accentSoft, border = BorderStroke(1.dp, palette.accentPrimary), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("1-Tap Chord Placement: Pick a chord below, then tap any word in the lyrics:", color = palette.accentPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        paletteChords.forEach { c ->
                            FilterChip(selected = selectedTagChord == c, onClick = { selectedTagChord = c }, label = { Text(c, fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = customTagInput,
                            onValueChange = { customTagInput = it },
                            placeholder = { Text("Custom e.g. D/F#, Cadd9", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            if (ChordEngine.isValidChord(customTagInput)) {
                                selectedTagChord = customTagInput.trim()
                                customTagInput = ""
                            } else {
                                Toast.makeText(context, "Invalid chord symbol", Toast.LENGTH_SHORT).show()
                            }
                        }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent)) { Text("Use", fontSize = 12.sp) }
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (!song.verifiedArrangement || parsed.unknownChords.isNotEmpty() || parsed.uniqueChords.isEmpty()) {
                Surface(color = palette.tunerWarn.copy(alpha = 0.14f), border = BorderStroke(1.dp, palette.tunerWarn.copy(alpha = 0.5f)), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val warnText = when {
                            parsed.unknownChords.isNotEmpty() -> "Warning: Unrecognized chord(s): ${parsed.unknownChords.joinToString(", ")}. Tap any chord to inspect."
                            parsed.uniqueChords.isEmpty() -> "No verified chords in this track yet. Tap 'Find Chords' to check authorized open APIs directly, or tap 'Add Chords' to place chords right onto the lyrics."
                            else -> "Notice: Arrangement is marked unverified (${song.sourceLabel})."
                        }
                        Text(warnText, color = palette.tunerWarn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        if (lookupStatus != null) {
                            Text(lookupStatus!!, color = palette.textPrimary, fontSize = 12.sp)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (lookingUpChords) return@Button
                                    lookingUpChords = true
                                    lookupStatus = "Checking authorized public chord sources..."
                                    scope.launch {
                                        val lyricsOnly = parsed.lines.filter { it.type == ChordProParser.LineType.LYRIC_WITH_CHORDS }.joinToString("\n") { it.text }
                                        val found = CatalogClient.tryFetchDirectAuthorizedChords(song.title, song.artist, lyricsOnly)
                                        lookingUpChords = false
                                        if (found != null) {
                                            val check = ChordProParser.parse(found, 0, 0)
                                            onUpdateSongMeta(song.copy(
                                                musicalKey = check.key,
                                                chordProContent = found,
                                                sourceLabel = "StartJamming Public API (Verified)",
                                                verifiedArrangement = true,
                                                lastOpenedAt = System.currentTimeMillis()
                                            ))
                                            lookupStatus = null
                                            Toast.makeText(context, "Loaded verified chords!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            lookupStatus = "No free authorized API holds copyrighted chords for \"${song.title}\". We never fake chords—use 'Add Chords' to tap-place chords right above any lyric word!"
                                        }
                                    }
                                },
                                enabled = !lookingUpChords,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentSecondary, contentColor = palette.onAccent),
                                modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)
                            ) { Text(if (lookingUpChords) "Checking…" else "Find Chords", fontSize = 11.sp, fontWeight = FontWeight.Bold) }

                            Button(
                                onClick = { taggingMode = true },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent),
                                modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)
                            ) { Text("Add Chords on Lyrics", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            if (parsed.uniqueChords.isNotEmpty()) {
                Text("Chords in this Song (Tap to inspect & play):", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
                    parsed.uniqueChords.forEach { chord ->
                        val verified = ChordDictionary.getVoicings(chord).isNotEmpty()
                        Surface(
                            color = if (verified) palette.accentSoft else palette.tunerRed.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (verified) palette.accentPrimary else palette.chordUnknown),
                            modifier = Modifier.clickable { inspectedChord = chord }
                        ) {
                            Text(
                                text = if (verified) chord else "$chord ?",
                                color = if (verified) palette.chordHighlight else palette.chordUnknown,
                                fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            parsed.lines.forEach { line ->
                ChordSheetLineView(
                    line = line,
                    palette = palette,
                    fontScale = fontScale,
                    taggingMode = taggingMode,
                    onChordClick = { inspectedChord = it },
                    onLyricCharTap = { rawLineIdx, charOffset ->
                        val updatedDoc = ChordProParser.insertChordAtChar(song.chordProContent, rawLineIdx, charOffset, selectedTagChord)
                        val check = ChordProParser.parse(updatedDoc, 0, 0, song.musicalKey)
                        onUpdateSongMeta(
                            song.copy(
                                chordProContent = updatedDoc,
                                verifiedArrangement = check.unknownChords.isEmpty() && check.uniqueChords.isNotEmpty(),
                                lastOpenedAt = System.currentTimeMillis()
                            )
                        )
                    }
                )
            }
            Spacer(Modifier.height(48.dp))
        }
    }

    if (inspectedChord != null) {
        ChordInspectorDialog(inspectedChord!!, palette, activeTuning, settings.leftHandedMode, settings.a4CalibrationHz, audioEngine) {
            inspectedChord = null
        }
    }
}

// ============================================================================
// 15. SONG EDITOR SCREEN (Auto-Converts 2-Line Chords & ChordPro)
// ============================================================================
@Composable
fun SongEditorScreen(existingSong: Song?, palette: StudioPalette, onCancel: () -> Unit, onSave: (Song) -> Unit) {
    var title by remember { mutableStateOf(existingSong?.title ?: "") }
    var artist by remember { mutableStateOf(existingSong?.artist ?: "") }
    var album by remember { mutableStateOf(existingSong?.album ?: "") }
    var genre by remember { mutableStateOf(existingSong?.genre ?: "") }
    var key by remember { mutableStateOf(existingSong?.musicalKey ?: "C") }
    var capo by remember { mutableStateOf((existingSong?.capo ?: 0).toString()) }
    var bpm by remember { mutableStateOf((existingSong?.bpm ?: 100).toString()) }
    var body by remember {
        mutableStateOf(existingSong?.chordProContent ?: "Verse 1\n      C              G\nWrite or paste any chord sheet\n   Am           F\nIt auto-converts on Save!")
    }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().background(palette.bgPrimary)) {
        Surface(color = palette.bgSurface, border = BorderStroke(1.dp, palette.divider)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text("Cancel", color = palette.tunerRed, fontWeight = FontWeight.Bold) }
                Text(if (existingSong == null) "New Song" else "Edit Song", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Button(
                    onClick = {
                        if (title.isBlank()) { Toast.makeText(context, "Please enter a song title.", Toast.LENGTH_SHORT).show(); return@Button }
                        val cleanCapo = (capo.toIntOrNull() ?: 0).coerceIn(0, 11)
                        val cleanBpm = (bpm.toIntOrNull() ?: 100).coerceIn(40, 240)
                        val cleanKey = key.trim().ifEmpty { "C" }
                        val autoConverted = SmartChordConverter.autoConvertIfNeeded(body)
                        val doc = ChordProParser.buildDocument(title, artist.ifBlank { "Unknown Artist" }, cleanKey, cleanCapo, cleanBpm, autoConverted)
                        val parsed = ChordProParser.parse(doc, 0, 0, cleanKey)
                        onSave((existingSong ?: Song()).copy(
                            title = title.trim(), artist = artist.ifBlank { "Unknown Artist" },
                            album = album.trim(), genre = genre.trim(), musicalKey = cleanKey,
                            capo = cleanCapo, bpm = cleanBpm, chordProContent = doc,
                            sourceLabel = existingSong?.sourceLabel ?: "User / Auto-Converted",
                            verifiedArrangement = parsed.unknownChords.isEmpty() && parsed.uniqueChords.isNotEmpty(),
                            lastOpenedAt = System.currentTimeMillis()
                        ))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccent)
                ) { Text("Save", fontWeight = FontWeight.Bold) }
            }
        }

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    if (clip.isBlank()) Toast.makeText(context, "Clipboard is empty.", Toast.LENGTH_SHORT).show()
                    else { body = SmartChordConverter.autoConvertIfNeeded(clip); Toast.makeText(context, "Pasted & auto-converted!", Toast.LENGTH_SHORT).show() }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accentSecondary, contentColor = palette.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Paste & Auto-Convert Clipboard", fontWeight = FontWeight.Bold) }

            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Song Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Key") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = capo, onValueChange = { capo = it }, label = { Text("Capo") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = bpm, onValueChange = { bpm = it }, label = { Text("BPM") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Text("Quick Insert ChordPro Tag:", color = palette.textSecondary, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("[G]", "[C]", "[D]", "[Em]", "[Am]", "[F]", "[A]", "[E]", "[Verse 1]", "[Chorus]").forEach { tok ->
                    OutlinedButton(onClick = { body = if (body.endsWith("\n") || body.isEmpty()) body + tok else "$body $tok" }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(tok, fontSize = 12.sp)
                    }
                }
            }
            OutlinedTextField(
                value = body, onValueChange = { body = it },
                label = { Text("Paste 2-line chords OR ChordPro here") },
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp)
            )
        }
    }
}

// ============================================================================
// 16. ROOT SCAFFOLD & MAIN ACTIVITY
// ============================================================================
@Composable
fun FretCraftRootApp(db: SongbookDatabase, audioEngine: GuitarAudioEngine) {
    var settings by remember { mutableStateOf(db.loadSettings()) }
    var songs by remember { mutableStateOf(db.getAllSongs()) }
    var playlists by remember { mutableStateOf(db.getPlaylists()) }
    var liveCatalogCount by remember { mutableLongStateOf(0L) }

    var currentTab by remember { mutableIntStateOf(0) }
    var studioSubTab by remember { mutableIntStateOf(0) }
    var openedSong by remember { mutableStateOf<Song?>(null) }
    var editingSong by remember { mutableStateOf<Song?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    val palette = remember(settings.darkTheme) { studioPalette(settings.darkTheme) }

    fun refreshLibrary() {
        songs = db.getAllSongs()
        playlists = db.getPlaylists()
    }

    LaunchedEffect(Unit) { liveCatalogCount = CatalogClient.fetchLiveCatalogCount() }

    val colorScheme = if (settings.darkTheme) {
        darkColorScheme(primary = palette.accentPrimary, onPrimary = palette.onAccent, secondary = palette.accentSecondary, background = palette.bgPrimary, surface = palette.bgSurface, onBackground = palette.textPrimary, onSurface = palette.textPrimary)
    } else {
        lightColorScheme(primary = palette.accentPrimary, onPrimary = palette.onAccent, secondary = palette.accentSecondary, background = palette.bgPrimary, surface = palette.bgSurface, onBackground = palette.textPrimary, onSurface = palette.textPrimary)
    }

    MaterialTheme(colorScheme = colorScheme) {
        Surface(color = palette.bgPrimary, modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            when {
                isCreatingNew || editingSong != null -> {
                    SongEditorScreen(
                        existingSong = editingSong, palette = palette,
                        onCancel = { isCreatingNew = false; editingSong = null },
                        onSave = { savedSong ->
                            val savedId = db.saveSong(savedSong)
                            refreshLibrary()
                            isCreatingNew = false; editingSong = null
                            openedSong = db.getSongById(savedId) ?: savedSong.copy(id = savedId)
                        }
                    )
                }
                openedSong != null -> {
                    val active = openedSong!!
                    SongReaderScreen(
                        song = active, palette = palette, settings = settings, audioEngine = audioEngine,
                        onBack = { openedSong = null; refreshLibrary() },
                        onEdit = { editingSong = active },
                        onToggleFav = {
                            val fav = db.toggleFavorite(active.id)
                            openedSong = active.copy(favorite = fav)
                            refreshLibrary()
                        },
                        onUpdateSongMeta = { updated ->
                            db.saveSong(updated)
                            openedSong = updated
                            refreshLibrary()
                        }
                    )
                }
                else -> {
                    Scaffold(
                        containerColor = palette.bgPrimary,
                        bottomBar = {
                            NavigationBar(containerColor = palette.bgSurface) {
                                listOf("Home" to "⌂", "Search" to "⌕", "My Songs" to "♫", "Studio" to "♪", "Settings" to "⚙").forEachIndexed { idx, (label, glyph) ->
                                    NavigationBarItem(
                                        selected = currentTab == idx,
                                        onClick = { currentTab = idx },
                                        icon = { Text(glyph, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
                                        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(selectedIconColor = palette.accentPrimary, selectedTextColor = palette.accentPrimary, unselectedIconColor = palette.textSecondary, unselectedTextColor = palette.textSecondary, indicatorColor = palette.accentSoft)
                                    )
                                }
                            }
                        }
                    ) { padding ->
                        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                            when (currentTab) {
                                0 -> HomeDashboardScreen(palette, songs, liveCatalogCount, onOpenSong = { s -> db.touchLastOpened(s.id); openedSong = s }, onToggleFav = { s -> db.toggleFavorite(s.id); refreshLibrary() }, onNavigateTab = { tab, sub -> currentTab = tab; studioSubTab = sub }, onNewSong = { isCreatingNew = true })
                                1 -> SearchCatalogScreen(palette, db, liveCatalogCount) { saved -> refreshLibrary(); openedSong = saved }
                                2 -> LibraryScreen(palette, db, songs, playlists, onRefresh = { refreshLibrary() }, onOpenSong = { s -> db.touchLastOpened(s.id); openedSong = s }, onNewSong = { isCreatingNew = true })
                                3 -> StudioScreen(palette, settings, studioSubTab, audioEngine) { updated -> settings = updated; db.saveSettings(updated) }
                                4 -> SettingsScreen(palette, settings, db, songs.size, onUpdateSettings = { updated -> settings = updated; db.saveSettings(updated) }, onLibraryRestored = { refreshLibrary() })
                            }
                        }
                    }
                }
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var db: SongbookDatabase
    private lateinit var audioEngine: GuitarAudioEngine

    external fun nativeBanner(): String

    override fun onCreate(savedInstanceState: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        StorageCleaner.trimAppStorage(applicationContext)
        db = SongbookDatabase(applicationContext)
        audioEngine = GuitarAudioEngine()
        setContent { FretCraftRootApp(db = db, audioEngine = audioEngine) }
    }

    override fun onDestroy() {
        audioEngine.shutdown()
        db.close()
        super.onDestroy()
    }
}