#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
本地 Whisper 语音转写服务（OpenAI 兼容接口）
================================================

用途
----
「智能会议系统」桌面端（JavaFX）在会议结束并录制出 mp4 后：
    FFmpeg 抽取 16kHz 单声道 wav  ->  POST /v1/audio/transcriptions  ->  生成会议纪要
本脚本用 faster-whisper 在**本机离线**完成语音转写，接口形态对齐 OpenAI
Audio Transcriptions API，因此后续如需切换云端 Whisper 只需换 baseUrl / apiKey。

启动
----
    .venv\\Scripts\\python.exe whisper_server.py
    .venv\\Scripts\\python.exe whisper_server.py --port 8790 --model small
    .venv\\Scripts\\python.exe whisper_server.py --download-only     # 只准备模型

环境变量（命令行参数优先）
--------------------------
    WHISPER_MODEL       模型名或本地模型目录，默认 small（small/base/tiny/medium/large-v3）
    WHISPER_DEVICE      cpu（默认） / cuda / auto（先试 cuda，失败回落 cpu）
    WHISPER_COMPUTE     int8（默认） / float16 / int8_float16 / float32；cuda 下默认 float16
    WHISPER_PORT        监听端口，默认 8790
    WHISPER_HOST        监听地址，默认 127.0.0.1
    WHISPER_MODELS_DIR  模型缓存目录，默认 <脚本目录>/models
    WHISPER_LANGUAGE    默认转写语言，默认 zh
    WHISPER_CPU_THREADS CPU 推理线程数，0=由 ctranslate2 自动决定
    WHISPER_PRELOAD     1=启动后后台预加载模型（默认），0=首次请求时懒加载
    HF_ENDPOINT         模型下载镜像，默认 https://hf-mirror.com（huggingface.co 不可达时必需）

接口
----
    GET  /health                    -> {"status":"ok","model":..,"device":..,"computeType":..,"loaded":true|false}
    POST /v1/audio/transcriptions   -> multipart/form-data
         file            必填，wav/mp3/mp4 等（PyAV 解码）
         model           可选，忽略（本地模型由环境变量决定，兼容 OpenAI 客户端必传该字段）
         language        可选，默认 zh；传 auto 表示自动检测
         response_format 可选，json（默认）| text | verbose_json
