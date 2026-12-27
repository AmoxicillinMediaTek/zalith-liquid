/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.game.elements

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.inputmap.keycodes.LwjglGlfwKeycode
import com.movtery.zalithlauncher.game.input.BuiltInKeyboardGeometry
import com.movtery.zalithlauncher.game.input.BuiltInKeyboardState
import com.movtery.zalithlauncher.game.input.CharacterSenderStrategy
import com.movtery.zalithlauncher.game.input.InputMethodFacade
import com.movtery.zalithlauncher.setting.ControlSettings
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** 键盘淡入淡出时长 */
private const val KEYBOARD_FADE_MS = 120
/** 默认宽度占可用区域宽度的比例 */
private const val DEFAULT_WIDTH_FRACTION = 0.62f
/** 默认高度占可用区域高度的比例 */
private const val DEFAULT_HEIGHT_FRACTION = 0.38f
/** 最大高度占可用区域高度的比例 */
private const val MAX_HEIGHT_FRACTION = 0.70f
/** 缩放步进 */
private const val ZOOM_STEP = 0.08f
/** 按键长按重复：首次延迟与重复间隔 */
private const val KEY_REPEAT_DELAY_MS = 400L
private const val KEY_REPEAT_INTERVAL_MS = 35L
/** 缩放按钮长按重复：首次延迟与重复间隔 */
private const val ZOOM_REPEAT_DELAY_MS = 350L
private const val ZOOM_REPEAT_INTERVAL_MS = 80L
/** 双击判定间隔 */
private const val DOUBLE_TAP_TIMEOUT_MS = 300L
/** 震动反馈最小间隔 */
private const val HAPTIC_INTERVAL_MS = 40L

private val DEFAULT_BOTTOM_MARGIN = 8.dp
private val MIN_KEYBOARD_WIDTH = 320.dp
private val MIN_KEYBOARD_HEIGHT = 150.dp
private val EDGE_HANDLE_SIZE = 20.dp
private val CORNER_HANDLE_SIZE = 24.dp
private val HEADER_HEIGHT = 28.dp
private val PANEL_PADDING = 6.dp
private val KEY_SPACING = 4.dp
private val KEY_CORNER = 10.dp
private val PANEL_CORNER = 16.dp

/**
 * 内置键盘宿主
 *
 * 放在游戏覆盖层中，只观察显示状态并渲染键盘本身；
 * 键盘之外的触摸不会被消费，可直接穿透到游戏画面。
 */
@Composable
fun BuiltInKeyboardHost(
    containerSize: IntSize,
    modifier: Modifier = Modifier
) {
    val enabled by ControlSettings.builtInKeyboard.flow.collectAsStateWithLifecycle()
    val visible by BuiltInKeyboardState.visible.collectAsStateWithLifecycle()

    // 设置被关闭时隐藏已显示的键盘
    LaunchedEffect(enabled) {
        if (!enabled) InputMethodFacade.hide()
    }

    AnimatedVisibility(
        visible = visible && enabled,
        modifier = modifier,
        enter = fadeIn(animationSpec = tween(durationMillis = KEYBOARD_FADE_MS)),
        exit = fadeOut(animationSpec = tween(durationMillis = KEYBOARD_FADE_MS))
    ) {
        if (containerSize.width > 0 && containerSize.height > 0) {
            BuiltInKeyboard(containerSize = containerSize)
        }
    }
}

/**
 * 修饰键状态（Shift / Ctrl / Alt）
 */
private class ModifierKeyState(
    val glfwKeycode: Int,
    val modBit: Int
) {
    /** 手指是否按住 */
    var down by mutableStateOf(false)
    /** 单次锁存，下一次普通按键后释放 */
    var latched by mutableStateOf(false)
    /** 双击锁定 */
    var locked by mutableStateOf(false)
    /** 是否已向游戏发送按下事件 */
    var sentDown by mutableStateOf(false)
    /** 按住期间是否与其他键组合使用过 */
    var usedWhileDown = false
    /** 上一次抬起的时间 */
    var lastTapAt = 0L

    val active: Boolean
        get() = down || latched || locked
}

/**
 * 内置键盘控制器
 *
 * 负责修饰键状态机、按键事件发送与松开保护。
 */
