# -*- coding: utf-8 -*-
"""
智能会议系统 期末实训实验报告 生成脚本（python-docx 填学校模板）
- 模板：04_老师材料/武汉商学院2024级面向对象程序设计期末实训(2).docx
- 输出：02_报告/武汉商学院2024级面向对象程序设计期末实训报告_张涵_240591023.docx
- 运行：python _build_report.py  （在工作区任意位置均可，路径用绝对路径）
说明：脚本按「章节构建函数」组织，尚未就绪的素材用 exists 判断跳过并打印提示，
      全部素材就绪后一次运行生成终稿。
"""
import os, sys, datetime
from docx import Document
from docx.shared import Pt, Cm
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)                                   # 08_期末实训_智能会议系统
TEMPLATE = os.path.join(ROOT, "04_老师材料", "武汉商学院2024级面向对象程序设计期末实训(2).docx")
OUT = os.path.join(HERE, "武汉商学院2024级面向对象程序设计期末实训报告_张涵_240591023.docx")
FIG = os.path.join(ROOT, "03_截图与图稿")

sys.path.insert(0, os.path.join(ROOT, "05_过程文档", "_tools"))
from docx_kit import (insert_par, add_body, add_subhead, add_picture, add_bullets,
                      set_cell, clone_row, ensure_rows, set_col_widths, set_run_font)

doc = Document(TEMPLATE)
table_count0 = len(doc.tables)


def find_par(prefix):
    for p in doc.paragraphs:
        if p.text.strip().startswith(prefix):
            return p
    raise KeyError(prefix)


# =====================================================================
# 1. 封面表（TABLE 1）与 表 2 / 表 3
# =====================================================================
def fill_cover():
    t = doc.tables[1]
    rows = t.rows
    # 班级
    set_cell(rows[2].cells[2], "24软件工程（1）班", size=12, align="center")
    # 成员：角色A/B/C
    set_cell(rows[3].cells[1], "角色A", size=12, align="center")
    set_cell(rows[3].cells[2], "张涵 240591023", size=12, align="center")
    set_cell(rows[4].cells[0], "成员", size=12, align="center")
    set_cell(rows[4].cells[1], "角色B", size=12, align="center")
    set_cell(rows[4].cells[2], "秦永双 240591021", size=12, align="center")
    set_cell(rows[5].cells[0], "成员", size=12, align="center")
    set_cell(rows[5].cells[1], "角色C", size=12, align="center")
    set_cell(rows[5].cells[2], "滕轩 240591024", size=12, align="center")
    set_cell(rows[6].cells[2], "2026 年 12 月 20 日", size=12, align="center")
    # 专业（保留原格式，仅去掉多余空格）
    set_cell(rows[1].cells[2], "软件工程", size=12, align="center")


