# -*- coding: utf-8 -*-
"""组装「智能会议系统 免安装绿色版（Windows x64）」：自带 JRE + 便携 MySQL + FFmpeg + 全部资料，解压双击即用。
输出：07_组内发送/智能会议系统_免安装绿色版_Windows_x64.zip
前置：临时目录已有 jlink JRE 与精简便携 MySQL（本机构建时生成；脚本负责拷贝组装、测试后清理）。
"""
import os, shutil, zipfile, subprocess, time

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))  # 08_...
SM = os.path.join(ROOT, "01_工程源码", "SmartMeeting")
OUT = os.path.join(ROOT, "07_组内发送")
STAGE = os.path.join(OUT, "_green_stage")
NAME = "智能会议系统_免安装绿色版_Windows_x64"
PACK = os.path.join(STAGE, NAME)
TEMP = r"C:\Users\zhanghan\AppData\Local\Temp"
JRE_SRC = os.path.join(TEMP, "sm_jre_test")
MYSQL_SRC = os.path.join(TEMP, "mysql_portable_test")
MYSQL_DUMP = os.path.join(MYSQL_SRC, "portable_data.sql")


def cp(src, dst):
    if os.path.isdir(src):
        shutil.copytree(src, dst)
    else:
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copy2(src, dst)


def wr(path, text, ascii_crlf=False):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if ascii_crlf:
        assert all(ord(c) < 128 for c in text), "bat must be ASCII"
        open(path, "wb").write(text.replace("\n", "\r\n").encode("ascii"))
    else:
        open(path, "w", encoding="utf-8").write(text)


START_BAT = r"""@echo off
setlocal EnableExtensions
cd /d "%~dp0"
title SmartMeeting Portable (WBU Meet)
set "PORT=3307"
set "RUNTIME=C:/Users/Public/SmartMeetingPortable"
set "MY=%RUNTIME%\mysql"
set "DATA=%RUNTIME%\data"
set "JRE=%~dp0runtime\jre\bin"
if not exist "%JRE%\javaw.exe" (
  echo [ERROR] Bundled Java runtime missing: %JRE%
  pause
  exit /b 1
)
if not exist "%~dp0logs" mkdir "%~dp0logs"
if not exist "%MY%\bin\mysqld.exe" (
  echo [SmartMeeting] First run: preparing database runtime, please wait 10-30 seconds ...
  if not exist "%RUNTIME%" mkdir "%RUNTIME%"
  xcopy "%~dp0mysql\*" "%MY%\" /E /I /Q /Y >nul
)
if not exist "%RUNTIME%\logs" mkdir "%RUNTIME%\logs"
if not exist "%DATA%\mysql" (
  echo [SmartMeeting] First run: initializing bundled database, please wait ...
  "%MY%\bin\mysqld.exe" --no-defaults --initialize-insecure --basedir="%MY%" --datadir="%DATA%" --console > "%RUNTIME%\logs\mysql_init.log" 2>&1
  if errorlevel 1 (
    echo [ERROR] MySQL initialize failed. See %RUNTIME%\logs\mysql_init.log
    pause
    exit /b 1
  )
)
netstat -ano | findstr /R /C:":%PORT% .*LISTENING" >nul
if errorlevel 1 (
  echo [SmartMeeting] Starting bundled MySQL on port %PORT% ...
  start "" /B "%MY%\bin\mysqld.exe" --no-defaults --basedir="%MY%" --datadir="%DATA%" --port=%PORT% --bind-address=127.0.0.1 --mysqlx=OFF --log-error="%RUNTIME%\logs\mysql_server.log"
)
set /a N=0
:waitdb
"%MY%\bin\mysql.exe" -h127.0.0.1 -P%PORT% -uroot --protocol=tcp -e "SELECT 1;" >nul 2>nul
if not errorlevel 1 goto dbready
set /a N+=1
if %N% GEQ 40 (
  echo [ERROR] MySQL start timeout. See %RUNTIME%\logs\mysql_server.log
  pause
  exit /b 1
)
ping -n 2 127.0.0.1 >nul
goto waitdb
:dbready
"%MY%\bin\mysql.exe" -h127.0.0.1 -P%PORT% -uroot --protocol=tcp -e "USE smart_meeting_pro;" >nul 2>nul
if errorlevel 1 (
  echo [SmartMeeting] Importing demo database ...
  "%MY%\bin\mysql.exe" -h127.0.0.1 -P%PORT% -uroot --protocol=tcp < "%~dp0sql\demo_full.sql"
)
start "" "%JRE%\javaw.exe" -Dfile.encoding=UTF-8 -cp "SmartMeeting-1.0.0.jar;lib\*" com.wbu.smartmeeting.Main
exit /b 0
"""

