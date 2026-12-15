@echo off
setlocal
cd /d "%~dp0"

rem ======================================================================
rem  智能会议系统 - 本地 Whisper 语音转写服务 启动脚本
rem  用法：双击本文件；或在 Java 侧用 ProcessBuilder 直接拉起 whisper_server.py
rem  可用环境变量覆盖默认值：WHISPER_MODEL / WHISPER_DEVICE / WHISPER_COMPUTE
rem                          WHISPER_PORT / WHISPER_LANGUAGE / WHISPER_MODELS_DIR
rem                          WHISPER_PRELOAD / HF_ENDPOINT
rem ======================================================================

if not defined WHISPER_MODEL      set "WHISPER_MODEL=small"
if not defined WHISPER_DEVICE     set "WHISPER_DEVICE=cpu"
if not defined WHISPER_COMPUTE    set "WHISPER_COMPUTE=int8"
if not defined WHISPER_PORT       set "WHISPER_PORT=8790"
if not defined WHISPER_LANGUAGE   set "WHISPER_LANGUAGE=zh"
if not defined WHISPER_MODELS_DIR set "WHISPER_MODELS_DIR=%~dp0models"
if not defined HF_ENDPOINT        set "HF_ENDPOINT=https://hf-mirror.com"

set "PYEXE=%~dp0.venv\Scripts\python.exe"

if not exist "%PYEXE%" (
    echo [错误] 找不到虚拟环境：%PYEXE%
    echo        请先双击运行 "安装Whisper环境.bat" 完成依赖与模型准备。
    echo.
    pause
    exit /b 1
)

echo ======================================================================
echo  启动本地 Whisper 语音转写服务
echo    model=%WHISPER_MODEL%  device=%WHISPER_DEVICE%  compute=%WHISPER_COMPUTE%  port=%WHISPER_PORT%
echo    健康检查： http://127.0.0.1:%WHISPER_PORT%/health
echo    转写接口： http://127.0.0.1:%WHISPER_PORT%/v1/audio/transcriptions
echo    模型目录： %WHISPER_MODELS_DIR%
echo    按 Ctrl+C 停止服务
echo ======================================================================
echo.

"%PYEXE%" "%~dp0whisper_server.py" ^
    --model "%WHISPER_MODEL%" ^
    --device "%WHISPER_DEVICE%" ^
    --compute "%WHISPER_COMPUTE%" ^
    --port %WHISPER_PORT% ^
    --language "%WHISPER_LANGUAGE%" ^
    --models-dir "%WHISPER_MODELS_DIR%"

echo.
echo 服务已退出，退出码=%ERRORLEVEL%
pause
