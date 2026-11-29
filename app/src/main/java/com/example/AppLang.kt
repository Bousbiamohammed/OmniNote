package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.Locale

/** In-app UI language. Only fixed interface text is translated. Notes, titles and tags are never touched. */
object AppLang {
    val SUPPORTED = listOf(
        "system" to "System default",
        "en" to "English",
        "ar" to "العربية",
        "fr" to "Français",
        "es" to "Español",
        "pt" to "Português",
        "de" to "Deutsch",
        "zh" to "简体中文"
    )

    /** Chosen code: "system" or one of the supported codes. Reading it in Compose recomposes on change. */
    var choice by mutableStateOf("system")
        private set
    private var effective by mutableStateOf("en")
    private var exact: Map<String, String> = emptyMap()
    private var patterns: List<Pair<Regex, String>> = emptyList()
    private var appContext: Context? = null

    val isRtl: Boolean get() = effective == "ar"

    fun init(context: Context) {
        appContext = context.applicationContext
        val saved = context.getSharedPreferences("omni_lang", Context.MODE_PRIVATE).getString("lang", "system") ?: "system"
        apply(saved)
    }

    fun set(code: String) {
        appContext?.getSharedPreferences("omni_lang", Context.MODE_PRIVATE)?.edit()?.putString("lang", code)?.apply()
        apply(code)
    }

    private fun apply(code: String) {
        val eff = if (code == "system") {
            val sys = Locale.getDefault().language
            val m = if (sys == "zh") "zh" else sys
            if (SUPPORTED.any { it.first == m }) m else "en"
        } else code
        load(eff)
        effective = eff
        choice = code
    }

    private fun load(code: String) {
        if (code == "en") { exact = emptyMap(); patterns = emptyList(); return }
        val ctx = appContext ?: return
        try {
            val text = ctx.assets.open("strings.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val o = JSONObject(text).getJSONObject(code)
            val m = HashMap<String, String>()
            val p = ArrayList<Pair<Regex, String>>()
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = o.getString(k)
                if (k.contains("{}")) {
                    val rx = k.split("{}").joinToString("(.+?)") { Regex.escape(it) }
                    p.add(Regex("^$rx$") to v)
                } else m[k] = v
            }
            exact = m
            patterns = p.sortedByDescending { it.first.pattern.length }
        } catch (e: Exception) {
            exact = emptyMap(); patterns = emptyList()
        }
    }

    fun translate(s: String): String {
        if (effective == "en" || s.isEmpty()) return s
        exact[s]?.let { return it }
        for ((rx, v) in patterns) {
            val m = rx.matchEntire(s) ?: continue
            var out = v
            for (i in 1 until m.groupValues.size) {
                val part = m.groupValues[i]
                out = out.replaceFirst("{}", exact[part] ?: part)
            }
            return out
        }
        return s
    }
}

/** Translates fixed interface text. Returns the English text when no translation exists. */
fun tr(s: String): String = AppLang.translate(s)
