package com.julesmeister.staffless

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.julesmeister.staffless.ui.StaffApp
import com.julesmeister.staffless.ui.theme.StaffTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { StaffTheme { StaffApp() } }
    }
}
