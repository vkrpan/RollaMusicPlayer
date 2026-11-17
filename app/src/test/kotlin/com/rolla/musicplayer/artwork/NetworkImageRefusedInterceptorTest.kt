package com.rolla.musicplayer.artwork

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil.annotation.ExperimentalCoilApi
import coil.intercept.Interceptor
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.size.Size
import com.rolla.musicplayer.core.data.artwork.SongArtworkCache
import com.rolla.musicplayer.core.model.SongArtworkRef
import com.rolla.musicplayer.rollaImageLoader
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * [NetworkImageRefusedInterceptor] refuses http(s) image data without proceeding (Privacy first, LAN sync only: Coil 2
 * ships an OkHttp fetcher and the app holds INTERNET for tag sync), and RollaApp's loader installs it. The chain is a
 * hand-written fake; [ImageRequest] is real (it needs a Context, hence Robolectric).
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class NetworkImageRefusedInterceptorTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    // RED on a pass-through interceptor. Mutation: drop the https scheme from the refusal → RED on the https cases.
    // Control: localData_proceedsUnchanged shows the chain records a proceed.
    @Test
    fun httpAndHttpsData_areRefusedWithoutProceeding() = runTest {
        val cases = listOf<Any>(
            "http://192.0.2.1/cover.jpg",
            "  HTTPS://example.invalid/cover.png",
            Uri.parse("https://example.invalid/cover.png"),
            "Http://example.invalid/a.jpg",
        )
        cases.forEach { data ->
            val chain = RecordingChain(requestFor(data))

            val result = NetworkImageRefusedInterceptor().intercept(chain)

            assertEquals("network data never proceeds: ${data.javaClass.simpleName}", 0, chain.proceeded.size)
            assertTrue(
                "network data returns the refusal: ${data.javaClass.simpleName}",
                (result as? ErrorResult)?.throwable is NetworkImageRefusedException,
            )
        }
    }

    // Control for the refusal test, and the guard against over-refusing: local values proceed untouched.
    @Test
    fun localData_proceedsUnchanged() = runTest {
        val cases = listOf<Any>(
            "rolla-artwork://song/1?v=100",
            Uri.parse("content://media/external/audio/albumart/1"),
            File("/cache/1-100.jpg"),
            "file:///sdcard/Music/http-cover.jpg",
        )
        cases.forEach { data ->
            val request = requestFor(data)
            val chain = RecordingChain(request)

            NetworkImageRefusedInterceptor().intercept(chain)

            assertSame("local data proceeds unchanged: $data", request, chain.proceeded.single())
        }
    }

    // The wiring: RollaApp's loader runs the refusal first, before any other interceptor and before Coil's fetchers.
    // RED when the loader is built without it. (Executing a request here would deadlock: runTest blocks Robolectric's
    // main looper, which Coil's execute needs.)
    @Test
    fun rollaImageLoader_refusesNetworkDataFirst() {
        val interceptors = rollaImageLoader(context, UnusedSongArtworkCache).components.interceptors

        val names = interceptors.map { it.javaClass.simpleName }
        assertTrue(
            "the app's loader runs NetworkImageRefusedInterceptor first, got $names",
            interceptors.firstOrNull() is NetworkImageRefusedInterceptor,
        )
        assertTrue(
            "control: the artwork interceptor is still installed",
            interceptors.any { it is SongArtworkInterceptor },
        )
    }

    private fun requestFor(data: Any): ImageRequest = ImageRequest.Builder(context).data(data).build()

    /** Records every request the interceptor proceeds with; the terminal result is irrelevant to these tests. */
    private class RecordingChain(override val request: ImageRequest) : Interceptor.Chain {
        val proceeded = mutableListOf<ImageRequest>()
        override val size: Size = Size.ORIGINAL
        override fun withSize(size: Size): Interceptor.Chain = this

        @OptIn(ExperimentalCoilApi::class)
        override fun withRequest(request: ImageRequest): Interceptor.Chain = RecordingChain(request)
        override suspend fun proceed(request: ImageRequest): ImageResult {
            proceeded += request
            return ErrorResult(null, request, IllegalStateException("terminal"))
        }
    }

    private object UnusedSongArtworkCache : SongArtworkCache {
        override suspend fun get(ref: SongArtworkRef): File? = error("unused")
        override fun peek(ref: SongArtworkRef): File? = error("unused")
        override suspend fun invalidate(songId: Long) = error("unused")
        override suspend fun clear() = error("unused")
    }
}
