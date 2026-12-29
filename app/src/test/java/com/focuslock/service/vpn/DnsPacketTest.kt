package com.focuslock.service.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DnsPacketTest {

    private fun sampleQuery(): ByteArray = byteArrayOf(
        0x12, 0x34, // ID
        0x01, 0x00, // RD=1
        0x00, 0x01, // QDCOUNT=1
        0x00, 0x00, // ANCOUNT=0
        0x00, 0x00, // NSCOUNT=0
        0x00, 0x00, // ARCOUNT=0
        0x07, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(),
        0x03, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
        0x00,
        0x00, 0x01, // A
        0x00, 0x01  // IN
    )

    @Test
    fun buildNxDomainResponseSetsRcode3() {
        val query = sampleQuery()
        val resp = DnsPacket.buildNxDomainResponse(query, query.size)
        assertNotNull(resp)
        assertEquals(0x12.toByte(), resp!![0])
        assertEquals(0x34.toByte(), resp[1])
        assertEquals(3, resp[3].toInt() and 0x0F)
    }

    @Test
    fun buildServFailResponseSetsRcode2AndPreservesId() {
        val query = sampleQuery()
        val resp = DnsPacket.buildServFailResponse(query, query.size)
        assertNotNull(resp)
        assertEquals(0x12.toByte(), resp!![0])
        assertEquals(0x34.toByte(), resp[1])
        assertEquals(0x81.toByte(), resp[2]) // QR=1, RD=1
        assertEquals(0x82.toByte(), resp[3]) // RA=1, RCODE=2 (SERVFAIL)
    }

    @Test
    fun buildServFailResponseRejectsTruncatedPacket() {
        assertNull(DnsPacket.buildServFailResponse(byteArrayOf(1, 2, 3), 3))
    }

    @Test
    fun buildNxDomainAndServFailTruncateTrailingEdns0Record() {
        val base = sampleQuery()
        // Add ARCOUNT=1 and a fake 11-byte OPT record
        val withEdns = base.copyOf(base.size + 11)
        withEdns[11] = 1
        withEdns[base.size] = 0 // root name
        withEdns[base.size + 2] = 41 // OPT type

        val nx = DnsPacket.buildNxDomainResponse(withEdns, withEdns.size)
        val sf = DnsPacket.buildServFailResponse(withEdns, withEdns.size)
        assertNotNull(nx)
        assertNotNull(sf)
        assertEquals(base.size, nx!!.size)
        assertEquals(base.size, sf!!.size)
        assertEquals(0, nx[11].toInt())
        assertEquals(0, sf[11].toInt())
    }
}
