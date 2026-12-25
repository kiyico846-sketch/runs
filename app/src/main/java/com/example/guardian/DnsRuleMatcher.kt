package com.example.guardian

/**
 * Parser e construtor de respostas DNS (RFC 1035) em Kotlin puro.
 * Permite filtragem local offline dentro do RunsVpnService sem dependências externas.
 */
object DnsRuleMatcher {

    /**
     * Verifica se um domínio deve ser bloqueado pelas regras ativas (domínios exatos/subdomínios ou palavras-chave).
     * Retorna a regra que casou ou null se permitido.
     */
    fun matchBlockedRule(
        queriedDomain: String,
        blockedDomains: Set<String>,
        blockedKeywords: Set<String>
    ): String? {
        val domain = queriedDomain.trim().lowercase().trimEnd('.')
        if (domain.isEmpty()) return null

        // Match exato ou por sufixo de subdomínio (ex.: m.pornhub.com -> pornhub.com)
        if (blockedDomains.contains(domain)) return domain
        for (rule in blockedDomains) {
            if (rule.isNotBlank() && domain.endsWith(".$rule")) {
                return rule
            }
        }

        // Match por palavra-chave no domínio
        for (kw in blockedKeywords) {
            if (kw.length >= 3 && domain.contains(kw)) {
                return "palavra-chave:$kw"
            }
        }
        return null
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
            // Ignora ponteiros de compressão inesperados em query simples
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
     * Monta uma resposta DNS mínima com código NXDOMAIN (3) espelhando ID e pergunta original.
     */
    fun buildNxDomainResponse(queryPayload: ByteArray, length: Int): ByteArray {
        val response = queryPayload.copyOf(length)
        if (response.size >= 12) {
            // Flags: QR=1 (resposta), RD=espelhado, RA=1, RCODE=3 (NXDOMAIN)
            val rd = queryPayload[2].toInt() and 0x01
            response[2] = (0x80 or rd).toByte()
            response[3] = 0x83.toByte()
            // ANCOUNT = 0, NSCOUNT = 0, ARCOUNT = 0
            response[6] = 0
            response[7] = 0
            response[8] = 0
            response[9] = 0
            response[10] = 0
            response[11] = 0
        }
        return response
    }

    /**
     * Calcula checksum RFC 1071 para cabeçalho IPv4.
     */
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

    /**
     * Encapsula uma resposta DNS em um pacote IPv4 + UDP invertendo origem/destino da requisição.
     */
    fun wrapDnsResponsePacket(requestPacket: ByteArray, ipHeaderLen: Int, dnsResponse: ByteArray): ByteArray {
        val udpLen = 8 + dnsResponse.size
        val totalLen = 20 + udpLen
        val out = ByteArray(totalLen)

        // Cabeçalho IPv4
        out[0] = 0x45.toByte() // versão 4, IHL 5 (20 bytes)
        out[1] = 0
        out[2] = ((totalLen ushr 8) and 0xFF).toByte()
        out[3] = (totalLen and 0xFF).toByte()
        out[4] = requestPacket[4]
        out[5] = requestPacket[5]
        out[6] = 0x40.toByte() // DF
        out[7] = 0
        out[8] = 64.toByte() // TTL
        out[9] = 17.toByte() // UDP
        // Inverte IP origem <-> destino
        System.arraycopy(requestPacket, 16, out, 12, 4)
        System.arraycopy(requestPacket, 12, out, 16, 4)
        val csum = computeIpv4Checksum(out, 20)
        out[10] = ((csum ushr 8) and 0xFF).toByte()
        out[11] = (csum and 0xFF).toByte()

        // Cabeçalho UDP (inverte portas origem <-> destino)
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
        out[26] = 0 // Checksum UDP opcional em IPv4
        out[27] = 0

        System.arraycopy(dnsResponse, 0, out, 28, dnsResponse.size)
        return out
    }
}
