package app.veyl.core

/** The setup guide is offered on one launch only. After that the switches stay in Settings, without asking again. */
class SetupGate(private val read: () -> Boolean, private val write: () -> Unit) {
    fun shouldShow(s: SetupStatus): Boolean = SetupSteps.shouldShow(s, dismissed = read())

    /** Call once the first launch has been decided, whether or not the guide was shown. */
    fun close() = write()
}
