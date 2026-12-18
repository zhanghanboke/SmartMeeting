# 武商院智会（WBU Meet）· 智能会议系统 · SmartMeeting

> 应用显示品牌：**武商院智会（WBU Meet · 智能会议系统）**，应用图标为**武汉商学院校徽**（`src/main/resources/ui/wbu_logo.png`，取自任务书封面）；工程名 / Maven artifactId / Java 包名 / 启动类保持 `SmartMeeting`，所有脚本与命令不变。
> 界面主题：**淡蓝色 v3**（晴空淡蓝渐变 + 白色卡片 + 天蓝→蔚蓝渐变主色 + 淡蓝侧栏/登录极光；`ui/smartmeeting.css` v3 · `ui/Icons.java` · `ui/Brand.java`）。
> 账号：种子 `demo01/Demo1234`(普通)、`vip001/Vip12345`(VIP)；成员：张涵 `zhanghan01/Abc123456`(VIP)、秦永双 `qinyongshuang/Qys123456`(普通)、滕轩 `tengxuan/Teng1234`(普通)。
> 交付物索引：实验报告终稿（`02_报告/`，74 图/9 表）· 答辩 PPT（`02_答辩PPT/`）· 小组周例会记录（`05_过程文档/10_小组周例会会议记录.docx`）· 需求核对与迭代说明（`05_过程文档/09_需求核对与迭代说明.md`）· 提交包 zip（`06_提交包/`）。
> 联机演示：同一台电脑再启动一次即自动成为客户端（端口占用降级）；宿舍三台电脑联机见 `05_过程文档/11_局域网多机联机说明.md`（主机放行 3306/9527/9528 + 执行 `sql/lan_guest_user.sql`，舍友用 `06_提交包/可选_局域网联机/SmartMeeting_局域网客户端_给舍友.zip` 改 `<主机IP>`）。本端自预览 `media.localPreview=true`：主持人也能看到自己共享的屏幕/摄像头画面。
> 特色功能：现代化**模拟收银台**（选支付方式+15 分钟倒计时 → 支付处理中 3 步进度 → 成功回执/失败重试/取消不落单，`ui/CashierDialog.java`）；会议室**本机设备选择**（摄像头/麦克风下拉 + 刷新，采集时可热切换）与**手动开关胶囊**（摄像头/麦克风主持人与参会者均可开/关）；**会议倒计时**动态效果（`meeting.countdown.seconds=3600`）；**语音文件持久化**（`recordings/meeting_{会议号}.wav` 与 MP4 同目录保留）。


> 武汉商学院　《面向对象程序设计》期末综合实训　2026—2027 学年第 1 学期
> 小组：秦永双（240591021，角色A · 组长/系统分析与研发）· 张涵（240591023，角色B · 系统实践/技术核心）· 滕轩（240591024，角色C · 测试工程师）
> 指导教师：杨成　专业班级：24 软件工程（1）班

一个**纯桌面端**（JavaFX 21）的智能会议系统：注册 / 登录 / 会员充值 / 创建与加入会议 / 屏幕共享与音视频互通 / 自动录制 / 会议纪要自动生成（本地 Whisper 语音转写）/ 纪要关键字查询，六大模块一条闭环。

- 会议媒体全部由 **FFmpeg 子进程采集 + 自研 TCP/UDP 协议转发**，不依赖任何云会议服务；
- 会议结束自动生成 `recordings/meeting_{会议号}.mp4`，随后由 **本地 faster-whisper** 离线转写成 `minutes/meeting_{会议号}.txt` 并落库；
- 学会一个**单机双击即可演示**的完整闭环：一台电脑开两个实例，一个当主持人、一个当参会者。

---

## 1. 项目简介与六大模块

| # | 需求模块 | 任务书要求（要点） | 本系统实现 | 主要落点 |
|---|---|---|---|---|
| 1 | 会议注册模块 | 会员名称、联系方式、用户类型、会员开始/结束时间、创建时间提交到数据库 | 注册页录入 → 校验（账号 `^[A-Za-z][A-Za-z0-9_]{3,19}$`、手机号 11 位）→ 随机盐 + SHA-256 → 写 `t_user` | `ui/RegisterView`、`service/impl/UserServiceImpl`、`t_user` |
| 2 | 登录模块 | 输入正确账号密码后进入后端会议系统主界面 | 登录页 → 取盐重算摘要、常量时间比对 → 写 `last_login_time` → 进主界面；底部状态条显示数据库/媒体服务/Whisper 状态 | `ui/LoginView`、`service/impl/UserServiceImpl`、`t_user.last_login_time` |
| 3 | 会议模块 | 用 FFmpeg 实现音频、视频、屏幕共享；会议开始后录屏录音，结束后自动保存视频文件 | 创建（9 位会议号）/ 加入 → 会议室页：主持人「开始会议」→ 三路 FFmpeg 采集（gdigrab 屏幕 / dshow 摄像头 / dshow 麦克风）→ UDP 分片转发给参会者 → 录制线程写 mp4；「结束会议」收尾落盘 | `ui/MeetingRoomView + MeetingRoomController`、`media/**`、`t_meeting`、`t_meeting_member`、`t_meeting_event` |
| 4 | 会议用户会员功能 | 普通用户可充值会员：月 30 天、季度 90 天、年 120 天（原文如此）；不必接入真实支付 | 会员充值页选套餐 → 模拟支付（不接支付宝/微信）→ 同事务写 `t_recharge_order` + 续期 `t_user.member_end_time`；未开会员不能创建会议 | `ui/RechargeView`、`service/impl/RechargeServiceImpl`、`t_recharge_order` |
| 5 | 会议纪要模块 | 会议结束后用 Whisper 把音视频解析为纪要文本并持久化 | 结束后异步触发：FFmpeg 抽 16k 单声道 wav → 调本地 Whisper（OpenAI 风格接口）→ 组装纪要 + 关键词 → 写 `minutes/meeting_{会议号}.txt` + `t_minutes`；失败可重试 | `service/impl/MinutesServiceImpl / MinutesGenerator / KeywordExtractor`、`whisper/**`、`tools/whisper/whisper_server.py`、`t_minutes` |
| 6 | 会议纪要查询 | 支持按会议中的关键字查询纪要文本 | 纪要查询页**进入即默认列出最近 20 条本人可查看的纪要**（DONE，时间倒序；清空/新纪要生成完成自动刷新），输入关键字（空格分词，AND 匹配 title/content/keywords）→ 列表 → 详情页全文；数据隔离：只查得到本人主持或参加的会议 | `ui/MinutesQueryView / MinutesDetailView`、`service/impl/MinutesServiceImpl`（`search` / `listRecent`）、`t_minutes` |

