@file:Suppress("UNUSED_PARAMETER")

package ru.gorotaro.app.data

import android.content.Context
import ru.gorotaro.domain.ExactRecord

internal suspend fun ReadingRepository.installSampleContent(context: Context) = Unit

internal suspend fun ReadingRepository.interpretationVersion(mode: String): String {
    require(mode == "COMPOSED") { "Неизвестный режим толкования" }
    return "composed-local-5"
}

internal suspend fun ReadingRepository.exactInterpretation(mode: String, key: String, version: String): ExactRecord? = null
