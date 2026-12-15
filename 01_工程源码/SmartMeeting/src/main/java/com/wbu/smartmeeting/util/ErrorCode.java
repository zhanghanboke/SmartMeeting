package com.wbu.smartmeeting.util;

/**
 * 统一错误码（19 个，按 02_系统架构设计.md §8.3）。
 *
 * <p>每个枚举带 {@code code}（英文常量名，信令 ERROR.code 与之一一对应）与 {@code defaultMessage}（可直接展示的中文）。</p>
 */
public enum ErrorCode {

    /** 参数不合法 */
    INVALID_PARAM("参数不合法，请检查输入"),
    /** 会员名称已被占用 */
    DUPLICATE_MEMBER_NAME("该会员名称已被注册，请更换"),
    /** 账号或密码错误（账号不存在与密码错误统一文案，防枚举） */
    AUTH_FAILED("账号或密码错误"),
    /** 未认证 / 登录态失效 */
    NOT_AUTHENTICATED("未登录或登录状态已失效"),
    /** 用户不存在 */
    USER_NOT_FOUND("用户不存在"),
    /** 非有效会员，功能被拦截（01 §3.4 固定文案：引导去充值） */
    MEMBER_REQUIRED("该功能仅会员可用，是否前往充值？"),
    /** 越权操作 */
    FORBIDDEN("仅会议主持人可执行该操作"),
    /** 会议号不存在 */
    MEETING_NOT_FOUND("会议号不存在，请检查后重试"),
    /** 会议状态不允许该迁移 */
    MEETING_STATE_INVALID("会议当前状态不允许该操作"),
    /** 重复加入 / 已在会议中 */
    ALREADY_IN_MEETING("您已在该会议中"),
    /** 数据库异常 */
    DB_ERROR("系统繁忙，请检查数据库连接后重试"),
    /** 文件读写异常 */
    IO_ERROR("文件读写失败，请稍后重试"),
    /** 网络异常 */
    NETWORK_ERROR("网络异常，请稍后重试"),
    /** 媒体服务不可达 */
    MEDIA_SERVER_UNAVAILABLE("无法连接会议媒体服务，请确认服务已启动"),
    /** 音视频设备不可用 */
    DEVICE_UNAVAILABLE("未检测到可用的音视频设备"),
    /** 录制失败 */
    RECORDING_FAILED("录制失败，请检查录制设备与磁盘空间"),
    /** Whisper 服务不可达 */
    WHISPER_UNAVAILABLE("无法连接转写服务，请确认本地 Whisper 服务已启动"),
    /** 转写失败 */
    TRANSCRIBE_FAILED("转写失败，请稍后重试"),
    /** 会议纪要不存在 */
    MINUTES_NOT_FOUND("会议纪要不存在");

    private final String code;
    private final String defaultMessage;

    ErrorCode(String defaultMessage) {
        this.code = name();
        this.defaultMessage = defaultMessage;
    }

    /** 错误码字符串（= 枚举常量名）。 */
    public String getCode() {
        return code;
    }

    /** 默认中文提示（可直接展示给用户）。 */
    public String getDefaultMessage() {
        return defaultMessage;
    }

    /** 按错误码字符串查枚举（找不到返回 null）。 */
    public static ErrorCode fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (ErrorCode c : values()) {
            if (c.code.equalsIgnoreCase(code.trim())) {
                return c;
            }
        }
        return null;
    }
}
