package com.joker.netgate.ui.localization

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.joker.netgate.core.model.AppLanguage
import java.util.Locale

private val LocalLocalizedContext = staticCompositionLocalOf<Context> {
    error("LocalLocalizedContext is not provided")
}

/**
 * Provides instant runtime switching between Arabic (RTL) and English (LTR)
 * without forcing an Activity recreation.
 */
@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, language) {
        val locale = Locale.forLanguageTag(language.tag)
        val config = Configuration(baseContext.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        baseContext.createConfigurationContext(config)
    }
    val direction = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalLocalizedContext provides localizedContext,
        LocalLayoutDirection provides direction,
        content = content,
    )
}

@Composable
fun tr(@StringRes resId: Int): String = LocalLocalizedContext.current.getString(resId)
