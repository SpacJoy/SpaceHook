package top.spacejoy.spacehook.libhook.rules.systemui.meter

import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewParent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import top.spacejoy.spacehook.libhook.base.BaseHook
import top.spacejoy.spacehook.libhook.utils.PrefsBridge
import top.spacejoy.spacehook.libhook.utils.XLog
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * 状态栏仪表的共用实现。
 *
 * ## 原理
 * 接管状态栏原生「实时网速」视图（[CLS_VIEW]）作为显示载体：原生网速本来就占着状态栏
 * 右侧一个位置，直接把它的文本换成仪表内容，不需要自己插布局、不需要 ByteBuddy 造图标槽。
 *
 * ## 两条链路都要拦
 * 1. **文本链路**：`NetworkSpeedController#updateText(String[])` 与
 *    `NetworkSpeedView#setNetworkSpeed(String,String)` —— 原生每次刷新都会走这里，
 *    把参数换成仪表文本即可，原生内容永远不落地。
 * 2. **可见性链路**：原生「显示实时网速」开关关闭时 `mShowNetworkSpeed == false`，
 *    图标根本不会被创建（IconManager 拿不到 visible=true），也就没有视图可改。
 *    因此拦截 D8 合成的静态桥 `-$$Nest$mupdateVisibility`，在它计算 visible 之前
 *    把 `mShowNetworkSpeed` / `mNetworkConnected` 钉成 true。
 *
 * ## 自己的刷新节奏
 * 原生只在网速变化时推送，功耗/温度会「冻住」，所以另起一个主线程 Handler 定时直接
 * 往视图写文本（刷新间隔可配）。一次刷新只组装一次文本、写进**所有**承载视图
 * ——原生 `NetworkSpeedView` 有多个实例，只记一个会让其余实例冻在旧文本上。
 *
 * 子类只需实现 [createContributor]，提供自己那段文本；hook 点由这里统一安装一次
 * （见 [StatusBarMeterState.claimInstaller]）。
 */
internal abstract class StatusBarMeterHookBase(id: String) : BaseHook(id) {

    /** 子类实现：返回本 Hook 的显示贡献者（每次渲染都回读配置，改参数即时生效） */
    protected abstract fun createContributor(): StatusBarMeterState.Contributor

    private var handler: Handler? = null

    /** 诊断输出剩余条数（排查完置 0 即可静音） */
    private var diagLeft = 20

    /** 写入回读诊断剩余条数 */
    private var writeDiagLeft = 12

    /** 可见性桥诊断剩余条数 */
    private var bridgeDiagLeft = 8

    /** 独立槽位诊断剩余条数 */
    private var slotDiagLeft = 8

    /** 槽位心跳计数（低频打印运行态） */
    private var slotHeartbeat = 0

    /**
     * 详细日志是否开启（设置里的「调试模式」）。
     *
     * 所有诊断都有成本：`dumpView` 要反射读字段再拼字符串，`dumpChain` 要向上走 6 层
     * 父容器，心跳要实时格式化网速/功耗。这些平时全都不要执行 —— 只在用户主动开
     * 调试模式时才跑，避免为了「排查用的日志」长期付 CPU。
     */
    private val verbose: Boolean
        get() = XLog.verbose

    /** 自愈修复日志剩余条数（排查完置 0 即可静音） */
    private var repairDiagLeft = 10

    private val dumpedViews = HashSet<Int>()

    /** 视图来源链只打印一次 */
    private val chainDumped = HashSet<Int>()

    /** 原生默认字号（px）与字体，用于「字号 / 字重 = 跟随系统」时还原 */
    private var numberDefaultPx = 0f
    private var unitDefaultPx = 0f
    private var numberDefaultTypeface: Typeface? = null
    private var unitDefaultTypeface: Typeface? = null

    /** 上一次实际套用过的样式指纹，见 [styleChanged] */
    private var styleSignature: String? = null

    private val tick = object : Runnable {
        override fun run() {
            val h = handler ?: return
            try {
                val views = StatusBarMeterState.liveViews()
                // 注意：**不能**因为网速视图为空就停掉整个循环。
                // 仪表走的是独立槽位，不依赖原生网速视图；以前这里 return 会导致
                // 网速视图被清空（例如超级岛出现、状态栏重建）之后仪表也跟着停住不再刷新。
                if (StatusBarMeterState.active) {
                    // 自愈：槽位 TextView 的 maxLines / singleLine 被外部改过就改回去。
                    // 已知会改它的是原生 setTextAppearance（主题/字号刷新时触发）和
                    // 状态栏重建；这里兜住所有路径，让用户看不到故障而不是等重启 SystemUI。
                    if (MeterSlot.repairIfBroken()) {
                        if (repairDiagLeft > 0) {
                            repairDiagLeft--
                            logw(
                                "槽位行数被外部改动，已修复：行数=" + MeterSlot.maxLinesForLog() +
                                    " 单行=" + MeterSlot.singleLineForLog(),
                            )
                        }
                    }
                    // 自愈：槽位被系统图标黑名单隐藏后拉回来（详见 MeterSlot.repairVisibility）
                    if (MeterSlot.repairVisibility()) {
                        if (repairDiagLeft > 0) {
                            repairDiagLeft--
                            logw(
                                "槽位被图标黑名单隐藏，已恢复：行数=" + MeterSlot.maxLinesForLog() +
                                    " 宽=" + (MeterSlot.viewForLog()?.width ?: -1),
                            )
                        }
                    }
                    // 网速链路：仍然写原生网速视图。
                    // 一次刷新只组装一次——网速是差分采样，组装两遍会白白推进一次基线。
                    val text = StatusBarMeterState.composeNative()
                    if (text != null) {
                        // 样式是否变了先算一次：判据要比对整轮所有视图，不能放在逐个视图里判
                        // （第一个视图套完就会把指纹改掉，后面的视图会被当成「没变」跳过）
                        val styleChanged = styleChanged()
                        for (view in views) {
                            if (MeterSlot.isSlotView(view)) continue
                            // 文本只写给屏幕上真正显示的那一份。
                            // 登记表里通常有 8 个 NetworkSpeedView（状态栏 / 息屏 / 下拉栏各一份，
                            // 还有 XML 膨胀出来的副本），往不可见的实例写文本同样会走
                            // TextView.setText → requestLayout 整帧重排，纯属给系统添活。
                            // 不可见的实例在下次可见时自然会被下一次 tick 补上（≤1 个刷新周期）。
                            //
                            // 样式不能跟着一起跳过：`styleChanged` 只在用户改设置时成立一次，
                            // 跳过就等于那份视图永远拿不到新样式，等它下次显示出来时指纹已经记过、
                            // 再也不会重套。样式本来也只在这一轮里跑一次，没多少开销。
                            if (view.isShown) {
                                writeText(view, text)
                                applyStructure(view)
                            }
                            if (styleChanged) applyStyle(view)
                        }
                    }
                    // 仪表链路：写独立的槽位视图，与网速那个 View 完全分开，
                    // 所以超级岛挤掉其中一个不会影响另一个
                    // 原生 NetworkSpeedView 有多个实例（状态栏 / 息屏 / 下拉栏各一份），
                    // 必须挑**真正在屏幕上显示的那个**当锚点，否则会挂到隐藏容器上
                    // （实测挂错容器时视图坐标对但屏幕上看不见，isShown()=false）。
                    val shownAnchor = views.firstOrNull {
                        !MeterSlot.isSlotView(it) && it.isAttachedToWindow && it.isShown
                    } ?: views.firstOrNull { !MeterSlot.isSlotView(it) }
                    refreshSlot(shownAnchor)
                }
                // 布局期之后再抓一次结构：onFinishInflate 时 isShown 还没算出来
                if (dumpedViews.size < views.size) for (view in views) dumpView(view)
                collapseDuplicates(views)
            } catch (t: Throwable) {
                loge("仪表刷新异常", t)
            }
            h.postDelayed(this, StatusBarMeterState.refreshMs().toLong())
        }
    }

