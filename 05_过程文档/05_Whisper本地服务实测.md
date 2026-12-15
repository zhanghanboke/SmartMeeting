# 05 · 本地 Whisper 语音转写服务实测

> 所属实训：武汉商学院 · 面向对象程序设计 · 期末实训「智能会议系统」
> 测试日期：2026-12-15
> 测试人：安智体（智能体应用工程师，agent-app-engineer）
> 实测环境：本机开发机（Windows 11 中文版 + RTX 4060 Laptop 8G + i9-14900HX / 63.8GB RAM）
> 结论一句话：**faster-whisper small + CPU int8 本地离线转写可用，RTF 0.13~0.19（约为音频时长的 1/5~1/7），18.85s 中文会议音频 3.1s 出稿；但 small 模型存在同音字误识，且在静音/低信噪比录音上会出现「复读机」式幻觉，已在服务端加治理标记。**

---

## 1. 交付物与文件清单

所有服务端文件都在 `01_工程源码\SmartMeeting\tools\whisper\` 下：

| 文件 / 目录 | 说明 |
|---|---|
| `whisper_server.py` | 本地 Whisper 服务（Python 3.13 + Flask + faster-whisper），OpenAI 兼容 `POST /v1/audio/transcriptions` + `GET /health`，支持 `--download-only` |
| `requirements.txt` | 实际装到的版本号（含 `av==16.1.0` 的强制锁版本原因注释） |
| `启动Whisper服务.bat` | 双击启动（GBK 编码，中文 Windows 控制台直接可读）；Java 侧不依赖它，直接拉起 `whisper_server.py` |
| `安装Whisper环境.bat` | 一键：创建 `.venv` → `pip install -r requirements.txt` → `--download-only` 准备模型 |
| `download_model_from_mirror.py` | **兜底脚本**：hf-mirror 的 API 502 时，用 `/resolve/main` 直链把模型文件抓下来 |
| `models\faster-whisper-small\` | 实际下载好的 small 模型（463.7 MB），服务端检测到就直接离线加载 |
| `.venv\` | Python 3.13.14 虚拟环境（319 MB），只装着本项目依赖，不动系统全局 Python |
| `test_audio\` | 实测音频样本 + `results\` 下的原始返回 JSON / 服务端日志（全部真实测得） |

实测样本（`test_audio\`）：

| 文件 | 类型 | 来源与说明 |
|---|---|---|
| `tts_meeting_16k.wav` | 中文 TTS 合成，18.85s | Windows SAPI 语音「Microsoft Huihui Desktop」朗读会议通知稿（`gen_tts.py` 生成，再 FFmpeg 转 16k 单声道） |
| `tts_meeting_16k.mp4` | AAC-in-MP4，18.88s | 上面那段 wav 封成 mp4，用来验证「直接传 mp4」也能转 |
| `human_speech_20s.wav` | 真实人声（男声讲课），20.00s | 从本机既有录屏《分析讲解录屏.mp4》60~80s 抽取，内容为观察者模式讲解 |
| `human_speech_120s.wav` | 真实人声，120.00s | 同一录屏 60~180s，用于长音频 RTF 与稳定性测试 |
| `mic_speech_8s.wav` | 本机麦克风实录，7.98s | `ffmpeg -f dshow -i audio="麦克风阵列 (2- Realtek(R) Audio)"`，房间底噪、无有效人声（mean -43.9 dB / max -17.8 dB） |
| `mic_meeting_14s.wav` | 本机麦克风实录，13.98s | 外放 TTS 期间同步录麦克风 14s（mean -38.1 dB / max -16.1 dB），属于远端拾音、低信噪比 |

---

## 2. 环境与包版本（实测）

| 项 | 值 |
|---|---|
| 操作系统 | Windows 11 家庭版 中文版 10.0.26300 |
| CPU / RAM | Intel Core i9-14900HX（24 核 32 线程）/ 63.8 GB |
| GPU | NVIDIA GeForce RTX 4060 Laptop GPU（驱动 32.0.16.1771）；`ctranslate2.get_cuda_device_count()` = **1** |
| Python | 3.13.14（`.venv` 虚拟环境；`pyvenv.cfg` 的 home 指向 `...\python\versions\3.13.12`） |
| faster-whisper | **1.2.1** |
| Flask | **3.1.3** |
| ctranslate2 | 4.9.3 |
| onnxruntime | 1.32.0（Silero VAD 用） |
| av（PyAV） | **16.1.0**（必须锁，见 §7 踩坑 #3） |
| huggingface-hub | 2.7.0 |
| tokenizers | 0.23.3 |
| numpy | 2.5.5 |
| Werkzeug | 3.1.9 |
| comtypes | 1.5.0（**仅**用于调 SAPI 合成 TTS 测试音频，服务运行不需要） |

依赖安装：阿里云镜像实测只有几十 KB/s，卡在 `onnxruntime 16.7MB` 15 分钟未完成；换 **腾讯云镜像** `-i https://mirrors.cloud.tencent.com/pypi/simple` 后一次装完，实际安装日志见 `test_audio\results\pip_install_tencent.log`（结尾 `Successfully installed ... faster-whisper-1.2.1 ... flask-3.1.3 ...`）。

