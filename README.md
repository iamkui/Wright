<h1 align="center">Wright</h1>

<p align="center">
  基于开源项目 <a href="https://github.com/Cyletix/CyIME">CyIME</a> 与 <a href="https://rime.im/">Rime</a> 引擎定制开发的 Android 输入法，遵循 GNU GPLv3 开源协议。
</p>

## 致谢与声明

**Wright** 基于 [Cyletix/CyIME](https://github.com/Cyletix/CyIME) 二次开发与深度精简定制，特别鸣谢 **CyIME** 作者 Cyletix、**Xime**、**Rime** 引擎及所有词库与开源社区贡献者。

- 本项目已独立更改应用名（`Wright`）、包名（`com.wright.ime`）、应用图标与版本号（`2.x` 系列），与上游 CyIME 安装包相互独立。
- 本项目继续遵循 **GNU General Public License v3.0**（见 [LICENSE](LICENSE)）。

---

## 核心功能（继承自 CyIME）

Wright 完整保留了 CyIME 的核心输入能力与效率工具，开箱即用：

- **Rime 引擎与输入方案**：内置 librime 引擎，支持中文全拼 26 键、中文九键、自然码双拼（含 18 键及双拼辅助码）、英文及自定义合并键布局；支持方案管理、细胞词库导入、词典查词与用户目录文件管理。
- **手写、语音与识字**：支持离线手写输入（不含公式）与书写训练、离线语音识别（ASR）与语音纠错、实时字幕与拍照识字。
- **智能输入辅助**：支持英文长按快捷符号/大小写、验证码自动识别填充、错误纠正与输入统计分析。
- **剪贴板管理**：内置剪贴板历史面板、分组管理与敏感内容自动过滤。
- **高度可定制的键盘与外观**：支持浅色/深色/毛玻璃主题与动态背景、悬浮/分体/单手键盘与宽高位置调节、按键手势与滑行动作自定义、符号面板自定义，以及外接物理键盘适配。
- **插件扩展与数据备份**：内置插件体系与在线插件市场（如通讯录人名候选等），支持本地备份与 WebDAV 云端同步恢复配置及词库。

---

## 个人定制特性（Wright 专属）

在 CyIME 基础上，针对日常高频中文输入与视觉交互做了以下深度精简与定制：

- **精简聚焦与无桌面图标**：聚焦中英文输入，精简冗余多语种方案；不占用桌面启动图标，通过键盘菜单或系统输入法设置进入配置页。
- **知意 Laya 扩展模型（本地离线 AI 选词与整句）**：
  - 支持**结合上文挑首选**（根据光标前上下文重排同音候选，显著更优时提至首位并标记 `✦`）与**按拼音生成整句**（长拼音串结合上文生成整句候选）；
  - 提供**轻量版 E15M** 与**标准版 E25M** 两种规格，模型来源为 [zhiyi-ime](https://huggingface.co/zhiyi-ime)（Apache-2.0 协议），在独立 `:inference` 进程通过 ONNX Runtime 本地离线运行，未下载时不占包体与内存；
  - 可在「设置 → 智能联想」按需下载模型并独立开关各项功能（密码框与无痕模式自动跳过）。
- **紧凑一体化顶部栏与极简剪贴板样式**：开启数字行时与候选栏、复制内容预览共用同一行，最右侧融合菜单 / 候选下拉 / 关闭剪贴板按钮；重塑浅色/深色、双列/列表与分组统一的极简键帽卡片剪贴板样式，并优化悬浮模式底部操作栏与分段数字行宽度。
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

---

## 效果预览

### 知意 Laya 扩展模型对比

| 未开启知意 Laya 扩展模型 | 开启知意 Laya 扩展模型 |
| :---: | :---: |
| <img src="docs/images/未开启知意Laya扩展模型.jpg" width="260" alt="未开启知意 Laya 扩展模型" /> | <img src="docs/images/开启知意Laya扩展模型.jpg" width="260" alt="开启知意 Laya 扩展模型" /> |

### 键盘与方案界面

| 18 键键盘 | 键盘方案与布局 | 已安装的方案 |
| :---: | :---: | :---: |
| <img src="docs/images/18键键盘.jpg" width="220" alt="18 键键盘" /> | <img src="docs/images/键盘方案和布局.jpg" width="220" alt="键盘方案和布局" /> | <img src="docs/images/已安装的方案.jpg" width="220" alt="已安装的方案" /> |

---

## 下载与安装

- 系统要求：Android 9.0（API 28）及以上，`arm64-v8a`。
- 前往 [Releases](https://github.com/iamkui/Wright/releases) 下载 `Wright-<版本>-arm64-v8a.apk`。
- 版本更新记录：见 [CHANGELOG.md](docs/CHANGELOG.md)。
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

