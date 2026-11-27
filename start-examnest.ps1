# ExamNest Startup Script
$ErrorActionPreference = "Continue"

$workspaceDir = "c:\Users\Admin\Downloads\AG projects"
$projectDir = "$workspaceDir\ExamNest-Java-MySQL-ready"
$dataDir = "$workspaceDir\mysql-data"
$mysqld = "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqld.exe"
$java = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.8-hotspot\bin\java.exe"
$jar = "$projectDir\target\examnest-1.0.0.jar"
$mysqlErr = "$dataDir\mysqld.err"

Write-Host "=============================================" -ForegroundColor Cyan
Write-Host "           Starting ExamNest Platform        " -ForegroundColor Green
Write-Host "=============================================" -ForegroundColor Cyan

# 1. Start MySQL on port 3307 if not already listening
$mysqlRunning = Get-Process mysqld -ErrorAction SilentlyContinue
if (!$mysqlRunning) {
    Write-Host "[1/2] Starting MySQL Server (port 3307)..." -ForegroundColor Yellow
    Start-Process -FilePath $mysqld -ArgumentList "--datadir=`"$dataDir`"", "--port=3307", "--mysqlx=0", "--log-error=`"$mysqlErr`"" -WindowStyle Hidden
    Start-Sleep -Seconds 3
} else {
    Write-Host "[1/2] MySQL Server is already running." -ForegroundColor Green
}

# 2. Start Spring Boot Application
Write-Host "[2/2] Starting ExamNest Web Application (port 8080)..." -ForegroundColor Yellow
$env:DB_URL = "jdbc:mysql://localhost:3307/examnest?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USERNAME = "examnest_user"
$env:DB_PASSWORD = "pass"

& $java -jar $jar
