<#
.SYNOPSIS
    MediaTimeFixer M0 阶段 - 真实样本冒烟验证脚本（Windows -> 小米手机）
.DESCRIPTION
    在正式写跨平台大工程之前，先用你手头的真实样本跑通 4 个核心能力，确保在小米相册里：
      1. 拍摄时间排序正确（不差 8 小时）
      2. 拍摄地点（GPS/城市）正确识别
      3. 苹果实况照片能合成为小米原生“动态照片”
      4. 绕过 Windows MTP 直推手机，不重置修改时间

    用法示例：
      初始化样本文件夹：  .\m0_verify.ps1 -Mode init
      仅测爱思助手文件名：.\m0_verify.ps1 -Mode filename
      仅测 iOS MOV 转码： .\m0_verify.ps1 -Mode mov
      仅测 iOS 实况合成： .\m0_verify.ps1 -Mode livephoto
      一键全跑（1+2+3）： .\m0_verify.ps1 -Mode all
      推送结果到小米手机：.\m0_verify.ps1 -Mode push
#>

param(
    # 执行模式：init=创建文件夹, filename=文件名反推时间, mov=iOS视频保真转MP4, livephoto=实况合成动态照片, all=前三项全跑, push=推送到小米手机
    [ValidateSet("init", "filename", "mov", "livephoto", "all", "push")]
    [string]$Mode = "init",

    # 时区偏移（默认东八区 +08:00；如果测试出国拍摄的素材可改成如 +09:00）
    [string]$TimeZone = "+08:00",

    # 针对同秒连拍文件如 2024_05_01_14_30_22(1).jpg：是否按括号里的序号自动顺延 +N 秒（防止相册顺序错乱）
    [switch]$OffsetDuplicateSeconds = $true
)

# 统一设置 UTF-8 编码，防止中文文件名乱码
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

# ==================== 1. 路径与目录定义 ====================
$ProjectRoot = Split-Path -Parent $PSScriptRoot
$LocalBinDir = Join-Path $ProjectRoot "tools\bin"
$SamplesRoot = Join-Path $PSScriptRoot "samples"

# 三个输入目录（放你的原始测试文件，脚本绝不修改原文件，只把成品写进 output）
$DirInputFilename  = Join-Path $SamplesRoot "1_filename_fix"   # 放爱思助手重命名后的照片/视频
$DirInputMov       = Join-Path $SamplesRoot "2_ios_mov"        # 放 iPhone 原始 .MOV 视频
$DirInputLivePhoto = Join-Path $SamplesRoot "3_ios_livephoto"  # 放 iPhone 实况照片对（HEIC/JPG + MOV）

# 输出目录（所有处理后的成品都在这里，可直接推送到小米手机）
$DirOutputRoot     = Join-Path $SamplesRoot "output"
$DirOutFilename    = Join-Path $DirOutputRoot "1_filename_fixed"
$DirOutMov         = Join-Path $DirOutputRoot "2_mov_to_mp4"
$DirOutLivePhoto   = Join-Path $DirOutputRoot "3_motion_photos"

# 手机上的测试目标目录（放在 DCIM 下小米相册会自动扫描成独立相册，测完直接删除这个文件夹即可）
$PhoneTargetDir    = "/sdcard/DCIM/MediaTimeFixer_Test"

# 确保所有工作目录存在
function Initialize-SampleDirs {
    $dirs = @($DirInputFilename, $DirInputMov, $DirInputLivePhoto, $DirOutFilename, $DirOutMov, $DirOutLivePhoto)
    foreach ($d in $dirs) {
        if (-not (Test-Path $d)) {
            New-Item -ItemType Directory -Path $d -Force | Out-Null
        }
    }
}

# ==================== 2. 外部工具查找与安全调用 ====================
function Find-Tool {
    param([string]$ExeName, [string[]]$ExtraPaths = @())
    $local = Join-Path $LocalBinDir $ExeName
    if (Test-Path $local) { return $local }
    $cmd = Get-Command $ExeName -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    foreach ($p in $ExtraPaths) {
        if (Test-Path $p) { return $p }
    }
    return $null
}

# 关键防坑封装：在 Windows 下调用 ExifTool，必须把参数写入 UTF-8 临时文件通过 -@ 传入，
# 否则遇到中文路径或空格会乱码报错！
function Invoke-ExifTool {
    param(
        [string]$ExifToolPath,
        [string[]]$Arguments
    )

    $tempArgFile = [System.IO.Path]::GetTempFileName()
    try {
        # 强制启用 UTF-8 文件名解析，保证中文路径 100% 正常
        $allArgs = @("-charset", "filename=utf8") + $Arguments
        # 使用无 BOM 的 UTF-8 写入参数文件（ExifTool 读取 -@ 文件要求无 BOM UTF-8）
        $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
        [System.IO.File]::WriteAllLines($tempArgFile, $allArgs, $utf8NoBom)

        $output = & $ExifToolPath "-@" $tempArgFile 2>&1
        $exitCode = $LASTEXITCODE
        return @{ ExitCode = $exitCode; Output = ($output -join "`n") }
    } finally {
        if (Test-Path $tempArgFile) {
            Remove-Item $tempArgFile -Force -ErrorAction SilentlyContinue
        }
    }
}