---

## 3. 模型：small（名称 / 大小 / 下载耗时）

| 项 | 实测值 |
|---|---|
| 模型 | `Systran/faster-whisper-small`（CTranslate2 转换版，Whisper small） |
| 落盘目录 | `tools\whisper\models\faster-whisper-small\` |
| `model.bin` | **461.15 MB**（483,546,902 字节） |
| `tokenizer.json` / `vocabulary.txt` / `config.json` | 2.10 MB / 0.46 MB / 2,370 B（该仓库**没有** `preprocessor_config.json`，实测 404） |
| 目录合计 | **463.69 MB**（`du -sh models` = 464M） |
| 下载方式 | **hf-mirror `/resolve/main` 直链**（`download_model_from_mirror.py`），因为 API 端点 502（见 §7 踩坑 #2） |
| 下载耗时 | `model.bin` **163.6 s，平均 2.8 MB/s**；整个脚本 **260.0 s**（含 tokenizer 4.1s、以及对不存在的 `preprocessor_config.json` 白重试 12 次约 1 分钟） |
| 离线加载耗时 | **2.76 ~ 4.14 s**（多次重启实测：2.88 / 2.76 / 2.93 / 3.21 / 4.14 s），纯本地读盘，不联网 |

离线验证（`--download-only`，日志原文）：

```
[INFO] 检测到本地模型目录，离线加载：...\tools\whisper\models\faster-whisper-small
[INFO] 模型加载成功：device=cpu compute_type=int8 耗时=2.88s
==============================================================
 模型准备完成：small
 设备/精度   ：cpu / int8
 模型路径    ：...\tools\whisper\models\faster-whisper-small
 目录占用    ：463.7 MB
 总耗时      ：2.9 s
```

> 服务端的模型解析顺序：`WHISPER_MODEL` 本身是目录 → 用目录；否则若 `WHISPER_MODELS_DIR\faster-whisper-<name>\model.bin` 存在 → 用该本地目录（完全离线）；都不满足才交给 huggingface_hub 走 `HF_ENDPOINT` 下载。**当前模型已在本地，启动不会访问网络。**

---

## 4. 启动方式（已实测）

三种方式都实测过：

```bash
# 方式 1：命令行直接起（Java ProcessBuilder 拉的就是这条）
cd 01_工程源码\SmartMeeting\tools\whisper
.venv\Scripts\python.exe whisper_server.py