MODULES_IMPL = [
    ("1", "会议注册模块",
     "RegisterView 录入会员名称、密码、确认密码、联系方式（页面只读展示 用户类型=普通用户、会员开始/结束时间=—、创建时间=当前时间），"
     "提交 UserService.register 校验后写入 t_user：member_name（唯一，同时作为登录账号）、contact、user_type='NORMAL'、"
     "member_start_time / member_end_time 为 NULL、create_time=当前时间；密码以 SHA-256(salt+16 字节随机盐) 十六进制存储（PasswordUtil）。"),
    ("2", "登录模块",
     "LoginView 输入会员名称 + 密码 → UserService.login 查 t_user 并用常量时间比较校验哈希（失败统一提示「账号或密码错误」）→ 写 last_login_time "
     "→ 判断会员有效期（VIP 且已到期则回写 NORMAL 并提示续费）→ 打开 MainView 主界面（左侧导航 + 会员状态标签 + 9 位会议号/余额等概览）。"),
    ("3", "会议模块",
     "会员创建会议生成 9 位数字会议号（SCHEDULED），参会者按号加入；主持人开始会议（ONGOING）后：FFmpeg 子进程以 gdigrab 采集桌面、dshow 采集摄像头/麦克风 "
     "→ Java 按 JPEG/PCM 切帧 → UDP（28B 包头 + 1200B 分片）经内嵌 MeetingMediaServer（TCP 9527 NDJSON 信令 + UDP 9528 转发）广播给参会端 ImageView/SourceDataLine；"
     "主持人端同时用 FFmpeg 录制（桌面主画面 + 右下角摄像头画中画 + 麦克风 AAC → H.264 MP4），结束会议时向录制进程写 q 优雅收尾并落盘 recordings/meeting_{会议号}.mp4，"
     "回写 t_meeting（recording_path / recording_size / duration_sec）。"),
    ("4", "会议用户会员功能",
     "RechargeView 三张套餐卡：月会员 30 天 ¥30.00 / 季度会员 90 天 ¥68.00 / 年会员 120 天 ¥198.00（天数据任务书原文）；「立即充值」打开模拟收银台"
     "（支付方式：支付宝（模拟）/ 微信支付（模拟），不接真实支付 API）→ RechargeService.recharge 单事务：SELECT … FOR UPDATE 锁用户行 → 生成 20 位订单号"
     "（SM+yyyyMMddHHmmss+4 位随机）→ 写 t_recharge_order（PAID、before_end_time / after_start_time / after_end_time）→ 更新 t_user（user_type='VIP' 与会员起止时间："
     "未到期原到期时间顺延 +D 天；首次/已到期从支付时间 T 起算 T+D 天）→ 提交。"),
    ("5", "会议纪要模块",
     "会议结束且录制落盘后自动触发 MinutesService.generateAsync（后台单线程，不阻塞 UI）：ffmpeg 抽取 16k 单声道 wav → 调本地 Whisper 服务 "
     "POST http://127.0.0.1:8790/v1/audio/transcriptions（OpenAI Audio Transcriptions 风格 multipart，faster-whisper small 模型 CPU int8，VAD 过滤，"
     "response_format=verbose_json 取 text + segments）→ MinutesGenerator 组装纪要（标题/会议号/主持人/参会人/起止时间/录制文件/转写模型/关键词/生成时间 + "
     "[hh:mm:ss] 时间戳转写全文 + 免责声明）→ 写 minutes/meeting_{会议号}.txt（UTF-8）并 upsert t_minutes（PENDING→DONE/FAILED，含 content/keywords/file_path/"
     "word_count/transcribe_ms/model）；失败显示原因并可「重新生成」。"),
    ("6", "会议既要查询",
     "MinutesQueryView 输入关键字（空格分隔多词 AND、最多 5 词、≤30 字符；空关键字提示「请输入查询关键字」）→ MinutesService.search(userId, keyword) 校验并转义 % _ \\ "
     "→ MinutesDao.search：EXISTS (t_meeting_member … user_id=?) 数据隔离 + title/content/keywords 三列 LIKE … ESCAPE '\\' → 按时间倒序返回；列表显示命中片段（高亮）"
     "与「查看全文」（MinutesDetailView 只读全文 + 打开 txt 所在目录）；支持按会议主题、纪要正文、关键词与参会人姓名命中。"),
]