    // ==================== 入口 ====================

    final override fun onHook() {
        StatusBarMeterState.register(id, createContributor())
        StatusBarMeterState.onCompose = { parts, result ->
            if (verbose && diagLeft > 0) {
                diagLeft--
                logd("组装诊断: 片段$parts → 数字框[${result.first}] 单位框[${result.second}]")
            }
        }
        if (StatusBarMeterState.claimInstaller()) installHooks()
        if (verbose) {
            logd(
                "已挂载：与同位置的其它仪表合并显示，刷新 ${StatusBarMeterState.refreshMs()}ms" +
                    " 状态实例=${System.identityHashCode(StatusBarMeterState)}" +
                    " 类装载器=${javaClass.classLoader?.let { System.identityHashCode(it) }}",
            )
            // Hook 视角的配置真相：DB 里有值但这里没有，说明是框架快照没回灌
            log("配置快照: ${PrefsBridge.dump(id)}")
        }
    }

    private fun installHooks() {
        val controller = requireClass(CLS_CONTROLLER)
        val view = requireClass(CLS_VIEW)
        if (controller == null && view == null) {
            loge("未找到 NetworkSpeedController / NetworkSpeedView，跳过")
            return
        }
        controller?.let { hookController(it) }
        view?.let { hookView(it) }
        requireClass(CLS_CONTAINER)?.let { hookContainer(it) }
        requireClass(CLS_FOLME_STATE)?.let { hookFolmeState(it) }
    }

    /**
     * 状态写回视图的最后一道关口。
     *
     * 容器 `onLayout` 把落在超级岛区域内的图标标成 `inIslandState = 10`，随后调
     * `animateTo` / `applyToView` 把 alpha 压成 0、scale 压成 0.4、blur 压成 30 —— 视图真的消失，
     * 再靠 Folme 从 0 淡回 1。仪表每秒刷一次文本 → 每秒一次 `requestLayout` → 每秒被压一次。
     *
     * 在这个出口把状态改回「正常显示」，Folme 比对「目标值 == 现值」就直接 resetTo，不起动画。
     */
    private fun hookFolmeState(clazz: Class<*>) {
        for (name in FOLME_WRITE_METHODS) {
            hookAllMethods(clazz, name) { chain ->
                val target = chain.args.getOrNull(0)
                if (MeterSlot.isSlotView(target)) MeterSlot.sanitizeState(chain.thisObject)
                chain.proceed()
            }
        }
    }

    /**
     * 图标容器的布局链路：槽位掉出来后立刻补一次，不等定时器。
     *
     * 状态栏重建（解锁、下拉再收起控制中心）走的是 `IconManager.destroy()`，
     * 它只做 `mGroup.removeAllViews()`；也可能整块 `MiuiPhoneStatusBarView` 换新实例。
     * 两种情况下槽位都会掉出来，而定时器最长要 1 秒才轮到。
     *
     * 只做一件事：发现「容器布局完了、槽位不在里面」，推到下一帧挂回去。
     * 文本还在槽位自己的 TextView 里，数据由定时刷新继续写，不在这里重算。
     */
    private fun hookContainer(clazz: Class<*>) {
        val types: Array<Class<*>> = arrayOf(
            Boolean::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
        )
        replace(clazz, "onLayout", types) { chain ->
            val result = chain.proceed()
            try {
                (chain.thisObject as? ViewGroup)?.let { container ->
                    // 布局刚结束就把槽位的 alpha/scale/可见性顶回正常值：
                    // 容器会按「有没有被超级岛盖住」把图标压成 alpha=0，而我们自己的槽位
                    // 永远该显示（用户装仪表就是为了看它），压下去反而变成每秒闪一次。
                    MeterSlot.holdVisible()
                    if (MeterSlot.missingFrom(container)) {
                        // 正在 layout 期间挂视图会触发 requestLayout 递归，推到下一帧
                        handler?.post { MeterSlot.forceAttachTo(container) }
                    }
                }
            } catch (t: Throwable) {
                loge("槽位补挂失败", t)
            }
            result
        }
    }

