package com.raizo.standingfromtheedge.launcher

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.raizo.standingfromtheedge.R
import com.raizo.standingfromtheedge.settings.SettingsStore
import com.raizo.standingfromtheedge.settings.ThemePalette
import com.raizo.standingfromtheedge.settings.ThemeResources

/**
 * Activity launched from the App launcher slice so the app list works cleanly
 * from an overlay, styled with the active Modern Blue / theme palette.
 */
class AppPickerActivity : Activity() {
    private var apps: List<AppLauncher.AppEntry> = emptyList()
    private var visible: List<AppLauncher.AppEntry> = emptyList()
    private lateinit var adapter: AppListAdapter
    private lateinit var palette: ThemePalette

    override fun onCreate(savedInstanceState: Bundle?) {
        val store = SettingsStore.get()
        palette = ThemePalette.byId(store.settings.themePreset)
        setTheme(ThemeResources.forPreset(palette.id))
        super.onCreate(savedInstanceState)

        apps = AppLauncher.installedApps(this)
        if (apps.isEmpty()) {
            Toast.makeText(this, R.string.no_apps_found, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        visible = apps

        val d = resources.displayMetrics.density
        val pad = (14f * d).toInt()

        val search = EditText(this).apply {
            hint = getString(R.string.pick_app_search)
            isSingleLine = true
            setBackgroundResource(R.drawable.input_bg)
            setTextColor(palette.text)
            setHintTextColor(palette.muted)
            setPadding(pad, (12f * d).toInt(), pad, (12f * d).toInt())
        }
        val list = ListView(this).apply {
            dividerHeight = 0
            setPadding(0, (8f * d).toInt(), 0, (12f * d).toInt())
            clipToPadding = false
        }
        adapter = AppListAdapter()
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            val entry = visible[position]
            AppLauncher.launch(this, entry.packageName, store.settings.launcherMode)
            finish()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.background)
            setPadding(pad, pad, pad, 0)
            fitsSystemWindows = true
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.pick_app)
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.text)
            setPadding(0, 0, 0, (10f * d).toInt())
        })
        root.addView(search, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(list, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim()?.lowercase() ?: ""
                visible = if (query.isEmpty()) apps
                else apps.filter { it.label.lowercase().contains(query) }
                adapter.notifyDataSetChanged()
            }
        })
    }

    private inner class AppListAdapter : BaseAdapter() {
        override fun getCount(): Int = visible.size
        override fun getItem(position: Int): Any = visible[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val d = resources.displayMetrics.density
            val entry = visible[position]
            val row = convertView as? LinearLayout ?: LinearLayout(this@AppPickerActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((10f * d).toInt(), (10f * d).toInt(), (10f * d).toInt(), (10f * d).toInt())
                addView(ImageView(this@AppPickerActivity).apply {
                    val iconPx = (40f * d).toInt()
                    layoutParams = LinearLayout.LayoutParams(iconPx, iconPx)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                })
                addView(TextView(this@AppPickerActivity).apply {
                    textSize = 14.5f
                    setTextColor(palette.text)
                    setPadding((14f * d).toInt(), 0, 0, 0)
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                ))
            }
            val icon = row.getChildAt(0) as ImageView
            val label = row.getChildAt(1) as TextView
            label.text = entry.label
            val appIcon = runCatching { packageManager.getApplicationIcon(entry.packageName) }
                .getOrNull() ?: getDrawable(android.R.drawable.sym_def_app_icon)
            icon.setImageDrawable(appIcon)
            return row
        }
    }
}
