package com.audriga.yatagarasu.android.provider

import androidx.compose.runtime.Composable
import net.thunderbird.components.ui.bolt.theme.yatagarasu.YatagarasuBoltTheme
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider

internal class YtgFeatureThemeProvider : FeatureThemeProvider {
    @Composable
    override fun WithTheme(content: @Composable () -> Unit) {
        YatagarasuBoltTheme {
            content()
        }
    }

    @Composable
    override fun WithTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
        YatagarasuBoltTheme(darkTheme = darkTheme) {
            content()
        }
    }
}
