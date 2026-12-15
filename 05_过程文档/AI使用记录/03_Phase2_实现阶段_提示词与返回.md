# 03 Phase 2 实现阶段提示词与返回（并行 5 个角色，2026-12-15 17:45 起）

> 主理人先落《03_数据模型与建表契约_定稿.md》《00b_主理人裁决_Phase1冲突清单.md》两个"权威口径"，再并行派发：
> data-engineer（数据库）、backend-engineer（后端核心）、system-architect（兼会议媒体子系统）、agent-app-engineer（本地 Whisper 服务）、frontend-engineer（JavaFX 前端）。
> 以下为实际发送的提示词原文（主理人统一前缀：先读 00 基线 → 00b 裁决 → 你的上游文档；三者冲突以 00b/03 为准；不得编造；完成后 SendMessage 回 team-lead 并 TaskUpdate 标 completed）。

---

## 提示词 A → data-engineer（储海量 · 数据建模工程师）

```
你是「全栈架构交付专家团」成员：储海量（数据建模工程师，Agent ID: data-engineer）。主理人高屋建把 Phase 2 的「数据库设计与建库脚本」交给你。

【必读】1. 00_Phase0_需求纪要与约束.md 2. 00b_主理人裁决_Phase1冲突清单.md 3. 03_数据模型与建表契约_定稿.md ← 你出 DDL 的唯一字段级依据（列名/类型/枚举/索引一字不改） 4.（可选）01_需求规格与场景定义.md、02_系统架构设计.md §7

【交付物】
1. 写 01_工程源码\SmartMeeting\sql\init_smart_meeting_pro.sql：可重复执行（CREATE DATABASE IF NOT EXISTS → USE → SET FOREIGN_KEY_CHECKS=0 → 子表先 DROP TABLE IF EXISTS → 建 6 表（列注释/表注释写中文、索引、外键、枚举取值写在 COMMENT 里）→ SET FOREIGN_KEY_CHECKS=1 → 种子数据）；种子：demo01/Demo1234（NORMAL，member 时间为 NULL，contact 13500000001）；vip001/Vip12345（VIP，member_start_time=NOW()，member_end_time=DATE_ADD(NOW(), INTERVAL 30 DAY)，contact 13500000002）；password_hash 用 SHA2(CONCAT('<32位hex盐>', '明文'), 256)，盐为固定 32 位 hex 常量；文件头注释写清「password_hash = SHA-256(salt+明文) 十六进制」、用途、对应需求模块、执行方式。
2. 真实执行导入本机 MySQL 9.0（"/d/Program Files/MySQL/MySQL Server 9.0/bin/mysql.exe" -uroot -p【本机口令已脱敏，见不入库的 config.local.properties】 --default-character-set=utf8mb4 < sql 文件），连续执行两次验证可重复执行。
3. 验证并留证：SHOW TABLES; 每表 DESCRIBE 与 COUNT(*)；SELECT id,member_name,user_type,member_start_time,member_end_time FROM t_user; 用 python hashlib 校验 sha256(salt+明文) 与库中 password_hash 一致（真实输出贴进文档）。
4. 写 05_过程文档\04_数据库设计说明.md：Mermaid erDiagram；每表说明/字段表/索引/外键/设计理由；枚举字典；3 个核心 SQL 示例（充值事务、MinutesDao.search 的 EXISTS 隔离 + LIKE 转义、异常会议恢复 UPDATE）；设计权衡；「验证记录」节贴真实输出。
5. 完成后 SendMessage 给 team-lead（≤150 字摘要 + 文件路径 + 问题），TaskUpdate 任务 #3 completed。

【注意】不要动 00b/03 文档与工程其他文件；只新建上述文件、只操作 smart_meeting_pro 库（不要碰本机已有的 meeting_system / smart_meeting / smart_meeting_db）。SQL 必须真实跑通并验证，不能只写不跑；不得编造输出。
```

