package com.example.update

import com.squareup.moshi.JsonReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Int?,
    val notes: String,
    val downloadUrl: String,
    val isGitHubRelease: Boolean,
    val isDirectApk: Boolean = false
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersionName: String, val latestVersionName: String?) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class ApkDownloadResult {
    data class Success(val file: File) : ApkDownloadResult()
    data object Cancelled : ApkDownloadResult()
    data class Error(val message: String) : ApkDownloadResult()
}

/**
 * Verificador de atualizações via GitHub Releases API ou JSON HTTPS.
 * Avalia todos os canais candidatos em cascata e seleciona a versão mais recente válida
 * (preferindo APK direto quando há empate de versão).
 */
object AppUpdateChecker {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val repoSlugRegex = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private val githubUrlRegex = Regex(
        "^https://github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:/releases(?:/latest)?)?/?$",
        RegexOption.IGNORE_CASE
    )

    fun resolveGitHubSlug(rawInput: String): Pair<String, String>? {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return null
        if (repoSlugRegex.matches(clean)) {
            val parts = clean.split('/', limit = 2)
            return parts[0] to parts[1].removeSuffix(".git")
        }
        val ghMatch = githubUrlRegex.matchEntire(clean)
        if (ghMatch != null) {
            return ghMatch.groupValues[1] to ghMatch.groupValues[2].removeSuffix(".git")
        }
        return null
    }

    /**
     * Endpoints candidatos em cascata para atualizações sem colar link:
     * 1) /releases/latest (GitHub Releases oficial)
     * 2) /releases?per_page=10 (inclui pré-releases / tags publicadas)
     * 3) raw.githubusercontent.com/<owner>/<repo>/main/update.json
     * 4) raw.githubusercontent.com/<owner>/<repo>/master/update.json
     */
    fun resolveSourceUrls(rawInput: String): List<String> {
        val slug = resolveGitHubSlug(rawInput)
        if (slug != null) {
            val (owner, repo) = slug
            return listOf(
                "https://api.github.com/repos/$owner/$repo/releases/latest",
                "https://api.github.com/repos/$owner/$repo/releases?per_page=10",
                "https://raw.githubusercontent.com/$owner/$repo/main/update.json",
                "https://raw.githubusercontent.com/$owner/$repo/master/update.json"
            )
        }
        val single = resolveSourceUrl(rawInput) ?: return emptyList()
        return listOf(single)
    }

    /**
     * Normaliza a entrada:
     * - "usuario/repositorio" -> API GitHub Releases latest
     * - "https://github.com/usuario/repositorio" -> API GitHub Releases latest
     * - "https://.../update.json" -> URL JSON HTTPS direta
     */
    fun resolveSourceUrl(rawInput: String): String? {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return null

        val slug = resolveGitHubSlug(clean)
        if (slug != null) {
            return "https://api.github.com/repos/${slug.first}/${slug.second}/releases/latest"
        }

        if (isSafeHttpsUrl(clean)) {
            return clean
        }
        return null
    }

    private val BLOCKED_HOST_NAMES = setOf(
        "localhost",
        "localdomain",
        "ip6-localhost",
        "appassets.androidplatform.net"
    )
    private val RAW_IPV4_REGEX = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")
    private val VALID_PUBLIC_HOST_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$")

