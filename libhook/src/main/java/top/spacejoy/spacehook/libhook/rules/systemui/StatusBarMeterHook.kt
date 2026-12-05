package top.spacejoy.spacehook.libhook.rules.systemui

import top.spacejoy.spacehook.common.HookPrefs
import top.spacejoy.spacehook.libhook.rules.systemui.meter.MeterReader
import top.spacejoy.spacehook.libhook.rules.systemui.meter.StatusBarMeterHookBase
import top.spacejoy.spacehook.libhook.rules.systemui.meter.StatusBarMeterState
import top.spacejoy.spacehook.libhook.utils.PrefsBridge
import top.spacejoy.spacehook.libhook.utils.XLog

/**
 * 状态栏功耗 / 温度仪表。
 *
 * 接管状态栏原生「实时网速」的显示位置，改为显示电池功耗（W）、电流（mA）、
 * CPU 温度、电池温度中的最多 4 项。hook 点由 [StatusBarMeterHookBase] 统一安装，
 * 本类只负责把「槽位配置」翻译成显示文本。
 *
 * 显示位置的排布 / 样式 / 刷新间隔以本 Hook 为准；同时开启「状态栏实时网速」时，
 * 网速那段会排在仪表后面一起显示。
 */
internal class StatusBarMeterHook : StatusBarMeterHookBase("status_bar_meter") {

    override fun createContributor(): StatusBarMeterState.Contributor =
        object : StatusBarMeterState.Contributor {

            override val order: Int = ORDER

            /**
             * 走独立槽位：仪表不再写原生网速视图，而是挂一个自己的 View 到状态栏容器末尾。
             *
             * 这样超级岛按 View 逐个判定遮挡时，仪表和网速就是两个独立单位，
             * 挤掉一个不会连带另一个。
             */
            override val separate: Boolean = true