# 方式 2：双击 启动Whisper服务.bat（实测：改 WHISPER_PORT=8792 起服务成功，/health 200）
# 方式 3：只准备模型（离线安装/校验）
.venv\Scripts\python.exe whisper_server.py --download-only
```

`安装Whisper环境.bat` 也实跑通过（4 步：`.venv` 已存在→跳过；pip 依赖已满足；模型本地首次命中，2.8s；结束提示）。**注意**：两个 `.bat` 是 **GBK 编码**（中文 Windows 的 cmd 才能正确解析中文；UTF-8 + `chcp 65001` 实测会被 cmd 读乱码报「不是内部或外部命令」）。

环境变量（都有默认值）：

| 变量 | 默认 | 说明 |
|---|---|---|
| `WHISPER_MODEL` | `small` | 模型名或本地模型目录 |
| `WHISPER_DEVICE` | `cpu` | `cpu` / `cuda` / `auto`（先试 cuda，失败回落 cpu） |
| `WHISPER_COMPUTE` | 空=自动 | 空时 cpu→`int8`、cuda→`float16` |
| `WHISPER_PORT` | `8790` | 监听端口 |
| `WHISPER_HOST` | `127.0.0.1` | 只监听本机 |
| `WHISPER_MODELS_DIR` | `<脚本目录>\models` | 脚本按 `__file__` 解析成绝对路径 |
| `WHISPER_LANGUAGE` | `zh` | 默认转写语言 |
| `WHISPER_PRELOAD` | `1` | 1=启动后后台线程预加载模型；0=首次请求懒加载 |
| `HF_ENDPOINT` | `https://hf-mirror.com` | 只在需要下载模型时用到 |

命令行参数 `--model --device --compute --port --models-dir --language --download-only` 可覆盖环境变量。

---

## 5. `/health` 真实响应

服务启动日志（`server_run.log` 原文，节选）：

```
[2026-12-15 18:18:08] [INFO] [whisper-server] whisper-server v1.0.0 启动，配置：model=small device=cpu compute=<auto> host=127.0.0.1 port=8790 ...
[2026-12-15 18:18:08] [INFO] [whisper-server] 检测到本地模型目录，离线加载：...\models\faster-whisper-small
[2026-12-15 18:18:08] [INFO] [whisper-server] HTTP 服务已监听 http://127.0.0.1:8790 （Ctrl+C 退出）
[2026-12-15 18:18:12] [INFO] [whisper-server] 模型加载成功：device=cpu compute_type=int8 耗时=4.14s
[2026-12-15 18:18:12] [INFO] [whisper-server] 后台预加载完成，服务已就绪（GET /health -> loaded=true）
```

`curl -s http://127.0.0.1:8790/health` 真实返回：

```json
{
  "status": "ok",
  "model": "small",
  "device": "cpu",
  "computeType": "int8",
  "loaded": true,
  "version": "1.0.0",
  "modelsDir": "C:\\Users\\zhanghan\\Desktop\\202609-202706大三\\面向对象程序设计\\08_期末实训_智能会议系统\\01_工程源码\\SmartMeeting\\tools\\whisper\\models",
  "loadSeconds": 4.14,
  "modelPath": "C:\\Users\\zhanghan\\Desktop\\202609-202706大三\\面向对象程序设计\\08_期末实训\\智能会议系统\\01_工程源码\\SmartMeeting\\tools\\whisper\\models\\faster-whisper-small",
  "totalTranscriptions": 0,
  "inferSecondsTotal": 0.0
}
```

（上面为可读排版，真实响应是单行 JSON、字段顺序与上文一致。）

**Java 侧轮询判据**：HTTP 200 且 `"loaded": true`。模型就绪约 3~4s；就绪前 `/health` 也返回 200，只是 `loaded=false`。转写进行中 `/health` 仍可正常响应（`threaded=True`，推理锁不影响健康检查）。

---

## 6. 转写接口实测

### 6.1 请求示例

```bash
curl -s -X POST http://127.0.0.1:8790/v1/audio/transcriptions \
  -F "file=@test_audio/tts_meeting_16k.wav" \
  -F "model=whisper-1" \
  -F "language=zh" \
  -F "response_format=verbose_json"
```

### 6.2 `response_format=json`（默认）真实返回

```json
{"text":"大家好,今天是智能会议系统期末时训的评审会议,我们讨论会议技要和会员充值的进度。张三负责技要生成模块,李四负责会员充值模块,请各位在周五之前完成连条。"}
```

真实人声 20s（`human_speech_20s.wav`）真实返回：

```json
{"text":"还有第二个核心的讲述是Observe观察者定义更新接口收到通知后执行对应的操作一句话盖后就是就像订阅通知你只要关注了最后有更新给你推送然后"}
```

