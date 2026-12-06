package com.adie.guitarsongbook

import android.Manifest
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.media.*
import android.net.Uri
import android.os.Bundle
import android.view.Window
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.parseColor("#080A0F")
        window.navigationBarColor = android.graphics.Color.parseColor("#0D111A")
        setContent { GuitarSongbookRoot() }
    }
}

private enum class AppTab(val label: String) {
    HOME("Home"), LIBRARY("Songs"), CHORDS("Chords"), TOOLS("Tools"), MORE("Studio")
}

private enum class MoreSubPage(val label: String) {
    PLAYLISTS("Playlists"), PRACTICE("Practice"), LESSONS("Lessons"), EDITOR("Smart Import"), SETTINGS("Settings")
}

private data class SongEntry(
    val id: Long, val title: String, val artist: String, val genre: String,
    val language: String, val key: String, val bpm: Int, val difficulty: String,
    val capo: Int, val strum: String, val lyrics: String, val attribution: String
)

private data class OnlineSearchResult(
    val title: String, val artist: String, val genre: String, val plainLyrics: String
)

private data class ChordShape(
    val name: String, val cat: String, val frets: List<Int>, val fingers: List<Int>, val diff: String
)

private data class PlaylistInfo(val id: Long, val name: String, val songIds: List<Long>)

private object MusicTheory {
    private val sharps = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val idxMap = mapOf(
        "C" to 0, "B#" to 0, "C#" to 1, "Db" to 1, "D" to 2, "D#" to 3, "Eb" to 3,
        "E" to 4, "Fb" to 4, "F" to 5, "E#" to 5, "F#" to 6, "Gb" to 6, "G" to 7,
        "G#" to 8, "Ab" to 8, "A" to 9, "A#" to 10, "Bb" to 10, "B" to 11, "Cb" to 11
    )
    private val openMidi = listOf(40, 45, 50, 55, 59, 64)
    private val chordRx = Regex("^[A-G](#|b)?(m|maj|min|dim|aug|sus|add)?[0-9]*(/[A-G](#|b)?)?$")

    fun transposeChord(chord: String, semi: Int): String {
        if (semi == 0) return chord
        val p = chord.split("/", limit = 2)
        val m = shiftRoot(p[0], semi)
        return if (p.size == 2) "$m/${shiftRoot(p[1], semi)}" else m
    }

    private fun shiftRoot(tok: String, semi: Int): String {
        if (tok.isEmpty()) return tok
        val rl = if (tok.length >= 2 && (tok[1] == '#' || tok[1] == 'b')) 2 else 1
        val idx = idxMap[tok.take(rl)] ?: return tok
        return sharps[((idx + semi) % 12 + 12) % 12] + tok.drop(rl)
    }

    fun transposeKey(k: String, semi: Int) = shiftRoot(k, semi)

    fun freqs(frets: List<Int>): List<Double> = frets.mapIndexedNotNull { i, f ->
        if (f < 0) null else 440.0 * 2.0.pow(((openMidi[i] + f) - 69) / 12.0)
    }

    fun convertOverLyricToChordPro(raw: String): Pair<String, String> {
        if (raw.contains("[") && raw.contains("]")) {
            val k = Regex("\\[([A-G][^\\]]*)\\]").find(raw)?.groupValues?.get(1) ?: "G"
            return raw to k
        }
        val lines = raw.lines()
        val out = mutableListOf<String>()
        var key = "G"
        var gotKey = false
        var i = 0
        while (i < lines.size) {
            val cur = lines[i]
            val nxt = if (i + 1 < lines.size) lines[i + 1] else ""
            if (isChordLine(cur) && nxt.isNotBlank() && !isChordLine(nxt)) {
                val matches = Regex("\\S+").findAll(cur).toList().reversed()
                val sb = StringBuilder(nxt)
                for (m in matches) {
                    while (sb.length < m.range.first) sb.append(' ')
                    sb.insert(m.range.first, "[${m.value}]")
                }
                if (!gotKey) {
                    cur.trim().split(Regex("\\s+")).firstOrNull()?.let { if (chordRx.matches(it)) { key = it; gotKey = true } }
                }
                out.add(sb.toString())
                i += 2
            } else if (isChordLine(cur)) {
                out.add(cur.trim().split(Regex("\\s+")).joinToString(" ") { "[$it]" })
                i++
            } else {
                out.add(cur)
                i++
            }
        }
        return out.joinToString("\n") to key
    }

    private fun isChordLine(s: String): Boolean {
        val t = s.trim()
        if (t.isEmpty()) return false
        val toks = t.split(Regex("\\s+"))
        val ok = toks.count { chordRx.matches(it) }
        if (ok == 0 || (toks.size == 1 && (t == "A" || t == "I"))) return false
        return ok * 100 / toks.size >= 70
    }

    val chords: List<ChordShape> = listOf(
        ChordShape("C", "Major", listOf(-1, 3, 2, 0, 1, 0), listOf(0, 3, 2, 0, 1, 0), "Beginner"),
        ChordShape("D", "Major", listOf(-1, -1, 0, 2, 3, 2), listOf(0, 0, 0, 1, 3, 2), "Beginner"),
        ChordShape("E", "Major", listOf(0, 2, 2, 1, 0, 0), listOf(0, 2, 3, 1, 0, 0), "Beginner"),
        ChordShape("F", "Major", listOf(1, 3, 3, 2, 1, 1), listOf(1, 3, 4, 2, 1, 1), "Intermediate"),
        ChordShape("G", "Major", listOf(3, 2, 0, 0, 0, 3), listOf(2, 1, 0, 0, 0, 3), "Beginner"),
        ChordShape("A", "Major", listOf(-1, 0, 2, 2, 2, 0), listOf(0, 0, 1, 2, 3, 0), "Beginner"),
        ChordShape("B", "Major", listOf(-1, 2, 4, 4, 4, 2), listOf(0, 1, 2, 3, 4, 1), "Intermediate"),
        ChordShape("Am", "Minor", listOf(-1, 0, 2, 2, 1, 0), listOf(0, 0, 2, 3, 1, 0), "Beginner"),
        ChordShape("Bm", "Minor", listOf(-1, 2, 4, 4, 3, 2), listOf(0, 1, 3, 4, 2, 1), "Intermediate"),
        ChordShape("Cm", "Minor", listOf(-1, 3, 5, 5, 4, 3), listOf(0, 1, 3, 4, 2, 1), "Intermediate"),
        ChordShape("Dm", "Minor", listOf(-1, -1, 0, 2, 3, 1), listOf(0, 0, 0, 2, 3, 1), "Beginner"),
        ChordShape("Em", "Minor", listOf(0, 2, 2, 0, 0, 0), listOf(0, 2, 3, 0, 0, 0), "Beginner"),
        ChordShape("Fm", "Minor", listOf(1, 3, 3, 1, 1, 1), listOf(1, 3, 4, 1, 1, 1), "Intermediate"),
        ChordShape("Gm", "Minor", listOf(3, 5, 5, 3, 3, 3), listOf(1, 3, 4, 1, 1, 1), "Intermediate"),
        ChordShape("A7", "7th", listOf(-1, 0, 2, 0, 2, 0), listOf(0, 0, 2, 0, 3, 0), "Beginner"),
        ChordShape("B7", "7th", listOf(-1, 2, 1, 2, 0, 2), listOf(0, 2, 1, 3, 0, 4), "Beginner"),
        ChordShape("C7", "7th", listOf(-1, 3, 2, 3, 1, 0), listOf(0, 3, 2, 4, 1, 0), "Beginner"),
        ChordShape("D7", "7th", listOf(-1, -1, 0, 2, 1, 2), listOf(0, 0, 0, 2, 1, 3), "Beginner"),
        ChordShape("E7", "7th", listOf(0, 2, 0, 1, 0, 0), listOf(0, 2, 0, 1, 0, 0), "Beginner"),
        ChordShape("F7", "7th", listOf(1, 3, 1, 2, 1, 1), listOf(1, 3, 1, 2, 1, 1), "Intermediate"),
        ChordShape("G7", "7th", listOf(3, 2, 0, 0, 0, 1), listOf(3, 2, 0, 0, 0, 1), "Beginner"),
        ChordShape("Amaj7", "Maj7", listOf(-1, 0, 2, 1, 2, 0), listOf(0, 0, 2, 1, 3, 0), "Beginner"),
        ChordShape("Cmaj7", "Maj7", listOf(-1, 3, 2, 0, 0, 0), listOf(0, 3, 2, 0, 0, 0), "Beginner"),
        ChordShape("Dmaj7", "Maj7", listOf(-1, -1, 0, 2, 2, 2), listOf(0, 0, 0, 1, 1, 1), "Beginner"),
        ChordShape("Fmaj7", "Maj7", listOf(-1, -1, 3, 2, 1, 0), listOf(0, 0, 3, 2, 1, 0), "Beginner"),
        ChordShape("Gmaj7", "Maj7", listOf(3, 2, 0, 0, 0, 2), listOf(2, 1, 0, 0, 0, 3), "Beginner"),
        ChordShape("Am7", "m7", listOf(-1, 0, 2, 0, 1, 0), listOf(0, 0, 2, 0, 1, 0), "Beginner"),
        ChordShape("Bm7", "m7", listOf(-1, 2, 4, 2, 3, 2), listOf(0, 1, 3, 1, 2, 1), "Intermediate"),
        ChordShape("Dm7", "m7", listOf(-1, -1, 0, 2, 1, 1), listOf(0, 0, 0, 2, 1, 1), "Beginner"),
        ChordShape("Em7", "m7", listOf(0, 2, 2, 0, 3, 0), listOf(0, 1, 2, 0, 3, 0), "Beginner"),
        ChordShape("Dsus2", "Sus/Add", listOf(-1, -1, 0, 2, 3, 0), listOf(0, 0, 0, 1, 3, 0), "Beginner"),
        ChordShape("Dsus4", "Sus/Add", listOf(-1, -1, 0, 2, 3, 3), listOf(0, 0, 0, 1, 2, 3), "Beginner"),
        ChordShape("Asus2", "Sus/Add", listOf(-1, 0, 2, 2, 0, 0), listOf(0, 0, 1, 2, 0, 0), "Beginner"),
        ChordShape("Cadd9", "Sus/Add", listOf(-1, 3, 2, 0, 3, 3), listOf(0, 2, 1, 0, 3, 4), "Beginner"),
        ChordShape("G/B", "Slash", listOf(-1, 2, 0, 0, 3, 3), listOf(0, 1, 0, 0, 3, 4), "Beginner"),
        ChordShape("D/F#", "Slash", listOf(2, 0, 0, 2, 3, 2), listOf(1, 0, 0, 2, 4, 3), "Intermediate"),
        ChordShape("C/G", "Slash", listOf(3, 3, 2, 0, 1, 0), listOf(3, 4, 2, 0, 1, 0), "Beginner"),
        ChordShape("Bdim", "Dim/Aug", listOf(-1, 2, 3, 4, 3, -1), listOf(0, 1, 2, 4, 3, 0), "Advanced"),
        ChordShape("Caug", "Dim/Aug", listOf(-1, 3, 2, 1, 1, 0), listOf(0, 4, 3, 1, 2, 0), "Advanced"),
        ChordShape("G5", "Power", listOf(3, 5, 5, -1, -1, -1), listOf(1, 3, 4, 0, 0, 0), "Beginner"),
        ChordShape("F#m", "Barre", listOf(2, 4, 4, 2, 2, 2), listOf(1, 3, 4, 1, 1, 1), "Intermediate"),
        ChordShape("C#m", "Barre", listOf(-1, 4, 6, 6, 5, 4), listOf(0, 1, 3, 4, 2, 1), "Intermediate"),
        ChordShape("Bb", "Barre", listOf(-1, 1, 3, 3, 3, 1), listOf(0, 1, 2, 3, 4, 1), "Intermediate")
    )

