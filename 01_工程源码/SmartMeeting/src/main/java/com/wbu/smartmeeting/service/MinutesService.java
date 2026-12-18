package com.wbu.smartmeeting.service;

import com.wbu.smartmeeting.model.Minutes;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 会议纪要服务（会议纪要模块 + 会议纪要查询模块）。
 *
 * <p>生成流程（02 §6.3）：PENDING 落库 -> 后台单线程执行（ffmpeg 抽 16k 单声道 wav -> Whisper 转写 ->
 * 组装纪要文本 -> 写 minutes/meeting_{no}.txt -> DONE 落库）-> 发 {@code MinutesReadyEvent} / {@code MinutesFailedEvent}。
 * 失败只把状态置 FAILED 并写 error_msg，不抛给调用方（界面订阅事件即可）。</p>
 */
public interface MinutesService {

    /**
     * 会议结束后触发生成（幂等/去重）：
     * 已 DONE 直接返回该纪要（不覆盖，重生成请用 {@link #retry(long, long)}）；
     * 同一会议已有任务在跑则返回同一个 Future，不重复执行。
     *
     * @return 完成时给出最终纪要（status = DONE 或 FAILED，含 errorMsg）；Future 不会异常完成
     */
    CompletableFuture<Minutes> generateAsync(String meetingNo);

    /**
     * 重新生成（仅会议主持人）。默认 {@code force=true}（界面已二次确认“将覆盖已有纪要”）。
     * 成功后覆盖 txt 与 content、retry_count+1；重跑仍失败则保留旧文件与旧内容，只把状态置 FAILED 并报原因。
     */
    CompletableFuture<Minutes> retry(long minutesId, long operatorId);

    /** 重新生成：{@code force=false} 时对已 DONE 的纪要拒绝（避免误覆盖）。 */
    CompletableFuture<Minutes> retry(long minutesId, long operatorId, boolean force);

    /**
     * 关键字查询（裁决 A8）：数据隔离（仅本人主持/参加的会议）+ 多词 AND + 转义 {@code \ % _} + LIMIT 50。
     *
     * @throws com.wbu.smartmeeting.util.BusinessException INVALID_PARAM：空关键字「请输入查询关键字」/
     *         超 30 字「关键字不能超过 30 个字符」/ 超 5 词「关键字最多 5 个」
     */
    List<Minutes> search(long userId, String keyword);

    /**
     * 最近纪要（未输入关键字时的默认列表，2026-12-18 体验补强）：仅本人主持/参加的、{@code status='DONE'} 的纪要，
     * 按时间倒序取前 {@code limit} 条；数据隔离与排序同 {@link #search(long, String)}（{@code limit} 收敛到 1~50）。
     */
    List<Minutes> listRecent(long userId, int limit);

    /** 按会议号查纪要（未生成返回 null，由界面显示“尚未生成”）。 */
    Minutes findByMeetingNo(String meetingNo);

    /** 按主键查（不存在返回 null）。 */
    Minutes findById(long minutesId);

    /** 按会议ID查（不存在返回 null）。 */
    Minutes findByMeetingId(long meetingId);

    /**
     * 读纪要整篇文本（含抬头）：走 {@code FileUtil.resolveSafe} 白名单；文件丢失时若库里有 content 则以库中正文兜底，
     * 否则 {@code IO_ERROR("纪要文件不存在，无法读取")}。
     */
    String readContentFile(Minutes minutes);

    /** 某会议是否正在生成（界面禁用“重新生成”按钮用）。 */
    boolean isGenerating(String meetingNo);

    /** 停掉后台线程池（应用关闭时调用；幂等）。 */
    void shutdown();
}
