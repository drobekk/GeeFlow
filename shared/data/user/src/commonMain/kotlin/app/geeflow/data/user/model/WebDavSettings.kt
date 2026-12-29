package app.geeflow.data.user.model

data class WebDavSettings(
    val folder: String,
    val username: String,
    val automatic: Boolean,
)

fun localWebDavHost(folder: String): String? {
    val authority = folder.substringAfter("://", "").substringBefore('/')
    val host = authority.substringBefore(':')
    if (':' in authority) {
        val port = authority.substringAfter(':')
        if (port.any { it !in '0'..'9' } || port.toIntOrNull() !in 1..MAX_PORT) return null
    }

    val parts = host.split('.')
    if (parts.size != IPV4_PARTS) return null
    if (!parts.all(::isOctet)) return null

    return host.takeIf { LOCAL_PREFIX.containsMatchIn(it) }
}

private fun isOctet(part: String): Boolean {
    val value = part.toIntOrNull() ?: return false
    return value in 0..MAX_OCTET && value.toString() == part
}

private const val MAX_PORT = 65535
private const val IPV4_PARTS = 4
private const val MAX_OCTET = 255
private val LOCAL_PREFIX = Regex("""^(10|127|192\.168|172\.(1[6-9]|2[0-9]|3[01]))\.""")
