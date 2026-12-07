param([switch]$Purge)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if ($Purge) {
    Write-Host 'Deteniendo contenedores y eliminando volúmenes de datos...'
    docker compose down --volumes
} else {
    Write-Host 'Deteniendo contenedores (los datos se conservan)...'
    docker compose down
}
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Write-Host 'Listo.'
