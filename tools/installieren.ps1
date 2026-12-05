<#
Bringt Spotlight auf einen Stick mit Android TV, Google TV oder Fire OS (Windows).

  powershell -ExecutionPolicy Bypass -File tools\installieren.ps1 spotlight-1.27.0.apk 192.168.178.50

Vorher am Stick die Entwickleroptionen einschalten (Einstellungen -> Info -> siebenmal auf "Build")
und dort das Debugging ueber Netzwerk bzw. USB. adb.exe stammt aus den "Android SDK Platform-Tools"
von developer.android.com und muss im Pfad oder im selben Ordner liegen.
#>
param(
    [Parameter(Mandatory = $true)][string]$Apk,
    [Parameter(Mandatory = $true)][string]$Ip,
    [string]$Paket = "de.uekala.bildfenster",
    [int]$Port = 8765
)
# Meldungen von adb auf der Fehlerausgabe sollen das Skript nicht abbrechen
$ErrorActionPreference = "Continue"

$adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
if (-not $adb -and (Test-Path "$PSScriptRoot\adb.exe")) { $adb = "$PSScriptRoot\adb.exe" }
if (-not $adb) { Write-Host "adb fehlt. Die Android SDK Platform-Tools laden und entpacken."; exit 1 }
if (-not (Test-Path $Apk)) { Write-Host "Datei nicht gefunden: $Apk"; exit 1 }

$geraet = "${Ip}:5555"
Write-Host "== Verbinde mit $Ip - am Fernseher die Frage 'Debugging zulassen?' mit 'Immer zulassen' bestaetigen"
& $adb connect $geraet
$verbunden = $false
foreach ($i in 1..30) {
    $zustand = (& $adb -s $geraet get-state 2>&1 | Out-String).Trim()
    if ($zustand -eq "device") { $verbunden = $true; break }
    Start-Sleep -Seconds 2
}
if (-not $verbunden) { Write-Host "Kein Geraet verbunden. IP-Adresse und Debugging am Stick pruefen."; exit 1 }

Write-Host "== Installiere $(Split-Path $Apk -Leaf)"
& $adb -s $geraet install -r $Apk
if ($LASTEXITCODE -ne 0) { exit 1 }

Write-Host "== Erlaube das Anzeigen ueber anderen Apps"
& $adb -s $geraet shell appops set $Paket SYSTEM_ALERT_WINDOW allow

Write-Host "== Erlaube Ambilight das Mitlesen des Bildes, ohne jedes Mal zu fragen"
& $adb -s $geraet shell appops set $Paket PROJECT_MEDIA allow
if ($LASTEXITCODE -ne 0) { Write-Host "   (geht auf diesem Geraet nicht - dann fragt der Fernseher beim Start von Ambilight)" }

Write-Host "== Erlaube Spotlight, eigene Updates zu installieren"
& $adb -s $geraet shell appops set $Paket REQUEST_INSTALL_PACKAGES allow

Write-Host "== Erlaube Spotlight zu sehen, ob die Jellyfin-App vorne laeuft (Dezent)"
& $adb -s $geraet shell appops set $Paket GET_USAGE_STATS allow

Write-Host "== Oeffne Spotlight - dabei startet die Steuerung"
& $adb -s $geraet shell am start -W -n "$Paket/de.uekala.spotlight.MainActivity" | Out-Null

$diagnose = $null
foreach ($i in 1..30) {
    try { $diagnose = Invoke-RestMethod -Uri "http://${Ip}:$Port/diagnose" -TimeoutSec 5; break } catch { Start-Sleep -Seconds 1 }
}
if (-not $diagnose) {
    Write-Host "Die Steuerung antwortet nicht. Ist in der App ein Token gesetzt, ist das normal - sonst dieses Protokoll ansehen:"
    & $adb -s $geraet logcat -d -s Spotlight AndroidRuntime | Select-Object -Last 40
    exit 1
}

Write-Host ""
Write-Host "Fertig. Diagnose des Geraets:"
$diagnose | Format-List
Write-Host "Jetzt am Handy oder PC oeffnen: http://${Ip}:$Port/"
