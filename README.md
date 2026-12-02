<div align="center">

<img src="desktopApp/src/main/resources/icons/shiori_icon.ico" width="128" height="128" alt="Shiori DCIM Icon" />

<h1>Shiori DCIM</h1>

<p><strong>跨平台（Windows + Android）媒体保真迁移、时间戳修复与极简图库工作台</strong></p>

<p>
  <a href="https://github.com/NanodaOvO/Shiori-DCIM/releases">立即下载</a> ·
  <a href="USER_GUIDE.md">使用指南</a> ·
  <a href="#-核心特性">核心特性</a> ·
  <a href="#-发行版本选择">版本说明</a> ·
  <a href="#-从源码构建">从源码构建</a> ·
  <a href="#-开源协议">开源协议</a>
</p>

<p>
  <a href="https://github.com/NanodaOvO/Shiori-DCIM/releases">
    <img src="https://img.shields.io/badge/release-v0.4.5-6C63FF?style=flat" alt="Release v0.4.5" />
  </a>
  <img src="https://img.shields.io/badge/Kotlin_Multiplatform-2.1-7F52FF?style=flat&logo=kotlin&logoColor=white" alt="Kotlin Multiplatform 2.1" />
  <img src="https://img.shields.io/badge/Compose_Multiplatform-1.7-4285F4?style=flat&logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform 1.7" />
  <img src="https://img.shields.io/badge/Windows-10%20%7C%2011-0078D6?style=flat&logo=windows&logoColor=white" alt="Windows 10 | 11" />
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android 8.0+" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/license-GPL--3.0-E8792F?style=flat" alt="License GPL-3.0" />
  </a>
</p>

<p>
  <strong>简体中文</strong> · <a href="README_EN.md">English</a>
</p>

</div>

---

## 💡 为什么做 Shiori DCIM？

从 iPhone 换机到 Android，或整理多年跨设备备份的照片与视频时，常常会遇到四个痛点：

1. **跨生态迁移后时间与地点错乱**：`.MOV` 视频与实况照片（Live Photo）拷贝到安卓后变成“今天”、丢失拍摄城市，甚至实况退化成静态图。
2. **存量素材缺少内嵌拍摄时间**：社交软件保存、二次转码或导出工具生成的视频缺少 EXIF / MP4 `mvhd` 时间戳，导致相册时间轴乱序。
3. **Windows MTP 传图既慢又改时间**：数据线直连浏览上万张相片卡顿掉线，拷回手机还会重置文件修改日期。
4. **手机自带相册臃肿难选图**：冗余推荐卡片与锁死 3–4 列网格让数万张图库找图耗时，第三方 App 选原图体验差。

**Shiori DCIM** 使用一套 **Kotlin Multiplatform** 核心引擎驱动 **Windows 便携桌面端** 与 **Android 独立轻量端**，一站式解决上述问题。

---

## ✨ 核心特性

### 🖥️ Windows 桌面端（纯便携 · 零 C 盘污染）
- **去 iOS 化（保真迁移流水线）**：
  - `.MOV → .MP4` 无损换壳（`ffmpeg -c copy`），精准将苹果带时区 `Keys:CreationDate` 换算为 UTC 写入 `mvhd/tkhd/mdhd`，并双写标准 **WGS-84** GPS 至 `udta/©xyz` 与 `Keys`；
  - `HEIC + MOV` 自动按 `ContentIdentifier` UUID 配对，无损合成为 **Google Motion Photo v2** 动态照片（`MVIMG_*.jpg`）；
  - `.HEIC` 转高画质 `.JPG` 时完整保留 **Display P3 ICC** 色彩配置文件与全量 EXIF，自动忽略 `.AAE` 并优先保留编辑版 `IMG_E*`。
- **时间戳修复（6 大批量策略）**：
  - 支持 **文件名反推**（导出工具常见格式、微信 13 位毫秒戳、截图及自定义通配符模板，同秒连拍自动 `+1s` 顺延）、**锚点线性插值**（可继承相邻照片 GPS）、**区间均匀铺开**、**整体时区偏移/顺延递增**、**地图选点批量打标**（自动完成 GCJ-02 → WGS-84 亚米级反算）、**三处时间同步对齐**；
  - 纯改视频时间走自研 `Mp4BoxPatcher` **10ms 原位字节覆写**（4 GB 视频毫秒改完、零空间拷贝、不破坏 `stco/co64` 偏移表）。
