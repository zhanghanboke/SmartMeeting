@echo off
setlocal
cd /d "%~dp0"

rem ======================================================================
rem  智能会议系统 - 本地 Whisper 语音转写服务 环境安装脚本
rem  做三件事：1) 创建 .venv 虚拟环境  2) pip 安装 faster-whisper / flask
rem            3) 下载 whisper small 模型到 tools\whisper\models
rem  注意：不会改动系统全局 Python，所有依赖都装在 .venv 里。
rem ======================================================================

set "HF_ENDPOINT=https://hf-mirror.com"
set "WHISPER_MODEL=small"
set "WHISPER_DEVICE=cpu"
set "WHISPER_COMPUTE=int8"
set "WHISPER_MODELS_DIR=%~dp0models"

set "PYEXE=%~dp0.venv\Scripts\python.exe"

echo ======================================================================
echo  [1/4] 准备虚拟环境 .venv
echo ======================================================================
if exist "%PYEXE%" (
    echo 已存在 .venv，跳过创建：
    "%PYEXE%" -V
) else (
    where python >nul 2>nul
    if errorlevel 1 (
        echo [错误] 未检测到系统 Python，请先安装 Python 3.11 ~ 3.13 并勾选 "Add python.exe to PATH"
        echo.
        pause
        exit /b 1
    )
    python -m venv "%~dp0.venv"
    if errorlevel 1 (
        echo [错误] 创建虚拟环境失败，请检查 Python 安装是否完整
        echo.
        pause
        exit /b 1
    )
    "%PYEXE%" -V
)

echo.
echo ======================================================================
echo  [2/4] 安装依赖（faster-whisper / flask，走阿里云镜像，约 80MB，首次较慢）
echo ======================================================================
"%PYEXE%" -m pip install --upgrade pip --timeout 60 --progress-bar off
"%PYEXE%" -m pip install -r "%~dp0requirements.txt" --timeout 120 --retries 5 --progress-bar off
if errorlevel 1 (
    echo [错误] 依赖安装失败。请检查网络后重新运行本脚本。
    echo        手动执行命令： "%PYEXE%" -m pip install -r "%~dp0requirements.txt" --timeout 120
    echo.
    pause
    exit /b 1
)

echo.
echo ======================================================================
echo  [3/4] 下载 / 校验语音模型（%WHISPER_MODEL%，约 480MB，走 hf-mirror.com 镜像）
echo        已有则秒过；下载进度会直接打印在下方。
echo ======================================================================
"%PYEXE%" "%~dp0whisper_server.py" --download-only --model "%WHISPER_MODEL%" --device cpu --compute int8 --models-dir "%WHISPER_MODELS_DIR%"
if errorlevel 1 (
    echo [警告] 模型准备失败。可稍后重试： "%PYEXE%" "%~dp0whisper_server.py" --download-only
)

echo.
echo ======================================================================
echo  [4/4] 完成
echo    启动服务：双击 "启动Whisper服务.bat"（默认 http://127.0.0.1:8790）
echo    健康检查：http://127.0.0.1:8790/health
echo ======================================================================
echo.
pause
