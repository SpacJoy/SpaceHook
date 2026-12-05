# Hook 功能清单与 hook 点定位表

> **复核状态**：当前共 17 个 Hook；其中 16 个已单独成节（`mini_heads_up` 尚未补章节）。
> `disable_list_autoplay`（录音列表点击不自动播放）已于 2026-11-08 按需求移除，
> `freeform_fps_limit`（小窗帧率上限）已于 2026-11-22 移除，详见 `PROGRESS.md`。
> 工具链路：`jadx-headless-mcp-v2`（32 个 MCP 工具）+ jadx CLI 全量反编译
> （jadx-ai-mcp 插件已弃用；jadx-GUI 不再打开，all.jar 仅 CLI 模式）；
> 抖音（55 个 dex）改用 `dexdump`（build-tools 36.1.0）按 class_defs 逐类验证。
>
> **2026-11-08 追加复核**：本地素材落后于真机，改用**手机端 MT 管理器 MCP**
> （`http://192.168.31.5:8787/mcp`，`mt_apk_*` 工具）直接读手机上安装的 APK，
> 复核了系统界面 17.03.260226.r（同版本）与系统界面组件 **18.3.2.57.0**（本地只有 18.3.2.22.0）
> 的全部 hook 点，结果全部有效。详见 `docs/PROGRESS.md` 的 2026-11-08 变更日志。

---

## 复核总览

| Hook id | 目标 APK | 反编译规模 | 结论 |
|---|---|---|---|
| `lock_colon` | 系统界面 17.03.260226.r | 30,160 类 | ✅ **9/9 hook 点全部正确**（2026-11-08 手机端 MT 复验通过） |
| `device_center_size` | 系统界面组件 18.3.2.22.0 / **18.3.2.57.0** | 4,525 / 14,398 类 | ✅ **4/4 hook 点全部正确**（2026-11-08 在 18.3.2.57.0 上逐类复验通过，资源名同样保留） |
| `installer_redirect` | Android Framework API | 无需反编译 | ✅ 均为稳定公开 API |
| `douyin_nocrop` | 抖音 40.6.0（400601） | 55 个 dex | ✅ **5/5 hook 点全部正确** |
| `cc_card_order` | 系统界面组件 18.3.2.22.0 / **18.3.2.57.0** | 4,525 / 14,398 类 | ✅ 参考 HyperStar `QSControlCenterList`，8 个控制器 `getPriority`（新版全部仍在；另新增 4 个可排序控制器尚未纳入） |
| `cc_card_tiles` | 系统界面组件 18.3.2.22.0 / **18.3.2.57.0** | 4,525 / 14,398 类 | ✅ 参考 HyperStar `QSCardTileList`，`QSController#getCardStyleTileSpecs`（新版仍在，被 `QSCardsController#createCardTiles` 消费） |
| `status_bar_meter` | 系统界面 17.03.260226.r | 30,160 类 | ✅ 接管 `NetworkSpeedView`，真机已验证（功耗 / 电流 / CPU 温度 / 电池温度） |
| `status_bar_speed` | 系统界面 17.03.260226.r | 30,160 类 | ✅ 同显示位独立网速开关，真机已验证（与仪表合并显示） |
| `cloudmusic_no_smartplay_loading` | 网易云音乐 9.6.08 / 9.6.13 | 20 个 dex / 约 18 万类 | ⚠️ 抓 `Dialog#show` 调用栈首定位；经历两次失效（9.6.13 类名漂移 → 已用锚点解决；9.6.13 出现两份实现 → 已改挂上游 `showAIModeLoadingDialog`），**待真机复测** |
| `alarm_swap_snooze_dismiss` | 时钟 18.28.0 | 3,909 类 | ✅ 真机验证：上滑 → 延迟提醒，按钮 → 关闭闹钟，文案同步 |
| `alarm_swipe_dismiss_distance` | 时钟 18.28.0 | 3,909 类 | ✅ 真机验证：10% 上滑回弹、64% 上滑放行（阈值 60% 可调） |
| `boss_map_direct_picker` | BOSS直聘 14.210（1421010） | 28,406 类 | ✅ hook 点已反编译核实，**待真机验证** |
| `amap_hide_car_tab` | 高德地图 17.05.0.2005（170500） | 46,162 类 | ✅ hook 点已反编译核实，**待真机验证** |
| `joyose_fps_lock` | Joyose 2.5.38（538，`/system/app/Joyose`） | 1,060 个类 | ✅ 5 个 hook 点全部反编译核实，构建通过并已装机，**待真机验证** |
| `powerkeeper_fps_lock` | 电量和性能 4.2.00（40200，`/system_ext/app/PowerKeeper`） | 2,627 个类 | ✅ 7 个 hook 点全部反编译核实，构建通过并已装机，**待真机验证** |

---

## 1. lock_colon —— 锁屏大时钟显示冒号 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/systemui/LockColonHook.kt` |
| 目标 APK | `D:/Code/Android/APK/Hook/系统界面_17.03.260226.r.apk` |
| 目标进程 | `com.android.systemui`（2026-11-08 起不再注入 `com.miui.aod`） |
| 复核结论 | **全部正确，无需修改** |

### 复核明细

| # | 目标 | 实测位置 | 结论 |
|---|---|---|---|
| A1 | `AllInOneBase#refreshFullTimeStrings()` | `AllInOneBase.java:1234` | ✅ `public final void` |
| A2 | `AllInOneBase#setClockStyleInfo(ClockStyleInfo)` | `:1485` | ✅ |
| A3 | `AllInOneBase#setEditorColonShow(boolean)` | `:2489` | ✅ 内部 `if (this.mColonShow != z)` |
| A4 | `AllInOneBase#setEditorColonViewVisible(boolean)` | `:2504` | ✅ |
| A5 | 字段 `AllInOneBase.mColonShow` | `:102` | ✅ `public boolean`（非 final，可反射改写） |
| A6 | `ClockStyleInfo#convertInfoFromClockBean(int, Context, ClockBean)` | `ClockStyleInfo.java:169` | ✅ **static**，arg2 正是 `ClockBean` |
| A7 | `ClockBean#setColonShow(boolean)` | `ClockBean.java:426` | ✅ |
| A8 | `KeyguardOTAInteractor#generateEditorInfo(String)` | `:45` | ✅ **static** |
| A9 | `KeyguardOTAInteractor#writeEditorInfoIntoSettings(String)` | `:184` | ✅ 内部 L185 直写 `Settings.Secure.putStringForUser(..., "constant_template_editor_info", ...)` |

### 数据链（已验证）

```
Settings.Secure["constant_template_editor_info"]  (JSON)
  -> KeyguardOTAInteractor#generateEditorInfo(String)         [写入层, static]
  -> KeyguardOTAInteractor#writeEditorInfoIntoSettings(String)
       \- Settings.Secure.putStringForUser(..., "constant_template_editor_info", str, userId)
  -> ClockStyleInfo#convertInfoFromClockBean(int, Context, ClockBean)   [渲染层, static]
       \- L165: this.isColonShow = clockBean.isColonShow()
  -> AllInOneBase#setClockStyleInfo(ClockStyleInfo)
       \- L1505: this.mColonShow = allInOneBaseInfo.isColonShow
  -> AllInOneBase#refreshFullTimeStrings()      [L1246 / L1740 / L1847 判冒号]
```

### 实现要点（与代码一致）

- **不点亮独立 `colon_view`**，避免双冒号（`setEditorColonViewVisible` 不挂）
- **不注入 `com.miui.aod`**（2026-11-08 按需求移除）：`scope.list` 已删除该行，
  `targetPackages` 只剩 `com.android.systemui`；息屏显示的时钟编辑预览不再受本模块影响
- `ClockBean.isColonShow` 是 **private 非 final**（`ClockBean.java:59`）→ 反射可改 ✅
- ⚠️ `ClockStyleInfo.isColonShow` 是 **`public final`**（`:108`），**不要直接改它**；
  本实现只改 `ClockBean`，且时机在 `convertInfoFromClockBean` 读取之前，因此无需触碰 final 字段

---

## 2. device_center_size —— 融合设备中心卡片尺寸 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/systemui/DeviceCenterSizeHook.kt` |
| 目标 APK | `D:/Code/Android/APK/Hook/系统界面组件_18.3.2.22.0.apk`（MIUISystemUIPlugin.apk） |
| **目标进程** | **`com.android.systemui`** ⚠️ 不是 `miui.systemui.plugin` |
| 复核结论 | hook 点全部正确；**目标进程已修正**（见下） |

### ⚠️⚠️ 最重要的前提：目标进程必须是 SystemUI

「系统界面组件」(miui.systemui.plugin) 是 SystemUI **动态加载的插件 APK**，
**不作为独立进程运行**。devicecenter 那些类由 **SystemUI 自己创建的 ClassLoader** 加载。

| | |
|---|---|
| ✅ 正确 | 注入 `com.android.systemui`，用 SystemUI 的（子）ClassLoader 找类并 hook |
| ❌ 错误 | 把 `miui.systemui.plugin` 当独立目标进程 |

> 旧 BeanShell 脚本的 `diag.txt` 记录过这个坑 —— 在错误位置 `Class.forName` **全部失败**
> （`ClassNotFoundException`），因为那条 ClassLoader 里没有 MIUISystemUIPlugin 的代码：
> ```
> loader#0 : PathClassLoader[zip file "/system_ext/priv-app/MiuiSystemUI/MiuiSystemUI.apk"]
>       FAIL miui.systemui.controlcenter.panel.main.devicecenter.entry.DeviceCenterEntryViewHolder$Mode
> ```

### ClassLoader 三级查找策略

即便在 SystemUI 进程内，这些类也**不在主 ClassLoader**（主 loader 的 DexPathList 指向 `MiuiSystemUI.apk`），
而由一条**子 ClassLoader**（parent 指向 MiuiSystemUI.apk）加载。因此实现里做了三级尝试：

1. 宿主主 ClassLoader（少数机型 plugin 被合并进主 dex）
2. 按 `miui.systemui` 前缀过滤 `ActivityThread.mPackages` 反查
3. **不带过滤全量反查**（plugin 可能以别的 key 注册，兜底）

### 复核明细

