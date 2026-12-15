package com.wbu.smartmeeting.model;

import com.wbu.smartmeeting.model.enums.MinutesStatus;

import java.time.LocalDateTime;

/**
 * 会议纪要（表 {@code t_minutes}，与 {@code t_meeting} 1:1）。
 *
 * <p>字段口径：
 * <ul>
 *   <li>{@code content}：转写全文（含 {@code [hh:mm:ss]} 时间戳行），供关键字查询；</li>
 *   <li>{@code filePath}：{@code minutes/meeting_{会议号}.txt}，整篇含抬头 + 正文 + 免责行；</li>
 *   <li>{@code keywords}：英文逗号分隔，<b>最前面是主持人+参会人姓名</b>（支撑“按人名查”）。</li>
 * </ul>
 */
public class Minutes {

    private Long id;
    private Long meetingId;
    private String meetingNo;
    private String title;
    private String content;
    private String keywords;
    private String filePath;
    private Integer wordCount;
    private Integer transcribeMs;
    private String model;
    private MinutesStatus status = MinutesStatus.PENDING;
    private String errorMsg;
    private Integer retryCount = 0;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public Minutes() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getMeetingId() {
        return meetingId;
    }

    public void setMeetingId(Long meetingId) {
        this.meetingId = meetingId;
    }

    public String getMeetingNo() {
        return meetingNo;
    }

    public void setMeetingNo(String meetingNo) {
        this.meetingNo = meetingNo;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getKeywords() {
        return keywords;
    }

    public void setKeywords(String keywords) {
        this.keywords = keywords;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public Integer getWordCount() {
        return wordCount;
    }

    public void setWordCount(Integer wordCount) {
        this.wordCount = wordCount;
    }

    public Integer getTranscribeMs() {
        return transcribeMs;
    }

    public void setTranscribeMs(Integer transcribeMs) {
        this.transcribeMs = transcribeMs;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public MinutesStatus getStatus() {
        return status;
    }

    public void setStatus(MinutesStatus status) {
        this.status = status;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public void setErrorMsg(String errorMsg) {
        this.errorMsg = errorMsg;
    }

    public Integer getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(Integer retryCount) {
        this.retryCount = retryCount;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }

    public boolean isDone() {
        return status == MinutesStatus.DONE;
    }

    public boolean isFailed() {
        return status == MinutesStatus.FAILED;
    }

    @Override
    public String toString() {
        return "Minutes{id=" + id + ", meetingNo='" + meetingNo + "', title='" + title + "', status=" + status
                + ", wordCount=" + wordCount + "}";
    }
}
