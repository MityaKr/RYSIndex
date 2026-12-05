param([string]$names = '*', [switch]$nobuild)
# Builds HTML (python build.py) and shoots PNG 1280x800 with headless Edge. No windows are opened.
# -names: masks separated by commas (01_*,05*). -nobuild: keep HTML as is. The sheet 00_sheet is shot larger.
$src = Split-Path -Parent $MyInvocation.MyCommand.Path
$out = Split-Path -Parent $src
$edge = 'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
$env:PYTHONIOENCODING = 'utf-8'
if (-not $nobuild) { Push-Location $src; python build.py | Out-Host; Pop-Location }
$url = 'file:///' + ($src -replace '\\', '/')
$n = 0
foreach ($mask in ($names -split ',')) {
    # the sheet is built from the other PNG files, so it goes last
    foreach ($b in (Get-ChildItem $src -Filter "$mask.html" | ForEach-Object { $_.BaseName } | Sort-Object { $_ -eq '00_sheet' }, { $_ })) {
        $size = '1280,800'
        if ($b -eq '00_sheet') { $size = '2000,1730' }
        & $edge --headless=new --disable-gpu --hide-scrollbars "--window-size=$size" --virtual-time-budget=4000 "--screenshot=$out\$b.png" "$url/$b.html" 2>$null | Out-Null
        $n++
    }
}
Start-Sleep -Milliseconds 500
"shot: $n"