private class BuiltInKeyboardController(
    private val senderProvider: () -> CharacterSenderStrategy
) {
    val shift = ModifierKeyState(LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT.toInt(), LwjglGlfwKeycode.GLFW_MOD_SHIFT)
    val ctrl = ModifierKeyState(LwjglGlfwKeycode.GLFW_KEY_LEFT_CONTROL.toInt(), LwjglGlfwKeycode.GLFW_MOD_CONTROL)
    val alt = ModifierKeyState(LwjglGlfwKeycode.GLFW_KEY_LEFT_ALT.toInt(), LwjglGlfwKeycode.GLFW_MOD_ALT)

    private val modifiers = listOf(shift, ctrl, alt)

    private class HeldKey(
        val keycode: Int,
        val char: Char?,
        val modifiers: Int
    )

    /** 按指针 id 记录当前按下的普通按键 */
    private val heldKeys = HashMap<Long, HeldKey>()

    val shiftActive: Boolean get() = shift.active
    val ctrlActive: Boolean get() = ctrl.active
    val altActive: Boolean get() = alt.active
    val shiftLocked: Boolean get() = shift.locked

    private fun currentModsMask(): Int {
        var mask = 0
        if (shift.active) mask = mask or LwjglGlfwKeycode.GLFW_MOD_SHIFT
        if (ctrl.active) mask = mask or LwjglGlfwKeycode.GLFW_MOD_CONTROL
        if (alt.active) mask = mask or LwjglGlfwKeycode.GLFW_MOD_ALT
        return mask
    }

    /**
     * 修饰键按下
     */
    fun onModifierDown(mod: ModifierKeyState) {
        mod.down = true
        mod.usedWhileDown = false
        syncModifier(mod)
    }

    /**
     * 修饰键抬起
     *
     * 单击为单次锁存，双击为锁定；按住期间与其他键组合使用过则不再锁存；锁定状态下再次点击解锁。
     */
    fun onModifierUp(mod: ModifierKeyState) {
        if (!mod.down) return
        mod.down = false
        val now = SystemClock.uptimeMillis()
        when {
            mod.locked -> {
                mod.locked = false
                mod.latched = false
            }
            mod.usedWhileDown -> {
                mod.latched = false
            }
            now - mod.lastTapAt <= DOUBLE_TAP_TIMEOUT_MS -> {
                mod.locked = true
                mod.latched = false
            }
            else -> {
                mod.latched = true
            }
        }
        mod.lastTapAt = now
        syncModifier(mod)
    }

    private fun syncModifier(mod: ModifierKeyState) {
        val sender = senderProvider()
        val active = mod.active
        if (active && !mod.sentDown) {
            mod.sentDown = true
            sender.sendKey(mod.glfwKeycode, currentModsMask(), true)
        } else if (!active && mod.sentDown) {
            mod.sentDown = false
            sender.sendKey(mod.glfwKeycode, 0, false)
        }
    }

    /**
     * 普通按键按下：立即发送按下事件与字符
     */
    fun onKeyDown(pointerId: Long, key: KeyDef) {
        val sender = senderProvider()
        val ctrlOrAlt = ctrl.active || alt.active
        val char: Char? = when (key.action) {
            KeyAction.Char, KeyAction.Space -> {
                if (shift.active) key.shifted ?: key.base else key.base
            }
            else -> null
        }
        val usKey = char?.let(::lookupUsKey)
        val keycode = key.keycode ?: usKey?.keycode ?: 0
        var mods = currentModsMask()
        if (usKey?.needsShift == true) mods = mods or LwjglGlfwKeycode.GLFW_MOD_SHIFT
        val sendChar = char != null && !ctrlOrAlt

        if (keycode != 0 && sender.supportsKeyEvents()) {
            sender.sendKey(keycode, mods, true)
        }
        if (sendChar && char != null) {
            sender.sendChar(char, mods)
        }
        heldKeys[pointerId] = HeldKey(
            keycode = keycode,
            char = if (sendChar) char else null,
            modifiers = mods
        )

        // 记录按住期间的修饰键已被使用，抬起后不再锁存
        if (key.action != KeyAction.Shift && shift.down) shift.usedWhileDown = true
        if (key.action != KeyAction.Ctrl && ctrl.down) ctrl.usedWhileDown = true
        if (key.action != KeyAction.Alt && alt.down) alt.usedWhileDown = true

        // 单次锁存的修饰键在本次按键后释放
        modifiers.forEach { mod ->
            if (mod.latched) {
                mod.latched = false
                syncModifier(mod)
            }
        }
    }

    /**
     * 长按重复：重新发送按下事件（可打印键同时重发字符）
     */
    fun onKeyRepeat(pointerId: Long) {
        val held = heldKeys[pointerId] ?: return
        val sender = senderProvider()
        if (held.keycode != 0 && sender.supportsKeyEvents()) {
            sender.sendKey(held.keycode, held.modifiers, true)
        }
        held.char?.let { sender.sendChar(it, held.modifiers) }
    }

    /**
     * 普通按键抬起
     */
    fun onKeyUp(pointerId: Long) {
        val held = heldKeys.remove(pointerId) ?: return
        val sender = senderProvider()
        if (held.keycode != 0 && sender.supportsKeyEvents()) {
            sender.sendKey(held.keycode, held.modifiers, false)
        }
    }

    /**
     * 松开所有仍处于按下状态的按键与修饰键
     */
    fun releaseAll() {
        val sender = senderProvider()
        heldKeys.values.forEach { held ->
            if (held.keycode != 0 && sender.supportsKeyEvents()) {
                runCatching { sender.sendKey(held.keycode, held.modifiers, false) }
            }
        }
        heldKeys.clear()
        modifiers.forEach { mod ->
            mod.down = false
            mod.latched = false
            mod.locked = false
            if (mod.sentDown) {
                mod.sentDown = false
                runCatching { sender.sendKey(mod.glfwKeycode, 0, false) }
            }
        }
    }
}

/**
 * 触觉反馈辅助（限频）
 */
private class HapticFeedbackHelper {
    private var lastAt = 0L

    fun perform(view: View) {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < HAPTIC_INTERVAL_MS) return
        lastAt = now
        if (!view.isHapticFeedbackEnabled) return
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}

/**
 * 内置键盘可用区域与尺寸限制
 */
private data class KeyboardBounds(
    val bounds: Rect,
    val minWidth: Float,
    val minHeight: Float,
    val maxWidth: Float,
    val maxHeight: Float
)

private fun clampKeyboardRect(rect: Rect, bounds: KeyboardBounds): Rect {
    val maxWidth = bounds.maxWidth.coerceAtLeast(1f)
    val maxHeight = bounds.maxHeight.coerceAtLeast(1f)
    val minWidth = bounds.minWidth.coerceIn(0f, maxWidth)
    val minHeight = bounds.minHeight.coerceIn(0f, maxHeight)
    val width = rect.width.coerceIn(minWidth, maxWidth)
    val height = rect.height.coerceIn(minHeight, maxHeight)
    val maxLeft = (bounds.bounds.right - width).coerceAtLeast(bounds.bounds.left)
    val maxTop = (bounds.bounds.bottom - height).coerceAtLeast(bounds.bounds.top)
    val left = rect.left.coerceIn(bounds.bounds.left, maxLeft)
    val top = rect.top.coerceIn(bounds.bounds.top, maxTop)
    return Rect(left, top, left + width, top + height)
}

