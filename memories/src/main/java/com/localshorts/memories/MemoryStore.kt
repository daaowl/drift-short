package com.localshorts.memories

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.LocalDate
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class Kind(val label: String) {
    DATE("Date"),
    FIRST("First time"),
    TRIP("Trip"),
    GIFT("Gift"),
    MILESTONE("Big moment"),
    EVERYDAY("Just us"),
}

data class Memory(
    val id: String = UUID.randomUUID().toString(),
    val date: LocalDate,
    val title: String = "",
    val note: String = "",
    val place: String = "",
    val kind: Kind = Kind.DATE,
    /** File names inside the store's photo folder, in display order. */
    val photos: List<String> = emptyList(),
    val loved: Boolean = false,
    val updated: Long = 0,
) {
    val heading: String get() = title.ifBlank { kind.label }
    val isEmpty: Boolean get() = title.isBlank() && note.isBlank() && photos.isEmpty()
}

data class Profile(val name: String = "", val since: LocalDate? = null)

/** Memories are always kept newest first. */
data class Library(val memories: List<Memory> = emptyList(), val profile: Profile = Profile()) {
    fun put(m: Memory) = copy(memories = (memories.filter { it.id != m.id } + m).sortedWith(NewestFirst))
    fun remove(id: String) = copy(memories = memories.filter { it.id != id })

    private companion object {
        val NewestFirst = compareByDescending<Memory> { it.date }.thenByDescending { it.updated }
    }
}

/** A memory being written. Kept on disk too, so Android closing the app mid-sentence loses nothing. */
data class Draft(val memory: Memory, val isNew: Boolean, val dateTouched: Boolean = !isNew)

/**
 * The diary on disk: one JSON file plus a folder of untouched original photos.
 * Plain files only, so it runs in ordinary unit tests. Calls block; use a background thread.
 */
class MemoryStore(private val dir: File) {
    val photoDir = File(dir, "photos").apply { mkdirs() }
    private val dataFile = File(dir, DATA)
    private val draftFile = File(dir, "draft.json")

    /** True if the last [load] found an unreadable file, which was set aside rather than overwritten. */
    var wasDamaged = false
        private set

    fun load(): Library {
        if (!dataFile.exists()) return Library()
        val text = dataFile.readText()
        return try {
            decode(text)
        } catch (e: Exception) {
            wasDamaged = true
            Files.move(dataFile.toPath(), File(dir, "damaged-${System.currentTimeMillis()}.json").toPath())
            Library()
        }
    }

    fun save(library: Library) = writeAtomically(dataFile, encode(library))

    fun loadDraft(): Draft? = runCatching {
        val o = JSONObject(draftFile.readText())
        Draft(memoryFrom(o.getJSONObject("memory")), o.getBoolean("isNew"), o.getBoolean("dateTouched"))
    }.getOrNull()

    fun saveDraft(draft: Draft?) {
        if (draft == null) {
            draftFile.delete()
        } else {
            val o = JSONObject().put("memory", toJson(draft.memory)).put("isNew", draft.isNew).put("dateTouched", draft.dateTouched)
            writeAtomically(draftFile, o.toString())
        }
    }

    /** Copies a photo in and returns its stored name. A copy that fails halfway leaves nothing behind. */
    fun addPhoto(input: InputStream, extension: String): String {
        val ext = extension.lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,5}")) } ?: "jpg"
        val file = File(photoDir, "${UUID.randomUUID()}.$ext")
        try {
            file.outputStream().use { input.copyTo(it) }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        return file.name
    }

    /** Deletes photos no memory uses. Skipped when a damaged diary was set aside, since it may still need them. */
    fun sweep(library: Library, draft: Draft?) {
        if (dir.listFiles().orEmpty().any { it.name.startsWith("damaged-") }) return
        val used = library.memories.flatMapTo(HashSet()) { it.photos } + draft?.memory?.photos.orEmpty()
        photoDir.listFiles().orEmpty().filter { it.name !in used }.forEach { it.delete() }
    }

