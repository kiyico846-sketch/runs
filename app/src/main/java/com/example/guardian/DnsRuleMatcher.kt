package com.example.guardian

import java.net.URLDecoder
import java.text.Normalizer

data class MatchedRuleDetail(
    val kind: String, // "domain", "keyword", "doh"
    val ruleKey: String,
    val displayReason: String
)

/**
 * Parser, normalizador e construtor de respostas DNS (RFC 1035 IPv4/IPv6) + motor de matching
 * para domínios, links completos, buscas e palavras-chave.
 */
object DnsRuleMatcher {

    val KNOWN_DOH_HOSTS = setOf(
        "dns.google",
        "dns.google.com",
        "8888.google",
        "cloudflare-dns.com",
        "mozilla.cloudflare-dns.com",
        "1dot1dot1dot1.cloudflare-dns.com",
        "dns.quad9.net",
        "dns9.quad9.net",
        "doh.opendns.com",
        "dns.nextdns.io",
        "dns.adguard-dns.com",
        "dns.adguard.com",
        "doh.cleanbrowsing.org",
        "dns.controld.com"
    )

    private val SEARCH_QUERY_KEYS = setOf(
        "q", "query", "search_query", "p", "wd", "text", "k", "term", "keyword", "s"
    )

    private val URL_HOST_REGEX = Regex(
        "(?:https?://)?([a-z0-9-]+(?:\\.[a-z0-9-]+)+)(?::\\d+)?(?:/[^\\s]*)?",
        RegexOption.IGNORE_CASE
    )

