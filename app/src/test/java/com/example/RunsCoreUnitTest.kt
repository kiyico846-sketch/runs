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

    @Test
    fun updateChecker_resolvesGitHubCascadeAndArrayFallback() {
        val urls = AppUpdateChecker.resolveSourceUrls("kiyico846-sketch/runs")
        assertEquals(
            listOf(
                "https://api.github.com/repos/kiyico846-sketch/runs/releases/latest",
                "https://api.github.com/repos/kiyico846-sketch/runs/releases?per_page=10",
                "https://raw.githubusercontent.com/kiyico846-sketch/runs/main/update.json",
                "https://raw.githubusercontent.com/kiyico846-sketch/runs/master/update.json"
            ),
            urls
        )

        val releasesArrayJson = """
            [
              {
                "tag_name": "v2.0.0-draft",
                "draft": true,
                "html_url": "https://github.com/kiyico846-sketch/runs/releases/tag/v2.0.0-draft"
              },
              {
                "tag_name": "v1.3.0",
                "draft": false,
                "body": "Versão anterior",
                "html_url": "https://github.com/kiyico846-sketch/runs/releases/tag/v1.3.0",
                "assets": [
                  {"name": "runs-old.apk", "browser_download_url": "https://github.com/kiyico846-sketch/runs/releases/download/v1.3.0/runs-old.apk"}
                ]
              },
              {
                "tag_name": "v1.4.0",
                "draft": false,
                "body": "Escudo imediato e coach 24h",
                "html_url": "https://github.com/kiyico846-sketch/runs/releases/tag/v1.4.0",
                "assets": [
                  {"name": "runs-release.apk", "browser_download_url": "https://github.com/kiyico846-sketch/runs/releases/download/v1.4.0/runs-release.apk"}
                ]
              }
            ]
        """.trimIndent()
        val parsed = AppUpdateChecker.parseResponse(
            releasesArrayJson,
            "https://api.github.com/repos/kiyico846-sketch/runs/releases?per_page=10"
        )
        assertNotNull(parsed)
        assertEquals("1.4.0", parsed!!.versionName)
        assertTrue(parsed.isDirectApk)
        assertTrue(parsed.downloadUrl.endsWith("runs-release.apk"))

        // Same versionCode with higher versionName still detects update
        val sameCodeNewerName = com.example.update.AppUpdateInfo(
            versionName = "1.2.0",
            versionCode = 1,
            notes = "",
            downloadUrl = "https://example.com/runs.apk",
            isGitHubRelease = false,
            isDirectApk = true
        )
        assertTrue(AppUpdateChecker.isNewerVersion(sameCodeNewerName, "1.0", 1))
    }

    @Test
    fun dnsRuleMatcher_blocksUrlSearchesAccentedKeywordsAndOpenTabs() {
        val domains = setOf("pornhub.com", "bet365.com")
        val keywords = setOf("apostas esportivas", "conteúdo adulto", "casino", "youtube.com/shorts")

        val searchMatch = DnsRuleMatcher.matchUrlOrTextDetailed(
            rawUrlOrBar = "https://www.google.com/search?q=melhor+casa+de+apostas+esportivas+online",
            pageTitle = "Pesquisa Google",
            blockedDomains = domains,
            blockedKeywords = keywords
        )
        assertNotNull(searchMatch)
        assertEquals("keyword", searchMatch!!.kind)
        assertEquals("apostas esportivas", searchMatch.ruleKey)

        val accentedMatch = DnsRuleMatcher.matchUrlOrTextDetailed(
            rawUrlOrBar = "google.com/search?q=conteudo%20adulto%20gratis",
            pageTitle = "",
            blockedDomains = domains,
            blockedKeywords = keywords
        )
        assertNotNull(accentedMatch)
        assertEquals("conteúdo adulto", accentedMatch!!.ruleKey)

        val linkMatch = DnsRuleMatcher.matchUrlOrTextDetailed(
            rawUrlOrBar = "https://m.youtube.com/shorts/abc123",
            pageTitle = "YouTube Shorts",
            blockedDomains = domains,
            blockedKeywords = keywords
        )
        assertNotNull(linkMatch)
        assertEquals("youtube.com/shorts", linkMatch!!.ruleKey)

        val openTabMatch = DnsRuleMatcher.matchUrlOrTextDetailed(
            rawUrlOrBar = "about:blank",
            pageTitle = "Bet365 - Casino Online",
            blockedDomains = domains,
            blockedKeywords = keywords
        )
        assertNotNull(openTabMatch)
        assertEquals("casino", openTabMatch!!.ruleKey)

        val safeSearch = DnsRuleMatcher.matchUrlOrTextDetailed(
            rawUrlOrBar = "https://developer.android.com/jetpack/compose",
            pageTitle = "Jetpack Compose | Android Developers",
            blockedDomains = domains,
            blockedKeywords = keywords
        )
        assertNull(safeSearch)
    }

    @Test
    fun dnsRuleMatcher_blocksKnownDohAndBuildsTtlZeroSinkholeAndIpv6Packet() {
        val domains = setOf("pornhub.com")
        val dohMatch = DnsRuleMatcher.matchDomainDetailed(
            queriedDomain = "dns.google",
            blockedDomains = domains,
            blockedKeywords = emptySet(),
            blockKnownDoh = true
        )
        assertNotNull(dohMatch)
        assertEquals("doh", dohMatch!!.kind)

        val queryA = byteArrayOf(
            0x22, 0x11,
            0x01, 0x00,
            0x00, 0x01,
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            0x07, 'e'.code.toByte(), 'x'.code.toByte(), 'e'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte(), 'o'.code.toByte(),
            0x03, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
            0x00,
            0x00, 0x01, // A
            0x00, 0x01  // IN
        )
        val sinkholeA = DnsRuleMatcher.buildSinkholeResponse(queryA, queryA.size)
        assertEquals(queryA.size + 16, sinkholeA.size)
        assertEquals(0x80.toByte(), sinkholeA[3]) // RCODE=0 (NOERROR)
        assertEquals(1.toByte(), sinkholeA[7]) // ANCOUNT=1
        // Últimos 4 bytes (RDATA) devem ser 0.0.0.0
        assertEquals(0.toByte(), sinkholeA[sinkholeA.size - 1])
        assertEquals(0.toByte(), sinkholeA[sinkholeA.size - 4])

        // Pacote IPv6 + UDP sintético para verificar inversão e checksum não-nulo
        val reqV6 = ByteArray(48 + queryA.size)
        reqV6[0] = 0x60.toByte()
        reqV6[6] = 17.toByte()
        reqV6[23] = 1.toByte() // src ::1
        reqV6[39] = 2.toByte() // dst ::2
        reqV6[40] = 0xD0.toByte()
        reqV6[41] = 0x01.toByte()
        reqV6[43] = 53.toByte()
        val respV6 = DnsRuleMatcher.wrapIpv6DnsResponsePacket(reqV6, sinkholeA)
        assertEquals(0x60.toByte(), respV6[0])
        assertEquals(2.toByte(), respV6[23]) // src invertido = ::2
        assertEquals(1.toByte(), respV6[39]) // dst invertido = ::1
        assertEquals(53.toByte(), respV6[41]) // src port = 53
        val udpChecksum = ((respV6[46].toInt() and 0xFF) shl 8) or (respV6[47].toInt() and 0xFF)
        assertTrue(udpChecksum != 0)
    }

    @Test
    fun repository_extractsSpecificUrlPatternsOnlyWhenPathPresent() {
        assertEquals(
            "youtube.com/shorts",
            RunsRepository.extractSpecificUrlPattern("https://www.youtube.com/shorts/", "youtube.com")
        )
        assertNull(
            RunsRepository.extractSpecificUrlPattern("https://pornhub.com/", "pornhub.com")
        )
    }

    @Test
    fun mascot_stateMachineTransitionsExpressionsAndAutoReturnRules() {
        // Style is locked permanently to flat logo aesthetic
        assertEquals(
            com.example.mascot.MascotVisualStyle.AIMO_FLAT,
            com.example.mascot.MascotVisualStyle.fromKey("aimo_flat")
        )
        assertEquals(
            com.example.mascot.MascotVisualStyle.AIMO_FLAT,
            com.example.mascot.MascotVisualStyle.fromKey("unknown_style")
        )

        // All emotions share the single permanent Winners squircle body
        assertTrue(
            com.example.mascot.MascotEmotion.entries.all {
                it.shape == com.example.mascot.MascotShape.SQUIRCLE
            }
        )

        assertEquals(
            com.example.mascot.MascotExpression.ALERT_PULSE,
            com.example.mascot.MascotExpression.fromKey("alert_pulse")
        )
        assertEquals(
            com.example.mascot.MascotExpression.SUSPICIOUS_SQUINT,
            com.example.mascot.MascotExpression.fromKey("suspicious_squint")
        )
        assertEquals(
            com.example.mascot.MascotExpression.SLEEP_DRIFT,
            com.example.mascot.MascotExpression.fromKey("sleep_drift")
        )
        assertEquals(
            com.example.mascot.MascotExpression.SMILE,
            com.example.mascot.MascotExpression.fromKey("SMILE")
        )
        assertEquals(
            com.example.mascot.MascotExpression.NONE,
            com.example.mascot.MascotExpression.fromKey("invalid")
        )

        // Urgent / infraction events wake the floating overlay automatically
        assertTrue(com.example.mascot.MascotStateMachine.isInfractionOrUrgentEvent("APP_BLOCKED", "SUSPEITO"))
        assertTrue(com.example.mascot.MascotStateMachine.isInfractionOrUrgentEvent("REMOTE_ALERT", "ALERTA"))
        assertTrue(com.example.mascot.MascotStateMachine.isInfractionOrUrgentEvent("BEDTIME_STARTED", "DORMINDO"))
        assertFalse(com.example.mascot.MascotStateMachine.isInfractionOrUrgentEvent("INTERACTION_TAP", "FELIZ"))

        // Event-to-expression mapping & full transition resolution
        val blocked = com.example.mascot.MascotStateMachine.resolveTransition("DOMAIN_BLOCKED")
        assertEquals(com.example.mascot.MascotEmotion.SUSPEITO, blocked.emotion)
        assertEquals(com.example.mascot.MascotExpression.SUSPICIOUS_SQUINT, blocked.expression)
        assertTrue(blocked.wakeOverlay)
        assertTrue(com.example.mascot.MascotStateMachine.shouldAutoReturnToIdle(blocked.emotion))

        val goal = com.example.mascot.MascotStateMachine.resolveTransition("GOAL_COMPLETED")
        assertEquals(com.example.mascot.MascotEmotion.CELEBRANDO, goal.emotion)
        assertEquals(com.example.mascot.MascotExpression.SMILE, goal.expression)
        assertTrue(com.example.mascot.MascotStateMachine.shouldAutoReturnToIdle(goal.emotion))

        val sleep = com.example.mascot.MascotStateMachine.resolveTransition("BEDTIME_STARTED")
        assertEquals(com.example.mascot.MascotEmotion.DORMINDO, sleep.emotion)
        assertEquals(com.example.mascot.MascotExpression.SLEEP_DRIFT, sleep.expression)
        assertFalse(com.example.mascot.MascotStateMachine.shouldAutoReturnToIdle(sleep.emotion))

        assertEquals(
            com.example.mascot.MascotExpression.ALERT_PULSE,
            com.example.mascot.MascotStateMachine.expressionForEvent("TAMPER_DETECTED", "ALERTA")
        )
        assertEquals(
            com.example.mascot.MascotExpression.WINK,
            com.example.mascot.MascotStateMachine.expressionForEvent("INTERACTION_TAP", "CURIOSO")
        )
        assertEquals(
            com.example.mascot.MascotExpression.WAVE,
            com.example.mascot.MascotStateMachine.expressionForEvent("COACH_MESSAGE_RECEIVED", "FALANDO")
        )
    }
}
