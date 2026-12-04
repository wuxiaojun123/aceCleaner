# 参考项目的普通通知权限申请时机

分析对象为 `D:/apk/clean/com.luvasadistro.phoneclean.storage/base-decoded`。本文记录普通通知的发送权限 `POST_NOTIFICATIONS`，包括常驻通知显示所需的权限。结论来自参考 APK 的静态代码核对。

## 首次启动

Android 13 及以上，用户首次正常打开 App 时，`SplashActivity.onCreate()` 在进入首页前主动发起系统通知权限申请。启动页同时检查以下条件。

1. 系统当前未允许该 App 发送通知。
2. 这次打开并非从通知点击进入。
3. 本地标记 `cache_key_request_post_notify` 还未置为已处理。

从后台回到 App 的启动分支直接进入加载流程，跳过这次自动申请。

## 首次弹窗后的流程

| 用户操作 | 后续行为 |
| --- | --- |
| 允许 | 继续启动和加载。 |
| 拒绝 | 进入应用自己的全屏通知引导页 `NoticeSetGuideActivity`。 |
| 在全屏引导页点击开启 | 按当前权限状态发起系统申请，或打开系统通知设置。 |
| 在全屏引导页点击跳过 | 记录通知引导已处理，继续后续流程。以后进入启动页时，这个标记会挡住同一路径的自动申请。 |

Android 12 及以下没有 `POST_NOTIFICATIONS` 运行时弹窗。参考包在对应的新用户分支进入应用内通知引导，用户点击开启后前往系统通知设置。

## 到首页后仍未开启

- 首次首页会话中，用户从首页打开一个功能并返回时，如果通知仍未开启，会显示一次应用内的通知开启提示。
- 非首次功能回流的提示按自然日判断。安装当天在第 2 次独立回到首页前台时可提示，后续日期在当日第 1 次可提示。当天已有提示记录时跳过。功能页返回首页的路径另有标记，普通前台计数会跳过该次返回。
- 首页的 **Never Miss a Key Tip** 入口也可手动开启。首页提示和入口均由用户点击后才发起系统申请。如果权限库已记录永久拒绝，点击会打开系统通知设置。

## 反编译代码位置

以下路径相对于参考包的 `base-decoded` 目录。

| 文件 | 位置与作用 |
| --- | --- |
| `smali_classes7/com/luvasatro/pcf/ui/SplashActivity.smali` | 第 3609 行 `onCreate()`，第 4070 行附近检查是否发起申请。第 2227 行 `requestNotificationPermission()` 根据系统版本分流，第 2151 行和第 2167 行是启动后的处理。 |
| `smali_classes7/com/luvasatro/pcf/ui/notify/a.smali` | 第 3997 行附近是全屏引导的开启与跳过回调。 |
| `smali_classes7/com/luvasatro/pcf/ui/MainActivity.smali` | 第 472 行记录首页前台次数，第 623 行判断是否显示首页开启提示。 |
| `smali_classes7/o4.1/y.1.smali` | 第 101 行的首页生命周期回调判断提示，第 405 行和第 867 行分别处理首页提示、首页入口的点击。 |
| `smali_classes7/T4/f.smali` | 第 313 行根据 Android 版本及永久拒绝标记，决定申请权限或打开系统通知设置。 |
