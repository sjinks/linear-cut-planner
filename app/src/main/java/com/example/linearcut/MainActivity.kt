package com.example.linearcut

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(colorScheme = if (dark) PlannerDark else PlannerLight) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Planner(viewModel())
                }
            }
        }
    }
}

private val PlannerLight = lightColorScheme(
    primary = Color(
        0xFF00685E
    ),
    onPrimary = Color.White, primaryContainer = Color(0xFFBCEDE3), onPrimaryContainer = Color(0xFF002D27),
    secondary = Color(
        0xFF415F5D
    ),
    onSecondary = Color.White, secondaryContainer = Color(0xFFD7E9E6), onSecondaryContainer = Color(0xFF163331),
    tertiary = Color(
        0xFF79562B
    ),
    onTertiary = Color.White, tertiaryContainer = Color(0xFFFFDDB2), onTertiaryContainer = Color(0xFF2D1600),
    background = Color(
        0xFFF3F6F5
    ),
    onBackground = Color(0xFF172725), surface = Color.White, onSurface = Color(0xFF172725),
    surfaceVariant = Color(
        0xFFE0E9E6
    ),
    onSurfaceVariant = Color(0xFF354B47), outline = Color(0xFF687D77), outlineVariant = Color(0xFF687D77)
)
private val PlannerDark = darkColorScheme(
    primary = Color(
        0xFF83D6C6
    ),
    onPrimary = Color(0xFF00382F), primaryContainer = Color(0xFF005047), onPrimaryContainer = Color(0xFFBCEDE3),
    secondary = Color(0xFFB5CDC8), secondaryContainer = Color(0xFF304C48), onSecondaryContainer = Color(0xFFD7E9E6),
    tertiary = Color(
        0xFFEFC18B
    ),
    onTertiary = Color(0xFF432C10), tertiaryContainer = Color(0xFF5F431F), onTertiaryContainer = Color(0xFFFFDDB2),
    background = Color(
        0xFF101D1B
    ),
    onBackground = Color(0xFFDEEBE6), surface = Color(0xFF192926), onSurface = Color(0xFFDEEBE6),
    surfaceVariant = Color(
        0xFF354B47
    ),
    onSurfaceVariant = Color(0xFFCFDCD6), outline = Color(0xFF8BA29A), outlineVariant = Color(0xFF8BA29A)
)
