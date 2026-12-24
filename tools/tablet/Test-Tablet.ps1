#Requires -Version 5.1
# Offline only. No real ADB, credentials or private files.
param([string]$Baseline)
. "$PSScriptRoot\Common.ps1"
. "$PSScriptRoot\Backup.ps1"
. "$PSScriptRoot\Device.ps1"
Write-Host '离线模拟测试。所有设备响应均为模拟，不会调用 ADB。'
$script:passed = 0
function Check([bool]$Ok,[string]$Case) {
    if (!$Ok) { throw "FAIL $Case" }
    $script:passed++
}
function Reject([scriptblock]$Action,[string]$Reason) {
    try { & $Action } catch {
        if ($_.Exception.Message -notmatch $Reason) { throw }
        $script:passed++
        return
    }
    throw "Expected rejection: $Reason"
}

function Write-Fixture([string]$Mode) {
    $schema = ([IO.File]::ReadAllText("$Root\app\schemas\com.example.data.MouseLabDatabase\9.json") | ConvertFrom-Json).database
    $tables = @{}
    foreach ($table in $schema.entities) {
        $tables[$table.tableName] = @()
        if ($table.tableName -in @('system_settings','pcr_gel_images')) {
            $row = @{}
            foreach ($field in $table.fields) { $row[$field.columnName] = 1 }
            $tables[$table.tableName] = @($row)
        }
    }
    $tables.pcr_gel_images[0].id = 'mock'
    $tables.pcr_gel_images[0].imagePath = 'attachment'
    $date = Get-Date
    if ($Mode -eq 'stale') { $date = $date.AddDays(-2) }
    if ($Mode -eq 'missing') { $tables.Remove('mice') }
    $bytes = [byte[]]@(1,2,3)
    $sha = [BitConverter]::ToString([Security.Cryptography.SHA256]::Create().ComputeHash($bytes)).Replace('-','').ToLowerInvariant()
    if ($Mode -eq 'corrupt') { $bytes[0] = 2 }
    $record = @{
        tables=$tables; schemaVersion=9; format='mouselab-backup-zip-v3'
        exportedAt=$date.ToString('yyyy-MM-dd HH:mm:ss')
        attachments=@{ mock=@{entry='images/0.bin';size=3;sha256=$sha} }
    }
    $path = "$tempDir\$Mode.zip"
    $archive = [IO.Compression.ZipFile]::Open($path,'Create')
    try {
        $stream = $archive.CreateEntry('images/0.bin').Open()
        try { $stream.Write($bytes,0,3) } finally { $stream.Dispose() }
        $writer = New-Object IO.StreamWriter($archive.CreateEntry('manifest.json').Open())
        try { $writer.Write(($record | ConvertTo-Json -Depth 10 -Compress)) } finally { $writer.Dispose() }
    } finally { $archive.Dispose() }
    return $path
}