**工程亮点（答辩时可讲）**

1. **内嵌媒体服务**：首个启动的进程自动在 9527/9528 当「宿主」，后来的进程端口冲突自动降级为客户端——不用单独启服务器，也能单机双实例演示。
2. **本地 Whisper**：`whisper_server.py` 用 faster-whisper 在 CPU int8 上离线转写，接口对齐 OpenAI `/v1/audio/transcriptions`，`whisper.baseUrl/apiKey/model` 一改即可切云端，音频不出本机。
3. **失败只降级不回滚**：摄像头/麦克风被占用、Whisper 没起、录制进程被杀，都有明确降级路径与日志，会议与其他模块照常可用。
4. **面向对象落位清楚**：`model`（实体/枚举/DTO）· `dao`（一表一接口一实现）· `service`（接口 + Impl）· `media`（策略式采集 `MediaCapture`）· 手工 DI 装配（`AppContext`）+ 观察者事件总线（`AppEventBus`）。

---

## 2. 技术栈

| 层次 | 技术选型 | 版本 | 用途 |
|---|---|---|---|
| 语言 / 运行时 | Java（Temurin JDK） | **21**（LTS，21.0.12） | 语言、`record`、`HttpClient`、虚拟线程未用 |
| 构建 | Apache Maven | 3.10.3（3.9+ 均可） | 依赖管理、编译、单测、打包、`javafx:run` |
| 界面 | JavaFX（OpenJFX） | **21.0.6**（controls / graphics / base / swing） | 全部页面纯 Java 构建 + CSS 主题 `ui/smartmeeting.css` |
| 数据库 | MySQL | **9.0.1**，库 `smart_meeting_pro`，utf8mb4 | 6 张表（见 `05_过程文档/04_数据库设计说明.md`） |
| JDBC 驱动 | mysql-connector-j | 9.1.0 | 预编译语句，无 SQL 拼接 |
| JSON | Jackson databind | 2.19.2 | 信令 NDJSON、Whisper 响应解析 |
| 单元测试 | JUnit Jupiter | 5.11.4 | `mvn test`（16 个测试类，见 §10） |
| 媒体采集/录制 | **FFmpeg / FFprobe** | 7.1.1（essentials build） | gdigrab 抓屏、dshow 抓摄像头/麦克风、libx264 录 mp4、抽 wav |
| 语音转写 | faster-whisper（CTranslate2） | 1.2.1（模型 `small`，CPU int8） | 会议录音 → 中文文本 |
| 转写服务壳 | Python + Flask | Python 3.13.14 / Flask 3.1.3 / PyAV 16.1.0 | `tools/whisper/whisper_server.py`，OpenAI 兼容 HTTP 接口 |
| 日志 | `java.util.logging` + 自写 `RollingFileHandler` | — | `logs/smartmeeting.log`（5MB × 3 滚动）、`logs/whisper_proc.log` |
| 版本管理 | Git + GitHub | — | 本地仓库 + 公开仓库 `zhanghanboke/SmartMeeting` |

> 依赖清单以 `01_工程源码/SmartMeeting/pom.xml` 为准；`requirements.txt` 里锁了 `av==16.1.0`（faster-whisper 1.2.1 与 PyAV 17+ 不兼容，实测注释已写在文件里）。

---

## 3. 系统架构

### 3.1 分层与调用方向

```
┌─────────────────────────────────────────────────────────────────────────────┐
│ ui 表现层（JavaFX，纯 Java 构建，无 FXML）                                    │
│  LoginView  RegisterView  MainView  ProfileView                             │
│  MeetingCreateView  MeetingJoinView  MeetingRoomView(+Controller)           │
│  MyMeetingsView  RechargeView  MinutesQueryView  MinutesDetailView           │
│  UiCommon  ViewNavigator  SessionContext  PasswordInput  PageView            │
└───────────────┬─────────────────────────────────────────────────────────────┘
                │ 只调 service / media 客户端接口，不直接 new Dao
┌───────────────▼───────────────────────┐   ┌─────────────────────────────────┐
│ app 装配层                             │   │ media 媒体子系统                 │
│  SmartMeetingApp（JavaFX 入口）        │   │  服务端：MeetingMediaServer      │
│  AppContext（手工 DI 单例）            │   │   TCP 9527 信令 / UDP 9528 媒体  │
│  AppEventBus（观察者）                 │   │  客户端：MediaClient             │
│  MediaServerBootstrap（端口抢占降级）  │   │  采集：ScreenCamera/…Capture     │
└───────────────┬───────────────────────┘   │  录制：RecordingService          │
                │                            │  播放：AudioPlayer               │
┌───────────────▼───────────────────────┐   └─────────────────────────────────┘
│ service 业务层（接口 + Impl）           │   ┌─────────────────────────────────┐
│  UserService  RechargeService          │   │ whisper 子系统                   │
│  MeetingService（状态机/权限/兜底）    │──▶│  WhisperProcessManager（懒拉起）  │
│  MinutesService（编排）/ MinutesGenerator│  │  OpenAiCompatibleWhisperClient   │
│  KeywordExtractor                      │   │  MockWhisperClient（测试用）      │
└───────────────┬───────────────────────┘   └─────────────────────────────────┘
┌───────────────▼───────────────────────┐   ┌─────────────────────────────────┐
│ dao 数据访问层（一表一接口 + Jdbc*Dao） │   │ util 基础设施                    │
│  UserDao RechargeOrderDao MeetingDao   │   │  Config DbUtil JsonUtil          │
│  MeetingMemberDao MinutesDao           │   │  PasswordUtil AppLogger FxUtil   │
│  MeetingEventDao                       │   │  Validator FileUtil IdGenerator  │
└───────────────┬───────────────────────┘   │  DateUtil ErrorCode BusinessEx   │
                ▼                            └─────────────────────────────────┘
   MySQL 9（smart_meeting_pro）   FFmpeg 子进程   Python Whisper 8790   本地文件（recordings/ minutes/ logs/ tmp/）
```

