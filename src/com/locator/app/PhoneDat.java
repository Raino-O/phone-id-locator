package com.locator.app;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** 解析 phone.dat 号段库（UTF-8 内容：省|市|邮编|区号, 运营商类型字节）。 */
public class PhoneDat {
    public static final int T_MOBILE = 1, T_UNICOM = 2, T_TELECOM = 3,
        T_TELECOM_V = 4, T_UNICOM_V = 5, T_MOBILE_V = 6, T_BROADCAST = 7, T_BROADCAST_V = 8;

    private byte[] buf;
    private int firstOffset;

    public static PhoneDat load(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] tmp = new byte[16384];
        int n;
        while ((n = in.read(tmp)) > 0) bos.write(tmp, 0, n);
        PhoneDat p = new PhoneDat();
        p.buf = bos.toByteArray();
        p.firstOffset = (int) u32(p.buf, 4);
        return p;
    }

    private static long u32(byte[] b, int off) {
        return (b[off] & 0xFFL) | ((b[off+1] & 0xFFL) << 8) | ((b[off+2] & 0xFFL) << 16) | ((b[off+3] & 0xFFL) << 24);
    }

    private int recCount() { return (buf.length - firstOffset) / 9; }

    /** 返回 {province, city, zip, areaCode, carrier} 或 null */
    public Result look(String tel) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tel.length(); i++) {
            char c = tel.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
        }
        String digits = sb.toString();
        if (digits.startsWith("86") && digits.length() > 11) digits = digits.substring(2);
        if (digits.length() < 7) return null;
        int target = Integer.parseInt(digits.substring(0, 7));
        int lo = 0, hi = recCount() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int off = firstOffset + mid * 9;
            long prefix = u32(buf, off);
            if (prefix > target) hi = mid - 1;
            else if (prefix < target) lo = mid + 1;
            else {
                long recOff = u32(buf, off + 4);
                int type = buf[off + 8] & 0xFF;
                int end = (int) recOff;
                while (end < firstOffset && buf[end] != 0) end++;
                String content = new String(buf, (int) recOff, end - (int) recOff, StandardCharsets.UTF_8);
                String[] parts = content.split("\\|");
                Result r = new Result();
                r.province = parts.length > 0 ? parts[0] : "";
                r.city = parts.length > 1 ? parts[1] : "";
                r.zip = parts.length > 2 ? parts[2] : "";
                r.areaCode = parts.length > 3 ? parts[3] : "";
                r.carrier = carrierName(type);
                return r;
            }
        }
        return null;
    }

    static String carrierName(int t) {
        switch (t) {
            case T_MOBILE: return "中国移动";
            case T_UNICOM: return "中国联通";
            case T_TELECOM: return "中国电信";
            case T_TELECOM_V: return "电信虚拟运营商";
            case T_UNICOM_V: return "联通虚拟运营商";
            case T_MOBILE_V: return "移动虚拟运营商";
            case T_BROADCAST: return "中国广电";
            case T_BROADCAST_V: return "广电虚拟运营商";
            default: return "未知运营商";
        }
    }

    public static class Result {
        public String province, city, zip, areaCode, carrier;
    }
}