### 6.3 `response_format=verbose_json` 真实返回（TTS 18.85s，原文）

```json
{
  "task": "transcribe",
  "language": "zh",
  "language_probability": 1.0,
  "duration": 18.85,
  "text": "大家好,今天是智能会议系统期末时训的评审会议,我们讨论会议技要和会员充值的进度。张三负责技要生成模块,李四负责会员充值模块,请各位在周五之前完成连条。",
  "segments": [
    {"id": 0, "start": 0.0,  "end": 5.5,  "text": "大家好,今天是智能会议系统期末时训的评审会议,"},
    {"id": 1, "start": 5.5,  "end": 9.6,  "text": "我们讨论会议技要和会员充值的进度。"},
    {"id": 2, "start": 9.6,  "end": 15.1, "text": "张三负责技要生成模块,李四负责会员充值模块,"},
    {"id": 3, "start": 15.1, "end": 18.6, "text": "请各位在周五之前完成连条。"}
  ],
  "model": "small",
  "device": "cpu",
  "computeType": "int8",
  "elapsedSeconds": 3.16,
  "realTimeFactor": 0.17,
  "suspicious": false,
  "warning": null,
  "trimmedSegments": 0,
  "compressionRatio": 1.25
}
```

真实人声 `verbose_json`（20s）的 segments 节选（共 9 段，带时间戳可用于纪要标注「谁在什么时候说了什么」）：

```json
[
  {"id": 0, "start": 0.0,  "end": 2.28, "text": "还有第二个核心的讲述是"},
  {"id": 1, "start": 2.84, "end": 4.48, "text": "Observe观察者"},
  {"id": 2, "start": 5.48, "end": 7.04, "text": "定义更新接口"},
  {"id": 3, "start": 7.64, "end": 9.96, "text": "收到通知后执行对应的操作"},
  {"id": 4, "start": 11.08, "end": 12.36, "text": "一句话盖后就是"}
]
```

### 6.4 `response_format=text` 真实返回

```
大家好,今天是智能会议系统期末时训的评审会议,我们讨论会议技要和会员充值的进度。张三负责技要生成模块,李四负责会员充值模块,请各位在周五之前完成连条。
```

### 6.5 错误分支实测

| 场景 | HTTP | 真实返回 |
|---|---|---|
| 缺 `file`（只传 `model`） | **400** | `{"error":{"message":"file is required: please upload multipart/form-data with field name 'file'","type":"invalid_request_error"}}` |
| `response_format=srt`（不支持） | **400** | `{"error":{"message":"invalid response_format: 'srt' (supported: json, text, verbose_json)","type":"invalid_request_error"}}` |
| `GET /v1/models`（未实现） | **404** | `{"error":{"message":"not found","type":"invalid_request_error"}}` |
| 模型未加载成功 | 503 | `{"error":{"message":"whisper model is not loaded: ...","type":"service_unavailable"}}`（代码路径，本次实测未触发） |
| 转写抛异常 | 500 | `{"error":{"message":"transcription failed: ...","type":"server_error"}}`（代码路径，本次实测未触发） |

`GET /` 真实返回：`{"service":"whisper-server","version":"1.0.0","endpoints":["GET /health","POST /v1/audio/transcriptions"],"model":"small","device":"cpu","computeType":"int8","loaded":true}`

---

## 7. 实测耗时表（≥2 条音频，全部真实测得）

环境：small / cpu / int8，`vad_filter=True, beam_size=5, word_timestamps=False`；
「推理耗时」取服务端日志的 `推理=xx s`；「curl 总耗时」为 `curl -w %{time_total}` 端到端（含上传、解码、HTTP）；**RTF = 推理耗时 ÷ 音频时长**。

