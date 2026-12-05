package top.spacejoy.spacehook.libhook.rules.joyose

import android.content.Context
import top.spacejoy.spacehook.common.HookPrefs
import top.spacejoy.spacehook.libhook.base.BaseHook
import top.spacejoy.spacehook.libhook.utils.PrefsBridge
import io.github.libxposed.api.XposedInterface.Chain

/**
 * Joyose：锁定游戏帧率，无视云控与温控降帧。
 *
 * 目标 APK：`D:/Code/Android/APK/Hook/Joyose_2.5.38.apk`（2.5.38，真机从 /system/app/Joyose 提取）
 * 目标进程：`com.xiaomi.joyose`（主进程）
 *
 * ## Joyose 的帧率链路
 *
 * ```
 * 游戏前台 → control.j 设置 targetFps / limitFps / sceneId
 *   → k.s / k.q / k.r  写静态 map
 *     → k.n(context, pkg, enforce)   总算入口：取云控允许档位、取最小值、判上限
 *       → k.m(context, pkg, fps)     主线程 postDelayed(10ms)
 *         → k.a(pkg, fps, context)   ★ 唯一出口：发广播
 *             Intent("com.xiaomi.joyose.OVERRIDE_GAME_FRESHRATE")
 *               putExtra("override_pkg_name", pkg)
 *               putExtra("override_freshrate", fps)
 *             → j0.b → PowerKeeper 接收 → 改 DisplayModeSpecs
 * ```
 *
 * 云控（`power_save_dynamic_fps_config`、`dynamic_refresh_rate_by_game_target_fps` 等）
 * 只是往 `k.n` 里塞参数，最终都要经过 `k.a` 才能落地。所以只要在 `k.a` 上改一次值，
 * 温控降帧、省电降帧、云控降帧全部失效。
 *
 * ## 为什么同时挂多个点
 *
 * - `k.a`：出口，改 fps 参数即可，覆盖面最全；
 * - `k.m`：出口的上游，`k.a` 是 synthetic 方法（lambda 载体），某些 ART 版本对其
 *   hook 不如普通方法稳，挂上游做冗余；
 * - `w.h` / `w.i`：写 `/data/system/mcd/df` 的两条路径，PowerKeeper 也读这个文件
 *   作为兜底，改掉可以避免「广播改成功、文件被覆盖回去」的情况；
 * - `regulateGameFpsByMiFT`：外部 Binder 入口（游戏助手 / 游戏空间调用），
 *   从这一侧进来的降帧请求同样要拦。
 *
 * ## 边界
 *
 * - 只改「帧率」这一个值，不动 CPU / GPU 频率与功耗策略 —— 温控该降频仍会降频，
 *   SoC 的保护逻辑（trip 点、kernel thermal）完全不受影响，只是显示器不再跟着降刷新率；
 * - 不改云控数据来源，Joyose 内部仍按原逻辑计算，只是最终落地值被替换；
 * - 设置改完需重启 Joyose 进程：静态 map 与 Handler 都在进程内，改配置不会重算。
 */
class JoyoseFpsLockHook : BaseHook("joyose_fps_lock") {

    private companion object {
        const val PKG = "com.xiaomi.joyose"

        const val CFG_FPS = "fps"

        /** 0 = 关闭（不干预） */
        const val FPS_OFF = 0

        val INT_CLASS: Class<*> = Int::class.javaPrimitiveType!!
        val FLOAT_CLASS: Class<*> = Float::class.javaPrimitiveType!!
        val CONTEXT_CLASS: Class<*> = Context::class.java
    }

    /** 目标帧率；0 表示不干预 */
    private val targetFps: Int
        get() = PrefsBridge.getInt(HookPrefs.configKey(id, CFG_FPS), FPS_OFF)

