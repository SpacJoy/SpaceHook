package top.spacejoy.spacehook.libhook.rules.systemui.meter

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.lang.ref.WeakReference

/**
 * 仪表专用槽位：一个**独立于原生网速视图**的显示载体。
 *
 * ## 为什么要自己造一个视图
 * 原生状态栏只有 `network_speed` 一个位置承载网速。功耗仪表和网速原本都写进
 * 那**同一个** NetworkSpeedView，而超级岛的遮挡是**逐个 View** 判定的 ——
 * 所以那一个 View 被挤掉时，两个指标会一起消失。分成两个 View 才能各自独立。
 *
 * ## 为什么复用 NetworkSpeedView 类
 * `MiuiStatusIconContainer.onMeasure()` 会把每个子 View **直接强转**成
 * `StatusIconDisplayable`（没有判空），插入的 View 必须实现该接口，否则状态栏直接崩。
 * 而 libhook 编译期没有系统界面的类，没法写 `class X : StatusIconDisplayable`。
 * NetworkSpeedView 本身就是 `LinearLayout + StatusIconDisplayable`，反射 new 一个最省事。
 *
 * ## 插入位置：永远追加到末尾
 * `IconManager.onRemoveIcon(i)` / `onSetIcon(i, ...)` 都是**按索引**操作子 View，
 * 索引由 `StatusBarIconList.getViewIndex()` 算出、只统计图标槽位，不知道我们多塞了一个。
 * 插在中间会让它删错/强转错对象（后者直接 ClassCastException 崩状态栏）。
 * **追加到末尾时所有原生图标的索引都不受影响**，这是用「位置靠外」换「绝不崩溃」。
 */
internal object MeterSlot {

    private var slotView: View? = null
    private var textView: TextView? = null
    private var dummyUnit: TextView? = null
    private var containerRef: WeakReference<ViewGroup>? = null

    /**
     * 上一次刷新时有没有内容。
     *
     * 容器重建（`IconManager.destroy()` → `removeAllViews()`）后要把槽位补挂回去，
     * 但「因为没内容而摘掉」的情况（仅充电时没插电）不能补挂，否则旧文本会复活。
     */
    @Volatile
    private var hasContent = false

    /** 记录「当前该不该显示」，由刷新链路每次写入 */
    fun setHasContent(value: Boolean) {
        hasContent = value
    }

    /** 这个对象是不是我们造的槽位视图（Hook 里靠它跳过自己的视图） */
    fun isSlotView(target: Any?): Boolean = target != null && target === slotView

    /**
     * 已记录的容器（弱引用）。
     *
     * 网速视图可能被超级岛 / 状态栏重建清空，这时拿不到 anchor，
     * 但容器通常还在，靠这个兜底继续刷新仪表。
     */
    fun liveContainer(): ViewGroup? = containerRef?.get()?.takeIf { it.isAttachedToWindow }

    /** 是否已经成功挂上 */
    val attached: Boolean
        get() = slotView?.parent != null

    /** 诊断用：拿槽位视图本身 */
    fun viewForLog(): View? = slotView

    /**
     * 确保槽位视图存在并挂在容器末尾。
     *
     * @param anchor 原生 NetworkSpeedView（用来拿容器、取主题颜色）。
     *   它的 parent 就是 `MiuiStatusIconContainer`。
     * @return true 表示视图已就位
     */
    fun ensure(anchor: View): Boolean {
        val container = anchor.parent as? ViewGroup ?: return false
        containerRef = WeakReference(container)
        var view = slotView
        if (view == null) {
            view = create(anchor) ?: return false
            slotView = view
        }
        return attachTo(container, view)
    }

    /**
     * 兜底挂载：只知道容器、拿不到 anchor 时用。
     *
     * 网速视图被清空（超级岛占位、状态栏重建）后 anchor 会消失，
     * 但容器通常还在，靠它继续刷新仪表，避免仪表跟着停摆。
     */
    fun ensureIn(container: ViewGroup?): Boolean {
        if (container == null) return false
        containerRef = WeakReference(container)
        var view = slotView
        if (view == null) {
            // 没 anchor 就拿容器自己当锚点：构造只需要一个 Context
            view = create(container) ?: return false
            slotView = view
        }
        return attachTo(container, view)
    }

