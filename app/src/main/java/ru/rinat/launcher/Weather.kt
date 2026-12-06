package ru.rinat.launcher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Weather {

    /** Возвращает строку вида "температура|код погоды" или null при ошибке. Источник: open-meteo.com (без ключа). */
    fun fetch(city: City): String? {
        return try {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=" + city.lat +
                    "&longitude=" + city.lon +
                    "&current=temperature_2m,weather_code&timezone=auto"
            )
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 10000
            c.requestMethod = "GET"
            if (c.responseCode != 200) {
                c.disconnect()
                null
            } else {
                val txt = c.inputStream.bufferedReader().use { it.readText() }
                c.disconnect()
                val cur = JSONObject(txt).getJSONObject("current")
                val t = Math.round(cur.getDouble("temperature_2m"))
                val code = cur.getInt("weather_code")
                "$t|$code"
            }
        } catch (e: Exception) {
            null
        }
    }

    fun describe(code: Int): String = when (code) {
        0 -> "Ясно"
        1 -> "Преимущественно ясно"
        2 -> "Переменная облачность"
        3 -> "Пасмурно"
        45, 48 -> "Туман"
        51, 53, 55 -> "Морось"
        56, 57 -> "Ледяная морось"
        61 -> "Небольшой дождь"
        63 -> "Дождь"
        65 -> "Сильный дождь"
        66, 67 -> "Ледяной дождь"
        71 -> "Небольшой снег"
        73 -> "Снег"
        75 -> "Сильный снег"
        77 -> "Снежная крупа"
        80, 81, 82 -> "Ливень"
        85, 86 -> "Снегопад"
        95 -> "Гроза"
        96, 99 -> "Гроза с градом"
        else -> ""
    }

    fun format(raw: String, cityName: String): String {
        val p = raw.split("|")
        if (p.size < 2) return cityName
        val t = p[0].toIntOrNull() ?: return cityName
        val code = p[1].toIntOrNull() ?: 0
        val sign = if (t > 0) "+" else ""
        val desc = describe(code)
        return if (desc.isEmpty()) {
            "$sign$t°C  $cityName"
        } else {
            "$sign$t°C  $cityName\n$desc"
        }
    }
}
