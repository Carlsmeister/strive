package se.carlsmeister.strive.workout

/** Writes down what a rest asks of the phone. */
internal class FakeRestAlerts(var permission: Permission = Permission.Allowed, var answer: Boolean = true) : RestAlerts {
    val shown = mutableListOf<RestNotice>()
    var cleared = 0
    var tidied = 0
    var rings = 0
    var asked = 0
    var settingsOpened = 0

    override suspend fun show(notice: RestNotice) { shown += notice }
    override fun clear() { cleared++ }
    override fun tidy() { tidied++ }
    override fun ring() { rings++ }
    override suspend fun permission() = permission
    override suspend fun ask(): Boolean {
        asked++
        permission = if (answer) Permission.Allowed else Permission.Denied
        return answer
    }
    override fun openSettings() { settingsOpened++ }
}
