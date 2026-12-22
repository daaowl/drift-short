package com.localshorts.memories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MemoryStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val day = LocalDate.of(2026, 2, 14)

    private fun store(name: String) = MemoryStore(File(tmp.root, name).apply { mkdirs() })
    private fun MemoryStore.photo(text: String) = addPhoto(text.byteInputStream(), "jpg")
    private fun MemoryStore.names() = photoDir.list()!!.toSet()

    @Test fun `everything survives a restart`() {
        val s = store("a")
        val m = Memory(date = day, title = "Coffee “first”", note = "line one\nline two ❤", place = "Lahore", kind = Kind.FIRST, photos = listOf(s.photo("x")), loved = true, updated = 5)
        val lib = Library(profile = Profile("A", day)).put(m).put(Memory(date = day.minusDays(1)))
        s.save(lib)
        assertEquals(lib, store("a").load())
    }

    @Test fun `newest first`() {
        val lib = Library().put(Memory(id = "old", date = day)).put(Memory(id = "new", date = day.plusDays(1))).put(Memory(id = "older", date = day.minusDays(1)))
        assertEquals(listOf("new", "old", "older"), lib.memories.map { it.id })
    }

    @Test fun `damaged diary is set aside and its photos are kept`() {
        val s = store("a")
        val p = s.photo("x")
        File(tmp.root, "a/memories.json").writeText("{ nope")
        assertEquals(Library(), s.load())
        assertTrue(s.wasDamaged)
        s.sweep(Library(), null)
        assertEquals(setOf(p), s.names())
        assertTrue(File(tmp.root, "a").list()!!.any { it.startsWith("damaged-") })
    }

    @Test fun `sweep keeps saved and draft photos only`() {
        val s = store("a")
        val saved = s.photo("1"); val drafted = s.photo("2"); s.photo("3")
        s.sweep(Library().put(Memory(date = day, photos = listOf(saved))), Draft(Memory(date = day, photos = listOf(drafted)), isNew = true))
        assertEquals(setOf(saved, drafted), s.names())
    }

    @Test fun `failed photo copy leaves nothing behind`() {
        val s = store("a")
        val broken = object : InputStream() {
            var n = 0
            override fun read(): Int = if (n++ < 5) 1 else throw IOException("gone")
        }
        assertThrows(IOException::class.java) { s.addPhoto(broken, "jpg") }
        assertTrue(s.names().isEmpty())
    }

    @Test fun `draft round trip`() {
        val s = store("a")
        val d = Draft(Memory(date = day, note = "half a sent"), isNew = true, dateTouched = true)
        s.saveDraft(d)
        assertEquals(d, store("a").loadDraft())
        s.saveDraft(null)
        assertNull(s.loadDraft())
    }

    @Test fun `backup restores onto an empty phone`() {
        val a = store("a")
        val p = a.photo("pixels")
        val lib = Library(profile = Profile("A", day)).put(Memory(date = day, photos = listOf(p)))
        val zip = ByteArrayOutputStream().also { a.export(lib, it) }.toByteArray()

        val b = store("b")
        assertEquals(lib, b.import(zip.inputStream(), Library()))
        assertEquals(lib, store("b").load())
        assertEquals("pixels", File(b.photoDir, p).readText())
        assertFalse(File(tmp.root, "b/import").exists())
    }

    @Test fun `restore merges, last edit wins`() {
        val a = store("a")
        val backup = Library(profile = Profile("Old"))
            .put(Memory(id = "x", date = day, title = "backup", updated = 1))
            .put(Memory(id = "y", date = day, title = "backup", updated = 9))
        val zip = ByteArrayOutputStream().also { a.export(backup, it) }.toByteArray()
        val mine = Library(profile = Profile("Mine"))
            .put(Memory(id = "x", date = day, title = "mine", updated = 2))
            .put(Memory(id = "y", date = day, title = "mine", updated = 2))
            .put(Memory(id = "z", date = day, title = "mine"))
        val out = store("b").import(zip.inputStream(), mine)
        assertEquals(mapOf("x" to "mine", "y" to "backup", "z" to "mine"), out.memories.associate { it.id to it.title })
        assertEquals("Mine", out.profile.name)
    }

    @Test fun `bad backups change nothing`() {
        val s = store("a")
        s.save(Library().put(Memory(date = day)))
        val before = s.load()
        fun zip(vararg e: Pair<String, String>) = ByteArrayOutputStream().also { o ->
            ZipOutputStream(o).use { z -> e.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()) } }
        }.toByteArray().inputStream()
        for (bad in listOf("not a zip".byteInputStream(), zip("other.txt" to "hi"), zip("memories.json" to "{}"))) {
            assertThrows(IOException::class.java) { s.import(bad, before) }
        }
        assertEquals(before, s.load())
        // Paths that try to climb out of the photo folder are ignored
        s.import(zip("memories.json" to """{"memories":[]}""", "photos/../../evil.jpg" to "x"), before)
        assertFalse(tmp.root.walk().any { it.name == "evil.jpg" })
    }
}

class DatesTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test fun anniversaries() {
        assertEquals("1 year in 365 days", anniversaryLine(d(2025, 3, 1), d(2025, 3, 1)))
        assertEquals("1 year today", anniversaryLine(d(2025, 3, 1), d(2026, 3, 1)))
        assertEquals("2 years tomorrow", anniversaryLine(d(2025, 3, 1), d(2027, 2, 28)))
        assertEquals("4 years today", anniversaryLine(d(2024, 2, 29), d(2028, 2, 29)))
        assertEquals("1 year today", anniversaryLine(d(2024, 2, 29), d(2025, 2, 28)))
    }

    @Test fun exif() {
        assertEquals(d(2026, 2, 14), exifDate("2026:02:14 19:30:00"))
        assertNull(exifDate("0000:00:00 00:00:00"))
        assertNull(exifDate(null))
    }

    @Test fun `on this day skips this year`() {
        val list = listOf(Memory(id = "a", date = d(2025, 5, 5)), Memory(id = "b", date = d(2026, 5, 5)), Memory(id = "c", date = d(2025, 5, 6)))
        assertEquals(listOf("a"), onThisDay(list, d(2026, 5, 5)).map { it.id })
    }

    @Test fun filtering() {
        val list = listOf(
            Memory(id = "a", date = d(2025, 5, 5), title = "Beach day", place = "Karachi", kind = Kind.TRIP, loved = true),
            Memory(id = "b", date = d(2025, 6, 5), title = "Beach again"),
        )
        fun ids(f: Filter) = f.apply(list).map { it.id }
        assertEquals(listOf("a", "b"), ids(Filter("  beach ")))
        assertEquals(listOf("a"), ids(Filter("karachi beach")))
        assertEquals(listOf("b"), ids(Filter("june")))
        assertEquals(listOf("a"), ids(Filter(lovedOnly = true)))
        assertEquals(listOf("b"), ids(Filter(kind = Kind.DATE)))
    }
}
