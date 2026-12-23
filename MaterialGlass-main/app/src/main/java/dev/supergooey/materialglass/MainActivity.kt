package dev.supergooey.materialglass

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.supergooey.materialglass.scenes.LandingScreen
import dev.supergooey.materialglass.scenes.sceneContent
import dev.supergooey.materialglass.ui.theme.MaterialGlassTheme

private const val EXTRA_SCENE = "scene"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialGlassTheme {
                // `adb shell am start ... --es scene Photos` opens straight
                // into a prototype or component page (by its enum name),
                // skipping the landing screen.
                var current by rememberSaveable {
                    mutableStateOf(intent.getStringExtra(EXTRA_SCENE)?.takeIf { sceneContent(it) != null })
                }
                val content = current?.let(::sceneContent)
                if (content == null) {
                    LandingScreen(onOpen = { current = it })
                } else {
                    BackHandler { current = null }
                    content()
                }
            }
        }
    }
}
