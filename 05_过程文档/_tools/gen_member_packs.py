# -*- coding: utf-8 -*-
"""生成发给两位组员的交付包（系统源码 + 答辩 PPT + 报告 + 测试/项目管理材料 + 专属说明）
输出：07_组内发送/给秦永双组长_智能会议系统交付包.zip、给滕轩测试员_智能会议系统交付包.zip、发送消息模板.txt
"""
import os, shutil, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))          # 08_期末实训_智能会议系统
SM = os.path.join(ROOT, "01_工程源码", "SmartMeeting")
OUT = os.path.join(ROOT, "07_组内发送")
STAGE = os.path.join(OUT, "_staging")
PPT = "武商院智会_智能会议系统_答辩PPT_张涵240591023.pptx"
REPORT = "武汉商学院2024级面向对象程序设计期末实训报告_张涵_240591023.docx"

SRC_IGNORE = shutil.ignore_patterns(
    ".venv", "models", "target", "lib", "logs", "tmp", "recordings", "minutes",
    "test_audio", ".github", ".git", "config.local.properties", "__pycache__",
    "*.log", "*.class", "*.wav", "*.mp4", "*.exe", "*.jpg", "*.png")


def copy_common(pack, recipient):
    # 01 答辩PPT
    d = os.path.join(pack, "01_答辩PPT"); os.makedirs(d, exist_ok=True)
    shutil.copy2(os.path.join(ROOT, "02_答辩PPT", PPT), os.path.join(d, PPT))
    # 02 报告
    d = os.path.join(pack, "02_实验报告"); os.makedirs(d, exist_ok=True)
    shutil.copy2(os.path.join(ROOT, "02_报告", REPORT), os.path.join(d, REPORT))
    shutil.copy2(os.path.join(ROOT, "02_报告", "报告底稿_表格文案.md"), os.path.join(d, "报告底稿_表格文案.md"))
    # 03 系统源码与运行
    d = os.path.join(pack, "03_系统源码与运行"); os.makedirs(d, exist_ok=True)
    shutil.copytree(SM, os.path.join(d, "SmartMeeting"), ignore=SRC_IGNORE)
    shutil.copytree(os.path.join(ROOT, "运行脚本"), os.path.join(d, "运行脚本"))
    shutil.copy2(os.path.join(ROOT, "05_过程文档", "06_运行说明.md"), os.path.join(d, "运行说明_06.md"))
    shutil.copy2(os.path.join(ROOT, "05_过程文档", "12_交付自查清单.md"), os.path.join(d, "交付自查清单_12.md"))
    cfg = """# ============================================================
# 本机差异配置示例（复制本文件为同目录 config.local.properties 再改；不要提交到 Git）
# 必填：你自己电脑 MySQL 的 root 口令（先执行 sql/init_smart_meeting_pro.sql 建库）
# ============================================================
db.password=你的本机MySQL密码

# 可选覆盖（默认值即可）：
# db.url=jdbc:mysql://127.0.0.1:3306/smart_meeting_pro?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
# media.server.host=127.0.0.1
# ffmpeg.path=ffmpeg
# whisper.pythonExe=
"""
    open(os.path.join(d, "SmartMeeting", "config.local.properties.示例.txt"), "w", encoding="utf-8").write(cfg)
    # 04 项目管理
    d = os.path.join(pack, "04_项目管理"); os.makedirs(d, exist_ok=True)
    shutil.copy2(os.path.join(ROOT, "05_过程文档", "10_小组周例会会议记录.docx"),
                 os.path.join(d, "10_小组周例会会议记录.docx"))
    prog = os.path.join(ROOT, "03_截图与图稿", "进度与提交痕迹")
    for fn in ["01_项目总体实施进度甘特图.png", "04_项目管理网络图.png", "02_git_log_提交记录.png", "03_远程仓库绑定与推送验证.png"]:
        shutil.copy2(os.path.join(prog, fn), os.path.join(d, fn))
    open(os.path.join(d, "Git仓库与远程地址.txt"), "w", encoding="utf-8").write(
        "GitHub 公开仓库：https://github.com/zhanghanboke/SmartMeeting\n"
        "本地仓库：08_期末实训_智能会议系统/.git （main 分支，与 origin/main 同步）\n"
        "源码管理工具：Git 2.x（本地版本控制）+ GitHub（远程托管）；提交记录见 02_git_log_提交记录.png\n")
    # 06 设计图与界面截图
    d = os.path.join(pack, "06_设计图与界面截图"); os.makedirs(d, exist_ok=True)
    shutil.copytree(os.path.join(ROOT, "03_截图与图稿", "模型图"), os.path.join(d, "模型图"))
    shutil.copytree(os.path.join(ROOT, "03_截图与图稿", "界面截图"), os.path.join(d, "界面截图"))


