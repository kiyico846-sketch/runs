package com.example

import com.example.data.RunsRepository
import com.example.guardian.DnsRuleMatcher
import com.example.update.AppUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunsCoreUnitTest {

    @Test
    fun dnsRuleMatcher_blocksExactAndSubdomainsAndKeywords() {
        val domains = setOf("pornhub.com", "xvideos.com")
        val keywords = setOf("hentai", "apostas")

        assertEquals("pornhub.com", DnsRuleMatcher.matchBlockedRule("pornhub.com", domains, keywords))
        assertEquals("pornhub.com", DnsRuleMatcher.matchBlockedRule("m.pornhub.com", domains, keywords))
        assertEquals("palavra-chave:apostas", DnsRuleMatcher.matchBlockedRule("site-de-apostas.com.br", domains, keywords))
        assertNull(DnsRuleMatcher.matchBlockedRule("wikipedia.org", domains, keywords))
    }

    @Test
    fun dnsRuleMatcher_parsesValidDnsQueryAndBuildsNxDomain() {
        val query = byteArrayOf(
            0x12, 0x34, // ID
            0x01, 0x00, // Flags (RD=1)
            0x00, 0x01, // QDCOUNT=1
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            0x07, 'e'.code.toByte(), 'x'.code.toByte(), 'e'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte(), 'o'.code.toByte(),
            0x03, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
            0x00,
            0x00, 0x01, // Type A
            0x00, 0x01  // Class IN
        )
        assertEquals("exemplo.com", DnsRuleMatcher.parseQueryDomain(query, query.size))

        val resp = DnsRuleMatcher.buildNxDomainResponse(query, query.size)
        assertEquals(0x12.toByte(), resp[0])
        assertEquals(0x34.toByte(), resp[1])
        assertEquals(0x81.toByte(), resp[2]) // QR=1, RD=1
        assertEquals(0x83.toByte(), resp[3]) // RA=1, RCODE=3 (NXDOMAIN)
    }

    @Test
    fun domainNormalizationAndValidation() {
        assertEquals("exemplo.com", RunsRepository.normalizeDomain("https://www.Exemplo.com/caminho?x=1"))
        assertTrue(RunsRepository.isValidDomain("exemplo.com"))
        assertFalse(RunsRepository.isValidDomain("nao e dominio"))
        assertFalse(RunsRepository.isValidDomain("abc"))
    }

    @Test
    fun updateChecker_resolvesGitHubAndHttpsJsonSourcesOnly() {
        assertEquals(
            "https://api.github.com/repos/me/runs-app/releases/latest",
            AppUpdateChecker.resolveSourceUrl("me/runs-app")
        )
        assertEquals(
            "https://api.github.com/repos/me/runs-app/releases/latest",
            AppUpdateChecker.resolveSourceUrl("https://github.com/me/runs-app")
        )
        assertEquals(
            "https://example.com/runs/update.json",
            AppUpdateChecker.resolveSourceUrl("https://example.com/runs/update.json")
        )
        assertEquals(
            "https://api.github.com/repos/kiyico846-sketch/runs/releases/latest",
            AppUpdateChecker.resolveSourceUrl("https://github.com/kiyico846-sketch/runs")
        )
        assertEquals(
            "https://api.github.com/repos/kiyico846-sketch/runs/releases/latest",
            AppUpdateChecker.resolveSourceUrl("kiyico846-sketch/runs")
        )
        assertNull(AppUpdateChecker.resolveSourceUrl("http://example.com/update.json"))
        assertNull(AppUpdateChecker.resolveSourceUrl("not a url"))
    }

    @Test
    fun updateChecker_comparesVersionsAndParsesPayloads() {
        val customJson = """
            {"versionName":"v1.2.0","versionCode":2,"notes":"Novos recursos","downloadUrl":"https://example.com/runs.apk"}
        """.trimIndent()
        val parsedCustom = AppUpdateChecker.parseResponse(customJson, "https://example.com/update.json")
        assertNotNull(parsedCustom)
        assertEquals("1.2.0", parsedCustom!!.versionName)
        assertTrue(AppUpdateChecker.isNewerVersion(parsedCustom, "1.0", 1))
        assertFalse(AppUpdateChecker.isNewerVersion(parsedCustom, "1.2.0", 2))

        val insecureJson = """
            {"versionName":"2.0.0","downloadUrl":"http://example.com/runs.apk"}
        """.trimIndent()
        assertNull(AppUpdateChecker.parseResponse(insecureJson, "https://example.com/update.json"))

        val ghJson = """
            {
              "tag_name": "v1.5.1",
              "body": "Correções de desempenho",
              "html_url": "https://github.com/me/runs/releases/tag/v1.5.1",
              "assets": [
                {"name": "runs-v1.5.1.apk", "browser_download_url": "https://github.com/me/runs/releases/download/v1.5.1/runs-v1.5.1.apk"}
              ]
            }
        """.trimIndent()
        val parsedGh = AppUpdateChecker.parseResponse(ghJson, "https://api.github.com/repos/me/runs/releases/latest")
        assertNotNull(parsedGh)
        assertTrue(parsedGh!!.isGitHubRelease)
        assertTrue(parsedGh.isDirectApk)
        assertEquals("1.5.1", parsedGh.versionName)
        assertTrue(parsedGh.downloadUrl.endsWith(".apk"))
        assertTrue(AppUpdateChecker.isNewerVersion(parsedGh, "1.0", 1))
    }

    @Test
    fun updateChecker_validatesDirectApkAndZipMagicHeader() {
        assertTrue(AppUpdateChecker.isDirectApkUrl("https://github.com/me/runs/releases/download/v1.2/runs.apk?token=1"))
        assertFalse(AppUpdateChecker.isDirectApkUrl("https://github.com/me/runs/releases/tag/v1.2"))
        assertFalse(AppUpdateChecker.isDirectApkUrl("http://example.com/runs.apk"))
        assertEquals("runs-update-1.2.3.apk", AppUpdateChecker.sanitizedApkFileName("v1.2.3"))

        val tempDir = java.nio.file.Files.createTempDirectory("runs_apk_test").toFile()
        try {
            val validApk = java.io.File(tempDir, "valid.apk")
            validApk.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
            assertTrue(AppUpdateChecker.hasZipMagicHeader(validApk))

            val htmlError = java.io.File(tempDir, "error.apk")
            htmlError.writeText("<html>404 Not Found</html>")
            assertFalse(AppUpdateChecker.hasZipMagicHeader(htmlError))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
