# SpaceHook 开发进度

> **交接必读**：本文件记录项目的实时状态。每次实质性改动后请更新「变更日志」一节。
> 最后更新：2026-11-08（移除 `com.miui.aod` 注入、移除录音机 `disable_list_autoplay`、按真机新版插件复核 hook 点、修仪表槽位挂载失败）

---

## 一、总体进度

| # | 模块 / 任务 | 状态 | 说明 |
|---|---|---|---|
| 1 | 调研 libxposed API 102 与 Miuix 0.9.4 | ✅ 完成 | 已用 `javap` 从 AAR 提取全部 API 签名，记录于 ARCHITECTURE.md |
| 2 | Gradle 多模块工程骨架 | ✅ 完成 | `common` / `libhook` / `app`，Gradle 9.3.1 + AGP 9.1.0 + Kotlin 2.4.20 |
| 3 | Hook 框架核心（可扩展注册机制） | ✅ 完成 | `SpaceHookEntry` / `BaseHook` / `HookRegistry` / `HookCatalog` |
| 4 | 跨进程配置（RemotePreferences 闭环） | ✅ 完成 | UI 侧 `XposedServiceManager` ↔ Hook 侧 `PrefsBridge` |
| 5 | UI 三页面 | ✅ 完成 | 首页 / Hook 列表 / 设置，基于 Miuix |
| 6 | 4 个 Hook 功能实现 | ✅ 完成 | **已用 jadx 1.5.6 实机反编译全部复核**；`disable_list_autoplay` 修正 1 处失效方法名（`o1`→`q1`） |
| 7 | jadx 反编译链路 | ✅ 完成 | **已切换到 `jadx-headless-mcp`**（无头，32 个工具），端口 8660；CLI 全量反编译 3 个 APK |
| 8 | 编译验证 | ✅ 完成 | `BUILD SUCCESSFUL`，产物 `app/build/outputs/apk/debug/app-debug.apk`（11.7 MB） |
| 9 | 4 个 Hook 的 jadx 复核 | ✅ 完成 | LockColon 9/9 ✅、DeviceCenterSize 4/4 ✅、DisableListAutoPlay 修正 1 处、InstallerRedirect 用稳定框架 API |
| 10 | 真机部署验证 | ✅ **成功** | Xiaomi 25098PN5AC / Android 17(API 37) / LSPosed 2.2.0-it；3 个进程注入成功，Hook 全部装载 |
| 11 | 抖音不裁剪 Hook（移植 douyinnocrop v1.1.0） | ✅ 完成 | 5/5 hook 点经抖音 40.6.0（400601）dexdump 复核；修正原实现 2 个 bug；构建通过，待真机验证 |
| 12 | ADB 调试常亮 Hook（移植 AdbStayAwake） | ❌ 已移除 | 2026-10-29 按需求完整删除（`adb_stay_awake`）：hook 实现 / `HookRegistry` 映射 / `HookCatalog` 元数据与「系统框架」TargetApp / `scope.list` 的 `system` 行全部移除；`HookCategory.SYSTEM_FRAMEWORK` 保留待后续 system_server 功能挂入 |
| 13 | 控制中心卡片排序 / 磁贴卡片自定义（参考 HyperStar） | ✅ 完成 | `cc_card_order`（8 个控制器 `getPriority`）+ `cc_card_tiles`（`QSController#getCardStyleTileSpecs`）；hook 点定位见 HOOKS.md 第 7、8 节 |
| 14 | SoundMan 移植分析 | ✅ 完成 | 两路子代理全量分析（音频核心 + SystemUI 入口）；报告见 `docs/ANALYSIS-SoundMan.md`；**移植未开始**（用户决策：先只出分析报告） |
| 15 | 三合一状态图标 Hook（移植 com.aiden.combinedstatus 1.4.3） | ❌ 已撤销 | 2026-10-03 按需求取消移植：hook 实现 / 绘制层 / 配置 UI / 分析文档全部移除；`HookCategory.STATUS_BAR` 与「状态栏」折叠子菜单**保留**，待后续功能挂入 |
| 16 | 状态栏功耗/温度仪表 `status_bar_meter` | ✅ 完成 | 接管原生 `NetworkSpeedView` 显示功耗 / 电流 / CPU 温度 / 电池温度（最多 4 槽，单行或双行）。真机已验证装载与写入（`Hook 装载成功`、仪表文本正常刷新）；CPU 温度恒 95℃ 的根因（命中 `cpu-hw-trip-*` 阈值节点）已修；**2026-10-29 修掉「跑一段时间后温度行消失」**（系统配置刷新时槽位 `maxLines` 被自身 hook 改成 1，已用「样式通道隔离 + 专道 + 自愈」三层修掉，见变更日志）。参数页为独立整屏页，逐行 −/＋ 步进 + 点数字手动输入（仿 HyperCeiler 的形态重构已于 2026-10-04 回退） |
| 17 | 整屏参数页 `HookParamsScreen` | ✅ 完成 | 新增 `HookParam.FullPage` 标记 + 通用整屏参数页（仿「控制中心卡片排序」形态）；`status_bar_meter` 改用该页，列表内联弹窗不再承载它的 10 个参数 |
| 18 | 状态栏实时网速 `status_bar_speed` | ✅ 完成 | 从仪表里拆出的独立开关（用户需求：网速与功耗分开设置）。与 `status_bar_meter` 共用原生显示位：显示引擎抽到 `StatusBarMeterHookBase` + `StatusBarMeterState`，两个 Hook 各只提供一个文本贡献者，同时开启时按序合并。参数页与仪表共用同一个独立整屏页（仿 HyperCeiler 的形态重构已于 2026-10-04 回退） |
| 19 | 参数页形态重构（仿 HyperCeiler） | ❌ 已回退 | `HookParam` 曾新增 `Toggle`（开关）/ `group`（分组标题）/ `dependsOn`（依赖某开关，关时置灰）/ `IntRange.unit`（显示单位），`HookParamsScreen` 重写为「总开关卡 + 分组参数卡 + 底部按钮」，行按类型渲染成开关行 / 下拉行 / 滑条行。真机验证曾通过（`分发完成：成功 6 / 共 6`），但**用户要求回退**（2026-10-04，显示不正常）：4 个 UI 文件退回重构前的逐行形态，`HookParam` 的 4 个新成员一并移除；**hook 层未受影响** |
| 20 | 网易云音乐 `cloudmusic_no_smartplay_loading` | ⚠️ 修复待复测 | 去掉心动模式加载弹窗（黑底 + 红心动画 +「正在打开心动模式...」）。**9.6.13 上失效两次**：①类名漂移 `activity.ha`→`ma`（已用锚点解决）②同类功能被编译出**两份实现**（`activity.ma` + `i1.c` 桥接），只挂一份会漏。当前改挂上游唯一入口 `showAIModeLoadingDialog`，并遍历所有声明该方法的类逐个挂；离线 dex 已核对，待真机复测 |
| 21 | 时钟闹钟操作 `alarm_swap_snooze_dismiss` / `alarm_swipe_dismiss_distance` | ✅ 完成 | 两个独立开关：①交换「上滑关闭」与「点击延迟提醒」（文案同步：按钮→「关闭闹钟」、底部→「滑动延迟提醒」）②加长上滑距离（阈值 30~90% 可调，默认 60%，并禁用快速一甩通道）。真机验证：按钮关闭、上滑延迟（排到 1 分钟后）、10% 回弹、64% 放行 |
| 22 | 录音机 `disable_list_autoplay` | ❌ 已移除 | 2026-11-08 按需求完整删除：hook 实现 / `HookRegistry` 映射与 import / `HookCatalog` 的 `HookMeta` 与「录音机」`TargetApp` / `scope.list` 的 `com.android.soundrecorder` 行 / 文档全部同步。`HookCategory.SOUND_RECORDER` 保留待后续功能挂入。**移除原因**：录音机升到 8.1.10 后混淆名漂移（`N#z` 已不在该类），且 8.1.10 原生只在「AI 搜索分片」路径才 `playback_auto=true`，普通点击本就不自动播放，功能已无必要 |
| 23 | 小窗帧率上限 `freeform_fps_limit` | ❌ 已移除 | 2026-11-22 按需求完整删除：hook 实现（`rules/system/` 目录一并删）/ `HookRegistry` 映射、import 与分组注释 / `HookCatalog` 的 `HookMeta` 与「系统框架」`TargetApp` / `scope.list` 的 `system` 行（并把误改的引号格式还原）/ 文档全部同步。`HookCategory.SYSTEM_FRAMEWORK` 保留待后续功能挂入。**移除原因**：只压整屏刷新率上限无法根治小窗发热——小说类窗口静止时 app 本就不出帧，发热来自合成器每帧重算的模糊/阴影层；真要精细控制得改 `WindowState.mFrameRateVote`，收益也不覆盖主要场景，用户判定不值得留 |
| 24 | 游戏帧率锁定 `joyose_fps_lock` | ⚠️ 待真机验证 | Hook Joyose 2.5.38（`com.xiaomi.joyose`，`/system/app/Joyose`）的 5 个帧率落点：广播出口 `k#a(String,int,Context)`、上游 `k#m(Context,String,int)`、`/data/system/mcd/df` 双写通道 `w#h` / `w#i`、外部 Binder 入口 `regulateGameFpsByMiFT(String,int)`。只改帧率、不动 CPU/GPU，靠「Joyose 下发值覆盖 PowerKeeper 的 DisplayModeSpecs」抵消内核 `display-fps` 冷却设备的降帧。新增 `HookCategory.GAME_PERFORMANCE`（平铺展示，不改 UI）+ 「Joyose」`TargetApp`（SYSTEM）+ `scope.list` 的 `com.xiaomi.joyose`。构建通过、已覆盖安装，**待真机验证** |
| 25 | 全局刷新率锁定 `powerkeeper_fps_lock` | ⚠️ 待真机验证 | Hook 电量和性能 4.2.00（`com.miui.powerkeeper`，`/system_ext/app/PowerKeeper`）的 `DisplayFrameSetting` 7 个点：主收口 `setScreenEffect(String,int,int)`、下游 `setScreenEffectInternal(int,int,String)`、场景引擎 `applyFpsViaPowerkeeper(int)`、温控入口 `setScreenEffect(int,int)`、异步 `setFpsAync` 两个重载、用户上限 `getUserFps()`。Joyose 只管游戏且发完广播就撒手，真正改显示器刷新率的是 PowerKeeper，所以全局锁帧必须挂这里。新增「电量和性能」`TargetApp`（SYSTEM）+ `scope.list` 的 `com.miui.powerkeeper`（现 9 行）。构建通过、已覆盖安装，**待真机验证** |

---

## 二、已完成的工作（明细）

### 2.1 工程骨架

- 根配置：`settings.gradle.kts`（阿里云镜像优先）、`gradle.properties`、`gradle/libs.versions.toml`
- 模块：`:common`（Android Library）、`:libhook`（Android Library）、`:app`（Application）
- 关键版本：Gradle **9.3.1**、AGP **9.1.0**、Kotlin **2.4.20**、Compose Multiplatform **1.12.0**、
  Miuix **0.9.4**、libxposed api **102.0.0**、compileSdk **37** / minSdk **26**

### 2.2 libxposed 模块声明

- `libhook/src/main/resources/META-INF/xposed/module.prop` → `minApiVersion=102` / `targetApiVersion=102`
- `.../java_init.list` → `top.spacejoy.spacehook.libhook.SpaceHookEntry`
- `.../scope.list` → 6 个包名

### 2.3 Hook 框架核心

| 类 | 职责 |
|---|---|
| `SpaceHookEntry` | `XposedModule` 入口；`onModuleLoaded` 初始化日志与配置桥；`onPackageReady` / `onSystemServerStarting` 按包名分发 |
| `BaseHook` | Hook 工具基类：`findClass` / `before` / `replace` / `hookAllMethods` / `hookConstructor` / `setField` / `callMethod` … |
| `HookRegistry` | `hookId → () -> BaseHook` 工厂映射 |
| `HookContext` | 运行时上下文（包名、进程名、ClassLoader、module、isSystemServer） |
| `XLog` | 统一日志（走 `module.log()`，可用 `adb logcat` + LSPosed 日志查看） |
| `PrefsBridge` | 读取 RemotePreferences；四级开关判定；回写「已生效」状态 |
| `ClassLoaderUtils` | 反查 `ActivityThread.mPackages` 拿到 MIUI plugin 的子 ClassLoader |

### 2.4 UI（Miuix）

- **首页**：激活状态大卡（含未激活引导）、框架信息、设备信息、**已生效进程列表**、功能概览
- **Hook 列表**：按目标 App 分组；App 头部 = 总开关（一键禁用该 App 全部 Hook）；展开 = 各 Hook 独立开关 + 描述 + 「已生效」圆点
- **设置**：通用（总开关/安全模式/调试模式）、Hook 列表选项、外观（主题/主题色/字体大小）、实验性功能（预测性返回/模糊/热重载）、关于
- 主题支持 6 种模式（含 Monet），字体缩放 80%~160% 实时生效，主题色用 `ColorPicker` 选择

---

## 三、已知问题 / 风险

