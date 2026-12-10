package com.luckyzyx.luckytool.hook.scopes.otherapp

import android.os.Bundle
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.intercept
import com.highcapable.yukihookapi.extension.kavaref.toClass
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog
import com.luckyzyx.luckytool.utils.ModulePrefs

/**
 * 连接至 Windows 自带一份微软自己的媒体投影授权对话框。
 *
 * Source com.microsoft.deviceExperiences.permission.MediaProjectionPermissionActivity
 *
 * 这个对话框不是系统界面的 MediaProjectionPermissionActivity，系统侧改
 * hasProjectionPermission 的做法拦不到它，所以「移除开始录制或投射对话框」
 * 要在这个宿主里单独处理：原流程挂上对话框后立刻补一次「允许」，相当于用户点了允许。
 */
object HookMicrosoftDeviceIntegration : YukiBaseHooker() {
    override fun onHook() {
        //跟随「移除开始录制或投射对话框」开关
        if (!preferences(ModulePrefs).getBoolean("remove_start_recording_or_casting_dialog", false)) return

        "com.microsoft.deviceExperiences.permission.MediaProjectionPermissionActivity"
            .toClass().resolve().apply {
                firstMethodOrNull {
                    name = "onCreate"
                    parameters(Bundle::class)
                }?.intercept {
                    //先走原逻辑：Dagger 注入依赖、构建并挂上授权对话框
                    proceed()
                    val target = instance
                    if (target != null) {
                        runCatching {
                            target.javaClass.methods
                                .firstOrNull { it.name == "onPositiveButtonClick" }
                                ?.invoke(target)
                        }.onFailure {
                            YLog.warn("HookMicrosoftDeviceIntegration -> 自动允许失败: ${it.message}")
                        }
                    }
                } ?: YLog.warn("HookMicrosoftDeviceIntegration -> 找不到投影授权入口")
            }
    }
}
