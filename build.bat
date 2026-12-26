@echo off
rem يبني dist\alang.jar — يحتاج JDK 9 أو أحدث (والناتج يعمل على Java 8+)
setlocal
cd /d "%~dp0"
set "BIN="
if defined JAVA_HOME set "BIN=%JAVA_HOME%\bin\"
if exist build\classes rmdir /s /q build\classes
mkdir build\classes 2>nul
mkdir dist 2>nul
dir /s /b src\main\java\*.java > build\sources.txt
"%BIN%javac" --release 8 -Xlint:-options -encoding UTF-8 -d build\classes @build\sources.txt || exit /b 1
xcopy /e /y /q src\main\resources build\classes >nul
"%BIN%jar" --create --file dist\alang.jar --main-class alang.Main -C build\classes . || exit /b 1
echo تم: dist\alang.jar
