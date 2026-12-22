package com.localshorts.memories

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate

class MemoriesViewModel(private val app: Application) : AndroidViewModel(app) {
    private val store = MemoryStore(app.filesDir)
    private val prefs = app.getSharedPreferences("lock", Context.MODE_PRIVATE)
    /** One change to the diary at a time. */
    private val writing = Mutex()

    val photoDir: File get() = store.photoDir

    /** Null until the diary has been read from disk. */
    var library by mutableStateOf<Library?>(null)
        private set
    var today: LocalDate by mutableStateOf(LocalDate.now())
        private set

    // Where the user is
    var draft by mutableStateOf<Draft?>(null)
        private set
    var openId by mutableStateOf<String?>(null)
    var inSettings by mutableStateOf(false)
    var filter by mutableStateOf(Filter())

    /** Photos still being copied into the open draft. */
    var copying by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    private var saving = false

    var lockEnabled by mutableStateOf(prefs.getBoolean("enabled", false))
        private set
    var locked by mutableStateOf(lockEnabled)
        private set
    private var leftAt = 0L

    init {
        viewModelScope.launch {
            try {
                val (loaded, unfinished) = withContext(Dispatchers.IO) {
                    val lib = store.load()
                    val d = store.loadDraft()
                    store.sweep(lib, d)
                    lib to d
                }
                draft = unfinished
                library = loaded
                if (store.wasDamaged) toast("Your diary file was damaged and set aside. Restore a backup from Settings.")
            } catch (e: IOException) {
                toast("Couldn't open your memories. Close the app and try again.")
            }
        }
    }

    // ------------------------------------------------------------ writing

    fun startNew() {
        draft = Draft(Memory(date = today), isNew = true)
    }

    fun edit(memory: Memory) {
        draft = Draft(memory, isNew = false)
    }

    fun update(change: (Memory) -> Memory) {
        draft = draft?.let { it.copy(memory = change(it.memory)) }
    }

    fun setDate(date: LocalDate) {
        draft = draft?.let { it.copy(memory = it.memory.copy(date = date), dateTouched = true) }
    }

    fun discardDraft() {
        draft = null
        viewModelScope.launch {
            writing.withLock {
                val lib = library ?: return@withLock
                withContext(Dispatchers.IO) {
                    store.saveDraft(null)
                    store.sweep(lib, null)
                }
            }
        }
    }

    fun saveDraft() {
        val d = draft ?: return
        if (saving || copying > 0 || d.memory.isEmpty) return
        saving = true
        val m = d.memory.copy(
            title = d.memory.title.trim(), note = d.memory.note.trim(), place = d.memory.place.trim(),
            updated = System.currentTimeMillis(),
        )
        viewModelScope.launch {
            if (commit { it.put(m) }) {
                draft = null
                withContext(Dispatchers.IO) { store.saveDraft(null) }
            }
            saving = false
        }
    }

    fun toggleLoved(memory: Memory) {
        viewModelScope.launch {
            commit { lib ->
                val now = lib.memories.find { it.id == memory.id } ?: return@commit lib
                lib.put(now.copy(loved = !now.loved, updated = System.currentTimeMillis()))
            }
        }
    }

    fun delete(memory: Memory) {
        viewModelScope.launch {
            if (commit { it.remove(memory.id) }) openId = null
        }
    }

    fun setProfile(change: (Profile) -> Profile) {
        viewModelScope.launch { commit { it.copy(profile = change(it.profile)) } }
    }

    fun addPhotos(uris: List<Uri>) {
        val target = draft?.memory?.id ?: return
        copying += uris.size
        viewModelScope.launch {
            var failed = 0
            for (uri in uris) {
                try {
                    val (name, taken) = withContext(Dispatchers.IO) { copyIn(uri) }
                    val d = draft
                    // The editor may have been closed, or another memory opened, while this was copying
                    if (d != null && d.memory.id == target) {
                        val useDate = !d.dateTouched && d.memory.photos.isEmpty() && taken != null && taken <= today
                        draft = d.copy(memory = d.memory.copy(photos = d.memory.photos + name, date = if (useDate) taken!! else d.memory.date))
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    failed++
                } finally {
                    copying--
                }
            }
            if (failed > 0) toast(if (failed == 1) "1 photo couldn't be added" else "$failed photos couldn't be added")
        }
    }

    private fun copyIn(uri: Uri): Pair<String, LocalDate?> {
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(app.contentResolver.getType(uri)) ?: "jpg"
        val input = app.contentResolver.openInputStream(uri) ?: throw IOException("No stream")
        val name = input.use { store.addPhoto(it, ext) }
        val taken = runCatching { ExifInterface(File(photoDir, name)).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) }.getOrNull()
        return name to exifDate(taken)
    }

    /** Saves to disk first and only then shows the change, so the screen never claims something that wasn't kept. */
    private suspend fun commit(change: (Library) -> Library): Boolean = withContext(NonCancellable) {
        writing.withLock {
            val current = library ?: return@withLock false
            val next = change(current)
            try {
                withContext(Dispatchers.IO) { store.save(next) }
            } catch (e: IOException) {
                toast("Couldn't save. Your phone may be out of storage.")
                return@withLock false
            }
            library = next
            val open = draft
            withContext(Dispatchers.IO) { store.sweep(next, open) }
            true
        }
    }

    // ------------------------------------------------------------ backup

    fun backUpTo(uri: Uri) = job("Backing up…", "Backup saved", "Backup failed. Nothing usable was saved.") { lib ->
        val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No stream")
        store.export(lib, out)
        lib
    }

    fun restoreFrom(uri: Uri) = job("Restoring…", "Backup restored", "That file isn't a readable Memories backup") { lib ->
        val input = app.contentResolver.openInputStream(uri) ?: throw IOException("No stream")
        store.import(input, lib)
    }

    private fun job(label: String, done: String, failed: String, work: (Library) -> Library) {
        if (busy != null) return
        busy = label
        viewModelScope.launch {
            try {
                writing.withLock {
                    val lib = library ?: throw IOException("Not loaded")
                    library = withContext(Dispatchers.IO) { work(lib) }
                }
                toast(done)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                toast(failed)
            } finally {
                busy = null
            }
        }
    }

    // ------------------------------------------------------------ lock and lifecycle

    fun setLock(on: Boolean) {
        lockEnabled = on
        prefs.edit().putBoolean("enabled", on).apply()
    }

    fun unlock() {
        locked = false
    }

    fun onLeave() {
        leftAt = SystemClock.elapsedRealtime()
        // Before the diary has loaded, an empty draft only means "not read yet"
        if (library != null) runCatching { store.saveDraft(draft) }
    }

    fun onReturn() {
        today = LocalDate.now()
        if (lockEnabled && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > LOCK_AFTER_MS) locked = true
    }

    fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()

    private companion object {
        /** Long enough to answer a text, short enough that a borrowed phone stays shut. */
        const val LOCK_AFTER_MS = 30_000L
    }
}
