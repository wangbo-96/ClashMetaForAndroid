# Clash Meta Liquid

基于 [MetaCubeX/ClashMetaForAndroid](https://github.com/MetaCubeX/ClashMetaForAndroid) 与 [mihomo (Clash.Meta)](https://github.com/MetaCubeX/mihomo) 内核定制维护的 Android 客户端。

在完整保留上游 Clash.Meta 内核能力的基础上，全面重构为 **Jetpack Compose + iOS 26 Liquid Glass（液态玻璃）** 视觉与**单 Activity Navigation Compose** 四页签交互，并新增**未启动服务时的离线节点浏览 / 预选 / 测速**、**基于 GitHub Releases 的应用内自更新**，以及**单架构（`arm64-v8a`）编译与一键发版脚本**。

---

## 核心特性

### 1. Liquid Glass 液态玻璃界面与单 Activity Compose 架构

- **Jetpack Compose + Liquid Glass 视觉体系**：全面移除传统 XML 布局、DataBinding 与 `kapt`，采用纯 Compose 构建界面；引入实时背景壁纸层（支持自定义壁纸裁剪与视觉调节）、分级液态玻璃（Liquid Glass）模糊与高光质感，以及连续圆角卡片设计，适配浅色与深色主题。
- **单 Activity 四页签主壳**：基于 Navigation Compose 与 ViewModel 状态管理，在主界面常驻 **首页 / 代理 / 配置 / 设置** 四个页签，底部悬浮液态玻璃胶囊导航栏配合液滴指示器顺滑切换；重复点击当前页签平滑滚回顶部，非首页按系统返回键自动切回首页。
- **首页信息总览**：
  - **核心状态卡片**：实时展示运行状态、累计转发流量与当前代理模式，点击一键启停服务。
  - **模式快捷切换条**：三段式胶囊一键切换「规则分流 / 全局代理 / 全部直连」。
  - **当前节点卡片**：自动沿主力策略组向下追踪嵌套子组至最终真实落地节点，展示节点名、协议类型与延迟徽章（1-100 ms 绿色、101-300 ms 琥珀色、高于 300 ms 珊瑚红），点击直达代理页。
  - **配置订阅卡片**：支持自动解析订阅名称、已用 / 总流量进度条与到期日期；若配置不含订阅流量信息，平滑回退为配置类型与上次更新时间。
  - **外部资源与日志卡片**：运行中且存在外部资源（Providers）时显示资源数量入口；日志卡片实时展示录制中状态或本地已保存日志份数。
- **全屏安全区适配**：统一处理系统状态栏、系统导航条、横屏安全区与底部悬浮导航栏的窗口 Insets 避让。

### 2. 离线节点浏览、预选与直连测速

- **无需启动服务即可查看节点**：未开启 VPN / 代理服务时，代理页会直接离线解析当前激活配置（支持 `proxies`、本地已缓存或内联 `proxy-providers`、过滤与覆写规则以及 Age 解密），并在顶部显示「离线」轻提示徽章。
- **离线预选持久化**：离线状态下可直接切换 `Selector` 分组节点，选择结果立即写入本地数据库，下次启动服务时自动生效。
- **离线直连延迟测试**：离线状态下可对当前策略组发起临时直连 `URLTest` 测速（单节点超时 5 秒、最大并发 8，自动同步系统 DNS，测完立即释放临时代理实例，不改动运行中的内核全局状态），并汇总子分组的最小有效延迟。
- **原地无闪烁刷新**：启停服务、切换配置或更改筛选条件时原地重建代理分组视图，不重启主界面，保留良好的操作连贯性。

### 3. 应用内检查更新（GitHub Releases + SHA-256）

- **手动与静默双模式**：支持在「设置 -> 检查更新」手动检查，也支持在「设置 -> 应用 -> 自动检查更新」开启每日一次静默检查（默认开启；若冷启动时因未开代理检查失败，将在本次启动服务后自动补查一次）。
- **透明更新提示**：发现新版本后弹窗展示版本号、安装包体积与更新日志，支持「立即更新 / 稍后再说 / 忽略此版本」。
- **安全下载与校验**：
  - 清单拉取与 APK 下载均强制使用 HTTPS（并阻止重定向降级为 HTTP）。
  - 下载界面展示实时进度条与取消按钮，完成后强制校验 64 位 SHA-256 指纹。
  - 自动复用本地缓存中已校验通过的同名 APK，避免前往系统设置开启安装权限返回后重复消耗流量。
  - 校验通过后通过 `FileProvider` 安全拉起系统安装器（Android 8.0+ 自动引导开启「允许安装未知应用」权限）。
- **默认更新清单地址**：`https://github.com/wangbo-96/ClashMetaForAndroid/releases/latest/download/update.json`

### 4. 完整继承上游能力

完整保留上游 ClashMetaForAndroid 的内核与功能，包括 mihomo 多协议支持、TUN 模式、规则与配置覆写（Override）、Meta 特性、外部资源（Providers）、URL 配置二维码分享、系统快捷方式与外部 Intent 自动化控制等。

---

## 安装与运行要求

- **系统要求**：Android 7.0+（API 24，最低要求）
- **应用包名**：
  - `meta` 渠道包：`com.github.wangbo96.clash.meta`
  - `alpha` 渠道包：`com.github.wangbo96.clash.alpha`
  - 与上游官方包名（`com.github.metacubex.clash.meta`）独立隔离，可并存安装、互不覆盖。
- **架构支持**：本仓库正式 Release 默认发布 `arm64-v8a` 单架构 APK；源码同时支持编译 `armeabi-v7a`、`x86`、`x86_64`。
- **下载地址**：前往 [GitHub Releases](https://github.com/wangbo-96/ClashMetaForAndroid/releases) 下载最新 `cmfa-*-arm64-v8a-release.apk`。

---

## 本地编译

### 环境准备

- **JDK 21**（项目 `compileOptions` 要求 Java 21）
- **Android SDK**（`compileSdk` / `targetSdk = 35`）、**Android NDK**（`29.0.14206865`）与 **CMake**
- **Golang**（推荐 Go 1.26，与工作流及内核编译要求保持一致）

### 编译步骤

1. 初始化子模块：

   ```bash
   git submodule update --init --recursive
   ```

2. 在项目根目录创建 `local.properties` 并配置 Android SDK 路径：

   ```properties
   sdk.dir=/path/to/android-sdk
   ```

   （可选）如需自定义应用包名或移除渠道后缀，可在 `local.properties` 中追加：

   ```properties
   # 自定义基础包名，未设置时默认为 com.github.wangbo96.clash
   custom.application.id=com.example.clash
   # 移除 .meta / .alpha 包名与版本后缀
   remove.suffix=true
   ```

3. 在项目根目录创建 `signing.properties` 配置发布签名：

   ```properties
   # 签名文件名（相对项目根目录，可选；未填时默认读取 release.keystore）
   keystore.file=my-release.jks
   keystore.password=<keystore password>
   key.alias=<key alias>
   key.password=<key password>
   ```

4. 执行编译：

   推荐仅编译 `arm64-v8a` 单架构 Release 包（通过 `-PtargetAbi` 跳过多余 ABI 与 universal 包，大幅缩短 Go 内核与 CMake 编译时间）：

   ```bash
   # Linux / macOS
   ./gradlew app:assembleMetaRelease -PtargetAbi=arm64-v8a
   ```

   ```powershell
   # Windows PowerShell
   .\gradlew.bat app:assembleMetaRelease -PtargetAbi=arm64-v8a
   ```

   - 若本地 `app/src/main/assets/` 已具备 Geo 数据文件，可追加 `-x downloadGeoFiles` 跳过重新下载。
   - 如需编译多个架构，可用逗号分隔传入（例如 `-PtargetAbi=arm64-v8a,armeabi-v7a`）；省略 `-PtargetAbi` 则按默认配置编译全部 4 种架构及 universal 包。

---

## 本地一键发版（Windows PowerShell）

项目内置 [`scripts/publish-release.ps1`](scripts/publish-release.ps1)，用于完成 `arm64-v8a` 单架构打包、生成应用内自更新清单 `update.json`，并自动发布到 GitHub Releases：

```powershell
# 编译 arm64-v8a Release APK、生成 update.json 并发布到 GitHub Releases
.\scripts\publish-release.ps1 -ReleaseNotes "- 优化首页展示与离线测速"

# 从文件读取更新说明
.\scripts\publish-release.ps1 -NotesFile .\changelog.txt
```

主要能力与常用参数：

- **自动校验签名**：发版前检查 `signing.properties` 与签名文件，防止误发 debug 签名包导致无法覆盖升级。
- **自动适配环境**：自动查找本地 JDK 21 与 Go，并读取环境变量或 Windows 系统代理传递给 Gradle。
- **产物与清单输出**：将 APK 与无 BOM 的 `update.json` 整理到 `release-dist/v<版本号>/`（该目录已在 `.gitignore` 中忽略）。
- **自动上传 Release**：按 `-Token` 参数 -> 环境变量 `GITHUB_TOKEN` -> 项目根目录 `github-token.txt`（已加入 `.gitignore`）顺序读取 Token（需具备仓库 `Contents: Read and write` 权限）。若未提供 Token，则保留本地产物供手动拖入 GitHub Releases 页面上传。
- **可选开关**：
  - `-SkipBuild`：跳过编译，复用已生成的 `arm64-v8a` Release APK。
  - `-SkipGeoDownload`：编译时跳过 `downloadGeoFiles` 任务。
  - `-Draft`：将 GitHub Release 发布为草稿。
  - `-Repo <owner/repo>`：覆盖目标发布仓库（默认 `wangbo-96/ClashMetaForAndroid`）。

生成的 `update.json` 结构示例：

```json
{
  "versionCode": 211038,
  "versionName": "2.11.38",
  "releaseNotes": "- 更新说明",
  "apkName": "cmfa-2.11.38-meta-arm64-v8a-release.apk",
  "apkUrl": "https://github.com/wangbo-96/ClashMetaForAndroid/releases/download/v2.11.38/cmfa-2.11.38-meta-arm64-v8a-release.apk",
  "apkSize": 25165824,
  "sha256": "<64-char lowercase sha256 hex>"
}
```

---

## 自动化控制（Intent 与 URL Scheme）

以下示例中默认 `meta` 渠道包名为 `com.github.wangbo96.clash.meta`；若使用 `alpha` 渠道或自定义了 `custom.application.id`，请将 Action 前缀替换为实际 `${applicationId}`。

- **切换 Clash 服务状态**
  - 目标 Activity：`com.github.kr328.clash.ExternalControlActivity`
  - Action：`com.github.wangbo96.clash.meta.action.TOGGLE_CLASH`
- **启动 Clash 服务**
  - 目标 Activity：`com.github.kr328.clash.ExternalControlActivity`
  - Action：`com.github.wangbo96.clash.meta.action.START_CLASH`
- **停止 Clash 服务**
  - 目标 Activity：`com.github.kr328.clash.ExternalControlActivity`
  - Action：`com.github.wangbo96.clash.meta.action.STOP_CLASH`
- **通过 URL Scheme 导入配置**
  - `clash://install-config?url=<encoded URI>` 或 `clashmeta://install-config?url=<encoded URI>`
  - 支持可选查询参数：`name`（配置名称）、`type`（`url` 或 `file`，默认 `url`）、`update-interval`（自动更新间隔，单位分钟，大于 0 时最小为 15）。

---

## 上游与许可证

- 内核基于 [MetaCubeX/mihomo](https://github.com/MetaCubeX/mihomo)（`android-real` 分支，整合主干与 Android 补丁）。
- Android 客户端基于 [MetaCubeX/ClashMetaForAndroid](https://github.com/MetaCubeX/ClashMetaForAndroid) 与 [Kr328/ClashForAndroid](https://github.com/Kr328/ClashForAndroid) 二次开发。
- 本项目遵循 **GNU General Public License v3.0 (GPL-3.0)** 开源协议，详见 [LICENSE](LICENSE)、[NOTICE](NOTICE) 与 [PRIVACY_POLICY.md](PRIVACY_POLICY.md)。
