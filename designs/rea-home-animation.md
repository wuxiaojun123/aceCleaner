# REA 与首页动画接入记录

- REA 7.0.0 已全局安装；Node.js 26.14.0。
- Codex MCP 配置由 rea setup 写入，原配置备份为 ~/.codex/config.toml.rea.backup；配套技能安装到 ~/.agents/skills/reverse-engineer-anything。
- 实际运行 REA inspect-artifact 检查 base.apk，证据位于 build/rea-home-evidence。该结果只证明包内资源清单，不证明运行行为。
- Windows 应用控制阻止 REA 原生模块加载，因此其 JADX 分析不可用；未更改系统安全策略。动画调用和尺寸依据此前 Smali 分析。
- 临时素材 app/src/main/assets/home_reference_ball.json 直接来自原包 assets/small_ball_blue.json。SHA256：233A61868D861B63F0754E80D1038BF79221ECEBA5A16D7C93F4734EB3D4845A。后续美工可替换该文件，建议保持 1080×960 画布、60fps、360帧。
- 已替换首页静态圆盘：300dp 容器内居中放置 530dp Lottie，FIT_CENTER，无限循环，233dp 前景点击区；保留当前应用存储数据和背景。未复制原包四状态文案及健康状态逻辑，因此不是整个首页逐像素复刻。
- 离开页面、滚出视口暂停；返回时续播；系统关闭动画时静止；资源失败使用原圆盘 drawable。
- assembleDebug 已通过。MCP 新注册需客户端重新加载后才能在新会话发现，本轮通过 CLI 使用 REA。

## 圆环遗漏修正（2026-12-03）

前文仅分析 Lottie，遗漏了 g0.smali:4519 调用的 d0.d（OcHomeGlobe），因此“顶部动画只用 JSON”的理解不完整。small_ball_blue.json 只负责外围粒子；实际圆环使用两张 WebP，300dp 容器，中心为233dp白色圆底。第一层线性逆时针360度/4000ms，第二层线性顺时针360度/6000ms，无限循环。Normal=pcf_4/7，Warning=pcf_5/8，Critical与First=pcf_6/9。图标为pcf_19，普通态48dp，First态108dp。

本次已在手机观察参考首页 Warning 状态，并核对修复后页面截图：圆环与中心图标完整显示。代码接入双环、RAM数值与Used memory，使用原始WebP；背景与顶部位置按参考调整。截图位于build/ref-home.png和build/ace-fixed.png（后者为最后背景微调前）。原文关于仅Lottie即可复刻圆环的结论应以本节为准。

尚未完整复刻First/Normal专用文案、清理10分钟状态窗口及垃圾容量替代分支；当前根据RAM阈值切换环图。不能称整个首页已逐像素或所有状态一致。