| 级别 | 问题 | 处理建议 |
|---|---|---|
| ✅ 已解决 | ~~4 个 Hook 的类名/方法名来自**旧 BeanShell 脚本**，未用 jadx 复核~~ → **10 个 Hook 的 hook 点已全部实测验证**（2026-09-26 ~ 2026-10-04） | 复核明细见 `docs/HOOKS.md` 各节 |
| ✅ 已解决 | ~~123云盘真实包名未知~~ → 确认为 **`com.mfcloudcalculate.networkdisk`** | 已回填 `HookCatalog.targetApps` / `installer_redirect.targetPackages` / `scope.list`；命令：`aapt2 dump badging` |
| ✅ 已废弃 | ~~jadx-ai-mcp 插件（`127.0.0.1:8650`）请求无响应~~ | 2026-10-03 起不再使用 jadx-ai-mcp 插件（8650 作废）；jadx-GUI 不再打开，`jadx-gui-1.5.6-all.jar` 恢复保留但仅以 CLI 模式调用 |
| 🟡 中 | `BaseHook.replace()` 的返回值语义依赖「try 块最后表达式」 | 已实现并加注释，改动时注意不要破坏 |
| 🟡 中 | `DeviceCenterSizeHook` 依赖 MIUI plugin 子 ClassLoader，机型差异大 | 需要真机验证；失败时看 `ClassLoaderUtils` 的日志 |
| 🟢 低 | 未做 `miuix-blur` 模糊效果接入（`blurEnabled` 开关已预留但未实装） | 后续可加 `miuix-blur-android` 依赖 |
| 🟢 低 | 「热重载」开关只写配置，UI 未接 `XposedService.hotReloadModule` | 可在设置页加显式「立即重载」按钮 |
| 🔴 高 | **短时间内反复重启系统界面会让 LSPosed 进安全模式** | 安全模式**按进程生效，且作用于该进程下的全部模块** —— `com.android.systemui` 崩一次，**所有**模块在它里面都被跳过，不只是肇事那个。KeiMi 有自己的安全模式并会打日志（`Safety mode triggered by com.android.systemui; all KeiMi feature behavior is paused`），**本项目会被静默跳过、一行日志都没有** —— 「模块日志完全不见」本身就是安全模式的特征，不要误判成「代码没生效」。解除方式：**重启手机**。**验证前先自检**：在 LSPosed 持久日志 `/data/adb/lspd/log/modules_*.log`（root 读）里搜当前会话 id 的 `SpaceHook 已注入`；**搜不到就说明模块没加载，此时不要改代码，先重启**。验证时一次 `killall com.android.systemui` 就够，不要反复试错；不要依赖只有 15~30 秒的 logcat 缓冲 |
| ✅ 已解决 | ~~承载视图 `layoutParams.width` 被改成 `MATCH_PARENT`，导致状态栏「靠右侧闪烁」+「右侧空隙太大」~~ | `MiuiStatusIconContainer.onLayout` 用 `x = 右内容边 - NetworkSpeedView.getNetworkSpeedWidth()` 摆子视图，而有内容时 `getNetworkSpeedWidth()` 直接返回 `getWidth()` ⇒ 满宽视图被算到容器左边界、下一轮又摆回右侧（闪烁），余量全落在右边（空隙）。**承载视图必须保持 `WRAP_CONTENT`**（原生 `IconManager.onCreateLayoutParams` 给的就是 `-2`）；间隙用视图自己的 `paddingStart/paddingEnd` 表达。见 `StatusBarMeterHookBase.applyStructure()` KDoc |

---

## 四、设计决策记录

| 决策 | 选择 | 理由 |
|---|---|---|
| Hook 实现方式 | **编译期 Kotlin**，非脚本热加载 | 用户明确要求「LSPosed 官方推荐的、性能最好的方案」。libxposed API 102 原生调用零反射开销 |
| 旧脚本处理 | **仅作线索，用 jadx 重新实现** | 用户明确选择；旧脚本是 BeanShell，机制与新 API 差异大 |
| 扩展方式 | 改模块代码新增，而非模块内导入脚本 | 用户明确选择；保证类型安全与性能 |
| 模块拆分 | `common` / `libhook` / `app` 三层 | `common` 被 UI 进程加载，必须与 libxposed 解耦，否则 UI 会 `NoClassDefFoundError` |
| 配置存储 | LSPosed **RemotePreferences** | 官方推荐的跨进程方案；避免 `/sdcard` 分区存储限制 |
| 注册机制 | 显式 `HookRegistry` 映射，而非注解扫描 | 避免引入 lsparanoid 等注解处理器；类加载时机可控 |
| 作用域声明 | 静态 `scope.list` 文件（`staticScope=false`） | 允许用户在 LSPosed 里自行增减作用域 |

---

## 四之二、jadx 复核结论（2026-09-26）

工具链换成 **`jadx-headless-mcp` v1.1.1**（`D:/Otheapps/Jadx-MCP/jadx-headless-mcp-v2.jar`）——
相比 embed 在 GUI 里的 jadx-ai-mcp，它可无头运行、单进程、走 Streamable HTTP。

启动要点（踩过的坑）：
- **必须设 `JADX_CACHE_DIR`**（默认 `E://JADX_CACHE_DIR` 不存在会报错）
- **端口用 8660**，避开 jadx-ai-mcp 插件的 8650
- 客户端脚本已内置，见 `tools/jadx_mcp_cli.py`
- 已写入 `~/.workbuddy/mcp.json`

| APK | 反编译类数 | 复核结论 |
|---|---|---|
| 系统界面 17.03.260226.r | 30,160 | `lock_colon` **9/9 hook 点全部正确** |
| 系统界面组件 18.3.2.22.0 | 4,525 | `device_center_size` **4/4 hook 点全部正确** |
| 录音机 8.1.5-779121d13 | 5,385 | `disable_list_autoplay` **修正 1 处**：`ContentFragment#o1` 已失效，实为 **`q1`** |

### 修正详情（disable_list_autoplay）

旧 BeanShell 脚本记录的 `ContentFragment#o1(Bundle)` 在当前版本**已不存在**，
真实播放入口是 **`q1(Bundle)`**（`ContentFragment.java:2028`，方法体首行日志即 `"startPlayback"`）。
实现改为「候选名列表 + 自动探测」：`listOf("q1", "o1", "p1", "startPlayback")`，
兼顾当前版本与历史版本。

### 复核中发现的通用经验

1. **内联嵌套类型没有独立文件**：`$Companion` / `$Mode` 被 jadx 内联在外层 `.java` 里，
   不要因为找不到独立文件就判定"类不存在"（`DeviceCenterEntryViewHolder$Mode` 实际在 L76）
2. **参数个数要以实测为准**：`changeMode` 实际是 4 个参数（`Mode, boolean, boolean, boolean`），
   不是 1 个
3. **优先改非 final 字段**：`ClockStyleInfo.isColonShow` 是 `public final`，
   Android 10+ 反射改写 final 可能失效；本实现改为改 `ClockBean.isColonShow`（private 非 final）
4. **搜字符串常量比按类名猜可靠**：混淆名会变，但 `"playback_auto"` 这类业务字符串稳定

详见 `docs/HOOKS.md`。

---

## 四之三、真机验证结果（2026-09-27 凌晨）✅

**设备**：`Xiaomi 25098PN5AC` / **Android 17 (API 37)** / arm64-v8a
**框架**：**LSPosed 2.2.0-it**（支持 API 102，与模块声明完全匹配）
**连接**：无线 ADB `192.168.31.5`

### 注入与装载日志（来自 LSPosed 日志，决定性证据）

```
# com.android.soundrecorder（含 :remote 子进程）
[com.android.soundrecorder] SpaceHook 已注入：framework=LSPosed 2.2.0-it (API 102)
[com.android.soundrecorder] PrefsBridge 已接入，prefs=true
[com.android.soundrecorder] 匹配到 1 个 Hook：disable_list_autoplay
[com.android.soundrecorder] 已挂载列表点击标记：N#z(View, int)
[com.android.soundrecorder] 已挂载播放入口：ContentFragment#q1      <-- 复核结论被证实
[disable_list_autoplay] Hook 装载成功 @ com.android.soundrecorder
[com.android.soundrecorder] 分发完成：成功 1 / 共 1

# com.android.systemui
[com.android.systemui] SpaceHook 已注入：framework=LSPosed 2.2.0-it (API 102)
[com.android.systemui] PrefsBridge 已接入，prefs=true
[com.android.systemui] 匹配到 1 个 Hook：lock_colon
[lock_colon] Hook 装载成功 @ com.android.systemui
[com.android.systemui] 分发完成：成功 1 / 共 1
```

### 验证到的关键能力

| 能力 | 结果 |
|---|---|
| 模块被 LSPosed 识别并激活 | ✅ 首页显示「模块已激活」 |
| API 102 兼容性 | ✅ LSPosed 2.2.0-it + 模块 targetApiVersion=102 |
| 注入到目标 App 进程 | ✅ `com.android.systemui`、`com.android.soundrecorder`（含 :remote） |
| 注入到 system_server | ✅ |
| **跨进程配置桥（RemotePreferences）** | ✅ `PrefsBridge 已接入，prefs=true` |
| 类定位（宿主 ClassLoader） | ✅ 目标类全部找到 |
| **候选名自动探测** | ✅ 在候选中命中 `q1` 并成功挂载 |
| Hook 挂载（拦截器链） | ✅ lock_colon 9 个点、disable_list_autoplay 2 个点全部成功 |
| 三页面 UI 渲染 | ✅ 首页 / Hook 列表 / 设置 全部正常（截图见 `docs/screenshots/`） |

### 已知的小问题

| 级别 | 问题 | 说明 |
|---|---|---|
| 🟢 低 | 首页「已生效功能」计数显示 0 | Hook 侧 `markActive()` 写入的 RemotePreferences 键，UI 侧需重进页面才会刷新；功能本身正常 |
| 🟢 低 | `InstallerX` 在列表里显示「0 个功能」 | 它在 `targetApps` 里只是「改道目标」的说明性条目，可考虑移除或改为不显示 |
| 🟢 低 | `com.miui.voiceassist` 被注入 | 该包不在模块 `scope.list` 中，应为 LSPosed 侧用户勾选所致，无副作用 |

---

## 四之四、UI 改版与功能调整（2026-09-27 凌晨）

### 本轮完成

| # | 改动 | 说明 |
|---|---|---|
| 1 | **Hook 页分层** | 一级＝系统应用；二级＝用户应用（入口**置顶**） |
| 2 | **用户应用列表** | 只列出 `HookCatalog` 中**已配置 Hook** 的应用；已安装的置顶并标注「已安装 / 未安装」 |
| 3 | **录音机改归用户应用** | 虽在系统分区，但属「功能型应用」而非系统框架 |
| 4 | **单独重启应用** | 每个应用卡片右上角 ⟳ 按钮 → **确认弹窗** → 重启 → **Toast 提示**。避免为改一个 Hook 重启整个作用域（尤其系统界面） |
| 5 | **首页 Root 状态** | 框架信息卡新增「Root 权限」行，可点击检测 / 申请授权 |
| 6 | **首页重设计** | 参考 **InstallerX Revived**（`MiuixHomePage.kt`）与 **HyperIsland** 的首页：大状态卡（状态色底 + 右下角 170dp 超大图标 + Tilt 按压反馈）+ 两张等宽统计卡 |
| 7 | **移除 installer_redirect** | 用户已有其他模块实现该功能（后又按要求恢复，见下方说明） |
| 8 | **「已生效」改用本地记录** | Hook 侧写 RemotePreferences 实测不可用，改为 UI 侧在读取 `getRunningTargets()` 时把进程名记入本地 SharedPreferences |

### 关于 installer_redirect 的最终状态

用户先要求移除（因已有其他模块实现），随后又要求**加回来**，但强调：
**目标安装器（InstallerX Revived）不需要加入作用域** —— 它只是改道的**接收方**，
被拦截的是**发起方**（123云盘）。因此：

- ✅ 保留 `installer_redirect` Hook 与 123云盘目标应用
- ✅ `scope.list` 含 `com.mfcloudcalculate.networkdisk`
- ❌ **不**登记 InstallerX 的 TargetApp，**不**加入 scope

### 参考项目（本地检出，**只登记、不更新**）

> **完整清单见 `AGENTS.md` 第 6 节「参考项目」**（9 个项目 + origin + 本地最后提交快照）。
> 这里不重复表格，避免两处漂移。
>
> ⚠️ 全部在 `D:/Code/Android/Projects/Referenzprojekt/` 下（2026-10-02 从 `OSHook/references` 迁来）：
> HyperCeiler / HyperStar / HyperIsland / InstallerX-Revived / janus / SignHook / Capsulyric / SoundMan / AdbStayAwake
> （AdbStayAwake 对应的 `adb_stay_awake` 功能已于 2026-10-29 移除，参考目录本身保留）。
> **部分可能落后上游**（`InstallerX-Revived` 是 tarball 快照、无 git 历史），作者有空再自行 `git pull`。
> 文档里的「最后提交」只是**登记那一刻的快照，不要据此断定版本** —— 用之前先 `git log -1` 核对。

获取方式（国内网络）：

| 项目 | 方式 |
|---|---|
| git 检出的 6 个（HyperCeiler / HyperStar / HyperIsland / janus / SignHook / Capsulyric） | 本地已有，直接用；更新自行 `git pull` |
| InstallerX Revived | `curl --noproxy '*' "https://gh-proxy.com/https://github.com/wxxsfxyzm/InstallerX-Revived/archive/refs/heads/main.tar.gz"`（`git clone` 会因 schannel 吊销检查失败） |
| **HyperCeiler 发布版 APK** 2.10.166-55d51aa8d-r4667 | 本地已有 `D:/Code/Android/APK/Hook/HyperCeiler_2.10.166-55d51aa8d-r4667.apk`（`com.sevtinge.hyperceiler`）→ 已反编译到 `APK/out/hyperceiler`（3,999 类，`--no-res`）。**查目标类名用源码**（明文），APK 只看类结构 |

关键参考文件：`app/src/main/java/com/rosan/installer/ui/page/miuix/settings/home/MiuixHomePage.kt`

> HyperCeiler 使用注意（详见 `AGENTS.md` 第 6 节）：发布版做过 **lsparanoid 字符串混淆**，
> 目标类名 grep 不到（都是 `Deobfuscator...getString(-1565086082435137L)`）；Hook 实现也不在
> `hooker/`（那是设置界面）而在 `libhook/rules/`。

---

## 四之五、device_center_size 目标进程修正（2026-09-27）✅

### 问题
`device_center_size` 原先登记的目标进程是 `miui.systemui.plugin` —— **错的**。

### 原因（用户指正 + 旧脚本 diag.txt 佐证）
「系统界面组件」(miui.systemui.plugin) 是 SystemUI **动态加载的插件 APK**，
**不作为独立进程运行**；devicecenter 那些类由 **SystemUI 自己创建的 ClassLoader** 加载。
因此必须注入 **`com.android.systemui`**，在 SystemUI 进程内找那条子 loader。

> 旧脚本 `DeviceCenterSize/diag.txt` 记录过这个坑：在错误位置 `Class.forName` 全部失败
> ```
> loader#0 : PathClassLoader[zip file ".../MiuiSystemUI.apk"]
>       FAIL miui.systemui.controlcenter.panel.main.devicecenter.entry.DeviceCenterEntryViewHolder$Mode
> !! ClassLoader 里没有 miui.systemui.plugin 的代码，hook 不会生效
> ```

### 修正内容
| 项 | 修正 |
|---|---|
| `HookMeta.targetPackages` | `miui.systemui.plugin` → **`com.android.systemui`** |
| `targetApps` | 移除 `miui.systemui.plugin` 条目；`com.android.systemui` 的 note 更新为「也承载系统界面组件的插件代码」 |
| `scope.list` | 移除 `miui.systemui.plugin` |
| ClassLoader 查找 | 改为**三级**：主 loader → hint 反查 → 无 hint 全量反查 |

### 验证结果 ✅
```
[com.android.systemui] [device_center_size] Hook 装载成功 @ com.android.systemui
```

---

## 四之六、导航改用 Miuix `miuix-nav`：顶层整屏路由 + Y 轴转场（2026-09-27）