    /** 文本链路 + 可见性链路 */
    private fun hookController(clazz: Class<*>) {
        replace(clazz, "updateText", arrayOf<Class<*>>(Array<String>::class.java)) { chain ->
            val text = StatusBarMeterState.composeNative()
            // updateText(String[]) 只吃一个参数（String[]），不是两个 String
            if (text == null) chain.proceed()
            else chain.proceed(arrayOf<Any?>(arrayOf(text.first, text.second)))
        }

        val bridge = findVisibilityBridge(clazz)
        if (bridge == null) {
            logw("未找到 \$Nest\$mupdateVisibility：系统「显示实时网速」关闭时仪表不会出现")
            return
        }
        hookExecutable(bridge) { chain ->
            if (StatusBarMeterState.active) {
                val controller = chain.args.getOrNull(0)
                if (verbose && bridgeDiagLeft > 0) {
                    bridgeDiagLeft--
                    logd("可见性桥: 控制器=#${controller?.let { System.identityHashCode(it) }}")
                }
                setBooleanField(controller, FIELD_SHOW_NETWORK_SPEED, true)
                setBooleanField(controller, FIELD_NETWORK_CONNECTED, true)
            }
            chain.proceed()
        }
    }

    /**
     * 定位 D8 合成的静态访问桥。
     * 正常名字是 `-$$Nest$mupdateVisibility(Controller, String)`；不同工具链/版本命名可能变，
     * 因此加一条「静态 + 两参 + 首参是控制器 + 名字含 updateVisibility」的兜底匹配。
     */
    private fun findVisibilityBridge(clazz: Class<*>): Method? {
        findMethod(clazz, NEST_UPDATE_VISIBILITY, arrayOf(clazz, String::class.java))?.let { return it }
        return clazz.declaredMethods.firstOrNull {
            Modifier.isStatic(it.modifiers) &&
                it.parameterCount == 2 &&
                it.parameterTypes[0] == clazz &&
                it.name.contains("updateVisibility")
        }
    }

    /** 视图链路：缓存视图、套用字体样式、拦下所有写文本的入口 */
    private fun hookView(clazz: Class<*>) {
        // 槽位必须报一个**不受系统图标名单管辖**的名字。
        //
        // `StatusBarIconControllerImpl.refreshIconGroup()` 会遍历图标容器里每个子 View
        // 调 `setBlocked(名单.contains(getSlot()))`，而 `getSlot()` 继承自 NetworkSpeedView
        // 会返回 "network_speed" —— 这个名字同时出现在 `MINI_RIGHT_BLOCK_LIST`（极简模式）
        // 和外部下发的隐藏名单里。一旦命中：setBlocked(true) → setRemove(true) →
        // 容器 onLayout 调 performRemove() → setVisibility(GONE)，之后没有任何事件会把它
        // 拉回来（removeFlag 还会让 Folme 样式整体失效），只能重启 SystemUI。
        replace(clazz, "getSlot") { chain ->
            if (MeterSlot.isSlotView(chain.thisObject)) MeterSlot.SLOT_NAME else chain.proceed()
        }

        // `setVisibleState(2, …)` 会把 mContainer（槽位里指成视图自己）设成 INVISIBLE，
        // 容器每次布局都会对我们的槽位判一次 2，槽位就一直看不见。
        replace(
            clazz,
            "setVisibleState",
            arrayOf(Int::class.javaPrimitiveType!!, Boolean::class.javaPrimitiveType!!),
        ) { chain ->
            if (MeterSlot.isSlotView(chain.thisObject)) {
                chain.proceed(arrayOf<Any?>(0, false))
            } else {
                chain.proceed()
            }
        }

        replace(clazz, "onFinishInflate") { chain ->
            val result = chain.proceed()
            try {
                (chain.thisObject as? View)?.let { onViewReady(it) }
            } catch (t: Throwable) {
                loge("视图初始化处理失败", t)
            }
            result
        }

        replace(clazz, "setNetworkSpeed", arrayOf(String::class.java, String::class.java)) { chain ->
            // 原生往哪个视图推文本，就把哪个视图补进登记表。
            // 状态栏那个实例通常在模块加载之前就 inflate 完了，onFinishInflate 拦不到它，
            // 只有这里能兜住——否则它会一直冻在旧文本上，而且永远不会被定时器刷新。
            val view = chain.thisObject as? View
            // 我们自己造的槽位视图也继承了 NetworkSpeedView，原生推文本时会推到它身上。
            // 直接放行会让原生格式（带尾空格、单行）覆盖掉仪表文本，所以这里必须拦掉。
            if (MeterSlot.isSlotView(view)) return@replace null
            if (view != null) {
                StatusBarMeterState.addView(view)
                dumpChain(view)
            }
            val text = StatusBarMeterState.composeNative()
            if (text == null || view == null) {
                chain.proceed()
            } else {
                // 不 proceed：原生体会把两个参数存进 mNetworkSpeedNumber / mNetworkSpeedUnit，
                // 随后 updateNetworkSpeed$1() 就拿它们把文本覆盖回去。
                writeText(view, text)
                null
            }
        }

        // 原生真正写文本的地方。updateVisibility() 每次控制器刷新都会调它，
        // 用 mNetworkSpeedNumber / mNetworkSpeedUnit 把两个框重写成「数字 + 单位」单行形态——
        // 定时器刚写好的两行会在同一秒内被覆盖掉（实测屏幕上永远只有数字框那一行）。
        // 这里整个换掉，改成写组装结果。
        findMethod(clazz, METHOD_UPDATE_SPEED_TEXT)?.let { method ->
            hookExecutable(method) { chain ->
                val view = chain.thisObject as? View
                if (MeterSlot.isSlotView(view)) return@hookExecutable null
                val text = StatusBarMeterState.composeNative()
                if (view == null || text == null) chain.proceed() else {
                    writeText(view, text)
                    null
                }
            }
        }

        // 原生这里会把 textAppearance 与 ±4.6/3.8dp 的错位重设回原生值，跑完再套一遍样式
        findMethod(clazz, METHOD_UPDATE_RESOURCES)?.let { method ->
            hookExecutable(method) { chain ->
                val result = chain.proceed()
                applyStyle(chain.thisObject)
                result
            }
        }

        for (name in STYLE_REFRESH_METHODS) {
            replace(clazz, name) { chain ->
                val result = chain.proceed()
                applyStyle(chain.thisObject)
                result
            }
        }
    }

