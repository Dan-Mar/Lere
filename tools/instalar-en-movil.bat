@echo off
REM Instala Lere en el movil (conectado por USB) como si viniera de Play Store,
REM para que Android Auto la muestre. Pon app-debug.apk en esta misma carpeta.
setlocal
cd /d "%~dp0"

if not exist "app-debug.apk" (
  echo No encuentro app-debug.apk en esta carpeta: %CD%
  pause & exit /b 1
)

if not exist "platform-tools\adb.exe" (
  echo Descargando adb ^(Android Platform-Tools^)...
  powershell -NoProfile -Command "Invoke-WebRequest https://dl.google.com/android/repository/platform-tools-latest-windows.zip -OutFile pt.zip; Expand-Archive pt.zip -DestinationPath . -Force; Remove-Item pt.zip"
)
set ADB=platform-tools\adb.exe

echo.
echo Si en el movil aparece "Permitir depuracion USB?", pulsa Permitir.
%ADB% wait-for-device
%ADB% devices

echo.
echo Desinstalando la version anterior...
%ADB% uninstall com.lere.cartube
%ADB% uninstall com.lere.app

echo.
echo Instalando Lere como si viniera de Play Store...
%ADB% install -i com.android.vending app-debug.apk || (echo ERROR al instalar & pause & exit /b 1)

echo.
%ADB% shell dumpsys package com.lere.app | findstr installerPackageName

echo.
echo Reiniciando Android Auto...
%ADB% shell am force-stop com.google.android.projection.gearhead

echo.
echo Listo. Ahora:
echo  1. Abre Lere en el movil y concede el permiso de ubicacion.
echo  2. Android Auto ^> Personalizar launcher ^> marca Lere.
echo  3. Conecta el movil al coche.
pause
