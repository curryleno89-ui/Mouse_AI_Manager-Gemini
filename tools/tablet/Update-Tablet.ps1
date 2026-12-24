#Requires -Version 5.1
[CmdletBinding(DefaultParameterSetName='ReadOnly')]
param(
    [Parameter(ParameterSetName='Write')][switch]$Install,
    [Parameter(ParameterSetName='ReadOnly')][switch]$CheckOnly,
    [string]$BackupZip
)
try {
    . "$PSScriptRoot\Common.ps1"
    . "$PSScriptRoot\Backup.ps1"
    . "$PSScriptRoot\Device.ps1"
    Find-AndroidTools
    $Adb = Find-Adb
    Invoke-TabletUpdate -Install:$Install -BackupZip $BackupZip
} catch {
    Write-Host $_.Exception.Message -ForegroundColor Red
    Write-Host '流程已停止。请保留备份并核实当前版本，不要卸载、清除数据或降级。'
    exit 1
}