> 依据已安装的 **`miuix-style` skill**（`~/.agents/skills/miuix-style`）的三条要求：
> ① 复用组件库 ② 子页面层级放顶层 ③ 动画用 Miuix 的 Y 动画。

### 问题（上一版实现的不足）
`PredictiveBackStack` 是**自己手写**的：`graphicsLayer` + `PredictiveBackHandler` 手算位移/缩放/蒙层，
并且它嵌在 `MainScreen` 的 `Scaffold` **内容区内** —— 于是子页面切换时**顶栏与底部页签纹丝不动**，
只有中间内容在动，不是真正的「整屏子页面」。

### 改法
| 项 | 内容 |
|---|---|
| 依赖 | 新增 `top.yukonga.miuix.kmp:miuix-nav-android:0.9.4`（version catalog 里本就预留了 `miuix-nav`） |
| 新增 | `app/.../ui/SpaceHookNavHost.kt` —— 顶层路由 + `NavDisplay` 宿主 |
| 路由 | `Route.Main`（三页签外壳）/ `Route.UserApps`（二级）/ `Route.HookConfig(hookId)`（三级） |
| 整屏图层 | 每个路由**自带 Miuix `Scaffold`**（`SubPageScaffold` = `SmallTopAppBar` + 返回键）；子页面覆盖整屏，含原先底部页签的位置 |
| Y 轴动画 | `transition = NavTransitions.Modal`（库自带：`translationY = progress × height`，自下而上滑入） |
| 跟手返回 | 用库**内置**的预测性返回 / 边缘侧滑（`PredictiveBackHandlerWithSessions` + `navSwipeDismissImpl`），删除 240 行手写实现 |
| 下滑关闭 | `entry(swipeDismiss = NavSwipeDirection.TopToBottom)`：与 Y 位移同轴；库的仲裁是「子级优先」，不会抢列表滚动 |
| 开关 | 「预测性返回动画」= `Modal` ↔ `None`（关闭即立即切换）；改走新增的 `FeatureState`（Compose 状态），在设置页关掉**当场生效**，不必重启 App |
| 复用组件 | 子页面的「← 返回」卡片全部删掉，改用 `SmallTopAppBar(navigationIcon = 返回键)`；参数页副标题进 `subtitle` |
| 删除 | `app/.../ui/PredictiveBackStack.kt`（自研转场，已被组件库取代） |

### ⚠️ 踩坑：Miuix 0.9.4 的 class 文件是 **JVM 21**
`NavEntryBuilder.entry { }` 是 **inline** 函数，宿主模块 `jvmTarget = 17` 时报：
`Cannot inline bytecode built with JVM target 21 into bytecode ... JVM target 17`。
→ `:app` 的 `compileOptions` + `jvmTarget` 一并升到 **21**（`common` / `libhook` 仍为 17，不影响）。
可用 `class major = 65` 自行核对任何 Miuix AAR。

### 自检
- `BUILD SUCCESSFUL`
- 用 skill 自带脚本扫描：`inspect-project.ps1` 已识别 `miuix-nav-android`；
  `check-miuix-style.ps1` → **0 error / 3 warning / 3 info**（warning 均为既有的硬编码色值等，非本次引入）
- 真机复测待设备重新连上无线调试（本轮 adb 掉线）

---

## 四之七、预测性返回（Predictive Back）动画（2026-09-27）✅ 真机已验证

### 问题
Hook 页的二级/三级页面侧滑返回时**没有任何跟手动画**，松手后才整页切换；
设置里的「预测性返回动画」开关（`exp_predictive_back`）此前只是**空开关** ——
只有 UI 侧写入，Hook 侧从未读取，也没有任何代码消费。

### 原因
1. 三个子页面用的是普通 `androidx.activity.compose.BackHandler` —— 只处理「返回」这个动作，
   拿不到手势进度，页面自然不会跟手；
2. 页面之间是 `when { ... }` 直接替换，**上一个页面根本不在组合树里**，
   即使拿到进度也没有「上一级」可露出；
3. 清单里没有 `android:enableOnBackInvokedCallback`（API 33/34 上必须显式开启；
   API 35+ 目标版本默认开启，但显式声明可覆盖低版本）。

### 实现
| 项 | 内容 |
|---|---|
| 新增 | `app/.../ui/PredictiveBackStack.kt` —— 预测性返回页面栈容器 |
| 手势 | `PredictiveBackHandler`（activity-compose）收集 `BackEventCompat.progress`，进度 0→1 = 返回 |
| 动画 | 上层页面 `translationX = progress × 宽度`（跟手）；下层页面 `scale 0.92→1` + 变暗 `0.28→0` + 圆角 `22dp→0` |
| 提交/取消 | 提交 → 220ms 内顺势滑出再切换层级；取消 → `spring` 弹回原位 |
| 前进 | 层级变深时复用同一条曲线、方向相反（`remember(depth)` 初值取 1），进入下一级也有滑入动画 |
| 页面内返回按钮 | 通过 `front(goBack)` 拿到同一条动画的回调，与侧滑返回观感一致 |
| 触摸隔离 | 下层页面用 `pointerInput` 在 `Initial` 阶段吃掉事件，避免「透过当前页点到上一级」 |
| 层级 | Hook 页 0=一级（系统应用）/1=二级（用户应用）/2=功能配置页；`depth == 0` 时不拦截返回键（交给系统退出应用） |
| 开关 | 「设置 → 实验性功能 → 预测性返回动画」现在**真正生效**（关闭 = 立即切换，等价旧行为），summary 文案已同步更正 |
| 清单 | `<application android:enableOnBackInvokedCallback="true">` |

改动文件：`app/.../ui/PredictiveBackStack.kt`（新增）、`app/.../ui/screens/HookListScreen.kt`、
`app/.../ui/screens/SettingsScreen.kt`、`app/src/main/AndroidManifest.xml`、`common/.../HookPrefs.kt`。

### 验证
- 构建：`BUILD SUCCESSFUL`，覆盖安装 + 重启 App
- 真机（25098PN5AC / Android 17 / API 37）：侧滑返回**跟手生效** ✅（用户确认）
- 截帧复核：前进/返回过程中可截到「上层页面半滑出、下层页面缩小变暗」的中间帧

---

## 五、变更日志

### 2026-12-06 按 simpleperf 采样报告优化状态栏仪表的 CPU 开销

线上 SystemUI 采样（60 秒 / 2000Hz / 3790 样本）显示最热的链路是
`StatusBarMeterHookBase$tick$1.run`，而它是 `status_bar_speed` 抢到 `claimInstaller()`
安装权后启动的定时器（`status_bar_meter` 当时是关的）。tick 内部的主要开销四处：

1. **`applyLayout` 无条件调 `setSingleLine(false)`**（`StatusBarMeterHookBase.kt:780,782`）。
   `TextView.setSingleLine(false)` 内部会把 `maxLines` 改写成 `MAX_VALUE` 并 `requestLayout`，
   紧接着下一行的 `maxLines = 1` 又是一次 —— 每秒**两次**整帧重排，一路 `requestLayout` 冒泡到
   `NotificationShadeWindowView` → `scheduleVsync`，文本没变也照跑。改为先判后写。
2. **往不可见实例写文本**。登记表里通常有 8 个 `NetworkSpeedView`（状态栏 / 息屏 / 下拉栏各一份，
   还有 XML 膨胀出的副本），tick 每秒往全部 8 个写文本、每个都触发布局链，而屏幕上只有 1 个可见。
   循环里加 `if (!view.isShown) continue`；不可见的实例下次可见时自然由下一个 tick 补上（≤1 个周期）。
3. **反射字段没缓存**。`BaseHook.getField` / `setField` 和 `MeterSlot` 里同名方法每次都
   `getDeclaredField` + `setAccessible`，逐字段名称比对再过 JNI，每秒十几次。
   新增 `libhook/.../base/FieldCache.kt`：`ConcurrentHashMap<Class, ConcurrentHashMap<String, Field>>`，
   连「沿继承链找不到」的否定结果一起缓存（字段表运行期不变，否定结果不会失效）。
   键用 `Class` 对象本身 —— 状态栏插件是独立 ClassLoader，同名类必须分开缓存。
4. **电池粘性广播每秒读一次**。`registerReceiver(null, ACTION_BATTERY_CHANGED)` 是一次跨进程调用，
   而电量 / 温度 / 充电状态变化很慢。缓存窗口从硬编码 1 秒改为 `BATTERY_CACHE_MS = 3000L`。
   另外 `powerSupplyDir()` 每次都扫 5 个候选目录、每秒被调两次（功耗 + 电流各一次），
   改为结果缓存（空串代表「扫过、确实没有」，避免每秒重扫）。

**报告里两条建议没采纳**：①「writeText 前比对文本」已经在做（`StatusBarMeterHookBase.kt` 里
`if (number.text?.toString() != left)`）；②「网速缓存提到 800~1000ms 能砍掉 tick 里 40% 开销」不对 ——
tick 必须每秒取一次新样本才能算速率，缓存再长也省不掉那次 Binder 调用，只会让速度值失真。

### 2026-12-04 `status_bar_meter` 页面上的配置全部实时生效（垂直偏移、固定宽度、左右外边距）

`applyStyle()` 对槽位视图是**提前 return** 的：只转发字号、字重、对齐三项，垂直偏移、固定宽度、
左右外边距从来没落到槽位视图上。而 `MeterSlot.write()` 每秒还会把 `translationY` 归零
（那是为了抵消原生 `updateResources$15()` 写的负偏移），所以就算哪条路径设过偏移也会被抹掉。

修法是把这三项做成槽位自己的盒子样式通道 `MeterSlot.applyBox(fixedWidthDp, verticalOffsetDp)`：
- **作用对象是槽位视图本身**（容器的直接子 View），不是内部 TextView。`minimumWidth` 只有设在
  直接子 View 上才参与 `MiuiStatusIconContainer` 的排布；`translationY` 放在内部框上会被
  `resetTranslationY()` 常驻归零。
- 左右外边距并进 padding：槽位用不了 `layoutParams` margin（容器的 `onLayout` 不读它，
  只按「子 View 宽度 + padding」累加 `translationX` 排位置），所以「左/右空隙」与「左/右外边距」
  合并成同一个 padding 值。
- padding 也改由 `applyBox` 每秒重写（原来只在 `attachTo` 里写一次），否则改空隙要等状态栏重建才生效。
- 符号沿用网速那条：`translationY = -dp(verticalOffsetDp)`，同一个设置项在两处挪的方向一致。

已确认系统侧不会覆盖：`MiuiStatusIconContainer` 全文没有任何 `setTranslationY` 调用，
只 `childAt.layout(0, y, w, h)` 摆垂直位置，`translationY` 完全由我们控制。

### 2026-12-04 `status_bar_speed` 字号/排布改完即生效，不用重启 SystemUI

网速显示在原生 `NetworkSpeedView` 上，它的字号、字重、对齐、边距只在三种时机被套用：视图创建
（`onViewReady`）、系统改字号或主题（`STYLE_REFRESH_METHODS`）、原生 `updateResources` 之后。
用户在设置里拨字号这三个都不会发生，所以只能重启 SystemUI 才看到变化。功耗仪表没这问题——它走独立槽位，
每秒刷新时都会重新写一次字号。

修法：tick 里每次刷新前对一次「样式指纹」（字号、字重、对齐、固定宽度、左右边距、垂直偏移、排布），
变了才对每个原生视图重跑 `applyStyle`。

关键是**指纹一轮只比一次、放在视图循环外面**：`applyStyle` 结束会把指纹更新成新值，如果放在循环里逐个
视图判断，第一个视图套完指纹就变了，后面的视图会被当成「没变」跳过。

也不能无条件每秒 `applyStyle`：`setTextSize` / `layoutParams` / `translationY` 每一步都触发
`requestLayout`，每秒来一遍等于让状态栏持续重排。

### 2026-12-04 网速「转 MB 阈值」可选 + `logd` 全项目统一受调试模式控制

**一、网速转 MB 的阈值做成设置项**

`status_bar_speed` 原来写死 `kb >= 1024.0` 才换 MB，于是 900 多 KB 时状态栏上挂的是一串三位数
加小数点的 `984.3KB/s`，比换成 `0.96MB/s` 宽得多。现在阈值可调（`UnitThresholdKb`）：
- `StatusBarSpeedHook` 的 `rateParts()` 判据改成 `kb > unitThresholdKb`
  （`unit_threshold_kb` → `DEFAULT_UNIT_THRESHOLD_KB = 1023`），1023 表示「攒满 1MB 才换」，
  这样 999KB 不会被抹成 `1.0MB` 误导人。
- 新增配置项「转 MB 阈值」，三个档位：`大于 99 KB` / `大于 999 KB` / `满 1 MB`（默认），
  与电流的「电流转 A 阈值」是同一套 UI 形态。

**二、`logd` 收进调试模式**

上一版只把状态栏仪表的诊断收进 `XLog.verbose`，其余 12 个 Hook 的 `logd` 仍无条件输出。这次把门放到
`BaseHook.logd` 这一处：`if (XLog.verbose) XLog.d(message, id)`。全项目 82 处 `logd` 调用因此一并
只在调试模式打开时执行，各 Hook 不用逐个改。

`log`（`XLog.i`）与 `logw` / `loge` 不受影响：前者是每次装载一条的「已挂载」信息，后两者是故障信号。

`XLog.verbose` 的注释也一并改准：它原来写的是「是否输出调用栈」，实际语义早就变成了「详细日志总开关」。

### 2026-12-04 状态栏仪表诊断日志收进「调试模式」开关

`status_bar_meter` / `status_bar_speed` 共用的 `StatusBarMeterHookBase` 里有一批排查期留下的诊断输出：
`dumpView`（反射读字段拼结构串）、`dumpChain`（向上走 6 层父容器）、槽位心跳（实时格式化网速/功耗）、
组装诊断、可见性桥、重复视图摘除等。这些本来只在排查时有用，却每次刷新都跑，白付 CPU。

现在全部收进设置页的「调试模式」（`HookPrefs.DEBUG_MODE` → `XLog.verbose`）：
- `StatusBarMeterHookBase` 新增 `private val verbose get() = XLog.verbose`；`dumpView` / `dumpChain` 首行
  早退，调用方不用再自己判断；心跳、组装诊断、可见性桥、槽位写入、容器改竖排、重复视图摘除、承载视图归位
  逐处加 `verbose` 前置条件。
- `StatusBarMeterHook` 的「槽位诊断」同样受 `XLog.verbose` 控制。

**故障信号不受影响**：`logw` / `loge` 那几条（`仪表槽位挂载失败`、`仪表文本为空`、`槽位行数被外部改动，已修复`、
`槽位被图标黑名单隐藏，已恢复`、`未找到 visibility bridge`、`容器改竖排失败` 等）保持常亮 —— 它们是出问题时
唯一的线索，不能跟着调试模式一起静音。

