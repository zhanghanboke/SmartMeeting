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
T_ROLE = doc.tables[5]
T_SUM_AB = doc.tables[6]
T_SUM_C = doc.tables[7]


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
    set_cell(rows[3].cells[2], "秦永双 240591021", size=12, align="center")
    set_cell(rows[4].cells[0], "成员", size=12, align="center")
    set_cell(rows[4].cells[1], "角色B", size=12, align="center")
    set_cell(rows[4].cells[2], "张涵 240591023", size=12, align="center")
    set_cell(rows[5].cells[0], "成员", size=12, align="center")
    set_cell(rows[5].cells[1], "角色C", size=12, align="center")
    set_cell(rows[5].cells[2], "滕轩 240591024", size=12, align="center")
    set_cell(rows[6].cells[2], "2026 年 12 月 25 日", size=12, align="center")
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
     "MinutesQueryView 进入页面默认展示「最近纪要」（MinutesService.listRecent(userId, 20)：本人可查看的 DONE 纪要，按时间倒序最多 20 条；点「清空」或收到 MinutesReadyEvent 刷新，不再空白）；输入关键字（空格分隔多词 AND、最多 5 词、≤30 字符；空关键字提示「请输入查询关键字」）→ MinutesService.search(userId, keyword) 校验并转义 % _ \\ "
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
     "编码、Maven 依赖管理、JUnit 单元/集成/验收测试（107 个自动化测试 + 26 条验收要点）、curl 验证 Whisper 接口、SQL 核对数据",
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
    p = add_body(anchor, "本项目的总体实施进度采用工作分解结构（WBS）+ 甘特图进行设计（按课程安排的两周准备期：2026-12-11 ~ 12-25）：按《系统架构设计》§11.1 的里程碑表，把 12-11 ~ 12-25（两周，14.5 天）的计划工期拆成 17 个 WBS 任务"
                        "（需求分析、架构设计、数据库、工程骨架、注册/登录、会员充值、会议信令与 UDP 转发、FFmpeg 采集、自动录制、本地 Whisper 服务、纪要生成与查询、联调、测试、图稿与截图、报告、答辩材料与提交、缓冲），"
                        "明确每项的起止时间、负责角色（A 秦永双 组长 / B 张涵 系统实践 / C 滕轩 测试工程师）及 5 个里程碑。计划工期 14.5 天（12-11 ~ 12-25，两周），"
                        "关键路径为：媒体信令/UDP 转发 → FFmpeg 采集 → 自动录制 → Whisper 联调 → 纪要流程 → 全链路集成；同口径的项目管理网络图（单代号 AON / CPM，六参数+总时差）见图 1-2。")
    p = add_picture(p, os.path.join(FIG, "进度与提交痕迹", "01_项目总体实施进度甘特图.png"), width_cm=15.6,
                    caption="图 1-1 项目总体实施进度甘特图（计划工期 2026-12-11 ~ 12-25 · 两周，WBS 17 项 + 5 个里程碑）")
    p = add_picture(p, os.path.join(FIG, "进度与提交痕迹", "04_项目管理网络图.png"), width_cm=15.8,
                    caption="图 1-2 项目管理网络图（单代号 AON / 关键路径法 CPM：ES/EF/LS/LF + 工期 + 负责角色 + 总时差 TF；关键路径 14.5 天）")
    p = add_body(p, "网络图（对应课程 PPT「项目管理需要的工具：① 项目管理网络图 ② 项目管理甘特图」）与甘特图同口径：17 个 WBS 活动按逻辑关系（FS）连成单代号网络，正推求 ES/EF、逆推求 LS/LF、TF = LS − ES；"
                    "关键路径为 T1→T2→T4→T7→T8→T9→T11→T12→（T13 和/或 T14）→T15→T16→T17，总工期 = 1+1+1+2+2+1.5+2+1+0.75+1+0.75+0.5 = 14.5 天（与计划 12-11 ~ 12-25 两周一致）；"
                    "非关键任务总时差 T3=2.0、T5=2.0、T6=2.0、T10=2.5 天；计算脚本 _gen_network.py 实跑输出与图一致。")
    p = add_body(p, "里程碑与验收口径：M1 需求冻结（12-12 上午，需求规格/架构/裁决落盘）；M2 数据库就绪（12-14 上午，6 表可重复建库 + 种子账号）；M3 媒体贯通（12-19 晚，双实例可见屏幕/摄像头/麦克风，录制 mp4 可播放）；"
                    "M4 测试与联调通过（12-23，26 条测试要点 + 107 自动化 + 真实媒体 E2E）；M5 报告/答辩材料定稿（12-25 上午）。实际执行上，借助 AI 多角色并行（需求/架构/数据/后端/媒体/前端/Whisper 服务/测试并行推进），"
                    "核心编码、联调、测试、代码审查与材料主要于 12-15~12-18 集中完成，12-19~12-25 用于答辩材料精修、演示演练与缓冲（按两周准备期交付）；各阶段真实时间戳见下节 git 提交记录。")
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
    def _short(s, n=36):
        return s if len(s) <= n else s[:n] + "…"
    summary = "、".join(_short(c[2]) for c in commits[:12])
    p = add_body(p, f"提交历史（`git log` 真实输出，见图 2-1）：仓库已跟踪 {n_files} 个文件、累计 {len(commits)} 次提交，"
                    f"各次提交对应开发阶段：{'；'.join(f'{c[0]} {_short(c[2])}' for c in commits[:12])}。")
    img1 = os.path.join(FIG, "进度与提交痕迹", "02_git_log_提交记录.png")
    if os.path.exists(img1):
        p = add_picture(p, img1, 15.6, "图 2-1 Git 提交记录（git log --oneline --stat 真实输出）")
    else:
        print("WARN: missing", img1)
    img2 = os.path.join(FIG, "进度与提交痕迹", "03_远程仓库绑定与推送验证.png")
    if os.path.exists(img2):
        p = add_picture(p, img2, 15.2, "图 2-2 远程仓库绑定与推送验证（git remote -v / git ls-remote / git status，GitHub zhanghanboke/SmartMeeting）")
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


# -*- coding: utf-8 -*-
# ==== 以下为续接 _build_report.py 的章节构建函数（§4 模块设计 / §5 测试 / §6 问题修复 / AI 披露 / 角色与总结）====
import re as _re
from docx.shared import Cm, Pt
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.text.paragraph import Paragraph
from docx.enum.table import WD_TABLE_ALIGNMENT

FIGNO = {4: 0, 5: 0, 6: 0}


def _cap(sec, text):
    FIGNO[sec] += 1
    return "图 %d-%d %s" % (sec, FIGNO[sec], text)


def _p4(name):
    return os.path.join(FIG, "源码截图", name)


def _pa(name):
    return os.path.join(FIG, "界面截图", name)


def _pe(name):
    return os.path.join(FIG, "测试证据", name)


def _fig(prev, path, w, cap, sec):
    if not os.path.exists(path):
        print("WARN missing image:", path)
        return prev
    return add_picture(prev, path, w, _cap(sec, cap))


def par_after_table(tbl):
    p_el = OxmlElement("w:p")
    tbl._tbl.addnext(p_el)
    return Paragraph(p_el, tbl._parent)


