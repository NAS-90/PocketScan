package dev.xj16.pocketscan.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hält die vom Nutzer verwalteten Bereiche (Privat, Dienstlich, Sonstiges und
 * eigene) samt Kategorien und Bezahlarten. Alles bleibt lokal in
 * SharedPreferences; die reine Logik steckt in [AreaOps]/[AreaCodec].
 */
class AreaStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("pocketscan_areas", Context.MODE_PRIVATE)

    private val _areas = MutableStateFlow(load())
    val areas: StateFlow<List<AreaConfig>> = _areas.asStateFlow()

    /** Zuletzt benutzter Bereich – wird beim nächsten Scan vorausgewählt. */
    var lastArea: String
        get() = prefs.getString(KEY_LAST, null) ?: AreaDefaults.DIENSTLICH
        set(value) { prefs.edit().putString(KEY_LAST, value).apply() }

    fun find(name: String): AreaConfig? = _areas.value.firstOrNull { it.name == name }

    /** Bereich für einen neuen Beleg: zuletzt benutzter, sonst der erste. */
    fun defaultArea(): AreaConfig = find(lastArea) ?: _areas.value.first()

    fun update(transform: (List<AreaConfig>) -> List<AreaConfig>) {
        val next = transform(_areas.value)
        if (next.isEmpty() || next == _areas.value) return
        _areas.value = next
        prefs.edit().putString(KEY_AREAS, AreaCodec.encode(next)).apply()
    }

    fun resetDefaults() {
        _areas.value = AreaDefaults.defaults()
        prefs.edit().remove(KEY_AREAS).putBoolean(KEY_MIGRATED, true).apply()
    }

    private fun load(): List<AreaConfig> {
        val raw = prefs.getString(KEY_AREAS, null) ?: return AreaDefaults.defaults()
        val decoded = AreaCodec.decode(raw).ifEmpty { return AreaDefaults.defaults() }
        if (prefs.getBoolean(KEY_MIGRATED, false)) return decoded
        val cleaned = AreaDefaults.normalize(decoded)
        prefs.edit().putString(KEY_AREAS, AreaCodec.encode(cleaned)).putBoolean(KEY_MIGRATED, true).apply()
        return cleaned
    }

    private companion object {
        const val KEY_AREAS = "areas_v1"
        const val KEY_LAST = "last_area"
        const val KEY_MIGRATED = "migrated_v3"
    }
}
