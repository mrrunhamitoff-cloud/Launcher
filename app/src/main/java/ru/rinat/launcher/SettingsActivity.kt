package ru.rinat.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Collections

class SettingsActivity : Activity() {

    companion object {
        const val REQ_PICK = 11
        const val REQ_STORAGE = 12
    }

    private lateinit var cfg: Cfg
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private var apps: List<AppInfo> = emptyList()
    private val rows = ArrayList<View>()
    private var curIdx = 0

    private val intervalSecs = intArrayOf(10, 20, 30, 60, 120, 300, 600, 1800, 3600)
    private val paletteColors = longArrayOf(
        0xFF6C63FFL, 0xFF5B7CFFL, 0xFF2196F3L, 0xFF00BCD4L, 0xFF009688L, 0xFF4CAF50L,
        0xFF8BC34AL, 0xFFCDDC39L, 0xFFFFEB3BL, 0xFFFFC107L, 0xFFFF9800L, 0xFFFF5722L,
        0xFFF44336L, 0xFFE91E63L, 0xFF9C27B0L, 0xFF673AB7L, 0xFF3F51B5L, 0xFF795548L,
        0xFF607D8BL, 0xFF1B1F3BL, 0xFF0D1B2AL, 0xFF000000L, 0xFF424242L, 0xFFFFFFFFL
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = Cfg(this)
        apps = Apps.load(this)
        scroll = ScrollView(this)
        scroll.setBackgroundColor(0xFF101218.toInt())
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(dp(80), dp(30), dp(80), dp(40))
        scroll.addView(list, FrameLayout.LayoutParams(MATCH, WRAP))
        setContentView(scroll)
        render()
    }