# ==================== 3. 核心算法：从文件名反推时间 ====================
<#
    支持的典型文件名格式：
      1. 爱思助手 / 通用分隔符：2024_05_01_14_30_22.mp4、2024_05_01_14_30_22(1).jpg、2024-05-01-14-30-22.mov
      2. 紧凑格式：IMG_20240501_143022.jpg、VID_20240501_143022.mp4
      3. 微信 13 位毫秒时间戳：mmexport1714545022000.jpg、wx_camera_1714545022000.mp4
#>
function Parse-TimeFromFileName {
    param(
        [string]$BaseName,
        [string]$TzOffset,
        [bool]$AddDupOffset
    )

    $parsedLocal = $null
    $dupIndex = 0
    $matchedRule = ""

    # 规则 1：年_月_日_时_分_秒（兼容 1~2 位数字、_ / - / 空格 / 中文年月日 分隔，以及可选连拍后缀 (1) 或 _1）
    $patternSep = '(?<!\d)(20\d{2})[_\-\s年](1[0-2]|0?[1-9])[_\-\s月]([12]\d|3[01]|0?[1-9])[_\-\sT日]+(2[0-3]|[01]?\d)[_\-:\s时]([0-5]?\d)[_\-:\s分]([0-5]?\d)(?:秒)?(?:\((\d+)\)|_(\d{1,2})(?!\d))?'
    $m1 = [regex]::Match($BaseName, $patternSep)
    if ($m1.Success) {
        $y = [int]$m1.Groups[1].Value; $mo = [int]$m1.Groups[2].Value; $d = [int]$m1.Groups[3].Value
        $h = [int]$m1.Groups[4].Value; $mi = [int]$m1.Groups[5].Value; $s = [int]$m1.Groups[6].Value
        try {
            $parsedLocal = [DateTime]::new($y, $mo, $d, $h, $mi, $s, [DateTimeKind]::Unspecified)
            if ($m1.Groups[7].Success) { $dupIndex = [int]$m1.Groups[7].Value }
            elseif ($m1.Groups[8].Success) { $dupIndex = [int]$m1.Groups[8].Value }
            $matchedRule = "分隔符年月日时分秒（含爱思助手格式）"
        } catch { $parsedLocal = $null }
    }

    # 规则 2：紧凑格式 YYYYMMDD_HHmmss（如 IMG_20240501_143022）
    if (-not $parsedLocal) {
        $patternCompact = '(?<!\d)(20\d{2})(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])[_\-\s]?([01]\d|2[0-3])([0-5]\d)([0-5]\d)(?!\d)'
        $m2 = [regex]::Match($BaseName, $patternCompact)
        if ($m2.Success) {
            try {
                $parsedLocal = [DateTime]::new(
                    [int]$m2.Groups[1].Value, [int]$m2.Groups[2].Value, [int]$m2.Groups[3].Value,
                    [int]$m2.Groups[4].Value, [int]$m2.Groups[5].Value, [int]$m2.Groups[6].Value,
                    [DateTimeKind]::Unspecified
                )
                $matchedRule = "紧凑格式 YYYYMMDD_HHmmss"
            } catch { $parsedLocal = $null }
        }
    }

    # 规则 3：微信 / QQ 13 位 Unix 毫秒时间戳（如 mmexport1714545022000）
    if (-not $parsedLocal) {
        $patternUnixMs = '(?<!\d)(1[3-9]\d{11})(?!\d)'
        $m3 = [regex]::Match($BaseName, $patternUnixMs)
        if ($m3.Success) {
            try {
                $ms = [long]$m3.Groups[1].Value
                $dtoUtc = [DateTimeOffset]::FromUnixTimeMilliseconds($ms)
                $offsetSpan = [TimeSpan]::Parse($TzOffset.TrimStart('+'))
                $parsedLocal = $dtoUtc.ToOffset($offsetSpan).DateTime
                $matchedRule = "13位 Unix 毫秒时间戳"
            } catch { $parsedLocal = $null }
        }
    }

    if (-not $parsedLocal) { return $null }

    # 合法性防误判：年份必须在 2000 ~ 当前年份+1 之间
    if ($parsedLocal.Year -lt 2000 -or $parsedLocal.Year -gt ([DateTime]::Now.Year + 1)) {
        return $null
    }

    # 如果开启了同秒连拍序号顺延，把 (1) 顺延 +1 秒，(2) 顺延 +2 秒，避免相册顺序乱掉
    if ($AddDupOffset -and $dupIndex -gt 0) {
        $parsedLocal = $parsedLocal.AddSeconds($dupIndex)
    }

    return @{
        LocalTime   = $parsedLocal
        ExifTime    = $parsedLocal.ToString("yyyy:MM:dd HH:mm:ss")
        ExifTimeTz  = $parsedLocal.ToString("yyyy:MM:dd HH:mm:ss") + $TzOffset
        MatchedRule = $matchedRule
        DupIndex    = $dupIndex
    }
}

