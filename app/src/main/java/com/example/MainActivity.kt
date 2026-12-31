package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.screens.MainScreen
import com.example.data.MusicPlayerManager
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp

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
    try {
      setContent {
        MyApplicationTheme {
          MainScreen()
        }
      }
    } catch (t: Throwable) {
      // Safe-mode fallback: never die on open without a visible screen.
      com.example.data.CrashLog.log(this, "STARTUP SAFE MODE", t)
      setContent {
        MyApplicationTheme {
          androidx.compose.material3.Surface {
            androidx.compose.foundation.layout.Column(
              modifier = androidx.compose.ui.Modifier.padding(24.dp),
              verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
            ) {
              androidx.compose.material3.Text("MuZik safe mode")
              androidx.compose.material3.Text("Startup hit a problem. Your music and data are safe. Share the crash log from Profile after reopening, or restart the app.")
              androidx.compose.material3.Button(onClick = { recreate() }) {
                androidx.compose.material3.Text("Retry")
              }
            }
          }
        }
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