def copy_tests(pack, folder="05_测试与验收（重点）"):
    d = os.path.join(pack, folder); os.makedirs(d, exist_ok=True)
    for src, name in [
        (os.path.join(ROOT, "05_过程文档", "07_测试用例执行记录.md"), "07_测试用例执行记录.md"),
        (os.path.join(ROOT, "05_过程文档", "08_缺陷跟踪.md"), "08_缺陷跟踪.md"),
        (os.path.join(ROOT, "05_过程文档", "12_交付自查清单.md"), "12_交付自查清单.md"),
        (os.path.join(ROOT, "05_过程文档", "_tools", "qa", "acceptance_result.tsv"), "验收执行原始记录_acceptance_result.tsv"),
    ]:
        if os.path.exists(src):
            shutil.copy2(src, os.path.join(d, name))
    shutil.copytree(os.path.join(ROOT, "03_截图与图稿", "测试证据"), os.path.join(d, "测试证据图"),
                    ignore=shutil.ignore_patterns("_*.txt", "_*.log"))
    open(os.path.join(d, "测试与复测命令.txt"), "w", encoding="utf-8").write(
        "1) 全量自动化测试：cd 03_系统源码与运行/SmartMeeting ; mvn -o test  （预期 18 个测试类 101 用例全通过）\n"
        "2) 验收断言原始记录：验收执行原始记录_acceptance_result.tsv（26 条 TC / 27 条断言，全部 PASS）\n"
        "3) 缺陷修复复测：mvn -o test -Dtest=KeywordExtractorTest,MultipartBodyBuilderTest,OpenAiCompatibleWhisperClientTest,RollingFileHandlerTest（25/25）\n"
        "4) 真实媒体 E2E 数据：参会端收到 397 视频帧 + 63 音频帧；mp4 612,643 B（h264 1280×720 15fps + aac 48kHz，10.27s）；\n"
        "   Whisper 转写 20.00s→3.11s（RTF 0.16）；18.85s 测试录音 2.95s 生成 DONE（word_count=122，transcribe_ms=2952）；静音护栏 FAILED、停服→重试 DONE 见 07/08 文档与 D04/T03/T04 图。\n"
        "注：运行测试需要本机 MySQL（按运行说明_06.md 建库）；测试判据与文案口径全部在 07 文档 26 条表里。\n")


