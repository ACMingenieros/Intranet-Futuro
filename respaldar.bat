@echo off
setlocal
title Copia de respaldo
cd /d "%~dp0"
if not exist respaldos mkdir respaldos
for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyy-MM-dd_HHmmss"') do set "SELLO=%%i"
docker compose exec -T postgres sh -c "pg_dump -U $POSTGRES_USER -d $POSTGRES_DB -Fc -f /tmp/siga.dump"
if errorlevel 1 goto fallo
docker compose cp postgres:/tmp/siga.dump "respaldos\siga_%SELLO%.dump"
if errorlevel 1 goto fallo
echo.
echo Respaldo creado en respaldos\siga_%SELLO%.dump
echo Copialo a otro disco o a la nube: contiene datos personales.
goto fin
:fallo
echo.
echo ERROR: no se pudo respaldar. El sistema debe estar encendido con iniciar.bat.
:fin
echo.
pause
