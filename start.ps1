param([switch]$NoBrowser)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$HealthTimeout = if ($env:HEALTH_TIMEOUT) { [int]$env:HEALTH_TIMEOUT } else { 240 }

function Info($m) { Write-Host "==> $m" -ForegroundColor Cyan }
function Ok($m)   { Write-Host "[ok] $m" -ForegroundColor Green }
function Warn($m) { Write-Host "[aviso] $m" -ForegroundColor Yellow }
function Fail($m) { Write-Host "[error] $m" -ForegroundColor Red; exit 1 }

function Test-Docker {
    Info 'Verificando Docker'
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        Fail 'Docker no está instalado. Instálalo desde https://docs.docker.com/get-docker/'
    }
    docker info *> $null
    if ($LASTEXITCODE -ne 0) { Fail 'El daemon de Docker no responde. Abre Docker Desktop e inténtalo de nuevo.' }
    docker compose version *> $null
    if ($LASTEXITCODE -ne 0) { Fail 'Falta Docker Compose v2. Actualiza Docker Desktop: https://docs.docker.com/compose/install/' }
    Ok 'Docker y Compose disponibles'
}

function Import-DotEnv {
    if (-not (Test-Path .env)) { return }
    Info 'Cargando variables de .env'
    foreach ($line in Get-Content .env) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$') {
            [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim('"', "'"), 'Process')
        }
    }
}

function Test-PortInUse([int]$Port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $client.Connect('127.0.0.1', $Port)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

$script:Chosen = @()

function Resolve-Port([string]$Var, [int]$Default) {
    $current = [Environment]::GetEnvironmentVariable($Var, 'Process')
    $wanted = if ($current) { [int]$current } else { $Default }
    $port = $wanted
    while ((Test-PortInUse $port) -or ($script:Chosen -contains $port)) {
        $port++
        if ($port -gt 65535) { Fail "No se encontró un puerto libre para $Var" }
    }
    $script:Chosen += $port
    if ($port -ne $wanted) { Warn "${Var}: el puerto $wanted está ocupado, se usará $port" }
    else { Ok "${Var}: puerto $port libre" }
    [Environment]::SetEnvironmentVariable($Var, "$port", 'Process')
}

function Wait-Health {
    $url = "http://localhost:$($env:APP_PORT)/actuator/health"
    $start = Get-Date
    Info "Esperando a que la aplicación esté lista (máx. ${HealthTimeout}s)"
    while ($true) {
        try {
            $r = Invoke-RestMethod -Uri $url -TimeoutSec 3
            if ($r.status -eq 'UP') { Write-Host ''; Ok 'Aplicación saludable'; return }
        } catch { }
        if (((Get-Date) - $start).TotalSeconds -ge $HealthTimeout) {
            Write-Host ''
            Write-Host '[error] La aplicación no respondió a tiempo. Últimos logs:' -ForegroundColor Red
            docker compose logs --tail=80 app
            exit 1
        }
        Write-Host -NoNewline '.'
        Start-Sleep -Seconds 1
    }
}

function Get-Or($name, $default) {
    $v = [Environment]::GetEnvironmentVariable($name, 'Process')
    if ($v) { $v } else { $default }
}

Test-Docker
Import-DotEnv

Info 'Verificando puertos del host'
Resolve-Port 'APP_PORT' 8080
Resolve-Port 'MONGO_PORT' 27017
Resolve-Port 'REDIS_PORT' 6379
Resolve-Port 'MONGO_EXPRESS_PORT' 8081
Resolve-Port 'REDISINSIGHT_PORT' 5540

Info 'Construyendo y levantando contenedores'
docker compose up -d --build
if ($LASTEXITCODE -ne 0) { Fail 'docker compose up falló' }

Wait-Health

$base = "http://localhost:$($env:APP_PORT)"
$adminUser = Get-Or 'ADMIN_USERNAME' 'admin'
$adminPass = Get-Or 'ADMIN_PASSWORD' 'admin12345'
$meUser = Get-Or 'MONGO_EXPRESS_USER' 'admin'
$mePass = Get-Or 'MONGO_EXPRESS_PASSWORD' 'admin12345'
$adminAccess = if ((Get-Or 'ADMIN_AUTH_ENABLED' 'false') -eq 'true') { "usuario: $adminUser / clave: $adminPass" } else { 'acceso abierto' }
$meAccess = if ((Get-Or 'MONGO_EXPRESS_BASICAUTH' 'false') -eq 'true') { "usuario: $meUser / clave: $mePass" } else { 'acceso abierto' }

Write-Host ''
Write-Host 'Franchises API en ejecución' -ForegroundColor Green
Write-Host '------------------------------------------------------------------'
Write-Host ('{0,-22} {1}' -f 'API (es):', "$base/api/v1/es/franquicias")
Write-Host ('{0,-22} {1}' -f 'API (en):', "$base/api/v1/en/franchises")
Write-Host ('{0,-22} {1}' -f 'Swagger UI:', "$base/swagger-ui.html")
Write-Host ('{0,-22} {1}' -f 'Panel de admin:', "$base/admin  ($adminAccess)")
Write-Host ('{0,-22} {1}' -f 'Mongo Express:', "http://localhost:$($env:MONGO_EXPRESS_PORT)  ($meAccess)")
Write-Host ('{0,-22} {1}' -f 'RedisInsight:', "http://localhost:$($env:REDISINSIGHT_PORT)")
Write-Host ('{0,-22} {1}' -f 'MongoDB (Compass):', "mongodb://localhost:$($env:MONGO_PORT)/franchises")
Write-Host ('{0,-22} {1}' -f 'Redis (redis-cli):', "redis-cli -p $($env:REDIS_PORT)")
Write-Host ('{0,-22} {1}' -f 'Actuator health:', "$base/actuator/health")
Write-Host ('{0,-22} {1}' -f 'Actuator metrics:', "$base/actuator/metrics")
Write-Host '------------------------------------------------------------------'
Write-Host 'Detener: .\stop.ps1   (con -Purge también borra los datos)'

if (-not $NoBrowser) { Start-Process "$base/swagger-ui.html" }