    // ------------------------------------------------------------------ каркас списка

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    private fun header(text: String) {
        val t = TextView(this)
        t.text = text
        t.textSize = 16f
        t.setTextColor(withAlpha(cfg.accent, 0xFF))
        t.setTypeface(null, android.graphics.Typeface.BOLD)
        t.setPadding(dp(20), dp(24), dp(20), dp(6))
        list.addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun row(title: String, value: String, valueColor: Int = 0xFFB0B8D0.toInt(), onClick: () -> Unit) {
        val idx = rows.size
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.isFocusable = true
        r.isClickable = true
        r.setPadding(dp(20), dp(12), dp(20), dp(12))

        val t = TextView(this)
        t.text = title
        t.textSize = 20f
        t.setTextColor(Color.WHITE)
        r.addView(t, LinearLayout.LayoutParams(0, WRAP, 1f))

        val v = TextView(this)
        v.text = value
        v.textSize = 18f
        v.setTextColor(valueColor)
        v.gravity = Gravity.END
        r.addView(v, LinearLayout.LayoutParams(WRAP, WRAP))

        r.setOnFocusChangeListener { x, f ->
            x.background = if (f) roundRect(withAlpha(cfg.accent, 0x66), dp(12).toFloat()) else null
        }
        r.setOnClickListener {
            curIdx = idx
            onClick()
        }
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.bottomMargin = dp(4)
        list.addView(r, lp)
        rows.add(r)
    }

    private fun onoff(b: Boolean): String = if (b) "Включено" else "Выключено"

    private fun render() {
        list.removeAllViews()
        rows.clear()

        val title = TextView(this)
        title.text = "Настройки лаунчера"
        title.textSize = 30f
        title.setTextColor(Color.WHITE)
        title.setPadding(dp(20), 0, dp(20), dp(8))
        list.addView(title, LinearLayout.LayoutParams(MATCH, WRAP))

        // ---- Фон ----
        header("ФОН")
        row("Тип фона", if (cfg.bgMode == 0) "Картинки" else "Однотонный цвет") {
            choose("Тип фона", listOf("Картинки", "Однотонный цвет"), cfg.bgMode) {
                cfg.bgMode = it
                render()
            }
        }
        row("Картинки фона", Wallpapers.list(this).size.toString() + " шт.") { manageImages() }
        row("Автосмена картинок", onoff(cfg.autoChange)) {
            cfg.autoChange = !cfg.autoChange
            render()
        }
        row("Интервал смены", intervalLabel(cfg.intervalSec)) {
            val labels = intervalSecs.map { intervalLabel(it) }
            choose("Интервал смены", labels, intervalSecs.indexOf(cfg.intervalSec)) {
                cfg.intervalSec = intervalSecs[it]
                render()
            }
        }
        row("Затемнение слева под меню", onoff(cfg.leftScrim)) {
            cfg.leftScrim = !cfg.leftScrim
            render()
        }
        row("Порядок смены", if (cfg.randomOrder) "Случайный" else "По порядку") {
            choose("Порядок смены", listOf("Случайный", "По порядку"), if (cfg.randomOrder) 0 else 1) {
                cfg.randomOrder = it == 0
                render()
            }
        }

        // ---- Цвета ----
        header("ЦВЕТА")
        row("Акцентный цвет (меню, выделение)", "■ " + colorHex(cfg.accent), cfg.accent) {
            pickColor("Акцентный цвет", cfg.accent) {
                cfg.accent = it
                render()
            }
        }
        row("Цвет однотонного фона", "■ " + colorHex(cfg.bgColor), cfg.bgColor) {
            pickColor("Цвет фона", cfg.bgColor) {
                cfg.bgColor = it
                render()
            }
        }
        val effects = listOf("Однотонный", "Градиент", "Свечение")
        row("Эффект однотонного фона", effects[cfg.bgEffect.coerceIn(0, 2)]) {
            choose("Эффект фона", effects, cfg.bgEffect.coerceIn(0, 2)) {
                cfg.bgEffect = it
                render()
            }
        }

        // ---- Часы ----
        header("ЧАСЫ")
        val clocks = listOf("Большие по центру сверху", "Маленькие справа сверху", "Скрыть")
        row("Стиль часов", clocks[cfg.clockStyle.coerceIn(0, 2)]) {
            choose("Стиль часов", clocks, cfg.clockStyle.coerceIn(0, 2)) {
                cfg.clockStyle = it
                render()
            }
        }

        // ---- Погода ----
        header("ПОГОДА И ВРЕМЯ (часовой пояс берётся из города)")
        val city = Cities.find(cfg.cityKey)
        row("Показывать погоду", onoff(cfg.weatherOn)) {
            cfg.weatherOn = !cfg.weatherOn
            render()
        }
        row("Регион", city.region) { pickRegion() }
        row("Город", city.name) { pickCity(city.region) }

        // ---- Меню ----
        header("МЕНЮ СЛЕВА (нажмите на пункт, чтобы изменить)")
        val menu = cfg.menu
        for ((i, m) in menu.withIndex()) {
            row((i + 1).toString() + ". " + m.title, actionLabel(m)) { editMenuItem(i) }
        }
        row("＋ Добавить пункт меню", "") {
            val l = cfg.menu.toMutableList()
            l.add(MenuItem("m" + System.currentTimeMillis(), "Новый раздел", "star", "category"))
            cfg.menu = l
            render()
            editMenuItem(l.size - 1)
        }
        row("Вернуть меню по умолчанию", "") {
            confirm("Вернуть стандартное меню?") {
                cfg.resetMenu()
                render()
            }
        }

        // ---- Прочее ----
        header("ПРОЧЕЕ")
        row("Настройки Android", "") {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (e: Exception) {
                toast("Не удалось открыть настройки Android")
            }
        }
        row("Сбросить порядок приложений на главной", "") {
            confirm("Сбросить порядок и состав приложений на главной?") {
                cfg.resetHome()
                toast("Готово")
            }
        }
        row("О программе", "v1.0") {
            AlertDialog.Builder(this)
                .setTitle("Лаунчер v1.0")
                .setMessage("Лёгкий лаунчер для Android TV без предустановленных программ и рекламы.\nПогода: open-meteo.com.")
                .setPositiveButton("OK", null)
                .show()
        }

        val idx = curIdx
        list.post {
            if (idx >= 0 && idx < rows.size) {
                rows[idx].requestFocus()
            } else {
                rows.firstOrNull()?.requestFocus()
            }
        }
    }

    private fun intervalLabel(sec: Int): String = when {
        sec < 60 -> "$sec сек"
        sec < 3600 -> (sec / 60).toString() + " мин"
        else -> (sec / 3600).toString() + " ч"
    }

    private fun actionLabel(m: MenuItem): String = when (m.action) {
        "home" -> "Главная (ряд приложений)"
        "apps" -> "Все приложения"
        "category" -> "Свои приложения"
        "app" -> {
            val a = apps.firstOrNull { it.pkg == m.arg }
            "Запуск: " + (a?.label ?: m.arg)
        }
        "search" -> "Поиск по приложениям"
        "settings" -> "Настройки лаунчера"
        "android_settings" -> "Настройки Android"
        else -> m.action
    }

    // ------------------------------------------------------------------ диалоги

    private fun choose(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(options.toTypedArray(), selected) { d, which ->
                d.dismiss()
                onPick(which)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun confirm(text: String, onYes: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(text)
            .setPositiveButton("Да") { _, _ -> onYes() }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun pickColor(title: String, current: Int, onPick: (Int) -> Unit) {
        val grid = GridLayout(this)
        grid.columnCount = 6
        grid.setPadding(dp(16), dp(16), dp(16), dp(8))
        val dlg = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(grid)
            .setNeutralButton("Свой цвет (HEX)") { _, _ -> askHex(current, onPick) }
            .setNegativeButton("Отмена", null)
            .create()
        for (cl in paletteColors) {
            val c = cl.toInt()
            val sw = View(this)
            sw.isFocusable = true
            sw.isClickable = true
            val sel = c == current
            sw.background = swatch(c, if (sel) Color.WHITE else 0x44FFFFFF, if (sel) dp(4) else dp(1))
            sw.setOnFocusChangeListener { v, f ->
                v.background = swatch(c, if (f) Color.WHITE else 0x44FFFFFF, if (f) dp(5) else dp(1))
            }
            sw.setOnClickListener {
                dlg.dismiss()
                onPick(c)
            }
            val lp = GridLayout.LayoutParams()
            lp.width = dp(56)
            lp.height = dp(56)
            lp.setMargins(dp(5), dp(5), dp(5), dp(5))
            grid.addView(sw, lp)
        }
        dlg.show()
    }

    private fun swatch(color: Int, stroke: Int, strokePx: Int): android.graphics.drawable.GradientDrawable {
        val d = circle(color)
        d.setStroke(strokePx, stroke)
        return d
    }

    private fun askHex(current: Int, onPick: (Int) -> Unit) {
        val et = EditText(this)
        et.setSingleLine()
        et.setText(colorHex(current))
        AlertDialog.Builder(this)
            .setTitle("Цвет в формате #RRGGBB")
            .setView(et)
            .setPositiveButton("OK") { _, _ ->
                var s = et.text.toString().trim()
                if (!s.startsWith("#")) s = "#$s"
                try {
                    onPick(Color.parseColor(s) or 0xFF000000.toInt())
                } catch (e: Exception) {
                    toast("Неверный цвет")
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    // ------------------------------------------------------------------ регион и город

    private fun pickRegion() {
        val regions = Cities.regions()
        val cur = Cities.find(cfg.cityKey).region
        choose("Регион", regions, regions.indexOf(cur)) { pickCity(regions[it]) }
    }

    private fun pickCity(region: String) {
        val cs = Cities.citiesOf(region)
        if (cs.isEmpty()) return
        if (cs.size == 1) {
            setCity(cs[0])
            return
        }
        val curKey = cfg.cityKey
        choose("Город: $region", cs.map { it.name }, cs.indexOfFirst { it.key == curKey }) {
            setCity(cs[it])
        }
    }

    private fun setCity(c: City) {
        cfg.cityKey = c.key
        cfg.weatherRaw = ""
        cfg.weatherAt = 0L
        render()
    }

    // ------------------------------------------------------------------ меню слева

    private fun modify(i: Int, f: (MenuItem) -> Unit) {
        val m = cfg.menu
        if (i >= 0 && i < m.size) {
            f(m[i])
            cfg.menu = m
            render()
        }
    }

    private fun editMenuItem(i: Int) {
        val m = cfg.menu.toMutableList()
        if (i < 0 || i >= m.size) return
        val item = m[i]
        val opts = listOf("Переименовать", "Значок", "Действие при выборе", "Вверх", "Вниз", "Удалить")
        AlertDialog.Builder(this)
            .setTitle(item.title)
            .setItems(opts.toTypedArray()) { _, which ->
                when (which) {
                    0 -> rename(i)
                    1 -> pickIcon(i)
                    2 -> pickAction(i)
                    3 -> if (i > 0) {
                        Collections.swap(m, i, i - 1)
                        cfg.menu = m
                        curIdx = maxOf(0, curIdx - 1)
                        render()
                    }
                    4 -> if (i < m.size - 1) {
                        Collections.swap(m, i, i + 1)
                        cfg.menu = m
                        curIdx += 1
                        render()
                    }
                    5 -> {
                        if (m.size <= 1) {
                            toast("В меню должен остаться хотя бы один пункт")
                        } else {
                            confirm("Удалить пункт «" + item.title + "»?") {
                                m.removeAt(i)
                                cfg.menu = m
                                curIdx = maxOf(0, curIdx - 1)
                                render()
                            }
                        }
                    }
                    else -> {
                    }
                }
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun rename(i: Int) {
        val cur = cfg.menu[i]
        val et = EditText(this)
        et.setSingleLine()
        et.setText(cur.title)
        AlertDialog.Builder(this)
            .setTitle("Название пункта")
            .setView(et)
            .setPositiveButton("OK") { _, _ ->
                val s = et.text.toString().trim()
                if (s.isNotEmpty()) modify(i) { it.title = s }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun pickIcon(i: Int) {
        val grid = GridLayout(this)
        grid.columnCount = 5
        grid.setPadding(dp(16), dp(16), dp(16), dp(8))
        val dlg = AlertDialog.Builder(this)
            .setTitle("Значок")
            .setView(grid)
            .setNegativeButton("Отмена", null)
            .create()
        for (key in Icons.keys) {
            val cell = FrameLayout(this)
            cell.isFocusable = true
            cell.isClickable = true
            cell.background = roundRect(0x22FFFFFF, dp(14).toFloat())
            val iv = ImageView(this)
            iv.setImageResource(Icons.res(key))
            iv.setColorFilter(Color.WHITE)
            cell.addView(iv, FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER))
            cell.setOnFocusChangeListener { v, f ->
                v.background = roundRect(if (f) cfg.accent else 0x22FFFFFF, dp(14).toFloat())
            }
            cell.setOnClickListener {
                dlg.dismiss()
                modify(i) { it.icon = key }
            }
            val lp = GridLayout.LayoutParams()
            lp.width = dp(64)
            lp.height = dp(64)
            lp.setMargins(dp(5), dp(5), dp(5), dp(5))
            grid.addView(cell, lp)
        }
        dlg.show()
    }

    private fun pickAction(i: Int) {
        val names = listOf(
            "Раздел со своими приложениями",
            "Главная (ряд приложений)",
            "Все приложения",
            "Запуск одного приложения",
            "Поиск по приложениям",
            "Настройки лаунчера",
            "Настройки Android"
        )
        val codes = listOf("category", "home", "apps", "app", "search", "settings", "android_settings")
        val cur = codes.indexOf(cfg.menu[i].action)
        choose("Действие при выборе", names, cur) { which ->
            val code = codes[which]
            if (code == "app") {
                pickApp(i)
            } else {
                modify(i) {
                    it.action = code
                    it.arg = ""
                }
            }
        }
    }

    private fun pickApp(i: Int) {
        if (apps.isEmpty()) {
            toast("Приложения не найдены")
            return
        }
        choose("Какое приложение запускать", apps.map { it.label }, -1) { which ->
            modify(i) {
                it.action = "app"
                it.arg = apps[which].pkg
            }
        }
    }

    // ------------------------------------------------------------------ картинки фона

    private fun manageImages() {
        val n = Wallpapers.list(this).size
        val items = arrayOf(
            "Добавить через файловый менеджер",
            "Добавить из папки на устройстве",
            "Просмотр и удаление ($n)",
            "Удалить все"
        )
        AlertDialog.Builder(this)
            .setTitle("Картинки фона")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> pickWithSystem()
                    1 -> browseFolders(Environment.getExternalStorageDirectory())
                    2 -> listImages()
                    3 -> confirm("Удалить все картинки?") {
                        for (f in Wallpapers.list(this)) f.delete()
                        render()
                    }
                    else -> {
                    }
                }
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun pickWithSystem() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "image/*"
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        try {
            startActivityForResult(i, REQ_PICK)
        } catch (e: Exception) {
            val g = Intent(Intent.ACTION_GET_CONTENT)
            g.addCategory(Intent.CATEGORY_OPENABLE)
            g.type = "image/*"
            g.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            try {
                startActivityForResult(g, REQ_PICK)
            } catch (e2: Exception) {
                toast("На устройстве нет программы для выбора файлов. Используйте «Добавить из папки на устройстве».")
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null) return
        val uris = ArrayList<Uri>()
        val cd = data.clipData
        if (cd != null) {
            for (k in 0 until cd.itemCount) uris.add(cd.getItemAt(k).uri)
        } else {
            val u = data.data
            if (u != null) uris.add(u)
        }
        importAsync { ctx ->
            var n = 0
            for (u in uris) {
                if (Wallpapers.importUri(ctx, u)) n++
            }
            n
        }
    }

    private fun importAsync(work: (Context) -> Int) {
        toast("Добавляю картинки…")
        val app = applicationContext
        Thread {
            val n = try {
                work(app)
            } catch (e: Throwable) {
                0
            }
            runOnUiThread {
                toast("Добавлено картинок: $n")
                render()
            }
        }.start()
    }

    private fun hasStorage(): Boolean {
        return if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestStorage() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                )
                toast("Включите «Доступ ко всем файлам» для лаунчера и вернитесь назад")
            } catch (e: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    toast("Найдите лаунчер в списке и включите доступ ко всем файлам")
                } catch (e2: Exception) {
                    toast("Не удалось открыть настройку доступа к файлам. Используйте «Добавить через файловый менеджер».")
                }
            }
        } else {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQ_STORAGE)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_STORAGE && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            browseFolders(Environment.getExternalStorageDirectory())
        }
    }

    private fun browseFolders(start: File) {
        if (!hasStorage()) {
            requestStorage()
            return
        }
        val children = start.listFiles()
        val dirs = ArrayList<File>()
        val imgs = ArrayList<File>()
        if (children != null) {
            for (f in children) {
                if (f.isDirectory && !f.name.startsWith(".")) dirs.add(f)
                else if (f.isFile && Wallpapers.isImage(f)) imgs.add(f)
            }
        }
        dirs.sortBy { it.name.lowercase() }
        val top = File("/storage")
        val canUp = start.parentFile != null && start.absolutePath != top.absolutePath
        val names = ArrayList<String>()
        if (canUp) names.add("⬆  Наверх")
        for (d in dirs) names.add("📁  " + d.name)
        val builder = AlertDialog.Builder(this)
            .setTitle(start.absolutePath + "  (картинок: " + imgs.size + ")")
            .setItems(names.toTypedArray()) { _, which ->
                if (canUp && which == 0) {
                    browseFolders(start.parentFile ?: start)
                } else {
                    val di = if (canUp) which - 1 else which
                    if (di >= 0 && di < dirs.size) browseFolders(dirs[di])
                }
            }
            .setNegativeButton("Закрыть", null)
        if (imgs.isNotEmpty()) {
            builder.setPositiveButton("Добавить картинки отсюда (" + imgs.size + ")") { _, _ ->
                val take = if (imgs.size > 60) imgs.subList(0, 60) else imgs
                importAsync { ctx ->
                    var n = 0
                    for (f in take) {
                        if (Wallpapers.importFile(ctx, f)) n++
                    }
                    n
                }
            }
        }
        builder.show()
    }

    private fun listImages() {
        val files = Wallpapers.list(this).toMutableList()
        if (files.isEmpty()) {
            toast("Картинок пока нет")
            return
        }
        val lv = ListView(this)
        val adapter = object : BaseAdapter() {
            override fun getCount(): Int = files.size
            override fun getItem(position: Int): Any = files[position]
            override fun getItemId(position: Int): Long = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val ctx = this@SettingsActivity
                val r = LinearLayout(ctx)
                r.orientation = LinearLayout.HORIZONTAL
                r.gravity = Gravity.CENTER_VERTICAL
                r.setPadding(dp(12), dp(8), dp(12), dp(8))
                val iv = ImageView(ctx)
                iv.scaleType = ImageView.ScaleType.CENTER_CROP
                iv.setImageBitmap(Wallpapers.thumb(files[position], 200))
                r.addView(iv, LinearLayout.LayoutParams(dp(128), dp(72)))
                val tv = TextView(ctx)
                tv.text = "Картинка " + (position + 1)
                tv.textSize = 18f
                tv.setPadding(dp(16), 0, 0, 0)
                r.addView(tv, LinearLayout.LayoutParams(WRAP, WRAP))
                return r
            }
        }
        lv.adapter = adapter
        val dlg = AlertDialog.Builder(this)
            .setTitle("Нажмите на картинку, чтобы удалить")
            .setView(lv)
            .setNegativeButton("Закрыть", null)
            .create()
        lv.setOnItemClickListener { _, _, pos, _ ->
            AlertDialog.Builder(this)
                .setTitle("Удалить эту картинку?")
                .setPositiveButton("Удалить") { _, _ ->
                    if (pos >= 0 && pos < files.size) {
                        files[pos].delete()
                        files.removeAt(pos)
                        adapter.notifyDataSetChanged()
                        if (files.isEmpty()) dlg.dismiss()
                    }
                }
                .setNegativeButton("Отмена", null)
                .show()
        }
        dlg.setOnDismissListener { render() }
        dlg.show()
    }
}