    override fun onHook() {
        if (!ctx.isMainProcess) {
            log("非主进程（${ctx.processName}），跳过")
            return
        }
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

        var mounted = 0

        // ① 唯一出口：广播发送前改值
        val k = findClass("com.xiaomi.joyose.utils.k")
        if (k == null) {
            loge("未找到 com.xiaomi.joyose.utils.k，Joyose 版本可能已变化")
        } else {
            // k.a(String pkg, int fps, Context context) —— static void
            val send = findMethod(k, "a", arrayOf(String::class.java, INT_CLASS, CONTEXT_CLASS))
            if (send != null) {
                if (hookExecutable(send) { chain -> overrideInt(chain, 1, fps, "k.a") } != null) {
                    log("已挂载广播出口：k.a(String,int,Context)")
                    mounted++
                } else {
                    logw("广播出口挂载失败：k.a")
                }
            } else {
                logw("未找到 k.a(String,int,Context)")
            }

            // ② 出口上游：k.m(Context context, String pkg, int fps) —— private static void
            val upstream = findMethod(k, "m", arrayOf(CONTEXT_CLASS, String::class.java, INT_CLASS))
            if (upstream != null) {
                if (hookExecutable(upstream) { chain -> overrideInt(chain, 2, fps, "k.m") } != null) {
                    log("已挂载出口上游：k.m(Context,String,int)")
                    mounted++
                } else {
                    logw("出口上游挂载失败：k.m")
                }
            } else {
                logw("未找到 k.m(Context,String,int)")
            }
        }

        // ③ /data/system/mcd/df 写入：PowerKeeper 的兜底数据源
        val w = findClass("com.xiaomi.joyose.utils.w")
        if (w == null) {
            logw("未找到 com.xiaomi.joyose.utils.w，跳过 df 文件拦截")
        } else {
            // w.h(Context context, String pkg, float fps, int reason)
            val writeFloat = findMethod(w, "h", arrayOf(CONTEXT_CLASS, String::class.java, FLOAT_CLASS, INT_CLASS))
            if (writeFloat != null) {
                if (hookExecutable(writeFloat) { chain ->
                        val original = chain.getArg(2) as? Float ?: return@hookExecutable chain.proceed()
                        if (original <= 0f) return@hookExecutable chain.proceed()
                        val args = chain.args.toTypedArray()
                        args[2] = fps.toFloat()
                        logd("w.h 改写：$original → $fps")
                        chain.proceed(args)
                    } != null
                ) {
                    log("已挂载 df 写入（float）：w.h")
                    mounted++
                } else {
                    logw("df 写入挂载失败：w.h")
                }
            } else {
                logw("未找到 w.h(Context,String,float,int)")
            }

            // w.i(Context context, String pkg, int fps, int reason)
            val writeInt = findMethod(w, "i", arrayOf(CONTEXT_CLASS, String::class.java, INT_CLASS, INT_CLASS))
            if (writeInt != null) {
                if (hookExecutable(writeInt) { chain -> overrideInt(chain, 2, fps, "w.i") } != null) {
                    log("已挂载 df 写入（int）：w.i")
                    mounted++
                } else {
                    logw("df 写入挂载失败：w.i")
                }
            } else {
                logw("未找到 w.i(Context,String,int,int)")
            }
        }

        // ④ 外部 Binder 入口：游戏助手 / 游戏空间下发降帧
        val native = findClass("com.xiaomi.joyose.JoyoseManagerNative")
        if (native == null) {
            logw("未找到 JoyoseManagerNative，跳过 Binder 入口")
        } else {
            val regulate = findMethod(native, "regulateGameFpsByMiFT", arrayOf(String::class.java, INT_CLASS))
            if (regulate != null) {
                if (hookExecutable(regulate) { chain -> overrideInt(chain, 1, fps, "regulateGameFpsByMiFT") } != null) {
                    log("已挂载 Binder 入口：regulateGameFpsByMiFT")
                    mounted++
                } else {
                    logw("Binder 入口挂载失败：regulateGameFpsByMiFT")
                }
            } else {
                logw("未找到 regulateGameFpsByMiFT(String,int)")
            }
        }

        if (mounted == 0) {
            markAnchorFailed("Joyose $packageName 上没有任何帧率 hook 点挂载成功")
            loge("全部 hook 点挂载失败，功能不生效")
        } else {
            log("共挂载 $mounted 个帧率 hook 点，目标帧率 $fps")
        }
    }

    /** 把第 [index] 个 int 参数替换成 [fps]；原值为 0 时保持原样（0 = 系统自行决定） */
    private fun overrideInt(chain: Chain, index: Int, fps: Int, point: String): Any? {
        val original = chain.getArg(index) as? Int ?: return chain.proceed()
        if (original <= 0) return chain.proceed()
        if (original == fps) return chain.proceed()
        val args = chain.args.toTypedArray()
        args[index] = fps
        logd("$point 改写帧率：$original → $fps")
        return chain.proceed(args)
    }
}
