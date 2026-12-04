# Phone Clean Fix 推送需求与参考实现分析

参考包 `com.luvasadistro.phoneclean.storage`，Phone Clean Fix 1.0.0（versionCode 119010000，minSdk 24，targetSdk 36）。依据用户提供的 `D:/apk/clean/com.luvasadistro.phoneclean.storage/base-decoded`、同目录 APK、资源 XML、Smali 及局部反编译 Java。

## 1. 范围与产品目标

- 系统通知栏面向三类任务：告知刚发生的设备事件、提醒用户检查设备状态、提供持续可见的快捷入口。版本更新另用独立通知通道。
- 基础类型共 **19 个**，包括 9 个事件、8 个轮询、1 个常驻、1 个更新。首次退后台的 8 种文案分支复用上述通知类型。通知拦截摘要是另一项独立能力，由专用前台服务管理。
- FCM 是触发本地评估的入口之一。业务通知由设备状态、配置、频控结果和本地资源决定。
- 下文保留原包英文和资源 ID。静态代码给出的内置回退值可用于构造测试。线上远程配置、生效地区、投放人群和厂商实机样式需要独立验证。

## 2. 入口、权限与调度

| 入口 | 触发与职责 | 验收要点 |
| --- | --- | --- |
| 系统电源广播 | `ACTION_POWER_CONNECTED`、`ACTION_POWER_DISCONNECTED`。结合充电会话和电量快照，区分插电、充满、拔电和低电。 | 连续收到同一状态只产生一次对应候选。充满和低电还应覆盖没有独立 Manifest 广播时的评估分支。 |
| 应用包广播 | `PACKAGE_ADDED`、`PACKAGE_REMOVED`、`PACKAGE_FULLY_REMOVED`。保存第三方应用信息，用于卸载后的名称解析和漏报补偿。 | 测试新装、更新替换、完整卸载、重复广播、应用名缺失、自身包及系统包。 |
| 网络广播与网络快照 | `CONNECTIVITY_CHANGE`，检测 Wi-Fi 连接、断开。 | 持续连接的重复广播不重复发。断开通知发布时清理相反状态的旧通知，反向亦然。 |
| 截图观察 | 本地媒体变更观察及轮询补偿。沿用截图媒体 ID、大小、缩略图和时间信息。 | 验证真正的截图、普通照片、权限缺失、文件消失、同一媒体多次变更。 |
| WorkManager、进程创建、轻量定时器 | `PollWorker`、`AppCreate`、`TimerLight`。轻量入口供快照检查和补偿使用。 | Worker 评估时重新读取权限和开关，失败或不满足条件时不得形成重复任务。 |
| 首次退后台 | `TOBackground`。按首次提示状态和功能数据选择一条候选。 | 未满足条件时保留待评估语义，成功后写入首后台状态。 |
| 解锁或亮屏 | `USER_PRESENT`、`SCREEN_ON`。已登记的补发、换样或恢复任务按当前状态处理。另有 `push_unlock_success_enabled` 控制的评估入口。 | 有锁和无锁设备分别覆盖。已经点击、清除的通知不可按旧任务重现。 |
| 设备启动或本包替换 | `BOOT_COMPLETED`、`MY_PACKAGE_REPLACED`。恢复调度及服务所需的状态。 | 重启后按持久化状态、当前权限和用户操作重新判断。 |
| FCM | `CleanerFirebaseMessagingService` 接收消息后读取来源和发送时间，刷新配置后以 `FcmWake` 触发本地评估。 | 收到消息不等于产生通知。无权限、无有效候选、受控时段时均需覆盖。 |
| 延迟任务 | `DeferredWorker`、跨间隔重试、解锁补发、样式转换、常驻恢复各有工作入口。 | 任务重复入队或重启后重新验证，使用原业务事件去重信息。 |

### 权限与前后台

