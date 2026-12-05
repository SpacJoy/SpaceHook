package top.spacejoy.spacehook.libhook.rules.systemui

import top.spacejoy.spacehook.common.HookPrefs
import top.spacejoy.spacehook.libhook.rules.systemui.meter.MeterReader
import top.spacejoy.spacehook.libhook.rules.systemui.meter.StatusBarMeterHookBase
import top.spacejoy.spacehook.libhook.rules.systemui.meter.StatusBarMeterState
import top.spacejoy.spacehook.libhook.utils.PrefsBridge

/**
 * 状态栏实时网速。
 *
 * 与「状态栏功耗/温度仪表」共用原生网速视图这一个显示位置（hook 点由
 * [StatusBarMeterHookBase] 统一安装），本类只负责把 TrafficStats 的收发差分
 * 格式化成速率文本。
 *
 * 四种样式：
 * - 0 值和单位单行（`12.3KB/s`）
 * - 1 值和单位双排（数字一行、单位一行）
 * - 2 上下行单行（`↑1.2KB/s ↓12.3KB/s`）
 * - 3 上下行双排（上传一行、下载一行）
 *
 * 单独开启时按自己的字号 / 刷新间隔显示；与仪表同时开启时，排布与样式以仪表为准，
 * 网速恒占左列、仪表恒占右列。
 */
internal class StatusBarSpeedHook : StatusBarMeterHookBase("status_bar_speed") {

    override fun createContributor(): StatusBarMeterState.Contributor =
        object : StatusBarMeterState.Contributor {

            override val order: Int = ORDER

            /** 网速继续写原生网速视图（不占独立槽位） */
            override val separate: Boolean = false

            /**
             * 单行 / 双行。
             *
             * 页面上的「行数」独立开关优先；没设过（[LAYOUT_FOLLOW_STYLE]）时按 [style] 推导——
             * style 的 1 / 3 本来就是「值和单位双排」「上下行双排」，语义上就是双行。
             *
             * 双行的含义：单独显示时上传一行、下载一行；与功耗/温度仪表同时开启时，
             * 网速占左列、仪表占右列（见 [StatusBarMeterState.compose]）。
             */
            override val layout: Int
                get() {
                    val explicit = cfg("layout", LAYOUT_FOLLOW_STYLE)
                    if (explicit == StatusBarMeterState.LAYOUT_SINGLE ||
                        explicit == StatusBarMeterState.LAYOUT_DUAL
                    ) {
                        return explicit
                    }
                    return if (style == STYLE_VALUE_UNIT_DUAL || style == STYLE_RX_TX_DUAL) {
                        StatusBarMeterState.LAYOUT_DUAL
                    } else {
                        StatusBarMeterState.LAYOUT_SINGLE
                    }
                }

            override val fontStyle: Int get() = cfg("font_style", StatusBarMeterState.FONT_DEFAULT)

            override val align: Int get() = cfg("align", StatusBarMeterState.ALIGN_NATIVE)

            override val fixedWidthDp: Int get() = cfg("fixed_width", 0).coerceIn(0, 120)

            override val leftMarginDp: Int get() = cfg("left_margin", 0).coerceIn(0, 16)

            override val rightMarginDp: Int get() = cfg("right_margin", 0).coerceIn(0, 16)

            override val verticalOffsetDp: Int get() = cfg("vertical_offset", 0).coerceIn(-20, 20)

            override val fontSizeSp: Int get() = cfg("font_size_sp", 0).coerceIn(0, 24)

            override val refreshMs: Int get() = cfg("refresh_ms", 1000).coerceIn(500, 5000)

            /**
             * 产出 1～2 段文本。
             *
             * **段数由「排布方式」说了算，不由「显示样式」说了算** —— 两个设置是正交的：
             * 样式决定文本长什么样（值+单位 / 上下行），排布决定它占一行还是两行。
             *
             * 以前这里无条件按样式给段数（单行样式恒给一段），于是「排布=双行」形同虚设，
             * 这就是「设了双排却始终单排」的原因。现在统一按 [layout] 收敛：
             *
             * - 双行 → 恒给两段，视图层把数字框、单位框上下堆叠
             * - 单行 → 恒给一段（两段也合并），视图层只显示数字框
             */
            override fun render(reader: MeterReader): List<String> {
                // 左空隙 = 与左侧通知图标之间的距离，右空隙 = 与右侧图标之间的距离
                StatusBarMeterState.speedGapLeftDp = cfg("gap_left", 0)
                StatusBarMeterState.speedGapRightDp = cfg("gap_right", 0)
                val speed = reader.netSpeed()
                // 「隐藏网速」：全部隐藏，或低于阈值时留空（阈值按收发合计算）
                if (cfg("hide", OFF) == ON) {
                    val threshold = cfg("hide_slow", DEFAULT_HIDE_SLOW_KB).coerceIn(1, 2048)
                    val totalKb = (speed.rx + speed.tx) / 1024.0
                    if (cfg("hide_all", OFF) == ON || totalKb < threshold) return listOf("")
                }
                val swap = cfg("swap_places", OFF) == ON
                val dual = layout == StatusBarMeterState.LAYOUT_DUAL
                return when (style) {
                    STYLE_VALUE_UNIT_DUAL -> {
                        val (value, unit) = rateParts(speed.rx + speed.tx)
                        if (dual) listOf(value, unit) else listOf(value + unit)
                    }

                    STYLE_RX_TX_SINGLE -> {
                        val (first, second) = rxTx(speed, swap)
                        if (dual) listOf(first, second) else listOf("$first $second")
                    }

                    STYLE_RX_TX_DUAL -> {
                        val (first, second) = rxTx(speed, swap)
                        if (dual) listOf(first, second) else listOf("$first $second")
                    }

                    else -> {
                        val (value, unit) = rateParts(speed.rx + speed.tx)
                        if (dual) listOf(value, unit) else listOf(value + unit)
                    }
                }
            }
        }

