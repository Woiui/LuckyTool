package com.luckyzyx.luckytool.hook.scopes.camera

import com.highcapable.kavaref.KavaRef.Companion.asResolver
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.toClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog

/**
 * 移轴模式（tilt-shift）的成片修复。
 *
 * 移植自 OmniCam Opus 3.4.0（GPL-3.0，作者 benbaobaoshigemi）的
 * `local.jiege.hook.tilt.TiltShiftCapture`。
 *
 * 模式本身的解锁由 [com.luckyzyx.luckytool.data.CameraUnlockCatalog] 的
 * `com.oplus.feature.tilt.shift.photo.support` 与 KSU 模块 omnicam_rmx3888 完成：
 * 实测相机 7.013.72 已能在「更多」里进入移轴模式，预览链路（libCaptureBokeh 的
 * TiltShiftBokeh）正常出图。
 *
 * OmniCam 原始实现的两处 hook 依赖 ColorOS 16 相机（7.006.x）的
 * `producer.mode.PhotoMode#getSurfaceUseCase`、
 * `consumer.ApsProcessor#createMetaItemInfo` 与
 * `common.util.ParameterKeys`。按 7.013.72 的 dex 字符串核对，这三者都已不存在
 * （也无 createMetaItemInfo / getSurfaceUseCase / sat_photo_none_yuv_case），
 * 因此这里只做能力探测：命中则注入，未命中记一条日志后退出，
 * 不再抛异常打断同进程的其他 hooker。
 */
class TiltShiftCapture : YukiBaseHooker() {

    companion object {
        private const val TAG = "TiltShiftCapture"
        private const val SDK = "com.oplus.ocs.camera."
        private const val PHOTO_MODE = SDK + "producer.mode.PhotoMode"
        private const val TILT_SHIFT_MODE = SDK + "producer.mode.TiltShiftPhotoMode"
        private const val APS_PROCESSOR = SDK + "consumer.ApsProcessor"

        private const val ALGO_TILT_SHIFT = "aps_algo_tilt_shift"
        private const val ALGO_ROTATE_MIRROR = "aps_algo_rotate_mirror"

        private const val USE_CASE = "sat_photo_none_yuv_case"
        private const val USE_CASE_FULL = "sat_photo_none_yuv_full_size_case"
        private const val USE_CASE_YUV = "sat_photo_case"
        private const val USE_CASE_YUV_FULL = "sat_photo_full_size_case"

        private const val FIELD_TILT_OPEN = "mbTiltShiftOpen"
        private const val FIELD_TILT_BLUR = "mTiltShiftBlurValue"

        //旧版相机参数键常量 KEY_CAPTURE_ALGO_LIST，其值在 dex 里就是字面量 cap_algo_list
        private const val FIELD_ALGO_KEY = "cap_algo_list"
    }

    override fun onHook() {
        //两处修复都只在旧版相机上成立，分别包裹，一处失效不影响另一处
        runCatching { hookUseCase() }
            .onFailure { YLog.warn("$TAG: 用例修正异常 ${it.message}") }
        runCatching { hookCaptureAlgorithm() }
            .onFailure { YLog.warn("$TAG: 算法注入异常 ${it.message}") }
    }

    /**
     * 移轴成片需要 capture_yuv：把 none_yuv 用例换成带 yuv 的。
     *
     * 方法由 PhotoMode 声明，TiltShiftPhotoMode 继承，因此只在实例类型匹配时改。
     */
    private fun hookUseCase() {
        val tiltClass = TILT_SHIFT_MODE.toClassOrNull()
        val photoMode = PHOTO_MODE.toClassOrNull()
        if (tiltClass == null || photoMode == null) {
            YLog.warn("$TAG: 当前相机版本没有 PhotoMode/TiltShiftPhotoMode，跳过用例修正")
            return
        }
        val method = runCatching {
            photoMode.resolve().firstMethod {
                name = "getSurfaceUseCase"
                parameterCount = 3
            }
        }.getOrNull() ?: run {
            YLog.warn("$TAG: getSurfaceUseCase 不存在，跳过用例修正")
            return
        }
        method.hook {
            after {
                val current = result as? String ?: return@after
                val self = instance ?: return@after
                if (!tiltClass.isInstance(self)) return@after
                val target = when (current) {
                    USE_CASE -> USE_CASE_YUV
                    USE_CASE_FULL -> USE_CASE_YUV_FULL
                    else -> return@after
                }
                result = target
                YLog.debug("$TAG: use case $current -> $target")
            }
        }
    }

    /**
     * 把移轴算法插进拍照算法清单。
     */
    private fun hookCaptureAlgorithm() {
        val processor = APS_PROCESSOR.toClassOrNull() ?: run {
            YLog.warn("$TAG: 当前相机版本没有 ApsProcessor，跳过算法注入")
            return
        }
        val method = runCatching {
            processor.resolve().firstMethod {
                name = "createMetaItemInfo"
                parameterCount = 1
            }
        }.getOrNull() ?: run {
            YLog.warn("$TAG: createMetaItemInfo 不存在，跳过算法注入")
            return
        }
        method.hook {
            after {
                val tag = args?.getOrNull(0) ?: return@after
                val meta = result ?: return@after
                runCatching {
                    val open = tag.asResolver()
                        .firstField { name = FIELD_TILT_OPEN }.get<Boolean>() ?: false
                    val blur = tag.asResolver()
                        .firstField { name = FIELD_TILT_BLUR }.get<Int>() ?: 0
                    if (!open || blur <= 0) return@after
                    val raw = meta.asResolver()
                        .firstMethod { name = "get"; parameterCount = 1 }
                        .invoke<Any?>(FIELD_ALGO_KEY)
                    val current = (raw as? Array<*>)?.mapNotNull { it as? String }
                        ?: return@after
                    if (current.contains(ALGO_TILT_SHIFT)) return@after
                    val updated = current.toMutableList()
                    val at = updated.indexOf(ALGO_ROTATE_MIRROR)
                    updated.add(if (at < 0) updated.size else at, ALGO_TILT_SHIFT)
                    meta.asResolver()
                        .firstMethod { name = "setParameter"; parameterCount = 2 }
                        .invoke(FIELD_ALGO_KEY, updated.toTypedArray())
                    YLog.debug("$TAG: 算法清单已注入 $ALGO_TILT_SHIFT -> $updated")
                }.onFailure {
                    YLog.warn("$TAG: 算法注入失败 ${it.message}")
                }
            }
        }
    }
}
