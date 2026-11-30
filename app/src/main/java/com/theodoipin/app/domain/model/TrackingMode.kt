package com.theodoipin.app.domain.model

/**
 * Background battery tracking strategies.
 */
enum class TrackingMode {
    /**
     * Runs a lightweight specialUse foreground service solely to keep dynamic broadcasts alive;
     * periodic sampling only runs while the screen is on and the device is not charging.
     */
    ACCURATE,

    /**
     * Runs no persistent foreground service; syncs via WorkManager (>= 15 min) and on app launch.
     */
    ULTRA_SAVER
}
