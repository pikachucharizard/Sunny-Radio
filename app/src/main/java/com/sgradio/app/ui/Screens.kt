package com.sgradio.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sgradio.app.MainViewModel
import com.sgradio.app.data.Country
import com.sgradio.app.data.Library
import com.sgradio.app.data.Station
import com.sgradio.app.filterStations
import com.sgradio.app.playback.PlaybackService
import com.sgradio.app.playback.PlayerUi
import com.sgradio.app.topTags
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
private fun rainbowChipColors(i: Int) = FilterChipDefaults.filterChipColors(
    selectedContainerColor = Rainbow.soft(i),
    selectedLabelColor = Rainbow.strong(i),
    selectedLeadingIconColor = Rainbow.strong(i),
)

// ---- Stations, search and genres ------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationsScreen(
    vm: MainViewModel,
    ui: PlayerUi,
    favIds: Set<String>,
    onPlay: (Station) -> Unit,
    onFavourite: (Station) -> Unit,
) {
    val country by vm.country.collectAsStateWithLifecycle()
    val stations by vm.stations.collectAsStateWithLifecycle()
    val loadingSet by vm.loading.collectAsStateWithLifecycle()
    val errors by vm.errors.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val tag by vm.tag.collectAsStateWithLifecycle()
    val world by vm.worldResults.collectAsStateWithLifecycle()
    val worldLoading by vm.worldLoading.collectAsStateWithLifecycle()
    val loading = country in loadingSet
    val error = errors[country]
    val tags = remember(stations) { topTags(stations) }
    val shown = remember(stations, query, tag) { filterStations(stations, query, tag) }
    val focus = LocalFocusManager.current

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Sunny Radio")

        Row(
            Modifier.padding(start = Dimens.l, end = Dimens.l, bottom = Dimens.s),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Country.entries.forEachIndexed { i, c ->
                FilterChip(
                    selected = country == c,
                    onClick = { vm.selectCountry(c) },
                    label = { Text(c.label) },
                    leadingIcon = if (country == c) {
                        { Icon(Icons.Rounded.Check, contentDescription = null) }
                    } else null,
                    colors = rainbowChipColors(if (i == 0) 0 else 4),
                )
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = vm::setQuery,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.l),
            placeholder = { Text("Name, genre or frequency") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { vm.setQuery("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(Dimens.radiusLarge),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )
        if (tags.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimens.l, vertical = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                item {
                    FilterChip(
                        selected = tag == null,
                        onClick = { vm.setTag(null) },
                        label = { Text("All") },
                        colors = rainbowChipColors(6),
                    )
                }
                itemsIndexed(tags) { i, t ->
                    FilterChip(
                        selected = tag == t,
                        onClick = { vm.setTag(if (tag == t) null else t) },
                        label = { Text(t.replaceFirstChar { it.titlecase(Locale.getDefault()) }) },
                        colors = rainbowChipColors(i),
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = loading && stations.isNotEmpty(),
            onRefresh = vm::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                stations.isEmpty() && loading -> LazyColumn(Modifier.fillMaxSize()) {
                    items(8) { SkeletonRow() }
                }

                stations.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        EmptyState(
                            Icons.Rounded.WifiOff,
                            "Can't reach the ${country.label} station list",
                            error ?: "Pull down or tap below to try again.",
                        ) {
                            Button(onClick = vm::refresh) { Text("Try again") }
                        }
                    }
                }

                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(shown, key = { it.id }) { s ->
                        StationRow(s, ui.station?.id == s.id, s.id in favIds, { onPlay(s) }, { onFavourite(s) })
                    }
                    if (shown.isEmpty() && query.isBlank()) {
                        item(key = "no-genre") {
                            EmptyState(Icons.Rounded.Radio, "Nothing in this genre", "Pick another chip, or tap All.")
                        }
                    }
                    if (query.isNotBlank()) {
                        if (shown.isEmpty()) {
                            item(key = "no-local") {
                                Text(
                                    "No ${country.label} station matches “${query.trim()}”.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(Dimens.l),
                                )
                            }
                        }
                        val results = world
                        when {
                            worldLoading -> item(key = "world-loading") {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(Dimens.l),
                                    contentAlignment = Alignment.Center,
                                ) { CircularProgressIndicator() }
                            }

                            results == null -> item(key = "world-button") {
                                TextButton(
                                    onClick = vm::searchWorldwide,
                                    modifier = Modifier.padding(horizontal = Dimens.s),
                                ) {
                                    Icon(Icons.Rounded.Public, contentDescription = null)
                                    Spacer(Modifier.width(Dimens.s))
                                    Text("Look for it worldwide")
                                }
                            }

                            results.isEmpty() -> item(key = "world-empty") {
                                Text(
                                    "Nothing worldwide either. Try a shorter name.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(Dimens.l),
                                )
                            }

                            else -> {
                                item(key = "world-header") {
                                    Text(
                                        "Worldwide",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                                    )
                                }
                                items(results, key = { "w_" + it.id }) { s ->
                                    StationRow(s, ui.station?.id == s.id, s.id in favIds, { onPlay(s) }, { onFavourite(s) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---- Favourites ----------------------------------------------------------------------------

@Composable
fun FavouritesScreen(
    favourites: List<Station>,
    ui: PlayerUi,
    onPlay: (Station) -> Unit,
    onFavourite: (Station) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Favourites")
        if (favourites.isEmpty()) {
            EmptyState(
                Icons.Rounded.FavoriteBorder,
                "No favourites yet",
                "Tap the heart next to any station and it will wait for you here.",
            )
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(favourites, key = { it.id }) { s ->
                    StationRow(s, ui.station?.id == s.id, true, { onPlay(s) }, { onFavourite(s) })
                }
            }
        }
    }
}

// ---- Recently played -----------------------------------------------------------------------

@Composable
fun RecentScreen(
    recents: List<Station>,
    favIds: Set<String>,
    ui: PlayerUi,
    onPlay: (Station) -> Unit,
    onFavourite: (Station) -> Unit,
    onClear: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Recently played") {
            if (recents.isNotEmpty()) TextButton(onClick = onClear) { Text("Clear") }
        }
        if (recents.isEmpty()) {
            EmptyState(
                Icons.Rounded.History,
                "Nothing played yet",
                "Stations you listen to will show up here, newest first.",
            )
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(recents, key = { it.id }) { s ->
                    StationRow(s, ui.station?.id == s.id, s.id in favIds, { onPlay(s) }, { onFavourite(s) })
                }
            }
        }
    }
}

// ---- Settings ------------------------------------------------------------------------------

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val theme by vm.library.theme.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Dimens.xl),
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        ScreenHeader("Settings")

        SectionTitle("Appearance", 1)
        Row(
            Modifier.padding(horizontal = Dimens.l),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            listOf(
                Library.THEME_SYSTEM to "Match phone",
                Library.THEME_LIGHT to "Light",
                Library.THEME_DARK to "Dark",
            ).forEachIndexed { i, (value, label) ->
                FilterChip(
                    selected = theme == value,
                    onClick = { vm.library.setTheme(value) },
                    label = { Text(label) },
                    colors = rainbowChipColors(i + 3),
                )
            }
        }

        SectionTitle("About", 4)
        Text(
            "Sunny Radio has no ads, no tracking and no account. Favourites and history stay on this phone.\n\n" +
                "Stations come from Radio Browser (radio-browser.info), a free directory kept up by volunteers. " +
                "Each stream belongs to its broadcaster. If a station stops working, pull down on the Stations tab to refresh.\n\n" +
                "Prayer times are MUIS's official Singapore timetable, published as open data on data.gov.sg.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.l),
        )
    }
}

@Composable
fun SectionTitle(text: String, colorIndex: Int) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = Rainbow.strong(colorIndex),
        modifier = Modifier.padding(start = Dimens.l, end = Dimens.l, top = Dimens.l),
    )
}

// ---- Full player with sleep timer ----------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayer(
    ui: PlayerUi,
    favourite: Boolean,
    onToggle: () -> Unit,
    onFavourite: () -> Unit,
    onSleep: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sleepUntil by remember { mutableLongStateOf(PlaybackService.sleepUntil(context)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            sleepUntil = PlaybackService.sleepUntil(context)
            now = System.currentTimeMillis()
        }
    }
    val timerRunning = sleepUntil > now

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.xl)
                .padding(bottom = Dimens.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.l),
        ) {
            StationLogo(ui.station, Dimens.logoLarge)
            Text(
                ui.station?.name ?: ui.title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                statusLine(ui),
                style = MaterialTheme.typography.bodyLarge,
                color = if (ui.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.xl)) {
                FavouriteButton(favourite, onFavourite, enabled = ui.station != null)
                PlayPauseButton(ui, onToggle, large = true)
                IconButton(onClick = { ui.station?.let { shareStation(context, it) } }, enabled = ui.station != null) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share station")
                }
            }

            RainbowBar()

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = Rainbow.strong(5))
                Spacer(Modifier.width(Dimens.s))
                Text("Sleep timer", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (timerRunning) {
                    val left = (sleepUntil - now) / 1000
                    Text(
                        String.format(Locale.US, "Off in %d:%02d", left / 60, left % 60),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                listOf(0, 15, 30, 45, 60, 90).forEachIndexed { i, minutes ->
                    FilterChip(
                        selected = minutes == 0 && !timerRunning,
                        onClick = {
                            onSleep(minutes)
                            sleepUntil = if (minutes == 0) 0L else System.currentTimeMillis() + minutes * 60_000L
                            now = System.currentTimeMillis()
                        },
                        label = { Text(if (minutes == 0) "Off" else "$minutes min") },
                        colors = rainbowChipColors(i),
                    )
                }
            }
        }
    }
}