TOOLS = [
    ("开源智能 AI 接口",
     "faster-whisper 1.2.1（Whisper small 模型，本地推理，按 OpenAI Audio Transcriptions API 封装为 /v1/audio/transcriptions）；类似工具：OpenAI 官方 Whisper API（云端）、whisper.cpp、openai-whisper",
     "把会议录制的音视频转写为中文文本（带 [hh:mm:ss] 分段），作为会议纪要正文来源；WhisperProcessManager 按需拉起本地 8790 服务，配置可零改动切换云端 OpenAI 兼容接口",
     "本机离线 / 无 API Key / 音频不出本机（隐私）；数分钟级会议转写；需要 OpenAI 协议兼容以便后续切换",
     "本地 CPU 推理速度受机器限制（本机默认 CPU int8，CUDA 运行时未配）；专有名词/方言可能误识、需人工校对；不生成摘要/行动项；云端官方 API 需联网计费且本机直连超时、无 Key"),
    ("项目源码管理工具",
     "Git 2.x（本地仓库 + GitHub 公开远程仓库 zhanghanboke/SmartMeeting）；类似工具：TortoiseSVN / SVN（文档建议）、手工备份压缩包",
     "版本控制、提交历史、git log/diff 追溯、GitHub 远程托管与提交记录截图；.gitignore 排除口令、模型、exe 等大文件",
     "需要离线提交 + 远程托管 + 与既有 GitHub 账号（本机 SSH 密钥已配置）衔接；代码与文档同仓留痕",
     "Git 学习曲线略高于 SVN；GitHub 访问需 SSH（本机可用）；大文件（模型 480MB、ffmpeg 87MB）不适合入库需外置；本机未装 TortoiseSVN 故改用 Git"),
    ("面向对象语言",
     "Java 21（Temurin 21.0.12）+ JavaFX 21.0.6 + Maven 3.10.3；类似工具：Python 3.13（仅本机 Whisper 服务脚本）、Kotlin、C#",
     "语言与桌面 UI 框架：分层架构（ui/app/service/dao/model/media/whisper/util），接口+实现、模板方法（AbstractFfmpegCapture）、观察者（AppEventBus/MediaListener）、工厂（AppContext/WhisperClientFactory）；Maven 管理依赖与打包",
     "课程为「面向对象程序设计」，需体现封装/继承/多态/接口；JavaFX 界面现代可套 CSS；JDK 21 LTS 与 OpenJFX 21 匹配",
     "JavaFX 非 JDK 内置需 Maven 引入 native 依赖；桌面端不天然支持多机实时音视频（自研 UDP 转发）；JVM 冷启动与内存占用高于脚本"),
    ("音视频处理工具",
     "FFmpeg 7.1.1（CLI 子进程 + stdout 管道）；类似工具：JavaCV（bytedeco native）、JNA 绑 libav",
     "gdigrab 桌面采集 / dshow 摄像头与麦克风采集 / libx264+aac 录制 mp4 / 抽取 16k wav；FfmpegCommandBuilder 统一拼命令、4 种设备降级变体",
     "Windows 设备采集与录制、不引入大体积 native jar；ProcessBuilder 控制可靠、命令可写进报告",
     "需外部 ffmpeg.exe（交付拷贝 tools/ffmpeg/）；设备被占用/黑帧需降级处理；命令行拼错排查成本高于 API"),
    ("开发调试与测试工具",
     "IntelliJ IDEA / VS Code + JDK 21 + JUnit 5.11.4 + MySQL 9.0 命令行 + curl；类似工具：Eclipse、Postman",
     "编码、Maven 依赖管理、JUnit 单元/集成测试（85 个自动化测试）、curl 验证 Whisper 接口、SQL 核对数据",
     "Java/Maven 工程；需在无界面环境下自动化回归",
     "IDE 占内存；JUnit 不覆盖真实 UI 点击流（另需人工/截图验证）；MySQL 命令行不如可视化工具直观"),
    ("项目进度与文档工具",
     "甘特图（GanttProject / MS Project 风格，Python matplotlib 绘制）+ Markdown 设计文档 + python-docx 模板化报告；类似工具：MS Project（未安装）、GitHub Projects",
     "WBS 任务分解、计划工期与里程碑；设计文档版本化；报告按学校模板自动填充（表/图/代码截图）",
     "无 MS Project 授权；需要可复现、可进 Git 的图表与文档",
     "matplotlib 手绘甘特不如 MS Project 交互编辑；模板填充脚本需维护"),
]


def fill_module_table_and_tools():
    t2 = doc.tables[2]
    for i, (no, name, desc) in enumerate(MODULES_IMPL):
        row = t2.rows[i + 1]
        set_cell(row.cells[0], no, size=10.5, align="center")
        set_cell(row.cells[1], name, size=10.5, align="center")
        set_cell(row.cells[2], desc, size=10)
    t3 = doc.tables[3]
    # 模板有表头 + 3 个类别行；追加 3 行补充类别
    while len(t3.rows) - 1 < len(TOOLS):
        clone_row(t3, len(t3.rows) - 1)
    for i, (cat, tools, role, fit, limit) in enumerate(TOOLS):
        row = t3.rows[i + 1]
        set_cell(row.cells[0], cat, size=10, align="center")
        set_cell(row.cells[1], tools, size=9.5)
        set_cell(row.cells[2], role, size=9.5)
        set_cell(row.cells[3], fit, size=9.5)
        set_cell(row.cells[4], limit, size=9.5)
    set_col_widths(t3, [1.9, 3.4, 3.4, 3.0, 3.4])


