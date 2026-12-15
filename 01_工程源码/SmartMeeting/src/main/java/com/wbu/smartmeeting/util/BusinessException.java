package com.wbu.smartmeeting.util;

/**
 * 业务异常：{@link ErrorCode} + 中文提示。
 *
 * <p>约定：{@code getMessage()} 可直接展示给用户；数据库/SQL 细节只进日志，不放进 message。
 * 界面最外层统一 {@code catch (BusinessException e) -> FxUtil.errorAlert(e.getMessage())}。</p>
 */
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode == null ? null : errorCode.getDefaultMessage(), null);
    }

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode, message, null);
    }

    public BusinessException(ErrorCode errorCode, String message, Throwable cause) {
        super(resolveMessage(errorCode, message), cause);
        this.errorCode = errorCode == null ? ErrorCode.INVALID_PARAM : errorCode;
    }

    private static String resolveMessage(ErrorCode errorCode, String message) {
        if (message != null && !message.isBlank()) {
            return message;
        }
        return errorCode == null ? "业务处理失败" : errorCode.getDefaultMessage();
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    /** 错误码字符串（= ErrorCode 常量名）。 */
    public String getCode() {
        return errorCode.name();
    }

    public boolean is(ErrorCode code) {
        return errorCode == code;
    }
}
