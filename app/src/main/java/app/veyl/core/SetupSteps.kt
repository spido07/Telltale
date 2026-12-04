package app.veyl.core

/** The switches Veyl needs to work fully, in the order the first-launch setup asks for them. */
enum class SetupStep { NOTIFICATIONS, USAGE, BATTERY, DND, REALTIME }

data class SetupStatus(
    val notifications: Boolean,
    val usageAccess: Boolean,
    val batteryUnrestricted: Boolean,
    val dndAccess: Boolean,
    val realtime: Boolean,
)

object SetupSteps {
    /** Steps still off, in asking order. */
    fun pending(s: SetupStatus): List<SetupStep> = SetupStep.entries.filter { step ->
        when (step) {
            SetupStep.NOTIFICATIONS -> !s.notifications
            SetupStep.USAGE -> !s.usageAccess
            SetupStep.BATTERY -> !s.batteryUnrestricted
            SetupStep.DND -> !s.dndAccess
            SetupStep.REALTIME -> !s.realtime
        }
    }

    /** At launch the setup appears while anything is off, unless the user chose "Later" this time. */
    fun shouldShow(s: SetupStatus, dismissed: Boolean): Boolean = !dismissed && pending(s).isNotEmpty()

    /** The step to show now: the first one still off that wasn't skipped in this run; null means the run is finished. */
    fun current(s: SetupStatus, skipped: Set<SetupStep>): SetupStep? = pending(s).firstOrNull { it !in skipped }
}