| # | 音频 | 类型 | 时长 | 格式 | 推理耗时 | curl 总耗时 | RTF | 输出片段 / 字数 |
|---|---|---|---|---|---|---|---|---|
| 1 | `tts_meeting_16k.wav` | TTS 合成中文 | 18.85 s | json | 3.12 s | 3.15 s | **0.17** | — / 75 字 |
| 2 | `tts_meeting_16k.wav` | TTS 合成中文 | 18.85 s | verbose_json | 3.14 s | 3.16 s | 0.17 | 4 段 / 75 字 |
| 3 | `human_speech_20s.wav` | 真实人声（观察者模式讲解） | 20.00 s | json | 2.70 s | 2.73 s | **0.14** | — / 69 字 |
| 4 | `human_speech_20s.wav` | 真实人声 | 20.00 s | verbose_json | 2.51 s | 2.54 s | 0.13 | 9 段 / 69 字 |
| 5 | `mic_speech_8s.wav` | 麦克风实录（底噪，无有效人声） | 7.98 s | verbose_json | 1.37 s | 1.38 s | 0.17 | 1 段 / 4 字（幻觉，见 §9） |
| 6 | `mic_meeting_14s.wav` | 麦克风实录（外放拾音，低信噪比） | 13.98 s | verbose_json | 4.91 s | 4.93 s | 0.35 | 5 段 / 9 字（`suspicious=true`） |
| 7 | `tts_meeting_16k.wav` | TTS 合成中文 | 18.85 s | text | 2.71 s | 2.75 s | 0.14 | — / 75 字 |
| 8 | `tts_meeting_16k.mp4` | AAC-in-MP4（直接传 mp4） | 18.88 s | json | 2.76 s | 2.78 s | 0.15 | — / 75 字，与 wav 结果逐字一致 |
| 9 | `human_speech_120s.wav` | 真实人声（长音频） | 120.00 s | verbose_json | 17.18 s | 17.22 s | **0.14** | 40 段 / 467 字 |

补充（最终版代码重启后复测一次，18:18）：`tts_meeting_16k.wav` 推理 3.67 s / curl 3.70 s / RTF 0.19。
同一段音频多次运行有 ±0.3s 抖动（CPU 负载），RTF 稳定在 0.13~0.19。

**换算给联调参考**：
- 1 分钟会议音频 ≈ 8~11 s 出稿；10 分钟会议 ≈ 85~115 s；30 分钟会议 ≈ 4~6 分钟（按 RTF 0.14~0.19 线性外推，未实测 30 分钟；CPU 线程未被其它程序抢占时可取下限）。
- 内存（`tasklist` / PowerShell 实测）：
  - 加载完成、刚处理完 1 条短音频：`python.exe 444,472 K ≈ 434 MB`（WorkingSet 434 MB，Peak 711 MB）
  - 处理完 120 s 长音频之后：`python.exe 449,796 K ≈ 439 MB`（WorkingSet 439.3 MB，**Peak WorkingSet 984.6 MB**，Private 3.1 GB 为 ctranslate2 的预留提交，非实际物理占用）
  - 结论：**稳态常驻约 440 MB 内存，峰值约 1 GB**，在 8GB 内存机器上也能跑。

---

## 8. GPU 尝试结论（RTX 4060 Laptop 8G）

实测过程与**真实报错**：

1. `ctranslate2.get_cuda_device_count()` → `1`，设备能被识别。
2. `WhisperModel(local_dir, device="cuda", compute_type="float16")` **加载成功，耗时 2.81 s** —— 因为 ctranslate2 是**延迟加载** cuBLAS/cuDNN 的，加载阶段不报错，容易误判为「GPU 可用」。
3. 首次 `transcribe()` 抛异常：

```
RuntimeError: Library cublas64_12.dll is not found or cannot be loaded
```

→ 本机**没有 CUDA 12 运行库**（cuBLAS / cuDNN），**不能用 GPU 跑 Whisper**。要在 GPU 上跑需另装 CUDA 12 Runtime + cuDNN 9 并把 DLL 加进 PATH，工期紧不做（且需重新验证 ctranslate2 4.9 与驱动 32.0.16.1771 的兼容性）。