    fun findChord(name: String): ChordShape {
        chords.firstOrNull { it.name.equals(name, true) }?.let { return it }
        val rl = if (name.length >= 2 && (name[1] == '#' || name[1] == 'b')) 2 else 1
        val idx = idxMap[name.take(rl)] ?: 0
        val shift = (idx - 4 + 12) % 12
        val base = if (name.drop(rl).startsWith("m") && !name.drop(rl).startsWith("maj")) listOf(0, 2, 2, 0, 0, 0) else listOf(0, 2, 2, 1, 0, 0)
        return ChordShape(name, "Transposed", base.map { it + shift }, listOf(1, 3, 4, 2, 1, 1), "Intermediate")
    }
}

private class SongbookDbHelper(context: Context) : SQLiteOpenHelper(context, "adie_songbook_v3.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS songs (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, artist TEXT, genre TEXT, language TEXT, song_key TEXT, bpm INTEGER, difficulty TEXT, capo INTEGER, strum TEXT, lyrics TEXT, attribution TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS favorites (song_id INTEGER PRIMARY KEY)")
        db.execSQL("CREATE TABLE IF NOT EXISTS playlists (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS playlist_items (playlist_id INTEGER, song_id INTEGER, PRIMARY KEY(playlist_id, song_id))")
        db.execSQL("CREATE TABLE IF NOT EXISTS history (song_id INTEGER PRIMARY KEY, played_at INTEGER)")
        seedCatalog(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { seedCatalog(db) }

    private fun seedCatalog(db: SQLiteDatabase) {
        val rawRows = listOf(
            "Bahay Kubo~Filipino Folk~OPM / Folk~Filipino~C~96~Beginner~0~3/4 D-DU~[Verse 1]\\n[C]Bahay kubo, kahit [G7]munti\\nAng halaman doon ay [C]sari-sari\\n[F]Singkamas at [C]talong, sigaril[G7]yas at ma[C]ni\\n[C]Sitaw, bataw, pa[G7]ta[C]ni\\n\\n[Verse 2]\\n[C]Kundol, patola, [G7]upo't kalabasa\\nAt saka mayroon pang la[C]banos, mustasa\\n[F]Sibuyas, ka[C]matis, bawan[G7]g at lu[C]ya\\nSa paligid-ligid ay puno ng [G7]linga[C].~Public Domain",
            "Leron Leron Sinta~Filipino Folk~OPM / Folk~Filipino~G~112~Beginner~0~D-DU-UDU~[Verse]\\n[G]Leron Leron sinta, bu[D7]ko ng papaya\\nDala-dala'y buslo, sisid[G]lan ng sinta\\nPag[G7]dating sa dulo'y na[C]bali ang sanga\\n[G]Kapos kapalaran, hu[D7]manap ng i[G]ba~Public Domain",
            "Magtanim Ay Di Biro~Filipino Folk~OPM / Folk~Filipino~C~104~Beginner~0~D-DU-UDU~[Chorus]\\n[C]Magtanim ay di biro, magha[G7]pong nakayuko\\nDi naman makatayo, di na[C]man makaupo\\n[Verse]\\n[F]Braso ko'y namamanhid, bay[C]wang ko'y nangangawit\\n[G7]Binti ko'y namimitig sa pagka[C]babad sa tubig~Public Domain",
            "Sitsiritsit Alibangbang~Filipino Folk~OPM / Folk~Filipino~G~118~Beginner~0~D-U-D-U~[Chorus]\\n[G]Sitsiritsit, alibangbang, sa[D7]laginto't salagubang\\nAng babae sa lansangan, kung gu[G]miri'y parang tandang\\n[Verse]\\n[G]Santo Niño sa Pandacan, pu[D7]to seco sa tindahan\\nKung ayaw kang magpautang, uu[G]busin ka ng langgam~Public Domain",
            "Paruparong Bukid~Filipino Folk~OPM / Classic~Filipino~G~106~Beginner~0~3/4 Waltz~[Verse]\\n[G]Paruparong bukid na lilipad-lipad\\nSa gitna ng daan pa[D7]paga-pagaspas\\nIsang bara ang tapis, i[G]sang dangkal ang manggas\\nAng sa[D7]yang de kola, i[G]sang piyesa ang sayad~Public Domain",
            "Atin Cu Pung Singsing~Kapampangan Folk~OPM / Folk~Filipino~C~92~Beginner~0~3/4 Waltz~[Verse]\\n[C]Atin cu pung singsing, metung yang timpu[G7]can\\nAmana que iti qng indung ibatan\\n[F]Sancan queng sininup qng me[C]tung a caban\\nMewala ya iti ecu [G7]camalayan[C]~Public Domain",
            "Sarung Banggi~Potenciano Gregorio~OPM / Kundiman~Filipino~Am~80~Intermediate~0~3/4 Kundiman~[Verse]\\nSa[Am]rung banggi sa hig[E7]daan\\nNakadangog ako hinuni nin sarong [Am]gamgam\\nSa lu[A7]ba ko katoro[Dm]gan\\nBako kundi simong [Am]boses iyo palan[E7] [Am]~Public Domain",
            "Dandansoy~Visayan Folk~OPM / Folk~Filipino~C~88~Beginner~0~3/4 Waltz~[Verse]\\n[C]Dandansoy, bayaan ta [G7]ikaw\\nPauli ako sa Payaw\\nUgaling kung ikaw hi[C]dlawon\\nAng Payaw imo lang [G7]lantawon[C]~Public Domain",
            "Pamulinawen~Ilocano Folk~OPM / Folk~Filipino~G~100~Beginner~0~3/4 Waltz~[Verse]\\n[G]Pamulinawen, pusok imdengam [D7]man\\nToy umas-asug agrayo ita sa[G]diam\\nPanunotem man, inka paginta[D7]gan\\nToy agayat, agruknoy ita em[G]mam~Public Domain",
            "Si Felimon~Visayan Folk~OPM / Folk~Filipino~G~110~Beginner~0~D-DU-UDU~[Verse]\\n[G]Si Felimon, si Felimon, namasol sa kadagatan\\nNakakuha, nakakuha sang isda nga tam[D7]bakan\\nGibaligya, gibaligya sa merkado nga guba\\nAng halin pulos kura, igo lang sa [G]panuba~Public Domain",
            "Manang Biday~Ilocano Folk~OPM / Folk~Filipino~C~102~Beginner~0~3/4 Strum~[Verse]\\n[C]Manang Biday, ilukat mo [G7]man\\nTa bintana ikalumbabam\\nTa kitaem toy kinayawan\\nAy matayakon no dinak ka[C]asian~Public Domain",
            "Lupang Hinirang~Julian Felipe~Classic~Filipino~G~100~Intermediate~0~4/4 March~[Verse]\\n[G]Bayang magiliw, perlas ng silanga[D7]nan\\nAlab ng puso, sa dibdib mo'y bu[G]hay\\n[G]Lupang hinirang, duyan ka ng magi[C]ting\\nSa manlulupig, [G]di ka [D7]pasisi[G]il~Public Domain",
            "Amazing Grace~John Newton~Worship~English~G~72~Beginner~0~3/4 D-DU~[Verse 1]\\nA[G]mazing [G7]grace how [C]sweet the [G]sound\\nThat [G]saved a wretch like [D7]me\\nI [G]once was [G7]lost but [C]now am [G]found\\nWas [G]blind but [D7]now I [G]see~Public Domain",
            "Be Thou My Vision~Irish Traditional~Worship~English~D~82~Beginner~0~3/4 Strum~[Verse]\\n[D]Be Thou my Vision, O [G]Lord of my [D]heart\\n[A]Naught be all else to me, [G]save that Thou [A]art\\n[G]Thou my best [D]thought, by [Bm]day or by [G]night\\n[D]Waking or [G]sleeping, Thy [A]presence my [D]light~Public Domain",
            "What a Friend We Have in Jesus~Joseph Scriven~Worship~English~D~78~Beginner~3~D-DU-UDU~[Verse]\\n[D]What a friend we have in Jesus\\n[G]All our sins and griefs to [D]bear\\nWhat a privilege to carry\\n[A7]Everything to God in [D]prayer~Public Domain",
            "Holy Holy Holy~Reginald Heber~Worship~English~D~86~Beginner~0~4/4 Steady~[Verse]\\n[D]Holy, [Bm]holy, [A]holy! [D]Lord God Al[G]migh[D]ty!\\n[D]Early in the [A]morning our [E7]song shall rise to [A]Thee\\n[D]Holy, [Bm]holy, [A]holy! [D]Merciful and [G]migh[D]ty\\n[Bm]God in three [G]Persons, [A7]blessed Trini[D]ty~Public Domain",
            "Come Thou Fount~Robert Robinson~Worship~English~D~88~Beginner~0~3/4 Strum~[Verse]\\n[D]Come, Thou Fount of [A]every blessing\\n[G]Tune my heart to [A]sing Thy [D]grace\\n[D]Streams of mercy, [A]never ceasing\\n[G]Call for songs of [A]loudest [D]praise~Public Domain",
            "Blessed Assurance~Fanny Crosby~Worship~English~D~84~Beginner~0~3/4 Waltz~[Verse]\\n[D]Blessed assurance, [G]Jesus is [D]mine\\nO what a foretaste of [E7]glory di[A]vine\\n[D]Heir of salvation, [G]purchase of [D]God\\nBorn of His Spirit, [A7]washed in His [D]blood~Public Domain",
            "It Is Well With My Soul~Horatio Spafford~Worship~English~C~74~Beginner~0~D-DU-UDU~[Verse]\\nWhen [C]peace like a river at[G]tendeth my [C]way\\nWhen [Am]sorrows like [D7]sea billows [G]roll\\nWhat[C]ever my [F]lot, Thou hast [D7]taught me to [G]say\\nIt is [C]well, it is [F]well [G]with my [C]soul~Public Domain",
            "Joyful Joyful We Adore Thee~Henry van Dyke~Worship~English~G~104~Beginner~0~D-DU-UDU~[Verse]\\n[G]Joyful, joyful, [D]we adore Thee\\n[G]God of glory, [D]Lord of [G]love\\n[G]Hearts unfold like [D]flowers before Thee\\n[G]Opening to the [D]sun a[G]bove~Public Domain",
            "Silent Night~Franz Gruber~Worship~English~C~68~Beginner~0~6/8 Arpeggio~[Verse]\\n[C]Silent night, holy night\\n[G7]All is calm, [C]all is bright\\n[F]Round yon Virgin [C]Mother and Child\\n[F]Holy Infant so [C]tender and mild\\n[G7]Sleep in heavenly [C]peace~Public Domain",
            "Swing Low Sweet Chariot~Spiritual~Worship~English~D~88~Beginner~0~D-DU-UDU~[Chorus]\\n[D]Swing low, sweet [G]chari[D]ot\\nComing for to carry me [A7]home\\n[D]Swing low, sweet [G]chari[D]ot\\nComing for to [A7]carry me [D]home~Public Domain",
            "Nearer My God to Thee~Sarah Adams~Worship~English~G~72~Beginner~0~Slow 4/4~[Verse]\\n[G]Nearer, my [C]God, to [G]Thee, [D7]nearer to [G]Thee\\n[G]E'en though it [C]be a [G]cross [D7]that raiseth [G]me~Public Domain",
            "House of the Rising Sun~Traditional Folk~Folk / Rock~English~Am~78~Intermediate~0~6/8 Arpeggio~[Verse]\\nThere [Am]is a [C]house in [D]New Or[F]leans\\nThey [Am]call the [C]Rising [E7]Sun\\nAnd it's [Am]been the [C]ruin of [D]many a poor [F]boy\\nAnd [Am]God I [E7]know I'm [Am]one~Public Domain",
            "Scarborough Fair~Traditional English~Folk~English~Am~84~Intermediate~0~3/4 Picking~[Verse]\\n[Am]Are you going to [G]Scarborough [Am]Fair\\n[C]Parsley, [Am]sage, rose[D]mary and [Am]thyme\\nRe[Am]member [C]me to [D]one who lives [Am]there\\nFor [Am]once she [G]was a true love of [Am]mine~Public Domain",
            "Wayfaring Stranger~American Folk~Country / Folk~English~Am~76~Beginner~0~D-DU-UDU~[Verse]\\nI am a [Am]poor wayfaring stranger\\nTraveling [Dm]through this world of [Am]woe\\nYet there's no [Am]sickness, toil nor danger\\nIn that [E7]bright world to which I [Am]go~Public Domain",
            "Greensleeves~Traditional English~Classic~English~Am~84~Intermediate~0~3/4 Picking~[Verse]\\nA[Am]las, my [C]love, you [G]do me [Em]wrong\\nTo [Am]cast me off dis[E7]courteously\\nFor [Am]I have [C]loved you [G]so [Em]long\\nDe[Am]lighting in [E7]your com[Am]pany~Public Domain",
            "Auld Lang Syne~Robert Burns~Classic / Folk~English~G~90~Beginner~0~D-DU-UDU~[Verse]\\nShould [G]auld acquaintance [D7]be forgot\\nAnd [Em]never brought to [C]mind\\nShould [G]auld acquaintance [D7]be forgot\\nAnd [C]days of [D7]auld lang [G]syne~Public Domain",
            "Danny Boy~Frederic Weatherly~Classic / Folk~English~C~68~Beginner~0~D-DU-UDU~[Verse]\\nOh Danny [C]boy, the pipes, the pipes are [F]calling\\nFrom glen to [C]glen, and down the mountain [G7]side\\nThe summer's [C]gone, and all the roses [F]falling\\nIt's you, it's [C]you must [G7]go and I must [C]bide~Public Domain",
            "Red River Valley~Western Folk~Country~English~G~94~Beginner~0~D-DU-UDU~[Verse]\\nFrom this [G]valley they say you are going\\nWe will miss your bright eyes and sweet [D7]smile\\nFor they [G]say you are taking the [C]sunshine\\nThat has [G]brightened our [D7]pathway a[G]while~Public Domain",
            "Home on the Range~Brewster Higley~Country~English~G~90~Beginner~0~3/4 Waltz~[Verse]\\nOh [G]give me a home where the [C]buffalo roam\\nWhere the [G]deer and the antelope [D7]play\\nWhere [G]seldom is heard a dis[C]couraging word\\nAnd the [G]skies are not [D7]cloudy all [G]day~Public Domain",
            "Oh Susanna~Stephen Foster~Country / Folk~English~G~116~Beginner~0~D-DU-UDU~[Chorus]\\n[C]Oh, Su[G]sanna, oh [D7]don't you cry for me\\nFor I [G]come from Alabama with my [D7]banjo on my [G]knee~Public Domain",
            "Whiskey in the Jar~Irish Traditional~Folk / Rock~English~G~118~Beginner~0~D-DU-UDU~[Chorus]\\nMusha [D]ring dum a doo dum a da\\n[G]Whack fol the daddy-o\\n[C]Whack fol the daddy-o\\nThere's [G]whiskey [D]in the [G]jar~Public Domain",
            "The Wild Rover~Irish Traditional~Folk~English~G~112~Beginner~0~3/4 Clap Strum~[Chorus]\\nAnd it's [D]no, nay, never\\n[G]No nay never no [C]more\\nWill I [G]play the wild [C]rover\\nNo [D]never no [G]more~Public Domain",
            "Shenandoah~American Folk~Folk~English~C~70~Beginner~0~Slow Strum~[Verse]\\nOh [C]Shenan[Am]doah, I [F]long to [C]see you\\nA[F]way, you [G7]rolling [C]river~Public Domain",
            "Down in the Valley~American Folk~Country~English~G~86~Beginner~0~3/4 Waltz~[Verse]\\n[G]Down in the valley, the valley so [D7]low\\nHang your head over, hear the wind [G]blow~Public Domain",
            "Midnight Special~Traditional Blues~Rock / Blues~English~D~114~Beginner~0~Shuffle~[Chorus]\\nLet the [G]Midnight Special shine her [D]light on me\\nLet the [A7]Midnight Special shine her ever-lovin' light on [D]me~Public Domain",
            "12-Bar Blues in E~Guitar Etude~Practice~English~E~100~Beginner~0~Shuffle~[Pattern]\\n[E7] | [E7] | [E7] | [E7]\\n[A7] | [A7] | [E7] | [E7]\\n[B7] | [A7] | [E7] | [B7]~Original Etude",
            "Pop Anthem I-V-vi-IV~Guitar Etude~Practice~English~G~98~Beginner~0~D-DU-UDU~[Loop]\\n[G] | [D] | [Em] | [C]\\n[G] | [D] | [Em] | [Cadd9]~Original Etude",
            "OPM Acoustic Ballad~Guitar Etude~Practice~Filipino~C~82~Beginner~0~D-DU-UDU~[Verse]\\n[C] | [G/B] | [Am7] | [Fmaj7]\\n[Chorus]\\n[Fmaj7] | [G] | [Em7] | [Am7]\\n[Dm7] | [G7] | [C] | [C]~Original Etude"
        )
        rawRows.forEach { row ->
            val p = row.split("~")
            if (p.size == 11) {
                val exists = db.rawQuery("SELECT COUNT(*) FROM songs WHERE title = ?", arrayOf(p[0])).use { c -> c.moveToFirst() && c.getInt(0) > 0 }
                if (!exists) {
                    db.insert("songs", null, ContentValues().apply {
                        put("title", p[0]); put("artist", p[1]); put("genre", p[2]); put("language", p[3])
                        put("song_key", p[4]); put("bpm", p[5].toInt()); put("difficulty", p[6]); put("capo", p[7].toInt())
                        put("strum", p[8]); put("lyrics", p[9].replace("\\n", "\n")); put("attribution", p[10])
                    })
                }
            }
        }
    }

    fun getAllSongs(): List<SongEntry> {
        val list = mutableListOf<SongEntry>()
        readableDatabase.rawQuery("SELECT id, title, artist, genre, language, song_key, bpm, difficulty, capo, strum, lyrics, attribution FROM songs ORDER BY title ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(SongEntry(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5), c.getInt(6), c.getString(7), c.getInt(8), c.getString(9), c.getString(10), c.getString(11)))
            }
        }
        return list
    }

    fun insertSong(s: SongEntry): Long = writableDatabase.insert("songs", null, ContentValues().apply {
        put("title", s.title); put("artist", s.artist); put("genre", s.genre); put("language", s.language)
        put("song_key", s.key); put("bpm", s.bpm); put("difficulty", s.difficulty); put("capo", s.capo)
        put("strum", s.strum); put("lyrics", s.lyrics); put("attribution", s.attribution)
    })

    fun getFavIds(): Set<Long> {
        val s = mutableSetOf<Long>()
        readableDatabase.rawQuery("SELECT song_id FROM favorites", null).use { c -> while (c.moveToNext()) s.add(c.getLong(0)) }
        return s
    }

    fun toggleFav(id: Long) {
        if (getFavIds().contains(id)) writableDatabase.delete("favorites", "song_id=?", arrayOf(id.toString()))
        else writableDatabase.insert("favorites", null, ContentValues().apply { put("song_id", id) })
    }

    fun recordPlayed(id: Long) {
        writableDatabase.insertWithOnConflict("history", null, ContentValues().apply { put("song_id", id); put("played_at", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getRecentIds(): List<Long> {
        val ids = mutableListOf<Long>()
        readableDatabase.rawQuery("SELECT song_id FROM history ORDER BY played_at DESC LIMIT 12", null).use { c -> while (c.moveToNext()) ids.add(c.getLong(0)) }
        return ids
    }

    fun getPlaylists(): List<PlaylistInfo> {
        val out = mutableListOf<PlaylistInfo>()
        readableDatabase.rawQuery("SELECT id, name FROM playlists ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) {
                val pid = c.getLong(0)
                val sIds = mutableListOf<Long>()
                readableDatabase.rawQuery("SELECT song_id FROM playlist_items WHERE playlist_id=?", arrayOf(pid.toString())).use { ic -> while (ic.moveToNext()) sIds.add(ic.getLong(0)) }
                out.add(PlaylistInfo(pid, c.getString(1), sIds))
            }
        }
        return out
    }

    fun createPlaylist(name: String) { writableDatabase.insert("playlists", null, ContentValues().apply { put("name", name.ifBlank { "My Setlist" }) }) }
    fun deletePlaylist(id: Long) { writableDatabase.delete("playlist_items", "playlist_id=?", arrayOf(id.toString())); writableDatabase.delete("playlists", "id=?", arrayOf(id.toString())) }
    fun addToPlaylist(pid: Long, sid: Long) { writableDatabase.insertWithOnConflict("playlist_items", null, ContentValues().apply { put("playlist_id", pid); put("song_id", sid) }, SQLiteDatabase.CONFLICT_IGNORE) }
    fun removeFromPlaylist(pid: Long, sid: Long) { writableDatabase.delete("playlist_items", "playlist_id=? AND song_id=?", arrayOf(pid.toString(), sid.toString())) }
}

private object AudioSynth {
    fun playClick(accent: Boolean) {
        val sr = 22050; val n = (sr * 0.04).toInt(); val pcm = ShortArray(n)
        val f = if (accent) 1350.0 else 880.0
        for (i in 0 until n) pcm[i] = (sin(2 * PI * f * i / sr) * exp(-i / (n * 0.25)) * 24000).toInt().toShort()
        playPcm(pcm, sr)
    }

    fun playChord(freqs: List<Double>) {
        if (freqs.isEmpty()) return
        val sr = 22050; val n = (sr * 0.8).toInt(); val pcm = ShortArray(n)
        for (i in 0 until n) {
            var s = 0.0
            freqs.forEachIndexed { idx, f ->
                val d = idx * 400
                if (i >= d) {
                    val t = i - d
                    s += (sin(2 * PI * f * t / sr) + 0.35 * sin(4 * PI * f * t / sr)) * exp(-t / (sr * 0.35))
                }
            }
            pcm[i] = ((s / freqs.size) * 18000).toInt().coerceIn(-32767, 32767).toShort()
        }
        playPcm(pcm, sr)
    }

    private fun playPcm(pcm: ShortArray, sr: Int) {
        Thread {
            runCatching {
                val at = AudioTrack(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                    AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                    pcm.size * 2, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE
                )
                at.write(pcm, 0, pcm.size); at.play()
                Thread.sleep((pcm.size * 1000L) / sr + 50)
                at.stop(); at.release()
            }
        }.start()
    }
}

private suspend fun searchOnlineCatalogAndLyrics(query: String): List<OnlineSearchResult> = withContext(Dispatchers.IO) {
    val results = mutableListOf<OnlineSearchResult>()
    val enc = URLEncoder.encode(query.trim(), "UTF-8")
    // 1. Search LRCLIB open lyrics (no API key required)
    runCatching {
        val conn = (URL("https://lrclib.net/api/search?q=$enc").openConnection() as HttpURLConnection).apply {
            setRequestProperty("User-Agent", "AdieGuitarSongbook/1.0")
            connectTimeout = 8000; readTimeout = 8000
        }
        if (conn.responseCode == 200) {
            val arr = JSONArray(conn.inputStream.bufferedReader().readText())
            for (i in 0 until minOf(arr.length(), 10)) {
                val o = arr.getJSONObject(i)
                val plain = o.optString("plainLyrics", "")
                if (plain.isNotBlank()) {
                    results.add(OnlineSearchResult(o.optString("trackName"), o.optString("artistName"), o.optString("albumName", "Online Lyrics"), plain))
                }
            }
        }
    }
    // 2. Also search iTunes global catalog (millions of songs)
    if (results.size < 8) {
        runCatching {
            val conn = (URL("https://itunes.apple.com/search?term=$enc&media=music&entity=song&limit=10").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000
            }
            if (conn.responseCode == 200) {
                val arr = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("results") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val t = o.optString("trackName")
                    val a = o.optString("artistName")
                    if (results.none { it.title.equals(t, true) && it.artist.equals(a, true) }) {
                        results.add(OnlineSearchResult(t, a, o.optString("primaryGenreName", "Pop"), ""))
                    }
                }
            }
        }
    }
    results
}

@Composable
private fun GuitarSongbookRoot() {
    val context = LocalContext.current
    val db = remember { SongbookDbHelper(context) }
    val scope = rememberCoroutineScope()

    var darkTheme by remember { mutableStateOf(true) }
    var tab by remember { mutableStateOf(AppTab.HOME) }
    var morePage by remember { mutableStateOf(MoreSubPage.EDITOR) }
    var songs by remember { mutableStateOf(db.getAllSongs()) }
    var favIds by remember { mutableStateOf(db.getFavIds()) }
    var recentIds by remember { mutableStateOf(db.getRecentIds()) }
    var playlists by remember { mutableStateOf(db.getPlaylists()) }
    var activeSong by remember { mutableStateOf<SongEntry?>(null) }
    var chordPopup by remember { mutableStateOf<ChordShape?>(null) }
    var leftHanded by remember { mutableStateOf(false) }
    var importTitle by remember { mutableStateOf("") }
    var importArtist by remember { mutableStateOf("") }
    var importBody by remember { mutableStateOf("") }

    fun refresh() {
        songs = db.getAllSongs(); favIds = db.getFavIds(); recentIds = db.getRecentIds(); playlists = db.getPlaylists()
    }

    val colors = if (darkTheme) darkColorScheme(
        primary = Color(0xFFF59E0B), secondary = Color(0xFF10B981),
        background = Color(0xFF080A0F), surface = Color(0xFF111520), surfaceVariant = Color(0xFF192030),
        onBackground = Color(0xFFF8FAFC), onSurface = Color(0xFFF8FAFC)
    ) else lightColorScheme(primary = Color(0xFFD97706), secondary = Color(0xFF059669))

    MaterialTheme(colorScheme = colors) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (activeSong != null) {
                SongPlayerScreen(
                    song = activeSong!!, isFav = favIds.contains(activeSong!!.id), playlists = playlists,
                    onBack = { activeSong = null },
                    onToggleFav = { db.toggleFav(activeSong!!.id); refresh() },
                    onChordTap = { chordPopup = MusicTheory.findChord(it) },
                    onAddToPlaylist = { pid -> db.addToPlaylist(pid, activeSong!!.id); refresh() }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Box(modifier = Modifier.weight(1f)) {
                        when (tab) {
                            AppTab.HOME -> HomeScreen(songs, favIds, recentIds, { s -> db.recordPlayed(s.id); refresh(); activeSong = s }, { tab = it }, { mp -> morePage = mp; tab = AppTab.MORE })
                            AppTab.LIBRARY -> LibraryScreen(
                                songs = songs, favIds = favIds,
                                onOpenSong = { s -> db.recordPlayed(s.id); refresh(); activeSong = s },
                                onToggleFav = { db.toggleFav(it); refresh() },
                                onSaveOnlineSong = { online ->
                                    val newId = db.insertSong(SongEntry(0, online.title, online.artist, online.genre, "Online", "G", 90, "Intermediate", 0, "D-DU-UDU", online.plainLyrics.ifBlank { "[Verse]\n[G]Add chords or paste lyrics via Studio -> Smart Import" }, "Saved from Online Search"))
                                    refresh()
                                    activeSong = songs.firstOrNull { it.id == newId }
                                },
                                onOpenSmartPaste = { t, a, b ->
                                    importTitle = t; importArtist = a; importBody = b
                                    morePage = MoreSubPage.EDITOR; tab = AppTab.MORE
                                }
                            )
                            AppTab.CHORDS -> ChordScreen(leftHanded) { leftHanded = !leftHanded }
                            AppTab.TOOLS -> ToolsScreen()
                            AppTab.MORE -> MoreScreen(
                                page = morePage, onPage = { morePage = it },
                                prefillTitle = importTitle, prefillArtist = importArtist, prefillBody = importBody,
                                songs = songs, playlists = playlists, darkTheme = darkTheme, leftHanded = leftHanded,
                                onToggleDark = { darkTheme = !darkTheme }, onToggleLeft = { leftHanded = !leftHanded },
                                onCreatePl = { db.createPlaylist(it); refresh() }, onDeletePl = { db.deletePlaylist(it); refresh() },
                                onRemoveFromPl = { p, s -> db.removeFromPlaylist(p, s); refresh() },
                                onOpenSong = { s -> db.recordPlayed(s.id); refresh(); activeSong = s },
                                onSaveNewSong = { entry ->
                                    scope.launch {
                                        val id = withContext(Dispatchers.IO) { db.insertSong(entry) }
                                        refresh(); importTitle = ""; importArtist = ""; importBody = ""
                                        activeSong = songs.firstOrNull { it.id == id }
                                    }
                                }
                            )
                        }
                    }

                    Surface(color = Color(0xFF0D111A), border = BorderStroke(1.dp, Color(0xFF1F2636))) {
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 6.dp)) {
                            AppTab.entries.forEach { t ->
                                val sel = tab == t
                                Column(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { tab = t }.padding(vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    StudioIcon(t.ordinal, if (sel) Color(0xFFF59E0B) else Color(0xFF64748B), 18)
                                    Text(t.label, fontSize = 10.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) Color(0xFFF59E0B) else Color(0xFF94A3B8))
                                }
                            }
                        }
                    }
                }
            }

            chordPopup?.let { ch ->
                AlertDialog(
                    onDismissRequest = { chordPopup = null },
                    confirmButton = { TextButton(onClick = { chordPopup = null }) { Text("Close") } },
                    dismissButton = { TextButton(onClick = { AudioSynth.playChord(MusicTheory.freqs(ch.frets)) }) { Text("Play") } },
                    title = { Text("${ch.name} (${ch.cat})") },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${ch.diff} • ${if (leftHanded) "Left-Handed" else "Right-Handed"}", fontSize = 12.sp)
                            FretboardDiagram(ch, leftHanded)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun StudioIcon(kind: Int, tint: Color, sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width; val h = size.height; val st = Stroke(w * 0.11f)
        when (kind) {
            0 -> {
                val p = Path().apply { moveTo(w * 0.15f, h * 0.5f); lineTo(w * 0.5f, h * 0.15f); lineTo(w * 0.85f, h * 0.5f) }
                drawPath(p, tint, style = st); drawRoundRect(tint, Offset(w * 0.28f, h * 0.5f), Size(w * 0.44f, h * 0.35f), CornerRadius(3f, 3f), style = st)
            }
            1 -> {
                drawCircle(tint, w * 0.14f, Offset(w * 0.32f, h * 0.74f)); drawCircle(tint, w * 0.14f, Offset(w * 0.72f, h * 0.66f))
                drawLine(tint, Offset(w * 0.43f, h * 0.72f), Offset(w * 0.43f, h * 0.2f), w * 0.11f)
                drawLine(tint, Offset(w * 0.83f, h * 0.64f), Offset(w * 0.83f, h * 0.15f), w * 0.11f)
                drawLine(tint, Offset(w * 0.43f, h * 0.2f), Offset(w * 0.83f, h * 0.15f), w * 0.14f)
            }
            2 -> {
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.64f), CornerRadius(4f, 4f), style = st)
                drawLine(tint, Offset(w * 0.5f, h * 0.18f), Offset(w * 0.5f, h * 0.82f), w * 0.08f)
                drawLine(tint, Offset(w * 0.18f, h * 0.5f), Offset(w * 0.82f, h * 0.5f), w * 0.08f)
                drawCircle(tint, w * 0.11f, Offset(w * 0.36f, h * 0.36f))
            }
            3 -> {
                drawLine(tint, Offset(w * 0.32f, h * 0.15f), Offset(w * 0.32f, h * 0.55f), w * 0.11f)
                drawLine(tint, Offset(w * 0.68f, h * 0.15f), Offset(w * 0.68f, h * 0.55f), w * 0.11f)
                drawLine(tint, Offset(w * 0.32f, h * 0.55f), Offset(w * 0.68f, h * 0.55f), w * 0.11f)
                drawLine(tint, Offset(w * 0.5f, h * 0.55f), Offset(w * 0.5f, h * 0.88f), w * 0.11f)
            }
            else -> {
                drawCircle(tint, w * 0.1f, Offset(w * 0.24f, h * 0.5f)); drawCircle(tint, w * 0.1f, Offset(w * 0.5f, h * 0.5f)); drawCircle(tint, w * 0.1f, Offset(w * 0.76f, h * 0.5f))
            }
        }
    }
}

