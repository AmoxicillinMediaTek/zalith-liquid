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

package com.movtery.zalithlauncher.game.input

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * 内置键盘的几何信息
 *
 * 坐标与尺寸均保存为相对容器大小的比例，容器尺寸变化（旋转、不同屏幕）时按比例还原并重新限制在容器内。
 * [width]、[height] 不大于 0 时表示尚未保存过，使用默认位置与尺寸。
 */
@Parcelize
data class BuiltInKeyboardGeometry(
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 0f,
    val height: Float = 0f
) : Parcelable {
    /** 是否已经保存过几何信息 */
    val isSet: Boolean
        get() = width > 0f && height > 0f
}
