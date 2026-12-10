package com.luckyzyx.luckytool.hook.hookers

import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.luckyzyx.luckytool.hook.scopes.systemui.HookSystemUIFeature
import com.luckyzyx.luckytool.hook.scopes.systemui.RemoveAutoEnterSuperPowerSave
import com.luckyzyx.luckytool.hook.utils.loadHookerSafely
import com.luckyzyx.luckytool.utils.DexkitUtils

object HookSystemUI : YukiBaseHooker() {
    override fun onHook() {

        DexkitUtils.create(appInfo.sourceDir) { dexKitBridge ->
            //系统界面Feature
            loadHookerSafely { loadHooker(HookSystemUIFeature(dexKitBridge)) }

            //状态栏功能
            loadHookerSafely { loadHooker(HookSystemUIStatusBar(dexKitBridge)) }

            //移除强制进入超级省电模式
            loadHookerSafely { loadHooker(RemoveAutoEnterSuperPowerSave(dexKitBridge)) }
            
            //全面屏手势相关
            loadHookerSafely { loadHooker(HookSystemUIGesture(dexKitBridge)) }
        }

        //锁屏
        loadHookerSafely { loadHooker(HookSystemUILockScreen) }

        //对话框相关
        loadHookerSafely { loadHooker(HookSystemUIDialog) }

        //指纹相关
        loadHookerSafely { loadHooker(HookSystemUIFingerPrint) }

        //杂项
        loadHookerSafely { loadHooker(HookSystemUiMiscellaneous) }

        //自启
        loadHookerSafely { loadHooker(HookSystemUIAutoStart) }

    }
}