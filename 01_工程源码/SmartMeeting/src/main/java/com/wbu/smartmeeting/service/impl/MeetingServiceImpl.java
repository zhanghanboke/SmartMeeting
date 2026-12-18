package com.wbu.smartmeeting.service.impl;

import com.wbu.smartmeeting.app.AppEventBus;
import com.wbu.smartmeeting.dao.MeetingDao;
import com.wbu.smartmeeting.dao.MeetingEventDao;
import com.wbu.smartmeeting.dao.MeetingMemberDao;
import com.wbu.smartmeeting.dao.UserDao;
import com.wbu.smartmeeting.event.MeetingChangedEvent;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingEvent;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.dto.CreateMeetingRequest;
import com.wbu.smartmeeting.model.enums.EventType;
import com.wbu.smartmeeting.model.enums.MeetingRole;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.model.enums.RecordingStatus;
import com.wbu.smartmeeting.service.MeetingService;
import com.wbu.smartmeeting.service.UserService;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.DateUtil;
import com.wbu.smartmeeting.util.ErrorCode;
import com.wbu.smartmeeting.util.FileUtil;
import com.wbu.smartmeeting.util.IdGenerator;
import com.wbu.smartmeeting.util.Validator;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 会议服务实现（状态机 + 成员 + 录制落盘 + 启动兜底）。
 *
 * <p>状态机：{@code SCHEDULED -> ONGOING -> ENDED}（非法迁移抛 {@code MEETING_STATE_INVALID}）。
 * 权限：START / END 仅主持人（{@code FORBIDDEN}）。</p>
 */
public class MeetingServiceImpl implements MeetingService {

    private static final Logger LOG = AppLogger.getLogger(MeetingServiceImpl.class);

    /** 会议号查重最大重试次数（01 §3.4）。 */
    private static final int MEETING_NO_MAX_RETRY = 5;

    /** 录制的默认相对路径模板。 */
    private static final String RECORDING_PATH_TEMPLATE = "recordings/meeting_%s.mp4";

    /** 合法状态迁移表（不可变）。 */
    private static final Map<MeetingStatus, Set<MeetingStatus>> TRANSITIONS = new EnumMap<>(MeetingStatus.class);

    static {
        TRANSITIONS.put(MeetingStatus.SCHEDULED, EnumSet.of(MeetingStatus.ONGOING));
        TRANSITIONS.put(MeetingStatus.ONGOING, EnumSet.of(MeetingStatus.ENDED));
        TRANSITIONS.put(MeetingStatus.ENDED, EnumSet.noneOf(MeetingStatus.class));
    }

    private final MeetingDao meetingDao;
    private final MeetingMemberDao memberDao;
    private final MeetingEventDao eventDao;
    private final UserDao userDao;
    private final UserService userService;

    public MeetingServiceImpl(MeetingDao meetingDao, MeetingMemberDao memberDao, MeetingEventDao eventDao,
                              UserDao userDao, UserService userService) {
        this.meetingDao = meetingDao;
        this.memberDao = memberDao;
        this.eventDao = eventDao;
        this.userDao = userDao;
        this.userService = userService;
    }

    // ------------------------------------------------------------ 创建

    @Override
    public Meeting createMeeting(CreateMeetingRequest request, long hostUserId) {
        return createMeeting(request == null ? null : request.title(), hostUserId);
    }

    @Override
    public Meeting createMeeting(String title, long hostUserId) {
        User host = userDao.findById(hostUserId);
        if (host == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, "用户不存在");
        }
        if (!userService.isValidMember(host)) {
            // 裁决 A12：仅有效会员可创建会议，界面据 MEMBER_REQUIRED 引导去充值
            throw new BusinessException(ErrorCode.MEMBER_REQUIRED, ErrorCode.MEMBER_REQUIRED.getDefaultMessage());
        }
        String cleanTitle = Validator.validateTitle(title);

        LocalDateTime now = DateUtil.now();
        Meeting meeting = new Meeting();
        meeting.setTitle(cleanTitle);
        meeting.setHostUserId(hostUserId);
        meeting.setStatus(MeetingStatus.SCHEDULED);
        meeting.setRecordingStatus(RecordingStatus.NONE);
        meeting.setAbnormalFlag(0);
        meeting.setCreateTime(now);

        // 生成不重复的 9 位会议号：直接靠唯一键 + insertIfAbsent 自愈（最多 5 次），不用“先查后插”避免并发撞号
        String meetingNo = null;
        for (int attempt = 1; attempt <= MEETING_NO_MAX_RETRY; attempt++) {
            String candidate = IdGenerator.meetingNo();
            meeting.setMeetingNo(candidate);
            meeting.setId(null);
            if (meetingDao.insertIfAbsent(meeting)) {
                meetingNo = candidate;
                break;
            }
            LOG.warning("会议号撞号，重试第 " + attempt + " 次：" + candidate);
        }
        if (meetingNo == null) {
            throw new BusinessException(ErrorCode.DB_ERROR, "会议号生成失败，请重试");
        }