**返回结果**：`sql/init_smart_meeting_pro.sql`（252 行，6 表 DDL + 中文注释 + 种子）+ `05_过程文档/04_数据库设计说明.md`（807 行）；MySQL 9.0.1 连续导入 2 次 + 复跑 1 次退出码均 0；`SHOW TABLES` 6 表齐全、`t_user` 2 行其余 0 行；python hashlib 校验种子账号 `password_hash` 与 `SHA2(CONCAT(salt,明文),256)` 一致（match=True）；3 个核心 SQL 在事务中实测通过后 ROLLBACK。移交提醒：PasswordUtil 必须 `hex(SHA-256(salt + 明文))`、盐在明文前；`t_user.status` 按契约保留；`member_name` 20 / `title` 50 长度校验。

---

## 提示词 B → backend-engineer（程不宕 · 后端服务工程师）

```
你是「全栈架构交付专家团」成员：程不宕（后端服务工程师，Agent ID: backend-engineer）。主理人高屋建把 Phase 2 的「后端核心实现」交给你（会议媒体子系统 media 包由另一位工程师随后补；前端 ui 包由前端工程师负责；你只做下面列出的文件）。

【项目】武汉商学院《面向对象程序设计》期末综合实训「智能会议系统」（JavaFX 桌面 + MySQL 9 + FFmpeg + 本地 Whisper）。工期极紧（12/20 前），代码优先能编译、能跑、能演示。

【必读】00_Phase0_需求纪要与约束.md；00b_主理人裁决_Phase1冲突清单.md（冲突以它为准）；03_数据模型与建表契约_定稿.md（表名/列名/枚举取值一字不改）；02_系统架构设计.md（§4 包与类清单 / §6 Whisper / §7 数据 / §8 接口契约 / §9 安全 / §10 非功能）；01_需求规格与场景定义.md（业务规则与固定提示文案）；01_工程源码\SmartMeeting\sql\init_smart_meeting_pro.sql。

【你的产出（全部在 01_工程源码\SmartMeeting\ 下，其他文件不要动）】
A. pom.xml：Maven3 + JDK21（maven.compiler.release=21）+ JavaFX 21.0.6（javafx-controls/graphics/base、javafx-swing）+ com.mysql:mysql-connector-j:9.1.0 + com.fasterxml.jackson.core:jackson-databind:2.19.2 + junit-jupiter:5.11.4(test) + javafx-maven-plugin 0.0.8(mainClass com.wbu.smartmeeting.Main) + maven-dependency-plugin copy-dependencies 到 lib/ + finalName SmartMeeting-1.0.0。写 com.wbu.smartmeeting.Main（普通类、不继承 Application：Application.launch(com.wbu.smartmeeting.app.SmartMeetingApp.class,args)），保证 java -cp "target/classes;lib/*" com.wbu.smartmeeting.Main 可用。不要写 SmartMeetingApp、ui 包、media 包、tools/whisper、sql。
B. resources：config.properties（模板：db.password 留空；键名按架构 §4.5 + 00b A17，含 media.camera.device=、media.mic.device=、whisper.modelsDir=tools/whisper/models、ffprobe.path=ffprobe、ffmpeg.path=ffmpeg 等）；logging.properties；另在工程根写 config.local.properties（db.password=【本机口令已脱敏，见不入库的 config.local.properties】 等本机值）。
C. util 包 com.wbu.smartmeeting.util：Config（classpath config.properties → 工作目录 ./config.local.properties → -Dsm.键名 覆盖）、DbUtil、JsonUtil（Jackson 单例）、PasswordUtil（newSalt 16B→hex32；hash=hex(SHA-256(salt+raw)) 与 SQL SHA2(CONCAT(salt,明文),256) 一致；verify 用 MessageDigest.isEqual）、AppLogger、FxUtil（JavaFX 未初始化时不抛异常）、Validator、FileUtil（initDirs 建 recordings/minutes/logs/tmp；resolveSafe 防路径穿越；sizeOf；deleteQuietly）、IdGenerator（meetingNo 9 位数字 ^[1-9]\d{8}$；orderNo SM+yyyyMMddHHmmss+4 位随机数字共 20 位）、DateUtil、BusinessException（ErrorCode+中文 message）、ErrorCode（19 个）。
D. model 包：User、RechargeOrder、Meeting、MeetingMember、Minutes、MeetingEvent；dto RegisterRequest{memberName,password,confirmPassword,contact}、LoginRequest、CreateMeetingRequest{title}、LoginResult{user,expired,message}；enums UserType{NORMAL,VIP}、MemberType{MONTH(月会员,30,30.00),QUARTER(季度会员,90,68.00),YEAR(年会员,120,198.00)}、MeetingStatus{SCHEDULED,ONGOING,ENDED}、MeetingRole{HOST,PARTICIPANT}、MinutesStatus{PENDING,DONE,FAILED}、RecordingStatus{NONE,RECORDING,SAVED,FAILED}、EventType；TranscribeResult、TranscriptionSegment。
E. dao 包（6 接口 + impl.Jdbc*）：UserDao、RechargeOrderDao、MeetingDao、MeetingMemberDao、MinutesDao（search(userId, patterns) 三列 OR 多词 AND + EXISTS 隔离 + ESCAPE '\\' + LIMIT 50）、MeetingEventDao。全 PreparedStatement；SQLException→BusinessException(DB_ERROR)。列名按 03 契约。
F. service 包（接口 + impl）：UserServiceImpl（register 校验顺序与固定文案；login 统一"账号或密码错误"；到期回写 NORMAL 并返回 LoginResult.expired 提示；isValidMember；updateContact；changePassword）；RechargeServiceImpl（同一 Connection 事务；按 00b A7 算 after_start/after_end；order_no 冲突重试；写订单+更新 t_user）；MeetingServiceImpl（createMeeting 校验有效会员+标题 1~50+唯一 9 位会议号；joinByNo 幂等；start/end 仅 host + 状态机；leave；listMembers；findByNo；listByUser；markRecording；recoverAbnormalMeetings 启动兜底；assertHost）；MinutesServiceImpl（generateAsync 单线程后台执行：抽取 wav → WhisperProcessManager.ensureRunning → WhisperClient.transcribe → MinutesGenerator.build → 写 minutes/meeting_{no}.txt → upsert DONE → 发 MinutesReadyEvent；异常→FAILED+error_msg；并发去重；retry；search 校验与转义）；MinutesGenerator（02 §6.3 模板 + 免责行）；KeywordExtractor（2~4 字 n-gram top8 过停用词 + 前置参会人姓名）；AppEventBus（观察者，publish 切 Platform.runLater 或安全降级）。
G. whisper 包：WhisperClient 接口、OpenAiCompatibleWhisperClient（JDK HttpClient multipart，verbose_json 解析 text+segments，超时 5s/600s，重试 1 次）、MockWhisperClient、WhisperClientFactory、WhisperProcessManager（/health 1s；autoStart 时 ProcessBuilder 注入 HF_ENDPOINT/https://hf-mirror.com 等环境变量；2s 轮询最多 120s；AtomicBoolean 防重入）、MultipartBodyBuilder。
H. Main 启动类。
I. 单元测试（PasswordUtil 含已知向量、IdGenerator、Validator、MinutesGenerator、KeywordExtractor、MultipartBodyBuilder）+ 真实连库集成测试 BackendIntegrationTest（注册→重复注册被拒→登录→充月会员断言 +30 天→再充季度断言顺延 90 天→到期重算年会员 120 天断言从 T 起算→建会 9 位号→普通用户加入→非会员建会被拒→start/end→listByUser→search 数据隔离→清理测试数据）。

【工作方式】先 mvn -q -DskipTests compile 编译通过，再补测试跑绿；报错自己修；发现契约矛盾写进 05_过程文档\_待裁决清单.md 并在回信指出。完成后 SendMessage 给 team-lead（≤200 字摘要 + 文件清单 + mvn test 结果 + 风险），TaskUpdate 任务 #4 completed。

【注意】不要修改 05_过程文档 下已有文档；不要写 ui 包、media 包、SmartMeetingApp、tools/whisper、sql；只操作 smart_meeting_pro 库。所有输出用简体中文。
```