private fun defaultKeyboardRect(bounds: KeyboardBounds, bottomMargin: Float): Rect {
    val width = bounds.bounds.width * DEFAULT_WIDTH_FRACTION
    val height = bounds.bounds.height * DEFAULT_HEIGHT_FRACTION
    val left = bounds.bounds.left + (bounds.bounds.width - width) / 2f
    val top = bounds.bounds.bottom - bottomMargin - height
    return clampKeyboardRect(Rect(left, top, left + width, top + height), bounds)
}

private fun restoreKeyboardRect(bounds: KeyboardBounds, bottomMargin: Float): Rect {
    val geometry = ControlSettings.builtInKeyboardGeometry.flow.value
    if (!geometry.isSet) return defaultKeyboardRect(bounds, bottomMargin)
    val width = bounds.bounds.width * geometry.width
    val height = bounds.bounds.height * geometry.height
    val left = bounds.bounds.left + bounds.bounds.width * geometry.x
    val top = bounds.bounds.top + bounds.bounds.height * geometry.y
    return clampKeyboardRect(Rect(left, top, left + width, top + height), bounds)
}

private fun persistKeyboardRect(rect: Rect, bounds: KeyboardBounds) {
    val width = bounds.bounds.width
    val height = bounds.bounds.height
    if (width <= 0f || height <= 0f) return
    ControlSettings.builtInKeyboardGeometry.save(
        BuiltInKeyboardGeometry(
            x = ((rect.left - bounds.bounds.left) / width).coerceIn(0f, 1f),
            y = ((rect.top - bounds.bounds.top) / height).coerceIn(0f, 1f),
            width = (rect.width / width).coerceIn(0f, 1f),
            height = (rect.height / height).coerceIn(0f, 1f)
        )
    )
}

/** 拖拽的边或角 */
private enum class ResizeTarget(
    val moveLeft: Boolean = false,
    val moveRight: Boolean = false,
    val moveTop: Boolean = false,
    val moveBottom: Boolean = false
) {
    Left(moveLeft = true),
    Right(moveRight = true),
    Top(moveTop = true),
    Bottom(moveBottom = true),
    TopLeft(moveLeft = true, moveTop = true),
    TopRight(moveRight = true, moveTop = true),
    BottomLeft(moveLeft = true, moveBottom = true),
    BottomRight(moveRight = true, moveBottom = true)
}

private fun resolveAxis(
    startMin: Float,
    startMax: Float,
    resizeMin: Boolean,
    resizeMax: Boolean,
    delta: Float,
    containerMin: Float,
    containerMax: Float,
    minSize: Float,
    maxSize: Float
): Pair<Float, Float> {
    val safeMaxSize = maxSize.coerceAtLeast(1f)
    val safeMinSize = minSize.coerceIn(0f, safeMaxSize)
    val startSize = (startMax - startMin).coerceIn(safeMinSize, safeMaxSize)
    var min: Float
    var max: Float
    var size = startSize
    when {
        resizeMin -> {
            min = startMin + delta
            max = startMax
            size = (max - min).coerceIn(safeMinSize, safeMaxSize)
            min = max - size
        }
        resizeMax -> {
            min = startMin
            max = startMax + delta
            size = (max - min).coerceIn(safeMinSize, safeMaxSize)
            max = min + size
        }
        else -> {
            min = startMin
            max = startMax
        }
    }
    if (min < containerMin) {
        min = containerMin
        max = (min + size).coerceAtMost(containerMax)
    }
    if (max > containerMax) {
        max = containerMax
        min = (max - size).coerceAtLeast(containerMin)
    }
    return min to max
}

/**
 * 根据拖拽边与位移计算新的键盘矩形
 */
private fun resizeKeyboardRect(
    startRect: Rect,
    target: ResizeTarget,
    dx: Float,
    dy: Float,
    bounds: KeyboardBounds
): Rect {
    val (left, right) = resolveAxis(
        startMin = startRect.left,
        startMax = startRect.right,
        resizeMin = target.moveLeft,
        resizeMax = target.moveRight,
        delta = dx,
        containerMin = bounds.bounds.left,
        containerMax = bounds.bounds.right,
        minSize = bounds.minWidth,
        maxSize = bounds.maxWidth
    )
    val (top, bottom) = resolveAxis(
        startMin = startRect.top,
        startMax = startRect.bottom,
        resizeMin = target.moveTop,
        resizeMax = target.moveBottom,
        delta = dy,
        containerMin = bounds.bounds.top,
        containerMax = bounds.bounds.bottom,
        minSize = bounds.minHeight,
        maxSize = bounds.maxHeight
    )
    return Rect(left, top, right, bottom)
}

private fun moveKeyboardRect(
    startRect: Rect,
    dx: Float,
    dy: Float,
    bounds: KeyboardBounds
): Rect {
    val maxLeft = (bounds.bounds.right - startRect.width).coerceAtLeast(bounds.bounds.left)
    val maxTop = (bounds.bounds.bottom - startRect.height).coerceAtLeast(bounds.bounds.top)
    val left = (startRect.left + dx).coerceIn(bounds.bounds.left, maxLeft)
    val top = (startRect.top + dy).coerceIn(bounds.bounds.top, maxTop)
    return Rect(left, top, left + startRect.width, top + startRect.height)
}

