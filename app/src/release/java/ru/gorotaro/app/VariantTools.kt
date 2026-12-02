@file:Suppress("UNUSED_PARAMETER")

package ru.gorotaro.app

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import ru.gorotaro.app.data.Settings
import ru.gorotaro.domain.Card

internal class VariantTools(vm: MainViewModel) {
    val versionLabel = "значения карт"

    fun readingMode() = "COMPOSED"
    fun normalizeRoute(route: String) = if (route == "debug") "home" else route
    fun routeTitle(route: String): String? = null
    fun backRoute(route: String) = "home"
    fun onRouteOpened(route: String) = Unit

    @Composable fun Screen(route: String, settings: Settings, cards: List<Card>, busy: Boolean) = Unit
    fun LazyListScope.variantSettingsItems() = Unit

    @Composable fun settingsControls(busy: Boolean) = VariantSettingsControls(
        interpretations = { Text("Встроенные толкования работают без интернета и дополнительных загрузок.") },
        privacy = {}
    )
}