@Composable
private fun HomeScreen(
    songs: List<SongEntry>, favIds: Set<Long>, recentIds: List<Long>,
    onOpenSong: (SongEntry) -> Unit, onGoTab: (AppTab) -> Unit, onGoMore: (MoreSubPage) -> Unit
) {
    val recents = recentIds.mapNotNull { id -> songs.firstOrNull { it.id == id } }
    val opm = songs.filter { it.language == "Filipino" }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF2B1D0A), Color(0xFF141824))))
                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("ACOUSTIC STUDIO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B), letterSpacing = 1.2.sp)
                        Surface(color = Color(0xFF0A2A1B), shape = RoundedCornerShape(50), border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f))) {
                            Text("${songs.size} Offline + 1M Search", fontSize = 10.sp, color = Color(0xFF34D399), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                    Text("Play, Search & Tune", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Offline songbook + live catalog search & smart chord-over-lyric importer.", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Button(onClick = { onGoTab(AppTab.LIBRARY) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B), contentColor = Color.Black)) {
                            Text("Browse & Search 1M+", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { onGoMore(MoreSubPage.EDITOR) }, border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.6f))) {
                            Text("+ Smart Paste", fontSize = 12.sp, color = Color(0xFFFBBF24))
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentTile("Chord Library", "${MusicTheory.chords.size} Fretboards", Color(0xFF38BDF8), 2, Modifier.weight(1f)) { onGoTab(AppTab.CHORDS) }
                AccentTile("Mic Tuner & BPM", "Offline Pitch", Color(0xFF10B981), 3, Modifier.weight(1f)) { onGoTab(AppTab.TOOLS) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentTile("Practice Loop", "Animated Strum", Color(0xFFA78BFA), 1, Modifier.weight(1f)) { onGoMore(MoreSubPage.PRACTICE) }
                AccentTile("Playlists & Guide", "Saved Sets", Color(0xFFF472B6), 4, Modifier.weight(1f)) { onGoMore(MoreSubPage.PLAYLISTS) }
            }
        }
        if (recents.isNotEmpty()) {
            item { Text("RECENTLY PLAYED", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981), letterSpacing = 1.sp) }
            items(recents.take(3)) { s -> SongRowCard(s, favIds.contains(s.id), { onOpenSong(s) }, {}) }
        }
        item { Text("FILIPINO / OPM FOLK & CLASSICS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B), letterSpacing = 1.sp) }
        items(opm.take(6)) { s -> SongRowCard(s, favIds.contains(s.id), { onOpenSong(s) }, {}) }
    }
}

