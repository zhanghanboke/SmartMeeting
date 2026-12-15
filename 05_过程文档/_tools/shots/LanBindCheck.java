import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.app.MediaServerBootstrap;
import com.wbu.smartmeeting.media.client.JoinResult;
import com.wbu.smartmeeting.media.client.MediaClient;
import com.wbu.smartmeeting.model.User;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

/** 局域网绑定自检：内嵌服务绑 0.0.0.0 后，通过本机各网卡 IPv4 连接 TCP 9527 并建房，验证跨网卡可达。 */
public class LanBindCheck {
    public static void main(String[] args) throws Exception {
        AppContext.init();
        MediaServerBootstrap.Info info = MediaServerBootstrap.tryStart();
        System.out.println("[lan] hostInfo=" + info + " embedded=" + info.embedded());
        User u = AppContext.getInstance().getUserService().findByMemberName("demo01");
        List<String> ips = new ArrayList<>();
        Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
        while (nis.hasMoreElements()) {
            NetworkInterface ni = nis.nextElement();
            if (!ni.isUp() || ni.isLoopback()) continue;
            Enumeration<InetAddress> addrs = ni.getInetAddresses();
            while (addrs.hasMoreElements()) {
                InetAddress a = addrs.nextElement();
                if (a instanceof Inet4Address && a.isSiteLocalAddress()) ips.add(a.getHostAddress());
            }
        }
        System.out.println("[lan] candidate site-local IPv4: " + ips);
        boolean any = false;
        for (String ip : ips) {
            MediaClient c = new MediaClient();
            try {
                c.connect(ip, info.tcpPort(), info.udpPort());
                c.authenticate(u.getId().longValue(), u.getMemberName());
                JoinResult jr = c.createRoom("999123456", "LAN绑定自检");
                System.out.println("[lan] TCP connect via " + ip + " -> OK (roomId=" + jr.roomId() + ", memberId=" + jr.memberId() + ")");
                any = true;
            } catch (Throwable t) {
                System.out.println("[lan] TCP connect via " + ip + " -> FAIL: " + t);
            } finally {
                try { c.leave(); } catch (Throwable ignored) {}
                try { c.close(); } catch (Throwable ignored) {}
            }
        }
        MediaServerBootstrap.stopIfEmbedded();
        System.out.println("[lan] RESULT: " + (any ? "PASS" : "CHECK"));
        System.exit(any ? 0 : 2);
    }
}
