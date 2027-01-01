package app.breeze.browser.browser

import android.net.Uri
import android.webkit.CookieManager
import app.breeze.browser.ui.components.resolveTreeUriToPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StorageAndProfileThreadTest {

    @Test
    fun profileStoreLookupIsSkippedOffUiThreadAndNeverLeaksDefaultCookies() {
        val profileProviderCalls = AtomicInteger(0)
        val defaultProviderCalls = AtomicInteger(0)
        val isMainOnWorker = AtomicBoolean(true)
        val threadError = AtomicReference<Throwable?>(null)
        val guestResult = AtomicReference<CookieManager?>(null)
        val privateResult = AtomicReference<CookieManager?>(null)
        val nonDefaultResult = AtomicReference<CookieManager?>(null)

        val worker = Thread {
            try {
                isMainOnWorker.set(ProfileWebViewManager.isUiThread())
                assertNull(ProfileWebViewManager.getOrCreateProfile(ProfileWebViewManager.GUEST_PROFILE_ID, false))
                guestResult.set(
                    ProfileWebViewManager.isolatedCookieManagerOrNull(
                        profileId = ProfileWebViewManager.GUEST_PROFILE_ID,
                        isIncognito = false,
                        multiProfileSupported = true,
                        profileProvider = { _, _ ->
                            profileProviderCalls.incrementAndGet()
                            null
                        },
                        defaultCookieManagerProvider = {
                            defaultProviderCalls.incrementAndGet()
                            null
                        }
                    )
                )
                privateResult.set(
                    ProfileWebViewManager.isolatedCookieManagerOrNull(
                        profileId = ProfileWebViewManager.PRIVATE_PROFILE_ID,
                        isIncognito = true,
                        multiProfileSupported = true,
                        profileProvider = { _, _ ->
                            profileProviderCalls.incrementAndGet()
                            null
                        },
                        defaultCookieManagerProvider = {
                            defaultProviderCalls.incrementAndGet()
                            null
                        }
                    )
                )
                nonDefaultResult.set(
                    ProfileWebViewManager.isolatedCookieManagerOrNull(
                        profileId = "work",
                        isIncognito = false,
                        multiProfileSupported = true,
                        profileProvider = { _, _ ->
                            profileProviderCalls.incrementAndGet()
                            null
                        },
                        defaultCookieManagerProvider = {
                            defaultProviderCalls.incrementAndGet()
                            null
                        }
                    )
                )
            } catch (t: Throwable) {
                threadError.set(t)
            }
        }
        worker.start()
        worker.join(5_000L)

        assertNull(threadError.get())
        assertFalse(isMainOnWorker.get())
        assertNull(guestResult.get())
        assertNull(privateResult.get())
        assertNull(nonDefaultResult.get())
        assertEquals(0, profileProviderCalls.get())
        assertEquals(0, defaultProviderCalls.get())
    }

    @Test
    fun resolveTreeUriToPathHandlesPrimaryRawDownloadsAndSecondaryVolumes() {
        assertEquals(
            "/storage/emulated/0",
            resolveTreeUriToPath(Uri.parse("content://com.android.externalstorage.documents/tree/primary%3A"))
        )
        assertEquals(
            "/storage/emulated/0/Download/Videos",
            resolveTreeUriToPath(Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload%2FVideos"))
        )
        assertEquals(
            "/storage/emulated/0/Download",
            resolveTreeUriToPath(Uri.parse("content://com.android.externalstorage.documents/tree/raw%3A%2Fstorage%2Femulated%2F0%2FDownload"))
        )
        assertEquals(
            "/storage/emulated/0/Download",
            resolveTreeUriToPath(Uri.parse("content://com.android.providers.downloads.documents/tree/downloads"))
        )
        assertEquals(
            "/storage/emulated/0/Download",
            resolveTreeUriToPath(Uri.parse("content://com.android.providers.downloads.documents/tree/msd%3A123"))
        )
        assertEquals(
            "/storage/emulated/0/Download/Custom",
            resolveTreeUriToPath(Uri.parse("content://com.android.providers.downloads.documents/tree/RAW%3A%2Fstorage%2Femulated%2F0%2FDownload%2FCustom"))
        )
        assertEquals(
            "/storage/1234-5678/Movies",
            resolveTreeUriToPath(Uri.parse("content://com.android.externalstorage.documents/tree/1234-5678%3AMovies"))
        )
    }
}
