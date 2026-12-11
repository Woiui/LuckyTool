package com.luckyzyx.luckytool.data

import androidx.annotation.StringRes
import com.luckyzyx.luckytool.R

/**
 * 相机功能解锁表。
 *
 * 移植来源：ONextBox（GPL-3.0）的 MediaUnlockCatalog。属性名与目标值原样保留，
 * 未改动语义。相机侧的判定入口是 com.oplus.camera.configure.CameraConfig 的
 * 静态布尔读取方法，不经过 SystemProperties，因此由 CameraConfigUnlock 直接拦截。
 *
 * ColorOS 17（相机 7.013.51）复核：ONextBox 原始 61 个相机属性中 52 个仍存在于
 * 本机 dex，9 项旧滤镜与 IPU 灯光属性已被 ColorOS 17 移除，故未收录，避免放出
 * 无效开关。新增项前请先在本机 dex 里确认属性名存在。
 */
object CameraUnlockCatalog {

    enum class Group(@StringRes val titleRes: Int) {
        MODES(R.string.camera_unlock_group_modes),
        CONTROLS(R.string.camera_unlock_group_controls),
        FILTERS(R.string.camera_unlock_group_filters),
        WATERMARKS(R.string.camera_unlock_group_watermarks),
        LIVE(R.string.camera_unlock_group_live),
    }

    /**
     * @param key 偏好键，同时用作文案资源名
     * @param props 命中后要覆盖的相机配置项及其目标值
     */
    data class Gate(
        val key: String,
        @StringRes val titleRes: Int,
        val group: Group,
        val props: Map<String, Any>,
    )

