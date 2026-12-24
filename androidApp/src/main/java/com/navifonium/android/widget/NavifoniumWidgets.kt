package com.navifonium.android.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.navifonium.android.MainActivity
import com.navifonium.android.NavifoniumAndroidApp
import com.navifonium.android.R
import com.navifonium.shared.domain.model.PersonalMixType

class WidgetPlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        (context.applicationContext as? NavifoniumAndroidApp)?.controller?.togglePlayPause()
    }
}

class WidgetNextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        (context.applicationContext as? NavifoniumAndroidApp)?.controller?.nextTrack()
    }
}

class WidgetPrevAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        (context.applicationContext as? NavifoniumAndroidApp)?.controller?.previousTrack()
    }
}

class WidgetInstantMixAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        (context.applicationContext as? NavifoniumAndroidApp)?.controller?.playPersonalMix(PersonalMixType.INSTANT_MIX)
    }
}

class CompactPlayerWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = (context.applicationContext as? NavifoniumAndroidApp)?.controller?.uiState?.value
        val title = state?.currentTrack?.title ?: "Navifonium"
        val artist = state?.currentTrack?.artist ?: "Tap to play music"
        val isPlaying = state?.playback?.isPlaying == true

        provideContent {
            CompactWidgetContent(title, artist, isPlaying)
        }
    }
}

@Composable
private fun CompactWidgetContent(title: String, artist: String, isPlaying: Boolean) {
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .cornerRadius(16.dp)
            .padding(12.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_navifonium_badge),
            contentDescription = "Navifonium",
            modifier = GlanceModifier.size(38.dp)
        )
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = title,
                style = TextStyle(color = ColorProvider(Color.White), fontWeight = FontWeight.Bold, fontSize = 15.sp),
                maxLines = 1
            )
            Text(
                text = artist,
                style = TextStyle(color = ColorProvider(Color(0xFF94A3B8)), fontSize = 12.sp),
                maxLines = 1
            )
        }
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = "⏮",
            style = TextStyle(color = ColorProvider(Color.White), fontSize = 18.sp),
            modifier = GlanceModifier.clickable(actionRunCallback<WidgetPrevAction>()).padding(6.dp)
        )
        Text(
            text = if (isPlaying) "⏸" else "▶",
            style = TextStyle(color = ColorProvider(Color(0xFF38BDF8)), fontSize = 20.sp, fontWeight = FontWeight.Bold),
            modifier = GlanceModifier.clickable(actionRunCallback<WidgetPlayPauseAction>()).padding(8.dp)
        )
        Text(
            text = "⏭",
            style = TextStyle(color = ColorProvider(Color.White), fontSize = 18.sp),
            modifier = GlanceModifier.clickable(actionRunCallback<WidgetNextAction>()).padding(6.dp)
        )
    }
}

class ExpandedPlayerWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = (context.applicationContext as? NavifoniumAndroidApp)?.controller?.uiState?.value
        val track = state?.currentTrack
        val isPlaying = state?.playback?.isPlaying == true

        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(Color(0xFF0F172A))
                    .cornerRadius(20.dp)
                    .padding(14.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_navifonium_badge),
                        contentDescription = "Navifonium",
                        modifier = GlanceModifier.size(44.dp)
                    )
                    Spacer(GlanceModifier.width(12.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = track?.title ?: "Navifonium Audiophile",
                            style = TextStyle(color = ColorProvider(Color.White), fontWeight = FontWeight.Bold, fontSize = 16.sp),
                            maxLines = 1
                        )
                        Text(
                            text = if (track != null) "${track.artist} • ${track.techBadge}" else "Navidrome / OpenSubsonic • 64-bit DSP",
                            style = TextStyle(color = ColorProvider(Color(0xFF38BDF8)), fontSize = 12.sp),
                            maxLines = 1
                        )
                    }
                }
                Spacer(GlanceModifier.height(12.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "⏮",
                        style = TextStyle(color = ColorProvider(Color.White), fontSize = 22.sp),
                        modifier = GlanceModifier.clickable(actionRunCallback<WidgetPrevAction>()).padding(10.dp)
                    )
                    Text(
                        text = if (isPlaying) "⏸" else "▶",
                        style = TextStyle(color = ColorProvider(Color(0xFF38BDF8)), fontSize = 26.sp, fontWeight = FontWeight.Bold),
                        modifier = GlanceModifier.clickable(actionRunCallback<WidgetPlayPauseAction>()).padding(12.dp)
                    )
                    Text(
                        text = "⏭",
                        style = TextStyle(color = ColorProvider(Color.White), fontSize = 22.sp),
                        modifier = GlanceModifier.clickable(actionRunCallback<WidgetNextAction>()).padding(10.dp)
                    )
                    Spacer(GlanceModifier.width(12.dp))
                    Text(
                        text = "✨ Mix",
                        style = TextStyle(color = ColorProvider(Color.White), fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        modifier = GlanceModifier
                            .background(Color(0xFF1E293B))
                            .cornerRadius(10.dp)
                            .clickable(actionRunCallback<WidgetInstantMixAction>())
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

class CompactPlayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompactPlayerWidget()
}

class ExpandedPlayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ExpandedPlayerWidget()
}
