// AppWallpaper.kt

package com.mochyy.mochymusic.ui.component

import android.net.Uri
import android.os.Build
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.constants.AppWallpaperDimKey
import com.mochyy.mochymusic.constants.AppWallpaperIsVideoKey
import com.mochyy.mochymusic.constants.AppWallpaperUriKey
import com.mochyy.mochymusic.constants.DefaultWallpaperDim
import com.mochyy.mochymusic.utils.rememberPreference

/*
 * The app's own wallpaper: a picture or a looping video picked in Customise > Wallpaper, drawn
 * behind every page. The pages that paint nothing of their own (Home, Library, Search...) show it
 * through. The settings pages are see-through over it too (SettingsGlass.kt): while one is on
 * screen the wallpaper is blurred, so the picture or video shows soft behind the cards.
 *
 * A video plays muted, takes no audio focus (so it never pauses the music) and stops while the app
 * isn't on screen, so it costs nothing in the background.
 */

/** true while a wallpaper is picked, so the app's scaffold lets it show through instead of painting over it */
@Composable
fun rememberAppWallpaperActive(): Boolean {
    val (uri) = rememberPreference(AppWallpaperUriKey, defaultValue = "")
    return uri.isNotBlank()
}

// how blurred the wallpaper gets behind the settings, in dp (android 12 and newer)
private val SettingsBlur = 26.dp

// below android 12 there is no blur effect, so the wallpaper is drawn this many times smaller and scaled back up, which softens it the same way
private const val LegacySoftenFactor = 10

/** the wallpaper, darkened by the picked amount so the text on top keeps reading; nothing while none is picked */
@Composable
fun AppWallpaperLayer(modifier: Modifier = Modifier) {
    val (uri) = rememberPreference(AppWallpaperUriKey, defaultValue = "")
    val (isVideo) = rememberPreference(AppWallpaperIsVideoKey, defaultValue = false)
    val (dim) = rememberPreference(AppWallpaperDimKey, defaultValue = DefaultWallpaperDim)
    val picked = uri.isNotBlank()
    // lets the settings pages know there is something to show through
    SideEffect { SettingsGlass.wallpaperActive = picked }
    if (!picked) return
    // the settings are open: ease the wallpaper into its blur, and back out when they close
    val soft by animateFloatAsState(
        targetValue = if (SettingsGlass.shown > 0) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "wallpaperSoft",
    )
    val softened = Modifier.softWallpaper(soft)
    Box(modifier.fillMaxSize()) {
        if (isVideo) {
            // keyed by the video, so picking another builds the player and its view again from scratch
            key(uri) { WallpaperVideo(uri = uri, modifier = softened) }
        } else {
            AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = softened.fillMaxSize(),
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim.coerceIn(0f, 0.9f))))
    }
}

/**
 * The wallpaper blurred by [amount] (0 is sharp, 1 is the full settings blur).
 * Android 12 and newer: a real blur, with the picture scaled up a little so the blurred edges never show.
 * Older: the picture is laid out [LegacySoftenFactor] times smaller and scaled back up in a layer of its own,
 * which gives the same soft look, switched on once the blur is more than half in.
 */
private fun Modifier.softWallpaper(amount: Float): Modifier {
    if (amount <= 0.001f) return this
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this
            .graphicsLayer {
                val grow = 1f + 0.08f * amount
                scaleX = grow
                scaleY = grow
            }
            .blur(radius = SettingsBlur * amount, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else if (amount >= 0.5f) {
        this.layout { measurable, constraints ->
            if (!constraints.hasBoundedWidth || !constraints.hasBoundedHeight) {
                val placeable = measurable.measure(constraints)
                return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val smallWidth = ((width + LegacySoftenFactor - 1) / LegacySoftenFactor).coerceAtLeast(1)
            val smallHeight = ((height + LegacySoftenFactor - 1) / LegacySoftenFactor).coerceAtLeast(1)
            val placeable = measurable.measure(Constraints.fixed(smallWidth, smallHeight))
            layout(width, height) {
                placeable.placeWithLayer(0, 0) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = width.toFloat() / smallWidth
                    scaleY = height.toFloat() / smallHeight
                    // drawn small into a buffer, then stretched: the stretch is what blurs it
                    compositingStrategy = CompositingStrategy.Offscreen
                }
            }
        }
    } else {
        this
    }
}

@Composable
internal fun WallpaperVideo(uri: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // a new player for each picked video; it's released the moment the video is changed or removed
    val player = remember(uri) {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(uri)))
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            // fills the screen and crops what doesn't fit, the way the image does
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            prepare()
            playWhenReady = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
    }
    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> player.play()
                Lifecycle.Event.ON_STOP -> player.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
    // a TextureView rather than a SurfaceView, so pages and sheets can slide over it like over any other layer
    AndroidView(
        factory = { viewContext -> TextureView(viewContext).also { player.setVideoTextureView(it) } },
        modifier = modifier.fillMaxSize(),
    )
}