COMMON_TAIL = """
## 三、系统账号（真实 MySQL `t_user`）

| 成员 | 登录名 | 密码 | 类型 | 说明 |
|---|---|---|---|---|
| 张涵（角色B 系统实践） | `zhanghan01` | `Abc123456` | VIP | 可创建/开始/结束会议、共享屏幕（答辩演示主持人用它） |
| 秦永双（角色A 组长） | `qinyongshuang` | `Qys123456` | 普通用户 | 可登录、按会议号加入、开自己摄像头/麦克风 |
| 滕轩（角色C 测试） | `tengxuan` | `Teng1234` | 普通用户 | 同上 |
| 种子账号 | `demo01 / Demo1234` | — | 普通 | 可加入会议 |
| 种子账号 | `vip001 / Vip12345` | — | VIP | 备用主持人账号 |

> 规则：创建会议 / 开始会议 / 结束会议 / 共享屏幕 = 仅会员（主持人账号）；普通账号可加入会议、看共享屏幕、开自己摄像头麦克风、看纪要查询。

## 四、系统怎么跑（源码在本包 `03_系统源码与运行/`）

1. 本包内源码是**完整 Maven 工程**（`SmartMeeting/`：pom.xml、src、sql、tools/whisper 服务脚本，已排除 `.venv/models/target/lib/ffmpeg.exe` 等大二进制与运行数据）。
2. 若要在你电脑完整运行：按 `03_系统源码与运行/运行说明_06.md` —— 装 JDK 21、MySQL 9、FFmpeg 7.x；执行 `运行脚本\\01_初始化数据库.bat`（或 `mysql < SmartMeeting/sql/init_smart_meeting_pro.sql`）；复制 `SmartMeeting/config.local.properties.示例.txt` 为 `config.local.properties` 填本机 MySQL 密码；`mvn -o -q -DskipTests package` 后跑 `运行脚本\\02_启动SmartMeeting.bat`。Whisper 纪要需本机 `tools/whisper/.venv` + `models`（不随包发，可找我拷或按 README 装；不装 Whisper 时其余功能正常，只纪要生成不可用）。
3. **答辩现场演示建议用张涵电脑**（本机已配好全部环境、模型、ffmpeg 与演示数据/账号，开箱即用）；本包源码/文档供审阅与备份。

## 五、答辩 10 分钟建议分工（可按你俩意见调整）

- **秦永双（组长）**：开场 → 项目概览 6 模块 → 角色分工 → 进度计划（甘特图 + 项目管理网络图 CPM 8.0 天）→ 项目管理痕迹（Git/GitHub、AI 使用记录）→ 总结（约 3~4 分钟）。
- **张涵（系统实践）**：架构与数据模型 → 现场演示（登录→会议室共享屏幕/摄像头·设备选择·倒计时·录制→模拟收银台三态+演示失败分支→纪要生成/查询）→ 技术亮点（淡蓝主题 v3、本端自预览、本地 Whisper、设备热切换）（约 4 分钟）。
- **滕轩（测试工程师）**：测试结果（101/101 自动化、26/26 测试要点、真实 E2E 数据）→ 缺陷修复 D-01~D-04 及复测 → 局限说明（约 2 分钟）。
- 演示顺序：严格按 **26 条测试用例 TC-01~TC-26 顺序**（见 `01_答辩PPT` 第 16 页与 `07_测试用例执行记录.md`）。

## 六、需要你确认/留意的 3 件事

1. 报告终稿：建议在 Word 里从头翻一遍分页（新版大图是否跨页、测试表是否整齐）。封面完成时间现为 **2026 年 12 月 16 日**，若学校要求写 12-18 或 12-20 直接改该格即可。
2. 学习通提交：主提交包（含全部材料，36.55 MB）在张涵电脑 `06_提交包/张涵240591023_面向对象程序设计期末实训_智能会议系统.zip`，上传它即可；如平台限大小或要求拆分，可把本包内报告/PPT/源码分别传。
3. 课程若还要求「17 周录屏 / 答辩视频」，需要小组现场录制（目前未含视频文件）。
"""


