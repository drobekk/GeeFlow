package app.geeflow.data.brew.transfer

import app.geeflow.data.brew.model.BrewProfile
import no.synth.kmpzip.io.ByteArrayInputStream
import no.synth.kmpzip.io.ByteArrayOutputStream
import no.synth.kmpzip.io.IOException
import no.synth.kmpzip.zip.ZipEntry
import no.synth.kmpzip.zip.ZipInputStream
import no.synth.kmpzip.zip.ZipOutputStream
import no.synth.kmpzip.zip.isZip

object ProfileArchive {
    const val MAX_BYTES = ProfileLimits.COLLECTION_BYTES
    private const val MAX_PROFILES = 1000
    private const val BUFFER_SIZE = 8192

    fun encode(profiles: List<BrewProfile>): ByteArray {
        require(profiles.isNotEmpty())
        ProfileLimits.check(profiles.size <= MAX_PROFILES)
        val output = ByteArrayOutputStream()
        val width = profiles.size.toString().length
        var remaining = MAX_BYTES

        ZipOutputStream(output).use { zip ->
            profiles.sortedBy { it.position }.forEachIndexed { index, profile ->
                val bytes = ProfileJsonCodec.encode(profile).encodeToByteArray()
                remaining -= bytes.size
                ProfileLimits.check(remaining >= 0)

                val number = (index + 1).toString().padStart(width, '0')
                zip.putNextEntry(ZipEntry("$number - ${profile.name.profileFileName()}"))
                zip.write(bytes)
                zip.closeEntry()
            }
        }

        ProfileLimits.check(output.size() <= MAX_BYTES)
        return output.toByteArray()
    }

    fun isArchive(bytes: ByteArray): Boolean = isZip(bytes)

    fun decode(bytes: ByteArray, userId: Long): List<BrewProfile> {
        require(bytes.isNotEmpty())
        ProfileLimits.check(bytes.size <= MAX_BYTES)
        if (!isArchive(bytes)) return listOf(decodeProfile(bytes, userId))

        return try {
            ZipInputStream(ByteArrayInputStream(bytes), verifyCentralDirectory = true).use { zip ->
                zip.readProfiles(userId)
            }
        } catch (error: IOException) {
            throw IllegalArgumentException("Invalid profile archive", error)
        }
    }

    private fun ZipInputStream.readProfiles(userId: Long): List<BrewProfile> {
        val profiles = mutableListOf<BrewProfile>()
        val buffer = ByteArray(BUFFER_SIZE)
        var remaining = MAX_BYTES

        while (true) {
            val entry = nextEntry ?: break
            ProfileLimits.check(profiles.size < MAX_PROFILES)
            require(entry.name.endsWith(".json", ignoreCase = true) && entry.name.none { it in "/\\" })
            val limit = minOf(remaining, ProfileJsonCodec.MAX_FILE_BYTES)
            ProfileLimits.check(entry.size <= limit)
            val bytes = readEntry(buffer, limit)
            remaining -= bytes.size
            profiles += decodeProfile(bytes, userId)
        }

        require(profiles.isNotEmpty())
        return profiles
    }

    private fun ZipInputStream.readEntry(buffer: ByteArray, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        while (true) {
            val count = read(buffer, 0, buffer.size)
            if (count < 0) break
            ProfileLimits.check(output.size() + count <= limit)
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun decodeProfile(bytes: ByteArray, userId: Long): BrewProfile {
        ProfileLimits.check(bytes.size <= ProfileJsonCodec.MAX_FILE_BYTES)
        return ProfileJsonCodec.decode(bytes.decodeToString(throwOnInvalidSequence = true), userId)
    }
}

fun String.profileFileName(): String {
    val name = filter { it !in FORBIDDEN_CHARACTERS && !it.isISOControl() }
        .take(MAX_NAME_LENGTH).trim { it.isWhitespace() || it == '.' }
        .removeSuffix(".json").ifBlank { "GeeFlow-profile" }
    return "$name.json"
}

private const val FORBIDDEN_CHARACTERS = """<>:"/\|?*"""
private const val MAX_NAME_LENGTH = 60
