package com.diabb.precioustracker.shared.protocol

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

object GzipCodec {
    private const val BUFFER_SIZE = 8 * 1024

    fun compress(bytes: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { gzip ->
            gzip.write(bytes)
        }
        return output.toByteArray()
    }

    fun decompressBounded(input: InputStream, maxBytes: Int = WearProtocol.MAX_TRANSFER_BYTES): ByteArray? {
        if (maxBytes < 0) return null
        return try {
            GZIPInputStream(input).use { gzip ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(BUFFER_SIZE)
                var total = 0
                while (true) {
                    val read = gzip.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) return null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        } catch (_: IOException) {
            null
        }
    }
}