| # | 目标 | 实测位置 | 结论 |
|---|---|---|---|
| 1 | `DeviceCenterEntryViewHolder` | `entry/DeviceCenterEntryViewHolder.java:22` | ✅ `public final class ... extends ScaleItemViewHolder` |
| 2 | `DeviceCenterEntryViewHolder$Mode` | `:76` **嵌套枚举** `public enum Mode` | ✅ JVM 名 `...$Mode` 正确 |
| 3 | `Mode.MODE_COLLAPSED / MODE_1_ROW / MODE_2_ROWS` | `:77-79` | ✅ 三个常量齐全 |
| 4 | `DeviceCenterCardController#getMode()` | `devices/DeviceCenterCardController.java:146` | ✅ `private final`；逻辑 size==1→COLLAPSED、>4→2_ROWS、否则 1_ROW |
| 5 | `DeviceCenterCardController#handleUpdateList(boolean)` | `:174` | ✅ `private final void`，L176 读 `pendingUpdateList` |
| 6 | 字段 `DeviceCenterCardController.pendingUpdateList` | `:55` | ✅ `private List<DeviceInfoWrapper>` |
| 7 | `DeviceCenterEntryViewHolder#changeMode(Mode, boolean, boolean, boolean)` | `:162` | ✅ **4 个参数**，改 `args[0]` 正确 |
| 8 | `DeviceCenterEntryViewHolder$Companion` | `:30` 内联嵌套类 + `:23` 静态实例 | ✅ |
| 9 | `Companion#getDeviceCenterEntryHeight(Context, Mode)` | `:57` | ✅ 返回 int，内部按 mode 算高度 |

### 关键坑（已在实现中处理）

- 这些类**不在** `com.android.systemui` 主 APK，而在 `miui.systemui.plugin`。
  必须用 `ClassLoaderUtils` 反查 `ActivityThread.mPackages` 拿到 SystemUI 创建的子 ClassLoader，
  否则 `Class.forName` 会抛 `ClassNotFoundException` / `NoClassDefFoundError`。
- `Companion` 与 `Mode` 都是**内联嵌套类型**，jadx 不会生成独立的 `$Companion.java` / `$Mode.java`
  —— 验证时必须看外层文件，**不要因为找不到独立文件就判定"类不存在"**。
- `getMode()` 是 `private final` → 反射 hook 无碍 ✅

---

## 3. installer_redirect —— 安装请求回归系统默认安装器 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/generic/InstallerRedirectHook.kt` |
| 目标 APK | `D:/Code/Android/APK/Hook/123云盘_3.3.0.apk` |
| 目标进程 | **`com.mfcloudcalculate.networkdisk`**（已用 `aapt2 dump badging` 确认） |

### ⚠️ 功能语义（容易理解错）

**本 Hook 不指定任何安装器。** 它解决的问题是：

> 部分国产应用会把安装请求**硬绑定**到系统原装安装器
> （如 `com.miui.packageinstaller`），通过 `setPackage()` / `setComponent()` 写死，
> 从而**绕过用户在系统设置里选的「默认安装器」**。

本 Hook 只做一件事 —— **解开这个硬绑定**，让 Intent 重新走系统 resolver，
按**用户当前设置的默认安装器**解析。

| | |
|---|---|
| ✅ 做什么 | 清掉 `setPackage()` / `setComponent()`，规范化成 `ACTION_VIEW + application/vnd.android.package-archive` |
| ❌ 不做什么 | 不指定 InstallerX，也不指定任何具体安装器 |
| 最终由谁接管 | **取决于系统「默认安装器」设置**，与模块无关 |

> 常量 `FORCE_COMPONENT` 默认留空正是为了保持这个语义，**正常使用不要填** ——
> 它只是留给特殊场景的逃生口。

### 实测状态（2026-09-27）

✅ **功能已验证正常**（123云盘 实测）。

> ⚠️ 排查提示：LSPosed 日志里 `com.mfcloudcalculate.networkdisk` 的注入记录
> **可能看不到「匹配到 N 个 Hook」这一行**（日志停在 `PrefsBridge 已接入`），
> 但**功能本身是正常的** —— 这属于 LSPosed 日志侧的缓冲 / 分文件现象，
> **排查时请以实际行为为准，不要仅凭日志缺失判定未生效**。

### hook 点（Android Framework 公开 API，名称稳定）

| # | 类 | 方法 | 说明 |
|---|---|---|---|
| 1 | `android.app.Instrumentation` | `execStartActivity`（**所有重载**） | 所有 startActivity 的汇聚点 |
| 1b | `android.app.PendingIntent` | `getActivity`（所有重载） | 通知栏点击安装 |
| 2 | `android.content.pm.PackageInstaller` | `createSession` | 检测 session 安装路径 |
| 2b | `android.content.pm.PackageInstaller$Session` | `openWrite` | 开启 APK 源文件监听 |
| 2c | `android.content.pm.PackageInstaller$Session` | `commit` | 拦下 session，转发给默认安装器 |

### 两条路径

```
【Intent 路径】
  Instrumentation.execStartActivity / PendingIntent.getActivity
    -> 识别「安装类 Intent」：
         action == INSTALL_PACKAGE
         || type 含 "package-archive"
         || data 以 content:/file: 开头且 .apk 结尾
         || component/package 含 "packageinstaller" / "installer"
    -> 解绑：清 setPackage()/setComponent()，action 改 ACTION_VIEW，
             setDataAndType(data, APK_MIME)，
             加 NEW_TASK + GRANT_READ_URI_PERMISSION，去掉 EXTRA_RETURN_RESULT
    -> 交回系统 resolver -> 按「默认安装器」解析

【Session 路径】（不经过 resolver，任何默认安装器都拦不到）
  监听 FileInputStream 构造捕获刚被读取的 APK
    -> Session#commit 前拦下
    -> abandon 原 session，用 FileProvider 取 URI 转发给默认安装器
```

### 可调参数

| 常量 | 默认 | 说明 |
|---|---|---|
| `FORCE_COMPONENT` | `""` | **保持为空**；填写会强制指定组件，违背本功能初衷 |
| `SESSION_TAKEOVER` | `true` | 是否接管 PackageInstaller session 路径 |
| `STRIP_RETURN_RESULT` | `true` | 是否剥掉 `EXTRA_RETURN_RESULT` |
| `FRESH_APK_WINDOW_MS` | `60000` | 捕获到的 APK 文件有效期 |

---

## 4. douyin_nocrop —— 抖音不裁剪 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/douyin/DouYinNoCropHook.kt`（+ `NoCropReflect` / `NoCropVideoAspect` / `NoCropFitApplier`） |
| 移植来源 | `D:/Code/Android/APK/Hook/douyinnocrop-v1.1.0.apk`（io.github.dunxuan.douyinnocrop，libxposed API 102） |
| 目标 APK | `D:/Code/Android/APK/Hook/抖音.apk`（40.6.0 / versionCode 400601，55 个 dex） |
| 目标进程 | `com.ss.android.ugc.aweme` |
| 复核结论 | **5/5 hook 点全部正确**，无需改名 |

### 功能语义

Feed 流视频 / 图集按**原始宽高比完整显示**（等比贴合全屏容器），不再裁剪填充 9:16。
播放器回报真实尺寸后会以真实宽高比重算；净屏模式、详情页切换后自动 refit。

### hook 点（抖音 40.6.0 dexdump 实测）

| # | 目标 | 实测位置 | 结论 |
|---|---|---|---|
| 1 | `VideoItemParams#getAweme()` | `classes29.dex` | ✅ 未混淆；字段 `mAweme`、`mBaseFeedPlayerView` 均在 |
| 2 | `KeepSurfaceTextureView#onAttachedToWindow()` | `classes55.dex` | ✅ |
| 3 | `FeedImageViewHolder#bind(Aweme)` / `bind(Aweme,int)`（含 Full/Detail 子类） | `classes29.dex`（Full 同 dex，Detail 在 `classes19.dex`） | ✅ bind 在父类，`DetailFeedImageViewHolder extends FeedImageViewHolder` |
| 4 | `CleanModeViewModel#sA(CleanModeCommand,String,boolean)` | `classes29.dex` | ✅ 混淆名 `sA` 未变；实现按**参数签名**查找，抗改名 |
| 5 | `VideoPatchLayout#onVideoSizeChanged(VideoStateInquirer,PlayEntity,int,int)` | `classes47.dex` | ✅ 4 参签名不变 |

### 相关数据类（已验证）

| 类 | 位置 | 结论 |
|---|---|---|
| `Aweme` | `classes16.dex` | `getAid()` / `getVideo()` 未混淆；字段 `imageInfos`、`images : List` ✅ |
| `Video`（`getVideo()` 返回类型） | — | 尺寸字段 `width`/`height`（混淆别名 `t`/`s`）+ `aspectRatio`（宽松反射读取） |
| `RemoteImageView` | `classes23.dex` | 自身无实例字段，`mDraweeHolder` 在父类（Fresco `GenericDraweeView`） |
| `ScalingUtils$ScaleType` | `classes20.dex` | `FIT_CENTER` 常量 ✅ |
| `PlayEntity` / `VideoStateInquirer` | `classes47.dex` / `classes11.dex` | 仅作签名参数类型 |

### 与原实现的差异（修正 2 个 bug）

| # | 原 douyinnocrop | 问题 | 本实现 |
|---|---|---|---|
| 1 | `final float f = i / i2;` | **int 除法**：竖屏视频得 0 被 sanity 区间拦掉、横屏精度截断 | `w.toFloat() / h.toFloat()` 浮点除法 |
| 2 | 宽高对换 `i = i2; i2 = i;` | 顺序写错，**两个都变成 height** | 不做对换，直接使用回报的宽高 |

### 跳过条件（保护体验，任一命中即恢复默认布局）

- **评论区上下文**：`VideoItemParams.commentFeedPageId` 非空 / fragment 系字段类名含 `comment`·`cmt` / Activity 名含 `comment`·`cmt`
- **非主·详情页**：净屏模式激活时放行，否则仅 `MainActivity` / `DetailActivity`
- **图集详情面板展开**：`VideoItemParams.isDetailPagePanelShow`（实测为**字段**）或详情页非净屏
- **容器非全屏级**：父容器宽 < root 宽 85% 或高 < root 高 40%（半屏卡片不适配）

### 复核方法备忘（教训）

- 抖音有 55 个 dex，**不能**用「dex 字符串池扫描」定位类定义 —— 描述符被引用 ≠ 类定义在该 dex
  （实测 `KeepSurfaceTextureView` 的字符串出现在别的 dex）。必须按 **class_defs**（`dexdump` 的
  `Class descriptor` 行）定位，本项目的定位结果见 `build/analysis/dex/dump-p*.txt`。
- 旧版模块（douyinnocrop 1.1.0，面向旧抖音）的全部 hook 点在 40.6.0 依然有效，
  连混淆名 `sA` 都未改；但 `width`/`height` 的混淆别名 `t`/`s` 需要宽松反射兜底。

---

## 5. cc_card_order —— 控制中心卡片排序 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/systemui/ControlCenterOrderHook.kt`（`MiuiPluginHook`） |
| 目标进程 | `com.android.systemui`（类在 `miui.systemui.plugin` 插件内） |
| 参考 | HyperStar `QSControlCenterList` |
| 参数 | `HookParam.CardOrder()`（模块内仿控制中心的长按拖拽排序页，`CardOrderScreen`） |

### 功能语义

在模块内拖拽调整控制中心各卡片位置（磁贴卡片 / 媒体 / 亮度 / 音量 / 融合设备中心 /
设备控制 / 列表 / 编辑按钮），通过改写各控制器的 `getPriority()` 生效。
数值越小越靠上；某张卡未配置（-1）时回退原生值，行为与系统完全一致。