# ==================== 3.5 核心算法：多级时间兜底推断链（修复 BUG-001） ====================
<#
    为什么需要多级兜底？
    保存自小红书/微博等平台的“网图实况”，JPG 里往往没有 EXIF 拍摄时间，MOV 里也没有 Keys:CreationDate，
    但 MOV 的 mvhd 容器时间、文件名（如爱思助手重命名的 年_月_日_时_分_秒）或源文件的修改日期是准确的！

    本函数按可信度从高到低依次查找，确保绝不会把成品重置成“今天”：
      优先级 1：图片 EXIF 拍摄时间（DateTimeOriginal / CreateDate）
      优先级 2：视频苹果带时区拍摄时间（Keys:CreationDate）
      优先级 3：视频容器 mvhd 时间（QuickTime:CreateDate，开启 QuickTimeUTC 自动转为本地时间）
      优先级 4：文件名中的时间（复用爱思助手等正则规则）
      优先级 5：源文件自身的修改时间（LastWriteTime，若有多个关联文件取较早的有效时间）
#>
function Try-ParseExifDateString {
    param([string]$RawText)
    if ([string]::IsNullOrWhiteSpace($RawText)) { return $null }
    $clean = $RawText.Trim()
    # 过滤掉常见的无效占位时间（如 0000:00:00 或 MP4 零值 1904-01-01）
    if ($clean.StartsWith("0000") -or $clean.StartsWith("1904")) { return $null }

    # 提取前 19 位 YYYY-MM-DD HH:mm:ss 或 YYYY:MM:DD HH:mm:ss
    $m = [regex]::Match($clean, '(\d{4})[:\-](\d{2})[:\-](\d{2})\s+(\d{2}):(\d{2}):(\d{2})')
    if (-not $m.Success) { return $null }

    try {
        $dt = [DateTime]::new(
            [int]$m.Groups[1].Value, [int]$m.Groups[2].Value, [int]$m.Groups[3].Value,
            [int]$m.Groups[4].Value, [int]$m.Groups[5].Value, [int]$m.Groups[6].Value,
            [DateTimeKind]::Unspecified
        )
        if ($dt.Year -lt 1990 -or $dt.Year -gt ([DateTime]::Now.Year + 1)) { return $null }
        return $dt
    } catch {
        return $null
    }
}

function Resolve-BestTimestamp {
    param(
        [string]$ExifToolPath,
        [System.IO.FileInfo]$ImageFile = $null,
        [System.IO.FileInfo]$VideoFile = $null,
        [string]$TzOffset = "+08:00"
    )

    $chosenTime = $null
    $sourceDesc = ""
    $imgHasExifTime = $false

    # 优先级 1：查主图 EXIF（DateTimeOriginal -> EXIF:CreateDate）
    if ($ImageFile) {
        $resDto = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments @("-s3", "-d", "%Y-%m-%d %H:%M:%S", "-EXIF:DateTimeOriginal", $ImageFile.FullName)
        $dt = Try-ParseExifDateString $resDto.Output
        if (-not $dt) {
            $resCd = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments @("-s3", "-d", "%Y-%m-%d %H:%M:%S", "-EXIF:CreateDate", $ImageFile.FullName)
            $dt = Try-ParseExifDateString $resCd.Output
        }
        if ($dt) {
            $chosenTime = $dt
            $sourceDesc = "图片EXIF拍摄时间"
            $imgHasExifTime = $true
        }
    }

    # 优先级 2 & 3：查视频 Keys:CreationDate（苹果带时区） -> QuickTime:CreateDate（mvhd UTC 自动转本地时区）
    if (-not $chosenTime -and $VideoFile) {
        $resKey = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments @("-s3", "-api", "QuickTimeUTC", "-d", "%Y-%m-%d %H:%M:%S", "-Keys:CreationDate", $VideoFile.FullName)
        $dt = Try-ParseExifDateString $resKey.Output
        if ($dt) {
            $chosenTime = $dt
            $sourceDesc = "视频Keys:CreationDate"
        } else {
            $resMvhd = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments @("-s3", "-api", "QuickTimeUTC", "-d", "%Y-%m-%d %H:%M:%S", "-QuickTime:CreateDate", $VideoFile.FullName)
            $dt = Try-ParseExifDateString $resMvhd.Output
            if ($dt) {
                $chosenTime = $dt
                $sourceDesc = "视频mvhd容器时间(UTC自动换算)"
            }
        }
    }

    # 优先级 4：从文件名反推（兼容爱思助手 年_月_日_时_分_秒 等格式）
    if (-not $chosenTime) {
        $nameCandidate = if ($ImageFile) { $ImageFile.BaseName } elseif ($VideoFile) { $VideoFile.BaseName } else { "" }
        if ($nameCandidate) {
            $parsedName = Parse-TimeFromFileName -BaseName $nameCandidate -TzOffset $TzOffset -AddDupOffset $false
            if ($parsedName) {
                $chosenTime = $parsedName.LocalTime
                $sourceDesc = "文件名反推($($parsedName.MatchedRule))"
            }
        }
    }

    # 优先级 5：兜底使用源文件修改时间（mtime，若有图+视频两个文件则取较早的有效时间）
    if (-not $chosenTime) {
        $candidates = @()
        if ($ImageFile -and $ImageFile.LastWriteTime.Year -ge 1990) { $candidates += $ImageFile.LastWriteTime }
        if ($VideoFile -and $VideoFile.LastWriteTime.Year -ge 1990) { $candidates += $VideoFile.LastWriteTime }
        if ($candidates.Count -gt 0) {
            $chosenTime = ($candidates | Sort-Object)[0]
            $sourceDesc = "源文件修改日期(mtime)"
        }
    }

    if (-not $chosenTime) { return $null }

    return @{
        LocalTime      = $chosenTime
        ExifTime       = $chosenTime.ToString("yyyy:MM:dd HH:mm:ss")
        ExifTimeTz     = $chosenTime.ToString("yyyy:MM:dd HH:mm:ss") + $TzOffset
        SourceDesc     = $sourceDesc
        ImgHasExifTime = $imgHasExifTime
    }
}