### 3.2 运行结构（部署视图）

- **每个客户端是一个完整 JVM 进程**：界面 + 媒体内核 +（可选）内嵌媒体服务端。
- 启动顺序：`SmartMeetingApp.init()` → `Config` → `AppLogger` → `AppContext.init()`（建 Dao/Service、`DbUtil.ping()`）→ `MediaServerBootstrap.tryStart()`（试绑 9527/9528，成功=宿主，`BindException`=纯客户端）→ `recoverAbnormalMeetings()`（把遗留 `ONGOING` 会议置 `ENDED`、`abnormal_flag=1`）→ `DeviceDetector.ffmpegAvailable()` → 登录页。
- **Whisper 不在启动时拉起**：第一次「生成纪要」才 `ensureRunning()`（`/health` 1s 探测 → 不通且 `whisper.autoStart=true` 才用 `ProcessBuilder` 起本地进程，2s 轮询最多 120s）。
- **媒体服务端不碰数据库**，只维护内存态房间/成员；数据库只有一个写入口径：各客户端直连 MySQL。

| 端口 | 协议 | 用途 | 冲突时行为 |
|---|---|---|---|
| 3306 | MySQL 协议 | 数据库 | 启动日志告警，登录页显示「数据库：未连接」 |
| 9527 | TCP（NDJSON 信令） | AUTH / CREATE / JOIN / LEAVE / START / END / HEARTBEAT / 设备开关 | 被占用则本进程降级纯客户端，连 `media.server.host` |
| 9528 | UDP（二进制分片） | JPEG 视频帧 / PCM 音频帧转发 | 与 9527 同生命周期 |
| 8790 | HTTP | 本地 Whisper（`/health`、`/v1/audio/transcriptions`） | 不通则按配置懒拉起；被占用说明服务已在跑 |

### 3.3 仓库目录结构

```
08_期末实训_智能会议系统/                     ← Git 仓库根（GitHub: zhanghanboke/SmartMeeting）
├─ README.md                                 本文件：环境、快速开始、演示流程、FAQ
├─ .gitignore                                构建产物 / 本机配置 / 大二进制 / 运行数据 一律不入库
├─ 运行脚本/                                 双击即用的三个 .bat（GBK 编码，中文 Windows 直接显示）
│  ├─ 01_初始化数据库.bat                    找 mysql.exe → 取口令 → 导入建库脚本 → 回显校验
│  ├─ 02_启动SmartMeeting.bat                缺产物先 mvn 构建，再 java -cp 启动
│  └─ 03_启动Whisper服务.bat                 用 .venv 里 python 起本地 Whisper（默认 8790）
├─ 01_工程源码/SmartMeeting/                 Maven 工程
│  ├─ pom.xml                                JDK 21 / JavaFX 21.0.6 / mysql-connector-j 9.1.0 / jackson / junit
│  ├─ src/main/java/com/wbu/smartmeeting/
│  │  ├─ Main.java                           进程入口（反射转调 SmartMeetingApp）
│  │  ├─ app/                                SmartMeetingApp AppContext AppEventBus MediaServerBootstrap
│  │  ├─ model/                              实体 / dto / enums（含 TranscribeResult 等）
│  │  ├─ dao/ + dao/impl/                    6 个 Dao 接口 + Jdbc 实现
│  │  ├─ service/ + service/impl/            4 个 Service + 生成器 + 关键词抽取
│  │  ├─ media/                              protocol / server / client / capture / record / audio
│  │  ├─ whisper/                            WhisperClient 家族 + WhisperProcessManager
│  │  ├─ event/                              MeetingChangedEvent MinutesReadyEvent MinutesFailedEvent
│  │  ├─ ui/                                 11 个页面 + 控制器 + UiCommon/ViewNavigator/…
│  │  └─ util/                               Config DbUtil AppLogger FxUtil PasswordUtil …
│  ├─ src/main/resources/                    config.properties（模板） logging.properties ui/smartmeeting.css
│  ├─ src/test/java/…                        16 个测试类（单测 + BackendIntegrationTest）
│  ├─ sql/init_smart_meeting_pro.sql         可重复执行的建库脚本（6 表 + 2 个演示账号）
│  ├─ config.local.properties                【本机，不入库】真实 db.password 等
│  ├─ tools/ffmpeg/                          【不入库】ffmpeg.exe ffprobe.exe（7.1.1，约 167MB）
│  ├─ tools/whisper/                         转写服务：whisper_server.py requirements.txt
│  │                                         ｜ 启动Whisper服务.bat 安装Whisper环境.bat download_model_from_mirror.py
│  │                                         ｜ .venv/【不入库】 models/faster-whisper-small/【不入库】 test_audio/
│  ├─ lib/                                   【不入库，mvn package 生成】运行期依赖 13 个 jar（javafx-*-win 等）
│  ├─ target/                                【不入库】classes/、SmartMeeting-1.0.0.jar
│  └─ recordings/ minutes/ logs/ tmp/        【不入库，运行时生成】录制 mp4 / 纪要 txt / 日志 / 临时 wav
├─ 02_报告/                                  期末实训报告 docx + 底稿 + 生成脚本
├─ 03_截图与图稿/                            模型图（结构图/用例图/类图/时序图）+ 进度与提交痕迹截图
├─ 04_老师材料/                              任务书原件 docx
├─ 05_过程文档/                              需求规格、架构设计、数据库设计、运行说明、AI 使用记录与调试台账
└─ 06_提交包/                                打包脚本 + 生成的提交 zip
```

> 标【不入库】的目录/文件都在 `.gitignore` 里：仓库只放源码与文档，大二进制（FFmpeg 副本、Whisper 模型、`.venv`）与运行数据按本文 §5 在本机准备。

---

## 4. 环境要求