### hook 点（系统界面组件 18.3.2.22.0）

| hook 点 | 原生优先级 |
|---|---|
| `PluginInstance$PluginFactory#createPluginContext`（插件 ClassLoader 捕获入口） | — |
| `…main.qs.QSCardsController#getPriority` | 20（磁贴卡片） |
| `…main.media.MediaPlayerController#getPriority` | 30（媒体） |
| `…main.brightness.BrightnessSliderController#getPriority` | 31（亮度） |
| `…main.volume.VolumeSliderController#getPriority` | 32（音量） |
| `…devicecenter.entry.DeviceCenterEntryController#getPriority` | 50（融合设备中心） |
| `…devicecontrol.DeviceControlsEntryController#getPriority` | 51（设备控制） |
| `…main.qs.QSListController#getPriority` | 100（列表） |
| `…main.qs.EditButtonController#getPriority` | 200（编辑按钮） |

### 实现要点

- `onPluginLoaded(loader)` 里按 `CC_ORDER_CARDS` 逐个 `Class.forName(…, false, loader)`，
  不存在的控制器跳过并 logw（版本漂移防御）；全部挂不上时 logw 提示。
- 读取配置：`PrefsBridge.getInt(HookPrefs.configKey(id, cardKey), -1)`，`>=0` 才生效。
- ⚠️ **消费方是 `MainPanelContentDistributor` 构造时按 `getPriority()` 升序排列 childControllers，
  修改配置后需重启系统界面才会重排**。

---

## 6. cc_card_tiles —— 磁贴卡片自定义内容 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/systemui/CardStyleTilesHook.kt`（`MiuiPluginHook`） |
| 目标进程 | `com.android.systemui`（类在 `miui.systemui.plugin` 插件内） |
| 参考 | HyperStar `QSCardTileList` |
| 参数 | `HookParam.MultiSelect("tiles")`（建议 2 或 4 个；留空 = 跟随系统） |

### 功能语义

自定义控制中心顶部大磁贴卡片的内容（WiFi / 移动数据 / 蓝牙 / 手电筒 / VoWiFi），
替换系统原生的磁贴组合。系统原生 `getCardStyleTileSpecs()` 只返回
`wifi+cell`（支持移动数据）或 `wifi+bt` 两组；本模块替换后可自由组合。

### hook 点（系统界面组件 18.3.2.22.0）

| hook 点 | 做了什么 |
|---|---|
| `PluginInstance$PluginFactory#createPluginContext` | 插件 ClassLoader 捕获入口 |
| `miui.systemui.controlcenter.qs.QSController#getCardStyleTileSpecs` | 返回模块配置的 tile spec 列表（`wifi` / `cell` / `bt` / `flashlight` / `vowifi1` / `vowifi2`） |

### 实现要点

- 配置值以 `|` 连接存储（`HookPrefs.configKey(id, "tiles")`）；空 / 未配置时
  `chain.proceed()` 原样返回，跟随系统。
- ⚠️ HyperStar 还额外 hook `QSCardItemView#updateBackground` 给非默认磁贴补大卡片背景图——
  这部分属视觉美化，依赖插件内 drawable 资源名，**暂未实现**；非默认磁贴用默认卡片样式渲染，
  功能不受影响。

---

## 7. status_bar_meter —— 状态栏功耗/温度仪表 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/systemui/StatusBarMeterHook.kt`（配置 + 贡献者）、`.../systemui/meter/StatusBarMeterHookBase.kt`（hook 点与视图，与 §9 共用）、`.../meter/StatusBarMeterState.kt`（合并渲染）、`.../meter/MeterReader.kt`（数据源） |
| 目标进程 | `com.android.systemui`（主 APK，非插件） |
| 参数 | 20 项（见「参数页形态」）：4 槽位 + 排布 / 数值格式 / 字体 / 对齐 / 宽度 / 边距 / 空隙 + 刷新间隔 |
| 参数 UI | 走**独立整屏页**（`HookParam.FullPage` → `HookParamsScreen`），形态同「控制中心卡片排序」 |
| 默认 | **关闭**（`defaultEnabled = false`）；开启后默认 = 功耗 + 电池温度、双行排布 |

### 功能语义

接管状态栏「实时网速」的显示位置，改为显示所选指标：功耗（W）、电流（mA）、
CPU 温度、电池温度。最多 4 项，可单行 / 双行排布。

> 网速已拆成独立的 `status_bar_speed`（见 §8）—— 两者共用同一个原生显示位，
> 同时开启时按「仪表在前、网速在后」合并成单行 / 双行文本。

### 参数页形态

**独立整屏页**（`HookParam.FullPage` → `HookParamsScreen`），每项参数占一整行：左侧标题 + 说明、
右侧当前取值；点按整行展开候选列表，数值用 −/＋ 步进、**也可以点数字手动输入**。
底部是「恢复默认」与「重启目标应用生效」。

> 2026-10-04 曾按 HyperCeiler「电池信息」页做过一次形态重构（总开关卡 + 分组参数卡 +
> 开关行 / 滑条行），真机显示不正常，已按用户要求**整体回退**到上面的逐行形态。

| 参数 | 类型 / 选项 | 默认 |
|---|---|---|
| `slot1` ~ `slot4` | `Select`：关闭 / 功耗 / 电流 / CPU 温度 / 电池温度 | 功耗 / 电池温度 / 关 / 关 |
| `layout` | `Select`：单行 / 双行 | 双行 |
| `decimals` | `IntRange` 0 ~ 2（功耗 / 电流的小数位） | 1 |
| `temp_decimal` | `Select`：取整 / 一位小数（温度的小数位） | 取整 |
| `hide_unit` | `Select`：显示 / 全部隐藏 / 仅隐藏温度 / 仅隐藏功耗与电流 | 显示 |
| `reverse_order` | `Select`：正序 / 反转 | 正序 |
| `in_charge` | `Select`：始终显示 / 仅充电时 | 始终显示 |
| `font_style` | `Select`：跟随系统 / 细体 / 加粗 | 跟随系统 |
| `font_size_sp` | `IntRange` 0 ~ 24 sp（0 = 跟随系统） | 0 |
| `align` | `Select`：保持原生 / 靠左 / 居中 / 靠右 | 保持原生 |
| `fixed_width` | `IntRange` 0 ~ 120 dp（0 = 不干预） | 0 |
| `left_margin` / `right_margin` | `IntRange` 0 ~ 16 dp（0 = 保持原生） | 0 |
| `vertical_offset` | `IntRange` −20 ~ 20 dp（正值下移） | 0 |
| `gap_left` / `gap_right` | `IntRange` 0 ~ 30 dp | 0 |
| `refresh_ms` | `IntRange` 500 ~ 5000 ms | 1000 |

**「外边距」和「空隙」是两回事，别混**：

- `left_margin` / `right_margin` → 视图**外面**的 `layoutParams` 边距，决定它与相邻图标、容器的距离；
- `gap_left` / `gap_right` → 视图**内面**的 `setPadding`，决定框边到文字的留白。

**排布语义（2026-10-04 定稿）**：`layout = 双行` 时**网速固定占左列、仪表固定占右列**，
列内各占两行 —— **与开了几个槽位无关**（早先版本让列分配跟着槽位数走，已废弃）。
两列间距 = 网速的 `gap_right` + 仪表的 `gap_left` + 内置 6dp。

**仪表槽位的列位（2026-12-03 修正）**：仪表自己那两行里，槽位号 → 格子位置**硬绑定**：

| | 左列 | 右列 |
|---|---|---|
| 上行 | `slot1` | `slot3` |
| 下行 | `slot2` | `slot4` |

即 4 项全开时是「1 3 / 2 4」，只开 2 项时是「1 / 2」—— 同一套视觉顺序。
`slot = 关闭` 和「这次读不到值」（功耗需 `voltage_now` + `current_now` 同时可读，
CPU 温度扫空后有 30 秒退避）都只留空格位，**不会让后面的项往前挤**。
早先版本按「本次渲染出的段数对半切」（4 段 → `1 2 / 3 4`，3 段 → `1 3 / 4`），
2 项和 4 项是两套顺序，已废弃。

**除字号外，样式类参数一律「0 或默认值 = 不干预」**——原生视图的宽度、边距由系统状态栏
布局决定，参数没设就不该覆盖它（否则默认值会把原生边距抹成 0）。

> **2026-10-04 补 UI**：`font_style` / `align` / `fixed_width` / `left_margin` / `right_margin` /
> `vertical_offset` / `reverse_order` / `in_charge` / `temp_decimal` 这 9 项此前**只在 hook 层被读取、
> `HookCatalog` 里没有声明** —— UI 改不了、只能吃默认值，等于一批看不见的旋钮。现已全部补上声明。
> 同时把与 `font_style = 加粗` 完全等效的 `bold` 开关**合并掉**（加粗只剩一个入口），
> `Contributor.bold` 字段已删除。

### 为什么要「接管」而不是自己插布局

原生网速本来就占着状态栏右侧一个槽位（`IconManager` 里 `type == 9` 直接
`inflate(R.layout.network_speed)`）。直接把它的文本换掉，就不用自己造图标槽、
不用 ByteBuddy 生成假图标类，也就不存在与原生布局打架的问题。

### hook 点（系统界面 17.03.260226.r）

| hook 点 | 做了什么 |
|---|---|
| `NetworkSpeedController#updateText(String[])` | 原生推送路径：把 `args` 换成仪表文本后 `proceed` |
| `NetworkSpeedController#-$$Nest$mupdateVisibility(Controller, String)` | 计算 `visible` 前把 `mShowNetworkSpeed` / `mNetworkConnected` 钉成 `true`（强制可见） |
| `NetworkSpeedView#setNetworkSpeed(String, String)` | 视图写入路径：同样换成仪表文本 |
| `NetworkSpeedView#updateNetworkSpeed$1()` | **原生把 `mNetworkSpeedNumber` / `mNetworkSpeedUnit` 写进两个 TextView 的唯一出口** —— 它的 `TextUtils.equals` 守卫因原生值带尾空格而恒为假，所以每次都会重写，是「文本被原生盖回去」的根源。这里整方法替换，改为写我们的文本 |
| `NetworkSpeedView#updateResources$15()` | 系统重套文字外观（内部 `setTextAppearance` 会把字号打回原生 7dp / 6.4dp）→ after-hook 重新套用样式 |
| `NetworkSpeedView#onFinishInflate()` | 缓存视图引用、起定时刷新 |
| `NetworkSpeedView#onDensityOrFontScaleChanged()` / `onMiuiThemeChanged(boolean)` | 系统重套文字外观后，重新套用字号 / 字重 / 对齐 / 宽度 / 边距 / 垂直偏移 |

### 关键坑