1. 通用门禁要求系统允许该应用发送通知，渲染阶段还检查对应通道是否被用户关闭。普通评估在应用前台且设备未锁定时受阻。包事件有单独的通知权限门禁，后续还要经过事件频控。
2. `POST_NOTIFICATIONS` 管理本应用显示系统通知。`BIND_NOTIFICATION_LISTENER_SERVICE` 对应用户授予的通知访问能力，供拦截摘要使用。权限入口文案中有 `Never Miss a Key Tip`（`pcf_398`）和 `Turn on Notifications`（`pcf_402`）。
3. 文件、图片、截图、应用使用和恢复候选根据各自权限与数据可用性评估。权限拒绝或扫描失败时应保留可合法得出的数据。没有扫描结果时不得生成虚构的文件量和数量。
4. 原代码将插电、充满、拔电和两个 Wi-Fi 事件限制到判断函数返回 `buyUser=true` 的用户。具体归因判定由参考包自己的业务模块提供。需求实现应显式定义适用人群，并为测试提供可控判定。

## 3. 设备事件通知

以下为 `contentForType` 实际引用的英文文案。通知栏折叠、展开和不同系统样式对按钮的展示可以不同。

| 场景与 ID | 触发、载荷和去重 | 英文标题 | 英文正文 | 按钮与落点 |
| --- | --- | --- | --- | --- |
| 安装应用 `AppInstalled / 1101` | 新安装第三方应用，记录包名和可读应用名，过滤应用更新替换。 | 🧹 Wipe useless APKs（`pcf_365`） | `%1$s installed. Wipe useless packages now.`（`pcf_366`） | `Delete`（`pcf_60`）。该内容同时带垃圾清理入口和 APK 清理相关动作，应区分正文点击与动作按钮。 |
| 卸载应用 `AppUninstalled / 1102` | 第三方包移除。以已保存的包标签生成应用名，避免卸载后标签消失。 | 📢 Leftovers Alert!（`pcf_367`） | `%1$s uninstalled but left trash. Clean now.`（`pcf_368`） | 垃圾清理。参考表述包含“留下垃圾”，需求验收应核对有残留数据时才做这种声明。 |
| 开始充电 `ChargeStart / 1103` | 进入充电会话，携带可用的充满预计时长。 | `⚡ %1$s until full.`（`pcf_369`） | `Tap to view battery details.`（`pcf_370`） | `View`（`pcf_397`），电池信息。参考格式化函数会把缺失或小于 1 分钟的数值按 1 分钟处理。 |
| 充满 `ChargeFull / 1104` | 会话内检测到充满并去重。时长取本次充电耗时。 | 🔋 Battery Status（`pcf_374`） | `Charged in %1$s. Tap to check your battery health.`（`pcf_375`） | `View`，电池信息。 |
| 停止充电 `ChargeDisconnected / 1105` | 会话结束，记录当前百分比。 | ❌ Charging Stopped（`pcf_395`） | `%1$d%% battery left. Close draining apps to extend phone usage!`（`pcf_396`） | `View`，电池信息。 |
| 低电 `BatteryLow / 1106` | 补偿评估在未充电且电量 ≤20% 时检查 `battery_low_pushed`。需覆盖跨阈值、恢复和重复采样。 | 📢 Power Alert（`pcf_376`） | `%1$d%% battery left. Check which app drains most.`（`pcf_377`） | `View`，电池信息。 |
| 新截图 `Screenshot / 1107` | 识别新截图，媒体 ID 去重。数据足够时带真实体积和缩略图。 | Screenshot Saved（`pcf_378`） | 有体积时 `📢 Clear %1$s of screenshot junk now!`（`pcf_379`）。通用提示 `New screenshots detected. Review your gallery to free up space`（`pcf_290`）。 | `Delete`，进入截图清理流程。进入页面后应保留用户对文件的确认。 |
| 连上 Wi-Fi `WifiConnected / 1108` | 确认 Wi-Fi 状态从未连接变为已连接。 | Wi-Fi Connected（`pcf_291`） | `📶 Wi-Fi Connected.Check your mobile Network Traffic today.`（`pcf_380`） | `View`，网络流量。参考强制消息样式。 |
| 断开 Wi-Fi `WifiDisconnected / 1109` | 确认 Wi-Fi 状态从已连接变为未连接。 | Wi-Fi Disconnected（`pcf_293`） | `📡 Wi-Fi Off!.Track your data consumption breakdown.`（`pcf_381`） | `View`，网络流量。参考强制消息样式。 |

充电时长资源为 `%1$d min`（`pcf_371`）、`%1$d hr`（`pcf_372`）、`%1$d hr %2$d min`（`pcf_373`）。预估有无、实际充电分钟数和百分比均应覆盖边界。参考 Wi-Fi 英文原样保留，正式采用时可统一修订句间空格和标点。

