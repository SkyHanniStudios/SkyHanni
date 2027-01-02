package at.hannibal2.skyhanni.utils.api

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addAll
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration

/**
 * One API request in flight. Builds the request for [path], keeps the response, and lists both for error logging.
 * [requestBody] is only sent for an [ApiStaticPostPath].
 */
internal class ApiIntentionContext(
    val path: ApiStaticPath,
    private val requestBody: String? = null,
    private val timeout: Duration = ApiInternalUtils.requestTimeout,
) {
    // TODO I'm gonna come back to this, because we're doing this setup a lot all over the place. -Dae
    private val request: HttpRequest = HttpRequest.newBuilder(URI.create(path.url))
        .header("User-Agent", SkyHanniMod.userAgent)
        .header("Pragma", "no-cache")
        .header("Cache-Control", "no-cache")
        .header("Accept-Encoding", "gzip")
        .apply {
            if (path is ApiStaticPostPath && requestBody != null) {
                header("Content-Type", path.contentType)
                POST(HttpRequest.BodyPublishers.ofString(requestBody))
            }
        }
        .build()

    private var response: HttpResponse<InputStream>? = null

    /** Returns once the whole body has arrived, so that [timeout] covers the download and not only the headers. */
    fun send(client: HttpClient): HttpResponse<InputStream> {
        val future = client.sendAsync<InputStream>(request) {
            HttpResponse.BodySubscribers.mapping(HttpResponse.BodySubscribers.ofByteArray()) { bytes -> bytes.inputStream() }
        }
        return try {
            future.get(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS).also { response = it }
        } catch (e: TimeoutException) {
            future.cancel(true)
            throw IOException("Request timed out after $timeout", e)
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
    }

    /**
     * Collects "interesting" fields related to an API request, for use in error logging.
     * This includes the API name, URL, request method, response headers, status, and any post body content.
     * Feel free to add more fields as you need them.
     *
     * @return A [List] of pairs where each pair contains a field name and its corresponding value.
     */
    fun collectInterestingFields(): List<Pair<String, Any?>> = buildList {
        addAll(
            "api name" to path.apiName,
            "url" to path.url,
            "request method" to request.method(),
        )
        response?.let { resp ->
            add("response headers" to resp.headers().map().entries.joinToString { "${it.key}: ${it.value.joinToString()}" })
            add("response status code" to resp.statusCode().toString())
        }
        requestBody?.let { body ->
            addAll(
                "post body" to body,
                "content mime type" to (request.headers().firstValue("Content-Type").getOrNull() ?: "unknown"),
            )
        }
    }
}
