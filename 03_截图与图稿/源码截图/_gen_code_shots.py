# -*- coding: utf-8 -*-
"""
源码截图生成（按「真实源码 + 花括号配对/缩进」自动截取方法段，避免行号漂移）
输出目录：03_截图与图稿/源码截图/S*.png
"""
import os, re, sys
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))                     # 08_期末实训_智能会议系统
SM = os.path.join(ROOT, "01_工程源码", "SmartMeeting")
JAVA = os.path.join(SM, "src", "main", "java", "com", "wbu", "smartmeeting")
PY = os.path.join(SM, "tools", "whisper", "whisper_server.py")
sys.path.insert(0, os.path.join(ROOT, "05_过程文档", "_tools"))
from code_shot import shot


def read_lines(path):
    with open(path, encoding="utf-8") as f:
        return f.read().split("\n")


def _strip_code(line):
    # 去掉字符串字面量与行注释里的花括号（近似足够用于定位方法结束）
    line = re.sub(r'"(?:\\.|[^"\\])*"', '""', line)
    line = re.sub(r"'(?:\\.|[^'\\])*'", "''", line)
    i = line.find("//")
    if i >= 0:
        line = line[:i]
    return line


def brace_range(file, start_pat, occurrence=1, max_lines=130):
    """从含 start_pat 的行开始，花括号配平找到方法/代码块结束行（1-based 闭区间）"""
    lines = read_lines(file)
    hits = [i for i, ln in enumerate(lines) if start_pat in ln]
    if len(hits) < occurrence:
        raise RuntimeError(f"start not found: {start_pat} in {file}")
    s = hits[occurrence - 1]
    depth, started = 0, False
    for i in range(s, min(len(lines), s + max_lines)):
        code = _strip_code(lines[i])
        depth += code.count("{") - code.count("}")
        if "{" in code:
            started = True
        if started and depth <= 0:
            return s + 1, i + 1
    return s + 1, min(len(lines), s + max_lines)


def py_func_range(file, def_pat, max_lines=160):
    lines = read_lines(file)
    s = next(i for i, ln in enumerate(lines) if re.search(def_pat, ln))
    indent = len(lines[s]) - len(lines[s].lstrip())
    e = s
    for i in range(s + 1, min(len(lines), s + max_lines)):
        ln = lines[i]
        if ln.strip() and (len(ln) - len(ln.lstrip())) <= indent and (ln.lstrip().startswith("def ") or ln.lstrip().startswith("@app")):
            break
        e = i
    return s + 1, e + 1


def make(src, start_pat, out_name, title, occurrence=1, end_pat=None, kind="java", split_at=None, size=12.6):
    if kind == "py":
        s, e = py_func_range(src, start_pat)
    elif end_pat is not None:
        lines = read_lines(src)
        s = next(i for i, ln in enumerate(lines) if start_pat in ln) + 1
        e = next(i for i, ln in enumerate(lines) if i + 1 > s and end_pat in ln)
    else:
        s, e = brace_range(src, start_pat, occurrence)
    out = os.path.join(HERE, out_name)
    if split_at:
        lines = read_lines(src)
        mid = next(i + 1 for i in range(s - 1, e) if split_at in lines[i])
        a = out_name.replace(".png", "_a.png")
        b = out_name.replace(".png", "_b.png")
        shot(src, os.path.join(HERE, a), s, mid - 1, title=f"{title}（1/2）", size=size)
        shot(src, os.path.join(HERE, b), mid, e, title=f"{title}（2/2）", size=size)
        print(f"{out_name}: {s}-{e} split@{mid} ({mid - s}+{e - mid + 1} lines)")
        return
    shot(src, out, s, e, title=title, size=size)
    print(f"{out_name}: {s}-{e} ({e - s + 1} lines)")


