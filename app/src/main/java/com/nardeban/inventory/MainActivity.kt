package com.nardeban.inventory

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.nardeban.inventory.audio.MusicPlayer
import com.nardeban.inventory.audio.Sounds
import com.nardeban.inventory.data.InventoryStore
import com.nardeban.inventory.ui.InventoryScreen
import com.nardeban.inventory.ui.LoadingScreen
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Sounds.init(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val store = remember { InventoryStore(applicationContext) }
            var loaded by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                if (!loaded) {
                    delay(1200)
                    loaded = true
                }
            }
            LaunchedEffect(loaded) {
                if (loaded) {
                    MusicPlayer.startAutoPlay(applicationContext)
                }
            }
            Crossfade(targetState = loaded, animationSpec = tween(220), label = "loading") { done ->
                if (done) InventoryScreen(store) else LoadingScreen(onSkip = { loaded = true })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        MusicPlayer.resume()
    }

    override fun onStop() {
        MusicPlayer.pause()
        super.onStop()
    }
}
