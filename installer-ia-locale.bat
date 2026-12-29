@echo off
chcp 65001 >nul
echo Installation Ollama + modele vision local qwen2.5vl:7b
winget install -e --id Ollama.Ollama
ollama pull qwen2.5vl:7b
echo Termine. Lance lancer.bat puis Alt+X sur une bulle.
pause
