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
            labels.add(String(packet, pos, len))
            pos += len
            if (!jumped) buffer.position(pos)
        }
        return null
    }

    fun buildNxDomainResponse(query: ByteArray, queryLength: Int): ByteArray? {
        if (queryLength < 12) return null
        val out = query.copyOf(queryLength)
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
        val out = query.copyOf(queryLength)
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

        val header = ByteArray(12)
        val qid = q.transactionId
        header[0] = ((qid shr 8) and 0xFF).toByte()
        header[1] = (qid and 0xFF).toByte()
        val rd = (query[2].toInt() and 0x01)
        header[2] = (0x80 or rd).toByte() // QR=1, RD preserved
        header[3] = 0x80.toByte() // RA=1, RCODE=0
        header[4] = 0; header[5] = 1 // QDCOUNT
        header[6] = 0; header[7] = 1 // ANCOUNT
        header[8] = 0; header[9] = 0
        header[10] = 0; header[11] = 0

        val question = query.copyOfRange(12, queryLength)
        val answer = ByteArray(2 + 2 + 2 + 4 + 2 + 4)
        // name pointer to offset 12
        answer[0] = 0xC0.toByte(); answer[1] = 0x0C
        // type A
        answer[2] = 0; answer[3] = 1
        // class IN
        answer[4] = 0; answer[5] = 1
        // ttl 300
        answer[6] = 0; answer[7] = 0; answer[8] = 0x01; answer[9] = 0x2C
        // rdlength 4
        answer[10] = 0; answer[11] = 4
        answer[12] = ipParts[0].toByte()
        answer[13] = ipParts[1].toByte()
        answer[14] = ipParts[2].toByte()
        answer[15] = ipParts[3].toByte()

        return header + question + answer
    }
}
