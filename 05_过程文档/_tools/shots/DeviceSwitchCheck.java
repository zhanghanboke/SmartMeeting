import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.media.MediaState;
import com.wbu.smartmeeting.media.capture.CaptureManager;
import com.wbu.smartmeeting.media.capture.DeviceDetector;
import com.wbu.smartmeeting.media.capture.FrameSink;
import com.wbu.smartmeeting.media.capture.MediaDeviceInfo;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 独立验证：CaptureManager 手动开关摄像头/麦克风 + 切换具体设备（updateDeviceInfo）。
 * 用法（工作目录=SmartMeeting 工程根）：java -cp "target/classes;lib/*;../../05_过程文档/_tools/shots/out" DeviceSwitchCheck
 */
public class DeviceSwitchCheck {

    static class Sink implements FrameSink {
        final AtomicInteger cam = new AtomicInteger();
        final AtomicInteger mic = new AtomicInteger();

        @Override
        public void sendScreenFrame(byte[] jpeg) {
        }

        @Override
        public void sendCameraFrame(byte[] jpeg) {
            cam.incrementAndGet();
        }

        @Override
        public void sendAudioFrame(byte[] pcm) {
            mic.incrementAndGet();
        }

        @Override
        public void publishMediaState(boolean screen, boolean camera, boolean mic) {
        }
    }

    static String pick(List<String> names, String... prefs) {
        for (String p : prefs) {
            for (String n : names) {
                if (n.contains(p)) {
                    return n;
                }
            }
        }
        return names.isEmpty() ? null : names.get(0);
    }

    public static void main(String[] args) throws Exception {
        AppContext.init();
        MediaDeviceInfo di = DeviceDetector.detect();
        System.out.println("devices: currentCam=" + di.cameraName() + " cams=" + di.cameraNames());
        System.out.println("         currentMic=" + di.micName() + " mics=" + di.micNames());
        String cam2 = pick(di.cameraNames().stream().filter(n -> !n.equals(di.cameraName())).toList(),
                "ToDesk Camera", "WebcastMate", "VTubeStudio", "Integrated");
        String mic2 = pick(di.micNames().stream().filter(n -> !n.equals(di.micName())).toList(),
                "LenovoMicrophone", "网易", "XReal");
        Sink sink = new Sink();
        CaptureManager cm = new CaptureManager(sink);
        cm.setErrorListener(msg -> System.out.println("[notice] " + msg));
        cm.setDeviceInfo(di);
        boolean pass = true;

        // 1) 手动开启摄像头 + 麦克风
        cm.updateState(new MediaState(false, true, true));
        Thread.sleep(2600);
        int cam0 = sink.cam.get(), mic0 = sink.mic.get();
        System.out.println("[1] 手动开摄像头/麦克风：state=" + cm.state() + " camFrames=" + cam0 + " micFrames=" + mic0);
        pass &= cm.state().isCamera() && cm.state().isMic() && cam0 > 0 && mic0 > 0;

        // 2) 手动勾选「共享屏幕」（三路同时）
        cm.updateState(new MediaState(true, true, true));
        Thread.sleep(1200);
        System.out.println("[2] 手动开共享屏幕：state=" + cm.state());
        pass &= cm.state().isScreen();

        // 3) 切换摄像头到另一具体设备（正在采集 → 自动停旧进程并用新设备重启）
        if (cam2 != null) {
            int before = sink.cam.get();
            cm.updateDeviceInfo(new MediaDeviceInfo(cam2, di.micName(), true, di.micUsable(), di.cameraNames(), di.micNames()));
            Thread.sleep(2800);
            int after = sink.cam.get();
            boolean ok = cm.state().isCamera() && after > before;
            System.out.println("[3] 切换摄像头→" + cam2 + "：新增帧=" + (after - before) + " state=" + cm.state() + (ok ? "  PASS" : "  CHECK"));
            pass &= ok;
            // 切回默认摄像头
            cm.updateDeviceInfo(di);
            Thread.sleep(1500);
        } else {
            System.out.println("[3] 无第二摄像头可切换（跳过）");
        }

        // 4) 切换麦克风到另一具体设备
        if (mic2 != null) {
            int before = sink.mic.get();
            cm.updateDeviceInfo(new MediaDeviceInfo(di.cameraName(), mic2, di.cameraUsable(), true, di.cameraNames(), di.micNames()));
            Thread.sleep(2800);
            int after = sink.mic.get();
            boolean ok = cm.state().isMic() && after > before;
            System.out.println("[4] 切换麦克风→" + mic2 + "：新增帧=" + (after - before) + " state=" + cm.state() + (ok ? "  PASS" : "  CHECK"));
            pass &= ok;
            cm.updateDeviceInfo(di);
            Thread.sleep(1200);
        } else {
            System.out.println("[4] 无第二麦克风可切换（跳过）");
        }

        // 5) 手动关闭摄像头 → 停帧；再手动打开 → 恢复出帧
        cm.updateState(new MediaState(true, false, true));
        Thread.sleep(800);
        int c1 = sink.cam.get();
        Thread.sleep(700);
        int c2 = sink.cam.get();
        boolean stopped = c2 == c1 && !cm.state().isCamera();
        cm.updateState(new MediaState(true, true, true));
        Thread.sleep(2200);
        boolean reopened = cm.state().isCamera() && sink.cam.get() > c2;
        System.out.println("[5] 手动关摄像头：state.camera=" + cm.state().isCamera() + "（关闭后新增帧=" + (c2 - c1) + "）→ 手动开：state.camera=" + cm.state().isCamera() + " 恢复新增帧=" + (sink.cam.get() - c2));
        pass &= stopped && reopened;

        // 6) 手动关闭麦克风 → 停帧；再打开
        cm.updateState(new MediaState(true, true, false));
        Thread.sleep(800);
        int m1 = sink.mic.get();
        Thread.sleep(700);
        int m2 = sink.mic.get();
        boolean micStopped = m2 == m1 && !cm.state().isMic();
        cm.updateState(new MediaState(true, true, true));
        Thread.sleep(1800);
        boolean micOn = cm.state().isMic() && sink.mic.get() > m2;
        System.out.println("[6] 手动关麦克风：state.mic=" + cm.state().isMic() + "（关闭后新增帧=" + (m2 - m1) + "）→ 手动开：state.mic=" + cm.state().isMic() + " 恢复新增帧=" + (sink.mic.get() - m2));
        pass &= micStopped && micOn;

        cm.stopAll();
        System.out.println("RESULT: " + (pass ? "PASS" : "CHECK") + "  (camera " + di.cameraName() + (cam2 != null ? " → " + cam2 + " → 切回" : "") + "; mic " + di.micName() + (mic2 != null ? " → " + mic2 + " → 切回" : "") + ")");
        System.exit(pass ? 0 : 2);
    }
}