| 项 | 要求 | 本机实测（2026-12-15） | 说明 |
|---|---|---|---|
| 操作系统 | Windows 10 / 11 x64 | Windows 11 x64 | 采集依赖 Windows 的 `gdigrab` / `dshow`，其他系统需自行改采集参数 |
| JDK | 21（`java -version` 为 21 即 可） | Temurin 21.0.12 | `mvn` 编译用 `<release>21</release>` |
| Maven | 3.9+ | 3.10.3 | 需能离线跑 `-o`（依赖已在本地仓库） |
| MySQL | 9.0（8.x 亦可），3306 在跑 | MySQL Server 9.0.1 | 账号 `root`；口令见 §5.2 |
| FFmpeg | 7.1.1（`ffmpeg.exe` + `ffprobe.exe`） | 7.1.1-essentials_build | 交付副本在 `tools/ffmpeg/`；配置项 `ffmpeg.path` / `ffprobe.path` |
| Python | 3.13（3.11~3.13 均可） | 3.13.14 | 仅用于跑 `whisper_server.py`；依赖装在 `tools/whisper/.venv` |
| Whisper 模型 | faster-whisper `small`（CTranslate2，约 464 MB） | 已下载到 `tools/whisper/models/faster-whisper-small/` | 不入库，新机按 §5.4 下载 |
| 摄像头 / 麦克风 | 可选 | Integrated Camera + 麦克风阵列 | 没有设备时界面降级为占位图，屏幕共享/录制/纪要不受影响（无麦克风则录不到人声） |
| 磁盘 | ≥ 1.5 GB 可用（模型 464MB + venv 319MB + ffmpeg 167MB + lib 16MB） | — | `target`/`lib` 可随时删掉重建 |
| 屏幕分辨率 | ≥ 1366×768 | — | 会议室页为三栏布局，建议 1920×1080 |

> 演示机没有摄像头/麦克风也能完整演示：注册 → 登录 → 充值 → 创建/加入 → 开始会议（屏幕共享 + 录制）→ 结束 → 纪要（若录到了麦克风声音）。

---

## 5. 快速开始

> 以下命令的当前目录都是 `01_工程源码/SmartMeeting`（Maven 工程根）。路径可用反斜杠或正斜杠。
> **懒人路线**：直接双击 `运行脚本/` 下的 01 → 03 → 02 三个 bat，等价于下面的 ①③④ 步。

### 5.1 ① 建库（可以反复执行）

方式 A（命令行，Git Bash / cmd / PowerShell 均可）：

```bash
# 在仓库根执行；-p 后回车再输入 root 口令（推荐，口令不进命令历史）
mysql -uroot -p < 01_工程源码/SmartMeeting/sql/init_smart_meeting_pro.sql
```

方式 B（双击脚本）：`运行脚本/01_初始化数据库.bat`
> 脚本自动找 `D:\Program Files\MySQL\MySQL Server 9.0\bin\mysql.exe`（找不到就试 PATH 里的 `mysql`），
> 口令优先读 `config.local.properties` 的 `db.password`，读不到会提示输入；导入后自动 `SHOW TABLES` + 打印两个演示账号，便于确认。

- 建库脚本内部是 `CREATE DATABASE IF NOT EXISTS` → `DROP TABLE IF EXISTS`（子表先删）→ 建 6 张表 → 恢复外键 → 写种子，**可重复执行**（重复执行 = 清空业务数据重建演示数据）。
- 期望看到 6 张表：`t_meeting` `t_meeting_event` `t_meeting_member` `t_minutes` `t_recharge_order` `t_user`。

### 5.2 ② 确认数据库口令（`config.local.properties`）

`src/main/resources/config.properties` 是**入库模板**（`db.password=` 留空）。本机真实值写在工程根的 **`config.local.properties`**（不入 Git）：

```properties
# 01_工程源码/SmartMeeting/config.local.properties
db.password=你的 MySQL root 口令
```

- 加载顺序：`classpath:config.properties` → `./config.local.properties` → `-Dsm.键名`（后者覆盖前者）。**只写差异项即可**。
- 本机演示环境的口令记录在 `config.local.properties` 里（随本机保留、不进仓库，也不进提交 zip；换个机器请填自己的 root 口令）。
- 没建这个文件也能启动：登录页底部会显示「数据库：未连接」，建好该文件后重开程序即可。

### 5.3 ③ 构建与启动

```bash
cd 01_工程源码/SmartMeeting

# 构建（离线）：编译 + 打 jar + 把运行期依赖复制到工程根 lib/
mvn -o -DskipTests package

# 启动方式一（脚本/命令行常用）：classpath 用相对路径，工作目录必须是 Maven 工程根
java -cp "target/classes;lib/*" com.wbu.smartmeeting.Main

# 启动方式二（Maven 插件，module-path 自带 JavaFX）：
mvn -o javafx:run            # 工作目录同样必须是 Maven 工程根
```

- 产物：`target/SmartMeeting-1.0.0.jar`（Manifest 已写 `Main-Class: com.wbu.smartmeeting.Main`）、`target/classes/`、`lib/`（13 个 jar）。
- **工作目录必须是 `01_工程源码/SmartMeeting`**：`config.local.properties`、`tools/whisper/...`、`recordings/ minutes/ logs/ tmp/` 都是相对工程根（`storage.root=.`）解析的。换目录启动会出现「数据库未连接 / 找不到 Whisper 脚本」等现象。
- 也可以直接双击 `运行脚本/02_启动SmartMeeting.bat`：它会 `cd /d` 到工程根，缺 `target\classes` 或 `lib` 时先 `mvn -o -q -DskipTests package` 再启动。
- 启动成功的样子：日志 `logs/smartmeeting.log` 出现「启动装配完成：数据库=已连接，媒体服务=本机宿主（TCP 9527 / UDP 9528），异常会议兜底=0 场，ffmpeg=可用，启动耗时=xxxxms」，界面进登录页，底部状态条三项全绿。

### 5.4 ④ Whisper 语音转写服务

**首次（只做一次，需联网，约 10 分钟）**——双击 `01_工程源码/SmartMeeting/tools/whisper/安装Whisper环境.bat`，它做三件事：

1. 在 `tools/whisper/.venv` 创建 Python 虚拟环境（不动系统 Python）；
2. `pip install -r requirements.txt`（faster-whisper 1.2.1 / flask 3.1.3 / av 16.1.0 …）；
3. `whisper_server.py --download-only` 下载 `small` 模型到 `tools/whisper/models/faster-whisper-small/`（走 `HF_ENDPOINT=https://hf-mirror.com`）。

**之后每次演示**，两种起法都行（**不要同时用**，会端口占用）：