    private fun onViewReady(view: View) {
        StatusBarMeterState.addView(view)
        if (StatusBarMeterState.reader == null) StatusBarMeterState.reader = MeterReader(view.context)
        applyStyle(view)
        dumpView(view)
        dumpChain(view)
        startTicker()
    }

    /**
     * 刷新独立的仪表槽位。
     *
     * 槽位视图会在 `IconManager.destroy()`（启动时必然触发一次）里被连带清空，
     * 所以每次刷新都要确认它还在容器里，不在就重新挂上去。
     *
     * @param anchor 原生网速视图，用来定位容器、同步主题色与字号
     */
    private fun refreshSlot(anchor: View?) {
        if (!StatusBarMeterState.hasSeparate) {
            // 仪表关了 → 把槽位摘掉，别在状态栏留一块空白
            MeterSlot.setHasContent(false)
            MeterSlot.detach()
            return
        }
        // 间距由仪表自己的配置决定：左空隙 = 与左侧网速的距离，右空隙 = 与电池的距离。
        // 再叠加「左/右外边距」—— 槽位用不了 layoutParams margin（容器的 onLayout 不读它，
        // 只认子 View 的 padding），所以两者合并成一个 padding 值，
        // 否则那两个设置项对仪表完全没有作用。
        val slotContributor = StatusBarMeterState.separateContributor()
        MeterSlot.marginStartDp =
            StatusBarMeterState.meterGapLeftDp + (slotContributor?.leftMarginDp ?: 0)
        MeterSlot.marginEndDp =
            StatusBarMeterState.meterGapRightDp + (slotContributor?.rightMarginDp ?: 0)

        // 文本先算：内容为空时把槽位整个摘掉，不能留一个空视图挂在容器里。
        // 空视图照样会被容器测量，而 NetworkSpeedView.getNetworkSpeedWidth() 在
        // 「宽度 == padding 之和」时返回 mEmptyWidth（原生空文本 "0.00 "/"KB/s " 的宽度），
        // 于是状态栏上留下一段看得见的空白 —— 「仅充电时显示」没插电就是这个状态。
        val text = StatusBarMeterState.composeSlot()
        if (text == null) {
            if (slotDiagLeft > 0) {
                slotDiagLeft--
                logw("仪表文本为空: reader=" + (StatusBarMeterState.reader != null))
            }
            return
        }
        if (text.isBlank()) {
            MeterSlot.setHasContent(false)
            MeterSlot.detach()
            return
        }
        // 记下「现在该显示」，容器重建时（MeterSlot.reattachIfMissing）据此补挂
        MeterSlot.setHasContent(true)

        // anchor 是原生网速视图，用来定位容器。但它可能被超级岛 / 状态栏重建清空，
        // 所以 anchor 为空时退回到「上次记下的容器」继续工作，别让仪表跟着停摆。
        //
        // ⚠️ 只看 anchor 非空是不够的：视图还在登记表里、但**已经从窗口上摘下来**时，
        // `anchor.parent` 是 null，`MeterSlot.ensure()` 会在第一步直接返回 false
        // （真机日志里那两条「挂载失败: anchor=true 容器=true 已有视图=true」就是这个原因）。
        // 因此必须连 parent 一起判断，拿不到父容器就退回兜底路径。
        val anchorContainer = anchor?.parent as? ViewGroup
        val attached = if (anchor != null && anchorContainer != null) {
            MeterSlot.ensure(anchor)
        } else {
            MeterSlot.ensureIn(MeterSlot.liveContainer())
        }
        if (!attached) {
            if (slotDiagLeft > 0) {
                slotDiagLeft--
                logw(
                    "仪表槽位挂载失败: anchor=" + (anchor != null) +
                        " anchor父容器=" + (anchorContainer != null) +
                        " 兜底容器=" + (MeterSlot.liveContainer() != null) +
                        " 已有视图=" + (MeterSlot.viewForLog() != null),
                )
            }
            return
        }
        // 低频心跳：确认槽位仍然挂在容器上（每 60 次刷新打一条，排查时够用又不刷屏）
        if (verbose) {
            if (++slotHeartbeat % 60 == 0) {
                val v = MeterSlot.viewForLog()
                logd(
                    "槽位心跳: 文本=[" + text.replace("\n", "/") + "] " +
                        "附着=" + (v?.isAttachedToWindow ?: false) +
                        " 可见=" + (v?.isShown ?: false) +
                        " 宽=" + (v?.width ?: -1) +
                        " 高=" + MeterSlot.heightForLog() +
                        " 行数=" + MeterSlot.maxLinesForLog() +
                        " 单行=" + MeterSlot.singleLineForLog() +
                        " 位移Y=" + MeterSlot.translationYForLog() +
                        " 下标=" + ((v?.parent as? ViewGroup)?.indexOfChild(v) ?: -1),
                )
            }
        }
        val contributor = StatusBarMeterState.separateContributor()
        MeterSlot.write(
            text = text,
            anchor = anchor,
            fontSizeSp = contributor?.fontSizeSp ?: 0,
            fontStyle = contributor?.fontStyle ?: StatusBarMeterState.FONT_DEFAULT,
            align = contributor?.align ?: StatusBarMeterState.ALIGN_NATIVE,
            // 槽位是独立视图，固定宽度 / 垂直偏移得单独传下去 —— applyStyle 对槽位是提前 return 的
            fixedWidthDp = contributor?.fixedWidthDp ?: 0,
            verticalOffsetDp = contributor?.verticalOffsetDp ?: 0,
        )
        if (verbose && slotDiagLeft > 0) {
            slotDiagLeft--
            logd("仪表槽位已写入: [" + text + "]")
        }
    }

