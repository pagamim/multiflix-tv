package com.application.multiflix.core.network

import com.application.multiflix.i18n.l
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.io.IOException

const val APP_USER_AGENT = "MultiFlixTV/1.0 (Android TV; personal client)"
const val MAX_HTML_BYTES = 3 * 1024 * 1024

/** Reads a response body with a hard byte limit so a bad server cannot exhaust memory. */
fun readLimitedText(body: ResponseBody, maxBytes: Int = MAX_HTML_BYTES): String {
    val input = body.byteStream()
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    input.use { stream ->
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException(l("Resposta maior que o limite de ${maxBytes / 1024} KB.", "Response is larger than the ${maxBytes / 1024} KB limit."))
            }
            output.write(buffer, 0, read)
        }
    }
    return output.toString(Charsets.UTF_8.name())
}
