package com.wbu.smartmeeting.model.dto;

/**
 * 创建会议请求（仅会议主题；会议号由服务端生成）。
 *
 * @param title 会议主题（去首尾空格后 1~50 字符）
 */
public record CreateMeetingRequest(String title) {
}
