@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo Creation GaïaTranslate.exe...
if not exist .venv\Scripts\python.exe (echo Lance d'abord installer.bat & pause & exit /b)
.venv\Scripts\python.exe -m pip install pyinstaller
.venv\Scripts\python.exe -m PyInstaller --noconfirm --windowed --onefile --name GaiaTranslate main.py
echo.
echo Termine : dist\GaiaTranslate.exe
pause
