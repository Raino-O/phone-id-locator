package com.locator.app;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 身份证号模糊查询。
 *
 * 支持：
 *   1. 通配符：110105********002X  /  1101**  /  1101051949123****
 *   2. 地区码前缀：42  /  4210  /  421022（自动列出该范围内所有行政区划）
 *   3. 省略校验位：17 位自动推算第 18 位
 *   4. 15 位老身份证：自动升级为 18 位
 *   5. 完整 18 位：交给 IdCard 精确解析
 */
public class FuzzyId {

    private final Map<String, String> areas;

    private FuzzyId(Map<String, String> areas) {
        this.areas = areas;
    }

    public static FuzzyId load(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return new FuzzyId(MiniJson.parseFlat(new String(bos.toByteArray(), "UTF-8")));
    }

    public int areaCount() {
        return areas.size();
    }

    /** 模糊查询结果 */
    public static class Result {
        public boolean ok = true;
        public String mode = "";              // 命中的模式说明
        public String regionCode = "";        // 确定的地区码
        public String regionName = "";        // 地区名
        public String birth = "";             // 可确定的出生日期
        public String birthHint = "";         // 出生段说明（部分确定时）
        public String gender = "";            // 可确定的性别
        public String age = "";
        public String checksum = "";          // 补全的校验位说明
        public int candidateCount = 0;        // 匹配的地区数
        public boolean truncated = false;
        public List<String> candidates = new ArrayList<>();   // "421022  湖北省荆州市公安县"
        public List<String> notices = new ArrayList<>();      // 提示行
    }

    /** 规范化：只留数字与 X，以及通配符 * ? */
    public static String normalize(String raw) {
        return raw.replaceAll("[^0-9Xx*?]", "").toUpperCase();
    }

    public boolean looksFuzzy(String raw) {
        String s = normalize(raw);
        if (s.isEmpty()) return false;
        if (s.indexOf('*') >= 0 || s.indexOf('?') >= 0) return true;
        // 纯数字且长度不是 11/18 → 视为地区码前缀查询
        if (s.matches("\\d+") && s.length() != 11 && s.length() != 18) return true;
        // 15 位老证
        if (s.matches("\\d{15}")) return true;
        // 17 位缺校验位
        if (s.matches("\\d{17}")) return true;
        return false;
    }