1. **原生开关关闭时图标根本不会被创建**。`visible = mShowNetworkSpeed && mNetworkConnected && !mIsMinimalismModeOn`，
   开关关闭 → `visible` 恒 `false` → `setNetworkSpeedIcon` 从不调用 → `IconManager` 里
   连 `NetworkSpeedView` 都不会 inflate。所以必须拦 `-$$Nest$mupdateVisibility`
   把两个布尔字段钉死，否则「hook 挂上了但什么都没发生」。
   （`mIsMinimalismModeOn` 是省电精简模式，属用户主动选择，不强行覆盖。）
2. **`-$$Nest$mupdateVisibility` 是 D8 合成的静态访问桥**，名字里带 `-` 和 `$`，
   Java 里非法（jadx 会显示成 `m1604$$Nest$mupdateVisibility`）。dex 里的真实名字是
   `-$$Nest$mupdateVisibility`；代码里另留了一条「静态 + 两参 + 首参是控制器 +
   名字含 updateVisibility」的兜底匹配，防工具链改名。
3. **改参数必须 `chain.proceed(Object[])`**：libxposed API 102 的 `Chain.getArgs()`
   返回不可变 `List`，`chain.args[i] = ...` 会抛 `UnsupportedOperationException`
   （被 `BaseHook` 的回调 try 吞掉，表现为「静默不生效」）。
4. **视图不可见时 `setNetworkSpeed` 会提前 return**（`!mVisibleByController || mBlocked`），
   所以定时器里先 `setVisibilityByController(true)` + `setBlocked(false)` 再写文本。
5. **原生只在网速变化时推送**，功耗 / 温度会「冻住」，因此仪表自带主线程 Handler
   定时刷新（间隔可配，默认 1000ms）；状态栏重建后 `WeakReference` 失效即自动停机，
   等新视图的 `onFinishInflate` 再启动。
6. **thermal 节点里混着大量阈值节点，必须黑名单剔除**。本机 96 个 `thermal_zone` 中
   `cpu-hw-trip-0` / `cpu-hw-trip-1` 恒为 `95000`（95℃ 是**触发阈值**，不是温度）、
   `sdr0` / `sdr0_pa` 恒为 `-273000`、`*-bcl-lvl*` / `*-ibat-lvl*` 恒为 `0` 或负值。
   早先实现按「`type` 含 `cpu`」顺序取第一个命中节点并缓存路径 → 撞上 `cpu-hw-trip-0`
   就**永远卡在 95℃**（`File.listFiles()` 顺序不保证，属必然踩中）。现在改为
   「黑名单（`trip`/`lvl`/`limit`/`ibat`/`bcl`/`sdr`/`vsense`/`virtual`/`dummy`）
   + 按 zone 序号排序 + 组内取最高 + 1 ~ 150℃ 范围校验」，本机读到 44 ~ 61℃ 的真实核心温度。
7. **槽位视图必须走独立样式通道，否则「温度行」会被自己的 hook 裁掉**。
   槽位视图是反射 new 出来的 `NetworkSpeedView`，因此同样会被
   `onDensityOrFontScaleChanged` / `onMiuiThemeChanged` 的 hook 扫到，进而执行
   `applyStyle()` → `applyLayout()`。而 `applyLayout()` 里写着 `number.maxLines = 1`
   —— 那是给**原生网速视图**的规则（它把数字和单位拆成两个框、各限一行），
   套到槽位上就把第二行温度裁掉；文本还在字符串里，于是表现为
   **「心跳日志有两行、屏幕上只有一行」**。实测改一次系统字号即 100% 复现，
   且不会自愈，必须重启 SystemUI。

   修法分三层（缺一不可）：

   | 层 | 位置 | 作用 |
   |---|---|---|
   | 隔离 | `StatusBarMeterHookBase.applyLayout()` 开头 `if (MeterSlot.isSlotView(view)) return` | 从根上不让原生排布规则碰到槽位 |
   | 专道 | `applyStyle()` 对槽位改走 `MeterSlot.applyTextStyle()` | 只改字号 / 字重 / 对齐，**绝不碰 `maxLines` / `isSingleLine` / `unit.visibility` / 容器结构** |
   | 自愈 | tick 里 `MeterSlot.repairIfBroken()` | 兜住所有未知路径（原生 `setTextAppearance`、状态栏重建…），1 秒内修回 |

   同一个坑还有第二个副作用：原生 `updateResources$15()` 每次配置刷新都会执行
   `mNetworkSpeedNumberText.setTranslationY(-number_offset)` /
   `mNetworkSpeedUnitText.setTranslationY(+unit_offset)` —— 这是给原生「两个框上下错位
   叠成两行」用的，槽位复用同一字段就被抬上去，表现为**文字整体上移、底部被切**。
   `applyTextStyle()` / `write()` / `repairIfBroken()` 都会调 `resetTranslationY()` 归零，
   **且只归零 Y** —— 容器的 `onLayout` 把所有子 View 都摆在 x=0、位置完全由
   `translationX` 决定，归零 X 会让视图滑到容器左边界。

   槽位的固定行数已提取成常量 `MeterSlot.MAX_LINES = 2`，`create()` 与
   `repairIfBroken()` 共用同一个值，避免两处写死后不同步。心跳日志现在带
   `高 / 行数 / 单行 / 位移Y` 四个诊断字段，下次出问题可直接从日志判断是
   `maxLines` 被改还是高度被压。

### 数据源（全部只读，无 MIUI 私有 API）

| 指标 | 来源 | 换算 |
|---|---|---|
| 功耗 | `/sys/class/power_supply/{battery,bms,Battery,…}/current_now` × `voltage_now` | `P = V×A`（µV × µA ÷ 1e12），取绝对值 |
| 电流 | 同 `current_now` | `|µA| / 1000` → mA |
| 电压兜底 | 电池广播 `"voltage"` | mV ÷ 1000 |
| CPU 温度 | 扫 `/sys/class/thermal/thermal_zone*/type`，**先黑名单剔除阈值节点**，再按 `cpu` → `soc` → `ap` → `gpu` 分组，组内取最高值 | 原始值 > 1000 视为毫摄氏度；只接受 1 ~ 150℃ |
| 电池温度 | 电池广播 `"temperature"` | 十分之一摄氏度 ÷ 10 |
| 网速 | `TrafficStats.getTotalRxBytes() + getTotalTxBytes()` 差分 | ÷ 间隔 → B/s，≥1024 KB/s 转 MB/s |

节点不存在 → 该项本次不显示（不是显示 `0`），避免把「读不到」误报成「功耗为零」。

---

## 8. status_bar_speed —— 状态栏实时网速 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/systemui/StatusBarSpeedHook.kt`（配置 + 贡献者）+ 共用 `meter/StatusBarMeterHookBase.kt`、`meter/StatusBarMeterState.kt`、`meter/MeterReader.kt` |
| 目标进程 | `com.android.systemui`（主 APK，非插件） |
| 参数 | 20 项（见「参数页形态」）：样式 / 排布 / 数值格式 / 符号 / 低速隐藏 / 字体 / 对齐 / 宽度 / 边距 / 空隙 + 刷新间隔 |
| 参数 UI | 走**独立整屏页**（`HookParam.FullPage` → `HookParamsScreen`） |
| 默认 | **关闭**（`defaultEnabled = false`） |

### 功能语义

显示实时网速：`TrafficStats` 收发总量差分 ÷ 间隔 → B/s，按 KB/s 显示，
≥ 1024 KB/s 自动转 MB/s。收发**分开差分**，「上下行」样式才能给出两个独立的值。

### 参数页形态

结构同 §7：**独立整屏页**，逐行 −/＋ 步进 + 点数字手动输入。

| 参数 | 类型 / 选项 | 默认 |
|---|---|---|
| `style` | `Select`：值和单位单行 / 值和单位双排 / 上下行单行 / 上下行双排 | 值和单位单行 |
| `swap_places` | `Select`：上传在上 / 下载在上 | 上传在上 |
| `layout` | `Select`：跟随样式 / 单行 / 双行 | 跟随样式 |
| `decimals` | `IntRange` 0 ~ 2 | 1 |
| `hide_unit` | `Select`：显示 / 隐藏（`KB/s`、`MB/s` 整段一起隐藏） | 显示 |
| `hide_arrow` | `Select`：显示 / 隐藏（`↑` `↓` 箭头） | 显示 |
| `hide_per_s` | `Select`：显示 / 隐藏（隐藏 `/s`，只留 `KB`、`MB`） | 显示 |
| `hide` | `Select`：不隐藏 / 低于阈值时隐藏 | 不隐藏 |
| `hide_slow` | `IntRange` 1 ~ 2048 KB/s（收发合计） | 64 |
| `hide_all` | `Select`：正常显示 / 一律留空（配合「低速隐藏」，相当于临时关掉显示） | 正常显示 |
| `font_style` | `Select`：跟随系统 / 细体 / 加粗 | 跟随系统 |
| `font_size_sp` | `IntRange` 0 ~ 24 sp（0 = 跟随系统） | 0 |
| `align` | `Select`：保持原生 / 靠左 / 居中 / 靠右 | 保持原生 |
| `fixed_width` | `IntRange` 0 ~ 120 dp（0 = 不干预） | 0 |
| `left_margin` / `right_margin` | `IntRange` 0 ~ 16 dp（0 = 保持原生） | 0 |
| `vertical_offset` | `IntRange` −20 ~ 20 dp（正值下移） | 0 |
| `gap_left` / `gap_right` | `IntRange` 0 ~ 30 dp（框内留白，非外边距） | 0 |
| `refresh_ms` | `IntRange` 500 ~ 5000 ms | 1000 |

**`style` 与 `layout` 的分工**：`style` 决定这段文本**长什么样**（几个片段、怎么拼），
`layout` 决定**断不断行**。`layout = 跟随样式` 时按 `style` 推导 ——
`值和单位双排` / `上下行双排` 语义上就是双行。

**上下行顺序固定「上传在上、下载在下」**，`swap_places` 可换。`rxTx()` 里先给 tx。

### 为什么和 `status_bar_meter` 分成两个 Hook

原生**只有一个**网速显示位。两个功能想各自独立开关、独立调参数，就必须共用这个位，
所以显示引擎（hook 点安装、视图缓存、定时刷新、字体样式）抽到 `StatusBarMeterHookBase`，
两个 Hook 各自只提供一个「文本贡献者」（`StatusBarMeterState.Contributor`）：

| | `status_bar_meter` | `status_bar_speed` |
|---|---|---|
| `order` | 0（排在前） | 10（排在后） |
| 渲染 | 4 槽位任选指标 | 单个网速值 |
| 刷新间隔 | 自己配 | 自己配（实际取两者最小值） |
| 样式（字重 / 对齐 / 宽度 / 边距 / 垂直偏移） | 自己配 | 自己配（**实际以 `order` 最小者为准**） |

`Contributor` 接口除 `order` / `render` 外**全部有默认实现**，新加一个贡献者只需实现这两个成员。
样式类参数的默认值都是「0 = 不干预」，避免默认值把原生视图的宽度 / 边距抹成 0。

