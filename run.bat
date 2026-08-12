@echo off
setlocal EnableExtensions
cd /d "%~dp0"

set "JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.18.8-hotspot"
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set "PATH=%JAVA_HOME%\bin;%ANDROID_HOME%\platform-tools;%ANDROID_HOME%\emulator;%PATH%"
set "AVD_NAME=Medium_Phone_API_36.1"

if not exist "%JAVA_HOME%\bin\java.exe" (
  echo [ERROR] 找不到 JDK 17: %JAVA_HOME%
  exit /b 1
)
if not exist "%ANDROID_HOME%\platform-tools\adb.exe" (
  echo [ERROR] 找不到 Android SDK: %ANDROID_HOME%
  exit /b 1
)

echo [1/3] 检查设备...
adb start-server >nul 2>&1
call :has_device
if not errorlevel 1 goto INSTALL

echo 没有已连接设备，启动模拟器 %AVD_NAME% ...
start "" "%ANDROID_HOME%\emulator\emulator.exe" -avd "%AVD_NAME%" -netdelay none -netspeed full
echo 等待模拟器就绪...
set /a tries=0
:WAIT
timeout /t 5 /nobreak >nul
call :has_device
if not errorlevel 1 goto BOOT
set /a tries+=1
if %tries% geq 36 (
  echo [ERROR] 模拟器启动超时，请确认 AVD 名称或改用真机 USB 调试。
  exit /b 1
)
goto WAIT

:BOOT
for /l %%i in (1,1,30) do (
  for /f "usebackq delims=" %%b in (`adb shell getprop sys.boot_completed 2^>nul`) do (
    if "%%b"=="1" goto INSTALL
  )
  timeout /t 2 /nobreak >nul
)

:INSTALL
echo [2/3] 编译并安装...
call gradlew.bat installDebug
if errorlevel 1 (
  echo [ERROR] 安装失败
  exit /b 1
)

echo [3/3] 启动 QCamera...
adb shell am start -n com.qcamera.app/.MainActivity
echo 完成.
exit /b 0

:has_device
for /f "skip=1 tokens=1,2" %%a in ('adb devices') do (
  if "%%b"=="device" exit /b 0
)
exit /b 1