    fun export(library: Library, out: OutputStream) {
        ZipOutputStream(out.buffered()).use { zip ->
            // Photos are already compressed; squeezing them again only costs time
            zip.setLevel(1)
            zip.putNextEntry(ZipEntry(DATA))
            zip.write(encode(library).toByteArray())
            zip.closeEntry()
            library.memories.flatMap { it.photos }.distinct().map { File(photoDir, it) }.filter { it.exists() }.forEach { f ->
                zip.putNextEntry(ZipEntry("photos/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Merges a backup into [current] and saves the result. Nothing already here is lost: when both sides
     * have a memory, the one edited last wins. A bad file changes nothing.
     */
    fun import(input: InputStream, current: Library): Library {
        val temp = File(dir, "import").apply { deleteRecursively(); mkdirs() }
        try {
            var data: String? = null
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val photo = PhotoEntry.matchEntire(entry.name)?.groupValues?.get(1)
                    when {
                        entry.name == DATA -> data = zip.readBytes().decodeToString()
                        photo != null -> File(temp, photo).outputStream().use { zip.copyTo(it) }
                    }
                }
            }
            val incoming = try {
                decode(data ?: throw IOException("Not a Memories backup"))
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                throw IOException("Backup can't be read", e)
            }
            temp.listFiles().orEmpty().forEach { Files.move(it.toPath(), File(photoDir, it.name).toPath(), REPLACE_EXISTING) }

            var merged = current
            incoming.memories.forEach { m ->
                val mine = current.memories.find { it.id == m.id }
                if (mine == null || m.updated > mine.updated) {
                    merged = merged.put(m.copy(photos = m.photos.filter { File(photoDir, it).exists() }))
                }
            }
            merged = merged.copy(
                profile = Profile(
                    name = current.profile.name.ifBlank { incoming.profile.name },
                    since = current.profile.since ?: incoming.profile.since,
                ),
            )
            save(merged)
            return merged
        } finally {
            temp.deleteRecursively()
        }
    }

    private fun writeAtomically(target: File, text: String) {
        val temp = File(dir, "${target.name}.tmp")
        FileOutputStream(temp).use {
            it.write(text.toByteArray())
            it.fd.sync()
        }
        Files.move(temp.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    private companion object {
        const val DATA = "memories.json"
        /** Only flat, plain names: a crafted zip can't write outside the photo folder. */
        val PhotoEntry = Regex("photos/([A-Za-z0-9-]+\\.[a-z0-9]{1,5})")

        fun encode(library: Library): String = JSONObject()
            .put("version", 1)
            .put("name", library.profile.name)
            .put("since", library.profile.since?.toString() ?: "")
            .put("memories", JSONArray(library.memories.map(::toJson)))
            .toString()

        fun decode(text: String): Library {
            val o = JSONObject(text)
            val list = o.getJSONArray("memories")
            val profile = Profile(o.optString("name"), o.optString("since").ifBlank { null }?.let(LocalDate::parse))
            return (0 until list.length()).fold(Library(profile = profile)) { lib, i -> lib.put(memoryFrom(list.getJSONObject(i))) }
        }

        fun toJson(m: Memory): JSONObject = JSONObject()
            .put("id", m.id)
            .put("date", m.date.toString())
            .put("title", m.title)
            .put("note", m.note)
            .put("place", m.place)
            .put("kind", m.kind.name)
            .put("photos", JSONArray(m.photos))
            .put("loved", m.loved)
            .put("updated", m.updated)

        fun memoryFrom(o: JSONObject): Memory {
            val photos = o.getJSONArray("photos")
            return Memory(
                id = o.getString("id"),
                date = LocalDate.parse(o.getString("date")),
                title = o.optString("title"),
                note = o.optString("note"),
                place = o.optString("place"),
                kind = Kind.entries.find { it.name == o.optString("kind") } ?: Kind.EVERYDAY,
                photos = (0 until photos.length()).map(photos::getString),
                loved = o.optBoolean("loved"),
                updated = o.optLong("updated"),
            )
        }
    }
}