合并规则在 `StatusBarMeterState.compose()`：按 `order` 升序拼各贡献者的片段；
双行 = 第一段进「数字」TextView、其余进「单位」TextView；单行 = 全部拼进数字框、
单位框留空。**有贡献者但都没内容**（例如设了「仅充电时显示」而当前没插电、或网速低于
隐藏阈值）→ 写空串把原生内容顶掉；只有视图尚未就绪（`reader == null`）才返回 `null`，
交还原生行为。

### 关键坑

1. **hook 点只能装一次**：两个 Hook 都会走 `onHook()`，靠
   `StatusBarMeterState.claimInstaller()` 保证只装一遍（后到的只注册贡献者）。
2. 其余坑同 §7（`-$$Nest$mupdateVisibility` 钉字段、改参必须 `proceed(Object[])`、
   定时器里先 `setVisibilityByController(true)` 再写文本）。

---

## 9. cloudmusic_no_smartplay_loading —— 去掉心动模式加载弹窗 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/cloudmusic/CloudMusicNoSmartPlayLoadingHook.kt` |
| 目标 APK | `D:/Code/Android/APK/Hook/com.netease.cloudmusic9.6.13.apk`（9.6.13，`versionCode=9006013`） |
| 目标进程 | `com.netease.cloudmusic`（实测只有这一个进程） |
| 实测结论 | ⚠️ 9.6.13 上已失效两次；当前方案改挂 `showAIModeLoadingDialog` 并覆盖两份实现，**离线 dex 已核对，待真机复测** |

### 功能语义

开启心动模式、或在歌曲列表里切歌触发心动模式时，屏幕中央会弹出一个
黑底半透明圆角、红心 WebP 动画 +「正在打开心动模式...」的加载弹窗，
持续到推荐接口返回（约 2–5 秒），期间下方界面不可点。

本 Hook 只去掉这个弹窗，**心动模式本身照常工作**（推荐接口、切歌续播均不受影响）。

### hook 点（当前方案，2026-10-26 第四次适配）

```kotlin
# 主方案（最稳）：第三方库方法，类名跨版本稳定，不依赖任何混淆名
com.afollestad.materialdialogs.g#show()V          # 按文案「正在打开心动模式」过滤

# 精准方案（命中时更早拦住）：遍历所有声明该方法的类
<播放页基类>#showAIModeLoadingDialog(boolean, String)   // 9.6.13 = activity.ma
i1.c#showAIModeLoadingDialog(boolean, String)           // 9.6.13 第二份实现（com.cmbridge 桥接）
```

> 旧的 `showDialog(boolean, String)` 方案已弃用，原因见下方「9.6.13 二次失效」。

### 为什么最终加了 `MaterialDialog#show()` 兜底（第四次失效的教训）

前三次都在「找网易云内部的入口方法」，结果是**挂载成功、日志零触发**。
根因有两层：

1. 同一功能被编译出多份实现（`ma` + `i1.c`），挂一份漏一份；
2. 网易云带 **Tinker 热更新**，Hook 比补丁装载早 35ms 挂完，且
   `DelegateLastClassLoader` 让补丁里的类覆盖 APK 里的同名类 ——
   「挂上的 Method」和「实际执行的 Method」根本不是同一个对象。

**换思路：不再猜网易云内部怎么走，直接挂「弹窗显示」这个必经动作。**

`com.afollestad.materialdialogs.g#show()` 的优势：

| 项 | 说明 |
|---|---|
| 类名稳定 | 第三方库（`com.afollestad`），包名由库作者决定，网易云的 R8 配置动不了 |
| 必经之路 | 不管从 `ma`、`i1.c` 还是未来第三条路径创建，弹窗显示**必须**调 `show()` |
| 文案可读 | 网易云在 `show()` **之前**就 `textView.setText(str)`，拦截时文本已在 View 树里 |

**必须按文案过滤**：这个基类被网易云到处用（会员续费、私信、网络提示…），
不加过滤会把所有 MaterialDialog 全干掉。判据是弹窗 View 树里的文本是否含
「正在打开心动模式」。

读文本走两条路径：优先 `Window#getContentView` + `android.R.id.content`
（MaterialDialog 构造时就 setContentView，一定拿得到），
为空再退 `getDecorView()`（弹窗未 attach 时 DecorView 可能还没有内容）。

### 定位过程（两次弯路 + 一个可复用的抓栈手法）

1. **按资源 ID 搜常量 —— 走不通。** 文案来自 `R.string.gk_`（`0x7f1327a8`），
   但 `dexdump` 与自写 dex 扫描器在全部 20 个 dex 里都搜不到这个常量：
   代码实际取的是 `w21.f.U0` 字段（`sget`），不是 `const`。
2. **按「心动模式 = SmartPlay」追进程间消息 —— 走不通。** `qp0.z0#y4` 里确实有
   `sendMessageToClient(903 = SMARTPLAY_LOADING, ...)`，但**把它拦掉之后弹窗照旧出现**：
   真正的弹窗是播放页 Activity **本地**构建的 MaterialDialog，与那条消息无关。
   （该方案已回滚，勿再尝试。）

**真正一击命中的办法：抓 `Dialog#show` 的调用栈。** 临时在 Hook 里挂上
`android.app.Dialog#show()`，打印 `thisObject` 类名 + 业务栈帧，得到：

```
Dialog.show -> com.afollestad.materialdialogs.k
    at com.netease.cloudmusic.activity.ha.showDialog(180)
    at com.netease.cloudmusic.activity.ha.W7(1)
    at com.netease.cloudmusic.activity.ha$c.onLoadSuccess(45)
```

`showDialog` 的实现与现象逐条对应（`ha.java:378`）：

```java
inflate(w21.e.f292516c)                                      // 弹窗布局
findViewById(w21.d.f292419b).setImageDrawable(mWebpDrawable)  // 红心 WebP 动画
hk.a.a(this).b(false).r(view, false).e(-872415232)            // 背景 0xCC000000（黑底半透明）
    .j(false).s(new b()).g();
getWindow().setLayout(NeteaseMusicUtils.w(200.0f), -2);        // 宽 200dp、居中
str = getString(w21.f.U0);                                     // 文案「正在打开心动模式...」
mWebpDrawable.start();
aiModeLoadingDialog.show();
animHandler.postDelayed(..., 5000L);                           // 最长 5 秒后自动关闭
```

### 为什么跳过 `showDialog` 是安全的

`dismissAIModeLoadingDialog()`（`ha.java:423`）第一句就是
`if (aiModeLoadingDialog == null || !isShowing()) return;`，
所以「从未创建过弹窗」不会 NPE，也不会留下悬空定时器。

### 版本变化：9.6.08 → 9.6.13 已失效一次，现已改为锚点定位 ✅（2026-10-24）

**失效原因**：`activity.ha` 与 `showDialog` 都是 **R8 混淆名**。9.6.13 重新出包后：

| | 9.6.08 | 9.6.13 |
|---|---|---|
| 播放页基类 | `activity.ha`（父类 `activity.m`） | `activity.ma`（父类同为 `activity.m`，`showDialog(Z,String)V` 签名一字未变） |
| `activity.ha` 这个名字 | 就是播放页 | **被一个无关 lambda 类占用**（`<init>(activity.ma,int)` + `invoke()`） |

所以旧代码 `requireClass("activity.ha")` 依然能拿到类，但类里没有 `showDialog` →
`replace()` 返回 null、只打一条 `logw`、Hook 仍记为「装载成功」→ **静默失效**。
弹窗逻辑本身一个字都没改（连红心 WebP 的 URL 都一样）。

**现在的定位**（三层，通用工具见 `libhook/.../base/AnchorFinder.kt`）：

1. **已知名单** `KNOWN_HOSTS`：`activity.ma`(9.6.13) / `activity.ha`(9.6.08)，逐个验证是否**声明**了 `showDialog`
2. **manifest 锚点** `activity.PlayerActivity` —— 在 manifest 里注册过，R8 不能改名
3. **继承链**：从 PlayerActivity 沿父类向上，找第一个**自己声明**了 `showDialog(boolean,String)` 的类
   （两版实测都在 3 层之内；必须用 `getDeclaredMethod`，用 `getMethod` 会误命中每一层祖先）

全 APK 里声明 `showDialog(Z,String)V` 的只有 2 个类（另一个是与 Activity 无关的普通类），
靠继承链天然只会命中正确的那个。定位失败会打 **ERROR** 日志，不再静默。

> 通用方案与「新增 Hook 强制检查清单」见 [混淆名Hook方案.md](混淆名Hook方案.md)。

### 9.6.13 二次失效：一份功能两份实现（2026-10-26）

上一轮改成「锚点定位」后，9.6.13 上**又失效了**，但这次现象完全不同 ——
日志说挂载成功、弹窗照旧：

```
D 已知名单命中：com.netease.cloudmusic.activity.ma
I 已挂载：com.netease.cloudmusic.activity.ma#showDialog（拦截加载弹窗）
I Hook 装载成功（拦截 1 个）
```

**类名和签名都没问题**（`ma` 仍在 `PlayerActivity → t8 → u4 → ma` 链上，
`showDialog(Z,String)V` 一字未变）。真正的问题是：**全日志没有任何一条「已拦截」**，
说明 `showDialog` 从未被调用。

**根因：9.6.13 里同一功能存在两份实现。** 全 20 个 dex 扫描，声明
`showAIModeLoadingDialog(Z,String)V` 的类有**两个**：

| 类 | 说明 |
|---|---|
| `com.netease.cloudmusic.activity.ma` | 播放页基类（旧路径，hook 挂的是这里） |
| `i1.c` | 新增的独立实现，经 `ServiceLoader.put(kj2.b.class, "com.cmbridge.CMMiniBarMessageServiceDefaultImpl", i1.c.class, false)` 注册；**9.6.08 无此注册** |

两者结构几乎一致（黑底 `-872415232`、200dp 宽、红心 webp、`aiModeLoadingDialog` 字段），
引用同一个字符串资源 `0x7f1325a7`（「正在打开心动模式...」）—— `ma` 用 `x01.f.U0`、
`i1/c` 用 `z1.Ul`，**两者值相同**，各带一份 webp URL。

所以只挂 `ma#showDialog` 时，桥接那条路径照旧弹窗，表现为「Hook 挂载成功但功能失效」。

**为什么改挂上游 `showAIModeLoadingDialog` 更安全**（而不是继续加挂第二个 `showDialog`）：

它是弹窗的唯一入口，内部只有三件事：

```java
if (this.isPrepareShow) return;      // ① 防重复
this.isPrepareShow = true;           // ② 置标志
if (mWebpDrawable != null) showDialog(z, str);   // ③ 弹窗
else 下载红心 webp，回调里再 showDialog
```

在入口直接返回，三件全不发生：