## 4. 周期提醒

轮询用快照计算以往基线和当前值，同时记录上次用户使用功能或完成清理的时间。只有满足筛选条件的候选才参与调用渲染器。完整判定见第 6 节。

| 场景与 ID | 数据与目的 | 英文标题及正文 | 落点 |
| --- | --- | --- | --- |
| 垃圾及存储 `PollTrash / 1201` | 垃圾字节数、是否清理过、距上次清理或评估的时间、存储使用百分比。有效垃圾量、日常检查与存储兜底走不同文案。 | `🧹 Junk Notice!`（`pcf_382`）+ `%1$s trash is clogging your phone!`（`pcf_383`）或 `%1$s junk piled up. Uncleaned for %2$s. Sweep it!`（`pcf_384`）。存储占用分支 `🚀 Phone Clean`（`pcf_385`）+ `%1$d%% storage used! Clean now`（`pcf_386`）或 `%1$d%% storage used! Tap to Clean`（`pcf_387`）。 | 垃圾清理。 |
| RAM `PollRam / 1202` | 当前 RAM 百分比与距上次 RAM 检查的时间。阈值和常规检查各自取文案。 | `📢 Lag Notice!`（`pcf_388`）+ `%1$d%% RAM overloaded. Check now`（`pcf_389`）或 `No checkup for %1$s. Tap to check your RAM status now.`（`pcf_390`）。 | RAM 状态。 |
| 耗电 `PollBatteryDrain / 1203` | 参考以耗电评估载荷中的应用名生成文案，可包含多应用。只有能从真实数据得到名称时才满足业务文案条件。 | `⚡ Battery Killer!`（`pcf_391`）+ `%1$s is draining your battery! Stop it.`（`pcf_392`），按钮 `View`。 | 参考与 RAM 提醒共用导航目标。AceClean 需评审使用 RAM 状态页还是有耗电数据的电池页。 |
| 图片清理 `PollImageClean / 1204` | 结合截图和图片扫描相关基线，维护截图计数、重复图片数量、分组及可释放体积。 | `Gallery Full?`（`pcf_393`）+ `🧹 Clean %1$s of junk photos to free up storage on your phone`（`pcf_394`）。 | 参考与截图清理共用导航目标。 |
| 照片恢复 `PollPhotoRecovery / 1205` | 照片恢复扫描发现新增候选，计数为实际候选数。 | `Bring Back Photos`（`pcf_608`）+ `Recover %1$d photos in one tap.`（`pcf_609`）。 | 照片恢复，按钮 `Recover`（`pcf_524`）。 |
| 视频恢复 `PollVideoRecovery / 1206` | 视频恢复扫描发现新增候选。 | `Save Your Videos`（`pcf_610`）+ `Bring back %1$d videos anytime.`（`pcf_611`）。 | 视频恢复，按钮 `Recover`。 |
| 音频恢复 `PollAudioRecovery / 1207` | 音频恢复扫描发现新增候选。 | `Restore Audio Files`（`pcf_612`）+ `Restore %1$d audio files now.`（`pcf_613`）。 | 音频恢复，按钮 `Recover`。 |
| 文档恢复 `PollDocumentRecovery / 1208` | 文档恢复扫描发现新增候选。 | `Ready to Recover`（`pcf_614`）+ `Recover %1$d documents and keep them organized.`（`pcf_615`）。 | 文档恢复，按钮 `Recover`。 |

## 5. 首次退后台候选

首次退后台会读功能使用记录、文件权限、存储与 RAM 状态、各清理功能的扫描摘要，以及已发的首后台文案。参考定义八种变体，依据可用数据取一条。首次标记、候选变体和通知类型分别保存。相同候选还受场景开关、事件与轮询交叉间隔、事件同型限额和锁屏限制影响。

