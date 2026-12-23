package com.remote.lg.domain

import java.text.Normalizer

/** Quita acentos y mayúsculas para comparar nombres y frases dichas por voz. */
fun normalize(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace("+", "")
        .trim()

/** Palabras significativas de un nombre de app ("Prime Video" -> ["prime"]). */
internal fun appKeywords(name: String): List<String> =
    normalize(name).split(" ").filter { it.length >= 3 && it != "video" }

/** True si `phrase` contiene la palabra completa `word`. */
internal fun containsWord(phrase: String, word: String): Boolean =
    Regex("\\b" + Regex.escape(word) + "\\b").containsMatchIn(phrase)
