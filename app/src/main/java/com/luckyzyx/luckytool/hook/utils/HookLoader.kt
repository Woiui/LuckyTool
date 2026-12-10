package com.luckyzyx.luckytool.hook.utils

import com.highcapable.yukihookapi.hook.log.YLog

/**
 * 执行一次 Hooker 装载，失败时只记日志。
 *
 * 系统升级后目标类被改名或删除时，`toClass()` 抛出的异常会中断所在 `onHook()` 里后续的装载，
 * 一个用不到的开关就能带走同一作用域里其它无关功能。这里把失败限制在单个 Hooker 内，
 * 出错的功能自身照旧不可用，但排在它后面的功能还能装上。
 */
inline fun loadHookerSafely(block: () -> Unit) {
    runCatching(block).onFailure {
        YLog.warn("loadHooker failed: ${it.message}")
    }
}