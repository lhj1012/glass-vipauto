package com.glacc.vipbot;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** 给梨VIP助手 · MIUIX 风格界面 + iOS 液态玻璃悬浮底栏 */
public class MainActivity extends Activity {
    private static final int C_ACCENT = 0xFF3482FF;
    private static final int C_ACCENT_D = 0xFF2B6FE0;
    private static final int C_BG = 0xFFF3F4F8;
    private static final int C_CARD = 0xFFFFFFFF;
    private static final int C_TEXT = 0xFF191C22;
    private static final int C_SUB = 0xFF81848C;
    private static final int C_GREEN = 0xFF1FA84E;
    private static final int C_RED = 0xFFD9463B;
    private static final int C_GLASS = 0xC8FFFFFF;   // 半透明白（玻璃）
    private static final int C_GLASS_STROKE = 0x66FFFFFF;

    private TextView tvTokenState, tvTokenDetail, tvState, tvLog;
    private EditText etGap;
    private Button btnRun, btnStop, btnToken;
    private Switch swTc, swSignin, swAd, swTimed, swCard, swGame, swWish;
    private LinearLayout pageRun, pageCfg;
    private FrameLayout root;
    private LinearLayout tabBar;
    private TextView tabRun, tabCfg;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled = false, running = false;
    private final StringBuilder logBuf = new StringBuilder();
    private ApiClient api;
    private int tab = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { getWindow().setStatusBarColor(C_BG); getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR); } catch (Throwable ignore) {}
        buildUi();
        showTab(0);
        loadToken();
        refreshState("就绪");
    }

    private int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    private GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color);
        g.setCornerRadius(dp((int) radiusDp)); return g;
    }
    private GradientDrawable roundStroke(int color, float radiusDp, int strokeColor, int strokePx) {
        GradientDrawable g = round(color, radiusDp); g.setStroke(strokePx, strokeColor); return g;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(12), dp(16), dp(12));
        c.setBackground(round(C_CARD, 22));
        c.setElevation(dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8); c.setLayoutParams(lp);
        return c;
    }
    private TextView label(String s, int color, int sp, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD); return t;
    }
    private Button button(String s, int bgColor, int textColor) {
        Button b = new Button(this); b.setText(s); b.setTextColor(textColor); b.setTextSize(15);
        b.setAllCaps(false); b.setBackground(round(bgColor, 14));
        b.setPadding(dp(10), dp(6), dp(10), dp(6)); b.setStateListAnimator(null); return b;
    }
    private Switch sw(String key, boolean def) {
        Switch s = new Switch(this);
        s.setChecked(Store.on(this, key, def));
        s.setOnCheckedChangeListener((v, checked) -> Store.setOn(this, key, checked));
        return s;
    }
    private LinearLayout switchRow(String title, String sub, Switch s) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        left.addView(label(title, C_TEXT, 15, true));
        if (sub != null && sub.length() > 0) left.addView(label(sub, C_SUB, 12, false));
        row.addView(left); row.addView(s);
        return row;
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(C_BG);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(10), dp(16), 0); // 不预留：内容延伸到悬浮栏下方（栏浮在内容上）

        // MIUIX 大标题
        TextView title = label("给梨VIP助手", C_TEXT, 24, true);
        title.setPadding(dp(4), dp(4), 0, dp(0));
        content.addView(title);
        TextView sub = label("任务中心时长 · 福利金币 · 心愿工坊打卡", C_SUB, 13, false);
        sub.setPadding(dp(4), 0, 0, dp(4));
        content.addView(sub);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, 0, 0, dp(16));

        // ===== 页面1：启动 =====
        pageRun = new LinearLayout(this);
        pageRun.setOrientation(LinearLayout.VERTICAL);

        LinearLayout c1 = card();
        c1.addView(label("登录状态", C_SUB, 12, false));
        tvTokenState = label("● 未获取", C_RED, 19, true);
        tvTokenState.setPadding(0, dp(4), 0, 0); c1.addView(tvTokenState);
        tvTokenDetail = label("", C_SUB, 12, false);
        tvTokenDetail.setPadding(0, dp(3), 0, dp(10)); c1.addView(tvTokenDetail);
        btnToken = button("用 Root 刷新 Token", 0xFFE9F1FF, C_ACCENT);
        btnToken.setOnClickListener(v -> loadToken()); c1.addView(btnToken);
        pageRun.addView(c1);

        LinearLayout c2 = card();
        btnRun = button("启动", C_ACCENT, 0xFFFFFFFF);
        btnRun.setTextSize(19); btnRun.setTypeface(Typeface.DEFAULT_BOLD);
        btnRun.setPadding(dp(8), dp(14), dp(8), dp(14));
        btnRun.setOnClickListener(v -> startRun());
        c2.addView(btnRun);
        btnStop = button("停止", 0xFFF0F1F5, C_SUB);
        btnStop.setEnabled(false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(8); c2.addView(btnStop, sp);
        btnStop.setOnClickListener(v -> stopRun());
        tvState = label("状态：就绪", C_ACCENT, 14, true);
        tvState.setPadding(0, dp(10), 0, 0); c2.addView(tvState);
        pageRun.addView(c2);

        LinearLayout c3 = card();
        c3.addView(label("运行日志", C_SUB, 12, false));
        tvLog = new TextView(this);
        tvLog.setTextSize(12); tvLog.setTypeface(Typeface.MONOSPACE);
        tvLog.setTextColor(0xFF3A3F47); tvLog.setTextIsSelectable(true);
        tvLog.setPadding(0, dp(6), 0, 0); c3.addView(tvLog);
        pageRun.addView(c3);
        body.addView(pageRun);

        // ===== 页面2：设置 =====
        pageCfg = new LinearLayout(this);
        pageCfg.setOrientation(LinearLayout.VERTICAL);

        LinearLayout s1 = card();
        s1.addView(label("每任务间隔（毫秒）", C_SUB, 12, false));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        etGap = new EditText(this);
        etGap.setInputType(InputType.TYPE_CLASS_NUMBER);
        etGap.setText(String.valueOf(Store.getGap(this)));
        etGap.setTextSize(19); etGap.setTextColor(C_TEXT);
        etGap.setBackgroundTintList(ColorStateList.valueOf(C_ACCENT));
        row.addView(etGap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button bApply = button("应用", C_ACCENT, 0xFFFFFFFF);
        bApply.setOnClickListener(v -> { setGapFromUi(); toast("间隔已设为 " + Store.getGap(this) + " ms"); });
        row.addView(bApply); s1.addView(row);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL); chips.setPadding(0, dp(6), 0, 0);
        int[] presets = {1000, 5000, 10000, 20000};
        for (int p : presets) {
            Button b = button(p + "ms", 0xFFF2F4F8, C_ACCENT);
            b.setTextSize(12);
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp2.rightMargin = dp(5); chips.addView(b, lp2);
            b.setOnClickListener(v -> { etGap.setText(String.valueOf(p)); setGapFromUi(); });
        }
        s1.addView(chips);
        pageCfg.addView(s1);

        LinearLayout s2 = card();
        s2.addView(label("选择要执行的任务（开关）", C_SUB, 12, false));
        swTc = sw(Store.K_TC, true);         s2.addView(switchRow("任务中心 · 领 VIP 时长", "广告任务，按阶段自动上报（阶段 1~N）", swTc));
        swSignin = sw(Store.K_W_SIGNIN, true); s2.addView(switchRow("福利 · 每日签到", "连续签到 7 天得 1000 金币", swSignin));
        swAd = sw(Store.K_W_AD, true);       s2.addView(switchRow("福利 · 看广告", "看广告得金币（3 次）", swAd));
        swTimed = sw(Store.K_W_TIMED, true); s2.addView(switchRow("福利 · 定时领奖励", "仅在指定时段可领（7-11 / 12-15 / 17-23 点）", swTimed));
        swCard = sw(Store.K_W_CARD, true);   s2.addView(switchRow("福利 · 补签卡任务", "分时段领补签卡（心愿工坊用）", swCard));
        swGame = sw(Store.K_W_GAME, true);   s2.addView(switchRow("福利 · 玩小游戏", "需在给梨内真实登录游戏（接口无法自动完成）", swGame));
        swWish = sw(Store.K_WISH, true);   s2.addView(switchRow("心愿工坊 · 每日打卡", "看广告完成任务后自动签到", swWish));
        pageCfg.addView(s2);

        LinearLayout s3 = card();
        TextView note = label("· 启动会按上面开关依次执行，未开启的任务不会被做。\n"
                + "· 间隔越大越安全，默认 10000ms。\n"
                + "· 定时领奖励 / 补签卡按时间段自动执行，不在时段会跳过。\n"
                + "· 玩小游戏需在给梨内真实登录游戏才会发奖，脚本只提示不代玩。", C_SUB, 11, false);
        s3.addView(note);
        pageCfg.addView(s3);
        body.addView(pageCfg);

        sv.addView(body);
        content.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ===== iOS 液态玻璃悬浮底栏 =====
        FrameLayout glassBar = new FrameLayout(this);
        glassBar.setElevation(dp(12));

        // 底层：模糊玻璃板（只做背景，不含文字）
        View glass = new View(this);
        GradientDrawable gbg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xE6FFFFFF, 0xC4FFFFFF, 0xB0FFFFFF});
        gbg.setCornerRadius(dp(22));
        gbg.setStroke(dp(1), 0x99FFFFFF);
        glass.setBackground(gbg);
        // 不使用 RenderEffect（本机渲染异常）；改为多层半透明高光玻璃质感
        glassBar.addView(glass, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 上层：tab 文字与选中胶囊（不被模糊）
        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setGravity(Gravity.CENTER_VERTICAL);
        tabBar.setPadding(dp(6), dp(6), dp(6), dp(6));
        tabRun = makeTab("启动");
        tabCfg = makeTab("设置");
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        tlp.rightMargin = dp(6); tabBar.addView(tabRun, tlp);
        tabBar.addView(tabCfg, new LinearLayout.LayoutParams(0, dp(44), 1f));
        tabRun.setOnClickListener(v -> showTab(0));
        tabCfg.setOnClickListener(v -> showTab(1));
        glassBar.addView(tabBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        bp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        bp.setMargins(dp(20), 0, dp(20), dp(14));
        root.addView(glassBar, bp);

        setContentView(root);
    }

    private TextView makeTab(String text) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(16); t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private void showTab(int t) {
        tab = t;
        pageRun.setVisibility(t == 0 ? View.VISIBLE : View.GONE);
        pageCfg.setVisibility(t == 1 ? View.VISIBLE : View.GONE);
        styleTab(tabRun, t == 0);
        styleTab(tabCfg, t == 1);
    }
    private void styleTab(TextView v, boolean sel) {
        if (sel) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(0xB03082FF); // 选中胶囊：半透明蓝玻璃
            g.setCornerRadius(dp(22));
            g.setStroke(dp(1), 0x66FFFFFF);
            v.setBackground(g); v.setTextColor(Color.WHITE);
        } else {
            GradientDrawable g = new GradientDrawable();
            g.setColor(0x00FFFFFF);
            g.setCornerRadius(dp(22));
            v.setBackground(g); v.setTextColor(0xFF3A6FD8);
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private void setGapFromUi() {
        try { int g = Integer.parseInt(etGap.getText().toString().trim());
            if (g < 100) g = 100; if (g > 60000) g = 60000; Store.setGap(this, g); etGap.setText(String.valueOf(g));
        } catch (Exception e) { Store.setGap(this, Store.DEFAULT_GAP); }
    }
    private void refreshState(String s) { tvState.setText("状态：" + s); }

    private void loadToken() {
        refreshState("正在用 root 获取 token…");
        new Thread(() -> {
            TokenReader.Cred c = null; String e = "";
            try { c = TokenReader.readByRoot(); e = TokenReader.lastError; } catch (Throwable th) { e = "EX:" + th; }
            final TokenReader.Cred fc = c; final String fe = e;
            ui.post(() -> {
                if (fc == null) {
                    tvTokenState.setText("● 未获取"); tvTokenState.setTextColor(C_RED);
                    tvTokenDetail.setText("root 读取失败：" + fe); api = null;
                } else {
                    tvTokenState.setText("● 已获取 · 用户 " + fc.sub); tvTokenState.setTextColor(C_GREEN);
                    tvTokenDetail.setText("Access Token: " + mask(fc.accessToken));
                    api = new ApiClient(MainActivity.this::appendLog);
                    api.token = fc.accessToken; api.userId = fc.sub;
                }
                refreshState("就绪");
            });
        }, "token-load").start();
    }
    private String mask(String s) { if (s == null) return ""; return s.length() <= 16 ? s : s.substring(0, 8) + "…" + s.substring(s.length() - 8); }
    private void appendLog(String s) { ui.post(() -> { logBuf.append(s).append('\n'); if (logBuf.length() > 8000) logBuf.delete(0, logBuf.length() - 6000); tvLog.setText(logBuf.toString()); }); }

    private void startRun() {
        if (running) return;
        if (api == null) { toast("请先点“用 Root 刷新 Token”"); return; }
        setGapFromUi();
        running = true; cancelled = false; btnRun.setEnabled(false); btnStop.setEnabled(true);
        logBuf.setLength(0); appendLog("启动，间隔 " + Store.getGap(this) + " ms"); refreshState("执行中…");
        final ApiClient useApi = api;
        final Bot.Cfg cfg = new Bot.Cfg();
        cfg.taskCenter = swTc.isChecked(); cfg.wSignin = swSignin.isChecked(); cfg.wAd = swAd.isChecked();
        cfg.wTimed = swTimed.isChecked(); cfg.wCard = swCard.isChecked();
        cfg.wGame = swGame.isChecked();
        cfg.wish = swWish.isChecked(); cfg.gapMs = Store.getGap(this);
        new Thread(() -> {
            Bot bot = new Bot(useApi, new Bot.Cb() {
                @Override public void log(String s) { appendLog(s); }
                @Override public void state(String s) { ui.post(() -> refreshState(s)); }
                @Override public boolean cancelled() { return cancelled; }
            }, cfg);
            Bot.Result r = bot.runOneShot();
            ui.post(() -> {
                appendLog("=== 结束：成功 " + r.ok + "，失败 " + r.fail + "，共 " + r.total + " ===");
                running = false; btnRun.setEnabled(true); btnStop.setEnabled(false);
                refreshState("完成（成功 " + r.ok + "）");
            });
        }, "vipbot-worker").start();
    }
    private void stopRun() { cancelled = true; appendLog("已请求停止…"); }
}