    /**
     * 视图来源链（每个视图一次）。
     *
     * 屏幕上出现过**两块并排的仪表**，而登记表里有 8 个视图、父容器都叫
     * `MiuiStatusIconContainer`——只看父类名分不清哪个在状态栏、哪个在息屏 / 下拉栏 /
     * 锁屏。往上打 6 层容器名 + id，再带上 `isShown`，就能定位重复来自哪一支。
     */
    private fun dumpChain(view: View) {
        if (!verbose) return
        if (!chainDumped.add(System.identityHashCode(view))) return
        try {
            val sb = StringBuilder("视图来源: #").append(System.identityHashCode(view))
            sb.append(" 附着=").append(view.isAttachedToWindow).append(" 显示=").append(view.isShown)
            var node: ViewParent? = view.parent
            var depth = 0
            while (node != null && depth < 6) {
                sb.append(" ← ").append(node.javaClass.simpleName)
                if (node is View) sb.append("(").append(resId(node)).append(")")
                node = node.parent
                depth++
            }
            logd(sb.toString())
        } catch (t: Throwable) {
            logw("视图来源诊断失败：${t.message}")
        }
    }

    private fun startTicker() {
        if (handler != null) return
        val h = Handler(Looper.getMainLooper())
        handler = h
        h.post(tick)
    }

    /**
     * 直接写两个文本框。
     *
     * **不走原生 `setNetworkSpeed`**：那条路开头就有 `if (!mVisibleByController || mBlocked) return`，
     * 视图没被原生判为可见时写入会被静默吞掉（`callMethod` 连异常都吞，日志里什么都不留）。
     * 定时器自己写文本没有这层守卫，也不受原生推送节奏影响。
     */
    private fun writeText(view: View, text: Pair<String, String>) {
        val number = getField(view, FIELD_NUMBER_TEXT) as? TextView
        val unit = getField(view, FIELD_UNIT_TEXT) as? TextView
        if (number == null || unit == null) {
            if (writeDiagLeft > 0) {
                writeDiagLeft--
                logw("写入失败: id=${resId(view)} 数字框=${number != null} 单位框=${unit != null}")
            }
            return
        }
        val dual = StatusBarMeterState.nativeContributor()?.layout == StatusBarMeterState.LAYOUT_DUAL
        applyLayout(view, dual)
        // 左右双列：左列写数字框、右列写单位框。容器已被 applyLayout 换成横排 LinearLayout，
        // 所以单位框现在真的画得出来（原生 FrameLayout 里它被 wrap_content 裁掉）。
        // 单行时右列留空、单位框直接 GONE。
        val left = text.first
        val right = text.second
        if (number.text?.toString() != left) number.text = left
        if (right.isEmpty()) {
            if (unit.text.isNotEmpty()) unit.text = ""
            if (unit.visibility != View.GONE) unit.visibility = View.GONE
        } else {
            if (unit.text?.toString() != right) unit.text = right
            if (unit.visibility != View.VISIBLE) unit.visibility = View.VISIBLE
        }
        if (verbose && writeDiagLeft > 0) {
            writeDiagLeft--
            logd(
                "写入回读: #${System.identityHashCode(view)} id=${resId(view)} vis=${view.visibility}" +
                    " shown=${view.isShown} 父=${view.parent?.javaClass?.simpleName}" +
                    " 列=${if (dual) 2 else 1} 左[${number.text}] 右[${unit.text}]",
            )
        }
        // 首次写入时视图一定已 attach，此时打来源链才有内容
        dumpChain(view)
    }

    /**
     * 只在定时器里跑的结构调整：空隙 + 靠右。
     *
     * 网速这个视图里只剩自己（仪表已搬去独立槽位），所以整块左边距取网速的左空隙、
     * 右边距取右空隙，不再有「两列间距」。
     *
     * **承载视图必须保持 `WRAP_CONTENT`**：原生 XML 和 `IconManager.onCreateLayoutParams` 给的都是 wrap。
     * `MiuiStatusIconContainer.onLayout` 用 `x = 右内容边 - getNetworkSpeedWidth()` 摆放子视图，而
     * `getNetworkSpeedWidth()` 有内容时直接返回 `getWidth()`。一旦撑成 `MATCH_PARENT`，视图先被摆到
     * 容器左边界、再被重新测量摆回右侧 —— 这就是「靠右侧闪烁」；同时内容左对齐会把右边空出一大片，
     * 就是「右侧空隙太大」。空隙改用视图自身的 `paddingStart` / `paddingEnd` 表达，视图跟着内容走。
     *
     * **不放进 `writeText`**：那条路会被原生的 `setNetworkSpeed` / `updateNetworkSpeed$1`
     * 从布局过程中调进来，在那里改 `layoutParams` / `padding` 等于在布局期 `requestLayout`。
     * 定时器是 `Handler` 投递的，跑在两帧之间，安全。
     */
    private fun applyStructure(view: View) {
        if (!view.isShown) return
        val density = view.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        // 左空隙：与左侧通知图标之间的距离；右空隙：与右侧相邻图标之间的距离。
        // 这里只作用于**网速的原生视图**（仪表槽位不走这条路），所以两侧都取网速自己的配置，
        // 不能读 meterGap* —— 那是仪表槽位的间距。
        val padLeft = dp(StatusBarMeterState.speedGapLeftDp)
        val padRight = dp(StatusBarMeterState.speedGapRightDp)
        if (view.paddingLeft != padLeft || view.paddingRight != padRight) {
            view.setPadding(padLeft, view.paddingTop, padRight, view.paddingBottom)
        }

        val params = view.layoutParams ?: return
        if (params.width != ViewGroup.LayoutParams.WRAP_CONTENT) {
            params.width = ViewGroup.LayoutParams.WRAP_CONTENT
            (params as? LinearLayout.LayoutParams)?.weight = 0f
            view.layoutParams = params
            if (verbose) log("承载视图归位: width=WRAP_CONTENT")
        }
    }

    /**
     * 定时刷新里补一次「配置变了就重套样式」。
     *
     * 原生网速视图的字号 / 字重 / 对齐只在三种时机被套用：视图创建（[onViewReady]）、
     * 系统改字号或主题（[STYLE_REFRESH_METHODS]）、原生 `updateResources` 之后。
     * 用户在设置里改字号时这几种都不会发生 —— 这就是「网速字号要重启 SystemUI 才生效」的原因。
     * 功耗仪表没这个问题：它走独立槽位，每秒刷新都会重新写一次字号。
     *
     * 只在指纹变化时才套，不能无条件每秒调用：`setTextSize` / `layoutParams` / `translationY`
     * 每一步都会触发 requestLayout，每秒来一遍等于持续让状态栏重排。
     */
    private fun styleChanged(): Boolean {
        val primary = StatusBarMeterState.nativeContributor() ?: return false
        return styleSignatureOf(primary) != styleSignature
    }