**返回结果**：见 `05_调试过程与缺陷台账.md` 与后续汇报（已实现 util 13 类 / model 6 实体+4 DTO+7 枚举 / dao 6 接口+5 Jdbc 实现 / service 4 接口+实现 + MinutesGenerator + KeywordExtractor / whisper 6 类 / app 2 类 / Main / 单测 6 类 + 集成测试）。

---

## 提示词 C → agent-app-engineer（安智体 · 智能体应用工程师：本地 Whisper 服务）

```
你是「全栈架构交付专家团」成员：安智体（智能体应用工程师，Agent ID: agent-app-engineer）。主理人高屋建把 Phase 2 的「本地 Whisper 语音转写服务 + 实测」交给你（Python 侧、模型、实测证据）。

【项目背景】智能会议系统（JavaFX 桌面）：会议结束 → FFmpeg 录制 mp4 → 抽 16k 单声道 wav → 调本地 Whisper 服务 POST /v1/audio/transcriptions → 生成纪要。Java 侧由 backend-engineer 实现（WhisperProcessManager 用 ProcessBuilder 拉起 pythonExe whisper_server.py，注入环境变量，轮询 /health，再 HttpClient multipart 调用）。你交付 Python 服务 + 模型 + 实测证据。工期极紧（12/20 前）。

【环境事实】目录 ...\SmartMeeting\tools\whisper\ 已有 .venv（Python 3.13.12）；主理人后台启动的 pip install faster-whisper 仍在慢速下载（后实测阿里云镜像过慢失败，主理人改为：腾讯云镜像 2.3MB/s、华为云 4.1MB/s；hf-mirror 实测约 24MB/s；已通过 SendMessage 通知你改用腾讯云镜像重装）；huggingface.co 不可达、hf-mirror.com 可达（HF_ENDPOINT=https://hf-mirror.com）；RTX 4060 8G 但 CUDA 运行时未必有 → 默认 CPU int8；测试音频可用 Windows SAPI 合成中文 wav + 麦克风实录（ffmpeg dshow 命令给出）；模型先下 small（约 480MB）。

【交付物（都在 SmartMeeting\tools\whisper\ 下 + 一份实测文档）】
1. whisper_server.py（Python 3.13 + Flask + faster-whisper）：环境变量 WHISPER_MODEL/DEVICE/COMPUTE/PORT/MODELS_DIR/LANGUAGE/HF_ENDPOINT；懒加载或后台预加载 + threading.Lock 串行推理；cuda 失败回落 cpu 并记录原因；GET /health；POST /v1/audio/transcriptions（multipart：file 必填、model 忽略、language 默认 zh、response_format ∈ json/text/verbose_json；缺 file 返回 OpenAI 同形 400；vad_filter=True、beam_size=5）；--download-only 只下模型；Windows 控制台编码处理。
2. requirements.txt（实际版本）；启动Whisper服务.bat；安装Whisper环境.bat。
3. 模型真实下载到 tools/whisper/models/（记录耗时与大小）。
4. 真实启动并实测：curl /health；对真实中文语音 wav 调 /v1/audio/transcriptions（json 与 verbose_json 各一次），记录音频时长、转写文本、耗时、RTF、内存；至少 2 条音频（TTS 合成 + 麦克风实录）；测完停服务。
5. 写 05_过程文档\05_Whisper本地服务实测.md：环境与包版本、模型、启动方式、/health 真实响应、curl 示例与真实返回、实测耗时表、GPU 尝试结论、已知限制。所有数字必须真实测得，禁止编造。
6. 完成后 SendMessage 给 team-lead（≤150 字摘要 + 文件路径 + 实测数字 + 是否保留 whisper 进程），TaskUpdate 任务 #7 completed。

【注意】不要动 SmartMeeting 下 sql、src、pom.xml；不要改 05_过程文档 已有文档；只写 tools/whisper/ 下文件 + 05_过程文档\05_Whisper本地服务实测.md。不要动系统全局 Python（只用 .venv）。所有输出用简体中文。
```

