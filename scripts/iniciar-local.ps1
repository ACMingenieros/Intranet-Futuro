# Arranque SIN Docker: usa Java 21, Node y PostgreSQL instalados en la PC.
. (Join-Path $PSScriptRoot 'comun.ps1')
Set-Location -LiteralPath $Raiz

if (-not (Get-Command java -ErrorAction SilentlyContinue)) { Detener 'No se encontro Java. Instala JDK 21 o superior.' }
$textoJava = (& java -version 2>&1 | Out-String)
if ($textoJava -notmatch 'version "(\d+)' -or [int]$Matches[1] -lt 21) { Detener "Se requiere JDK 21 o superior. Encontrado:`n$textoJava" }
if (-not (Get-Command node -ErrorAction SilentlyContinue)) { Detener 'No se encontro Node.js. Instala la version 24 LTS.' }

Preparar-Env
$valores = Leer-Env
$dbHost = Valor $valores 'DB_HOST' 'localhost'
$dbPuerto = Valor $valores 'DB_PORT' '5432'
$dbNombre = Valor $valores 'DB_NAME' 'siga'
$dbUsuario = Valor $valores 'DB_USER' 'siga_app'
$dbClave = Valor $valores 'DB_PASSWORD' ''

$psql = $null
$comando = Get-Command psql -ErrorAction SilentlyContinue
if ($comando) { $psql = $comando.Source }
if (-not $psql) {
    $encontrado = Get-ChildItem "$env:ProgramFiles\PostgreSQL\*\bin\psql.exe" -ErrorAction SilentlyContinue |
        Sort-Object { [int]($_.Directory.Parent.Name -replace '\D', '') } -Descending | Select-Object -First 1
    if ($encontrado) { $psql = $encontrado.FullName }
}
if (-not $psql) { Detener 'No se encontro psql. Instala PostgreSQL (16 o superior) en esta PC.' }

$env:PGPASSWORD = $dbClave
& $psql -w -h $dbHost -p $dbPuerto -U $dbUsuario -d $dbNombre -c 'select 1' *> $null
if ($LASTEXITCODE -ne 0) {
    if ($dbUsuario -ne 'siga_app' -or $dbNombre -ne 'siga') { Detener 'No se pudo entrar a la base. Revisa DB_HOST, DB_PORT, DB_NAME, DB_USER y DB_PASSWORD en .env.' }
    Write-Host 'Se va a crear la base "siga" y el usuario "siga_app". Escribe la contrasena del usuario "postgres" cuando la pida.'
    Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    & $psql -h $dbHost -p $dbPuerto -U postgres -d postgres -v ON_ERROR_STOP=1 -v "clave=$dbClave" -f (Join-Path $PSScriptRoot 'crear-base.sql')
    if ($LASTEXITCODE -ne 0) { Detener 'No se pudo crear la base. Verifica que PostgreSQL este encendido y la contrasena de "postgres".' }
}
Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue

Write-Host 'Compilando la intranet (la primera vez tarda y necesita internet)...'
Set-Location -LiteralPath (Join-Path $Raiz 'frontend')
$env:NG_CLI_ANALYTICS = 'false'
if (-not (Test-Path 'node_modules\.bin\ng.cmd')) { npm ci; if ($LASTEXITCODE -ne 0) { Detener 'Fallo la instalacion de dependencias.' } }
npm run build
if ($LASTEXITCODE -ne 0) { Detener 'Fallo la compilacion de la intranet.' }

$estaticos = Join-Path $Raiz 'backend\src\main\resources\static'
if (Test-Path -LiteralPath $estaticos) { Remove-Item -LiteralPath $estaticos -Recurse -Force }
Copy-Item -LiteralPath (Join-Path $Raiz 'frontend\dist\frontend\browser') -Destination $estaticos -Recurse

Write-Host 'Compilando el servidor...'
Set-Location -LiteralPath (Join-Path $Raiz 'backend')
& .\mvnw.cmd -B -q -DskipTests clean package
if ($LASTEXITCODE -ne 0) { Detener 'Fallo la compilacion del servidor.' }

$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://${dbHost}:${dbPuerto}/${dbNombre}"
$env:SPRING_DATASOURCE_USERNAME = $dbUsuario
$env:SPRING_DATASOURCE_PASSWORD = $dbClave
$env:JWT_SECRET = $valores['JWT_SECRET']
$env:BOOTSTRAP_ADMIN_LOGIN = Valor $valores 'BOOTSTRAP_ADMIN_LOGIN' 'superadmin'
$env:BOOTSTRAP_ADMIN_PASSWORD = $valores['BOOTSTRAP_ADMIN_PASSWORD']
$env:APP_ZONE = Valor $valores 'APP_ZONE' 'America/Lima'
$env:REFRESH_COOKIE_SECURE = Valor $valores 'REFRESH_COOKIE_SECURE' 'false'
$puerto = Valor $valores 'APP_PORT' '8080'
$direccion = Valor $valores 'APP_BIND' '127.0.0.1'
$url = "http://localhost:$puerto"

Mostrar-Acceso $url $valores
Write-Host 'El navegador se abre solo cuando el servidor responda. NO cierres esta ventana. Para detener: Ctrl+C.'
Start-Job -ArgumentList $url -ScriptBlock {
    param($u)
    for ($i = 0; $i -lt 90; $i++) {
        try { Invoke-WebRequest -UseBasicParsing -Uri "$u/actuator/health" -TimeoutSec 3 | Out-Null; Start-Process $u; break }
        catch { Start-Sleep -Seconds 2 }
    }
} | Out-Null
& java -jar 'target\siga-api-0.0.1-SNAPSHOT.jar' "--server.port=$puerto" "--server.address=$direccion"
if ($LASTEXITCODE -ne 0) { Detener 'El servidor se detuvo con un error. Revisa los mensajes de arriba.' }
