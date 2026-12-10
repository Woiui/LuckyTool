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
 * `local.jiege.hook.tilt.TiltShiftCapture`，按本机 ColorOS 17 / 相机 7.013.72 复核后
 * 改写成 KavaRef 体系。配置侧的解锁由 KSU 模块 omnicam_rmx3888 完成（camera_unit_config
 * 的 mode_type_list 加 tilt_shift_mode），特性标志由 [HookCameraConfig] 提供。
 *
 * 本机实测：模式本身、引擎算法 `aps_algo_tilt_shift`、`libCaptureBokeh.so` 的
 * `TiltShiftBokeh`、mode_data.db 的 tiltShift 行都在，缺的是把算法塞进拍照清单。
 *
 * 两处 hook：
 * 1. 成片算法清单：引擎用预览决策算出的清单（ApsProcessor.mApsAlgoFlags），里面没有
 *    移轴节点；应用自己拼的清单只在没有决策结果时才用。移轴开启且模糊值 > 0 时，把
 *    aps_algo_tilt_shift 插到 aps_algo_rotate_mirror 之前。
 * 2. 输出用例：移轴成片走普通 MFNR，需要 capture_yuv 流，而本机 8 位拍照配置用的是
 *    sat_photo_none_yuv_case（没有 capture_yuv），HAL 会因为请求里没有对应链接而中止。
 *    对 TiltShiftPhotoMode 换回带 capture_yuv 的 sat_photo_case。
 */
class TiltShiftCapture : YukiBaseHooker() {

    companion object {
        private const val TAG = "TiltShiftCapture"
        private const val SDK = "com.oplus.ocs.camera."
        private const val PHOTO_MODE = SDK + "producer.mode.PhotoMode"
        private const val TILT_SHIFT_MODE = SDK + "producer.mode.TiltShiftPhotoMode"
        private const val APS_PROCESSOR = SDK + "consumer.ApsProcessor"
        private const val REQUEST_TAG = SDK + "common.util.CameraRequestTag"
        private const val PARAMETER_KEYS = SDK + "common.util.ParameterKeys"

        private const val ALGO_TILT_SHIFT = "aps_algo_tilt_shift"
        private const val ALGO_ROTATE_MIRROR = "aps_algo_rotate_mirror"

        private const val USE_CASE = "sat_photo_none_yuv_case"
        private const val USE_CASE_FULL = "sat_photo_none_yuv_full_size_case"
        private const val USE_CASE_YUV = "sat_photo_case"
        private const val USE_CASE_YUV_FULL = "sat_photo_full_size_case"

        private const val FIELD_TILT_OPEN = "mbTiltShiftOpen"
        private const val FIELD_TILT_BLUR = "mTiltShiftBlurValue"
        private const val FIELD_ALGO_KEY = "KEY_CAPTURE_ALGO_LIST"
    }

    override fun onHook() {
        hookUseCase()
        hookCaptureAlgorithm()
    }

    /**
     * 移轴成片需要 capture_yuv：把 none_yuv 用例换成带 yuv 的。
     *
     * 方法由 PhotoMode 声明，TiltShiftPhotoMode 继承，因此只在实例类型匹配时改。
     */
    private fun hookUseCase() {
        val tiltClass = TILT_SHIFT_MODE.toClassOrNull() ?: run {
            YLog.warn("$TAG: TiltShiftPhotoMode 不存在，跳过用例修正")
            return
        }
        PHOTO_MODE.toClassOrNull()?.resolve()?.apply {
            firstMethod {
                name = "getSurfaceUseCase"
                parameterCount = 3
            }.hook {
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
    }

    /**
     * 把移轴算法插进拍照算法清单。
     */
    private fun hookCaptureAlgorithm() {
        val algorithmKey = PARAMETER_KEYS.toClassOrNull()?.resolve()
            ?.firstField { name = FIELD_ALGO_KEY }?.get<Any?>() ?: run {
            YLog.warn("$TAG: ParameterKeys.$FIELD_ALGO_KEY 不存在，跳过算法注入")
            return
        }
        APS_PROCESSOR.toClassOrNull()?.resolve()?.apply {
            firstMethod {
                name = "createMetaItemInfo"
                parameterCount = 1
            }.hook {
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
                            .invoke<Any?>(algorithmKey)
                        val current = (raw as? Array<*>)?.mapNotNull { it as? String }
                            ?: return@after
                        if (current.contains(ALGO_TILT_SHIFT)) return@after
                        val updated = current.toMutableList()
                        val at = updated.indexOf(ALGO_ROTATE_MIRROR)
                        updated.add(if (at < 0) updated.size else at, ALGO_TILT_SHIFT)
                        meta.asResolver()
                            .firstMethod { name = "setParameter"; parameterCount = 2 }
                            .invoke(algorithmKey, updated.toTypedArray())
                        YLog.debug("$TAG: 算法清单已注入 $ALGO_TILT_SHIFT -> $updated")
                    }.onFailure {
                        YLog.warn("$TAG: 算法注入失败 ${it.message}")
                    }
                }
            }
        }
    }
}
