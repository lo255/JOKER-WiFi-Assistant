package com.joker.netgate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.netgate.ui.MainViewModel
import com.joker.netgate.ui.PhaseOneScreen
import com.joker.netgate.ui.localization.ProvideAppLanguage
import com.joker.netgate.ui.theme.JokerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            val language by viewModel.language.collectAsStateWithLifecycle()
            val networkState by viewModel.networkState.collectAsStateWithLifecycle()

            JokerTheme {
                ProvideAppLanguage(language = language) {
                    PhaseOneScreen(
                        language = language,
                        onToggleLanguage = viewModel::toggleLanguage,
                        networkState = networkState,
                        onRefreshNetwork = viewModel::refreshNetwork,
                    )
                }
            }
        }
    }
}
