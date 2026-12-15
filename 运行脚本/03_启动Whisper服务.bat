@echo off
chcp 936 >nul
setlocal EnableExtensions
title 智能会议系统 - 03 启动 Whisper 转写服务

rem ======================================================================
rem  智能会议系统 启动本地 Whisper 语音转写服务
rem  等价于双击 tools\whisper\启动Whisper服务.bat（本脚本直接调 .venv 里的 python，
rem  只是多了 找不到 .venv / 找不到模型 时的中文提示）。
rem  前台运行，按 Ctrl+C 停止；健康检查 http://127.0.0.1:8790/health
rem  可选环境变量（先 set 再运行本脚本）：
rem    set WHISPER_PORT=8791      换端口，默认 8790，换了要同步改 config 的 whisper.baseUrl
rem    set WHISPER_MODEL=base     换模型，默认 small
rem    set WHISPER_DEVICE=cpu     cpu 或 cuda，默认 cpu
rem  说明：.venv 与 models 都不入 Git。新机器先跑一次 tools\whisper\安装Whisper环境.bat。
rem        若程序已自动拉起 Whisper，再跑本脚本会提示端口占用，属正常：服务已经在跑。
rem ======================================================================

if not defined WHISPER_MODEL set "WHISPER_MODEL=small"
if not defined WHISPER_DEVICE set "WHISPER_DEVICE=cpu"
if not defined WHISPER_COMPUTE set "WHISPER_COMPUTE=int8"
if not defined WHISPER_PORT set "WHISPER_PORT=8790"
if not defined WHISPER_LANGUAGE set "WHISPER_LANGUAGE=zh"
if not defined HF_ENDPOINT set "HF_ENDPOINT=https://hf-mirror.com"
set "PYTHONIOENCODING=utf-8"
set "PYTHONUTF8=1"

cd /d "%~dp0.."
set "ROOT=%CD%"

set "SRC_DIR="
for /d %%d in ("%ROOT%\01_*") do if not defined SRC_DIR set "SRC_DIR=%%d"
if not defined SRC_DIR (
    echo [错误] 未找到 01_工程源码 目录，请确认本脚本位于仓库根的 运行脚本 目录内。
    pause
    exit /b 1
)
set "WDIR=%SRC_DIR%\SmartMeeting\tools\whisper"
set "VENV_PY=%WDIR%\.venv\Scripts\python.exe"
set "SRV=%WDIR%\whisper_server.py"
set "MODELS=%WDIR%\models"

if not exist "%SRV%" (
    echo [错误] 未找到 %SRV%
    pause
    exit /b 1
)
if not exist "%VENV_PY%" (
    echo [错误] 未检测到虚拟环境：%VENV_PY%
    echo        请先双击运行 %WDIR%\安装Whisper环境.bat
    echo        它会创建 .venv、安装 faster-whisper 与 flask、下载 small 模型（约 480MB，走 hf-mirror）。
    pause
    exit /b 1
)
if not exist "%MODELS%\faster-whisper-small\model.bin" (
    echo [提示] 未找到模型文件 %MODELS%\faster-whisper-small\model.bin
    echo        请先跑 安装Whisper环境.bat，或单独下载模型：
    echo        "%VENV_PY%" "%WDIR%\download_model_from_mirror.py" small
    echo.
)

echo ======================================================================
echo  启动本地 Whisper 语音转写服务
echo    model=%WHISPER_MODEL%  device=%WHISPER_DEVICE%  compute=%WHISPER_COMPUTE%  port=%WHISPER_PORT%
echo    健康检查：http://127.0.0.1:%WHISPER_PORT%/health
echo    转写接口：http://127.0.0.1:%WHISPER_PORT%/v1/audio/transcriptions
echo    模型目录：%MODELS%
echo    按 Ctrl+C 停止服务
echo ======================================================================
echo.

"%VENV_PY%" "%SRV%" --model "%WHISPER_MODEL%" --device "%WHISPER_DEVICE%" --compute "%WHISPER_COMPUTE%" --port %WHISPER_PORT% --language "%WHISPER_LANGUAGE%" --models-dir "%MODELS%"
echo.
echo 服务已退出，退出码=%ERRORLEVEL%
pause
endlocal
