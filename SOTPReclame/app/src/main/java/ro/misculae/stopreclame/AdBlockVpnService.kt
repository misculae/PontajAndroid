package ro.misculae.stopreclame

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class AdBlockVpnService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)
    private val totalQueries = AtomicInteger(0)
    private val blockedQueries = AtomicInteger(0)

    @Volatile
    private var blockedDomains: Set<String> = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "adnxs.com", "adsrvr.org", "taboola.com",
        "outbrain.com", "app-measurement.com", "adcolony.com", "unityads.unity3d.com",
        "applovin.com", "vungle.com", "ironsrc.com", "chartboost.com",
        "admob.com", "adform.net", "adroll.com", "criteo.com", " branch.io"
    )

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotification()
        if (running.compareAndSet(false, true)) {
            loadBlocklist()
            startTunnel()
        }
        return START_STICKY
    }

    private fun loadBlocklist() {
        thread(name = "sotp-blocklist", isDaemon = true) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000
                    readTimeout = 20000
                    setRequestProperty("User-Agent", "SOTP-RECLAME-Android")
                }
                val downloaded = HashSet<String>(80000)
                connection.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        if (downloaded.size < 150000) {
                            val line = raw.substringBefore('#').trim()
                            if (line.isNotEmpty()) {
                                val parts = line.split(Regex("\\s+"))
                                if (parts.size >= 2) {
                                    parts.drop(1).forEach { candidate ->
                                        val domain = candidate.trim().lowercase().trimEnd('.')
                                        if (domain.contains('.') &&
                                            domain.length <= 253 &&
                                            domain.matches(Regex("[a-z0-9.-]+")) &&
                                            !domain.startsWith("localhost") &&
                                            !domain.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}"))) {
                                            downloaded.add(domain)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (downloaded.isNotEmpty()) {
                    blockedDomains = downloaded
                    getSharedPreferences("sotp_stats", MODE_PRIVATE).edit()
                        .putInt("domains", downloaded.size).apply()
                }
            } catch (_: Exception) {
                // Keep the built-in list if the download is unavailable.
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun createNotification() {
        val channel = "sotp_dns"
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(channel, "SOTP RECLAME", NotificationManager.IMPORTANCE_LOW))
        }
        val n = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, channel).setContentTitle("SOTP RECLAME activ").setContentText("Filtrare reclame și trackere prin DNS").setSmallIcon(android.R.drawable.ic_lock_lock).build()
        else Notification.Builder(this).setContentTitle("SOTP RECLAME activ").setContentText("Filtrare DNS").setSmallIcon(android.R.drawable.ic_lock_lock).build()
        startForeground(7, n)
    }

    private fun startTunnel() {
        try {
            tun = Builder()
                .setSession("SOTP RECLAME")
                .addAddress("10.10.10.1", 32)
                .addDnsServer("10.10.10.2")
                .addRoute("10.10.10.2", 32)
                .setMtu(1500)
                .establish()

            val fd = tun?.fileDescriptor ?: run { running.set(false); return }
            val input = FileInputStream(fd)
            val output = FileOutputStream(fd)
            thread(name = "sotp-dns-loop") {
                val buffer = ByteArray(32767)
                while (running.get()) {
                    try {
                        val count = input.read(buffer)
                        if (count <= 0) continue
                        val packet = buffer.copyOf(count)
                        handleDns(packet)?.let { response -> output.write(response) }
                    } catch (_: Exception) {
                        if (running.get()) continue
                    }
                }
            }
        } catch (_: Exception) {
            running.set(false)
            stopSelf()
        }
    }

    private fun handleDns(packet: ByteArray): ByteArray? {
        if (packet.size < 28) return null
        val ihl = (packet[0].toInt() and 15) * 4
        if (ihl < 20 || packet.size < ihl + 8 || (packet[0].toInt() ushr 4 and 15) != 4) return null
        if ((packet[9].toInt() and 255) != 17) return null
        val udpLen = u16(packet, ihl + 4)
        if (udpLen < 8 || packet.size < ihl + udpLen) return null

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val srcPort = u16(packet, ihl)
        val dstPort = u16(packet, ihl + 2)
        if (dstPort != 53) return null

        val dns = packet.copyOfRange(ihl + 8, ihl + udpLen)
        val domain = readQuestionName(dns) ?: return null
        totalQueries.incrementAndGet()

        val isBlocked = blockedDomains.any { domain == it || domain.endsWith(".$it") }
        val answer = if (isBlocked) {
            blockedQueries.incrementAndGet()
            getSharedPreferences("sotp_stats", MODE_PRIVATE).edit()
                .putInt("total", totalQueries.get())
                .putInt("blocked", blockedQueries.get())
                .apply()
            dns.copyOf().also {
                if (it.size >= 12) {
                    it[2] = ((it[2].toInt() and 0x7f) or 0x80).toByte()
                    it[3] = ((it[3].toInt() and 0x70) or 0x83).toByte()
                    it[6] = 0; it[7] = 0
                    it[8] = 0; it[9] = 0
                    it[10] = 0; it[11] = 0
                }
            }
        } else {
            if (totalQueries.get() % 10 == 0) {
                getSharedPreferences("sotp_stats", MODE_PRIVATE).edit()
                    .putInt("total", totalQueries.get())
                    .putInt("blocked", blockedQueries.get())
                    .apply()
            }
            val socket = DatagramSocket()
            try {
                protect(socket)
                socket.soTimeout = 4000
                val upstream = DatagramPacket(dns, dns.size, InetAddress.getByName("1.1.1.1"), 53)
                socket.send(upstream)
                val response = ByteArray(4096)
                val received = DatagramPacket(response, response.size)
                socket.receive(received)
                response.copyOf(received.length)
            } catch (_: Exception) {
                return null
            } finally {
                socket.close()
            }
        }
        return makeUdpPacket(dstIp, srcIp, 53, srcPort, answer)
    }

    private fun readQuestionName(d: ByteArray): String? {
        if (d.size < 17) return null
        var p = 12
        val labels = mutableListOf<String>()
        while (p < d.size) {
            val len = d[p++].toInt() and 255
            if (len == 0) break
            if (len > 63 || p + len > d.size) return null
            labels.add(String(d, p, len, Charsets.US_ASCII).lowercase())
            p += len
        }
        return labels.joinToString(".").takeIf { it.isNotBlank() }
    }

    private fun makeUdpPacket(src: ByteArray, dst: ByteArray, srcPort: Int, dstPort: Int, dns: ByteArray): ByteArray {
        val udpLen = 8 + dns.size
        val total = 20 + udpLen
        val out = ByteArray(total)
        out[0] = 0x45; out[1] = 0
        put16(out, 2, total); put16(out, 4, 0); put16(out, 6, 0x4000)
        out[8] = 64; out[9] = 17
        System.arraycopy(src, 0, out, 12, 4); System.arraycopy(dst, 0, out, 16, 4)
        put16(out, 10, checksum(out, 0, 20))
        put16(out, 20, srcPort); put16(out, 22, dstPort); put16(out, 24, udpLen); put16(out, 26, 0)
        System.arraycopy(dns, 0, out, 28, dns.size)
        return out
    }

    private fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L; var i = off
        while (i < off + len - 1) { sum += u16(b, i).toLong(); i += 2 }
        if (len % 2 == 1) sum += ((b[off + len - 1].toInt() and 255) shl 8).toLong()
        while (sum shr 16 != 0L) sum = (sum and 0xffff) + (sum shr 16)
        return sum.inv().toInt() and 0xffff
    }

    private fun u16(b: ByteArray, p: Int) = ((b[p].toInt() and 255) shl 8) or (b[p + 1].toInt() and 255)
    private fun put16(b: ByteArray, p: Int, v: Int) { b[p] = (v shr 8).toByte(); b[p + 1] = v.toByte() }

    override fun onDestroy() {
        running.set(false)
        try { tun?.close() } catch (_: Exception) {}
        tun = null
        super.onDestroy()
    }
}
