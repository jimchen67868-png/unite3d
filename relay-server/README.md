# Relay server (internet play)

Free hosting on Render.com:
1. Push this folder to GitHub (it is `relay-server/` in the unite3d repository).
2. render.com > New > Web Service > connect the repository.
3. Root Directory: `relay-server`   Build Command: `npm install`   Start Command: `node server.js`   Instance type: Free.
4. When it is live you get an address like `my-relay.onrender.com`.
5. In the game: Settings > ONLINE > MODE: INTERNET > SERVER: that address. One phone sets a ROOM CODE and taps HOST ON THE INTERNET,
   the friends type the same server and room code and tap JOIN ON THE INTERNET.

The free server falls asleep after 15 minutes without players: the first connect then takes up to a minute.
