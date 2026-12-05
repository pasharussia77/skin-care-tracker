package com.pasha.skincare

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.pasha.skincare.ui.SkinApp

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFFD86B94),
                    onPrimary = Color.White,
                    secondary = Color(0xFF5E8BD6),
                    background = Color(0xFFFBF6FF),
                    surface = Color(0xFFFFFFFF),
                ),
            ) {
                SkinApp(vm)
            }
        }
    }
}
