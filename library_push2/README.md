# library_push2 使用说明

`library_push2` 提供 AceClean 的业务推送和本地布局预览。业务推送由 [BusinessPushManager](../app/src/main/java/com/nice/aceclean/notification/BusinessPushManager.kt) 初始化，场景开关、模板和频控来自 [push_config.json](../app/src/main/assets/push_config.json)。

## 普通通知逐场景测试

当前配置启用了 **9 个场景、12 个模板选项**。用户允许 AceClean 显示在其他应用上层时，优先以悬浮窗显示展开卡片。悬浮窗不可用时，使用 Android 通知栏的自定义卡片。两个入口的操作按钮都有扫光动画，关闭系统动画后，新显示的通知使用静态按钮。表中的英文对应应用使用默认英文语言时的文案。

1. 打开 AceClean 调试版，进入 **设置 → Test configured push · library_push2**。测试悬浮窗时开启「显示在其他应用上层」。测试通知栏回退时关闭该权限并允许 AceClean 发送通知。
2. 按下表选择场景，再选对应的 `template` 和 `variant`。当前选项的 `content` 都是 `0`。
3. 检查悬浮窗，或下拉通知栏检查收起和展开时的图标、文案与按钮扫光。分别重发后点按卡片正文和操作按钮，确认都打开表中页面并移除通知。再重发后点 **×**，确认通知移除且没有打开页面。系统顶部横幅是否出现由通知设置决定。

普通卡片移除了卡片内的场景图标。顶部横幅使用标题在上、全宽按钮在下的布局。Android 11 及以下的收起卡片也使用此布局。Android 12 及以上的简单提醒会优先使用紧凑的上下布局，有额外正文或系统字号较大时使用并排布局保留内容。通知栏的实际展开状态和系统标题栏由 Android 管理。

| 设置里的场景 | Template / variant | 真实触发方式 | 测试入口的预期标题 · 按钮 → 页面 |
| --- | --- | --- | --- |
| Unlock (`ul`) | `960 / 0` | 先打开过 AceClean，将其切到后台，再锁屏并解锁。 | Clean Up · Clean Cache Now → 清理流程 |
| Timer (`ta`) | `960 / 0` | 由 WorkManager 调度，当前周期为 6 小时。实际执行时间由系统决定。 | Clean Up · Clean Cache Now → 清理流程 |
| Background (`ab`) | `960 / 0` | 从 AceClean 返回桌面，最后一个页面停止约 1 秒后触发。 | Clean Up · Clean Cache Now → 清理流程 |
| App installed or removed (`pkg`) | `960 / 1` | 先打开 AceClean 并切到后台，让进程保持运行，再安装或更新一个测试应用。 | APP Manager · Uninstall unused apps → 应用管理 |
| App installed or removed (`pkg`) | `960 / 2` | 保持亮屏，从桌面或系统设置完整卸载一个测试应用。AceClean 通过系统的完整卸载广播接收事件。 | APP Manager · Clean Cache Now → 清理流程 |
| Wi-Fi changed (`wifi`) | `960 / 1` | 在 AceClean 后台运行时连接 Wi-Fi。 | Network Traffic · View Network Traffic → 网络流量 |
| Wi-Fi changed (`wifi`) | `960 / 2` | 在 AceClean 后台运行时断开 Wi-Fi。 | Network Traffic · View Network Traffic → 网络流量 |
| Screenshot saved (`rq`) | `907 / 0` | 授予图片读取权限。切到桌面或其他应用后截图，新增文件名需包含 `screenshot` 或 `screen_shot`。 | Document update · Open → 首页。真实事件标题为 Screenshot saved，正文显示文件名。 |
| Battery changed (`dc`) | `908 / 3` | 保持充电状态不变，将电量从 49% 以上降到 49% 或以下。 | Battery Info · Open → 首页。测试正文为 Battery remaining: 49%。 |
| App activity (`app`) | `960 / 0` | 由宿主主动调用 `PushLibrary.triggerAppScene()`。当前 AceClean 没有接入自动触发，直接用设置里的测试入口。 | Clean Up · Clean Cache Now → 应用管理 |
| File changed (`file`) | `907 / 1` | 授予文件访问权限，后台运行时新增一张非截图的 JPG 或 PNG，确认已进入 MediaStore。 | Document update · Open → 首页。真实事件标题为 New document，正文显示文件名。 |
| File changed (`file`) | `907 / 2` | 授权并启动观察后，在 AceClean 后台运行时永久删除一张已在 MediaStore 中的测试图片。 | Document update · Open → 首页。真实事件标题为 Document removed，正文显示文件名。 |

### 单发测试与真实触发