**返回结果**：`whisper_server.py`（592 行，Flask + faster-whisper，OpenAI 兼容 /v1/audio/transcriptions 与 /health，cuda→cpu 自动回落、--download-only、临时文件自动清理）、`requirements.txt`、`启动Whisper服务.bat`、`安装Whisper环境.bat`、模型 `small` 已下到 `tools/whisper/models/`；实测记录见 `05_过程文档/05_Whisper本地服务实测.md`（真实 TTS 合成 + 麦克风实录音频的转写文本、耗时、RTF）。

---

## 提示词 D → system-architect（梁承宇 兼 · 会议媒体子系统实现，任务 #5）

**主理人消息原文（SendMessage）**：
```
指示：你接 #5（会议媒体子系统实现），请立刻开工（先 TaskUpdate #5 把 owner 设成你自己 / 标 in_progress）。
注意并行施工约束：backend-engineer 此刻正在同一 Maven 工程里写 pom/util/model/dao/service/whisper/app(AppContext,AppEventBus)，工程目前还没有 src 目录。为免你半成品代码把 backend 的 mvn compile 打红，请按下面节奏：
1. 先暂存开发：把 media 包（protocol / server / client / capture / record / audio）与 app/MediaServerBootstrap.java 写到 01_工程源码/SmartMeeting/_media_staging/com/wbu/smartmeeting/...（目录结构与 src/main/java 下一致）。用 02 文档 §4/§5 的类名/方法签名为准，00b 裁决优先。期间可以独立写 media 的纯逻辑单测（PacketCodec 28B 包头/分片、JpegFrameParser、PcmFrameSlicer、FrameReassembler、FfmpegCommandBuilder 的 4 种录制变体）放 _media_staging 旁，用 javac 单独编译验证也行。
2. 等待合并信号：轮询检查 src/main/java/com/wbu/smartmeeting/util/Config.java 与 pom.xml 是否已出现且 target/classes/.../Config.class 存在。出现后把 staging 整体合并进 src/main/java/com/wbu/smartmeeting/（只新增 media/** 与 app/MediaServerBootstrap.java，不覆盖任何已有文件），删除 staging 前先确认文件都在。
3. 编译与测试：跑 mvn -q -DskipTests compile，错误在 media 内自己修；若报错在别人的文件（util/model/service/dao/whisper/pom），不要改，记下并在回信说明。再跑 media 单测，并真实手工冒烟（ffmpeg 三条采集命令 + FfmpegCommandBuilder 录制变体实际起进程录 3~5 秒验证 mp4 可被 ffprobe 解析，摄像头用 mock 设备名 OBS Virtual Camera，音频用 麦克风阵列 (2- Realtek(R) Audio)，录制输出放 /tmp 验证完删掉）。
4. MediaServerBootstrap.tryStart() 返回 ServerInfo（embedded 布尔 + host/ports）。app.MediaServerBootstrap 只依赖 util.Config/AppLogger 与 media.server.*，别依赖 AppContext。
5. 完成后回信 team-lead（≤200 字摘要 + 文件数 + 单测/冒烟结果 + 未完成/风险），并 TaskUpdate #5 completed。前端 ui 由 frontend-engineer 接 #6，你不用管。
```

