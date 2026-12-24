#Requires -Version 5.1
[CmdletBinding(DefaultParameterSetName='Local')]
param(
    [Parameter(Mandatory,ParameterSetName='CI')][string]$Archive,
    [Parameter(Mandatory,ParameterSetName='CI')][ValidatePattern('^[0-9a-fA-F]{64}$')][string]$ArchiveSha256
)
. "$PSScriptRoot\Common.ps1"
Find-AndroidTools
if (Test-Path -LiteralPath $Apk) { throw '此版本已交付，禁止同号重新签名。请检查成品或为下一批预留新版本。' }
if ($env:MOUSELAB_SIGNING_STORE) { throw '请关闭已有 Gradle 签名会话，使用独立签名进程。' }
$signDir = Join-Path $env:USERPROFILE 'MouseLabSigning\v22'
$store = Join-Path $signDir 'MouseLab-AI-2.2.jks'
foreach ($file in @($store,"$signDir\STORE.dpapi","$signDir\KEY.dpapi")) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw '缺少原正式密钥或 Windows 凭据，停止交付。' }
}
$commit = git -C $Root rev-parse HEAD
if ($LASTEXITCODE -ne 0 -or !$commit) { throw '无法核对本地提交。' }
git -C $Root diff --quiet HEAD -- app tablet-version.txt gradle gradle.properties settings.gradle.kts build.gradle.kts
if ($LASTEXITCODE -ne 0) { throw '请先提交应用与版本变更。' }
$room = [IO.File]::ReadAllText("$Root\app\src\main\java\com\example\data\RoomPersistence.kt")
if ($room -notmatch '\.addMigrations\(\*ALL_MIGRATIONS\)' -or $room -notmatch 'version\s*=\s*9\b' -or
    (Get-ChildItem "$Root\app\src\main\java" -Recurse -File -Include *.kt,*.java | Select-String 'fallbackToDestructiveMigration')) {
    throw '请先核对 Room 非破坏性迁移、备份校验和基线兼容性。'
}
$null = New-Item -ItemType Directory -Path $Delivery -Force
$stage = Join-Path $Delivery ([guid]::NewGuid().ToString('N'))
$null = New-Item -ItemType Directory -Path $stage
$inputApk = Join-Path $stage 'unsigned.apk'
$signed = Join-Path $stage 'signed.apk'
try {
    if ($Archive) {
        $zipPath = (Resolve-Path -LiteralPath $Archive).Path
        if ((Get-FileHash -LiteralPath $zipPath).Hash -ne $ArchiveSha256) { throw 'GitHub 制品摘要不匹配。' }
        $zip = [IO.Compression.ZipFile]::OpenRead($zipPath)
        try {
            if ($zip.Entries.Count -ne 3) { throw 'CI 制品结构异常。' }
            foreach ($name in @('commit.txt','tablet-version.txt','unsigned.apk')) {
                $entry = $zip.GetEntry($name)
                if (!$entry -or $entry.Length -gt 512MB) { throw 'CI 制品缺失或过大。' }
                [IO.Compression.ZipFileExtensions]::ExtractToFile($entry,(Join-Path $stage $name))
            }
        } finally { $zip.Dispose() }
        $commit = [IO.File]::ReadAllText("$stage\commit.txt").Trim()
        if ($commit -notmatch '^[0-9a-f]{40}$' -or [int]([IO.File]::ReadAllText("$stage\tablet-version.txt").Trim()) -ne $VersionCode) { throw '制品版本错误。' }
        git -C $Root merge-base --is-ancestor $commit HEAD
        if ($LASTEXITCODE -ne 0) { throw '制品来源不是本分支提交。' }
        git -C $Root diff --quiet $commit HEAD -- app tablet-version.txt gradle gradle.properties settings.gradle.kts build.gradle.kts
        if ($LASTEXITCODE -ne 0) { throw '此制品与当前应用源码不一致。' }
    } else {
        if (!(Test-Path "$Root\app\google-services.json")) { throw '本地缺少独立包构建配置，请改用已通过 CI 的 tablet-unsigned 制品。' }
        $jdk = "$env:JAVA_HOME\bin"
        if (!(Test-Path "$jdk\javac.exe")) { throw '本地需 JDK 21 和 SDK 36，请改用 CI 编译。' }
        Push-Location $Root
        try {
            & "$jdk\java.exe" -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --no-daemon :app:testDebugUnitTest :app:assembleRelease -PmouselabStandalone=true
            if ($LASTEXITCODE -ne 0) { throw 'Gradle 编译或测试未通过。' }
            Copy-Item -LiteralPath 'app\build\outputs\apk\release\app-release-unsigned.apk' -Destination $inputApk
        } finally { Pop-Location }
    }
    $before = Read-ApkInfo $inputApk -Unsigned
    if ($before.Code -ne $VersionCode) { throw '待签名包版本不符。' }
    $null = Invoke-Checked "$BuildTools\zipalign.exe" @('-c','4',$inputApk)
    $proc = New-Object Diagnostics.Process
    $info = $proc.StartInfo
    $info.FileName = $Java
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $info.Arguments = "-jar ""$SignerJar"" sign --ks ""$store"" --ks-type JKS --ks-key-alias mouselab-v22 --ks-pass env:ML_STORE --key-pass env:ML_KEY --v4-signing-enabled false --out ""$signed"" ""$inputApk"""
    try {
        foreach ($key in @('STORE','KEY')) {
            $secure = ConvertTo-SecureString ([IO.File]::ReadAllText("$signDir\$key.dpapi").Trim())
            try {
                $credential = New-Object Management.Automation.PSCredential('local',$secure)
                $info.EnvironmentVariables["ML_$key"] = $credential.GetNetworkCredential().Password
            } finally { $secure.Dispose(); $credential = $null }
        }
        $null = $proc.Start()
        $stdout = $proc.StandardOutput.ReadToEndAsync()
        $stderr = $proc.StandardError.ReadToEndAsync()
        $proc.WaitForExit()
        if ($proc.ExitCode -ne 0) { throw '无法使用原密钥签名。' }
    } catch { throw '签名失败，请核对 Windows 账户与原有凭据。未输出签名日志。' }
    finally {
        $info.EnvironmentVariables.Remove('ML_STORE')
        $info.EnvironmentVariables.Remove('ML_KEY')
        $proc.Dispose()
    }
    $after = Read-ApkInfo $signed
    if ($after.Code -ne $VersionCode) { throw '签名包版本错误。' }
    $hash = (Get-FileHash -LiteralPath $signed).Hash
    [IO.File]::Move($signed,$Apk)
    [IO.File]::WriteAllText("$Apk.sha256",$hash)
    [IO.File]::WriteAllText("$Apk.commit",$commit)
    $null = Get-Delivery
    Write-Host "SHA-256 $hash"
} finally {
    foreach ($file in @('commit.txt','tablet-version.txt','unsigned.apk','signed.apk')) {
        $path = Join-Path $stage $file
        if (Test-Path -LiteralPath $path -PathType Leaf) { [IO.File]::Delete($path) }
    }
    [IO.Directory]::Delete($stage)
}
