package com.linxyi.lsmusic.playback.cast

import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.BitSet
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** A session lives on the interface that discovered the renderer. Only that renderer can pull it. */
internal class SystemAudioStreamServer(
    localAddress: InetAddress,
    private val rendererAddresses: Set<InetAddress>,
    private val format: SystemAudioStreamProfile,
    private val nanoTime: () -> Long = System::nanoTime,
    private val onFirstAudioWrite: (String) -> Unit = {},
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val listener = ServerSocket(0, MAX_CLIENTS, localAddress)
    private val clients = mutableSetOf<Socket>()
    private val directory = "/${UUID.randomUUID()}/"
    private val path = "${directory}live.${format.extension}"
    val uri: String = URI("http", null, localAddress.hostAddress, listener.localPort, path, null, null).toASCIIString()
    private val audio = MutableSharedFlow<ByteArray>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    @Volatile private var lastWriteNanos = nanoTime()
    private val streaming = AtomicBoolean()
    val hls = if (format == SystemAudioStreamProfile.HLS_AAC) LiveAacPlaylist() else null
    private val partialSegments = mutableMapOf<Long, BitSet>()
    @Volatile var lastSegmentServed = -1L
        private set
    @Volatile var finishedFiniteStream = false
        private set

    val millisSinceLastWrite: Long
        get() = TimeUnit.NANOSECONDS.toMillis(nanoTime() - lastWriteNanos)

    fun start() {
        scope.launch {
            try {
                while (isActive) {
                    val socket = listener.accept()
                    val accepted = synchronized(clients) {
                        !listener.isClosed && socket.inetAddress in rendererAddresses &&
                            clients.size < MAX_CLIENTS && clients.add(socket)
                    }
                    if (accepted) launch { serve(socket) } else socket.close()
                }
            } catch (_: IOException) {
                // Closing the listener releases accept(). A lost interface also expires the session.
            }
        }
    }

    fun publish(bytes: ByteArray) {
        audio.tryEmit(bytes)
    }

    private suspend fun serve(socket: Socket) {
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 3_000
            socket.sendBufferSize = 32 * 1024
            val input = socket.getInputStream().buffered()
            // Bound the entire header, including unterminated request lines.
            val header = StringBuilder()
            while (header.length < 8192 && !header.endsWith("\r\n\r\n")) {
                val byte = input.read()
                if (byte < 0) return
                header.append(byte.toChar())
            }
            val lines = header.toString().split("\r\n")
            val request = lines.first().split(' ')
            val output = socket.getOutputStream()
            val range = lines.firstOrNull { it.startsWith("Range:", true) }?.substringAfter(':')?.trim()?.lowercase()
            if (hls != null && header.endsWith("\r\n\r\n") && request.size == 3 && request[0] in listOf("GET", "HEAD")) {
                serveHls(hls, output, request[0], request[1], range)
                return
            }
            val prefixEnd = range?.takeIf { it.startsWith("bytes=0-") }?.substringAfter('-')
                ?.toLongOrNull()?.takeIf { it in 0 until Long.MAX_VALUE }
            val total = format.contentLength
            val length = prefixEnd?.let { minOf(it + 1, total ?: Long.MAX_VALUE) } ?: total
            val status = when {
                !header.endsWith("\r\n\r\n") || request.size != 3 -> "400 Bad Request"
                request[1] != path -> "404 Not Found"
                request[0] != "HEAD" && request[0] != "GET" -> "405 Method Not Allowed"
                range != null && range != "bytes=0-" && prefixEnd == null -> "416 Range Not Satisfiable"
                lines.any { it.startsWith("TimeSeekRange.dlna.org:", true) } -> "406 Not Acceptable"
                range != null && length != null -> "206 Partial Content"
                else -> "200 OK"
            }
            if (!status.startsWith('2')) {
                val unsatisfied = if (status.startsWith("416") && total != null) "Content-Range: bytes */$total\r\n" else ""
                output.write("HTTP/1.1 $status\r\n${unsatisfied}Content-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                return
            }
            val rangeHeaders = buildString {
                if (status.startsWith("206") && length != null) append("Content-Range: bytes 0-${length - 1}/${total ?: "*"}\r\n")
                if (length != null) append("Content-Length: $length\r\n")
            }
            val headers = "HTTP/1.1 $status\r\n${rangeHeaders}Content-Type: ${format.mimeType}\r\n" +
                "contentFeatures.dlna.org: ${format.contentFeatures}\r\ntransferMode.dlna.org: Streaming\r\n" +
                "Accept-Ranges: none\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
            output.write(headers.toByteArray(Charsets.US_ASCII))
            if (request[0] == "HEAD") return
            // Some renderers read a finite prefix to identify the format before opening the live GET.
            var remaining = length ?: Long.MAX_VALUE
            fun write(bytes: ByteArray) {
                val count = minOf(remaining, bytes.size.toLong()).toInt()
                output.write(bytes, 0, count)
                remaining -= count
            }
            write(format.streamHeader())
            if (remaining == 0L) return
            val fullStream = prefixEnd == null || length == total
            audio.first { frame ->
                write(frame)
                lastWriteNanos = nanoTime()
                if (fullStream) {
                    finishedFiniteStream = total != null && remaining == 0L
                    if (streaming.compareAndSet(false, true)) onFirstAudioWrite(uri)
                }
                remaining == 0L
            }
        } catch (_: IOException) {
            // Renderers can probe, disconnect, and reopen the same URI at the live edge.
        } finally {
            synchronized(clients) { clients.remove(socket) }
            socket.close()
        }
    }

    private fun serveHls(playlist: LiveAacPlaylist, output: OutputStream, method: String, target: String, range: String?) {
        val sequence = target.takeIf { it.startsWith(directory) && it.endsWith(".aac") }
            ?.removePrefix(directory)?.removeSuffix(".aac")?.toLongOrNull()?.takeIf { it >= 0 && target == "$directory$it.aac" }
        val bytes = if (target == path) playlist.playlist() else sequence?.let(playlist::segment)
        if (bytes == null) {
            val status = if (target == path) "503 Service Unavailable" else "404 Not Found"
            output.write("HTTP/1.1 $status\r\nCache-Control: no-store\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            return
        }
        val bounds = if (range == null) bytes.indices else resourceRange(range, bytes.size)
        if (bounds == null) {
            output.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */${bytes.size}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            return
        }
        val length = bounds.last - bounds.first + 1
        val headers = buildString {
            append(if (range == null) "HTTP/1.1 200 OK\r\n" else "HTTP/1.1 206 Partial Content\r\n")
            if (range != null) append("Content-Range: bytes ${bounds.first}-${bounds.last}/${bytes.size}\r\n")
            append("Content-Type: ").append(if (sequence == null) format.mimeType else "audio/aac").append("\r\n")
            append("Content-Length: $length\r\nAccept-Ranges: bytes\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.US_ASCII))
        if (method == "HEAD") return
        output.write(bytes, bounds.first, length)
        if (sequence != null) recordSegmentWrite(playlist, sequence, bounds, bytes.size)
    }

    // A renderer can fetch one segment over several connections. Count each byte
    // only once and only after the corresponding write has succeeded.
    private fun recordSegmentWrite(playlist: LiveAacPlaylist, sequence: Long, bounds: IntRange, size: Int) {
        synchronized(partialSegments) {
            if (sequence <= lastSegmentServed || playlist.segment(sequence) == null) return
            partialSegments.keys.removeAll { playlist.segment(it) == null }
            if (bounds.first != 0 || bounds.last != size - 1) {
                val coverage = partialSegments.getOrPut(sequence) { BitSet(size) }
                coverage.set(bounds.first, bounds.last + 1)
                if (coverage.nextClearBit(0) < size) return
            }
            partialSegments.keys.removeAll { it <= sequence }
            lastWriteNanos = nanoTime()
            lastSegmentServed = sequence
        }
        if (streaming.compareAndSet(false, true)) onFirstAudioWrite(uri)
    }

    private fun resourceRange(range: String, size: Int): IntRange? {
        val match = BYTE_RANGE.matchEntire(range) ?: return null
        val (start, end) = match.destructured
        if (start.isEmpty()) {
            val suffix = end.toLongOrNull()?.takeIf { it > 0 } ?: return null
            return (size - suffix.coerceAtMost(size.toLong()).toInt()) until size
        }
        val first = start.toIntOrNull()?.takeIf { it < size } ?: return null
        val last = if (end.isEmpty()) size - 1 else end.toLongOrNull()?.coerceAtMost((size - 1).toLong())?.toInt() ?: return null
        return (first..last).takeUnless { it.isEmpty() }
    }

    override fun close() {
        listener.close()
        synchronized(clients) {
            clients.forEach { it.close() }
            clients.clear()
        }
        scope.cancel()
    }

    private companion object {
        const val MAX_CLIENTS = 4
        val BYTE_RANGE = Regex("""bytes=(\d*)-(\d*)""")
    }
}
