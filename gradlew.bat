
@rem Gradle startup script for Windows

@echo off
set DIRNAME=%~dp0
set APP_BASE_NAME=%~n0

if not "%OS%"=="Windows_NT" set OS=Windows_NT

set CLASSPATH=%DIRNAME%\gradle\wrapper\gradle-wrapper.jar

if exist "%JAVA_HOME%\bin\java.exe" (
    set JAVA_EXE=%JAVA_HOME%\bin\java.exe
) else (
    set JAVA_EXE=java.exe
)

"%JAVA_EXE%" -classpath "%CLASSPATH%" org.gradle.wrapper.GradleWrapperMain %*
