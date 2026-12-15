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
                        "界面截图由 `ShotMain` 真实启动应用并按时间线驱动界面操作后对 JavaFX Scene 快照产生（A 系列 23 张）；数据库查询与 ffprobe 等终端证据（D/T 系列）全部来自真实命令输出。")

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
    p = _fig(p, _pa("A10_会议室_待开始_主持人视角.png"), 15.4, "会议室——待开始（主持人视角：屏幕主画面/摄像头小窗占位、成员列表、底部控制条）", 4)
    p = _fig(p, _pa("A11_会议室_进行中_录制中_屏幕共享与摄像头.png"), 15.4, "会议室——进行中（已勾选共享屏幕/摄像头，录制中计时）", 4)
    p = _fig(p, _pa("A12_会议室_已结束_录制已保存.png"), 15.4, "会议室——已结束（录制已保存并自动触发纪要生成）", 4)
    p = _fig(p, _pa("A13_会议室_已结束_纪要已生成_只读.png"), 15.4, "会议室（只读）——已结束会议可查看纪要状态并进入纪要全文", 4)
    p = _fig(p, _pe("T01_ffprobe实录mp4与产物文件.png"), 15.2, "真实录制 MP4 的 ffprobe 校验（h264 1280×720 15fps + aac 48kHz，10.27s，612,643B）与 recordings/minutes 产物", 4)

    # ---------- 4.4 会员充值 ----------
    p = add_subhead(p, "4.4 会议用户会员功能（会员充值）")
    p = add_body(p, "三档套餐按任务书原文天数：月会员 30 天 ¥30.00、季度会员 90 天 ¥68.00、年会员 120 天 ¥198.00（年会员 120 天照抄原文，报告注明）；「立即充值（模拟支付）」弹出「模拟收银台」选择支付方式（支付宝（模拟）/微信支付（模拟），不接真实支付 API），"
                    "确认支付后 RechargeService.recharge 单事务执行：`SELECT … FOR UPDATE` 锁用户行 → 计算 T=支付时间、D=套餐天数 → 未到期（VIP 且 end>T）`after_start=原 start、after_end=原 end+D`（顺延）；首次/到期 `after_start=T、after_end=T+D`（重算）→ "
                    "生成 20 位订单号 `SM`+yyyyMMddHHmmss+4 位随机（撞号重试 ≤5 次）→ INSERT t_recharge_order（PAID、before_end_time/after_start_time/after_end_time、amount、pay_method…）→ UPDATE t_user（user_type='VIP'、会员起止）→ commit。收银台点「取消」/关闭不调用服务、不落单。")
    p = _fig(p, _p4("S04_RechargeServiceImpl_recharge_a.png"), 13.2, "RechargeServiceImpl.recharge() 前段：校验 → 事务开启 → FOR UPDATE 锁行 → 有效期计算", 4)
    p = _fig(p, _p4("S04_RechargeServiceImpl_recharge_b.png"), 13.0, "RechargeServiceImpl.recharge() 后段：订单号重试写入 → 更新 t_user → commit / rollback", 4)
    p = _fig(p, _pa("A17_会员充值页_普通用户三档套餐.png"), 15.4, "会员充值页（现金身份条 + 三档套餐卡 + 立即充值（模拟支付））", 4)
    p = _fig(p, _pa("A18_模拟收银台_弹窗.png"), 11.0, "模拟收银台弹窗（套餐/有效期/到期/应付金额/支付方式单选/确认支付/取消）", 4)
    p = _fig(p, _pa("A19_充值成功_提示弹窗.png"), 10.5, "充值成功提示弹窗（已生效 + 会员有效期至 …）", 4)
    p = _fig(p, _pa("A20_充值后_会员生效与最近充值记录.png"), 15.4, "充值后：会员生效（身份徽标变会员）与最近充值记录（20 位订单号/套餐/天数/金额/支付方式/支付时间）", 4)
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
    p = add_body(p, "MinutesQueryView 输入关键字（空格分隔多词 AND、最多 5 词、总长 ≤30 字）→ MinutesService.search(userId, keyword)：校验并提示「请输入查询关键字」「关键字不能超过 30 个字符」「关键字最多 5 个」；"
                    "对每个词转义 `\\` `%` `_` 包装为 `%词%`；`MinutesDao.search` 以 `status='DONE' AND EXISTS(SELECT 1 FROM t_meeting_member m WHERE m.meeting_id=t_minutes.meeting_id AND m.user_id=?)` 做数据隔离，"
                    "`(title LIKE ? ESCAPE '\\' OR content LIKE ? ESCAPE '\\' OR keywords LIKE ? ESCAPE '\\')` 逐词 AND，ORDER BY create_time DESC LIMIT 50。"
                    "结果表展示会议主题/会议号/会议时间/关键词/摘要片段（高亮匹配词）/状态，双击或「查看全文」进入纪要详情（A14）；无结果显示空状态「未找到包含『…』的会议纪要，请更换关键字后重试」；"
                    "因生成时把参会人姓名前置写入 keywords，输入参会人姓名也能命中。")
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
                        "测试策略分四层：① JUnit 5 单元/集成测试 18 个测试类 101 例（含真库 BackendIntegrationTest 6 场景、media 5 类 21 例、Whisper 客户端/进程管理/多部分构建等）；② 服务层验收执行器 AcceptanceRunner 按 26 条测试要点逐条断言（真库/真文件）；"
                        "③ 真实媒体 E2E：同 JVM 内嵌 MeetingMediaServer + 主持人/参会者 2 个 MediaClient + 真实 FFmpeg 采集（gdigrab 桌面 / OBS Virtual Camera / 麦克风阵列）→ 自动录制 → ffprobe → 本地 Whisper 转写 → 纪要 txt/入库/检索；"
                        "④ 界面级：ShotMain 真实启动应用驱动操作并采集 23 张界面截图。")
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
    p2 = add_body(p2, "26 条测试要点 TC-01~TC-26 全部通过（26/26）；JUnit 自动化 101/101 通过（BUILD SUCCESS）；验收断言 27 条记录全 PASS；真实媒体 E2E：参会端收到屏幕/摄像头帧 397 帧、音频帧 63 帧，真实录制 mp4 612,643B（h264 1280×720 15fps + aac 48kHz，10.27s），"
                        "含语音测试 mp4 转写 DONE（3.2s，word_count=122，transcribe_ms=2952，model=small），停 Whisper 服务后 FAILED 提示「无法连接转写服务，请确认本地 Whisper 服务已启动」、重启服务 retry 后 DONE（retry_count=1）；"
                        "界面 23 张截图覆盖登录、注册、主界面、普通用户拦截、会议室待开始/进行中录制中/已结束、纪要只读与详情、充值页/收银台/成功提示、查询命中/无结果、个人中心等。")
    p2 = _fig(p2, _pe("T04_mvn_test_101全通过.png"), 13.0, "mvn -o test 真实输出：18 个测试类 101 个用例全部通过（BUILD SUCCESS，25.95s）", 5)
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
         "health() 改为 HTTP 200 且 loaded==true 才健康（与 WhisperProcessManager 轮询口径一致）；复测 8/8、全量 101/101 通过"],
        ["D-04", "日志/非功能", "S3 中", "RollingFileHandlerTest.writesToExactFileName 失败：断言期望日志行带类名，实际 `12-15 18:09:53.045 INFO [main] writes - ...`",
         "统一 LogFormatter 输出与断言口径；RollingFileHandlerTest 4/4 通过、全量 101/101"],
        ["D-05", "TC-19", "非缺陷（护栏）", "真实麦克风实录静音（mean −58.2dB）→ Whisper 返回 suspicious → 纪要 FAILED「未识别到有效语音内容」",
         "判定为静音护栏正常生效；验收改用含中文语音测试录制 mp4 验证 DONE 链路；护栏保留并在 TC-19/06_运行说明中说明"],
    ]
    t, p = insert_table_after(p, ["缺陷号", "关联用例", "级别", "现象与根因", "修复与复测结果"], rows,
                              [1.2, 1.35, 1.25, 6.3, 6.5], font_size=8.6, header_size=9.0)

    p = add_subhead(p, "6.2 修复后代码与复测证据")
    p = add_body(p, "D-01（KeywordExtractor 静态初始化失败）：根因是 `Set.of(...)` 不允许重复元素，而停用词表字面量中「不过」出现两次，类初始化抛 IllegalArgumentException 导致所有 `KeywordExtractorTest` 用例 `NoClassDefFoundError`。"
                    "修复为去重初始化后：修复后代码见下图，专项复测 4 个测试类 25 个用例全部通过、全量 `mvn -o test` 101/101 通过。")
    p = _fig(p, _p4("S15_KeywordExtractor_stopwords_fixed.png"), 12.4, "D-01 修复后：KeywordExtractor 停用词表去重初始化（Set.copyOf(List.of(...))）", 6)
    p = add_body(p, "D-02（Multipart 起始边界断言不一致）：核对 RFC 7578 multipart 格式与 OpenAI multipart 服务端解析，统一构建器每段以 `--boundary\\r\\n` 起头、最终 `--boundary--\\r\\n` 结束的口径并按此修正断言，`MultipartBodyBuilderTest` 5/5 通过（其后被本地 Whisper 真实调用验证）。")
    p = add_body(p, "D-03（Whisper 就绪判据）：服务启动后模型预加载需要数秒，期间 `/health` 返回 200 但 `loaded=false`；旧 `health()` 只看状态码会把「加载中」误判就绪导致转写失败。修复后 `health()` 解析 JSON，仅 `loaded=true` 才健康（实现见下图），"
                    "`OpenAiCompatibleWhisperClientTest` 8/8 通过；运行期 `WhisperProcessManager` 轮询同口径，实测冷启动 ~2s 内就绪。")
    p = _fig(p, _p4("S16_WhisperClient_health_fixed.png"), 12.6, "D-03 修复后：OpenAiCompatibleWhisperClient.health() 要求 HTTP 200 且 loaded==true", 6)
    p = add_body(p, "D-04（日志文件名/类名断言口径）：`RollingFileHandler` 固定写 `logs/smartmeeting.log` 并按 5MB 滚动（.1/.2 保留 3 个），`LogFormatter` 行格式与测试断言统一后 4/4 通过。"
                    "复测汇总（下图）：`KeywordExtractorTest 8` + `MultipartBodyBuilderTest 5` + `OpenAiCompatibleWhisperClientTest 8` + `RollingFileHandlerTest 4` = 25/25 通过，BUILD SUCCESS。")
    p = _fig(p, _pe("T05_缺陷修复复测_25全通过.png"), 13.2, "D-01~D-04 修复后专项复测：4 个测试类 25 个用例全部通过（BUILD SUCCESS）", 6)
    p = add_body(p, "D-05（静音护栏）与 D-06（执行器外键清理）：前者确认为设计护栏（避免 Whisper 在静音上复读幻觉），保留并写入运行说明；后者为验收脚本清理顺序问题，先删 t_meeting_member/t_meeting_event 再删 t_meeting 后通过。"
                    "结论：无遗留阻断缺陷；26 条测试要点最终全部通过，101 个自动化测试全绿。")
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
                    "④ 给 Whisper 服务工程师——「Flask + faster-whisper，OpenAI 兼容 /v1/audio/transcriptions 与 /health，模型 small 本地离线，实测并写实测文档，数字真实」。返回结果均为实际文件（见报告产品清单：源码 124 类、SQL 252 行、设计文档 6 份、模型图 15 张、界面截图 23 张、测试证据 10 张、报告本文件）。")
    p = add_body(p, "【使用后的结果】AI 产出全部经过真实环境验证后才被采信：`mvn -o test` 18 个测试类 101 个用例通过（图 5-1）；`AcceptanceRunner` 按 26 条测试要点实测（含真实 FFmpeg 采集/录制与本地 Whisper 转写）26/26 通过；"
                    "`ShotMain` 真实启动应用得到 23 张界面截图（A01~A22）；数据库 6 表真实数据（D01~D05）。未通过验证或无法实测的内容（如 Whisper 单分钟耗时估算、GPU/CUDA 可用性）均标注「未实测/待确认」并改为实测值回填，未编造任何数据。")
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
    t5 = doc.tables[5]
    roles = [
        ("角色A",
         "系统实践：全部模块编码落地（JavaFX 10 页面 + 会议室控制器；service 4 接口/实现；dao 6 接口/Jdbc 实现；media 39 类；whisper 6 类；util 14 类 等 124 个类）；按测试结果修复缺陷 D-01~D-04 并复测；配合建库脚本、运行脚本与演示验证。",
         "张涵 240591023"),
        ("角色B",
         "系统分析设计与文档：需求规格与场景定义（20 用例、26 条测试要点、业务规则与固定文案）；系统总体架构与技术选型、包/类契约、媒体与纪要子系统设计；4 轮文档口径对齐、报告统稿与 AI 辅助披露整理。",
         "秦永双 240591021"),
        ("角色C",
         "系统测试：按 26 条测试要点设计并执行测试（101 个自动化测试、26 条验收断言、真实媒体 E2E、23 张界面截图、数据库/ffprobe/Whisper 证据）；登记缺陷 D-01~D-06；修复后复测回归并输出测试执行记录与缺陷跟踪表。",
         "滕轩 240591024"),
    ]
    for i, (role, work, name) in enumerate(roles):
        row = t5.rows[i + 1]
        set_cell(row.cells[0], role, size=10.5, align="center")
        set_cell(row.cells[1], work, size=9.6, align="left")
        set_cell(row.cells[2], name, size=10.5, align="center")
    set_col_widths(t5, [1.4, 11.6, 2.9])

    def fill_summary(table, rows_map, reporter):
        for ri, key in rows_map.items():
            cell = table.rows[ri].cells[0]
            _cell_append(cell, key, size=10.2)

    t6 = doc.tables[6]
    # 角色A（行 0 汇报人：col1 姓名；行 1/2/3 内容）
    set_cell(t6.rows[0].cells[1], "张涵 240591023", size=10.5, align="center")
    fill_summary(t6, {
        1: ["负责系统实践与编码落地：完成 124 个源码/资源类的实现与联调（ui 10 页面 + MeetingRoomController、service 4 接口与 4 实现、dao 6 接口 + Jdbc 实现、media 39 类、whisper 6 类、util 14 类等），"
            "配合数据库建库脚本、运行脚本与 23 张真实界面截图验证；按测试结果完成 D-01~D-04 缺陷修复并复测，最终 mvn test 101/101、26 条测试要点 26/26 通过。"],
        2: ["① KeywordExtractor 静态初始化 Set.of 出现重复词「不过」导致类初始化异常（8 个用例报错）——改为去重初始化后复测 8/8；② Multipart 起始边界与断言不一致——统一构建/断言口径；"
            "③ Whisper /health 未校验 loaded=true 会误判模型加载中就绪——改为 200 且 loaded=true；④ 日志格式与断言口径不一致——统一后 4/4；⑤ 本机 Integrated Camera 出黑帧——DeviceDetector 自动探测并选 OBS Virtual Camera；"
            "⑥ 麦克风拾音弱触发静音护栏 FAILED——如实记录并改用含中文语音测试音源验证转写链路；⑦ pip 阿里云镜像过慢/hf-mirror API 502——换腾讯云镜像与直链下载解决。"],
        3: ["① 理解了分层架构与接口/实现分离的工程落地（ui 不写 SQL、service 不依赖 JavaFX、dao 全 PreparedStatement）；② 掌握 FFmpeg 子进程采集/录制与 stdin 写 q 优雅收尾、UDP 28B 包头分片重组、"
            "单事务 + FOR UPDATE 行锁处理会员顺延/重算等细节；③ 体会到「用真实测试驱动」的价值：JUnit + 真库集成 + 真实设备 E2E 才能暴露静态检查发现不了的问题（加载态、静音、黑帧、编码口径）；"
            "④ 学会对 AI 产出保持怀疑与验证，不把「编译通过」当作「功能正确」。"],
    }, "张涵 240591023")

    # 角色B（行 4 汇报人：col1）
    set_cell(t6.rows[4].cells[1], "秦永双 240591021", size=10.5, align="center")
    fill_summary(t6, {
        5: ["负责系统分析设计与文档：需求规格与场景定义（4 类角色画像、20 个用例 UC-01~UC-20、26 条测试要点、6 模块业务规则与固定提示文案）；系统总体架构与技术选型（JavaFX 21 + MySQL 9 + FFmpeg CLI + 本地 Whisper 服务，8 包分层与类契约、"
            "媒体信令/UDP 分片/录制/纪要方案）；文档 4 轮口径对齐、报告统稿、AI 辅助披露与设计图差异评价整理。"],
        6: ["① 需求与架构并行产出曾出现 12 处口径冲突（会议号位数、状态枚举、是否独立 username、枚举存法、价格、订单号、文件命名、纪要模板、数据隔离等）——由主理人裁决 A1~A18 逐项统一，两份文档与 DDL/代码/测试同步回填；"
            "② 文档与终版代码多次对账：纪要模板改为每行一字段、参会人姓名前置进 keywords、表结构列名统一；③ 测试表与报告描述按真实执行结果校准（实际订单号/时间/帧数/耗时），杜绝「文档写一套、系统跑一套」；"
            "④ 检查出过程文档含本机数据库口令已入库的风险并推动脱敏重写历史。"],
        3 if False else 7: ["① 体会到「先冻结契约再并行」的重要性：接口、字段、枚举、文案先写死，前后端/数据库/测试才能互不返工；② 用「原文 / 设计决策 / 待确认」标注能清楚区分老师要求与小组自定规则；"
            "③ 图表与文档必须能回溯到代码与真实运行证据（截图/命令输出/数据库行），报告才有说服力；④ AI 辅助能大幅提速，但必须如实披露提示词、返回与调试过程，并对每项结论负责。"],
    }, "秦永双 240591021")

    t7 = doc.tables[7]
    set_cell(t7.rows[0].cells[1], "滕轩 240591024", size=10.5, align="center")
    fill_summary(t7, {
        1: ["负责系统测试：依据 26 条测试要点设计并执行测试——101 个 JUnit 自动化测试（18 类）、26 条 TC 验收断言（27 条记录全 PASS）、真实媒体 E2E（FFmpeg 采集/录制 + 本地 Whisper 转写）、23 张界面截图与 10 张数据库/终端证据；"
            "登记产品缺陷 D-01~D-04 与环境/观察项 E-01~E-05、D-05~D-06；修复后复测回归，产出 07_测试用例执行记录.md 与 08_缺陷跟踪.md。"],
        2: ["① 首轮 mvn test 9 个失败：定位为 KeywordExtractor 静态初始化重复词（D-01）与 Multipart 断言口径（D-02）；② 第二轮新增用例又发现 health() 未判 loaded（D-03）与日志格式断言（D-04）；"
            "③ 验收执行器首跑：清理 50 字测试会议触发外键约束（D-06）→ 改为先删子表再删主表；④ 真实麦克风实录静音导致 Whisper suspicious → 护栏 FAILED（D-05），改用含中文语音测试音源验证 DONE 链路；"
            "⑤ 排查 pip 镜像/模型下载/摄像头黑帧等环境因素，区分产品缺陷与测试/环境问题。"],
        3: ["① 学会先写可断言的预期再上真实环境：错误文案、枚举字符串、长度边界、时间计算（顺延/重算精确到秒）都要逐项核对；② 遇到失败先分类（产品缺陷 / 测试脚本缺陷 / 环境因素 / 设计护栏），不草率定级也不隐瞒；"
            "③ 保留真实输出证据（订单号、帧数、字节数、耗时、日志）是测试结论可信的关键；④ 理解了完整性测试（隔离/转义/空值/边界/异常路径）比只测 happy path 更能发现问题。"],
    }, "滕轩 240591024")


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