def insert_table_after(anchor, header, rows, widths, font_size=9.0, header_size=9.0):
    t = doc.add_table(rows=1 + len(rows), cols=len(header))
    t.style = doc.styles["Table Grid"]
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    for ci, h in enumerate(header):
        set_cell(t.rows[0].cells[ci], h, size=header_size, bold=True, align="center")
    for ri, row in enumerate(rows):
        for ci, val in enumerate(row):
            set_cell(t.rows[ri + 1].cells[ci], val, size=font_size,
                     align=("center" if ci == 0 else "left"))
    for row in t.rows:
        for ci, w in enumerate(widths):
            if ci < len(row.cells):
                row.cells[ci].width = Cm(w)
    anchor._p.addnext(t._tbl)
    p = par_after_table(t)
    p.paragraph_format.space_after = Pt(2)
    return t, p


# =====================================================================
# 4. 系统设计模块（after P13）
# =====================================================================
def build_modules():
    anchor = find_par("4.系统设计模块")
    p = add_body(anchor, "按任务书 6 个模块给出「实现要点 + 核心源码截图 + 真实运行效果 / 数据库证据」。源码截图由 `05_过程文档/_tools/code_shot.py` 从最终源码按花括号配对截取（图题含真实行号）；"
                        "界面截图由 `ShotMain` 真实启动应用并按时间线驱动界面操作后对 JavaFX Scene 快照产生（A 系列 25 张）；数据库查询与 ffprobe 等终端证据（D/T 系列）全部来自真实命令输出。")
    p = add_body(p, "界面与体验迭代（报告定稿前两轮）：① 品牌与图标——以任务书封面校徽为源生成透明底校徽图标（ui/wbu_logo.png，512×512），用于窗口/任务栏图标、登录页与侧栏品牌徽章、模态窗与 Alert 图标；显示品牌「武商院智会（WBU Meet · 智能会议系统）」（工程 artifactId / Java 包名 / 启动命令不变）。"
                        "② 淡蓝主题 v3——ui/smartmeeting.css 重写为晴空淡蓝（#F2F9FF→#E8F4FF 画布、白色圆角卡片、天蓝 #38BDF8→蔚蓝 #3B82F6 渐变主色、淡蓝渐变侧栏、淡蓝极光登录页与白色卡片表单），统一表格/套餐卡/会议室/弹窗与 Alert；内联 SVG 图标库（ui/Icons.java）、页面切换淡入动画。"
                        "③ 本轮功能完善——模拟收银台三态流程（ui/CashierDialog.java，含答辩演示异常分支：正常支付 / 演示：模拟支付失败 / 演示：模拟支付超时）、会议室「本机设备」摄像头/麦克风下拉切换与底部胶囊手动开关、顶栏「会议倒计时」动态效果且会前可调会议时长（15~120 分钟下拉）、语音文件 recordings/meeting_{会议号}.wav 持久化；25 张界面截图均以新版界面真实重采。")

    # ---------- 4.1 注册 ----------
    p = add_subhead(p, "4.1 会议注册模块")
    p = add_body(p, "注册页（RegisterView）录入会员名称、密码、确认密码、联系方式，并以只读字段展示「用户类型：普通用户」「会员开始时间/结束时间：—」「创建时间：当前时间」——完整覆盖任务书要求的 6 个字段"
                    "（用户类型/会员起止由充值流程写入，页面注明）。UserServiceImpl.register 依次校验非空 → 会员名称 `^[A-Za-z][A-Za-z0-9_]{3,19}$` → 密码 `8~20 位且同时含字母数字` → 联系方式 `^1[3-9]\\d{9}$` → 两次密码一致；"
                    "重名由唯一键 `uk_member_name` 冲突映射为「该会员名称已被注册，请更换」。密码用 PasswordUtil：16 字节 SecureRandom 盐，`password_hash = hex(SHA-256(salt + 明文))`，与建库脚本的 MySQL `SHA2(CONCAT(salt,明文),256)` 同口径（种子账号用 python hashlib 校验一致）。")
    p = _fig(p, _p4("S01_UserServiceImpl_register.png"), 13.4, "UserServiceImpl.register() 注册校验与写库（真实源码）", 4)
    p = _fig(p, _p4("S03_PasswordUtil_hash.png"), 12.2, "PasswordUtil — SHA-256(salt+明文) 哈希与常量时间校验", 4)
    p = _fig(p, _pa("A03_注册页_完整字段.png"), 15.2, "注册页运行效果（含用户类型/会员起止/创建时间只读展示）", 4)
    p = _fig(p, _pa("A04_注册成功_提示弹窗.png"), 8.2, "注册成功提示弹窗", 4)
    p = _fig(p, _pa("A04b_注册成功_回登录页回填会员名称.png"), 15.2, "注册成功返回登录页并自动回填会员名称", 4)
    p = _fig(p, _pe("D01_t_user用户会员表.png"), 15.4, "t_user 真实数据（zhanghan01 注册时 NORMAL、会员时间 NULL、create_time 有值）", 4)

    # ---------- 4.2 登录 ----------
    p = add_subhead(p, "4.2 登录模块")
    p = add_body(p, "LoginView 输入会员名称与密码 → UserServiceImpl.login：按 member_name 查 t_user（账号不存在与密码错误统一回报「账号或密码错误」，防账号枚举）→ PasswordUtil.verify 常量时间比较 → 写 last_login_time → "
                    "有效期判定：若 `user_type='VIP'` 且 `member_end_time < now`，回写 `user_type='NORMAL'` 并返回 `expired=true` 与「您的会员已于 … 到期，续费后可创建会议」；有效会员提示「会员有效期至 …」；普通用户提示「普通用户（可加入会议，创建会议需开通会员）」→ 通过 ViewNavigator 打开 MainView 主界面"
                    "（左侧导航 6 项 + 顶部/侧栏身份徽标 + 退出登录）。登录失败在第 1 步以红色标签就地提示，不弹窗。")
    p = _fig(p, _p4("S02_UserServiceImpl_login.png"), 13.2, "UserServiceImpl.login() 登录校验与会员到期降级（真实源码）", 4)
    p = _fig(p, _pa("A01_登录页.png"), 15.2, "登录页运行效果（左侧品牌区 + 表单 + 底部数据库/媒体服务状态条）", 4)
    p = _fig(p, _pa("A02_登录失败_账号或密码错误.png"), 15.2, "登录失败提示「账号或密码错误」", 4)
    p = _fig(p, _pa("A05_主界面_我的会议_普通用户空状态.png"), 15.2, "普通用户（demo01）登录成功进入主界面——我的会议空状态与普通用户身份标签", 4)
    p = _fig(p, _pa("A08_主界面_我的会议_会员.png"), 15.2, "会员（zhanghan01）登录主界面——我的会议列表（会议号/状态/角色/时间/时长或录制状态）", 4)

    # ---------- 4.3 会议 ----------
    p = add_subhead(p, "4.3 会议模块（FFmpeg 音视频/屏幕共享 + 自动录制保存）")
    p = add_body(p, "会议状态机 SCHEDULED → ONGOING → ENDED：仅有效会员可创建会议（否则 MEMBER_REQUIRED，界面弹窗引导去充值）；会议号为 9 位纯数字 `^[1-9]\\d{8}$` 全库唯一；参会者按号加入幂等（重复加入清 leave_time 不新增成员行）；"
                    "仅主持人可执行开始/结束（UI 按角色禁用 + 业务层 assertHost 双重校验）；启动时 `recoverAbnormalMeetings()` 对遗留 ONGOING 置 ENDED + `abnormal_flag=1` 并按文件 >50KB 回写录制状态。")
    p = add_body(p, "媒体链路（scenario：同机双实例或局域网多机）：内嵌 `MeetingMediaServer` 监听 TCP 9527（NDJSON 信令：AUTH/CREATE/JOIN/START/END/MEDIA_STATE/HEARTBEAT…）与 UDP 9528（28 字节包头 magic=\"SM\" + 房间/发送者/媒体类型/帧序号/分片序号 + 1200B 分片）；"
                    "主持人端 CaptureManager 以 FFmpeg 子进程采集：`gdigrab` 桌面 1280×720 MJPEG 8fps、`dshow` 摄像头 640×360 MJPEG、`dshow` 麦克风 16kHz s16le PCM → Java 依 SOI/EOI 切 JPEG 帧、按 3200B 切 PCM 帧 → UDP 分片发送 → 服务端单播转发 → 参会端 `FrameReassembler` 重组后交 JavaFX ImageView / AudioPlayer 播放；"
                    "`AbstractFfmpegCapture` 以模板方法（start() 定骨架，子类实现 buildCommand/parseStdout）统一三路采集。")
    p = add_body(p, "录制：主持人点「开始会议」后自动 `RecordingService.start()` 启动 FFmpeg 录制进程（桌面主画面 1280×720 + 右下角摄像头画中画 320×180 overlay + 麦克风 AAC，libx264 veryfast / +faststart，上限 7200s，无摄像头/麦克风自动降级变体）；"
                    "结束时 `stopAndWait()` 向 stdin 写 `q` 优雅收尾（MP4 moov 落盘），waitFor 8s 超时 `taskkill /F /T` 兜底；随后 `markRecording(SAVED, recordings/meeting_{会议号}.mp4, 字节数, 时长)` 回写 `t_meeting` 并触发纪要生成。")
    p = add_body(p, "本轮补强（对照课程 PPT「JavaFX 前端动态效果：包括屏幕共享，倒计时效果实现」与设备需求）：① 会议室顶栏新增「会议倒计时」动态胶囊——按实际开始时间从配置 meeting.countdown.seconds（默认 3600s）每秒倒计时，剩余 ≤300s 或超时切换警示色（countdown-chip / countdown-warn）；会议右侧信息面板提供「会议时长」下拉（15/30/45/60/90/120 分钟 + 配置默认），仅主持人在待开始状态可调，开始后按所选时长倒计时并锁定；"
                    "② 右侧新增「本机设备」面板：摄像头 / 麦克风 ComboBox 候选来自 ffmpeg -list_devices（DeviceDetector.detect()），可「刷新」重新探测；切换设备时若该路正在采集，CaptureManager.updateDeviceInfo() 停旧 FFmpeg 进程并用新设备重启（未开启的那一路仅记录、下次打开生效）；"
                    "③ 底部「摄像头 / 麦克风」胶囊开关主持人/参会者均可随时手动开/关（屏幕共享仍仅主持人），独立验证 DeviceSwitchCheck 实测：手动开→出帧（56/74 帧）、关→停帧（新增 0）、再开→恢复出帧（42/24 帧）；摄像头 OBS Virtual Camera→ToDesk Camera（新增 81 帧）、麦克风 麦克风阵列→LenovoMicrophone（新增 74 帧）切换均 PASS。")
    p = add_body(p, "本端自预览（V3.2，修复「屏幕共享看不到画面」）：MediaClient 发送屏幕/摄像头帧时同时通过本地回显（配置 media.localPreview=true，默认开）交给本机 UI 显示——主持人/开启摄像头的参会者自己也能在会议室主画面与右下角看到实时画面，不再只显示「本端不回显」占位；音频不回放（避免啸叫）；远端参会者照常接收 UDP 转发帧。截图 A10/A11 已更新为主机本端真实屏幕共享预览 + 摄像头画中画。另附局域网多机联机说明（§05_过程文档/11 与轻量客户端包）用于三台电脑联机演示。")
    p = _fig(p, _p4("S05a_MeetingServiceImpl_createMeeting.png"), 13.4, "MeetingServiceImpl.createMeeting() 会员门槛 + 9 位会议号生成（真实源码）", 4)
    p = _fig(p, _p4("S05b_MeetingServiceImpl_joinByNo.png"), 12.6, "MeetingServiceImpl.joinByNo() 按会议号加入（幂等）", 4)
    p = _fig(p, _p4("S06a_MeetingServiceImpl_start.png"), 12.0, "MeetingServiceImpl.start() 主持人权限 + 状态机 SCHEDULED→ONGOING", 4)
    p = _fig(p, _p4("S06b_MeetingServiceImpl_end.png"), 12.4, "MeetingServiceImpl.end() ONGOING→ENDED + 时长回写", 4)
    p = _fig(p, _p4("S07_FfmpegCommandBuilder_recording.png"), 12.8, "FfmpegCommandBuilder.recording() 桌面+画中画+麦克风 → MP4 命令构造（含设备降级变体）", 4)
    p = _fig(p, _p4("S08_AbstractFfmpegCapture_template.png"), 12.8, "AbstractFfmpegCapture 模板方法（start() 骨架 + 子类 buildCommand/parseStdout）", 4)
    p = _fig(p, _p4("S09_RecordingService_stopAndWait.png"), 12.4, "RecordingService.stopAndWait() 写 q 优雅收尾 + taskkill 兜底 + 落盘校验", 4)
    p = _fig(p, _p4("S10_PacketCodec_fragments.png"), 12.4, "PacketCodec 28 字节包头 + 1200B 分片编码（UDP 媒体协议）", 4)
    p = _fig(p, _pa("A06_创建会议页_普通用户.png"), 15.2, "创建会议页（普通用户视角：会员状态条 + 说明）", 4)
    p = _fig(p, _pa("A07_非会员创建会议被拦截_弹窗.png"), 10.5, "普通用户创建会议被拦截弹窗（去充值 / 取消）", 4)
    p = _fig(p, _pa("A09_会议创建成功_9位会议号弹窗.png"), 11.5, "会议创建成功弹窗（9 位会议号 + 复制 + 进入会议室）", 4)
    p = _fig(p, _pa("A10_会议室_待开始_主持人视角.png"), 15.4, "会议室——待开始（本机摄像头已自预览显示在右下角；右侧「本机设备」下拉与刷新、会议时长可调、成员列表、底部控制条）", 4)
    p = _fig(p, _pa("A11_会议室_进行中_录制中_屏幕共享与摄像头.png"), 15.4, "会议室——进行中（主画面=本端共享屏幕实时预览、右下=摄像头画中画、顶栏倒计时、共享/摄像头/麦克风胶囊、录制中计时）", 4)
    p = _fig(p, _pa("A12_会议室_已结束_录制已保存.png"), 15.4, "会议室——已结束（录制已保存并自动触发纪要生成）", 4)
    p = _fig(p, _pa("A13_会议室_已结束_纪要已生成_只读.png"), 15.4, "会议室（只读）——已结束会议可查看纪要状态并进入纪要全文", 4)
    p = _fig(p, _pe("T01_ffprobe实录mp4与产物文件.png"), 15.2, "真实录制 MP4 的 ffprobe 校验（h264 1280×720 15fps + aac 48kHz，10.27s，612,643B）与 recordings/minutes 产物", 4)

    # ---------- 4.4 会员充值 ----------
    p = add_subhead(p, "4.4 会议用户会员功能（会员充值）")
    p = add_body(p, "三档套餐按任务书原文天数：月会员 30 天 ¥30.00、季度会员 90 天 ¥68.00、年会员 120 天 ¥198.00（年会员 120 天照抄原文，报告注明；季度卡带「推荐」角标）。点击「立即充值（模拟支付）」打开现代化「模拟收银台」（ui/CashierDialog.java，不接入真实支付 API、不产生真实扣款），把模拟支付做成贴近真实在线支付的流程与状态反馈："
                    "【选支付方式】订单摘要（商品 / 会员到期 / 应付金额）+ 支付宝（模拟）/ 微信支付（模拟）单选卡片 + 15:00 支付倒计时（归零→支付超时，订单不创建）；确认支付后进入【支付处理中】进度环 + 3 步状态（1/3 创建订单并锁定会员账户 → 2/3 请求支付渠道 → 3/3 等待支付结果确认，处理中禁止关闭窗口）；"
                    "后台调用 RechargeService.recharge 单事务（FOR UPDATE 锁行 → 按 T/D 计算顺延或重算 → 20 位订单号撞号重试 → INSERT t_recharge_order → UPDATE t_user → commit）→ 成功切【支付成功】回执（订单号、模拟交易流水号 21 位 ALI/WXP+订单后 18 位、支付方式、实付金额、支付时间、会员套餐·有效期至、支付状态 已支付(PAID)·即时到账）；"
                    "失败 / 超时 / 系统异常切【支付失败 / 支付超时】（未扣款、无会员变更，可「重新支付」或「关闭」）；另设「演示分支」下拉（正常支付（默认）/ 演示：模拟支付失败 / 演示：模拟支付超时）供答辩演示异常反馈（走同样处理进度后进入失败/超时态，不落单不扣款）；选单阶段取消或关窗→不落单。充值记录表新增「状态」列（PAID→已支付），成功后在页面顶部显示含订单号与状态的绿色成功条并刷新身份与最近充值记录。")
    p = _fig(p, _p4("S04_RechargeServiceImpl_recharge_a.png"), 13.2, "RechargeServiceImpl.recharge() 前段：校验 → 事务开启 → FOR UPDATE 锁行 → 有效期计算", 4)
    p = _fig(p, _p4("S04_RechargeServiceImpl_recharge_b.png"), 13.0, "RechargeServiceImpl.recharge() 后段：订单号重试写入 → 更新 t_user → commit / rollback", 4)
    p = _fig(p, _pa("A17_会员充值页_普通用户三档套餐.png"), 15.4, "会员充值页（身份条 + 三档套餐卡（季度带「推荐」角标）+ 立即充值（模拟支付））", 4)
    p = _fig(p, _pa("A18_模拟收银台_选择支付方式.png"), 11.8, "模拟收银台——订单摘要 + 支付宝（模拟）/ 微信支付（模拟）单选卡片 + 15:00 支付倒计时 + 确认支付/取消", 4)
    p = _fig(p, _pa("A18b_支付处理中_进度.png"), 11.8, "支付处理中——进度环 + 3 步状态（创建订单并锁定账户 → 请求支付渠道 → 等待支付结果确认，不可关闭）", 4)
    p = _fig(p, _pa("A19_支付成功_回执.png"), 11.8, "支付成功回执——订单号 / 模拟交易流水号 / 支付方式 / 实付金额 / 支付时间 / 会员套餐与有效期 / 支付状态", 4)
    p = _fig(p, _pa("A19b_支付失败_演示分支.png"), 11.8, "演示异常分支——「演示：模拟支付失败」时支付失败态（未扣款、未落单，可「重新支付」或「关闭」）", 4)
    p = _fig(p, _pa("A20_充值后_会员生效与最近充值记录.png"), 15.4, "充值完成：页面成功条（含订单号与已支付状态）与最近充值记录（新增「状态」列：已支付）", 4)
    p = _fig(p, _pe("D02_t_recharge_order充值订单表.png"), 15.4, "t_recharge_order 真实数据（3 单：月 30 天→季度 90 天顺延→年 120 天重算，金额 30.00/68.00/198.00）", 4)

    # ---------- 4.5 会议纪要 ----------
    p = add_subhead(p, "4.5 会议纪要模块（本地 Whisper 转写 + 持久化）")
    p = add_body(p, "会议结束且录制落盘后，MinutesService.generateAsync(会议号) 先 upsert t_minutes 为 PENDING，再把任务提交到单线程后台池（不占 UI 线程）：①校验 recording_path 文件存在且 >50KB → ②FFmpeg `-vn -ac 1 -ar 16000 -c:a pcm_s16le` 抽 wav（超时 120s）→ "
                    "③`WhisperProcessManager.ensureRunning()`：`GET /health` 1s 超时，不通且 `whisper.autoStart=true` 时用 ProcessBuilder 拉起 `tools/whisper/.venv/Scripts/python.exe whisper_server.py`（自动探测 .venv，注入 HF_ENDPOINT 等环境变量），2s 轮询最多 120s，"
                    "**健康判据 HTTP 200 且 loaded==true** → ④`OpenAiCompatibleWhisperClient.transcribe(wav, \"zh\")`：JDK HttpClient multipart POST `/v1/audio/transcriptions`（OpenAI 兼容，response_format=verbose_json），解析 text+segments；5xx/超时重试 1 次；"
                    "返回 `suspicious=true`（静音/低信噪比幻觉）时拒收 → 「未识别到有效语音内容」FAILED → ⑤`MinutesGenerator.build()` 组装纪要文本（标题/会议号/主持人/参会人/起止时间/录制文件/转写模型/关键词/生成时间 + 分隔线 + 【转写全文】+ `[hh:mm:ss]` 时间戳行 + 免责声明；"
                    "关键词由 KeywordExtractor 取 2~4 字 n-gram top8 并**前置参会人姓名**）→ 写 `minutes/meeting_{会议号}.txt`（UTF-8）→ upsert t_minutes(DONE, content/keywords/file_path/word_count/transcribe_ms/model) → 发布 MinutesReadyEvent → UI 刷新。失败写 FAILED+error_msg，主持人可在纪要详情/会议室「重新生成纪要」（retry_count+1）。")
    p = add_body(p, "本地 Whisper 服务（`tools/whisper/whisper_server.py`）：Python 3.13 + Flask 3.1.3 + faster-whisper 1.2.1，GET /health + POST /v1/audio/transcriptions（multipart：file/model/language/response_format=json|text|verbose_json），模型 small 本地离线加载（tools/whisper/models，464MB），CPU int8 推理、VAD 过滤、串行锁；"
                    "实测 20.00s 中文语音 3.11s（RTF 0.16）、18.85s 2.95s（RTF 0.16），本机 RTX 4060 因未装 CUDA 运行时回落 CPU（配置可切）。")
    p = add_body(p, "语音文件持久化（任务书技术栈「FFmpeg 采集并生成 MP4 和语音文件」）：MinutesServiceImpl.extractAudio 将 16k 单声道 s16le wav 直接输出到 recordings/meeting_{会议号}.wav（不再按临时文件删除），与 recordings/meeting_{会议号}.mp4 同目录保留，可独立回放或重新转写；纪要 txt 仍写 minutes/meeting_{会议号}.txt、转写正文入库 t_minutes。实测截图流程（会议 753350170）已生成 meeting_753350170.mp4 与 meeting_753350170.wav。")
    p = _fig(p, _p4("S11a_MinutesServiceImpl_generateAsync.png"), 12.8, "MinutesServiceImpl.generateAsync() 异步入口（PENDING → 后台提交 → 去重）", 4)
    p = _fig(p, _p4("S11b_MinutesServiceImpl_runTask_a.png"), 12.2, "runTask() 前段：录制文件校验 + FFmpeg 抽 16k 单声道 wav", 4)
    p = _fig(p, _p4("S11b_MinutesServiceImpl_runTask_b.png"), 13.0, "runTask() 后段：Whisper 就绪 → 转写 → 组装纪要 → 写 txt → upsert DONE → 事件", 4)
    p = _fig(p, _p4("S12_OpenAiCompatibleWhisperClient_transcribe_a.png"), 12.2, "OpenAiCompatibleWhisperClient.transcribe() 构造 multipart 请求", 4)
    p = _fig(p, _p4("S12_OpenAiCompatibleWhisperClient_transcribe_b.png"), 13.0, "转发请求、失败重试 1 次、解析 text + segments（秒→毫秒）", 4)
    p = _fig(p, _p4("S13_whisper_server_transcriptions_a.png"), 12.2, "whisper_server.py — POST /v1/audio/transcriptions 参数校验与落临时文件", 4)
    p = _fig(p, _p4("S13_whisper_server_transcriptions_b.png"), 13.0, "whisper_server.py — 懒加载模型、faster-whisper 推理、按 response_format 返回", 4)
    p = _fig(p, _pa("A14_纪要详情_全文查看.png"), 15.4, "纪要详情窗口（抬头元数据 + 关键词 + 只读全文【转写全文】+ 重新生成/打开目录）", 4)
    p = _fig(p, _pe("T02_纪要文本文件内容.png"), 15.4, "minutes/meeting_297706542.txt 全文（14 字段抬头 + 关键词前置参会人 + [hh:mm:ss] 正文 + 免责声明）", 4)
    p = _fig(p, _pe("T03_Whisper服务health与转写日志.png"), 15.6, "本地 Whisper 服务 /health（loaded=true）与真实转写日志（audio=20.00s 推理=3.11s RTF=0.16）", 4)
    p = _fig(p, _pe("D04_t_minutes会议纪要表.png"), 15.2, "t_minutes 真实数据（静音场 FAILED 护栏 / 语音场 DONE word=122 2952ms / 重试 retry_count=1 DONE）", 4)

    # ---------- 4.6 纪要查询 ----------
    p = add_subhead(p, "4.6 会议纪要查询模块")
    p = add_body(p, "进入页面（及点「清空」、停留在页面时收到 MinutesReadyEvent）默认展示「最近纪要」——调用 MinutesService.listRecent(userId, 20)（复用 search 的 SQL：status='DONE' + EXISTS 数据隔离 + create_time DESC，取前 20 条），列表顶部显示「最近 N 条（未输入关键字）」，无需先输关键字即可看到本人可查看的纪要。输入关键字（空格分隔多词 AND、最多 5 词、总长 ≤30 字）点「查询」→ MinutesService.search(userId, keyword)：校验并提示「请输入查询关键字」「关键字不能超过 30 个字符」「关键字最多 5 个」；"
                    "对每个词转义 `\\` `%` `_` 包装为 `%词%`；`MinutesDao.search` 以 `status='DONE' AND EXISTS(SELECT 1 FROM t_meeting_member m WHERE m.meeting_id=t_minutes.meeting_id AND m.user_id=?)` 做数据隔离，"
                    "`(title LIKE ? ESCAPE '\\' OR content LIKE ? ESCAPE '\\' OR keywords LIKE ? ESCAPE '\\')` 逐词 AND，ORDER BY create_time DESC LIMIT 50。"
                    "结果表展示会议主题/会议号/会议时间/关键词/摘要片段（高亮匹配词）/状态，双击或「查看全文」进入纪要详情（A14）；无结果显示空状态「未找到包含『…』的会议纪要，请更换关键字后重试」；"
                    "因生成时把参会人姓名前置写入 keywords，输入参会人姓名也能命中。"
                    "【2026-12-18 体验补强 UX-01】此前本页初始为空列表、必须输入关键字点查询才有内容，会议室「稍后在纪要查询查看」提示语易让人误以为纪要为空白；现改为进入页面自动加载「最近纪要」：MinutesService.listRecent(userId, 20) 复用 `MinutesDao.search` 同一 SQL（status='DONE' + EXISTS 隔离 + create_time DESC）取前 20 条，新纪要生成完成（MinutesReadyEvent）自动刷新、点「清空」回到最近纪要；空关键字点「查询」仍提示「请输入查询关键字」且列表不变，TC-24 口径不变；会议室纪要状态栏提示同步改为「完成后会出现在纪要查询最近列表里」。")
    p = _fig(p, _p4("S14a_MinutesServiceImpl_search.png"), 12.8, "MinutesServiceImpl.search() 关键字校验 / 转义 / 拆词（AND）", 4)
    p = _fig(p, _p4("S14b_JdbcMinutesDao_search.png"), 13.0, "JdbcMinutesDao.search() 多词 AND + EXISTS 数据隔离 + LIKE 转义 + LIMIT 50", 4)
    p = _fig(p, _pa("A15_纪要查询_关键字命中.png"), 15.4, "纪要查询——输入「答辩」命中（关键词列含参会人姓名、摘要片段高亮）", 4)
    p = _fig(p, _pa("A16_纪要查询_无结果空状态.png"), 15.4, "纪要查询——无结果空状态（如输入「量子计算」）", 4)
    return p