    fun stripAccents(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    fun normalizeKeyword(raw: String): String {
        return stripAccents(raw)
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun compactToken(raw: String): String {
        return stripAccents(raw)
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")
    }

    /**
     * Compatibilidade retroativa: retorna string simples da regra casada.
     */
    fun matchBlockedRule(
        queriedDomain: String,
        blockedDomains: Set<String>,
        blockedKeywords: Set<String>
    ): String? {
        val detailed = matchDomainDetailed(
            queriedDomain = queriedDomain,
            blockedDomains = blockedDomains,
            blockedKeywords = blockedKeywords,
            blockKnownDoh = true
        ) ?: return null
        return detailed.displayReason
    }

    fun matchDomainDetailed(
        queriedDomain: String,
        blockedDomains: Set<String>,
        blockedKeywords: Set<String>,
        blockKnownDoh: Boolean = true
    ): MatchedRuleDetail? {
        val domain = queriedDomain.trim().lowercase().trimEnd('.')
        if (domain.isEmpty()) return null

        if (blockKnownDoh && (domain in KNOWN_DOH_HOSTS || KNOWN_DOH_HOSTS.any { domain.endsWith(".$it") })) {
            return MatchedRuleDetail("doh", domain, "doh:$domain")
        }

        // Match exato ou subdomínio para regras de host (ignora regras com '/')
        if (blockedDomains.contains(domain)) {
            return MatchedRuleDetail("domain", domain, domain)
        }
        for (rule in blockedDomains) {
            val cleanRule = rule.trim().lowercase().trimEnd('.')
            if (cleanRule.isBlank()) continue
            val ruleHost = cleanRule.substringBefore('/')
            val hasPath = cleanRule.contains('/')
            if (!hasPath && (domain == ruleHost || domain.endsWith(".$ruleHost"))) {
                return MatchedRuleDetail("domain", cleanRule, cleanRule)
            }
        }

        val compactDomain = compactToken(domain)
        for (kw in blockedKeywords) {
            val normKw = normalizeKeyword(kw)
            if (normKw.length < 3) continue
            if (normKw.contains('/')) {
                val kwHost = normKw.substringBefore('/')
                if (domain == kwHost || domain.endsWith(".$kwHost")) {
                    // Regras com path específico (ex.: youtube.com/shorts) são aplicadas no Escudo de Navegador
                    continue
                }
            }
            val compactKw = compactToken(normKw)
            val slugDash = normKw.replace(' ', '-')
            if (domain.contains(normKw) ||
                domain.contains(slugDash) ||
                (compactKw.length >= 4 && compactDomain.contains(compactKw))
            ) {
                return MatchedRuleDetail("keyword", kw.trim().lowercase(), "palavra-chave:${kw.trim().lowercase()}")
            }
        }
        return null
    }

    /**
     * Analisa URL completa, barra de pesquisa, parâmetros decodificados ou título de aba do navegador.
     */
    fun matchUrlOrTextDetailed(
        rawUrlOrBar: String,
        pageTitle: String,
        blockedDomains: Set<String>,
        blockedKeywords: Set<String>
    ): MatchedRuleDetail? {
        val cleanBar = rawUrlOrBar.trim()
        val decodedBar = safeUrlDecode(cleanBar)
        val normBar = normalizeKeyword(decodedBar)
        val normTitle = normalizeKeyword(pageTitle)

        // 1. Extrai hosts presentes na barra/URL e verifica domínios ou path rules
        for (match in URL_HOST_REGEX.findAll(cleanBar)) {
            val host = match.groupValues.getOrNull(1)?.lowercase()?.trimEnd('.') ?: continue
            // Match exato de domínio sem path
            for (rule in blockedDomains) {
                val cleanRule = rule.trim().lowercase().removePrefix("www.").trimEnd('.')
                if (cleanRule.isBlank()) continue
                val ruleHost = cleanRule.substringBefore('/')
                val rulePath = if (cleanRule.contains('/')) "/" + cleanRule.substringAfter('/') else ""
                val hostMatches = host == ruleHost || host.endsWith(".$ruleHost")
                if (hostMatches) {
                    if (rulePath.isEmpty()) {
                        return MatchedRuleDetail("domain", cleanRule, cleanRule)
                    } else if (normBar.contains(normalizeKeyword(cleanRule))) {
                        return MatchedRuleDetail("domain", cleanRule, cleanRule)
                    }
                }
            }
        }

        // 2. Extrai parâmetros de busca (?q=..., ?search_query=..., etc.)
        val queryValues = extractSearchQueryTerms(cleanBar)
        val searchableSegments = buildList {
            if (normBar.isNotBlank()) add(normBar)
            queryValues.forEach { qv ->
                val nq = normalizeKeyword(qv)
                if (nq.isNotBlank()) add(nq)
            }
        }

        // 3. Verifica palavras-chave, links parciais e nomes proibidos
        for (kw in blockedKeywords) {
            val rawKw = kw.trim().lowercase()
            val normKw = normalizeKeyword(rawKw)
            if (normKw.length < 3) continue
            val compactKw = compactToken(normKw)
            val slugDash = normKw.replace(' ', '-')

            // Match direto em URL, caminho ou termos de pesquisa
            val matchedInUrlOrSearch = searchableSegments.any { seg ->
                seg.contains(normKw) ||
                    seg.contains(slugDash) ||
                    (compactKw.length >= 4 && compactToken(seg).contains(compactKw))
            }
            if (matchedInUrlOrSearch) {
                return MatchedRuleDetail("keyword", rawKw, "palavra-chave:$rawKw")
            }

            // Match cuidadoso no título da página/aba aberta
            if (normTitle.isNotBlank()) {
                val titleMatch = if (normKw.length >= 5 || normKw.contains(' ')) {
                    normTitle.contains(normKw)
                } else {
                    Regex("(?<![\\p{L}\\p{N}])${Regex.escape(normKw)}(?![\\p{L}\\p{N}])").containsMatchIn(normTitle)
                }
                if (titleMatch) {
                    return MatchedRuleDetail("keyword", rawKw, "palavra-chave:$rawKw")
                }
            }
        }

        return null
    }

    fun extractSearchQueryTerms(rawUrl: String): List<String> {
        val queryPart = rawUrl.substringAfter('?', "")
        if (queryPart.isBlank()) return emptyList()
        val results = mutableListOf<String>()
        queryPart.substringBefore('#').split('&').forEach { pair ->
            val key = pair.substringBefore('=').lowercase()
            val value = pair.substringAfter('=', "")
            if (key in SEARCH_QUERY_KEYS && value.isNotBlank()) {
                results.add(safeUrlDecode(value))
            }
        }
        return results
    }

    private fun safeUrlDecode(raw: String): String {
        return runCatching {
            URLDecoder.decode(raw.replace("+", " "), "UTF-8")
        }.getOrDefault(raw)
    }

    /**
     * Extrai o nome de domínio (QNAME) de uma mensagem DNS a partir do offset 0 do payload DNS.
     */
    fun parseQueryDomain(dnsPayload: ByteArray, length: Int): String? {
        if (length < 13) return null
        val qdCount = ((dnsPayload[4].toInt() and 0xFF) shl 8) or (dnsPayload[5].toInt() and 0xFF)
        if (qdCount < 1) return null

        var offset = 12
        val labels = mutableListOf<String>()
        while (offset < length) {
            val labelLen = dnsPayload[offset].toInt() and 0xFF
            if (labelLen == 0) break
            if ((labelLen and 0xC0) != 0) break
            offset++
            if (offset + labelLen > length) return null
            labels.add(String(dnsPayload, offset, labelLen, Charsets.US_ASCII))
            offset += labelLen
        }
        if (labels.isEmpty()) return null
        return labels.joinToString(".").lowercase()
    }

    /**
     * Retorna o QTYPE (1 = A, 28 = AAAA, 65 = HTTPS/SVCB) e o offset imediatamente após a seção Question.
     */
    fun parseQuestionInfo(dnsPayload: ByteArray, length: Int): Pair<Int, Int>? {
        if (length < 17) return null
        var offset = 12
        while (offset < length) {
            val labelLen = dnsPayload[offset].toInt() and 0xFF
            if (labelLen == 0) {
                offset++
                break
            }
            if ((labelLen and 0xC0) != 0) {
                offset += 2
                break
            }
            offset += 1 + labelLen
        }
        if (offset + 4 > length) return null
        val qType = ((dnsPayload[offset].toInt() and 0xFF) shl 8) or (dnsPayload[offset + 1].toInt() and 0xFF)
        return qType to (offset + 4)
    }

    /**
     * Monta resposta sinkhole local com TTL=0 (0.0.0.0 para A, :: para AAAA) para evitar fallback DoH
     * e cache prolongado do navegador; usa NXDOMAIN para outros tipos de registro.
     */
    fun buildSinkholeResponse(queryPayload: ByteArray, length: Int): ByteArray {
        val qInfo = parseQuestionInfo(queryPayload, length)
            ?: return buildNxDomainResponse(queryPayload, length)
        val (qType, questionEndOffset) = qInfo
        if (qType != 1 && qType != 28) {
            return buildNxDomainResponse(queryPayload, length)
        }

        val rdataLen = if (qType == 1) 4 else 16
        val answerSize = 12 + rdataLen
        val out = ByteArray(questionEndOffset + answerSize)
        System.arraycopy(queryPayload, 0, out, 0, questionEndOffset)

        val rd = queryPayload[2].toInt() and 0x01
        out[2] = (0x80 or rd).toByte() // QR=1, AA=0, TC=0, RD=espelhado
        out[3] = 0x80.toByte() // RA=1, RCODE=0 (NOERROR)
        // ANCOUNT = 1, NSCOUNT = 0, ARCOUNT = 0
        out[6] = 0
        out[7] = 1
        out[8] = 0
        out[9] = 0
        out[10] = 0
        out[11] = 0

        var p = questionEndOffset
        // Ponteiro comprimido para QNAME no offset 12 (0xC00C)
        out[p++] = 0xC0.toByte()
        out[p++] = 0x0C.toByte()
        // TYPE
        out[p++] = ((qType ushr 8) and 0xFF).toByte()
        out[p++] = (qType and 0xFF).toByte()
        // CLASS IN (1)
        out[p++] = 0
        out[p++] = 1
        // TTL = 0 (4 bytes)
        out[p++] = 0
        out[p++] = 0
        out[p++] = 0
        out[p++] = 0
        // RDLENGTH
        out[p++] = 0
        out[p++] = rdataLen.toByte()
        // RDATA já está zerado (0.0.0.0 ou ::)
        return out
    }

    /**
     * Monta uma resposta DNS mínima com código NXDOMAIN (3) espelhando ID e pergunta original.
     */
    fun buildNxDomainResponse(queryPayload: ByteArray, length: Int): ByteArray {
        val response = queryPayload.copyOf(length)
        if (response.size >= 12) {
            val rd = queryPayload[2].toInt() and 0x01
            response[2] = (0x80 or rd).toByte()
            response[3] = 0x83.toByte()
            response[6] = 0
            response[7] = 0
            response[8] = 0
            response[9] = 0
            response[10] = 0
            response[11] = 0
        }
        return response
    }

    fun computeIpv4Checksum(packet: ByteArray, headerLength: Int): Int {
        var sum = 0
        var i = 0
        while (i < headerLength) {
            if (i != 10) {
                val word = ((packet[i].toInt() and 0xFF) shl 8) or (packet[i + 1].toInt() and 0xFF)
                sum += word
            }
            i += 2
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    fun computeIpv6UdpChecksum(packet: ByteArray, udpOffset: Int, udpLen: Int): Int {
        var sum = 0
        // Pseudo-header: src IP (16 bytes em 8..23) + dst IP (16 bytes em 24..39)
        var i = 8
        while (i < 40) {
            sum += ((packet[i].toInt() and 0xFF) shl 8) or (packet[i + 1].toInt() and 0xFF)
            i += 2
        }
        // UDP length (32-bit upper=0, lower=udpLen) + NextHeader (17)
        sum += (udpLen and 0xFFFF)
        sum += 17

        var j = udpOffset
        val end = udpOffset + udpLen
        while (j + 1 < end) {
            if (j != udpOffset + 6) {
                sum += ((packet[j].toInt() and 0xFF) shl 8) or (packet[j + 1].toInt() and 0xFF)
            }
            j += 2
        }
        if (j < end) {
            sum += ((packet[j].toInt() and 0xFF) shl 8)
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val inverted = sum.inv() and 0xFFFF
        return if (inverted == 0) 0xFFFF else inverted
    }

    /**
     * Encapsula resposta DNS em IPv4 + UDP (mantido para testes e chamadas existentes).
     */
    fun wrapDnsResponsePacket(requestPacket: ByteArray, ipHeaderLen: Int, dnsResponse: ByteArray): ByteArray {
        val udpLen = 8 + dnsResponse.size
        val totalLen = 20 + udpLen
        val out = ByteArray(totalLen)

        out[0] = 0x45.toByte()
        out[1] = 0
        out[2] = ((totalLen ushr 8) and 0xFF).toByte()
        out[3] = (totalLen and 0xFF).toByte()
        out[4] = requestPacket[4]
        out[5] = requestPacket[5]
        out[6] = 0x40.toByte()
        out[7] = 0
        out[8] = 64.toByte()
        out[9] = 17.toByte()
        System.arraycopy(requestPacket, 16, out, 12, 4)
        System.arraycopy(requestPacket, 12, out, 16, 4)
        val csum = computeIpv4Checksum(out, 20)
        out[10] = ((csum ushr 8) and 0xFF).toByte()
        out[11] = (csum and 0xFF).toByte()

        val srcPortHigh = requestPacket[ipHeaderLen]
        val srcPortLow = requestPacket[ipHeaderLen + 1]
        val dstPortHigh = requestPacket[ipHeaderLen + 2]
        val dstPortLow = requestPacket[ipHeaderLen + 3]
        out[20] = dstPortHigh
        out[21] = dstPortLow
        out[22] = srcPortHigh
        out[23] = srcPortLow
        out[24] = ((udpLen ushr 8) and 0xFF).toByte()
        out[25] = (udpLen and 0xFF).toByte()
        out[26] = 0
        out[27] = 0

        System.arraycopy(dnsResponse, 0, out, 28, dnsResponse.size)
        return out
    }

    /**
     * Encapsula resposta DNS em IPv6 + UDP invertendo src/dst e calculando checksum obrigatório.
     */
    fun wrapIpv6DnsResponsePacket(requestPacket: ByteArray, dnsResponse: ByteArray): ByteArray {
        val udpLen = 8 + dnsResponse.size
        val totalLen = 40 + udpLen
        val out = ByteArray(totalLen)

        out[0] = 0x60.toByte() // versão 6
        out[1] = 0
        out[2] = 0
        out[3] = 0
        out[4] = ((udpLen ushr 8) and 0xFF).toByte()
        out[5] = (udpLen and 0xFF).toByte()
        out[6] = 17.toByte() // Next Header: UDP
        out[7] = 64.toByte() // Hop Limit
        // Inverte src (8..23) <-> dst (24..39)
        System.arraycopy(requestPacket, 24, out, 8, 16)
        System.arraycopy(requestPacket, 8, out, 24, 16)

        // Cabeçalho UDP no offset 40
        out[40] = requestPacket[42]
        out[41] = requestPacket[43]
        out[42] = requestPacket[40]
        out[43] = requestPacket[41]
        out[44] = ((udpLen ushr 8) and 0xFF).toByte()
        out[45] = (udpLen and 0xFF).toByte()
        System.arraycopy(dnsResponse, 0, out, 48, dnsResponse.size)

        val csum = computeIpv6UdpChecksum(out, 40, udpLen)
        out[46] = ((csum ushr 8) and 0xFF).toByte()
        out[47] = (csum and 0xFF).toByte()
        return out
    }
}
