@echo off
setlocal EnableExtensions

rem Keep this file in the same folder as MorpheDownloadHelperDesktop-v*.jar.
set "DIR=%~dp0"
set "JAR="
for /f "delims=" %%F in ('dir /b /a-d /o-d "%DIR%MorpheDownloadHelperDesktop*.jar" 2^>nul') do (
    if not defined JAR set "JAR=%DIR%%%F"
)
if not defined JAR (
    echo Could not find MorpheDownloadHelperDesktop*.jar next to this file.
    echo Keep this .bat in the same folder as the helper jar.
    echo.
    pause
    exit /b 1
)

set "JAVA_EXE="
for %%J in (javaw.exe java.exe) do (
    if not defined JAVA_EXE (
        for /f "delims=" %%P in ('where %%J 2^>nul') do (
            if not defined JAVA_EXE set "JAVA_EXE=%%P"
        )
    )
)
if not defined JAVA_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JAVA_EXE=%JAVA_HOME%\bin\javaw.exe"
if not defined JAVA_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JAVA_EXE (
    echo Java 17 or newer was not found.
    echo Install Java from https://adoptium.net/ and run this file again.
    echo.
    pause
    exit /b 1
)

start "" "%JAVA_EXE%" -Dawt.useSystemAAFontSettings=lcd -Dswing.aatext=true -Dsun.java2d.uiScale.enabled=true -jar "%JAR%" %*
exit /b 0
