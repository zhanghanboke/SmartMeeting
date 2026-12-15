package com.wbu.smartmeeting.app;

import com.wbu.smartmeeting.media.MediaSettings;
import com.wbu.smartmeeting.media.server.MeetingMediaServer;

import java.io.IOException;
import java.net.BindException;
import java.util.logging.Logger;

/**
 * 媒体服务启动引导：客户端启动时调用一次 {@link #tryStart()}。
 *
 * <p>语义（02 架构文档 §2.2）：自动尝试在**本进程内**起会议媒体服务（TCP 9527 / UDP 9528）；
 * 端口被占用（{@link BindException}）说明同机已有一个宿主，本进程降级为纯客户端，连 media.server.host。
 * 返回的 {@link Info} 由 UI 显示在登录页底部状态（"媒体服务：本机宿主 / 客户端（127.0.0.1:9527）"）。</p>
 */
public final class MediaServerBootstrap {

    private static final Logger LOG = Logger.getLogger("media.server");

    /** 启动结论：是否由本进程内嵌托管 + 客户端应连接的主机/端口。 */
    public record Info(boolean embedded, String host, int tcpPort, int udpPort) {

        public String describe() {
            return embedded ? "本机宿主" : "客户端（" + host + ":" + tcpPort + "）";
        }
    }

    private static volatile Info last;

    private MediaServerBootstrap() {
    }

    /**
     * 尝试启动内嵌媒体服务；任何失败都不抛异常（媒体功能降级，其余模块照常）。
     */
    public static synchronized Info tryStart() {
        MediaSettings s = MediaSettings.get();
        String host = s.get("media.server.host", "127.0.0.1");
        int tcp = s.getInt("media.tcp.port", 9527);
        int udp = s.getInt("media.udp.port", 9528);
        boolean auto = s.getBoolean("media.server.autoStart", true);

        if (!auto) {
            LOG.info(() -> "media.server.autoStart=false，本进程不作宿主，连接 " + host + ":" + tcp);
            last = new Info(false, host, tcp, udp);
            return last;
        }
        try {
            MeetingMediaServer.getInstance().start(tcp, udp);
            last = new Info(true, host, tcp, udp);
            LOG.info(() -> "媒体服务：本机宿主（TCP " + tcp + " / UDP " + udp + "）");
        } catch (BindException e) {
            last = new Info(false, host, tcp, udp);
            LOG.info(() -> "端口 " + tcp + "/" + udp + " 已被占用，本进程作为客户端连接已有宿主 " + host);
        } catch (IOException | RuntimeException e) {
            last = new Info(false, host, tcp, udp);
            LOG.warning(() -> "内嵌媒体服务启动失败，降级为客户端：" + e);
        }
        return last;
    }

    /** 上一次 tryStart 的结论（未调用过则按配置给一个默认值，不启动服务）。 */
    public static Info current() {
        Info info = last;
        if (info != null) {
            return info;
        }
        MediaSettings s = MediaSettings.get();
        return new Info(false, s.get("media.server.host", "127.0.0.1"),
                s.getInt("media.tcp.port", 9527), s.getInt("media.udp.port", 9528));
    }

    /** 应用退出时调用：仅当本进程是宿主才停服务（不影响别人的服务端）。 */
    public static void stopIfEmbedded() {
        Info info = last;
        if (info != null && info.embedded() && MeetingMediaServer.getInstance().isRunning()) {
            MeetingMediaServer.getInstance().stop();
        }
    }
}
