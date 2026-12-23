<<<<<<< HEAD
<h1 align="center">Wright</h1>

<p align="center">
  基于开源项目 <a href="https://github.com/Cyletix/CyIME">CyIME</a> 与 <a href="https://rime.im/">Rime</a> 引擎定制开发的 Android 输入法，遵循 GNU GPLv3 开源协议。
</p>

## 致谢与声明

**Wright** 基于 [Cyletix/CyIME](https://github.com/Cyletix/CyIME) 二次开发与深度精简定制，特别鸣谢 **CyIME** 作者 Cyletix、**Xime**、**Rime** 引擎及所有词库与开源社区贡献者。

- 本项目已独立更改应用名（`Wright`）、包名（`com.wright.ime`）、应用图标与版本号（`2.x` 系列），与上游 CyIME 安装包相互独立。
- 本项目继续遵循 **GNU General Public License v3.0**（见 [LICENSE](LICENSE)）。

---

## 主要定制特性

- **精简高效的输入方案**：聚焦中文与英文输入，保留中文 26 键、中文九键、自然码双拼（含 18 键）、英文及自定义合并键布局；保留手写输入（不含公式）、离线语音识别与拍照识字。
- **紧凑一体化顶部栏**：开启数字行时与候选栏、复制内容预览共用同一行，最右侧融合菜单 / 候选下拉 / 关闭剪贴板按钮，减少纵向占用。
- **全面屏底部三区栏**：左侧剪贴板、中间隐形光标滑动条、右侧线性收起键盘，支持在设置中微调纵向与横向边距。
- **精细排版与视觉打磨**：
  - 全应用统一线性单色图标；
  - 默认细体键面字体（支持 `200 / 300 / 400 / 500` 四档粗细调节）；
  - 支持自由调节按键横纵间距与 **18 键多字母间距**；
  - 支持每个按键布局独立开关上下角标提示。
- **全新按键光效、物理动效与原创音效**：
  - **键面光效**：水波涟漪、流光描边、柔焦聚光、顶部高光扫过、水墨晕染（保留经典旋转方块）；
  - **键帽动效**：机械下沉、果冻弹性、落点微倾 3D（保留等比缩放）；
  - **按键音色**：Rain75 紫薇轴、类 iOS 脆击、静电容 HHKB、水滴气泡、轻木敲、经典音色。
- **清爽无桌面图标 & 可控在线更新**：
  - 不占用桌面启动图标，通过键盘菜单或系统输入法设置进入配置页；
  - 在「设置 → 关于 → 检查更新」手动检测 [GitHub Releases](https://github.com/iamkui/Wright/releases)，支持进度条下载、SHA-256 完整性校验与证书签名一致性校验后拉起系统安装，**绝不在打字时后台偷连网络**。

---

## 下载与安装

- 系统要求：Android 9.0（API 28）及以上，`arm64-v8a`。
- 前往 [Releases](https://github.com/iamkui/Wright/releases) 下载 `Wright-<版本>-arm64-v8a.apk`。
- 官方安装包包名：`com.wright.ime`
- 官方签名证书 SHA-256：
  ```text
  5F:79:AB:83:22:78:FA:0F:54:E5:E8:3C:8C:A7:6B:07:16:D6:AD:0F:28:E7:03:CB:C0:9D:F4:E0:83:19:25:E8
  ```

---

## 本地构建指南

1. 克隆仓库（包含 Rime 子模块）：
   ```bash
   git clone --recurse-submodules https://github.com/iamkui/Wright.git
   cd Wright
   ```
2. （可选）配置你自己的正式签名：复制 `app/keystore.properties.example` 为 `app/keystore.properties` 并填入你的 `.jks` 路径与密码（该文件已被 `.gitignore` 忽略，切勿提交）。
3. 构建 `arm64-v8a` Release APK（需 JDK 21 与 Android NDK）：
   ```powershell
   .\gradlew.bat :app:assembleRelease -x prepareOfflineTranslateLibraries "-PtargetAbi=arm64-v8a"
   ```
   产物输出位于：`app/build/outputs/apk/release/Wright-<版本>-arm64-v8a.apk`。

---

## 开源协议

本项目基于 [GNU General Public License v3.0](LICENSE) 发布。
=======
# Wright
>>>>>>> a28d312390d451ae24b51306ec5aaaa4aab465ac
