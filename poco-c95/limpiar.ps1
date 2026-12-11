<#
  Quita el bloatware del POCO C95 Pro por ADB (sin root, se puede deshacer).

  Uso, desde la raíz del repositorio:
    powershell -ExecutionPolicy Bypass -File .\poco-c95\limpiar.ps1
  Opciones:
    -Adb <ruta>   ruta a adb.exe si no está en el PATH (si no lo encuentra, ofrece descargarlo)
    -Simular      enseña lo que haría sin quitar nada
    -SinPreguntas no pregunta nada (para que lo lance Claude): descarga adb si falta, quita toda la lista
                  de bloatware.txt y, de las apps de terceros, SOLO las que se pasen en -Terceros
    -Terceros     paquetes de terceros a quitar con -SinPreguntas, separados por comas:
                  -Terceros "com.facebook.katana,com.block.juggle"

  Se puede ejecutar varias veces: solo quita lo que siga instalado.
#>
param(
    [string]$Adb = "",
    [switch]$Simular,
    [switch]$SinPreguntas,
    [string[]]$Terceros = @()
)
# Con -File, "a,b" llega como un solo texto: se separa aquí.
$tercerosElegidos = @($Terceros | ForEach-Object { $_ -split '[,;\s]+' } | Where-Object { $_ })

$ErrorActionPreference = 'Stop'
$carpeta  = $PSScriptRoot
$registro = Join-Path $carpeta 'registro'
$fecha    = Get-Date -Format 'yyyy-MM-dd_HHmm'
$archivoDesinstaladas = Join-Path $registro 'desinstaladas.txt'

# Paquetes que nunca se quitan, aunque estén en la lista o sean de terceros.
$protegidos = @(
    '^android$', '^com\.miui\.home$', '^com\.mi\.android\.globallauncher$', 'systemui',
    '^com\.miui\.securitycenter$', 'packageinstaller', '^com\.android\.thememanager$',
    '^com\.xiaomi\.account$', '^com\.miui\.cloudservice', '^com\.xiaomi\.finddevice$',
    '^com\.xiaomi\.joyose$', '^com\.xiaomi\.discover$', '^com\.xiaomi\.xmsf$',
    '^com\.miui\.powerkeeper$', '^com\.lbe\.security\.miui$', '^com\.miui\.core', '^com\.miui\.rom$',
    '^com\.miui\.guardprovider$', '^com\.android\.vending$', '^com\.google\.android\.gms',
    '^com\.google\.android\.gsf', '^com\.google\.android\.webview$', 'trichromelibrary',
    '^com\.android\.chrome$', '^com\.android\.phone$', '^com\.android\.providers\.',
    '^com\.android\.provision$', 'setupwizard', 'permissioncontroller', '^com\.android\.camera$',
    '^com\.qualcomm\.', '^com\.mediatek\.', '^com\.unisoc\.', '^com\.sprd\.',
    'launcher', 'settings', 'keyboard', 'inputmethod', '\.ims',
    '^com\.catapult\.', '^com\.atajosbotones\.'
)

function Show-Titulo([string]$texto) {
    Write-Host ""
    Write-Host "== $texto ==" -ForegroundColor Cyan
}

function Test-Protegido([string]$paquete) {
    foreach ($p in $protegidos) { if ($paquete -match $p) { return $true } }
    return $false
}

function Confirm-Usuario([string]$pregunta) {
    if ($SinPreguntas) { return $true }
    return ((Read-Host $pregunta) -match '^[sS]')
}

function Find-Adb {
    if ($Adb) {
        if (Test-Path $Adb) { return (Resolve-Path $Adb).Path }
        throw "No existe $Adb"
    }
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $local = Join-Path $carpeta 'platform-tools\adb.exe'
    if (Test-Path $local) { return $local }

    Write-Host "No encuentro adb. Puedo descargar las SDK Platform-Tools oficiales de Google (zip de unos MB)"
    Write-Host "desde dl.google.com y descomprimirlas en $carpeta\platform-tools."
    if (-not (Confirm-Usuario "¿Descargarlas? (S/N)")) { throw "Sin adb no se puede seguir." }
    $zip = Join-Path $env:TEMP 'platform-tools-latest-windows.zip'
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    Invoke-WebRequest -UseBasicParsing 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip
    Expand-Archive $zip -DestinationPath $carpeta -Force
    Remove-Item $zip
    return $local
}

