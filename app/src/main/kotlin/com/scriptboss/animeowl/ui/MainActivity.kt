package com.scriptboss.animeowl.ui

import android.graphics.Color as AColor
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.scriptboss.animeowl.AppViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
        )
        runCatching { CookieManager.getInstance().setAcceptCookie(true) }
        setContent {
            val vm: AppViewModel = viewModel()
            AnimeOwlTheme(accent = accents[vm.accent.coerceIn(accents.indices)], amoled = vm.amoled) {
                AppRoot(vm)
            }
        }
    }
}