    public Result query(String raw) {
        Result r = new Result();
        String s = normalize(raw);
        if (s.isEmpty()) {
            r.ok = false;
            r.notices.add("没有识别到有效字符");
            return r;
        }

        // ---- 1. 15 位老身份证 → 升级 18 位 ----
        if (s.matches("\\d{15}")) {
            String up = s.substring(0, 6) + "19" + s.substring(6);
            r.mode = "15 位老身份证，已按 19xx 年升级为 18 位";
            r.notices.add("升级结果：" + up + appendCheck(up.substring(0, 17)));
            s = up + "?";
        }

        // ---- 2. 17 位纯数字 → 补校验位 ----
        if (s.matches("\\d{17}")) {
            String full = s + gb11643(s);
            r.mode = "17 位缺校验位，已按 GB 11643 推算第 18 位";
            r.checksum = "第 18 位校验码推算为 " + gb11643(s) + "，完整号：" + full;
            r.notices.add(r.checksum);
            s = full;
        }

        // ---- 3. 拆地区码（前 6 位，遇通配即止） ----
        StringBuilder cp = new StringBuilder();
        boolean wildInRegion = false;
        for (int i = 0; i < Math.min(6, s.length()); i++) {
            char c = s.charAt(i);
            if (c == '*' || c == '?') { wildInRegion = true; break; }
            cp.append(c);
        }
        String prefix = cp.toString();

        // ---- 4. 匹配行政区划 ----
        if (!prefix.isEmpty()) {
            List<String> hits = new ArrayList<String>();
            for (Map.Entry<String, String> e : areas.entrySet()) {
                String code = e.getKey();
                if (prefix.length() >= 6) {
                    if (code.equals(prefix)) { hits.add(code + "  " + e.getValue()); break; }
                } else {
                    if (code.startsWith(prefix)) hits.add(code + "  " + e.getValue());
                }
            }
            // 前缀太短会把整张表拉出来，按省级归并统计
            if (prefix.length() < 2) {
                r.notices.add("请输入至少 2 位地区码（如 11 = 北京，42 = 湖北）");
            }
            r.candidateCount = hits.size();
            int limit = 40;
            for (int i = 0; i < hits.size() && i < limit; i++) r.candidates.add(hits.get(i));
            if (hits.size() > limit) r.truncated = true;
            if (prefix.length() == 6) {
                r.regionCode = prefix;
                r.regionName = areas.containsKey(prefix) ? areas.get(prefix) : "（未知区划码）";
            } else if (!hits.isEmpty()) {
                r.mode = "地区码前缀 " + prefix + " 匹配 " + hits.size() + " 个行政区划";
            }
            if (hits.isEmpty() && prefix.length() == 6) {
                r.notices.add("该地区码不在区划库中（可能是历史区划或录入错误）");
            }
        } else {
            r.notices.add("地区码部分未知，无法推断归属地");
        }

        // ---- 5. 出生日期（第 7-14 位） ----
        parseBirth(s, r);

        // ---- 6. 性别（第 17 位：奇男偶女） ----
        if (s.length() >= 17) {
            char c17 = s.charAt(16);
            if (c17 != '*' && c17 != '?') {
                int d = c17 - '0';
                if (d >= 0 && d <= 9) {
                    r.gender = (d % 2 == 1) ? "男" : "女";
                    r.notices.add("性别由第 17 位顺序码（" + c17 + "）判定：" + r.gender
                            + "（奇数为男、偶数为女）");
                }
            } else {
                r.notices.add("顺序码未知，性别无法判定");
            }
        }

        if (r.mode.isEmpty()) {
            boolean anyWild = s.indexOf('*') >= 0 || s.indexOf('?') >= 0;
            if (anyWild) {
                r.mode = wildInRegion ? "通配符模糊匹配（地区码含未知位，按前缀推断）"
                                      : "通配符模糊匹配（地区码已知，其余位按规则推断）";
            } else {
                r.mode = "地区码查询";
            }
        }
        return r;
    }

    /** 解析第 7-14 位出生日期，支持部分通配 */
    private void parseBirth(String s, Result r) {
        if (s.length() < 14) return;
        String y = s.substring(6, 10);
        String m = s.substring(10, 12);
        String d = s.substring(12, 14);
        String seg = (y + m + d).replace('?', '*');

        if (seg.indexOf('*') < 0) {
            r.birth = y + "-" + m + "-" + d;
            r.age = String.valueOf(age(y, m, d));
            r.notices.add("出生日期 " + r.birth + "，年龄 " + r.age + " 岁");
            return;
        }
        // 部分确定：YYYY 明确但月日未知等
        if (y.indexOf('*') < 0) {
            r.birthHint = y + " 年出生";
            if (m.indexOf('*') < 0) {
                r.birthHint = y + " 年 " + Integer.parseInt(m) + " 月";
                if (d.indexOf('*') < 0) r.birthHint += Integer.parseInt(d) + " 日";
            }
            r.notices.add("出生时间：" + r.birthHint + "（部分确定）");
        } else {
            r.notices.add("出生日期段含未知位，无法推断年龄");
        }
    }

    private int age(String y, String m, String d) {
        try {
            int yy = Integer.parseInt(y), mm = Integer.parseInt(m), dd = Integer.parseInt(d);
            java.util.Calendar now = java.util.Calendar.getInstance();
            int a = now.get(java.util.Calendar.YEAR) - yy;
            int cm = now.get(java.util.Calendar.MONTH) + 1;
            int cd = now.get(java.util.Calendar.DAY_OF_MONTH);
            if (cm < mm || (cm == mm && cd < dd)) a--;
            return Math.max(a, 0);
        } catch (Exception e) {
            return 0;
        }
    }

    private String appendCheck(String first17) {
        return " + 校验位 " + gb11643(first17);
    }

    /** GB 11643-1999 校验码 */
    public static char gb11643(String first17) {
        int[] w = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
        char[] m = {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};
        int sum = 0;
        for (int i = 0; i < 17 && i < first17.length(); i++) {
            char c = first17.charAt(i);
            if (c < '0' || c > '9') return '?';
            sum += (c - '0') * w[i];
        }
        return m[sum % 11];
    }
}