`verbose` 是 getter，用户在设置里拨开关后下一次刷新就生效，不用重启 SystemUI。

### 2026-12-04 `status_bar_speed` 小数位按单位分流 + 仪表重建后即时补挂

**改动一：KB 取整、MB 才带小数**

`StatusBarSpeedHook.rateParts()` 原来 KB 和 MB 共用同一个 `decimals`，于是状态栏上
常态显示的都是 `12.3KB` 这种带小数、宽度又不固定的形式。现在按单位分流：
KB 段 `MeterReader.fmt(kb, 0)` 恒取整，MB 段 `fmt(kb / 1024.0, maxOf(decimals, 1))`，
小数位只作用于 MB，且至少 1 位（否则 1.5MB 会被抹成 `2MB`）。
与仪表电流那条「低于阈值用 mA 取整、达到阈值换 A 带小数」（`MeterReader.currentDisplay`）同一套思路。

`HookCatalog` 里网速「小数位数」的 summary 同步改成「只对 MB 生效；KB 一律取整」。

**改动二：解锁 / 收起控制中心后仪表晚约 1 秒才出现**

状态栏重建（解锁、下拉控制中心再取消或收起）走的是 `IconManager.destroy()`
（`com/android/systemui/statusbar/phone/ui/IconManager.java:206-208`），
它只有一句 `mGroup.removeAllViews()` —— **容器实例还在，所有子 View 被清空**，
我们 `addView` 到末尾的仪表槽位跟着一起没了。原实现只能等下一次定时刷新
（`StatusBarMeterState.refreshMs()`，默认 1000ms）重新 `ensure` 才挂回来，
中间那段时间网速照常刷新、仪表位置空着，等它挂回来时容器又按「新加入的子 View」
（`MiuiStatusIconContainer.onViewAdded()` 建 `NewStatusIconState` 时置 `justAdded = true`）
给它补了一段 APPEAR 动画 —— 于是就有了「先让位、一秒后才带着出现动画冒出来」。

现在的做法：

1. `StatusBarMeterHookBase` 新增 `hookContainer()`，hook `MiuiStatusIconContainer.onLayout`，
   在 `chain.proceed()` 之后调 `MeterSlot.reattachIfMissing(this)`，把补挂延迟从
   「一个刷新周期」压到「一帧」。
2. `MeterSlot.reattachIfMissing(container)` 只补挂到 **上次记下的那个容器**
   （`knownContainer() === container`）——同名容器还有控制中心、息屏各一份，
   挂错就跑到不该出现的位置去。`addView` 推到 `post {}` 里，避开 layout 期间
   直接改子视图触发的 requestLayout 递归。
3. `MeterSlot.setHasContent()` / `hasContent`：记下「这次摘掉是因为没内容」还是
   「被外人清空」。只有有内容时才补挂，否则「仅充电时」没插电的槽位会被容器重建
   反复挂回来、带着旧文本复活。
4. `MeterSlot.missingFrom(container)` 判定「这个容器布局完了、但槽位不在里面」。
   **刻意不看容器身份**：最早那版用 `knownContainer() === container` 比对，状态栏
   重建后容器换新实例、比对不上，整条补挂就失效了（真机复现：仍然晚 1 秒）。
   现在只看槽位自己 —— 掉出来了、或者留在已不可见的旧容器上才算缺失；
   还挂在能看见的容器里就不动它（控制中心、息屏的容器布局时不该把槽位抢走）。
5. `StatusBarMeterHookBase.refreshSlotIn(container)`：补挂的锚点**从这个容器现找**
   （遍历 childCount 找 `CLS_VIEW` 的第一个非槽位实例）。不能用
   `StatusBarMeterState.liveViews()` —— 重建后登记表里全是旧实例，它们的 parent
   指不回新容器，按登记表找会再一次错过。

补挂回来的槽位会像原生图标一样播一次 APPEAR（容器 `onViewAdded()` 会给新子 View 置
`justAdded = true`），这是**预期行为** —— 原生网速视图同样被 `removeAllViews()` 清掉再
`addView` 回来，也走这条动画。两者现在同一帧回来、动画一起播，观感一致；
原来那种「先让位、一秒后才冒出来」的错位没有了。

**改动文件**：`libhook/.../rules/systemui/StatusBarSpeedHook.kt`、
`libhook/.../rules/systemui/meter/MeterSlot.kt`、
`libhook/.../rules/systemui/meter/StatusBarMeterHookBase.kt`、
`common/.../HookCatalog.kt`。

**验证**：`gradle --no-daemon :app:assembleDebug` → `BUILD SUCCESSFUL`（36s），已覆盖安装。

### 2026-12-04 修复 `status_bar_meter`「仅充电时显示」留空白

**现象**：显示时机设为「仅充电时」，没插电时状态栏仪表的位置留一段看得见的空白，
重启 SystemUI 也不消失（与上一条的「消失」是两回事）。

**根因**：`StatusBarMeterHook.render()` 在没插电时返回 `slots.map { "" }`（4 个空串），
只为「保持下标 = 槽位」的对应关系。空串经 `composeSlot()` 后 `parts.none { it.isNotEmpty() }`
判为 `""`，但 `refreshSlot()` 只在 `text == null` 时 return，空串照样往下走 → 槽位视图仍挂在容器里，
文本为空。而容器按 `NetworkSpeedView.getNetworkSpeedWidth()` 摆位置，该函数在
「`getWidth() == paddingStart + paddingEnd`」时返回 `mEmptyWidth`（原生空文本 `"0.00 "` / `"KB/s "`
量的宽度），于是空槽位占着一段真实宽度 —— 屏幕上就是一块空白。重启 SystemUI 只是重新走一遍同样的流程。

**修复**：

1. `StatusBarMeterHook.render()`：没插电时返回 `emptyList()` 而不是 4 个空串。
2. `StatusBarMeterHookBase.refreshSlot()`：先算文本再决定要不要挂载；
   `text.isBlank()` 时 `MeterSlot.detach()` 把槽位从容器摘掉（插电后 tick 会自动重新 `ensure` 挂回来），
   不再留空视图。顺带删掉了后面那段重复的 `composeSlot()` 调用。
3. `HookCatalog` 里该参数的 summary 从「会在没插电时整段留空，把原生网速一起顶掉」
   改为「没插电就整个隐藏，不留空白」（旧文案描述的是修前的行为）。

**改动文件**：`libhook/.../rules/systemui/StatusBarMeterHook.kt`、
`libhook/.../rules/systemui/meter/StatusBarMeterHookBase.kt`、
`common/.../HookCatalog.kt`。

**验证**：`gradle --no-daemon :app:assembleDebug` → `BUILD SUCCESSFUL`，已覆盖安装。
真机确认当前 `AC powered: false / USB powered: false`（正是出问题时的状态），可直接观察。

### 2026-12-04 修复 `status_bar_meter` 用一段时间后仪表整个消失（只能重启 SystemUI）

**现象**：正常使用一两个小时后，状态栏的功耗 / 温度 / 网速会整个消失，原地变成一个蓝牙图标；
下拉控制中心的动画里却是正常的，只有重启系统界面才恢复。

**现场取证**（真机日志 364 条槽位心跳，12 次翻转）：翻转前后 `附着=true 宽=141~163 高=65
行数=2 单行=false 位移Y=0.0 下标=32` 全部恒定，**只有 `可见` 在 true/false 之间跳**。
说明视图还在容器里、尺寸也对，是 `isShown()==false`（自身或祖先 INVISIBLE/GONE），
不是被 `removeView`、不是宽度被压成 0、也不是 `maxLines` 被改（那是 2026-10-29 修过的老问题）。
`uiautomator dump` 只 dump 前台应用窗口树，看不到 SystemUI 状态栏；日志里翻转前后全是其它模块的
噪音，系统隐藏这个视图时不留任何日志。

**根因**：`StatusBarIconControllerImpl.refreshIconGroup()` 会遍历图标容器里**每一个**子 View 调
`setBlocked(黑名单.contains(getSlot()))`。槽位是反射 new 出来的 `NetworkSpeedView` 实例，
`getSlot()` 继承返回常量 `"network_speed"`，而这个名字在 `MiuiIconManagerUtils.MINI_RIGHT_BLOCK_LIST`
（极简模式名单）以及外部可写的隐藏名单（`mIconHideList` / `statusBarIconShow`，
`HomeStatusBarIconBlockListBinder` 可通过 binder 修改）里都有。命中后链条是：

```
setBlocked(true) → updateVisibility() → setRemove(true) → requestLayout()
  → MiuiStatusIconContainer.onLayout: getRemoveFlag() 分支跳过排布
  → 落地阶段 performRemove() → NetworkSpeedView.setVisibility(GONE)
  → removeFlag 常真：setVisibleState() 与 updateVisibility() 双双 early-return
```

一旦落到这里就没有任何事件能把它拉回来 —— 必须重启 SystemUI。而 `removeFlag` 还会让
`applyToView()` 在 `gone` 处整段早退，样式、alpha、位置全部失效，所以下拉栏动画里也只剩图标。
真机上 `pc_security_center_extreme_mode_enter=0`、`icon_blacklist` / `status_bar_icons_*` 均为 null，
说明当前不是极简模式触发，但这条路随时可能被外部名单命中，不能留着。

**修复（三层）**：

1. **改身份**：新增 `replace(clazz, "getSlot")`，槽位自己回 `MeterSlot.SLOT_NAME = "spacehook_meter"`，
   原生实例照旧 `chain.proceed()`。从源头脱离所有按 slot 名判定的黑名单。
   （这个常量早就定义在 `MeterSlot` 里并注释了「刻意避开 network_speed」，但一直没接线。）
2. **自愈**：新增 `MeterSlot.repairVisibility()`，在 tick 里与 `repairIfBroken()` 并列调用。
   只在「父容器可见、自己不可见」时动手（息屏 / 下拉栏挡着时不抢），三样一起清：
   `mBlocked=false`、`mHelper.removeFlag=false`、`visibility=VISIBLE`，再 `requestLayout()`。
   只清 visibility 不够——`removeFlag` 仍在时下一次 `onLayout` 会再隐藏一遍。
3. **留痕**：修过时打一条 warn「槽位被图标黑名单隐藏，已恢复：行数=… 宽=…」（复用 `repairDiagLeft` 计数）。

**改动文件**：

- `libhook/.../rules/systemui/meter/MeterSlot.kt`：新增 `repairVisibility()`
- `libhook/.../rules/systemui/meter/StatusBarMeterHookBase.kt`：`hookView()` 新增 `getSlot` hook；tick 新增自愈调用与 warn 日志

**验证**：`gradle --no-daemon :app:assembleDebug` → `BUILD SUCCESSFUL`（12.7 MB），
已 `adb install -r -t` 覆盖安装到 `192.168.31.5:5555`。功能效果待用户长时间使用观察
（关键是看日志里有没有「槽位被图标黑名单隐藏，已恢复」，有就说明命中了旧路径但被救回来了）。

### 2026-12-03 新增 `amap_hide_car_tab`（高德隐藏「驾车」出行方式入口）

**需求**：高德地图里没有车，不想每次都在出行方式标签栏看到「驾车」，希望能关掉它。

**探测链路**：真机 `com.autonavi.minimap` 实际版本 `17.05.0.2005 / 170500`（本地素材是 17.01.0.2012，已过期）
→ `adb pull` 出 180 MB 的 base.apk → jadx CLI 全量反编译到 `D:/Code/Android/APK/out/amap1705/sources`（46,162 类）
→ 从 `RouteType` 枚举（`@HostKeep` 非混淆）反查标签栏数据源。

**hook 点及选择理由**：

| # | 目标 | 位置 | 理由 |
|---|---|---|---|
| 1 | `RouteInputViewContainer#setRouteTypes(List<RouteType>, int)` | `RouteInputViewContainer.java:1219` | 三个调用点全汇聚，且工具栏列表也读同一份 `mRouteTypes` |
| 2 | `RouteInputViewContainer#getCurrentType()` | `:914` | 判断当前是否停在驾车，决定要不要切走 |
| 3 | `RouteInputViewContainer#selectTab(RouteType)` | `:1077` | 过滤后当前 tab 消失时切到第一个可用方式 |

**否决的方案**：改 `CarPlanHomeUIServiceImpl#tabVisible()` 返回 false。
因为 `TabSequenceAdapter.a(RouteType)`（`TabSequenceAdapter.java:74-84`）在 `tabVisible() == false` 时
**返回 `RouteType.CAR`**，让驾车不可见反而会把别的 tab 顶成驾车，语义完全反了。

**改动清单**：

| 文件 | 改动 |
|---|---|
| `libhook/.../rules/amap/AmapHideCarTabHook.kt` | 新增（135 行），过滤 + 切 tab |
| `libhook/.../base/HookRegistry.kt` | 加 import + `"amap_hide_car_tab" to { AmapHideCarTabHook() }` |
| `common/.../HookCatalog.kt` | 加 `HookMeta`（无参数，`defaultEnabled = false`） |
| `docs/HOOKS.md` | 总览表加一行 + 新增第 14 节（模板顺延为 15） |
| `docs/PROGRESS.md` | 本条 |

**实现细节**：
- `RouteType` 是 `@HostKeep` 非混淆枚举，`CAR` 常量名可直接用 `getEnumConstant(...)` 取，不需要结构推断。
- `chain.getArg(0)` 拿到列表后 `filterNot { it === car }`，再用 `chain.proceed(arrayOf(filtered, chain.getArg(1)))` 换整个参数数组（API 102 的 args 只读）。
- 过滤后为空 → 放弃过滤并 `logw`，高德对空列表是 `if (size() == 0) return`，退回原样比清空安全。
- 过滤后当前 tab 是驾车 → `(container as? View)?.post { selectTab(第一个可用方式) }`，
  因为 `RouteZoomTabView#setSelectTab(int)` 对 `-1` 是直接 return，不会自动兜底。

**状态**：编译通过，已覆盖安装（`adb install -r -t` → Success），**待真机验证**（需手动打开该 Hook 开关后重启高德）。

### 2026-12-03 新增 `boss_map_direct_picker`（BOSS直聘地图卡片直接选导航 App）

**需求**：BOSS直聘职位详情点地图卡片时，跳过 BOSS 自带的中转地图页，直接弹出「用哪个地图导航」的选择框。

**探测链路**：真机 `versionName=14.210 / versionCode=1421010` → `adb pull` 出 APK
（`D:/Code/Android/APK/Hook/BOSS直聘_14.210.apk`，140 MB）→ jadx 1.5.6 CLI 全量反编译
（`D:/Code/Android/APK/out/bosszhipin/sources`，28,406 类）→ 从「复制地址」字符串反查定位到弹窗实现。

