#!/usr/bin/env bash
# يبني dist/alang.jar — يحتاج JDK 9 أو أحدث (الناتج يعمل على Java 8+)
set -e
cd "$(dirname "$0")"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAR="${JAVA_HOME:+$JAVA_HOME/bin/}jar"
rm -rf build/classes && mkdir -p build/classes dist
"$JAVAC" --release 8 -Xlint:-options -encoding UTF-8 -d build/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/* build/classes/
"$JAR" --create --file dist/alang.jar --main-class alang.Main -C build/classes .
echo "✓ dist/alang.jar"
# مشغّلات ويندوز (اختياري، على ويندوز فقط)
CSC=/c/Windows/Microsoft.NET/Framework64/v4.0.30319/csc.exe
if [ -x "$CSC" ]; then
  (cd windows && "$CSC" -nologo -target:winexe -define:GUI -win32icon:astudio.ico -r:System.Windows.Forms.dll -out:../AStudio.exe Launcher.cs \
   && "$CSC" -nologo -target:exe -win32icon:astudio.ico -r:System.Windows.Forms.dll -out:../alang.exe Launcher.cs) && echo "✓ AStudio.exe و alang.exe"
fi
