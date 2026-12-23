package com.remote.lg.viewmodel

/** Estado de la sesión con el televisor. */
enum class ConnState {
    DISCONNECTED, CONNECTING, PAIRING, RECONNECTING, CONNECTED;

    /** Hay un intento en curso (conectar, emparejar o reconectar). */
    val isBusy: Boolean get() = this == CONNECTING || this == PAIRING || this == RECONNECTING
}

/** Opción especial de búsqueda: usa la búsqueda nativa de la TV. */
const val TV_SEARCH_ID = "__tv_search__"