@Composable
private fun AccentTile(title: String, sub: String, accent: Color, iconKind: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable { onClick() }, color = Color(0xFF111520), border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { StudioIcon(iconKind, accent, 18) }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
            Text(sub, fontSize = 11.sp, color = Color(0xFF94A3B8))
        }
    }
}

@Composable
private fun LibraryScreen(
    songs: List<SongEntry>, favIds: Set<Long>,
    onOpenSong: (SongEntry) -> Unit, onToggleFav: (Long) -> Unit,
    onSaveOnlineSong: (OnlineSearchResult) -> Unit,
    onOpenSmartPaste: (String, String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var genreFilter by remember { mutableStateOf("All") }
    var onlineBusy by remember { mutableStateOf(false) }
    var onlineResults by remember { mutableStateOf(listOf<OnlineSearchResult>()) }

    val filtered = songs.filter { s ->
        val q = query.trim()
        val mq = q.isEmpty() || s.title.contains(q, true) || s.artist.contains(q, true) || s.lyrics.contains(q, true) || s.genre.contains(q, true)
        val mg = genreFilter == "All" || s.genre.contains(genreFilter, true) || s.language.equals(genreFilter, true)
        mq && mg
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(query, { query = it }, label = { Text("Search offline or 1M+ songs online...") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All", "Filipino", "English", "Worship", "Country", "Practice").forEach { g ->
                FilterChip(selected = genreFilter == g, onClick = { genreFilter = g }, label = { Text(g, fontSize = 11.sp) })
            }
        }
        if (query.trim().length >= 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onlineBusy = true
                        scope.launch {
                            onlineResults = searchOnlineCatalogAndLyrics(query.trim())
                            onlineBusy = false
                        }
                    },
                    enabled = !onlineBusy,
                    modifier = Modifier.weight(1f)
                ) { Text(if (onlineBusy) "Searching..." else "Search 1M+ Online", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = {
                        val enc = URLEncoder.encode("${query.trim()} guitar chords", "UTF-8")
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$enc")))
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Find Chords Web", fontSize = 11.sp) }
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onlineResults.isNotEmpty()) {
                item { Text("ONLINE CATALOG RESULTS (${onlineResults.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8)) }
                items(onlineResults) { res ->
                    Surface(color = Color(0xFF141A29), border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f)), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${res.title} — ${res.artist}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                            Text(if (res.plainLyrics.isNotBlank()) "Lyrics found (${res.plainLyrics.lines().size} lines) • Tap Save Offline" else "Metadata found (${res.genre}) • Copy chords from web & Smart Paste", fontSize = 11.sp, color = Color(0xFF94A3B8))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onSaveOnlineSong(res) }, modifier = Modifier.weight(1f)) { Text("Save Offline", fontSize = 11.sp) }
                                OutlinedButton(onClick = { onOpenSmartPaste(res.title, res.artist, res.plainLyrics) }, modifier = Modifier.weight(1f)) { Text("Add Chords", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
            item { Text("OFFLINE LIBRARY (${filtered.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B)) }
            items(filtered, key = { it.id }) { s -> SongRowCard(s, favIds.contains(s.id), { onOpenSong(s) }, { onToggleFav(s.id) }) }
        }
    }
}

@Composable
private fun SongPlayerScreen(
    song: SongEntry, isFav: Boolean, playlists: List<PlaylistInfo>,
    onBack: () -> Unit, onToggleFav: () -> Unit, onChordTap: (String) -> Unit, onAddToPlaylist: (Long) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var transpose by remember(song.id) { mutableIntStateOf(0) }
    var capo by remember(song.id) { mutableIntStateOf(song.capo) }
    var fontSize by remember { mutableFloatStateOf(16f) }
    var autoScroll by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }
    var showPl by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val audioPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { MediaPlayer().apply { setDataSource(context, uri); prepare(); start() } }
    }

    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(autoScroll) {
        while (autoScroll && isActive) {
            scroll.scrollTo((scroll.value + 2).coerceAtMost(scroll.maxValue))
            delay(45)
        }
    }

    val semi = transpose - capo
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        if (!fullScreen) {
            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("< Back") }
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${song.artist} • Key ${MusicTheory.transposeKey(song.key, transpose)} • Capo $capo • ${song.bpm} BPM", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onToggleFav) { Text(if (isFav) "★" else "☆", fontSize = 18.sp) }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(false, { transpose-- }, { Text("Key -1") })
                FilterChip(false, { transpose++ }, { Text("Key +1") })
                FilterChip(capo > 0, { capo = (capo + 1) % 10 }, { Text("Capo $capo") })
                FilterChip(autoScroll, { autoScroll = !autoScroll }, { Text(if (autoScroll) "Scroll ON" else "AutoScroll") })
                FilterChip(false, { fontSize = if (fontSize >= 22f) 14f else fontSize + 2f }, { Text("Size ${fontSize.toInt()}") })
                FilterChip(false, { showPl = true }, { Text("+Playlist") })
                FilterChip(false, { audioPick.launch(arrayOf("audio/*")) }, { Text("Audio") })
                FilterChip(false, { fullScreen = true }, { Text("Full") })
            }
            Text("Strum: ${song.strum} • ${song.attribution}", fontSize = 11.sp, color = Color(0xFF94A3B8), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        } else {
            Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { fullScreen = false }) { Text("Exit Full Screen") }
            }
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(scroll).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            song.lyrics.lines().forEach { line ->
                if (line.startsWith("[") && line.endsWith("]") && !line.drop(1).dropLast(1).contains("]")) {
                    Text(line, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                } else {
                    ChordLyricLine(line, semi, fontSize, onChordTap)
                }
            }
        }
    }
    if (showPl) {
        AlertDialog(onDismissRequest = { showPl = false }, confirmButton = { TextButton({ showPl = false }) { Text("Close") } }, title = { Text("Add to Playlist") }, text = {
            Column { playlists.forEach { pl -> TextButton({ onAddToPlaylist(pl.id); showPl = false }) { Text("${pl.name} (${pl.songIds.size})") } } }
        })
    }
}

@Composable
private fun ChordLyricLine(line: String, semi: Int, fontSize: Float, onChordTap: (String) -> Unit) {
    val tokens = remember(line, semi) {
        val out = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i < line.length) {
            if (line[i] == '[') {
                val end = line.indexOf(']', i + 1)
                if (end > i) {
                    val ch = MusicTheory.transposeChord(line.substring(i + 1, end), semi)
                    val nxt = line.indexOf('[', end + 1)
                    val txt = if (nxt == -1) line.substring(end + 1) else line.substring(end + 1, nxt)
                    out.add(ch to txt); i = if (nxt == -1) line.length else nxt; continue
                }
            }
            val nxt = line.indexOf('[', i)
            val txt = if (nxt == -1) line.substring(i) else line.substring(i, nxt)
            out.add("" to txt); i = if (nxt == -1) line.length else nxt
        }
        out
    }
    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
        tokens.forEach { (ch, txt) ->
            Column {
                if (ch.isNotEmpty()) Text("$ch ", color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold, fontSize = (fontSize - 1f).sp, fontFamily = FontFamily.Monospace, modifier = Modifier.clickable { onChordTap(ch) })
                else Text(" ", fontSize = (fontSize - 1f).sp)
                Text(txt, fontSize = fontSize.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun ChordScreen(leftHanded: Boolean, onToggleLeft: () -> Unit) {
    var cat by remember { mutableStateOf("All") }
    var sel by remember { mutableStateOf(MusicTheory.chords.first()) }
    val cats = listOf("All", "Major", "Minor", "7th", "Maj7", "m7", "Sus/Add", "Slash", "Dim/Aug", "Power", "Barre")
    val list = MusicTheory.chords.filter { cat == "All" || it.cat == cat }
    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("CHORD STUDIO", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            FilterChip(leftHanded, onToggleLeft, { Text(if (leftHanded) "Left-Handed" else "Right-Handed", fontSize = 11.sp) })
        }
        Surface(color = Color(0xFF111520), border = BorderStroke(1.dp, Color(0xFF232A3B)), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${sel.name} (${sel.cat} • ${sel.diff})", fontWeight = FontWeight.Bold)
                FretboardDiagram(sel, leftHanded)
                Button(onClick = { AudioSynth.playChord(MusicTheory.freqs(sel.frets)) }) { Text("Play Chord") }
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cats.forEach { c -> FilterChip(cat == c, { cat = c }, { Text(c, fontSize = 11.sp) }) }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list.chunked(4)) { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { ch -> OutlinedButton(onClick = { sel = ch }, modifier = Modifier.weight(1f)) { Text(ch.name, fontSize = 12.sp, maxLines = 1) } }
                }
            }
        }
    }
}

@Composable
private fun FretboardDiagram(chord: ChordShape, leftHanded: Boolean) {
    val frets = if (leftHanded) chord.frets.reversed() else chord.frets
    val fingers = if (leftHanded) chord.fingers.reversed() else chord.fingers
    val minF = frets.filter { it > 0 }.minOrNull() ?: 1
    val base = if (minF > 3) minF else 1
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (base > 1) Text("Fret $base", fontSize = 11.sp, color = Color(0xFFF59E0B))
        Row(modifier = Modifier.width(190.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            frets.forEach { f -> Text(if (f < 0) "X" else if (f == 0) "O" else " ", fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
        }
        Canvas(modifier = Modifier.width(190.dp).height(130.dp)) {
            val dx = size.width / 5f; val dy = size.height / 4f
            for (s in 0..5) drawLine(Color.Gray, Offset(s * dx, 0f), Offset(s * dx, size.height), 2.5f)
            for (r in 0..4) drawLine(Color.LightGray, Offset(0f, r * dy), Offset(size.width, r * dy), if (r == 0 && base == 1) 6f else 2f)
            frets.forEachIndexed { s, f ->
                val rel = f - base + 1
                if (f > 0 && rel in 1..4) drawCircle(Color(0xFFF59E0B), 12f, Offset(s * dx, (rel - 0.5f) * dy))
            }
        }
        Row(modifier = Modifier.width(190.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            fingers.forEach { fg -> Text(if (fg > 0) "$fg" else "-", fontSize = 11.sp, color = Color(0xFF94A3B8)) }
        }
    }
}

@Composable
private fun ToolsScreen() {
    val context = LocalContext.current
    var micOk by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micOk = it }
    var running by remember { mutableStateOf(false) }
    var hz by remember { mutableDoubleStateOf(0.0) }
    var note by remember { mutableStateOf("--") }
    var cents by remember { mutableDoubleStateOf(0.0) }
    var preset by remember { mutableStateOf("Standard") }

    val tunings = mapOf(
        "Standard" to listOf("E2" to 82.41, "A2" to 110.0, "D3" to 146.83, "G3" to 196.0, "B3" to 246.94, "E4" to 329.63),
        "Drop D" to listOf("D2" to 73.42, "A2" to 110.0, "D3" to 146.83, "G3" to 196.0, "B3" to 246.94, "E4" to 329.63),
        "Half-Down" to listOf("Eb2" to 77.78, "Ab2" to 103.83, "Db3" to 138.59, "Gb3" to 185.0, "Bb3" to 233.08, "Eb4" to 311.13),
        "Open G" to listOf("D2" to 73.42, "G2" to 98.0, "D3" to 146.83, "G3" to 196.0, "B3" to 246.94, "D4" to 293.66)
    )

    LaunchedEffect(running, micOk, preset) {
        if (!running || !micOk) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val sr = 44100
            val mb = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(8192)
            val rec = runCatching { @Suppress("MissingPermission") AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, mb) }.getOrNull() ?: return@withContext
            val buf = ShortArray(4096)
            try {
                rec.startRecording()
                while (isActive && running) {
                    val read = rec.read(buf, 0, buf.size)
                    if (read > 1024) {
                        val f = estimatePitchHz(buf, read, sr)
                        if (f in 60.0..420.0) {
                            val list = tunings[preset] ?: tunings["Standard"]!!
                            val near = list.minByOrNull { abs(1200.0 * ln(f / it.second) / ln(2.0)) }!!
                            hz = f; note = near.first; cents = 1200.0 * ln(f / near.second) / ln(2.0)
                        }
                    }
                }
            } finally { runCatching { rec.stop() }; rec.release() }
        }
    }

    var bpm by remember { mutableIntStateOf(100) }
    var metro by remember { mutableStateOf(false) }
    var beats by remember { mutableIntStateOf(4) }
    var beatNow by remember { mutableIntStateOf(0) }
    var tapMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(metro, bpm, beats) {
        var b = 0
        while (metro && isActive) {
            beatNow = (b % beats) + 1; AudioSynth.playClick(beatNow == 1); b++; delay(60000L / bpm.coerceIn(40, 220))
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(color = Color(0xFF111520), border = BorderStroke(1.dp, Color(0xFF232A3B)), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("REAL-TIME GUITAR TUNER", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tunings.keys.forEach { k -> FilterChip(preset == k, { preset = k }, { Text(k, fontSize = 11.sp) }) }
                    }
                    // Aesthetic Tuner Arc Gauge
                    val inTune = hz > 0 && abs(cents) < 6.0
                    Canvas(modifier = Modifier.size(150.dp, 85.dp)) {
                        drawArc(Color(0xFF232A3B), 180f, 180f, false, style = Stroke(14f))
                        val norm = ((cents.coerceIn(-45.0, 45.0) + 45.0) / 90.0).toFloat()
                        val angleRad = Math.toRadians(180.0 + norm * 180.0)
                        val cx = size.width / 2f; val cy = size.height * 0.92f; val r = size.width * 0.38f
                        drawLine(if (inTune) Color(0xFF10B981) else Color(0xFFF59E0B), Offset(cx, cy), Offset((cx + r * cos(angleRad)).toFloat(), (cy + r * sin(angleRad)).toFloat()), 6f)
                    }
                    Text(note, fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(if (hz == 0.0) "Pluck any string" else if (inTune) "IN TUNE (${String.format("%.1f", hz)} Hz)" else if (cents < 0) "FLAT ${abs(cents).toInt()}c" else "SHARP +${cents.toInt()}c", color = if (inTune) Color(0xFF10B981) else Color(0xFFF59E0B), fontSize = 13.sp)
                    if (!micOk) Button({ micPerm.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Grant Mic Permission") }
                    else Button({ running = !running }) { Text(if (running) "Stop Tuner" else "Start Tuner") }
                }
            }
        }
        item {
            Surface(color = Color(0xFF111520), border = BorderStroke(1.dp, Color(0xFF232A3B)), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("METRONOME ($bpm BPM • $beats/4)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in 1..beats) Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(if (metro && beatNow == i) Color(0xFF10B981) else Color(0xFF252D3D)))
                    }
                    Slider(bpm.toFloat(), { bpm = it.toInt() }, valueRange = 40f..220f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 4, 6).forEach { s -> FilterChip(beats == s, { beats = s }, { Text("$s/4") }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ metro = !metro }, modifier = Modifier.weight(1f)) { Text(if (metro) "Stop" else "Start") }
                        OutlinedButton({
                            val now = System.currentTimeMillis()
                            if (tapMs in (now - 2000)..(now - 200)) bpm = (60000L / (now - tapMs)).toInt().coerceIn(40, 220)
                            tapMs = now
                        }, modifier = Modifier.weight(1f)) { Text("Tap Tempo") }
                    }
                }
            }
        }
    }
}

private fun estimatePitchHz(samples: ShortArray, len: Int, sr: Int): Double {
    var rms = 0.0
    for (i in 0 until len) rms += samples[i].toDouble() * samples[i]
    if (sqrt(rms / len) < 160.0) return 0.0
    val minL = sr / 420; val maxL = (sr / 65).coerceAtMost(len / 2)
    var bestL = -1; var bestC = 0.0
    for (lag in minL..maxL) {
        var num = 0.0; var den = 0.0
        for (i in 0 until (len - lag) step 2) {
            val a = samples[i].toDouble(); val b = samples[i + lag].toDouble()
            num += a * b; den += a * a + b * b
        }
        val c = if (den > 0) (2.0 * num) / den else 0.0
        if (c > bestC) { bestC = c; bestL = lag }
    }
    return if (bestC > 0.45 && bestL > 0) sr.toDouble() / bestL else 0.0
}

@Composable
private fun MoreScreen(
    page: MoreSubPage, onPage: (MoreSubPage) -> Unit,
    prefillTitle: String, prefillArtist: String, prefillBody: String,
    songs: List<SongEntry>, playlists: List<PlaylistInfo>,
    darkTheme: Boolean, leftHanded: Boolean,
    onToggleDark: () -> Unit, onToggleLeft: () -> Unit,
    onCreatePl: (String) -> Unit, onDeletePl: (Long) -> Unit,
    onRemoveFromPl: (Long, Long) -> Unit, onOpenSong: (SongEntry) -> Unit,
    onSaveNewSong: (SongEntry) -> Unit
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MoreSubPage.entries.forEach { mp -> FilterChip(page == mp, { onPage(mp) }, { Text(mp.label, fontSize = 11.sp) }) }
        }
        when (page) {
            MoreSubPage.PLAYLISTS -> {
                var name by remember { mutableStateOf("") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("New Playlist") }, modifier = Modifier.weight(1f))
                    Button({ onCreatePl(name); name = "" }) { Text("Create") }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Surface(color = Color(0xFF111520), border = BorderStroke(1.dp, Color(0xFF232A3B)), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${pl.name} (${pl.songIds.size})", fontWeight = FontWeight.Bold)
                                    TextButton({ onDeletePl(pl.id) }) { Text("Delete") }
                                }
                                pl.songIds.mapNotNull { id -> songs.firstOrNull { it.id == id } }.forEach { s ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(s.title, modifier = Modifier.clickable { onOpenSong(s) })
                                        Text("Remove", color = Color(0xFFEF4444), modifier = Modifier.clickable { onRemoveFromPl(pl.id, s.id) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            MoreSubPage.PRACTICE -> {
                var sec by remember { mutableIntStateOf(0) }
                var run by remember { mutableStateOf(false) }
                var step by remember { mutableIntStateOf(0) }
                val pat = listOf("D", "-", "D", "U", "-", "U", "D", "U")
                LaunchedEffect(run) { while (run && isActive) { delay(420); step = (step + 1) % pat.size; if (step % 2 == 0) sec++ } }
                Surface(color = Color(0xFF111520), border = BorderStroke(1.dp, Color(0xFF232A3B)), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("ANIMATED STRUMMING TRAINER", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pat.forEachIndexed { idx, p ->
                                Surface(color = if (run && step == idx) Color(0xFFF59E0B) else Color(0xFF1E2433), shape = RoundedCornerShape(8.dp)) {
                                    Text(if (p == "D") "↓D" else if (p == "U") "↑U" else "•", modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text("Timer: ${sec}s", fontFamily = FontFamily.Monospace)
                        Button({ run = !run }) { Text(if (run) "Pause" else "Start Loop") }
                    }
                }
            }
            MoreSubPage.LESSONS -> {
                val lessons = listOf(
                    "Open Chords & Clean Ring" to "Curve fingers so adjacent open strings ring cleanly.",
                    "Anchor Finger Switching" to "Keep shared fingers planted on C -> Am and G -> Em transitions.",
                    "Barre Chords (F / Bm)" to "Roll your index slightly onto its side edge near the fret wire.",
                    "4/4 & 3/4 Strum Control" to "Keep a steady pendulum wrist motion even on ghost strokes."
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lessons) { (t, b) ->
                        Surface(color = Color(0xFF111520), border = BorderStroke(1.dp, Color(0xFF232A3B)), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) { Text(t, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Text(b, fontSize = 13.sp) }
                        }
                    }
                }
            }
            MoreSubPage.EDITOR -> {
                var title by remember(prefillTitle) { mutableStateOf(prefillTitle) }
                var artist by remember(prefillArtist) { mutableStateOf(prefillArtist) }
                var key by remember { mutableStateOf("G") }
                var bpm by remember { mutableStateOf("92") }
                var body by remember(prefillBody) { mutableStateOf(prefillBody.ifBlank { "G        D        Em      C\nPaste any song with chords above lyrics here" }) }
                val filePick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()?.let {
                            body = it
                            if (title.isBlank()) title = uri.lastPathSegment?.substringAfterLast("/")?.substringBeforeLast(".") ?: "Imported"
                        }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton({
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.primaryClip?.getItemAt(0)?.text?.toString()?.let { body = it }
                            }, modifier = Modifier.weight(1f)) { Text("Paste Clipboard", fontSize = 11.sp) }
                            OutlinedButton({ filePick.launch(arrayOf("text/*", "*/*")) }, modifier = Modifier.weight(1f)) { Text("Import TXT/CHO", fontSize = 11.sp) }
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
                    item { OutlinedTextField(body, { body = it }, label = { Text("Chords & Lyrics (Auto-Aligns!)") }, modifier = Modifier.fillMaxWidth().height(170.dp)) }
                    item {
                        Button(
                            onClick = {
                                if (title.isNotBlank()) {
                                    val (aligned, detectedKey) = MusicTheory.convertOverLyricToChordPro(body)
                                    onSaveNewSong(SongEntry(0, title.trim(), artist.ifBlank { "Custom" }, "User Imported", "Custom", if (key == "G") detectedKey else key, bpm.toIntOrNull() ?: 92, "Intermediate", 0, "D-DU-UDU", aligned, "User Imported"))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Smart Convert & Save Offline") }
                    }
                }
            }
            MoreSubPage.SETTINGS -> {
                Surface(color = Color(0xFF111520), border = BorderStroke(1.dp, Color(0xFF232A3B)), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Dark Acoustic Studio Theme"); Switch(darkTheme, { onToggleDark() })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Left-Handed Fretboard"); Switch(leftHanded, { onToggleLeft() })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SongRowCard(song: SongEntry, isFav: Boolean, onOpen: () -> Unit, onToggleFav: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpen() },
        color = Color(0xFF111520),
        border = BorderStroke(1.dp, Color(0xFF202737)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF59E0B).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text(song.key, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B), fontFamily = FontFamily.Monospace)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(song.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${song.artist} • ${song.genre} • ${song.bpm} BPM", fontSize = 11.sp, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(if (isFav) "★" else "☆", fontSize = 20.sp, color = if (isFav) Color(0xFFF59E0B) else Color(0xFF64748B), modifier = Modifier.clickable { onToggleFav() }.padding(6.dp))
        }
    }
}