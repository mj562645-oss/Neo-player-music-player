package com.neoplayer.app.ui.navigation

import kotlinx.serialization.Serializable

sealed interface NeoRoute {
    @Serializable data object HomeRoute : NeoRoute
    @Serializable data object LibraryOverviewRoute : NeoRoute
    @Serializable data object AlbumsRoute : NeoRoute
    @Serializable data object SongsRoute : NeoRoute
    @Serializable data object PlaylistsRoute : NeoRoute
    @Serializable data object ArtistsRoute : NeoRoute
    @Serializable data object FavouritesRoute : NeoRoute
    @Serializable data object RecentRoute : NeoRoute
    @Serializable data class AlbumDetailRoute(val albumTitle: String, val artistName: String) : NeoRoute
    @Serializable data class ArtistDetailRoute(val artistName: String) : NeoRoute
    @Serializable data class PlaylistDetailRoute(val playlistId: Long) : NeoRoute
    @Serializable data class SongCollectionRoute(val title: String, val snapshotId: String = "") : NeoRoute
    @Serializable data object DiscoverRoute : NeoRoute
    @Serializable data object SearchRoute : NeoRoute
    @Serializable data object ProfileRoute : NeoRoute
    @Serializable data object SettingsRoute : NeoRoute
    @Serializable data object PersonalizationRoute : NeoRoute
    @Serializable data object StatsRoute : NeoRoute
    @Serializable data object DownloadsRoute : NeoRoute
}