| 起法 | 怎么做 | 适用 |
|---|---|---|
| 手动（推荐，状态可见） | 双击 `运行脚本/03_启动Whisper服务.bat`（等价于 `tools/whisper/启动Whisper服务.bat`），看到「健康检查 http://127.0.0.1:8790/health」后保持窗口开着 | 演示前先起好，结束会议后纪要 10~30 秒出 |
| 自动拉起 | 什么都不做，直接结束会议触发纪要。代码先 `/health` 探测，不通且 `whisper.autoStart=true` 时用 `ProcessBuilder` 起进程（优先自动探测 `tools/whisper/.venv/Scripts/python.exe`，见下），2 秒轮询最多等 120 秒（CPU 载模型约 3~40 秒） | 忘了手动起也不卡死；新机器首次会慢一点 |

验证服务正常：

```bash
curl http://127.0.0.1:8790/health
# {"status":"ok","model":"small","device":"cpu","computeType":"int8","loaded":true,"version":"1.0.0",...}
```

解释器选择（`WhisperProcessManager.resolvePythonExe()`）：环境变量 `WHISPER_PYTHON` → `whisper.pythonExe`（支持相对工程根或绝对路径）→ **自动探测 `tools/whisper/.venv/Scripts/python.exe`** → 最后才回落到 PATH 里的 `python`。
枚举到的本机 `config.local.properties` 已写 `whisper.pythonExe=tools/whisper/.venv/Scripts/python.exe`；新机器 `.venv` 就位后留空也会自动探测到。

> ⚠ 本机系统 `python`（3.13.12）里**没有** faster-whisper（实测 `import faster_whisper` 失败），依赖只装在 `.venv`。
> 若你把 `whisper.pythonExe` 改成裸命令 `python` 且关掉了自动探测场景，自动拉起会失败——所以要么用 `03` 脚本先起好（`/health` 通就跳过拉起），要么就用 `.venv` 路径。

### 5.5 ⑤ 演示账号（建库脚本自带）

| 账号 | 口令 | 类型 | 说明 |
|---|---|---|---|
| `demo01` | `Demo1234` | NORMAL 普通用户 | 没有会员期，用来演示「普通用户创建会议被拦截 → 充值 → 再创建」 |
| `vip001` | `Vip12345` | VIP 会员 | 会员期 = 建库时刻 + 30 天，可直接创建会议 |

也可以自己注册新账号（注册后是 NORMAL）。口令在库里只存 `salt` + `password_hash`（`SHA-256(salt + 明文)`），不存明文。

### 5.6 ⑥ 退出与关闭

- 正常退出：点主界面右上角关闭按钮（或 `退出登录` 回到登录页后关窗口）。`SmartMeetingApp.stop()` 会依次：停内嵌媒体服务（仅宿主才停）→ 关纪要线程池 → 销毁本进程拉起的 Whisper 子进程。
- **正在开会时不要直接关窗口**：先点「结束会议」，等录制文件落盘（界面提示已保存）再退；否则下次启动会走 `recoverAbnormalMeetings()` 兜底，把会议标为异常中断（`abnormal_flag=1`）。
- Whisper 手动起的那个黑窗口：演示结束后按 `Ctrl+C` 或在任务管理器结束 `python.exe`（占用约 1.2~2 GB 内存的是它，属正常）。
- 补充：若录制时被杀，可在下次启动「我的会议」里看到该会议为异常结束，录制文件存在且 >50KB 会标「已保存」，否则「失败」，纪要可重试。

---

## 6. 演示流程（一条闭环，约 8~10 分钟）

> 端口与账号：先按 §5 起好 MySQL（+ Whisper 可选），再启动**两个实例**（见 §7.1）。

| 步骤 | 操作 | 预期结果（可截图处） |
|---|---|---|
| 1 | 登录页点「注册」，填 会员名称/联系方式/密码 | 提示注册成功并回到登录页；`t_user` 新增一行 `user_type=NORMAL`、会员时间为 NULL |
| 2 | 用新账号登录（或 `demo01 / Demo1234`） | 进主界面；底部/侧栏显示「普通用户」；菜单：我的会议 / 创建会议 / 加入会议 / 会员充值 / 纪要查询 / 个人中心 |
| 3 | 点「创建会议」填写主题等信息提交 | **被拦截**：提示需要会员（普通用户没有会员期不能建会）；`t_meeting` 无新增 |
| 4 | 点「会员充值」选「月会员 30 天」→ 确认模拟支付 | 提示充值成功；个人中心显示「会员·剩 xx 天」；`t_recharge_order` 新增订单（状态成功），`t_user.member_end_time` = 现在 + 30 天 |
| 5 | 再回到「创建会议」提交 | 成功并弹出 **9 位数字会议号**（如 `518394027`）；`t_meeting.status=SCHEDULED`、`t_meeting_member` 有 HOST 记录；「我的会议」可见 |
| 6 | 打开**第二个实例**（见 §7.1），用 `vip001 / Vip12345`（或另一个账号）登录 →「加入会议」输会议号 | 加入成功，进入同一会议室；两边成员列表都出现对方（含角色/设备开关状态） |
| 7 | 主持人点「开始会议」 | 会议状态变「进行中」，`t_meeting.status=ONGOING`、`actual_start_time` 写入；**自动开始录制**（可查 `recordings/meeting_{会议号}.mp4` 正在增长，`task manager` 可见 `ffmpeg` 录制进程） |
| 8 | 主持人点「共享屏幕」 | 参会者端画面出现主持人桌面（8fps 左右）；主持人端本地也有预览；再点一次可停止 |
| 9 | 主持人点「摄像头」「麦克风」 | 参会者端见摄像头小窗、能听到声音（同机演示请先看 §7.3 防啸叫）；参会者侧按钮为只读/禁用态（仅主持人可采集、可共享屏幕） |
| 10 | 主持人点「结束会议」 | 状态变「已结束」，`t_meeting.status=ENDED`、`recording_path=recordings/meeting_{会议号}.mp4`、`recording_status=SAVED`；mp4 可用系统播放器打开、有画面有声音；界面出现「会议纪要生成中」 |
| 11 | 等待自动生成纪要（10~30 秒，看会议室「会议纪要」状态条/提示 toast；生成完成后「纪要查询」最近列表自动出现） | `minutes/meeting_{会议号}.txt` 生成；`t_minutes.status=DONE`，含标题、时间、参会人、全文、关键词；纪要详情页显示全文 |
| 12 | 进「纪要查询」先看默认的「最近 N 条（未输入关键字）」列表（无需先搜）；再输入关键字（如「会议」「项目」或转写文本里的词）回车；点「清空」回到最近列表 | 列表默认显示本人参会的最近纪要；输入关键字后只显示命中项 → 点进详情看全文；换个不存在的词显示“无结果”；换成别的账号查，查不到不属于自己的会议（数据隔离） |
| 13* | 手机/另一台电脑在同一局域网：按 §7.2 改 `media.server.host` 后重跑 6~9 | 跨机共享屏幕/摄像头/音频正常（需放行防火墙 9527/9528） |

