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

package com.movtery.zalithlauncher.ui.screens.content

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.cardgrid.state.rememberCardGridState
import com.movtery.guide.guideNode
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.CutoutBox
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.rememberAnimatedContext
import com.movtery.zalithlauncher.ui.guide.GuideKeys
import com.movtery.zalithlauncher.ui.liquidglass.controls.LiquidButton
import com.movtery.zalithlauncher.ui.liquidglass.glass
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.content.elements.CommonVersionInfoLayout
import com.movtery.zalithlauncher.ui.screens.content.elements.VersionIconImage
import com.movtery.zalithlauncher.ui.screens.content.home.HomeGrid
import com.movtery.zalithlauncher.ui.screens.content.home.server.LocalServerCardQuickPlay
import com.movtery.zalithlauncher.ui.screens.content.home.version.LocalHomeCardLauncher
import com.movtery.zalithlauncher.ui.screens.content.home.version.LocalHomeCardVersionSettings
import com.movtery.zalithlauncher.ui.theme.festivals.FestivalTitleText
import com.movtery.zalithlauncher.utils.festival.Festival
import com.movtery.zalithlauncher.utils.festival.getTodayFestivals
import com.movtery.zalithlauncher.utils.isChinese
import com.movtery.zalithlauncher.viewmodel.ScreenBackStackViewModel
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * 底部操作胶囊的常规高度
 */
private val PillHeight = 72.dp

/**
 * 底部操作胶囊在矮窗口下的高度
 */
private val CompactPillHeight = 64.dp

/**
 * 矮窗口判定阈值（屏幕高度，单位 dp）
 */
private const val ShortWindowHeight = 360

/**
 * 窄窗口判定阈值（屏幕宽度，单位 dp）
 */
private const val NarrowWindowWidth = 360

/**
 * 胶囊内部左侧的内容边距
 */
private val PillPadding = 16.dp

/**
 * 胶囊内部右侧的内容边距
 */
private val PillPaddingEnd = 8.dp

/**
 * 版本设置按钮的尺寸
 */
private val VersionButtonSize = 48.dp

/**
 * 启动按钮的高度
 */
private val LaunchButtonHeight = 52.dp

/**
 * 矮窗口下启动按钮的高度
 */
private val CompactLaunchButtonHeight = 48.dp

/**
 * 启动按钮的最小宽度
 */
private val LaunchButtonMinWidth = 124.dp

/**
 * 窄窗口下启动按钮的最小宽度（仅展示图标）
 */
private val LaunchButtonNarrowMinWidth = 72.dp

/**
 * 启动器名称的字号
 */
private val LauncherNameSize = 28.sp

/**
 * 矮窗口下启动器名称的字号
 */
private val CompactLauncherNameSize = 22.sp

/**
 * 节日问候语的字号
 */
private val FestivalGreetingSize = 16.sp

/**
 * 启动器主页屏幕
 *
 * 布局：中部为卡片网格，底部为一整条胶囊操作栏（版本信息 + 版本设置 + 启动）。
 */
