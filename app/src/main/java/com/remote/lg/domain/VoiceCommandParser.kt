package com.remote.lg.domain

import com.remote.lg.tv.CatalogApp

/** Lo que la persona pidió por voz, ya interpretado. */
sealed interface VoiceCommand {
    data object Empty : VoiceCommand
    data object PowerOff : VoiceCommand
    data object MuteOn : VoiceCommand
    data object ToggleMute : VoiceCommand
    data object VolumeUp : VoiceCommand
    data object VolumeDown : VoiceCommand
    data object ChannelUp : VoiceCommand
    data object ChannelDown : VoiceCommand
    data object Pause : VoiceCommand
    data object Play : VoiceCommand
    data object FastForward : VoiceCommand
    data object Rewind : VoiceCommand
    data object Home : VoiceCommand
    data object Back : VoiceCommand
    data object Menu : VoiceCommand
    data object Up : VoiceCommand
    data object Down : VoiceCommand
    data object Left : VoiceCommand
    data object Right : VoiceCommand
    data object Ok : VoiceCommand
    data class Search(val query: String, val target: CatalogApp?) : VoiceCommand
    /** `app` es null cuando se pidió abrir algo que no está instalado. */
    data class Open(val app: CatalogApp?) : VoiceCommand
    data class TypeText(val text: String) : VoiceCommand
}

/**
 * Traduce frases en español ("sube el volumen", "busca Interestelar en
 * Netflix", "abre YouTube") a comandos del mando.
 *
 * @param resolveSearchApp app donde buscar según la frase normalizada (o la predeterminada).
 * @param findApp app instalada que se nombra en la frase normalizada.
 */
class VoiceCommandParser(
    private val resolveSearchApp: (String) -> CatalogApp?,
    private val findApp: (String) -> CatalogApp?
) {

    fun parse(raw: String): VoiceCommand {
        val original = raw.trim()
        if (original.isEmpty()) return VoiceCommand.Empty
        val n = normalize(original)
        fun has(vararg words: String) = words.any { containsWord(n, it) }

        if ((has("apaga", "apagar", "apagala", "apagate") && has("tele", "tv", "television", "todo")) ||
            n == "apaga" || n == "apagar"
        ) return VoiceCommand.PowerOff

        if (has("silencio", "mutear", "mute", "mudo", "muda")) return VoiceCommand.MuteOn

        if (has("volumen", "vol")) {
            if (has("sube", "subi", "subir", "subele", "subile", "aumenta", "aumentar", "mas", "arriba", "alto")) return VoiceCommand.VolumeUp
            if (has("baja", "bajar", "bajale", "disminuye", "disminuir", "menos", "abajo", "bajo")) return VoiceCommand.VolumeDown
        }

        if (has("canal")) {
            if (has("sube", "subi", "subir", "arriba", "siguiente", "aumenta")) return VoiceCommand.ChannelUp
            if (has("baja", "bajar", "abajo", "anterior", "disminuye")) return VoiceCommand.ChannelDown
        }

        if (has("pausa", "pausar", "pausala", "deten", "detener")) return VoiceCommand.Pause
        if (has("reproduce", "reproducir", "play", "dale", "continua", "continuar")) return VoiceCommand.Play
        if (has("adelanta", "avanza", "adelantar", "avanzar")) return VoiceCommand.FastForward
        if (has("retrocede", "atrasa", "retroceder", "atrasar")) return VoiceCommand.Rewind

        if (has("inicio", "home", "principal")) return VoiceCommand.Home
        if (has("atras", "volver", "regresar")) return VoiceCommand.Back
        if (has("menu")) return VoiceCommand.Menu
        if (has("arriba", "subi", "sube")) return VoiceCommand.Up
        if (has("abajo", "baja", "baje")) return VoiceCommand.Down
        if (has("izquierda")) return VoiceCommand.Left
        if (has("derecha")) return VoiceCommand.Right
        if (has("ok", "acepta", "aceptar", "selecciona", "seleccionar", "confirmar")) return VoiceCommand.Ok

        if (SEARCH.containsMatchIn(n)) return parseSearch(original, n)

        if (OPEN.containsMatchIn(n) || ENTER_TO.containsMatchIn(n)) return VoiceCommand.Open(findApp(n))

        return VoiceCommand.TypeText(original)
    }

    private fun parseSearch(original: String, n: String): VoiceCommand.Search {
        var query = SEARCH_VERB.find(n)
            ?.let { original.substring(it.range.last + 1).trim() }
            ?.takeIf { it.isNotEmpty() }
            ?: original

        val target = resolveSearchApp(n)
        query = if (target != null) {
            val firstWord = target.name.split(" ").first()
            query.replace(Regex("(?i)\\s+en\\s+" + Regex.escape(target.name)), "")
                .replace(Regex("(?i)\\s+en\\s+" + Regex.escape(firstWord)), "")
                .replace(Regex("(?i)^en\\s+" + Regex.escape(target.name) + "\\s*"), "")
                .replace(Regex("(?i)^en\\s+" + Regex.escape(firstWord) + "\\s*"), "")
                .trim()
        } else {
            query.replace(Regex("(?i)\\s+en\\s+la\\s+(tv|tele|television)"), "").trim()
        }.ifEmpty { original }
        return VoiceCommand.Search(query, target)
    }

    private companion object {
        val SEARCH = Regex("\\b(busca|buscar|busco|buscame|encuentra)\\b|\\bquiero ver\\b")
        val SEARCH_VERB = Regex("(?i)\\b(busca|buscar|busco|buscame|encuentra|quiero\\s+ver)\\s+(por\\s+)?")
        val OPEN = Regex("\\b(abre|abri|abrir|abreme|abrime|pon|poner|ponme|lanza|lanzar|inicia|iniciar)\\b")
        val ENTER_TO = Regex("\\b(entra|entrar) a\\b")
    }
}
