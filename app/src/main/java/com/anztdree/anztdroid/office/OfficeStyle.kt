package com.anztdree.anztdroid.office

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Kustomisasi kantor 3D: warna ruangan (dinding, lantai, meja, cahaya layar),
 * penampilan karakter asisten (kulit, rambut, baju, celana) dan waktu siang/malam.
 * Disimpan lokal di SharedPreferences sehingga kantor terasa milik pemilik.
 */
data class OfficeStyle(
    val wall: Int = 0xFF0B1B3F.toInt(),
    val floor: Int = 0xFF12274A.toInt(),
    val desk: Int = 0xFF7A4B2A.toInt(),
    val glow: Int = 0xFF41C6E8.toInt(),
    val skin: Int = 0xFFE0A97D.toInt(),
    val hair: Int = 0xFF1E1B18.toInt(),
    val shirt: Int = 0xFF3FCB80.toInt(),
    val pants: Int = 0xFF1F2A44.toInt(),
    val night: Boolean = false,
)

/**
 * Penyimpanan gaya kantor (pola tunggal, seperti FeatureFlags).
 */
class OfficeStyleStore private constructor(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _style = MutableStateFlow(load())
    val style: StateFlow<OfficeStyle> = _style.asStateFlow()

    private fun load(): OfficeStyle = OfficeStyle(
        wall = prefs.getInt("wall", OfficeStyle().wall),
        floor = prefs.getInt("floor", OfficeStyle().floor),
        desk = prefs.getInt("desk", OfficeStyle().desk),
        glow = prefs.getInt("glow", OfficeStyle().glow),
        skin = prefs.getInt("skin", OfficeStyle().skin),
        hair = prefs.getInt("hair", OfficeStyle().hair),
        shirt = prefs.getInt("shirt", OfficeStyle().shirt),
        pants = prefs.getInt("pants", OfficeStyle().pants),
        night = prefs.getBoolean("night", false),
    )

    fun edit(change: (OfficeStyle) -> OfficeStyle) = _style.update(change)

    fun save(current: OfficeStyle) {
        prefs.edit()
            .putInt("wall", current.wall).putInt("floor", current.floor).putInt("desk", current.desk).putInt("glow", current.glow)
            .putInt("skin", current.skin).putInt("hair", current.hair).putInt("shirt", current.shirt).putInt("pants", current.pants)
            .putBoolean("night", current.night)
            .apply()
    }

    companion object {
        private const val FILE = "office_style"
        @Volatile private var instance: OfficeStyleStore? = null
        fun get(context: Context): OfficeStyleStore =
            instance ?: synchronized(this) { instance ?: OfficeStyleStore(context).also { instance = it } }
    }
}
