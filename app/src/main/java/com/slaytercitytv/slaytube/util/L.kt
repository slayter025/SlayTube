package com.slaytercitytv.slaytube.util

import android.app.Activity
import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

/** Język aplikacji: "" = systemowy, albo kod (pl, en, es). */
object LocaleHelper {
    const val PREFS = "slaytube_settings"
    const val KEY = "language"

    fun saved(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    private fun systemLocale(): Locale = Resources.getSystem().configuration.locales[0]

    fun wrap(context: Context): Context {
        val tag = saved(context)
        if (tag.isBlank()) {
            Locale.setDefault(systemLocale())
            return context
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val cfg = Configuration(context.resources.configuration)
        cfg.setLocales(LocaleList(locale))
        return context.createConfigurationContext(cfg)
    }
}

/** Teksty dla kodu spoza UI (serwis, silnik, komunikaty), zawsze w aktualnym języku aplikacji. */
// Trzyma tylko applicationContext (żyje tyle co aplikacja), więc nie ma wycieku pamięci
@SuppressLint("StaticFieldLeak")
object L {
    private lateinit var app: Context
    @Volatile private var ctx: Context? = null

    fun init(context: Context) {
        app = context.applicationContext
        refresh()
    }

    fun refresh() {
        ctx = LocaleHelper.wrap(app)
    }

    private val c: Context get() = ctx ?: app

    fun s(@StringRes id: Int): String = c.getString(id)
    fun s(@StringRes id: Int, vararg args: Any): String = c.getString(id, *args)
    fun q(@PluralsRes id: Int, count: Int): String = c.resources.getQuantityString(id, count, count)

    val language: String get() = c.resources.configuration.locales[0].language
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