| 关注点 | 结果 |
|---|---|
| 弹窗 | 不创建、不 show |
| `isPrepareShow` | **保持 false**。旧方案拦 `showDialog` 时它已被置 true，留下「已置 true 但永远不弹」的脏状态 |
| 红心 webp | 连下载都不发起。旧方案里动画已 `start()` 却因 Dialog 未创建而没人 `stop()`（`stop()` 挂在 Dialog 的 onDismissListener 上），白耗电 |
| `dismissAIModeLoadingDialog()` | 首句 `if (kVar == null || !kVar.isShowing()) return;` → 弹窗为 null，`onResume` / `onDestroy` / 802 收起分支全部安全空转，不 NPE |
| 心动模式本身 | 不受影响：真正的模式切换走 `utils.jj` 的 RPC 播放链，不经过本方法（签名是 `void`） |

⚠️ **绝对不要往上游再挂 `handleMessage` / `dispatchPlayCommand`**：这两个方法覆盖切歌、
播放错误、音量、进度同步等 12+ 个分支，拦在那里会直接搞坏播放页。

**当前定位**（返回全部命中，不要求唯一）：

1. **已知名单**：只放播放页基类（`activity.ma` / `activity.ha`），逐个验证是否**声明**了目标方法。
   桥接实现是纯混淆名、版本间会换名，不写死，靠第 3 层覆盖。
2. **manifest 锚点 + 继承链**：`activity.PlayerActivity` 沿父类向上找第一个自己声明了目标方法的祖先。
3. **DexKit 扫 dex**：`DexAnchorScanner.findDeclaringClasses()` 返回**所有**命中类并逐个补挂
   （旧接口 `findDeclaringClass()` 只返回唯一命中，遇到「两份实现」会直接放弃）。
   结果按 APK 指纹缓存，App 不变时第二次启动只读缓存、不碰原生库。

> 本节的关键教训已回填到 [混淆名Hook方案.md](混淆名Hook方案.md)：
> **「方法签名唯一」这个假设不成立**，同一功能可能被编译出多份实现。

### 反 hook 检测（本次未触发）

APK 自带 native 风控（`libsec-lib.so` / `libnetmobsec-4.4.7.so` / `libnetdev-1.0.0.so`
里含 `xposed` / `de.robv` / `TracerPid` 等特征）。本次真机实测全程未见闪退或异常，
故暂不处理检测面；若日后出现闪退，再单独针对检测点处理。

---

## 10. alarm_swap_snooze_dismiss —— 上滑改为延迟提醒 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/clock/AlarmSwapSnoozeDismissHook.kt` |
| 目标 APK | `D:/Code/Android/APK/Hook/com.android.deskclock_18.28.0.apk`（18.28.0，真机 `versionName=18.28.0 / versionCode=1306002800`，与素材同版本） |
| 目标进程 | `com.android.deskclock`（单进程，实测只有这一个） |
| 实测结论 | ✅ 真机验证：上滑 → 延迟提醒（闹钟排到 1 分钟后）、按钮 → 关闭闹钟、文案同步 |

### 功能语义

闹钟响铃时，原本「上滑一下就关闭闹钟」，而屏幕中央的「1 分钟后提醒」按钮才是延迟提醒 ——
前者极易误触，直接关掉闹钟。本 Hook 交换两个操作：

| 操作 | 原生 | 本 Hook |
|---|---|---|
| 上滑 | 关闭闹钟（`EVENT_ALARM_DISMISS_BY_SWIPE`） | **延迟提醒** |
| 点中央按钮 | 延迟提醒（`EVENT_ALARM_SNOOZED_BY_CLICK`） | **关闭闹钟** |

界面文案同步交换：按钮显示「关闭闹钟」，底部提示由「滑动关闭闹钟」改成「滑动延迟提醒」。

### 定位（jadx 18.28.0）

```
DefaultAlarmAlertScreenController$DragCallback#onViewReleased
  → AlertScreenController#dismiss()          → listener.onDismiss(false)   ← 上滑
DefaultAlarmAlertScreenController#init 里 mSnooze.setOnClickListener
  → AlertScreenController#snooze()           → listener.onSnooze()        ← 点按钮
AlarmAlertFullScreenActivity 实现 AlertScreenController.AlertScreenListener
  → onDismiss(boolean) / onSnooze()
```

两条手势最终都汇聚到 Activity 的两个回调，因此 hook 放在这里可同时覆盖
默认界面与「生活早报（`AlarmLifePostScreenController`）」界面。

### 策略

| Hook 点 | 处理 |
|---|---|
| `AlarmAlertFullScreenActivity#onSnooze()` | 改为执行原 `onDismiss(false)` 的动作：`dismiss(false, false, true)` |
| `AlarmAlertFullScreenActivity#onDismiss(boolean)` | 改为执行原 `onSnooze()` 的动作：`snooze(true)` |
| `DefaultAlarmAlertScreenController#init()` | 文案替换（`mSnoozeHint` / `mAlertSliderHide`） |

```kotlin
// 计时器响铃不参与交换（mTimerViewRoot 可见时原样放行）
private fun isTimerScreen(activity: Any?): Boolean =
    (getField(activity, "mTimerViewRoot") as? View)?.visibility == View.VISIBLE
```

### 文案替换

| 位置 | 字段 | 处理 |
|---|---|---|
| 中央按钮 | `mSnoozeHint` | 换成应用自带 `string/close_alarm_new`（「关闭闹钟」，多语言自动适配） |
| 按钮无障碍描述 | `mSnooze.contentDescription` | 同上 |
| 底部提示 | `mAlertSliderHide` | 「滑动关闭闹钟」→「滑动延迟提醒」（字符串替换，非中文语种匹配不到时保持原文案） |

资源名已用 `aapt2 dump resources` 复核：`string/slider_text_new` = 「滑动关闭闹钟」，
`string/close_alarm_new` = 「关闭闹钟」。

### 真机验证记录（2026-10-17 21:19~21:28）

| 时间 | 操作 | 结果 |
|---|---|---|
| 21:22:00 | 手动点中央按钮 | 日志「点击提醒按钮 → 改为关闭闹钟」，闹钟消失 ✅ |
| 21:26:00 | 上滑 350px（约 10%） | 日志「上滑 10% 未达到 60%，强制回弹」，界面保留 ✅ |
| 21:26:28 | 上滑 1700px（约 64%） | 日志「上滑 → 改为延迟提醒」，锁屏提示「1 分钟后再响」，闹钟排到 21:27:28 ✅ |
| 21:28:52 | 手动点中央按钮 | 日志「点击提醒按钮 → 改为关闭闹钟」，闹钟消失 ✅ |

### 版本风险

`onSnooze` / `onDismiss` 是公开方法、`mSnoozeHint` 等字段名未混淆，随版本变化概率低；
字段名若变化，`getField` 返回 null 会静默跳过文案替换（行为交换仍然生效）。

---

## 11. alarm_swipe_dismiss_distance —— 加长上滑距离 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/clock/AlarmSwipeDismissDistanceHook.kt` |
| 目标 APK | `D:/Code/Android/APK/Hook/com.android.deskclock_18.28.0.apk`（18.28.0） |
| 目标进程 | `com.android.deskclock` |
| 实测结论 | ✅ 真机验证：阈值 60% 时 10% 滑动回弹、64% 滑动放行 |
| 参数 | `threshold`：关闭所需滑动比例（30~90%，默认 60%，步进 5；拖动/松手时实时读取） |

### 原生判定（jadx 18.28.0，`DefaultAlarmAlertScreenController`）

```java
private static final float SCREEN_SLIDE_THRESHOLD = 0.15f;   // 快速甩动的最小距离
// DragCallback#onViewReleased：
if ((yvel >= -mFlingVelocity || mScrollPercent <= 0.15f) && mScrollPercent <= 0.5f) {
    startBounceAnimation(...);                    // 回弹
} else {
    settleCapturedViewAt(0, -view.getHeight());   // 关闭
}
```

两条关闭通道：

1. 滑过屏幕高度 **50%**（慢速）；
2. 只滑 **15%** 以上 + 向上快速一甩（`mFlingVelocity`）—— 这才是误触根源。

### 策略

| Hook 点 | 处理 |
|---|---|
| `DragCallback#onViewReleased` | 读 `mScrollPercent`；未达阈值 → 强制回弹（`startBounceAnimation` + `startAlphaRestore`），不走原生逻辑；达到 → 交回原生（此时原生必然关闭） |
| `DragCallback#onViewPositionChanged` | 原生 `alpha = 1 - pct` 在 50% 就淡完，改为 `alpha = 1 - pct/阈值`，让淡出进度与所需比例一致 |

强制回弹前显式 `setField(callback, "mDetermineDismiss", false)`，避免
`onViewDragStateChanged` 误触发 `dismiss()`。

---

## 12. amap_default_route —— 高德默认出行方式 ✅

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/amap/AmapDefaultRouteHook.kt` + `AmapRouteAdapter.kt` |
| 目标 APK | 真机提取 `高德地图_17.01.0.2012.apk`（`versionCode=170100`，8 个 dex） |
| 目标进程 | `com.autonavi.minimap`（仅主进程） |
| 参考项目 | `D:/Code/Android/Projects/Referenzprojekt/AmapRouteDefault`（15.10.1.2063） |

### 功能

从首页「路线」或普通搜索的「路线」进入时，默认落在指定的出行方式
（公共交通 / 步行 / 骑行 / 驾车）；选「跟随高德」则不干预。页内仍可手动切换。

### 调用链（17.01 反编译 `classes4.dex`）

```
PlanHomePresenter#onPageCreated / #onNewIntent
  → h15.a(g15 request, IPredictResultCallback cb)        ← 本 Hook 挂这里
      ├─ request.a != null → SELECT    ：调用方已明确指定，直接用它
      ├─ 有起终点          → REASONABLE：走推荐策略
      └─ 都没有            → DEFAULT   ：回落到「上次使用的方式」ij5.b()
  → cb.onPredictResult(s55) → lu#onPredictResult → NewPlanPageDataBuilder.c(...)
```

替换的正是 `h15.a` 的**第 1 个参数**：请求未指定方式时，塞一份
「方式 = 用户选择」的副本，后续仍走高德自己的显式分支，所以页面 / 方案查询 / 切换照常。

### 为什么按结构定位而不是硬编码名字

`h15` / `g15` / 字段名全是 R8 混淆名，15.10 是 `p91#a(s91, cb)`、17.01 变成 `h15#a(g15, cb)`。
`AmapRouteAdapter` 按结构逐项校验（详见类注释）：

| # | 校验项 |
|---|---|
| 1 | 静态、返回 `void`、正好 2 个参数 |
| 2 | 第 2 个参数是**单抽象方法**的回调接口，方法 `(1 参) -> void` |
| 3 | 第 1 个参数是具体类、无父类、有无参构造、字段非 final |
| 4 | 请求类里**恰好一个枚举字段**，含 DEFAULT/CAR/BUS/ONFOOT/RIDE，且数值为 -1/0/1/2/3 |
| 5 | 请求类里至少 2 个 POI 形态字段（`getName():String` + `getPoint():非基本`） |
| 6 | **未混淆锚点**：`com.amap.bundle.planhome.PlanHomeService#getInitRouteType` 的第 1 个参数类型必须与候选请求类一致 |

