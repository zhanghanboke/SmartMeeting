@echo off
chcp 936 >nul
setlocal EnableExtensions
title 智能会议系统 - 02 启动 SmartMeeting

rem ======================================================================
rem  智能会议系统 启动桌面端（JavaFX 21 + JDK 21）
rem  做的事：切到工程根 -> 缺构建产物则 mvn 构建 -> java -cp target/classes;lib/* 启动
rem  注意：classpath 是相对路径，工作目录必须是 01_工程源码\SmartMeeting；
rem        本脚本已经 cd /d 进去，不要在别的目录直接抄命令。
rem  可选参数：原样传给程序
rem ======================================================================

cd /d "%~dp0.."
set "ROOT=%CD%"

set "SRC_DIR="
for /d %%d in ("%ROOT%\01_*") do if not defined SRC_DIR set "SRC_DIR=%%d"
if not defined SRC_DIR (
    echo [错误] 未找到 01_工程源码 目录，请确认本脚本位于仓库根的 运行脚本 目录内。
    pause
    exit /b 1
)
set "PROJ=%SRC_DIR%\SmartMeeting"
if not exist "%PROJ%\pom.xml" (
    echo [错误] 未找到 Maven 工程：%PROJ%\pom.xml
    pause
    exit /b 1
)
cd /d "%PROJ%"

where java >nul 2>nul
if errorlevel 1 (
    echo [错误] 未找到 java。请安装 JDK 21 并把 bin 目录加入 PATH，然后重开本窗口重试。
    pause
    exit /b 1
)
echo [信息] java 版本：
java -version 2>&1 | findstr /i "version"

rem ---- 缺产物就先构建（target\classes 与 lib\ 由 mvn package 生成，不入库）----
set "NEED_BUILD="
if not exist "target\classes\com\wbu\smartmeeting\Main.class" set "NEED_BUILD=1"
if not exist "target\classes\com\wbu\smartmeeting\app\SmartMeetingApp.class" set "NEED_BUILD=1"
if not exist "lib\mysql-connector-j-9.1.0.jar" set "NEED_BUILD=1"
if defined NEED_BUILD goto build
goto run

:build
echo.
echo [信息] 未检测到构建产物 target\classes 或 lib，开始构建：
echo        mvn -o -q -DskipTests package
echo.
where mvn >nul 2>nul
if errorlevel 1 (
    echo [错误] 未找到 mvn。请安装 Maven 3.9 以上并加入 PATH，或先手工执行 mvn -o -DskipTests package。
    pause
    exit /b 1
)
call mvn -o -q -DskipTests package
if errorlevel 1 (
    echo.
    echo [错误] Maven 构建失败，请看上面的报错。本机离线仓库缺依赖时可去掉 -o 重试：
    echo        mvn -DskipTests package
    pause
    exit /b 1
)
if not exist "target\classes\com\wbu\smartmeeting\app\SmartMeetingApp.class" (
    echo [错误] 构建完成，但仍未找到界面入口类 com.wbu.smartmeeting.app.SmartMeetingApp。
    echo        请确认 src\main\java\com\wbu\smartmeeting\app\SmartMeetingApp.java 存在且已编译。
    pause
    exit /b 1
)

:run
if not exist "config.local.properties" (
    echo.
    echo [提示] 未找到 config.local.properties，数据库口令取模板默认值（空），
    echo        登录页底部会显示 数据库：未连接。
    echo        请在工程根新建 config.local.properties，内容至少一行：
    echo            db.password=你的 MySQL root 口令
    echo.
)

echo [启动] java -Dfile.encoding=UTF-8 -cp "target/classes;lib/*" com.wbu.smartmeeting.Main
echo        工作目录：%CD%
echo        正常退出请点界面右上角关闭按钮；关闭本窗口或 Ctrl+C 为强制结束。
echo.
java -Dfile.encoding=UTF-8 -cp "target/classes;lib/*" com.wbu.smartmeeting.Main %*
set "RC=%ERRORLEVEL%"
echo.
echo 程序已退出，退出码=%RC%
if not "%RC%"=="0" (
    echo [提示] 非 0 退出。请查看 logs\smartmeeting.log 末尾，或把上面的报错一起反馈。
)
pause
endlocal
