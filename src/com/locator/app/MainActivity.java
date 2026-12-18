package com.locator.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    // dsh-go 风格配色（深色系）
    private static final int BG       = 0xFF0B0E14;   // 更深底色
    private static final int CARD     = 0xFF131A24;   // 卡片底
    private static final int CARD2    = 0xFF1B2430;   // 卡片内强调
    private static final int CARD_BORDER = 0x332DD4BF; // 卡片边框（青透明）
    private static final int TEAL     = 0xFF2DD4BF;   // dsh-go 强调青
    private static final int TEAL_D   = 0xFF22B8A5;   // 青暗
    private static final int AMBER_ACCENT = 0xFFF7B955;
    private static final int RED_ACCENT   = 0xFFEF6262;
    private static final int GREEN_OK     = 0xFF34D399; // 已注册绿
    private static final int TXT = 0xFFE8EDF2;
    private static final int SUB = 0xFF8B94A3;
    private static final int MUTED = 0xFF4A5463;

    private PhoneDat phoneDat;
    private IdCard idCard;
    private FuzzyId fuzzy;
    private String lastReport = "";
    private boolean agreed = false;
    private Map<String, Object> lastMap = null;
    private LinearLayout toolbar;
    private EditText input;
    private EditText serverUrl;
    private TextView status;
    private LinearLayout resultBox;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            phoneDat = PhoneDat.load(getAssets().open("phone.dat"));
            idCard = IdCard.load(getAssets().open("area.json"));
            fuzzy = FuzzyId.load(getAssets().open("area.json"));
        } catch (Exception e) {
            toast("数据加载失败: " + e.getMessage());
        }
        buildUi();
    }

    // ============ UI 构建（dsh-go 风格） ============
    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(24), dp(14), dp(24));
        sv.addView(root);

        // 顶栏：应用名 + 副标题
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        TextView appName = new TextView(this);
        appName.setText("定位查询");
        appName.setTextSize(20);
        appName.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        appName.setTextColor(TXT);
        top.addView(appName);
        status = new TextView(this);
        status.setText("离线模式 · 号段 / 户籍解析就绪");
        status.setTextSize(11);
        status.setTextColor(SUB);
        status.setPadding(0, dp(2), 0, 0);
        top.addView(status);
        root.addView(top);

        // 输入卡片（带边框）
        LinearLayout inCard = card();
        inCard.setBackground(borderCard(CARD, CARD_BORDER, dp(14)));
        root.addView(inCard, cardLp());

        TextView inLabel = new TextView(this);
        inLabel.setText("号码 / 证件");
        inLabel.setTextSize(11);
        inLabel.setTextColor(SUB);
        inCard.addView(inLabel);

        input = new EditText(this);
        input.setHint("手机号 或 18 位身份证号");
        input.setTextSize(18);
        input.setTextColor(TXT);
        input.setHintTextColor(MUTED);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setPadding(0, dp(8), 0, dp(8));
        input.setBackgroundColor(Color.TRANSPARENT);
        inCard.addView(input);

        Button go = new Button(this);
        go.setText("全网查询");
        go.setTextSize(15);
        go.setTextColor(BG);
        go.setAllCaps(false);
        go.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        go.setBackground(grad(TEAL, TEAL_D));
        go.setPadding(0, dp(10), 0, dp(10));
        go.setOnClickListener(v -> doQuery());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        blp.topMargin = dp(10);
        inCard.addView(go, blp);

        // 服务配置卡片（带边框）
        LinearLayout cfg = card();
        cfg.setBackground(borderCard(CARD, CARD_BORDER, dp(14)));
        cfg.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.addView(cfg, cardLp(8));

        TextView cfgLabel = new TextView(this);
        cfgLabel.setText("聚合服务地址（可选）");
        cfgLabel.setTextSize(11);
        cfgLabel.setTextColor(SUB);
        cfg.addView(cfgLabel);

        serverUrl = new EditText(this);
        serverUrl.setHint("http://127.0.0.1:8000/locate");
        serverUrl.setText("http://127.0.0.1:8000/locate");
        serverUrl.setTextSize(12);
        serverUrl.setTextColor(TXT);
        serverUrl.setHintTextColor(MUTED);
        serverUrl.setSingleLine(false);
        serverUrl.setPadding(0, dp(6), 0, dp(6));
        serverUrl.setBackgroundColor(Color.TRANSPARENT);
        cfg.addView(serverUrl);

        // 结果操作栏（有结果时显示）
        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setVisibility(View.GONE);
        toolbar.setPadding(dp(4), 0, dp(4), 0);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(12);
        root.addView(toolbar, tlp);

        Button btnCopy = actionBtn("复制结果", TEAL);
        btnCopy.setOnClickListener(v -> copyAll());
        toolbar.addView(btnCopy, weightLp(1, 6));

        Button btnExport = actionBtn("导出文件", AMBER_ACCENT);
        btnExport.setOnClickListener(v -> exportAll());
        LinearLayout.LayoutParams elp = weightLp(1, 12);
        toolbar.addView(btnExport, elp);

        // 结果容器
        resultBox = new LinearLayout(this);
        resultBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(resultBox, cardLp(10));

        LinearLayout welcome = sectionCard("使用说明", TEAL);
        welcome.addView(secText("• 输入 11 位手机号查号段归属与运营商（离线）\n"
                + "• 输入 18 位身份证号查户籍/出生/性别（离线）\n"
                + "• 支持模糊查询：110105********002X、1101**、421022 等\n"
                + "• 配置聚合服务后，可查询各平台注册账户与网络公开信息\n"
                + "• 全部离线解析不上传任何数据；联网仅在填写服务地址后发生"));
        resultBox.addView(welcome);

        // 启动时弹出免责声明对话框：确认才能使用，不同意关闭软件
        showDisclaimer();

        setContentView(sv);
    }

    /** 免责声明弹窗：确认后允许使用；不同意则关闭整个软件 */
    private void showDisclaimer() {
        String[] lines = {
            "1. 号段归属 = 号码注册地，不是当前位置；身份证号码户籍 = 签发时户籍，不是现居住地。",
            "2. 联网查询需要你自行提供合法授权的数据源（服务端地址）。本程序不内置任何公安/政府/个案接口，"
            + "不会、也无法绕过任何授权。",
            "3. 平台注册状态在默认服务端返回「需授权通道」：该平台不允许匿名查询，需官方接口或你的授权通道。"
            + "平台资料库会给出账号格式与官方查询入口供你自行核验。",
            "4. 公开信息与暗网/泄露检索来自搜索引擎等公网，存在误报与遗漏，仅作线索，不能作为认定依据。",
            "5. 仅限合法用途（如自我核验、本人数据分析）。不得用于骚扰、欺诈、冒用他人身份或违反目标平台/法律法规。",
            "6. 输入数据可能发送到你填写的服务服务器，仅向你本人可访问的地址传输。",
            "7. 当前版本仅离线解析（号段/区划/校验）+ 自建服务联网聚合；模糊查询仅推断编码规则内的信息，"
            + "同地区同生日有大量重复可能。",
        };
        StringBuilder msg = new StringBuilder();
        for (String ln : lines) msg.append(ln).append("\n");

        AlertDialog dlg = new AlertDialog.Builder(this)
            .setTitle("使用须知 · 请阅读后确认")
            .setMessage(msg.toString())
            .setCancelable(false)
            .setPositiveButton("确认", (dialog, which) -> {
                agreed = true;
                dialog.dismiss();
            })
            .setNegativeButton("不同意", (dialog, which) -> {
                agreed = false;
                finish(); // 关闭整个软件
            })
            .create();
        dlg.show();
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(CARD, dp(14)));
        return c;
    }

    /** 带半透明边框的卡片背景：圆角 + 边框线 */
    private android.graphics.drawable.GradientDrawable borderCard(int fill, int stroke, int radius) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        g.setStroke(dp(1), stroke);
        return g;
    }

    private LinearLayout.LayoutParams cardLp() {
        return cardLp(0);
    }

    private LinearLayout.LayoutParams cardLp(int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = topMargin == 0 ? dp(12) : dp(topMargin);
        return p;
    }

    /** 结果分区卡片：标题行 + 内容区，带边框 */
    private LinearLayout sectionCard(String title, int accent) {
        LinearLayout card = card();
        card.setBackground(borderCard(CARD, CARD_BORDER, dp(14)));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        dot.setBackground(grad(accent, accent));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(6), dp(6));
        dlp.rightMargin = dp(10);
        head.addView(dot, dlp);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(13);
        t.setTextColor(accent);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        head.addView(t);
        card.addView(head);
        return card;
    }

    private TextView secText(String s) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(13);
        tv.setTextColor(TXT);
        tv.setLineSpacing(dp(3), 1.0f);
        tv.setPadding(0, dp(6), 0, 0);
        return tv;
    }

    private TextView kv(String k, String v, int color) {
        TextView tv = new TextView(this);
        tv.setText(k + "  " + v);
        tv.setTextSize(13);
        tv.setTextColor(color);
        tv.setLineSpacing(dp(2), 1.0f);
        tv.setPadding(0, dp(3), 0, 0);
        return tv;
    }

    private Button actionBtn(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(12.5f);
        b.setTextColor(color == TEAL ? BG : BG);
        b.setAllCaps(false);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setBackground(grad(color, color == TEAL ? TEAL_D : 0xFFE8A33C));
        b.setPadding(0, dp(10), 0, dp(10));
        return b;
    }

    private LinearLayout.LayoutParams weightLp(int weight, int leftMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        p.leftMargin = dp(leftMargin);
        return p;
    }

    /** 状态标记小文本 */
    private TextView statusChip(String text, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(10);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setBackground(round(CARD2, dp(6)));
        tv.setPadding(dp(6), dp(2), dp(6), dp(2));
        return tv;
    }

    /** 一行可点击条目：左侧主标题 + 右侧副说明，点开 URL */
    private LinearLayout clickRow(String main, String sub, int accent, final String url) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackground(borderCard(CARD2, CARD_BORDER, dp(10)));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(6);
        row.setLayoutParams(rlp);

        TextView t = new TextView(this);
        t.setText(main);
        t.setTextSize(13);
        t.setTextColor(TXT);
        t.setLineSpacing(dp(2), 1.0f);
        row.addView(t);

        if (sub != null && !sub.isEmpty()) {
            TextView st = new TextView(this);
            st.setText(sub);
            st.setTextSize(11);
            st.setTextColor(accent);
            st.setLineSpacing(dp(2), 1.0f);
            st.setPadding(0, dp(4), 0, 0);
            row.addView(st);
        }
        if (url != null && !url.isEmpty()) {
            row.setOnClickListener(v -> openUrl(url));
            row.setClickable(true);
        }
        return row;
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            copyText(url);
            toast("无可用浏览器，链接已复制");
        }
    }


    private void copyText(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("定位查询结果", text));
        } catch (Exception e) {
            toast("复制失败: " + e.getMessage());
        }
    }

    private void copyAll() {
        if (lastReport == null || lastReport.isEmpty()) { toast("暂无结果可复制"); return; }
        copyText(lastReport);
        toast("全部结果已复制（" + lastReport.length() + " 字）");
    }

    /** 导出：系统文件选择器写入 .txt，无需存储权限 */
    private void exportAll() {
        if (lastReport == null || lastReport.isEmpty()) { toast("暂无结果可导出"); return; }
        String name = "查询结果_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".txt";
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TITLE, name);
            startActivityForResult(i, REQ_EXPORT);
        } catch (Exception e) {
            // 回退：写应用外部目录
            try {
                java.io.File f = new java.io.File(getExternalFilesDir(null), name);
                java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
                fos.write(lastReport.getBytes(StandardCharsets.UTF_8));
                fos.close();
                toast("已导出到 " + f.getAbsolutePath());
            } catch (Exception e2) {
                toast("导出失败: " + e2.getMessage());
            }
        }
    }

    private static final int REQ_EXPORT = 1001;

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_EXPORT || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            OutputStream os = getContentResolver().openOutputStream(data.getData());
            os.write(lastReport.getBytes(StandardCharsets.UTF_8));
            os.flush();
            os.close();
            toast("已导出 " + lastReport.length() + " 字");
        } catch (Exception e) {
            toast("写入失败: " + e.getMessage());
        }
    }

    // ============ 查询逻辑 ============
    private void doQuery() {
        String raw = input.getText().toString().trim();
        if (TextUtils.isEmpty(raw)) { toast("请先输入号码"); return; }
        String digits = FuzzyId.normalize(raw);
        resultBox.removeAllViews();
        lastMap = null;
        status.setText("查询中…");

        boolean hasWild = digits.indexOf('*') >= 0 || digits.indexOf('?') >= 0;

        if (!hasWild && digits.length() == 11 && digits.startsWith("1")) {
            phoneFlow(digits);
        } else if (!hasWild && digits.length() == 18
                && (Character.isDigit(digits.charAt(17)) || digits.charAt(17) == 'X')) {
            idFlow(digits);
        } else if (fuzzy != null && fuzzy.looksFuzzy(raw)) {
            fuzzyFlow(digits);
        } else {
            status.setText("离线模式");
            LinearLayout err = sectionCard("无法识别", RED_ACCENT);
            err.addView(secText("支持的输入：\n"
                    + "• 11 位手机号\n"
                    + "• 18 位身份证号（精确）\n"
                    + "• 带通配符：110105********002X、1101**、1101051949123****\n"
                    + "• 地区码前缀：42 / 4210 / 421022\n"
                    + "• 17 位（自动补校验位）、15 位老身份证（自动升级）"));
            resultBox.addView(err);
        }
    }

    /** 身份证模糊查询 */
    private void fuzzyFlow(String digits) {
        status.setText("模糊查询中…");
        FuzzyId.Result r = fuzzy.query(digits);

        LinearLayout head = sectionCard("身份证模糊查询", AMBER_ACCENT);
        head.addView(kv("输入", digits, WHITE));
        if (!r.mode.isEmpty()) head.addView(kv("模式", r.mode, TXT));
        if (!r.regionCode.isEmpty()) head.addView(kv("地区码", r.regionCode + "  " + r.regionName, TEAL));
        if (!r.regionName.isEmpty() && r.regionCode.isEmpty()) head.addView(kv("归属", r.regionName, TEAL));
        if (!r.birth.isEmpty()) head.addView(kv("出生", r.birth + "    年龄 " + r.age + " 岁", TXT));
        if (!r.birthHint.isEmpty()) head.addView(kv("出生", r.birthHint, TXT));
        if (!r.gender.isEmpty()) head.addView(kv("性别", r.gender, TXT));
        if (!r.checksum.isEmpty()) head.addView(kv("校验", r.checksum, TEAL));
        resultBox.addView(head);

        StringBuilder rep = new StringBuilder();
        rep.append("=== 身份证模糊查询 ===\n输入: ").append(digits).append("\n");
        rep.append("模式: ").append(r.mode).append("\n");
        if (!r.regionCode.isEmpty()) rep.append("地区: ").append(r.regionCode).append(" ").append(r.regionName).append("\n");
        if (!r.birth.isEmpty()) rep.append("出生: ").append(r.birth).append(" 年龄 ").append(r.age).append(" 岁\n");
        if (!r.birthHint.isEmpty()) rep.append("出生: ").append(r.birthHint).append("\n");
        if (!r.gender.isEmpty()) rep.append("性别: ").append(r.gender).append("\n");
        if (!r.checksum.isEmpty()) rep.append("校验: ").append(r.checksum).append("\n");

        if (!r.notices.isEmpty()) {
            LinearLayout note = sectionCard("推断说明", SUB);
            for (String n : r.notices) {
                note.addView(secText("· " + n));
                rep.append("· ").append(n).append("\n");
            }
            resultBox.addView(note, cardLp(6));
        }

        if (!r.candidates.isEmpty()) {
            LinearLayout cand = sectionCard("候选地区（" + r.candidateCount + " 个"
                    + (r.truncated ? "，仅列前 40" : "") + "）", TEAL);
            for (String c : r.candidates) {
                String[] parts = c.split("\\s+", 2);
                String code = parts.length > 1 ? parts[0] : "";
                String name = parts.length > 1 ? parts[1] : c;
                cand.addView(clickRow(name, code, SUB, "https://www.google.com/maps/search/" + Uri.encode(name)));
                rep.append("  ").append(c).append("\n");
            }
            resultBox.addView(cand, cardLp(6));
        }

        LinearLayout tip = sectionCard("边界", AMBER_ACCENT);
        tip.addView(secText("模糊查询只能推断行政区划、出生与性别这类编码规则内的信息，"
                + "无法反推出完整身份证号或具体个人。同地区同生日的号码有大量重复可能。"));
        resultBox.addView(tip, cardLp(6));

        lastReport = rep.toString();
        toolbar.setVisibility(View.VISIBLE);
        status.setText("模糊查询完成 · " + r.candidateCount + " 个候选地区");
    }

    private void phoneFlow(String tel) {
        LinearLayout card = sectionCard("号段归属（离线）", TEAL);
        if (phoneDat == null) {
            card.addView(secText("号段库未加载"));
        } else {
            PhoneDat.Result r = phoneDat.look(tel);
            if (r == null) card.addView(secText("未匹配到该号段"));
            else {
                card.addView(kv("号码", tel, WHITE));
                card.addView(kv("归属", r.province + " " + r.city, TXT));
                card.addView(kv("运营商", r.carrier, TXT));
                card.addView(kv("邮编 · 区号", r.zip + " · " + r.areaCode, TXT));
                lastReport = "=== 号段归属 ===\n号码: " + tel + "\n归属: " + r.province + " " + r.city
                        + "\n运营商: " + r.carrier + "\n邮编/区号: " + r.zip + " / " + r.areaCode;
            }
        }
        LinearLayout tip = sectionCard("提示", AMBER_ACCENT);
        tip.addView(secText("归属为该号段注册地，不等于持有人当前位置。实时位置依赖聚合服务。"));
        tip.setPadding(dp(16), dp(10), dp(16), dp(10));
        resultBox.addView(card);
        resultBox.addView(tip, cardLp(6));
        serverFlow(tel, "phone");
    }

    private void idFlow(String id) {
        IdCard.Info n = idCard.parse(id);
        LinearLayout card = sectionCard("证件信息（离线）", TEAL);
        if (!n.valid) {
            card.addView(secText("号码无效：" + n.error));
            resultBox.addView(card);
            status.setText("离线模式");
            return;
        }
        card.addView(kv("户籍地", n.region, TXT));
        card.addView(kv("出生", n.birth + "    年龄 " + n.age + " 岁", TXT));
        card.addView(kv("性别", n.gender, TXT));
        resultBox.addView(card);
        serverFlow(id, "idcard");
    }

    private void serverFlow(String idNo, String type) {
        String url = serverUrl.getText().toString().trim();
        if (TextUtils.isEmpty(url)) {
            status.setText("离线模式");
            LinearLayout tip = sectionCard("未配置聚合服务", AMBER_ACCENT);
            tip.addView(secText("填上方服务地址后，可查询各平台注册账户与网络公开信息。"));
            tip.setPadding(dp(16), dp(10), dp(16), dp(10));
            resultBox.addView(tip, cardLp(6));
            return;
        }
        LinearLayout loading = sectionCard("全网关联查询", TEAL);
        loading.addView(secText("请求聚合服务，正在查询各平台注册账户与公开信息…\n多源联网检索通常需 15-30 秒，请稍候"));
        resultBox.addView(loading, cardLp(6));
        final long t0 = System.currentTimeMillis();
        new Thread(() -> remoteQuery(url, type, idNo, t0)).start();
    }

    private void remoteQuery(String url, String type, String id, long t0) {
        String msg;
        try {
            String body = MiniJson.buildObject("id", id, "type", type);
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(15000);
            c.setReadTimeout(90000);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setDoOutput(true);
            try (OutputStream os = c.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            BufferedReader br = new BufferedReader(new InputStreamReader(
                    code >= 400 ? c.getErrorStream() : c.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder resp = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) resp.append(line);
            msg = parseServer(resp.toString(), code, id);
        } catch (Exception e) {
            msg = "请求失败: " + e.getMessage();
        }
        int cost = (int) ((System.currentTimeMillis() - t0) / 1000);
        final String fm = msg;
        final int fc = cost;
        handler.post(() -> renderServerResult(fm, fc));
    }

    private String parseServer(String raw, int code, String id) {
        Map<String, Object> j;
        try { j = MiniJson.parseObject(raw); } catch (Exception e) {
            return "服务返回了无法解析的内容（HTTP " + code + "）";
        }
        Object ok = j.get("ok");
        boolean success = "true".equals(String.valueOf(ok)) || Boolean.TRUE == ok || code < 400;
        if (!success) return "服务返回错误(HTTP " + code + "): " + j.get("msg");

        lastMap = j;
        StringBuilder sb = new StringBuilder();
        // 实时定位（如有）
        if (j.containsKey("lat") && j.containsKey("lng")) {
            try {
                double la = Double.parseDouble(String.valueOf(j.get("lat")));
                double ln = Double.parseDouble(String.valueOf(j.get("lng")));
                sb.append("·经纬度: ").append(String.format(Locale.US, "%.6f", la)).append(", ").append(String.format(Locale.US, "%.6f", ln)).append("\n");
            } catch (Exception e) {}
        }
        if (j.containsKey("address")) sb.append("·位置: ").append(j.get("address")).append("\n");
        if (j.containsKey("time")) sb.append("·时间: ").append(j.get("time")).append("\n");

        // 平台账户列表
        Object accts = j.get("accounts");
        if (accts instanceof List) {
            List<?> list = (List<?>) accts;
            sb.append("\n[平台注册账户] ").append(list.size()).append(" 个发现\n");
            for (Object o : list) {
                if (o instanceof Map) {
                    Map<?, ?> m = (Map<?, ?>) o;
                    sb.append("• ").append(m.get("platform"))
                      .append("  [").append(m.get("category") == null ? "" : m.get("category")).append("]")
                      .append("  ").append(m.get("account"))
                      .append("  ").append(m.get("status") == null ? "" : m.get("status"))
                      .append("\n");
                    if (m.get("how") != null) sb.append("  判定: ").append(m.get("how")).append("\n");
                    if (m.get("fmt") != null) sb.append("  账号格式: ").append(m.get("fmt")).append("\n");
                    if (m.get("site") != null && !"".equals(m.get("site"))) sb.append("  官网: ").append(m.get("site")).append("\n");
                    if (m.get("check") != null && !"".equals(m.get("check"))) sb.append("  查询入口: ").append(m.get("check")).append("\n");
                }
            }
        }

        // 公开信息收集
        Object pubs = j.get("public");
        if (pubs instanceof List) {
            List<?> pl = (List<?>) pubs;
            sb.append("\n[网络公开信息] ").append(pl.size()).append(" 条\n");
            for (Object o : pl) {
                if (o instanceof Map) {
                    Map<?, ?> m = (Map<?, ?>) o;
                    sb.append("• ").append(m.get("source") == null ? "" : m.get("source"))
                      .append("  ").append(m.get("title") == null ? "" : m.get("title"))
                      .append("\n");
                    if (m.get("url") != null) sb.append("  ").append(m.get("url")).append("\n");
                }
            }
        }
        // 暗网 / 泄露检测
        Object dark = j.get("dark");
        if (dark instanceof Map) {
            Map<?, ?> dm = (Map<?, ?>) dark;
            if (dm.containsKey("summary")) sb.append("\n[暗网/泄露检测] ").append(dm.get("summary")).append("\n");
            Object items = dm.get("items");
            if (items instanceof List) {
                for (Object o : (List<?>) items) {
                    if (o instanceof Map) {
                        Map<?, ?> m = (Map<?, ?>) o;
                        String lv = String.valueOf(m.get("level"));
                        String mark = "hit".equals(lv) ? "⚠" : ("info".equals(lv) ? "•" : "○");
                        sb.append(mark).append(" ").append(m.get("source") == null ? "" : m.get("source"))
                          .append(" | ").append(m.get("title") == null ? "" : m.get("title"))
                          .append("\n");
                        if (m.get("url") != null && !"".equals(m.get("url")))
                            sb.append("     ").append(m.get("url")).append("\n");
                    }
                }
            }
        }

        if (j.containsKey("msg")) sb.append("\n·说明: ").append(j.get("msg"));
        return sb.length() == 0 ? "服务响应无内容" : sb.toString();
    }

    private void renderServerResult(String msg, int cost) {
        status.setText("在线查询完成 · 耗时 " + cost + "s");
        lastReport = msg;
        if (lastMap != null) {
            buildResultCards(lastMap);
        } else {
            LinearLayout card = sectionCard("全网关联查询", TEAL);
            card.addView(secText(msg));
            resultBox.addView(card, cardLp(6));
        }
        toolbar.setVisibility(View.VISIBLE);
        ((ScrollView) resultBox.getParent().getParent()).fullScroll(View.FOCUS_DOWN);
    }

    /** 结构化结果卡片：位置 / 平台账户（按类别分组）/ 公开信息 / 暗网 */
    private void buildResultCards(Map<String, Object> j) {
        // ---- 实时位置 ----
        boolean hasPos = j.containsKey("lat") && j.containsKey("lng");
        if (hasPos || j.containsKey("address")) {
            LinearLayout pos = sectionCard("实时位置", TEAL);
            if (hasPos) {
                try {
                    double la = Double.parseDouble(String.valueOf(j.get("lat")));
                    double ln = Double.parseDouble(String.valueOf(j.get("lng")));
                    pos.addView(kv("经纬度", String.format(Locale.US, "%.6f", la) + ", "
                            + String.format(Locale.US, "%.6f", ln), TXT));
                    final String map = "https://uri.amap.com/marker?position=" + ln + "," + la;
                    pos.addView(clickRow("在地图上查看", "点击打开高德地图", TEAL, map));
                } catch (Exception ignored) {}
            }
            if (j.get("address") != null) pos.addView(kv("位置", String.valueOf(j.get("address")), TXT));
            resultBox.addView(pos, cardLp(6));
        }

        // ---- 平台账户：按类别分组 ----
        Object accts = j.get("accounts");
        if (accts instanceof List) {
            List<?> list = (List<?>) accts;
            Map<String, List<Map<?, ?>>> groups = new LinkedHashMap<String, List<Map<?, ?>>>();
            for (Object o : list) {
                if (!(o instanceof Map)) continue;
                Map<?, ?> m = (Map<?, ?>) o;
                String cat = m.get("category") == null ? "其它" : String.valueOf(m.get("category"));
                List<Map<?, ?>> g = groups.get(cat);
                if (g == null) { g = new ArrayList<Map<?, ?>>(); groups.put(cat, g); }
                g.add(m);
            }
            // 汇总卡
            LinearLayout sum = sectionCard("平台账户检测 · " + list.size() + " 个平台", TEAL);
            sum.addView(secText("下列平台均未开放匿名查询注册状态（服务端标记「需授权通道」）。"
                    + "每个平台给出账号格式与官方查询入口，点条目可直接打开核验。"));
            StringBuilder catLine = new StringBuilder();
            for (Map.Entry<String, List<Map<?, ?>>> e : groups.entrySet()) {
                if (catLine.length() > 0) catLine.append(" · ");
                catLine.append(e.getKey()).append(" ").append(e.getValue().size());
            }
            sum.addView(kv("分类", catLine.toString(), SUB));
            resultBox.addView(sum, cardLp(6));

            for (Map.Entry<String, List<Map<?, ?>>> e : groups.entrySet()) {
                LinearLayout g = sectionCard(e.getKey() + " · " + e.getValue().size(), getCatAccent(e.getKey()));
                for (Map<?, ?> m : e.getValue()) {
                    String plat = String.valueOf(m.get("platform"));
                    String acct = m.get("account") == null ? "" : String.valueOf(m.get("account"));
                    String st = m.get("status") == null ? "" : String.valueOf(m.get("status"));
                    String fmt = m.get("fmt") == null ? "" : String.valueOf(m.get("fmt"));
                    String check = m.get("check") == null ? "" : String.valueOf(m.get("check"));
                    String how = m.get("how") == null ? "" : String.valueOf(m.get("how"));
                    String site = m.get("site") == null ? "" : String.valueOf(m.get("site"));

                    // 主行：平台名 + 状态芯片
                    LinearLayout mainRow = new LinearLayout(this);
                    mainRow.setOrientation(LinearLayout.HORIZONTAL);
                    mainRow.setGravity(Gravity.CENTER_VERTICAL);
                    TextView pt = new TextView(this);
                    pt.setText(plat);
                    pt.setTextSize(13);
                    pt.setTextColor(TXT);
                    pt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    mainRow.addView(pt);
                    int stColor = st.contains("需授权") ? RED_ACCENT : (st.contains("已注册") ? GREEN_OK : TEAL);
                    mainRow.addView(statusChip(st, stColor));
                    mainRow.addView(new View(this) {{ setLayoutParams(new LinearLayout.LayoutParams(0, 0, 1)); }});

                    g.addView(mainRow);

                    // 副说明：账号 + 判定 + 格式 + 官网
                    StringBuilder sub = new StringBuilder();
                    sub.append("账号：").append(acct);
                    if (!how.isEmpty()) sub.append("   判定：").append(how);
                    if (!fmt.isEmpty()) sub.append("   格式：").append(fmt);
                    if (!site.isEmpty()) sub.append("   官网：").append(site);
                    g.addView(secText(sub.toString()));

                    // 查询入口（可点击）
                    if (!check.isEmpty()) {
                        g.addView(clickRow("打开查询入口", check, AMBER_ACCENT, check));
                    }
                }
                resultBox.addView(g, cardLp(6));
            }
        }

        // ---- 公开信息 ----
        Object pubs = j.get("public");
        if (pubs instanceof List && !((List<?>) pubs).isEmpty()) {
            List<?> pl = (List<?>) pubs;
            LinearLayout card = sectionCard("网络公开信息 · " + pl.size() + " 条", AMBER_ACCENT);
            card.addView(secText("搜索引擎暴露面检索结果，可能误报，点条目打开原文核验。"));
            for (Object o : pl) {
                if (!(o instanceof Map)) continue;
                Map<?, ?> m = (Map<?, ?>) o;
                String title = m.get("title") == null ? "" : String.valueOf(m.get("title"));
                String src = m.get("source") == null ? "" : String.valueOf(m.get("source"));
                String url = m.get("url") == null ? "" : String.valueOf(m.get("url"));
                card.addView(clickRow(title, src + (url.isEmpty() ? "" : "\n" + url), SUB, url));
            }
            resultBox.addView(card, cardLp(6));
        }

        // ---- 暗网 / 泄露 ----
        Object dark = j.get("dark");
        if (dark instanceof Map) {
            Map<?, ?> dm = (Map<?, ?>) dark;
            String summary = dm.get("summary") == null ? "" : String.valueOf(dm.get("summary"));
            Object items = dm.get("items");
            int cnt = items instanceof List ? ((List<?>) items).size() : 0;
            LinearLayout card = sectionCard("暗网 / 泄露检测 · " + cnt + " 项", RED_ACCENT);
            if (!summary.isEmpty()) card.addView(kv("结论", summary, TXT));
            if (items instanceof List) {
                for (Object o : (List<?>) items) {
                    if (!(o instanceof Map)) continue;
                    Map<?, ?> m = (Map<?, ?>) o;
                    String lv = String.valueOf(m.get("level"));
                    String src = m.get("source") == null ? "" : String.valueOf(m.get("source"));
                    String title = m.get("title") == null ? "" : String.valueOf(m.get("title"));
                    String url = m.get("url") == null ? "" : String.valueOf(m.get("url"));
                    int accent = "hit".equals(lv) ? RED_ACCENT : ("info".equals(lv) ? AMBER_ACCENT : SUB);
                    String mark = "hit".equals(lv) ? "⚠ 命中 · " : ("info".equals(lv) ? "• " : "○ ");
                    card.addView(clickRow(mark + src, title + (url.isEmpty() ? "" : "\n" + url), accent, url));
                }
            }
            resultBox.addView(card, cardLp(6));
        }

        // ---- 说明 ----
        if (j.get("msg") != null) {
            LinearLayout tip = sectionCard("说明", SUB);
            tip.addView(secText(String.valueOf(j.get("msg"))));
            tip.setPadding(dp(16), dp(10), dp(16), dp(12));
            resultBox.addView(tip, cardLp(6));
        }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    /** 分类对应强调色 */
    private int getCatAccent(String cat) {
        switch (cat) {
            case "社交": return TEAL;
            case "短视频": return 0xFFBB86FC;
            case "视频": return 0xFF03DAC6;
            case "社区": return 0xFFCF6679;
            case "技术": return 0xFF3700B3;
            case "电商": return AMBER_ACCENT;
            case "生活": return 0xFF00E676;
            case "出行": return 0xFF29B6F6;
            case "支付": return 0xFFFF5252;
            case "境外社交": return 0xFF1E88E5;
            case "境外视频": return 0xFF7C4DFF;
            case "境外社区": return 0xFF00ACC1;
            case "境外直播": return 0xFFD81B60;
            case "直播": return 0xFFC51162;
            case "手机账号": return 0xFF43A047;
            case "政务": return RED_ACCENT;
            case "职场": return 0xFF5E35B1;
            case "境外职场": return 0xFF5E35B1;
            default: return TEAL;
        }
    }

    private GradientDrawable round(int fill, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        return g;
    }

    private GradientDrawable grad(int c1, int c2) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(dp(10));
        return g;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private static final int WHITE = Color.WHITE;
}
