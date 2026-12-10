package com.luckyzyx.luckytool.hook.scopes.camera

import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.toClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog

/**
 * 相机能力解锁。
 *
 * 相机的能力判定入口是 com.oplus.camera.configure.CameraConfig 的三个静态布尔
 * 方法，底层走 OPlus FeatureApi 与 vendor tag 配置，不经过 SystemProperties，
 * 因此全局属性覆盖对它们无效，只能直接拦截这几个读取方法。
 *
 * 目标方法（ColorOS 17 / 相机 7.013.51 实测存在）：
 * - getConfigBooleanValue(String)
 * - c(String, boolean)
 * - d(String, boolean, boolean)
 *
 * 注意：CameraConfig 对结果做了 ConcurrentHashMap 缓存，命中缓存时不会走到本
 * hook 内部的读取逻辑。改开关后需重启相机进程（或强制停止相机）才生效。
 */
class CameraConfigUnlock(private val props: Map<String, Boolean>) : YukiBaseHooker() {

    override fun onHook() {
        if (props.isEmpty()) return
        var reported = false

        fun lookup(key: String?): Boolean? {
            val desired = key?.let(props::get) ?: return null
            if (!reported) {
                reported = true
                YLog.debug("CameraConfigUnlock: $key -> $desired")
            }
            return desired
        }

        //Source Camera CameraConfig
        val config = "com.oplus.camera.configure.CameraConfig".toClassOrNull()?.resolve() ?: run {
            YLog.warn("CameraConfigUnlock: CameraConfig not found")
            return
        }
        config.apply {
            firstMethod {
                name = "getConfigBooleanValue"
                parameters(String::class)
            }.hook {
                before {
                    lookup(firstArg().get<String>())?.let { result = it }
                }
            }
            firstMethod {
                name = "c"
                parameters(String::class, Boolean::class)
            }.hook {
                before {
                    lookup(firstArg().get<String>())?.let { result = it }
                }
            }
            firstMethod {
                name = "d"
                parameters(String::class, Boolean::class, Boolean::class)
            }.hook {
                before {
                    lookup(firstArg().get<String>())?.let { result = it }
                }
            }
        }
        YLog.debug("CameraConfigUnlock: installed ${props.size} prop(s)")
    }
}
