@echo off
setlocal
cd /d "%~dp0\.."
if not exist out (
    echo Run scripts\compile.bat first.
    exit /b 1
)
if not exist docs\javadoc mkdir docs\javadoc
javadoc -d docs\javadoc -encoding UTF-8 -charset UTF-8 -docencoding UTF-8 ^
  -sourcepath src -classpath "lib\*" ^
  -subpackages com.group58.recruit.service ^
  com.group58.recruit.repository ^
  com.group58.recruit.model ^
  com.group58.recruit.config ^
  com.group58.recruit.security ^
  com.group58.recruit.util
echo.
echo Open docs\javadoc\index.html
exit /b %ERRORLEVEL%
