package com.example.guardian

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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.RunsApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Motor local de proteção DNS via Android VpnService (IPv4 + IPv6).
 *
 * Roteia DNS IPv4 (10.111.222.2) e IPv6 (fd00:1:111:222::2) localmente,
 * responde sinkhole TTL=0 para domínios/palavras-chave/DoH bloqueados e encaminha
 * consultas permitidas via socket protegido. Complementado pelo RunsBrowserShieldService
 * para bloqueio imediato de buscas, links e abas já abertas em navegadores.
 */
class RunsVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var loopJob: Job? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var blockedDomains: Set<String> = emptySet()

    @Volatile
    private var blockedKeywords: Set<String> = emptySet()

    @Volatile
    private var lastEventByDomain: MutableMap<String, Long> = mutableMapOf()

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RELOAD_RULES -> {
                serviceScope.launch { reloadRulesFromDb() }
                return START_STICKY
            }
        }

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgsType)
        serviceScope.launch {
            reloadRulesFromDb()
            startVpnLoop()
        }
        return START_STICKY
    }

    private suspend fun reloadRulesFromDb() {
        val repo = (application as RunsApplication).repository
        val (domains, keywords) = repo.getActiveRules()
        blockedDomains = domains.map { it.lowercase() }.toSet()
        blockedKeywords = keywords.map { it.lowercase() }.toSet()
        _activeRulesCount.value = blockedDomains.size + blockedKeywords.size
    }

    private fun startVpnLoop() {
        if (vpnInterface != null && loopJob?.isActive == true) return

        val builder = Builder()
            .setSession("Runs Guardian DNS")
            .addAddress("10.111.222.1", 32)
            .addDnsServer("10.111.222.2")
            .addRoute("10.111.222.2", 32)
            .addAddress("fd00:1:111:222::1", 128)
            .addDnsServer("fd00:1:111:222::2")
            .addRoute("fd00:1:111:222::2", 128)
            .setMtu(1500)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { builder.setMetered(false) }
        }

        runCatching {
            builder.addDisallowedApplication(packageName)
        }

        val pfd = runCatching { builder.establish() }.getOrNull() ?: run {
            _isRunning.value = false
            stopSelf()
            return
        }

        vpnInterface = pfd
        _isRunning.value = true

        loopJob = serviceScope.launch {
            val input = FileInputStream(pfd.fileDescriptor)
            val output = FileOutputStream(pfd.fileDescriptor)
            val buffer = ByteArray(32767)
            val primaryUpstream = InetAddress.getByName("1.1.1.1")
            val secondaryUpstream = InetAddress.getByName("1.0.0.1")

            while (isActive) {
                val readLen = runCatching { input.read(buffer) }.getOrDefault(-1)
                if (readLen <= 0) {
                    if (readLen < 0) break
                    continue
                }
                handleIpPacket(buffer, readLen, output, primaryUpstream, secondaryUpstream)
            }
        }
    }

    private fun handleIpPacket(
        packet: ByteArray,
        length: Int,
        output: FileOutputStream,
        primaryUpstream: InetAddress,
        secondaryUpstream: InetAddress
    ) {
        if (length < 20) return
        val version = (packet[0].toInt() ushr 4) and 0x0F
        when (version) {
            4 -> handleIpv4Packet(packet, length, output, primaryUpstream, secondaryUpstream)
            6 -> handleIpv6Packet(packet, length, output, primaryUpstream, secondaryUpstream)
        }
    }

    private fun handleIpv4Packet(
        packet: ByteArray,
        length: Int,
        output: FileOutputStream,
        primaryUpstream: InetAddress,
        secondaryUpstream: InetAddress
    ) {
        if (length < 28) return
        val ipHeaderLen = (packet[0].toInt() and 0x0F) * 4
        if (ipHeaderLen < 20 || length < ipHeaderLen + 8) return
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return // UDP apenas

        val dstPort = ((packet[ipHeaderLen + 2].toInt() and 0xFF) shl 8) or
            (packet[ipHeaderLen + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val dnsOffset = ipHeaderLen + 8
        val dnsLen = length - dnsOffset
        if (dnsLen < 12) return

        val dnsPayload = packet.copyOfRange(dnsOffset, dnsOffset + dnsLen)
        val responseDns = resolveDnsPayload(dnsPayload, dnsLen, primaryUpstream, secondaryUpstream) ?: return
        val responsePacket = DnsRuleMatcher.wrapDnsResponsePacket(packet, ipHeaderLen, responseDns)
        runCatching { output.write(responsePacket) }
    }

    private fun handleIpv6Packet(
        packet: ByteArray,
        length: Int,
        output: FileOutputStream,
        primaryUpstream: InetAddress,
        secondaryUpstream: InetAddress
    ) {
        if (length < 48) return
        val nextHeader = packet[6].toInt() and 0xFF
        if (nextHeader != 17) return // UDP direto no cabeçalho base
        val dstPort = ((packet[42].toInt() and 0xFF) shl 8) or (packet[43].toInt() and 0xFF)
        if (dstPort != 53) return

        val dnsOffset = 48
        val dnsLen = length - dnsOffset
        if (dnsLen < 12) return

        val dnsPayload = packet.copyOfRange(dnsOffset, dnsOffset + dnsLen)
        val responseDns = resolveDnsPayload(dnsPayload, dnsLen, primaryUpstream, secondaryUpstream) ?: return
        val responsePacket = DnsRuleMatcher.wrapIpv6DnsResponsePacket(packet, responseDns)
        runCatching { output.write(responsePacket) }
    }

    private fun resolveDnsPayload(
        dnsPayload: ByteArray,
        dnsLen: Int,
        primaryUpstream: InetAddress,
        secondaryUpstream: InetAddress
    ): ByteArray? {
        val queriedDomain = DnsRuleMatcher.parseQueryDomain(dnsPayload, dnsLen) ?: return null
        val matched = DnsRuleMatcher.matchDomainDetailed(
            queriedDomain = queriedDomain,
            blockedDomains = blockedDomains,
            blockedKeywords = blockedKeywords,
            blockKnownDoh = true
        )

        return if (matched != null) {
            if (matched.kind != "doh") {
                _blockedCountSession.value += 1
                val now = System.currentTimeMillis()
                val lastAt = lastEventByDomain[queriedDomain] ?: 0L
                if (now - lastAt > 4_000L) {
                    lastEventByDomain[queriedDomain] = now
                    serviceScope.launch {
                        val repo = (application as RunsApplication).repository
                        repo.recordRuleBlocked(
                            kind = matched.kind,
                            ruleKey = matched.ruleKey,
                            targetLabel = queriedDomain,
                            detail = "Bloqueado via DNS (${matched.displayReason})"
                        )
                    }
                }
            }
            DnsRuleMatcher.buildSinkholeResponse(dnsPayload, dnsLen)
        } else {
            forwardDnsQuery(dnsPayload, primaryUpstream)
                ?: forwardDnsQuery(dnsPayload, secondaryUpstream)
        }
    }

    private fun forwardDnsQuery(queryPayload: ByteArray, upstream: InetAddress): ByteArray? {
        return runCatching {
            DatagramSocket().use { socket ->
                protect(socket)
                socket.soTimeout = 3000
                val reqPacket = DatagramPacket(queryPayload, queryPayload.size, upstream, 53)
                socket.send(reqPacket)
                val respBuf = ByteArray(2048)
                val respPacket = DatagramPacket(respBuf, respBuf.size)
                socket.receive(respPacket)
                respBuf.copyOf(respPacket.length)
            }
        }.getOrNull()
    }

    private fun stopVpn() {
        loopJob?.cancel()
        loopJob = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        _isRunning.value = false
    }

    override fun onRevoke() {
        stopVpn()
        serviceScope.launch {
            val repo = (application as RunsApplication).repository
            repo.logEvent("TAMPER_DETECTED", "VPN Local", "Permissão de VPN foi revogada pelo sistema")
            repo.recordMascotEvent("TAMPER_DETECTED", "ALERTA", "A proteção VPN foi desativada no sistema.")
        }
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_protection_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_protection_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_runs_notification)
            .setContentTitle(getString(R.string.vpn_notification_title))
            .setContentText(getString(R.string.vpn_notification_text))
            .setContentIntent(pi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "runs_vpn_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.example.guardian.VPN_START"
        const val ACTION_STOP = "com.example.guardian.VPN_STOP"
        const val ACTION_RELOAD_RULES = "com.example.guardian.VPN_RELOAD_RULES"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _blockedCountSession = MutableStateFlow(0)
        val blockedCountSession: StateFlow<Int> = _blockedCountSession.asStateFlow()

        private val _activeRulesCount = MutableStateFlow(0)
        val activeRulesCount: StateFlow<Int> = _activeRulesCount.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, RunsVpnService::class.java).apply { action = ACTION_START }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RunsVpnService::class.java).apply { action = ACTION_STOP }
            runCatching { context.startService(intent) }
        }

        fun reloadRules(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context, RunsVpnService::class.java).apply { action = ACTION_RELOAD_RULES }
            runCatching { context.startService(intent) }
        }
    }
}