private fun zoomKeyboardRect(startRect: Rect, zoomIn: Boolean, bounds: KeyboardBounds): Rect {
    val factor = if (zoomIn) 1f + ZOOM_STEP else 1f - ZOOM_STEP
    val width = startRect.width * factor
    val height = startRect.height * factor
    val centerX = startRect.center.x
    val centerY = startRect.center.y
    val left = centerX - width / 2f
    val top = centerY - height / 2f
    return clampKeyboardRect(Rect(left, top, left + width, top + height), bounds)
}

/**
 * 应用键盘矩形：只更新偏移与尺寸，不触发重组
 */
private fun Modifier.keyboardRect(rectProvider: () -> Rect): Modifier = this
    .offset {
        val rect = rectProvider()
        IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
    }
    .layout { measurable, constraints ->
        val rect = rectProvider()
        val width = rect.width.roundToInt().coerceIn(0, constraints.maxWidth.coerceAtLeast(0))
        val height = rect.height.roundToInt().coerceIn(0, constraints.maxHeight.coerceAtLeast(0))
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) {
            placeable.place(0, 0)
        }
    }

/**
 * 内置键盘
 */
@Composable
private fun BuiltInKeyboard(containerSize: IntSize) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing
    val insetLeft = insets.getLeft(density, layoutDirection)
    val insetTop = insets.getTop(density)
    val insetRight = insets.getRight(density, layoutDirection)
    val insetBottom = insets.getBottom(density)

    val keyboardBounds = remember(containerSize, insetLeft, insetTop, insetRight, insetBottom, density) {
        val bounds = Rect(
            left = insetLeft.toFloat(),
            top = insetTop.toFloat(),
            right = (containerSize.width - insetRight).toFloat().coerceAtLeast(insetLeft.toFloat() + 1f),
            bottom = (containerSize.height - insetBottom).toFloat().coerceAtLeast(insetTop.toFloat() + 1f)
        )
        with(density) {
            KeyboardBounds(
                bounds = bounds,
                minWidth = MIN_KEYBOARD_WIDTH.toPx(),
                minHeight = MIN_KEYBOARD_HEIGHT.toPx(),
                maxWidth = bounds.width,
                maxHeight = bounds.height * MAX_HEIGHT_FRACTION
            )
        }
    }
    val bottomMarginPx = with(density) { DEFAULT_BOTTOM_MARGIN.toPx() }

    var rect by remember(keyboardBounds) {
        mutableStateOf(restoreKeyboardRect(keyboardBounds, bottomMarginPx))
    }
    var page by remember { mutableStateOf(KeyboardPage.Letters) }

    val controller = remember { BuiltInKeyboardController { BuiltInKeyboardState.sender } }
    val haptic = remember { HapticFeedbackHelper() }
    val view = LocalView.current
    val panelColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
    val affordanceColor = MaterialTheme.colorScheme.onSurface

    // 隐藏键盘时（包括暂停、失焦、关闭设置）松开所有按键
    DisposableEffect(controller) {
        BuiltInKeyboardState.setReleaseAllHandler { controller.releaseAll() }
        onDispose {
            BuiltInKeyboardState.setReleaseAllHandler(null)
            controller.releaseAll()
        }
    }

    fun changePage(newPage: KeyboardPage) {
        if (newPage == page) return
        controller.releaseAll()
        page = newPage
    }

    fun persist() {
        persistKeyboardRect(rect, keyboardBounds)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 键盘面板
        Box(
            modifier = Modifier
                .keyboardRect { rect }
                .clip(RoundedCornerShape(PANEL_CORNER))
                .background(panelColor)
                .drawWithContent {
                    drawContent()
                    drawResizeAffordances(
                        color = affordanceColor,
                        cornerRadius = PANEL_CORNER.toPx()
                    )
                }
                .padding(PANEL_PADDING)
        ) {
            KeyboardPanelContent(
                page = page,
                controller = controller,
                haptic = haptic,
                view = view,
                onPageChange = { newPage -> changePage(newPage) }
            )
        }

        // 边缘与角落调整大小手柄
        ResizeHandles(
            rectProvider = { rect },
            boundsProvider = { keyboardBounds },
            onRectChange = { rect = it },
            onDragEnd = { persist() }
        )

        // 头部控制区（缩放、拖动、关闭）
        KeyboardHeader(
            rectProvider = { rect },
            boundsProvider = { keyboardBounds },
            onRectChange = { rect = it },
            onDragEnd = { persist() },
            onReset = {
                rect = defaultKeyboardRect(keyboardBounds, bottomMarginPx)
                persistKeyboardRect(rect, keyboardBounds)
            },
            onClose = { InputMethodFacade.hide() },
            onZoom = { zoomIn ->
                rect = zoomKeyboardRect(rect, zoomIn, keyboardBounds)
            },
            onZoomEnd = { persist() }
        )
    }
}

/**
 * 键盘面板内容：头部占位 + 按键行
 */
