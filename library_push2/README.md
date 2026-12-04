# library_push2 使用说明

`library_push2` now contains the production push runtime migrated from `library_push`, alongside the local notification preview API documented below. `App.onCreate()` initializes production delivery through `BusinessPushManager`; the runtime reads `app/src/main/assets/push_config.json` and retains the existing triggers, FCM handling, quotas, notification layouts, and click routing.

## 在手机上指定通知样式

1. 打开 AceClean 调试版，进入 **设置 → Push notification previews**。
2. 选中要测试的场景。
3. 选择 **Custom card**，即可用自定义卡片发送这条测试通知。
4. 下拉系统通知栏查看折叠效果，点通知右侧的展开按钮查看完整内容。设置页也会显示自定义卡片的折叠和展开预览。

| 设置页选项 | 代码参数 | 显示效果 |
| --- | --- | --- |
| Recommended | `PreviewStyle.RECOMMENDED` | 按场景自动选样式。Wi‑Fi 连接、断开和版本更新用消息样式，常驻快捷卡和拦截摘要用自定义卡片，其余场景用系统样式。 |
| System | `PreviewStyle.SYSTEM` | Android 原生通知，展开可查看更多正文。 |
| Messaging | `PreviewStyle.MESSAGING` | Android 原生消息样式，使用消息头像和正文。 |
| Custom card | `PreviewStyle.CUSTOM` | 用自定义布局呈现折叠、展开和悬浮通知。 |

每次选样式只影响本次发送。同一场景选另一种样式重新发送时，会替换该场景上一条预览。**Clear previews** 清除所有测试预览。

## 在代码里直接使用 Custom card

调用 [PushPreview.post()](src/main/java/com/nice/library_push2/PushPreview.kt) 时，将 `requestedStyle` 设为 `PreviewStyle.CUSTOM`。下面是 AceClean 的 `SettingsActivity` 中发送截图场景的例子：

```kotlin
import com.nice.library_push2.PreviewStyle
import com.nice.library_push2.PushPreview
import com.nice.library_push2.PushPreviewScene

// 在 SettingsActivity 的方法内调用。
val result = PushPreview.post(
    context = this,
    scene = PushPreviewScene.SCREENSHOT,
    requestedStyle = PreviewStyle.CUSTOM,
    artwork = R.drawable.push_preview_screenshot,
    intentFor = ::pushPreviewIntent,
)
```

`artwork` 是场景图标的 drawable 资源 ID。AceClean 的图标映射在 [push_preview_drawables.xml](../app/src/main/res/values/push_preview_drawables.xml)。`intentFor` 返回用户点击通知正文或操作按钮时要打开的页面。

如果要让测试入口选完场景就直接发自定义卡片，可以在 [SettingsActivity](../app/src/main/java/com/nice/aceclean/ui/main/SettingsActivity.kt) 的场景选择回调里，改为调用 `postAndShowPushPreview(scenes[index], PreviewStyle.CUSTOM)`。如果只想把 **Recommended** 的默认表现改为自定义卡片，同时保留其他选项，则把该页面对 `PreviewStyle.RECOMMENDED` 的解析结果改为 `PreviewStyle.CUSTOM`。

## 参考项目的常驻通知数字

参考包的折叠卡片有四个快捷入口。展开卡片复用同一排入口，并在下方增加 **Clean** 按钮。折叠和展开共用同一份 `PushSnapshot`。

| 入口 | 显示内容 | 数据来源与显示条件 |
| --- | --- | --- |
| Junk Clean | 红色感叹号 | 待清理垃圾至少 500 MiB，且没有清理记录或距上次清理已满 30 分钟时显示。 |
| Apps | 图标右上角的红底白字 | `max(0, 当前第三方应用数量 - 上次查看应用列表时的数量)`。大于 0 时显示。 |
| Photos | 图标右上角的红底白字 | `max(0, 当前截图数量 - 上次查看截图列表时的数量)`。大于 0 时显示。 |
| Manage | 圆环中央的 RAM 使用率，例如 `62%` | 读取设备 RAM 使用率，绘制时限制在 0～100。圆环从顶部开始绘制，扫过角度为 `360 × 百分比 / 100`，圆环和数字在 50% 和 80% 分档变色。 |

应用和截图的角标记录的是数量净增量。相应页面拿到列表后，会保存当前数量并请求刷新常驻通知。应用和截图角标通过 `RemoteViews.setTextViewText()` 写入，通过 `setViewVisibility()` 控制显隐。RAM 底环、进度弧和中间的百分比由 `PersistentRamRingBitmap` 一次画到位图上，再通过 `setImageViewBitmap()` 更新。前台服务用固定通知 ID 提交新的卡片。应用和截图列表的刷新、内存页面等入口会请求重新采样和渲染。

在设置页选 **Persistent shortcuts → Custom card**，即可在预览和系统通知栏查看折叠、展开效果。测试卡片固定展示 Apps `3`、Photos `7`、Manage `62%` 和 Junk Clean 红色感叹号。可在 [预览渲染代码](src/main/java/com/nice/library_push2/PushPreview.kt) 查看绑定和示例数据。

参考包取证位置为 `res/layout/notification_persistent.xml`、`res/layout/notification_persistent_expanded.xml`、`smali_classes7/i4.1/n.smali` 的 `bindPersistentGrid` 和 `buildPersistentCustom`、`smali_classes5/f1.1/h.smali` 的快照计算，以及 `PersistentRamRingBitmap$Companion.smali` 和 `PersistentPushService.smali`。

## 通知栏看不到时

- `POSTED` 表示通知已提交给 Android。如果预览随即从通知栏消失，查看设置页上的发送结果，并检查其他通知拦截应用是否屏蔽了 AceClean。
- `BLOCKED` 表示通知权限或对应的预览通道不可用，检查系统的 AceClean 通知设置。
- `FAILED` 表示通知构建或提交失败。

该入口仅在调试版显示。预览使用独立通知通道和测试数据。正式推送若也要使用 Custom card，需要在正式发送入口单独配置样式。
