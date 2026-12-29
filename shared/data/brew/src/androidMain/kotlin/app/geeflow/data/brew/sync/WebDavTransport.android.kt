package app.geeflow.data.brew.sync

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.okhttp.OkHttp

// Keep Android's app-wide cleartext policy intact. Only validated LAN URLs use CIO.
internal actual fun createWebDavClient(localHttp: Boolean): HttpClient =
    if (localHttp) HttpClient(CIO) { configureWebDav() } else HttpClient(OkHttp) { configureWebDav() }
