# 04 Phase 3 测试与交付阶段 提示词与返回（含中断续跑的真实记录）

> 说明：本阶段两次触发平台额度限制（429，18:22 与 18:49 左右），devops-engineer / qa-engineer 均被中断过；主理人在 18:44 恢复会话后逐个续跑（backend-engineer 先完成 #4），随后主理人自行补完被中断的收尾工作。以下如实记录。

## 提示词 1 → devops-engineer（陆上线 · 部署运维工程师，任务 #10）

```
你是「全栈架构交付专家团」成员：陆上线（部署运维工程师）。主理人高屋建把 Phase 3 的「交付文档、运行脚本、打包」交给你（任务 #10）。
【项目】期末综合实训「智能会议系统」（JavaFX 21 桌面前端 + MySQL 9 + FFmpeg 7.1.1 + 本地 Whisper）。根目录=Git 仓库根（GitHub zhanghanboke/SmartMeeting）。
【交付物】1. README.md（简介/6模块/技术栈/目录/环境要求/快速开始 6 步/演示流程/常见问题/测试/文档索引/分工）；2. 05_过程文档/06_运行说明.md（部署演示手册）；3. 运行脚本/*.bat（01_初始化数据库、02_启动SmartMeeting、03_启动Whisper服务）；4. 06_提交包/ 打包脚本并产出 zip（排除 target/lib/.venv/models/exe/config.local.properties/运行数据）；5. 真实验证（mvn clean package、bat 试跑、密钥扫描 git grep）。

**返回（中断前已落盘）**：
- `README.md`（493 行，43,426 B，UTF-8）：6 模块对照表、技术栈表（Java 21/Maven 3.10.3/JavaFX 21.0.6/MySQL 9.0.1/Jackson 2.19.2/JUnit 5.11.4/FFmpeg 7.1.1/faster-whisper 1.2.1/Python 3.13.14/Flask 3.1.3）、目录树、环境要求、快速开始、演示流程、常见问题（摄像头黑帧→OBS Virtual Camera、pip 慢→腾讯云镜像、hf-mirror 502→直链脚本、端口占用、Whisper 模型获取等）、测试、文档索引、分工。
- `运行脚本/01_初始化数据库.bat`、`02_启动SmartMeeting.bat`、`03_启动Whisper服务.bat` 已建。
- 现场发现并上报两条（已转 backend 修复）：① `RollingFileHandlerTest` 失败（→D-04）；② `whisper.pythonExe` 默认 `python` 在本机缺依赖（→ backend 实现 .venv 自动探测，D-04 同批修复）。
- **未完成即被第二次中断**：`06_运行说明.md`、`06_提交包/` zip。→ 由主理人补写/补打（见下）。

## 提示词 2 → qa-engineer（凌无缺 · 测试验收工程师，任务 #11）

```
你是「全栈架构交付专家团」成员：凌无缺（测试验收工程师）。主理人高屋建把 Phase 3 的「系统测试设计与执行」交给你（任务 #11）。
【必读】00 需求纪要与约束 / 00b 裁决 / 01 需求规格 §3 业务规则与 §7 测试要点清单 26 条（TC-01~TC-26，列：编号/测试功能/测试步骤/预期结果/备注）/02 架构 §5~§8。
【交付物】1. 验收测试代码（`src/test/java/com/wbu/smartmeeting/qa/`，服务层 26 条中可自动化项 + 真实 E2E 录制链路 RecordingE2ETest）；2. `05_过程文档/07_测试用例执行记录.md`（8 列测试表按真实结果填 + 统计 + 证据索引）；3. `05_过程文档/08_缺陷跟踪.md`（缺陷号/关联TC/严重级/现象/根因/修复建议/修复人/状态/复测）；4. `mvn -o test` 真实摘要。只写测试代码与测试文档，不改产品代码。
```

**返回/实际执行结果（如实）**：
- qa-engineer 两次启动后均因 429 额度限制在 3 分钟内中断，**未落盘任何测试代码或文档**。
- 主理人在恢复会话后按任务书**亲自完成执行**：编写并运行 `05_过程文档/_tools/qa/AcceptanceRunner.java`（服务层 26 条 TC 全量断言 + 真实媒体 E2E：内嵌 MeetingMediaServer + 双 MediaClient + FFmpeg 采集/录制 + 本地 Whisper 转写 + 检索）+ `ShotMain.java`（真实启动 UI 驱动 23 张界面截图）+ `render_evidence.py`（DB/ffprobe/纪要 txt/health/mvn 输出渲染），产出：
  - `07_测试用例执行记录.md`（26 条 TC·8 列全 PASS，含真实实际结果：订单号/时间/帧数/字节数/耗时/文案）；
  - `08_缺陷跟踪.md`（D-01~D-04 已修复复测通过、E-01~E-05 环境/治理问题、D-05~D-08 观察与口径）；
  - 原始记录 `_tools/qa/acceptance_result.tsv`（27 条断言记录全 PASS）、`acceptance_run.log`、`_tools/shots/shots_run.log`、`_tools/shots/shots_run.log` 23 张 PNG。
- 首次验收执行暴露的真实问题（均记录在 08）：D-06 执行器外键清理缺陷（脚本已修）；D-05 静音录音触发护栏 FAILED（设计护栏生效，改用含语音测试音源验证成功）。

## 提示词 3 → 主理人补做部分（devops 被中断的收尾）

- 主理人补写 `05_过程文档/06_运行说明.md`（环境核对 11 项 / 首次部署 7 步 / 演示脚本 12 步含预期与证据编号 / 故障排查 11 条 / 演示前检查清单 / 验收自查表）。
- 主理人执行：`mvn -o -q clean package -DskipTests` → BUILD SUCCESS（target/SmartMeeting-1.0.0.jar + lib 13 jar）；密钥扫描 `git grep <原口令串·已脱敏>` 空（E-05 历史重写脱敏后）；主理人产出 `06_提交包/` 打包脚本与最终 zip。
- 主理人完成 §4 报告成稿、AI 披露整理与最终提交。
