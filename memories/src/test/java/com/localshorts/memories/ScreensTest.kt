package com.localshorts.memories

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import coil.Coil
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.test.FakeImageLoaderEngine
import com.localshorts.memories.ui.C
import com.localshorts.memories.ui.DetailScreen
import com.localshorts.memories.ui.EditorScreen
import com.localshorts.memories.ui.HomeScreen
import com.localshorts.memories.ui.MemoriesTheme
import com.localshorts.memories.ui.SettingsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Renders each screen off-device so the look can be checked. */
@OptIn(ExperimentalCoilApi::class, ExperimentalCoroutinesApi::class)
class ScreensTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, theme = "android:Theme.Material.NoActionBar", maxPercentDifference = 100.0)

    private val today = LocalDate.of(2026, 12, 22)
    private val dinner = Memory(
        id = "1", date = LocalDate.of(2026, 12, 19), title = "Rooftop dinner", place = "Old town", loved = true, photos = listOf("a", "b", "c", "d", "e"),
        note = "Freezing up there and we stayed three hours anyway. Stole my jacket, then my fries, then said this was the best one yet.\n\nWalked home the long way.",
    )
    private val library = Library(profile = Profile("Sam", LocalDate.of(2025, 1, 4)))
        .put(dinner)
        .put(Memory(id = "2", date = LocalDate.of(2026, 12, 8), title = "Said it first", kind = Kind.FIRST, note = "In the car, engine off, neither of us getting out."))
        .put(Memory(id = "3", date = LocalDate.of(2026, 11, 2), title = "Two days by the sea", kind = Kind.TRIP, photos = listOf("f")))
        .put(Memory(id = "4", date = LocalDate.of(2025, 12, 22), title = "Ice skating", photos = listOf("g")))

    @Before
    fun fakePhotos() {
        // The real main dispatcher stays tied to the first test's looper, so later tests would never load a photo
        Dispatchers.setMain(Dispatchers.Unconfined)
        val engine = FakeImageLoaderEngine.Builder()
            .intercept({ it is File }) { chain ->
                val hue = ((chain.request.data as File).name.first() - 'a') * 47f
                val bmp = Bitmap.createBitmap(400, 500, Bitmap.Config.ARGB_8888)
                val top = android.graphics.Color.HSVToColor(floatArrayOf((hue + 200) % 360, 0.5f, 0.75f))
                val bottom = android.graphics.Color.HSVToColor(floatArrayOf((hue + 260) % 360, 0.6f, 0.25f))
                Canvas(bmp).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 200f, 500f, top, bottom, Shader.TileMode.CLAMP) })
                coil.request.SuccessResult(BitmapDrawable(paparazzi.context.resources, bmp), chain.request, coil.decode.DataSource.MEMORY)
            }.build()
        Coil.setImageLoader(ImageLoader.Builder(paparazzi.context).components { add(engine) }.build())
    }

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun shot(content: @Composable () -> Unit) = paparazzi.snapshot {
        MemoriesTheme(File("/")) { Box(Modifier.fillMaxSize().background(C.Night)) { content() } }
    }

    @Composable
    private fun Home(lib: Library, filter: Filter = Filter(), photos: Boolean = false) =
        HomeScreen(lib, today, filter, {}, photos, {}, rememberLazyListState(), rememberLazyGridState(), {}, {}, {})

    @Test fun timeline() = shot { Home(library) }
    @Test fun empty() = shot { Home(Library()) }
    @Test fun photos() = shot { Home(library, photos = true) }
    @Test fun search() = shot { Home(library, Filter("i", kind = Kind.FIRST)) }
    @Test fun noMatches() = shot { Home(library, Filter("zzz")) }
    @Test fun detail() = shot { DetailScreen(dinner, {}, {}, {}, {}) }
    @Test fun detailTextOnly() = shot { DetailScreen(library.memories[1], {}, {}, {}, {}) }
    @Test fun editorNew() = shot { EditorScreen(Draft(Memory(date = today), true), null, today, 0, {}, {}, {}, {}, {}) }
    @Test fun editorFull() = shot { EditorScreen(Draft(dinner, false), dinner, today, 2, {}, {}, {}, {}, {}) }
    @Test fun settings() = shot { SettingsScreen(library.profile, today, true, null, {}, {}, {}, {}, {}) }
}