@Composable
fun LauncherScreen(
    backStackViewModel: ScreenBackStackViewModel,
    navigateToVersions: (Version) -> Unit,
    onLaunchGame: (Version?) -> Unit,
    onQuickPlayServer: (Version?, String) -> Unit,
    onOpenLink: (String) -> Unit,
    startGuideOnce: (GuideKeys.Keys) -> Unit,
) {
    LaunchedEffect(Unit) {
        //发起新手引导
        startGuideOnce(GuideKeys.Main)
    }

    BaseScreen(
        screenKey = NormalNavKey.LauncherMain,
        currentKey = backStackViewModel.mainScreen.currentKey
    ) { isVisible ->
        val toVersionManageScreen: () -> Unit = {
            backStackViewModel.mainScreen.removeAndNavigateTo(
                remove = NestedNavKey.VersionSettings::class,
                screenKey = NormalNavKey.VersionsManager
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            //网格占据剩余空间，底部留给操作胶囊
            val gridModifier = Modifier.weight(1f)

            CompositionLocalProvider(
                LocalUriHandler provides object : UriHandler {
                    override fun openUri(uri: String) {
                        onOpenLink(uri)
                    }
                }
            ) {
                ContentMenu(
                    modifier = gridModifier.guideNode(
                        key = GuideKeys.Main.Step.CardTip,
                        holeShape = RectangleShape
                    ),
                    isVisible = isVisible,
                    onLaunchGame = { version ->
                        onLaunchGame(version)
                    },
                    onQuickPlayServer = onQuickPlayServer,
                    onOpenVersionSettings = navigateToVersions
                )
            }

            HomeBottomBar(
                toVersionManageScreen = toVersionManageScreen,
                toVersionSettingsScreen = { version ->
                    navigateToVersions(version)
                },
                onLaunchGame = { version ->
                    onLaunchGame(version)
                }
            )
        }
    }
}

@Composable
private fun ContentMenu(
    isVisible: Boolean,
    onLaunchGame: (Version) -> Unit,
    onQuickPlayServer: (Version?, String) -> Unit,
    onOpenVersionSettings: (Version) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = rememberAnimatedContext(isVisible = isVisible)
    val gridState = rememberCardGridState()

    CompositionLocalProvider(
        LocalHomeCardLauncher provides onLaunchGame,
        LocalHomeCardVersionSettings provides onOpenVersionSettings,
        LocalServerCardQuickPlay provides onQuickPlayServer
    ) {
        HomeGrid(
            state = gridState,
            isVisible = isVisible,
            modifier = modifier
                .fillMaxSize()
                .animated(ctx)
        )
    }
}

/**
 * 主页底部的胶囊操作栏：启动器名称 + 节日问候语 + 版本信息 + 版本设置 + 启动按钮
 */
@Composable
private fun HomeBottomBar(
    toVersionManageScreen: () -> Unit,
    toVersionSettingsScreen: (Version) -> Unit,
    onLaunchGame: (Version?) -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    //窗口高度不足时使用更紧凑的胶囊与字号
    val shortWindow = configuration.screenHeightDp < ShortWindowHeight
    //窗口过窄时启动按钮仅展示图标，避免与版本信息互相挤压
    val narrowWindow = configuration.screenWidthDp < NarrowWindowWidth

    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
            )
            .padding(horizontal = 8.dp)
            .padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LauncherTitleColumn(shortWindow = shortWindow)

        Spacer(modifier = Modifier.height(16.dp))

        BottomPill(
            height = if (shortWindow) CompactPillHeight else PillHeight,
            launchButtonHeight = if (shortWindow) CompactLaunchButtonHeight else LaunchButtonHeight,
            launchButtonMinWidth = if (narrowWindow) {
                LaunchButtonNarrowMinWidth
            } else {
                LaunchButtonMinWidth
            },
            launchButtonIconOnly = narrowWindow,
            toVersionManageScreen = toVersionManageScreen,
            toVersionSettingsScreen = toVersionSettingsScreen,
            onLaunchGame = onLaunchGame
        )
    }
}

/**
 * 启动器名称与节日问候语，纵向居中显示于胶囊上方
 *
 * 名称始终展示；问候语仅在当天存在节日且节日彩蛋开关开启时展示，
 * 节日结束后会在下一个本地零点自动消失。
 */
