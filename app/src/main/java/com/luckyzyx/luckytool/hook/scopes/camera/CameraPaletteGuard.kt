package com.luckyzyx.luckytool.hook.scopes.camera

import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.toClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog

/**
 * 调色盘兜底。
 *
 * 本机（RMX3888，相机 7.013.72）固件缺少调色盘实现类
 * `com.oplus.ocs.camera.ipusdk.processunit.filter.palette.PaletteSeekbarColorTable`
 * 与同包的 PaletteColorTable / PaletteColorRow / PaletteSeekbarColorRow，
 * 但 UI 层的 `com.oplus.camera.feature.filter.view.CameraPaletteFilterCOUISeekbar`
 * 仍然会在滤镜／美颜菜单里 inflate，并在构造里直接
 *
 *     PaletteSeekbarColors.get("default").getGradientColors()
 *
 * （没有判空），于是 NoClassDefFoundError → InflateException → 相机闪退。
 *
 * 这里只在「缺类」时介入，把两个 ipuapi 查询层兜成安全值：
 * - `PaletteSeekbarColors.get(String)` → 非空 Recipe（4 色灰阶渐变）
 *   —— 构造本身要求 gradientColors 长度在 2..4 之间，传 5 个会抛 IllegalArgumentException
 * - `PaletteSeekbarColors.hasSeekbarColors(String)` → false
 * - `PaletteColors.get(String)` → PaletteColorRecipe.empty()
 * - `PaletteColors.hasPalette(String)` → false
 *
 * 宿主自带这些类时完全不 hook，避免影响官方支持调色盘的机型。
 */
class CameraPaletteGuard : YukiBaseHooker() {

    private companion object {
        const val SEAKBAR_TABLE =
            "com.oplus.ocs.camera.ipusdk.processunit.filter.palette.PaletteSeekbarColorTable"
        const val SEAKBAR_COLORS =
            "com.oplus.ocs.camera.ipuapi.process.filter.palette.PaletteSeekbarColors"
        const val SEAKBAR_RECIPE =
            "com.oplus.ocs.camera.ipuapi.process.filter.palette.PaletteSeekbarColorRecipe"
        const val COLORS =
            "com.oplus.ocs.camera.ipuapi.process.filter.palette.PaletteColors"
        const val COLOR_RECIPE =
            "com.oplus.ocs.camera.ipuapi.process.filter.palette.PaletteColorRecipe"

        /** 调色条用的中性渐变，长度必须落在 2..4。 */
        val DEFAULT_GRADIENT = intArrayOf(
            0xFF303030.toInt(),
            0xFF8A8A8A.toInt(),
            0xFFD0D0D0.toInt(),
            0xFFFFFFFF.toInt(),
        )
    }

    override fun onHook() {
        val loader = CameraPaletteGuard::class.java.classLoader ?: return
        val missing = runCatching { Class.forName(SEAKBAR_TABLE, false, loader) }.isFailure
        if (!missing) {
            YLog.debug("CameraPaletteGuard: host palette table present, skip")
            return
        }

        var hooked = 0
        val seekbarRecipe = runCatching {
            Class.forName(SEAKBAR_RECIPE, false, loader)
                .getDeclaredConstructor(IntArray::class.java)
                .apply { isAccessible = true }
        }.getOrNull()
        if (seekbarRecipe == null) {
            YLog.warn("CameraPaletteGuard: PaletteSeekbarColorRecipe unavailable")
        } else {
            SEAKBAR_COLORS.toClassOrNull()?.resolve()?.apply {
                firstMethod {
                    name = "get"
                    parameters(String::class)
                }.hook {
                    before { result = seekbarRecipe.newInstance(DEFAULT_GRADIENT.copyOf()) }
                }
                firstMethod {
                    name = "hasSeekbarColors"
                    parameters(String::class)
                }.hook {
                    before { result = false }
                }
                hooked++
            } ?: YLog.warn("CameraPaletteGuard: PaletteSeekbarColors not found")
        }

        // PaletteColorRecipe 自带 empty()，比返回 null 更稳（调用方虽然判空，但空实例能继续走绘制）
        val emptyRecipe = runCatching {
            Class.forName(COLOR_RECIPE, false, loader)
                .getDeclaredMethod("empty")
                .apply { isAccessible = true }
                .invoke(null)
        }.getOrNull()
        COLORS.toClassOrNull()?.resolve()?.apply {
            firstMethod {
                name = "get"
                parameters(String::class)
            }.hook {
                before { result = emptyRecipe }
            }
            firstMethod {
                name = "hasPalette"
                parameters(String::class)
            }.hook {
                before { result = false }
            }
            hooked++
        } ?: YLog.warn("CameraPaletteGuard: PaletteColors not found")

        if (hooked > 0) YLog.debug("CameraPaletteGuard: installed ($hooked class(es))")
    }
}
