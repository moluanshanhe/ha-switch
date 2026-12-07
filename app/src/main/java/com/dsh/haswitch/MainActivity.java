package com.dsh.haswitch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String[] ACTIONS = {"切换 (toggle)", "打开 (turn_on)", "关闭 (turn_off)", "自定义服务"};
    private static final String[] ACTION_CODES = {
        Prefs.ACTION_TOGGLE, Prefs.ACTION_TURN_ON, Prefs.ACTION_TURN_OFF, Prefs.ACTION_CUSTOM};

    // Palette
    private static final int C_BG = 0xFFF3F6FA;
    private static final int C_SURFACE = 0xFFFFFFFF;
    private static final int C_SURFACE_MUTED = 0xFFF8FAFC;
    private static final int C_PRIMARY = 0xFF0284C7;
    private static final int C_PRIMARY_DARK = 0xFF0369A1;
    private static final int C_PRIMARY_SOFT = 0xFFE0F2FE;
    private static final int C_TEXT_PRIMARY = 0xFF0F172A;
    private static final int C_TEXT_SECONDARY = 0xFF475569;
    private static final int C_TEXT_MUTED = 0xFF64748B;
    private static final int C_BORDER = 0xFFE2E8F0;
    private static final int C_BORDER_STRONG = 0xFFCBD5E1;
    private static final int C_DIVIDER = 0xFFF1F5F9;

    private static final int C_SUCCESS_BG = 0xFFECFDF5;
    private static final int C_SUCCESS_BORDER = 0xFFA7F3D0;
    private static final int C_SUCCESS_TEXT = 0xFF065F46;
    private static final int C_ERROR_BG = 0xFFFEF2F2;
    private static final int C_ERROR_BORDER = 0xFFFECACA;
    private static final int C_ERROR_TEXT = 0xFF991B1B;
    private static final int C_DANGER_TEXT = 0xFFDC2626;
    private static final int C_RIPPLE_DARK = 0x1A0F172A;
    private static final int C_RIPPLE_LIGHT = 0x33FFFFFF;

    private static final int STATUS_INFO = 0;
    private static final int STATUS_OK = 1;
    private static final int STATUS_ERR = 2;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private HaApi api;

    private EditText etHost, etPort, etToken, etDns;
    private Switch swHttps, swTrustAll, swFallback;
    private TextView tvStatus, tvResolve, tvAddr, tvEntityCount;
    private LinearLayout llEntities, llTileRows;
    private TextView btnTest;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        api = HaApi.get(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(C_BG);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page, new ViewGroup.LayoutParams(-1, -2));
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                View decor = getWindow().getDecorView();
                WindowInsetsController wic = decor != null ? decor.getWindowInsetsController() : null;
                if (wic != null) {
                    wic.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
                }
            } catch (RuntimeException ignored) {
            }
        }

        // ---- Hero Header ----
        LinearLayout heroBanner = new LinearLayout(this);
        heroBanner.setOrientation(LinearLayout.VERTICAL);
        heroBanner.setPadding(dp(20), dp(20), dp(20), dp(22));
        GradientDrawable heroGrad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] {C_PRIMARY, C_PRIMARY_DARK});
        heroBanner.setBackground(heroGrad);
        page.addView(heroBanner, matchWrap());

        LinearLayout brandRow = row(heroBanner);
        LinearLayout iconBox = new LinearLayout(this);
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(roundedBg(0x24FFFFFF, 0x33FFFFFF, dp(1), 12));
        ImageView ivLogo = new ImageView(this);
        ivLogo.setImageResource(R.drawable.ic_tile);
        ivLogo.setColorFilter(Color.WHITE);
        iconBox.addView(ivLogo, new LinearLayout.LayoutParams(dp(22), dp(22)));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        iconLp.setMarginEnd(dp(12));
        brandRow.addView(iconBox, iconLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleColLp = new LinearLayout.LayoutParams(0, -2, 1f);
        brandRow.addView(titleCol, titleColLp);

        LinearLayout titleLine = new LinearLayout(this);
        titleLine.setOrientation(LinearLayout.HORIZONTAL);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);
        titleCol.addView(titleLine, matchWrap());

        TextView tvHeroTitle = new TextView(this);
        tvHeroTitle.setText(getString(R.string.app_name));
        tvHeroTitle.setTextColor(Color.WHITE);
        tvHeroTitle.setTextSize(21);
        tvHeroTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        titleLine.addView(tvHeroTitle);

        TextView tvVer = badge(titleLine, "v1.3", 0x26FFFFFF, Color.WHITE);
        ((LinearLayout.LayoutParams) tvVer.getLayoutParams()).setMarginStart(dp(8));

        TextView tvHeroSub = new TextView(this);
        tvHeroSub.setText("Home Assistant 直连控制 · 实时 UDP DNS");
        tvHeroSub.setTextColor(0xD6FFFFFF);
        tvHeroSub.setTextSize(12);
        tvHeroSub.setPadding(0, dp(2), 0, 0);
        titleCol.addView(tvHeroSub, matchWrap());

        LinearLayout summaryBox = new LinearLayout(this);
        summaryBox.setOrientation(LinearLayout.VERTICAL);
        summaryBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        summaryBox.setBackground(roundedBg(0x1CFFFFFF, 0x29FFFFFF, dp(1), 12));
        LinearLayout.LayoutParams sumLp = matchWrap();
        sumLp.topMargin = dp(14);
        heroBanner.addView(summaryBox, sumLp);

        tvAddr = new TextView(this);
        tvAddr.setTextColor(Color.WHITE);
        tvAddr.setTextSize(13);
        tvAddr.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tvAddr.setTextIsSelectable(true);
        summaryBox.addView(tvAddr, matchWrap());

        tvResolve = new TextView(this);
        tvResolve.setTextColor(0xFFD6F0FF);
        tvResolve.setTextSize(11.5f);
        tvResolve.setPadding(0, dp(3), 0, 0);
        tvResolve.setTextIsSelectable(true);
        tvResolve.setVisibility(View.GONE);
        summaryBox.addView(tvResolve, matchWrap());

        // ---- Main Content ----
        LinearLayout contentBox = new LinearLayout(this);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        contentBox.setPadding(dp(16), dp(16), dp(16), dp(28));
        page.addView(contentBox, matchWrap());

        // Apply edge-to-edge / status bar & navigation bar insets safely
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets sys = insets.getInsets(WindowInsets.Type.systemBars());
                top = sys.top;
                bottom = sys.bottom;
            } else {
                top = getLegacyInsetTop(insets);
                bottom = getLegacyInsetBottom(insets);
            }
            heroBanner.setPadding(dp(20), top + dp(18), dp(20), dp(22));
            contentBox.setPadding(dp(16), dp(16), dp(16), bottom + dp(28));
            return insets;
        });

        // ---- Card 1: Server & Network ----
        LinearLayout serverCard = card(contentBox);
        LinearLayout serverHdr = row(serverCard);
        TextView tvServerTitle = new TextView(this);
        tvServerTitle.setText("服务器与网络");
        tvServerTitle.setTextSize(16.5f);
        tvServerTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tvServerTitle.setTextColor(C_TEXT_PRIMARY);
        serverHdr.addView(tvServerTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        badge(serverHdr, "REST API", C_PRIMARY_SOFT, C_PRIMARY_DARK);

        fieldLabel(serverCard, "访问域名或 IP");
        {
            boolean defPort = (!prefs.https() && prefs.port() == 80) || (prefs.https() && prefs.port() == 443);
            String hostText = prefs.host();
            if (hostText.indexOf(':') >= 0 && !hostText.startsWith("[")) hostText = "[" + hostText + "]";
            String shownHost = defPort || prefs.host().isEmpty() ? prefs.host() : hostText + ":" + prefs.port();
            etHost = styledField(serverCard, "例如 home.example.duckdns.org:8123", shownHost, false);
        }

        LinearLayout portRow = row(serverCard);
        ((LinearLayout.LayoutParams) portRow.getLayoutParams()).topMargin = dp(2);

        LinearLayout portCol = new LinearLayout(this);
        portCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams portColLp = new LinearLayout.LayoutParams(0, -2, 1f);
        portRow.addView(portCol, portColLp);
        fieldLabel(portCol, "端口");
        etPort = styledField(portCol, "8123", String.valueOf(prefs.port()), false);
        etPort.setInputType(InputType.TYPE_CLASS_NUMBER);

        LinearLayout httpsBox = new LinearLayout(this);
        httpsBox.setOrientation(LinearLayout.HORIZONTAL);
        httpsBox.setGravity(Gravity.CENTER_VERTICAL);
        httpsBox.setPadding(dp(12), dp(9), dp(10), dp(9));
        httpsBox.setBackground(roundedBg(C_SURFACE_MUTED, C_BORDER_STRONG, dp(1), 12));
        LinearLayout.LayoutParams httpsLp = new LinearLayout.LayoutParams(-2, -2);
        httpsLp.setMarginStart(dp(10));
        httpsLp.topMargin = dp(22);
        portRow.addView(httpsBox, httpsLp);

        TextView tvHttpsLbl = new TextView(this);
        tvHttpsLbl.setText("HTTPS");
        tvHttpsLbl.setTextSize(13.5f);
        tvHttpsLbl.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tvHttpsLbl.setTextColor(C_TEXT_PRIMARY);
        tvHttpsLbl.setPadding(0, 0, dp(6), 0);
        httpsBox.addView(tvHttpsLbl);
        swHttps = new Switch(this);
        swHttps.setChecked(prefs.https());
        httpsBox.addView(swHttps);
        httpsBox.setOnClickListener(v -> swHttps.toggle());

        fieldLabel(serverCard, "长期访问令牌（HA → 用户资料 → 安全）");
        LinearLayout tokenRow = row(serverCard);
        etToken = styledField(tokenRow, "粘贴 Home Assistant Long-Lived Token", prefs.token(), true);
        ((LinearLayout.LayoutParams) etToken.getLayoutParams()).width = 0;
        ((LinearLayout.LayoutParams) etToken.getLayoutParams()).weight = 1f;
        final boolean[] tokenVisible = {false};
        TextView btnToggleToken = chipButton(tokenRow, "显示", C_DIVIDER, C_TEXT_SECONDARY, C_RIPPLE_DARK, null);
        ((LinearLayout.LayoutParams) btnToggleToken.getLayoutParams()).setMarginStart(dp(8));
        btnToggleToken.setOnClickListener(v -> {
            tokenVisible[0] = !tokenVisible[0];
            int sel = etToken.getSelectionEnd();
            etToken.setTransformationMethod(tokenVisible[0]
                    ? HideReturnsTransformationMethod.getInstance()
                    : PasswordTransformationMethod.getInstance());
            if (sel >= 0) etToken.setSelection(Math.min(sel, etToken.getText().length()));
            btnToggleToken.setText(tokenVisible[0] ? "隐藏" : "显示");
        });

        divider(serverCard);

        fieldLabel(serverCard, "UDP DNS 服务器（可选，逗号分隔）");
        etDns = styledField(serverCard, "留空默认 223.5.5.5, 119.29.29.29", prefs.dnsServersText(), false);

        swFallback = styledSwitchRow(serverCard,
                "解析失败时回退系统 DNS",
                "关闭可避免路由器/系统缓存导致 DDNS 失效",
                prefs.dnsFallback());
        swTrustAll = styledSwitchRow(serverCard,
                "信任所有 HTTPS 证书",
                "仅自签名证书或内网 IP HTTPS 时开启",
                prefs.trustAllCerts());

        LinearLayout btnRow = row(serverCard);
        ((LinearLayout.LayoutParams) btnRow.getLayoutParams()).topMargin = dp(12);
        btnTest = actionButton(btnRow, "保存并测试连接", true, 1f, v -> testConnection());
        TextView btnSave = actionButton(btnRow, "仅保存", false, 0f, v -> save(true));
        ((LinearLayout.LayoutParams) btnSave.getLayoutParams()).setMarginStart(dp(10));

        tvStatus = new TextView(this);
        tvStatus.setTextSize(13);
        tvStatus.setPadding(dp(12), dp(10), dp(12), dp(10));
        tvStatus.setTextIsSelectable(true);
        tvStatus.setVisibility(View.GONE);
        LinearLayout.LayoutParams stLp = matchWrap();
        stLp.topMargin = dp(10);
        serverCard.addView(tvStatus, stLp);

        // ---- Section 2: Devices ----
        LinearLayout devHdr = row(contentBox);
        ((LinearLayout.LayoutParams) devHdr.getLayoutParams()).topMargin = dp(8);
        ((LinearLayout.LayoutParams) devHdr.getLayoutParams()).bottomMargin = dp(10);

        LinearLayout devTitleGroup = new LinearLayout(this);
        devTitleGroup.setOrientation(LinearLayout.HORIZONTAL);
        devTitleGroup.setGravity(Gravity.CENTER_VERTICAL);
        devHdr.addView(devTitleGroup, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView tvDevTitle = new TextView(this);
        tvDevTitle.setText("设备列表");
        tvDevTitle.setTextSize(17.5f);
        tvDevTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tvDevTitle.setTextColor(C_TEXT_PRIMARY);
        devTitleGroup.addView(tvDevTitle);

        tvEntityCount = badge(devTitleGroup, "0 个", C_DIVIDER, C_TEXT_SECONDARY);
        ((LinearLayout.LayoutParams) tvEntityCount.getLayoutParams()).setMarginStart(dp(8));

        chipButton(devHdr, "＋ 添加设备", C_PRIMARY, Color.WHITE, C_RIPPLE_LIGHT, v -> showAddDialog(null));

        llEntities = new LinearLayout(this);
        llEntities.setOrientation(LinearLayout.VERTICAL);
        contentBox.addView(llEntities, matchWrap());

        // ---- Card 3: Quick Settings Tiles ----
        LinearLayout tilesCard = card(contentBox);
        ((LinearLayout.LayoutParams) tilesCard.getLayoutParams()).topMargin = dp(6);
        LinearLayout tileHdr = row(tilesCard);
        TextView tvTileTitle = new TextView(this);
        tvTileTitle.setText("通知栏快捷开关");
        tvTileTitle.setTextSize(16.5f);
        tvTileTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tvTileTitle.setTextColor(C_TEXT_PRIMARY);
        tileHdr.addView(tvTileTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        badge(tileHdr, "6 个槽位", C_PRIMARY_SOFT, C_PRIMARY_DARK);

        TextView tvTileHint = new TextView(this);
        tvTileHint.setText("绑定设备后，下拉通知栏 → 编辑 → 将「HA 开关 1~6」拖入快捷面板即可一键切换。");
        tvTileHint.setTextSize(12);
        tvTileHint.setTextColor(C_TEXT_MUTED);
        tvTileHint.setPadding(0, dp(4), 0, dp(10));
        tilesCard.addView(tvTileHint, matchWrap());

        llTileRows = new LinearLayout(this);
        llTileRows.setOrientation(LinearLayout.VERTICAL);
        tilesCard.addView(llTileRows, matchWrap());

        // ---- Card 4: About ----
        LinearLayout aboutCard = new LinearLayout(this);
        aboutCard.setOrientation(LinearLayout.VERTICAL);
        aboutCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        aboutCard.setBackground(roundedBg(C_SURFACE_MUTED, C_BORDER, dp(1), 14));
        LinearLayout.LayoutParams abLp = matchWrap();
        abLp.bottomMargin = dp(8);
        contentBox.addView(aboutCard, abLp);

        TextView tvAboutTitle = new TextView(this);
        tvAboutTitle.setText("工作原理与小技巧");
        tvAboutTitle.setTextSize(13.5f);
        tvAboutTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tvAboutTitle.setTextColor(C_TEXT_SECONDARY);
        aboutCard.addView(tvAboutTitle, matchWrap());

        TextView tvAboutBody = new TextView(this);
        tvAboutBody.setText("• 每次操作直连 UDP 查询指定 DNS 并采用 3 秒短连接池，DDNS 更新后无需等待缓存过期。\n"
                + "• 长按桌面空白处可添加「HA 开关」小组件；也可在上方设备卡片点「放桌面」创建单开关图标。");
        tvAboutBody.setTextSize(12);
        tvAboutBody.setTextColor(C_TEXT_MUTED);
        tvAboutBody.setLineSpacing(dp(3), 1.0f);
        tvAboutBody.setPadding(0, dp(6), 0, 0);
        aboutCard.addView(tvAboutBody, matchWrap());

        refreshHeaderSummary();
        renderEntities();
        renderTiles();
    }

    @SuppressWarnings("deprecation")
    private static int getLegacyInsetTop(WindowInsets insets) {
        return insets.getSystemWindowInsetTop();
    }

    @SuppressWarnings("deprecation")
    private static int getLegacyInsetBottom(WindowInsets insets) {
        return insets.getSystemWindowInsetBottom();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshHeaderSummary();
        renderTiles();
        ShortcutHelper.publish(this, prefs.entities());
        api.execute(() -> {
            String info = prefs.lastResolve();
            runOnUiThread(() -> {
                if (tvResolve != null) {
                    if (info.isEmpty()) {
                        tvResolve.setVisibility(View.GONE);
                    } else {
                        tvResolve.setVisibility(View.VISIBLE);
                        tvResolve.setText("最近解析：" + info);
                    }
                }
            });
        });
    }

    private void refreshHeaderSummary() {
        if (tvAddr == null) return;
        tvAddr.setText(prefs.host().isEmpty()
                ? "尚未配置服务器地址，请先在下方填写并测试"
                : "当前地址：" + prefs.baseUrl());
    }

    // ------------------------------------------------------------------ UI helpers

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private GradientDrawable roundedBg(int fill, int strokeColor, int strokeWidthPx, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (strokeWidthPx > 0) d.setStroke(strokeWidthPx, strokeColor);
        return d;
    }

    private Drawable rippleBg(int fill, int strokeColor, int strokeWidthPx, int radiusDp, int rippleColor) {
        GradientDrawable content = roundedBg(fill, strokeColor, strokeWidthPx, radiusDp);
        GradientDrawable mask = roundedBg(Color.WHITE, 0, 0, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    private Drawable inputBg() {
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[] {android.R.attr.state_focused},
                roundedBg(C_SURFACE, C_PRIMARY, dp(1) + 1, 12));
        sld.addState(new int[] {},
                roundedBg(C_SURFACE_MUTED, C_BORDER_STRONG, dp(1), 12));
        return sld;
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        c.setBackground(roundedBg(C_SURFACE, C_BORDER, dp(1), 16));
        c.setElevation(dp(2));
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(12);
        parent.addView(c, lp);
        return c;
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(l, matchWrap());
        return l;
    }

    private void divider(LinearLayout parent) {
        View v = new View(this);
        v.setBackgroundColor(C_DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1));
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(4);
        parent.addView(v, lp);
    }

    private void fieldLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tv.setTextColor(C_TEXT_SECONDARY);
        tv.setPadding(dp(2), dp(10), 0, dp(5));
        parent.addView(tv, matchWrap());
    }

    private EditText styledField(LinearLayout parent, String hint, String value, boolean password) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(0xFF94A3B8);
        et.setTextColor(C_TEXT_PRIMARY);
        et.setSingleLine(true);
        et.setTextSize(14.5f);
        et.setPadding(dp(12), dp(11), dp(12), dp(11));
        et.setBackground(inputBg());
        if (value != null && !value.isEmpty()) et.setText(value);
        if (password) et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        else et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        parent.addView(et, matchWrap());
        return et;
    }

    private Switch styledSwitchRow(LinearLayout parent, String title, String desc, boolean checked) {
        LinearLayout r = row(parent);
        ((LinearLayout.LayoutParams) r.getLayoutParams()).topMargin = dp(10);
        r.setPadding(dp(2), dp(4), 0, dp(4));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        r.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView tvT = new TextView(this);
        tvT.setText(title);
        tvT.setTextSize(14);
        tvT.setTextColor(C_TEXT_PRIMARY);
        textCol.addView(tvT, matchWrap());

        TextView tvD = new TextView(this);
        tvD.setText(desc);
        tvD.setTextSize(11.5f);
        tvD.setTextColor(C_TEXT_MUTED);
        tvD.setPadding(0, dp(2), dp(8), 0);
        textCol.addView(tvD, matchWrap());

        Switch sw = new Switch(this);
        sw.setChecked(checked);
        r.addView(sw);
        r.setOnClickListener(v -> sw.toggle());
        return sw;
    }

    private TextView badge(LinearLayout parent, String text, int bgColor, int textColor) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11);
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tv.setTextColor(textColor);
        tv.setPadding(dp(8), dp(3), dp(8), dp(3));
        tv.setBackground(roundedBg(bgColor, 0, 0, 99));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        parent.addView(tv, lp);
        return tv;
    }

    private TextView chipButton(LinearLayout parent, String text, int bg, int fg,
            int ripple, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(12.5f);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(fg);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(11), dp(7), dp(11), dp(7));
        b.setBackground(rippleBg(bg, 0, 0, 10, ripple));
        b.setClickable(true);
        b.setFocusable(true);
        if (l != null) b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        parent.addView(b, lp);
        return b;
    }

    private TextView actionButton(LinearLayout parent, String text, boolean primary,
            float weight, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(primary ? Color.WHITE : C_PRIMARY_DARK);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        b.setBackground(rippleBg(
                primary ? C_PRIMARY : C_PRIMARY_SOFT,
                0, 0, 12,
                primary ? C_RIPPLE_LIGHT : C_RIPPLE_DARK));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = weight > 0f
                ? new LinearLayout.LayoutParams(0, -2, weight)
                : new LinearLayout.LayoutParams(-2, -2);
        parent.addView(b, lp);
        return b;
    }

    private void setStatusBanner(String text, int mode) {
        if (tvStatus == null) return;
        if (text == null || text.isEmpty()) {
            tvStatus.setVisibility(View.GONE);
            return;
        }
        tvStatus.setVisibility(View.VISIBLE);
        tvStatus.setText(text);
        int bg;
        int border;
        int fg;
        if (mode == STATUS_OK) {
            bg = C_SUCCESS_BG;
            border = C_SUCCESS_BORDER;
            fg = C_SUCCESS_TEXT;
        } else if (mode == STATUS_ERR) {
            bg = C_ERROR_BG;
            border = C_ERROR_BORDER;
            fg = C_ERROR_TEXT;
        } else {
            bg = C_PRIMARY_SOFT;
            border = 0xFFBAE6FD;
            fg = C_PRIMARY_DARK;
        }
        tvStatus.setTextColor(fg);
        tvStatus.setBackground(roundedBg(bg, border, dp(1), 12));
    }

    // ------------------------------------------------------------------ settings

    /** 解析用户输入的 host（允许直接粘贴 http(s)://host:port）。 */
    private boolean save(boolean toast) {
        String host = etHost.getText().toString().trim().replaceAll("/+$", "");
        boolean https = swHttps.isChecked();
        int port = parsePort(etPort.getText().toString().trim());
        if (host.startsWith("http://")) {
            host = host.substring(7);
            https = false;
        } else if (host.startsWith("https://")) {
            host = host.substring(8);
            https = true;
        }
        int slash = host.indexOf('/');
        if (slash > 0) host = host.substring(0, slash);
        if (host.startsWith("[")) {
            int rb = host.indexOf(']');
            if (rb > 0) {
                String after = host.substring(rb + 1);
                if (after.startsWith(":")) {
                    try {
                        port = Integer.parseInt(after.substring(1));
                    } catch (NumberFormatException ignored) {
                    }
                }
                host = host.substring(1, rb);
            }
        } else {
            int colon = host.lastIndexOf(':');
            if (colon > 0 && host.indexOf(':') == colon) { // 只含一个冒号才是 host:port，裸 IPv6 不处理
                try {
                    port = Integer.parseInt(host.substring(colon + 1));
                    host = host.substring(0, colon);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (host.isEmpty()) {
            toast("请先填写 HA 的访问域名");
            return false;
        }
        if (port < 1 || port > 65535) {
            toast("端口不合法");
            return false;
        }
        prefs.setHost(host);
        prefs.setPort(port);
        prefs.setHttps(https);
        prefs.setToken(etToken.getText().toString());
        prefs.setDnsServersText(etDns.getText().toString());
        prefs.setDnsFallback(swFallback.isChecked());
        prefs.setTrustAllCerts(swTrustAll.isChecked());
        // 域名输入框保留「域名:端口」形式，非默认端口时直接可见
        boolean defaultPort = (!https && port == 80) || (https && port == 443);
        String displayHost = host.indexOf(':') >= 0 && !host.startsWith("[") ? "[" + host + "]" : host;
        etHost.setText(defaultPort ? host : displayHost + ":" + port);
        etPort.setText(String.valueOf(port));
        swHttps.setChecked(https);
        refreshHeaderSummary();
        api.rebuild();
        if (toast) toast("已保存");
        return true;
    }

    private static int parsePort(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 8123;
        }
    }

    private void testConnection() {
        if (!save(false)) return;
        btnTest.setEnabled(false);
        btnTest.setAlpha(0.6f);
        setStatusBanner("正在解析并连接…", STATUS_INFO);
        tvResolve.setVisibility(View.GONE);
        api.execute(() -> {
            HaApi.Result r = api.test();
            String info = prefs.lastResolve();
            ui.post(() -> {
                btnTest.setEnabled(true);
                btnTest.setAlpha(1.0f);
                setStatusBanner(r.message, r.ok ? STATUS_OK : STATUS_ERR);
                if (info.isEmpty()) {
                    tvResolve.setVisibility(View.GONE);
                } else {
                    tvResolve.setVisibility(View.VISIBLE);
                    tvResolve.setText("本次解析：" + info);
                }
            });
        });
    }

    // ------------------------------------------------------------------ entities

    private void renderEntities() {
        llEntities.removeAllViews();
        List<Prefs.Entity> list = prefs.entities();
        if (tvEntityCount != null) {
            tvEntityCount.setText(list.size() + " 个");
        }
        if (list.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(dp(20), dp(22), dp(20), dp(22));
            empty.setBackground(roundedBg(C_SURFACE, C_BORDER_STRONG, dp(1), 16));
            LinearLayout.LayoutParams elp = matchWrap();
            elp.bottomMargin = dp(12);
            llEntities.addView(empty, elp);

            TextView tvEmptyTitle = new TextView(this);
            tvEmptyTitle.setText("还没有添加设备");
            tvEmptyTitle.setTextSize(15);
            tvEmptyTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            tvEmptyTitle.setTextColor(C_TEXT_PRIMARY);
            empty.addView(tvEmptyTitle);

            TextView tvEmptySub = new TextView(this);
            tvEmptySub.setText("添加后可通过桌面小组件、快捷方式或通知栏磁贴一键控制");
            tvEmptySub.setTextSize(12);
            tvEmptySub.setTextColor(C_TEXT_MUTED);
            tvEmptySub.setGravity(Gravity.CENTER);
            tvEmptySub.setPadding(0, dp(4), 0, dp(14));
            empty.addView(tvEmptySub);

            chipButton(empty, "＋ 从 Home Assistant 添加设备", C_PRIMARY_SOFT, C_PRIMARY_DARK,
                    C_RIPPLE_DARK, v -> showAddDialog(null));
            return;
        }

        for (Prefs.Entity e : list) {
            LinearLayout card = card(llEntities);
            card.setPadding(dp(14), dp(14), dp(14), dp(12));

            LinearLayout topRow = row(card);
            String dom = e.domain();
            int[] domStyle = domainStyle(dom);
            TextView domBadge = badge(topRow, domainLabel(dom), domStyle[0], domStyle[1]);
            ((LinearLayout.LayoutParams) domBadge.getLayoutParams()).setMarginEnd(dp(8));

            TextView title = new TextView(this);
            title.setText(e.name);
            title.setTextSize(16);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            title.setTextColor(C_TEXT_PRIMARY);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            topRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView actBadge = badge(topRow, actionShortLabel(e.action), C_DIVIDER, C_TEXT_SECONDARY);
            ((LinearLayout.LayoutParams) actBadge.getLayoutParams()).setMarginStart(dp(8));

            TextView sub = new TextView(this);
            sub.setText(e.id + "  ·  " + e.effectiveService());
            sub.setTextSize(12);
            sub.setTextColor(C_TEXT_MUTED);
            sub.setPadding(0, dp(6), 0, 0);
            card.addView(sub, matchWrap());

            divider(card);

            Runnable delete = () -> new AlertDialog.Builder(this)
                    .setTitle("删除设备")
                    .setMessage("确定删除「" + e.name + "」？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("删除", (d, w) -> {
                        List<Prefs.Entity> l = prefs.entities();
                        l.removeIf(x -> x.id.equals(e.id));
                        prefs.saveEntities(l);
                        prefs.syncTileBindings(e.id, null);
                        afterEntitiesChanged();
                        toast("已删除 " + e.name);
                    }).show();
            card.setOnLongClickListener(v -> {
                delete.run();
                return true;
            });

            LinearLayout btns = row(card);
            ((LinearLayout.LayoutParams) btns.getLayoutParams()).topMargin = dp(8);

            TextView bTest = chipButton(btns, "测试", C_PRIMARY_SOFT, C_PRIMARY_DARK, C_RIPPLE_DARK, v -> runAction(e));
            ((LinearLayout.LayoutParams) bTest.getLayoutParams()).setMarginEnd(dp(6));

            TextView bPin = chipButton(btns, "放桌面", C_DIVIDER, C_TEXT_SECONDARY, C_RIPPLE_DARK, v -> {
                if (!ShortcutHelper.pin(this, e)) {
                    toast("当前桌面不支持固定快捷方式，请改用小组件");
                }
            });
            ((LinearLayout.LayoutParams) bPin.getLayoutParams()).setMarginEnd(dp(6));

            int boundSlot = findBoundSlot(e.id);
            String tileBtnText = boundSlot >= 0 ? "磁贴 " + (boundSlot + 1) : "通知栏";
            int tileBtnBg = boundSlot >= 0 ? C_SUCCESS_BG : C_DIVIDER;
            int tileBtnFg = boundSlot >= 0 ? C_SUCCESS_TEXT : C_TEXT_SECONDARY;
            TextView bTile = chipButton(btns, tileBtnText, tileBtnBg, tileBtnFg, C_RIPPLE_DARK, v -> bindToFreeSlot(e));
            ((LinearLayout.LayoutParams) bTile.getLayoutParams()).setMarginEnd(dp(6));

            TextView bEdit = chipButton(btns, "编辑", C_DIVIDER, C_TEXT_SECONDARY, C_RIPPLE_DARK, v -> showAddDialog(e));
            ((LinearLayout.LayoutParams) bEdit.getLayoutParams()).setMarginEnd(dp(6));

            View spacer = new View(this);
            btns.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

            chipButton(btns, "删除", C_ERROR_BG, C_DANGER_TEXT, C_RIPPLE_DARK, v -> delete.run());
        }
    }

    private int findBoundSlot(String entityId) {
        for (int slot = 0; slot < HaTileService.SLOTS; slot++) {
            if (entityId.equals(prefs.tileBinding(slot))) return slot;
        }
        return -1;
    }

    private static String actionShortLabel(String action) {
        if (Prefs.ACTION_TURN_ON.equals(action)) return "打开";
        if (Prefs.ACTION_TURN_OFF.equals(action)) return "关闭";
        if (Prefs.ACTION_CUSTOM.equals(action)) return "自定义";
        return "切换";
    }

    private static String domainLabel(String domain) {
        switch (domain) {
            case "light": return "灯光";
            case "switch": return "开关";
            case "climate": return "空调";
            case "fan": return "风扇";
            case "cover": return "窗帘";
            case "lock": return "门锁";
            case "scene": return "场景";
            case "script": return "脚本";
            case "button":
            case "input_button": return "按键";
            case "vacuum": return "扫地机";
            case "media_player": return "媒体";
            case "automation": return "自动化";
            default: return domain.isEmpty() ? "设备" : domain;
        }
    }

    private static int[] domainStyle(String domain) {
        switch (domain) {
            case "light": return new int[] {0xFFFEF3C7, 0xFFB45309};
            case "switch":
            case "input_boolean": return new int[] {0xFFE0F2FE, 0xFF0369A1};
            case "climate":
            case "fan": return new int[] {0xFFCCFBF1, 0xFF0F766E};
            case "lock": return new int[] {0xFFFEE2E2, 0xFFB91C1C};
            case "scene":
            case "script":
            case "automation": return new int[] {0xFFEDE9FE, 0xFF6D28D9};
            case "cover":
            case "valve": return new int[] {0xFFD1FAE5, 0xFF047857};
            default: return new int[] {0xFFF1F5F9, 0xFF475569};
        }
    }

    // ------------------------------------------------------------------ 通知栏磁贴

    /** 刷新 6 个槽位列表。 */
    private void renderTiles() {
        if (llTileRows == null) return;
        llTileRows.removeAllViews();
        for (int slot = 0; slot < HaTileService.SLOTS; slot++) {
            final int sl = slot;
            if (slot > 0) {
                View line = new View(this);
                line.setBackgroundColor(C_DIVIDER);
                llTileRows.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
            }
            String id = prefs.tileBinding(slot);
            Prefs.Entity e = id == null ? null : prefs.findEntity(id);
            boolean bound = e != null;

            LinearLayout r = row(llTileRows);
            r.setPadding(0, dp(10), 0, dp(10));

            TextView numBadge = new TextView(this);
            numBadge.setText(String.valueOf(slot + 1));
            numBadge.setTextSize(12);
            numBadge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            numBadge.setGravity(Gravity.CENTER);
            numBadge.setTextColor(bound ? Color.WHITE : C_TEXT_MUTED);
            numBadge.setBackground(roundedBg(bound ? C_PRIMARY : C_DIVIDER, 0, 0, 99));
            LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(dp(26), dp(26));
            numLp.setMarginEnd(dp(10));
            r.addView(numBadge, numLp);

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            r.addView(infoCol, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView tvTitle = new TextView(this);
            tvTitle.setText(bound ? e.name : "未绑定设备");
            tvTitle.setTextSize(14);
            tvTitle.setTypeface(Typeface.DEFAULT, bound ? Typeface.BOLD : Typeface.NORMAL);
            tvTitle.setTextColor(bound ? C_TEXT_PRIMARY : 0xFF94A3B8);
            tvTitle.setSingleLine(true);
            tvTitle.setEllipsize(TextUtils.TruncateAt.END);
            infoCol.addView(tvTitle, matchWrap());

            if (bound) {
                TextView tvSub = new TextView(this);
                tvSub.setText(e.id);
                tvSub.setTextSize(11.5f);
                tvSub.setTextColor(C_TEXT_MUTED);
                tvSub.setSingleLine(true);
                tvSub.setEllipsize(TextUtils.TruncateAt.END);
                infoCol.addView(tvSub, matchWrap());
            }

            TextView btnChoose = chipButton(r, bound ? "更换" : "绑定",
                    C_PRIMARY_SOFT, C_PRIMARY_DARK, C_RIPPLE_DARK, v -> showTilePicker(sl));
            ((LinearLayout.LayoutParams) btnChoose.getLayoutParams()).setMarginStart(dp(8));

            if (bound) {
                TextView btnClear = chipButton(r, "清除", C_ERROR_BG, C_DANGER_TEXT, C_RIPPLE_DARK, v -> {
                    new Prefs(this).setTileBinding(sl, null);
                    renderTiles();
                    renderEntities();
                    HaTileService.requestRefresh(this, sl);
                });
                ((LinearLayout.LayoutParams) btnClear.getLayoutParams()).setMarginStart(dp(6));
            }
        }
    }

    private void showTilePicker(int slot) {
        List<Prefs.Entity> list = prefs.entities();
        if (list.isEmpty()) {
            toast("请先添加设备");
            return;
        }
        List<String> labels = new ArrayList<>();
        for (Prefs.Entity e : list) labels.add(e.name + "  (" + e.id + ")");
        new AlertDialog.Builder(this)
                .setTitle("开关 " + (slot + 1) + " 绑定到哪个设备？")
                .setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels),
                        (d, which) -> {
                            prefs.setTileBinding(slot, list.get(which).id);
                            renderTiles();
                            renderEntities();
                            HaTileService.requestRefresh(this, slot);
                            toast("已绑定。下拉通知栏 → 编辑 → 把「" + list.get(which).name + "」拖出来");
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 设备卡片「通知栏」按钮：自动占用第一个空闲槽位。 */
    private void bindToFreeSlot(Prefs.Entity e) {
        int existing = findBoundSlot(e.id);
        if (existing >= 0) {
            toast("该设备已绑定到通知栏开关 " + (existing + 1));
            return;
        }
        for (int slot = 0; slot < HaTileService.SLOTS; slot++) {
            if (prefs.tileBinding(slot) == null) {
                prefs.setTileBinding(slot, e.id);
                renderTiles();
                renderEntities();
                HaTileService.requestRefresh(this, slot);
                toast("已绑定到通知栏开关 " + (slot + 1) + "。下拉通知栏 → 编辑 → 把「" + e.name + "」拖出来");
                return;
            }
        }
        toast("6 个通知栏槽位都已占用，请先在下方「通知栏快捷开关」里清除一个");
    }

    private void runAction(Prefs.Entity e) {
        toast("正在执行 " + e.name + "…");
        Context appCtx = getApplicationContext();
        api.execute(() -> {
            HaApi.Result r = api.act(e);
            ui.post(() -> {
                if (!r.ok) {
                    toast(e.name + " 失败：" + r.message);
                } else if ("unavailable".equals(r.message)) {
                    toast("指令已发给 HA，但 HA 报告「" + e.name + "」不可用（设备离线），请到 HA 里确认该设备状态");
                } else {
                    toast(e.name + " 已执行，当前状态："
                            + (r.message.isEmpty() ? "已触发" : HaWidgetProvider.displayState(r.message)));
                }
            });
            HaWidgetProvider.renderAll(appCtx);
            HaTileService.requestRefreshForEntity(appCtx, e.id);
        });
    }

    private void afterEntitiesChanged() {
        renderEntities();
        renderTiles();
        for (int slot = 0; slot < HaTileService.SLOTS; slot++) {
            HaTileService.requestRefresh(this, slot);
        }
        ShortcutHelper.publish(this, prefs.entities());
        api.execute(() -> HaWidgetProvider.renderAll(this));
    }

    // ------------------------------------------------------------------ add / edit dialog

    private void showAddDialog(Prefs.Entity existing) {
        boolean edit = existing != null;
        ScrollView formScroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        formScroll.addView(form, matchWrap());

        fieldLabel(form, "显示名称");
        EditText etName = styledField(form, "例如：客厅灯", null, false);

        fieldLabel(form, "设备实体 (entity_id)");
        LinearLayout pickRow = row(form);
        EditText etId = styledField(pickRow, "例如 switch.living_room_light", null, false);
        ((LinearLayout.LayoutParams) etId.getLayoutParams()).width = 0;
        ((LinearLayout.LayoutParams) etId.getLayoutParams()).weight = 1f;

        TextView pick = chipButton(pickRow, "从 HA 选择", C_PRIMARY_SOFT, C_PRIMARY_DARK, C_RIPPLE_DARK, null);
        ((LinearLayout.LayoutParams) pick.getLayoutParams()).setMarginStart(dp(8));

        TextView tvPick = new TextView(this);
        tvPick.setTextSize(12);
        tvPick.setTextColor(C_TEXT_MUTED);
        tvPick.setPadding(dp(2), dp(6), 0, 0);
        form.addView(tvPick, matchWrap());

        pick.setOnClickListener(v -> {
            if (!save(false)) {
                tvPick.setText("请先在主界面填写并保存服务器地址");
                return;
            }
            pick.setText("读取中…");
            pick.setEnabled(false);
            pick.setAlpha(0.6f);
            tvPick.setText("正在从 HA 读取实体列表…");
            api.execute(() -> {
                try {
                    List<HaApi.State> states = api.allStates();
                    Collections.sort(states, Comparator.comparing(HaApi.State::displayName,
                            String.CASE_INSENSITIVE_ORDER));
                    ui.post(() -> {
                        pick.setText("从 HA 选择");
                        pick.setEnabled(true);
                        pick.setAlpha(1.0f);
                        tvPick.setText(states.isEmpty()
                                ? "HA 返回了 0 个实体，请检查令牌是否有权限" : "读取到 " + states.size() + " 个实体");
                        if (states.isEmpty()) return;
                        showPicker(states, s -> {
                            etId.setText(s.entityId);
                            if (etName.getText().toString().trim().isEmpty() && !s.friendlyName.isEmpty()) {
                                etName.setText(s.friendlyName);
                            }
                        });
                    });
                } catch (Exception ex) {
                    String msg = ex instanceof java.io.IOException
                            ? HaApi.friendly((java.io.IOException) ex) : String.valueOf(ex);
                    ui.post(() -> {
                        pick.setText("从 HA 选择");
                        pick.setEnabled(true);
                        pick.setAlpha(1.0f);
                        tvPick.setText("读取失败：" + msg);
                        setStatusBanner("读取实体列表失败：" + msg, STATUS_ERR);
                        toast("读取实体列表失败，详见弹窗提示");
                    });
                }
            });
        });

        fieldLabel(form, "点击时执行的动作");
        LinearLayout spBox = new LinearLayout(this);
        spBox.setPadding(dp(8), dp(2), dp(8), dp(2));
        spBox.setBackground(roundedBg(C_SURFACE_MUTED, C_BORDER_STRONG, dp(1), 12));
        form.addView(spBox, matchWrap());

        Spinner spAction = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, ACTIONS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spAction.setAdapter(adapter);
        spBox.addView(spAction, matchWrap());

        LinearLayout customBox = new LinearLayout(this);
        customBox.setOrientation(LinearLayout.VERTICAL);
        form.addView(customBox, matchWrap());
        fieldLabel(customBox, "自定义服务");
        EditText etService = styledField(customBox, "例如 light.turn_on 或 notify.mobile_app", null, false);
        fieldLabel(customBox, "参数 JSON（可空）");
        EditText etData = styledField(customBox, "例如 {\"brightness\":120}", null, false);

        if (edit) {
            etName.setText(existing.name);
            etId.setText(existing.id);
            etService.setText(existing.service);
            etData.setText(existing.serviceData);
        }
        int idx = 0;
        if (edit) for (int i = 0; i < ACTION_CODES.length; i++) if (ACTION_CODES[i].equals(existing.action)) idx = i;
        spAction.setSelection(idx);
        customBox.setVisibility(idx == 3 ? View.VISIBLE : View.GONE);
        spAction.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                customBox.setVisibility(position == 3 ? View.VISIBLE : View.GONE);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(edit ? "编辑设备" : "添加设备")
                .setView(formScroll)
                .setNegativeButton("取消", null)
                .setPositiveButton(edit ? "保存" : "添加", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String id = etId.getText().toString().trim().toLowerCase(Locale.ROOT);
            String name = etName.getText().toString().trim();
            if (id.isEmpty()) { toast("请填写 entity_id"); return; }
            if (!id.matches("[a-z0-9_]+\\.[a-z0-9_]+")) { toast("entity_id 格式应为 domain.object_id"); return; }
            if (name.isEmpty()) name = id;
            int pos = spAction.getSelectedItemPosition();
            // 先记下原来的 entity_id：existing 会被就地修改，改完后不能再拿它去找旧记录
            String originalId = edit ? existing.id : null;
            Prefs.Entity e = edit ? existing : new Prefs.Entity();
            e.id = id;
            e.name = name;
            e.action = ACTION_CODES[pos];
            e.service = etService.getText().toString().trim();
            e.serviceData = etData.getText().toString().trim();
            if (Prefs.ACTION_CUSTOM.equals(e.action)) {
                if (!e.service.matches("[a-z0-9_]+\\.[a-z0-9_]+")) { toast("自定义服务格式应为 domain.service"); return; }
                if (!e.serviceData.isEmpty()) {
                    try { new org.json.JSONObject(e.serviceData); }
                    catch (org.json.JSONException ex) { toast("参数不是合法 JSON"); return; }
                }
            }
            List<Prefs.Entity> list = prefs.entities();
            if (edit) {
                for (Prefs.Entity x : list) {
                    if (!x.id.equals(originalId) && x.id.equals(id)) {
                        toast("entity_id 与另一个设备重复：" + id);
                        return;
                    }
                }
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i).id.equals(originalId)) {
                        list.set(i, e);
                        break;
                    }
                }
                if (!originalId.equals(id)) {
                    prefs.syncTileBindings(originalId, id);
                }
            } else {
                for (Prefs.Entity x : list) {
                    if (x.id.equals(e.id)) {
                        toast("该 entity_id 已存在，请改用「编辑」");
                        return;
                    }
                }
                list.add(e);
            }
            prefs.saveEntities(list);
            hideKb(v);
            dialog.dismiss();
            afterEntitiesChanged();
        }));
        dialog.show();
    }

    private void showPicker(List<HaApi.State> states, java.util.function.Consumer<HaApi.State> onPick) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), 0);

        EditText etFilter = styledField(box, "搜索设备名称或 entity_id…", null, false);
        ListView lv = new ListView(this);
        lv.setDivider(null);
        lv.setDividerHeight(0);
        LinearLayout.LayoutParams lvLp = new LinearLayout.LayoutParams(-1, dp(360));
        lvLp.topMargin = dp(8);
        box.addView(lv, lvLp);

        List<HaApi.State> shown = new ArrayList<>(states);
        ArrayAdapter<HaApi.State> ad = new ArrayAdapter<HaApi.State>(this, 0, shown) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout itemRow;
                TextView tvName;
                TextView tvId;
                TextView tvState;
                if (convertView == null) {
                    itemRow = new LinearLayout(MainActivity.this);
                    itemRow.setOrientation(LinearLayout.HORIZONTAL);
                    itemRow.setGravity(Gravity.CENTER_VERTICAL);
                    itemRow.setPadding(dp(8), dp(10), dp(8), dp(10));

                    LinearLayout left = new LinearLayout(MainActivity.this);
                    left.setOrientation(LinearLayout.VERTICAL);
                    itemRow.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

                    tvName = new TextView(MainActivity.this);
                    tvName.setTextSize(14.5f);
                    tvName.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                    tvName.setTextColor(C_TEXT_PRIMARY);
                    tvName.setSingleLine(true);
                    tvName.setEllipsize(TextUtils.TruncateAt.END);
                    left.addView(tvName, matchWrap());

                    tvId = new TextView(MainActivity.this);
                    tvId.setTextSize(11.5f);
                    tvId.setTextColor(C_TEXT_MUTED);
                    tvId.setSingleLine(true);
                    tvId.setEllipsize(TextUtils.TruncateAt.END);
                    left.addView(tvId, matchWrap());

                    tvState = new TextView(MainActivity.this);
                    tvState.setTextSize(11);
                    tvState.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                    tvState.setPadding(dp(8), dp(3), dp(8), dp(3));
                    LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(-2, -2);
                    sLp.setMarginStart(dp(8));
                    itemRow.addView(tvState, sLp);

                    itemRow.setTag(new TextView[] {tvName, tvId, tvState});
                } else {
                    itemRow = (LinearLayout) convertView;
                    TextView[] holders = (TextView[]) itemRow.getTag();
                    tvName = holders[0];
                    tvId = holders[1];
                    tvState = holders[2];
                }

                HaApi.State s = shown.get(position);
                tvName.setText(s.displayName());
                tvId.setText(s.entityId);
                tvState.setText(HaWidgetProvider.displayState(s.state));
                if ("unavailable".equals(s.state)) {
                    tvState.setTextColor(C_DANGER_TEXT);
                    tvState.setBackground(roundedBg(C_ERROR_BG, 0, 0, 99));
                } else if (HaTileService.isActiveState(s.state)) {
                    tvState.setTextColor(C_SUCCESS_TEXT);
                    tvState.setBackground(roundedBg(C_SUCCESS_BG, 0, 0, 99));
                } else {
                    tvState.setTextColor(C_TEXT_SECONDARY);
                    tvState.setBackground(roundedBg(C_DIVIDER, 0, 0, 99));
                }
                return itemRow;
            }
        };
        lv.setAdapter(ad);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("选择设备（共 " + states.size() + " 个实体）")
                .setView(box)
                .setNegativeButton("取消", null)
                .create();
        lv.setOnItemClickListener((parent, view, position, id) -> {
            onPick.accept(shown.get(position));
            dlg.dismiss();
        });
        etFilter.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                for (HaApi.State st : states) {
                    if (q.isEmpty() || st.displayName().toLowerCase(Locale.ROOT).contains(q)
                            || st.entityId.toLowerCase(Locale.ROOT).contains(q)) shown.add(st);
                }
                ad.notifyDataSetChanged();
            }
        });
        dlg.show();
        etFilter.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            etFilter.post(() -> imm.showSoftInput(etFilter, InputMethodManager.SHOW_IMPLICIT));
        }
    }

    private void hideKb(View v) {
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }
}