"""

from __future__ import annotations

import argparse
import datetime as _dt
import io
import json
import logging
import os
import shutil
import sys
import tempfile
import threading
import time
from pathlib import Path

# ----------------------------------------------------------------------------
# 代码里不做硬编码的路径：一律以脚本所在目录为基准（Java 用 ProcessBuilder 拉起时
# 工作目录可能不是脚本目录，所以这里显式解析成绝对路径）
# ----------------------------------------------------------------------------
SCRIPT_DIR = Path(__file__).resolve().parent
DEFAULT_MODELS_DIR = SCRIPT_DIR / "models"

SERVICE_NAME = "whisper-server"
SERVICE_VERSION = "1.0.0"

LOG = logging.getLogger(SERVICE_NAME)


# ----------------------------------------------------------------------------
# 日志与控制台编码
# ----------------------------------------------------------------------------
def _fix_console_encoding() -> None:
    """统一日志流编码，避免中文在 Windows 上乱码或 UnicodeEncodeError。

    - 输出被重定向（Java ProcessBuilder 接管 stdout/stderr 写日志文件、管道）时：
      强制 utf-8 + 错误替换，保证日志文件是 UTF-8、不会因为个别字符中断；
    - 直接挂在控制台上（学生双击 启动Whisper服务.bat）：保留控制台自身编码
      （中文 Windows 为 GBK），只加 errors="replace"，这样中文能正常显示。
    """
    for stream in (sys.stdout, sys.stderr):
        try:
            if getattr(stream, "isatty", lambda: False)():
                stream.reconfigure(errors="replace")
            else:
                stream.reconfigure(encoding="utf-8", errors="replace")
        except Exception:  # pragma: no cover - 非标准流时忽略
            pass


def _setup_logging(level: str = "INFO") -> None:
    _fix_console_encoding()
    handler = logging.StreamHandler(sys.stdout)
    handler.setFormatter(
        logging.Formatter(
            fmt="[%(asctime)s] [%(levelname)s] [%(name)s] %(message)s",
            datefmt="%Y-%m-%d %H:%M:%S",
        )
    )
    root = logging.getLogger()
    root.handlers.clear()
    root.addHandler(handler)
    root.setLevel(getattr(logging, level.upper(), logging.INFO))
    # Java 侧会 1 秒一次轮询 /health，werkzeug 的访问日志会刷屏，压到 WARNING
    logging.getLogger("werkzeug").setLevel(logging.WARNING)
    for noisy in ("faster_whisper", "huggingface_hub", "urllib3", "filelock"):
        logging.getLogger(noisy).setLevel(logging.WARNING)


class _Config:
    """集中管理配置：环境变量给出默认值，命令行参数可覆盖。"""

    def __init__(self) -> None:
        env = os.environ.get
        self.model = (env("WHISPER_MODEL") or "small").strip()
        self.device = (env("WHISPER_DEVICE") or "cpu").strip().lower()
        # compute 为空表示「按设备自动推导」：cpu->int8，cuda->float16
        self.compute = (env("WHISPER_COMPUTE") or "").strip()
        self.host = (env("WHISPER_HOST") or "127.0.0.1").strip()
        self.port = int(env("WHISPER_PORT") or "8790")
        self.models_dir = Path(env("WHISPER_MODELS_DIR") or str(DEFAULT_MODELS_DIR)).expanduser().resolve()
        self.language = (env("WHISPER_LANGUAGE") or "zh").strip()
        self.cpu_threads = int(env("WHISPER_CPU_THREADS") or "0")
        self.preload = (env("WHISPER_PRELOAD") or "1").strip() not in ("0", "false", "False", "")
        # 注意：HF_ENDPOINT 必须在 import huggingface_hub / faster_whisper 之前写进环境，
        # 否则 huggingface_hub 读到的是默认的 huggingface.co（本机不可达）。
        if not env("HF_ENDPOINT"):
            os.environ["HF_ENDPOINT"] = "https://hf-mirror.com"
        self.hf_endpoint = os.environ["HF_ENDPOINT"]

    def describe(self) -> str:
        return (
            f"model={self.model} device={self.device} compute={self.compute or '<auto>'} "
            f"host={self.host} port={self.port} modelsDir={self.models_dir} "
            f"language={self.language} cpuThreads={self.cpu_threads or 'auto'} "
            f"preload={self.preload} HF_ENDPOINT={self.hf_endpoint}"
        )


# ----------------------------------------------------------------------------
# 模型持有者：加载（含 cuda->cpu 回落）+ 串行推理锁
# ----------------------------------------------------------------------------
class ModelHolder:
    """只持有一个 WhisperModel 实例；所有 transcribe 调用串行执行。

    faster-whisper(ctranslate2) 的模型实例不是线程安全的，且 CPU int8 下并行推理
    只会互相抢核反而变慢；会议室场景一般一次只有一会议在转写，串行足够。
    """

    def __init__(self, cfg: _Config) -> None:
        self.cfg = cfg
        self.model = None                # WhisperModel 实例
        self.device = cfg.device         # 实际生效的设备（回落成功后会被改写）
        self.compute_type = cfg.compute or ("float16" if cfg.device == "cuda" else "int8")
        self.model_path = ""
        self.load_seconds = 0.0
        self.load_error = ""             # 最终失败原因（仅当 loaded=False 时非空）
        self.infer_lock = threading.Lock()
        self._load_lock = threading.Lock()
        self.infer_count = 0
        self.infer_seconds_total = 0.0
        # ctranslate2 是在**第一次推理**时才去加载 cublas/cudnn 运行库的，
        # 所以「模型加载成功」不代表 GPU 可用（实测本机就是这种：load OK，infer 报
        # Library cublas64_12.dll is not found）。这个标记记录这种运行时回落。
        self._force_cpu = False
        self.cuda_error = ""

    # -- 候选 (device, compute_type) 列表：按优先级尝试，前一个失败自动垫下一个 ----
    def _candidates(self) -> list[tuple[str, str]]:
        wanted = self.device
        explicit_compute = self.cfg.compute  # 空串=自动
        cpu_pair = ("cpu", explicit_compute or "int8")

        if self._force_cpu:
            return [cpu_pair]
        if wanted == "cpu":
            return [cpu_pair]
        if wanted == "cuda":
            cuda_pair = ("cuda", explicit_compute or "float16")
            return [cuda_pair, cpu_pair]  # cuda 起不来就回落 cpu（打印真实原因）
        if wanted == "auto":
            return [("cuda", explicit_compute or "float16"), cpu_pair]
        # 兜底：非法值按 cpu 处理
        LOG.warning("未知 WHISPER_DEVICE=%s，按 cpu 处理", wanted)
        return [cpu_pair]

    @property
    def loaded(self) -> bool:
        return self.model is not None

    def ensure_loaded(self) -> None:
        """线程安全的懒加载；已加载直接返回。"""
        if self.model is not None:
            return
        with self._load_lock:
            if self.model is not None:
                return
            self._load_locked()

    def _resolve_model_arg(self) -> str:
        """决定交给 WhisperModel 的 model 参数。

        1) WHISPER_MODEL 本身就是目录路径（含 model.bin）-> 直接用，完全离线；
        2) models_dir 下已存在 faster-whisper-<name> 目录（由 download_model_from_mirror.py
           兜底下载而来，含 model.bin）-> 用该目录，完全离线，不再访问 huggingface API；
        3) 否则把模型名交给 faster-whisper，由 huggingface_hub 走 HF_ENDPOINT 下载到
           download_root=models_dir。

        之所以要有 2)：hf-mirror 的 /api/models/... 端点实测常返回 502，而 /resolve/main
        直链稳定；直链下载后的目录可以直接加载。
        """
        raw = self.cfg.model
        p = Path(raw)
        if p.is_dir() and (p / "model.bin").exists():
            return str(p.resolve())
        local_dir = self.cfg.models_dir / f"faster-whisper-{raw}"
        if (local_dir / "model.bin").exists():
            return str(local_dir.resolve())
        return raw

    def _load_locked(self) -> None:
        from faster_whisper import WhisperModel  # 延迟导入：确保 HF_ENDPOINT 已生效

        self.cfg.models_dir.mkdir(parents=True, exist_ok=True)
        model_arg = self._resolve_model_arg()
        if model_arg != self.cfg.model:
            LOG.info("检测到本地模型目录，离线加载：%s", model_arg)
        errors: list[str] = []
        for dev, ctype in self._candidates():
            t0 = time.perf_counter()
            LOG.info("正在加载模型：model=%s device=%s compute_type=%s（首次需下载，可能较慢）",
                     model_arg, dev, ctype)
            try:
                kwargs = dict(
                    device=dev,
                    compute_type=ctype,
                    download_root=str(self.cfg.models_dir),
                )
                if self.cfg.cpu_threads > 0:
                    kwargs["cpu_threads"] = self.cfg.cpu_threads
                model = WhisperModel(model_arg, **kwargs)
                self.model = model
                self.device = dev
                self.compute_type = ctype
                self.load_seconds = round(time.perf_counter() - t0, 2)
                self.model_path = self._detect_model_path()
                self.load_error = ""
                LOG.info("模型加载成功：device=%s compute_type=%s 耗时=%.2fs 路径=%s",
                         dev, ctype, self.load_seconds, self.model_path or "<未知>")
                return
            except Exception as exc:  # noqa: BLE001 - 需要把真实原因完整打出来
                cost = time.perf_counter() - t0
                msg = f"{type(exc).__name__}: {exc}"
                errors.append(f"[{dev}/{ctype}] {msg}")
                LOG.error("模型加载失败（device=%s compute_type=%s，耗时=%.2fs）：%s",
                          dev, ctype, cost, msg)
                # 明确告知后续动作：还有候选就说明会回落
                LOG.info("尝试下一个候选配置……")
        self.load_error = " | ".join(errors) if errors else "unknown error"
        LOG.error("所有候选配置均加载失败：%s", self.load_error)

    def _detect_model_path(self) -> str:
        """在 models 目录里找出实际模型快照目录（含 model.bin 的那一层）。"""
        try:
            hits = sorted(self.cfg.models_dir.rglob("model.bin"), key=lambda p: p.stat().st_mtime)
            if hits:
                return str(hits[-1].parent)
        except Exception:  # pragma: no cover
            pass
        return ""

    def status(self) -> dict:
        return {
            "status": "ok",
            "model": self.cfg.model,
            "device": self.device,
            "computeType": self.compute_type,
            "loaded": self.loaded,
        }

    # -- 推理 -----------------------------------------------------------------
    @staticmethod
    def _is_cuda_runtime_error(exc: BaseException) -> bool:
        msg = str(exc).lower()
        keys = ("cublas", "cudnn", "cuda", "cuda runtime", "no kernel image", "out of memory")
        return any(k in msg for k in keys)

    def _reload_on_cpu(self, reason: str) -> None:
        """推理阶段发现 CUDA 运行库缺失时的兜底：改用 CPU int8 重新加载模型。"""
        with self._load_lock:
            self.cuda_error = reason
            self._force_cpu = True
            self.model = None
            self.device = "cpu"
            self.compute_type = self.cfg.compute or "int8"
            self._load_locked()

    def transcribe(self, audio_path: str, language: str | None):
        """返回 (全文, info, segments, 推理耗时秒, 治理标记)。调用方需已 ensure_loaded()。"""
        with self.infer_lock:
            try:
                return self._infer_once(audio_path, language)
            except Exception as exc:  # noqa: BLE001
                # 只有「GPU 运行库不可用」这种可预期的情况才自动回落重试一次，其余直接抛出
                if self.device != "cuda" or not self._is_cuda_runtime_error(exc):
                    raise
                LOG.error("推理阶段 CUDA 不可用：%s: %s", type(exc).__name__, exc)
                LOG.error("原因通常是缺少 CUDA 运行库（cublas64_12.dll / cudnn*.dll），"
                          "或显卡驱动版本与 ctranslate2 4.9 不匹配；自动回落到 CPU int8 重试一次")
                self._reload_on_cpu(f"{type(exc).__name__}: {exc}")
                if not self.loaded:
                    raise RuntimeError(f"CUDA 失败且 CPU 回落也失败：{self.load_error}") from exc
                LOG.info("已回落到 cpu/int8，重新转写……")
                return self._infer_once(audio_path, language)

    def _infer_once(self, audio_path: str, language: str | None):
        t0 = time.perf_counter()
        segments_iter, info = self.model.transcribe(
            audio_path,
            language=language,
            vad_filter=True,          # 过滤静音/噪声段，避免模型在静音上「幻听」
            beam_size=5,
            word_timestamps=False,
            condition_on_previous_text=False,  # 降低长音频复读/幻觉传播
        )
        duration = float(getattr(info, "duration", 0.0) or 0.0)
        seg_list: list[dict] = []
        parts: list[str] = []
        trimmed = 0
        for seg in segments_iter:
            text = (seg.text or "").strip()
            start, end = float(seg.start), float(seg.end)
            # 幻觉「复读机」时，faster-whisper 会产出时间戳远超音频总长的片段
            # （实测 14s 录音出现到 33s 的 OK 片段），这类片段直接丢弃
            if duration > 0.5 and start >= duration - 0.05:
                trimmed += 1
                continue
            if not text:
                continue
            seg_list.append(
                {
                    "id": len(seg_list),
                    "start": round(start, 2),
                    "end": round(min(end, duration) if duration > 0.5 else end, 2),
                    "text": text,
                }
            )
            parts.append(text)
        elapsed = time.perf_counter() - t0
        full_text = _join_segments(parts)

        # ---- 幻觉/复读治理：只做标记与告警，绝不偷偷改写文本 ----
        # 依据 OpenAI Whisper 原版论文的做法：文本压缩比过高 = 复读机式幻觉
        suspicious = False
        warnings: list[str] = []
        if trimmed > 0:
            suspicious = True
            warnings.append(f"{trimmed} segments dropped: timestamp beyond audio duration")
        ratio = _compression_ratio(full_text)
        if len(full_text) >= 40 and ratio >= 2.0:
            suspicious = True
            warnings.append(f"possible repetition hallucination (compression ratio {ratio:.2f})")
        if _is_repetition_loop(full_text):
            suspicious = True
            warnings.append("possible repetition hallucination (same short text repeated)")
        if suspicious:
            LOG.warning("转写结果可疑（疑似静音幻觉/复读）：%s；文本=%s", "; ".join(warnings), full_text[:120])

        flags = {
            "suspicious": suspicious,
            "warning": "; ".join(warnings) if warnings else None,
            "trimmedSegments": trimmed,
            "compressionRatio": round(ratio, 2),
        }
        self.infer_count += 1
        self.infer_seconds_total += elapsed
        return full_text, info, seg_list, elapsed, flags


def _compression_ratio(text: str) -> float:
    """字节数 / zlib 压缩后字节数。正常语音 ~1.0~1.4，复读机式幻觉会明显偏高（>2.0）。"""
    import zlib

    raw = (text or "").encode("utf-8")
    if not raw:
        return 0.0
    return len(raw) / max(len(zlib.compress(raw)), 1)


def _is_repetition_loop(text: str) -> bool:
    """短文本的「复读机」检测：整段由同一个 ≤8 字的单元重复 ≥3 次组成。

    实测静音/低信噪比录音会被 small 模型幻觉成「謝謝謝謝謝謝謝謝謝謝」这种，长度不足 40
    字，压缩比规则抓不到（压缩比只有 2.14 但阈值判定要求长度 ≥40），所以再补这条。
    """
    t = (text or "")
    for ch in (" ", "\u3000", ",", "，", ".", "。", "、", "!", "！"):
        t = t.replace(ch, "")
    n = len(t)
    if n < 6:
        return False
    for unit_len in range(1, min(9, n // 3 + 1)):
        unit = t[:unit_len]
        if unit * (n // unit_len) == t:
            return True
    return False


def _join_segments(parts: list[str]) -> str:
    """中文直接拼接，英文/数字之间补空格（按首尾字符是否为 ASCII 字母数字判断）。"""
    out = ""
    for p in parts:
        p = p.strip()
        if not p:
            continue
        if out and _is_ascii_word(out[-1]) and _is_ascii_word(p[0]):
            out += " "
        out += p
    return out


def _is_ascii_word(ch: str) -> bool:
    return ch.isascii() and (ch.isalnum() or ch in ",.;:!?%")


# ----------------------------------------------------------------------------
# Flask 应用
# ----------------------------------------------------------------------------
def create_app(holder: ModelHolder, cfg: _Config):
    from flask import Flask, jsonify, request

    app = Flask(SERVICE_NAME)
    app.json.ensure_ascii = False          # 让中文原样输出而不是 \uXXXX
    app.json.sort_keys = False
    app.config["MAX_CONTENT_LENGTH"] = 1024 * 1024 * 1024  # 1GB 上限，足够长会议音频

    def _err(status: int, message: str, err_type: str = "invalid_request_error"):
        return jsonify({"error": {"message": message, "type": err_type}}), status

    def _bad_request_missing_file():
        """OpenAI 兼容的 400 响应体。"""
        return _err(400, "file is required: please upload multipart/form-data with field name 'file'")

    # ------------------------------------------------------------------ /health
    @app.get("/health")
    def health():
        body = holder.status()
        body["version"] = SERVICE_VERSION
        body["modelsDir"] = str(cfg.models_dir)
        body["loadSeconds"] = holder.load_seconds
        body["modelPath"] = holder.model_path
        body["totalTranscriptions"] = holder.infer_count
        body["inferSecondsTotal"] = round(holder.infer_seconds_total, 2)
        if holder.cuda_error:
            body["cudaError"] = holder.cuda_error
        if holder.load_error and not holder.loaded:
            body["loadError"] = holder.load_error
        return jsonify(body), 200

    @app.get("/")
    def root():
        return jsonify(
            {
                "service": SERVICE_NAME,
                "version": SERVICE_VERSION,
                "endpoints": ["GET /health", "POST /v1/audio/transcriptions"],
                "model": cfg.model,
                "device": holder.device,
                "computeType": holder.compute_type,
                "loaded": holder.loaded,
            }
        ), 200

    # ------------------------------------------- /v1/audio/transcriptions
    @app.post("/v1/audio/transcriptions")
    def transcriptions():
        # 1) 参数校验：缺 file -> 400（OpenAI 同款错误体）
        if "file" not in request.files:
            return _bad_request_missing_file()
        upload = request.files["file"]
        if upload is None or not (upload.filename or "").strip():
            return _bad_request_missing_file()

        # 2) 表单字段（model 字段按 OpenAI 客户端习惯忽略；真正的模型由服务端环境变量决定）
        raw_language = (request.form.get("language") or "").strip()
        if raw_language.lower() in ("", "auto", "none", "null"):
            language = cfg.language if raw_language == "" else None
        else:
            language = raw_language
        if cfg.language == "" and raw_language == "":
            language = None

        response_format = (request.form.get("response_format") or "json").strip().lower()
        if response_format not in ("json", "text", "verbose_json"):
            return _err(400, f"invalid response_format: {response_format!r} "
                             f"(supported: json, text, verbose_json)")

        # 3) 落临时文件（faster-whisper 通过 PyAV 按路径解码，支持 wav/mp3/mp4/m4a 等）
        suffix = Path(upload.filename or "audio.wav").suffix.lower()
        if len(suffix) > 10 or not suffix.startswith("."):
            suffix = ".wav"
        work_dir = tempfile.mkdtemp(prefix="whisper_req_")
        audio_path = os.path.join(work_dir, "audio" + suffix)
        try:
            upload.save(audio_path)
            size_kb = os.path.getsize(audio_path) / 1024.0

            # 4) 模型未加载（懒加载或上次加载失败）时再试一次
            if not holder.loaded:
                holder.ensure_loaded()
            if not holder.loaded:
                return _err(503, "whisper model is not loaded: " + (holder.load_error or "unknown"),
                            err_type="service_unavailable")

            LOG.info("收到转写请求：file=%s size=%.1fKB language=%s response_format=%s",
                     upload.filename, size_kb, language or "auto", response_format)
            t_all = time.perf_counter()
            try:
                text, info, seg_list, infer_sec, flags = holder.transcribe(audio_path, language)
            except Exception as exc:  # noqa: BLE001
                LOG.exception("转写失败")
                return _err(500, f"transcription failed: {type(exc).__name__}: {exc}",
                            err_type="server_error")
            total_sec = time.perf_counter() - t_all
            duration = float(getattr(info, "duration", 0.0) or 0.0)
            detected_lang = getattr(info, "language", language) or ""
            lang_prob = float(getattr(info, "language_probability", 0.0) or 0.0)
            rtf = (infer_sec / duration) if duration > 0 else 0.0
            LOG.info("转写完成：audio=%.2fs 推理=%.2fs 总耗时=%.2fs RTF=%.2f 语言=%s(p=%.2f) 片段数=%d 字数=%d",
                     duration, infer_sec, total_sec, rtf, detected_lang, lang_prob,
                     len(seg_list), len(text))
            LOG.info("转写文本（前 200 字）：%s", text[:200])

            # 5) 按 response_format 返回
            if response_format == "text":
                return app.response_class(text, status=200, mimetype="text/plain; charset=utf-8")

            if response_format == "verbose_json":
                return jsonify(
                    {
                        "task": "transcribe",
                        "language": detected_lang,
                        "language_probability": round(lang_prob, 4),
                        "duration": round(duration, 2),
                        "text": text,
                        "segments": seg_list,
                        "model": cfg.model,
                        "device": holder.device,
                        "computeType": holder.compute_type,
                        "elapsedSeconds": round(total_sec, 2),
                        "realTimeFactor": round(rtf, 3),
                        # 幻觉/复读治理标记：suspicious=true 时建议 Java 侧把该会议转写
                        # 标记为「待人工复核」，而不是直接生成纪要
                        "suspicious": flags["suspicious"],
                        "warning": flags["warning"],
                        "trimmedSegments": flags["trimmedSegments"],
                        "compressionRatio": flags["compressionRatio"],
                    }
                ), 200

            # 默认 json：只给 text（严格对齐 OpenAI 的最小响应，便于直接换云端 OpenAI）
            return jsonify({"text": text}), 200
        finally:
            shutil.rmtree(work_dir, ignore_errors=True)  # 临时文件用完即删

    # 任何未捕获异常也返回 OpenAI 风格 JSON，避免 Java 侧解析到 HTML 报错页
    @app.errorhandler(404)
    def _not_found(_e):
        return _err(404, "not found", err_type="invalid_request_error")

    @app.errorhandler(405)
    def _not_allowed(_e):
        return _err(405, "method not allowed", err_type="invalid_request_error")

    @app.errorhandler(413)
    def _too_large(_e):
        return _err(413, "audio file too large (max 1GB)", err_type="invalid_request_error")

    @app.errorhandler(500)
    def _internal(_e):
        return _err(500, "internal server error", err_type="server_error")

    return app


# ----------------------------------------------------------------------------
# 启动流程
# ----------------------------------------------------------------------------
def _print_banner(cfg: _Config, holder: ModelHolder, args: argparse.Namespace) -> None:
    if args.download_only:
        return
    lines = [
        "=" * 78,
        f" {SERVICE_NAME} v{SERVICE_VERSION}  -  faster-whisper 本地语音转写（OpenAI 兼容）",
        "=" * 78,
        f" 配置      : {cfg.describe()}",
        f" 监听      : http://{cfg.host}:{cfg.port}",
        f" 健康检查  : GET  http://{cfg.host}:{cfg.port}/health",
        f" 转写接口  : POST http://{cfg.host}:{cfg.port}/v1/audio/transcriptions (multipart: file)",
        f" 启动时间  : {_dt.datetime.now().strftime('%Y-%m-%d %H:%M:%S')}",
        "=" * 78,
    ]
    for ln in lines:
        print(ln, flush=True)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="本地 Whisper 语音转写服务（OpenAI 兼容 /v1/audio/transcriptions）"
    )
    parser.add_argument("--model", help="模型名或本地目录（覆盖 WHISPER_MODEL）")
    parser.add_argument("--device", help="cpu / cuda / auto（覆盖 WHISPER_DEVICE）")
    parser.add_argument("--compute", help="int8 / float16 / int8_float16 / float32（覆盖 WHISPER_COMPUTE）")
    parser.add_argument("--host", help="监听地址（覆盖 WHISPER_HOST）")
    parser.add_argument("--port", type=int, help="监听端口（覆盖 WHISPER_PORT）")
    parser.add_argument("--models-dir", help="模型缓存目录（覆盖 WHISPER_MODELS_DIR）")
    parser.add_argument("--language", help="默认转写语言（覆盖 WHISPER_LANGUAGE）")
    parser.add_argument("--download-only", action="store_true",
                        help="只下载/加载模型并打印模型路径后退出（离线准备模型用）")
    parser.add_argument("--log-level", default=os.environ.get("WHISPER_LOG_LEVEL", "INFO"))
    args = parser.parse_args(argv)

    _setup_logging(args.log_level)

    # 环境变量先于配置对象生效：命令行参数在这里回写 env，保证 _Config 读到覆盖值
    if args.device:
        os.environ["WHISPER_DEVICE"] = args.device
    if args.compute:
        os.environ["WHISPER_COMPUTE"] = args.compute
    if args.host:
        os.environ["WHISPER_HOST"] = args.host
    if args.port:
        os.environ["WHISPER_PORT"] = str(args.port)
    if args.models_dir:
        os.environ["WHISPER_MODELS_DIR"] = args.models_dir
    if args.language is not None:
        os.environ["WHISPER_LANGUAGE"] = args.language
    if args.model:
        os.environ["WHISPER_MODEL"] = args.model

    try:
        cfg = _Config()
    except ValueError as exc:
        LOG.error("配置解析失败：%s", exc)
        return 2

    # 依赖自检：给出比 traceback 更可读的提示
    try:
        import faster_whisper  # noqa: F401
    except Exception as exc:  # noqa: BLE001
        LOG.error("无法导入 faster_whisper（%s）。请先执行 安装Whisper环境.bat 或 "
                  "pip install -r requirements.txt", exc)
        return 3
    try:
        import flask  # noqa: F401
    except Exception as exc:  # noqa: BLE001
        LOG.error("无法导入 flask（%s）。请先执行 pip install flask", exc)
        return 3

    LOG.info("%s v%s 启动，配置：%s", SERVICE_NAME, SERVICE_VERSION, cfg.describe())

    holder = ModelHolder(cfg)

    # ---------------- --download-only：只准备模型 ----------------
    if args.download_only:
        t0 = time.perf_counter()
        holder.ensure_loaded()
        cost = time.perf_counter() - t0
        if not holder.loaded:
            LOG.error("模型准备失败：%s", holder.load_error)
            return 1
        total_bytes = 0
        try:
            for p in cfg.models_dir.rglob("*"):
                if p.is_file():
                    total_bytes += p.stat().st_size
        except Exception:  # pragma: no cover
            pass
        print("", flush=True)
        print("=" * 78, flush=True)
        print(f" 模型准备完成：{cfg.model}", flush=True)
        print(f" 设备/精度   ：{holder.device} / {holder.compute_type}", flush=True)
        print(f" 模型路径    ：{holder.model_path or '<未定位到 model.bin>'}", flush=True)
        print(f" 模型目录    ：{cfg.models_dir}", flush=True)
        print(f" 目录占用    ：{total_bytes / (1024 * 1024):.1f} MB", flush=True)
        print(f" 总耗时      ：{cost:.1f} s", flush=True)
        print("=" * 78, flush=True)
        return 0

    # ---------------- 正常启动 ----------------
    _print_banner(cfg, holder, args)

    if cfg.preload:
        def _preload() -> None:
            try:
                holder.ensure_loaded()
            except Exception:  # noqa: BLE001
                LOG.exception("后台预加载模型异常")
            if holder.loaded:
                LOG.info("后台预加载完成，服务已就绪（GET /health -> loaded=true）")
            else:
                LOG.error("后台预加载失败，服务仅能返回 /health（loaded=false）：%s", holder.load_error)

        threading.Thread(target=_preload, name="model-preload", daemon=True).start()
    else:
        LOG.info("WHISPER_PRELOAD=0：模型将在首次转写请求时懒加载")

    app = create_app(holder, cfg)

    # 直接用 werkzeug 的 run：生产/教学场景下足够；threaded=True 让 /health 在转写期间仍可响应
    from werkzeug.serving import make_server

    try:
        server = make_server(cfg.host, cfg.port, app, threaded=True)
    except OSError as exc:
        LOG.error("端口 %s:%s 监听失败（可能已被占用）：%s", cfg.host, cfg.port, exc)
        LOG.error("请换个端口（WHISPER_PORT）或先关掉占用该端口的进程")
        return 4
    LOG.info("HTTP 服务已监听 http://%s:%s （Ctrl+C 退出）", cfg.host, cfg.port)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        LOG.info("收到中断信号，正在退出……")
    finally:
        try:
            server.server_close()
        except Exception:  # pragma: no cover
            pass
    return 0


if __name__ == "__main__":
    sys.exit(main())
