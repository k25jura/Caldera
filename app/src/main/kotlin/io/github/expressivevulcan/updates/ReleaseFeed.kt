package io.github.expressivevulcan.updates

import io.github.expressivevulcan.BuildConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

internal data class AppRelease(
    val version: String,
    val notes: String,
    val url: String,
    val size: Long,
    val digest: String?,
)

private val stableVersion = Regex("""v?([0-9]+)\.([0-9]+)\.([0-9]+)(?:\.([0-9]+))?""")

private fun numericVersion(version: String): List<Int>? {
    val numbers = stableVersion.matchEntire(version)?.groupValues?.drop(1) ?: return null
    return numbers.map { it.ifEmpty { "0" }.toIntOrNull() ?: return null }
}

internal fun isNewerRelease(candidate: String, current: String): Boolean {
    val next = numericVersion(candidate) ?: return false
    val now = numericVersion(current) ?: return false
    return next.zip(now).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: false
}

internal interface UpdateSource {
    fun latest(): AppRelease?
    suspend fun download(release: AppRelease, destination: File, progress: (Float?) -> Unit)
}

internal class GitHubReleaseFeed(private val installed: String) : UpdateSource {
    private val repository = BuildConfig.UPDATE_REPOSITORY
    private val allowedRepos = if (repository.equals("k25jura/Caldera", ignoreCase = true)) {
        setOf(repository, "k25jura/ExpressiveVulcan")
    } else setOf(repository)

    override fun latest(): AppRelease? {
        val connection = connect("https://api.github.com/repos/$repository/releases/latest", setOf("api.github.com"))
        try {
            if (connection.responseCode != 200) throw IOException("Release check failed")
            val data = connection.inputStream.use { it.readNBytesCompat(MAX_RELEASE_BYTES) }
            val release = JSONObject(data.toString(Charsets.UTF_8))
            val tag = release.getString("tag_name")
            if (release.optBoolean("draft") || release.optBoolean("prerelease") || !isNewerRelease(tag, installed)) return null
            val version = tag.removePrefix("v")
            val assets = release.getJSONArray("assets")
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                val parsed = URI(url)
                val size = asset.optLong("size")
                val releaseAsset = listOf("Caldera-$version.apk", "Caldera-$tag.apk", "app-release.apk")
                    .any { name.equals(it, ignoreCase = true) }
                if (!releaseAsset || parsed.port != -1 ||
                    parsed.scheme != "https" || parsed.host != "github.com" ||
                    allowedRepos.none { parsed.path.startsWith("/$it/releases/download/$tag/", ignoreCase = true) } ||
                    size !in 1..MAX_APK_BYTES
                ) continue
                val digest = asset.optString("digest").takeUnless { it.isBlank() || it == "null" }
                    ?.also { if (!SHA256.matches(it)) throw IOException("Invalid APK digest") }
                return AppRelease(version, release.optString("body").take(12_000), url, size, digest)
            }
            throw IOException("Missing release APK")
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun download(release: AppRelease, destination: File, progress: (Float?) -> Unit) {
        val connection = connect(release.url, ASSET_HOSTS)
        try {
            if (connection.responseCode != 200) throw IOException("Download failed")
            val size = release.size
            val hash = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var percent = -1
            connection.inputStream.use { input ->
                destination.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        read += count
                        if (read > size || read > MAX_APK_BYTES) throw IOException("Invalid APK size")
                        output.write(buffer, 0, count)
                        hash.update(buffer, 0, count)
                        val next = (read * 100 / size).toInt()
                        if (next != percent) {
                            percent = next
                            progress(read.toFloat() / size)
                        }
                    }
                }
            }
            if (read != size) throw IOException("Incomplete APK")
            val digest = hash.digest().joinToString("") { "%02x".format(it) }
            if (release.digest != null && !release.digest.equals("sha256:$digest", ignoreCase = true)) throw InvalidUpdate()
        } finally {
            connection.disconnect()
        }
    }

    private fun connect(url: String, hosts: Set<String>): HttpURLConnection {
        var uri = URI(url)
        repeat(5) {
            if (uri.scheme != "https" || uri.host !in hosts || uri.userInfo != null || uri.port != -1) {
                throw IOException("Invalid update host")
            }
            val connection = uri.toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "Caldera-Android")
            if (uri.host == "api.github.com") connection.setRequestProperty("Accept", "application/vnd.github+json")
            val code = try {
                connection.responseCode
            } catch (failure: IOException) {
                connection.disconnect()
                throw failure
            }
            if (code !in 300..399) return connection
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            uri = uri.resolve(location ?: throw IOException("Missing redirect location"))
        }
        throw IOException("Too many redirects")
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) return output.toByteArray()
            if (output.size() + count > limit) throw IOException("Release response too large")
            output.write(buffer, 0, count)
        }
    }

    private companion object {
        const val MAX_RELEASE_BYTES = 1_048_576
        const val MAX_APK_BYTES = 250L * 1024 * 1024
        val ASSET_HOSTS = setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
        val SHA256 = Regex("sha256:[0-9a-fA-F]{64}")
    }
}

internal class InvalidUpdate : IOException()
