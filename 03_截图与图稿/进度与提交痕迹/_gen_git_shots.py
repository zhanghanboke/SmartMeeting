# -*- coding: utf-8 -*-
"""生成「提交痕迹」图：git log 终端渲染图（真实输出）"""
import os, sys, subprocess
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))   # 08_期末实训_智能会议系统
sys.path.insert(0, os.path.join(ROOT, "05_过程文档", "_tools"))
from code_shot import shot_text

OUT = os.path.join(HERE, "02_git_log_提交记录.png")

log = subprocess.run(
    ["git", "-C", ROOT, "-c", "core.quotepath=false", "log",
     "--stat=120,72,60", "--date=format:%m-%d %H:%M",
     "--pretty=format:%h %ad %an  %s"],
    capture_output=True, text=True, encoding="utf-8", errors="replace").stdout.strip()

texts = ["smartmeeting> git log --stat --pretty=\"%h %ad %an  %s\"", ""]
lines = log.splitlines()
# 控制单图高度：最多取前 90 行；若过长，换用 --oneline 简表
if len(lines) > 110:
    log = subprocess.run(
        ["git", "-C", ROOT, "log", "--date=format:%m-%d %H:%M",
         "--pretty=format:%h %ad %an  %s", "--shortstat"],
        capture_output=True, text=True, encoding="utf-8", errors="replace").stdout.strip()
    lines = log.splitlines()
texts += lines
shot_text("\n".join(texts), OUT, title="终端 — SmartMeeting 仓库 git log --stat（真实提交记录）", size=12.6, language="bash", min_w=1180)
print("lines:", len(lines))