- **Test configured push** 使用配置里的业务模板和点击路由，允许从设置页直接发送，绕过后台、亮屏和频控判断。截图和文件测试没有真实文件名，正文会显示 **A document changed**。
- 真实触发要求屏幕亮起且应用在后台。悬浮窗需要悬浮窗权限且设备已解锁。通知栏回退需要通知权限和 **Updates** 通道可用。当前全局间隔是 60 秒，每天最多 10 条。解锁和定时各间隔 6 小时、每天最多 2 条。切后台、截图和宿主触发各间隔 1 小时、每天最多 2 条。安装或卸载、Wi-Fi、文件各间隔 60 秒、各每天最多 10 条。电量间隔 60 秒、每天最多 1 条。同一场景的不同 variant 共用频控。切后台本身也会触发 `ab`，连测时可能先占用全局间隔。
- 截图在 Android 13 及以上需要图片读取权限，旧版需要存储读取权限。文件场景在 Android 11 及以上需要所有文件访问权限，旧版需要存储读取权限。授权后回到 AceClean 让监听重新建立，再进行新增或删除。截图新增也可能命中文件新增，单独测文件时使用非截图图片。文件原地修改会产生 variant `3`，充电和断电会产生 variant `1`、`2`，当前对应场景没有配置这些模板。
- 真实事件没有出通知时，可以查看 `BusinessPush` 日志中的 `notification_skipped`，常见原因包括 `app_foreground`、`global_interval`、`cooldown` 和 `no_template`。FCM 数据消息目前用于刷新配置，没有直接发送通知的场景。

## 用示例数据预览通知布局

打开调试版的 **设置 → Preview notification layouts · library_push2**，选中场景后会直接发送自定义卡片。设置页会显示收起和展开的预览，也可以下拉通知栏查看实际效果。该入口使用示例数据和独立的预览通道。**Clear previews** 可清除这些预览。

调用 [PushPreview.post()](src/main/java/com/nice/library_push2/PushPreview.kt) 发送截图预览的例子

```kotlin
import com.nice.library_push2.PushPreview
import com.nice.library_push2.PushPreviewScene

// 在 SettingsActivity 的方法内调用。
val result = PushPreview.post(
    context = this,
    scene = PushPreviewScene.SCREENSHOT,
    artwork = R.drawable.push_preview_screenshot,
    intentFor = ::pushPreviewIntent,
)
```

`artwork` 是场景图标的 drawable 资源 ID。AceClean 的图标映射在 [push_preview_drawables.xml](../app/src/main/res/values/push_preview_drawables.xml)。`intentFor` 返回用户点击通知正文或操作按钮时要打开的页面。

## 参考项目的常驻通知数字

参考包的折叠卡片有四个快捷入口。展开卡片复用同一排入口，并在下方增加 **Clean** 按钮。折叠和展开共用同一份 `PushSnapshot`。

| 入口 | 显示内容 | 数据来源与显示条件 |
| --- | --- | --- |
| Junk Clean | 红色感叹号 | 待清理垃圾至少 500 MiB，且没有清理记录或距上次清理已满 30 分钟时显示。 |
| Apps | 图标右上角的红底白字 | `max(0, 当前第三方应用数量 - 上次查看应用列表时的数量)`。大于 0 时显示。 |
| Photos | 图标右上角的红底白字 | `max(0, 当前截图数量 - 上次查看截图列表时的数量)`。大于 0 时显示。 |
| Manage | 圆环中央的 RAM 使用率，例如 `62%` | 读取设备 RAM 使用率，绘制时限制在 0～100。圆环从顶部开始绘制，扫过角度为 `360 × 百分比 / 100`，圆环和数字在 50% 和 80% 分档变色。 |

应用和截图的角标记录的是数量净增量。相应页面拿到列表后，会保存当前数量并请求刷新常驻通知。应用和截图角标通过 `RemoteViews.setTextViewText()` 写入，通过 `setViewVisibility()` 控制显隐。RAM 底环、进度弧和中间的百分比由 `PersistentRamRingBitmap` 一次画到位图上，再通过 `setImageViewBitmap()` 更新。前台服务用固定通知 ID 提交新的卡片。应用和截图列表的刷新、内存页面等入口会请求重新采样和渲染。

在布局预览中选择 **Persistent shortcuts**，即可在设置页和系统通知栏查看收起、展开效果。测试卡片固定展示 Apps `3`、Photos `7`、Manage `62%` 和 Junk Clean 红色感叹号。可在 [预览渲染代码](src/main/java/com/nice/library_push2/PushPreview.kt) 查看绑定和示例数据。

参考包取证位置为 `res/layout/notification_persistent.xml`、`res/layout/notification_persistent_expanded.xml`、`smali_classes7/i4.1/n.smali` 的 `bindPersistentGrid` 和 `buildPersistentCustom`、`smali_classes5/f1.1/h.smali` 的快照计算，以及 `PersistentRamRingBitmap$Companion.smali` 和 `PersistentPushService.smali`。

## 通知栏看不到时

- `POSTED` 表示通知已提交给 Android。如果预览随即从通知栏消失，查看设置页上的发送结果，并检查其他通知拦截应用是否屏蔽了 AceClean。
- `BLOCKED` 表示通知权限或显示条件不满足。检查 AceClean 的通知权限和当前入口使用的通道。
- `FAILED` 表示通知构建或提交失败。
- `NOT_CONFIGURED` 表示场景未启用、模板不可用或缺少渲染所需的数据。