**hook 点**：`GeekRouteMapActivity#Df(Context, GeekRouteParam)`。

选它的理由是**收口**：全库 `Df` 只有一个调用点 `uy/a.java:17`，而 `uy.a.a(...)` 被 19 个业务入口调用
（职位详情 / 公司页 / 聊天 / 面试 / 直播 / 多地址…），挂这一处覆盖全部；且 `GeekRouteMapActivity`
是 AndroidManifest 注册类，类名与方法名不会被 R8 改名。

**改动**：

| 文件 | 改动 |
|---|---|
| `libhook/.../rules/bosszhipin/BossMapDirectPickerHook.kt` | **新增**。拦截 `Df`，读 `GeekRouteParam` 的 `latitude/longitude/targetAddress/analyticParams.geoId` 与 `homeAddress`（`status==1` 时取起点坐标 + `poiTitle`），反射 `AMapUtil.e(...)` 拿地图列表后构造 `ty.a` 弹窗并 `e()` 显示，返回 `null` 跳过原跳转 |
| `libhook/.../base/HookRegistry.kt` | import + `"boss_map_direct_picker" to { BossMapDirectPickerHook() }` |
| `common/.../HookCatalog.kt` | 新增 TargetApp「BOSS直聘」+ HookMeta（category `BOSSZHIPIN`，默认开启） |
| `common/.../HookMeta.kt` | `HookCategory` 新增 `BOSSZHIPIN("BOSS直聘")` |
| `libhook/src/main/resources/META-INF/xposed/scope.list` | 加 `com.hpbr.bosszhipin` |
| `docs/HOOKS.md` | 第 13 节改为「新增 Hook 的模板」，新功能作为新的第 13 节写入 |

**降级策略**（保证不会「点了没反应」）：

1. 主路径：自建起点 + 终点 → `AMapUtil.e` → `ty.a` 弹窗（带完整路线）；
2. 兜底：`mh.f0#a(activity, lat, lon, name)`（BOSS 面试地图页自己在用的直弹入口，不带起点）；
3. 都没命中 → `chain.proceed()` 走原生内置地图页，并在日志与 `failedAnchors` 里报出缺哪一环。

**刻意不覆盖**：`WorkLocationReviewActivity`（工作地点复核页）自己用 `PackageManager` 造列表
（`ResolveInfoBean` + `df(list)`），不走 `ty.a`，场景无关。

**状态**：编译通过，待真机验证。

### 2026-12-03 `status_bar_meter` 电流自动切换 mA / A

**需求**：电流不再固定 mA —— 不足阈值用 mA 且不带小数，达到阈值用 A 并保留小数位；阈值可在 99 / 999 mA 之间选。

**改法**：

| 位置 | 改动 |
|---|---|
| `libhook/.../meter/MeterReader.kt` | 新增 `currentDisplay(digits, thresholdMillis): Pair<String, String>?`：毫安数低于 `thresholdMillis + 0.5` 返回 `fmt(millis, 0) to "mA"`（加 0.5 是为了避免四舍五入后显示出阈值本身，例如 999.6mA 变成「1000mA」）；否则换算成 A，小数位取 `maxOf(digits, 1)` |
| `libhook/.../StatusBarMeterHook.kt` | `SLOT_CURRENT` 改用 `currentDisplay(decimals, currentThresholdMillis)` 拿到值 + 单位，再交给 `withUnit`；新增 `currentThresholdMillis`，读 `current_unit_threshold`，只有 99 和 999 两档，其他值回落 999 |
| `common/.../HookCatalog.kt` | 「小数位数」说明补充小数点只作用于功耗与 A 单位的电流；新增 Select「电流转 A 阈值」（`current_unit_threshold`，选项 99 / 999，默认 999） |

### 2026-12-03 修复 `status_bar_meter` 槽位字体偏细、加粗无效

**问题**：用户反馈独立槽位的字明显比状态栏其他文字细，选「加粗」也没变化。

**原因**：`MeterSlot` 自建的 TextView 把字体写死成 `Typeface.DEFAULT`（Roboto Regular），而状态栏其他文字用的是 TextAppearance 指定的字体族，字重比 Roboto 高一档；「加粗」分支是 `Typeface.create(number.typeface, BOLD)`，基线仍是 Roboto，只是把细的那个再压粗，看起来依旧对不上旁边。

**改法**：

| 位置 | 改动 |
|---|---|
| `libhook/.../meter/MeterSlot.kt` | `write()` 从 anchor 的 `TextView` 上抄 `typeface` 与 `paint.isFakeBoldText` 存进 `lastTypeface` / `lastFakeBold`；两处重复的字体赋值收敛成 `applyFont()`：「跟随系统」用抄来的原生字体族，加粗在它基础上 `Typeface.BOLD` 并沿用原生那层假粗，细体保持 `sans-serif-light`（与 `StatusBarMeterHookBase.applyTypeface` 一致） |
| `common/.../HookCatalog.kt` | 「字体样式」说明补上「跟随系统 = 照抄状态栏原生字体（两个 Hook 共用） |

### 2026-12-03 修复 `status_bar_meter` 双行排布：改为按槽位固定列位（1、3 / 2、4）

**问题**：用户反馈「只选 1–2 项时顺序正常，4 项全开顺序就变了」。

**原因**：`StatusBarMeterState.column()` 按**本次渲染出的段数**对半切分（`half = (size + 1) / 2`），跟槽位号没有任何对应关系：

| 情况 | 切出的行 |
|---|---|
| 4 段全在 | `1 2` / `3 4` |
| 3 段（有一项暂时读不到值，被 `continue` 跳过） | `1 3` / `4` |
| 2 段 | `1` / `2` |

也就是说 2 项和 4 项根本是两套视觉顺序。此外 `powerWatts()` 需要 `voltage_now` 与 `current_now` 同时可读，`thermalGroups()` 扫空后有 30 秒退避期，槽位缺失是常态，所以行内容还会随读数抖动。

**改法**：

| 位置 | 改动 |
|---|---|
| `libhook/.../meter/StatusBarMeterState.kt` | `column()` → `twoColumns()`：槽位下标 → 格子位置硬绑定（0 左上 / 1 左下 / 2 右上 / 3 右下），空串只让自己那格留白，整行皆空才省行；`safeRender()` 增加 `keepPlaceholders` 参数，独立槽位链路保留空串，原生网速链路仍滤空 |
| `libhook/.../StatusBarMeterHook.kt` | `SLOT_OFF` 与读不到值的槽位都 `parts.add("")` 占位（原来分别 `continue`/跳过），使 `parts` 下标恒等于槽位序号；「仅充电时显示」返回 `slots.map { "" }` 而非 `listOf("")` |
| `common/.../HookCatalog.kt` | 四个槽位的 summary 标明双行时的列位；「排布方式」说明由「各指标均分到两行」改为「第 1、2 项占左列，第 3、4 项占右列」 |

**效果**（双行）：

```
第1项  第3项
第2项  第4项
```

单行不受影响（仍是 `parts` 顺序拼接）；关掉某项只留出空格位，后面的项不再前移。

**验证**：`:app:assembleDebug` BUILD SUCCESSFUL（42s）。

### 2026-11-22 移除 system_server 侧 Hook：小窗帧率上限 `freeform_fps_limit`

**决策**：按需求完整删除，不留开关。该功能 2026-11-20 实现并装过真机，未验证就被撤下。

**背景**：用户反馈「挂小窗就发热，全屏就正常」，ADB 取证（25098PN5AC / Android 17）确认根因不是解码开销，而是合成路径退化：

| 退化点 | 全屏 | 小窗（实测） |
|---|---|---|
| 合成路径 | 视频层 `Comp Type = DEVICE`（HWC 直通） | 所有小窗层 `Comp Type = CLIENT`；`clientCompositionFrames / totalFrames = 3084 / 3084`（100% GPU） |
| 刷新率 | 自适应 24 / 30 / 60 | 顶在 120Hz（桌面 Launcher `averageFPS = 120.6`） |
| 每帧额外开销 | 无 | 圆角 / 阴影 / 背景模糊（`KawaseDualFilterV2`）重算 + 小窗进程不被冻结 |

**清理面**：

| 位置 | 改动 |
|---|---|
| `libhook/.../rules/system/FreeformFpsLimitHook.kt` | 删除文件；`rules/system/` 目录随之清空后一并删除 |
| `libhook/.../base/HookRegistry.kt` | 删除 import、「===== 系统框架（system_server） =====」分组注释与 `"freeform_fps_limit" to { … }` 映射 |
| `common/.../HookCatalog.kt` | 删除 `HookMeta` 与 `Constants.TARGET_SYSTEM` 的「系统框架」`TargetApp` |
| `libhook/src/main/resources/META-INF/xposed/scope.list` | 删除 `system` 行；顺带把当时误改成带引号的 6 行**还原为 HEAD 的无引号格式** |
| `docs/HOOKS.md` | 删除 §13 整节；模板由 §14 顺延回 §13；总览表删行；头部计数 14 → 13 |
| `docs/PROGRESS.md` | 本段 + 进度表第 23 行 + §2.2 作用域包名计数去掉「（含 `system`）」 |

**保留不删**：`HookCategory.SYSTEM_FRAMEWORK("系统框架")` 枚举值仍保留（分类是 UI 稳定词表），`Constants.TARGET_SYSTEM` 与 `onSystemServerStarting` 接线也保留，与 2026-10-29 移除 `adb_stay_awake` 时一致。

**移除理由（技术结论，供以后重新评估）**：

- 只压整屏 max 刷新率的收益边界有限：小说类窗口静止时 app 本就不出帧，发热来自合成器每帧重算的 `view_scale_blur`（`KawaseDualFilterV2`）、`MaskSnapshotLayer_recent_linkage`、`Miui Shadow stack of Task`；CLIENT 合成代价由「屏幕出帧次数 × 全屏层数」决定，不由 app 出帧次数决定。
- 真要只限小窗应用出帧，得改 `WindowState.mFrameRateVote`（`WindowState.java:4245 getPendingTransaction().setFrameRate(...)`，经 `RefreshRatePolicy#updateFrameRateVote`，`RefreshRatePolicy.java:159`），但那只减少内容更新次数，不减少屏幕出帧次数，对主要症状无效。
- 代价也不划算：整屏压 60 意味着小窗挂着时桌面滑动掉到 60，用户判定不值得。

**当时查明的链路（保留备查）**：`DisplayContent#applySurfaceChangesTransaction()`（4454-4457 写 `mIsDualAPPWindowType`、4464 行消费）→ `DisplayManagerService$LocalService#setDisplayProperties` → `setDisplayPropertiesInternal`（3507 行）→ `AppRequestObserver#setAppRequest` → vote 6 `PRIORITY_APP_REQUEST_RENDER_FRAME_RATE_RANGE`。只压 max 不动 min 的原因：`RefreshRateVote.RenderVote.updateSummary` 里 `minPhysicalRefreshRate = max(minPhysicalRefreshRate, mMinRefreshRate)`，抬高 min 会锁死刷新率。

**当时的编译踩坑（留作教训）**：Kotlin 字符串 `"…DisplayManagerService$LocalService"` 的 `$L` 被当成模板插值，报 `Const 'val' initializer must be a constant value` + `Unresolved reference 'LocalService'`，必须写成 `\$LocalService`。


### 2026-11-08 移除录音机 `disable_list_autoplay`

**决策**：按需求完整删除该 Hook（不是修，是删）。

**清理面**（按 `docs/PROGRESS.md` 既有的「删除一个 Hook 的标准清理面」执行）：

| 位置 | 改动 |
|---|---|
| `libhook/.../rules/soundrecorder/DisableListAutoPlayHook.kt` | 删除文件（`git rm`），空目录一并移除 |
| `libhook/.../base/HookRegistry.kt` | 删除 `import` 与 `"disable_list_autoplay" to { … }` 映射 |
| `common/.../HookCatalog.kt` | 删除 `HookMeta`；「录音机」`TargetApp` 无其他 Hook 使用，一并删除 |
| `libhook/src/main/resources/META-INF/xposed/scope.list` | 删除 `com.android.soundrecorder` 行 |
| `docs/HOOKS.md` | 删除 §3 整节；后续 §4~§14 顺延为 §3~§13；内部 `§8`/`§9` 交叉引用同步为 `§7`/`§8`；总览表删行；头部 Hook 总数 14 → 13 |
| `README.md` / `docs/新手代码地图.md` / `AGENTS.md` | 删除对应功能行与目录树里的 `soundrecorder/DisableListAutoPlayHook.kt` |

**保留项**：`HookCategory.SOUND_RECORDER`（分类是 UI 稳定词表，不随功能删除而删）。

**为什么删而不是修**：真机录音机已升到 **8.1.10-f70e15704**，而该 Hook 的混淆名锚点
`com.android.soundrecorder.fragment.N#z(View, int)` 在新版里已不存在（8.1.10 的
`fragment.N` 只剩 `<init>` 与 `aa()`）。同时 8.1.10 的 `fragment.M#z` 里
`playback_auto` 只在「AI 搜索分片 + 引擎已初始化」路径为 `true`，普通点击恒为 `false` ——
也就是说**新版原生行为本来就符合需求**，再维持一个需要持续跟混淆名的 Hook 没有价值。

---

### 2026-11-08 移除息屏显示注入 + 真机新版复核 + 仪表槽位挂载修复

**背景**：按需求去掉「息屏显示」（`com.miui.aod`）的 hook，并用 MT 管理器 MCP
（`http://192.168.31.5:8787/mcp`）直接读手机上的最新 APK 复核全部 hook 点
（本地素材已落后，见下表）。

#### 1. 移除 `com.miui.aod` 注入

| 位置 | 改动 |
|---|---|
| `libhook/src/main/resources/META-INF/xposed/scope.list` | 删除 `com.miui.aod` 行 |
| `common/.../HookCatalog.kt` | 删除「息屏显示」`TargetApp`；`lock_colon.targetPackages` 只剩 `com.android.systemui` |
| `libhook/.../rules/systemui/LockColonHook.kt` | 删除 `isSystemUiProcess` 分支与 `setEditorColonViewVisible` 挂载（那是给 AOD 编辑预览点亮独立 `colon_view` 用的），本 Hook 现在只在 SystemUI 进程运行 |
| `docs/HOOKS.md` / `docs/新手代码地图.md` | 同步更新目标进程说明 |

> SystemUI 的冒号是「分钟内联」样式，在它里面点亮独立 `colon_view` 会变成双冒号，
> 所以 `setEditorColonViewVisible` 本来就没在 SystemUI 挂过 —— 这次是把这条路径彻底删干净。

#### 2. 真机 APK 版本 vs 本地素材（2026-11-08 实测）

