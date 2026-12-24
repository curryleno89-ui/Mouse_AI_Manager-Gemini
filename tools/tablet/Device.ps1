function Find-Adb {
    $cmd = Get-Command adb.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($cmd) { return $cmd.Source }
    foreach ($dir in @($env:ANDROID_HOME,$env:ANDROID_SDK_ROOT,"$env:LOCALAPPDATA\Android\Sdk","$env:LOCALAPPDATA\Microsoft\WinGet\Packages\Google.PlatformTools_*")) {
        if (!$dir) { continue }
        $file = Get-Item -Path "$dir\platform-tools\adb.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($file) { return $file.FullName }
    }
    throw '找不到 adb.exe，请先安装 Android SDK Platform-Tools。'
}

function Invoke-Adb([string[]]$Arguments) { Invoke-Checked $Adb $Arguments }

function Get-Target {
    $listing = Invoke-Adb @('devices','-l')
    $lines = @($listing -split '\r?\n' | Where-Object { $_.Trim() -and $_ -notmatch '^List of devices attached|^\* daemon' })
    if ($lines.Count -eq 0) { throw '未检测到平板，请检查 USB 连接并开启 USB 调试。' }
    if ($lines.Count -ne 1) { throw '请只连接一台平板，开启 USB 调试并在平板上允许此电脑。' }
    if ($lines[0] -cnotmatch '^(\S+)\s+device\s+.*\btransport_id:(\d+)\s*$') {
        throw '设备未授权、离线或 ADB 版本过旧，请解锁平板并允许 USB 调试。'
    }
    $serial = $Matches[1]; $transport = $Matches[2]
    $user = Invoke-Adb @('-t',$transport,'shell','am','get-current-user')
    if ($user.Trim() -ne '0') { throw '仅支持平板主用户，已停止。' }
    $sdk = Invoke-Adb @('-t',$transport,'shell','getprop','ro.build.version.sdk')
    if ($sdk.Trim() -notmatch '^\d+$') { throw '无法核对平板 Android 版本。' }
    [pscustomobject]@{ Serial=$serial; Transport=$transport; Sdk=[int]$sdk.Trim() }
}

function Read-Installed($Target) {
    $remote = Invoke-Adb @('-t',$Target.Transport,'shell','pm','path','--user','0',$PackageId)
    if ($remote.Trim() -cnotmatch '^package:(/data/app/[a-zA-Z0-9_./=+~-]+/base\.apk)$') {
        throw '未找到已安装的独立正式单 APK。拒绝全新安装或替换拆分包。'
    }
    $base = $Matches[1]
    $temp = Join-Path ([IO.Path]::GetTempPath()) ("MouseLab-" + [guid]::NewGuid().ToString('N') + '.apk')
    try {
        $null = Invoke-Adb @('-t',$Target.Transport,'pull',$base,$temp)
        $info = Read-ApkInfo $temp
        $info | Add-Member -NotePropertyName Digest -NotePropertyValue (Get-FileHash -LiteralPath $temp).Hash
        return $info
    } finally { if ([IO.File]::Exists($temp)) { [IO.File]::Delete($temp) } }
}

function Select-Backup {
    Add-Type -AssemblyName System.Windows.Forms
    $dialog = New-Object Windows.Forms.OpenFileDialog
    try {
        $dialog.Title = '请选择刚从这台平板导出的完整备份 ZIP'
        $dialog.Filter = 'MouseLab 完整备份 (*.zip)|*.zip'
        $dialog.InitialDirectory = [Environment]::GetFolderPath('MyDocuments')
        if ($dialog.ShowDialog() -ne 'OK') { throw '已取消，未安装。' }
        return $dialog.FileName
    } finally { $dialog.Dispose() }
}

function Confirm-Update {
    (Read-Host '确认备份来自此平板、导出后未再修改数据，并同意覆盖安装，请输入 YES（其他输入取消）') -ceq 'YES'
}

function Invoke-TabletUpdate([switch]$Install,[string]$BackupZip) {
    $candidate = Get-Delivery
    $target = Get-Target
    $old = Read-Installed $target
    Write-Host "平板 $($target.Serial) 当前版本 $($old.Name) / $($old.Code) → $($candidate.Name) / $($candidate.Code)"
    Assert-Upgrade $old $candidate $target.Sdk
    if (!$Install) {
        if ($BackupZip) { Assert-TabletBackup $BackupZip }
        Write-Host '只读检查通过，未安装。'
        return
    }
    Write-Host '请先在平板导出最新完整备份 ZIP，复制到电脑项目目录外。保持平板解锁并停止录入。'
    if (!$BackupZip) { $BackupZip = Select-Backup }
    $backupLock = [IO.File]::OpenRead((Get-Item -LiteralPath $BackupZip).FullName)
    try {
        Assert-TabletBackup $BackupZip
        if (!(Confirm-Update)) { throw '已取消，未安装。' }
        $apkLock = [IO.File]::OpenRead($Apk)
        try {
            $current = Get-Target
            if ($current.Serial -cne $target.Serial -or $current.Transport -ne $target.Transport) { throw '设备连接有变化，请重新检查。' }
            $candidate = Get-Delivery
            $recheck = Read-Installed $current
            if ($old.Digest -ne $recheck.Digest) { throw '平板原应用已变化，已停止。' }
            Assert-Upgrade $recheck $candidate $current.Sdk
            $digest = (Get-FileHash -LiteralPath $Apk).Hash
            $result = Invoke-Adb @('-t',$target.Transport,'install','-r',$Apk)
            if ($result -cnotmatch '(?m)^Success\s*$') { throw '未确认安装成功，请核实平板当前版本。' }
            Write-Host 'ADB 安装成功，正在核对已安装包。'
            $installed = Read-Installed $target
            if ($installed.Code -ne $VersionCode -or $installed.Digest -ne $digest) { throw '安装后校验失败，已停止自动启动。' }
            $start = Invoke-Adb @('-t',$target.Transport,'shell','am','start','-W','--user','0','-n',"$PackageId/com.example.MainActivity")
            if ($start -notmatch '(?m)^Status:\s*ok\s*$') { throw '应用已更新，但未确认启动成功。请手动检查。' }
            Write-Host '更新完成，应用已启动。请核对数据、附件及设置，保留此次备份。'
        } finally { $apkLock.Dispose() }
    } finally { $backupLock.Dispose() }
}
