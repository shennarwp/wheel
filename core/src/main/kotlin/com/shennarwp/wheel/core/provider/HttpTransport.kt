package com.shennarwp.wheel.core.provider

import java.net.HttpURLConnection
import java.net.URI

data class HttpRequest(
    val url: String,
    val method: String,
    val headers: Map<String, String>,
    val body: String?,
)

data class HttpResponse(
    val statusCode: Int,
    val body: String,
)

fun interface HttpTransport {
    fun execute(request: HttpRequest): HttpResponse
}

object UrlConnectionHttpTransport : HttpTransport {
    override fun execute(request: HttpRequest): HttpResponse {
        val connection = URI(request.url).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = request.method
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            for ((name, value) in request.headers) {
                connection.setRequestProperty(name, value)
            }
            if (request.body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(request.body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return HttpResponse(status, body)
        } finally {
            connection.disconnect()
        }
    }
}
