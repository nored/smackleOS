@echo off
cd /d "%~dp0"
if exist python\python.exe goto run
echo Unpack the whole zip file first, then start this again.
goto end
:run
python\python.exe flash.py %*
:end
if "%SMACKLE_NO_PAUSE%"=="" pause
