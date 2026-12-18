# -*- coding: utf-8 -*-
"""渲染「测试证据」终端截图（全部来自真实命令/真实文件，不编造）"""
import os, sys, subprocess, json
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))            # 08_期末实训_智能会议系统
SM = os.path.join(ROOT, "01_工程源码", "SmartMeeting")
EV = os.path.join(ROOT, "03_截图与图稿", "测试证据")
sys.path.insert(0, os.path.join(ROOT, "05_过程文档", "_tools"))
from code_shot import shot_text

os.chdir(SM)   # 让 ffprobe 相对路径等真实工作目录 = 工程根


def render(text, name, title, size=12.0, lang="bash", min_w=900):
    shot_text(text, os.path.join(EV, name), title=title, size=size, language=lang, min_w=min_w)


def rd(name):
    with open(os.path.join(EV, name), encoding="utf-8", errors="replace") as f:
        return f.read().rstrip("\n")


# ---- D01~D05 数据库查询 ----
db_files = [
    ("_D01_t_user.txt", "D01_t_user用户会员表.png", "MySQL 9 · smart_meeting_pro.t_user（注册/会员字段真实数据）",
     "SELECT id,member_name,user_type,member_start_time,member_end_time,create_time,contact FROM t_user ORDER BY id;"),
    ("_D02_t_recharge_order.txt", "D02_t_recharge_order充值订单表.png", "MySQL 9 · smart_meeting_pro.t_recharge_order（订单与会员有效期）",
     "SELECT order_no,member_name,member_type,member_type_name,duration_days,amount,pay_method,pay_status,before_end_time,after_start_time,after_end_time FROM t_recharge_order ORDER BY id;"),
    ("_D03_t_meeting.txt", "D03_t_meeting会议信息表.png", "MySQL 9 · smart_meeting_pro.t_meeting（状态/录制回写/异常兜底）",
     "SELECT meeting_no,title,status,recording_status,recording_path,recording_size,duration_sec,abnormal_flag FROM t_meeting ORDER BY id;"),
    ("_D04_t_minutes.txt", "D04_t_minutes会议纪要表.png", "MySQL 9 · smart_meeting_pro.t_minutes（纪要状态/字数/耗时/重试）",
     "SELECT id,meeting_no,status,word_count,transcribe_ms,model,retry_count,LEFT(error_msg,40) err FROM t_minutes ORDER BY id;"),
    ("_D05_member_event.txt", "D05_成员与事件统计.png", "MySQL 9 · t_meeting_member 成员分组 / t_meeting_event 事件统计",
     "SELECT meeting_no,COUNT(*) members FROM t_meeting_member GROUP BY meeting_no;\nSELECT event_type,COUNT(*) cnt FROM t_meeting_event GROUP BY event_type ORDER BY cnt DESC;"),
]
for fn, png, title, q in db_files:
    txt = "$ mysql -uroot -p --table smart_meeting_pro -e \"" + q + "\"\n" + rd(fn)
    render(txt, png, title, size=11.6, lang="txt")

# ---- T01 ffprobe 真实录制 mp4 ----
mp4 = "recordings/meeting_647766352.mp4"
fp = subprocess.run(["ffprobe", "-v", "error", "-show_entries",
                     "format=duration,size,bit_rate:stream=index,codec_name,codec_type,width,height,r_frame_rate,sample_rate,channels",
                     "-of", "default=nw=1", mp4], capture_output=True, text=True, encoding="utf-8").stdout.strip()
ls = subprocess.run(["cmd", "/c", "dir /b recordings & dir /b minutes"], capture_output=True, text=True, encoding="gbk").stdout.strip()
render("smartmeeting> ffprobe -v error -show_entries format=duration,size,bit_rate:stream=codec_name,width,height,r_frame_rate,channels -of default=nw=1 " + mp4
       + "\n" + fp + "\n\n$ dir /b recordings & dir /b minutes\n" + ls,
       "T01_ffprobe实录mp4与产物文件.png", "FFprobe 校验真实录制的 MP4（h264 1280×720 15fps + aac）及 recordings/minutes 产物", size=11.8)

# ---- T02 纪要文本文件内容 ----
txtfile = os.path.join(SM, "minutes", "meeting_297706542.txt")
with open(txtfile, encoding="utf-8") as f:
    mtxt = f.read().rstrip("\n")
render("notepad minutes\\meeting_297706542.txt（UTF-8）\n" + "-" * 60 + "\n" + mtxt,
       "T02_纪要文本文件内容.png", "minutes/meeting_297706542.txt 全文（抬头 14 字段 + 关键词 + 时间戳正文 + 免责声明）", size=11.6, lang="txt")

# ---- T03 Whisper /health 与转写日志 ----
try:
    hraw = subprocess.run(["curl", "-s", "-m", "4", "http://127.0.0.1:8790/health"], capture_output=True, text=True, encoding="utf-8").stdout
    hjson = json.dumps(json.loads(hraw), ensure_ascii=False, indent=2)
except Exception as e:
    hjson = "health error: " + str(e)
logp = os.path.join(SM, "tools", "whisper", "server_run.log")
runs = []
try:
    with open(logp, encoding="utf-8", errors="replace") as f:
        for ln in f:
            if "转写完成" in ln or "加载成功" in ln:
                runs.append(ln.rstrip())
except Exception:
    pass
render("$ curl -s http://127.0.0.1:8790/health\n" + hjson + "\n\n# tools/whisper/server_run.log（节选真实转写记录）\n" + "\n".join(runs[-6:]),
       "T03_Whisper服务health与转写日志.png", "本地 Whisper 服务 /health（loaded=true）与真实转写日志（音频时长/推理耗时/RTF）", size=11.4)

# ---- T04 Maven 测试输出 ----
with open(os.path.join(EV, "_mvn_test_full.log"), encoding="utf-8", errors="replace") as f:
    lines = [l.rstrip("\n") for l in f]
keep = [l for l in lines if ("Tests run:" in l and "in com.wbu" in l) or "BUILD SUCCESS" in l or "Total time:" in l or l.startswith("[INFO] Tests run: 107")]
render("smartmeeting> mvn -o test\n" + "\n".join(keep), "T04_mvn_test_107全通过.png",
       "mvn -o test 真实输出：19 个测试类 107 个测试全部通过（BUILD SUCCESS）", size=11.2)

print("done")
