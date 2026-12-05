package top.spacejoy.spacehook.libhook.rules.bosszhipin

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import io.github.libxposed.api.XposedInterface.Chain
import io.github.libxposed.api.XposedInterface.ExceptionMode
import top.spacejoy.spacehook.common.HookPrefs
import top.spacejoy.spacehook.libhook.base.BaseHook
import top.spacejoy.spacehook.libhook.utils.PrefsBridge

/**
 * BOSS直聘：点职位地图卡片时跳过内置地图页，直接弹「用哪个地图导航」选择框。
 *
 * ## 原生流程 vs 改造后
 *
 * ```
 * 原生：点地图卡片 → uy.a.a(...) → GeekRouteMapActivity.Df(...) → 打开内置地图页
 *                                                     用户再点「导航」→ 弹选择框
 * 改造：点地图卡片 → uy.a.a(...) → GeekRouteMapActivity.Df(...) 【本 Hook 拦下】
 *                               → 用同一份数据直接弹选择框
 * ```
 *
 * ## 为什么挂在 GeekRouteMapActivity.Df 上
 *
 * 1. `GeekRouteMapActivity` 在 AndroidManifest 注册过，类名和它声明的公有方法名不会被
 *    R8 改名 —— 跨版本最稳的锚点；
 * 2. 它是打开内置地图页的**唯一入口**：全库 `GeekRouteMapActivity.Df` 只有 `uy/a.java:17`
 *    一个调用点，而 `uy.a.a(...)` 汇聚了 19 个业务入口（职位详情、公司页、聊天、面试、
 *    直播、多地址…）。挂这一处就全覆盖，不用逐个入口去挂；
 * 3. 参数 `GeekRouteParam` 是具名 Bean、字段全 public，直接读坐标与地址。
 *
 * ## 两条弹出路径
 *
 * - **主路径（带起点）**：自己构造 `MapNavationLocation` 起点/终点 → `AMapUtil.e(...)`
 *   拿到地图列表 → 构造 `ty.a` 弹窗。起点用 `GeekRouteParam.homeAddress`，与内置页
 *   「导航」按钮行为一致（高德里直接就是「住址 → 公司」的路线）。
 * - **兜底（不带起点）**：直接调 `mh.f0.a(activity, lat, lon, name)` —— BOSS 自己在
 *   面试地图页用的「点地图直接弹选择框」入口，全库只有 `static void X(Activity, double,
 *   double, String)` 这一个签名，可用 [top.spacejoy.spacehook.libhook.utils.DexAnchorScanner]
 *   按签名稳定定位。代价是高德只显示目的地、不算路线。
 *
 * 两条都失败就 `chain.proceed()` 回退原生跳转，保证用户不会「点了没反应」。
 */
class BossMapDirectPickerHook : BaseHook("boss_map_direct_picker") {

    private companion object {
        const val BOSS_PACKAGE = "com.hpbr.bosszhipin"

        /** 内置地图页（manifest 注册，类名稳定） */
        const val CLS_ROUTE_MAP_ACTIVITY = "com.hpbr.bosszhipin.module.mapcompat.act.GeekRouteMapActivity"

        /** 打开内置地图页的静态入口，签名 (Context, GeekRouteParam) */
        const val METHOD_GOTO_ROUTE_MAP = "Df"

        /** 起点/终点的载体（具名类，未混淆） */
        const val CLS_NAV_LOCATION = "com.hpbr.bosszhipin.module.map.util.AMapUtil\$MapNavationLocation"

        /** 选择列表构造器：e(Context, 起点, 终点, 出行方式) → List<AppInfoEntity> */
        const val CLS_AMAP_UTIL = "com.hpbr.bosszhipin.module.map.util.AMapUtil"
        const val METHOD_BUILD_LIST = "e"

        /** 弹窗实现类（混淆名，仅作快路径，实际按构造器签名校验） */
        const val CLS_PICKER_FAST_PATH = "ty.a"

        /** 弹窗的显示方法名；同类还有 `b()` 是关闭弹窗，不能混用 */
        const val METHOD_PICKER_SHOW = "e"

        /** 兜底直弹入口（混淆名，仅作快路径，实际按签名校验） */
        const val CLS_QUICK_NAV_FAST_PATH = "mh.f0"
        const val METHOD_QUICK_NAV = "a"

        /** 出行方式参数键（值为 [MODE_WALK] / [MODE_BUS] / [MODE_RIDE]） */
        const val CFG_MODE = "mode"

        /**
         * 出行方式的取值。
         *
         * 这个值会原样填进高德链接的 `t=` 参数，对应关系来自 BOSS 内置地图页
         * `GeekRouteMapActivity#Nf()` 的映射：1 → 公交、3 → 骑行、2 → 步行、其余 → 驾车。
         * 也就是 `t=0` 在高德里就是**驾车**，这是之前跳过去总是开车方案的原因，
         * 所以这里不再提供「驾车」选项。
         */
        const val MODE_WALK = 1
        const val MODE_BUS = 2
        const val MODE_RIDE = 3

        /** 住址标题为空时的兜底 */
        const val FALLBACK_START_NAME = "我的地址"
    }