@Composable
private fun KeyboardPanelContent(
    page: KeyboardPage,
    controller: BuiltInKeyboardController,
    haptic: HapticFeedbackHelper,
    view: View,
    onPageChange: (KeyboardPage) -> Unit
) {
    val rows = remember(page) { keyboardRowsFor(page) }
    val density = LocalDensity.current
    val headerHeight = with(density) { HEADER_HEIGHT.toPx() }
    val spacing = with(density) { KEY_SPACING.toPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val rowCount = rows.size.coerceAtLeast(1)
        // 面板内边距已由外层扣除
        val keyHeight = (
                (constraints.maxHeight - headerHeight - spacing * (rowCount + 1)) / rowCount
                ).coerceAtLeast(1f)
        // 字号取按键高度的 38%，限制在 11~22sp
        val fontSizeSp = with(density) {
            (keyHeight * 0.38f).toSp().value
        }.coerceIn(11f, 22f)
        val fontSize = fontSizeSp.sp

        Column(modifier = Modifier.fillMaxSize()) {
            // 头部区域由 KeyboardHeader 叠加绘制在此区域
            Spacer(modifier = Modifier.height(HEADER_HEIGHT))
            Spacer(modifier = Modifier.height(KEY_SPACING))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(KEY_SPACING)
            ) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(KEY_SPACING)
                    ) {
                        row.forEach { key ->
                            val label = if (key.shiftLabel != null && controller.shiftActive) {
                                key.shiftLabel
                            } else {
                                key.label
                            }
                            val icon = when (key.action) {
                                KeyAction.Shift -> if (controller.shiftLocked) KeyIcon.ShiftLock else KeyIcon.Shift
                                else -> key.icon
                            }
                            val active = when (key.action) {
                                KeyAction.Shift -> controller.shiftActive
                                KeyAction.Ctrl -> controller.ctrlActive
                                KeyAction.Alt -> controller.altActive
                                else -> false
                            }
                            val onPress: (Long) -> Unit = { pointerId ->
                                when (key.action) {
                                    KeyAction.Shift -> controller.onModifierDown(controller.shift)
                                    KeyAction.Ctrl -> controller.onModifierDown(controller.ctrl)
                                    KeyAction.Alt -> controller.onModifierDown(controller.alt)
                                    KeyAction.PageLetters -> onPageChange(KeyboardPage.Letters)
                                    KeyAction.PageSymbols -> onPageChange(KeyboardPage.Symbols)
                                    KeyAction.PageFunction -> onPageChange(KeyboardPage.Function)
                                    else -> controller.onKeyDown(pointerId, key)
                                }
                            }
                            val onRelease: (Long) -> Unit = { pointerId ->
                                when (key.action) {
                                    KeyAction.Shift -> controller.onModifierUp(controller.shift)
                                    KeyAction.Ctrl -> controller.onModifierUp(controller.ctrl)
                                    KeyAction.Alt -> controller.onModifierUp(controller.alt)
                                    KeyAction.PageLetters,
                                    KeyAction.PageSymbols,
                                    KeyAction.PageFunction -> Unit
                                    else -> controller.onKeyUp(pointerId)
                                }
                            }
                            KeyboardKey(
                                modifier = Modifier
                                    .weight(key.weight)
                                    .fillMaxHeight(),
                                key = key,
                                label = label,
                                icon = icon,
                                fontSize = fontSize,
                                active = active,
                                haptic = { haptic.perform(view) },
                                onPress = onPress,
                                onRelease = onRelease,
                                onRepeat = { pointerId -> controller.onKeyRepeat(pointerId) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 单个按键
 */
@Composable
private fun KeyboardKey(
    key: KeyDef,
    label: String,
    icon: KeyIcon,
    fontSize: TextUnit,
    active: Boolean,
    haptic: () -> Unit,
    onPress: (Long) -> Unit,
    onRelease: (Long) -> Unit,
    onRepeat: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val currentOnRepeat by rememberUpdatedState(onRepeat)
    val currentHaptic by rememberUpdatedState(haptic)
    val pointerIdRef = remember { longArrayOf(-1L) }

    // 长按重复
    LaunchedEffect(pressed, key.repeat) {
        if (!pressed || !key.repeat) return@LaunchedEffect
        delay(KEY_REPEAT_DELAY_MS)
        while (true) {
            currentOnRepeat(pointerIdRef[0])
            delay(KEY_REPEAT_INTERVAL_MS)
        }
    }

    val shape = RoundedCornerShape(KEY_CORNER)
    val baseColor = when {
        active || key.style == KeyStyle.Accent -> MaterialTheme.colorScheme.primaryContainer
        key.style == KeyStyle.Special -> MaterialTheme.colorScheme.surfaceContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val contentColor = when {
        active || key.style == KeyStyle.Accent -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val backgroundColor = if (pressed) {
        lerp(baseColor, MaterialTheme.colorScheme.primary, 0.35f)
    } else {
        baseColor
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pointerIdRef[0] = down.id.value
                    pressed = true
                    currentHaptic()
                    currentOnPress(down.id.value)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        pressed = false
                        currentOnRelease(pointerIdRef[0])
                        pointerIdRef[0] = -1L
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (icon != KeyIcon.None) {
            KeyIconCanvas(
                icon = icon,
                color = contentColor,
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .fillMaxHeight(0.5f)
            )
        } else {
            Text(
                text = label,
                color = contentColor,
                fontSize = fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false
            )
        }
    }
}

/**
 * 边缘与角落的调整大小手柄
 */
@Composable
private fun ResizeHandles(
    rectProvider: () -> Rect,
    boundsProvider: () -> KeyboardBounds,
    onRectChange: (Rect) -> Unit,
    onDragEnd: () -> Unit
) {
    val density = LocalDensity.current
    val edgeSize = with(density) { EDGE_HANDLE_SIZE.toPx() }
    val cornerSize = with(density) { CORNER_HANDLE_SIZE.toPx() }

    val currentRect by rememberUpdatedState(rectProvider())
    val currentBounds by rememberUpdatedState(boundsProvider())
    val currentOnRectChange by rememberUpdatedState(onRectChange)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    // 四条边
    ResizeEdgeHandle(
        target = ResizeTarget.Left,
        currentRect = { currentRect },
        currentBounds = { currentBounds },
        onRectChange = { currentOnRectChange(it) },
        onDragEnd = { currentOnDragEnd() },
        offsetProvider = {
            IntOffset(
                (currentRect.left - edgeSize).roundToInt(),
                (currentRect.top + cornerSize).roundToInt()
            )
        },
        widthPx = edgeSize,
        heightPx = (currentRect.height - cornerSize * 2f).coerceAtLeast(0f)
    )
    ResizeEdgeHandle(
        target = ResizeTarget.Right,
        currentRect = { currentRect },
        currentBounds = { currentBounds },
        onRectChange = { currentOnRectChange(it) },
        onDragEnd = { currentOnDragEnd() },
        offsetProvider = {
            IntOffset(
                currentRect.right.roundToInt(),
                (currentRect.top + cornerSize).roundToInt()
            )
        },
        widthPx = edgeSize,
        heightPx = (currentRect.height - cornerSize * 2f).coerceAtLeast(0f)
    )
    ResizeEdgeHandle(
        target = ResizeTarget.Top,
        currentRect = { currentRect },
        currentBounds = { currentBounds },
        onRectChange = { currentOnRectChange(it) },
        onDragEnd = { currentOnDragEnd() },
        offsetProvider = {
            IntOffset(
                (currentRect.left + cornerSize).roundToInt(),
                (currentRect.top - edgeSize).roundToInt()
            )
        },
        widthPx = (currentRect.width - cornerSize * 2f).coerceAtLeast(0f),
        heightPx = edgeSize
    )
    ResizeEdgeHandle(
        target = ResizeTarget.Bottom,
        currentRect = { currentRect },
        currentBounds = { currentBounds },
        onRectChange = { currentOnRectChange(it) },
        onDragEnd = { currentOnDragEnd() },
        offsetProvider = {
            IntOffset(
                (currentRect.left + cornerSize).roundToInt(),
                currentRect.bottom.roundToInt()
            )
        },
        widthPx = (currentRect.width - cornerSize * 2f).coerceAtLeast(0f),
        heightPx = edgeSize
    )

    // 四个角落（优先于边缘）
    val corners = listOf(
        ResizeTarget.TopLeft to { r: Rect ->
            IntOffset((r.left - cornerSize / 2f).roundToInt(), (r.top - cornerSize / 2f).roundToInt())
        },
        ResizeTarget.TopRight to { r: Rect ->
            IntOffset((r.right - cornerSize / 2f).roundToInt(), (r.top - cornerSize / 2f).roundToInt())
        },
        ResizeTarget.BottomLeft to { r: Rect ->
            IntOffset((r.left - cornerSize / 2f).roundToInt(), (r.bottom - cornerSize / 2f).roundToInt())
        },
        ResizeTarget.BottomRight to { r: Rect ->
            IntOffset((r.right - cornerSize / 2f).roundToInt(), (r.bottom - cornerSize / 2f).roundToInt())
        }
    )
    corners.forEach { (target, cornerOffset) ->
        ResizeEdgeHandle(
            target = target,
            currentRect = { currentRect },
            currentBounds = { currentBounds },
            onRectChange = { currentOnRectChange(it) },
            onDragEnd = { currentOnDragEnd() },
            offsetProvider = { cornerOffset(currentRect) },
            widthPx = cornerSize,
            heightPx = cornerSize
        )
    }
}

/**
 * 单个调整大小手柄
 */
@Composable
private fun ResizeEdgeHandle(
    target: ResizeTarget,
    currentRect: () -> Rect,
    currentBounds: () -> KeyboardBounds,
    onRectChange: (Rect) -> Unit,
    onDragEnd: () -> Unit,
    offsetProvider: () -> IntOffset,
    widthPx: Float,
    heightPx: Float
) {
    val density = LocalDensity.current
    DragHandle(
        modifier = Modifier
            .offset { offsetProvider() }
            .size(
                width = with(density) { widthPx.toDp() },
                height = with(density) { heightPx.toDp() }
            ),
        rectProvider = currentRect,
        onDrag = { startRect, dx, dy ->
            resizeKeyboardRect(startRect, target, dx, dy, currentBounds())
        },
        onRectChange = onRectChange,
        onDragEnd = onDragEnd
    )
}

/**
 * 通用拖拽区域
 *
 * 在根坐标（绝对坐标）空间中计算位移：手势开始时记录键盘起始矩形与手指绝对位置，
 * 每次移动用当前绝对位置减去起始位置得到位移，避免手柄随手柄移动而累积误差。
 */
@Composable
private fun DragHandle(
    modifier: Modifier,
    rectProvider: () -> Rect,
    onDrag: (startRect: Rect, dx: Float, dy: Float) -> Rect,
    onRectChange: (Rect) -> Unit,
    onDragEnd: () -> Unit
) {
    val currentRect by rememberUpdatedState(rectProvider())
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnRectChange by rememberUpdatedState(onRectChange)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val startCoords = coordinates ?: return@awaitEachGesture
                    if (!startCoords.isAttached) return@awaitEachGesture
                    val startAbsolute = startCoords.localToRoot(down.position)
                    val startRect = currentRect
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            val coords = coordinates ?: break
                            if (!coords.isAttached) break
                            val absolute = coords.localToRoot(change.position)
                            val newRect = currentOnDrag(
                                startRect,
                                absolute.x - startAbsolute.x,
                                absolute.y - startAbsolute.y
                            )
                            currentOnRectChange(newRect)
                        }
                    } finally {
                        currentOnDragEnd()
                    }
                }
            }
    )
}

/**
 * 键盘头部控制区：缩放、拖动、关闭
 */
@Composable
private fun KeyboardHeader(
    rectProvider: () -> Rect,
    boundsProvider: () -> KeyboardBounds,
    onRectChange: (Rect) -> Unit,
    onDragEnd: () -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    onZoom: (Boolean) -> Unit,
    onZoomEnd: () -> Unit
) {
    val density = LocalDensity.current
    val paddingPx = with(density) { PANEL_PADDING.toPx() }
    val currentRect by rememberUpdatedState(rectProvider())
    val currentBounds by rememberUpdatedState(boundsProvider())
    val currentOnReset by rememberUpdatedState(onReset)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnRectChange by rememberUpdatedState(onRectChange)

    val iconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
    val gripColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (currentRect.left + paddingPx).roundToInt(),
                    (currentRect.top + paddingPx).roundToInt()
                )
            }
            .size(
                width = with(density) { (currentRect.width - paddingPx * 2f).coerceAtLeast(1f).toDp() },
                height = HEADER_HEIGHT
            )
    ) {
        // 左侧：缩小 / 放大
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderIconButton(
                icon = HeaderIcon.Minus,
                iconColor = iconColor,
                onPress = { onZoom(false) },
                onRelease = onZoomEnd,
                repeatOnHold = true
            )
            HeaderIconButton(
                icon = HeaderIcon.Plus,
                iconColor = iconColor,
                onPress = { onZoom(true) },
                onRelease = onZoomEnd,
                repeatOnHold = true
            )
        }

        // 中间：拖动手柄（双击重置）
        GripHandle(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxHeight()
                .width(72.dp),
            gripColor = gripColor,
            currentRect = { currentRect },
            currentBounds = { currentBounds },
            onRectChange = { currentOnRectChange(it) },
            onDragEnd = { currentOnDragEnd() },
            onReset = { currentOnReset() }
        )

        // 右侧：关闭
        HeaderIconButton(
            modifier = Modifier.align(Alignment.CenterEnd),
            icon = HeaderIcon.Close,
            iconColor = iconColor,
            onPress = onClose,
            onRelease = {},
            repeatOnHold = false
        )
    }
}

