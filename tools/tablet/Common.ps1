#Requires -Version 5.1
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$Root = (Resolve-Path "$PSScriptRoot\..\..").Path
$PackageId = 'com.aistudio.mouselab.krxpzm.v22'
$Signer = 'a610652eef8c43c24b7f43290bb33afb51126e19d95778f6dca5903149614bd2'
$Delivery = Join-Path $Root '.build-outputs\tablet'
$VersionCode = [int]([IO.File]::ReadAllText((Join-Path $Root 'tablet-version.txt')).Trim())
if ($VersionCode -le 4 -or $VersionCode -gt 2100000000) { throw '交付版本号不高于 2.3 基线或超限。' }
$Apk = Join-Path $Delivery "MouseLab-v22-$VersionCode.apk"
$LocalTools = Join-Path $env:LOCALAPPDATA 'MouseLabTools'
Add-Type -AssemblyName System.IO.Compression.FileSystem

function Find-AndroidTools {
    $script:BuildTools = $null
    foreach ($folder in @($env:ANDROID_SDK_ROOT,$env:ANDROID_HOME,"$env:LOCALAPPDATA\Android\Sdk",$LocalTools)) {
        if (!$folder) { continue }
        $sub = Join-Path $folder 'build-tools'
        if (!(Test-Path -LiteralPath $sub)) { continue }
        foreach ($tool in Get-ChildItem -LiteralPath $sub -Directory | Sort-Object Name -Descending) {
            if ((Test-Path "$($tool.FullName)\aapt.exe") -and (Test-Path "$($tool.FullName)\lib\apksigner.jar")) {
                $script:BuildTools = $tool.FullName
                break
            }
        }
        if ($BuildTools) { break }
    }
    if (!$BuildTools) { throw '找不到 Android Build Tools，请安装 36 版。' }
    $script:Java = $null
    foreach ($choice in @("$env:JAVA_HOME\bin\java.exe","$LocalTools\runtime\*\bin\java.exe","$env:ProgramFiles\Android\Android Studio\jbr\bin\java.exe")) {
        $file = Get-Item -Path $choice -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($file) { $script:Java = $file.FullName; break }
    }
    if (!$Java) { $script:Java = (Get-Command java.exe -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source }
    $script:SignerJar = Join-Path $BuildTools 'lib\apksigner.jar'
}

function Invoke-Checked([string]$Exe,[string[]]$Arguments) {
    # Windows PowerShell treats adb progress on stderr as a native error.
    $ErrorActionPreference = 'Continue'
    try { $result = & $Exe @Arguments 2>&1 }
    finally { $ErrorActionPreference = 'Stop' }
    if ($LASTEXITCODE -ne 0) { throw "工具执行失败 $([IO.Path]::GetFileName($Exe))，退出码 $LASTEXITCODE。请核对设备、文件和工具版本。" }
    return ($result -join [char]10)
}

function Read-ApkInfo([string]$Path,[switch]$Unsigned) {
    $badging = Invoke-Checked "$BuildTools\aapt.exe" @('dump','badging',$Path)
    if ($badging -notmatch "(?m)^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'") { throw '无法解析 APK 清单。' }
    $id = $Matches[1]; $code = [int]$Matches[2]; $name = $Matches[3]
    if ($id -cne $PackageId -or $badging -match '(?m)^application-debuggable') { throw '不是指定独立包或是调试包，拒绝更新。' }
    if ($badging -notmatch "(?m)^sdkVersion:'(\d+)'") { throw '无法核对 Android 最低版本。' }
    $min = [int]$Matches[1]
    if ($badging -notmatch "(?m)^launchable-activity: name='com\.example\.MainActivity'") { throw '启动入口不匹配。' }
    if (!$Unsigned) {
        $report = Invoke-Checked $Java @('-jar',$SignerJar,'verify','--verbose','--print-certs',$Path)
        $digests = [regex]::Matches($report,'(?im)^(?:Signer #\d+|V2 Signer):? certificate SHA-256 digest: ([a-f0-9]{64})\s*$')
        if ($report -notmatch '(?m)^Number of signers: 1\s*$' -or $digests.Count -ne 1 -or $digests[0].Groups[1].Value -ne $Signer) {
            throw '签名并非 2.3 原正式证书，拒绝更新。'
        }
    }
    [pscustomobject]@{ Id=$id; Code=$code; Name=$name; MinSdk=$min }
}

function Assert-Upgrade($Old,$New,[int]$Sdk) {
    if ($Old.Id -cne $PackageId -or $New.Id -cne $PackageId) { throw '包名不符。' }
    if ($Old.Code -lt 4 -or $New.Code -ne $VersionCode -or $New.Code -le $Old.Code) {
        throw "不能重复安装或降级。设备版本代码 $($Old.Code)，交付版本代码 $($New.Code)，最低基线 4。"
    }
    if ($Sdk -lt $New.MinSdk) { throw '平板 Android 版本过低。' }
}

function Get-Delivery {
    if (!(Test-Path -LiteralPath $Apk -PathType Leaf)) { throw "缺少版本 $VersionCode 的交付包。请先完成构建和签名，不会回退到旧包。" }
    $hash = [IO.File]::ReadAllText("$Apk.sha256").Trim()
    if ($hash -notmatch '^[a-f0-9]{64}$' -or (Get-FileHash -LiteralPath $Apk).Hash -ne $hash) { throw 'APK 完整性检查失败。' }
    $info = Read-ApkInfo $Apk
    if ($info.Code -ne $VersionCode) { throw '交付包内部版本与当前版本不符。' }
    Write-Host "已核验 $PackageId 版本 $($info.Name) / $($info.Code)，正式签名一致。"
    Write-Host $Apk
    return $info
}
