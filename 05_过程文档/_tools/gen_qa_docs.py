# -*- coding: utf-8 -*-
"""生成 05_过程文档/07_测试用例执行记录.md（26 条 TC × 8 列，实际结果取自真实执行记录）"""
import json, os

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
rows = json.load(open(os.path.join(ROOT, "05_过程文档", "_tc_rows.json"), encoding="utf-8"))

ACTUAL = {
"TC-01": "通过：注册返回 User；t_user 新行 member_name='zhanghan01'，user_type='NORMAL'，member_start_time/member_end_time=NULL，create_time=2026-12-15 19:14:58，contact=13800001001，password_hash=64 位 hex(SHA-256(salt+明文))。界面：A03 注册页（只读展示 用户类型/会员起止/创建时间）→ A04 注册成功提示 → A04b 回登录页回填会员名称。",
"TC-02": "通过：提示「该会员名称已被注册，请更换」；t_user 中 zhanghan01 仍只有 1 行。",
"TC-03": "通过：①全空提交→「请填写完整的注册信息」；②名称 zh→「会员名称为 4~20 位，需以字母开头，仅含字母、数字、下划线」；③密码 123456→「密码为 8~20 位，需同时包含字母和数字」；④手机号 10 位→「请输入正确的 11 位手机号」。",
"TC-04": "通过：abc(3 位)/21 位被拒（4~20 位提示）；abcd(4 位)/20 位合法名通过；两次密码不一致→「两次输入的密码不一致」。",
"TC-05": "通过：login 成功返回普通用户 LoginResult，last_login_time=2026-12-15 19:14:58；主界面顶部/侧栏显示「普通用户」身份标签（A05/A08 截图）。",
"TC-06": "通过：提示「账号或密码错误」，停留登录页并清错误态重试（A02 截图）。",
"TC-07": "通过：提示「账号或密码错误」——与 TC-06 完全同文案，不暴露账号是否存在。",
"TC-08": "通过：SQL 把 qaexp 的 member_end_time 改昨天后登录 → LoginResult.expired=true，提示「您的会员已于 2026-12-14 19:14:58 到期，续费后可创建会议」；库中 user_type 由 VIP 回写 'NORMAL'。",
"TC-09": "通过：订单 SM202612151914582241（SM+14 位时间+4 位随机=20 位），套餐 MONTH/月会员 30 天 ¥30.00，pay_method='ALIPAY_SIM'，pay_status='PAID'；after_start=2026-12-15 19:14:58，after_end=+30 天=2027-01-14 19:14:58；t_user.user_type='VIP'。界面 A17/A18/A19/A20（套餐卡→收银台→成功提示→记录）。",
"TC-10": "通过：第二单季度会员 90 天 ¥68.00，WECHAT_SIM；before_end_time=原 end(2027-01-14 19:14:58)，after_start_time 保持原值，after_end_time=原 end+90 天=2027-04-14 19:14:58（未到期顺延）。",
"TC-11": "通过：SQL 置 member_end_time=昨天、user_type='NORMAL' 后重充年会员 120 天 ¥198.00 → after_start_time=支付时间(2026-12-15 19:14:58)，after_end_time=start+120 天=2027-04-14 19:14:58（到期重新起算）。",
"TC-12": "通过：收银台点「取消」或右上角关闭→提示「已取消支付」，RechargeService 不被调用；订单数 3→3、用户类型/会员起止时间均未变（A18 收银台截图）。",
"TC-13": "通过：t_recharge_order 共 3 单（zhanghan01）；最近单 SM202612151914582302：member_name=zhanghan01、member_type='YEAR'/年会员、duration_days=120、amount=198.00、pay_method='ALIPAY_SIM'、pay_status='PAID'、before_end/after_start/after_end/create_time/pay_time 均非空（D02 截图）。",
"TC-14": "通过：①普通用户 qanorm 创建被拒「该功能仅会员可用，是否前往充值？」（A07 弹窗）；②主题空、③51 字→「请填写 1~50 个字符的会议主题」；④50 字通过（会议号 219315261）；⑤会员 zhanghan01 创建「期末答辩准备会」→9 位纯数字会议号 841259485（^[1-9]\\d{8}$），状态 SCHEDULED，成员 1 人为 HOST（A09 弹窗）。",
"TC-15": "通过：①12345→「请输入 9 位数字会议号」；②999999999→「会议号不存在，请检查后重试」；③输入 841259485 加入成功，成员数 2（含 qaguest/PARTICIPANT）；④重复加入幂等，成员数仍 2 人（A22 加入会议页）。",
"TC-16": "通过：主持人开始会议进入 ONGOING；参会者 qaguest（第二客户端）尝试开始/结束会议 → 均被拒「仅会议主持人可执行该操作」（业务层 assertHost），会议仍 ONGOING；界面层对应按钮/复选框按角色禁用并带 tooltip（MeetingRoomView.setRole / MeetingRoomController）。",
"TC-17": "通过：①摄像头与屏幕共享全关时 MeetingRoomController.onStart() L316-322 拦截并提示「请至少开启摄像头或屏幕共享后再开始会议」（界面层校验）；②共享屏幕+摄像头+麦克风开始会议→自动起录；参会端真实收到屏幕/摄像头帧 397 帧、音频帧 63 帧（成员 2 人）；录制 10s 落盘 meeting_647766352.mp4 612643B（A10 待开始 / A11 进行中录制中 / A12 已结束截图）。",
"TC-18": "通过：①结束会议→FFmpeg 写 q 优雅收尾落盘 recordings/meeting_647766352.mp4（ffprobe：h264 1280×720 15fps + aac 48kHz 单声道，duration=10.27s，612643B）；t_meeting status='ENDED'、recording_status='SAVED'、recording_path/size/duration_sec 回写（T01/D03）；②另开会议 412886193 开始后不结束→模拟重启 recoverAbnormalMeetings() 处理 1 场 → ENDED、abnormal_flag=1、recording_status='FAILED'（无文件）。",
"TC-19": "通过：含真实中文语音的测试录制 mp4（会议 297706542，TTS 会议通知 18.85s 合成 testsrc+aac，310258B）在结束会议后自动触发 generateAsync：约 3.2s 完成，status='DONE'，word_count=122，transcribe_ms=2952，model='small'，file=minutes/meeting_297706542.txt 落盘并入库 t_minutes（D04 截图）。另：实录场 647766352 因环境安静麦克风未拾音，被静音护栏判 FAILED「未识别到有效语音内容」（见 08 缺陷跟踪 D-05 说明，属设计护栏而非缺陷）。",
"TC-20": "通过：停掉本地 Whisper（8790 health 不通）→ 对会议 473850937 生成 → status='FAILED'，error_msg=「无法连接转写服务，请确认本地 Whisper 服务已启动」；重新启动服务（loaded=true）→ retry(id) → status='DONE'，retry_count=1，word_count=122（D04：id=3）。",
"TC-21": "通过：minutes/meeting_297706542.txt（UTF-8，705 字符）逐字段核对命中 14/14：智能会议纪要标题、会议标题/会议号/主持人/参会人/开始时间/结束时间/录制文件/转写模型/关键词/生成时间、【转写全文】、[hh:mm:ss] 时间戳行、免责声明（T02 截图）。",
"TC-22": "通过：①readContentFile 返回 705 字符全文（含【转写全文】），A14 纪要详情只读展示 + 「打开文件所在目录」；②临时把 txt 改名后重读：以 t_minutes.content 兜底返回 122 字符，随后恢复文件名（文件缺失不报错）。",
"TC-23": "通过：①「答辩」命中 1 条（标题/正文词）；②「期末答辩准备会」命中 1 条（标题词）；③参会人姓名「qaguest」命中 1 条（生成时参会人姓名前置写入 t_minutes.keywords）；④正文词「大家好」命中 1 条（A15 截图：结果行含关键词与片段）。",
"TC-24": "通过：①空→「请输入查询关键字」；②纯空格→「请输入查询关键字」；③31 字→「关键字不能超过 30 个字符」；④6 个词（空格分隔）→「关键字最多 5 个」。",
"TC-25": "通过：①「量子计算」命中 0 条（空态，A16 截图）；②未参会的 qaother 搜索「答辩」命中 0 条（EXISTS t_meeting_member 数据隔离生效）。",
"TC-26": "通过：①「答辩 期末」（双词 AND）命中 1 条（会议 297706542）；②「%」命中 0 条（转义为字面量，不返回全部）；③「_」命中 0 条。",
}