    /** 配置值 → 高德可识别的出行方式字符串 */
    private val travelMode: String
        get() = when (PrefsBridge.getInt(HookPrefs.configKey(id, CFG_MODE), MODE_BUS)) {
            MODE_WALK -> "2"
            MODE_RIDE -> "3"
            else -> "1"
        }

    private var pickerCtor: java.lang.reflect.Constructor<*>? = null
    private var showMethod: java.lang.reflect.Method? = null
    private var navLocationCls: Class<*>? = null
    private var buildListMethod: java.lang.reflect.Method? = null
    private var quickNavMethod: java.lang.reflect.Method? = null

    override fun onHook() {
        if (!ctx.isMainProcess) {
            log("非主进程（${ctx.processName}），跳过")
            return
        }
        if (!packageName.equals(BOSS_PACKAGE, ignoreCase = true)) {
            logw("目标包名不是 $BOSS_PACKAGE，跳过")
            return
        }

        val routeCls = findClass(CLS_ROUTE_MAP_ACTIVITY)
        if (routeCls == null) {
            markAnchorFailed("目标类不存在：$CLS_ROUTE_MAP_ACTIVITY（BOSS 版本可能已变更）")
            return
        }

        val goto = locateGotoMethod(routeCls)
        if (goto == null) {
            markAnchorFailed("未找到打开内置地图页的静态入口：$CLS_ROUTE_MAP_ACTIVITY#$METHOD_GOTO_ROUTE_MAP")
            return
        }

        resolveTargets()

        val handle = hookExecutable(goto, exceptionMode = ExceptionMode.PROTECTIVE) { chain ->
            interceptOpen(chain)
        }
        if (handle != null) {
            log("已挂载内置地图页入口：${describe(goto)}")
        } else {
            loge("内置地图页入口挂载失败")
        }
    }

    /**
     * 找静态入口。先按名字 + 「首个参数是 Context」匹配；
     * 名字变了则退化为「该类唯一的 (Context, X) public static 方法」。
     */
    private fun locateGotoMethod(routeCls: Class<*>): java.lang.reflect.Method? {
        routeCls.declaredMethods.firstOrNull {
            it.name == METHOD_GOTO_ROUTE_MAP &&
                java.lang.reflect.Modifier.isStatic(it.modifiers) &&
                it.parameterCount == 2 &&
                Context::class.java.isAssignableFrom(it.parameterTypes[0])
        }?.let { return it }

        val candidates = routeCls.declaredMethods.filter {
            java.lang.reflect.Modifier.isStatic(it.modifiers) &&
                java.lang.reflect.Modifier.isPublic(it.modifiers) &&
                it.parameterCount == 2 &&
                Context::class.java.isAssignableFrom(it.parameterTypes[0])
        }
        if (candidates.size == 1) {
            logw("$METHOD_GOTO_ROUTE_MAP 改名了，按签名命中 ${candidates[0].name}")
            return candidates[0]
        }
        logd("静态入口候选 ${candidates.size} 个：${candidates.joinToString { it.name }}")
        return null
    }

