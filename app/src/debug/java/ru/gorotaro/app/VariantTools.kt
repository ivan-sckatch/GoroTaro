package ru.gorotaro.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.gorotaro.app.data.Settings
import ru.gorotaro.app.data.debugPreview
import ru.gorotaro.app.data.debugReport
import ru.gorotaro.app.data.reset
import ru.gorotaro.domain.Card
import ru.gorotaro.domain.Orientation
import ru.gorotaro.domain.Reading
import ru.gorotaro.domain.Spread
import java.io.ByteArrayOutputStream

internal class VariantTools(private val vm: MainViewModel) {
    val versionLabel = "отладочная версия"
    val debugReport = MutableStateFlow("")
    val debugPreview = MutableStateFlow<Reading?>(null)
    private var previewGeneration = 0

    fun readingMode() = vm.settings.value.mode
    fun normalizeRoute(route: String) = route
    fun routeTitle(route: String) = if (route == "debug") "Отладочное меню" else null
    fun backRoute(route: String) = if (route == "debug") "settings" else "home"

    fun onRouteOpened(route: String) {
        if (route != "debug") return
        clearDebugPreview()
        refreshDebug()
    }

    @Composable fun Screen(route: String, settings: Settings, cards: List<Card>, busy: Boolean) {
        if (route == "debug") DebugScreen(vm, settings, cards, busy)
    }

    fun LazyListScope.variantSettingsItems() {
        item {
            OutlinedButton(
                onClick = { vm.navigate("debug") },
                modifier = Modifier.fillMaxWidth().testTag("debug-menu-entry")
            ) { Text("Отладочное меню") }
        }
    }

    @Composable fun settingsControls(busy: Boolean): VariantSettingsControls {
        var showResetConfirmation by rememberSaveable { mutableStateOf(false) }
        val context = LocalContext.current.applicationContext
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importPackage(context, uri)
        }
        if (showResetConfirmation) {
            AlertDialog(
                onDismissRequest = { showResetConfirmation = false },
                title = { Text("Сбросить все личные данные?") },
                text = { Text("История, заметки, настройки и закреплённые расклады будут удалены. Действие необратимо.") },
                confirmButton = {
                    TextButton(onClick = { reset(); showResetConfirmation = false }) { Text("Сбросить") }
                },
                dismissButton = { TextButton(onClick = { showResetConfirmation = false }) { Text("Отмена") } }
            )
        }
        return VariantSettingsControls(
            interpretations = {
                Text("Прототип позволяет использовать составные тексты и подготовленные толкования. Тестовые параметры доступны в отладочном меню.")
                PrimaryButton("Установить набор толкований", !busy) {
                    importer.launch(arrayOf("application/zip", "application/octet-stream"))
                }
            },
            privacy = {
                OutlinedButton(onClick = { showResetConfirmation = true }) { Text("Сбросить личные данные") }
            }
        )
    }

    private fun importPackage(context: Context, uri: Uri) {
        if (vm.busy.value) return
        vm.busy.value = true
        vm.work {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= 64 * 1024 * 1024) { "Пакет больше 64 МБ" }
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    } ?: error("Не удалось открыть пакет")
                }
                ContentImporter(vm.repo.db, context).import(bytes)
                vm.message.value = "Пакет проверен и установлен"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                vm.error.value = e.message ?: "Ошибка чтения пакета"
            } finally {
                vm.busy.value = false
            }
        }
    }

    fun refreshDebug() = vm.work { debugReport.value = vm.repo.debugReport() }

    fun previewDebug(spread: Spread, ids: List<String>, orientations: List<Orientation>, variant: String) {
        val generation = ++previewGeneration
        vm.work {
            val result = vm.repo.debugPreview(spread, ids, orientations, variant)
            if (generation == previewGeneration) debugPreview.value = result
        }
    }

    fun clearDebugPreview() {
        previewGeneration++
        debugPreview.value = null
    }

    private fun reset() = vm.work {
        vm.noteJob?.cancel()
        vm.noteMutex.withLock {
            vm.clearDraft()
            vm.repo.reset()
        }
        vm.settingsStore.reset()
        vm.reading.value = null
        vm.cancelRestore()
        clearDebugPreview()
        with(vm.saved) {
            remove<String>("readingId")
            remove<String>("requestId")
            set("question", "")
            set("topic", "general")
            set("a", "Сделать")
            set("b", "Подождать")
        }
        vm.searchHistory("")
        vm.favoritesOnly(false)
        vm.filter.value = null
        vm.navigate("home")
    }
}