# ==================== 4. 验证任务 1：文件名反推重写时间 ====================
function Run-FilenameFixTest {
    param([string]$ExifToolPath)

    Write-Host "`n>>> [验证 1/3] 从文件名反推时间并写入拍摄时间 + 修改时间" -ForegroundColor Cyan
    $files = Get-ChildItem -Path $DirInputFilename -File -ErrorAction SilentlyContinue
    if (-not $files -or $files.Count -eq 0) {
        Write-Host "    跳过：$DirInputFilename 目录为空。请放入爱思助手导出的文件（如 2024_05_01_14_30_22.mp4）。" -ForegroundColor DarkGray
        return
    }

    $videoExts = @(".mp4", ".mov", ".m4v", ".3gp")
    $imageExts = @(".jpg", ".jpeg", ".heic", ".heif", ".png", ".webp", ".dng")

    foreach ($f in $files) {
        $parsed = Parse-TimeFromFileName -BaseName $f.BaseName -TzOffset $TimeZone -AddDupOffset $OffsetDuplicateSeconds.IsPresent
        if (-not $parsed) {
            Write-Host "  [未匹配] $($f.Name) — 文件名中未识别到合法时间，已跳过。" -ForegroundColor Yellow
            continue
        }

        # 先复制到输出目录，绝不破坏你的原文件！
        $outPath = Join-Path $DirOutFilename $f.Name
        Copy-Item -Path $f.FullName -Destination $outPath -Force

        $ext = $f.Extension.ToLower()
        $exifArgs = @()

        if ($videoExts -contains $ext) {
            # 视频：启用 QuickTimeUTC，ExifTool 会自动把 +08:00 时间换算为标准 UTC 写入 mvhd/tkhd/mdhd，杜绝差 8 小时！
            $exifArgs = @(
                "-overwrite_original",
                "-api", "QuickTimeUTC",
                "-Keys:CreationDate=$($parsed.ExifTimeTz)",
                "-QuickTime:CreateDate=$($parsed.ExifTimeTz)",
                "-QuickTime:ModifyDate=$($parsed.ExifTimeTz)",
                "-QuickTime:TrackCreateDate=$($parsed.ExifTimeTz)",
                "-QuickTime:TrackModifyDate=$($parsed.ExifTimeTz)",
                "-QuickTime:MediaCreateDate=$($parsed.ExifTimeTz)",
                "-QuickTime:MediaModifyDate=$($parsed.ExifTimeTz)",
                $outPath
            )
        } elseif ($imageExts -contains $ext) {
            # 图片：同时写入拍摄时间、数字化时间、修改时间与时区偏移
            $exifArgs = @(
                "-overwrite_original",
                "-EXIF:DateTimeOriginal=$($parsed.ExifTime)",
                "-EXIF:CreateDate=$($parsed.ExifTime)",
                "-EXIF:ModifyDate=$($parsed.ExifTime)",
                "-EXIF:OffsetTimeOriginal=$TimeZone",
                "-EXIF:OffsetTimeDigitized=$TimeZone",
                "-EXIF:OffsetTime=$TimeZone",
                $outPath
            )
        } else {
            Write-Host "  [仅改mtime] $($f.Name) — 非标准可写元数据格式，仅更新文件修改时间。" -ForegroundColor DarkYellow
        }

        if ($exifArgs.Count -gt 0) {
            $res = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments $exifArgs
            if ($res.ExitCode -ne 0) {
                Write-Host "  [失  败] $($f.Name) : $($res.Output)" -ForegroundColor Red
                continue
            }
        }

        # 同步修改文件系统时间戳（创建时间与修改时间）
        $item = Get-Item $outPath
        $item.LastWriteTime = $parsed.LocalTime
        $item.CreationTime  = $parsed.LocalTime

        Write-Host "  [成  功] $($f.Name) -> $($parsed.ExifTimeTz)  (命中: $($parsed.MatchedRule))" -ForegroundColor Green
    }
}

