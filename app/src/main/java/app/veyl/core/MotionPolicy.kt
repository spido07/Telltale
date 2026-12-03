package app.veyl.core

/**
 * Decorative motion runs only when it costs nothing the user asked to save. Compose already stretches or skips
 * animations with the system animator scale; Battery Saver is not covered by that, so it is checked here.
 */
object MotionPolicy {
    fun allowed(powerSave: Boolean, animatorScale: Float): Boolean = !powerSave && animatorScale > 0f
}
