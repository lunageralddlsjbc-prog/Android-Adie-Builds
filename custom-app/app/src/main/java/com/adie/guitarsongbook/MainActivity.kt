package com.adie.guitarsongbook

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.media.*
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GuitarSongbookRoot() }
    }
}

private enum class AppTab(val label: String) {
    HOME("Home"), LIBRARY("Songs"), CHORDS("Chords"), TOOLS("Tools"), MORE("More")
}

private enum class MoreSubPage(val label: String) {
    PLAYLISTS("Playlists"), PRACTICE("Practice"), LESSONS("Lessons"), EDITOR("Song Editor"), SETTINGS("Settings")
}

private data class SongEntry(
    val id: Long,
    val title: String,
    val artist: String,
    val genre: String,
    val language: String,
    val year: String,
    val key: String,
    val bpm: Int,
    val difficulty: String,
    val tuning: String,
    val capo: Int,
    val strumPattern: String,
    val lyricsChordPro: String,
    val notes: String,
    val attribution: String,
    val isUser: Boolean
)

private data class ChordShape(
    val name: String,
    val category: String,
    val frets: List<Int>, // 6 strings E2 A2 D3 G3 B3 E4 (-1 muted, 0 open)
    val fingers: List<Int>, // 0 open/mute, 1..4 finger
    val difficulty: String
)

private data class PlaylistInfo(val id: Long, val name: String, val songIds: List<Long>)

private object MusicTheory {
    private val sharpNotes = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val noteIndex = mapOf(
        "C" to 0, "B#" to 0, "C#" to 1, "Db" to 1, "D" to 2, "D#" to 3, "Eb" to 3,
        "E" to 4, "Fb" to 4, "F" to 5, "E#" to 5, "F#" to 6, "Gb" to 6, "G" to 7,
        "G#" to 8, "Ab" to 8, "A" to 9, "A#" to 10, "Bb" to 10, "B" to 11, "Cb" to 11
    )
    private val openMidi = listOf(40, 45, 50, 55, 59, 64)

    fun transposeChord(chord: String, semitones: Int): String {
        if (semitones == 0) return chord
        val parts = chord.split("/", limit = 2)
        val main = transposeRootToken(parts[0], semitones)
        return if (parts.size == 2) "$main/${transposeRootToken(parts[1], semitones)}" else main
    }

    private fun transposeRootToken(token: String, semitones: Int): String {
        if (token.isEmpty()) return token
        val rootLen = if (token.length >= 2 && (token[1] == '#' || token[1] == 'b')) 2 else 1
        val root = token.take(rootLen)
        val suffix = token.drop(rootLen)
        val idx = noteIndex[root] ?: return token
        val next = ((idx + semitones) % 12 + 12) % 12
        return sharpNotes[next] + suffix
    }

    fun transposeKey(key: String, semitones: Int): String = transposeRootToken(key, semitones)

    fun fretsToFrequencies(frets: List<Int>): List<Double> {
        return frets.mapIndexedNotNull { idx, f ->
            if (f < 0) null else {
                val midi = openMidi[idx] + f
                440.0 * 2.0.pow((midi - 69) / 12.0)
            }
        }
    }