        memberDao.insertOrUpdate(meeting.getId(), meetingNo, hostUserId, MeetingRole.HOST, now);
        addEvent(meeting, EventType.CREATED, hostUserId, "创建会议：标题=" + cleanTitle + "，主持人=" + host.getMemberName(), now);
        AppEventBus.getInstance().publish(new MeetingChangedEvent(meetingNo, MeetingChangedEvent.CREATED));
        LOG.info("创建会议成功：meetingNo=" + meetingNo + ", title=" + cleanTitle + ", host=" + host.getMemberName());
        return meeting;
    }

    // ------------------------------------------------------------ 加入 / 离开

    @Override
    public Meeting joinByNo(String meetingNo, long userId) {
        String no = Validator.trim(meetingNo);
        Validator.validateMeetingNo(no);
        Meeting meeting = requireMeeting(no);
        if (meeting.getStatus() == MeetingStatus.ENDED) {
            throw new BusinessException(ErrorCode.MEETING_STATE_INVALID, "该会议已结束，无法加入");
        }
        User user = userDao.findById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, "用户不存在");
        }
        LocalDateTime now = DateUtil.now();
        boolean inserted = memberDao.insertOrUpdate(meeting.getId(), no, userId, MeetingRole.PARTICIPANT, now);
        if (inserted) {
            addEvent(meeting, EventType.JOIN, userId, "加入会议：" + user.getMemberName(), now);
        } else {
            LOG.info("重复加入（幂等，仅清 leave_time）：meetingNo=" + no + ", memberName=" + user.getMemberName());
        }
        AppEventBus.getInstance().publish(new MeetingChangedEvent(no, MeetingChangedEvent.JOIN));
        return meeting;
    }

    @Override
    public Meeting leave(String meetingNo, long userId) {
        Meeting meeting = requireMeeting(Validator.trim(meetingNo));
        LocalDateTime now = DateUtil.now();
        memberDao.updateLeave(meeting.getId(), userId, now);
        addEvent(meeting, EventType.LEAVE, userId, "离开会议", now);
        AppEventBus.getInstance().publish(new MeetingChangedEvent(meeting.getMeetingNo(), MeetingChangedEvent.LEAVE));
        LOG.info("离开会议：meetingNo=" + meeting.getMeetingNo() + ", userId=" + userId);
        return meeting;
    }

    // ------------------------------------------------------------ 开始 / 结束

    @Override
    public Meeting start(String meetingNo, long operatorId) {
        Meeting meeting = requireMeeting(Validator.trim(meetingNo));
        assertHost(meeting, operatorId);
        assertTransition(meeting.getStatus(), MeetingStatus.ONGOING);

        LocalDateTime now = DateUtil.now();
        // 并发保护：用 CAS（WHERE status='SCHEDULED'）保证同一时刻只有一个线程能把会议置为 ONGOING
        int updated = meetingDao.casStart(meeting.getId(), now);
        if (updated == 0) {
            throw concurrentStateConflict(meeting.getId(), MeetingStatus.ONGOING, "onStart");
        }
        meeting.setActualStartTime(now);
        meeting.setStatus(MeetingStatus.ONGOING);

        addEvent(meeting, EventType.START, operatorId, "会议开始", now);
        AppEventBus.getInstance().publish(new MeetingChangedEvent(meeting.getMeetingNo(), MeetingChangedEvent.START));
        LOG.info("会议开始：meetingNo=" + meeting.getMeetingNo() + ", startTime=" + DateUtil.format(now));
        return meeting;
    }

    @Override
    public Meeting end(String meetingNo, long operatorId) {
        Meeting meeting = requireMeeting(Validator.trim(meetingNo));
        assertHost(meeting, operatorId);
        assertTransition(meeting.getStatus(), MeetingStatus.ENDED);

        LocalDateTime now = DateUtil.now();
        int durationSec = 0;
        if (meeting.getActualStartTime() != null) {
            durationSec = (int) Math.max(0L, Duration.between(meeting.getActualStartTime(), now).getSeconds());
        }
        // 并发保护：CAS（WHERE status='ONGOING'），并发双击只会有一次成功
        int updated = meetingDao.casEnd(meeting.getId(), now, durationSec);
        if (updated == 0) {
            throw concurrentStateConflict(meeting.getId(), MeetingStatus.ENDED, "onEnd");
        }
        meeting.setActualEndTime(now);
        meeting.setDurationSec(durationSec);
        meeting.setStatus(MeetingStatus.ENDED);

        addEvent(meeting, EventType.END, operatorId,
                "会议结束：时长=" + DateUtil.formatDuration(durationSec) + "，录制状态="
                        + (meeting.getRecordingStatus() == null ? RecordingStatus.NONE.name() : meeting.getRecordingStatus().name()),
                now);
        AppEventBus.getInstance().publish(new MeetingChangedEvent(meeting.getMeetingNo(), MeetingChangedEvent.END));
        LOG.info("会议结束：meetingNo=" + meeting.getMeetingNo() + ", endTime=" + DateUtil.format(now)
                + ", duration=" + DateUtil.formatDuration(durationSec));
        return meeting;
    }

    /**
     * CAS 未命中（0 行）时重读最新状态，按状态机给出准确文案：
     * 已被别人推到 ONGOING/ENDED → assertTransition 抛「会议已在进行中 / 已结束」；状态仍是起点说明发生了异常并发 → 刷新重试。
     */
    private BusinessException concurrentStateConflict(long meetingId, MeetingStatus target, String op) {
        Meeting fresh = meetingDao.findById(meetingId);
        if (fresh == null) {
            return new BusinessException(ErrorCode.MEETING_NOT_FOUND, "会议号不存在，请检查后重试");
        }
        MeetingStatus current = fresh.getStatus();
        LOG.warning("CAS 并发冲突（" + op + "）：meetingId=" + meetingId + "，库里当前状态=" + current + "，目标=" + target);
        Set<MeetingStatus> allowed = TRANSITIONS.getOrDefault(current, Set.of());
        if (allowed.contains(target)) {
            // 状态看起来仍是允许迁移的起点却 0 行：异常并发（如外部脚本改动），提示刷新重试
            return new BusinessException(ErrorCode.MEETING_STATE_INVALID, "会议状态已变化，请刷新后重试");
        }
        try {
            assertTransition(current, target);
        } catch (BusinessException e) {
            return e;
        }
        return new BusinessException(ErrorCode.MEETING_STATE_INVALID, "会议状态已变化，请刷新后重试");
    }

    // ------------------------------------------------------------ 查询

    @Override
    public List<MeetingMember> listMembers(String meetingNo) {
        Meeting meeting = requireMeeting(Validator.trim(meetingNo));
        return memberDao.listByMeeting(meeting.getId());
    }

    @Override
    public Meeting findByNo(String meetingNo) {
        return requireMeeting(Validator.trim(meetingNo));
    }

    @Override
    public Meeting findById(long meetingId) {
        Meeting meeting = meetingDao.findById(meetingId);
        if (meeting == null) {
            throw new BusinessException(ErrorCode.MEETING_NOT_FOUND, "会议号不存在，请检查后重试");
        }
        return meeting;
    }

    @Override
    public List<Meeting> listByUser(long userId) {
        return meetingDao.listByUser(userId);
    }

    @Override
    public List<String> listEndedSavedWithoutMinutes() {
        return meetingDao.listEndedSavedWithoutMinutes();
    }

    // ------------------------------------------------------------ 录制 / 兜底

    @Override
    public void markRecording(String meetingNo, RecordingStatus status, String relPath, long sizeBytes, int durationSec) {
        Meeting meeting = requireMeeting(Validator.trim(meetingNo));
        LocalDateTime now = DateUtil.now();
        RecordingStatus safeStatus = status == null ? RecordingStatus.NONE : status;
        meetingDao.updateRecording(meeting.getId(), relPath,
                sizeBytes > 0 ? sizeBytes : null, safeStatus, durationSec >= 0 ? durationSec : null);

        EventType eventType = switch (safeStatus) {
            case RECORDING -> EventType.RECORD_START;
            case SAVED -> EventType.RECORD_STOP;
            case FAILED -> EventType.RECORD_FAILED;
            default -> null;
        };
        if (eventType != null) {
            addEvent(meeting, eventType, null, "录制状态=" + safeStatus.name()
                    + (relPath == null ? "" : "，文件=" + relPath)
                    + (sizeBytes > 0 ? "，大小=" + sizeBytes + " 字节" : ""), now);
        }
        AppEventBus.getInstance().publish(new MeetingChangedEvent(meeting.getMeetingNo(), MeetingChangedEvent.RECORDING));
        LOG.info("录制状态回写：meetingNo=" + meeting.getMeetingNo() + ", status=" + safeStatus.name()
                + ", path=" + relPath + ", size=" + sizeBytes + ", durationSec=" + durationSec);
    }

    @Override
    public int recoverAbnormalMeetings() {
        List<Meeting> ongoingList = meetingDao.listOngoing();
        if (ongoingList.isEmpty()) {
            return 0;
        }
        LocalDateTime now = DateUtil.now();
        int count = 0;
        int usable = 0;
        for (Meeting meeting : ongoingList) {
            int durationSec = 0;
            if (meeting.getActualStartTime() != null) {
                durationSec = (int) Math.max(0L, Duration.between(meeting.getActualStartTime(), now).getSeconds());
            }
            String relPath = meeting.getRecordingPath();
            if (relPath == null || relPath.isBlank()) {
                relPath = String.format(RECORDING_PATH_TEMPLATE, meeting.getMeetingNo());
            }
            long size = 0L;
            boolean fileUsable = false;
            try {
                Path file = FileUtil.resolveSafe(relPath);
                size = FileUtil.sizeOf(file);
                fileUsable = size > FileUtil.MIN_RECORDING_BYTES;
            } catch (BusinessException e) {
                LOG.warning("启动兜底：录制路径非法，按不可用处理：" + relPath + " -> " + e.getMessage());
            }
            RecordingStatus recStatus = fileUsable ? RecordingStatus.SAVED : RecordingStatus.FAILED;
            meetingDao.markAbnormalFinished(meeting.getId(), now, durationSec, recStatus,
                    fileUsable ? size : null, fileUsable ? relPath : null);

            addEvent(meeting, EventType.RECOVERED, null,
                    "启动兜底：上次会议异常中断，自动置为已结束；录制文件"
                            + (fileUsable ? "可用（" + size + " 字节）" : "不可用（按录制失败处理）"), now);
            AppEventBus.getInstance().publish(new MeetingChangedEvent(meeting.getMeetingNo(), MeetingChangedEvent.RECOVERED));
            count++;
            if (fileUsable) {
                usable++;
            }
        }
        LOG.info("启动兜底完成：处理 " + count + " 场异常中断会议，其中 " + usable + " 场录制文件可用");
        return count;
    }

    @Override
    public void assertHost(String meetingNo, long userId) {
        assertHost(requireMeeting(Validator.trim(meetingNo)), userId);
    }

    // ------------------------------------------------------------ 内部辅助

    private void assertHost(Meeting meeting, long userId) {
        if (meeting.getHostUserId() == null || meeting.getHostUserId() != userId) {
            LOG.warning("越权拦截：meetingNo=" + meeting.getMeetingNo() + ", operatorId=" + userId
                    + ", hostUserId=" + meeting.getHostUserId());
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅会议主持人可执行该操作");
        }
    }

    /** 按会议号取会议，不存在抛 MEETING_NOT_FOUND。 */
    private Meeting requireMeeting(String meetingNo) {
        if (meetingNo == null || meetingNo.isBlank()) {
            throw new BusinessException(ErrorCode.MEETING_NOT_FOUND, "会议号不存在，请检查后重试");
        }
        Meeting meeting = meetingDao.findByNo(meetingNo);
        if (meeting == null) {
            throw new BusinessException(ErrorCode.MEETING_NOT_FOUND, "会议号不存在，请检查后重试");
        }
        return meeting;
    }

    /** 状态机校验：非法迁移抛 MEETING_STATE_INVALID，并给出贴合场景的中文提示。 */
    private void assertTransition(MeetingStatus from, MeetingStatus to) {
        MeetingStatus current = from == null ? MeetingStatus.SCHEDULED : from;
        Set<MeetingStatus> allowed = TRANSITIONS.getOrDefault(current, Set.of());
        if (allowed.contains(to)) {
            return;
        }
        String message;
        if (to == MeetingStatus.ENDED && current == MeetingStatus.SCHEDULED) {
            message = "会议尚未开始，无法结束会议";
        } else if (to == MeetingStatus.ENDED && current == MeetingStatus.ENDED) {
            message = "会议已结束，无需重复结束";
        } else if (to == MeetingStatus.ONGOING && current == MeetingStatus.ENDED) {
            message = "该会议已结束，无法开始";
        } else if (to == MeetingStatus.ONGOING && current == MeetingStatus.ONGOING) {
            message = "会议已在进行中，无需重复开始";
        } else {
            message = "会议当前状态（" + current.getLabel() + "）不允许该操作";
        }
        LOG.warning("非法状态迁移被拦截：" + current + " -> " + to);
        throw new BusinessException(ErrorCode.MEETING_STATE_INVALID, message);
    }

    /** 写会议事件（证据链）；写失败只记日志，绝不影响主流程。 */
    private void addEvent(Meeting meeting, EventType type, Long userId, String detail, LocalDateTime time) {
        try {
            eventDao.insert(new MeetingEvent(meeting.getId(), meeting.getMeetingNo(), type, userId, detail, time));
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "写会议事件失败（已忽略）：" + type + " -> " + e.getMessage(), e);
        }
    }
}
