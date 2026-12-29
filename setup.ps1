# Downloads Java, Fabric and the exact mods in mods.lock.json. Safe to run again: it never touches a world or existing settings.
$ErrorActionPreference = 'Stop'; $ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = 'Tls12'
Set-Location -LiteralPath $PSScriptRoot
function Get-Checked($Url, $Path, $Algorithm, $Hash) {
    if ((Test-Path -LiteralPath $Path) -and (Get-FileHash -LiteralPath $Path -Algorithm $Algorithm).Hash -eq $Hash) { return }
    Invoke-WebRequest -Uri $Url -OutFile "$Path.part" -UseBasicParsing
    if ((Get-FileHash -LiteralPath "$Path.part" -Algorithm $Algorithm).Hash -ne $Hash) { Remove-Item -LiteralPath "$Path.part"; throw "Checksum mismatch: $Url" }
    Move-Item -LiteralPath "$Path.part" -Destination $Path -Force
}
New-Item -ItemType Directory -Force runtime, downloads, server\mods, server\config\EasyAuth | Out-Null

if (-not (Test-Path runtime\jdk\bin\java.exe)) {
    'Java...'
    Get-Checked 'https://api.adoptium.net/v3/binary/version/jdk-25.0.5.1%2B2/windows/x64/jdk/hotspot/normal/eclipse' 'downloads\jdk25.zip' SHA256 '849d380ab0a64d9098e7d3a2de28beb73841c3b255c8284f019ccd8748c5eb5b'
    New-Item -ItemType Directory -Force runtime\new | Out-Null
    & "$env:SystemRoot\System32\tar.exe" -xf downloads\jdk25.zip -C runtime\new
    if ($LASTEXITCODE -ne 0) { throw 'Could not unpack Java' }
    Move-Item (Get-ChildItem runtime\new -Directory | Select-Object -First 1).FullName runtime\jdk
    Remove-Item runtime\new
}
'Fabric...'
Get-Checked 'https://meta.fabricmc.net/v2/versions/loader/26.4.1/0.20.1/2.0.1/server/jar' 'server\fabric-server-launch.jar' SHA256 '4915a5af8af1ee618b7a7efc7d8cb9fb123fa1675e5cc77faea2876d362903ed'

$mods = Get-Content mods.lock.json -Raw -Encoding UTF8 | ConvertFrom-Json
"Mods ($($mods.Count))..."
foreach ($m in $mods) { Get-Checked $m.url "server\mods\$($m.file)" SHA512 $m.sha512 }
Copy-Item phone\phone.jar server\mods\phone.jar -Force
$extra = Get-ChildItem server\mods -Filter *.jar | Where-Object { $mods.file -notcontains $_.Name -and $_.Name -ne 'phone.jar' }
if ($extra) { "Not in mods.lock.json, left alone: $($extra.Name -join ', ')" }

if (-not (Test-Path server\server.properties)) { Copy-Item settings\server.properties server\server.properties }
foreach ($f in Get-ChildItem settings\EasyAuth -Filter *.conf) {
    if (-not (Test-Path "server\config\EasyAuth\$($f.Name)")) { Copy-Item $f.FullName server\config\EasyAuth }
}
if (-not (Test-Path server\config\voicechat\voicechat-server.properties)) { New-Item -ItemType Directory -Force server\config\voicechat | Out-Null; Copy-Item settings\voicechat\voicechat-server.properties server\config\voicechat }
if (-not (Test-Path server\whitelist.json)) { Set-Content server\whitelist.json '[]' -Encoding ascii }
'Done. Next: read https://aka.ms/MinecraftEULA and, if you agree, put eula=true in server\eula.txt. Then open start.bat.'
