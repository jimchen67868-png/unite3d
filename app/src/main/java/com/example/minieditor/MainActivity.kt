package com.example.minieditor

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.random.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class MainActivity : Activity(), SensorEventListener {
    private enum class Panel { NONE, HIER, INSPECT, SCRIPT, MATERIAL }
    private class Snap(val o: SceneObject, val v: FloatArray)

    private val scene = Scene()
    private lateinit var editor: EditorView
    private lateinit var root: FrameLayout
    private lateinit var info: TextView
    private lateinit var consoleView: TextView
    private val modeButtons = HashMap<Mode, Button>()
    private lateinit var yButton: Button
    private lateinit var lockButton: Button
    private lateinit var selectButton: Button
    private lateinit var multiButton: Button
    private lateinit var bottomPanel: LinearLayout
    private var gameMode = false
    private lateinit var moreRows: LinearLayout
    private lateinit var crosshair: CrosshairView
    private lateinit var hud: HudView
    private var bottomBar: View? = null
    private var crossEnabled: Boolean? = null      // does this project have a "Crosshair" object? (looked up when the game starts)
    private lateinit var bagView: BagView
    private lateinit var settingsView: SettingsView
    private var bagTap = ""
    private lateinit var scope: ScopeView
    private var toolbarShowTab: (Int) -> Unit = {}   // opens a toolbar tab by number (1 = Play)
    private lateinit var transformRow: LinearLayout
    private lateinit var playButton: Button
    private lateinit var joystick: JoystickView
    private lateinit var coordLabel: TextView
    private var showCoords = true
    @Volatile private var labelPending = false
    private lateinit var colliderBtn: Button
    private lateinit var treeTypeBtn: Button
    private lateinit var grassPanel: LinearLayout
    private lateinit var grassLabel: TextView
    private lateinit var grassSlider: SeekBar
    private var waterLoop = false
    private lateinit var attachBtn: Button
    private lateinit var terrainPanel: LinearLayout
    private lateinit var mapSizeField: EditText
    private lateinit var gridSizeField: EditText
    private var inspTabRow: LinearLayout? = null
    private lateinit var sculptBtn: Button
    private lateinit var brushLabels: Array<TextView>
    private lateinit var brushSliders: Array<SeekBar>
    private lateinit var importButton: Button
    private lateinit var buildButton: Button
    private var pointEdit: PointEdit? = null
    private lateinit var pointsView: PointsView
    private lateinit var pointBar: LinearLayout
    private lateinit var pointInfo: TextView
    private lateinit var pointAxisBtn: Button
    private lateinit var zoomBar: LinearLayout
    // speed readout while playing
    private var perfText = ""
    private var perfFrames = 0
    private var perfScriptNs = 0L
    private var perfT0 = 0L
    private var perfLast = 0L
    private var perfGpuT = 0
    private var perfWorst = 0L
    private lateinit var photoBtn: Button
    private lateinit var skyPhotoBtn: Button
    private lateinit var skyModeBtn: Button
    private lateinit var topScroll: MaxHeightScrollView
    private lateinit var shadowPanel: LinearLayout
    private lateinit var skyPanel: LinearLayout
    private lateinit var skyLabels: Array<TextView>
    private lateinit var skySliders: Array<SeekBar>
    private lateinit var skyPreview: View
    private lateinit var shLabels: Array<TextView>
    private lateinit var shSliders: Array<SeekBar>
    private lateinit var windPanel: LinearLayout
    private lateinit var wavePanel: LinearLayout
    private lateinit var waveLabels: Array<TextView>
    private lateinit var waveSliders: Array<SeekBar>
    private lateinit var windLabels: Array<TextView>
    private lateinit var windSliders: Array<SeekBar>
    private lateinit var materialView: LinearLayout
    private lateinit var matLabels: Array<TextView>
    private lateinit var matSliders: Array<SeekBar>
    private lateinit var presetBtn: Button
    private lateinit var patternBtn: Button
    private lateinit var shadowBtn: Button
    private lateinit var lightPanel: LinearLayout
    private lateinit var sliderA: SeekBar
    private lateinit var sliderB: SeekBar
    private lateinit var sliderC: SeekBar
    private lateinit var labelC: TextView
    private lateinit var labelA: TextView
    private lateinit var labelB: TextView
    private lateinit var skyRow: LinearLayout
    private lateinit var objSwatches: LinearLayout
    private lateinit var settingsHint: TextView
    private val buttonViews = ArrayList<JumpButtonView>()
    private var btnJump = false
    private var btnJumpPressed = false
    private var btnHeld: Map<String, Boolean> = emptyMap()
    private var btnPressed: Map<String, Boolean> = emptyMap()
    private lateinit var viewButton: Button
    private lateinit var logButton: Button
    private var logMode = 0      // 0 = the log and the info line, 1 = only the info line, 2 = neither
    private lateinit var cameraButton: Button
    private var fpTarget: SceneObject? = null
    private var camTargetName = "Player"
    private var savedPitch = 30f
    private var savedDist = 9f
    private lateinit var fileButton: Button

    private lateinit var topPanel: LinearLayout
    private lateinit var hierarchyView: LinearLayout
    private lateinit var hierList: LinearLayout
    private lateinit var inspectorView: LinearLayout
    private lateinit var scriptView: LinearLayout
    private lateinit var scriptField: EditText
    private lateinit var scriptFind: EditText
    private var suggestRow: LinearLayout? = null
    private var suggestScroll: android.widget.HorizontalScrollView? = null
    private lateinit var nameField: EditText
    private val fields = ArrayList<EditText>()
    private val rowLabels = ArrayList<TextView>()
    private var settingScript = false

    private var panel = Panel.NONE
    private var lastCount = -1
    private var lastSel: SceneObject? = null
    private val modelCache = HashMap<String, ModelData>()
    private val reqImport = 42
    private val reqExport = 43
    private val reqOpen = 44
    private val reqObj = 45
    private val reqPhoto = 46
    private val reqSound = 47
    private var photoForSelected = false
    private var photoForSky = false

    // play mode
    private var playing = false
    private var engine: ScriptEngine? = null
    private var snaps: List<Snap> = emptyList()
    private var lastFrame = 0L
    private val logLines = ArrayList<String>()
    private var ax = 0f
    private var fax = 0f
    private var fay = 0f
    private var faz = 0f
    private var bax = 0f
    private var bay = 0f
    private var baz = 0f
    private var sensorInit = false
    private var tiltOn = true
    private var ay = 0f
    private var az = 0f

    private val tintColors = intArrayOf(
        0xFF000000.toInt(), 0xFF0D1330.toInt(), 0xFF2A0F33.toInt(), 0xFF2B1A0A.toInt(), 0xFF0F2B14.toInt()
    )

    private val skyColors = intArrayOf(
        0xFF0D0F1F.toInt(), 0xFF59406B.toInt(), 0xFF87CEEB.toInt(),
        0xFF9AA5B3.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt()
    )

    private val swatchColors = intArrayOf(
        0xFFE65A4D.toInt(), 0xFF4DB373.toInt(), 0xFF4D8CE6.toInt(),
        0xFFF2BF40.toInt(), 0xFFB373D9.toInt(), 0xFFBFBFBF.toInt(),
        0xFFFFFFFF.toInt(), 0xFFFFE6B3.toInt()
    )

    private val scriptTemplate = """-- Runs once when Play starts
function start()
  speed = 90
end

-- Runs every frame. dt = seconds since last frame
function update(dt)
  self.ry = self.ry + speed * dt
  self.y = 0.5 + math.sin(time * 2) * 0.3
  if input.touching then
    self.r = input.x
  end
end
"""

    private val tiltTemplate = """-- Hold the phone flat and tilt it to roll this object
function update(dt)
  self.x = self.x + input.moveX * 4 * dt
  self.z = self.z + input.moveZ * 4 * dt
end
"""

    private val spawnTemplate = """-- Drops a sphere every second and removes it after 3 seconds
function start()
  timer = 0
  balls = {}
end

function update(dt)
  timer = timer + dt
  if timer > 1 then
    timer = 0
    local b = spawn("sphere", math.random(-3, 3), 4, 0)
    b.sx = 0.5; b.sy = 0.5; b.sz = 0.5
    b.age = 0
    b.vy = 0
    table.insert(balls, b)
  end
  for i = #balls, 1, -1 do
    local b = balls[i]
    b.age = b.age + dt
    b.vy = b.vy - 9.8 * dt
    b.y = math.max(0.25, b.y + b.vy * dt)
    if b.age > 3 then
      destroy(b)
      table.remove(balls, i)
    end
  end
end
"""

    /** A new object goes beside the selected one; with nothing (or something huge) selected, to the middle of the view. */
    private fun <T> placed(make: () -> T): T {
        val near = scene.selected?.takeIf { it in scene.objects && !it.shape.isScreen && !it.shape.isLight && it.sx <= 30f && it.sz <= 30f }
        val had = scene.objects.toHashSet()
        val result = make()
        val fresh = scene.objects.filter { it !in had }
        val o = fresh.singleOrNull() ?: return result
        if (o.shape.isScreen || o.shape == Shape.SUN) return result
        if (near != null) {
            o.x = near.x + near.sx / 2f + o.sx / 2f + 0.2f
            o.z = near.z
            o.y = near.y - near.sy / 2f + o.sy / 2f      // standing on the same level
        } else {
            o.x = editor.renderer.target[0]
            o.z = editor.renderer.target[2]
            o.y = maxOf(o.y, editor.renderer.target[1])
        }
        return result
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** True if the window point is on the stick or a button, so that finger is not used to look around. */
    private fun controlAt(x: Float, y: Float): Boolean {
        if (joystick.justClaimed(x, y)) return true
        val l = IntArray(2)
        val pad = dp(4)
        val all = ArrayList<View>()
        all.add(joystick)
        all.addAll(buttonViews)
        for (c in all) {
            if (c.visibility != View.VISIBLE || c.width == 0) continue
            c.getLocationInWindow(l)
            if (x >= l[0] - pad && x <= l[0] + c.width + pad && y >= l[1] - pad && y <= l[1] + c.height + pad) return true
        }
        return false
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ---------- Groups ----------

    private fun toggleMulti() {
        if (!editor.selectEnabled) { toast("Turn Select on first"); return }
        editor.multiMode = !editor.multiMode
        scene.multi.clear()
        if (editor.multiMode) {
            editor.locked = false
            scene.selected?.let { if (!it.shape.isScreen) scene.multi.add(it) }
            toast("Multi: tap objects to pick them, then tap Group")
        }
        refreshButtons()
        editor.refresh()
    }

    private fun doGroup() {
        val members = scene.multi.filter {
            scene.objects.contains(it) && !it.shape.isScreen && it.shape != Shape.SETTINGS &&
                it.shape != Shape.CAMERA && it.shape != Shape.TERRAIN
        }
        if (members.size < 2) { toast("Tap Multi, then tap 2 or more objects, then Group"); return }
        val g = scene.makeGroup(members)
        editor.multiMode = false
        scene.multi.clear()
        scene.selected = g
        lastCount = -1
        refreshButtons()
        editor.refresh()
        toast("Grouped " + members.size + " objects. Tap one to select the group; tap it again to pick a single object.")
    }

    private fun doUngroup() {
        val s = scene.selected
        val g = if (s == null) null else scene.groupRoot(s).takeIf { scene.isGroup(it) }
        if (g == null) { toast("Select a grouped object first"); return }
        scene.ungroup(g)
        lastCount = -1
        editor.refresh()
        toast("Ungrouped")
    }

    // ---------- Undo / redo ----------

    private val history = ArrayList<String>()
    private val histSel = ArrayList<Int>()
    private var hIdx = -1

    /** Remembers the scene as one undo step if it differs from the current step. */
    private fun record() {
        if (playing) return
        val cur = scene.toJson()
        val sel = scene.objects.indexOf(scene.selected)
        if (hIdx >= 0 && history[hIdx] == cur) { histSel[hIdx] = sel; return }
        while (history.size > hIdx + 1) { history.removeAt(history.size - 1); histSel.removeAt(histSel.size - 1) }
        history.add(cur); histSel.add(sel)
        if (history.size > 60) { history.removeAt(0); histSel.removeAt(0) }
        hIdx = history.size - 1
    }

    private fun restoreStep(i: Int) {
        try {
            scene.multi.clear()
            scene.load(history[i]) { loadModel(it) }
            scene.selected = scene.objects.getOrNull(histSel[i])
            hIdx = i
            lastCount = -1
            editor.refresh()
            // a loaded scene is not written back letter for letter: keep what it looks like now,
            // or the next check takes it for a new edit and throws the redo steps away
            history[i] = scene.toJson()
        } catch (e: Throwable) {
            toast("Undo failed: " + e.message)
        }
    }

    private fun undo() {
        if (playing) { toast("Stop play mode first"); return }
        record()
        if (hIdx > 0) restoreStep(hIdx - 1) else toast("Nothing to undo")
    }

    private fun redo() {
        if (playing) { toast("Stop play mode first"); return }
        record()
        if (hIdx < history.size - 1) restoreStep(hIdx + 1) else toast("Nothing to redo")
    }

    // ---------- UI helpers ----------

    private fun btn(text: String, structural: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(Color.WHITE)
        setBackgroundColor(0xFF444444.toInt())
        minWidth = 0; minHeight = 0
        setPadding(dp(4), dp(8), dp(4), dp(8))
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }
        setOnClickListener { if (structural && playing) toast("Stop play mode first") else { record(); onClick(); record() } }
    }

    /** A row of buttons that slides sideways when there are more than fit on the screen. */
    private fun scrollRow(vararg views: Button) = android.widget.HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            for (b in views) {
                b.layoutParams = LinearLayout.LayoutParams(dp(92), -2).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }
                addView(b)
            }
        })
    }

    /** A row of tab buttons; tapping one shows only that box. Returns the row. */
    private fun tabbedBoxes(names: List<String>, boxes: List<View>, first: Int = 0): LinearLayout {
        val buttons = ArrayList<Button>()
        fun show(i: Int) {
            boxes.forEachIndexed { k, b -> b.visibility = if (k == i) View.VISIBLE else View.GONE }
            buttons.forEachIndexed { k, b -> b.setBackgroundColor(if (k == i) 0xFF3D7BFF.toInt() else 0xFF555555.toInt()) }
        }
        names.forEachIndexed { i, n ->
            val b = btn(n) { }
            b.setOnClickListener { clearFieldFocus(); show(i) }
            buttons.add(b)
        }
        show(first)
        return row(*buttons.toTypedArray())
    }

    private fun vbox() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEach { addView(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        editor = EditorView(this, scene)
        editor.isControlAt = { x, y -> controlAt(x, y) }
        editor.onNote = { msg -> appendLog(msg) }
        editor.onTouchStart = { clearFieldFocus(); record() }
        editor.onTouchEnd = { record() }

        info = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 12f
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        consoleView = TextView(this).apply {
            setTextColor(0xFF9BE59B.toInt()); textSize = 11f
            typeface = Typeface.MONOSPACE
            setPadding(dp(8), dp(2), dp(8), dp(2))
            visibility = View.GONE
        }
        modeButtons[Mode.MOVE] = btn("Move") { setMode(Mode.MOVE) }
        modeButtons[Mode.ROTATE] = btn("Rotate") { setMode(Mode.ROTATE) }
        modeButtons[Mode.SCALE] = btn("Scale") { setMode(Mode.SCALE) }
        yButton = btn("Axis: Free") { editor.axis = (editor.axis + 1) % 4; refreshButtons() }
        lockButton = btn("Lock") {
            if (!editor.locked && scene.selected == null) toast(if (editor.selectEnabled) "Select an object first" else "Turn Select on first")
            else { editor.locked = !editor.locked; refreshButtons() }
        }
        selectButton = btn("Select: On") {
            editor.selectEnabled = !editor.selectEnabled
            if (!editor.selectEnabled) { editor.locked = false; scene.selected = null; editor.refresh() }
            refreshButtons()
        }
        fileButton = btn("File") { showFileMenu() }
        playButton = btn("Play") { togglePlay() }
        playButton.setBackgroundColor(0xFF2E8B57.toInt())
        viewButton = btn("1st person") { toggleFirstPerson() }
        logMode = getSharedPreferences("layout", MODE_PRIVATE).getInt("logMode", 0).coerceIn(0, 2)
        logButton = btn(logLabel()) { cycleLog() }
        showLog()      // the saved choice (log hidden or not) is used from the start
        cameraButton = btn("Camera") { showCameraMenu() }
        importButton = btn("Import", true) { showImportMenu() }
        buildButton = btn("+Build", true) { showBuildMenu() }

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xAA000000.toInt())
            addView(consoleView)
            addView(info)
            // One row of category tabs; under it only the buttons of the chosen category. Tapping the chosen tab again hides them.
            multiButton = btn("Multi: Off") { toggleMulti() }
            transformRow = row(lockButton, modeButtons[Mode.MOVE]!!, modeButtons[Mode.ROTATE]!!, modeButtons[Mode.SCALE]!!, yButton)
            val catRows = listOf(
                // 0 Panels
                row(
                    btn("Hierarchy") { setPanel(Panel.HIER) },
                    btn("Inspector") { setPanel(Panel.INSPECT) },
                    btn("Material") { setPanel(Panel.MATERIAL) },
                    btn("Script") { setPanel(Panel.SCRIPT) },
                    btn("Settings") { openSettings() },
                    fileButton
                ),
                // 1 Play
                row(playButton, viewButton, logButton),
                // 2 Add
                LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(row(
                        btn("+Cube", true) { placed { scene.add(Shape.CUBE) }; editor.refresh() },
                        btn("+Pyramid", true) { placed { scene.add(Shape.PYRAMID) }; editor.refresh() },
                        btn("+Sphere", true) { placed { scene.add(Shape.SPHERE) }; editor.refresh() },
                        buildButton,
                        importButton
                    ))
                    // all the other things to add: slide sideways to see them all
                    addView(scrollRow(
                        btn("Find...", true) { showAddSearch() },
                        btn("+Stick", true) { if (scene.addJoystick() == null) toast("Joystick already added") else editor.refresh() },
                        btn("+Button", true) { scene.addButton(); editor.refresh() },
                        btn("+Light", true) { if (placed { scene.addLight(Shape.LIGHT) } == null) toast("Max 4 point lights") else editor.refresh() },
                        btn("+Sun", true) { if (placed { scene.addLight(Shape.SUN) } == null) toast("Sun already added") else editor.refresh() },
                        btn("+Block", true) { placed { scene.addBlock() }; editor.refresh() },
                        btn("+Camera", true) { if (scene.addCamera() == null) toast("Camera already added") else editor.refresh() },
                        btn("+Terrain", true) { scene.addTerrain(); editor.refresh() },
                        btn("+Bone", true) { placed { scene.addBone() }; editor.refresh() },
                        btn("+Water", true) { scene.addWater(); editor.refresh() },
                        btn("+Mirror", true) { placed { scene.addMirror() }; editor.refresh() },
                        btn("+Tree", true) { placed { scene.addTree(0) }; editor.refresh() },
                        btn("+Pine", true) { placed { scene.addTree(1) }; editor.refresh() },
                        btn("+Grass", true) { placed { scene.addGrass() }; editor.refresh() },
                        btn("+Fire", true) { placed { scene.addFire() }; editor.refresh() },
                        btn("+Smoke", true) { placed { scene.addSmoke() }; editor.refresh() }
                    ))
                },
                // 3 Edit
                LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(row(btn("Points", true) { startPointEdit() }, btn("Shape", true) { showShapeMenu() }))
                    addView(row(
                    btn("Undo") { }.also { b -> b.setOnClickListener { undo() } },
                    btn("Redo") { }.also { b -> b.setOnClickListener { redo() } },
                    btn("Cut", true) { if (scene.cutSelected()) editor.refresh() else toast("Select an object first") },
                    btn("Copy", true) { if (scene.copySelected()) toast("Copied") else toast("Select an object first") },
                    btn("Paste", true) { if (scene.paste() != null) editor.refresh() else toast("Nothing to paste") },
                    btn("Delete", true) {
                        if (editor.multiMode && scene.multi.isNotEmpty()) { scene.removeMulti(); editor.refresh() }
                        else if (scene.selected != null) { scene.removeSelected(); editor.refresh() }
                        else toast("Select an object first")
                    }
                    ))
                },
                // 4 Group
                row(multiButton, btn("Group", true) { doGroup() }, btn("Ungroup", true) { doUngroup() }),
                // 5 View
                row(
                    cameraButton,
                    selectButton,
                    btn("Focus") { focusSelected() },
                    btn("Clear log") { logLines.clear(); showLog() }
                ),
                // 6 Tools
                transformRow
            )
            val catNames = listOf("Panels", "Play", "Add", "Edit", "Group", "View", "Tools")
            val toolsIdx = 6
            val catButtons = ArrayList<Button>()
            var chosen = toolsIdx
            fun showCat(i: Int) {
                if (chosen == toolsIdx && i != toolsIdx) { editor.locked = false; refreshButtons() }
                chosen = i
                catRows.forEachIndexed { k, r -> r.visibility = if (k == i) View.VISIBLE else View.GONE }
                catButtons.forEachIndexed { k, b -> b.setBackgroundColor(if (k == i) 0xFF3D7BFF.toInt() else 0xFF555555.toInt()) }
            }
            catNames.forEachIndexed { i, n ->
                val b = btn(n) { }
                b.setOnClickListener { showCat(if (i == chosen) -1 else i) }
                catButtons.add(b)
            }
            toolbarShowTab = { showCat(it) }
            moreRows = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(row(*catButtons.toTypedArray()))
                catRows.forEach { addView(it) }
            }
            showCat(toolsIdx)
            addView(moreRows)
        }

        bottomPanel = bottom
        loadLayoutPrefs()
        applyToolbarHeight()
        buildHierarchy()
        buildInspector()
        buildScript()
        buildMaterial()
        topPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xCC000000.toInt())
            visibility = View.GONE
            addView(hierarchyView)
            addView(inspectorView)
            addView(scriptView)
            addView(materialView)
        }

        root = FrameLayout(this).apply { isFocusable = true; isFocusableInTouchMode = true }
        root.addView(editor, FrameLayout.LayoutParams(-1, -1))
        scope = ScopeView(this).apply { visibility = View.GONE }
        root.addView(scope, FrameLayout.LayoutParams(-1, -1))
        coordLabel = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setBackgroundColor(0xAA000000.toInt())
            setPadding(dp(6), dp(3), dp(6), dp(3))
            visibility = View.GONE
        }
        root.addView(coordLabel, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))
        topScroll = MaxHeightScrollView(this)
        topScroll.addView(topPanel)
        root.addView(topScroll, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        root.addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        bottomBar = bottom
        joystick = JoystickView(this).apply { visibility = View.GONE; onNote = { msg -> if (playing) appendLog(msg) } }
        root.addView(joystick, FrameLayout.LayoutParams(dp(150), dp(150), Gravity.TOP or Gravity.START))
        for (i in 0 until 6) {
            val v = JumpButtonView(this).apply { visibility = View.GONE }
            buttonViews.add(v)
            root.addView(v, FrameLayout.LayoutParams(dp(90), dp(90), Gravity.TOP or Gravity.START))
        }
        crosshair = CrosshairView(this).apply { visibility = View.GONE }
        root.addView(crosshair, FrameLayout.LayoutParams(dp(70), dp(70), Gravity.CENTER))
        hud = HudView(this).apply { visibility = View.GONE }
        root.addView(hud, FrameLayout.LayoutParams(-1, -1))
        bagView = BagView(this) { k -> bagTap = k }.apply { visibility = View.GONE }
        root.addView(bagView, FrameLayout.LayoutParams(-1, -1))
        // the settings screen (the gear in the corner): sound, look sensitivity, graphics, button size / opacity and place
        GameSettings.load(this)
        settingsView = SettingsView(this).apply { visibility = View.GONE }
        settingsView.controls = { controlBoxes() }
        settingsView.onApply = { applySettings() }
        root.addView(settingsView, FrameLayout.LayoutParams(-1, -1))
        buildPointEditViews()
        buildZoomButtons()
        // Build > round shapes: the models are made from text the first time and kept
        Builder.modelProvider = { key, gen -> modelCache[key] ?: writeModelFile(key, gen()) }
        // the soldier model (a real character, in the app's assets) is read from here when a scene with soldiers is made
        Samples.assetReader = { path ->
            try { assets.open(path).bufferedReader().use { it.readText() } } catch (e: Throwable) { null }
        }
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            topScroll.maxHeightPx = (root.height * panelFrac).toInt()
            refreshJoystick()
        }
        // keep the phone's edge-swipe gestures (back / home) away from the joystick and buttons: they used to cancel
        // the touch and the stick jumped back to the centre while the finger was still down
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            root.addOnLayoutChangeListener { v, l, t, r, b, _, _, _, _ ->
                val w = r - l
                val pad = dp(10)
                val near = dp(70)
                val rects = ArrayList<android.graphics.Rect>()
                // every on-screen control that sits near a screen edge: the whole band from the edge to the control is excluded,
                // so the phone's back / home swipe cannot cancel the finger (the stick used to snap back to the centre)
                val boxes = ArrayList<android.graphics.Rect>()
                if (joystick.visibility == View.VISIBLE && joystick.width > 0) boxes.add(joystick.ringRect())
                for (c in buttonViews) {
                    if (c.visibility == View.VISIBLE && c.width > 0) boxes.add(android.graphics.Rect(c.left, c.top, c.right, c.bottom))
                }
                for (bx in boxes) {
                    val y0 = maxOf(0, bx.top - pad)
                    val y1 = bx.bottom + pad
                    if (bx.left <= near) rects.add(android.graphics.Rect(0, y0, bx.right + pad, y1))
                    else if (w - bx.right <= near) rects.add(android.graphics.Rect(bx.left - pad, y0, w, y1))
                }
                v.systemGestureExclusionRects = rects
            }
        }
        setContentView(root)

        editor.onChange = { updateInfo() }
        editor.renderer.photoLoader = { key -> decodePhoto(key) }
        editor.renderer.onFrame = {
            if (!labelPending) {
                labelPending = true
                coordLabel.post { labelPending = false; updateCoordLabel() }
            }
        }
        if (!(hasGameAsset() && startGameMode())) {
            if (!autoLoad()) scene.add(Shape.CUBE)
        }
        setMode(Mode.MOVE)
    }

    // ---------- Build game APK (GitHub Actions) ----------

    private fun projectZipBytes(appName: String): ByteArray {
        val json = scene.toJson()
        val keys = scene.objects.mapNotNull { it.model?.key }.toSet()
        val photoKeys = scene.objects.map { it.photo }.filter { it.isNotEmpty() }.toSet()
        val bos = java.io.ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            z.putNextEntry(ZipEntry("scene.json")); z.write(json.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("name.txt")); z.write(appName.toByteArray()); z.closeEntry()
            for (k in keys) {
                val f = File(modelsDir(), k)
                if (f.exists()) { z.putNextEntry(ZipEntry("models/" + k)); z.write(f.readBytes()); z.closeEntry() }
            }
            for (k in photoKeys) {
                val f = File(photosDir(), k)
                if (f.exists()) { z.putNextEntry(ZipEntry("photos/" + k)); z.write(f.readBytes()); z.closeEntry() }
            }
            for (f in usedSoundFiles()) { z.putNextEntry(ZipEntry("sounds/" + f.name)); z.write(f.readBytes()); z.closeEntry() }
        }
        return bos.toByteArray()
    }

    private fun buildGameApk() {
        if (scene.objects.isEmpty()) { toast("The scene is empty"); return }
        stopPlay()
        val sp = getSharedPreferences("cloud", MODE_PRIVATE)
        fun field(hint: String, value: String, secret: Boolean): android.widget.EditText = android.widget.EditText(this).apply {
            this.hint = hint
            setText(value)
            setSingleLine(true)
            if (secret) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val hosts = arrayOf("Code is on GitHub", "Code is on Bitbucket")
        val spinner = android.widget.Spinner(this)
        spinner.adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, hosts)
        spinner.setSelection(sp.getInt("host", 0).coerceIn(0, 1))
        val nameBox = field("Game name", sp.getString("name", "My Game") ?: "My Game", false)
        val repoBox = field("", sp.getString("repo", "jimchen67868-png/unite3d") ?: "", false)
        val userBox = field("Bitbucket OAuth consumer key (or your Atlassian email)", sp.getString("bbUser", "") ?: "", false)
        val tokenBox = field("", sp.getString("token", "") ?: "", true)
        val ciBox = field("CircleCI personal API token", sp.getString("ciToken", "") ?: "", true)
        val help = TextView(this).apply { textSize = 12f }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), 0)
            addView(spinner); addView(help); addView(nameBox); addView(repoBox); addView(userBox); addView(tokenBox); addView(ciBox)
        }
        fun refreshForm() {
            val bb = spinner.selectedItemPosition == 1
            userBox.visibility = if (bb) View.VISIBLE else View.GONE
            repoBox.hint = if (bb) "Bitbucket repo (workspace/repo-name)" else "GitHub repo (owner/name)"
            tokenBox.hint = if (bb) "Bitbucket OAuth consumer secret (or the API token)" else "GitHub token (Contents: read and write)"
            help.text = "Uploads the scene to your repo, then CircleCI builds the APK (about 3-5 minutes). " +
                "The repo must already be added as a project in CircleCI. The " + (if (bb) "OAuth consumer" else "GitHub token") +
                " is only used to upload the game file."
        }
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) { refreshForm() }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
        refreshForm()
        AlertDialog.Builder(this)
            .setTitle("Build game APK (CircleCI)")
            .setView(form)
            .setPositiveButton("Build") { _, _ ->
                val hostIdx = spinner.selectedItemPosition
                val name = nameBox.text.toString().trim().ifEmpty { "My Game" }
                val repo = repoBox.text.toString().trim()
                val user = userBox.text.toString().trim()
                val token = tokenBox.text.toString().trim()
                val ci = ciBox.text.toString().trim()
                if (repo.isEmpty() || token.isEmpty()) { toast("Enter the repo and the " + (if (hostIdx == 1) "OAuth consumer secret" else "GitHub token")); return@setPositiveButton }
                if (hostIdx == 1 && user.isEmpty()) { toast("Enter the OAuth consumer key"); return@setPositiveButton }
                if (ci.isEmpty()) { toast("Enter the CircleCI token"); return@setPositiveButton }
                sp.edit().putInt("host", hostIdx).putString("name", name).putString("repo", repo).putString("bbUser", user)
                    .putString("token", token).putString("ciToken", ci).apply()
                runCloudBuild(hostIdx, name, repo, user, token, ci)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun runCloudBuild(hostIdx: Int, name: String, repo: String, user: String, token: String, ci: String) {
        val zip = projectZipBytes(name)
        val msg = TextView(this).apply { text = "Starting..."; setPadding(dp(20), dp(16), dp(20), dp(8)) }
        val dlg = AlertDialog.Builder(this)
            .setTitle("Building \"" + name + "\"")
            .setView(msg)
            .setCancelable(false)
            .setNegativeButton("Cancel", null)
            .show()
        val say: (String) -> Unit = { s -> runOnUiThread { msg.text = s } }
        val host: RepoHost = if (hostIdx == 1) BitbucketHost(user, token, repo, say) else GitHubHost(token, repo, say)
        val cb: ApkBuilder = CircleBuild(host, repo, ci, say)
        dlg.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { cb.cancelled = true; dlg.dismiss() }
        Thread {
            try {
                val apk = cb.build(zip)
                runOnUiThread { msg.text = "Saving the APK..." }
                val file = name.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".apk"
                val uri = saveApk(apk, file)
                runOnUiThread {
                    if (dlg.isShowing) dlg.dismiss()
                    if (uri == null) { toast("Could not save the APK"); return@runOnUiThread }
                    toast("Saved " + file + " in Downloads")
                    try {
                        val i = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(i)
                    } catch (e: Throwable) {
                        toast("Open the APK from your Downloads folder to install it")
                    }
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    if (dlg.isShowing) dlg.dismiss()
                    if (e.message != "Cancelled") {
                        AlertDialog.Builder(this).setTitle("Build failed").setMessage(e.message ?: e.toString())
                            .setPositiveButton("OK", null).show()
                    }
                }
            }
        }.start()
    }

    /** Saves the APK into the public Downloads folder; returns its Uri. */
    private fun saveApk(bytes: ByteArray, fileName: String): Uri? {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val cv = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return null
            contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
            return uri
        }
        val f = File(getExternalFilesDir(null), fileName)
        f.writeBytes(bytes)
        runOnUiThread { toast("Saved to " + f.absolutePath) }
        return null
    }

    // ---------- Game mode ----------
    // When the app was built with app/src/main/assets/game.zip (see the "Build Game APK" workflow), it starts as that
    // game: no editor panels, the scene is loaded from the zip and Play starts by itself.

    private fun hasGameAsset(): Boolean = try { assets.open("game.zip").close(); true } catch (e: Exception) { false }

    private fun startGameMode(): Boolean {
        return try {
            var json: String? = null
            assets.open("game.zip").use { ins ->
                val z = ZipInputStream(ins)
                while (true) {
                    val e = z.nextEntry ?: break
                    val name = e.name.substringAfterLast('/')
                    if (e.isDirectory || name.isEmpty() || name == "." || name == "..") continue
                    val data = z.readBytes()
                    if (name == "scene.json") json = String(data)
                    else if (e.name.startsWith("models/")) File(modelsDir(), name).writeBytes(data)
                    else if (e.name.startsWith("photos/")) File(photosDir(), name).writeBytes(data)
                    else if (e.name.startsWith("sounds/")) File(soundsDir(), name).writeBytes(data)
                }
            }
            val text = json ?: return false
            scene.load(text) { loadModel(it) }
            gameMode = true
            // only the game view, joystick, buttons and the message log stay on screen
            for (i in 0 until bottomPanel.childCount) {
                val v = bottomPanel.getChildAt(i)
                if (v !== consoleView) v.visibility = View.GONE
            }
            bottomPanel.setBackgroundColor(0)
            for (i in 0 until root.childCount) {
                val v = root.getChildAt(i)
                if (v !== editor && v !== bottomPanel && v !== joystick && buttonViews.none { it === v }) v.visibility = View.GONE
            }
            editor.selectEnabled = false
            scene.selected = null
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            @Suppress("DEPRECATION")
            val immersive = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            window.decorView.systemUiVisibility = immersive
            // if the phone shows its bars anyway, say so in the log and hide them again (the window never resizes)
            window.decorView.setOnSystemUiVisibilityChangeListener { vis ->
                if (vis and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION == 0) {
                    appendLog("System bars shown by the phone")
                    window.decorView.systemUiVisibility = immersive
                }
            }
            true
        } catch (e: Throwable) {
            false
        }
    }

    // ---------- File menu ----------

    private fun showFileMenu() {
        val pm = PopupMenu(this, fileButton)
        pm.menu.add(0, 1, 0, "Save slot (internal storage)")
        pm.menu.add(0, 2, 1, "Load slot (internal storage)")
        pm.menu.add(0, 3, 2, "Export scene zip...")
        pm.menu.add(0, 4, 3, "Open scene zip...")
        pm.menu.add(0, 5, 4, "Export OBJ...")
        pm.menu.add(0, 6, 5, "New scene")
        pm.menu.add(0, 9, 8, "Show coordinates: " + (if (showCoords) "on" else "off"))
        pm.menu.add(0, 10, 9, "Settings...")
        pm.menu.add(0, 11, 10, "Tilt control: " + (if (tiltOn) "on" else "off"))
        pm.menu.add(0, 12, 11, "Load sample: robot arm (bones)")
        pm.menu.add(0, 13, 12, "Load sample: lake (water)")
        pm.menu.add(0, 14, 13, "Load sample: campfire (fire and smoke)")
        pm.menu.add(0, 15, 14, "Load sample game: Battle Royale (shooter)")
        pm.menu.add(0, 19, 14, "Load sample game: Battle Royale LARGE map (PUBG style)")
        pm.menu.add(0, 20, 14, "Load sample game: Battle Royale HUGE map (hills, towers, deep water)")
        pm.menu.add(0, 21, 14, "Load sample game: Battle Royale GIANT map (800 x 800, houses with up to 5 floors, doors)")
        pm.menu.add(0, 22, 14, "Load sample game: Battle Royale MEGA map (1400 x 1400, roads, cars to drive)")
        pm.menu.add(0, 16, 15, "Build game APK (CircleCI)...")
        pm.menu.add(0, 17, 15, "Sounds and music...")
        pm.menu.add(0, 23, 15, "Ads (AdMob)...")
        pm.menu.add(0, 24, 15, "Add ad zone (house)")
        pm.menu.add(0, 25, 14, "Load sample game: Battle Royale with ads (test ads)")
        pm.menu.add(0, 18, 15, "Toolbar and panel size...")
        pm.menu.add(0, 7, 6, "Load sample game (Coin Rush)")
        pm.menu.add(0, 8, 7, "Editor lighting: " + (if (editor.renderer.editorBright) "Bright (tap for Scene)" else "Scene (tap for Bright)"))
        pm.setOnMenuItemClickListener { item ->
            if (playing) {
                toast("Stop play mode first")
            } else {
                when (item.itemId) {
                    1 -> save()
                    2 -> load()
                    3 -> exportProject()
                    4 -> openProject()
                    5 -> exportObj()
                    6 -> { scene.objects.clear(); scene.selected = null; editor.refresh() }
                    7 -> loadSample()
                    8 -> { editor.renderer.editorBright = !editor.renderer.editorBright; editor.refresh() }
                    9 -> { showCoords = !showCoords; editor.refresh() }
                    11 -> { tiltOn = !tiltOn; toast("Tilt control " + (if (tiltOn) "on" else "off")) }
                    12 -> loadRigSample()
                    13 -> loadLakeSample()
                    14 -> loadCampfireSample()
                    15 -> loadBattleSample(0)
                    19 -> loadBattleSample(1)
                    20 -> loadBattleSample(2)
                    21 -> loadBattleSample(3)
                    22 -> loadBattleSample(4)
                    16 -> buildGameApk()
                    17 -> showSoundsDialog()
                    23 -> showAdsDialog()
                    24 -> addAdZone()
                    25 -> loadBattleSample(0, true)
                    18 -> showLayoutDialog()
                    10 -> openSettings()
                }
            }
            true
        }
        pm.show()
    }

    /** The AdMob ids and the ad rules of the game: the script of an unseen object "Ads", so they travel inside the game zip. */
    private fun showAdsDialog() {
        val old = scene.objects.firstOrNull { it.name == "Ads" }
        val prefs = getSharedPreferences("ads", MODE_PRIVATE)
        val keys = listOf("app", "banner", "full", "reward")
        val hints = listOf("App ID (with ~)", "Banner ID (with /)", "Full screen ad ID (with /)", "Reward ad ID (with /)")
        val box = android.widget.LinearLayout(this)
        box.orientation = android.widget.LinearLayout.VERTICAL
        val fields = keys.mapIndexed { i, key ->
            val e = android.widget.EditText(this)
            e.hint = hints[i]
            e.setSingleLine()
            val inScene = old?.let { Regex("\\b" + key + "\\s*=\\s*\"([^\"]*)\"").find(it.script)?.groupValues?.get(1) }
            e.setText(inScene ?: prefs.getString(key, ""))
            box.addView(e)
            e
        }
        AlertDialog.Builder(this)
            .setTitle("Ads (AdMob)")
            .setMessage("Leave all empty for no ads. To change when ads show, edit the script of the object Ads.")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val v = fields.map { it.text.toString().trim() }
                val none = v.all { it.isEmpty() }
                val appOk = v[0].matches(Regex("ca-app-pub-\\d{16}~\\d{10}"))
                val unitsOk = v.drop(1).all { it.isEmpty() || it.matches(Regex("ca-app-pub-\\d{16}/\\d{10}")) }
                if (!none && !(appOk && unitsOk)) {
                    toast("Wrong ID. The app ID has ~ and the other IDs have /")
                } else {
                    val edit = prefs.edit()
                    keys.forEachIndexed { i, k -> edit.putString(k, v[i]) }
                    edit.apply()
                    if (none) {
                        scene.objects.removeAll { it.name == "Ads" }
                        scene.selected = null
                    } else {
                        val block = "ADS = {\n" + keys.indices.joinToString("") { "  " + keys[it] + " = \"" + v[it] + "\",\n" } + "}\n"
                        val o = old ?: scene.add(Shape.CUBE, null, "Ads").also { it.y = -4f; it.shadow = false; it.collider = 0; it.opacity = 0f }
                        val rest = o.script.replace(Regex("ADS = \\{[^}]*\\}\n?"), "")
                        o.script = block + (if (rest.contains("function update")) rest else AD_RULES)
                    }
                    editor.refresh()
                    toast(if (none) "Ads removed" else "Ads saved")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** A box: when the player walks into it, a full screen ad shows. Put it over a house. */
    private fun addAdZone() {
        val o = scene.add(Shape.CUBE, null, "Ad zone")
        o.x = editor.renderer.target[0]; o.y = editor.renderer.target[1] + 1f; o.z = editor.renderer.target[2]
        o.sx = 6f; o.sy = 4f; o.sz = 6f
        o.shadow = false; o.collider = 0; o.opacity = 0.3f
        o.script = AD_ZONE
        scene.selected = o
        editor.refresh()
        toast("Ad zone added: move and size it over a house")
    }

    /** The object "Ads" of the sample: Google's test ids, a reward button, and a full screen ad when you go into a house. */
    private fun addSampleAds() {
        val o = scene.add(Shape.CUBE, null, "Ads")
        o.y = -4f; o.shadow = false; o.collider = 0; o.opacity = 0f
        val t = "ca-app-pub-3940256099942544"
        o.script = "ADS = {\n  app = \"$t~3347511713\",\n  banner = \"$t/6300978111\",\n  full = \"$t/1033173712\",\n  reward = \"$t/5224354917\",\n}\n" +
            AD_RULES.replace("function update(dt)", HOUSE_CHECK + "\nfunction update(dt)\n  checkHouses()")
    }

    /** The houses of the small map are 14 x 11, behind their front door ("Door 1", "Door 2" ...). */
    private val HOUSE_CHECK = """
-- a full screen ad when you go into a house (at most every 120 seconds)
local doors = nil
local wasInside = false
local nextFull = 0

function checkHouses()
  local p = find("Player")
  if p == nil or game == nil then return end
  if doors == nil then
    doors = {}
    local i = 1
    local d = find("Door " .. i)
    while d ~= nil do
      doors[i] = { x = d.x, y = d.y, z = d.z }
      i = i + 1
      d = find("Door " .. i)
    end
  end
  local inside = false
  for _, d in ipairs(doors) do
    if math.abs(p.x - d.x) < 6.5 and p.z < d.z - 1 and p.z > d.z - 10.5 and math.abs(p.y - d.y) < 3 then inside = true end
  end
  if inside and not wasInside and time >= nextFull then
    game.showAd = "full"
    nextFull = time + 120
  end
  wasInside = inside
end
"""

    private val AD_RULES = """
-- WHEN ADS SHOW (change this)
-- game.showAd = "full"     shows a full screen ad
-- game.showAd = "reward"   shows a reward ad
-- game.adButton = "text"   shows a button that opens a reward ad (nil hides it)
-- game.adReward is true after the player watched a reward ad
local nextButton = 0

function update(dt)
  local p = find("Player")
  if p == nil or game == nil then return end
  if game.adReward then
    game.adReward = false
    p.hp = math.min(100, (p.hp or 100) + 50)
    nextButton = time + 60
    log("Reward: +50 HP")
  end
  if time >= nextButton and (p.hp or 100) < 100 and not p.dead then
    game.adButton = "Watch ad: +50 HP"
  else
    game.adButton = nil
  end
end
"""

    private val AD_ZONE = """-- AD ZONE: walking into this box shows a full screen ad (at most every 120 seconds)
local inside = false
local nextAd = 0

function start()
  self.opacity = 0
end

function update(dt)
  local p = find("Player")
  if p == nil or game == nil then return end
  local now = math.abs(p.x - self.x) < self.sx / 2 and math.abs(p.y - self.y) < self.sy / 2 and math.abs(p.z - self.z) < self.sz / 2
  if now and not inside and time >= nextAd then
    game.showAd = "full"
    nextAd = time + 120
  end
  inside = now
end
"""

    /** In the editor there are no real ads: a message shows instead, and a reward is given at once. */
    private var adTestButton: android.widget.Button? = null

    private fun testAd(kind: String) {
        toast(if (kind == "reward") "Test: reward ad, reward given" else "Test: full screen ad here")
        if (kind == "reward") engine?.adReward()
    }

    private fun testAds() {
        engine?.takeAd()?.let { testAd(it) }
        val label = engine?.adButton()
        var b = adTestButton
        if (b == null) {
            if (label == null) return
            b = android.widget.Button(this)
            b.setOnClickListener { testAd("reward") }
            val lp = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            lp.topMargin = dp(60)
            root.addView(b, lp)
            adTestButton = b
        }
        b.text = label ?: ""
        b.visibility = if (label == null) View.GONE else View.VISIBLE
    }

    private fun loadBattleSample(mode: Int, withAds: Boolean = false) {
        val large = mode >= 1
        val normal = if (mode == 4) 16 else if (mode >= 2) 15 else if (mode == 1) 14 else 8      // the usual number of soldiers of this map
        val go = { soldiers: Int ->
            Samples.battleRoyale(scene, mode, wheelModel(), soldiers)
            if (withAds) addSampleAds()
            SoundGen.install(soundsDir())
            val pl = scene.objects.firstOrNull { it.name == "Player" }
            editor.renderer.dist = 7f
            editor.renderer.pitch = 20f
            if (pl != null) {
                editor.renderer.target[0] = pl.x; editor.renderer.target[1] = pl.y; editor.renderer.target[2] = pl.z
            }
            editor.refresh()
            toast((if (mode == 4) "Battle Royale MEGA (1400 x 1400, roads and cars: stand next to a car and tap DRIVE)" else if (mode == 3) "Battle Royale GIANT (800 x 800, tall houses, doors, towers, lakes)" else if (mode == 2) "Battle Royale HUGE (hills, watchtowers, deep lakes)" else if (large) "Battle Royale (large map, 20 enemies)" else "Battle Royale") + " loaded - tap Play. Joystick moves, drag the screen to look, hold Fire to shoot.")
        }
        // how many soldiers: the usual number, or more (every soldier is a person made of about 40 parts: many soldiers need a fast phone)
        val et = android.widget.EditText(this)
        et.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        et.setText(normal.toString())
        et.setSelection(et.text.length)
        val warn = if (scene.objects.isEmpty()) "" else "This replaces the current scene. Use File > Export scene zip first if you want to keep it.\n\n"
        AlertDialog.Builder(this)
            .setTitle(if (mode == 4) "Load Battle Royale (MEGA map)?" else if (mode == 3) "Load Battle Royale (GIANT map)?" else if (mode == 2) "Load Battle Royale (HUGE map)?" else if (large) "Load Battle Royale (large map)?" else "Load Battle Royale?")
            .setMessage(warn + "How many soldiers? (usual for this map: " + normal + ". In the game menu and in the object Game Rules you can play with fewer, never with more than the scene has.)")
            .setView(et)
            .setPositiveButton("Load") { _, _ -> go((et.text.toString().toIntOrNull() ?: normal).coerceIn(1, 200)) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun loadCampfireSample() {
        val go = {
            Samples.campfire(scene)
            editor.renderer.dist = 11f
            editor.renderer.pitch = 22f
            editor.renderer.target[0] = 0f; editor.renderer.target[1] = 1f; editor.renderer.target[2] = 0f
            editor.refresh()
            toast("Campfire loaded - the fire lights the trees around it")
        }
        if (scene.objects.isEmpty()) {
            go()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Load campfire sample?")
                .setMessage("This replaces the current scene. Use File > Export scene zip first if you want to keep it.")
                .setPositiveButton("Load") { _, _ -> go() }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun loadLakeSample() {
        val go = {
            Samples.lake(scene)
            editor.renderer.dist = 24f
            editor.renderer.pitch = 35f
            editor.renderer.target[0] = 0f; editor.renderer.target[1] = 1f; editor.renderer.target[2] = 0f
            editor.refresh()
            toast("Lake loaded - select the Water to change its waves, colour and transparency")
        }
        if (scene.objects.isEmpty()) {
            go()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Load lake sample?")
                .setMessage("This replaces the current scene. Use File > Export scene zip first if you want to keep it.")
                .setPositiveButton("Load") { _, _ -> go() }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    // Water waves move all the time, so keep drawing while there is water in the scene.
    private val waterCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (scene.objects.any { it.shape == Shape.WATER || it.shape.isEmitter || it.shape == Shape.GRASS || (it.shape == Shape.SETTINGS && it.wind > 0.01f) }) {
                editor.requestRender()
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                waterLoop = false
            }
        }
    }

    private fun ensureWaterLoop() {
        if (!waterLoop && scene.objects.any { it.shape == Shape.WATER || it.shape.isEmitter || it.shape == Shape.GRASS || (it.shape == Shape.SETTINGS && it.wind > 0.01f) }) {
            waterLoop = true
            Choreographer.getInstance().postFrameCallback(waterCb)
        }
    }

    private fun loadRigSample() {
        val go = {
            Samples.robotArm(scene)
            editor.renderer.dist = 13f
            editor.renderer.pitch = 20f
            editor.renderer.target[1] = 2f
            editor.refresh()
            toast("Robot arm loaded - tap Play. Rotate a bone to swing the parts on it.")
        }
        if (scene.objects.isEmpty()) {
            go()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Load robot arm sample?")
                .setMessage("This replaces the current scene. Use File > Export scene zip first if you want to keep it.")
                .setPositiveButton("Load") { _, _ -> go() }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showAttachMenu() {
        val o = scene.selected ?: return
        if (o.shape.isScreen || o.shape == Shape.SETTINGS || o.shape == Shape.TERRAIN) return
        val bones = scene.objects.filter { it.shape == Shape.BONE && it !== o && !Rig.isDescendant(scene, it, o) }
        val pm = PopupMenu(this, attachBtn)
        pm.menu.add(0, 0, 0, "None (free)")
        bones.forEachIndexed { i, b -> pm.menu.add(0, 100 + i, 1 + i, b.name) }
        if (bones.isEmpty()) toast("Add a Bone first (Add tab, +Bone)")
        pm.setOnMenuItemClickListener { item ->
            if (item.itemId == 0) Rig.detach(o) else Rig.bind(o, bones[item.itemId - 100])
            lastCount = -1
            editor.refresh()
            true
        }
        pm.show()
    }

    private fun loadSample() {
        val go = {
            Samples.coinRush(scene)
            editor.renderer.dist = 14f
            editor.renderer.pitch = 55f
            editor.refresh()
            toast("Coin Rush loaded - tap Play")
        }
        if (scene.objects.isEmpty()) {
            go()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Load sample game?")
                .setMessage("This replaces the current scene. Use File > Export scene zip first if you want to keep it.")
                .setPositiveButton("Load") { _, _ -> go() }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    // ---------- Play mode ----------

    private val frameCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!playing) return
            val scoped = playing && editor.renderer.fov < 20f   // zoomed in a lot: the sniper scope
            if ((scope.visibility == View.VISIBLE) != scoped) scope.visibility = if (scoped) View.VISIBLE else View.GONE
            // the aiming mark is optional, like the joystick: it shows only when the project has an object named "Crosshair" (Add > Controls > Crosshair)
            if (crossEnabled == null) crossEnabled = scene.objects.any { it.name.equals("Crosshair", true) }
            val wantCross = crossEnabled == true && !scoped   // 1st and 3rd person (the scope has its own)
            if ((crosshair.visibility == View.VISIBLE) != wantCross) crosshair.visibility = if (wantCross) View.VISIBLE else View.GONE
            // life bar, bag and the numbers (only when the scene's player script gives them)
            val hudT = engine?.hud()
            val wantHud = hudT != null && !scoped
            if ((hud.visibility == View.VISIBLE) != wantHud) hud.visibility = if (wantHud) View.VISIBLE else View.GONE
            if (wantHud && hudT != null) {
                hud.bottomPad = bottomBar?.height ?: 0
                hud.sync(hudT)
            }
            testAds()
            val dt0 = if (lastFrame == 0L) 0.016f
            else ((frameTimeNanos - lastFrame) / 1_000_000_000f).coerceAtMost(0.1f)
            val dt = if (GameSettings.paused) 0f else dt0      // the game stands still while the settings screen is open
            lastFrame = frameTimeNanos
            perfFrames++
            if (perfLast != 0L && frameTimeNanos - perfLast > perfWorst) perfWorst = frameTimeNanos - perfLast
            perfLast = frameTimeNanos
            if (perfT0 == 0L) perfT0 = frameTimeNanos
            if (frameTimeNanos - perfT0 >= 1_000_000_000L) {
                perfText = "fps " + perfFrames + "  script " + String.format(Locale.US, "%.1f", perfScriptNs / 1e6 / perfFrames) +
                    " ms  drawn " + editor.renderer.statDrawn + "  shadows " + editor.renderer.statShadow +
                    "  worst " + (perfWorst / 1000000L) + " ms  heap " + ((Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576L) + " MB  gc " +
                    (try { android.os.Debug.getRuntimeStat("art.gc.gc-count") } catch (e: Throwable) { "?" })
                perfText += "  |  " + (engine?.profile ?: "") + "  |  " + editor.renderer.statCpu
                perfWorst = 0L
                perfFrames = 0
                perfScriptNs = 0L
                perfT0 = frameTimeNanos
                updateInfo()
            }
            if (playing) updateButtonVisibility()
            readButtons()
            engine?.let {
                it.ax = if (tiltOn) fax - bax else 0f
                it.ay = if (tiltOn) fay - bay else 0f
                it.az = if (tiltOn) faz - baz else 0f
                it.camYaw = editor.renderer.yaw
                it.joyX = joystick.jx; it.joyY = joystick.jy; it.joyActive = joystick.active
                it.jump = btnJump
                it.jumpPressed = btnJumpPressed
                it.buttonsHeld = btnHeld
                it.buttonsPressed = btnPressed
                it.touching = editor.touching
                it.touchX = editor.touchX / maxOf(editor.width, 1)
                it.touchY = editor.touchY / maxOf(editor.height, 1)
                it.camPitch = editor.renderer.pitch
                it.fpOn = editor.renderer.fpMode
                it.camTargetName = camTargetName
                it.camX = editor.renderer.eyeAt(0); it.camY = editor.renderer.eyeAt(1); it.camZ = editor.renderer.eyeAt(2)
                it.camFx = editor.renderer.fwdAt(0); it.camFy = editor.renderer.fwdAt(1); it.camFz = editor.renderer.fwdAt(2)
                it.joyTap = joystick.consumeTap()
                it.joyRun = joystick.consumeRun()
                it.joyFast = joystick.fast
                it.bagTapIn = bagTap
                bagTap = ""
                val tUpd = System.nanoTime()
                it.update(dt)
                perfScriptNs += System.nanoTime() - tUpd
                it.bagTapIn = ""
                bagView.setData(it.bagText)
                val wantBag = it.bagOpen
                if ((bagView.visibility == View.VISIBLE) != wantBag) bagView.visibility = if (wantBag) View.VISIBLE else View.GONE
                camTargetName = it.camTargetName
                editor.renderer.tpLift = it.camLift
                it.fpRequest?.let { want ->
                    it.fpRequest = null
                    if (want != editor.renderer.fpMode) setFirstPerson(want)
                }
                it.fovOut?.let { fv ->
                    editor.renderer.fov = fv.coerceIn(4f, 90f)
                    it.fovOut = null
                }
                if (it.hitOut > 0) {
                    crosshair.hit(it.hitOut)
                    scope.hit(it.hitOut)
                    it.hitOut = 0
                }
                it.distOut?.let { dv ->
                    editor.renderer.tpDist = dv.coerceIn(0.3f, 12f)      // the script moves the camera closer when a wall is behind you
                    it.distOut = null
                }
                it.yawOut?.let { yv ->
                    editor.renderer.yaw = yv
                    it.yawOut = null
                }
                it.pitchOut?.let { pv ->
                    val fp = editor.renderer.fpMode
                    editor.renderer.pitch = pv.coerceIn(if (fp) -80f else -60f, if (fp) 80f else 70f)
                    it.pitchOut = null
                }
            }
            editor.renderer.tpFollow = if (editor.renderer.fpMode) null else findCamTarget()   // 3rd person: over-the-shoulder camera
            if (editor.renderer.fpMode) {
                val t = fpTarget
                if (t == null || !scene.objects.contains(t)) {
                    setFirstPerson(false)
                } else {
                    val want = findCamTarget()
                    if (want != null && want !== t) {
                        editor.renderer.fpHide = want
                        fpTarget = want
                    }
                    updateFpEye()
                }
            }
            editor.refresh()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    /** The on-screen buttons are made as needed: a scene can have any number of Button objects. */
    private fun ensureButtonViews(n: Int) {
        while (buttonViews.size < n) {
            val v = JumpButtonView(this).apply { visibility = View.GONE }
            buttonViews.add(v)
            root.addView(v, FrameLayout.LayoutParams(dp(90), dp(90), Gravity.TOP or Gravity.START))
            // the settings screen stays on top of every button (it moves them), also of the ones made later
            if (::settingsView.isInitialized) settingsView.bringToFront()
        }
    }

    /** While playing, a button whose object has opacity 0 is hidden (the game script shows "Drive" and "Seat" only next to a car). */
    private fun updateButtonVisibility() {
        val bs = scene.objects.filter { o -> o.shape == Shape.BUTTON }
        for (i in 0 until minOf(bs.size, buttonViews.size)) {
            val v = buttonViews[i]
            val show = bs[i].opacity > 0.05f || GameSettings.layoutMode      // while you move the buttons, all of them show
            if (show && v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
            if (!show && v.visibility != View.GONE) { v.reset(); v.visibility = View.GONE }
        }
    }

    /** Reads the on-screen buttons. A button named "Jump" also feeds input.jump / input.jumpPressed. */
    /** Puts the player's second buttons ("X+") into the scene, or takes them out. Any button can have one. */
    private fun syncExtraButtons() {
        for (copy in scene.objects.filter { it.shape == Shape.BUTTON && it.name.endsWith("+") })
            if (copy.name.removeSuffix("+") !in GameSettings.extras) scene.objects.remove(copy)
        for (base in GameSettings.extras) {
            val from = scene.objects.firstOrNull { it.shape == Shape.BUTTON && it.name == base } ?: continue
            val copy = scene.objects.firstOrNull { it.shape == Shape.BUTTON && it.name == "$base+" }
                ?: scene.addButton()?.also {
                    it.name = "$base+"
                    it.x = if (from.x > 20f) from.x - 14f else from.x + 14f
                    it.y = (from.y - 14f).coerceAtLeast(6f)
                    it.sx = from.sx
                } ?: continue
            copy.opacity = from.opacity      // hidden when the script hides the first one
        }
    }

    private fun readButtons() {
        syncExtraButtons()
        val bs = scene.objects.filter { o -> o.shape == Shape.BUTTON }
        val held = HashMap<String, Boolean>()
        val pressed = HashMap<String, Boolean>()
        var j = false
        var jp = false
        ensureButtonViews(bs.size)
        for ((i, b) in bs.withIndex()) {
            val v = buttonViews[i]
            val down = v.pressedNow
            val press = v.consumePress()
            if (press && b.name.equals("Settings", true)) settingsView.openPanel()      // the settings button of the scene
            val real = b.name.removeSuffix("+")      // a second button does what the first one does
            held[real] = down || held[real] == true
            pressed[real] = press || pressed[real] == true
            if (real.startsWith("jump", true)) { j = j || down; jp = jp || press }
            if (b.name == "Run") {
                v.highlight = joystick.overRun      // the button lights up while the thumb is over it
                // tell the stick where RUN is, so a thumb dragged into it starts auto-run
                if (v.visibility == View.VISIBLE && v.width > 0) {
                    val l = IntArray(2)
                    v.getLocationInWindow(l)
                    joystick.runRect = android.graphics.RectF(l[0].toFloat(), l[1].toFloat(), (l[0] + v.width).toFloat(), (l[1] + v.height).toFloat())
                } else joystick.runRect = null
            }
        }
        btnJump = j
        btnJumpPressed = jp
        btnHeld = held
        btnPressed = pressed
    }

    private fun appendLog(msg: String) {
        logLines.add(msg)
        while (logLines.size > 5) logLines.removeAt(0)
        showLog()
    }

    private fun showLog() {
        consoleView.text = logLines.joinToString("\n")
        consoleView.visibility = if (logLines.isEmpty() || logMode >= 1) View.GONE else View.VISIBLE
        info.visibility = if (logMode >= 2) View.GONE else View.VISIBLE
    }

    private fun logLabel(): String = when (logMode) { 0 -> "Log: All"; 1 -> "Log: Info"; else -> "Log: Off" }

    /** The green log lines and the grey info line cover the screen while you play: tap to hide the log, then the info line too. */
    private fun cycleLog() {
        logMode = (logMode + 1) % 3
        getSharedPreferences("layout", MODE_PRIVATE).edit().putInt("logMode", logMode).apply()
        logButton.text = logLabel()
        showLog()
    }

    /** One log line about Android accessibility features: their touch filters can cancel two-finger touches. */
    private fun reportAccessibility() {
        try {
            val am = getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
            val list = am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            val names = StringBuilder()
            for (s in list) { if (names.isNotEmpty()) names.append(", "); names.append(s.id) }
            appendLog("Accessibility: " + (if (list.isEmpty()) "no service on" else names.toString()) +
                (if (am.isTouchExplorationEnabled) " | touch exploration ON" else ""))
            if (list.isNotEmpty()) appendLog("Tip: accessibility services (auto clickers, assistant menu) can cancel your touches. Turn them off in Settings > Accessibility while playing.")
        } catch (e: Exception) {
            appendLog("Accessibility check failed: " + e.message)
        }
    }

    private fun togglePlay() { if (playing) stopPlay() else startPlay() }

    private fun startPlay() {
        clearFieldFocus()
        zoomBar.visibility = View.GONE
        snaps = scene.objects.map {
            Snap(it, floatArrayOf(it.x, it.y, it.z, it.rx, it.ry, it.rz, it.sx, it.sy, it.sz,
                it.color[0], it.color[1], it.color[2], it.collider.toFloat(),
                it.opacity, it.emit, if (it.shadow) 1f else 0f))
        }
        logLines.clear(); showLog()
        playing = true
        editor.playing = true
        crossEnabled = null
        settingsView.visibility = View.VISIBLE
        ScriptEngine.readRules(scene, true) { appendLog(it) }      // the object "Game Rules" of the editor sets the starting choice of the menu
        GameSettings.botMax = scene.objects.count { it.script.contains("ENEMY" + "-SOLDIER") }
        if (GameSettings.botCount > GameSettings.botMax) GameSettings.botCount = GameSettings.botMax
        if (scene.objects.any { it.shape == Shape.BUTTON && it.name.equals("Settings", true) }) settingsView.openMode()      // the game menu at the start
        reportAccessibility()
        joystick.reset()
        buttonViews.forEach { it.reset() }
        playButton.text = "Stop"
        toolbarShowTab(1)
        playButton.setBackgroundColor(0xFFC0392B.toInt())
        try {
            val eng = ScriptEngine(scene) { appendLog(it) }
            engine = eng
            stopPreview()
            val au = Audio { soundsDir() }
            au.start()
            audio = au
            eng.audio = au
            eng.start()
        } catch (e: Throwable) {
            appendLog("Script error: " + e.message)
        }
        sensorInit = false
        val sm = getSystemService(SENSOR_SERVICE) as SensorManager
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        lastFrame = 0L
        Choreographer.getInstance().postFrameCallback(frameCb)
        updateInfo()
    }

    private fun stopPlay() {
        if (!playing) return
        playing = false
        editor.playing = false
        settingsView.closeAll()
        settingsView.visibility = View.GONE
        Lan.leave()      // the game stops: leave the multiplayer game
        crosshair.visibility = View.GONE
        zoomBar.visibility = View.VISIBLE
        joystick.reset()
        buttonViews.forEach { it.reset() }
        bagView.visibility = View.GONE
        if (editor.renderer.fpMode) setFirstPerson(false)
        editor.renderer.tpFollow = null
        editor.renderer.tpDist = 3.6f
        editor.renderer.fov = 50f
        camTargetName = "Player"
        Choreographer.getInstance().removeFrameCallback(frameCb)
        engine = null
        scene.objects.removeAll { it.shape == Shape.BUTTON && it.name.endsWith("+") }
        adTestButton?.visibility = View.GONE
        audio?.release()
        audio = null
        for (o in scene.objects) { o.swing = 0f; o.hud = false }
        for (s in snaps) {
            val o = s.o; val v = s.v
            o.x = v[0]; o.y = v[1]; o.z = v[2]
            o.rx = v[3]; o.ry = v[4]; o.rz = v[5]
            o.sx = v[6]; o.sy = v[7]; o.sz = v[8]
            o.color = floatArrayOf(v[9], v[10], v[11])
            o.collider = v[12].toInt()
            o.opacity = v[13]; o.emit = v[14]; o.shadow = v[15] > 0.5f
        }
        val orig = snaps.map { it.o }
        if (scene.objects.toList() != orig) {
            scene.objects.clear()
            scene.objects.addAll(orig)
        }
        val sel = scene.selected
        if (sel != null && sel !in orig) scene.selected = null
        (getSystemService(SENSOR_SERVICE) as SensorManager).unregisterListener(this)
        playButton.text = "Play"
        playButton.setBackgroundColor(0xFF2E8B57.toInt())
        editor.refresh()
    }

    // ---------- Script panel ----------

    /** Finds the next (or the previous) place in this object's script that has the typed text; it wraps round. */
    private fun findInScript(forward: Boolean) {
        val q = scriptFind.text.toString()
        if (q.isEmpty()) { toast("Type what to find"); return }
        if (!scriptField.isEnabled) { toast("Select an object first"); return }
        val low = scriptField.text.toString().lowercase()
        val lq = q.lowercase()
        var count = 0
        var k = low.indexOf(lq)
        while (k >= 0) { count++; k = low.indexOf(lq, k + 1) }
        if (count == 0) { toast("Not found in this script"); return }
        val ss = scriptField.selectionStart.coerceAtLeast(0)
        val se = scriptField.selectionEnd.coerceAtLeast(0)
        var i = if (forward) low.indexOf(lq, if (se > ss) ss + 1 else se) else low.lastIndexOf(lq, ss - 1)
        if (i < 0) i = if (forward) low.indexOf(lq) else low.lastIndexOf(lq)
        scriptField.requestFocus()
        scriptField.setSelection(i, i + lq.length)
        try { scriptField.bringPointIntoView(i) } catch (e: Throwable) { }
        var n = 0
        k = low.indexOf(lq)
        while (k in 0..i) { n++; k = low.indexOf(lq, k + 1) }
        toast(n.toString() + " of " + count)
    }

    /** Lists every object whose script has the typed text; tap one to select it. */
    private fun findInAllScripts() {
        val q = scriptFind.text.toString().trim()
        if (q.isEmpty()) { toast("Type what to find"); return }
        val hits = scene.objects.filter { it.script.contains(q, ignoreCase = true) }
        if (hits.isEmpty()) { toast("No script has that text"); return }
        AlertDialog.Builder(this)
            .setTitle(hits.size.toString() + " objects have \"" + q + "\" in their script")
            .setItems(hits.map { it.name }.toTypedArray()) { _, i ->
                clearFieldFocus()
                scene.selected = hits[i]
                editor.refresh()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun buildScript() {
        scriptField = object : EditText(this@MainActivity) {
            override fun onSelectionChanged(selStart: Int, selEnd: Int) {
                super.onSelectionChanged(selStart, selEnd)
                refreshSuggest()
            }
        }.apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(0xFF1E1E1E.toInt())
            textSize = 12f
            typeface = Typeface.MONOSPACE
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(-1, dp(170))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (!settingScript) scene.selected?.script = s?.toString() ?: ""
                    refreshSuggest()
                }
            })
        }
        suggestRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        suggestScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(0xFF262626.toInt())
            layoutParams = LinearLayout.LayoutParams(-1, dp(44))
            addView(suggestRow)
        }
        val help = TextView(this).apply {
            text = "Lua. Define start() and update(dt).\n" +
                "self.x .y .z .rx .ry .rz .sx .sy .sz .r .g .b | find(\"Name\") | spawn(\"cube\", x, y, z) | destroy(obj) | time, dt\n" +
                "input.touching .x .y (0-1) | input.tiltX .tiltY .moveX .moveZ (tilt) | input.joyX .joyY .joyMoveX .joyMoveZ .joyActive | input.jump .jumpPressed | log(...)\n" +
                "oncollide(other) | self.grounded | self.collider (0 off, 1 solid, 2 trigger) | world.gravity .fog .ambient .timeScale\n" +
                "camera.firstPerson .target .yaw .pitch | input.joyTap (quick tap on the joystick) | input.buttons[\"Name\"] .buttonsPressed[\"Name\"]"
            textSize = 11f
            setTextColor(0xFFAAAAAA.toInt())
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        scriptFind = EditText(this).apply {
            styleField(this)
            hint = "Find in script"
            setHintTextColor(0xFF888888.toInt())
            layoutParams = LinearLayout.LayoutParams(0, -2, 3f).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }
            setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_DONE) { findInScript(true); true } else false }
        }
        scriptView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(scriptFind)
                addView(btn("<") { findInScript(false) })
                addView(btn(">") { findInScript(true) })
                addView(btn("All") { findInAllScripts() })
            })
            addView(help)
            addView(scriptField)
            addView(suggestScroll)
            addView(row(
                btn("Spin") { setScript(scriptTemplate) },
                btn("Tilt") { setScript(tiltTemplate) },
                btn("Spawn") { setScript(spawnTemplate) },
                btn("Clear") { setScript("") }
            ))
        }
    }

    /** Fills the suggestion bar under the script box with what could be typed at the cursor. */
    private fun refreshSuggest() {
        val row = suggestRow ?: return
        row.removeAllViews()
        suggestScroll?.scrollTo(0, 0)
        if (!scriptField.isEnabled || scriptField.selectionStart != scriptField.selectionEnd) return
        val text = scriptField.text.toString()
        val res = Autocomplete.compute(
            text, scriptField.selectionStart,
            { scene.objects.filter { !it.shape.isScreen }.map { it.name }.filter { it.isNotBlank() } },
            { scene.objects.filter { it.shape == Shape.BUTTON }.map { it.name }.filter { it.isNotBlank() } },
            { soundFiles().map { it.name } }
        ) ?: return
        for (item in res.items) {
            val b = Button(this).apply {
                this.text = item.label
                setAllCaps(false)
                textSize = 12f
                typeface = Typeface.MONOSPACE
                setTextColor(Color.WHITE)
                setBackgroundColor(0xFF2D4F7C.toInt())
                minWidth = 0; minHeight = 0
                isFocusable = false
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LinearLayout.LayoutParams(-2, -1).also { it.setMargins(dp(3), dp(4), dp(3), dp(4)) }
                setOnClickListener {
                    val ed = scriptField.text
                    val st = res.start.coerceIn(0, ed.length)
                    val en = scriptField.selectionStart.coerceIn(st, ed.length)
                    ed.replace(st, en, item.insert)
                    scriptField.setSelection((st + item.insert.length - item.back).coerceIn(0, scriptField.text.length))
                }
            }
            row.addView(b)
        }
    }

    private fun setScript(src: String) {
        val o = scene.selected
        if (o == null) { toast("Select an object first"); return }
        o.script = src
        settingScript = true
        scriptField.setText(src)
        settingScript = false
        updateInfo()
    }

    private fun refreshScript() {
        val o = scene.selected
        scriptField.isEnabled = o != null
        scriptField.hint = if (o == null) "Select an object to edit its script" else "-- Lua script for " + o.name
        val want = o?.script ?: ""
        if (!scriptField.hasFocus() && scriptField.text.toString() != want) {
            settingScript = true
            scriptField.setText(want)
            settingScript = false
        }
    }

    // ---------- Material ----------

    private fun matTarget(): SceneObject? {
        val o = scene.selected ?: return null
        return if (o.shape.isScreen || o.shape.isLight || o.shape == Shape.SETTINGS || o.shape == Shape.CAMERA) null else o
    }

    private fun buildMaterial() {
        matLabels = Array(4) {
            TextView(this).apply {
                textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
            }
        }
        matSliders = Array(4) { i ->
            SeekBar(this).apply {
                max = 100
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) applyMat(i, p)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
        }
        presetBtn = btn("Preset...") { showPresetMenu() }
        photoBtn = btn("Photo: none") { showPhotoMenu() }
        patternBtn = btn("Pattern: None") {
            val o = matTarget()
            if (o != null) { o.pattern = (o.pattern + 1) % 8; editor.refresh() }
        }
        val boxLook = vbox().apply { addView(row(presetBtn, patternBtn, photoBtn)) }
        val boxShine = vbox().apply {
            for (i in 0..2) { addView(matLabels[i]); addView(matSliders[i]) }
        }
        val boxOpacity = vbox().apply {
            addView(matLabels[3])
            addView(matSliders[3])
            // fine control: the slider is touchy, these change opacity by an exact amount
            addView(row(
                btn("-10%") { nudgeOpacity(-0.1f) },
                btn("-1%") { nudgeOpacity(-0.01f) },
                btn("+1%") { nudgeOpacity(0.01f) },
                btn("+10%") { nudgeOpacity(0.1f) },
                btn("Solid") { nudgeOpacity(1f) }
            ))
        }
        materialView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(6), dp(4), dp(6), dp(4))
            addView(tabbedBoxes(listOf("Look", "Shine", "Opacity"), listOf(boxLook, boxShine, boxOpacity)))
            addView(boxLook); addView(boxShine); addView(boxOpacity)
        }
    }

    private fun nudgeOpacity(d: Float) {
        val o = matTarget() ?: return
        o.opacity = (Math.round((o.opacity + d) * 100f) / 100f).coerceIn(0.02f, 1f)
        editor.refresh()
    }

    private fun applyMat(i: Int, p: Int) {
        val o = matTarget() ?: return
        when (i) {
            0 -> o.spec = p / 100f
            1 -> o.gloss = p / 100f
            2 -> o.emit = p / 100f
            3 -> o.opacity = (p / 100f).coerceAtLeast(0.02f)
        }
        editor.refresh()
    }

    private fun showPresetMenu() {
        val o = matTarget()
        if (o == null) { toast("Select a cube, pyramid, sphere or model first"); return }
        val pm = PopupMenu(this, presetBtn)
        listOf("Plastic", "Rubber (matte)", "Metal", "Glass", "Glow", "Ghost", "Checker", "Stripes")
            .forEachIndexed { i, t -> pm.menu.add(0, i, i, t) }
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                0 -> { o.spec = 0.5f; o.gloss = 0.5f; o.emit = 0f; o.opacity = 1f; o.pattern = 0 }
                1 -> { o.spec = 0f; o.gloss = 0.1f; o.emit = 0f; o.opacity = 1f; o.pattern = 0 }
                2 -> { o.spec = 1f; o.gloss = 0.85f; o.emit = 0f; o.opacity = 1f; o.pattern = 0 }
                3 -> { o.spec = 1f; o.gloss = 0.9f; o.emit = 0f; o.opacity = 0.35f; o.pattern = 0 }
                4 -> { o.spec = 0.2f; o.gloss = 0.3f; o.emit = 0.8f; o.opacity = 1f; o.pattern = 0 }
                5 -> { o.spec = 0f; o.gloss = 0.3f; o.emit = 0f; o.opacity = 0.45f; o.pattern = 0 }
                6 -> o.pattern = 1
                7 -> o.pattern = 2
            }
            editor.refresh()
            true
        }
        pm.show()
    }

    private fun refreshMaterial() {
        val o = matTarget()
        for (sb in matSliders) sb.isEnabled = o != null
        presetBtn.isEnabled = o != null
        patternBtn.isEnabled = o != null
        photoBtn.isEnabled = o != null
        if (o == null) {
            for (l in matLabels) l.text = "Select a cube, pyramid, sphere or model to edit its material"
            for (i in 1..3) matLabels[i].text = ""
            patternBtn.text = "Pattern: -"
            photoBtn.text = "Photo: -"
            return
        }
        matLabels[0].text = String.format(Locale.US, "Shininess   %.2f", o.spec)
        matLabels[1].text = String.format(Locale.US, "Gloss (tight highlight)   %.2f", o.gloss)
        matLabels[2].text = String.format(Locale.US, "Glow (lights itself)   %.2f", o.emit)
        val pct = Math.round(o.opacity * 100f)
        matLabels[3].text = String.format(Locale.US, "Opacity   %d%% visible,  %d%% see-through", pct, 100 - pct)
        val vals = floatArrayOf(o.spec, o.gloss, o.emit, o.opacity)
        for (i in 0..3) if (!matSliders[i].isPressed) matSliders[i].progress = (vals[i] * 100f).toInt().coerceIn(0, 100)
        patternBtn.text = "Pattern: " + arrayOf("None", "Checker", "Stripes", "Brick", "Planks", "Roof tiles", "Plaster", "Concrete")[o.pattern.coerceIn(0, 7)]
        photoBtn.text = "Photo: " + (if (o.photo.isEmpty()) "none" else "on")
    }

    // ---------- Hierarchy ----------

    private var hierFilter = ""

    private fun buildHierarchy() {
        hierList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            addView(hierList)
            layoutParams = LinearLayout.LayoutParams(-1, dp(220))
        }
        val search = EditText(this).apply {
            styleField(this)
            hint = "Search objects by name"
            setHintTextColor(0xFF888888.toInt())
            layoutParams = LinearLayout.LayoutParams(0, -2, 4f).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    hierFilter = s?.toString() ?: ""
                    rebuildHierarchy()
                }
            })
        }
        hierarchyView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(row(
                btn("Copy", true) { scene.duplicate(); editor.refresh() },
                btn("Delete", true) { scene.removeSelected(); editor.refresh() },
                btn("Clear", true) { scene.objects.clear(); scene.selected = null; editor.refresh() }
            ))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(search)
                addView(btn("X") { search.setText("") })
            })
            addView(scroll)
        }
    }

    private fun rebuildHierarchy() {
        hierList.removeAllViews()
        fun addRow(o: SceneObject, depth: Int) {
            val sel = o === scene.selected
            hierList.addView(TextView(this).apply {
                text = (if (sel) "▶ " else "    ") + "    ".repeat(depth) + (if (depth > 0) "└ " else "") + o.name +
                    (if (o.script.isNotBlank()) "  {lua}" else "") +
                    (if (o.shape.isScreen) "  [screen]" else "") +
                    (if (o.shape.isLight) "  [light]" else "") +
                    (if (o.shape == Shape.SETTINGS) "  [settings]" else "") +
                    (if (o.shape == Shape.CAMERA) "  [camera]" else "") +
                    (if (o.shape == Shape.TERRAIN) "  [terrain]" else "") +
                    (if (o.shape == Shape.BONE) "  [bone]" else "") +
                    (if (o.shape == Shape.WATER) "  [water]" else "") +
                    (if (o.shape == Shape.TREE) "  [tree]" else "") +
                    (if (o.shape == Shape.GRASS) "  [grass]" else "") +
                    (if (o.shape.isEmitter) "  [" + o.shape.label.lowercase() + "]" else "")
                textSize = 14f
                setTextColor(if (sel) 0xFF7FB0FF.toInt() else Color.WHITE)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener { clearFieldFocus(); scene.selected = o; editor.refresh() }
            })
        }
        val f = hierFilter.trim().lowercase()
        if (f.isNotEmpty()) {
            // searching: a flat list of every object whose name has the text
            val hits = scene.objects.filter { it.shape != Shape.SETTINGS && it.name.lowercase().contains(f) }
            hierList.addView(TextView(this).apply {
                text = hits.size.toString() + " found"
                textSize = 12f
                setTextColor(0xFF999999.toInt())
                setPadding(dp(10), dp(6), dp(10), dp(2))
            })
            for (o in hits) addRow(o, 0)
        } else {
            // attached objects are listed under their bone
            val order = ArrayList<Pair<SceneObject, Int>>()
            fun walk(o: SceneObject, depth: Int) {
                if (depth > 16) return
                order.add(Pair(o, depth))
                if (o.uid != 0) for (c in scene.objects) if (c.parentId == o.uid && c !== o) walk(c, depth + 1)
            }
            for (o in scene.objects) if (o.shape != Shape.SETTINGS && Rig.find(scene, o.parentId) == null) walk(o, 0)
            for ((o, depth) in order) addRow(o, depth)
        }
        lastCount = scene.objects.size
        lastSel = scene.selected
    }

    // ---------- Inspector ----------

    private fun styleField(e: EditText) {
        e.setSingleLine()
        e.textSize = 13f
        e.setTextColor(Color.WHITE)
        e.setBackgroundColor(0xFF2A2A2A.toInt())
        e.setPadding(dp(6), dp(6), dp(6), dp(6))
        e.imeOptions = EditorInfo.IME_ACTION_DONE
    }

    private fun makeField(i: Int) = EditText(this).apply {
        styleField(this)
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }
        setOnFocusChangeListener { _, has -> if (!has) applyField(i) }
        setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_DONE) applyField(i); false }
        fields.add(this)
    }

    private fun fieldRow(label: String, start: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(TextView(this@MainActivity).apply {
            text = label; textSize = 12f; setTextColor(0xFFAAAAAA.toInt())
            layoutParams = LinearLayout.LayoutParams(dp(58), -2)
            rowLabels.add(this)
        })
        for (k in 0 until 3) addView(makeField(start + k))
    }

    private fun swatchRow(colors: IntArray, onPick: ((Int) -> Unit)? = null) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        for (c in colors) addView(View(this@MainActivity).apply {
            setBackgroundColor(c)
            layoutParams = LinearLayout.LayoutParams(0, dp(28), 1f).also { it.setMargins(dp(2), dp(6), dp(2), dp(2)) }
            setOnClickListener {
                if (onPick != null) { onPick(c); return@setOnClickListener }
                scene.selected?.let { o ->
                    o.color = floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
                    editor.refresh()
                }
            }
        })
    }

    private fun buildInspector() {
        nameField = EditText(this).apply {
            styleField(this)
            hint = "Name"
            setOnFocusChangeListener { _, has -> if (!has) applyName() }
            setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_DONE) applyName(); false }
        }
        val catTransform = vbox()
        val catColour = vbox()
        val catObject = vbox()
        val catExtra = vbox()
        inspectorView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(6), dp(4), dp(6), dp(4))
            inspTabRow = tabbedBoxes(listOf("Transform", "Colour", "Object", "Extra"), listOf(catTransform, catColour, catObject, catExtra))
            addView(inspTabRow)
            addView(catTransform); addView(catColour); addView(catObject); addView(catExtra)
            catTransform.addView(nameField)
            catTransform.addView(fieldRow("Pos", 0))
            catTransform.addView(fieldRow("Rot", 3))
            catTransform.addView(fieldRow("Scale", 6))
            objSwatches = swatchRow(swatchColors)
            catColour.addView(objSwatches)
            skyRow = swatchRow(skyColors)
            skyRow.visibility = View.GONE
            catColour.addView(skyRow)
            skyLabels = Array(3) {
                TextView(this@MainActivity).apply {
                    textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(4), dp(4), 0)
                }
            }
            val sliderTints = intArrayOf(0xFFE65A4D.toInt(), 0xFF4DB373.toInt(), 0xFF4D8CE6.toInt())
            skySliders = Array(3) { i ->
                SeekBar(this@MainActivity).apply {
                    max = 100
                    progressTintList = ColorStateList.valueOf(sliderTints[i])
                    thumbTintList = ColorStateList.valueOf(sliderTints[i])
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (fromUser) applySky(i, p)
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                }
            }
            skyPreview = View(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(-1, dp(18)).also { it.setMargins(dp(4), dp(6), dp(4), dp(2)) }
            }
            skyPhotoBtn = btn("Sky photo: none") { showSkyPhotoMenu() }
            skyModeBtn = btn("Mapping: Panorama") {
                val s = scene.selected
                if (s != null && s.shape == Shape.SETTINGS) {
                    s.pattern = if (s.pattern == 1) 0 else 1
                    editor.refresh()
                }
            }
            skyPanel = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                addView(TextView(this@MainActivity).apply {
                    text = "Sky colour - mix any colour"
                    textSize = 12f; setTextColor(0xFFAAAAAA.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
                })
                addView(skyPreview)
                addView(row(skyPhotoBtn, skyModeBtn))
                for (i in 0..2) { addView(skyLabels[i]); addView(skySliders[i]) }
            }
            catColour.addView(skyPanel)
            settingsHint = TextView(this@MainActivity).apply {
                text = "Settings: World = gravity, fog distance (0 = off), ambient 0-1.  Snap/Shd/Gnd = grid snap (0 = off), shadow strength 0-1 (0 = off), ground height for shadows.  Last row = time scale, show grid (1/0), collisions on (1/0).  Swatches = sky colour."
                textSize = 11f
                setTextColor(0xFFAAAAAA.toInt())
                setPadding(dp(4), dp(4), dp(4), dp(2))
                visibility = View.GONE
            }
            catTransform.addView(settingsHint)
            colliderBtn = Button(this@MainActivity).apply {
                text = "Collider: Off"
                textSize = 12f
                setTextColor(Color.WHITE)
                setBackgroundColor(0xFF444444.toInt())
                minWidth = 0; minHeight = 0
                setPadding(dp(6), dp(8), dp(6), dp(8))
                layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.setMargins(dp(2), dp(4), dp(2), dp(2)) }
                setOnClickListener {
                    val o = scene.selected
                    if (o != null && !o.shape.isScreen && !o.shape.isLight && o.shape != Shape.SETTINGS && o.shape != Shape.CAMERA) {
                        o.collider = (o.collider + 1) % 3
                        editor.refresh()
                    }
                }
            }
            catObject.addView(colliderBtn)
            shadowBtn = Button(this@MainActivity).apply {
                text = "Casts shadow: On"
                textSize = 12f
                setTextColor(Color.WHITE)
                setBackgroundColor(0xFF444444.toInt())
                minWidth = 0; minHeight = 0
                setPadding(dp(6), dp(8), dp(6), dp(8))
                layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }
                setOnClickListener {
                    val o = scene.selected
                    if (o != null && !o.shape.isScreen && !o.shape.isLight && o.shape != Shape.SETTINGS && o.shape != Shape.CAMERA) {
                        o.shadow = !o.shadow
                        editor.refresh()
                    }
                }
            }
            catObject.addView(shadowBtn)
            attachBtn = btn("Attach to: none") { showAttachMenu() }
            catObject.addView(attachBtn)
            treeTypeBtn = btn("Tree type: Round") {
                val t = scene.selected
                if (t != null && t.shape == Shape.TREE) { t.pattern = if (t.pattern == 1) 0 else 1; editor.refresh() }
            }
            treeTypeBtn.visibility = View.GONE
            catObject.addView(treeTypeBtn)
            grassLabel = TextView(this@MainActivity).apply {
                textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
            }
            grassSlider = SeekBar(this@MainActivity).apply {
                max = 100
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        val g = scene.selected
                        if (fromUser && g != null && g.shape == Shape.GRASS) { g.rx = 0.2f + p * 0.028f; editor.refresh() }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            grassPanel = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                addView(row(btn("Reshuffle blades") {
                    val g = scene.selected
                    if (g != null && g.shape == Shape.GRASS) { g.hVersion++; editor.refresh() }
                }))
                addView(grassLabel)
                addView(grassSlider)
            }
            catExtra.addView(grassPanel)
            labelA = TextView(this@MainActivity).apply {
                textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
            }
            labelB = TextView(this@MainActivity).apply {
                textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
            }
            sliderA = makeSlider(0)
            sliderB = makeSlider(1)
            labelC = TextView(this@MainActivity).apply {
                textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
            }
            sliderC = makeSlider(2)
            lightPanel = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                addView(labelA)
                addView(sliderA)
                addView(labelB)
                addView(sliderB)
                addView(labelC)
                addView(sliderC)
            }
            catExtra.addView(lightPanel)
            shLabels = Array(3) {
                TextView(this@MainActivity).apply {
                    textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
                }
            }
            shSliders = Array(3) { i ->
                SeekBar(this@MainActivity).apply {
                    max = 100
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (fromUser) applyShadow(i, p)
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                }
            }
            val tintLabel = TextView(this@MainActivity).apply {
                text = "Shadow colour"
                textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
            }
            gridSizeField = EditText(this@MainActivity).apply {
                setTextColor(Color.WHITE)
                setHintTextColor(0xFF888888.toInt())
                hint = "Grid size, e.g. 100"
                textSize = 14f
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                setSingleLine(true)
                setBackgroundColor(0xFF2D2D2D.toInt())
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setOnEditorActionListener { _, _, _ -> applyGridSize(gridSizeField.text.toString().trim().toIntOrNull()); true }
            }
            shadowPanel = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                addView(TextView(this@MainActivity).apply {
                    text = "Grid size (the floor grid in the editor)"
                    textSize = 12f; setTextColor(Color.WHITE); setPadding(dp(4), dp(4), dp(4), dp(0))
                })
                addView(row(
                    btn("50") { applyGridSize(50) },
                    btn("200") { applyGridSize(200) },
                    btn("500") { applyGridSize(500) },
                    btn("1000") { applyGridSize(1000) },
                    btn("2000") { applyGridSize(2000) }
                ))
                addView(row(gridSizeField, btn("Set grid") { applyGridSize(gridSizeField.text.toString().trim().toIntOrNull()) }))
                addView(row(
                    btn("Hard black") {
                        val s = scene.selected
                        if (s != null && s.shape == Shape.SETTINGS) {
                            s.ry = 1f; s.soft = 0f; s.tint = floatArrayOf(0f, 0f, 0f)
                            editor.refresh()
                        }
                    },
                    btn("Soft") {
                        val s = scene.selected
                        if (s != null && s.shape == Shape.SETTINGS) {
                            s.ry = 0.5f; s.soft = 0.5f; s.tint = floatArrayOf(0f, 0f, 0f)
                            editor.refresh()
                        }
                    }
                ))
                addView(shLabels[0]); addView(shSliders[0])
                addView(shLabels[1]); addView(shSliders[1])
                addView(shLabels[2]); addView(shSliders[2])
                addView(tintLabel)
                addView(swatchRow(tintColors) { c ->
                    val st = scene.selected
                    if (st != null && st.shape == Shape.SETTINGS) {
                        st.tint = floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
                        editor.refresh()
                    }
                })
            }
            catExtra.addView(shadowPanel)
            windLabels = Array(3) {
                TextView(this@MainActivity).apply {
                    textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
                }
            }
            windSliders = Array(3) { i ->
                SeekBar(this@MainActivity).apply {
                    max = 100
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (fromUser) applyWind(i, p)
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                }
            }
            windPanel = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                addView(windLabels[0]); addView(windSliders[0])
                addView(windLabels[1]); addView(windSliders[1])
                addView(windLabels[2]); addView(windSliders[2])
            }
            catExtra.addView(windPanel)
            waveLabels = Array(3) {
                TextView(this@MainActivity).apply {
                    textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
                }
            }
            waveSliders = Array(3) { i ->
                SeekBar(this@MainActivity).apply {
                    max = 100
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (fromUser) applyWave(i, p)
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                }
            }
            wavePanel = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                addView(waveLabels[0]); addView(waveSliders[0])
                addView(waveLabels[1]); addView(waveSliders[1])
                addView(waveLabels[2]); addView(waveSliders[2])
            }
            catExtra.addView(wavePanel)
            sculptBtn = btn("Sculpt: Off") { editor.sculpt = (editor.sculpt + 1) % 5; editor.refresh() }
            brushLabels = Array(2) {
                TextView(this@MainActivity).apply {
                    textSize = 12f; setTextColor(0xFFDDDDDD.toInt()); setPadding(dp(4), dp(6), dp(4), 0)
                }
            }
            brushSliders = Array(2) { i ->
                SeekBar(this@MainActivity).apply {
                    max = 100
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (!fromUser) return
                            if (i == 0) editor.brushRadius = 1f + p * 0.09f else editor.brushStrength = (p / 100f).coerceAtLeast(0.05f)
                            editor.refresh()
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                }
            }
            terrainPanel = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                addView(TextView(this@MainActivity).apply {
                    text = "Terrain: turn Sculpt on, then drag over the hills. Turn it off to orbit again. Size W/H/D sets width, tallest height and depth."
                    textSize = 11f; setTextColor(0xFFAAAAAA.toInt()); setPadding(dp(4), dp(4), dp(4), dp(2))
                })
                addView(TextView(this@MainActivity).apply {
                    text = "Map size (width and depth)"
                    textSize = 12f; setTextColor(Color.WHITE); setPadding(dp(4), dp(4), dp(4), dp(0))
                })
                addView(row(
                    btn("24", true) { setMapSize(24f) },
                    btn("100", true) { setMapSize(100f) },
                    btn("400", true) { setMapSize(400f) },
                    btn("1000", true) { setMapSize(1000f) },
                    btn("2000", true) { setMapSize(2000f) }
                ))
                mapSizeField = EditText(this@MainActivity).apply {
                    setTextColor(Color.WHITE)
                    setHintTextColor(0xFF888888.toInt())
                    hint = "Type a size, e.g. 150"
                    textSize = 14f
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                    imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                    setSingleLine(true)
                    setBackgroundColor(0xFF2D2D2D.toInt())
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    setOnEditorActionListener { _, _, _ -> applyTypedMapSize(); true }
                }
                addView(row(mapSizeField, btn("Set size", true) { applyTypedMapSize() }))
                addView(row(
                    sculptBtn,
                    btn("New hills") { regenTerrain(false) },
                    btn("Flat") { regenTerrain(true) }
                ))
                addView(row(
                    btn("Plant trees") { plantTrees() },
                    btn("Plant grass") { plantGrass() }
                ))
                addView(brushLabels[0]); addView(brushSliders[0])
                addView(brushLabels[1]); addView(brushSliders[1])
            }
            catExtra.addView(terrainPanel)
        }
    }

    private fun makeSlider(which: Int) = SeekBar(this).apply {
        max = 100
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) applySlider(which, p)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
    }

    /** Light sliders: 0 = brightness (0-5). 1 = distance 1-100 for a point light, or ambient 0-1 for the sun. */
    private fun applySlider(which: Int, p: Int) {
        val o = scene.selected ?: return
        if (!o.shape.isLight) return
        if (which == 2) { if (o.shape == Shape.LIGHT) o.cone = if (p == 0) 0f else 8f + (p - 1) * 0.72f }
        else if (which == 0) o.sx = p / 20f
        else if (o.shape == Shape.SUN) o.sy = p / 100f
        else o.sy = (1f + p).coerceAtMost(100f)
        editor.refresh()
    }

    /** Settings shadow sliders: 0 = strength, 1 = softness, 2 = ground height (-5 to 10). */
    private fun applyWave(i: Int, p: Int) {
        val o = scene.selected ?: return
        if (o.shape != Shape.WATER) return
        when (i) {
            0 -> o.sy = p / 100f * 1.5f
            1 -> o.rx = p / 100f * 4f
            2 -> o.ry = p * 3.6f
        }
        editor.refresh()
    }

    private fun applyWind(i: Int, p: Int) {
        val o = scene.selected ?: return
        if (o.shape != Shape.SETTINGS) return
        if (i == 0) o.wind = p / 100f else if (i == 1) o.windDir = p * 3.6f else o.viewDist = 50f + p * 14.5f
        editor.refresh()
        ensureWaterLoop()
    }

    private fun applyShadow(i: Int, p: Int) {
        val o = scene.selected ?: return
        if (o.shape != Shape.SETTINGS) return
        when (i) {
            0 -> o.ry = p / 100f
            1 -> o.soft = p / 100f
            2 -> o.rz = -5f + p * 0.15f
        }
        editor.refresh()
    }

    /** Sky colour sliders: 0 = red, 1 = green, 2 = blue (the Settings object's colour). */
    private fun applySky(i: Int, p: Int) {
        val o = scene.selected ?: return
        if (o.shape != Shape.SETTINGS) return
        val c = o.color.copyOf()
        c[i] = p / 100f
        o.color = c
        editor.refresh()
    }

    /** Adds a stand of trees on the selected terrain: not on peaks, not under water. */
    private fun plantTrees() {
        val t = scene.selected
        if (t == null || t.shape != Shape.TERRAIN) return
        val rnd = Random(System.nanoTime())
        val seas = scene.objects.filter { it.shape == Shape.WATER }
        var made = 0
        var tries = 0
        while (made < 14 && tries < 150) {
            tries++
            val x = t.x + (rnd.nextFloat() - 0.5f) * t.sx * 0.9f
            val z = t.z + (rnd.nextFloat() - 0.5f) * t.sz * 0.9f
            val h = TerrainGen.heightAt(t, x, z) ?: continue
            if (h > t.y + t.sy * 0.7f) continue
            if (seas.any { w -> abs(x - w.x) <= w.sx / 2f && abs(z - w.z) <= w.sz / 2f && h < w.y + 0.15f }) continue
            val tr = scene.addTree(rnd.nextInt(2))
            val k = 0.8f + rnd.nextFloat() * 0.5f
            tr.x = x; tr.z = z; tr.y = h - 0.05f
            tr.sx = 2f * k; tr.sy = 3f * k; tr.sz = 2f * k
            tr.ry = rnd.nextFloat() * 360f
            tr.shadow = false
            made++
        }
        scene.selected = t
        lastCount = -1
        editor.refresh()
        toast("Planted $made trees")
    }

    /** Covers the selected terrain with grass that follows the hills. */
    private fun plantGrass() {
        val t = scene.selected
        if (t == null || t.shape != Shape.TERRAIN) return
        val g = scene.addGrass()
        g.x = t.x; g.z = t.z; g.y = t.y; g.sx = t.sx; g.sz = t.sz
        scene.selected = t
        lastCount = -1
        editor.refresh()
        toast("Grass planted on the terrain")
    }

    /** Settings are not a scene object the user adds: this opens them (creating the hidden data on first use). */
    private fun openSettings() {
        // tapping Settings again while it is showing hides the panel
        if (panel == Panel.INSPECT && scene.selected?.shape == Shape.SETTINGS) {
            setPanel(Panel.INSPECT)
            scene.selected = null
            editor.refresh()
            return
        }
        scene.selected = scene.objects.firstOrNull { it.shape == Shape.SETTINGS } ?: scene.addSettings()
        if (panel != Panel.INSPECT) setPanel(Panel.INSPECT)
        editor.refresh()
    }

    private fun applyGridSize(size: Int?) {
        if (size == null || size <= 0) { toast("Type a number first"); return }
        gridSize = size.coerceIn(4, 2000)
        editor.renderer.gridHalf = gridSize / 2
        editor.requestRender()
        getSharedPreferences("layout", MODE_PRIVATE).edit().putInt("grid", gridSize).apply()
        gridSizeField.setText(gridSize.toString())
        clearFieldFocus()
        toast("Grid " + gridSize + " x " + gridSize)
    }

    private fun applyTypedMapSize() {
        val v = mapSizeField.text.toString().trim().toFloatOrNull()
        if (v == null || v <= 0f) { toast("Type a number first"); return }
        setMapSize(v.coerceIn(2f, 2000f))
        clearFieldFocus()
    }

    /** Sets the selected terrain's width and depth (hill height is kept). */
    private fun setMapSize(size: Float) {
        val o = scene.selected
        if (o == null || o.shape != Shape.TERRAIN) { toast("Select the terrain first"); return }
        o.sx = size
        o.sz = size
        o.hVersion++
        editor.refresh()
        toast("Map size " + size.toInt() + " x " + size.toInt())
    }

    private fun regenTerrain(flat: Boolean) {
        val o = scene.selected
        if (o == null || o.shape != Shape.TERRAIN) return
        o.heights = if (flat) TerrainGen.flat() else TerrainGen.generate(Random.nextInt(1, 100000), 0.5f)
        o.hVersion++
        editor.refresh()
    }

    private fun applyName() {
        val o = scene.selected ?: return
        val t = nameField.text.toString().trim()
        if (t.isNotEmpty() && t != o.name) { o.name = t; lastCount = -1; editor.refresh() }
    }

    /** Typed values on an attached object re-learn its offset from the bone instead of snapping back. */
    private fun applyField(i: Int) {
        val o = scene.selected ?: return
        Rig.editing = o
        try {
            applyFieldInner(i)
        } finally {
            Rig.editing = null
            Rig.rebind(scene, o)
        }
    }

    private fun applyFieldInner(i: Int) {
        val o = scene.selected ?: return
        val v = fields[i].text.toString().toFloatOrNull()
        if (v == null) { refreshInspector(); return }
        if (o.shape.isScreen) {
            when (i) {
                0 -> o.x = v.coerceIn(0f, 100f)
                1 -> o.y = v.coerceIn(0f, 100f)
                6 -> o.sx = v.coerceIn(0.4f, 2.5f)
            }
            editor.refresh()
            return
        }
        if (o.shape == Shape.CAMERA) {
            when (i) {
                0 -> o.x = v; 1 -> o.y = v; 2 -> o.z = v
                3 -> o.rx = v.coerceIn(-89f, 89f)
                4 -> o.ry = v
                6 -> o.sx = v.coerceIn(20f, 120f)
            }
            editor.refresh()
            return
        }
        if (o.shape == Shape.SETTINGS) {
            when (i) {
                0 -> o.x = v.coerceIn(0f, 100f)
                1 -> o.y = v.coerceIn(0f, 500f)
                2 -> o.z = v.coerceIn(0f, 1f)
                3 -> o.rx = v.coerceIn(0f, 10f)
                4 -> o.ry = v.coerceIn(0f, 1f)
                5 -> o.rz = v
                6 -> o.sx = v.coerceIn(0f, 5f)
                7 -> o.sy = if (v >= 0.5f) 1f else 0f
                8 -> o.sz = if (v >= 0.5f) 1f else 0f
            }
            editor.refresh()
            return
        }
        if (o.shape.isLight) {
            when (i) {
                0 -> o.x = v; 1 -> o.y = v; 2 -> o.z = v
                3 -> o.rx = v; 4 -> o.ry = v; 5 -> o.rz = v
                6 -> o.sx = v.coerceIn(0f, 5f)
                7 -> o.sy = if (o.shape == Shape.SUN) v.coerceIn(0f, 1f) else v.coerceIn(1f, 100f)
            }
            editor.refresh()
            return
        }
        val s = v.coerceAtLeast(0.01f)
        when (i) {
            0 -> o.x = v; 1 -> o.y = v; 2 -> o.z = v
            3 -> o.rx = v; 4 -> o.ry = v; 5 -> o.rz = v
            6 -> o.sx = s; 7 -> o.sy = s; 8 -> o.sz = s
        }
        editor.refresh()
    }

    private fun refreshInspector() {
        val o = scene.selected
        val joy = o?.shape?.isScreen == true
        val light = o?.shape?.isLight == true
        val sun = o?.shape == Shape.SUN
        val st = o?.shape == Shape.SETTINGS
        inspTabRow?.let { r ->
            val names = if (st) listOf("World", "Sky", "Object", "Shadow/Grid") else listOf("Transform", "Colour", "Object", "Extra")
            for (i in 0..3) (r.getChildAt(i) as? Button)?.text = names[i]
        }
        val cam = o?.shape == Shape.CAMERA
        val ter = o?.shape == Shape.TERRAIN
        val bone = o?.shape == Shape.BONE
        val water = o?.shape == Shape.WATER
        val tree = o?.shape == Shape.TREE
        val grass = o?.shape == Shape.GRASS
        val emitter = o?.shape?.isEmitter == true
        val smokeSel = o?.shape == Shape.SMOKE
        skyRow.visibility = if (st) View.VISIBLE else View.GONE
        skyPanel.visibility = if (st) View.VISIBLE else View.GONE
        objSwatches.visibility = if (st) View.GONE else View.VISIBLE
        settingsHint.visibility = if (st) View.VISIBLE else View.GONE
        colliderBtn.visibility = if (o != null && !joy && !light && !st && !cam && !bone && !water && !grass && !emitter) View.VISIBLE else View.GONE
        lightPanel.visibility = if (light) View.VISIBLE else View.GONE
        shadowPanel.visibility = if (st) View.VISIBLE else View.GONE
        if (st && !gridSizeField.hasFocus()) gridSizeField.setText(gridSize.toString())
        windPanel.visibility = if (st) View.VISIBLE else View.GONE
        wavePanel.visibility = if (water) View.VISIBLE else View.GONE
        terrainPanel.visibility = if (ter) View.VISIBLE else View.GONE
        if (ter && !mapSizeField.hasFocus()) {
            val w = scene.selected?.sx ?: 0f
            mapSizeField.setText(if (w == w.toInt().toFloat()) w.toInt().toString() else "%.1f".format(w))
        }
        shadowBtn.visibility = colliderBtn.visibility
        attachBtn.visibility = if (o != null && !joy && !st && !ter) View.VISIBLE else View.GONE
        treeTypeBtn.visibility = if (tree) View.VISIBLE else View.GONE
        grassPanel.visibility = if (grass) View.VISIBLE else View.GONE
        nameField.isEnabled = o != null
        for ((i, f) in fields.withIndex()) {
            f.isEnabled = o != null && when {
                st -> i in 0..5 || i == 6 || i == 7 || i == 8
                cam -> i in 0..4 || i == 6
                ter -> i in 0..2 || i in 6..8
                bone -> i in 0..5 || i == 7
                water -> i in 0..4 || i in 6..8
                tree -> i in 0..2 || i == 4 || i in 6..8
                grass -> i in 0..3 || i in 6..8
                emitter -> i in 0..2 || i == 6 || i == 7 || (smokeSel && i == 3)
                joy -> i == 0 || i == 1 || i == 6
                light -> i in 0..2 || i == 6 || i == 7 || (sun && (i == 3 || i == 4)) || (!sun && i in 3..5)
                else -> true
            }
        }
        rowLabels[0].text = if (joy) "Screen %" else if (st) "World" else "Pos"
        rowLabels[1].text = if (st) "Snap/Shd/Gnd" else if (cam) "Pitch/Yaw" else if (water) "Speed/Dir" else if (grass) "Density" else if (smokeSel) "Wind" else "Rot"
        rowLabels[2].text = if (joy) "Size" else if (st) "Time/Grid/Col" else if (cam) "FOV" else if (ter) "Size W/H/D" else if (bone) "Bone length" else if (water) "Size/Wave H" else if (grass) "Size/Blade H" else if (emitter) "Size/Height" else if (sun) "Power/Amb" else if (light) "Power/Rng" else "Scale"
        if (o == null) {
            if (!nameField.hasFocus()) nameField.setText("")
            for (f in fields) if (!f.hasFocus()) f.setText("")
            return
        }
        if (!nameField.hasFocus()) nameField.setText(o.name)
        shadowBtn.text = "Casts shadow: " + (if (o.shadow) "On" else "Off")
        treeTypeBtn.text = "Tree type: " + (if (o.pattern == 1) "Pine" else "Round")
        if (o.shape == Shape.GRASS) {
            grassLabel.text = String.format(Locale.US, "Grass density   %.2f   (blade height = Size/Blade H, middle)", o.rx)
            if (!grassSlider.isPressed) grassSlider.progress = ((o.rx - 0.2f) / 0.028f).toInt().coerceIn(0, 100)
        }
        attachBtn.text = "Attach to: " + (Rig.find(scene, o.parentId)?.name ?: "none")
        sculptBtn.text = "Sculpt: " + arrayOf("Off", "Raise", "Lower", "Smooth", "Flatten")[editor.sculpt.coerceIn(0, 4)]
        brushLabels[0].text = String.format(Locale.US, "Brush size   %.1f", editor.brushRadius)
        brushLabels[1].text = String.format(Locale.US, "Brush strength   %.2f", editor.brushStrength)
        if (!brushSliders[0].isPressed) brushSliders[0].progress = ((editor.brushRadius - 1f) / 0.09f).toInt().coerceIn(0, 100)
        if (!brushSliders[1].isPressed) brushSliders[1].progress = (editor.brushStrength * 100f).toInt().coerceIn(0, 100)
        if (o.shape.isLight) {
            val isSun = o.shape == Shape.SUN
            labelA.text = String.format(Locale.US, "Brightness   %.2f", o.sx)
            labelB.text = if (isSun) String.format(Locale.US, "Ambient (light in the shadows)   %.2f", o.sy)
            else String.format(Locale.US, "Distance (how far the light reaches)   %.0f", o.sy)
            if (!sliderA.isPressed) sliderA.progress = (o.sx * 20f).toInt().coerceIn(0, 100)
            if (!sliderB.isPressed) sliderB.progress = (if (isSun) o.sy * 100f else o.sy - 1f).toInt().coerceIn(0, 100)
            val spotable = o.shape == Shape.LIGHT
            labelC.visibility = if (spotable) View.VISIBLE else View.GONE
            sliderC.visibility = if (spotable) View.VISIBLE else View.GONE
            if (spotable) {
                labelC.text = if (o.cone <= 0.5f) "Spot angle   off (shines all around).  Move the slider to make a spot light"
                else String.format(Locale.US, "Spot angle   %.0f deg each side.  It points down; turn it with Rot", o.cone)
                if (!sliderC.isPressed) sliderC.progress = if (o.cone <= 0.5f) 0 else ((o.cone - 8f) / 0.72f + 1f).toInt().coerceIn(1, 100)
            }
        }
        if (o.shape == Shape.WATER) {
            waveLabels[0].text = String.format(Locale.US, "Wave height   %.2f  (wind makes it bigger)", o.sy)
            waveLabels[1].text = String.format(Locale.US, "Wave speed   %.2f", o.rx)
            waveLabels[2].text = String.format(Locale.US, "Wave direction   %.0f deg", o.ry)
            if (!waveSliders[0].isPressed) waveSliders[0].progress = (o.sy / 1.5f * 100f).toInt().coerceIn(0, 100)
            if (!waveSliders[1].isPressed) waveSliders[1].progress = (o.rx / 4f * 100f).toInt().coerceIn(0, 100)
            if (!waveSliders[2].isPressed) waveSliders[2].progress = (((o.ry % 360f) + 360f) % 360f / 3.6f).toInt().coerceIn(0, 100)
        }
        if (o.shape == Shape.SETTINGS) {
            shLabels[0].text = String.format(Locale.US, "Shadow strength   %.2f  (0 = no shadows)", o.ry)
            shLabels[1].text = String.format(Locale.US, "Softness (blurry edge)   %.2f", o.soft)
            shLabels[2].text = String.format(Locale.US, "Ground height   %.2f  (where shadows land)", o.rz)
            if (!shSliders[0].isPressed) shSliders[0].progress = (o.ry * 100f).toInt().coerceIn(0, 100)
            if (!shSliders[1].isPressed) shSliders[1].progress = (o.soft * 100f).toInt().coerceIn(0, 100)
            if (!shSliders[2].isPressed) shSliders[2].progress = ((o.rz + 5f) / 0.15f).toInt().coerceIn(0, 100)
            windLabels[0].text = String.format(Locale.US, "Wind strength   %.2f  (0 = calm)", o.wind)
            windLabels[1].text = String.format(Locale.US, "Wind direction   %.0f deg  (0 = +X, 90 = +Z)", o.windDir)
            windLabels[2].text = String.format(Locale.US, "View distance   %.0f m  (small things farther away are not drawn)", o.viewDist)
            if (!windSliders[2].isPressed) windSliders[2].progress = ((o.viewDist - 50f) / 14.5f).toInt().coerceIn(0, 100)
            if (!windSliders[0].isPressed) windSliders[0].progress = (o.wind * 100f).toInt().coerceIn(0, 100)
            if (!windSliders[1].isPressed) windSliders[1].progress = (((o.windDir % 360f) + 360f) % 360f / 3.6f).toInt().coerceIn(0, 100)
            skyPhotoBtn.text = "Sky photo: " + (if (o.photo.isEmpty()) "none" else "on")
            skyModeBtn.text = "Mapping: " + (if (o.pattern == 1) "Backdrop" else "Panorama")
            val names = arrayOf("Red", "Green", "Blue")
            for (i in 0..2) {
                skyLabels[i].text = String.format(Locale.US, "%s   %.2f", names[i], o.color[i])
                if (!skySliders[i].isPressed) skySliders[i].progress = (o.color[i] * 100f).toInt().coerceIn(0, 100)
            }
            skyPreview.setBackgroundColor(
                Color.rgb((o.color[0] * 255f).toInt().coerceIn(0, 255), (o.color[1] * 255f).toInt().coerceIn(0, 255), (o.color[2] * 255f).toInt().coerceIn(0, 255))
            )
        }
        colliderBtn.text = "Collider: " + arrayOf("Off", "Solid (blocks)", "Trigger (events only)")[o.collider.coerceIn(0, 2)]
        val v = floatArrayOf(o.x, o.y, o.z, o.rx, o.ry, o.rz, o.sx, o.sy, o.sz)
        for (i in 0 until 9) {
            if (!fields[i].hasFocus()) {
                fields[i].setText(String.format(Locale.US, if (i in 3..5) "%.1f" else "%.2f", v[i]))
            }
        }
    }

    private fun clearFieldFocus() {
        val f = currentFocus
        if (f is EditText) {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(f.windowToken, 0)
            root.requestFocus()
        }
    }

    private fun setPanel(p: Panel) {
        clearFieldFocus()
        panel = if (panel == p) Panel.NONE else p
        topPanel.visibility = if (panel == Panel.NONE) View.GONE else View.VISIBLE
        hierarchyView.visibility = if (panel == Panel.HIER) View.VISIBLE else View.GONE
        inspectorView.visibility = if (panel == Panel.INSPECT) View.VISIBLE else View.GONE
        scriptView.visibility = if (panel == Panel.SCRIPT) View.VISIBLE else View.GONE
        materialView.visibility = if (panel == Panel.MATERIAL) View.VISIBLE else View.GONE
        lastCount = -1
        updateInfo()
    }

    // ---------- State ----------

    private fun setMode(m: Mode) { editor.mode = m; refreshButtons() }

    private fun refreshButtons() {
        for ((m, b) in modeButtons) b.setBackgroundColor(if (editor.mode == m) 0xFF3D7BFF.toInt() else 0xFF444444.toInt())
        multiButton.text = if (editor.multiMode) "Multi: On" else "Multi: Off"
        multiButton.setBackgroundColor(if (editor.multiMode) 0xFFE67E22.toInt() else 0xFF444444.toInt())
        selectButton.text = if (editor.selectEnabled) "Select: On" else "Select: Off"
        selectButton.setBackgroundColor(if (editor.selectEnabled) 0xFF444444.toInt() else 0xFFE67E22.toInt())
        lockButton.text = if (editor.locked) "Locked" else "Lock"
        lockButton.setBackgroundColor(if (editor.locked) 0xFFE67E22.toInt() else 0xFF444444.toInt())
        yButton.text = "Axis: " + arrayOf("Free", "X", "Y", "Z")[editor.axis]
        yButton.setBackgroundColor(arrayOf(0xFF444444.toInt(), 0xFFC0392B.toInt(), 0xFF27AE60.toInt(), 0xFF3D7BFF.toInt())[editor.axis])
        updateInfo()
    }

    /** Floating X / Y / Z tag that follows the selected object on screen (editor only). */
    private fun updateCoordLabel() {
        val o = scene.selected
        if (!showCoords || playing || o == null || o.shape.isScreen || o.shape == Shape.SETTINGS) {
            coordLabel.visibility = View.GONE
            return
        }
        val p = editor.renderer.project(o.x, o.y, o.z)
        if (p == null) {
            coordLabel.visibility = View.GONE
            return
        }
        coordLabel.text = String.format(Locale.US, "%s\nX %.2f  Y %.2f  Z %.2f", o.name, o.x, o.y, o.z)
        coordLabel.visibility = View.VISIBLE
        val w = coordLabel.width.toFloat()
        val h = coordLabel.height.toFloat()
        coordLabel.x = (p[0] - w / 2f).coerceIn(0f, maxOf(0f, root.width - w))
        coordLabel.y = (p[1] - h - dp(26)).coerceIn(0f, maxOf(0f, root.height - h))
    }

    private fun updateInfo() {
        val o = scene.selected
        info.text = (if (playing) "PLAYING  |  " else "") + (o?.name ?: "Nothing selected") +
            (if (o != null && !o.shape.isScreen && o.shape != Shape.SETTINGS) String.format(Locale.US, " (%.2f, %.2f, %.2f)", o.x, o.y, o.z) else "") +
            "  |  " + scene.objects.size + " objects" + (if (playing) "" else if (editor.multiMode) "  |  MULTI: " + scene.multi.size + " picked" else if (editor.locked) "  |  LOCKED: drag " + editor.mode.name.lowercase() + (if (editor.axis > 0) " " + arrayOf("", "X", "Y", "Z")[editor.axis] else "") else if (editor.selectEnabled) "  |  tap to select" else "  |  select off")
        if (playing && perfText.isNotEmpty()) info.text = info.text.toString() + "  |  " + perfText
        if (scene.selected?.shape != Shape.TERRAIN && editor.sculpt != 0) editor.sculpt = 0
        if (panel == Panel.HIER && (scene.objects.size != lastCount || scene.selected !== lastSel)) rebuildHierarchy()
        if (panel == Panel.INSPECT) refreshInspector()
        if (panel == Panel.SCRIPT) refreshScript()
        if (panel == Panel.MATERIAL) refreshMaterial()
        refreshJoystick()
        ensureWaterLoop()
    }

    /** The stick and the buttons that are on the screen now, for the settings screen (it lets you move them). */
    private fun controlBoxes(): List<CtlBox> {
        val out = ArrayList<CtlBox>()
        val l = IntArray(2)
        fun add(name: String, v: View) {
            if (v.visibility != View.VISIBLE || v.width == 0) return
            v.getLocationInWindow(l)
            out.add(CtlBox(name, android.graphics.RectF(l[0].toFloat(), l[1].toFloat(), (l[0] + v.width).toFloat(), (l[1] + v.height).toFloat())))
        }
        scene.objects.firstOrNull { it.shape == Shape.JOYSTICK }?.let { add(it.name, joystick) }
        val bs = scene.objects.filter { o -> o.shape == Shape.BUTTON }
        for (i in 0 until minOf(bs.size, buttonViews.size)) add(bs[i].name, buttonViews[i])
        return out
    }

    /** Something changed in the settings screen: place the buttons again and set the music volume. */
    private fun applySettings() {
        refreshJoystick()
        audio?.applyVolumes()
    }

    /** Shows screen controls (Joystick, Jump button): a faint preview while editing, live while playing. */
    private fun refreshJoystick() {
        val j = scene.objects.firstOrNull { it.shape == Shape.JOYSTICK }
        if (j == null) {
            if (joystick.visibility != View.GONE) { joystick.reset(); joystick.visibility = View.GONE }
        } else {
            joystick.visibility = View.VISIBLE
            joystick.interactive = playing && !GameSettings.layoutMode
            joystick.alpha = if (playing) GameSettings.btnOpacity else 0.45f
            placeControl(joystick, j, (150 * JoystickView.ZONE).toInt())
        }
        if (playing) syncExtraButtons()
        val bs = scene.objects.filter { o -> o.shape == Shape.BUTTON }
        ensureButtonViews(bs.size)
        for (i in 0 until buttonViews.size) {
            val v = buttonViews[i]
            if (i >= bs.size) {
                if (v.visibility != View.GONE) { v.reset(); v.visibility = View.GONE }
            } else {
                v.visibility = if (!playing || bs[i].opacity > 0.05f || GameSettings.layoutMode) View.VISIBLE else View.GONE
                v.interactive = playing && !GameSettings.layoutMode
                v.alpha = if (!playing) 0.45f else if (bs[i].opacity < 0.5f) 0f else GameSettings.btnOpacity
                v.label = bs[i].name.uppercase().take(10)
                placeControl(v, bs[i], 90)
            }
        }
    }

    private fun placeControl(v: View, o: SceneObject, baseDp: Int, keepFromEdge: Boolean = false) {
        val w = root.width
        val h = root.height
        if (w == 0 || h == 0) return
        // the settings screen can change the size and the place of every control
        val ov = if (playing) GameSettings.pos(o.name) else null
        val scl = if (playing) GameSettings.btnScale else 1f
        val size = (dp(baseDp) * (o.sx.coerceIn(0.4f, 2.5f) * scl * (ov?.get(2) ?: 1f)).coerceIn(0.3f, 3.5f)).toInt()
        var left = ((ov?.get(0) ?: o.x).coerceIn(0f, 100f) / 100f * w - size / 2f).toInt()
        if (keepFromEdge) {
            // the thumb on the stick stays well away from the screen edge (a thumb at the bezel is taken for a palm and the phone cancels the touch)
            val minC = minOf(w * 0.30f, dp(190).toFloat())
            val c = (left + size / 2f).coerceIn(minC, maxOf(minC, w - minC))
            left = (c - size / 2f).toInt()
        }
        val top = ((ov?.get(1) ?: o.y).coerceIn(0f, 100f) / 100f * h - size / 2f).toInt()
        val lp = v.layoutParams as FrameLayout.LayoutParams
        if (lp.width != size || lp.height != size || lp.leftMargin != left || lp.topMargin != top) {
            lp.width = size; lp.height = size; lp.leftMargin = left; lp.topMargin = top
            v.layoutParams = lp
        }
    }

    // ---------- Editor camera presets ----------

    private fun showCameraMenu() {
        if (editor.renderer.fpMode) { toast("Switch to 3rd person first"); return }
        val pm = PopupMenu(this, cameraButton)
        val items = listOf(
            "Perspective", "Top", "Front", "Back", "Left", "Right",
            "Focus selected", "Frame all",
            "Narrow lens (30 deg)", "Normal lens (50 deg)", "Wide lens (75 deg)", "Reset view",
            "Camera object: preview view (" + (if (editor.renderer.previewCam) "on" else "off") + ")",
            "Camera object: copy this view"
        )
        items.forEachIndexed { i, t -> pm.menu.add(0, i, i, t) }
        pm.setOnMenuItemClickListener { item -> applyCameraPreset(item.itemId); true }
        pm.show()
    }

    private fun applyCameraPreset(id: Int) {
        val r = editor.renderer
        when (id) {
            0 -> { r.yaw = 45f; r.pitch = 30f }
            1 -> { r.yaw = 0f; r.pitch = 85f }
            2 -> { r.yaw = 0f; r.pitch = 5f }
            3 -> { r.yaw = 180f; r.pitch = 5f }
            4 -> { r.yaw = 270f; r.pitch = 5f }
            5 -> { r.yaw = 90f; r.pitch = 5f }
            6 -> focusSelected()
            7 -> frameAll()
            12 -> {
                if (scene.objects.none { o -> o.shape == Shape.CAMERA }) toast("Add a Camera object first (Add tab, +Camera)")
                else r.previewCam = !r.previewCam
            }
            13 -> alignCameraObject()
            8 -> r.fov = 30f
            9 -> r.fov = 50f
            10 -> r.fov = 75f
            11 -> {
                r.yaw = 45f; r.pitch = 30f; r.dist = 9f; r.fov = 50f
                r.target[0] = 0f; r.target[1] = 0.5f; r.target[2] = 0f
            }
        }
        editor.refresh()
    }

    /** Puts the Camera object where the editor camera is now, looking the same way. */
    private fun alignCameraObject() {
        val cam = scene.objects.firstOrNull { o -> o.shape == Shape.CAMERA }
        if (cam == null) { toast("Add a Camera object first (Add tab, +Camera)"); return }
        val r = editor.renderer
        val p = Math.toRadians(r.pitch.toDouble())
        val y = Math.toRadians(r.yaw.toDouble())
        cam.x = r.target[0] + r.dist * (cos(p) * sin(y)).toFloat()
        cam.y = r.target[1] + r.dist * sin(p).toFloat()
        cam.z = r.target[2] + r.dist * (cos(p) * cos(y)).toFloat()
        cam.rx = r.pitch
        cam.ry = r.yaw
        cam.sx = r.fov
        editor.refresh()
        toast("Camera object set to the current view")
    }

    /** Centres the camera on everything in the scene and zooms out to fit it. */
    /** Turns the camera to the selected object (or the picked group in Multi mode) and moves in so it fills the view. */
    private fun focusSelected() {
        if (editor.renderer.fpMode) { toast("Switch to 3rd person first"); return }
        val list = if (editor.multiMode && scene.multi.isNotEmpty()) scene.multi.toList()
        else listOfNotNull(scene.selected)
        val objs = list.filter { !it.shape.isScreen && it.shape != Shape.SETTINGS }
        if (objs.isEmpty()) { toast("Select an object first"); return }
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        for (o in objs) {
            val small = o.shape.isLight || o.shape == Shape.CAMERA
            val hx = if (small) 0.4f else 0.5f * o.sx
            val hy = if (small) 0.4f else 0.5f * o.sy
            val hz = if (small) 0.4f else 0.5f * o.sz
            minX = minOf(minX, o.x - hx); maxX = maxOf(maxX, o.x + hx)
            minY = minOf(minY, o.y - hy); maxY = maxOf(maxY, o.y + hy)
            minZ = minOf(minZ, o.z - hz); maxZ = maxOf(maxZ, o.z + hz)
        }
        val r = editor.renderer
        r.target[0] = (minX + maxX) / 2f
        r.target[1] = (minY + maxY) / 2f
        r.target[2] = (minZ + maxZ) / 2f
        val dx = maxX - minX
        val dy = maxY - minY
        val dz = maxZ - minZ
        val radius = 0.5f * sqrt(dx * dx + dy * dy + dz * dz)
        val half = Math.toRadians(r.fov / 2.0)
        r.dist = (radius / sin(half).toFloat() * 1.4f).coerceIn(1f, 1500f)
        editor.requestRender()
    }

    private fun frameAll() {
        val r = editor.renderer
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        var any = false
        for (o in scene.objects) {
            if (o.shape.isScreen || o.shape == Shape.SETTINGS || o.shape == Shape.CAMERA) continue
            val hx = if (o.shape.isLight) 0.3f else 0.5f * o.sx
            val hy = if (o.shape.isLight) 0.3f else 0.5f * o.sy
            val hz = if (o.shape.isLight) 0.3f else 0.5f * o.sz
            minX = minOf(minX, o.x - hx); maxX = maxOf(maxX, o.x + hx)
            minY = minOf(minY, o.y - hy); maxY = maxOf(maxY, o.y + hy)
            minZ = minOf(minZ, o.z - hz); maxZ = maxOf(maxZ, o.z + hz)
            any = true
        }
        if (!any) { applyCameraPreset(11); return }
        r.target[0] = (minX + maxX) / 2f
        r.target[1] = (minY + maxY) / 2f
        r.target[2] = (minZ + maxZ) / 2f
        val dx = maxX - minX
        val dy = maxY - minY
        val dz = maxZ - minZ
        val radius = 0.5f * sqrt(dx * dx + dy * dy + dz * dz)
        val half = Math.toRadians(r.fov / 2.0)
        r.dist = (radius / sin(half).toFloat() * 1.15f).coerceIn(2f, 1500f)
    }

    // ---------- First-person view (play mode) ----------

    private fun toggleFirstPerson() {
        if (!playing) { toast("Tap Play first"); return }
        setFirstPerson(!editor.renderer.fpMode)
    }

    private fun findCamTarget(): SceneObject? = scene.objects.firstOrNull {
        !it.shape.isScreen && !it.shape.isLight && it.shape != Shape.SETTINGS && it.name.equals(camTargetName, true)
    }

    private fun updateFpEye() {
        val t = fpTarget ?: return
        val r = editor.renderer
        r.fpX = t.x
        r.fpY = t.y + 0.6f * t.sy + r.tpLift
        r.fpZ = t.z
    }

    private fun setFirstPerson(on: Boolean) {
        val r = editor.renderer
        if (on) {
            val t = findCamTarget()
                ?: scene.selected?.takeIf { !it.shape.isScreen && !it.shape.isLight && it.shape != Shape.SETTINGS }
            if (t == null) { toast("Add an object named Player, or select one"); return }
            savedPitch = r.pitch
            savedDist = r.dist
            fpTarget = t
            r.fpHide = t
            r.pitch = 5f
            updateFpEye()
            r.fpMode = true
            viewButton.text = "3rd person"
        } else {
            r.fpMode = false
            r.fpHide = null
            fpTarget = null
            r.pitch = savedPitch.coerceIn(5f, 85f)
            r.dist = savedDist
            viewButton.text = "1st person"
        }
        editor.refresh()
    }

    // ---------- Save / load ----------

    private fun modelsDir() = File(filesDir, "models").apply { mkdirs() }

    /** A round wheel (a 20-sided cylinder, 1 x 1 x 1) for the cars; the .obj file is written once into the models folder. */
    private fun wheelModel(): ModelData? {
        return try {
            val key = "wheel.obj"
            modelCache[key]?.let { return it }
            val n = 20
            val sb = StringBuilder("# wheel\n")
            for (i in 0 until n) {
                val a = 2.0 * Math.PI * i / n
                sb.append("v ").append(Math.cos(a) * 0.5).append(" 0.5 ").append(Math.sin(a) * 0.5).append("\n")
            }
            for (i in 0 until n) {
                val a = 2.0 * Math.PI * i / n
                sb.append("v ").append(Math.cos(a) * 0.5).append(" -0.5 ").append(Math.sin(a) * 0.5).append("\n")
            }
            sb.append("v 0 0.5 0\nv 0 -0.5 0\n")
            for (i in 0 until n) {
                val j = (i + 1) % n
                val t0 = i + 1
                val t1 = j + 1
                val b0 = n + i + 1
                val b1 = n + j + 1
                sb.append("f ").append(t0).append(' ').append(b1).append(' ').append(b0).append('\n')
                sb.append("f ").append(t0).append(' ').append(t1).append(' ').append(b1).append('\n')
                sb.append("f ").append(2 * n + 1).append(' ').append(t1).append(' ').append(t0).append('\n')
                sb.append("f ").append(2 * n + 2).append(' ').append(b0).append(' ').append(b1).append('\n')
            }
            val bytes = sb.toString().toByteArray()
            File(modelsDir(), key).writeBytes(bytes)
            ModelData(key, ModelLoader.load(key, bytes)).also { modelCache[key] = it }
        } catch (e: Throwable) { null }
    }


    private fun loadModel(key: String): ModelData? = modelCache[key] ?: try {
        ModelData(key, ModelLoader.load(key, File(modelsDir(), key).readBytes())).also { modelCache[key] = it }
    } catch (e: Exception) { null }

    private fun save() {
        File(filesDir, "scene.json").writeText(scene.toJson())
        toast("Saved to internal storage")
    }

    private fun load() {
        try {
            scene.load(File(filesDir, "scene.json").readText()) { loadModel(it) }
            editor.refresh()
            toast("Loaded from internal storage")
        } catch (e: Exception) {
            toast("No saved scene")
        }
    }

    // ---------- Import ----------

    private fun pickModel() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(i, reqImport)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            reqImport -> importModel(uri)
            reqExport -> writeProject(uri)
            reqOpen -> readProject(uri)
            reqObj -> writeObj(uri)
            reqPhoto -> importPhoto(uri)
            reqSound -> importSound(uri)
        }
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0) return c.getString(i)
            }
        }
        return uri.lastPathSegment ?: "model"
    }

    private fun importModel(uri: Uri) {
        val display = displayName(uri)
        toast("Importing $display ...")
        Thread {
            try {
                val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                val key = System.currentTimeMillis().toString() + "_" + display.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val md = ModelData(key, ModelLoader.load(display, bytes))
                File(modelsDir(), key).writeBytes(bytes)
                modelCache[key] = md
                runOnUiThread {
                    placed { scene.add(Shape.MODEL, md, display.substringBeforeLast('.')) }
                    editor.refresh()
                }
            } catch (e: Throwable) {
                runOnUiThread { toast("Import failed: " + e.message) }
            }
        }.start()
    }

    // ---------- Layout sizes ----------

    private var toolbarScale = 1f   // button height of the bottom toolbar (1 = normal)
    private var gridSize = 200       // width of the editor floor grid
    private var panelFrac = 0.6f    // how much of the screen the top panels (Inspector, ...) may use

    private fun loadLayoutPrefs() {
        val sp = getSharedPreferences("layout", MODE_PRIVATE)
        toolbarScale = sp.getFloat("toolbar", 1f).coerceIn(0.5f, 2f)
        panelFrac = sp.getFloat("panel", 0.6f).coerceIn(0.2f, 0.8f)
        gridSize = sp.getInt("grid", 200).coerceIn(4, 2000)
        editor.renderer.gridHalf = gridSize / 2
    }

    private fun applyToolbarHeight() {
        val v = (dp(8) * toolbarScale).toInt()
        fun walk(g: android.view.ViewGroup) {
            for (i in 0 until g.childCount) {
                val c = g.getChildAt(i)
                if (c is Button) c.setPadding(dp(4), v, dp(4), v)
                else if (c is android.view.ViewGroup) walk(c)
            }
        }
        walk(bottomPanel)
        bottomPanel.requestLayout()
    }

    private fun showLayoutDialog() {
        fun bar(label: String, progress: Int, onChange: (Int) -> Unit): View {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(8)) }
            box.addView(TextView(this).apply { text = label })
            box.addView(SeekBar(this).apply {
                max = 100
                this.progress = progress
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange(p) }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {
                        getSharedPreferences("layout", MODE_PRIVATE).edit()
                            .putFloat("toolbar", toolbarScale).putFloat("panel", panelFrac).apply()
                    }
                })
            })
            return box
        }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(bar("Toolbar button height", ((toolbarScale - 0.5f) / 1.5f * 100f).toInt()) { p ->
            toolbarScale = 0.5f + p / 100f * 1.5f
            applyToolbarHeight()
        })
        body.addView(bar("Panel height (Inspector, Hierarchy, ...)", ((panelFrac - 0.2f) / 0.6f * 100f).toInt()) { p ->
            panelFrac = 0.2f + p / 100f * 0.6f
            topScroll.maxHeightPx = (root.height * panelFrac).toInt()
        })
        AlertDialog.Builder(this)
            .setTitle("Toolbar and panel size")
            .setView(body)
            .setPositiveButton("Done", null)
            .setNeutralButton("Reset") { _, _ ->
                toolbarScale = 1f; panelFrac = 0.6f
                getSharedPreferences("layout", MODE_PRIVATE).edit().putFloat("toolbar", 1f).putFloat("panel", 0.6f).apply()
                applyToolbarHeight()
                topScroll.maxHeightPx = (root.height * panelFrac).toInt()
            }
            .show()
    }

    // ---------- Sounds and music ----------

    private var audio: Audio? = null
    private var preview: android.media.MediaPlayer? = null

    private fun soundsDir() = File(filesDir, "sounds").apply { mkdirs() }

    private fun soundFiles(): List<File> = soundsDir().listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() } ?: emptyList()

    /** Sound files that some script mentions (by file name or the part before the dot): these go into the game. */
    private fun usedSoundFiles(): List<File> {
        val scripts = scene.objects.map { it.script }.filter { it.isNotBlank() }
        return soundFiles().filter { f ->
            val base = f.name.substringBeforeLast('.')
            scripts.any { it.contains(f.name, true) || it.contains(base, true) }
        }
    }

    private fun stopPreview() {
        preview?.let { try { it.release() } catch (e: Throwable) { } }
        preview = null
    }

    private fun previewSound(f: File) {
        stopPreview()
        try {
            val mp = android.media.MediaPlayer()
            mp.setDataSource(f.path)
            mp.setOnPreparedListener { it.start() }
            mp.setOnCompletionListener { if (preview === it) stopPreview() }
            mp.setOnErrorListener { _, _, _ -> toast("Cannot play this file"); stopPreview(); true }
            preview = mp
            mp.prepareAsync()
        } catch (e: Throwable) {
            stopPreview()
            toast("Cannot play: " + e.message)
        }
    }

    private fun showSoundsDialog() {
        val all = ArrayList(soundFiles())
        val shown = ArrayList<File>()
        val labels = ArrayList<String>()
        val adapter = object : android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val t = super.getView(position, convertView, parent) as TextView
                t.setTextColor(if (position == 0) 0xFF7FD4FF.toInt() else Color.WHITE)
                t.textSize = 15f
                return t
            }
        }
        val search = EditText(this).apply {
            styleField(this)
            hint = "Search sounds and music"
            setHintTextColor(0xFF888888.toInt())
        }
        val list = android.widget.ListView(this).apply { this.adapter = adapter }
        fun refill() {
            val q = search.text.toString().trim().lowercase()
            shown.clear()
            labels.clear()
            labels.add("+ Import sound or music...")
            for (f in all) if (q.isEmpty() || f.name.lowercase().contains(q)) {
                shown.add(f)
                labels.add(f.name + "  (" + (f.length() / 1024) + " KB)")
            }
            adapter.notifyDataSetChanged()
        }
        refill()
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { refill() }
        })
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF202020.toInt())
            setPadding(dp(10), dp(8), dp(10), dp(4))
            addView(search, LinearLayout.LayoutParams(-1, -2))
            addView(list, LinearLayout.LayoutParams(-1, dp(320)))
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle("Sounds and music (" + all.size + ")")
            .setView(box)
            .setNegativeButton("Close") { _, _ -> stopPreview() }
            .create()
        list.setOnItemClickListener { _, _, pos, _ ->
            if (pos == 0) {
                dlg.dismiss()
                pickSound()
            } else {
                val f = shown[pos - 1]
                AlertDialog.Builder(this)
                    .setTitle(f.name)
                    .setMessage("In a script:\n  playSound(\"" + f.name + "\")\n  playMusic(\"" + f.name + "\")")
                    .setPositiveButton("Play") { _, _ -> previewSound(f) }
                    .setNeutralButton("Delete") { _, _ ->
                        stopPreview()
                        f.delete()
                        all.remove(f)
                        refill()
                        toast("Deleted " + f.name)
                    }
                    .setNegativeButton("Close") { _, _ -> stopPreview() }
                    .show()
            }
        }
        dlg.setOnDismissListener { stopPreview() }
        dlg.show()
    }

    private fun pickSound() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        startActivityForResult(i, reqSound)
    }

    private fun importSound(uri: Uri) {
        val display = displayName(uri)
        val key = display.replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "sound" }
        toast("Importing $display ...")
        Thread {
            try {
                val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                File(soundsDir(), key).writeBytes(bytes)
                runOnUiThread { toast("Imported. Script: playSound(\"" + key + "\") or playMusic(\"" + key + "\")") }
            } catch (e: Throwable) {
                runOnUiThread { toast("Import failed: " + e.message) }
            }
        }.start()
    }

    // ---------- Photos ----------

    private fun photosDir() = File(filesDir, "photos").apply { mkdirs() }

    private fun photoKeys(): List<String> = photosDir().listFiles()?.map { it.name }?.sorted() ?: emptyList()

    /** Called on the GL thread. Photos are stored already rotated and shrunk, so this is a plain decode. */
    private fun decodePhoto(key: String): Bitmap? {
        val f = File(photosDir(), key)
        return if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    }

    /** Add > +Build: pick a kind, then an object; it is built where the camera looks, as one group. */
    private fun buildAtTarget(item: Builder.Item) {
        val t = editor.renderer.target
        val g = try {
            item.make(scene, Math.round(t[0]).toFloat(), Math.round(t[2]).toFloat())
        } catch (e: Throwable) {
            toast("Could not build: " + (e.message ?: e.javaClass.simpleName))
            null
        }
        if (g != null) {
            scene.selected = g
            lastCount = -1
            editor.refresh()
            toast("Built " + item.name + ". Use Ungroup to edit the parts of a group.")
        }
    }

    // ---------- Search in the Add tab ----------

    private class AddItem(val name: String, val group: String, val words: String, val run: () -> Unit)

    /** Everything that can be added, with a few extra words to find it by. */
    private fun addCatalog(): List<AddItem> {
        val l = ArrayList<AddItem>()
        fun a(name: String, group: String, words: String, run: () -> Unit) { l.add(AddItem(name, group, words, run)) }
        a("Cube", "Basic", "box block square") { placed { scene.add(Shape.CUBE) }; editor.refresh() }
        a("Pyramid", "Basic", "cone point roof") { placed { scene.add(Shape.PYRAMID) }; editor.refresh() }
        a("Sphere", "Basic", "ball round globe") { placed { scene.add(Shape.SPHERE) }; editor.refresh() }
        a("Joystick (stick)", "Controls", "stick move control touch") { if (scene.addJoystick() == null) toast("Joystick already added") else editor.refresh() }
        a("Button", "Controls", "touch tap fire jump control") { scene.addButton(); editor.refresh() }
        a("Crosshair (aiming mark)", "Controls", "aim aiming crosshair sight dot shooter") {
            // a small marker under the ground: while it is in the project, the aiming mark shows in the middle of the screen when you play
            scene.add(Shape.CUBE, null, "Crosshair").let { o -> o.x = 0f; o.y = -2f; o.z = 0f; o.sx = 0.3f; o.sy = 0.3f; o.sz = 0.3f; o.shadow = false; o.collider = 0 }
            editor.refresh()
        }
        a("Settings button", "Controls", "settings options gear sound volume sensitivity graphics shadows") {
            scene.addButton()?.let { it.name = "Settings"; it.x = 94f; it.y = 8f; it.sx = 0.6f }
            editor.refresh()
        }
        a("Light (point light)", "Lights", "lamp bulb glow") { if (placed { scene.addLight(Shape.LIGHT) } == null) toast("Max 4 point lights") else editor.refresh() }
        a("Sun", "Lights", "sunlight day shadow") { if (placed { scene.addLight(Shape.SUN) } == null) toast("Sun already added") else editor.refresh() }
        a("Block (physics block)", "Basic", "solid wall brick") { placed { scene.addBlock() }; editor.refresh() }
        a("Camera", "Scene", "view game camera") { if (scene.addCamera() == null) toast("Camera already added") else editor.refresh() }
        a("Terrain", "Scene", "ground hills land map height") { scene.addTerrain(); editor.refresh() }
        a("Bone", "Scene", "joint group attach rig skeleton") { placed { scene.addBone() }; editor.refresh() }
        a("Water", "Scene", "sea lake river ocean waves") { scene.addWater(); editor.refresh() }
        a("Mirror", "Scene", "reflection glass") { placed { scene.addMirror() }; editor.refresh() }
        a("Tree", "Nature", "oak plant wood forest leaves") { placed { scene.addTree(0) }; editor.refresh() }
        a("Pine", "Nature", "fir tree plant forest conifer") { placed { scene.addTree(1) }; editor.refresh() }
        a("Grass", "Nature", "plant meadow lawn field") { placed { scene.addGrass() }; editor.refresh() }
        a("Fire", "Effects", "flame burn campfire") { placed { scene.addFire() }; editor.refresh() }
        a("Smoke", "Effects", "cloud steam fog") { placed { scene.addSmoke() }; editor.refresh() }
        for ((cat, items) in Builder.categories) for (item in items) {
            a(item.name, "Build: " + cat, "build ready made complex") { buildAtTarget(item) }
        }
        a("Import 3D model...", "Import", "obj glb file load mesh") { showImportMenu() }
        return l
    }

    /** Add > Find...: type a word and tap what you want to add (cube, tree, house, car, light ...). */
    private fun showAddSearch() {
        val all = addCatalog()
        val shown = ArrayList<AddItem>()
        val labels = ArrayList<String>()
        val adapter = object : android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val t = super.getView(position, convertView, parent) as TextView
                t.setTextColor(Color.WHITE)
                t.textSize = 15f
                return t
            }
        }
        val search = EditText(this).apply {
            styleField(this)
            hint = "Search: cube, tree, house, car, light..."
            setHintTextColor(0xFF888888.toInt())
        }
        val list = android.widget.ListView(this).apply { this.adapter = adapter }
        fun refill() {
            val words = search.text.toString().trim().lowercase().split(" ").filter { it.isNotEmpty() }
            shown.clear()
            labels.clear()
            for (it in all) {
                val hay = (it.name + " " + it.group + " " + it.words).lowercase()
                if (words.all { w -> hay.contains(w) }) {
                    shown.add(it)
                    labels.add(it.name + "   (" + it.group + ")")
                }
            }
            adapter.notifyDataSetChanged()
        }
        refill()
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { refill() }
        })
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF202020.toInt())
            setPadding(dp(10), dp(8), dp(10), dp(4))
            addView(search, LinearLayout.LayoutParams(-1, -2))
            addView(list, LinearLayout.LayoutParams(-1, dp(320)))
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle("Add: search")
            .setView(box)
            .setNegativeButton("Close", null)
            .create()
        list.setOnItemClickListener { _, _, pos, _ ->
            val item = shown[pos]
            dlg.dismiss()
            if (playing) { toast("Stop play mode first"); return@setOnItemClickListener }
            record()
            item.run()
            record()
        }
        dlg.show()
    }

    private fun showBuildMenu() {
        val cats = Builder.categories
        AlertDialog.Builder(this)
            .setTitle("Build")
            .setItems(cats.map { it.first }.toTypedArray()) { _, ci ->
                val items = cats[ci].second
                AlertDialog.Builder(this)
                    .setTitle(cats[ci].first)
                    .setItems(items.map { it.name }.toTypedArray()) { _, ii ->
                        record()
                        buildAtTarget(items[ii])
                        record()
                    }
                    .setNegativeButton("Back") { _, _ -> showBuildMenu() }
                    .show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- Edit points and shape ----------

    private fun buildPointEditViews() {
        pointsView = PointsView(this, editor.renderer) { pointEdit }.apply {
            visibility = View.GONE
            onEdited = { editor.refresh(); updatePointInfo() }
        }
        root.addView(pointsView, FrameLayout.LayoutParams(-1, -1))
        fun pb(t: String, f: () -> Unit) = Button(this).apply {
            text = t
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(0xFF444444.toInt())
            minWidth = 0; minHeight = 0
            setPadding(dp(2), dp(8), dp(2), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }
            setOnClickListener { f() }
        }
        pointInfo = TextView(this).apply {
            setTextColor(0xFFFFD27F.toInt())
            textSize = 12f
            setPadding(dp(6), dp(2), dp(6), dp(4))
        }
        pointAxisBtn = pb("Move: free") { cyclePointAxis() }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(pb("Done") { finishPointEdit(true) })
            addView(pb("Cancel") { finishPointEdit(false) })
            addView(pb("+Points") { pointEdit?.let { if (it.subdivide()) { editor.refresh(); updatePointInfo() } else toast("Too many points") } })
            addView(pointAxisBtn)
        }
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            // Round: with a point or a line selected it rounds that spot; with nothing selected it rounds the whole shape
            addView(pb("Round") { pointEdit?.let { if (it.sel >= 0) it.roundSelected() else it.roundOff(); editor.refresh(); updatePointInfo() } })
            addView(pb("Fillet...") { askFillet() })
            addView(pb("Taper") { pointEdit?.let { it.taper(); editor.refresh() } })
            addView(pb("Twist") { pointEdit?.let { it.twist(); editor.refresh() } })
        }
        pointBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xDD000000.toInt())
            visibility = View.GONE
            addView(row)
            addView(row2)
            addView(pointInfo)
        }
        root.addView(pointBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
    }

    private var filletR = 0.15f

    /** Fillet...: ask for a radius, then make the selected line an exact round edge. */
    private fun askFillet() {
        val e = pointEdit ?: return
        if (e.sel < 0 || e.sel2 < 0) { toast("Tap a line (an edge between two faces) first"); return }
        val input = android.widget.EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(filletR.toString())
            setSelectAllOnFocus(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Fillet radius")
            .setMessage("The radius of the round edge, as a part of the object's size (1 = as big as the whole object). A cube: 0.5 makes the edge fully round. Try 0.1 to 0.3.")
            .setView(input)
            .setPositiveButton("Round") { _, _ ->
                val r = input.text.toString().toFloatOrNull()
                if (r == null || r <= 0f) {
                    toast("Type a number above 0")
                } else {
                    filletR = r
                    val err = e.fillet(r)
                    if (err != null) toast(err)
                    editor.refresh()
                    updatePointInfo()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** On-screen zoom buttons (for when pinching does not work): + closer, - further, and one to centre on the selected object. */
    private fun buildZoomButtons() {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        fun zb(t: String, repeat: Boolean, tick: () -> Unit): Button {
            val b = Button(this)
            b.text = t
            b.textSize = 18f
            b.setTextColor(Color.WHITE)
            b.setBackgroundColor(0xAA333333.toInt())
            b.minWidth = 0; b.minHeight = 0
            b.setPadding(0, 0, 0, 0)
            b.layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).also { it.setMargins(0, dp(4), 0, dp(4)) }
            var run: Runnable? = null
            b.setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        tick()
                        if (repeat) {
                            val r = object : Runnable {
                                override fun run() { tick(); handler.postDelayed(this, 40) }
                            }
                            run = r
                            handler.postDelayed(r, 350)
                        }
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        run?.let { handler.removeCallbacks(it) }
                        run = null
                    }
                }
                true
            }
            return b
        }
        zoomBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(zb("+", true) { val r = editor.renderer; r.dist = (r.dist * 0.9f).coerceIn(0.5f, 1500f); editor.requestRender() })
            addView(zb("-", true) { val r = editor.renderer; r.dist = (r.dist / 0.9f).coerceIn(0.5f, 1500f); editor.requestRender() })
            addView(zb("o", false) { focusSelected() })
        }
        root.addView(zoomBar, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL).also { it.rightMargin = dp(6) })
    }

    private fun cyclePointAxis() {
        val e = pointEdit ?: return
        e.axis = (e.axis + 1) % 4
        pointAxisBtn.text = when (e.axis) { 1 -> "Move: X"; 2 -> "Move: Y"; 3 -> "Move: Z"; else -> "Move: free" }
    }

    private fun updatePointInfo() {
        val e = pointEdit ?: return
        val s = e.sel
        pointInfo.text = if (s in 0 until e.nPts && e.sel2 in 0 until e.nPts)
            "Line: points " + (s + 1) + " and " + (e.sel2 + 1) + " of " + e.nPts + "  (both move together)"
        else if (s in 0 until e.nPts)
            "Point " + (s + 1) + " of " + e.nPts + "   x " + String.format(java.util.Locale.US, "%.2f", e.pts[s * 3]) +
                "  y " + String.format(java.util.Locale.US, "%.2f", e.pts[s * 3 + 1]) + "  z " + String.format(java.util.Locale.US, "%.2f", e.pts[s * 3 + 2])
        else e.nPts.toString() + " points. Tap a point or a line, then drag it, or tap Round to round it. Drag elsewhere to look around."
    }

    /** Edit > Points: the selected cube, pyramid, sphere or model shows its points; drag them to change the shape. */
    private fun startPointEdit() {
        if (playing) { toast("Stop play mode first"); return }
        if (pointEdit != null) return
        val s = scene.selected
        if (s == null) { toast("Select a cube, pyramid, sphere or model first"); return }
        record()
        val pe = PointEdit.start(scene, editor.renderer, s) { key, text -> writeModelFile(key, text) }
        if (pe == null) { toast("This object cannot be edited by points (or it has too many points)"); return }
        pointEdit = pe
        pointAxisBtn.text = "Move: free"
        editor.selectEnabled = false
        pointBar.visibility = View.VISIBLE
        pointsView.visibility = View.VISIBLE
        updatePointInfo()
        lastCount = -1
        editor.refresh()
    }

    private fun finishPointEdit(commit: Boolean) {
        val pe = pointEdit ?: return
        val res = if (commit) (pe.finish() ?: run { toast("Could not save the shape"); null }) else pe.cancel()
        if (commit && res == null) return
        pointEdit = null
        pointsView.visibility = View.GONE
        pointBar.visibility = View.GONE
        editor.selectEnabled = true
        scene.selected = res
        lastCount = -1
        editor.refresh()
        record()
        toast(if (commit) "Shape saved" else "Cancelled")
    }

    /** Edit > Shape: give a cube / pyramid / sphere another basic shape. */
    private fun showShapeMenu() {
        if (playing) { toast("Stop play mode first"); return }
        val s = scene.selected
        if (s == null || (s.shape != Shape.CUBE && s.shape != Shape.PYRAMID && s.shape != Shape.SPHERE)) {
            toast("Select a cube, pyramid or sphere (a model keeps its shape: use Points)")
            return
        }
        val names = arrayOf("Cube", "Pyramid", "Sphere")
        val shapes = arrayOf(Shape.CUBE, Shape.PYRAMID, Shape.SPHERE)
        AlertDialog.Builder(this)
            .setTitle("Shape")
            .setItems(names) { _, i ->
                record()
                val n = PointEdit.reshape(scene, s, shapes[i])
                if (n != null) scene.selected = n
                lastCount = -1
                editor.refresh()
                record()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Writes a .obj model into the models folder and loads it. */
    private fun writeModelFile(key: String, text: String): ModelData? = try {
        val bytes = text.toByteArray()
        File(modelsDir(), key).writeBytes(bytes)
        ModelData(key, ModelLoader.load(key, bytes)).also { modelCache[key] = it }
    } catch (e: Throwable) { null }

    private fun showImportMenu() {
        val pm = PopupMenu(this, importButton)
        pm.menu.add(0, 1, 0, "3D model (.obj, .glb, .gltf)")
        pm.menu.add(0, 2, 1, "Photo (as a picture panel)")
        pm.setOnMenuItemClickListener { item ->
            if (item.itemId == 1) pickModel() else { photoForSelected = false; photoForSky = false; pickPhoto() }
            true
        }
        pm.show()
    }

    private fun showSkyPhotoMenu() {
        val st = scene.selected
        if (st == null || st.shape != Shape.SETTINGS) return
        val keys = photoKeys()
        val pm = PopupMenu(this, skyPhotoBtn)
        pm.menu.add(0, 0, 0, "No sky photo")
        keys.forEachIndexed { i, _ -> pm.menu.add(0, 100 + i, 1 + i, "Photo " + (i + 1)) }
        pm.menu.add(0, 1, 1000, "Import new photo...")
        pm.setOnMenuItemClickListener { item ->
            when {
                item.itemId == 0 -> { st.photo = ""; editor.refresh() }
                item.itemId == 1 -> { photoForSky = true; photoForSelected = false; pickPhoto() }
                item.itemId >= 100 -> { st.photo = keys[item.itemId - 100]; editor.refresh() }
            }
            true
        }
        pm.show()
    }

    private fun pickPhoto() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(i, reqPhoto)
    }

    private fun showPhotoMenu() {
        val o = matTarget()
        if (o == null) { toast("Select a cube, pyramid, sphere or model first"); return }
        val keys = photoKeys()
        val pm = PopupMenu(this, photoBtn)
        pm.menu.add(0, 0, 0, "No photo")
        keys.forEachIndexed { i, _ -> pm.menu.add(0, 100 + i, 1 + i, "Photo " + (i + 1)) }
        pm.menu.add(0, 1, 1000, "Import new photo...")
        pm.setOnMenuItemClickListener { item ->
            when {
                item.itemId == 0 -> { o.photo = ""; editor.refresh() }
                item.itemId == 1 -> { photoForSelected = true; photoForSky = false; pickPhoto() }
                item.itemId >= 100 -> { o.photo = keys[item.itemId - 100]; editor.refresh() }
            }
            true
        }
        pm.show()
    }

    /** Copies the picked picture into app storage (rotated upright, at most 1280 px) and shows it on an object. */
    private fun importPhoto(uri: Uri) {
        toast("Importing photo ...")
        Thread {
            try {
                val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
                var bmp = BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }
                ) ?: throw IllegalArgumentException("Not a picture")
                val orient = try {
                    ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                    )
                } catch (e: Throwable) { ExifInterface.ORIENTATION_NORMAL }
                val deg = when (orient) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
                if (deg != 0f) {
                    val m = android.graphics.Matrix()
                    m.postRotate(deg)
                    bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                }
                val longest = maxOf(bmp.width, bmp.height)
                if (longest > 1280) {
                    val k = 1280f / longest
                    bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true)
                }
                val key = System.currentTimeMillis().toString() + "_photo.jpg"
                FileOutputStream(File(photosDir(), key)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                val aspect = bmp.width.toFloat() / bmp.height
                runOnUiThread {
                    val sel = matTarget()
                    val skyObj = scene.objects.firstOrNull { it.shape == Shape.SETTINGS }
                    if (photoForSky && skyObj != null) {
                        skyObj.photo = key
                        toast("Sky photo set")
                    } else if (photoForSelected && sel != null) {
                        sel.photo = key
                        toast("Photo applied")
                    } else {
                        scene.addPhoto(key, aspect)
                        toast("Photo added as a panel. Resize it in Inspector.")
                    }
                    photoForSelected = false
                    photoForSky = false
                    editor.refresh()
                }
            } catch (e: Throwable) {
                runOnUiThread { toast("Photo import failed: " + e.message) }
            }
        }.start()
    }

    // ---------- Export / open (scene + models + scripts as a .zip) ----------

    private fun exportProject() {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_TITLE, "scene.zip")
        }
        startActivityForResult(i, reqExport)
    }

    private fun openProject() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(i, reqOpen)
    }

    private fun writeProject(uri: Uri) {
        val json = scene.toJson()
        val keys = scene.objects.mapNotNull { it.model?.key }.toSet()
        val photoKeys = scene.objects.map { it.photo }.filter { it.isNotEmpty() }.toSet()
        Thread {
            try {
                contentResolver.openOutputStream(uri)!!.use { os ->
                    ZipOutputStream(os).use { z ->
                        z.putNextEntry(ZipEntry("scene.json"))
                        z.write(json.toByteArray())
                        z.closeEntry()
                        for (k in keys) {
                            val f = File(modelsDir(), k)
                            if (f.exists()) {
                                z.putNextEntry(ZipEntry("models/" + k))
                                z.write(f.readBytes())
                                z.closeEntry()
                            }
                        }
                        for (k in photoKeys) {
                            val f = File(photosDir(), k)
                            if (f.exists()) {
                                z.putNextEntry(ZipEntry("photos/" + k))
                                z.write(f.readBytes())
                                z.closeEntry()
                            }
                        }
                        for (f in soundsDir().listFiles() ?: emptyArray()) {
                            if (!f.isFile) continue
                            z.putNextEntry(ZipEntry("sounds/" + f.name))
                            z.write(f.readBytes())
                            z.closeEntry()
                        }
                    }
                }
                runOnUiThread { toast("Exported") }
            } catch (e: Throwable) {
                runOnUiThread { toast("Export failed: " + e.message) }
            }
        }.start()
    }

    private fun readProject(uri: Uri) {
        Thread {
            try {
                var json: String? = null
                contentResolver.openInputStream(uri)!!.use { ins ->
                    val z = ZipInputStream(ins)
                    while (true) {
                        val e = z.nextEntry ?: break
                        val name = e.name.substringAfterLast('/')
                        if (e.isDirectory || name.isEmpty() || name == "." || name == "..") continue
                        val data = z.readBytes()
                        if (name == "scene.json") json = String(data)
                        else if (e.name.startsWith("models/")) File(modelsDir(), name).writeBytes(data)
                        else if (e.name.startsWith("photos/")) File(photosDir(), name).writeBytes(data)
                        else if (e.name.startsWith("sounds/")) File(soundsDir(), name).writeBytes(data)
                    }
                }
                val text = json ?: throw IllegalArgumentException("No scene.json in file")
                runOnUiThread {
                    try {
                        scene.load(text) { loadModel(it) }
                        editor.refresh()
                        toast("Opened")
                    } catch (e: Throwable) {
                        toast("Open failed: " + e.message)
                    }
                }
            } catch (e: Throwable) {
                runOnUiThread { toast("Open failed: " + e.message) }
            }
        }.start()
    }

    // ---------- Export as .obj ----------

    private fun exportObj() {
        if (scene.objects.isEmpty()) { toast("Nothing to export"); return }
        val title = (scene.selected?.name ?: "scene").replace(Regex("[^A-Za-z0-9._-]"), "_") + ".obj"
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, title)
        }
        startActivityForResult(i, reqObj)
    }

    private fun writeObj(uri: Uri) {
        val list = scene.selected?.let { listOf(it) } ?: scene.objects.toList()
        Thread {
            try {
                val text = ObjExporter.export(list)
                contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
                runOnUiThread { toast("Exported OBJ") }
            } catch (e: Throwable) {
                runOnUiThread { toast("Export failed: " + e.message) }
            }
        }.start()
    }

    // Auto-save: the scene is written to internal storage whenever the app is paused
    // and reloaded on launch, so nothing is lost when you close it.
    private fun autoSave() {
        try {
            val tmp = File(filesDir, "autosave.tmp")
            tmp.writeText(scene.toJson())
            val dst = File(filesDir, "autosave.json")
            if (!tmp.renameTo(dst)) { dst.writeText(tmp.readText()); tmp.delete() }
        } catch (e: Exception) {
        }
    }

    private fun autoLoad(): Boolean {
        val f = File(filesDir, "autosave.json")
        if (!f.exists()) return false
        return try {
            scene.load(f.readText()) { loadModel(it) }
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            if (!sensorInit) {
                // the way you hold the phone when Play starts counts as "level"
                fax = e.values[0]; fay = e.values[1]; faz = e.values[2]
                bax = fax; bay = fay; baz = faz
                sensorInit = true
            } else {
                fax += 0.15f * (e.values[0] - fax)
                fay += 0.15f * (e.values[1] - fay)
                faz += 0.15f * (e.values[2] - faz)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        joystick.rawTouch(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onPause() {
        stopPlay()
        stopPreview()
        if (!gameMode) autoSave()
        Choreographer.getInstance().removeFrameCallback(waterCb)
        waterLoop = false
        super.onPause(); editor.onPause()
    }
    override fun onResume() {
        super.onResume()
        editor.onResume()
        ensureWaterLoop()
        if (gameMode && !playing) root.post { if (gameMode && !playing) startPlay() }
    }
}
