<p align="center">
  <img src="docs/icon.png" width="112" alt="SDocx Batch Converter 应用图标">
</p>

<h1 align="center">SDocx Batch Converter</h1>

<p align="center">
  <b>将 TXT 文件转换为三星笔记（.sdocx），也可反向转换——批量、离线。</b><br>
  TXT ⇄ SDOCX · 批量转换 · 离线 · 11 种语言
</p>

<p align="center">
  <a href="LICENSE"><img alt="许可证：Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="版本 2.0" src="https://img.shields.io/badge/Version-2.0-success"></a>
  <img alt="无需联网权限" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

SDocx 可将纯文本文件（`.txt`）转换为三星笔记（`.sdocx`），也可将笔记转回文本文件——一次转换任意数量，完全在 Android 手机上完成。应用在手机上的名称为 **SDocx**。

**下载：** APK 位于[发布页面](../../releases/latest)。需要 Android 8.0 或更高版本。

## 截图

| 选择与选项 | 转换及剩余时间 | 设置（11 种语言） |
|---|---|---|
| <img src="docs/screenshots/zh/1-main.png" width="260" alt="选择与选项"> | <img src="docs/screenshots/zh/2-progress.png" width="260" alt="转换及剩余时间"> | <img src="docs/screenshots/zh/3-settings.png" width="260" alt="设置（11 种语言）"> |

## 功能

- **双向转换：** TXT → SDOCX 和 SDOCX → TXT。选择明确时会自动选定方向。
- **批量转换：** 选择多个文件或整个文件夹（可包含子文件夹），并在输出文件夹中保留文件夹结构。也可以从其他应用将文件分享到本应用。
- **选项：** 覆盖已有文件或同时保留两者、保留文件夹结构、将笔记标题作为 TXT 文件的第一行。
- **进度条**显示百分比、已用时间和预计剩余时间——在应用内和通知中均可查看。
- **后台运行：** 离开应用后转换仍会继续（受 Android 15 及更高版本对此类工作每天 6 小时的限制；达到限制时应用会正常停止并提示）。
- **11 种语言：** 英语、德语、普通话（中文）、印地语、西班牙语、法语、阿拉伯语（从右到左）、孟加拉语、葡萄牙语、俄语和乌尔都语。首次启动时应用会询问语言，之后可随时在设置中更改。
- **重置**（所选内容、输出文件夹、选项和结果）和**退出**按钮。
- **调试日志**为文本文件（菜单 ⋮ → 调试日志：查看、分享、保存、删除）。

## 隐私

- 没有联网权限，没有跟踪，没有广告。所有操作都在设备上完成。
- 文件只能通过 Android 文件选择器打开；应用没有通用存储权限。
- 已关闭应用备份和设备间传输，因此设置和日志只保留在手机上。

## 调试日志

日志有助于排查问题。它保存在应用的私有存储中，只有在你分享或保存时才会离开设备。

- 首次安装后的 24 小时内启用。
- 之后仅在每次启动应用后的第一分钟内启用（可按分钟调整）。
- 可在设置中立即开启（直到退出应用）或永久开启。
- 日志包含文件名、设置、耗时、错误详情和基本设备信息（Android 版本、设备型号）——绝不包含笔记或文本文件的内容。

## 权限

| 权限 | 用途 |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | 应用在后台时继续转换 |
| `POST_NOTIFICATIONS` | 在通知中显示进度和取消按钮（可选） |
| `WAKE_LOCK` | 转换期间保持处理器唤醒 |

## 验证下载

APK 使用以下证书签名（SHA-256 指纹）：

```
BB:BA:D9:2A:8A:2A:BC:4D:4B:6A:85:47:47:70:32:BB:7F:B7:94:AC:C9:87:9E:0D:95:8C:15:39:EB:18:57:72
```

可用 `apksigner verify --print-certs` 检查。

## 从源代码构建

要求：JDK 17 或更高版本，Android SDK 35。Gradle Wrapper 会下载 Gradle 8.14.3。

构建和测试：

```
./gradlew assembleGithubDebug          (Windows: gradlew.bat assembleGithubDebug)
./gradlew testGithubDebugUnitTest
```

如需签名的发布版本，请在 `settings.gradle` 旁创建 `github-signing.properties`（Git 会忽略），填写 `storeFile`、`storePassword`、`keyAlias` 和 `keyPassword`，然后运行 `./gradlew assembleGithubRelease`。没有该文件时，发布版 APK 不签名。

`ReadmeScreenshotTest` 会在 `app/build/readme-screens` 中生成本页的图标和截图。

技术：Java，Android 框架视图（应用中不使用 AndroidX 库），`minSdk 26`，`targetSdk 35`。`.sdocx` 的读写完全用 Java 自行编写（`app/src/main/java/app/sdocx/core`）。

## 说明

- 三星笔记及其 `.sdocx` 格式归三星所有。本项目与三星无关，也未获得三星认可。
- 该格式没有公开文档。转换器处理笔记中的文本；手写、图片和其他内容不会被转换。已锁定的笔记无法读取。
- 感谢开源项目 [twangodev/sdocx](https://github.com/twangodev/sdocx) 和 [squ1dd13/sdocx2pdf](https://github.com/squ1dd13/sdocx2pdf)，它们的工作帮助理解了该格式。

## 许可证

Apache License 2.0——见 [LICENSE](LICENSE)。

---

*本页的翻译借助 AI 完成。*
