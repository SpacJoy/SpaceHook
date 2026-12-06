package top.spacejoy.spacehook.libhook.base

import java.lang.reflect.Field
import java.util.concurrent.ConcurrentHashMap

/**
 * 反射字段缓存：`Class + 字段名 → Field`。
 *
 * `Class.getDeclaredField()` 每次调用都要逐字段 `memcmp` 比名字，再 `setAccessible(true)`
 * 过一遍 JNI。定时刷新每秒查十几个字段时，这份开销会落在主线程上。
 *
 * 缓存结果与「沿继承链找不到」的否定结果都记下来 —— 字段表在运行期不变，
 * 否定结果不会因为时间推移而失效。
 *
 * 键用 `Class` 对象本身：不同 ClassLoader 里的同名类必须是两条缓存
 * （状态栏插件就是独立 ClassLoader）。
 */
internal object FieldCache {

    /** 「这个类没有这个字段」的占位：ConcurrentHashMap 不允许 null 值 */
    private val MISSING = Any()

    private val cache = ConcurrentHashMap<Class<*>, ConcurrentHashMap<String, Any>>()

    fun find(clazz: Class<*>, name: String): Field? {
        val fields = cache.getOrPut(clazz) { ConcurrentHashMap() }
        fields[name]?.let { return it as? Field }

        var c: Class<*>? = clazz
        while (c != null) {
            try {
                val field = c.getDeclaredField(name)
                field.isAccessible = true
                fields[name] = field
                return field
            } catch (_: Throwable) {
                c = c.superclass
            }
        }
        fields[name] = MISSING
        return null
    }
}
