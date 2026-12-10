package com.luckyzyx.luckytool.hook.scopes.systemui

import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.intercept
import com.highcapable.yukihookapi.extension.kavaref.toClass
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog
import com.luckyzyx.luckytool.utils.ModulePrefs

/**
 * 跳过开始录制或投射（屏幕共享）的系统授权页。
 *
 * Source com.android.systemui.mediaprojection.MediaProjectionServiceHelper#hasProjectionPermission(Int, String)
 *
 * 这个静态方法位于 MediaProjectionPermissionActivity 判定链的最前面：返回 true 时
 * Activity 直接 setResult(EXTRA_MEDIA_PROJECTION) 后 finish，完全不建 UI。也正因为排在
 * 前面，无条件返回 true 会连带绕过 isScreenCaptureCompletelyDisabled() 与
 * forbidRecordScreenState（MDM、设备所有者的禁截屏策略），所以这里不做无条件放行，
 * 而是按「探测 / 白名单 / 全部」三态处理，参数是请求方 uid 与包名：
 *
 * - probe：只把 uid 与包名写进日志，原样放行（先确认这个应用真的走这条链）
 * - whitelist：包名在列表内才放行，其余原样放行
 * - all：等效旧的无条件放行
 *
 * 三态存放在 media_projection_consent_mode，白名单存放在
 * media_projection_consent_packages（换行、逗号、分号都算分隔符）。
 * 偏好按调用实时读取，改完白名单不必重启 SystemUI。
 */
object RemoveStartRecordingOrCastingDialog : YukiBaseHooker() {

    private const val PREF_MODE = "media_projection_consent_mode"
    private const val PREF_PACKAGES = "media_projection_consent_packages"

    private const val MODE_ALL = "all"
    private const val MODE_WHITELIST = "whitelist"
    private const val MODE_PROBE = "probe"

    override fun onHook() {
        //Source MediaProjectionServiceHelper
        "com.android.systemui.mediaprojection.MediaProjectionServiceHelper".toClass().resolve()
            .apply {
                firstMethod {
                    name = "hasProjectionPermission"
                    parameters(Int::class, String::class)
                    returnType = Boolean::class
                }.intercept {
                    //intercept 块里的 arg() 返回 Any?，取参数只能强转
                    val uid = arg(0) as? Int ?: -1
                    val packageName = arg(1) as? String ?: ""
                    when (currentMode()) {
                        MODE_ALL -> {
                            YLog.info(
                                "RemoveStartRecordingOrCastingDialog -> 全部放行 uid=$uid pkg=$packageName"
                            )
                            true
                        }

                        MODE_WHITELIST -> if (packageName.isNotEmpty() && packageName in whitelist()) {
                            YLog.info(
                                "RemoveStartRecordingOrCastingDialog -> 白名单放行 uid=$uid pkg=$packageName"
                            )
                            true
                        } else {
                            YLog.info(
                                "RemoveStartRecordingOrCastingDialog -> 未命中白名单 uid=$uid pkg=$packageName"
                            )
                            proceed()
                        }

                        //探测：原样放行，只留下「谁在申请」的证据
                        else -> {
                            val original = proceed()
                            YLog.info(
                                "RemoveStartRecordingOrCastingDialog -> 探测 uid=$uid pkg=$packageName 原值=$original"
                            )
                            original
                        }
                    }
                }
            }
    }

    /** 当前处理方式；偏好缺失时按探测处理，既不静默放行也不静默失效 */
    private fun currentMode(): String = runCatching {
        preferences(ModulePrefs).getString(PREF_MODE, MODE_PROBE)
    }.getOrNull() ?: MODE_PROBE

    /** 白名单：换行、逗号、分号都算分隔符，顺手去掉空白与空行 */
    private fun whitelist(): Set<String> = runCatching {
        preferences(ModulePrefs).getString(PREF_PACKAGES, "").orEmpty()
            .split('\n', ',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }.getOrDefault(emptySet())
}