# =====================================================================
# 5. 系统测试模块（after P14 + fill TABLE 4）
# =====================================================================
def _test_rows_from_md():
    md = open(os.path.join(ROOT, "05_过程文档", "07_测试用例执行记录.md"), encoding="utf-8").read()
    out = []
    for ln in md.splitlines():
        if _re.match(r"^\|\s*\d{2}\s*\|", ln):
            cells = [c.strip() for c in ln.strip().strip("|").split("|")]
            if len(cells) == 8:
                out.append(cells)
    return out


def build_tests():
    anchor = find_par("5.系统测试模块")
    p = add_body(anchor, "测试环境：Windows 11 · Temurin JDK 21.0.12 · Maven 3.10.3 · JavaFX 21.0.6 · MySQL 9.0.1（库 smart_meeting_pro，6 表）· FFmpeg 7.1.1 · 本地 Whisper 服务 127.0.0.1:8790（faster-whisper 1.2.1 + small 模型，CPU int8，实测 RTF≈0.16，20s 音频约 3.1s）。"
                        "测试策略分四层：① JUnit 5 单元/集成测试 19 个测试类 107 例（含真库 BackendIntegrationTest 6 场景、media 5 类 21 例、Whisper 客户端/进程管理/多部分构建等）；② 服务层验收执行器 AcceptanceRunner 按 26 条测试要点逐条断言（真库/真文件）；"
                        "③ 真实媒体 E2E：同 JVM 内嵌 MeetingMediaServer + 主持人/参会者 2 个 MediaClient + 真实 FFmpeg 采集（gdigrab 桌面 / OBS Virtual Camera / 麦克风阵列）→ 自动录制 → ffprobe → 本地 Whisper 转写 → 纪要 txt/入库/检索；"
                        "④ 界面级：ShotMain 真实启动应用驱动操作并采集 25 张界面截图。")
    p = add_subhead(p, "5.1 系统测试执行表（26 条测试要点 · 8 列）")
    p = add_body(p, "下表逐条给出真实执行结果（原始记录 `05_过程文档/_tools/qa/acceptance_result.tsv`，27 条断言记录全部 PASS；详细版见 `05_过程文档/07_测试用例执行记录.md`，缺陷台账见 `08_缺陷跟踪.md`）。「是否修复」列："
                    "「—（首轮通过）」表示首次执行即通过；TC-19 备注中说明首轮静音护栏观察与输入调整；D-01~D-04 为单元测试阶段发现并修复后复测通过（见第 6 章）。")

    t4 = doc.tables[4]
    rows = _test_rows_from_md()
    ensure_rows(t4, len(rows), 1)
    for ri, cells in enumerate(rows):
        row = t4.rows[ri + 1]
        for ci in range(8):
            set_cell(row.cells[ci], cells[ci], size=8.6, align=("center" if ci in (0, 5, 6) else "left"))
    set_col_widths(t4, [0.85, 1.65, 3.3, 3.0, 2.9, 1.05, 1.3, 1.45])

    p2 = par_after_table(t4)
    p2 = add_subhead(p2, "5.2 测试统计与结论")
    p2 = add_body(p2, "26 条测试要点 TC-01~TC-26 全部通过（26/26）；JUnit 自动化 107/107 通过（BUILD SUCCESS）；验收断言 27 条记录全 PASS；真实媒体 E2E：参会端收到屏幕/摄像头帧 397 帧、音频帧 63 帧，真实录制 mp4 612,643B（h264 1280×720 15fps + aac 48kHz，10.27s），"
                        "含语音测试 mp4 转写 DONE（3.2s，word_count=122，transcribe_ms=2952，model=small），停 Whisper 服务后 FAILED 提示「无法连接转写服务，请确认本地 Whisper 服务已启动」、重启服务 retry 后 DONE（retry_count=1）；"
                        "界面 25 张截图覆盖登录、注册、主界面、普通用户拦截、会议室待开始/进行中录制中/已结束、纪要只读与详情、充值页/收银台/成功提示、查询命中/无结果、个人中心等。")
    p2 = _fig(p2, _pe("T04_mvn_test_107全通过.png"), 13.0, "mvn -o test 真实输出：19 个测试类 107 个用例全部通过（BUILD SUCCESS，12.70s）", 5)
    return p2


