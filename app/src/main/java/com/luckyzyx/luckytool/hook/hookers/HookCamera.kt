package com.luckyzyx.luckytool.hook.hookers

import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.toClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog
import com.luckyzyx.luckytool.data.CameraUnlockCatalog
import com.luckyzyx.luckytool.hook.scopes.camera.CameraConfigUnlock
import com.luckyzyx.luckytool.hook.scopes.camera.CameraPaletteGuard
import com.luckyzyx.luckytool.hook.scopes.camera.CustomCameraOpenGalleryByDefault
import com.luckyzyx.luckytool.hook.scopes.camera.CustomModelWaterMark
import com.luckyzyx.luckytool.hook.scopes.camera.EnableCameraDebugUIOption
import com.luckyzyx.luckytool.hook.scopes.camera.HookCameraConfig
import com.luckyzyx.luckytool.hook.scopes.camera.RemoveCameraFlashLimit
import com.luckyzyx.luckytool.hook.scopes.camera.RemoveFilterModelLimit
import com.luckyzyx.luckytool.hook.scopes.camera.RemoveWatermarkWordLimit
import com.luckyzyx.luckytool.hook.scopes.camera.ShutterSoundStyle
import com.luckyzyx.luckytool.hook.scopes.camera.TiltShiftCapture
import com.luckyzyx.luckytool.hook.scopes.camera.ViewfinderHdrPatch
import com.luckyzyx.luckytool.hook.utils.getAppVerInfo
import com.luckyzyx.luckytool.hook.utils.loadHookerSafely
import com.luckyzyx.luckytool.utils.A13
import com.luckyzyx.luckytool.utils.DexkitUtils
import com.luckyzyx.luckytool.utils.ModulePrefs
import com.luckyzyx.luckytool.utils.SDK
import com.luckyzyx.luckytool.utils.getOSVersionCode

object HookCamera : YukiBaseHooker() {
    override fun onHook() {
        val osCode = getOSVersionCode

        //相机能力解锁：不依赖宿主版本信息，必须放在版本校验之前，
        //否则从未在设置页登记过版本号的宿主会让整段 hooker 提前返回
        val cameraUnlockProps = CameraUnlockCatalog.resolve { key ->
            preferences(ModulePrefs).getBoolean(key, false)
        }
        // 本机固件（7.013.72）缺 ipusdk 调色盘实现类。此时放出「色卡调色盘」只会得到半残 UI：
        // 滤镜菜单的 CameraPaletteFilterCOUISeekbar 会 inflate 后直接解引用缺类，
        // 参数面板（capture_params）也在这条链上，构建失败后模式切换会 NPE。缺类就别放这一项。
        if ("com.oplus.ocs.camera.ipusdk.processunit.filter.palette.PaletteSeekbarColorTable".toClassOrNull() == null &&
            cameraUnlockProps.remove("com.oplus.feature.color.palette.support") != null
        ) {
            YLog.warn("HookCamera: palette classes missing, ignore com.oplus.feature.color.palette.support")
        }
        if (cameraUnlockProps.isNotEmpty()) {
            loadHooker(CameraConfigUnlock(cameraUnlockProps))
        }

        //相机配置特性标志与移轴修复同样不依赖宿主版本登记，放在版本校验之前
        //Source CameraAdapterUtils / ApsUtils.getVendorTagConfig
        if (SDK >= A13) loadHooker(HookCameraConfig)

        //移轴模式成片修复（移植自 OmniCam Opus 3.4.0）
        if (preferences(ModulePrefs).getBoolean("enable_tilt_shift_mode", false)) {
            loadHookerSafely { loadHooker(TiltShiftCapture()) }
        }

        //快门声风格（移植自 OmniCam Opus 3.4.0）：只 hook SoundPool.load，不依赖宿主版本信息
        val shutterStyle = preferences(ModulePrefs).getString("camera_shutter_sound_style", "modern")
        if (!shutterStyle.isNullOrBlank() && shutterStyle != "modern") {
            loadHookerSafely { loadHooker(ShutterSoundStyle(shutterStyle)) }
        }

        //调色盘兜底：本机固件缺 ipusdk 调色盘类，UI 仍会 inflate 并直接解引用，
        //不兜住会在滤镜/美颜菜单里直接闪退
        loadHookerSafely { loadHooker(CameraPaletteGuard()) }

        //取景器 HDR 与相册一致（移植自 OmniCam Opus 3.4.0），只改 EDR 类型位，不需要 DexKit
        if (preferences(ModulePrefs).getBoolean("camera_viewfinder_hdr", false)) {
            loadHookerSafely { loadHooker(ViewfinderHdrPatch()) }
        }

        val appVer = preferences(ModulePrefs).getAppVerInfo(packageName)
        if (appVer?.versionCommit.isNullOrBlank()) return

        //Source BuildConfig
        val brand = "com.oplus.camera.filter.BuildConfig".toClassOrNull()?.resolve()
            ?.firstField { name = "FLAVOR_b" }?.get<String>() ?: ""

        DexkitUtils.create(appInfo.sourceDir) { dexKitBridge ->
            //自定义机型水印
            val isRealme = brand.contains("realme", true)
            if (SDK >= A13 && isRealme.not()) loadHooker(CustomModelWaterMark(dexKitBridge))

            //移除自定义水印字数限制
            if (preferences(ModulePrefs).getBoolean("remove_watermark_word_limit", false)) {
                loadHooker(RemoveWatermarkWordLimit(dexKitBridge))
            }

            //自定义默认打开相册
            if (osCode >= 26) loadHooker(CustomCameraOpenGalleryByDefault(dexKitBridge))

            //启用DebugUI选项
            if (preferences(ModulePrefs).getBoolean("enable_camera_debug_ui_option", false)) {
                if (osCode >= 30) loadHooker(EnableCameraDebugUIOption(dexKitBridge))
            }

            //移除闪光灯使用限制
            if (preferences(ModulePrefs).getBoolean("remove_camera_flash_limit", false)) {
                if (osCode >= 26) loadHooker(RemoveCameraFlashLimit(dexKitBridge))
            }
        }

        //移除滤镜机型限制
        if (preferences(ModulePrefs).getBoolean("remove_filter_model_limit", false)) {
            if (osCode >= 34) loadHooker(RemoveFilterModelLimit)
        }

    }
}