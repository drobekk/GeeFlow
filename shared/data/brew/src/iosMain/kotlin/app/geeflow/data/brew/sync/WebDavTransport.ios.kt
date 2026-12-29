package app.geeflow.data.brew.sync

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

internal actual fun createWebDavClient(localHttp: Boolean): HttpClient = HttpClient(Darwin) {
    configureWebDav()
}