| 变体 | 候选数据 | 英文标题 | 英文正文 | 落点 |
| --- | --- | --- | --- | --- |
| `TrashJunkAlert` | 可用的垃圾体积 | 🧹 Junk Notice!（`pcf_382`） | `%1$s trash is clogging your phone!`（`pcf_383`） | 垃圾清理 |
| `TrashNoJunkWithPermission` | 有相关存储权限，且垃圾体积为零或无正数结果 | Clean Reminder（`pcf_269`） | `🧹Clean hidden junk!`（`pcf_405`） | 垃圾清理 |
| `TrashRoutineCheck` | 存储使用百分比、常规清理候选 | 🚀 Phone Clean（`pcf_385`） | `%1$d%% storage used! Clean now`（`pcf_386`） | 垃圾清理 |
| `RamAlert` | RAM 使用百分比 | 📢 Lag Notice!（`pcf_388`） | `%1$d%% RAM overloaded. Check now`（`pcf_389`） | RAM 状态 |
| `ScreenshotCleaner` | 截图数量和体积 | Screenshot Cleaner（`pcf_289`） | `📢 Clear %1$s of screenshot junk now!`（`pcf_379`） | 截图清理，`Delete` |
| `PhotoCleaner` | 重复图片分组、数量和可释放体积 | Clean Now!（`pcf_407`） | `🚀 %1$s duplicate photos found! Clear Now`（`pcf_408`） | 重复照片清理 |
| `LargeFileAlert` | 有可展示的大文件体积 | Quick Clean（`pcf_295`） | `🧹 %1$s of large junk detected! Clean now!`（`pcf_296`） | 大文件清理 |
| `VideoCleaner` | 有视频访问能力，存在可提示的视频体积 | Video Clean（`pcf_409`） | `⚡ %1$s video space to free up! Tap to clear`（`pcf_406`） | 视频清理 |

参考选择顺序（`W0/e.smali`）：

1. 用户还没使用过垃圾清理时，先走垃圾分支。有存储权限且垃圾体积大于 0 选 `TrashJunkAlert`。有权限但无正数体积选 `TrashNoJunkWithPermission`。没有该权限则用设备存储占用走 `TrashRoutineCheck`。
2. 用过垃圾清理、还没用过 RAM 功能时选 `RamAlert`。这个步骤根据功能使用记录分支。常规轮询 RAM 阈值在另一条链路处理。
3. 两项都用过时，按截图、重复照片、大文件、视频顺序形成数据可用的候选。优先选未推过且关联功能未用过的第一项。无此项时，从尚未推过的候选里按同样顺序取第一项。
4. 该分支完全没有数据候选时返回空。存在候选且每个候选都推过时，选择器返回一个垃圾变体和重置标记。落地应保留这个状态与正常首次提醒状态的区别。
5. 截图使用 1107。重复照片、视频使用 1204。大文件以及三个垃圾分支使用 1201。RAM 使用 1202。跳转根据变体设置，不能只通过基础通知 ID 推断。

## 6. 频控、去重与数值条件

