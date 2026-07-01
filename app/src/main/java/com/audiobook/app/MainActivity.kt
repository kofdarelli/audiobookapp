package com.audiobook.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.audiobook.app.download.Downloads
import com.audiobook.app.playback.PlayerConnection
import com.audiobook.app.ui.LibraryScreen
import com.audiobook.app.ui.LibraryViewModel
import com.audiobook.app.ui.PlayerScreen
import com.audiobook.app.ui.theme.AudiobookTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestNotificationPermissionIfNeeded()
        PlayerConnection.connect(this)

        // App opened via "Share" from the YouTube app: start the download right away.
        extractSharedUrl(intent)?.let { startSharedDownload(it) }

        setContent {
            AudiobookTheme {
                val navController = rememberNavController()
                NavHost(navController = navController, startDestination = "library") {
                    composable("library") {
                        val viewModel: LibraryViewModel = viewModel()
                        LibraryScreen(
                            viewModel = viewModel,
                            onOpenBook = { bookId -> navController.navigate("player/$bookId") },
                        )
                    }
                    composable("player/{bookId}") {
                        PlayerScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractSharedUrl(intent)?.let { startSharedDownload(it) }
    }

    private fun startSharedDownload(url: String) {
        Downloads.enqueue(this, url)
        Toast.makeText(this, getString(R.string.share_hint), Toast.LENGTH_LONG).show()
    }

    private fun extractSharedUrl(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return null
        return Regex("https?://\\S+").find(text)?.value
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
