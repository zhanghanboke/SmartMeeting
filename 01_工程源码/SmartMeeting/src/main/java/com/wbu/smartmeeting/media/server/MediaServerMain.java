package com.wbu.smartmeeting.media.server;

import com.wbu.smartmeeting.media.MediaSettings;

import java.io.IOException;

/**
 * 会议媒体服务的独立入口（可选）：把服务端放在另一台机器、或演示"独立服务器"时用。
 *
 * <pre>
 *   java -cp "target/classes;target/lib/*" com.wbu.smartmeeting.media.server.MediaServerMain --tcp 9527 --udp 9528
 * </pre>
 * 默认情况下不需要它：第一个启动的客户端会用自己的进程内嵌启动（见 app.MediaServerBootstrap）。
 */
public final class MediaServerMain {

    private MediaServerMain() {
    }

    public static void main(String[] args) {
        int tcp = MediaSettings.get().getInt("media.tcp.port", 9527);
        int udp = MediaSettings.get().getInt("media.udp.port", 9528);
        for (int i = 0; i + 1 < args.length; i++) {
            if ("--tcp".equals(args[i])) {
                tcp = Integer.parseInt(args[i + 1]);
            } else if ("--udp".equals(args[i])) {
                udp = Integer.parseInt(args[i + 1]);
            }
        }
        try {
            MeetingMediaServer.getInstance().start(tcp, udp);
        } catch (IOException e) {
            System.err.println("会议媒体服务启动失败：" + e.getMessage());
            System.exit(1);
        }
        Runtime.getRuntime().addShutdownHook(new Thread(() -> MeetingMediaServer.getInstance().stop(), "media-shutdown"));
        System.out.println("会议媒体服务已启动（独立模式）：TCP " + tcp + " / UDP " + udp + "，Ctrl+C 退出");
        try {
            Thread.currentThread().join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
