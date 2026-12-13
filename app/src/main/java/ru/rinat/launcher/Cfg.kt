package ru.rinat.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Пункт меню слева.
 * action: home | apps | category | app | search | settings | android_settings
 */
data class MenuItem(
    val id: String,
    var title: String,
    var icon: String,
    var action: String,
    var arg: String = ""
)

class Cfg(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    // ---- цвета и фон ----
    var accent: Int
        get() = sp.getInt("accent", 0xFF6C63FF.toInt())
        set(v) { sp.edit().putInt("accent", v).apply() }

    var bgColor: Int
        get() = sp.getInt("bgColor", 0xFF1B1F3B.toInt())
        set(v) { sp.edit().putInt("bgColor", v).apply() }

    /** 0 однотонный, 1 градиент, 2 свечение */
    var bgEffect: Int
        get() = sp.getInt("bgEffect", 1)
        set(v) { sp.edit().putInt("bgEffect", v).apply() }

    /** 0 картинки, 1 однотонный цвет */
    var bgMode: Int
        get() = sp.getInt("bgMode", 0)
        set(v) { sp.edit().putInt("bgMode", v).apply() }

    /** Затемнение слева под меню (как в Яндекс ТВ) */
    var leftScrim: Boolean
        get() = sp.getBoolean("leftScrim", true)
        set(v) { sp.edit().putBoolean("leftScrim", v).apply() }

    var autoChange: Boolean
        get() = sp.getBoolean("autoChange", true)
        set(v) { sp.edit().putBoolean("autoChange", v).apply() }

    var intervalSec: Int
        get() = sp.getInt("intervalSec", 60)
        set(v) { sp.edit().putInt("intervalSec", v).apply() }

    var randomOrder: Boolean
        get() = sp.getBoolean("randomOrder", true)
        set(v) { sp.edit().putBoolean("randomOrder", v).apply() }

    // ---- часы и погода ----
    /** 0 большие по центру сверху, 1 маленькие справа сверху, 2 скрыть */
    var clockStyle: Int
        get() = sp.getInt("clockStyle", 1)
        set(v) { sp.edit().putInt("clockStyle", v).apply() }

    var weatherOn: Boolean
        get() = sp.getBoolean("weatherOn", true)
        set(v) { sp.edit().putBoolean("weatherOn", v).apply() }

    var cityKey: String
        get() = sp.getString("cityKey", "Москва|Москва") ?: "Москва|Москва"
        set(v) { sp.edit().putString("cityKey", v).apply() }

    var weatherRaw: String
        get() = sp.getString("weatherRaw", "") ?: ""
        set(v) { sp.edit().putString("weatherRaw", v).apply() }

    var weatherAt: Long
        get() = sp.getLong("weatherAt", 0L)
        set(v) { sp.edit().putLong("weatherAt", v).apply() }

    // ---- меню ----
    var menu: List<MenuItem>
        get() {
            val s = sp.getString("menu", null) ?: return defaultMenu()
            return try {
                val a = JSONArray(s)
                val out = ArrayList<MenuItem>()
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    out.add(
                        MenuItem(
                            o.getString("id"),
                            o.getString("title"),
                            o.getString("icon"),
                            o.getString("action"),
                            o.optString("arg", "")
                        )
                    )
                }
                if (out.isEmpty()) defaultMenu() else out
            } catch (e: Exception) {
                defaultMenu()
            }
        }
        set(v) {
            val a = JSONArray()
            for (m in v) {
                val o = JSONObject()
                o.put("id", m.id)
                o.put("title", m.title)
                o.put("icon", m.icon)
                o.put("action", m.action)
                o.put("arg", m.arg)
                a.put(o)
            }
            sp.edit().putString("menu", a.toString()).apply()
        }

    fun resetMenu() {
        sp.edit().remove("menu").apply()
    }

    private fun defaultMenu(): List<MenuItem> = listOf(
        MenuItem("m_search", "Поиск", "search", "search"),
        MenuItem("m_home", "Главная", "home", "home"),
        MenuItem("m_tv", "ТВ", "tv", "category"),
        MenuItem("m_catalog", "Каталог", "catalog", "category"),
        MenuItem("m_sport", "Спорт", "sport", "category"),
        MenuItem("m_kids", "Детям", "kids", "category"),
        MenuItem("m_music", "Музыка", "music", "category"),
        MenuItem("m_apps", "Приложения", "apps", "apps")
    )

    // ---- списки приложений ----
    private fun getList(key: String): List<String>? {
        val s = sp.getString(key, null) ?: return null
        return try {
            val a = JSONArray(s)
            val out = ArrayList<String>()
            for (i in 0 until a.length()) out.add(a.getString(i))
            out
        } catch (e: Exception) {
            null
        }
    }

    private fun putList(key: String, v: List<String>?) {
        if (v == null) {
            sp.edit().remove(key).apply()
        } else {
            val a = JSONArray()
            for (s in v) a.put(s)
            sp.edit().putString(key, a.toString()).apply()
        }
    }

    /** Приложения на главной в нужном порядке; null, пока не создан первый список. */
    fun pinned(): List<String>? = getList("pinned")
    fun setPinned(v: List<String>?) = putList("pinned", v)

    fun known(): List<String> = getList("known") ?: emptyList()
    fun setKnown(v: List<String>) = putList("known", v)

    fun catApps(id: String): List<String> = getList("cat_$id") ?: emptyList()
    fun setCatApps(id: String, v: List<String>) = putList("cat_$id", v)

    fun resetHome() {
        sp.edit().remove("pinned").remove("known").apply()
    }
}
