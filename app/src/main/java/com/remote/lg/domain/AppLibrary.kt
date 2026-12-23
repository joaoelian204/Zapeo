package com.remote.lg.domain

import com.remote.lg.tv.AppCatalog
import com.remote.lg.tv.AppInfo
import com.remote.lg.tv.CatalogApp

/**
 * Reglas para decidir qué apps se muestran en el mando y en qué orden.
 * No guarda estado: recibe las listas y devuelve el resultado.
 */
object AppLibrary {

    /** Filtra apps del sistema; deja las instaladas por la persona. */
    fun isUserApp(app: AppInfo): Boolean =
        !((app.id.startsWith("com.webos.app.") && app.id != "com.webos.app.browser") ||
            app.id.startsWith("com.lge.") ||
            app.id.startsWith("com.palm."))

    /**
     * Apps rápidas a partir de lo instalado: primero las del catálogo con logo
     * conocido; si no hay ninguna, hasta 8 apps de la persona.
     */
    fun quickAppsFrom(installed: List<AppInfo>): List<CatalogApp> {
        val matched = AppCatalog.ALL.mapNotNull { cat ->
            val catId = normalize(cat.id)
            val catName = normalize(cat.name)
            val hit = installed.firstOrNull { app ->
                val appId = normalize(app.id)
                val title = normalize(app.title)
                appId == catId || title == catName ||
                    (catId.length >= 3 && appId.contains(catId)) ||
                    (catName.length >= 3 && title.contains(catName))
            }
            hit?.let { CatalogApp(it.id, cat.name, cat.logo) }
        }.distinctBy { it.id }
        if (matched.isNotEmpty()) return matched

        return installed.filter(::isUserApp).take(8).map {
            CatalogApp(it.id, it.title, AppCatalog.logoFor(it.id))
        }
    }

    /** Aplica el orden y las apps ocultas que eligió la persona. */
    fun arrange(list: List<CatalogApp>, order: List<String>, hidden: Set<String>): List<CatalogApp> {
        val position = order.withIndex().associate { (i, id) -> id to i }
        val base = list.withIndex().associate { (i, app) -> app.id to i }
        return list
            .filter { it.id !in hidden }
            .sortedBy { position[it.id] ?: (10_000 + (base[it.id] ?: 0)) }
    }

    /** Mueve `id` `delta` posiciones dentro de `ids`. Devuelve null si no cambia nada. */
    fun move(ids: List<String>, id: String, delta: Int): List<String>? {
        val index = ids.indexOf(id)
        if (delta == 0 || index < 0) return null
        val target = (index + delta).coerceIn(0, ids.lastIndex)
        if (target == index) return null
        return ids.toMutableList().apply { add(target, removeAt(index)) }
    }

    fun isYoutube(app: CatalogApp): Boolean =
        normalize(app.id).contains("youtube") || normalize(app.name).contains("youtube")

    /** Busca en el catálogo o en lo instalado la app que se nombra en la frase. */
    fun findNamedApp(phrase: String, installed: List<AppInfo>): CatalogApp? {
        val catalogHit = AppCatalog.ALL.firstOrNull { cat ->
            appKeywords(cat.name).any { containsWord(phrase, it) }
        }
        if (catalogHit != null) {
            val keys = appKeywords(catalogHit.name)
            val inst = installed.firstOrNull { app ->
                normalize(app.id) == normalize(catalogHit.id) ||
                    keys.any { normalize(app.title).contains(it) }
            }
            return CatalogApp(inst?.id ?: catalogHit.id, catalogHit.name, catalogHit.logo)
        }
        return installed.firstOrNull { app ->
            val title = normalize(app.title)
            title.length >= 3 && containsWord(phrase, title)
        }?.let { CatalogApp(it.id, it.title, AppCatalog.logoFor(it.id)) }
    }

    /** Nombre legible de la app en primer plano a partir de su id. */
    fun friendlyName(id: String): String {
        val n = id.lowercase()
        AppCatalog.find(id)?.let { return it.name }
        AppCatalog.ALL.firstOrNull { appKeywords(it.name).any { k -> n.contains(k) } }
            ?.let { return it.name }
        return when {
            n.contains("launcher") || n.contains("leanbacklauncher") -> "Inicio"
            n.contains("katniss") || n.contains("googlequicksearchbox") -> "Búsqueda de Google"
            n.contains("tv.settings") || n.endsWith(".settings") -> "Ajustes"
            n.contains("amazon") -> "Prime Video"
            n.contains("hbo") -> "Max"
            n.contains("browser") -> "Navegador"
            n.contains("livetv") || n.contains("tvinput") -> "TV en vivo"
            n.isBlank() -> "Inicio"
            else -> id.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
}
