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
import androidx.core.content.ContextCompat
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
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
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
    private val reconfiguring = AtomicBoolean(false)
    @Volatile private var zeroInternetMode: Boolean = false
    @Volatile private var tunnelIsOffline: Boolean = false
    private var readerThread: Thread? = null
    private var executor: ExecutorService = Executors.newFixedThreadPool(WORKER_THREADS)
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught coroutine error in FilteringVpnService")
    }
    private var scope: CoroutineScope = newScope()

    private val recentLoggedDomains = ConcurrentHashMap<String, Long>()
    private val dnsCache: MutableMap<String, CachedDnsResponse> = Collections.synchronizedMap(
        object : LinkedHashMap<String, CachedDnsResponse>(MAX_DNS_CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedDnsResponse>?): Boolean {
                return size > MAX_DNS_CACHE_SIZE
            }
        }
    )

    private data class CachedDnsResponse(val payload: ByteArray, val expiresAtElapsed: Long)

    private fun newScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    override fun onCreate() {
        super.onCreate()
        runCatching { createChannel() }
            .onFailure { Timber.w(it, "Failed to create VPN notification channel") }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        if (intent?.hasExtra(EXTRA_OFFLINE_MODE) == true) {
            zeroInternetMode = intent.getBooleanExtra(EXTRA_OFFLINE_MODE, false)
        }
        if (!startForegroundSafe()) {
            _isRunning.value = false
            _lastError.value = "Could not start VPN foreground service on this device."
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (running.get()) {
            if (intent?.action == ACTION_REFRESH && zeroInternetMode != tunnelIsOffline) {
                reconfigureTunnel(zeroInternetMode)
            }
            return START_STICKY
        }
        startVpn()
        return START_STICKY
    }

    override fun onTimeout(startId: Int) {
        Timber.w("FilteringVpnService hit foreground timeout; stopping cleanly")
        stopVpn()
    }

    private fun startForegroundSafe(): Boolean {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val typedOk = runCatching {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
                true
            }.onFailure {
                Timber.w(it, "VPN startForeground(dataSync) failed; trying default")
            }.getOrDefault(false)
            if (typedOk) return true
        }
        return runCatching {
            startForeground(NOTIFICATION_ID, notification)
            true
        }.onFailure {
            Timber.e(it, "VPN startForeground failed")
        }.getOrDefault(false)
    }

    private fun establishTunnel(offlineMode: Boolean): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession(if (offlineMode) "Focus Lock Offline" else "Focus Lock Filter")
            .addAddress("10.0.0.2", 24)
            .addDnsServer(VPN_DNS)
            .setBlocking(true)

        if (offlineMode) {
            // Full default routes blackhole all outbound IPv4/IPv6 traffic so cached DNS
            // and direct IP connections cannot bypass Zero-Internet study mode.
            builder.addRoute("0.0.0.0", 0)
            runCatching { builder.addAddress("fd00::2", 128) }
            runCatching { builder.addRoute("::", 0) }
        } else {
            builder.addRoute(VPN_DNS, 32)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }
        // Keep Focus Lock's own sockets outside the tunnel to avoid self-loops on strict OEM ROMs.
        runCatching { builder.addDisallowedApplication(packageName) }

        return runCatching { builder.establish() }
            .onFailure { Timber.e(it, "Exception establishing VPN interface (offline=$offlineMode)") }
            .getOrNull()
    }

    @Synchronized
    private fun reconfigureTunnel(offlineMode: Boolean) {
        if (!running.get() || offlineMode == tunnelIsOffline) return
        if (!reconfiguring.compareAndSet(false, true)) return
        try {
            val newFd = establishTunnel(offlineMode)
            if (newFd == null) {
                Timber.w("Failed to reconfigure VPN tunnel to offline=$offlineMode")
                return
            }
            val oldFd = vpnInterface
            val oldReader = readerThread
            vpnInterface = newFd
            tunnelIsOffline = offlineMode
            zeroInternetMode = offlineMode
            _zeroInternetActive.value = offlineMode
            dnsCache.clear()
            runCatching { oldFd?.close() }
            runCatching { oldReader?.interrupt() }
            updateNotification(offlineMode = offlineMode, downloadWindowOpen = false)
            startReaderLoop(newFd)
            Timber.i("FilteringVpnService tunnel switched to offline=$offlineMode")
        } finally {
            reconfiguring.set(false)
        }
    }

    private fun startReaderLoop(fd: ParcelFileDescriptor): Boolean {
        return runCatching {
            val t = Thread({ runLoop(fd) }, "focuslock-vpn-reader").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY + 1
            }
            readerThread = t
            t.start()
            true
        }.onFailure {
            Timber.e(it, "Failed to start VPN reader thread")
        }.getOrDefault(false)
    }

    private fun startVpn() {
        if (executor.isShutdown || executor.isTerminated) {
            executor = Executors.newFixedThreadPool(WORKER_THREADS)
        }
        if (!scope.isActive) {
            scope = newScope()
        }
        _lastError.value = null

        val initialOffline = zeroInternetMode
        val fd = establishTunnel(initialOffline)
        if (fd == null) {
            Timber.e("Failed to establish VPN")
            _isRunning.value = false
            _zeroInternetActive.value = false
            _lastError.value = "VPN could not start. Check that no other VPN is active and allow Focus Lock VPN."
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return
        }

        vpnInterface = fd
        tunnelIsOffline = initialOffline
        _zeroInternetActive.value = initialOffline
        running.set(true)
        _isRunning.value = true
        updateNotification(offlineMode = initialOffline, downloadWindowOpen = false)
        Timber.i("FilteringVpnService started (offline=$initialOffline)")

        // Load baseline adult list and reactively keep rule domains + keywords + website allowlist in sync.
        // Only invalidate DNS cache when blocking rules actually change (not on unrelated pref/timer ticks).
        scope.launch {
            runCatching { blocklistManager.loadAdultBlocklist() }
            var lastSignature: Pair<Set<String>, Set<String>>? = null
            runCatching {
                ruleRepository.getEnabledRules().collectLatest { rules ->
                    val domains = rules.flatMapTo(mutableListOf()) { it.blockedDomains }
                    val keywords = rules.flatMapTo(mutableListOf()) { it.blockedKeywords }
                    val sig = domains.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet() to
                        keywords.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                    if (sig != lastSignature) {
                        lastSignature = sig
                        blocklistManager.updateCustomRules(domains, keywords)
                        dnsCache.clear()
                    }
                }
            }.onFailure { Timber.w(it, "VPN rules collector failed") }
        }
        scope.launch {
            var lastAllowlist: Pair<Boolean, Set<String>>? = null
            var lastOffline: Boolean? = null
            var lastDownloadOpen: Boolean? = null
            runCatching {
                securityStateStore.focusModePrefsFlow.collectLatest { prefs ->
                    val sig = prefs.websiteAllowlistEnabled to prefs.allowedWebsites
                    if (sig != lastAllowlist) {
                        lastAllowlist = sig
                        blocklistManager.updateWebsiteAllowlist(
                            enabled = prefs.websiteAllowlistEnabled,
                            allowedDomains = prefs.allowedWebsites
                        )
                        dnsCache.clear()
                    }
                    val nowEpoch = System.currentTimeMillis()
                    val wantOffline = prefs.isZeroInternetBlockingNow(nowEpoch)
                    val downloadOpen = prefs.offlineState.zeroInternetEnabled && !wantOffline
                    if (lastOffline != wantOffline) {
                        lastOffline = wantOffline
                        zeroInternetMode = wantOffline
                        if (wantOffline != tunnelIsOffline) {
                            reconfigureTunnel(wantOffline)
                        }
                    }
                    if (lastDownloadOpen != downloadOpen) {
                        lastDownloadOpen = downloadOpen
                        updateNotification(offlineMode = wantOffline, downloadWindowOpen = downloadOpen)
                    }
                }
            }.onFailure { Timber.w(it, "VPN website allowlist/offline collector failed") }
        }

        // Dedicated reader thread so upstream DNS timeouts never starve tunnel packet reads.
        if (!startReaderLoop(fd)) {
            stopVpn()
        }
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
            if (running.get() && !executor.isShutdown) {
                runCatching {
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

        if (zeroInternetMode) {
            // Immediately reply NXDOMAIN without touching upstream DNS so offline apps fail fast.
            val nx = DnsPacket.buildNxDomainResponse(dnsPayload, dnsLength) ?: return
            val responsePacket = buildUdpResponse(dstIp, srcIp, dstPort, srcPort, nx)
            synchronized(output) {
                runCatching { output.write(responsePacket) }
            }
            return
        }

        val query = DnsPacket.parseQuery(dnsPayload, dnsLength)
        val host = query?.name

        val blockReason = if (host != null) {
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
                // Return SERVFAIL on transient upstream failures so browsers retry instead of caching NXDOMAIN.
                forwarded ?: DnsPacket.buildServFailResponse(dnsPayload, dnsLength) ?: return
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
        if (recentLoggedDomains.size > MAX_RECENT_LOGGED_DOMAINS) {
            recentLoggedDomains.entries.removeIf { now - it.value >= DOMAIN_LOG_THROTTLE_MS }
        }
        recentLoggedDomains[normalized] = now

        val blockType = when (reason) {
            BlocklistManager.BlockReason.ADULT_DOMAIN,
            BlocklistManager.BlockReason.ADULT_KEYWORD -> BlockType.ADULT_CONTENT
            BlocklistManager.BlockReason.CUSTOM_DOMAIN,
            BlocklistManager.BlockReason.CUSTOM_KEYWORD,
            BlocklistManager.BlockReason.WEBSITE_ALLOWLIST -> BlockType.WEBSITE_ACCESS
        }
        if (!scope.isActive) return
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
        for (upstream in UPSTREAM_DNS_ADDRESSES) {
            val result = try {
                DatagramSocket().use { socket ->
                    protect(socket)
                    socket.soTimeout = UPSTREAM_TIMEOUT_MS
                    socket.send(DatagramPacket(payload, payload.size, upstream, 53))
                    val buf = ByteArray(4096)
                    val resp = DatagramPacket(buf, buf.size)
                    socket.receive(resp)
                    buf.copyOf(resp.length)
                }
            } catch (t: Throwable) {
                Timber.w(t, "DNS forward failed for ${upstream.hostAddress}")
                null
            }
            if (result != null) return result
        }
        return null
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
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(
        offlineMode: Boolean = zeroInternetMode,
        downloadWindowOpen: Boolean = false
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 2, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = when {
            offlineMode -> "Zero-Internet mode active — offline study"
            downloadWindowOpen -> "Download allowance open — auto-cuts when timer ends"
            else -> "Website & adult DNS shield is active"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification(offlineMode: Boolean, downloadWindowOpen: Boolean) {
        if (!running.get()) return
        runCatching {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            manager.notify(NOTIFICATION_ID, buildNotification(offlineMode, downloadWindowOpen))
        }
    }

    private fun stopVpn() {
        val wasRunning = running.getAndSet(false)
        _isRunning.value = false
        _zeroInternetActive.value = false
        tunnelIsOffline = false
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        runCatching { readerThread?.interrupt() }
        readerThread = null
        dnsCache.clear()
        runCatching { executor.shutdownNow() }
        scope.cancel()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
        if (wasRunning) {
            Timber.i("FilteringVpnService stopped")
        }
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    override fun onRevoke() {
        _lastError.value = "VPN permission was revoked or replaced by another VPN."
        stopVpn()
        super.onRevoke()
    }

    companion object {
        const val ACTION_STOP = "com.focuslock.action.STOP_VPN"
        const val ACTION_REFRESH = "com.focuslock.action.REFRESH_VPN"
        const val EXTRA_OFFLINE_MODE = "com.focuslock.extra.OFFLINE_MODE"
        const val CHANNEL_ID = "focus_lock_vpn"
        const val NOTIFICATION_ID = 1003
        private const val VPN_DNS = "10.0.0.1"
        private val UPSTREAM_DNS_ADDRESSES: List<InetAddress> by lazy {
            listOf(
                "185.228.168.168", // CleanBrowsing Family primary
                "185.228.169.168", // CleanBrowsing Family secondary
                "1.1.1.3",         // Cloudflare Family (malware + adult)
                "9.9.9.9"          // Quad9 fallback
            ).mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
        }
        private const val UPSTREAM_TIMEOUT_MS = 2_000
        private const val WORKER_THREADS = 4
        private const val MAX_DNS_CACHE_SIZE = 512
        private const val MAX_RECENT_LOGGED_DOMAINS = 256
        private const val DNS_CACHE_TTL_MS = 60_000L
        private const val DOMAIN_LOG_THROTTLE_MS = 30_000L

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _zeroInternetActive = MutableStateFlow(false)
        val zeroInternetActive: StateFlow<Boolean> = _zeroInternetActive.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        fun prepareIntent(context: Context) = runCatching { prepare(context) }.getOrNull()

        fun clearError() {
            _lastError.value = null
        }

        fun start(context: Context, offlineMode: Boolean? = null) {
            _lastError.value = null
            runCatching {
                val intent = Intent(context, FilteringVpnService::class.java).apply {
                    if (offlineMode != null) putExtra(EXTRA_OFFLINE_MODE, offlineMode)
                }
                ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                _lastError.value = "Could not start VPN service: ${it.message ?: "restricted by system"}"
                Timber.w(it, "Could not start FilteringVpnService")
            }
        }

        fun refreshMode(context: Context, offlineMode: Boolean) {
            runCatching {
                val intent = Intent(context, FilteringVpnService::class.java).apply {
                    action = ACTION_REFRESH
                    putExtra(EXTRA_OFFLINE_MODE, offlineMode)
                }
                if (_isRunning.value) {
                    context.startService(intent)
                } else if (offlineMode && prepareIntent(context) == null) {
                    ContextCompat.startForegroundService(context, intent)
                }
            }.onFailure { Timber.w(it, "Could not refresh FilteringVpnService mode") }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, FilteringVpnService::class.java).apply { action = ACTION_STOP }
                context.startService(intent)
            }.onFailure { Timber.w(it, "Could not stop FilteringVpnService") }
        }
    }
}
