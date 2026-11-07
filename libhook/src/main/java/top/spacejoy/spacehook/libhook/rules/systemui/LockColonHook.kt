package top.spacejoy.spacehook.libhook.rules.systemui

import top.spacejoy.spacehook.libhook.base.BaseHook

/**
 * 锁屏「大时钟」强制显示冒号。
 *
 * 目标 APK：`D:/Code/Android/APK/Hook/系统界面_17.03.260226.r.apk`
 * 目标进程：`com.android.systemui`（渲染 + 写回）
 *
 * ## 问题背景（待 jadx 复核）
 * 锁屏时钟是否显示冒号由一段 JSON 决定：
 * ```
 * constant_template_editor_info
 *   -> KeyguardPanelViewController#constantLockscreenInfoObserver
 *   -> MiuiClockController#updateClockBeanFromJson
 *   -> ClockStyleInfo#convertInfoFromClockBean
 *   -> AllInOneBase#mColonShow
 *   -> refreshFullTimeStrings() 决定文本里带不带冒号
 * ```
 * 单纯改 `Settings.Secure` 会在**任意一次锁屏信息刷新**时被
 * `KeyguardOTAInteractor#generateEditorInfo` 重新生成并覆盖为 false。
 *
 * ## 本 Hook 的三层策略
 * - **A 渲染层**：钉死 `mColonShow` / `ClockBean.isColonShow`，不受存盘值影响；
 * - **B 写入层**：把所有写入 `constant_template_editor_info` 的路径
 *   （`generateEditorInfo` / `writeEditorInfoIntoSettings` / `Settings.Secure.putString*`）
 *   中的 `"isColonShow":false` 改写成 true，根治重启失效；
 *
 * ## 不覆盖息屏显示（`com.miui.aod`）
 * 2026-11-08 按需求移除了对息屏显示进程的注入：`scope.list` 不再包含
 * `com.miui.aod`，`targetPackages` 也只剩 `com.android.systemui`。
 * 原来「C 编辑进程」那一层（在 AOD 里点亮独立 `colon_view`）随之作废，
 * 进程判定分支也一并简化 —— 本 Hook 现在**只在 SystemUI 进程**运行。
 */
class LockColonHook : BaseHook("lock_colon") {

    private companion object {
        const val COLON_KEY = "constant_template_editor_info"
        const val JSON_FALSE = "\"isColonShow\":false"
        const val JSON_FALSE_SPACED = "\"isColonShow\": false"
        const val JSON_TRUE = "\"isColonShow\":true"
        const val JSON_TRUE_SPACED = "\"isColonShow\": true"

        const val CLS_ALL_IN_ONE = "com.miui.clock.allInOne.AllInOneBase"
        const val CLS_STYLE_INFO = "com.miui.clock.module.ClockStyleInfo"
        const val CLS_CLOCK_BEAN = "com.miui.clock.module.ClockBean"
        const val CLS_OTA_INTERACTOR = "com.android.keyguard.ota.KeyguardOTAInteractor"
        const val CLS_SECURE = "android.provider.Settings\$Secure"
    }

    override fun onHook() {
        hookAllInOne()
        hookClockStyleInfo()
        hookClockBean()
        hookWriteBackPaths()
    }

    // ==================== A. 渲染层 ====================

    private fun hookAllInOne() {
        val clazz = findClass(CLS_ALL_IN_ONE)
        if (clazz == null) {
            logw("$CLS_ALL_IN_ONE 不存在，本进程跳过渲染层")
            return
        }

        before(clazz, "refreshFullTimeStrings") { chain ->
            setBooleanField(chain.thisObject, "mColonShow", true)
        }

        before(clazz, "setClockStyleInfo") { chain ->
            setBooleanField(chain.args.getOrNull(0), "isColonShow", true)
            setBooleanField(chain.thisObject, "mColonShow", true)
        }

        beforeBooleanArg(clazz, "setEditorColonShow")

        // setEditorColonViewVisible 是给「编辑预览」点亮独立 colon_view 用的，
        // 只有 AOD 进程才需要；SystemUI 的冒号是「分钟内联」样式，
        // 在这里点亮会变成双冒号，所以**不挂**。
        logd("渲染层已挂载（跳过 setEditorColonViewVisible，避免双冒号）")
    }

