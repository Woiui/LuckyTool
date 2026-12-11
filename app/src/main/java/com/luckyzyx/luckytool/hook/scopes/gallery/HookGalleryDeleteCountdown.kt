package com.luckyzyx.luckytool.hook.scopes.gallery

import android.content.res.Resources
import android.os.CountDownTimer
import android.widget.Button
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.toClass
import com.highcapable.yukihookapi.extension.kavaref.toClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog
import com.luckyzyx.luckytool.utils.ModulePrefs

/**
 * 删除确认免倒计时。
 *
 * 相册删除确认对话框会用一个 CountDownTimer 子类给「删除」按钮做 3 秒倒计时
 * （BottomMenuHelper.showActionDialog 里 new 出来并 start）。这里不改它的时长，
 * 而是在 CountDownTimer.start() 上拦截：构造特征匹配（父类 CountDownTimer、
 * 包名 com.oplus.aiunit.vision.*、构造参数 Button/String/Resources）时直接把
 * onFinish() 跑一遍并返回 this，按钮立即恢复可点击，倒计时分钟数保留原样。
 *
 * 移植来源：ONextBox（GPL-3.0）GalleryDeleteCountdownHooker，原实现用 DexKit
 * 按字符串定位；这里改用构造特征判定，避免混淆类名跨版本失效。
 */
class HookGalleryDeleteCountdown : YukiBaseHooker() {

    override fun onHook() {
        if (!preferences(ModulePrefs).getBoolean("gallery_delete_without_countdown", false)) return

        val timerBase = "android.os.CountDownTimer".toClassOrNull()?.resolve() ?: run {
            YLog.warn("GalleryDeleteCountdown: CountDownTimer not found")
            return
        }

        var reported = false

        /** 只认相册删除对话框那个具体子类，其它应用的倒计时原样放行。 */
        fun isDeleteCountdown(instance: Any?): Boolean {
            val cls = instance?.javaClass ?: return false
            if (cls.superclass?.name != "android.os.CountDownTimer") return false
            if (!cls.name.startsWith("com.oplus.aiunit.vision.")) return false
            return runCatching {
                cls.declaredConstructors.any { c ->
                    val types = c.parameterTypes
                    types.size == 3 && types[0] == Button::class.java &&
                            types[1] == String::class.java && types[2] == Resources::class.java
                }
            }.getOrDefault(false)
        }

        timerBase.firstMethod {
            name = "start"
            parameterCount = 0
        }.hook {
            before {
                val self = instance ?: return@before
                if (!isDeleteCountdown(self)) return@before
                val finished = runCatching {
                    val onFinish = self.javaClass.getDeclaredMethod("onFinish")
                    onFinish.isAccessible = true
                    onFinish.invoke(self)
                }
                if (finished.isSuccess && !reported) {
                    reported = true
                    YLog.debug("GalleryDeleteCountdown: ${self.javaClass.name} -> 跳过倒计时")
                }
                if (finished.isSuccess) result = self
            }
        }
        YLog.debug("GalleryDeleteCountdown: installed")
    }
}
