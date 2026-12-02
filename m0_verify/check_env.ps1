<#
.SYNOPSIS
    MediaTimeFixer M0 阶段 - 环境检查与工具安装助手
.DESCRIPTION
    本脚本用于检查 M0 样本验证所需的 4 个外部命令行工具是否就绪：
      1. ffmpeg   : 视频无损重封装（MOV -> MP4）
      2. exiftool : 读写图片 EXIF 与视频时间/GPS 元数据
      3. magick   : ImageMagick（自带 libheif，用于把苹果 HEIC 转 JPG 并保留色彩配置）
      4. adb      : 绕开 Windows MTP，直接把测试文件推送到小米手机并刷新相册

    用法：
      仅检查环境：     .\check_env.ps1
      自动安装缺失工具：.\check_env.ps1 -Install
#>

param(
    # 如果带上 -Install 参数，会自动调用 Windows 自带的 winget 安装缺失的工具
    [switch]$Install
)

# 统一设置控制台输出编码为 UTF-8，避免中文乱码
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

# 项目本地工具目录（如果你喜欢绿色免安装版，也可以直接把 exe 丢进这个目录）
$ProjectRoot = Split-Path -Parent $PSScriptRoot
$LocalBinDir = Join-Path $ProjectRoot "tools\bin"

# 辅助函数：按优先级查找某个命令的路径（项目 tools\bin -> 系统 PATH -> 常见已知目录）
function Find-ToolPath {
    param(
        [string]$ExeName,
        [string[]]$ExtraPaths = @()
    )

    # 1. 优先查项目自带的 tools\bin 目录
    $localCandidate = Join-Path $LocalBinDir $ExeName
    if (Test-Path $localCandidate) {
        return $localCandidate
    }

    # 2. 查系统 PATH 环境变量
    $cmd = Get-Command $ExeName -ErrorAction SilentlyContinue
    if ($cmd) {
        return $cmd.Source
    }

    # 3. 查已知固定路径（例如本机的 Android SDK）
    foreach ($p in $ExtraPaths) {
        if (Test-Path $p) {
            return $p
        }
    }

    return $null
}

Write-Host "==================================================" -ForegroundColor Cyan
Write-Host "  MediaTimeFixer M0 环境体检" -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Cyan

# 需要检查的工具清单
$tools = @(
    @{
        Name       = "ffmpeg"
        Exe        = "ffmpeg.exe"
        WingetId   = "Gyan.FFmpeg"
        Purpose    = "视频无损换壳（MOV -> MP4）"
        ExtraPaths = @()
    },
    @{
        Name       = "exiftool"
        Exe        = "exiftool.exe"
        WingetId   = "OliverBetz.ExifTool"
        Purpose    = "读写照片/视频的拍摄时间与地理位置（GPS）"
        ExtraPaths = @()
    },
    @{
        Name       = "ImageMagick (magick)"
        Exe        = "magick.exe"
        WingetId   = "ImageMagick.ImageMagick"
        Purpose    = "解码苹果 HEIC 转 JPG（仅测试实况照片时需要）"
        ExtraPaths = @()
    },
    @{
        Name       = "adb"
        Exe        = "adb.exe"
        WingetId   = ""
        Purpose    = "绕开 MTP 直推文件到小米手机并刷新相册"
        ExtraPaths = @("D:\DEV\AndroidSDK\platform-tools\adb.exe")
    }
)

$missing = @()

foreach ($t in $tools) {
    $path = Find-ToolPath -ExeName $t.Exe -ExtraPaths $t.ExtraPaths
    if ($path) {
        Write-Host "[已就绪] $($t.Name)" -ForegroundColor Green
        Write-Host "         路径: $path" -ForegroundColor DarkGray
    } else {
        Write-Host "[缺  失] $($t.Name) — 用途: $($t.Purpose)" -ForegroundColor Yellow
        $missing += $t
    }
}

Write-Host ""

if ($missing.Count -eq 0) {
    Write-Host "所有 M0 工具均已就绪！你可以直接运行 .\m0_verify.ps1 开始验证。" -ForegroundColor Green
    exit 0
}

if ($Install) {
    # 检查系统是否可用 winget
    if (-not (Get-Command "winget" -ErrorAction SilentlyContinue)) {
        Write-Host "未检测到 winget，请手动下载上述工具放到 $LocalBinDir 目录。" -ForegroundColor Red
        exit 1
    }

    foreach ($m in $missing) {
        if ([string]::IsNullOrWhiteSpace($m.WingetId)) {
            continue
        }
        Write-Host "正在通过 winget 安装 $($m.Name) ($($m.WingetId)) ..." -ForegroundColor Cyan
        winget install --id $m.WingetId --exact --accept-package-agreements --accept-source-agreements
    }

    Write-Host ""
    Write-Host "安装执行完成！请注意：安装完新命令行工具后，请【重新打开一个终端窗口】，再运行 .\check_env.ps1 确认已生效。" -ForegroundColor Green
} else {
    Write-Host "你有 $($missing.Count) 个工具尚未安装。" -ForegroundColor Yellow
    Write-Host "推荐方式：运行下面这行命令一键自动安装（调用 Windows 自带 winget）：" -ForegroundColor White
    Write-Host "  .\check_env.ps1 -Install" -ForegroundColor Cyan
    Write-Host ""
    Write-Host "或者手动下载绿色版 exe 放入目录：$LocalBinDir" -ForegroundColor DarkGray
}
