@echo off
setlocal
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0preparar_e_compilar.ps1"
if errorlevel 1 (
  echo.
  echo A compilacao nao foi concluida. Leia as mensagens acima.
  pause
  exit /b 1
)
echo.
echo APK gerado em app\build\outputs\apk\debug\app-debug.apk
pause