| 规则 | 参考 APK 内置行为 | 实现与验收 |
| --- | --- | --- |
| 全局开关 | `push_master_disenabled` 非零关闭普通推送。类型枚举有独立配置，功能隐藏也会拦截相应推送。 | 在采集、候选准备和准备投递时按能力取消无用工作。版本更新按照独立开关逻辑验证。 |
| 事件同型限频 | 默认最短 **30 分钟**。默认每天每个事件类型最多 **5 条**，分别可由 `push_event_same_type_interval_minutes` 和 `push_event_same_type_daily_limit` 配置。 | 刚发过同类、当日第 5/6 条和本地日期翻转分别验证。不同事件的计数独立。 |
| 跨类别间隔 | 事件和轮询互相留 **20 秒**。被该间隔挡住的有资格事件可登记重试，部分路径在剩余时间上加 **500 毫秒**。 | 重试前再核对数据、权限、时间窗、当前状态和一次性事件 ID。 |
| 普通轮询时间窗 | 判定实际为本地小时 **≥7 且 <24**，即 07:00 至 23:59。常规全局轮询间隔 **1 小时**。 | 回归 06:59、07:00、23:59、00:00，以及切换时区后当天计数。 |
| 轮询间隔例外 | 没有合格的事件候选时，`evaluatePolling` 可绕过全局 1 小时间隔，仍检查时段、20 秒交叉间隔和类型条件。参考日志写作 `poll fcm`，方法中的豁免计算取决于事件候选判定。 | 分别测试 FCM 和其他可到达该评估的入口，再交叉覆盖有/无事件和有/无数据变化。 |
| 轮询任务节拍 | `CleanerPushPoll` 的周期配置是 **15 分钟**。通用延迟兜底常量 **30 秒**。 | 任务唤醒时刻和最终发出时刻分别记录。15 分钟用作评估配置。 |
| Wi-Fi 防抖 | 回调状态沉淀 **1.5 秒**，全局防抖 **5 秒**。 | 快速切网、同网络多次回调与多个网络对象共存时，只展示确认后的链路状态。 |
| 截图防抖 | 等待合并 **1.5 秒**，全局防抖 **3 秒**，近期截图窗口 **30 秒**，验证最多 **8 次**，缩略图常量 **512px**。 | 缩略图失败时保持通用提示分支。相同媒体 ID 不重复发。 |
| 常驻刷新与清除 | 常驻门禁中有 **1 小时**的上次展示检查，另有缺失恢复或刷新分支。用户划除后，按 `buyUser` 分别抑制 **30 分钟**或 **3 小时**。 | 普通刷新、系统移除、用户主动划除和临时隐藏要分别持久化，普通恢复尊重用户的划除状态。 |
| 垃圾轮询基础量 | `push_poll_trash_threshold_mb` 缺省为 **10 MiB**（代码按 1024² 算），并比较垃圾基线。日常路径另受上次清理、提醒及设备状态影响。 | 使用相同快照连续评估，覆盖清理后归零、重新增长、阈值边界和无法读取文件。 |
| RAM 轮询基础量 | `push_poll_ram_threshold_percent` 合法范围 1–100，回退 **30%**，还检查 RAM 基线、是否继续增长和常规提示间隔。 | 单凭当前占用达到 30% 无法判定一定发布。分别覆盖刚跨阈值、维持原值、增长和下降。 |
| 日常检查间隔 | `push_poll_trash_routine_idle_hours`、`push_poll_ram_routine_idle_hours` 的内置回退都为 **3 小时**。 | 和轮询全局间隔同时生效。用户执行清理或 RAM 检查后刷新相关使用时间。 |
| 耗电轮询 | 当前电量须低于 **50%**。当上一基线已低于 50% 时，再下降至少 **5 个百分点**才符合该增量门禁。 | 验证 50%→49%、45%→41%、45%→40%，实际文案还要检查应用名是否可用。 |
| 媒体图片轮询 | 截图计数增长，或新重复图数据满足条件。参考保存截图数、重复图片分组、照片总数和可恢复字节。 | 重复扫描相同媒体不重复报，同文件计数和体积以同一次快照为准。 |
| 文件恢复轮询 | 以照片、视频、音频、文档四类独立记录上次检测时间和候选键。每类内置 **2 小时**，有效配置低于 2 小时也按下限 2 小时运行。入口限于 `PollWorker`、`FcmWake`、`TimerLight`、`DeferredWorker`。 | 依次验证首扫、无新增、新增一条、清理后消失、无权限、扫描失败。每种文件独立调配 `push_poll_<类别>_recovery_interval_hours`。 |

应分别保存设备事件状态、评估状态、实际发布状态和用户操作状态。参考键包括充电会话 ID、每种充电通知已发标记、已发截图 ID、上次事件和轮询发布时间、每日计数、垃圾/RAM/耗电基线、恢复候选键、首后台标记、当前自定义通知的点击标记。需求验收以最终成功提交给系统的通知计数为准，避免失败发送占用业务配额。

### 同轮候选的处理

- 普通轮询按垃圾 → RAM → 耗电 → 图片清理评估。首个满足资格的类型进入派发，随即结束普通轮询候选遍历。
- 普通轮询未匹配时，参考检查首后台是否仍为待处理。成功发布普通轮询的路径也可完成待处理状态。首后台仍无法派发时，这条评估链路会尝试版本更新兜底。
- 恢复轮询每轮最多挑一类执行扫描，优先最长时间未检测的类型，从未检测的类型优先。若本轮已有普通轮询提示或有自定义通知悬挂，恢复候选可延后展示。参考用“候选集合出现新键”决定是否提示，正文中的数量取本轮候选集合总数。

## 7. 常驻快捷入口和通知拦截摘要

### 7.1 常驻快捷入口

