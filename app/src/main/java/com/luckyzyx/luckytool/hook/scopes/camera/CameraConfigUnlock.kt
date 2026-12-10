package com.luckyzyx.luckytool.hook.scopes.camera

import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.toClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker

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
 * 注意：CameraConfig 内部对结果做了 ConcurrentHashMap 缓存，命中缓存时不会走到
 * 底层读取。因此本 hook 必须在进程早期装载，改开关后需重启相机进程才生效。
 */
class CameraConfigUnlock(private val props: Map<String, Boolean>) : YukiBaseHooker() {

    override fun onHook() {
        if (props.isEmpty()) return
        //Source Camera CameraConfig
        "com.oplus.camera.configure.CameraConfig".toClassOrNull()?.resolve()?.apply {
            firstMethod {
                name = "getConfigBooleanValue"
                parameters(String::class)
            }.hook {
                before {
                    val key = firstArg().get<String>() ?: return@before
                    props[key]?.let { result = it }
                }
            }
            firstMethod {
                name = "c"
                parameters(String::class, Boolean::class)
            }.hook {
                before {
                    val key = firstArg().get<String>() ?: return@before
                    props[key]?.let { result = it }
                }
            }
            firstMethod {
                name = "d"
                parameters(String::class, Boolean::class, Boolean::class)
            }.hook {
                before {
                    val key = firstArg().get<String>() ?: return@before
                    props[key]?.let { result = it }
                }
            }
        }
    }
}
