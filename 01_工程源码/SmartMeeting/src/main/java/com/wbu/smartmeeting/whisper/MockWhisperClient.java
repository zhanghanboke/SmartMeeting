package com.wbu.smartmeeting.whisper;

import com.wbu.smartmeeting.model.TranscribeResult;
import com.wbu.smartmeeting.model.TranscriptionSegment;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.ErrorCode;

import java.nio.file.Path;
import java.util.List;

/**
 * Mock 转写客户端（{@code whisper.provider=mock} 或单元测试用）：不联网、不读文件，返回固定中文文本与分段。
 *
 * <p>用于演示“转写失败重试/纪要模板/查询链路”时不需要等真实模型；报告须注明该模式为模拟数据。</p>
 */
public class MockWhisperClient implements WhisperClient {

    public static final String MOCK_TEXT =
            "大家好，今天我们评审一下项目进度。首先请张涵说一下会议模块的实现情况，然后请秦永双补充需求分析和数据模型，"
                    + "最后滕轩准备系统测试用例。会议记录已经通过本地 Whisper 服务自动转写，关键结论请以录制文件为准。";

    private final String model;

    public MockWhisperClient() {
        this("mock");
    }

    public MockWhisperClient(String model) {
        this.model = model == null || model.isBlank() ? "mock" : model;
    }

    @Override
    public TranscribeResult transcribe(Path audioFile, String language) {
        if (audioFile == null) {
            throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, "录制文件不可用，无法转写");
        }
        List<TranscriptionSegment> segments = List.of(
                new TranscriptionSegment(0L, 4200L, "大家好，今天我们评审一下项目进度。"),
                new TranscriptionSegment(4200L, 9800L, "首先请张涵说一下会议模块的实现情况，然后请秦永双补充需求分析和数据模型，"),
                new TranscriptionSegment(9800L, 15000L, "最后滕轩准备系统测试用例。会议记录已经通过本地 Whisper 服务自动转写，关键结论请以录制文件为准。"));
        return new TranscribeResult(MOCK_TEXT, 1L, model, segments);
    }

    @Override
    public boolean health() {
        return true;
    }

    @Override
    public String model() {
        return model;
    }
}
