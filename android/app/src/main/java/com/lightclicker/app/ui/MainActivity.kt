package com.lightclicker.app.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.lightclicker.app.R
import com.lightclicker.app.data.ClickPoint
import com.lightclicker.app.data.ClickPreset
import com.lightclicker.app.data.JitterConfig
import com.lightclicker.app.data.OverlayOpacity
import com.lightclicker.app.data.PresetRepository
import com.lightclicker.app.data.RunState
import com.lightclicker.app.data.StopMode
import com.lightclicker.app.engine.ClickController
import com.lightclicker.app.engine.ClickStatusSnapshot
import com.lightclicker.app.service.ClickAccessibilityService
import java.util.UUID

class MainActivity : AppCompatActivity(), ClickController.Listener {

    private lateinit var repository: PresetRepository
    private lateinit var presetAdapter: PresetAdapter

    private lateinit var tvServiceBadge: TextView
    private lateinit var tvRunBadge: TextView
    private lateinit var tvLiveStats: TextView
    private lateinit var btnToggleOverlay: MaterialButton
    private lateinit var btnOpenAccessibility: MaterialButton
    private lateinit var btnPermissionGuide: MaterialButton
    private lateinit var tvOpacityPercent: TextView
    private lateinit var sbOverlayOpacity: SeekBar

    private lateinit var tvActivePresetLabel: TextView
    private lateinit var tvPointsSummary: TextView
    private lateinit var etDefaultInterval: EditText
    private lateinit var etDefaultPress: EditText
    private lateinit var rgStopMode: RadioGroup
    private lateinit var rbStopInfinite: RadioButton
    private lateinit var rbStopCycles: RadioButton
    private lateinit var rbStopDuration: RadioButton
    private lateinit var layoutStopValue: LinearLayout
    private lateinit var tvStopValueLabel: TextView
    private lateinit var etStopValue: EditText
    private lateinit var tvStopValueUnit: TextView
    private lateinit var swJitter: SwitchMaterial
    private lateinit var layoutJitterParams: LinearLayout
    private lateinit var etTimeJitter: EditText
    private lateinit var etPosJitter: EditText
    private lateinit var btnApplyPreset: MaterialButton
    private lateinit var btnSaveAsPreset: MaterialButton
    private lateinit var btnNewPreset: MaterialButton
    private lateinit var rvPresets: RecyclerView

    private var activePreset: ClickPreset = PresetRepository.defaultPresets().first()
    private var loadedIntervalText: String = ""
    private var loadedPressText: String = ""
    private var syncingOpacityUi = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repository = PresetRepository(this)
        bindViews()
        applyEdgeToEdgeInsets()
        setupListeners()
        setupPresetsList()

