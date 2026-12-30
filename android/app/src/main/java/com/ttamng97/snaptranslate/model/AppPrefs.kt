package com.ttamng97.snaptranslate.model

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(
    val timestamp: Long,
    val sourceLang: String,
    val targetLang: String,
    val original: String,
    val translated: String
)

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("snap_translate_prefs", Context.MODE_PRIVATE)

    var targetLang: String
        get() = prefs.getString("target_lang", "fr") ?: "fr"
        set(value) = prefs.edit().putString("target_lang", value).apply()

    var secondaryLang: String
        get() = prefs.getString("secondary_lang", "en") ?: "en"
        set(value) = prefs.edit().putString("secondary_lang", value).apply()

    var ocrScript: String
        get() = prefs.getString("ocr_script", "auto") ?: "auto"
        set(value) = prefs.edit().putString("ocr_script", value).apply()

    var inPlaceByDefault: Boolean
        get() = prefs.getBoolean("in_place_default", false)
        set(value) = prefs.edit().putBoolean("in_place_default", value).apply()

    var magnifierDelayMs: Int
        // Default 0.6 s: lets the user scroll first, then hold still for the lens.
        get() = prefs.getInt("magnifier_delay_ms", 600).coerceIn(0, 2000)
        set(value) = prefs.edit().putInt("magnifier_delay_ms", value.coerceIn(0, 2000)).apply()

    var magnifierZoom: Float
        get() = prefs.getFloat("magnifier_zoom", 2.5f).coerceIn(1.5f, 4f)
        set(value) = prefs.edit().putFloat("magnifier_zoom", value.coerceIn(1.5f, 4f)).apply()

    var magnifierDiameterDp: Int
        get() = prefs.getInt("magnifier_diameter_dp", 320).coerceIn(180, 420)
        set(value) = prefs.edit().putInt("magnifier_diameter_dp", value.coerceIn(180, 420)).apply()

    /** Gap between fingertip and bottom of lens circle (thumb clearance). */
    var magnifierOffsetDp: Int
        get() = prefs.getInt("magnifier_offset_dp", 132).coerceIn(84, 196)
        set(value) = prefs.edit().putInt("magnifier_offset_dp", value.coerceIn(84, 196)).apply()

    /** true = native scroll (overlay not touchable, lens from pastille); false = hold anywhere (accessibility). */
    /**
     * Lens opacity, percent, reinforced scale 40..200 (0.2.9).
     * Migration: an old stored 100 (the former maximum, and the default)
     * becomes 200, the new reinforced maximum Mika asked to try. Any
     * deliberately lower old choice (40..95) is kept as-is. The flag
     * prevents a later deliberate 100 from being migrated again.
     */
    var magnifierOpacityPercent: Int
        get() {
            if (!prefs.getBoolean("magnifier_opacity_scale_200", false)) {
                val old = prefs.getInt("magnifier_opacity_percent", 100).coerceIn(40, 100)
                val migrated = if (old >= 100) 200 else old
                prefs.edit()
                    .putInt("magnifier_opacity_percent", migrated)
                    .putBoolean("magnifier_opacity_scale_200", true)
                    .apply()
                return migrated
            }
            return prefs.getInt("magnifier_opacity_percent", 200).coerceIn(40, 200)
        }
        set(value) = prefs.edit()
            .putInt("magnifier_opacity_percent", value.coerceIn(40, 200))
            .putBoolean("magnifier_opacity_scale_200", true)
            .apply()

    var magnifierNativeScroll: Boolean
        get() = prefs.getBoolean("magnifier_native_scroll", true)
        set(value) = prefs.edit().putBoolean("magnifier_native_scroll", value).apply()

    var magnifierToolbarMinimized: Boolean
        get() = prefs.getBoolean("magnifier_toolbar_minimized", false)
        set(value) = prefs.edit().putBoolean("magnifier_toolbar_minimized", value).apply()

    var magnifierPastilleXFraction: Float
        get() = prefs.getFloat("magnifier_pastille_x", 0.88f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat("magnifier_pastille_x", value.coerceIn(0f, 1f)).apply()

    var magnifierPastilleYFraction: Float
        get() = prefs.getFloat("magnifier_pastille_y", 0.06f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat("magnifier_pastille_y", value.coerceIn(0f, 1f)).apply()

    var smartAutoFlip: Boolean
        get() = prefs.getBoolean("smart_auto_flip", true)
        set(value) = prefs.edit().putBoolean("smart_auto_flip", value).apply()

    fun addHistory(sourceLang: String, targetLang: String, original: String, translated: String) {
        val cleanOrig = original.trim()
        val cleanTrans = translated.trim()
        if (cleanOrig.isEmpty() || cleanTrans.isEmpty()) return

        val list = getHistory().toMutableList()
        if (list.firstOrNull()?.original == cleanOrig && list.firstOrNull()?.targetLang == targetLang) {
            return
        }
        list.add(
            0,
            HistoryItem(
                timestamp = System.currentTimeMillis(),
                sourceLang = sourceLang,
                targetLang = targetLang,
                original = cleanOrig,
                translated = cleanTrans
            )
        )
        val trimmed = list.take(60)
        val arr = JSONArray()
        for (item in trimmed) {
            arr.put(
                JSONObject().apply {
                    put("ts", item.timestamp)
                    put("sl", item.sourceLang)
                    put("tl", item.targetLang)
                    put("orig", item.original)
                    put("trans", item.translated)
                }
            )
        }
        prefs.edit().putString("history_json", arr.toString()).apply()
    }

    fun getHistory(): List<HistoryItem> {
        val raw = prefs.getString("history_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        HistoryItem(
                            timestamp = obj.optLong("ts"),
                            sourceLang = obj.optString("sl", "auto"),
                            targetLang = obj.optString("tl", "fr"),
                            original = obj.optString("orig"),
                            translated = obj.optString("trans")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearHistory() {
        prefs.edit().remove("history_json").apply()
    }

    companion object {
        val TARGET_LANGUAGES = listOf(
            "fr" to "Français",
            "en" to "English",
            "vi" to "Vietnamien",
            "zh-CN" to "Chinois simplifié",
            "ja" to "Japonais",
            "ko" to "Coréen",
            "de" to "Deutsch",
            "ru" to "Русский",
            "th" to "ไทย"
        )

        val OCR_SCRIPTS = listOf(
            "latin" to "Latin (anglais / français / allemand)"
        )
    }
}
