# iOS 伴侣工程（轻点助手 / LightClickerCompanion）

## 为什么 iOS 不直接提供跨 App 悬浮连点？

苹果 iOS 沙盒机制**禁止**任何第三方 App：
- 在其他 App 上方绘制系统级悬浮窗（无 `SYSTEM_ALERT_WINDOW`）；
- 向其他 App 注入全局点击事件（无 `AccessibilityService` / `dispatchGesture`）。

因此，本项目 iOS 端定位为**纯离线、零广告、零敏感权限的「切换控制伴侣应用」**，帮助 iPhone 用户通过苹果官方内置的 **切换控制（Switch Control）** 实现安全免费的跨 App 自动连点，并提供：
1. 分步可勾选的「切换控制」配置清单（带一键跳转系统设置）；
2. 本地参数预设与 **Switch Control 配方换算器**（计算每秒点击数、总时长、建议单次录制点击次数）；
3. 内置 **点击测速器与视觉节拍器**，便于校准录制节奏；
4. 零网络、零广告、零系统敏感权限声明。

## 在 macOS 上编译与安装

1. 安装 [Xcode](https://developer.apple.com/xcode/)（15+）和 [XcodeGen](https://github.com/yonaskolb/XcodeGen)（`brew install xcodegen`）。
2. 在当前目录运行：
   ```bash
   cd ios
   xcodegen generate
   open LightClickerCompanion.xcodeproj
   ```
3. 选择你的 Apple ID 作为 Signing Team，连接 iPhone 即可真机运行（无需付费开发者账号，免费个人签名每 7 天续签一次）。
4. 若想直接通过微信分享给朋友使用 iOS 端，**无需安装 IPA**——直接分享本仓库发布的静态下载页（`web/`），朋友在微信内即可直接使用内置的「iOS 切换控制交互指南 + 配方换算器 + 网页节拍测速器」！