- **单文件 EXIF 编辑与隐私脱敏**：分类检视与逐项精修照片/视频全量元数据、时区/方向调整、一键抹除 GPS / 设备型号 / `HostComputer` / `MakerNote` 等隐私字段，自动保护 `MVIMG_*.jpg` 防截断。
- **时光机无损回滚**：每次批量修复或 EXIF 编辑均留存纯 JSON 快照（最多 100 批），误操作一键无损还原（含无内嵌时间视频原位清零回滚）。
- **纯便携零 C 盘 & Win11 原生体验**：
  - 全部配置、缓存、临时文件与按需下载的引擎均落盘于 `<exe同级>\data\`，绝不污染 `C:\Users\` 或系统 Temp；
  - 原生 Win11 暗黑 `IFileOpenDialog` 选框、DWM 暗黑标题栏、免 UAC `HKCU` 级联右键菜单与桌面/开始菜单快捷方式开关（默认关闭，关闭即零残留清理）。

### 📱 Android 独立端（仅 ~4.4 MB · 零重型依赖）
- **极速极简主力图库**：无广告无冗余入口，专为 3 万+ 大图库打造——支持 **3~8 列双指自由缩放**、右侧年份刻度快速滑块 + 居中大号浮动日期、6 模式排序、长按滑动连续框选、相册无损自定义别名/置顶/隐藏/拖拽排序、内置 **Media3 ExoPlayer** 播放与五重无感自动刷新。
- **系统外部超级选图器**：注册 `ACTION_GET_CONTENT` / `ACTION_PICK`，在 Telegram / 微信 / 浏览器发原图时直接呼出 Shiori DCIM，享受自由缩放、时间轴速定位与无损原图多选直返。
- **离线批量修复 & EXIF 精修 & 时光机**：零外部重型二进制，纯 Kotlin + `ExifInterface` + `Mp4BoxPatcher` + 系统 `MediaMuxer` 即可在手机上离线完成 6 大修复策略、单文件 EXIF 编辑与隐私脱敏，并严格遵循 Android 11+ 标准 `MediaStore` 收藏与 30 天回收站。

### 🔗 PC ↔ Android 无 MTP 联机协同
- 基于嵌入式 **Ktor CIO 3.0.3**（USB `adb forward` 一键免密直连 / 局域网 Wi-Fi 6 位配对码）：
  - **大屏远程整理**：分页浏览手机图库，电脑下发指令 → 手机本机 10ms 原位修改 + 留存手机时光机 + WebSocket 实时回传进度；
  - **保时间戳流式直推**：桌面端转换完的 iOS 成品 64 KB 流式直推手机，落地即锁定准确 `mtime` 并触发相册无感入库。

### 🎨 细节与画质打磨
- 全双端内置 **简体中文 / 繁體中文 / English / 日本語** 四语实时热切换与跟随系统深浅色主题（支持 HSB 可视化自定义强调色）；
- 全链路高清缩略图抗锯齿：桌面端采用 **多步 2×2 折半 + 面积加权区域平均（WIC Fant 同源）** 与纯 Kotlin JPEG EXIF 方向自动摆正；移动端采用 **288px 网格轨 + 480px `ARGB_8888` 相册封面轨** 双轨缓存；全站启用 GPU 三线性 Mipmap（`FilterQuality.Medium`）。

---

## 📦 发行版本选择

前往 **[GitHub Releases](https://github.com/NanodaOvO/Shiori-DCIM/releases)** 下载对应安装包：

| 发行包 | 平台 | 体积（参考 `v0.4.5`） | 特点与适用场景 |
| :--- | :--- | :---: | :--- |
| **`Shiori-DCIM-vX.Y.Z-win64-portable-Full.zip`** | Windows 10/11 (x64) | ~187 MB | **全量便携绿包**：内置精简 JRE 与 ExifTool / FFmpeg / ImageMagick / ADB 四引擎，**纯离线解压即用** |
| **`Shiori-DCIM-vX.Y.Z-win64-portable-Lite.zip`** | Windows 10/11 (x64) | ~66 MB | **轻装便携绿包**：零预装外部引擎，首次启动可按需从官方源一键勾选下载（支持自定义镜像加速或离线 `.zip` 导入） |
| **`Shiori-DCIM-vX.Y.Z-android-release.apk`** | Android 8.0+ (API 26+) | ~4.4 MB | **正式签名 R8 瘦身包**：包名 `io.github.nanodaovo.shioridcim`，零外部重型依赖，支持覆盖升级 |

> 📖 详细操作步骤、常见问题与各功能说明请参阅 **[用户使用指南（USER_GUIDE.md）](USER_GUIDE.md)**。

---

## 🗂️ 支持格式一览

| 类别 | 格式 | 处理能力 |
| :--- | :--- | :--- |
| **图片** | `JPG / JPEG`、`PNG`、`WebP`、`DNG (ProRAW)` | 双端原位读写 EXIF 时间 / 时区 / GPS + 文件时间 |
| **苹果图片** | `HEIC / HEIF`、实况照片（`HEIC/JPG + MOV`）、`.AAE` | PC 端原位修改或转高画质 JPG（保 Display P3 ICC）；实况自动配对合成动态照片 `MVIMG_*.jpg`；自动忽略 `.AAE` |
| **视频** | `MP4`、`M4V`、`3GP`、iPhone `MOV`（H.264 / HEVC / 杜比视界 HDR / ProRes） | 双端 10ms 原位改时间；PC 端无损换壳 `.MP4` 并双写 GPS；ProRes 支持硬件转码回填元数据 |
| **其他** | `GIF`、`MKV`、`AVI`、`WMV` | 对齐文件时间 / PC 端可选重封装 |

---

## 🏗️ 技术栈与工程结构

```text
ShioriDCIM/                       # Package: io.github.nanodaovo.shioridcim
├── shared/                       # Kotlin Multiplatform 共享核心（时间解析、MP4 原位修补、动态照片拼接、WGS84↔GCJ02、Ktor 协议、M3 主题与四语词典）
├── desktopApp/                   # Windows 便携桌面端（Compose Desktop、JNA Win32/COM 原生集成、零服务端引擎管理、抗锯齿缩略图缓存）
└── androidApp/                   # Android 独立端（极简图库、外部选图器、Coil 2.7 双轨缓存、Media3 ExoPlayer、Ktor CIO 联机守护服务）
```

---

## 🛠️ 从源码构建

### 环境要求
- **JDK 17**（推荐使用 Azul Zulu 17 / Eclipse Temurin 17）
- **Android SDK**（Compile SDK 34，配置 `ANDROID_HOME` 或在项目根目录创建 `local.properties` 指定 `sdk.dir`）
- Windows 10 / 11（桌面端便携打包依赖 JDK 17 自带 `jpackage` / `jlink`）

### 常用 Gradle 命令

```powershell
# 1. 运行全双端单元测试（:shared + :desktopApp + :androidApp）
.\gradlew.bat :shared:jvmTest :desktopApp:test :androidApp:testDebugUnitTest

