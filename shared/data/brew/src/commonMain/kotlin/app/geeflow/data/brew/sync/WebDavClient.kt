package app.geeflow.data.brew.sync

import app.geeflow.data.user.model.WebDavSettings
import app.geeflow.data.user.model.localWebDavHost
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.basicAuth
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.request.preparePut
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import org.koin.core.annotation.Singleton

@Singleton
class WebDavClient {
    private val secureClient by lazy { createWebDavClient(localHttp = false) }
    private val localClient by lazy { createWebDavClient(localHttp = true) }

    suspend fun exchange(
        settings: WebDavSettings,
        password: String,
        userId: Long,
        merge: (ProfileCollection) -> ProfileCollection,
    ): ProfileCollection {
        val client = if (settings.folder.startsWith("http://", ignoreCase = true)) localClient else secureClient
        return synchronize(client, settings, password, userId, merge)
    }
}

internal expect fun createWebDavClient(localHttp: Boolean): HttpClient

internal fun HttpClientConfig<*>.configureWebDav() {
    followRedirects = false
    install(HttpTimeout) { requestTimeoutMillis = TIMEOUT_MS }
}

@Suppress("InjectDispatcher")
internal suspend fun synchronize(
    client: HttpClient,
    settings: WebDavSettings,
    password: String,
    userId: Long,
    merge: (ProfileCollection) -> ProfileCollection,
): ProfileCollection = withContext(Dispatchers.Default) {
    val url = settings.collectionUrl()

    repeat(MAX_ATTEMPTS) {
        val (etag, remote) = client.download(url, settings.username, password, userId)
        val merged = merge(remote)

        if (remote == merged) return@withContext merged

        val result = client.upload(url, settings.username, password, etag, merged)
        when (result) {
            HttpStatusCode.OK, HttpStatusCode.Created, HttpStatusCode.NoContent -> return@withContext merged
            HttpStatusCode.PreconditionFailed -> Unit
            else -> throw result.error()
        }
    }

    throw WebDavException(WebDavError.Conflict)
}

private suspend fun HttpClient.download(
    url: Url,
    username: String,
    password: String,
    userId: Long,
): Pair<String?, ProfileCollection> {
    val request = prepareGet(url) {
        basicAuth(username, password)
        header(HttpHeaders.CacheControl, "no-cache")
    }

    return request.execute { response ->
        when (response.status) {
            HttpStatusCode.NotFound -> null to ProfileCollection(emptyList(), emptyMap())
            HttpStatusCode.OK -> response.readCollection(userId)
            else -> throw response.status.error()
        }
    }
}

private suspend fun HttpResponse.readCollection(userId: Long): Pair<String, ProfileCollection> {
    val etag = headers[HttpHeaders.ETag]
    if (etag == null || !StrongTag.matches(etag)) {
        throw WebDavException(WebDavError.NoETag)
    }

    val bytes = bodyAsChannel()
        .readRemaining(ProfileCollectionCodec.MAX_BYTES + 1L)
        .readByteArray()

    return etag to ProfileCollectionCodec.decode(bytes, userId)
}

private suspend fun HttpClient.upload(
    url: Url,
    username: String,
    password: String,
    etag: String?,
    collection: ProfileCollection,
): HttpStatusCode {
    val request = preparePut(url) {
        basicAuth(username, password)

        if (etag == null) {
            header(HttpHeaders.IfNoneMatch, "*")
        } else {
            header(HttpHeaders.IfMatch, etag)
        }

        contentType(ContentType.Application.Json)
        setBody(ProfileCollectionCodec.encode(collection))
    }

    return request.execute { it.status }
}

internal fun WebDavSettings.collectionUrl(): Url {
    val url = Url(folder.trimEnd('/') + "/geeflow-profiles.json")

    val secure = folder.startsWith("https://", ignoreCase = true) && url.protocol == URLProtocol.HTTPS
    val localHttp = folder.startsWith("http://", ignoreCase = true) &&
        url.protocol == URLProtocol.HTTP && url.host == localWebDavHost(folder)
    require(secure || localHttp)
    require(url.host.isNotBlank() && url.user == null && url.password == null)
    require(folder.none { it in "?#\\" || it.isISOControl() })
    require(username.isNotBlank() && ':' !in username)

    return url
}

private fun HttpStatusCode.error() = WebDavException(
    when (this) {
        HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden -> WebDavError.Access
        else -> WebDavError.Server
    },
)

class WebDavException(val reason: WebDavError) : Exception()

enum class WebDavError {
    Access,
    NoETag,
    Conflict,
    Server,
}

private const val TIMEOUT_MS = 30000L
private const val MAX_ATTEMPTS = 3
private val StrongTag = Regex("\"[^\"\\r\\n]*\"")
