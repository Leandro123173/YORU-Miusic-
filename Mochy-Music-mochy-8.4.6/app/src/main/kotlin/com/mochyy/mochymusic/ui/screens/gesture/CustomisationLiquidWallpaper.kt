// CustomisationLiquidWallpaper.kt

package com.mochyy.mochymusic.ui.screens.gesture

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AppWallpaperDimKey
import com.mochyy.mochymusic.constants.AppWallpaperIsVideoKey
import com.mochyy.mochymusic.constants.AppWallpaperUriKey
import com.mochyy.mochymusic.constants.ChromeGlassStyle
import com.mochyy.mochymusic.constants.ChromeGlassStyleKey
import com.mochyy.mochymusic.constants.HideHomeContentKey
import com.mochyy.mochymusic.constants.DefaultLiquidGlassIntensity
import com.mochyy.mochymusic.constants.DefaultWallpaperDim
import com.mochyy.mochymusic.constants.LiquidGlassIntensityKey
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import kotlin.math.roundToInt

private val CardTitleText = TextStyle(
    fontFamily = InterFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 15.sp,
    letterSpacing = (-0.03).em,
)

private val BodyText = TextStyle(
    fontFamily = InterFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    letterSpacing = (-0.01).em,
)

private val ButtonText = TextStyle(
    fontFamily = InterFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 12.sp,
    letterSpacing = (-0.02).em,
)

private val ButtonShape = RoundedCornerShape(14.dp)

// liquid glass: one switch for the bars, the player's cards and the floating bubble, and how strongly it bends and shines
@Composable
internal fun LiquidGlassSection(modifier: Modifier = Modifier) {
    val (style, setStyle) = rememberEnumPreference(ChromeGlassStyleKey, defaultValue = ChromeGlassStyle.LIQUID)
    val (intensity, setIntensity) = rememberPreference(LiquidGlassIntensityKey, defaultValue = DefaultLiquidGlassIntensity)
    val on = style == ChromeGlassStyle.LIQUID
    val bendSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    Column(modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(LabColors.Card)
                .padding(start = CardTextInset, end = 18.dp, top = 16.dp, bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.liquid_glass_title),
                    style = CardTitleText,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AppSwitch(
                    checked = on,
                    // off goes back to the frosted glass; a look module's glass is replaced while this is on
                    onCheckedChange = { setStyle(if (it) ChromeGlassStyle.LIQUID else ChromeGlassStyle.FROSTED) },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.liquid_glass_desc),
                style = BodyText,
                color = Color.White.copy(alpha = 0.5f),
            )
            if (!bendSupported) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.liquid_glass_older_phone),
                    style = BodyText,
                    color = Color.White.copy(alpha = 0.5f),
                )
            }
        }
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = stringResource(R.string.liquid_glass_intensity),
            valueText = "${(intensity * 100f).roundToInt()}%",
            startLabel = stringResource(R.string.liquid_glass_soft),
            endLabel = stringResource(R.string.liquid_glass_strong),
            fraction = intensity.coerceIn(0f, 1f),
            onFractionChange = { setIntensity(it.coerceIn(0f, 1f)) },
            enabled = on,
        )
        Spacer(Modifier.height(11.dp))
        val (hideHome, setHideHome) = rememberPreference(HideHomeContentKey, defaultValue = false)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(LabColors.Card)
                .padding(start = CardTextInset, end = 18.dp, top = 16.dp, bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.hide_home_content_title),
                    style = CardTitleText,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AppSwitch(checked = hideHome, onCheckedChange = { setHideHome(it) })
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.hide_home_content_desc),
                style = BodyText,
                color = Color.White.copy(alpha = 0.5f),
            )
        }
    }
}

// the app's wallpaper: a picture or a looping video from the phone, and how much it's darkened
@Composable
internal fun WallpaperSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (uri, setUri) = rememberPreference(AppWallpaperUriKey, defaultValue = "")
    val (isVideo, setIsVideo) = rememberPreference(AppWallpaperIsVideoKey, defaultValue = false)
    val (dim, setDim) = rememberPreference(AppWallpaperDimKey, defaultValue = DefaultWallpaperDim)
    val picked = uri.isNotBlank()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { chosen: Uri? ->
        if (chosen == null) return@rememberLauncherForActivityResult
        // the phone only lets the app read the file again later if it's told to keep the permission
        val kept = runCatching {
            context.contentResolver.takePersistableUriPermission(chosen, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.isSuccess
        if (!kept) return@rememberLauncherForActivityResult
        // the old wallpaper's permission goes back, unless the same file was picked again
        if (uri != chosen.toString()) releasePermission(context, uri)
        setIsVideo(context.contentResolver.getType(chosen)?.startsWith("video/") == true)
        setUri(chosen.toString())
    }

    Column(modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(LabColors.Card)
                .padding(start = CardTextInset, end = 18.dp, top = 16.dp, bottom = 18.dp),
        ) {
            Text(
                text = stringResource(R.string.wallpaper_title),
                style = CardTitleText,
                color = Color.White,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.wallpaper_desc),
                style = BodyText,
                color = Color.White.copy(alpha = 0.5f),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(
                    when {
                        !picked -> R.string.wallpaper_none
                        isVideo -> R.string.wallpaper_video
                        else -> R.string.wallpaper_image
                    },
                ),
                style = ButtonText,
                color = Color.White.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WallpaperButton(
                    text = stringResource(if (picked) R.string.wallpaper_change else R.string.wallpaper_choose),
                    onClick = { picker.launch(arrayOf("image/*", "video/*")) },
                )
                if (picked) {
                    WallpaperButton(
                        text = stringResource(R.string.wallpaper_remove),
                        onClick = {
                            releasePermission(context, uri)
                            setUri("")
                            setIsVideo(false)
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = stringResource(R.string.wallpaper_dim),
            valueText = "${(dim * 100f).roundToInt()}%",
            startLabel = stringResource(R.string.wallpaper_dim_none),
            endLabel = stringResource(R.string.wallpaper_dim_dark),
            fraction = (dim / MaxWallpaperDim).coerceIn(0f, 1f),
            onFractionChange = { setDim((it * MaxWallpaperDim).coerceIn(0f, MaxWallpaperDim)) },
            enabled = picked,
        )
    }
}

// the layer clamps at the same 90%, so the slider's end is as dark as it gets
private const val MaxWallpaperDim = 0.9f

@Composable
private fun WallpaperButton(text: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(ButtonShape)
            .background(LabColors.Row)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(text = text, style = ButtonText, color = Color.White)
    }
}

// gives the phone back the permission to read a wallpaper that's been replaced or removed
private fun releasePermission(context: Context, uri: String) {
    if (uri.isBlank()) return
    runCatching {
        context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
