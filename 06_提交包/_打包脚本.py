# -*- coding: utf-8 -*-
"""提交包打包脚本：生成 06_提交包/张涵240591023_面向对象程序设计期末实训_智能会议系统.zip"""
import os, zipfile, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
ZIP = os.path.join(HERE, "张涵240591023_面向对象程序设计期末实训_智能会议系统.zip")

EXCLUDE_DIRS = {
    "target", "lib", ".venv", "models", "__pycache__", "out", "logs", "tmp",
    "recordings", "minutes", ".git", ".github", "test_audio/results",
}
EXCLUDE_FILES = {"config.local.properties", "download_model.log", "download_model_mirror.log",
                 "pip_install.log", "server_run.log", "acceptance_run.log"}
EXCLUDE_EXT = {".exe", ".class", ".log", ".mp4"}
# 预先排除的整目录相对前缀
EXCLUDE_PREFIX = {
    "03_截图与图稿/测试证据/_",
}


def keep(rel, name):
    parts = rel.replace("\\", "/").split("/")
    for p in parts[:-1]:
        if p in EXCLUDE_DIRS:
            return False
    if name in EXCLUDE_FILES or os.path.splitext(name)[1].lower() in EXCLUDE_EXT:
        return False
    for pref in EXCLUDE_PREFIX:
        if rel.replace("\\", "/").startswith(pref):
            return False
    # 只保留最终报告 docx（排除临时/底稿副本）
    return True


def add_tree(zf, rel_dir, arc_prefix=None):
    base = os.path.join(ROOT, rel_dir) if rel_dir else ROOT
    for dirpath, dirnames, filenames in os.walk(base):
        dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
        for fn in sorted(filenames):
            full = os.path.join(dirpath, fn)
            rel = os.path.relpath(full, ROOT).replace("\\", "/")
            if not keep(rel, fn):
                continue
            # 02_报告 只打终稿 docx 与底稿
            if rel.startswith("02_报告/") and not (fn.endswith(".docx") or fn == "报告底稿_表格文案.md"):
                continue
            if rel.startswith("01_工程源码/SmartMeeting/tools/whisper/test_audio/"):
                # 仅保留小体积测试音频（供复现 TC-19/20）与脚本
                if fn in ("human_speech_120s.wav", "mic_meeting_14s.wav"):
                    continue
            arc = rel if not arc_prefix else arc_prefix.rstrip("/") + "/" + os.path.relpath(full, base).replace("\\", "/")
            zf.write(full, arc)


def main():
    if os.path.exists(ZIP):
        os.remove(ZIP)
    dirs = ["", "00_先看这里.md"]
    n = 0
    with zipfile.ZipFile(ZIP, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        # 根文件
        for f in ["00_先看这里.md", "README.md", ".gitignore"]:
            p = os.path.join(ROOT, f)
            if os.path.exists(p):
                zf.write(p, f); n += 1
        for d in ["运行脚本", "02_报告", "02_答辩PPT", "04_老师材料", "05_过程文档", "03_截图与图稿", "01_工程源码"]:
            before = len(zf.namelist())
            add_tree(zf, d)
            n += len(zf.namelist()) - before
    size = os.path.getsize(ZIP) / 1024.0 / 1024.0
    print("saved:", ZIP)
    print("files:", len(zf.namelist()), "size: %.2f MB" % size)
    # 结构抽样
    names = sorted(zf.namelist())
    tops = {}
    for x in names:
        k = "/".join(x.split("/")[:2])
        tops[k] = tops.get(k, 0) + 1
    for k in list(tops)[:14]:
        print("  %-52s %d" % (k, tops[k]))


if __name__ == "__main__":
    main()