**服务端已做的兜底（实测有效）**：`WHISPER_DEVICE=auto` 或 `cuda` 时，
- 加载阶段的失败（如无驱动）→ 捕获并回落 `cpu/int8`，打印真实原因；
- 加载成功但**推理阶段**才报 cublas/cudnn/CUDA 错误 → 捕获后自动重载 `cpu/int8` 并重试当前请求。
  实测（独立实例跑在 8791 端口，`WHISPER_DEVICE=auto`）：
  - 首个请求前 `/health`：`device:"cuda", computeType:"float16", loaded:true`
  - 首个请求：`http=200`，`total=7.22s`（含失败→重载 3.41s→重试 3.41s），返回的文本与 CPU 模式**逐字一致**
  - 请求后 `/health`：`device:"cpu", computeType:"int8", loaded:true`，并多出字段 `"cudaError":"RuntimeError: Library cublas64_12.dll is not found or cannot be loaded"`
  - 日志原文（`test_audio\results\server_log_cuda_fallback_8791.log`）：

```
[ERROR] 推理阶段 CUDA 不可用：RuntimeError: Library cublas64_12.dll is not found or cannot be loaded
[ERROR] 原因通常是缺少 CUDA 运行库（cublas64_12.dll / cudnn*.dll）...；自动回落到 CPU int8 重试一次
[INFO]  模型加载成功：device=cpu compute_type=int8 耗时=3.41s
[INFO]  已回落到 cpu/int8，重新转写……
[INFO]  转写完成：audio=18.85s 推理=3.41s 总耗时=7.19s RTF=0.18
```

**默认仍是 `WHISPER_DEVICE=cpu`**（不折腾 GPU，课堂演示零变量）。

---

## 9. 已知限制与治理

### 9.1 专有名词 / 同音字误识（small 模型，实测）

| 正确内容 | small 转写结果 | 说明 |
|---|---|---|
| 期末**实训** | 期末**时训** | 同音误识 |
| 会议**纪要** | 会议**技要** | 同音误识（本项目高频词！） |
| 完成**联调** | 完成**连条** | 同音误识 |
| 一句话**概括** | 一句话**盖后** | 真实人声，含糊 |
| 微信**公众号** | 微信**微信**里面的一个公众号 | 口语重复 |
| 公众号它就是一个 **subject** | **一个subject主题** | 中英混说，OK |
| Observer | `Observe观察者` / `Obser我观察者` / `stabject` | 中英混说时英文词不稳 |
| **红绿灯** | **彭绿灯** | 真实人声误识 |

- **风险**：会议纪要里的「纪要」被识别成「技要」会很难看。**对策（成本低）**：
  1. Java 侧做**领域词后处理纠正**（确定性替换表：`时训→实训`、`技要→纪要`、`连条→联调` 等，只对本项目高频词），比上大模型便宜、可控；
  2. 若允许再下载模型，`medium`/`large-v3` 精度更高（未测，需另下 1.5~3GB 并验证 RTF，工期紧未做）【以实测为准】；
  3. 纪要页面标注「由本地 Whisper small 自动转写，专有名词请人工校对」。

### 9.2 静音 / 低信噪比 → **复读机式幻觉**（重要，已实测复现）

即使开了 `vad_filter=True`，small 模型在底噪/远端拾音上仍会「硬编」出文本，且是典型复读：

| 音频 | 实测输出 | 原始返回里的 `suspicious` / `warning` |
|---|---|---|
| `mic_speech_8s.wav`（房间底噪，无有效人声） | `阿彌陀佛`（1 段 / 4 字） | `suspicious=false`（见下方说明，属「短文本幻觉」，长度不足 6 字，检测规则未覆盖） |
| `mic_meeting_14s.wav`（外放拾音，低信噪比） | `2 2 2 1 2`（5 段 / 9 字）| `suspicious=true`，`warning="9 segments dropped: timestamp beyond audio duration"`，`trimmedSegments=9`，`compressionRatio=0.6` |
| 同一条音频更早一次（未加治理时） | `要不要去那边我去那边OK OK OK OK…`（109 字、27 段，时间戳一直到 33s —— 而音频只有 13.98s） | 压缩比 2.14，触发 `possible repetition hallucination` 规则 |
| 另一次中间结果 | `謝謝謝謝謝謝謝謝謝謝`（10 字，压缩比 2.14）| 触发「同短文本重复」规则（`_is_repetition_loop`） |

