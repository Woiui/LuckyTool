package com.luckyzyx.luckytool.hook.scopes.camera

import android.content.Context
import android.media.SoundPool
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.toClass
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog
import java.io.File

/**
 * 相机快门声风格。
 *
 * 移植来源：OmniCam Opus 3.4.0（GPL-3.0）的 hook/shutter/ShutterSoundChoice.java，
 * 只保留与机型无关的部分：相机把所有快门声交给 SoundPool 加载，这里按资源名拦截
 * load(Context, int, int)，换成另一个音效。

 * - modern：不拦截，走原厂
 * - retro：模块自带的哈苏快门音（assets/hasselblad_click.ogg）
 * - xpan / gr：用相机自己的 raw 资源（camera_xpan_shutter_sound / camera_gr_shutter）
 *
 * 资源不可用（getIdentifier 返回 0，或 SoundPool.load 返回 0）时不替换，
 * 静默回落到原厂声音，避免把相机流程弄断。
 */
class ShutterSoundStyle(private val style: String) : YukiBaseHooker() {

    private companion object {
        /** 相机里走“通用快门声”的那几个资源名。 */
        val COMMON = setOf(
            "camera_shutter",
            "camera_shutter_v1",
            "camera_moon_shutter",
            "camera_moon_shutter_low_loudness",
        )
        const val RETRO_ASSET = "hasselblad_click.ogg"
        const val RETRO_CACHE = "luckytool_shutter_retro.ogg"
        const val XPAN_RES = "camera_xpan_shutter_sound"
        const val GR_RES = "camera_gr_shutter"
    }

    override fun onHook() {
        if (style == "modern" || style.isBlank()) return

        "android.media.SoundPool".toClass().resolve().apply {
            firstMethod {
                name = "load"
                parameters(Context::class, Int::class, Int::class)
            }.hook {
                before {
                    val pool = instance as? SoundPool ?: return@before
                    val context = args.getOrNull(0) as? Context ?: return@before
                    val resource = args.getOrNull(1) as? Int ?: return@before
                    val priority = args.getOrNull(2) as? Int ?: return@before

                    val entry = runCatching {
                        context.resources.getResourceEntryName(resource)
                    }.getOrNull() ?: return@before
                    if (entry !in COMMON) return@before

                    val loaded = runCatching { loadReplacement(pool, context, priority) }
                        .onFailure { YLog.warn("ShutterSoundStyle: load($style) failed: $it") }
                        .getOrDefault(0)
                    if (loaded > 0) result = loaded
                }
            }
        }
        YLog.debug("ShutterSoundStyle: installed ($style)")
    }

    /** 按风格加载替代音效，返回 SoundPool 的 sampleId（0 表示没加载成功）。 */
    private fun loadReplacement(pool: SoundPool, context: Context, priority: Int): Int =
        when (style) {
            "retro" -> pool.load(retroFile(context).absolutePath, priority)
            "xpan" -> pool.load(context, rawId(context, XPAN_RES), priority)
            "gr" -> pool.load(context, rawId(context, GR_RES), priority)
            else -> 0
        }

    private fun rawId(context: Context, name: String): Int =
        context.resources.getIdentifier(name, "raw", context.packageName)

    /** 把模块自带的哈苏快门音解到相机缓存，SoundPool 只能按文件路径加载它。 */
    private fun retroFile(context: Context): File {
        val file = File(context.cacheDir, RETRO_CACHE)
        if (file.length() > 0L) return file
        // 相机进程里的 context 是相机自己的，assets 属于模块 APK，只能按 zip 条目自己取
        val apk = moduleApkPath() ?: error("module apk path unknown")
        java.util.zip.ZipFile(apk).use { zip ->
            val entry = zip.getEntry("assets/$RETRO_ASSET") ?: error("asset $RETRO_ASSET missing")
            zip.getInputStream(entry).use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return file
    }

    /** 模块 APK 的真实路径：Xposed 用 DexClassLoader 加载模块，代码源就是模块 apk。 */
    private fun moduleApkPath(): String? = runCatching {
        ShutterSoundStyle::class.java.protectionDomain?.codeSource?.location
            ?.let { File(it.toURI()).absolutePath }
    }.getOrNull()
}
