package com.dsh.haswitch;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import okhttp3.Dns;

/**
 * 每次解析都直接向指定 DNS 服务器发 UDP 查询，不经过系统解析器，
 * 因此不会用到 Android / 路由器缓存的旧记录 —— DDNS 变更后立刻能拿到新 IP。
 */
public final class FreshDns implements Dns {

    public interface Listener {
        void onResolved(String host, List<InetAddress> addresses, long millis);
    }

    public static final List<String> DEFAULT_SERVERS =
            Collections.unmodifiableList(Arrays.asList("223.5.5.5", "119.29.29.29"));

    private volatile List<String> servers = DEFAULT_SERVERS;
    private volatile int serverPort = 53;
    private volatile int timeoutMs = 2000;
    private volatile boolean fallbackToSystem = false;
    private volatile Listener listener;
    private final SecureRandom random = new SecureRandom();

    static final class NxDomainException extends UnknownHostException {
        NxDomainException(String host) {
            super("域名不存在 (NXDOMAIN): " + host);
        }
    }

    public void setServers(List<String> servers) {
        this.servers = (servers == null || servers.isEmpty()) ? DEFAULT_SERVERS : servers;
    }

    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = Math.max(500, timeoutMs);
    }

    public void setFallbackToSystem(boolean fallbackToSystem) {
        this.fallbackToSystem = fallbackToSystem;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** 仅供单元测试注入本地 DNS 服务端口。 */
    void setServerPort(int port) {
        this.serverPort = port;
    }

    @Override
    public List<InetAddress> lookup(String hostname) throws UnknownHostException {
        if (hostname == null) throw new UnknownHostException("hostname == null");
        if (isLiteral(hostname)) {
            return Collections.singletonList(InetAddress.getByName(hostname));
        }
        long t0 = System.nanoTime();
        UnknownHostException last = null;
        for (String server : servers) {
            try {
                List<InetAddress> result = resolveVia(server, hostname);
                if (!result.isEmpty()) {
                    notifyResolved(hostname, result, (System.nanoTime() - t0) / 1_000_000);
                    return result;
                }
                last = new UnknownHostException("DNS 服务器 " + server + " 没有返回 " + hostname + " 的地址");
            } catch (IOException e) {
                last = new UnknownHostException("DNS 服务器 " + server + " 查询失败: " + e.getMessage());
            }
        }
        if (fallbackToSystem) {
            try {
                List<InetAddress> result = Dns.SYSTEM.lookup(hostname);
                notifyResolved(hostname, result, (System.nanoTime() - t0) / 1_000_000);
                return result;
            } catch (UnknownHostException e) {
                last = e;
            }
        }
        throw last != null ? last : new UnknownHostException(hostname);
    }

    private List<InetAddress> resolveVia(String server, String host) throws IOException {
        InetAddress serverAddr = InetAddress.getByName(server);
        List<InetAddress> v4 = new ArrayList<>();
        List<InetAddress> v6 = new ArrayList<>();
        IOException firstError = null;
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(serverAddr, serverPort);
            boolean v4Ok = false;
            try {
                resolveType(socket, host, DnsMessage.TYPE_A, v4);
                v4Ok = true;
            } catch (NxDomainException e) {
                throw e;
            } catch (IOException e) {
                firstError = e;
            }
            if (v4Ok) {
                try {
                    resolveType(socket, host, DnsMessage.TYPE_AAAA, v6);
                } catch (NxDomainException e) {
                    throw e;
                } catch (IOException e) {
                    if (firstError == null) firstError = e;
                }
            }
        }
        List<InetAddress> out = orderAddresses(v4, v6);
        if (out.isEmpty() && firstError != null) throw firstError;
        return out;
    }

    static List<InetAddress> orderAddresses(List<InetAddress> v4, List<InetAddress> v6) {
        boolean hasGlobalV6 = false;
        for (InetAddress a : v6) {
            if (isGlobalIpv6(a)) {
                hasGlobalV6 = true;
                break;
            }
        }
        List<InetAddress> out = new ArrayList<>(v4.size() + v6.size());
        if (!hasGlobalV6) {
            out.addAll(v4);
            out.addAll(v6);
            return out;
        }
        List<InetAddress> cgnatV4 = new ArrayList<>();
        for (InetAddress a : v4) {
            if (isCgnatIpv4(a)) cgnatV4.add(a);
            else out.add(a);
        }
        out.addAll(v6);
        out.addAll(cgnatV4);
        return out;
    }

    private static boolean isGlobalIpv6(InetAddress addr) {
        byte[] b = addr.getAddress();
        if (b.length != 16) return false;
        if (addr.isLoopbackAddress() || addr.isLinkLocalAddress()
                || addr.isSiteLocalAddress() || addr.isMulticastAddress()) {
            return false;
        }
        // 排除 ULA (fc00::/7)
        return (b[0] & 0xFE) != 0xFC;
    }

    private static boolean isCgnatIpv4(InetAddress addr) {
        byte[] b = addr.getAddress();
        return b.length == 4 && (b[0] & 0xFF) == 100 && ((b[1] & 0xFF) & 0xC0) == 64;
    }

    private void resolveType(DatagramSocket socket, String host, int type, List<InetAddress> out)
            throws IOException {
        int before = out.size();
        String queryName = host;
        for (int hop = 0; hop < 4 && out.size() == before; hop++) {
            DnsMessage.Parsed parsed = exchange(socket, queryName, type);
            if (parsed.rcode == 3) {
                throw new NxDomainException(host);
            }
            if (parsed.rcode != 0) {
                throw new IOException("DNS 服务器返回错误码 " + parsed.rcode);
            }
            String cname = null;
            for (DnsMessage.Record r : parsed.answers) {
                if ((type == DnsMessage.TYPE_A && r.isA())
                        || (type == DnsMessage.TYPE_AAAA && r.isAAAA())) {
                    out.add(r.address(host));
                } else if (r.type == DnsMessage.TYPE_CNAME) {
                    cname = r.targetName();
                }
            }
            if (out.size() == before && cname != null && !cname.equalsIgnoreCase(queryName)) {
                queryName = cname;
            } else {
                break;
            }
        }
    }

    private DnsMessage.Parsed exchange(DatagramSocket socket, String name, int type) throws IOException {
        int id = random.nextInt(65536);
        byte[] query = DnsMessage.buildQuery(id, name, type);
        socket.send(new DatagramPacket(query, query.length));
        byte[] buf = new byte[1500];
        DatagramPacket packet = new DatagramPacket(buf, buf.length);
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (true) {
            int remain = (int) (deadline - System.currentTimeMillis());
            if (remain <= 0) throw new SocketTimeoutException("DNS 查询超时");
            socket.setSoTimeout(remain);
            socket.receive(packet);
            try {
                DnsMessage.Parsed parsed = DnsMessage.parse(buf, packet.getLength());
                if (parsed.id == id) return parsed;
            } catch (UnknownHostException ignored) {
                // 不是合法应答，继续等
            }
        }
    }

    private void notifyResolved(String host, List<InetAddress> addresses, long millis) {
        Listener l = listener;
        if (l != null) l.onResolved(host, addresses, millis);
    }

    static boolean isLiteral(String host) {
        if (host.indexOf(':') >= 0) return true; // IPv6
        return host.matches("\\d{1,3}(\\.\\d{1,3}){3}");
    }
}
