package dev.plume

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import dev.plume.wallpaper.importWallpaperUri

/**
 * Translucent share target for `ACTION_SEND` (image MIME types). Imports the shared image into Plume's
 * wallpaper directory off the UI thread and hands it to [MainActivity] without disrupting Home state.
 */
class SetWallpaperActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incoming = intent
        val uri = extractImageUri(incoming)
        if (uri == null || uri.scheme != "content") {
            Toast.makeText(applicationContext, R.string.wallpaper_import_failed, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val app = applicationContext
        val dir = app.getExternalFilesDir("wallpapers")
        if (dir == null) {
            Toast.makeText(app, R.string.wallpaper_import_failed, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val resolver = app.contentResolver
        val ui = Handler(Looper.getMainLooper())
        Thread({
            val saved = importWallpaperUri(resolver, uri, dir)
            ui.post {
                if (saved == null) {
                    Toast.makeText(app, R.string.wallpaper_import_failed, Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(app, R.string.wallpaper_set_done, Toast.LENGTH_SHORT).show()
                    val home = Intent(app, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra(EXTRA_APPLY_WALLPAPER, "file:${saved.name}")
                    }
                    app.startActivity(home)
                }
                if (!isFinishing && !isDestroyed) finish()
            }
        }, "wallpaper-share").start()
    }

    private fun extractImageUri(i: Intent?): Uri? {
        if (i?.action != Intent.ACTION_SEND) return null
        if (i.type?.startsWith("image/") != true) return null
        return if (Build.VERSION.SDK_INT >= 33) {
            i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
    }

    companion object {
        const val EXTRA_APPLY_WALLPAPER = "dev.plume.APPLY_WALLPAPER"
    }
}
