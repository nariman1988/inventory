package com.nardeban.inventory.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nardeban.inventory.audio.MusicPlayer
import com.nardeban.inventory.audio.Sounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MusicDialog(onClose: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var tracks by remember { mutableStateOf(MusicPlayer.tracks(context)) }
    var message by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val added = withContext(Dispatchers.IO) { MusicPlayer.import(context, uri) }
            message = if (added) "" else "Use mp3, ogg, m4a or wav"
            tracks = MusicPlayer.tracks(context)
        }
    }

    Dialog(onDismissRequest = onClose) {
        McPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                McText("Music")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    McButton(
                        "Loop all",
                        { MusicPlayer.setLoopAll(context) },
                        Modifier.weight(1f),
                        highlighted = !MusicPlayer.shuffle && !MusicPlayer.loopOne
                    )
                    McButton(
                        "Shuffle",
                        { MusicPlayer.toggleShuffle(context) },
                        Modifier.weight(1f),
                        highlighted = MusicPlayer.shuffle
                    )
                }
                McButton(
                    if (MusicPlayer.loopOne) "Loop one: ON" else "Loop one",
                    { MusicPlayer.toggleLoopOne(context) },
                    Modifier.fillMaxWidth(),
                    highlighted = MusicPlayer.loopOne
                )
                if (MusicPlayer.loopOne) {
                    val selectedTitle = tracks.firstOrNull { it.key == MusicPlayer.current }?.title
                    McText(
                        if (selectedTitle == null) "Select a song; only that song will repeat." else "Looping only: $selectedTitle",
                        size = 14.dp
                    )
                }
                if (tracks.isEmpty()) McText("No songs yet")
                tracks.forEach { track ->
                    val playing = MusicPlayer.current == track.key
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        McButton(
                            if (playing) "Stop: ${track.title}" else track.title,
                            { if (playing) MusicPlayer.stop() else MusicPlayer.play(context, track) },
                            Modifier.weight(1f),
                            highlighted = playing
                        )
                        // only songs added from the phone can be removed
                        val file = track.file
                        if (file != null) {
                            McButton("X", {
                                if (playing) MusicPlayer.stop()
                                file.delete()
                                tracks = MusicPlayer.tracks(context)
                            }, face = Mc.Danger)
                        }
                    }
                }
                if (message.isNotEmpty()) McText(message)
                McButton("Add from phone", { picker.launch("audio/*") }, Modifier.fillMaxWidth())
                McButton(
                    if (Sounds.enabled) "Click sounds: ON" else "Click sounds: OFF",
                    { Sounds.toggle() }, Modifier.fillMaxWidth()
                )
                McButton("Done", onClose, Modifier.fillMaxWidth())
            }
        }
    }
}
