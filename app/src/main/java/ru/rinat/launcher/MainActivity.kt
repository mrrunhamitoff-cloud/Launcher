package ru.rinat.launcher

import android.animation.ObjectAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class MainActivity : Activity() {

    private class Tile(ctx: Context) : LinearLayout(ctx) {
        var col = 0
        var pkg: String? = null
    }

    private lateinit var cfg: Cfg
    private lateinit var root: FrameLayout
    private lateinit var bgA: ImageView
    private lateinit var bgB: ImageView
    private lateinit var menuBox: LinearLayout
    private lateinit var contentBox: FrameLayout
    private lateinit var clockHolder: LinearLayout
    private lateinit var clockTime: TextView
    private lateinit var clockDate: TextView
    private lateinit var weatherView: TextView
    private lateinit var hintView: TextView
    private lateinit var scrimView: ScrimView
    private lateinit var glowView: GlowView
    private var glowShown = false
    private val menuFocusState = HashMap<String, Boolean>()

    private val handler = Handler(Looper.getMainLooper())
    private var menu: List<MenuItem> = emptyList()
    private val menuViews = LinkedHashMap<String, LinearLayout>()
    private var section = ""
    private var apps: List<AppInfo> = emptyList()
    private var appMap: Map<String, AppInfo> = emptyMap()

    private var wpFiles: List<File> = emptyList()
    private var wpCurrent = -1
    private var wpGen = 0

    private var city: City = Cities.find("Москва|Москва")
    private var tz: TimeZone = TimeZone.getTimeZone("Europe/Moscow")
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFmt = SimpleDateFormat("EEEE, d MMMM", Locale("ru"))
    private var weatherBusy = false
    private var weatherTry = 0L

    private val tick = object : Runnable {
        override fun run() {
            updateClock()
            maybeRefreshWeather()
            handler.postDelayed(this, 2000)
        }
    }

    private val wpRunnable = Runnable {
        wpFiles = Wallpapers.list(this)
        if (wpFiles.size > 1) {
            wpCurrent = pickNext(wpCurrent)
            showWallpaper(wpFiles[wpCurrent], true)
        }
        scheduleWallpaper()
    }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            apps = Apps.load(this@MainActivity)
            appMap = apps.associateBy { it.pkg }
            rebuildContent(null)
        }
    }

    // ------------------------------------------------------------------ жизненный цикл

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = Cfg(this)
        buildUi()
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        val f = IntentFilter()
        f.addAction(Intent.ACTION_PACKAGE_ADDED)
        f.addAction(Intent.ACTION_PACKAGE_REMOVED)
        f.addAction(Intent.ACTION_PACKAGE_REPLACED)
        f.addDataScheme("package")
        try {
            registerReceiver(pkgReceiver, f)
        } catch (e: Exception) {
        }
    }

    override fun onStop() {
        try {
            unregisterReceiver(pkgReceiver)
        } catch (e: Exception) {
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        handler.removeCallbacks(wpRunnable)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        val home = menu.firstOrNull { it.action == "home" }
        if (home != null) {
            section = home.id
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val home = menu.firstOrNull { it.action == "home" }
        if (home != null && section != home.id) {
            section = home.id
            rebuildContent(null)
            styleMenu()
            menuViews[home.id]?.requestFocus()
        }
        // на главной экране Назад ничего не делает: лаунчер не закрывается
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_SETTINGS) {
            openLauncherSettings()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    // ------------------------------------------------------------------ построение экрана

    private fun buildUi() {
        root = FrameLayout(this)

        bgA = ImageView(this)
        bgA.scaleType = ImageView.ScaleType.CENTER_CROP
        bgB = ImageView(this)
        bgB.scaleType = ImageView.ScaleType.CENTER_CROP
        bgB.alpha = 0f
        root.addView(bgA, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(bgB, FrameLayout.LayoutParams(MATCH, MATCH))

        // затемнение слева под меню (ширина меню в оригинале 280dp)
        scrimView = ScrimView(this)
        root.addView(scrimView, FrameLayout.LayoutParams(dp(280), MATCH, Gravity.START))

        // свечение за выбранным пунктом меню (250x180dp)
        glowView = GlowView(this)
        glowView.visibility = View.INVISIBLE
        root.addView(glowView, FrameLayout.LayoutParams(dp(250), dp(180), Gravity.TOP or Gravity.START))

        // меню слева
        menuBox = LinearLayout(this)
        menuBox.orientation = LinearLayout.VERTICAL
        menuBox.gravity = Gravity.CENTER_VERTICAL
        menuBox.clipChildren = false
        val mlp = FrameLayout.LayoutParams(dp(200), MATCH)
        mlp.leftMargin = dp(30)
        mlp.topMargin = dp(60)
        mlp.bottomMargin = dp(150)
        root.addView(menuBox, mlp)
        menuBox.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placeGlow(false) }

        // область содержимого справа (ряд приложений / сетка)
        contentBox = FrameLayout(this)
        contentBox.clipChildren = false
        val clp = FrameLayout.LayoutParams(MATCH, MATCH)
        clp.leftMargin = dp(190)
        clp.topMargin = dp(100)
        clp.bottomMargin = dp(77)
        root.addView(contentBox, clp)

        // часы
        clockHolder = LinearLayout(this)
        clockHolder.orientation = LinearLayout.VERTICAL
        clockHolder.gravity = Gravity.CENTER_HORIZONTAL
        clockTime = TextView(this)
        clockTime.setTextColor(Color.WHITE)
        clockTime.setShadowLayer(8f, 0f, 2f, 0xAA000000.toInt())
        clockDate = TextView(this)
        clockDate.setTextColor(Color.WHITE)
        clockDate.textSize = 20f
        clockDate.setShadowLayer(8f, 0f, 2f, 0xAA000000.toInt())
        clockHolder.addView(clockTime, LinearLayout.LayoutParams(WRAP, WRAP))
        clockHolder.addView(clockDate, LinearLayout.LayoutParams(WRAP, WRAP))
        root.addView(clockHolder, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL))

        // погода слева сверху
        weatherView = TextView(this)
        weatherView.setTextColor(Color.WHITE)
        weatherView.textSize = 18f
        weatherView.setShadowLayer(8f, 0f, 2f, 0xAA000000.toInt())
        val wlp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START)
        wlp.leftMargin = dp(34)
        wlp.topMargin = dp(24)
        root.addView(weatherView, wlp)

        // кнопки внизу слева
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        hintView = TextView(this)
        hintView.setTextColor(Color.WHITE)
        hintView.textSize = 16f
        hintView.setShadowLayer(8f, 0f, 2f, 0xAA000000.toInt())
        val b1 = iconButton(R.drawable.ic_settings, "Настройки лаунчера") { openLauncherSettings() }
        val b2 = iconButton(R.drawable.ic_tv, "Настройки Android") { openAndroidSettings() }
        val blp1 = LinearLayout.LayoutParams(dp(40), dp(40))
        blp1.rightMargin = dp(8)
        val blp2 = LinearLayout.LayoutParams(dp(40), dp(40))
        blp2.rightMargin = dp(12)
        bottom.addView(b1, blp1)
        bottom.addView(b2, blp2)
        bottom.addView(hintView, LinearLayout.LayoutParams(WRAP, WRAP))
        val bl = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START)
        bl.leftMargin = dp(38)
        bl.bottomMargin = dp(34)
        root.addView(bottom, bl)
    }

    private fun iconButton(res: Int, hint: String, onClick: () -> Unit): FrameLayout {
        val b = FrameLayout(this)
        b.isFocusable = true
        b.isClickable = true
        b.background = circle(0x33FFFFFF)
        val iv = ImageView(this)
        iv.setImageResource(res)
        iv.setColorFilter(Color.WHITE)
        b.addView(iv, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        b.setOnFocusChangeListener { v, f ->
            v.background = if (f) circle(Color.WHITE) else circle(0x33FFFFFF)
            iv.setColorFilter(if (f) 0xFF212123.toInt() else Color.WHITE)
            hintView.text = if (f) hint else ""
            v.animate().scaleX(if (f) 1.1f else 1f).scaleY(if (f) 1.1f else 1f)
                .setDuration(150).setInterpolator(FAST_OUT_SLOW_IN).start()
        }
        b.setOnClickListener { onClick() }
        return b
    }

    private fun refreshAll() {
        apps = Apps.load(this)
        appMap = apps.associateBy { it.pkg }
        rebuildMenu()
        ensureSection()
        applyClockStyle()
        applyCity()
        updateClock()
        rebuildContent(null)
        styleMenu()
        applyBackground()
        refreshWeatherView()
        handler.removeCallbacks(tick)
        handler.post(tick)
        menuViews[section]?.requestFocus()
    }

    private fun ensureSection() {
        if (menu.none { it.id == section }) {
            val pick = menu.firstOrNull { it.action == "home" }
                ?: menu.firstOrNull { it.action == "apps" || it.action == "category" }
            section = pick?.id ?: ""
        }
    }

    // ------------------------------------------------------------------ меню слева

    private fun rebuildMenu() {
        menuBox.removeAllViews()
        menuViews.clear()
        menuFocusState.clear()
        menu = cfg.menu
        for (item in menu) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.isFocusable = true
            row.isClickable = true
            row.clipChildren = false
            row.setPadding(dp(9), 0, dp(9), 0)
            // белая «таблетка» при фокусе, плавно проявляется
            val pill = roundRect(Color.WHITE, dp(20).toFloat())
            pill.alpha = 0
            row.background = pill
            row.tag = pill

            val icon = ImageView(this)
            icon.setImageResource(Icons.res(item.icon))
            icon.setColorFilter(0x80FFFFFF.toInt())
            row.addView(icon, LinearLayout.LayoutParams(dp(24), dp(24)))

            val tv = TextView(this)
            tv.text = item.title
            tv.textSize = 18f
            tv.setTextColor(0x80FFFFFF.toInt())
            tv.maxLines = 1
            tv.ellipsize = TextUtils.TruncateAt.END
            tv.setPadding(dp(21), 0, 0, 0)
            row.addView(tv, LinearLayout.LayoutParams(0, WRAP, 1f))

            row.setOnFocusChangeListener { _, f ->
                if (f) onMenuFocus(item)
                styleMenu()
            }
            row.setOnClickListener { activate(item) }
            row.setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT && ev.action == KeyEvent.ACTION_DOWN) {
                    focusContent()
                } else {
                    false
                }
            }
            val lp = LinearLayout.LayoutParams(dp(180), dp(40))
            lp.bottomMargin = dp(4)
            menuBox.addView(row, lp)
            menuViews[item.id] = row
        }
    }

    /**
     * Состояния пункта меню как в Яндекс ТВ:
     * обычный: 50% белого; выбранный: белый жирный со свечением; в фокусе: белая таблетка с тёмным текстом.
     */
    private fun styleMenu() {
        for ((id, row) in menuViews) {
            val focused = row.hasFocus()
            val selected = id == section
            val icon = row.getChildAt(0) as ImageView
            val tv = row.getChildAt(1) as TextView
            val pill = row.tag as GradientDrawable

            val prev = menuFocusState[id] ?: false
            if (prev != focused) {
                menuFocusState[id] = focused
                val a = ObjectAnimator.ofInt(pill, "alpha", pill.alpha, if (focused) 255 else 0)
                a.duration = 250
                a.interpolator = FAST_OUT_SLOW_IN
                a.start()
            }

            val color = if (focused) 0xFF212123.toInt() else if (selected) Color.WHITE else 0x80FFFFFF.toInt()
            tv.setTextColor(color)
            icon.setColorFilter(color)
            tv.setTypeface(null, if (focused || selected) Typeface.BOLD else Typeface.NORMAL)
            tv.setShadowLayer(if (focused) 0f else 6f, 0f, 2f, 0xAA000000.toInt())
            val shift = if (focused) dp(10) else if (selected) dp(14) else 0
            tv.animate().translationX(shift.toFloat()).setDuration(250).setInterpolator(FAST_OUT_SLOW_IN).start()
        }
        placeGlow(true)
    }

    /** Ставит свечение за выбранный пункт меню; при смене пункта плавно перемещает его. */
    private fun placeGlow(animate: Boolean) {
        val row = menuViews[section]
        if (row == null || row.height == 0 || menuBox.height == 0) {
            glowView.visibility = View.INVISIBLE
            return
        }
        val gw = dp(250).toFloat()
        val gh = dp(180).toFloat()
        val centerY = menuBox.top + row.top + row.height / 2f
        val iconCenterX = menuBox.left + row.left + dp(9) + dp(12).toFloat()
        val tx = iconCenterX - 0.1f * gw
        val ty = centerY - gh / 2f
        glowView.visibility = View.VISIBLE
        glowView.translationX = tx
        if (animate && glowShown) {
            glowView.animate().translationY(ty).setDuration(250).setInterpolator(FAST_OUT_SLOW_IN).start()
        } else {
            glowView.animate().cancel()
            glowView.translationY = ty
        }
        glowShown = true
    }

    private fun onMenuFocus(item: MenuItem) {
        val content = item.action == "home" || item.action == "apps" || item.action == "category"
        if (content && section != item.id) {
            section = item.id
            rebuildContent(null)
        }
    }

    private fun activate(item: MenuItem) {
        when (item.action) {
            "search" -> showSearch()
            "app" -> launchApp(item.arg)
            "settings" -> openLauncherSettings()
            "android_settings" -> openAndroidSettings()
            else -> {
                section = item.id
                rebuildContent(null)
                styleMenu()
                focusContent()
            }
        }
    }

    private fun focusContent(): Boolean {
        val t = firstTile(contentBox) ?: return false
        t.requestFocus()
        return true
    }

    private fun firstTile(v: View): Tile? {
        if (v is Tile) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val r = firstTile(v.getChildAt(i))
                if (r != null) return r
            }
        }
        return null
    }

    private fun findTile(v: View, pkg: String): Tile? {
        if (v is Tile && v.pkg == pkg) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val r = findTile(v.getChildAt(i), pkg)
                if (r != null) return r
            }
        }
        return null
    }

    // ------------------------------------------------------------------ содержимое: ряд приложений и сетка

    private fun rebuildContent(focusPkg: String?) {
        contentBox.removeAllViews()
        val item = menu.firstOrNull { it.id == section } ?: return
        when (item.action) {
            "home" -> contentBox.addView(buildRow(homeList(), "home", null))
            "apps" -> contentBox.addView(buildGrid())
            "category" -> contentBox.addView(buildRow(catList(item.id), "cat", item))
        }
        if (focusPkg != null) {
            contentBox.post { findTile(contentBox, focusPkg)?.requestFocus() }
        }
    }

    private fun tileLp(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(dp(89), WRAP)
    }

    private fun makeTile(col: Int, label: String, icon: Drawable?, tint: Boolean): Tile {
        val t = Tile(this)
        t.col = col
        t.orientation = LinearLayout.VERTICAL
        t.gravity = Gravity.CENTER_HORIZONTAL
        t.isFocusable = true
        t.isClickable = true
        t.isLongClickable = true
        t.setPadding(0, 0, 0, 0)
        t.clipChildren = false

        val iv = ImageView(this)
        iv.scaleType = ImageView.ScaleType.CENTER_CROP
        iv.background = roundRect(0xFF212123.toInt(), dp(12).toFloat())
        if (tint) iv.setPadding(dp(22), dp(22), dp(22), dp(22))
        iv.clipToOutline = true
        val radius = dp(12).toFloat()
        iv.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        if (icon != null) {
            val st = icon.constantState
            val d = if (st != null) st.newDrawable().mutate() else icon
            iv.setImageDrawable(d)
        }
        if (tint) iv.setColorFilter(Color.WHITE)
        t.addView(iv, LinearLayout.LayoutParams(dp(76), dp(76)))

        val tv = TextView(this)
        tv.text = label
        tv.textSize = 13f
        tv.setTextColor(0xCCFFFFFF.toInt())
        tv.gravity = Gravity.CENTER
        tv.maxLines = 1
        tv.ellipsize = TextUtils.TruncateAt.END
        tv.setPadding(0, dp(6), 0, 0)
        tv.setShadowLayer(6f, 0f, 2f, 0xAA000000.toInt())
        t.addView(tv, LinearLayout.LayoutParams(dp(89), WRAP))

        // при выборе карточка увеличивается на 10% (animation_selected_scale_factor = 110 в оригинале)
        t.setOnFocusChangeListener { v, f ->
            v.animate().scaleX(if (f) 1.1f else 1f).scaleY(if (f) 1.1f else 1f)
                .setDuration(150).setInterpolator(FAST_OUT_SLOW_IN).start()
            tv.setTextColor(if (f) Color.WHITE else 0xCCFFFFFF.toInt())
        }
        t.setOnKeyListener { v, code, ev ->
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && ev.action == KeyEvent.ACTION_DOWN && (v as Tile).col == 0) {
                val m = menuViews[section]
                if (m != null) {
                    m.requestFocus()
                    true
                } else {
                    false
                }
            } else {
                false
            }
        }
        return t
    }

    private fun buildRow(list: List<AppInfo>, mode: String, item: MenuItem?): View {
        val hsv = HorizontalScrollView(this)
        hsv.isHorizontalScrollBarEnabled = false
        hsv.clipChildren = false
        hsv.clipToPadding = false
        hsv.setPadding(dp(8), dp(18), dp(8), dp(18))
        val lin = LinearLayout(this)
        lin.orientation = LinearLayout.HORIZONTAL
        lin.clipChildren = false
        for ((idx, app) in list.withIndex()) {
            val t = makeTile(idx, app.label, app.icon, false)
            t.pkg = app.pkg
            t.setOnClickListener { launchApp(app.pkg) }
            t.setOnLongClickListener {
                appActions(app, mode, item)
                true
            }
            lin.addView(t, tileLp())
        }
        if (mode == "cat" && item != null) {
            val t = makeTile(list.size, "Добавить", getDrawable(R.drawable.ic_add), true)
            t.setOnClickListener { editCategory(item) }
            lin.addView(t, tileLp())
        }
        hsv.addView(lin, FrameLayout.LayoutParams(WRAP, WRAP))
        hsv.layoutParams = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM)
        return hsv
    }

    private fun buildGrid(): View {
        val dm = resources.displayMetrics
        val availDp = dm.widthPixels / dm.density - 190f - 30f - 60f
        val cols = maxOf(3, (availDp / 89f).toInt())
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        sv.clipChildren = false
        sv.clipToPadding = false
        sv.background = roundRect(0x66000000, dp(28).toFloat())
        sv.setPadding(dp(16), dp(16), dp(10), dp(16))
        val lin = LinearLayout(this)
        lin.orientation = LinearLayout.VERTICAL
        lin.clipChildren = false
        var current = LinearLayout(this)
        for ((idx, app) in apps.withIndex()) {
            if (idx % cols == 0) {
                current = LinearLayout(this)
                current.orientation = LinearLayout.HORIZONTAL
                current.clipChildren = false
                lin.addView(current, LinearLayout.LayoutParams(WRAP, WRAP))
            }
            val t = makeTile(idx % cols, app.label, app.icon, false)
            t.pkg = app.pkg
            t.setOnClickListener { launchApp(app.pkg) }
            t.setOnLongClickListener {
                appActions(app, "apps", null)
                true
            }
            current.addView(t, tileLp())
        }
        sv.addView(lin, FrameLayout.LayoutParams(WRAP, WRAP))
        val lp = FrameLayout.LayoutParams(WRAP, MATCH, Gravity.TOP or Gravity.START)
        lp.bottomMargin = dp(10)
        lp.leftMargin = dp(30)
        sv.layoutParams = lp
        return sv
    }

    // ------------------------------------------------------------------ списки приложений

    /** Список приложений на главной: порядок хранится в настройках, новые приложения добавляются в конец. */
    private fun syncPinned(): MutableList<String> {
        val installed = apps.map { it.pkg }
        val pinned = cfg.pinned()
        val known = cfg.known().toMutableSet()
        val list: MutableList<String>
        if (pinned == null) {
            list = installed.toMutableList()
            known.clear()
            known.addAll(installed)
        } else {
            list = pinned.toMutableList()
            if (installed.isNotEmpty()) {
                known.retainAll(installed.toSet())
                for (p in installed) {
                    if (!known.contains(p)) {
                        list.add(p)
                        known.add(p)
                    }
                }
            }
        }
        cfg.setPinned(list)
        cfg.setKnown(known.toList())
        return list
    }

    private fun homeList(): List<AppInfo> {
        val list = syncPinned()
        val out = ArrayList<AppInfo>()
        for (p in list) {
            val a = appMap[p]
            if (a != null) out.add(a)
        }
        return out
    }

    private fun catList(id: String): List<AppInfo> {
        val out = ArrayList<AppInfo>()
        for (p in cfg.catApps(id)) {
            val a = appMap[p]
            if (a != null) out.add(a)
        }
        return out
    }

    private fun appActions(app: AppInfo, mode: String, item: MenuItem?) {
        val labels = ArrayList<String>()
        val acts = ArrayList<() -> Unit>()
        fun add(l: String, a: () -> Unit) {
            labels.add(l)
            acts.add(a)
        }
        val pinned = syncPinned()
        if (mode == "home") {
            add("Переместить влево") { movePinned(app.pkg, -1) }
            add("Переместить вправо") { movePinned(app.pkg, 1) }
            add("Убрать с главной") { removePinned(app.pkg) }
        } else if (mode == "apps") {
            if (pinned.contains(app.pkg)) {
                add("Убрать с главной") { removePinned(app.pkg) }
            } else {
                add("Добавить на главную") {
                    val p = syncPinned()
                    p.add(app.pkg)
                    cfg.setPinned(p)
                    toast("Добавлено на главную")
                }
            }
        } else if (mode == "cat" && item != null) {
            add("Убрать из раздела") {
                val l = cfg.catApps(item.id).toMutableList()
                l.remove(app.pkg)
                cfg.setCatApps(item.id, l)
                rebuildContent(null)
                focusContent()
            }
        }
        add("О приложении") { openAppInfo(app.pkg) }
        add("Удалить приложение") { uninstall(app.pkg) }
        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(labels.toTypedArray()) { _, which -> acts[which]() }
            .show()
    }

    private fun movePinned(pkg: String, dir: Int) {
        val p = syncPinned()
        val vis = homeList()
        val pos = vis.indexOfFirst { it.pkg == pkg }
        val other = pos + dir
        if (pos < 0 || other < 0 || other >= vis.size) return
        val i1 = p.indexOf(pkg)
        val i2 = p.indexOf(vis[other].pkg)
        if (i1 < 0 || i2 < 0) return
        Collections.swap(p, i1, i2)
        cfg.setPinned(p)
        rebuildContent(pkg)
    }

    private fun removePinned(pkg: String) {
        val p = syncPinned()
        p.remove(pkg)
        cfg.setPinned(p)
        rebuildContent(null)
        focusContent()
    }

    private fun editCategory(item: MenuItem) {
        val cur = cfg.catApps(item.id)
        val names = apps.map { it.label }.toTypedArray()
        val checked = BooleanArray(apps.size) { cur.contains(apps[it].pkg) }
        AlertDialog.Builder(this)
            .setTitle("Приложения раздела «" + item.title + "»")
            .setMultiChoiceItems(names, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("Готово") { _, _ ->
                val result = ArrayList<String>()
                for (p in cur) {
                    val i = apps.indexOfFirst { it.pkg == p }
                    if (i >= 0 && checked[i]) result.add(p)
                }
                for (i in apps.indices) {
                    if (checked[i] && !result.contains(apps[i].pkg)) result.add(apps[i].pkg)
                }
                cfg.setCatApps(item.id, result)
                rebuildContent(null)
                focusContent()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    // ------------------------------------------------------------------ действия

    private fun launchApp(pkg: String) {
        if (!Apps.launch(this, pkg)) toast("Не удалось запустить приложение")
    }

    private fun openLauncherSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun openAndroidSettings() {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (e: Exception) {
            toast("Не удалось открыть настройки Android")
        }
    }

    private fun openAppInfo(pkg: String) {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
        } catch (e: Exception) {
            toast("Не удалось открыть сведения о приложении")
        }
    }

    private fun uninstall(pkg: String) {
        try {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
        } catch (e: Exception) {
            toast("Не удалось удалить приложение")
        }
    }

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    }

    private fun showSearch() {
        val et = EditText(this)
        et.hint = "Название приложения"
        et.setSingleLine()
        val lv = ListView(this)
        val results = ArrayList<AppInfo>()
        val adapter = ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, ArrayList<String>())
        lv.adapter = adapter
        fun refresh(q: String) {
            results.clear()
            for (a in apps) {
                if (q.isBlank() || a.label.contains(q, true)) results.add(a)
            }
            adapter.clear()
            adapter.addAll(results.map { it.label })
            adapter.notifyDataSetChanged()
        }
        refresh("")
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                refresh(s?.toString() ?: "")
            }
        })
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(10), dp(20), dp(10))
        box.addView(et, LinearLayout.LayoutParams(MATCH, WRAP))
        box.addView(lv, LinearLayout.LayoutParams(MATCH, dp(320)))
        val dlg = AlertDialog.Builder(this)
            .setTitle("Поиск приложения")
            .setView(box)
            .setNegativeButton("Закрыть", null)
            .create()
        lv.setOnItemClickListener { _, _, pos, _ ->
            if (pos >= 0 && pos < results.size) {
                dlg.dismiss()
                launchApp(results[pos].pkg)
            }
        }
        dlg.show()
    }

    // ------------------------------------------------------------------ часы и погода

    private fun applyClockStyle() {
        val lp = clockHolder.layoutParams as FrameLayout.LayoutParams
        when (cfg.clockStyle) {
            0 -> {
                clockHolder.visibility = View.VISIBLE
                lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                lp.topMargin = dp(20)
                lp.rightMargin = 0
                clockTime.textSize = 64f
                clockTime.background = null
                clockTime.setPadding(0, 0, 0, 0)
                clockDate.visibility = View.VISIBLE
            }
            1 -> {
                clockHolder.visibility = View.VISIBLE
                lp.gravity = Gravity.TOP or Gravity.END
                lp.topMargin = dp(22)
                lp.rightMargin = dp(28)
                clockTime.textSize = 20f
                clockTime.setPadding(dp(16), dp(6), dp(16), dp(6))
                clockTime.background = roundRect(0x99000000.toInt(), dp(20).toFloat())
                clockDate.visibility = View.GONE
            }
            else -> {
                clockHolder.visibility = View.GONE
            }
        }
        clockHolder.layoutParams = lp
    }

    private fun applyCity() {
        city = Cities.find(cfg.cityKey)
        tz = TimeZone.getTimeZone(city.tz)
    }

    private fun updateClock() {
        val now = Date()
        timeFmt.timeZone = tz
        dateFmt.timeZone = tz
        clockTime.text = timeFmt.format(now)
        val d = dateFmt.format(now)
        clockDate.text = if (d.isNotEmpty()) d.substring(0, 1).uppercase() + d.substring(1) else d
    }

    private fun refreshWeatherView() {
        if (!cfg.weatherOn) {
            weatherView.visibility = View.GONE
            return
        }
        weatherView.visibility = View.VISIBLE
        val raw = cfg.weatherRaw
        weatherView.text = if (raw.isNotEmpty()) Weather.format(raw, city.name) else city.name
    }

    private fun maybeRefreshWeather() {
        if (!cfg.weatherOn || weatherBusy) return
        val now = System.currentTimeMillis()
        val fresh = cfg.weatherRaw.isNotEmpty() && now - cfg.weatherAt < 30L * 60L * 1000L
        if (fresh || now - weatherTry < 60L * 1000L) return
        weatherTry = now
        weatherBusy = true
        val c = city
        Thread {
            val r = Weather.fetch(c)
            runOnUiThread {
                weatherBusy = false
                if (r != null && c.key == cfg.cityKey) {
                    cfg.weatherRaw = r
                    cfg.weatherAt = System.currentTimeMillis()
                    if (!isFinishing) refreshWeatherView()
                }
            }
        }.start()
    }

    // ------------------------------------------------------------------ фон и автосмена картинок

    private fun applyBackground() {
        handler.removeCallbacks(wpRunnable)
        root.background = buildBg(this, cfg)
        scrimView.visibility = if (cfg.leftScrim) View.VISIBLE else View.GONE
        wpFiles = Wallpapers.list(this)
        if (cfg.bgMode == 0 && wpFiles.isNotEmpty()) {
            if (wpCurrent < 0 || wpCurrent >= wpFiles.size) wpCurrent = pickNext(-1)
            bgA.alpha = 1f
            showWallpaper(wpFiles[wpCurrent], false)
            scheduleWallpaper()
        } else {
            wpGen++
            bgA.setImageDrawable(null)
            bgB.setImageDrawable(null)
            bgA.alpha = 0f
            bgB.alpha = 0f
            wpCurrent = -1
        }
    }

    private fun scheduleWallpaper() {
        handler.removeCallbacks(wpRunnable)
        if (cfg.bgMode == 0 && cfg.autoChange && wpFiles.size > 1) {
            handler.postDelayed(wpRunnable, cfg.intervalSec * 1000L)
        }
    }

    private fun pickNext(cur: Int): Int {
        val n = wpFiles.size
        if (n <= 1) return 0
        if (cfg.randomOrder) {
            var r = kotlin.random.Random.nextInt(n)
            while (r == cur) r = kotlin.random.Random.nextInt(n)
            return r
        }
        return (cur + 1) % n
    }

    private fun showWallpaper(f: File, animate: Boolean) {
        wpGen++
        val gen = wpGen
        val dm = resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        Thread {
            val bmp = Wallpapers.decode(f, w, h)
            runOnUiThread {
                if (gen == wpGen && bmp != null && !isFinishing) {
                    bgB.animate().cancel()
                    if (!animate) {
                        bgA.setImageBitmap(bmp)
                        bgB.alpha = 0f
                        bgB.setImageDrawable(null)
                    } else {
                        bgB.setImageBitmap(bmp)
                        bgB.alpha = 0f
                        bgB.animate().alpha(1f).setDuration(500).withEndAction {
                            if (gen == wpGen) {
                                bgA.setImageBitmap(bmp)
                                bgB.alpha = 0f
                                bgB.setImageDrawable(null)
                            }
                        }.start()
                    }
                }
            }
        }.start()
    }
}