# ==================== 5. 验证任务 2：iOS MOV 无损转 MP4（保时间 + 保地点） ====================
function Run-MovConvertTest {
    param([string]$FfmpegPath, [string]$ExifToolPath)

    Write-Host "`n>>> [验证 2/3] iOS .MOV 无损换壳 .MP4（保留拍摄时间 + GPS 地理位置）" -ForegroundColor Cyan
    $files = Get-ChildItem -Path $DirInputMov -File -ErrorAction SilentlyContinue | Where-Object { $_.Extension.ToLower() -in @(".mov", ".mp4") }
    if (-not $files -or $files.Count -eq 0) {
        Write-Host "    跳过：$DirInputMov 目录为空。请放入 iPhone 原始 .MOV 视频。" -ForegroundColor DarkGray
        return
    }

    foreach ($f in $files) {
        $outPath = Join-Path $DirOutMov ($f.BaseName + ".mp4")
        $tmpPath = $outPath + ".tmp.mp4"

        Write-Host "  正在无损重封装: $($f.Name) ..." -ForegroundColor White

        # 第一步：FFmpeg 纯换壳（-c copy 不重编码，100% 保留原画质与 HDR，速度极快）
        # 只保留视频轨与音频轨（-map 0:v -map 0:a?），过滤掉苹果私有的不兼容数据轨（如 mebx/tmcd）避免 MP4 封装报错
        & $FfmpegPath -y -hide_banner -loglevel error -i $f.FullName -c copy -map 0:v -map 0:a? -map_metadata 0 -movflags use_metadata_tags+faststart $tmpPath
        if ($LASTEXITCODE -ne 0 -or -not (Test-Path $tmpPath)) {
            Write-Host "  [失  败] FFmpeg 重封装失败: $($f.Name)" -ForegroundColor Red
            continue
        }

        # 预先用多级兜底链推断该视频最可信的拍摄时间（兼容无 Keys:CreationDate 的网图/第三方 MOV）
        $resolvedTime = Resolve-BestTimestamp -ExifToolPath $ExifToolPath -VideoFile $f -TzOffset $TimeZone

        # 第二步：ExifTool 精准双写拍摄时间（UTC 换算）和 GPS 地理位置（写进安卓认的 UserData:GPSCoordinates 和苹果的 Keys:GPSCoordinates）
        $exifArgs = @(
            "-overwrite_original",
            "-api", "QuickTimeUTC",
            "-TagsFromFile", $f.FullName,
            "-UserData:GPSCoordinates<GPSCoordinates",
            "-Keys:GPSCoordinates<GPSCoordinates",
            "-Keys:Make<Make",
            "-Keys:Model<Model"
        )
        if ($resolvedTime) {
            $exifArgs += @(
                "-Keys:CreationDate=$($resolvedTime.ExifTimeTz)",
                "-QuickTime:CreateDate=$($resolvedTime.ExifTimeTz)",
                "-QuickTime:ModifyDate=$($resolvedTime.ExifTimeTz)",
                "-QuickTime:TrackCreateDate=$($resolvedTime.ExifTimeTz)",
                "-QuickTime:TrackModifyDate=$($resolvedTime.ExifTimeTz)",
                "-QuickTime:MediaCreateDate=$($resolvedTime.ExifTimeTz)",
                "-QuickTime:MediaModifyDate=$($resolvedTime.ExifTimeTz)"
            )
        }
        $exifArgs += $tmpPath

        $res = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments $exifArgs
        if ($res.ExitCode -ne 0) {
            Write-Host "  [警  告] 元数据回填出现提示: $($res.Output)" -ForegroundColor Yellow
        }

        # 原子替换成最终输出文件
        Move-Item -Path $tmpPath -Destination $outPath -Force

        # 同步修改日期与创建日期（防止 Windows 创建日期停留在脚本运行时刻）
        if ($resolvedTime) {
            $outItem = Get-Item $outPath
            $outItem.LastWriteTime = $resolvedTime.LocalTime
            $outItem.CreationTime  = $resolvedTime.LocalTime
        }

        # 读回输出文件的关键信息，直观展示给用户确认时间与 GPS 是否都在！
        $check = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments @("-s", "-api", "QuickTimeUTC", "-Keys:CreationDate", "-QuickTime:CreateDate", "-UserData:GPSCoordinates", $outPath)
        $srcHint = if ($resolvedTime) { " | 时间来源: $($resolvedTime.SourceDesc)" } else { "" }
        Write-Host "  [成  功] 输出 -> $($f.BaseName).mp4$srcHint" -ForegroundColor Green
        Write-Host ($check.Output -split "`n" | ForEach-Object { "           $_" } | Out-String).TrimEnd() -ForegroundColor DarkGray
    }
}

