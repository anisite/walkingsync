package com.kadenzo

import java.io.File

/**
 * Les tests unitaires n'ont pas Android : on lit res/values/strings.xml (français) directement
 * et on branche cette lecture sur [stringProvider].
 */
object TestStrings {
    private val byId: Map<Int, String> by lazy {
        val xml = File("src/main/res/values/strings.xml").readText(Charsets.UTF_8)
        val values = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml).associate { it.groupValues[1] to decode(it.groupValues[2]) }
        val ids = Class.forName("com.kadenzo.R\$string").fields.associate { it.name to it.getInt(null) }
        ids.mapNotNull { (name, id) -> values[name]?.let { id to it } }.toMap()
    }

    private fun decode(raw: String): String {
        var t = raw.trim()
        if (t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length - 1)
        return t.replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    }

    fun install() {
        stringProvider = { id, args ->
            val fmt = byId[id] ?: error("ressource inconnue $id")
            if (args.isEmpty()) fmt else String.format(fmt, *args)
        }
    }
}