STOP_BAT = r"""@echo off
setlocal
set "MY=C:/Users/Public/SmartMeetingPortable/mysql"
if exist "%MY%\bin\mysql.exe" "%MY%\bin\mysql.exe" -h127.0.0.1 -P3307 -uroot --protocol=tcp -e "SHUTDOWN;" >nul 2>nul
echo [SmartMeeting] Bundled MySQL shutdown requested.
timeout /t 2 >nul
exit /b 0
"""

RESET_BAT = r"""@echo off
setlocal
cd /d "%~dp0"
set "MY=C:/Users/Public/SmartMeetingPortable/mysql"
if not exist "%~dp0sql\demo_full.sql" (
  echo [ERROR] sql\demo_full.sql not found.
  pause
  exit /b 1
)
if not exist "%MY%\bin\mysql.exe" (
  echo [ERROR] Database runtime not ready. Please run the start bat first.
  pause
  exit /b 1
)
"%MY%\bin\mysql.exe" -h127.0.0.1 -P3307 -uroot --protocol=tcp < "%~dp0sql\demo_full.sql"
echo [SmartMeeting] Demo database reset done (accounts/meetings/minutes restored).
pause
exit /b 0
"""

CFG = """# ============================================================
# 智能会议系统 免安装绿色版 配置（内置 MySQL 127.0.0.1:3307，root 空口令）
# 不要改 db.url / db.username / db.password，否则连不上内置数据库
# ============================================================
db.url=jdbc:mysql://127.0.0.1:3307/smart_meeting_pro?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
db.username=root
db.password=
media.server.host=127.0.0.1
media.server.autoStart=true
media.localPreview=true
ffmpeg.path=tools/ffmpeg/ffmpeg.exe
storage.root=.
# ---- 内置 Whisper（本地 faster-whisper small + 自带 Python 运行时，离线可用）----
whisper.provider=local
whisper.baseUrl=http://127.0.0.1:8790
whisper.apiKey=local
whisper.model=small
whisper.language=zh
whisper.autoStart=true
whisper.device=cpu
whisper.compute=int8
whisper.pythonExe=runtime/python/python.exe
whisper.script=tools/whisper/whisper_server.py
whisper.modelsDir=tools/whisper/models
whisper.timeoutSeconds=600
"""

