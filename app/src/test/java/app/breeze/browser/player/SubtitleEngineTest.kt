package app.breeze.browser.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.data.BrowserStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SubtitleEngineTest {

    @Test
    fun detectSubtitleFormat_supportsExtensionsAndContentSniffing() {
        val vtt = SubtitleEngine.detectSubtitleFormat("https://cdn.example.com/tracks/subs.vtt?token=abc")
        assertEquals(MimeTypes.TEXT_VTT, vtt.mimeType)
        assertEquals("VTT", vtt.badge)
        assertTrue(vtt.isSupported)

        val ass = SubtitleEngine.detectSubtitleFormat("https://cdn.example.com/anime.ass")
        assertEquals(MimeTypes.TEXT_SSA, ass.mimeType)
        assertEquals("ASS", ass.badge)
        assertTrue(ass.isSupported)

        val ttml = SubtitleEngine.detectSubtitleFormat("https://cdn.example.com/dash_cc.ttml")
        assertEquals(MimeTypes.APPLICATION_TTML, ttml.mimeType)
        assertEquals("TTML", ttml.badge)
        assertTrue(ttml.isSupported)

        // Extensionless URL sniffed via WEBVTT header with BOM
        val sniffedVtt = SubtitleEngine.detectSubtitleFormat(
            "https://cdn.example.com/api/subtitle?id=99",
            "\uFEFFWEBVTT\n\n00:00:01.000 --> 00:00:03.000\nHello world"
        )
        assertEquals(MimeTypes.TEXT_VTT, sniffedVtt.mimeType)
        assertEquals("VTT", sniffedVtt.badge)

        // Extensionless URL sniffed via ASS Dialogue lines
        val sniffedAss = SubtitleEngine.detectSubtitleFormat(
            "https://cdn.example.com/api/subtitle?id=100",
            "[Script Info]\nTitle: Episode 1\n\n[Events]\nDialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,Line"
        )
        assertEquals(MimeTypes.TEXT_SSA, sniffedAss.mimeType)
        assertEquals("ASS", sniffedAss.badge)

        // Bitmap PGS .sup is reported honestly as unsupported
        val pgs = SubtitleEngine.detectSubtitleFormat("movie.sup")
        assertFalse(pgs.isSupported)
        assertEquals("PGS", pgs.badge)
        assertNotNull(pgs.supportNote)
    }

    @Test
    fun validateSubtitleContent_rejectsHtmlEmptyBinaryAndMalformedPayloads() {
        assertFalse(SubtitleEngine.validateSubtitleContent("", "a.srt").isValid)
        assertFalse(
            SubtitleEngine.validateSubtitleContent("<!DOCTYPE html><html><body>403</body></html>", "sub.vtt").isValid
        )
        assertFalse(SubtitleEngine.validateSubtitleContent("abc\u0000def", "sub.srt").isValid)
        assertFalse(SubtitleEngine.validateSubtitleContent("Just random text without cues", "sub.srt").isValid)

        val validSrt = SubtitleEngine.validateSubtitleContent(
            "1\r\n00:00:01,000 --> 00:00:02,500\r\nHello Breeze\r\n",
            "https://example.com/sub.srt"
        )
        assertTrue(validSrt.isValid)
        assertEquals(MimeTypes.APPLICATION_SUBRIP, validSrt.format?.mimeType)
    }

    @Test
    fun fetchRemoteSubtitlePayload_forwardsSessionHeadersAndValidatesPayload() {
        val capturedHeaders = ConcurrentHashMap<String, String>()
        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val pool = Executors.newCachedThreadPool()
        val running = AtomicBoolean(true)
        pool.execute {
            while (running.get()) {
                val client = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                pool.execute {
                    client.use { sock ->
                        val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.ISO_8859_1))
                        val reqLine = reader.readLine().orEmpty()
                        val path = reqLine.split(' ').getOrNull(1).orEmpty().substringBefore('?')
                        val headers = HashMap<String, String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isBlank()) break
                            val idx = line.indexOf(':')
                            if (idx > 0) {
                                val k = line.substring(0, idx).trim().lowercase()
                                val v = line.substring(idx + 1).trim()
                                headers[k] = v
                            }
                        }
                        val out = sock.getOutputStream()
                        when (path) {
                            "/sub" -> {
                                capturedHeaders.putAll(headers)
                                val body = "WEBVTT\n\n00:00:00.500 --> 00:00:02.000\nProtected Caption\n".toByteArray(Charsets.UTF_8)
                                val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/vtt; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
                                out.write(resp)
                                out.write(body)
                            }
                            "/blocked" -> {
                                val body = "<html><body>Access Denied</body></html>".toByteArray(Charsets.UTF_8)
                                val resp = "HTTP/1.1 403 Forbidden\r\nContent-Type: text/html\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
                                out.write(resp)
                                out.write(body)
                            }
                            else -> {
                                val resp = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
                                out.write(resp)
                            }
                        }
                        out.flush()
                    }
                }
            }
        }
        try {
            val baseUrl = "http://127.0.0.1:${server.localPort}"
            val res = SubtitleEngine.fetchRemoteSubtitlePayload(
                url = "$baseUrl/sub?dl=1",
                headers = mapOf(
                    "Referer" to "https://video.example.com/watch/12",
                    "Cookie" to "session=xyz123",
                    "User-Agent" to "BreezeTestAgent/1.0"
                )
            )
            assertTrue("Expected success, got $res", res.isSuccess)
            val payload = res.getOrThrow()
            assertEquals(MimeTypes.TEXT_VTT, payload.format.mimeType)
            assertTrue(payload.content.contains("Protected Caption"))
            assertEquals("https://video.example.com/watch/12", capturedHeaders["referer"])
            assertEquals("session=xyz123", capturedHeaders["cookie"])
            assertEquals("BreezeTestAgent/1.0", capturedHeaders["user-agent"])

            val failRes = SubtitleEngine.fetchRemoteSubtitlePayload(
                url = "$baseUrl/blocked",
                headers = emptyMap()
            )
            assertTrue(failRes.isFailure)
        } finally {
            running.set(false)
            runCatching { server.close() }
            pool.shutdownNow()
        }
    }

    @Test
    fun persistExternalSubtitleToCache_writesValidUtf8File() {
        val tempRoot = Files.createTempDirectory("breeze_sub_test").toFile()
        try {
            val fmt = SubtitleEngine.detectSubtitleFormat("subs.ass")
            val file = SubtitleEngine.persistExternalSubtitleToCache(
                cacheDir = tempRoot,
                fileNameHint = "episode_01.ass",
                content = "[Script Info]\nDialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,Hi",
                format = fmt
            )
            assertTrue(file.exists())
            assertTrue(file.name.endsWith(".ass"))
            assertTrue(file.readText(Charsets.UTF_8).contains("Dialogue:"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun mapTextTracks_identifiesSupportedFormatsAndBitmapUnsupportedHonestNote() {
        val tracks = buildSampleTracks()
        val mapped = SubtitleEngine.mapTextTracks(tracks)

        assertEquals(6, mapped.size)
        val vtt = mapped[0]
        assertEquals("VTT", vtt.formatBadge)
        assertEquals("en", vtt.normalizedLanguage)
        assertTrue(vtt.isSupported)
        assertFalse(vtt.isExternal)

        val ass = mapped[1]
        assertEquals("ASS", ass.formatBadge)
        assertEquals("hi", ass.normalizedLanguage)
        assertTrue(ass.isSupported)

        val cea = mapped[2]
        assertEquals("CEA-608", cea.formatBadge)
        assertTrue(cea.isSupported)

        val ttml = mapped[3]
        assertEquals("TTML", ttml.formatBadge)
        assertTrue(ttml.isSupported)

        val ext = mapped[4]
        assertEquals("SRT", ext.formatBadge)
        assertTrue(ext.isExternal)
        assertTrue(ext.isSupported)

        val pgs = mapped[5]
        assertEquals("PGS", pgs.formatBadge)
        assertFalse(pgs.isSupported)
        assertNotNull(pgs.supportNote)
    }

    @Test
    fun preferredSubtitleAutoSelection_neverDisablesTextWhenEnabledAndHandlesOff() {
        val tracks = buildSampleTracksWithoutExternal()
        val baseParams = TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT

        // Auto-select Hindi -> picks ASS track ("hin" -> "hi") and keeps TRACK_TYPE_TEXT enabled
        val hiParams = SubtitleEngine.applySubtitleSelectionToParams(
            currentParams = baseParams,
            tracks = tracks,
            selectionMode = SubtitleSelectionMode.AutoPreferred,
            preferredLanguage = "hi",
            autoSelectEnabled = true
        )
        assertFalse(hiParams.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT))
        assertTrue(hiParams.preferredTextLanguages.contains("hi"))
        assertEquals(1, hiParams.overrides.size)
        val selectedGroup = tracks.groups[1].mediaTrackGroup // ASS group
        assertNotNull(hiParams.overrides[selectedGroup])
        assertEquals(listOf(0), hiParams.overrides[selectedGroup]?.trackIndices)

        // Switching to Off disables TRACK_TYPE_TEXT cleanly
        val offParams = SubtitleEngine.applySubtitleSelectionToParams(
            currentParams = hiParams,
            tracks = tracks,
            selectionMode = SubtitleSelectionMode.Off,
            preferredLanguage = "hi",
            autoSelectEnabled = true
        )
        assertTrue(offParams.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT))
        assertTrue(offParams.overrides.isEmpty())
    }

    @Test
    fun audioAndVideoSwitchesPreserveActiveSubtitleOverride() {
        val tracks = buildSampleTracksWithAudioAndVideo()
        val baseParams = TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT

        // User picks English VTT subtitle
        val subs = SubtitleEngine.mapTextTracks(tracks)
        val enSub = subs.first { it.normalizedLanguage == "en" }
        val withSub = SubtitleEngine.applySubtitleSelectionToParams(
            currentParams = baseParams,
            tracks = tracks,
            selectionMode = SubtitleSelectionMode.Specific(
                trackKey = enSub.trackKey,
                trackId = enSub.trackId,
                language = enSub.language,
                mimeType = enSub.mimeType
            ),
            preferredLanguage = "en",
            autoSelectEnabled = true
        )
        assertFalse(withSub.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT))
        assertEquals(1, withSub.overrides.keys.count { it.type == C.TRACK_TYPE_TEXT })

        // Now switch Audio Track -> Subtitle override & enabled state MUST stay intact!
        val audioTracks = SubtitleEngine.mapAudioTracks(tracks)
        val secondAudio = audioTracks[1]
        val afterAudioSwitch = SubtitleEngine.applyAudioOverrideToParams(
            currentParams = withSub,
            tracks = tracks,
            groupIndex = secondAudio.groupIndex,
            trackIndex = secondAudio.trackIndex
        )
        assertFalse(afterAudioSwitch.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT))
        assertEquals(1, afterAudioSwitch.overrides.keys.count { it.type == C.TRACK_TYPE_TEXT })
        assertEquals(1, afterAudioSwitch.overrides.keys.count { it.type == C.TRACK_TYPE_AUDIO })

        // Now switch Video Quality -> Subtitle & Audio overrides MUST BOTH stay intact!
        val videoVariants = SubtitleEngine.mapVideoQualities(tracks)
        val v720 = videoVariants.first { it.height == 720 }
        val afterVideoSwitch = SubtitleEngine.applyVideoOverrideToParams(
            currentParams = afterAudioSwitch,
            tracks = tracks,
            groupIndex = v720.groupIndex,
            trackIndex = v720.trackIndex
        )
        assertFalse(afterVideoSwitch.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT))
        assertEquals(1, afterVideoSwitch.overrides.keys.count { it.type == C.TRACK_TYPE_TEXT })
        assertEquals(1, afterVideoSwitch.overrides.keys.count { it.type == C.TRACK_TYPE_AUDIO })
        assertEquals(1, afterVideoSwitch.overrides.keys.count { it.type == C.TRACK_TYPE_VIDEO })
    }

    @Test
    fun exoPlayerLifecycleGuard_enforcesSingleIdempotentReleaseAndSurfaceSafety() {
        val guard = ExoPlayerLifecycleGuard()
        assertFalse(guard.isReleased)
        assertTrue(guard.tryAttachSurface(1001))
        assertFalse(guard.tryDetachSurface(9999)) // wrong surface hash ignored
        assertTrue(guard.tryDetachSurface(1001))
        assertTrue(guard.tryAttachSurface(2002))

        // First release succeeds; second release is a safe no-op
        assertTrue(guard.tryBeginRelease())
        assertFalse(guard.tryBeginRelease())
        assertTrue(guard.isReleased)
        assertEquals(1, guard.releaseCount)
        assertEquals(0, guard.attachedSurfaceId)
        assertFalse(guard.tryAttachSurface(3003))
    }

    @Test
    fun playerErrorClassifier_flagsTransientNetworkErrorsOnly() {
        assertTrue(SafePlayerErrorClassifier.isTransientNetworkError(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertTrue(SafePlayerErrorClassifier.isTransientNetworkError(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT))
        assertTrue(SafePlayerErrorClassifier.isTransientNetworkError(PlaybackException.ERROR_CODE_TIMEOUT))
        assertFalse(SafePlayerErrorClassifier.isTransientNetworkError(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))
        assertFalse(SafePlayerErrorClassifier.isTransientNetworkError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
    }

    @Test
    fun safeExoPlayerController_keepsTextTrackEnabledByDefaultAndReleasesIdempotently() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = SafeExoPlayerController(
            context = context,
            headers = mapOf(
                "User-Agent" to "BreezeTest/1.0",
                "Referer" to "https://www.reddit.com",
                "Cookie" to "auth=1"
            ),
            preferredSubtitleLanguage = "hin",
            autoSelectSubtitles = true,
            keepScreenOn = true,
            looping = false,
            mutedByDefault = false,
            initialSpeed = 1.0f,
            listener = object : Player.Listener {}
        )
        try {
            val params = controller.trackSelector.parameters
            assertFalse(
                "TRACK_TYPE_TEXT must NOT be disabled when autoSelectSubtitles is true",
                params.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
            )
            assertTrue(params.preferredTextLanguages.contains("hi"))
            assertFalse(controller.isReleased)
        } finally {
            controller.release("unit_test_1")
            controller.release("unit_test_2") // Must be a safe idempotent no-op
            assertTrue(controller.isReleased)
        }
    }

    @Test
    fun browserStore_persistsSubtitlePreferencesAndTabProvenance() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BrowserStore(context)
        val prefs = app.breeze.browser.data.ExtraSettingsState(
            preferredSubtitleLanguage = "ja",
            autoSelectSubtitles = false
        )
        store.saveExtraSettings(prefs)
        val loadedPrefs = store.loadExtraSettings()
        assertEquals("ja", loadedPrefs.preferredSubtitleLanguage)
        assertFalse(loadedPrefs.autoSelectSubtitles)

        val reddit = app.breeze.browser.data.BrowserTab(
            id = 10L,
            title = "Reddit",
            url = "https://www.reddit.com",
            provenance = app.breeze.browser.data.TabProvenance.USER_ENTERED
        )
        val popup = app.breeze.browser.data.BrowserTab(
            id = 11L,
            title = "Letterboxd",
            url = "https://letterboxd.com",
            parentTabId = 10L,
            openerTabId = 10L,
            provenance = app.breeze.browser.data.TabProvenance.POPUP_WINDOW,
            originSourceUrl = "https://www.reddit.com",
            isUserGestureInitiated = true,
            popupCreatedAtMs = 123_456L,
            returnToOpenerOnClose = true
        )
        store.saveOpenTabs(listOf(reddit, popup), activeTabId = 11L)
        val restoredTabs = store.loadOpenTabs()
        val restoredActive = store.loadActiveTabId()
        assertEquals(11L, restoredActive)
        assertEquals(2, restoredTabs.size)
        val restoredPopup = restoredTabs.last()
        assertEquals(app.breeze.browser.data.TabProvenance.POPUP_WINDOW, restoredPopup.provenance)
        assertEquals(10L, restoredPopup.openerTabId)
        assertEquals("https://www.reddit.com", restoredPopup.originSourceUrl)
        assertTrue(restoredPopup.returnToOpenerOnClose)
    }

    @Test
    fun manifest_declaresWakeLockPermissionForExoPlayer() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(
            "AndroidManifest must declare android.permission.WAKE_LOCK for ExoPlayer",
            perms.contains(Manifest.permission.WAKE_LOCK)
        )
    }

    @Test
    fun safeExoPlayerController_preparesOnlineAndLocalStreamsWithoutSecurityException() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempRoot = Files.createTempDirectory("breeze_vid_test").toFile()
        val localVideo = java.io.File(tempRoot, "sample.mp4").apply { writeBytes(ByteArray(64)) }
        val localSub = java.io.File(tempRoot, "sample.srt").apply {
            writeText("1\n00:00:00,500 --> 00:00:02,000\nLocal Subtitle Line\n", Charsets.UTF_8)
        }
        val extDesc = ExternalSubtitleDescriptor(
            cacheFilePath = localSub.absolutePath,
            displayName = "sample.srt",
            mimeType = MimeTypes.APPLICATION_SUBRIP,
            formatBadge = "SRT",
            language = "en",
            trackId = "${SubtitleEngine.EXTERNAL_TRACK_ID_PREFIX}local1"
        )
        val controller = SafeExoPlayerController(
            context = context,
            headers = mapOf("User-Agent" to "BreezeTest/1.0"),
            preferredSubtitleLanguage = "en",
            autoSelectSubtitles = true,
            keepScreenOn = true,
            looping = false,
            mutedByDefault = true,
            initialSpeed = 1.0f,
            listener = object : Player.Listener {}
        )
        try {
            // Online HTTP URL with keepScreenOn=true must not throw SecurityException
            controller.prepareMedia(
                videoUrl = "http://127.0.0.1:1/stream.mp4",
                externalSubtitle = extDesc,
                seekToMs = 0L,
                playWhenReady = true
            )
            assertEquals(1, controller.player.currentMediaItem?.localConfiguration?.subtitleConfigurations?.size)

            // Local file URI with keepScreenOn=true must not throw SecurityException
            controller.prepareMedia(
                videoUrl = Uri.fromFile(localVideo).toString(),
                externalSubtitle = extDesc,
                seekToMs = 0L,
                playWhenReady = true
            )
            assertEquals(1, controller.player.currentMediaItem?.localConfiguration?.subtitleConfigurations?.size)
        } finally {
            controller.release("prepare_test_done")
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun media3DefaultSubtitleParserFactory_parsesRealSrtVttAssAndTtmlCues() {
        val factory = DefaultSubtitleParserFactory()

        val cases = listOf(
            Triple(
                MimeTypes.APPLICATION_SUBRIP,
                "1\n00:00:01,000 --> 00:00:03,000\nHello from SRT\n",
                "Hello from SRT"
            ),
            Triple(
                MimeTypes.TEXT_VTT,
                "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nHello from WebVTT\n",
                "Hello from WebVTT"
            ),
            Triple(
                MimeTypes.TEXT_SSA,
                "[Script Info]\nTitle: Test\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,Hello from ASS\n",
                "Hello from ASS"
            ),
            Triple(
                MimeTypes.APPLICATION_TTML,
                "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:00:01.000\" end=\"00:00:03.000\">Hello from TTML</p></div></body></tt>",
                "Hello from TTML"
            )
        )

        for ((mime, payload, expectedText) in cases) {
            val format = Format.Builder().setSampleMimeType(mime).build()
            assertTrue("Expected Media3 support for $mime", factory.supportsFormat(format))
            val parser = factory.create(format)
            val parsedCues = mutableListOf<CuesWithTiming>()
            val bytes = payload.toByteArray(Charsets.UTF_8)
            parser.parse(bytes, SubtitleParser.OutputOptions.allCues()) { cueGroup ->
                parsedCues.add(cueGroup)
            }
            val joinedText = parsedCues.flatMap { it.cues }.mapNotNull { it.text?.toString() }.joinToString(" | ")
            assertTrue("Expected cue '$expectedText' for $mime but got '$joinedText'", joinedText.contains(expectedText))
        }
    }

    @Test
    fun buildMediaItem_attachesSubtitleConfigurationForLocalAndOnlineSources() {
        val tempRoot = Files.createTempDirectory("breeze_sub_item").toFile()
        try {
            val subFile = java.io.File(tempRoot, "captions.vtt").apply {
                writeText("WEBVTT\n\n00:00:00.000 --> 00:00:02.000\nReady\n", Charsets.UTF_8)
            }
            val descriptor = ExternalSubtitleDescriptor(
                cacheFilePath = subFile.absolutePath,
                displayName = "English CC",
                mimeType = MimeTypes.TEXT_VTT,
                formatBadge = "VTT",
                language = "en",
                trackId = "${SubtitleEngine.EXTERNAL_TRACK_ID_PREFIX}vtt1"
            )
            val item = SafeExoPlayerController.buildMediaItem("https://example.com/movie.mkv", descriptor)
            val subConfigs = item.localConfiguration?.subtitleConfigurations.orEmpty()
            assertEquals(1, subConfigs.size)
            assertEquals(MimeTypes.TEXT_VTT, subConfigs[0].mimeType)
            assertEquals("en", subConfigs[0].language)
            assertEquals("English CC", subConfigs[0].label)
            assertEquals(C.SELECTION_FLAG_DEFAULT, subConfigs[0].selectionFlags)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    private fun buildSampleTracks(): Tracks {
        val g0 = Tracks.Group(
            TrackGroup("vtt_en", Format.Builder().setId("1").setSampleMimeType(MimeTypes.TEXT_VTT).setLanguage("en-US").setLabel("English").build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(false)
        )
        val g1 = Tracks.Group(
            TrackGroup("ass_hi", Format.Builder().setId("2").setSampleMimeType(MimeTypes.TEXT_SSA).setLanguage("hin").setLabel("Hindi Styled").build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(false)
        )
        val g2 = Tracks.Group(
            TrackGroup("cea_es", Format.Builder().setId("3").setSampleMimeType(MimeTypes.APPLICATION_CEA608).setLanguage("es").build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(false)
        )
        val g3 = Tracks.Group(
            TrackGroup("ttml_jp", Format.Builder().setId("4").setSampleMimeType(MimeTypes.APPLICATION_TTML).setLanguage("ja").build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(false)
        )
        val g4 = Tracks.Group(
            TrackGroup(
                "ext",
                Format.Builder()
                    .setId("${SubtitleEngine.EXTERNAL_TRACK_ID_PREFIX}1")
                    .setSampleMimeType(MimeTypes.APPLICATION_SUBRIP)
                    .setLanguage("en")
                    .setLabel("movie.srt")
                    .build()
            ),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(true)
        )
        val g5 = Tracks.Group(
            TrackGroup("pgs_en", Format.Builder().setId("6").setSampleMimeType(MimeTypes.APPLICATION_PGS).setLanguage("en").build()),
            false,
            intArrayOf(C.FORMAT_UNSUPPORTED_SUBTYPE),
            booleanArrayOf(false)
        )
        return Tracks(listOf(g0, g1, g2, g3, g4, g5))
    }

    private fun buildSampleTracksWithoutExternal(): Tracks {
        val g0 = Tracks.Group(
            TrackGroup("vtt_en", Format.Builder().setId("1").setSampleMimeType(MimeTypes.TEXT_VTT).setLanguage("en").setLabel("English").build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(false)
        )
        val g1 = Tracks.Group(
            TrackGroup("ass_hi", Format.Builder().setId("2").setSampleMimeType(MimeTypes.TEXT_SSA).setLanguage("hin").setLabel("Hindi").build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(false)
        )
        return Tracks(listOf(g0, g1))
    }

    private fun buildSampleTracksWithAudioAndVideo(): Tracks {
        val subEn = Tracks.Group(
            TrackGroup("sub_en", Format.Builder().setId("s1").setSampleMimeType(MimeTypes.TEXT_VTT).setLanguage("en").build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(false)
        )
        val subJa = Tracks.Group(
            TrackGroup("sub_ja", Format.Builder().setId("s2").setSampleMimeType(MimeTypes.TEXT_SSA).setLanguage("jpn").build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(false)
        )
        val aud0 = Tracks.Group(
            TrackGroup(
                "aud",
                Format.Builder().setId("a1").setSampleMimeType(MimeTypes.AUDIO_AAC).setLanguage("ja").setChannelCount(2).build(),
                Format.Builder().setId("a2").setSampleMimeType(MimeTypes.AUDIO_AAC).setLanguage("en").setChannelCount(6).build()
            ),
            false,
            intArrayOf(C.FORMAT_HANDLED, C.FORMAT_HANDLED),
            booleanArrayOf(true, false)
        )
        val vid = Tracks.Group(
            TrackGroup(
                "vid",
                Format.Builder().setId("v1080").setSampleMimeType(MimeTypes.VIDEO_H264).setWidth(1920).setHeight(1080).setAverageBitrate(4_500_000).build(),
                Format.Builder().setId("v720").setSampleMimeType(MimeTypes.VIDEO_H264).setWidth(1280).setHeight(720).setAverageBitrate(2_200_000).build()
            ),
            true,
            intArrayOf(C.FORMAT_HANDLED, C.FORMAT_HANDLED),
            booleanArrayOf(true, false)
        )
        return Tracks(listOf(subEn, subJa, aud0, vid))
    }
}