| 应用 | 手机实际 | 本地素材 | 结论 |
|---|---|---|---|
| `com.android.systemui` | 17.03.260226.r | 同版本 | ✅ hook 点全部有效 |
| `miui.systemui.plugin`（系统界面组件） | **18.3.2.57.0** | 18.3.2.22.0 | ✅ hook 点全部有效（详见下） |
| `com.android.soundrecorder` | **8.1.10-f70e15704** | 8.1.5 | ➖ 混淆名漂移，对应 Hook 已于同日移除（见上一节） |
| `com.android.deskclock` | **18.31.0** | 18.28.0 | ✅ 字段与方法名全部有效 |
| `com.autonavi.minimap` | **17.02.0.2010** | 17.01.0.2012 | 结构锚点定位，未改动 |
| `com.miui.aod` | DEV-2455.2.0.1 | — | 已移除注入 |

#### 3. 系统界面（17.03.260226.r）hook 点复核

用 MT 的 `mt_apk_dex_read_class_outline` 逐个核对，**全部命中**：

```
✅ com.miui.clock.allInOne.AllInOneBase
   refreshFullTimeStrings()V                 public final
   setClockStyleInfo(Lcom/miui/clock/module/ClockStyleInfo;)V
   setEditorColonShow(Z)V
   setEditorColonViewVisible(Z)V             （已不再挂载）
   字段 mColonShow:Z                          public（非 final，可反射改写）
✅ com.miui.clock.module.ClockStyleInfo
   convertInfoFromClockBean(ILandroid/content/Context;Lcom/miui/clock/module/ClockBean;)L...;  public static
✅ com.miui.clock.module.ClockBean
   setColonShow(Z)V                           public；字段 isColonShow:Z 为 private（可写）
✅ com.android.keyguard.ota.KeyguardOTAInteractor
   generateEditorInfo(Ljava/lang/String;)Ljava/lang/String;   public static
   writeEditorInfoIntoSettings(Ljava/lang/String;)V
✅ com.android.systemui.statusbar.notification.row.NotificationRowContentBinderInjectorImpl
   isTransparent(Landroid/content/Context;)Z
   useOneLine(Landroid/content/Context;Landroid/content/Context;Landroid/app/Notification;)Z
✅ com.miui.systemui.notification.MiuiBaseNotifUtil
   isCustomViewNotification(Landroid/app/Notification;)Z
   isGlobalInCallNotification(Landroid/content/Context;Ljava/lang/String;Landroid/app/Notification;)Z
✅ com.android.systemui.statusbar.policy.NetworkSpeedController
   updateText([Ljava/lang/String;)V
   -$$Nest$mupdateVisibility(NetworkSpeedController;String)V
✅ com.android.systemui.statusbar.views.NetworkSpeedView
   setNetworkSpeed(String,String) / onFinishInflate() / updateNetworkSpeed$1() / updateResources$15()
```

> `ClockStyleInfo.isColonShow` 仍是 **`public final`**，代码里只改 `ClockBean` 的字段，
> 时机在 `convertInfoFromClockBean` 读取之前 —— 这个约束仍然成立。

#### 4. 系统界面组件（18.3.2.57.0）hook 点复核

`device_center_size` 依赖的 7 个类 + `cc_card_order` 的 8 个控制器 + `cc_card_tiles` 全部命中：

```
✅ DeviceCenterEntryViewHolder#changeMode(Mode,boolean,boolean,boolean)
✅ DeviceCenterEntryViewHolder$Mode  字段 MODE_1_ROW / MODE_2_ROWS / MODE_COLLAPSED
✅ DeviceCenterCardController#getMode() / #handleUpdateList(boolean)
   字段 deviceItems / pendingUpdateList 均在
✅ DeviceCenterEntryViewHolder$Companion#getDeviceCenterEntryHeight(Context, Mode)
✅ DeviceCenterEntryController#getSpanSize()I   字段 spanSize 在
✅ devices.DetailViewHolder / DeviceItemViewHolder#onConfigurationChanged(int)
✅ miui.systemui.util.CommonUtils#setLayoutSize(View,int,int,boolean)
✅ QSController#getCardStyleTileSpecs()Ljava/util/List;
✅ 8 个排序控制器 getPriority()I（QSCards / Media / Brightness / Volume /
   DeviceCenterEntry / DeviceControls / QSList / EditButton）
```

**资源名也全部保留**（`mt_apk_resource_read` 逐个取值）：

| 资源 | 新版值 |
|---|---|
| `dimen/device_center_item_height` | 70.0dp |
| `dimen/device_center_device_item_container_size` | 56.0dp |
| `dimen/device_center_device_item_width` | 81.0dp |
| `dimen/device_center_empty_item_height` | 72.0dp |
| `layout/device_center_device_item` | res/pen.xml |
| `layout/device_center_empty_item` | res/8cK.xml |

`device_center_empty_item` 里的 `id/title`、`id/icon` 也都在，窄卡紧凑布局的后处理不受影响。

**新增了 4 个参与排序的控制器**（`CompactQSCardController` / `WordlessModeController` /
`CompactQSListController` / `SecurityFooterController`，都实现了 `getPriority()I` 并被
`MainPanelContentDistributor` 的 `sortBy` 消费）。它们**尚未**纳入 `CC_ORDER_CARDS`，
不纳入的后果只是这几张卡跟随原生顺序，不会出错。

#### 5. 修复：仪表槽位偶发挂载失败

真机日志里出现 2 次：

```
[status_bar_meter] 仪表槽位挂载失败: anchor=true 容器=true 已有视图=true
```

**根因**：`refreshSlot()` 只看 `anchor != null` 就走 `MeterSlot.ensure(anchor)`，
而 `ensure()` 第一行是 `anchor.parent as? ViewGroup ?: return false`。
状态栏重建/超级岛占位后，登记表里的 `NetworkSpeedView` 实例还在（`anchor != null`），
但**已经从窗口上摘下来了**（`parent == null`）→ 直接返回 false，
而这时本可以走 `ensureIn(liveContainer())` 兜底。

**修复**（`StatusBarMeterHookBase.kt` `refreshSlot()`）：连 `anchor.parent` 一起判断，
拿不到父容器就退回兜底路径；诊断日志也补上 `anchor父容器` 与 `兜底容器` 两项，
避免下次再从「三个 true」里猜原因。

### 2026-10-29 修复 `status_bar_meter` 槽位「温度行消失」（样式通道隔离 + 自愈）

**现象**：仪表跑一段时间后第二行（温度）消失，屏幕上只剩第一行功耗；重启 SystemUI 才恢复。
心跳日志全程正常（`文本=[5.0w/42℃] 附着=true 可见=true`），说明**不是读不到，是画不出**。

**实测复现**（Xiaomi 25098PN5AC / Android 17，21:05 → 21:35）：

```
21:24:30  心跳 文本=[2.1w/39℃] 宽=67          ← 正常，屏幕两行
21:25:00  settings put system font_scale 1.1  ← 改一次系统字号
21:25:31  心跳 文本=[2.0w/37℃] 宽=78          ← 文本仍两行，屏幕只剩第一行 ❌
21:26:00  恢复 font_scale 0.9
21:26:32  心跳 文本=[1.9w/42℃] 宽=69          ← 仍然坏的，不会自愈 ❌
21:30:00  killall com.android.systemui
21:30:20  屏幕恢复 1.8w / 42℃                  ← 立刻正常 ✅
```

「跑久了才消失」是**表观相关**：不是时间本身，而是这一天里迟早会来的那次系统配置刷新
（改字号 / 改显示大小 / 切深色浅色 / 换主题 / 状态栏重建）。本次触发点是 19:56:26。

**根因**：槽位视图是反射 new 出来的 `NetworkSpeedView`，所以同样会被
`onDensityOrFontScaleChanged` / `onMiuiThemeChanged` 的 hook 扫到 → `applyStyle()` →
`applyLayout()`，而 `applyLayout()` 里有 `number.maxLines = 1`（给原生「两个框各限一行」的规则）。
槽位是**单 TextView + `\n` 双行**，被改成 1 行后第二行被裁掉，但字符串还在 —— 这就是
「日志正常、屏幕没有」的唯一解释。

**修复（三层，缺一不可）**：

| 层 | 位置 | 作用 |
|---|---|---|
| 隔离（根因） | `StatusBarMeterHookBase.applyLayout()` 开头 `if (MeterSlot.isSlotView(view)) return` | 原生排布规则不再碰槽位 |
| 专道 | `applyStyle()` 对槽位改走新增的 `MeterSlot.applyTextStyle()` | 只改字号 / 字重 / 对齐，绝不碰 `maxLines` / `isSingleLine` / `unit.visibility` / 容器结构 |
| 自愈 | tick 里 `MeterSlot.repairIfBroken()`（带 `repairDiagLeft` 限流 warn） | 兜住所有未知路径，1 秒内修回，用户看不到故障 |

**顺带修的两个问题**：

1. **垂直位移污染**：原生 `updateResources$15()` 每次配置刷新都写
   `mNetworkSpeedNumberText.setTranslationY(-number_offset)`（给原生错位双行用的），
   槽位复用同一字段就被抬上去 → 文字整体上移、底部被切。新增 `resetTranslationY()`
   在 `applyTextStyle()` / `write()` / `repairIfBroken()` 里归零，**只归零 Y** ——
   容器的 `onLayout` 把所有子 View 摆在 x=0、位置全靠 `translationX`，归零 X 会滑到左边界。
2. **诊断字段缺失**：心跳日志原先只有 `文本/附着/可见/宽/下标`，出问题只能靠截图反推。
   现在补 `高 / 行数 / 单行 / 位移Y`，可直接判断是 `maxLines` 被改还是高度被压。

**常量收敛**：槽位行数从 `create()` 里的字面量 `2` 提成 `MeterSlot.MAX_LINES`，
`create()` 与 `repairIfBroken()` 共用，避免两处写死后不同步。

**改动文件**：

- `libhook/.../rules/systemui/meter/MeterSlot.kt`：`MAX_LINES` 常量、`applyTextStyle()`、
  `resetTranslationY()`、`repairIfBroken()`、4 个诊断方法（`maxLinesForLog` /
  `singleLineForLog` / `heightForLog` / `translationYForLog`）
- `libhook/.../rules/systemui/meter/StatusBarMeterHookBase.kt`：`applyLayout()` 槽位守卫、
  `applyStyle()` 槽位分支、tick 自愈调用、心跳日志补 4 个字段
- `docs/HOOKS.md` §8「关键坑」新增第 7 条

**验证**：`gradle --no-daemon :app:assembleDebug` → `BUILD SUCCESSFUL`，
`app/build/outputs/apk/debug/app-debug.apk`（12.6 MB，versionName 1.2.1 / versionCode 10201）
已 `adb install -r -t` 覆盖安装到 `192.168.31.5:5555`。**未做真机功能测试**（按约定由用户自行验证）。

**待办（本次未动）**：`DeviceCenterSizeHook` 每次 `changeMode` 抛异常（被 `BaseHook` 兜住，
不崩但污染日志，一天上百条）；`MeterReader.thermalGroups()` 在扫到的 `temp` 全是阈值残值时
缓存不生效，可能每秒重扫 96 个 zone。两者都与本次故障无关，留作后续。

### 2026-10-29 移除 `adb_stay_awake`（ADB 调试常亮）Hook

**需求**：完整删除该 hook，并清理因删除而失效的引用、导入、资源与注释，不残留任何引用；
若存在与它关联但被其他功能共用的代码，保留共用部分并说明处理方式。

**删除清单（代码层）**：

| 位置 | 处理 |
|---|---|
| `libhook/.../rules/system/AdbStayAwakeHook.kt`（322 行） | 删除整个文件；`rules/system/` 目录随之清空后一并删除 |
| `libhook/.../base/HookRegistry.kt` | 删除 `AdbStayAwakeHook` 的 import 与 `"adb_stay_awake" to { … }` 映射，以及「系统框架（system_server）」分组注释 |
| `common/.../HookCatalog.kt` | 删除 `adb_stay_awake` 的 `HookMeta`（含 6 条 hookPoints）；删除 `Constants.TARGET_SYSTEM` 的 `TargetApp`（「系统框架」卡片） |
| `libhook/src/main/resources/META-INF/xposed/scope.list` | 删除 `system` 行（该行仅为此 hook 而存在） |

**保留的共用部分（未删除，仅说明）**：

- **`Constants.TARGET_SYSTEM`（"system"）常量**：保留。它不只是这个 hook 的包名，还是
  `SpaceHookEntry.onSystemServerStarting()` → `dispatch(TARGET_SYSTEM, …)` 的入口标识，
  以及 `HookMeta.TargetApp.isSystemServer`、`HookCatalog.installedPackages()`、
  `HookListScreen`（系统框架卡片不显示「单独重启」）、`HookParamsScreen`（跳过 system_server 的重启目标）
  的判定依据。这些是**框架级能力**，删除常量会让 system_server 分发链路编译不过，
  未来任何 system_server Hook 都要重新加回来。
- **`HookCategory.SYSTEM_FRAMEWORK("系统框架")`**：保留枚举值，当前无 Hook 使用。
  处理方式与当初撤销「三合一状态图标」时保留 `STATUS_BAR` 一致 —— 分类是 UI 的稳定词表，
  后续 system_server 功能（如 `docs/ANALYSIS-SoundMan.md` 的音频方案）可直接挂入，无需改 UI。
  已补注释说明「当前暂无 Hook 使用」。
- **`SpaceHookEntry.onSystemServerStarting()` 与 `dispatch(isSystemServer=…)`**：
  这是 libxposed API 102 的生命周期回调，属于框架接线，不是该 hook 私有代码，保留。
  当前 `system` 不在 `scope.list` 中，也不会再被 LSPosed 注入；回调保留无害且是后续 system_server
  Hook 的必需入口。
- **`docs/screenshots/12_hooklist_system.png`**：历史截图，保留（记录当时的 UI 状态，
  不是被引用的资源文件，不影响构建与运行）。

**验证**：`gradle --no-daemon :app:assembleDebug` → `BUILD SUCCESSFUL in 33s`
（`:common:compileDebugKotlin` / `:libhook:compileDebugKotlin` / `:app:compileDebugKotlin` 全部重编通过）。
全仓 grep `adb_stay_awake` / `AdbStayAwake` / 「ADB 调试常亮」在 `*.kt` / `*.list` / `*.prop` / `*.xml` 中零残留。

**文档同步**：`docs/HOOKS.md`（删第 6 节、总览表删行、后续小节顺延编号、内部 § 引用同步）、
`docs/PROGRESS.md`（本条目 + 进度表第 12 行标记已移除）、`AGENTS.md`（目录结构删该文件、
参考项目表补注已移除）、`README.md`、`docs/新手代码地图.md`、`docs/ANALYSIS-SoundMan.md`。