> 若麦克风没录到人声（设备被占用、没插麦），步骤 11 会显示纪要生成失败或内容过短——这是真实的降级表现，报告「系统问题修复」里如实记录；修复/重试可在纪要详情页点重试。

---

## 7. 单机双实例与局域网

### 7.1 单机双实例（最常用的演示方式）

1. 先启动实例 A：`运行脚本/02_启动SmartMeeting.bat`（或 `java -cp "target/classes;lib/*" com.wbu.smartmeeting.Main`）。它抢到 9527/9528，成为**宿主**，登录页底部会显示「媒体服务：本机宿主」。
2. 再启动实例 B：同样方式再跑一份（新开一个 cmd 窗口）。它发现 9527 被占，自动降级为**客户端**，底部显示「媒体服务：客户端（127.0.0.1:9527）」。
3. A 登录主持人账号并创建会议，B 登录另一账号加入会议号。**先启动的那个必须当主持人**（录制、采集、共享屏幕都在主持人端）。
4. 两个实例共享同一数据库、同一 `recordings/`：mp4 只有一份，谁结束谁写。

### 7.2 局域网（第二台电脑当参会者）

在**参会者所在机器**的 `config.local.properties` 里加：

```properties
media.server.host=192.168.1.20     # 改成主持人那台电脑的局域网 IP
# media.tcp.port=9527              # 默认即可
```

- 主持人机：保持 `media.server.autoStart=true`（默认），它就是服务端；需要放行入站：`netsh advfirewall firewall add rule name="SmartMeeting" dir=in action=allow protocol=TCP localport=9527` 与 `protocol=UDP localport=9528`。
- ⚠ 当前传输是**局域网明文 TCP/UDP**，`AUTH` 信令只带 `userId`，不做密码校验（登录校验只在数据库侧）。只适用于可信的局域网/单机演示；公网使用必须补 TLS 与 token（报告「不足与改进」已列）。
- 两台机器都要能连到同一个 MySQL（参会者机需要 `db.url` 指向主持人机的 3306，或各自连本机库——本工程设计是「各客户端直连同一个库」，演示时把 `db.url` 的 `127.0.0.1` 改成主持人机 IP）。
- 可选：只起服务端不起界面：`java -cp "target/classes;lib/*" com.wbu.smartmeeting.media.server.MediaServerMain --tcp 9527 --udp 9528`，此时客户端配置 `media.server.autoStart=false` + `media.server.host=<服务器IP>`。

### 7.3 防啸叫与设备互斥（单机双实例必看）

单机双实例时，两个进程共用一台机器的摄像头和麦克风：

- **只让一方开摄像头/麦克风**（推荐：主持人开，参会者不开）。同机两实例同时抢 dshow 设备，后开的会失败并回弹复选框、日志记「设备被占用」。
- 同机演示**一定把回放关掉**，否则 A 的麦 → B 的喇叭 → 又被 A 的麦录进去，正反馈啸叫：

```properties
# config.local.properties（本机两实例共用同一个文件）
media.audio.playback=false
```

- 想「两边都有画面」：参会者端把 `media.camera.device` 设为虚拟摄像头 `OBS Virtual Camera`（或 WebcastMate VirtualCamera），两个进程用不同设备就互不抢。
- 或直接戴耳机（避免声学回环）。

### 7.4 摄像头/麦克风设备名怎么填

`media.camera.device` / `media.mic.device` 留空 = 启动会议室时由 `DeviceDetector` 自动探测（解析 `ffmpeg -list_devices true -f dshow -i dummy` 的 stderr，中文设备名原样使用，**不硬编码**）。
要手工指定，就用 `ffmpeg -list_devices true -f dshow -i dummy` 打印出来的完整名称，例如：

```properties
media.camera.device=Integrated Camera
media.mic.device=麦克风阵列 (2- Realtek(R) Audio)
media.camera.device=OBS Virtual Camera      # 摄像头黑帧/被占用时的备选
```

---

## 8. 配置项说明（`config.properties` 模板）

| 键 | 默认值 | 说明 |
|---|---|---|
| `db.url` | `jdbc:mysql://127.0.0.1:3306/smart_meeting_pro?...serverTimezone=Asia/Shanghai...` | 库名固定 `smart_meeting_pro` |
| `db.username` / `db.password` | `root` / 空 | **口令只写在 `config.local.properties`** |
| `media.server.host` | `127.0.0.1` | 客户端要连的媒体服务地址（局域网填主持人 IP） |
| `media.server.autoStart` | `true` | 启动时尝试占 9527/9528 当宿主；`false` = 永远纯客户端 |
| `media.tcp.port` / `media.udp.port` | `9527` / `9528` | 信令 / 媒体端口 |
| `media.screen.fps` / `media.screen.width` | `8` / `1280` | 屏幕采集帧率与宽度（越小越省 CPU/带宽） |
| `media.camera.fps` / `media.camera.width` | `10` / `640` | 摄像头采集帧率与宽度 |
| `media.camera.device` / `media.mic.device` | 空 | 留空=自动探测；可填 dshow 设备全名 |
| `media.audio.playback` | `true` | 是否播放对端音频；**单机双实例请设 `false` 防啸叫** |
| `ffmpeg.path` / `ffprobe.path` | `ffmpeg` / `ffprobe` | 前者按 PATH 查找或写**绝对路径**（见 FAQ ①） |
| `whisper.provider` | `local` | `local`=本地进程；`mock`=不出网假数据（测试用）；`openai`=云端 |
| `whisper.baseUrl` | `http://127.0.0.1:8790` | 本地服务地址；切云端改成兼容 OpenAI 的地址 |
| `whisper.apiKey` | `local` | 本地服务不校验；切云端填真实 key（**不得入库**） |
| `whisper.model` / `whisper.language` | `small` / `zh` | 透传给 `whisper_server.py`；`auto` 可自动检测语言 |
| `whisper.autoStart` | `true` | `/health` 不通时是否自动拉起本地进程 |
| `whisper.pythonExe` | `python` | 解释器；支持相对工程根 / 绝对路径；为空或裸命令时自动探测 `.venv`；也可用环境变量 `WHISPER_PYTHON` |
| `whisper.script` / `whisper.modelsDir` | `tools/whisper/whisper_server.py` / `tools/whisper/models` | 相对工程根 |
| `whisper.timeoutSeconds` | `600` | 单次转写 HTTP 超时（CPU 上 10 分钟录音约需 1~3 分钟） |
| `whisper.device` / `whisper.compute` | `cpu` / `int8` | 有 CUDA 环境可试 `cuda` / `float16`（装 cublas/cudnn 后） |
| `storage.root` | `.` | 存储根（相对工程根）；`recordings/ minutes/ logs/ tmp/` 启动时自动创建 |