    // ==================== 配置 ====================

    private fun cfg(key: String, def: Int): Int = PrefsBridge.getInt(HookPrefs.configKey(id, key), def)

    private val style: Int get() = cfg("style", STYLE_VALUE_UNIT_SINGLE)

    private val decimals: Int get() = cfg("decimals", 1).coerceIn(0, 2)

    /** 超过这个 KB 数就换成 MB 单位；默认 1023（满 1MB 才换），调小可提前省宽度 */
    private val unitThresholdKb: Int get() = cfg("unit_threshold_kb", DEFAULT_UNIT_THRESHOLD_KB)

    private val hideUnit: Boolean get() = cfg("hide_unit", OFF) == ON

    /** 隐藏 ↑ / ↓ 箭头 */
    private val hideArrow: Boolean get() = cfg("hide_arrow", OFF) == ON

    /** 隐藏速率后缀里的 `/s`，保留 KB / MB */
    private val hidePerSec: Boolean get() = cfg("hide_per_s", OFF) == ON

    /**
     * 速率拆成「数字 / 单位」两段；`hide_unit` 时单位段为空。
     *
     * 单位切换的阈值可调（[unitThresholdKb]，默认 1023 = 满 1MB 才换），
     * 调小就能提前换成 MB，省状态栏宽度。
     *
     * 小数位按单位分开：**KB 取整、MB 才带小数**（MB 至少 1 位，否则 1.5MB 会被抹成「2MB」），
     * 与电流「低于阈值用 mA 取整、达到阈值换 A 带小数」是同一套规则。
     * 状态栏宽度紧张，KB 这一档小数位纯属白占地方。
     */
    private fun rateParts(bytesPerSec: Double): Pair<String, String> {
        val kb = bytesPerSec / 1024.0
        val value: String
        val unit: String
        if (kb > unitThresholdKb) {
            value = MeterReader.fmt(kb / 1024.0, maxOf(decimals, 1))
            unit = if (hidePerSec) "MB" else "MB/s"
        } else {
            value = MeterReader.fmt(kb, 0)
            unit = if (hidePerSec) "KB" else "KB/s"
        }
        return if (hideUnit) value to "" else value to unit
    }

    private fun rateText(bytesPerSec: Double): String {
        val (value, unit) = rateParts(bytesPerSec)
        return value + unit
    }

    /** 上下行两段，**上传在前、下载在后**；`swap_places` 交换顺序 */
    private fun rxTx(speed: MeterReader.NetSpeed, swap: Boolean): Pair<String, String> {
        val down = arrow("↓") + rateText(speed.rx)
        val up = arrow("↑") + rateText(speed.tx)
        return if (swap) down to up else up to down
    }

    private fun arrow(symbol: String): String = if (hideArrow) "" else symbol

    private companion object {

        /** 网速排在功耗仪表后面 */
        const val ORDER = 10

        const val STYLE_VALUE_UNIT_SINGLE = 0
        const val STYLE_VALUE_UNIT_DUAL = 1
        const val STYLE_RX_TX_SINGLE = 2
        const val STYLE_RX_TX_DUAL = 3

        /** 「行数」没设过，按 [style] 推导单行 / 双行 */
        const val LAYOUT_FOLLOW_STYLE = -1

        /** 低速隐藏阈值默认值（KB/s） */
        const val DEFAULT_HIDE_SLOW_KB = 64

        /** 换 MB 的默认阈值（KB）：1023 = 攒满 1MB 才换，这样 999KB 不会显示成「1.0MB」 */
        const val DEFAULT_UNIT_THRESHOLD_KB = 1023

        const val OFF = 0
        const val ON = 1
    }
}
