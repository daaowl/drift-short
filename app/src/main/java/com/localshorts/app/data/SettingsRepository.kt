package com.localshorts.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private val kCols = intPreferencesKey("columns")
    private val kEnd = stringPreferencesKey("end")
    private val kSpeed = floatPreferencesKey("speed")
    private val kTransition = stringPreferencesKey("transition")
    private val kAccent = longPreferencesKey("accent")
    private val kFavOnly = booleanPreferencesKey("favourites_only")
    private val kSort = stringPreferencesKey("sort")
    private val kFolders = stringPreferencesKey("folders")
    private val kActive = stringPreferencesKey("active_folder")
    private val kBright = booleanPreferencesKey("gesture_brightness")
    private val kVol = booleanPreferencesKey("gesture_volume")
    private val kIcon = stringPreferencesKey("icon")
    private val kLock = booleanPreferencesKey("lock")
    private val kInfoStyle = stringPreferencesKey("info_style")
    private val kPlayerInfo = booleanPreferencesKey("player_info")
    private val kOpenStyle = stringPreferencesKey("open_style")
    private val kTileShape = stringPreferencesKey("tile_shape")
    private val kPreviews = booleanPreferencesKey("previews")
    private val kLook = stringPreferencesKey("look")
    private val kBackdrop = stringPreferencesKey("backdrop")
    private val kGaps = booleanPreferencesKey("tile_gaps")
    private val kJump = booleanPreferencesKey("jump_to_top")
    private val kgPauseMid = booleanPreferencesKey("g_pause_mid")
    private val kgPauseBand = floatPreferencesKey("g_pause_band")
    private val kgSkip = booleanPreferencesKey("g_skip")
    private val kgFav = booleanPreferencesKey("g_fav")
    private val kgSide = floatPreferencesKey("g_side")
    private val kgBack = intPreferencesKey("g_back")
    private val kgFwd = intPreferencesKey("g_fwd")
    private val kgSeek = booleanPreferencesKey("g_seek")
    private val kgVideos = booleanPreferencesKey("g_videos")
    private val kCustomStart = stringPreferencesKey("custom_start")
    private val kCustomOldest = booleanPreferencesKey("custom_oldest")
    private val kgSeekZone = floatPreferencesKey("g_seek_zone")
    private val kgSeekRange = intPreferencesKey("g_seek_range")
    private val kPip = booleanPreferencesKey("pip")

    val flow: Flow<Settings> = context.settingsStore.data.map { p -> read(p) }

    private inline fun <reified T : Enum<T>> enumOf(s: String?, default: T): T =
        s?.let { v -> enumValues<T>().firstOrNull { it.name == v } } ?: default

    private fun read(p: Preferences) = Settings(
        columns = (p[kCols] ?: 2).coerceIn(1, 4),
        end = enumOf(p[kEnd], EndBehavior.LOOP),
        speed = (p[kSpeed] ?: 1f).coerceIn(0.25f, 2.25f),
        transition = enumOf(p[kTransition], TransitionSpeed.NORMAL),
        accent = p[kAccent] ?: ACCENTS.first().second,
        favouritesOnly = p[kFavOnly] ?: false,
        sort = enumOf(p[kSort], SortOrder.NEWEST),
        folders = decodeFolders(p[kFolders]),
        activeFolder = p[kActive] ?: "",
        brightnessGesture = p[kBright] ?: true,
        volumeGesture = p[kVol] ?: true,
        icon = p[kIcon] ?: APP_ICONS.first().id,
        lock = p[kLock] ?: false,
        infoStyle = enumOf(p[kInfoStyle], InfoStyle.ISLAND),
        playerInfo = p[kPlayerInfo] ?: true,
        openStyle = enumOf(p[kOpenStyle], OpenStyle.HOLLOW),
        tileShape = enumOf(p[kTileShape], TileShape.AUTO),
        // Goat's idea used to be its own opening style; anyone who had it keeps previews on
        previews = p[kPreviews] ?: (p[kOpenStyle] == "GOAT"),
        look = enumOf(p[kLook], LookStyle.CLASSIC),
        backdrop = enumOf(p[kBackdrop], Backdrop.RAVE),
        tileGaps = p[kGaps] ?: false,
        jumpToTop = p[kJump] ?: false,
        customStart = p[kCustomStart] ?: "",
        customOldest = p[kCustomOldest] ?: false,
        pip = p[kPip] ?: true,
        gestures = Gestures(
            pauseMiddleOnly = p[kgPauseMid] ?: true,
            pauseBand = (p[kgPauseBand] ?: 0.5f).coerceIn(0.2f, 0.9f),
            doubleTapSkip = p[kgSkip] ?: true,
            doubleTapFavourite = p[kgFav] ?: true,
            sideZone = (p[kgSide] ?: 0.3f).coerceIn(0.15f, 0.45f),
            skipBackS = p[kgBack] ?: 5,
            skipForwardS = p[kgFwd] ?: 5,
            swipeSeek = p[kgSeek] ?: true,
            swipeVideos = p[kgVideos] ?: true,
            seekZone = (p[kgSeekZone] ?: 0.5f).coerceIn(0.2f, 0.8f),
            seekRangeS = p[kgSeekRange] ?: 60,
        ),
        loaded = true,
    )

    suspend fun setColumns(n: Int) = context.settingsStore.edit { it[kCols] = n.coerceIn(1, 4) }
    suspend fun setEnd(e: EndBehavior) = context.settingsStore.edit { it[kEnd] = e.name }
    suspend fun setSpeed(s: Float) = context.settingsStore.edit { it[kSpeed] = s }
    suspend fun setTransition(t: TransitionSpeed) = context.settingsStore.edit { it[kTransition] = t.name }
    suspend fun setAccent(c: Long) = context.settingsStore.edit { it[kAccent] = c }
    suspend fun setView(favouritesOnly: Boolean, sort: SortOrder) = context.settingsStore.edit {
        it[kFavOnly] = favouritesOnly
        it[kSort] = sort.name
    }
    suspend fun setActiveFolder(uri: String) = context.settingsStore.edit { it[kActive] = uri }
    suspend fun setBrightnessGesture(on: Boolean) = context.settingsStore.edit { it[kBright] = on }
    suspend fun setVolumeGesture(on: Boolean) = context.settingsStore.edit { it[kVol] = on }
    suspend fun setIcon(id: String) = context.settingsStore.edit { it[kIcon] = id }
    suspend fun setLock(on: Boolean) = context.settingsStore.edit { it[kLock] = on }
    suspend fun setInfoStyle(st: InfoStyle) = context.settingsStore.edit { it[kInfoStyle] = st.name }
    suspend fun setPlayerInfo(on: Boolean) = context.settingsStore.edit { it[kPlayerInfo] = on }
    suspend fun setOpenStyle(st: OpenStyle) = context.settingsStore.edit { it[kOpenStyle] = st.name }
    suspend fun setTileShape(t: TileShape) = context.settingsStore.edit { it[kTileShape] = t.name }
    suspend fun setPreviews(on: Boolean) = context.settingsStore.edit { it[kPreviews] = on }
    suspend fun setLook(l: LookStyle) = context.settingsStore.edit { it[kLook] = l.name }
    suspend fun setBackdrop(b: Backdrop) = context.settingsStore.edit { it[kBackdrop] = b.name }
    suspend fun setTileGaps(on: Boolean) = context.settingsStore.edit { it[kGaps] = on }
    suspend fun setJumpToTop(on: Boolean) = context.settingsStore.edit { it[kJump] = on }
    suspend fun setPip(on: Boolean) = context.settingsStore.edit { it[kPip] = on }
    suspend fun setCustomStart(id: String, oldest: Boolean) = context.settingsStore.edit {
        it[kCustomStart] = id
        it[kCustomOldest] = oldest
        it[kSort] = SortOrder.CUSTOM.name
    }
    suspend fun setGestures(g: Gestures) = context.settingsStore.edit {
        it[kgPauseMid] = g.pauseMiddleOnly
        it[kgPauseBand] = g.pauseBand
        it[kgSkip] = g.doubleTapSkip
        it[kgFav] = g.doubleTapFavourite
        it[kgSide] = g.sideZone
        it[kgBack] = g.skipBackS
        it[kgFwd] = g.skipForwardS
        it[kgSeek] = g.swipeSeek
        it[kgVideos] = g.swipeVideos
        it[kgSeekZone] = g.seekZone
        it[kgSeekRange] = g.seekRangeS
    }

    suspend fun addFolder(f: Folder) = context.settingsStore.edit { p ->
        val list = decodeFolders(p[kFolders]).filterNot { it.uri == f.uri } + f
        p[kFolders] = encodeFolders(list)
        p[kActive] = f.uri
    }

    suspend fun removeFolder(uri: String) = context.settingsStore.edit { p ->
        p[kFolders] = encodeFolders(decodeFolders(p[kFolders]).filterNot { it.uri == uri })
        if (p[kActive] == uri) p[kActive] = ""
    }

    private fun encodeFolders(list: List<Folder>) = list.joinToString("\n") { it.uri + "\t" + it.name }

    private fun decodeFolders(s: String?): List<Folder> =
        s.orEmpty().split("\n").mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size == 2 && parts[0].isNotBlank()) Folder(parts[0], parts[1]) else null
        }
}