# =====================================================================
# 6. 系统问题修复（after P15）
# =====================================================================
def build_fixes():
    anchor = find_par("6.系统问题修复")
    p = add_body(anchor, "修复流程：测试/联调发现 → 登记缺陷（编号/关联用例/严重级/现象/根因）→ 定位修复 → 回归复测（同一用例重跑 + 相关测试类整体重跑）→ 关闭。本轮开发共登记产品缺陷 4 个（D-01~D-04，全部已修复并复测通过），"
                        "另有环境/治理问题 5 项（E-01~E-05）与执行器/口径观察 4 项（D-05~D-08），详见 `05_过程文档/08_缺陷跟踪.md` 与 `AI使用记录/05_调试过程与缺陷台账.md`。")
    p = add_subhead(p, "6.1 缺陷汇总表")
    rows = [
        ["D-01", "TC-19", "S2 高", "KeywordExtractorTest 8 例全部 ExceptionInInitializerError: duplicate element「不过」→ 类初始化失败（纪要关键词提取不可用）",
         "KeywordExtractor 静态初始化 `Set.of(...)` 停用词表含重复词「不过」→ 改为去重初始化（Set.copyOf(List.of(...))）；复测 8/8 通过"],
        ["D-02", "TC-21", "S3 中", "MultipartBodyBuilderTest.bodyStructure 失败：`应以 --boundary CRLF 开头 expected true but was false`",
         "multipart 起始边界行与断言口径不一致 → 统一 MultipartBodyBuilder 起始边界与断言；复测 5/5 通过"],
        ["D-03", "TC-19/20", "S2 高", "OpenAiCompatibleWhisperClientTest.healthRequiresLoadedTrue 失败：/health 200+loaded=false 时 health() 仍返回 true（模型加载中会被误判就绪）",
         "health() 改为 HTTP 200 且 loaded==true 才健康（与 WhisperProcessManager 轮询口径一致）；复测 8/8、全量 107/107 通过"],
        ["D-04", "日志/非功能", "S3 中", "RollingFileHandlerTest.writesToExactFileName 失败：断言期望日志行带类名，实际 `12-15 18:09:53.045 INFO [main] writes - ...`",
         "统一 LogFormatter 输出与断言口径；RollingFileHandlerTest 4/4 通过、全量 107/107"],
        ["D-05", "TC-19", "非缺陷（护栏）", "真实麦克风实录静音（mean −58.2dB）→ Whisper 返回 suspicious → 纪要 FAILED「未识别到有效语音内容」",
         "判定为静音护栏正常生效；验收改用含中文语音测试录制 mp4 验证 DONE 链路；护栏保留并在 TC-19/06_运行说明中说明"],
    ]
    t, p = insert_table_after(p, ["缺陷号", "关联用例", "级别", "现象与根因", "修复与复测结果"], rows,
                              [1.2, 1.35, 1.25, 6.3, 6.5], font_size=8.6, header_size=9.0)

    p = add_subhead(p, "6.2 修复后代码与复测证据")
    p = add_body(p, "D-01（KeywordExtractor 静态初始化失败）：根因是 `Set.of(...)` 不允许重复元素，而停用词表字面量中「不过」出现两次，类初始化抛 IllegalArgumentException 导致所有 `KeywordExtractorTest` 用例 `NoClassDefFoundError`。"
                    "修复为去重初始化后：修复后代码见下图，专项复测 4 个测试类 25 个用例全部通过、全量 `mvn -o test` 107/107 通过。")
    p = _fig(p, _p4("S15_KeywordExtractor_stopwords_fixed.png"), 12.4, "D-01 修复后：KeywordExtractor 停用词表去重初始化（Set.copyOf(List.of(...))）", 6)
    p = add_body(p, "D-02（Multipart 起始边界断言不一致）：核对 RFC 7578 multipart 格式与 OpenAI multipart 服务端解析，统一构建器每段以 `--boundary\\r\\n` 起头、最终 `--boundary--\\r\\n` 结束的口径并按此修正断言，`MultipartBodyBuilderTest` 5/5 通过（其后被本地 Whisper 真实调用验证）。")
    p = add_body(p, "D-03（Whisper 就绪判据）：服务启动后模型预加载需要数秒，期间 `/health` 返回 200 但 `loaded=false`；旧 `health()` 只看状态码会把「加载中」误判就绪导致转写失败。修复后 `health()` 解析 JSON，仅 `loaded=true` 才健康（实现见下图），"
                    "`OpenAiCompatibleWhisperClientTest` 8/8 通过；运行期 `WhisperProcessManager` 轮询同口径，实测冷启动 ~2s 内就绪。")
    p = _fig(p, _p4("S16_WhisperClient_health_fixed.png"), 12.6, "D-03 修复后：OpenAiCompatibleWhisperClient.health() 要求 HTTP 200 且 loaded==true", 6)
    p = add_body(p, "D-04（日志文件名/类名断言口径）：`RollingFileHandler` 固定写 `logs/smartmeeting.log` 并按 5MB 滚动（.1/.2 保留 3 个），`LogFormatter` 行格式与测试断言统一后 4/4 通过。"
                    "复测汇总（下图）：`KeywordExtractorTest 8` + `MultipartBodyBuilderTest 5` + `OpenAiCompatibleWhisperClientTest 8` + `RollingFileHandlerTest 4` = 25/25 通过，BUILD SUCCESS。")
    p = _fig(p, _pe("T05_缺陷修复复测_25全通过.png"), 13.2, "D-01~D-04 修复后专项复测：4 个测试类 25 个用例全部通过（BUILD SUCCESS）", 6)
    p = add_body(p, "D-05（静音护栏）与 D-06（执行器外键清理）：前者确认为设计护栏（避免 Whisper 在静音上复读幻觉），保留并写入运行说明；后者为验收脚本清理顺序问题，先删 t_meeting_member/t_meeting_event 再删 t_meeting 后通过。"
                    "结论：无遗留阻断缺陷；26 条测试要点最终全部通过，107 个自动化测试全绿。")
    return p


