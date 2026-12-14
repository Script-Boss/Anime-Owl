package com.scriptboss.animeowl.ui

import android.graphics.Color as AColor
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.scriptboss.animeowl.AppViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { CookieManager.getInstance().setAcceptCookie(true) }
        setContent {
            val vm: AppViewModel = viewModel()
            val dark = when (vm.theme) {
                "light" -> false
                "system" -> isSystemInDarkTheme()
                else -> true
            }
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT)
                else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                this@MainActivity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            AnimeOwlTheme(accent = accents[vm.accent.coerceIn(accents.indices)], amoled = vm.amoled, dark = dark) {
                AppRoot(vm)
            }
        }
    }
}