匹配不唯一 / 校验不过 → 安静不挂载，保持高德原样。

### 边界（刻意保留）

- 请求已有明确方式（专门驾车入口、带方式的第三方 scheme）→ 不覆盖
- 请求为 `null` → 不覆盖（硬造空请求会挤掉高德的推荐兜底）
- 页内手动切换 → 不拦；退出重进回到默认方式
- 改设置无需重启高德，下次进入普通路线页生效

### 冗余入口

除 `h15#a` 外，同时挂 `PlanHomeService#getInitRouteType`（它只是转发给 `h15#a`）。
重复拦截安全：副本已带明确方式，第二层走「已指定」分支原样放行。

### 生效范围（`scope`）

高德的 JS 动作 `routePlan`（`hj5`）里是 `jSONObject.optInt("routeType", -1)`，
但首页推荐卡片的导航按钮走的是 `optInt("routeType")` 形态 —— **字段缺失时兜底返回 0**，
而 `RouteType.getType(0)` 正是 `CAR`。于是卡片把「没指定」表达成了「驾车」，
被「保留明确指定」的规则放行。

因此增加 `scope` 选项：

| 值 | 含义 | 适用 |
|---|---|---|
| 0（默认） | 仅未指定时覆盖 | 保留专门驾车入口、带方式的第三方链接 |
| 1 | 全部入口都覆盖 | 卡片导航按钮也跟随默认方式；代价是专门入口也会被改 |

### 真机验证记录（2026-10-20）

| 场景 | 结果 |
|---|---|
| 高德 17.01.0.2012 冷启动 | ✅ 日志：「服务锚点：PlanHomeService#getInitRouteType」→「结构校验通过：h15#a」→「已挂载路线初始化」→「已挂载冗余入口」 |
| 输入目的地后点导航 | ✅ 日志「已应用默认出行方式：BUS」，结果随设置变化 |
| 首页推荐卡片导航按钮 | ⚠️ 修复前恒为驾车（日志「不覆盖：请求方式=CAR」）；新增 `scope` 后可覆盖 |
| 非主进程（locationservice / widgetProvider） | ✅ 日志「非主进程，跳过」 |

已知遗留：`markActive` 在目标进程写 RemotePreferences 报异常（与 systemui 等既有路径一致，不影响 Hook 生效）。

---

## 13. boss_map_direct_picker —— 地图卡片直接选导航 App ✅（待真机验证）

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/bosszhipin/BossMapDirectPickerHook.kt` |
| 目标 APK | `D:/Code/Android/APK/Hook/BOSS直聘_14.210.apk`（`versionCode=1421010`） |
| 反编译产物 | `D:/Code/Android/APK/out/bosszhipin/sources`（28,406 类） |

### 功能

点职位详情里的地图卡片，不再进 BOSS 自带内置地图页，直接弹「用哪个地图导航」的选择框。
已设置住址时带上「住址 → 公司」的完整路线，与内置页「导航」按钮效果一致。

### 原生流程

```
点地图卡片 → JobLocationWithMapCtBViewHolder2$b#onClick
           → 构造 GeekRouteParam（终点坐标 / 地址 / geoId / 住址）
           → uy.a.a(context, param)
           → GeekRouteMapActivity.Df(context, param)   ← 打开内置地图页
           → 用户点「导航」→ GeekRouteMapActivity#Nf()
           → AMapUtil.e(context, 起点, 终点, "0")      ← 构造地图列表
           → new ty.a(activity, list, address).e()     ← 弹选择框
```

改造后在第 4 步拦下，直接走到第 6、7 步。

### hook 点（14.210 反编译核实）

| 位置 | 说明 |
|---|---|
| `com.hpbr.bosszhipin.module.mapcompat.act.GeekRouteMapActivity#Df(Context, GeekRouteParam)` | **主 hook 点**。manifest 注册类，Df 是该类唯一的 public static 普通方法（另有一个 synthetic `Tf`） |
| `AMapUtil#e(Context, 起点, 终点, String)` | 地图列表构造器，返回 `List<AppInfoUtils.AppInfoEntity>` |
| `ty.a(Activity, List, String)#e()` | 选择弹窗：构造器建 ListView + 「复制地址」footer，「e()」显示 |
| `mh.f0#a(Activity, double, double, String)` | 兜底直弹入口（不带起点），签名全库唯一 |

### 为什么挂在 `Df` 上

- `GeekRouteMapActivity` 在 AndroidManifest 注册，类名与方法名不会被 R8 改名，是跨版本最稳的锚点；
- 全库 `GeekRouteMapActivity.Df` 只有 `uy/a.java:17` 一个调用点，而 `uy.a.a(...)` 汇聚 19 个业务入口
  （职位详情、公司页、聊天、面试、直播、多地址…），挂这一处全覆盖；
- `GeekRouteParam` 字段全 public，直接读坐标和地址，不用反射猜字段名。

### 两条弹出路径

| 路径 | 效果 | 何时用 |
|---|---|---|
| 主路径：自建起点终点 → `AMapUtil.e` → `ty.a` | 高德里有「住址 → 公司」完整路线 | 弹窗类与 `AMapUtil.e` 都定位成功时 |
| 兜底：`mh.f0#a(activity, lat, lon, name)` | 高德只显示目的地（不算路线） | 主路径任一环节定位失败时 |

两条都失败就 `chain.proceed()` 回退原生跳转 —— 保证不会「点了没反应」。

### 出行方式（`t=` 参数）

BOSS 拼高德链接时把出行方式填在 `amapuri://route/plan/?…&t=` 上，而 BOSS 自己传的是 `"0"`。
高德里 `t=0` 就是**驾车** —— 最初版本沿用了这个值，结果是每次跳过去都直接出开车方案。

内置页 `GeekRouteMapActivity#Nf()` 的映射（`selectType` → `t`）：`1 → "1"` 公交、`2 → "3"` 骑行、
`4 → "2"` 步行，其余都落到 `"0"` 驾车。

本 Hook 改成参数 `mode` 控制，只给步行 / 公共交通 / 骑行三项，**不提供驾车**：

| 配置值 | 标签 | 传给高德的 `t` |
|---|---|---|
| 1 | 步行 | `"2"` |
| 2 | 公共交通（默认） | `"1"` |
| 3 | 骑行 | `"3"` |

兜底路径 `mh.f0#a(...)` 内部硬编码 `"0"`，改不了；只在主路径失效时才会走到。

### 起点（住址）取法

`GeekRouteParam.homeAddress`（`ServerGeekHomeAddressInfoBean`）：
`status == 1` 且 `latitude/longitude` 非 0 才算有住址；标题用 `poiTitle`，空则「我的地址」。
无住址时起点传 null，高德退化为只看终点 —— 与内置页分支一致。

### 边界（刻意保留）

- **不覆盖** `WorkLocationReviewActivity`（工作地点复核页）：它自己用 `PackageManager` 查地图 App
  造列表（`ResolveInfoBean` + `df(list)`），不走 `ty.a`；场景是复核地址，与原需求无关。
- 内置地图页仍可从其它路径正常进入（如用户主动点进去后返回再操作），只是地图卡片不再跳它。

---

## 14. amap_hide_car_tab —— 高德隐藏「驾车」出行方式 ✅（待真机验证）

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/amap/AmapHideCarTabHook.kt` |
| 目标 APK | `D:/Code/Android/APK/Hook/高德地图_17.05.0.2005.apk`（versionCode 170500） |
| 反编译产物 | `D:/Code/Android/APK/out/amap1705/sources`（46,162 类） |
| 默认状态 | 关闭（`defaultEnabled = false`），用户手动打开 |

### 功能

把「驾车」从路线页顶部的出行方式标签栏里去掉，只留公交 / 步行 / 骑行等。
只改 UI 列表，不动路线算法，也不改云端推荐。

### hook 点（17.05.0.2005 反编译核实）

| # | 目标 | 实测位置 | 结论 |
|---|---|---|---|
| 1 | `RouteInputViewContainer#setRouteTypes(List<RouteType>, int)` | `com/amap/bundle/planhome/view/RouteInputViewContainer.java:1219` | ✅ 三个调用点全部汇聚于此 |
| 2 | `RouteInputViewContainer#getCurrentType()` | `:914` | 判断当前是否停在驾车 |
| 3 | `RouteInputViewContainer#selectTab(RouteType)` | `:1077` | 当前是驾车时切走 |

`setRouteTypes` 的三个调用点：`RouteInputViewContainer.java:238`（工具栏 DIY 改 tab）、
`PlanHomePresenter.java:736`（`A(int, List)`）、`PlanHomePresenter.java:1378`。
`PlanHomePresenter#A` 又由 `:1265`（`initView`）与 `:1860`（`r(2)`）驱动 —— 也就是说
「进入路线页」「切换起终点」「工具栏改顺序」都走这一个方法。

### 为什么挂 `setRouteTypes` 而不是 `tabVisible()`

`PlanHomeModeFactory` 里每个出行方式有一个 `IPlanHomeUIService` 实现，
`CarPlanHomeUIServiceImpl#tabVisible()` 看着像「是否显示」的开关，但：

- `TabSequenceAdapter#d(TabSequenceParam)`（`com/amap/bundle/planhome/common/TabSequenceAdapter.java:206`）
  用它只是决定**候选白名单**；
- 而 `TabSequenceAdapter.a(RouteType)`（`:74-84`）在 `tabVisible() == false` 时**返回 `RouteType.CAR`**
  —— 让驾车不可见，反而会让别的 tab 被顶成「驾车」。

所以只能在下游、UI 真正拿到列表的那一步做过滤。

### 实现要点

```kotlin
val original = chain.getArg(0) as? List<*> ?: return chain.proceed()
val filtered = original.filterNot { it === car }     // car = RouteType.CAR 枚举常量
chain.proceed(arrayOf(filtered, chain.getArg(1)))    // args 只读，必须换整个数组
```

- `RouteType` 是 `@HostKeep` 非混淆枚举（`com.autonavi.bundle.routecommon.model.RouteType`），
  `CAR` 常量名可以直接用，不需要结构推断。
- 过滤后列表为空时**放弃过滤**并打 warn —— 高德会 `if (list.size() == 0) return`，把标签栏清空只会更糟。
- 过滤后如果当前 tab 正好是驾车（`getCurrentType() === CAR`），`post {}` 里调一次
  `selectTab(第一个可用方式)` 切走，避免「没有选中项」；`RouteZoomTabView#getTabIndex` 对找不到的
  类型返回 `-1`，而 `setSelectTab(-1)` 是直接 return，不会自动兜底，所以这步必须自己做。