# =====================================================================
# AI 辅助实践披露（after P16）
# =====================================================================
def build_ai():
    anchor = find_par("**：如果使用AI辅助工具")
    p = add_body(anchor, "【使用的 AI 工具与方式】本次实践全程使用 WorkBuddy 桌面端（AI 智能体），加载「全栈架构交付专家团」专家编排：由主理人（首席交付架构师角色）先向本人澄清需求（Phase 0），再按「需求规格 → 系统架构 → 数据库/后端核心/会议媒体/前端界面/本地 Whisper 服务 → 测试与交付」调度多个专业子 Agent 并行产出，主理人负责冲突裁决、真实编译运行测试、截图取证与报告汇编。"
                        "实际调度的角色包括：场景产品策略师（需求规格 01）、系统架构师（架构 02 + 媒体子系统 39 类 + 类图/时序图）、数据建模工程师（DDL/建库 04）、后端服务工程师（util/model/dao/service/whisper）、前端体验工程师（ui 10 页面 + 控制器 + CSS）、智能体应用工程师（本地 Whisper 服务）、部署运维工程师（README/运行脚本）、测试验收工程师（测试设计）。全过程交互留档在随报告提交的 `05_过程文档/AI使用记录/`（01 需求澄清、02~04 各阶段完整提示词与返回、05 调试台账、95 差异评价）。")
    p = add_body(p, "【完整提示词与返回结果】完整提示词原文与对应返回结果见 `05_过程文档/AI使用记录/02_Phase1_需求与架构_提示词与返回.md`、`03_Phase2_实现阶段_提示词与返回.md`、`04_Phase3_测试与交付_提示词与返回.md`（含发给每个角色的任务书、约束、输出格式，以及各自回传的摘要与实际产出清单）。"
                    "关键提示词节选：① 给系统架构师的核心要求——「JavaFX 桌面端；JDK 21 + Maven + MySQL 9（smart_meeting_pro）；会议媒体 FFmpeg 7.1.1；纪要用本地 Whisper（OpenAI 兼容 /v1/audio/transcriptions）；"
                    "给出总体架构、技术选型（每项含被否决方案）、包结构与类契约、会议媒体与录制方案、Whisper 纪要子系统、数据模型、接口契约、安全与里程碑，全部能落地、不编造」；"
                    "② 给后端工程师的核心要求——「按 00b 裁决与 03 数据契约（表/列/枚举一字不改）实现 util/model/dao/service/whisper/app 与 pom，全部 PreparedStatement；PasswordUtil 与 MySQL SHA2 同口径；充值单事务 FOR UPDATE；纪要后台线程 + 重试；写 JUnit 单元与真库集成测试并跑绿」；"
                    "③ 给前端工程师的核心要求——「pure Java 构建 10 个 JavaFX 页面 + MeetingRoomController + CSS；浅色统一主题；全部提示文案按 01 需求；接真实 Service/MediaClient/RecordingService；实跑 javafx:run 验证」；"
                    "④ 给 Whisper 服务工程师——「Flask + faster-whisper，OpenAI 兼容 /v1/audio/transcriptions 与 /health，模型 small 本地离线，实测并写实测文档，数字真实」。返回结果均为实际文件（见报告产品清单：源码 128 类、SQL 252 行、设计文档 6 份、模型图 15 张、界面截图 25 张、测试证据 10 张、报告本文件）。")
    p = add_body(p, "【使用后的结果】AI 产出全部经过真实环境验证后才被采信：`mvn -o test` 19 个测试类 107 个用例通过（图 5-1）；`AcceptanceRunner` 按 26 条测试要点实测（含真实 FFmpeg 采集/录制与本地 Whisper 转写）26/26 通过；"
                    "`ShotMain` 真实启动应用得到 25 张界面截图（A01~A22）；数据库 6 表真实数据（D01~D05）。未通过验证或无法实测的内容（如 Whisper 单分钟耗时估算、GPU/CUDA 可用性）均标注「未实测/待确认」并改为实测值回填，未编造任何数据。")
    p = add_body(p, "【调试过程】AI 产出并非一次通过，真实调试记录（详见 05_调试过程与缺陷台账与 08_缺陷跟踪）：① KeywordExtractor 静态 Set.of 重复词「不过」导致类初始化失败（8 用例报错）→ 去重初始化后 8/8；"
                    "② Multipart 起始边界断言失败 → 统一口径 5/5；③ Whisper /health 未校验 loaded=true → 修正判据 8/8；④ 日志格式与断言不一致 → 统一 4/4；⑤ 摄像头 Integrated Camera 出纯黑帧 → DeviceDetector 自动选 OBS Virtual Camera；"
                    "⑥ 本地 Whisper 环境：pip 阿里云镜像过慢失败→腾讯云镜像 1 分钟装好、hf-mirror API 502→resolve 直链下载 464MB 模型；⑦ 首轮 E2E 实录麦克风静音 → 静音护栏判 FAILED（设计生效）→ 改用含中文语音的测试录制 mp4 验证完整链路 DONE；"
                    "⑧ 验收脚本清理会议触发外键约束 → 先删子表再删主表；⑨ 发现过程文档含本机数据库口令已入库 → 重写 Git 历史脱敏并强推。上述问题均定位到具体文件/行并修复复测。")
    p = add_body(p, "【对照设计图还原与差异评价】按任务书要求把设计图与最终实现逐项对照（全文见 `05_过程文档/AI使用记录/95_对照设计图还原与差异评价.md`）：主干一致（7 层架构与依赖方向、状态机 SCHEDULED→ONGOING→ENDED、单事务充值顺延/重算、主持人权限、异步纪要链路、6 表数据契约）；"
                    "存在并在文档留痕的差异：① 媒体转发由「按接收方媒体开关过滤」改为「注册 UDP 地址即转发」（三开关语义为发送声明，若作订阅位参会者收不到任何流）；② 摄像头默认由 Integrated Camera 改为 DeviceDetector 自动探测（实测物理摄像头黑帧，选中 OBS Virtual Camera）；"
                    "③ 纪要模板由两列空格对齐改为每行一个字段（CJK 等宽不可靠）；④ 新增 suspicious!=true 静音护栏；⑤ 用例数 19→20（补 UC-13 非主持人被拒，文档与用例图同步）；⑥ 套餐价格按裁决 30/68/198、会议号 9 位纯数字。"
                    "评价：差异均属编码期细化或实测约束下的必要调整，均同步修订了架构/需求文档与图注，未出现「图为 A、码为 B」且未披露的情况；未实现项（真实支付 API、CANCELLED 状态、公网穿透）均为任务书允许的裁剪。")
    return p


