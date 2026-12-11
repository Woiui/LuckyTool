package com.luckyzyx.luckytool.hook.scopes.camera

import android.view.SurfaceControl
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.toClass
import com.highcapable.yukihookapi.extension.kavaref.toClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog
import com.luckyzyx.luckytool.utils.DexkitUtils.checkDataList
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Modifier

/**
 * 取景器 HDR 亮度与相册一致。
 *
 * 移植来源：OmniCam Opus 3.4.0（GPL-3.0）的 hook/preview/ViewfinderHdr.java。显示层的
 * EDR/SDR 比例由系统 EDR 亮度策略决定，策略按图层的 EDR 类型位选取：
 *
 * - 相机把取景器标记成 HDR_EDR（8 << 16），命中 CameraPreviewEdrStrategy 的
 *   cameraPreviewMaxNit 上限；
 * - 相册把照片标记成 HDR_IMAGE（1 << 16），走默认策略。
 *
 * 这里把取景器的类型位改成 HDR_IMAGE，于是同样的亮度得到与相册一致的比例；
 * 同时把相机侧 HDR 变换的容差（原厂 5.0 附近差值内直接跳过）改成负无穷，
 * 让预览每帧都真正做一次变换，而不是“比例接近原厂就跳过”。
 *
 * 目标（本机实测）：
 * - com.oplus.view.OplusEdrUtils.setEdrFlags(SurfaceControl, SurfaceControl.Transaction, int)
 *   位于 oplus-framework.jar，未混淆；
 * - HDR 变换类被混淆（本机为 hg.h），按字符串 "shouldSkipTransform, skip process" 定位，
 *   其中唯一的 static float 字段即容差。
 */
class ViewfinderHdrPatch(private val dexKitBridge: DexKitBridge) : YukiBaseHooker() {

    private companion object {
        const val TYPE_MASK = 0xFFFF0000.toInt()
        const val TYPE_HDR_EDR = 8 shl 16
        const val TYPE_HDR_IMAGE = 1 shl 16
        const val PREVIEW_MARK = "shouldSkipTransform, skip process"
    }

    override fun onHook() {
        hookEdrFlags()
        patchPreviewTolerance()
    }

    /** 取景器图层按 HDR_IMAGE 报给系统。 */
    private fun hookEdrFlags() {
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

    /** 预览容差设成负无穷，等于取消“接近原厂比例就跳过变换”。 */
    private fun patchPreviewTolerance() {
        val classes = dexKitBridge.findClass {
            matcher { usingStrings(PREVIEW_MARK) }
        }.checkDataList("ViewfinderHdr", false)
        val className = classes.singleOrNull()?.className ?: run {
            YLog.warn("ViewfinderHdr: preview class not found (${classes.size} candidate(s))")
            return
        }
        val clazz = className.toClass()
        val field = clazz.declaredFields.firstOrNull {
            Modifier.isStatic(it.modifiers) && it.type == Float::class.javaPrimitiveType
        } ?: run {
            YLog.warn("ViewfinderHdr: tolerance field not found in $className")
            return
        }
        // 容差在静态初始化里 parseFloat 赋值一次，必须先让类完成初始化再改，否则会被覆盖
        runCatching { Class.forName(className, true, clazz.classLoader) }
        runCatching {
            field.isAccessible = true
            field.setFloat(null, Float.NEGATIVE_INFINITY)
        }.onSuccess {
            YLog.debug("ViewfinderHdr: $className#${field.name} -> -Inf")
        }.onFailure { YLog.warn("ViewfinderHdr: set tolerance failed: $it") }
    }
}
