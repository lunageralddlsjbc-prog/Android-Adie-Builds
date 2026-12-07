package com.adie.guitarsongbook

import android.app.DownloadManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.io.File

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val audioUrl: String // Replace with direct URLs to authorized / royalty-free MP3 files
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MusicPlayerScreen()
                }
            }
        }
    }
}

@Composable
fun MusicPlayerScreen() {
    val context = LocalContext.current

    // Sample catalog (replace URLs with your own hosted or royalty-free direct .mp3 links)
    val fullCatalog = remember {
        listOf(
            Track("track_1", "Guitar Etude 1", "Public Domain", "https://example.com/audio/etude1.mp3"),
            Track("track_2", "Acoustic Warmup", "Creative Commons", "https://example.com/audio/warmup.mp3"),
            Track("track_3", "Fingerstyle Demo", "Royalty-Free", "https://example.com/audio/demo.mp3")
        )
    }

    var searchQuery by remember { mutableStateOf("") }
    var displayedTracks by remember { mutableStateOf(fullCatalog) }
    var currentIndex by remember { mutableStateOf(-1) }
    var statusText by remember { mutableStateOf("Select a track") }
    var isPlaying by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableStateOf(0) }
    var duration by remember { mutableStateOf(1) }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun getLocalFile(track: Track): File {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
        return File(dir, "${track.id}.mp3")
    }

    fun releasePlayer() {
        mediaPlayer?.release()
        mediaPlayer = null
        isPrepared = false
        isPlaying = false
    }

    fun playTrack(track: Track) {
        releasePlayer()
        val localFile = getLocalFile(track)
        val source = if (localFile.exists()) localFile.absolutePath else track.audioUrl
        val mode = if (localFile.exists()) "(Offline)" else "(Streaming)"

        statusText = "Loading: ${track.title} $mode"

        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            try {
                setDataSource(source)
                setOnPreparedListener { mp ->
                    isPrepared = true
                    duration = mp.duration.coerceAtLeast(1)
                    currentPosition = 0
                    mp.start()
                    isPlaying = true
                    statusText = "${track.title} - ${track.artist} $mode"
                }
                setOnCompletionListener {
                    isPlaying = false
                    currentPosition = 0
                }
                setOnErrorListener { _, _, _ ->
                    isPlaying = false
                    isPrepared = false
                    statusText = "Failed to load audio URL"
                    true
                }
                prepareAsync()
            } catch (e: Exception) {
                statusText = "Error: ${e.message}"
            }
        }
        mediaPlayer = player
    }

    fun downloadTrack(track: Track) {
        val localFile = getLocalFile(track)
        if (localFile.exists()) {
            Toast.makeText(context, "Already downloaded offline", Toast.LENGTH_SHORT).show()
            return
        }
        val request = DownloadManager.Request(Uri.parse(track.audioUrl)).apply {
            setTitle(track.title)
            setDescription("Downloading authorized audio...")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_MUSIC,
                "${track.id}.mp3"
            )
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)
        Toast.makeText(context, "Download started: ${track.title}", Toast.LENGTH_SHORT).show()
    }

    // Update Slider while playing
    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) {
                    currentPosition = mp.currentPosition
                }
            }
            delay(500)
        }
    }

    // Clean up MediaPlayer when screen closes
    DisposableEffect(Unit) {
        onDispose {
            releasePlayer()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Search Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search tracks") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = {
                val q = searchQuery.trim().lowercase()
                displayedTracks = if (q.isEmpty()) {
                    fullCatalog
                } else {
                    fullCatalog.filter {
                        it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
                    }
                }
            }) {
                Text("Search")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Track List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            itemsIndexed(displayedTracks) { index, track ->
                val isDownloaded = getLocalFile(track).exists()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable {
                            currentIndex = index
                            playTrack(track)
                        }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(track.title, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isDownloaded) "${track.artist} • Offline Ready" else track.artist,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Now Playing
        Text(text = statusText, fontWeight = FontWeight.Bold)

        // Progress Slider
        Slider(
            value = currentPosition.coerceIn(0, duration).toFloat(),
            onValueChange = { newPos ->
                currentPosition = newPos.toInt()
                if (isPrepared) {
                    mediaPlayer?.seekTo(currentPosition)
                }
            },
            valueRange = 0f..duration.toFloat(),
            modifier = Modifier.fillMaxWidth()
        )

        // Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(onClick = {
                if (displayedTracks.isNotEmpty()) {
                    currentIndex = if (currentIndex - 1 < 0) displayedTracks.size - 1 else currentIndex - 1
                    playTrack(displayedTracks[currentIndex])
                }
            }) {
                Text("Prev")
            }

            Button(onClick = {
                val mp = mediaPlayer
                if (mp != null && isPrepared) {
                    if (mp.isPlaying) {
                        mp.pause()
                        isPlaying = false
                    } else {
                        mp.start()
                        isPlaying = true
                    }
                } else if (displayedTracks.isNotEmpty()) {
                    currentIndex = 0
                    playTrack(displayedTracks[0])
                }
            }) {
                Text(if (isPlaying) "Pause" else "Play")
            }

            Button(onClick = {
                if (displayedTracks.isNotEmpty()) {
                    currentIndex = (currentIndex + 1) % displayedTracks.size
                    playTrack(displayedTracks[currentIndex])
                }
            }) {
                Text("Next")
            }

            Button(onClick = {
                if (currentIndex in displayedTracks.indices) {
                    downloadTrack(displayedTracks[currentIndex])
                } else {
                    Toast.makeText(context, "Select a track first", Toast.LENGTH_SHORT).show()
                }
            }) {
                Text("Download")
            }
        }
    }
}