# =====================================================================
# 角色分工表（TABLE 5）与实训任务总结（TABLE 6/7）
# =====================================================================
def _cell_append(cell, lines, size=10.5):
    for ln in lines:
        par = cell.add_paragraph()
        r = par.add_run(ln)
        set_run_font(r, "宋体", size, False)
        par.paragraph_format.space_after = Pt(1)
        par.paragraph_format.line_spacing = 1.2


def fill_roles_and_summary():
    t5 = T_ROLE
    roles = [
        ("角色A",
         "组长（系统分析与研发）：负责项目进度设计（WBS / 甘特图 / 里程碑）、组织小组例会并输出会议记录；协助系统设计（需求规格、总体架构、数据契约、设计图对账）；代码编写协同与问题修复（D-01~D-04）；文档与报告统稿。",
         "秦永双 240591021"),
        ("角色B",
         "系统实践（技术核心）：技术核心难点突破（设备自动探测、FFmpeg 采集与录制收尾、Whisper 联调、模拟收银台与设备热切换等）；承担项目设计部分源码实现与核心编码落地（media / whisper / ui / app 等 128 类）；缺陷修复与回归联调；配合组长提供进度与汇报数据。",
         "张涵 240591023"),
        ("角色C",
         "测试工程师：功能测试设计（26 条测试要点）；测试用例执行（107 个自动化测试、26 条验收断言、真实媒体 E2E、界面与证据截图采集）；缺陷复测回归与测试记录/缺陷台账维护。",
         "滕轩 240591024"),
    ]
    for i, (role, work, name) in enumerate(roles):
        row = t5.rows[i + 1]
        set_cell(row.cells[0], role, size=10.5, align="center")
        set_cell(row.cells[1], work, size=9.6, align="left")
        set_cell(row.cells[2], name, size=10.5, align="center")
    set_col_widths(t5, [1.4, 11.6, 2.9])

    # 表 6：角色A（秦永双 组长）在上，角色B（张涵 系统实践）在下（模板第 4 列标签固定为 角色A / 角色B）
    t6 = T_SUM_AB
    set_cell(t6.rows[0].cells[1], "秦永双 240591021", size=10.5, align="center")
    _cell_append(t6.rows[1].cells[0], ["作为角色A 组长（系统分析与研发）：负责项目进度设计（WBS 17 项 + 甘特图 12-11~12-25（两周）+ 5 个里程碑）与组织小组例会（输出会议记录）；承担需求规格与场景定义（20 用例 UC-01~UC-20、26 条测试要点、固定提示文案）、总体架构与技术选型（JavaFX 21 + MySQL 9 + FFmpeg + 本地 Whisper，8 包分层与类契约）、数据契约与建库；协同代码编写与问题修复（D-01~D-04）；负责设计图对账、AI 使用记录整理与报告统稿与答辩材料。"], size=10.2)
    _cell_append(t6.rows[2].cells[0], ["① 需求与架构并行产出曾出现 12 处口径冲突（会议号位数、状态枚举、价格、订单号、纪要模板、数据隔离等）——按主理人裁决 A1~A18 统一并回填文档/DDL/代码/测试；② 纪要模板两列对齐在 CJK 下错位——改每行一字段；③ 设备黑帧/静音误识等实测约束——据实修订设计说明（设备自动探测、suspicious 静音护栏）；④ 发现过程文档含本机数据库口令已入库的风险——推动重写 Git 历史脱敏并核对 zip/仓库无残留；⑤ 代码与文档反复对账（类名/方法/字段以最终代码为准）。"], size=10.2)
    _cell_append(t6.rows[3].cells[0], ["① 体会到「先冻结契约再并行」的重要性：接口、字段、枚举、文案先写死，前后端/数据库/测试才不返工；② 用「原文 / 设计决策 / 待确认」标注能区分老师要求与自定规则；③ 图表与文档必须能回溯到代码与真实运行证据；④ AI 辅助能大幅提速，但必须如实披露提示词/返回/调试过程，并对每项结论负责；⑤ 组长既要做进度设计与例会组织，也要参与系统设计、研发修复与报告统稿；缺陷闭环（发现→定位→修复→复测）与文档对账是保证交付质量的关键。"], size=10.2)

    set_cell(t6.rows[4].cells[1], "张涵 240591023", size=10.5, align="center")
    _cell_append(t6.rows[5].cells[0], ["作为角色B 系统实践（技术核心）：牵头技术核心难点突破——FFmpeg 设备自动探测与三路采集、录制进程写 q 优雅收尾、本地 Whisper 服务联调、模拟收银台三态流程（含演示异常分支）与设备热切换；承担项目设计部分源码实现与核心编码落地（media / whisper / ui / app 等 128 类），负责缺陷修复与回归联调，并配合组长提供进度/汇报数据；最终 mvn test 107/107、26 条测试要点 26/26 通过。"], size=10.2)
    _cell_append(t6.rows[6].cells[0], ["① KeywordExtractor 静态 Set.of 重复词「不过」致类初始化失败——去重初始化后 8/8；② Multipart 起始边界与断言口径不一致——统一后 5/5；③ Whisper /health 未校验 loaded=true——改为 200 且 loaded=true；④ 日志格式断言口径——统一后 4/4；⑤ Integrated Camera 出黑帧——DeviceDetector 自动探测并选 OBS Virtual Camera；⑥ 麦克风拾音弱触发静音护栏 FAILED——如实记录并改用含中文语音测试音源验证 DONE 链路；⑦ pip 阿里云镜像过慢 / hf-mirror API 502——腾讯云镜像与直链下载解决。"], size=10.2)
    _cell_append(t6.rows[7].cells[0], ["① 理解了分层架构与接口/实现分离的工程落地（ui 不写 SQL、service 不依赖 JavaFX、dao 全 PreparedStatement）；② 掌握 FFmpeg 子进程采集/录制与写 q 优雅收尾、UDP 28B 包头分片重组、单事务 + FOR UPDATE 处理会员顺延/重算等细节；③ 体会到用真实测试驱动（JUnit + 真库集成 + 真实设备 E2E）才能暴露静态检查发现不了的问题；④ 技术核心/系统实践角色要同时抓难点突破与代码落地，配合组长用甘特图、提交记录与缺陷台账做可追踪交付，按时提供汇报与测试证据。"], size=10.2)

    # 表 7：角色C（滕轩 测试工程师）
    t7 = T_SUM_C
    set_cell(t7.rows[0].cells[1], "滕轩 240591024", size=10.5, align="center")
    _cell_append(t7.rows[1].cells[0], ["作为角色C 测试工程师：负责功能测试设计（依据 6 模块需求与课程 PPT 制定 26 条测试要点）与测试用例执行（107 个 JUnit 自动化测试、26 条验收断言共 27 条记录、真实媒体 E2E、25 张界面截图与 10 张证据图）；负责缺陷复测回归（D-01~D-04 修复后专项 25/25 与全量 107/107）；维护 07_测试用例执行记录与 08_缺陷跟踪台账。"], size=10.2)
    _cell_append(t7.rows[2].cells[0], ["① 首轮 mvn test 9 个失败定位为 KeywordExtractor 静态初始化重复词（D-01）与 Multipart 断言口径（D-02）；② 第二轮新增用例又发现 health() 未判 loaded（D-03）与日志格式断言（D-04）；③ 验收执行器首跑清理测试会议触发外键约束（D-06）——改为先删子表再删主表；④ 真实麦克风实录静音导致 Whisper suspicious → 护栏 FAILED（D-05），改用含中文语音测试音源验证 DONE；⑤ 排查 pip 镜像 / 模型下载 / 摄像头黑帧 / 设备冷启动偶发 4.7s 等环境因素，区分产品缺陷与测试/环境问题。"], size=10.2)
    _cell_append(t7.rows[3].cells[0], ["① 先写可断言的预期再上真实环境：错误文案、枚举字符串、长度边界、会员时间顺延/重算精确到秒；② 遇到失败先分类（产品缺陷 / 测试脚本缺陷 / 环境因素 / 设计护栏），不草率定级也不隐瞒；③ 保留真实输出证据（订单号、帧数、字节数、耗时、日志）是测试结论可信的关键；④ 测试工程师要主动覆盖隔离/转义/空值/边界/异常路径，并在每次功能迭代后回归（收银台三态、设备选择、倒计时、淡蓝主题均做了真实回归）。"], size=10.2)


if __name__ == "__main__":
    fill_cover()
    fill_module_table_and_tools()
    build_progress()
    build_trace()
    build_models()
    build_modules()
    build_tests()
    build_fixes()
    build_ai()
    fill_roles_and_summary()
    doc.save(OUT)
    print("saved", OUT)
