package com.spofy.app.data.remote

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import okhttp3.Request as OkHttpRequest

/**
 * OkHttp-backed Downloader for NewPipeExtractor (YouTube Music / InnerTube).
 */
class NewPipeDownloaderImpl(
    private val client: OkHttpClient
) : Downloader() {

    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val dataToSend = request.dataToSend()

        val reqBuilder = OkHttpRequest.Builder()
            .url(request.url())
            .header("User-Agent", USER_AGENT)

        request.headers().forEach { (headerName, headerValues) ->
            reqBuilder.removeHeader(headerName)
            headerValues.forEach { value ->
                reqBuilder.addHeader(headerName, value)
            }
        }

        val requestBody = if (dataToSend != null) {
            dataToSend.toRequestBody(null)
        } else if (httpMethod.equals("POST", ignoreCase = true)) {
            ByteArray(0).toRequestBody(null)
        } else {
            null
        }

        reqBuilder.method(httpMethod, requestBody)

        client.newCall(reqBuilder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("RATE_LIMIT_429", request.url())
            }
            val bodyString = response.body?.let { body ->
                if (body.contentLength() > MAX_RESPONSE_BYTES.toLong()) {
                    throw java.io.IOException("Respons server terlalu besar")
                }
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                body.byteStream().use { input ->
                    while (true) {
                        val r = input.read(buf, 0, minOf(buf.size, MAX_RESPONSE_BYTES - total + 1))
                        if (r == -1) break
                        total += r
                        if (total > MAX_RESPONSE_BYTES) {
                            throw java.io.IOException("Respons server terlalu besar")
                        }
                        out.write(buf, 0, r)
                    }
                }
                val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
                out.toString(charset.name())
            }.orEmpty()
            if (shouldThrowRateLimitForBody(bodyString)) {
                throw ReCaptchaException("LOGIN_REQUIRED_OR_RATE_LIMIT", request.url())
            }
            val latestUrl = response.request.url.toString()
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                bodyString,
                latestUrl
            )
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
        private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024

        internal fun shouldThrowRateLimitForBody(bodyString: String): Boolean {
            val isBotGate = bodyString.contains("Sign in to confirm you're not a bot", ignoreCase = true) ||
                bodyString.contains("Sign in to confirm you\\u0027re not a bot", ignoreCase = true) ||
                bodyString.contains("confirm you are not a bot", ignoreCase = true)
            if (isBotGate) return true
            val isAgeGate = bodyString.contains("confirm your age", ignoreCase = true) ||
                bodyString.contains("inappropriate for some users", ignoreCase = true) ||
                bodyString.contains("AGE_VERIFICATION", ignoreCase = true)
            val hasLoginRequired = bodyString.contains("\"status\":\"LOGIN_REQUIRED\"") ||
                bodyString.contains("\"status\": \"LOGIN_REQUIRED\"")
            return hasLoginRequired && !isAgeGate
        }
    }
}
