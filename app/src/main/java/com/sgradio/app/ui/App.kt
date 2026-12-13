package com.sgradio.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sgradio.app.MainViewModel
import com.sgradio.app.data.Station
import com.sgradio.app.playback.PlayerConnection

enum class Tab(val label: String, val icon: ImageVector) {
    Stations("Radio", Icons.Rounded.Radio),
    Favourites("Favourites", Icons.Rounded.Favorite),
    Prayer("Prayer", Icons.Rounded.Schedule),
    Recent("Recent", Icons.Rounded.History),
    More("Settings", Icons.Rounded.Settings),
}

@Composable
fun App(vm: MainViewModel, player: PlayerConnection) {
    var tab by rememberSaveable { mutableStateOf(Tab.Stations) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    val ui by player.state
    val favourites by vm.library.favourites.collectAsStateWithLifecycle()
    val recents by vm.library.recents.collectAsStateWithLifecycle()
    val favIds = remember(favourites) { favourites.map { it.id }.toSet() }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(ui.error) {
        if (ui.error) snackbar.showSnackbar("That station isn't answering right now. Try another, or try again later.")
    }

    val play: (Station) -> Unit = { s ->
        player.play(s)
        vm.onPlayed(s)
    }
    val toggleFavourite: (Station) -> Unit = { vm.library.toggleFavourite(it) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column {
                if (ui.hasMedia) MiniPlayer(ui, onToggle = player::toggle, onOpen = { playerOpen = true })
                NavigationBar {
                    Tab.entries.forEachIndexed { i, t ->
                        // Each tab lights up in its own rainbow colour.
                        val colour = i * 3 / 2
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Rainbow.strong(colour),
                                selectedTextColor = Rainbow.strong(colour),
                                indicatorColor = Rainbow.soft(colour),
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            when (tab) {
                Tab.Stations -> StationsScreen(vm, ui, favIds, play, toggleFavourite)
                Tab.Favourites -> FavouritesScreen(favourites, ui, play, toggleFavourite)
                Tab.Prayer -> PrayerScreen(vm)
                Tab.Recent -> RecentScreen(recents, favIds, ui, play, toggleFavourite, vm.library::clearRecents)
                Tab.More -> SettingsScreen(vm)
            }
        }
    }

    if (playerOpen && ui.hasMedia) {
        FullPlayer(
            ui = ui,
            favourite = ui.station?.id?.let { it in favIds } == true,
            onToggle = player::toggle,
            onFavourite = { ui.station?.let(toggleFavourite) },
            onSleep = player::setSleepTimer,
            onDismiss = { playerOpen = false },
        )
    }
}
