# 轻点连点器（LightClicker）

纯净、无广告、纯离线、极简权限的移动端连点器项目，包含：

- **`android/`**：原生 Kotlin 安卓连点器（支持 Android 8.0 ~ 15）
- **`ios/`**：原生 SwiftUI iOS 伴侣工程（切换控制指南 + 本地参数换算 + 节拍测速器）
- **`web/`**：微信友好的零依赖静态下载页（安卓 APK 下载 + SHA-256 校验 + iOS 切换控制交互清单与网页测速节拍器）
- **`.github/workflows/build-and-deploy.yml`**：推送到 GitHub 后自动运行单元测试、编译安卓 APK、发布 GitHub Release，并部署微信可分享的 GitHub Pages 下载链接

---

## 核心功能

### 安卓端（`android/`）
- **多点位悬浮触发按钮**：自由添加（最多 20 个）、删除、拖动编号圆点，按顺序循环点击；运行中自动设为 `FLAG_NOT_TOUCHABLE` + `alpha = 0.55f` 穿透点击，兼容 Android 12–15。
- **精细参数自定义**：每个点位独立设置点击间隔（≥30ms）与按压时长（≥10ms），支持一键同步全部点位。
- **停止条件**：支持无限循环、按轮次停止、按倒计时秒数停止（暂停/恢复自动保留已耗时）。
- **随机微小偏移（可选开关）**：支持时间抖动（±ms）和坐标抖动（±px）。
- **纯本地方案预设**：新建、切换、重命名、删除，仅存储在应用私有 `SharedPreferences`，完全离线。

### iOS 端（`ios/` 与 `web/`）
苹果 iOS 沙盒机制**禁止任何第三方 App 在其他应用上方显示悬浮窗或模拟全局点击**。因此 iOS 端不作虚假承诺，而是提供：
1. 官方内置 **「切换控制（Switch Control）」** 5 步可勾选配置清单；
2. 配方参数换算器（计算每秒点击数、总时长、建议单次手势录制次数）；
3. 内置点击测速器与视觉节拍器；
4. 无需安装未签名包——朋友直接打开网页即可完成配置！需要原生 App 也可在 macOS 上用 XcodeGen + Xcode 编译 `ios/`（详见 [ios/README_IOS.md](ios/README_IOS.md)）。

---

## 权限与隐私透明审计（安卓）

| 权限 / 能力 | 申请状态 | 说明 |
|---|---|---|
| `INTERNET` / `ACCESS_NETWORK_STATE` | **未申请** | 系统级物理断网，绝无广告、追踪或数据上传 |
| `SYSTEM_ALERT_WINDOW`（悬浮窗） | **未申请** | 直接使用 `TYPE_ACCESSIBILITY_OVERLAY` 无障碍悬浮层，少一项敏感权限 |
| `canRetrieveWindowContent`（读屏） | **false（已关闭）** | 不读取屏幕文字、密码或任何界面结构，仅调用 `dispatchGesture` |
| 存储 / 定位 / 相机 / 通讯录 / 电话 / 通知 | **全部未申请** | `allowBackup="false"`，数据仅存本机 |

> **安卓 13 / 14 / 15 提示「受限制的设置」解锁步骤**  
> 从浏览器直接安装 APK 后，进入：**系统设置 → 应用 → 轻点连点器 → 右上角 `⋮` → 允许受限制的设置**，再回到无障碍页面即可打开开关（App 内也内置了一键直达「应用信息」的指引弹窗）。

---

## 如何获取可微信分享的公网下载链接（3 步）

1. 在 GitHub 新建一个**公开仓库**，将本项目推送至 `main` 分支：
   ```bash
   git init
   git add .
   git commit -m "init: light clicker"
   git branch -M main
   git remote add origin https://github.com/<你的用户名>/<仓库名>.git
   git push -u origin main
   ```
2. 打开仓库的 **Settings → Pages → Build and deployment → Source**，选择 **`GitHub Actions`**（仅需设置一次）。
3. 等待 Actions 中的 `Build APK & Deploy Download Page` 运行完成（约 2~4 分钟）：
   - 下载页公网链接：`https://<你的用户名>.github.io/<仓库名>/`
   - 安卓 APK 直链：`https://github.com/<你的用户名>/<仓库名>/releases/latest/download/LightClicker-latest.apk`
   - 将下载页链接发到微信给朋友即可！微信内打开会自动弹出顶部提示，引导安卓朋友点右上角 `⋯ → 在默认浏览器打开` 下载 APK；iPhone 朋友直接在微信内就能使用切换控制交互清单和节拍器。

### 可选：配置正式 Release 签名密钥
默认未配置密钥时，工作流会自动构建可正常安装的 Debug 签名 APK。若希望后续覆盖升级不更换签名，可在仓库 **Settings → Secrets and variables → Actions** 中添加：
- `ANDROID_KEYSTORE_BASE64`（`.jks` 文件的 Base64 字符串）
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

### 国内访问速度说明
若部分朋友所在网络访问 `github.com/releases` 较慢，可从 GitHub Releases 下载一次 `.apk`，将 `web/` 与 `.apk` 上传至国内静态托管/对象存储（如腾讯云 COS、阿里云 OSS、Cloudflare Pages、Gitee 等），并修改 `web/config.js` 中的 `apkUrl` 即可。

---

## 本地开发与预览

- **预览下载页**：直接用浏览器打开 `web/index.html` 或运行 `python -m http.server 8080 -d web`。
- **安卓端**：用 Android Studio 打开 `android/` 目录同步 Gradle 即可运行与调试（JDK 17，Android Gradle Plugin 8.7.3，compileSdk 35，minSdk 26）。
- **iOS 端**：详见 [ios/README_IOS.md](ios/README_IOS.md)。