# ==================== 6. 验证任务 3：iOS 实况照片 -> 小米原生动态照片 ====================
function Run-LivePhotoTest {
    param([string]$FfmpegPath, [string]$ExifToolPath, [string]$MagickPath)

    Write-Host "`n>>> [验证 3/3] iOS 实况照片（HEIC/JPG + MOV）合成小米原生动态照片" -ForegroundColor Cyan
    $allFiles = Get-ChildItem -Path $DirInputLivePhoto -File -ErrorAction SilentlyContinue
    if (-not $allFiles -or $allFiles.Count -eq 0) {
        Write-Host "    跳过：$DirInputLivePhoto 目录为空。请成对放入 iPhone 实况照片（如 IMG_0001.HEIC + IMG_0001.MOV）。" -ForegroundColor DarkGray
        return
    }

    $images = $allFiles | Where-Object { $_.Extension.ToLower() -in @(".heic", ".heif", ".jpg", ".jpeg") }
    $videos = $allFiles | Where-Object { $_.Extension.ToLower() -in @(".mov", ".mp4") }

    # 为所有视频建立 ContentIdentifier UUID 索引（用于精准配对，哪怕改过名也能配对！）
    $videoByUuid = @{}
    $videoByBase = @{}
    foreach ($v in $videos) {
        $videoByBase[$v.BaseName.ToLower()] = $v
        $uuidRes = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments @("-s3", "-Keys:ContentIdentifier", $v.FullName)
        $uuid = $uuidRes.Output.Trim()
        if ($uuid) { $videoByUuid[$uuid] = $v }
    }

    foreach ($img in $images) {
        # 优先按 Apple ContentIdentifier UUID 找配对视频，找不到再按同名匹配
        $matchedVid = $null
        $imgUuidRes = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments @("-s3", "-MakerNotes:ContentIdentifier", $img.FullName)
        $imgUuid = $imgUuidRes.Output.Trim()
        if ($imgUuid -and $videoByUuid.ContainsKey($imgUuid)) {
            $matchedVid = $videoByUuid[$imgUuid]
        } elseif ($videoByBase.ContainsKey($img.BaseName.ToLower())) {
            $matchedVid = $videoByBase[$img.BaseName.ToLower()]
        }

        if (-not $matchedVid) {
            Write-Host "  [未配对] $($img.Name) 未找到对应的实况视频（.MOV），跳过。" -ForegroundColor Yellow
            continue
        }

        Write-Host "  已配对实况: $($img.Name) + $($matchedVid.Name)" -ForegroundColor White

        # ★ 核心修复（BUG-001）：用 5 级兜底推断链找回最可信时间（图片EXIF -> 视频Keys -> 视频mvhd -> 文件名 -> 源文件mtime）
        # 这样即使网图 JPG 压根没有 EXIF 拍摄时间，也能自动从配对 MOV/文件名/mtime 找回并三处对齐！
        $resolvedTime = Resolve-BestTimestamp -ExifToolPath $ExifToolPath -ImageFile $img -VideoFile $matchedVid -TzOffset $TimeZone
        if ($resolvedTime) {
            Write-Host "    推断时间: $($resolvedTime.ExifTimeTz)  (来源: $($resolvedTime.SourceDesc))" -ForegroundColor DarkCyan
        } else {
            Write-Host "    [警  告] 未能从任何来源推断出有效历史时间！" -ForegroundColor Yellow
        }

        $workJpg = Join-Path $DirOutLivePhoto ($img.BaseName + ".work.jpg")
        $workMp4 = Join-Path $DirOutLivePhoto ($img.BaseName + ".work.mp4")
        # 命名为 MVIMG_ 开头，最大化兼容小米相册和 Google 相册动态照片识别
        $finalMotionJpg = Join-Path $DirOutLivePhoto ("MVIMG_" + $img.BaseName + ".jpg")

        try {
            # 步骤 A：先把配对的 3 秒 .MOV 无损换壳为 .mp4，并显式写入推断出的拍摄时间与 GPS（提前算出 MP4 字节长度）
            & $FfmpegPath -y -hide_banner -loglevel error -i $matchedVid.FullName -c copy -map 0:v -map 0:a? -map_metadata 0 -movflags use_metadata_tags+faststart $workMp4
            if ($LASTEXITCODE -ne 0) { throw "实况视频重封装失败" }

            $mp4MetaArgs = @(
                "-overwrite_original", "-api", "QuickTimeUTC",
                "-TagsFromFile", $matchedVid.FullName,
                "-UserData:GPSCoordinates<GPSCoordinates",
                "-Keys:GPSCoordinates<GPSCoordinates"
            )
            if ($resolvedTime) {
                $mp4MetaArgs += @(
                    "-Keys:CreationDate=$($resolvedTime.ExifTimeTz)",
                    "-QuickTime:CreateDate=$($resolvedTime.ExifTimeTz)",
                    "-QuickTime:ModifyDate=$($resolvedTime.ExifTimeTz)",
                    "-QuickTime:TrackCreateDate=$($resolvedTime.ExifTimeTz)",
                    "-QuickTime:TrackModifyDate=$($resolvedTime.ExifTimeTz)",
                    "-QuickTime:MediaCreateDate=$($resolvedTime.ExifTimeTz)",
                    "-QuickTime:MediaModifyDate=$($resolvedTime.ExifTimeTz)"
                )
            }
            $mp4MetaArgs += $workMp4
            Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments $mp4MetaArgs | Out-Null

            # 获取内嵌 MP4 的精确字节长度（写入 XMP 元数据必须严格一致，差 1 字节都播不出来！）
            $mp4Bytes = [System.IO.File]::ReadAllBytes($workMp4)
            $mp4Len   = $mp4Bytes.Length

            # 步骤 B：把主图转为高质量 JPG（如原本是 HEIC，用 ImageMagick 解码保留色彩；原本是 JPG 则直接复制）
            if ($img.Extension.ToLower() -in @(".heic", ".heif")) {
                if (-not $MagickPath) {
                    throw "检测到 HEIC 格式，但未安装 ImageMagick (magick.exe)。请先运行 .\check_env.ps1 -Install"
                }
                & $MagickPath $img.FullName -quality 95 $workJpg
                if ($LASTEXITCODE -ne 0) { throw "HEIC 转 JPG 失败" }
            } else {
                Copy-Item -Path $img.FullName -Destination $workJpg -Force
            }

            # 步骤 C：把源图全部 EXIF + GPS + ICC 色彩配置无损克隆到 JPG，并写入 Google Motion Photo V1 + V2 双标准 XMP！
            # 注意：必须在拼接 MP4 字节【之前】跑 ExifTool，否则 ExifTool 会把拼在 JPG 尾部的视频截断！
            $xmpArgs = @(
                "-overwrite_original",
                "-TagsFromFile", $img.FullName,
                "-all:all"
            )
            # 如果源图（例如存的网图实况）本身缺少 EXIF 拍摄时间，主动把推断出的时间补写进 JPG EXIF！
            if ($resolvedTime -and (-not $resolvedTime.ImgHasExifTime)) {
                $xmpArgs += @(
                    "-EXIF:DateTimeOriginal=$($resolvedTime.ExifTime)",
                    "-EXIF:CreateDate=$($resolvedTime.ExifTime)",
                    "-EXIF:ModifyDate=$($resolvedTime.ExifTime)",
                    "-EXIF:OffsetTimeOriginal=$TimeZone",
                    "-EXIF:OffsetTimeDigitized=$TimeZone",
                    "-EXIF:OffsetTime=$TimeZone"
                )
            }
            $xmpArgs += @(
                # V1 兼容标签（老版本 MIUI / Google Photos）
                "-XMP-GCamera:MicroVideo=1",
                "-XMP-GCamera:MicroVideoVersion=1",
                "-XMP-GCamera:MicroVideoOffset=$mp4Len",
                "-XMP-GCamera:MicroVideoPresentationTimestampUs=0",
                # V2 标准标签（HyperOS / 新版小米相册 / Android 通用动态照片标准）
                "-XMP-GCamera:MotionPhoto=1",
                "-XMP-GCamera:MotionPhotoVersion=1",
                "-XMP-GCamera:MotionPhotoPresentationTimestampUs=0",
                "-XMP-Container:Directory=[{Item={Mime=image/jpeg,Semantic=Primary}},{Item={Length=$mp4Len,Mime=video/mp4,Padding=0,Semantic=MotionPhoto}}]",
                $workJpg
            )
            $resXmp = Invoke-ExifTool -ExifToolPath $ExifToolPath -Arguments $xmpArgs
            if ($resXmp.ExitCode -ne 0) { throw "写入动态照片 XMP 失败: $($resXmp.Output)" }

            # 步骤 D：二进制拼接 [JPG 字节] + [MP4 字节] = 完整动态照片
            $jpgBytes = [System.IO.File]::ReadAllBytes($workJpg)
            $fs = [System.IO.File]::Create($finalMotionJpg)
            try {
                $fs.Write($jpgBytes, 0, $jpgBytes.Length)
                $fs.Write($mp4Bytes, 0, $mp4Bytes.Length)
            } finally {
                $fs.Dispose()
            }

            # 步骤 E：拼接完成后，强制把成品文件的修改日期（LastWriteTime）与创建日期（CreationTime）同步为推断出的历史时间！
            if ($resolvedTime) {
                $finalItem = Get-Item $finalMotionJpg
                $finalItem.LastWriteTime = $resolvedTime.LocalTime
                $finalItem.CreationTime  = $resolvedTime.LocalTime
            }

            $finalMtimeStr = (Get-Item $finalMotionJpg).LastWriteTime.ToString("yyyy-MM-dd HH:mm:ss")
            Write-Host "  [成  功] 合成小米动态照片 -> MVIMG_$($img.BaseName).jpg (mtime=$finalMtimeStr, 内嵌视频 $($mp4Len) 字节)" -ForegroundColor Green
        } catch {
            Write-Host "  [失  败] $($img.Name): $_" -ForegroundColor Red
        } finally {
            # 清理中间临时文件
            if (Test-Path $workJpg) { Remove-Item $workJpg -Force -ErrorAction SilentlyContinue }
            if (Test-Path $workMp4) { Remove-Item $workMp4 -Force -ErrorAction SilentlyContinue }
        }
    }
}

