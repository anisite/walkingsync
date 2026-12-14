package com.kadenzo

import androidx.annotation.StringRes
import java.util.Locale

/**
 * Langue de l'interface : français par défaut (res/values), anglais si la langue de l'application
 * (ou du téléphone) est l'anglais (res/values-en).
 */
object Lang {
    val en: Boolean get() = Locale.getDefault().language == "en"

    /** Format des nombres : virgule en français, point en anglais. */
    val locale: Locale get() = if (en) Locale.US else Locale.FRANCE
}

/**
 * Fournisseur des textes. Par défaut : les ressources d'Android. Les tests unitaires (sans Android) le remplacent
 * par une lecture directe de res/values/strings.xml.
 */
var stringProvider: (Int, Array<out Any?>) -> String = { id, args -> if (args.isEmpty()) Graph.app.getString(id) else Graph.app.getString(id, *args) }

/** Texte localisé depuis les fichiers de ressources (values/ = français, values-en/ = anglais). */
fun s(@StringRes id: Int, vararg args: Any?): String = stringProvider(id, args)

/**
 * Les noms des paliers restent en français dans le moteur de séance (ce sont des clés : « Récup… », « Échauff… »).
 * On les traduit seulement à l'affichage.
 */
fun stepName(label: String): String {
    val m = Regex("""^(Échauffement|Intervalle|Endurance)\s*(.*)$""").find(label)
    return when {
        m != null && m.groupValues[1] == "Échauffement" -> s(R.string.step_warmup, m.groupValues[2]).trim()
        m != null && m.groupValues[1] == "Intervalle" -> s(R.string.step_interval, m.groupValues[2]).trim()
        m != null -> label   // « Endurance k » : identique dans les deux langues
        label.startsWith("Récup") -> s(R.string.step_recovery)
        label.startsWith("Retour") -> s(R.string.step_cooldown)
        label.startsWith("Dernier palier") -> s(R.string.step_last)
        label.startsWith("Rampe") -> s(R.string.step_ramp, label.removePrefix("Rampe").trim())
        else -> label
    }
}

/** Les avertissements du moteur gardent leur début français comme clé (« FC élevée… ») ; on les traduit à l'affichage. */
fun warningText(w: String): String = if (w.startsWith("FC élevée")) s(R.string.warning_hr_high) else w
