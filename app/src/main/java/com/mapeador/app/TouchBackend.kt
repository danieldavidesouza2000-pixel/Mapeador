package com.mapeador.app

/** Quem realmente injeta os toques (hoje: Shizuku). */
interface TouchBackend {
    fun has(id: Int): Boolean
    fun targetOf(id: Int): FloatArray?
    fun down(id: Int, x: Float, y: Float)
    fun moveTo(id: Int, x: Float, y: Float)
    fun moveBy(id: Int, dx: Float, dy: Float)
    fun up(id: Int)
    fun releaseAll()
}