/**
 * 头部拖动手柄
 */
@Composable
private fun GripHandle(
    gripColor: Color,
    currentRect: () -> Rect,
    currentBounds: () -> KeyboardBounds,
    onRectChange: (Rect) -> Unit,
    onDragEnd: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rectState by rememberUpdatedState(currentRect())
    val boundsState by rememberUpdatedState(currentBounds())
    val onRectChangeState by rememberUpdatedState(onRectChange)
    val onDragEndState by rememberUpdatedState(onDragEnd)
    val onResetState by rememberUpdatedState(onReset)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val lastTapRef = remember { longArrayOf(0L) }

    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val startCoords = coordinates
                    val startAbsolute = startCoords?.takeIf { it.isAttached }?.localToRoot(down.position)
                    val startRect = rectState
                    var moved = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            val coords = coordinates ?: continue
                            if (!coords.isAttached || startAbsolute == null) continue
                            val absolute = coords.localToRoot(change.position)
                            val dx = absolute.x - startAbsolute.x
                            val dy = absolute.y - startAbsolute.y
                            if (dx != 0f || dy != 0f) {
                                moved = true
                                onRectChangeState(moveKeyboardRect(startRect, dx, dy, boundsState))
                            }
                        }
                    } finally {
                        if (moved) {
                            onDragEndState()
                        }
                    }
                    if (!moved) {
                        val now = SystemClock.uptimeMillis()
                        val lastTap = lastTapRef[0]
                        lastTapRef[0] = now
                        if (now - lastTap <= DOUBLE_TAP_TIMEOUT_MS) {
                            onResetState()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(width = 28.dp, height = 16.dp)) {
            drawGripDots(gripColor)
        }
    }
}

