package com.luckyzyx.luckytool.hook.statusbar

import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.luckyzyx.luckytool.hook.scopes.systemui.CenterNotificationCenterHeaderDateTime
import com.luckyzyx.luckytool.hook.scopes.systemui.ControlCenterBackgroundTransParency
import com.luckyzyx.luckytool.hook.scopes.systemui.ControlCenterClockStyle
import com.luckyzyx.luckytool.hook.scopes.systemui.ControlCenterDateStyle
import com.luckyzyx.luckytool.hook.scopes.systemui.EnableControlCenterProgressPercentDisplay
import com.luckyzyx.luckytool.hook.scopes.systemui.EnableNotificationSideSpacing
import com.luckyzyx.luckytool.hook.scopes.systemui.NotificationBackgroundBlurAlpha
import com.luckyzyx.luckytool.hook.scopes.systemui.RemoveControlCenterCarriers
import com.luckyzyx.luckytool.hook.scopes.systemui.RemoveControlCenterUserSwitcher
import com.luckyzyx.luckytool.hook.scopes.systemui.RemoveSeparateControlCenterButton
import com.luckyzyx.luckytool.hook.scopes.systemui.RemoveStatusBarBottomNetworkWarn
import com.luckyzyx.luckytool.hook.utils.loadHookerSafely
import com.luckyzyx.luckytool.utils.ModulePrefs
import com.luckyzyx.luckytool.utils.getOSVersionCode

object StatusBarControlCenter : YukiBaseHooker() {
    override fun onHook() {
        val osCode = getOSVersionCode

        //控制中心时钟样式
        loadHookerSafely { loadHooker(ControlCenterClockStyle) }

        //控制中心日期样式
        loadHookerSafely { loadHooker(ControlCenterDateStyle) }

        //分离式通知中心头部日期与时钟居中
        if (preferences(ModulePrefs).getBoolean(
                "center_notification_center_header_datetime", false
            )
        ) {
            if (osCode >= 40) loadHookerSafely { loadHooker(CenterNotificationCenterHeaderDateTime) }
        }

        //自定义通知两侧间距
        if (preferences(ModulePrefs).getBoolean("enable_notification_side_spacing", false)) {
            if (osCode >= 23) loadHookerSafely { loadHooker(EnableNotificationSideSpacing) }
        }
        //移除控制中心多用户
        if (preferences(ModulePrefs).getBoolean("remove_control_center_user_switcher", false)) {
            if (osCode < 26) loadHookerSafely { loadHooker(RemoveControlCenterUserSwitcher) }
        }
        //控制中心底部网络警告
        loadHookerSafely { loadHooker(RemoveStatusBarBottomNetworkWarn) }

        //通知背景透明度
//        loadHookerSafely { loadHooker(CustomNotificationBackgroundTransparency) }
        if (osCode in 30..33) loadHookerSafely { loadHooker(NotificationBackgroundBlurAlpha) }

        //控制中心背景透明度
        if (osCode < 34) loadHookerSafely { loadHooker(ControlCenterBackgroundTransParency) }

        //移除分离式控制中心按钮
        if (osCode >= 34) loadHookerSafely { loadHooker(RemoveSeparateControlCenterButton) }

        //启用控制中心进度条百分比显示
        val enableProgressPercent =
            preferences(ModulePrefs).getBoolean(
                "enable_control_center_progress_percent_display",
                false
            )
        if (enableProgressPercent) {
            loadHookerSafely { loadHooker(EnableControlCenterProgressPercentDisplay) }
        }

        //移除控制中心运营商
        if (preferences(ModulePrefs).getBoolean("remove_control_center_carriers", false)) {
            loadHookerSafely { loadHooker(RemoveControlCenterCarriers) }
        }
    }
}