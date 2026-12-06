package ru.rinat.launcher

object Icons {
    val keys: List<String> = listOf(
        "search", "home", "tv", "catalog", "sport", "kids", "music",
        "apps", "movie", "game", "star", "folder", "settings", "play"
    )

    fun res(key: String): Int = when (key) {
        "search" -> R.drawable.ic_search
        "home" -> R.drawable.ic_home
        "tv" -> R.drawable.ic_tv
        "catalog" -> R.drawable.ic_catalog
        "sport" -> R.drawable.ic_sport
        "kids" -> R.drawable.ic_kids
        "music" -> R.drawable.ic_music
        "apps" -> R.drawable.ic_apps
        "movie" -> R.drawable.ic_movie
        "game" -> R.drawable.ic_game
        "folder" -> R.drawable.ic_folder
        "settings" -> R.drawable.ic_settings
        "play" -> R.drawable.ic_play
        else -> R.drawable.ic_star
    }
}
