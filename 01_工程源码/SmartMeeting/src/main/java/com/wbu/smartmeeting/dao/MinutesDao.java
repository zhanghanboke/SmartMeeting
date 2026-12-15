package com.wbu.smartmeeting.dao;

import com.wbu.smartmeeting.model.Minutes;

import java.util.List;

/**
 * {@code t_minutes} 数据访问接口。
 */
public interface MinutesDao {

    /**
     * 按 {@code meeting_id} upsert（1:1）：不存在则 INSERT，存在则 UPDATE（不改 create_time），返回主键并回填 {@code minutes.id}。
     */
    long upsert(Minutes minutes);

    Minutes findByMeetingNo(String meetingNo);

    Minutes findById(long minutesId);

    Minutes findByMeetingId(long meetingId);

    /**
     * 纪要查询（裁决 A8 / 架构 §7）。
     *
     * <p>口径：{@code status='DONE'} 且当前用户是该会议成员（{@code EXISTS t_meeting_member}）；
     * 每个关键字一组 {@code (title LIKE ? ESCAPE '\' OR content LIKE ? ESCAPE '\' OR keywords LIKE ? ESCAPE '\')}，
     * 组间 <b>AND</b>；{@code ORDER BY create_time DESC LIMIT 50}。</p>
     *
     * @param userId           当前用户ID（数据隔离）
     * @param keywordPatterns  已由 Service 转义 {@code \ % _} 并包成 {@code %词%} 的模式，1~5 个
     */
    List<Minutes> search(long userId, List<String> keywordPatterns);
}