# =====================================================================
# 2. 一、项目总体实施进度设计（after P10）
# =====================================================================
def build_progress():
    anchor = find_par("1.项目总体实施进度设计")
    p = add_body(anchor, "本项目的总体实施进度采用工作分解结构（WBS）+ 甘特图进行设计：按《系统架构设计》§11.1 的里程碑表，把 12/15 晚—12/20 的工期拆成 "
                        "17 个 WBS 任务（需求分析、架构设计、数据库、工程骨架、注册/登录、会员充值、会议信令与 UDP 转发、FFmpeg 采集、自动录制、本地 Whisper 服务、"
                        "纪要生成与查询、联调、测试、图稿与截图、报告、提交打包、缓冲），明确每项的起止时间、负责角色（A 张涵 / B 秦永双 / C 滕轩）及 5 个里程碑。"
                        "计划工期 6 天（12-15 ~ 12-20），关键路径为：媒体信令/UDP 转发 → FFmpeg 采集 → 自动录制 → Whisper 联调 → 纪要流程 → 全链路集成。")
    p = add_picture(p, os.path.join(FIG, "进度与提交痕迹", "01_项目总体实施进度甘特图.png"), width_cm=15.6,
                    caption="图 1-1 项目总体实施进度甘特图（计划工期 2026-12-15 ~ 12-20，WBS 17 项 + 5 个里程碑）")
    p = add_body(p, "里程碑与验收口径：M1 需求冻结（12/15 晚，需求规格/架构/裁决落盘）；M2 数据库就绪（12/16 上午，6 表可重复建库 + 种子账号）；"
                    "M3 媒体贯通（12/17 晚，双实例可见屏幕/摄像头/麦克风，录制 mp4 可播放）；M4 全链路联调通过（12/19 中午，注册→登录→充值→建会→开会→录制→纪要→查询一次走通）；"
                    "M5 报告定稿提交（12/20 下午）。实际执行上，借助 AI 多角色并行（需求/架构/数据/后端/媒体/前端/Whisper 服务并行推进），编码、测试与文档集中在 12-15 晚—12-16 完成，"
                    "各阶段真实时间戳见下节 git 提交记录；后续至 12/20 为验收、缓冲与提交时间。")
    return p


# =====================================================================
# 3. 二、源码和文档提交痕迹（after P11）
# =====================================================================
import subprocess


def git_info():
    def run(*args):
        return subprocess.run(["git", "-C", ROOT, *args], capture_output=True, text=True, encoding="utf-8").stdout.strip()
    oneline = run("log", "--oneline", "--date=format:%m-%d %H:%M", "--pretty=format:%h|%ad|%s")
    commits = [ln.split("|", 2) for ln in oneline.splitlines() if ln.strip()]
    files = run("ls-files")
    n_files = len([f for f in files.splitlines() if f.strip()])
    return commits, n_files


def build_trace():
    commits, n_files = git_info()
    anchor = find_par("2.源码和文档等部分的提交痕迹")
    p = add_body(anchor, "任务书建议使用 TortoiseSVN 留存源码和文档的提交痕迹。本机未安装 TortoiseSVN / SVN（实测 `which svn` 为空），按任务书「也可以使用其它工具」的口径，"
                        "改用本机已配置的 Git 2.x，并新建 GitHub 公开远程仓库 zhanghanboke/SmartMeeting（本机 SSH 密钥已通过 `ssh -T git@github.com` 验证，`git push` 成功），"
                        "将源码、SQL、设计文档、报告底稿、图稿脚本统一纳入同一仓库，按开发阶段做有意义的多次提交（源码与文档同仓留痕）。")
    summary = "、".join(f"{c[2]}" for c in commits[:12])
    p = add_body(p, f"提交历史（`git log` 真实输出，见图 2-1）：仓库已跟踪 {n_files} 个文件、累计 {len(commits)} 次提交，"
                    f"各次提交对应开发阶段：{'；'.join(f'{c[0]} {c[2]}' for c in commits[:12])}。")
    img1 = os.path.join(FIG, "进度与提交痕迹", "02_git_log_提交记录.png")
    if os.path.exists(img1):
        p = add_picture(p, img1, 15.6, "图 2-1 Git 提交记录（git log --oneline --stat 真实输出）")
    else:
        print("WARN: missing", img1)
    img2 = os.path.join(FIG, "进度与提交痕迹", "03_github_仓库页面.png")
    if os.path.exists(img2):
        p = add_picture(p, img2, 15.6, "图 2-2 GitHub 远程仓库 zhanghanboke/SmartMeeting 页面（提交历史 / 文件列表）")
    else:
        print("WARN: missing", img2)
    p = add_body(p, "远程仓库与防泄露：`.gitignore` 排除 `target/`、`lib/`、`config.local.properties`（数据库口令，仅本机）、`tools/whisper/.venv` 与 `tools/whisper/models/`"
                    "（约 320MB + 480MB 的本地工具链与模型）、`tools/ffmpeg/*.exe`（87MB×2）、运行期 `recordings/ minutes/ logs/ tmp/` 等；"
                    "入库模板 `config.properties` 的 `db.password` 留空，数据库口令只写在不入库的 `config.local.properties`。`git ls-files` 核查无 `.venv` / `models/` / `.exe` / `config.local.properties`。")
    return p