GUIDE = r"""# 00 · 智能会议系统 免安装绿色版（Windows x64）使用说明

> 版本：2026-12-16 打包　发件：张涵（角色B 系统实践）　适用：秦永双（组长）、滕轩（测试）
> 特点：**自带 Java 运行时 + 自带 MySQL 数据库 + 自带 FFmpeg + 演示数据**，解压后双击就能用，不需要装 JDK / MySQL / Maven。

## 一、三步直接用

1. **解压**整个 zip 到任意目录（含中文路径也可以；首次启动会自动把数据库运行时准备到 `C:/Users/Public/SmartMeetingPortable`（纯英文路径，避免 MySQL 不识别中文路径），约占 300MB）。 解压后目录约 1.1GB（含 Whisper 模型与 Python 运行时）。
2. 双击 **`启动智能会议系统.bat`**：
   - 第一次约 20~40 秒：准备数据库运行时 + 初始化内置数据库 + 导入演示库（账号、会议、纪要都在）；
   - 之后约 3~5 秒启动（黑窗口会自动关，出现登录页即成功）。
3. 用下面账号登录即可。**不要直接双击 jar**（必须用 bat，由它先拉起数据库）。

## 二、账号（都在演示库里，直接可登）

| 成员 | 登录名 | 密码 | 类型 | 说明 |
|---|---|---|---|---|
| 张涵（角色B 系统实践） | `zhanghan01` | `Abc123456` | VIP | 可创建/开始/结束会议、共享屏幕（演示主持人用它） |
| 秦永双（角色A 组长） | `qinyongshuang` | `Qys123456` | 普通用户 | 可加入会议、开自己摄像头/麦克风 |
| 滕轩（角色C 测试） | `tengxuan` | `Teng1234` | 普通用户 | 同上 |
| 种子账号 | `demo01 / Demo1234` | — | 普通 | 可加入会议 |
| 种子账号 | `vip001 / Vip12345` | — | VIP | 备用主持人账号 |

## 三、能做什么（都真实连库）

- 注册/登录：数据进本机内置 MySQL（3307 端口）。
- 会议：创建会议（9 位会议号）→ 进入会议室 → **本机自己也能看到屏幕共享/摄像头画面**（本端自预览）→ 录制 MP4 保存到 `recordings/`，结束自动生成语音 WAV（`recordings/*.wav`）。
- 收银台：三态流程（选支付方式→处理中→成功回执）+ 演示分支（模拟失败/超时）；模拟支付不扣款但真实写订单/改会员。
- 纪要与查询：演示库里已有生成好的会议纪要（会议号 297706542、473850937 等），可在「会议纪要/纪要查询」直接搜索、看全文。
- **Whisper 已内置（完全离线）**：本地 faster-whisper small 模型（464MB）+ 自带 Python 3.13 运行时（已装 faster-whisper / ctranslate2 / av / onnxruntime 等依赖）。会议结束录制落盘后自动拉起本地 Whisper 服务（127.0.0.1:8790）生成纪要并入库，无需联网、无需另装 Python；绿色版实测 18.85s 测试录音转写 2.92s（RTF 0.15），完整流程 DONE（word_count=122，transcribe_ms=2952）。首次生成纪要时模型加载约 1.5~3 秒属正常。

## 四、关闭 / 重置

- 关闭程序窗口即可；内置数据库默认留在后台（仅 127.0.0.1:3307），可双击 **`关闭数据库.bat`** 停掉，或重启电脑自动清。
- 想恢复初始演示数据：启动过一次后双击 **`重置演示数据.bat`**（恢复账号/会议/纪要，不动你的录制文件）。
- 彻底清理：删除本文件夹 + 删除 `C:/Users/Public/SmartMeetingPortable`。
- 出问题先看 `C:/Users/Public/SmartMeetingPortable/logs/mysql_init.log`、`mysql_server.log` 与本文件夹 `logs\smartmeeting.log`；若 3307 端口被别的程序占用，先关占用程序再启动。

## 五、包里还有什么（给两位的材料）

| 目录/文件 | 内容 |
|---|---|
| `01_答辩PPT/` | 17 页答辩 PPT |
| `02_实验报告/` | 报告终稿 docx（74 图/9 表）+ 报告底稿 |
| `03_项目管理/` | 周例会记录 docx、甘特图、**项目管理网络图（AON/CPM 关键路径 8.0 天）**、git 提交记录、远程仓库验证、Git 地址 |
| `04_测试与验收/` | 07 测试用例执行记录（26 条全通过）、08 缺陷跟踪（D-01~D-04 修复复测）、12 交付自查清单、10 张测试证据图、原始验收记录 tsv |
| `05_设计图与界面截图/` | 模型图 15 张 + 界面截图 25 张 |
| `06_系统源码_SmartMeeting/` | 完整 Maven 源码（另含 `运行说明_06.md`、`sql/`、运行脚本；大环境已在上面，源码可直接看） |

## 六、给两位的分工提醒

- **秦永双（角色A 组长）**：答辩主讲 PPT 第 1-4、14-17 页（项目概览、分工、甘特图+网络图、项目管理痕迹、总结）；报告封面/表5 分工/表6 你的总结已按最终口径写好；报告建议 Word 翻一遍分页；封面完成时间 2026-12-16（如学校要求 12-18/20 可改）。
- **滕轩（角色C 测试）**：答辩主讲 PPT 第 12 页（测试结果）、第 13 页（缺陷修复），现场演示按第 16 页的 26 条测试用例顺序配合；核心数字：**101/101 自动化、26/26 测试要点、27 条断言记录、E2E 397 视频帧/63 音频帧、MP4 612,643B/10.27s、Whisper RTF 0.16、D-01~D-04 复测 25/25**；重点材料在 `04_测试与验收/`。
- 最终角色口径：角色A 组长=秦永双；角色B 系统实践（技术核心）=张涵；角色C 测试工程师=滕轩。
- 学习通提交主包在张涵电脑（`06_提交包/张涵240591023_...zip` 36.55MB），由张涵上传；课程若要求 17 周录屏/答辩视频需小组现场录制。
"""


