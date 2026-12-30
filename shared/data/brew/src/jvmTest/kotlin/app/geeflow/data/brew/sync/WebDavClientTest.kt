package app.geeflow.data.brew.sync

import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.Condition
import app.geeflow.data.brew.model.ProfileStep
import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.data.user.model.WebDavSettings
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebDavClientTest {
    private val config = WebDavSettings("https://example.org/dav/coffee/", "user", true)
    private val shot = BrewProfile(
        id = 4,
        userId = 7,
        name = "Shot",
        description = "Original",
        finishCondition = null,
        steps = listOf(ProfileStep.Pressure(30, 9f)),
    )
    private val local = ProfileRevision("id", 1, "a", shot)
    private val snapshot = ProfileSnapshot("phone", listOf(local))

    @Test
    fun `when two machines pin one profile then both identities survive WebDAV and unpin independently`() {
        val first = LocalProfilePin(4L, "first", 1)
        val second = LocalProfilePin(4L, "second", 2)
        val remote = ProfileCollection(emptyList(), emptyMap())

        val both = snapshot.merge(remote, setOf(first, second))
        val decoded = ProfileCollectionCodec.decode(ProfileCollectionCodec.encode(both), 7)
        val remaining = snapshot.merge(decoded, setOf(second))

        assertEquals(setOf("first", "second"), decoded.pins.keys)
        assertEquals(mapOf("second" to ProfilePin("id", 2, "phone")), remaining.pins)
    }

    @Test
    fun `when two clients bind different profiles to the same machine then the latest hardware write wins`() {
        val other = local.copy(syncId = "other", profile = shot.copy(id = 5, name = "Other"))
        val phone = snapshot.copy(entries = listOf(local, other))
        val tablet = phone.copy(clientId = "tablet")
        val first = setOf(LocalProfilePin(4L, "machine", 10))
        val second = setOf(LocalProfilePin(5L, "machine", 20))

        val initial = phone.merge(ProfileCollection(emptyList(), emptyMap()), first)
        val changed = tablet.merge(initial, second)
        val repeated = phone.merge(changed, first)

        assertEquals(mapOf("machine" to ProfilePin("other", 20, "tablet")), changed.pins)
        assertEquals(changed.pins, repeated.pins)
    }

    @Test
    fun `when an older client pins a profile then the pin is protected without guessing its machine`() {
        val profile = ProfileJsonCodec.encode(shot)
        val old = """
            {
                "version": 2,
                "profiles": [{"id":"id","modifiedAt":1,"revision":"a","profile":$profile}],
                "pins": {"tablet":["id"]},
                "order": {}
            }
        """.trimIndent()

        val decoded = ProfileCollectionCodec.decode(old.encodeToByteArray(), 7)

        assertEquals(ProfilePin("id", 0, "tablet"), decoded.pins.values.single())
    }

    @Test
    fun `when upgrading an old collection then order survives the new format`() {
        val old = """{"version":1,"profiles":[],"pins":{}}""".encodeToByteArray()
        val stamp = ProfileOrder(5, "new")
        val ordered = snapshot.copy(
            entries = listOf(local.copy(syncId = "second"), local),
            order = stamp,
        )

        val original = ProfileCollectionCodec.decode(old, 7)
        val merged = ordered.merge(original, emptySet())
        val encoded = ProfileCollectionCodec.encode(merged)
        val decoded = ProfileCollectionCodec.decode(encoded, 7)

        assertEquals(stamp, decoded.order)
        assertEquals(listOf("second", "id"), decoded.entries.map { it.syncId })
    }

    @Test
    fun `when both devices move profiles then latest order wins and new profiles remain`() {
        val second = local.copy(syncId = "second")
        val third = local.copy(syncId = "third")
        val remote = ProfileCollection(listOf(second, local), emptyMap(), ProfileOrder(10, "tablet"))
        val phone = snapshot.copy(entries = listOf(local, second, third), order = ProfileOrder(9, "phone"))

        val result = phone.merge(remote, emptySet())

        assertEquals(listOf(second, local, third), result.entries)
        assertEquals(remote.order, result.order)
    }

    @Test
    fun `when the file is absent then a conditional upload creates it without local identifiers`() = runTest {
        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Get) {
                respond("", HttpStatusCode.NotFound)
            } else {
                respond("", HttpStatusCode.Created)
            }
        }

        HttpClient(engine).use { client ->
            synchronize(client, config, "password", 7) { snapshot.merge(it, emptySet()) }
        }

        val put = engine.requestHistory.last()
        val decoded = ProfileCollectionCodec.decode(put.body.toByteArray(), 9)

        assertEquals(HttpMethod.Put, put.method)
        assertEquals("/dav/coffee/geeflow-profiles.json", put.url.encodedPath)
        assertEquals("*", put.headers[HttpHeaders.IfNoneMatch])
        assertNotNull(put.headers[HttpHeaders.Authorization])
        assertEquals(shot.copy(id = 0, userId = 9), decoded.entries.single().profile)
    }

    @Test
    fun `when a concurrent write changes the ETag then retry merges the newer remote edit`() = runTest {
        val first = ProfileCollection(emptyList(), emptyMap())
        val edit = local.copy(
            modifiedAt = 2,
            revision = "b",
            profile = shot.copy(name = "New"),
        )
        val changed = first.copy(entries = listOf(edit))
        var current = first

        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Get) {
                respond(
                    ProfileCollectionCodec.encode(current),
                    headers = headersOf(HttpHeaders.ETag, "\"tag\""),
                )
            } else {
                current = changed
                respond("", HttpStatusCode.PreconditionFailed)
            }
        }

        val result = HttpClient(engine).use { client ->
            synchronize(client, config, "password", 7) { snapshot.merge(it, emptySet()) }
        }

        assertEquals("New", result.entries.single().profile?.name)
        assertEquals(
            listOf(HttpMethod.Get, HttpMethod.Put, HttpMethod.Get),
            engine.requestHistory.map { it.method },
        )
        assertEquals("\"tag\"", engine.requestHistory[1].headers[HttpHeaders.IfMatch])
    }

    @Test
    fun `when the server returns a weak tag then no upload is allowed`() = runTest {
        val engine = MockEngine { respond("{}", headers = headersOf(HttpHeaders.ETag, "W/\"tag\"")) }

        val error = HttpClient(engine).use { client ->
            assertFailsWith<WebDavException> { synchronize(client, config, "password", 7) { it } }
        }

        assertEquals(WebDavError.NoETag, error.reason)
        assertEquals(HttpMethod.Get, engine.requestHistory.single().method)
    }

    @Test
    fun `when another device pins the profile then metadata changes but its program is protected`() {
        val remote = ProfileCollection(listOf(local), mapOf("machine" to ProfilePin("id", 1, "tablet")))
        val edited = shot.copy(description = "Changed", finishCondition = Condition.Weight(45f))
        val next = local.copy(modifiedAt = 2, revision = "b", profile = edited)

        val result = snapshot.copy(entries = listOf(next)).merge(remote, emptySet())
        val deleted = snapshot.copy(entries = listOf(next.copy(profile = null))).merge(remote, emptySet())

        assertEquals(shot.copy(description = "Changed"), result.entries.single().profile)
        assertNull(deleted.entries.single().profile)
        assertTrue(deleted.pins.isEmpty())
        assertEquals(remote.pins, result.pins)
    }

    @Test
    fun `when a stale machine returns with a pin then the deletion wins and clears the pin`() {
        val deletion = local.copy(modifiedAt = 2, revision = "b", profile = null)
        val remote = ProfileCollection(listOf(deletion), emptyMap())

        val normal = snapshot.merge(remote, emptySet())
        val pinned = snapshot.merge(remote, setOf(LocalProfilePin(4L, "machine", 1)))

        assertNull(normal.entries.single().profile)
        assertNull(pinned.entries.single().profile)
        assertTrue(pinned.pins.isEmpty())
    }

    @Test
    fun `when a local HTTP server redirects then the client stops at the original address`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/dav/") { exchange ->
            exchange.responseHeaders.add("Location", "/redirected")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.start()
        val account = config.copy(folder = "http://127.0.0.1:${server.address.port}/dav")

        val error = try {
            createWebDavClient(localHttp = true).use { client ->
                assertFailsWith<WebDavException> { synchronize(client, account, "test", 7) { it } }
            }
        } finally {
            server.stop(0)
        }

        assertEquals(WebDavError.Server, error.reason)
    }

    @Test
    fun `when HTTP uses a private or loopback IPv4 address then the URL is accepted`() {
        val hosts = listOf("10.0.0.1", "172.16.0.1", "172.31.255.254", "192.168.1.1", "127.0.0.1")

        val urls = hosts.map { config.copy(folder = "HTTP://$it:8080/dav/").collectionUrl() }

        assertEquals(hosts, urls.map { it.host })
        assertTrue(urls.all { it.port == 8080 && it.encodedPath == "/dav/geeflow-profiles.json" })
    }

    @Test
    fun `when the address is unsafe then no request is sent`() = runTest {
        val urls = listOf(
            "http://server/dav",
            "http://172.15.255.255",
            "http://172.32.0.0",
            "http://192.168.0.1.example.org",
            "http://192.168.0.1@server",
            "http://10.1.2.3:65536",
            "http://10.1.2.256",
            "http://10.1.02.3",
            "http://10.1.2",
            "http://169.254.169.254",
            "http://8.8.8.8",
            "https://user:password@server/dav",
            "https://server/dav?secret",
        )

        val engine = MockEngine { respond("", HttpStatusCode.NotFound) }

        val errors = HttpClient(engine).use { client ->
            urls.map { folder ->
                runCatching { synchronize(client, config.copy(folder = folder), "secret", 7) { it } }
            }
        }

        assertTrue(errors.all { it.isFailure })
        assertTrue(engine.requestHistory.isEmpty())
    }
}
