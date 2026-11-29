# Funciones compartidas por los scripts de arranque. Solo ASCII (Windows PowerShell 5.1).
$Raiz = Split-Path -Parent $PSScriptRoot
$ArchivoEnv = Join-Path $Raiz '.env'

function Detener($mensaje) {
    Write-Host ''
    Write-Host "ERROR: $mensaje" -ForegroundColor Red
    exit 1
}

function Nuevos-Bytes($cantidad) {
    $bytes = New-Object byte[] $cantidad
    $generador = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $generador.GetBytes($bytes)
    $generador.Dispose()
    return ,$bytes
}

function Nueva-Clave($largo) {
    $letras = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789'
    $texto = ''
    foreach ($b in (Nuevos-Bytes $largo)) { $texto += $letras[$b % $letras.Length] }
    return $texto
}

function Leer-Env {
    $valores = @{}
    foreach ($linea in (Get-Content -Encoding UTF8 -LiteralPath $ArchivoEnv)) {
        if ($linea -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') { $valores[$Matches[1]] = $Matches[2].Trim() }
    }
    return $valores
}

# Crea .env si falta y completa solo lo que este vacio. Nunca reemplaza un valor existente.
function Preparar-Env {
    if (-not (Test-Path -LiteralPath $ArchivoEnv)) {
        Copy-Item -LiteralPath (Join-Path $Raiz '.env.example') -Destination $ArchivoEnv
        Write-Host 'Se creo el archivo .env con claves nuevas.'
    }
    $lineas = New-Object System.Collections.Generic.List[string]
    foreach ($linea in (Get-Content -Encoding UTF8 -LiteralPath $ArchivoEnv)) { $lineas.Add($linea) }
    $nuevos = [ordered]@{
        POSTGRES_PASSWORD        = (Nueva-Clave 28)
        JWT_SECRET               = [Convert]::ToBase64String((Nuevos-Bytes 48))
        BOOTSTRAP_ADMIN_PASSWORD = (Nueva-Clave 14)
        PGADMIN_PASSWORD         = (Nueva-Clave 20)
        DB_PASSWORD              = (Nueva-Clave 28)
    }
    $cambio = $false
    foreach ($nombre in $nuevos.Keys) {
        $posicion = -1
        for ($i = 0; $i -lt $lineas.Count; $i++) { if ($lineas[$i] -match "^\s*$nombre\s*=") { $posicion = $i } }
        if ($posicion -lt 0) { $lineas.Add("$nombre=" + $nuevos[$nombre]); $cambio = $true }
        elseif ($lineas[$posicion] -match "^\s*$nombre\s*=\s*$") { $lineas[$posicion] = "$nombre=" + $nuevos[$nombre]; $cambio = $true }
    }
    if ($cambio) {
        $sinBom = New-Object System.Text.UTF8Encoding $false
        [System.IO.File]::WriteAllLines($ArchivoEnv, $lineas.ToArray(), $sinBom)
    }
}

function Valor($valores, $nombre, $porDefecto) {
    if ($valores.ContainsKey($nombre) -and $valores[$nombre]) { return $valores[$nombre] }
    return $porDefecto
}

function Mostrar-Acceso($url, $valores) {
    Write-Host ''
    Write-Host "La intranet esta en $url" -ForegroundColor Green
    Write-Host ('Primer ingreso: usuario "' + (Valor $valores 'BOOTSTRAP_ADMIN_LOGIN' 'superadmin') + '".')
    Write-Host 'La contrasena temporal esta en el archivo .env, linea BOOTSTRAP_ADMIN_PASSWORD.'
    Write-Host 'El sistema pide cambiarla al entrar; despues esa linea ya no sirve para ingresar.'
}
