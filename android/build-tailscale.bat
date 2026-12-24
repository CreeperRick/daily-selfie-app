@echo off
rem Needs Go and the Android NDK (Android Studio > SDK Manager > SDK Tools).
cd /d "%~dp0tsbridge"
if "%ANDROID_HOME%"=="" set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
set PATH=%PATH%;%USERPROFILE%\go\bin
if not exist go.mod go mod init nl.nyrox/tsbridge || goto :fail
go mod tidy || goto :fail
go get golang.org/x/mobile/bind@latest || goto :fail
go install golang.org/x/mobile/cmd/gomobile@latest || goto :fail
go install golang.org/x/mobile/cmd/gobind@latest || goto :fail
if not exist ..\app\libs mkdir ..\app\libs
gomobile bind -target=android/arm64 -androidapi 26 -ldflags="-checklinkname=0" -o ..\app\libs\tsbridge.aar . || goto :fail
echo Done. Now build the APK in Android Studio.
exit /b 0
:fail
echo Build failed, see the error above.
exit /b 1
