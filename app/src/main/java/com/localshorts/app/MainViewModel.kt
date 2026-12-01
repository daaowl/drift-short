package com.localshorts.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localshorts.app.data.EndBehavior
import com.localshorts.app.data.Folder
import com.localshorts.app.data.InfoStyle
import com.localshorts.app.data.OpenStyle
import com.localshorts.app.data.TileShape
import com.localshorts.app.data.LookStyle
import com.localshorts.app.data.Backdrop
import com.localshorts.app.data.Settings
import com.localshorts.app.data.SortOrder
import com.localshorts.app.data.ThumbMode
import com.localshorts.app.data.TransitionSpeed
import com.localshorts.app.data.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val hollow = app as HollowApp
    val thumbs = hollow.thumbs
    val thumbStore = hollow.thumbStore

    val settings: StateFlow<Settings> =
        hollow.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val favourites: StateFlow<Set<String>> =
        hollow.userData.favourites.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val watchCounts: StateFlow<Map<String, Int>> =
        hollow.userData.watchCounts.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val scanning: StateFlow<Boolean> = hollow.library.scanning
    val unavailable: StateFlow<Set<String>> = hollow.library.unavailable
    val thumbVersion: StateFlow<Int> = hollow.thumbStore.version
    /** Every video in every folder, for folder counts and covers. */
    val library: StateFlow<List<VideoItem>> = hollow.library.videos

    val collections: StateFlow<List<com.localshorts.app.data.VideoCollection>> =
        hollow.userData.collections.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val query = MutableStateFlow("")

    /** The gallery list for the current folder, filter, sort and search. Never rescans. */
    val gallery: StateFlow<List<VideoItem>> = combine(
        combine(hollow.library.videos, collections) { v, c -> v to c },
        settings, favourites, watchCounts, query,
    ) { (videos, cols), s, favs, watch, q ->
        val needle = q.trim().lowercase(Locale.ROOT)
        var list = when {
            needle.isNotEmpty() -> videos.filter { it.name.lowercase(Locale.ROOT).contains(needle) }
            s.activeFolder.isEmpty() -> videos
            s.activeFolder.startsWith(com.localshorts.app.data.COLLECTION_PREFIX) -> {
                val members = cols.firstOrNull { com.localshorts.app.data.COLLECTION_PREFIX + it.id == s.activeFolder }?.ids.orEmpty()
                videos.filter { it.id in members }
            }
            else -> videos.filter { it.folder == s.activeFolder }
        }
        if (s.favouritesOnly) list = list.filter { it.id in favs }
        when (s.sort) {
            SortOrder.NEWEST -> list.sortedByDescending { it.modified }
            SortOrder.OLDEST -> list.sortedBy { it.modified }
            SortOrder.NAME -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            SortOrder.MOST_WATCHED -> list.sortedWith(
                compareByDescending<VideoItem> { watch[it.id] ?: 0 }.thenByDescending { it.modified },
            )
            SortOrder.CUSTOM -> {
                val base = if (s.customOldest) list.sortedBy { it.modified } else list.sortedByDescending { it.modified }
                // Start at the chosen video; if it isn't in this view, start where its date would fall
                val start = videos.firstOrNull { it.id == s.customStart }
                var i = base.indexOfFirst { it.id == s.customStart }
                if (i < 0 && start != null) {
                    i = base.indexOfFirst { if (s.customOldest) it.modified >= start.modified else it.modified <= start.modified }
                }
                if (i <= 0) base else base.drop(i) + base.take(i)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            settings.filter { it.loaded }.map { it.folders }.distinctUntilChanged().collect {
                hollow.library.refresh(it)
            }
        }
        // Auto tile shape: learn each video's shape from its metadata, a batch at a time
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            combine(settings.map { it.tileShape == TileShape.AUTO }.distinctUntilChanged(), hollow.library.videos) { on, v -> if (on) v else emptyList() }
                .collectLatest { videos ->
                    val batch = HashMap<String, Float>()
                    for (v in videos) {
                        if (thumbStore.hasRatio(v.id)) continue
                        thumbs.probeRatio(v)?.let { batch[v.id] = it }
                        if (batch.size >= 12) {
                            thumbStore.setRatios(batch.toMap())
                            batch.clear()
                        }
                    }
                    thumbStore.setRatios(batch)
                }
        }
        // Keep the real launcher icon in line with the saved choice (covers restores and reinstalls)
        viewModelScope.launch {
            settings.filter { it.loaded }.map { it.icon }.distinctUntilChanged().collect {
                runCatching { AppIcons.apply(getApplication(), it) }
            }
        }
    }

    val ratios: StateFlow<Map<String, Float>> = hollow.thumbStore.ratios

    fun refresh() = viewModelScope.launch { hollow.library.refresh(settings.value.folders) }

    fun addFolder(uri: Uri) = viewModelScope.launch {
        hollow.library.takePermission(uri)
        hollow.settings.addFolder(Folder(uri.toString(), hollow.library.folderName(uri)))
    }

    fun removeFolder(uri: String) = viewModelScope.launch {
        hollow.library.releasePermission(uri)
        hollow.settings.removeFolder(uri)
    }

    fun setActiveFolder(uri: String) = viewModelScope.launch { hollow.settings.setActiveFolder(uri) }
    fun setView(favouritesOnly: Boolean, sort: SortOrder) =
        viewModelScope.launch { hollow.settings.setView(favouritesOnly, sort) }
    fun setColumns(n: Int) = viewModelScope.launch { hollow.settings.setColumns(n) }
    fun setEnd(e: EndBehavior) = viewModelScope.launch { hollow.settings.setEnd(e) }
    fun setSpeed(s: Float) = viewModelScope.launch { hollow.settings.setSpeed(s) }
    fun setTransition(t: TransitionSpeed) = viewModelScope.launch { hollow.settings.setTransition(t) }
    fun setAccent(c: Long) = viewModelScope.launch { hollow.settings.setAccent(c) }
    fun setBrightnessGesture(on: Boolean) = viewModelScope.launch { hollow.settings.setBrightnessGesture(on) }
    fun setVolumeGesture(on: Boolean) = viewModelScope.launch { hollow.settings.setVolumeGesture(on) }
    fun setIcon(id: String) = viewModelScope.launch { hollow.settings.setIcon(id) }
    fun setLock(on: Boolean) = viewModelScope.launch { hollow.settings.setLock(on) }
    fun setInfoStyle(st: InfoStyle) = viewModelScope.launch { hollow.settings.setInfoStyle(st) }
    fun setPlayerInfo(on: Boolean) = viewModelScope.launch { hollow.settings.setPlayerInfo(on) }
    fun setOpenStyle(st: OpenStyle) = viewModelScope.launch { hollow.settings.setOpenStyle(st) }
    fun setTileShape(t: TileShape) = viewModelScope.launch { hollow.settings.setTileShape(t) }
    fun setPreviews(on: Boolean) = viewModelScope.launch { hollow.settings.setPreviews(on) }
    fun setLook(l: LookStyle) = viewModelScope.launch { hollow.settings.setLook(l) }
    fun setBackdrop(b: Backdrop) = viewModelScope.launch { hollow.settings.setBackdrop(b) }
    fun setTileGaps(on: Boolean) = viewModelScope.launch { hollow.settings.setTileGaps(on) }
    fun setJumpToTop(on: Boolean) = viewModelScope.launch { hollow.settings.setJumpToTop(on) }
    fun setGestures(g: com.localshorts.app.data.Gestures) = viewModelScope.launch { hollow.settings.setGestures(g) }
    fun setCustomStart(id: String, oldest: Boolean = settings.value.customOldest) =
        viewModelScope.launch { hollow.settings.setCustomStart(id, oldest) }
    fun createCollection(name: String, firstVideo: String? = null) =
        viewModelScope.launch { hollow.userData.createCollection(name, firstVideo) }
    fun renameCollection(id: String, name: String) = viewModelScope.launch { hollow.userData.renameCollection(id, name) }
    fun deleteCollection(id: String) = viewModelScope.launch {
        if (settings.value.activeFolder == com.localshorts.app.data.COLLECTION_PREFIX + id) hollow.settings.setActiveFolder("")
        hollow.userData.deleteCollection(id)
    }
    fun toggleInCollection(id: String, video: String) = viewModelScope.launch { hollow.userData.toggleInCollection(id, video) }
    fun toggleFavourite(id: String) = viewModelScope.launch { hollow.userData.toggleFavourite(id) }
    fun addWatch(id: String) = viewModelScope.launch { hollow.userData.addWatch(id) }

    fun setThumbOverride(id: String, ms: Long) = thumbStore.setOverride(id, ms)
    fun resetThumbOverride(id: String) = thumbStore.clearOverride(id)
    fun applyGlobalThumb(mode: ThumbMode, seconds: Int, keep: Boolean) {
        thumbStore.applyGlobal(mode, seconds, keep)
        thumbs.clearCovers()
    }
}
