package com.wbu.smartmeeting.app;

import com.wbu.smartmeeting.media.capture.DeviceDetector;
import com.wbu.smartmeeting.ui.ViewNavigator;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.FxUtil;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * JavaFX 应用入口（由 {@code Main} 反射加载并 {@code Application.launch}）。
 *
 * <p>生命周期：
 * <ul>
 *   <li>{@link #init()}：启动装配 —— {@code AppContext.init()}（建目录 + 探数据库）、
 *       {@code MediaServerBootstrap.tryStart()}（尝试内嵌媒体服务，端口被占则降级客户端）、
 *       {@code recoverAbnormalMeetings()}（启动兜底，裁决 A15）、FFmpeg 自检；全部兜底不抛。</li>
 *   <li>{@link #start(Stage)}：显示登录页（{@link ViewNavigator} 负责登录/注册/主界面切换）。</li>
 *   <li>{@link #stop()}：释放资源 —— 仅当本进程是媒体宿主才停媒体服务，再关 AppContext（纪要线程池 + Whisper 子进程）。</li>
 * </ul>
 * </p>
 */
public final class SmartMeetingApp extends Application {

    private static final Logger LOG = AppLogger.getLogger(SmartMeetingApp.class);

    private boolean dbOk;
    private boolean ffmpegOk = true;
    private int recovered;
    private MediaServerBootstrap.Info mediaInfo = new MediaServerBootstrap.Info(false, "127.0.0.1", 9527, 9528);

    @Override
    public void init() {
        long start = System.currentTimeMillis();
        try {
            dbOk = AppContext.init();
        } catch (Throwable t) {
            dbOk = false;
            LOG.log(Level.SEVERE, "AppContext 初始化失败：" + t.getMessage(), t);
        }
        try {
            mediaInfo = MediaServerBootstrap.tryStart();
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "媒体服务启动引导异常（降级为客户端模式）：" + t.getMessage(), t);
            try {
                mediaInfo = MediaServerBootstrap.current();
            } catch (Throwable ignored) {
                // 保持默认 Info
            }
        }
        try {
            recovered = AppContext.getInstance().getMeetingService().recoverAbnormalMeetings();
        } catch (Throwable t) {
            recovered = 0;
            LOG.log(Level.WARNING, "启动兜底扫描异常会议失败：" + t.getMessage(), t);
        }
        // H1：启动自动补生成 —— 已结束、录制有效（SAVED）但 t_minutes 无记录的会议，立即触发纪要生成（后台线程，不阻塞启动）
        try {
            List<String> need = AppContext.getInstance().getMeetingService().listEndedSavedWithoutMinutes();
            int triggered = 0;
            for (String no : need) {
                try {
                    AppContext.getInstance().getMinutesService().generateAsync(no);
                    triggered++;
                } catch (RuntimeException e) {
                    LOG.warning("启动补生成纪要提交失败 meetingNo=" + no + "：" + e.getMessage());
                }
            }
            if (triggered > 0) {
                LOG.info("启动补生成纪要已提交：" + triggered + " 场（录制有效但无纪要记录）");
            }
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "启动补生成纪要扫描失败：" + t.getMessage(), t);
        }
        try {
            ffmpegOk = DeviceDetector.ffmpegAvailable();
        } catch (Throwable t) {
            ffmpegOk = true; // 自检本身失败不阻断启动
        }
        LOG.info("启动装配完成：数据库=" + (dbOk ? "已连接" : "未连接")
                + "，媒体服务=" + mediaInfo.describe()
                + "，异常会议兜底=" + recovered + " 场"
                + "，ffmpeg=" + (ffmpegOk ? "可用" : "未找到")
                + "，启动耗时=" + (System.currentTimeMillis() - start) + "ms");
    }

    @Override
    public void start(Stage primaryStage) {
        ViewNavigator.get().start(primaryStage, dbOk, mediaInfo);
        Platform.runLater(() -> {
            if (recovered > 0) {
                FxUtil.infoAlert("启动兜底", "检测到 " + recovered + " 场会议异常中断，已自动结束；"
                        + "录制文件按「存在且 >50KB」校验回写为已保存/失败。");
            }
            if (!ffmpegOk) {
                FxUtil.infoAlert("FFmpeg 不可用", "未找到 ffmpeg，请配置 ffmpeg.path。\n"
                        + "媒体采集与录制功能不可用；登录、会员充值、纪要查询等其余功能照常。");
            }
        });
    }

    @Override
    public void stop() {
        LOG.info("应用退出：释放媒体服务、纪要线程池与 Whisper 子进程");
        try {
            MediaServerBootstrap.stopIfEmbedded();
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "停止媒体服务失败：" + t.getMessage(), t);
        }
        try {
            AppContext.getInstance().shutdown();
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "关闭 AppContext 失败：" + t.getMessage(), t);
        }
    }
}