    private fun hookClockStyleInfo() {
        findClass(CLS_STYLE_INFO)?.let { clazz ->
            before(clazz, "convertInfoFromClockBean") { chain ->
                setBooleanField(chain.args.getOrNull(2), "isColonShow", true)
            }
            logd("ClockStyleInfo.convertInfoFromClockBean 已挂载")
        }
    }

    private fun hookClockBean() {
        findClass(CLS_CLOCK_BEAN)?.let { clazz ->
            beforeBooleanArg(clazz, "setColonShow")
            logd("ClockBean.setColonShow 已挂载")
        }
    }

    // ==================== B. 写入层 ====================

    private fun hookWriteBackPaths() {
        // 1) KeyguardOTAInteractor：生成 / 写回编辑器信息
        findClass(CLS_OTA_INTERACTOR)?.let { clazz ->
            for (method in arrayOf("generateEditorInfo", "writeEditorInfoIntoSettings")) {
                replace(clazz, method, arrayOf(String::class.java)) { chain ->
                    val newArgs = patchStringArgs(chain, 0)
                    if (newArgs != null) {
                        logd("$method 已把 isColonShow 改写为 true")
                        chain.proceed(newArgs)
                    } else {
                        chain.proceed()
                    }
                }
            }
            logd("KeyguardOTAInteractor 已挂载")
        }

        // 2) Settings.Secure：任何写入 COLON_KEY 的地方都改写
        findClass(CLS_SECURE)?.let { clazz ->
            for (method in arrayOf("putString", "putStringForUser")) {
                hookAllMethods(clazz, method) { chain ->
                    val key = chain.args.getOrNull(1) as? String
                    if (key == COLON_KEY) {
                        // 不能就地改 chain.args（只读列表，见 patchStringArg 注释），
                        // 改完要自己把新参数传给 proceed
                        val newArgs = patchStringArgs(chain, 2)
                        if (newArgs != null) {
                            logd("$method 已把存盘值改写为 true")
                            chain.proceed(newArgs)
                        } else {
                            chain.proceed()
                        }
                    } else {
                        chain.proceed()
                    }
                }
            }
            logd("Settings.Secure 写入层已挂载")
        }
    }

    // ==================== 工具 ====================

    /**
     * 把第 [index] 个 String 参数里的 isColonShow:false 改写成 true。
     *
     * **不能写 `chain.args[index] = ...`**：API 102 的 `Chain.getArgs()` 返回的是
     * 框架给的**只读列表**（`Collections$UnmodifiableList`），任何 `set` 都会抛
     * `UnsupportedOperationException`，被 BaseHook 兜住后刷满日志。
     * 正确做法是拷一份数组、改完交给调用方 `proceed(newArgs)`。
     *
     * @return 改好的参数数组；无需修改时返回 null
     */
    private fun patchStringArgs(
        chain: io.github.libxposed.api.XposedInterface.Chain,
        index: Int,
    ): Array<Any?>? {
        val raw = chain.args.getOrNull(index) as? String ?: return null
        val patched = patchColonJson(raw) ?: return null
        if (patched == raw) return null
        val newArgs = chain.args.toTypedArray()
        newArgs[index] = patched
        return newArgs
    }

    /** 把某个 boolean 参数强制为 true */
    private fun beforeBooleanArg(clazz: Class<*>, methodName: String) {
        replace(clazz, methodName, arrayOf(Boolean::class.javaPrimitiveType!!)) { chain ->
            if (chain.args.getOrNull(0) == true) {
                chain.proceed()
            } else {
                val newArgs = chain.args.toTypedArray()
                newArgs[0] = true
                chain.proceed(newArgs)
            }
        }
    }

    private fun patchColonJson(source: String): String? {
        if (!source.contains("isColonShow")) return null
        return source
            .replace(JSON_FALSE, JSON_TRUE)
            .replace(JSON_FALSE_SPACED, JSON_TRUE_SPACED)
    }
}
