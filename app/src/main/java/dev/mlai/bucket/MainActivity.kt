package dev.mlai.bucket

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.mlai.bucket.ui.BucketApp
import dev.mlai.bucket.ui.DiagnosticsScreen
import dev.mlai.bucket.ui.theme.BucketTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            BucketTheme {
                var showDiagnostics by rememberSaveable { mutableStateOf(false) }
                if (showDiagnostics) {
                    DiagnosticsScreen(onClose = { showDiagnostics = false })
                } else {
                    BucketApp(onOpenDiagnostics = { showDiagnostics = true })
                }
            }
        }
    }
}