            override val layout: Int
                get() {
                    // 参数页的键是 layout（0 = 单行，1 = 左右双列）
                    val value = cfg("layout", -1)
                    if (value >= 0) {
                        return if (value == 1) StatusBarMeterState.LAYOUT_DUAL
                        else StatusBarMeterState.LAYOUT_SINGLE
                    }
                    // 旧键兼容：single_row=1 等价于单行
                    return if (cfg("single_row", OFF) == ON) {
                        StatusBarMeterState.LAYOUT_SINGLE
                    } else {
                        StatusBarMeterState.LAYOUT_DUAL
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

            /** 一个槽位一段；读不到数据的槽位返回空串占位，位置不后移 */
            override fun render(reader: MeterReader): List<String> {
                // 仪表是右列：左空隙 = 与网速之间的间距，右空隙 = 与状态栏图标之间的间距
                // 独立槽位后：左空隙 = 与左侧网速的距离，右空隙 = 与右侧电池的距离。
                // 两侧都默认给 6dp，否则会和相邻内容贴在一起。
                StatusBarMeterState.meterGapLeftDp = cfg("gap_left", 6)
                StatusBarMeterState.meterGapRightDp = cfg("gap_right", 6)
                // 「仅充电时显示」：没插电就整个隐藏槽位，不留空白。
                // 不能只把 4 个槽位都填空串——空视图仍会被容器测量出宽度，
                // 状态栏上会留一段看得见的空隙（原生空文本的宽度）。
                if (cfg("in_charge", OFF) == ON && !reader.isCharging()) return emptyList()
                val parts = ArrayList<String>(4)
                val trace = StringBuilder()
                for (slot in slots) {
                    if (slot == SLOT_OFF) {
                        trace.append("关 ")
                        // 「关」也占一个位置：槽位号 → 位置(列, 行) 必须固定，
                        // 否则关掉一项会让后面的项整体前移，看上去就像顺序乱了。
                        parts.add("")
                        continue
                    }
                    val text = when (slot) {
                        SLOT_POWER -> reader.powerWatts()
                            ?.let { withUnit(MeterReader.fmt(it, decimals), "w", UNIT_POWER) }

                        SLOT_CURRENT -> reader.currentDisplay(decimals, currentThresholdMillis)
                            ?.let { (value, unit) -> withUnit(value, unit, UNIT_POWER) }

                        SLOT_CPU_TEMP -> reader.cpuTempCelsius()
                            ?.let { withUnit(MeterReader.fmt(it, tempDigits), "℃", UNIT_TEMP) }

                        SLOT_BATTERY_TEMP -> reader.batteryTempCelsius()
                            ?.let { withUnit(MeterReader.fmt(it, tempDigits), "℃", UNIT_TEMP) }

                        else -> null
                    }
                    trace.append(slotName(slot)).append(if (text == null) "=空" else "=$text").append(' ')
                    // 读不到值时**留空位而不是跳过**：这一项的位置必须占住，
                    // 否则后面的槽位会整体前移，屏幕上表现为「顺序突然变了」。
                    // 占位符由 StatusBarMeterState 在拼行时丢弃。
                    parts.add(text ?: "")
                }
                if (XLog.verbose && renderDiagLeft > 0) {
                    renderDiagLeft--
                    log("槽位诊断: 配置[${slots.joinToString(",")}] → $trace")
                }
                return if (cfg("reverse_order", OFF) == ON) parts.asReversed() else parts
            }
        }

    // ==================== 配置 ====================

    /** 槽位诊断剩余次数（只打前几次，避免刷屏） */
    private var renderDiagLeft = 10

    private fun slotName(slot: Int): String = SLOT_NAMES.getOrElse(slot) { "?" }

    private fun cfg(key: String, def: Int): Int = PrefsBridge.getInt(HookPrefs.configKey(id, key), def)

    private val slots: IntArray
        get() = intArrayOf(
            cfg("slot1", SLOT_POWER),
            cfg("slot2", SLOT_BATTERY_TEMP),
            cfg("slot3", SLOT_OFF),
            cfg("slot4", SLOT_OFF),
        )

    private val decimals: Int get() = cfg("decimals", 1).coerceIn(0, 2)

    /** 电流转 A 的阈值（mA），只允许 99 / 999 两档 */
    private val currentThresholdMillis: Int get() = if (cfg("current_unit_threshold", 999) == 99) 99 else 999

    /** 温度是否保留小数（0 位 / 1 位） */
    private val tempDigits: Int get() = if (cfg("temp_decimal", OFF) == ON) 1 else 0

    /**
     * 隐藏单位：0 不隐藏 / 1 全部隐藏 / 2 仅隐藏温度单位 / 3 仅隐藏功耗与电流单位
     */
    private fun withUnit(value: String, unit: String, kind: Int): String {
        val hidden = when (cfg("hide_unit", HIDE_NONE)) {
            HIDE_ALL -> true
            HIDE_TEMP -> kind == UNIT_TEMP
            HIDE_POWER -> kind == UNIT_POWER
            else -> false
        }
        return if (hidden) value else value + unit
    }

    private companion object {

        /** 功耗仪表排在网速前面 */
        const val ORDER = 0

        const val SLOT_OFF = 0
        const val SLOT_POWER = 1
        const val SLOT_CURRENT = 2
        const val SLOT_CPU_TEMP = 3
        const val SLOT_BATTERY_TEMP = 4

        /** 诊断用槽位名，下标与 SLOT_* 对齐 */
        val SLOT_NAMES = arrayOf("关", "功耗", "电流", "CPU温度", "电池温度")

        /** [withUnit] 的单位类别 */
        const val UNIT_POWER = 1
        const val UNIT_TEMP = 2

        const val HIDE_NONE = 0
        const val HIDE_ALL = 1
        const val HIDE_TEMP = 2
        const val HIDE_POWER = 3

        const val OFF = 0
        const val ON = 1
    }
}
