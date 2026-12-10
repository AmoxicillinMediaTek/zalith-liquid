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

package com.movtery.zalithlauncher.game.launch

import android.app.ActivityManager
import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.music.InGameMusicPlayer
import com.movtery.zalithlauncher.notification.NOTIFICATION_ID_GAME_SERVICE
import com.movtery.zalithlauncher.notification.NotificationChannelData
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlin.system.exitProcess

private const val TAG = "GameService"

class GameService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        //确保服务处于前台
        startForegroundNotification()
        return START_NOT_STICKY
    }

    /**
     * 任务被划掉时，前台服务默认会继续保活整个游戏进程，导致 JVM/OpenAL 线程残留。
     * 这里先释放音乐播放器，确认没有其他任务仍承载游戏 Activity 后结束进程。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.i("GameProcess", "Game task removed from recents")
        InGameMusicPlayer.releaseActive()

        Handler(Looper.getMainLooper()).postDelayed({
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null && GameProcessCleaner.hasGameTask(am)) {
                Log.i("GameProcess", "Another task still hosts the game activity, keeping the process alive")
            } else {
                Log.i("GameProcess", "No game task remains, killing the game process")
                android.os.Process.killProcess(android.os.Process.myPid())
                exitProcess(0)
            }
        }, 300L)
    }

    private fun startForegroundNotification() {
        val data = NotificationChannelData.GAME_SERVICE_CHANNEL

        val notification: Notification = NotificationCompat.Builder(this, data.channelId)
            .setContentTitle(getString(R.string.notification_jvm_running_name))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSmallIcon(R.mipmap.ic_launcher)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID_GAME_SERVICE,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID_GAME_SERVICE, notification)
            }
        } catch (e: Exception) {
            //提升期间应用退至后台时系统会拒绝前台身份，此时保活已无意义
            Logger.error(TAG, "Failed to start foreground notification", e)
        }
    }
}
