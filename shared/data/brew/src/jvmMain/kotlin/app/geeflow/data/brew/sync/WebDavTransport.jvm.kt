package app.geeflow.data.brew.sync

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.net.Proxy

internal actual fun createWebDavClient(localHttp: Boolean): HttpClient = HttpClient(OkHttp) {
    configureWebDav()
    if (localHttp) engine { config { proxy(Proxy.NO_PROXY) } }
}
