package com.example.minieditor

import android.content.Context

/**
 * The player's own settings, like the settings screen of PUBG: sound, look sensitivity, graphics, button size and opacity,
 * and where each button sits. They are kept on the phone and used by Audio, SceneRenderer, the look code and the button placing.
 */
object GameSettings {
    @Volatile var master = 1f
    @Volatile var effects = 1f
    @Volatile var music = 1f
    /** 1 = as before; looking around with nothing zoomed, and looking around with a scope or zoom */
    @Volatile var lookSens = 1f
    @Volatile var scopeSens = 1f
    @Volatile var shadows = true
    /** 0 low, 1 medium, 2 high (the scene's own distance), 3 ultra */
    @Volatile var viewLevel = 2
    @Volatile var btnScale = 1f
    @Volatile var btnOpacity = 1f
    /** the screen is in "move the buttons" mode: every button shows (also the ones the game hides) */
    @Volatile var layoutMode = false
    /** internet play: the address of the relay server, the room code, and the ONLINE tab's mode (0 = same Wi-Fi, 1 = internet) */
    @Volatile var serverUrl = ""
    @Volatile var roomCode = ""
    @Volatile var onlineMode = 0
    /** the game mode from the menu at the start: 0 = ROYALE (the soldiers also shoot at each other), 1 = HUNT (they only hunt you), 2 = TEAMS (blue against red), 3 = FREE FIGHT (like ROYALE, no blue zone) */
    @Volatile var gameMode = 0
    /** how many computer soldiers play (from the menu at the start); botMax = how many the scene has */
    @Volatile var botCount = 999
    /** how often you and the soldiers come back after dying (from the menu at the start or the object "Game Rules"): 0 = never, 99 = always */
    @Volatile var revive = 0
    /** the first to this many kills wins (from the menu at the start or the object "Game Rules"): 0 = no goal */
    @Volatile var killGoal = 0
    @Volatile var botMax = 0
    /** the settings screen is open: the game stands still */
    @Volatile var paused = false

    /** control name -> x (% of the screen width), y (% of the height), size factor */
    val layout = HashMap<String, FloatArray>()

    /** Second copies of buttons that the player added (Settings > controls). The copy of "Fire" is the button "Fire+". */
    val EXTRA = listOf("Fire", "Jump", "Aim", "Crouch")
    val extras = HashSet<String>()

    /** Like PUBG: near loot, the things you have room for are picked up by themselves, one at a time. */
    var autoPickup = false

    private val VIEW = floatArrayOf(0.5f, 0.75f, 1f, 1.5f)
    val viewScale: Float get() = VIEW[viewLevel.coerceIn(0, 3)]

    private const val PREFS = "game_settings"

    private fun key(n: String) = n.replace("|", " ").replace(";", " ")
    fun pos(name: String): FloatArray? = layout[key(name)]
    fun setPos(name: String, v: FloatArray) { layout[key(name)] = v }
    fun resetLayout() { layout.clear() }

    fun load(ctx: Context) {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        master = sp.getFloat("master", 1f)
        effects = sp.getFloat("effects", 1f)
        music = sp.getFloat("music", 1f)
        lookSens = sp.getFloat("lookSens", 1f)
        scopeSens = sp.getFloat("scopeSens", 1f)
        shadows = sp.getBoolean("shadows", true)
        viewLevel = sp.getInt("viewLevel", 2).coerceIn(0, 3)
        btnScale = sp.getFloat("btnScale", 1f)
        btnOpacity = sp.getFloat("btnOpacity", 1f)
        serverUrl = sp.getString("serverUrl", "") ?: ""
        roomCode = sp.getString("roomCode", "") ?: ""
        onlineMode = sp.getInt("onlineMode", 0).coerceIn(0, 1)
        gameMode = sp.getInt("gameMode", 0).coerceIn(0, 3)
        botCount = sp.getInt("botCount", 999)
        revive = sp.getInt("reviveN", 0).coerceIn(0, 99)
        killGoal = sp.getInt("killGoalN", 0).coerceIn(0, 9999)
        autoPickup = sp.getBoolean("autoPickup", false)
        extras.clear()
        extras.addAll((sp.getString("extras", "") ?: "").split(",").filter { it in EXTRA })
        layout.clear()
        val text = sp.getString("layout", "") ?: ""
        for (part in text.split(";")) {
            val f = part.split("|")
            if (f.size != 4) continue
            val x = f[1].toFloatOrNull() ?: continue
            val y = f[2].toFloatOrNull() ?: continue
            val s = f[3].toFloatOrNull() ?: continue
            layout[f[0]] = floatArrayOf(x, y, s)
        }
    }

    fun save(ctx: Context) {
        val sb = StringBuilder()
        for ((k, v) in layout) {
            if (sb.isNotEmpty()) sb.append(';')
            sb.append(k).append('|').append(v[0]).append('|').append(v[1]).append('|').append(v[2])
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("master", master).putFloat("effects", effects).putFloat("music", music)
            .putFloat("lookSens", lookSens).putFloat("scopeSens", scopeSens)
            .putBoolean("shadows", shadows).putInt("viewLevel", viewLevel)
            .putFloat("btnScale", btnScale).putFloat("btnOpacity", btnOpacity)
            .putString("layout", sb.toString())
            .putString("extras", extras.joinToString(","))
            .putBoolean("autoPickup", autoPickup)
            .putString("serverUrl", serverUrl).putString("roomCode", roomCode).putInt("onlineMode", onlineMode).putInt("gameMode", gameMode).putInt("botCount", botCount).putInt("reviveN", revive).putInt("killGoalN", killGoal)
            .apply()
    }
}
