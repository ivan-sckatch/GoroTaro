package ru.gorotaro.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import ru.gorotaro.app.BuildConfig
import ru.gorotaro.domain.*

internal suspend fun ReadingRepository.installSampleContent(context: Context) {
    val dao = db.dao()
    if (dao.meta("demoInstalled") == null) {
        val root = json.parseToJsonElement(context.assets.open("sample_content.json").bufferedReader().use { it.readText() }).jsonObject
        val records = json.decodeFromJsonElement<List<ExactRecord>>(root.getValue("records"))
        dao.saveExact(records.map { ExactEntity(it.comboKey, "demo-1", json.encodeToString(it)) })
        dao.saveMeta(MetaEntity("demoInstalled", "true"))
    }
}

internal suspend fun ReadingRepository.interpretationVersion(mode: String): String {
    if (mode == "COMPOSED") return "composed-local-5"
    require(mode == "EXACT") { "Неизвестный режим толкования" }
    val dao = db.dao()
    val active = dao.meta("activeVersion")?.value
    require(active != null && dao.meta("activeOrientationMode")?.value == "on") { "Для нового расклада установите набор толкований с обоими положениями карт в настройках." }
    return active
}

internal suspend fun ReadingRepository.exactInterpretation(mode: String, key: String, version: String): ExactRecord? {
    if (mode != "EXACT") return null
    val record = db.dao().exact(key, version) ?: error("Толкование этой комбинации пока недоступно в установленном пакете")
    return json.decodeFromString<ExactRecord>(record.snapshot)
}

internal suspend fun ReadingRepository.reset() = withContext(Dispatchers.IO) {
    db.withTransaction {
        val dao = db.dao()
        dao.clearReadings()
        dao.clearBags()
    }
}

internal suspend fun SettingsStore.reset() { context.settingsData.edit { it.clear() } }

internal suspend fun ReadingRepository.debugReport(): String = withContext(Dispatchers.IO) {
    val dao = db.dao()
    db.withTransaction {
        val active = dao.meta("activeVersion")?.value
        val latest = dao.latest(Spread.GENERAL.id)
        val now = engine.clock.millis()
        val zone = engine.zones.zone()
        buildString {
            appendLine("ГороТаро ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · debug")
            appendLine("Android ${android.os.Build.VERSION.RELEASE} · API ${android.os.Build.VERSION.SDK_INT}")
            appendLine("Время: ${java.time.Instant.ofEpochMilli(now).atZone(zone)}")
            appendLine("Часовой пояс: ${zone.id}")
            appendLine("Период дня: ${engine.period(Spread.DAY)}")
            appendLine("Период недели: ${engine.period(Spread.WEEK)}")
            appendLine("Карты: ${dao.cards().size}")
            appendLine("EXACT-пакет: ${active ?: "не установлен"}")
            appendLine("Положения EXACT: ${dao.meta("activeOrientationMode")?.value ?: "—"}")
            appendLine("Комбинации в активном EXACT: ${active?.let { dao.exactCount(it) } ?: 0}")
            appendLine("Расклады в истории: ${dao.visibleReadingCount()}")
            appendLine("Скрытые снимки: ${dao.hiddenReadingCount()}")
            appendLine("Мешки вариантов: ${dao.bagCount()}")
            appendLine("Общий расклад: ${if (latest != null && GeneralCooldown.active(latest.createdAt, now)) "пауза до ${java.time.Instant.ofEpochMilli(GeneralCooldown.availableAt(latest.createdAt)).atZone(zone)}" else "доступен"}")
        }
    }
}

// Read-only preview: does not draw randomly, advance bags or unlock saved periods.
internal suspend fun ReadingRepository.debugPreview(spread: Spread, cardIds: List<String>, orientations: List<Orientation>, variant: String): Reading = withContext(Dispatchers.IO) {
    val dao = db.dao()
    require(cardIds.size == spread.positions.size && orientations.size == cardIds.size)
    require(cardIds.distinct().size == cardIds.size) { "Выберите разные карты для каждой позиции" }
    require(variant in listOf("c1", "c2", "c3"))
    val deck = dao.cards().map { json.decodeFromString<Card>(it.snapshot) }.associateBy { it.cardId }
    val selected = cardIds.map { requireNotNull(deck[it]) { "Карта не найдена" } }
    Reading(
        id = "debug-preview", requestId = null, periodKey = null,
        createdAt = engine.clock.millis(), zoneId = engine.zones.zone().id,
        spreadId = spread.id, cards = selected, comboKey = comboKey(spread, selected, orientations, "on"),
        variantId = variant, contentVersion = "composed-local-5", engineVersion = "5", mode = "COMPOSED",
        optionA = if (spread == Spread.DECISION) "Сделать" else "",
        optionB = if (spread == Spread.DECISION) "Подождать" else "",
        interpretation = ComposedResolver.resolve(spread, selected, variant, orientations).render("Сделать", "Подождать"),
        revealed = selected.indices.toSet(), orientations = orientations
    )
}