package app.geeflow.data.user.impl

internal expect object WebDavSecrets {
    fun store(password: String): String
    fun load(reference: String): String
    fun remove(reference: String)
}

internal const val SERVICE = "app.geeflow.webdav"
