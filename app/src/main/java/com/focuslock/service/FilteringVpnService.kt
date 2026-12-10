package com.focuslock.service

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.vpn.BlocklistManager
import com.focuslock.service.vpn.DnsPacket
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import timber.log.Timber
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@AndroidEntryPoint
class FilteringVpnService : VpnService() {

    @Inject lateinit var blocklistManager: BlocklistManager
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var ruleRepository: RuleRepository
    @Inject lateinit var securityStateStore: SecurityStateStore

    private var vpnInterface: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)
    private val executor = Executors.newCachedThreadPool()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var upstreamDns: String = CLEANBROWSING_FAMILY_DNS

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        if (running.get()) return START_STICKY
        startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        scope.launch {
            runCatching { blocklistManager.loadAdultBlocklist() }
            while (running.get()) {
                refreshCustomRules()
                kotlinx.coroutines.delay(60_000L)
            }
        }

        val builder = Builder()
            .setSession("Focus Lock Filter")
            .addAddress("10.0.0.2", 32)
            .addDnsServer(VPN_DNS)
            .addRoute(VPN_DNS, 32)
            .setBlocking(true)

        // Add common DNS route only; avoids capturing all traffic.
        val fd = runCatching { builder.establish() }.getOrNull()
        if (fd == null) {
            Timber.e("Failed to establish VPN")
            stopSelf()
            return
        }
        vpnInterface = fd
        running.set(true)
        Timber.i("FilteringVpnService started")

        executor.execute { runLoop(fd) }
    }

    private fun runLoop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val packet = ByteArray(32767)

        while (running.get()) {
            val length = try {
                input.read(packet)
            } catch (_: Throwable) {
                break
            }
            if (length <= 0) continue

            executor.execute {
                try {
                    handlePacket(packet, length, output)
                } catch (t: Throwable) {
                    Timber.w(t, "DNS packet handling failed")
                }
            }
        }
    }

    private fun handlePacket(packet: ByteArray, length: Int, output: FileOutputStream) {
        if (length < 20) return
        val version = (packet[0].toInt() shr 4) and 0xF
        if (version != 4) return // IPv4 only for Phase 4 MVP

        val headerLength = (packet[0].toInt() and 0x0F) * 4
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return // UDP only

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val udpOffset = headerLength
        if (length < udpOffset + 8) return

        val srcPort = ((packet[udpOffset].toInt() and 0xFF) shl 8) or (packet[udpOffset + 1].toInt() and 0xFF)
        val dstPort = ((packet[udpOffset + 2].toInt() and 0xFF) shl 8) or (packet[udpOffset + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val dnsOffset = udpOffset + 8
        val dnsLength = length - dnsOffset
        if (dnsLength <= 0) return

        val dnsPayload = packet.copyOfRange(dnsOffset, length)
        val query = DnsPacket.parseQuery(dnsPayload, dnsLength)
        val host = query?.name

        // Phase 5 hardening: during emergency unlock, allow all DNS (no blocking).
        val emergencyActive = runCatching { runBlocking { securityStateStore.isEmergencyUnlockActive() } }.getOrDefault(false)
        val responseDns: ByteArray = if (host != null && !emergencyActive && shouldBlock(host)) {
            Timber.i("Blocked DNS query: $host")
            DnsPacket.buildNxDomainResponse(dnsPayload, dnsLength) ?: return
        } else {
            forwardDns(dnsPayload) ?: DnsPacket.buildNxDomainResponse(dnsPayload, dnsLength) ?: return
        }

        val responsePacket = buildUdpResponse(dstIp, srcIp, dstPort, srcPort, responseDns)
        synchronized(output) {
            output.write(responsePacket)
        }
    }

    private fun shouldBlock(host: String): Boolean {
        // Adult shield is always ON by product spec; setting is kept but enforced as on.
        val adultShieldEnabled = true
        // Refresh custom rules occasionally is skipped for perf; Phase 4 MVP.
        return blocklistManager.isBlocked(host, adultShieldEnabled) != null
    }

    private fun forwardDns(payload: ByteArray): ByteArray? {
        return try {
            DatagramSocket().use { socket ->
                protect(socket)
                socket.soTimeout = 3000
                val upstream = InetAddress.getByName(upstreamDns)
                socket.send(DatagramPacket(payload, payload.size, upstream, 53))
                val buf = ByteArray(4096)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                buf.copyOf(resp.length)
            }
        } catch (t: Throwable) {
            Timber.w(t, "DNS forward failed")
            null
        }
    }

    private fun buildUdpResponse(srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int, dnsPayload: ByteArray): ByteArray {
        val ipHeaderLen = 20
        val udpHeaderLen = 8
        val totalLen = ipHeaderLen + udpHeaderLen + dnsPayload.size
        val buf = ByteBuffer.allocate(totalLen)

        // IP header
        buf.put(0x45.toByte()) // version + IHL
        buf.put(0x00) // DSCP/ECN
        buf.putShort(totalLen.toShort())
        buf.putShort(0) // ID
        buf.putShort(0) // flags/fragment
        buf.put(64.toByte()) // TTL
        buf.put(17.toByte()) // UDP
        buf.putShort(0) // checksum placeholder
        buf.put(srcIp)
        buf.put(dstIp)

        // UDP header
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort((udpHeaderLen + dnsPayload.size).toShort())
        buf.putShort(0) // UDP checksum (optional for IPv4)

        buf.put(dnsPayload)

        val arr = buf.array()
        // IP checksum
        val ipChecksum = ipChecksum(arr, 0, ipHeaderLen)
        arr[10] = ((ipChecksum shr 8) and 0xFF).toByte()
        arr[11] = (ipChecksum and 0xFF).toByte()
        return arr
    }

    private fun ipChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        while (i < offset + length) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        while (sum shr 16 != 0) {
            sum = (sum and 0xFFFF) + (sum shr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private suspend fun refreshCustomRules() {
        runCatching {
            val rules = ruleRepository.getEnabledRulesSync()
            val domains = rules.flatMap { it.blockedDomains }
            val keywords = emptyList<String>() // Phase 4: custom keyword list UI can feed this
            blocklistManager.updateCustomRules(domains, keywords)
        }.onFailure { Timber.w(it, "Failed to refresh custom domains") }
    }

    private fun stopVpn() {
        running.set(false)
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        executor.shutdownNow()
        scope.cancel()
        stopSelf()
        Timber.i("FilteringVpnService stopped")
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    companion object {
        const val ACTION_STOP = "com.focuslock.action.STOP_VPN"
        private const val VPN_DNS = "10.0.0.1"
        private const val CLEANBROWSING_FAMILY_DNS = "185.228.168.168" // family filter (adult + safe search)

        fun prepareIntent(context: android.content.Context) = prepare(context)
    }
}