### 边界（刻意保留）

- **只影响标签栏显示**：右上角工具栏的出行方式列表读的是同一份 `getCurrentTypes()`，
  所以会同步消失；但已保存的「上次用的出行方式」偏好仍在，从其它入口（如外部 deeplink 直接带 `t=0`）
  进来仍可能落在驾车方案上 —— 本 Hook 会在列表渲染后切走，但首帧可能闪一下。
- 不改 `RouteType` 枚举本身，其它功能（货车、新能源、打车等）不受影响。

---

## 15. joyose_fps_lock —— 锁定游戏帧率（无视温控 / 云控降帧）

| 项 | 值 |
|---|---|
| 实现类 | `libhook/.../rules/joyose/JoyoseFpsLockHook.kt` |
| 目标 APK | `D:/Code/Android/APK/Hook/Joyose_2.5.38.apk`（2.5.38 / versionCode 538，真机 `/system/app/Joyose/Joyose.apk` 提取） |
| 目标进程 | `com.xiaomi.joyose`（主进程） |
| 反编译产物 | `D:/Code/Android/APK/out/joyose`（jadx 1.5.6 CLI，1,060 个类） |
| 复核结论 | 5 个 hook 点签名全部核实；构建通过、已装机，**待真机验证** |

### 为什么锁 Joyose 就能无视温控降帧

HyperOS 的降帧有两条完全独立的链路：

1. **内核侧**（mi_thermald + `xo-therm` 冷却设备 `display-fps`）—— 直接写
   `/sys/class/thermal/cooling_device31/cur_state` 压刷新率上限；
2. **软件侧**（Joyose）—— 看云控参数、电量、温度、游戏负载，算出目标帧率后
   通过广播 + `/data/system/mcd/df` 通知 PowerKeeper 改 `DisplayModeSpecs`。

**Joyose 是「往上抬」的那一方**，内核是「往下压」的那一方。PowerKeeper 收到 Joyose
的覆盖请求时会以 Joyose 的下发值为准重新设置 DisplayModeSpecs，所以把 Joyose 的下发值
钉死，内核那边压下来的刷新率会被重新抬回去 —— 这正是「不动内核、不改温控」也能锁帧的原因。

代价是温度真的高到内核保护阈值（`xo-therm` trip4 = 90℃）时，内核仍会强制降频/限流，
只是屏幕不再跟着掉帧。功能说明里写清了这一点。

### 帧率链路（反编译核实）

```
游戏前台 → control.j#b0 / JoyoseManagerNative#regulateGameFpsByMiFT
  → k.s / k.q / k.r   写静态 map（targetFps / limitFps / sceneId）
    → k.n(Context, pkg, enforce)   总算入口
        · g0.G2(ctx).b4() / a4() / I2() / H2()  ← 云控允许档位
        · Math.min(targetFps, limitFps, 上限)
      → k.m(Context, pkg, fps)    主线程 postDelayed(10ms)
        → k.a(pkg, fps, ctx)   ★ 唯一出口
            Intent("com.xiaomi.joyose.OVERRIDE_GAME_FRESHRATE")
              putExtra("override_pkg_name", pkg)
              putExtra("override_freshrate", fps)
            → j0.b → PowerKeeper → DisplayModeSpecs

旁路：w.h / w.i → 写 /data/system/mcd/df（"pkg fps"），PowerKeeper 也读这个文件兜底
```

### hook 点

| # | 目标 | 位置 | 作用 |
|---|---|---|---|
| A1 | `k#a(String, int, Context)` | `utils/k.java:43` | 唯一广播出口，直接改 `override_freshrate` |
| A2 | `k#m(Context, String, int)` | `utils/k.java:123` | 出口上游，`k.a` 是 synthetic（lambda 载体），挂普通方法做冗余 |
| A3 | `w#h(Context, String, float, int)` | `utils/w.java:165` | 写 `df` 的 float 通道 |
| A4 | `w#i(Context, String, int, int)` | `utils/w.java:205` | 写 `df` 的 int 通道 |
| A5 | `JoyoseManagerNative#regulateGameFpsByMiFT(String, int)` | `JoyoseManagerNative.java:285` | 外部 Binder 入口（游戏助手 / 游戏空间） |

### 实现要点

```kotlin
private fun overrideInt(chain: Chain, index: Int, fps: Int, point: String): Any? {
    val original = chain.getArg(index) as? Int ?: return chain.proceed()
    if (original <= 0) return chain.proceed()      // 0 = 系统自行决定，不干预
    if (original == fps) return chain.proceed()
    val args = chain.args.toTypedArray()           // args 只读，必须换整个数组
    args[index] = fps
    return chain.proceed(args)
}
```

- `original <= 0` 时放行：Joyose 用 0 表示「不干预、交回系统」，把它改成固定值会让
  非游戏场景也被锁帧。
- `w.h` 的参数是 `float`，单独处理（`args[2] = fps.toFloat()`），不走 `overrideInt`。
- 目标帧率为 0（开关关掉）时 `onHook()` 直接 return，一个点都不挂 —— 避免无谓的注入开销。

### 边界

- 只改帧率这一个值，**不动 CPU / GPU 频率与功耗策略**；温控该降频仍降频。
- 不改云控数据源，Joyose 内部仍按原逻辑算，只是最终落地值被替换。
- 帧率档位由 Joyose 用 `k.c(fps, 允许列表)` 取「最近的允许档」，若机型允许列表里没有
  144/165，实际落地会退到最近的可用档 —— 这不是 hook 失效。
- 静态 map 与 Handler 都在进程内，**改参数后需重启 Joyose 进程**（或重启手机）才重算。

---

## 16. powerkeeper_fps_lock —— 全局锁定刷新率 ✅（待真机验证）

| 项 | 值 |
|---|---|
| Hook id | `powerkeeper_fps_lock` |
| 目标 | `com.miui.powerkeeper`（单进程），APK 4.2.00 / 40200，`/system_ext/app/PowerKeeper` |
| 反编译产物 | `D:/Code/Android/APK/out/powerkeeper`（2,627 个类） |
| 实现 | `libhook/.../rules/powerkeeper/PowerKeeperFpsLockHook.kt` |
| 参数 | `fps` = 0（关闭）/ 60 / 90 / 120 / 144 |

### 与 joyose_fps_lock 的区别

Joyose 只决定「某个游戏该跑多少帧」，发完广播就撒手；PowerKeeper 才是真正改显示器刷新率的一方，
游戏、桌面、微信、视频全都要过它。想要「全局」（不止游戏）只能挂 PowerKeeper。

### 帧率收口

`com.miui.powerkeeper.statemachine.DisplayFrameSetting`（7,104 行，`extends Handler`，单例 `sInstance`）
把 Joyose 广播、前台切换、温控、省电、场景识别全部汇到 `setScreenEffect` 这一层：

```
Joyose 广播 override_freshrate / 前台切换 / 温控 cookie=253 / 省电
  → setScreenEffect(String pkg, int fps, int cookie)        :5443  ★ 主收口
      → setScreenEffectInternal(int fps, int cookie, String) :5544
          → applyFpsViaPowerkeeper(int fps)                  :1115  走场景引擎 method(1806L, 5, ...)
          → DisplayFeatureManager.setScreenEffect(24, fps, cookie)  落显示驱动
  → setScreenEffect(int fps, int cookie)                     :7098  温控专用，顺带写 thermal_limit_refresh_rate
  → setFpsAync(String pkg, int fps[, int delay])             :5383 / :7094  异步下发
```

### 挂载的 7 个点

| 方法 | 位置 | 改哪个参数 |
|---|---|---|
| `setScreenEffect(String, int, int)` | :5443 | 第 2 个（fps） |
| `setScreenEffectInternal(int, int, String)` | :5544 | 第 1 个（fps） |
| `applyFpsViaPowerkeeper(int)` | :1115 | 唯一参数 |
| `setScreenEffect(int, int)` | :7098 | 第 1 个（fps） |
| `setFpsAync(String, int, int)` | :5383 | 第 2 个（fps） |
| `setFpsAync(String, int)` | :7094 | 第 2 个（fps） |
| `getUserFps()` | :5863 | 直接改返回值（让 `mUserFps` 等于目标值） |

`getUserFps()` 必须一起改：`setScreenEffect` 里有一处 `if (mUserFps <= 60) { setScreenEffectInternal(mUserFps, 247, pkg); return; }`
（:5462-5469），如果用户把系统刷新率设成 60，不改 `mUserFps` 的话任何高于 60 的锁帧都会被这行短路掉。

### 参数改写方式

统一用 `chain.args.toTypedArray()` 换值（`Chain.args` 是 `Collections$UnmodifiableList`，不能下标赋值）。
原值 `<= 0` 视为「无效调用」（熄屏、关闭态），原样放行，避免把屏幕锁死在异常状态。

### 边界

- 只改刷新率，不动 CPU / GPU 频率与功耗策略；内核温控 `display-fps` 冷却设备仍会被拉到高 state，
  只是 PowerKeeper 不再听它的降帧指令 —— 温度高了照样降频。
- 与 `joyose_fps_lock` 同时开启会互相覆盖，**只开一个**。
- `mCurrentFps` / `mUserFps` 缓存在进程内，**改参数后需重启「电量和性能」进程**（`killall com.miui.powerkeeper`）才重算。

---

## 17. 新增 Hook 的模板

```kotlin
package top.spacejoy.spacehook.libhook.rules.xxx

import top.spacejoy.spacehook.libhook.base.BaseHook

class XxxHook : BaseHook("xxx_hook_id") {
    override fun onHook() {
        val clazz = requireClass("com.target.Class") ?: return

        // 改参数后执行原方法
        before(clazz, "method", arrayOf(String::class.java)) { chain ->
            chain.args[0] = "new value"
        }

        // 替换返回值
        replace(clazz, "another", arrayOf(Int::class.javaPrimitiveType!!)) { chain ->
            val origin = chain.proceed() as? Int ?: return@replace null
            origin * 2
        }

        // 同名方法的所有重载
        hookAllMethods(clazz, "overloaded") { chain -> chain.proceed() }
    }
}
```

### 复核新 Hook 的标准动作

1. **拿包名**（秒出，无需反编译）：
   `aapt2 dump badging target.apk | grep "^package:"`
2. **搜字符串常量定位**（比按类名猜更可靠，混淆名也能找到）：
   用 MCP 的 `search_string_constants`，或在 CLI 反编译产物里 `grep -rn "你的字符串"`
3. **验证类与方法真实存在**：注意**内联嵌套类型**（`$Companion` / `$Mode` 可能没有独立文件）
4. **确认参数个数与位置**：`changeMode` 实际有 4 个参数这类情况很常见
5. **留意 `final` 字段**：Android 10+ 对 final 字段的反射改写可能失效，优先改非 final 字段或换 hook 点

别忘了同步四处：`HookCatalog`、`HookRegistry`、`scope.list`、本文件。
