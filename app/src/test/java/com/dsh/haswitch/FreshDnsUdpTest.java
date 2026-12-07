package com.dsh.haswitch;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** 在本机起一个假 DNS 服务器，验证 FreshDns 真的走 UDP 查询且能解析压缩指针。 */
public class FreshDnsUdpTest {

    @Test public void lookupQueriesConfiguredServerAndReturnsFreshAddress() throws Exception {
        try (DatagramSocket server = new DatagramSocket(0, InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(5000);
            byte[] buf = new byte[1500];
            DatagramPacket req = new DatagramPacket(buf, buf.length);
            Thread t = new Thread(() -> {
                try {
                    server.receive(req);
                    int id = ((buf[0] & 0xFF) << 8) | (buf[1] & 0xFF);
                    byte[] resp = buildResponse(id, buf, req.getLength());
                    server.send(new DatagramPacket(resp, resp.length, req.getSocketAddress()));
                } catch (Exception ignored) {
                }
            });
            t.start();

            FreshDns dns = new FreshDns();
            dns.setServerPort(server.getLocalPort());
            dns.setTimeoutMs(3000);
            dns.setServers(java.util.Collections.singletonList("127.0.0.1"));
            List<InetAddress> result = dns.lookup("home.example.com");
            t.join(3000);
            assertEquals(1, result.size());
            assertEquals("10.0.0.8", result.get(0).getHostAddress());
        }
    }

    private static byte[] buildResponse(int id, byte[] query, int len) throws Exception {
        // 回显问题，然后追加一条 A 记录（名称用指针指向问题）
        ByteArrayOutputStream m = new ByteArrayOutputStream();
        m.write((id >> 8) & 0xFF); m.write(id & 0xFF);
        m.write(0x81); m.write(0x80);
        m.write(0); m.write(1); m.write(0); m.write(1); m.write(0); m.write(0); m.write(0); m.write(0);
        m.write(query, 12, len - 12);
        m.write(0xC0); m.write(0x0C);
        m.write(0); m.write(1); m.write(0); m.write(1);
        m.write(0); m.write(0); m.write(0); m.write(30);
        m.write(0); m.write(4);
        m.write(10); m.write(0); m.write(0); m.write(8);
        return m.toByteArray();
    }
}