修改优先级：`-Dsm.键名`（如 `java -Dsm.media.tcp.port=9627 ...`）> `./config.local.properties` > `config.properties`。

---

## 9. 常见问题（FAQ）

**① 摄像头预览黑帧 / 两个实例抢摄像头？**
先用 `ffmpeg -list_devices true -f dshow -i dummy` 看设备是否在列表里、名字是否被别的程序占用。单机双实例时只让一方开摄像头（见 §7.3）；或把一方改为虚拟摄像头：

```properties
media.camera.device=OBS Virtual Camera
```
（需先装 OBS 或同类虚拟摄像头驱动；本机还装有 WebcastMate VirtualCamera 可选。）
若实在没有可用摄像头：界面会显示「摄像头未开启」占位，屏幕共享、录制、纪要都不受影响。

**② `pip install` 很慢 / 超时？**
`安装Whisper环境.bat` 已内置镜像参数。手工装时加腾讯云或阿里云镜像：

```bash
tools\whisper\.venv\Scripts\python.exe -m pip install -r tools\whisper\requirements.txt ^
    -i https://mirrors.cloud.tencent.com/pypi/simple --timeout 120 --retries 5
```

**③ 模型下载报 `502 Bad Gateway` / `LocalEntryNotFoundError`（hf-mirror 的 `/api/models/...` 不稳）？**
用直链兜底脚本（它走 `/resolve/main/<file>`，比 hub API 稳）：

```bash
tools\whisper\.venv\Scripts\python.exe tools\whisper\download_model_from_mirror.py small
# 已经下过一半想重下：加 --force
```
下完确认 `tools\whisper\models\faster-whisper-small\model.bin` 存在（约 464 MB 目录）；再双击 `启动Whisper服务.bat`，`/health` 的 `loaded` 应为 `true`。

**④ 端口 9527 / 9528 被占用？**
- 先看是谁占的：`netstat -ano | findstr :9527`，再 `tasklist | findstr <PID>`（通常是上一次没退干净的 `java.exe`）。
- 正常情况不用管：第二个实例会自动降级为客户端连已有宿主（登录页底部会写「客户端（127.0.0.1:9527）」）。
- 真要换端口：两个实例的 `config.local.properties` 都改 `media.tcp.port` / `media.udp.port`（如 9627/9628），重启后新宿主用新端口。
- 防火墙拦：按 §7.2 放行入站。

**⑤ 改了 `whisper.baseUrl` 端口对不上？**
`03_启动Whisper服务.bat` 支持环境变量：`set WHISPER_PORT=8791` 再运行，同时把 `config.local.properties` 的 `whisper.baseUrl` 改成 `http://127.0.0.1:8791`。

**⑥ 提示「未找到 ffmpeg」/ 媒体采集录制不可用？**
`ffmpeg.path` 的默认值 `ffmpeg` 依赖 PATH。换机时把 `ffmpeg.exe` / `ffprobe.exe`（7.1.1）拷到 `tools/ffmpeg/`，然后在 `config.local.properties` 写**绝对路径**（相对路径不会按工作目录解析，会报 `CreateProcess error=2`，实测）：

```properties
ffmpeg.path=C:\你的路径\01_工程源码\SmartMeeting\tools\ffmpeg\ffmpeg.exe
ffprobe.path=C:\你的路径\01_工程源码\SmartMeeting\tools\ffmpeg\ffprobe.exe
```
或把 `tools\ffmpeg` 加进系统 PATH。验证：`ffmpeg -version` 第一行应含 `7.1.1`。

**⑦ 提交包里为什么没有 `.venv` / `models` / `ffmpeg.exe` / `lib` / `config.local.properties`？**
体积与安全考虑，仓库与提交 zip 只放源码和文档（`.gitignore` 与打包脚本都排除它们）：`.venv` 319 MB、模型 464 MB、FFmpeg 167 MB、`lib` 16 MB，`config.local.properties` 含本机口令。拿到工程后按 §4 与 §5 在本机准备一次即可（`安装Whisper环境.bat` + `mvn -o package` + 拷 ffmpeg + 写 `config.local.properties`）。

**⑧ 登录页显示「数据库：未连接」？**
依次查：MySQL 服务是否在跑（`services.msc` 找 MySQL90）→ `config.local.properties` 的 `db.password` 是否正确 → `db.url` 的库名是否为 `smart_meeting_pro` → 是否执行过建库脚本（`运行脚本/01_初始化数据库.bat`）。`logs/smartmeeting.log` 里有明确原因。

**⑨ 会议结束后一直显示「纪要生成中」或「纪要生成失败」？**
看三处：`logs/smartmeeting.log`（搜「纪要」「Whisper」）、`logs/whisper_proc.log`（Whisper 子进程输出，若被自动拉起过）、以及 `http://127.0.0.1:8790/health`。常见原因：Whisper 没起且自动拉起失败（§5.4 解释器）、录音里没有声音（没开麦克风/被占用）、转写超时。修复后在纪要详情页点「重试」。