### 2026-10-26 ✅ 网易云 `cloudmusic_no_smartplay_loading` 真机验证通过（第四次适配）→ **v1.2.1 (10201)**

**版本号**：`1.2.0` → `1.2.1`（补丁号 +1）。按 SemVer 语义，本次是「修 bug + 适配新版目标 App」，
`app/build.gradle.kts` 的 `versionPatch` 由 0 改为 1（`versionCode` 自动换算为 10201）。

**结果**：弹窗消失，日志 `已拦截 14 次`。真正生效的 hook 点是：

```
已挂载：com.netease.cloudmusic.activity.ma@Tinker补丁#showAIModeLoadingDialog
```

**完整成功链路（日志实证）**：

```
15:44:44  已挂载：materialdialogs.g#show（show 兜底）            ← 兜底挂上
15:44:44  已挂载：ma@base.apk#showAIModeLoadingDialog             ← 这份无效
15:44:44  已挂载：i1.c@base.apk#showAIModeLoadingDialog
15:44:44  检测到 2 个 Tinker 补丁 dex，开始等待补丁装载…
15:44:46  第 1 次轮询：当前加载器=DelegateLastClassLoader          ← 补丁装完
15:44:46  已知名单命中 → ma@Tinker补丁                            ← 换加载器后是新 Class
15:44:46  补挂：发现 1 个新承载类 [ma@Tinker补丁]
15:44:46  已挂载：ma@Tinker补丁#showAIModeLoadingDialog             ← 真正生效
15:44:49 起  已拦截心动模式加载弹窗（ma@Tinker补丁）× 14 次
```

**结论**：前三次失效的根因就是 **Tinker**（`base.apk` 那份类没被调用，
实际执行的是补丁 dex 里那份）。`show()` 兜底一次都没触发，说明精准入口就够，
兜底保留作为网易云改架构时的最后防线。

**本轮附带优化**：

| 项 | 改动 |
|---|---|
| 补丁路径去重 | `/data/user/0` 与 `/data/data` 是同一目录的两种写法，原来扫两遍；改按 `canonicalPath` 去重 |
| 轮询提前结束 | 补挂成功后立即停止，不再空转 10 次 |
| 复用补丁列表 | 补挂轮询复用已读到的 `patchDexes`，不再重复列目录 |
| 日志降噪 | `已拦截` 首次打全文（含文案），之后只计数，避免一次切歌刷 14 行 |

### 2026-10-26（`PrefsBridge` 只读 Preferences 降噪）

**现象**：每个 Hook 每次启动都刷一串 ERROR，把真正的故障淹掉：

```
E 配置写入异常：active::cloudmusic_no_smartplay_loading::com.netease.cloudmusic
java.lang.UnsupportedOperationException: Read only implementation
  at PrefsBridge.putBoolean(PrefsBridge.kt:69)
  at PrefsBridge.markActive(PrefsBridge.kt:140)
```

**结论**：这不是故障。LSPosed 下发给模块的 RemotePreferences 是**只读实现**，
`edit()` 必然抛 `UnsupportedOperationException`。UI 侧的「已生效」展示本来就不依赖它 ——
`SettingsStore.rememberActiveProcesses()` 用本地 `local_seen_processes` 闭环记录，
代码注释里 2026-10 就已写明「Hook 侧回写实测不稳定（`module_configs` 表始终为空），
故改用本地记录」。所以**功能与展示均不受影响**，只是日志噪声。

**改动**（`libhook/.../utils/PrefsBridge.kt`）：

| 位置 | 改动 |
|---|---|
| `putBoolean()` | 新增 `isReadOnly(t)` 判定：只读 → `XLog.w` 一句话；其他异常（IO/权限/序列化）仍 `XLog.e` + 堆栈。判据以**异常类型**为主、消息文本为辅，消息为空也判只读，避免版本措辞差异导致漏判 |
| `markActive()` | 诊断日志从 `XLog.e` 降为 `XLog.d`，且只在写入成功时回读校验；失败情形由 `putBoolean` 分级记录，不再重复刷 |

**设计取舍**：没有选择「静默吞掉所有异常」，因为那样会把真正的写入故障也藏起来。
只读是**预期内状态**（降级为 WARN），其余仍报 ERROR。

**验证**：`BUILD SUCCESSFUL`。下次真机日志里应只剩一行 `W 配置为只读实现，跳过写入`。

### 2026-10-26（网易云 `cloudmusic_no_smartplay_loading` 二次失效修复）

**现象**：9.6.13 上弹窗照旧，但日志说挂载成功（Toast 也提示成功）：

```
D 已知名单命中：com.netease.cloudmusic.activity.ma
I 已挂载：...ma#showDialog（拦截加载弹窗）
I Hook 装载成功（拦截 1 个）
```

**排查结论**：类名没漂、签名没变，问题是**全日志没有任何一条「已拦截」** ——
`showDialog` 从未被调用。扫描 9.6.13 全部 20 个 dex 发现，声明
`showAIModeLoadingDialog(Z,String)V` 的类有**两个**：播放页基类 `activity.ma`，
以及 `com.cmbridge` 桥接实现 `i1.c`（经 `ServiceLoader.put(kj2.b.class, ...)` 注册，
9.6.08 无此注册）。只挂 `ma` 那一份，桥接路径照旧弹窗。

**改动**：

| 文件 | 改动 |
|---|---|
| `libhook/.../rules/cloudmusic/CloudMusicNoSmartPlayLoadingHook.kt` | hook 点从 `showDialog` 换成上游唯一入口 `showAIModeLoadingDialog`；`resolveHosts()` 返回**全部**承载类并逐个挂；已知名单只保留播放页基类（桥接实现是纯混淆名，交给 DexKit 覆盖） |
| `libhook/.../utils/DexAnchorScanner.kt` | 新增 `findDeclaringClasses()` 返回所有命中类（旧 `findDeclaringClass()` 只返回唯一命中，遇两份实现会直接放弃）；`RULE_REVISION` 1→2 让旧缓存失效；缓存改存逗号分隔的多个类名 |
| `docs/HOOKS.md` §11、`docs/混淆名Hook方案.md` §一 | 记录「一份功能两份实现」这种失效形态与判据（只认「已拦截」不能只认「已挂载」） |

**为什么挂上游更安全**（相比继续加挂第二个 `showDialog`）：入口直接返回后，
`isPrepareShow` 保持 false（旧方案会留下「已置 true 但永不弹」的脏状态）、
红心 webp 连下载都不发起（旧方案动画已 start 却因 Dialog 未创建而无人 stop）、
`dismissAIModeLoadingDialog()` 首句判 null 故所有调用点安全空转。
**明确不碰** `handleMessage` / `dispatchPlayCommand` —— 那两个覆盖 12+ 个播放相关分支。

**验证**：`BUILD SUCCESSFUL`；产物 dex 核对确认方法名常量与类结构正确、
`ma` / `i1.c` 两处目标方法均为真实 `invoke-direct` 调用（未被 R8 内联）。
**真机复测待做**（本次未连 adb）。

### 2026-10-24（启动提示支持按应用单独开关）→ **v1.2.0 (10200)**

**需求**：启动提示（Hook 状态 Toast）原先只有一个总开关，开了就所有目标 App 全弹。
需要能逐个指定「哪些 App 弹」，且**只列用户应用**（系统应用本来就不弹）。

**改动**：

| 文件 | 改动 |
|---|---|
| `common/.../HookPrefs.kt` | 新增动态键 `toastAppKey(packageName)` = `exp_toast_app::<包名>` |
| `libhook/.../utils/PrefsBridge.kt` | 新增 `isToastEnabled(packageName)`：总开关 `exp_toast_on_start` 关闭时一律 false；打开时再看该 App 的键（默认 true） |
| `libhook/.../utils/HookToast.kt` | `showResult()` 增加参数 `packageName`，闸门改走 `PrefsBridge.isToastEnabled()` |
| `libhook/.../SpaceHookEntry.kt` | 调用处传入当前 `packageName` |
| `app/.../SettingsStore.kt` | 新增 `isToastAppEnabled` / `setToastAppEnabled` |
| `app/.../FeatureState.kt` | 新增 `toastAppsClosedCount` + `refreshToastAppsClosedCount()`（设置页副标题用，改完返回即时刷新） |
| `app/.../ui/screens/ToastAppsScreen.kt` | **新增** 整屏子页面：列出全部**用户应用**，每行一个开关（已安装置顶，未安装标「未安装」） |
| `app/.../ui/screens/SettingsScreen.kt` | 总开关下方加「提示哪些应用」入口（`ArrowPreference`），副标题显示「提示 N 个 / 共 M 个用户应用」 |
| `app/.../ui/SpaceHookNavHost.kt` / `MainScreen.kt` | 新增路由 `Route.ToastApps` + `onOpenToastApps` 回调链 |
| `app/build.gradle.kts` | 版本 `1.1.0` → `1.2.0`（10200） |

**语义**：总开关是上位闸门 —— 关掉就全都不弹，子页面怎么选都没用；
打开后默认全部用户应用都弹，只有被单独关掉的那些才安静。列表取自
`HookCatalog.userApps`（已配置 Hook 的用户应用），不列设备上全部已安装应用。

### 2026-10-24（新增：DexKit 兜底 + Hook 装载结果统计 + 启动 Toast 提示）→ **v1.1.0 (10100)**

**动机**：网易云失效事件暴露出两个问题 —— ① 混淆名变化后没有兜底；② 失效完全静默，用户看不出。

**配套：版本号方案落地**（用户 2026-10-24 选定方案 A 语义化 SemVer）：
`app/build.gradle.kts` 改为 `major/minor/patch` 三个变量 + 自动换算 `versionCode`，
本次版本 `1.1.0 / 10100`（此前一直停在 `1.0.0 / 1`）。约定：**每次交付 APK 前必 bump**。

**改动**：

| 文件 | 改动 |
|---|---|
| `gradle/libs.versions.toml` / `libhook/build.gradle.kts` | 引入 `org.luckypray:dexkit:2.3.0`（含 arm64 `libdexkit.so` 约 395 KB） |
| `libhook/.../utils/DexAnchorScanner.kt` | **新增** DexKit 扫描器：按方法签名定位混淆类 + 缓存指纹（规则版本/APK 路径/大小/mtime）+ 原生库懒加载 + 缓存命中仍反射复核 |
| `libhook/.../base/BaseHook.kt` | 新增装载结果统计：`LoadResult`（OK/FAILED/SKIPPED）+ `installedHooks`/`failedAnchors`；`requireClass`/`replace`/`before`/`hookAllMethods`/`hookConstructor`/`hookExecutable` 自动计数 |
| `libhook/.../base/HookContext.kt` | 增加 `apkPath`（来自 `PackageReadyParam.applicationInfo.sourceDir`） |
| `libhook/.../utils/HookToast.kt` | **新增** 启动提示：等到目标 App 有 Activity 再弹（轮询，最长 15s），显示成功/失败/跳过与失败功能名 |
| `libhook/.../SpaceHookEntry.kt` | 分发时按 `LoadResult` 分别统计，汇总日志改为「成功/跳过/失败/已开启/共」，并调用 `HookToast` |
| `libhook/.../rules/cloudmusic/...Hook.kt` | 定位改为三层：已知名单 → manifest 锚点+继承链 → **DexKit 兜底** |
| `common/.../HookPrefs.kt` + `app/.../SettingsScreen.kt` + `SettingsStore.kt` | 新增开关 `exp_toast_on_start`（设置页 → 实验性功能，默认关闭） |
| `docs/混淆名Hook方案.md` | 补充 DexKit 落地方式、启动提示章节、版本号方案候选 |

**关键设计**：DexKit 只做**第三层兜底**。前两层纯反射（≈0 耗时），只有全落空才加载原生库扫描 ——
绝大多数版本的启动完全不碰 `libdexkit.so`。这与参考项目「DexKit 当主力」不同，
因为本项目多数 Hook 目标是系统 App（不混淆）。

**验证**：`BUILD SUCCESSFUL`；APK 13 MB，内含 `lib/arm64-v8a/libdexkit.so`。真机未测。

---

### 2026-10-24（修复：网易云 9.6.13 失效 → 通用混淆名锚点方案）

**现象**：用户升级网易云到 9.6.13 后，`cloudmusic_no_smartplay_loading` 完全不生效，
但无闪退、日志里也只有一条 `方法不存在，跳过` 的 WARNING。

**根因**：`activity.ha` 是 R8 混淆名，9.6.13 里真正的播放页基类变成了 `activity.ma`；
而 `activity.ha` 这个**名字还在**，被一个无关的 lambda 类占用。
`BaseHook.replace()` 找不到方法只打 WARN、Hook 仍记为「装载成功」→ 静默失效。
（弹窗逻辑本身一字未改，连红心 WebP 的 URL 都一样。）

**改动**：

| 文件 | 改动 |
|---|---|
| `libhook/.../base/AnchorFinder.kt` | **新增**通用锚点工具：`findAncestor`（沿父类链找）/ `declaresMethod`（只认自己声明的）/ `findDeclaredMethod` |
| `libhook/.../rules/cloudmusic/CloudMusicNoSmartPlayLoadingHook.kt` | 重写定位为三层：已知名单（`ma`/`ha`，逐个验证声明）→ manifest 锚点 `PlayerActivity` → 继承链解析。定位失败改报 **ERROR** |
| `common/.../HookCatalog.kt` | 修正该 Hook 过时的 `hookPoints`（原来还写着已回滚的 903 消息方案） |
| `docs/混淆名Hook方案.md` | **新增**：混淆名通用方案 + 新增 Hook 强制检查清单 + DexKit 引入时机 |
| `docs/HOOKS.md` §11 | 补充 9.6.08 → 9.6.13 的失效分析与新定位说明 |

**为什么不引入 DexKit**：参考项目（HyperCeiler / AmapRouteDefault）用它做主力，
但代价是原生库（arm64 so 约 395 KB）+ 首次扫描 100–150 ms + 每个 Hook 改写成查询 DSL。
目前全项目只有网易云 1 个 Hook 真被混淆名坑过，投入产出比不划算 ——
判断标准与引入时机记在 `docs/混淆名Hook方案.md` 第五节（**等第 3 个 Hook 失效再上**）。

**验证**：`BUILD SUCCESSFUL`（`:app:assembleDebug`）。真机未测（按用户要求不自动测试）。

---

### 2026-10-20（新增：高德地图默认出行方式）

**需求**：参考 `Referenzprojekt/AmapRouteDefault`，移植「修改高德默认导航/出行方式」功能。