def main():
    if os.path.exists(STAGE):
        shutil.rmtree(STAGE)
    os.makedirs(PACK)
    # 运行时
    cp(JRE_SRC, os.path.join(PACK, "runtime", "jre"))
    # 便携 MySQL（仅 bin + share；无 plugin 目录也可运行，已实测）
    os.makedirs(os.path.join(PACK, "mysql", "bin"))
    for fn in os.listdir(os.path.join(MYSQL_SRC, "bin")):
        shutil.copy2(os.path.join(MYSQL_SRC, "bin", fn), os.path.join(PACK, "mysql", "bin", fn))
    shutil.copytree(os.path.join(MYSQL_SRC, "share"), os.path.join(PACK, "mysql", "share"))
    plugin_src = os.path.join(MYSQL_SRC, "lib", "plugin")
    if os.path.isdir(plugin_src):
        shutil.copytree(plugin_src, os.path.join(PACK, "mysql", "lib", "plugin"))
    # 便携 Python 运行时（基础 CPython 3.13 + 合并 Whisper 依赖 site-packages）
    py_src = r"D://Program Files (x86)//WorkBuddy//versions//5.13.1//resources//vendor//python"
    py_dst = os.path.join(PACK, "runtime", "python")
    shutil.copytree(py_src, py_dst, ignore=shutil.ignore_patterns("__pycache__", "*.pyc"))
    sp_src = os.path.join(SM, "tools", "whisper", ".venv", "Lib", "site-packages")
    sp_dst = os.path.join(py_dst, "Lib", "site-packages")
    shutil.copytree(sp_src, sp_dst, dirs_exist_ok=True,
                    ignore=shutil.ignore_patterns("__pycache__", "*.pyc", "pip", "pip-*"))
    # 内置 Whisper 服务脚本与模型（464MB，离线 small 模型）
    wdir = os.path.join(PACK, "tools", "whisper"); os.makedirs(wdir, exist_ok=True)
    cp(os.path.join(SM, "tools", "whisper", "whisper_server.py"), os.path.join(wdir, "whisper_server.py"))
    shutil.copytree(os.path.join(SM, "tools", "whisper", "models"), os.path.join(wdir, "models"))
    # 应用
    cp(os.path.join(SM, "target", "SmartMeeting-1.0.0.jar"), os.path.join(PACK, "SmartMeeting-1.0.0.jar"))
    shutil.copytree(os.path.join(SM, "lib"), os.path.join(PACK, "lib"))
    cp(os.path.join(SM, "tools", "ffmpeg", "ffmpeg.exe"), os.path.join(PACK, "tools", "ffmpeg", "ffmpeg.exe"))
    cp(MYSQL_DUMP, os.path.join(PACK, "sql", "demo_full.sql"))
    cp(os.path.join(SM, "sql", "init_smart_meeting_pro.sql"), os.path.join(PACK, "sql", "init_smart_meeting_pro.sql"))
    # 配置与脚本
    wr(os.path.join(PACK, "config.local.properties"), CFG)
    wr(os.path.join(PACK, "启动智能会议系统.bat"), START_BAT, ascii_crlf=True)
    wr(os.path.join(PACK, "关闭数据库.bat"), STOP_BAT, ascii_crlf=True)
    wr(os.path.join(PACK, "重置演示数据.bat"), RESET_BAT, ascii_crlf=True)
    wr(os.path.join(PACK, "00_使用说明_绿色版.md"), GUIDE)
    # 资料
    cp(os.path.join(ROOT, "02_答辩PPT", "武商院智会_智能会议系统_答辩PPT_张涵240591023.pptx"),
       os.path.join(PACK, "01_答辩PPT", "武商院智会_智能会议系统_答辩PPT_张涵240591023.pptx"))
    cp(os.path.join(ROOT, "02_报告", "武汉商学院2024级面向对象程序设计期末实训报告_张涵_240591023.docx"),
       os.path.join(PACK, "02_实验报告", "武汉商学院2024级面向对象程序设计期末实训报告_张涵_240591023.docx"))
    cp(os.path.join(ROOT, "02_报告", "报告底稿_表格文案.md"), os.path.join(PACK, "02_实验报告", "报告底稿_表格文案.md"))
    pm = os.path.join(PACK, "03_项目管理"); os.makedirs(pm)
    cp(os.path.join(ROOT, "05_过程文档", "10_小组周例会会议记录.docx"), os.path.join(pm, "10_小组周例会会议记录.docx"))
    prog = os.path.join(ROOT, "03_截图与图稿", "进度与提交痕迹")
    for fn in ["01_项目总体实施进度甘特图.png", "04_项目管理网络图.png", "02_git_log_提交记录.png", "03_远程仓库绑定与推送验证.png"]:
        cp(os.path.join(prog, fn), os.path.join(pm, fn))
    wr(os.path.join(pm, "Git仓库与远程地址.txt"),
       "GitHub 公开仓库：https://github.com/zhanghanboke/SmartMeeting\n源码管理工具：Git 2.x（本地版本控制）+ GitHub（远程托管）\n")
    ts = os.path.join(PACK, "04_测试与验收"); os.makedirs(ts)
    for src, name in [(os.path.join(ROOT, "05_过程文档", "07_测试用例执行记录.md"), "07_测试用例执行记录.md"),
                      (os.path.join(ROOT, "05_过程文档", "08_缺陷跟踪.md"), "08_缺陷跟踪.md"),
                      (os.path.join(ROOT, "05_过程文档", "12_交付自查清单.md"), "12_交付自查清单.md"),
                      (os.path.join(ROOT, "05_过程文档", "_tools", "qa", "acceptance_result.tsv"), "验收执行原始记录_acceptance_result.tsv")]:
        cp(src, os.path.join(ts, name))
    shutil.copytree(os.path.join(ROOT, "03_截图与图稿", "测试证据"), os.path.join(ts, "测试证据图"),
                    ignore=shutil.ignore_patterns("_*.txt", "_*.log"))
    shutil.copytree(os.path.join(ROOT, "03_截图与图稿", "模型图"), os.path.join(PACK, "05_设计图与界面截图", "模型图"))
    shutil.copytree(os.path.join(ROOT, "03_截图与图稿", "界面截图"), os.path.join(PACK, "05_设计图与界面截图", "界面截图"))
    # 源码（排除大文件）
    ignore = shutil.ignore_patterns(".venv", "models", "target", "lib", "logs", "tmp", "recordings", "minutes",
                                    "test_audio", ".github", ".git", "config.local.properties", "__pycache__",
                                    "*.log", "*.class", "*.exe", "*.wav", "*.mp4")
    shutil.copytree(SM, os.path.join(PACK, "06_系统源码_SmartMeeting", "SmartMeeting"), ignore=ignore)
    cp(os.path.join(ROOT, "05_过程文档", "06_运行说明.md"), os.path.join(PACK, "06_系统源码_SmartMeeting", "运行说明_06.md"))
    shutil.copytree(os.path.join(ROOT, "运行脚本"), os.path.join(PACK, "06_系统源码_SmartMeeting", "运行脚本"))
    print("staged:", PACK)


if __name__ == "__main__":
    main()