**服务端已实现的治理（不改写文本，只标记 + 清理明显的越界幻觉）**：
1. **丢弃越界片段**：`start >= 音频时长` 的片段一定不可能来自这段音频（实测 14s 录音出现到 33s 的 OK 片段），直接丢弃并计入 `trimmedSegments`；
2. **压缩比规则**（沿 OpenAI Whisper 论文做法）：文本字节数 / zlib 压缩后字节数 ≥ 2.0 且长度 ≥ 40 字 → 疑似复读；
3. **短文本复读规则**：整段由同一个 ≤8 字单元重复 ≥3 次（`謝謝謝謝…`、`OK OK OK…`、`哈哈哈哈…`）→ 疑似复读；
4. 命中任一条：`suspicious=true`，`warning` 写明原因，**同时服务端日志打 `[WARNING] 转写结果可疑（疑似静音幻觉/复读）`**；`text` 原样返回（不偷偷篡改，保证可追溯）。

**Java 侧建议（待 backend-engineer 接入）**：
- 收 `verbose_json`，若 `suspicious=true` → 该会议**不要直接生成纪要**，界面提示「未识别到有效语音（或录音质量过低），请人工复核」并保留转写原文；
- FFmpeg 抽 16k wav 时可选加 `-af "silenceremove=start_periods=1:start_threshold=-45dB,volume=2dB"` 之类做轻量降噪/增益；或前端提示「请靠近麦克风发言」；
- 纯静音会议（整段 RMS 很低）其实可以直接判空、跳过转写（Java 侧用 `ffmpeg -af volumedetect` 或自己算 RMS 都行），省一次推理。

### 9.3 其它

- **输出标点为半角**：返回文本是 `大家好,今天...` 这种半角逗号、无空格拼接（faster-whisper 原始风格，中文直拼、英文词间补空格）。Java 存库/展示前若需要全角标点，自行做展示层替换；**不要**把标点差异当成转写错误。
- **`language_probability` 恒为 1.0**（指定 `language=zh` 时不做检测），不代表「识别可信度」，别拿它当置信度阈值。
- **`response_format` 只支持 `json` / `text` / `verbose_json`**，不支持 `srt` / `vtt`（返回 400）。要 srt 可在 Java 侧用 `segments` 自己拼。
- **并发**：推理是 `threading.Lock` 串行，多请求排队；无队列长度限制（教学场景一会议一请求够用）。不做流式（SSE）输出。
- **安全**：无鉴权（仅监听 127.0.0.1）；上传大小上限 1 GB；临时文件写 `%TEMP%\whisper_req_*`，请求结束 `finally` 里 `shutil.rmtree` 删除。
- **日志编码**：Java 用 `ProcessBuilder.redirectOutput/Error` 重定向时 stdout 不是 TTY，服务端强制 **UTF-8**（Java 读取时用 `StandardCharsets.UTF_8`）；直接在 cmd 控制台跑则保持控制台编码（中文 Windows 为 GBK），两种场景中文都不乱码。
- **CPU 线程**：默认 `WHISPER_CPU_THREADS=0`（ctranslate2 自选）。本机 32 逻辑核，若与 JavaFX/FFmpeg 抢核可设 `WHISPER_CPU_THREADS=8`（未实测调优）。

---

## 10. 本次踩坑记录（供复现与答辩「问题与解决」素材）

