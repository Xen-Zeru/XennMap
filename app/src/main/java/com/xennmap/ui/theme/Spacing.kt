package com.xennmap.ui.theme

import androidx.compose.ui.unit.dp

/** Spacing scale (4 dp grid). Use these instead of ad-hoc paddings. */
object XennSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp

    /** Horizontal padding of every full-screen page. */
    val screen = 16.dp
    /** Inner padding of cards and panels. */
    val card = 16.dp

    /** Minimum touch target for any control (Material / WCAG). */
    val touchTarget = 48.dp
    /** Controls used while the boat is moving (wet hands, gloves). */
    val touchTargetLarge = 56.dp
}
