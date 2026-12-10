package com.luckyzyx.luckytool.hook.scopes.systemui

import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.kavaref.extension.VariousClass
import com.highcapable.yukihookapi.extension.kavaref.intercept
import com.highcapable.yukihookapi.extension.kavaref.toClass
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog
import com.luckyzyx.luckytool.utils.ModulePrefs
import com.luckyzyx.luckytool.utils.getOSVersionCode

object RemoveStatusBarBottomNetworkWarn : YukiBaseHooker() {
    override fun onHook() {
        val osCode = getOSVersionCode
        when {
            osCode >= 37 -> loadHooker(StatusBarBottomNetworkWarnC17)
            osCode >= 34 -> loadHooker(StatusBarBottomNetworkWarn)
            else -> loadHooker(StatusBarBottomNetworkWarnOld)
        }
    }

    object StatusBarBottomNetworkWarn : YukiBaseHooker() {
        override fun onHook() {
            var removeMode = preferences(ModulePrefs).getString("remove_control_center_networkwarn", "0")
            dataChannel.wait<String>("remove_control_center_networkwarn") { removeMode = it }

            //Source OplusQSSecurityController
            "com.oplus.systemui.qs.policy.OplusQSSecurityController".toClass().resolve().apply {
                firstMethod { name = "showDeviceMonitoringDialog" }.intercept { if (removeMode == "1" || removeMode == "2") null else proceed() }
                firstMethod { name = "handleRefreshState" }.intercept { if (removeMode == "2") null else proceed() }
            }
        }
    }

    object StatusBarBottomNetworkWarnC17 : YukiBaseHooker() {
        override fun onHook() {
            var removeMode = preferences(ModulePrefs).getString("remove_control_center_networkwarn", "0")
            dataChannel.wait<String>("remove_control_center_networkwarn") { removeMode = it }

            //CO17 各构建的入口不一样：新版本把弹窗拆到 ViewInteractor，早期版本仍由 Controller 负责。
            //缺类时 toClass() 会抛 ClassNotFoundException，异常会中断所在 onHook 的后续装载，
            //所以逐个探测、装不上就跳过，避免一个没开的开关带走整个系统界面作用域
            var hookedDialog = runCatching {
                "com.oplus.systemui.qs.policy.OplusQSSecurityViewInteractor".toClass().resolve().apply {
                    firstMethod { name = "showSecurityDialog" }.intercept { if (removeMode == "1" || removeMode == "2") null else proceed() }
                }
                true
            }.getOrDefault(false)

            //新版本把这个入口拆走了，早期版本还得从 Controller 装
            if (!hookedDialog) hookedDialog = runCatching {
                "com.oplus.systemui.qs.policy.OplusQSSecurityController".toClass().resolve().apply {
                    //弹窗唯一入口：底部文案点击与开机广播都会走它，拦下后不再构建设备监控对话框
                    firstMethodOrNull { name = "showDeviceMonitoringDialog" }?.intercept { if (removeMode == "1" || removeMode == "2") null else proceed() }
                    //底部文案的可见性只由这次刷新写入，拦下后 qs_footer_security 一直是布局里的 GONE；
                    //方法体被 R8 搬进静态访问器时只剩 access$handleRefreshState
                    (firstMethodOrNull { name = "handleRefreshState" }
                        ?: firstMethodOrNull { name = "access\$handleRefreshState" })
                        ?.intercept { if (removeMode == "2") null else proceed() }
                }
                true
            }.getOrDefault(false)

            //新版本把底部文案的可见性收进这个收集器，拦下后 qs_footer_security 一直是布局里的 GONE
            val hookedVisible = runCatching {
                "com.oplus.systemui.qs.OplusQSBottomViewController".toClass().resolve().apply {
                    firstMethodOrNull { name = "collectSecurityVisible" }?.intercept { if (removeMode == "2") null else proceed() }
                }
                true
            }.getOrDefault(false)

            if (!hookedDialog && !hookedVisible) YLog.warn("RemoveStatusBarBottomNetworkWarn: 找不到安全警告入口，跳过")
        }
    }

    object StatusBarBottomNetworkWarnOld : YukiBaseHooker() {
        override fun onHook() {
            var removeMode = preferences(ModulePrefs).getString("remove_control_center_networkwarn", "0")
            dataChannel.wait<String>("remove_control_center_networkwarn") { removeMode = it }

            //Source OplusQSSecurityText
            VariousClass(
                "com.oplusos.systemui.qs.widget.OplusQSSecurityText", //C13
                "com.oplus.systemui.qs.widget.OplusQSSecurityText" //C14
            ).toClass().resolve().apply {
                firstMethod { name = "handleClick" }.intercept { if (removeMode == "1" || removeMode == "2") null else proceed() }
                firstMethod { name = "handleRefreshState" }.intercept { if (removeMode == "2") null else proceed() }
            }
        }
    }
}