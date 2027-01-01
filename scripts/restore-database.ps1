param(
    [Parameter(Mandatory = $true)]
    [string]$BackupFile,

    [Parameter(Mandatory = $true)]
    [string]$TargetDatabase,

    [string]$ContainerName = "artcenter-postgres",
    [string]$DatabaseUser = "artcenter",
    [string]$SourceDatabase = "artcenter"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path -LiteralPath $BackupFile -PathType Leaf)) {
    throw "Backup file does not exist."
}

if ($TargetDatabase -notmatch '^artcenter_recovery_[a-zA-Z0-9_]+$') {
    throw "Target must start with artcenter_recovery_."
}

if ($TargetDatabase -eq $SourceDatabase) {
    throw "Cannot restore over the source database."
}

docker inspect $ContainerName *> $null
if ($LASTEXITCODE -ne 0) {
    throw "PostgreSQL container not found."
}

docker exec $ContainerName pg_isready -U $DatabaseUser -d $SourceDatabase
if ($LASTEXITCODE -ne 0) {
    throw "PostgreSQL is not ready."
}

$ExistingDatabase = docker exec $ContainerName psql `
    -U $DatabaseUser `
    -d $SourceDatabase `
    -tAc "SELECT 1 FROM pg_database WHERE datname = '$TargetDatabase'"

if ($LASTEXITCODE -ne 0) {
    throw "Could not check target database."
}

if (($ExistingDatabase | Out-String).Trim() -eq "1") {
    throw "Target database already exists. Choose another name."
}

$ResolvedBackup = (Resolve-Path -LiteralPath $BackupFile).Path
$FileName = [System.IO.Path]::GetFileName($ResolvedBackup)
$ContainerBackupPath = "/tmp/$FileName"

Write-Host "Backup: $ResolvedBackup"
Write-Host "Target: $TargetDatabase"

$Confirmation = Read-Host "Type RESTORE to continue"

if ($Confirmation -cne "RESTORE") {
    throw "Restore cancelled."
}

docker cp $ResolvedBackup "${ContainerName}:$ContainerBackupPath"
if ($LASTEXITCODE -ne 0) {
    throw "Could not copy backup into container."
}

try {
    docker exec $ContainerName createdb -U $DatabaseUser $TargetDatabase

    if ($LASTEXITCODE -ne 0) {
        throw "Could not create recovery database."
    }

    docker exec $ContainerName pg_restore `
        --exit-on-error `
        --no-owner `
        --no-privileges `
        -U $DatabaseUser `
        -d $TargetDatabase `
        $ContainerBackupPath

    if ($LASTEXITCODE -ne 0) {
        throw "Database restore failed. Inspect the recovery database."
    }

    Write-Host ""
    Write-Host "Restore completed successfully."
    Write-Host "Recovery database: $TargetDatabase"
}
finally {
    docker exec $ContainerName rm -f $ContainerBackupPath
}
