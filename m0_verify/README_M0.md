# M0 阶段：真实样本验证指南

在正式编写 Kotlin 跨平台大工程前，先用你的**真实文件 + 小米真机**把最容易踩坑的 4 个核心链路跑通并验收：
1. **爱思助手文件名反推时间**（`2024_05_01_14_30_22.mp4` / `(1)` 连拍）
2. **iOS `.MOV` 保时间 + 保 GPS 地点无损转 `.MP4`**
3. **iOS 实况照片（`HEIC/JPG + MOV`）合成小米原生动态照片**
4. **绕开 Windows MTP，通过 ADB 无损直推小米手机并刷新相册**

---

## 操作步骤（按顺序执行）

### 第 1 步：安装缺失的命令行工具
在 PowerShell 中进入 `d:\workplace\MediaTimeFixer\m0_verify`，运行：
```powershell
.\check_env.ps1 -Install
```
安装完成后**新开一个 PowerShell 窗口**，再运行 `.\check_env.ps1` 确认全部显示 `[已就绪]`。

### 第 2 步：创建样本目录并放入测试文件
运行初始化命令：
```powershell
.\m0_verify.ps1 -Mode init
```
然后把你手头的文件**复制**（放心，脚本绝不会修改你的原文件）进对应文件夹（有哪种就放哪种，没有的可以留空跳过）：
- `samples\1_filename_fix\`：放 1~2 个**爱思助手重命名过**但丢失了拍摄时间的照片/视频（如 `2024_05_01_14_30_22.mp4`）。
- `samples\2_ios_mov\`：放 1~2 个带拍摄地点的 **iPhone 原始 `.MOV` 视频**。
- `samples\3_ios_livephoto\`：放 1~2 对 **iPhone 实况照片**（同名 `.HEIC` 或 `.JPG` + `.MOV`）。

### 第 3 步：一键运行转换与时间修复
```powershell
.\m0_verify.ps1 -Mode all
```
成品会生成在 `samples\output\` 下对应的 3 个子文件夹中。

### 第 4 步：直推到小米手机验收
1. 小米手机开启 **设置 $\rightarrow$ 我的设备 $\rightarrow$ 全部参数与信息 $\rightarrow$ 连续点击 OS 版本开启开发者模式 $\rightarrow$ 更多设置 $\rightarrow$ 开发者选项 $\rightarrow$ 开启“USB 调试”**。
2. 用数据线连电脑，手机弹窗点“允许 USB 调试”。
3. 运行直推命令：
```powershell
.\m0_verify.ps1 -Mode push
```

---

## 小米相册验收清单（做完把结果告诉我！）

打开小米相册 $\rightarrow$ **相册集 $\rightarrow$ `MediaTimeFixer_Test`**，核对以下 4 项：
- [ ] **时间轴位置**：照片/视频是不是排在了正确的历史年份与日期（没有差 8 小时，也没堆在今天）？
- [ ] **视频拍摄地点**：点开 `.mp4` 的右上角“详情”，是否显示出了正确的拍摄城市/具体位置？
- [ ] **动态照片效果**：点开 `MVIMG_*.jpg`，顶部/左下角是否出现**动态照片图标**且长按可流畅播放声音和画面？
- [ ] **测完清理**：验收完直接删掉手机里的 `MediaTimeFixer_Test` 相册即可，不留残留。
