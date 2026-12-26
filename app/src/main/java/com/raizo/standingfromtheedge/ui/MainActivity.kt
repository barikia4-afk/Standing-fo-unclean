package com.raizo.standingfromtheedge.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.raizo.standingfromtheedge.R
import com.raizo.standingfromtheedge.accessibility.EdgeAccessibilityService
import com.raizo.standingfromtheedge.overlay.CursorController
import com.raizo.standingfromtheedge.overlay.EdgeOverlayService
import com.raizo.standingfromtheedge.overlay.FeatureHooks
import com.raizo.standingfromtheedge.overlay.HandleView
import com.raizo.standingfromtheedge.overlay.OverlayController
import com.raizo.standingfromtheedge.settings.Actions
import com.raizo.standingfromtheedge.settings.PermissionState
import com.raizo.standingfromtheedge.settings.SettingsStore
import com.raizo.standingfromtheedge.settings.ThemePalette
import com.raizo.standingfromtheedge.settings.ThemeResources
import com.raizo.standingfromtheedge.shizuku.ShizukuBridge

/**
 * Rebuilt Modern Blue Material dashboard hosting the five configuration tabs,
 * live numeric readouts, interactive Accessibility permission modal, and
 * instant remote-cursor preview controls.
 */
class MainActivity : Activity() {
    private lateinit var store: SettingsStore
    private lateinit var permissions: PermissionState
    private val screens = mutableListOf<View>()
    private val tabViews = mutableListOf<Triple<View, ImageView, TextView>>()
    private var currentTab = 0
    private var rendering = false
    private var sliceSide = SettingsStore.Side.LEFT
    private var sliceContext = SettingsStore.ContextKey.DEFAULT
    private var handleSide = SettingsStore.Side.LEFT
    private var a11yPromptedThisSession = false