    /** 定位两条弹出路径所需的反射句柄；失败只记日志，拦截体里逐项判空并回退 */
    private fun resolveTargets() {
        navLocationCls = findClass(CLS_NAV_LOCATION) ?: run {
            logw("未找到 $CLS_NAV_LOCATION，主路径不可用")
            null
        }

        buildListMethod = findClass(CLS_AMAP_UTIL)?.declaredMethods?.firstOrNull {
            java.lang.reflect.Modifier.isStatic(it.modifiers) &&
                it.name == METHOD_BUILD_LIST &&
                it.parameterCount == 4 &&
                it.parameterTypes[0] == Context::class.java
        } ?: run {
            logw("未找到 ${CLS_AMAP_UTIL}#$METHOD_BUILD_LIST，主路径不可用")
            null
        }

        resolvePicker()
        resolveQuickNav()

        if (pickerCtor == null && quickNavMethod == null) {
            markAnchorFailed("主路径与兜底路径都不可用，只会回退原生跳转")
        }
    }

    /**
     * 主路径的弹窗类：构造器必须是 (Activity, List, String)，且有无参 public void 显示方法。
     *
     * 该类同时有两个无参公有方法：`b()` 关闭弹窗、`e()` 显示弹窗，二者都匹配
     * 「无参 public void」—— 按方法名 `e` 优先，再退化为「最后一个」（`e` 在 `b`
     * 之后声明）。选错成 `b()` 会让弹窗构造完立刻关闭，表现为「点了没反应」。
     */
    private fun resolvePicker() {
        val picker = findClass(CLS_PICKER_FAST_PATH) ?: run {
            logw("未找到 $CLS_PICKER_FAST_PATH，主路径不可用")
            return
        }
        if (!hasPickerCtor(picker)) {
            logw("$CLS_PICKER_FAST_PATH 构造器已变化，主路径不可用")
            return
        }
        pickerCtor = picker
            .getDeclaredConstructor(Activity::class.java, List::class.java, String::class.java)
            .apply { isAccessible = true }

        val noArgVoids = picker.declaredMethods.filter {
            it.parameterCount == 0 &&
                it.returnType == Void.TYPE &&
                java.lang.reflect.Modifier.isPublic(it.modifiers) &&
                !java.lang.reflect.Modifier.isStatic(it.modifiers)
        }
        showMethod = noArgVoids.firstOrNull { it.name == METHOD_PICKER_SHOW }
            ?: noArgVoids.lastOrNull()

        if (showMethod == null) {
            logw("弹窗类 ${picker.name} 没有无参 public void 方法，主路径不可用")
            pickerCtor = null
        } else {
            log(
                "主路径就绪：${picker.name}#${showMethod!!.name}()" +
                    "（候选：${noArgVoids.joinToString { it.name }}）"
            )
        }
    }

    private fun hasPickerCtor(clazz: Class<*>): Boolean = try {
        clazz.getDeclaredConstructor(Activity::class.java, List::class.java, String::class.java)
        true
    } catch (_: Throwable) {
        false
    }

    /** 兜底路径：`static void X(Activity, double, double, String)` */
    private fun resolveQuickNav() {
        val cls = findClass(CLS_QUICK_NAV_FAST_PATH)
        if (cls != null) {
            cls.declaredMethods.firstOrNull { isQuickNav(it) }?.let {
                quickNavMethod = it.apply { isAccessible = true }
                log("兜底路径就绪：${cls.name}#${it.name}(Activity,double,double,String)")
                return
            }
            logw("${CLS_QUICK_NAV_FAST_PATH} 签名已变化，兜底路径不可用")
        } else {
            logw("未找到 $CLS_QUICK_NAV_FAST_PATH，兜底路径不可用")
        }
    }

    private fun isQuickNav(m: java.lang.reflect.Method): Boolean =
        java.lang.reflect.Modifier.isStatic(m.modifiers) &&
            m.returnType == Void.TYPE &&
            m.parameterCount == 4 &&
            m.parameterTypes[0] == Activity::class.java &&
            m.parameterTypes[1] == java.lang.Double.TYPE &&
            m.parameterTypes[2] == java.lang.Double.TYPE &&
            m.parameterTypes[3] == String::class.java

    private fun interceptOpen(chain: Chain): Any? {
        val context = chain.getArg(0) as? Context
        val param = chain.getArg(1)
        if (context == null || param == null) {
            logw("入口参数异常（context=${context != null}, param=${param != null}），走原生跳转")
            return chain.proceed()
        }

        val activity = unwrapActivity(context)
        if (activity == null) {
            logd("拿不到 Activity（${context.javaClass.name}），走原生跳转")
            return chain.proceed()
        }

        val shown = try {
            showPicker(activity, param)
        } catch (t: Throwable) {
            loge("弹出地图选择失败，回退原生跳转", t)
            false
        }
        if (!shown) return chain.proceed()

        logd("已拦截内置地图页跳转：${summarize(param)}")
        // 原方法返回 void，返回 null 即跳过原跳转
        return null
    }

