package com.remote.lg.viewmodel

/**
 * Botones del mando. La pantalla del mando solo conoce esta interfaz, así no
 * depende del ViewModel ni recibe decenas de lambdas sueltas.
 */
interface RemoteActions {
    // Navegación
    fun up()
    fun down()
    fun left()
    fun right()
    fun enter()
    fun back()
    fun home()
    fun menu()

    // Volumen y canales
    fun volumeUp()
    fun volumeDown()
    fun toggleMute()
    fun channelUp()
    fun channelDown()

    // Reproducción
    fun play()
    fun pause()
    fun fastForward()
    fun rewind()

    // Teclas de colores y números
    fun red()
    fun green()
    fun yellow()
    fun blue()
    fun num(n: Int)

    // Sistema
    fun powerOff()
    fun launch(appId: String)
    fun openTvSearch()

    // Touchpad
    fun movePointer(dx: Int, dy: Int, drag: Boolean)
    fun tapPointer()
    fun scrollPointer(dx: Int, dy: Int)
}
