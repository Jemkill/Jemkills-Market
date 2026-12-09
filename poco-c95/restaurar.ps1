<#
  Recupera apps quitadas con limpiar.ps1.

  Uso, desde la raíz del repositorio:
    powershell -ExecutionPolicy Bypass -File .\poco-c95\restaurar.ps1 com.miui.notes com.miui.weather2
    powershell -ExecutionPolicy Bypass -File .\poco-c95\restaurar.ps1 -Todas
#>
param(
    [Parameter(ValueFromRemainingArguments = $true)][string[]]$Paquetes,
    [switch]$Todas,
    [string]$Adb = ""
)

$carpeta = $PSScriptRoot
$archivoDesinstaladas = Join-Path $carpeta 'registro\desinstaladas.txt'

if ($Adb) { $adbExe = $Adb }
elseif (Get-Command adb -ErrorAction SilentlyContinue) { $adbExe = (Get-Command adb).Source }
elseif (Test-Path (Join-Path $carpeta 'platform-tools\adb.exe')) { $adbExe = Join-Path $carpeta 'platform-tools\adb.exe' }
else { throw "No encuentro adb. Ejecuta antes limpiar.ps1 (lo descarga) o pasa -Adb <ruta>." }

if ($Todas) {
    if (-not (Test-Path $archivoDesinstaladas)) { throw "No existe $archivoDesinstaladas" }
    $Paquetes = Get-Content $archivoDesinstaladas -Encoding UTF8 |
        ForEach-Object { ($_ -split '\|')[0].Trim() } | Where-Object { $_ } | Select-Object -Unique
    $r = Read-Host "Se van a recuperar $($Paquetes.Count) apps. ¿Seguir? (S/N)"
    if ($r -notmatch '^[sS]') { exit }
}
if (-not $Paquetes) { throw "Indica qué paquetes recuperar, o usa -Todas." }

foreach ($p in $Paquetes) {
    $ErrorActionPreference = 'Continue'
    $r = (& $adbExe shell "cmd package install-existing $p" 2>&1 | ForEach-Object { "$_" }) -join ' '
    if ($r -match 'installed for user') {
        Write-Host "  OK     $p" -ForegroundColor Green
    } else {
        Write-Host "  FALLO  $p -> $r  (si era de terceros, instálala desde Play Store)" -ForegroundColor Red
    }
}