    /**
     * 容器布局完了，但槽位不在这一份里 —— 需要立刻重新挂一次。
     *
     * 解锁、下拉再收起控制中心都会让状态栏重建：要么 `IconManager.destroy()` 的
     * `removeAllViews()` 把子视图清空，要么整块 `MiuiPhoneStatusBarView` 换成新实例
     * （连容器都换新）。两种情况槽位都会掉出来，而定时刷新最长要 1 秒才轮到，
     * 用户看到的就是「网速先回来、一秒后仪表才冒出来」。
     *
     * 判断条件刻意不看容器身份：之前那版比对「是不是上次记下的那个容器」，重建后
     * 容器换新实例，比对不上就整条失效了（这正是它没起作用的原因）。
     * 现在只看**槽位自己还在不在一个正在显示的容器里**：
     * 还在能看见的地方就不该动它（控制中心、息屏的容器布局时不该把槽位抢走）；
     * 掉出来了、或者留在已经不可见的旧容器上，就说明该重新挂了。
     */
    fun missingFrom(container: ViewGroup): Boolean {
        if (!hasContent) return false
        val view = slotView ?: return false
        if (view.parent === container) return false
        val parent = view.parent as? View
        return parent == null || !parent.isShown
    }

    /**
     * 直接挂回容器，不经过刷新链路。
     *
     * 补挂只需要「视图回到容器末尾」这一步：文本还在槽位自己的 TextView 里，
     * 数据也由下一次 tick 继续刷新。走 [refreshSlot] 还得先找 anchor、重算文本、
     * 判空，任何一步不满足就整条断掉 —— 那正是补挂迟迟不生效的隐患。
     *
     * @return true 表示这次真的挂上去了
     */
    fun forceAttachTo(container: ViewGroup): Boolean {
        val view = slotView ?: return false
        if (view.parent === container) return false
        return attachTo(container, view)
    }

    /** 把视图挂到容器末尾；已挂则直接返回 true */
    private fun attachTo(container: ViewGroup, view: View): Boolean {        // 已经挂在这个容器里就不用动
        if (view.parent === container) return true

        // 被摘掉过（IconManager.destroy() 会 removeAllViews）→ 先脱离旧父容器
        (view.parent as? ViewGroup)?.removeView(view)

        // 两侧留白用**视图自身的 padding** 表达（见 applyBox），markers 不放 layoutParams：
        // 容器 onLayout 按「子 View 宽度 + padding」累加 translationX 来摆位置，
        // 它会读 getPaddingStart()/getPaddingEnd()；而 margin 在它的坐标系里完全不被考虑。
        // padding 是 View 自身的属性，detach 再挂回来不会丢，所以这里不用再写一次。

        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            gravity = Gravity.CENTER_VERTICAL
        }