if __name__ == "__main__":
    # ---------- 模块 1 注册 / 2 登录 ----------
    make(os.path.join(JAVA, "service", "impl", "UserServiceImpl.java"), "public User register(RegisterRequest request)",
         "S01_UserServiceImpl_register.png", "UserServiceImpl.java — register() 注册校验与写库")
    make(os.path.join(JAVA, "service", "impl", "UserServiceImpl.java"), "public LoginResult login(",
         "S02_UserServiceImpl_login.png", "UserServiceImpl.java — login() 登录校验与会员到期降级")
    lines_pw = read_lines(os.path.join(JAVA, "util", "PasswordUtil.java"))
    make(os.path.join(JAVA, "util", "PasswordUtil.java"), "public static String hash(", "S03_PasswordUtil_hash.png",
         "PasswordUtil.java — SHA-256(salt+raw) 哈希与常量时间校验", end_pat="public static boolean constantTimeEquals")

    # ---------- 模块 4 会员充值 ----------
    make(os.path.join(JAVA, "service", "impl", "RechargeServiceImpl.java"), "public RechargeOrder recharge(",
         "S04_RechargeServiceImpl_recharge.png", "RechargeServiceImpl.java — recharge() 单事务充值（顺延 / 重算）",
         split_at="boolean inserted = false;")

    # ---------- 模块 3 会议 ----------
    make(os.path.join(JAVA, "service", "impl", "MeetingServiceImpl.java"), "public Meeting createMeeting(String title",
         "S05a_MeetingServiceImpl_createMeeting.png", "MeetingServiceImpl.java — createMeeting() 会员校验 + 9 位会议号", occurrence=1)
    make(os.path.join(JAVA, "service", "impl", "MeetingServiceImpl.java"), "public Meeting joinByNo(",
         "S05b_MeetingServiceImpl_joinByNo.png", "MeetingServiceImpl.java — joinByNo() 幂等加入")
    make(os.path.join(JAVA, "service", "impl", "MeetingServiceImpl.java"), "public Meeting start(",
         "S06a_MeetingServiceImpl_start.png", "MeetingServiceImpl.java — start() 主持人权限 + 状态机 SCHEDULED→ONGOING")
    make(os.path.join(JAVA, "service", "impl", "MeetingServiceImpl.java"), "public Meeting end(",
         "S06b_MeetingServiceImpl_end.png", "MeetingServiceImpl.java — end() 状态机 ONGOING→ENDED + 时长")
    make(os.path.join(JAVA, "media", "record", "FfmpegCommandBuilder.java"), "public static List<String> recording(",
         "S07_FfmpegCommandBuilder_recording.png", "FfmpegCommandBuilder.java — recording() 桌面+画中画+麦克风 MP4")
    lines_abs = read_lines(os.path.join(JAVA, "media", "capture", "AbstractFfmpegCapture.java"))
    shot(os.path.join(JAVA, "media", "capture", "AbstractFfmpegCapture.java"),
         os.path.join(HERE, "S08_AbstractFfmpegCapture_template.png"), 17, 58,
         title="AbstractFfmpegCapture.java — 模板方法（start() 定骨架，子类实现 buildCommand/parseStdout）", size=12.6)
    make(os.path.join(JAVA, "media", "record", "RecordingService.java"), "public synchronized RecordingResult stopAndWait(",
         "S09_RecordingService_stopAndWait.png", "RecordingService.java — stopAndWait() 写 q 优雅收尾 + taskkill 兜底")
    make(os.path.join(JAVA, "media", "protocol", "PacketCodec.java"), "public static List<byte[]> encodeFragments(",
         "S10_PacketCodec_fragments.png", "PacketCodec.java — 28B 包头 + 1200B 分片编码")

    # ---------- 模块 5 会议纪要 ----------
    make(os.path.join(JAVA, "service", "impl", "MinutesServiceImpl.java"), "public CompletableFuture<Minutes> generateAsync(",
         "S11a_MinutesServiceImpl_generateAsync.png", "MinutesServiceImpl.java — generateAsync() 异步生成纪要入口")
    make(os.path.join(JAVA, "service", "impl", "MinutesServiceImpl.java"), "private Minutes runTask(",
         "S11b_MinutesServiceImpl_runTask.png", "MinutesServiceImpl.java — runTask() 抽 wav→Whisper→纪要 txt→入库",
         split_at="WhisperProcessManager.ensureRunning();")
    make(os.path.join(JAVA, "whisper", "OpenAiCompatibleWhisperClient.java"), "public TranscribeResult transcribe(",
         "S12_OpenAiCompatibleWhisperClient_transcribe.png", "OpenAiCompatibleWhisperClient.java — OpenAI 兼容 multipart 转写",
         split_at="MultipartBodyBuilder body = new")
    make(PY, r"def transcriptions\(\):", "S13_whisper_server_transcriptions.png",
         "whisper_server.py — POST /v1/audio/transcriptions（faster-whisper 本地推理）", kind="py",
         split_at="work_dir = tempfile.mkdtemp")

    # ---------- 模块 6 纪要查询 ----------
    make(os.path.join(JAVA, "service", "impl", "MinutesServiceImpl.java"), "public List<Minutes> search(long userId, String keyword)",
         "S14a_MinutesServiceImpl_search.png", "MinutesServiceImpl.java — search() 关键字校验/转义/拆词")
    make(os.path.join(JAVA, "dao", "impl", "JdbcMinutesDao.java"), "public List<Minutes> search(long userId, List<String>",
         "S14b_JdbcMinutesDao_search.png", "JdbcMinutesDao.java — 多词 AND + EXISTS 数据隔离 + LIKE 转义")
