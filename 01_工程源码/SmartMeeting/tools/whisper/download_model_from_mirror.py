#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
镜像兜底下载脚本：直接从 hf-mirror 拉取 faster-whisper 的 CTranslate2 模型文件
================================================================================

为什么需要它？
    faster-whisper 官方模型下载走 huggingface_hub 的 API
    （GET https://hf-mirror.com/api/models/Systran/faster-whisper-small/revision/main）。
    实测 hf-mirror 的 **API 端点经常 502**（不稳定），而 `/resolve/main/<file>`
    这种直链是稳定的。所以当 whisper_server.py --download-only 报
        LocalEntryNotFoundError: ... 502 Bad Gateway ... /api/models/...
    时，用本脚本把模型文件直接抓下来，落到 models\\faster-whisper-<name>\\ 目录里。

    whisper_server.py 会自动识别该目录（WHISPER_MODEL 传目录也一样），
    之后启动服务完全离线，不再访问网络。

用法
----
    .venv\\Scripts\\python.exe download_model_from_mirror.py small
    .venv\\Scripts\\python.exe download_model_from_mirror.py small --force   # 重新下载
"""

from __future__ import annotations

import argparse
import errno
import os
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent

# Systran/faster-whisper-* 仓库里的文件集合（按体积从小到大，先易后难便于早期发现问题）
# 说明：该仓库**没有** preprocessor_config.json（实测 404），不要加进来；
#       有 version.json / vocabulary.txt / tokenizer.json / config.json / model.bin。
FILES = [
    "config.json",
    "tokenizer.json",
    "vocabulary.txt",
    "model.bin",
]
# 模型体积下限（MB）：用来判断 model.bin 是否下完整了
MIN_SIZE_MB = {"model.bin": 100, "tokenizer.json": 1, "config.json": 0}


def _fmt_bytes(n: float) -> str:
    return f"{n / (1024 * 1024):.2f} MB"


def _download_one(url: str, dest: Path, retries: int, timeout: int) -> tuple[bool, str]:
    """下载单个文件：写 .part 临时文件，成功后原子替换。"""
    tmp = dest.with_suffix(dest.suffix + ".part")
    last_err = ""
    for attempt in range(1, retries + 1):
        try:
            req = urllib.request.Request(
                url,
                headers={
                    "User-Agent": "smart-meeting-whisper-fetcher/1.0",
                    "Accept": "*/*",
                    # 注意：hf-mirror 不支持 Range 断点续传，这里始终整文件下载。
                },
            )
            t0 = time.perf_counter()
            total = 0
            last_log = t0
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                length = int(resp.headers.get("Content-Length") or 0)
                with open(tmp, "wb") as fh:
                    while True:
                        chunk = resp.read(1024 * 256)
                        if not chunk:
                            break
                        fh.write(chunk)
                        total += len(chunk)
                        now = time.perf_counter()
                        if now - last_log >= 2.0:
                            spd = total / max(now - t0, 0.001) / (1024 * 1024)
                            pct = (total / length * 100) if length else 0.0
                            print(f"      ... {_fmt_bytes(total)} / {_fmt_bytes(length) if length else '?'} "
                                  f"({pct:5.1f}%)  {spd:5.1f} MB/s", flush=True)
                            last_log = now
            cost = time.perf_counter() - t0
            if total == 0:
                last_err = "empty response"
                raise IOError(last_err)
            if length and total != length:
                last_err = f"size mismatch: got {total} != {length}"
                raise IOError(last_err)
            os.replace(tmp, dest)
            spd = total / max(cost, 0.001) / (1024 * 1024)
            print(f"      OK  {_fmt_bytes(total)}  用时 {cost:.1f}s  平均 {spd:.1f} MB/s", flush=True)
            return True, ""
        except Exception as exc:  # noqa: BLE001
            last_err = f"{type(exc).__name__}: {exc}"
            code = getattr(exc, "code", "")
            print(f"      [第 {attempt}/{retries} 次失败] {last_err} {code}", flush=True)
            try:
                if tmp.exists():
                    tmp.unlink()
            except OSError:
                pass
            if attempt < retries:
                time.sleep(min(2 * attempt, 8))
    return False, last_err


def main() -> int:
    parser = argparse.ArgumentParser(description="从 hf-mirror 直链下载 faster-whisper 模型文件")
    parser.add_argument("model", nargs="?", default=os.environ.get("WHISPER_MODEL", "small"),
                        help="模型名，如 small / base / medium（默认 small）")
    parser.add_argument("--endpoint", default=os.environ.get("HF_ENDPOINT", "https://hf-mirror.com"),
                        help="镜像地址，默认 https://hf-mirror.com")
    parser.add_argument("--out-dir", default="", help="输出目录，默认 <脚本目录>/models/faster-whisper-<name>")
    parser.add_argument("--retries", type=int, default=12, help="单文件最大重试次数（默认 12）")
    parser.add_argument("--timeout", type=int, default=120, help="单次请求超时秒数（默认 120）")
    parser.add_argument("--force", action="store_true", help="已存在也重新下载")
    args = parser.parse_args()

    name = args.model
    repo = f"Systran/faster-whisper-{name}"
    base = f"{args.endpoint.rstrip('/')}/{repo}/resolve/main"
    out_dir = Path(args.out_dir) if args.out_dir else (SCRIPT_DIR / "models" / f"faster-whisper-{name}")
    out_dir.mkdir(parents=True, exist_ok=True)

    print("=" * 76, flush=True)
    print(f" 直链下载 faster-whisper 模型：{name}（仓库 {repo}）", flush=True)
    print(f" 镜像端点：{base}", flush=True)
    print(f" 输出目录：{out_dir}", flush=True)
    print("=" * 76, flush=True)

    t_all = time.perf_counter()
    failed = []
    for fname in FILES:
        dest = out_dir / fname
        need = MIN_SIZE_MB.get(fname, 0) * 1024 * 1024
        if dest.exists() and not args.force and dest.stat().st_size >= max(need, 1):
            print(f"  [跳过] {fname} 已存在（{_fmt_bytes(dest.stat().st_size)}）", flush=True)
            continue
        print(f"  [下载] {fname}", flush=True)
        ok, err = _download_one(f"{base}/{fname}", dest, args.retries, args.timeout)
        if not ok:
            failed.append((fname, err))
            print(f"  [失败] {fname}：{err}", flush=True)

    cost = time.perf_counter() - t_all
    print("=" * 76, flush=True)
    if failed:
        print(f" 下载未完成（耗时 {cost:.1f}s），失败文件：", flush=True)
        for f, e in failed:
            print(f"   - {f}: {e}", flush=True)
        print(" 请直接重新运行本脚本，已完成的文件会自动跳过。", flush=True)
        return 1
    total = sum(p.stat().st_size for p in out_dir.iterdir() if p.is_file())
    print(f" 下载完成：{out_dir}", flush=True)
    print(f" 目录大小：{_fmt_bytes(total)}  总耗时：{cost:.1f}s", flush=True)
    print("=" * 76, flush=True)
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        print("\n已中断（已下载完成的文件会保留，重新运行可继续）", flush=True)
        sys.exit(130)