# =====================================================================
# 4. 三、系统动静态模型设计（after P12）
# =====================================================================
def build_models():
    anchor = find_par("3.系统动静态模型设计")
    m = os.path.join(FIG, "模型图")

    def fig(prev, name, cap, w=15.8):
        path = os.path.join(m, name)
        if not os.path.exists(path):
            print("WARN missing figure:", name)
            return prev
        return add_picture(prev, path, w, cap)

    p = add_body(anchor, "按「静态结构 → 动态行为」组织：系统总体结构（图 3-1）与运行结构（图 3-2）→ 用例模型（图 3-3 ~ 图 3-9）→ 类图（图 3-10 ~ 图 3-11）→ 时序图（图 3-12 ~ 图 3-15）。"
                        "全部模型图均按最终源码与数据库脚本对账绘制，图上出现的类名/方法名/表名/端口/路径都能在工程中找到对应实现。")

    # ---- 3.1 总体结构 ----
    p = add_subhead(p, "3.1 系统总体结构")
    p = add_body(p, "系统采用分层架构，顶层包 com.wbu.smartmeeting：表现层 ui（JavaFX 21.0.6，纯 Java 代码构建 10 个页面 + 会议室控制器 + CSS 主题）→ 装配层 app"
                    "（SmartMeetingApp 入口、AppContext 手工 DI/工厂、AppEventBus 观察者、MediaServerBootstrap）→ 业务层 service（UserService / RechargeService / "
                    "MeetingService / MinutesService 四个接口 + 实现，MinutesGenerator 纪要模板、KeywordExtractor 关键词提取）→ 数据访问层 dao（6 个接口 + impl.Jdbc*Dao，"
                    "全部 PreparedStatement）→ 基础设施 util（Config / DbUtil / JsonUtil / PasswordUtil / AppLogger / FxUtil / Validator / FileUtil / IdGenerator 等）。"
                    "另有两条横向子系统：会议媒体 media（protocol / server / client / capture / record / audio）与智能语音 whisper（WhisperClient 三实现 + WhisperProcessManager）。"
                    "依赖方向单向向下，ui 不写 SQL、不启进程；service 不依赖 JavaFX 组件。")
    p = fig(p, "01_系统总体结构图.png", "图 3-1 系统总体结构图（分层架构与各类清单）", 15.8)

    # ---- 3.2 运行结构 ----
    p = add_subhead(p, "3.2 系统运行结构（部署与进程视角）")
    p = add_body(p, "进程 1（首个启动的客户端）顺带内嵌 MeetingMediaServer（TCP 9527 NDJSON 信令 / UDP 9528 媒体分片转发）；进程 2…N 作为参会者经 TCP 信令 + UDP 媒体接入"
                    "（支持同机多开或局域网多机）。每个客户端自行直连 MySQL 9（smart_meeting_pro），媒体服务端不访问数据库；FFmpeg 以子进程方式承担采集（gdigrab 桌面 / "
                    "dshow 摄像头 / dshow 麦克风，stdout 管道切 MJPEG 帧与 PCM 帧）与主持人端录制（桌面 + 画中画 + 麦克风 → MP4）；Whisper 服务（Python 3.13 + faster-whisper，"
                    "127.0.0.1:8790，OpenAI 兼容接口）由 WhisperProcessManager 在首次生成纪要时按需拉起；录制文件落 recordings/、纪要落 minutes/、日志落 logs/。")
    p = fig(p, "02_系统运行结构图.png", "图 3-2 系统运行结构图（进程、端口与数据流）", 15.8)

    # ---- 3.3 用例模型 ----
    p = add_subhead(p, "3.3 系统用例模型")
    p = add_body(p, "系统边界内共 20 个用例（UC-01 ~ UC-20），按任务书 6 大模块分组：①会议注册 UC-01/02；②登录 UC-03/04/05；④会员充值 UC-06/07/08；③会议 UC-09~13；"
                    "⑤会议纪要 UC-14~16；⑥纪要查询 UC-17~20。参与者分为 普通用户（注册后默认身份）、会员用户（有效 VIP）、会议主持人（会议创建者）、参会者。"
                    "总览与 6 个模块分用例图如下：")
    p = fig(p, "03_用例总览图.png", "图 3-3 智能会议系统用例总览图（6 模块 · 20 用例 · 4 类参与者）", 15.0)
    p = fig(p, "04_用例_注册.png", "图 3-4 用户注册用例图（会议注册模块）", 14.2)
    p = fig(p, "05_用例_登录.png", "图 3-5 用户登录用例图（登录模块）", 14.2)
    p = fig(p, "06_用例_会员充值.png", "图 3-6 会员充值用例图（会议用户会员功能）", 14.6)
    p = fig(p, "07_用例_会议.png", "图 3-7 会议模块用例图（含 FFmpeg 采集与录制 <<include>>）", 14.6)
    p = fig(p, "08_用例_纪要.png", "图 3-8 会议纪要模块用例图（Whisper 转写与重新生成）", 14.2)
    p = fig(p, "09_用例_纪要查询.png", "图 3-9 会议纪要查询用例图（关键字匹配与数据隔离）", 14.2)

    # ---- 3.4 类图 ----
    p = add_subhead(p, "3.4 系统类图")
    p = add_body(p, "业务核心类图（图 3-10）体现「面向对象」的落位：4 个 Service 接口由 4 个 Impl 实现（implements），WhisperClient 接口有 OpenAiCompatibleWhisperClient 与 "
                    "MockWhisperClient 两个实现（策略可切换），MinutesServiceImpl 依赖 MinutesGenerator / KeywordExtractor / WhisperProcessManager / WhisperClientFactory；"
                    "User / RechargeOrder / Meeting / MeetingMember / Minutes / MeetingEvent 六个实体与 6 张表一一对应（组合/关联关系与多重度）。"
                    "媒体子系统类图（图 3-11）展示模板方法（AbstractFfmpegCapture 定义 start/stop 骨架，子类 ScreenCapture / CameraCapture / MicCapture 实现 buildCommand/parseStdout）、"
                    "组合（CaptureManager 组合 3 个 MediaCapture；MediaClient 聚合 SignalingChannel / UdpMediaSender / FrameReassembler；MeetingMediaServer 聚合 RoomRegistry）等。")
    p = fig(p, "10_类图_业务核心.png", "图 3-10 业务核心类图（Service 接口与实现 · 实体 · 工具与工厂）", 15.8)
    p = fig(p, "11_类图_媒体子系统.png", "图 3-11 会议媒体子系统类图（采集 / 协议 / 服务端 / 客户端 / 录制）", 15.8)

    # ---- 3.5 时序图 ----
    p = add_subhead(p, "3.5 系统时序图")
    p = add_body(p, "选取最能体现业务规则的 4 条链路绘制时序图：用户登录（图 3-12：统一失败文案、到期回写 NORMAL）、会员充值（图 3-13：单事务 + 顺延/重算两种时长算法 + 取消不落单）、"
                    "会议开始与录制结束（图 3-14：状态机 + 主持人权限 + FFmpeg 录制 q 优雅收尾 + 自动保存 mp4）、纪要生成与关键字查询（图 3-15：异步转写 + 本地 Whisper 懒启动 + "
                    "失败重试 + EXISTS 数据隔离 + LIKE 转义多词 AND）。")
    p = fig(p, "12_时序图_登录.png", "图 3-12 用户登录时序图", 14.5)
    p = fig(p, "13_时序图_会员充值.png", "图 3-13 会员充值时序图（模拟支付 · 事务 · 顺延/重算）", 15.0)
    p = fig(p, "14_时序图_会议开始与录制结束.png", "图 3-14 会议开始与录制结束（自动保存 MP4）时序图", 15.6)
    p = fig(p, "15_时序图_纪要生成与查询.png", "图 3-15 会议纪要生成与关键字查询时序图", 15.6)
    return p


if __name__ == "__main__":
    fill_cover()
    fill_module_table_and_tools()
    build_progress()
    build_trace()
    build_models()
    doc.save(OUT)
    print("saved", OUT)