        activePreset = repository.getActivePreset()
        populateForm(activePreset)
        syncOpacityUi(repository.getOverlayOpacityPercent())
        refreshPresetList()
    }

    override fun onStart() {
        super.onStart()
        ClickController.addListener(this)
    }

    override fun onResume() {
        super.onResume()
        val latest = repository.getActivePreset()
        activePreset = latest
        populateForm(latest)
        syncOpacityUi(repository.getOverlayOpacityPercent())
        refreshPresetList()
        renderStatus(ClickController.current)
    }

    override fun onStop() {
        ClickController.removeListener(this)
        super.onStop()
    }

    override fun onStatusChanged(snapshot: ClickStatusSnapshot) {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            renderStatus(snapshot)
            val svcPreset = snapshot.activePreset
            if (svcPreset != null && svcPreset.points.size != activePreset.points.size) {
                activePreset = svcPreset
                tvPointsSummary.text =
                    "点位数：${svcPreset.points.size}（开启悬浮球后可拖动位置，点击圆点可单独改参数）"
                refreshPresetList()
            } else if (svcPreset != null && svcPreset.id == activePreset.id && svcPreset.updatedAtMs != activePreset.updatedAtMs) {
                activePreset = svcPreset
                refreshPresetList()
            }
            if (snapshot.serviceConnected) {
                syncOpacityUi(snapshot.overlayOpacityPercent)
            }
        }
    }

    private fun bindViews() {
        tvServiceBadge = findViewById(R.id.tvServiceBadge)
        tvRunBadge = findViewById(R.id.tvRunBadge)
        tvLiveStats = findViewById(R.id.tvLiveStats)
        btnToggleOverlay = findViewById(R.id.btnToggleOverlay)
        btnOpenAccessibility = findViewById(R.id.btnOpenAccessibility)
        btnPermissionGuide = findViewById(R.id.btnPermissionGuide)
        tvOpacityPercent = findViewById(R.id.tvOpacityPercent)
        sbOverlayOpacity = findViewById(R.id.sbOverlayOpacity)

        tvActivePresetLabel = findViewById(R.id.tvActivePresetLabel)
        tvPointsSummary = findViewById(R.id.tvPointsSummary)
        etDefaultInterval = findViewById(R.id.etDefaultInterval)
        etDefaultPress = findViewById(R.id.etDefaultPress)
        rgStopMode = findViewById(R.id.rgStopMode)
        rbStopInfinite = findViewById(R.id.rbStopInfinite)
        rbStopCycles = findViewById(R.id.rbStopCycles)
        rbStopDuration = findViewById(R.id.rbStopDuration)
        layoutStopValue = findViewById(R.id.layoutStopValue)
        tvStopValueLabel = findViewById(R.id.tvStopValueLabel)
        etStopValue = findViewById(R.id.etStopValue)
        tvStopValueUnit = findViewById(R.id.tvStopValueUnit)
        swJitter = findViewById(R.id.swJitter)
        layoutJitterParams = findViewById(R.id.layoutJitterParams)
        etTimeJitter = findViewById(R.id.etTimeJitter)
        etPosJitter = findViewById(R.id.etPosJitter)
        btnApplyPreset = findViewById(R.id.btnApplyPreset)
        btnSaveAsPreset = findViewById(R.id.btnSaveAsPreset)
        btnNewPreset = findViewById(R.id.btnNewPreset)
        rvPresets = findViewById(R.id.rvPresets)
    }

    private fun applyEdgeToEdgeInsets() {
        val scroll = findViewById<ScrollView>(R.id.rootScroll)
        val baseTop = scroll.paddingTop
        val baseBottom = scroll.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(view.paddingLeft, baseTop + bars.top, view.paddingRight, baseBottom + bars.bottom)
            insets
        }
    }

    private fun setupListeners() {
        btnOpenAccessibility.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "无法直接打开无障碍设置，请前往系统设置手动开启", Toast.LENGTH_LONG).show()
            }
        }

        btnPermissionGuide.setOnClickListener { showPermissionGuideDialog() }

        sbOverlayOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (syncingOpacityUi || !fromUser) return
                val percent = OverlayOpacity.clampPercent(OverlayOpacity.MIN_PERCENT + progress)
                tvOpacityPercent.text = "$percent%"
                val service = ClickAccessibilityService.instance
                if (service != null) {
                    service.applyOpacityFromUi(percent)
                } else {
                    repository.setOverlayOpacityPercent(percent)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        btnToggleOverlay.setOnClickListener {
            val service = ClickAccessibilityService.instance
            if (service == null) {
                showPermissionGuideDialog()
                Toast.makeText(this, "请先开启「轻点连点器」无障碍服务", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (ClickController.current.overlayVisible) {
                service.hideOverlay()
            } else {
                val updated = buildPresetFromForm(activePreset)
                applyPresetEverywhere(updated, showToast = false)
                service.showOverlay()
            }
        }

        rgStopMode.setOnCheckedChangeListener { _, checkedId ->
            updateStopValueVisibility(checkedId)
        }

        swJitter.setOnCheckedChangeListener { _, checked ->
            layoutJitterParams.visibility = if (checked) View.VISIBLE else View.GONE
        }

        btnApplyPreset.setOnClickListener {
            val updated = buildPresetFromForm(activePreset)
            applyPresetEverywhere(updated, showToast = true)
        }

        btnSaveAsPreset.setOnClickListener {
            showNameDialog(title = "另存为新方案", initialName = "${activePreset.name} 副本") { newName ->
                val clonedPoints = activePreset.points.map { it.copy(id = UUID.randomUUID().toString()) }
                val newPreset = buildPresetFromForm(
                    activePreset.copy(id = UUID.randomUUID().toString(), name = newName, points = clonedPoints)
                )
                applyPresetEverywhere(newPreset, showToast = true)
            }
        }

        btnNewPreset.setOnClickListener {
            showNameDialog(title = "新建连点方案", initialName = "") { name ->
                val preset = ClickPreset(
                    name = name,
                    points = listOf(
                        ClickPoint(
                            order = 1,
                            normX = 0.50f,
                            normY = 0.55f,
                            intervalMs = ClickPoint.DEFAULT_INTERVAL_MS,
                            pressDurationMs = ClickPoint.DEFAULT_PRESS_DURATION_MS
                        )
                    )
                )
                applyPresetEverywhere(preset, showToast = true)
            }
        }
    }

    private fun setupPresetsList() {
        presetAdapter = PresetAdapter(
            onSelect = { preset ->
                activePreset = preset
                repository.setActivePresetId(preset.id)
                ClickAccessibilityService.instance?.applyPresetFromUi(preset)
                populateForm(preset)
                refreshPresetList()
                Toast.makeText(this, "已切换至「${preset.name}」", Toast.LENGTH_SHORT).show()
            },
            onRename = { preset ->
                showNameDialog(title = "重命名方案", initialName = preset.name) { newName ->
                    val renamed = preset.copy(name = newName).sanitized()
                    repository.upsertPreset(renamed)
                    if (activePreset.id == renamed.id) {
                        activePreset = renamed
                        ClickAccessibilityService.instance?.applyPresetFromUi(renamed)
                        populateForm(renamed)
                    }
                    refreshPresetList()
                }
            },
            onDelete = { preset ->
                MaterialAlertDialogBuilder(this)
                    .setTitle("删除方案")
                    .setMessage("确认删除「${preset.name}」吗？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("删除") { _, _ ->
                        repository.deletePreset(preset.id)
                        activePreset = repository.getActivePreset()
                        ClickAccessibilityService.instance?.applyPresetFromUi(activePreset)
                        populateForm(activePreset)
                        refreshPresetList()
                    }
                    .show()
            }
        )
        rvPresets.layoutManager = LinearLayoutManager(this)
        rvPresets.adapter = presetAdapter
    }

    private fun renderStatus(snapshot: ClickStatusSnapshot) {
        val connected = snapshot.serviceConnected || ClickAccessibilityService.instance != null
        if (connected) {
            tvServiceBadge.text = getString(R.string.status_service_on)
            tvServiceBadge.setBackgroundResource(R.drawable.bg_badge_status_ok)
            tvServiceBadge.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
            btnOpenAccessibility.text = "无障碍设置"
        } else {
            tvServiceBadge.text = getString(R.string.status_service_off)
            tvServiceBadge.setBackgroundResource(R.drawable.bg_badge_status_off)
            tvServiceBadge.setTextColor(ContextCompat.getColor(this, R.color.status_off))
            btnOpenAccessibility.text = getString(R.string.btn_open_accessibility)
        }

        when (snapshot.runState) {
            RunState.IDLE -> {
                tvRunBadge.text = getString(R.string.status_run_idle)
                tvRunBadge.setBackgroundResource(R.drawable.bg_badge_status_off)
                tvRunBadge.setTextColor(ContextCompat.getColor(this, R.color.status_off))
            }
            RunState.RUNNING -> {
                tvRunBadge.text = getString(R.string.status_run_running)
                tvRunBadge.setBackgroundResource(R.drawable.bg_badge_status_ok)
                tvRunBadge.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
            }
            RunState.PAUSED -> {
                tvRunBadge.text = getString(R.string.status_run_paused)
                tvRunBadge.setBackgroundResource(R.drawable.bg_badge_status_warn)
                tvRunBadge.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
            }
        }

        if (snapshot.overlayVisible) {
            btnToggleOverlay.text = getString(R.string.btn_hide_overlay)
            btnToggleOverlay.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.text_primary))
            tvLiveStats.text = "已累计点击 ${snapshot.clickCount} 次 · 完成 ${snapshot.cycleCount} 轮 · 点位 ${snapshot.activePointCount} 个\n返回任意 App 拖动小圆球，点击展开操作菜单与透明度调节。"
        } else {
            btnToggleOverlay.text = getString(R.string.btn_show_overlay)
            btnToggleOverlay.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_primary))
            tvLiveStats.text = if (connected) {
                "服务已就绪。呼出后默认为小圆球（30% 不透明度），点击可展开列表。"
            } else {
                "仅需开启「无障碍服务」（无需悬浮窗权限、无联网权限），即可呼出悬浮球。"
            }
        }
    }

    private fun syncOpacityUi(percent: Int) {
        val clamped = OverlayOpacity.clampPercent(percent)
        tvOpacityPercent.text = "$clamped%"
        val desiredProgress = clamped - OverlayOpacity.MIN_PERCENT
        if (sbOverlayOpacity.progress != desiredProgress) {
            syncingOpacityUi = true
            sbOverlayOpacity.progress = desiredProgress
            syncingOpacityUi = false
        }
    }

    private fun populateForm(preset: ClickPreset) {
        tvActivePresetLabel.text = preset.name
        tvPointsSummary.text =
            "点位数：${preset.points.size}（开启悬浮条后可拖动位置，点击圆点可单独改参数）"

        val firstPoint = preset.points.firstOrNull()
        loadedIntervalText = (firstPoint?.intervalMs ?: ClickPoint.DEFAULT_INTERVAL_MS).toString()
        loadedPressText = (firstPoint?.pressDurationMs ?: ClickPoint.DEFAULT_PRESS_DURATION_MS).toString()
        etDefaultInterval.setText(loadedIntervalText)
        etDefaultPress.setText(loadedPressText)

        when (preset.stopMode) {
            StopMode.INFINITE -> {
                rbStopInfinite.isChecked = true
                updateStopValueVisibility(R.id.rbStopInfinite)
            }
            StopMode.MAX_CYCLES -> {
                rbStopCycles.isChecked = true
                updateStopValueVisibility(R.id.rbStopCycles)
                etStopValue.setText(preset.maxCycles.toString())
            }
            StopMode.DURATION_SECONDS -> {
                rbStopDuration.isChecked = true
                updateStopValueVisibility(R.id.rbStopDuration)
                etStopValue.setText(preset.durationSeconds.toString())
            }
        }

        swJitter.isChecked = preset.jitter.enabled
        layoutJitterParams.visibility = if (preset.jitter.enabled) View.VISIBLE else View.GONE
        etTimeJitter.setText(preset.jitter.timeJitterMs.toString())
        etPosJitter.setText(preset.jitter.positionJitterPx.toString())
    }

    private fun updateStopValueVisibility(checkedId: Int) {
        when (checkedId) {
            R.id.rbStopCycles -> {
                layoutStopValue.visibility = View.VISIBLE
                tvStopValueLabel.text = "目标轮次："
                tvStopValueUnit.text = "轮"
                if (etStopValue.text.isNullOrBlank()) {
                    etStopValue.setText(activePreset.maxCycles.toString())
                }
            }
            R.id.rbStopDuration -> {
                layoutStopValue.visibility = View.VISIBLE
                tvStopValueLabel.text = "运行时长："
                tvStopValueUnit.text = "秒"
                if (etStopValue.text.isNullOrBlank()) {
                    etStopValue.setText(activePreset.durationSeconds.toString())
                }
            }
            else -> layoutStopValue.visibility = View.GONE
        }
    }

    private fun buildPresetFromForm(base: ClickPreset): ClickPreset {
        val intervalRaw = etDefaultInterval.text.toString().trim()
        val pressRaw = etDefaultPress.text.toString().trim()
        val intervalChanged = intervalRaw != loadedIntervalText && intervalRaw.isNotEmpty()
        val pressChanged = pressRaw != loadedPressText && pressRaw.isNotEmpty()

        val intervalVal = intervalRaw.toLongOrNull() ?: ClickPoint.DEFAULT_INTERVAL_MS
        val pressVal = pressRaw.toLongOrNull() ?: ClickPoint.DEFAULT_PRESS_DURATION_MS

        val updatedPoints = base.points.map { pt ->
            pt.copy(
                intervalMs = if (intervalChanged || base.points.size == 1) intervalVal else pt.intervalMs,
                pressDurationMs = if (pressChanged || base.points.size == 1) pressVal else pt.pressDurationMs
            )
        }

        val stopMode = when (rgStopMode.checkedRadioButtonId) {
            R.id.rbStopCycles -> StopMode.MAX_CYCLES
            R.id.rbStopDuration -> StopMode.DURATION_SECONDS
            else -> StopMode.INFINITE
        }
        val stopNum = etStopValue.text.toString().toIntOrNull()

        return base.copy(
            points = updatedPoints,
            stopMode = stopMode,
            maxCycles = if (stopMode == StopMode.MAX_CYCLES && stopNum != null) stopNum else base.maxCycles,
            durationSeconds = if (stopMode == StopMode.DURATION_SECONDS && stopNum != null) stopNum else base.durationSeconds,
            jitter = JitterConfig(
                enabled = swJitter.isChecked,
                timeJitterMs = etTimeJitter.text.toString().toLongOrNull() ?: base.jitter.timeJitterMs,
                positionJitterPx = etPosJitter.text.toString().toIntOrNull() ?: base.jitter.positionJitterPx
            )
        ).sanitized()
    }

    private fun applyPresetEverywhere(preset: ClickPreset, showToast: Boolean) {
        val saved = repository.upsertPreset(preset)
        activePreset = saved
        ClickAccessibilityService.instance?.applyPresetFromUi(saved)
        populateForm(saved)
        refreshPresetList()
        if (showToast) {
            Toast.makeText(this, "已保存「${saved.name}」", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshPresetList() {
        val all = repository.loadPresets()
        presetAdapter.submit(all, activePreset.id)
    }

    private fun showNameDialog(title: String, initialName: String, onConfirm: (String) -> Unit) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_preset_edit, null)
        val et = view.findViewById<EditText>(R.id.etPresetName)
        et.setText(initialName)
        et.setSelection(initialName.length)

        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(view)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定") { _, _ ->
                val name = et.text.toString().trim().ifEmpty { "未命名方案" }
                onConfirm(name)
            }
            .show()
    }

    private fun showPermissionGuideDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_permission_guide, null)
        MaterialAlertDialogBuilder(this)
            .setTitle("权限与安卓 13+ 设置指引")
            .setView(view)
            .setNeutralButton("打开应用信息") { _, _ ->
                try {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", packageName, null)
                        }
                    )
                } catch (_: Exception) {
                }
            }
            .setNegativeButton("关闭", null)
            .setPositiveButton("去开无障碍") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (_: Exception) {
                }
            }
            .show()
    }
}
