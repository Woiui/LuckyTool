package com.luckyzyx.luckytool.hook.scopes.camera

import android.view.SurfaceControl
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.toClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog

/**
 * 取景器亮度与相册一致（实验功能）。
 *
 * 移植来源：OmniCam Opus 3.4.0（GPL-3.0）的 hook/preview/ViewfinderHdr.java。
 * 相机把取景器图层标记成 HDR_EDR（8 << 16），系统 EDR 策略因此按
 * cameraPreviewMaxNit 上限压亮度；相册里同一张照片是 HDR_IMAGE（1 << 16），
 * 走默认策略。这里把取景器的高 16 位改成 HDR_IMAGE。
 *
 * 注意：初版还照搬了「把 HDR 变换容差改成 -Infinity」的做法，本机（RMX3888 /
 * 相机 7.013.72）实测会让预览整块变黑，已移除。现在只改类型位，且只在宿主
 * 确实用 EDR 位标记预览时才动，其他情况一律放行。
 *
 * 目标：`com.oplus.view.OplusEdrUtils.setEdrFlags(SurfaceControl,
 * SurfaceControl.Transaction, int)`，位于 oplus-framework.jar，未混淆。
 */
class ViewfinderHdrPatch : YukiBaseHooker() {

    private companion object {
        const val TYPE_MASK = 0xFFFF0000.toInt()
        const val TYPE_HDR_EDR = 8 shl 16
        const val TYPE_HDR_IMAGE = 1 shl 16
    }

    override fun onHook() {
        val clazz = "com.oplus.view.OplusEdrUtils".toClassOrNull() ?: run {
            YLog.warn("ViewfinderHdr: OplusEdrUtils not found")
            return
        }
        clazz.resolve().firstMethod {
            name = "setEdrFlags"
            parameters(SurfaceControl::class, SurfaceControl.Transaction::class, Int::class)
        }.hook {
            before {
                val flags = args.getOrNull(2) as? Int ?: return@before
                if (flags and TYPE_MASK != TYPE_HDR_EDR) return@before
                args[2] = (flags and TYPE_MASK.inv()) or TYPE_HDR_IMAGE
            }
        }
        YLog.debug("ViewfinderHdr: setEdrFlags hooked")
    }
}
