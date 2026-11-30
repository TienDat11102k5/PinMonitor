package com.theodoipin.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.theodoipin.app.R

/**
 * The 5 primary destinations of Theo Doi Pin.
 */
enum class PinDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int
) {
    OVERVIEW(
        route = "overview",
        labelRes = R.string.nav_overview,
        iconRes = R.drawable.ic_nav_overview
    ),
    CHARGING(
        route = "charging",
        labelRes = R.string.nav_charging,
        iconRes = R.drawable.ic_nav_charging
    ),
    APPS(
        route = "apps",
        labelRes = R.string.nav_apps,
        iconRes = R.drawable.ic_nav_apps
    ),
    ALERTS(
        route = "alerts",
        labelRes = R.string.nav_alerts,
        iconRes = R.drawable.ic_nav_alerts
    ),
    SETTINGS(
        route = "settings",
        labelRes = R.string.nav_settings,
        iconRes = R.drawable.ic_nav_settings
    )
}
