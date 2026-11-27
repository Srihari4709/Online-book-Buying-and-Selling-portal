# ExamNest Portable Startup Script
$ErrorActionPreference = "Continue"

$projectDir = $PSScriptRoot
Set-Location $projectDir

Write-Host "=====================================================" -ForegroundColor Cyan
Write-Host "             ExamNest Marketplace Starter            " -ForegroundColor Green
Write-Host "=====================================================" -ForegroundColor Cyan

# 1. Locate Java
$javaCmd = "java"
if (!(Get-Command java -ErrorAction SilentlyContinue)) {
    if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
        $javaCmd = "$env:JAVA_HOME\bin\java.exe"
    } elseif (Test-Path "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.8-hotspot\bin\java.exe") {
        $javaCmd = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.8-hotspot\bin\java.exe"
    } else {
        $jdkPath = Get-ChildItem "C:\Program Files\Java", "C:\Program Files\Eclipse Adoptium" -Filter "java.exe" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
        if ($jdkPath) {
            $javaCmd = $jdkPath
        } else {
            Write-Host "ERROR: Java 17+ not found. Please install JDK 17 or set JAVA_HOME." -ForegroundColor Red
            Pause
            Exit 1
        }
    }
}
Write-Host "[OK] Using Java: $javaCmd" -ForegroundColor Gray

# 2. Check Database Settings & Port
$dbPort = 3306
if ($env:DB_PORT) {
    $dbPort = $env:DB_PORT
} else {
    # Check if 3306 is reachable
    $test3306 = Test-NetConnection -ComputerName 127.0.0.1 -Port 3306 -InformationLevel Quiet -WarningAction SilentlyContinue
    if (!$test3306) {
        # Check if 3307 is reachable
        $test3307 = Test-NetConnection -ComputerName 127.0.0.1 -Port 3307 -InformationLevel Quiet -WarningAction SilentlyContinue
        if ($test3307) {
            $dbPort = 3307
        } else {
            # Try to start local mysqld if found
            $mysqldPath = "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqld.exe"
            $dataDir = "$projectDir\..\mysql-data"
            if ((Test-Path $mysqldPath) -and (Test-Path $dataDir)) {
                Write-Host "[INFO] Starting local MySQL server on port 3307..." -ForegroundColor Yellow
                Start-Process -FilePath $mysqldPath -ArgumentList "--datadir=`"$dataDir`"", "--port=3307", "--mysqlx=0", "--log-error=`"$dataDir\mysqld.err`"" -WindowStyle Hidden
                Start-Sleep -Seconds 3
                $dbPort = 3307
            }
        }
    }
}

if (!$env:DB_URL) {
    $env:DB_URL = "jdbc:mysql://localhost:$dbPort/examnest?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
}
if (!$env:DB_USERNAME) { $env:DB_USERNAME = "examnest_user" }
if (!$env:DB_PASSWORD) { $env:DB_PASSWORD = "pass" }

Write-Host "[OK] Target Database: $env:DB_URL" -ForegroundColor Gray
Write-Host "[OK] Database User: $env:DB_USERNAME" -ForegroundColor Gray

# 3. Launch Application
$jarPath = "$projectDir\target\examnest-1.0.0.jar"
Write-Host "`nStarting ExamNest Web Server at http://localhost:8080 ..." -ForegroundColor Green
Write-Host "Press Ctrl+C to stop the server.`n" -ForegroundColor Gray

if (Test-Path $jarPath) {
    & $javaCmd -jar $jarPath
} elseif (Test-Path "$projectDir\mvnw.cmd") {
    & "$projectDir\mvnw.cmd" spring-boot:run
} else {
    mvn spring-boot:run
}
