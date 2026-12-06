<#
.SYNOPSIS
    Helper script for building/testing pickle-callback and controlling the Docker Android Emulator.

.EXAMPLE
    .\scripts\emu.ps1 up
    .\scripts\emu.ps1 status
    .\scripts\emu.ps1 build
    .\scripts\emu.ps1 install
    .\scripts\emu.ps1 missed-call -Phone 01012345678
    .\scripts\emu.ps1 adb shell dumpsys package com.picklecallback
    .\scripts\emu.ps1 down
#>
param(
    [Parameter(Position = 0, Mandatory = $true)]
    [ValidateSet("up", "down", "status", "logs", "build", "test", "install", "missed-call", "adb")]
    [string]$Command,

    [string]$Phone = "01012345678",

    [int]$RingSeconds = 4,

    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$ExtraArgs
)

$ErrorActionPreference = "Stop"

switch ($Command) {
    "up" {
        docker compose up -d --build emulator
        Write-Host "`nEmulator starting in background."
        Write-Host "  - Web UI (noVNC): http://localhost:6080/vnc.html?autoconnect=true"
        Write-Host "  - Check boot    : .\scripts\emu.ps1 status"
    }
    "down" {
        docker compose stop emulator
    }
    "status" {
        docker compose ps emulator
        docker exec pickle-emulator adb -s emulator-5556 devices -l
        $boot = docker exec pickle-emulator adb -s emulator-5556 shell getprop sys.boot_completed 2>$null
        $bootStr = if ($boot) { "$boot".Trim() } else { "0 (booting...)" }
        Write-Host "sys.boot_completed = $bootStr"
    }
    "logs" {
        docker compose logs -f emulator
    }
    "build" {
        docker compose run --rm builder bash -lc "sed -i 's/\r$//' gradlew && chmod +x gradlew && ./gradlew assembleDebug"
    }
    "test" {
        docker compose run --rm builder bash -lc "sed -i 's/\r$//' gradlew && chmod +x gradlew && ./gradlew testDebugUnitTest"
    }
    "install" {
        $apkPath = "/workspace/app/build/outputs/apk/debug/app-debug.apk"
        docker exec pickle-emulator bash -lc "test -f $apkPath"
        if ($LASTEXITCODE -ne 0) {
            Write-Host "APK not found; building debug APK first..."
            & $PSCommandPath build
        }
        docker exec pickle-emulator adb -s emulator-5556 install -r -g $apkPath
        docker exec pickle-emulator adb -s emulator-5556 shell dumpsys deviceidle whitelist +com.picklecallback
        docker exec pickle-emulator adb -s emulator-5556 shell am start -n com.picklecallback/.MainActivity
    }
    "missed-call" {
        Write-Host "Simulating incoming GSM call from $Phone for $RingSeconds sec..."
        docker exec pickle-emulator adb -s emulator-5556 emu gsm call $Phone
        Start-Sleep -Seconds $RingSeconds
        docker exec pickle-emulator adb -s emulator-5556 emu gsm cancel $Phone
        Write-Host "Missed call triggered ($Phone)."
    }
    "adb" {
        docker exec pickle-emulator adb -s emulator-5556 @ExtraArgs
    }
}
