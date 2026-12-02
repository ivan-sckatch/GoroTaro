package ru.gorotaro.app

import androidx.compose.runtime.Composable

internal class VariantSettingsControls(
    val interpretations: @Composable () -> Unit,
    val privacy: @Composable () -> Unit
)
