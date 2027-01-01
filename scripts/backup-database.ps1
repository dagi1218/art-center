param(
    [string]$ContainerName = "artcenter-postgres",
    [string]$DatabaseName = "artcenter",
    [string]$DatabaseUser = "artcenter"
)

$ErrorActionPreference = "Stop"

$RootDirectory = Split-Path $PSScriptRoot -Parent
$BackupDirectory = Join-Path $RootDirectory "backups"

New-Item -ItemType Directory -Force $BackupDirectory | Out-Null

$Timestamp = (Get-Date).ToUniversalTime().ToString("yyyyMMdd_HHmmss")
$FileName = "artcenter_${DatabaseName}_${Timestamp}.dump"
$ContainerBackupPath = "/tmp/$FileName"
$HostBackupPath = Join-Path $BackupDirectory $FileName

Write-Host "Checking PostgreSQL container..."

docker inspect $ContainerName *> $null
if ($LASTEXITCODE -ne 0) {
    throw "PostgreSQL container not found."
}

docker exec $ContainerName pg_isready -U $DatabaseUser -d $DatabaseName
if ($LASTEXITCODE -ne 0) {
    throw "PostgreSQL is not ready."
}

Write-Host "Creating database backup..."

docker exec $ContainerName pg_dump `
    -U $DatabaseUser `
    -d $DatabaseName `
    -Fc `
    -f $ContainerBackupPath

if ($LASTEXITCODE -ne 0) {
    throw "Database backup failed."
}

docker cp "${ContainerName}:$ContainerBackupPath" $HostBackupPath
if ($LASTEXITCODE -ne 0) {
    throw "Could not copy backup to host."
}

docker exec $ContainerName rm -f $ContainerBackupPath

$Backup = Get-Item $HostBackupPath

if ($Backup.Length -eq 0) {
    Remove-Item $HostBackupPath -Force
    throw "Backup file is empty."
}

Write-Host ""
Write-Host "Backup completed successfully."
Write-Host "Location: $($Backup.FullName)"
Write-Host "Size: $($Backup.Length) bytes"
