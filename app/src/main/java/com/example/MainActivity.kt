package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.screens.MainScreen
import com.example.data.MusicPlayerManager

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    com.example.data.CrashLog.install(this)
    enableEdgeToEdge()
    
    // Request notification permission on Android 13+ to ensure background notifications display correctly
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        if (checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(permission), 4591)
        }
    }

    handleIntent(intent)
    setContent {
      MyApplicationTheme {
        MainScreen()
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleIntent(intent)
  }

  private fun handleIntent(intent: Intent?) {
    val openScreen = intent?.getStringExtra("OPEN_SCREEN")
    if (openScreen != null) {
      MusicPlayerManager.setScreen(openScreen)
    }
  }

  override fun onStart() {
    super.onStart()
    MusicPlayerManager.setAppForeground(true)
  }

  override fun onStop() {
    super.onStop()
    MusicPlayerManager.setAppForeground(false)
  }
}
