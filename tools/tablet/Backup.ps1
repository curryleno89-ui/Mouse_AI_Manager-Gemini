# Only read a user-selected, recent full ZIP. Nothing is extracted to disk.
function Assert-TabletBackup([string]$Path) {
    $file = Get-Item -LiteralPath $Path -ErrorAction Stop
    if ($file.Length -gt (2GB + 128MB) -or $file.Extension -ine '.zip' -or $file.FullName.StartsWith($Root + '\',[StringComparison]::OrdinalIgnoreCase)) {
        throw '请选择项目目录之外的完整备份 ZIP。'
    }
    $schemaPath = Join-Path $Root 'app\schemas\com.example.data.MouseLabDatabase\9.json'
    $schema = ([IO.File]::ReadAllText($schemaPath) | ConvertFrom-Json).database
    if ($schema.entities.Count -ne 21 -or $schema.identityHash -ne 'ebab454d2ce88a16bbb91122b2e56658') { throw '需要重新核对 v9 基线。' }
    $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
    try {
        $manifest = $zip.GetEntry('manifest.json')
        if (!$manifest -or $manifest.Length -gt 144MB -or $zip.Entries.Count -gt 20000) { throw '备份清单无效。' }
        $reader = New-Object IO.StreamReader($manifest.Open(),[Text.Encoding]::UTF8)
        try {
            $json = $reader.ReadToEnd()
            if ($json.Length -gt 48MB) { throw '清单过大。' }
            if ($PSVersionTable.PSEdition -eq 'Desktop') {
                Add-Type -AssemblyName System.Web.Extensions
                $parser = New-Object System.Web.Script.Serialization.JavaScriptSerializer
                $parser.MaxJsonLength = 48MB
                $data = $parser.DeserializeObject($json)
            } else { $data = ConvertFrom-Json -InputObject $json -AsHashtable }
        } finally { $reader.Dispose() }
        if ($data.format -cne 'mouselab-backup-zip-v3' -or $data.schemaVersion -ne 9) { throw '备份格式不符。' }
        $date = [DateTime]::ParseExact($data.exportedAt,'yyyy-MM-dd HH:mm:ss',[Globalization.CultureInfo]::InvariantCulture)
        if ($date -lt (Get-Date).AddHours(-24) -or $date -gt (Get-Date).AddMinutes(10)) { throw '请重新导出最近 24 小时的备份并检查设备时间。' }
        $tables = $data.tables
        if ($tables.Count -ne 21) { throw '数据表不全。' }
        foreach ($entity in $schema.entities) {
            $rows = $tables[$entity.tableName]
            if ($rows -isnot [array]) { throw '缺少完整数据表。' }
            foreach ($row in $rows) {
                if ($row.PSBase.Count -ne $entity.fields.Count) { throw '备份字段不完整。' }
                foreach ($field in $entity.fields) {
                    if (!$row.ContainsKey($field.columnName)) { throw '备份字段不符。' }
                }
            }
        }
        if ($tables.system_settings.Length -ne 1 -or $tables.system_settings[0].id -ne 1 -or $tables.system_settings[0].nextMouseSeq -lt 1) { throw '配置或流水号缺失。' }
        $names = New-Object 'Collections.Generic.HashSet[string]'
        $total = 0L
        foreach ($row in $tables.pcr_gel_images) {
            if ([string]::IsNullOrWhiteSpace($row.imagePath)) { continue }
            if ($row.imagePath -cne 'attachment') { throw '附件引用错误。' }
            $item = $data.attachments[$row.id]
            if (!$item -or $item.entry -cnotmatch '^images/[0-9]+\.bin$' -or !$names.Add($item.entry)) { throw '附件清单错误。' }
            $image = $zip.GetEntry($item.entry)
            if (!$image -or $image.Length -ne $item.size -or $image.Length -lt 1 -or $image.Length -gt 256MB) { throw '附件长度错误。' }
            $total += $image.Length
            if ($total -gt 2GB) { throw '附件超限。' }
            $stream = $image.Open()
            try {
                if ((Get-FileHash -InputStream $stream -Algorithm SHA256).Hash -ne $item.sha256) { throw '附件校验失败。' }
            } finally { $stream.Dispose() }
        }
        if ($zip.Entries.Count -ne $names.Count+1 -or $data.attachments.PSBase.Count -ne $names.Count) { throw 'ZIP 附件集合不一致。' }
        Write-Host "完整 ZIP 结构与附件校验通过，导出时间 $($data.exportedAt)。"
    } catch {
        throw '备份检查失败。请从本台平板的正式应用重新导出 24 小时内的完整 v9 ZIP，保存在项目目录外。'
    } finally { $zip.Dispose() }
}