    /** 样式配置的指纹；[applyStyle] 套完会记下它，供 [applyStyleIfChanged] 比对 */
    private fun styleSignatureOf(contributor: StatusBarMeterState.Contributor): String =
        contributor.fontSizeSp.toString() + "," +
            contributor.fontStyle + "," +
            contributor.align + "," +
            contributor.fixedWidthDp + "," +
            contributor.leftMarginDp + "," +
            contributor.rightMarginDp + "," +
            contributor.verticalOffsetDp + "," +
            contributor.layout

    /**
     * 字号 / 字重 / 对齐 / 固定宽度 / 边距 / 垂直偏移。
     *
     * 除字号外**全部以「0 或默认值 = 不干预」为准**——原生视图的边距、宽度是系统
     * 状态栏布局给的，参数没设就不该去覆盖它。
     * 系统更新文字外观（字体缩放、主题切换）后由 [STYLE_REFRESH_METHODS] 重新套一遍。
     */
    private fun applyStyle(target: Any?) {
        val view = target as? View ?: return

        // 槽位视图走独立通道：只改字号/字重/对齐/盒子尺寸，绝不碰 maxLines 与容器结构。
        // 它和原生网速视图是同一套类，但排布模型完全不同（单 TextView + \n 双行
        // vs 两个文本框各限 1 行），混用同一套 applyStyle 会把温度那行裁掉。
        if (MeterSlot.isSlotView(view)) {
            val contributor = StatusBarMeterState.separateContributor()
            MeterSlot.applyTextStyle(
                fontSizeSp = contributor?.fontSizeSp ?: 0,
                fontStyle = contributor?.fontStyle ?: StatusBarMeterState.FONT_DEFAULT,
                align = contributor?.align ?: StatusBarMeterState.ALIGN_NATIVE,
                fixedWidthDp = contributor?.fixedWidthDp ?: 0,
                verticalOffsetDp = contributor?.verticalOffsetDp ?: 0,
            )
            MeterSlot.repairIfBroken()
            return
        }

        try {
            val number = getField(view, FIELD_NUMBER_TEXT) as? TextView ?: return
            val unit = getField(view, FIELD_UNIT_TEXT) as? TextView ?: return
            if (numberDefaultPx <= 0f) numberDefaultPx = number.textSize
            if (unitDefaultPx <= 0f) unitDefaultPx = unit.textSize
            if (numberDefaultTypeface == null) numberDefaultTypeface = number.typeface
            if (unitDefaultTypeface == null) unitDefaultTypeface = unit.typeface

            val primary = StatusBarMeterState.nativeContributor()

            // 字号：0 = 跟随系统（还原首次记下的原生 px）
            val sp = primary?.fontSizeSp ?: 0
            if (sp > 0) {
                number.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp.toFloat())
                unit.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp.toFloat())
            } else {
                number.setTextSize(TypedValue.COMPLEX_UNIT_PX, numberDefaultPx)
                unit.setTextSize(TypedValue.COMPLEX_UNIT_PX, unitDefaultPx)
            }

            // 字重：细体 / 粗体 / 跟随系统（加粗只有 font_style 一个入口）
            val style = primary?.fontStyle ?: StatusBarMeterState.FONT_DEFAULT
            val bold = style == StatusBarMeterState.FONT_BOLD
            applyTypeface(number, numberDefaultTypeface, style, bold)
            applyTypeface(unit, unitDefaultTypeface, style, bold)

            // 水平对齐：1 = 保持原生（不碰 gravity）
            when (primary?.align ?: StatusBarMeterState.ALIGN_NATIVE) {
                StatusBarMeterState.ALIGN_LEFT -> {
                    number.gravity = Gravity.START
                    unit.gravity = Gravity.START
                }

                StatusBarMeterState.ALIGN_CENTER -> {
                    number.gravity = Gravity.CENTER
                    unit.gravity = Gravity.CENTER
                }

                StatusBarMeterState.ALIGN_RIGHT -> {
                    number.gravity = Gravity.END
                    unit.gravity = Gravity.END
                }

                else -> Unit
            }

            // 固定宽度（0 = 不干预）
            val widthDp = primary?.fixedWidthDp ?: 0
            if (widthDp > 0) view.minimumWidth = view.dp(widthDp)

            // 左右边距（0 = 保持原生）
            val leftDp = primary?.leftMarginDp ?: 0
            val rightDp = primary?.rightMarginDp ?: 0
            if (leftDp > 0 || rightDp > 0) {
                (view.layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
                    if (leftDp > 0) params.leftMargin = view.dp(leftDp)
                    if (rightDp > 0) params.rightMargin = view.dp(rightDp)
                    view.layoutParams = params
                }
            }

            // 垂直偏移：参数为「正值下移」，translationY 正方向向下，故取负
            view.translationY = -view.dp(primary?.verticalOffsetDp ?: 0).toFloat()

            // 单行 / 双行的实际排布
            applyLayout(view, primary?.layout == StatusBarMeterState.LAYOUT_DUAL)

