@echo off
chcp 936 >nul
setlocal EnableExtensions
title 智能会议系统 - 01 初始化数据库

rem ======================================================================
rem  智能会议系统 初始化数据库 smart_meeting_pro
rem  做的事：找到本机 MySQL 客户端 -> 取 root 口令 -> 导入建库脚本 -> 回显校验
rem  说明：建库脚本可重复执行（会 DROP 后重建 6 张表并写入 2 个演示账号），
rem        演示前或换机后都可以直接再跑一次本脚本。
rem  口令来源：优先读 01_工程源码\SmartMeeting\config.local.properties 的 db.password，
rem            没有则交互提示输入。
rem ======================================================================

cd /d "%~dp0.."
set "ROOT=%CD%"

rem ---- 定位 Maven 工程目录 01_工程源码\SmartMeeting，不在脚本里写死中文路径 ----
set "SRC_DIR="
for /d %%d in ("%ROOT%\01_*") do if not defined SRC_DIR set "SRC_DIR=%%d"
if not defined SRC_DIR (
    echo [错误] 未找到 01_工程源码 目录，请确认本脚本位于仓库根的 运行脚本 目录内。
    echo        当前仓库根：%ROOT%
    pause
    exit /b 1
)
set "PROJ=%SRC_DIR%\SmartMeeting"
if not exist "%PROJ%\pom.xml" (
    echo [错误] 未找到 Maven 工程：%PROJ%\pom.xml
    pause
    exit /b 1
)

set "SQLDIR=%PROJ%\sql"
set "SQLFILE=init_smart_meeting_pro.sql"
set "CFG=%PROJ%\config.local.properties"

if not exist "%SQLDIR%\%SQLFILE%" (
    echo [错误] 未找到建库脚本：%SQLDIR%\%SQLFILE%
    pause
    exit /b 1
)

rem ---- 定位 mysql.exe：先看默认安装路径，再试 PATH ----
set "MYSQL_EXE=D:/Program Files\MySQL\MySQL Server 9.0\bin\mysql.exe"
if exist "%MYSQL_EXE%" goto mysql_ok
set "MYSQL_EXE="
for /f "delims=" %%i in ('where mysql 2^>nul') do if not defined MYSQL_EXE set "MYSQL_EXE=%%i"
if not defined MYSQL_EXE (
    echo [错误] 未找到 mysql.exe。
    echo        已尝试：D:/Program Files\MySQL\MySQL Server 9.0\bin\mysql.exe 以及 PATH。
    echo        请确认已安装 MySQL 9 并启动服务，或把 mysql.exe 所在目录加入 PATH 后重试。
    pause
    exit /b 1
)
:mysql_ok
echo ----------------------------------------------------------------------
echo  仓库根       ：%ROOT%
echo  建库脚本     ：%SQLDIR%\%SQLFILE%
echo  mysql 客户端 ：%MYSQL_EXE%
call "%MYSQL_EXE%" --version
echo ----------------------------------------------------------------------

rem ---- 取 root 口令：优先用 config.local.properties 的 db.password ----
rem 注意：用 findstr 取含 db.password= 的片段再按等号切开，避免 for /f 对“文件末行无换行”的合并行为
set "DB_PASS="
if exist "%CFG%" (
    for /f "usebackq tokens=1,* delims==" %%a in (`findstr /i "db.password=" "%CFG%"`) do set "DB_PASS=%%b"
)

set "PASS_FROM=config.local.properties 的 db.password"
if defined DB_PASS goto have_pass
set "PASS_FROM=手工输入"
set "DB_PASS="
set /p "DB_PASS=未在 config.local.properties 找到 db.password，请输入 MySQL root 口令（直接回车表示空口令）: "
:have_pass

set "PWD_OPT="
if defined DB_PASS set "PWD_OPT=-p%DB_PASS%"
echo [信息] 登录 MySQL：root，口令来源：%PASS_FROM%
echo        注意：mysql 客户端可能提示 Using a password on the command line interface can be insecure，
echo        那是客户端的安全提示，不是错误，可忽略。
echo.

rem ---- 执行导入：切到 sql 目录后 source 相对文件名，避开中文路径的编码问题 ----
cd /d "%SQLDIR%"
"%MYSQL_EXE%" -uroot %PWD_OPT% --default-character-set=utf8mb4 -e "source %SQLFILE%"
if errorlevel 1 (
    echo.
    echo [错误] 建库脚本执行失败。常见原因：
    echo        1  root 口令不对，核对 config.local.properties 的 db.password
    echo        2  MySQL 服务未启动，用 services.msc 查看 MySQL 服务状态
    echo        3  3306 端口被别的 MySQL 实例占用
    pause
    exit /b 1
)

echo.
echo ======================================================================
echo  建库完成，开始校验 ...
echo ======================================================================
"%MYSQL_EXE%" -uroot %PWD_OPT% --default-character-set=utf8mb4 -D smart_meeting_pro -e "SHOW TABLES;"
echo.
"%MYSQL_EXE%" -uroot %PWD_OPT% --default-character-set=utf8mb4 -D smart_meeting_pro -e "SELECT id, member_name AS account, user_type, contact, member_start_time, member_end_time FROM t_user ORDER BY id;"
echo.
echo 期望结果：6 张表 t_meeting / t_meeting_event / t_meeting_member / t_minutes / t_recharge_order / t_user；
echo           2 个演示账号 demo01（NORMAL）与 vip001（VIP，会员至 30 天后）。
echo 演示账号明文：demo01 / Demo1234，vip001 / Vip12345（见建库脚本头部说明）。
echo.
echo 下一步：双击 02_启动SmartMeeting.bat 启动程序。
echo.
pause
endlocal