# ==================== 7. 验证任务 4：绕过 MTP 通过 ADB 直推小米手机 ====================
function Run-AdbPushTest {
    param([string]$AdbPath)

    Write-Host "`n>>> [验证 4/4] 通过 ADB 绕开 Windows MTP 直推成品到小米手机" -ForegroundColor Cyan

    # 检查手机是否通过 USB 调试连接成功
    $devicesOut = & $AdbPath devices 2>&1 | Out-String
    if ($devicesOut -notmatch "\tdevice\b") {
        Write-Host "  [未连接] 未检测到已授权的 Android 设备！" -ForegroundColor Red
        Write-Host "  请检查：1) 小米手机已开启【开发者选项 -> USB 调试】；2) 插上数据线并在手机弹窗点【允许】。" -ForegroundColor Yellow
        Write-Host "  当前 adb devices 输出：`n$devicesOut" -ForegroundColor DarkGray
        return
    }

    $outFiles = Get-ChildItem -Path $DirOutputRoot -File -Recurse -ErrorAction SilentlyContinue
    if (-not $outFiles -or $outFiles.Count -eq 0) {
        Write-Host "  [空目录] $DirOutputRoot 下还没有生成任何测试成品，请先运行 -Mode all。" -ForegroundColor Yellow
        return
    }

    # 在手机上创建独立测试相册目录
    & $AdbPath shell mkdir -p $PhoneTargetDir | Out-Null

    foreach ($f in $outFiles) {
        $remoteFile = "$PhoneTargetDir/$($f.Name)"
        Write-Host "  推送中: $($f.Name) ..." -ForegroundColor White

        # 1. 推送文件到手机
        & $AdbPath push $f.FullName $remoteFile | Out-Null
        if ($LASTEXITCODE -ne 0) {
            Write-Host "  [失  败] 推送失败: $($f.Name)" -ForegroundColor Red
            continue
        }

        # 2. 强制用 touch -t 精确还原文件修改时间（格式 YYYYMMDDhhmm.ss），彻底防止传输篡改时间！
        $touchStamp = $f.LastWriteTime.ToString("yyyyMMddHHmm.ss")
        & $AdbPath shell "touch -t $touchStamp `"$remoteFile`"" | Out-Null

        # 3. 通知 Android MediaProvider 立刻扫描该文件（Android 11+ 标准 scan_file 接口 + 传统广播双保险）
        & $AdbPath shell "content call --uri content://media/ --method scan_file --arg `"$remoteFile`"" 2>&1 | Out-Null
        & $AdbPath shell "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d `"file://$remoteFile`"" 2>&1 | Out-Null

        Write-Host "  [已入库] $remoteFile (mtime=$($f.LastWriteTime.ToString('yyyy-MM-dd HH:mm:ss')))" -ForegroundColor Green
    }

    Write-Host "`n推送完成！现在打开小米手机【相册 -> 相册集 -> MediaTimeFixer_Test】核对时间、地点与动态照片效果吧！" -ForegroundColor Cyan
}