def readme_qin():
    return """# 给秦永双组长 · 智能会议系统期末实训交付包

> 发件：张涵（角色B · 系统实践/技术核心）　日期：2026-12-16
> 你的角色：**角色A · 组长（系统分析与研发）**——项目进度设计、小组例会、协助系统设计、代码编写协同与问题修复、文档与报告统稿。

## 一、包里有什么（对应你现在要审阅/统稿/答辩用的材料）

| 目录 | 内容 | 你可以重点看 |
|---|---|---|
| `01_答辩PPT/` | **17 页**答辩 PPT（含第 15 页项目管理网络图、第 16 页分工与演示顺序） | 第 1-4、14-17 页由你主讲：项目概览、分工、甘特图+网络图、管理痕迹、总结 |
| `02_实验报告/` | 报告终稿 docx（**74 图 / 9 表**）+ 报告底稿 md | 封面成员（角色A 你 / 角色B 张涵 / 角色C 滕轩）、表 5 分工、表 6 你的总结、§1 甘特图+网络图 |
| `03_系统源码与运行/` | 完整 Maven 源码 `SmartMeeting/`、`运行脚本/`、`运行说明_06.md`、`交付自查清单_12.md` | 源码结构/运行说明/提交前自查（12 清单） |
| `04_项目管理/` | 周例会记录 docx（**主持人=你**）、甘特图、**项目管理网络图（AON/CPM，关键路径 8.0 天，ES/EF/LS/LF+TF）**、git log、远程仓库验证、Git 地址 | 答辩讲「管理痕迹」可直接用这 4 张图；周例会记录主持/记录已按最终角色更新 |
| `05_测试与验收摘要/` | 07 测试记录、08 缺陷跟踪、12 交付自查、10 张测试证据图、原始验收记录 | 答辩讲测试/缺陷时口径，你统稿时核对 |
| `06_设计图与界面截图/` | 模型图 15 张（架构/运行结构/用例/类图/时序）+ 界面截图 25 张（淡蓝 v3 最终版） | 答辩被问设计细节时可翻 |

完成情况一句话：6 大模块、101/101 自动化测试、26/26 测试要点、真实 E2E/录制/Whisper 全通过；GitHub 公开仓库 https://github.com/zhanghanboke/SmartMeeting 已同步。

## 二、最终角色口径（已全文统一，请勿再用旧版）

| 角色 | 姓名 | 职责 |
|---|---|---|
| **角色A · 组长（系统分析与研发）** | **秦永双 240591021** | 项目进度设计（WBS/甘特图/里程碑/网络图）、组织小组例会并记录、需求规格/总体架构/数据契约/模型图对账、代码编写协同与问题修复 D-01~D-04、文档与报告统稿与答辩材料 |
| **角色B · 系统实践（技术核心）** | **张涵 240591023** | 技术核心难点突破（设备探测/FFmpeg 采集与录制收尾/Whisper 联调/收银台与设备热切换）、项目设计部分源码实现与核心编码（media/whisper/ui/app 等 124 类）、缺陷修复与回归联调、配合进度/汇报数据 |
| **角色C · 测试工程师** | **滕轩 240591024** | 功能测试设计（26 条测试要点）、测试用例执行（101 自动化/26 条验收/真实 E2E/界面截图）、缺陷复测回归、测试记录与缺陷台账 |
""" + COMMON_TAIL


def readme_teng():
    return """# 给滕轩测试员 · 智能会议系统期末实训交付包

> 发件：张涵（角色B · 系统实践/技术核心）　日期：2026-12-16
> 你的角色：**角色C · 测试工程师**——功能测试设计（26 条测试要点）、测试用例执行（101 自动化/26 条验收/真实 E2E/界面截图）、缺陷复测回归、测试记录与缺陷台账。

## 一、包里有什么（重点看 05_测试与验收（重点））

| 目录 | 内容 | 你可以重点看 |
|---|---|---|
| `05_测试与验收（重点）/` | **07_测试用例执行记录.md**（26 条 TC × 8 列全通过，含真实订单号/帧数/耗时/文案）、**08_缺陷跟踪.md**（D-01~D-04 修复复测；D-05~D-08 观察/口径）、**测试证据图 10 张**（D01~D05 数据库真实数据，T01 ffprobe 实录 MP4，T02 纪要 txt 全文，T03 Whisper health+日志，T04 mvn test 101/101，T05 缺陷复测 25/25）、原始验收记录 tsv、复测命令 | 答辩讲测试结果 + 缺陷修复；现场演示时按 26 条顺序配合 |
| `01_答辩PPT/` | 17 页答辩 PPT（第 12 页测试结果、第 13 页缺陷修复、第 16 页演示顺序） | 你主讲第 12、13 页；演示顺序按第 16 页 |
| `02_实验报告/` | 报告终稿 docx（74 图/9 表，§5 测试表 26 条、§6 缺陷修复、表 7 你的总结） | 核对你的总结/测试表；Word 翻一遍分页 |
| `03_系统源码与运行/` | 完整 Maven 源码 + 运行脚本 + 运行说明_06 | 自己电脑跑 `mvn -o test` 复测或答辩前熟悉入口 |
| `04_项目管理/` | 周例会记录（记录人=张涵；决议里包含测试角色口径）、甘特图+网络图、git 记录 | 了解进度与测试排期 |
| `06_设计图与界面截图/` | 模型图 15 + 界面截图 25 | 答辩被问界面/设计时翻 |

核心数字（背下来答辩够用）：**26/26 测试要点通过**（27 条断言记录全 PASS）；**18 个测试类 101 用例 0 失败**（`mvn -o test`）；真实 E2E 参会端收 **397 视频帧 + 63 音频帧**；实录 MP4 **612,643 B / 10.27s（h264 1280×720 15fps + aac 48kHz）**；Whisper 20.00s→3.11s（**RTF 0.16**）；18.85s 测试录音 2.95s 生成纪要 DONE（word_count=122，transcribe_ms=2952）；缺陷 **D-01~D-04** 修复后专项复测 **25/25**、全量 101/101；环境问题 E-01~E-05、观察 D-05（静音护栏，非缺陷）/D-06（验收脚本外键，已修）。

## 二、最终角色口径（已全文统一，请勿再用旧版）

| 角色 | 姓名 | 职责 |
|---|---|---|
| **角色A · 组长（系统分析与研发）** | **秦永双 240591021** | 项目进度设计、小组例会、系统设计/数据契约/模型图对账、代码编写协同与问题修复、文档与报告统稿 |
| **角色B · 系统实践（技术核心）** | **张涵 240591023** | 技术核心难点突破与核心编码（media/whisper/ui/app 等）、部分源码实现、缺陷修复与回归联调 |
| **角色C · 测试工程师** | **滕轩 240591024** | 功能测试设计（26 条测试要点）、测试执行（101 自动化/26 条验收/真实 E2E/界面截图）、缺陷复测回归与测试记录/缺陷台账 |
""" + COMMON_TAIL