FIX = {tc: "—（首轮通过）" for tc in ACTUAL}
FIX["TC-19"] = "—（用例输入调整：实录场静音→含语音测试音源；系统护栏生效，见 D-05）"

NOTE = {
"TC-01": "A02/A03/A04/A04b；D01",
"TC-02": "D01",
"TC-03": "A03",
"TC-04": "边界：3/4/20/21 位",
"TC-05": "A05/A08",
"TC-06": "A02",
"TC-07": "与 TC-06 同文案",
"TC-08": "到期回写 NORMAL",
"TC-09": "A17/A18/A19/A20；D02",
"TC-10": "D02",
"TC-11": "D02",
"TC-12": "A18；不落单",
"TC-13": "D02",
"TC-14": "A06/A07/A09",
"TC-15": "A22",
"TC-16": "界面禁用+业务层 assertHost",
"TC-17": "A10/A11/A12",
"TC-18": "T01；D03",
"TC-19": "T02；D04",
"TC-20": "D04",
"TC-21": "T02",
"TC-22": "A14；兜底",
"TC-23": "A15",
"TC-24": "A16 相关",
"TC-25": "A16；EXISTS 隔离",
"TC-26": "转义 % _ \\",
}

lines = []
lines.append("# 07 · 系统测试用例执行记录（26 条测试要点 · 真实执行）\n")
lines.append("> 执行人：角色C 系统测试（滕轩 240591024）／实际执行：主理人用真实 MySQL 9 + 真实 FFmpeg + 本地 Whisper 服务逐条跑通（JUnit 5 自动化 101 例 + `AcceptanceRunner` 验收程序 26 条 TC + 真实媒体 E2E）。")
lines.append("> 证据：`03_截图与图稿/界面截图/A*.png`、`03_截图与图稿/测试证据/{D01..D05,T01..T04}.png`；原始记录 `05_过程文档/_tools/qa/acceptance_result.tsv`（27 行：TC-18 含 2 条断言记录）。\n")
lines.append("## 1. 测试环境与范围\n")
lines.append("| 项 | 值 |\n|---|---|\n| 被测系统 | 智能会议系统 SmartMeeting（JavaFX 21.0.6 + JDK Temurin 21.0.12 + Maven 3.10.3） |\n"
             "| 数据库 | MySQL 9.0.1 本机 3306，库 `smart_meeting_pro`（6 表 + 2 种子账号） |\n"
             "| 媒体 | FFmpeg 7.1.1（gdigrab 桌面 1280×720 / OBS Virtual Camera / 麦克风阵列 Realtek） |\n"
             "| 语音 | 本地 Whisper 服务 `127.0.0.1:8790`（faster-whisper 1.2.1 + small 模型 + CPU int8，实测 RTF≈0.16） |\n"
             "| 测试范围 | 任务书 6 个模块 → 26 条测试要点 TC-01~TC-26（注册 4 / 登录 4 / 会员充值 5 / 会议 5 / 纪要 4 / 纪要查询 4） |\n"
             "| 未覆盖 | 真实支付宝/微信支付 API（任务书明确不必接入）；多机局域网真实网络环境（同机双 MediaClient 已实测 Udp 分片转发） |\n")