# Replace the only external device entry point before invoking any checks.
function Invoke-Adb([string[]]$Arguments) {
    $cmd = $Arguments -join ' '
    if ($cmd -eq 'devices -l') { return $script:devices }
    if ($cmd -notlike '-t 7 *') { throw "unexpected device $cmd" }
    switch ($cmd.Substring(5)) {
        'shell am get-current-user' { return '0' }
        'shell getprop ro.build.version.sdk' { return '36' }
        "shell pm path --user 0 $PackageId" { return 'package:/data/app/~~xx==-yy/abc/base.apk' }
        "install -r $Apk" { $script:writes++; if ($script:fail) { return 'Failure' }; return 'Success' }
        "shell am start -W --user 0 -n $PackageId/com.example.MainActivity" { $script:starts++; return 'Status: ok' }
        default {
            if ($Arguments[2] -ne 'pull' -or $Arguments[3] -ne '/data/app/~~xx==-yy/abc/base.apk') { throw "unexpected command $cmd" }
            $src = if ($script:writes) { $Apk } else { $Baseline }
            [IO.File]::Copy($src,$Arguments[4])
        }
    }
}
function Confirm-Update {
    if ($script:swapped) { $script:devices = 'another device model:Other transport_id:7' }
    return $script:consent
}
$devices = ''
Reject { Get-Target } '未检测'
$devices = 'mock unauthorized transport_id:7'
Reject { Get-Target } '未授权'
$one = 'mock device model:Test transport_id:7'
$devices = $one + [char]10 + $one
Reject { Get-Target } '一台'
$devices = $one
Check ((Get-Target).Sdk -eq 36) 'single device'
$new = @{ Id=$PackageId; Code=$VersionCode; MinSdk=26 }
$old = @{ Id=$PackageId; Code=4 }
Reject { Assert-Upgrade $old $new 25 } '过低'
Reject { Assert-Upgrade $new $new 36 } '重复'
Reject { Assert-Upgrade @{Id=$PackageId;Code=($VersionCode+1)} $new 36 } '降级'
Reject { Assert-Upgrade @{Id='wrong';Code=4} $new 36 } '包名'
Reject { Assert-Upgrade @{Id=$PackageId;Code=3} $new 36 } '基线'
$tempDir = Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString('N'))
$null = [IO.Directory]::CreateDirectory($tempDir)
try {
    $good = Write-Fixture good
    Assert-TabletBackup $good
    Check $true 'synthetic complete ZIP'
    foreach ($mode in @('missing','stale','corrupt')) {
        $bad = Write-Fixture $mode
        Reject { Assert-TabletBackup $bad } '备份检查失败'
    }
    if ($Baseline) {
        Find-AndroidTools
        $Baseline = (Resolve-Path -LiteralPath $Baseline).Path
        Check ((Get-FileHash -LiteralPath $Baseline).Hash -eq '80e852ad30239a73dc04981269b31ef94ac2cbb62d305b267cd22dcc7acba060') '2.3 release'
        $actual = Get-Delivery
        $original = Read-ApkInfo $Baseline
        Assert-Upgrade $original $actual 26
        Check ($original.Code -eq 4 -and $original.Name -eq '2.3') '4 to current'
        $pin = $Signer
        try {
            $Signer = '0' * 64
            Reject { Read-ApkInfo $Apk } '签名'
        } finally { $Signer = $pin }
        $realApk = $Apk
        $Apk = Join-Path $tempDir 'altered.apk'
        try {
            Reject { Get-Delivery } '缺少版本'
            [IO.File]::WriteAllText($Apk,'broken')
            [IO.File]::WriteAllText("$Apk.sha256",('0' * 64))
            Reject { Get-Delivery } '完整性检查失败'
        } finally {
            [IO.File]::Delete($Apk)
            [IO.File]::Delete("$Apk.sha256")
            $Apk = $realApk
        }
        $swapped = $false
        $writes = 0; $starts = 0; $consent = $false; $fail = $false
        Invoke-TabletUpdate
        Reject { Invoke-TabletUpdate -Install -BackupZip $bad } '备份检查失败'
        Reject { Invoke-TabletUpdate -Install -BackupZip $good } '取消'
        Check ($writes -eq 0 -and $starts -eq 0) 'check only or cancelled'
        $consent = $true; $swapped = $true
        Reject { Invoke-TabletUpdate -Install -BackupZip $good } '设备连接有变化'
        Check ($writes -eq 0 -and $starts -eq 0) 'device changed'
        $devices = $one; $swapped = $false; $fail = $true
        Reject { Invoke-TabletUpdate -Install -BackupZip $good } '未确认安装'
        Check ($writes -eq 1 -and $starts -eq 0) 'no retry on failure'
        $writes = 0; $fail = $false
        Invoke-TabletUpdate -Install -BackupZip $good
        Check ($writes -eq 1 -and $starts -eq 1) 'mock replace and launch'
    }
} finally {
    foreach ($name in @('good','missing','stale','corrupt')) { [IO.File]::Delete("$tempDir\$name.zip") }
    [IO.Directory]::Delete($tempDir)
}
Write-Host "PASS $passed offline checks"
