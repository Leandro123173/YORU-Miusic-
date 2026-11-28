// SettingsGlass.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/*
 * See-through settings.
 *
 * While a wallpaper (a picture or a looping video, Customise > Wallpaper) is picked, the settings
 * pages stop painting solid black: the page gets a light dark veil and the cards a see-through
 * fill, and the wallpaper behind them is blurred (AppWallpaper.kt reads [shown]). With no wallpaper
 * nothing changes: the pages stay solid black and the cards solid grey.
 *
 * A settings page tells this object it is on screen by using [settingsGlassBackground]. Two pages
 * overlap while they slide, so it counts them instead of keeping a flag.
 */
object SettingsGlass {
    /** how many settings pages are on screen right now */
    var shown by mutableIntStateOf(0)
        private set

    /** a wallpaper is picked; set by the wallpaper layer, which is always on screen */
    var wallpaperActive by mutableStateOf(false)
        internal set

    /** the veil over the wallpaper behind a settings page, 0 is clear and 1 is solid black */
    const val PageVeilAlpha = 0.28f

    /** how much of a card's own colour is kept while the wallpaper shows through it */
    const val CardAlpha = 0.58f

    /** true while the settings are on screen over a wallpaper */
    val clear: Boolean get() = wallpaperActive && shown > 0

    internal fun enter() {
        shown += 1
    }

    internal fun leave() {
        shown = (shown - 1).coerceAtLeast(0)
    }

    /** [base] as it should be painted on a settings card: see-through over a wallpaper, unchanged otherwise */
    fun fill(base: Color, alpha: Float = CardAlpha): Color = if (clear) base.copy(alpha = base.alpha * alpha) else base
}

/**
 * The background of a settings page. Over a wallpaper it is a light dark veil that lets the blurred
 * wallpaper show; without one it is solid black ([opaqueWithoutWallpaper] false leaves it clear
 * instead, for pages that never painted a background of their own). It also marks the page as on
 * screen, which is what makes the wallpaper blur.
 */
@Composable
fun Modifier.settingsGlassBackground(opaqueWithoutWallpaper: Boolean = true): Modifier {
    DisposableEffect(Unit) {
        SettingsGlass.enter()
        onDispose { SettingsGlass.leave() }
    }
    return when {
        SettingsGlass.wallpaperActive -> background(Color.Black.copy(alpha = SettingsGlass.PageVeilAlpha))
        opaqueWithoutWallpaper -> background(Color.Black)
        else -> this
    }
}