- 类型 `Persistent / 1000`，通道 `cleaner_push_persistent`，通道名 **Notification Widget**（`pcf_270`）。由 `PersistentPushService` 负责启动、更新和停止。Manifest 使用 `specialUse` 前台服务类型，子类型是 `persistent_clean_notification`。
- 折叠布局 `notification_persistent.xml` 有四个可点击区。**Junk Clean**（`pcf_273`）进入垃圾清理，**Apps**（`pcf_274`）进入应用管理，**Photos**（`pcf_275`）进入图片/截图整理，**Manage**（`pcf_276`）绑定 RAM 状态入口。应用和截图区域有根据数据展示的角标。展开布局有主要操作 **Clean**（`pcf_272`）。
- 更新应覆盖垃圾量、应用数、截图数量及体积、RAM 状态变化。同一条通知按固定 ID 更新，避免通知栏累积常驻卡片。
- 自定义业务提醒可能临时占用主要展示位置并压制常驻。参考保存挂起通知的类型、展示时间和点击状态，并存在 **1 小时**超时恢复路径。用户主动清除常驻按第 6 节抑制，之后还需重新检查权限和通道。

### 7.2 通知拦截摘要

- `NotificationMonitorService` 在用户授权通知访问后接收系统通知。观察到的代码会跳过系统通知、不可清除通知并按选中的拦截规则处理。产品页文案有 **Notification Blocker**（`pcf_259`）、**Blocked Apps**（`pcf_260`）、**Disable Blocking**（`pcf_261`）。
- 摘要使用独立通道 `notification_intercept_summary`，标题 **Spam Notification**（`pcf_266`）。通知 ID 为 `0x13526a7`。模板显示拦截数量、相关应用图标，提供紧凑和展开样式，另有 API 31 样式资源。
- `SummaryPushService` 单独管理摘要，Manifest 子类型为 `notification_intercept_summary`。参考有启动服务失败后的普通通知提交分支。摘要点击进入通知清理相关入口。
- 验收覆盖无访问权限、权限撤销、添加/移除屏蔽应用、应用图标缺失、计数更新与清空、摘要服务启动失败、关闭摘要通知通道。只使用摘要需要的统计与应用图标。

## 8. 版本更新通知

| 项目 | 参考行为 |
| --- | --- |
| 类型、通道 | `VersionUpdate / 200`，`cleaner_push_version`（通道名 **Version Update**，`pcf_410`）。参考强制消息样式。 |
| 配置及触发 | 枚举声明 `push_version_update_enabled`。当前 APK 的通用类型门禁对 `VersionUpdate` 单独跳过该键的读取，实际还依赖更新流程和查询响应。以本地日期去重，同日已有查询时可复用缓存，同日已展示时跳过。服务端需确认有新版并带版本信息，有已忽略的非强制版本及自定义卡片悬挂的跳过分支。 |
| 标题 | `New version found`（`pcf_411`） |
| 正文 | `New version available, try the new features now~`（`pcf_412`） |
| 按钮 | `Update Now`（`pcf_413`），进入更新入口。AceClean 的具体更新来源和深链需由发布渠道确定。 |
| 验收 | 当前已是最新、更新不可用、服务返回错误、重复查询同版本、有新版本、应用商店入口不可用、通知权限关闭。 |

## 9. 样式、点击和配置

### 样式和渠道

| 通道 ID | 参考名称 | 用于 | 建立时的重要级别 |
| --- | --- | --- | --- |
| `cleaner_push_events` | Clean Reminder（`pcf_269`） | 安装、卸载、充电、低电、截图、Wi-Fi | 5 |
| `cleaner_push_polling` | Cleaning Suggestions（`pcf_271`） | 周期检测和走轮询类型的首次提示 | 4 |
| `cleaner_push_persistent` | Notification Widget（`pcf_270`） | 常驻快捷入口 | 3 |
| `cleaner_push_version` | Version Update（`pcf_410`） | 版本更新 | 4 |
| `notification_intercept_summary` | Spam Notification（`pcf_266`） | 拦截摘要 | 独立构建，需随厂商实际通知行为验证 |

- 样式枚举为 `Custom`、`Messaging`、`System`。参考通过 `push_style_event`、`push_style_polling`、`push_style_persistent` 读取类别样式。`WifiConnected`、`WifiDisconnected`、`VersionUpdate` 强制消息样式。其他非常驻类型对非 `buyUser` 回落到系统样式。
- 自定义样式有独立折叠、展开和厂商适配布局。消息样式通过消息模板呈现，另有厂商条件和通知快捷方式相关分支。锁屏样式、无声转换、解锁补发由状态和策略控制。`push_lock_screen_enabled` 参与锁屏派发门禁。
- 以通知 ID 与动作、载荷组合保证已显示的通知仍能正确跳转。正文和按钮跳转应分别验收。参考链路使用 Splash/Main 接收来路，展示记录包含场景标识、`ExtraFrom` 和 `ScreenStatus`。AceClean 可用既有埋点记录候选、拦截原因、成功展示、点击、划除、去重、重试，并避免记录媒体 URI 或文件名。

