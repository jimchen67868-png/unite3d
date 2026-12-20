package com.example.minieditor

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Multiplayer on the same Wi-Fi or hotspot (object Lan; the file Net.kt of the project is something else: the cloud build), with no libraries: small UDP text packets.
 * One phone is the host (id 1), the others join (ids 2, 3 ...). A message of a player goes to the host and the host passes it on to the other
 * players (a star). The scripts use it through the `net` table: net.send(text), net.sendR(text) (sent three times, shown once: for things that must
 * arrive), net.recv() (the messages that came, each as "id|text"), and the fields net.active, net.isHost, net.id, net.seed, net.players.
 *
 * Packets: H|name (a host says: here I am) / J|name (join) / W|id|seed|count|hostname (welcome) / M|id|text (a message) /
 * K|id (still here) / S|count (number of players) / Q|id (leaving).
 *
 * Internet play: the same packets go through a relay server (relay-server/server.js, a WebSocket server) instead of UDP. The host and the
 * players connect to the server with a room code; the server passes each text on (players -> host, host -> one player). Every player of the
 * host gets a number by the server (it stands in the packet's port), so the rest of this file works the same.
 */
object Lan {
    const val PORT = 47321
    const val MAX_PLAYERS = 8

    class Host(val ip: String, val name: String, @Volatile var last: Long)
    private class Peer(val id: Int, val addr: InetAddress, val port: Int, val name: String, @Volatile var last: Long)

    @Volatile var active = false
    @Volatile var isHost = false
    @Volatile var myId = 0
    @Volatile var seed = 0
    @Volatile var status = "Not connected"
    @Volatile var searching = false
    @Volatile private var playerCount = 1
    val hosts = ConcurrentHashMap<String, Host>()

    private val peers = ConcurrentHashMap<Int, Peer>()
    private val inbox = ConcurrentLinkedQueue<String>()
    private val seen = ConcurrentHashMap<String, Long>()
    @Volatile private var sock: DatagramSocket? = null
    @Volatile private var running = false
    @Volatile private var hostAddr: InetAddress? = null
    @Volatile private var lastFromHost = 0L
    @Volatile private var joining = false
    private var myName = "Player"
    private var nextId = 2
    private var relSeq = 0
    private var lastBeacon = 0L
    private var lastKeep = 0L
    private val local = HashSet<String>()
    private val sender = Executors.newSingleThreadScheduledExecutor()

    // internet play (through the relay server)
    @Volatile private var relayMode = false
    /** connecting to the relay server (the first time the free server needs up to a minute to wake up) */
    @Volatile var connecting = false
    @Volatile private var gen = 0
    @Volatile private var relay: WebSock? = null
    @Volatile private var outq = java.util.concurrent.LinkedBlockingQueue<String>()
    private val dummyAddr: InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
    private var lastPing = 0L

    /** How many players are in the game (the host counts too). */
    fun players(): Int = if (isHost) 1 + peers.size else playerCount

    // ---------------------------------------------------------------- start / stop
    private fun open() {
        close()
        val s = DatagramSocket(null)
        s.reuseAddress = true
        s.broadcast = true
        s.soTimeout = 250
        s.bind(InetSocketAddress(PORT))
        sock = s
        running = true
        collectLocal()
        Thread({ loop(s) }, "net").apply { isDaemon = true }.start()
    }

    private fun close() {
        running = false
        try { sock?.close() } catch (e: Exception) { }
        sock = null
    }

    /** This phone hosts a game. */
    fun startHost(name: String) {
        leave()
        myName = name
        try {
            open()
        } catch (e: Exception) {
            status = "Could not open the network: " + e.message
            return
        }
        peers.clear()
        nextId = 2
        myId = 1
        isHost = true
        seed = java.util.Random().nextInt(1000000)
        playerCount = 1
        active = true
        status = "Hosting. Other phones on this Wi-Fi can join now."
    }

    /** Looks for games on this Wi-Fi (the hosts shout every second). */
    fun toggleSearch(name: String) {
        if (active || connecting) return
        if (relayMode) leave()
        if (searching) {
            searching = false
            close()
            status = "Not connected"
            return
        }
        myName = name
        try {
            open()
        } catch (e: Exception) {
            status = "Could not open the network: " + e.message
            return
        }
        hosts.clear()
        searching = true
        status = "Looking for games..."
    }

    /** Joins the game of the host at [ip]. */
    fun join(ip: String, name: String) {
        if (active || joining || connecting) return
        if (relayMode) leave()
        myName = name
        try {
            if (sock == null || sock?.isClosed == true) open()
        } catch (e: Exception) {
            status = "Could not open the network: " + e.message
            return
        }
        val addr = try { InetAddress.getByName(ip) } catch (e: Exception) { null }
        if (addr == null) { status = "Bad address"; return }
        hostAddr = addr
        joining = true
        status = "Joining..."
        // the welcome can get lost: ask again for a few seconds
        for (i in 0..8) sender.schedule(Runnable { if (joining && !active) sendTo(addr, PORT, "J|" + myName) }, i * 600L, TimeUnit.MILLISECONDS)
        sender.schedule(Runnable { if (joining && !active) { joining = false; status = "The host did not answer" } }, 6000L, TimeUnit.MILLISECONDS)
    }

    /** Leaves the game (or stops hosting, or stops looking). */
    fun leave() {
        if (active) {
            if (isHost) { for (p in peers.values) sendTo(p.addr, p.port, "Q|1") }
            else hostAddr?.let { sendTo(it, PORT, "Q|" + myId) }
        }
        gen++
        connecting = false
        val ws = relay
        if (ws != null) {
            relay = null
            sender.schedule(Runnable { ws.close() }, 400L, TimeUnit.MILLISECONDS)      // the Q packet above goes out first
        }
        relayMode = false
        outq = java.util.concurrent.LinkedBlockingQueue()
        active = false
        isHost = false
        searching = false
        joining = false
        myId = 0
        peers.clear()
        hosts.clear()
        inbox.clear()
        seen.clear()
        playerCount = 1
        hostAddr = null
        close()
        status = "Not connected"
    }

    // ---------------------------------------------------------------- for the scripts
    fun send(text: String) {
        if (!active) return
        if (isHost) { for (p in peers.values) sendTo(p.addr, p.port, "M|1|" + text) }
        else hostAddr?.let { sendTo(it, PORT, "M|" + myId + "|" + text) }
    }

    /** Something that must arrive (a hit, a death, a blast): sent three times; the receivers show it once. */
    fun sendR(text: String) {
        if (!active) return
        relSeq++
        val msg = "R" + (myId * 1000000 + relSeq) + "#" + text
        send(msg)
        sender.schedule(Runnable { send(msg) }, 60L, TimeUnit.MILLISECONDS)
        sender.schedule(Runnable { send(msg) }, 160L, TimeUnit.MILLISECONDS)
    }

    /** The messages that came since the last call, each "id|text". */
    fun drain(): List<String> {
        val out = ArrayList<String>()
        while (true) { out.add(inbox.poll() ?: break) }
        return out
    }

    // ---------------------------------------------------------------- the packets
    private fun sendTo(addr: InetAddress, port: Int, text: String) {
        if (relayMode) {
            val q = outq
            if (q.size > 400) q.clear()
            q.add("T|" + (if (isHost) port else 0) + "|" + text)
            return
        }
        val s = sock ?: return
        try {
            val b = text.toByteArray(Charsets.UTF_8)
            s.send(DatagramPacket(b, b.size, addr, port))
        } catch (e: Exception) { }
    }

    private fun broadcast(text: String) {
        val s = sock ?: return
        val b = text.toByteArray(Charsets.UTF_8)
        try { s.send(DatagramPacket(b, b.size, InetAddress.getByName("255.255.255.255"), PORT)) } catch (e: Exception) { }
        try {
            for (ni in NetworkInterface.getNetworkInterfaces()) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) {
                    val bc = ia.broadcast ?: continue
                    try { s.send(DatagramPacket(b, b.size, bc, PORT)) } catch (e: Exception) { }
                }
            }
        } catch (e: Exception) { }
    }

    private fun collectLocal() {
        local.clear()
        try {
            for (ni in NetworkInterface.getNetworkInterfaces()) for (a in ni.inetAddresses) a.hostAddress?.let { local.add(it) }
        } catch (e: Exception) { }
    }

    private fun loop(s: DatagramSocket) {
        val buf = ByteArray(2048)
        while (running && !s.isClosed) {
            try {
                val p = DatagramPacket(buf, buf.size)
                s.receive(p)
                handle(String(p.data, 0, p.length, Charsets.UTF_8), p.address, p.port)
            } catch (e: SocketTimeoutException) {
            } catch (e: Exception) {
                if (!running || s.isClosed) break
            }
            try { tick() } catch (e: Exception) { }
        }
    }

    /** Every second: the host shouts and counts, a player says "still here", and silent friends are dropped. */
    private fun tick() {
        val now = System.currentTimeMillis()
        if (isHost && active) {
            if (now - lastBeacon > 1000) {
                lastBeacon = now
                if (!relayMode) broadcast("H|" + myName)
                for (p in peers.values) sendTo(p.addr, p.port, "S|" + players())
            }
            for (p in peers.values) {
                if (now - p.last > 6000) {
                    peers.remove(p.id)
                    inbox.add(p.id.toString() + "|__left")
                    relay(p.id, "__left")
                }
            }
        } else if (active) {
            if (now - lastKeep > 1000) {
                lastKeep = now
                hostAddr?.let { sendTo(it, PORT, "K|" + myId) }
            }
            if (now - lastFromHost > 6000) {
                active = false
                status = "Lost the host"
                inbox.add("0|__lost")
            }
        }
        if (searching) hosts.values.removeAll { now - it.last > 4000 }
    }

    /** The host passes a message of [from] on to all the others. */
    private fun relay(from: Int, text: String) {
        for (p in peers.values) if (p.id != from) sendTo(p.addr, p.port, "M|" + from + "|" + text)
    }

    private fun push(from: Int, text: String) {
        var t = text
        if (t.startsWith("R")) {
            val i = t.indexOf('#')
            if (i > 0) {
                val key = t.substring(0, i)
                val now = System.currentTimeMillis()
                if (seen.putIfAbsent(key, now) != null) return       // this one came already
                if (seen.size > 400) seen.entries.removeAll { now - it.value > 20000 }
                t = t.substring(i + 1)
            }
        }
        inbox.add(from.toString() + "|" + t)
    }

    private fun handle(text: String, addr: InetAddress, port: Int) {
        val ip = addr.hostAddress ?: return
        if (!relayMode && local.contains(ip) && !text.startsWith("M|")) return      // our own shout
        val p = text.split("|", limit = 4)
        when (p[0]) {
            "H" -> if (searching && p.size >= 2) hosts[ip] = Host(ip, p[1], System.currentTimeMillis())
            "J" -> if (isHost && active && p.size >= 2) {
                var peer = peers.values.firstOrNull { it.addr == addr && it.port == port }
                if (peer == null) {
                    if (peers.size + 1 >= MAX_PLAYERS) return
                    peer = Peer(nextId++, addr, port, p[1], System.currentTimeMillis())
                    peers[peer.id] = peer
                    inbox.add(peer.id.toString() + "|__joined")
                    relay(peer.id, "__joined")
                }
                peer.last = System.currentTimeMillis()
                sendTo(addr, port, "W|" + peer.id + "|" + seed + "|" + players() + "|" + myName)
            }
            "W" -> if (joining && !active && p.size >= 4) {
                val rest = text.split("|", limit = 5)
                myId = rest[1].toIntOrNull() ?: return
                seed = rest[2].toIntOrNull() ?: 0
                playerCount = rest[3].toIntOrNull() ?: 2
                isHost = false
                lastFromHost = System.currentTimeMillis()
                hostAddr = addr
                active = true
                joining = false
                searching = false
                status = "In the game of " + (rest.getOrNull(4) ?: "the host")
            }
            "M" -> if (p.size >= 3) {
                val from = p[1].toIntOrNull() ?: return
                val msg = text.substring(text.indexOf('|', 2) + 1)           // everything after "M|id|"
                if (isHost) {
                    val peer = peers[from]
                    if (peer != null) {
                        peer.last = System.currentTimeMillis()
                        push(from, msg)
                        relay(from, msg)
                    }
                } else {
                    lastFromHost = System.currentTimeMillis()
                    push(from, msg)
                }
            }
            "K" -> if (isHost && p.size >= 2) { peers[p[1].toIntOrNull() ?: -1]?.last = System.currentTimeMillis() }
            "S" -> if (!isHost && p.size >= 2) { lastFromHost = System.currentTimeMillis(); playerCount = p[1].toIntOrNull() ?: playerCount }
            "Q" -> {
                val id = p.getOrNull(1)?.toIntOrNull() ?: return
                if (isHost) {
                    if (peers.remove(id) != null) { inbox.add(id.toString() + "|__left"); relay(id, "__left") }
                } else if (id == 1 && active) {
                    active = false
                    status = "The host ended the game"
                    inbox.add("1|__lost")
                }
            }
        }
    }

    // ---------------------------------------------------------------- internet play
    private fun fixUrl(url: String): String? {
        var u = url.trim()
        if (u.isEmpty()) return null
        if (u.startsWith("https://")) u = "wss://" + u.substring(8)
        else if (u.startsWith("http://")) u = "ws://" + u.substring(7)
        else if (!u.contains("://")) u = "wss://" + u
        return u
    }

    private fun fixCode(code: String): String? {
        val c = code.trim().uppercase()
        return if (Regex("^[A-Z0-9]{3,12}$").matches(c)) c else null
    }

    /** This phone hosts a game on the internet: friends join with the same server address and room code. */
    fun startHostOnline(name: String, url: String, code: String) {
        leave()
        val u = fixUrl(url)
        val c = fixCode(code)
        if (u == null) { status = "Set the server address first"; return }
        if (c == null) { status = "Set a room code first (3 to 12 letters or numbers)"; return }
        myName = name
        relayMode = true
        connecting = true
        val g = ++gen
        status = "Connecting to the server (the first time it can take a minute)..."
        val ws = WebSock()
        relay = ws
        val q = java.util.concurrent.LinkedBlockingQueue<String>()
        outq = q
        Thread({
            try {
                ws.connect(u)
                ws.send("HOST|" + c)
                val reply = waitReply(ws, g)
                if (gen != g) { ws.close(); return@Thread }
                if (reply != "OK") { failConnect(g, ws, reply); return@Thread }
                peers.clear()
                nextId = 2
                myId = 1
                isHost = true
                seed = java.util.Random().nextInt(1000000)
                playerCount = 1
                lastBeacon = 0L
                lastKeep = 0L
                lastPing = 0L
                active = true
                connecting = false
                status = "Hosting on the internet. Room code: " + c
                startWriter(ws, q, g)
                relayLoop(ws, g)
            } catch (e: Exception) {
                failConnect(g, ws, "Server: " + (e.message ?: e.javaClass.simpleName))
            }
        }, "net-online").apply { isDaemon = true }.start()
    }

    /** Joins a game on the internet (same server address and room code as the host). */
    fun joinOnline(name: String, url: String, code: String) {
        if (active || joining || connecting) return
        leave()
        val u = fixUrl(url)
        val c = fixCode(code)
        if (u == null) { status = "Set the server address first"; return }
        if (c == null) { status = "Set the room code of the host first"; return }
        myName = name
        relayMode = true
        connecting = true
        val g = ++gen
        status = "Connecting to the server (the first time it can take a minute)..."
        val ws = WebSock()
        relay = ws
        val q = java.util.concurrent.LinkedBlockingQueue<String>()
        outq = q
        Thread({
            try {
                ws.connect(u)
                ws.send("JOIN|" + c)
                val reply = waitReply(ws, g)
                if (gen != g) { ws.close(); return@Thread }
                if (reply != "OK") { failConnect(g, ws, reply); return@Thread }
                isHost = false
                hostAddr = dummyAddr
                lastFromHost = System.currentTimeMillis()
                lastKeep = 0L
                lastPing = 0L
                connecting = false
                joining = true
                status = "Joining room " + c + "..."
                startWriter(ws, q, g)
                for (i in 0..8) sender.schedule(Runnable { if (joining && !active && gen == g) sendTo(dummyAddr, PORT, "J|" + myName) }, i * 600L, TimeUnit.MILLISECONDS)
                sender.schedule(Runnable {
                    if (joining && !active && gen == g) { joining = false; status = "The host did not answer"; failConnect(g, ws, "The host did not answer") }
                }, 8000L, TimeUnit.MILLISECONDS)
                relayLoop(ws, g)
            } catch (e: Exception) {
                failConnect(g, ws, "Server: " + (e.message ?: e.javaClass.simpleName))
            }
        }, "net-online").apply { isDaemon = true }.start()
    }

    private fun waitReply(ws: WebSock, g: Int): String {
        val end = System.currentTimeMillis() + 20000L
        while (System.currentTimeMillis() < end && gen == g) {
            val m = ws.read() ?: continue
            if (m == "OK") return "OK"
            if (m.startsWith("ERR|")) return m.substring(4)
        }
        return "The server did not answer"
    }

    private fun failConnect(g: Int, ws: WebSock, text: String) {
        ws.close()
        if (gen != g) return
        connecting = false
        joining = false
        relayMode = false
        relay = null
        active = false
        status = text
    }

    /** A thread that sends the queued texts to the server (so the game never waits for the network). */
    private fun startWriter(ws: WebSock, q: java.util.concurrent.LinkedBlockingQueue<String>, g: Int) {
        Thread({
            while (ws.alive) {
                val t = (try { q.poll(500L, TimeUnit.MILLISECONDS) } catch (e: Exception) { null }) ?: continue
                try { ws.send(t) } catch (e: Exception) { relayDown(g, e.message); break }
            }
        }, "net-out").apply { isDaemon = true }.start()
    }

    private fun relayLoop(ws: WebSock, g: Int) {
        while (gen == g && ws.alive) {
            try {
                val m = ws.read()
                if (m != null) onRelayFrame(m)
            } catch (e: Exception) {
                relayDown(g, e.message)
                break
            }
            try { tick() } catch (e: Exception) { }
            val now = System.currentTimeMillis()
            if (now - lastPing > 15000L) { lastPing = now; outq.add("P") }
        }
    }

    private fun relayDown(g: Int, why: String?) {
        if (gen != g) return
        val was = active
        relay?.close()
        relayMode = false
        if (was || joining) {
            active = false
            joining = false
            status = "Lost the connection to the server"
            inbox.add("0|__lost")
        }
    }

    private fun onRelayFrame(m: String) {
        if (m == "GONE") {
            if (active && !isHost) {
                relayMode = false
                relay?.close()
                active = false
                status = "The host ended the game"
                inbox.add("1|__lost")
            }
            return
        }
        if (m.startsWith("L|")) {
            // a player's connection to the server closed
            val cid = m.substring(2).toIntOrNull() ?: return
            if (isHost) {
                val peer = peers.values.firstOrNull { it.port == cid }
                if (peer != null && peers.remove(peer.id) != null) { inbox.add(peer.id.toString() + "|__left"); relay(peer.id, "__left") }
            }
            return
        }
        if (m.startsWith("F|")) {
            val i = m.indexOf('|', 2)
            if (i < 0) return
            val cid = m.substring(2, i).toIntOrNull() ?: return
            handle(m.substring(i + 1), dummyAddr, if (isHost) cid else PORT)
        }
    }

    /** A very small WebSocket client (no libraries): connect, send and read text messages. */
    private class WebSock {
        @Volatile private var raw: java.net.Socket? = null
        @Volatile private var sk: java.net.Socket? = null
        private var inp: java.io.InputStream? = null
        private var out: java.io.OutputStream? = null
        private val wlock = Any()
        private val rnd = java.security.SecureRandom()
        private var frag: java.io.ByteArrayOutputStream? = null
        @Volatile var alive = false

        fun connect(url: String) {
            val u = java.net.URI(url)
            val secure = u.scheme == "wss" || u.scheme == "https"
            val host = u.host ?: throw java.io.IOException("Bad server address")
            val port = if (u.port > 0) u.port else if (secure) 443 else 80
            val r = java.net.Socket()
            raw = r
            r.connect(InetSocketAddress(host, port), 15000)
            r.tcpNoDelay = true
            r.soTimeout = 90000
            val s: java.net.Socket
            if (secure) {
                val ss = (javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory).createSocket(r, host, port, true) as javax.net.ssl.SSLSocket
                ss.soTimeout = 90000
                sk = ss
                ss.startHandshake()
                if (!javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify(host, ss.session)) throw java.io.IOException("The certificate is not for " + host)
                s = ss
            } else {
                s = r
            }
            sk = s
            inp = s.getInputStream()
            out = s.getOutputStream()
            val kb = ByteArray(16)
            rnd.nextBytes(kb)
            val key = android.util.Base64.encodeToString(kb, android.util.Base64.NO_WRAP)
            var path = u.rawPath ?: ""
            if (path.isEmpty()) path = "/"
            if (u.rawQuery != null) path += "?" + u.rawQuery
            val req = "GET " + path + " HTTP/1.1\r\nHost: " + host + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Key: " + key + "\r\nSec-WebSocket-Version: 13\r\n\r\n"
            out!!.write(req.toByteArray(Charsets.US_ASCII))
            out!!.flush()
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val b = inp!!.read()
                if (b < 0) throw java.io.IOException("The server closed the connection")
                head.append(b.toChar())
                if (head.length > 8192) throw java.io.IOException("Bad answer from the server")
            }
            if (!head.startsWith("HTTP/1.1 101") && !head.startsWith("HTTP/1.0 101")) {
                throw java.io.IOException("This address is not the relay server (" + head.lineSequence().first() + ")")
            }
            s.soTimeout = 250
            alive = true
        }

        fun close() {
            alive = false
            try { sk?.close() } catch (e: Exception) { }
            try { raw?.close() } catch (e: Exception) { }
        }

        private fun rb(): Int {
            val b = inp!!.read()
            if (b < 0) throw java.io.IOException("The server closed the connection")
            return b
        }

        /** One text message, or null when nothing came in a moment. Throws when the connection is gone. */
        fun read(): String? {
            val s = sk ?: throw java.io.IOException("closed")
            while (true) {
                val b0 = try { inp!!.read() } catch (e: java.net.SocketTimeoutException) { return null }
                if (b0 < 0) throw java.io.IOException("The server closed the connection")
                val op = b0 and 0x0F
                val fin = (b0 and 0x80) != 0
                var payload = ByteArray(0)
                s.soTimeout = 15000
                try {
                    val b1 = rb()
                    var len = (b1 and 0x7F).toLong()
                    if (len == 126L) len = ((rb() shl 8) or rb()).toLong()
                    else if (len == 127L) { len = 0L; for (i in 0 until 8) len = (len shl 8) or rb().toLong() }
                    if (len > 1000000L) throw java.io.IOException("Message too big")
                    val mask = if ((b1 and 0x80) != 0) ByteArray(4) { rb().toByte() } else null
                    payload = ByteArray(len.toInt())
                    var got = 0
                    while (got < payload.size) {
                        val n = inp!!.read(payload, got, payload.size - got)
                        if (n < 0) throw java.io.IOException("The server closed the connection")
                        got += n
                    }
                    if (mask != null) for (i in payload.indices) payload[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
                } finally {
                    s.soTimeout = 250
                }
                when (op) {
                    8 -> { alive = false; throw java.io.IOException("The server closed the connection") }
                    9 -> writeFrame(10, payload)
                    10 -> { }
                    else -> {
                        if (op != 0 || frag == null) frag = java.io.ByteArrayOutputStream()
                        frag!!.write(payload)
                        if (fin) {
                            val text = String(frag!!.toByteArray(), Charsets.UTF_8)
                            frag = null
                            return text
                        }
                    }
                }
            }
        }

        fun send(text: String) = writeFrame(1, text.toByteArray(Charsets.UTF_8))

        private fun writeFrame(op: Int, p: ByteArray) {
            val o = out ?: return
            synchronized(wlock) {
                val h = java.io.ByteArrayOutputStream()
                h.write(0x80 or op)
                if (p.size < 126) {
                    h.write(0x80 or p.size)
                } else if (p.size < 65536) {
                    h.write(0x80 or 126)
                    h.write(p.size shr 8)
                    h.write(p.size and 0xFF)
                } else {
                    throw java.io.IOException("Message too big")
                }
                val m = ByteArray(4)
                rnd.nextBytes(m)
                h.write(m)
                for (i in p.indices) h.write(p[i].toInt() xor m[i and 3].toInt())
                o.write(h.toByteArray())
                o.flush()
            }
        }
    }
}
