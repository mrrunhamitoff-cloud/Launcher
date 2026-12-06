package ru.rinat.launcher

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class AppInfo(val pkg: String, val label: String, val icon: Drawable)

object Apps {

    /** Все приложения, которые можно запустить (ТВ и обычные), без самого лаунчера. */
    fun load(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val map = LinkedHashMap<String, AppInfo>()
        val cats = listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        for (cat in cats) {
            val i = Intent(Intent.ACTION_MAIN)
            i.addCategory(cat)
            val list = try {
                pm.queryIntentActivities(i, 0)
            } catch (e: Exception) {
                emptyList()
            }
            for (ri in list) {
                val pkg = ri.activityInfo.packageName
                if (pkg == ctx.packageName || map.containsKey(pkg)) continue
                val label = ri.loadLabel(pm).toString()
                map[pkg] = AppInfo(pkg, label, ri.loadIcon(pm))
            }
        }
        return map.values.sortedBy { it.label.lowercase() }
    }

    fun launch(ctx: Context, pkg: String): Boolean {
        val pm = ctx.packageManager
        val i = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
        if (i == null) return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(i)
            true
        } catch (e: Exception) {
            false
        }
    }
}
