package top.spacejoy.spacehook.libhook.rules.powerkeeper

import top.spacejoy.spacehook.common.HookPrefs
import top.spacejoy.spacehook.libhook.base.BaseHook
import top.spacejoy.spacehook.libhook.utils.PrefsBridge

/**
 * PowerKeeper：全局锁定屏幕刷新率，无视温控 / 省电 / 场景降帧。
 *
 * 目标 APK：`D:/Code/Android/APK/Hook/PowerKeeper.apk`（4.2.00，真机从 /system_ext/app 提取）
 * 目标进程：`com.miui.powerkeeper`（单进程）
 *
 * ## 为什么要挂 PowerKeeper
 *
 * Joyose 只决定「某个游戏该跑多少帧」，它发广播给 PowerKeeper 后就撒手了。
 * 真正改显示器刷新率的是 PowerKeeper 的 `DisplayFrameSetting`：前台切换、游戏帧率、
 * 温控（cookie 253）、省电、亮度场景全部汇到 `setScreenEffect` 这一层，
 * 最后才 `DisplayFeatureManager.setScreenEffect(24, fps, cookie)` 落到显示驱动。
 * 所以在这里改值，才是真正意义上的「全局」。
 *
 * ```
 * Joyose 广播 / 前台切换 / 温控 / 省电 / 场景识别
 *   → setScreenEffect(pkg, fps, cookie)        ★ 主收口
 *       → setScreenEffectInternal(fps, cookie, pkg)
 *           → applyFpsViaPowerkeeper(fps)      走场景引擎
 *           → DisplayFeatureManager.setScreenEffect(24, fps, cookie)   落驱动
 *   → setScreenEffect(fps, cookie)            温控专用（cookie 253，顺带写 thermal_limit_refresh_rate）
 *   → setFpsAync(pkg, fps[, delay])
 * ```
 *
 * ## 挂点
 *
 * | 点 | 作用 |
 * |---|---|
 * | `setScreenEffect(String,int,int)` | 主收口，绝大多数场景从这里过 |
 * | `setScreenEffectInternal(int,int,String)` | 收口的下游，兜住直接调用方 |
 * | `applyFpsViaPowerkeeper(int)` | 场景引擎下发通道，绕过 DisplayFeatureManager 的路径 |
 * | `setScreenEffect(int,int)` | 温控专用入口（cookie 253） |
 * | `setFpsAync(String,int,int)` / `(String,int)` | 异步下发（手势结束后恢复等） |
 * | `getUserFps()` | 让 PowerKeeper 认为「用户上限」就是目标值，压掉 `mUserFps<=60` 的提前返回 |
 *
 * ## 边界
 *
 * - 只改帧率数值，不动 CPU / GPU 频率与功耗策略，内核温控该降频仍然降频；
 * - 帧率参数 <= 0 的调用（表示「关闭/无效」）原样放行，避免把熄屏等场景锁住；
 * - 设置改完需重启 PowerKeeper 进程，`mCurrentFps` / `mUserFps` 缓存在进程内。
 */
class PowerKeeperFpsLockHook : BaseHook("powerkeeper_fps_lock") {

    private companion object {
        const val PKG = "com.miui.powerkeeper"
        const val FRAME_SETTING = "com.miui.powerkeeper.statemachine.DisplayFrameSetting"

        const val CFG_FPS = "fps"
        const val FPS_OFF = 0

        val INT_CLASS: Class<*> = Int::class.javaPrimitiveType!!
        val STRING_CLASS: Class<*> = String::class.java
        val INT_ARRAY_CLASS: Class<*> = IntArray::class.java
    }

    private val targetFps: Int
        get() = PrefsBridge.getInt(HookPrefs.configKey(id, CFG_FPS), FPS_OFF)

    override fun onHook() {
        if (!packageName.equals(PKG, ignoreCase = true)) {
            logw("目标包名不是 $PKG，跳过")
            return
        }

        val fps = targetFps
        if (fps == FPS_OFF) {
            log("目标帧率为「关闭」，不挂载任何 hook 点")
            return
        }
        log("目标帧率 = $fps")

        val clazz = findClass(FRAME_SETTING)
        if (clazz == null) {
            markAnchorFailed("未找到 $FRAME_SETTING，PowerKeeper 版本可能已变化")
            return
        }

        var mounted = 0

        // ① 主收口：setScreenEffect(String pkg, int fps, int cookie)
        mounted += hookFpsArg(clazz, "setScreenEffect", arrayOf(STRING_CLASS, INT_CLASS, INT_CLASS), 1, fps)
        // ② 收口下游：setScreenEffectInternal(int fps, int cookie, String pkg)
        mounted += hookFpsArg(clazz, "setScreenEffectInternal", arrayOf(INT_CLASS, INT_CLASS, STRING_CLASS), 0, fps)
        // ③ 场景引擎下发：applyFpsViaPowerkeeper(int fps)
        mounted += hookFpsArg(clazz, "applyFpsViaPowerkeeper", arrayOf(INT_CLASS), 0, fps)
        // ④ 温控专用入口：setScreenEffect(int fps, int cookie)
        mounted += hookFpsArg(clazz, "setScreenEffect", arrayOf(INT_CLASS, INT_CLASS), 0, fps)
        // ⑤ 异步下发，两个重载
        mounted += hookFpsArg(clazz, "setFpsAync", arrayOf(STRING_CLASS, INT_CLASS, INT_CLASS), 1, fps)
        mounted += hookFpsArg(clazz, "setFpsAync", arrayOf(STRING_CLASS, INT_CLASS), 1, fps)

        // ⑥ 用户上限：让 mUserFps 等于目标值
        val userFps = findMethod(clazz, "getUserFps")
        if (userFps != null) {
            val handle = hookExecutable(userFps) { chain ->
                val original = chain.proceed()
                if (original is Int && original != fps) {
                    logd("getUserFps 改写：$original → $fps")
                    fps
                } else {
                    original
                }
            }
            if (handle != null) {
                log("已挂载用户上限：getUserFps")
                mounted++
            } else {
                logw("用户上限挂载失败：getUserFps")
            }
        } else {
            logw("未找到 getUserFps()")
        }

        if (mounted == 0) {
            markAnchorFailed("PowerKeeper 上没有任何帧率 hook 点挂载成功")
            loge("全部 hook 点挂载失败，功能不生效")
        } else {
            log("共挂载 $mounted 个帧率 hook 点，目标帧率 $fps")
        }
    }

    /** 把第 [index] 个 int 参数替换成目标帧率；原值 <= 0 表示无效调用，原样放行 */
    private fun hookFpsArg(
        clazz: Class<*>,
        methodName: String,
        paramTypes: Array<Class<*>>,
        index: Int,
        fps: Int,
    ): Int {
        val method = findMethod(clazz, methodName, paramTypes)
        if (method == null) {
            logw("未找到 $methodName(${paramTypes.joinToString { it.simpleName }})")
            return 0
        }
        val handle = hookExecutable(method) { chain ->
            val original = chain.getArg(index) as? Int
            if (original == null || original <= 0 || original == fps) {
                chain.proceed()
            } else {
                val args = chain.args.toTypedArray()
                args[index] = fps
                logd("$methodName 改写帧率：$original → $fps")
                chain.proceed(args)
            }
        }
        return if (handle != null) {
            log("已挂载 $methodName(${paramTypes.joinToString { it.simpleName }})")
            1
        } else {
            logw("挂载失败：$methodName")
            0
        }
    }
}
