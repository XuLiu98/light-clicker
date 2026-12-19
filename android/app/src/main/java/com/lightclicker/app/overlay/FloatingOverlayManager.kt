package com.lightclicker.app.overlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.util.DisplayMetrics
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.ImageViewCompat
import com.lightclicker.app.R
import com.lightclicker.app.data.ClickPoint
import com.lightclicker.app.data.ClickPreset
import com.lightclicker.app.data.JitterConfig
import com.lightclicker.app.data.OverlayOpacity
import com.lightclicker.app.data.RunState
import com.lightclicker.app.data.StopMode
import kotlin.math.abs
import kotlin.math.roundToInt

class FloatingOverlayManager(
    private val service: AccessibilityService,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onPlayPauseRequested()
        fun onStopRequested()
        fun onAddPointRequested()
        fun onRemoveLastPointRequested()
        fun onCloseRequested()
        fun onPresetUpdated(preset: ClickPreset)
        fun onOpacityChanged(percent: Int)
        fun onExpandedChanged(expanded: Boolean)
        fun getActivePreset(): ClickPreset
    }

    private val themedContext: Context = ContextThemeWrapper(service, R.style.Theme_LightClicker)
    private val inflater: LayoutInflater = LayoutInflater.from(themedContext)
    private val windowManager: WindowManager =
        service.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val density = service.resources.displayMetrics.density
    private val badgeSizePx = (48f * density).roundToInt()
    private val ballSizePx = (42f * density).roundToInt()
    private val estimatedPanelWidthPx = (184f * density).roundToInt()
    private val estimatedPanelHeightPx = (330f * density).roundToInt()
    private val touchSlop = ViewConfiguration.get(themedContext).scaledTouchSlop

    private var ballView: View? = null
    private var ballParams: WindowManager.LayoutParams? = null
    private var controlBarView: View? = null
    private var controlBarParams: WindowManager.LayoutParams? = null
    private var activeModalView: View? = null

    private var anchorX: Int = (14f * density).roundToInt()
    private var anchorY: Int = 0
    private var hasAnchor: Boolean = false

    private data class BadgeEntry(
        val pointId: String,
        val view: TriggerBadgeView,
        val params: WindowManager.LayoutParams
    )

    private val badgeEntries = LinkedHashMap<String, BadgeEntry>()
    private var isVisible = false
    private var isExpanded = false
    private var isClickingMode = false
    private var currentRunState: RunState = RunState.IDLE
    private var currentClickCount: Int = 0
    private var currentPulsingId: String? = null
    private var opacityPercent: Int = OverlayOpacity.DEFAULT_PERCENT
    private var syncingOpacitySlider = false

    fun isOverlayVisible(): Boolean = isVisible

    fun isPanelExpanded(): Boolean = isExpanded

    fun getOpacityPercent(): Int = opacityPercent

    fun screenSizePx(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            Pair(bounds.width().coerceAtLeast(1), bounds.height().coerceAtLeast(1))
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(dm)
            Pair(dm.widthPixels.coerceAtLeast(1), dm.heightPixels.coerceAtLeast(1))
        }
    }

    fun show(preset: ClickPreset, initialOpacityPercent: Int) {
        opacityPercent = OverlayOpacity.clampPercent(initialOpacityPercent)
        if (!hasAnchor) {
            val (_, screenH) = screenSizePx()
            anchorX = (14f * density).roundToInt()
            anchorY = (screenH * 0.28f).roundToInt()
            hasAnchor = true
        }
        if (!isVisible) {
            isVisible = true
            isExpanded = false
            removeControlBar()
            addFloatingBall()
            callbacks.onExpandedChanged(false)
        }
        renderPoints(preset)
        updateControlBarState(currentRunState, currentClickCount)
        applyOpacityInternal(opacityPercent)
    }

    fun hide() {
        dismissModal()
        removeAllBadges()
        removeControlBar()
        removeFloatingBall()
        isVisible = false
        isExpanded = false
        isClickingMode = false
        currentPulsingId = null
        callbacks.onExpandedChanged(false)
    }

    fun expandPanel() {
        if (!isVisible || isExpanded) return
        removeFloatingBall()
        addControlPanel()
        isExpanded = true
        updateControlBarState(currentRunState, currentClickCount)
        applyOpacityInternal(opacityPercent)
        callbacks.onExpandedChanged(true)
    }

    fun collapseToBall() {
        if (!isVisible || !isExpanded) return
        dismissModal()
        removeControlBar()
        addFloatingBall()
        isExpanded = false
        updateBallAppearance(currentRunState)
        applyOpacityInternal(opacityPercent)
        callbacks.onExpandedChanged(false)
    }

    fun setOpacityPercent(percent: Int) {
        val clamped = OverlayOpacity.clampPercent(percent)
        opacityPercent = clamped
        applyOpacityInternal(clamped)
    }

    private fun applyOpacityInternal(percent: Int) {
        val idleAlpha = OverlayOpacity.ballOrBadgeIdleAlpha(percent)
        val runningBadgeAlpha = OverlayOpacity.badgeRunningAlpha(percent)
        val panelAlpha = OverlayOpacity.expandedPanelAlpha(percent)

        ballView?.let { v ->
            ballParams?.let { p ->
                p.alpha = idleAlpha
                safeUpdateLayout(v, p)
            }
        }

        controlBarView?.let { bar ->
            controlBarParams?.let { p ->
                p.alpha = panelAlpha
                safeUpdateLayout(bar, p)
            }
            val tvOpacity = bar.findViewById<TextView>(R.id.tvBarOpacityValue)
            val sbOpacity = bar.findViewById<SeekBar>(R.id.sbBarOpacity)
            tvOpacity.text = "$percent%"
            val desiredProgress = percent - OverlayOpacity.MIN_PERCENT
            if (sbOpacity.progress != desiredProgress) {
                syncingOpacitySlider = true
                sbOpacity.progress = desiredProgress
                syncingOpacitySlider = false
            }
        }

        badgeEntries.values.forEach { entry ->
            entry.params.alpha = if (isClickingMode) runningBadgeAlpha else idleAlpha
            safeUpdateLayout(entry.view, entry.params)
        }
    }

    fun renderPoints(preset: ClickPreset) {
        if (!isVisible) return
        val existingIds = badgeEntries.keys.toList()
        val wantedIds = preset.points.map { it.id }.toSet()

        for (id in existingIds) {
            if (id !in wantedIds) {
                badgeEntries.remove(id)?.let { safeRemoveView(it.view) }
            }
        }

        val (screenW, screenH) = screenSizePx()
        preset.points.forEach { pt ->
            val existing = badgeEntries[pt.id]
            if (existing != null) {
                existing.view.updatePointState(pt.order, pt.enabled)
                val targetX = (pt.normX * screenW - badgeSizePx / 2f)
                    .roundToInt()
                    .coerceIn(0, (screenW - badgeSizePx).coerceAtLeast(0))
                val targetY = (pt.normY * screenH - badgeSizePx / 2f)
                    .roundToInt()
                    .coerceIn(0, (screenH - badgeSizePx).coerceAtLeast(0))
                existing.params.x = targetX
                existing.params.y = targetY
                safeUpdateLayout(existing.view, existing.params)
            } else {
                addBadge(pt, screenW, screenH)
            }
        }
    }

    fun setClickingMode(clicking: Boolean) {
        isClickingMode = clicking
        if (clicking) {
            dismissModal()
        }
        val targetAlpha = if (clicking) {
            OverlayOpacity.badgeRunningAlpha(opacityPercent)
        } else {
            OverlayOpacity.ballOrBadgeIdleAlpha(opacityPercent)
        }
        badgeEntries.values.forEach { entry ->
            entry.view.isClickingMode = clicking
            if (clicking) {
                entry.params.flags = entry.params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                entry.params.flags = entry.params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                entry.view.isPulsing = false
            }
            entry.params.alpha = targetAlpha
            safeUpdateLayout(entry.view, entry.params)
        }
        if (!clicking) {
            currentPulsingId = null
        }
    }

    fun highlightPoint(pointId: String?) {
        val prev = currentPulsingId
        if (prev != null && prev != pointId) {
            badgeEntries[prev]?.view?.isPulsing = false
        }
        currentPulsingId = pointId
        if (pointId != null) {
            val view = badgeEntries[pointId]?.view ?: return
            view.isPulsing = true
            view.postDelayed({
                if (currentPulsingId == pointId) {
                    view.isPulsing = false
                }
            }, 140L)
        }
    }

    fun pointCenterOnScreen(point: ClickPoint): Pair<Float, Float> {
        val entry = badgeEntries[point.id]
        if (entry != null && entry.view.isAttachedToWindow && entry.view.width > 0 && entry.view.height > 0) {
            val loc = IntArray(2)
            entry.view.getLocationOnScreen(loc)
            return Pair(loc[0] + entry.view.width / 2f, loc[1] + entry.view.height / 2f)
        }
        val (screenW, screenH) = screenSizePx()
        return Pair(point.normX * screenW, point.normY * screenH)
    }

    fun updateControlBarState(runState: RunState, clickCount: Int) {
        currentRunState = runState
        currentClickCount = clickCount
        updateBallAppearance(runState)

        val bar = controlBarView ?: return
        val tvCount = bar.findViewById<TextView>(R.id.tvBarCount)
        val btnPlayPause = bar.findViewById<LinearLayout>(R.id.btnBarPlayPause)
        val ivPlayPause = bar.findViewById<ImageView>(R.id.ivBarPlayPause)
        val tvPlayPause = bar.findViewById<TextView>(R.id.tvBarPlayPause)
        val btnStop = bar.findViewById<LinearLayout>(R.id.btnBarStop)
        val btnAdd = bar.findViewById<LinearLayout>(R.id.btnBarAddPoint)
        val btnRemove = bar.findViewById<LinearLayout>(R.id.btnBarRemovePoint)
        val btnSettings = bar.findViewById<LinearLayout>(R.id.btnBarSettings)

        tvCount.text = "${clickCount}次"

        when (runState) {
            RunState.IDLE -> {
                ivPlayPause.setImageResource(R.drawable.ic_play)
                ImageViewCompat.setImageTintList(ivPlayPause, ColorStateList.valueOf(Color.parseColor("#34D399")))
                tvPlayPause.text = "开始连点"
                btnPlayPause.isEnabled = true
                btnStop.visibility = View.GONE
                setRowEnabled(btnAdd, true)
                setRowEnabled(btnRemove, true)
                setRowEnabled(btnSettings, true)
            }
            RunState.RUNNING -> {
                ivPlayPause.setImageResource(R.drawable.ic_pause)
                ImageViewCompat.setImageTintList(ivPlayPause, ColorStateList.valueOf(Color.parseColor("#FBBF24")))
                tvPlayPause.text = "暂停连点"
                btnPlayPause.isEnabled = true
                btnStop.visibility = View.VISIBLE
                setRowEnabled(btnAdd, false)
                setRowEnabled(btnRemove, false)
                setRowEnabled(btnSettings, false)
            }
            RunState.PAUSED -> {
                ivPlayPause.setImageResource(R.drawable.ic_play)
                ImageViewCompat.setImageTintList(ivPlayPause, ColorStateList.valueOf(Color.parseColor("#34D399")))
                tvPlayPause.text = "继续连点"
                btnPlayPause.isEnabled = true
                btnStop.visibility = View.VISIBLE
                setRowEnabled(btnAdd, true)
                setRowEnabled(btnRemove, true)
                setRowEnabled(btnSettings, true)
            }
        }
    }

    private fun setRowEnabled(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        view.alpha = if (enabled) 1f else 0.4f
    }

    private fun updateBallAppearance(runState: RunState) {
        val ball = ballView ?: return
        val icon = ball.findViewById<ImageView>(R.id.ivBallIcon)
        val tint = when (runState) {
            RunState.IDLE -> Color.parseColor("#5EEAD4")
            RunState.RUNNING -> Color.parseColor("#34D399")
            RunState.PAUSED -> Color.parseColor("#FBBF24")
        }
        ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(tint))
    }

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun addFloatingBall() {
        val ball = inflater.inflate(R.layout.overlay_floating_ball, null)
        val (sw, sh) = screenSizePx()
        anchorX = anchorX.coerceIn(0, (sw - ballSizePx).coerceAtLeast(0))
        anchorY = anchorY.coerceIn(0, (sh - ballSizePx).coerceAtLeast(0))

        val params = baseOverlayParams(width = ballSizePx, height = ballSizePx).apply {
            x = anchorX
            y = anchorY
            alpha = OverlayOpacity.ballOrBadgeIdleAlpha(opacityPercent)
        }

        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragging = false

        ball.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        val (curW, curH) = screenSizePx()
                        params.x = (initialX + dx.roundToInt()).coerceIn(0, (curW - ballSizePx).coerceAtLeast(0))
                        params.y = (initialY + dy.roundToInt()).coerceIn(0, (curH - ballSizePx).coerceAtLeast(0))
                        anchorX = params.x
                        anchorY = params.y
                        safeUpdateLayout(view, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        expandPanel()
                    }
                    true
                }
                else -> false
            }
        }

        safeAddView(ball, params)
        ballView = ball
        ballParams = params
        updateBallAppearance(currentRunState)
    }

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun addControlPanel() {
        val bar = inflater.inflate(R.layout.overlay_control_bar, null)
        val (sw, sh) = screenSizePx()
        val params = baseOverlayParams(
            width = WindowManager.LayoutParams.WRAP_CONTENT,
            height = WindowManager.LayoutParams.WRAP_CONTENT
        ).apply {
            x = anchorX.coerceIn(0, (sw - estimatedPanelWidthPx).coerceAtLeast(0))
            y = anchorY.coerceIn(0, (sh - estimatedPanelHeightPx).coerceAtLeast(0))
            alpha = OverlayOpacity.expandedPanelAlpha(opacityPercent)
        }

        val header = bar.findViewById<LinearLayout>(R.id.panelHeader)
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f

        header.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val (curW, curH) = screenSizePx()
                    val panelW = if (bar.width > 0) bar.width else estimatedPanelWidthPx
                    val panelH = if (bar.height > 0) bar.height else estimatedPanelHeightPx
                    params.x = (initialX + (event.rawX - downRawX).roundToInt()).coerceIn(0, (curW - panelW).coerceAtLeast(0))
                    params.y = (initialY + (event.rawY - downRawY).roundToInt()).coerceIn(0, (curH - panelH).coerceAtLeast(0))
                    anchorX = params.x
                    anchorY = params.y
                    safeUpdateLayout(bar, params)
                    true
                }
                else -> false
            }
        }

        bar.findViewById<LinearLayout>(R.id.btnBarPlayPause).setOnClickListener {
            callbacks.onPlayPauseRequested()
        }
        bar.findViewById<LinearLayout>(R.id.btnBarStop).setOnClickListener {
            callbacks.onStopRequested()
        }
        bar.findViewById<LinearLayout>(R.id.btnBarAddPoint).setOnClickListener {
            callbacks.onAddPointRequested()
        }
        bar.findViewById<LinearLayout>(R.id.btnBarRemovePoint).setOnClickListener {
            callbacks.onRemoveLastPointRequested()
        }
        bar.findViewById<LinearLayout>(R.id.btnBarSettings).setOnClickListener {
            showOverlaySettingsModal()
        }
        bar.findViewById<TextView>(R.id.btnBarCollapse).setOnClickListener {
            collapseToBall()
        }
        bar.findViewById<TextView>(R.id.btnBarClose).setOnClickListener {
            callbacks.onCloseRequested()
        }

        val tvOpacity = bar.findViewById<TextView>(R.id.tvBarOpacityValue)
        val sbOpacity = bar.findViewById<SeekBar>(R.id.sbBarOpacity)
        tvOpacity.text = "$opacityPercent%"
        sbOpacity.progress = opacityPercent - OverlayOpacity.MIN_PERCENT
        sbOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (syncingOpacitySlider || !fromUser) return
                val percent = OverlayOpacity.clampPercent(OverlayOpacity.MIN_PERCENT + progress)
                opacityPercent = percent
                tvOpacity.text = "$percent%"
                applyOpacityInternal(percent)
                callbacks.onOpacityChanged(percent)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        safeAddView(bar, params)
        bar.post {
            val (curW, curH) = screenSizePx()
            val maxX = (curW - bar.width).coerceAtLeast(0)
            val maxY = (curH - bar.height).coerceAtLeast(0)
            val clampedX = params.x.coerceIn(0, maxX)
            val clampedY = params.y.coerceIn(0, maxY)
            if (clampedX != params.x || clampedY != params.y) {
                params.x = clampedX
                params.y = clampedY
                safeUpdateLayout(bar, params)
            }
        }
        controlBarView = bar
        controlBarParams = params
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addBadge(point: ClickPoint, screenW: Int, screenH: Int) {
        val badge = TriggerBadgeView(themedContext, point.order, point.enabled)
        badge.isClickingMode = isClickingMode

        val params = baseOverlayParams(width = badgeSizePx, height = badgeSizePx).apply {
            x = (point.normX * screenW - badgeSizePx / 2f)
                .roundToInt()
                .coerceIn(0, (screenW - badgeSizePx).coerceAtLeast(0))
            y = (point.normY * screenH - badgeSizePx / 2f)
                .roundToInt()
                .coerceIn(0, (screenH - badgeSizePx).coerceAtLeast(0))
            if (isClickingMode) {
                flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                alpha = OverlayOpacity.badgeRunningAlpha(opacityPercent)
            } else {
                alpha = OverlayOpacity.ballOrBadgeIdleAlpha(opacityPercent)
            }
        }

        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragging = false

        badge.setOnTouchListener { view, event ->
            if (isClickingMode) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        val (sw, sh) = screenSizePx()
                        params.x = (initialX + dx.roundToInt()).coerceIn(0, (sw - badgeSizePx).coerceAtLeast(0))
                        params.y = (initialY + dy.roundToInt()).coerceIn(0, (sh - badgeSizePx).coerceAtLeast(0))
                        safeUpdateLayout(view, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        persistBadgePosition(point.id, badge)
                    } else {
                        showPointEditModal(point.id)
                    }
                    true
                }
                else -> false
            }
        }

        safeAddView(badge, params)
        badgeEntries[point.id] = BadgeEntry(point.id, badge, params)
    }

    private fun persistBadgePosition(pointId: String, badge: View) {
        val (sw, sh) = screenSizePx()
        val loc = IntArray(2)
        badge.getLocationOnScreen(loc)
        val cx = loc[0] + badge.width / 2f
        val cy = loc[1] + badge.height / 2f
        val nx = (cx / sw).coerceIn(0.03f, 0.97f)
        val ny = (cy / sh).coerceIn(0.05f, 0.95f)

        val current = callbacks.getActivePreset()
        val updatedPoints = current.points.map {
            if (it.id == pointId) it.copy(normX = nx, normY = ny) else it
        }
        callbacks.onPresetUpdated(current.copy(points = updatedPoints))
    }

    @SuppressLint("InflateParams")
    private fun showPointEditModal(pointId: String) {
        dismissModal()
        val preset = callbacks.getActivePreset()
        val point = preset.points.firstOrNull { it.id == pointId } ?: return

        val root = inflater.inflate(R.layout.dialog_point_edit, null)
        val tvTitle = root.findViewById<TextView>(R.id.tvPointModalTitle)
        val etInterval = root.findViewById<EditText>(R.id.etPointInterval)
        val etPress = root.findViewById<EditText>(R.id.etPointPress)
        val cbEnabled = root.findViewById<CheckBox>(R.id.cbPointEnabled)
        val btnApplyAll = root.findViewById<Button>(R.id.btnPointApplyAll)
        val btnDelete = root.findViewById<Button>(R.id.btnPointDelete)
        val btnCancel = root.findViewById<Button>(R.id.btnPointCancel)
        val btnSave = root.findViewById<Button>(R.id.btnPointSave)

        tvTitle.text = "编辑触发点 #${point.order}"
        etInterval.setText(point.intervalMs.toString())
        etPress.setText(point.pressDurationMs.toString())
        cbEnabled.isChecked = point.enabled

        btnDelete.isEnabled = preset.points.size > 1
        btnDelete.alpha = if (preset.points.size > 1) 1f else 0.4f

        root.findViewById<FrameLayout>(R.id.modalBackdrop).setOnClickListener {
            dismissModal()
        }
        btnCancel.setOnClickListener { dismissModal() }

        btnApplyAll.setOnClickListener {
            val interval = etInterval.text.toString().toLongOrNull() ?: point.intervalMs
            val press = etPress.text.toString().toLongOrNull() ?: point.pressDurationMs
            val latest = callbacks.getActivePreset()
            val updated = latest.copy(
                points = latest.points.map {
                    it.copy(intervalMs = interval, pressDurationMs = press).sanitized(it.order)
                }
            ).sanitized()
            callbacks.onPresetUpdated(updated)
            Toast.makeText(themedContext, "已同步至全部 ${updated.points.size} 个点位", Toast.LENGTH_SHORT).show()
            dismissModal()
        }

        btnDelete.setOnClickListener {
            val latest = callbacks.getActivePreset()
            if (latest.points.size <= 1) return@setOnClickListener
            val remaining = latest.points.filterNot { it.id == pointId }
            callbacks.onPresetUpdated(latest.copy(points = remaining).sanitized())
            dismissModal()
        }

        btnSave.setOnClickListener {
            val interval = etInterval.text.toString().toLongOrNull() ?: point.intervalMs
            val press = etPress.text.toString().toLongOrNull() ?: point.pressDurationMs
            val latest = callbacks.getActivePreset()
            val updatedPoints = latest.points.map {
                if (it.id == pointId) {
                    it.copy(
                        intervalMs = interval,
                        pressDurationMs = press,
                        enabled = cbEnabled.isChecked
                    )
                } else {
                    it
                }
            }
            callbacks.onPresetUpdated(latest.copy(points = updatedPoints).sanitized())
            dismissModal()
        }

        showModalView(root)
    }

    @SuppressLint("InflateParams")
    private fun showOverlaySettingsModal() {
        dismissModal()
        val preset = callbacks.getActivePreset()
        val root = inflater.inflate(R.layout.dialog_overlay_settings, null)

        val tvPresetName = root.findViewById<TextView>(R.id.tvOverlayPresetName)
        val rgStop = root.findViewById<RadioGroup>(R.id.rgOverlayStopMode)
        val rbInf = root.findViewById<RadioButton>(R.id.rbOverlayInfinite)
        val rbCycles = root.findViewById<RadioButton>(R.id.rbOverlayCycles)
        val rbDuration = root.findViewById<RadioButton>(R.id.rbOverlayDuration)
        val etStopValue = root.findViewById<EditText>(R.id.etOverlayStopValue)
        val cbJitter = root.findViewById<CheckBox>(R.id.cbOverlayJitter)
        val etTimeJitter = root.findViewById<EditText>(R.id.etOverlayTimeJitter)
        val etPosJitter = root.findViewById<EditText>(R.id.etOverlayPosJitter)

        tvPresetName.text = "当前方案：${preset.name}"

        when (preset.stopMode) {
            StopMode.INFINITE -> rbInf.isChecked = true
            StopMode.MAX_CYCLES -> rbCycles.isChecked = true
            StopMode.DURATION_SECONDS -> rbDuration.isChecked = true
        }

        fun syncStopField() {
            when (rgStop.checkedRadioButtonId) {
                R.id.rbOverlayCycles -> {
                    etStopValue.visibility = View.VISIBLE
                    etStopValue.hint = "轮次（1 ~ 999999）"
                    etStopValue.setText(preset.maxCycles.toString())
                }
                R.id.rbOverlayDuration -> {
                    etStopValue.visibility = View.VISIBLE
                    etStopValue.hint = "秒数（1 ~ 86400）"
                    etStopValue.setText(preset.durationSeconds.toString())
                }
                else -> etStopValue.visibility = View.GONE
            }
        }
        syncStopField()
        rgStop.setOnCheckedChangeListener { _, _ -> syncStopField() }

        cbJitter.isChecked = preset.jitter.enabled
        etTimeJitter.setText(preset.jitter.timeJitterMs.toString())
        etPosJitter.setText(preset.jitter.positionJitterPx.toString())

        root.findViewById<FrameLayout>(R.id.modalBackdrop).setOnClickListener { dismissModal() }
        root.findViewById<Button>(R.id.btnOverlayCancel).setOnClickListener { dismissModal() }
        root.findViewById<Button>(R.id.btnOverlaySave).setOnClickListener {
            val stopMode = when (rgStop.checkedRadioButtonId) {
                R.id.rbOverlayCycles -> StopMode.MAX_CYCLES
                R.id.rbOverlayDuration -> StopMode.DURATION_SECONDS
                else -> StopMode.INFINITE
            }
            val enteredVal = etStopValue.text.toString().toIntOrNull()
            val updated = preset.copy(
                stopMode = stopMode,
                maxCycles = if (stopMode == StopMode.MAX_CYCLES && enteredVal != null) enteredVal else preset.maxCycles,
                durationSeconds = if (stopMode == StopMode.DURATION_SECONDS && enteredVal != null) enteredVal else preset.durationSeconds,
                jitter = JitterConfig(
                    enabled = cbJitter.isChecked,
                    timeJitterMs = etTimeJitter.text.toString().toLongOrNull() ?: preset.jitter.timeJitterMs,
                    positionJitterPx = etPosJitter.text.toString().toIntOrNull() ?: preset.jitter.positionJitterPx
                )
            ).sanitized()
            callbacks.onPresetUpdated(updated)
            Toast.makeText(themedContext, "已保存设置", Toast.LENGTH_SHORT).show()
            dismissModal()
        }

        showModalView(root)
    }

    private fun showModalView(view: View) {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        safeAddView(view, params)
        activeModalView = view
    }

    fun dismissModal() {
        activeModalView?.let {
            safeRemoveView(it)
            activeModalView = null
        }
    }

    private fun removeAllBadges() {
        badgeEntries.values.forEach { safeRemoveView(it.view) }
        badgeEntries.clear()
    }

    private fun removeFloatingBall() {
        ballView?.let {
            safeRemoveView(it)
            ballView = null
            ballParams = null
        }
    }

    private fun removeControlBar() {
        controlBarView?.let {
            safeRemoveView(it)
            controlBarView = null
            controlBarParams = null
        }
    }

    private fun baseOverlayParams(width: Int, height: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun safeAddView(view: View, params: WindowManager.LayoutParams) {
        try {
            windowManager.addView(view, params)
        } catch (_: Exception) {
        }
    }

    private fun safeUpdateLayout(view: View, params: WindowManager.LayoutParams) {
        try {
            if (view.isAttachedToWindow) {
                windowManager.updateViewLayout(view, params)
            }
        } catch (_: Exception) {
        }
    }

    private fun safeRemoveView(view: View) {
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }
}
