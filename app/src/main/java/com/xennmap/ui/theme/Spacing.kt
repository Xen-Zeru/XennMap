package com.xennmap.ui.theme

import androidx.compose.ui.unit.dp

/** Spacing scale (4 dp grid). Use these instead of ad-hoc paddings. */
object XennSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 28.dp

    /** Horizontal padding of every full-screen page. */
    val screen = 16.dp
    /** Inner padding of cards and panels. */
    val card = 14.dp
    /** Vertical gap between cards and sections on a page. */
    val gap = 12.dp
    /** Margin between floating map panels and the screen edges. */
    val float = 8.dp

    /** Minimum touch target for any control (Material / WCAG). */
    val touchTarget = 48.dp
    /** Controls used while the boat is moving (wet hands, gloves). */
    val touchTargetLarge = 52.dp
}