# 2. 启动 Windows 桌面端开发运行
.\gradlew.bat :desktopApp:run

# 3. 构建 Windows 便携绿色 Full + Lite 双发版（输出至 desktopApp/build/releases/）
.\gradlew.bat :desktopApp:packagePortableDual

# 4. 构建 Android Release R8 瘦身 APK（输出至 androidApp/build/releases/）
.\gradlew.bat :androidApp:packageReleaseApk
```

> **关于 Android 正式签名**：默认从仓库外侧 `../Shiori DCIM FILE/keystore/signing.properties` 或环境变量（`SHIORI_KEYSTORE_PATH`、`SHIORI_KEYSTORE_PASSWORD`、`SHIORI_KEY_ALIAS`、`SHIORI_KEY_PASSWORD`）读取正式签名配置；若均未配置，构建会自动优雅回退为调试签名以便本地验证。

---

## 🙏 致谢

本项目桌面端可选/内置集成了以下优秀的开源与官方工具（均保留各自原有许可协议）：
- [ExifTool](https://exiftool.org/) by Phil Harvey
- [FFmpeg](https://ffmpeg.org/)
- [ImageMagick](https://imagemagick.org/)
- [Android SDK Platform Tools (ADB)](https://developer.android.com/tools/releases/platform-tools)
- [Kotlin Multiplatform](https://kotlinlang.org/multiplatform/) / [Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/) / [Ktor](https://ktor.io/) / [Coil](https://coil-kt.github.io/coil/) / [AndroidX Media3](https://developer.android.com/media/media3) / [Material Symbols](https://fonts.google.com/icons)

---

## 📄 开源协议

本项目基于 **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)** 协议开源。您可以自由使用、修改与再分发本项目源码，但任何衍生作品均须同样以 GPL-3.0 协议开源并保留版权声明。
