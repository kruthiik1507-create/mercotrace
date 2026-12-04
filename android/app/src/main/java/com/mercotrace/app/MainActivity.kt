package com.mercotrace.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.mercotrace.app.ui.login.LoginScreen
import com.mercotrace.app.ui.main.MainScreen
import com.mercotrace.app.ui.theme.MercotraceTheme
import com.mercotrace.app.ui.theme.LocalExtra

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val session = (application as MercotraceApp).session
        setContent {
            val darkPref by session.darkMode.collectAsState()
            val user by session.user.collectAsState()
            MercotraceTheme(darkPref) {
                val dark = LocalExtra.current.dark
                val toggle = { session.setDark(!dark) }
                if (user == null) LoginScreen(dark, toggle) else MainScreen(dark, toggle)
            }
        }
    }
}
