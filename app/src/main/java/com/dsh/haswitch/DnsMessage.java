package com.dsh.haswitch;

import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 最小化 DNS 报文构造与解析（支持 A / AAAA / CNAME 记录）。 */
public final class DnsMessage {

    public static final int TYPE_A = 1;
    public static final int TYPE_CNAME = 5;
    public static final int TYPE_AAAA = 28;

    private DnsMessage() {}

    /** 一条应答记录。名称字段可能含压缩指针，需借助整条报文解析。 */
    public static final class Record {
        public final String name;
        public final int type;
        public final long ttl;
        public final byte[] rdata;
        private final byte[] message;
        private final int rdataOffset;

        Record(byte[] message, String name, int type, long ttl, int rdataOffset, int rdlen) {
            this.message = message;
            this.name = name;
            this.type = type;
            this.ttl = ttl;
            this.rdataOffset = rdataOffset;
            this.rdata = new byte[rdlen];
            System.arraycopy(message, rdataOffset, rdata, 0, rdlen);
        }

        public boolean isA() {
            return type == TYPE_A && rdata.length == 4;
        }

        public boolean isAAAA() {
            return type == TYPE_AAAA && rdata.length == 16;
        }

        public InetAddress address() throws UnknownHostException {
            return InetAddress.getByAddress(rdata);
        }

        public InetAddress address(String host) throws UnknownHostException {
            return InetAddress.getByAddress(host, rdata);
        }

        public String targetName() {
            return readName(message, rdataOffset, message.length).name;
        }
    }

    public static final class Parsed {
        public final int id;
        public final int rcode;
        public final List<Record> answers;

        Parsed(int id, int rcode, List<Record> answers) {
            this.id = id;
            this.rcode = rcode;
            this.answers = answers;
        }
    }

    private static final class NameAndPos {
        final String name;
        final int next;

        NameAndPos(String name, int next) {
            this.name = name;
            this.next = next;
        }
    }

    /** 构造标准查询：RD=1，一个问题。 */
    public static byte[] buildQuery(int id, String name, int type) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(64);
        out.write((id >> 8) & 0xFF);
        out.write(id & 0xFF);
        out.write(0x01); // flags: RD
        out.write(0x00);
        out.write(0x00); // QDCOUNT = 1
        out.write(0x01);
        out.write(0x00); out.write(0x00); // ANCOUNT
        out.write(0x00); out.write(0x00); // NSCOUNT
        out.write(0x00); out.write(0x00); // ARCOUNT
        writeName(out, name);
        out.write((type >> 8) & 0xFF);
        out.write(type & 0xFF);
        out.write(0x00); // QCLASS = IN
        out.write(0x01);
        return out.toByteArray();
    }

    private static void writeName(ByteArrayOutputStream out, String name) {
        String n = name.endsWith(".") ? name : name + ".";
        for (String label : n.split("\\.")) {
            byte[] b = label.getBytes(StandardCharsets.UTF_8);
            if (b.length == 0) continue;
            out.write(b.length);
            out.write(b, 0, b.length);
        }
        out.write(0);
    }

    public static Parsed parse(byte[] msg, int len) throws UnknownHostException {
        if (msg == null) throw new UnknownHostException("DNS 响应为空");
        if (len > msg.length) len = msg.length;
        if (len < 12) throw new UnknownHostException("DNS 响应过短");
        int id = u16(msg, 0);
        int flags = u16(msg, 2);
        if ((flags & 0x8000) == 0) throw new UnknownHostException("不是 DNS 响应报文");
        int qd = u16(msg, 4);
        int an = u16(msg, 6);
        int rcode = flags & 0xF;
        List<Record> answers = new ArrayList<>();
        int pos = 12;
        for (int i = 0; i < qd; i++) {
            if (pos >= len) break;
            pos = readName(msg, pos, len).next + 4;
        }
        for (int i = 0; i < an; i++) {
            if (pos >= len) break;
            NameAndPos np = readName(msg, pos, len);
            pos = np.next;
            if (pos + 10 > len) break;
            int type = u16(msg, pos);
            u16(msg, pos + 2); // class
            long ttl = u32(msg, pos + 4);
            int rdlen = u16(msg, pos + 8);
            pos += 10;
            if (pos + rdlen > len) break;
            answers.add(new Record(msg, np.name, type, ttl, pos, rdlen));
            pos += rdlen;
        }
        return new Parsed(id, rcode, answers);
    }

    private static NameAndPos readName(byte[] msg, int off, int len) {
        StringBuilder sb = new StringBuilder();
        int pos = off;
        int end = -1;
        int jumps = 0;
        while (pos < len) {
            int b = msg[pos] & 0xFF;
            if (b == 0) {
                if (end < 0) end = pos + 1;
                break;
            }
            int type = b & 0xC0;
            if (type == 0xC0) {
                if (pos + 1 >= len) break;
                int target = ((b & 0x3F) << 8) | (msg[pos + 1] & 0xFF);
                if (end < 0) end = pos + 2;
                if (++jumps > 20 || target >= len || target >= pos) break;
                pos = target;
                continue;
            }
            if (type != 0) break;
            pos++;
            if (pos + b > len) break;
            if (sb.length() > 0) sb.append('.');
            sb.append(new String(msg, pos, b, StandardCharsets.UTF_8));
            pos += b;
        }
        if (end < 0) end = pos;
        return new NameAndPos(sb.toString(), end);
    }

    private static int u16(byte[] b, int off) {
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }

    private static long u32(byte[] b, int off) {
        return ((long) (b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }
}