| # | 现象（真实报错/日志） | 原因 | 解决 |
|---|---|---|---|
| 1 | `pip install faster-whisper` 卡 15 分钟没下完 `onnxruntime-1.32.0`（16.7MB），下载 2MB/min 后停在 6MB 不动 | 阿里云镜像当时只有几十 KB/s | 杀掉 pip 进程，换**腾讯云镜像**一次装完（另测华为云也可）；`--timeout 120 --progress-bar off` |
| 2 | `--download-only` 报 `LocalEntryNotFoundError: Got: HfHubHTTPError: Server error '502 Bad Gateway' for url 'https://hf-mirror.com/api/models/Systran/faster-whisper-small/revision/main'` | hf-mirror 的 **API** 端点不稳定（curl 连测 1、2 次 502，第 3 次 307 正常）；而 `/resolve/main/<file>` 直链稳定 | 新增 `download_model_from_mirror.py` 直链下载到 `models\faster-whisper-small\`；服务端检测到本地目录即离线加载，不再联网 |
| 3 | 转写报 `TypeError: open() got an unexpected keyword argument 'metadata_errors'`（`faster_whisper\audio.py:46`） | PyAV 17+ 移除了 `metadata_errors` 参数，而 faster-whisper 1.2.1 还在传；pip 默认装到了 av 19.1.0。降级 av 14.4.0 又没有 cp313 的 win 轮子（源码编译失败） | 锁 **`av==16.1.0`**（实测既支持 `metadata_errors` 又有 cp313 win_amd64 轮子），已写进 `requirements.txt` 并注明原因 |
| 4 | `WHISPER_DEVICE=cuda` 加载模型成功，一调转写就 `RuntimeError: Library cublas64_12.dll is not found or cannot be loaded` | ctranslate2 的 CUDA 运行库是推理时才加载的 | 服务端加「推理阶段 CUDA 错误 → 自动回落 cpu/int8 并重试」；默认仍 cpu |
| 5 | `启动Whisper服务.bat` 双击/运行报 `'娉ㄦ剰锛氫笉浼氭敼鍔ㄧ郴缁燙...' 不是内部或外部命令` | .bat 存成 UTF-8 + `chcp 65001`，cmd 先用 GBK 解析导致字节错位 | 两个 .bat 改成 **GBK 编码**并去掉 `chcp`；Python 端按 `isatty()` 自适应：控制台沿用 GBK、重定向则强制 UTF-8 |
| 6 | 静音/底噪录音被识别成「阿彌陀佛」「謝謝謝謝」「2 2 2 1 2」 | Whisper 在低信噪比上的经典幻觉 | 见 §9.2：越界片段丢弃 + 压缩比/复读检测 → `suspicious` 标记 |
| 7 | 本机 SAPI 语音可用但 PowerShell 的 `Add-Type System.Speech` / `New-Object -ComObject` 被安全策略拦住，无法合成 TTS | 环境安全策略禁止 COM/编译型调用 | 用 `pip install comtypes` + `test_audio\gen_tts.py` 调 `SAPI.SpVoice`（语音：Microsoft Huihui Desktop - Chinese (Simplified)）合成测试音频 |

---

## 11. 复现步骤（从零到出稿）

```powershell
cd 01_工程源码\SmartMeeting\tools\whisper

# 1) 装依赖（腾讯云镜像，约 80MB；已存在 .venv 会自动跳过创建）
.\安装Whisper环境.bat
#    或手动：
#    .venv\Scripts\python.exe -m pip install -r requirements.txt -i https://mirrors.cloud.tencent.com/pypi/simple --timeout 120

# 2) 准备模型（如模型已在 models\faster-whisper-small 则秒过；否则先试官方路径，502 时用直链脚本）
.venv\Scripts\python.exe whisper_server.py --download-only
#    兜底：.venv\Scripts\python.exe download_model_from_mirror.py small

# 3) 启动服务（前台；Java 侧会以子进程方式自己拉起，不需要手动起）
.\启动Whisper服务.bat
#    或：.venv\Scripts\python.exe whisper_server.py

# 4) 另开一个终端验证
curl -s http://127.0.0.1:8790/health
curl -s -X POST http://127.0.0.1:8790/v1/audio/transcriptions ^
  -F "file=@test_audio\tts_meeting_16k.wav" -F "response_format=verbose_json"
```

实测原始证据归档在 `test_audio\results\`：
`tts_json.json`、`tts_verbose.json`、`tts_text.txt`、`tts_mp4_json.json`、`human20_json.json`、`human20_verbose.json`、`human120_verbose.json`、`mic8_verbose.json`、`mic14_verbose.json`、`server_log_cpu_8790.log`、`server_log_cuda_fallback_8791.log`、`download_model_mirror_full.log`、`pip_install_tencent.log`。