    val gates: List<Gate> = listOf(
        // Modes (9 项；XPAN、大师多摄融合在本机固件不可用，见下方注释)
        Gate("camera_unlock_gr", R.string.camera_unlock_gr, Group.MODES, mapOf("com.oplus.gr.mode.support" to true)),
        Gate("camera_unlock_vibe", R.string.camera_unlock_vibe, Group.MODES, mapOf("com.oplus.vibe.mode.support" to true)),
        Gate("camera_unlock_street", R.string.camera_unlock_street, Group.MODES, mapOf("com.oplus.feature.street.mode.support" to true)),
        Gate("camera_unlock_professional", R.string.camera_unlock_professional, Group.MODES, mapOf("com.oplus.feature.professional.mode.support" to true)),
        Gate("camera_unlock_movie", R.string.camera_unlock_movie, Group.MODES, mapOf("com.oplus.feature.movie.mode.support" to true)),
        Gate("camera_unlock_tilt_shift", R.string.camera_unlock_tilt_shift, Group.MODES, mapOf("com.oplus.feature.tilt.shift.photo.support" to true)),
        // 大师模式：能力判定是浮点版本号（CommonUtil.isSupportMasterMode* 读 j() 取 float），
        // 不是布尔标志，所以这里给 2.1f —— 对应 V21 及以上，全部大师能力开放。
        Gate("camera_unlock_master_mode", R.string.camera_unlock_master_mode, Group.MODES, mapOf("com.oplus.feature.master.mode.version" to 2.1f)),
        Gate("camera_unlock_master_raw", R.string.camera_unlock_master_raw, Group.MODES, mapOf("com.oplus.feature.master.hq.raw.support" to true)),
        Gate("camera_unlock_master_video", R.string.camera_unlock_master_video, Group.MODES, mapOf("com.oplus.feature.master.video.camera.mode.support" to true)),
        // 本机固件（RMX3888 / 相机 7.013.72）实测不可用、已从表中移除的三项：
        //  1. com.oplus.feature.xpan.mode.support —— 解锁后切 XPAN 必崩：
        //     camera.oemlayer.so 的 OemLayer::MultiCamUsecase::UpdateRTConfigStream
        //     在 ConfigStreams 处空指针，整个 vendor.qti.camera.provider-service_64 一起挂。
        //  2. com.oplus.feature.master.mode.sat.support（大师模式 · 多摄融合）—— 开启后
        //     大师模式切换动画结束即 NPE：capture_params presenter 未注册，xe.p 取到 null。
        //  3. com.oplus.feature.color.palette.support（色卡调色盘）—— 本机缺
        //     PaletteSeekbarColorTable / PaletteColorRow 等实现类，UI 能开但功能无效果。
        // Controls (24 项)
        Gate("camera_unlock_street_lock", R.string.camera_unlock_street_lock, Group.CONTROLS, mapOf("com.oplus.feature.street.lock.focus.support" to true)),
        Gate("camera_unlock_parameter_memory", R.string.camera_unlock_parameter_memory, Group.CONTROLS, mapOf("com.oplus.feature.professional.parameter.saving.support" to true)),
        Gate("camera_unlock_hasselblad_pro", R.string.camera_unlock_hasselblad_pro, Group.CONTROLS, mapOf("com.oplus.professional.use.hasselblad.style.support" to true)),
        Gate("camera_unlock_hasselblad_style", R.string.camera_unlock_hasselblad_style, Group.CONTROLS, mapOf("com.oplus.use.hasselblad.style.support" to true)),
        Gate("camera_unlock_xpan_legacy", R.string.camera_unlock_xpan_legacy, Group.CONTROLS, mapOf("com.oplus.xpan.legacy.ui.style" to true)),
        Gate("camera_unlock_ev", R.string.camera_unlock_ev, Group.CONTROLS, mapOf("com.oplus.global.ev.support" to true)),
        Gate("camera_unlock_portrait_ev", R.string.camera_unlock_portrait_ev, Group.CONTROLS, mapOf("com.oplus.portrait.global.ev.support" to true)),
        Gate("camera_unlock_video_ev", R.string.camera_unlock_video_ev, Group.CONTROLS, mapOf("com.oplus.video.global.ev.support" to true)),
        Gate("camera_unlock_street_ev", R.string.camera_unlock_street_ev, Group.CONTROLS, mapOf("com.oplus.street.global.ev.support" to true)),
        Gate("camera_unlock_vibe_ev", R.string.camera_unlock_vibe_ev, Group.CONTROLS, mapOf("com.oplus.vibe.global.ev.support" to true)),
        Gate("camera_unlock_video_sound", R.string.camera_unlock_video_sound, Group.CONTROLS, mapOf("com.oplus.video.hide.sound.effect" to false)),
        Gate("camera_unlock_pro_histogram", R.string.camera_unlock_pro_histogram, Group.CONTROLS, mapOf("com.oplus.disable.professional.histogram" to false)),
        Gate("camera_unlock_video_histogram", R.string.camera_unlock_video_histogram, Group.CONTROLS, mapOf("com.oplus.disable.master.video.histogram" to false)),
        Gate("camera_unlock_focus_peaking", R.string.camera_unlock_focus_peaking, Group.CONTROLS, mapOf("com.oplus.feature.master.video.focus.peaking.histogram.oplus.r.support" to true)),
        Gate("camera_unlock_aspect_ratio", R.string.camera_unlock_aspect_ratio, Group.CONTROLS, mapOf("com.oplus.change.picture.ratio.support" to true)),
        Gate("camera_unlock_ai_scene", R.string.camera_unlock_ai_scene, Group.CONTROLS, mapOf("com.oplus.ai.scene.preset.support" to true)),
        Gate("camera_unlock_scale_focus", R.string.camera_unlock_scale_focus, Group.CONTROLS, mapOf("com.oplus.camera.feature.scale.focus" to true)),
        Gate("camera_unlock_focal_length", R.string.camera_unlock_focal_length, Group.CONTROLS, mapOf("com.oplus.switch.lens.focal.length.support" to true)),
        Gate("camera_unlock_video_lock_lens", R.string.camera_unlock_video_lock_lens, Group.CONTROLS, mapOf("com.oplus.video.lock.lens.support" to true)),
        Gate("camera_unlock_video_lock_wb", R.string.camera_unlock_video_lock_wb, Group.CONTROLS, mapOf("com.oplus.video.lock.wb.support" to true)),
        Gate("camera_unlock_video_auto_fps", R.string.camera_unlock_video_auto_fps, Group.CONTROLS, mapOf("com.oplus.video.auto.fps.setting.support" to true)),
        Gate("camera_unlock_makeup_front", R.string.camera_unlock_makeup_front, Group.CONTROLS, mapOf("com.oplus.feature.custom.makeup.front.support" to true)),
        Gate("camera_unlock_makeup_dream", R.string.camera_unlock_makeup_dream, Group.CONTROLS, mapOf("com.oplus.feature.custom.makeup.type.dream.support" to true)),
        Gate("camera_unlock_makeup_snow", R.string.camera_unlock_makeup_snow, Group.CONTROLS, mapOf("com.oplus.feature.custom.makeup.type.snow.support" to true)),
        // Filters (9 项；色卡调色盘缺实现类，见下方注释)
        Gate("camera_unlock_filter_portra", R.string.camera_unlock_filter_portra, Group.FILTERS, mapOf("com.oplus.feature.portra.filter.support" to true)),
        Gate("camera_unlock_filter_tx400", R.string.camera_unlock_filter_tx400, Group.FILTERS, mapOf("com.oplus.feature.tx400.filter.support" to true)),
        Gate("camera_unlock_filter_new", R.string.camera_unlock_filter_new, Group.FILTERS, mapOf("com.oplus.feature.os15.new.filter.support" to true)),
        Gate("camera_unlock_filter_clear_amber", R.string.camera_unlock_filter_clear_amber, Group.FILTERS, mapOf("com.oplus.feature.qingtou.hupo.filter.support" to true)),
        Gate("camera_unlock_filter_soft_light", R.string.camera_unlock_filter_soft_light, Group.FILTERS, mapOf("com.oplus.feature.soft.light.filter.support" to true)),
        Gate("camera_unlock_filter_mono", R.string.camera_unlock_filter_mono, Group.FILTERS, mapOf("com.oplus.mono.filter.support" to true)),
        Gate("camera_unlock_filter_portrait_bw", R.string.camera_unlock_filter_portrait_bw, Group.FILTERS, mapOf("com.oplus.mono.portrait.filter.heibai" to true)),
        Gate("camera_unlock_filter_grand_tour", R.string.camera_unlock_filter_grand_tour, Group.FILTERS, mapOf("com.oplus.support.grand.tour.filter" to true)),
        Gate("camera_unlock_filter_street_tour", R.string.camera_unlock_filter_street_tour, Group.FILTERS, mapOf("com.oplus.street.grand.tour.filter.type.support" to true)),
        // Watermarks (9 项)
        Gate("camera_unlock_watermark_master", R.string.camera_unlock_watermark_master, Group.WATERMARKS, mapOf("com.oplus.camera.support.ai.master.watermark" to true)),
        Gate("camera_unlock_watermark_hasselblad", R.string.camera_unlock_watermark_hasselblad, Group.WATERMARKS, mapOf("com.oplus.camera.support.custom.hasselblad.watermark" to true)),
        Gate("camera_unlock_watermark_color", R.string.camera_unlock_watermark_color, Group.WATERMARKS, mapOf("com.oplus.camera.support.custom.color.watermark" to true)),
        Gate("camera_unlock_watermark_lonely_planet", R.string.camera_unlock_watermark_lonely_planet, Group.WATERMARKS, mapOf("com.oplus.camera.support.custom.lonely.planet.watermark" to true)),
        Gate("camera_unlock_watermark_frame", R.string.camera_unlock_watermark_frame, Group.WATERMARKS, mapOf("com.oplus.camera.support.frame.watermark" to true)),
        Gate("camera_unlock_watermark_new_master", R.string.camera_unlock_watermark_new_master, Group.WATERMARKS, mapOf("com.oplus.support.new.master.watermark" to true)),
        Gate("camera_unlock_watermark_makeup", R.string.camera_unlock_watermark_makeup, Group.WATERMARKS, mapOf("com.oplus.feature.custom.makeup.watermark.support" to true)),
        Gate("camera_unlock_watermark_video", R.string.camera_unlock_watermark_video, Group.WATERMARKS, mapOf("com.oplus.video.watermark.support" to true)),
        Gate("camera_unlock_watermark_gallery_edit", R.string.camera_unlock_watermark_gallery_edit, Group.WATERMARKS, mapOf("com.oplus.watermark.edit.in.gallery.support" to true)),
        // Live (2 项)
        Gate("camera_unlock_live_square", R.string.camera_unlock_live_square, Group.LIVE, mapOf("com.oplus.1.1.size.livephoto.complete.support" to true)),
        Gate("camera_unlock_live_four_three", R.string.camera_unlock_live_four_three, Group.LIVE, mapOf("com.oplus.4.3.size.livephoto.complete.support" to true)),
    )

    val keys: List<String> get() = gates.map { it.key }

    /** 把已开启的开关折算成一张属性覆盖表；全关时返回空表，调用方据此跳过装载。 */
    fun resolve(enabled: (String) -> Boolean): LinkedHashMap<String, Any> {
        val out = LinkedHashMap<String, Any>()
        gates.forEach { gate ->
            if (enabled(gate.key)) gate.props.forEach { (prop, value) -> out[prop] = value }
        }
        return out
    }
}
