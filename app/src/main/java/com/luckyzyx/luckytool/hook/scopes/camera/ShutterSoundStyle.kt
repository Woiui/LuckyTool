package com.luckyzyx.luckytool.hook.scopes.camera

import android.content.Context
import android.media.SoundPool
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.toClass
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.factory.injectModuleResources
import com.highcapable.yukihookapi.hook.log.YLog
import java.io.File

/**
 * 相机快门声风格。
 *
 * 移植来源：OmniCam Opus 3.4.0（GPL-3.0）的 hook/shutter/ShutterSoundChoice.java，
 * 只保留与机型无关的部分：相机把所有快门声交给 SoundPool 加载，这里按资源名拦截
 * load(Context, int, int)，换成另一个音效。
 *
 * - modern：不拦截，走原厂
 * - retro：优先用模块自带的哈苏快门音（assets/hasselblad_click.ogg），
 *   取不到时退回相机自带的 cola_shutter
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
        const val MODULE_PKG = "com.luckyzyx.luckytool"
        const val RETRO_ASSET = "hasselblad_click.ogg"
        const val RETRO_CACHE = "luckytool_shutter_retro.ogg"
        const val RETRO_FALLBACK_RES = "cola_shutter"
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
                    if (loaded > 0) {
                        YLog.debug("ShutterSoundStyle: $entry -> $style (sampleId=$loaded)")
                        result = loaded
                    } else {
                        YLog.warn("ShutterSoundStyle: $entry replace($style) returned 0")
                    }
                }
            }
        }
        YLog.debug("ShutterSoundStyle: installed ($style)")
    }

    /** 按风格加载替代音效，返回 SoundPool 的 sampleId（0 表示没加载成功）。 */
    private fun loadReplacement(pool: SoundPool, context: Context, priority: Int): Int =
        when (style) {
            "retro" -> loadRetro(pool, context, priority)
            "xpan" -> loadRaw(pool, context, XPAN_RES, priority)
            "gr" -> loadRaw(pool, context, GR_RES, priority)
            else -> 0
        }

    private fun loadRaw(pool: SoundPool, context: Context, resName: String, priority: Int): Int {
        val id = rawId(context, resName)
        if (id == 0) {
            YLog.warn("ShutterSoundStyle: raw/$resName not found in ${context.packageName}")
            return 0
        }
        return runCatching { pool.load(context, id, priority) }.getOrDefault(0)
    }

    /**
     * 复古快门音：先用模块自带的哈苏音，取不到就退到相机自带的 cola_shutter，
     * 保证换个音色而不是静默失败。
     */
    private fun loadRetro(pool: SoundPool, context: Context, priority: Int): Int {
        val file = runCatching { retroFile(context) }
            .onFailure { YLog.warn("ShutterSoundStyle: retro asset unavailable, fallback $RETRO_FALLBACK_RES: $it") }
            .getOrNull()
        if (file != null) {
            val fromAsset = runCatching { pool.load(file.absolutePath, priority) }.getOrDefault(0)
            if (fromAsset > 0) {
                YLog.debug("ShutterSoundStyle: retro asset ${file.length()}B loaded")
                return fromAsset
            }
        }
        return loadRaw(pool, context, RETRO_FALLBACK_RES, priority)
    }

    private fun rawId(context: Context, name: String): Int =
        context.resources.getIdentifier(name, "raw", context.packageName)

    /** 把模块自带的哈苏快门音解到相机缓存，SoundPool 只能按文件路径加载它。 */
    private fun retroFile(context: Context): File {
        val file = File(context.cacheDir, RETRO_CACHE)
        if (file.length() > 0L) return file
        val bytes = moduleAsset(context, RETRO_ASSET) ?: error("module asset $RETRO_ASSET unavailable")
        file.writeBytes(bytes)
        return file
    }

    /**
     * 读模块 APK 里的 assets。
     *
     * 相机进程看不到模块包（Android 11+ 包可见性，getApplicationInfo 直接抛 NameNotFoundException），
     * 所以先让 YukiHookAPI 把模块资源注入到宿主 Context（injectModuleResources），
     * 注入后宿主 assets 就能 open 到模块里的文件；再不行才去 /data/app 里按目录名找模块 APK。
     */
    private fun moduleAsset(context: Context, name: String): ByteArray? {
        runCatching { context.injectModuleResources() }
            .onFailure { YLog.warn("ShutterSoundStyle: injectModuleResources failed: $it") }

        for (path in listOf(name, "assets/$name")) {
            val bytes = runCatching { context.assets.open(path).use { it.readBytes() } }
                .getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                YLog.debug("ShutterSoundStyle: asset read via $path (${bytes.size}B)")
                return bytes
            }
        }

        for (apk in moduleApkPaths(context)) {
            val bytes = runCatching {
                java.util.zip.ZipFile(apk).use { zip ->
                    val entry = zip.getEntry("assets/$name") ?: return@use null
                    zip.getInputStream(entry).use { it.readBytes() }
                }
            }.onFailure { YLog.warn("ShutterSoundStyle: read asset from $apk failed: $it") }
                .getOrNull()
            if (bytes != null && bytes.isNotEmpty()) return bytes
        }
        return null
    }

    /** 模块 APK 的可能路径：先问 PackageManager，再在 /data/app 里按目录名找。 */
    private fun moduleApkPaths(context: Context): List<String> {
        val paths = mutableListOf<String>()
        runCatching {
            context.packageManager.getApplicationInfo(MODULE_PKG, 0).sourceDir
        }.getOrNull()?.let { paths.add(it) }

        runCatching {
            File("/data/app").listFiles()?.forEach { hashDir ->
                hashDir.listFiles()?.forEach { sub ->
                    if (sub.name.startsWith(MODULE_PKG)) {
                        paths.add(File(sub, "base.apk").absolutePath)
                    }
                }
            }
        }
        return paths
    }
}