    /** @return true 表示已弹出选择框 */
    private fun showPicker(activity: Activity, param: Any): Boolean {
        val lat = (readField(param, "latitude") as? Double) ?: return false
        val lon = (readField(param, "longitude") as? Double) ?: return false
        if (lat == 0.0 || lon == 0.0) {
            logw("终点坐标为空（lat=$lat, lon=$lon），走原生跳转")
            return false
        }
        val address = (readField(param, "targetAddress") as? String).orEmpty()

        if (showWithStart(activity, param, lat, lon, address)) return true

        val quick = quickNavMethod
        if (quick != null) {
            quick.invoke(null, activity, lat, lon, address)
            logd("主路径不可用，已走兜底直弹（不带起点）")
            return true
        }
        return false
    }

    /** 主路径：构造起点+终点，取地图列表后构造弹窗 */
    private fun showWithStart(
        activity: Activity,
        param: Any,
        lat: Double,
        lon: Double,
        address: String,
    ): Boolean {
        val ctor = pickerCtor ?: return false
        val show = showMethod ?: return false
        val locCls = navLocationCls ?: return false
        val buildList = buildListMethod ?: return false

        val geoId = (readField(readField(param, "analyticParams"), "geoId") as? String).orEmpty()
        val target = newNavLocation(locCls, lat, lon, address, geoId) ?: return false
        val start = buildStartLocation(locCls, param)

        val list = buildList.invoke(null, activity, start, target, travelMode) as? List<*>
        if (list.isNullOrEmpty()) {
            logw("没有可用的地图 App，走原生跳转")
            return false
        }
        show.invoke(ctor.newInstance(activity, list, address))
        return true
    }

    /** 起点：有住址（status==1）且坐标非 0 才带上，否则传 null —— 与内置页分支一致 */
    private fun buildStartLocation(locCls: Class<*>, param: Any): Any? {
        val home = readField(param, "homeAddress") ?: return null
        val status = (readField(home, "status") as? Int) ?: 0
        val lat = (readField(home, "latitude") as? Double) ?: 0.0
        val lon = (readField(home, "longitude") as? Double) ?: 0.0
        if (status != 1 || lat == 0.0 || lon == 0.0) {
            logd("无住址或坐标为空（status=$status, lat=$lat, lon=$lon），起点留空")
            return null
        }
        val title = (readField(home, "poiTitle") as? String)?.takeIf { it.isNotBlank() }
            ?: FALLBACK_START_NAME
        return newNavLocation(locCls, lat, lon, title, null)
    }

    private fun newNavLocation(
        locCls: Class<*>,
        lat: Double,
        lon: Double,
        name: String?,
        geoId: String?,
    ): Any? = try {
        val obj = locCls.getDeclaredConstructor().newInstance()
        locCls.getMethod("setSlat", java.lang.Double.TYPE).invoke(obj, lat)
        locCls.getMethod("setSlon", java.lang.Double.TYPE).invoke(obj, lon)
        if (name != null) locCls.getMethod("setSname", String::class.java).invoke(obj, name)
        if (!geoId.isNullOrEmpty()) locCls.getMethod("setGoiId", String::class.java).invoke(obj, geoId)
        obj
    } catch (t: Throwable) {
        loge("构造导航坐标失败", t)
        null
    }

    private fun readField(target: Any?, name: String): Any? {
        if (target == null) return null
        return try {
            target.javaClass.getField(name).get(target)
        } catch (_: Throwable) {
            null
        }
    }

    private fun summarize(param: Any): String = buildString {
        append("target=").append(readField(param, "targetAddress"))
        append(" lat=").append(readField(param, "latitude"))
        append(" lon=").append(readField(param, "longitude"))
        append(" start=").append(readField(readField(param, "homeAddress"), "poiTitle"))
    }

    /** Context 可能是包了几层的 ContextWrapper，向上解包找 Activity */
    private fun unwrapActivity(context: Context): Activity? {
        var ctx: Context? = context
        var guard = 0
        while (ctx != null && guard++ < 10) {
            if (ctx is Activity) return ctx
            ctx = (ctx as? ContextWrapper)?.baseContext
        }
        return null
    }
}
