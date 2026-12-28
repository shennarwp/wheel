package com.shennarwp.wheel.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/** Whether this device only shows the data of the main phone. Then there are no keys that would change it. */
val LocalIsViewer = staticCompositionLocalOf { false }
