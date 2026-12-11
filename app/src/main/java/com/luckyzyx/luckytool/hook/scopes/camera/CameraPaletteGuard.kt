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
        // 注意：不能用 Class.forName(name, false, CameraPaletteGuard::class.java.classLoader)。
        // 模块类由 YukiHookAPI 的模块 loader 持有，Class.forName 用它拿不到宿主类（实测 Recipe 明明
        // 定义在 classes7.dex 里却报 unavailable），必须和 PaletteColors 一样走 toClassOrNull()。
        if (SEAKBAR_TABLE.toClassOrNull() != null) {
            YLog.debug("CameraPaletteGuard: host palette table present, skip")
            return
        }

        var hooked = 0
        val seekbarRecipeClass = SEAKBAR_RECIPE.toClassOrNull()
        val seekbarRecipeCtor = seekbarRecipeClass?.let { clazz ->
            runCatching {
                clazz.getDeclaredConstructor(IntArray::class.java).apply { isAccessible = true }
            }.onFailure {
                YLog.warn("CameraPaletteGuard: recipe ctor failed: ${it.javaClass.simpleName}: ${it.message}")
            }.getOrNull()
        }
        if (seekbarRecipeCtor == null) {
            YLog.warn("CameraPaletteGuard: PaletteSeekbarColorRecipe unavailable (class=${seekbarRecipeClass != null})")
        } else {
            // 构造要求 gradientColors 长度 2..4；先预构造一次验证可用性，失败就不 hook
            val seed = runCatching { seekbarRecipeCtor.newInstance(DEFAULT_GRADIENT.copyOf()) }.getOrNull()
            if (seed == null) {
                YLog.warn("CameraPaletteGuard: recipe instantiate failed, skip seekbar hook")
            } else {
                SEAKBAR_COLORS.toClassOrNull()?.resolve()?.apply {
                    firstMethod {
                        name = "get"
                        parameters(String::class)
                    }.hook {
                        before {
                            result = runCatching {
                                seekbarRecipeCtor.newInstance(DEFAULT_GRADIENT.copyOf())
                            }.getOrNull() ?: seed
                        }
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
        }

        // PaletteColorRecipe 自带 empty()，比返回 null 更稳（调用方虽然判空，但空实例能继续走绘制）
        val emptyRecipe = COLOR_RECIPE.toClassOrNull()?.let { clazz ->
            runCatching {
                clazz.getDeclaredMethod("empty").apply { isAccessible = true }.invoke(null)
            }.onFailure {
                YLog.warn("CameraPaletteGuard: PaletteColorRecipe.empty() failed: ${it.javaClass.simpleName}")
            }.getOrNull()
        }
        COLORS.toClassOrNull()?.resolve()?.apply {
            if (emptyRecipe != null) {
                firstMethod {
                    name = "get"
                    parameters(String::class)
                }.hook {
                    before { result = emptyRecipe }
                }
            } else {
                // 拿不到 empty() 时绝不能把 get() 改成返回 null：调用方不判空，
                // 只会把「缺类」的崩溃挪成「空指针」，大师模式构建 capture_params 时就是这样。
                YLog.warn("CameraPaletteGuard: PaletteColorRecipe.empty() unavailable, leave get() untouched")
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
