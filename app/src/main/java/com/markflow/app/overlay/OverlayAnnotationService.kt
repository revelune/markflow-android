package com.markflow.app.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import com.markflow.app.MainActivity
import com.markflow.app.R
import com.markflow.app.data.AppearancePreferences
import com.markflow.app.domain.engine.AnnotationController
import com.markflow.app.domain.engine.OverlaySessionBus
import com.markflow.app.domain.model.ToolType
import com.markflow.app.ui.canvas.AnnotationCanvas
import com.markflow.app.ui.components.BrushInspectorSheet
import com.markflow.app.ui.components.ComicPressBox
import com.markflow.app.ui.components.FloatingDockToolbar
import com.markflow.app.ui.components.MarkFlowIcons
import com.markflow.app.ui.theme.LocalMarkFlowTokens
import com.markflow.app.ui.theme.MarkFlowTheme
import kotlinx.coroutines.delay
import kotlin.math.abs

class OverlayAnnotationService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var notificationManager: NotificationManager

    private val lifecycleOwner = OverlayLifecycleOwner()
    private val controller = AnnotationController()

    private var canvasView: ComposeView? = null
    private var canvasParams: WindowManager.LayoutParams? = null

    private var bubbleContainer: DraggableBubbleLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var isAnnotating by mutableStateOf(true)
    private var keepVisibleWhenPassThrough by mutableStateOf(true)
    private var menuExpanded by mutableStateOf(false)
    private var inspectorExpanded by mutableStateOf(false)
    private var cleanRecordingMode by mutableStateOf(false)
    private var bubbleDimmed by mutableStateOf(false)
    private var lastBubbleInteractionMs by mutableStateOf(System.currentTimeMillis())

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val config = AppearancePreferences.load(this)
        keepVisibleWhenPassThrough = config.keepVisibleWhenPassThrough

        lifecycleOwner.createAndResume()
        createNotificationChannel()
        startForegroundSafely()

        setupCanvasOverlay()
        setupBubbleOverlay()

        OverlaySessionBus.setRunning(true)
        OverlaySessionBus.setAnnotating(isAnnotating)
        updateWindowInteractivity()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PermissionHelper.ACTION_STOP_OVERLAY -> {
                stopSelf()
                return START_NOT_STICKY
            }
            PermissionHelper.ACTION_TOGGLE_ANNOTATE -> {
                toggleAnnotating()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        OverlaySessionBus.setRunning(false)
        canvasView?.let { runCatching { windowManager.removeView(it) } }
        bubbleContainer?.let { runCatching { windowManager.removeView(it) } }
        canvasView = null
        bubbleContainer = null
        lifecycleOwner.destroy()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundSafely() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayAnnotationService::class.java).apply {
                action = PermissionHelper.ACTION_TOGGLE_ANNOTATE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OverlayAnnotationService::class.java).apply {
                action = PermissionHelper.ACTION_STOP_OVERLAY
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val contentText = if (isAnnotating) {
            getString(R.string.notification_text_annotating)
        } else {
            getString(R.string.notification_text_passthrough)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_overlay_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.notification_action_toggle), toggleIntent)
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    private fun setupCanvasOverlay() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val view = ComposeView(this).apply {
            lifecycleOwner.attachToView(this)
            setContent {
                val appearance by OverlaySessionBus.appearance.collectAsState()
                MarkFlowTheme(appearance = appearance) {
                    OverlayCanvasContent()
                }
            }
        }

        canvasParams = params
        canvasView = view
        windowManager.addView(view, params)
    }

    private fun setupBubbleOverlay() {
        val dm = resources.displayMetrics
        val marginPx = (14f * dm.density).toInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = marginPx
            y = (dm.heightPixels * 0.24f).toInt()
        }

        val composeBubble = ComposeView(this).apply {
            lifecycleOwner.attachToView(this)
            setContent {
                val appearance by OverlaySessionBus.appearance.collectAsState()
                LaunchedEffect(appearance.keepVisibleWhenPassThrough) {
                    if (keepVisibleWhenPassThrough != appearance.keepVisibleWhenPassThrough) {
                        keepVisibleWhenPassThrough = appearance.keepVisibleWhenPassThrough
                        updateWindowInteractivity()
                    }
                }
                MarkFlowTheme(appearance = appearance) {
                    LaunchedEffect(lastBubbleInteractionMs, isAnnotating, menuExpanded) {
                        bubbleDimmed = false
                        if (!isAnnotating && !menuExpanded) {
                            delay(3200)
                            bubbleDimmed = true
                        }
                    }
                    FloatingBubbleOverlay(
                        isAnnotating = isAnnotating,
                        isDimmed = bubbleDimmed,
                        menuExpanded = menuExpanded,
                        keepVisibleWhenPassThrough = keepVisibleWhenPassThrough,
                        onToggleAnnotate = {
                            markBubbleActive()
                            toggleAnnotating()
                        },
                        onToggleMenu = {
                            markBubbleActive()
                            menuExpanded = !menuExpanded
                        },
                        onToggleKeepVisible = {
                            markBubbleActive()
                            val next = !keepVisibleWhenPassThrough
                            keepVisibleWhenPassThrough = next
                            AppearancePreferences.save(
                                this@OverlayAnnotationService,
                                appearance.copy(keepVisibleWhenPassThrough = next)
                            )
                            updateWindowInteractivity()
                        },
                        onClearCanvas = {
                            markBubbleActive()
                            controller.clearAll()
                        },
                        onOpenStudio = {
                            markBubbleActive()
                            isAnnotating = false
                            OverlaySessionBus.setAnnotating(false)
                            updateWindowInteractivity()
                            startActivity(
                                Intent(this@OverlayAnnotationService, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        onStopService = {
                            stopSelf()
                        }
                    )
                }
            }
        }

        val container = DraggableBubbleLayout(this, params, windowManager) {
            markBubbleActive()
        }.apply {
            addView(composeBubble)
        }

        bubbleParams = params
        bubbleContainer = container
        windowManager.addView(container, params)
    }

    @Composable
    private fun OverlayCanvasContent() {
        val state by controller.state.collectAsState()
        val appearance by OverlaySessionBus.appearance.collectAsState()

        LaunchedEffect(appearance.handwritingBeautify, appearance.holdToSnapShape, appearance.handwritingStyleMode) {
            controller.setHandwritingStyleMode(appearance.handwritingStyleMode)
            controller.setHoldToSnapShape(appearance.holdToSnapShape)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AnnotationCanvas(
                state = state,
                controller = controller,
                backdropBitmap = null,
                transparentBackground = true,
                interactive = isAnnotating,
                modifier = Modifier.fillMaxSize()
            )

            AnimatedVisibility(
                visible = isAnnotating && !cleanRecordingMode,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BrushInspectorSheet(
                        visible = inspectorExpanded,
                        state = state,
                        onSelectColor = { controller.selectColor(it) },
                        onWidthChange = { controller.setActiveWidthDp(it) },
                        onToggleHandwritingBeautify = { enabled ->
                            val nextMode = if (enabled) {
                                com.markflow.app.domain.handwriting.HandwritingStyleMode.SMOOTH
                            } else {
                                com.markflow.app.domain.handwriting.HandwritingStyleMode.RAW
                            }
                            controller.setHandwritingStyleMode(nextMode)
                            AppearancePreferences.save(
                                this@OverlayAnnotationService,
                                appearance.copy(handwritingBeautify = enabled, handwritingStyleMode = nextMode)
                            )
                        },
                        onSelectHandwritingStyleMode = { mode ->
                            controller.setHandwritingStyleMode(mode)
                            AppearancePreferences.save(
                                this@OverlayAnnotationService,
                                appearance.copy(
                                    handwritingBeautify = mode != com.markflow.app.domain.handwriting.HandwritingStyleMode.RAW,
                                    handwritingStyleMode = mode
                                )
                            )
                        },
                        onToggleHoldToSnapShape = { enabled ->
                            controller.setHoldToSnapShape(enabled)
                            AppearancePreferences.save(
                                this@OverlayAnnotationService,
                                appearance.copy(holdToSnapShape = enabled)
                            )
                        },
                        onSelectLaserPreset = { controller.selectLaserPreset(it) },
                        onToggleLaserGlow = { controller.toggleLaserGlow() },
                        onSelectShapeKind = { controller.selectShapeKind(it) },
                        onToggleShapeSnap = { controller.toggleShapeSnap() },
                        onSelectEraserMode = { controller.selectEraserMode(it) },
                        onToggleSpotlightShape = { controller.toggleSpotlightShape() },
                        onDisableSpotlight = {
                            controller.toggleSpotlightEnabled()
                            inspectorExpanded = false
                        }
                    )

                    FloatingDockToolbar(
                        state = state,
                        inspectorExpanded = inspectorExpanded,
                        onToggleInspector = { inspectorExpanded = !inspectorExpanded },
                        onSelectTool = { tool ->
                            controller.selectTool(tool)
                            if (tool == ToolType.LASER ||
                                tool == ToolType.SHAPE ||
                                tool == ToolType.ERASER ||
                                tool == ToolType.SPOTLIGHT
                            ) {
                                inspectorExpanded = true
                            }
                        },
                        onApplyPreset = { controller.applyPreset(it) },
                        onUndo = { controller.undo() },
                        onRedo = { controller.redo() },
                        onClearAll = { controller.clearAll() }
                    )
                }
            }

            AnimatedVisibility(
                visible = isAnnotating,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(14.dp)
            ) {
                val tokens = LocalMarkFlowTokens.current
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!state.viewport.isDefault) {
                        ComicPressBox(
                            onClick = { controller.resetViewport() },
                            shadowOffset = 3.dp,
                            backgroundColor = tokens.panelAltSurface
                        ) {
                            Text(
                                text = String.format(java.util.Locale.US, "%.1fx", state.viewport.zoom),
                                color = tokens.inkPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                            )
                        }
                    }

                    ComicPressBox(
                        onClick = {
                            inspectorExpanded = false
                            cleanRecordingMode = !cleanRecordingMode
                        },
                        shadowOffset = if (cleanRecordingMode) 1.dp else 3.dp,
                        modifier = Modifier.requiredSize(36.dp)
                    ) {
                        Icon(
                            imageVector = if (cleanRecordingMode) MarkFlowIcons.Visibility else MarkFlowIcons.VisibilityOff,
                            contentDescription = if (cleanRecordingMode) "显示栏位" else "隐藏栏位",
                            tint = tokens.inkPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }

    private fun toggleAnnotating() {
        isAnnotating = !isAnnotating
        if (!isAnnotating) {
            controller.onPointerCancel()
            inspectorExpanded = false
            cleanRecordingMode = false
        }
        OverlaySessionBus.setAnnotating(isAnnotating)
        updateWindowInteractivity()
        notificationManager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun markBubbleActive() {
        lastBubbleInteractionMs = System.currentTimeMillis()
        bubbleDimmed = false
    }

    private fun updateWindowInteractivity() {
        val view = canvasView ?: return
        val params = canvasParams ?: return

        if (isAnnotating) {
            view.visibility = View.VISIBLE
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            view.visibility = if (keepVisibleWhenPassThrough) View.VISIBLE else View.GONE
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    @SuppressLint("ViewConstructor")
    private class DraggableBubbleLayout(
        context: Context,
        private val params: WindowManager.LayoutParams,
        private val windowManager: WindowManager,
        private val onInteraction: () -> Unit
    ) : FrameLayout(context) {

        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false
        private var snapAnimator: ValueAnimator? = null

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    onInteraction()
                    snapAnimator?.cancel()
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                        return true
                    }
                }
            }
            return super.onInterceptTouchEvent(ev)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (dragging) {
                        val dm = resources.displayMetrics
                        val maxX = (dm.widthPixels - width).coerceAtLeast(0)
                        val maxY = (dm.heightPixels - height).coerceAtLeast(0)
                        params.x = (startX + (event.rawX - downRawX).toInt()).coerceIn(0, maxX)
                        params.y = (startY + (event.rawY - downRawY).toInt()).coerceIn(0, maxY)
                        runCatching { windowManager.updateViewLayout(this, params) }
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        dragging = false
                        snapToNearestEdge()
                        return true
                    }
                }
            }
            return super.onTouchEvent(event)
        }

        private fun snapToNearestEdge() {
            val dm = resources.displayMetrics
            val marginPx = (14f * dm.density).toInt()
            val centerX = params.x + width / 2
            val targetX = if (centerX < dm.widthPixels / 2) {
                marginPx
            } else {
                (dm.widthPixels - width - marginPx).coerceAtLeast(marginPx)
            }

            snapAnimator?.cancel()
            snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
                duration = 280L
                interpolator = OvershootInterpolator(0.95f)
                addUpdateListener { anim ->
                    params.x = anim.animatedValue as Int
                    runCatching { windowManager.updateViewLayout(this@DraggableBubbleLayout, params) }
                }
                start()
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "markflow_overlay_channel"
        private const val NOTIFICATION_ID = 4091
    }
}