        return try {
            // 追加到末尾（下标最大）。
            //
            // 容器 onLayout 把所有子 View 都 layout 到 x=0，位置完全由 translationX 决定；
            // 它倒序遍历子 View、逐个向左累加，所以**下标越大 → translationX 越大 → 越靠右**。
            // 实测：下标 32 → tx=326（屏X=977，紧贴电池左侧，正确）；
            //       下标 0  → tx=144（屏X=795，落在容器中间，不对）。
            //
            // 追加到末尾还有个好处：原生图标的索引全都不受影响。
            container.addView(view, params)
            // 重新挂上来时把隐藏状态一并复位：detach 只脱离父容器，不会清
            // removeFlag / visibility，带着「已移除」的状态挂回来仍然看不见。
            revive(view)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * 反射构造一个 NetworkSpeedView 实例，并把它的三个关键字段换成我们自己的 TextView。
     *
     * - `mContainer` 指向自己：原生 `setVisibleState()` 会拿它 setVisibility，
     *   为 null 会 NPE（`onFinishInflate` 没跑过，字段是空的）
     * - `mNetworkSpeedNumberText` 是真正显示文字的那个 TextView
     * - `mNetworkSpeedUnitText` 给一个隐藏的占位，原生 `updateLightDarkTint$1()`
     *   会同时对它 setTextColor，为 null 会 NPE
     * - `mVisibleByController = true` 让 `isIconVisible()` 返回 true，否则不参与排布
     *
     * **不调用 `setVisibilityByController()`**：它会连锁触发 `updateVisibility()`
     * → `updateNetworkSpeed$1()`，把原生格式（带空格、单行）覆盖到我们的文本上。
     */
    private fun create(anchor: View): View? {
        val context = anchor.context
        val clazz = try {
            Class.forName(CLS_VIEW, false, anchor.javaClass.classLoader)
        } catch (_: Throwable) {
            return null
        }
        val instance = try {
            clazz.getConstructor(Context::class.java).newInstance(context) as View
        } catch (_: Throwable) {
            return null
        }

        val number = TextView(context).apply {
            includeFontPadding = false
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            isSingleLine = false
            maxLines = MAX_LINES
            // 两行文本默认行距偏大，状态栏高度有限，压紧一点
            setLineSpacing(0f, 0.92f)
        }
        val unit = TextView(context).apply {
            visibility = View.GONE
        }

        // LinearLayout 默认就是 HORIZONTAL，这里用竖直排布承载「双行」
        (instance as? LinearLayout)?.orientation = LinearLayout.VERTICAL
        (instance as? LinearLayout)?.gravity = Gravity.CENTER_VERTICAL
        // 容器可能 clipChildren，位移后右缘会被裁掉；抬高一点也避免被相邻图标压住
        (instance as? ViewGroup)?.clipChildren = false
        (instance as? ViewGroup)?.clipToPadding = false
        instance.elevation = 1f
        (instance as? ViewGroup)?.addView(
            number,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        (instance as? ViewGroup)?.addView(
            unit,
            LinearLayout.LayoutParams(0, 0),
        )

        setField(instance, "mContainer", instance)
        setField(instance, "mNetworkSpeedNumberText", number)
        setField(instance, "mNetworkSpeedUnitText", unit)
        setField(instance, "mNetworkSpeedNumber", "")
        setField(instance, "mNetworkSpeedUnit", "")
        setField(instance, "mVisibleByController", true)
        setField(instance, "mBlocked", false)

        textView = number
        dummyUnit = unit

        // 不要动 translationX！
        //
        // 容器的 onLayout 不调用 super.onLayout，而是把所有子 View 都 layout 到 x=0，
        // 再用 translationX 摆位置（实测容器屏X=651、宽=380，所有子 View 的 x 都是 0）。
        // 也就是说 translationX 才是唯一的位置来源，归零会让视图停在容器左边界。
        return instance
    }

    /**
     * 槽位自身的盒子样式：固定宽度、垂直偏移。
     *
     * 这两项必须落在**槽位视图**（容器里的那个子 View）上，不能落在内部 TextView 上：
     * - `translationY` 内部那个会被原生 `updateResources$15()` 写成负偏移（给原生错位双行用），
     *   [resetTranslationY] 已把它常驻归零；用户的垂直偏移得加在整块槽位上。
     * - `minimumWidth` 只有设在容器直接子 View 上才参与 `MiuiStatusIconContainer` 的排布。
     *
     * 每秒都会重写一次（[write] 调用），所以容器重建、系统改字号之后不会残留旧值。
     * **只动 translationY，绝不碰 translationX** —— 位置完全由后者决定（见 [attachTo]）。
     */
    private fun applyBox(fixedWidthDp: Int, verticalOffsetDp: Int) {
        val view = slotView ?: return
        // 内部文字框的位移始终归零（原生会反复写负值）
        resetTranslationY()

        // 两侧间距也每次重写一遍：改设置只改 padding，容器不会再走 attachTo，
        // 不在这里补就表现为「改空隙要等状态栏重建才生效」。
        val density = view.resources.displayMetrics.density
        val padStart = (marginStartDp * density).toInt()
        val padEnd = (marginEndDp * density).toInt()
        if (view.paddingLeft != padStart || view.paddingRight != padEnd) {
            view.setPadding(padStart, view.paddingTop, padEnd, view.paddingBottom)
        }

        val widthPx = if (fixedWidthDp > 0) {
            (fixedWidthDp * density).toInt()
        } else {
            0
        }
        if (view.minimumWidth != widthPx) view.minimumWidth = widthPx

        // 符号与网速那条保持一致（StatusBarMeterHookBase.applyStyle 里对原生视图也取负），
        // 这样同一个设置项在网速和仪表上挪的方向相同
        val offsetY = -(verticalOffsetDp * density)
        if (view.translationY != offsetY) view.translationY = offsetY
    }

    /** 写入仪表文本；[anchor] 用来同步主题色与字号 */
    fun write(
        text: String,
        anchor: View?,
        fontSizeSp: Int,
        fontStyle: Int,
        align: Int,
        fixedWidthDp: Int = 0,
        verticalOffsetDp: Int = 0,
    ) {
        val number = textView ?: return
        if (number.text?.toString() != text) number.text = text
        // 不要碰 translationX：容器只靠它定位（onLayout 把所有子 View 都摆在 x=0）
        applyBox(fixedWidthDp, verticalOffsetDp)

        // 颜色跟原生网速视图保持一致，主题切换（深/浅色）才能对上。
        // anchor 可能已经消失（超级岛占位），这时沿用上次记下的颜色，别把文字弄成默认黑。
        val anchorNumber = anchor?.let { getField(it, "mNetworkSpeedNumberText") as? TextView }
        if (anchorNumber != null) {
            lastTextColor = anchorNumber.currentTextColor
            lastTextSizePx = anchorNumber.textSize
            // 字体照抄原生现值：状态栏用的是 TextAppearance 指定的字体族，写 Typeface.DEFAULT
            // （Roboto Regular）会明显更细，加粗也加不到同一个字面上。
            anchorNumber.typeface?.let { lastTypeface = it }
            lastFakeBold = anchorNumber.paint.isFakeBoldText
        }
        val color = if (anchorNumber != null) anchorNumber.currentTextColor else lastTextColor
        if (color != 0 && number.currentTextColor != color) {
            number.setTextColor(color)
        }

        // 字号：0 = 跟随原生
        val target = when {
            fontSizeSp > 0 -> fontSizeSp.toFloat()
            // 原生是 px，转成 sp 再设回去；用 TypedValue 反算避免 scaledDensity 的废弃告警
            lastTextSizePx > 0f -> TypedValue.deriveDimension(
                TypedValue.COMPLEX_UNIT_SP,
                lastTextSizePx,
                number.resources.displayMetrics,
            )
            else -> 0f
        }
        if (target > 0f) {
            number.setTextSize(TypedValue.COMPLEX_UNIT_SP, target)
        }

        applyFont(number, fontStyle)

        number.gravity = when (align) {
            ALIGN_LEFT -> Gravity.START or Gravity.CENTER_VERTICAL
            ALIGN_CENTER -> Gravity.CENTER
            else -> Gravity.END or Gravity.CENTER_VERTICAL
        }
    }

    /**
     * 槽位视图自己的样式通道：**只改字号 / 字重 / 对齐 / 位置归零，绝不碰 maxLines**。
     *
     * ## 为什么必须单独一条路
     * 槽位视图是反射 new 出来的 `NetworkSpeedView`（原因见类注释），所以它同样会被
     * `NetworkSpeedView.onDensityOrFontScaleChanged` / `onMiuiThemeChanged` 的 hook 扫到。
     * 那条 hook 会调 `StatusBarMeterHookBase.applyStyle()` → `applyLayout()`，而 `applyLayout()`
     * 里有 `number.maxLines = 1` —— 那是写给**原生网速视图**的规则（它把数字和单位拆成两个框）。
     *
     * 槽位视图是**单 TextView + `\n` 双行**，完全依赖 `maxLines = 2`。一旦被改成 1，
     * 第二行（温度）就被裁掉，但字符串还在，于是「日志里有温度、屏幕上没有」。
     * 实测：改一次系统字号即复现，重启 SystemUI 才恢复。
     *
     * ## 为什么必须在这里归零 translationY
     * 原生 `NetworkSpeedView.updateResources$15()` 每次配置刷新都会执行：
     * ```
     * mNetworkSpeedNumberText.setTranslationY(-number_offset)   // 负值，向上抬
     * mNetworkSpeedUnitText.setTranslationY(+unit_offset)
     * ```
     * 这是给原生「两个框上下错位叠成两行」用的。槽位视图复用同一个字段
     * `mNetworkSpeedNumberText`，于是也被抬上去，表现为「文字整体上移、底部被切」。
     * 原来 `applyLayout()` 末尾会归零 translationY，但那里已经对槽位视图 return 了，
     * 所以必须在这里补回来 —— 否则还原字号也不会恢复。
     */
    fun applyTextStyle(
        fontSizeSp: Int,
        fontStyle: Int,
        align: Int,
        fixedWidthDp: Int = 0,
        verticalOffsetDp: Int = 0,
    ) {
        val number = textView ?: return
        if (fontSizeSp > 0) {
            number.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp.toFloat())
        }
        applyFont(number, fontStyle)
        number.gravity = when (align) {
            ALIGN_LEFT -> Gravity.START or Gravity.CENTER_VERTICAL
            ALIGN_CENTER -> Gravity.CENTER
            else -> Gravity.END or Gravity.CENTER_VERTICAL
        }
        // 位置归零：原生 updateResources$15() 会把这个 TextView 的 translationY 设成
        // 负偏移（给原生错位双行用的），在槽位里表现为整体抬升
        applyBox(fixedWidthDp, verticalOffsetDp)
    }

    /**
     * 按配置写字体。
     *
     * 关键是**跟随系统时不能写 `Typeface.DEFAULT`**：那是 Roboto Regular，而状态栏
     * 其他文字用的是 TextAppearance 里指定的字体族（比 Roboto 粗一档），所以「跟随系统」
     * 反而显得明显更细，选「加粗」也只是在 Roboto 上加粗，仍然对不上旁边的原生文字。
     * 原生字体族只能从 anchor 的 TextView 上抄（拿不到 style 常量），所以在 [write]
     * 里记进 [lastTypeface]，这里复用它；抄不到时（例如槽位先于 anchor 出现）才退回默认。
     */
    private fun applyFont(text: TextView, fontStyle: Int) {
        val base = lastTypeface ?: Typeface.DEFAULT
        when (fontStyle) {
            FONT_LIGHT -> {
                // 与原生链路（StatusBarMeterHookBase.applyTypeface）保持完全一致，
                // 两个 Hook 同时开时左右两段字重才不会差一档
                text.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                text.paint.isFakeBoldText = false
            }

            FONT_BOLD -> {
                text.typeface = Typeface.create(base, Typeface.BOLD)
                // 沿用原生那层假粗：原生 `applyTypeface()` 对加粗也是「真粗 + isFakeBoldText」，
                // 少了这一层就会比旁边的原生文字浅一档
                text.paint.isFakeBoldText = lastFakeBold
            }

            else -> {
                text.typeface = base
                text.paint.isFakeBoldText = lastFakeBold
            }
        }
    }

    /**
     * 把槽位 TextView 的**垂直**位移归零。
     *
     * 槽位靠 `LinearLayout` 正常排布 + `\n` 换行，不需要任何 translationY 错位；
     * 一旦被原生写入非 0 值，文字就会偏出状态栏可视区（表现为「整体抬升、底部被切」）。
     *
     * **只动 translationY，绝不碰 translationX。** 容器 `MiuiStatusIconContainer.onLayout`
     * 把所有子 View 都 layout 到 x=0，位置完全由 translationX 决定（见 [attachTo] 的注释）；
     * 归零 X 会让视图滑到容器左边界。
     */
    private fun resetTranslationY() {
        textView?.let { if (it.translationY != 0f) it.translationY = 0f }
        // 占位单位框同样会被原生写 translationY，一并归零避免撑高容器
        dummyUnit?.let { if (it.translationY != 0f) it.translationY = 0f }
    }

    /**
     * 自愈：`maxLines` / `isSingleLine` / 垂直位移被外部改动过就改回去。
     *
     * 兜住所有已知和未知的样式刷新路径（原生 `setTextAppearance`、`updateResources$15()`、
     * 主题切换、状态栏重建…），让用户看不到故障，而不是等重启 SystemUI。
     *
     * @return true 表示这次确实修过（调用方应打一条 warn，方便发现还有别的路径在改它）
     */
    fun repairIfBroken(): Boolean {
        val number = textView ?: return false
        var repaired = false
        if (number.isSingleLine) {
            number.isSingleLine = false
            repaired = true
        }
        if (number.maxLines != MAX_LINES) {
            number.maxLines = MAX_LINES
            repaired = true
        }
        // 垂直位移也要兜：原生 updateResources$15() 每次配置刷新都会重设
        if (number.translationY != 0f) {
            resetTranslationY()
            repaired = true
        }
        return repaired
    }

    /**
     * 自愈：槽位被系统的图标黑名单隐藏后拉回来。
     *
     * `StatusBarIconControllerImpl.refreshIconGroup()` 会遍历图标容器里的**每个**子 View 调
     * `setBlocked(黑名单.contains(getSlot()))`。我们的槽位继承 NetworkSpeedView，
     * `getSlot()` 返回 `"network_speed"`，而这个名字在 `MINI_RIGHT_BLOCK_LIST`（极简模式）
     * 和外部下发的隐藏名单里都有 —— 一旦命中就 `setBlocked(true)` → `setRemove(true)` →
     * 容器 `onLayout` 里 `performRemove()` → `setVisibility(GONE)`，此后没有任何事件会把它拉回来
     * （`removeFlag` 还会让 `applyToView` 整套样式失效），只能重启 SystemUI 才好。
     *
     * 所以这里三样一起清：`mBlocked`、`mHelper.removeFlag`、`visibility`。
     * 只清 visibility 不够 —— `removeFlag` 仍在时下一次 `onLayout` 会再隐藏一遍。
     *
     * @return true 表示这次确实修过
     */
    fun repairVisibility(): Boolean {
        val view = slotView ?: return false
        // 状态栏自身没在屏幕上（息屏 / 下拉栏挡着 / 容器被摘）时不要抢着显示
        val parent = view.parent as? View ?: return false
        if (!parent.isShown || view.isShown) return false
        revive(view)
        view.requestLayout()
        return true
    }

    /**
     * 把容器算出来的显示状态改回「正常显示」。
     *
     * `MiuiStatusIconContainer.onLayout` 会把落在超级岛区域内的图标标成 `inIslandState = 10`，
     * 写回视图时 `MiuiStatusBarFolmeViewState` 直接把它们压成 alpha=0、scale=0.4、blur=30
     * ——视图是真的消失，再靠 Folme 淡入补回来（日志里的 `cur = 0.0 value = 1.0`）。
     * 仪表每秒刷一次文本 → 每秒一次 requestLayout → 每秒被压一次，看上去就是不停闪。
     *
     * 在状态写回视图之前把这些值改回来，Folme 比对「目标值 == 现值」就不再起动画。
     * **绝不碰 translationX**：容器只靠它定位。
     */
    fun sanitizeState(state: Any?) {
        if (state == null) return
        setField(state, "alpha", 1.0f)
        setField(state, "scaleX", 1.0f)
        setField(state, "scaleY", 1.0f)
        setField(state, "blur", 0)
        setField(state, "gone", false)
        setField(state, "visibleState", 0)
        setField(state, "inIslandState", 20)
        setField(state, "hiddenBySpace", false)
        setField(state, "justAdded", false)
        setField(state, "forceAppear", false)
    }

    /**
     * 容器每次布局完把槽位的可见性顶回去。
     *
     * 容器判定完会调 `setVisibleState(2)`，而 NetworkSpeedView 里 `mContainer` 被我们指成
     * 视图自己（见 [create]），一次 `setVisibility(4)` 就让整个槽位不可见。这里只做三件
     * 便宜的事：alpha/scale 归位、blur 清零、visibility 拉回 VISIBLE，不触发 requestLayout。
     */
    fun holdVisible() {
        val view = slotView ?: return
        if (!hasContent) return
        sanitizeState(stateOf(view))
        if (view.alpha != 1f) view.alpha = 1f
        if (view.scaleX != 1f) view.scaleX = 1f
        if (view.scaleY != 1f) view.scaleY = 1f
        setBlurRadius(view, 0)
        setField(view, "mVisibleState", 0)
        if (view.visibility != View.VISIBLE) view.visibility = View.VISIBLE
    }

    /** 容器挂在每个子视图上的状态对象（`R.id.status_bar_view_state_tag`），没有就是 null */
    private fun stateOf(view: View): Any? {
        val tag = try {
            view.resources.getIdentifier("status_bar_view_state_tag", "id", PKG_SYSTEMUI)
        } catch (_: Throwable) {
            View.NO_ID
        }
        if (tag <= 0) return null
        return try {
            view.getTag(tag)
        } catch (_: Throwable) {
            null
        }
    }

    private fun setBlurRadius(view: View, radius: Int) {
        try {
            view.javaClass.getMethod("setBlurRadius", Int::class.javaPrimitiveType).invoke(view, radius)
        } catch (_: Throwable) {
            // 不是 IBlurEffect 的实例，忽略
        }
    }

    /**
     * 把视图的隐藏状态整体复位。
     *
     * 只改 `visibility` 不够：`removeFlag` 还在时，容器下一次 `onLayout` 会走
     * `getRemoveFlag()` 分支跳过它并再调一次 `performRemove()`，又变回 GONE。
     */
    private fun revive(view: View) {
        setField(view, "mBlocked", false)
        getField(view, "mHelper")?.let { setField(it, "removeFlag", false) }
        if (view.visibility != View.VISIBLE) view.visibility = View.VISIBLE
    }

    /** 诊断用：当前实际行数配置（心跳日志里打出来，下次出问题不用靠截图反推） */
    fun maxLinesForLog(): Int = textView?.maxLines ?: -1

    /** 诊断用：当前是否被置成单行 */
    fun singleLineForLog(): Boolean = textView?.isSingleLine ?: false

    /** 诊断用：槽位视图自身高度（被裁时这里会异常小） */
    fun heightForLog(): Int = slotView?.height ?: -1

    /** 诊断用：文字框当前的垂直位移（非 0 说明被原生 updateResources$15() 抬升过） */
    fun translationYForLog(): Float = textView?.translationY ?: 0f

    /** 卸下槽位（两个 Hook 不再同时启用时调用） */
    fun detach() {
        val view = slotView ?: return
        try {
            (view.parent as? ViewGroup)?.removeView(view)
        } catch (_: Throwable) {
            // 容器已销毁，忽略
        }
    }

    /** 彻底重置（Hook 卸载 / 配置全关时） */
    fun reset() {
        detach()
        slotView = null
        textView = null
        dummyUnit = null
        containerRef = null
    }

    private fun setField(target: Any, name: String, value: Any?): Boolean {
        var c: Class<*>? = target.javaClass
        while (c != null) {
            try {
                val f = c.getDeclaredField(name)
                f.isAccessible = true
                f.set(target, value)
                return true
            } catch (_: Throwable) {
                c = c.superclass
            }
        }
        return false
    }

    private fun getField(target: Any, name: String): Any? {
        var c: Class<*>? = target.javaClass
        while (c != null) {
            try {
                val f = c.getDeclaredField(name)
                f.isAccessible = true
                return f.get(target)
            } catch (_: Throwable) {
                c = c.superclass
            }
        }
        return null
    }

    /** 槽位名：刻意避开 network_speed，免得被极简模式黑名单连坐 */
    const val SLOT_NAME = "spacehook_meter"

    /** 与左侧相邻图标的间距（dp），由 Hook 侧按配置写入 */
    @Volatile var marginStartDp = 6

    /**
     * 与右侧相邻图标（通常是电池）的间距（dp）。
     *
     * 槽位视图排在容器最右侧，右边紧邻电池图标，太贴会显得挤。
     */
    @Volatile var marginEndDp = 6



    /** 上次从原生网速视图读到的文字颜色 / 字号 / 字体，anchor 消失后沿用 */
    private var lastTextColor = 0
    private var lastTextSizePx = 0f
    private var lastTypeface: Typeface? = null
    private var lastFakeBold = false


    private const val CLS_VIEW = "com.android.systemui.statusbar.views.NetworkSpeedView"

    private const val PKG_SYSTEMUI = "com.android.systemui"

    /**
     * 槽位 TextView 的固定行数。
     *
     * 槽位用 `\n` 把多段文本拼进**同一个** TextView（见 `StatusBarMeterState.composeSlot()`），
     * 双行显示完全依赖这个值，所以必须是常量、并且要能被 [repairIfBroken] 强制写回。
     */
    private const val MAX_LINES = 2

    private const val FONT_LIGHT = 1
    private const val FONT_BOLD = 2

    private const val ALIGN_LEFT = 2
    private const val ALIGN_CENTER = 3
}
