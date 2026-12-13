package com.linxyi.lsmusic

import com.linxyi.lsmusic.playback.cast.SystemAudioFormat
import com.linxyi.lsmusic.playback.cast.LiveAacPlaylist
import com.linxyi.lsmusic.playback.cast.SystemAudioStreamProfile
import com.linxyi.lsmusic.playback.cast.SystemAudioStreamServer
import com.linxyi.lsmusic.playback.cast.selectSystemAudioProfile
import java.io.DataInputStream
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemAudioStreamTest {
    private val address = InetAddress.getByName("127.0.0.1")
    private val samples = shortArrayOf(0x1234, -2, 0x5678, Short.MIN_VALUE)

    @Test fun stereoSamplesUseNetworkOrderForLpcmAndLittleEndianForWav() {
        assertArrayEquals(byteArrayOf(0x12, 0x34, -1, -2, 0x56, 0x78, -128, 0), SystemAudioStreamProfile.LPCM.encode(samples, 4))
        assertArrayEquals(byteArrayOf(0x34, 0x12, -2, -1), SystemAudioStreamProfile.WAV.encode(samples, 2))
        val header = SystemAudioStreamProfile.WAV.streamHeader()
        val fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVEfmt ", String(header, 8, 8, Charsets.US_ASCII))
        assertEquals("data", String(header, 36, 4, Charsets.US_ASCII))
        assertEquals(-1, fields.getInt(4))
        assertEquals(1, fields.getShort(20).toInt())
        assertEquals(2, fields.getShort(22).toInt())
        assertEquals(48_000, fields.getInt(24))
        assertEquals(192_000, fields.getInt(28))
        assertEquals(16, fields.getShort(34).toInt())
        assertEquals(-1, fields.getInt(40))
    }

    @Test fun rendererCapabilitiesSelectThePreferredCompatiblePcmRepresentation() {
        val wavSink = "http-get:*:audio/mpeg:DLNA.ORG_PN=MP3,http-get:*:audio/x-wav:DLNA.ORG_PN=WAV;DLNA.ORG_OP=01"
        val lpcm = "HTTP-GET:*:AUDIO/L16; channels=2; rate=48000:*"
        assertEquals(SystemAudioStreamProfile.X_WAV, selectSystemAudioProfile(SystemAudioFormat.LPCM, wavSink))
        assertEquals(SystemAudioStreamProfile.HLS_AAC, selectSystemAudioProfile(SystemAudioFormat.LPCM,
            "$wavSink,http-get:*:audio/aac:DLNA.ORG_PN=AAC", lowLatency = true))
        assertEquals(SystemAudioStreamProfile.X_WAV, selectSystemAudioProfile(SystemAudioFormat.LPCM, wavSink, lowLatency = true))
        assertEquals(SystemAudioStreamProfile.X_WAV, selectSystemAudioProfile(SystemAudioFormat.LPCM,
            "http-get:*:audio/x-wav;rate=48000:*", lowLatency = true))
        assertEquals(SystemAudioStreamProfile.LPCM, selectSystemAudioProfile(SystemAudioFormat.LPCM, "http-get:*:*:*", lowLatency = true))
        assertEquals(SystemAudioStreamProfile.X_WAV, selectSystemAudioProfile(SystemAudioFormat.WAV, "$wavSink,$lpcm"))
        assertEquals(SystemAudioStreamProfile.LPCM, selectSystemAudioProfile(SystemAudioFormat.LPCM, "$wavSink,$lpcm"))
        assertEquals(SystemAudioStreamProfile.X_WAV, selectSystemAudioProfile(SystemAudioFormat.LPCM, "$wavSink,${lpcm.replace("48000", "44100")}"))
        assertNull(selectSystemAudioProfile(SystemAudioFormat.WAV, "rtsp-rtp-udp:*:audio/x-wav:*,http-get:*:audio/L16;channels=1:*"))
        for (unknown in listOf(null, "", "*", "http-get:*:*:*", "http-get:*:audio/*:*")) {
            assertEquals(SystemAudioStreamProfile.WAV, selectSystemAudioProfile(SystemAudioFormat.WAV, unknown))
            assertEquals(SystemAudioStreamProfile.LPCM, selectSystemAudioProfile(SystemAudioFormat.LPCM, unknown))
        }
    }

    @Test fun finiteWavHasMatchingRiffAndDataLengthsWithinSigned32BitSizes() {
        val profile = SystemAudioStreamProfile.X_WAV
        val header = ByteBuffer.wrap(profile.streamHeader()).order(ByteOrder.LITTLE_ENDIAN)
        val length = requireNotNull(profile.contentLength)
        assertEquals(3L * 3600 * 192_000 + 44, length)
        assertEquals(length - 8, header.getInt(4).toLong())
        assertEquals(length - 44, header.getInt(40).toLong())
        assertArrayEquals(byteArrayOf(0x34, 0x12, -2, -1), profile.encode(samples, 2))
    }

    @Test fun livePlaylistStartsWithCompleteSegmentsAndKeepsOnlyRecentAudio() {
        val playlist = LiveAacPlaylist()
        val unit = byteArrayOf(0x32, 0x12)
        repeat(4 * 47 - 1) { playlist.append(unit) }
        assertNull(playlist.playlist())
        playlist.append(unit)
        val initial = requireNotNull(playlist.playlist()).decodeToString()
        assertTrue(initial.contains("#EXT-X-MEDIA-SEQUENCE:0\n"))
        assertEquals(listOf("0.aac", "1.aac", "2.aac", "3.aac"), initial.lines().filter { it.endsWith(".aac") })
        val segment = requireNotNull(playlist.segment(1))
        val tagEnd = 10 + segment[9].toInt()
        assertEquals("ID3", String(segment, 0, 3, Charsets.US_ASCII))
        assertEquals("PRIV", String(segment, 10, 4, Charsets.US_ASCII))
        assertEquals("com.apple.streaming.transportStreamTimestamp", String(segment, 20, tagEnd - 29, Charsets.US_ASCII))
        assertEquals(47L * 1920, ByteBuffer.wrap(segment, tagEnd - 8, 8).long)
        assertArrayEquals(byteArrayOf(-1, -15, 0x4c, -128, 1, 0x3f, -4), segment.copyOfRange(tagEnd, tagEnd + 7))
        assertArrayEquals(unit, segment.copyOfRange(tagEnd + 7, tagEnd + 9))
        assertEquals(tagEnd + 47 * 9, segment.size)
        repeat(7 * 47) { playlist.append(unit) }
        assertNull(playlist.segment(0))
        assertArrayEquals(segment, playlist.segment(1))
        assertTrue(requireNotNull(playlist.playlist()).decodeToString().contains("#EXT-X-MEDIA-SEQUENCE:7\n"))
    }

    @Test fun playlistAndRangeProbesOnlyReportStreamingAfterACompleteAudioSegment() {
        val receiving = CountDownLatch(1)
        SystemAudioStreamServer(address, setOf(address), SystemAudioStreamProfile.HLS_AAC) { receiving.countDown() }.use { server ->
            server.start()
            val uri = URI(server.uri)
            val hls = requireNotNull(server.hls)
            fun response(path: String, method: String = "GET", range: String? = null): Pair<String, ByteArray> =
                request(uri, method, path, range).use { socket ->
                    val input = DataInputStream(socket.getInputStream())
                    readHeaders(input) to input.readBytes()
                }
            assertTrue(response(uri.path).first.startsWith("HTTP/1.1 503"))
            repeat(4 * 47) { hls.append(byteArrayOf(1, 2, 3)) }
            val playlist = response(uri.path)
            assertTrue(playlist.first.contains("Content-Type: application/vnd.apple.mpegurl\r\n"))
            assertTrue(playlist.second.decodeToString().contains("3.aac\n"))
            val segment = uri.resolve("3.aac").path
            val size = requireNotNull(hls.segment(3)).size
            assertTrue(response(segment, "HEAD").second.isEmpty())
            assertTrue(response(segment, range = "bytes=-2").first.contains("Content-Range: bytes ${size - 2}-${size - 1}/$size"))
            assertEquals(1L, receiving.count)
            assertTrue(response(segment, range = "bytes=$size-").first.startsWith("HTTP/1.1 416"))
            assertTrue(response("/3.aac").first.startsWith("HTTP/1.1 404"))
            assertArrayEquals(hls.segment(3), response(segment).second)
            assertTrue(receiving.await(2, TimeUnit.SECONDS))
        }
    }

    @Test fun splitHlsReadsRefreshTimeoutOnlyWhenANewerSegmentIsFullyCovered() {
        val nowMs = AtomicLong()
        val starts = AtomicInteger()
        SystemAudioStreamServer(
            address,
            setOf(address),
            SystemAudioStreamProfile.HLS_AAC,
            nanoTime = { TimeUnit.MILLISECONDS.toNanos(nowMs.get()) },
            onFirstAudioWrite = { starts.incrementAndGet() },
        ).use { server ->
            server.start()
            val uri = URI(server.uri)
            val hls = requireNotNull(server.hls)
            repeat(4 * LiveAacPlaylist.FRAMES_PER_SEGMENT) { hls.append(byteArrayOf(1, 2, 3)) }
            val bytes = requireNotNull(hls.segment(1))
            val half = bytes.size / 2

            fun read(file: String, range: String? = null, method: String = "GET"): ByteArray =
                request(uri, method, uri.resolve(file).path, range).use { socket ->
                    val input = DataInputStream(socket.getInputStream())
                    val status = if (range == null) "200" else "206"
                    assertTrue(readHeaders(input).startsWith("HTTP/1.1 $status"))
                    input.readBytes()
                }

            nowMs.set(12_000)
            read("live.m3u8")
            assertTrue(read("1.aac", method = "HEAD").isEmpty())
            read("0.aac", "bytes=0-$half")
            repeat(3) {
                // The sum exceeds the segment size, but all three reads cover the same suffix.
                assertArrayEquals(bytes.copyOfRange(half, bytes.size), read("1.aac", "bytes=$half-"))
            }
            read("1.aac", "bytes=0-${half - 2}")
            read("1.aac", "bytes=${half - 1}-${half - 1}", method = "HEAD")
            assertEquals(-1L, server.lastSegmentServed)
            assertEquals(0, starts.get())
            assertEquals(12_000L, server.millisSinceLastWrite)

            // An overlapping GET fills the final one-byte hole.
            read("1.aac", "bytes=${half - 2}-$half")
            assertEquals(1L, server.lastSegmentServed)
            assertEquals(1, starts.get())
            assertEquals(0L, server.millisSinceLastWrite)

            nowMs.set(33_000)
            read("1.aac")
            read("0.aac", "bytes=${half + 1}-")
            read("2.aac", "bytes=0-${half - 1}")
            assertEquals(1L, server.lastSegmentServed)
            assertEquals(21_000L, server.millisSinceLastWrite)
            read("2.aac", "bytes=$half-")
            assertEquals(2L, server.lastSegmentServed)
            assertEquals(0L, server.millisSinceLastWrite)
            assertEquals(1, starts.get())
        }
    }

    @Test fun rendererCanProbeAndReopenPcmRepresentationsAtTheLiveEdge() = runBlocking {
        for (format in SystemAudioStreamProfile.entries.filter { it != SystemAudioStreamProfile.HLS_AAC }) {
            val receiving = CountDownLatch(1)
            SystemAudioStreamServer(address, setOf(address), format) { receiving.countDown() }.use { server ->
                server.start()
                val uri = URI(server.uri)
                val head = request(uri, "HEAD").use { it.getInputStream().readBytes().toString(Charsets.US_ASCII) }
                assertTrue(head.endsWith("\r\n\r\n"))
                assertTrue(head.contains("Content-Type: ${format.mimeType}\r\n"))
                assertTrue(head.contains("contentFeatures.dlna.org: ${format.contentFeatures}\r\n"))
                val total = format.contentLength
                if (total == null) assertFalse(head.contains("Content-Length:"))
                else assertTrue(head.contains("Content-Length: $total\r\n"))

                val audio = format.encode(samples, samples.size)
                val publisher = launch(Dispatchers.Default) {
                    while (isActive) {
                        server.publish(audio)
                        delay(10)
                    }
                }
                try {
                    val expected = format.streamHeader() + audio
                    request(uri, "GET", range = "bytes=0-1").use { socket ->
                        val input = DataInputStream(socket.getInputStream())
                        val headers = readHeaders(input)
                        assertTrue(headers.startsWith("HTTP/1.1 206"))
                        assertTrue(headers.contains("Content-Range: bytes 0-1/${total ?: "*"}\r\n"))
                        assertArrayEquals(expected.copyOf(2), input.readBytes())
                    }
                    assertEquals(1L, receiving.count)
                    repeat(2) {
                        request(uri, "GET", range = "bytes=0-").use { socket ->
                            val input = DataInputStream(socket.getInputStream())
                            val headers = readHeaders(input)
                            if (total == null) assertTrue(headers.startsWith("HTTP/1.1 200"))
                            else {
                                assertTrue(headers.startsWith("HTTP/1.1 206"))
                                assertTrue(headers.contains("Content-Range: bytes 0-${total - 1}/$total\r\n"))
                            }
                            assertArrayEquals(expected, ByteArray(expected.size).also(input::readFully))
                        }
                    }
                    assertTrue(receiving.await(2, TimeUnit.SECONDS))
                } finally {
                    publisher.cancel()
                }
            }
        }
    }

    @Test fun streamRejectsOtherPathsSeekingAndOtherPeers() {
        val server = SystemAudioStreamServer(address, setOf(address), SystemAudioStreamProfile.LPCM)
        val uri = URI(server.uri)
        server.use {
            it.start()
            fun status(path: String = uri.path, range: String? = null): String =
                request(uri, "GET", path, range).use { socket -> socket.getInputStream().bufferedReader().readLine() }
            assertEquals("HTTP/1.1 404 Not Found", status("/"))
            assertEquals("HTTP/1.1 416 Range Not Satisfiable", status(range = "bytes=200-"))
        }
        SystemAudioStreamServer(address, emptySet(), SystemAudioStreamProfile.WAV).use {
            it.start()
            Socket(address, URI(it.uri).port).use { socket ->
                socket.soTimeout = 3_000
                assertEquals(-1, socket.getInputStream().read())
            }
        }
    }

    private fun request(uri: URI, method: String, path: String = uri.path, range: String? = null): Socket =
        Socket(address, uri.port).apply {
            soTimeout = 3_000
            val header = range?.let { "Range: $it\r\n" }.orEmpty()
            getOutputStream().write("$method $path HTTP/1.1\r\nHost: ${uri.authority}\r\n$header\r\n".toByteArray())
        }

    private fun readHeaders(input: DataInputStream): String = buildString {
        while (!endsWith("\r\n\r\n")) append(input.readUnsignedByte().toChar())
    }
}
