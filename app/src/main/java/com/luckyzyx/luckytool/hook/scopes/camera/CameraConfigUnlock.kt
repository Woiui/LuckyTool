package com.luckyzyx.luckytool.hook.scopes.camera

import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.toClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog

/**
 * 相机能力解锁。
 *
 * 相机的能力判定入口是 com.oplus.camera.configure.CameraConfig 的静态读取方法，
 * 底层走 OPlus FeatureApi（FeatureApi.getProjectSupportFeatureValue）与 vendor tag
 * 配置，不经过 SystemProperties，因此全局属性覆盖对它们无效，只能直接拦截读取方法。
 *
 * 目标方法（ColorOS 17 / 相机 7.013.72 实测存在）：
 * - getConfigBooleanValue(String)
 * - c(String, boolean)
 * - d(String, boolean, boolean)
 * - w(String, boolean) -> String   ← 字符串通道，浮点版本号（如大师模式）也走它
 *
 * 大师模式没有布尔开关，CommonUtil.isSupportMasterMode* 全部由
 * CameraConfig.j(String, boolean) 把 w() 的字符串 parseFloat 后与 0/2.0/2.1 比较，
 * 所以只需在 w() 上把 "com.oplus.feature.master.mode.version" 改成 "2.1" 即可让
 * 整条版本判定成立（j() 自然跟随）。
 *
 * 注意：CameraConfig 对结果做了 ConcurrentHashMap 缓存，命中缓存时不会走到本
 * hook 内部的读取逻辑。改开关后需重启相机进程（或强制停止相机）才生效。
 */
class CameraConfigUnlock(private val props: Map<String, Any>) : YukiBaseHooker() {

    override fun onHook() {
        if (props.isEmpty()) return
        var reported = false

        fun logOnce(key: String?, desired: Any?) {
            if (reported) return
            reported = true
            YLog.debug("CameraConfigUnlock: $key -> $desired")
        }

        /** 布尔通道只处理 Boolean 值，避免把浮点版本号误当成开关。 */
        fun lookupBoolean(key: String?): Boolean? = key?.let(props::get) as? Boolean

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
                    lookupBoolean(firstArg().get<String>())?.let {
                        logOnce(firstArg().get<String>(), it)
                        result = it
                    }
                }
            }
            firstMethod {
                name = "c"
                parameters(String::class, Boolean::class)
            }.hook {
                before {
                    lookupBoolean(firstArg().get<String>())?.let {
                        logOnce(firstArg().get<String>(), it)
                        result = it
                    }
                }
            }
            firstMethod {
                name = "d"
                parameters(String::class, Boolean::class, Boolean::class)
            }.hook {
                before {
                    lookupBoolean(firstArg().get<String>())?.let {
                        logOnce(firstArg().get<String>(), it)
                        result = it
                    }
                }
            }
            // 字符串通道：布尔统一写 "1"/"0"，浮点走 toString（相机侧再 parseFloat）
            runCatching {
                firstMethod {
                    name = "w"
                    parameters(String::class, Boolean::class)
                }.hook {
                    before {
                        val key = firstArg().get<String>()
                        val desired = key?.let(props::get) ?: return@before
                        logOnce(key, desired)
                        result = when (desired) {
                            is Boolean -> if (desired) "1" else "0"
                            else -> desired.toString()
                        }
                    }
                }
            }.onFailure { YLog.warn("CameraConfigUnlock: w(String,boolean) hook failed: $it") }
        }
        YLog.debug("CameraConfigUnlock: installed ${props.size} prop(s)")
    }
}
