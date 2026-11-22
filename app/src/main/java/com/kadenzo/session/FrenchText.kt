package com.kadenzo.session

/**
 * Prépare un texte pour la synthèse vocale : écrit les nombres en toutes lettres (en français),
 * car les voix lisent souvent mal les chiffres (« 108 » devient une suite de sons approximative).
 */
object FrenchText {
    private val units = listOf(
        "zéro", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix",
        "onze", "douze", "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf",
    )
    private val tens = listOf("", "", "vingt", "trente", "quarante", "cinquante", "soixante")

    /** Remplace chaque nombre entier (0 à 9 999) par son écriture en lettres. */
    fun normalize(text: String): String =
        Regex("\\d+").replace(text) { m ->
            val n = m.value.toLongOrNull()
            if (n == null || n > 9_999) m.value else toWords(n.toInt())
        }

    fun toWords(n: Int): String = when {
        n < 0 -> "moins " + toWords(-n)
        n < 20 -> units[n]
        n < 100 -> below100(n)
        n < 1000 -> below1000(n)
        else -> {
            val thousands = n / 1000
            val rest = n % 1000
            val head = if (thousands == 1) "mille" else below1000(thousands) + " mille"
            if (rest == 0) head else head + " " + below1000(rest)
        }
    }

    private fun below100(n: Int): String {
        if (n < 20) return units[n]
        val t = n / 10
        val u = n % 10
        return when (t) {
            7 -> if (u == 1) "soixante et onze" else "soixante-" + units[10 + u]            // 70–79
            8 -> if (u == 0) "quatre-vingts" else "quatre-vingt-" + units[u]               // 80–89
            9 -> "quatre-vingt-" + units[10 + u]                                           // 90–99
            else -> when (u) {
                0 -> tens[t]
                1 -> tens[t] + " et un"
                else -> tens[t] + "-" + units[u]
            }
        }
    }

    private fun below1000(n: Int): String {
        if (n < 100) return below100(n)
        val h = n / 100
        val r = n % 100
        val head = if (h == 1) "cent" else units[h] + " cent" + (if (r == 0) "s" else "")
        if (r == 0) return head
        // « quatre-vingts » perd son s quand il est suivi d'un autre mot : géré par below100 (80 seul = quatre-vingts)
        return head + " " + below100(r)
    }
}