    fun isSafeHttpsUrl(url: String): Boolean {
        val clean = url.trim()
        if (clean.length <= 10 || clean.length > 2048) return false
        if (clean.any { it.isWhitespace() || it.code < 32 || it.code == 127 }) return false
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        if (!uri.rawUserInfo.isNullOrEmpty() || clean.substringAfter("://").substringBefore('/').contains('@')) {
            return false
        }
        if (uri.port != -1 && uri.port != 443) return false
        val host = uri.host?.trim()?.lowercase() ?: return false
        if (host.isEmpty() || host.length > 253) return false
        if (host in BLOCKED_HOST_NAMES) return false
        if (host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".localdomain")) {
            return false
        }
        if (host.startsWith("[") || host.contains(':')) return false
        if (RAW_IPV4_REGEX.matches(host)) return false
        return VALID_PUBLIC_HOST_REGEX.matches(host)
    }

    fun isDirectApkUrl(url: String): Boolean {
        if (!isSafeHttpsUrl(url)) return false
        val pathOnly = url.trim().substringBefore('?').substringBefore('#')
        return pathOnly.endsWith(".apk", ignoreCase = true)
    }

    fun sanitizedApkFileName(versionName: String): String {
        val safe = normalizeVersionLabel(versionName)
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "latest" }
            .take(32)
        return "runs-update-$safe.apk"
    }

    fun hasZipMagicHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    fun normalizeVersionLabel(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V").trim()
    }

    fun parseVersionSegments(version: String): List<Int> {
        val core = normalizeVersionLabel(version).substringBefore('-').substringBefore('+')
        val matches = Regex("\\d+").findAll(core).mapNotNull { it.value.toIntOrNull() }.toList()
        return if (matches.isEmpty()) listOf(0) else matches
    }

    fun compareVersionStrings(remoteVersion: String, currentVersion: String): Int {
        val r = parseVersionSegments(remoteVersion)
        val c = parseVersionSegments(currentVersion)
        val maxLen = maxOf(r.size, c.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv.compareTo(cv)
        }
        return 0
    }

    fun isNewerVersion(
        remote: AppUpdateInfo,
        currentVersionName: String,
        currentVersionCode: Int
    ): Boolean {
        if (remote.versionCode != null) {
            if (remote.versionCode > currentVersionCode) return true
            if (remote.versionCode < currentVersionCode) return false
            // Mesmo versionCode: cai para comparação semântica caso apenas versionName tenha mudado
        }
        return compareVersionStrings(remote.versionName, currentVersionName) > 0
    }

    /**
     * Escolhe o melhor candidato entre duas versões publicadas:
     * maior versionCode/versionName; em empate, prefere o que possui APK direto.
     */
    fun pickBestCandidate(current: AppUpdateInfo?, candidate: AppUpdateInfo): AppUpdateInfo {
        if (current == null) return candidate
        val cmp = if (candidate.versionCode != null && current.versionCode != null) {
            candidate.versionCode.compareTo(current.versionCode)
        } else {
            compareVersionStrings(candidate.versionName, current.versionName)
        }
        return when {
            cmp > 0 -> candidate
            cmp < 0 -> current
            candidate.isDirectApk && !current.isDirectApk -> candidate
            else -> current
        }
    }

    fun parseResponse(jsonText: String, sourceUrl: String): AppUpdateInfo? {
        val trimmed = jsonText.trim()
        if (trimmed.startsWith("[")) {
            return parseGitHubReleasesArrayResponse(trimmed)
        }
        return runCatching {
            val reader = JsonReader.of(Buffer().writeUtf8(trimmed))
            reader.isLenient = false
            parseReleaseObject(reader, sourceUrl)
        }.getOrNull()
    }

    fun parseGitHubReleasesArrayResponse(jsonText: String): AppUpdateInfo? {
        return runCatching {
            val reader = JsonReader.of(Buffer().writeUtf8(jsonText.trim()))
            reader.isLenient = false
            var best: AppUpdateInfo? = null
            reader.beginArray()
            while (reader.hasNext()) {
                if (reader.peek() == JsonReader.Token.BEGIN_OBJECT) {
                    val info = parseReleaseObject(reader, "https://api.github.com/repos/releases")
                    if (info != null) {
                        best = pickBestCandidate(best, info)
                    }
                } else {
                    reader.skipValue()
                }
            }
            reader.endArray()
            best
        }.getOrNull()
    }

    private fun parseReleaseObject(reader: JsonReader, sourceUrl: String): AppUpdateInfo? {
        val fields = mutableMapOf<String, String>()
        var versionCode: Int? = null
        var hasTagName = false
        var isDraft = false
        var apkAssetUrl = ""

        reader.beginObject()
        while (reader.hasNext()) {
            when (val key = reader.nextName()) {
                "tag_name" -> {
                    hasTagName = true
                    fields[key] = readStringOrEmpty(reader)
                }
                "draft" -> {
                    isDraft = when (reader.peek()) {
                        JsonReader.Token.BOOLEAN -> reader.nextBoolean()
                        else -> {
                            reader.skipValue()
                            false
                        }
                    }
                }
                "versionName", "version", "notes", "changelog", "downloadUrl", "url", "body", "html_url" -> {
                    fields[key] = readStringOrEmpty(reader)
                }
                "versionCode" -> {
                    versionCode = when (reader.peek()) {
                        JsonReader.Token.NUMBER -> runCatching { reader.nextInt() }.getOrNull()?.takeIf { it > 0 }
                        JsonReader.Token.STRING -> reader.nextString().trim().toIntOrNull()?.takeIf { it > 0 }
                        else -> {
                            reader.skipValue()
                            null
                        }
                    }
                }
                "assets" -> {
                    if (reader.peek() == JsonReader.Token.BEGIN_ARRAY) {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            if (reader.peek() == JsonReader.Token.BEGIN_OBJECT) {
                                var assetName = ""
                                var assetUrl = ""
                                var contentType = ""
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    when (reader.nextName()) {
                                        "name" -> assetName = readStringOrEmpty(reader)
                                        "browser_download_url" -> assetUrl = readStringOrEmpty(reader)
                                        "content_type" -> contentType = readStringOrEmpty(reader)
                                        else -> reader.skipValue()
                                    }
                                }
                                reader.endObject()
                                val looksLikeApk = assetName.endsWith(".apk", ignoreCase = true) ||
                                    contentType.equals("application/vnd.android.package-archive", ignoreCase = true) ||
                                    isDirectApkUrl(assetUrl)
                                if (apkAssetUrl.isEmpty() && looksLikeApk && isSafeHttpsUrl(assetUrl)) {
                                    apkAssetUrl = assetUrl
                                }
                            } else {
                                reader.skipValue()
                            }
                        }
                        reader.endArray()
                    } else {
                        reader.skipValue()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (isDraft) return null

        val isGitHub = hasTagName || sourceUrl.contains("api.github.com/repos/", ignoreCase = true)

        return if (isGitHub) {
            val versionName = normalizeVersionLabel(fields["tag_name"].orEmpty())
            if (versionName.isBlank()) return null
            val notes = fields["body"].orEmpty().trim().take(800)
            val fallbackUrl = fields["html_url"].orEmpty().trim()
            val hasApkAsset = isSafeHttpsUrl(apkAssetUrl)
            val downloadUrl = when {
                hasApkAsset -> apkAssetUrl
                isSafeHttpsUrl(fallbackUrl) -> fallbackUrl
                else -> return null
            }
            AppUpdateInfo(
                versionName = versionName,
                versionCode = null,
                notes = notes,
                downloadUrl = downloadUrl,
                isGitHubRelease = true,
                isDirectApk = hasApkAsset || isDirectApkUrl(downloadUrl)
            )
        } else {
            val rawVersion = fields["versionName"].orEmpty().ifBlank { fields["version"].orEmpty() }
            val versionName = normalizeVersionLabel(rawVersion)
            if (versionName.isBlank()) return null
            val notes = fields["notes"].orEmpty().ifBlank { fields["changelog"].orEmpty() }.trim().take(800)
            val downloadUrl = fields["downloadUrl"].orEmpty().ifBlank { fields["url"].orEmpty() }.trim()
            if (!isSafeHttpsUrl(downloadUrl)) return null
            AppUpdateInfo(
                versionName = versionName,
                versionCode = versionCode,
                notes = notes,
                downloadUrl = downloadUrl,
                isGitHubRelease = false,
                isDirectApk = isDirectApkUrl(downloadUrl)
            )
        }
    }

    private fun readStringOrEmpty(reader: JsonReader): String {
        return when (reader.peek()) {
            JsonReader.Token.STRING -> reader.nextString()
            else -> {
                reader.skipValue()
                ""
            }
        }
    }

    suspend fun checkForUpdate(
        rawSource: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val candidateUrls = resolveSourceUrls(rawSource)
        if (candidateUrls.isEmpty()) {
            return@withContext UpdateCheckResult.Error("Canal oficial de atualização indisponível.")
        }

        var lastHttpCode: Int? = null
        var sawNetworkError = false
        var bestRemote: AppUpdateInfo? = null

        for (candidateUrl in candidateUrls) {
            val acceptHeader = if (candidateUrl.contains("api.github.com", ignoreCase = true)) {
                "application/vnd.github+json"
            } else {
                "application/json, text/plain"
            }
            val attempt = runCatching {
                val request = Request.Builder()
                    .url(candidateUrl)
                    .header("Accept", acceptHeader)
                    .header("Cache-Control", "no-cache")
                    .header("User-Agent", "RunsAndroid/$currentVersionName")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastHttpCode = response.code
                        null
                    } else {
                        val body = response.body?.string().orEmpty()
                        parseResponse(body, candidateUrl)
                    }
                }
            }

            if (attempt.isFailure) {
                sawNetworkError = true
                continue
            }

            val parsed = attempt.getOrNull() ?: continue
            bestRemote = pickBestCandidate(bestRemote, parsed)
            // Já encontrámos uma versão mais nova com APK direto; não precisa consultar fallbacks extra.
            if (bestRemote.isDirectApk && isNewerVersion(bestRemote, currentVersionName, currentVersionCode)) {
                return@withContext UpdateCheckResult.UpdateAvailable(bestRemote)
            }
        }

        if (bestRemote != null) {
            return@withContext if (isNewerVersion(bestRemote, currentVersionName, currentVersionCode)) {
                UpdateCheckResult.UpdateAvailable(bestRemote)
            } else {
                UpdateCheckResult.UpToDate(currentVersionName, bestRemote.versionName)
            }
        }

        val errMsg = when {
            lastHttpCode == 403 -> "Limite temporário de consultas atingido (403). Tente novamente em instantes."
            lastHttpCode == 404 && !sawNetworkError -> "Nenhuma nova versão publicada no canal oficial."
            lastHttpCode != null -> "Não foi possível consultar atualizações (HTTP $lastHttpCode)."
            else -> "Sem conexão para verificar atualizações no momento."
        }
        UpdateCheckResult.Error(errMsg)
    }

    suspend fun downloadApk(
        url: String,
        versionName: String,
        destDir: File,
        currentVersionName: String,
        onProgress: (percent: Int?, downloadedMb: Float, totalMb: Float?) -> Unit,
        onCallCreated: (Call) -> Unit = {}
    ): ApkDownloadResult = withContext(Dispatchers.IO) {
        if (!isSafeHttpsUrl(url)) {
            return@withContext ApkDownloadResult.Error("Link do APK inválido ou não HTTPS.")
        }
        if (!destDir.exists() && !destDir.mkdirs()) {
            return@withContext ApkDownloadResult.Error("Não foi possível preparar a pasta temporária de atualização.")
        }

        val targetName = sanitizedApkFileName(versionName)
        destDir.listFiles()?.forEach { old ->
            if (old.name != targetName) {
                runCatching { old.delete() }
            }
        }

        val finalFile = File(destDir, targetName)
        val tempFile = File(destDir, "$targetName.part")
        if (tempFile.exists()) runCatching { tempFile.delete() }

        val request = Request.Builder()
            .url(url.trim())
            .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
            .header("Cache-Control", "no-cache")
            .header("User-Agent", "RunsAndroid/$currentVersionName")
            .get()
            .build()

        val call = downloadClient.newCall(request)
        onCallCreated(call)

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ApkDownloadResult.Error("Falha ao baixar APK (HTTP ${response.code}).")
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.contains("text/html", ignoreCase = true)) {
                    return@withContext ApkDownloadResult.Error("O link de atualização retornou uma página HTML em vez de um arquivo APK.")
                }
                val body = response.body
                    ?: return@withContext ApkDownloadResult.Error("Resposta vazia ao baixar o APK.")
                val totalBytes = body.contentLength()
                val totalMb = if (totalBytes > 0L) totalBytes / (1024f * 1024f) else null

                var downloadedBytes = 0L
                var lastEmitTimeMs = 0L
                var lastPercent = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read

                            val percent = if (totalBytes > 0L) {
                                ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else null
                            val now = System.currentTimeMillis()
                            if (percent != lastPercent || now - lastEmitTimeMs >= 160L) {
                                lastPercent = percent ?: -1
                                lastEmitTimeMs = now
                                onProgress(percent, downloadedBytes / (1024f * 1024f), totalMb)
                            }
                        }
                        output.flush()
                    }
                }

                if (!hasZipMagicHeader(tempFile)) {
                    runCatching { tempFile.delete() }
                    return@withContext ApkDownloadResult.Error("O arquivo baixado não é um APK válido.")
                }

                if (finalFile.exists()) runCatching { finalFile.delete() }
                if (!tempFile.renameTo(finalFile)) {
                    runCatching {
                        tempFile.copyTo(finalFile, overwrite = true)
                        tempFile.delete()
                    }.onFailure {
                        return@withContext ApkDownloadResult.Error("Não foi possível salvar o APK baixado.")
                    }
                }

                onProgress(100, downloadedBytes / (1024f * 1024f), totalMb ?: (downloadedBytes / (1024f * 1024f)))
                ApkDownloadResult.Success(finalFile)
            }
        } catch (_: kotlinx.coroutines.CancellationException) {
            runCatching { tempFile.delete() }
            ApkDownloadResult.Cancelled
        } catch (_: IOException) {
            runCatching { tempFile.delete() }
            if (call.isCanceled()) ApkDownloadResult.Cancelled
            else ApkDownloadResult.Error("Conexão interrompida ao baixar o APK.")
        } catch (_: Exception) {
            runCatching { tempFile.delete() }
            ApkDownloadResult.Error("Não foi possível concluir o download do APK.")
        }
    }
}