function Invoke-Adb {
    # adb escribe algunos mensajes por stderr: que no corten el script.
    $ErrorActionPreference = 'Continue'
    $salida = & $script:adbExe @args 2>&1 | ForEach-Object { "$_" }
    return (($salida -join "`n").Trim())
}

function Get-Paquetes([string]$filtro) {
    (Invoke-Adb 'shell' "pm list packages $filtro") -split "`n" |
        ForEach-Object { ($_.Trim() -replace '^package:', '') } |
        Where-Object { $_ -match '^[\w\.]+$' } |
        Sort-Object
}

function Remove-Paquete([string]$paquete, [string]$nota) {
    if ($Simular) {
        Write-Host "  (simulado) $paquete" -ForegroundColor DarkGray
        return $true
    }
    $r = Invoke-Adb 'shell' "pm uninstall --user 0 $paquete"
    if ($r -match 'Success') {
        Write-Host "  OK     $paquete" -ForegroundColor Green
        Add-Content -Path $archivoDesinstaladas -Encoding UTF8 -Value "$paquete | $fecha | $nota"
        return $true
    }
    Write-Host "  FALLO  $paquete -> $r" -ForegroundColor Red
    return $false
}

# ---------------------------------------------------------------- 1. ADB y móvil
Show-Titulo "Comprobando ADB y el móvil"
$script:adbExe = Find-Adb
Write-Host "adb: $script:adbExe"

while ($true) {
    $lineas = (Invoke-Adb 'devices') -split "`n" | Select-Object -Skip 1 | Where-Object { $_.Trim() }
    $listos = @($lineas | Where-Object { $_ -match "\tdevice$" })
    if ($listos.Count -eq 1) { break }
    if ($listos.Count -gt 1) { throw "Hay varios dispositivos conectados. Deja solo el POCO." }
    if ($lineas -match 'unauthorized') {
        Write-Host "El móvil no ha autorizado este PC: acepta el aviso en la pantalla (marca «Permitir siempre»)." -ForegroundColor Yellow
    } else {
        Write-Host "No veo el móvil. Revisa el cable y que «Depuración USB» esté activada." -ForegroundColor Yellow
    }
    if ($SinPreguntas) { Write-Host "ESTADO: SIN_MOVIL"; exit 2 }
    Read-Host "Pulsa Intro para volver a comprobar (Ctrl+C para salir)" | Out-Null
}

$modelo = Invoke-Adb 'shell' 'getprop ro.product.marketname'
if (-not $modelo) { $modelo = Invoke-Adb 'shell' 'getprop ro.product.model' }
$android = Invoke-Adb 'shell' 'getprop ro.build.version.release'
$hyperos = Invoke-Adb 'shell' 'getprop ro.mi.os.version.name'
Write-Host "Móvil: $modelo · Android $android · HyperOS $hyperos"
if ($modelo -notmatch 'POCO|Redmi|Xiaomi') {
    if ($SinPreguntas) { Write-Host "AVISO: esto no parece un POCO." -ForegroundColor Yellow }
    elseif (-not (Confirm-Usuario "Esto no parece un POCO. ¿Seguir igualmente? (S/N)")) { exit }
}

# ---------------------------------------------------------------- 2. Copia de la lista de apps
Show-Titulo "Guardando la lista de apps antes de tocar nada"
New-Item -ItemType Directory -Force $registro | Out-Null
$sistema  = @(Get-Paquetes '-s')
$terceros = @(Get-Paquetes '-3')
$sistema  | Set-Content -Encoding UTF8 (Join-Path $registro "apps-sistema-$fecha.txt")
$terceros | Set-Content -Encoding UTF8 (Join-Path $registro "apps-terceros-$fecha.txt")
Write-Host "$($sistema.Count) apps del sistema y $($terceros.Count) de terceros guardadas en $registro"
$instaladas = @{}
foreach ($p in $sistema + $terceros) { $instaladas[$p] = $true }

