package com.localshorts.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userStore by preferencesDataStore(name = "userdata")

/** Favourites and watch counts, keyed by stable video id. Never touches the video files. */
class UserDataRepository(private val context: Context) {
    private val kFavs = stringSetPreferencesKey("favourites")
    private val watchPrefix = "w_"

    val favourites: Flow<Set<String>> = context.userStore.data.map { it[kFavs] ?: emptySet() }

    val watchCounts: Flow<Map<String, Int>> = context.userStore.data.map { p ->
        p.asMap().mapNotNull { (k, v) ->
            if (k.name.startsWith(watchPrefix) && v is Int) k.name.removePrefix(watchPrefix) to v else null
        }.toMap()
    }

    suspend fun toggleFavourite(id: String) = context.userStore.edit { p ->
        val s = (p[kFavs] ?: emptySet()).toMutableSet()
        if (!s.add(id)) s.remove(id)
        p[kFavs] = s
    }

    // ------------------------------------------------------------------ collections
    // Index: one "id<TAB>name" line per collection, in display order. Members: a string set per id.
    private val kCollections = stringPreferencesKey("collections")
    private fun membersKey(id: String) = stringSetPreferencesKey("c_$id")

    val collections: Flow<List<VideoCollection>> = context.userStore.data.map { p ->
        p[kCollections].orEmpty().split("\n").mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size == 2 && parts[0].isNotBlank()) VideoCollection(parts[0], parts[1], p[membersKey(parts[0])] ?: emptySet()) else null
        }
    }

    private fun clean(name: String) = name.replace("\t", " ").replace("\n", " ").trim().take(40)

    /** Creates a collection (optionally with a first video) and returns its id. */
    suspend fun createCollection(name: String, firstVideo: String? = null): String {
        val id = java.util.UUID.randomUUID().toString().take(8)
        context.userStore.edit { p ->
            val lines = p[kCollections].orEmpty().split("\n").filter { it.isNotBlank() }
            p[kCollections] = (lines + "$id\t${clean(name)}").joinToString("\n")
            if (firstVideo != null) p[membersKey(id)] = setOf(firstVideo)
        }
        return id
    }

    suspend fun renameCollection(id: String, name: String) = context.userStore.edit { p ->
        p[kCollections] = p[kCollections].orEmpty().split("\n").filter { it.isNotBlank() }
            .joinToString("\n") { if (it.substringBefore("\t") == id) "$id\t${clean(name)}" else it }
    }

    suspend fun deleteCollection(id: String) = context.userStore.edit { p ->
        p[kCollections] = p[kCollections].orEmpty().split("\n").filter { it.isNotBlank() && it.substringBefore("\t") != id }.joinToString("\n")
        p.remove(membersKey(id))
    }

    suspend fun toggleInCollection(id: String, video: String) = context.userStore.edit { p ->
        val s = (p[membersKey(id)] ?: emptySet()).toMutableSet()
        if (!s.add(video)) s.remove(video)
        p[membersKey(id)] = s
    }

    suspend fun addWatch(id: String) = context.userStore.edit { p ->
        val k = intPreferencesKey(watchPrefix + id)
        p[k] = (p[k] ?: 0) + 1
    }
}
