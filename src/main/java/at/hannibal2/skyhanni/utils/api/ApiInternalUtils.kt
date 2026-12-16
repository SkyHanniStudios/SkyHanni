package at.hannibal2.skyhanni.utils.api

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.test.command.ErrorManager
import com.google.gson.JsonElement
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.ProxySelector
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.zip.GZIPInputStream
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Suppress("InjectDispatcher")
object ApiInternalUtils {
    private val debugConfig get() = SkyHanniMod.feature.dev.debug
    val neverSilent get() = debugConfig.apiUtilsNeverSilent

    private val successCodes = 200..299
    private val connectTimeout = 10.seconds
    internal val requestTimeout = 30.seconds

    /** Binary downloads are whole repository archives, which take far longer than a single API call. */
    private val binaryRequestTimeout = 5.minutes

    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(connectTimeout.toJavaDuration())
        .followRedirects(HttpClient.Redirect.NORMAL)
        .apply { ProxySelector.getDefault()?.let { proxy(it) } }
        .build()

    /**
     * Driving logic for fetching a Binary response from the API.
     * @receiver The [ApiStaticPath] to fetch the Binary response from.
     * @param file The [File] to save the Binary response to.
     * @return A [BinaryApiResponse] containing the result of the request.
     */
    internal suspend fun ApiStaticPath.internalGetBinaryResponse(file: File): BinaryApiResponse = execute(
        request = buildRequest { timeout(binaryRequestTimeout.toJavaDuration()) },
        respond = ::BinaryApiResponse,
    ) { takeIfSuccessful()?.readBodyToFile(file) }

    /**
     * Driving logic for posting a JSON body to the API.
     * @receiver The [ApiStaticPostPath] to post the JSON body to.
     * @param jsonBody The JSON body to post as a String.
     * @return A [JsonApiResponse] containing the result of the request, with the response data as a [JsonElement].
     */
    internal suspend fun ApiStaticPostPath.internalPostJson(jsonBody: String): JsonApiResponse<JsonElement> = execute(
        request = buildPostRequest(jsonBody),
        respond = ::JsonApiResponse,
        requestBody = jsonBody,
    ) { readJsonResponse(JsonElement::class.java, failOnNoContentLength = failOnNoContentLength) }

    /**
     * Driving logic for fetching a JSON response from the API.
     * @param T The type of [JsonElement] expected in the response.
     * @receiver The [ApiStaticGetPath] to fetch the JSON response from.
     * @param type The class of [T] to parse the response body as.
     * @return A [JsonApiResponse] containing the result of the request.
     */
    @PublishedApi
    internal suspend fun <T : JsonElement> ApiStaticGetPath.internalGetJsonResponse(type: Class<T>): JsonApiResponse<T> = execute(
        request = buildGetRequest(),
        respond = ::JsonApiResponse,
    ) { readJsonResponse(type, tryForceGzip) }

    // <editor-fold desc="Client Execution Wrappers">
    /**
     * Generic method to execute an API request using the shared [httpClient].
     * Executes the given API intention and returns an [Res] (ApiResponse subtype).
     * If the request fails, the error is logged unless the intention is silent.
     * @param Res The type of ApiResponse expected (e.g., [BinaryApiResponse] or [JsonApiResponse]).
     * @param T The type of data expected in the ApiResponse (e.g., [Long] for Binary responses or [JsonElement] for JSON responses).
     * @receiver The [ApiStaticPath] to execute on the client.
     * @param request The [HttpRequest] for the API request.
     * @param respond Consumes the data and returns an ApiResponse of type [Res].
     * @param requestBody The body sent with the request, if any, used for error logging only.
     * @param read Reads the response body and returns data of type [T].
     * @return An ApiResponse of type [Res] containing the result of the request.
     */
    private suspend fun <Res : ApiResponse<T>, T> ApiStaticPath.execute(
        request: HttpRequest,
        respond: (Boolean, String, T?) -> Res,
        requestBody: String? = null,
        read: HttpResponse<InputStream>.() -> T?,
    ): Res = withContext(Dispatchers.IO) {
        val intention = ApiIntentionContext(request, this@execute, requestBody)
        var data: T? = null
        runCatching {
            val response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream())
            intention.response = response
            response.body().use { data = response.read() }
            val statusCode = response.statusCode()
            if (statusCode !in successCodes) throw IOException("Request failed with status code $statusCode")
            respond(true, "OK", data)
        }.getOrElse { e ->
            val message = e.message ?: "Request to $apiName failed"
            if (neverSilent || !silentError) ErrorManager.logErrorWithData(
                e,
                message,
                extraData = intention.collectInterestingFields().toTypedArray(),
            )
            respond(false, message, data)
        }
    }

    /**
     * The default filter deciding whether a response carries a body worth reading.
     * @receiver The [HttpResponse] to check.
     * @return The response if the status code is in the range 200-299 and a body is present, or null otherwise.
     */
    private fun HttpResponse<InputStream>.takeIfSuccessful() = takeIf { statusCode() in successCodes && contentLength != 0L }

    /** The announced body length, or -1 if the server did not send a Content-Length header. */
    private val HttpResponse<*>.contentLength: Long
        get() = headers().firstValueAsLong("content-length").orElse(-1L)

    /**
     * The response body, gzip decoded when applicable. [java.net.http.HttpClient] never decodes content encodings itself.
     * @param forceGzip If true, the body is gzip decoded even if the server did not announce the encoding.
     */
    private fun HttpResponse<InputStream>.decodedBody(forceGzip: Boolean = false): InputStream = body().let {
        val gzipped = forceGzip || headers().firstValue("content-encoding").getOrNull().equals("gzip", ignoreCase = true)
        if (gzipped) GZIPInputStream(it) else it
    }

    /**
     * Reads the response body and writes it to a file.
     * @receiver The [HttpResponse] to read from.
     * @param file The [File] to write the content to.
     * @return The number of bytes written to the file, or null if an error occurs.
     */
    private fun HttpResponse<InputStream>.readBodyToFile(file: File): Long? = runCatching {
        decodedBody().use { input -> file.outputStream().use { input.copyTo(it) } }
        file.length()
    }.getOrNull()

    /**
     * Reads the response body and parses it as a JsonElement.
     * @receiver The [HttpResponse] to read from.
     * @param type The class of [T] to parse the body as.
     * @param tryForceGzip If true, the body will be gzip decoded even if the server did not announce the encoding.
     * @param failOnNoContentLength If true, the method will return null if the content length is 0.
     * @return A parsed [JsonElement] or null if the content is empty or an error occurs.
     */
    private fun <T : JsonElement> HttpResponse<InputStream>.readJsonResponse(
        type: Class<T>,
        tryForceGzip: Boolean = false,
        failOnNoContentLength: Boolean = true,
    ): T? = takeUnless { failOnNoContentLength && contentLength == 0L }?.runCatching {
        decodedBody(tryForceGzip).bufferedReader().use { it.readText() }
            .takeUnless(String::isBlank)
            ?.let { ConfigManager.gson.fromJson(it, type) }
    }?.getOrNull()
    // </editor-fold>
}
