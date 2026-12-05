package com.goenc.healthsheetsync.data

import android.content.Context
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeParseException

internal class BirthDateSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("health_profile_settings", Context.MODE_PRIVATE)

    fun load(): LocalDate? = parseBirthDate(preferences.getString("birth_date", null).orEmpty(), LocalDate.now())

    fun save(birthDate: LocalDate) {
        preferences.edit().putString("birth_date", birthDate.toString()).apply()
    }
}

internal fun parseBirthDate(text: String, today: LocalDate): LocalDate? = try {
    val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).trim().replace('−', '-')
    LocalDate.parse(normalized).takeIf { it.year > 0 && !it.isAfter(today) }
} catch (_: DateTimeParseException) {
    null
}
