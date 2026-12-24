#Requires -Version 5.1
[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot\..\..").Path
$path = Join-Path $root 'tablet-version.txt'
$branch = 'feature/mouselab-v22-local'
if ((git -C $root branch --show-current) -ne $branch) { throw "请在 $branch 预留交付版本。" }
$remote = git -C $root ls-remote --exit-code origin "refs/heads/$branch"
if ($LASTEXITCODE -ne 0 -or !$remote) { throw '不能核对远端版本。' }
git -C $root merge-base --is-ancestor ($remote -split '\s+')[0] HEAD
if ($LASTEXITCODE -ne 0) { throw '请先同步远端提交，禁止并行分配版本。' }
$lock = [IO.File]::Open($path,'Open','ReadWrite','None')
try {
    $reader = New-Object IO.StreamReader($lock)
    $current = [int]$reader.ReadToEnd().Trim()
    $headCode = git -C $root show HEAD:tablet-version.txt 2>$null
    if ($LASTEXITCODE -ne 0) { throw '请先提交当前版本基线。' }
    if ($current -ne [int]$headCode) { throw '已有未提交版本，请先核对，勿重复递增。' }
    $max = [Math]::Max(4,$current)
    $folder = Join-Path $root 'app\build\outputs\tablet'
    if (Test-Path -LiteralPath $folder) {
        foreach ($f in Get-ChildItem -LiteralPath $folder -File -Filter 'MouseLab-v22-*.apk') {
            if ($f.Name -match '^MouseLab-v22-(\d+)\.apk$') { $max = [Math]::Max($max,[int]$Matches[1]) }
        }
    }
    if ($max -ge 2100000000) { throw 'versionCode 超限。' }
    $bytes = [Text.Encoding]::ASCII.GetBytes([string]($max+1) + [char]10)
    $lock.Position = 0
    $lock.Write($bytes,0,$bytes.Length)
    $lock.SetLength($bytes.Length)
    $lock.Flush($true)
    Write-Host "本次交付 versionCode = $($max+1)，请随代码提交 tablet-version.txt。"
} finally { $lock.Dispose() }