# ==================== 8. 主流程入口 ====================
Initialize-SampleDirs

if ($Mode -eq "init") {
    Write-Host "样本目录已初始化完成：$SamplesRoot" -ForegroundColor Green
    Write-Host "  1) 爱思助手命名文件请放入：$DirInputFilename"
    Write-Host "  2) iPhone 原始 .MOV 请放入：$DirInputMov"
    Write-Host "  3) iPhone 实况照片对请放入：$DirInputLivePhoto"
    Write-Host "`n放入样本后，运行 .\m0_verify.ps1 -Mode all 即可开始测试！" -ForegroundColor Cyan
    exit 0
}

# 查找所需工具路径
$exiftool = Find-Tool -ExeName "exiftool.exe"
$ffmpeg   = Find-Tool -ExeName "ffmpeg.exe"
$magick   = Find-Tool -ExeName "magick.exe"
$adb      = Find-Tool -ExeName "adb.exe" -ExtraPaths @("D:\DEV\AndroidSDK\platform-tools\adb.exe")

if ($Mode -in @("filename", "mov", "livephoto", "all") -and -not $exiftool) {
    Write-Host "错误：找不到 exiftool.exe！请先运行 .\check_env.ps1 -Install 安装工具。" -ForegroundColor Red
    exit 1
}
if ($Mode -in @("mov", "livephoto", "all") -and -not $ffmpeg) {
    Write-Host "错误：找不到 ffmpeg.exe！请先运行 .\check_env.ps1 -Install 安装工具。" -ForegroundColor Red
    exit 1
}
if ($Mode -eq "push" -and -not $adb) {
    Write-Host "错误：找不到 adb.exe！" -ForegroundColor Red
    exit 1
}

switch ($Mode) {
    "filename"  { Run-FilenameFixTest -ExifToolPath $exiftool }
    "mov"       { Run-MovConvertTest -FfmpegPath $ffmpeg -ExifToolPath $exiftool }
    "livephoto" { Run-LivePhotoTest -FfmpegPath $ffmpeg -ExifToolPath $exiftool -MagickPath $magick }
    "all" {
        Run-FilenameFixTest -ExifToolPath $exiftool
        Run-MovConvertTest -FfmpegPath $ffmpeg -ExifToolPath $exiftool
        Run-LivePhotoTest -FfmpegPath $ffmpeg -ExifToolPath $exiftool -MagickPath $magick
        Write-Host "`n==================================================" -ForegroundColor Cyan
        Write-Host "全部本地处理完毕！成品目录：$DirOutputRoot" -ForegroundColor Green
        Write-Host "接下来插上小米手机，运行 .\m0_verify.ps1 -Mode push 直推手机验证！" -ForegroundColor Cyan
    }
    "push"      { Run-AdbPushTest -AdbPath $adb }
}
