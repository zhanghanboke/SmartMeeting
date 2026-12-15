package com.wbu.smartmeeting.media.capture;

import com.wbu.smartmeeting.media.MediaSettings;
import com.wbu.smartmeeting.media.MediaState;

import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * 三路采集的管家：按 {@link MediaState} 决定开/关哪一路，失败自动回退并上报实际状态。
 *
 * <p>用法（会议室控制器）：
 * <pre>
 *   CaptureManager cm = new CaptureManager(mediaClient);   // MediaClient 实现 FrameSink
 *   cm.setDeviceInfo(DeviceDetector.detect());             // 进会议室时探一次
 *   cm.updateState(new MediaState(true, true, true));      // 主持人开始会议后开三路
 *   cm.stopAll();                                          // 结束/离开
 * </pre>
 * 约定：**同一时刻只允许一方在本机发摄像头/麦克风**（单机双实例演示时参会者默认全关）。</p>
 */
public class CaptureManager {

    private static final Logger LOG = Logger.getLogger("media.capture");

    private final FrameSink sink;
    private final MediaState state = new MediaState();
    private final int screenFps;
    private final int screenWidth;
    private final int cameraWidth;

    private volatile MediaDeviceInfo deviceInfo = MediaDeviceInfo.empty();
    private volatile Consumer<String> errorListener = msg -> {
    };

    private ScreenCapture screenCapture;
    private CameraCapture cameraCapture;
    private MicCapture micCapture;

    public CaptureManager(FrameSink sink) {
        this.sink = sink;
        MediaSettings s = MediaSettings.get();
        this.screenFps = s.getInt("media.screen.fps", 8);
        this.screenWidth = s.getInt("media.screen.width", 1280);
        this.cameraWidth = s.getInt("media.camera.width", 640);
    }

    public void setDeviceInfo(MediaDeviceInfo info) {
        this.deviceInfo = info == null ? MediaDeviceInfo.empty() : info;
    }

    public MediaDeviceInfo deviceInfo() {
        return deviceInfo;
    }

    public void setErrorListener(Consumer<String> errorListener) {
        this.errorListener = errorListener == null ? msg -> {
        } : errorListener;
    }

    public MediaState state() {
        return state.copy();
    }

    /**
     * 目标状态 → 实际启停。幂等；设备不可用则该项自动置 false 并通过 errorListener 给出原因。
     */
    public synchronized void updateState(MediaState desired) {
        boolean wantScreen = desired.isScreen();
        boolean wantCamera = desired.isCamera();
        boolean wantMic = desired.isMic();

        // ---- 屏幕 ----
        if (wantScreen && !alive(screenCapture)) {
            ScreenCapture sc = new ScreenCapture(screenFps, screenWidth);
            sc.setListener(new MediaCaptureListener() {
                @Override
                public void onJpegFrame(byte[] jpeg) {
                    sink.sendScreenFrame(jpeg);
                }

                @Override
                public void onCaptureFailed(String deviceName, String message) {
                    handleFailure(0, deviceName, message);
                }
            });
            screenCapture = sc;
            sc.start();
        } else if (!wantScreen && screenCapture != null) {
            screenCapture.stop();
            screenCapture = null;
        }

        // ---- 摄像头 ----
        if (wantCamera) {
            if (!deviceInfo.cameraUsable()) {
                wantCamera = false;
                notifyError("未检测到摄像头，已关闭摄像头（仅屏幕共享）");
            } else if (!alive(cameraCapture)) {
                CameraCapture cc = new CameraCapture(deviceInfo.cameraName(), cameraWidth);
                cc.setListener(new MediaCaptureListener() {
                    @Override
                    public void onJpegFrame(byte[] jpeg) {
                        sink.sendCameraFrame(jpeg);
                    }

                    @Override
                    public void onCaptureFailed(String deviceName, String message) {
                        handleFailure(1, deviceName, message);
                    }
                });
                cameraCapture = cc;
                cc.start();
            }
        } else if (cameraCapture != null) {
            cameraCapture.stop();
            cameraCapture = null;
        }

        // ---- 麦克风 ----
        if (wantMic) {
            if (!deviceInfo.micUsable()) {
                wantMic = false;
                notifyError("未检测到麦克风，本次会议无音频");
            } else if (!alive(micCapture)) {
                MicCapture mc = new MicCapture(deviceInfo.micName());
                mc.setListener(new MediaCaptureListener() {
                    @Override
                    public void onPcmFrame(byte[] pcm) {
                        sink.sendAudioFrame(pcm);
                    }

                    @Override
                    public void onCaptureFailed(String deviceName, String message) {
                        handleFailure(2, deviceName, message);
                    }
                });
                micCapture = mc;
                mc.start();
            }
        } else if (micCapture != null) {
            micCapture.stop();
            micCapture = null;
        }

        // 三路都尝试完再一次性落状态（失败回调是异步的，稍后还会再 trim 一次）
        state.set(wantScreen, wantCamera, wantMic);
        sink.publishMediaState(wantScreen, wantCamera, wantMic);
    }

