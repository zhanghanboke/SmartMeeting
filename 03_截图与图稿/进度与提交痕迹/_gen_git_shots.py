# -*- coding: utf-8 -*-
"""生成「提交痕迹」图：git log 终端渲染图（真实输出，含全部提交与仓库统计）"""
import os, sys, subprocess
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))   # 08_期末实训_智能会议系统
sys.path.insert(0, os.path.join(ROOT, "05_过程文档", "_tools"))
from code_shot import shot_text

OUT = os.path.join(HERE, "02_git_log_提交记录.png")


def git(*args):
    return subprocess.run(["git", "-C", ROOT, "-c", "core.quotepath=false", *args],
                          capture_output=True, text=True, encoding="utf-8", errors="replace").stdout.strip()


def _short(s, n=58):
    return s if len(s) <= n else s[:n] + "…"


log = "\n".join(_short(ln) for ln in git("log", "--date=format:%m-%d %H:%M", "--pretty=format:%h %ad %s").splitlines())
commits = log.splitlines()
n_files = len(git("ls-files").splitlines())

texts = [
    "smartmeeting> git log --date=format:'%m-%d %H:%M' --pretty=format:'%h %ad %s'",
    "",
    log,
    "",
    f"# 共 {len(commits)} 次提交 · git ls-files 跟踪 {n_files} 个文件 · 远程 origin: github.com/zhanghanboke/SmartMeeting",
]
shot_text("\n".join(texts), OUT,
          title=f"终端 — SmartMeeting 仓库 git log（{len(commits)} 次提交 · {n_files} 个跟踪文件）",
          size=12.2, language="bash", min_w=1180)
print("commits:", len(commits), "files:", n_files)
