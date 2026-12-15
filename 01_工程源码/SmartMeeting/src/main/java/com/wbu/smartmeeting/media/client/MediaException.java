package com.wbu.smartmeeting.media.client;

/** 媒体子系统自己的运行时异常（带错误码，便于 UI 区分提示）。 */
public class MediaException extends RuntimeException {

    private final String code;

    public MediaException(String code, String message) {
        super(message);
        this.code = code;
    }

    public MediaException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