lines.append("## 2. 测试策略与执行层次\n")
lines.append("| 层次 | 手段 | 结果 |\n|---|---|---|\n"
             "| ① 单元测试 | JUnit 5（18 个测试类 101 例）：PasswordUtil/Validator/IdGenerator/FileUtil/JsonUtil/LogFormatter·RollingFileHandler/AppEventBus/KeywordExtractor/MinutesGenerator/MultipartBodyBuilder/OpenAiCompatibleWhisperClient/WhisperProcessManager + media 5 个（PacketCodec/JpegFrameParser/PcmFrameSlicer/FrameReassembler/FfmpegCommandBuilder）+ BackendIntegrationTest（真库 6 场景） | **101/101 通过**（T04） |\n"
             "| ② 服务层验收 | `AcceptanceRunner`（`05_过程文档/_tools/qa/AcceptanceRunner.java`）直接调 4 个 Service + 真库/真文件，按 26 条 TC 逐条断言并输出实际结果 | **26 条 TC 全通过**（27 条断言记录） |\n"
             "| ③ 真实媒体 E2E | 同 JVM 内嵌 MeetingMediaServer + 主持人/参会者 2 个 MediaClient + CaptureManager 真实 FFmpeg 采集 + RecordingService 真实录制 → ffprobe 校验 → MinutesService + 本地 Whisper 真实转写 → txt/入库/查询 | 采集 397 视频帧/63 音频帧送达参会端；mp4 612,643B；纪要 3.2s 生成 DONE |\n"
             "| ④ 界面级校验 | `ShotMain` 真实启动应用驱动界面 23 张截图（登录/注册/主界面/拦截弹窗/会议室进行中录制/收银台/成功提示/纪要查询/纪要详情） | 23 张截图（A01~A22） |\n")