**关键差异**：参考项目只适配了高德 **15.10.1.2063**（初始化方法在 `p91#a(s91, cb)`），
而真机实际是 **17.01.0.2012**（`versionCode=170100`，从 `/data/app/…/base.apk` 提取，194 MB / 8 个 dex）。
新版的初始化方法已变成 `h15#a(g15, cb)`，参考项目的 DexKit 字符串特征
（`initRouteType() routeTypeSource`、`tab_recommend_filter`）**在本版已全部消失**，
所以不能直接搬 DexKit 方案，改为按结构特征定位。

**新定位方案**：

1. 候选类：`h15`（17.01）/ `p91`（15.10），dex 里是默认包名（`Lh15;`），jadx 显示为 `defpackage.h15`
2. 未混淆锚点：`com.amap.bundle.planhome.PlanHomeService#getInitRouteType` 直接转发给初始化方法，
   拿它的第 1 个参数类型交叉校验候选请求类
3. 结构校验：静态 void 双参 + 单方法回调接口 + 请求类无父类有无参构造 +
   恰好一个枚举字段（DEFAULT/CAR/BUS/ONFOOT/RIDE = -1/0/1/2/3）+ 至少 2 个 POI 形态字段
4. 匹配不唯一 / 校验不过 → 不挂载，保持高德原样

**替换语义**（与参考项目一致，刻意保留的边界）：

- 请求已明确指定方式 → 不覆盖（专门驾车入口 / 带方式的第三方 scheme 不受影响）
- 请求为 `null` → 不覆盖（不硬造空请求，避免挤掉高德自己的推荐兜底）
- 页内手动切换 → 不拦；复制请求副本修改，高德持有的原始请求不变
- 改设置无需重启高德

**冗余入口**：除 `h15#a` 外同时挂 `PlanHomeService#getInitRouteType`，
重复拦截安全（副本已带明确方式，第二层走「已指定」分支原样放行）。

**验证状态**：真机验证通过（高德 17.01.0.2012，Android 16 / LSPosed 2.1.1-it）。
定位链路全部命中，输入目的地后点导航的结果随设置变化。

**已知差异（已修）**：首页推荐卡片的导航按钮恒为驾车。日志证据是卡片链路
传入的请求里已经是 `CAR` —— 高德 `routePlan` 动作的 `optInt("routeType")`
在字段缺失时兜底返回 0 = `CAR`，被「保留明确指定」规则放行。
为此新增 `scope` 选项：0=仅未指定时（默认）/ 1=全部入口都覆盖。

**改动文件**：

- 新增 `libhook/.../rules/amap/AmapDefaultRouteHook.kt`、`AmapRouteAdapter.kt`
- `HookCatalog`（高德 TargetApp + `amap_default_route`）、`HookMeta`（新增 `HookCategory.AMAP`）、
  `HookRegistry`、`scope.list`
- `docs/HOOKS.md` §14

**⚠️ 事故记录（教训）**：为省事直接改 LSPosed 的 `modules_config.db` 并 `killall lspd`，
导致 lspd 无法再拉起（启动即 SIGSEGV，`fault addr 0x314`），需重启设备恢复。
**今后一律不碰 `/data/adb/lspd/` 下的任何文件与进程**，开关与作用域只能由用户在管理器里操作。

### 2026-10-18（修复：网速「排布方式=双行」始终显示单行）

**问题**：网速参数页把「排布方式」设成「双行」，实际仍是单行。

**根因**：两个设置项的职责搞混了 ——

1. `StatusBarMeterState.composeNative()` 按**段数**切分（`parts.size >= 2`），
   而不是按**排布**切分。单行样式恒只产出一段，于是双行分支永远走不到。
2. `ensureRow()` 把承载容器固定改成**横排** `LinearLayout`。它的用途原本是
   「网速占左列、仪表占右列」，但仪表改用独立槽位后这个前提已不存在；
   而「双行」要的是**上下两行**，横排容器根本无法表达。

**修法**

- `composeNative()` 改为按 `layout` 收敛：单行 → 全段用空格连成一行；双行 → 首段进数字框、
  其余进单位框。段数由「排布方式」决定，不再由「显示样式」决定。
- `ensureRow()` → `ensureContainer()`，容器固定为**竖排** `LinearLayout`：
  数字框在上、单位框在下，单行时单位框 GONE。
- `StatusBarSpeedHook.render()` 同步改为按 `layout` 收敛段数：
  双行恒给两段，单行把两段合并成一段。这样即使选了「值和单位分开」+「单行」，
  也会正确显示「12.3KB/s」而不是裂成两段。
- `applyLayout()` 里 `maxLines` 从 `if(dual)2 else1` 改为**每框恒 1 行** ——
  双行是两个框各一行（由容器竖排实现），不是同一个框内换行。

**顺带修的间距**：仪表槽位原来只在左侧留 6dp，右侧紧贴电池。现在两侧都用
**视图自身的 `padding`** 表达（容器 `onLayout` 会读 `getPaddingStart/End` 并计入 `translationX`，
而 `layoutParams` 的 margin 在它的坐标系里完全不被考虑）。`gap_left` / `gap_right` 默认均为 6dp。

**文案**：「显示样式」与「排布方式」的说明、选项名重写，明确「样式决定显示什么内容、
排布决定显示几行」；去掉「网速占左列、仪表占右列」等已失效的描述。

**另外修掉一个同类残留**：`applyStructure` 只作用于**网速的原生视图**，但它算右空隙时读的却是
`meterGapRightDp`（仪表槽位的配置）。仪表搬走后这属于张冠李戴 —— 网速的右空隙应当读自己的
`speedGapRightDp`，否则改网速的「右空隙」毫无反应、改仪表的反而会动到网速。

**验证**：真机在参数页来回切换「单行 ↔ 双行」，状态栏即时跟随；
双行显示为「上传/下载」两行 + 仪表两行，单行恢复为一行。

### 2026-10-18（新增面向项目所有者的《新手代码地图》）

**背景**：项目所有者自学出身、本职非开发岗，只有深夜才有时间碰项目，且手上两个在用项目都是
「描述需求 → AI 整段给代码」的方式产出的，因此对代码实现细节不熟。目标是让他在不看完整代码、
不动手改代码的前提下，也能判断「某个东西在哪个文件 / 该不该动 / 出问题先查什么」。

**新增**：`docs/新手代码地图.md`（365 行，非技术向），十节：

1. 三句话总览（界面不干活、开关是跨进程存储、改功能界面自动适配）
2. 项目定位（与普通 App 的差别、Hook 的含义）
3. 三个模块各自职责 + 逐个文件说明
4. 「点开关 → 真正生效」的完整九步链路 + 四级闸门表
5. 框架固定写法 vs 自己可改的部分（API 102 拦截器链，区别于网上旧教程）
6. **改动速查表**（想改什么 → 改哪个文件）+ 新增 Hook 的完整流程
7. 排障：日志关键词 → 结论对照表；安全模式坑；验证流程
8. 13 个功能一览
9. 易忘概念（包名 / 进程 / 作用域 / ClassLoader / 两类存储 / 热重载）
10. 禁止改动清单 + AI 改动后的汇报格式要求

**配套改动**：`AGENTS.md` 第 3 节目录结构补登该文件（标 ★），便于后续 Agent 知道它的定位。

**注**：本文件只讲「在哪、是什么、怎么查」，不写实现细节；实现仍以 `ARCHITECTURE.md` / `HOOKS.md` 为准。

### 2026-10-18（状态栏功耗与网速分离：仪表改用独立槽位）

**需求**：功耗/温度和网速挤在同一个显示位，占空间大；超级岛遮挡网速时功耗也被一起隐藏。
要求两者分开，被遮挡时互不影响。

**根因**：两个 Hook 原本都往**同一个**原生 `NetworkSpeedView` 里写字，而超级岛遮挡是
**按 View 逐个判定**的（`MiuiStatusIconContainer.onLayout` 里逐 child 设 `visibleState=2`），
所以一个被挤掉两个一起消失 —— 不是排版问题，是「共用一个 View」。

**方案**：仪表改走独立槽位（`meter/MeterSlot.kt`），网速继续写原生视图。两条链路彻底分开。

#### 真机实测（探针 `MeterProbeHook`，验证后已删除）

| 待确认 | 实测结论 |
|---|---|
| `visibleState=2` 怎么隐藏 | **直接设 `visibility=GONE`**，不走 alpha（`stA`/`vA` 恒 1.0） |
| `ignoredSlots` 是否含自定义 slot | **不含**，只有 `RIGHT_BLOCK_LIST` / `CONTROL_CENTER_BLOCK_LIST` 固定常量 |
| `IconManager` 会不会摘掉插入的 View | `destroy()` 启动时必清空容器 → **重插守卫必需** |
| `onRemoveIcon(i)` 索引删除 | 按索引取子 View，插入会错位（`onSetIcon` 还会强转崩溃）→ **追加末尾规避** |

#### 实现要点（踩过的坑，按顺序）

1. **插入的 View 必须实现 `StatusIconDisplayable`** —— 容器 `onMeasure` 无判空强转，否则状态栏崩。
   解法：反射 `new` 一个原生 `NetworkSpeedView`（它本身就是 `LinearLayout + StatusIconDisplayable`），
   再把 `mNetworkSpeedNumberText` / `mNetworkSpeedUnitText` / `mContainer` 三个字段换成自己的控件。
2. **不能调 `setVisibilityByController()`** —— 会连锁 `updateVisibility()` → `updateNetworkSpeed$1()`，
   把原生格式（带尾空格、单行）覆盖掉仪表文本。直接设 `mVisibleByController=true`。
3. **容器 `onLayout` 不调 `super.onLayout`** —— 把所有子 View 都 `layout` 到 `x=0`，
   位置**完全由 `translationX` 决定**。所以**绝不能归零 `translationX`**（归零后停在容器左边界）。
4. **下标越大 → 越靠右**（容器倒序遍历累加）。实测：下标 32 → 屏X=977（正确）；下标 0 → 屏X=795（偏中间）。
   追加到末尾还有个好处：原生图标索引全不受影响，规避 `onRemoveIcon` 错位。
5. **必须 `clipChildren=false`** —— 这是最后一个坑。位移后视图右缘被容器裁剪区切掉，
   表现是「日志显示可见、宽 54、坐标也对，屏幕上什么都没有」，排查了很久。
6. **刷新循环不能因网速视图为空就 `return`** —— 仪表不依赖网速视图，以前这里会连带停掉仪表。
   另外原生 `NetworkSpeedView` 有多个实例，锚点要挑 `isShown()` 为 true 的那个。

#### 改动文件

| 文件 | 说明 |
|---|---|
| `meter/MeterSlot.kt` | **新增**：独立槽位控制器（创建 / 挂载 / 写入 / 卸载） |
| `meter/StatusBarMeterState.kt` | 拆成 `composeNative()`（网速）+ `composeSlot()`（仪表）两条链路 |
| `meter/StatusBarMeterHookBase.kt` | tick 同时驱动两条链路；新增 `refreshSlot()` 与重插守卫 |
| `StatusBarMeterHook.kt` | `separate = true`；`gap_left` 默认值改 6dp（与电池的间距） |
| `StatusBarSpeedHook.kt` | `separate = false` |
| `HookCatalog.kt` | 两个功能的描述改为「各占独立位置，被遮挡时互不影响」 |

**验证**：真机实测超级岛（计时器）出现时，网速 `0.1KB/0.2KB` 与仪表 `1.7w/46℃` 同时正常显示；
岛消失后两者都正常恢复。方案分析见 `docs/ANALYSIS-MeterSplit.md`。

### 2026-10-17（新增时钟 Hook：闹钟响铃操作重映射 + 上滑距离定制）

**需求**：闹钟响铃界面上滑一下就关闭（极易误触），而「1 分钟后提醒」按钮才是延迟提醒。
用户要求二选一，最终确认**两个都做成独立开关**，且「加长上滑距离」的阈值可自定义；
交换模式下界面文案要同步。

**目标**：`com.android.deskclock` 18.28.0（真机 `versionCode=1306002800`，与素材同版本）。
反编译：jadx CLI 全量 3,909 类。

**定位（`AlarmAlertFullScreenActivity` 是两个手势的汇聚点）**

```
DragCallback#onViewReleased → AlertScreenController#dismiss() → listener.onDismiss(false)   ← 上滑
mSnooze.setOnClickListener  → AlertScreenController#snooze()  → listener.onSnooze()        ← 点按钮
```

- **交换**：hook `onSnooze()` → 执行 `dismiss(false, false, true)`；hook `onDismiss(boolean)` → 执行 `snooze(true)`。
  计时器响铃（`mTimerViewRoot` 可见）原样放行。
- **文案**：hook `DefaultAlarmAlertScreenController#init()`，`mSnoozeHint` 换成 `string/close_alarm_new`（「关闭闹钟」），
  `mAlertSliderHide` 把「关闭闹钟」替换成「延迟提醒」→「滑动延迟提醒」。
- **距离**：原生除「滑过 50%」外还有「15% + 快速一甩」的关闭通道，误触根源就在这里。
  hook `DragCallback#onViewReleased`，未达阈值（默认 60%，参数可调 30~90%）一律强制回弹；
  达到才交回原生。拖动时的 `alpha` 也改成 `1 - pct/阈值`，淡出进度与所需距离一致。

**真机验证（21:19~21:28）**

| 时间 | 操作 | 结果 |
|---|---|---|
| 21:22:00 | 点中央按钮 | 日志「点击提醒按钮 → 改为关闭闹钟」，闹钟消失 |
| 21:26:00 | 上滑 350px（10%） | 「上滑 10% 未达到 60%，强制回弹」，界面保留 |
| 21:26:28 | 上滑 1700px（64%） | 「上滑 → 改为延迟提醒」，锁屏「1 分钟后再响」，闹钟排到 21:27:28 |
| 21:28:52 | 点中央按钮 | 闹钟消失 |

**踩坑记录**

- LSPosed 在模块更新时会**自动把 `scope.list` 里新增的包加入作用域**（本次 `com.android.deskclock`
  无需手动勾选，数据库 `scope` 表直接多了一行）。
- 真机测试时批量 `input swipe` 容易与锁屏手势（上滑解锁）打架，验证上滑距离要用
  `input swipe` 的慢速（≥250ms）并从屏幕中部起手。
- `markActive` 在时钟进程写 RemotePreferences 报异常（`配置写入异常 … active::…`），
  与既有的 systemui 路径一致，不影响 Hook 生效。

**改动文件**

- 新增 `libhook/.../rules/clock/AlarmSwapSnoozeDismissHook.kt`、`AlarmSwipeDismissDistanceHook.kt`
- `HookCatalog`（时钟 TargetApp + 两条 HookMeta）、`HookMeta`（新增 `HookCategory.CLOCK`）、
  `HookRegistry`、`scope.list`
- `docs/HOOKS.md` §12、§13