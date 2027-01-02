package com.example.minieditor

/** Built-in sample scenes with Lua scripts attached. */
object Samples {

    /** A sliding door: opens when the player or a soldier comes close, closes when they leave. Bullets are blocked while it is shut. */
    private val BR_DOOR = """-- DOOR: slides open when somebody is close, shuts when they walk away. The player can also tap the DOOR button next to it
-- to open or close it by hand; it then stays like that for a while (soldiers still open it when they come).
local NBOTS = 8

function start()
  self.isOpen = false
  closedX = self.x
  closedY = self.y
  closedZ = self.z
  amt = 0
  want = 0
  checkT = math.random() * 0.15   -- doors do not all look at the same moment (that made a little stutter every 0.15 s)
  self.collider = 1
  self.toggle = 0
  lastToggle = 0
  manual = false
  manualOpen = false
  manualT = 0
  slide = self.sx + 0.15
  player = find("Player")
  bots = findBots()
  NBOTS = #bots
  doorIdx = tonumber(string.match(self.name, "(%d+)")) or 0      -- the number of this door: the same on every phone
  self.rset = nil
end

-- all the enemies, with any name and any number (copies, renamed ones): they are found by their script
function findBots()
  local list = {}
  if findAll ~= nil then list = findAll("ENEMY" .. "-SOLDIER") end
  if #list == 0 then   -- an old scene whose enemies have no marker yet: find them by name
    for k = 1, 64 do
      local b = find("Bot " .. k)
      if b ~= nil then list[#list + 1] = b end
    end
  end
  return list
end

function near(o)
  if o == nil or o.dead then return false end
  local dx, dz = o.x - self.x, o.z - self.z
  return dx * dx + dz * dz < 25 and math.abs(o.y - self.y) < 3.5
end

function doorSound()
  local p = find("Player")
  if p == nil then return end
  local dx, dy, dz = self.x - p.x, self.y - p.y, self.z - p.z
  local k = 1 - math.sqrt(dx * dx + dy * dy + dz * dz) / 30
  if k > 0 then playSound("door", 0.6 * k * k, 0.95 + math.random() * 0.1) end
end

function update(dt)
  if game ~= nil and (game.rev or 0) ~= (botRev or 0) then
    botRev = game.rev
    if game.reg ~= nil then
      bots = game.reg
      NBOTS = game.regN or #bots
    end
  end
  -- the player tapped DOOR next to this door
  local tg = self.toggle or 0
  if tg ~= lastToggle then
    lastToggle = tg
    manual = true
    manualOpen = want < 0.5
    manualT = 25
    if manualOpen then want = 1 else want = 0 end
    self.netState = want
    doorSound()
    checkT = 0.3
    -- the other players in a multiplayer game see the door open or close too
    if net ~= nil and net.active and doorIdx > 0 then net.sendR("O," .. doorIdx .. "," .. want) end
  end
  -- another player tapped DOOR on his phone (the player script puts his wish here)
  if self.rset ~= nil then
    local st = self.rset
    self.rset = nil
    manual = true
    manualOpen = st == 1
    manualT = 25
    if want ~= st then doorSound() end
    want = st
    self.netState = st
    checkT = 0.3
  end
  if manual then
    manualT = manualT - dt
    if manualT <= 0 then
      manual = false
      self.netState = nil
    end
  end
  checkT = checkT - dt
  if checkT <= 0 then
    -- far from the player: look less often
    local far = true
    if player ~= nil then
      local pdx, pdz = player.x - self.x, player.z - self.z
      far = pdx * pdx + pdz * pdz > 2500
    end
    if far then checkT = 0.5 + math.random() * 0.3 else checkT = 0.15 end
    local n = false
    if not manual then n = near(player) end
    -- the other players of a multiplayer game open it when they come close (the player script keeps their places in player.mpPos)
    if not n and player ~= nil and player.mpPos ~= nil then
      for k = 1, #player.mpPos do
        if near(player.mpPos[k]) then
          n = true
          break
        end
      end
    end
    if not n then
      for k = 1, NBOTS do
        if near(bots[k]) then
          n = true
          break
        end
      end
    end
    local target = 0
    if n or (manual and manualOpen) then target = 1 end
    if target ~= want then
      want = target
      doorSound()
    end
  end
  -- only move while it is opening or closing (a door that is settled costs nothing)
  if amt ~= want then
    amt = amt + (want - amt) * math.min(1, dt * 5)
    if math.abs(want - amt) < 0.002 then amt = want end
    self.x = closedX - slide * amt
    self.y = closedY
    self.z = closedZ
    self.isOpen = amt > 0.6
    if amt > 0.5 then self.collider = 0 else self.collider = 1 end
  end
end
"""

    private val BR_PLAYER = """-- BATTLE ROYALE player.
-- Joystick = move, drag the screen = look, hold FIRE = shoot, RELOAD, JUMP, VIEW = 1st / 3rd person.
local NBOTS = 8
STAIRS = {}
HOUSES = {}
TREES = {}
-- ===== weapons: every gun has its own numbers =====
WEAPONS = {
  rifle   = { name = "M416",   mag = 30, dmg = 22, rate = 0.1,   spread = 0.010,  auto = true,  pellets = 1, speed = 420, life = 1.0, ammo = "r556", reload = 2.1, recoil = 0.4, pitch = 1.0,  vol = 0.8,  assist = true,  len = 1.0,  thick = 1.0 },
  smg     = { name = "UMP45",  mag = 25, dmg = 16, rate = 0.075, spread = 0.018,  auto = true,  pellets = 1, speed = 340, life = 0.8, ammo = "r9",   reload = 1.8, recoil = 0.3,  pitch = 1.25, vol = 0.65, assist = true,  len = 0.75, thick = 0.9 },
  pistol  = { name = "P1911",  mag = 12, dmg = 26, rate = 0.2,   spread = 0.012,  auto = false, pellets = 1, speed = 380, life = 0.8, ammo = "r9",   reload = 1.4, recoil = 0.6,  pitch = 1.45, vol = 0.6,  assist = true,  len = 0.5,  thick = 0.8 },
  shotgun = { name = "S12K",   mag = 5,  dmg = 12, rate = 0.85,  spread = 0.07,   auto = false, pellets = 9, speed = 220, life = 0.3, ammo = "g12",  reload = 2.7, recoil = 1.6,  pitch = 0.6,  vol = 1.0,  assist = false, len = 0.95, thick = 1.3 },
  sniper  = { name = "Kar98k", mag = 5,  dmg = 95, rate = 1.5,   spread = 0.0015, auto = false, pellets = 1, speed = 650, life = 1.2, ammo = "r762", reload = 3.2, recoil = 1.8,  pitch = 0.5,  vol = 1.0,  assist = false, len = 1.35, thick = 0.9 },
  akm     = { name = "AKM",    mag = 30, dmg = 28, rate = 0.11,  spread = 0.012,  auto = true,  pellets = 1, speed = 400, life = 1.0, ammo = "r762", reload = 2.6, recoil = 0.65, pitch = 0.85, vol = 0.9,  assist = true,  len = 1.0,  thick = 1.05 },
  sks     = { name = "SKS",    mag = 10, dmg = 52, rate = 0.2,   spread = 0.004,  auto = false, pellets = 1, speed = 600, life = 1.2, ammo = "r762", reload = 2.8, recoil = 1.1,  pitch = 0.7,  vol = 0.95, assist = false, len = 1.15, thick = 0.9 },
  uzi     = { name = "Micro Uzi", mag = 25, dmg = 13, rate = 0.055, spread = 0.022, auto = true,  pellets = 1, speed = 330, life = 0.8, ammo = "r9",   reload = 1.7, recoil = 0.28, pitch = 1.35, vol = 0.6,  assist = true,  len = 0.65, thick = 0.85 },
  lmg     = { name = "M249",   mag = 100, dmg = 24, rate = 0.075, spread = 0.016, auto = true,  pellets = 1, speed = 420, life = 1.0, ammo = "r556", reload = 5.5, recoil = 0.5,  pitch = 0.9,  vol = 0.95, assist = true,  len = 1.15, thick = 1.25 },
  s686    = { name = "S686",   mag = 2,  dmg = 16, rate = 0.3,   spread = 0.065,  auto = false, pellets = 9, speed = 220, life = 0.3, ammo = "g12",  reload = 2.4, recoil = 1.8,  pitch = 0.55, vol = 1.0,  assist = false, len = 0.9,  thick = 1.2 },
  rocket  = { name = "RPG-7",  mag = 1,  dmg = 0,  rate = 1.0,   spread = 0.004,  auto = false, pellets = 1, speed = 40, life = 6.0, ammo = "rkt",  reload = 3.0, recoil = 2.2,  pitch = 0.45, vol = 1.0,  assist = false, len = 1.15, thick = 1.7, rocket = true }
}
-- shooting distance: full damage up to "near" metres, then less and less until "far" metres, where the bullet is gone
-- (at "far" the damage is "minD" times the full damage)
WEAPONS.rifle.near, WEAPONS.rifle.far, WEAPONS.rifle.minD = 50, 300, 0.55
WEAPONS.smg.near, WEAPONS.smg.far, WEAPONS.smg.minD = 25, 120, 0.4
WEAPONS.pistol.near, WEAPONS.pistol.far, WEAPONS.pistol.minD = 20, 100, 0.4
WEAPONS.shotgun.near, WEAPONS.shotgun.far, WEAPONS.shotgun.minD = 8, 50, 0.15
WEAPONS.sniper.near, WEAPONS.sniper.far, WEAPONS.sniper.minD = 200, 750, 0.85
WEAPONS.rocket.near, WEAPONS.rocket.far, WEAPONS.rocket.minD = 200, 500, 1
WEAPONS.akm.near, WEAPONS.akm.far, WEAPONS.akm.minD = 55, 320, 0.55
WEAPONS.sks.near, WEAPONS.sks.far, WEAPONS.sks.minD = 120, 500, 0.7
WEAPONS.uzi.near, WEAPONS.uzi.far, WEAPONS.uzi.minD = 20, 100, 0.4
WEAPONS.lmg.near, WEAPONS.lmg.far, WEAPONS.lmg.minD = 55, 330, 0.55
WEAPONS.s686.near, WEAPONS.s686.far, WEAPONS.s686.minD = 8, 50, 0.15

-- after you stop shooting, the view settles back down by the amount the gun kicked it up
-- (what you already pulled down by hand counts as settled)
function updateRecoil(dt)
  sinceShot = sinceShot + dt
  local dp = camera.pitch - lastPitch
  if dp > 0 then recoilAcc = math.max(0, recoilAcc - dp) end
  if sinceShot > 0.12 and recoilAcc > 0 then
    local rec = math.min(recoilAcc, 10 * dt)
    camera.pitch = camera.pitch + rec
    recoilAcc = recoilAcc - rec
  end
  lastPitch = camera.pitch
end

function rangeMul(d, near, far, minD)
  if near == nil or d <= near then return 1 end
  if d >= far then return minD end
  return 1 - (1 - minD) * (d - near) / (far - near)
end

WEAPONS.rifle.ads = { 38 }          -- field of view when you aim (the normal one is 50); the sniper has two zoom steps and a scope
WEAPONS.smg.ads = { 42 }
WEAPONS.pistol.ads = { 44 }
WEAPONS.shotgun.ads = { 42 }
WEAPONS.sniper.ads = { 12.5, 6.3 }
WEAPONS.sniper.scope = true
WEAPONS.rocket.ads = { 40 }
WEAPONS.akm.ads = { 38 }
WEAPONS.sks.ads = { 22 }
WEAPONS.uzi.ads = { 44 }
WEAPONS.lmg.ads = { 40 }
WEAPONS.s686.ads = { 42 }
aimLevel = 0
AMMONAMES = { r556 = "5.56", r9 = "9mm", g12 = "12 gauge", r762 = "7.62", rkt = "rocket" }
AMMOCAP = { r556 = 240, r9 = 150, g12 = 40, r762 = 40, rkt = 12 }
MAXWEAPONS = 2
MAXGREN = 5
MAXMED = 4
MAXPAIN = 4
MAXBAND = 10
MAXAID = 3
MAXDRINK = 4
-- the armor like PUBG: level 1 / 2 / 3 takes 30% / 40% / 55% off a hit on that part of the body and wears out (durability).
-- helmet = the head, vest = the chest and stomach, boots = the legs
ARMKINDS = { "helmet", "vest", "boots" }
ARMLETTER = { "H", "V", "B" }
ARMORDEF = {
  helmet = { names = { "Helmet L1", "Helmet L2", "Helmet L3" }, red = { 0.30, 0.40, 0.55 }, dur = { 80, 150, 230 } },
  vest   = { names = { "Vest L1", "Vest L2", "Vest L3" },       red = { 0.30, 0.40, 0.55 }, dur = { 200, 220, 250 } },
  boots  = { names = { "Boots L1", "Boots L2", "Boots L3" },    red = { 0.30, 0.40, 0.55 }, dur = { 100, 150, 200 } }
}
ARMDROP = { helmet = { 0.3, 0.25, 0.3 }, vest = { 0.45, 0.5, 0.2 }, boots = { 0.35, 0.2, 0.4 } }
ARMCOL = { { 0.45, 0.5, 0.4 }, { 0.25, 0.4, 0.9 }, { 0.7, 0.3, 0.9 } }
grenList = {}
shells = {}
tankT = 0
tankAimT = 0
chute = false
chuteT = 0
stance = 0
sprintOn = false
autoRun = false
unarmed = false
punchT = 0
punchCd = 0
swapPhase = 0
swapT = 0
swapK = 0
pendingK = 1
sprintIdle = 0
curSy = 1.8
skipJump = false
bloom = 0
SEATS = { { -0.45, -0.3 }, { 0.45, -0.3 }, { -0.45, 0.7 }, { 0.45, 0.7 } }   -- driver, front passenger, rear left, rear right

function start()
  self.hp = cfgv("playerHealth", 100)
  self.dead = false
  self.vy = 0
  self.reserveAdd = 0
  self.kills = 0
  self.lastBotHit = nil
  goalDone = false
  usedLives = 0
  fx = {}
  decals = {}
  decalT = 0
  findParts()
  VM = { find("Player vgun"), find("Player vbar"), find("Player vhand"), find("Player vsleeve") }
  for i = 1, #VM do
    if VM[i] ~= nil then VM[i].hud = true end
  end
  vmOn = false
  kick = 0
  vmDip = 0
  aimT = 0
  fpWas = nil
  deadT = 0
  swimming = false
  diveDepth = 0
  breath = 20
  lastB = 20
  underT = 0
  wasUnder = false
  bubbleT = 0
  bubbleSndT = 0
  uwK = 0
  rippleT = 0
  strokeT = 0
  -- the bag: weapons (max 3), ammo of four kinds, grenades and medkits
  slots = { "rifle", "rocket" }      -- you start with a rifle, a rocket launcher and a pistol
  cur = 1
  W = WEAPONS[slots[cur]]
  mags = { rifle = 30, rocket = WEAPONS.rocket.mag, pistol = 12 }
  ammoBag = { r556 = 90, r9 = 36, g12 = 0, r762 = 25, rkt = 10 }
  -- you start with four attachments on the rifle: the 2x scope, the suppressor, the extended magazine and the vertical grip
  att = {}
  attStash = { 0, 0, 0, 0, 0, 0, 0, 0 }
  attOff = { 0, 0, 0, 0, 0, 0, 0, 0 }
  giveAttachment(2, true)
  giveAttachment(4, true)
  giveAttachment(5, true)
  giveAttachment(6, true)
  mags.rifle = WEAPONS.rifle.mag
  grenades = 2
  smokes = 2
  fires = 2
  nadeType = 1
  smokeList = {}
  fireList = {}
  self.burnT = 0
  loadRoads()
  stepAcc = 0
  camWant = camera.dist or 3.6      -- the camera distance of the scene is the normal one; it comes closer when a wall is behind you
  camNow = camWant
  flashes = 2
  painkillers = 1
  bandages, aids, drinks = 2, 1, 1
  boost = 0
  painT = 0
  arm = { helmet = { lvl = 0, dur = 0 }, vest = { lvl = 0, dur = 0 }, boots = { lvl = 0, dur = 0 } }
  self.redHead = 0
  self.redBody = 0
  self.redLeg = 0
  self.wearH = 0
  self.wearV = 0
  self.wearB = 0
  flashT = 0
  flashDur = 1
  flashAmt = 1
  flashQuad = nil
  medkits = 1
  bagOpenState = false
  bagT = 0
  recoilAcc = 0
  sinceShot = 1
  lastPitch = camera.pitch or 0
  camera.bagOpen = false
  camera.bagText = ""
  grenList = {}
  shells = {}
  tankT = 0
  tankAimT = 0
  chute = false
  chuteT = 0
  stance = 0
  sprintOn = false
  autoRun = false
  unarmed = false
  punchT = 0
  punchCd = 0
  swapPhase = 0
  swapT = 0
  swapK = 0
  pendingK = 1
  sprintIdle = 0
  curSy = 1.8
  skipJump = false
  bodyYaw = nil
  bloom = 0
  mag = mags[slots[cur]]
  reserve = ammoBag[W.ammo]
  gunBase = nil
  aimLevel = 0
  camera.fov = 50
  reloadT = 0
  fireT = 0
  bullets = {}
  walls = {}
  grid = {}
  doors = {}
  drops = {}
  nearDoor = nil
  doorT = 0
  doorBtn = find("Door")
  if doorBtn ~= nil then doorBtn.opacity = 0 end
  local di = 1
  while true do
    local dd = find("Door " .. di)
    if dd == nil then break end
    addWall(dd, dd)
    doors[di] = dd
    di = di + 1
  end
  local i = 1
  while true do
    local w = find("Wall " .. i)
    if w == nil then break end
    walls[i] = w
    addWall(w)
    i = i + 1
  end
  bots = findBots()
  NBOTS = #bots   -- the copies fight too
  zone = find("Zone")
  home = { x = self.x, z = self.z }
  -- every vehicle, with any name and any number (copies, renamed ones): found by its script
  cars = {}
  if findAll ~= nil then cars = findAll("DRIVABLE" .. "-VEHICLE") end
  if #cars == 0 then   -- an old scene whose vehicles have no marker yet: find them by name
    for _, prefix in ipairs({ "Car ", "Bike ", "Heli ", "Boat ", "Plane ", "Tank " }) do
      local ci = 1
      while true do
        local cc = find(prefix .. ci)
        if cc == nil then break end
        cars[#cars + 1] = cc
        ci = ci + 1
      end
    end
  end
  buildTreeGrid()
  self.wallAt = pointInWall   -- the vehicles ask these to stop at walls and trees
  self.treeAt = treeAt
  self.roofAt = roofTop
  nearCars = {}
  hitKind = 1
  climbBtn = find("Climb")
  descBtn = find("Descend")
  if climbBtn ~= nil then climbBtn.opacity = 0 end
  if descBtn ~= nil then descBtn.opacity = 0 end
  self.car = nil
  carObj = nil
  driveBtn = find("Drive")
  seatBtn = find("Seat")
  if driveBtn ~= nil then driveBtn.opacity = 0 end
  if seatBtn ~= nil then seatBtn.opacity = 0 end
  lastHp = 100
  statT = 8
  over = false
end

-- what you carry when a game starts (and when you come back after dying)
function giveStartKit()
  slots = { "rifle", "rocket" }
  cur = 1
  W = WEAPONS[slots[cur]]
  mags = { rifle = 30, rocket = WEAPONS.rocket.mag, pistol = 12 }
  ammoBag = { r556 = 90, r9 = 36, g12 = 0, r762 = 25, rkt = 10 }
  att = {}
  attStash = { 0, 0, 0, 0, 0, 0, 0, 0 }
  attOff = { 0, 0, 0, 0, 0, 0, 0, 0 }
  giveAttachment(2, true)
  giveAttachment(4, true)
  giveAttachment(5, true)
  giveAttachment(6, true)
  mags.rifle = WEAPONS.rifle.mag
  grenades = 2
  smokes = 2
  fires = 2
  flashes = 2
  painkillers = 1
  bandages, aids, drinks = 2, 1, 1
  medkits = 1
  boost = 0
  nadeType = 1
  arm = { helmet = { lvl = 0, dur = 0 }, vest = { lvl = 0, dur = 0 }, boots = { lvl = 0, dur = 0 } }
  self.redHead = 0
  self.redBody = 0
  self.redLeg = 0
  self.wearH = 0
  self.wearV = 0
  self.wearB = 0
  unarmed = false
  swapPhase = 0
  swapT = 0
  swapK = 0
  pendingK = 1
  reloadT = 0
  aimLevel = 0
  syncAmmo()
  applyAim()
  applyGunLook()
  publishArmor()
end

-- how often you may still come back after dying: the number of the game menu (read now, not at the start of the scripts) minus the times you came back
-- the numbers on the screen, like PUBG: the life bar, the bag, who is left and your kills (the app draws them from game.hud)
-- ===== the screen numbers are drawn from here; the app only draws the boxes, words and shapes it is given =====
function uiR(t, a, x, y, w, h, c, r)
  t[#t + 1] = table.concat({ "R", a, x, y, w, h, c, r or 0 }, "|")
end
function uiT(t, a, x, y, size, c, align, text)
  t[#t + 1] = table.concat({ "T", a, x, y, size, c, align, (string.gsub(tostring(text), "[|\n]", " ")) }, "|")
end
function uiP(t, a, x, y, scale, c, pts)
  t[#t + 1] = table.concat({ "P", a, x, y, scale, c, pts }, "|")
end

function drawHud(h)
  local t = {}
  local white, yellow, dark = "FFFFFFFF", "FFFFD54F", "99000000"
  -- who is left, and your kills
  uiR(t, "0,0", 10, 12, 150, 30, dark, 4)
  uiT(t, "0,0", 18, 33, 15, white, "L", "Remaining  " .. math.floor(h.remaining or 0))
  uiR(t, "0,0", 168, 12, 170, 30, dark, 4)
  uiT(t, "0,0", 176, 33, 15, white, "L", "Eliminations  " .. math.floor(h.kills or 0))
  -- life and boost
  local k = math.max(0, math.min(1, (h.hp or 0) / 100))
  local col = white
  if k < 0.25 then col = (math.floor(time * 4) % 2 == 0) and "FFFF3B30" or "88FF3B30" elseif k < 0.5 then col = "FFFFA726" end
  uiR(t, "50,100", -123, -33, 306, 20, dark, 8)
  if k > 0 then uiR(t, "50,100", -120, -30, math.floor(300 * k), 14, col, 6) end
  if (h.boost or 0) > 0 then uiR(t, "50,100", -120, -31, math.floor(3 * math.min(100, h.boost)), 5, "FF4FC3F7", 3) end
  uiR(t, "50,100", -142, -24.5, 12, 3, white)
  uiR(t, "50,100", -137.5, -29, 3, 12, white)
  uiT(t, "50,100", 190, -16, 15, white, "L", math.max(0, math.floor(h.hp or 0)))
  -- heal and grenade counts
  uiT(t, "31,73", 0, 0, 16, white, "C", (h.healName or "") .. " x" .. math.floor(h.meds or 0))
  uiT(t, "69,73", 0, 0, 16, white, "C", (h.nadeName or "") .. " x" .. math.floor(h.nades or 0))
  -- the two gun boxes, they follow the buttons Gun1 and Gun2
  for i = 1, 2 do
    local a = "@Gun" .. i .. ":" .. (i == 1 and 42 or 58) .. ",83"
    local active = h.cur == i
    uiR(t, a, -56, -40, 112, 80, "88000000")
    if active then
      uiR(t, a, -56, -40, 112, 3, "FFF2B722")
      uiR(t, a, -56, 37, 112, 3, "FFF2B722")
    end
    local shape = h["shape" .. i]
    if shape ~= nil and shape ~= "" then
      uiP(t, a, -50, -32, 1.0, active and white or "FFA8ADB3", shape)
      uiT(t, a, 0, 33, 15, active and white or "FFA8ADB3", "C", string.match(h["slot" .. i] or "", "%d+/%d+") or "")
    end
  end
  if h.mode ~= nil and h.mode ~= "" then
    uiR(t, "@GunMode:50,74", -54, -20, 108, 40, "AA000000")
    uiT(t, "@GunMode:50,74", 0, 6, 17, white, "C", h.mode)
  end
  -- the list of the ^ arrow, going up
  if h.pick ~= nil and h.pick ~= "" then
    local a = (h.pick == "H" and "31" or "69") .. ",68"
    local rows = {}
    for row in string.gmatch(h.list or "", "[^\n]+") do rows[#rows + 1] = row end
    for i, row in ipairs(rows) do
      local y = -(#rows - i) * 30
      uiR(t, a, -60, y - 21, 120, 28, dark)
      uiT(t, a, 0, y, 16, string.sub(row, 1, 1) == ">" and yellow or white, "C", row)
    end
  end
  -- kill messages
  if h.feed ~= nil and h.feed ~= "" then
    uiR(t, "0,40", 8, 0, 20 + 8 * #h.feed, 30, dark)
    uiT(t, "0,40", 18, 21, 16, white, "L", h.feed)
  end
  -- helmet and vest: level and what is left
  for i, key in ipairs({ "helmet", "vest" }) do
    local a, x = "12,100", (i - 1) * 52
    local lvl, dur = h[key] or 0, h[key .. "Dur"] or 0
    local c = lvl > 0 and white or "55FFFFFF"
    uiR(t, a, x, -47, 46, 48, dark, 6)
    if key == "helmet" then
      uiP(t, a, x, -47, 1, c, "9,23,12,12,20,7,28,8,35,13,37,22,37,31,27,31,24,23")
    else
      uiP(t, a, x, -47, 1, c, "13,6,19,6,23,13,27,6,33,6,33,14,38,18,35,36,11,36,8,18,13,14")
    end
    if lvl > 0 then
      uiT(t, a, x + 43, -10, 14, yellow, "R", lvl)
      uiR(t, a, x + 5, -6, math.floor(36 * math.max(0, math.min(100, dur)) / 100), 4, dur > 30 and white or "FFFF3B30")
    end
  end
  if h.useText ~= nil and h.useText ~= "" then      -- the medicine in use
    uiR(t, "50,62", -110, 0, 220, 16, dark, 6)
    uiR(t, "50,62", -108, 2, math.floor(216 * math.max(0, math.min(1, h.use))), 12, "FF66BB6A", 5)
    uiT(t, "50,62", 0, -8, 18, white, "C", h.useText)
  end
  -- the bag with its count
  uiR(t, "7,100", 0, -36, 30, 32, "CC3A3F44", 8)
  uiR(t, "7,100", 6, -44, 18, 14, "CC3A3F44", 7)
  uiR(t, "7,100", 5, -20, 20, 12, "FF8A949E", 4)
  uiT(t, "7,100", 15, -52, 15, white, "C", math.floor(h.bag or 0))
  return table.concat(t, "\n")
end

uiNext = 0

function publishHud()
  self.houses = HOUSES      -- the soldiers read these to find doors and stairs
  self.trees = TREES
  self.stairs = STAIRS
  if game == nil then return end
  if cfgv("hud", true) == false then
    game.hud = nil
    return
  end
  local h = game.hud
  if h == nil then
    h = {}
    game.hud = h
  end
  h.hp = self.hp
  if self.dead then h.hp = 0 end
  h.boost = boost or 0
  h.use, h.useText = 0, ""
  if useT > 0 then
    h.use = 1 - useT / useMax
    h.useText = useName .. "  " .. math.ceil(useT) .. " s"
  elseif painT > 0 then
    h.use = 1 - painT / 6
    h.useText = "Painkiller  " .. math.ceil(painT) .. " s"
  end
  h.meds = medkits
  local healNames, healCounts = healItems()
  h.healName = healNames[healType]
  h.meds = healCounts[healType]
  h.nadeName = ({ "Frag", "Smoke", "Fire", "Flash" })[nadeType]
  h.nades = nadeCount(nadeType)
  -- helmet and vest: level 0 to 3, and what is left of it (percent)
  for _, k in ipairs({ "helmet", "vest" }) do
    local a = arm[k]
    local left = 0
    if a.lvl > 0 then left = math.floor(100 * a.dur / ARMORDEF[k].dur[a.lvl]) end
    h[k] = a.lvl
    h[k .. "Dur"] = left
  end
  h.kills = self.kills or 0
  -- the gun slots like PUBG: name and bullets
  for i = 1, 3 do
    local k = slots[i]
    local text = ""
    if k ~= nil then
      local m = mags[k] or 0
      if i == cur then m = mag or 0 end
      text = WEAPONS[k].name .. "  " .. math.floor(m) .. "/" .. math.floor(ammoBag[WEAPONS[k].ammo] or 0)
    end
    h["slot" .. i] = text
    h["shape" .. i] = SHAPES[k or ""] or ""
  end
  h.cur = cur
  if unarmed then h.cur = 0 end
  h.mode = ""
  if not unarmed and slots[cur] ~= nil then h.mode = gunMode() end
  -- the list that the ^ arrows open for 3 seconds, the chosen one has a > mark
  h.pick = ""
  h.list = ""
  if time < pickUntil then
    h.pick = pickKind
    local names, counts = healItems()
    local sel = healType
    if pickKind == "G" then
      names, counts, sel = { "Frag", "Smoke", "Fire", "Flash" }, { grenades, smokes, fires, flashes }, nadeType
    end
    local t = {}
    for i = 1, #names do
      t[i] = (i == sel and "> " or "") .. names[i] .. "  " .. counts[i]
    end
    h.list = table.concat(t, "\n")
  end
  if self.botFeed ~= nil then      -- a soldier killed a soldier
    feed(self.botFeed)
    self.botFeed = nil
  end
  if time < feedUntil then h.feed = feedText else h.feed = "" end
  -- the weapon in your hands and its bullets
  if unarmed or W == nil then
    h.gun = "FIST"
    h.mag = 0
    h.reserve = 0
  else
    h.gun = W.name
    h.mag = mag or 0
    h.reserve = reserve or 0
  end
  -- who is left: you, the soldiers that live (or will come back) and the other players
  local n = 0
  if not self.dead then n = 1 end
  for k = 1, NBOTS do
    local e = bots[k]
    if e ~= nil and ((not e.dead and e.hp > 0) or (e.dead and (e.botLives or 0) > 0)) then n = n + 1 end
  end
  if mpOn then
    for id, r in pairs(remotes) do
      if r.alive then n = n + 1 end
    end
  end
  h.remaining = n
  -- the things in the bag: grenades, medkits, painkillers ... and the guns and the packs of bullets
  local bagN = grenades + smokes + fires + flashes + medkits + painkillers + #slots
  for key, v in pairs(ammoBag) do
    if v > 0 then bagN = bagN + math.ceil(v / 30) end
  end
  h.bag = bagN
  if time >= uiNext then      -- building the screen text costs time: five times a second is enough
    uiNext = time + 0.2
    h.ui = drawHud(h)
  end
end

-- the numbers of the object "Game Rules" (game.cfg) are used when they are there
function cfgv(name, default)
  local c = nil
  if game ~= nil then c = game.cfg end
  if c ~= nil and c[name] ~= nil then return c[name] end
  return default
end

function livesLeft()
  local r = 0
  if game ~= nil and game.revive ~= nil then r = game.revive end
  return math.max(0, r - (usedLives or 0))
end

-- you come back after dying: a new place in the safe area, full health, the start kit
function revivePlayer()
  usedLives = (usedLives or 0) + 1
  local cx, cz, cr = self.x, self.z, 60
  if zone ~= nil and zone.radius ~= nil and zone.radius < 90000 and zone.x ~= nil then
    cx, cz, cr = zone.x, zone.z, zone.radius * 0.8
  end
  local nx, nz = nil, nil
  for tries = 1, 80 do
    local a = math.random() * 6.2832
    local rr = math.sqrt(math.random()) * cr
    local px, pz = cx + math.cos(a) * rr, cz + math.sin(a) * rr
    local g = groundHeight(px, pz)
    local w = waterHeight(px, pz)
    if g ~= nil and (w == nil or g > w + 0.4) and mpSpotFree(px, pz, g) then
      nx, nz = px, pz
      break
    end
  end
  if nx == nil then nx, nz = self.x, self.z end
  self.x = nx
  self.z = nz
  self.y = groundHeight(nx, nz) + 2
  self.vy = 0
  self.dead = false
  self.hp = cfgv("playerHealth", 100)
  lastHp = 100
  deadT = 0
  mpDeadSent = false
  self.lastBotHit = nil
  lastHitBy = 0
  self.rx = 0
  stance = 0
  giveStartKit()
  if livesLeft() < 90 then
    log("You are back! Revives left: " .. livesLeft())
  else
    log("You are back!")
  end
end

-- ===== the bag =====
function storeAmmo()
  mags[slots[cur]] = mag
  ammoBag[W.ammo] = reserve
end

function syncAmmo()
  W = WEAPONS[slots[cur]]
  mag = mags[slots[cur]] or 0
  reserve = ammoBag[W.ammo] or 0
end

-- the gun in the hands: its length and thickness (first person model and the one in third person)
function applyGunLook()
  if gunBase == nil then
    gunBase = {}
    local function grab(o)
      if o ~= nil then return { o.sx, o.sy, o.sz } end
      return nil
    end
    gunBase.v1 = grab(VM[1])
    gunBase.v2 = grab(VM[2])
    gunBase.pg = grab(P.gun)
  end
  local function scale(o, b)
    if o ~= nil and b ~= nil then
      o.sx = b[1] * W.thick
      o.sy = b[2] * W.thick
      o.sz = b[3] * W.len
    end
  end
  scale(VM[1], gunBase.v1)
  scale(VM[2], gunBase.v2)
  scale(P.gun, gunBase.pg)
  setGunVisible(gunOn)
end

-- AIM: zoom in (the sniper has a scope with two zoom steps); tap again for the next step, then back to normal
function applyAim()
  if aimLevel > 0 and W.ads[aimLevel] ~= nil then
    camera.fov = W.ads[aimLevel]
  else
    aimLevel = 0
    camera.fov = 50
  end
end

function toggleAim()
  aimLevel = (aimLevel + 1) % (#W.ads + 1)
  applyAim()
  if aimLevel > 0 then playSound("pin", 0.25, 1.8) end
end

function switchWeapon(k)
  if reloadT > 0 then reloadT = 0 end
  reloadAim = 0
  storeAmmo()
  cur = k
  syncAmmo()
  aimLevel = 0
  applyAim()
  applyGunLook()
  fireT = 0.3
  playSound("swap", 0.7)
  log("Weapon: " .. W.name .. "   " .. mag .. " / " .. reserve .. "  (" .. AMMONAMES[W.ammo] .. ")   full damage to " .. W.near .. " m, range " .. W.far .. " m")
end

-- ===== fists: all the guns go to the bag (they are on the back), and FIRE punches =====
function holsterGuns()
  if unarmed or swapPhase ~= 0 then return end
  reloadAim = 0
  pendingK = 0            -- 0 = nothing in the hands
  swapPhase = 1
  swapT = 0
  aimLevel = 0
  applyAim()
  fireT = math.max(fireT, 0.6)
end

function equipFromFists(k)
  unarmed = false
  if k ~= nil and k ~= cur then switchWeapon(k) end
  applyGunLook()
  swapPhase = 2           -- the gun comes up from below
  swapT = 0
  swapK = 1
  updateBackGun()
  setGunVisible(gunOn)
  if vmOn then setVm(true) end
  log("The " .. W.name .. " is in your hands")
end

function punch()
  punchCd = 0.55
  punchT = 0.28
  playSound("hit", 0.5, 1.4)
  local yaw = math.rad(input.yaw)
  local fx, fz = -math.sin(yaw), -math.cos(yaw)
  for k = 1, NBOTS do
    local e = bots[k]
    if e ~= nil and not e.dead and e.hp > 0 then
      local dx, dz = e.x - self.x, e.z - self.z
      local d = math.sqrt(dx * dx + dz * dz)
      if d < 1.9 and math.abs(e.y - self.y) < 1.4 then
        local dot = (dx * fx + dz * fz) / math.max(d, 0.01)
        if dot > 0.55 or d < 0.7 then
          e.hp = e.hp - (hasPan and 60 or 24)      -- a frying pan hits harder than a fist
          if mpOn and not net.isHost then net.sendR("BH," .. k .. ",24") end
          e.lastAttacker = nil
          e.hitByPlayer = true
          e.lastRemote = nil
          if e.hp <= 0 then camera.hit = 2 else camera.hit = 1 end
          if e.hp <= 0 then log("Knocked out an enemy!  " .. countAlive() .. " left") end
          break
        end
      end
    end
  end
end

-- A smooth change, like PUBG: the gun in the hands goes down, the weapon is changed while it is down, and the new gun comes up.
-- (the arms and the gun of the soldier, or the gun in front of you in first person, move down and up)
function startSwap(k)
  if unarmed then
    equipFromFists(k)
    return
  end
  if swapPhase == 0 and k == cur then return end
  pendingK = k
  if swapPhase == 0 then
    swapPhase = 1
    swapT = 0
    aimLevel = 0
    applyAim()          -- you leave the scope at once
  elseif swapPhase == 2 then
    swapPhase = 1       -- already coming up: go down again, from where the gun is now
    swapT = (1 - swapK) * 0.22
  end
  fireT = math.max(fireT, 0.6)
end

function updateSwap(dt)
  if swapPhase == 0 then return end
  swapT = swapT + dt
  fireT = math.max(fireT, 0.05)     -- no shooting while the gun moves
  if swapPhase == 1 then
    local e = math.min(1, swapT / 0.22)
    swapK = e * e * (3 - 2 * e)
    if swapT >= 0.22 then
      if pendingK == 0 then
        -- the gun is down: it goes to the bag, the hands are empty
        unarmed = true
        swapPhase = 0
        swapK = 0
        setGunVisible(gunOn)
        updateBackGun()
        if vmOn then setVm(true) end
        log("The guns are in the bag. FIRE = punch. Tap a number or WEAPON to take a gun out")
      else
        switchWeapon(pendingK)      -- the change itself, while the gun is down
        swapPhase = 2
        swapT = 0
        swapK = 1
      end
    end
  else
    local e = math.min(1, swapT / 0.3)
    swapK = 1 - e * e * (3 - 2 * e)
    if swapT >= 0.3 then
      swapPhase = 0
      swapK = 0
    end
  end
end

function nextWeapon()
  if unarmed then
    equipFromFists(cur)
    return
  end
  if #slots > 1 then
    local base = cur
    if swapPhase ~= 0 then base = pendingK end
    startSwap(base % #slots + 1)
  else
    log("You carry only one weapon")
  end
end

function addAmmo(key, n)
  ammoBag[key] = math.min(AMMOCAP[key], (ammoBag[key] or 0) + n)
  if W.ammo == key then reserve = ammoBag[key] end
  log("+" .. n .. " " .. AMMONAMES[key] .. " ammo  (" .. ammoBag[key] .. ")")
end

function addWeapon(key, magOverride)
  local w = WEAPONS[key]
  if w == nil then return end
  for i = 1, #slots do
    if slots[i] == key then
      addAmmo(w.ammo, magOverride or w.mag)
      log("You already carry the " .. w.name .. " - took its ammo")
      return
    end
  end
  storeAmmo()
  if #slots < MAXWEAPONS then
    slots[#slots + 1] = key
    mags[key] = magOverride or w.mag
    log("Picked up the " .. w.name .. "  (bag: " .. #slots .. " / " .. MAXWEAPONS .. " weapons)")
    startSwap(#slots)
  else
    -- the bag is full: the weapon in your hands is swapped for the new one
    local old = slots[cur]
    clearAtt(old)
    spawnDrop(old, mags[old] or 0)          -- the old gun falls on the ground with its bullets
    drops[#drops].armed = true              -- so the loot window offers it at once
    mags[old] = nil
    slots[cur] = key
    mags[key] = magOverride or w.mag
    syncAmmo()
    applyGunLook()
    log("Dropped the " .. WEAPONS[old].name .. ", took the " .. w.name)
  end
  if magOverride == nil then addAmmo(w.ammo, w.mag) end
  tryStash(false)
end

-- ===== gun attachments: red dot, 2x and 4x scopes, a suppressor, an extended magazine, a vertical grip =====
-- they are fitted by themselves to the gun in your hands (or to another gun that fits) when you pick them up
ATTNAMES = { "Red dot sight", "2x scope", "4x scope", "Suppressor", "Extended magazine", "Vertical grip", "6x scope", "8x scope" }
EXTMAG = { rifle = 10, akm = 10, smg = 10, uzi = 10, pistol = 6, shotgun = 3, sks = 4, sniper = 2 }
SCOPEADS = { 36, 24, 13, [7] = 9, [8] = 6.5 }
BASEW = {}
for key, w in pairs(WEAPONS) do
  BASEW[key] = { mag = w.mag, spread = w.spread, recoil = w.recoil, vol = w.vol, ads = w.ads }
end
att = {}
attStash = { 0, 0, 0, 0, 0, 0, 0, 0 }      -- in the bag, they are fitted by themselves to a gun that fits
attOff = { 0, 0, 0, 0, 0, 0, 0, 0 }        -- taken off by you: they stay off until you put them on again
ATTB = nil
ATTSHORT = { "DOT", "2X", "4X", "SUPP", "MAG+", "GRIP", "6X", "8X" }
ATTCOL = { { 0.9, 0.2, 0.2 }, { 0.2, 0.8, 0.8 }, { 0.2, 0.5, 0.95 }, { 0.3, 0.3, 0.36 }, { 0.95, 0.6, 0.1 }, { 0.55, 0.38, 0.2 }, { 0.15, 0.6, 0.3 }, { 0.5, 0.2, 0.7 } }
ATTHEX = { "E63333", "33CCCC", "3380F2", "4D4D5C", "F29919", "8C6133", "269948", "8033B3" }

-- which attachment fits which gun
BASE = {}      -- a newer gun takes the same attachments as the gun it is built on

function isSight(k)
  return k <= 3 or k >= 7
end

function attOk(key, k)
  key = BASE[key] or key
  if key == "rocket" then return false end
  if k >= 7 and (key == "sniper" or BASE[key] == "sniper") then return true end
  if isSight(k) then return key == "rifle" or key == "akm" or key == "smg" or key == "uzi" or key == "sks" or key == "lmg" end
  if k == 4 then return key ~= "shotgun" and key ~= "s686" and key ~= "lmg" end
  if k == 5 then return EXTMAG[key] ~= nil end
  if k == 6 then return key == "rifle" or key == "akm" or key == "smg" or key == "uzi" or key == "lmg" end
  return false
end

function canTake(key, k)
  if not attOk(key, k) then return false end
  local a = att[key]
  if isSight(k) then return a == nil or a.scope < k end
  if k == 4 then return a == nil or not a.supp end
  if k == 5 then return a == nil or not a.ext end
  if k == 6 then return a == nil or not a.grip end
  return false
end

-- the gun values with its attachments
function applyAtt(key)
  local w = WEAPONS[key]
  local b = BASEW[key]
  if w == nil or b == nil then return end
  local a = att[key]
  w.mag = b.mag
  w.spread = b.spread
  w.recoil = b.recoil
  w.vol = b.vol
  w.ads = b.ads
  if a ~= nil then
    if a.ext then w.mag = b.mag + (EXTMAG[key] or 0) end
    if a.grip then
      w.spread = b.spread * 0.85
      w.recoil = b.recoil * 0.8
    end
    if a.supp then w.vol = b.vol * 0.35 end
    if a.scope > 0 then w.ads = { SCOPEADS[a.scope] } end
  end
  if slots ~= nil and slots[cur] == key then
    if aimLevel > 0 then applyAim() end
    if gunBase ~= nil then applyGunLook() end
  end
end

function attachTo(key, k, quiet, manual)
  local a = att[key]
  if a == nil then
    a = { scope = 0, supp = false, ext = false, grip = false }
    att[key] = a
  end
  if isSight(k) then
    if a.scope > 0 then
      if manual then attOff[a.scope] = attOff[a.scope] + 1 else attStash[a.scope] = attStash[a.scope] + 1 end
    end
    a.scope = k
  elseif k == 4 then
    a.supp = true
  elseif k == 5 then
    a.ext = true
  else
    a.grip = true
  end
  applyAtt(key)
  if not quiet then log(ATTNAMES[k] .. " fitted to the " .. WEAPONS[key].name) end
end

-- fits the attachments in the stash to the guns in the bag (the gun in your hands first)
function tryStash(quiet)
  if slots == nil or #slots == 0 then return end
  for k = 6, 1, -1 do
    local guard = 0
    while attStash[k] > 0 and guard < 8 do
      guard = guard + 1
      local target = nil
      for i = 1, #slots do
        local idx = ((cur - 1 + i - 1) % #slots) + 1
        if canTake(slots[idx], k) then
          target = slots[idx]
          break
        end
      end
      if target == nil then break end
      attStash[k] = attStash[k] - 1
      attachTo(target, k, quiet)
    end
  end
end

function stashTotal(k)
  return attStash[k] + attOff[k]
end

-- is attachment k on the gun key?
function attOn(key, k)
  local a = att[key]
  if a == nil then return false end
  if isSight(k) then return a.scope == k end
  if k == 4 then return a.supp end
  if k == 5 then return a.ext end
  return a.grip
end

-- the extra bullets of a long magazine go back to the bag when the magazine becomes short
function trimMag(key)
  local w = WEAPONS[key]
  if mags ~= nil and mags[key] ~= nil and mags[key] > w.mag then
    local extra = mags[key] - w.mag
    mags[key] = w.mag
    ammoBag[w.ammo] = math.min(AMMOCAP[w.ammo], (ammoBag[w.ammo] or 0) + extra)
  end
end

-- takes attachment k off the gun (it stays in the bag, and it is not fitted again by itself)
function unequipAtt(key, k, quiet)
  local a = att[key]
  if a == nil or not attOn(key, k) then return false end
  if isSight(k) then a.scope = 0 elseif k == 4 then a.supp = false elseif k == 5 then a.ext = false else a.grip = false end
  attOff[k] = attOff[k] + 1
  applyAtt(key)
  trimMag(key)
  if slots ~= nil and slots[cur] == key then syncAmmo() end
  if not quiet then log(ATTNAMES[k] .. " taken off the " .. WEAPONS[key].name) end
  return true
end

-- the bag screen: tap an attachment to put it on or take it off the gun in your hands
function toggleAtt(k)
  if unarmed or slots == nil or slots[cur] == nil then log("Take a gun in your hands first") return end
  local key = slots[cur]
  if attOn(key, k) then
    unequipAtt(key, k)
    return
  end
  if stashTotal(k) <= 0 then log("You have no " .. ATTNAMES[k]) return end
  if not attOk(key, k) then log("The " .. ATTNAMES[k] .. " does not fit the " .. WEAPONS[key].name) return end
  if attOff[k] > 0 then attOff[k] = attOff[k] - 1 else attStash[k] = attStash[k] - 1 end
  attachTo(key, k, false, true)
  syncAmmo()
end

-- the bag screen: put an attachment on the ground (one in the bag first, else the one on your gun)
function dropAtt(k)
  if self.car ~= nil then log("Get out of the vehicle first") return end
  local key = nil
  if slots ~= nil then key = slots[cur] end
  if stashTotal(k) > 0 then
    if attOff[k] > 0 then attOff[k] = attOff[k] - 1 else attStash[k] = attStash[k] - 1 end
  elseif key ~= nil and attOn(key, k) then
    unequipAtt(key, k, true)
    attOff[k] = attOff[k] - 1
  else
    log("You have no " .. ATTNAMES[k] .. " to drop")
    return
  end
  local c = ATTCOL[k]
  if not placeDrop("att", k, 1, 0.22, 0.22, 0.22, c[1], c[2], c[3]) then
    attOff[k] = attOff[k] + 1
    return
  end
  playSound("pickup", 0.6, 0.7)
  log("Dropped the " .. ATTNAMES[k] .. ". Walk over it to take it again")
end

function giveAttachment(k, quiet)
  attStash[k] = attStash[k] + 1
  local before = attStash[k]
  tryStash(quiet)
  if attStash[k] >= before and not quiet then
    log("Picked up the " .. ATTNAMES[k] .. " - no gun can use it now, it goes on the next gun that fits")
  end
end

-- a gun leaves the bag: its attachments go back to the stash (and the extra bullets of a long magazine to the bag)
function clearAtt(key)
  local a = att[key]
  if a == nil then return end
  if a.scope > 0 then attStash[a.scope] = attStash[a.scope] + 1 end
  if a.supp then attStash[4] = attStash[4] + 1 end
  if a.ext then attStash[5] = attStash[5] + 1 end
  if a.grip then attStash[6] = attStash[6] + 1 end
  att[key] = nil
  applyAtt(key)
  local w = WEAPONS[key]
  if mags ~= nil and mags[key] ~= nil and mags[key] > w.mag then
    local extra = mags[key] - w.mag
    mags[key] = w.mag
    ammoBag[w.ammo] = math.min(AMMOCAP[w.ammo], (ammoBag[w.ammo] or 0) + extra)
  end
end

-- ===== dropping a weapon =====
ACOL = { r556 = { 0.95, 0.8, 0.15 }, r9 = { 0.95, 0.5, 0.1 }, g12 = { 0.85, 0.2, 0.2 }, r762 = { 0.25, 0.45, 0.95 }, rkt = { 0.35, 0.5, 0.3 } }

-- puts a small thing on the ground in front of the player: kind = "weapon", "med", "ammo" or "gren"
dropSeq = 0

function placeDrop(kind, key, amt, sx, sy, sz, r, g, b, dur)
  local yaw = math.rad(input.yaw)
  local x = self.x - math.sin(yaw) * 1.4 + (math.random() - 0.5) * 0.5
  local z = self.z - math.cos(yaw) * 1.4 + (math.random() - 0.5) * 0.5
  if dropPile ~= nil then
    -- a loot pile: the things lie in a ring around the place where he died
    local a = math.random() * 6.28
    local rr = 0.4 + math.random() * 0.9
    x = dropPile.x + math.cos(a) * rr
    z = dropPile.z + math.sin(a) * rr
  end
  local gy = groundHeight(x, z)
  local ok, o = pcall(spawn, "cube", x, gy + 0.14, z)
  if not ok then return false end
  o.sx = sx
  o.sy = sy
  o.sz = sz
  o.r = r
  o.g = g
  o.b = b
  o.emit = 0.45
  o.shadow = false
  o.collider = 0
  o.ry = math.deg(yaw)
  dropSeq = dropSeq + 1
  local uid = (net.id or 0) * 100000 + dropSeq
  drops[#drops + 1] = { o = o, kind = kind, key = key, mag = amt, amt = amt, t = 0, armed = false, y = gy + 0.14, uid = uid, dur = dur }
  if mpOn then
    -- the others see the thing on the ground too
    local msg = "I," .. uid .. "," .. kind .. "," .. tostring(key or "-") .. "," .. amt .. "," .. mpr2(sx) .. "," .. mpr2(sy) .. "," .. mpr2(sz) .. "," ..
      mpr2(r) .. "," .. mpr2(g) .. "," .. mpr2(b) .. "," .. mpr2(x) .. "," .. mpr2(gy + 0.14) .. "," .. mpr2(z) .. "," .. mpr2(math.deg(yaw)) .. "," .. mpr2(dur or 0)
    drops[#drops].msg = msg
    net.sendR(msg)
  end
  if #drops > 30 then
    destroy(drops[1].o)
    table.remove(drops, 1)
  end
  return true
end

function spawnDrop(key, m)
  local w = WEAPONS[key]
  local c = ACOL[w.ammo]
  placeDrop("weapon", key, m, 0.16, 0.12, 0.9 * w.len, c[1], c[2], c[3])
end

-- the first to N kills wins (an option of the game menu at the start)
function killGoal()
  if game ~= nil and game.killGoal ~= nil then return game.killGoal end
  return 0
end

function scoreText()
  local g = killGoal()
  if g <= 0 then return "" end
  return "   Kills " .. (self.kills or 0) .. "/" .. g
end

function checkKillGoal()
  local g = killGoal()
  if g <= 0 or goalDone then return end
  local winner, mine = nil, false
  if teamMode() then
    local t = { 0, 0 }
    local mt = myTeam()
    t[mt] = t[mt] + (self.kills or 0)
    for id, r in pairs(remotes) do
      local tm = teamOfId(id)
      t[tm] = t[tm] + (r.kills or 0)
    end
    for k = 1, NBOTS do
      local e = bots[k]
      if e ~= nil and e.team ~= nil then t[e.team] = t[e.team] + (e.kills or 0) end
    end
    for tm = 1, 2 do
      if t[tm] >= g then
        winner = "The " .. (tm == 1 and "BLUE" or "RED") .. " team"
        mine = tm == mt
      end
    end
  else
    if (self.kills or 0) >= g then
      winner = "You"
      mine = true
    end
    for id, r in pairs(remotes) do
      if (r.kills or 0) >= g then winner = "Player " .. id end
    end
    for k = 1, NBOTS do
      local e = bots[k]
      if e ~= nil and (e.kills or 0) >= g then winner = "A soldier" end
    end
  end
  if winner ~= nil then
    goalDone = true
    over = true
    if mine then
      log("YOU WIN!  " .. winner .. " reached " .. g .. " kills.")
    else
      log("GAME OVER!  " .. winner .. " reached " .. g .. " kills.")
    end
  end
end

-- a player who dies leaves what he carries on the ground, in a pile where he fell (the others see it and can take it)
function dropAllOnDeath()
  storeAmmo()
  dropPile = { x = self.x, z = self.z }
  -- the guns, with the bullets that are in them
  for i = 1, #slots do
    local k = slots[i]
    if WEAPONS[k] ~= nil then spawnDrop(k, (mags ~= nil and mags[k]) or 0) end
  end
  -- the ammo in his bag: packs (at most three of each kind)
  for key, pk in pairs(DROPPACK) do
    local have = ammoBag[key] or 0
    local n = 0
    while have > 0 and n < 3 do
      local take = math.min(have, pk)
      if not placeDrop("ammo", key, take, 0.3, 0.18, 0.22, ACOL[key][1], ACOL[key][2], ACOL[key][3]) then break end
      have = have - take
      n = n + 1
    end
    ammoBag[key] = 0
  end
  syncAmmo()
  -- the armor, with what is left of it
  for i = 1, 3 do
    local a = arm[ARMKINDS[i]]
    if a.lvl > 0 and a.dur > 0 then
      placeArmor(ARMKINDS[i], a.lvl, a.dur)
      a.lvl = 0
      a.dur = 0
    end
  end
  publishArmor()
  -- medkits, grenades, painkillers, flash grenades
  for i = 1, math.min(medkits, 2) do placeDrop("med", nil, 1, 0.34, 0.2, 0.42, 0.95, 0.3, 0.3) end
  for i = 1, math.min(grenades, 2) do placeDrop("gren", nil, 1, 0.2, 0.2, 0.3, 0.3, 0.5, 0.25) end
  if painkillers > 0 then placeDrop("pain", nil, 1, 0.2, 0.28, 0.2, 0.25, 0.6, 0.95) end
  if flashes > 0 then placeDrop("flash", nil, 1, 0.22, 0.22, 0.22, 0.98, 0.96, 0.7) end
  dropPile = nil
end

-- ammo: a pack of bullets is dropped each time (30 / 25 / 5 / 5 by kind)
DROPPACK = { r556 = 30, r9 = 25, g12 = 5, r762 = 5, rkt = 1 }

function dropAmmo(key)
  if self.car ~= nil then log("Get out of the vehicle first") return end
  storeAmmo()
  local have = ammoBag[key] or 0
  if have <= 0 then log("You have no " .. AMMONAMES[key] .. " ammo to drop") return end
  local n = math.min(have, DROPPACK[key])
  if not placeDrop("ammo", key, n, 0.3, 0.18, 0.22, ACOL[key][1], ACOL[key][2], ACOL[key][3]) then return end
  ammoBag[key] = have - n
  syncAmmo()
  playSound("pickup", 0.6, 0.7)
  log("Dropped " .. n .. " " .. AMMONAMES[key] .. " bullets. Walk over them to take them again")
end

function dropMed()
  if self.car ~= nil then log("Get out of the vehicle first") return end
  if medkits <= 0 then log("You have no medkit to drop") return end
  if not placeDrop("med", nil, 1, 0.34, 0.2, 0.42, 0.95, 0.3, 0.3) then return end
  medkits = medkits - 1
  playSound("pickup", 0.6, 0.7)
  log("Dropped a medkit. Walk over it to take it again")
end

function dropGren()
  if self.car ~= nil then log("Get out of the vehicle first") return end
  if grenades <= 0 then log("You have no grenade to drop") return end
  if not placeDrop("gren", nil, 1, 0.2, 0.2, 0.3, 0.3, 0.5, 0.25) then return end
  grenades = grenades - 1
  playSound("pickup", 0.6, 0.7)
  log("Dropped a grenade. Walk over it to take it again")
end

-- takes a dropped thing into the bag; false when the bag has no room for it (it stays on the ground)
function pickDrop(d)
  if d.kind == "weapon" then
    addWeapon(d.key, d.mag)
    return true
  elseif d.kind == "med" then
    if medkits >= MAXMED then return false end
    medkits = math.min(MAXMED, medkits + d.amt)
    playSound("pickup", 0.8)
    log("Medkit in the bag (" .. medkits .. ")")
    return true
  elseif d.kind == "gren" then
    if grenades >= MAXGREN then return false end
    grenades = math.min(MAXGREN, grenades + d.amt)
    playSound("pickup", 0.8)
    log("Grenade in the bag (" .. grenades .. ")")
    return true
  elseif d.kind == "pain" then
    if painkillers >= MAXPAIN then return false end
    painkillers = painkillers + 1
    playSound("pickup", 0.8)
    log("Painkiller in the bag (" .. painkillers .. ")")
    return true
  elseif d.kind == "flash" then
    if flashes >= MAXGREN then return false end
    flashes = flashes + 1
    playSound("pickup", 0.8)
    log("Flash grenade in the bag (" .. flashes .. ")")
    return true
  elseif d.kind == "armor" then
    return equipArmor(d.key, d.amt, d.dur)
  elseif d.kind == "att" then
    giveAttachment(d.key, false)
    playSound("pickup", 0.8)
    return true
  elseif d.kind == "ammo" then
    if (ammoBag[d.key] or 0) >= AMMOCAP[d.key] then return false end
    playSound("pickup", 0.8)
    addAmmo(d.key, d.amt)
    return true
  end
  return true
end

-- drops the weapon in slot n (the one in your hands if n is not given); you keep at least one weapon
function dropWeapon(n)
  if self.car ~= nil then log("Get out of the vehicle first") return end
  n = n or cur
  if slots[n] == nil then return end
  if #slots <= 1 then log("You must keep one weapon") return end
  storeAmmo()
  local key = slots[n]
  clearAtt(key)
  local m = mags[key] or 0
  table.remove(slots, n)
  mags[key] = nil
  if n < cur then
    cur = cur - 1
  elseif cur > #slots then
    cur = #slots
  end
  reloadT = 0
  syncAmmo()
  aimLevel = 0
  applyAim()
  applyGunLook()
  fireT = 0.3
  spawnDrop(key, m)
  tryStash(true)
  playSound("pickup", 0.6, 0.7)
  log("Dropped the " .. WEAPONS[key].name .. " (" .. m .. " rounds in it). Walk over it to pick it up again")
end

-- dropped weapons turn slowly on the ground; walk away from one and back to take it again
function updateDrops(dt)
  nearDrops = {}
  for i = #drops, 1, -1 do
    local d = drops[i]
    d.t = d.t + dt
    d.o.ry = d.o.ry + 50 * dt
    d.o.y = d.y + math.sin(d.t * 3) * 0.05
    local dx, dz = d.o.x - self.x, d.o.z - self.z
    local dd = dx * dx + dz * dz
    if not d.armed then
      if dd > 6.5 then d.armed = true end
    elseif dd < 2.25 and self.car == nil and not self.dead then
      nearDrops[#nearDrops + 1] = d      -- shown in the loot window, you tap to take it
    end
  end
end

-- loot scripts leave their gifts in these fields of the player; they are put into the bag here
function collectLoot()
  if (self.addR556 or 0) > 0 then addAmmo("r556", self.addR556); self.addR556 = 0 end
  if (self.addR9 or 0) > 0 then addAmmo("r9", self.addR9); self.addR9 = 0 end
  if (self.addG12 or 0) > 0 then addAmmo("g12", self.addG12); self.addG12 = 0 end
  if (self.addR762 or 0) > 0 then addAmmo("r762", self.addR762); self.addR762 = 0 end
  if (self.addRkt or 0) > 0 then addAmmo("rkt", self.addRkt); self.addRkt = 0 end
  if (self.addSmoke or 0) > 0 then
    smokes = math.min(MAXGREN, smokes + self.addSmoke)
    self.addSmoke = 0
    log("Smoke grenades: " .. smokes)
  end
  if (self.addFire or 0) > 0 then
    fires = math.min(MAXGREN, fires + self.addFire)
    self.addFire = 0
    log("Fire grenades: " .. fires)
  end
  if (self.addFlash or 0) > 0 then
    flashes = math.min(MAXGREN, flashes + self.addFlash)
    self.addFlash = 0
    log("Flash grenades: " .. flashes)
  end
  if (self.addPain or 0) > 0 then
    painkillers = math.min(MAXPAIN, painkillers + self.addPain)
    self.addPain = 0
    log("Painkillers: " .. painkillers .. ". Tap HEAL to take one")
  end
  if self.addBand ~= nil then bandages = math.min(MAXBAND, (bandages or 0) + self.addBand); self.addBand = nil end
  if self.addAid ~= nil then aids = math.min(MAXAID, (aids or 0) + self.addAid); self.addAid = nil end
  if self.addDrink ~= nil then drinks = math.min(MAXDRINK, (drinks or 0) + self.addDrink); self.addDrink = nil end
  for i = 1, 3 do
    local kind = ARMKINDS[i]
    for lv = 1, 3 do
      local f = "add" .. string.upper(string.sub(kind, 1, 1)) .. string.sub(kind, 2) .. lv
      if (self[f] or 0) > 0 then
        self[f] = 0
        equipArmor(kind, lv)
      end
    end
  end
  for k = 1, 8 do
    local f = "addAtt" .. k
    if (self[f] or 0) > 0 then
      self[f] = 0
      giveAttachment(k, false)
    end
  end
  if (self.addGren or 0) > 0 then
    grenades = math.min(MAXGREN, grenades + self.addGren)
    self.addGren = 0
    log("Grenades: " .. grenades)
  end
  if (self.addMed or 0) > 0 then
    medkits = math.min(MAXMED, medkits + self.addMed)
    self.addMed = 0
    log("Medkit in the bag (" .. medkits .. "). Tap HEAL to use one")
  end
  if self.addWeapon ~= nil and self.addWeapon ~= "" then
    local k = self.addWeapon
    self.addWeapon = ""
    addWeapon(k)
  end
end

function useMedkit()
  if medkits <= 0 then
    log("No medkit in the bag")
  elseif self.hp >= 100 then
    log("Your health is full")
  else
    startUse(8, "Medkit", function()
    medkits = medkits - 1
    self.hp = 100
    playSound("pickup", 0.8)
    log("Medkit used: full health.  Medkits left: " .. medkits)
    end)
  end
end

-- ===== footsteps like PUBG: one step each stride, the sound depends on the ground; running is loud, crouching is quiet, lying is nearly silent =====
roads = {}
function loadRoads()
  roads = {}
  local i = 1
  while true do
    local r = find("Road " .. i)
    if r == nil then break end
    roads[#roads + 1] = { x = r.x, z = r.z, hl = r.sz / 2, hw = r.sx / 2, s = math.sin(math.rad(r.ry)), c = math.cos(math.rad(r.ry)) }
    i = i + 1
  end
end

function onRoad(x, z)
  for i = 1, #roads do
    local r = roads[i]
    local dx, dz = x - r.x, z - r.z
    if math.abs(dx) < r.hl + r.hw and math.abs(dz) < r.hl + r.hw then
      local along = dx * r.s + dz * r.c
      local across = dx * r.c - dz * r.s
      if math.abs(along) < r.hl and math.abs(across) < r.hw then return true end
    end
  end
  return false
end

-- fy = the height of the feet
function surfaceUnder(x, fy, z, roofFn)
  if roofFn ~= nil then
    local top = roofFn(x, fy + 0.4, z)
    if top ~= nil and fy - top < 0.5 then return "wood" end
  end
  if onRoad(x, z) then return "road" end
  return "grass"
end

stepAcc = 0
stepFoot = 1
function updateFootsteps(dt, hspeed)
  if stance == 2 and hspeed > 0.3 then hspeed = hspeed * 0.5 end
  stepAcc = stepAcc + hspeed * dt
  local stride = 1.5
  local vol = 0.55
  if stance == 1 then
    stride = 0.9
    vol = 0.2
  elseif stance == 2 then
    stride = 0.7
    vol = 0.08
  elseif not sprintOn and hspeed < 4.6 then
    stride = 1.1
    vol = 0.35
  end
  if stepAcc < stride then return end
  stepAcc = stepAcc - stride
  stepFoot = 3 - stepFoot
  if self.inWater then
    playSound("step_water_" .. stepFoot, vol * 1.2, 0.95 + math.random() * 0.1)
    return
  end
  local kind = surfaceUnder(self.x, self.y - 0.9, self.z, roofTop)
  playSound("step_" .. kind .. "_" .. stepFoot, vol, 0.95 + math.random() * 0.1)
end

-- ===== multiplayer on the same Wi-Fi: the other phones show up as soldiers; shots, hits, deaths and blasts go over the network =====
-- (every phone runs its own copy of the island; the soldiers of the computer are taken out in a multiplayer game; the vehicle a player drives is shared, loot is not)
mpOn = false
remotes = {}
remoteCars = {}      -- vehicles that another player drives: index in cars -> where it must be
rTracers = {}
mpSendT = 0
mpZoneT = 0
mpDeadSent = false
mpSeen = 0
lastHitBy = 0
MPCOL = { { 0.9, 0.2, 0.2 }, { 0.2, 0.5, 0.95 }, { 0.95, 0.8, 0.2 }, { 0.3, 0.8, 0.4 }, { 0.8, 0.3, 0.9 }, { 0.2, 0.85, 0.85 }, { 0.95, 0.5, 0.15 }, { 0.7, 0.7, 0.7 } }

function mpr2(v)
  return math.floor(v * 100 + 0.5) / 100
end

function mkPart(shape, sx, sy, sz, c)
  local ok, o = pcall(spawn, shape, 0, -50, 0)
  if not ok then return nil end
  o.sx = sx
  o.sy = sy
  o.sz = sz
  o.r = c[1]
  o.g = c[2]
  o.b = c[3]
  o.collider = 0
  return o
end

MP_SHOW = { "head", "torso", "pack", "legL", "legR", "shinL", "shinR", "armL", "armR", "handL", "handR", "bootL", "bootR", "belt", "pouch", "eyeL", "eyeR", "sleeveL", "sleeveR", "gun" }
MP_TILT = { "gun", "g2", "g3", "g4", "g5", "g6", "g7", "s1", "s2", "s3", "s4" }

-- another player: a copy of the soldier model (or, if that is not possible, a soldier made of a few boxes)
function makeAvatar(id)
  local c = MPCOL[(id - 1) % #MPCOL + 1]
  local d = { c[1] * 0.45, c[2] * 0.45, c[3] * 0.45 }
  local r = { id = id, x = 0, y = -50, z = 0, tx = 0, ty = -50, tz = 0, ry = 0, tr = 0, stance = 0, sy = 1.8, hp = 100, alive = true,
              last = time or 0, first = true, walk = 0, stepAcc = 0, stepFoot = 1, speed = 0, dead = 0 }
  -- the real soldier model: a copy of this player's own body (the same parts, so the same look)
  if cloneRig ~= nil and self ~= nil then
    local ok, root, parts = pcall(cloneRig, self, "Remote " .. id)
    if ok and root ~= nil and parts ~= nil and parts.torso ~= nil and parts.legL ~= nil then
      root.opacity = 0
      for nm, o in pairs(parts) do o.opacity = 0 end
      for i = 1, #MP_SHOW do
        if parts[MP_SHOW[i]] ~= nil then parts[MP_SHOW[i]].opacity = 1 end
      end
      for nm, v in pairs(GUNSHOW.rifle) do
        if parts[nm] ~= nil then parts[nm].opacity = 1 end
      end
      root.y = -50
      r.root = root
      r.pp = parts
      if teamMode() then
        -- a coloured mark above his head: blue or red
        local okm, mk = pcall(spawn, "cube", 0, -50, 0)
        if okm then
          local tc = TEAMCOL[teamOfId(id)]
          mk.sx = 0.22
          mk.sy = 0.22
          mk.sz = 0.22
          mk.r = tc[1]
          mk.g = tc[2]
          mk.b = tc[3]
          mk.emit = 1
          mk.shadow = false
          mk.collider = 0
          attach(mk, root, 0, 1.25, 0)
          r.marker = mk
        end
      end
      return r
    end
    if ok and root ~= nil then destroy(root) end
    if ok and parts ~= nil then
      for nm, o in pairs(parts) do destroy(o) end
    end
  end
  r.torso = mkPart("cube", 0.55, 0.7, 0.3, c)
  r.head = mkPart("sphere", 0.32, 0.34, 0.32, { 0.9, 0.75, 0.62 })
  r.legL = mkPart("cube", 0.22, 0.75, 0.26, d)
  r.legR = mkPart("cube", 0.22, 0.75, 0.26, d)
  r.armL = mkPart("cube", 0.16, 0.6, 0.2, c)
  r.armR = mkPart("cube", 0.16, 0.6, 0.2, c)
  r.gun = mkPart("cube", 0.08, 0.12, 0.8, { 0.12, 0.12, 0.14 })
  return r
end

function removeRemote(id)
  local r = remotes[id]
  if r == nil then return end
  if r.veh ~= nil then mpFreeCar(r.veh, id) end
  if r.pp ~= nil then
    for nm, o in pairs(r.pp) do destroy(o) end
  end
  if r.root ~= nil then destroy(r.root) end
  if r.marker ~= nil then destroy(r.marker) end
  for _, nm in ipairs({ "torso", "head", "legL", "legR", "armL", "armR", "gun" }) do
    if r[nm] ~= nil then destroy(r[nm]) end
  end
  remotes[id] = nil
end

-- puts a part at (lx right, ly up, lf forward) from the soldier's feet
function placePart(o, r, lx, ly, lf, k, rxd)
  if o == nil then return end
  local a = math.rad(r.ry)
  local sn, cs = math.sin(a), math.cos(a)
  o.x = r.x + lx * k * cs + lf * k * (-sn)
  o.z = r.z + lx * k * (-sn) + lf * k * (-cs)
  o.y = r.fy + ly * k
  o.ry = r.ry
  o.rx = rxd or 0
  o.sy = o.sy0 or o.sy
end

function remoteStep(r)
  local dx, dy, dz = r.x - self.x, r.y - self.y, r.z - self.z
  local d = math.sqrt(dx * dx + dz * dz)
  if d > 50 then return end
  local fall = 1 - d / 50
  local vol = 0.95 * fall * fall
  if r.stance == 1 then vol = vol * 0.35 elseif r.stance == 2 then vol = vol * 0.12 end
  if vol < 0.03 then return end
  r.stepFoot = 3 - r.stepFoot
  local muffled = math.abs(dy) > 2.6
  if muffled then vol = vol * 0.8 end
  local tag = "_"
  if muffled then tag = "_m" end
  local kind = surfaceUnder(r.x, r.fy, r.z, roofTop)
  playSound("step_" .. kind .. tag .. r.stepFoot, vol, 0.95 + math.random() * 0.1, panToMe(r.x, r.z))
end

function setSw(pp, nm, v)
  if pp[nm] ~= nil then pp[nm].swing = v end
end

-- the soldier model of another player: the same walking, crouching, lying and falling poses as your own body
-- the gun in his hands and his armor, whenever they change
function applyRemoteLook(r)
  local pp = r.pp
  local key = MP_WKEYS[r.w or 0]
  local sig = (r.w or 0) .. "," .. (r.hl or 0) .. "," .. (r.vl or 0)
  if r.look == sig then return end
  r.look = sig
  for _, nm in ipairs({ "gun", "g2", "g3", "g4", "g5", "g6", "g7", "s1", "s2", "s3", "s4" }) do
    if pp[nm] ~= nil then pp[nm].opacity = 0 end
  end
  if key ~= nil then
    local short = SHORTLEN[key]
    if short ~= nil then
      if pp.s1 ~= nil then
        pp.s1.opacity = 1
        pp.s1.sz = short
      end
    elseif pp.gun ~= nil then
      pp.gun.opacity = 1
    end
    local show = GUNSHOW[key]
    if show ~= nil then
      for nm, v in pairs(show) do
        if pp[nm] ~= nil then pp[nm].opacity = 1 end
      end
    end
  end
  if pp.helm ~= nil then
    pp.helm.opacity = 0
    if (r.hl or 0) > 0 then
      local c = ARMCOL[r.hl]
      pp.helm.opacity = 1
      pp.helm.r = c[1]
      pp.helm.g = c[2]
      pp.helm.b = c[3]
    end
  end
  if pp.vest ~= nil then
    pp.vest.opacity = 0
    if (r.vl or 0) > 0 then
      local c = ARMCOL[r.vl]
      pp.vest.opacity = 1
      pp.vest.r = c[1]
      pp.vest.g = c[2]
      pp.vest.b = c[3]
    end
  end
end

function updateRemoteRig(r, dt)
  local R, pp = r.root, r.pp
  applyRemoteLook(r)
  local vc = nil
  if r.veh ~= nil and cars ~= nil then vc = cars[r.veh] end
  if vc ~= nil and r.alive then
    -- he sits in a vehicle: fastened to his seat, so he moves with it exactly, in the same sitting pose as you
    local st = seatDef(vc, r.seat or 1)
    local sig = r.veh .. ":" .. (r.seat or 1)
    if r.att ~= sig then
      r.att = sig
      attach(R, vc, st[1], st[3], st[2])
    end
    local leg = vc.legSwing or 80
    local arm = 15
    if (r.seat or 1) == 1 then arm = 70 end
    if (r.aim or 0) == 1 then arm = 88 end
    setSw(pp, "legL", leg)
    setSw(pp, "legR", leg)
    setSw(pp, "shinL", -leg)
    setSw(pp, "shinR", -leg)
    setSw(pp, "armL", arm)
    setSw(pp, "armR", arm)
    for i = 1, #MP_TILT do
      if pp[MP_TILT[i]] ~= nil then pp[MP_TILT[i]].tilt = 0 end
    end
    if pp.head ~= nil then pp.head.tilt = 0 end
    return
  end
  if r.att ~= nil then
    -- he is not in a vehicle any more
    r.att = nil
    detach(R)
    R.rx = 0
  end
  local moving = r.alive and r.speed > 0.6
  if moving then r.walk = r.walk + dt * math.min(12, 2 + r.speed * 1.4) end
  local s = math.sin(r.walk)
  R.x = r.x
  R.z = r.z
  R.ry = r.ry
  local leanTo = 0
  local tl = 0
  local headTilt = 0
  if r.alive then
    r.dead = 0
    R.y = r.y
    local want = 0
    if moving then want = 38 end
    r.amp = (r.amp or 0) + (want - (r.amp or 0)) * math.min(1, dt * 8)
    local a = r.amp
    local legL, legR = a * s, -a * s
    local shL, shR = -a * 0.9 * math.max(0, 0.35 - s), -a * 0.9 * math.max(0, 0.35 + s)
    local arm = 66
    local armD = a * 0.12 * s
    if (r.w or 0) == 0 then
      arm = 14
      armD = a * 0.6 * s
    elseif (r.aim or 0) == 1 then
      arm = 88
      armD = 0
    end
    if r.stance == 1 then
      local st = 0
      if moving then st = 6 * s end
      legL, legR, shL, shR = 55 + st, 55 - st, -96 - st, -96 + st
    elseif r.stance == 2 then
      local st = 0
      if moving then st = 8 * math.sin(r.walk * 0.7) end
      legL, legR, shL, shR = st, -st, 0, 0
      arm = 150
      armD = 0
      tl = 88
      headTilt = 80
      leanTo = -88
    end
    setSw(pp, "legL", legL)
    setSw(pp, "legR", legR)
    setSw(pp, "shinL", shL)
    setSw(pp, "shinR", shR)
    setSw(pp, "armL", arm + armD)
    setSw(pp, "armR", arm - armD)
    R.rx = R.rx + (leanTo - R.rx) * math.min(1, dt * 6)
    if moving then
      r.stepAcc = r.stepAcc + r.speed * dt
      if r.stepAcc >= 1.5 then
        r.stepAcc = r.stepAcc - 1.5
        remoteStep(r)
      end
    end
  else
    -- down: he tips over backwards and sinks to the ground
    r.dead = r.dead + dt
    local k = math.min(1, r.dead / 0.6)
    R.rx = 84 * k
    R.y = r.fy + 0.9 - 0.7 * k
    setSw(pp, "legL", 0)
    setSw(pp, "legR", 0)
    setSw(pp, "shinL", 0)
    setSw(pp, "shinR", 0)
    setSw(pp, "armL", 55 + 80 * k)
    setSw(pp, "armR", 55 + 80 * k)
  end
  for i = 1, #MP_TILT do
    if pp[MP_TILT[i]] ~= nil then pp[MP_TILT[i]].tilt = tl end
  end
  if pp.head ~= nil then pp.head.tilt = headTilt end
end

function updateRemote(r, dt)
  if r.first then
    r.x, r.y, r.z, r.ry = r.tx, r.ty, r.tz, r.tr
    r.first = false
  end
  local f = math.min(1, 10 * dt)
  local ox, oz = r.x, r.z
  r.x = r.x + (r.tx - r.x) * f
  r.y = r.y + (r.ty - r.y) * f
  r.z = r.z + (r.tz - r.z) * f
  local da = (r.tr - r.ry + 540) % 360 - 180
  r.ry = r.ry + da * f
  local spd = math.sqrt((r.x - ox) * (r.x - ox) + (r.z - oz) * (r.z - oz)) / math.max(dt, 0.001)
  r.speed = r.speed + (spd - r.speed) * math.min(1, 6 * dt)
  local k = (r.sy or 1.8) / 1.8
  r.fy = r.y - (r.sy or 1.8) / 2
  if r.root ~= nil then
    updateRemoteRig(r, dt)
    return
  end
  if r.alive then
    local moving = r.speed > 0.6
    if moving then r.walk = r.walk + dt * math.min(12, 2 + r.speed * 1.4) end
    local sw = 0
    if moving then sw = math.sin(r.walk) * 35 end
    placePart(r.legL, r, -0.14, 0.375, 0, k, sw)
    placePart(r.legR, r, 0.14, 0.375, 0, k, -sw)
    placePart(r.torso, r, 0, 1.1, 0, k, 0)
    placePart(r.head, r, 0, 1.62, 0, k, 0)
    placePart(r.armL, r, -0.36, 1.12, 0.2, k, -70)
    placePart(r.armR, r, 0.36, 1.12, 0.2, k, -70)
    placePart(r.gun, r, 0.1, 1.1, 0.55, k, 0)
    if moving then
      r.stepAcc = r.stepAcc + r.speed * dt
      if r.stepAcc >= 1.5 then
        r.stepAcc = r.stepAcc - 1.5
        remoteStep(r)
      end
    end
  else
    -- down: he lies on the ground
    r.dead = r.dead + dt
    placePart(r.torso, r, 0, 0.2, 0.3, 1, -85)
    placePart(r.head, r, 0, 0.2, 0.95, 1, 0)
    placePart(r.legL, r, -0.14, 0.14, -0.6, 1, -85)
    placePart(r.legR, r, 0.14, 0.14, -0.6, 1, -85)
    placePart(r.armL, r, -0.4, 0.14, 0.2, 1, -85)
    placePart(r.armR, r, 0.4, 0.14, 0.2, 1, -85)
    placePart(r.gun, r, 0.6, 0.1, 0.2, 1, 0)
  end
end

-- which ear: -1 = left ... 1 = right, from where you look
-- how loud something at (x, z) is for you: 1 next to you, 0 at "range" metres and farther
function hear(x, z, range)
  local dx, dz = x - self.x, z - self.z
  local k = math.max(0, 1 - math.sqrt(dx * dx + dz * dz) / range)
  return k * k
end

function panToMe(x, z)
  local lx, lz = camera.fx or 0, camera.fz or -1
  local ll = math.sqrt(lx * lx + lz * lz)
  if ll < 0.001 then return 0 end
  lx = lx / ll
  lz = lz / ll
  local dx, dz = x - self.x, z - self.z
  local d = math.sqrt(dx * dx + dz * dz)
  if d < 1.5 then return 0 end
  return math.max(-1, math.min(1, (dx * -lz + dz * lx) / d))
end

function netShot(ox, oy, oz, dx, dy, dz, rocket)
  local rk = 0
  if rocket then rk = 1 end
  local msg = "S," .. mpr2(ox) .. "," .. mpr2(oy) .. "," .. mpr2(oz) .. "," .. mpr2(dx * 100) .. "," .. mpr2(dy * 100) .. "," .. mpr2(dz * 100) .. "," .. rk
  if rocket then net.sendR(msg) else net.send(msg) end      -- a rocket must arrive, a bullet may be lost
end

-- a shot of another player: the sound from where he stands (in the right ear), the flash and a tracer
mpErrShown = false
MPVER = 14      -- the version of the multiplayer messages: both phones must have the same (load the sample game again on both)

-- calls a function of the multiplayer code and shows the first error in the log (so that I can see what went wrong)
function mpSafe(fn, a, b, c, d)
  local ok, err = pcall(fn, a, b, c, d)
  if not ok and not mpErrShown then
    mpErrShown = true
    log("Multiplayer error: " .. tostring(err))
  end
end

-- where a bullet of another player ends (wall, tree, water or ground): the mark it leaves, like your own bullets. Returns the distance flown.
function remoteImpact(ox, oy, oz, ux, uy, uz)
  local step = 0.4
  local x, y, z = ox, oy, oz
  for i = 1, 250 do
    x = x + ux * step
    y = y + uy * step
    z = z + uz * step
    local g = groundHeight(x, z)
    local wy = waterHeight(x, z)
    if pointInWall(x, y, z) then
      local hx, hy, hz, nx, ny, nz, wr, wg, wb = wallEntry(x, y, z, ux, uy, uz)
      if hx ~= nil then
        impactFx(hx, hy, hz, 1, nx, ny, nz, wr, wg, wb)
      else
        impactFx(x - ux * 0.3, y - uy * 0.3, z - uz * 0.3, 1, -ux, -uy, -uz)
      end
      return i * step
    elseif treeAt(x, y, z) then
      impactFx(x - ux * 0.3, y - uy * 0.3, z - uz * 0.3, 4, -ux, -uy, -uz)
      return i * step
    elseif wy ~= nil and y < wy then
      splash(x, wy, z, 4)
      return i * step
    elseif g ~= nil and y < g then
      impactFx(x, g, z, 2, 0, 1, 0)
      return i * step
    end
  end
  return 100
end

function remoteShot(id, f)
  local ox, oy, oz = tonumber(f[1]), tonumber(f[2]), tonumber(f[3])
  local dx, dy, dz = (tonumber(f[4]) or 0) / 100, (tonumber(f[5]) or 0) / 100, (tonumber(f[6]) or 0) / 100
  if ox == nil or oy == nil or oz == nil then return end
  local rocket = (tonumber(f[7]) or 0) == 1
  local hx, hz = ox - self.x, oz - self.z
  local d = math.sqrt(hx * hx + hz * hz)
  if rocket then
    playSound("boom", 0.8 * hear(ox, oz, 130), 1.7, panToMe(ox, oz))
  else
    playSound("shot", 0.9 * hear(ox, oz, 100), 0.9 + math.random() * 0.2, panToMe(ox, oz))
  end
  muzzleFlash(ox, oy, oz)
  local ok, b = pcall(spawn, "cube", ox + dx * 0.9, oy + dy * 0.9, oz + dz * 0.9)
  if not ok then return end
  b.ry = math.deg(math.atan2(dx, dz))
  b.rx = -math.deg(math.asin(math.max(-1, math.min(1, dy))))
  b.shadow = false
  b.collider = 0
  if rocket then
    -- his rocket: it speeds up from 35 to 95 m/s and leaves smoke and a flame (it ends where the blast of his phone comes)
    b.sx = 0.12
    b.sy = 0.12
    b.sz = 0.75
    b.r = 0.3
    b.g = 0.34
    b.b = 0.26
    b.emit = 0.2
    rTracers[#rTracers + 1] = { o = b, vx = dx * 35, vy = dy * 35, vz = dz * 35, life = 6, rocket = true, spd = 35, trail = 0 }
    for i = 1, 6 do
      puff(ox - dx * (0.6 + i * 0.35) + (math.random() - 0.5) * 0.5, oy - dy * (0.6 + i * 0.35), oz - dz * (0.6 + i * 0.35) + (math.random() - 0.5) * 0.5, 0.8, 0.8, 0.8, 0.5, 2.2, 1.1, 0.5, 0.4, 0.3)
    end
  else
    -- a bullet: a bright streak, long enough to be seen
    b.sx = 0.06
    b.sy = 0.06
    b.sz = 5
    b.r = 1
    b.g = 0.85
    b.b = 0.3
    b.emit = 1
    local life = 0.5
    if d < 120 then
      -- the mark where it hit (only when he shoots close enough to see it), and the streak ends there
      local dl = math.sqrt(dx * dx + dy * dy + dz * dz) + 0.0001
      local flown = remoteImpact(ox, oy, oz, dx / dl, dy / dl, dz / dl)
      life = math.min(0.5, flown / 260 + 0.03)
    end
    rTracers[#rTracers + 1] = { o = b, vx = dx * 260, vy = dy * 260, vz = dz * 260, life = life }
  end
end

-- something another player puts on the ground: the same thing lies here (you can take it too)
function remoteDrop(f)
  local uid = tonumber(f[1])
  if uid == nil or takenIds[uid] then return end
  for i = 1, #drops do
    if drops[i].uid == uid then return end
  end
  local kind, key = f[2], f[3]
  if key == "-" then key = nil end
  local amt = tonumber(f[4]) or 1
  local x, y, z = tonumber(f[11]), tonumber(f[12]), tonumber(f[13])
  if kind == nil or x == nil or y == nil or z == nil then return end
  if key ~= nil and tonumber(key) ~= nil then key = tonumber(key) end      -- an attachment is a number, a weapon or ammo is a name
  local ok, o = pcall(spawn, "cube", x, y, z)
  if not ok then return end
  o.sx = tonumber(f[5]) or 0.2
  o.sy = tonumber(f[6]) or 0.2
  o.sz = tonumber(f[7]) or 0.2
  o.r = tonumber(f[8]) or 1
  o.g = tonumber(f[9]) or 1
  o.b = tonumber(f[10]) or 1
  o.emit = 0.45
  o.shadow = false
  o.collider = 0
  o.ry = tonumber(f[14]) or 0
  local dur = tonumber(f[15])
  if dur == 0 then dur = nil end
  drops[#drops + 1] = { o = o, kind = kind, key = key, mag = amt, amt = amt, t = 0, armed = false, y = y, uid = uid, dur = dur }
  drops[#drops].msg = "I," .. table.concat(f, ",")
  if #drops > 30 then
    destroy(drops[1].o)
    table.remove(drops, 1)
  end
end

-- somebody took a thing from the ground: it is gone here too
function remoteTaken(f)
  local uid = tonumber(f[1])
  if uid == nil then return end
  takenIds[uid] = true
  for i = 1, #drops do
    if drops[i].uid == uid then
      destroy(drops[i].o)
      table.remove(drops, i)
      return
    end
  end
end

-- the host tells where its soldiers are: this phone only shows them
-- (a phone whose scene has no soldiers cannot show them: the scene must be the same on all phones)
function remoteBots(f)
  local n = tonumber(f[1]) or 0
  local box = self.mpBots
  if box == nil then
    box = {}
    self.mpBots = box
  end
  if not self.mpBotsSeen then log("The host's soldiers are shown on this phone.") end
  self.mpBotsSeen = true
  local now = time or 0
  for i = 2, #f do
    local v = {}
    for x in string.gmatch(f[i], "[^:]+") do v[#v + 1] = tonumber(x) or 0 end
    if #v >= 8 then
      local k = math.floor(v[1])
      local old = box[k]
      local rec = { x = v[2], y = v[3], z = v[4], ry = v[5], spd = v[7], w = math.max(1, math.floor(v[8])), n = n, last = now, vx = 0, vz = 0 }
      local st = math.floor(v[6])
      rec.alive = st % 2 == 1
      rec.swim = math.floor(st / 2) % 2 == 1
      rec.aim = math.floor(st / 4) % 2 == 1
      rec.gone = math.floor(st / 8) % 2 == 1
      if old ~= nil then
        local dtp = now - old.last
        if dtp > 0.03 and dtp < 0.6 then
          rec.vx = math.max(-12, math.min(12, (rec.x - old.x) / dtp))
          rec.vz = math.max(-12, math.min(12, (rec.z - old.z) / dtp))
        end
      end
      box[k] = rec
    end
  end
end

-- a kill of a soldier by a player is counted on every phone
function mpCreditKill(kid)
  if kid == net.id then
    self.kills = (self.kills or 0) + 1
  elseif remotes[kid] ~= nil then
    remotes[kid].kills = (remotes[kid].kills or 0) + 1
  end
end

-- the loot crate of a dead soldier (the host tells where it is): you can take it too, the host says what is in it
mpCrates = {}

function remoteCrate(f)
  local idx = tonumber(f[1])
  local x, y, z = tonumber(f[2]), tonumber(f[3]), tonumber(f[4])
  if idx == nil or x == nil or y == nil or z == nil then return end
  local old = mpCrates[idx]
  if old ~= nil then
    if math.abs(old.x - x) < 0.1 and math.abs(old.z - z) < 0.1 then return end      -- I have this one
    destroy(old.o)
  end
  local ok, o = pcall(spawn, "cube", x, y + 0.3, z)
  if not ok then return end
  o.sx = 0.9
  o.sy = 0.55
  o.sz = 0.9
  o.r = 0.62
  o.g = 0.42
  o.b = 0.12
  o.emit = 0.45
  o.shadow = false
  o.collider = 0
  mpCrates[idx] = { o = o, x = x, y = y, z = z, t = 0, ask = 0 }
end

-- ===== crates in multiplayer: the host keeps what is in them and gives it out one thing at a time =====
CRATEKEYS = { "a556", "a9", "g12", "a762", "aRkt", "att", "gren", "med", "pain", "flash", "helmet", "vest", "boots" }

function hostCrate(cid)
  for _, c in ipairs(self.keptCrates or {}) do
    if c.cid == cid then return c end
  end
  return nil
end

function sendCrate(rid, cid)
  local c = hostCrate(cid)
  if c == nil then return end
  local t = tostring(c.loot.weapon or "-")
  for _, k in ipairs(CRATEKEYS) do t = t .. "," .. (c.loot[k] or 0) end
  net.sendR("CS," .. rid .. "," .. cid .. "," .. t .. "," .. string.gsub(tostring(c.loot.name or ""), ",", " "))
end

function giveFromCrate(rid, cid, key)
  local c = hostCrate(cid)
  if c == nil or key == nil then return end
  local v = c.loot[key]
  if v == nil or v == 0 then return end      -- somebody else was first
  if key == "weapon" then c.loot.weapon = nil else c.loot[key] = 0 end
  net.sendR("CY," .. rid .. "," .. key .. "," .. tostring(v) .. "," .. cid)
  sendCrate(rid, cid)
end

-- on the other phone: what the host says is in the crate
function showCrate(f)
  if tonumber(f[1]) ~= net.id then return end
  local box = { cid = tonumber(f[2]), far = true, name = f[17] or "Enemy" }
  if f[3] ~= nil and f[3] ~= "-" then box.weapon = f[3] end
  for i, k in ipairs(CRATEKEYS) do box[k] = tonumber(f[3 + i]) or 0 end
  if netBox == nil or netBox.cid ~= box.cid then
    netBox = box
  else
    for k, v in pairs(box) do netBox[k] = v end      -- the same table, so a closed window stays closed
    netBox.weapon = box.weapon
  end
  netSeen = time
end

function gotFromCrate(f)
  if tonumber(f[1]) ~= net.id then return end
  local key = f[2]
  local temp = {}
  if key == "weapon" then temp.weapon = f[3] else temp[key] = tonumber(f[3]) end
  takeLoot(temp, key)
end

function remoteCrateGone(f)
  local idx = tonumber(f[1])
  local c = mpCrates[idx or 0]
  if c ~= nil then
    destroy(c.o)
    mpCrates[idx] = nil
  end
end

function updateRemoteCrates(dt)
  for idx, c in pairs(mpCrates) do
    c.t = c.t + dt
    c.o.y = c.y + 0.35 + math.sin(c.t * 3) * 0.06
    c.o.ry = c.t * 50
    c.ask = c.ask - dt
    if c.ask <= 0 and not self.dead then
      local dx, dz = self.x - c.x, self.z - c.z
      if dx * dx + dz * dz < 5 and math.abs(self.y - c.y) < 3.5 then
        net.sendR("CL," .. idx)
        c.ask = 0.4
      end
    end
  end
end

function remoteCrateLoot(f)
  if tonumber(f[1]) ~= net.id then return end
  local function n(i) return tonumber(f[i]) or 0 end
  if f[3] ~= nil and f[3] ~= "-" then self.addWeapon = f[3] end
  if n(4) > 0 then self.addR556 = (self.addR556 or 0) + n(4) end
  if n(5) > 0 then self.addR9 = (self.addR9 or 0) + n(5) end
  if n(6) > 0 then self.addG12 = (self.addG12 or 0) + n(6) end
  if n(7) > 0 then self.addR762 = (self.addR762 or 0) + n(7) end
  if n(8) > 0 then self.addRkt = (self.addRkt or 0) + n(8) end
  if n(9) > 0 then
    local k = "addAtt" .. n(9)
    self[k] = (self[k] or 0) + 1
  end
  if n(10) > 0 then self.addGren = (self.addGren or 0) + n(10) end
  if n(11) > 0 then self.addMed = (self.addMed or 0) + n(11) end
  if n(12) > 0 then self.addPain = (self.addPain or 0) + n(12) end
  if n(13) > 0 then self.addFlash = (self.addFlash or 0) + n(13) end
  if n(14) > 0 then
    local k = "addHelmet" .. n(14)
    self[k] = (self[k] or 0) + 1
  end
  if n(15) > 0 then
    local k = "addVest" .. n(15)
    self[k] = (self[k] or 0) + 1
  end
  if n(16) > 0 then
    local k = "addBoots" .. n(16)
    self[k] = (self[k] or 0) + 1
  end
  playSound("pickup", 0.9, 0.8)
  log("Looted the enemy crate: " .. tostring(f[17] or "") .. " + ammo")
end

-- the host tells where a vehicle stands and what is left of it (every 2 seconds): a vehicle that nobody drives is put there
function remoteCarSnap(f)
  for i = 1, #f do
    local v = {}
    for x in string.gmatch(f[i], "[^:]+") do v[#v + 1] = x end
    if #v >= 9 then
      local idx = mpCarIndex(v[1])
      local c = nil
      if idx > 0 then c = cars[idx] end
      if c ~= nil and c ~= carObj and (c.mpOwner == nil or c.mpOwner == 0) then
        local x, y, z = tonumber(v[2]), tonumber(v[3]), tonumber(v[4])
        local ry, rx, rz = tonumber(v[5]) or 0, tonumber(v[6]) or 0, tonumber(v[7]) or 0
        local st = math.floor(tonumber(v[9]) or 0)
        local wrecked = st % 2 == 1
        local flipped = math.floor(st / 16) % 2 == 1
        if wrecked then mpWreck(c) end
        if not wrecked then
          c.onFire = math.floor(st / 2) % 2 == 1
          c.smoking = math.floor(st / 4) % 2 == 1
          c.engineOff = math.floor(st / 8) % 2 == 1
          if c.onFire then c.fireT = 999 end      -- the host says when it blows
          c.vhp = tonumber(v[8]) or c.vhp
        end
        if flipped then c.flipped = true end
        if #v >= 11 then
          mpApplyGlass(c, math.floor(tonumber(v[10]) or 0))
          mpApplyTires(c, math.floor(tonumber(v[11]) or 0))
        end
        if x ~= nil and y ~= nil and z ~= nil then
          local dx, dz = c.x - x, c.z - z
          local d = math.sqrt(dx * dx + dz * dz) + math.abs(c.y - y) * 0.5
          local da = math.abs((ry - c.ry + 180) % 360 - 180)
          if d > 1.5 or da > 12 or wrecked or flipped then
            local old = c.mpT
            c.mpOwner = 0      -- it is put where the host says (the vehicle script follows mpT)
            c.mpSnap = true
            c.mpT = { x = x, y = y, z = z, ry = ry, rx = rx, rz = rz, vx = 0, vy = 0, vz = 0, ws = 0, a1 = 0, a2 = 0, a3 = 0, n = ((old and old.n) or 0) + 1 }
          elseif c.mpSnap and c.mpOwner == 0 then
            -- it stands where the host says: free again
            c.mpOwner = nil
            c.mpT = nil
            c.mpSnap = nil
          end
        end
      end
    end
  end
end

-- the shell of the tank of another player: it flies like yours (it ends where the blast of his phone comes)
function remoteShell(f)
  local x, y, z = tonumber(f[1]), tonumber(f[2]), tonumber(f[3])
  if x == nil or y == nil or z == nil then return end
  local vx, vy, vz = tonumber(f[4]) or 0, tonumber(f[5]) or 0, tonumber(f[6]) or 0
  local hx, hz = x - self.x, z - self.z
  playSound("boom", 0.9 * hear(x, z, 130), 1.4, panToMe(x, z))
  muzzleFlash(x, y, z)
  local ok, s = pcall(spawn, "sphere", x, y, z)
  if not ok then return end
  s.sx = 0.28
  s.sy = 0.28
  s.sz = 0.5
  s.r = 1
  s.g = 0.75
  s.b = 0.25
  s.emit = 1
  s.shadow = false
  s.collider = 0
  s.ry = math.deg(math.atan2(vx, vz))
  s.rx = -math.deg(math.asin(math.max(-1, math.min(1, vy / (math.sqrt(vx * vx + vy * vy + vz * vz) + 0.001)))))
  rTracers[#rTracers + 1] = { o = s, vx = vx, vy = vy, vz = vz, life = 4, shell = true }
end

-- a grenade that another player throws: the same flight on your phone (the blast of a hand grenade comes from his phone; smoke, fire and flash start here)
function remoteGrenade(f)
  local x, y, z = tonumber(f[1]), tonumber(f[2]), tonumber(f[3])
  if x == nil or y == nil or z == nil then return end
  local ok, g = pcall(spawn, "sphere", x, y, z)
  if not ok then return end
  local nt = tonumber(f[7]) or 1
  g.sx = 0.24
  g.sy = 0.24
  g.sz = 0.24
  if nt == 2 then
    g.r, g.g, g.b = 0.72, 0.72, 0.75
  elseif nt == 3 then
    g.r, g.g, g.b = 0.9, 0.35, 0.1
  elseif nt == 4 then
    g.r, g.g, g.b = 0.98, 0.96, 0.7
  else
    g.r, g.g, g.b = 0.22, 0.32, 0.14
  end
  g.shadow = false
  g.vx = tonumber(f[4]) or 0
  g.vy = tonumber(f[5]) or 0
  g.vz = tonumber(f[6]) or 0
  g.nk = nt
  g.fuse = tonumber(f[8]) or 3
  g.remote = true
  grenList[#grenList + 1] = g
end

-- his rocket hit something: the rocket you see ends where the blast is
function mpRocketGone(x, y, z)
  local best, bd = nil, 20
  for i = 1, #rTracers do
    local t = rTracers[i]
    if t.rocket or t.shell then
      local dx, dy, dz = t.o.x - x, t.o.y - y, t.o.z - z
      local d = math.sqrt(dx * dx + dy * dy + dz * dz)
      if d < bd then
        best = i
        bd = d
      end
    end
  end
  if best ~= nil then
    destroy(rTracers[best].o)
    table.remove(rTracers, best)
  end
end

function updateRTracers(dt)
  for i = #rTracers, 1, -1 do
    local t = rTracers[i]
    t.life = t.life - dt
    if t.rocket and t.life > 0 then
      t.spd = math.min(95, t.spd + 60 * dt)
      local sp0 = math.sqrt(t.vx * t.vx + t.vy * t.vy + t.vz * t.vz)
      if sp0 > 0.01 then
        local kk = t.spd / sp0
        t.vx = t.vx * kk
        t.vy = t.vy * kk - 0.4 * dt
        t.vz = t.vz * kk
      end
      t.trail = t.trail - dt
      if t.trail <= 0 then
        t.trail = 0.03
        puff(t.o.x, t.o.y, t.o.z, 0.78, 0.78, 0.78, 0.35, 1.8, 1.0, 0.45, 0.2, 0.12)
        local fl = puff(t.o.x, t.o.y, t.o.z, 1, 0.55, 0.12, 0.3, 0.4, 0.12, 0.8, 0, 0.05)
        if fl ~= nil then fl.emit = 1 end
      end
      t.o.ry = math.deg(math.atan2(t.vx, t.vz))
      if t.o.y < groundHeight(t.o.x, t.o.z) - 0.2 then t.life = 0 end
    end
    if t.shell and t.life > 0 then
      t.vy = t.vy - 1.5 * dt
      t.o.ry = math.deg(math.atan2(t.vx, t.vz))
      if t.o.y < groundHeight(t.o.x, t.o.z) - 0.2 then t.life = 0 end
    end
    if t.life <= 0 then
      destroy(t.o)
      table.remove(rTracers, i)
    else
      t.o.x = t.o.x + t.vx * dt
      t.o.y = t.o.y + t.vy * dt
      t.o.z = t.o.z + t.vz * dt
    end
  end
end

-- my bullet passes another player: he takes the damage (the hit goes to his phone; he knows his armor)
function hitRemote(ox, oy, oz, b, ex, ez, seg2, dist)
  for id, r in pairs(remotes) do
    if r.alive and r.ty > -40 and not (teamMode() and teamOfId(id) == myTeam()) then
      local t = ((r.x - ox) * ex + (r.z - oz) * ez) / seg2
      if t < 0 then t = 0 elseif t > 1 then t = 1 end
      local dx, dz = r.x - (ox + ex * t), r.z - (oz + ez * t)
      local dy = r.y - (oy + (b.y - oy) * t)
      if dx * dx + dz * dz < 0.9 and math.abs(dy) < 0.6 * (r.sy or 1.8) + 0.2 then
        local hy = (oy + (b.y - oy) * t) - r.y
        local mul, zn = zoneMul(hy, math.sqrt(dx * dx + dz * dz))
        local dmg = (b.dmg or 25) * mul * rangeMul(dist, b.near, b.far, b.minD)
        net.sendR("H," .. id .. "," .. math.floor(dmg + 0.5) .. "," .. zn)
        r.hp = r.hp - dmg
        camera.hit = (zn == "head" or r.hp <= 0) and 2 or 1
        playSound("hit", 0.7, zn == "head" and 1.4 or 1)
        if zn == "head" then log("Headshot!") end
        return true
      end
    end
  end
  return false
end

-- another player hit me: my armor takes a part of it
function takeNetHit(dmg, zn, fromId)
  if self.dead then return end
  local red = 0
  if zn == "head" then
    red = armorRed("helmet")
    self.wearH = (self.wearH or 0) + dmg * 0.5
  elseif zn == "chest" or zn == "stomach" then
    red = armorRed("vest")
    self.wearV = (self.wearV or 0) + dmg * 0.5
  elseif zn == "leg" then
    red = armorRed("boots")
    self.wearB = (self.wearB or 0) + dmg * 0.5
  end
  self.hp = self.hp - dmg * (1 - red)
  lastHitBy = fromId
  self.lastBotHit = nil
end

MP_WKEYS = { "rifle", "smg", "pistol", "shotgun", "sniper", "rocket", "akm", "sks", "uzi", "lmg", "s686", "scar", "groza", "vector", "awm" }

-- what the others must see on you: the gun in your hands (a number), your helmet and vest level, and whether you aim
function mpLook()
  local w = 0
  if slots ~= nil and cur ~= nil and not unarmed then
    local k = slots[cur]
    for i = 1, #MP_WKEYS do
      if MP_WKEYS[i] == k then w = i end
    end
  end
  local hl, vl = 0, 0
  if arm ~= nil then
    local h = arm.helmet
    if h ~= nil and h.lvl > 0 and h.dur > 0 then hl = h.lvl end
    local v = arm.vest
    if v ~= nil and v.lvl > 0 and v.dur > 0 then vl = v.lvl end
  end
  local aim = 0
  if (aimT or 0) > 0.5 then aim = 1 end
  return w .. "," .. hl .. "," .. vl .. "," .. aim
end

function mpSendState()
  local alive = 1
  if self.dead then alive = 0 end
  net.send("P," .. mpr2(self.x) .. "," .. mpr2(self.y) .. "," .. mpr2(self.z) .. "," .. mpr2(self.ry or 0) .. "," .. stance .. "," ..
    math.floor(self.hp) .. "," .. alive .. "," .. mpr2(self.sy or 1.8) .. "," .. mpLook() .. mpCarState())
end

-- the vehicle you drive: which one (number in the cars list) and where it is; 0 when you drive none
function mpCarState()
  if carObj == nil or self.car == nil or cars == nil then return ",0" end
  for i = 1, #cars do
    if cars[i] == carObj then
      local c = carObj
      local seat = self.seat or 1
      local nm = string.gsub(tostring(c.name), ",", " ")
      if seat ~= 1 then return "," .. nm .. "," .. seat end      -- a passenger: the vehicle is moved by its driver
      return "," .. nm .. "," .. seat .. "," .. mpr2(c.x) .. "," .. mpr2(c.y) .. "," .. mpr2(c.z) .. "," .. mpr2(c.ry or 0) .. "," .. mpr2(c.rx or 0) .. "," .. mpr2(c.rz or 0) .. "," .. mpr2(c.wsteer or 0) .. "," .. mpr2(c.aux1 or 0) .. "," .. mpr2(c.aux2 or 0) .. "," .. mpr2(c.aux3 or 0)
    end
  end
  return ",0"
end

-- the number of a vehicle in the cars list, found by its name (the lists of two phones may be in a different order)
function mpCarIndex(nm)
  if nm == nil or nm == "0" or cars == nil then return 0 end
  for i = 1, #cars do
    if string.gsub(tostring(cars[i].name), ",", " ") == nm then return i end
  end
  return 0
end

function mpFreeCar(i, id)
  local c = nil
  if cars ~= nil then c = cars[i] end
  if c ~= nil and (id == nil or c.mpOwner == id) then
    c.mpOwner = nil
    c.mpT = nil
    c.speed = 0
    remoteCars[i] = nil
  elseif c == nil then
    remoteCars[i] = nil
  end
end

function mpAng(a, b, k)
  local d = (b - a + 180) % 360 - 180
  return a + d * k
end

-- a vehicle that another player drives moves here as it moves there
function updateRemoteCars(dt)
  if cars == nil then return end
  for i, rc in pairs(remoteCars) do
    local c = cars[i]
    if c == nil or (time or 0) - rc.last > 4 then mpFreeCar(i) end
  end
end

function mpZoneMsg()
  local code = 2
  if zone.state == "closes in" then code = 0 elseif zone.state == "SHRINKING" then code = 1 end
  return "Z," .. mpr2(zone.x) .. "," .. mpr2(zone.z) .. "," .. mpr2(zone.radius) .. "," .. mpr2(zone.nextX or zone.x) .. "," .. mpr2(zone.nextZ or zone.z) .. "," ..
    mpr2(zone.nextR or zone.radius) .. "," .. (zone.stage or 1) .. "," .. mpr2(zone.timeLeft or 0) .. "," .. code
end

function mpHandle(m)
  local sid, body = string.match(m, "^(%d+)|(.*)")
  if sid == nil then return end
  local id = tonumber(sid)
  if body == "__joined" then
    log("Player " .. id .. " joined the game")
    mpCarT = 0      -- the new player gets the state of the vehicles at once
    return
  elseif body == "__left" then
    removeRemote(id)
    log("Player " .. id .. " left the game")
    return
  elseif body == "__lost" then
    log("The connection to the host is lost")
    return
  end
  local kind = string.match(body, "^(%a+)") or string.sub(body, 1, 1)
  local f = {}
  for w in string.gmatch(string.sub(body, #kind + 2), "[^,]+") do f[#f + 1] = w end
  if kind == "P" then
    local r = remotes[id]
    if r == nil then
      r = makeAvatar(id)
      remotes[id] = r
      mpSeen = mpSeen + 1
      log("Player " .. id .. " is in the game")
    end
    r.tx = tonumber(f[1]) or r.tx
    r.ty = tonumber(f[2]) or r.ty
    r.tz = tonumber(f[3]) or r.tz
    r.tr = tonumber(f[4]) or r.tr
    r.stance = tonumber(f[5]) or 0
    r.hp = tonumber(f[6]) or 100
    if f[7] == "0" then r.alive = false end
    r.sy = tonumber(f[8]) or 1.8
    r.w = tonumber(f[9]) or 0
    r.hl = tonumber(f[10]) or 0
    r.vl = tonumber(f[11]) or 0
    r.aim = tonumber(f[12]) or 0
    r.last = time or 0
    local vi = mpCarIndex(f[13])
    if f[13] ~= nil and f[13] ~= "0" and vi == 0 and r.vehWarn ~= f[13] then
      r.vehWarn = f[13]
      log("Player " .. id .. " is in a vehicle that this phone does not have: " .. f[13] .. " (both phones need the same scene)")
    end
    if vi > 0 then
      local c = cars[vi]
      local seat = tonumber(f[14]) or 1
      if r.veh ~= nil and r.veh ~= vi then mpFreeCar(r.veh, id) end
      if r.veh ~= vi or r.seat ~= seat then log("Player " .. id .. " sits in " .. c.name .. " (seat " .. seat .. ")") end
      r.veh = vi
      r.seat = seat
      if seat == 1 and not (carObj == c and (self.seat or 1) == 1) then
        c.mpOwner = id
        local now = time or 0
        local rc = remoteCars[vi]
        if rc == nil then
          rc = { x = c.x, y = c.y, z = c.z, ry = c.ry, rx = c.rx or 0, rz = c.rz or 0, vx = 0, vy = 0, vz = 0, n = 0, last = now }
          remoteCars[vi] = rc
        end
        local nx = tonumber(f[15]) or rc.x
        local ny = tonumber(f[16]) or rc.y
        local nz = tonumber(f[17]) or rc.z
        local dtp = now - rc.last
        if dtp > 0.03 and dtp < 0.6 then
          -- how fast it goes: the vehicle keeps moving between two messages
          rc.vx = math.max(-60, math.min(60, (nx - rc.x) / dtp))
          rc.vy = math.max(-60, math.min(60, (ny - rc.y) / dtp))
          rc.vz = math.max(-60, math.min(60, (nz - rc.z) / dtp))
        end
        rc.x = nx
        rc.y = ny
        rc.z = nz
        rc.ry = tonumber(f[18]) or rc.ry
        rc.rx = tonumber(f[19]) or rc.rx
        rc.rz = tonumber(f[20]) or rc.rz
        rc.ws = tonumber(f[21]) or 0
        rc.a1 = tonumber(f[22]) or 0
        rc.a2 = tonumber(f[23]) or 0
        rc.a3 = tonumber(f[24]) or 0
        rc.n = rc.n + 1
        rc.last = now
        c.mpT = rc
      end
    elseif r.veh ~= nil then
      mpFreeCar(r.veh, id)
      r.veh = nil
    end
  elseif kind == "S" then
    mpSafe(remoteShot, id, f)
  elseif kind == "G" then
    mpSafe(remoteGrenade, f)
  elseif kind == "K" then
    mpSafe(remoteShell, f)
  elseif kind == "B" then
    if id == 1 then mpSafe(remoteBots, f) end
  elseif kind == "Q" then
    mpSafe(remoteShot, 0, f)      -- a shot of a soldier of the host
  elseif kind == "BK" then
    if id == 1 then mpCreditKill(tonumber(f[1]) or 0) end
  elseif kind == "CR" then
    if id == 1 then mpSafe(remoteCrate, f) end
  elseif kind == "CG" then
    if id == 1 then mpSafe(remoteCrateGone, f) end
  elseif kind == "CT" then
    if id == 1 then mpSafe(remoteCrateLoot, f) end
  elseif kind == "CL" then
    -- a player on another phone walks up to a crate of a soldier (the soldiers are run here, on the host)
    if net.isHost then mpSafe(function(a) sendCrate(id, tonumber(a[1])) end, f) end
  elseif kind == "CK" then
    if net.isHost then mpSafe(function(a) giveFromCrate(id, tonumber(a[1]), a[2]) end, f) end
  elseif kind == "CS" then
    if id == 1 then mpSafe(showCrate, f) end
  elseif kind == "CY" then
    if id == 1 then mpSafe(gotFromCrate, f) end
  elseif kind == "BH" then
    -- a player on another phone hit one of the soldiers (they are run here, on the host)
    local e = bots[tonumber(f[1]) or 0]
    if net.isHost and e ~= nil and not e.dead then
      e.hp = e.hp - (tonumber(f[2]) or 0)
      e.lastAttacker = nil
      e.hitByPlayer = false
      e.lastRemote = id
    end
  elseif kind == "N" then
    if id == 1 and not net.isHost then mpSafe(remoteCarSnap, f) end
  elseif kind == "VF" then
    mpSafe(remoteVehFx, f)
  elseif kind == "VG" then
    local gc = cars[mpCarIndex(f[1])]
    if net.isHost and gc ~= nil then mpGlassHit(gc) end
  elseif kind == "VT" then
    local tc = cars[mpCarIndex(f[1])]
    if net.isHost and tc ~= nil then mpTireHit(tc, tonumber(f[2])) end
  elseif kind == "VH" then
    -- a player on another phone damaged a vehicle: the host decides what happens to it (it burns, it blows up for everybody)
    local hc = cars[mpCarIndex(f[1])]
    if net.isHost and hc ~= nil and not hc.wrecked then hurtVehicle(hc, tonumber(f[2]) or 0, f[3] == "1") end
  elseif kind == "V" then
    local rv = remotes[id]
    if rv ~= nil then rv.ver = tonumber(f[1]) end
    if tonumber(f[1]) ~= MPVER and not mpVerWarned then
      mpVerWarned = true
      log("Player " .. id .. " has another version of the game scene. Load the sample game again on every phone (same map, same number of soldiers).")
    end
  elseif kind == "O" then
    local dd = doors[tonumber(f[1]) or 0]
    if dd ~= nil then dd.rset = tonumber(f[2]) or 0 end
  elseif kind == "I" then
    mpSafe(remoteDrop, f)
  elseif kind == "J" then
    mpSafe(remoteTaken, f)
  elseif kind == "H" then
    if tonumber(f[1]) == net.id then
      if f[4] == "b" then
        takeNetHit(tonumber(f[2]) or 0, f[3] or "chest", 0)      -- a soldier of the host hit you (nobody gets the kill)
      elseif not (teamMode() and teamOfId(id) == myTeam()) then
        takeNetHit(tonumber(f[2]) or 0, f[3] or "chest", id)
      end
    end
  elseif kind == "D" then
    local r = remotes[id]
    if r ~= nil then r.alive = false end
    local killer = tonumber(f[1]) or 0
    if killer == net.id then
      self.kills = (self.kills or 0) + 1
    elseif killer ~= 0 and remotes[killer] ~= nil then
      remotes[killer].kills = (remotes[killer].kills or 0) + 1
    end
    if killer == net.id then
      feed("You killed player " .. id .. "!")
    elseif killer ~= 0 then
      feed("Player " .. id .. " was killed by player " .. killer)
    else
      log("Player " .. id .. " is dead")
    end
  elseif kind == "X" then
    local x, y, z = tonumber(f[1]), tonumber(f[2]), tonumber(f[3])
    if x ~= nil and y ~= nil and z ~= nil then
      mpSafe(mpRocketGone, x, y, z)
      mpNetBlast = true
      local dB = 0
      if net.isHost then dB = tonumber(f[6]) or 0 end      -- only the host has real soldiers to hurt
      explode(x, y, z, tonumber(f[4]) or 10, dB, tonumber(f[5]) or 100, true)
      mpNetBlast = false
    end
  elseif kind == "Z" and id == 1 and zone ~= nil then
    -- the storm of the host: the storm script of this phone follows it
    zone.netOn = true
    zone.ncx = tonumber(f[1]) or 0
    zone.ncz = tonumber(f[2]) or 0
    zone.ncr = tonumber(f[3]) or 40
    zone.nnx = tonumber(f[4]) or 0
    zone.nnz = tonumber(f[5]) or 0
    zone.nnr = tonumber(f[6]) or 40
    zone.nstage = tonumber(f[7]) or 1
    zone.ntime = tonumber(f[8]) or 0
    zone.nstate = tonumber(f[9]) or 0
  end
end

MP_PARTS = { "head", "helm", "torso", "pack", "armL", "armR", "legL", "legR", "shinL", "shinR", "gun", "g2", "g3", "g4", "g5", "g6", "g7",
  "handL", "handR", "s1", "s2", "s3", "s4", "vest", "bootL", "bootR", "sg1", "sg2", "belt", "pouch", "eyeL", "eyeR", "goggles",
  "sleeveL", "sleeveR", "hair", "body", "legs", "arms", "face", "neck", "shadow" }

-- a computer soldier is an invisible body plus many visible parts: the parts must go too, or they stay in the air
function mpRemoveParts(n, obj)
  if n == nil then return end
  if obj ~= nil and descendants ~= nil then
    local kids = descendants(obj)
    for i = 1, #kids do destroy(kids[i]) end
  end
  for i = 1, #MP_PARTS do
    local o = find(n .. " " .. MP_PARTS[i])
    if o ~= nil then destroy(o) end
  end
end

-- a place where a player fits: not inside a wall, a tree or a rock, and not under a roof (a closed house would trap him)
function mpSpotFree(x, z, g)
  if pointInWall == nil then return true end
  local hs = { 0.3, 1.0, 1.8, 2.6, 3.5, 5, 7 }
  for ox = -1, 1 do
    for oz = -1, 1 do
      local px, pz = x + ox * 0.9, z + oz * 0.9
      for i = 1, #hs do
        if pointInWall(px, g + hs[i], pz) then return false end
        if i <= 3 and treeAt ~= nil and treeAt(px, g + hs[i], pz) then return false end
      end
    end
  end
  return true
end

function startMultiplayer()
  mpOn = true
  remotes = {}
  rTracers = {}
  mpDeadSent = false
  mpSeen = 0
  mpSendT = 0
  mpZoneT = 0
  -- the soldiers: the host phone runs them, the other phones show what the host sends
  -- every player starts at another place on the island (chosen from the shared number and the player number)
  math.randomseed(net.seed * 31 + net.id * 17)
  local zr = (zone ~= nil and zone.radius) or 60
  local zx, zz = (zone ~= nil and zone.x) or 0, (zone ~= nil and zone.z) or 0
  for k = 1, 40 do
    local a = math.random() * 6.2832
    local d = zr * 0.15 + math.random() * zr * 0.6
    local x, z = zx + math.cos(a) * d, zz + math.sin(a) * d
    local g = groundHeight(x, z)
    local w = waterHeight(x, z)
    if g ~= nil and (w == nil or g > w + 0.4) and mpSpotFree(x, z, g) then
      self.x = x
      self.z = z
      self.y = g + 2
      self.vy = 0
      break
    end
  end
  math.randomseed(net.seed + math.floor((time or 0) * 1000) + net.id * 7)
  log("MULTIPLAYER: you are player " .. net.id .. ". Players: " .. net.players .. ". " .. (net.isHost and "You are the host: the soldiers run on your phone." or "The host runs the soldiers.") .. " You start at " .. math.floor(self.x) .. ", " .. math.floor(self.z))
  if not net.isHost and #bots == 0 then log("This phone's scene has no soldiers. Load the sample game again, with the same map and number of soldiers as the host.") end
end

function stopMultiplayer()
  mpOn = false
  for id, r in pairs(remotes) do removeRemote(id) end
  remotes = {}
  remoteCars = {}
  self.mpPos = nil
  for i = 1, #rTracers do destroy(rTracers[i].o) end
  rTracers = {}
  log("You left the multiplayer game")
end

function mpWon()
  if mpSeen == 0 then return false end
  for id, r in pairs(remotes) do
    if r.alive and not (teamMode() and teamOfId(id) == myTeam()) then return false end
  end
  return not self.dead
end

function mpText()
  if not mpOn then return "" end
  if mpSeen == 0 then return "   No other players yet" end
  local n = 0
  if not self.dead then n = 1 end
  for id, r in pairs(remotes) do
    if r.alive then n = n + 1 end
  end
  return "   Players alive " .. n
end

function updateMultiplayer(dt)
  if net == nil then return end
  if net.active and not mpOn then
    startMultiplayer()
  elseif mpOn and not net.active then
    stopMultiplayer()
  end
  if not mpOn then return end
  local msgs = net.recv()
  for i = 1, #msgs do mpHandle(msgs[i]) end
  mpSendT = mpSendT - dt
  if mpSendT <= 0 then
    mpSendT = 0.1
    mpSendState()
  end
  if net.isHost and zone ~= nil then
    mpZoneT = mpZoneT - dt
    if mpZoneT <= 0 then
      mpZoneT = 0.5
      net.send(mpZoneMsg())
    end
  end
  for id, r in pairs(remotes) do
    updateRemote(r, dt)
    if (time or 0) - r.last > 8 then
      removeRemote(id)
      log("Player " .. id .. " lost the connection")
    end
  end
  updateRemoteCars(dt)
  updateRTracers(dt)
  if not net.isHost then updateRemoteCrates(dt) end
  -- the host: kills of soldiers by players of other phones are told to all
  if net.isHost and self.kq ~= nil and self.kq ~= "" then
    for idS in string.gmatch(self.kq, "(%d+);") do
      local kid = tonumber(idS)
      mpCreditKill(kid)
      net.sendR("BK," .. kid)
    end
    self.kq = ""
  end
  -- the host: the other players are targets for the soldiers (small tables with a place; the soldier script reads them in player.mpProxy)
  if net.isHost then
    local px = self.mpProxy
    if px == nil then
      px = {}
      self.mpProxy = px
    end
    for id, r in pairs(remotes) do
      local e = px[id]
      if e == nil then
        e = { id = id, diveDepth = 0, swim = false, team = teamOfId(id) }
        px[id] = e
      end
      e.x = r.x
      e.y = r.y
      e.z = r.z
      e.dead = not r.alive
      if r.alive then e.hp = 100 else e.hp = 0 end
    end
    for id, e in pairs(px) do
      if remotes[id] == nil then px[id] = nil end
    end
  end
  -- the host tells the other phones where the soldiers are and what they do (in groups of 8, ten times a second)
  if net.isHost then
    mpBotT = (mpBotT or 0) - dt
    if mpBotT <= 0 then
      mpBotT = 0.1
      mpBotN = (mpBotN or 0) + 1
      local out = "B," .. mpBotN
      local cnt = 0
      for k = 1, NBOTS do
        local e = bots[k]
        if e ~= nil then
          local st = 0
          if not e.dead and e.hp > 0 then st = st + 1 end
          if e.swim then st = st + 2 end
          if (e.mvAim or 0) == 1 then st = st + 4 end
          if e.gone then st = st + 8 end
          out = out .. "," .. k .. ":" .. mpr2(e.x) .. ":" .. mpr2(e.y) .. ":" .. mpr2(e.z) .. ":" .. mpr2(e.ry or 0) .. ":" .. st .. ":" .. mpr2(e.mvSpd or 0) .. ":" .. (e.mvW or 1)
          cnt = cnt + 1
          if cnt >= 8 then
            net.send(out)
            out = "B," .. mpBotN
            cnt = 0
          end
        end
      end
      if cnt > 0 then net.send(out) end
    end
  end
  -- the host tells where all the vehicles stand and what is left of them (a player who joins again gets the same vehicles)
  if net.isHost and cars ~= nil then
    mpCarT = (mpCarT or 0) - dt
    if mpCarT <= 0 then
      mpCarT = 2
      local out = "N"
      local cnt = 0
      for i = 1, #cars do
        local c = cars[i]
        if c ~= nil and c.mpOwner == nil and c ~= carObj then
          local st = 0
          if c.wrecked then st = st + 1 end
          if c.onFire then st = st + 2 end
          if c.smoking then st = st + 4 end
          if c.engineOff then st = st + 8 end
          if c.flipped then st = st + 16 end
          local nm = string.gsub(tostring(c.name), ",", " ")
          out = out .. "," .. nm .. ":" .. mpr2(c.x) .. ":" .. mpr2(c.y) .. ":" .. mpr2(c.z) .. ":" .. mpr2(c.ry or 0) .. ":" .. mpr2(c.rx or 0) .. ":" .. mpr2(c.rz or 0) .. ":" .. math.floor(c.vhp or 0) .. ":" .. st .. ":" .. (c.glassGone and 2 or (c.glassHits or 0)) .. ":" ..
            ((c.flat1 and 1 or 0) + (c.flat2 and 2 or 0) + (c.flat3 and 4 or 0) + (c.flat4 and 8 or 0))
          cnt = cnt + 1
          if cnt >= 6 then
            net.send(out)
            out = "N"
            cnt = 0
          end
        end
      end
      if cnt > 0 then net.send(out) end
    end
  end
  -- the version of this scene is told every few seconds; a phone that does not tell it has an old scene
  mpVerT = (mpVerT or 0) - dt
  if mpVerT <= 0 then
    mpVerT = 3
    net.send("V," .. MPVER)
  end
  mpAge = (mpAge or 0) + dt
  if mpAge > 9 then
    for id, r in pairs(remotes) do
      if r.ver == nil and not r.verWarned then
        r.verWarned = true
        log("Player " .. id .. " has an old game scene (no version): load the sample game again on that phone, with the same map and number of soldiers.")
      end
    end
  end
  -- where the other players are (the doors open for them too)
  mpPosT = (mpPosT or 0) - dt
  if mpPosT <= 0 then
    mpPosT = 0.2
    local l = {}
    for id, r in pairs(remotes) do
      l[#l + 1] = { x = r.x, y = r.y, z = r.z, dead = not r.alive }
    end
    self.mpPos = l
  end
end

-- the storm for the info line: phase, what it does, how long, and how far the safe zone is
function zoneText()
  local t = "Zone " .. (zone.stage or 1) .. " " .. (zone.state or "") .. " " .. math.ceil(zone.timeLeft or 0) .. "s"
  if zone.nextX ~= nil then
    local dx, dz = zone.nextX - self.x, zone.nextZ - self.z
    local d = math.sqrt(dx * dx + dz * dz) - (zone.nextR or 0)
    if d > 0 then
      local names = { "N", "NE", "E", "SE", "S", "SW", "W", "NW" }
      local idx = math.floor((math.deg(math.atan2(dx, -dz)) + 22.5) / 45) % 8 + 1
      t = t .. "  safe zone " .. math.floor(d) .. " m " .. names[idx]
    else
      t = t .. "  inside the safe zone"
    end
  end
  return t
end

-- ===== armor, painkillers and flash grenades =====
-- how much of a hit the piece takes off (0 when you wear none or it is broken)
function armorRed(kind)
  local a = arm[kind]
  if a.lvl <= 0 or a.dur <= 0 then return 0 end
  return ARMORDEF[kind].red[a.lvl]
end

-- the enemies read these three numbers from the player when their bullets hit
function publishArmor()
  self.redHead = armorRed("helmet")
  self.redBody = armorRed("vest")
  self.redLeg = armorRed("boots")
end

function armorText()
  local t = ""
  for i = 1, 3 do
    local a = arm[ARMKINDS[i]]
    local lv = a.lvl
    if lv > 0 and a.dur <= 0 then lv = 0 end
    t = t .. ARMLETTER[i] .. lv .. " "
  end
  return t
end

-- a piece of armor lying on the ground (it keeps its durability)
function placeArmor(kind, lvl, dur)
  local sz = ARMDROP[kind]
  local c = ARMCOL[lvl]
  if not placeDrop("armor", kind, lvl, sz[1], sz[2], sz[3], c[1], c[2], c[3], dur) then return false end
  drops[#drops].dur = dur
  return true
end

-- puts a piece on; false when you already wear one that is as good or better. The old one falls to the ground.
function equipArmor(kind, lvl, dur)
  local a = arm[kind]
  local def = ARMORDEF[kind]
  dur = dur or def.dur[lvl]
  if a.lvl > 0 and a.dur > 0 and (a.lvl > lvl or (a.lvl == lvl and a.dur >= dur)) then
    log("You already wear a better " .. kind)
    return false
  end
  if a.lvl > 0 and a.dur > 0 then placeArmor(kind, a.lvl, a.dur) end
  a.lvl = lvl
  a.dur = dur
  publishArmor()
  playSound("pickup", 0.8, 0.8)
  log(def.names[lvl] .. " on  (" .. math.floor(dur) .. " durability, " .. math.floor(def.red[lvl] * 100) .. "% less damage)")
  return true
end

function dropArmor(i)
  if self.car ~= nil then log("Get out of the vehicle first") return end
  local kind = ARMKINDS[i]
  if kind == nil then return end
  local a = arm[kind]
  if a.lvl <= 0 or a.dur <= 0 then log("You wear no " .. kind) return end
  local lvl = a.lvl
  if not placeArmor(kind, lvl, a.dur) then return end
  a.lvl = 0
  a.dur = 0
  publishArmor()
  playSound("pickup", 0.6, 0.7)
  log("Took off the " .. ARMORDEF[kind].names[lvl] .. ". Walk over it to put it on again")
end

-- the enemies write the damage that hit a piece into wearH / wearV / wearB: it wears out, and breaks at 0
function processWear()
  local w = { helmet = self.wearH or 0, vest = self.wearV or 0, boots = self.wearB or 0 }
  if w.helmet <= 0 and w.vest <= 0 and w.boots <= 0 then return end
  self.wearH = 0
  self.wearV = 0
  self.wearB = 0
  local changed = false
  for kind, v in pairs(w) do
    if v > 0 then
      local a = arm[kind]
      if a.lvl > 0 and a.dur > 0 then
        a.dur = a.dur - v
        changed = true
        if a.dur <= 0 then
          a.dur = 0
          log("Your " .. ARMORDEF[kind].names[a.lvl] .. " is broken!")
          playSound("hit", 0.8, 0.5)
        end
      end
    end
  end
  if changed then publishArmor() end
end

function dropPain()
  if self.car ~= nil then log("Get out of the vehicle first") return end
  if painkillers <= 0 then log("You have no painkiller to drop") return end
  if not placeDrop("pain", nil, 1, 0.2, 0.28, 0.2, 0.25, 0.6, 0.95) then return end
  painkillers = painkillers - 1
  playSound("pickup", 0.6, 0.7)
  log("Dropped a painkiller. Walk over it to take it again")
end

function dropFlash()
  if self.car ~= nil then log("Get out of the vehicle first") return end
  if flashes <= 0 then log("You have no flash grenade to drop") return end
  if not placeDrop("flash", nil, 1, 0.22, 0.22, 0.22, 0.98, 0.96, 0.7) then return end
  flashes = flashes - 1
  playSound("pickup", 0.6, 0.7)
  log("Dropped a flash grenade. Walk over it to take it again")
end

-- a painkiller (like PUBG): 3 seconds to take it, then +60 boost; the boost fills up your health slowly while it runs down
function usePainkiller()
  if painT > 0 then log("You are already taking a painkiller") return end
  if painkillers <= 0 then log("No painkiller in the bag") return end
  if boost >= 100 then log("Your boost is full") return end
  if useT > 0 then log("You are busy with something else") return end
  painT = 6
  log("Taking a painkiller... (6 seconds)")
end

function updateBoost(dt)
  if self.dead then
    painT = 0
    return
  end
  if painT > 0 then
    painT = painT - dt
    if painT <= 0 then
      painT = 0
      painkillers = painkillers - 1
      boost = math.min(100, boost + 60)
      playSound("pickup", 0.8, 0.6)
      log("Painkiller: boost " .. math.floor(boost) .. ". Your health comes back slowly")
    end
  end
  if boost > 0 then
    boost = math.max(0, boost - 3 * dt)
    if self.hp < 100 then self.hp = math.min(100, self.hp + 1.5 * dt) end
  end
end

-- the HEAL button: a medkit when your health is low, otherwise a painkiller
-- fire modes like PUBG: tap the word over the gun boxes (the first one in the list is what a gun starts with)
MODES = { rifle = { "Auto", "Single", "Burst" }, smg = { "Auto", "Burst", "Single" }, akm = { "Auto", "Single" },
  uzi = { "Auto", "Single" }, lmg = { "Auto", "Single" } }
modeOf = {}
burstLeft = 0

function gunMode()
  local k = slots[cur]
  local list = MODES[k] or { "Single" }
  return list[modeOf[k] or 1]
end

function cycleMode()
  local k = slots[cur]
  if unarmed or k == nil then return end
  local list = MODES[k] or { "Single" }
  modeOf[k] = (modeOf[k] or 1) % #list + 1
  burstLeft = 0
  log(WEAPONS[k].name .. ": " .. list[modeOf[k]])
  playSound("pin", 0.3, 1.8)
end

function wantShot()
  local m = gunMode()
  if m == "Burst" then
    if input.buttonsPressed["Fire"] then burstLeft = 3 end
    return burstLeft > 0
  end
  burstLeft = 0
  return input.buttonsPressed["Fire"] or (m == "Auto" and input.buttons["Fire"])
end

-- the arrow over the Heal circle: medkit or painkiller
healType = 1
pickKind = ""
pickUntil = 0
feedText = ""
feedUntil = 0

function feed(text)
  feedText = text
  feedUntil = time + 5
  log(text)
end

function cycleHeal()
  pickKind = "H"
  pickUntil = time + 3
  healType = healType % 5 + 1
  local names, counts = healItems()
  log("Heal: " .. names[healType] .. " (" .. counts[healType] .. " left)")
  playSound("pin", 0.3, 1.5)
end

-- medicine takes time, like PUBG: a shot or a jump stops it, and nothing is used up then
useT = 0
useMax = 1
useName = ""
useDone = nil

function startUse(seconds, name, done)
  if useT > 0 or painT > 0 then log("You are already using something") return end
  useT, useMax, useName, useDone = seconds, seconds, name, done
end

function updateUse(dt)
  if useT <= 0 then return end
  if self.dead or input.buttonsPressed["Fire"] or input.buttonsPressed["Jump"] then
    useT = 0
    log(useName .. " stopped")
    return
  end
  useT = useT - dt
  if useT <= 0 then useDone() end
end

hasAdr, hasBino, hasPan, packLvl, binoOn = false, false, false, 0, false

function useAdrenaline()
  if not hasAdr then log("No adrenaline in the bag") return end
  startUse(6, "Adrenaline", function()
    hasAdr = false
    boost = 100
    self.hp = math.min(100, self.hp + 30)
    playSound("pickup", 0.8, 1.5)
  end)
end

-- a bigger backpack carries more of everything
function wearPack(level)
  local more = level - packLvl
  if more <= 0 then return end
  packLvl = level
  MAXMED, MAXGREN, MAXPAIN = MAXMED + more, MAXGREN + more, MAXPAIN + more
  MAXBAND, MAXAID, MAXDRINK = MAXBAND + 5 * more, MAXAID + more, MAXDRINK + more
  for k, v in pairs(AMMOCAP) do AMMOCAP[k] = math.floor(v * (1 + 0.25 * more)) end
  log("Backpack level " .. level)
end

function updateExtras()
  for level = 1, 3 do
    if self["addPack" .. level] ~= nil then wearPack(level); self["addPack" .. level] = nil end
  end
  if self.addAdr ~= nil then hasAdr = true; self.addAdr = nil end
  if self.addPan ~= nil then hasPan = true; self.addPan = nil end
  if self.addBino ~= nil then hasBino = true; self.addBino = nil end
  local b = find("Bino")
  if b ~= nil then b.opacity = hasBino and 1 or 0 end
  if hasBino and input.buttonsPressed["Bino"] then
    binoOn = not binoOn
    if not binoOn then camera.fov = 50 end
  end
  if self.dead or input.buttonsPressed["Fire"] or input.buttonsPressed["Aim"] then
    if binoOn then camera.fov = 50 end
    binoOn = false
  end
  if binoOn then camera.fov = 10 end
end

function healItems()
  return { "Med", "FirstAid", "Bandage", "Pain", "Energy" }, { medkits, aids or 0, bandages or 0, painkillers, drinks or 0 }
end

function useBandage()
  if (bandages or 0) <= 0 then log("No bandage in the bag") return end
  if self.hp >= 75 then log("A bandage only heals up to 75") return end
  startUse(4, "Bandage", function()
    bandages = bandages - 1
    self.hp = math.max(self.hp, math.min(75, self.hp + 15))
    playSound("pickup", 0.8)
  end)
end

function useAid()
  if (aids or 0) <= 0 then log("No first aid kit in the bag") return end
  if self.hp >= 75 then log("First aid only heals up to 75") return end
  startUse(6, "First aid", function()
    aids = aids - 1
    self.hp = math.max(self.hp, 75)
    playSound("pickup", 0.8)
  end)
end

function useDrink()
  if (drinks or 0) <= 0 then log("No energy drink in the bag") return end
  if boost >= 100 then log("Your boost is full") return end
  startUse(4, "Energy drink", function()
    drinks = drinks - 1
    boost = math.min(100, boost + 40)
    playSound("pickup", 0.8, 1.3)
  end)
end

function healButton()
  if painT > 0 then
    log("You are taking a painkiller...")
  elseif healType == 2 then
    useAid()
  elseif healType == 3 then
    useBandage()
  elseif healType == 4 then
    usePainkiller()
  elseif healType == 5 then
    useDrink()
  else
    useMedkit()
  end
end

-- a flash grenade: a white flash and a bang. Whoever looks towards it and is close is blinded (you: the screen goes white and then slowly clears;
-- the enemies: they cannot see and stop shooting).
function flashBurst(x, y, z)
  playSound("boom", 0.9, 2.2)
  local f = puff(x, y + 0.2, z, 1, 1, 0.95, 1.5, 9, 0.35, 1, 0, 0.1)
  if f ~= nil then f.emit = 1 end
  puff(x, y + 0.2, z, 1, 1, 0.9, 1, 5, 0.6, 0.6, 0.2, 0.2)
  for k = 1, NBOTS do
    local e = bots[k]
    if e ~= nil and not e.dead and e.hp > 0 then
      local dx, dy, dz = e.x - x, (e.y + 0.8) - y, e.z - z
      local d = math.sqrt(dx * dx + dy * dy + dz * dz)
      if d < 35 and lineClear(x, y, z, e.x, e.y + 0.8, e.z) then
        -- is he looking towards the flash? he looks along (-sin ry, -cos ry)
        local ry = math.rad(e.ry)
        local fx0, fz0 = -math.sin(ry), -math.cos(ry)
        local dot = (-dx * fx0 - dz * fz0) / (math.sqrt(dx * dx + dz * dz) + 0.001)
        local look = 0.3 + 0.7 * math.max(0, dot)
        e.blindT = math.max(e.blindT or 0, 1 + 5 * (1 - d / 35) * look)
      end
    end
  end
  if self.dead then return end
  local cx, cy, cz = camera.x, camera.y, camera.z
  local ddx, ddy, ddz = x - cx, y - cy, z - cz
  local d = math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz)
  if d < 40 and (d < 2 or lineClear(x, y, z, cx, cy, cz)) then
    local look = 1
    if d > 0.5 and camera.fx ~= nil then
      local fl = math.sqrt(camera.fx * camera.fx + camera.fy * camera.fy + camera.fz * camera.fz) + 0.001
      local dot = (ddx * camera.fx + ddy * camera.fy + ddz * camera.fz) / (d * fl)
      look = 0.25 + 0.75 * math.max(0, dot)
    end
    local dur = 1 + 6 * (1 - d / 40) * look
    if d < 2 then dur = 7 end
    if dur > flashT then
      flashT = dur
      flashDur = dur
      flashAmt = 0.55 + 0.45 * look
    end
    log("FLASH! You cannot see")
  end
end

-- the white screen: a big white plate right in front of the camera; it is solid at first and then fades out
function updateFlash(dt)
  if flashT <= 0 then
    if flashQuad ~= nil then flashQuad.y = -80 end
    return
  end
  flashT = flashT - dt
  if flashQuad == nil then
    local ok, q = pcall(spawn, "cube", 0, -80, 0)
    if not ok then return end
    q.sx = 7
    q.sy = 7
    q.sz = 0.01
    q.r = 1
    q.g = 1
    q.b = 1
    q.emit = 1
    q.shadow = false
    q.collider = 0
    flashQuad = q
  end
  local fl = 1
  if camera.fx ~= nil then fl = math.sqrt(camera.fx * camera.fx + camera.fy * camera.fy + camera.fz * camera.fz) + 0.001 end
  local fx0, fy0, fz0 = (camera.fx or 0) / fl, (camera.fy or 0) / fl, (camera.fz or 1) / fl
  flashQuad.x = camera.x + fx0 * 0.45
  flashQuad.y = camera.y + fy0 * 0.45
  flashQuad.z = camera.z + fz0 * 0.45
  flashQuad.ry = math.deg(math.atan2(fx0, fz0))
  flashQuad.rx = -math.deg(math.asin(math.max(-1, math.min(1, fy0))))
  flashQuad.opacity = flashAmt * math.min(1, flashT / flashDur * 2.2)
end

-- the backpack screen (drawn by the app like the PUBG bag): the lines are sent in camera.bagText
function bagLines()
  storeAmmo()
  local t = {}
  local used = 0
  for i = 1, MAXWEAPONS do
    local k = slots[i]
    if k ~= nil then
      local a = 0
      if i == cur then a = 1 end
      -- also: the gun's key, the attachments on it, and the ones that fit it
      local on, fit = "", ""
      for n = 1, 8 do
        if attOn(k, n) then on = on .. n end
        if attOk(k, n) then fit = fit .. n end
      end
      t[#t + 1] = "W|" .. WEAPONS[k].name .. "|" .. (mags[k] or 0) .. "|" .. WEAPONS[k].mag .. "|" .. AMMONAMES[WEAPONS[k].ammo] .. "|" .. a .. "|" .. k .. "|" .. on .. "|" .. fit .. "|" .. (SHAPES[k] or "")
      used = used + 8
    else
      t[#t + 1] = "E"
    end
  end
  local order = { "r556", "r9", "g12", "r762" }
  local cols = { r556 = "F2CC26", r9 = "F28019", g12 = "D93333", r762 = "4073F2" }
  for n = 1, 4 do
    local key = order[n]
    local c = ammoBag[key] or 0
    t[#t + 1] = "A|" .. AMMONAMES[key] .. "|" .. c .. "|" .. AMMOCAP[key] .. "|" .. cols[key]
    used = used + math.floor(c * 0.25)
  end
  t[#t + 1] = "G|" .. grenades .. "|" .. MAXGREN
  for _, x in ipairs({ { "First Aid", aids or 0, "aid" }, { "Bandage", bandages or 0, "band" }, { "Energy Drink", drinks or 0, "drink" } }) do
    t[#t + 1] = "X|" .. x[1] .. "|" .. x[2] .. "|" .. x[3]
  end
  t[#t + 1] = "M|" .. medkits .. "|" .. MAXMED
  t[#t + 1] = "F|" .. flashes .. "|" .. MAXGREN
  local pu = 0
  if painT > 0 then pu = 1 end
  t[#t + 1] = "P|" .. painkillers .. "|" .. MAXPAIN .. "|" .. math.floor(boost) .. "|" .. pu
  for i = 1, 3 do
    local kind = ARMKINDS[i]
    local a = arm[kind]
    local mx = 0
    if a.lvl > 0 then mx = ARMORDEF[kind].dur[a.lvl] end
    t[#t + 1] = "R|" .. kind .. "|" .. a.lvl .. "|" .. math.floor(a.dur) .. "|" .. mx
  end
  local curKey = nil
  if slots ~= nil and not unarmed then curKey = slots[cur] end
  for k = 1, 8 do
    local on, fits = 0, 0
    if curKey ~= nil then
      if attOn(curKey, k) then on = 1 end
      if attOk(curKey, k) then fits = 1 end
    end
    t[#t + 1] = "T|" .. ATTSHORT[k] .. "|" .. on .. "|" .. stashTotal(k) .. "|" .. fits .. "|" .. ATTHEX[k]
  end
  used = used + grenades * 4 + medkits * 6 + flashes * 4 + painkillers * 3
  if hasAdr then t[#t + 1] = "X|Adrenaline|1|adr" end
  if hasBino then t[#t + 1] = "X|Binoculars|1|" end
  if hasPan then t[#t + 1] = "X|Frying pan|1|" end
  t[#t + 1] = "C|" .. used .. "|" .. (200 + 50 * (packLvl or 0))
  return table.concat(t, "\n")
end

-- ===== the crate window, like PUBG: stand near a crate and tap what you want =====
crateShown = false
crateClosed = nil
netBox = nil
netSeen = 0
curBox = nil
nearDrops = {}
groundBox = { name = "ground" }

function dropLabel(d)
  if d.kind == "weapon" and WEAPONS[d.key] ~= nil then return WEAPONS[d.key].name end
  if d.kind == "ammo" then return AMMONAMES[d.key] or "Ammo" end
  if d.kind == "armor" then return tostring(d.key) .. "  lv " .. tostring(d.amt) end
  if d.kind == "att" then return ATTSHORT[tonumber(d.key) or 0] or "Attachment" end
  local names = { med = "Medkit", gren = "Frag Grenade", pain = "Painkiller", flash = "Flash Grenade" }
  return names[d.kind] or d.kind
end

function takeDrop(uid)
  for i = #drops, 1, -1 do
    local d = drops[i]
    if tostring(d.uid) == uid and pickDrop(d) then
      if mpOn and d.uid ~= nil then
        takenIds[d.uid] = true
        net.sendR("J," .. d.uid)
      end
      destroy(d.o)
      for k = #drops, 1, -1 do
        if drops[k] == d then table.remove(drops, k) end      -- a dropped gun may have moved the list
      end
      for k = #nearDrops, 1, -1 do
        if nearDrops[k] == d then table.remove(nearDrops, k) end
      end
      return
    end
  end
end

LOOTNAMES = { { "a556", "5.56mm", "R556" }, { "a9", "9mm", "R9" }, { "g12", "12 Gauge", "G12" }, { "a762", "7.62mm", "R762" },
  { "aRkt", "Rocket", "Rkt" }, { "gren", "Frag Grenade", "Gren" }, { "med", "Medkit", "Med" }, { "pain", "Painkiller", "Pain" },
  { "flash", "Flash Grenade", "Flash" } }
LOOTGEAR = { { "att", "Attachment", "Att" }, { "helmet", "Helmet", "Helmet" }, { "vest", "Vest", "Vest" }, { "boots", "Boots", "Boots" } }

-- room for it? (kind as on the ground: weapon, ammo, gren, med, pain, flash, helmet, vest, boots, att)
function hasRoom(kind, key, lvl)
  if kind == "weapon" then
    for i = 1, #slots do
      if slots[i] == key then return false end      -- you carry this gun already: grey
    end
    return #slots < MAXWEAPONS
  end
  if kind == "ammo" then return (ammoBag[key] or 0) < AMMOCAP[key] end
  if kind == "gren" then return grenades < MAXGREN end
  if kind == "flash" then return flashes < MAXGREN end
  if kind == "med" then return medkits < MAXMED end
  if kind == "pain" then return painkillers < MAXPAIN end
  if kind == "band" then return (bandages or 0) < MAXBAND end
  if kind == "aid" then return (aids or 0) < MAXAID end
  if kind == "drink" then return (drinks or 0) < MAXDRINK end
  if kind == "helmet" or kind == "vest" or kind == "boots" then
    local a = arm[kind]
    return lvl > a.lvl or a.dur <= 0      -- yellow only for a better one; lower or the same level is grey
  end
  return true
end

-- the same question for a thing in a crate (a556, a9, ... are ammo)
function crateRoom(box, key)
  local ammo = { a556 = "r556", a9 = "r9", g12 = "g12", a762 = "r762", aRkt = "rkt" }
  if key == "weapon" then return hasRoom("weapon", box.weapon) end
  if ammo[key] ~= nil then return hasRoom("ammo", ammo[key]) end
  return hasRoom(key, nil, box[key] or 0)
end

function yn(v)
  if v then return "1" end
  return "0"
end

-- a thing that lies on the map: what kind it is, from the field it gives
function mapKind(it)
  local f = it.field
  if f == "addWeapon" then
    return "weapon", it.n, nil, WEAPONS[it.n] ~= nil and WEAPONS[it.n].name or it.n, 1
  end
  local ammo = { addR556 = "r556", addR9 = "r9", addG12 = "g12", addR762 = "r762", addRkt = "rkt" }
  if ammo[f] ~= nil then return "ammo", ammo[f], nil, AMMONAMES[ammo[f]], it.n end
  local simple = { addMed = { "med", "Medkit" }, addGren = { "gren", "Frag Grenade" }, addPain = { "pain", "Painkiller" },
    addFlash = { "flash", "Flash Grenade" },
    addBand = { "band", "Bandage" }, addAdr = { "adr", "Adrenaline" }, addBino = { "bino", "Binoculars" },
    addPan = { "pan", "Frying pan" }, addPack1 = { "pack", "Backpack L1" }, addPack2 = { "pack", "Backpack L2" }, addPack3 = { "pack", "Backpack L3" }, addAid = { "aid", "First Aid" }, addDrink = { "drink", "Energy Drink" }, addSmoke = { "smoke", "Smoke Grenade" }, addFire = { "fire", "Fire Bottle" } }
  if simple[f] ~= nil then return simple[f][1], nil, nil, simple[f][2], it.n end
  for _, k in ipairs({ "Helmet", "Vest", "Boots" }) do
    local lvl = tonumber(string.match(f, "^add" .. k .. "(%d)$") or "")
    if lvl ~= nil then return string.lower(k), nil, lvl, k .. "  lv " .. lvl, 1 end
  end
  local att = tonumber(string.match(f, "^addAtt(%d)$") or "")
  return "att", nil, nil, ATTSHORT[att or 0] or "Attachment", 1
end

function crateLines(box)
  local t = { "K|" .. tostring(box.name or "Enemy") }
  if box == groundBox then t[1] = "K|*On the ground" end
  if box.weapon ~= nil then
    local w = WEAPONS[box.weapon]
    t[#t + 1] = "I|weapon|" .. tostring(w ~= nil and w.name or box.weapon) .. "|1|" .. yn(crateRoom(box, "weapon"))
  end
  for _, d in ipairs(LOOTNAMES) do
    if (box[d[1]] or 0) > 0 then t[#t + 1] = "I|" .. d[1] .. "|" .. d[2] .. "|" .. box[d[1]] .. "|" .. yn(crateRoom(box, d[1])) end
  end
  for _, d in ipairs(LOOTGEAR) do
    if (box[d[1]] or 0) > 0 then t[#t + 1] = "I|" .. d[1] .. "|" .. d[2] .. "  lv " .. box[d[1]] .. "|1|" .. yn(crateRoom(box, d[1])) end
  end
  for _, d in ipairs(nearDrops) do
    if #t <= 14 then
      local n = d.amt or 1
      if d.kind == "weapon" or d.kind == "armor" or d.kind == "att" then n = 1 end
      t[#t + 1] = "I|#" .. tostring(d.uid) .. "|" .. dropLabel(d) .. "|" .. n
      local room
      if d.kind == "armor" then room = hasRoom(d.key, nil, d.amt) else room = hasRoom(d.kind, d.key) end
      t[#t] = t[#t] .. "|" .. yn(room)
    end
  end
  for name, it in pairs(self.mapItems or {}) do
    if time - it.seen < 0.3 and #t <= 14 then
      local kind, key, lvl, label, n = mapKind(it)
      t[#t + 1] = "I|@" .. name .. "|" .. label .. "|" .. n .. "|" .. yn(hasRoom(kind, key, lvl))
    end
  end
  return table.concat(t, "\n")
end

-- a tap on a grey helmet or vest of your own level still changes a damaged one for the new one
function canRepair(box, key)
  if key ~= "helmet" and key ~= "vest" and key ~= "boots" then return false end
  local a = arm[key]
  return (box[key] or 0) == a.lvl and a.lvl > 0 and a.dur < ARMORDEF[key].dur[a.lvl]
end

-- you bend down for a moment when you take something, like PUBG
duckT = 0

function duck()
  if self.car == nil and stance == 0 then
    stance = 1
    duckT = 0.5
  elseif duckT > 0 then
    duckT = 0.5
  end
end

-- nobody walks through a tree trunk
function stopAtTrees()
  for _, t in ipairs(TREES or {}) do
    local dx, dz = self.x - t[1], self.z - t[2]
    local r = t[4] + 0.35
    if dx > -r and dx < r and dz > -r and dz < r and self.y - self.sy / 2 < t[3] + t[5] then
      local d2 = dx * dx + dz * dz
      if d2 < r * r then
        local d = math.sqrt(d2)
        if d < 0.01 then dx, dz, d = 1, 0, 1 end
        self.x, self.z = t[1] + dx / d * r, t[2] + dz / d * r
      end
    end
  end
end

function updateDuck(dt)
  if duckT <= 0 then return end
  duckT = duckT - dt
  if duckT <= 0 and stance == 1 then stance = 0 end
end

function takeLoot(box, key)
  duck()
  if string.sub(key, 1, 1) == "@" then
    local it = (self.mapItems or {})[string.sub(key, 2)]
    if it == nil then return end
    local kind, k, lvl = mapKind(it)
    if kind ~= "weapon" and not hasRoom(kind, k, lvl) then
      log("No room for that")
      return
    end
    it.take()
    self.mapItems[string.sub(key, 2)] = nil
    playSound("pickup", 0.8)
    return
  end
  if string.sub(key, 1, 1) == "#" then
    takeDrop(string.sub(key, 2))
    return
  end
  if box.far then      -- a crate the host keeps: ask for this one thing
    if key == "weapon" or crateRoom(box, key) or canRepair(box, key) then
      net.sendR("CK," .. box.cid .. "," .. key)
    else
      log("No room for that")
    end
    return
  end
  -- full: it stays in the crate (a gun is switched instead)
  if key ~= "weapon" and not crateRoom(box, key) and not canRepair(box, key) then
    log("No room for that")
    return
  end
  if key == "weapon" then
    self.addWeapon = box.weapon
    box.weapon = nil
  end
  for _, d in ipairs(LOOTNAMES) do
    if d[1] == key and (box[key] or 0) > 0 then
      local f = "add" .. d[3]
      self[f] = (self[f] or 0) + box[key]
      box[key] = 0
    end
  end
  for _, d in ipairs(LOOTGEAR) do
    if d[1] == key and (box[key] or 0) > 0 then
      local f = "add" .. d[3] .. box[key]
      self[f] = (self[f] or 0) + 1
      box[key] = 0
    end
  end
  playSound("pickup", 0.9, 0.8)
end

autoNext = 0

-- Settings > AUTO PICKUP: take the yellow things one by one
function autoTake()
  if not input.autoPickup or self.dead or curBox == nil or time < autoNext then return end
  for line in string.gmatch(crateLines(curBox), "[^\n]+") do
    local key, ok = string.match(line, "^I|([^|]*)|.*|(%d)$")
    if ok == "1" then
      takeLoot(curBox, key)
      autoNext = time + 0.5
      return
    end
  end
end

-- the crates left behind: one with nothing in it goes away, a near one is opened
function keptNear()
  local list = self.keptCrates or {}
  local found = nil
  for i = #list, 1, -1 do
    local c = list[i]
    local left = c.loot.weapon ~= nil
    for _, k in ipairs({ "a556", "a9", "g12", "a762", "aRkt", "att", "gren", "med", "pain", "flash", "helmet", "vest", "boots" }) do
      if (c.loot[k] or 0) > 0 then left = true end
    end
    if not left then
      destroy(c.obj)
      if c.cid ~= nil then net.sendR("CG," .. c.cid) end
      table.remove(list, i)
    else
      local dx, dz = self.x - c.x, self.z - c.z
      if dx * dx + dz * dz < 5 and math.abs(self.y - c.y) < 3.5 then found = c.loot end
    end
  end
  return found
end

crateTell = 0
worldTell = 0
takenIds = {}

-- for players who join late: the host repeats what lies on the ground and which doors were opened or shut
function tellWorld()
  if time < worldTell or net == nil or not net.active or not net.isHost then return end
  worldTell = time + 3
  for _, d in ipairs(drops) do
    if d.msg ~= nil then net.sendR(d.msg) end
  end
  for i, dd in pairs(doors or {}) do
    if dd.netState ~= nil then net.sendR("O," .. i .. "," .. dd.netState) end
  end
end

-- the host says again where the crates are, so that a player who joins late gets them too
function tellCrates()
  if time < crateTell or net == nil or not net.active or not net.isHost then return end
  crateTell = time + 3
  for _, c in ipairs(self.keptCrates or {}) do
    if c.cid ~= nil then
      net.sendR("CR," .. c.cid .. "," .. mpr2(c.x) .. "," .. mpr2(c.y - 0.3) .. "," .. mpr2(c.z))
    end
  end
end

function updateCrateWindow()
  tellWorld()
  tellCrates()
  local box = nil
  if self.crateBox ~= nil and time - (self.crateSeen or 0) <= 0.3 then box = self.crateBox end
  if box == nil and #nearDrops > 0 then box = groundBox end
  if box == nil then
    for _, it in pairs(self.mapItems or {}) do
      if time - it.seen < 0.3 then box = groundBox end
    end
  end
  if box == nil then box = keptNear() end
  if box == nil and netBox ~= nil and time - netSeen < 1 then box = netBox end
  curBox = box
  if box == nil or self.dead then
    crateClosed = nil
    if crateShown then
      crateShown = false
      setBag(false)
    end
  elseif crateShown and not bagOpenState then
    crateShown = false
    crateClosed = box
  elseif not crateShown and crateClosed ~= box and not bagOpenState then
    crateShown = true
    setBag(true)
  end
end

-- ===== the backpack and the loot window are drawn from here; the app only shows the boxes and reports taps and drags =====
lootCols = 2

function bagUi(data)
  local rows = {}
  for line in string.gmatch(data, "[^\n]+") do
    local f = {}
    for v in string.gmatch(line .. "|", "([^|]*)|") do f[#f + 1] = v end
    rows[#rows + 1] = f
  end
  local t = {}
  local white, grey, yellow, black, card = "FFFFFFFF", "FF9AA4B0", "FFF2B722", "FF111111", "FF20252B"
  local function add(...) t[#t + 1] = table.concat({ ... }, "|") end
  local function R(x, y, w, h, c) add("R", x, y, w, h, c) end
  local function T(x, y, size, c, text, align) add("T", x, y, size, c, align or "L", tostring(text)) end
  local function H(key, x, y, w, h) add("H", key, x, y, w, h) end
  local function drop(key, x, y)
    R(x, y, 15, 7, "FF4A2222")
    T(x + 7.5, y + 5.2, 3.6, "FFFF8A80", "DROP", "C")
    H(key, x, y, 15, 7)
  end
  local function close(x)
    R(x, 2, 11, 11, "FF2A323B")
    T(x + 5.5, 10, 6, white, "X", "C")
    H("close", x, 2, 11, 11)
  end

  if rows[1] ~= nil and rows[1][1] == "K" then      -- the loot window
    local n = #rows - 1
    local w = 8 + lootCols * 71
    local hh = 22 + math.ceil(n / lootCols) * 20
    add("S", w, math.max(168, hh), "C")
    R(0, 0, w, hh, "CC15181C")
    local title = rows[1][2] or ""
    if string.sub(title, 1, 1) == "*" then title = string.sub(title, 2) else title = title .. "'s Crate" end
    T(6, 12, 6, white, title)
    close(w - 14)
    R(w - 52, 3, 35, 11, "FF2A323B")
    T(w - 34.5, 11, 5, white, (5 - lootCols) .. "-Column", "C")
    H("cols", w - 52, 3, 35, 11)
    for i = 1, n do
      local r = rows[i + 1]
      local x = 5 + ((i - 1) % lootCols) * 71
      local y = 19 + math.floor((i - 1) / lootCols) * 20
      R(x, y, 69, 18.5, r[5] == "0" and "FF8D9298" or yellow)
      T(x + 4, y + 7.5, 5, black, r[3] or "")
      T(x + 66, y + 15.5, 5.5, black, r[4] or "", "R")
      H("k" .. (r[2] or ""), x, y, 69, 18.5)
    end
    return table.concat(t, "\n")
  end

  add("S", 260, 150, "R")
  R(0, 0, 260, 150, "E615181C")
  local ri, slot, ai, ti, used, total = 0, 0, 0, 0, 0, 200
  local items, guns, fitted = {}, {}, {}
  for _, r in ipairs(rows) do
    local k = r[1]
    if k == "R" then      -- what you wear
      local y = 14 + ri * 34
      local lvl, dur, mx = tonumber(r[3]) or 0, tonumber(r[4]) or 0, tonumber(r[5]) or 1
      local worn = lvl > 0 and dur > 0
      R(3, y, 30, 31, card)
      T(5, y + 6, 4, worn and white or grey, string.upper(r[2] or ""))
      if worn then
        T(5, y + 13, 5, yellow, "lv " .. lvl)
        R(5, y + 16, 26 * math.min(1, dur / math.max(1, mx)), 2, white)
        drop("dr" .. (ri + 1), 10, y + 22)
        add("D", 3, y, 30, 31, r[2], "dr" .. (ri + 1) .. "!@0,0,152,150=let go: TAKE OFF")
      end
      ri = ri + 1
    elseif (k == "W" or k == "E") and slot < 3 then      -- the guns
      local y = 3 + slot * 49
      slot = slot + 1
      local active = k == "W" and r[6] == "1"
      if active then R(36, y - 1, 115, 49, yellow) end
      R(37, y, 113, 47, card)
      if k == "W" then
        T(41, y + 9, 6.5, white, r[2])
        T(146, y + 9, 5, grey, (r[5] or "") .. "  " .. math.floor(tonumber(r[3]) or 0) .. "/" .. (r[4] or ""), "R")
        add("P", 61, y + 13, 0.66, active and white or grey, r[10] or "")
        local on, fit = r[8] or "", r[9] or ""
        for j, place in ipairs({ { "Muzzle", "4" }, { "Grip", "6" }, { "Mag", "5" }, { "Scope", "12378" } }) do
          if string.find(fit, "[" .. place[2] .. "]") then
            local x = 40 + (j - 1) * 22
            local a = tonumber(string.match(on, "[" .. place[2] .. "]") or "")
            R(x, y + 35, 21, 10, a and "FF5A4A18" or "FF15181C")
            T(x + 10.5, y + 42, 4, a and white or grey, a and ATTSHORT[a] or place[1], "C")
            if a then      -- listed first, so a tap or drag on it wins over the gun behind
              fitted[#fitted + 1] = "H|h" .. slot .. a .. "|" .. x .. "|" .. (y + 35) .. "|21|10"
              fitted[#fitted + 1] = "D|" .. x .. "|" .. (y + 35) .. "|21|10|" .. ATTSHORT[a] .. "|h" .. slot .. a .. "!@35,0,117,150=let go: TAKE OFF"
            end
          end
        end
        drop("d" .. slot, 131, y + 37)
        H("w" .. slot, 37, y, 113, 47)
        add("D", 37, y, 113, 47, r[2], "d" .. slot .. "!@35,0,225,150=let go: DROP")
        guns[#guns + 1] = { slot, y }
      else
        T(93.5, y + 26, 5, grey, "EMPTY", "C")
      end
    elseif k == "A" then
      ai = ai + 1
      if (tonumber(r[3]) or 0) > 0 then items[#items + 1] = { r[2], r[3], "", "da" .. ai } end
    elseif k == "G" or k == "F" or k == "M" or k == "P" then
      local d = ({ G = { "Frag Grenade", "", "dgren" }, F = { "Flash Grenade", "", "dflash" },
        M = { "Medkit", "med", "dmed" }, P = { "Painkiller", "pain", "dpain" } })[k]
      if (tonumber(r[2]) or 0) > 0 then items[#items + 1] = { d[1], r[2], d[2], d[3] } end
    elseif k == "T" then
      ti = ti + 1
      local on = r[3] == "1"
      if on or (tonumber(r[4]) or 0) > 0 then items[#items + 1] = { r[2], on and "ON" or r[4], "t" .. ti, "x" .. ti, ti } end
    elseif k == "X" then
      if (tonumber(r[3]) or 0) > 0 then items[#items + 1] = { r[2], r[3], r[4], "" } end
    elseif k == "C" then
      used, total = r[2], r[3]
    end
  end
  T(154, 10, 6, white, "Backpack " .. used .. "/" .. total)
  close(246)
  for i = 1, math.min(14, #items) do
    local it = items[i]
    local x = 154 + ((i - 1) % 2) * 52
    local y = 16 + math.floor((i - 1) / 2) * 19
    R(x, y, 51, 18, "FFD6D9DC")
    T(x + 2, y + 7, 4.6, black, it[1])
    T(x + 2, y + 15.5, 6, black, it[2])
    if it[4] ~= "" then drop(it[4], x + 34, y + 9) end
    if it[3] ~= "" then H(it[3], x, y, 51, 18) end
    local targets = ""
    if it[5] ~= nil then      -- an attachment goes onto a gun
      for _, g in ipairs(guns) do targets = targets .. "g" .. g[1] .. it[5] .. "@37," .. g[2] .. ",113,47=let go: PUT ON GUN;" end
    end
    if it[4] ~= "" then add("D", x, y, 51, 18, it[1], targets .. it[4] .. "!@150,0,110,150=let go: DROP") end
  end
  for i = #fitted, 1, -1 do table.insert(t, 2, fitted[i]) end
  return table.concat(t, "\n")
end

function setBag(on)
  bagOpenState = on
  camera.bagOpen = on
  if on then
    camera.bagText = bagUi(bagLines())
    if crateShown and curBox ~= nil then camera.bagText = bagUi(crateLines(curBox)) end
    bagT = 0.2
    playSound("pickup", 0.5, 1.3)
  end
end

-- the backpack: an attachment was dragged onto gun number n, or taken off it
function gunAtt(tap)
  local n, k = tonumber(string.sub(tap, 2, 2)), tonumber(string.sub(tap, 3, 3))
  local key = slots[n or 0]
  if key == nil or k == nil then return end
  if string.sub(tap, 1, 1) == "h" then
    if attOn(key, k) then unequipAtt(key, k) end
  elseif not attOn(key, k) then
    if stashTotal(k) <= 0 then log("Take the " .. ATTNAMES[k] .. " off the other gun first") return end
    if not attOk(key, k) then log("The " .. ATTNAMES[k] .. " does not fit the " .. WEAPONS[key].name) return end
    if attOff[k] > 0 then attOff[k] = attOff[k] - 1 else attStash[k] = attStash[k] - 1 end
    attachTo(key, k, false, true)
  end
  syncAmmo()
end

function bagTapped(k)
  if k == "adr" then useAdrenaline() return end
  if k == "aid" or k == "band" or k == "drink" then
    if k == "aid" then useAid() elseif k == "band" then useBandage() else useDrink() end
    camera.bagText = bagUi(bagLines())
    return
  end
  local c = string.sub(k, 1, 1)
  if c == "g" or c == "h" then
    gunAtt(k)
    camera.bagText = bagUi(bagLines())
    return
  end
  if k == "close" then
    setBag(false)
  elseif k == "med" then
    useMedkit()
  elseif k == "dmed" then
    dropMed()
  elseif k == "dgren" then
    dropGren()
  elseif k == "pain" then
    usePainkiller()
  elseif k == "dpain" then
    dropPain()
  elseif k == "dflash" then
    dropFlash()
  elseif string.sub(k, 1, 2) == "dr" then
    dropArmor(tonumber(string.sub(k, 3)))
  elseif string.sub(k, 1, 2) == "da" then
    local order = { "r556", "r9", "g12", "r762" }
    local key = order[tonumber(string.sub(k, 3))]
    if key ~= nil then dropAmmo(key) end
  elseif string.sub(k, 1, 1) == "t" and #k == 2 then
    local ak = tonumber(string.sub(k, 2))
    if ak ~= nil and ak >= 1 and ak <= 6 then toggleAtt(ak) end
  elseif string.sub(k, 1, 1) == "x" and #k == 2 then
    local ak = tonumber(string.sub(k, 2))
    if ak ~= nil and ak >= 1 and ak <= 6 then dropAtt(ak) end
  elseif string.sub(k, 1, 1) == "d" and #k == 2 then
    dropWeapon(tonumber(string.sub(k, 2)))
  elseif string.sub(k, 1, 1) == "w" then
    local n = tonumber(string.sub(k, 2))
    if n ~= nil and slots[n] ~= nil and n ~= cur then startSwap(n) end
  end
  if bagOpenState then camera.bagText = bagUi(bagLines()) end
end

-- WEAPON, GRENADE, HEAL and BAG buttons (work on foot and in a vehicle)
function handleItems(dt)
  if gunBase == nil then applyGunLook() end
  bloom = math.max(0, bloom - dt * 0.09)
  updateRecoil(dt)
  if input.buttonsPressed["Weapon"] then nextWeapon() end
  if input.buttonsPressed["Fist"] then
    if unarmed then equipFromFists(cur) else holsterGuns() end
  end
  -- the weapon slots 1, 2, 3: tap a number to take that weapon out
  for i = 1, 3 do
    if input.buttonsPressed[tostring(i)] or input.buttonsPressed["Gun" .. i] then
      if slots[i] == nil then
        log("Weapon slot " .. i .. " is empty")
      elseif unarmed then
        if swapPhase == 0 then equipFromFists(i) end
      elseif i == cur and swapPhase == 0 then
        holsterGuns()      -- tap the gun you hold again: no gun is chosen, so you use your fists
      else
        startSwap(i)
      end
    end
  end
  updateSwap(dt)
  if input.buttonsPressed["Aim"] and not unarmed then toggleAim() end
  nadeInput(dt)
  if input.buttonsPressed["^G"] then cycleNade() end
  if input.buttonsPressed["GunMode"] then cycleMode() end
  if input.buttonsPressed["^H"] then cycleHeal() end
  if input.buttonsPressed["Heal"] then healButton() end
  if input.buttonsPressed["Bag"] then setBag(not bagOpenState) end
  local tap = input.bagTap
  updateCrateWindow()
  autoTake()
  if tap ~= nil and tap ~= "" and bagOpenState then
    if crateShown then
      if tap == "cols" then
        lootCols = 5 - lootCols
        camera.bagText = bagUi(crateLines(curBox))
      elseif tap == "close" then
        crateShown = false
        crateClosed = curBox
        setBag(false)
      else
        takeLoot(curBox, string.sub(tap, 2))
        camera.bagText = bagUi(crateLines(curBox))
      end
    else
      bagTapped(tap)
    end
  end
  if bagOpenState then
    bagT = bagT - dt
    if bagT <= 0 then
      bagT = 0.2
      camera.bagText = bagUi(bagLines())
      if crateShown and curBox ~= nil then camera.bagText = bagUi(crateLines(curBox)) end
    end
  end
  updateBoost(dt)
  updateUse(dt)
  updateDuck(dt)
  if self.car == nil and not self.dead then stopAtTrees() end
  updateExtras()
  processWear()
  self.nMed = medkits
  self.nGren = grenades
end

-- vehicles (cars, motorcycles, helicopters). DRIVE: driver / pilot seat (or get out of it). SEAT: a passenger seat, then the next seat. JUMP: get out.
-- A LONG gun (rifle, shotgun, sniper) is carried on the right side: receiver ("gun"), handguard g2, barrel g3, stock g4,
-- magazine g5, grip g6, sight g7. A SHORT gun (pistol, SMG) is held in the middle: body s1, barrel s2, grip s3, magazine s4.
-- Each weapon shows the parts it has.
GUNSHOW = {
  rifle   = { g2 = 1, g3 = 1, g4 = 1, g5 = 1, g6 = 1, g7 = 1 },
  smg     = { s2 = 1, s3 = 1, s4 = 1 },
  pistol  = { s3 = 1 },
  shotgun = { g2 = 1, g3 = 1, g4 = 1, g6 = 1 },
  sniper  = { g2 = 1, g3 = 1, g4 = 1, g5 = 1, g6 = 1, g7 = 1 },
  rocket  = { g2 = 1, g3 = 1, g6 = 1 },
  akm     = { g2 = 1, g3 = 1, g4 = 1, g5 = 1, g6 = 1 },
  sks     = { g2 = 1, g3 = 1, g4 = 1, g6 = 1 },
  uzi     = { s2 = 1, s3 = 1, s4 = 1 },
  lmg     = { g2 = 1, g3 = 1, g4 = 1, g5 = 1, g6 = 1 },
  s686    = { g2 = 1, g3 = 1, g4 = 1, g6 = 1 }
}
SHORTLEN = { smg = 0.34, pistol = 0.22, uzi = 0.3 }
gunOn = false
bodyShown = true

-- the long gun on the back: how each kind looks (length, thickness, colours of the barrel part and of the receiver part)
BACKLOOK = {
  rifle   = { len = 0.95, th = 0.07, r1 = 0.17, g1 = 0.17, b1 = 0.19, r2 = 0.06, g2 = 0.06, b2 = 0.07, rl = 0.30 },
  sniper  = { len = 1.25, th = 0.07, r1 = 0.24, g1 = 0.20, b1 = 0.12, r2 = 0.12, g2 = 0.12, b2 = 0.13, rl = 0.34 },
  shotgun = { len = 0.85, th = 0.09, r1 = 0.28, g1 = 0.20, b1 = 0.12, r2 = 0.10, g2 = 0.10, b2 = 0.11, rl = 0.24 },
  rocket  = { len = 1.1, th = 0.15, r1 = 0.22, g1 = 0.28, b1 = 0.18, r2 = 0.10, g2 = 0.12, b2 = 0.09, rl = 0.40 },
  akm     = { len = 0.95, th = 0.075, r1 = 0.30, g1 = 0.20, b1 = 0.12, r2 = 0.10, g2 = 0.10, b2 = 0.10, rl = 0.30 },
  sks     = { len = 1.1, th = 0.07, r1 = 0.30, g1 = 0.20, b1 = 0.12, r2 = 0.12, g2 = 0.12, b2 = 0.12, rl = 0.32 },
  lmg     = { len = 1.05, th = 0.1, r1 = 0.16, g1 = 0.17, b1 = 0.15, r2 = 0.07, g2 = 0.07, b2 = 0.07, rl = 0.34 },
  s686    = { len = 0.85, th = 0.09, r1 = 0.30, g1 = 0.22, b1 = 0.13, r2 = 0.12, g2 = 0.12, b2 = 0.12, rl = 0.24 }
}

-- more guns: each starts as a copy of an older one (model, sound, attachments), then gets its own numbers
MORE = {
  { "scar", "rifle", { name = "SCAR-L", dmg = 21, rate = 0.096, recoil = 0.32, spread = 0.009 } },
  { "groza", "akm", { name = "Groza", dmg = 29, rate = 0.08, recoil = 0.7, len = 0.85, pitch = 0.95 } },
  { "vector", "uzi", { name = "Vector", mag = 19, dmg = 15, rate = 0.05, recoil = 0.22, spread = 0.015 } },
  { "awm", "sniper", { name = "AWM", dmg = 140, rate = 1.8, speed = 750, recoil = 2.0, pitch = 0.4 } }
}

function copyOf(t)
  if type(t) ~= "table" then return t end
  local c = {}
  for k, v in pairs(t) do c[k] = v end
  return c
end

for _, m in ipairs(MORE) do
  local key, base = m[1], m[2]
  BASE[key] = base
  WEAPONS[key] = copyOf(WEAPONS[base])
  for k, v in pairs(m[3]) do WEAPONS[key][k] = v end
  EXTMAG[key], GUNSHOW[key], BACKLOOK[key], MODES[key] = EXTMAG[base], GUNSHOW[base], BACKLOOK[base], MODES[base]
end

-- the picture of every gun for the HUD and the backpack: flat pieces "x,y,x,y..." in a 100 x 30 box, muzzle to the right
SHAPES = {
  scar = "2,9,20,10,20,16,3,22;20,8,66,8,66,17,20,17;66,10,80,10,80,15,66,15;80,11,96,11,96,13,80,13;28,4,62,4,62,7,28,7;32,17,39,17,36,26,30,26;46,17,55,17,55,28,46,28",
  groza = "6,10,30,9,30,19,8,23;30,8,68,8,68,17,30,17;68,11,84,11,84,14,68,14;36,3,64,3,66,8,60,8,58,6,40,6,38,8,34,8;14,19,22,19,26,29,18,30;48,17,55,17,52,27,46,27",
  vector = "14,9,26,9,26,12,14,12;26,6,72,6,72,16,26,16;44,16,72,16,62,25,48,25;72,9,84,9,84,13,72,13;30,16,37,16,34,27,28,27;48,25,56,25,56,30,48,30",
  awm = "2,11,18,8,50,10,50,17,32,16,26,22,20,16,4,23;50,11,72,11,72,16,50,16;72,11,98,11,98,14,72,14;30,2,66,2,66,7,30,7;38,7,42,7,42,11,38,11;56,7,60,7,60,11,56,11;52,17,60,17,60,23,52,23",
  rifle = "2,9,18,10,18,15,4,21;18,9,62,9,62,16,18,16;62,10,80,10,80,15,62,15;80,11,97,11,97,13,80,13;30,5,56,5,56,7,30,7;84,6,87,6,87,11,84,11;30,16,37,16,33,26,27,26;44,16,52,16,55,29,48,29",
  akm = "2,12,22,10,22,15,4,23;22,9,62,9,62,16,22,16;62,9,78,9,78,13,62,13;62,14,78,14,78,17,62,17;78,11,97,11,97,13,78,13;84,5,87,11,83,11;32,16,39,16,35,27,29,27;46,16,54,16,66,27,59,30",
  smg = "8,8,11,8,11,20,8,20;11,9,30,9,30,11,11,11;30,8,68,8,68,17,30,17;68,11,82,11,82,14,68,14;36,17,43,17,40,27,34,27;52,17,59,17,59,30,52,30",
  uzi = "24,8,70,8,70,17,24,17;70,11,80,11,80,14,70,14;42,17,51,17,51,30,42,30;12,9,24,9,24,11,12,11;36,5,40,5,40,8,36,8",
  pistol = "32,7,72,7,72,14,32,14;34,14,47,14,42,28,31,28;47,14,54,14,54,18,47,18",
  shotgun = "2,10,22,9,22,15,4,22;22,9,50,9,50,16,22,16;50,9,96,9,96,12,50,12;50,13,86,13,86,15,50,15;56,12,74,12,74,18,56,18;30,16,37,16,33,25,27,25;42,16,50,16,50,24,42,24",
  sniper = "2,11,28,9,50,11,50,16,28,15,4,23;50,11,70,11,70,15,50,15;70,11,98,11,98,13,70,13;36,3,62,3,62,7,36,7;42,7,45,7,45,11,42,11;55,7,58,7,58,11,55,11",
  sks = "2,11,28,9,48,10,48,16,28,15,4,23;48,9,74,9,74,16,48,16;74,11,98,11,98,13,74,13;52,16,60,16,60,23,52,23;40,5,58,5,58,7,40,7",
  lmg = "2,9,18,9,18,17,3,21;18,8,64,8,64,17,18,17;64,10,94,10,94,14,64,14;36,17,56,17,56,29,36,29;76,14,79,14,73,28,70,28;80,14,83,14,90,28,87,28;30,4,50,4,50,6,30,6",
  s686 = "2,13,30,9,44,9,44,16,30,16,6,24;44,9,96,9,96,12,44,12;44,13,96,13,96,16,44,16",
  rocket = "14,10,70,10,70,16,14,16;2,6,14,10,14,16,2,20;70,9,82,6,98,13,82,20,70,17;34,16,40,16,40,27,34,27;52,16,58,16,58,25,52,25;40,5,52,5,52,10,40,10"
}

-- shows a long gun from the bag on the back (the first one that is not in the hands), or nothing when there is none
function updateBackGun()
  if P.sg1 == nil or P.sg2 == nil then return end
  local look = nil
  if slots ~= nil then
    for i = 1, #slots do
      local k = slots[i]
      if k ~= nil and (i ~= cur or unarmed) and BACKLOOK[k] ~= nil then
        look = BACKLOOK[k]
        break
      end
    end
  end
  if look == nil or not bodyShown then
    P.sg1.opacity = 0
    P.sg2.opacity = 0
    return
  end
  P.sg1.opacity = 1
  P.sg2.opacity = 1
  P.sg1.sx = look.th
  P.sg1.sy = look.len
  P.sg1.sz = look.th + 0.01
  P.sg1.r = look.r1
  P.sg1.g = look.g1
  P.sg1.b = look.b1
  P.sg2.sy = look.rl
  P.sg2.r = look.r2
  P.sg2.g = look.g2
  P.sg2.b = look.b2
end

function setGunVisible(on)
  gunOn = on            -- what you want (the guns stay hidden while they are in the bag)
  on = on and not unarmed
  if P == nil then return end
  local key = nil
  if slots ~= nil then key = slots[cur] end
  local short = SHORTLEN[key] ~= nil
  local show = GUNSHOW[key] or GUNSHOW.rifle
  if P.gun ~= nil then
    if on and not short then P.gun.opacity = 1 else P.gun.opacity = 0 end
  end
  if P.s1 ~= nil then
    if on and short then
      P.s1.opacity = 1
      P.s1.sz = SHORTLEN[key]
    else
      P.s1.opacity = 0
    end
  end
  for _, nm in ipairs({ "g2", "g3", "g4", "g5", "g6", "g7", "s2", "s3", "s4" }) do
    local o = P[nm]
    if o ~= nil then
      if on and show[nm] == 1 then o.opacity = 1 else o.opacity = 0 end
    end
  end
  -- the attachments on the gun: a long suppressor, a long magazine, a scope on top
  if ATTB == nil and P.g3 ~= nil and P.g5 ~= nil and P.g7 ~= nil and P.s3 ~= nil then
    ATTB = {
      g3 = { P.g3.sx, P.g3.sy, P.g3.sz },
      g5 = { P.g5.sx, P.g5.sy, P.g5.sz },
      g7 = { P.g7.sx, P.g7.sy, P.g7.sz, P.g7.r, P.g7.g, P.g7.b },
      s3 = { P.s3.sx, P.s3.sy, P.s3.sz }
    }
  end
  if ATTB ~= nil then
    local ab = ATTB
    P.g3.sx = ab.g3[1]; P.g3.sy = ab.g3[2]; P.g3.sz = ab.g3[3]
    P.g5.sx = ab.g5[1]; P.g5.sy = ab.g5[2]; P.g5.sz = ab.g5[3]
    P.g7.sx = ab.g7[1]; P.g7.sy = ab.g7[2]; P.g7.sz = ab.g7[3]
    P.g7.r = ab.g7[4]; P.g7.g = ab.g7[5]; P.g7.b = ab.g7[6]
    P.s3.sx = ab.s3[1]; P.s3.sy = ab.s3[2]; P.s3.sz = ab.s3[3]
    local a = att[key]
    if a ~= nil and on then
      if a.supp then
        if short then
          P.s3.sx = 0.05; P.s3.sy = 0.05; P.s3.sz = ab.s3[3] * 1.8
        else
          P.g3.sx = 0.055; P.g3.sy = 0.055; P.g3.sz = ab.g3[3] * 1.8
        end
      end
      if a.ext and not short then P.g5.sy = ab.g5[2] * 1.5 end
      if a.scope > 0 and not short then
        P.g7.opacity = 1
        P.g7.sx = 0.05; P.g7.sy = 0.065; P.g7.sz = 0.1 + 0.08 * a.scope
        P.g7.r = 0.1; P.g7.g = 0.35; P.g7.b = 0.4
      end
    end
  end
end

-- the buttons only show next to a vehicle (or while you sit in one); CLIMB and DESCEND only while you fly a helicopter
function updateCarButtons()
  local show = self.car ~= nil
  if not show then show = nearestCar() ~= nil end
  local v = 0
  if show then v = 1 end
  if driveBtn ~= nil then driveBtn.opacity = v end
  if seatBtn ~= nil then seatBtn.opacity = v end
  local fly = self.car ~= nil and self.seat == 1 and carObj ~= nil and (carObj.kind == "heli" or carObj.kind == "plane")
  local vf = 0
  if fly then vf = 1 end
  if climbBtn ~= nil then climbBtn.opacity = vf end
  if descBtn ~= nil then descBtn.opacity = vf end
end

-- the door that is close enough to open or close by hand; the DOOR button shows only then
function updateDoorButton(dt)
  doorT = doorT - dt
  if doorT > 0 then return end
  doorT = 0.15
  nearDoor = nil
  if self.car == nil and not self.dead then
    local bd = 12.25
    for i = 1, #doors do
      local d = doors[i]
      local dx, dz = d.x - self.x, d.z - self.z
      local dd = dx * dx + dz * dz
      if dd < bd and math.abs(d.y - self.y) < 3.5 then
        nearDoor = d
        bd = dd
      end
    end
  end
  if doorBtn ~= nil then
    if nearDoor ~= nil then doorBtn.opacity = 1 else doorBtn.opacity = 0 end
  end
end

function nearestCar()
  local best = nil
  local bd = 5.5
  for i = 1, #cars do
    local c = cars[i]
    local dx, dz = c.x - self.x, c.z - self.z
    local d = math.sqrt(dx * dx + dz * dz)
    if not c.wrecked and d < bd and math.abs(c.y - self.y) < 3 then best = c; bd = d end
  end
  return best
end

-- where a seat is: x right, z back (from the middle of the vehicle), and how high the rider's middle is
function seatDef(c, n)
  local d = c.seatsDef
  if d ~= nil and d[n] ~= nil then return d[n] end
  local st = SEATS[n] or SEATS[1]
  return { st[1], st[2], 0.43 }
end

function seatName(n)
  local k = nil
  if carObj ~= nil then k = carObj.kind end
  if n == 1 then
    if k == "heli" or k == "plane" then return "pilot seat" end
    return "driver seat"
  end
  if k == "bike" then return "passenger seat" end
  if n == 2 then return "front passenger seat" end
  if n == 3 then return "rear left seat" end
  return "rear right seat"
end

function enterCar(c, seat)
  stance = 0          -- you sit up straight in a vehicle
  sprintOn = false
  curSy = 1.8
  self.sy = 1.8
  self.rx = 0
  self.car = c.name
  carObj = c
  self.seat = seat
  self.collider = 0
  self.vy = 0
  swimming = false
  camera.dist = c.camDist or 6.5
  camera.yaw = c.ry     -- the camera starts behind the vehicle
  -- the view starts level: straight ahead in first person, a little from above in third person (it must not keep looking up or down from before)
  if camera.firstPerson then camera.pitch = 0 else camera.pitch = 12 end
  carPitchS = nil
  carPitchPrev = 0
  carDbgN = 0
  carDbgT = 0
  playSound("door", 0.8, 0.8)
  if seat == 1 and c.kind == "heli" then
    log("Pilot seat: the rotor spins up. Joystick up / down = forward / back, left / right = turn. CLIMB and DESCEND buttons = height. You can shoot. DRIVE = get out (in the air you jump with a parachute; you can land on roofs)")
  elseif seat == 1 and c.kind == "plane" then
    log("Pilot seat: joystick up / down = engine power, left / right = steer and bank. Take off: full power along the runway, then hold CLIMB. DESCEND = nose down. DRIVE or JUMP = get out (after landing and stopping; in the air you jump out with a parachute)")
  elseif seat == 1 and c.kind == "tank" then
    log("You sit inside the tank, fully covered. Joystick up / down = forward / back, left / right = turn (also on the spot). The cannon follows the crosshair. FIRE = shell (every 2.5 s). Enemies in front get run over. DRIVE = get out")
  elseif seat == 1 then
    log("Driver seat: joystick up = gas, down = brake / reverse, left and right = steer. You can shoot. DRIVE = get out, SEAT = other seat, JUMP = jump out")
  else
    log("Sitting in the " .. seatName(seat) .. ". Aim and shoot. SEAT = next seat, DRIVE = driver seat, JUMP = get out")
  end
end

function leaveCar(force)
  if carPitchPrev ~= nil and carPitchPrev ~= 0 then camera.pitch = camera.pitch + carPitchPrev end
  carPitchPrev = 0
  carPitchS = nil
  local c = carObj
  if c ~= nil and not c.glassGone then
    local gl0 = find(c.name .. " glass")
    if gl0 ~= nil then
      if (c.glassHits or 0) >= 1 then gl0.opacity = 0.4 else gl0.opacity = 0.12 end
    end
  end
  local jumped = false
  if not force and c ~= nil and c.kind == "plane" then
    if (c.agl or 0) > 2.5 then
      jumped = true   -- you jump out of the plane in the air: the parachute opens after a moment
    elseif (c.agl or 0) > 1 or math.abs(c.speed or 0) > 5 then
      log("Land and stop the plane first (or jump out when you are high in the air)")
      return
    end
  end
  if not force and c ~= nil and c.kind == "heli" and (c.agl or 0) > 2.5 then
    jumped = true   -- you jump out of the helicopter in the air: the parachute opens after a moment
  end
  if c ~= nil then
    local r = math.rad(c.ry)
    local side = 3
    if c.kind == "heli" then side = (c.roof and 2.6 or 4) elseif c.kind == "plane" then side = 3.5 elseif c.kind == "tank" then side = 3.6 end
    if seatDef(c, self.seat or 1)[1] < 0 then side = -side end
    self.x = c.x + math.cos(r) * side
    self.z = c.z - math.sin(r) * side
    self.y = groundHeight(self.x, self.z) + 1.2
    if jumped then
      self.y = c.y - 0.3
    elseif c.kind == "heli" then
      self.y = math.max(self.y, c.y + 0.35)   -- standing on a roof
    end
  end
  self.vy = 0
  if jumped then
    chute = true
    chuteT = 0
    log("You jumped out! The parachute opens in a moment")
  end
  self.car = nil
  self.seat = nil
  carObj = nil
  self.collider = 1
  fpWas = nil          -- the body / gun visibility is set again in the next frame
  camera.dist = 3.6
end

-- shooting and reloading (on foot and inside a vehicle)
reloadAim = 0      -- the aim you had when you started to reload (you go back to it when the reload is done)

function startReload()
  reloadAim = aimLevel
  aimLevel = 0
  applyAim()
  reloadT = W.reload
  log("Reloading the " .. W.name .. "...")
  playSound("reload", 0.8)
end

function handleShooting(dt)
  if carObj ~= nil and carObj.kind == "tank" and self.seat == 1 then
    tankFire(dt)   -- the tank driver fires the cannon, not the rifle
    return
  end
  if unarmed then
    -- the guns are in the bag: FIRE is a punch
    punchCd = punchCd - dt
    if punchT > 0 then punchT = punchT - dt end
    if (input.buttonsPressed["Fire"] or input.buttons["Fire"]) and punchCd <= 0 then punch() end
    return
  end
  fireT = fireT - dt
  if reloadT > 0 then
    reloadT = reloadT - dt
    if reloadT <= 0 then
      local take = math.min(W.mag - mag, reserve)
      mag = mag + take
      reserve = reserve - take
      storeAmmo()
      log("Reloaded  " .. mag .. " / " .. reserve)
      -- you were aiming when you reloaded: back to aiming
      if reloadAim > 0 and not unarmed and swapPhase == 0 and #W.ads >= reloadAim then
        aimLevel = reloadAim
        applyAim()
      end
      reloadAim = 0
    end
  elseif input.buttonsPressed["Reload"] and mag < W.mag and reserve > 0 then
    startReload()
  elseif wantShot() and fireT <= 0 then
    if mag > 0 then
      shoot()
      if burstLeft > 0 then burstLeft = burstLeft - 1 end
    elseif reserve > 0 then
      burstLeft = 0
      startReload()
    else
      burstLeft = 0
      fireT = 1
      log("Out of " .. AMMONAMES[W.ammo] .. " ammo for the " .. W.name .. "! Find ammo or tap WEAPON.")
    end
  end
end

ROADLOOK = { 4, 8, 14, 22, 35, 50 }      -- how far ahead (m) the first person view in a vehicle looks at the ground

-- the driver of a car, a bike or a tank runs over people in front of him: players on other phones and soldiers
-- (the hit of a player is told to his phone like a bullet; the tank also crushes soldiers in its own script)
function runOverCheck(c, dt)
  local kind = c.kind
  if kind == "heli" or kind == "plane" or kind == "boat" then return end
  local sp = math.abs(c.speed or 0)
  local need = 7
  if kind == "bike" then need = 6 elseif kind == "tank" then need = 2.5 end
  if sp < need then return end
  local rr = math.rad(c.ry or 0)
  local cx, cz = c.x - math.sin(rr) * 1.6, c.z - math.cos(rr) * 1.6
  local dmg = math.min(140, (sp - need + 4) * 12)
  if kind == "tank" then dmg = 140 end
  local now = time or 0
  for id, r in pairs(remotes) do
    if r.alive and r.veh == nil and math.abs(r.y - c.y) < 2.5 and not (teamMode() and teamOfId(id) == myTeam()) and (r.runT or 0) <= now then
      local ex, ez = r.x - cx, r.z - cz
      if ex * ex + ez * ez < 3.2 then
        r.runT = now + 0.7
        net.sendR("H," .. id .. "," .. math.floor(dmg) .. ",chest")
        log("You ran over player " .. id .. "!")
      end
    end
  end
  if kind ~= "tank" then
    for k = 1, NBOTS do
      local e = bots[k]
      if e ~= nil and not e.dead and e.hp > 0 and math.abs(e.y - c.y) < 2.5 and (e.runT or 0) <= now then
        local ex, ez = e.x - cx, e.z - cz
        if ex * ex + ez * ez < 3.2 then
          e.runT = now + 0.7
          e.hp = e.hp - dmg
          e.lastAttacker = nil
          e.hitByPlayer = true
          e.lastRemote = nil
          if mpOn and not net.isHost then net.sendR("BH," .. k .. "," .. mpr2(dmg)) end
          if e.hp <= 0 then log("Enemy run over!") end
        end
      end
    end
  end
end

function carRide(dt)
  local c = carObj
  if c == nil then
    leaveCar(true)
    return
  end
  if (self.seat or 1) == 1 then runOverCheck(c, dt) end
  local st = seatDef(c, self.seat or 1)
  -- first person in a car, a bike or a tank: the view looks along the road, like a driver does. It tips up or down with the slope of the
  -- ground 12 m ahead (flat ground: no change; going up a hill the view goes up and sees the hill, over a crest it goes down).
  -- Your own look up / down is kept: only the slope part is added and taken away.
  local vk = c.kind
  if camera.firstPerson and (vk == nil or vk == "bike" or vk == "tank") then
    -- the highest ground ahead (as an angle from the ground under the car) is put in the middle of the view: the ground always fills the lower
    -- half of the screen, never only sky and never only hill. Flat ground gives 0 (a level view).
    local rr = math.rad(c.ry)
    local gHere = groundHeight(c.x, c.z) or 0
    local want = -90
    for k = 1, 6 do
      local d = ROADLOOK[k]
      local g = groundHeight(c.x - math.sin(rr) * d, c.z - math.cos(rr) * d)
      if g ~= nil then
        local ang = math.deg(math.atan2(g - gHere, d))
        if ang > want then want = ang end
      end
    end
    if want < -89 then want = 0 end
    want = math.max(-30, math.min(30, want))
    carPitchS = (carPitchS or 0) + (want - (carPitchS or 0)) * math.min(1, dt * 3)
    camera.pitch = camera.pitch + (carPitchPrev or 0) - carPitchS
    carPitchPrev = carPitchS
  else
    if carPitchPrev ~= nil and carPitchPrev ~= 0 then camera.pitch = camera.pitch + carPitchPrev end
    carPitchPrev = 0
    carPitchS = nil
  end
  if runBtn ~= nil then runBtn.opacity = 0 end
  local lift = st[4] or 0     -- the camera pivot stays up on the vehicle even when the body sits low inside it
  if camera.firstPerson and c.kind == nil then
    -- in a car the eye sits inside the cabin (below the roof): you look out through the windshield over the dashboard.
    -- (Before it was above the roof, so the roof and the glass frame filled the screen.)
    lift = lift - 0.5
  end
  camera.lift = lift
  -- the glass of the cabin (car, helicopter, plane) is hidden when you look through it from inside, and shown from outside
  -- (glass is drawn as a mirror at a slant: from inside it covers the view with reflections of the sky)
  if not c.glassGone then
    local gl = find(c.name .. " glass")
    if gl ~= nil then
      if camera.firstPerson then
        gl.opacity = 0
      elseif (c.glassHits or 0) >= 1 then
        gl.opacity = 0.4
      else
        gl.opacity = 0.12
      end
    end
  end
  local r = math.rad(c.ry)
  self.x = c.x + math.cos(r) * st[1] + math.sin(r) * st[2]
  self.z = c.z - math.sin(r) * st[1] + math.cos(r) * st[2]
  self.y = c.y + st[3]
  self.vy = 0
  -- the tank's turret follows the crosshair
  if c.kind == "tank" and self.seat == 1 then
    tankAimT = tankAimT - dt
    if tankAimT <= 0 then
      tankAimT = 0.05
      local tfx, tfy, tfz = camDir()
      c.tx, c.ty, c.tz = aimPoint(tfx, tfy, tfz)
    end
  end
  -- shooting from any seat: the aim follows the camera, the glass does not stop bullets
  handleShooting(dt)
  aimT = aimT - dt
  local aiming = aimT > 0
  if aiming then self.ry = input.yaw else self.ry = c.ry end
  -- the body is hidden in first person
  local fp = camera.firstPerson
  if fp ~= fpWas then
    fpWas = fp
    local o = 1
    if fp then o = 0 end
    for _, nm in ipairs({ "head", "helm", "torso", "pack", "legL", "legR", "shinL", "shinR", "armL", "armR" }) do
      if P[nm] ~= nil then P[nm].opacity = o end
    end
    if P.handL ~= nil then P.handL.opacity = o end
    if P.handR ~= nil then P.handR.opacity = o end
    for _, nm in ipairs({ "vest", "bootL", "bootR", "belt", "pouch", "eyeL", "eyeR", "goggles", "sleeveL", "sleeveR" }) do
      if P[nm] ~= nil then P[nm].opacity = o end
    end
    bodyShown = (o == 1)
    updateBackGun()
  end
  setGunVisible(aiming and not fp)
  local vmWant = fp and not (aimLevel > 0 and W.scope == true)
  if vmWant ~= vmOn then
    vmOn = vmWant
    setVm(vmWant)
  end
  if vmWant then placeVm(dt) end
  -- sitting: legs forward; hands on the wheel (driver), the weapon raised when aiming, otherwise in the lap
  local arm = 15
  if self.seat == 1 then arm = 70 end
  if aiming then arm = 88 end
  local leg = c.legSwing or 80
  if P.legL ~= nil then P.legL.swing = leg end
  if P.legR ~= nil then P.legR.swing = leg end
  if P.shinL ~= nil then P.shinL.swing = -leg; P.shinR.swing = -leg end   -- the shins hang down
  -- aim up / down: the head, the arms and the gun follow where you look (like on foot)
  if tiltS == nil then tiltS = 0 end
  local wp = -camera.pitch
  if wp > 50 then wp = 50 elseif wp < -50 then wp = -50 end
  tiltS = tiltS + (wp - tiltS) * math.min(1, dt * 10)
  local lift = 0
  if aiming then lift = tiltS end
  if P.armL ~= nil then P.armL.swing = arm + lift end
  if P.armR ~= nil then P.armR.swing = arm + lift end
  setTilt(tiltS, aiming)
  -- the driver's camera swings round behind the vehicle (unless you drag the screen)
  if self.seat == 1 and c.kind ~= "heli" and c.kind ~= "tank" and not input.touching and aimT <= 0 and not input.buttons["Fire"] and math.abs(c.speed or 0) > 0.5 then
    local d = ((c.ry - input.yaw + 540) % 360) - 180
    camera.yaw = input.yaw + d * math.min(1, dt * 2.2)
  end
end

-- all the enemies, with any name and any number (copies, renamed ones): they are found by their script
function findBots()
  local list = {}
  if findAll ~= nil then list = findAll("ENEMY" .. "-SOLDIER") end
  if #list == 0 then   -- an old scene whose enemies have no marker yet: find them by name
    for k = 1, 64 do
      local b = find("Bot " .. k)
      if b ~= nil then list[#list + 1] = b end
    end
  end
  return list
end

-- the TEAMS game mode: blue (1) against red (2); a player's team comes from his number, a soldier's from his place in the list
function teamMode()
  return game ~= nil and game.mode == 2
end

function teamOfId(id)
  return 1 + ((id + 1) % 2)
end

function myTeam()
  if mpOn and net.id ~= nil and net.id > 0 then return teamOfId(net.id) end
  return 1
end

TEAMCOL = { { 0.25, 0.55, 1 }, { 1, 0.3, 0.25 } }

-- the soldiers (and in TEAMS mode only the ones of the other team) that are still alive
function countAlive()
  local n = 0
  local tm = teamMode()
  local mt = myTeam()
  for k = 1, NBOTS do
    local e = bots[k]
    if e ~= nil and ((not e.dead and e.hp > 0) or (e.dead and (e.botLives or 0) > 0)) and not (tm and e.team == mt) then n = n + 1 end
  end
  return n
end

-- walls are put into a coarse grid once, so a bullet only tests the few walls near it
CELL = 6

function addWall(w, door)
  local e = { x = w.x, y = w.y, z = w.z, hx = w.sx / 2, hy = w.sy / 2, hz = w.sz / 2, door = door, r = w.r or 0.7, g = w.g or 0.7, b = w.b or 0.7, stamp = 0 }
  local x0 = math.floor((e.x - e.hx) / CELL)
  local x1 = math.floor((e.x + e.hx) / CELL)
  local z0 = math.floor((e.z - e.hz) / CELL)
  local z1 = math.floor((e.z + e.hz) / CELL)
  for cx = x0, x1 do
    for cz = z0, z1 do
      local k = cx * 100003 + cz
      local c = grid[k]
      if c == nil then
        c = {}
        grid[k] = c
      end
      c[#c + 1] = e
    end
  end
end

function pointInWall(x, y, z)
  local c = grid[math.floor(x / CELL) * 100003 + math.floor(z / CELL)]
  if c == nil then return false end
  for i = 1, #c do
    local w = c[i]
    if math.abs(x - w.x) < w.hx and math.abs(y - w.y) < w.hy and math.abs(z - w.z) < w.hz then
      if w.door == nil or not w.door.isOpen then return true end
    end
  end
  return false
end

-- the top of the highest wall / roof box under (x, y) at this x, z (nil if none): a helicopter lands on it
function roofTop(x, y, z)
  local c = grid[math.floor(x / CELL) * 100003 + math.floor(z / CELL)]
  if c == nil then return nil end
  local best = nil
  for i = 1, #c do
    local w = c[i]
    if w.door == nil and math.abs(x - w.x) < w.hx and math.abs(z - w.z) < w.hz then
      local top = w.y + w.hy
      if top <= y and (best == nil or top > best) then best = top end
    end
  end
  return best
end

-- the wall box that holds a point (nil if none)
function wallBoxAt(x, y, z)
  local c = grid[math.floor(x / CELL) * 100003 + math.floor(z / CELL)]
  if c == nil then return nil end
  for i = 1, #c do
    local w = c[i]
    if math.abs(x - w.x) < w.hx and math.abs(y - w.y) < w.hy and math.abs(z - w.z) < w.hz then
      if w.door == nil or not w.door.isOpen then return w end
    end
  end
  return nil
end

-- where a bullet (unit direction dx, dy, dz) went into the wall at (px, py, pz), which way that face looks, and the wall colour
function wallEntry(px, py, pz, dx, dy, dz)
  local w = wallBoxAt(px, py, pz)
  if w == nil then return nil end
  local x0, y0, z0 = px - dx * 0.4, py - dy * 0.4, pz - dz * 0.4
  local ex = math.abs(x0 - w.x) - w.hx
  local ey = math.abs(y0 - w.y) - w.hy
  local ez = math.abs(z0 - w.z) - w.hz
  local nx, ny, nz = 0, 0, 0
  local t
  if ex >= ey and ex >= ez then
    if math.abs(dx) < 0.0001 then return nil end
    if x0 > w.x then nx = 1 else nx = -1 end
    t = (w.x + nx * w.hx - x0) / dx
  elseif ey >= ez then
    if math.abs(dy) < 0.0001 then return nil end
    if y0 > w.y then ny = 1 else ny = -1 end
    t = (w.y + ny * w.hy - y0) / dy
  else
    if math.abs(dz) < 0.0001 then return nil end
    if z0 > w.z then nz = 1 else nz = -1 end
    t = (w.z + nz * w.hz - z0) / dz
  end
  if t < -0.05 or t > 0.5 then return nil end
  return x0 + dx * t, y0 + dy * t, z0 + dz * t, nx, ny, nz, w.r, w.g, w.b
end

-- tree trunks are put into a grid once, so a bullet only tests the few trunks near it
TGRID = {}
function buildTreeGrid()
  TGRID = {}
  for i = 1, #TREES do
    local t = TREES[i]
    local seen = {}
    for _, ox in ipairs({ -t[4], t[4] }) do
      for _, oz in ipairs({ -t[4], t[4] }) do
        local key = (math.floor((t[1] + ox) / 8) + 512) * 1024 + math.floor((t[2] + oz) / 8) + 512
        if not seen[key] then
          seen[key] = true
          local l = TGRID[key]
          if l == nil then
            l = {}
            TGRID[key] = l
          end
          l[#l + 1] = t
        end
      end
    end
  end
end

function treeAt(x, y, z)
  local l = TGRID[(math.floor(x / 8) + 512) * 1024 + math.floor(z / 8) + 512]
  if l == nil then return false end
  for i = 1, #l do
    local t = l[i]
    local dx, dz = x - t[1], z - t[2]
    if dx * dx + dz * dz < t[4] * t[4] and y > t[3] and y < t[3] + t[5] then return true end
  end
  return false
end

-- is the point inside a vehicle (a box turned by the vehicle's heading)?
function carAt(x, y, z)
  for i = 1, #nearCars do
    local c = nearCars[i]
    local dy = y - c.y
    if dy > -0.5 and dy < 1.3 then
      local dx, dz = x - c.x, z - c.z
      if math.abs(dx) < 4 and math.abs(dz) < 4 then
        local a = math.rad(c.ry or 0)
        local cs, sn = math.cos(a), math.sin(a)
        local lx = dx * cs - dz * sn
        local lz = dx * sn + dz * cs
        if math.abs(lx) < math.max(0.45, c.sx * 0.5) and math.abs(lz) < math.max(0.6, c.sz * 0.5) then return true end
      end
    end
  end
  return false
end

-- moves a bullet in small steps so it cannot jump through a thin wall; true if it hit a wall, a tree trunk or a vehicle (hitKind says which)
function moveBullet(b, dt)
  local dx, dy, dz = b.vx * dt, b.vy * dt, b.vz * dt
  local n = math.ceil(math.sqrt(dx * dx + dy * dy + dz * dz) / 0.2)
  if n < 1 then n = 1 end
  if n > 60 then n = 60 end
  local sx, sy, sz = dx / n, dy / n, dz / n
  local x, y, z = b.x, b.y, b.z
  for s = 1, n do
    x = x + sx
    y = y + sy
    z = z + sz
    local k = 0
    if pointInWall(x, y, z) then
      k = 1
    elseif treeAt(x, y, z) then
      k = 4
    elseif #nearCars > 0 and carAt(x, y, z) then
      k = 5
    end
    if k > 0 then
      hitKind = k
      b.x, b.y, b.z = x, y, z
      return true
    end
  end
  b.x, b.y, b.z = x, y, z
  return false
end

-- ===== exact tests of a line against the wall boxes (a thin wall can never be jumped over) =====
stampN = 0

-- where (0 to 1) the line from (x0, y0, z0) along (dx, dy, dz) enters the box of one wall, or nil
function slabT(w, x0, y0, z0, dx, dy, dz)
  if w.door ~= nil and w.door.isOpen then return nil end
  local t0, t1 = 0, 1
  local lo, hi = w.x - w.hx, w.x + w.hx
  if dx == 0 then
    if x0 < lo or x0 > hi then return nil end
  else
    local a, b = (lo - x0) / dx, (hi - x0) / dx
    if a > b then a, b = b, a end
    if a > t0 then t0 = a end
    if b < t1 then t1 = b end
    if t0 > t1 then return nil end
  end
  lo, hi = w.y - w.hy, w.y + w.hy
  if dy == 0 then
    if y0 < lo or y0 > hi then return nil end
  else
    local a, b = (lo - y0) / dy, (hi - y0) / dy
    if a > b then a, b = b, a end
    if a > t0 then t0 = a end
    if b < t1 then t1 = b end
    if t0 > t1 then return nil end
  end
  lo, hi = w.z - w.hz, w.z + w.hz
  if dz == 0 then
    if z0 < lo or z0 > hi then return nil end
  else
    local a, b = (lo - z0) / dz, (hi - z0) / dz
    if a > b then a, b = b, a end
    if a > t0 then t0 = a end
    if b < t1 then t1 = b end
    if t0 > t1 then return nil end
  end
  return t0
end

-- the first wall the line from (x0, y0, z0) to (x1, y1, z1) cuts: its t (0 to 1), or nil when the way is free.
-- It walks the grid cells along the line and tests every wall of those cells once.
function segWallT(x0, y0, z0, x1, y1, z1)
  local dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
  stampN = stampN + 1
  local cx, cz = math.floor(x0 / CELL), math.floor(z0 / CELL)
  local ex, ez = math.floor(x1 / CELL), math.floor(z1 / CELL)
  local stepX, stepZ = 1, 1
  local tMaxX, tMaxZ, tDX, tDZ = 1e9, 1e9, 1e9, 1e9
  if dx > 0 then
    tDX = CELL / dx
    tMaxX = ((cx + 1) * CELL - x0) / dx
  elseif dx < 0 then
    stepX = -1
    tDX = -CELL / dx
    tMaxX = (cx * CELL - x0) / dx
  end
  if dz > 0 then
    tDZ = CELL / dz
    tMaxZ = ((cz + 1) * CELL - z0) / dz
  elseif dz < 0 then
    stepZ = -1
    tDZ = -CELL / dz
    tMaxZ = (cz * CELL - z0) / dz
  end
  local best = nil
  for guard = 1, 400 do
    local c = grid[cx * 100003 + cz]
    if c ~= nil then
      for i = 1, #c do
        local w = c[i]
        if w.stamp ~= stampN then
          w.stamp = stampN
          local t = slabT(w, x0, y0, z0, dx, dy, dz)
          if t ~= nil and (best == nil or t < best) then best = t end
        end
      end
    end
    local tExit = tMaxX
    if tMaxZ < tExit then tExit = tMaxZ end
    if best ~= nil and best <= tExit then break end
    if cx == ex and cz == ez then break end
    if tMaxX < tMaxZ then
      cx = cx + stepX
      tMaxX = tMaxX + tDX
    else
      cz = cz + stepZ
      tMaxZ = tMaxZ + tDZ
    end
  end
  return best
end

-- true when no wall is between the two points (the first and last bit of the line are left out: the ends may touch a wall)
function lineClear(x0, y0, z0, x1, y1, z1)
  local dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
  -- a hill in the way stops the shot: look at the ground every 1.5 m along the line
  local steps = math.floor(math.sqrt(dx * dx + dz * dz) / 1.5)
  for i = 1, steps do
    local k = i / (steps + 1)
    if groundHeight(x0 + dx * k, z0 + dz * k) > y0 + dy * k then return false end
  end
  return segWallT(x0 + dx * 0.03, y0 + dy * 0.03, z0 + dz * 0.03, x1 - dx * 0.03, y1 - dy * 0.03, z1 - dz * 0.03) == nil
end

-- the third person camera like PUBG: when a wall (or a floor, a ceiling) is behind you, the camera comes closer to you instead of going
-- through the wall, so inside a house the camera stays inside. It goes back slowly when the way is free.
camWant = 3.6
camNow = 3.6
camHold = 0
function updateCameraArm(dt)
  self.lookX = camera.fx or 0      -- the enemies read where you look, to play their sounds in the left or the right ear
  self.lookZ = camera.fz or -1
  if camera.firstPerson or self.car ~= nil or camera.fx == nil then
    camNow = camWant
    return
  end
  local fx, fy, fz = camera.fx, camera.fy, camera.fz
  local fl = math.sqrt(fx * fx + fy * fy + fz * fz) + 0.0001
  local hl = math.sqrt(fx * fx + fz * fz)
  if hl < 0.001 then return end
  local hx, hz = fx / hl, fz / hl
  -- the pivot of the camera: above and to the right of the player (like the renderer does it)
  local px = self.x - hz * 0.65
  local pz = self.z + hx * 0.65
  local py = self.y + 0.3 * self.sy + 0.15 + (camera.lift or 0)
  local bx = -fx / fl * camWant
  local by = -fy / fl * camWant
  local bz = -fz / fl * camWant
  -- five parallel rays (the middle, left, right, up, down) so that a wall corner or a door frame does not make the camera flicker
  local rxx, rzz = -hz, hx
  local tmin = nil
  for k = 1, 5 do
    local ox, oy, oz = 0, 0, 0
    if k == 2 then ox, oz = rxx * 0.25, rzz * 0.25
    elseif k == 3 then ox, oz = -rxx * 0.25, -rzz * 0.25
    elseif k == 4 then oy = 0.2
    elseif k == 5 then oy = -0.2 end
    local t = segWallT(px + ox, py + oy, pz + oz, px + ox + bx, py + oy + by, pz + oz + bz)
    if t ~= nil and (tmin == nil or t < tmin) then tmin = t end
  end
  local free = camWant
  if tmin ~= nil then free = math.max(0.35, camWant * tmin - 0.3) end
  if free < camNow then
    -- a wall is behind you: the camera comes in quickly (but smoothly), and stays in for a while
    camNow = camNow + (free - camNow) * math.min(1, 14 * dt)
    camHold = 0.5
  else
    -- the way is free: only after half a second the camera goes back out, slowly (no flicker at doors and corners)
    camHold = camHold - dt
    if camHold <= 0 then camNow = math.min(free, camNow + 3 * dt) end
  end
  if math.abs(camNow - (camera.dist or 0)) > 0.02 then camera.dist = camNow end
end

-- damage by body part: h = height of the hit above the middle of the body, lat = how far from the body's centre line
function zoneMul(h, lat)
  if h > 0.55 then return 2.5, "head" end
  if h < -0.05 then return 0.6, "leg" end
  if lat > 0.25 then return 0.75, "arm" end
  if h > 0.25 then return 1.0, "chest" end
  return 0.9, "stomach"
end

-- walks along the camera's line of sight to the first thing it meets
function aimPoint(fx, fy, fz)
  local cx, cy, cz = camera.x, camera.y, camera.z
  -- start the walk where the line of sight passes the player: what lies between the camera and the player
  -- (the ground behind you, a wall, a tree) must not catch it
  local d = (self.x - cx) * fx + (self.y - cy) * fy + (self.z - cz) * fz + 0.5
  if d < 1 then d = 1 end
  while d < 500 do
    local x, y, z = cx + fx * d, cy + fy * d, cz + fz * d
    if pointInWall(x, y, z) or treeAt(x, y, z) then return x, y, z end
    local g = groundHeight(x, z)
    if g ~= nil and y < g then return x, y, z end
    for k = 1, NBOTS do
      local e = bots[k]
      if e ~= nil and not e.dead and e.hp > 0 then
        local dx, dz = x - e.x, z - e.z
        local ar2, ah = 0.5, 1
        if e.swim then ar2 = 2.0; ah = 1.6 end
        if dx * dx + dz * dz < ar2 and math.abs(y - e.y) < ah then return x, y, z end
      end
    end
    if d < 60 then d = d + 1 elseif d < 150 then d = d + 1.5 else d = d + 3 end
  end
  return cx + fx * 500, cy + fy * 500, cz + fz * 500
end

-- where the crosshair points, with a gentle snap onto an enemy that is almost in line
function aimDir(assist)
  local yaw = math.rad(input.yaw)
  local p = math.rad(camera.pitch)
  local fx = -math.cos(p) * math.sin(yaw)
  local fy = -math.sin(p)
  local fz = -math.cos(p) * math.cos(yaw)
  -- the real direction the camera looks (from the screen's own view matrix), so the shot goes exactly where the crosshair is
  local cl = 0
  if camera.fx ~= nil then cl = camera.fx * camera.fx + camera.fy * camera.fy + camera.fz * camera.fz end
  if cl > 0.9 then
    fx, fy, fz = camera.fx / math.sqrt(cl), camera.fy / math.sqrt(cl), camera.fz / math.sqrt(cl)
  end
  -- the bullet starts ON the camera's line of sight (just in front of the player) and flies along it,
  -- so it always goes exactly where the crosshair points, at any distance and any angle
  local ox, oy, oz = self.x + fx * 1.3, self.y + 0.5 + fy * 1.3, self.z + fz * 1.3
  if camera.x ~= nil then
    local cx, cy, cz = camera.x, camera.y, camera.z
    local d = (self.x - cx) * fx + (self.y + 0.5 - cy) * fy + (self.z - cz) * fz + 1.2
    if d < 0.8 then d = 0.8 end
    local px, py, pz = cx + fx * d, cy + fy * d, cz + fz * d
    -- not through a wall: only use that start when nothing solid lies between the player and it
    local gp = groundHeight(px, pz)
    if lineClear(self.x, self.y + 0.5, self.z, px, py, pz) and not pointInWall(px, py, pz) and (gp == nil or py > gp + 0.1) then ox, oy, oz = px, py, pz end
  end
  local best = nil
  local bd = 0.993
  local range = 45
  if carObj ~= nil then
    bd = 0.975      -- from a vehicle: a wider snap, farther away
    range = 80
  end
  if assist == false then bd = 2 end
  for k = 1, NBOTS do
    local e = bots[k]
    if e ~= nil and not e.dead and e.hp > 0 then
      local dx, dy, dz = e.x - self.x, e.y - self.y, e.z - self.z
      local d = math.sqrt(dx * dx + dy * dy + dz * dz)
      if d > 0.5 and d < range then
        local dot = (dx * fx + dy * fy + dz * fz) / d
        if dot > bd and (carObj == nil or lineClear(ox, oy, oz, e.x, e.y + 0.25, e.z)) then
          bd = dot
          best = e
        end
      end
    end
  end
  if best ~= nil then
    -- the snap points at the upper body (chest), not at the belly
    local dx, dy, dz = best.x - ox, best.y + 0.25 - oy, best.z - oz
    local d = math.sqrt(dx * dx + dy * dy + dz * dz) + 0.001
    return dx / d, dy / d, dz / d, ox, oy, oz
  end
  return fx, fy, fz, ox, oy, oz
end

-- a flash at the muzzle for a moment
function muzzleFlash(x, y, z)
  local o = fxSpawn(x, y, z, 0.3, 0.3, 0.42, 1, 0.8, 0.3, 1)
  if o ~= nil then
    o.kind = "flash"
    o.life = 0.05
    o.emit = 1
    fx[#fx + 1] = o
  end
end

-- a small piece of the surface flying off (a tumbling cube); (nx, ny, nz) points away from the surface
function chunk(x, y, z, r, g, b, size, sp, up, life, nx, ny, nz)
  local k = size * (0.6 + math.random() * 0.8)
  local o = fxSpawn(x, y, z, k, k * (0.6 + math.random() * 0.8), k * (0.6 + math.random() * 0.8), r, g, b, 1, "cube")
  if o ~= nil then
    local a = math.random() * 6.28
    local s = sp * (0.4 + math.random() * 0.8)
    o.kind = "chunk"
    o.vx = math.cos(a) * s * 0.6 + (nx or 0) * sp * 0.9
    o.vz = math.sin(a) * s * 0.6 + (nz or 0) * sp * 0.9
    o.vy = up * (0.4 + math.random() * 0.9) + (ny or 0) * sp * 0.9
    o.avx = (math.random() - 0.5) * 800
    o.avy = (math.random() - 0.5) * 800
    o.avz = (math.random() - 0.5) * 800
    o.life = life * (0.7 + math.random() * 0.6)
    o.emit = 0
    fx[#fx + 1] = o
  end
end

-- a hot spark: a thin bright streak that points along its flight
function streak(x, y, z, sp, life, nx, ny, nz, len)
  local o = fxSpawn(x, y, z, 0.03, 0.03, len or 0.3, 1, 0.7 + math.random() * 0.3, 0.25, 1, "cube")
  if o ~= nil then
    o.kind = "streak"
    o.vx = (nx or 0) * sp * 0.8 + (math.random() - 0.5) * sp
    o.vy = (ny or 0) * sp * 0.8 + (math.random() - 0.3) * sp * 0.7 + 1
    o.vz = (nz or 0) * sp * 0.8 + (math.random() - 0.5) * sp
    o.life = life * (0.7 + math.random() * 0.6)
    o.emit = 1
    fx[#fx + 1] = o
  end
end

-- a soft cloud (dust, smoke) that grows and fades
function puff(x, y, z, r, g, b, size, grow, life, op, vy, spread, wait)
  local o = fxSpawn(x, y, z, size, size, size, r, g, b, op)
  if o ~= nil then
    o.kind = "puff"
    o.grow = grow
    o.dur = life
    o.life = life
    o.op = op
    o.vx = (math.random() - 0.5) * (spread or 0.8)
    o.vy = vy
    o.vz = (math.random() - 0.5) * (spread or 0.8)
    o.emit = 0
    o.pattern = 21   -- a soft dust / smoke particle
    if wait ~= nil and wait > 0 then
      o.wait = wait
      o.opacity = 0
    end
    fx[#fx + 1] = o
  end
  return o
end

-- a mark that stays on the surface (a bullet hole, a scorch): a thin flat soft round disc turned to the surface (not a square)
function decal(x, y, z, nx, ny, nz, size, r, g, b, op, life)
  local ok, o = pcall(spawn, "sphere", x, y, z)
  if not ok then return end
  local t = 0.02
  if math.abs(nx) > 0.5 then
    o.sx = t
    o.sy = size
    o.sz = size
  elseif math.abs(nz) > 0.5 then
    o.sx = size
    o.sy = size
    o.sz = t
  else
    o.sx = size
    o.sy = t
    o.sz = size
    o.ry = math.random() * 90
  end
  o.r = r
  o.g = g
  o.b = b
  o.opacity = op
  o.pattern = 21      -- a soft round dot
  o.shadow = false
  o.collider = 0
  o.emit = 0
  o.life = life
  o.op = op
  decals[#decals + 1] = o
  if #decals > 70 then
    destroy(decals[1])
    table.remove(decals, 1)
  end
end

-- a soft round dark mark on the ground (not a square): a flat soft disc
function decalRound(x, y, z, size, r, g, b, op, life)
  local ok, o = pcall(spawn, "sphere", x, y, z)
  if not ok then return end
  o.sx = size
  o.sy = 0.06
  o.sz = size
  o.ry = math.random() * 360
  o.r = r
  o.g = g
  o.b = b
  o.opacity = op
  o.pattern = 21
  o.shadow = false
  o.collider = 0
  o.emit = 0
  o.life = life
  o.op = op
  decals[#decals + 1] = o
  if #decals > 70 then
    destroy(decals[1])
    table.remove(decals, 1)
  end
end

function updateDecals(dt)
  decalT = decalT + dt
  if decalT < 0.5 then return end
  local step = decalT
  decalT = 0
  for i = #decals, 1, -1 do
    local o = decals[i]
    o.life = o.life - step
    if o.life <= 0 then
      destroy(o)
      table.remove(decals, i)
    elseif o.life < 2 then
      o.opacity = o.op * o.life / 2
    end
  end
end

-- what a bullet does where it lands: 1 = wall / block, 2 = ground, 4 = tree, 5 = vehicle
-- (nx, ny, nz) = which way the surface looks; (wr, wg, wb) = the colour of the thing that was hit
function impactFx(x, y, z, kind, nx, ny, nz, wr, wg, wb)
  if kind == 2 then
    for i = 1, 6 do chunk(x, y + 0.05, z, 0.36 + math.random() * 0.1, 0.27, 0.17, 0.07, 2.5, 4, 0.8, 0, 1, 0) end
    puff(x, y + 0.1, z, 0.6, 0.5, 0.36, 0.35, 2.4, 0.9, 0.4, 0.9)
    puff(x, y + 0.1, z, 0.55, 0.46, 0.33, 0.25, 1.8, 0.7, 0.35, 0.6)
    decal(x, y + 0.03, z, 0, 1, 0, 0.32, 0.2, 0.15, 0.1, 0.75, 12)
  elseif kind == 4 then
    for i = 1, 5 do chunk(x, y, z, 0.62, 0.45, 0.25, 0.05, 3, 2.5, 0.7, nx, ny, nz) end
    for i = 1, 3 do chunk(x, y, z, 0.3, 0.55, 0.2, 0.06, 2, 1.5, 0.9, nx, ny, nz) end
    puff(x, y, z, 0.5, 0.4, 0.25, 0.25, 1.2, 0.5, 0.35, 0.4)
  elseif kind == 5 then
    local f = fxSpawn(x, y, z, 0.35, 0.35, 0.35, 1, 0.85, 0.4, 1)
    if f ~= nil then
      f.kind = "flash"
      f.life = 0.06
      f.emit = 1
      fx[#fx + 1] = f
    end
    for i = 1, 8 do streak(x, y, z, 6, 0.4, nx, ny, nz, 0.35) end
    puff(x, y, z, 0.3, 0.3, 0.32, 0.2, 1, 0.5, 0.35, 0.5)
  else
    -- a wall or block: dust and chips in the colour of the wall, hot sparks, a hole in the surface
    local r, g, b = wr or 0.7, wg or 0.7, wb or 0.7
    if nx == nil then nx, ny, nz = 0, 0, 0 end
    for i = 1, 5 do streak(x, y, z, 5, 0.35, nx, ny, nz, 0.28) end
    for i = 1, 4 do chunk(x, y, z, r * 0.9, g * 0.9, b * 0.9, 0.06, 3, 2.5, 0.7, nx, ny, nz) end
    puff(x + nx * 0.1, y + ny * 0.1, z + nz * 0.1, r * 0.8 + 0.15, g * 0.8 + 0.15, b * 0.8 + 0.15, 0.3, 1.8, 0.7, 0.4, 0.5)
    puff(x + nx * 0.1, y + ny * 0.1, z + nz * 0.1, r * 0.8 + 0.1, g * 0.8 + 0.1, b * 0.8 + 0.1, 0.2, 1.2, 0.5, 0.3, 0.3)
    if nx ~= 0 or ny ~= 0 or nz ~= 0 then
      decal(x + nx * 0.015, y + ny * 0.015, z + nz * 0.015, nx, ny, nz, 0.3, r * 0.5, g * 0.5, b * 0.5, 0.7, 14)
      decal(x + nx * 0.02, y + ny * 0.02, z + nz * 0.02, nx, ny, nz, 0.11, 0.03, 0.03, 0.03, 1, 14)
    end
  end
end

function shoot()
  mag = mag - 1
  storeAmmo()
  fireT = W.rate
  aimT = 0.7
  kick = 1
  playSound("shot", W.vol, W.pitch * (0.97 + math.random() * 0.06))
  local fx0, fy0, fz0, ox, oy, oz = aimDir(W.assist)
  muzzleFlash(ox, oy, oz)
  if mpOn then netShot(ox, oy, oz, fx0, fy0, fz0, W.rocket) end
  if W.rocket then
    launchRocket(fx0, fy0, fz0, ox, oy, oz)
    return
  end
  local sp = W.spread + bloom
  if legAmp > 1 then sp = sp * 1.6 end
  if aimLevel > 0 then sp = sp * 0.4 end
  if carObj ~= nil then sp = sp * 0.5 end   -- steadier from a seat
  for p = 1, W.pellets do
    local dx = fx0 + (math.random() - 0.5) * 2 * sp
    local dy = fy0 + (math.random() - 0.5) * 2 * sp
    local dz = fz0 + (math.random() - 0.5) * 2 * sp
    local l = math.sqrt(dx * dx + dy * dy + dz * dz)
    dx, dy, dz = dx / l, dy / l, dz / l
    local ok, b = pcall(spawn, "cube", ox, oy, oz)
    if ok then
      -- a thin bright streak along the flight direction (a tracer), not a ball
      b.sx = 0.035
      b.sy = 0.035
      b.sz = 2.2
      b.ry = math.deg(math.atan2(dx, dz))
      b.rx = -math.deg(math.asin(math.max(-1, math.min(1, dy))))
      b.r = 1
      b.g = 0.85
      b.b = 0.3
      b.emit = 1
      b.shadow = false
      b.vx = dx * W.speed
      b.vy = dy * W.speed
      b.vz = dz * W.speed
      b.life = W.life
      b.dmg = W.dmg
      b.o0x = ox
      b.o0y = oy
      b.o0z = oz
      b.near = W.near
      b.far = W.far
      b.minD = W.minD
      bullets[#bullets + 1] = b
    end
  end
  bloom = math.min(0.045, bloom + W.spread * 0.35 + 0.002)
  -- recoil: the view jumps up and wobbles a little
  local rk = 1
  if aimLevel > 0 then rk = 0.6 end
  local kickUp = W.recoil * rk * (0.7 + math.random() * 0.6)
  camera.pitch = camera.pitch - kickUp
  recoilAcc = math.min(25, recoilAcc + kickUp)
  sinceShot = 0
  lastPitch = camera.pitch
  camera.yaw = camera.yaw + (math.random() - 0.5) * W.recoil * rk * 0.7
end

-- where the line from (ox, oy, oz) to (ex, ey, ez) first goes under the ground (or under the water)
function crossAt(ox, oy, oz, ex, ey, ez, water)
  local t0, t1 = 0, 1
  for k = 1, 10 do
    local tm = (t0 + t1) / 2
    local mx, my, mz = ox + (ex - ox) * tm, oy + (ey - oy) * tm, oz + (ez - oz) * tm
    local g
    if water then g = waterHeight(mx, mz) else g = groundHeight(mx, mz) end
    if g ~= nil and my < g then t1 = tm else t0 = tm end
  end
  return ox + (ex - ox) * t1, oy + (ey - oy) * t1, oz + (ez - oz) * t1
end

-- ===== vehicles can be shot: the glass cracks and breaks, and with enough damage the vehicle blows up =====
-- the health of each vehicle
VEH_HP = { car = 1000, bike = 500, heli = 800, plane = 800, tank = 1900, boat = 1000 }
-- the shape of each vehicle in its own frame: half width, lowest, highest, front z, back z
VEH_BOX = {
  car = { 1.0, -0.6, 1.45, -2.1, 2.1 },
  bike = { 0.45, -0.4, 1.3, -1.1, 1.1 },
  heli = { 0.9, -0.4, 2.5, -1.7, 4.5 },
  plane = { 0.5, -0.5, 1.15, -4.0, 5.0 },
  tank = { 1.6, -0.7, 1.1, -2.8, 2.8 },
  boat = { 1.1, -0.4, 1.0, -2.6, 2.6 }
}
-- the glass of a vehicle: lowest, highest, half width (in the vehicle's own frame)
VEH_GLASS = { car = { 0.25, 1.4, 0.95 }, heli = { 0.25, 1.85, 0.85 }, plane = { 0.35, 1.1, 0.45 } }
vehFxT = 0
-- how strong a blast (a grenade, a tank shell, a vehicle exploding) is against vehicles: raise it for more damage
VEH_BLAST = 3.0

function vehKind(c)
  local k = c.kind
  if k == nil then k = "car" end
  return k
end

-- the point (x, y, z) in the vehicle's own frame (right, up, back) when it is inside the vehicle, else nil
function vehLocal(c, x, y, z)
  local bx = VEH_BOX[vehKind(c)]
  if bx == nil then return nil end
  local dx, dz = x - c.x, z - c.z
  local r = math.rad(c.ry)
  local cs, sn = math.cos(r), math.sin(r)
  local lx = dx * cs - dz * sn
  local lz = dx * sn + dz * cs
  local ly = y - c.y
  if math.abs(lx) <= bx[1] and ly >= bx[2] and ly <= bx[3] and lz >= bx[4] and lz <= bx[5] then
    return lx, ly, lz
  end
  return nil
end

function blowUp(c)
  if c.wrecked then return end
  c.wrecked = true
  c.vhp = 0
  c.smoking = false
  c.onFire = false
  c.burn = 30
  if carObj ~= nil and carObj.name == c.name then leaveCar(true) end
  local gl = find(c.name .. " glass")
  if gl ~= nil then gl.opacity = 0 end
  c.glassGone = true
  c.r = 0.05
  c.g = 0.05
  c.b = 0.05
  log("A " .. vehKind(c) .. " blew up!")
  if mpOn and not net.isHost then
    -- only the host tells the other phones about the blast of a vehicle (else every phone would tell it)
    mpNetBlast = true
    explode(c.x, c.y + 0.6, c.z, 11, 240, 130)
    mpNetBlast = false
  else
    explode(c.x, c.y + 0.6, c.z, 11, 240, 130)
  end
end

-- the glass pieces, the smoke and the sound of a hit on a vehicle: told to the other phones (1 glass cracks, 2 glass breaks, 3 tyre hit, 4 tyre bursts)
function mpVehFx(kind, px, py, pz, ux, uy, uz)
  if mpOn then net.send("VF," .. kind .. "," .. mpr2(px) .. "," .. mpr2(py) .. "," .. mpr2(pz) .. "," .. mpr2(ux) .. "," .. mpr2(uy) .. "," .. mpr2(uz)) end
end

function remoteVehFx(f)
  local kind = tonumber(f[1])
  local px, py, pz = tonumber(f[2]), tonumber(f[3]), tonumber(f[4])
  local ux, uy, uz = tonumber(f[5]) or 0, tonumber(f[6]) or 0, tonumber(f[7]) or 1
  if kind == nil or px == nil or py == nil or pz == nil then return end
  local hx, hz = px - self.x, pz - self.z
  local d = math.sqrt(hx * hx + hz * hz)
  if d > 150 then return end
  local vol = math.max(0.1, 1 - d / 120)
  if kind == 1 then
    for i = 1, 4 do chunk(px, py, pz, 0.7, 0.85, 0.95, 0.04, 2.5, 2, 0.7, -ux, -uy, -uz) end
    playSound("hit", 0.6 * vol, 1.8, panToMe(px, pz))
  elseif kind == 2 then
    for i = 1, 14 do chunk(px, py, pz, 0.7, 0.85, 0.95, 0.06, 3.5, 3, 1, -ux, -uy, -uz) end
    playSound("hit", 0.8 * vol, 2, panToMe(px, pz))
  elseif kind == 3 then
    puff(px, py, pz, 0.15, 0.15, 0.15, 0.25, 1.5, 0.5, 0.35, 0.6)
    playSound("hit", 0.5 * vol, 1.2, panToMe(px, pz))
  elseif kind == 4 then
    puff(px, py, pz, 0.15, 0.15, 0.15, 0.25, 1.5, 0.5, 0.35, 0.6)
    for k = 1, 5 do chunk(px, py, pz, 0.08, 0.08, 0.08, 0.06, 2.5, 2, 0.7, -ux, -uy, -uz) end
    playSound("hit", 0.9 * vol, 0.5, panToMe(px, pz))
  end
end

-- the state of the glass (0 whole, 1 cracked, 2 broken) as the host tells it: only goes up
function mpApplyGlass(c, hits)
  if hits <= (c.glassHits or 0) and not (hits >= 2 and not c.glassGone) then return end
  local gl = find(c.name .. " glass")
  if hits >= 2 then
    c.glassGone = true
    if gl ~= nil then gl.opacity = 0 end
  elseif hits == 1 and gl ~= nil then
    gl.opacity = 0.4
    gl.r = 0.85
    gl.g = 0.9
    gl.b = 0.95
  end
  if hits > (c.glassHits or 0) then c.glassHits = hits end
end

-- the tyres that are flat (a number: 1 = front left, 2 = front right, 4 = rear left, 8 = rear right)
function mpApplyTires(c, mask)
  for i = 1, 4 do
    if math.floor(mask / (2 ^ (i - 1))) % 2 == 1 and not c["flat" .. i] then
      c["flat" .. i] = true
      c.wheelsDirty = true
    end
  end
end

-- a hit on the glass or a tyre of a vehicle by a player on another phone (the host counts it)
function mpGlassHit(c)
  if c.glassGone then return end
  mpApplyGlass(c, math.min(2, (c.glassHits or 0) + 1))
  mpCarT = 0
end

function mpTireHit(c, i)
  if i == nil or i < 1 or i > 4 or c["flat" .. i] then return end
  local h = (c["tireHits" .. i] or 0) + 1
  c["tireHits" .. i] = h
  if h >= 3 then
    c["flat" .. i] = true
    c.wheelsDirty = true
  end
  mpCarT = 0
end

-- a wrecked vehicle as the host tells it (the same look as after blowUp, without a second blast)
function mpWreck(c)
  if c.wrecked then return end
  c.wrecked = true
  c.vhp = 0
  c.smoking = false
  c.onFire = false
  c.burn = 30
  if carObj ~= nil and carObj.name == c.name then leaveCar(true) end
  local gl = find(c.name .. " glass")
  if gl ~= nil then gl.opacity = 0 end
  c.glassGone = true
  c.r = 0.05
  c.g = 0.05
  c.b = 0.05
end

-- like PUBG: at 0 health the engine dies and catches fire and the vehicle explodes 5 seconds later (get out!);
-- a big blast (a grenade, a shell, another explosion) can still blow it up at once. Helicopters and planes blow up at once.
function hurtVehicle(c, dmg, big)
  if c.wrecked then return end
  local k = vehKind(c)
  local full = VEH_HP[k] or 900
  if c.vhp == nil then c.vhp = full end
  if mpOn and not net.isHost and not mpNetBlast then
    -- the host decides when a vehicle blows up: tell him what you did to it
    net.sendR("VH," .. string.gsub(tostring(c.name), ",", " ") .. "," .. mpr2(dmg) .. "," .. (big and 1 or 0))
  end
  c.vhp = c.vhp - dmg
  if c.vhp <= 0 then
    if big or k == "heli" or k == "plane" then
      if mpOn and not net.isHost then
        mpWreck(c)      -- here only the look of a wreck; the blast comes from the host
      else
        blowUp(c)
      end
    elseif not c.onFire then
      c.onFire = true
      c.fireT = 5
      c.engineOff = true
      c.smoking = false
      log("The engine is on fire! It explodes in 5 seconds - get out!")
    end
  elseif c.vhp < full * 0.35 and not c.smoking then
    c.smoking = true
    log("A " .. k .. " is smoking - it is almost gone!")
  end
end

-- a car tyre hit by a bullet: a few hits and it bursts (the car is slower, pulls to that side and shakes). Returns true when a tyre was hit.
function tireShot(c, lx, ly, lz, px, py, pz, ux, uy, uz)
  if c.wrecked or ly > 0.3 or math.abs(lx) < 0.7 then return false end
  local i
  if lz < 0 then
    if math.abs(lz + 1.35) > 0.55 then return false end
    if lx < 0 then i = 1 else i = 2 end
  else
    if math.abs(lz - 1.35) > 0.55 then return false end
    if lx < 0 then i = 3 else i = 4 end
  end
  if c["flat" .. i] then return true end
  local h = (c["tireHits" .. i] or 0) + 1
  c["tireHits" .. i] = h
  if mpOn and net.isHost then mpCarT = 0 end
  if mpOn and not net.isHost then net.sendR("VT," .. string.gsub(tostring(c.name), ",", " ") .. "," .. i) end      -- the host counts the hit too
  puff(px, py, pz, 0.15, 0.15, 0.15, 0.25, 1.5, 0.5, 0.35, 0.6)
  if h >= 3 then
    c["flat" .. i] = true
    c.wheelsDirty = true
    playSound("hit", 0.9, 0.5)
    for k = 1, 5 do chunk(px, py, pz, 0.08, 0.08, 0.08, 0.06, 2.5, 2, 0.7, -ux, -uy, -uz) end
    log("A tyre burst! The car is hard to drive")
    mpVehFx(4, px, py, pz, ux, uy, uz)
  else
    playSound("hit", 0.5, 1.2)
    mpVehFx(3, px, py, pz, ux, uy, uz)
  end
  return true
end

-- a bullet hit the glass: the first hit cracks it, the next one breaks it
function glassShot(c, lx, ly, px, py, pz, ux, uy, uz)
  local g = VEH_GLASS[vehKind(c)]
  if g == nil or c.glassGone then return end
  if ly < g[1] or ly > g[2] or math.abs(lx) > g[3] then return end
  local gl = find(c.name .. " glass")
  c.glassHits = (c.glassHits or 0) + 1
  if mpOn and net.isHost then mpCarT = 0 end
  if mpOn and not net.isHost then net.sendR("VG," .. string.gsub(tostring(c.name), ",", " ")) end      -- the host counts the hit too
  if c.glassHits < 2 then
    if gl ~= nil then
      gl.opacity = 0.4
      gl.r = 0.85
      gl.g = 0.9
      gl.b = 0.95
    end
    for i = 1, 4 do chunk(px, py, pz, 0.7, 0.85, 0.95, 0.04, 2.5, 2, 0.7, -ux, -uy, -uz) end
    playSound("hit", 0.6, 1.8)
    mpVehFx(1, px, py, pz, ux, uy, uz)
  else
    c.glassGone = true
    if gl ~= nil then gl.opacity = 0 end
    for i = 1, 14 do chunk(px, py, pz, 0.7, 0.85, 0.95, 0.06, 3.5, 3, 1, -ux, -uy, -uz) end
    playSound("hit", 0.8, 2)
    log("The glass broke")
    mpVehFx(2, px, py, pz, ux, uy, uz)
  end
end

-- the path of one bullet this frame against every vehicle; true when it hit one
function bulletVsVehicles(b, ox, oy, oz, dist)
  local ex, ey, ez = b.x - ox, b.y - oy, b.z - oz
  local len = math.sqrt(ex * ex + ey * ey + ez * ez)
  if len < 0.001 then return false end
  local ux, uy, uz = ex / len, ey / len, ez / len
  local steps = math.max(1, math.ceil(len / 0.5))
  local mx, mz = (ox + b.x) / 2, (oz + b.z) / 2
  local reach = len / 2 + 7
  for i = 1, #cars do
    local c = cars[i]
    if c ~= nil and not c.wrecked and not (carObj ~= nil and carObj.name == c.name) then
      local dx, dz = c.x - mx, c.z - mz
      if dx * dx + dz * dz < reach * reach then
        for k = 1, steps do
          local t = k / steps
          local px, py, pz = ox + ex * t, oy + ey * t, oz + ez * t
          local lx, ly, lz = vehLocal(c, px, py, pz)
          if lx ~= nil then
            local dmg = (b.dmg or 25) * rangeMul(dist, b.near, b.far, b.minD)
            -- the damage zones like PUBG: the engine (the front of a car) 100%, the body 75%, the roof 50%
            local vk = vehKind(c)
            local mul = 0.75
            if ly > VEH_BOX[vk][3] - 0.25 then mul = 0.5 end
            if vk == "car" and lz < -1.0 and ly < 0.45 then mul = 1.0 end
            if vk == "tank" then mul = 0.5 end    -- armour
            dmg = dmg * mul
            impactFx(px, py, pz, 5, -ux, -uy, -uz)
            local tire = false
            if vehKind(c) == "car" then tire = tireShot(c, lx, ly, lz, px, py, pz, ux, uy, uz) end
            if tire then dmg = dmg * 0.4 else glassShot(c, lx, ly, px, py, pz, ux, uy, uz) end
            hurtVehicle(c, dmg)
            return true
          end
        end
      end
    end
  end
  return false
end

-- fire and black smoke from a wreck, a burning vehicle (it explodes after its 5 seconds) and a vehicle that is nearly gone
function updateWrecks(dt)
  -- the damage that enemy bullets did to the vehicles (the enemies write it into pendDmg)
  for i = 1, #cars do
    local c = cars[i]
    if c ~= nil and (c.pendDmg or 0) > 0 then
      local pd = c.pendDmg
      c.pendDmg = 0
      if not c.wrecked then hurtVehicle(c, pd) end
    end
  end
  for i = 1, #cars do
    local c = cars[i]
    if c ~= nil and c.onFire and not c.wrecked then
      c.fireT = (c.fireT or 5) - dt
      if c.fireT <= 0 and not (mpOn and not net.isHost) then blowUp(c) end      -- on the other phones the host says when it blows
    end
  end
  vehFxT = vehFxT - dt
  if vehFxT > 0 then return end
  vehFxT = 0.14
  for i = 1, #cars do
    local c = cars[i]
    if c ~= nil then
      local dx, dz = c.x - self.x, c.z - self.z
      if dx * dx + dz * dz < 14400 then
        if c.wrecked and (c.burn or 0) > 0 then
          c.burn = c.burn - 0.14
          local f = puff(c.x + (math.random() - 0.5) * 1.6, c.y + 0.5, c.z + (math.random() - 0.5) * 1.6, 1, 0.45 + math.random() * 0.25, 0.08, 0.9, 1.6, 0.6, 0.6, 2.2, 0.5)
          if f ~= nil then f.emit = 0.8 end
          puff(c.x + (math.random() - 0.5) * 1.6, c.y + 1.1, c.z + (math.random() - 0.5) * 1.6, 0.07, 0.07, 0.07, 1.2, 2.4, 1.8, 0.5, 2.5, 0.8)
        elseif c.onFire and not c.wrecked then
          local f = puff(c.x + (math.random() - 0.5) * 1.0, c.y + 0.7, c.z + (math.random() - 0.5) * 1.0, 1, 0.4 + math.random() * 0.25, 0.08, 0.7, 1.4, 0.5, 0.6, 2, 0.4)
          if f ~= nil then f.emit = 0.8 end
          puff(c.x + (math.random() - 0.5) * 1.0, c.y + 1.1, c.z + (math.random() - 0.5) * 1.0, 0.08, 0.08, 0.08, 1, 2.2, 1.6, 0.5, 2.4, 0.7)
        elseif c.smoking and not c.wrecked then
          puff(c.x + (math.random() - 0.5) * 0.8, c.y + 0.9, c.z + (math.random() - 0.5) * 0.8, 0.18, 0.18, 0.18, 0.7, 2, 1.4, 0.4, 1.8, 0.4)
        end
      end
    end
  end
end

function updateBullets(dt)
  for i = #bullets, 1, -1 do
    local b = bullets[i]
    local ox, oy, oz = b.x, b.y, b.z
    local hit = moveBullet(b, dt)
    b.life = b.life - dt
    local gh = groundHeight(b.x, b.z)
    local low = b.y < gh - 0.1
    local wy = waterHeight(b.x, b.z)
    local wet = wy ~= nil and b.y < wy
    local tx, ty, tz = b.x - (b.o0x or b.x), b.y - (b.o0y or b.y), b.z - (b.o0z or b.z)
    local dist = math.sqrt(tx * tx + ty * ty + tz * tz)
    local gone = b.life <= 0 or hit or low or wet or (b.far ~= nil and dist > b.far)
    local botHit = false
    -- enemies are tested on the path of this frame FIRST: a bullet that hits a wall, the ground or the end of its range
    -- in the same frame must still hit the enemy it passed on the way
    do
      local ex, ez = b.x - ox, b.z - oz
      local seg2 = ex * ex + ez * ez + 0.0001
      for k = 1, NBOTS do
        local e = bots[k]
        if e ~= nil and not e.dead and e.hp > 0 and not (teamMode() and e.team == myTeam()) then
          -- closest point of this frame's path to the enemy (a fast bullet must not skip over it)
          local t = ((e.x - ox) * ex + (e.z - oz) * ez) / seg2
          if t < 0 then t = 0 elseif t > 1 then t = 1 end
          local dx, dz = e.x - (ox + ex * t), e.z - (oz + ez * t)
          local dy = e.y - (oy + (b.y - oy) * t)
          -- a swimmer lies on the water and only a sliver of him shows: his hit area is bigger (bullets that go into the water next to him count)
          local hr2, hh = 0.9, 1.1
          if e.swim then hr2 = 3.0; hh = 2.0 end
          if dx * dx + dz * dz < hr2 and math.abs(dy) < hh then
            local dmg = b.dmg or 25
            local hy = (oy + (b.y - oy) * t) - e.y
            if e.swim then hy = 0.3 end      -- a swimmer is hit in the body
            local mul, zone = zoneMul(hy, math.sqrt(dx * dx + dz * dz))
            local head = zone == "head"
            dmg = dmg * mul * rangeMul(dist, b.near, b.far, b.minD)
            -- an enemy with a helmet or a vest takes less (the head, the chest and the stomach)
            local red = 0
            if zone == "head" then red = e.redHead or 0 elseif zone == "chest" or zone == "stomach" then red = e.redBody or 0 end
            dmg = dmg * (1 - red)
            e.hp = e.hp - dmg
            e.lastAttacker = nil
            e.hitByPlayer = true
            e.lastRemote = nil
            if mpOn and not net.isHost then net.sendR("BH," .. k .. "," .. mpr2(dmg)) end      -- the soldiers are run by the host
            camera.hit = (head or e.hp <= 0) and 2 or 1
            playSound("hit", 0.7, head and 1.4 or 1)
            botHit = true
            local ds = ""
            if dist > 40 then ds = "  (" .. math.floor(dist) .. " m)" end
            if e.hp <= 0 then
              if head then feed("Headshot! Enemy down!  " .. countAlive() .. " left" .. ds) else feed("Enemy down!  " .. countAlive() .. " left" .. ds) end
            elseif head then
              log("Headshot!" .. ds)
            end
            break
          end
        end
      end
      if not botHit and mpOn then botHit = hitRemote(ox, oy, oz, b, ex, ez, seg2, dist) end
    end
    local vehHit = false
    if not botHit then vehHit = bulletVsVehicles(b, ox, oy, oz, dist) end
    if botHit or vehHit then gone = true end
    if botHit or vehHit then
      -- it hit an enemy or a vehicle: no mark on whatever lies behind
    elseif hit then
      local bl = math.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz) + 0.001
      local ux, uy, uz = b.vx / bl, b.vy / bl, b.vz / bl
      local done = false
      if hitKind == 1 then
        -- a wall: the exact spot on its face, the way the face looks, and its colour
        local hx, hy, hz, nx, ny, nz, wr, wg, wb = wallEntry(b.x, b.y, b.z, ux, uy, uz)
        if hx ~= nil then
          impactFx(hx, hy, hz, 1, nx, ny, nz, wr, wg, wb)
          done = true
        end
      end
      if not done then
        impactFx(b.x - ux * 0.3, b.y - uy * 0.3, b.z - uz * 0.3, hitKind, -ux, -uy, -uz)
      end
    elseif wet then
      -- the bullet flies several metres per frame: find the spot where it really crossed the water surface
      local sx0, sy0, sz0 = crossAt(ox, oy, oz, b.x, b.y, b.z, true)
      splash(sx0, waterHeight(sx0, sz0) or wy, sz0, 4)
    elseif low then
      -- ... and the spot where it really touched the ground (not where the step ended, which is further on)
      local gx, gy, gz = crossAt(ox, oy, oz, b.x, b.y, b.z, false)
      impactFx(gx, groundHeight(gx, gz), gz, 2, 0, 1, 0)
    end
    if gone then
      destroy(b)
      table.remove(bullets, i)
    end
  end
end

-- ===== stance: stand, crouch (CROUCH button), prone (PRONE button), and the RUN button =====
STANCE_SY = { [0] = 1.8, [1] = 1.2, [2] = 0.5 }   -- the height of the body: the camera and the hit box get lower

function updateStance(dt, moving, swimmingNow)
  skipJump = false
  if swimmingNow then
    stance = 0
    sprintOn = false
    autoRun = false
  else
    if input.buttonsPressed["Crouch"] then
      if stance == 1 then stance = 0 else stance = 1 end      -- a sprint goes on
    elseif input.buttonsPressed["Prone"] then
      if stance == 2 then stance = 0 else stance = 2 end      -- a sprint goes on
    elseif input.buttonsPressed["Run"] then
      if autoRun then
        autoRun = false          -- RUN again: the auto-run stops
        sprintOn = false
      else
        sprintOn = not sprintOn
        if sprintOn then
          log("Running - it stops when you stop. Drag the joystick into RUN and let go to run on its own")
        end
      end
    elseif input.jumpPressed and stance ~= 0 then
      stance = 0        -- JUMP while crouching or lying: you stand up
      skipJump = true
    end
    -- the joystick finger dragged into the RUN button: auto-run, you keep running forward even when you let go (like PUBG)
    if input.joyRun and not autoRun then
      autoRun = true
      sprintOn = true
      log("Auto-run: you keep running forward. Tap RUN to stop")
    end
    -- the RUN button is hidden: it shows while the joystick finger is held out (drag over it and let go = auto-run), and while auto-run is on (tap it to stop)
    if runBtn == nil then runBtn = find("Run") end
    if runBtn ~= nil then
      if input.joyFast or autoRun then runBtn.opacity = 1 else runBtn.opacity = 0 end
    end
    -- the joystick finger held out past the ring: a fast run while you hold it (further up = auto-run, above)
    if input.joyFast then
      sprintOn = true
      sprintIdle = 0
    end
    if sprintOn then
      if moving then sprintIdle = 0 else sprintIdle = sprintIdle + dt end
      if sprintIdle > 0.4 then
        sprintOn = false
        sprintIdle = 0
      end
    end
  end
  curSy = curSy + (STANCE_SY[stance] - curSy) * math.min(1, dt * 9)
  self.sy = curSy
end

-- the body in a crouch (the knees come forward) and lying on the stomach (the legs trail behind, the arms and the rifle point forward)
function applyStancePose(moving)
  if stance == 1 then
    local st = 0
    if moving then st = 6 * math.sin(walkT) end
    if P.shinL ~= nil then
      -- a real crouch: the thighs go forward, the knees bend, the feet stay under the body
      P.legL.swing = 55 + st
      P.legR.swing = 55 - st
      P.shinL.swing = -96 - st
      P.shinR.swing = -96 + st
    else
      P.legL.swing = 50 + st
      P.legR.swing = 50 - st
    end
  elseif stance == 2 then
    local st = 0
    if moving then st = 8 * math.sin(walkT * 0.7) end
    P.legL.swing = st
    P.legR.swing = -st
    if P.shinL ~= nil then P.shinL.swing = 0; P.shinR.swing = 0 end
    P.armL.swing = 150
    P.armR.swing = 150
    local g = 88 + (tiltS or 0) * 0.2
    for i = 1, #TILTED do
      local o = P[TILTED[i]]
      if o ~= nil then o.tilt = g end
    end
    if P.head ~= nil then P.head.tilt = 80 end
    if P.helm ~= nil then P.helm.tilt = 80 end
  end
  -- a punch: the right arm swings forward
  if unarmed and punchT > 0 and stance ~= 2 then
    P.armR.swing = (P.armR.swing or 14) + 75 * math.sin(math.pi * (1 - punchT / 0.28))
  end
  -- changing the weapon: the arms and the gun go down and come up again
  if swapK > 0 and stance ~= 2 then
    P.armL.swing = P.armL.swing - 55 * swapK
    P.armR.swing = P.armR.swing - 55 * swapK
    for i = 1, #TILTED do
      local o = P[TILTED[i]]
      if o ~= nil then o.tilt = (o.tilt or 0) - 75 * swapK end
    end
  end
end

-- ===== tank cannon =====
-- the direction the camera really looks
function camDir()
  local yaw = math.rad(input.yaw)
  local p = math.rad(camera.pitch)
  local fx = -math.cos(p) * math.sin(yaw)
  local fy = -math.sin(p)
  local fz = -math.cos(p) * math.cos(yaw)
  local cl = 0
  if camera.fx ~= nil then cl = camera.fx * camera.fx + camera.fy * camera.fy + camera.fz * camera.fz end
  if cl > 0.9 then
    local l = math.sqrt(cl)
    fx, fy, fz = camera.fx / l, camera.fy / l, camera.fz / l
  end
  return fx, fy, fz
end

-- the rocket launcher: a rocket flies slowly at first, then faster, with smoke and fire behind it, and blows up where it hits
function launchRocket(dx, dy, dz, ox, oy, oz)
  local ok, s = pcall(spawn, "cube", ox + dx * 0.9, oy + dy * 0.9, oz + dz * 0.9)
  if not ok then
    log("Too many objects - cannot fire")
    mag = mag + 1
    storeAmmo()
    return
  end
  s.sx = 0.12
  s.sy = 0.12
  s.sz = 0.75
  s.r = 0.3
  s.g = 0.34
  s.b = 0.26
  s.emit = 0.2
  s.shadow = false
  s.ry = math.deg(math.atan2(dx, dz))
  s.rx = -math.deg(math.asin(math.max(-1, math.min(1, dy))))
  s.spd = 35
  s.vx = dx * s.spd
  s.vy = dy * s.spd
  s.vz = dz * s.spd
  s.life = W.life
  s.rocket = true
  shells[#shells + 1] = s
  playSound("boom", 0.8, 1.7)
  -- the back blast: smoke and fire behind the launcher
  for i = 1, 6 do
    local bx = ox - dx * (0.6 + i * 0.35) + (math.random() - 0.5) * 0.5
    local by = oy - dy * (0.6 + i * 0.35) + (math.random() - 0.5) * 0.4
    local bz = oz - dz * (0.6 + i * 0.35) + (math.random() - 0.5) * 0.5
    puff(bx, by, bz, 0.8, 0.8, 0.8, 0.5, 2.2, 1.1, 0.5, 0.4, 0.3)
  end
  local fl = puff(ox - dx * 0.8, oy - dy * 0.8, oz - dz * 0.8, 1, 0.6, 0.15, 0.7, 1.5, 0.25, 0.8, 0, 0.1)
  if fl ~= nil then fl.emit = 1 end
  camera.pitch = camera.pitch - W.recoil
  recoilAcc = math.min(25, recoilAcc + W.recoil)
  sinceShot = 0
  lastPitch = camera.pitch
end

-- true when the point is inside a vehicle (not the one the player sits in)
function pointInVehicle(x, y, z)
  for i = 1, #cars do
    local c = cars[i]
    if c ~= nil and not (carObj ~= nil and carObj.name == c.name) then
      if vehLocal(c, x, y, z) ~= nil then return true end
    end
  end
  return false
end

function tankFire(dt)
  tankT = tankT - dt
  local c = carObj
  if c == nil then return end
  if input.buttonsPressed["Fire"] or input.buttons["Fire"] then
    if tankT > 0 then
      if input.buttonsPressed["Fire"] then log("The cannon is loading... " .. math.ceil(tankT) .. " s") end
      return
    end
    if c.mx == nil or c.aimx == nil then return end
    local ok, s = pcall(spawn, "sphere", c.mx, c.my, c.mz)
    if not ok then
      log("Too many objects - cannot fire")
      return
    end
    tankT = 2.5
    playSound("boom", 0.9, 1.4)
    muzzleFlash(c.mx, c.my, c.mz)
    s.sx = 0.28
    s.sy = 0.28
    s.sz = 0.5
    s.r = 1
    s.g = 0.75
    s.b = 0.25
    s.emit = 1
    s.shadow = false
    s.ry = math.deg(math.atan2(c.aimx, c.aimz))
    s.rx = -math.deg(math.asin(math.max(-1, math.min(1, c.aimy))))
    s.vx = c.aimx * 100
    s.vy = c.aimy * 100
    s.vz = c.aimz * 100
    s.life = 4
    shells[#shells + 1] = s
    if mpOn then
      net.sendR("K," .. mpr2(c.mx) .. "," .. mpr2(c.my) .. "," .. mpr2(c.mz) .. "," .. mpr2(c.aimx * 100) .. "," .. mpr2(c.aimy * 100) .. "," .. mpr2(c.aimz * 100))
    end
    c.recoil = 1
    camera.pitch = camera.pitch - 1.5
  end
end

function updateShells(dt)
  for i = #shells, 1, -1 do
    local s = shells[i]
    s.life = s.life - dt
    if s.rocket then
      -- a rocket speeds up (35 to 95 m/s) and leaves smoke and a flame
      s.spd = math.min(95, (s.spd or 35) + 60 * dt)
      local sp0 = math.sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz)
      if sp0 > 0.01 then
        local kk = s.spd / sp0
        s.vx = s.vx * kk
        s.vy = s.vy * kk - 0.4 * dt
        s.vz = s.vz * kk
      end
      s.trailT = (s.trailT or 0) - dt
      if s.trailT <= 0 then
        s.trailT = 0.03
        puff(s.x, s.y, s.z, 0.78, 0.78, 0.78, 0.35, 1.8, 1.0, 0.45, 0.2, 0.12)
        local fl = puff(s.x, s.y, s.z, 1, 0.55, 0.12, 0.3, 0.4, 0.12, 0.8, 0, 0.05)
        if fl ~= nil then fl.emit = 1 end
      end
    else
      s.vy = s.vy - 1.5 * dt
    end
    local dx, dy, dz = s.vx * dt, s.vy * dt, s.vz * dt
    local n = math.ceil(math.sqrt(dx * dx + dy * dy + dz * dz) / 0.5)
    if n < 1 then n = 1 end
    if n > 40 then n = 40 end
    local sx, sy, sz = dx / n, dy / n, dz / n
    local x, y, z = s.x, s.y, s.z
    local boom = false
    for k = 1, n do
      x, y, z = x + sx, y + sy, z + sz
      local g = groundHeight(x, z)
      local wy = waterHeight(x, z)
      if pointInWall(x, y, z) or treeAt(x, y, z) or (g ~= nil and y < g) or (wy ~= nil and y < wy) or (#nearCars > 0 and carAt(x, y, z)) or pointInVehicle(x, y, z) then
        boom = true
        break
      end
      for b = 1, NBOTS do
        local e = bots[b]
        if e ~= nil and not e.dead and e.hp > 0 then
          local ex, ez = x - e.x, z - e.z
          if ex * ex + ez * ez < 1.5 and math.abs(y - e.y) < 1.3 then boom = true end
        end
      end
      if boom then break end
    end
    s.x, s.y, s.z = x, y, z
    s.ry = math.deg(math.atan2(s.vx, s.vz))
    if boom or s.life <= 0 then
      if s.rocket then
        explode(x, y + 0.2, z, 9, 260, 70)
      else
        explode(x, y + 0.2, z, 8, 220, 60)
      end
      destroy(s)
      table.remove(shells, i)
    end
  end
end

-- ===== grenades =====
NADENAMES = { "grenade", "smoke grenade", "fire grenade", "flash grenade" }
nadeType = 1
smokes = 2
fires = 2
smokeList = {}
fireList = {}
flashes = 2
painkillers = 1
boost = 0
painT = 0
arm = { helmet = { lvl = 0, dur = 0 }, vest = { lvl = 0, dur = 0 }, boots = { lvl = 0, dur = 0 } }
flashT = 0
flashDur = 1
flashAmt = 1
flashQuad = nil

function nadeCount(t)
  if t == 2 then return smokes end
  if t == 3 then return fires end
  if t == 4 then return flashes end
  return grenades
end

function addNade(t, d)
  if t == 2 then smokes = smokes + d elseif t == 3 then fires = fires + d elseif t == 4 then flashes = flashes + d else grenades = grenades + d end
end

-- the NADE button: frag grenade, smoke grenade, fire grenade, flash grenade
function cycleNade()
  pickKind = "G"
  pickUntil = time + 3
  nadeType = nadeType % 4 + 1
  log("Throwing: " .. NADENAMES[nadeType] .. " (" .. nadeCount(nadeType) .. " left)")
  playSound("pin", 0.3, 1.5)
end

-- hold GRENADE to charge the throw (the longer you hold, the farther it goes, up to full power in 1.2 seconds), let go to throw it
nadeCharge = 0
nadeCharging = false
nadeStep = 0
NADEFUSE = { 5, 5, 0, 3 }     -- the fuse in seconds: frag, smoke, flash (the fire grenade bursts when it hits something)
nadeFuse = 0
nadeSec = -1

-- the line curve that shows where the grenade will fly and land while you hold the button
nadePath = nil
nadeMark = nil
nadeShown = false

function hideNadePath()
  if nadePath == nil or not nadeShown then return end
  nadeShown = false
  for i = 1, #nadePath do
    nadePath[i].y = -50
  end
  if nadeMark ~= nil then nadeMark.y = -50 end
end

-- the curve is a line made of short thin pieces, one after the other, plus a bigger dot where the grenade lands
function showNadePath(power)
  if nadePath == nil then
    nadePath = {}
    for i = 1, 44 do
      local ok, o = pcall(spawn, "cube", 0, -50, 0)
      if not ok then break end
      o.sx = 0.05
      o.sy = 0.05
      o.sz = 0.3
      o.r = 1
      o.g = 1
      o.b = 0.7
      o.emit = 1
      o.shadow = false
      o.collider = 0
      nadePath[i] = o
    end
    local ok2, m = pcall(spawn, "sphere", 0, -50, 0)
    if ok2 then
      m.sx = 0.4
      m.sy = 0.4
      m.sz = 0.4
      m.emit = 1
      m.shadow = false
      m.collider = 0
      nadeMark = m
    end
  end
  if #nadePath == 0 then return end
  nadeShown = true
  local fx0, fy0, fz0 = aimDir(false)
  local sp = 8 + 18 * power
  local x, y, z = self.x + fx0 * 0.9, self.y + 0.7, self.z + fz0 * 0.9
  local vx, vy, vz = fx0 * sp, fy0 * sp + 5, fz0 * sp
  local dtS = 0.07
  local n = 0
  local landed = false
  for step = 1, #nadePath do
    vy = vy - 15 * dtS
    local nx, ny, nz = x + vx * dtS, y + vy * dtS, z + vz * dtS
    local hit = false
    if pointInWall(nx, ny, nz) then
      hit = true
      nx, ny, nz = x, y, z
    else
      local gh = groundHeight(nx, nz)
      if ny < gh + 0.13 then
        ny = gh + 0.13
        hit = true
      end
    end
    local dx, dy, dz = nx - x, ny - y, nz - z
    local len = math.sqrt(dx * dx + dy * dy + dz * dz)
    if len > 0.01 then
      n = n + 1
      local o = nadePath[n]
      o.x = (x + nx) / 2
      o.y = (y + ny) / 2
      o.z = (z + nz) / 2
      o.sz = len
      o.ry = math.deg(math.atan2(dx, dz))
      o.rx = -math.deg(math.asin(math.max(-1, math.min(1, dy / len))))
    end
    x, y, z = nx, ny, nz
    if hit then
      landed = true
      break
    end
  end
  for i = n + 1, #nadePath do
    nadePath[i].y = -50
  end
  if nadeMark ~= nil then
    if landed then
      -- the landing spot, in the colour of the grenade
      nadeMark.x, nadeMark.y, nadeMark.z = x, y, z
      if nadeType == 2 then
        nadeMark.r = 0.8; nadeMark.g = 0.8; nadeMark.b = 0.85
      elseif nadeType == 3 then
        nadeMark.r = 1; nadeMark.g = 0.45; nadeMark.b = 0.1
      else
        nadeMark.r = 1; nadeMark.g = 0.2; nadeMark.b = 0.15
      end
    else
      nadeMark.y = -50
    end
  end
end

function nadeInput(dt)
  if self.dead or self.car ~= nil or swimming then
    nadeCharging = false
    hideNadePath()
    return
  end
  if input.buttonsPressed["Grenade"] and not nadeCharging then
    if nadeCount(nadeType) <= 0 then
      log("No " .. NADENAMES[nadeType] .. "s - press NADE to change")
      return
    end
    nadeCharging = true
    nadeCharge = 0.3
    nadeStep = 0
    nadeFuse = NADEFUSE[nadeType]
    nadeSec = -1
    playSound("pin", 0.8)
    log("The pin is out. Hold to throw farther (the fuse is running!), let go to throw")
  end
  if nadeCharging then
    aimT = 0.5
    if input.buttons["Grenade"] then
      nadeCharge = math.min(1, nadeCharge + dt / 1.2)
      -- the fuse runs while you hold it: let go in time (a smoke or frag grenade goes off in your hand when it runs out)
      if nadeFuse > 0 or NADEFUSE[nadeType] > 0 then
        nadeFuse = nadeFuse - dt
        if nadeFuse <= 0 then
          nadeCharging = false
          hideNadePath()
          addNade(nadeType, -1)
          if nadeType == 2 then
            smokeBurst(self.x, self.y + 0.3, self.z)
          elseif nadeType == 4 then
            flashBurst(self.x, self.y + 0.6, self.z)
          else
            explode(self.x, self.y, self.z)
          end
          log("It went off in your hand!")
          return
        end
      end
      local step = math.floor(nadeCharge * 4 + 0.001)
      local sec = math.ceil(math.max(0, nadeFuse))
      if step ~= nadeStep or sec ~= nadeSec then
        nadeStep = step
        nadeSec = sec
        local bar = ""
        for i = 1, 4 do
          if i <= step then bar = bar .. "#" else bar = bar .. "-" end
        end
        local fz = ""
        if NADEFUSE[nadeType] > 0 then fz = "   fuse " .. sec .. " s" end
        log("Throw power [" .. bar .. "]" .. fz)
      end
      showNadePath(nadeCharge)
    else
      nadeCharging = false
      hideNadePath()
      throwGrenade(nadeCharge)
    end
  end
end

function throwGrenade(power)
  power = power or 0.5
  local nt = nadeType
  if nadeCount(nt) <= 0 then
    log("No " .. NADENAMES[nt] .. "s - press NADE to change")
    return
  end
  if swimming then return end
  addNade(nt, -1)
  playSound("pin", 0.8)
  aimT = 0.5
  local fx0, fy0, fz0 = aimDir(false)
  local ok, g = pcall(spawn, "sphere", self.x + fx0 * 0.9, self.y + 0.7, self.z + fz0 * 0.9)
  if not ok then
    addNade(nt, 1)
    log("Too many objects - cannot throw")
    return
  end
  g.sx = 0.24
  g.sy = 0.24
  g.sz = 0.24
  if nt == 2 then
    g.r = 0.72
    g.g = 0.72
    g.b = 0.75
  elseif nt == 3 then
    g.r = 0.9
    g.g = 0.35
    g.b = 0.1
  elseif nt == 4 then
    g.r = 0.98
    g.g = 0.96
    g.b = 0.7
  else
    g.r = 0.22
    g.g = 0.32
    g.b = 0.14
  end
  g.shadow = false
  local sp = 8 + 18 * power          -- the throw speed: 8 m/s (short) to 26 m/s (far)
  g.vx = fx0 * sp
  g.vy = fy0 * sp + 5
  g.vz = fz0 * sp
  g.nk = nt
  if nt == 3 then g.fuse = 5 else g.fuse = math.max(0.3, nadeFuse) end   -- what is left of the fuse (throw it with 1 second left: it goes off as it lands)
  grenList[#grenList + 1] = g
  if mpOn then
    net.sendR("G," .. mpr2(g.x) .. "," .. mpr2(g.y) .. "," .. mpr2(g.z) .. "," .. mpr2(g.vx) .. "," .. mpr2(g.vy) .. "," .. mpr2(g.vz) .. "," .. nt .. "," .. mpr2(g.fuse))
  end
  if nt == 2 then
    log("Smoke grenade thrown (" .. smokes .. " left)")
  elseif nt == 3 then
    log("Fire grenade thrown (" .. fires .. " left) - it bursts where it lands")
  elseif nt == 4 then
    log("Flash grenade thrown (" .. flashes .. " left) - look away!")
  else
    log("Grenade thrown (" .. grenades .. " left) - it explodes in " .. math.ceil(g.fuse) .. " seconds")
  end
end

function updateGrenades(dt)
  for i = #grenList, 1, -1 do
    local g = grenList[i]
    g.fuse = g.fuse - dt
    g.vy = g.vy - 15 * dt
    local nx, ny, nz = g.x + g.vx * dt, g.y + g.vy * dt, g.z + g.vz * dt
    if pointInWall(nx, ny, nz) then
      -- bounce off a wall or a ceiling / floor
      if pointInWall(nx, g.y, g.z) then g.vx = -g.vx * 0.4; nx = g.x end
      if pointInWall(g.x, g.y, nz) then g.vz = -g.vz * 0.4; nz = g.z end
      if pointInWall(g.x, ny, g.z) then g.vy = -g.vy * 0.3; ny = g.y end
      if g.nk == 3 then g.fuse = 0 end       -- a fire grenade bursts when it hits something
    end
    local gh = groundHeight(nx, nz)
    if ny < gh + 0.13 then
      ny = gh + 0.13
      if g.vy < 0 then g.vy = -g.vy * 0.35 end
      g.vx = g.vx * 0.7
      g.vz = g.vz * 0.7
      if g.nk == 3 then g.fuse = 0 end
    end
    g.x, g.y, g.z = nx, ny, nz
    if g.fuse <= 0 then
      if g.nk == 2 then
        smokeBurst(g.x, g.y, g.z)
      elseif g.nk == 3 then
        fireBurst(g.x, g.y, g.z)
      elseif g.nk == 4 then
        flashBurst(g.x, g.y + 0.3, g.z)
      elseif not g.remote then
        explode(g.x, g.y, g.z)
      end
      destroy(g)
      table.remove(grenList, i)
    end
  end
end

-- a smoke grenade: it bursts where it is (in the air too) into a ring of smoke that spreads and slowly sinks to the ground,
-- and then keeps a wispy cloud (about 12 m wide, thick in the middle) for 26 seconds. Few puffs: many see-through puffs make the phone slow.
function smokeBurst(x, y, z)
  smokeList[#smokeList + 1] = { x = x, y = y + 0.3, z = z, t = 26, e = 0.5 }
  playSound("hit", 0.7, 0.5)
  local a0 = math.random() * 6.28
  for k = 1, 12 do
    local a = a0 + k / 12 * 6.28
    local r = 1.5 + math.random() * 2
    local o = puff(x + math.cos(a) * r, y + 0.3 + math.random() * 0.6, z + math.sin(a) * r, 0.82, 0.83, 0.86, 6 + math.random() * 2, 1.4, 8, 1, -0.5, 0.2)
    if o ~= nil then
      o.vx = math.cos(a) * 2.2
      o.vz = math.sin(a) * 2.2
    end
  end
end

function updateSmoke(dt)
  local bursts = self.botBursts      -- grenades that soldiers threw
  if bursts ~= nil then
    self.botBursts = nil
    for _, b in ipairs(bursts) do
      if b[1] == 2 then smokeBurst(b[2], b[3], b[4]) elseif b[1] == 3 then fireBurst(b[2], b[3], b[4]) else flashBurst(b[2], b[3], b[4]) end
    end
  end
  for i = #smokeList, 1, -1 do
    local c = smokeList[i]
    c.t = c.t - dt
    c.e = c.e - dt
    -- the cloud sinks to the ground (and stops on a floor or the roof of a building)
    local g = groundHeight(c.x, c.z)
    if c.y > g + 0.5 and not pointInWall(c.x, c.y - 0.7, c.z) then c.y = c.y - 0.7 * dt end
    if c.e <= 0 and c.t > 3 then
      c.e = 0.3
      -- one thick puff in the middle, and one around it
      puff(c.x + (math.random() - 0.5) * 3, c.y + math.random() * 1.5, c.z + (math.random() - 0.5) * 3, 0.8, 0.81, 0.84, 6 + math.random() * 2, 1.2, math.min(7, c.t), 1, 0.05, 0.3)
      -- the new puffs live only as long as the cloud has left, so everything is gone after 26 seconds
      puff(c.x + (math.random() - 0.5) * 9, c.y + math.random() * 2.2, c.z + (math.random() - 0.5) * 9, 0.86, 0.87, 0.9, 5 + math.random() * 2, 1.4, math.min(7, c.t), 1, 0.05, 0.5)
    end
    if c.t <= 0 then table.remove(smokeList, i) end
  end
end

-- a fire grenade: a pool of flames (about 3 m radius) for 10 seconds; whoever steps into it catches fire and keeps burning for 5 seconds
-- (also after he leaves the flames; water puts it out)
function fireBurst(x, y, z)
  fireList[#fireList + 1] = { x = x, y = y, z = z, t = 10, e = 0, d = 0.3 }
  playSound("boom", 0.6 * hear(x, z, 60), 1.4, panToMe(x, z))
  for k = 1, 10 do
    local fl = puff(x + (math.random() - 0.5) * 3, y + 0.3, z + (math.random() - 0.5) * 3, 1, 0.5, 0.1, 1.1, 1.0, 0.7, 0.8, 2.2, 0.8)
    if fl ~= nil then fl.emit = 1 end
  end
end

BURN_TIME = 5       -- seconds somebody burns after he stood in the flames
BURN_TICK = 3       -- damage every half second while he burns (6 per second)
burnTick = 0

-- everybody who caught fire burns for BURN_TIME seconds, also outside the flames; water puts it out
function updateBurning(dt)
  burnTick = burnTick - dt
  local tick = burnTick <= 0
  if tick then burnTick = 0.5 end
  for k = 1, NBOTS do
    local e = bots[k]
    if e ~= nil and (e.burnT or 0) > 0 then
      if e.dead or e.hp <= 0 or e.swim or e.inWater then
        e.burnT = 0
      else
        e.burnT = e.burnT - dt
        if tick then
          e.hp = e.hp - BURN_TICK
          if mpOn and not net.isHost then net.sendR("BH," .. k .. "," .. BURN_TICK) end
          e.lastAttacker = nil
          e.hitByPlayer = true
          e.lastRemote = nil
          if e.hp <= 0 then
            camera.hit = 2
            log("Enemy burned!  " .. countAlive() .. " left")
          end
          local fl = puff(e.x, e.y + 0.9, e.z, 1, 0.5, 0.1, 0.5, 0.6, 0.5, 0.7, 1.6, 0.2)
          if fl ~= nil then fl.emit = 0.9 end
        end
      end
    end
  end
  if (self.burnT or 0) > 0 then
    if self.dead or self.inWater then
      self.burnT = 0
    else
      self.burnT = self.burnT - dt
      if tick then
        self.hp = self.hp - BURN_TICK
        local fl = puff(self.x, self.y + 0.9, self.z, 1, 0.5, 0.1, 0.5, 0.6, 0.5, 0.7, 1.6, 0.2)
        if fl ~= nil then fl.emit = 0.9 end
        if self.burnT <= 0 then log("The fire on you went out") end
      end
    end
  end
end

function updateFires(dt)
  updateBurning(dt)
  for i = #fireList, 1, -1 do
    local f = fireList[i]
    f.t = f.t - dt
    f.e = f.e - dt
    f.d = f.d - dt
    if f.e <= 0 then
      f.e = 0.15
      for k = 1, 2 do
        local px = f.x + (math.random() - 0.5) * 6.4
        local pz = f.z + (math.random() - 0.5) * 6.4
        local fl = puff(px, groundHeight(px, pz) + 0.3, pz, 1, 0.42 + math.random() * 0.3, 0.08, 0.9, 0.8, 0.6, 0.7, 1.8, 0.3)
        if fl ~= nil then fl.emit = 0.9 end
      end
      puff(f.x + (math.random() - 0.5) * 3, f.y + 1.2, f.z + (math.random() - 0.5) * 3, 0.1, 0.1, 0.1, 1.2, 2, 1.8, 0.4, 2.2, 0.6)
    end
    if f.d <= 0 then
      f.d = 0.5
      -- every half second the fire hurts what stands in it (about 18 per second)
      for k = 1, NBOTS do
        local e = bots[k]
        if e ~= nil and not e.dead and e.hp > 0 then
          local dx, dz = e.x - f.x, e.z - f.z
          if dx * dx + dz * dz < 11 and math.abs(e.y - f.y) < 3 then
            e.hp = e.hp - 9
            if mpOn and not net.isHost then net.sendR("BH," .. k .. ",9") end
            e.lastAttacker = nil
            e.hitByPlayer = true
            e.lastRemote = nil
            e.burnT = BURN_TIME
            camera.hit = (e.hp <= 0) and 2 or 1
            if e.hp <= 0 then log("Enemy burned!  " .. countAlive() .. " left") end
          end
        end
      end
      local dx, dz = self.x - f.x, self.z - f.z
      if dx * dx + dz * dz < 11 and math.abs(self.y - f.y) < 3 and not self.dead and self.car == nil then
        self.hp = self.hp - 9
        if (self.burnT or 0) <= 0 then log("You caught fire! It burns for 5 seconds - get into the water to put it out") end
        self.burnT = BURN_TIME
        log("You are burning!  HP " .. math.max(0, math.floor(self.hp)))
      end
      for k = 1, #cars do
        local c = cars[k]
        if c ~= nil and not c.wrecked then
          local cx, cz = c.x - f.x, c.z - f.z
          if cx * cx + cz * cz < 14 then hurtVehicle(c, 25) end
        end
      end
    end
    if f.t <= 0 then table.remove(fireList, i) end
  end
end

-- a thick flame tongue shooting out of the blast (it turns along its flight)
function jet(x, y, z, dx, dy, dz, sp, life, thick, len, r, g, b)
  local o = fxSpawn(x, y, z, thick, thick, len, r, g, b, 1, "cube")
  if o ~= nil then
    o.kind = "streak"
    o.vx = dx * sp
    o.vy = dy * sp
    o.vz = dz * sp
    o.life = life
    o.emit = 1
    fx[#fx + 1] = o
  end
end

-- one fine straight spark line (white-yellow) shooting out of the blast
function spark(x, y, z, dx, dy, dz, sp, life, len, wait)
  local o = fxSpawn(x, y, z, 0.05, 0.05, len, 1, 1, 0.75, 1, "cube")
  if o ~= nil then
    o.kind = "fspark"
    if wait ~= nil and wait > 0 then
      o.wait = wait
      o.opacity = 0
    end
    o.vx = dx * sp
    o.vy = dy * sp
    o.vz = dz * sp
    o.len = len
    o.dur = life
    o.life = life
    o.ry = math.deg(math.atan2(dx, dz))
    o.rx = -math.deg(math.asin(dy))
    o.emit = 1
    fx[#fx + 1] = o
  end
end

-- one flat flame spike of the burst (it lies on the ground and shoots outward)
function blade(x, y, z, dx, dy, dz, len, w, th, life, wait)
  local o = fxSpawn(x, y, z, w, th, 0.4, 1, 0.95, 0.5, 0.95)   -- a long soft blob = a flame tongue
  if o ~= nil then
    o.kind = "blade"
    o.pattern = 20   -- a soft fire particle
    if wait ~= nil and wait > 0 then
      o.wait = wait
      o.opacity = 0
    end
    o.cx = x
    o.cy = y
    o.cz = z
    o.dx = dx
    o.dy = dy
    o.dz = dz
    o.big = len
    o.w = w
    o.th = th
    o.dur = life
    o.life = life
    o.age = 0
    o.ry = math.deg(math.atan2(dx, dz))
    o.rx = -math.deg(math.asin(dy))
    o.emit = 1
    fx[#fx + 1] = o
  end
end

-- The blast follows a real grenade (measured on two videos of the game, 10-15 pictures a second):
--   0.00 s  a bright yellow-white flash with ragged petals
--   0.07 s  a flat, spiky yellow burst with short white spark lines
--   0.1 s   a red-pink fire cloud, with a little brown dust on the ground
--   0.3 s   the cloud turns to dark charcoal smoke with red glows inside
--   0.8 s   dark smoke, a small orange ember at the top
--   1.5 s   the smoke is thin and light grey, and it fades out slowly until it is gone (about 2 s)
function blastFx(x, y, z)
  local gh = groundHeight(x, z) or y
  local by = math.max(y, gh) + 0.4
  -- 1. the flash: a small hot core with ragged petals of light around it
  local f = fxSpawn(x, by + 0.4, z, 1.0, 1.0, 1.0, 1, 0.97, 0.6, 1)
  if f ~= nil then
    f.kind = "billow"
    f.dur = 0.17
    f.life = 0.17
    f.age = 0
    f.s0 = 1.0
    f.big = 2.8
    f.flat = 0.85
    f.vx = 0
    f.vy = 0.6
    f.vz = 0
    f.emit = 1
    f.pattern = 20
    fx[#fx + 1] = f
  end
  for i = 1, 7 do
    local a = (i / 7) * 6.283 + (math.random() - 0.5) * 0.8
    local el = -0.1 + math.random() * 1.4
    local len = 1.6 + math.random() * 1.8
    if i % 2 == 0 then len = len * 0.65 end
    local w = 0.55 + math.random() * 0.4
    blade(x, by + 0.4, z, math.cos(a) * math.cos(el), math.sin(el), math.sin(a) * math.cos(el), len, w, w, 0.13 + math.random() * 0.06)
  end
  -- 2. the burst: flat flame tongues in every direction, and short white spark lines (only for a moment)
  for i = 1, 9 do
    local a = (i / 9) * 6.283 + (math.random() - 0.5) * 0.5
    local len = 1.8 + math.random() * 1.4
    if i % 3 == 0 then len = len * 0.6 end
    local el = math.random() * 0.4
    blade(x, by + math.random() * 0.3, z, math.cos(a) * math.cos(el), math.sin(el), math.sin(a) * math.cos(el), len, 0.4 + math.random() * 0.2, 0.3, 0.12 + math.random() * 0.1, 0.04)
  end
  for i = 1, 8 do
    local a = math.random() * 6.283
    local el = math.random() * 1.2
    spark(x, by + 0.2, z, math.cos(a) * math.cos(el), math.sin(el), math.sin(a) * math.cos(el), 12 + math.random() * 12, 0.07 + math.random() * 0.05, 0.5 + math.random() * 0.6, 0.04)
  end
  for i = 1, 4 do
    local a = math.random() * 6.283
    local el = 0.2 + math.random() * 1.0
    spark(x, by + 0.3, z, math.cos(a) * math.cos(el), math.sin(el), math.sin(a) * math.cos(el), 26 + math.random() * 10, 0.09 + math.random() * 0.05, 1.2 + math.random() * 0.8, 0.04)
  end
  -- 3. the red-pink fire cloud: lumpy, it comes right after the flash and darkens
  for i = 1, 4 do
    local a = math.random() * 6.283
    local o = fxSpawn(x + (math.random() - 0.5) * 1.4, by + math.random() * 0.9, z + (math.random() - 0.5) * 1.4, 1.4, 1.4, 1.4, 1, 0.7, 0.25, 1)
    if o ~= nil then
      o.kind = "billow"
      o.pink = true
      o.dur = 0.36 + math.random() * 0.2
      o.life = o.dur
      o.age = 0
      o.s0 = 1.3
      o.big = 2.6 + math.random() * 1.0
      o.flat = 0.9
      o.vx = math.cos(a) * 1.4
      o.vz = math.sin(a) * 1.4
      o.vy = 0.8
      o.emit = 1
      o.pattern = 20
      o.wait = 0.05
      o.opacity = 0
      fx[#fx + 1] = o
    end
  end
  for i = 1, 3 do
    local a = math.random() * 6.283
    local el = 0.9 + math.random() * 0.5
    blade(x, by, z, math.cos(a) * math.cos(el), math.sin(el), math.sin(a) * math.cos(el), 0.9 + math.random() * 0.9, 0.5, 0.5, 0.16, 0.1)
  end
  -- 4. THE SMOKE: dark charcoal with red glows at first, a big lumpy cloud that thins out and fades slowly (about 2 s)
  for i = 1, 8 do
    local a = math.random() * 6.283
    local r = math.random() * 2.2
    local o = fxSpawn(x + math.cos(a) * r, gh + 0.6 + math.random() * 1.8, z + math.sin(a) * r, 1.4, 1.4, 1.4, 0.9, 0.3, 0.3, 1)
    if o ~= nil then
      o.kind = "plume"
      o.pattern = 21   -- a soft smoke particle
      o.dur = 1.6 + math.random() * 0.8
      o.life = o.dur
      o.age = 0
      o.s0 = 1.4
      o.big = 3.2 + math.random() * 1.4
      o.flat = 0.7 + math.random() * 0.3
      o.asp = 0.7 + math.random() * 0.6
      o.ry = math.random() * 360
      o.vx = math.cos(a) * 1.6
      o.vz = math.sin(a) * 1.6
      o.vy = 0.5 + math.random() * 0.7
      o.op = 0.85
      o.emit = 0
      o.wait = 0.06 + math.random() * 0.14
      o.opacity = 0
      fx[#fx + 1] = o
    end
  end
  -- a little brown dust low on the ground (the earth)
  for i = 1, 3 do
    local t = math.random()
    local o = puff(x + (math.random() - 0.5) * 5, gh + 0.4 + math.random() * 0.6, z + (math.random() - 0.5) * 5,
      0.36 + 0.08 * t, 0.28 + 0.07 * t, 0.2 + 0.05 * t, 1.8, 1.4 + math.random() * 1.0, 0.6 + math.random() * 0.3, 0.7, 0.1 + math.random() * 0.3, 3, 0.07 + math.random() * 0.1)
    if o ~= nil then
      o.flat = 0.35 + math.random() * 0.4
      o.asp = 0.5 + math.random() * 1.3
      o.ry = math.random() * 360
    end
  end
  -- 5. a black scorch mark on the ground
  if math.abs(y - gh) < 3 then
    decalRound(x, gh + 0.04, z, 5.5, 0.1, 0.09, 0.08, 0.5, 40)
    decalRound(x, gh + 0.05, z, 3, 0.04, 0.035, 0.03, 0.85, 40)
  end
  -- 6. the view shakes when you are close
  local sdx, sdz = self.x - x, self.z - z
  local sd = math.sqrt(sdx * sdx + sdz * sdz)
  if sd < 30 then
    local k = 1 - sd / 30
    camera.pitch = camera.pitch - k * 7
    camera.yaw = camera.yaw + (math.random() - 0.5) * k * 8
  end
end

function explode(x, y, z, R, dmgB, dmgP, fromBot)
  R = R or 10
  dmgB = dmgB or 200
  dmgP = dmgP or 100
  -- the blast is told to the other phones: yours, and (on the host) the ones of the soldiers; one that came from another phone is not told again
  if mpOn and not mpNetBlast and (not fromBot or net.isHost) then net.sendR("X," .. mpr2(x) .. "," .. mpr2(y) .. "," .. mpr2(z) .. "," .. R .. "," .. dmgP .. "," .. (net.isHost and dmgB or 0)) end
  playSound("boom", hear(x, z, 150), 0.9 + math.random() * 0.2, panToMe(x, z))
  -- the vehicles near the blast take damage (full in the middle, less and less out to the edge)
  for i = 1, #cars do
    local c = cars[i]
    if c ~= nil and not c.wrecked and not (carObj ~= nil and carObj.name == c.name and carObj.kind == "tank") then
      local ddx, ddy, ddz = c.x - x, c.y - y, c.z - z
      local dd = math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz)
      dd = math.max(0, dd - 1.8)       -- a vehicle is big: the blast reaches its side, not only its middle
      if dd < R then
        local fall = 1
        if dd > 2.5 then fall = 1 - (dd - 2.5) / (R - 2.5) end
        local dm = dmgB * fall * VEH_BLAST
        if vehKind(c) == "tank" then dm = dm * 0.5 end    -- armour
        hurtVehicle(c, dm, true)
      end
    end
  end
  local hurtBots = (not fromBot) or (blastBy ~= nil and game ~= nil and game.mode ~= 1)
  for k = 1, (hurtBots and NBOTS or 0) do
    local e = bots[k]
    if e ~= nil and not e.dead and e.hp > 0 then
      local dx, dy, dz = e.x - x, e.y - y, e.z - z
      local d = math.sqrt(dx * dx + dy * dy + dz * dz)
      if d < R then
        -- full damage in the middle (about 2.5 m), then less and less out to the edge
        local fall = 1
        if d > 2.5 then fall = 1 - (d - 2.5) / (R - 2.5) end
        local dmg = dmgB * fall
        -- cover: a wall between the blast and the body (feet-high or head-high line) takes most of it
        if not (lineClear(x, y + 0.5, z, e.x, e.y, e.z) or lineClear(x, y + 0.5, z, e.x, e.y + 0.6, e.z)) then dmg = dmg * 0.25 end
        e.hp = e.hp - dmg
        if not fromBot then
          e.lastAttacker = nil
          e.hitByPlayer = true
          e.lastRemote = nil
          -- the soldiers are run by the host: what your blast does to them on your screen is told to the host (like a bullet)
          if mpOn and not net.isHost and not mpNetBlast then net.sendR("BH," .. k .. "," .. mpr2(dmg)) end
        elseif blastBy ~= nil and blastBy ~= e then
          e.lastAttacker = blastBy
          e.hitByPlayer = false
        end
        if not fromBot then camera.hit = (e.hp <= 0) and 2 or 1 end      -- only your own blast marks your aim
        if e.hp <= 0 then
          log("Enemy blown up!  " .. countAlive() .. " left")
        else
          log("Grenade hit an enemy  -" .. math.floor(dmg))
        end
      end
    end
  end
  local dx, dy, dz = self.x - x, self.y - y, self.z - z
  local d = math.sqrt(dx * dx + dy * dy + dz * dz)
  -- inside a tank the blast does not hurt you at all (the armour)
  if d < R and not self.dead and not (carObj ~= nil and carObj.kind == "tank") then
    local fall = 1
    if d > 2.5 then fall = 1 - (d - 2.5) / (R - 2.5) end
    local dmg = dmgP * fall
    if not lineClear(x, y + 0.5, z, self.x, self.y, self.z) then dmg = dmg * 0.25 end
    self.hp = self.hp - dmg
    if fromBot and blastBy ~= nil then self.lastBotHit = blastBy end
    log("The blast hit you!  HP " .. math.max(0, math.floor(self.hp)))
  end
  blastFx(x, y, z)
end

-- an enemy bullet hit a vehicle at (px, py, pz): the same damage zones, tyres and glass as for the player's own bullets
function botHitVehicle(c, px, py, pz, ux, uy, uz, dmg)
  if c.wrecked then return end
  local lx, ly, lz = vehLocal(c, px, py, pz)
  if lx == nil then
    if dmg > 0 then hurtVehicle(c, dmg * 0.75) end
    return
  end
  local vk = vehKind(c)
  local mul = 0.75
  if ly > VEH_BOX[vk][3] - 0.25 then mul = 0.5 end
  if vk == "car" and lz < -1.0 and ly < 0.45 then mul = 1.0 end
  if vk == "tank" then mul = 0.5 end
  dmg = dmg * mul
  impactFx(px, py, pz, 5, -ux, -uy, -uz)
  local tire = false
  if vk == "car" then tire = tireShot(c, lx, ly, lz, px, py, pz, ux, uy, uz) end
  if tire then dmg = dmg * 0.4 else glassShot(c, lx, ly, px, py, pz, ux, uy, uz) end
  if dmg > 0 then hurtVehicle(c, dmg) end
end

-- the enemies cannot call explode() or impactFx() from their own scripts: they leave a note on the player and it is done here
function processBotQueues()
  local q = self.blastQ
  if q ~= nil and q ~= "" then
    self.blastQ = ""
    for entry in string.gmatch(q, "([^;]+);") do
      local f = {}
      for v in string.gmatch(entry, "[^,]+") do f[#f + 1] = v end
      if #f >= 6 then
        blastBy = bots[tonumber(f[7] or "") or 0]      -- the soldier who threw or fired it (if the note tells), for the kill count
        explode(tonumber(f[1]), tonumber(f[2]), tonumber(f[3]), tonumber(f[4]), tonumber(f[5]), tonumber(f[6]), true)
        blastBy = nil
      end
    end
  end
  q = self.vehQ
  if q ~= nil and q ~= "" then
    self.vehQ = ""
    for nm, px, py, pz, ux, uy, uz, dm in string.gmatch(q, "([^,;]+),([^,;]+),([^,;]+),([^,;]+),([^,;]+),([^,;]+),([^,;]+),([^,;]+);") do
      for i = 1, #cars do
        local c = cars[i]
        if c ~= nil and c.name == nm then
          botHitVehicle(c, tonumber(px), tonumber(py), tonumber(pz), tonumber(ux), tonumber(uy), tonumber(uz), tonumber(dm))
          break
        end
      end
    end
  end
  q = self.impQ
  if q ~= nil and q ~= "" then
    self.impQ = ""
    local n = 0
    for k, x, y, z, nx, ny, nz in string.gmatch(q, "([^,;]+),([^,;]+),([^,;]+),([^,;]+),([^,;]+),([^,;]+),([^,;]+);") do
      n = n + 1
      if n > 14 then break end
      impactFx(tonumber(x), tonumber(y), tonumber(z), tonumber(k), tonumber(nx), tonumber(ny), tonumber(nz))
    end
  end
end

-- ===== watchtower stairs: the floor height under (x, z), or nil when there is no stair there =====
function stairAt(px, pz, feet)
  local best = nil
  local bd = 99
  for i = 1, #STAIRS do
    local st = STAIRS[i]
    if px >= st.x0 and px <= st.x1 and pz >= st.z0 and pz <= st.z1 then
      local k
      if st.dir == 1 then
        k = (pz - st.z0) / st.tread
      else
        k = (st.z1 - pz) / st.tread
      end
      if not st.smooth then k = math.ceil(k) end
      if k < 0 then k = 0 end
      if k > st.n then k = st.n end
      local f = st.base + k * st.rise
      local dd = math.abs(f - feet)
      if dd < bd then
        bd = dd
        best = f
      end
    end
  end
  return best
end

-- the floor height the feet can stand on here (the highest of the spots around the body that is within reach)
function stairFloor(x, z, feet)
  local best = stairAt(x, z, feet)
  local r = 0.4
  local a = stairAt(x + r, z, feet)
  if a ~= nil and (best == nil or a > best) then best = a end
  a = stairAt(x - r, z, feet)
  if a ~= nil and (best == nil or a > best) then best = a end
  a = stairAt(x, z + r, feet)
  if a ~= nil and (best == nil or a > best) then best = a end
  a = stairAt(x, z - r, feet)
  if a ~= nil and (best == nil or a > best) then best = a end
  return best
end

-- ===== the person: find the parts (they follow this body) and swing the arms and legs =====
walkT = 0
legAmp = 0

function findParts()
  local n = self.name
  P = {
    head = find(n .. " head"), helm = find(n .. " helm"), torso = find(n .. " torso"), pack = find(n .. " pack"),
    armL = find(n .. " armL"), armR = find(n .. " armR"), legL = find(n .. " legL"), legR = find(n .. " legR"), shinL = find(n .. " shinL"), shinR = find(n .. " shinR"),
    gun = find(n .. " gun"), g2 = find(n .. " g2"), g3 = find(n .. " g3"), g4 = find(n .. " g4"), g5 = find(n .. " g5"),
    g6 = find(n .. " g6"), g7 = find(n .. " g7"), handL = find(n .. " handL"), handR = find(n .. " handR"),
    s1 = find(n .. " s1"), s2 = find(n .. " s2"), s3 = find(n .. " s3"), s4 = find(n .. " s4"),
    vest = find(n .. " vest"), bootL = find(n .. " bootL"), bootR = find(n .. " bootR"), sg1 = find(n .. " sg1"), sg2 = find(n .. " sg2"), belt = find(n .. " belt"), pouch = find(n .. " pouch"),
    eyeL = find(n .. " eyeL"), eyeR = find(n .. " eyeR"), goggles = find(n .. " goggles"), sleeveL = find(n .. " sleeveL"), sleeveR = find(n .. " sleeveR")
  }
end

-- walking: legs and arms swing; aiming: arms come up with the rifle
-- the head follows where you look (up or down), and with the rifle up the arms and the rifle follow it too
TILTED = { "gun", "g2", "g3", "g4", "g5", "g6", "g7", "s1", "s2", "s3", "s4" }
function setTilt(t, aiming)
  if P.head ~= nil then P.head.tilt = t end
  if P.helm ~= nil then P.helm.tilt = t end
  local g = 0
  if aiming then g = t end
  for i = 1, #TILTED do
    local o = P[TILTED[i]]
    if o ~= nil then o.tilt = g end
  end
end

function walkPose(dt, moving, speed, aiming, pitch)
  if moving then walkT = walkT + dt * speed * 1.7 end
  local want = 0
  if moving then want = 38 end
  legAmp = legAmp + (want - legAmp) * math.min(1, dt * 8)
  local s = math.sin(walkT)
  P.legL.swing = legAmp * s
  P.legR.swing = -legAmp * s
  -- the knees bend a little while walking (the leg that swings forward folds its shin back)
  if P.shinL ~= nil then
    P.shinL.swing = -legAmp * 0.9 * math.max(0, 0.35 - s)
    P.shinR.swing = -legAmp * 0.9 * math.max(0, 0.35 + s)
  end
  local base = 66
  if aiming then base = 78 end
  if unarmed then base = 14 end    -- empty hands: the arms hang relaxed
  -- up (+) or down (-) where you look or aim
  if tiltS == nil then tiltS = 0 end
  local wp = 0
  if pitch ~= nil then wp = pitch end
  if wp > 70 then wp = 70 elseif wp < -70 then wp = -70 end
  tiltS = tiltS + (wp - tiltS) * math.min(1, dt * 10)
  local lift = 0
  if not unarmed then lift = tiltS end   -- walking or aiming: the arms follow where you look
  P.armL.swing = base + lift + legAmp * 0.12 * s
  P.armR.swing = base + lift - legAmp * 0.12 * s
  setTilt(tiltS, not unarmed)    -- the gun tips up / down too, also when walking
  if updateBackGun ~= nil then updateBackGun() end   -- (only the player has it)
end

-- lying down when shot: the body tips over backwards and sinks to the ground
function fallPose(t, groundY)
  local k = math.min(1, t / 0.6)
  self.rx = 84 * k
  self.y = groundY + 0.9 - 0.7 * k
  P.legL.swing = 0
  P.legR.swing = 0
  if P.shinL ~= nil then P.shinL.swing = 0; P.shinR.swing = 0 end
  P.armL.swing = 55 + 80 * k
  P.armR.swing = 55 + 80 * k
  setTilt(0, false)
end

function removeBody()
  for k, part in pairs(P) do
    if part ~= nil then destroy(part) end
  end
  destroy(self)
end

-- ===== first person: the rifle and arm stay in front of the camera =====
function setVm(on)
  for i = 1, #VM do
    local o = 0
    if on then
      -- with the guns in the bag only the hand and the sleeve are seen
      if (not unarmed) or i >= 3 then o = 1 end
    end
    if VM[i] ~= nil then VM[i].opacity = o end
  end
end

function placeVm(dt)
  -- the parts are measured from the camera (hud): x = right, y = up, -z = forward
  kick = math.max(0, kick - dt * 9)
  local dipTo = 0
  if reloadT > 0 then dipTo = 0.2 end
  vmDip = vmDip + (dipTo - vmDip) * math.min(1, dt * 10)
  local R, U, F = 0.2, -0.2 - vmDip, 0.55 - kick * 0.06
  if aimT > 0 then R = 0.15; U = -0.17 - vmDip end
  -- changing the weapon: the gun goes down (and a little to the side) and comes up again
  U = U - 0.55 * swapK
  R = R + 0.1 * swapK
  if unarmed then
    -- fists: the hand rests low, and goes forward when you punch
    local pk = 0
    if punchT > 0 then pk = math.sin(math.pi * (1 - punchT / 0.28)) end
    U = U - 0.1 + 0.1 * pk
    F = F - 0.05 + 0.45 * pk
    R = R - 0.06
  end
  if legAmp > 1 then
    R = R + math.sin(walkT) * 0.01 * (legAmp / 38)
    U = U + math.sin(walkT * 2) * 0.012 * (legAmp / 38)
  end
  local offs = { { 0, 0, 0 }, { 0, 0.005, 0.4 }, { 0.0, -0.09, 0.04 }, { 0.03, -0.11, -0.24 } }
  for i = 1, #VM do
    local p = VM[i]
    if p ~= nil then
      local o = offs[i]
      p.x = R + o[1]
      p.y = U + o[2]
      p.z = -(F + o[3])
      p.rx = kick * 4 - 30 * swapK
    end
  end
end

-- ===== water effects: ripples and splash drops (little see-through spheres) =====
function fxSpawn(x, y, z, sx, sy, sz, r, g, b, op, shape)
  if #fx >= 220 then return nil end
  local ok, o = pcall(spawn, shape or "sphere", x, y, z)
  if not ok then return nil end
  o.sx = sx
  o.sy = sy
  o.sz = sz
  o.r = r
  o.g = g
  o.b = b
  o.opacity = op
  o.shadow = false
  o.emit = 0.2
  return o
end

function ripple(x, y, z)
  local o = fxSpawn(x, y, z, 0.8, 0.02, 0.8, 0.8, 0.92, 1, 0.3)
  if o ~= nil then
    o.kind = "ripple"
    o.life = 0.9
    o.age = 0
    fx[#fx + 1] = o
  end
end

function splash(x, y, z, n)
  -- like PUBG: only soft rings on the water, no balls
  ripple(x, y + 0.03, z)
end

function bubble(x, y, z, surface)
  -- no bubbles
end

function updateFx(dt)
  for i = #fx, 1, -1 do
    local o = fx[i]
    local waiting = o.wait ~= nil and o.wait > 0
    if waiting then
      o.wait = o.wait - dt   -- not started yet (the dust follows the fire)
      o.opacity = 0
    else
      o.life = o.life - dt
    end
    if waiting then
      -- nothing to do yet
    elseif o.kind == "ripple" then
      o.age = o.age + dt
      local k = o.age / 0.9
      o.sx = 0.8 + k * 3.5
      o.sz = o.sx
      o.opacity = 0.3 * (1 - k)
    elseif o.kind == "bubble" then
      o.y = o.y + o.vy * dt
      o.x = o.x + math.sin(time * 5 + o.ph) * 0.25 * dt
      o.opacity = 0.6 * math.min(1, o.life / 0.5)
    elseif o.kind == "flash" then
      -- the muzzle flash just stays for its short life
    elseif o.kind == "spark" then
      o.vy = o.vy - 14 * dt
      o.x = o.x + o.vx * dt
      o.y = o.y + o.vy * dt
      o.z = o.z + o.vz * dt
      o.opacity = math.min(1, o.life / 0.3)
    elseif o.kind == "chunk" then
      if not o.rest then
        o.vy = o.vy - 14 * dt
        o.x = o.x + o.vx * dt
        o.y = o.y + o.vy * dt
        o.z = o.z + o.vz * dt
        o.rx = o.rx + o.avx * dt
        o.ry = o.ry + o.avy * dt
        o.rz = o.rz + o.avz * dt
        local gh = groundHeight(o.x, o.z)
        if gh ~= nil and o.y < gh + 0.04 and o.vy < 0 then
          o.y = gh + 0.04
          o.rest = true
        end
      end
      o.opacity = math.min(1, o.life / 0.3)
    elseif o.kind == "streak" then
      o.vy = o.vy - 14 * dt
      o.x = o.x + o.vx * dt
      o.y = o.y + o.vy * dt
      o.z = o.z + o.vz * dt
      local sp = math.sqrt(o.vx * o.vx + o.vy * o.vy + o.vz * o.vz) + 0.001
      o.ry = math.deg(math.atan2(o.vx, o.vz))
      o.rx = -math.deg(math.asin(math.max(-1, math.min(1, o.vy / sp))))
      o.opacity = math.min(1, o.life / 0.2)
    elseif o.kind == "fire" then
      o.age = o.age + dt
      local k = math.min(1, o.age / o.dur)
      o.y = o.y + o.vy * dt
      o.sx = o.s0 + (o.big - o.s0) * (1 - (1 - k) * (1 - k))
      o.sy = o.sx * (o.flat or 0.9)
      o.sz = o.sx
      o.r = 1 - 0.7 * k
      o.g = o.g0 * (1 - k) + 0.08 * k
      o.b = o.b0 * (1 - k) + 0.04 * k
      o.emit = 1 - k
      o.opacity = 0.95 * (1 - k * k)
    elseif o.kind == "fspark" then
      -- a fine hot line: it flies straight out, slows down, gets shorter and fades
      local drag = math.max(0, 1 - 2.2 * dt)
      o.vx = o.vx * drag
      o.vy = o.vy * drag
      o.vz = o.vz * drag
      o.x = o.x + o.vx * dt
      o.y = o.y + o.vy * dt
      o.z = o.z + o.vz * dt
      local k = math.max(0, o.life / o.dur)
      o.sz = o.len * (0.15 + 0.85 * k)
      o.sx = 0.05 * (0.3 + 0.7 * k)
      o.sy = o.sx
      o.g = 0.85 + 0.15 * k
      o.b = 0.3 + 0.45 * k
      o.opacity = 1
    elseif o.kind == "plume" then
      o.age = o.age + dt
      local k = math.min(1, o.age / o.dur)
      local drag = math.max(0, 1 - 1.5 * dt)
      o.vx = o.vx * drag
      o.vz = o.vz * drag
      o.vy = o.vy * math.max(0, 1 - 0.8 * dt)
      o.x = o.x + o.vx * dt
      o.y = o.y + o.vy * dt
      o.z = o.z + o.vz * dt
      local sz = o.s0 + (o.big - o.s0) * (1 - (1 - k) * (1 - k))
      o.sx = sz
      o.sy = sz * (o.flat or 0.9)
      o.sz = sz * (o.asp or 1)
      -- the shade: still hot and red-pink for a moment, then dark charcoal, then thinning to light grey
      if k < 0.18 then
        local t = k / 0.18
        o.r = 0.9 - 0.45 * t
        o.g = 0.3 - 0.1 * t
        o.b = 0.3 - 0.08 * t
      elseif k < 0.45 then
        local t = (k - 0.18) / 0.27
        o.r = 0.45 - 0.28 * t
        o.g = 0.2 - 0.04 * t
        o.b = 0.22 - 0.05 * t
      else
        local t = (k - 0.45) / 0.55
        o.r = 0.17 + 0.25 * t
        o.g = 0.16 + 0.26 * t
        o.b = 0.17 + 0.27 * t
      end
      -- it comes in quickly and goes out slowly (a smooth fade, no sudden end)
      o.opacity = o.op * math.min(1, o.age / 0.1) * (1 - k * k * k)
    elseif o.kind == "blade" then
      -- one spike of the star-shaped burst: it shoots out along the ground, gets thinner, goes from yellow-white to orange and fades
      o.age = o.age + dt
      local k = math.min(1, o.age / o.dur)
      local e = 1 - (1 - k) * (1 - k)
      local len = 0.4 + (o.big - 0.4) * e
      o.sz = len
      o.sx = o.w * (1 - 0.55 * k)
      o.sy = o.th * (1 - 0.5 * k)
      local d = len * 0.5 + 0.2
      o.x = o.cx + o.dx * d
      o.z = o.cz + o.dz * d
      o.y = o.cy + o.dy * d
      o.r = 1
      o.g = 0.95 - 0.4 * k
      o.b = 0.5 - 0.4 * k
      o.emit = 1
      o.opacity = 0.95 * (1 - k * k)
    elseif o.kind == "billow" then
      -- one blob of the fire ball: it flies out, slows down, swells, and goes from white-yellow to orange to dark red
      o.age = o.age + dt
      local k = math.min(1, o.age / o.dur)
      local drag = math.max(0, 1 - 3.2 * dt)
      o.vx = o.vx * drag
      o.vz = o.vz * drag
      o.vy = o.vy * drag + 0.9 * dt
      o.x = o.x + o.vx * dt
      o.y = o.y + o.vy * dt
      o.z = o.z + o.vz * dt
      local sz = o.s0 + (o.big - o.s0) * (1 - (1 - k) * (1 - k))
      o.sx = sz
      o.sy = sz * (o.flat or 0.85)
      o.sz = sz
      local ck = k
      if o.late ~= nil then ck = o.late + (1 - o.late) * k end
      if ck < 0.3 then
        local t = ck / 0.3
        o.r = 1
        o.g = 0.97 - 0.12 * t
        o.b = 0.6 - 0.3 * t
      elseif ck < 0.7 then
        local t = (ck - 0.3) / 0.4
        o.r = 1
        o.g = 0.85 - 0.3 * t
        o.b = 0.3 - 0.2 * t
      else
        local t = (ck - 0.7) / 0.3
        o.r = 1 - 0.4 * t
        o.g = 0.55 - 0.3 * t
        o.b = 0.1 - 0.05 * t
      end
      if o.pink then
        if k < 0.35 then
          local t = k / 0.35
          o.r = 1
          o.g = 0.75 - 0.47 * t
          o.b = 0.25 + 0.02 * t
        else
          local t = (k - 0.35) / 0.65
          o.r = 1 - 0.55 * t
          o.g = 0.28 - 0.16 * t
          o.b = 0.27 - 0.15 * t
        end
      end
      o.emit = 1 - k * 0.6
      o.opacity = 0.95 * (1 - k * k * k * k)
    elseif o.kind == "ring" then
      o.age = o.age + dt
      local k = math.min(1, o.age / o.dur)
      o.sx = o.s0 + k * o.big
      o.sz = o.sx
      o.opacity = o.op * (1 - k)
    elseif o.kind == "puff" then
      local drag = math.max(0, 1 - 1.4 * dt)
      o.vx = o.vx * drag
      o.vz = o.vz * drag
      if o.vdrag ~= nil then o.vy = o.vy * math.max(0, 1 - o.vdrag * dt) end
      o.x = o.x + o.vx * dt
      o.y = o.y + o.vy * dt
      o.z = o.z + o.vz * dt
      o.sx = o.sx + o.grow * dt
      o.sy = o.sx * (o.flat or 1)
      o.sz = o.sx * (o.asp or 1)
      o.opacity = o.op * math.min(1, o.life / (o.dur * 0.7))
    elseif o.kind == "smoke" then
      o.x = o.x + o.vx * dt
      o.y = o.y + o.vy * dt
      o.z = o.z + o.vz * dt
      o.sx = o.sx + 1.6 * dt
      o.sy = o.sx
      o.sz = o.sx
      o.opacity = 0.7 * math.min(1, o.life / 1)
    elseif o.kind == "blast" then
      o.age = o.age + dt
      local k = math.min(1, o.age / (o.dur or 0.3))
      o.sx = 3 + k * (o.big or 14)
      o.sy = o.sx
      o.sz = o.sx
      o.opacity = 0.95 * (1 - k)
    else
      o.vy = o.vy - 12 * dt
      o.x = o.x + o.vx * dt
      o.y = o.y + o.vy * dt
      o.z = o.z + o.vz * dt
      o.opacity = math.max(0, o.life / 0.8) * 0.8
    end
    if o.life <= 0 or (o.kind == "drop" and o.y < o.baseY - 0.1) or (o.kind == "bubble" and o.y >= o.surf) then
      destroy(o)
      table.remove(fx, i)
    end
  end
end

function update(dt)
  publishHud()
  if game ~= nil and (game.rev or 0) ~= (botRev or 0) then
    -- new soldiers dropped in (script random spawn in the object Game Rules): the list of all soldiers is the registry they sign in
    botRev = game.rev
    if game.reg ~= nil then
      bots = game.reg
      NBOTS = game.regN or #bots
    end
  end
  if input.joyTap or input.buttonsPressed["View"] then
    camera.firstPerson = not camera.firstPerson
  end
  -- vehicles close to the player (bullets test against these)
  nearCars = {}
  for i = 1, #cars do
    local c = cars[i]
    if math.abs(c.x - self.x) < 70 and math.abs(c.z - self.z) < 70 and c ~= carObj then nearCars[#nearCars + 1] = c end
  end
  updateBullets(dt)
  updateFx(dt)
  updateDecals(dt)
  updateGrenades(dt)
  updateShells(dt)
  updateWrecks(dt)
  processBotQueues()
  updateCameraArm(dt)
  updateMultiplayer(dt)
  self.team = myTeam()      -- the soldiers of the other team read this
  checkKillGoal()
  updateSmoke(dt)
  updateFires(dt)
  updateFlash(dt)
  if self.dead then
    if bagOpenState then setBag(false) end
    deadT = deadT + dt
    if camera.firstPerson then camera.firstPerson = false end
    if aimLevel > 0 then
      aimLevel = 0
      camera.fov = 50
    end
    fallPose(deadT, deadG or groundHeight(self.x, self.z))
    if livesLeft() > 0 and deadT > cfgv("reviveDelay", 6) then revivePlayer() end
    return
  end

  -- cars: DRIVE = driver seat, SEAT = passenger seats, JUMP = get out
  updateCarButtons()
  updateDoorButton(dt)
  updateDrops(dt)
  if input.buttonsPressed["Door"] and nearDoor ~= nil then nearDoor.toggle = (nearDoor.toggle or 0) + 1 end
  handleItems(dt)
  if input.buttonsPressed["Drive"] then
    if self.car == nil then
      local c = nearestCar()
      if c ~= nil then
        if c.mpOwner == 0 then
          -- only the host's sync holds it (nobody drives it): it is yours
          c.mpOwner = nil
          c.mpT = nil
          c.mpSnap = nil
        end
        if c.mpOwner ~= nil then
          enterCar(c, 2)
          log("Another player drives this vehicle: you sit beside him")
        else
          enterCar(c, 1)
        end
      else
        log("No car close enough - walk up to a car and tap DRIVE or SEAT")
      end
    elseif self.seat == 1 then
      leaveCar()
    elseif carObj ~= nil and carObj.mpOwner ~= nil and carObj.mpOwner ~= 0 then
      log("Another player drives this vehicle")
    else
      self.seat = 1
      log("Driver seat")
    end
  elseif input.buttonsPressed["Seat"] then
    if self.car == nil then
      local c = nearestCar()
      if c ~= nil then enterCar(c, 2) else log("No car close enough - walk up to a car and tap DRIVE or SEAT") end
    else
      self.seat = self.seat % (carObj.nseats or 4) + 1
      if self.seat == 1 and carObj.mpOwner ~= nil and carObj.mpOwner ~= 0 then self.seat = self.seat % (carObj.nseats or 4) + 1 end
      log("Now in the " .. seatName(self.seat))
    end
  elseif input.jumpPressed and self.car ~= nil then
    leaveCar()
  end
  if self.car ~= nil then
    if self.hp <= 0 then leaveCar(true) else carRide(dt) return end
  end

  -- on foot the 3rd person camera (and so the aim) is higher: raise this number for more, lower it for less (the 1st person eye stays as it is)
  if camera.firstPerson then camera.lift = 0 else camera.lift = 0.9 end
  -- move
  local mx, mz = 0, 0
  if input.joyActive then
    mx, mz = input.joyMoveX, input.joyMoveZ
  elseif autoRun then
    -- auto-run: straight ahead (where the camera looks) until you stop it
    local ay = math.rad(input.yaw)
    mx = -math.sin(ay)
    mz = -math.cos(ay)
  end
  local len = math.sqrt(mx * mx + mz * mz)
  if len > 1 then
    mx = mx / len
    mz = mz / len
  end
  -- water deeper than a metre: you swim on the surface (no jumping, no shooting)
  local wy = self.waterY
  local ground = groundHeight(self.x, self.z)
  local depth = 0
  if wy ~= nil then depth = wy - ground end
  local wasSwim = swimming
  if depth > 1.1 then swimming = true elseif depth < 0.7 then swimming = false end
  local moving = len > 0.1
  updateStance(dt, moving, swimming)
  local sp = 6
  if swimming then sp = 3.2 elseif self.inWater then sp = 4 end
  if aimLevel > 0 and not swimming then sp = sp * 0.6 end
  if not swimming then
    -- standing up from a crouch or from lying takes a moment: until the body is up you still move slowly, and the run starts only then
    local rising = stance == 0 and curSy < STANCE_SY[0] - 0.12
    if sprintOn and aimLevel == 0 and aimT <= 0 then
      sp = sp * ({ [0] = 1.55, [1] = 1.1, [2] = 0.55 })[stance]      -- sprint: standing fast, crouched slower, prone slowest
    elseif stance == 1 then
      sp = sp * 0.55
    elseif stance == 2 then
      sp = sp * 0.28
    elseif rising then
      local f = (curSy - STANCE_SY[2]) / (STANCE_SY[0] - STANCE_SY[2])
      sp = sp * (0.28 + 0.72 * math.max(0, math.min(1, f)))
    end
  end
  -- cliffs: a slope steeper than about 55 degrees cannot be walked up (no popping up a cliff face)
  local mvx, mvz = mx * sp * dt, mz * sp * dt
  -- a slow frame must never carry you through a wall: one step is never longer than 0.3 m
  local stepLen = math.sqrt(mvx * mvx + mvz * mvz)
  if stepLen > 0.3 then
    mvx = mvx * 0.3 / stepLen
    mvz = mvz * 0.3 / stepLen
  end
  local feet0 = self.y - 0.9
  if (mvx ~= 0 or mvz ~= 0) and feet0 < ground + 0.6 then
    local lim = 1.4 * math.sqrt(mvx * mvx + mvz * mvz)
    local gNew = groundHeight(self.x + mvx, self.z + mvz)
    if gNew - ground > lim and gNew > feet0 + 0.15 then
      local gx = groundHeight(self.x + mvx, self.z)
      local gz = groundHeight(self.x, self.z + mvz)
      if gx - ground <= 1.4 * math.abs(mvx) or gx <= feet0 + 0.15 then
        mvz = 0
      elseif gz - ground <= 1.4 * math.abs(mvz) or gz <= feet0 + 0.15 then
        mvx = 0
      else
        mvx = 0
        mvz = 0
      end
    end
  end
  self.x = self.x + mvx
  self.z = self.z + mvz
  -- the body turns to face where you run (like PUBG); it faces the camera when you aim, shoot or lie down, and it keeps its
  -- facing when you stand still (so turning the camera does not turn the soldier)
  if bodyYaw == nil then bodyYaw = input.yaw end
  if camera.firstPerson or aimLevel > 0 or aimT > 0 or punchT > 0 or swimming or stance == 2 then
    local dY = ((input.yaw - bodyYaw + 540) % 360) - 180
    bodyYaw = bodyYaw + dY * math.min(1, dt * 14)
  elseif moving then
    local want = math.deg(math.atan2(-mx, -mz))
    local dY = ((want - bodyYaw + 540) % 360) - 180
    bodyYaw = bodyYaw + dY * math.min(1, dt * 10)
  end
  self.ry = bodyYaw

  if swimming and not wasSwim then
    splash(self.x, wy + 0.05, self.z, 10)
    playSound("splash", 1)
    log("Swimming - hold JUMP to dive. No shooting in deep water")
  elseif wasSwim and not swimming then
    splash(self.x, (wy or self.y) + 0.05, self.z, 4)
    playSound("splash", 0.6, 1.2)
  end
  if swimming or (self.inWater and moving) then
    rippleT = rippleT - dt
    if rippleT <= 0 then
      rippleT = moving and 0.35 or 0.9
      ripple(self.x, wy + 0.04, self.z)
    end
    if moving and swimming then
      strokeT = strokeT - dt
      if strokeT <= 0 then
        strokeT = 0.485      -- the swim strokes of PUBG come about every half second, one after the other without a gap
        playSound("swim", 0.7, 0.97 + math.random() * 0.06)
      end
    end
  end
  -- footsteps on the ground (not while swimming, not in the air)
  if moving and not swimming and self.grounded then
    updateFootsteps(dt, len * sp)
  end

  -- stairs: walk up and down a watchtower stair (the steps are only looks, the floor comes from here)
  local onStairs = false
  if #STAIRS > 0 and not swimming and self.vy <= 0.1 then
    local fl = stairFloor(self.x, self.z, self.y - 0.9)
    if fl ~= nil then
      local feet = self.y - 0.9
      if feet > fl - 0.8 and feet < fl + 0.8 then
        -- the stair floor never pulls you DOWN into a floor you already stand on (the floors of the school are a little higher than its stairs:
        -- pulling down and being pushed up again made you shake); going up a stair, or down it in the air, works as before
        if fl > feet - 0.02 or not self.grounded then
          self.y = fl + 0.9
          self.vy = 0
          onStairs = true
        end
      end
    end
  end

  -- gravity and jumping (swimming: float on the surface and bob a little)
  if swimming then
    self.vy = 0
    -- hold JUMP to dive, let go and you float back up
    local maxDive = math.min(5, math.max(0, depth - 0.75))
    if input.jump then
      diveDepth = math.min(diveDepth + 2.5 * dt, maxDive)
    else
      diveDepth = math.max(0, diveDepth - 3 * dt)
    end
    if diveDepth > maxDive then diveDepth = maxDive end
    local bob = 0
    if diveDepth < 0.3 then bob = math.sin(time * 3) * 0.05 end
    local target = wy - 0.15 - diveDepth + bob
    self.y = self.y + (target - self.y) * math.min(1, dt * 6)
  else
    diveDepth = 0
    if self.grounded or onStairs then
      if self.vy < 0 then self.vy = 0 end
      if input.jumpPressed and not skipJump and stance == 0 then self.vy = 7 end
      chute = false
      chuteT = 0
    end
    if not onStairs or self.vy > 0 then
      self.vy = self.vy - world.gravity * dt
      if chute then
        chuteT = chuteT + dt
        if chuteT > 1.2 and self.vy < -7 then self.vy = -7 end   -- the parachute: a slow, safe fall
      end
      local fall = self.vy * dt
      if fall < -0.6 then fall = -0.6 elseif fall > 0.6 then fall = 0.6 end   -- no falling through a floor on a slow frame
      -- standing on a floor: gravity may only press you a little into it each frame (on a slow frame it was up to 25 cm, and the floor pushed you back up: a shake)
      if self.grounded and fall < -0.03 then fall = -0.03 end
      self.y = self.y + fall
    end
  end
  if self.y < -8 then
    self.x = home.x
    self.z = home.z
    self.y = groundHeight(home.x, home.z) + 2
    self.vy = 0
  end

  -- underwater: bubbles, breath, the murky look, sounds
  self.diveDepth = diveDepth
  local under = swimming and diveDepth > 0.45
  if under and not wasUnder then
    splash(self.x, wy + 0.05, self.z, 5)
    playSound("splash", 0.7, 0.7)
    log("Diving - breath " .. math.floor(breath) .. "s. Let go of JUMP to surface")
  elseif wasUnder and not under then
    splash(self.x, (wy or self.y) + 0.05, self.z, 4)
    if underT > 3 then playSound("gasp", 0.9) end
  end
  wasUnder = under
  if under then
    underT = underT + dt
    breath = breath - dt
    local bi = math.floor(breath)
    if bi ~= lastB and (bi == 10 or bi == 5 or bi == 2) then log("Breath " .. bi .. "s - surface!") end
    lastB = bi
    if breath <= 0 then
      breath = 0
      self.hp = self.hp - 6 * dt
    end
    bubbleT = bubbleT - dt
    if bubbleT <= 0 then
      bubbleT = 0.25 + math.random() * 0.2
      bubble(self.x + (math.random() - 0.5) * 0.5, self.y + 0.35, self.z + (math.random() - 0.5) * 0.5, wy)
    end
    bubbleSndT = bubbleSndT - dt
    if bubbleSndT <= 0 then
      bubbleSndT = 1.3
      playSound("bubble", 0.5, 0.9 + math.random() * 0.2)
    end
  else
    underT = 0
    breath = math.min(20, breath + 8 * dt)
    lastB = math.floor(breath)
  end
  if fogNorm == nil then
    fogNorm = world.fog or 0
    if fogNorm <= 0 then fogNorm = 400 end
    ambNorm = world.ambient or 0.45
  end
  if under then uwK = math.min(1, uwK + dt * 3) else uwK = math.max(0, uwK - dt * 3) end
  if uwK > 0 or wasUwK then
    world.fog = fogNorm + (14 - fogNorm) * uwK
    world.ambient = ambNorm * (1 - 0.5 * uwK)
  end
  wasUwK = uwK > 0

  -- pickups
  collectLoot()

  -- shooting (not while swimming)
  if swimming then
    fireT = fireT - dt
  else
    handleShooting(dt)
  end

  -- the person: pose, swim stroke, and hide the body in first person
  aimT = aimT - dt
  local fp = camera.firstPerson
  if fp ~= fpWas then
    fpWas = fp
    local o = 1
    if fp then o = 0 end
    for _, nm in ipairs({ "head", "helm", "torso", "pack", "legL", "legR", "shinL", "shinR", "armL", "armR" }) do
      if P[nm] ~= nil then P[nm].opacity = o end
    end
    if P.handL ~= nil then P.handL.opacity = o end
    if P.handR ~= nil then P.handR.opacity = o end
    for _, nm in ipairs({ "vest", "bootL", "bootR", "belt", "pouch", "eyeL", "eyeR", "goggles", "sleeveL", "sleeveR" }) do
      if P[nm] ~= nil then P[nm].opacity = o end
    end
    bodyShown = (o == 1)
    updateBackGun()
    setGunVisible(o == 1)
  end
  local vmWant = fp and (not swimming) and (not self.dead) and not (aimLevel > 0 and W.scope == true)
  if vmWant ~= vmOn then
    vmOn = vmWant
    setVm(vmWant)
  end
  if vmWant then placeVm(dt) end
  local leanTo = 0
  if swimming then
    leanTo = -70
    walkT = walkT + dt * (moving and 5 or 2)
    local s = math.sin(walkT)
    P.armL.swing = 115 + 35 * s
    P.armR.swing = 115 - 35 * s
    P.legL.swing = 14 * math.sin(walkT * 2.2)
    P.legR.swing = -14 * math.sin(walkT * 2.2)
  else
    walkPose(dt, moving and (self.grounded or onStairs), sp, aimT > 0, -camera.pitch)
    applyStancePose(moving)
    if stance == 2 then leanTo = -88 end
  end
  self.rx = self.rx + (leanTo - self.rx) * math.min(1, dt * 6)

  -- health
  if self.hp < lastHp and math.floor(self.hp / 10) < math.floor(lastHp / 10) then
    log("HP " .. math.max(0, math.floor(self.hp)))
  end
  lastHp = self.hp
  if self.hp <= 0 then
    if not self.dead then
      -- the kill goes to the one who hurt me last (a soldier, or another player)
      if self.lastBotHit ~= nil then
        self.lastBotHit.kills = (self.lastBotHit.kills or 0) + 1
        self.botFeed = tostring(self.lastBotHit.name) .. "  killed you"
      elseif mpOn and lastHitBy ~= nil and lastHitBy > 0 and remotes[lastHitBy] ~= nil then
        remotes[lastHitBy].kills = (remotes[lastHitBy].kills or 0) + 1
      end
    end
    self.dead = true
    if mpOn and not mpDeadSent then
      mpDeadSent = true
      net.sendR("D," .. lastHitBy)
      local okd, errd = pcall(dropAllOnDeath)
      dropPile = nil
      if not okd then log("Loot pile error: " .. tostring(errd)) end
    end
    deadG = groundHeight(self.x, self.z)
    for k, part in pairs(P) do
      if part ~= nil then part.opacity = 1 end
    end
    setVm(false)
    log("YOU DIED.  Enemies left: " .. countAlive())
    if livesLeft() > 0 then log("You come back in " .. cfgv("reviveDelay", 6) .. " seconds.") end
    return
  end
  if not over and ((not mpOn and countAlive() == 0) or (mpOn and mpWon())) then
    over = true
    log("WINNER WINNER CHICKEN DINNER!")
  end
  statT = statT - dt
  if statT <= 0 and not over then
    statT = 8
    log("HP " .. math.floor(self.hp) .. "   " .. W.name .. " " .. mag .. "/" .. reserve .. "   Grenades " .. grenades .. " Smoke " .. smokes .. " Fire " .. fires .. "   Medkits " .. medkits .. "   Flash " .. flashes .. "  Pain " .. painkillers .. " (boost " .. math.floor(boost) .. ")   Armor " .. armorText() .. "   Enemies " .. countAlive() .. mpText() .. scoreText() .. "   " .. zoneText())
  end
end
"""

    private val BR_BOT = """-- Enemy soldier: wanders, hunts the player, strafes and shoots, runs from the storm.
-- ENEMY-SOLDIER (this word marks every enemy for the other scripts: copies and renamed enemies are found by it)
local DMG = 8
-- the guns and bullets are the same as the player's; these three numbers make the enemies a little weaker than you
BOT_DMG = 0.45      -- bullet damage compared with the player's gun
BOT_ACC_MIN = 0.05  -- the worst soldier hits 5 of 100 shots
BOT_ACC_MAX = 0.50  -- the best soldier hits 50 of 100 shots
BOT_BLAST = 0.6     -- rocket and grenade damage to the player

-- the numbers of the object "Game Rules" (game.cfg) are used when they are there
function cfgv(name, default)
  local c = nil
  if game ~= nil then c = game.cfg end
  if c ~= nil and c[name] ~= nil then return c[name] end
  return default
end

-- ===== the weapons of the enemies (the same guns as the player has; damage is per bullet) =====
-- mag = magazine, rate = seconds between shots in a burst, b1..b2 = shots per burst, p1..p2 = pause between bursts,
-- spread = aim error (times the distance), lo..hi = the distance he likes to keep, engage = longest shot,
-- near / far / minD = full damage up to near, then less and less down to minD at far
BOTW = {
  rifle   = { mag = 30,  dmg = 22, pellets = 1, rate = 0.1,   b1 = 3, b2 = 5,  p1 = 0.9, p2 = 1.6, spread = 0.010,  speed = 420, life = 1.0, reload = 2.1, lo = 12, hi = 22, engage = 36, near = 50,  far = 300, minD = 0.55, amm = "a556", vol = 0.8,  pitch = 1.0,  len = 1.0,  th = 1.0 },
  akm     = { mag = 30,  dmg = 28, pellets = 1, rate = 0.11,  b1 = 3, b2 = 4,  p1 = 1.0, p2 = 1.7, spread = 0.012,  speed = 400, life = 1.0, reload = 2.6, lo = 12, hi = 22, engage = 36, near = 55,  far = 320, minD = 0.55, amm = "a762", vol = 0.9,  pitch = 0.85, len = 1.0,  th = 1.05 },
  smg     = { mag = 25,  dmg = 16, pellets = 1, rate = 0.075, b1 = 4, b2 = 6,  p1 = 0.8, p2 = 1.4, spread = 0.018,  speed = 340, life = 0.8, reload = 1.8, lo = 6,  hi = 14, engage = 26, near = 25,  far = 120, minD = 0.4,  amm = "a9",   vol = 0.65, pitch = 1.25, len = 0.75, th = 0.9,  short = true },
  uzi     = { mag = 25,  dmg = 13, pellets = 1, rate = 0.055, b1 = 5, b2 = 8,  p1 = 0.8, p2 = 1.3, spread = 0.022,  speed = 330, life = 0.8, reload = 1.7, lo = 5,  hi = 11, engage = 22, near = 20,  far = 100, minD = 0.4,  amm = "a9",   vol = 0.6,  pitch = 1.35, len = 0.65, th = 0.85, short = true },
  pistol  = { mag = 12,  dmg = 26, pellets = 1, rate = 0.2,   b1 = 1, b2 = 2,  p1 = 0.7, p2 = 1.2, spread = 0.012,  speed = 380, life = 0.8, reload = 1.4, lo = 7,  hi = 16, engage = 28, near = 20,  far = 100, minD = 0.4,  amm = "a9",   vol = 0.6,  pitch = 1.45, len = 0.5,  th = 0.8,  short = true },
  shotgun = { mag = 5,   dmg = 12, pellets = 9, rate = 0.85,  b1 = 1, b2 = 1,  p1 = 1.0, p2 = 1.5, spread = 0.07,   speed = 220, life = 0.3, reload = 2.7, lo = 3,  hi = 8,  engage = 15, near = 8,   far = 50,  minD = 0.15, amm = "g12",  vol = 1.0,  pitch = 0.6,  len = 0.95, th = 1.3 },
  s686    = { mag = 2,   dmg = 16, pellets = 9, rate = 0.3,   b1 = 2, b2 = 2,  p1 = 1.5, p2 = 2.2, spread = 0.065,  speed = 220, life = 0.3, reload = 2.4, lo = 3,  hi = 8,  engage = 14, near = 8,   far = 50,  minD = 0.15, amm = "g12",  vol = 1.0,  pitch = 0.55, len = 0.9,  th = 1.2 },
  sks     = { mag = 10,  dmg = 52, pellets = 1, rate = 0.2,   b1 = 1, b2 = 2,  p1 = 1.0, p2 = 1.5, spread = 0.004,  speed = 600, life = 1.2, reload = 2.8, lo = 16, hi = 28, engage = 45, near = 120, far = 500, minD = 0.7,  amm = "a762", vol = 0.95, pitch = 0.7,  len = 1.15, th = 0.9 },
  sniper  = { mag = 5,   dmg = 95, pellets = 1, rate = 1.5,   b1 = 1, b2 = 1,  p1 = 1.8, p2 = 2.6, spread = 0.0015, speed = 650, life = 1.2, reload = 3.2, lo = 26, hi = 42, engage = 55, near = 200, far = 750, minD = 0.85, amm = "a762", vol = 1.0,  pitch = 0.5,  len = 1.35, th = 0.9 },
  lmg     = { mag = 100, dmg = 24, pellets = 1, rate = 0.075, b1 = 8, b2 = 14, p1 = 1.2, p2 = 2.0, spread = 0.016,  speed = 420, life = 1.0, reload = 5.5, lo = 12, hi = 24, engage = 38, near = 55,  far = 330, minD = 0.55, amm = "a556", vol = 0.95, pitch = 0.9,  len = 1.15, th = 1.25 },
  rocket  = { mag = 1,   dmg = 0,  pellets = 1, rate = 1.0,   b1 = 1, b2 = 1,  p1 = 3.0, p2 = 4.5, spread = 0.004,  speed = 35,  life = 6.0, reload = 3.0, lo = 16, hi = 30, engage = 42, near = 200, far = 500, minD = 1,    amm = "aRkt", vol = 1.0,  pitch = 0.45, len = 1.15, th = 1.7, rocket = true }
}
-- which parts of the gun show for each weapon (receiver gun, handguard g2, barrel g3, stock g4, magazine g5, grip g6, sight g7)
BGUNSHOW = {
  rifle   = { g2 = 1, g3 = 1, g4 = 1, g5 = 1, g6 = 1, g7 = 1 },
  smg     = { g5 = 1, g6 = 1 },
  pistol  = { g6 = 1 },
  shotgun = { g2 = 1, g3 = 1, g4 = 1, g6 = 1 },
  sniper  = { g2 = 1, g3 = 1, g4 = 1, g5 = 1, g6 = 1, g7 = 1 },
  rocket  = { g2 = 1, g3 = 1, g6 = 1 },
  akm     = { g2 = 1, g3 = 1, g4 = 1, g5 = 1, g6 = 1 },
  sks     = { g2 = 1, g3 = 1, g4 = 1, g6 = 1 },
  uzi     = { g5 = 1, g6 = 1 },
  lmg     = { g2 = 1, g3 = 1, g4 = 1, g5 = 1, g6 = 1 },
  s686    = { g2 = 1, g3 = 1, g4 = 1, g6 = 1 }
}
guns = {}
curG = 1
attK = 0
spreadMul = 1
suppOn = false
nades = {}
fx = {}
GB = nil

-- a quiet sound (reload, gun change): loud near the player, less and less with the distance, nothing beyond "range" metres
-- 3D sound: which ear? -1 = left ... 1 = right, from where you look and where the sound is
function panTo(x, z)
  local lx, lz = player.lookX, player.lookZ
  if lx == nil then return 0 end
  local ll = math.sqrt(lx * lx + lz * lz)
  if ll < 0.001 then return 0 end
  lx = lx / ll
  lz = lz / ll
  local dx, dz = x - player.x, z - player.z
  local d = math.sqrt(dx * dx + dz * dz)
  if d < 1.5 then return 0 end
  return math.max(-1, math.min(1, (dx * -lz + dz * lx) / d))
end

-- ===== the ground under the feet, for the footsteps: "road", "wood" (a floor or roof of a house) or "grass" =====
roads = {}
function loadRoads()
  roads = {}
  local i = 1
  while true do
    local r = find("Road " .. i)
    if r == nil then break end
    roads[#roads + 1] = { x = r.x, z = r.z, hl = r.sz / 2, hw = r.sx / 2, s = math.sin(math.rad(r.ry)), c = math.cos(math.rad(r.ry)) }
    i = i + 1
  end
end

function onRoad(x, z)
  for i = 1, #roads do
    local r = roads[i]
    local dx, dz = x - r.x, z - r.z
    if math.abs(dx) < r.hl + r.hw and math.abs(dz) < r.hl + r.hw then
      local along = dx * r.s + dz * r.c
      local across = dx * r.c - dz * r.s
      if math.abs(along) < r.hl and math.abs(across) < r.hw then return true end
    end
  end
  return false
end

-- fy = the height of the feet
function surfaceUnder(x, fy, z, roofFn)
  if roofFn ~= nil then
    local top = roofFn(x, fy + 0.4, z)
    if top ~= nil and fy - top < 0.5 then return "wood" end
  end
  if onRoad(x, z) then return "road" end
  return "grass"
end

stepAcc = 0
stepFoot = 1
swimSndT = 0

-- the footstep of this soldier, like in PUBG: it depends on the ground, gets quieter with the distance, comes from the right side,
-- and from another floor it sounds dull (only the low part)
-- ===== soldiers know the houses: the front door, and the stairs (west wall from the ground floor, then east, and so on) =====
function houseOf(x, y, z)
  for _, h in ipairs(player.houses or {}) do
    if math.abs(x - h.x) < h.w / 2 and math.abs(z - h.z) < h.d / 2 and y > h.y - 0.5 and y < h.y + h.n * h.h + 1 then return h end
  end
  return nil
end

function levelOf(h, y)
  return (y - 0.9 - h.y) / h.h      -- 0 = ground floor, 1 = first floor; between: on the stairs
end

-- the next point to walk to on the way to (gx, gy, gz)
function route(gx, gy, gz)
  local mine, theirs = houseOf(self.x, self.y, self.z), houseOf(gx, gy, gz)
  if mine == nil and theirs == nil then return gx, gz end
  local h = mine or theirs
  local hd = h.d / 2
  if mine ~= nil then
    local f = levelOf(h, self.y)
    local goalLevel = 0
    if theirs == mine then goalLevel = math.max(0, math.floor(levelOf(h, gy) + 0.5)) end
    local k = math.floor(f + 0.5)
    local onStair = math.abs(f - k) > 0.08
    if onStair or k ~= goalLevel then
      local up = goalLevel > f
      local low = math.floor(f)
      if not onStair and not up then low = k - 1 end
      local run = math.min(h.d - 4, h.h * 1.5)
      local sx, z0, z1 = h.x - h.w / 2 + 1.3, h.z + hd - 1, h.z + hd - 1 - run
      if low % 2 == 1 then sx, z0, z1 = h.x + h.w / 2 - 1.3, h.z - hd + 1, h.z - hd + 1 + run end
      local from, to = z0, z1
      if not up then from, to = z1, z0 end
      if onStair or (math.abs(self.x - sx) < 0.8 and math.abs(self.z - from) < 1.2) then
        return sx, to + (to - from) * 0.15
      end
      if (from - h.z) * (self.z - h.z) < 0 and math.abs(self.x - sx) > 1.3 and math.abs(self.x - h.x) > 1 then return h.x, h.z end
      return sx, from
    end
  end
  if mine == theirs then
    -- same floor: through the doorway of the middle wall
    if (self.z - h.z) * (gz - h.z) < 0 and math.abs(self.x - h.x) > 1 then
      local side = 1
      if self.z < h.z then side = -1 end
      return h.x, h.z + side * 1.2
    end
    return gx, gz
  end
  local front = h.z + hd
  if mine ~= nil then      -- go out by the door
    if math.abs(self.x - h.x) > 0.8 or self.z < front - 3 then
      if self.z < h.z and math.abs(self.x - h.x) > 1 then return h.x, h.z - 1.2 end
      return h.x, front - 2
    end
    return h.x, front + 3
  end
  if math.abs(self.x - h.x) > 0.8 or self.z > front + 3 then
    -- come round to the front, not through a wall
    if self.z < front and math.abs(self.x - h.x) < h.w / 2 + 2 then
      local side = 1
      if self.x < h.x then side = -1 end
      return h.x + side * (h.w / 2 + 2.5), front + 2.5
    end
    return h.x, front + 2
  end
  return h.x, front - 2.5
end

-- now and then a wandering soldier visits a house, on any floor
function pickHouse()
  local list = player.houses or {}
  if #list == 0 or math.random() > 0.35 then return nil end
  local best, bd = nil, 80 * 80
  for _, h in ipairs(list) do
    local dx, dz = h.x - self.x, h.z - self.z
    if dx * dx + dz * dz < bd then best, bd = h, dx * dx + dz * dz end
  end
  if best == nil then return nil end
  return { x = best.x + math.random(-3, 3), y = best.y + math.random(0, best.n - 1) * best.h + 0.9, z = best.z - best.d / 4 }
end

-- the floor of a stair under a soldier's feet
function botStair()
  local feet = self.y - self.sy / 2
  for _, st in ipairs(player.stairs or {}) do
    if self.x >= st.x0 and self.x <= st.x1 and self.z >= st.z0 and self.z <= st.z1 then
      local k
      if st.dir == 1 then k = (self.z - st.z0) / st.tread else k = (st.z1 - self.z) / st.tread end
      if not st.smooth then k = math.ceil(k) end
      k = math.max(0, math.min(st.n, k))
      local f = st.base + k * st.rise
      if math.abs(f - feet) < 0.8 and (f > feet - 0.02 or not self.grounded) then
        self.y = f + self.sy / 2
        self.vy = 0
        return
      end
    end
  end
end

-- ===== soldiers crouch and lie down in a fight (outside, not swimming) =====
botStance = 0
stanceT = 0
BOT_SY = { [0] = 1.8, [1] = 1.2, [2] = 0.5 }

function botPose(dt, moving, aiming, foe, swimming)
  stanceT = stanceT - dt
  if swimming or not aiming or foe == nil or houseOf(self.x, self.y, self.z) ~= nil then
    botStance = 0
  elseif stanceT <= 0 then
    stanceT = 2 + math.random() * 3
    local dx, dz = foe.x - self.x, foe.z - self.z
    local far = dx * dx + dz * dz > 30 * 30
    local r = math.random()
    if far and r < 0.35 then botStance = 2 elseif r < 0.65 then botStance = 1 else botStance = 0 end
  end
  -- the hit box gets lower with him, the feet stay on the ground
  local old = self.sy
  local new = old + (BOT_SY[botStance] - old) * math.min(1, dt * 9)
  self.sy = new
  self.y = self.y + (new - old) / 2
  if botStance == 1 then
    local st = 0
    if moving then st = 6 * math.sin(walkT) end
    P.legL.swing = 55 + st
    P.legR.swing = 55 - st
    if P.shinL ~= nil then P.shinL.swing = -96 - st; P.shinR.swing = -96 + st end
  elseif botStance == 2 then
    local st = 0
    if moving then st = 8 * math.sin(walkT * 0.7) end
    P.legL.swing = st
    P.legR.swing = -st
    if P.shinL ~= nil then P.shinL.swing = 0; P.shinR.swing = 0 end
    P.armL.swing = 150
    P.armR.swing = 150
  end
end

-- nobody walks through a tree trunk
function botAtTrees()
  for _, t in ipairs(player ~= nil and player.trees or {}) do
    local dx, dz = self.x - t[1], self.z - t[2]
    local r = t[4] + 0.35
    if dx > -r and dx < r and dz > -r and dz < r and self.y - self.sy / 2 < t[3] + t[5] then
      local d2 = dx * dx + dz * dz
      if d2 < r * r then
        local d = math.sqrt(d2)
        if d < 0.01 then dx, dz, d = 1, 0, 1 end
        self.x, self.z = t[1] + dx / d * r, t[2] + dz / d * r
      end
    end
  end
end

function botStep(sp)
  stepAcc = stepAcc + sp
  if stepAcc < 1.5 then return end
  stepAcc = stepAcc - 1.5
  local dx, dy, dz = self.x - player.x, self.y - player.y, self.z - player.z
  local d = math.sqrt(dx * dx + dz * dz)
  if d > 50 then return end
  local fall = 1 - d / 50
  local vol = 0.95 * fall * fall
  if self.inWater then
    stepFoot = 3 - stepFoot
    if vol > 0.03 then playSound("step_water_" .. stepFoot, vol, 0.95 + math.random() * 0.1, panTo(self.x, self.z)) end
    return
  end
  local muffled = math.abs(dy) > 2.6
  if muffled then vol = vol * 0.8 end
  if vol < 0.03 then return end
  stepFoot = 3 - stepFoot
  local kind = surfaceUnder(self.x, self.y - 0.9, self.z, player.roofAt)
  local tag = "_"
  if muffled then tag = "_m" end
  playSound("step_" .. kind .. tag .. stepFoot, vol, 0.95 + math.random() * 0.1, panTo(self.x, self.z))
end

function distSound(name, base, pitch, range)
  local px, pz = player.x - self.x, player.z - self.z
  local v = base * (1 - math.sqrt(px * px + pz * pz) / range)
  if v > 0.03 then playSound(name, v, pitch, panTo(self.x, self.z)) end
end

function magSize(g)
  local m = BOTW[g.key].mag
  if g == guns[1] and attK == 5 then m = math.floor(m * 1.5) end
  return m
end

-- the main gun is the one he drops; many soldiers also carry a pistol or a second gun
function setupGuns()
  local key = loot.weapon
  local w = BOTW[key]
  attK = loot.att or 0
  spreadMul = 1
  if (attK >= 1 and attK <= 3) or attK == 6 then spreadMul = 0.88 end
  suppOn = (attK == 4)
  local total = loot[w.amm]
  if total == nil or total <= 0 then total = w.mag end
  local g1 = { key = key, mag = 0, res = 0 }
  guns = { g1 }
  local m = math.min(magSize(g1), total)
  g1.mag = m
  -- spare ammo like a player has in the bag: at least 3 more magazines (one more rocket)
  local extra = total - m
  local want = math.min(w.mag * 3, 120)
  if w.rocket then want = 1 end
  if extra < want then extra = want end
  g1.res = extra
  local sec = nil
  local r = math.random()
  if key == "rocket" then
    if r < 0.5 then sec = "akm" else sec = "smg" end
  elseif key == "sniper" or key == "shotgun" or key == "s686" or key == "lmg" or key == "sks" then
    if r < 0.7 then sec = "pistol" end
  elseif key == "rifle" or key == "akm" then
    if r < 0.3 then sec = "pistol" end
  end
  if sec ~= nil then
    local w2 = BOTW[sec]
    guns[2] = { key = sec, mag = w2.mag, res = math.min(w2.mag * 3, 120) }
  end
  -- every soldier has his own accuracy: the part of his shots that go at the player (the others fly past him)
  accuracy = cfgv("botAccMin", BOT_ACC_MIN) + math.random() * (cfgv("botAccMax", BOT_ACC_MAX) - cfgv("botAccMin", BOT_ACC_MIN))
  aimSkill = 1
  biasAng = 0
  aimBx = 0
  aimBy = 0
  aimBz = 0
  lastMoving = false
  curG = 1
  burstLeft = 0
  swapT = 0
  reloadT = 0
  decideT = 1
  nadeT = 4 + math.random() * 6
  ng = loot.gren or 0
  showGun()
end

-- the gun in his hands: its length, thickness and parts; the attachments of the main gun
function showGun()
  if P == nil or P.gun == nil then return end
  local g = guns[curG]
  local key = g.key
  local w = BOTW[key]
  if GB == nil then
    GB = {}
    for _, nm in ipairs({ "gun", "g3", "g5", "g7" }) do
      local o = P[nm]
      if o ~= nil then GB[nm] = { o.sx, o.sy, o.sz, o.r, o.g, o.b } end
    end
  end
  P.gun.sx = GB.gun[1] * w.th
  P.gun.sy = GB.gun[2] * w.th
  P.gun.sz = GB.gun[3] * w.len
  P.gun.opacity = 1
  local show = BGUNSHOW[key] or BGUNSHOW.rifle
  for _, nm in ipairs({ "g2", "g3", "g4", "g5", "g6", "g7" }) do
    local o = P[nm]
    if o ~= nil then
      if show[nm] == 1 then o.opacity = 1 else o.opacity = 0 end
    end
  end
  if GB.g3 ~= nil then P.g3.sx = GB.g3[1]; P.g3.sy = GB.g3[2]; P.g3.sz = GB.g3[3] end
  if GB.g5 ~= nil then P.g5.sx = GB.g5[1]; P.g5.sy = GB.g5[2]; P.g5.sz = GB.g5[3] end
  if GB.g7 ~= nil then P.g7.sx = GB.g7[1]; P.g7.sy = GB.g7[2]; P.g7.sz = GB.g7[3]; P.g7.r = GB.g7[4]; P.g7.g = GB.g7[5]; P.g7.b = GB.g7[6] end
  if g == guns[1] and not w.short and not w.rocket then
    if attK == 4 and GB.g3 ~= nil then
      P.g3.sx = 0.055; P.g3.sy = 0.055; P.g3.sz = GB.g3[3] * 1.8
    end
    if attK == 5 and GB.g5 ~= nil then P.g5.sy = GB.g5[2] * 1.5 end
    if attK >= 1 and attK <= 3 and GB.g7 ~= nil then
      P.g7.opacity = 1
      P.g7.sx = 0.05; P.g7.sy = 0.065; P.g7.sz = 0.1 + 0.08 * attK
      P.g7.r = 0.1; P.g7.g = 0.35; P.g7.b = 0.4
    end
  end
end

function hasAmmo()
  for i = 1, #guns do
    if guns[i].mag + guns[i].res > 0 then return true end
  end
  return false
end

function otherGun()
  if #guns < 2 then return nil end
  return 3 - curG
end

function switchGun(k)
  curG = k
  swapT = 0.7
  burstLeft = 0
  fireT = 0.4
  showGun()
  distSound("swap", 0.7, 1.0, 40)
end

-- how well a gun fits the distance to the player (smaller is better)
function gunFit(g, d)
  local w = BOTW[g.key]
  local s = math.abs(d - (w.lo + w.hi) / 2)
  if d > w.engage then s = s + 30 end
  return s
end

-- reload, swap to the other gun when the magazine is empty, pick the gun that fits the distance
function gunLogic(dt, d)
  if swapT > 0 then swapT = swapT - dt end
  if reloadT > 0 then
    reloadT = reloadT - dt
    if reloadT <= 0 then
      local g = guns[curG]
      local take = math.min(magSize(g) - g.mag, g.res)
      g.mag = g.mag + take
      g.res = g.res - take
      burstLeft = 0
    end
    return
  end
  if swapT > 0 then return end
  local g = guns[curG]
  local o = otherGun()
  if g.mag <= 0 then
    if g.res > 0 then
      -- empty: a loaded second gun is quicker than a reload when the player is close
      if o ~= nil and guns[o].mag > 0 and d < 18 then
        switchGun(o)
      else
        reloadT = BOTW[g.key].reload
        distSound("reload", 0.8, BOTW[g.key].short and 1.15 or 1.0, 45)
      end
    elseif o ~= nil and guns[o].mag + guns[o].res > 0 then
      switchGun(o)
    end
    return
  end
  decideT = decideT - dt
  if decideT <= 0 then
    decideT = 1.0 + math.random() * 0.8
    if o ~= nil and guns[o].mag > 0 and gunFit(guns[o], d) < gunFit(g, d) - 4 then
      switchGun(o)
    end
  end
end

function start()
  self.hp = cfgv("botHealth", 60)
  self.dead = false
  self.vy = 0
  if botUsed == nil then
    botUsed = 0
    colOrig = self.collider
  end
  self.botLives = botLeft()
  -- what this soldier carries: it is dropped in a loot crate when he dies
  loot = { med = 0, gren = 0, a556 = 0, a9 = 0, g12 = 0, a762 = 0, aRkt = 0, att = 0, weapon = "rifle", name = "M416" }
  local wr = math.random()
  if wr < 0.28 then
    loot.weapon = "rifle"; loot.name = "M416"; loot.a556 = 30 + math.random(0, 30)
  elseif wr < 0.38 then
    loot.weapon = "akm"; loot.name = "AKM"; loot.a762 = 30 + math.random(0, 20)
  elseif wr < 0.50 then
    loot.weapon = "smg"; loot.name = "UMP45"; loot.a9 = 25 + math.random(0, 25)
  elseif wr < 0.56 then
    loot.weapon = "uzi"; loot.name = "Micro Uzi"; loot.a9 = 25 + math.random(0, 25)
  elseif wr < 0.66 then
    loot.weapon = "shotgun"; loot.name = "S12K"; loot.g12 = 5 + math.random(0, 5)
  elseif wr < 0.70 then
    loot.weapon = "s686"; loot.name = "S686"; loot.g12 = 4 + math.random(0, 4)
  elseif wr < 0.80 then
    loot.weapon = "pistol"; loot.name = "P1911"; loot.a9 = 12 + math.random(0, 12)
  elseif wr < 0.86 then
    loot.weapon = "sks"; loot.name = "SKS"; loot.a762 = 10 + math.random(0, 10)
  elseif wr < 0.92 then
    loot.weapon = "sniper"; loot.name = "Kar98k"; loot.a762 = 5 + math.random(0, 5)
  else
    loot.weapon = "lmg"; loot.name = "M249"; loot.a556 = 60 + math.random(0, 40)
  end
  if math.random() < 0.25 then loot.att = 1 + math.random(0, 5) end
  if math.random() < 0.06 then
    loot.weapon = "rocket"; loot.name = "RPG-7"; loot.aRkt = 1 + math.random(0, 1)
  end
  if math.random() < 0.5 then loot.med = 1 end
  if math.random() < 0.4 then loot.gren = 1 + math.random(0, 1) end
  -- armor (the helmet and the vest he wears; he drops them), painkillers and a flash grenade
  loot.helmet = 0
  loot.vest = 0
  loot.boots = 0
  local ar = math.random()
  if ar < 0.25 then loot.helmet = 1 elseif ar < 0.37 then loot.helmet = 2 elseif ar < 0.41 then loot.helmet = 3 end
  ar = math.random()
  if ar < 0.25 then loot.vest = 1 elseif ar < 0.37 then loot.vest = 2 elseif ar < 0.41 then loot.vest = 3 end
  if math.random() < 0.15 then loot.boots = 1 end
  loot.pain = 0
  if math.random() < 0.3 then loot.pain = 1 end
  loot.flash = 0
  if math.random() < 0.2 then loot.flash = 1 end
  local BOTRED = { 0.30, 0.40, 0.55 }
  self.redHead = 0
  if loot.helmet > 0 then self.redHead = BOTRED[loot.helmet] end
  self.redBody = 0
  if loot.vest > 0 then self.redBody = BOTRED[loot.vest] end
  self.blindT = 0
  loadRoads()
  crate = nil
  looted = false
  lootT = 0
  spd = (3.0 + math.random() * 1.2) * cfgv("botSpeed", 1)
  tx = self.x
  tz = self.z
  wanderT = 0
  fireT = 1 + math.random() * 2
  strafe = 1
  strafeT = 0
  bullets = {}
  walls = {}
  grid = {}
  local di = 1
  while true do
    local dd = find("Door " .. di)
    if dd == nil then break end
    addWall(dd, dd)
    di = di + 1
  end
  local i = 1
  while true do
    local w = find("Wall " .. i)
    if w == nil then break end
    walls[i] = w
    addWall(w)
    i = i + 1
  end
  player = find("Player")
  zone = find("Zone")
  foeList = {}
  if findAll ~= nil then foeList = findAll("ENEMY" .. "-SOLDIER") end
  foe = nil
  foeOk = true
  foeT = math.random() * 0.3
  marker = nil
  self.team = 1
  removed = false
  -- his number: his place in the list of the scene, or the number the random spawn gave him (self.sid)
  myIdx = self.sid
  if myIdx == nil then
    for k = 1, #foeList do
      if foeList[k] == self then myIdx = k end
    end
    myIdx = myIdx or 1
    self.sid = myIdx
  end
  -- every soldier signs in here: the others (and the player script) read the list when new soldiers drop in
  if game ~= nil then
    if game.reg == nil then game.reg = {} end
    game.reg[myIdx] = self
    if myIdx > (game.regN or 0) then game.regN = myIdx end
  end
  self.team = 1 + (myIdx % 2)      -- the TEAMS game mode: half of the soldiers are blue, half red
  -- the number of soldiers of this game (set in the menu at the start): the others are taken out (soldiers that dropped in later are not counted)
  if game ~= nil and game.bots ~= nil and myIdx > game.bots and not string.find(self.name, "^Spawn") then removeMe() end
  home = { x = self.x, z = self.z }
  self.homeX = self.x      -- the random spawn looks for places near the homes of the soldiers
  self.homeZ = self.z
  findParts()
  deadT = -1
  swimming = false
  nades = {}
  fx = {}
  burstLeft = 0
  setupGuns()
end

-- ===== the person: find the parts (they follow this body) and swing the arms and legs =====
walkT = 0
legAmp = 0

function findParts()
  local n = self.name
  P = {
    head = find(n .. " head"), helm = find(n .. " helm"), torso = find(n .. " torso"), pack = find(n .. " pack"),
    armL = find(n .. " armL"), armR = find(n .. " armR"), legL = find(n .. " legL"), legR = find(n .. " legR"),
    gun = find(n .. " gun"), g2 = find(n .. " g2"), g3 = find(n .. " g3"), g4 = find(n .. " g4"), g5 = find(n .. " g5"),
    g6 = find(n .. " g6"), g7 = find(n .. " g7"), handL = find(n .. " handL"), handR = find(n .. " handR"),
    s1 = find(n .. " s1"), s2 = find(n .. " s2"), s3 = find(n .. " s3"), s4 = find(n .. " s4"),
    vest = find(n .. " vest"), bootL = find(n .. " bootL"), bootR = find(n .. " bootR"), sg1 = find(n .. " sg1"), sg2 = find(n .. " sg2"), belt = find(n .. " belt"), pouch = find(n .. " pouch"),
    eyeL = find(n .. " eyeL"), eyeR = find(n .. " eyeR"), goggles = find(n .. " goggles"), sleeveL = find(n .. " sleeveL"), sleeveR = find(n .. " sleeveR")
  }
end

-- walking: legs and arms swing; aiming: arms come up with the rifle
-- the head follows where you look (up or down), and with the rifle up the arms and the rifle follow it too
TILTED = { "gun", "g2", "g3", "g4", "g5", "g6", "g7", "s1", "s2", "s3", "s4" }
function setTilt(t, aiming)
  if P.head ~= nil then P.head.tilt = t end
  if P.helm ~= nil then P.helm.tilt = t end
  local g = 0
  if aiming then g = t end
  for i = 1, #TILTED do
    local o = P[TILTED[i]]
    if o ~= nil then o.tilt = g end
  end
end

function walkPose(dt, moving, speed, aiming, pitch)
  if moving then walkT = walkT + dt * speed * 1.7 end
  local want = 0
  if moving then want = 38 end
  legAmp = legAmp + (want - legAmp) * math.min(1, dt * 8)
  local s = math.sin(walkT)
  P.legL.swing = legAmp * s
  P.legR.swing = -legAmp * s
  local base = 66
  if aiming then base = 78 end
  if unarmed then base = 14 end    -- empty hands: the arms hang relaxed
  -- up (+) or down (-) where you look or aim
  if tiltS == nil then tiltS = 0 end
  local wp = 0
  if pitch ~= nil then wp = pitch end
  if wp > 50 then wp = 50 elseif wp < -50 then wp = -50 end
  tiltS = tiltS + (wp - tiltS) * math.min(1, dt * 10)
  local lift = 0
  if aiming then lift = tiltS end
  P.armL.swing = base + lift + legAmp * 0.12 * s
  P.armR.swing = base + lift - legAmp * 0.12 * s
  setTilt(tiltS, aiming)
  if updateBackGun ~= nil then updateBackGun() end   -- (only the player has it)
end

-- lying down when shot: the body tips over backwards and sinks to the ground
function fallPose(t, groundY)
  local k = math.min(1, t / 0.6)
  self.rx = 84 * k
  self.y = groundY + 0.9 - 0.7 * k
  P.legL.swing = 0
  P.legR.swing = 0
  P.armL.swing = 55 + 80 * k
  P.armR.swing = 55 + 80 * k
  setTilt(0, false)
end

function busy()
  return #nades > 0 or #fx > 0
end

-- a crate that still has things stays on the ground; the player script looks after it from now on
function keepCrate(cid)
  if crate == nil or player == nil or loot == nil then return end
  local box = {}
  for k, v in pairs(loot) do box[k] = v end
  player.keptCrates = player.keptCrates or {}
  player.keptCrates[#player.keptCrates + 1] = { obj = crate, x = crate.x, y = crate.y, z = crate.z, loot = box, cid = cid }
  box.cid = cid
  crate = nil
end

function removeBody()
  keepCrate()
  for i = 1, #fx do destroy(fx[i]) end
  fx = {}
  for i = 1, #nades do destroy(nades[i]) end
  nades = {}
  if crate ~= nil then
    crateGone()
    destroy(crate)
    crate = nil
  end
  for k, part in pairs(P) do
    if part ~= nil then destroy(part) end
  end
  self.gone = true
  destroy(self)
end

-- the loot crate: a glowing box on the ground next to the body. Walk up to it to take everything.
function dropCrate()
  local ok, c = pcall(spawn, "cube", self.x + 1.1, deadG + 0.3, self.z)
  if not ok then return end
  c.sx = 0.9
  c.sy = 0.55
  c.sz = 0.9
  c.r = 0.62
  c.g = 0.42
  c.b = 0.12
  c.emit = 0.45
  c.shadow = false
  c.collider = 0
  crate = c
  crateX = self.x + 1.1
  crateZ = self.z
  self.crateOpen = true
  -- the other phones show the crate too (the player script there lets you take it)
  if net ~= nil and net.active and net.isHost then
    player.crateSeq = (player.crateSeq or 0) + 1
    net.sendR("CR," .. player.crateSeq .. "," .. r2(crateX) .. "," .. r2(deadG) .. "," .. r2(crateZ))
    keepCrate(player.crateSeq)
  end
end

-- the other phones have to forget the crate
function crateGone()
  self.crateOpen = false
  if net ~= nil and net.active and net.isHost then net.sendR("CG," .. (myIdx or 0)) end
end

-- what is in the crate, for a player on another phone: weapon, ammo, items, armor
function lootString()
  local t = tostring(loot.weapon or "-")
  local keys = { "a556", "a9", "g12", "a762", "aRkt", "att", "gren", "med", "pain", "flash", "helmet", "vest", "boots" }
  for i = 1, #keys do t = t .. "," .. (loot[keys[i]] or 0) end
  return t .. "," .. string.gsub(tostring(loot.name or ""), ",", " ")
end

function updateCrate(dt)
  if crate == nil or looted then return end
  if self.lootReq ~= nil then
    -- a player on another phone took it
    local rid = self.lootReq
    self.lootReq = nil
    looted = true
    lootT = deadT
    net.sendR("CT," .. rid .. "," .. (myIdx or 0) .. "," .. lootString())
    crateGone()
    destroy(crate)
    crate = nil
    return
  end
  crate.y = deadG + 0.35 + math.sin(deadT * 3) * 0.06
  crate.ry = deadT * 50
  if player == nil or player.dead then return end
  local dx, dz = player.x - crateX, player.z - crateZ
  if dx * dx + dz * dz < 5 and math.abs(player.y - deadG) < 3.5 then
    player.crateBox = loot
    player.crateSeen = time
  end
  -- everything taken: the crate goes away
  local left = loot.weapon ~= nil
  for _, k in ipairs({ "a556", "a9", "g12", "a762", "aRkt", "att", "gren", "med", "pain", "flash", "helmet", "vest", "boots" }) do
    if (loot[k] or 0) > 0 then left = true end
  end
  if not left then
    looted = true
    lootT = deadT
    crateGone()
    destroy(crate)
    crate = nil
  end
end

function lootCrate()
  looted = true
  lootT = deadT
  player.addWeapon = loot.weapon
  if loot.a556 > 0 then player.addR556 = (player.addR556 or 0) + loot.a556 end
  if loot.a9 > 0 then player.addR9 = (player.addR9 or 0) + loot.a9 end
  if loot.g12 > 0 then player.addG12 = (player.addG12 or 0) + loot.g12 end
  if loot.a762 > 0 then player.addR762 = (player.addR762 or 0) + loot.a762 end
  if (loot.aRkt or 0) > 0 then player.addRkt = (player.addRkt or 0) + loot.aRkt end
  if (loot.att or 0) > 0 then player["addAtt" .. loot.att] = (player["addAtt" .. loot.att] or 0) + 1 end
  if loot.gren > 0 then player.addGren = (player.addGren or 0) + loot.gren end
  if loot.med > 0 then player.addMed = (player.addMed or 0) + loot.med end
  if (loot.pain or 0) > 0 then player.addPain = (player.addPain or 0) + loot.pain end
  if (loot.flash or 0) > 0 then player.addFlash = (player.addFlash or 0) + loot.flash end
  if (loot.helmet or 0) > 0 then player["addHelmet" .. loot.helmet] = (player["addHelmet" .. loot.helmet] or 0) + 1 end
  if (loot.vest or 0) > 0 then player["addVest" .. loot.vest] = (player["addVest" .. loot.vest] or 0) + 1 end
  if (loot.boots or 0) > 0 then player["addBoots" .. loot.boots] = (player["addBoots" .. loot.boots] or 0) + 1 end
  crateGone()
  playSound("pickup", 0.9, 0.8)
  local t = loot.name
  if loot.med > 0 then t = t .. ", medkit" end
  if loot.gren > 0 then t = t .. ", " .. loot.gren .. " grenade" end
  log("Looted the enemy crate: " .. t .. " + ammo")
  destroy(crate)
  crate = nil
end

-- walls are put into a coarse grid once, so a bullet only tests the few walls near it
CELL = 6

function addWall(w, door)
  local e = { x = w.x, y = w.y, z = w.z, hx = w.sx / 2, hy = w.sy / 2, hz = w.sz / 2, door = door, stamp = 0 }
  local x0 = math.floor((e.x - e.hx) / CELL)
  local x1 = math.floor((e.x + e.hx) / CELL)
  local z0 = math.floor((e.z - e.hz) / CELL)
  local z1 = math.floor((e.z + e.hz) / CELL)
  for cx = x0, x1 do
    for cz = z0, z1 do
      local k = cx * 100003 + cz
      local c = grid[k]
      if c == nil then
        c = {}
        grid[k] = c
      end
      c[#c + 1] = e
    end
  end
end

function pointInWall(x, y, z)
  local c = grid[math.floor(x / CELL) * 100003 + math.floor(z / CELL)]
  if c == nil then return false end
  for i = 1, #c do
    local w = c[i]
    if math.abs(x - w.x) < w.hx and math.abs(y - w.y) < w.hy and math.abs(z - w.z) < w.hz then
      if w.door == nil or not w.door.isOpen then return true end
    end
  end
  return false
end

-- ===== exact tests of a line against the wall boxes (a fast bullet or a thin wall can never be jumped over) =====
stampN = 0

-- where (0 to 1) the line from (x0, y0, z0) along (dx, dy, dz) enters the box of one wall, or nil
function slabT(w, x0, y0, z0, dx, dy, dz)
  if w.door ~= nil and w.door.isOpen then return nil end
  local t0, t1 = 0, 1
  local lo, hi = w.x - w.hx, w.x + w.hx
  if dx == 0 then
    if x0 < lo or x0 > hi then return nil end
  else
    local a, b = (lo - x0) / dx, (hi - x0) / dx
    if a > b then a, b = b, a end
    if a > t0 then t0 = a end
    if b < t1 then t1 = b end
    if t0 > t1 then return nil end
  end
  lo, hi = w.y - w.hy, w.y + w.hy
  if dy == 0 then
    if y0 < lo or y0 > hi then return nil end
  else
    local a, b = (lo - y0) / dy, (hi - y0) / dy
    if a > b then a, b = b, a end
    if a > t0 then t0 = a end
    if b < t1 then t1 = b end
    if t0 > t1 then return nil end
  end
  lo, hi = w.z - w.hz, w.z + w.hz
  if dz == 0 then
    if z0 < lo or z0 > hi then return nil end
  else
    local a, b = (lo - z0) / dz, (hi - z0) / dz
    if a > b then a, b = b, a end
    if a > t0 then t0 = a end
    if b < t1 then t1 = b end
    if t0 > t1 then return nil end
  end
  return t0
end

-- the first wall the line from (x0, y0, z0) to (x1, y1, z1) cuts: its t (0 to 1), or nil when the way is free.
-- It walks the grid cells along the line and tests every wall of those cells once.
function segWallT(x0, y0, z0, x1, y1, z1)
  local dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
  stampN = stampN + 1
  local cx, cz = math.floor(x0 / CELL), math.floor(z0 / CELL)
  local ex, ez = math.floor(x1 / CELL), math.floor(z1 / CELL)
  local stepX, stepZ = 1, 1
  local tMaxX, tMaxZ, tDX, tDZ = 1e9, 1e9, 1e9, 1e9
  if dx > 0 then
    tDX = CELL / dx
    tMaxX = ((cx + 1) * CELL - x0) / dx
  elseif dx < 0 then
    stepX = -1
    tDX = -CELL / dx
    tMaxX = (cx * CELL - x0) / dx
  end
  if dz > 0 then
    tDZ = CELL / dz
    tMaxZ = ((cz + 1) * CELL - z0) / dz
  elseif dz < 0 then
    stepZ = -1
    tDZ = -CELL / dz
    tMaxZ = (cz * CELL - z0) / dz
  end
  local best = nil
  for guard = 1, 400 do
    local c = grid[cx * 100003 + cz]
    if c ~= nil then
      for i = 1, #c do
        local w = c[i]
        if w.stamp ~= stampN then
          w.stamp = stampN
          local t = slabT(w, x0, y0, z0, dx, dy, dz)
          if t ~= nil and (best == nil or t < best) then best = t end
        end
      end
    end
    local tExit = tMaxX
    if tMaxZ < tExit then tExit = tMaxZ end
    if best ~= nil and best <= tExit then break end
    if cx == ex and cz == ez then break end
    if tMaxX < tMaxZ then
      cx = cx + stepX
      tMaxX = tMaxX + tDX
    else
      cz = cz + stepZ
      tMaxZ = tMaxZ + tDZ
    end
  end
  return best
end

-- moves a bullet along its path; true (and it stops at the wall) when it hit a wall on the way
function moveBullet(b, dt)
  local x0, y0, z0 = b.x, b.y, b.z
  local dx, dy, dz = b.vx * dt, b.vy * dt, b.vz * dt
  local t = segWallT(x0, y0, z0, x0 + dx, y0 + dy, z0 + dz)
  if t ~= nil then
    b.x, b.y, b.z = x0 + dx * t, y0 + dy * t, z0 + dz * t
    return true
  end
  b.x, b.y, b.z = x0 + dx, y0 + dy, z0 + dz
  return false
end

-- true when no wall is between the two points (the first and last bit of the line are left out: the ends may touch a wall)
function lineClear(x0, y0, z0, x1, y1, z1)
  local dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
  -- a tree trunk in the way stops the shot
  local len2 = dx * dx + dz * dz
  if len2 > 1 and player ~= nil then
    for _, t in ipairs(player.trees or {}) do
      local k = ((t[1] - x0) * dx + (t[2] - z0) * dz) / len2
      if k > 0.02 and k < 0.98 then
        local px, pz = x0 + dx * k - t[1], z0 + dz * k - t[2]
        if px * px + pz * pz < t[4] * t[4] and y0 + dy * k < t[3] + t[5] then return false end
      end
    end
  end
  -- a hill in the way stops the shot: look at the ground every 1.5 m along the line
  local steps = math.floor(math.sqrt(dx * dx + dz * dz) / 1.5)
  for i = 1, steps do
    local k = i / (steps + 1)
    if groundHeight(x0 + dx * k, z0 + dz * k) > y0 + dy * k then return false end
  end
  return segWallT(x0 + dx * 0.03, y0 + dy * 0.03, z0 + dz * 0.03, x1 - dx * 0.03, y1 - dy * 0.03, z1 - dz * 0.03) == nil
end

function pickTarget()
  local a = math.random() * 6.28
  local d = 6 + math.random() * 12
  tx = self.x + math.cos(a) * d
  tz = self.z + math.sin(a) * d
  -- he stays inside the NEXT safe circle (the white one), so the soldiers move in before the blue wall comes
  local ncx, ncz = zone.nextX or zone.x, zone.nextZ or zone.z
  local zx, zz = tx - ncx, tz - ncz
  local zd = math.sqrt(zx * zx + zz * zz) + 0.001
  local zr = math.max(2, (zone.nextR or zone.radius or 30) - 3)
  if zd > zr then
    tx = ncx + zx / zd * zr
    tz = ncz + zz / zd * zr
  end
  wanderT = 4 + math.random() * 4
  -- now and then go for a swim: look for deep water close by
  if math.random() < 0.3 then
    for k = 1, 10 do
      local a2 = math.random() * 6.28
      local d2 = 8 + math.random() * 30
      local px, pz = self.x + math.cos(a2) * d2, self.z + math.sin(a2) * d2
      local w = waterHeight(px, pz)
      if w ~= nil and w - groundHeight(px, pz) > 1.6 then
        local zx2, zz2 = px - ncx, pz - ncz
        if math.sqrt(zx2 * zx2 + zz2 * zz2) < zr then
          tx = px
          tz = pz
          wanderT = 8
          break
        end
      end
    end
  end
end

-- damage by body part: h = height of the hit above the middle of the body, lat = how far from the body's centre line
function zoneMul(h, lat)
  if h > 0.55 then return 2.5, "head" end
  if h < -0.05 then return 0.6, "leg" end
  if lat > 0.25 then return 0.75, "arm" end
  if h > 0.25 then return 1.0, "chest" end
  return 0.9, "stomach"
end

-- one shot (or a shotgun blast, or a rocket) from the gun in his hands: the same bullet, flash and sound as the player's gun
function botFire(g, w, dx, dz, d)
  local dy = ((foe or player).y + 0.1) - (self.y + 0.4)
  local onT = math.random() < accuracy      -- true: this shot goes at the player
  if not onT then
    -- this shot misses: it flies past the player, 1 to 3.5 m to the side and a little up or down
    local side = 1.0 + math.random() * 2.5
    if math.random() < 0.5 then side = -side end
    local ndx = dx + (-dz / d) * side
    dz = dz + (dx / d) * side
    dx = ndx
    dy = dy + (math.random() - 0.5) * 1.6
  end
  local l = math.sqrt(dx * dx + dy * dy + dz * dz) + 0.001
  local fx0, fy0, fz0 = dx / l, dy / l, dz / l
  local ox, oy, oz = self.x + fx0 * 1.2, self.y + 0.4 + fy0 * 1.2, self.z + fz0 * 1.2
  local px, pz = self.x - player.x, self.z - player.z
  local near = math.max(0, 1 - math.sqrt(px * px + pz * pz) / 100)
  local vol = w.vol * near * near
  if suppOn and g == guns[1] then vol = vol * 0.35 end
  playSound("shot", vol, w.pitch * (0.97 + math.random() * 0.06), panTo(self.x, self.z))
  muzzleFlash(ox, oy, oz)
  if w.rocket then
    launchRocket(fx0, fy0, fz0, ox, oy, oz)
    return
  end
  local sp = w.spread
  if g == guns[1] then sp = sp * spreadMul end
  for p = 1, w.pellets do
    local ux = fx0 + aimBx + (math.random() - 0.5) * 2 * sp
    local uy = fy0 + aimBy + (math.random() - 0.5) * 2 * sp
    local uz = fz0 + aimBz + (math.random() - 0.5) * 2 * sp
    local ul = math.sqrt(ux * ux + uy * uy + uz * uz)
    ux, uy, uz = ux / ul, uy / ul, uz / ul
    if p == 1 and net ~= nil and net.active and net.isHost then
      net.send("Q," .. r2(ox) .. "," .. r2(oy) .. "," .. r2(oz) .. "," .. r2(ux * 100) .. "," .. r2(uy * 100) .. "," .. r2(uz * 100) .. ",0")      -- the other phones show the shot
    end
    local ok, b = pcall(spawn, "cube", ox, oy, oz)
    if ok then
      -- a thin bright streak along the flight direction (a tracer), like the player's bullet
      b.sx = 0.035
      b.sy = 0.035
      b.sz = 2.2
      b.ry = math.deg(math.atan2(ux, uz))
      b.rx = -math.deg(math.asin(math.max(-1, math.min(1, uy))))
      b.r = 1
      b.g = 0.85
      b.b = 0.3
      b.emit = 1
      b.shadow = false
      b.vx = ux * w.speed
      b.vy = uy * w.speed
      b.vz = uz * w.speed
      b.life = w.life
      b.dmg = w.dmg * cfgv("botDamage", BOT_DMG)
      b.o0x = ox
      b.o0y = oy
      b.o0z = oz
      b.near = w.near
      b.far = w.far
      b.minD = w.minD
      b.onT = onT
      bullets[#bullets + 1] = b
    end
  end
  -- the aim gets a little better with each shot of the burst
  aimBx = aimBx * 0.88
  aimBy = aimBy * 0.88
  aimBz = aimBz * 0.88
end

-- the rocket launcher: the same rocket as the player's (speeds up from 35 to 95 m/s, smoke and flame behind it), with a back blast
function launchRocket(dx, dy, dz, ox, oy, oz)
  if net ~= nil and net.active and net.isHost then
    net.sendR("Q," .. r2(ox) .. "," .. r2(oy) .. "," .. r2(oz) .. "," .. r2(dx * 100) .. "," .. r2(dy * 100) .. "," .. r2(dz * 100) .. ",1")
  end
  local ok, s = pcall(spawn, "cube", ox + dx * 0.9, oy + dy * 0.9, oz + dz * 0.9)
  if not ok then return end
  s.sx = 0.12
  s.sy = 0.12
  s.sz = 0.75
  s.r = 0.3
  s.g = 0.34
  s.b = 0.26
  s.emit = 0.2
  s.shadow = false
  s.ry = math.deg(math.atan2(dx, dz))
  s.rx = -math.deg(math.asin(math.max(-1, math.min(1, dy))))
  s.spd = 35
  s.vx = dx * s.spd
  s.vy = dy * s.spd
  s.vz = dz * s.spd
  s.life = 6
  s.rocket = true
  s.trailT = 0
  s.o0x = s.x
  s.o0z = s.z
  bullets[#bullets + 1] = s
  local px, pz = self.x - player.x, self.z - player.z
    local near = math.max(0, 1 - math.sqrt(px * px + pz * pz) / 130)
    playSound("boom", 0.8 * near * near, 1.7, panTo(self.x, self.z))
  for i = 1, 6 do
    local bx = ox - dx * (0.6 + i * 0.35) + (math.random() - 0.5) * 0.5
    local by = oy - dy * (0.6 + i * 0.35) + (math.random() - 0.5) * 0.4
    local bz = oz - dz * (0.6 + i * 0.35) + (math.random() - 0.5) * 0.5
    puff(bx, by, bz, 0.8, 0.8, 0.8, 0.5, 2.2, 1.1, 0.5, 0.4, 0.3)
  end
  local fl = puff(ox - dx * 0.8, oy - dy * 0.8, oz - dz * 0.8, 1, 0.6, 0.15, 0.7, 1.5, 0.25, 0.8, 0, 0.1)
  if fl ~= nil then fl.emit = 1 end
end

-- ===== flashes and smoke: the same muzzle flash and puffs as the player's script =====
function fxSpawn(x, y, z, sx, sy, sz, r, g, b, op)
  if #fx >= 90 then return nil end
  local ok, o = pcall(spawn, "sphere", x, y, z)
  if not ok then return nil end
  o.sx = sx
  o.sy = sy
  o.sz = sz
  o.r = r
  o.g = g
  o.b = b
  o.opacity = op
  o.shadow = false
  o.emit = 0.2
  return o
end

-- a flash at the muzzle for a moment
function muzzleFlash(x, y, z)
  local o = fxSpawn(x, y, z, 0.3, 0.3, 0.42, 1, 0.8, 0.3, 1)
  if o ~= nil then
    o.kind = "flash"
    o.life = 0.05
    o.emit = 1
    fx[#fx + 1] = o
  end
end

-- a soft cloud (dust, smoke) that grows and fades
function puff(x, y, z, r, g, b, size, grow, life, op, vy, spread)
  local o = fxSpawn(x, y, z, size, size, size, r, g, b, op)
  if o ~= nil then
    o.kind = "puff"
    o.grow = grow
    o.dur = life
    o.life = life
    o.op = op
    o.vx = (math.random() - 0.5) * (spread or 0.8)
    o.vy = vy
    o.vz = (math.random() - 0.5) * (spread or 0.8)
    o.emit = 0
    o.pattern = 21   -- a soft dust / smoke particle
    fx[#fx + 1] = o
  end
  return o
end

function updateFx(dt)
  for i = #fx, 1, -1 do
    local o = fx[i]
    o.life = o.life - dt
    if o.kind == "puff" then
      local drag = math.max(0, 1 - 1.4 * dt)
      o.vx = o.vx * drag
      o.vz = o.vz * drag
      o.x = o.x + o.vx * dt
      o.y = o.y + o.vy * dt
      o.z = o.z + o.vz * dt
      o.sx = o.sx + o.grow * dt
      o.sy = o.sx
      o.sz = o.sx
      o.opacity = o.op * math.min(1, o.life / (o.dur * 0.7))
    end
    if o.life <= 0 then
      destroy(o)
      table.remove(fx, i)
    end
  end
end

function loadCars()
  if botCars == nil then
    botCars = {}
    if findAll ~= nil then botCars = findAll("DRIVABLE" .. "-VEHICLE") end
  end
end

function r2(v)
  return math.floor(v * 100 + 0.5) / 100
end

-- a blast (rocket or grenade): the player script makes the real one (flash, fire ball, smoke, damage to the player and the vehicles)
function sendBlast(x, y, z, R, dmgB, dmgP)
  player.blastQ = (player.blastQ or "") .. r2(x) .. "," .. r2(y) .. "," .. r2(z) .. "," .. R .. "," .. dmgB .. "," .. r2(dmgP) .. "," .. (myIdx or 0) .. ";"
end

-- where a bullet landed: the player script makes the same dust, chips, sparks and holes as for its own bullets
function sendImpact(kind, x, y, z, nx, ny, nz)
  local px, pz = x - player.x, z - player.z
  if px * px + pz * pz > 6400 then return end
  local q = player.impQ or ""
  if #q > 900 then return end
  player.impQ = q .. kind .. "," .. r2(x) .. "," .. r2(y) .. "," .. r2(z) .. "," .. r2(nx) .. "," .. r2(ny) .. "," .. r2(nz) .. ";"
end

-- a frag grenade: a lob that lands near the player, bounces and goes off after 2.6 s
function tryNade(d, dx, dz)
  if ng <= 0 or nadeT > 0 or swimming then return end
  if d < 10 or d > 26 then return end
  local who = foe or player
  if not lineClear(self.x, self.y + self.sy * 0.35, self.z, who.x, who.y + who.sy * 0.35, who.z) then return end      -- from his eyes to your head, not over it
  local ok, o = pcall(spawn, "sphere", self.x, self.y + 1.1, self.z)
  if not ok then return end
  o.sx = 0.22
  o.sy = 0.22
  o.sz = 0.22
  o.r = 0.22
  o.g = 0.4
  o.b = 0.16
  o.emit = 0.2
  o.shadow = false
  o.collider = 0
  local T = 1.0 + d / 35
  o.vx = dx / T
  o.vz = dz / T
  o.vy = (((foe or player).y + 0.2) - (self.y + 1.1) + 0.5 * world.gravity * T * T) / T
  o.fuse = 2.6
  o.nk = 1      -- soldiers throw frag grenades only
  nades[#nades + 1] = o
  if net ~= nil and net.active and net.isHost then
    net.sendR("G," .. r2(o.x) .. "," .. r2(o.y) .. "," .. r2(o.z) .. "," .. r2(o.vx) .. "," .. r2(o.vy) .. "," .. r2(o.vz) .. "," .. o.nk .. "," .. r2(o.fuse))
  end
  ng = ng - 1
  nadeT = 7 + math.random() * 6
  distSound("pin", 0.7, 1.0, 40)
end

function updateNades(dt)
  for i = #nades, 1, -1 do
    local o = nades[i]
    o.fuse = o.fuse - dt
    o.vy = o.vy - world.gravity * dt
    local nx, ny, nz = o.x + o.vx * dt, o.y + o.vy * dt, o.z + o.vz * dt
    if pointInWall(nx, ny, nz) then
      o.vx = -o.vx * 0.3
      o.vz = -o.vz * 0.3
      nx = o.x
      nz = o.z
    end
    local gh = groundHeight(nx, nz) + 0.15
    if ny < gh then
      ny = gh
      if o.vy < 0 then o.vy = -o.vy * 0.3 end
      o.vx = o.vx * 0.6
      o.vz = o.vz * 0.6
    end
    o.x = nx
    o.y = ny
    o.z = nz
    if o.fuse <= 0 then
      if (o.nk or 1) == 1 then
        sendBlast(o.x, o.y + 0.2, o.z, 10, 200, 100 * cfgv("botBlast", BOT_BLAST))
      else      -- smoke, fire and flash burst in the player script, like your own
        player.botBursts = player.botBursts or {}
        player.botBursts[#player.botBursts + 1] = { o.nk, o.x, o.y, o.z }
      end
      destroy(o)
      table.remove(nades, i)
    end
  end
end

-- ===== the bullets of the enemies also hit vehicles; if the player sits in the vehicle he is hit too =====
-- (the shape of each vehicle in its own frame: half width, lowest, highest, front z, back z)
BVEH_BOX = {
  car = { 1.0, -0.6, 1.45, -2.1, 2.1 },
  bike = { 0.45, -0.4, 1.3, -1.1, 1.1 },
  heli = { 0.9, -0.4, 2.5, -1.7, 4.5 },
  plane = { 0.5, -0.5, 1.15, -4.0, 5.0 },
  tank = { 1.6, -0.7, 1.1, -2.8, 2.8 },
  boat = { 1.1, -0.4, 1.0, -2.6, 2.6 }
}
botCars = nil

function botVehLocal(c, k, x, y, z)
  local bx = BVEH_BOX[k]
  if bx == nil then return false end
  local dx, dz = x - c.x, z - c.z
  local r = math.rad(c.ry)
  local cs, sn = math.cos(r), math.sin(r)
  local lx = dx * cs - dz * sn
  local lz = dx * sn + dz * cs
  local ly = y - c.y
  return math.abs(lx) <= bx[1] and ly >= bx[2] and ly <= bx[3] and lz >= bx[4] and lz <= bx[5]
end

-- the path of one enemy bullet this frame against the vehicles; true when it hit one.
-- The vehicle takes the damage (the player script applies it), and the player sitting in it is hit too.
-- a bullet hit a vehicle: the player script does the damage with its zones, and it breaks the glass and bursts the tyres
-- (noDmg: only the effects, when the bullet hurts the player inside instead)
function hurtVeh(b, c, noDmg)
  if c.wrecked then return end
  local dmg = 0
  if not noDmg then dmg = (b.dmg or DMG) * botFall(b) end
  local vs = math.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz) + 0.001
  local q = player.vehQ or ""
  if #q > 900 then
    c.pendDmg = (c.pendDmg or 0) + dmg * 0.75
    return
  end
  player.vehQ = q .. c.name .. "," .. r2(b.x) .. "," .. r2(b.y) .. "," .. r2(b.z) .. "," .. r2(b.vx / vs) .. "," .. r2(b.vy / vs) .. "," .. r2(b.vz / vs) .. "," .. r2(dmg) .. ";"
end

-- the damage of a bullet gets less with the distance it flew
function botFall(b)
  local fx0, fz0 = b.x - (b.o0x or b.x), b.z - (b.o0z or b.z)
  local fd = math.sqrt(fx0 * fx0 + fz0 * fz0)
  local nr = b.near or 25
  if fd <= nr then return 1 end
  local fr = b.far or 125
  return math.max(b.minD or 0.4, 1 - (fd - nr) / (fr - nr) * (1 - (b.minD or 0.4)))
end

-- true, car, t (0 to 1 along this frame's path) when the bullet hit a vehicle
function botBulletVsVehicles(b, ox, oy, oz)
  loadCars()
  local ex, ey, ez = b.x - ox, b.y - oy, b.z - oz
  local len = math.sqrt(ex * ex + ey * ey + ez * ez)
  if len < 0.001 then return false end
  local steps = math.max(1, math.ceil(len / 0.5))
  local mx, mz = (ox + b.x) / 2, (oz + b.z) / 2
  local reach = len / 2 + 7
  for i = 1, #botCars do
    local c = botCars[i]
    if c ~= nil then
      local dx, dz = c.x - mx, c.z - mz
      if dx * dx + dz * dz < reach * reach then
        local k = c.kind
        if k == nil then k = "car" end
        for s = 1, steps do
          local t = s / steps
          if botVehLocal(c, k, ox + ex * t, oy + ey * t, oz + ez * t) then
            return true, c, t      -- the caller decides who is hurt: the vehicle or the player
          end
        end
      end
    end
  end
  return false
end

-- a bullet hurts the player: the armor takes a part of it (helmet = head, vest = chest and stomach, boots = legs) and wears out
-- the one he fights: you, or (game modes ROYALE, TEAMS, FREE) also the nearest other soldier. In TEAMS mode only the other team is an enemy.
-- foeOk tells if there is somebody to fight at all.
TEAMCOL = { { 0.25, 0.55, 1 }, { 1, 0.3, 0.25 } }

-- he comes back: new health, a new weapon and armor (start() rolls them), and a place near where he began
function reviveMe()
  botStance = 0
  self.sy = 1.8
  keepCrate()
  botUsed = botUsed + 1
  if crate ~= nil then
    crateGone()
    destroy(crate)
  end
  for i = 1, #fx do destroy(fx[i]) end
  for i = 1, #nades do destroy(nades[i]) end
  local hx, hz = home.x, home.z
  local nx = hx + (math.random() - 0.5) * 24
  local nz = hz + (math.random() - 0.5) * 24
  self.x = nx
  self.z = nz
  self.y = groundHeight(nx, nz) + 1.2
  self.vy = 0
  self.rx = 0
  self.collider = colOrig or 1
  start()
  home = { x = hx, z = hz }
  self.botLives = botLeft()
  self.lastAttacker = nil
  self.hitByPlayer = false
end

-- this soldier does not play in this game: he and all his parts disappear
-- how often this soldier may still come back after dying: the number from the game menu (read when the game really starts, not before) minus the times he came back
function botLeft()
  local r = 0
  if game ~= nil and game.revive ~= nil then r = game.revive end
  return math.max(0, r - (botUsed or 0))
end

function removeMe()
  removed = true
  self.gone = true
  botUsed = 99999
  self.botLives = 0
  self.dead = true
  self.hp = 0
  self.collider = 0
  self.opacity = 0
  local kids = descendants(self)
  for i = 1, #kids do destroy(kids[i]) end
  self.y = -300
end

function pickFoe()
  local gm = 0
  if game ~= nil then gm = game.mode end
  local tm = gm == 2
  local best, bd = player, 1e9
  foeOk = false
  if not player.dead and not (tm and player.team == self.team) then
    local px, pz = player.x - self.x, player.z - self.z
    bd = math.sqrt(px * px + pz * pz)
    foeOk = true
  end
  if player.mpProxy ~= nil then
    for id, e in pairs(player.mpProxy) do
      if not e.dead and not (tm and e.team == self.team) then
        local ex, ez = e.x - self.x, e.z - self.z
        local ed = math.sqrt(ex * ex + ez * ez)
        if ed < bd then
          best = e
          bd = ed
          foeOk = true
        end
      end
    end
  end
  if gm ~= 1 and foeList ~= nil then
    for k = 1, #foeList do
      local e = foeList[k]
      if e ~= nil and e ~= self and not e.dead and e.hp > 0 and not (tm and e.team == self.team) then
        local ex, ez = e.x - self.x, e.z - self.z
        local ed = math.sqrt(ex * ex + ez * ez)
        if ed < bd then
          best = e
          bd = ed
          foeOk = true
        end
      end
    end
  end
  return best
end

function hurtPlayerBullet(dmg, zone)
  player.lastBotHit = self      -- he gets the kill if you die now (the first-to-kills game)
  local red = 0
  local wf = nil
  if zone == "head" then
    red = player.redHead or 0
    wf = "wearH"
  elseif zone == "chest" or zone == "stomach" then
    red = player.redBody or 0
    wf = "wearV"
  elseif zone == "leg" then
    red = player.redLeg or 0
    wf = "wearB"
  end
  if red > 0 and wf ~= nil then player[wf] = (player[wf] or 0) + dmg * 0.5 end
  player.hp = player.hp - dmg * (1 - red)
end

function updateBullets(dt)
  for i = #bullets, 1, -1 do
    local b = bullets[i]
    if b.rocket then
      -- a rocket speeds up (35 to 95 m/s) and leaves smoke and a flame, like the player's
      b.spd = math.min(95, (b.spd or 35) + 60 * dt)
      local sp0 = math.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz)
      if sp0 > 0.01 then
        local kk = b.spd / sp0
        b.vx = b.vx * kk
        b.vy = b.vy * kk - 0.4 * dt
        b.vz = b.vz * kk
      end
      b.trailT = (b.trailT or 0) - dt
      if b.trailT <= 0 then
        b.trailT = 0.03
        puff(b.x, b.y, b.z, 0.78, 0.78, 0.78, 0.35, 1.8, 1.0, 0.45, 0.2, 0.12)
        local fl = puff(b.x, b.y, b.z, 1, 0.55, 0.12, 0.3, 0.4, 0.12, 0.8, 0, 0.05)
        if fl ~= nil then fl.emit = 1 end
      end
      b.ry = math.deg(math.atan2(b.vx, b.vz))
    end
    local ox, oy, oz = b.x, b.y, b.z
    local hit = moveBullet(b, dt)
    b.life = b.life - dt
    local gh = groundHeight(b.x, b.z)
    local onGround = b.y < gh - 0.1
    local gone = b.life <= 0 or hit or onGround
    local vHit, vCar, vT = false, nil, 2
    if not gone then
      local h, c, t = botBulletVsVehicles(b, ox, oy, oz)
      if h then
        vHit = true
        vCar = c
        vT = t
      end
    end
    local pHit, pT, pMul, pZone = false, 2, 1, "chest"
    if not gone and not player.dead and not (game ~= nil and game.mode == 2 and player.team == self.team) then
      local ex, ez = b.x - ox, b.z - oz
      local t = ((player.x - ox) * ex + (player.z - oz) * ez) / (ex * ex + ez * ez + 0.0001)
      if t < 0 then t = 0 elseif t > 1 then t = 1 end
      local dx, dz = player.x - (ox + ex * t), player.z - (oz + ez * t)
      local dy = player.y - (oy + (b.y - oy) * t)
      if dx * dx + dz * dz < 0.8 and math.abs(dy) < 1.1 and (player.diveDepth or 0) < 0.8 then
        pHit = true
        pT = t
        pMul, pZone = zoneMul((oy + (b.y - oy) * t) - player.y, math.sqrt(dx * dx + dz * dz))
      end
    end
    local bHit, bT, bVic, bMul = false, 2, nil, 1
    if not gone and not b.rocket and foeList ~= nil and game ~= nil and game.mode ~= 1 then
      local ex, ez = b.x - ox, b.z - oz
      local el = ex * ex + ez * ez + 0.0001
      for k = 1, #foeList do
        local e = foeList[k]
        if e ~= nil and e ~= self and not e.dead and e.hp > 0 and not e.swim and not (game.mode == 2 and e.team == self.team) then
          local t = ((e.x - ox) * ex + (e.z - oz) * ez) / el
          if t < 0 then t = 0 elseif t > 1 then t = 1 end
          if t < bT then
            local dx, dz = e.x - (ox + ex * t), e.z - (oz + ez * t)
            local dy = e.y - (oy + (b.y - oy) * t)
            if dx * dx + dz * dz < 0.8 and math.abs(dy) < 1.1 then
              bHit = true
              bT = t
              bVic = e
              bMul = zoneMul((oy + (b.y - oy) * t) - e.y, math.sqrt(dx * dx + dz * dz))
            end
          end
        end
      end
    end
    if bHit and (not pHit or bT <= pT) and (not vHit or bT <= vT) then
      -- the bullet reaches another soldier first: it hurts him (the same damage as it would hurt you)
      gone = true
      pHit = false
      vHit = false
      b.x, b.y, b.z = ox + (b.x - ox) * bT, oy + (b.y - oy) * bT, oz + (b.z - oz) * bT
      bVic.hp = bVic.hp - (b.dmg or DMG) * bMul * botFall(b)
      bVic.lastAttacker = self
      bVic.hitByPlayer = false
      bVic.lastRemote = nil
    end
    -- a player on another phone (the soldiers are run on the host): the hit is told to his phone
    local rHit, rT, rId, rMul, rZone = false, 2, nil, 1, "chest"
    if not gone and not b.rocket and player.mpProxy ~= nil and net ~= nil and net.isHost then
      local ex, ez = b.x - ox, b.z - oz
      local el = ex * ex + ez * ez + 0.0001
      for id, e in pairs(player.mpProxy) do
        if not e.dead and not (game ~= nil and game.mode == 2 and e.team == self.team) then
          local t = ((e.x - ox) * ex + (e.z - oz) * ez) / el
          if t < 0 then t = 0 elseif t > 1 then t = 1 end
          if t < rT then
            local dx, dz = e.x - (ox + ex * t), e.z - (oz + ez * t)
            local dy = e.y - (oy + (b.y - oy) * t)
            if dx * dx + dz * dz < 0.8 and math.abs(dy) < 1.1 then
              rHit = true
              rT = t
              rId = id
              rMul, rZone = zoneMul((oy + (b.y - oy) * t) - e.y, math.sqrt(dx * dx + dz * dz))
            end
          end
        end
      end
    end
    if rHit and (not pHit or rT <= pT) and (not vHit or rT <= vT) then
      gone = true
      pHit = false
      vHit = false
      b.x, b.y, b.z = ox + (b.x - ox) * rT, oy + (b.y - oy) * rT, oz + (b.z - oz) * rT
      net.sendR("H," .. rId .. "," .. math.floor((b.dmg or DMG) * rMul * botFall(b) + 0.5) .. "," .. rZone .. ",b")
    end
    if vHit or pHit then
      gone = true
      if vHit then
        -- stop the bullet where it touched the vehicle
        local ex2, ey2, ez2 = b.x - ox, b.y - oy, b.z - oz
        b.x, b.y, b.z = ox + ex2 * vT, oy + ey2 * vT, oz + ez2 * vT
      end
      if not b.rocket then
        -- one bullet hurts only one thing: the vehicle or the player, whichever it reaches first
        local inside = vHit and player.car ~= nil and player.car == vCar.name
        if inside then
          -- he sits in the vehicle that was hit: an aimed shot hurts him, a wild shot only the vehicle
          if b.onT and not player.dead and vCar.kind ~= "tank" then      -- the armour of a tank also stops bullets
            player.hp = player.hp - (b.dmg or DMG) * 0.6
            hurtVeh(b, vCar, true)       -- the glass and the tyres still break
          else
            hurtVeh(b, vCar)
          end
        elseif vHit and (not pHit or vT <= pT) then
          hurtVeh(b, vCar)
        else
          vHit = false
          hurtPlayerBullet((b.dmg or DMG) * pMul * botFall(b), pZone)
        end
      elseif pHit and not vHit then
        vHit = false
      end
    end
    if gone then
      if b.rocket then
        sendBlast(b.x, b.y + 0.2, b.z, 9, 260, 70 * cfgv("botBlast", BOT_BLAST))
      elseif b.life > 0 then
        -- it landed: dust, chips, sparks and a hole where it hit (the player script draws them)
        local vs = math.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz) + 0.001
        local nx, ny, nz = -b.vx / vs, -b.vy / vs, -b.vz / vs
        if vHit then
          -- the sparks on a vehicle are made by botHitVehicle in the player script
        elseif hit then
          sendImpact(1, b.x, b.y, b.z, nx, ny, nz)
        elseif onGround then
          sendImpact(2, b.x, gh, b.z, 0, 1, 0)
        end
      end
      destroy(b)
      table.remove(bullets, i)
    end
  end
end

function updateMarker()
  -- the coloured mark above the head in the TEAMS game mode
  if marker == nil and game ~= nil and game.mode == 2 and not self.dead then
    local okm, mk = pcall(spawn, "cube", self.x, self.y + 1.4, self.z)
    if okm then
      local tc = TEAMCOL[self.team or 1]
      mk.sx = 0.22
      mk.sy = 0.22
      mk.sz = 0.22
      mk.r = tc[1]
      mk.g = tc[2]
      mk.b = tc[3]
      mk.emit = 1
      mk.shadow = false
      mk.collider = 0
      attach(mk, self, 0, 1.25, 0)
      marker = mk
    end
  elseif marker ~= nil and (self.dead or game == nil or game.mode ~= 2) then
    destroy(marker)
    marker = nil
  end
end

MP_WKEYS = { "rifle", "smg", "pistol", "shotgun", "sniper", "rocket", "akm", "sks", "uzi", "lmg", "s686", "scar", "groza", "vector", "awm" }

function mpAng(a, b, k)
  local d = (b - a + 180) % 360 - 180
  return a + d * k
end

-- the number of his gun (the other phones show the same gun)
function botWeaponIndex()
  local g = guns[curG]
  if g == nil then return 1 end
  for i = 1, #MP_WKEYS do
    if MP_WKEYS[i] == g.key then return i end
  end
  return 1
end

-- a multiplayer game on a phone that is not the host: the soldier only shows what the host says (player.mpBots, put there by the player script)
function puppetUpdate(dt)
  if removed then return end
  local box = player.mpBots
  local rec = nil
  if box ~= nil then rec = box[myIdx] end
  if rec == nil then
    puppetWait = (puppetWait or 0) + dt
    if player.mpBotsSeen and puppetWait > 2 then removeMe() end      -- the host has no such soldier
    return
  end
  puppetWait = 0
  if rec.gone then
    removeMe()
    return
  end
  if rec.n ~= puppetN then
    puppetN = rec.n
    puppetAge = 0
  else
    puppetAge = (puppetAge or 0) + dt
  end
  updateMarker()
  if not rec.alive then
    if not self.dead then
      self.dead = true
      self.hp = 0
      self.collider = 0
      deadT = 0
      deadG = groundHeight(self.x, self.z)
    end
    deadT = deadT + dt
    fallPose(deadT, deadG)
    return
  end
  if self.dead then
    -- he comes back
    self.dead = false
    self.hp = 60
    self.collider = colOrig or 1
    deadT = -1
    self.rx = 0
  end
  self.hp = cfgv("botHealth", 60)      -- the host decides when he dies: here he can always be hit while he lives (else bullets would fly through him)
  local k = math.min(1, dt * 10)
  local e = math.min(puppetAge or 0, 0.25)
  self.x = self.x + (rec.x + rec.vx * e - self.x) * k
  self.z = self.z + (rec.z + rec.vz * e - self.z) * k
  self.y = self.y + (rec.y - self.y) * k
  self.ry = mpAng(self.ry, rec.ry, k)
  self.swim = rec.swim
  if rec.w ~= puppetW then
    puppetW = rec.w
    guns = { { key = MP_WKEYS[rec.w] or "rifle", mag = 1, res = 1 } }
    curG = 1
    attK = 0
    showGun()
  end
  local moving = rec.spd > 0.4
  local leanTo = 0
  if rec.swim then
    leanTo = -70
    walkT = walkT + dt * (moving and 5 or 2)
    local sw = math.sin(walkT + self.x)
    P.armL.swing = 115 + 35 * sw
    P.armR.swing = 115 - 35 * sw
    P.legL.swing = 14 * math.sin(walkT * 2.2)
    P.legR.swing = -14 * math.sin(walkT * 2.2)
  else
    walkPose(dt, moving, rec.spd, rec.aim, 0)
    if moving then botStep(rec.spd * dt) end
  end
  self.rx = self.rx + (leanTo - self.rx) * math.min(1, dt * 6)
end

function update(dt)
  if game ~= nil and game.puppet then
    puppetUpdate(dt)
    return
  end
  if removed then return end      -- not in this game
  if (game.rev or 0) ~= (botRev or 0) then
    botRev = game.rev
    if game.reg ~= nil then foeList = game.reg end
  end
  if myIdx ~= nil and game ~= nil and game.bots ~= nil and myIdx > game.bots and not string.find(self.name, "^Spawn") then
    removeMe()      -- the number of soldiers of this game (menu at the start) is smaller than his number
    return
  end
  updateFx(dt)
  updateNades(dt)
  if self.hp <= 0 or self.dead then
    if deadT < 0 then
      deadT = 0
      deadG = groundHeight(self.x, self.z)
      self.dead = true
      self.collider = 0
      -- the kill is counted for the one who hurt him last
      if self.lastAttacker ~= nil then
        self.lastAttacker.kills = (self.lastAttacker.kills or 0) + 1
        player.botFeed = tostring(self.lastAttacker.name) .. "  killed  " .. tostring(self.name)
      elseif self.hitByPlayer then
        player.kills = (player.kills or 0) + 1
      elseif self.lastRemote ~= nil then
        player.kq = (player.kq or "") .. self.lastRemote .. ";"      -- a player on another phone gets the kill (the player script tells everybody)
      end
      self.lastAttacker = nil
      self.hitByPlayer = false
      self.lastRemote = nil
      if marker ~= nil then
        destroy(marker)
        marker = nil
      end
      for i = 1, #bullets do destroy(bullets[i]) end
      bullets = {}
      dropCrate()
    end
    deadT = deadT + dt
    fallPose(deadT, deadG)
    updateCrate(dt)
    self.botLives = botLeft()
    if botLeft() > 0 and deadT > cfgv("botReviveDelay", 8) then
      reviveMe()
      return
    end
    if botLeft() <= 0 then
      if looted and deadT > lootT + 2 and not busy() then removeBody() end
      if deadT > 45 then removeBody() end
    end
    return
  end

  -- deep water: swim on the surface
  local ground = groundHeight(self.x, self.z)
  local wy = self.waterY
  local depth = 0
  if wy ~= nil then depth = wy - ground end
  if depth > 1.1 then swimming = true elseif depth < 0.7 then swimming = false end
  self.swim = swimming      -- the player's bullets are easier to land on a swimmer (most of him is under the water)

  foeT = foeT - dt
  updateMarker()
  if foe == nil or foeT <= 0 or foe.dead or (foe ~= player and foe.hp <= 0) then
    foeT = 0.3 + math.random() * 0.2
    foe = pickFoe()
  end
  local dx, dz = foe.x - self.x, foe.z - self.z
  local d = math.sqrt(dx * dx + dz * dz) + 0.001
  local mx, mz = 0, 0
  local aiming = false
  local zx, zz = self.x - zone.x, self.z - zone.z
  local zd = math.sqrt(zx * zx + zz * zz) + 0.001
  local zr = zone.radius or 40

  nadeT = nadeT - dt
  gunLogic(dt, d)
  local g = guns[curG]
  local w = BOTW[g.key]
  local fightR = math.max(30, w.engage + 4)
  -- blinded by a flash grenade: he cannot see, so he does not fight
  local blind = (self.blindT or 0) > 0
  if blind then self.blindT = self.blindT - dt end

  if zd > zr then
    -- caught in the storm: run for the middle
    self.hp = self.hp - (zone.dps or 2) * dt
    local tzx, tzz = (zone.nextX or zone.x) - self.x, (zone.nextZ or zone.z) - self.z
    local tzd = math.sqrt(tzx * tzx + tzz * tzz) + 0.001
    mx, mz = tzx / tzd, tzz / tzd
    self.ry = math.deg(math.atan2(-mx, -mz))
  elseif (not foe.dead) and foeOk and d < fightR and hasAmmo() and not blind then
    -- fight: keep the distance of the gun in his hands, strafe, shoot in bursts
    aiming = (not swimming) and reloadT <= 0 and swapT <= 0      -- the gun comes down while he reloads or changes the gun
    self.ry = math.deg(math.atan2(-dx, -dz))
    if d > w.hi then
      mx, mz = dx / d, dz / d
    elseif d < w.lo then
      mx, mz = -dx / d, -dz / d
    else
      strafeT = strafeT - dt
      if strafeT <= 0 then
        strafe = -strafe
        strafeT = 1 + math.random() * 2
      end
      mx, mz = -dz / d * strafe, dx / d * strafe
    end
    tryNade(d, dx, dz)
    fireT = fireT - dt
    if fireT < -dt then fireT = -dt end
    if fireT <= 0 and swapT <= 0 and reloadT <= 0 and g.mag > 0 then
      local canShoot = d <= w.engage and (not swimming) and (foe.diveDepth or 0) < 0.8 and (not foe.swim or foe == player) and lineClear(self.x, self.y + 0.4, self.z, foe.x, foe.y + 0.4, foe.z)
      if canShoot then
        local shots = 0
        while fireT <= 0 and shots < 3 and g.mag > 0 do
          if burstLeft <= 0 then
            burstLeft = math.random(w.b1, w.b2)
            -- a new burst starts with a new aim error: the same for the whole burst, so a bad shot misses all its bullets
            local ba = biasAng
            aimBx = (math.random() - 0.5) * 2 * ba
            aimBy = (math.random() - 0.5) * 2 * ba * 0.6
            aimBz = (math.random() - 0.5) * 2 * ba
          end
          botFire(g, w, dx, dz, d)
          g.mag = g.mag - 1
          burstLeft = burstLeft - 1
          shots = shots + 1
          if burstLeft <= 0 or g.mag <= 0 then
            burstLeft = 0
            fireT = fireT + w.p1 + math.random() * (w.p2 - w.p1)
          else
            fireT = fireT + w.rate
          end
        end
      else
        fireT = 0.3   -- too far, or a wall is in the way: hold fire and look again soon
        burstLeft = 0
      end
    end
  else
    -- wander
    wanderT = wanderT - dt
    local wx, wz = tx - self.x, tz - self.z
    local wd = math.sqrt(wx * wx + wz * wz) + 0.001
    if wanderT <= 0 or wd < 1.5 then pickTarget() end
    mx, mz = wx / wd * 0.6, wz / wd * 0.6
    self.ry = math.deg(math.atan2(-mx, -mz))
  end

  -- houses: after a foe he cannot see in or out of one, or on a visit
  if zd <= zr and not blind then
    local goal = nil
    local hunting = (not foe.dead) and foeOk and d < 60 and (houseOf(foe.x, foe.y, foe.z) ~= nil or houseOf(self.x, self.y, self.z) ~= nil)
    if hunting and not lineClear(self.x, self.y + 0.4, self.z, foe.x, foe.y + 0.4, foe.z) then
      goal = foe
    elseif not aiming then
      visitT = (visitT or math.random(5, 20)) - dt
      if visitT <= 0 then
        visit = pickHouse()
        visitT = 30
      end
      goal = visit
    end
    if goal ~= nil then
      local px, pz = route(goal.x, goal.y, goal.z)
      local rx, rz = px - self.x, pz - self.z
      local rd = math.sqrt(rx * rx + rz * rz)
      if rd > 0.4 then
        mx, mz = rx / rd * 0.8, rz / rd * 0.8
        if not aiming then self.ry = math.deg(math.atan2(-mx, -mz)) end
      elseif goal == visit then
        visit = nil
      end
    end
  end

  local sp = spd
  if swimming then sp = sp * 0.5 elseif self.inWater then sp = sp * 0.6 end
  if botStance == 1 then sp = sp * 0.55 elseif botStance == 2 then sp = sp * 0.28 end
  self.x = self.x + mx * sp * dt
  self.z = self.z + mz * sp * dt
  botAtTrees()

  if swimming then
    self.vy = 0
    local target = wy - 0.15 + math.sin(time * 3 + self.x) * 0.05
    self.y = self.y + (target - self.y) * math.min(1, dt * 6)
  else
    if self.grounded and self.vy < 0 then self.vy = 0 end
    self.vy = self.vy - world.gravity * dt
    self.y = self.y + self.vy * dt
    if self.vy <= 0.1 then botStair() end
  end
  if self.y < -8 then
    self.x = home.x
    self.z = home.z
    self.y = groundHeight(home.x, home.z) + 2
    self.vy = 0
  end
  local moving = (mx ~= 0 or mz ~= 0)
  lastMoving = moving
  -- footsteps and swim strokes (you hear them, also from the other side of a wall or another floor)
  if moving and swimming then
    swimSndT = swimSndT - dt
    if swimSndT <= 0 then
      swimSndT = 0.485
      local sdx, sdz = self.x - player.x, self.z - player.z
      local sd = math.sqrt(sdx * sdx + sdz * sdz)
      if sd < 40 then playSound("swim", 0.6 * (1 - sd / 40), 0.9 + math.random() * 0.2, panTo(self.x, self.z)) end
    end
  elseif moving and self.grounded then
    botStep(sp * dt)
  end
  local leanTo = 0
  if swimming then
    -- front crawl, lying flat on the water
    leanTo = -70
    walkT = walkT + dt * (moving and 5 or 2)
    local sw = math.sin(walkT + self.x)
    P.armL.swing = 115 + 35 * sw
    P.armR.swing = 115 - 35 * sw
    P.legL.swing = 14 * math.sin(walkT * 2.2)
    P.legR.swing = -14 * math.sin(walkT * 2.2)
  else
    local pitchUp = 0
    if aiming and foe ~= nil then
      local pdx, pdz = foe.x - self.x, foe.z - self.z
      pitchUp = math.deg(math.atan2((foe.y + 0.1) - (self.y + 0.3), math.sqrt(pdx * pdx + pdz * pdz) + 0.01))
    end
    walkPose(dt, moving and self.grounded, sp, aiming, pitchUp)
  end
  botPose(dt, moving, aiming, foe, swimming)
  if botStance == 2 then leanTo = -88 end
  self.rx = self.rx + (leanTo - self.rx) * math.min(1, dt * 6)
  self.mvSpd = (moving and sp) or 0
  self.mvAim = (aiming and 1) or 0
  self.mvW = botWeaponIndex()
  updateBullets(dt)
end
"""

    private val BR_CAR = """-- A car you can drive. Walk up to it and tap DRIVE. Joystick: up = gas, down = brake and reverse, left / right = steer.
-- DRIVABLE-VEHICLE (this word marks every vehicle for the player script: copies and renamed vehicles can be driven)
SEATS = { { -0.45, -0.3 }, { 0.45, -0.3 }, { -0.45, 0.7 }, { 0.45, 0.7 } }   -- driver, front passenger, rear left, rear right

WOFF = { { -0.98, -0.15, -1.35 }, { 0.98, -0.15, -1.35 }, { -0.98, -0.15, 1.35 }, { 0.98, -0.15, 1.35 } }   -- front left, front right, rear left, rear right

function start()
  speed = 0
  airborne = false
  vyAir = 0
  vyGround = 0
  flipMode = 0      -- 0 normal, 1 rolling over, 2 lying on its roof
  flipKind = "pitch"     -- "pitch": over the nose, "roll": over the side
  flipTo = 0
  flipT = 0
  flipFrom = 0
  flipTimer = 0
  rollDeg = 0       -- how much the body is tilted sideways (the slope across the car, the lean in a corner; 180 = on its roof)
  leanRoll = 0
  leanPitch = 0
  aLongS = 0
  lastSpeed = 0
  tipT = 0
  heading = self.ry
  self.speed = 0
  self.driven = false
  local nm = self.name
  wheels = { find(nm .. " wheel FL"), find(nm .. " wheel FR"), find(nm .. " wheel RL"), find(nm .. " wheel RR") }
  bars = { find(nm .. " steer1"), find(nm .. " steer2") }
  wheelSteer = 0
  placed = false
end

-- puts an object at a spot given in the car's own frame (x right, y up, z back) and turns it
function put(o, lx, ly, lz, nx, nz, cs, sn, cp, sp, ry2, rx2, rz2)
  if o == nil then return end
  if rollDeg ~= 0 then
    -- the car is tilted sideways: its parts turn around the long axis of the car
    local rr = math.rad(rollDeg)
    local cr, sr = math.cos(rr), math.sin(rr)
    lx, ly = lx * cr - ly * sr, lx * sr + ly * cr
    rz2 = (rz2 or 0) + rollDeg
  end
  local y2 = ly * cp - lz * sp
  local z2 = ly * sp + lz * cp
  o.x = nx + lx * cs + z2 * sn
  o.z = nz - lx * sn + z2 * cs
  o.y = self.y + y2
  o.ry = ry2
  o.rx = rx2
  o.rz = rz2
end

CP = { { 0, -2.1 }, { -0.95, -2.1 }, { 0.95, -2.1 }, { -0.95, -0.7 }, { 0.95, -0.7 }, { -0.95, 0.7 }, { 0.95, 0.7 }, { -0.95, 2.1 }, { 0.95, 2.1 }, { 0, 2.1 } }

-- solid ground vehicle: it stops at walls, closed doors and tree trunks (the player script knows where they are)
function blockedAt(pl, x, z, h)
  local r = math.rad(h)
  local cs, sn = math.cos(r), math.sin(r)
  local y0 = self.y + 0.1
  local y1 = self.y + 0.8
  for i = 1, #CP do
    local p = CP[i]
    local wx = x + p[1] * cs + p[2] * sn
    local wz = z - p[1] * sn + p[2] * cs
    if pl.wallAt(wx, y0, wz) or pl.wallAt(wx, y1, wz) or pl.treeAt(wx, y0, wz) then return true end
  end
  return false
end

-- moves from here towards (wx, wz) in small steps so a thin wall cannot be jumped; returns the place reached and whether something stopped it
function slide(pl, wx, wz, h, oldH)
  if pl == nil or pl.wallAt == nil then return wx, wz, false end
  local x0, z0 = self.x, self.z
  local dx, dz = wx - x0, wz - z0
  if dx * dx + dz * dz < 0.000001 and h == oldH then return wx, wz, false end   -- standing still: nothing to test
  local steps = math.max(1, math.min(10, math.ceil(math.sqrt(dx * dx + dz * dz) / 0.3)))
  local nx, nz = x0, z0
  for i = 1, steps do
    local tx, tz = x0 + dx * i / steps, z0 + dz * i / steps
    if blockedAt(pl, tx, tz, h) then
      -- already inside something (not just blocked now)? then let it drive out
      if i == 1 and blockedAt(pl, x0, z0, oldH) then return wx, wz, false end
      return nx, nz, true
    end
    nx, nz = tx, tz
  end
  return nx, nz, false
end

-- landing after a jump: a thud (no damage)
function landHit(pl, v)
  playSound("hit", 0.6, 0.6)      -- only a thud: a landing does no damage
end

-- another player drives this vehicle on his phone: it follows what he sends (mpT, put there by the player script)
mpAge = 0
mpN = -1

function mpA(a, b, k)
  local d = (b - a + 180) % 360 - 180
  return a + d * k
end

function mpFollow(dt)
  local t = self.mpT
  if t == nil then return end
  if t.n ~= mpN then
    mpN = t.n
    mpAge = 0
  else
    mpAge = mpAge + dt
  end
  local e = math.min(mpAge, 0.25)
  local k = math.min(1, dt * 10)
  self.x = self.x + (t.x + (t.vx or 0) * e - self.x) * k
  self.y = self.y + (t.y + (t.vy or 0) * e - self.y) * k
  self.z = self.z + (t.z + (t.vz or 0) * e - self.z) * k
  self.ry = mpA(self.ry, t.ry, k)
  self.rx = mpA(self.rx or 0, t.rx, k)
  self.rz = mpA(self.rz or 0, t.rz, k)
  self.mpSteer = (self.mpSteer or 0) + ((t.ws or 0) - (self.mpSteer or 0)) * k
  if self.kind == "tank" then
    self.mpA1 = mpA(self.mpA1 or (t.a1 or 0), t.a1 or 0, k)
  else
    self.mpA1 = (self.mpA1 or 0) + ((t.a1 or 0) - (self.mpA1 or 0)) * k
  end
  self.mpA2 = (self.mpA2 or 0) + ((t.a2 or 0) - (self.mpA2 or 0)) * k
  self.mpA3 = (self.mpA3 or 0) + ((t.a3 or 0) - (self.mpA3 or 0)) * k
end

-- and you, if you sit in it, go along with the new place
function mpCarry(pl)
  if pl == nil or pl.car ~= self.name then return end
  local st = SEATS[pl.seat or 1]
  if st == nil then return end
  local rr = math.rad(self.ry)
  pl.x = self.x + math.cos(rr) * st[1] + math.sin(rr) * st[2]
  pl.z = self.z - math.sin(rr) * st[1] + math.cos(rr) * st[2]
  pl.y = self.y + (st[3] or 0.43)
  pl.vy = 0
end

function update(dt)
  local pl = find("Player")
  local driven = pl ~= nil and pl.car == self.name and pl.seat == 1
  self.driven = driven
  if self.mpOwner ~= nil and not driven then
    mpFollow(dt)
    mpCarry(pl)
    -- another player drives this car on his phone: the player script puts the body where he says; here only the wheels and the steering wheel follow
    heading = self.ry
    speed = 0
    rollDeg = self.rz or 0
    local rr = math.rad(heading)
    local cs, sn = math.cos(rr), math.sin(rr)
    local pitch = math.rad(self.rx)
    local cp, sp = math.cos(pitch), math.sin(pitch)
    wheelSteer = self.mpSteer or 0
    for i = 1, 4 do
      local w = WOFF[i]
      local yawW = heading
      if i <= 2 then yawW = heading + wheelSteer end
      put(wheels[i], w[1], w[2], w[3], self.x, self.z, cs, sn, cp, sp, yawW, self.rx, 90)
    end
    put(bars[1], -0.45, 0.62, -0.62, self.x, self.z, cs, sn, cp, sp, heading, self.rx - 20, 0)
    put(bars[2], -0.45, 0.62, -0.62, self.x, self.z, cs, sn, cp, sp, heading, self.rx - 20, 0)
    return
  end
  self.flipped = flipMode ~= 0
  crashT = (crashT or 0) - dt
  if self.wheelsDirty then self.wheelsDirty = false; placed = false end   -- a tyre was shot: put the wheels again
  -- parked and still: nothing to do (this saves a lot of work when there are many vehicles)
  if not driven and speed == 0 and placed and not airborne and flipMode ~= 1 and wheelSteer * wheelSteer < 0.01 then return end
  -- shot tyres: the car is slower, pulls to the side of the flat tyre and shakes
  local nf = 0
  local lf, rf = 0, 0
  for i = 1, 4 do
    if self["flat" .. i] then
      nf = nf + 1
      if i == 1 or i == 3 then lf = lf + 1 else rf = rf + 1 end
    end
  end
  local throttle = 0
  local steer = 0
  if driven and input.joyActive and not self.engineOff then
    throttle = input.joyY
    steer = input.joyX
  end
  if airborne or flipMode ~= 0 then      -- in the air, and when it lies on its roof, there is no gas, no brake and no steering
    throttle = 0
    steer = 0
  end
  if throttle > 0.1 then
    local a = 15 * throttle * (1 - 0.15 * nf)
    if speed < 0 then a = a + 14 end
    speed = speed + a * dt
  elseif throttle < -0.1 then
    if speed > 0.5 then
      speed = speed - 24 * dt
    else
      speed = speed + 11 * throttle * dt
    end
  else
    local drag = (airborne and 0.4 or 7) * dt
    if speed > 0 then speed = math.max(0, speed - drag) else speed = math.min(0, speed + drag) end
  end
  speed = math.max(-9, math.min(30 * (1 - 0.2 * nf), speed))
  local dir = 1
  if speed < 0 then dir = -1 end
  local oldHeading = heading
  -- the tyres hold only so much sideways acceleration (about 11 m/s2): at high speed the car turns less (it understeers), like a real car
  local rate = steer * 62 * math.min(1, math.abs(speed) / 7)
  local maxRate = math.deg(11 / math.max(math.abs(speed), 1))
  if rate > maxRate then rate = maxRate elseif rate < -maxRate then rate = -maxRate end
  heading = heading - rate * dir * dt
  if nf > 0 then
    local k = math.min(1, math.abs(speed) / 8)
    heading = heading + (lf - rf) * 12 * k * dir * dt + (math.random() - 0.5) * nf * 40 * k * dt
  end
  local r = math.rad(heading)
  local fx = -math.sin(r)
  local fz = -math.cos(r)
  local nx, nz, hit = slide(pl, self.x + fx * speed * dt, self.z + fz * speed * dt, heading, oldHeading)
  if hit then
    if math.abs(speed) > 4 and (crashT or 0) <= 0 then
      crashT = 0.6   -- one crash sound and one hurt per 0.6 s, not one per frame
      playSound("hit", 0.7, 0.6)
      -- a hard crash hurts the people inside
      if pl ~= nil and pl.car == self.name and math.abs(speed) > 14 then pl.hp = pl.hp - (math.abs(speed) - 14) * 1.5 end
    end
    -- a very hard crash can roll the car over (a wall, a rock, a tree at high speed)
    if math.abs(speed) > 26 and flipMode == 0 and not airborne and math.random() < 0.25 then
      flipMode = 1
      flipKind = "roll"
      flipT = 0
      flipFrom = rollDeg
      if math.random() < 0.5 then flipTo = 90 else flipTo = -90 end      -- onto its side
      log("The car rolled over!")
    end
    speed = -speed * 0.25
    if blockedAt(pl, nx, nz, heading) then   -- the turn itself ran into something: keep the old heading
      heading = oldHeading
      r = math.rad(heading)
    end
  end
  self.ry = heading
  local gF = groundHeight(nx + fx * 1.9, nz + fz * 1.9)
  local gB = groundHeight(nx - fx * 1.9, nz - fz * 1.9)
  local g = groundHeight(nx, nz)
  if gF ~= nil and gB ~= nil and g ~= nil then
    local gnd = math.max(g, (gF + gB) / 2) + 0.55
    local grav = world.gravity or 20
    if flipMode == 1 then
      -- the car tumbles over (forward over the nose, or sideways) and lands on its roof
      flipT = flipT + dt
      local k = math.min(1, flipT / 0.9)
      if flipKind == "roll" then
        self.rx = math.deg(math.atan2(gF - gB, 3.8))
        rollDeg = flipFrom + (flipTo - flipFrom) * k
      else
        self.rx = flipFrom + (-180 - flipFrom) * k
        rollDeg = 0
      end
      self.y = gnd + 0.9 * math.sin(3.14159 * k) + 0.45 * k
      speed = speed * (1 - 1.2 * dt)
      if k >= 1 then
        flipMode = 2
        flipTimer = 0
        playSound("hit", 0.9, 0.5)
      end
    elseif flipMode == 2 then
      -- on its roof like in PUBG: it stays like this (it is never put back on its wheels) and it cannot be driven; it slides to a stop
      if flipKind == "roll" then
        self.rx = math.deg(math.atan2(gF - gB, 3.8))
        rollDeg = flipTo
      else
        self.rx = -180
        rollDeg = 0
      end
      self.y = gnd + 0.45
    elseif airborne then
      -- in the air: gravity pulls it down, it keeps its speed and its direction, and the nose follows the way it flies
      vyAir = vyAir - grav * dt
      local ny = self.y + vyAir * dt
      if self.waterY ~= nil and ny < self.waterY then
        -- it falls into water: a splash, and the water slows the fall (no hard landing on the bottom)
        if self.y >= self.waterY then playSound("splash", 0.9, 0.8) end
        vyAir = math.max(vyAir * (1 - 5 * dt), -5)
        ny = self.y + vyAir * dt
      end
      local want = math.deg(math.atan2(vyAir, math.max(1, math.abs(speed))))
      self.rx = self.rx + (want - self.rx) * math.min(1, 3 * dt)
      if ny <= gnd then
        -- it lands
        local hitV = -vyAir
        ny = gnd
        local airRx = self.rx
        local slope = math.deg(math.atan2(gF - gB, 3.8))
        airborne = false
        vyGround = 0
        vyAir = 0
        if airRx - slope < -48 and hitV > 9 then
          -- it comes down too steeply on its nose: it flips over and cannot be driven any more
          flipMode = 1
          flipKind = "pitch"
          flipT = 0
          flipFrom = airRx
          log("The car flipped over!")
        else
          self.rx = slope
          if hitV > 7 then landHit(pl, hitV) end
        end
      end
      self.y = ny
    else
      -- on the ground it follows the hills; but when the ground drops away faster than gravity pulls (a crest, a ramp) and it is fast, it takes off
      local ballistic = self.y + vyGround * dt - 0.5 * grav * dt * dt
      if math.abs(speed) > 6 and gnd < ballistic - 0.15 then
        airborne = true
        vyAir = vyGround
        self.y = ballistic
      else
        self.rx = math.deg(math.atan2(gF - gB, 3.8))
        vyGround = math.max(-25, math.min(25, (gnd - self.y) / dt))
        self.y = gnd
      end
    end
  end
  -- how the body sits: it banks with the slope across the car, leans in a corner, dips when you brake and squats when you accelerate (springs);
  -- on a steep slope across the car, or leaning too much on a slope, a fast car rolls over
  if flipMode == 0 and not airborne then
    local cr0, sr0 = math.cos(r), math.sin(r)
    local gR = groundHeight(nx + cr0, nz - sr0)
    local gL = groundHeight(nx - cr0, nz + sr0)
    local slopeRoll = 0
    if gR ~= nil and gL ~= nil then slopeRoll = math.deg(math.atan2(gR - gL, 2.0)) end
    local aL = (speed - lastSpeed) / math.max(dt, 0.001)
    lastSpeed = speed
    aLongS = aLongS + (aL - aLongS) * math.min(1, 5 * dt)
    -- the body sits on springs: it dips when you brake, squats when you accelerate and leans into a corner, with a little overshoot, then settles
    local aSigned = speed * math.rad(rate)      -- the sideways acceleration of the turn (m/s2), with the sign of the lean
    local pitchTarget = math.max(-4, math.min(4, aLongS * 0.12))
    leanVelP = (leanVelP or 0) + ((pitchTarget - leanPitch) * 70 - (leanVelP or 0) * 9) * dt
    leanPitch = leanPitch + leanVelP * dt
    local latTarget = math.max(-8, math.min(8, 0.7 * aSigned))
    leanVelR = (leanVelR or 0) + ((latTarget - leanRoll) * 70 - (leanVelR or 0) * 9) * dt
    leanRoll = leanRoll + leanVelR * dt
    rollDeg = math.max(-30, math.min(30, slopeRoll * 0.9)) + leanRoll
    self.rx = self.rx + leanPitch
    -- Rollover like a real car: it tips over when the sideways load is more than its width allows. The load in g is the slope across the car
    -- plus the sideways acceleration of the turn (the tyres hold about 1.1 g, a car about 1.25 g wide). So a car does NOT roll on flat ground
    -- just by steering hard (the tyres slide first, it understeers); it rolls on a steep slope across, or in a hard turn downhill, or when it
    -- is hit (a crash at speed, a bad landing).
    local tipLoad = math.tan(math.rad(slopeRoll)) + aSigned / 9.81
    if math.abs(tipLoad) > 1.6 and math.abs(speed) > 9 then
      tipT = tipT + dt
      if tipT > 0.6 then
        flipMode = 1
        flipKind = "roll"
        flipT = 0
        flipFrom = rollDeg
        -- it lands on its side; very fast, it goes on onto its roof
        local deg = 90
        if math.abs(speed) > 24 then deg = 180 end
        if tipLoad > 0 then flipTo = deg else flipTo = -deg end
        tipT = 0
        log("The car rolled over!")
      end
    else
      tipT = 0
    end
  elseif flipMode == 0 then
    rollDeg = rollDeg * (1 - math.min(1, 3 * dt))      -- in the air the body comes level again
  end
  self.rz = rollDeg
  self.x = nx
  self.z = nz
  self.speed = speed
  -- whoever sits in the car is carried along with the NEW position (reading it in the player script would be one frame late)
  if pl ~= nil and pl.car == self.name then
    local st = SEATS[pl.seat or 1]
    pl.x = nx + math.cos(r) * st[1] + math.sin(r) * st[2]
    pl.z = nz - math.sin(r) * st[1] + math.cos(r) * st[2]
    pl.y = self.y + 0.43
    pl.vy = 0
  end
  if self.waterY ~= nil and self.y < self.waterY then speed = speed * (1 - 1.5 * dt) end

  -- the front wheels turn when you steer, and the steering wheel turns too
  local target = -steer * 32
  wheelSteer = wheelSteer + (target - wheelSteer) * math.min(1, dt * 8)
  self.wsteer = wheelSteer      -- the other players read this to turn the wheels the same
  if driven or self.mpOwner ~= nil or math.abs(speed) > 0.01 or math.abs(wheelSteer) > 0.1 or not placed then
    placed = true
    local cs, sn = math.cos(r), math.sin(r)
    local pitch = math.rad(self.rx)
    local cp, sp = math.cos(pitch), math.sin(pitch)
    for i = 1, 4 do
      local w = WOFF[i]
      local yawW = heading
      if i <= 2 then yawW = heading + wheelSteer end
      local wy = w[2]
      if self["flat" .. i] then wy = wy - 0.12 end   -- a flat tyre sits lower
      put(wheels[i], w[1], wy, w[3], nx, nz, cs, sn, cp, sp, yawW, self.rx, 90)
    end
    local roll = -wheelSteer * 3
    put(bars[1], -0.45, 0.62, -0.62, nx, nz, cs, sn, cp, sp, heading, self.rx - 20, roll)
    put(bars[2], -0.45, 0.62, -0.62, nx, nz, cs, sn, cp, sp, heading, self.rx - 20, roll)
  end
end

function oncollide(other)
  if math.abs(speed) > 3 then
    if self.driven and math.abs(speed) > 7 and other.hp ~= nil then other.hp = other.hp - 40 end
    speed = speed * 0.4
  end
end
"""

    private val BR_BIKE = """-- A motorcycle for two. Walk up and tap DRIVE (rider) or SEAT (passenger). Joystick: up = gas, down = brake and reverse, left / right = steer.
-- DRIVABLE-VEHICLE (this word marks every vehicle for the player script: copies and renamed vehicles can be driven)
SEATS = { { 0, 0.25, 0.46 }, { 0, 0.7, 0.46 } }

function start()
  speed = 0
  airborne = false
  vyAir = 0
  vyGround = 0
  heading = self.ry
  self.speed = 0
  self.driven = false
  self.kind = "bike"
  self.nseats = 2
  self.seatsDef = SEATS
  self.camDist = 5.5
  self.legSwing = 60
  local nm = self.name
  fw = find(nm .. " wheel F")
  fork = find(nm .. " fork")
  bar = find(nm .. " bar")
  wheelSteer = 0
  placed = false
end

-- puts an object at a spot given in the vehicle's own frame (x right, y up, z back) and turns it
function put(o, lx, ly, lz, nx, nz, cs, sn, cp, sp, ry2, rx2, rz2)
  if o == nil then return end
  local y2 = ly * cp - lz * sp
  local z2 = ly * sp + lz * cp
  o.x = nx + lx * cs + z2 * sn
  o.z = nz - lx * sn + z2 * cs
  o.y = self.y + y2
  o.ry = ry2
  o.rx = rx2
  o.rz = rz2
end

CP = { { 0, -1 }, { 0, 1 }, { -0.3, 0 }, { 0.3, 0 }, { 0, 0 } }

-- solid ground vehicle: it stops at walls, closed doors and tree trunks (the player script knows where they are)
function blockedAt(pl, x, z, h)
  local r = math.rad(h)
  local cs, sn = math.cos(r), math.sin(r)
  local y0 = self.y + 0.1
  local y1 = self.y + 0.8
  for i = 1, #CP do
    local p = CP[i]
    local wx = x + p[1] * cs + p[2] * sn
    local wz = z - p[1] * sn + p[2] * cs
    if pl.wallAt(wx, y0, wz) or pl.wallAt(wx, y1, wz) or pl.treeAt(wx, y0, wz) then return true end
  end
  return false
end

-- moves from here towards (wx, wz) in small steps so a thin wall cannot be jumped; returns the place reached and whether something stopped it
function slide(pl, wx, wz, h, oldH)
  if pl == nil or pl.wallAt == nil then return wx, wz, false end
  local x0, z0 = self.x, self.z
  local dx, dz = wx - x0, wz - z0
  if dx * dx + dz * dz < 0.000001 and h == oldH then return wx, wz, false end   -- standing still: nothing to test
  local steps = math.max(1, math.min(10, math.ceil(math.sqrt(dx * dx + dz * dz) / 0.3)))
  local nx, nz = x0, z0
  for i = 1, steps do
    local tx, tz = x0 + dx * i / steps, z0 + dz * i / steps
    if blockedAt(pl, tx, tz, h) then
      -- already inside something (not just blocked now)? then let it drive out
      if i == 1 and blockedAt(pl, x0, z0, oldH) then return wx, wz, false end
      return nx, nz, true
    end
    nx, nz = tx, tz
  end
  return nx, nz, false
end

-- landing after a jump: a thud (no damage)
function landHit(pl, v)
  playSound("hit", 0.6, 0.6)      -- only a thud: a landing does no damage
end

-- another player drives this vehicle on his phone: it follows what he sends (mpT, put there by the player script)
mpAge = 0
mpN = -1

function mpA(a, b, k)
  local d = (b - a + 180) % 360 - 180
  return a + d * k
end

function mpFollow(dt)
  local t = self.mpT
  if t == nil then return end
  if t.n ~= mpN then
    mpN = t.n
    mpAge = 0
  else
    mpAge = mpAge + dt
  end
  local e = math.min(mpAge, 0.25)
  local k = math.min(1, dt * 10)
  self.x = self.x + (t.x + (t.vx or 0) * e - self.x) * k
  self.y = self.y + (t.y + (t.vy or 0) * e - self.y) * k
  self.z = self.z + (t.z + (t.vz or 0) * e - self.z) * k
  self.ry = mpA(self.ry, t.ry, k)
  self.rx = mpA(self.rx or 0, t.rx, k)
  self.rz = mpA(self.rz or 0, t.rz, k)
  self.mpSteer = (self.mpSteer or 0) + ((t.ws or 0) - (self.mpSteer or 0)) * k
  if self.kind == "tank" then
    self.mpA1 = mpA(self.mpA1 or (t.a1 or 0), t.a1 or 0, k)
  else
    self.mpA1 = (self.mpA1 or 0) + ((t.a1 or 0) - (self.mpA1 or 0)) * k
  end
  self.mpA2 = (self.mpA2 or 0) + ((t.a2 or 0) - (self.mpA2 or 0)) * k
  self.mpA3 = (self.mpA3 or 0) + ((t.a3 or 0) - (self.mpA3 or 0)) * k
end

-- and you, if you sit in it, go along with the new place
function mpCarry(pl)
  if pl == nil or pl.car ~= self.name then return end
  local st = SEATS[pl.seat or 1]
  if st == nil then return end
  local rr = math.rad(self.ry)
  pl.x = self.x + math.cos(rr) * st[1] + math.sin(rr) * st[2]
  pl.z = self.z - math.sin(rr) * st[1] + math.cos(rr) * st[2]
  pl.y = self.y + (st[3] or 0.43)
  pl.vy = 0
end

function update(dt)
  local pl = find("Player")
  local driven = pl ~= nil and pl.car == self.name and pl.seat == 1
  self.driven = driven
  if self.mpOwner ~= nil and not driven then
    mpFollow(dt)
    mpCarry(pl)
    -- another player rides this bike on his phone: the player script puts the body where he says; here only the front wheel, the fork and the handlebar follow
    heading = self.ry
    speed = 0
    local rr = math.rad(heading)
    local cs, sn = math.cos(rr), math.sin(rr)
    local pitch = math.rad(self.rx)
    local cp, sp = math.cos(pitch), math.sin(pitch)
    wheelSteer = self.mpSteer or 0
    local yw = heading + wheelSteer
    put(fw, 0, -0.27, -0.85, self.x, self.z, cs, sn, cp, sp, yw, self.rx, 90)
    put(fork, 0, 0.0, -0.85, self.x, self.z, cs, sn, cp, sp, yw, self.rx, 0)
    put(bar, 0, 0.5, -0.75, self.x, self.z, cs, sn, cp, sp, yw, self.rx, 0)
    return
  end
  crashT = (crashT or 0) - dt
  -- parked and still: nothing to do (this saves a lot of work when there are many vehicles)
  if not driven and speed == 0 and placed and not airborne and wheelSteer * wheelSteer < 0.01 then return end
  local throttle = 0
  local steer = 0
  if driven and input.joyActive and not self.engineOff then
    throttle = input.joyY
    steer = input.joyX
  end
  if airborne then      -- in the air there is no gas, no brake and no steering
    throttle = 0
    steer = 0
  end
  if throttle > 0.1 then
    local a = 20 * throttle
    if speed < 0 then a = a + 16 end
    speed = speed + a * dt
  elseif throttle < -0.1 then
    if speed > 0.5 then
      speed = speed - 28 * dt
    else
      speed = speed + 9 * throttle * dt
    end
  else
    local drag = (airborne and 0.4 or 6) * dt
    if speed > 0 then speed = math.max(0, speed - drag) else speed = math.min(0, speed + drag) end
  end
  speed = math.max(-5, math.min(36, speed))
  local dir = 1
  if speed < 0 then dir = -1 end
  local oldHeading = heading
  heading = heading - steer * 80 * math.min(1, math.abs(speed) / 6) * dir * dt
  local r = math.rad(heading)
  local fx = -math.sin(r)
  local fz = -math.cos(r)
  local nx, nz, hit = slide(pl, self.x + fx * speed * dt, self.z + fz * speed * dt, heading, oldHeading)
  if hit then
    if math.abs(speed) > 4 and (crashT or 0) <= 0 then
      crashT = 0.6   -- one crash sound and one hurt per 0.6 s, not one per frame
      playSound("hit", 0.7, 0.6)
      -- a hard crash hurts the people inside
      if pl ~= nil and pl.car == self.name and math.abs(speed) > 14 then pl.hp = pl.hp - (math.abs(speed) - 14) * 1.5 end
    end
    speed = -speed * 0.25
    if blockedAt(pl, nx, nz, heading) then   -- the turn itself ran into something: keep the old heading
      heading = oldHeading
      r = math.rad(heading)
    end
  end
  self.ry = heading
  local gF = groundHeight(nx + fx * 0.85, nz + fz * 0.85)
  local gB = groundHeight(nx - fx * 0.85, nz - fz * 0.85)
  local g = groundHeight(nx, nz)
  if gF ~= nil and gB ~= nil and g ~= nil then
    local gnd = math.max(g, (gF + gB) / 2) + 0.62
    local grav = world.gravity or 20
    if airborne then
      -- in the air: gravity pulls it down, it keeps its speed and its direction, and the nose follows the way it flies
      vyAir = vyAir - grav * dt
      local ny = self.y + vyAir * dt
      if self.waterY ~= nil and ny < self.waterY then
        -- it falls into water: a splash, and the water slows the fall (no hard landing on the bottom)
        if self.y >= self.waterY then playSound("splash", 0.9, 0.8) end
        vyAir = math.max(vyAir * (1 - 5 * dt), -5)
        ny = self.y + vyAir * dt
      end
      local want = math.deg(math.atan2(vyAir, math.max(1, math.abs(speed))))
      self.rx = self.rx + (want - self.rx) * math.min(1, 3 * dt)
      if ny <= gnd then
        -- it lands
        local hitV = -vyAir
        ny = gnd
        self.rx = math.deg(math.atan2(gF - gB, 1.7))
        airborne = false
        vyGround = 0
        vyAir = 0
        if hitV > 7 then landHit(pl, hitV) end
      end
      self.y = ny
    else
      -- on the ground it follows the hills; but when the ground drops away faster than gravity pulls (a crest, a ramp) and it is fast, it takes off
      local ballistic = self.y + vyGround * dt - 0.5 * grav * dt * dt
      if math.abs(speed) > 6 and gnd < ballistic - 0.15 then
        airborne = true
        vyAir = vyGround
        self.y = ballistic
      else
        self.rx = math.deg(math.atan2(gF - gB, 1.7))
        vyGround = math.max(-25, math.min(25, (gnd - self.y) / dt))
        self.y = gnd
      end
    end
  end
  self.x = nx
  self.z = nz
  self.speed = speed
  if self.waterY ~= nil and self.y < self.waterY then speed = speed * (1 - 1.5 * dt) end
  -- riders are carried with the NEW position (reading it in the player script would be a frame late)
  if pl ~= nil and pl.car == self.name then
    local st = SEATS[pl.seat or 1]
    pl.x = nx + math.cos(r) * st[1] + math.sin(r) * st[2]
    pl.z = nz - math.sin(r) * st[1] + math.cos(r) * st[2]
    pl.y = self.y + st[3]
    pl.vy = 0
  end
  -- the front wheel, the fork and the handlebar turn with the steering
  local target = -steer * 28
  wheelSteer = wheelSteer + (target - wheelSteer) * math.min(1, dt * 8)
  self.wsteer = wheelSteer      -- the other players read this to turn the wheels the same
  if driven or self.mpOwner ~= nil or math.abs(speed) > 0.01 or math.abs(wheelSteer) > 0.1 or not placed then
    placed = true
    local cs, sn = math.cos(r), math.sin(r)
    local pitch = math.rad(self.rx)
    local cp, sp = math.cos(pitch), math.sin(pitch)
    local yw = heading + wheelSteer
    put(fw, 0, -0.27, -0.85, nx, nz, cs, sn, cp, sp, yw, self.rx, 90)
    put(fork, 0, 0.0, -0.85, nx, nz, cs, sn, cp, sp, yw, self.rx, 0)
    put(bar, 0, 0.5, -0.75, nx, nz, cs, sn, cp, sp, yw, self.rx, 0)
  end
end

function oncollide(other)
  if math.abs(speed) > 3 then
    if self.driven and math.abs(speed) > 7 and other.hp ~= nil then other.hp = other.hp - 40 end
    speed = speed * 0.4
  end
end
"""

    private val BR_HELI = """-- A helicopter. Walk up and tap DRIVE (pilot) or SEAT (passenger). The pilot: joystick up / down = forward / back, left / right = turn, CLIMB / DESCEND = height.
-- DRIVABLE-VEHICLE (this word marks every vehicle for the player script: copies and renamed vehicles can be driven)
SEATS = { { -0.4, -0.55, 0.47 }, { 0.4, -0.55, 0.47 }, { -0.4, 0.55, 0.47 }, { 0.4, 0.55, 0.47 } }
HELI_CLIMB = 7       -- how fast CLIMB / DESCEND go (m/s)

function start()
  speed = 0
  vy = 0
  heading = self.ry
  rotor = 0
  spin = 0
  self.speed = 0
  self.driven = false
  self.agl = 0
  self.kind = "heli"
  self.nseats = 4
  self.seatsDef = SEATS
  self.camDist = 11
  self.legSwing = 80
  local nm = self.name
  r1 = find(nm .. " rotor1")
  r2 = find(nm .. " rotor2")
  tailR = find(nm .. " tailrotor")
  placed = false
  padLift = math.max(0, self.y - ((groundHeight(self.x, self.z) or 0) + 0.85))   -- it stands on a pad a little above the ground
end

function put(o, lx, ly, lz, nx, nz, cs, sn, cp, sp, ry2, rx2, rz2)
  if o == nil then return end
  local y2 = ly * cp - lz * sp
  local z2 = ly * sp + lz * cp
  o.x = nx + lx * cs + z2 * sn
  o.z = nz - lx * sn + z2 * cs
  o.y = self.y + y2
  o.ry = ry2
  o.rx = rx2
  o.rz = rz2
end

-- the helicopter stops at walls, roofs and tree trunks (the player script knows where they are)
CP = { { 0, -1.8 }, { -1, -0.5 }, { 1, -0.5 }, { -1, 0.8 }, { 1, 0.8 }, { 0, 2 }, { 0, 3.5 }, { 0, 4.6 } }
LP = { { -1, -0.5 }, { 1, -0.5 }, { -1, 0.8 }, { 1, 0.8 }, { 0, -1.8 }, { 0, 2 } }   -- where the skids stand (for roofs)

function blockedAt(pl, x, y, z, h)
  local r = math.rad(h)
  local cs, sn = math.cos(r), math.sin(r)
  for i = 1, #CP do
    local p = CP[i]
    local wx = x + p[1] * cs + p[2] * sn
    local wz = z - p[1] * sn + p[2] * cs
    if pl.wallAt(wx, y - 0.3, wz) or pl.wallAt(wx, y + 0.5, wz) or pl.treeAt(wx, y - 0.3, wz) or pl.treeAt(wx, y + 0.5, wz) then return true end
  end
  -- the rotor hub
  if pl.wallAt(x - 0.3 * sn, y + 2.45, z - 0.3 * cs) then return true end
  return false
end

-- moves from here towards (wx, wz) in small steps so a thin wall cannot be jumped; returns the place reached and whether something stopped it
function slide(pl, wx, wz, h, oldH)
  if pl == nil or pl.wallAt == nil then return wx, wz, false end
  local x0, z0 = self.x, self.z
  local dx, dz = wx - x0, wz - z0
  if dx * dx + dz * dz < 0.000001 and h == oldH then return wx, wz, false end   -- standing still: nothing to test
  local steps = math.max(1, math.min(10, math.ceil(math.sqrt(dx * dx + dz * dz) / 0.3)))
  local nx, nz = x0, z0
  for i = 1, steps do
    local tx, tz = x0 + dx * i / steps, z0 + dz * i / steps
    if blockedAt(pl, tx, self.y, tz, h) then
      if i == 1 and blockedAt(pl, x0, self.y, z0, oldH) then return wx, wz, false end   -- already inside something: let it fly out
      return nx, nz, true
    end
    nx, nz = tx, tz
  end
  return nx, nz, false
end

-- another player drives this vehicle on his phone: it follows what he sends (mpT, put there by the player script)
mpAge = 0
mpN = -1

function mpA(a, b, k)
  local d = (b - a + 180) % 360 - 180
  return a + d * k
end

function mpFollow(dt)
  local t = self.mpT
  if t == nil then return end
  if t.n ~= mpN then
    mpN = t.n
    mpAge = 0
  else
    mpAge = mpAge + dt
  end
  local e = math.min(mpAge, 0.25)
  local k = math.min(1, dt * 10)
  self.x = self.x + (t.x + (t.vx or 0) * e - self.x) * k
  self.y = self.y + (t.y + (t.vy or 0) * e - self.y) * k
  self.z = self.z + (t.z + (t.vz or 0) * e - self.z) * k
  self.ry = mpA(self.ry, t.ry, k)
  self.rx = mpA(self.rx or 0, t.rx, k)
  self.rz = mpA(self.rz or 0, t.rz, k)
  self.mpSteer = (self.mpSteer or 0) + ((t.ws or 0) - (self.mpSteer or 0)) * k
  if self.kind == "tank" then
    self.mpA1 = mpA(self.mpA1 or (t.a1 or 0), t.a1 or 0, k)
  else
    self.mpA1 = (self.mpA1 or 0) + ((t.a1 or 0) - (self.mpA1 or 0)) * k
  end
  self.mpA2 = (self.mpA2 or 0) + ((t.a2 or 0) - (self.mpA2 or 0)) * k
  self.mpA3 = (self.mpA3 or 0) + ((t.a3 or 0) - (self.mpA3 or 0)) * k
end

-- and you, if you sit in it, go along with the new place
function mpCarry(pl)
  if pl == nil or pl.car ~= self.name then return end
  local st = SEATS[pl.seat or 1]
  if st == nil then return end
  local rr = math.rad(self.ry)
  pl.x = self.x + math.cos(rr) * st[1] + math.sin(rr) * st[2]
  pl.z = self.z - math.sin(rr) * st[1] + math.cos(rr) * st[2]
  pl.y = self.y + (st[3] or 0.43)
  pl.vy = 0
end

function update(dt)
  local pl = find("Player")
  local pilot = pl ~= nil and pl.car == self.name and pl.seat == 1
  self.driven = pilot
  if self.mpOwner ~= nil and not self.driven then
    mpFollow(dt)
    mpCarry(pl)
    -- another player flies this helicopter on his phone: the player script puts it where he says; here only the rotors spin
    heading = self.ry
    speed = 0
    rotor = self.mpA1 or 0
    spin = spin + rotor * 1500 * dt
    local rr = math.rad(heading)
    local cs, sn = math.cos(rr), math.sin(rr)
    local pitch = math.rad(self.rx)
    local cp, sp = math.cos(pitch), math.sin(pitch)
    put(r1, 0, 2.45, -0.3, self.x, self.z, cs, sn, cp, sp, heading + spin, self.rx, 0)
    put(r2, 0, 2.45, -0.3, self.x, self.z, cs, sn, cp, sp, heading + spin, self.rx, 0)
    put(tailR, 0.2, 0.6, 4.5, self.x, self.z, cs, sn, cp, sp, heading, self.rx + spin * 1.3, 0)
    return
  end
  local fwd = 0
  local turn = 0
  local climb = 0
  if pilot then
    if input.joyActive then
      fwd = input.joyY
      turn = input.joyX
    end
    if input.buttons["Climb"] then climb = 1 end
    if input.buttons["Descend"] then climb = -1 end
  end
  -- the rotor spins up while the pilot sits in
  local rt = 0
  if pilot then rt = 1 end
  rotor = rotor + (rt - rotor) * math.min(1, dt * 0.6)
  if rt == 0 and rotor < 0.03 then rotor = 0 end
  local flying = rotor > 0.8
  local top = 40
  crashT = (crashT or 0) - dt
  local oldHeading = heading
  if flying then
    vy = vy + (climb * HELI_CLIMB - vy) * math.min(1, dt * 2)      -- CLIMB / DESCEND: the vertical speed in m/s (there is no height limit)
    speed = speed + (fwd * top - speed) * math.min(1, dt * 0.9)
    heading = heading - turn * 70 * dt
  else
    vy = vy - 12 * dt
    speed = speed * math.max(0, 1 - dt * 2)
  end
  local r = math.rad(heading)
  local fx = -math.sin(r)
  local fz = -math.cos(r)
  local nx, nz, hit = slide(pl, self.x + fx * speed * dt, self.z + fz * speed * dt, heading, oldHeading)
  local ny = self.y + vy * dt
  if hit then
    if math.abs(speed) > 4 and (crashT or 0) <= 0 then
      crashT = 0.6   -- one crash sound and one hurt per 0.6 s, not one per frame
      playSound("hit", 0.8, 0.5)
      -- a hard crash hurts the people inside
      if pl ~= nil and pl.car == self.name and math.abs(speed) > 14 then pl.hp = pl.hp - (math.abs(speed) - 14) * 1.5 end
    end
    speed = -speed * 0.25
    if blockedAt(pl, nx, self.y, nz, heading) then   -- the turn itself ran into something: keep the old heading
      heading = oldHeading
      r = math.rad(heading)
    end
  end
  -- up into a ceiling or down onto a roof: it stops there
  if pl ~= nil and pl.wallAt ~= nil and vy > 0.3 and blockedAt(pl, nx, ny, nz, heading) and not blockedAt(pl, nx, self.y, nz, heading) then
    if pl.car == self.name and math.abs(vy) > 9 then pl.hp = pl.hp - (math.abs(vy) - 9) * 3 end
    ny = self.y
    vy = 0
  end
  local gh = groundHeight(nx, nz)
  -- the floor is the ground, or the roof / wall top under the skids: the helicopter can land on a roof
  local floorY = gh or 0
  local lift = padLift
  if pl ~= nil and pl.roofAt ~= nil then
    local hcs, hsn = math.cos(r), math.sin(r)
    for i = 1, #LP do
      local q = LP[i]
      local rt = pl.roofAt(nx + q[1] * hcs + q[2] * hsn, self.y - 0.25, nz - q[1] * hsn + q[2] * hcs)
      if rt ~= nil and rt > floorY then floorY = rt end
    end
  end
  if floorY > (gh or 0) + 0.3 then
    lift = 0
    self.roof = true
  else
    self.roof = false
  end
  local minY = floorY + 0.85 + lift
  if ny <= minY then
    ny = minY
    if vy < 0 then vy = 0 end
  end
  self.ry = heading
  self.rx = -(speed / top) * 12
  self.x = nx
  self.y = ny
  self.z = nz
  self.speed = speed
  self.agl = ny - minY
  -- passengers and the pilot are carried with the NEW position
  if pl ~= nil and pl.car == self.name then
    local st = SEATS[pl.seat or 1]
    pl.x = nx + math.cos(r) * st[1] + math.sin(r) * st[2]
    pl.z = nz - math.sin(r) * st[1] + math.cos(r) * st[2]
    pl.y = ny + st[3]
    pl.vy = 0
  end
  -- the rotors
  spin = spin + rotor * 1500 * dt
  self.aux1 = rotor      -- the other players read this to spin the rotor the same
  if rotor > 0.01 or math.abs(speed) > 0.01 or math.abs(vy) > 0.01 or not placed then
    placed = true
    local cs, sn = math.cos(r), math.sin(r)
    local pitch = math.rad(self.rx)
    local cp, sp = math.cos(pitch), math.sin(pitch)
    put(r1, 0, 2.45, -0.3, nx, nz, cs, sn, cp, sp, heading + spin, self.rx, 0)
    put(r2, 0, 2.45, -0.3, nx, nz, cs, sn, cp, sp, heading + spin, self.rx, 0)
    put(tailR, 0.2, 0.6, 4.5, nx, nz, cs, sn, cp, sp, heading, self.rx + spin * 1.3, 0)
  end
end

function oncollide(other)
  if math.abs(speed) > 6 then speed = speed * 0.5 end
end
"""

    private val BR_PLANE = """-- A small plane for two. Walk up and tap DRIVE (pilot) or SEAT (passenger).
-- DRIVABLE-VEHICLE (this word marks every vehicle for the player script: copies and renamed vehicles can be driven)
-- Joystick up / down = engine power up / down (down also brakes on the ground), left / right = steer on the ground, bank and turn in the air.
-- Take off: full power along the runway; at speed it lifts off (or hold CLIMB). CLIMB / DESCEND = nose up / down. Too slow in the air and it stalls.
-- Land gently, stop, then tap DRIVE to get out.
SEATS = { { 0, -0.2, 0.7 }, { 0, 1.2, 0.7 } }
H = 1.22   -- the height of the middle of the plane over the ground when it stands on its wheels

function clamp(v, a, b)
  if v < a then return a end
  if v > b then return b end
  return v
end

function start()
  speed = 0
  thr = 0
  vy = 0
  heading = self.ry
  pitch = 0
  roll = 0
  spin = 0
  ps = 0
  air = false
  self.speed = 0
  self.driven = false
  self.agl = 0
  self.kind = "plane"
  self.nseats = 2
  self.seatsDef = SEATS
  self.camDist = 15
  self.legSwing = 80
  local nm = self.name
  blade1 = find(nm .. " prop1")
  blade2 = find(nm .. " prop2")
  placed = false
  crashT = 0
end

function put(o, lx, ly, lz, nx, nz, cs, sn, cp, sp, ry2, rx2, rz2)
  if o == nil then return end
  local y2 = ly * cp - lz * sp
  local z2 = ly * sp + lz * cp
  o.x = nx + lx * cs + z2 * sn
  o.z = nz - lx * sn + z2 * cs
  o.y = self.y + y2
  o.ry = ry2
  o.rx = rx2
  o.rz = rz2
end

-- nose, wing tips, tail: the plane stops at walls and tree trunks (the player script knows where they are)
CP = { { 0, -3.8 }, { -4.4, -0.3 }, { 4.4, -0.3 }, { -2.4, -0.3 }, { 2.4, -0.3 }, { 0, 3.6 }, { -1.6, 4.5 }, { 1.6, 4.5 }, { 0, 4.9 } }

function blockedAt(pl, x, y, z, h)
  local r = math.rad(h)
  local cs, sn = math.cos(r), math.sin(r)
  for i = 1, #CP do
    local p = CP[i]
    local wx = x + p[1] * cs + p[2] * sn
    local wz = z - p[1] * sn + p[2] * cs
    if pl.wallAt(wx, y - 0.4, wz) or pl.wallAt(wx, y + 0.4, wz) or pl.treeAt(wx, y - 0.4, wz) or pl.treeAt(wx, y + 0.4, wz) then return true end
  end
  return false
end

function slide(pl, wx, wz, h, oldH)
  if pl == nil or pl.wallAt == nil then return wx, wz, false end
  local x0, z0 = self.x, self.z
  local dx, dz = wx - x0, wz - z0
  if dx * dx + dz * dz < 0.000001 and h == oldH then return wx, wz, false end
  local steps = math.max(1, math.min(10, math.ceil(math.sqrt(dx * dx + dz * dz) / 0.4)))
  local nx, nz = x0, z0
  for i = 1, steps do
    local tx, tz = x0 + dx * i / steps, z0 + dz * i / steps
    if blockedAt(pl, tx, self.y, tz, h) then
      if i == 1 and blockedAt(pl, x0, self.y, z0, oldH) then return wx, wz, false end
      return nx, nz, true
    end
    nx, nz = tx, tz
  end
  return nx, nz, false
end

-- another player drives this vehicle on his phone: it follows what he sends (mpT, put there by the player script)
mpAge = 0
mpN = -1

function mpA(a, b, k)
  local d = (b - a + 180) % 360 - 180
  return a + d * k
end

function mpFollow(dt)
  local t = self.mpT
  if t == nil then return end
  if t.n ~= mpN then
    mpN = t.n
    mpAge = 0
  else
    mpAge = mpAge + dt
  end
  local e = math.min(mpAge, 0.25)
  local k = math.min(1, dt * 10)
  self.x = self.x + (t.x + (t.vx or 0) * e - self.x) * k
  self.y = self.y + (t.y + (t.vy or 0) * e - self.y) * k
  self.z = self.z + (t.z + (t.vz or 0) * e - self.z) * k
  self.ry = mpA(self.ry, t.ry, k)
  self.rx = mpA(self.rx or 0, t.rx, k)
  self.rz = mpA(self.rz or 0, t.rz, k)
  self.mpSteer = (self.mpSteer or 0) + ((t.ws or 0) - (self.mpSteer or 0)) * k
  if self.kind == "tank" then
    self.mpA1 = mpA(self.mpA1 or (t.a1 or 0), t.a1 or 0, k)
  else
    self.mpA1 = (self.mpA1 or 0) + ((t.a1 or 0) - (self.mpA1 or 0)) * k
  end
  self.mpA2 = (self.mpA2 or 0) + ((t.a2 or 0) - (self.mpA2 or 0)) * k
  self.mpA3 = (self.mpA3 or 0) + ((t.a3 or 0) - (self.mpA3 or 0)) * k
end

-- and you, if you sit in it, go along with the new place
function mpCarry(pl)
  if pl == nil or pl.car ~= self.name then return end
  local st = SEATS[pl.seat or 1]
  if st == nil then return end
  local rr = math.rad(self.ry)
  pl.x = self.x + math.cos(rr) * st[1] + math.sin(rr) * st[2]
  pl.z = self.z - math.sin(rr) * st[1] + math.cos(rr) * st[2]
  pl.y = self.y + (st[3] or 0.43)
  pl.vy = 0
end

function update(dt)
  local pl = find("Player")
  local pilot = pl ~= nil and pl.car == self.name and pl.seat == 1
  self.driven = pilot
  if self.mpOwner ~= nil and not self.driven then
    mpFollow(dt)
    mpCarry(pl)
    -- another player flies this plane on his phone: the player script puts it where he says; here only the propeller spins
    heading = self.ry
    speed = 0
    pitch = self.rx
    ps = self.mpA1 or 0
    thr = self.mpA2 or 0
    spin = (spin + ps * (900 + thr * 2200) * dt) % 360
    local rr = math.rad(heading)
    local cs, sn = math.cos(rr), math.sin(rr)
    local pr = math.rad(pitch)
    local cp, sp = math.cos(pr), math.sin(pr)
    put(blade1, 0, 0, -4.05, self.x, self.z, cs, sn, cp, sp, heading, pitch, spin)
    put(blade2, 0, 0, -4.05, self.x, self.z, cs, sn, cp, sp, heading, pitch, spin + 90)
    return
  end
  crashT = crashT - dt
  -- parked and still: nothing to do
  if not pilot and not air and speed < 0.05 and placed and ps < 0.02 then
    self.speed = 0
    return
  end
  local joyX, joyY, climb = 0, 0, 0
  if pilot then
    if input.joyActive then
      joyX = input.joyX
      joyY = input.joyY
    end
    if input.buttons["Climb"] then climb = 1 end
    if input.buttons["Descend"] then climb = -1 end
    thr = clamp(thr + joyY * 0.7 * dt, 0, 1)
  else
    thr = 0
  end
  -- engine, drag and brakes
  local sinP = math.sin(math.rad(pitch))
  local brake = pilot and joyY < -0.3 and not air
  local acc
  if thr > 0.02 then
    acc = clamp((thr * 58 - speed) * 0.5, -3, 4.2)
  elseif air then
    acc = -1.5
  else
    acc = -3
  end
  if brake then acc = acc - 14 end
  if air then acc = acc - sinP * 12 end
  speed = math.max(0, speed + acc * dt)
  -- steering and the nose
  local lift = clamp((speed - 13) / 9, 0, 1)
  local oldHeading = heading
  if air then
    local ctl = math.min(1, speed / 18)
    heading = heading - joyX * 38 * ctl * dt
    roll = roll + (-joyX * 35 * ctl - roll) * math.min(1, dt * 3)
    local target = 0
    if climb > 0 then target = 20 elseif climb < 0 then target = -22 end
    target = target * (0.3 + 0.7 * lift)
    if lift < 0.35 then target = -28 end   -- too slow: the nose drops (stall)
    pitch = pitch + (target - pitch) * math.min(1, dt * 2)
    local want = math.sin(math.rad(pitch)) * speed * lift - (1 - lift) * 16
    vy = vy + (want - vy) * math.min(1, dt * 2.2)
  else
    heading = heading - joyX * 40 * math.min(1, speed / 6) * dt
    roll = roll * math.max(0, 1 - dt * 5)
  end
  local r = math.rad(heading)
  local fx = -math.sin(r)
  local fz = -math.cos(r)
  local hs = speed * math.cos(math.rad(pitch))
  local nx, nz, hit = slide(pl, self.x + fx * hs * dt, self.z + fz * hs * dt, heading, oldHeading)
  if hit then
    if speed > 6 and crashT <= 0 then
      crashT = 0.7
      playSound("hit", 0.9, 0.5)
      if pl ~= nil and pl.car == self.name and speed > 12 then pl.hp = pl.hp - (speed - 12) * 2 end
    end
    speed = speed * 0.35
    if blockedAt(pl, nx, self.y, nz, heading) then
      heading = oldHeading
      r = math.rad(heading)
      fx = -math.sin(r)
      fz = -math.cos(r)
    end
  end
  -- height
  local gh = groundHeight(nx, nz) or self.y
  local minY = gh + H
  local ny
  if air then
    ny = self.y + vy * dt
    if ny > 350 then
      ny = 350
      if vy > 0 then vy = 0 end
    end
    -- up into a ceiling or down onto a roof: it stops there
    if pl ~= nil and pl.wallAt ~= nil and math.abs(vy) > 0.3 and blockedAt(pl, nx, ny, nz, heading) and not blockedAt(pl, nx, self.y, nz, heading) then
      ny = self.y
      vy = 0
    end
    if ny <= minY then
      -- touching the ground: a gentle landing is fine, a hard one hurts
      local hard = vy < -8 or (pitch < -16 and speed > 12) or (math.abs(roll) > 22 and speed > 10)
      if hard and crashT <= 0 then
        crashT = 1
        playSound("hit", 1, 0.5)
        log("Crash landing!")
        if pl ~= nil and pl.car == self.name then
          local dmg = math.max(0, -vy - 5) * 5
          if math.abs(roll) > 22 then dmg = dmg + 15 end
          pl.hp = pl.hp - dmg
        end
        speed = speed * 0.5
      end
      ny = minY
      air = false
      vy = 0
      roll = 0
    end
  else
    -- on the wheels: follows the slope of the ground
    local gF = groundHeight(nx + fx * 3, nz + fz * 3) or gh
    local gB = groundHeight(nx - fx * 3, nz - fz * 3) or gh
    pitch = clamp(math.deg(math.atan2(gF - gB, 6)), -12, 12)
    ny = math.max(gh, (gF + gB) / 2) + H
    vy = 0
    if speed > 26 or (climb > 0 and speed > 20) then   -- fast enough: it lifts off
      air = true
      vy = 3
    end
  end
  self.ry = heading
  self.rx = pitch
  self.rz = roll
  self.x = nx
  self.y = ny
  self.z = nz
  self.speed = speed
  if air then self.agl = math.max(0, ny - minY) else self.agl = 0 end
  -- the pilot and the passenger are carried with the NEW position
  if pl ~= nil and pl.car == self.name then
    local st = SEATS[pl.seat or 1]
    pl.x = nx + math.cos(r) * st[1] + math.sin(r) * st[2]
    pl.z = nz - math.sin(r) * st[1] + math.cos(r) * st[2]
    pl.y = ny + st[3]
    pl.vy = 0
  end
  -- the propeller
  local want = 0
  if pilot then want = 1 end
  ps = ps + (want - ps) * math.min(1, dt * 1.5)
  if ps < 0.02 and want == 0 then ps = 0 end
  spin = (spin + ps * (900 + thr * 2200) * dt) % 360
  self.aux1 = ps
  self.aux2 = thr
  if ps > 0.01 or air or speed > 0.01 or not placed then
    placed = true
    local cs, sn = math.cos(r), math.sin(r)
    local pr = math.rad(pitch)
    local cp, sp = math.cos(pr), math.sin(pr)
    put(blade1, 0, 0, -4.05, nx, nz, cs, sn, cp, sp, heading, pitch, spin)
    put(blade2, 0, 0, -4.05, nx, nz, cs, sn, cp, sp, heading, pitch, spin + 90)
  end
end
"""

    private val BR_TANK = """-- A tank for four. Walk up and tap DRIVE (driver) or SEAT (passenger on the deck).
-- DRIVABLE-VEHICLE (this word marks every vehicle for the player script: copies and renamed vehicles can be driven)
-- Joystick up / down = forward / back, left / right = turn (also on the spot). The cannon follows the crosshair: FIRE = a shell, one every 2.5 s.
-- It crushes enemies in front of it, stops at walls and tree trunks, and cannot go into deep water.
SEATS = { { -0.75, -1.7, -0.6, 4.0 }, { 0.75, -1.7, -0.6, 4.0 }, { -0.7, 1.9, -0.6, 4.0 }, { 0.7, 1.9, -0.6, 4.0 } }   -- x, z, height of the body (all four sit inside the hull), and the lift of the camera: the camera and the aim stay on top of the tank

function clamp(v, a, b)
  if v < a then return a end
  if v > b then return b end
  return v
end

function start()
  speed = 0
  airborne = false
  vyAir = 0
  vyGround = 0
  heading = self.ry
  self.speed = 0
  self.driven = false
  self.kind = "tank"
  self.nseats = 4
  self.seatsDef = SEATS
  self.camDist = 13
  self.legSwing = 80
  self.recoil = 0
  local nm = self.name
  turret = find(nm .. " turret")
  barrel = find(nm .. " barrel")
  tYaw = self.ry
  bp = 0
  placed = false
  crashT = 0
  bots = findBots()
end

-- all the enemies, with any name and any number (copies, renamed ones): they are found by their script
function findBots()
  local list = {}
  if findAll ~= nil then list = findAll("ENEMY" .. "-SOLDIER") end
  if #list == 0 then   -- an old scene whose enemies have no marker yet: find them by name
    for k = 1, 64 do
      local b = find("Bot " .. k)
      if b ~= nil then list[#list + 1] = b end
    end
  end
  return list
end

function put(o, lx, ly, lz, nx, nz, cs, sn, cp, sp, ry2, rx2, rz2)
  if o == nil then return end
  local y2 = ly * cp - lz * sp
  local z2 = ly * sp + lz * cp
  o.x = nx + lx * cs + z2 * sn
  o.z = nz - lx * sn + z2 * cs
  o.y = self.y + y2
  o.ry = ry2
  o.rx = rx2
  o.rz = rz2
end

CP = { { 0, -2.9 }, { -1.5, -2.9 }, { 1.5, -2.9 }, { -1.7, -1.4 }, { 1.7, -1.4 }, { -1.7, 0 }, { 1.7, 0 }, { -1.7, 1.4 }, { 1.7, 1.4 }, { -1.5, 2.9 }, { 1.5, 2.9 }, { 0, 2.9 } }

-- solid: walls, closed doors, tree trunks and deep water stop the tank
function blockedAt(pl, x, z, h)
  local r = math.rad(h)
  local cs, sn = math.cos(r), math.sin(r)
  local y0 = self.y - 0.3
  local y1 = self.y + 0.4
  for i = 1, #CP do
    local p = CP[i]
    local wx = x + p[1] * cs + p[2] * sn
    local wz = z - p[1] * sn + p[2] * cs
    if pl.wallAt(wx, y0, wz) or pl.wallAt(wx, y1, wz) or pl.treeAt(wx, y0, wz) or pl.treeAt(wx, y1, wz) then return true end
    local w = waterHeight(wx, wz)
    if w ~= nil then
      local g = groundHeight(wx, wz)
      if g ~= nil and g < w - 1.6 then return true end
    end
  end
  return false
end

function slide(pl, wx, wz, h, oldH)
  if pl == nil or pl.wallAt == nil then return wx, wz, false end
  local x0, z0 = self.x, self.z
  local dx, dz = wx - x0, wz - z0
  if dx * dx + dz * dz < 0.000001 and h == oldH then return wx, wz, false end
  local steps = math.max(1, math.min(10, math.ceil(math.sqrt(dx * dx + dz * dz) / 0.3)))
  local nx, nz = x0, z0
  for i = 1, steps do
    local tx, tz = x0 + dx * i / steps, z0 + dz * i / steps
    if blockedAt(pl, tx, tz, h) then
      if i == 1 and blockedAt(pl, x0, z0, oldH) then return wx, wz, false end
      return nx, nz, true
    end
    nx, nz = tx, tz
  end
  return nx, nz, false
end

-- landing after a jump: a thud (no damage)
function landHit(pl, v)
  playSound("hit", 0.6, 0.6)      -- only a thud: a landing does no damage
end

-- another player drives this vehicle on his phone: it follows what he sends (mpT, put there by the player script)
mpAge = 0
mpN = -1

function mpA(a, b, k)
  local d = (b - a + 180) % 360 - 180
  return a + d * k
end

function mpFollow(dt)
  local t = self.mpT
  if t == nil then return end
  if t.n ~= mpN then
    mpN = t.n
    mpAge = 0
  else
    mpAge = mpAge + dt
  end
  local e = math.min(mpAge, 0.25)
  local k = math.min(1, dt * 10)
  self.x = self.x + (t.x + (t.vx or 0) * e - self.x) * k
  self.y = self.y + (t.y + (t.vy or 0) * e - self.y) * k
  self.z = self.z + (t.z + (t.vz or 0) * e - self.z) * k
  self.ry = mpA(self.ry, t.ry, k)
  self.rx = mpA(self.rx or 0, t.rx, k)
  self.rz = mpA(self.rz or 0, t.rz, k)
  self.mpSteer = (self.mpSteer or 0) + ((t.ws or 0) - (self.mpSteer or 0)) * k
  if self.kind == "tank" then
    self.mpA1 = mpA(self.mpA1 or (t.a1 or 0), t.a1 or 0, k)
  else
    self.mpA1 = (self.mpA1 or 0) + ((t.a1 or 0) - (self.mpA1 or 0)) * k
  end
  self.mpA2 = (self.mpA2 or 0) + ((t.a2 or 0) - (self.mpA2 or 0)) * k
  self.mpA3 = (self.mpA3 or 0) + ((t.a3 or 0) - (self.mpA3 or 0)) * k
end

-- and you, if you sit in it, go along with the new place
function mpCarry(pl)
  if pl == nil or pl.car ~= self.name then return end
  local st = SEATS[pl.seat or 1]
  if st == nil then return end
  local rr = math.rad(self.ry)
  pl.x = self.x + math.cos(rr) * st[1] + math.sin(rr) * st[2]
  pl.z = self.z - math.sin(rr) * st[1] + math.cos(rr) * st[2]
  pl.y = self.y + (st[3] or 0.43)
  pl.vy = 0
end

function update(dt)
  local pl = find("Player")
  local driven = pl ~= nil and pl.car == self.name and pl.seat == 1
  self.driven = driven
  if self.mpOwner ~= nil and not self.driven then
    mpFollow(dt)
    mpCarry(pl)
    -- another player drives this tank on his phone: the player script puts the hull where he says; here the turret and the cannon turn as his do
    heading = self.ry
    speed = 0
    if turret ~= nil and barrel ~= nil then
      tYaw = self.mpA1 or tYaw
      bp = self.mpA2 or bp
      local rr = math.rad(heading)
      local cs, sn = math.cos(rr), math.sin(rr)
      local pitch = math.rad(self.rx)
      local cp, sp = math.cos(pitch), math.sin(pitch)
      put(turret, 0, 0.75, 0.2, self.x, self.z, cs, sn, cp, sp, tYaw, 0, 0)
      local ty = math.rad(tYaw)
      local br = math.rad(bp)
      local ax = -math.sin(ty) * math.cos(br)
      local ay = math.sin(br)
      local az = -math.cos(ty) * math.cos(br)
      local back = (self.mpA3 or 0) * 0.5
      local rx0 = turret.x - math.sin(ty) * 1.1 - ax * back
      local ry0 = turret.y + 0.05 - ay * back
      local rz0 = turret.z - math.cos(ty) * 1.1 - az * back
      barrel.x = rx0 + ax * 1.8
      barrel.y = ry0 + ay * 1.8
      barrel.z = rz0 + az * 1.8
      barrel.ry = tYaw
      barrel.rx = bp
      barrel.rz = 0
    end
    return
  end
  crashT = crashT - dt
  local rc = self.recoil or 0
  -- parked and still: nothing to do
  if not driven and speed == 0 and placed and not airborne and rc <= 0 then return end
  if rc > 0 then self.recoil = math.max(0, rc - dt * 2.5) end
  local throttle, steer = 0, 0
  if driven and input.joyActive and not self.engineOff then
    throttle = input.joyY
    steer = input.joyX
  end
  if airborne then      -- in the air there is no gas, no brake and no steering
    throttle = 0
    steer = 0
  end
  if throttle > 0.1 then
    local a = 7 * throttle
    if speed < 0 then a = a + 8 end
    speed = speed + a * dt
  elseif throttle < -0.1 then
    if speed > 0.5 then
      speed = speed - 14 * dt
    else
      speed = speed + 5 * throttle * dt
    end
  else
    local drag = (airborne and 0.4 or 6) * dt
    if speed > 0 then speed = math.max(0, speed - drag) else speed = math.min(0, speed + drag) end
  end
  speed = clamp(speed, -5, 11)
  local dir = 1
  if speed < -0.3 then dir = -1 end
  local oldHeading = heading
  heading = heading - steer * 48 * dir * dt   -- tracks: it also turns on the spot
  local r = math.rad(heading)
  local fx = -math.sin(r)
  local fz = -math.cos(r)
  local nx, nz, hit = slide(pl, self.x + fx * speed * dt, self.z + fz * speed * dt, heading, oldHeading)
  if hit then
    if math.abs(speed) > 4 and crashT <= 0 then
      crashT = 0.6
      playSound("hit", 0.6, 0.5)
    end
    speed = speed * 0.2
    if blockedAt(pl, nx, nz, heading) then
      heading = oldHeading
      r = math.rad(heading)
      fx = -math.sin(r)
      fz = -math.cos(r)
    end
  end
  self.ry = heading
  local gF = groundHeight(nx + fx * 2.6, nz + fz * 2.6)
  local gB = groundHeight(nx - fx * 2.6, nz - fz * 2.6)
  local g = groundHeight(nx, nz)
  if gF ~= nil and gB ~= nil and g ~= nil then
    local gnd = math.max(g, (gF + gB) / 2) + 0.75
    local grav = world.gravity or 20
    if airborne then
      -- in the air: gravity pulls it down, it keeps its speed and its direction, and the nose follows the way it flies
      vyAir = vyAir - grav * dt
      local ny = self.y + vyAir * dt
      if self.waterY ~= nil and ny < self.waterY then
        -- it falls into water: a splash, and the water slows the fall (no hard landing on the bottom)
        if self.y >= self.waterY then playSound("splash", 0.9, 0.8) end
        vyAir = math.max(vyAir * (1 - 5 * dt), -5)
        ny = self.y + vyAir * dt
      end
      local want = math.deg(math.atan2(vyAir, math.max(1, math.abs(speed))))
      self.rx = self.rx + (want - self.rx) * math.min(1, 3 * dt)
      if ny <= gnd then
        -- it lands
        local hitV = -vyAir
        ny = gnd
        self.rx = math.deg(math.atan2(gF - gB, 5.2))
        airborne = false
        vyGround = 0
        vyAir = 0
        if hitV > 7 then landHit(pl, hitV) end
      end
      self.y = ny
    else
      -- on the ground it follows the hills; but when the ground drops away faster than gravity pulls (a crest, a ramp) and it is fast, it takes off
      local ballistic = self.y + vyGround * dt - 0.5 * grav * dt * dt
      if math.abs(speed) > 6 and gnd < ballistic - 0.15 then
        airborne = true
        vyAir = vyGround
        self.y = ballistic
      else
        self.rx = math.deg(math.atan2(gF - gB, 5.2))
        vyGround = math.max(-25, math.min(25, (gnd - self.y) / dt))
        self.y = gnd
      end
    end
  end
  self.x = nx
  self.z = nz
  self.speed = speed
  -- crush enemies in front of a moving tank
  if driven and speed > 2.5 then
    local cx, cz = nx + fx * 2.4, nz + fz * 2.4
    for i = 1, #bots do
      local e = bots[i]
      if e ~= nil and not e.dead and e.hp > 0 and math.abs(e.y - self.y) < 2.5 then
        local ex, ez = e.x - cx, e.z - cz
        if ex * ex + ez * ez < 4.5 then
          e.hp = e.hp - 150 * dt
          if e.hp <= 0 then log("Enemy run over!") end
        end
      end
    end
  end
  -- a moving tank that drives into another vehicle blows it up (only other tanks stand it)
  if driven and math.abs(speed) > 2 and pl ~= nil then
    if tankCars == nil then tankCars = findAll("DRIVABLE" .. "-VEHICLE") or {} end
    for i = 1, #tankCars do
      local c = tankCars[i]
      if c ~= nil and c.name ~= self.name and c.kind ~= "tank" and not c.wrecked and math.abs(c.y - self.y) < 3 and time - (c.crushedT or -99) > 3 then
        local ddx, ddz = c.x - nx, c.z - nz
        if ddx * ddx + ddz * ddz < 20 then
          c.crushedT = time
          -- the player script makes the real explosion (fire ball, smoke, damage to the vehicle) from this note
          pl.blastQ = (pl.blastQ or "") .. math.floor(c.x * 100) / 100 .. "," .. math.floor((c.y + 0.5) * 100) / 100 .. "," .. math.floor(c.z * 100) / 100 .. ",3.5,500,0;"
          log("Vehicle crushed by the tank!")
        end
      end
    end
  end
  -- whoever sits on the tank is carried with the NEW position
  if pl ~= nil and pl.car == self.name then
    local st = SEATS[pl.seat or 1]
    pl.x = nx + math.cos(r) * st[1] + math.sin(r) * st[2]
    pl.z = nz - math.sin(r) * st[1] + math.cos(r) * st[2]
    pl.y = self.y + st[3]
    pl.vy = 0
  end
  -- the turret and the cannon
  local cs, sn = math.cos(r), math.sin(r)
  local pitch = math.rad(self.rx)
  local cp, sp = math.cos(pitch), math.sin(pitch)
  if turret ~= nil and barrel ~= nil then
    if driven and self.tx ~= nil then
      local ddx, ddz = self.tx - turret.x, self.tz - turret.z
      local want = math.deg(math.atan2(-ddx, -ddz))
      local diff = ((want - tYaw + 540) % 360) - 180
      local step = 85 * dt
      tYaw = tYaw + clamp(diff, -step, step)
      local hor = math.sqrt(ddx * ddx + ddz * ddz)
      local wp = math.deg(math.atan2(self.ty - (turret.y + 0.05), math.max(hor, 8)))
      wp = clamp(wp, -8, 28)
      bp = bp + clamp(wp - bp, -35 * dt, 35 * dt)
    end
    put(turret, 0, 0.75, 0.2, nx, nz, cs, sn, cp, sp, tYaw, 0, 0)
    local ty = math.rad(tYaw)
    local br = math.rad(bp)
    local ax = -math.sin(ty) * math.cos(br)
    local ay = math.sin(br)
    local az = -math.cos(ty) * math.cos(br)
    local back = (self.recoil or 0) * 0.5
    local rx0 = turret.x - math.sin(ty) * 1.1 - ax * back
    local ry0 = turret.y + 0.05 - ay * back
    local rz0 = turret.z - math.cos(ty) * 1.1 - az * back
    barrel.x = rx0 + ax * 1.8
    barrel.y = ry0 + ay * 1.8
    barrel.z = rz0 + az * 1.8
    barrel.ry = tYaw
    barrel.rx = bp
    barrel.rz = 0
    self.mx = rx0 + ax * 3.7
    self.my = ry0 + ay * 3.7
    self.mz = rz0 + az * 3.7
    self.aimx = ax
    self.aimy = ay
    self.aimz = az
  end
  self.aux1 = tYaw      -- the other players read these to turn the turret and the cannon the same
  self.aux2 = bp
  self.aux3 = self.recoil or 0
  placed = true
end
"""

    private val BR_RULES = """-- GAME RULES: change the numbers, then tap Play. Every line is optional: delete a line to use the normal value.
-- The menu at the start of the game shows mode, soldiers, revive and kill goal as the starting choice (you can still change them there).
RULES = {
  mode = "royale",        -- "royale" (the soldiers also shoot at each other), "hunt" (they only hunt you), "teams" (blue against red), "free" (no blue zone)
  soldiers = SOLDIERS_N,           -- how many soldiers play (at most as many as the scene has: SOLDIERS_N now; for more, load the sample game again and type a bigger number)
  revive = 0,             -- how often you and the soldiers come back after dying (0 = never, 99 = always)
  killGoal = 0,           -- the first to this many kills wins (0 = no goal)

  botHealth = 60,         -- health of a soldier
  hud = true,             -- the life bar and the bag at the bottom, who is left and your kills at the top (false = hidden)
  botDamage = 0.45,       -- his bullets compared with yours (1 = as strong as yours)
  botBlast = 0.6,         -- his rockets and grenades against you (1 = full)
  botAccMin = 0.05,       -- the worst soldier hits this part of his shots (0.05 = 5 of 100)
  botAccMax = 0.50,       -- the best soldier
  botSpeed = 1.0,         -- 1 = normal, 2 = twice as fast
  botReviveDelay = 8,     -- seconds until a dead soldier comes back
  playerHealth = 100,     -- your health
  reviveDelay = 6,        -- seconds until you come back

  -- RANDOM SPAWN: new soldiers drop in at random places while you play (not in a multiplayer game). Set spawnEvery = 0 to turn it off.
  spawnEvery = 20,        -- seconds between two new soldiers
  spawnMax = SOLDIERS_N,           -- at most this many soldiers alive at the same time (new ones only come when others have died)
  spawnDistance = 40,     -- a new soldier appears at least this many metres away from you

  -- the blue zone: for every phase { seconds to wait, seconds to shrink, radius in metres }. Delete the two dashes to use it.
  -- stages = { { 35, 100, 22 }, { 30, 80, 12 }, { 25, 80, 5 } },
  -- stormDps = { 1.5, 2, 3, 4, 6, 8, 10, 12 },     -- damage per second outside the zone in phase 1, 2, 3 ...
  -- stormShrinkMul = 1.0,                          -- 2 = the zone shrinks twice as slowly
  -- stormWaitMul = 1.0,                            -- 2 = twice as long to wait before it shrinks
}

-- ===== the random spawn of soldiers (you can change this part too) =====
-- A new soldier is a copy of a soldier that plays (his body and his script). He appears near the home of another soldier, away from you.
spawnT = 0
spawnN = 0
revPending = false

function update(dt)
  if revPending then
    -- one picture later: the other scripts read the list of soldiers again (the new soldier has signed in by now)
    revPending = false
    game.rev = (game.rev or 0) + 1
  end
  local every = RULES.spawnEvery or 0
  if every <= 0 or (net ~= nil and net.active) then return end
  spawnT = spawnT + dt
  if spawnT < every then return end
  spawnT = 0
  trySpawn()
end

function trySpawn()
  local list = findAll("ENEMY" .. "-SOLDIER")
  local alive = 0
  local tmpl = nil
  for i = 1, #list do
    local e = list[i]
    if not e.dead and e.hp > 0 and not e.gone and e.homeX ~= nil then
      alive = alive + 1
      if tmpl == nil then tmpl = e end
    end
  end
  if tmpl == nil or alive >= (RULES.spawnMax or 20) then return end
  local pl = find("Player")
  if pl == nil then return end
  local minD = RULES.spawnDistance or 40
  local x = nil
  local z = nil
  for tries = 1, 30 do
    local e = list[math.random(#list)]
    if not e.dead and e.hp > 0 and not e.gone and e.homeX ~= nil then
      local px = e.homeX + (math.random() - 0.5) * 30
      local pz = e.homeZ + (math.random() - 0.5) * 30
      local g = groundHeight(px, pz)
      local w = waterHeight(px, pz)
      local dx = px - pl.x
      local dz = pz - pl.z
      if g ~= nil and (w == nil or g > w + 0.4) and dx * dx + dz * dz > minD * minD then
        x = px
        z = pz
        break
      end
    end
  end
  if x == nil then return end
  spawnN = spawnN + 1
  local ok, root = pcall(cloneRig, tmpl, "Spawn " .. spawnN, true)
  if not ok or root == nil then return end
  root.x = x
  root.z = z
  root.y = groundHeight(x, z) + 1.2
  root.rx = 0
  root.rz = 0
  root.ry = math.random() * 360
  root.sid = (game.regN or #list) + 1
  revPending = true
end
"""

    private val BR_ZONE = """-- The storm: a see-through blue wall (a ring of flat panels side by side) that closes in. Standing outside it hurts.
local NPOSTS = 40
local stages = { { 35, 100, 22 }, { 30, 80, 12 }, { 25, 80, 5 } }

-- tells where the nearest plane and the nearest tank stand (north = -Z, east = +X)
function aircraftHint()
  local p = find("Player")
  if p == nil then return end
  local names = { "N", "NE", "E", "SE", "S", "SW", "W", "NW" }
  if findAll == nil then return end
  local all = findAll("DRIVABLE" .. "-VEHICLE")
  local parts = {}
  for _, prefix in ipairs({ "Plane", "Tank" }) do
    local best, bd, bdx, bdz = nil, 1e9, 0, 0
    for _, v in ipairs(all) do
      if string.sub(v.name, 1, #prefix) == prefix then
        local dx, dz = v.x - p.x, v.z - p.z
        local d = math.sqrt(dx * dx + dz * dz)
        if d < bd then
          bd = d
          best = v
          bdx = dx
          bdz = dz
        end
      end
    end
    if best ~= nil then
      local deg = math.deg(math.atan2(bdx, -bdz))
      local idx = math.floor((deg + 22.5) / 45) % 8 + 1
      parts[#parts + 1] = prefix .. " " .. math.floor(bd) .. " m " .. names[idx]
    end
  end
  if #parts > 0 then log("Nearest: " .. table.concat(parts, ",  ")) end
end

-- the storm works in phases like PUBG: the next safe zone is chosen in a new place inside the blue one (it is not drawn:
-- the info line tells where it is), the blue wall waits, then shrinks to it. Every phase the storm hurts more.
local DPS = { 1.5, 2, 3, 4, 6, 8, 10, 12 }     -- damage per second outside the blue zone in phase 1, 2, 3 ...

-- the next safe circle (nx, nz, nr) lies inside the blue one, in a random place on land when possible
function chooseNext()
  local st = stages[stage]
  if st == nil then
    nx = cx
    nz = cz
    nr = r
    return
  end
  nr = st[3]
  local fx, fz = cx, cz
  for k = 1, 12 do
    local a = math.random() * 6.2832
    local d = math.random() * math.max(0, r - nr) * 0.85
    local x, z = cx + math.cos(a) * d, cz + math.sin(a) * d
    if k == 1 then
      fx = x
      fz = z
    end
    local w = waterHeight(x, z)
    if w == nil or groundHeight(x, z) > w then
      nx = x
      nz = z
      return
    end
  end
  nx = fx
  nz = fz
end

function start()
  -- the object "Game Rules" can change the phases of the storm
  local c = nil
  if game ~= nil then c = game.cfg end
  if c ~= nil then
    if c.stages ~= nil then
      local ns = {}
      for i = 1, #c.stages do
        local sg = c.stages[i]
        if sg ~= nil and sg[1] ~= nil and sg[2] ~= nil and sg[3] ~= nil then ns[#ns + 1] = { sg[1], sg[2], sg[3] } end
      end
      if #ns > 0 then stages = ns end
    end
    if c.stormDps ~= nil then
      local nd = {}
      for i = 1, #c.stormDps do nd[#nd + 1] = c.stormDps[i] end
      if #nd > 0 then DPS = nd end
    end
    for i = 1, #stages do
      stages[i][1] = stages[i][1] * (c.stormWaitMul or 1)
      stages[i][2] = stages[i][2] * (c.stormShrinkMul or 1)
    end
  end
  r = 38
  self.radius = r
  stage = 1
  phase = "wait"
  pt = stages[1][1]
  cx = self.x
  cz = self.z
  fromX = cx
  fromZ = cz
  fromR = r
  warned = 0
  hurtT = 0
  lastOp = self.opacity
  lastCx = -99999
  lastCz = -99999
  lastR = -1
  player = find("Player")
  chooseNext()
  posts = {}
  -- the wall is made of flat panels side by side (no gaps), turned along the circle; the panels are see-through
  for i = 1, NPOSTS do
    local ok, p = pcall(spawn, "cube", self.x, 8, self.z)
    if ok then
      p.sx = 0.7
      p.sy = 16
      p.sz = 0.7
      p.collider = 0
      p.shadow = false
      p.sx = 0.15            -- a thin sheet
      p.pattern = 22         -- the storm wall look of the renderer: see-through blue, bright at the bottom, rising energy bands
      p.r = 0.25
      p.g = 0.55
      p.b = 1
      p.emit = 0
      p.opacity = self.opacity      -- the opacity of the "Zone" object in the editor is the opacity of the wall
      posts[#posts + 1] = p
    end
  end
  log("BATTLE ROYALE!  8 enemies on the island. Stay inside the blue ring, find medkits and ammo.")
  log("Joystick = move, drag screen = look, hold FIRE, RELOAD, JUMP, VIEW = 1st/3rd person.")
  log("The blue zone will shrink to a new safe zone. First shrink in " .. pt .. " seconds.")
  aircraftHint()
end

function update(dt)
  -- FREE FIGHT game mode: no storm at all
  if game ~= nil and game.mode == 3 then
    if not noStorm then
      noStorm = true
      for i = 1, #posts do posts[i].opacity = 0 end
      lastOp = -1
    end
    self.state = "no storm"
    self.timeLeft = 0
    self.dps = 0
    self.radius = 100000
    self.nextX = nil
    self.nextZ = nil
    self.nextR = nil
    return
  end
  if noStorm then
    noStorm = false
    lastOp = nil
  end
  -- in a multiplayer game the storm of the host is the storm of everybody: this phone only copies it
  local follow = net ~= nil and net.active and not net.isHost and self.netOn == true
  if follow then
    cx = self.ncx
    cz = self.ncz
    r = self.ncr
    nx = self.nnx
    nz = self.nnz
    nr = self.nnr
    stage = self.nstage
    pt = self.ntime
    if self.nstate == 0 then self.state = "closes in" elseif self.nstate == 1 then self.state = "SHRINKING" else self.state = "final circle" end
  else
  local st = stages[stage]
  if st ~= nil then
    pt = pt - dt
    if phase == "wait" then
      self.state = "closes in"
      if st[1] > 40 and pt <= 30 and warned < 1 then
        warned = 1
        log("The blue zone shrinks in 30 seconds. Get to the safe zone!")
      end
      if pt <= 10 and warned < 2 then
        warned = 2
        log("10 seconds! The blue zone is about to shrink.")
      end
      if pt <= 0 then
        phase = "shrink"
        pt = st[2]
        fromX = cx
        fromZ = cz
        fromR = r
        log("The blue zone is shrinking! Get inside the new safe zone.")
      end
    else
      self.state = "SHRINKING"
      local f = 1 - math.max(pt, 0) / st[2]
      cx = fromX + (nx - fromX) * f
      cz = fromZ + (nz - fromZ) * f
      r = fromR + (nr - fromR) * f
      if pt <= 0 then
        cx = nx
        cz = nz
        r = nr
        stage = stage + 1
        phase = "wait"
        warned = 0
        if stages[stage] ~= nil then
          pt = stages[stage][1]
          chooseNext()
          log("Phase " .. stage .. ": a new safe zone is set. The blue zone shrinks in " .. pt .. " seconds.")
        else
          pt = 0
          nx = cx
          nz = cz
          nr = r
          log("Final circle! Only one can stay.")
        end
      end
    end
  else
    self.state = "final circle"
    pt = 0
  end
  end
  -- the opacity of this "Zone" object (set it in the editor) is the opacity of the blue wall: 0.2 very see-through ... 1 solid
  if self.opacity ~= lastOp then
    lastOp = self.opacity
    for i = 1, #posts do posts[i].opacity = lastOp end
  end
  -- what the other scripts read
  self.x = cx
  self.z = cz
  self.radius = r
  self.nextX = nx
  self.nextZ = nz
  self.nextR = nr
  self.stage = math.min(stage, #stages)
  self.timeLeft = math.max(pt, 0)
  self.dps = DPS[math.min(stage, #DPS)]

  -- the blue wall: every panel sits on the circle, turned along it, as wide as the gap to the next one.
  -- (the see-through blue and the moving bands are made by the renderer; the panels only move when the circle moves)
  if math.abs(cx - lastCx) > 0.02 or math.abs(cz - lastCz) > 0.02 or math.abs(r - lastR) > 0.02 then
    lastCx = cx
    lastCz = cz
    lastR = r
    local n = #posts
    local cw = 2 * r * math.sin(3.14159 / math.max(n, 3)) * 1.01
    for i = 1, n do
      local a = (i - 1) / n * 6.2832
      local p = posts[i]
      p.x = cx + math.cos(a) * r
      p.z = cz + math.sin(a) * r
      p.ry = -math.deg(a)
      p.sz = cw
    end
  end

  if not player.dead then
    local dx, dz = player.x - cx, player.z - cz
    if dx * dx + dz * dz > r * r then
      player.hp = player.hp - self.dps * dt
      hurtT = hurtT - dt
      if hurtT <= 0 then
        hurtT = 3
        log("You are in the blue zone! Run into the safe zone!  (" .. self.dps .. " damage per second)")
      end
    end
  end
end
"""

    private val BR_BOAT = """-- A boat for four. Swim or walk up and tap DRIVE (driver) or SEAT. Joystick: up = gas, down = brake and reverse, left / right = steer.
-- DRIVABLE-VEHICLE (this word marks every vehicle for the player script: copies and renamed vehicles can be driven)
-- It floats on the waves and stays in deep water (the beach stops it).
SEATS = { { -0.5, -0.9, 0.62 }, { 0.5, -0.9, 0.62 }, { -0.5, 0.9, 0.62 }, { 0.5, 0.9, 0.62 } }   -- driver, front passenger, two in the back

function start()
  speed = 0
  heading = self.ry
  self.speed = 0
  self.driven = false
  self.kind = "boat"
  self.nseats = 4
  self.seatsDef = SEATS
  self.camDist = 9
  bobT = math.random() * 6
  tiltX = 0
  tiltZ = 0
  foam = {}
  foamT = 0
  crashT = 0
end

-- is the water here deep enough for the boat?
function deepAt(x, z)
  local w = waterHeight(x, z)
  if w == nil then return false end
  return groundHeight(x, z) < w - 0.45
end

function wake(dt, on, nx, nz, fx, fz, w0)
  -- a wake of foam behind the boat
  foamT = foamT - dt
  if on and foamT <= 0 then
    foamT = 0.13
    local ok, o = pcall(spawn, "sphere", nx - fx * 3.1, w0 + 0.08, nz - fz * 3.1)
    if ok then
      o.sx = 0.6
      o.sy = 0.12
      o.sz = 0.6
      o.r = 0.95
      o.g = 0.98
      o.b = 1
      o.opacity = 0.6
      o.emit = 0.2
      o.shadow = false
      o.collider = 0
      foam[#foam + 1] = { o = o, t = 0 }
    end
  end
  for i = #foam, 1, -1 do
    local f = foam[i]
    f.t = f.t + dt
    local s2 = 0.6 + f.t * 1.4
    f.o.sx = s2
    f.o.sz = s2
    f.o.opacity = math.max(0, 0.6 * (1 - f.t / 1.6))
    if f.t > 1.6 then
      destroy(f.o)
      table.remove(foam, i)
    end
  end
end

-- another player drives this vehicle on his phone: it follows what he sends (mpT, put there by the player script)
mpAge = 0
mpN = -1

function mpA(a, b, k)
  local d = (b - a + 180) % 360 - 180
  return a + d * k
end

function mpFollow(dt)
  local t = self.mpT
  if t == nil then return end
  if t.n ~= mpN then
    mpN = t.n
    mpAge = 0
  else
    mpAge = mpAge + dt
  end
  local e = math.min(mpAge, 0.25)
  local k = math.min(1, dt * 10)
  self.x = self.x + (t.x + (t.vx or 0) * e - self.x) * k
  self.y = self.y + (t.y + (t.vy or 0) * e - self.y) * k
  self.z = self.z + (t.z + (t.vz or 0) * e - self.z) * k
  self.ry = mpA(self.ry, t.ry, k)
  self.rx = mpA(self.rx or 0, t.rx, k)
  self.rz = mpA(self.rz or 0, t.rz, k)
  self.mpSteer = (self.mpSteer or 0) + ((t.ws or 0) - (self.mpSteer or 0)) * k
  if self.kind == "tank" then
    self.mpA1 = mpA(self.mpA1 or (t.a1 or 0), t.a1 or 0, k)
  else
    self.mpA1 = (self.mpA1 or 0) + ((t.a1 or 0) - (self.mpA1 or 0)) * k
  end
  self.mpA2 = (self.mpA2 or 0) + ((t.a2 or 0) - (self.mpA2 or 0)) * k
  self.mpA3 = (self.mpA3 or 0) + ((t.a3 or 0) - (self.mpA3 or 0)) * k
end

-- and you, if you sit in it, go along with the new place
function mpCarry(pl)
  if pl == nil or pl.car ~= self.name then return end
  local st = SEATS[pl.seat or 1]
  if st == nil then return end
  local rr = math.rad(self.ry)
  pl.x = self.x + math.cos(rr) * st[1] + math.sin(rr) * st[2]
  pl.z = self.z - math.sin(rr) * st[1] + math.cos(rr) * st[2]
  pl.y = self.y + (st[3] or 0.43)
  pl.vy = 0
end

function update(dt)
  local pl = find("Player")
  local driven = pl ~= nil and pl.car == self.name and pl.seat == 1
  self.driven = driven
  if self.mpOwner ~= nil and not self.driven then
    mpFollow(dt)
    mpCarry(pl)
    -- another player drives this boat on his phone: the player script puts it where he says (with the bobbing and the tilt); here only the wake of foam follows
    heading = self.ry
    speed = 0
    local dx, dz = self.x - (rLastX or self.x), self.z - (rLastZ or self.z)
    rLastX, rLastZ = self.x, self.z
    rSpeed = (rSpeed or 0) + (math.sqrt(dx * dx + dz * dz) / math.max(dt, 0.001) - (rSpeed or 0)) * math.min(1, dt * 5)
    local rr = math.rad(heading)
    local wy = waterHeight(self.x, self.z) or self.y
    wake(dt, rSpeed > 2, self.x, self.z, -math.sin(rr), -math.cos(rr), wy)
    return
  end
  rLastX = nil
  bobT = bobT + dt
  crashT = crashT - dt
  local throttle = 0
  local steer = 0
  if driven and input.joyActive and not self.engineOff then
    throttle = input.joyY
    steer = input.joyX
  end
  if throttle > 0.1 then
    local a = 7 * throttle
    if speed < 0 then a = a + 6 end
    speed = speed + a * dt
  elseif throttle < -0.1 then
    if speed > 0.5 then
      speed = speed - 9 * dt
    else
      speed = speed + 5 * throttle * dt
    end
  else
    local drag = 2.2 * dt
    if speed > 0 then speed = math.max(0, speed - drag) else speed = math.min(0, speed + drag) end
  end
  speed = math.max(-5, math.min(19, speed))
  local dir = 1
  if speed < 0 then dir = -1 end
  local oldHeading = heading
  heading = heading - steer * 42 * math.min(1, math.abs(speed) / 3) * dir * dt
  local r = math.rad(heading)
  local fx = -math.sin(r)
  local fz = -math.cos(r)
  local nx = self.x + fx * speed * dt
  local nz = self.z + fz * speed * dt
  -- the front, the back and the middle must be in deep water; otherwise the boat has touched the beach
  if not (deepAt(nx, nz) and deepAt(nx + fx * 2.8, nz + fz * 2.8) and deepAt(nx - fx * 2.8, nz - fz * 2.8)) then
    if math.abs(speed) > 4 and crashT <= 0 then
      crashT = 0.8
      playSound("hit", 0.5, 0.7)
      if pl ~= nil and pl.car == self.name and math.abs(speed) > 12 then pl.hp = pl.hp - (math.abs(speed) - 12) * 1.2 end
    end
    speed = -speed * 0.3
    nx, nz = self.x, self.z
    heading = oldHeading
    r = math.rad(heading)
    fx = -math.sin(r)
    fz = -math.cos(r)
  end
  local cs, sn = math.cos(r), math.sin(r)
  -- float on the waves: height from the water under the boat, tilted by the water at the front / back / sides
  local w0 = waterHeight(nx, nz) or self.y
  local wF = waterHeight(nx + fx * 2.2, nz + fz * 2.2) or w0
  local wB = waterHeight(nx - fx * 2.2, nz - fz * 2.2) or w0
  local wR = waterHeight(nx + cs * 1.0, nz - sn * 1.0) or w0
  local wL = waterHeight(nx - cs * 1.0, nz + sn * 1.0) or w0
  local wantX = math.deg(math.atan2(wF - wB, 4.4)) + math.max(0, speed) * 0.25   -- the bow lifts a little when going fast
  local wantZ = math.deg(math.atan2(wR - wL, 2.0)) - steer * speed * 0.15       -- it leans into a turn
  local k = math.min(1, dt * 4)
  tiltX = tiltX + (wantX - tiltX) * k
  tiltZ = tiltZ + (wantZ - tiltZ) * k
  self.x = nx
  self.z = nz
  self.y = (w0 + wF + wB) / 3 + 0.22 + math.sin(bobT * 1.7) * 0.03
  self.ry = heading
  self.rx = tiltX
  self.rz = tiltZ
  self.speed = speed
  -- whoever sits in the boat is carried along with the NEW position
  if pl ~= nil and pl.car == self.name then
    local st = SEATS[pl.seat or 1]
    pl.x = nx + cs * st[1] + sn * st[2]
    pl.z = nz - sn * st[1] + cs * st[2]
    pl.y = self.y + st[3]
    pl.vy = 0
  end
  wake(dt, driven and speed > 2, nx, nz, fx, fz, w0)
end
"""

    private val BR_MEDKIT = """-- Medkit: walk over it to put it in your bag (tap HEAL to use it). It comes back after 25 seconds.
function start()
  phase = math.random() * 6
  home = self.y
  taken = 0
  player = find("Player")
  nearT = math.random() * 0.3
  near = true
end

function update(dt)
  if taken > 0 then
    taken = taken - dt
    if taken <= 0 then self.y = home end
    return
  end
  -- far from the player: nothing to animate (saves a lot of work on big maps)
  nearT = nearT - dt
  if nearT <= 0 then
    nearT = 0.3
    near = true
    if player ~= nil then
      local dx, dz = player.x - self.x, player.z - self.z
      near = dx * dx + dz * dz < 3600
    end
  end
  if not near then return end
  self.ry = self.ry + 120 * dt
  self.y = home + 0.15 + math.sin(time * 3 + phase) * 0.1
end

function oncollide(other)
  if taken > 0 or other.name ~= "Player" or other.dead then return end
  -- not taken by walking over it: it is offered in the loot window
  other.mapItems = other.mapItems or {}
  local item = self
  other.mapItems[self.name] = { field = "addMed", n = 1, seen = time, take = function()
    if taken > 0 then return end
    other.addMed = (other.addMed or 0) + 1
    taken = 25
    item.y = -50
  end }
end
"""

    private val BR_AMMO = """-- Ammo box (the kind and the amount are filled in when the game is built): walk over it. It comes back after 25 seconds.
function start()
  phase = math.random() * 6
  home = self.y
  taken = 0
  player = find("Player")
  nearT = math.random() * 0.3
  near = true
end

function update(dt)
  if taken > 0 then
    taken = taken - dt
    if taken <= 0 then self.y = home end
    return
  end
  -- far from the player: nothing to animate (saves a lot of work on big maps)
  nearT = nearT - dt
  if nearT <= 0 then
    nearT = 0.3
    near = true
    if player ~= nil then
      local dx, dz = player.x - self.x, player.z - self.z
      near = dx * dx + dz * dz < 3600
    end
  end
  if not near then return end
  self.ry = self.ry + 90 * dt
  self.y = home + 0.15 + math.sin(time * 3 + phase) * 0.1
end

function oncollide(other)
  if taken > 0 or other.name ~= "Player" or other.dead then return end
  -- not taken by walking over it: it is offered in the loot window
  other.mapItems = other.mapItems or {}
  local item = self
  other.mapItems[self.name] = { field = "%F%", n = %N%, seen = time, take = function()
    if taken > 0 then return end
    other.%F% = (other.%F% or 0) + %N%
    taken = 25
    item.y = -50
  end }
end
"""
    private val BR_WEAPON = """-- A weapon on the ground: walk over it to put it in your bag. It comes back after 60 seconds.
function start()
  phase = math.random() * 6
  home = self.y
  taken = 0
  player = find("Player")
  nearT = math.random() * 0.3
  near = true
end

function update(dt)
  if taken > 0 then
    taken = taken - dt
    if taken <= 0 then self.y = home end
    return
  end
  -- far from the player: nothing to animate (saves a lot of work on big maps)
  nearT = nearT - dt
  if nearT <= 0 then
    nearT = 0.3
    near = true
    if player ~= nil then
      local dx, dz = player.x - self.x, player.z - self.z
      near = dx * dx + dz * dz < 3600
    end
  end
  if not near then return end
  self.ry = self.ry + 60 * dt
  self.y = home + 0.15 + math.sin(time * 3 + phase) * 0.1
end

function oncollide(other)
  if taken > 0 or other.name ~= "Player" or other.dead then return end
  -- not taken by walking over it: it is offered in the loot window
  other.mapItems = other.mapItems or {}
  local item = self
  other.mapItems[self.name] = { field = "addWeapon", n = "%W%", seen = time, take = function()
    if taken > 0 then return end
    other.addWeapon = "%W%"
    taken = 60
    item.y = -50
  end }
end
"""
    private val BR_GRENADE = """-- Grenades: walk over them to put two in your bag. They come back after 40 seconds.
function start()
  phase = math.random() * 6
  home = self.y
  taken = 0
  player = find("Player")
  nearT = math.random() * 0.3
  near = true
end

function update(dt)
  if taken > 0 then
    taken = taken - dt
    if taken <= 0 then self.y = home end
    return
  end
  -- far from the player: nothing to animate (saves a lot of work on big maps)
  nearT = nearT - dt
  if nearT <= 0 then
    nearT = 0.3
    near = true
    if player ~= nil then
      local dx, dz = player.x - self.x, player.z - self.z
      near = dx * dx + dz * dz < 3600
    end
  end
  if not near then return end
  self.ry = self.ry + 100 * dt
  self.y = home + 0.15 + math.sin(time * 3 + phase) * 0.1
end

function oncollide(other)
  if taken > 0 or other.name ~= "Player" or other.dead then return end
  -- not taken by walking over it: it is offered in the loot window
  other.mapItems = other.mapItems or {}
  local item = self
  other.mapItems[self.name] = { field = "addGren", n = 2, seen = time, take = function()
    if taken > 0 then return end
    other.addGren = (other.addGren or 0) + 2
    taken = 40
    item.y = -50
  end }
end
"""
    private val FLOOR = """-- Game manager: 30 second timer
function start()
  last = -1
  over = false
  log("Coin Rush! Move, JUMP over red cubes, grab pyramids. VIEW button = 1st person.")
end

function update(dt)
  if over then return end
  local p = find("Player")
  if p == nil then return end
  local left = math.ceil(30 - time)
  if left ~= last then
    last = left
    if left > 0 then
      log("Time " .. left .. "   Score " .. (p.score or 0))
    end
  end
  if time >= 30 then
    over = true
    p.frozen = true
    log("TIME UP!  Final score: " .. (p.score or 0))
  end
end
"""

    private val PLAYER = """-- Joystick or tilt to move, JUMP button to hop.
-- The floor and walls are solid, so this script only needs gravity.
function start()
  self.score = 0
  self.frozen = false
  self.vy = 0
end

function update(dt)
  -- the VIEW button (or a quick tap on the joystick) switches first / third person
  if input.joyTap or input.buttonsPressed["View"] then
    camera.firstPerson = not camera.firstPerson
  end

  if self.frozen then return end
  local mx, mz = input.moveX * 2.5, input.moveZ * 2.5
  if input.joyActive then
    mx, mz = input.joyMoveX, input.joyMoveZ
  end
  local len = math.sqrt(mx * mx + mz * mz)
  if len > 1 then
    mx = mx / len
    mz = mz / len
  end
  self.x = self.x + mx * 6 * dt
  self.z = self.z + mz * 6 * dt

  -- gravity and jumping (self.grounded is set by the collision system)
  if self.grounded then
    if self.vy < 0 then self.vy = 0 end
    if input.jumpPressed then self.vy = 8 end
  end
  self.vy = self.vy - world.gravity * dt
  self.y = self.y + self.vy * dt

  if self.y < -10 then
    self.x = 0
    self.y = 1
    self.z = 0
    self.vy = 0
  end
end
"""

    private val LAMP = """-- A lantern that follows the player
function update(dt)
  local p = find("Player")
  if p then
    self.x = p.x
    self.z = p.z
    self.y = p.y + 2
  end
end
"""

    private val COIN = """-- Trigger: spins and bobs; oncollide runs when something overlaps it
function start()
  phase = math.random() * 6
end

function update(dt)
  self.ry = self.ry + 200 * dt
  self.y = 0.6 + math.sin(time * 4 + phase) * 0.12
end

function oncollide(other)
  if other.name == "Player" and not other.frozen then
    other.score = (other.score or 0) + 1
    self.x = math.random(-50, 50) / 10
    self.z = math.random(-50, 50) / 10
  end
end
"""

    private val HAZARD = """-- Trigger: slides side to side; jump over it or lose a point
function start()
  phase = math.random() * 6
end

function update(dt)
  self.x = math.sin(time * 1.2 + phase) * 4.5
  self.ry = self.ry + 60 * dt
end

function oncollide(other)
  if other.name == "Player" and not other.frozen then
    other.score = math.max(0, (other.score or 0) - 1)
    other.x = 0
    other.y = 1
    other.z = 0
    log("Ouch!  Score " .. other.score)
  end
end
"""

    private fun put(
        scene: Scene, shape: Shape, name: String,
        x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float,
        color: FloatArray, script: String, collider: Int = 0
    ) {
        val o = scene.add(shape, null, name)
        o.x = x; o.y = y; o.z = z
        o.sx = sx; o.sy = sy; o.sz = sz
        o.color = color
        o.script = script
        o.collider = collider
    }

    /**
     * A person made of simple parts that follow one invisible body (the root): head, helmet, torso, backpack,
     * two arms, two legs and a rifle. The root keeps the name, the script and the collision; scripts swing the
     * arms and legs through the parts' "swing" value. Front of the person is -z, like the rest of the sample.
     */
    /** Reads a file of the app's assets (set by the editor); used for the soldier model. */
    var assetReader: ((String) -> String?)? = null

    /** One part of the real soldier model (assets/soldier/<name>.obj): where its middle is and how big it is (the model fits a unit box). */
    private class SoldierPart(val name: String, val cx: Float, val cy: Float, val cz: Float, val ext: Float)

    private val SOLDIER = listOf(
        SoldierPart("head", 0.0027f, 0.7436f, 0.0095f, 0.3342f),
        SoldierPart("torso", -0.0065f, 0.2720f, 0.0004f, 0.8130f),
        SoldierPart("armL", -0.1601f, 0.2730f, 0.0062f, 0.7226f),
        SoldierPart("armR", 0.1592f, 0.2758f, 0.0073f, 0.7454f),
        // the legs are cut at the knee: a thigh (legL, legR) and a shin (shinL, shinR) that hangs on the thigh and bends at the knee
        SoldierPart("legL", -0.1212f, -0.2538f, 0.0102f, 0.5764f),
        SoldierPart("legR", 0.1226f, -0.2530f, 0.0062f, 0.5758f),
        SoldierPart("shinL", -0.1528f, -0.6310f, 0.0076f, 0.5360f),
        SoldierPart("shinR", 0.1486f, -0.6315f, 0.0058f, 0.5351f)
    )

    /** The six parts of the soldier model with their vertex colours, or null if the files cannot be read (then the old build is used). */
    /** The big building (assets/building/building.obj, vertex colours); null if the file or the editor cannot make it. */
    private fun buildingModel(): ModelData? {
        val provider = Builder.modelProvider ?: return null
        val reader = assetReader ?: return null
        return try {
            provider("building_v2.obj") { reader("building/building.obj") ?: "" }      // v2: the inside is painted (wooden floors, walls, ceilings)
        } catch (e: Throwable) {
            null
        }
    }

    private fun soldierModels(): Map<String, ModelData>? {
        val provider = Builder.modelProvider ?: return null
        val reader = assetReader ?: return null
        val out = HashMap<String, ModelData>()
        try {
            for (p in SOLDIER) {
                val md = provider("soldier_" + p.name + "_v1.obj") { reader("soldier/" + p.name + ".obj") ?: "" } ?: return null
                out[p.name] = md
            }
        } catch (e: Throwable) {
            return null
        }
        return out
    }

    /** A smooth body part (torso, arm, leg, head, helmet) from HumanMeshes; null if the editor cannot make the model file. */
    private fun bodyModel(kind: String): ModelData? {
        val provider = Builder.modelProvider ?: return null
        return provider("human_" + kind + "_v1.obj") { HumanMeshes.get(kind).obj }
    }

    private fun human(
        scene: Scene, name: String, x: Float, y: Float, z: Float, script: String,
        shirt: FloatArray, pants: FloatArray, helmet: FloatArray, isPlayer: Boolean = false, outfit: Int = 0
    ): SceneObject {
        val skin = floatArrayOf(0.93f, 0.74f, 0.6f)
        val dark = floatArrayOf(0.16f, 0.16f, 0.18f)
        val metal = floatArrayOf(0.13f, 0.13f, 0.15f)
        val metal2 = floatArrayOf(0.17f, 0.17f, 0.19f)
        val black = floatArrayOf(0.06f, 0.06f, 0.07f)
        val vestCol = floatArrayOf(0.17f, 0.18f, 0.16f)       // the dark tactical vest
        val packCol = floatArrayOf(0.27f, 0.32f, 0.21f)       // an olive backpack
        val bootCol = floatArrayOf(0.08f, 0.08f, 0.09f)
        val root = mk(scene, Shape.SPHERE, name, x, y, z, 0.9f, 1.8f, 0.9f, shirt, script)
        root.collider = 1
        root.shadow = false
        root.opacity = 0.02f       // the body is only the collision shape; the parts are what you see
        fun part(suffix: String, shape: Shape, dx: Float, dy: Float, dz: Float, sx: Float, sy: Float, sz: Float, color: FloatArray, ry: Float = 0f, rz: Float = 0f): SceneObject {
            val p = mk(scene, shape, name + " " + suffix, x + dx, y + dy, z + dz, sx, sy, sz, color)
            p.shadow = false
            p.ry = ry
            p.rz = rz
            Rig.bind(p, root)
            return p
        }
        // a smooth body part: its real size comes from the mesh (times the factors); without the model it is a box or an ellipsoid
        fun body(suffix: String, kind: String, fallback: Shape, dx: Float, dy: Float, dz: Float, fx: Float, fy: Float, fz: Float, color: FloatArray, ry: Float = 0f): SceneObject {
            val d = HumanMeshes.get(kind).dims
            val md = bodyModel(kind)
            val p = if (md != null) scene.add(Shape.MODEL, md, name + " " + suffix) else scene.add(fallback, null, name + " " + suffix)
            p.x = x + dx; p.y = y + dy; p.z = z + dz
            p.sx = d[0] * fx; p.sy = d[1] * fy; p.sz = d[2] * fz
            p.color = color
            p.shadow = false
            p.ry = ry
            Rig.bind(p, root)
            return p
        }
        // THE REAL SOLDIER MODEL (a PUBG character, simplified, with the colours of its textures on the vertices)
        val sm = soldierModels()
        if (sm != null) {
            val tints = arrayOf(floatArrayOf(1f, 1f, 1f), floatArrayOf(0.75f, 1.2f, 0.8f), floatArrayOf(0.8f, 0.95f, 1.25f), floatArrayOf(1.25f, 0.9f, 0.75f))
            val tint = tints[outfit and 3]
            val white = floatArrayOf(1f, 1f, 1f)
            val made = HashMap<String, SceneObject>()
            for (sp in SOLDIER) {
                val o = scene.add(Shape.MODEL, sm[sp.name], name + " " + sp.name)
                o.x = x + sp.cx; o.y = y + sp.cy; o.z = z + sp.cz
                o.sx = sp.ext; o.sy = sp.ext; o.sz = sp.ext
                o.color = if (sp.name == "head") white else tint
                o.shadow = false
                // the arms are turned inwards: the right hand and the left hand meet on the rifle
                if (sp.name == "armL") o.ry = -27f
                if (sp.name == "armR") o.ry = 4f
                // a shin hangs on its thigh (so it follows the thigh and bends at the knee); everything else hangs on the body
                val par = if (sp.name == "shinL") made["legL"] else if (sp.name == "shinR") made["legR"] else null
                Rig.bind(o, par ?: root)
                made[sp.name] = o
            }
        } else {
            body("head", "head", Shape.SPHERE, 0f, 0.72f, 0f, 1f, 1f, 1f, skin)
            if (isPlayer) {
                // short hair (the player has no helmet): a small cap on top of the head
                body("helm", "helmet", Shape.SPHERE, 0f, 0.805f, 0.01f, 0.93f, 0.75f, 0.94f, helmet)
                // the eyes
                part("eyeL", Shape.SPHERE, -0.04f, 0.745f, -0.100f, 0.03f, 0.022f, 0.02f, floatArrayOf(0.08f, 0.06f, 0.05f))
                part("eyeR", Shape.SPHERE, 0.04f, 0.745f, -0.100f, 0.03f, 0.022f, 0.02f, floatArrayOf(0.08f, 0.06f, 0.05f))
            } else {
                body("helm", "helmet", Shape.SPHERE, 0f, 0.8275f, 0f, 1f, 1f, 1f, helmet)
                // dark goggles under the helmet
                part("goggles", Shape.SPHERE, 0f, 0.745f, -0.10f, 0.2f, 0.06f, 0.075f, floatArrayOf(0.05f, 0.05f, 0.07f))
            }
            body("torso", "torso", Shape.CUBE, 0f, 0.30f, 0f, 1f, 1f, 1f, shirt)
            // the vest: the same shape, a little bigger, over the chest
            body("vest", "torso", Shape.CUBE, 0f, 0.35f, 0f, 1.12f, 0.68f, 1.3f, vestCol)
            part("pack", Shape.CUBE, 0f, 0.34f, 0.25f, 0.36f, 0.44f, 0.18f, packCol)
            part("belt", Shape.CUBE, 0f, 0.03f, 0f, 0.53f, 0.07f, 0.30f, black)
            part("pouch", Shape.CUBE, 0f, 0.27f, -0.19f, 0.40f, 0.13f, 0.07f, floatArrayOf(0.12f, 0.13f, 0.11f))
            // the arms are turned inwards: when they come up, the right hand holds the rifle on the right side and the left hand reaches across to it
            val armColor = if (isPlayer) skin else shirt
            val armL = body("armL", "arm", Shape.SPHERE, -0.31f, 0.30f, 0f, 1f, 1f, 1f, armColor, -46f)
            val armR = body("armR", "arm", Shape.SPHERE, 0.31f, 0.30f, 0f, 1f, 1f, 1f, armColor, 15f)
            val legL = body("legL", "leg", Shape.SPHERE, -0.12f, -0.45f, 0f, 1f, 1f, 1f, pants)
            val legR = body("legR", "leg", Shape.SPHERE, 0.12f, -0.45f, 0f, 1f, 1f, 1f, pants)
            if (isPlayer) {
                // short sleeves (the t-shirt): they sit on the upper arms and follow them
                for ((suffix, arm, ax) in listOf(Triple("sleeveL", armL, -0.31f), Triple("sleeveR", armR, 0.31f))) {
                    val sl = mk(scene, Shape.SPHERE, name + " " + suffix, x + ax, y + 0.46f, z, 0.17f, 0.26f, 0.17f, shirt)
                    sl.shadow = false
                    Rig.bind(sl, arm)
                }
            }
            // boots on the legs (they follow the leg when it swings)
            for ((suffix, leg, lx) in listOf(Triple("bootL", legL, -0.12f), Triple("bootR", legR, 0.12f))) {
                val b = mk(scene, Shape.SPHERE, name + " " + suffix, x + lx, y - 0.88f, z - 0.04f, 0.18f, 0.13f, 0.31f, bootCol)
                b.shadow = false
                Rig.bind(b, leg)
            }
            // bare hands on the end of each arm (they follow the arm, so they always hold the rifle)
            for ((suffix, arm, ax) in listOf(Triple("handL", armL, -0.31f), Triple("handR", armR, 0.31f))) {
                val h = mk(scene, Shape.SPHERE, name + " " + suffix, x + ax, y + 0.0f, z, 0.10f, 0.11f, 0.12f, skin)
                h.shadow = false
                Rig.bind(h, arm)
            }
        }
        val gx = if (sm != null) 0.15f else 0.19f      // the long gun: a little to the right of the middle
        val gdy = if (sm != null) 0.06f else 0f        // the hands of the model are higher and further forward
        val gdz = if (sm != null) -0.13f else 0f
        val sgz = if (sm != null) 0.20f else 0.37f     // the slung rifle lies on the back
        // the second rifle is slung diagonally on the back (a long gun that is not in the hands is carried on the back)
        part("sg1", Shape.CUBE, 0.07f, 0.36f, sgz, 0.07f, 0.95f, 0.08f, metal2, 0f, -22f)
        part("sg2", Shape.CUBE, 0.0f, 0.16f, sgz + 0.01f, 0.10f, 0.30f, 0.13f, black, 0f, -22f)
        // a LONG gun is carried on the right side (the stock at the right shoulder, not through the body):
        // receiver ("gun"), handguard g2, barrel g3, stock g4, magazine g5, grip g6, sight g7
        part("gun", Shape.CUBE, gx, 0.43f + gdy, -0.45f + gdz, 0.07f, 0.11f, 0.34f, metal)
        part("g2", Shape.CUBE, gx, 0.42f + gdy, -0.76f + gdz, 0.06f, 0.08f, 0.30f, metal2)
        part("g3", Shape.CUBE, gx, 0.43f + gdy, -1.06f + gdz, 0.03f, 0.03f, 0.30f, black)
        part("g4", Shape.CUBE, gx, 0.41f + gdy, -0.24f + gdz * 0.5f, 0.06f, 0.12f, 0.20f + (-gdz) * 1.2f, dark)
        part("g5", Shape.CUBE, gx, 0.29f + gdy, -0.50f + gdz, 0.05f, 0.18f, 0.07f, black)
        part("g6", Shape.CUBE, gx, 0.32f + gdy, -0.36f + gdz, 0.05f, 0.12f, 0.05f, metal)
        part("g7", Shape.CUBE, gx, 0.51f + gdy, -0.46f + gdz, 0.035f, 0.045f, 0.16f, black)
        // a SHORT gun (pistol, SMG) is held in the middle, where the two hands meet: body s1, barrel s2, grip s3, magazine s4
        // (only the player has them; the script shows the right ones for the weapon in the hands)
        if (isPlayer) {
            val sx = if (sm != null) 0.13f else 0.125f
            part("s1", Shape.CUBE, sx, 0.43f + gdy, -0.45f + gdz, 0.05f, 0.09f, 0.26f, metal).opacity = 0.02f
            part("s2", Shape.CUBE, sx, 0.44f + gdy, -0.62f + gdz, 0.025f, 0.025f, 0.12f, black).opacity = 0.02f
            part("s3", Shape.CUBE, sx, 0.34f + gdy, -0.40f + gdz, 0.045f, 0.11f, 0.05f, metal2).opacity = 0.02f
            part("s4", Shape.CUBE, sx, 0.31f + gdy, -0.50f + gdz, 0.04f, 0.16f, 0.06f, black).opacity = 0.02f
        }
        return root
    }

    private fun mk(
        scene: Scene, shape: Shape, name: String, x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float, color: FloatArray, script: String = ""
    ): SceneObject {
        val o = scene.add(shape, null, name)
        o.x = x; o.y = y; o.z = z
        o.sx = sx; o.sy = sy; o.sz = sz
        o.color = color
        o.script = script
        return o
    }

    /** A night camp: the fire lights the logs and trees, and smoke rises from it. */
    fun campfire(scene: Scene) {
        scene.objects.clear()
        scene.selected = null
        scene.addSettings()?.let {
            it.y = 45f; it.z = 0.1f; it.ry = 0f
            it.color = floatArrayOf(0.02f, 0.03f, 0.08f)
        }
        scene.addLight(Shape.SUN)?.let { it.sx = 0.15f; it.sy = 0.1f; it.color = floatArrayOf(0.6f, 0.7f, 1f) }
        mk(scene, Shape.CUBE, "Ground", 0f, -0.1f, 0f, 30f, 0.2f, 30f, floatArrayOf(0.2f, 0.34f, 0.18f))
        for (k in 0 until 4) {
            val a = k * 90f + 20f
            val rad = Math.toRadians(a.toDouble())
            val log = mk(scene, Shape.CUBE, "Log " + (k + 1), (Math.cos(rad) * 0.7).toFloat(), 0.12f, (Math.sin(rad) * 0.7).toFloat(),
                1.1f, 0.2f, 0.2f, floatArrayOf(0.35f, 0.22f, 0.12f))
            log.ry = -a + 90f
        }
        val fire = scene.addFire()
        fire.x = 0f; fire.z = 0f; fire.y = 0.1f; fire.sx = 1.1f; fire.sy = 1.6f
        val smoke = scene.addSmoke()
        smoke.x = 0f; smoke.z = 0f; smoke.y = 1.0f; smoke.sy = 6f; smoke.rx = 0.7f
        val rnd = kotlin.random.Random(5)
        for (k in 0 until 14) {
            val a = rnd.nextFloat() * 6.2831853f
            val d = 5f + rnd.nextFloat() * 7f
            val tr = scene.addTree(1)
            val s = 0.8f + rnd.nextFloat() * 0.6f
            tr.x = Math.cos(a.toDouble()).toFloat() * d
            tr.z = Math.sin(a.toDouble()).toFloat() * d
            tr.y = 0f
            tr.sx = 2f * s; tr.sy = 3.4f * s; tr.sz = 2f * s
            tr.ry = rnd.nextFloat() * 360f
            tr.shadow = false
        }
        scene.selected = null
    }

    /** Hills with a lake: floating crates ride the real wave height through waterHeight(). */
    fun lake(scene: Scene) {
        scene.objects.clear()
        scene.selected = null
        scene.addSettings()?.let {
            it.y = 70f; it.z = 0.4f; it.ry = 0.6f; it.wind = 0.4f; it.windDir = 40f
            it.color = floatArrayOf(0.55f, 0.75f, 0.92f)
        }
        scene.addLight(Shape.SUN)?.let { it.sx = 1.1f; it.sy = 0.35f }
        val land = scene.addTerrain()
        land.sx = 30f; land.sy = 4f; land.sz = 30f
        land.heights = TerrainGen.generate(7, 0.55f)
        land.hVersion++
        val sea = scene.addWater()
        sea.sx = 30f; sea.sz = 30f; sea.y = 1.2f; sea.sy = 0.3f; sea.rx = 1.2f; sea.ry = 40f
        val grass = scene.addGrass()
        grass.x = 0f; grass.z = 0f; grass.y = 0f; grass.sx = 30f; grass.sz = 30f
        val rnd = kotlin.random.Random(11)
        var trees = 0
        var tries = 0
        while (trees < 14 && tries < 300) {
            tries++
            val tx = (rnd.nextFloat() - 0.5f) * 27f
            val tz = (rnd.nextFloat() - 0.5f) * 27f
            val th = TerrainGen.heightAt(land, tx, tz) ?: continue
            if (th < sea.y + 0.3f || th > land.y + land.sy * 0.7f) continue
            val tr = scene.addTree(rnd.nextInt(2))
            val k = 0.8f + rnd.nextFloat() * 0.5f
            tr.x = tx; tr.z = tz; tr.y = th - 0.05f
            tr.sx = 2f * k; tr.sy = 3f * k; tr.sz = 2f * k
            tr.ry = rnd.nextFloat() * 360f
            tr.shadow = false
            trees++
        }
        val floater = "function update(dt)\n  local wy = waterHeight(self.x, self.z)\n  if wy then\n    self.y = wy + 0.1 + math.sin(time * 2 + self.x) * 0.03\n    self.rz = math.sin(time * 1.5 + self.x) * 8\n    self.rx = math.cos(time * 1.2 + self.z) * 8\n  end\nend\n"
        var made = 0
        var gz = -12f
        while (gz <= 12f && made < 5) {
            var gx = -12f
            while (gx <= 12f && made < 5) {
                val h = TerrainGen.heightAt(land, gx, gz)
                if (h != null && h < sea.y - 0.5f && (gx.toInt() + gz.toInt()) % 2 == 0) {
                    val o = mk(scene, if (made % 2 == 0) Shape.CUBE else Shape.SPHERE, "Floater " + (made + 1),
                        gx, sea.y, gz, 0.7f, 0.7f, 0.7f,
                        floatArrayOf(0.9f - made * 0.1f, 0.45f + made * 0.08f, 0.25f), floater)
                    o.emit = 0.1f
                    made++
                }
                gx += 3f
            }
            gz += 3f
        }
        scene.selected = null
    }

    /** A two-joint arm: rotating a bone swings every part attached to it. Scripts on the bones make it wave. */
    fun robotArm(scene: Scene) {
        scene.objects.clear()
        scene.selected = null
        mk(scene, Shape.CUBE, "Floor", 0f, -0.1f, 0f, 14f, 0.2f, 14f, floatArrayOf(0.35f, 0.38f, 0.42f))
        mk(scene, Shape.CUBE, "Base", 0f, 0.2f, 0f, 1.6f, 0.4f, 1.6f, floatArrayOf(0.25f, 0.28f, 0.33f))

        val shoulder = mk(scene, Shape.BONE, "Shoulder", 0f, 0.4f, 0f, 1f, 2f, 1f, floatArrayOf(1f, 1f, 1f),
            "-- swings the whole arm forward and back\nfunction update(dt)\n  self.rx = math.sin(time * 1.2) * 30\nend\n")
        val upper = mk(scene, Shape.CUBE, "Upper arm", 0f, 1.4f, 0f, 0.4f, 2f, 0.4f, floatArrayOf(0.85f, 0.35f, 0.3f))
        val elbow = mk(scene, Shape.BONE, "Elbow", 0f, 2.4f, 0f, 1f, 2f, 1f, floatArrayOf(1f, 1f, 1f),
            "-- bends the forearm (the elbow is attached to the shoulder, so it follows it)\nfunction update(dt)\n  self.rx = 20 + math.sin(time * 2.4) * 45\nend\n")
        val fore = mk(scene, Shape.CUBE, "Forearm", 0f, 3.4f, 0f, 0.35f, 2f, 0.35f, floatArrayOf(0.3f, 0.6f, 0.9f))
        val hand = mk(scene, Shape.SPHERE, "Hand", 0f, 4.55f, 0f, 0.6f, 0.6f, 0.6f, floatArrayOf(0.95f, 0.8f, 0.25f))

        Rig.bind(upper, shoulder)
        Rig.bind(elbow, shoulder)
        Rig.bind(fore, elbow)
        Rig.bind(hand, elbow)
        scene.selected = null
    }

    /** Collect coins for 30 seconds while dodging hazards. Tilt the phone or touch to move. */
    fun coinRush(scene: Scene) {
        scene.objects.clear()
        scene.selected = null
        put(scene, Shape.CUBE, "Floor", 0f, -0.1f, 0f, 12f, 0.2f, 12f, floatArrayOf(0.25f, 0.45f, 0.30f), FLOOR, 1)
        put(scene, Shape.SPHERE, "Player", 0f, 0.5f, 0f, 1f, 1f, 1f, floatArrayOf(0.30f, 0.55f, 0.90f), PLAYER, 1)
        val spots = arrayOf(
            floatArrayOf(-4f, -4f), floatArrayOf(4f, -4f), floatArrayOf(-4f, 4f), floatArrayOf(4f, 4f),
            floatArrayOf(0f, -4.5f), floatArrayOf(0f, 4.5f), floatArrayOf(-4.5f, 0f), floatArrayOf(4.5f, 0f)
        )
        for (i in spots.indices) {
            put(scene, Shape.PYRAMID, "Coin " + (i + 1), spots[i][0], 0.6f, spots[i][1],
                0.5f, 0.5f, 0.5f, floatArrayOf(0.95f, 0.78f, 0.15f), COIN, 2)
        }
        put(scene, Shape.CUBE, "Hazard 1", 0f, 0.4f, -2.5f, 0.8f, 0.8f, 0.8f, floatArrayOf(0.85f, 0.2f, 0.2f), HAZARD, 2)
        put(scene, Shape.CUBE, "Hazard 2", 0f, 0.4f, 2.5f, 0.8f, 0.8f, 0.8f, floatArrayOf(0.85f, 0.2f, 0.2f), HAZARD, 2)
        for (o in scene.objects) {
            when {
                o.name.startsWith("Coin") -> { o.emit = 0.45f; o.spec = 0.6f }
                o.name == "Player" -> { o.spec = 1f; o.gloss = 0.85f }
                o.name.startsWith("Hazard") -> o.emit = 0.3f
                o.name == "Floor" -> { o.pattern = 1; o.spec = 0f }
            }
        }
        val wall = floatArrayOf(0.45f, 0.35f, 0.30f)
        put(scene, Shape.CUBE, "Wall N", 0f, 0.5f, -6.2f, 12.8f, 1f, 0.4f, wall, "", 1)
        put(scene, Shape.CUBE, "Wall S", 0f, 0.5f, 6.2f, 12.8f, 1f, 0.4f, wall, "", 1)
        put(scene, Shape.CUBE, "Wall W", -6.2f, 0.5f, 0f, 0.4f, 1f, 12f, wall, "", 1)
        put(scene, Shape.CUBE, "Wall E", 6.2f, 0.5f, 0f, 0.4f, 1f, 12f, wall, "", 1)
        scene.addSettings()?.let {
            it.x = 18f; it.y = 45f; it.z = 0.2f
            it.color = floatArrayOf(0.09f, 0.11f, 0.20f)
        }
        scene.addLight(Shape.SUN)?.let { it.sx = 0.45f; it.sy = 0.2f }
        scene.addLight(Shape.LIGHT)?.let { it.y = 2.5f; it.sx = 2.2f; it.sy = 9f; it.script = LAMP }
        scene.addJoystick()
        scene.addButton()
        scene.addButton()?.let { it.name = "View"; it.x = 70f; it.y = 56f; it.sx = 0.8f }
        scene.selected = null
    }

    /** A PUBG-style island: loot houses, 8 enemy soldiers, a closing storm. Joystick, FIRE, RELOAD, JUMP, VIEW. */
    /**
     * Battle Royale. mode 0 = small island, 1 = large map (300 x 300, 16 houses, 20 enemies),
     * 2 = HUGE map (500 x 500, tall hills, deep lakes, watchtowers with stairs, 22 enemies).
     */
    fun battleRoyale(scene: Scene, mode: Int = 0, wheel: ModelData? = null, soldiers: Int = 0) {
        val large = mode >= 1
        val huge = mode >= 2
        val giant = mode >= 3
        val mega = mode == 4
        val map = if (mega) 1400f else if (giant) 800f else if (huge) 500f else if (large) 300f else 70f
        val sp = map / 70f                       // everything that is a distance scales with the map
        val relief = if (mega) 95f else if (giant) 70f else if (huge) 55f else if (large) 16f else 7f
        val slopeK = if (huge) 2.6f else 1f      // hills are steeper on the huge map, so house sites may be less flat
        val nHouses = if (mega) 8 else if (giant) 6 else if (huge) 5 else if (large) 4 else 3
        // every house gets its own random size: width, depth and ceiling height
        val minW = if (large) 31f else 14f
        val maxW = if (giant) 68f else if (huge) 56f else if (large) 42f else 14f
        val minD = if (large) 28f else 11f
        val maxD = if (giant) 57f else if (huge) 48f else if (large) 36f else 11f
        val minH = 4f
        val maxH = 5f                                // every floor has a ceiling 4 to 5 metres high
        val houseGap = if (mega) 70.0 else if (giant) 56.0 else if (huge) 48.0 else if (large) 40.0 else 24.0
        val maxFloors = 5                            // every house gets 1 to 5 floors at random
        val nTowers = if (mega) 6 else 4
        val towerGap = if (mega) 150.0 else if (giant) 110.0 else 70.0
        val nTrees = if (mega) 110 else if (giant) 80 else if (huge) 90 else if (large) 110 else 40
        val nBots = if (soldiers > 0) soldiers else if (mega) 16 else if (giant) 15 else if (huge) 15 else if (large) 14 else 8      // soldiers = the number typed when the sample game is loaded
        val nExtraLoot = if (mega) 40 else if (giant) 28 else if (huge) 22 else if (large) 14 else 6
        val rulesScript = BR_RULES.replace("SOLDIERS_N", nBots.toString())
        val doorScript = BR_DOOR.replace("local NBOTS = 8", "local NBOTS = " + nBots)
        val playerScriptBase = BR_PLAYER.replace("local NBOTS = 8", "local NBOTS = " + nBots)
        val zoneScript = when (mode) {
            0 -> BR_ZONE
            1 -> BR_ZONE
                .replace("local NPOSTS = 40", "local NPOSTS = 56")
                .replace("local stages = { { 35, 100, 22 }, { 30, 80, 12 }, { 25, 80, 5 } }", "local stages = { { 45, 160, 110 }, { 40, 140, 70 }, { 35, 120, 40 }, { 30, 100, 15 } }")
                .replace("  r = 38\n", "  r = 165\n")
                .replace("\"cube\", self.x, 8, self.z", "\"cube\", self.x, 20, self.z")
                .replace("p.sy = 16", "p.sy = 60")
                .replace("p.sx = 0.7", "p.sx = 1.2")
                .replace("p.sz = 0.7", "p.sz = 1.2")
                .replace("8 enemies on the island", nBots.toString() + " enemies on the island")
            4 -> BR_ZONE
                .replace("local NPOSTS = 40", "local NPOSTS = 130")
                .replace("local stages = { { 35, 100, 22 }, { 30, 80, 12 }, { 25, 80, 5 } }", "local stages = { { 150, 520, 580 }, { 135, 460, 370 }, { 120, 400, 210 }, { 90, 300, 110 }, { 70, 220, 40 } }")
                .replace("  r = 38\n", "  r = 770\n")
                .replace("\"cube\", self.x, 8, self.z", "\"cube\", self.x, 120, self.z")
                .replace("p.sy = 16", "p.sy = 340")
                .replace("p.sx = 0.7", "p.sx = 3.0")
                .replace("p.sz = 0.7", "p.sz = 3.0")
                .replace("8 enemies on the island", nBots.toString() + " enemies on the island")
            3 -> BR_ZONE
                .replace("local NPOSTS = 40", "local NPOSTS = 96")
                .replace("local stages = { { 35, 100, 22 }, { 30, 80, 12 }, { 25, 80, 5 } }", "local stages = { { 100, 360, 330 }, { 90, 320, 210 }, { 80, 280, 120 }, { 60, 200, 60 }, { 50, 160, 20 } }")
                .replace("  r = 38\n", "  r = 440\n")
                .replace("\"cube\", self.x, 8, self.z", "\"cube\", self.x, 80, self.z")
                .replace("p.sy = 16", "p.sy = 200")
                .replace("p.sx = 0.7", "p.sx = 2.2")
                .replace("p.sz = 0.7", "p.sz = 2.2")
                .replace("8 enemies on the island", nBots.toString() + " enemies on the island")
            else -> BR_ZONE
                .replace("local NPOSTS = 40", "local NPOSTS = 72")
                .replace("local stages = { { 35, 100, 22 }, { 30, 80, 12 }, { 25, 80, 5 } }", "local stages = { { 70, 240, 190 }, { 60, 200, 120 }, { 50, 160, 70 }, { 40, 120, 35 }, { 30, 100, 12 } }")
                .replace("  r = 38\n", "  r = 270\n")
                .replace("\"cube\", self.x, 8, self.z", "\"cube\", self.x, 60, self.z")
                .replace("p.sy = 16", "p.sy = 140")
                .replace("p.sx = 0.7", "p.sx = 1.6")
                .replace("p.sz = 0.7", "p.sz = 1.6")
                .replace("8 enemies on the island", nBots.toString() + " enemies on the island")
        }

        scene.objects.clear()
        scene.selected = null
        scene.addSettings()?.let {
            it.x = 12f; it.y = if (mega) 1900f else if (giant) 1100f else if (huge) 700f else if (large) 380f else 95f; it.z = 0.45f; it.ry = 0.55f; it.wind = 0.3f; it.windDir = 60f
            it.color = floatArrayOf(0.55f, 0.75f, 0.92f)
        }
        scene.addLight(Shape.SUN)?.let { it.sx = 1.1f; it.sy = 0.4f }
        val land = scene.addTerrain()
        land.sx = map; land.sy = relief; land.sz = map
        land.heights = TerrainGen.generate(3, 0.6f)
        land.hVersion++
        val sea = scene.addWater()
        sea.sx = map * 1.3f; sea.sz = map * 1.3f; sea.y = relief * (if (huge) 0.34f else 0.3f); sea.sy = if (huge) 0.35f else 0.2f
        // beach: near the four edges the land slopes down to just above the sea, so there is no tall wall at the water
        val hs = land.heights!!
        val n = TerrainGen.N
        val shore = (sea.y + 0.4f) / relief
        val beach = 14    // cells from the edge
        for (j in 0..n) for (i in 0..n) {
            val d = minOf(i, j, minOf(n - i, n - j))
            val k = j * (n + 1) + i
            if (d < beach && hs[k] > shore) {
                val t = d / beach.toFloat()
                hs[k] = shore + (hs[k] - shore) * t * t * (3f - 2f * t)
            }
        }
        land.hVersion++
        val seaY = sea.y
        val grass = scene.addGrass()
        grass.x = 0f; grass.z = 0f; grass.y = 0f; grass.sx = if (giant) 180f else if (huge) 140f else if (large) 100f else 50f; grass.sz = if (giant) 180f else if (huge) 140f else if (large) 100f else 50f; grass.rx = 0.6f

        val rnd = kotlin.random.Random(21)
        fun ground(x: Float, z: Float): Float? = TerrainGen.heightAt(land, x, z)

        // ---- storm centre: the highest ground near the middle ----
        var zcx = 0f
        var zcz = 0f
        var zbest = -1f
        for (k in 0 until 120) {
            val x = (rnd.nextFloat() - 0.5f) * 0.4f * map
            val z = (rnd.nextFloat() - 0.5f) * 0.4f * map
            val h = ground(x, z) ?: continue
            if (h > zbest) { zbest = h; zcx = x; zcz = z }
        }

        if (huge) { grass.x = zcx; grass.z = zcz }

        // ---- houses (like a real building): random size, ceilings 4 to 5 metres on every floor, 1 to 5 floors, rooms inside,
        //      a stair for each floor and a sliding front door; the ground under the house is levelled, so you just walk in ----
        val stairLua = StringBuilder("{")
        var stairCount = 0
        // one flight of stairs for the player script (it gives the floor height there); dir 0 = climbs towards -z, 1 = towards +z
        fun addStair(x0: Float, x1: Float, z0: Float, z1: Float, tread: Float, n: Int, rise: Float, base: Float, dir: Int, smooth: Boolean = false) {
            if (stairCount++ > 0) stairLua.append(", ")
            stairLua.append("{ x0 = ").append(x0).append(", x1 = ").append(x1).append(", z0 = ").append(z0).append(", z1 = ").append(z1)
                .append(", tread = ").append(tread).append(", n = ").append(n).append(", rise = ").append(rise)
                .append(", base = ").append(base).append(", dir = ").append(dir).append(", smooth = ").append(smooth).append(" }")
        }
        val houseLoot = ArrayList<FloatArray>()      // x, y, z, 0 = medkit / 1 = ammo box / 2 = weapon / 3 = grenades
        // level the ground under a house (and a little beyond), so the door is simply walked into: no stairs, no steps
        fun flattenPad(cx: Float, cz: Float, hw: Float, hd: Float, level: Float) {
            val hs = land.heights ?: return
            val n = TerrainGen.N
            val vv = n + 1
            val tgt = ((level - land.y) / maxOf(land.sy, 0.001f)).coerceIn(0f, 1f)
            val u0 = (cx - hw - 0.6f - land.x) / land.sx + 0.5f
            val u1 = (cx + hw + 0.6f - land.x) / land.sx + 0.5f
            val v0 = (cz - hd - 0.6f - land.z) / land.sz + 0.5f
            val v1 = (cz + hd + 0.6f - land.z) / land.sz + 0.5f
            val i0 = Math.floor((u0 * n).toDouble()).toInt()
            val i1 = Math.ceil((u1 * n).toDouble()).toInt()
            val j0 = Math.floor((v0 * n).toDouble()).toInt()
            val j1 = Math.ceil((v1 * n).toDouble()).toInt()
            for (j in (j0 - 1)..(j1 + 1)) for (i in (i0 - 1)..(i1 + 1)) {
                if (i < 0 || j < 0 || i > n || j > n) continue
                val core = i in i0..i1 && j in j0..j1
                val k = j * vv + i
                hs[k] = if (core) tgt else (hs[k] + tgt) / 2f
            }
            land.hVersion++
        }
        val houses = ArrayList<FloatArray>()         // centre x, centre z, floor top y, lowest ground, floors, width, depth, room height
        // ---- the big building (a school with 3 floors): a flat spot, levelled; it counts as a house with 0 floors, so everything keeps away from it ----
        var bld: FloatArray? = null
        if (map >= 300f) {
            var bt = 0
            while (bld == null && bt < 800) {
                bt++
                val bx = (rnd.nextFloat() - 0.5f) * 0.6f * map
                val bz = (rnd.nextFloat() - 0.5f) * 0.6f * map
                var lo = 1e9f
                var hi = -1e9f
                var sum = 0f
                var ok = true
                for (fx in floatArrayOf(-0.5f, 0f, 0.5f)) for (fz in floatArrayOf(-0.5f, 0f, 0.5f)) {
                    val g = ground(bx + fx * BuildingData.WIDTH, bz + fz * BuildingData.DEPTH)
                    if (g == null) ok = false else { lo = minOf(lo, g); hi = maxOf(hi, g); sum += g }
                }
                if (!ok || lo < seaY + 0.8f || hi - lo > 4.5f) continue
                bld = floatArrayOf(bx, bz, sum / 9f)
            }
        }
        bld?.let { b ->
            flattenPad(b[0], b[1], BuildingData.WIDTH * 0.5f + 1f, BuildingData.DEPTH * 0.5f + 1f, b[2])
            houses.add(floatArrayOf(b[0], b[1], b[2] + 0.02f, b[2], 0f, BuildingData.WIDTH, BuildingData.DEPTH, 3.9f))
        }
        var tries = 0
        while (houses.size < nHouses && tries < 4000) {
            tries++
            val hw = minW + rnd.nextFloat() * (maxW - minW)
            val hd = minD + rnd.nextFloat() * (maxD - minD)
            val hr = minH + rnd.nextFloat() * (maxH - minH)
            val hx = (rnd.nextFloat() - 0.5f) * 0.7f * map
            val hz = (rnd.nextFloat() - 0.5f) * 0.7f * map
            var lo = 1e9f
            var hi = -1e9f
            var sum = 0f
            var ok = true
            for (fx in floatArrayOf(-0.46f, 0f, 0.46f)) for (fz in floatArrayOf(-0.46f, 0f, 0.46f)) {
                val g = ground(hx + fx * hw, hz + fz * hd)
                if (g == null) ok = false else { lo = minOf(lo, g); hi = maxOf(hi, g); sum += g }
            }
            // a big building may stand on a podium: the foundation reaches down to the lowest ground
            val tol = (2.5f + 0.06f * maxOf(hw, hd)) * (if (tries < 2000) 1f else 1.8f)
            if (!ok || lo < seaY + 0.6f || hi - lo > tol) continue
            val reach = 0.5f * maxOf(hw, hd)
            if (houses.any { Math.hypot((it[0] - hx).toDouble(), (it[1] - hz).toDouble()) < reach + 0.5f * maxOf(it[5], it[6]) + 14.0 + 2.0 * (map / TerrainGen.N) }) continue
            var floors = 1 + rnd.nextInt(maxFloors)
            floors = minOf(floors, maxOf(1, (36f / (hr + 0.3f)).toInt()))     // very high rooms: fewer floors
            val lvl = sum / 9f
            flattenPad(hx, hz, hw, hd, lvl)
            houses.add(floatArrayOf(hx, hz, lvl + 0.02f, lvl, floors.toFloat(), hw, hd, hr))
        }
        var wallN = 0
        // walls, roofs and decks all stop bullets (the scripts look for objects named "Wall n")
        fun wall(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, color: FloatArray = floatArrayOf(0.78f, 0.70f, 0.55f), pat: Int = 0) {
            wallN++
            val o = mk(scene, Shape.CUBE, "Wall " + wallN, x, y, z, sx, sy, sz, color)
            o.collider = 1
            o.pattern = pat
        }
        var houseN = 0
        var doorN = 0
        val planks = 4
        val tiles = 5
        val plaster = 6
        val concrete = 7
        val woodC = floatArrayOf(0.62f, 0.46f, 0.3f)
        val innerC = floatArrayOf(0.9f, 0.87f, 0.8f)
        val concreteC = floatArrayOf(0.6f, 0.6f, 0.61f)
        // looks of the houses: wall colour, wall material, roof colour
        val wallLooks = arrayOf(
            Triple(floatArrayOf(0.74f, 0.42f, 0.33f), 3, 0), Triple(floatArrayOf(0.9f, 0.84f, 0.68f), plaster, 1),
            Triple(floatArrayOf(0.7f, 0.72f, 0.74f), concrete, 2), Triple(floatArrayOf(0.68f, 0.76f, 0.63f), plaster, 0),
            Triple(floatArrayOf(0.84f, 0.68f, 0.47f), 3, 1), Triple(floatArrayOf(0.94f, 0.86f, 0.58f), plaster, 2)
        )
        val roofLooks = arrayOf(floatArrayOf(0.58f, 0.22f, 0.17f), floatArrayOf(0.4f, 0.28f, 0.2f), floatArrayOf(0.3f, 0.34f, 0.4f))
        // the house being built (the helpers below use these)
        var rh = 3.9f           // room height
        var sillH = 1.0f
        var headH = 2.6f
        var winW = 2.2f
        fun wx(base: Float, z: Float, a: Float, b: Float, y0: Float, y1: Float, th: Float, c: FloatArray, pat: Int) {
            if (b - a < 0.05f || y1 - y0 < 0.05f) return
            wall((a + b) / 2f, base + (y0 + y1) / 2f, z, b - a, y1 - y0, th, c, pat)
        }
        fun wz(base: Float, x: Float, a: Float, b: Float, y0: Float, y1: Float, th: Float, c: FloatArray, pat: Int) {
            if (b - a < 0.05f || y1 - y0 < 0.05f) return
            wall(x, base + (y0 + y1) / 2f, (a + b) / 2f, th, y1 - y0, b - a, c, pat)
        }
        // a long wall with [count] evenly spread window openings (solid below the sill and above the head)
        fun runX(base: Float, z: Float, a: Float, b: Float, count: Int, th: Float, c: FloatArray, pat: Int) {
            var x = a
            for (i in 0 until count) {
                val m = a + (i + 0.5f) * (b - a) / count
                wx(base, z, x, m - winW / 2f, 0f, rh, th, c, pat)
                wx(base, z, m - winW / 2f, m + winW / 2f, 0f, sillH, th, c, pat)
                wx(base, z, m - winW / 2f, m + winW / 2f, headH, rh, th, c, pat)
                x = m + winW / 2f
            }
            wx(base, z, x, b, 0f, rh, th, c, pat)
        }
        fun runZ(base: Float, x: Float, a: Float, b: Float, count: Int, th: Float, c: FloatArray, pat: Int) {
            var zz = a
            for (i in 0 until count) {
                val m = a + (i + 0.5f) * (b - a) / count
                wz(base, x, zz, m - winW / 2f, 0f, rh, th, c, pat)
                wz(base, x, m - winW / 2f, m + winW / 2f, 0f, sillH, th, c, pat)
                wz(base, x, m - winW / 2f, m + winW / 2f, headH, rh, th, c, pat)
                zz = m + winW / 2f
            }
            wz(base, x, zz, b, 0f, rh, th, c, pat)
        }
        // ---- furniture for the houses: tables with chairs, beds, sofas, shelves, wardrobes, kitchen counters, TVs, crates ----
        class Fp(val ox: Float, val oz: Float, val pw: Float, val pd: Float, val y0: Float, val ph: Float, val col: FloatArray, val pat: Int, val solid: Boolean)
        class Fitem(val w: Float, val d: Float, val parts: List<Fp>)
        val fDark = floatArrayOf(0.30f, 0.19f, 0.11f)
        val fLight = floatArrayOf(0.64f, 0.48f, 0.30f)
        val fWhite = floatArrayOf(0.88f, 0.88f, 0.85f)
        val fBlack = floatArrayOf(0.06f, 0.06f, 0.07f)
        val fCrate = floatArrayOf(0.55f, 0.42f, 0.22f)
        val fabrics = arrayOf(
            floatArrayOf(0.45f, 0.47f, 0.50f), floatArrayOf(0.60f, 0.20f, 0.18f), floatArrayOf(0.20f, 0.32f, 0.55f),
            floatArrayOf(0.25f, 0.45f, 0.30f), floatArrayOf(0.78f, 0.70f, 0.52f)
        )
        var furnN = 0
        val withFurniture = false                    // furniture is switched off (the code stays here)
        // a chair at (cx, cz) whose back is on side 0 = +z, 1 = -z, 2 = +x, 3 = -x
        fun chairParts(cx: Float, cz: Float, back: Int): List<Fp> {
            val bx = floatArrayOf(0f, 0f, 0.2f, -0.2f)[back]
            val bz = floatArrayOf(0.2f, -0.2f, 0f, 0f)[back]
            val sideBack = back >= 2
            return listOf(
                Fp(cx, cz, 0.3f, 0.3f, 0f, 0.42f, fDark, planks, false),
                Fp(cx, cz, 0.5f, 0.5f, 0.42f, 0.06f, fLight, planks, false),
                Fp(cx + bx, cz + bz, if (sideBack) 0.06f else 0.5f, if (sideBack) 0.5f else 0.06f, 0.48f, 0.45f, fLight, planks, false)
            )
        }
        // kinds: 0 bed, 1 sofa, 2 bookshelf, 3 wardrobe, 4 kitchen counter, 5 fridge, 6 TV on a cabinet, 7 crate, 8 table with 4 chairs, 9 table with 2 chairs, 10 dresser
        fun makeFurniture(kind: Int): Fitem {
            val fab = fabrics[rnd.nextInt(fabrics.size)]
            return when (kind) {
                0 -> Fitem(1.1f, 2.1f, listOf(
                    Fp(0f, 0f, 1.1f, 2.1f, 0f, 0.35f, fDark, planks, true),
                    Fp(0f, 0.02f, 1.0f, 1.95f, 0.35f, 0.2f, fab, 0, true),
                    Fp(0f, -0.82f, 0.8f, 0.35f, 0.55f, 0.12f, fWhite, 0, false)))
                1 -> Fitem(2.0f, 0.95f, listOf(
                    Fp(0f, 0.05f, 2.0f, 0.85f, 0f, 0.45f, fab, 0, true),
                    Fp(0f, -0.38f, 2.0f, 0.2f, 0.45f, 0.5f, fab, 0, true)))
                2 -> Fitem(1.3f, 0.4f, listOf(Fp(0f, 0f, 1.3f, 0.4f, 0f, 2.0f, fDark, planks, true)))
                3 -> Fitem(1.0f, 0.6f, listOf(Fp(0f, 0f, 1.0f, 0.6f, 0f, 2.2f, fLight, planks, true)))
                4 -> Fitem(2.4f, 0.7f, listOf(
                    Fp(0f, 0f, 2.4f, 0.7f, 0f, 0.88f, fWhite, 0, true),
                    Fp(0f, 0f, 2.5f, 0.78f, 0.88f, 0.05f, fDark, planks, true)))
                5 -> Fitem(0.8f, 0.7f, listOf(Fp(0f, 0f, 0.8f, 0.7f, 0f, 1.8f, fWhite, 0, true)))
                6 -> Fitem(1.4f, 0.45f, listOf(
                    Fp(0f, 0f, 1.4f, 0.45f, 0f, 0.5f, fDark, planks, true),
                    Fp(0f, -0.1f, 1.0f, 0.07f, 0.55f, 0.6f, fBlack, 0, false)))
                7 -> Fitem(0.9f, 0.9f, listOf(Fp(0f, 0f, 0.9f, 0.9f, 0f, 0.9f, fCrate, planks, true)))
                10 -> Fitem(1.2f, 0.5f, listOf(Fp(0f, 0f, 1.2f, 0.5f, 0f, 0.85f, fLight, planks, true)))
                else -> {
                    val four = kind == 8
                    val parts = ArrayList<Fp>()
                    parts.add(Fp(0f, 0f, 1.6f, 0.9f, 0.72f, 0.08f, fLight, planks, true))
                    parts.add(Fp(-0.62f, 0f, 0.1f, 0.75f, 0f, 0.72f, fDark, planks, true))
                    parts.add(Fp(0.62f, 0f, 0.1f, 0.75f, 0f, 0.72f, fDark, planks, true))
                    parts.addAll(chairParts(0f, 0.8f, 0))
                    parts.addAll(chairParts(0f, -0.8f, 1))
                    if (four) {
                        parts.addAll(chairParts(1.15f, 0f, 2))
                        parts.addAll(chairParts(-1.15f, 0f, 3))
                    }
                    Fitem(if (four) 2.8f else 1.6f, 2.1f, parts)
                }
            }
        }
        // puts a piece down: facing 0 = front towards +z, 1 = -z, 2 = +x, 3 = -x
        fun placeFurniture(item: Fitem, facing: Int, px: Float, pz: Float, base: Float, house: Int) {
            val fx = floatArrayOf(0f, 0f, 1f, -1f)[facing]
            val fz = floatArrayOf(1f, -1f, 0f, 0f)[facing]
            val rx = floatArrayOf(1f, -1f, 0f, 0f)[facing]
            val rz = floatArrayOf(0f, 0f, -1f, 1f)[facing]
            for (p in item.parts) {
                val wx = px + rx * p.ox + fx * p.oz
                val wz = pz + rz * p.ox + fz * p.oz
                val sxw = Math.abs(rx) * p.pw + Math.abs(fx) * p.pd
                val szw = Math.abs(rz) * p.pw + Math.abs(fz) * p.pd
                furnN++
                val o = mk(scene, Shape.CUBE, "Furniture " + house + "-" + furnN, wx, base + p.y0 + p.ph / 2f, wz, sxw, p.ph, szw, p.col)
                o.pattern = p.pat
                o.collider = if (p.solid) 1 else 0
                o.shadow = false
            }
        }
        for (h in houses) {
            if (h[4] < 0.5f) continue         // the big building is made below
            houseN++
            val cx = h[0]
            val cz = h[1]
            val top = h[2]
            val lo = h[3]
            val floors = h[4].toInt()
            val W = h[5]
            val D = h[6]
            rh = h[7]
            val hw = W / 2f
            val hd = D / 2f
            val floorH = rh + 0.3f                 // room height and a 0.3 slab
            sillH = if (rh < 4.5f) 1.0f else 1.2f
            headH = sillH + minOf(3.2f, rh * 0.45f)
            winW = if (W < 20f) 2.2f else 2.6f + 0.02f * W
            val look = wallLooks[rnd.nextInt(wallLooks.size)]
            val wc = look.first
            val wp = look.second
            val roofC = roofLooks[look.third]
            val slabH = top - lo + 0.3f   // the floor surface is exactly at 'top' (no step at the door)
            val slab = mk(scene, Shape.CUBE, "Floor " + houseN, cx, lo - 0.3f + slabH / 2f, cz, W + 0.6f, slabH, D + 0.6f, woodC)
            slab.collider = 1
            slab.pattern = planks
            // the stairs: along the west wall going north, then the east wall going south, and so on; a long gentle ramp of boards
            val sw = 2.6f                               // width of the stair strip
            val runLen = minOf(D - 4f, floorH * 1.5f)       // how far one flight reaches
            val doorW = if (W < 20f) 2.2f else 3.2f
            val doorH = minOf(rh, 4.2f)
            for (k in 0 until floors) {
                val base = top + k * floorH
                val nx = maxOf(1, Math.round(W / 24f))     // windows along the front and back
                val nz = maxOf(1, Math.round(D / 24f))     // windows along the sides
                if (k == 0) {
                    runX(base, cz - hd, cx - hw, cx + hw, nx, 0.3f, wc, wp)                     // back
                    runZ(base, cx + hw - 0.15f, cz - hd, cz + hd, nz, 0.3f, wc, wp)              // east side
                    wz(base, cx - hw + 0.15f, cz - hd, cz + hd, 0f, rh, 0.3f, wc, wp)             // west side (the stair)
                    // the front: a doorway in the middle, windows on both sides of it
                    runX(base, cz + hd, cx - hw, cx - doorW / 2f, maxOf(1, nx / 2), 0.3f, wc, wp)
                    runX(base, cz + hd, cx + doorW / 2f, cx + hw, maxOf(1, nx / 2), 0.3f, wc, wp)
                    wx(base, cz + hd, cx - doorW / 2f, cx + doorW / 2f, doorH, rh, 0.3f, wc, wp)  // above the door
                } else {
                    wx(base, cz - hd, cx - hw, cx + hw, 0f, rh, 0.3f, wc, wp)
                    wz(base, cx + hw - 0.15f, cz - hd, cz + hd, 0f, rh, 0.3f, wc, wp)
                    wz(base, cx - hw + 0.15f, cz - hd, cz + hd, 0f, rh, 0.3f, wc, wp)
                    runX(base, cz + hd, cx - hw, cx + hw, nx, 0.3f, wc, wp)
                }
                // rooms: a wall across the middle with a doorway (the stair strips stay open) ...
                val pl = cx - hw + sw + 0.4f
                val pr = cx + hw - sw - 0.4f
                wx(base, cz, pl, cx - 1.6f, 0f, rh, 0.2f, innerC, plaster)
                wx(base, cz, cx + 1.6f, pr, 0f, rh, 0.2f, innerC, plaster)
                // ... and on the ground floor two more across the back, with a doorway each: three rooms in the back
                if (k == 0) {
                    for (px in floatArrayOf(cx - W * 0.17f, cx + W * 0.17f)) {
                        val dz = cz - hd * 0.5f
                        wz(base, px, cz - hd + 0.15f, dz - 1.5f, 0f, rh, 0.2f, innerC, plaster)
                        wz(base, px, dz + 1.5f, cz - 0.1f, 0f, rh, 0.2f, innerC, plaster)
                    }
                }
            }
            // the front door slides sideways in front of the wall when somebody comes close (see BR_DOOR)
            doorN++
            val door = mk(scene, Shape.CUBE, "Door " + doorN, cx, top + doorH / 2f, cz + hd + 0.24f, doorW, doorH, 0.12f, floatArrayOf(0.42f, 0.27f, 0.15f), doorScript)
            door.collider = 1
            door.shadow = false
            door.pattern = planks
            // no steps outside: the ground is levelled, you just walk in. A flat landing through the doorway lifts the player over the 2 cm sill.
            addStair(cx - doorW / 2f - 0.2f, cx + doorW / 2f + 0.2f, cz + hd - 1.0f, cz + hd + 1.6f, 0.8f, 1, 0f, top, 0)
            // upper floors: a slab with a hole where the stair comes up
            val zS = cz + hd - 1.0f                      // where a flight going north starts (south end)
            val zN = cz - hd + 1.0f                      // where a flight going south starts (north end)
            for (k in 1 until floors) {
                val level = top + k * floorH
                val westStrip = (k - 1) % 2 == 0          // the flight that arrives here: west side (going north) or east side (going south)
                val sy = level - 0.15f
                if (westStrip) {
                    val capEnd = zS - runLen                  // the ramp reaches this floor here
                    wall(cx + sw / 2f + 0.05f, sy, cz, W - sw + 0.1f, 0.3f, D + 0.2f, woodC, planks)               // everything east of the hole
                    wall(cx - hw + sw / 2f, sy, (cz - hd - 0.1f + capEnd) / 2f, sw + 0.1f, 0.3f, capEnd - (cz - hd - 0.1f), woodC, planks)  // the landing at the north end
                } else {
                    val capStart = zN + runLen
                    wall(cx - sw / 2f - 0.05f, sy, cz, W - sw + 0.1f, 0.3f, D + 0.2f, woodC, planks)
                    wall(cx + hw - sw / 2f, sy, (capStart + cz + hd + 0.1f) / 2f, sw + 0.1f, 0.3f, cz + hd + 0.1f - capStart, woodC, planks)
                }
            }
            // one flight per floor: a single long board ramp for the looks, and the stair list for the player script
            for (j in 0 until floors - 1) {
                val base = top + j * floorH
                val west = j % 2 == 0
                val n = Math.ceil((floorH / 0.6f).toDouble()).toInt()
                val tread = runLen / n
                val rise = floorH / n
                val phi = Math.atan((floorH / runLen).toDouble())
                val len = Math.sqrt((runLen * runLen + floorH * floorH).toDouble()).toFloat()
                val zMid = if (west) zS - runLen / 2f else zN + runLen / 2f
                val xs = if (west) cx - hw + sw / 2f else cx + hw - sw / 2f
                val ramp = mk(
                    scene, Shape.CUBE, "Stair " + houseN + "-" + j, xs, base + floorH / 2f - 0.2f / Math.cos(phi).toFloat(), zMid,
                    sw - 0.3f, 0.4f, len, woodC
                )
                ramp.pattern = planks
                ramp.rx = Math.toDegrees(phi).toFloat() * (if (west) 1f else -1f)
                if (west) addStair(cx - hw, cx - hw + sw, zS - runLen, zS, tread, n, rise, base, 0, true)
                else addStair(cx + hw - sw, cx + hw, zN, zN + runLen, tread, n, rise, base, 1, true)
            }
            wall(cx, top + (floors - 1) * floorH + rh + 0.15f, cz, W + 0.8f, 0.3f, D + 0.8f, roofC, tiles)
            // loot: one in each of the three back rooms of the ground floor, one on each upper floor
            houseLoot.add(floatArrayOf(cx - W * 0.34f, top + 0.5f, cz - hd * 0.7f, 0f))
            houseLoot.add(floatArrayOf(cx, top + 0.5f, cz - hd * 0.7f, 1f))
            houseLoot.add(floatArrayOf(cx + W * 0.34f, top + 0.5f, cz - hd * 0.7f, 2f))
            houseLoot.add(floatArrayOf(cx - W * 0.1f, top + 0.5f, cz + hd * 0.5f, 3f))
            for (k in 1 until floors) {
                houseLoot.add(floatArrayOf(cx + W * 0.12f, top + k * floorH + 0.5f, cz + hd * 0.2f, if (k % 3 == 0) 2f else if (k % 3 == 1) 1f else 0f))
            }
            // furniture on every floor: between the two stair strips, along the walls or free in the room, never in a doorway or on a loot spot
            if (withFurniture) run {
                val ix0 = cx - hw + sw + 0.7f
                val ix1 = cx + hw - sw - 0.7f
                val iz0 = cz - hd + 0.2f
                val iz1 = cz + hd - 0.2f
                val cnt = ((ix1 - ix0) * (iz1 - iz0) / 45f).toInt().coerceIn(2, 6)
                val kinds = intArrayOf(0, 0, 1, 2, 2, 3, 4, 5, 6, 7, 8, 9, 10)
                val pl2 = cx - hw + sw + 0.4f
                val pr2 = cx + hw - sw - 0.4f
                for (k in 0 until floors) {
                    val base = top + k * floorH
                    val bad = ArrayList<FloatArray>()      // rectangles that stay empty: minX, maxX, minZ, maxZ
                    bad.add(floatArrayOf(pl2 - 0.1f, pr2 + 0.1f, cz - 0.1f, cz + 0.1f))          // the wall across the middle
                    bad.add(floatArrayOf(cx - 2.1f, cx + 2.1f, cz - 1.3f, cz + 1.3f))            // and its doorway
                    if (k == 0) {
                        bad.add(floatArrayOf(cx - doorW / 2f - 1.2f, cx + doorW / 2f + 1.2f, cz + hd - 3.4f, cz + hd))   // in front of the door
                        for (px in floatArrayOf(cx - W * 0.17f, cx + W * 0.17f)) {
                            val dz = cz - hd * 0.5f
                            bad.add(floatArrayOf(px - 0.1f, px + 0.1f, cz - hd, cz - 0.1f))       // the walls across the back
                            bad.add(floatArrayOf(px - 1.3f, px + 1.3f, dz - 1.9f, dz + 1.9f))     // and their doorways
                        }
                        val lx = floatArrayOf(cx - W * 0.34f, cx, cx + W * 0.34f, cx - W * 0.1f)
                        val lz = floatArrayOf(cz - hd * 0.7f, cz - hd * 0.7f, cz - hd * 0.7f, cz + hd * 0.5f)
                        for (q in 0 until 4) bad.add(floatArrayOf(lx[q] - 1.0f, lx[q] + 1.0f, lz[q] - 1.0f, lz[q] + 1.0f))   // the loot
                    } else {
                        bad.add(floatArrayOf(cx + W * 0.12f - 1.0f, cx + W * 0.12f + 1.0f, cz + hd * 0.2f - 1.0f, cz + hd * 0.2f + 1.0f))
                    }
                    val placed = ArrayList<FloatArray>()
                    var n = 0
                    var tries = 0
                    while (n < cnt && tries < 80) {
                        tries++
                        val kind = kinds[rnd.nextInt(kinds.size)]
                        val item = makeFurniture(kind)
                        val freeStanding = kind == 7 || kind == 8 || kind == 9
                        var facing = 0
                        var pz = 0f
                        if (!freeStanding) {
                            when (rnd.nextInt(4)) {
                                0 -> { facing = 0; pz = cz - hd + 0.15f + 0.08f + item.d / 2f }           // the back wall
                                1 -> { facing = 0; pz = cz + 0.1f + 0.06f + item.d / 2f }                 // the middle wall, south face
                                2 -> { facing = 1; pz = cz - 0.1f - 0.06f - item.d / 2f }                 // the middle wall, north face
                                else -> { facing = 1; pz = cz + hd - 0.15f - 0.08f - item.d / 2f }        // the front wall
                            }
                        } else {
                            facing = rnd.nextInt(2)
                            pz = iz0 + item.d / 2f + rnd.nextFloat() * maxOf(0f, (iz1 - iz0) - item.d)
                        }
                        val px = ix0 + item.w / 2f + rnd.nextFloat() * maxOf(0f, (ix1 - ix0) - item.w)
                        val x0 = px - item.w / 2f
                        val x1 = px + item.w / 2f
                        val z0 = pz - item.d / 2f
                        val z1 = pz + item.d / 2f
                        if (x0 < ix0 - 0.01f || x1 > ix1 + 0.01f || z0 < iz0 - 0.01f || z1 > iz1 + 0.01f) continue
                        var ok = true
                        for (b in bad) if (x0 < b[1] && x1 > b[0] && z0 < b[3] && z1 > b[2]) { ok = false; break }
                        if (ok) for (b in placed) if (x0 - 0.25f < b[1] && x1 + 0.25f > b[0] && z0 - 0.25f < b[3] && z1 + 0.25f > b[2]) { ok = false; break }
                        if (!ok) continue
                        placeFurniture(item, facing, px, pz, base, houseN)
                        placed.add(floatArrayOf(x0, x1, z0, z1))
                        n++
                    }
                }
            }
        }

        // ---- the big building: one model for the looks, invisible boxes for the walls, floors and roof, stairs, loot ----
        bld?.let { b ->
            val bx = b[0]
            val bz = b[1]
            val top = b[2] + 0.02f           // the surface of the ground floor (no step at the door)
            val bm = buildingModel()
            if (bm != null) {
                val o = scene.add(Shape.MODEL, bm, "Building")
                o.x = bx + BuildingData.CX; o.y = top + BuildingData.CY; o.z = bz + BuildingData.CZ
                o.sx = BuildingData.EXT; o.sy = BuildingData.EXT; o.sz = BuildingData.EXT
                o.color = floatArrayOf(1f, 1f, 1f)
                o.shadow = false
            }
            // the boxes stop the player and the bullets (the scripts look for objects named "Wall n"); they are drawn only when the model is missing
            val boxCol = floatArrayOf(0.72f, 0.68f, 0.6f)
            for (chunk in BuildingData.BOXES) for (bs in chunk.split(';')) {
                val q = bs.split(',')
                if (q.size < 6) continue
                wallN++
                val o = mk(scene, Shape.CUBE, "Wall " + wallN, bx + q[0].toFloat() / 100f, top + q[1].toFloat() / 100f, bz + q[2].toFloat() / 100f,
                    q[3].toFloat() / 100f, q[4].toFloat() / 100f, q[5].toFloat() / 100f, boxCol)
                o.collider = 1
                o.shadow = false
                if (bm != null) o.opacity = 0f
            }
            // the stair next to the middle hall: on every floor a flight up to a landing and a second flight to the next floor (10 steps each)
            for (f in 0..2) {
                val h0 = top + 3.9f * f
                addStair(bx - 3.284f, bx + 0.186f, bz - 7.995f, bz - 4.595f, 0.34f, 10, 0.185f, h0, 0)
                addStair(bx - 3.324f, bx + 3.256f, bz - 10.585f, bz - 7.655f, 1f, 0, 0f, h0 + 1.85f, 0, true)
                // the second flight has 11 steps and ends exactly at the edge of the next floor, so the last step is not higher than the others
                addStair(bx + 0.166f, bx + 3.256f, bz - 7.715f, bz - 4.605f, 0.2827f, 11, 0.18636f, h0 + 1.85f, 1)
            }
            // loot inside: medkits, ammo, weapons and grenades on every floor
            var li = 0
            while (li + 3 < BuildingData.LOOT.size) {
                houseLoot.add(floatArrayOf(bx + BuildingData.LOOT[li], top + BuildingData.LOOT[li + 1], bz + BuildingData.LOOT[li + 2], BuildingData.LOOT[li + 3]))
                li += 4
            }
        }

        // ---- watchtowers with a long stair up to the deck (huge map) ----
        val towerSpots = ArrayList<FloatArray>()
        if (huge) {
            val H = 10f          // deck height above the tower base
            val nSteps = 20
            val tread = 0.8f
            tries = 0
            while (towerSpots.size < nTowers && tries < 5000) {
                tries++
                val tx = (rnd.nextFloat() - 0.5f) * 0.7f * map
                val tz = (rnd.nextFloat() - 0.5f) * 0.7f * map
                var lo = 1e9f
                var hi = -1e9f
                var ok = true
                for (dx in intArrayOf(-5, 0, 5)) for (dz in intArrayOf(-5, 0, 5)) {
                    val h = ground(tx + dx, tz + dz)
                    if (h == null) ok = false else { lo = minOf(lo, h); hi = maxOf(hi, h) }
                }
                if (!ok || lo < seaY + relief * 0.12f || hi - lo > 2.5f) continue
                val z1 = tz + 3.7f + nSteps * tread
                val g1 = ground(tx, z1) ?: continue
                val topT = hi + 0.2f
                if (g1 < seaY + 0.5f || g1 < topT - 3.5f || g1 > topT + 3.5f) continue
                if (houses.any { Math.hypot((it[0] - tx).toDouble(), (it[1] - tz).toDouble()) < 0.5 * maxOf(it[5], it[6]) + 24.0 }) continue
                if (houses.any { Math.hypot((it[0] - tx).toDouble(), (it[1] - (tz + 12f)).toDouble()) < 0.5 * maxOf(it[5], it[6]) + 12.0 }) continue
                if (towerSpots.any { Math.hypot((it[0] - tx).toDouble(), (it[1] - tz).toDouble()) < towerGap }) continue
                towerSpots.add(floatArrayOf(tx, tz, topT, lo, g1))
            }
            var tn = 0
            for (t in towerSpots) {
                tn++
                val tx = t[0]
                val tz = t[1]
                val T = t[2]
                val lo = t[3]
                val g1 = t[4]
                val slabH = T - lo + 0.5f
                val baseSlab = mk(scene, Shape.CUBE, "Tower base " + tn, tx, lo - 0.3f + slabH / 2f, tz, 9f, slabH, 9f, floatArrayOf(0.55f, 0.55f, 0.57f))
                baseSlab.collider = 1
                baseSlab.pattern = 7
                val legH = H + 3.4f
                for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) {
                    wall(tx + sx * 3.2f, T + legH / 2f, tz + sz * 3.2f, 0.6f, legH, 0.6f, floatArrayOf(0.5f, 0.38f, 0.26f), 4)
                }
                wall(tx, T + H - 0.2f, tz, 7.4f, 0.4f, 7.4f, floatArrayOf(0.58f, 0.44f, 0.3f), 4)
                wall(tx, T + H + 0.5f, tz - 3.6f, 7.4f, 1f, 0.2f, floatArrayOf(0.5f, 0.38f, 0.26f), 4)
                wall(tx + 3.6f, T + H + 0.5f, tz, 0.2f, 1f, 7f, floatArrayOf(0.5f, 0.38f, 0.26f), 4)
                wall(tx - 3.6f, T + H + 0.5f, tz, 0.2f, 1f, 7f, floatArrayOf(0.5f, 0.38f, 0.26f), 4)
                wall(tx - 2.4f, T + H + 0.5f, tz + 3.6f, 2.6f, 1f, 0.2f, floatArrayOf(0.5f, 0.38f, 0.26f), 4)
                wall(tx + 2.4f, T + H + 0.5f, tz + 3.6f, 2.6f, 1f, 0.2f, floatArrayOf(0.5f, 0.38f, 0.26f), 4)
                wall(tx, T + H + 3.45f, tz, 8f, 0.3f, 8f, floatArrayOf(0.5f, 0.2f, 0.17f), 5)
                // the stair: 20 steps coming up from the south; the player script walks up them (see STAIRS)
                val z0 = tz + 3.7f
                val z1 = z0 + nSteps * tread
                val rise = (T + H - g1) / nSteps
                val bottom = minOf(g1, T) - 3f
                for (i in 0 until nSteps) {
                    val top = g1 + rise * (i + 1)
                    val zc = z1 - (i + 0.5f) * tread
                    val h = top - bottom
                    mk(scene, Shape.CUBE, "Step " + tn + "-" + (i + 1), tx, bottom + h / 2f, zc, 2.2f, h, tread, floatArrayOf(0.7f, 0.58f, 0.42f)).pattern = 4
                }
                addStair(tx - 1.1f, tx + 1.1f, z0, z1, tread, nSteps, rise, g1, 0)
            }
        }
        stairLua.append("}")

        // ---- cars you can drive (walk up to one and tap DRIVE) ----
        var carN = 0
        val carCols = arrayOf(
            floatArrayOf(0.75f, 0.12f, 0.10f), floatArrayOf(0.12f, 0.25f, 0.70f), floatArrayOf(0.90f, 0.90f, 0.88f),
            floatArrayOf(0.15f, 0.15f, 0.16f), floatArrayOf(0.85f, 0.70f, 0.10f), floatArrayOf(0.15f, 0.50f, 0.25f)
        )
        fun buildCar(x: Float, z: Float, yawDeg: Float) {
            val g = ground(x, z) ?: return
            if (g < seaY + 0.3f) return
            carN++
            val col = carCols[rnd.nextInt(carCols.size)]
            val y = g + 0.55f
            val body = mk(scene, Shape.CUBE, "Car " + carN, x, y, z, 1.9f, 0.5f, 4.2f, col, BR_CAR)
            body.collider = 1
            val dark = floatArrayOf(0.07f, 0.07f, 0.08f)
            val fabric = floatArrayOf(0.35f, 0.33f, 0.30f)
            val parts = ArrayList<SceneObject>()
            fun carPart(dx: Float, dy: Float, dz: Float, psx: Float, psy: Float, psz: Float, c: FloatArray): SceneObject {
                val p = mk(scene, Shape.CUBE, "Car " + carN + " part", x + dx, y + dy, z + dz, psx, psy, psz, c)
                p.shadow = false
                parts.add(p)
                return p
            }
            // glass cabin: you can see the seats and the people sitting in them
            carPart(0f, 0.8f, 0.1f, 1.8f, 1.1f, 2.3f, floatArrayOf(0.45f, 0.58f, 0.68f)).apply { opacity = 0.12f; name = "Car " + carN + " glass" }
            carPart(0f, 1.39f, 0.1f, 1.86f, 0.08f, 2.36f, floatArrayOf(col[0] * 0.8f, col[1] * 0.8f, col[2] * 0.8f))   // roof
            carPart(0f, 0.36f, -0.85f, 1.7f, 0.22f, 0.35f, dark)                                                      // dashboard
            for (sx in floatArrayOf(-0.45f, 0.45f)) {                                                                // the two front seats
                carPart(sx, 0.29f, -0.3f, 0.5f, 0.08f, 0.5f, fabric)
                carPart(sx, 0.61f, 0.0f, 0.5f, 0.56f, 0.1f, fabric)
            }
            carPart(0f, 0.29f, 0.7f, 1.5f, 0.08f, 0.5f, fabric)                                                       // the back seat
            carPart(0f, 0.61f, 1.0f, 1.5f, 0.56f, 0.1f, fabric)
            // round wheels and the steering wheel are moved by the car script (the front wheels turn), so they are not fixed to the body
            val yr = Math.toRadians(yawDeg.toDouble())
            val ycs = Math.cos(yr).toFloat()
            val ysn = Math.sin(yr).toFloat()
            val wheelNames = arrayOf("FL", "FR", "RL", "RR")
            var wi = 0
            for (wz in floatArrayOf(-1.35f, 1.35f)) for (wx in floatArrayOf(-0.98f, 0.98f)) {
                val wname = "Car " + carN + " wheel " + wheelNames[wi++]
                val w = if (wheel != null) scene.add(Shape.MODEL, wheel, wname) else scene.add(Shape.SPHERE, null, wname)
                w.x = x + wx * ycs + wz * ysn
                w.y = y - 0.15f
                w.z = z - wx * ysn + wz * ycs
                if (wheel != null) { w.sx = 0.8f; w.sy = 0.34f; w.sz = 0.8f; w.rz = 90f } else { w.sx = 0.34f; w.sy = 0.8f; w.sz = 0.8f }
                w.ry = yawDeg
                w.color = dark
                w.shadow = false
            }
            for (k in 0..1) {
                val bar = mk(scene, Shape.CUBE, "Car " + carN + " steer" + (k + 1), x + (-0.45f) * ycs + (-0.62f) * ysn, y + 0.62f, z - (-0.45f) * ysn + (-0.62f) * ycs,
                    if (k == 0) 0.38f else 0.04f, if (k == 0) 0.04f else 0.38f, 0.05f, dark)
                bar.ry = yawDeg
                bar.rx = -20f
                bar.shadow = false
            }
            for (lx in floatArrayOf(-0.65f, 0.65f)) carPart(lx, 0.05f, -2.12f, 0.4f, 0.2f, 0.08f, floatArrayOf(1f, 0.95f, 0.7f)).emit = 0.8f   // headlights (front is -z)
            for (p in parts) Rig.bind(p, body)
            body.ry = yawDeg
        }

        // ---- motorcycles (2 seats) ----
        var bikeN = 0
        fun buildBike(x: Float, z: Float, yawDeg: Float) {
            val g = ground(x, z) ?: return
            if (g < seaY + 0.3f) return
            bikeN++
            val col = carCols[rnd.nextInt(carCols.size)]
            val y = g + 0.62f
            val body = mk(scene, Shape.CUBE, "Bike " + bikeN, x, y, z, 0.36f, 0.45f, 1.2f, col, BR_BIKE)
            body.collider = 1
            val dark = floatArrayOf(0.07f, 0.07f, 0.08f)
            val steel = floatArrayOf(0.35f, 0.36f, 0.38f)
            val bparts = ArrayList<SceneObject>()
            fun bikePart(dx: Float, dy: Float, dz: Float, psx: Float, psy: Float, psz: Float, c: FloatArray): SceneObject {
                val p = mk(scene, Shape.CUBE, "Bike " + bikeN + " part", x + dx, y + dy, z + dz, psx, psy, psz, c)
                p.shadow = false
                bparts.add(p)
                return p
            }
            bikePart(0f, -0.15f, 0f, 0.3f, 0.28f, 0.45f, steel)                                   // engine
            bikePart(0f, 0.3f, 0.45f, 0.3f, 0.1f, 0.75f, dark)                                    // seat
            bikePart(0f, 0.3f, -0.2f, 0.34f, 0.22f, 0.5f, floatArrayOf(col[0] * 0.8f, col[1] * 0.8f, col[2] * 0.8f))   // tank
            bikePart(0f, 0.2f, -0.95f, 0.2f, 0.2f, 0.1f, floatArrayOf(1f, 0.95f, 0.7f)).emit = 0.8f                   // headlight
            val yr = Math.toRadians(yawDeg.toDouble())
            val ycs = Math.cos(yr).toFloat()
            val ysn = Math.sin(yr).toFloat()
            fun bikeFree(name: String, lz: Float, ly: Float, w0: Float, w1: Float, w2: Float, c: FloatArray, wheelObj: Boolean): SceneObject {
                val o = if (wheelObj && wheel != null) scene.add(Shape.MODEL, wheel, name) else if (wheelObj) scene.add(Shape.SPHERE, null, name) else scene.add(Shape.CUBE, null, name)
                o.x = x + lz * ysn
                o.y = y + ly
                o.z = z + lz * ycs
                o.sx = w0; o.sy = w1; o.sz = w2
                o.color = c
                o.shadow = false
                o.ry = yawDeg
                if (wheelObj && wheel != null) o.rz = 90f
                return o
            }
            val rear = bikeFree("Bike " + bikeN + " wheel R", 0.85f, -0.27f, 0.7f, 0.18f, 0.7f, dark, true)
            bparts.add(rear)                                                                       // the rear wheel stays on the body
            bikeFree("Bike " + bikeN + " wheel F", -0.85f, -0.27f, 0.7f, 0.18f, 0.7f, dark, true)   // the front wheel, fork and handlebar are turned by the script
            bikeFree("Bike " + bikeN + " fork", -0.85f, 0f, 0.07f, 0.75f, 0.07f, steel, false)
            bikeFree("Bike " + bikeN + " bar", -0.75f, 0.5f, 0.8f, 0.05f, 0.05f, dark, false)
            for (p in bparts) Rig.bind(p, body)
            body.ry = yawDeg
        }

        // ---- helicopters (4 seats) on levelled pads ----
        var heliN = 0
        fun buildHeli(x: Float, z: Float, yawDeg: Float, level: Float) {
            heliN++
            val col = carCols[rnd.nextInt(carCols.size)]
            val y = level + 0.12f + 0.85f
            val body = mk(scene, Shape.CUBE, "Heli " + heliN, x, y, z, 1.7f, 0.55f, 3.2f, col, BR_HELI)
            body.collider = 1
            val dark = floatArrayOf(0.07f, 0.07f, 0.08f)
            val fabric = floatArrayOf(0.35f, 0.33f, 0.30f)
            val hparts = ArrayList<SceneObject>()
            fun hPart(dx: Float, dy: Float, dz: Float, psx: Float, psy: Float, psz: Float, c: FloatArray): SceneObject {
                val p = mk(scene, Shape.CUBE, "Heli " + heliN + " part", x + dx, y + dy, z + dz, psx, psy, psz, c)
                p.shadow = false
                hparts.add(p)
                return p
            }
            hPart(0f, 1.05f, -0.3f, 1.6f, 1.6f, 2.0f, floatArrayOf(0.45f, 0.58f, 0.68f)).apply { opacity = 0.12f; name = "Heli " + heliN + " glass" }     // glass cabin (a high ceiling: the pilot's head fits)
            hPart(0f, 1.9f, -0.3f, 1.7f, 0.12f, 2.2f, floatArrayOf(col[0] * 0.8f, col[1] * 0.8f, col[2] * 0.8f))   // roof (high above the seats)
            hPart(0f, 0.15f, 3.1f, 0.3f, 0.3f, 3.0f, col)                                                     // tail boom
            hPart(0f, 0.65f, 4.4f, 0.08f, 0.9f, 0.6f, col)                                                    // tail fin
            hPart(0f, 2.15f, -0.3f, 0.14f, 0.5f, 0.14f, dark)                                                  // rotor mast
            hPart(-0.8f, -0.8f, 0f, 0.12f, 0.12f, 3.2f, dark)                                                 // skids
            hPart(0.8f, -0.8f, 0f, 0.12f, 0.12f, 3.2f, dark)
            hPart(0f, -0.55f, -0.8f, 1.5f, 0.08f, 0.08f, dark)                                                // struts
            hPart(0f, -0.55f, 0.8f, 1.5f, 0.08f, 0.08f, dark)
            hPart(-0.4f, 0.31f, -0.55f, 0.45f, 0.08f, 0.45f, fabric)                                          // seats
            hPart(0.4f, 0.31f, -0.55f, 0.45f, 0.08f, 0.45f, fabric)
            hPart(0f, 0.31f, 0.55f, 1.3f, 0.08f, 0.45f, fabric)
            for (p in hparts) Rig.bind(p, body)
            // the rotors are turned by the script
            val yr = Math.toRadians(yawDeg.toDouble())
            val ycs = Math.cos(yr).toFloat()
            val ysn = Math.sin(yr).toFloat()
            fun heliFree(name: String, lx: Float, ly: Float, lz: Float, w0: Float, w1: Float, w2: Float) {
                val o = scene.add(Shape.CUBE, null, name)
                o.x = x + lx * ycs + lz * ysn
                o.y = y + ly
                o.z = z - lx * ysn + lz * ycs
                o.sx = w0; o.sy = w1; o.sz = w2
                o.color = dark
                o.shadow = false
                o.ry = yawDeg
            }
            heliFree("Heli " + heliN + " rotor1", 0f, 2.45f, -0.3f, 7f, 0.04f, 0.28f)
            heliFree("Heli " + heliN + " rotor2", 0f, 2.45f, -0.3f, 0.28f, 0.04f, 7f)
            heliFree("Heli " + heliN + " tailrotor", 0.2f, 0.6f, 4.5f, 0.05f, 0.9f, 0.1f)
            body.ry = yawDeg
        }
        fun buildHelipad(x: Float, z: Float, level: Float) {
            val concrete = floatArrayOf(0.62f, 0.62f, 0.60f)
            val pad = mk(scene, Shape.CUBE, "Helipad", x, level + 0.06f, z, 12f, 0.12f, 12f, concrete)
            pad.shadow = false
            val white = floatArrayOf(0.95f, 0.95f, 0.92f)
            for (b in arrayOf(floatArrayOf(-1.4f, 0f, 0.6f, 4f), floatArrayOf(1.4f, 0f, 0.6f, 4f), floatArrayOf(0f, 0f, 2.2f, 0.6f))) {
                val m = mk(scene, Shape.CUBE, "Helipad mark", x + b[0], level + 0.125f, z + b[1], b[2], 0.02f, b[3], white)
                m.shadow = false
            }
        }

        // ---- boats (4 seats) floating on the sea near the shore ----
        var boatN = 0
        fun buildBoat(x: Float, z: Float, yawDeg: Float) {
            boatN++
            val cols = arrayOf(floatArrayOf(0.92f, 0.92f, 0.90f), floatArrayOf(0.15f, 0.35f, 0.75f), floatArrayOf(0.85f, 0.25f, 0.15f))
            val col = cols[rnd.nextInt(cols.size)]
            val dark = floatArrayOf(0.07f, 0.07f, 0.08f)
            val fabric = floatArrayOf(0.35f, 0.33f, 0.30f)
            val wood = floatArrayOf(0.62f, 0.46f, 0.3f)
            val y = seaY + 0.25f
            val body = mk(scene, Shape.CUBE, "Boat " + boatN, x, y, z, 2.4f, 0.5f, 6f, col, BR_BOAT)
            body.collider = 0
            body.shadow = false
            val bparts = ArrayList<SceneObject>()
            fun bPart(shape: Shape, dx: Float, dy: Float, dz: Float, psx: Float, psy: Float, psz: Float, c: FloatArray): SceneObject {
                val p = if (shape == Shape.CUBE) mk(scene, Shape.CUBE, "Boat " + boatN + " part", x + dx, y + dy, z + dz, psx, psy, psz, c)
                else { val o = scene.add(shape, null, "Boat " + boatN + " part"); o.x = x + dx; o.y = y + dy; o.z = z + dz; o.sx = psx; o.sy = psy; o.sz = psz; o.color = c; o }
                p.shadow = false
                bparts.add(p)
                return p
            }
            val side = floatArrayOf(col[0] * 0.85f, col[1] * 0.85f, col[2] * 0.85f)
            bPart(Shape.CUBE, -1.1f, 0.5f, 0f, 0.2f, 0.7f, 6f, side)                       // the two sides
            bPart(Shape.CUBE, 1.1f, 0.5f, 0f, 0.2f, 0.7f, 6f, side)
            bPart(Shape.CUBE, 0f, 0.5f, 2.9f, 2.4f, 0.7f, 0.2f, side)                      // the back
            val bow = bPart(Shape.PYRAMID, 0f, 0.35f, -3.9f, 2.4f, 1.8f, 0.9f, col)       // the pointed front (front is -z)
            bow.rx = -90f
            bPart(Shape.CUBE, 0f, 0.28f, 0f, 2.0f, 0.06f, 5.6f, wood)                      // the deck
            bPart(Shape.CUBE, 0f, 0.5f, -1.5f, 1.3f, 0.45f, 0.35f, dark)                   // the dashboard
            bPart(Shape.CUBE, 0f, 1.0f, -1.7f, 2.0f, 0.7f, 0.06f, floatArrayOf(0.45f, 0.58f, 0.68f)).opacity = 0.12f   // the windscreen
            for (sx in floatArrayOf(-0.5f, 0.5f)) {                                        // the two front seats
                bPart(Shape.CUBE, sx, 0.42f, -0.9f, 0.5f, 0.1f, 0.5f, fabric)
                bPart(Shape.CUBE, sx, 0.72f, -0.62f, 0.5f, 0.5f, 0.1f, fabric)
            }
            bPart(Shape.CUBE, 0f, 0.42f, 1.0f, 1.6f, 0.1f, 0.5f, fabric)                   // the back bench
            bPart(Shape.CUBE, 0f, 0.72f, 1.28f, 1.6f, 0.5f, 0.1f, fabric)
            bPart(Shape.CUBE, 0f, 0.35f, 3.15f, 0.35f, 0.9f, 0.4f, dark)                   // the outboard motor
            for (p in bparts) Rig.bind(p, body)
            body.ry = yawDeg
        }

        // ---- a runway, a small plane and a tank ----
        val strips = ArrayList<FloatArray>()      // x, z, half width, half depth of flat places kept free of trees
        fun buildRunway(x: Float, z: Float, level: Float) {
            val asphalt = floatArrayOf(0.20f, 0.20f, 0.21f)
            val white = floatArrayOf(0.95f, 0.95f, 0.92f)
            val rw = mk(scene, Shape.CUBE, "Runway", x, level + 0.06f, z, 14f, 0.12f, 116f, asphalt)
            rw.shadow = false
            for (i in -4..4) {
                val m = mk(scene, Shape.CUBE, "Runway mark", x, level + 0.125f, z + i * 11f, 0.5f, 0.02f, 5f, white)
                m.shadow = false
            }
            for (sx in floatArrayOf(-6.4f, 6.4f)) {
                val m = mk(scene, Shape.CUBE, "Runway mark", x + sx, level + 0.125f, z, 0.3f, 0.02f, 112f, white)
                m.shadow = false
            }
            for (ez in floatArrayOf(-52f, 52f)) for (k in 0..6) {
                val m = mk(scene, Shape.CUBE, "Runway mark", x - 4.5f + k * 1.5f, level + 0.125f, z + ez, 0.6f, 0.02f, 4f, white)
                m.shadow = false
            }
        }

        var planeN = 0
        fun buildPlane(x: Float, z: Float, yawDeg: Float, level: Float) {
            planeN++
            val cols = arrayOf(floatArrayOf(0.92f, 0.92f, 0.90f), floatArrayOf(0.85f, 0.25f, 0.15f), floatArrayOf(0.15f, 0.35f, 0.75f), floatArrayOf(0.90f, 0.75f, 0.15f))
            val col = cols[rnd.nextInt(cols.size)]
            val dark = floatArrayOf(0.07f, 0.07f, 0.08f)
            val fabric = floatArrayOf(0.35f, 0.33f, 0.30f)
            val trim = floatArrayOf(col[0] * 0.75f, col[1] * 0.75f, col[2] * 0.75f)
            val y = level + 0.12f + 1.1f
            val body = mk(scene, Shape.CUBE, "Plane " + planeN, x, y, z, 0.9f, 0.9f, 7f, col, BR_PLANE)
            body.collider = 0
            val pparts = ArrayList<SceneObject>()
            fun pPart(shape: Shape, dx: Float, dy: Float, dz: Float, psx: Float, psy: Float, psz: Float, c: FloatArray): SceneObject {
                val p = if (shape == Shape.CUBE) mk(scene, Shape.CUBE, "Plane " + planeN + " part", x + dx, y + dy, z + dz, psx, psy, psz, c)
                else { val o = scene.add(shape, null, "Plane " + planeN + " part"); o.x = x + dx; o.y = y + dy; o.z = z + dz; o.sx = psx; o.sy = psy; o.sz = psz; o.color = c; o }
                p.shadow = false
                pparts.add(p)
                return p
            }
            pPart(Shape.CUBE, 0f, -0.05f, -0.2f, 9f, 0.14f, 1.7f, col)                          // the wing
            pPart(Shape.CUBE, -4.2f, -0.05f, -0.2f, 0.6f, 0.15f, 1.72f, trim)                   // wing tips
            pPart(Shape.CUBE, 4.2f, -0.05f, -0.2f, 0.6f, 0.15f, 1.72f, trim)
            pPart(Shape.CUBE, 0f, 0.1f, 4.15f, 0.55f, 0.6f, 1.9f, col)                          // the tail
            pPart(Shape.CUBE, 0f, 0.95f, 4.3f, 0.1f, 1.3f, 1.1f, trim)                          // the fin
            pPart(Shape.CUBE, 0f, 0.3f, 4.5f, 3.4f, 0.1f, 0.9f, col)                            // the tail plane
            pPart(Shape.CUBE, 0f, 0f, -3.75f, 0.75f, 0.75f, 0.55f, dark)                        // the engine cowl
            pPart(Shape.CUBE, 0f, 0.72f, 0.05f, 0.82f, 0.7f, 2.9f, floatArrayOf(0.45f, 0.58f, 0.68f)).apply { opacity = 0.12f; name = "Plane " + planeN + " glass" }   // the glass cockpit
            pPart(Shape.CUBE, 0f, 0.38f, -0.2f, 0.5f, 0.08f, 0.5f, fabric)                      // the two seats
            pPart(Shape.CUBE, 0f, 0.38f, 1.2f, 0.5f, 0.08f, 0.5f, fabric)
            pPart(Shape.CUBE, 0f, 0.62f, -1.45f, 0.8f, 0.2f, 0.12f, dark)                       // the dashboard
            for (wx in floatArrayOf(-1.1f, 1.1f)) {
                pPart(Shape.CUBE, wx * 0.8f, -0.45f, -0.6f, 0.08f, 0.7f, 0.08f, dark)           // legs
                pPart(Shape.SPHERE, wx, -0.8f, -0.6f, 0.28f, 0.6f, 0.6f, dark)                  // main wheels
            }
            pPart(Shape.SPHERE, 0f, -0.55f, 4.1f, 0.2f, 0.4f, 0.4f, dark)                       // tail wheel
            for (p in pparts) Rig.bind(p, body)
            // the propeller is turned by the script
            val yr = Math.toRadians(yawDeg.toDouble())
            val ycs = Math.cos(yr).toFloat()
            val ysn = Math.sin(yr).toFloat()
            for (k in 1..2) {
                val o = scene.add(Shape.CUBE, null, "Plane " + planeN + " prop" + k)
                o.x = x + (-4.05f) * ysn
                o.y = y
                o.z = z + (-4.05f) * ycs
                o.sx = 2.3f; o.sy = 0.14f; o.sz = 0.05f
                o.color = dark
                o.shadow = false
                o.ry = yawDeg
                o.rz = if (k == 2) 90f else 0f
            }
            body.ry = yawDeg
        }

        var tankN = 0
        fun buildTank(x: Float, z: Float, yawDeg: Float) {
            val g = ground(x, z) ?: return
            if (g < seaY + 0.5f) return
            tankN++
            val cols = arrayOf(floatArrayOf(0.30f, 0.36f, 0.22f), floatArrayOf(0.60f, 0.52f, 0.35f), floatArrayOf(0.38f, 0.40f, 0.40f))
            val col = cols[rnd.nextInt(cols.size)]
            val dark = floatArrayOf(0.10f, 0.10f, 0.11f)
            val steel = floatArrayOf(0.20f, 0.21f, 0.22f)
            val dcol = floatArrayOf(col[0] * 0.8f, col[1] * 0.8f, col[2] * 0.8f)
            val y = g + 0.75f
            val body = mk(scene, Shape.CUBE, "Tank " + tankN, x, y, z, 2.5f, 0.8f, 5.6f, col, BR_TANK)
            body.collider = 0
            val tparts = ArrayList<SceneObject>()
            fun tPart(dx: Float, dy: Float, dz: Float, psx: Float, psy: Float, psz: Float, c: FloatArray): SceneObject {
                val p = mk(scene, Shape.CUBE, "Tank " + tankN + " part", x + dx, y + dy, z + dz, psx, psy, psz, c)
                p.shadow = false
                tparts.add(p)
                return p
            }
            for (sx in floatArrayOf(-1.65f, 1.65f)) {
                tPart(sx, -0.2f, 0f, 0.8f, 0.9f, 6.0f, dark)                                    // the tracks
                tPart(sx, 0.32f, 0f, 0.95f, 0.08f, 6.3f, dcol)                                  // the mudguards
            }
            tPart(0f, -0.53f, 0f, 2.4f, 0.3f, 5.4f, dcol)                                       // the belly: the hull goes down to the tracks, so the crew's legs cannot be seen under it
            tPart(0f, 0.33f, -2.75f, 2.5f, 0.1f, 1.2f, col).rx = -20f                           // the sloped front
            tPart(0f, 0.5f, 2.0f, 2.3f, 0.25f, 1.6f, dcol)                                      // the engine deck at the back
            // the two front hatches: closed plates on the hull roof over the driver and the front passenger
            for (hx in floatArrayOf(-0.75f, 0.75f)) tPart(hx, 0.44f, -1.7f, 0.9f, 0.06f, 0.9f, dark)
            for (lx in floatArrayOf(-0.9f, 0.9f)) tPart(lx, 0.2f, -2.83f, 0.25f, 0.18f, 0.06f, floatArrayOf(1f, 0.95f, 0.7f)).emit = 0.8f
            for (p in tparts) Rig.bind(p, body)
            // the turret and the cannon are turned by the script; the small parts on the turret follow it
            val yr = Math.toRadians(yawDeg.toDouble())
            val ycs = Math.cos(yr).toFloat()
            val ysn = Math.sin(yr).toFloat()
            val ty0 = y + 0.75f
            val tz0 = z + 0.2f
            val turret = mk(scene, Shape.CUBE, "Tank " + tankN + " turret", x, ty0, tz0, 2.0f, 0.7f, 2.4f, col)
            turret.shadow = false
            val tkids = ArrayList<SceneObject>()
            fun tKid(dx: Float, dy: Float, dz: Float, psx: Float, psy: Float, psz: Float, c: FloatArray) {
                val p = mk(scene, Shape.CUBE, "Tank " + tankN + " tpart", x + dx, ty0 + dy, tz0 + dz, psx, psy, psz, c)
                p.shadow = false
                tkids.add(p)
            }
            tKid(0f, 0.05f, -1.25f, 1.0f, 0.6f, 0.4f, steel)                                    // the gun mantlet
            tKid(0.5f, 0.4f, 0.3f, 0.6f, 0.12f, 0.6f, dark)                                     // the commander's hatch
            tKid(-0.75f, 1.0f, 0.9f, 0.04f, 1.5f, 0.04f, dark)                                  // the aerial
            for (k in tkids) Rig.bind(k, turret)
            turret.x = x + 0.2f * ysn
            turret.z = z + 0.2f * ycs
            turret.ry = yawDeg
            val barrel = mk(scene, Shape.CUBE, "Tank " + tankN + " barrel", x + (-2.7f) * ysn, ty0 + 0.05f, z + (-2.7f) * ycs, 0.2f, 0.2f, 3.6f, steel)
            barrel.shadow = false
            barrel.ry = yawDeg
            body.ry = yawDeg
        }

        // ---- roads between the houses ----
        class RoadSeg(val x0: Float, val z0: Float, val x1: Float, val z1: Float)
        val roadSegs = ArrayList<RoadSeg>()
        var roadCount = 0
        val roadPieces = ArrayList<FloatArray>()      // x, z and heading (degrees) of every road piece: cars are parked on them
        fun nearRoad(x: Float, z: Float, margin: Float): Boolean {
            for (sg in roadSegs) {
                val dx = sg.x1 - sg.x0
                val dz = sg.z1 - sg.z0
                val l2 = dx * dx + dz * dz
                var t = if (l2 < 0.001f) 0f else ((x - sg.x0) * dx + (z - sg.z0) * dz) / l2
                t = t.coerceIn(0f, 1f)
                val ex = sg.x0 + dx * t - x
                val ez = sg.z0 + dz * t - z
                if (ex * ex + ez * ez < margin * margin) return true
            }
            return false
        }
        if (large) {
            val roadW = if (huge) 7f else 6f
            val asphalt = floatArrayOf(0.17f, 0.17f, 0.18f)
            // one road end in front of every house door, then join them: always the closest house that is not on the network yet
            val nodes = ArrayList<FloatArray>()
            for (h in houses) nodes.add(floatArrayOf(h[0], h[1] + h[6] * 0.5f + 9f))
            val joined = BooleanArray(nodes.size)
            if (nodes.isNotEmpty()) joined[0] = true
            val edges = ArrayList<FloatArray>()
            var guard = 0
            while (joined.any { !it } && guard++ < 100) {
                var bi = -1
                var bj = -1
                var bd = 1e9
                for (i in nodes.indices) if (!joined[i]) for (j in nodes.indices) if (joined[j]) {
                    val d = Math.hypot((nodes[i][0] - nodes[j][0]).toDouble(), (nodes[i][1] - nodes[j][1]).toDouble())
                    if (d < bd) { bd = d; bi = i; bj = j }
                }
                if (bi < 0) break
                joined[bi] = true
                edges.add(floatArrayOf(nodes[bj][0], nodes[bj][1], nodes[bi][0], nodes[bi][1]))
            }
            var totalLen = 0.0
            for (e in edges) totalLen += Math.hypot((e[2] - e[0]).toDouble(), (e[3] - e[1]).toDouble())
            val pieceLen = maxOf(12f, (totalLen / 200.0).toFloat())      // at most about 200 road pieces
            for (e in edges) {
                roadSegs.add(RoadSeg(e[0], e[1], e[2], e[3]))
                val dx = e[2] - e[0]
                val dz = e[3] - e[1]
                val len = Math.hypot(dx.toDouble(), dz.toDouble()).toFloat()
                val n = Math.ceil((len / pieceLen).toDouble()).toInt().coerceAtLeast(1)
                val yaw = Math.toDegrees(Math.atan2(dx.toDouble(), dz.toDouble())).toFloat()
                val seg = len / n
                for (i in 0 until n) {
                    val ax = e[0] + dx * i / n
                    val az = e[1] + dz * i / n
                    val bx = e[0] + dx * (i + 1) / n
                    val bz = e[1] + dz * (i + 1) / n
                    val mx = (ax + bx) / 2f
                    val mz = (az + bz) / 2f
                    val ga = ground(ax, az) ?: continue
                    val gb = ground(bx, bz) ?: continue
                    val gm = ground(mx, mz) ?: continue
                    if (minOf(ga, gb, gm) < seaY + 0.5f) continue                      // no road through the lakes
                    if (houses.any { Math.abs(it[0] - mx) < it[5] / 2f + 5f && Math.abs(it[1] - mz) < it[6] / 2f + 5f }) continue   // none through a house
                    val y = maxOf((ga + gb) / 2f, gm) + 0.14f
                    val slope = Math.atan2((gb - ga).toDouble(), seg.toDouble())
                    val cosS = Math.cos(slope).toFloat()
                    // the road piece is a straight box on ground that is not straight: it must reach down to the lowest ground under it, else
                    // there is a gap under it (you can see through, under the road, at lakes and hollows)
                    val perpX = dz / len * (roadW / 2f)
                    val perpZ = -dx / len * (roadW / 2f)
                    var lowest = Float.MAX_VALUE
                    for (q in 0..8) {
                        val tx = ax + (bx - ax) * q / 8f
                        val tz = az + (bz - az) * q / 8f
                        for (sd in -1..1) {
                            val gh = ground(tx + perpX * sd, tz + perpZ * sd) ?: continue
                            if (gh < lowest) lowest = gh
                        }
                    }
                    val topY = y + 0.125f * cosS
                    val thick = maxOf(0.25f, topY - (lowest - 0.4f))
                    val rd = mk(scene, Shape.CUBE, "Road " + (++roadCount), mx, topY - thick / 2f * cosS, mz, roadW, thick, seg + 0.8f, asphalt)
                    rd.ry = yaw
                    rd.rx = -Math.toDegrees(slope).toFloat()
                    rd.shadow = false
                    roadPieces.add(floatArrayOf(mx, mz, yaw))
                }
            }
            // cars parked beside the road
            val nCars = if (mega) 7 else if (giant) 5 else if (huge) 4 else 3
            val carSpots = ArrayList<FloatArray>()
            var carTries = 0
            while (carSpots.size < nCars && carTries++ < 300 && roadPieces.isNotEmpty()) {
                val rp = roadPieces[rnd.nextInt(roadPieces.size)]
                val rr = Math.toRadians(rp[2].toDouble())
                val side = if (rnd.nextBoolean()) 1f else -1f
                val cx2 = rp[0] + Math.cos(rr).toFloat() * 1.9f * side
                val cz2 = rp[1] - Math.sin(rr).toFloat() * 1.9f * side
                if (carSpots.any { Math.hypot((it[0] - cx2).toDouble(), (it[1] - cz2).toDouble()) < 25.0 }) continue
                carSpots.add(floatArrayOf(cx2, cz2))
                buildCar(cx2, cz2, rp[2] + (if (rnd.nextBoolean()) 0f else 180f))
            }
            // motorcycles beside the road
            val nBikes = if (mega) 5 else if (giant) 4 else 3
            var bikeTries = 0
            var bikesDone = 0
            while (bikesDone < nBikes && bikeTries++ < 300 && roadPieces.isNotEmpty()) {
                val rp = roadPieces[rnd.nextInt(roadPieces.size)]
                val rr = Math.toRadians(rp[2].toDouble())
                val side = if (rnd.nextBoolean()) 1f else -1f
                val bx2 = rp[0] + Math.cos(rr).toFloat() * 2.6f * side
                val bz2 = rp[1] - Math.sin(rr).toFloat() * 2.6f * side
                if (carSpots.any { Math.hypot((it[0] - bx2).toDouble(), (it[1] - bz2).toDouble()) < 14.0 }) continue
                carSpots.add(floatArrayOf(bx2, bz2))
                buildBike(bx2, bz2, rp[2] + (if (rnd.nextBoolean()) 0f else 180f))
                bikesDone++
            }
            // helicopters on levelled pads, away from the roads and the houses
            val nHelis = if (mega) 3 else if (giant) 2 else 1
            val heliSpots = ArrayList<FloatArray>()
            var heliTries = 0
            while (heliSpots.size < nHelis && heliTries++ < 600) {
                val hx = (rnd.nextFloat() - 0.5f) * 0.75f * map
                val hz = (rnd.nextFloat() - 0.5f) * 0.75f * map
                val g0 = ground(hx, hz) ?: continue
                if (g0 < seaY + 1.5f) continue
                var lo2 = g0
                var hi2 = g0
                var ok2 = true
                for (q in 0 until 8) {
                    val qa = q * Math.PI / 4.0
                    val gq = ground(hx + Math.cos(qa).toFloat() * 9f, hz + Math.sin(qa).toFloat() * 9f)
                    if (gq == null || gq < seaY + 1.0f) { ok2 = false; break }
                    lo2 = minOf(lo2, gq); hi2 = maxOf(hi2, gq)
                }
                if (!ok2 || hi2 - lo2 > 3.0f) continue
                if (nearRoad(hx, hz, 16f)) continue
                if (houses.any { Math.abs(it[0] - hx) < it[5] / 2f + 20f && Math.abs(it[1] - hz) < it[6] / 2f + 20f }) continue
                if (heliSpots.any { Math.hypot((it[0] - hx).toDouble(), (it[1] - hz).toDouble()) < 120.0 }) continue
                val lvl = (lo2 + hi2) / 2f
                flattenPad(hx, hz, 7f, 7f, lvl)
                val lg = ground(hx, hz) ?: lvl
                heliSpots.add(floatArrayOf(hx, hz))
                buildHelipad(hx, hz, lg)
                buildHeli(hx, hz, rnd.nextFloat() * 360f, lg)
            }
            // boats on the water a little way off the beach, lying along the shore
            val nBoats = if (mega) 4 else if (giant) 3 else if (huge) 2 else 1
            val boatSpots = ArrayList<FloatArray>()
            var boatTries = 0
            fun isLand(x: Float, z: Float): Boolean = (ground(x, z) ?: -1000f) >= seaY + 0.5f
            fun isDeep(x: Float, z: Float): Boolean = (ground(x, z) ?: -1000f) <= seaY - 0.8f
            while (boatSpots.size < nBoats && boatTries++ < 500) {
                val ang = rnd.nextFloat() * 2.0 * Math.PI
                val ca = Math.cos(ang).toFloat()
                val sa = Math.sin(ang).toFloat()
                // walk out from the middle of the map until the land ends: that is the shore
                var rr = 0.1f * map
                var wasLand = false
                var shoreR = -1f
                while (rr < 0.75f * map) {
                    val gx = ca * rr
                    val gz = sa * rr
                    if (isLand(gx, gz)) wasLand = true
                    else if (wasLand && isDeep(gx, gz)) { shoreR = rr; break }
                    rr += 5f
                }
                if (shoreR < 0f) continue
                var spot: FloatArray? = null
                var dd = 7f
                while (dd < 45f && spot == null) {
                    val bx = ca * (shoreR + dd)
                    val bz = sa * (shoreR + dd)
                    var deepAll = isDeep(bx, bz)
                    for (q in 0 until 8) {
                        if (!deepAll) break
                        val qa = q * Math.PI / 4.0
                        if (!isDeep(bx + Math.cos(qa).toFloat() * 5f, bz + Math.sin(qa).toFloat() * 5f)) deepAll = false
                    }
                    if (deepAll) spot = floatArrayOf(bx, bz)
                    dd += 4f
                }
                val sp = spot ?: continue
                if (boatSpots.any { Math.hypot((it[0] - sp[0]).toDouble(), (it[1] - sp[1]).toDouble()) < 150.0 }) continue
                boatSpots.add(sp)
                buildBoat(sp[0], sp[1], (ang * 180.0 / Math.PI).toFloat() + 90f)
            }
            // a runway with a small plane on every large map: the flattest free place that can be found is used
            // (the strip is levelled anyway), so there is always a plane, even on hilly islands
            val nPlanes = if (mega) 3 else if (giant) 2 else 1
            val planeSpots = ArrayList<FloatArray>()
            for (planeNo in 0 until nPlanes) {
                var bestScore = 1e9f
                var bx = 0f
                var bz = 0f
                var bl = 0f
                var tries = 0
                while (tries++ < 900) {
                    val px = (rnd.nextFloat() - 0.5f) * 0.7f * map
                    val pz = (rnd.nextFloat() - 0.5f) * 0.7f * map
                    var lo3 = 1e9f
                    var hi3 = -1e9f
                    var sum3 = 0f
                    var cnt3 = 0
                    var ok3 = true
                    for (ix in intArrayOf(-12, 0, 12)) for (iz in intArrayOf(-66, -44, -22, 0, 22, 44, 66)) {
                        val gq = ground(px + ix, pz + iz)
                        if (gq == null || gq < seaY + 1.2f) { ok3 = false } else { lo3 = minOf(lo3, gq); hi3 = maxOf(hi3, gq); sum3 += gq; cnt3++ }
                    }
                    if (!ok3 || cnt3 == 0) continue
                    val score = hi3 - lo3
                    if (score >= bestScore) continue
                    var roadNear = false
                    for (iz in intArrayOf(-66, -33, 0, 33, 66)) if (nearRoad(px, pz + iz, 16f)) roadNear = true
                    if (roadNear) continue
                    if (houses.any { Math.abs(it[0] - px) < it[5] / 2f + 24f && Math.abs(it[1] - pz) < it[6] / 2f + 72f }) continue
                    if (heliSpots.any { Math.abs(it[0] - px) < 30.0 && Math.abs(it[1] - pz) < 80.0 }) continue
                    if (planeSpots.any { Math.hypot((it[0] - px).toDouble(), (it[1] - pz).toDouble()) < 150.0 }) continue
                    bestScore = score
                    bx = px
                    bz = pz
                    bl = sum3 / cnt3
                    if (score <= 3f) break
                }
                if (bestScore > 22f) continue
                flattenPad(bx, bz, 8f, 60f, bl)
                val lg = ground(bx, bz) ?: bl
                planeSpots.add(floatArrayOf(bx, bz))
                strips.add(floatArrayOf(bx, bz, 14f, 66f))
                buildRunway(bx, bz, lg)
                val north = rnd.nextBoolean()
                buildPlane(bx, if (north) bz - 50f else bz + 50f, if (north) 180f else 0f, lg)
            }
            // tanks standing on open, level ground
            val nTanks = if (mega) 3 else if (giant) 2 else 1
            val tankSpots = ArrayList<FloatArray>()
            var tankTries = 0
            while (tankSpots.size < nTanks && tankTries++ < 800) {
                val kx = (rnd.nextFloat() - 0.5f) * 0.7f * map
                val kz = (rnd.nextFloat() - 0.5f) * 0.7f * map
                val g0 = ground(kx, kz) ?: continue
                if (g0 < seaY + 1.5f) continue
                var flat = true
                for (q in 0 until 8) {
                    val qa = q * Math.PI / 4.0
                    val gq = ground(kx + Math.cos(qa).toFloat() * 5f, kz + Math.sin(qa).toFloat() * 5f)
                    if (gq == null || gq < seaY + 1.0f || Math.abs(gq - g0) > 1.5f) { flat = false; break }
                }
                if (!flat) continue
                if (nearRoad(kx, kz, 10f)) continue
                if (houses.any { Math.hypot((it[0] - kx).toDouble(), (it[1] - kz).toDouble()) < 0.5 * maxOf(it[5], it[6]) + 14.0 }) continue
                if (heliSpots.any { Math.hypot((it[0] - kx).toDouble(), (it[1] - kz).toDouble()) < 25.0 }) continue
                if (planeSpots.any { Math.abs(it[0] - kx) < 30.0 && Math.abs(it[1] - kz) < 80.0 }) continue
                if (carSpots.any { Math.hypot((it[0] - kx).toDouble(), (it[1] - kz).toDouble()) < 12.0 }) continue
                if (tankSpots.any { Math.hypot((it[0] - kx).toDouble(), (it[1] - kz).toDouble()) < 80.0 }) continue
                tankSpots.add(floatArrayOf(kx, kz))
                strips.add(floatArrayOf(kx, kz, 6f, 6f))
                buildTank(kx, kz, rnd.nextFloat() * 360f)
            }
        }

        // ---- trees (away from houses and water) ----
        var trees = 0
        val treeLua = StringBuilder()   // the tree trunks for the player script: x, z, ground y, trunk radius, trunk height
        tries = 0
        while (trees < nTrees && tries < 1500) {
            tries++
            val tx = (rnd.nextFloat() - 0.5f) * 0.91f * map
            val tz = (rnd.nextFloat() - 0.5f) * 0.91f * map
            val th = ground(tx, tz) ?: continue
            if (th < seaY + 0.4f || th > land.sy * 0.8f) continue
            if (houses.any { Math.hypot((it[0] - tx).toDouble(), (it[1] - tz).toDouble()) < 0.5 * maxOf(it[5], it[6]) + 8.0 }) continue
            if (towerSpots.any { Math.hypot((it[0] - tx).toDouble(), (it[1] - (tz + 10f)).toDouble()) < 16.0 }) continue
            if (nearRoad(tx, tz, 7f)) continue
            if (strips.any { Math.abs(it[0] - tx) < it[2] && Math.abs(it[1] - tz) < it[3] }) continue
            val ttype = rnd.nextInt(2)
            val tr = scene.addTree(ttype)
            val k = 0.8f + rnd.nextFloat() * 0.6f
            tr.x = tx; tr.z = tz; tr.y = th - 0.05f
            tr.sx = 5.5f * k; tr.sy = 11f * k; tr.sz = 5.5f * k      // big trees: the trunk is cover
            tr.ry = rnd.nextFloat() * 360f
            trees++
            val trR = (if (ttype == 1) 0.06f else 0.09f) * tr.sx + 0.06f
            val trH = (if (ttype == 1) 0.9f else 0.6f) * tr.sy
            treeLua.append(String.format(java.util.Locale.US, "{%.1f,%.1f,%.2f,%.2f,%.2f},", tx, tz, tr.y, trR, trH))
        }

        // ---- rocks (solid cover, like a tree trunk) and bushes (you can walk in and hide) ----
        var rocks = 0
        var bushes = 0
        tries = 0
        while ((rocks < nTrees / 3 || bushes < nTrees / 3) && tries < 1500) {
            tries++
            val rx = (rnd.nextFloat() - 0.5f) * 0.88f * map
            val rz = (rnd.nextFloat() - 0.5f) * 0.88f * map
            val h = ground(rx, rz) ?: continue
            if (h < seaY + 0.4f || h > land.sy * 0.8f) continue
            if (houses.any { Math.hypot((it[0] - rx).toDouble(), (it[1] - rz).toDouble()) < 0.5 * maxOf(it[5], it[6]) + 6.0 }) continue
            if (towerSpots.any { Math.hypot((it[0] - rx).toDouble(), (it[1] - (rz + 10f)).toDouble()) < 16.0 }) continue
            if (nearRoad(rx, rz, 7f)) continue
            if (strips.any { Math.abs(it[0] - rx) < it[2] && Math.abs(it[1] - rz) < it[3] }) continue
            if (rocks < nTrees / 3) {
                rocks++
                val r = 0.8f + rnd.nextFloat() * 1.1f        // half the width
                val tall = 1.1f + rnd.nextFloat() * 1.4f     // what stands out of the ground
                // a boulder: a few tilted blocks pushed into each other, each a slightly different stone colour
                for (n in 0 until 4) {
                    val part = if (n == 0) 1f else 0.5f + rnd.nextFloat() * 0.25f
                    val a = rnd.nextFloat() * 6.28f
                    val off = if (n == 0) 0f else r * 0.65f
                    val o = scene.add(Shape.CUBE, null, "Rock " + rocks + "-" + n)
                    o.x = rx + Math.cos(a.toDouble()).toFloat() * off
                    o.z = rz + Math.sin(a.toDouble()).toFloat() * off
                    o.y = h + tall * 0.2f * part
                    o.sx = r * 1.35f * part; o.sy = tall * 0.95f * part; o.sz = r * 1.15f * part
                    o.rx = rnd.nextFloat() * 40f - 20f; o.ry = rnd.nextFloat() * 360f; o.rz = rnd.nextFloat() * 40f - 20f
                    val g = 0.34f + rnd.nextFloat() * 0.14f
                    o.color = floatArrayOf(g * 1.05f, g, g * 0.9f)
                    o.pattern = 8      // the stone texture
                }
                // the same list as the trunks: it stops you, soldiers, vehicles and bullets
                treeLua.append(String.format(java.util.Locale.US, "{%.1f,%.1f,%.2f,%.2f,%.2f},", rx, rz, h, r * 0.85f, tall))
            } else {
                bushes++
                val w = 1.4f + rnd.nextFloat() * 1.2f
                // a bush is the leafy top of a small tree, with the stem in the ground
                for (n in 0 until 2) {
                    val o = scene.addTree(0)
                    o.name = "Bush " + bushes + "-" + n
                    o.x = rx + (if (n == 0) 0f else w * 0.45f)
                    o.z = rz + (if (n == 0) 0f else w * 0.2f)
                    val tall = if (n == 0) 2.2f else 1.6f
                    o.y = h - tall * 0.42f
                    o.sx = w * (if (n == 0) 1.3f else 1f); o.sy = tall; o.sz = o.sx
                    o.ry = rnd.nextFloat() * 360f
                    o.color = floatArrayOf(0.27f, 0.42f + rnd.nextFloat() * 0.1f, 0.17f)
                    o.shadow = false
                }
            }
        }

        // ---- loot: one medkit and one ammo box in every house, plus some outside ----
        var medN = 0
        var ammoN = 0
        fun medkit(x: Float, y: Float, z: Float) {
            medN++
            val o = mk(scene, Shape.CUBE, "Medkit " + medN, x, y, z, 0.5f, 0.5f, 0.5f, floatArrayOf(0.9f, 0.15f, 0.15f), BR_MEDKIT)
            o.collider = 2; o.emit = 0.35f; o.shadow = false
        }
        // four kinds of ammo (colour coded): 5.56 yellow, 9mm orange, 12 gauge red, 7.62 blue
        val ammoField = arrayOf("addR556", "addR9", "addG12", "addR762", "addRkt")
        val ammoAmt = intArrayOf(30, 24, 6, 8, 2)
        val ammoCol = arrayOf(floatArrayOf(0.95f, 0.8f, 0.15f), floatArrayOf(0.95f, 0.5f, 0.1f), floatArrayOf(0.85f, 0.2f, 0.2f), floatArrayOf(0.25f, 0.45f, 0.95f), floatArrayOf(0.35f, 0.5f, 0.3f))
        val ammoPick = intArrayOf(0, 0, 0, 1, 1, 2, 3, 4)
        fun ammo(x: Float, y: Float, z: Float) {
            ammoN++
            val t = ammoPick[rnd.nextInt(ammoPick.size)]
            val o = mk(scene, Shape.CUBE, "Ammo " + ammoN, x, y, z, 0.5f, 0.35f, 0.6f, ammoCol[t],
                BR_AMMO.replace("%F%", ammoField[t]).replace("%N%", ammoAmt[t].toString()))
            o.collider = 2; o.emit = 0.35f; o.shadow = false
        }
        // weapons lie around as long flat shapes in the colour of the gun
        val weaponKeys = arrayOf("rifle", "rifle", "rifle", "rifle", "akm", "akm", "smg", "smg", "smg", "uzi", "shotgun", "shotgun", "s686", "pistol", "pistol", "sks", "sniper", "lmg", "rocket", "scar", "scar", "groza", "groza", "vector", "vector", "awm")
        val weaponLen = mapOf("scar" to 1.0f, "groza" to 0.85f, "vector" to 0.6f, "awm" to 1.35f, "rifle" to 1.0f, "smg" to 0.7f, "pistol" to 0.4f, "shotgun" to 0.95f, "sniper" to 1.3f, "rocket" to 1.2f, "akm" to 1.0f, "sks" to 1.15f, "uzi" to 0.6f, "lmg" to 1.15f, "s686" to 0.9f)
        val weaponCol = mapOf(
            "scar" to floatArrayOf(0.55f, 0.48f, 0.32f), "groza" to floatArrayOf(0.3f, 0.22f, 0.15f),
            "vector" to floatArrayOf(0.22f, 0.22f, 0.26f), "awm" to floatArrayOf(0.25f, 0.36f, 0.2f),
            "rifle" to floatArrayOf(0.25f, 0.3f, 0.25f), "smg" to floatArrayOf(0.3f, 0.3f, 0.38f), "pistol" to floatArrayOf(0.35f, 0.35f, 0.35f),
            "shotgun" to floatArrayOf(0.45f, 0.28f, 0.15f), "sniper" to floatArrayOf(0.2f, 0.34f, 0.15f), "rocket" to floatArrayOf(0.3f, 0.4f, 0.22f),
            "akm" to floatArrayOf(0.4f, 0.28f, 0.16f), "sks" to floatArrayOf(0.38f, 0.27f, 0.15f), "uzi" to floatArrayOf(0.28f, 0.28f, 0.34f),
            "lmg" to floatArrayOf(0.2f, 0.22f, 0.2f), "s686" to floatArrayOf(0.42f, 0.3f, 0.18f)
        )
        var weapN = 0
        fun weaponBox(x: Float, y: Float, z: Float, key: String) {
            weapN++
            val o = mk(scene, Shape.CUBE, "Weapon " + weapN, x, y, z, 0.14f, 0.16f, weaponLen[key] ?: 0.8f, weaponCol[key] ?: floatArrayOf(0.3f, 0.3f, 0.3f),
                BR_WEAPON.replace("%W%", key))
            o.collider = 2; o.emit = 0.45f; o.shadow = false
            o.ry = rnd.nextFloat() * 360f
        }
        fun randomWeapon(x: Float, y: Float, z: Float) = weaponBox(x, y, z, weaponKeys[rnd.nextInt(weaponKeys.size)])
        // gun attachments lie around too: red dot, 2x scope, 4x scope, suppressor, extended magazine, vertical grip
        val attCol = arrayOf(floatArrayOf(0.9f, 0.2f, 0.2f), floatArrayOf(0.2f, 0.8f, 0.8f), floatArrayOf(0.2f, 0.5f, 0.95f),
            floatArrayOf(0.3f, 0.3f, 0.36f), floatArrayOf(0.95f, 0.6f, 0.1f), floatArrayOf(0.55f, 0.38f, 0.2f))
        val attPick = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5)
        var attN = 0
        fun attBox(x: Float, y: Float, z: Float, kind: Int = -1) {
            attN++
            val t = if (kind >= 0) kind else attPick[rnd.nextInt(attPick.size)]
            val o = mk(scene, Shape.CUBE, "Attachment " + attN, x, y, z, 0.3f, 0.3f, 0.3f, attCol[t],
                BR_AMMO.replace("%F%", "addAtt" + (t + 1)).replace("%N%", "1"))
            o.collider = 2; o.emit = 0.5f; o.shadow = false
        }
        var grenN = 0
        fun grenadePack(x: Float, y: Float, z: Float) {
            grenN++
            // half of the packs are frag grenades, a quarter smoke grenades and a quarter fire grenades
            val t = rnd.nextInt(4)
            val o = when (t) {
                2 -> mk(scene, Shape.SPHERE, "Smoke " + grenN, x, y, z, 0.32f, 0.32f, 0.32f, floatArrayOf(0.75f, 0.75f, 0.78f),
                    BR_AMMO.replace("%F%", "addSmoke").replace("%N%", "2"))
                3 -> mk(scene, Shape.SPHERE, "Fire " + grenN, x, y, z, 0.32f, 0.32f, 0.32f, floatArrayOf(0.95f, 0.4f, 0.1f),
                    BR_AMMO.replace("%F%", "addFire").replace("%N%", "2"))
                else -> mk(scene, Shape.SPHERE, "Grenades " + grenN, x, y, z, 0.32f, 0.32f, 0.32f, floatArrayOf(0.22f, 0.4f, 0.16f), BR_GRENADE)
            }
            o.collider = 2; o.emit = 0.4f; o.shadow = false
        }
        // flash grenades, painkillers and armor (helmet, vest, boots): level 1 is common, level 3 is rare
        var gearN = 0
        val lvlCol = arrayOf(floatArrayOf(0.45f, 0.5f, 0.4f), floatArrayOf(0.25f, 0.4f, 0.9f), floatArrayOf(0.7f, 0.3f, 0.9f))
        fun gearBox(x: Float, y: Float, z: Float) {
            gearN++
            val r = rnd.nextInt(100)
            val lvl = if (rnd.nextInt(100) < 55) 1 else if (rnd.nextInt(100) < 78) 2 else 3
            val o = when {
                gearN % 4 == 0 -> {
                    val kind = (gearN / 4) % 3
                    mk(scene, Shape.CUBE, listOf("Bandage ", "First aid ", "Energy drink ")[kind] + gearN, x, y, z, 0.25f, 0.25f, 0.25f,
                        listOf(floatArrayOf(0.95f, 0.95f, 0.9f), floatArrayOf(0.9f, 0.25f, 0.2f), floatArrayOf(0.3f, 0.8f, 0.9f))[kind],
                        BR_AMMO.replace("%F%", listOf("addBand", "addAid", "addDrink")[kind]).replace("%N%", if (kind == 0) "5" else "1"))
                }
                gearN % 4 == 2 -> {
                    val kind = (gearN / 4) % 8
                    val field = listOf("addAtt7", "addAtt8", "addAdr", "addBino", "addPan", "addPack1", "addPack2", "addPack3")[kind]
                    val title = listOf("6x scope ", "8x scope ", "Adrenaline ", "Binoculars ", "Frying pan ", "Backpack L1 ", "Backpack L2 ", "Backpack L3 ")[kind]
                    val size = if (kind >= 5) 0.5f else 0.28f
                    mk(scene, if (kind == 4) Shape.SPHERE else Shape.CUBE, title + gearN, x, y, z, size, if (kind == 4) 0.1f else size, size,
                        if (kind == 4) floatArrayOf(0.18f, 0.18f, 0.2f) else if (kind >= 5) floatArrayOf(0.35f, 0.42f, 0.25f) else floatArrayOf(0.3f, 0.7f, 0.5f),
                        BR_AMMO.replace("%F%", field).replace("%N%", "1"))
                }
                r < 22 -> mk(scene, Shape.SPHERE, "Flash grenade " + gearN, x, y, z, 0.3f, 0.3f, 0.3f, floatArrayOf(0.98f, 0.96f, 0.7f),
                    BR_AMMO.replace("%F%", "addFlash").replace("%N%", "1"))
                r < 45 -> mk(scene, Shape.CUBE, "Painkiller " + gearN, x, y, z, 0.22f, 0.3f, 0.22f, floatArrayOf(0.25f, 0.6f, 0.95f),
                    BR_AMMO.replace("%F%", "addPain").replace("%N%", "1"))
                r < 65 -> mk(scene, Shape.SPHERE, "Helmet L" + lvl + " " + gearN, x, y, z, 0.4f, 0.32f, 0.4f, lvlCol[lvl - 1],
                    BR_AMMO.replace("%F%", "addHelmet" + lvl).replace("%N%", "1"))
                r < 85 -> mk(scene, Shape.CUBE, "Vest L" + lvl + " " + gearN, x, y, z, 0.5f, 0.55f, 0.22f, lvlCol[lvl - 1],
                    BR_AMMO.replace("%F%", "addVest" + lvl).replace("%N%", "1"))
                else -> mk(scene, Shape.CUBE, "Boots L" + lvl + " " + gearN, x, y, z, 0.4f, 0.22f, 0.5f, lvlCol[lvl - 1],
                    BR_AMMO.replace("%F%", "addBoots" + lvl).replace("%N%", "1"))
            }
            o.collider = 2; o.emit = 0.45f; o.shadow = false
        }
        for (l in houseLoot) {
            when (l[3].toInt()) {
                0 -> medkit(l[0], l[1], l[2])
                1 -> ammo(l[0], l[1], l[2])
                2 -> randomWeapon(l[0], l[1], l[2])
                else -> grenadePack(l[0], l[1], l[2])
            }
            if (rnd.nextInt(4) == 0) attBox(l[0] + 0.8f, l[1], l[2])
            if (rnd.nextInt(3) == 0) gearBox(l[0] - 0.8f, l[1], l[2])
        }
        for (t in towerSpots) {
            medkit(t[0] - 1.6f, t[2] + 10f + 0.5f, t[1] - 1.6f)
            ammo(t[0] + 1.6f, t[2] + 10f + 0.5f, t[1] - 1.6f)
            weaponBox(t[0], t[2] + 10f + 0.5f, t[1] + 1.6f, "sniper")
            attBox(t[0] + 1.6f, t[2] + 10f + 0.5f, t[1] + 1.6f, 2)
            gearBox(t[0] - 1.6f, t[2] + 10f + 0.5f, t[1] + 1.6f)
        }
        var extra = 0
        tries = 0
        while (extra < nExtraLoot && tries < 600) {
            tries++
            val x = (rnd.nextFloat() - 0.5f) * 0.8f * map
            val z = (rnd.nextFloat() - 0.5f) * 0.8f * map
            val h = ground(x, z) ?: continue
            if (h < seaY + 0.5f) continue
            when (extra % 6) {
                0 -> medkit(x, h + 0.5f, z)
                1 -> ammo(x, h + 0.5f, z)
                2 -> randomWeapon(x, h + 0.5f, z)
                3 -> grenadePack(x, h + 0.5f, z)
                4 -> attBox(x, h + 0.5f, z)
                else -> gearBox(x, h + 0.5f, z)
            }
            extra++
        }

        // ---- player ----
        var px = zcx + 18f
        var pz = zcz
        var pg = 0f
        tries = 0
        while (tries < 400) {
            tries++
            val a = rnd.nextFloat() * 6.2832f
            val d = (20f + rnd.nextFloat() * 10f) * sp
            val x = zcx + Math.cos(a.toDouble()).toFloat() * d
            val z = zcz + Math.sin(a.toDouble()).toFloat() * d
            val h = ground(x, z) ?: continue
            if (h < seaY + 0.8f) continue
            if (houses.any { Math.hypot((it[0] - x).toDouble(), (it[1] - z).toDouble()) < 0.5 * maxOf(it[5], it[6]) + 5.0 }) continue
            px = x; pz = z; pg = h
            break
        }
        human(
            scene, "Player", px, pg + 1.2f, pz, playerScriptBase.replace("HOUSES = {}", "HOUSES = {" + houses.joinToString(", ") { h ->
                "{ x = " + h[0] + ", z = " + h[1] + ", y = " + h[2] + ", w = " + h[5] + ", d = " + h[6] + ", n = " + h[4].toInt() + ", h = " + (h[7] + 0.3f) + " }"
            } + "}").replace("STAIRS = {}", "STAIRS = " + stairLua).replace("TREES = {}", "TREES = {" + treeLua + "}"),
            floatArrayOf(0.78f, 0.66f, 0.28f), floatArrayOf(0.33f, 0.36f, 0.26f), floatArrayOf(0.14f, 0.1f, 0.08f), true
        )
        // the rifle and arm you see in first person: free objects the script keeps in front of the camera
        val vmDark = floatArrayOf(0.14f, 0.14f, 0.16f)
        for ((nm, size, col) in listOf(
            Triple("Player vgun", floatArrayOf(0.07f, 0.09f, 0.55f), vmDark),
            Triple("Player vbar", floatArrayOf(0.035f, 0.035f, 0.3f), vmDark),
            Triple("Player vhand", floatArrayOf(0.09f, 0.09f, 0.3f), floatArrayOf(0.93f, 0.74f, 0.6f)),
            Triple("Player vsleeve", floatArrayOf(0.13f, 0.13f, 0.5f), floatArrayOf(0.78f, 0.66f, 0.28f))
        )) {
            val vm = mk(scene, Shape.CUBE, nm, px, pg + 1.2f, pz, size[0], size[1], size[2], col)
            vm.shadow = false
            vm.opacity = 0.02f
        }

        if (large) buildCar(px + 7f, pz, 0f)     // a car close to where you start

        // ---- enemy soldiers ----
        var bots = 0
        tries = 0
        while (bots < nBots && tries < 2000) {
            tries++
            val x = (rnd.nextFloat() - 0.5f) * 0.8f * map
            val z = (rnd.nextFloat() - 0.5f) * 0.8f * map
            val h = ground(x, z) ?: continue
            if (h < seaY + 0.6f) continue
            if (Math.hypot((x - px).toDouble(), (z - pz).toDouble()) < 16.0 * sp) continue
            if (houses.any { Math.hypot((it[0] - x).toDouble(), (it[1] - z).toDouble()) < 0.5 * maxOf(it[5], it[6]) + 5.0 }) continue
            bots++
            val outfit = bots % 4
            val shirt = when (outfit) {
                0 -> floatArrayOf(0.10f, 0.10f, 0.11f)      // all black
                1 -> floatArrayOf(0.42f, 0.44f, 0.28f)      // olive
                2 -> floatArrayOf(0.72f, 0.62f, 0.28f)      // mustard
                else -> floatArrayOf(0.36f, 0.38f, 0.40f)   // grey
            }
            val pantsCol = when (outfit) {
                0 -> floatArrayOf(0.12f, 0.12f, 0.13f)
                1 -> floatArrayOf(0.36f, 0.38f, 0.27f)
                2 -> floatArrayOf(0.33f, 0.35f, 0.26f)
                else -> floatArrayOf(0.22f, 0.24f, 0.26f)
            }
            val helmetCol = when (outfit) {
                0 -> floatArrayOf(0.50f, 0.53f, 0.55f)      // grey helmet
                1 -> floatArrayOf(0.28f, 0.32f, 0.22f)      // olive helmet
                2 -> floatArrayOf(0.62f, 0.12f, 0.12f)      // red helmet
                else -> floatArrayOf(0.14f, 0.14f, 0.15f)   // black helmet
            }
            human(scene, "Bot " + bots, x, h + 1.2f, z, BR_BOT, shirt, pantsCol, helmetCol, false, outfit)
        }

        // ---- storm controller (hidden under the ground at the storm centre) ----
        val zone = mk(scene, Shape.SPHERE, "Zone", zcx, -3f, zcz, 0.3f, 0.3f, 0.3f, floatArrayOf(0.3f, 0.5f, 1f), zoneScript)
        zone.shadow = false
        zone.opacity = 0.55f      // the opacity of the blue storm wall: select "Zone" in the editor to change it
        // the marker for the aiming mark: a game shows the crosshair only when it has this object (Add > Controls > Crosshair)
        mk(scene, Shape.CUBE, "Crosshair", 0f, -2f, 0f, 0.3f, 0.3f, 0.3f, floatArrayOf(0.5f, 0.5f, 0.5f)).let { it.shadow = false; it.collider = 0 }
        // the rules of the game: select "Game Rules" in the editor and open its script to change soldiers, mode, revive, damage, the blue zone ...
        mk(scene, Shape.CUBE, "Game Rules", 0f, -4f, 0f, 0.3f, 0.3f, 0.3f, floatArrayOf(0.9f, 0.8f, 0.2f), rulesScript).let { it.shadow = false; it.collider = 0; it.opacity = 0f }

        scene.addJoystick()
        scene.addButton()?.let { it.name = "Jump"; it.x = 95f; it.y = 66f; it.sx = 0.9f }
        scene.addButton()?.let { it.name = "Fire"; it.x = 85f; it.y = 66f; it.sx = 1.3f }
        scene.addButton()?.let { it.name = "Reload"; it.x = 77f; it.y = 89f; it.sx = 0.9f }
        scene.addButton()?.let { it.name = "View"; it.x = 62f; it.y = 52f; it.sx = 0.8f }
        scene.addButton()?.let { it.name = "Drive"; it.x = 90f; it.y = 30f; it.sx = 0.9f }
        scene.addButton()?.let { it.name = "Seat"; it.x = 75f; it.y = 34f; it.sx = 0.8f }
        scene.addButton()?.let { it.name = "Door"; it.x = 58f; it.y = 30f; it.sx = 0.9f }
        scene.addButton()?.let { it.name = "Climb"; it.x = 90f; it.y = 14f; it.sx = 0.9f }
        scene.addButton()?.let { it.name = "Descend"; it.x = 75f; it.y = 16f; it.sx = 0.9f }
        scene.addButton()?.let { it.name = "Weapon"; it.x = 46f; it.y = 66f; it.sx = 0.9f }
        scene.addButton()?.let { it.name = "Settings"; it.x = 95f; it.y = 8f; it.sx = 0.6f }      // opens the settings screen
        scene.addButton()?.let { it.name = "Aim"; it.x = 95f; it.y = 50f; it.sx = 0.9f }
        scene.addButton()?.let { it.name = "Grenade"; it.x = 69f; it.y = 91f; it.sx = 0.7f }
        scene.addButton()?.let { it.name = "GunMode"; it.opacity = 0.1f; it.x = 50f; it.y = 73f; it.sx = 0.6f }
        scene.addButton()?.let { it.name = "Bino"; it.x = 62f; it.y = 70f; it.sx = 0.6f }
        scene.addButton()?.let { it.name = "^G"; it.x = 69f; it.y = 80f; it.sx = 0.45f }
        scene.addButton()?.let { it.name = "^H"; it.x = 31f; it.y = 80f; it.sx = 0.45f }
        scene.addButton()?.let { it.name = "Heal"; it.x = 31f; it.y = 91f; it.sx = 0.7f }
        scene.addButton()?.let { it.name = "Bag"; it.x = 7f; it.y = 88f; it.sx = 0.8f }
        scene.addButton()?.let { it.name = "Run"; it.x = 18f; it.y = 34f; it.sx = 0.9f }
        scene.addButton()?.let { it.name = "Gun1"; it.opacity = 0.1f; it.x = 42f; it.y = 83f; it.sx = 0.6f }
        scene.addButton()?.let { it.name = "Gun2"; it.opacity = 0.1f; it.x = 58f; it.y = 83f; it.sx = 0.6f }
        scene.addButton()?.let { it.name = "Crouch"; it.x = 85f; it.y = 89f; it.sx = 0.8f }
        scene.addButton()?.let { it.name = "Prone"; it.x = 93f; it.y = 89f; it.sx = 0.8f }
        Rig.apply(scene)
        scene.selected = null
    }
}