### 远程配置清单

- 总控：`push_master_disenabled`、`push_persistent_disenabled`、`push_lock_screen_enabled`、`push_unlock_success_enabled`。
- 事件关闭键：`push_event_app_install_disenabled`、`push_event_app_uninstall_disenabled`、`push_event_charge_start_disenabled`、`push_event_charge_full_disenabled`、`push_event_charge_disconnected_disenabled`、`push_event_battery_low_disenabled`、`push_event_screenshot_disenabled`、`push_event_wifi_connected_disenabled`、`push_event_wifi_disconnected_disenabled`。
- 轮询关闭键：`push_poll_trash_disenabled`、`push_poll_ram_disenabled`、`push_poll_battery_drain_disenabled`、`push_poll_image_disenabled`、`push_poll_photo_recovery_disenabled`、`push_poll_video_recovery_disenabled`、`push_poll_audio_recovery_disenabled`、`push_poll_document_recovery_disenabled`。
- 参数键：`push_event_same_type_interval_minutes`、`push_event_same_type_daily_limit`、`push_poll_trash_threshold_mb`、`push_poll_ram_threshold_percent`、`push_poll_trash_routine_idle_hours`、`push_poll_ram_routine_idle_hours` 和四个 `push_poll_<类别>_recovery_interval_hours`。
- `push_version_update_enabled` 的名称采用正向语义，是否纳入 AceClean 远程开关由更新需求决定。其余带 `disenabled` 的参考关闭键保留原拼写以便比对。

## 10. AceClean 接入与验收

| 内容 | 需求 |
| --- | --- |
| 现有入口 | 垃圾、截图、重复照片、大文件、视频、RAM、电池、应用管理、网络流量和通知清理可对接现有 `ScanFeature` 路由。直接点击通知的首次启动需要把目标和来源交给现有启动链路。 |
| 待评审入口 | 四类文件恢复、耗电应用的结果页、版本更新渠道，以及 APK 文件的清理按钮要单独确定准确目标。有功能隐藏、权限不足或数据不可用时，应按场景停止候选或进入已有权限说明。 |
| 与现有通知的关系 | 当前已有 `BusinessPushManager`、`library_push` 和常驻快捷通知。接入时应确定每个场景唯一的通知发布者、通道、ID 与计数来源，避免同一设备事件触发两套提醒。 |
| 文案与国际化 | 原文是证据。正式文案应核准“已发现垃圾”“耗电应用”“可恢复文件”的数据依据。变量使用真实数据。时间、数字、单位和百分号使用本地化资源，维护格式参数类型和顺序。 |
| 高价值验收 | 19 个基础类型逐个触发；首次退后台 8 个变体分别触发；验证 20 秒、30 分钟、1 小时、每日上限和本地日期翻转；验证锁屏、解锁、前台、后台、进程重启及设备重启。 |
| Android 兼容验收 | 包括通知权限、通知通道关闭、用户划除、系统阻止前台服务、截图和存储权限拒绝、折叠/展开、深色模式、大字体、RTL、按钮热区、触发后数据消失，以及多条候选竞争展示。 |

### 可直接执行的验收样例

