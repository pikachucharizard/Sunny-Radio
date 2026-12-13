package com.sgradio.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.sgradio.app.data.Station
import com.sgradio.app.playback.PlayerUi

@Composable
fun RainbowBar(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(Dimens.rainbowBar)
            .background(Rainbow.brush)
    )
}

@Composable
fun StationLogo(station: Station?, size: Dp, modifier: Modifier = Modifier) {
    var loaded by remember(station?.logo) { mutableStateOf(false) }
    val index = Rainbow.indexFor(station?.name ?: "")
    val bg = if (loaded) MaterialTheme.colorScheme.surfaceVariant else Rainbow.soft(index)
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(Dimens.radius))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(
                station?.initials ?: "FM",
                color = Rainbow.strong(index),
                style = if (size > Dimens.playButton) MaterialTheme.typography.displayMedium else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        val logo = station?.logo
        if (!logo.isNullOrBlank()) {
            AsyncImage(
                model = logo,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
                modifier = Modifier
                    .matchParentSize()
                    .padding(Dimens.xs),
            )
        }
    }
}

@Composable
fun StationRow(
    station: Station,
    playing: Boolean,
    favourite: Boolean,
    onPlay: () -> Unit,
    onToggleFavourite: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClickLabel = "Play ${station.name}") { onPlay() },
        colors = ListItemDefaults.colors(
            containerColor = if (playing) Rainbow.soft(Rainbow.indexFor(station.name)) else MaterialTheme.colorScheme.background,
        ),
        leadingContent = { StationLogo(station, Dimens.logo) },
        headlineContent = {
            Text(
                station.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (playing) FontWeight.SemiBold else null,
            )
        },
        supportingContent = { Text(station.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { FavouriteButton(favourite, onToggleFavourite) },
    )
}

@Composable
fun FavouriteButton(favourite: Boolean, onToggle: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onToggle, enabled = enabled) {
        Icon(
            if (favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (favourite) "Remove from favourites" else "Add to favourites",
            tint = if (favourite) MaterialTheme.colorScheme.secondary else LocalContentColor.current,
        )
    }
}

@Composable
fun PlayPauseButton(ui: PlayerUi, onToggle: () -> Unit, large: Boolean = false) {
    val size = if (large) Dimens.playButton else Dimens.logoMini
    FilledIconButton(onClick = onToggle, modifier = Modifier.size(size)) {
        when {
            ui.buffering -> CircularProgressIndicator(
                modifier = Modifier
                    .size(size / 2)
                    .semantics { contentDescription = "Connecting, tap to stop" },
                strokeWidth = Dimens.stroke,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            ui.isPlaying -> Icon(Icons.Rounded.Pause, contentDescription = "Pause", modifier = Modifier.size(size / 2))
            else -> Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", modifier = Modifier.size(size / 2))
        }
    }
}

fun statusLine(ui: PlayerUi): String = when {
    ui.error -> "Station isn't answering. Tap play to try again."
    ui.buffering -> "Connecting…"
    ui.nowPlaying.isNotBlank() -> ui.nowPlaying
    ui.isPlaying -> "On air"
    else -> "Paused"
}

@Composable
fun MiniPlayer(ui: PlayerUi, onToggle: () -> Unit, onOpen: () -> Unit) {
    Column {
        RainbowBar()
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Open player") { onOpen() },
        ) {
            Row(
                Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StationLogo(ui.station, Dimens.logoMini)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = Dimens.m)
                ) {
                    Text(
                        ui.station?.name ?: ui.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        statusLine(ui),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ui.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                PlayPauseButton(ui, onToggle)
            }
        }
    }
}

@Composable
fun ScreenHeader(title: String, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = Dimens.l, end = Dimens.s, top = Dimens.m, bottom = Dimens.s)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            action?.invoke()
        }
        Box(
            Modifier
                .padding(top = Dimens.xs)
                .width(Dimens.underline)
                .height(Dimens.rainbowBar)
                .clip(RoundedCornerShape(Dimens.xs))
                .background(Rainbow.brush)
        )
    }
}

/** Seven round Mon–Sun toggles, each in its own rainbow colour. */
@Composable
fun DayPicker(days: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val names = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        names.forEachIndexed { i, name ->
            val on = days and (1 shl i) != 0
            Surface(
                shape = CircleShape,
                color = if (on) Rainbow.bright[i] else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (on) Rainbow.onBright[i] else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(Dimens.dayDot)
                    .toggleable(value = on, role = Role.Checkbox) { onChange(days xor (1 shl i)) }
                    .semantics { contentDescription = name },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(name.take(2), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(Dimens.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Dimens.logo))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.invoke()
    }
}

@Composable
fun SkeletonRow() {
    val pulse = rememberInfiniteTransition(label = "skeleton")
    val alpha by pulse.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha",
    )
    val shade = MaterialTheme.colorScheme.surfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l, vertical = Dimens.m)
            .alpha(alpha),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(Dimens.logo)
                .clip(RoundedCornerShape(Dimens.radius))
                .background(shade)
        )
        Column(Modifier.padding(start = Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Box(
                Modifier
                    .fillMaxWidth(0.6f)
                    .height(Dimens.skeletonLine)
                    .clip(RoundedCornerShape(Dimens.xs))
                    .background(shade)
            )
            Box(
                Modifier
                    .fillMaxWidth(0.35f)
                    .height(Dimens.skeletonLine)
                    .clip(RoundedCornerShape(Dimens.xs))
                    .background(shade)
            )
        }
    }
}

fun shareStation(context: Context, station: Station) {
    val link = station.homepage ?: station.url
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, "Tuning in to ${station.name} on Sunny Radio: $link")
    context.startActivity(Intent.createChooser(send, "Share station"))
}
