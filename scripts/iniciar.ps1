# Arranque con Docker Desktop: base de datos y aplicacion.
. (Join-Path $PSScriptRoot 'comun.ps1')
Set-Location -LiteralPath $Raiz

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Detener "No se encontro Docker. Instala Docker Desktop, o usa iniciar-sin-docker.bat (requiere Java 21, Node 24 y PostgreSQL)."
}
docker info *> $null
if ($LASTEXITCODE -ne 0) { Detener 'Docker Desktop no esta encendido. Abrelo, espera a que diga "Engine running" y vuelve a ejecutar.' }

Preparar-Env
$valores = Leer-Env

# Contenedores de la version anterior que ocupaban los mismos puertos: se detienen, no se borran.
foreach ($viejo in 'intranet-futuro-api-1', 'intranet-futuro-frontend-1') { docker stop $viejo *> $null }

Write-Host 'Construyendo y encendiendo. La primera vez tarda varios minutos y necesita internet.'
docker compose up -d --build
if ($LASTEXITCODE -ne 0) { Detener 'Docker no pudo encender el sistema. Revisa los mensajes de arriba.' }

$url = 'http://localhost:' + (Valor $valores 'APP_PORT' '8080')
Write-Host 'Esperando a que el sistema responda...'
$listo = $false
for ($i = 0; $i -lt 90 -and -not $listo; $i++) {
    try { $listo = (Invoke-WebRequest -UseBasicParsing -Uri "$url/actuator/health" -TimeoutSec 3).StatusCode -eq 200 }
    catch { Start-Sleep -Seconds 2 }
}
if (-not $listo) {
    docker compose logs --tail 60 app
    Detener 'El sistema no respondio. Arriba estan los ultimos mensajes del servidor.'
}
Start-Process $url
Mostrar-Acceso $url $valores
Write-Host 'Puedes cerrar esta ventana: el sistema sigue encendido. Para apagarlo: docker compose down'
