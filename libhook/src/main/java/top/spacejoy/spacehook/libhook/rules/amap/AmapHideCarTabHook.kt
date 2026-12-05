package top.spacejoy.spacehook.libhook.rules.amap

import android.view.View
import io.github.libxposed.api.XposedInterface.Chain
import top.spacejoy.spacehook.libhook.base.BaseHook
import java.lang.reflect.Method

/**
 * 高德地图：把「驾车」从出行方式标签栏里去掉。
 *
 * 目标 APK：`D:/Code/Android/APK/Hook/高德地图_17.05.0.2005.apk`（17.05.0.2005，真机同版本）
 * 目标进程：`com.autonavi.minimap`（主进程）
 *
 * ## 为什么挂在标签栏数据入口
 *
 * 出行方式标签栏最终只有一个渲染入口（反编译 17.05 核实）：
 *
 * ```
 * PlanHomePresenter#A(int, List)          ← 1265 / 1860 两处
 *   RouteInputViewContainer#setRouteTypes(List<RouteType>, int)
 *     → RouteZoomTabView#setTabs(list, names, newIconTypes)
 * ```
 *
 * 另外两个调用点（`onRouteTabListChange`、DIY 改标签顺序）也走这里，所以拦截这一处
 * 就能覆盖「首次进路线页 / 切换起点终点 / 手动改标签」全部路径。
 *
 * 上游 `TabSequenceAdapter#d(TabSequenceParam)` 算出的列表里是否含 `RouteType.CAR`
 * 由 `CarPlanHomeUIServiceImpl#tabVisible()` 决定 —— 但**不能**改那一层：`TabSequenceAdapter#a`
 * 在 tabVisible 为 false 时会把该方式**替换成 CAR**（第 74-84 行），结果反而更糟。
 *
 * ## 边界
 *
 * - 只动标签栏列表，不动路线计算：已经处在驾车方案上时，会在列表更新后把选中项切到
 *   第一个可用方式（等价于用户手点一下）。
 * - 过滤后列表为空 → 原样放行，避免标签栏空掉。
 * - 类名/方法名都是未混淆的 `com.amap.*` 具名类，同时保留「按签名找唯一候选」的兜底。
 */
class AmapHideCarTabHook : BaseHook("amap_hide_car_tab") {

    private companion object {
        const val AMAP_PACKAGE = "com.autonavi.minimap"

        const val CLS_CONTAINER = "com.amap.bundle.planhome.view.RouteInputViewContainer"
        const val METHOD_SET_ROUTE_TYPES = "setRouteTypes"
        const val METHOD_GET_CURRENT_TYPE = "getCurrentType"
        const val METHOD_SELECT_TAB = "selectTab"

        const val CLS_ROUTE_TYPE = "com.autonavi.bundle.routecommon.model.RouteType"
        const val ROUTE_TYPE_CAR = "CAR"
    }

    override fun onHook() {
        if (!ctx.isMainProcess) {
            log("非主进程（${ctx.processName}），跳过")
            return
        }
        if (!packageName.equals(AMAP_PACKAGE, ignoreCase = true)) {
            logw("目标包名不是 $AMAP_PACKAGE，跳过")
            return
        }

        val car = getEnumConstant(findClass(CLS_ROUTE_TYPE, initialize = true), ROUTE_TYPE_CAR)
        if (car == null) {
            markAnchorFailed("未找到 ${CLS_ROUTE_TYPE}#$ROUTE_TYPE_CAR，功能不生效（高德版本可能已变化）")
            return
        }

        val container = findClass(CLS_CONTAINER)
        if (container == null) {
            markAnchorFailed("未找到 $CLS_CONTAINER，功能不生效（高德版本可能已变化）")
            return
        }

        val setRouteTypes = locateSetRouteTypes(container)
        if (setRouteTypes == null) {
            markAnchorFailed("$CLS_CONTAINER 里找不到 setRouteTypes(List, int)，功能不生效")
            return
        }

        val handle = hookExecutable(setRouteTypes) { chain -> hideCar(chain, car) }
        if (handle != null) {
            log("已挂载出行方式标签栏：${describe(setRouteTypes)}")
        } else {
            loge("出行方式标签栏挂载失败")
        }
    }

    /** 先按名字 + 签名找，找不到再退回「(List, int) 的 public void 实例方法」 */
    private fun locateSetRouteTypes(container: Class<*>): Method? {
        findMethod(container, METHOD_SET_ROUTE_TYPES, arrayOf(List::class.java, Integer.TYPE))
            ?.let { return it }
        return container.declaredMethods.firstOrNull {
            !isStatic(it) && it.returnType == Void.TYPE && it.parameterCount == 2 &&
                List::class.java.isAssignableFrom(it.parameterTypes[0]) &&
                (it.parameterTypes[1] == Int::class.javaPrimitiveType || it.parameterTypes[1] == Int::class.java)
        }
    }

    private fun hideCar(chain: Chain, car: Any): Any? {
        val original = chain.getArg(0) as? List<*> ?: return chain.proceed()
        if (original.none { it === car }) return chain.proceed()

        val filtered = original.filterNot { it === car }
        if (filtered.isEmpty()) {
            logw("过滤驾车后列表为空，保持高德原样")
            return chain.proceed()
        }

        logd("已从出行方式标签移除驾车：${original.size} → ${filtered.size}")
        val result = chain.proceed(arrayOf(filtered, chain.getArg(1)))
        switchAwayIfNeeded(chain.getThisObject(), car, filtered.first())
        return result
    }

    /** 当前正停在驾车方案上时，列表更新后点一下第一个可用方式，避免没有选中项 */
    private fun switchAwayIfNeeded(container: Any?, car: Any, fallback: Any?) {
        if (container == null || fallback == null) return
        try {
            val current = container.javaClass.getMethod(METHOD_GET_CURRENT_TYPE).invoke(container)
            if (current !== car) return
            val selectTab = container.javaClass.getMethod(METHOD_SELECT_TAB, car.javaClass)
            val view = container as? View ?: return
            view.post {
                try {
                    selectTab.invoke(container, fallback)
                    logd("当前为驾车方案，已切到 ${fallback}")
                } catch (t: Throwable) {
                    logw("切换默认出行方式失败：${t.message}")
                }
            }
        } catch (t: Throwable) {
            logw("读取当前出行方式失败：${t.message}")
        }
    }
}
