package com.focuslock.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.focuslock.R
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import com.focuslock.presentation.ui.MainActivity
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.vpn.BlocklistManager
import com.focuslock.service.vpn.DnsPacket
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@AndroidEntryPoint
class FilteringVpnService : VpnService() {

    @Inject lateinit var blocklistManager: BlocklistManager
    @Inject lateinit var ruleRepository: RuleRepository
    @Inject lateinit var securityStateStore: SecurityStateStore
    @Inject lateinit var blockLogRepository: BlockLogRepository

    private var vpnInterface: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)
    private var executor: ExecutorService = Executors.newFixedThreadPool(WORKER_THREADS)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var upstreamDns: String = CLEANBROWSING_FAMILY_DNS
    @Volatile private var emergencyUnlockUntilElapsed: Long = 0L

    private val recentLoggedDomains = ConcurrentHashMap<String, Long>()
    private val dnsCache: MutableMap<String, CachedDnsResponse> = Collections.synchronizedMap(
        object : LinkedHashMap<String, CachedDnsResponse>(MAX_DNS_CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedDnsResponse>?): Boolean {
                return size > MAX_DNS_CACHE_SIZE
            }
        }
    )

    private data class CachedDnsResponse(val payload: ByteArray, val expiresAtElapsed: Long)

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        startForegroundSafe()
        if (running.get()) return START_STICKY
        startVpn()
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            }.onFailure {
                runCatching { startForeground(NOTIFICATION_ID, notification) }
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startVpn() {
        if (executor.isShutdown) {
            executor = Executors.newFixedThreadPool(WORKER_THREADS)
        }

        // Cache emergency bypass timestamp so DNS packets never block on disk I/O.
        scope.launch {
            securityStateStore.emergencyUnlockUntilFlow.collectLatest { until ->
                emergencyUnlockUntilElapsed = until
            }
        }

        // Load baseline adult list and reactively keep rule domains + keywords in sync.
        scope.launch {
            runCatching { blocklistManager.loadAdultBlocklist() }
            ruleRepository.getEnabledRules().collectLatest { rules ->
                val domains = rules.flatMap { it.blockedDomains }
                val keywords = rules.flatMap { it.blockedKeywords }
                blocklistManager.updateCustomRules(domains, keywords)
                dnsCache.clear()
            }
        }

        val builder = Builder()
            .setSession("Focus Lock Filter")
            .addAddress("10.0.0.2", 32)
            .addDnsServer(VPN_DNS)
            .addRoute(VPN_DNS, 32)
            .setBlocking(true)

        val fd = runCatching { builder.establish() }.getOrNull()
        if (fd == null) {
            Timber.e("Failed to establish VPN")
            stopForeground(STOP_FOREGROUND_REMOVE)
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

            // CRITICAL: copy packet bytes before handing off to a worker thread so the
            // next read() cannot overwrite this packet mid-parse.
            val packetCopy = packet.copyOf(length)
            if (!executor.isShutdown) {
                executor.execute {
                    try {
                        handlePacket(packetCopy, packetCopy.size, output)
                    } catch (t: Throwable) {
                        Timber.w(t, "DNS packet handling failed")
                    }
                }
            }
        }
    }

    private fun handlePacket(packet: ByteArray, length: Int, output: FileOutputStream) {
        if (length < 20) return
        val version = (packet[0].toInt() shr 4) and 0xF
        if (version != 4) return

        val headerLength = (packet[0].toInt() and 0x0F) * 4
        if (headerLength < 20 || length < headerLength + 8) return
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return // UDP only

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val udpOffset = headerLength

        val srcPort = ((packet[udpOffset].toInt() and 0xFF) shl 8) or (packet[udpOffset + 1].toInt() and 0xFF)
        val dstPort = ((packet[udpOffset + 2].toInt() and 0xFF) shl 8) or (packet[udpOffset + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val dnsOffset = udpOffset + 8
        val dnsLength = length - dnsOffset
        if (dnsLength <= 0) return

        val dnsPayload = packet.copyOfRange(dnsOffset, length)
        val query = DnsPacket.parseQuery(dnsPayload, dnsLength)
        val host = query?.name

        val remainingEmergency = emergencyUnlockUntilElapsed - SystemClock.elapsedRealtime()
        val emergencyActive = remainingEmergency in 1L..(SecurityStateStore.MAX_EMERGENCY_UNLOCK_MS + 60_000L)

        val blockReason = if (host != null && !emergencyActive) {
            blocklistManager.isBlocked(host, adultShieldEnabled = true)
        } else {
            null
        }

        val responseDns: ByteArray = if (blockReason != null && host != null) {
            Timber.i("Blocked DNS query: $host ($blockReason)")
            logBlockedDomain(host, blockReason)
            DnsPacket.buildNxDomainResponse(dnsPayload, dnsLength) ?: return
        } else {
            val cacheKey = query?.let { "${it.name.lowercase()}|${it.type}|${it.clazz}" }
            val cached = cacheKey?.let { getCachedResponse(it, dnsPayload) }
            if (cached != null) {
                cached
            } else {
                val forwarded = forwardDns(dnsPayload)
                if (forwarded != null && cacheKey != null) {
                    dnsCache[cacheKey] = CachedDnsResponse(
                        payload = forwarded,
                        expiresAtElapsed = SystemClock.elapsedRealtime() + DNS_CACHE_TTL_MS
                    )
                }
                forwarded ?: DnsPacket.buildNxDomainResponse(dnsPayload, dnsLength) ?: return
            }
        }

        val responsePacket = buildUdpResponse(dstIp, srcIp, dstPort, srcPort, responseDns)
        synchronized(output) {
            runCatching { output.write(responsePacket) }
        }
    }

    private fun getCachedResponse(cacheKey: String, queryPayload: ByteArray): ByteArray? {
        val entry = dnsCache[cacheKey] ?: return null
        if (SystemClock.elapsedRealtime() > entry.expiresAtElapsed) {
            dnsCache.remove(cacheKey)
            return null
        }
        if (entry.payload.size < 2 || queryPayload.size < 2) return null
        // Rewrite the DNS transaction ID to match the incoming query.
        return entry.payload.copyOf().also {
            it[0] = queryPayload[0]
            it[1] = queryPayload[1]
        }
    }

    private fun logBlockedDomain(host: String, reason: BlocklistManager.BlockReason) {
        val normalized = host.trim().lowercase().removeSuffix(".")
        val now = SystemClock.elapsedRealtime()
        val last = recentLoggedDomains[normalized]
        if (last != null && now - last < DOMAIN_LOG_THROTTLE_MS) return
        recentLoggedDomains[normalized] = now

        val blockType = when (reason) {
            BlocklistManager.BlockReason.ADULT_DOMAIN,
            BlocklistManager.BlockReason.ADULT_KEYWORD -> BlockType.ADULT_CONTENT
            BlocklistManager.BlockReason.CUSTOM_DOMAIN,
            BlocklistManager.BlockReason.CUSTOM_KEYWORD -> BlockType.WEBSITE_ACCESS
        }
        scope.launch {
            runCatching {
                blockLogRepository.logBlock(
                    BlockLog(
                        ruleId = null,
                        type = blockType,
                        targetPackage = null,
                        targetDomain = normalized
                    )
                )
            }
        }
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

        buf.put(0x45.toByte())
        buf.put(0x00)
        buf.putShort(totalLen.toShort())
        buf.putShort(0)
        buf.putShort(0)
        buf.put(64.toByte())
        buf.put(17.toByte())
        buf.putShort(0)
        buf.put(srcIp)
        buf.put(dstIp)

        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort((udpHeaderLen + dnsPayload.size).toShort())
        buf.putShort(0)

        buf.put(dnsPayload)

        val arr = buf.array()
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

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Focus Lock DNS Filter",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Blocks adult and distracting websites across browsers"
            setShowBadge(false)
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 2, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Website & adult DNS shield is active")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun stopVpn() {
        if (!running.getAndSet(false)) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return
        }
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        dnsCache.clear()
        executor.shutdownNow()
        scope.cancel()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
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
        const val CHANNEL_ID = "focus_lock_vpn"
        const val NOTIFICATION_ID = 1003
        private const val VPN_DNS = "10.0.0.1"
        private const val CLEANBROWSING_FAMILY_DNS = "185.228.168.168"
        private const val WORKER_THREADS = 4
        private const val MAX_DNS_CACHE_SIZE = 512
        private const val DNS_CACHE_TTL_MS = 60_000L
        private const val DOMAIN_LOG_THROTTLE_MS = 30_000L

        fun prepareIntent(context: Context) = prepare(context)

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, FilteringVpnService::class.java)
                context.startForegroundService(intent)
            }.onFailure { Timber.w(it, "Could not start FilteringVpnService") }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, FilteringVpnService::class.java).apply { action = ACTION_STOP }
                context.startService(intent)
            }.onFailure { Timber.w(it, "Could not stop FilteringVpnService") }
        }
    }
}
