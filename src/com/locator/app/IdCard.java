package com.locator.app;

import java.io.InputStream;
import java.util.Calendar;
import java.util.Map;
import java.util.Scanner;

/** 身份证解析：区划码→户籍地(含历史区划), 出生日期, 性别, 校验码 GB11643-1999。 */
public class IdCard {
    private static final int[] W = {7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
    private static final String CHK = "10X98765432";
    private Map<String, String> area;

    public static IdCard load(InputStream in) throws java.io.IOException {
        Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A");
        String json = s.hasNext() ? s.next() : "{}";
        IdCard c = new IdCard();
        try { c.area = MiniJson.parseFlat(json); } catch (Exception e) { c.area = new java.util.LinkedHashMap<>(); }
        return c;
    }

    public static class Info {
        public String region = "";
        public String birth = "";
        public String gender = "";
        public String age = "";
        public boolean valid = true;
        public String error = "";
    }

    public Info parse(String id) {
        Info info = new Info();
        String d = id.trim().toUpperCase();
        if (!d.matches("[0-9]{17}[0-9X]")) {
            info.valid = false; info.error = "身份证号应为18位"; return info;
        }
        int sum = 0;
        for (int i = 0; i < 17; i++) sum += (d.charAt(i) - '0') * W[i];
        char expect = CHK.charAt(sum % 11);
        if (expect != d.charAt(17)) {
            info.valid = false; info.error = "校验码错误（号码不合法）"; return info;
        }
        String code = d.substring(0, 6);
        info.region = area.containsKey(code) ? area.get(code) : "";
        if (info.region.isEmpty()) info.region = "未知区划码 " + code + "（可能为近年新设区）";
        String birth = d.substring(6, 14);
        info.birth = birth.substring(0,4) + "-" + birth.substring(4,6) + "-" + birth.substring(6,8);
        int genderBit = d.charAt(16) - '0';
        info.gender = (genderBit % 2 == 1) ? "男" : "女";
        try {
            Calendar now = Calendar.getInstance();
            int by = Integer.parseInt(birth.substring(0,4)), bm = Integer.parseInt(birth.substring(4,6)), bd = Integer.parseInt(birth.substring(6,8));
            int age = now.get(Calendar.YEAR) - by;
            if (now.get(Calendar.MONTH) + 1 < bm || (now.get(Calendar.MONTH) + 1 == bm && now.get(Calendar.DAY_OF_MONTH) < bd)) age--;
            info.age = age >= 0 ? String.valueOf(age) : "?";
        } catch (Exception e) { info.age = "?"; }
        return info;
    }
}
