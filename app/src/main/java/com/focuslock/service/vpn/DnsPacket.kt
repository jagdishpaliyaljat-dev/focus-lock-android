package com.focuslock.service.vpn

import java.nio.ByteBuffer

data class DnsQuery(val transactionId: Int, val name: String, val type: Int, val clazz: Int, val raw: ByteArray)

object DnsPacket {
    fun parseQuery(packet: ByteArray, length: Int): DnsQuery? {
        if (length < 12) return null
        val buffer = ByteBuffer.wrap(packet, 0, length)
        val id = buffer.short.toInt() and 0xFFFF
        val flags = buffer.short.toInt() and 0xFFFF
        val qdCount = buffer.short.toInt() and 0xFFFF
        buffer.short // ancount
        buffer.short // nscount
        buffer.short // arcount
        if (qdCount < 1) return null

        val name = readName(buffer, packet, length) ?: return null
        if (buffer.remaining() < 4) return null
        val type = buffer.short.toInt() and 0xFFFF
        val clazz = buffer.short.toInt() and 0xFFFF
        return DnsQuery(id, name, type, clazz, packet.copyOf(length))
    }

    private fun readName(buffer: ByteBuffer, packet: ByteArray, length: Int): String? {
        val labels = mutableListOf<String>()
        var jumps = 0
        var pos = buffer.position()
        var jumped = false
        while (pos < length) {
            val len = packet[pos].toInt() and 0xFF
            if (len == 0) {
                if (!jumped) buffer.position(pos + 1)
                return labels.joinToString(".")
            }
            if ((len and 0xC0) == 0xC0) {
                if (pos + 1 >= length) return null
                val pointer = ((len and 0x3F) shl 8) or (packet[pos + 1].toInt() and 0xFF)
                if (!jumped) buffer.position(pos + 2)
                pos = pointer
                jumped = true
                if (++jumps > 10) return null
                continue
            }
            pos++
            if (pos + len > length) return null
            labels.add(String(packet, pos, len, Charsets.US_ASCII))
            pos += len
            if (!jumped) buffer.position(pos)
        }
        return null
    }

    /** Returns the end offset of the DNS question section (12 + QNAME + QTYPE + QCLASS), or null if malformed. */
    private fun findQuestionEnd(packet: ByteArray, length: Int): Int? {
        if (length < 12) return null
        val qdCount = ((packet[4].toInt() and 0xFF) shl 8) or (packet[5].toInt() and 0xFF)
        var pos = 12
        repeat(qdCount) {
            var safety = 0
            while (pos < length && safety++ < 128) {
                val len = packet[pos].toInt() and 0xFF
                if (len == 0) {
                    pos++
                    break
                }
                if ((len and 0xC0) == 0xC0) {
                    if (pos + 1 >= length) return null
                    pos += 2
                    break
                }
                pos += 1 + len
            }
            if (pos + 4 > length) return null
            pos += 4 // QTYPE + QCLASS
        }
        return pos
    }

    fun buildNxDomainResponse(query: ByteArray, queryLength: Int): ByteArray? {
        if (queryLength < 12) return null
        // Truncate any trailing EDNS0 OPT/additional records since ANCOUNT/NSCOUNT/ARCOUNT are zeroed.
        val outLen = findQuestionEnd(query, queryLength) ?: queryLength
        val out = query.copyOf(outLen)
        // Set QR=1, opcode same, AA=1, RD copied, RA=1, RCODE=3 (NXDOMAIN)
        val rd = (out[2].toInt() and 0x01)
        out[2] = (0x84 or rd).toByte() // 10000100
        out[3] = 0x83.toByte()       // RA=1, RCODE=3
        // ANCOUNT/NSCOUNT/ARCOUNT = 0
        out[6] = 0; out[7] = 0
        out[8] = 0; out[9] = 0
        out[10] = 0; out[11] = 0
        return out
    }

    fun buildServFailResponse(query: ByteArray, queryLength: Int): ByteArray? {
        if (queryLength < 12) return null
        val outLen = findQuestionEnd(query, queryLength) ?: queryLength
        val out = query.copyOf(outLen)
        // Set QR=1, RD copied, RA=1, RCODE=2 (SERVFAIL) so clients retry instead of caching NXDOMAIN
        val rd = (out[2].toInt() and 0x01)
        out[2] = (0x80 or rd).toByte()
        out[3] = 0x82.toByte()
        out[6] = 0; out[7] = 0
        out[8] = 0; out[9] = 0
        out[10] = 0; out[11] = 0
        return out
    }

    fun buildAResponse(query: ByteArray, queryLength: Int, ipv4: String): ByteArray? {
        val q = parseQuery(query, queryLength) ?: return null
        if (queryLength < 12) return null
        val ipParts = ipv4.split(".").mapNotNull { it.toIntOrNull() }
        if (ipParts.size != 4) return null

        val questionEnd = findQuestionEnd(query, queryLength) ?: queryLength
        val questionLen = questionEnd - 12
        val answerLen = 16
        val out = ByteArray(12 + questionLen + answerLen)
        val qid = q.transactionId
        out[0] = ((qid shr 8) and 0xFF).toByte()
        out[1] = (qid and 0xFF).toByte()
        val rd = (query[2].toInt() and 0x01)
        out[2] = (0x80 or rd).toByte() // QR=1, RD preserved
        out[3] = 0x80.toByte() // RA=1, RCODE=0
        out[4] = 0; out[5] = 1 // QDCOUNT
        out[6] = 0; out[7] = 1 // ANCOUNT
        // NSCOUNT/ARCOUNT already 0

        System.arraycopy(query, 12, out, 12, questionLen)
        val ansOffset = 12 + questionLen
        // name pointer to offset 12
        out[ansOffset] = 0xC0.toByte(); out[ansOffset + 1] = 0x0C
        // type A
        out[ansOffset + 2] = 0; out[ansOffset + 3] = 1
        // class IN
        out[ansOffset + 4] = 0; out[ansOffset + 5] = 1
        // ttl 300
        out[ansOffset + 6] = 0; out[ansOffset + 7] = 0; out[ansOffset + 8] = 0x01; out[ansOffset + 9] = 0x2C
        // rdlength 4
        out[ansOffset + 10] = 0; out[ansOffset + 11] = 4
        out[ansOffset + 12] = ipParts[0].toByte()
        out[ansOffset + 13] = ipParts[1].toByte()
        out[ansOffset + 14] = ipParts[2].toByte()
        out[ansOffset + 15] = ipParts[3].toByte()

        return out
    }
}