# ---------------------------------------------------------------- 3. Lista de bloatware
Show-Titulo "Bloatware de la lista (bloatware.txt)"
$lista = @()
foreach ($linea in Get-Content (Join-Path $carpeta 'bloatware.txt') -Encoding UTF8) {
    $l = $linea.Trim()
    if (-not $l -or $l.StartsWith('#')) { continue }
    $partes = $l -split '\|', 2
    $nota = ''
    if ($partes.Count -gt 1) { $nota = $partes[1].Trim() }
    $lista += [pscustomobject]@{ Paquete = $partes[0].Trim(); Nota = $nota }
}

$aQuitar = @($lista | Where-Object { $instaladas.ContainsKey($_.Paquete) -and -not (Test-Protegido $_.Paquete) })
if ($aQuitar.Count -eq 0) {
    Write-Host "No queda nada de la lista en el móvil."
} else {
    $aQuitar | ForEach-Object { Write-Host ("  {0,-45} {1}" -f $_.Paquete, $_.Nota) }
    if (Confirm-Usuario "¿Quitar estas $($aQuitar.Count) apps? (S/N)") {
        foreach ($a in $aQuitar) { Remove-Paquete $a.Paquete $a.Nota | Out-Null }
    }
}

# ---------------------------------------------------------------- 4. Apps de terceros de fábrica
Show-Titulo "Apps de terceros que venían instaladas"
$enLista = @{}
foreach ($a in $lista) { $enLista[$a.Paquete] = $true }
$extra = @($terceros | Where-Object { -not $enLista.ContainsKey($_) -and -not (Test-Protegido $_) })
if ($extra.Count -eq 0) {
    Write-Host "No hay más apps de terceros."
} else {
    Write-Host "Aquí salen las de fábrica y también las que se hayan copiado del móvil anterior."
    $extra | ForEach-Object { Write-Host "  $_" }
}
$notaTerceros = 'terceros (recuperar desde Play Store)'
if ($SinPreguntas) {
    foreach ($p in $tercerosElegidos) {
        if ($extra -contains $p) { Remove-Paquete $p $notaTerceros | Out-Null }
        else { Write-Host "  IGNORADA $p (no es una app de terceros instalada o está protegida)" -ForegroundColor Yellow }
    }
    if ($extra.Count -gt 0 -and $tercerosElegidos.Count -eq 0) { Write-Host "  (no se ha quitado ninguna: no se ha pasado -Terceros)" }
} elseif ($extra.Count -gt 0) {
    $r = Read-Host "¿Quitar estas $($extra.Count)? (T = todas / E = elegir una a una / N = ninguna)"
    if ($r -match '^[tT]') {
        foreach ($p in $extra) { Remove-Paquete $p $notaTerceros | Out-Null }
    } elseif ($r -match '^[eE]') {
        foreach ($p in $extra) {
            $s = Read-Host "  ¿Quitar $p? (S/N)"
            if ($s -match '^[sS]') { Remove-Paquete $p $notaTerceros | Out-Null }
        }
    }
}

# ---------------------------------------------------------------- 5. Final
Show-Titulo "Hecho"
if ($Simular) {
    Write-Host "Era una simulación: no se ha quitado nada."
} else {
    Write-Host "Lo quitado está apuntado en $archivoDesinstaladas"
    Write-Host "Para recuperar algo:  powershell -ExecutionPolicy Bypass -File .\poco-c95\restaurar.ps1 paquete"
    Write-Host "Reinicia el móvil y comprueba llamadas, datos, cámara y pantalla de inicio."
    Write-Host "Después de iniciar sesión en Google, vuelve a ejecutar este script: Play Store a veces instala apps recomendadas."
}