            // 套完就记账：定时刷新靠它判断用户是不是改了设置（见 applyStyleIfChanged）
            if (primary != null) styleSignature = styleSignatureOf(primary)
        } catch (t: Throwable) {
            logw("应用字体样式失败：${t.message}")
        }
    }

    /**
     * 单行 / 左右双列的实际排布。
     *
     * 原生容器 `network_speed_container` 是 **FrameLayout**，两个文本框都 `gravity=CENTER`
     * 叠在同一位置，靠数字框 -4.6dp / 单位框 +3.8dp 的 `translationY` 错位凑出上下两行；
     * 容器 `wrap_content` 高、`clipChildren=true`，所以单位框贴在容器下沿，字号一放大就被裁。
     * 试过 BOTTOM gravity、错位归零、容器撑 MATCH_PARENT、`clipChildren=false`——**都不画**。
     *
     * 左右并排在这个结构里做不到：两个框居中叠放，平移出去立刻被 wrap_content 的容器裁掉。
     * 所以先把容器换成横排 `LinearLayout`（[ensureRow]），两个文本框才是真的左右相邻，
     * 各自的宽度由内容撑开，不再有裁剪问题。
     *
     * 之后只做：错位归零、按列数配换行能力、列内左对齐（多行才对齐成栅格）、
     * 单行时把右列 GONE。
     */
    private fun applyLayout(view: View, dual: Boolean) {
        // 槽位视图有自己的排布（单 TextView + \n 双行），**不能**套用原生视图的
        // 「拆成两个框、各限 1 行」规则。详见 MeterSlot.applyTextStyle 的注释：
        // 那条规则会把槽位的 maxLines 从 2 改成 1，温度那行被裁掉，但字符串还在，
        // 表现为「日志里有温度、屏幕上没有」。
        if (MeterSlot.isSlotView(view)) return

        val number = getField(view, FIELD_NUMBER_TEXT) as? TextView ?: return
        val unit = getField(view, FIELD_UNIT_TEXT) as? TextView ?: return

        // 双行 = 上下堆叠（数字框在上、单位框在下）；单行 = 单位框 GONE，只剩数字框一行
        ensureContainer(view, number, unit)

        if (number.translationX != 0f) number.translationX = 0f
        if (number.translationY != 0f) number.translationY = 0f
        if (unit.translationX != 0f) unit.translationX = 0f
        if (unit.translationY != 0f) unit.translationY = 0f

        // 每个文本框只承载一段文本，各限 1 行：
        // 双行时「上传」写在数字框、「下载」写在单位框，两个框上下相邻，自然成为两行。
        //
        // 必须判后再写：`setSingleLine(false)` 内部会把 maxLines 掀到 MAX_VALUE 并 requestLayout，
        // 紧接着再把 maxLines 写回 1 又是一次 requestLayout。无条件调用的结果是**每秒两次**
        // 整帧重排（一路冒泡到 NotificationShadeWindowView → scheduleVsync），文本没变也照跑。
        if (number.isSingleLine) number.isSingleLine = false
        if (number.maxLines != 1) number.maxLines = 1
        if (unit.isSingleLine) unit.isSingleLine = false
        if (unit.maxLines != 1) unit.maxLines = 1

        // 上下两行对不齐会很难看，统一靠左（双行时上下行对齐成栅格）
        number.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        unit.gravity = Gravity.START or Gravity.CENTER_VERTICAL

        val target = if (dual) View.VISIBLE else View.GONE
        if (unit.visibility != target) unit.visibility = target

        // 容器别裁：字号放大后文本可能超出容器高度
        val container = number.parent as? ViewGroup
        if (container != null && container.clipChildren) container.clipChildren = false
    }

    /**
     * 把原生 `FrameLayout network_speed_container` 换成竖排 `LinearLayout`，两个文本框上下堆叠。
     *
     * ## 为什么必须换容器类型
     * 原生容器是 **FrameLayout**，两个文本框都 `gravity=CENTER` 叠在同一位置，靠数字框 -4.6dp /
     * 单位框 +3.8dp 的 `translationY` 错位凑出上下两行；容器 `wrap_content` 高、`clipChildren=true`，
     * 所以单位框贴在容器下沿，字号一放大就被裁。试过 BOTTOM gravity、错位归零、容器撑
     * MATCH_PARENT、`clipChildren=false` —— **都不画**。换掉容器类型才是可靠做法。
     *
     * ## 为什么固定竖排
     * 这里原本是横排，目的是让「网速占左列、仪表占右列」。仪表改用独立槽位后，
     * 网速这个视图里只剩自己，不再需要左右并排；而「双行」要的是**上下两行**，
     * 所以容器固定为 `VERTICAL`：数字框一行、单位框一行。单行时单位框直接 GONE。
     *
     * 幂等：两个 TextView 本身不重建，只换父容器，所以 `mNetworkSpeedNumberText` /
     * `mNetworkSpeedUnitText` 的字段引用一直有效，原生 `updateResources$15()` 的
     * `findViewById` 也照旧能找到。
     */
    private fun ensureContainer(view: View, number: TextView, unit: TextView): LinearLayout? {
        val container = number.parent as? ViewGroup ?: return null
        // 文本框直接挂在 NetworkSpeedView 下（代码构造的那批实例，没有 resId）：
        // 没有中间容器可换，就把 NetworkSpeedView 本身当排布容器。
        if (container === view) {
            val row = view as? LinearLayout ?: return null
            row.orientation = LinearLayout.VERTICAL
            row.gravity = Gravity.CENTER_VERTICAL
            if (row.getTag(ROW_TAG) == null) {
                row.setTag(ROW_TAG, java.lang.Boolean.TRUE)
                if (number.parent === row) row.removeView(number)
                if (unit.parent === row) row.removeView(unit)
                row.addView(number, wrapLp())
                row.addView(unit, wrapLp())
            }
            return row
        }
        if (container is LinearLayout &&
            container.orientation == LinearLayout.VERTICAL &&
            container.childCount == 2
        ) {
            return container
        }
        val root = view as? ViewGroup ?: return null
        val index = root.indexOfChild(container)
        if (index < 0) return null
        return try {
            val params = container.layoutParams
            val row = LinearLayout(view.context)
            row.orientation = LinearLayout.VERTICAL
            row.gravity = Gravity.CENTER_VERTICAL

            container.removeView(number)
            container.removeView(unit)

            row.addView(number, wrapLp())
            row.addView(unit, wrapLp())

            root.removeViewAt(index)
            root.addView(row, index, params)
            if (verbose) logd("容器改为竖排: ${container.javaClass.simpleName} → LinearLayout(VERTICAL)")
            row
        } catch (t: Throwable) {
            logw("容器改竖排失败：${t.message}")
            null
        }
    }

    /** 两个文本框自己的布局参数：都由内容撑开 */
    private fun wrapLp() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    )

    /**
     * 屏幕上只留一个承载视图。
     *
     * 原生 `NetworkSpeedView` 会 inflate 出多个实例（实测 4 个）。可见性桥把控制器的
     * `mShowNetworkSpeed` 钉成 true 之后，状态栏那个容器里会同时露出两个——屏幕上就是
     * 两块网速并排。凡是同时「已附着 + 可见」的实例，只留一个，其余处理掉。
     *
     * 留哪一个：优先留单位框有内容的那个（原生控制器真正在推的那个）；都为空时留最后注册的。
     *
     * **带资源 id 的那支（XML 膨胀出来的副本）直接 `removeView` 摘掉，不是 GONE。**
     * 原生控制器每次刷新都会把它重新点亮，只 GONE 的话屏幕右侧会一闪一闪；
     * 从父容器摘掉之后它就再也点不亮，而且它只是一份副本，摘掉没有副作用。
     * 代码 `new` 出来的那支（`id == NO_ID`）是真正在用的，只做 GONE 兜底。
     */
    private fun collapseDuplicates(views: List<View>) {
        val shown = views.filter { it.isAttachedToWindow && it.isShown }
        if (shown.size < 2) return
        val keep = shown.lastOrNull { unitHasText(it) } ?: shown.last()
        for (view in shown) {
            if (view === keep) continue
            val parent = view.parent as? ViewGroup
            if (view.id != View.NO_ID && parent != null) {
                parent.removeView(view)
                if (verbose) logd("摘掉重复视图: #${System.identityHashCode(view)} 保留 #${System.identityHashCode(keep)}")
            } else if (view.visibility != View.GONE) {
                view.visibility = View.GONE
                if (verbose) logd("隐藏重复视图: #${System.identityHashCode(view)} 保留 #${System.identityHashCode(keep)}")
            }
        }
    }

    private fun unitHasText(view: View): Boolean =
        ((getField(view, FIELD_UNIT_TEXT) as? TextView)?.text?.isNotEmpty() == true)

    /** 一次性视图结构诊断：搞清原生到底怎么摆这两个文本框、一共几个实例 */
    private fun dumpView(view: View) {
        if (!verbose) return
        if (!dumpedViews.add(System.identityHashCode(view))) return
        try {
            val number = getField(view, FIELD_NUMBER_TEXT) as? TextView ?: return
            val unit = getField(view, FIELD_UNIT_TEXT) as? TextView ?: return
            val parent = number.parent
            val sb = StringBuilder()
            sb.append("视图诊断: 视图=").append(view.javaClass.simpleName)
                .append(" #").append(System.identityHashCode(view))
                .append(" id=").append(resId(view))
                .append(" 父容器=").append(parent?.javaClass?.simpleName)
                .append("#").append(parent?.let { System.identityHashCode(it) })
                .append(" 子数=").append((parent as? ViewGroup)?.childCount)
            if (parent is LinearLayout) sb.append("(orientation=").append(parent.orientation).append(")")
            sb.append(" shown=").append(view.isShown)
                .append(" vis=").append(view.visibility)
                .append(" 视图宽=").append(view.width)
                .append(" lp宽=").append(view.layoutParams?.width)
                .append(" weight=").append((view.layoutParams as? LinearLayout.LayoutParams)?.weight)
                .append(" 父宽=").append((view.parent as? View)?.width)
                .append(" 数字框[").append(number.text).append("] size=").append(number.textSize)
                .append(" ty=").append(number.translationY)
                .append(" lp=").append(gravityOf(number))
            sb.append(" 单位框[").append(unit.text).append("] size=").append(unit.textSize)
                .append(" ty=").append(unit.translationY)
                .append(" lp=").append(gravityOf(unit))
            sb.append(" 视图总数=").append(StatusBarMeterState.liveViews().size)
            logd(sb.toString())
        } catch (t: Throwable) {
            logw("视图诊断失败：${t.message}")
        }
    }

    private fun resId(view: View): String = try {
        if (view.id == View.NO_ID) "-" else view.resources.getResourceEntryName(view.id)
    } catch (_: Throwable) {
        "?"
    }

    private fun gravityOf(child: View): Int =
        (child.layoutParams as? FrameLayout.LayoutParams)?.gravity ?: -1

    /** 细体走 `sans-serif-light`，粗体在原生字体上加粗，其余还原首次记下的原生字体 */
    private fun applyTypeface(text: TextView, fallback: Typeface?, style: Int, bold: Boolean) {
        val light = style == StatusBarMeterState.FONT_LIGHT
        text.typeface = when {
            light -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            bold -> Typeface.create(fallback, Typeface.BOLD)
            else -> fallback
        }
        text.paint.isFakeBoldText = bold && !light
    }

    private fun View.dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private companion object {

        const val CLS_CONTROLLER = "com.android.systemui.statusbar.policy.NetworkSpeedController"
        const val CLS_VIEW = "com.android.systemui.statusbar.views.NetworkSpeedView"
        const val CLS_CONTAINER = "com.android.systemui.statusbar.views.MiuiStatusIconContainer"

        /** 图标状态的基类，`animateTo` / `applyToView` 是唯一把状态写到视图上的出口 */
        const val CLS_FOLME_STATE = "com.android.systemui.statusbar.anim.MiuiStatusBarFolmeViewState"

        val FOLME_WRITE_METHODS = arrayOf("animateTo", "applyToView")

        /** D8 合成的静态访问桥，dex 中的真实名字（Java 里非法，故 jadx 会改名） */
        const val NEST_UPDATE_VISIBILITY = "-\$\$Nest\$mupdateVisibility"

        /** 原生唯一写文本的方法，`updateVisibility()` 每次刷新都调它 */
        const val METHOD_UPDATE_SPEED_TEXT = "updateNetworkSpeed\$1"

        /** 原生重设 textAppearance 与上下错位的方法 */
        const val METHOD_UPDATE_RESOURCES = "updateResources\$15"

        const val FIELD_SHOW_NETWORK_SPEED = "mShowNetworkSpeed"
        const val FIELD_NETWORK_CONNECTED = "mNetworkConnected"
        const val FIELD_NUMBER_TEXT = "mNetworkSpeedNumberText"
        const val FIELD_UNIT_TEXT = "mNetworkSpeedUnitText"

        /** 标记「NetworkSpeedView 本身已重排成竖排行」，避免每帧重排 */
        private const val ROW_TAG = 0x7F0F0001

        val STYLE_REFRESH_METHODS = arrayOf("onDensityOrFontScaleChanged", "onMiuiThemeChanged")
    }
}