| 用例 | 设置及操作 | 预期 |
| --- | --- | --- |
| P01 重复安装广播 | 安装同一第三方包，模拟包广播重复，再覆盖升级应用。 | 首次安装候选只有一条。同包升级走替换处理。正文使用实际应用名。 |
| P02 充电状态回放 | 一次插电、两次相同充电状态、达到充满、拔电，随后开始新会话。 | 每个场景在同一会话内去重。新会话重建状态。拔电正文使用当时电量。 |
| P03 截图确认 | 先保存普通照片，再连续快速截图，记录媒体 ID 和实际大小。 | 普通照片不触发截图场景。快速截图合并评估。同一截图不会重复显示，缩略图失效时仍可展示通用文案。 |
| P04 轮询时间窗 | 使用固定快照，在 06:59、07:00、23:59、00:00 各评估一次，单独重置各次候选状态。 | 07:00 和 23:59 可进入轮询类型判断。其余时刻在轮询时间门禁结束。 |
| P05 交叉重试 | 令周期垃圾提醒发布后立即产生可用安装事件，等待 20 秒，再重复投递该重试任务。 | 不立即叠发。有效事件按重试重新验证，重复任务最多成功发布一次。 |
| P06 首次提示排序 | 先构造未使用垃圾清理、其次仅用过垃圾清理、最后两项功能都用过且同时有截图与重复图片。 | 分别选择垃圾变体、RAM 变体、数据可用且符合已发/已用规则的首个媒体候选。 |
| P07 恢复轮询 | 让照片和文档同时到期，文档的上次扫描更早。扫描先传回相同集合，再传回含新键的集合。 | 单轮只扫文档。无新增时更新检查记录。新增时标题和实际候选总数正确。 |
| P08 用户划除常驻 | 用户手动划除后重复触发状态刷新，并模拟服务重启。 | 抑制窗口内保持用户的清除选择。到期后在权限与通道均允许时恢复。 |
| P09 双权限矩阵 | 分别关闭系统发送权限、撤销通知访问、关闭单一通道。 | 各权限只影响对应能力。通道关闭后该通道无新展示，通知监听的授权状态独立呈现。 |
| P10 点击去向 | 逐条点击正文和按钮，分别验证后台运行、冷启动、目标功能没权限的情况。 | 达到该场景对应入口或已有授权说明，不自动删除文件。 |
| P11 更新每日去重 | 模拟同一天多次响应同一新版本，次日再查，额外模拟已忽略的非强制版本。 | 当日不重复展示，次日重新按更新条件评估。已忽略的非强制版本按跳过状态处理。 |

## 11. 核对索引与待验证项

| 证据位置（相对解包目录） | 可复核内容 |
| --- | --- |
| `apktool.yml`、`AndroidManifest.xml:167–253` | 版本、SDK、通知权限、业务服务、监听器、广播入口 |
| `smali_classes5/com/cleaner/push/model/PushType.smali`、`PushTrigger.smali`、`FirstBackgroundCopyVariant.smali` | 19 种类型、通知 ID、配置键、触发枚举、首后台变体 |
| `smali_classes5/X0/c.1.smali:700–755`、`X0/D.1.smali:3515,4199,10421,11424,12926` | 周期 Worker、轮询、恢复、入口门禁、事件分发和首次选取 |
| `smali_classes5/W0/e.smali`、`W0/h.smali:202–1587`、`g1.1/b.smali` | 首后台选择器、阈值与频控、持久状态 |
| `smali_classes5/Y0/r.smali`、`Z0/c.smali`、`com/cleaner/push/core/PushOrchestrator$Companion.smali` | 截图、网络防抖和内置频控配置 |
| `smali_classes7/e4.1/g.smali:224,3704,4953`、`e4.1/e.smali`、`res/values/strings.xml` | 实际文案选择、首后台文案、恢复统一渲染、时长格式、原始英文 |
| `smali_classes7/f4.1/v.smali:1330–2360`、`d4.1/a.smali`、`i4.1/n.smali` | 权限、配置样式、通道、常驻和业务通知渲染 |
| `smali_classes7/com/luvasatro/pcf/push/`、`h4.1/a.smali`、`k4.1/c.smali`、`l4.1/b.smali` | FCM、通知删除、前台服务、拦截摘要、版本更新 |
| `res/layout/notification_persistent*.xml`、`notification_push_*.xml`、`push_intercept_summary*.xml` | 通知模板及自定义视图 |

原包还留有 `Charging Started`、`Fully Charged`、`Charger Disconnected`、`Battery Low`、`High RAM Usage` 等旧版或通用资源。第 3、4 节以当前 `contentForType` 的读取结果为依据，避免把只在资源表里出现的文案直接当作当前模板。

待验证项包括线上配置具体取值、FCM 服务端发送计划、买量归因覆盖率、版本查询和展示的实际运营周期、各厂商的最终样式及真实发送时延。参考基础包仅在默认 `values` 下找到独立的 `strings.xml`，本文汇总的是默认英文。语言分包中的翻译和线上投放没有在本次逐地区验证。
