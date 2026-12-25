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

package com.movtery.zalithlauncher.ui.guide.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.movtery.guide.GuideCallout
import com.movtery.guide.GuideCalloutOverlay
import com.movtery.guide.GuideScope
import com.movtery.zalithlauncher.R

/**
 * 主页底部胶囊的引导层
 *
 * 胶囊自左向右依次为版本信息、版本设置按钮与启动按钮，这里对三者分别标注说明。
 */
@Composable
fun MainVersionGuideOverlay(scope: GuideScope) {
    val anchors = scope.anchors
    if (anchors.size < 2) return

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    //按逻辑顺序（起点到终点）排列锚点
    val ordered = if (isRtl) {
        anchors.sortedByDescending { it.left }
    } else {
        anchors.sortedBy { it.left }
    }

    val callouts = mutableListOf<GuideCallout>()

    //版本信息：点击进入版本管理
    callouts.add(
        GuideCallout(target = ordered.first()) {
            CalloutLabel {
                Text(stringResource(R.string.guide_main_version_list))
            }
        }
    )

    //启动按钮：位于胶囊末端
    callouts.add(
        GuideCallout(target = ordered.last()) {
            CalloutLabel {
                Text(stringResource(R.string.guide_main_version_launch))
            }
        }
    )

    //版本设置按钮：位于版本信息与启动按钮之间
    if (ordered.size >= 3) {
        callouts.add(
            GuideCallout(target = ordered[1]) {
                CalloutLabel {
                    Text(stringResource(R.string.guide_main_version_icon_title))
                    Text(stringResource(R.string.guide_main_version_icon_text))
                }
            }
        )
    }

    GuideCalloutOverlay(
        animations = scope.animations,
        callouts = callouts
    )
}

@Composable
private fun CalloutLabel(
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .widthIn(max = 320.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.65f))
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides MaterialTheme.typography.bodyMedium
        ) {
            Column(
                modifier = Modifier.padding(all = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                content = content
            )
        }
    }
}