/**
 * 头部图标按钮
 */
@Composable
private fun HeaderIconButton(
    icon: HeaderIcon,
    iconColor: Color,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    repeatOnHold: Boolean,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val pressedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    LaunchedEffect(pressed) {
        if (!pressed || !repeatOnHold) return@LaunchedEffect
        delay(ZOOM_REPEAT_DELAY_MS)
        while (true) {
            currentOnPress()
            delay(ZOOM_REPEAT_INTERVAL_MS)
        }
    }

    Box(
        modifier = modifier
            .size(width = 40.dp, height = HEADER_HEIGHT)
            .clip(RoundedCornerShape(8.dp))
            .background(if (pressed) pressedColor else Color.Transparent)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    currentOnPress()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        pressed = false
                        currentOnRelease()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            drawHeaderIcon(icon, iconColor)
        }
    }
}

private enum class HeaderIcon { Minus, Plus, Close }

// ---------- Canvas 绘制 ----------

private fun DrawScope.drawHeaderIcon(icon: HeaderIcon, color: Color) {
    val strokeWidth = size.minDimension * 0.12f
    when (icon) {
        HeaderIcon.Minus -> {
            drawLine(
                color = color,
                start = Offset(size.width * 0.22f, size.height * 0.5f),
                end = Offset(size.width * 0.78f, size.height * 0.5f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        HeaderIcon.Plus -> {
            drawLine(
                color = color,
                start = Offset(size.width * 0.22f, size.height * 0.5f),
                end = Offset(size.width * 0.78f, size.height * 0.5f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.5f, size.height * 0.22f),
                end = Offset(size.width * 0.5f, size.height * 0.78f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        HeaderIcon.Close -> {
            drawLine(
                color = color,
                start = Offset(size.width * 0.25f, size.height * 0.25f),
                end = Offset(size.width * 0.75f, size.height * 0.75f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.75f, size.height * 0.25f),
                end = Offset(size.width * 0.25f, size.height * 0.75f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawGripDots(color: Color) {
    val columns = 3
    val rows = 2
    val radius = size.minDimension * 0.1f
    val gapX = size.width / (columns + 1)
    val gapY = size.height / (rows + 1)
    for (row in 0 until rows) {
        for (column in 0 until columns) {
            drawCircle(
                color = color,
                radius = radius,
                center = Offset(gapX * (column + 1), gapY * (row + 1))
            )
        }
    }
}

private fun DrawScope.drawResizeAffordances(color: Color, cornerRadius: Float) {
    val lineColor = color.copy(alpha = 0.18f)
    val cornerColor = color.copy(alpha = 0.35f)
    val half = size.minDimension * 0.05f
    val inset = cornerRadius * 0.35f
    val strokeWidth = 1.5.dp.toPx()
    val centerX = size.width / 2f
    val centerY = size.height / 2f

    // 四条边中点的短线
    drawLine(
        color = lineColor,
        start = Offset(centerX - half, inset),
        end = Offset(centerX + half, inset),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
    drawLine(
        color = lineColor,
        start = Offset(centerX - half, size.height - inset),
        end = Offset(centerX + half, size.height - inset),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
    drawLine(
        color = lineColor,
        start = Offset(inset, centerY - half),
        end = Offset(inset, centerY + half),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
    drawLine(
        color = lineColor,
        start = Offset(size.width - inset, centerY - half),
        end = Offset(size.width - inset, centerY + half),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )

    // 四角略亮的标记
    val mark = cornerRadius * 0.55f
    val offset = cornerRadius * 0.3f
    val cornerStroke = Stroke(width = strokeWidth * 1.2f, cap = StrokeCap.Round)
    drawArc(
        color = cornerColor,
        startAngle = 180f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(offset, offset),
        size = Size(mark, mark),
        style = cornerStroke
    )
    drawArc(
        color = cornerColor,
        startAngle = 270f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(size.width - offset - mark, offset),
        size = Size(mark, mark),
        style = cornerStroke
    )
    drawArc(
        color = cornerColor,
        startAngle = 90f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(offset, size.height - offset - mark),
        size = Size(mark, mark),
        style = cornerStroke
    )
    drawArc(
        color = cornerColor,
        startAngle = 0f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(size.width - offset - mark, size.height - offset - mark),
        size = Size(mark, mark),
        style = cornerStroke
    )
}

@Composable
private fun KeyIconCanvas(
    icon: KeyIcon,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.16f
        when (icon) {
            KeyIcon.Shift -> drawShiftArrow(color, lock = false, strokeWidth = strokeWidth)
            KeyIcon.ShiftLock -> drawShiftArrow(color, lock = true, strokeWidth = strokeWidth)
            KeyIcon.Backspace -> drawBackspaceIcon(color, strokeWidth)
            KeyIcon.Enter -> drawEnterIcon(color, strokeWidth)
            KeyIcon.None -> Unit
        }
    }
}

private fun DrawScope.drawShiftArrow(color: Color, lock: Boolean, strokeWidth: Float) {
    val bottom = if (lock) 0.70f else 0.80f
    val path = Path().apply {
        moveTo(size.width * 0.5f, size.height * 0.14f)
        lineTo(size.width * 0.86f, size.height * 0.52f)
        lineTo(size.width * 0.64f, size.height * 0.52f)
        lineTo(size.width * 0.64f, size.height * (bottom - 0.06f))
        lineTo(size.width * 0.36f, size.height * (bottom - 0.06f))
        lineTo(size.width * 0.36f, size.height * 0.52f)
        lineTo(size.width * 0.14f, size.height * 0.52f)
        close()
    }
    drawPath(path, color)
    if (lock) {
        drawLine(
            color = color,
            start = Offset(size.width * 0.3f, size.height * 0.86f),
            end = Offset(size.width * 0.7f, size.height * 0.86f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawBackspaceIcon(color: Color, strokeWidth: Float) {
    val path = Path().apply {
        moveTo(size.width * 0.12f, size.height * 0.5f)
        lineTo(size.width * 0.36f, size.height * 0.22f)
        lineTo(size.width * 0.88f, size.height * 0.22f)
        lineTo(size.width * 0.88f, size.height * 0.78f)
        lineTo(size.width * 0.36f, size.height * 0.78f)
        close()
    }
    drawPath(path, color, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
    drawLine(
        color = color,
        start = Offset(size.width * 0.5f, size.height * 0.38f),
        end = Offset(size.width * 0.72f, size.height * 0.62f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color,
        start = Offset(size.width * 0.72f, size.height * 0.38f),
        end = Offset(size.width * 0.5f, size.height * 0.62f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawEnterIcon(color: Color, strokeWidth: Float) {
    val path = Path().apply {
        moveTo(size.width * 0.84f, size.height * 0.24f)
        lineTo(size.width * 0.84f, size.height * 0.56f)
        lineTo(size.width * 0.24f, size.height * 0.56f)
    }
    drawPath(path, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
    val head = Path().apply {
        moveTo(size.width * 0.44f, size.height * 0.34f)
        lineTo(size.width * 0.22f, size.height * 0.56f)
        lineTo(size.width * 0.44f, size.height * 0.78f)
    }
    drawPath(head, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
