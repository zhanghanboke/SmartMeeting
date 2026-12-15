# 主理人裁决：Phase 1 两份产出的冲突点与最终口径（权威，覆盖两文）

> 2026-12-15 · 高屋建（主理人）｜输入：`01_需求规格与场景定义.md`（PM）与 `02_系统架构设计.md`（架构师）
> 两份产出一致处直接采信；冲突或悬而未决处按本表裁决，**Phase 2 起以本表为准**。
> 本文件不改两份原文，任何与此不一致的表述一律作废。

## 裁决表

| # | 冲突/待定项 | PM 口径 | 架构师口径 | **裁决（最终）** |
|---|---|---|---|---|
| A1 | 会议号格式 | 9 位纯数字（100000000~999999999） | 8 位大写字母数字 | **9 位纯数字**，正则 `^[1-9]\d{8}$`，全库唯一。`FileUtil`/`IdGenerator` 的正则一并按此。 |
| A2 | 会议状态枚举 | WAITING/RUNNING/ENDED | SCHEDULED/ONGOING/ENDED/CANCELLED | **SCHEDULED / ONGOING / ENDED**（DB 字符串）。不实现 CANCELLED 状态与入口。UI 中文显示 待开始/进行中/已结束。 |
| A3 | 注册账号与字段 | 会员名称即登录账号（无独立 username）；user_type 固定 NORMAL；密码 8~20 含字母数字；联系方式 11 位手机号；会员名称 `^[A-Za-z][A-Za-z0-9_]{3,19}$` | 有独立 username 列 + RegisterRequest 带 userType | **按 PM**：无 `username` 列，登录账号=会员名称。注册页展示「用户类型（只读：普通用户）」「会员开始时间/结束时间（只读：—）」「创建时间（只读：当前时间自动）」并入库；`user_type` 存 `'NORMAL'/'VIP'`。 |
| A4 | 枚举存法 | 字符串（NORMAL/VIP、SCHEDULED…） | user_type tinyint 0/1 | **全部存字符串**（NORMAL/VIP、SCHEDULED/ONGOING/ENDED、HOST/PARTICIPANT、PENDING/DONE/FAILED、RECORDING/SAVED/FAILED、RECEIVED…），便于 SQL 截图直读。 |
| A5 | 数据目录与文件名 | `recordings/{no}_{ts}.mp4`、`minutes/{no}_{ts}_minutes.txt` | `meeting_{no}.mp4`、`minutes/meeting_{no}.txt`（§5.5 又写成 data/recordings） | **统一 `storage.root` 默认=工程根目录**；子目录 `recordings/`、`minutes/`、`logs/`、`tmp/`；文件 `recordings/meeting_{会议号}.mp4`、`minutes/meeting_{会议号}.txt`；DB 存相对路径 `recordings/meeting_{会议号}.mp4`。 |
| A6 | 套餐价格与支付字段 | 月 30.00 / 季 68.00 / 年 198.00；pay_method=ALIPAY_SIM/WECHAT_SIM；order_no=`SM`+yyyyMMddHHmmss+4 位随机（20 位） | 30/88/300；pay_method='MOCK'；orderNo=R+… | **按 PM**：价格 30.00 / 68.00 / 198.00；`pay_method` ∈ `ALIPAY_SIM`、`WECHAT_SIM`；订单号 `SM` + yyyyMMddHHmmss + 4 位随机数字（共 20 位），去重重试；`pay_status='PAID'`；订单表记 `before_end_time` `after_end_time` `after_start_time` `pay_time`。 |
| A7 | 会员有效期算法 | T=支付时间；未到期：end=原 end+D，start 不变；到期/首次：start=T，end=T+D；登录时到期回写 NORMAL | 同义（max(NOW, end)+D） | **按 PM 3.3**（与架构一致）。每次业务操作前动态判定 `user_type='VIP' AND member_end_time > NOW()`。 |
| A8 | 纪要查询口径 | 数据隔离（仅我主持/参加）；多词 AND；转义 `%_\`；超 30 字/超 5 词校验；空关键字提示 | 无数据隔离，三字段 OR，LIMIT 50 | **按 PM + 架构字段**：`MinutesService.search(userId, keyword)`；范围 `title/content/keywords`（参会人姓名可并入 keywords 或 EXISTS 查成员表，实现取一即可，报告写明）；AND；转义；`LIMIT 50`；排序 会议开始时间/创建时间 倒序。 |
| A9 | 纪要文本模板 | 9 行抬头+时间戳正文 | §6.3 模板（含关键词/转写模型/生成时间） | **按架构师 §6.3 模板**（会议标题/会议号/主持人/参会人/开始时间/结束时间/录制文件/转写模型/关键词/生成时间/分隔线/【转写全文】+ `[hh:mm:ss]` segments）。 |
| A10 | 纪要生成是否阻塞 & 状态 | minutes_status GENERATING/DONE/FAILED | PENDING/DONE/FAILED | **PENDING / DONE / FAILED**（架构枚举）；生成中 UI 显示"生成中…"（=PENDING 且任务进行中）。 |
| A11 | 会员能否管理/取消等 | 不设管理员，不取消会议 | 同 | 一致，采纳。`t_meeting_event` 保留（6 张表）。 |
| A12 | 普通用户权限 | 普通用户不能创建会议（引导充值），可加入会议 | 同（§12.10 待裁决） | **确认：仅有效会员可创建会议**（`MEMBER_REQUIRED`，UI 引导去充值）；普通用户可加入会议（仅本地预览自己的设备默认关闭，主持人默认全开发送）；重新生成纪要仅主持人。 |
| A13 | 录制归属与 START/END 流程 | host 端开始自动录制；结束停录落盘校验 | 同 | 采纳架构 §5.5；`MeetingService.end` 后 host 端触发 `MinutesService.generateAsync`。 |
| A14 | 摄像头/麦克风设备与降级 | 设备名从配置文件读取 | `DeviceDetector` 解析 dshow 列表，不硬编码；可 `media.camera.device` 覆盖 | 采纳架构：`DeviceDetector` 解析 + 配置可覆盖（`media.camera.device` / `media.mic.device`）。本机实测：`Integrated Camera` 当前输出黑帧（镜头盖/隐私），演示摄像头用 `OBS Virtual Camera` 或 `ToDesk Camera`；麦克风 `麦克风阵列 (2- Realtek(R) Audio)` 正常。写进运行说明。 |
| A15 | 启动时异常会议兜底 | 启动扫描 ONGOING → ENDED + abnormal_flag=1 + 校验文件 | 架构未展开 | 采纳 PM（做轻量版：`MeetingService.recoverAbnormalMeetings()` 启动调用，置 ENDED/abnormal_flag=1，存在且 >50KB 则 recording_status=SAVED 否则 FAILED）。 |
| A16 | 登录失败提示 | 账号不存在/密码错统一"账号或密码错误" | `AUTH_FAILED` | 采纳 PM 文案。 |
| A17 | Whisper 在 Java 侧配置键 | — | `whisper.provider/baseUrl/apiKey/model/language/autoStart/pythonExe/script/timeoutSeconds` | 采纳架构键名；另加 `whisper.modelsDir`（默认 `tools/whisper/models`）与 `ffprobe.path`（默认 `ffprobe`）。`media.camera.device` / `media.mic.device` 空=自动检测。 |
| A18 | 打包/交付 | — | — | 工程 finalName 产出可运行 fat 方式：Maven `javafx:run` 为主；同时 `mvn package` 产 `target/SmartMeeting-1.0.0.jar` + `lib/`（dependency-plugin copy-dependencies）便于 `java` 启动脚本。 |

## 给 Phase 2 成员的一句话

> 先读 `00_Phase0_需求纪要与约束.md` → 本文件 → 你的上游文档（PM 01 或架构 02）；三者冲突以本文件为准。不要修改他人拥有权的文件；发现契约有洞，写进 `05_过程文档/_待裁决清单.md` 并通知 team-lead。