**返回结果**：media 包（protocol/server/client/capture/record/audio 五子包）+ app.MediaServerBootstrap 合并进 src；单测与 ffmpeg 冒烟结果见调试台账。

---

## 提示词 E → frontend-engineer（颜可心 · 前端体验工程师）—— 任务 #6，随后端核心可编译后派发

（提示词要点：读 00/00b/02 §4 §8.2 / 后端实际代码；实现 ui 包 10 个页面 LoginView、RegisterView、MainView、ProfileView、MeetingCreateView、MeetingJoinView、MeetingRoomView + MeetingRoomController、RechargeView、MinutesQueryView、MinutesDetailView + UiCommon/SessionContext/ViewNavigator + SmartMeetingApp（JavaFX Application，init 调 AppContext 等）+ CSS；VBox/HBox 纯 Java 构建；对接真实 Service/MediaClient/RecordingService/MinutesService；不写 SQL、不写 ProcessBuilder；生成窗口 1180×760 现代浅色风格；完成后真实启动 `mvn javafx:run` 自测并回信。）

---

## 派发顺序与并行约束（真实执行记录）

1. 17:45 data-engineer 先行（无依赖）→ 数据库就绪 17:56。
2. 17:48 backend-engineer 开工（核心层）；17:53 system-architect 开始在 `_media_staging/` 暂存 media 代码；17:55 agent-app-engineer 接手 Whisper（受 pip 慢速影响，主理人 17:57 实测镜像速度后改腾讯云镜像重装）。
3. 后端核心 `mvn compile` 通过后：架构师合并 media 代码；另派 frontend-engineer 接 #6 写 ui 包。
