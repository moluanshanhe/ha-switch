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
            Thread t = new Thread(() -> {
                byte[] buf = new byte[1500];
                for (int i = 0; i < 2; i++) {
                    try {
                        DatagramPacket req = new DatagramPacket(buf, buf.length);
                        server.receive(req);
                        int id = ((buf[0] & 0xFF) << 8) | (buf[1] & 0xFF);
                        int qtype = readQType(buf, req.getLength());
                        byte[] resp = qtype == DnsMessage.TYPE_A
                                ? buildAResponse(id, buf, req.getLength(), new byte[] {10, 0, 0, 8})
                                : buildEmptyResponse(id, buf, req.getLength());
                        server.send(new DatagramPacket(resp, resp.length, req.getSocketAddress()));
                    } catch (Exception ignored) {
                        break;
                    }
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

    @Test public void lookupReturnsIpv6AndDualStackAddresses() throws Exception {
        byte[] ipv6 = InetAddress.getByName("2408:8207::42").getAddress();
        try (DatagramSocket server = new DatagramSocket(0, InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(5000);
            Thread t = new Thread(() -> {
                byte[] buf = new byte[1500];
                for (int i = 0; i < 2; i++) {
                    try {
                        DatagramPacket req = new DatagramPacket(buf, buf.length);
                        server.receive(req);
                        int id = ((buf[0] & 0xFF) << 8) | (buf[1] & 0xFF);
                        int qtype = readQType(buf, req.getLength());
                        byte[] resp = qtype == DnsMessage.TYPE_AAAA
                                ? buildAaaaResponse(id, buf, req.getLength(), ipv6)
                                : buildEmptyResponse(id, buf, req.getLength());
                        server.send(new DatagramPacket(resp, resp.length, req.getSocketAddress()));
                    } catch (Exception ignored) {
                        break;
                    }
                }
            });
            t.start();

            FreshDns dns = new FreshDns();
            dns.setServerPort(server.getLocalPort());
            dns.setTimeoutMs(3000);
            dns.setServers(java.util.Collections.singletonList("127.0.0.1"));
            List<InetAddress> result = dns.lookup("ipv6.example.com");
            t.join(3000);
            assertEquals(1, result.size());
            assertEquals(InetAddress.getByName("2408:8207::42"), result.get(0));
        }
    }

    private static int readQType(byte[] query, int len) {
        return ((query[len - 4] & 0xFF) << 8) | (query[len - 3] & 0xFF);
    }

    private static byte[] buildEmptyResponse(int id, byte[] query, int len) {
        ByteArrayOutputStream m = new ByteArrayOutputStream();
        m.write((id >> 8) & 0xFF); m.write(id & 0xFF);
        m.write(0x81); m.write(0x80);
        m.write(0); m.write(1); m.write(0); m.write(0); m.write(0); m.write(0); m.write(0); m.write(0);
        m.write(query, 12, len - 12);
        return m.toByteArray();
    }

    private static byte[] buildAResponse(int id, byte[] query, int len, byte[] ipv4) throws Exception {
        ByteArrayOutputStream m = new ByteArrayOutputStream();
        m.write((id >> 8) & 0xFF); m.write(id & 0xFF);
        m.write(0x81); m.write(0x80);
        m.write(0); m.write(1); m.write(0); m.write(1); m.write(0); m.write(0); m.write(0); m.write(0);
        m.write(query, 12, len - 12);
        m.write(0xC0); m.write(0x0C);
        m.write(0); m.write(DnsMessage.TYPE_A); m.write(0); m.write(1);
        m.write(0); m.write(0); m.write(0); m.write(30);
        m.write(0); m.write(4);
        m.write(ipv4);
        return m.toByteArray();
    }

    private static byte[] buildAaaaResponse(int id, byte[] query, int len, byte[] ipv6) throws Exception {
        ByteArrayOutputStream m = new ByteArrayOutputStream();
        m.write((id >> 8) & 0xFF); m.write(id & 0xFF);
        m.write(0x81); m.write(0x80);
        m.write(0); m.write(1); m.write(0); m.write(1); m.write(0); m.write(0); m.write(0); m.write(0);
        m.write(query, 12, len - 12);
        m.write(0xC0); m.write(0x0C);
        m.write(0); m.write(DnsMessage.TYPE_AAAA); m.write(0); m.write(1);
        m.write(0); m.write(0); m.write(0); m.write(30);
        m.write(0); m.write(16);
        m.write(ipv6);
        return m.toByteArray();
    }
}
