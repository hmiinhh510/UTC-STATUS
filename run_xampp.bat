@echo off
setlocal
if exist "C:\xampp\start_status_page.bat" (
    call "C:\xampp\start_status_page.bat"
    goto :done
)

tasklist /FI "IMAGENAME eq mysqld.exe" 2>nul | find /I "mysqld.exe" >nul
if errorlevel 1 (
    start "XAMPP MySQL" /MIN cmd /c "C:\xampp\mysql_start.bat"
)

tasklist /FI "IMAGENAME eq httpd.exe" 2>nul | find /I "httpd.exe" >nul
if errorlevel 1 (
    start "XAMPP Apache" /MIN cmd /c "C:\xampp\apache_start.bat"
)

:done
echo UTH STATUS is running at: http://localhost/UTC-STATUS/