def build(slug, zip_name, readme_name, readme_text, with_tests):
    pack = os.path.join(STAGE, slug)
    if os.path.exists(pack):
        shutil.rmtree(pack)
    os.makedirs(pack)
    copy_common(pack, slug)
    if with_tests:
        copy_tests(pack, "05_测试与验收摘要" if "秦永双" in slug else "05_测试与验收（重点）")
    open(os.path.join(pack, readme_name), "w", encoding="utf-8").write(readme_text)
    zpath = os.path.join(OUT, zip_name)
    if os.path.exists(zpath):
        os.remove(zpath)
    with zipfile.ZipFile(zpath, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        for dp, dns, fns in os.walk(pack):
            for fn in sorted(fns):
                full = os.path.join(dp, fn)
                rel = os.path.relpath(full, STAGE).replace("\\", "/")
                z.write(full, rel)
    sz = os.path.getsize(zpath) / 1048576.0
    print(f"saved: {zpath}  files={len(z.namelist())} size={sz:.2f} MB")
    return zpath


def main():
    os.makedirs(OUT, exist_ok=True)
    build("给秦永双组长_智能会议系统交付包", "给秦永双组长_智能会议系统交付包.zip",
          "00_给秦永双组长_说明.md", readme_qin(), with_tests=True)
    build("给滕轩测试员_智能会议系统交付包", "给滕轩测试员_智能会议系统交付包.zip",
          "00_给滕轩测试员_说明.md", readme_teng(), with_tests=True)
    if os.path.exists(STAGE):
        shutil.rmtree(STAGE)
    tpl = """【发给秦永双组长】
永双，这是我们智能会议系统期末实训的组内交付包（zip，约 30MB）：17 页答辩 PPT、报告终稿（74图/9表）、周例会记录（主持人是你：角色A 组长）、甘特图+项目管理网络图、以及系统源码和运行说明。请你重点看：①报告表5分工/表6你的总结/封面成员；②答辩你主讲第 1-4、14-17 页（概览/分工/进度/管理痕迹/总结），演示和测试由张涵、滕轩配合；③提交学习通的主包在我电脑上（zip 36.5MB），我来传，你确认没问题即可。有问题随时喊我。——张涵

【发给滕轩测试员】
滕轩，这是我们智能会议系统期末实训的组内交付包（zip，约 30MB）：里面 `05_测试与验收（重点）` 文件夹是给你的——26 条测试用例执行记录（全通过）、缺陷跟踪表（D-01~D-04 已修复复测 25/25）、10 张测试证据图（数据库/ffprobe/纪要/Whisper/mvn test）和原始验收记录；另有 17 页答辩 PPT、报告终稿、完整源码和运行说明。答辩请你主讲 PPT 第 12 页（测试结果）和第 13 页（缺陷修复），现场演示按第 16 页的 26 条测试用例顺序配合。你的账号是 tengxuan / Teng1234（普通用户，可加入会议）。有疑问找我。——张涵
"""
    open(os.path.join(OUT, "发送消息模板.txt"), "w", encoding="utf-8").write(tpl)
    print("saved template")


if __name__ == "__main__":
    main()