    private val shizukuListener: (ShizukuBridge.Status) -> Unit = { status ->
        refreshShizuku()
        if (status == ShizukuBridge.Status.GRANTED) {
            ShizukuBridge.startUserService(applicationContext)
        } else {
            ShizukuBridge.stopUserService()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val store = SettingsStore.get()
        this.store = store
        this.permissions = PermissionState(this)
        setTheme(ThemeResources.forPreset(store.settings.themePreset))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        OverlayController.attach(application)
        ShizukuBridge.startWatching(applicationContext)
        installFeatureHooks()
        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt(KEY_TAB, 0)
            a11yPromptedThisSession = savedInstanceState.getBoolean(KEY_A11Y_PROMPTED, false)
        }

        buildScreens()
        wireMasterAndTabs()
        wireHome()
        wireSlices()
        wireLook()
        wireHandle()
        wireSettings()
        ShizukuBridge.addStateListener(shizukuListener)
        refreshAll()
        switchTab(currentTab)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !permissions.notificationsGranted()
        ) {
            runCatching {
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQUEST_NOTIFICATIONS
                )
            }
        } else if (!permissions.accessibilityGranted() && !a11yPromptedThisSession) {
            a11yPromptedThisSession = true
            window.decorView.postDelayed({
                if (!isFinishing && !isDestroyed && !permissions.accessibilityGranted()) {
                    showAccessibilityDialog()
                }
            }, 420L)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_TAB, currentTab)
        outState.putBoolean(KEY_A11Y_PROMPTED, a11yPromptedThisSession)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        ShizukuBridge.emit(ShizukuBridge.status(this))
        syncOverlayService()
        refreshAll()
    }

    private fun syncOverlayService() {
        if (store.settings.masterEnabled && permissions.overlayGranted()) {
            EdgeOverlayService.start(this)
        } else {
            OverlayController.stop()
            runCatching { stopService(Intent(this, EdgeOverlayService::class.java)) }
        }
    }

    private fun installFeatureHooks() {
        FeatureHooks.systemAction = { context, actionId ->
            val byAccessibility = EdgeAccessibilityService.instance?.performAction(actionId) == true
            val done = byAccessibility || ShizukuBridge.performSystemAction(actionId)
            if (!done) {
                val message = if (ShizukuBridge.isReady() &&
                    (actionId == Actions.SCREENSHOT || actionId == Actions.LOCK)
                ) R.string.toast_restricted_screen else R.string.toast_no_accessibility
                Toast.makeText(context, context.getString(message), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        ShizukuBridge.removeStateListener(shizukuListener)
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissionsArray: Array<String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissionsArray, grantResults)
        if (requestCode == REQUEST_NOTIFICATIONS) refreshHome()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data?.data == null) return
        val uri = data.data ?: return
        try {
            when (requestCode) {
                REQUEST_BACKUP -> contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(store.exportBackup().toByteArray(Charsets.UTF_8))
                    toast("Settings backed up")
                }
                REQUEST_RESTORE -> contentResolver.openInputStream(uri)?.use { input ->
                    val text = input.bufferedReader().use { it.readText() }
                    val error = store.importBackup(text)
                    if (error == null) {
                        toast("Settings restored")
                        setTheme(ThemeResources.forPreset(store.settings.themePreset))
                        recreate()
                    } else toast(error)
                }
            }
        } catch (e: Exception) {
            toast("File operation failed: ${e.message}")
        }
    }

    private fun buildScreens() {
        val container = findViewById<ViewGroup>(R.id.screenContainer)
        val layouts = intArrayOf(
            R.layout.screen_home, R.layout.screen_slices, R.layout.screen_look,
            R.layout.screen_handle, R.layout.screen_settings
        )
        for (id in layouts) {
            val view = layoutInflater.inflate(id, container, false)
            screens.add(view)
            container.addView(view)
        }
    }

    private fun wireMasterAndTabs() {
        val master = findViewById<Switch>(R.id.masterSwitch)
        master.setOnCheckedChangeListener { _, checked ->
            if (rendering) return@setOnCheckedChangeListener
            store.settings.masterEnabled = checked
            store.save()
            syncOverlayService()
            updateMasterStatusSubtitle()
        }

        tabViews.clear()
        tabViews.add(Triple(findViewById(R.id.tabHome), findViewById(R.id.tabHomeIcon), findViewById(R.id.tabHomeLabel)))
        tabViews.add(Triple(findViewById(R.id.tabSlices), findViewById(R.id.tabSlicesIcon), findViewById(R.id.tabSlicesLabel)))
        tabViews.add(Triple(findViewById(R.id.tabLook), findViewById(R.id.tabLookIcon), findViewById(R.id.tabLookLabel)))
        tabViews.add(Triple(findViewById(R.id.tabHandle), findViewById(R.id.tabHandleIcon), findViewById(R.id.tabHandleLabel)))
        tabViews.add(Triple(findViewById(R.id.tabSettings), findViewById(R.id.tabSettingsIcon), findViewById(R.id.tabSettingsLabel)))

        tabViews.forEachIndexed { index, triple ->
            triple.first.setOnClickListener { switchTab(index) }
        }
    }

    private fun switchTab(index: Int) {
        currentTab = index
        screens.forEachIndexed { i, view -> view.visibility = if (i == index) View.VISIBLE else View.GONE }
        val accent = themeColor(R.attr.raizoAccent)
        val muted = themeColor(R.attr.raizoMuted)
        tabViews.forEachIndexed { i, (container, icon, label) ->
            val active = i == index
            icon.setColorFilter(if (active) accent else muted)
            label.setTextColor(if (active) accent else muted)
            container.alpha = if (active) 1f else 0.72f
        }
        refreshAll()
    }

    private fun updateMasterStatusSubtitle() {
        val statusView = findViewById<TextView>(R.id.masterStatusText) ?: return
        val active = store.settings.masterEnabled
        val permitted = permissions.overlayGranted()
        when {
            !permitted -> {
                statusView.text = getString(R.string.overlay_status_perm)
                statusView.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
            }
            active -> {
                statusView.text = getString(R.string.overlay_status_active)
                statusView.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
            }
            else -> {
                statusView.text = getString(R.string.overlay_status_off)
                statusView.setTextColor(themeColor(R.attr.raizoMuted))
            }
        }
    }

    private fun refreshAll() {
        rendering = true
        try {
            findViewById<Switch>(R.id.masterSwitch).isChecked = store.settings.masterEnabled
            updateMasterStatusSubtitle()
            refreshHome()
            refreshSlices()
            refreshLook()
            refreshHandle()
            refreshSettings()
        } finally {
            rendering = false
        }
    }

    // ----------------------------------------------------------------- Home

    private fun wireHome() {
        findViewById<Button>(R.id.quickCursorBtn).setOnClickListener {
            if (!permissions.overlayGranted()) {
                toast(getString(R.string.toast_no_overlay))
                return@setOnClickListener
            }
            if (!store.settings.masterEnabled) {
                store.settings.masterEnabled = true
                store.save()
            }
            syncOverlayService()
            window.decorView.postDelayed({ CursorController.toggleCursor(applicationContext) }, 220L)
        }
        findViewById<Button>(R.id.quickA11yPopup).setOnClickListener { showAccessibilityDialog() }
        findViewById<Button>(R.id.shizukuGrant).setOnClickListener {
            ShizukuBridge.requestPermission()
            refreshShizuku()
        }
        findViewById<Button>(R.id.shizukuOpen).setOnClickListener {
            val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (launch != null) startActivity(launch)
            else toast("Shizuku manager is not installed")
        }
        findViewById<Button>(R.id.openAppDetails).setOnClickListener {
            runCatching { startActivity(permissions.appDetailsIntent()) }
        }
        findViewById<Button>(R.id.openA11y).setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .onFailure { toast("Could not open Android settings") }
        }
        findViewById<Button>(R.id.testButton).setOnClickListener { runSelfTest() }
    }

    private fun showAccessibilityDialog() {
        val enabled = permissions.accessibilityGranted()
        val builder = AlertDialog.Builder(this)
            .setTitle(R.string.a11y_popup_title)
            .setMessage(if (enabled) R.string.a11y_popup_on_body else R.string.a11y_popup_body)
            .setPositiveButton(R.string.a11y_open) { _, _ ->
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    .onFailure { toast("Could not open Android settings") }
            }
            .setNegativeButton(R.string.cancel, null)
        if (!enabled) {
            builder.setNeutralButton(R.string.open_app_details) { _, _ ->
                runCatching { startActivity(permissions.appDetailsIntent()) }
            }
        }
        builder.show()
    }

    private fun refreshHome() {
        refreshShizuku()
        val a11yOn = permissions.accessibilityGranted()
        findViewById<TextView>(R.id.a11yState)?.apply {
            text = getString(if (a11yOn) R.string.a11y_on else R.string.a11y_off)
            setBackgroundResource(if (a11yOn) R.drawable.badge_ok else R.drawable.badge_warn)
            setTextColor(ContextCompat.getColor(this@MainActivity, if (a11yOn) R.color.status_ok else R.color.status_warn))
        }
        val list = findViewById<LinearLayout>(R.id.permissionList)
        list.removeAllViews()
        for (item in permissions.items()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(7), 0, dp(7))
            }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(TextView(this).apply {
                text = item.title
                textSize = 13.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(themeColor(R.attr.raizoText))
            })
            info.addView(TextView(this).apply {
                text = item.description
                textSize = 11.5f
                setTextColor(themeColor(R.attr.raizoMuted))
            })
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(8)
            })

            if (item.granted) {
                row.addView(TextView(this).apply {
                    text = getString(R.string.perm_ok)
                    textSize = 11f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setBackgroundResource(R.drawable.badge_ok)
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.status_ok))
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                })
            } else {
                row.addView(Button(this).apply {
                    text = getString(R.string.perm_fix)
                    textSize = 11.5f
                    isAllCaps = false
                    stateListAnimator = null
                    minWidth = dp(56)
                    minHeight = dp(34)
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    setTextColor(Color.WHITE)
                    background = themeDrawable(R.attr.raizoButtonDrawable)
                    setOnClickListener {
                        if (item.key == PermissionState.Key.ACCESSIBILITY) {
                            showAccessibilityDialog()
                        } else if (item.fixIntent != null) {
                            runCatching { startActivity(item.fixIntent) }
                                .onFailure { toast("Could not open Android settings") }
                        }
                    }
                })
            }
            list.addView(row)
        }
    }

    private fun refreshShizuku() {
        val status = ShizukuBridge.status(this)
        findViewById<TextView>(R.id.shizukuStatus)?.text = ShizukuBridge.statusText(this, status)
        findViewById<Button>(R.id.shizukuGrant)?.isEnabled = status == ShizukuBridge.Status.DENIED
    }

    private fun runSelfTest() {
        val s = store.settings
        val lines = listOf(
            "Master switch: ${if (s.masterEnabled) "ON" else "OFF"}",
            "Overlay service: ${if (OverlayController.isRunning()) "running" else "stopped"}",
            "Overlay permission: ${if (permissions.overlayGranted()) "granted" else "missing"}",
            "Accessibility service: ${if (permissions.accessibilityGranted()) "connected" else "not enabled"}",
            "Notification permission: ${if (permissions.notificationsGranted()) "granted" else "missing"}",
            "Battery exception: ${if (permissions.batteryExempt()) "enabled" else "recommended"}",
            "Cursor control: Remote frosted pearl orb",
            "Shizuku: ${ShizukuBridge.statusText(this)}",
            "Shizuku user service: ${if (ShizukuBridge.isReady()) "bound" else "not bound"}"
        )
        findViewById<TextView>(R.id.testResult).text =
            getString(R.string.self_test_prefix) + "\n" + lines.joinToString("\n")
    }

    // --------------------------------------------------------------- Slices

    private fun wireSlices() {
        findViewById<Button>(R.id.sideLeft).setOnClickListener {
            sliceSide = SettingsStore.Side.LEFT; refreshSlices()
        }
        findViewById<Button>(R.id.sideRight).setOnClickListener {
            sliceSide = SettingsStore.Side.RIGHT; refreshSlices()
        }
        findViewById<Button>(R.id.ctxDefault).setOnClickListener {
            sliceContext = SettingsStore.ContextKey.DEFAULT; refreshSlices()
        }
        findViewById<Button>(R.id.ctxLandscape).setOnClickListener {
            sliceContext = SettingsStore.ContextKey.LANDSCAPE; refreshSlices()
        }
        findViewById<Button>(R.id.ctxKeyboard).setOnClickListener {
            sliceContext = SettingsStore.ContextKey.KEYBOARD; refreshSlices()
        }
        findViewById<Button>(R.id.ctxApps).setOnClickListener {
            sliceContext = SettingsStore.ContextKey.APPS; refreshSlices()
        }
        findViewById<Button>(R.id.innerColorPick).setOnClickListener {
            showColorPicker(store.pieConfig(sliceSide, sliceContext).innerColor) { color ->
                store.pieConfig(sliceSide, sliceContext).innerColor = color
                store.save()
                refreshSlices()
            }
        }
        findViewById<Button>(R.id.addSlice).setOnClickListener { showAddSliceDialog() }
        findViewById<Button>(R.id.resetSlices).setOnClickListener {
            val pie = store.pieConfig(sliceSide, sliceContext)
            pie.slices = Actions.defaultSlices(sliceSide)
            pie.innerColor = SettingsStore.DEFAULT_INNER_COLOR
            store.save()
            refreshSlices()
        }
        findViewById<Button>(R.id.chooseContextApps).setOnClickListener { showContextAppsDialog() }
    }

    private fun refreshSlices() {
        styleToggle(findViewById(R.id.sideLeft), sliceSide == SettingsStore.Side.LEFT)
        styleToggle(findViewById(R.id.sideRight), sliceSide == SettingsStore.Side.RIGHT)
        styleToggle(findViewById(R.id.ctxDefault), sliceContext == SettingsStore.ContextKey.DEFAULT)
        styleToggle(findViewById(R.id.ctxLandscape), sliceContext == SettingsStore.ContextKey.LANDSCAPE)
        styleToggle(findViewById(R.id.ctxKeyboard), sliceContext == SettingsStore.ContextKey.KEYBOARD)
        styleToggle(findViewById(R.id.ctxApps), sliceContext == SettingsStore.ContextKey.APPS)

        val pie = store.pieConfig(sliceSide, sliceContext)
        setSwatch(findViewById(R.id.innerColorSwatch), pie.innerColor)
        val list = findViewById<LinearLayout>(R.id.sliceList)
        list.removeAllViews()

        pie.slices.forEachIndexed { index, id ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(6), dp(4), dp(6))
                background = roundedBox(themeColor(R.attr.raizoBackground), themeColor(R.attr.raizoBorder), 12f)
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Actions.sliceColor(id, index))
                }
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(12), dp(12)).apply { rightMargin = dp(10) })
            row.addView(TextView(this).apply {
                text = "${index + 1}. ${Actions.label(id)}"
                textSize = 13.5f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(themeColor(R.attr.raizoText))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            row.addView(smallArrow("↑") {
                if (index > 0) {
                    java.util.Collections.swap(pie.slices, index, index - 1)
                    store.save(); refreshSlices()
                }
            })
            row.addView(smallArrow("↓") {
                if (index < pie.slices.size - 1) {
                    java.util.Collections.swap(pie.slices, index, index + 1)
                    store.save(); refreshSlices()
                }
            })
            row.addView(smallArrow("×") {
                pie.slices.removeAt(index)
                store.save(); refreshSlices()
            })
            list.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) })
        }
        findViewById<Button>(R.id.chooseContextApps).visibility =
            if (sliceContext == SettingsStore.ContextKey.APPS) View.VISIBLE else View.GONE
    }

    private fun smallArrow(symbol: String, click: () -> Unit): Button =
        Button(this).apply {
            text = symbol
            textSize = 12f
            isAllCaps = false
            stateListAnimator = null
            setPadding(0, 0, 0, 0)
            minWidth = 0
            minHeight = 0
            setTextColor(themeColor(R.attr.raizoText))
            setBackgroundResource(R.drawable.btn_secondary)
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(30)).apply { leftMargin = dp(4) }
            setOnClickListener { click() }
        }

    private fun showAddSliceDialog() {
        val pie = store.pieConfig(sliceSide, sliceContext)
        if (pie.slices.size >= 8) {
            toast(getString(R.string.slices_max))
            return
        }
        val available = Actions.ALL.filter { it.id !in pie.slices }
        if (available.isEmpty()) return
        val labels = available.map { "${it.group} • ${it.label}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.slices_add)
            .setItems(labels) { _, which ->
                pie.slices.add(available[which].id)
                store.save()
                refreshSlices()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showContextAppsDialog() {
        val launchable = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        )
        val sorted = launchable
            .map { it.activityInfo.packageName to (it.loadLabel(packageManager)?.toString() ?: it.activityInfo.packageName) }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
        if (sorted.isEmpty()) {
            toast(getString(R.string.no_apps_found))
            return
        }
        val names = sorted.map { it.second }.toTypedArray()
        val selected = BooleanArray(sorted.size) { idx -> sorted[idx].first in store.settings.appContextPackages }
        AlertDialog.Builder(this)
            .setTitle(R.string.slices_choose_apps)
            .setMultiChoiceItems(names, selected) { _, which, checked -> selected[which] = checked }
            .setPositiveButton(R.string.save) { _, _ ->
                store.settings.appContextPackages = sorted.filterIndexed { i, _ -> selected[i] }
                    .map { it.first }.toMutableList()
                store.save()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ----------------------------------------------------------------- Look

    private fun wireLook() {
        val themes = findViewById<LinearLayout>(R.id.themeButtons)
        themes.removeAllViews()
        ThemePalette.PRESETS.chunked(3).forEach { rowItems ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowItems.forEachIndexed { idx, preset ->
                val active = preset.id == store.settings.themePreset ||
                    (preset.id == ThemePalette.MODERN_BLUE && store.settings.themePreset == ThemePalette.NAVBARPLUS)
                val btn = Button(this).apply {
                    text = preset.name
                    textSize = 11.5f
                    isAllCaps = false
                    stateListAnimator = null
                    setTextColor(if (active) Color.WHITE else themeColor(R.attr.raizoText))
                    setBackgroundResource(if (active) R.drawable.btn_primary else R.drawable.btn_secondary)
                    setOnClickListener {
                        store.settings.themePreset = preset.id
                        store.save()
                        setTheme(ThemeResources.forPreset(preset.id))
                        recreate()
                    }
                }
                row.addView(btn, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                    if (idx > 0) leftMargin = dp(6)
                })
            }
            themes.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) })
        }

        bindSeek(R.id.pieSizeSeek, 110, 230) { value ->
            store.settings.pieSizeDp = value; store.save(); refreshLook()
        }
        for (side in listOf(SettingsStore.Side.LEFT, SettingsStore.Side.RIGHT)) {
            val pickId = if (side == SettingsStore.Side.LEFT) R.id.innerLeftPick else R.id.innerRightPick
            findViewById<Button>(pickId).setOnClickListener {
                val pie = store.pieConfig(side, SettingsStore.ContextKey.DEFAULT)
                showColorPicker(pie.innerColor) { color ->
                    pie.innerColor = color
                    store.save()
                    refreshLook()
                }
            }
        }
        bindSwitch(R.id.cursorTrail) { checked ->
            store.settings.cursor.trail = checked; store.save(); refreshLook()
        }

        val colors = findViewById<LinearLayout>(R.id.cursorColors)
        colors.removeAllViews()
        val swatches = intArrayOf(
            0xFF368BFF.toInt(), 0xFF00D4FF.toInt(), 0xFF16C98D.toInt(),
            0xFF8B5CF6.toInt(), 0xFFF43F5E.toInt(), 0xFFF59E0B.toInt(), 0xFFFFFFFF.toInt()
        )
        for (color in swatches) {
            val swatch = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    setStroke(dp(2), if (color == store.settings.cursor.color) themeColor(R.attr.raizoText) else Color.TRANSPARENT)
                }
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(10) }
                setOnClickListener {
                    store.settings.cursor.color = color
                    store.save()
                    refreshLook()
                }
            }
            colors.addView(swatch)
        }
    }

    private fun refreshLook() {
        val s = store.settings
        findViewById<SeekBar>(R.id.pieSizeSeek).progress = (s.pieSizeDp - 110).coerceIn(0, 120)
        findViewById<TextView>(R.id.pieSizeValue).text = "${s.pieSizeDp} dp"
        findViewById<Switch>(R.id.cursorTrail).isChecked = s.cursor.trail
        val leftPie = store.pieConfig(SettingsStore.Side.LEFT, SettingsStore.ContextKey.DEFAULT)
        val rightPie = store.pieConfig(SettingsStore.Side.RIGHT, SettingsStore.ContextKey.DEFAULT)
        setSwatch(findViewById(R.id.innerLeftSwatch), leftPie.innerColor)
        setSwatch(findViewById(R.id.innerRightSwatch), rightPie.innerColor)
        findViewById<PiePreviewView>(R.id.lookPreview).render(
            ThemePalette.byId(s.themePreset), rightPie.innerColor, rightPie.slices,
            s.cursor.color, s.cursor.trail
        )
        // Re-tint cursor color ring indicator
        val colors = findViewById<LinearLayout>(R.id.cursorColors)
        val swatches = intArrayOf(
            0xFF368BFF.toInt(), 0xFF00D4FF.toInt(), 0xFF16C98D.toInt(),
            0xFF8B5CF6.toInt(), 0xFFF43F5E.toInt(), 0xFFF59E0B.toInt(), 0xFFFFFFFF.toInt()
        )
        for (i in 0 until minOf(colors.childCount, swatches.size)) {
            (colors.getChildAt(i).background as? GradientDrawable)?.setStroke(
                dp(2), if (swatches[i] == s.cursor.color) themeColor(R.attr.raizoText) else 0x33FFFFFF
            )
        }
    }

    // --------------------------------------------------------------- Handle

    private fun wireHandle() {
        findViewById<Button>(R.id.handleLeft).setOnClickListener {
            handleSide = SettingsStore.Side.LEFT; refreshHandle()
        }
        findViewById<Button>(R.id.handleRight).setOnClickListener {
            handleSide = SettingsStore.Side.RIGHT; refreshHandle()
        }
        val grid = findViewById<LinearLayout>(R.id.handleStyleGrid)
        grid.removeAllViews()
        HandleArt.STYLES.chunked(3).forEach { rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            rowItems.forEachIndexed { idx, style ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(8), dp(6), dp(8))
                    tag = style
                    setOnClickListener {
                        val cfg = store.handleConfig(handleSide)
                        cfg.style = style
                        store.setHandleConfig(handleSide, cfg)
                        refreshHandle()
                    }
                }
                cell.addView(object : View(this) {
                    override fun onDraw(canvas: Canvas) {
                        val palette = ThemePalette.byId(store.settings.themePreset)
                        HandleArt.draw(
                            canvas, style,
                            RectF(0f, dp(2).toFloat(), width.toFloat(), height - dp(2).toFloat()),
                            palette.accent, palette.accentGlow,
                            fromRight = handleSide == SettingsStore.Side.RIGHT
                        )
                    }
                }, LinearLayout.LayoutParams(dp(34), dp(42)))
                // Fixed bug: WRAP_CONTENT instead of weight=1 in vertical LinearLayout
                cell.addView(TextView(this).apply {
                    text = style.replaceFirstChar { it.uppercase() }
                    textSize = 11f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setPadding(0, dp(4), 0, 0)
                    setTextColor(themeColor(R.attr.raizoText))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = dp(6)
                })
            }
            grid.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) })
        }

        bindSwitch(R.id.syncSizes) { checked ->
            store.settings.syncHandleSizes = checked
            store.save()
        }
        bindSeek(R.id.lengthSeek, 35, 200) { v ->
            val cfg = store.handleConfig(handleSide); cfg.lengthDp = v; store.setHandleConfig(handleSide, cfg)
            findViewById<TextView>(R.id.lengthValue).text = "$v dp"
        }
        bindSeek(R.id.thicknessSeek, 4, 24) { v ->
            val cfg = store.handleConfig(handleSide); cfg.thicknessDp = v; store.setHandleConfig(handleSide, cfg)
            findViewById<TextView>(R.id.thicknessValue).text = "$v dp"
        }
        bindSeek(R.id.verticalSeek, 8, 92) { v ->
            val cfg = store.handleConfig(handleSide); cfg.verticalPosPct = v; store.setHandleConfig(handleSide, cfg)
            findViewById<TextView>(R.id.verticalValue).text = "$v%"
        }
        bindSeek(R.id.visibilitySeek, 15, 100) { v ->
            val cfg = store.handleConfig(handleSide); cfg.visibilityPct = v; store.setHandleConfig(handleSide, cfg)
            findViewById<TextView>(R.id.visibilityValue).text = "$v%"
        }
        bindSeek(R.id.insetSeek, 8, 120) { v ->
            val cfg = store.handleConfig(handleSide); cfg.edgeInsetDp = v; store.setHandleConfig(handleSide, cfg)
            findViewById<TextView>(R.id.insetValue).text = "$v dp"
        }
        bindSwitch(R.id.aboveKeyboard) { checked ->
            val cfg = store.handleConfig(handleSide); cfg.stayAboveKeyboard = checked; store.setHandleConfig(handleSide, cfg)
        }

        val colorModes = mapOf(
            R.id.colorTheme to "theme",
            R.id.colorAccent to "accent",
            R.id.colorContrast to "contrast",
            R.id.colorCustom to "custom"
        )
        colorModes.forEach { (id, mode) ->
            findViewById<Button>(id).setOnClickListener {
                val cfg = store.handleConfig(handleSide)
                cfg.colorMode = mode
                store.setHandleConfig(handleSide, cfg)
                refreshHandle()
            }
        }
        findViewById<Button>(R.id.colorPick).setOnClickListener { pickHandleColor() }
        findViewById<View>(R.id.barSideLeft).setOnClickListener {
            handleSide = SettingsStore.Side.LEFT; refreshHandle()
        }
        findViewById<View>(R.id.barSideRight).setOnClickListener {
            handleSide = SettingsStore.Side.RIGHT; refreshHandle()
        }
        findViewById<View>(R.id.barPrevStyle).setOnClickListener { cycleHandleStyle(-1) }
        findViewById<View>(R.id.barNextStyle).setOnClickListener { cycleHandleStyle(1) }
        findViewById<View>(R.id.barColor).setOnClickListener { pickHandleColor() }
    }

    private fun pickHandleColor() {
        val cfg = store.handleConfig(handleSide)
        showColorPicker(cfg.customColor) { color ->
            cfg.customColor = color
            cfg.colorMode = "custom"
            store.setHandleConfig(handleSide, cfg)
            refreshHandle()
        }
    }

    private fun cycleHandleStyle(step: Int) {
        val cfg = store.handleConfig(handleSide)
        val current = HandleArt.STYLES.indexOf(cfg.style).let { if (it < 0) 0 else it }
        cfg.style = HandleArt.STYLES[(current + step + HandleArt.STYLES.size) % HandleArt.STYLES.size]
        store.setHandleConfig(handleSide, cfg)
        refreshHandle()
    }

    private fun refreshHandle() {
        styleToggle(findViewById(R.id.handleLeft), handleSide == SettingsStore.Side.LEFT)
        styleToggle(findViewById(R.id.handleRight), handleSide == SettingsStore.Side.RIGHT)
        val h = store.handleConfig(handleSide)
        findViewById<Switch>(R.id.syncSizes).isChecked = store.settings.syncHandleSizes
        findViewById<SeekBar>(R.id.lengthSeek).progress = (h.lengthDp - 35).coerceIn(0, 165)
        findViewById<TextView>(R.id.lengthValue).text = "${h.lengthDp} dp"
        findViewById<SeekBar>(R.id.thicknessSeek).progress = (h.thicknessDp - 4).coerceIn(0, 20)
        findViewById<TextView>(R.id.thicknessValue).text = "${h.thicknessDp} dp"
        findViewById<SeekBar>(R.id.verticalSeek).progress = (h.verticalPosPct - 8).coerceIn(0, 84)
        findViewById<TextView>(R.id.verticalValue).text = "${h.verticalPosPct}%"
        findViewById<SeekBar>(R.id.visibilitySeek).progress = (h.visibilityPct - 15).coerceIn(0, 85)
        findViewById<TextView>(R.id.visibilityValue).text = "${h.visibilityPct}%"
        findViewById<SeekBar>(R.id.insetSeek).progress = (h.edgeInsetDp - 8).coerceIn(0, 112)
        findViewById<TextView>(R.id.insetValue).text = "${h.edgeInsetDp} dp"
        findViewById<Switch>(R.id.aboveKeyboard).isChecked = h.stayAboveKeyboard

        styleToggle(findViewById(R.id.colorTheme), h.colorMode == "theme")
        styleToggle(findViewById(R.id.colorAccent), h.colorMode == "accent")
        styleToggle(findViewById(R.id.colorContrast), h.colorMode == "contrast")
        styleToggle(findViewById(R.id.colorCustom), h.colorMode == "custom")

        val palette = ThemePalette.byId(store.settings.themePreset)
        setSwatch(findViewById(R.id.colorSwatch), HandleView.resolveColors(h, palette).first)

        val grid = findViewById<LinearLayout>(R.id.handleStyleGrid)
        for (rowIndex in 0 until grid.childCount) {
            val row = grid.getChildAt(rowIndex) as? LinearLayout ?: continue
            for (cellIndex in 0 until row.childCount) {
                val cell = row.getChildAt(cellIndex) as? LinearLayout ?: continue
                val selected = cell.tag == h.style
                cell.background = roundedBox(
                    if (selected) withAlpha(palette.accent, 38) else themeColor(R.attr.raizoBackground),
                    if (selected) palette.accent else themeColor(R.attr.raizoBorder),
                    14f
                )
                cell.getChildAt(0)?.invalidate()
            }
        }

        findViewById<View>(R.id.barSideLeft).alpha = if (handleSide == SettingsStore.Side.LEFT) 1f else 0.5f
        findViewById<View>(R.id.barSideRight).alpha = if (handleSide == SettingsStore.Side.RIGHT) 1f else 0.5f
    }

    // ------------------------------------------------------------- Settings

    private fun wireSettings() {
        bindSeek(R.id.timeoutSeek, 3, 25) { v ->
            store.settings.menuTimeoutSeconds = v; store.save()
            findViewById<TextView>(R.id.timeoutValue).text = "${v} s"
        }
        bindSwitch(R.id.hapticsSwitch) { store.settings.haptics = it; store.save() }
        bindSwitch(R.id.trackpadSwitch) { store.settings.cursor.trackpadEnabled = it; store.save() }
        bindSeek(R.id.cursorSpeedSeek, 4, 35) { v ->
            val speed = v / 10f
            store.settings.cursor.speed = speed; store.save()
            findViewById<TextView>(R.id.cursorSpeedValue).text = String.format("%.1f×", speed)
        }
        bindSwitch(R.id.invertX) { store.settings.cursor.invertX = it; store.save() }
        bindSwitch(R.id.invertY) { store.settings.cursor.invertY = it; store.save() }
        bindSeek(R.id.cursorHideSeek, 2, 30) { v ->
            store.settings.cursor.autoHideSeconds = v; store.save()
            findViewById<TextView>(R.id.cursorHideValue).text = "${v} s"
        }
        bindSwitch(R.id.realMouse) { store.settings.cursor.realMouseInjection = it; store.save() }

        val modes = findViewById<LinearLayout>(R.id.launcherModes)
        modes.removeAllViews()
        val modeNames = listOf("normal", "split", "freeform")
        modeNames.forEachIndexed { idx, mode ->
            modes.addView(Button(this).apply {
                text = mode.replaceFirstChar { it.uppercase() }
                textSize = 12f
                isAllCaps = false
                stateListAnimator = null
                setOnClickListener {
                    store.settings.launcherMode = mode
                    store.save()
                    refreshSettings()
                }
            }, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                if (idx > 0) leftMargin = dp(6)
            })
        }

        findViewById<Button>(R.id.saveAi).setOnClickListener {
            val url = findViewById<EditText>(R.id.aiUrl).text.toString().trim()
            val model = findViewById<EditText>(R.id.aiModel).text.toString().trim()
            val key = findViewById<EditText>(R.id.aiKey).text.toString().trim()
            store.settings.aiBaseUrl = url
            store.settings.aiModel = model
            if (key.isNotEmpty() || findViewById<EditText>(R.id.aiKey).tag == "cleared") {
                if (!store.setApiKey(key)) {
                    toast("Android Keystore could not encrypt the API key")
                    return@setOnClickListener
                }
            }
            store.save()
            toast("AI settings saved")
        }
        findViewById<EditText>(R.id.aiKey).setOnClickListener {
            if (it.tag == "placeholder") {
                (it as EditText).setText("")
                it.tag = "cleared"
            }
        }

        findViewById<Button>(R.id.backupBtn).setOnClickListener {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "standing-from-the-edge-backup.json")
            }
            runCatching { startActivityForResult(intent, REQUEST_BACKUP) }
        }
        findViewById<Button>(R.id.restoreBtn).setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
            }
            runCatching { startActivityForResult(intent, REQUEST_RESTORE) }
        }
        findViewById<Button>(R.id.resetBtn).setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage(R.string.settings_reset_confirm)
                .setPositiveButton(R.string.ok) { _, _ ->
                    store.resetAll()
                    setTheme(ThemeResources.forPreset(store.settings.themePreset))
                    recreate()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun refreshSettings() {
        val s = store.settings
        findViewById<SeekBar>(R.id.timeoutSeek).progress = (s.menuTimeoutSeconds - 3).coerceIn(0, 22)
        findViewById<TextView>(R.id.timeoutValue).text = "${s.menuTimeoutSeconds} s"
        findViewById<Switch>(R.id.hapticsSwitch).isChecked = s.haptics
        findViewById<Switch>(R.id.trackpadSwitch).isChecked = s.cursor.trackpadEnabled
        findViewById<SeekBar>(R.id.cursorSpeedSeek).progress = ((s.cursor.speed * 10f).toInt() - 4).coerceIn(0, 31)
        findViewById<TextView>(R.id.cursorSpeedValue).text = String.format("%.1f×", s.cursor.speed)
        findViewById<Switch>(R.id.invertX).isChecked = s.cursor.invertX
        findViewById<Switch>(R.id.invertY).isChecked = s.cursor.invertY
        findViewById<SeekBar>(R.id.cursorHideSeek).progress = (s.cursor.autoHideSeconds - 2).coerceIn(0, 28)
        findViewById<TextView>(R.id.cursorHideValue).text = "${s.cursor.autoHideSeconds} s"
        findViewById<Switch>(R.id.realMouse).isChecked = s.cursor.realMouseInjection

        val modes = findViewById<LinearLayout>(R.id.launcherModes)
        for (i in 0 until modes.childCount) {
            val btn = modes.getChildAt(i) as Button
            styleToggle(btn, btn.text.toString().lowercase() == s.launcherMode)
        }
        findViewById<EditText>(R.id.aiUrl).setText(s.aiBaseUrl)
        findViewById<EditText>(R.id.aiModel).setText(s.aiModel)
        val keyField = findViewById<EditText>(R.id.aiKey)
        if (keyField.text.isEmpty() && store.getApiKey().isNotEmpty()) {
            keyField.setText("saved-key-placeholder")
            keyField.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            keyField.tag = "placeholder"
        }
    }

    // -------------------------------------------------------------- Helpers

    private fun styleToggle(button: Button, selected: Boolean) {
        button.setBackgroundResource(if (selected) R.drawable.btn_primary else R.drawable.btn_secondary)
        button.setTextColor(if (selected) Color.WHITE else themeColor(R.attr.raizoText))
    }

    private fun setSwatch(view: View, color: Int) {
        view.background = roundedBox(color, themeColor(R.attr.raizoBorder), 10f)
    }

    private fun roundedBox(fill: Int, stroke: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * resources.displayMetrics.density
            setColor(fill)
            setStroke(dp(1), stroke)
        }

    private fun bindSeek(id: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
        findViewById<SeekBar>(id).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser || rendering) return
                onChange((min + progress).coerceIn(min, max))
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })
    }

    private fun bindSwitch(id: Int, onChange: (Boolean) -> Unit) {
        findViewById<Switch>(id).setOnCheckedChangeListener { _, checked ->
            if (!rendering) onChange(checked)
        }
    }

    private fun showColorPicker(initial: Int, onPick: (Int) -> Unit) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(10))
        }
        val preview = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply {
                bottomMargin = dp(10)
            }
            background = roundedBox(initial, themeColor(R.attr.raizoBorder), 12f)
        }
        panel.addView(preview)
        val seeks = mutableListOf<SeekBar>()
        val names = listOf("Red", "Green", "Blue")
        val initialParts = listOf(Color.red(initial), Color.green(initial), Color.blue(initial))
        for (i in 0..2) {
            panel.addView(TextView(this).apply { text = names[i]; textSize = 13f })
            val seek = SeekBar(this).apply { max = 255; progress = initialParts[i] }
            seeks.add(seek)
            panel.addView(seek)
        }
        val update = {
            val color = Color.rgb(seeks[0].progress, seeks[1].progress, seeks[2].progress)
            preview.background = roundedBox(color, themeColor(R.attr.raizoBorder), 12f)
        }
        seeks.forEach { s ->
            s.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) = update()
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.color_picker_title)
            .setView(panel)
            .setPositiveButton(R.string.ok) { _, _ ->
                onPick(Color.rgb(seeks[0].progress, seeks[1].progress, seeks[2].progress))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun themeColor(attr: Int): Int {
        val arr = theme.obtainStyledAttributes(intArrayOf(attr))
        val color = arr.getColor(0, Color.WHITE)
        arr.recycle()
        return color
    }

    private fun themeDrawable(attr: Int): android.graphics.drawable.Drawable {
        val arr = theme.obtainStyledAttributes(intArrayOf(attr))
        val resId = arr.getResourceId(0, R.drawable.btn_primary)
        arr.recycle()
        return ContextCompat.getDrawable(this, resId)!!
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val KEY_TAB = "tab"
        private const val KEY_A11Y_PROMPTED = "a11y_prompted"
        private const val REQUEST_NOTIFICATIONS = 4101
        private const val REQUEST_BACKUP = 4102
        private const val REQUEST_RESTORE = 4103
    }
}
