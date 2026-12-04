package com.jarvis.ai

/**
 * One owner for the microphone.
 *
 * Android runs a single speech service for the whole app, so two live
 * listeners cancel each other in a loop: one starts, the other starts, the
 * first errors out with ERROR_CLIENT, both retry, and the app looks like it is
 * flipping between listening and waiting. The activity and the wake word
 * service both ask this object before they start listening, and the activity
 * always wins while it is on screen.
 */
object MicGate {

    const val OWNER_NONE = 0
    const val OWNER_ACTIVITY = 1
    const val OWNER_SERVICE = 2

    @Volatile
    var owner: Int = OWNER_NONE
        private set

    private val listeners = mutableListOf<(Int) -> Unit>()

    @Synchronized
    fun register(listener: (Int) -> Unit) {
        listeners.add(listener)
    }

    @Synchronized
    fun unregister(listener: (Int) -> Unit) {
        listeners.remove(listener)
    }

    /**
     * Takes the microphone for [who]. The activity can always take it away
     * from the service; the service only gets it when nobody else holds it.
     */
    @Synchronized
    fun acquire(who: Int): Boolean {

        if (owner == who) return true

        if (owner != OWNER_NONE && who != OWNER_ACTIVITY) return false

        owner = who

        notifyListeners()

        return true
    }

    @Synchronized
    fun release(who: Int) {

        if (owner != who) return

        owner = OWNER_NONE

        notifyListeners()
    }

    fun isActivityForeground(): Boolean = owner == OWNER_ACTIVITY

    /** True while the other side of the app is holding the microphone. */
    fun busyFor(who: Int): Boolean = owner != OWNER_NONE && owner != who

    private fun notifyListeners() {

        // Copy first: a listener may register or release while we iterate.
        val snapshot = listeners.toList()

        for (listener in snapshot) {
            try {
                listener(owner)
            } catch (_: Exception) {
            }
        }
    }
}
