// Relay server for the internet multiplayer of Mini 3D Editor / MiniEngine.
// It only passes small texts between the host of a room and its players. It knows nothing about the game.
//
// Phone -> server:   HOST|CODE   (make a room)      JOIN|CODE   (enter a room)      P   (still here)
//                    host:   T|cid|text   (to the player number cid)
//                    player: T|0|text     (to the host)
// Server -> phone:   OK  /  ERR|reason
//                    host:   F|cid|text   (a text from player cid)     L|cid   (player cid left)
//                    player: F|0|text     (a text from the host)       GONE    (the host left)
const http = require('http');
const { WebSocketServer } = require('ws');

const MAX_CLIENTS = 7;        // + the host = 8 players
const MAX_ROOMS = 300;
const MAX_MSG_PER_SEC = 3000;
const rooms = new Map();      // CODE -> { host, clients: Map(cid -> ws), next }

const server = http.createServer((req, res) => {
  res.writeHead(200, { 'Content-Type': 'text/plain' });
  res.end('Mini 3D relay is running. Rooms: ' + rooms.size + '\n');
});
const wss = new WebSocketServer({ server, maxPayload: 16384 });

function open(ws) { return ws && ws.readyState === 1; }

function leave(ws) {
  const room = ws.room;
  if (!room) return;
  ws.room = null;
  if (ws.role === 'host') {
    for (const c of room.clients.values()) {
      if (open(c)) { try { c.send('GONE'); } catch (e) {} c.room = null; c.close(); }
    }
    if (rooms.get(room.code) === room) rooms.delete(room.code);
  } else {
    room.clients.delete(ws.cid);
    if (open(room.host)) { try { room.host.send('L|' + ws.cid); } catch (e) {} }
  }
}

wss.on('connection', (ws) => {
  ws.alive = true;
  ws.room = null;
  ws.role = null;
  ws.cid = 0;
  ws.count = 0;
  ws.on('pong', () => { ws.alive = true; });
  ws.on('error', () => {});

  ws.on('message', (data) => {
    ws.count++;
    const msg = data.toString();
    if (msg === 'P') return;

    if (!ws.room) {
      const m = /^(HOST|JOIN)\|([A-Za-z0-9]{3,12})$/.exec(msg);
      if (!m) { ws.send('ERR|Bad request'); return; }
      const code = m[2].toUpperCase();
      let room = rooms.get(code);
      if (m[1] === 'HOST') {
        if (room && open(room.host)) { ws.send('ERR|This room code is already used. Choose another one.'); return; }
        if (!room && rooms.size >= MAX_ROOMS) { ws.send('ERR|The server is full. Try later.'); return; }
        room = { code, host: ws, clients: new Map(), next: 1 };
        rooms.set(code, room);
        ws.room = room;
        ws.role = 'host';
        ws.send('OK');
      } else {
        if (!room || !open(room.host)) { ws.send('ERR|No game with this room code. Is the host ready?'); return; }
        if (room.clients.size >= MAX_CLIENTS) { ws.send('ERR|The game is full.'); return; }
        ws.cid = room.next++;
        ws.room = room;
        ws.role = 'client';
        room.clients.set(ws.cid, ws);
        ws.send('OK');
      }
      return;
    }

    if (!msg.startsWith('T|')) return;
    const i = msg.indexOf('|', 2);
    if (i < 0) return;
    const text = msg.slice(i + 1);
    if (ws.role === 'host') {
      const c = ws.room.clients.get(parseInt(msg.slice(2, i), 10));
      if (open(c)) c.send('F|0|' + text);
    } else if (open(ws.room.host)) {
      ws.room.host.send('F|' + ws.cid + '|' + text);
    }
  });

  ws.on('close', () => leave(ws));
});

// every second: a player who sends far too much is cut off
setInterval(() => {
  for (const ws of wss.clients) {
    if (ws.count > MAX_MSG_PER_SEC) { ws.terminate(); continue; }
    ws.count = 0;
  }
}, 1000);

// every 30 seconds: close dead connections (and keep the proxy of the host from closing idle ones)
setInterval(() => {
  for (const ws of wss.clients) {
    if (!ws.alive) { ws.terminate(); continue; }
    ws.alive = false;
    try { ws.ping(); } catch (e) {}
  }
}, 30000);

const port = process.env.PORT || 10000;
server.listen(port, () => console.log('Relay listening on ' + port));