    val chordDatabase: List<ChordShape> = listOf(
        // Major
        ChordShape("C", "Major", listOf(-1, 3, 2, 0, 1, 0), listOf(0, 3, 2, 0, 1, 0), "Beginner"),
        ChordShape("D", "Major", listOf(-1, -1, 0, 2, 3, 2), listOf(0, 0, 0, 1, 3, 2), "Beginner"),
        ChordShape("E", "Major", listOf(0, 2, 2, 1, 0, 0), listOf(0, 2, 3, 1, 0, 0), "Beginner"),
        ChordShape("F", "Major", listOf(1, 3, 3, 2, 1, 1), listOf(1, 3, 4, 2, 1, 1), "Intermediate"),
        ChordShape("G", "Major", listOf(3, 2, 0, 0, 0, 3), listOf(2, 1, 0, 0, 0, 3), "Beginner"),
        ChordShape("A", "Major", listOf(-1, 0, 2, 2, 2, 0), listOf(0, 0, 1, 2, 3, 0), "Beginner"),
        ChordShape("B", "Major", listOf(-1, 2, 4, 4, 4, 2), listOf(0, 1, 2, 3, 4, 1), "Intermediate"),
        // Minor
        ChordShape("Am", "Minor", listOf(-1, 0, 2, 2, 1, 0), listOf(0, 0, 2, 3, 1, 0), "Beginner"),
        ChordShape("Bm", "Minor", listOf(-1, 2, 4, 4, 3, 2), listOf(0, 1, 3, 4, 2, 1), "Intermediate"),
        ChordShape("Cm", "Minor", listOf(-1, 3, 5, 5, 4, 3), listOf(0, 1, 3, 4, 2, 1), "Intermediate"),
        ChordShape("Dm", "Minor", listOf(-1, -1, 0, 2, 3, 1), listOf(0, 0, 0, 2, 3, 1), "Beginner"),
        ChordShape("Em", "Minor", listOf(0, 2, 2, 0, 0, 0), listOf(0, 2, 3, 0, 0, 0), "Beginner"),
        ChordShape("Fm", "Minor", listOf(1, 3, 3, 1, 1, 1), listOf(1, 3, 4, 1, 1, 1), "Intermediate"),
        ChordShape("Gm", "Minor", listOf(3, 5, 5, 3, 3, 3), listOf(1, 3, 4, 1, 1, 1), "Intermediate"),
        // 7th
        ChordShape("A7", "7th", listOf(-1, 0, 2, 0, 2, 0), listOf(0, 0, 2, 0, 3, 0), "Beginner"),
        ChordShape("B7", "7th", listOf(-1, 2, 1, 2, 0, 2), listOf(0, 2, 1, 3, 0, 4), "Beginner"),
        ChordShape("C7", "7th", listOf(-1, 3, 2, 3, 1, 0), listOf(0, 3, 2, 4, 1, 0), "Beginner"),
        ChordShape("D7", "7th", listOf(-1, -1, 0, 2, 1, 2), listOf(0, 0, 0, 2, 1, 3), "Beginner"),
        ChordShape("E7", "7th", listOf(0, 2, 0, 1, 0, 0), listOf(0, 2, 0, 1, 0, 0), "Beginner"),
        ChordShape("F7", "7th", listOf(1, 3, 1, 2, 1, 1), listOf(1, 3, 1, 2, 1, 1), "Intermediate"),
        ChordShape("G7", "7th", listOf(3, 2, 0, 0, 0, 1), listOf(3, 2, 0, 0, 0, 1), "Beginner"),
        // Maj7
        ChordShape("Amaj7", "Maj7", listOf(-1, 0, 2, 1, 2, 0), listOf(0, 0, 2, 1, 3, 0), "Beginner"),
        ChordShape("Bmaj7", "Maj7", listOf(-1, 2, 4, 3, 4, 2), listOf(0, 1, 3, 2, 4, 1), "Intermediate"),
        ChordShape("Cmaj7", "Maj7", listOf(-1, 3, 2, 0, 0, 0), listOf(0, 3, 2, 0, 0, 0), "Beginner"),
        ChordShape("Dmaj7", "Maj7", listOf(-1, -1, 0, 2, 2, 2), listOf(0, 0, 0, 1, 1, 1), "Beginner"),
        ChordShape("Emaj7", "Maj7", listOf(0, 2, 1, 1, 0, 0), listOf(0, 3, 1, 2, 0, 0), "Beginner"),
        ChordShape("Fmaj7", "Maj7", listOf(-1, -1, 3, 2, 1, 0), listOf(0, 0, 3, 2, 1, 0), "Beginner"),
        ChordShape("Gmaj7", "Maj7", listOf(3, 2, 0, 0, 0, 2), listOf(2, 1, 0, 0, 0, 3), "Beginner"),
        // m7
        ChordShape("Am7", "m7", listOf(-1, 0, 2, 0, 1, 0), listOf(0, 0, 2, 0, 1, 0), "Beginner"),
        ChordShape("Bm7", "m7", listOf(-1, 2, 4, 2, 3, 2), listOf(0, 1, 3, 1, 2, 1), "Intermediate"),
        ChordShape("Cm7", "m7", listOf(-1, 3, 5, 3, 4, 3), listOf(0, 1, 3, 1, 2, 1), "Intermediate"),
        ChordShape("Dm7", "m7", listOf(-1, -1, 0, 2, 1, 1), listOf(0, 0, 0, 2, 1, 1), "Beginner"),
        ChordShape("Em7", "m7", listOf(0, 2, 2, 0, 3, 0), listOf(0, 1, 2, 0, 3, 0), "Beginner"),
        ChordShape("Fm7", "m7", listOf(1, 3, 1, 1, 1, 1), listOf(1, 3, 1, 1, 1, 1), "Intermediate"),
        ChordShape("Gm7", "m7", listOf(3, 5, 3, 3, 3, 3), listOf(1, 3, 1, 1, 1, 1), "Intermediate"),
        // Sus / Add9 / Dim / Aug / Power / Slash / Barre
        ChordShape("Dsus2", "Sus/Add", listOf(-1, -1, 0, 2, 3, 0), listOf(0, 0, 0, 1, 3, 0), "Beginner"),
        ChordShape("Dsus4", "Sus/Add", listOf(-1, -1, 0, 2, 3, 3), listOf(0, 0, 0, 1, 2, 3), "Beginner"),
        ChordShape("Asus2", "Sus/Add", listOf(-1, 0, 2, 2, 0, 0), listOf(0, 0, 1, 2, 0, 0), "Beginner"),
        ChordShape("Asus4", "Sus/Add", listOf(-1, 0, 2, 2, 3, 0), listOf(0, 0, 1, 2, 3, 0), "Beginner"),
        ChordShape("Cadd9", "Sus/Add", listOf(-1, 3, 2, 0, 3, 3), listOf(0, 2, 1, 0, 3, 4), "Beginner"),
        ChordShape("G/B", "Slash", listOf(-1, 2, 0, 0, 3, 3), listOf(0, 1, 0, 0, 3, 4), "Beginner"),
        ChordShape("D/F#", "Slash", listOf(2, 0, 0, 2, 3, 2), listOf(1, 0, 0, 2, 4, 3), "Intermediate"),
        ChordShape("C/G", "Slash", listOf(3, 3, 2, 0, 1, 0), listOf(3, 4, 2, 0, 1, 0), "Beginner"),
        ChordShape("Bdim", "Dim/Aug", listOf(-1, 2, 3, 4, 3, -1), listOf(0, 1, 2, 4, 3, 0), "Advanced"),
        ChordShape("Caug", "Dim/Aug", listOf(-1, 3, 2, 1, 1, 0), listOf(0, 4, 3, 1, 2, 0), "Advanced"),
        ChordShape("G5", "Power", listOf(3, 5, 5, -1, -1, -1), listOf(1, 3, 4, 0, 0, 0), "Beginner"),
        ChordShape("A5", "Power", listOf(-1, 0, 2, 2, -1, -1), listOf(0, 0, 1, 2, 0, 0), "Beginner"),
        ChordShape("C#m", "Barre", listOf(-1, 4, 6, 6, 5, 4), listOf(0, 1, 3, 4, 2, 1), "Intermediate"),
        ChordShape("F#m", "Barre", listOf(2, 4, 4, 2, 2, 2), listOf(1, 3, 4, 1, 1, 1), "Intermediate"),
        ChordShape("Bb", "Barre", listOf(-1, 1, 3, 3, 3, 1), listOf(0, 1, 2, 3, 4, 1), "Intermediate")
    )

    fun findChord(name: String): ChordShape {
        val exact = chordDatabase.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (exact != null) return exact
        // Generate dynamic barre/transposed shape from E/A/Am/Em templates
        val rootLen = if (name.length >= 2 && (name[1] == '#' || name[1] == 'b')) 2 else 1
        val root = name.take(rootLen)
        val suffix = name.drop(rootLen)
        val idx = noteIndex[root] ?: 0
        val fretOnE = (idx - 4 + 12) % 12
        val base = if (suffix.startsWith("m") && !suffix.startsWith("maj")) listOf(0, 2, 2, 0, 0, 0) else listOf(0, 2, 2, 1, 0, 0)
        return ChordShape(name, "Transposed", base.map { it + fretOnE }, listOf(1, 3, 4, 2, 1, 1), "Intermediate")
    }
}

