package com.dsh.haswitch;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;

public class DnsMessageTest {

    @Test public void buildQueryHasHeaderAndQuestion() {
        byte[] q = DnsMessage.buildQuery(0x1234, "home.example.com", DnsMessage.TYPE_A);
        assertEquals(0x12, q[0] & 0xFF);
        assertEquals(0x34, q[1] & 0xFF);
        assertEquals(0x01, q[2] & 0xFF); // RD=1
        assertEquals(0x00, q[3] & 0xFF);
        assertEquals(1, ((q[4] & 0xFF) << 8) | (q[5] & 0xFF)); // QDCOUNT
        byte[] expected = new byte[] {4, 'h', 'o', 'm', 'e', 7, 'e', 'x', 'a', 'm', 'p', 'l', 'e', 3, 'c', 'o', 'm', 0, 0, 1, 0, 1};
        assertArrayEquals(expected, java.util.Arrays.copyOfRange(q, 12, q.length));
    }

    @Test public void parseHandlesCompressionAndCname() throws Exception {
        ByteArrayOutputStream m = new ByteArrayOutputStream();
        // header: id 0x1234, flags 0x8180, qd=1, an=2
        m.write(0x12); m.write(0x34); m.write(0x81); m.write(0x80);
        m.write(0); m.write(1); m.write(0); m.write(2); m.write(0); m.write(0); m.write(0); m.write(0);
        // question home.example.com A IN  (offset 12)
        m.write(4); m.write("home".getBytes(StandardCharsets.UTF_8));
        m.write(7); m.write("example".getBytes(StandardCharsets.UTF_8)); // offset 17 = 0x11
        m.write(3); m.write("com".getBytes(StandardCharsets.UTF_8));
        m.write(0); m.write(0); m.write(1); m.write(0); m.write(1);
        // answer 1: CNAME -> www.example.com (pointer to 0x11)   (offset 34)
        m.write(0xC0); m.write(0x0C);
        m.write(0); m.write(5); m.write(0); m.write(1);
        m.write(0); m.write(0); m.write(0); m.write(60);
        m.write(0); m.write(7); // rdlen = 5 + 2
        int rdataOffset = m.size(); // 46 = 0x2E
        m.write(3); m.write("www".getBytes(StandardCharsets.UTF_8));
        m.write(0xC0); m.write(0x11);
        // answer 2: A -> 192.168.1.10 (pointer to 0x2E)
        m.write(0xC0); m.write(rdataOffset);
        m.write(0); m.write(1); m.write(0); m.write(1);
        m.write(0); m.write(0); m.write(1); m.write(0x2C);
        m.write(0); m.write(4);
        m.write(192); m.write(168); m.write(1); m.write(10);

        byte[] msg = m.toByteArray();
        DnsMessage.Parsed p = DnsMessage.parse(msg, msg.length);
        assertEquals(0x1234, p.id);
        assertEquals(0, p.rcode);
        assertEquals(2, p.answers.size());
        assertEquals(DnsMessage.TYPE_CNAME, p.answers.get(0).type);
        assertEquals("www.example.com", p.answers.get(0).targetName());
        assertEquals("home.example.com", p.answers.get(0).name);
        assertEquals("192.168.1.10", p.answers.get(1).address().getHostAddress());
        assertEquals(300, p.answers.get(1).ttl);
    }

    @Test public void parseNxDomainReturnsNoAnswers() throws Exception {
        byte[] q = DnsMessage.buildQuery(7, "nx.example.com", DnsMessage.TYPE_A);
        q[2] = (byte) 0x81; q[3] = (byte) 0x83; // NXDOMAIN
        DnsMessage.Parsed p = DnsMessage.parse(q, q.length);
        assertEquals(3, p.rcode);
        assertEquals(0, p.answers.size());
    }

    @Test public void parseHandlesAaaaRecord() throws Exception {
        byte[] q = DnsMessage.buildQuery(0x5678, "ipv6.example.com", DnsMessage.TYPE_AAAA);
        ByteArrayOutputStream m = new ByteArrayOutputStream();
        m.write(0x56); m.write(0x78); m.write(0x81); m.write(0x80);
        m.write(0); m.write(1); m.write(0); m.write(1); m.write(0); m.write(0); m.write(0); m.write(0);
        m.write(q, 12, q.length - 12);
        // answer: AAAA -> 2408:8207::1
        m.write(0xC0); m.write(0x0C);
        m.write(0); m.write(DnsMessage.TYPE_AAAA); m.write(0); m.write(1);
        m.write(0); m.write(0); m.write(0); m.write(60);
        m.write(0); m.write(16);
        byte[] ipv6 = InetAddress.getByName("2408:8207::1").getAddress();
        m.write(ipv6);

        byte[] msg = m.toByteArray();
        DnsMessage.Parsed p = DnsMessage.parse(msg, msg.length);
        assertEquals(0x5678, p.id);
        assertEquals(1, p.answers.size());
        assertEquals(true, p.answers.get(0).isAAAA());
        assertEquals(InetAddress.getByName("2408:8207::1"), p.answers.get(0).address());
    }

    @Test public void parseTruncatedAnswerAfterNameDoesNotThrow() throws Exception {
        byte[] q = DnsMessage.buildQuery(0x2222, "trunc.example.com", DnsMessage.TYPE_A);
        ByteArrayOutputStream m = new ByteArrayOutputStream();
        m.write(0x22); m.write(0x22); m.write(0x81); m.write(0x80);
        m.write(0); m.write(1); m.write(0); m.write(1); m.write(0); m.write(0); m.write(0); m.write(0);
        m.write(q, 12, q.length - 12);
        // answer truncated right after owner name pointer (missing 10-byte RR header)
        m.write(0xC0); m.write(0x0C);
        byte[] msg = m.toByteArray();
        DnsMessage.Parsed p = DnsMessage.parse(msg, msg.length);
        assertEquals(0, p.answers.size());
    }

    @Test public void parseRejectsQueryPacket() {
        byte[] q = DnsMessage.buildQuery(0x3333, "query.example.com", DnsMessage.TYPE_A);
        try {
            DnsMessage.parse(q, q.length);
            fail("Expected UnknownHostException for QR=0 query packet");
        } catch (UnknownHostException expected) {
            // ok
        }
    }
}
