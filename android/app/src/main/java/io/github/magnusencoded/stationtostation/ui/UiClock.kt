package io.github.magnusencoded.stationtostation.ui

import androidx.compose.runtime.staticCompositionLocalOf
import java.time.Clock

val LocalClock = staticCompositionLocalOf<Clock> { Clock.systemDefaultZone() }