@Composable
private fun LauncherTitleColumn(
    shortWindow: Boolean,
    modifier: Modifier = Modifier
) {
    val festivals = rememberTodayFestivals()
    //节日彩蛋开关关闭时同样不展示问候语
    val festivalEffectsEnabled = LauncherSettings.launcherFestivalEffects.state
    val showGreeting = festivalEffectsEnabled && festivals.isNotEmpty()

    Column(
        modifier = modifier.animateContentSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = BuildKeys.LAUNCHER_NAME,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = if (shortWindow) CompactLauncherNameSize else LauncherNameSize,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (showGreeting) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(animationSpec = tween(durationMillis = 200))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(4.dp))

                    FestivalTitleText(
                        festivals = festivals,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = FestivalGreetingSize
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 记录今天的节日，并在回到前台或跨过本地零点时重新计算
 *
 * 复用节日自身的日期判定规则，不在进程启动时固定结果。
 */
@Composable
private fun rememberTodayFestivals(): List<Festival> {
    val context = LocalContext.current
    val festivalsState = remember(context) {
        mutableStateOf(getTodayFestivals(LocalDate.now(), isChinese(context)))
    }

    fun refresh() {
        festivalsState.value = getTodayFestivals(LocalDate.now(), isChinese(context))
    }

    //回到前台时重新计算
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    //跨过本地零点时重新计算
    LaunchedEffect(context) {
        while (isActive) {
            delay(millisUntilNextMidnight())
            refresh()
        }
    }

    return festivalsState.value
}

/**
 * 距离下一个本地零点的毫秒数
 */
private fun millisUntilNextMidnight(): Long {
    val now = LocalDateTime.now()
    val nextMidnight = LocalDate.now().plusDays(1).atStartOfDay()
    return Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1_000L)
}

/**
 * 底部胶囊操作栏
 *
 * 自左向右：版本信息、版本设置按钮、弹性空白、启动按钮。
 */
@Composable
private fun BottomPill(
    height: Dp,
    launchButtonHeight: Dp,
    launchButtonMinWidth: Dp,
    launchButtonIconOnly: Boolean,
    toVersionManageScreen: () -> Unit,
    toVersionSettingsScreen: (Version) -> Unit,
    onLaunchGame: (Version?) -> Unit,
    modifier: Modifier = Modifier
) {
    val versionState = VersionsManager.currentVersion.collectAsStateWithLifecycle()
    val version = versionState.value
    val isRefreshing by VersionsManager.isRefreshing.collectAsStateWithLifecycle()
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()

    var showList by remember { mutableStateOf(false) }
    var versionRow by remember { mutableStateOf<LayoutCoordinates?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .glass(
                shape = RoundedCornerShape(percent = 50),
                tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                blurRadius = 10.dp,
                surfaceAlpha = 0.42f,
                lens = false
            )
    ) {
        //版本信息需要为右侧的按钮预留空间，避免窄屏下互相挤压
        val versionMaxWidth = (
                maxWidth - PillPadding - PillPaddingEnd -
                        12.dp - VersionButtonSize - launchButtonMinWidth
                ).coerceAtLeast(48.dp)

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = PillPadding, end = PillPaddingEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 版本列表下拉菜单
            VersionListMenu(
                show = showList,
                versions = versions,
                menuAnchor = versionRow,
                version = version,
                onLaunchGame = onLaunchGame,
                onDismissRequest = { showList = false }
            )

            // 版本信息
            Column(
                modifier = Modifier
                    .widthIn(max = versionMaxWidth)
                    .combinedClickable(
                        role = Role.Button,
                        onClick = toVersionManageScreen,
                        onLongClick = { showList = versions.isNotEmpty() }
                    )
                    .guideNode(
                        key = GuideKeys.Main.Step.VersionList,
                        holeShape = RoundedCornerShape(12.dp)
                    )
                    .onGloballyPositioned { coordinates ->
                        versionRow = coordinates
                    }
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (version == null) {
                    Text(
                        text = stringResource(R.string.versions_manage_no_versions),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge
                    )
                } else {
                    Text(
                        text = version.getVersionName(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge
                    )

                    if (isRefreshing) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (version.isValid()) {
                        Text(
                            text = version.getVersionSummary(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // 版本设置按钮
            VersionSettingsButton(
                modifier = Modifier.guideNode(
                    key = GuideKeys.Main.Step.VersionList,
                    holeShape = CircleShape
                ),
                version = version,
                onClick = {
                    version?.let { toVersionSettingsScreen(it) }
                }
            )

            Spacer(modifier = Modifier.weight(1f))

            // 启动按钮
            PlayButton(
                modifier = Modifier.guideNode(
                    key = GuideKeys.Main.Step.VersionList,
                    holeShape = RoundedCornerShape(26.dp)
                ),
                height = launchButtonHeight,
                minWidth = launchButtonMinWidth,
                iconOnly = launchButtonIconOnly,
                enabled = version != null,
                refreshing = isRefreshing,
                onClick = { onLaunchGame(null) }
            )
        }
    }
}

/**
 * 胶囊内的启动按钮
 *
 * 使用 Liquid 胶囊按钮，浅蓝色底 + 深色图标与文字；
 * 没有选中版本时置灰且不可点击，刷新版本时展示进度指示。
 */
@Composable
private fun PlayButton(
    height: Dp,
    minWidth: Dp,
    iconOnly: Boolean,
    enabled: Boolean,
    refreshing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = MaterialTheme.colorScheme.onPrimary

    Box(
        modifier = modifier.height(height),
        contentAlignment = Alignment.Center
    ) {
        LiquidButton(
            onClick = onClick,
            modifier = Modifier.widthIn(min = minWidth),
            enabled = enabled,
            tint = MaterialTheme.colorScheme.primary
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (refreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = contentColor,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        modifier = Modifier.size(20.dp),
                        painter = painterResource(R.drawable.ic_play_arrow_filled),
                        contentDescription = stringResource(R.string.main_launch_game),
                        tint = contentColor
                    )
                }

                if (!iconOnly) {
                    Text(
                        text = stringResource(R.string.main_launch_game),
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 版本设置按钮：版本图标 + 齿轮角标
 */
@Composable
private fun VersionSettingsButton(
    version: Version?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(VersionButtonSize),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        onClick = onClick,
        enabled = version != null
    ) {
        Box(
            modifier = Modifier.alpha(if (version != null) 1f else 0.38f),
            contentAlignment = Alignment.Center
        ) {
            CutoutBox(
                modifier = Modifier.size(36.dp),
                cutoutRadius = 20.dp,
                overlayAlignment = Alignment.BottomEnd,
                overlay = {
                    Icon(
                        modifier = Modifier.size(16.dp),
                        painter = painterResource(R.drawable.ic_settings_filled),
                        contentDescription = stringResource(R.string.versions_manage_settings)
                    )
                }
            ) {
                VersionIconImage(
                    modifier = Modifier.fillMaxSize(),
                    version = version
                )
            }
        }
    }
}

@Composable
private fun VersionListMenu(
    show: Boolean,
    versions: List<Version>,
    menuAnchor: LayoutCoordinates?,
    version: Version?,
    onLaunchGame: (Version?) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val menuAnchorBounds = menuAnchor?.boundsInParent()
    val menuAnchorX = menuAnchorBounds?.left ?: 0f
    val menuAnchorHeight = menuAnchorBounds?.height ?: 0f

    DropdownMenu(
        expanded = show && menuAnchor != null && versions.isNotEmpty(),
        onDismissRequest = onDismissRequest,
        modifier = Modifier.width(260.dp),
        offset = DpOffset(
            x = with(LocalDensity.current) { menuAnchorX.toDp() },
            y = with(LocalDensity.current) { (-menuAnchorHeight).toDp() } - 8.dp
        ),
        shape = MaterialTheme.shapes.extraLarge
    ) {
        versions.forEach { version0 ->
            DropdownMenuItem(
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CommonVersionInfoLayout(
                            modifier = Modifier.weight(1f),
                            version = version0,
                            iconSize = 28.dp
                        )
                        IconButton(
                            onClick = {
                                onLaunchGame(version0)
                                onDismissRequest()
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_play_arrow_filled),
                                contentDescription = stringResource(R.string.main_launch_game),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                onClick = {
                    if (version == version0) return@DropdownMenuItem
                    VersionsManager.saveVersion(version0)
                    onDismissRequest()
                }
            )
        }
    }
}