**⑩ 日志在哪？**
`01_工程源码/SmartMeeting/logs/smartmeeting.log`（5MB × 3 滚动，滚动后为 `.1` `.2`）；Whisper 子进程输出同时打在 `logs/whisper_proc.log` 与主日志的 `[whisper-proc]` 前缀行里。日志格式 `MM-dd HH:mm:ss.SSS LEVEL [thread] Class - msg`，不打印密码与转写正文。

**⑪ `mvn -o` 报缺依赖？**
本机 `~/.m2` 已缓存的依赖可以直接离线构建；换机首次去掉 `-o` 联网解析一次（首次会下载到本地仓库）。也可在 `~/.m2/settings.xml` 配阿里云镜像加速。

**⑫ 建库脚本会删数据吗？**
会：它是「可重复执行」的初始化脚本，`DROP TABLE IF EXISTS` 后重建表并只写入 2 个演示账号。正式演示前跑一次即可；不要在有真实数据时执行。

---

## 10. 测试

```bash
cd 01_工程源码/SmartMeeting
mvn -o test                 # 全部单测 + 后端集成测试（JUnit 5，surefire 报告在 target/surefire-reports）
mvn -o -q -DskipTests package   # 只编译打包
```

- 测试分两层：**纯单元测试**（工具类、协议编解码、切帧、FFmpeg 命令拼装、关键词抽取、纪要组装等，不依赖数据库/网络）与 **`BackendIntegrationTest`**（连本机 MySQL 真实读写：注册 → 登录 → 充值 → 建会 → 加入 → 开始/结束 → 纪要落库 → 关键字查询的接口串联）。
- 集成测试需要本机 MySQL 已建库（§5.1）且 `config.local.properties` 的 `db.password` 正确，否则相关用例会失败——先建库再跑测试。
- 当次运行的用例数/失败数、缺陷与修复记录见 `05_过程文档/AI使用记录/05_调试过程与缺陷台账.md`（调试台账，持续更新）；本地 Whisper 服务实测见 `05_过程文档/05_Whisper本地服务实测.md`；最近一次构建/启动实测结果见 `05_过程文档/06_运行说明.md` §6「验收自查表」。
- 界面层（JavaFX）没有自动化 UI 测试，靠 §6 的 12 步人工演示脚本 + 截图留证。

---

## 11. 文档索引

| 位置 | 内容 |
|---|---|
| `05_过程文档/00_Phase0_需求纪要与约束.md` | 需求基线：任务书 6 模块原文、星号条款、团队角色分工、本机环境事实 |
| `05_过程文档/00b_主理人裁决_Phase1冲突清单.md` | 需求/架构冲突点的裁决（账号即会员名、会议号 9 位、存储相对路径等） |
| `05_过程文档/01_需求规格与场景定义.md` | 需求规格、用例、场景脚本 |
| `05_过程文档/02_系统架构设计.md` | 分层架构、运行结构、包与类契约、媒体协议、非功能设计、里程碑（**代码对账以本文为准**） |
| `05_过程文档/03_数据模型与建表契约_定稿.md` | 表/列/类型/枚举/索引的定稿契约 |
| `05_过程文档/04_数据库设计说明.md` | 数据库设计说明 + 建库脚本执行验证记录 |
| `05_过程文档/05_Whisper本地服务实测.md` | 本地 Whisper 服务（whisper_server.py）的安装、启动与转写实测记录 |
| `05_过程文档/06_运行说明.md` | **部署与演示手册**：环境核对表、首次部署 7 步、演示脚本 12 步、故障排查、演示前检查单、验收自查表 |
| `05_过程文档/AI使用记录/` | AI 辅助实践全过程留档：提示词与返回、调试与缺陷台账、与设计图的还原差异评价（对应报告「AI 辅助实践披露」章节） |
| `03_截图与图稿/模型图/` | 系统总体结构图、运行结构图、用例图 7 张、类图 2 张、时序图 4 张（PNG + 生成脚本） |
| `03_截图与图稿/进度与提交痕迹/` | 项目实施进度甘特图、Git 提交痕迹截图 |
| `02_报告/` | 期末实训报告 docx 与底稿、生成脚本 |
| `04_老师材料/` | 任务书原件 docx |
| `06_提交包/` | 打包脚本与生成的提交 zip |

---

## 12. 团队成员与分工

| 成员 | 学号 | 角色 | 负责内容 |
|---|---|---|---|
| 张涵 | 240591023 | 角色B：系统实践（技术核心） | 技术核心难点突破（设备自动探测/FFmpeg 采集与录制收尾/Whisper 联调/收银台与设备热切换）、项目设计部分源码实现与核心编码（media/whisper/ui/app 等）、缺陷修复与回归联调、配合进度/汇报数据 |
| 秦永双 | 240591021 | 角色A：组长（系统分析与研发） | 项目进度设计（WBS/甘特图/里程碑）、组织小组例会与会议记录、协助系统设计（需求规格/总体架构/数据契约/模型图对账）、代码编写协同与问题修复（D-01~D-04）、文档与报告统稿与答辩材料 |
| 滕轩 | 240591024 | 角色C：测试工程师 | 功能测试设计（26 条测试要点）、测试用例执行（107 自动化/26 条验收/真实 E2E/界面截图）、缺陷复测回归与测试记录/缺陷台账 |

（本工程由三人小组完成，AI 辅助工具用于编码与文档生成，全过程提示词与调试记录见 `05_过程文档/AI使用记录/`。）

---

## 13. 许可证与致谢

- 本项目为课程作业，仅用于教学与学习交流，无商业用途；欢迎参考但请勿直接提交。
- 致谢以下开源项目：**OpenJFX / JavaFX**（GPL v2 + Classpath Exception）、**MySQL Connector/J**（GPL v2 with FOSS exception）、**Jackson**（Apache-2.0）、**FFmpeg**（LGPL/GPL，gyan.dev 构建）、**faster-whisper / CTranslate2**（MIT）、**Flask**（BSD-3-Clause）、**PyAV**（BSD）、以及 **OpenAI Whisper** 模型与 **hf-mirror.com** 镜像。
- 感谢武汉商学院《面向对象程序设计》课程与指导教师杨成对本次实训的要求与指导。