    /**
     * 切换具体设备（会议室右侧「本机设备」下拉）：更新 {@link #deviceInfo}；若该路正在采集，则停止旧 FFmpeg 进程并按新设备
     * 重启；未开启的那一路只更新记录，等下次打开时直接使用新设备。
     */
    public synchronized void updateDeviceInfo(MediaDeviceInfo info) {
        if (info == null) {
            return;
        }
        MediaDeviceInfo old = this.deviceInfo;
        this.deviceInfo = info;
        boolean stateChanged = false;

        if (!java.util.Objects.equals(old.cameraName(), info.cameraName()) && cameraCapture != null) {
            cameraCapture.stop();
            cameraCapture = null;
            if (state.isCamera()) {
                if (info.cameraUsable() && info.cameraName() != null && !info.cameraName().isBlank()) {
                    CameraCapture cc = new CameraCapture(info.cameraName(), cameraWidth);
                    cc.setListener(new MediaCaptureListener() {
                        @Override
                        public void onJpegFrame(byte[] jpeg) {
                            sink.sendCameraFrame(jpeg);
                        }

                        @Override
                        public void onCaptureFailed(String deviceName, String message) {
                            handleFailure(1, deviceName, message);
                        }
                    });
                    cameraCapture = cc;
                    cc.start();
                } else {
                    state.setCamera(false);
                    stateChanged = true;
                }
            }
        }

        if (!java.util.Objects.equals(old.micName(), info.micName()) && micCapture != null) {
            micCapture.stop();
            micCapture = null;
            if (state.isMic()) {
                if (info.micUsable() && info.micName() != null && !info.micName().isBlank()) {
                    MicCapture mc = new MicCapture(info.micName());
                    mc.setListener(new MediaCaptureListener() {
                        @Override
                        public void onPcmFrame(byte[] pcm) {
                            sink.sendAudioFrame(pcm);
                        }

                        @Override
                        public void onCaptureFailed(String deviceName, String message) {
                            handleFailure(2, deviceName, message);
                        }
                    });
                    micCapture = mc;
                    mc.start();
                } else {
                    state.setMic(false);
                    stateChanged = true;
                }
            }
        }

        if (stateChanged) {
            sink.publishMediaState(state.isScreen(), state.isCamera(), state.isMic());
        }
    }

    /** 三路全停（离开会议室 / 会议结束 / 关窗）。 */
    public synchronized void stopAll() {
        if (screenCapture != null) {
            screenCapture.stop();
            screenCapture = null;
        }
        if (cameraCapture != null) {
            cameraCapture.stop();
            cameraCapture = null;
        }
        if (micCapture != null) {
            micCapture.stop();
            micCapture = null;
        }
        if (state.any()) {
            state.set(false, false, false);
            sink.publishMediaState(false, false, false);
        }
    }

    /** 0=屏幕 1=摄像头 2=麦克风；异步失败回调：回退该路状态并广播。 */
    private synchronized void handleFailure(int which, String deviceName, String message) {
        LOG.warning(() -> "采集失败，回退状态 which=" + which + " device=" + deviceName + " : " + message);
        boolean changed = false;
        if (which == 0 && state.isScreen()) {
            state.setScreen(false);
            screenCapture = null;
            changed = true;
        } else if (which == 1 && state.isCamera()) {
            state.setCamera(false);
            cameraCapture = null;
            changed = true;
        } else if (which == 2 && state.isMic()) {
            state.setMic(false);
            micCapture = null;
            changed = true;
        }
        notifyError(message);
        if (changed) {
            sink.publishMediaState(state.isScreen(), state.isCamera(), state.isMic());
        }
    }

    private void notifyError(String message) {
        try {
            errorListener.accept(message);
        } catch (RuntimeException e) {
            LOG.warning(() -> "errorListener 异常：" + e);
        }
    }

    private static boolean alive(AbstractFfmpegCapture c) {
        return c != null && c.isRunning();
    }
}
