package com.adie.musicxbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                GeneratedAppRoot()
            }
        }
    }
}

@Composable
fun GeneratedAppRoot() {
    var currentScreen by remember { mutableStateOf("HomeScreen") }
    var inputState by remember { mutableStateOf("") }
    var switchState by remember { mutableStateOf(true) }
    var sliderState by remember { mutableFloatStateOf(0.5f) }
    var dialogMessage by remember { mutableStateOf<String?>(null) }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Musicxbox - " + currentScreen)
            Text("GuitarSongbook Workspace")
            Card { Text("NDK + Jetpack Compose Active", modifier = Modifier.padding(12.dp)) }

            Button(onClick = { dialogMessage = "Executed from GuitarSongbook" }) {
                Text("Execute Primary Action")
            }

        }
    }
    if (dialogMessage != null) {
        AlertDialog(
            onDismissRequest = { dialogMessage = null },
            confirmButton = { TextButton(onClick = { dialogMessage = null }) { Text("OK") } },
            title = { Text("Musicxbox") },
            text = { Text(dialogMessage ?: "") }
        )
    }
}