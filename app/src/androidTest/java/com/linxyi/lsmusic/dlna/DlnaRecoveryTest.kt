package com.linxyi.lsmusic.dlna

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.graphics.Color
import android.os.IBinder
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.linxyi.lsmusic.playback.cast.SystemAudioFormat
import com.linxyi.lsmusic.playback.cast.LiveAacEncoder
import com.linxyi.lsmusic.playback.cast.SystemAudioStreamProfile
import com.linxyi.lsmusic.playback.cast.SystemAudioStreamServer
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.MainActivity
import com.linxyi.lsmusic.ui.LsMusicViewModel
import com.linxyi.lsmusic.ui.SystemAudioCastController
import com.linxyi.lsmusic.ui.SystemAudioCastPhase
import com.linxyi.lsmusic.ui.SystemAudioCastSession
import com.linxyi.lsmusic.ui.UiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.jupnp.UpnpService
import org.jupnp.model.message.StreamRequestMessage
import org.jupnp.model.message.UpnpRequest
import org.jupnp.model.meta.Action
import org.jupnp.model.meta.ActionArgument
import org.jupnp.model.meta.ActionArgument.Direction.IN
import org.jupnp.model.meta.ActionArgument.Direction.OUT
import org.jupnp.model.meta.DeviceDetails
import org.jupnp.model.meta.RemoteDevice
import org.jupnp.model.meta.RemoteDeviceIdentity
import org.jupnp.model.meta.RemoteService
import org.jupnp.model.meta.StateVariable
import org.jupnp.model.meta.StateVariableTypeDetails
import org.jupnp.model.types.StringDatatype
import org.jupnp.model.types.UDADeviceType
import org.jupnp.model.types.UDAServiceId
import org.jupnp.model.types.UDAServiceType
import org.jupnp.model.types.UDN
import org.jupnp.model.types.UnsignedIntegerFourBytesDatatype
import org.jupnp.registry.Registry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URI
import java.net.URL
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class DlnaRecoveryTest {
    @Before
    fun allowLanForIsolatedRendererTests() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val target = instrumentation.targetContext
        if (Build.VERSION.SDK_INT >= 37 && target.packageName == "com.linxyi.lsmusic.qa") {
            instrumentation.uiAutomation.grantRuntimePermission(target.packageName, Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    @Test
    fun soapEndpointRepliesImmediatelyAfterRepeatedConnectionFailures() {
        LoopbackHttpServer().use { server ->
            val configuration = LanUpnpConfiguration()
            val client = configuration.createStreamClient()
            val uri = URI(server.url)
            try {
                repeat(6) {
                    assertNull(client.sendRequest(StreamRequestMessage(UpnpRequest.Method.GET, uri)))
                }
                val failedRequests = server.requestCount.get()
                server.response = HttpResponse(200, "text/plain", "ready".toByteArray())

                val recovered = client.sendRequest(StreamRequestMessage(UpnpRequest.Method.GET, uri))

                assertEquals(200, recovered?.operation?.statusCode)
                assertEquals(failedRequests + 1, server.requestCount.get())
            } finally {
                client.stop()
                configuration.shutdown()
            }
        }
    }

    @Test
    fun artworkCanLoadAtTheSameUrlAfterAnHttpError() = runBlocking {
        LoopbackHttpServer().use { server ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val loader = SingletonImageLoader.get(context)
            val request = ImageRequest.Builder(context).data(server.url).size(2).build()
            server.response = HttpResponse(404, "text/plain", byteArrayOf())
            assertTrue(loader.execute(request) is ErrorResult)

            val image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            val png = ByteArrayOutputStream().use { output ->
                image.eraseColor(Color.BLUE)
                image.compress(Bitmap.CompressFormat.PNG, 100, output)
                image.recycle()
                output.toByteArray()
            }
            server.response = HttpResponse(200, "image/png", png)

            assertTrue(loader.execute(request) is SuccessResult)
            assertEquals(2, server.requestCount.get())
            server.response = null
            assertTrue(loader.execute(request) is SuccessResult)
            assertEquals(2, server.requestCount.get())
        }
    }

    @Test
    fun wavOnlyRendererReceivesMusicTrackMetadataAndMatchingPcmOverHttp() = runBlocking {
        withRegistry { controller, registry ->
            val address = InetAddress.getByName("127.0.0.1")
            val udn = UDN.valueOf("uuid:${UUID.randomUUID()}")
            val actions = Channel<Pair<String, String>>(Channel.UNLIMITED)
            val transport = UDAServiceType("AVTransport")
            fun input(name: String) = ActionArgument<RemoteService>(name, "Text", IN)
            val service = RemoteService(
                transport, UDAServiceId("AVTransport"), URI("/transport.xml"), URI("/control"), URI("/events"),
                arrayOf(
                    Action("SetAVTransportURI", arrayOf(input("InstanceID"), input("CurrentURI"), input("CurrentURIMetaData"))),
                    Action("Play", arrayOf(input("InstanceID"), input("Speed"))),
                    Action("Stop", arrayOf(input("InstanceID"))),
                ),
                arrayOf(StateVariable("Text", StateVariableTypeDetails(StringDatatype()))),
            )
            val manager = UDAServiceType("ConnectionManager")
            val protocols = RemoteService(
                manager, UDAServiceId("ConnectionManager"), URI("/protocol.xml"), URI("/protocol"), URI("/events"),
                arrayOf(Action("GetProtocolInfo", arrayOf(ActionArgument<RemoteService>("Sink", "Text", OUT)))),
                arrayOf(StateVariable("Text", StateVariableTypeDetails(StringDatatype()))),
            )
            LoopbackHttpServer().use { renderer ->
                renderer.soapResponse = { action, body ->
                    val query = action == "GetProtocolInfo"
                    if (!query) actions.trySend(action to body)
                    val output = if (query) mapOf("Sink" to "http-get:*:audio/x-wav:DLNA.ORG_PN=WAV") else emptyMap()
                    HttpResponse(200, "text/xml; charset=utf-8",
                        AvTransportSoap.envelope((if (query) manager else transport).toString(), "${action}Response", output).toByteArray())
                }
                registry.addDevice(RemoteDevice(RemoteDeviceIdentity(udn, 900, URL(renderer.url), null, address),
                    UDADeviceType("MediaRenderer", 1), DeviceDetails("Test renderer"), arrayOf(service, protocols)))
                val discovered = withTimeout(10_000L) {
                    controller.snapshot.first { it.renderers.any { device -> device.id == udn.identifierString } }
                }
                verifyCancelledConsent(controller, discovered.renderers.single { it.id == udn.identifierString })
                val route = requireNotNull(controller.streamRoute(udn.identifierString))
                val format = requireNotNull(controller.systemAudioProfile(udn.identifierString, SystemAudioFormat.LPCM))
                assertEquals(SystemAudioStreamProfile.X_WAV, format)
                SystemAudioStreamServer(route.localAddress, setOf(InetAddress.getByName(route.rendererHost)), format).use { stream ->
                    stream.start()
                    withContext(Dispatchers.Main) {
                        controller.playLiveAudio(udn.identifierString, stream.uri, format, isCurrent = { true },
                            onError = { actions.close(AssertionError(it)) })
                    }
                    val (setAction, body) = withTimeout(10_000L) { actions.receive() }
                    assertEquals("SetAVTransportURI", setAction)
                    val uri = requireNotNull(AvTransportSoap.responseValue(body, "CurrentURI"))
                    assertEquals(stream.uri, uri)
                    val metadata = requireNotNull(AvTransportSoap.responseValue(body, "CurrentURIMetaData"))
                    assertTrue(metadata.contains("object.item.audioItem.musicTrack"))
                    assertTrue(metadata.contains("http-get:*:audio/x-wav:${format.contentFeatures}"))
                    assertFalse(metadata.contains("duration="))
                    assertEquals("Play", withTimeout(10_000L) { actions.receive().first })
                    val frame = format.encode(shortArrayOf(0x1234, -2), 2)
                    val writer = launch(Dispatchers.IO) {
                        while (isActive) { stream.publish(frame); delay(10) }
                    }
                    try {
                        val connection = URL(uri).openConnection().apply { connectTimeout = 3_000; readTimeout = 3_000 }
                        assertEquals(format.mimeType, connection.contentType)
                        assertEquals(format.contentLength, connection.contentLengthLong)
                        java.io.DataInputStream(connection.getInputStream()).use {
                            val header = ByteArray(44)
                            it.readFully(header)
                            assertArrayEquals(format.streamHeader(), header)
                            val bytes = ByteArray(4)
                            it.readFully(bytes)
                            assertArrayEquals(byteArrayOf(0x34, 0x12, -2, -1), bytes)
                        }
                    } finally { writer.cancel() }
                    withContext(Dispatchers.Main) { controller.stop(udn.identifierString) }
                    assertEquals("Stop", withTimeout(10_000L) { actions.receive().first })
                }
            }
        }
    }

    private suspend fun verifyCancelledConsent(dlna: DlnaController, speaker: DlnaDevice) = withContext(Dispatchers.Main) {
        var session: SystemAudioCastSession? = null
        var error: UiText? = null
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cast = SystemAudioCastController(context, dlna, this, { session = it }, { error = it })
        val cancelled = requireNotNull(cast.request(speaker.id, SystemAudioFormat.LPCM))
        cast.stop()
        val current = requireNotNull(cast.request(speaker.id, SystemAudioFormat.LPCM))
        withTimeout(10_000) { while (session?.phase != SystemAudioCastPhase.CONSENT) delay(10) }
        cast.authorize(cancelled, Intent(), speaker, permissionDenied = false)
        assertEquals(SystemAudioCastSession(current, speaker.id), session)
        assertNull(cast.request(speaker.id, SystemAudioFormat.LPCM))
        assertNull(error)
        cast.authorize(current, null, speaker, permissionDenied = true)
        assertNull(session)
        assertEquals(UiText.Resource(R.string.system_audio_permission_denied), error)
    }

    /** Opt in with -e systemAudioRendererId <UDN>. Only synthetic silence is sent to an idle renderer. */
    @Test
    fun physicalRendererAdvancesOnTheNegotiatedLiveStream() {
        val id = InstrumentationRegistry.getArguments().getString("systemAudioRendererId").orEmpty()
        assumeTrue("A physical renderer must be explicitly selected", id.isNotBlank())
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName == "com.linxyi.lsmusic.qa")
        ActivityScenario.launch(MainActivity::class.java).use {
            runBlocking { verifyLivePlaybackOnRenderer(id) }
        }
    }

    private suspend fun verifyLivePlaybackOnRenderer(id: String) = coroutineScope {
        withRegistry { controller, _ ->
            withTimeout(25_000) { controller.snapshot.first { state -> state.renderers.any { it.id == id } } }
            val previous = requireNotNull(controller.readPlaybackStatus(id))
            val path = previous.trackUri?.takeIf { it.isNotBlank() }?.let { URI(it).path }.orEmpty()
            val previousCast = Regex("/[0-9a-fA-F-]{36}/live\\.(wav|l16|m3u8)").matches(path)
            check(previous.transportState in setOf("STOPPED", "NO_MEDIA_PRESENT", "PAUSED_PLAYBACK") &&
                (path.isEmpty() || previousCast)) { "The selected renderer is in use" }
            val route = requireNotNull(controller.streamRoute(id))
            val args = InstrumentationRegistry.getArguments()
            val profile = requireNotNull(controller.systemAudioProfile(id, SystemAudioFormat.LPCM, args.getString("lowLatency") != "false"))
            reportPhysicalTest("Negotiated ${profile.mimeType}")
            val firstRead = CompletableDeferred<Unit>()
            val played = CompletableDeferred<Unit>()
            SystemAudioStreamServer(route.localAddress, InetAddress.getAllByName(route.rendererHost).toSet(), profile) {
                firstRead.complete(Unit)
            }.use { stream ->
                val start = SystemClock.elapsedRealtime()
                stream.start()
                val writer = launch(Dispatchers.Default) {
                    val samples = ShortArray(1920)
                    stream.hls?.let(::LiveAacEncoder).use { encoder ->
                        val pcm = if (encoder == null) profile.encode(samples, samples.size) else null
                        var nextFrame = SystemClock.elapsedRealtime()
                        while (isActive) {
                            if (encoder != null) encoder.encode(samples, samples.size) else stream.publish(requireNotNull(pcm))
                            nextFrame += 20
                            delay((nextFrame - SystemClock.elapsedRealtime()).coerceAtLeast(1))
                        }
                    }
                }
                try {
                    withTimeout(10_000) { while (stream.hls?.ready == false) delay(50) }
                    withContext(Dispatchers.Main) {
                        controller.playLiveAudio(id, stream.uri, profile, isCurrent = { writer.isActive },
                            onPlaying = { played.complete(Unit) },
                            onError = { played.completeExceptionally(AssertionError(it)) })
                    }
                    withTimeout(25_000) { played.await(); firstRead.await() }
                    reportPhysicalTest("Play accepted and audio requested after ${SystemClock.elapsedRealtime() - start} ms")
                    val hls = stream.hls
                    if (hls != null) {
                        val first = stream.lastSegmentServed
                        withTimeout(20_000) { while (stream.lastSegmentServed < first + 8) delay(200) }
                        assertEquals(stream.uri, controller.readPlaybackStatus(id)?.trackUri)
                        assertTrue(hls.segmentCount - 1 - stream.lastSegmentServed in 0L..4L)
                        reportPhysicalTest("Native AAC live segments $first through ${stream.lastSegmentServed} received")
                    } else {
                        var first = 0L
                        var position = 0L
                        withTimeout(70_000) {
                            while (first == 0L || position < first + 3000) {
                                delay(1000)
                                val status = controller.readPlaybackStatus(id) ?: continue
                                if (status.trackUri != stream.uri) continue
                                position = LsMusicViewModel.parseTimeMs(status.position)
                                if (first == 0L) first = position
                            }
                        }
                        reportPhysicalTest("PCM playback advanced from $first to $position ms")
                    }
                } finally {
                    writer.cancel()
                    if (controller.readPlaybackStatus(id)?.trackUri == stream.uri) {
                        val stopped = CompletableDeferred<Unit>()
                        controller.stop(id, onComplete = { stopped.complete(Unit) },
                            onError = { stopped.completeExceptionally(AssertionError(it)) })
                        withTimeout(10_000) { stopped.await() }
                    }
                }
            }
        }
    }

    private fun reportPhysicalTest(message: String) {
        InstrumentationRegistry.getInstrumentation().sendStatus(2, Bundle().apply { putString("stream", "\n$message\n") })
    }

    private suspend fun withRegistry(block: suspend (DlnaController, Registry) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val connectedService = CompletableDeferred<UpnpService>()
        val binding = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                connectedService.complete((binder as LsUpnpService.LocalBinder).upnp)
            }

            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        val controller = withContext(Dispatchers.Main) { DlnaController(context) }
        val bound = context.bindService(Intent(context, LsUpnpService::class.java), binding, Context.BIND_AUTO_CREATE)
        try {
            assertTrue(bound)
            val registry = withTimeout(10_000L) { connectedService.await().registry }
            block(controller, registry)
        } finally {
            if (bound) context.unbindService(binding)
            withContext(Dispatchers.Main) { controller.close() }
        }
    }

    @Test
    fun browseUsesTheNewControlPortAdvertisedByTheSameServer() = runBlocking {
        withRegistry { controller, registry ->
            val udn = UDN.valueOf("uuid:${UUID.randomUUID()}")
            LoopbackHttpServer().use { first ->
                LoopbackHttpServer().use { second ->
                    first.response = browseResponse("Original album")
                    second.response = browseResponse("Recovered album")
                    registry.addDevice(mediaServer(udn, first.url))
                    withTimeout(10_000L) { controller.snapshot.first { it.serverLocations[udn.identifierString] == first.url } }
                    assertEquals("Original album", controller.browse(udn.identifierString, "0").single().title)

                    first.response = null
                    val replacement = mediaServer(udn, second.url)
                    assertFalse(registry.update(replacement.identity))
                    registry.addDevice(replacement)
                    withTimeout(10_000L) { controller.snapshot.first { it.serverLocations[udn.identifierString] == second.url } }

                    assertEquals("Recovered album", controller.browse(udn.identifierString, "0").single().title)
                }
            }
        }
    }

    private fun mediaServer(udn: UDN, location: String): RemoteDevice {
        val arguments = arrayOf(
            ActionArgument<RemoteService>("ObjectID", "Text", IN),
            ActionArgument("BrowseFlag", "Text", IN),
            ActionArgument("Filter", "Text", IN),
            ActionArgument("StartingIndex", "Count", IN),
            ActionArgument("RequestedCount", "Count", IN),
            ActionArgument("SortCriteria", "Text", IN),
            ActionArgument("Result", "Text", OUT),
            ActionArgument("NumberReturned", "Count", OUT),
            ActionArgument("TotalMatches", "Count", OUT),
            ActionArgument("UpdateID", "Count", OUT),
        )
        val service = RemoteService(
            UDAServiceType("ContentDirectory"),
            UDAServiceId("ContentDirectory"),
            URI("/content.xml"),
            URI("/content"),
            URI("/events"),
            arrayOf(Action("Browse", arguments)),
            arrayOf(
                StateVariable("Text", StateVariableTypeDetails(StringDatatype())),
                StateVariable("Count", StateVariableTypeDetails(UnsignedIntegerFourBytesDatatype())),
            ),
        )
        return RemoteDevice(
            RemoteDeviceIdentity(udn, 900, URL(location), null, null),
            UDADeviceType("MediaServer", 1),
            DeviceDetails("Test media server"),
            service,
        )
    }

    private fun browseResponse(title: String): HttpResponse {
        val didl = """
            <DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/"
                xmlns:dc="http://purl.org/dc/elements/1.1/"
                xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">
              <container id="album" parentID="0" restricted="1">
                <dc:title>$title</dc:title><upnp:class>object.container.album.musicAlbum</upnp:class>
              </container>
            </DIDL-Lite>
        """.trimIndent().replace("<", "&lt;").replace(">", "&gt;")
        val body = """
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
              <s:Body>
                <u:BrowseResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
                  <Result>$didl</Result><NumberReturned>1</NumberReturned><TotalMatches>1</TotalMatches><UpdateID>0</UpdateID>
                </u:BrowseResponse>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        return HttpResponse(200, "text/xml; charset=utf-8", body.toByteArray(Charsets.UTF_8))
    }

    private data class HttpResponse(val status: Int, val contentType: String, val body: ByteArray)

    private class LoopbackHttpServer : AutoCloseable {
        private val listener = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val url = "http://127.0.0.1:${listener.localPort}/${UUID.randomUUID()}"
        val requestCount = AtomicInteger()
        @Volatile var response: HttpResponse? = null
        @Volatile var soapResponse: ((String, String) -> HttpResponse)? = null

        private val worker = thread(name = "DLNA test HTTP", isDaemon = true) {
            while (!listener.isClosed) {
                val client = try {
                    listener.accept()
                } catch (_: SocketException) {
                    return@thread
                }
                client.use(::respond)
            }
        }

        private fun respond(client: Socket) {
            client.soTimeout = 3_000
            val reader = client.getInputStream().bufferedReader(Charsets.US_ASCII)
            if (reader.readLine() == null) return
            var contentLength = 0
            var action = ""
            while (true) {
                val header = reader.readLine().orEmpty()
                if (header.isEmpty()) break
                if (header.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = header.substringAfter(':').trim().toInt()
                }
                if (header.startsWith("SOAPAction:", ignoreCase = true)) action = header.substringAfter('#').trim().trim('"')
            }
            val body = buildString {
                repeat(contentLength) {
                    val byte = reader.read()
                    if (byte == -1) return
                    append(byte.toChar())
                }
            }
            requestCount.incrementAndGet()
            val answer = soapResponse?.invoke(action, body) ?: response ?: return
            val statusText = if (answer.status == 200) "OK" else "Not Found"
            client.getOutputStream().apply {
                write((
                    "HTTP/1.1 ${answer.status} $statusText\r\n" +
                        "Content-Type: ${answer.contentType}\r\n" +
                        "Content-Length: ${answer.body.size}\r\n" +
                        "Connection: close\r\n\r\n"
                    ).toByteArray(Charsets.US_ASCII))
                write(answer.body)
                flush()
            }
        }

        override fun close() {
            listener.close()
            worker.join(3_000)
        }
    }
}