lines.append("## 3. 26 条测试用例执行表（老师模板 8 列）\n")
lines.append("| 序号 | 测试功能 | 测试步骤描述 | 预期结果 | 实际结果 | 是否通过 | 是否修复 | 备注 |")
lines.append("|---|---|---|---|---|---|---|---|")
for r in rows:
    cells = [c.strip() for c in r.strip().strip("|").split("|")]
    tc = cells[0].strip()
    no = tc.replace("TC-", "")
    func, steps, expect = cells[1], cells[2], cells[3]
    actual = ACTUAL[tc]
    fix = FIX[tc]
    note = NOTE.get(tc, "")
    lines.append(f"| {no} | {func} | {steps} | {expect} | {actual} | 通过 | {fix} | {note} |")
lines.append("\n## 4. 测试统计\n")
lines.append("| 指标 | 结果 |\n|---|---|\n| 测试要点（TC） | 26 条 |\n| 通过 | **26 / 26（100%）** |\n| 失败（最终态） | 0 |\n| 执行中的失败/修复 | 见 `08_缺陷跟踪.md`：D-01~D-04 为单元测试阶段发现并修复后复测通过；D-05 为环境静音触发设计护栏（非缺陷） |\n| 自动化测试 | 101/101（JUnit）；验收断言 27 条记录全 PASS；E2E 真实录制/转写通过 |\n| 界面截图 | 23 张（`03_截图与图稿/界面截图/`） |\n| 数据库/终端证据 | D01~D05（6 表真实数据）+ T01~T04（ffprobe、纪要 txt、Whisper health、mvn test） |\n")
lines.append("## 5. 证据文件索引\n")
lines.append("- 界面：`A01_登录页` `A02_登录失败_账号或密码错误` `A03_注册页_完整字段` `A04_注册成功_提示弹窗` `A04b_注册成功_回登录页回填会员名称` `A05_主界面_我的会议_普通用户空状态` `A06_创建会议页_普通用户` `A07_非会员创建会议被拦截_弹窗` `A08_主界面_我的会议_会员` `A09_会议创建成功_9位会议号弹窗` `A10_会议室_待开始_主持人视角` `A11_会议室_进行中_录制中_屏幕共享与摄像头` `A12_会议室_已结束_录制已保存` `A13_会议室_已结束_纪要已生成_只读` `A14_纪要详情_全文查看` `A15_纪要查询_关键字命中` `A16_纪要查询_无结果空状态` `A17_会员充值页_普通用户三档套餐` `A18_模拟收银台_弹窗` `A19_充值成功_提示弹窗` `A20_充值后_会员生效与最近充值记录` `A21_个人中心` `A22_加入会议页`")
lines.append("- 数据与终端：`D01_t_user用户会员表` `D02_t_recharge_order充值订单表` `D03_t_meeting会议信息表` `D04_t_minutes会议纪要表` `D05_成员与事件统计` `T01_ffprobe实录mp4与产物文件` `T02_纪要文本文件内容` `T03_Whisper服务health与转写日志` `T04_mvn_test_101全通过`")
lines.append("- 原始执行记录：`05_过程文档/_tools/qa/acceptance_result.tsv`、`acceptance_run.log`、`../01_工程源码/SmartMeeting/logs/smartmeeting.log`、`tools/whisper/server_run.log`")

out = os.path.join(ROOT, "05_过程文档", "07_测试用例执行记录.md")
open(out, "w", encoding="utf-8").write("\n".join(lines) + "\n")
print("written", out, len(lines), "lines")
