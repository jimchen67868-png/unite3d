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
        if (active) return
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
        if (active || joining) return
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
                broadcast("H|" + myName)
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
        if (local.contains(ip) && !text.startsWith("M|")) return      // our own shout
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
}