private class SongbookDbHelper(context: Context) : SQLiteOpenHelper(context, "adie_songbook.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS songs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL, artist TEXT NOT NULL, genre TEXT NOT NULL,
                language TEXT NOT NULL, year TEXT NOT NULL, song_key TEXT NOT NULL,
                bpm INTEGER NOT NULL, difficulty TEXT NOT NULL, tuning TEXT NOT NULL,
                capo INTEGER NOT NULL, strum_pattern TEXT NOT NULL, lyrics_chordpro TEXT NOT NULL,
                notes TEXT NOT NULL, attribution TEXT NOT NULL, is_user INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())
        db.execSQL("CREATE TABLE IF NOT EXISTS favorites (song_id INTEGER PRIMARY KEY)")
        db.execSQL("CREATE TABLE IF NOT EXISTS playlists (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS playlist_items (playlist_id INTEGER, song_id INTEGER, sort_order INTEGER, PRIMARY KEY(playlist_id, song_id))")
        db.execSQL("CREATE TABLE IF NOT EXISTS history (song_id INTEGER PRIMARY KEY, played_at INTEGER NOT NULL)")
        seedInitialSongs(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    private fun seedInitialSongs(db: SQLiteDatabase) {
        val seeds = listOf(
            SongEntry(0, "Amazing Grace", "John Newton", "Worship", "English", "1779", "G", 72, "Beginner", "Standard", 0, "D-DU-UDU (3/4)",
                "[Verse 1]\nA[G]mazing [G7]grace how [C]sweet the [G]sound\nThat [G]saved a wretch like [D7]me\nI [G]once was [G7]lost but [C]now am [G]found\nWas [G]blind but [D7]now I [G]see\n\n[Verse 2]\n'Twas [G]grace that [G7]taught my [C]heart to [G]fear\nAnd [G]grace my fears re[D7]lieved\nHow [G]precious [G7]did that [C]grace ap[G]pear\nThe [G]hour I [D7]first be[G]lieved",
                "Classic 3/4 waltz strum. Try fingerpicking on Verse 2.", "Public Domain (1779)", false),
            SongEntry(0, "Bahay Kubo", "Filipino Folk", "OPM / Folk", "Filipino", "Traditional", "C", 96, "Beginner", "Standard", 0, "D-DU-UDU (3/4)",
                "[Verse 1]\n[C]Bahay kubo, kahit [G7]munti\nAng halaman doon ay [C]sari-sari\n[F]Singkamas at [C]talong, sigaril[G7]yas at ma[C]ni\n[C]Sitaw, bataw, pa[G7]ta[C]ni\n\n[Verse 2]\n[C]Kundol, patola, [G7]upo't kalabasa\nAt saka mayroon pang la[C]banos, mustasa\n[F]Sibuyas, ka[C]matis, bawan[G7]g at lu[C]ya\nSa paligid-ligid ay puno ng [G7]linga[C].",
                "Great beginner Filipino folk song for C-F-G7 transitions.", "Public Domain (Traditional Filipino)", false),
            SongEntry(0, "Leron Leron Sinta", "Filipino Folk", "OPM / Folk", "Filipino", "Traditional", "G", 112, "Beginner", "Standard", 0, "D-DU-UDU",
                "[Verse 1]\n[G]Leron Leron sinta, bu[D7]ko ng papaya\nDala-dala'y buslo, sisid[G]lan ng sinta\nPag[G7]dating sa dulo'y na[C]bali ang sanga\n[G]Kapos kapalaran, hu[D7]manap ng i[G]ba\n\n[Verse 2]\n[G]Gumising ka Neneng, ta[D7]yo'y manampalok\nDalhin mo ang buslo, si[G]sidlan ng hinog\nPag[G7]dating sa dulo'y u[C]muga ang sanga\n[G]Kapos kapalaran, hu[D7]manap ng i[G]ba",
                "Play crisp up-strums on the cheerful Tagalog rhythm.", "Public Domain (Traditional Tagalog)", false),
            SongEntry(0, "House of the Rising Sun", "Traditional Folk", "Folk / Rock", "English", "Traditional", "Am", 78, "Intermediate", "Standard", 0, "6/8 Arpeggio",
                "[Verse 1]\nThere [Am]is a [C]house in [D]New Or[F]leans\nThey [Am]call the [C]Rising [E7]Sun\nAnd it's [Am]been the [C]ruin of [D]many a poor [F]boy\nAnd [Am]God I [E7]know I'm [Am]one\n\n[Verse 2]\nMy [Am]mother [C]was a [D]tailor [F]sewed\nMy [Am]new blue [C]jeans [E7]\nMy [Am]father [C]was a [D]gamblin' [F]man\n[Am]Down in [E7]New Or[Am]leans",
                "Use 6/8 picking: Bass - G - B - E - B - G on each chord.", "Public Domain (Traditional Folk)", false),
            SongEntry(0, "Magtanim Ay Di Biro", "Filipino Folk", "OPM / Acoustic", "Filipino", "Traditional", "C", 104, "Beginner", "Standard", 0, "D-DU-UDU",
                "[Chorus]\n[C]Magtanim ay di biro, magha[G7]pong nakayuko\nDi naman makatayo, di na[C]man makaupo\n[C]Magtanim ay di biro, magha[G7]pong nakayuko\nDi naman makatayo, di na[C]man makaupo\n\n[Verse]\n[F]Braso ko'y namamanhid, bay[C]wang ko'y nangangawit\n[G7]Binti ko'y namimitig sa pagka[C]babad sa tubig",
                "Upbeat traditional work song; great for tempo practice.", "Public Domain (Traditional Filipino)", false),
            SongEntry(0, "Scarborough Fair", "Traditional English", "Folk", "English", "Traditional", "Am", 84, "Intermediate", "Standard", 0, "3/4 Fingerpicking",
                "[Verse 1]\n[Am]Are you going to [G]Scarborough [Am]Fair\n[C]Parsley, [Am]sage, rose[D]mary and [Am]thyme\nRe[Am]member [C]me to [D]one who lives [Am]there\nFor [Am]once she [G]was a true love of [Am]mine\n\n[Verse 2]\n[Am]Tell her to make me a [G]cambric [Am]shirt\n[C]Parsley, [Am]sage, rose[D]mary and [Am]thyme\nWith[Am]out any [C]seams or [D]needle [Am]work\nThen [Am]she'll be a [G]true love of [Am]mine",
                "Dorian folk ballad. Smooth Am to G changes.", "Public Domain (Traditional English)", false),
            SongEntry(0, "Sitsiritsit Alibangbang", "Filipino Folk", "OPM / Folk", "Filipino", "Traditional", "G", 118, "Beginner", "Standard", 0, "D-U-D-U",
                "[Chorus]\n[G]Sitsiritsit, alibangbang, sa[D7]laginto't salagubang\nAng babae sa lansangan, kung gu[G]miri'y parang tandang\n\n[Verse 1]\n[G]Santo Niño sa Pandacan, pu[D7]to seco sa tindahan\nKung ayaw kang magpautang, uu[G]busin ka ng langgam",
                "Play with bright rhythmic muting on beats 2 and 4.", "Public Domain (Traditional Filipino)", false),
            SongEntry(0, "Be Thou My Vision", "Irish Traditional", "Worship", "English", "1905", "D", 82, "Beginner", "Standard", 0, "3/4 Strum",
                "[Verse 1]\n[D]Be Thou my Vision, O [G]Lord of my [D]heart\n[A]Naught be all else to me, [G]save that Thou [A]art\n[G]Thou my best [D]thought, by [Bm]day or by [G]night\n[D]Waking or [G]sleeping, Thy [A]presence my [D]light",
                "Try Capo 2 with C shapes if singing lower.", "Public Domain (Irish Hymn)", false),
            SongEntry(0, "Paruparong Bukid", "Filipino Folk", "OPM / Classic", "Filipino", "Traditional", "G", 106, "Beginner", "Standard", 0, "3/4 Waltz",
                "[Verse]\n[G]Paruparong bukid na lilipad-lipad\nSa gitna ng daan pa[D7]paga-pagaspas\nIsang bara ang tapis, i[G]sang dangkal ang manggas\nAng sa[D7]yang de kola, i[G]sang piyesa ang sayad",
                "Classic 3/4 kundiman waltz rhythm.", "Public Domain (Traditional Filipino)", false),
            SongEntry(0, "Wayfaring Stranger", "American Folk", "Country / Folk", "English", "Traditional", "Am", 76, "Beginner", "Standard", 0, "D-DU-UDU",
                "[Verse]\nI am a [Am]poor wayfaring stranger\nTraveling [Dm]through this world of [Am]woe\nYet there's no [Am]sickness, toil nor danger\nIn that [E7]bright world to which I [Am]go\n\n[Chorus]\nI'm going [F]there to see my [C]father\nI'm going [Dm]there no more to [Am]roam\nI'm only [Am]going over Jordan\nI'm only [E7]going over [Am]home",
                "Soulful minor acoustic ballad.", "Public Domain (Traditional Folk)", false),
            SongEntry(0, "Swing Low Sweet Chariot", "Spiritual", "Worship / Classic", "English", "Traditional", "D", 88, "Beginner", "Standard", 0, "D-DU-UDU",
                "[Chorus]\n[D]Swing low, sweet [G]chari[D]ot\nComing for to carry me [A7]home\n[D]Swing low, sweet [G]chari[D]ot\nComing for to [A7]carry me [D]home\n\n[Verse]\nI [D]looked over Jordan, and [G]what did I [D]see\nComing for to carry me [A7]home\nA [D]band of angels [G]coming after [D]me\nComing for to [A7]carry me [D]home",
                "Easy 3-chord worship/spiritual classic.", "Public Domain (Traditional)", false),
            SongEntry(0, "Silent Night", "Franz Gruber", "Worship / Acoustic", "English", "1818", "C", 68, "Beginner", "Standard", 0, "6/8 Arpeggio",
                "[Verse]\n[C]Silent night, holy night\n[G7]All is calm, [C]all is bright\n[F]Round yon Virgin [C]Mother and Child\n[F]Holy Infant so [C]tender and mild\n[G7]Sleep in heavenly [C]peace\n[C]Sleep in [G7]heavenly [C]peace",
                "Gentle fingerstyle pattern on 6/8 time.", "Public Domain (1818)", false)
        )
        seeds.forEach { s ->
            db.insert("songs", null, ContentValues().apply {
                put("title", s.title); put("artist", s.artist); put("genre", s.genre)
                put("language", s.language); put("year", s.year); put("song_key", s.key)
                put("bpm", s.bpm); put("difficulty", s.difficulty); put("tuning", s.tuning)
                put("capo", s.capo); put("strum_pattern", s.strumPattern)
                put("lyrics_chordpro", s.lyricsChordPro); put("notes", s.notes)
                put("attribution", s.attribution); put("is_user", 0)
            })
        }
    }

    fun getAllSongs(): List<SongEntry> {
        val list = mutableListOf<SongEntry>()
        readableDatabase.rawQuery("SELECT * FROM songs ORDER BY title ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    SongEntry(
                        c.getLong(0), c.getString(1), c.getString(2), c.getString(3),
                        c.getString(4), c.getString(5), c.getString(6), c.getInt(7),
                        c.getString(8), c.getString(9), c.getInt(10), c.getString(11),
                        c.getString(12), c.getString(13), c.getString(14), c.getInt(15) == 1
                    )
                )
            }
        }
        return list
    }

    fun upsertSong(s: SongEntry): Long {
        val cv = ContentValues().apply {
            put("title", s.title); put("artist", s.artist); put("genre", s.genre)
            put("language", s.language); put("year", s.year); put("song_key", s.key)
            put("bpm", s.bpm); put("difficulty", s.difficulty); put("tuning", s.tuning)
            put("capo", s.capo); put("strum_pattern", s.strumPattern)
            put("lyrics_chordpro", s.lyricsChordPro); put("notes", s.notes)
            put("attribution", s.attribution); put("is_user", 1)
        }
        return if (s.id > 0) {
            writableDatabase.update("songs", cv, "id = ?", arrayOf(s.id.toString()))
            s.id
        } else {
            writableDatabase.insert("songs", null, cv)
        }
    }

    fun deleteSong(id: Long) { writableDatabase.delete("songs", "id = ?", arrayOf(id.toString())) }

    fun getFavoriteIds(): Set<Long> {
        val set = mutableSetOf<Long>()
        readableDatabase.rawQuery("SELECT song_id FROM favorites", null).use { c -> while (c.moveToNext()) set.add(c.getLong(0)) }
        return set
    }

    fun toggleFavorite(songId: Long) {
        if (getFavoriteIds().contains(songId)) {
            writableDatabase.delete("favorites", "song_id = ?", arrayOf(songId.toString()))
        } else {
            writableDatabase.insert("favorites", null, ContentValues().apply { put("song_id", songId) })
        }
    }

    fun recordPlayed(songId: Long) {
        writableDatabase.insertWithOnConflict("history", null, ContentValues().apply {
            put("song_id", songId); put("played_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getRecentIds(): List<Long> {
        val ids = mutableListOf<Long>()
        readableDatabase.rawQuery("SELECT song_id FROM history ORDER BY played_at DESC LIMIT 15", null).use { c ->
            while (c.moveToNext()) ids.add(c.getLong(0))
        }
        return ids
    }

    fun getPlaylists(): List<PlaylistInfo> {
        val list = mutableListOf<PlaylistInfo>()
        readableDatabase.rawQuery("SELECT id, name FROM playlists ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) {
                val pid = c.getLong(0)
                val sIds = mutableListOf<Long>()
                readableDatabase.rawQuery("SELECT song_id FROM playlist_items WHERE playlist_id = ? ORDER BY sort_order", arrayOf(pid.toString())).use { ic ->
                    while (ic.moveToNext()) sIds.add(ic.getLong(0))
                }
                list.add(PlaylistInfo(pid, c.getString(1), sIds))
            }
        }
        return list
    }

    fun createPlaylist(name: String) {
        writableDatabase.insert("playlists", null, ContentValues().apply { put("name", name.ifBlank { "My Playlist" }) })
    }

    fun deletePlaylist(id: Long) {
        writableDatabase.delete("playlist_items", "playlist_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("playlists", "id = ?", arrayOf(id.toString()))
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        writableDatabase.insertWithOnConflict("playlist_items", null, ContentValues().apply {
            put("playlist_id", playlistId); put("song_id", songId); put("sort_order", System.currentTimeMillis().toInt())
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        writableDatabase.delete("playlist_items", "playlist_id = ? AND song_id = ?", arrayOf(playlistId.toString(), songId.toString()))
    }
}

private object AudioSynth {
    fun playClick(accent: Boolean) {
        val sr = 22050
        val count = (sr * 0.045).toInt()
        val pcm = ShortArray(count)
        val freq = if (accent) 1320.0 else 880.0
        for (i in 0 until count) {
            val env = exp(-i / (count * 0.25))
            pcm[i] = (sin(2.0 * PI * freq * i / sr) * env * 24000).toInt().toShort()
        }
        playPcm(pcm, sr)
    }

    fun playChord(freqs: List<Double>) {
        if (freqs.isEmpty()) return
        val sr = 22050
        val count = (sr * 0.85).toInt()
        val pcm = ShortArray(count)
        for (i in 0 until count) {
            var sum = 0.0
            freqs.forEachIndexed { idx, f ->
                val delaySamples = idx * 420 // natural downward strum stagger
                if (i >= delaySamples) {
                    val t = i - delaySamples
                    val env = exp(-t / (sr * 0.35))
                    sum += (sin(2.0 * PI * f * t / sr) + 0.35 * sin(4.0 * PI * f * t / sr)) * env
                }
            }
            pcm[i] = ((sum / freqs.size.coerceAtLeast(1)) * 18000).toInt().coerceIn(-32767, 32767).toShort()
        }
        playPcm(pcm, sr)
    }

    private fun playPcm(pcm: ShortArray, sampleRate: Int) {
        Thread {
            runCatching {
                val track = AudioTrack(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                    AudioFormat.Builder().setSampleRate(sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                    pcm.size * 2,
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE
                )
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((pcm.size * 1000L) / sampleRate + 60)
                track.stop()
                track.release()
            }
        }.start()
    }
}

@Composable
private fun GuitarSongbookRoot() {
    val context = LocalContext.current
    val db = remember { SongbookDbHelper(context) }
    val scope = rememberCoroutineScope()

    var darkTheme by remember { mutableStateOf(true) }
    var tab by remember { mutableStateOf(AppTab.HOME) }
    var morePage by remember { mutableStateOf(MoreSubPage.PLAYLISTS) }

    var songs by remember { mutableStateOf(db.getAllSongs()) }
    var favIds by remember { mutableStateOf(db.getFavoriteIds()) }
    var recentIds by remember { mutableStateOf(db.getRecentIds()) }
    var playlists by remember { mutableStateOf(db.getPlaylists()) }

    var activeSong by remember { mutableStateOf<SongEntry?>(null) }
    var selectedChordPopup by remember { mutableStateOf<ChordShape?>(null) }
    var leftHanded by remember { mutableStateOf(false) }

    fun refreshDb() {
        songs = db.getAllSongs()
        favIds = db.getFavoriteIds()
        recentIds = db.getRecentIds()
        playlists = db.getPlaylists()
    }

    val colors = if (darkTheme) darkColorScheme(
        primary = Color(0xFFF59E0B), secondary = Color(0xFF10B981),
        background = Color(0xFF0A0C10), surface = Color(0xFF131720), surfaceVariant = Color(0xFF1C2230),
        onBackground = Color(0xFFF1F5F9), onSurface = Color(0xFFF1F5F9)
    ) else lightColorScheme(primary = Color(0xFFD97706), secondary = Color(0xFF059669))

    MaterialTheme(colorScheme = colors) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (activeSong != null) {
                SongPlayerScreen(
                    song = activeSong!!,
                    isFav = favIds.contains(activeSong!!.id),
                    playlists = playlists,
                    leftHanded = leftHanded,
                    onBack = { activeSong = null },
                    onToggleFav = { db.toggleFavorite(activeSong!!.id); refreshDb() },
                    onChordTap = { selectedChordPopup = MusicTheory.findChord(it) },
                    onAddToPlaylist = { pid -> db.addSongToPlaylist(pid, activeSong!!.id); refreshDb() },
                    onEditSong = {
                        morePage = MoreSubPage.EDITOR
                        tab = AppTab.MORE
                        activeSong = null
                    }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Box(modifier = Modifier.weight(1f)) {
                        when (tab) {
                            AppTab.HOME -> HomeDashboardScreen(
                                songs = songs, favIds = favIds, recentIds = recentIds,
                                onOpenSong = { s -> db.recordPlayed(s.id); refreshDb(); activeSong = s },
                                onGoTab = { tab = it },
                                onGoMore = { mp -> morePage = mp; tab = AppTab.MORE }
                            )
                            AppTab.LIBRARY -> SongLibraryScreen(
                                songs = songs, favIds = favIds,
                                onOpenSong = { s -> db.recordPlayed(s.id); refreshDb(); activeSong = s },
                                onToggleFav = { db.toggleFavorite(it); refreshDb() }
                            )
                            AppTab.CHORDS -> ChordLibraryScreen(leftHanded = leftHanded, onToggleHanded = { leftHanded = !leftHanded })
                            AppTab.TOOLS -> GuitarToolsScreen()
                            AppTab.MORE -> MoreSectionScreen(
                                page = morePage,
                                onSelectPage = { morePage = it },
                                songs = songs,
                                playlists = playlists,
                                darkTheme = darkTheme,
                                leftHanded = leftHanded,
                                onToggleDark = { darkTheme = !darkTheme },
                                onToggleLeftHanded = { leftHanded = !leftHanded },
                                onCreatePlaylist = { db.createPlaylist(it); refreshDb() },
                                onDeletePlaylist = { db.deletePlaylist(it); refreshDb() },
                                onRemoveFromPlaylist = { p, s -> db.removeSongFromPlaylist(p, s); refreshDb() },
                                onOpenSong = { s -> db.recordPlayed(s.id); refreshDb(); activeSong = s },
                                onSaveSong = { entry ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { db.upsertSong(entry) }
                                        refreshDb()
                                        tab = AppTab.LIBRARY
                                    }
                                },
                                onDeleteSong = { id -> db.deleteSong(id); refreshDb() }
                            )
                        }
                    }

                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppTab.entries.forEach { t ->
                                val selected = tab == t
                                Surface(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).clickable { tab = t },
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent,
                                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else Color(0xFF2B3242)),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                        Text(t.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            selectedChordPopup?.let { chord ->
                AlertDialog(
                    onDismissRequest = { selectedChordPopup = null },
                    confirmButton = { TextButton(onClick = { selectedChordPopup = null }) { Text("Close") } },
                    dismissButton = {
                        TextButton(onClick = { AudioSynth.playChord(MusicTheory.fretsToFrequencies(chord.frets)) }) { Text("Play Chord") }
                    },
                    title = { Text("${chord.name} (${chord.category})") },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Difficulty: ${chord.difficulty} • ${if (leftHanded) "Left-Handed" else "Right-Handed"}", fontSize = 12.sp)
                            FretboardDiagram(chord = chord, leftHanded = leftHanded)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeDashboardScreen(
    songs: List<SongEntry>, favIds: Set<Long>, recentIds: List<Long>,
    onOpenSong: (SongEntry) -> Unit, onGoTab: (AppTab) -> Unit, onGoMore: (MoreSubPage) -> Unit
) {
    val recentSongs = recentIds.mapNotNull { id -> songs.firstOrNull { it.id == id } }
    val favSongs = songs.filter { favIds.contains(it.id) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("ADIE GUITAR SONGBOOK", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("${songs.size} Offline Songs • 100% Local SQLite", fontSize = 11.sp, color = Color(0xFF94A3B8))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickTile("All Songs", "${songs.size} tracks", Modifier.weight(1f)) { onGoTab(AppTab.LIBRARY) }
                QuickTile("Chord Library", "${MusicTheory.chordDatabase.size} shapes", Modifier.weight(1f)) { onGoTab(AppTab.CHORDS) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickTile("Tuner & Metro", "Mic Pitch + BPM", Modifier.weight(1f)) { onGoTab(AppTab.TOOLS) }
                QuickTile("Practice Mode", "Loops & Training", Modifier.weight(1f)) { onGoMore(MoreSubPage.PRACTICE) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickTile("My Playlists", "Custom sets", Modifier.weight(1f)) { onGoMore(MoreSubPage.PLAYLISTS) }
                QuickTile("Import / Create", "TXT, ChordPro", Modifier.weight(1f)) { onGoMore(MoreSubPage.EDITOR) }
            }
        }
        if (recentSongs.isNotEmpty()) {
            item { Text("RECENTLY PLAYED", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary) }
            items(recentSongs.take(4)) { s -> SongRowCard(s, favIds.contains(s.id), { onOpenSong(s) }, {}) }
        }
        if (favSongs.isNotEmpty()) {
            item { Text("FAVORITE SONGS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            items(favSongs.take(4)) { s -> SongRowCard(s, true, { onOpenSong(s) }, {}) }
        }
        item { Text("POPULAR & RECOMMENDED", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
        items(songs.take(6)) { s -> SongRowCard(s, favIds.contains(s.id), { onOpenSong(s) }, {}) }
    }
}

@Composable
private fun SongLibraryScreen(songs: List<SongEntry>, favIds: Set<Long>, onOpenSong: (SongEntry) -> Unit, onToggleFav: (Long) -> Unit) {
    var query by remember { mutableStateOf("") }
    var genreFilter by remember { mutableStateOf("All") }
    var diffFilter by remember { mutableStateOf("All") }

    val filtered = songs.filter { s ->
        val q = query.trim()
        val matchQ = q.isEmpty() || s.title.contains(q, true) || s.artist.contains(q, true) ||
            s.lyricsChordPro.contains(q, true) || s.genre.contains(q, true) || s.key.equals(q, true)
        val matchG = genreFilter == "All" || s.genre.contains(genreFilter, true) || s.language.equals(genreFilter, true)
        val matchD = diffFilter == "All" || s.difficulty.equals(diffFilter, true)
        matchQ && matchG && matchD
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(query, { query = it }, label = { Text("Search title, artist, lyrics, chord, key...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All", "Filipino", "English", "Worship", "Folk").forEach { g ->
                FilterChip(selected = genreFilter == g, onClick = { genreFilter = g }, label = { Text(g, fontSize = 11.sp) })
            }
            listOf("Beginner", "Intermediate").forEach { d ->
                FilterChip(selected = diffFilter == d, onClick = { diffFilter = if (diffFilter == d) "All" else d }, label = { Text(d, fontSize = 11.sp) })
            }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.id }) { s ->
                SongRowCard(s, favIds.contains(s.id), { onOpenSong(s) }, { onToggleFav(s.id) })
            }
        }
    }
}

@Composable
private fun SongPlayerScreen(
    song: SongEntry, isFav: Boolean, playlists: List<PlaylistInfo>, leftHanded: Boolean,
    onBack: () -> Unit, onToggleFav: () -> Unit, onChordTap: (String) -> Unit,
    onAddToPlaylist: (Long) -> Unit, onEditSong: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var transpose by remember(song.id) { mutableIntStateOf(0) }
    var capo by remember(song.id) { mutableIntStateOf(song.capo) }
    var fontSize by remember { mutableFloatStateOf(16f) }
    var autoScroll by remember { mutableStateOf(false) }
    var scrollSpeed by remember { mutableFloatStateOf(2f) }
    var keepScreenOn by remember { mutableStateOf(true) }
    var fullScreen by remember { mutableStateOf(false) }
    var showPlaylistPick by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    val mediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                MediaPlayer().apply {
                    setDataSource(context, uri)
                    prepare()
                    start()
                }
            }
        }
    }

    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(autoScroll, scrollSpeed) {
        while (autoScroll && isActive) {
            scrollState.scrollTo((scrollState.value + scrollSpeed.toInt().coerceAtLeast(1)).coerceAtMost(scrollState.maxValue))
            delay(45)
        }
    }

    val effectiveSemitones = transpose - capo
    val displayKey = MusicTheory.transposeKey(song.key, transpose)

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        if (!fullScreen) {
            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("< Back") }
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${song.artist} • Key: $displayKey • Capo: $capo • ${song.bpm} BPM", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onToggleFav) { Text(if (isFav) "★" else "☆", fontSize = 18.sp) }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = false, onClick = { transpose-- }, label = { Text("Key -1") })
                FilterChip(selected = false, onClick = { transpose++ }, label = { Text("Key +1") })
                FilterChip(selected = capo > 0, onClick = { capo = (capo + 1) % 10 }, label = { Text("Capo $capo") })
                FilterChip(selected = autoScroll, onClick = { autoScroll = !autoScroll }, label = { Text(if (autoScroll) "Scroll ON" else "AutoScroll") })
                FilterChip(selected = false, onClick = { fontSize = if (fontSize >= 22f) 14f else fontSize + 2f }, label = { Text("Size ${fontSize.toInt()}") })
                FilterChip(selected = false, onClick = { showPlaylistPick = true }, label = { Text("+Playlist") })
                FilterChip(selected = false, onClick = { mediaLauncher.launch(arrayOf("audio/*")) }, label = { Text("Play Audio") })
                FilterChip(selected = false, onClick = { fullScreen = true }, label = { Text("Full") })
            }
            Text("Strum: ${song.strumPattern} • ${song.attribution}", fontSize = 11.sp, color = Color(0xFF94A3B8), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        } else {
            Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { fullScreen = false }) { Text("Exit Full Screen") }
            }
        }

        Column(modifier = Modifier.weight(1f).verticalScroll(scrollState).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            song.lyricsChordPro.lines().forEach { rawLine ->
                if (rawLine.startsWith("[") && rawLine.endsWith("]") && !rawLine.drop(1).dropLast(1).contains("]")) {
                    Text(rawLine, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                } else {
                    ChordAlignedLyricLine(rawLine, effectiveSemitones, fontSize, onChordTap)
                }
            }
        }
    }

    if (showPlaylistPick) {
        AlertDialog(
            onDismissRequest = { showPlaylistPick = false },
            confirmButton = { TextButton(onClick = { showPlaylistPick = false }) { Text("Close") } },
            title = { Text("Add to Playlist") },
            text = {
                Column {
                    if (playlists.isEmpty()) Text("Create a playlist first in More → Playlists.")
                    playlists.forEach { pl ->
                        TextButton(onClick = { onAddToPlaylist(pl.id); showPlaylistPick = false }) { Text("${pl.name} (${pl.songIds.size})") }
                    }
                }
            }
        )
    }
}

@Composable
private fun ChordAlignedLyricLine(line: String, semitones: Int, fontSize: Float, onChordTap: (String) -> Unit) {
    // Parse segments of (optional chord, lyric text) so each chord sits above its exact syllable
    val tokens = remember(line, semitones) {
        val out = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i < line.length) {
            if (line[i] == '[') {
                val end = line.indexOf(']', i + 1)
                if (end > i) {
                    val chord = MusicTheory.transposeChord(line.substring(i + 1, end), semitones)
                    val nextOpen = line.indexOf('[', end + 1)
                    val text = if (nextOpen == -1) line.substring(end + 1) else line.substring(end + 1, nextOpen)
                    out.add(chord to text)
                    i = if (nextOpen == -1) line.length else nextOpen
                    continue
                }
            }
            val nextOpen = line.indexOf('[', i)
            val text = if (nextOpen == -1) line.substring(i) else line.substring(i, nextOpen)
            out.add("" to text)
            i = if (nextOpen == -1) line.length else nextOpen
        }
        out
    }

    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
        tokens.forEach { (chord, lyric) ->
            Column {
                if (chord.isNotEmpty()) {
                    Text(
                        text = "$chord ",
                        color = Color(0xFFF59E0B),
                        fontWeight = FontWeight.Bold,
                        fontSize = (fontSize - 1f).sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.clickable { onChordTap(chord) }
                    )
                } else {
                    Text(" ", fontSize = (fontSize - 1f).sp)
                }
                Text(lyric, fontSize = fontSize.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun ChordLibraryScreen(leftHanded: Boolean, onToggleHanded: () -> Unit) {
    var cat by remember { mutableStateOf("All") }
    var selected by remember { mutableStateOf(MusicTheory.chordDatabase.first()) }
    val cats = listOf("All", "Major", "Minor", "7th", "Maj7", "m7", "Sus/Add", "Slash", "Dim/Aug", "Power", "Barre")
    val itemsList = MusicTheory.chordDatabase.filter { cat == "All" || it.category == cat }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("CHORD LIBRARY", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            FilterChip(selected = leftHanded, onClick = onToggleHanded, label = { Text(if (leftHanded) "Left-Handed" else "Right-Handed", fontSize = 11.sp) })
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${selected.name} (${selected.category} • ${selected.difficulty})", fontWeight = FontWeight.Bold)
                FretboardDiagram(selected, leftHanded)
                Button(onClick = { AudioSynth.playChord(MusicTheory.fretsToFrequencies(selected.frets)) }) { Text("Play Chord Sound") }
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cats.forEach { c -> FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c, fontSize = 11.sp) }) }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(itemsList.chunked(4)) { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { ch ->
                        OutlinedButton(onClick = { selected = ch }, modifier = Modifier.weight(1f)) {
                            Text(ch.name, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FretboardDiagram(chord: ChordShape, leftHanded: Boolean) {
    val frets = if (leftHanded) chord.frets.reversed() else chord.frets
    val fingers = if (leftHanded) chord.fingers.reversed() else chord.fingers
    val minFret = frets.filter { it > 0 }.minOrNull() ?: 1
    val baseFret = if (minFret > 3) minFret else 1

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (baseFret > 1) Text("Fret $baseFret", fontSize = 11.sp, color = Color(0xFFF59E0B))
        Row(modifier = Modifier.width(190.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            frets.forEach { f -> Text(if (f < 0) "X" else if (f == 0) "O" else " ", fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
        }
        Canvas(modifier = Modifier.width(190.dp).height(130.dp)) {
            val cols = 5f
            val rows = 4f
            val dx = size.width / cols
            val dy = size.height / rows
            for (s in 0..5) drawLine(Color.Gray, Offset(s * dx, 0f), Offset(s * dx, size.height), 2.5f)
            for (r in 0..4) drawLine(Color.LightGray, Offset(0f, r * dy), Offset(size.width, r * dy), if (r == 0 && baseFret == 1) 6f else 2f)
            frets.forEachIndexed { s, f ->
                val rel = f - baseFret + 1
                if (f > 0 && rel in 1..4) {
                    drawCircle(Color(0xFFF59E0B), 12f, Offset(s * dx, (rel - 0.5f) * dy))
                }
            }
        }
        Row(modifier = Modifier.width(190.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            fingers.forEach { fg -> Text(if (fg > 0) "$fg" else "-", fontSize = 11.sp, color = Color(0xFF94A3B8)) }
        }
    }
}

@Composable
private fun GuitarToolsScreen() {
    val context = LocalContext.current
    var micGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }

    var tunerRunning by remember { mutableStateOf(false) }
    var detectedHz by remember { mutableDoubleStateOf(0.0) }
    var detectedString by remember { mutableStateOf("Pluck a string...") }
    var centsOff by remember { mutableDoubleStateOf(0.0) }
    var tuningPreset by remember { mutableStateOf("Standard") }

    val tunings = mapOf(
        "Standard" to listOf("E2" to 82.41, "A2" to 110.0, "D3" to 146.83, "G3" to 196.0, "B3" to 246.94, "E4" to 329.63),
        "Drop D" to listOf("D2" to 73.42, "A2" to 110.0, "D3" to 146.83, "G3" to 196.0, "B3" to 246.94, "E4" to 329.63),
        "Half-Down" to listOf("Eb2" to 77.78, "Ab2" to 103.83, "Db3" to 138.59, "Gb3" to 185.0, "Bb3" to 233.08, "Eb4" to 311.13),
        "Open G" to listOf("D2" to 73.42, "G2" to 98.0, "D3" to 146.83, "G3" to 196.0, "B3" to 246.94, "D4" to 293.66)
    )

    LaunchedEffect(tunerRunning, micGranted, tuningPreset) {
        if (!tunerRunning || !micGranted) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val sr = 44100
            val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(8192)
            val rec = runCatching {
                @Suppress("MissingPermission")
                AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf)
            }.getOrNull() ?: return@withContext
            val buf = ShortArray(4096)
            try {
                rec.startRecording()
                while (isActive && tunerRunning) {
                    val read = rec.read(buf, 0, buf.size)
                    if (read > 1024) {
                        val freq = estimatePitchHz(buf, read, sr)
                        if (freq in 60.0..420.0) {
                            val list = tunings[tuningPreset] ?: tunings["Standard"]!!
                            val nearest = list.minByOrNull { abs(1200.0 * ln(freq / it.second) / ln(2.0)) }!!
                            val cents = 1200.0 * ln(freq / nearest.second) / ln(2.0)
                            detectedHz = freq
                            detectedString = nearest.first
                            centsOff = cents
                        }
                    }
                }
            } finally {
                runCatching { rec.stop() }
                rec.release()
            }
        }
    }

    // Metronome state
    var bpm by remember { mutableIntStateOf(100) }
    var metroRunning by remember { mutableStateOf(false) }
    var beatsPerBar by remember { mutableIntStateOf(4) }
    var currentBeat by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(metroRunning, bpm, beatsPerBar) {
        var b = 0
        while (metroRunning && isActive) {
            currentBeat = (b % beatsPerBar) + 1
            AudioSynth.playClick(currentBeat == 1)
            b++
            delay((60000L / bpm.coerceIn(40, 220)))
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MICROPHONE GUITAR TUNER (OFFLINE)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tunings.keys.forEach { k -> FilterChip(selected = tuningPreset == k, onClick = { tuningPreset = k }, label = { Text(k, fontSize = 11.sp) }) }
                    }
                    Text(detectedString, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    val tuneMsg = when {
                        detectedHz == 0.0 -> "Waiting for guitar note..."
                        abs(centsOff) < 6.0 -> "IN TUNE (${String.format("%.1f", detectedHz)} Hz)"
                        centsOff < 0 -> "FLAT ${abs(centsOff).toInt()}c — Tighten Peg"
                        else -> "SHARP +${centsOff.toInt()}c — Loosen Peg"
                    }
                    Text(tuneMsg, color = if (abs(centsOff) < 6.0 && detectedHz > 0) Color(0xFF10B981) else Color(0xFFF59E0B), fontSize = 13.sp)
                    if (!micGranted) {
                        Button(onClick = { micPerm.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Grant Microphone Permission") }
                    } else {
                        Button(onClick = { tunerRunning = !tunerRunning }) { Text(if (tunerRunning) "Stop Tuner" else "Start Real-Time Tuner") }
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("OFFLINE METRONOME ($bpm BPM • $beatsPerBar/4)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in 1..beatsPerBar) {
                            Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(if (metroRunning && currentBeat == i) Color(0xFF10B981) else Color(0xFF283040)))
                        }
                    }
                    Slider(value = bpm.toFloat(), onValueChange = { bpm = it.toInt() }, valueRange = 40f..220f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 4, 6).forEach { sig -> FilterChip(selected = beatsPerBar == sig, onClick = { beatsPerBar = sig }, label = { Text("$sig/4") }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { metroRunning = !metroRunning }, modifier = Modifier.weight(1f)) { Text(if (metroRunning) "Stop" else "Start") }
                        OutlinedButton(onClick = {
                            val now = System.currentTimeMillis()
                            if (lastTapMs in (now - 2000)..(now - 200)) {
                                bpm = (60000L / (now - lastTapMs)).toInt().coerceIn(40, 220)
                            }
                            lastTapMs = now
                        }, modifier = Modifier.weight(1f)) { Text("Tap Tempo") }
                    }
                }
            }
        }
    }
}

private fun estimatePitchHz(samples: ShortArray, len: Int, sampleRate: Int): Double {
    var rms = 0.0
    for (i in 0 until len) rms += samples[i].toDouble() * samples[i]
    rms = sqrt(rms / len)
    if (rms < 160.0) return 0.0

    val minLag = sampleRate / 420
    val maxLag = (sampleRate / 65).coerceAtMost(len / 2)
    var bestLag = -1
    var bestCorr = 0.0
    for (lag in minLag..maxLag) {
        var num = 0.0
        var den = 0.0
        for (i in 0 until (len - lag) step 2) {
            val a = samples[i].toDouble()
            val b = samples[i + lag].toDouble()
            num += a * b
            den += a * a + b * b
        }
        val corr = if (den > 0) (2.0 * num) / den else 0.0
        if (corr > bestCorr) { bestCorr = corr; bestLag = lag }
    }
    return if (bestCorr > 0.45 && bestLag > 0) sampleRate.toDouble() / bestLag else 0.0
}

@Composable
private fun MoreSectionScreen(
    page: MoreSubPage, onSelectPage: (MoreSubPage) -> Unit,
    songs: List<SongEntry>, playlists: List<PlaylistInfo>,
    darkTheme: Boolean, leftHanded: Boolean,
    onToggleDark: () -> Unit, onToggleLeftHanded: () -> Unit,
    onCreatePlaylist: (String) -> Unit, onDeletePlaylist: (Long) -> Unit,
    onRemoveFromPlaylist: (Long, Long) -> Unit, onOpenSong: (SongEntry) -> Unit,
    onSaveSong: (SongEntry) -> Unit, onDeleteSong: (Long) -> Unit
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MoreSubPage.entries.forEach { mp -> FilterChip(selected = page == mp, onClick = { onSelectPage(mp) }, label = { Text(mp.label, fontSize = 11.sp) }) }
        }

        when (page) {
            MoreSubPage.PLAYLISTS -> {
                var plName by remember { mutableStateOf("") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(plName, { plName = it }, label = { Text("New Playlist Name") }, modifier = Modifier.weight(1f))
                    Button(onClick = { onCreatePlaylist(plName); plName = "" }) { Text("Create") }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${pl.name} (${pl.songIds.size})", fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { onDeletePlaylist(pl.id) }) { Text("Delete") }
                                }
                                pl.songIds.mapNotNull { id -> songs.firstOrNull { it.id == id } }.forEach { s ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(s.title, modifier = Modifier.clickable { onOpenSong(s) })
                                        Text("Remove", color = Color(0xFFEF4444), modifier = Modifier.clickable { onRemoveFromPlaylist(pl.id, s.id) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            MoreSubPage.PRACTICE -> {
                var timerSec by remember { mutableIntStateOf(0) }
                var running by remember { mutableStateOf(false) }
                var strumStep by remember { mutableIntStateOf(0) }
                val pattern = listOf("D", "-", "D", "U", "-", "U", "D", "U")
                LaunchedEffect(running) {
                    while (running && isActive) {
                        delay(420)
                        strumStep = (strumStep + 1) % pattern.size
                        if (strumStep % 2 == 0) timerSec++
                    }
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("ANIMATED STRUMMING & CHORD TRAINER", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pattern.forEachIndexed { idx, p ->
                                Surface(color = if (running && strumStep == idx) Color(0xFFF59E0B) else Color(0xFF1F2937), shape = RoundedCornerShape(6.dp)) {
                                    Text(if (p == "D") "↓D" else if (p == "U") "↑U" else "•", modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text("Session Timer: ${timerSec}s", fontFamily = FontFamily.Monospace)
                        Button(onClick = { running = !running }) { Text(if (running) "Pause Practice" else "Start Practice Loop") }
                    }
                }
            }
            MoreSubPage.LESSONS -> {
                val lessons = listOf(
                    "1. Open Chords & Finger Arching" to "Curve your fingers so only fingertips touch the strings—keeps adjacent open strings ringing cleanly.",
                    "2. Clean Chord Transitions" to "Keep an anchor finger planted when moving C -> Am or G -> Em, and practice at 60 BPM.",
                    "3. Barre Chord Strength (F / Bm)" to "Roll your index finger slightly onto its bony side and pull lightly from your shoulder, not just thumb squeeze.",
                    "4. Strumming Dynamics (4/4 & 3/4)" to "Keep your strumming wrist moving steadily down-up like a pendulum even on missed beats."
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lessons) { (t, body) ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(t, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(body, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            MoreSubPage.EDITOR -> {
                var title by remember { mutableStateOf("") }
                var artist by remember { mutableStateOf("") }
                var key by remember { mutableStateOf("G") }
                var bpm by remember { mutableStateOf("90") }
                var body by remember { mutableStateOf("[Verse 1]\n[G]Sample lyric [D]line here\n[Em]Add chords in [C]brackets") }
                val txtImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()?.let { raw ->
                                body = raw
                                if (title.isBlank()) title = uri.lastPathSegment?.substringAfterLast("/")?.substringBeforeLast(".") ?: "Imported Song"
                            }
                        }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { txtImporter.launch(arrayOf("text/*", "*/*")) }) { Text("Import TXT / ChordPro") }
                            Button(onClick = {
                                if (title.isNotBlank()) {
                                    onSaveSong(SongEntry(0, title, artist.ifBlank { "Custom" }, "User Imported", "Custom", "2026", key, bpm.toIntOrNull() ?: 90, "Beginner", "Standard", 0, "D-DU-UDU", body, "User song", "User Provided", true))
                                }
                            }) { Text("Save Offline Song") }
                        }
                    }
                    item { OutlinedTextField(title, { title = it }, label = { Text("Song Title") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(artist, { artist = it }, label = { Text("Artist") }, modifier = Modifier.fillMaxWidth()) }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(key, { key = it }, label = { Text("Key") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(bpm, { bpm = it }, label = { Text("BPM") }, modifier = Modifier.weight(1f))
                        }
                    }
                    item { OutlinedTextField(body, { body = it }, label = { Text("ChordPro Lyrics ([G]word)") }, modifier = Modifier.fillMaxWidth().height(200.dp)) }
                }
            }
            MoreSubPage.SETTINGS -> {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Dark Studio Theme")
                            Switch(checked = darkTheme, onCheckedChange = { onToggleDark() })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Left-Handed Fretboard Diagrams")
                            Switch(checked = leftHanded, onCheckedChange = { onToggleLeftHanded() })
                        }
                        Text("100% Offline Mode Active • No Internet Required", fontSize = 12.sp, color = Color(0xFF10B981))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTile(title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier = modifier.clickable { onClick() }) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(sub, fontSize = 11.sp, color = Color(0xFF94A3B8))
        }
    }
}

@Composable
private fun SongRowCard(song: SongEntry, isFav: Boolean, onOpen: () -> Unit, onToggleFav: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onOpen() }) {
        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(song.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("${song.artist} • Key ${song.key} • ${song.difficulty} • ${song.genre}", fontSize = 11.sp, color = Color(0xFF94A3B8))
            }
            Text(if (isFav) "★" else "☆", fontSize = 18.sp, modifier = Modifier.clickable { onToggleFav() }.padding(6.dp))
        }
    }
}