package com.dsh.haswitch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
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

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private HaApi api;

    private EditText etHost, etPort, etToken, etDns;
    private Switch swHttps, swTrustAll, swFallback;
    private TextView tvStatus, tvResolve, tvAddr;
    private LinearLayout llEntities, llRoot;
    private Button btnTest;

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
        LinearLayout root = new LinearLayout(this);
        llRoot = root;
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, p, p, p);
        scroll.addView(root, new ViewGroup.LayoutParams(-1, -2));
        setContentView(scroll);

        header(root, "服务器");
        tvAddr = hint(root, "");
        tvResolve = hint(root, "");
        {
            boolean defPort = (!prefs.https() && prefs.port() == 80) || (prefs.https() && prefs.port() == 443);
            String hostText = prefs.host();
            if (hostText.indexOf(':') >= 0 && !hostText.startsWith("[")) hostText = "[" + hostText + "]";
            String shownHost = defPort || prefs.host().isEmpty() ? prefs.host() : hostText + ":" + prefs.port();
            etHost = field(root, "DDNS 域名，可带端口，例如 home.example.duckdns.org:8123", shownHost, false);
        }
        LinearLayout row = row(root);
        etPort = field(row, "端口", String.valueOf(prefs.port()), false); etPort.setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) etPort.getLayoutParams();
        lp.weight = 1;
        swHttps = switchRow(row, "HTTPS", prefs.https());
        etToken = field(root, "长期访问令牌（HA → 用户资料 → 安全 → 长期访问令牌）", prefs.token(), true);
        etDns = field(root, "DNS 服务器（逗号分隔，留空 = 223.5.5.5, 119.29.29.29）", prefs.dnsServersText(), false);
        swFallback = switchRow(root, "解析失败时回退系统 DNS（会用到缓存）", prefs.dnsFallback());
        swTrustAll = switchRow(root, "信任所有证书（仅自签名时使用，不安全）", prefs.trustAllCerts());

        LinearLayout btnRow = row(root);
        btnTest = button(btnRow, "保存并测试连接", v -> testConnection());
        button(btnRow, "保存", v -> save(true));

        tvStatus = new TextView(this);
        tvStatus.setTextSize(14);
        tvStatus.setPadding(dp(4), dp(12), dp(4), dp(8));
        tvStatus.setTextIsSelectable(true);
        root.addView(tvStatus, matchWrap());

        header(root, "设备");
        hint(root, "添加后在桌面长按 → 「小组件」里添加「HA 开关」，或点「固定到桌面」创建独立开关。");
        llEntities = new LinearLayout(this);
        llEntities.setOrientation(LinearLayout.VERTICAL);
        root.addView(llEntities, matchWrap());
        button(root, "＋ 添加设备", v -> showAddDialog(null));

        header(root, "通知栏快捷开关");
        hint(root, "共 6 个槽位，每个槽位绑定一个设备。绑定后：下拉通知栏 → 点右上角「编辑」→ 把「HA xxx」拖到上方即可，"
                + "点磁贴即切换，亮起表示设备处于开/运行状态。");
        for (int slot = 0; slot < HaTileService.SLOTS; slot++) {
            final int sl = slot;
            LinearLayout r = row(root);
            TextView tv = new TextView(this);
            tv.setTextSize(14);
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(tv);
            tv.setTag(sl);
            Button choose = button(r, "选择设备", v -> showTilePicker(sl));
            button(r, "清除", v -> {
                new Prefs(this).setTileBinding(sl, null);
                renderTiles();
                HaTileService.requestRefresh(this, sl);
            });
        }

        header(root, "关于");
        hint(root, "每次请求都会直接向上面填写的 DNS 服务器发查询，拿到的是权威记录，"
                + "不使用 Android/路由器缓存的旧 IP，所以 DDNS 更新后无需等待缓存过期。\n"
                + "点设备后首次切换会重新解析，解析结果会显示在上方。");

        tvAddr.setText(prefs.host().isEmpty() ? "" : "当前地址：" + prefs.baseUrl());
        renderEntities();
        renderTiles();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (tvAddr != null) {
            tvAddr.setText(prefs.host().isEmpty() ? "" : "当前地址：" + prefs.baseUrl());
        }
        renderTiles();
        ShortcutHelper.publish(this, prefs.entities());
        api.execute(() -> {
            String info = prefs.lastResolve();
            runOnUiThread(() -> {
                if (tvResolve != null) {
                    tvResolve.setText(info.isEmpty() ? "" : "最近解析：" + info);
                }
            });
        });
    }

    // ------------------------------------------------------------------ UI helpers

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private void header(LinearLayout root, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(18);
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tv.setTextColor(Color.rgb(30, 111, 217));
        tv.setPadding(0, dp(20), 0, dp(6));
        root.addView(tv, matchWrap());
    }

    private TextView hint(LinearLayout root, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTextColor(Color.rgb(110, 118, 130));
        tv.setPadding(dp(4), dp(4), dp(4), dp(8));
        root.addView(tv, matchWrap());
        return tv;
    }

    private LinearLayout row(LinearLayout root) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(l, matchWrap());
        return l;
    }

    private EditText field(LinearLayout root, String hint, String value, boolean password) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextSize(15);
        if (value != null && !value.isEmpty()) et.setText(value);
        if (password) et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        else et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        root.addView(et, matchWrap());
        return et;
    }

    private Switch switchRow(LinearLayout root, String text, boolean checked) {
        Switch sw = new Switch(this);
        sw.setText(text);
        sw.setTextSize(14);
        sw.setChecked(checked);
        root.addView(sw, matchWrap());
        return sw;
    }

    private Button button(LinearLayout root, String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, dp(6), dp(8), dp(6));
        root.addView(b, lp);
        return b;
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
        tvAddr.setText("当前地址：" + prefs.baseUrl());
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
        tvStatus.setText("正在解析并连接…");
        tvResolve.setText("");
        api.execute(() -> {
            HaApi.Result r = api.test();
            String info = prefs.lastResolve();
            ui.post(() -> {
                btnTest.setEnabled(true);
                tvStatus.setText(r.message);
                tvResolve.setText(info.isEmpty() ? "" : "本次解析：" + info);
            });
        });
    }

    // ------------------------------------------------------------------ entities

    private void renderEntities() {
        llEntities.removeAllViews();
        List<Prefs.Entity> list = prefs.entities();
        for (Prefs.Entity e : list) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(4));
            card.setBackgroundColor(Color.rgb(244, 246, 250));
            LinearLayout.LayoutParams clp = matchWrap();
            clp.setMargins(0, dp(6), 0, dp(6));
            llEntities.addView(card, clp);

            TextView title = new TextView(this);
            title.setText(e.name);
            title.setTextSize(16);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            card.addView(title, matchWrap());
            TextView sub = new TextView(this);
            sub.setText(e.id + "  ·  " + e.effectiveService());
            sub.setTextSize(12);
            sub.setTextColor(Color.rgb(110, 118, 130));
            card.addView(sub, matchWrap());

            Runnable delete = () -> new AlertDialog.Builder(this)
                    .setMessage("删除「" + e.name + "」？")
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

            LinearLayout btns1 = new LinearLayout(this);
            btns1.setOrientation(LinearLayout.HORIZONTAL);
            card.addView(btns1, matchWrap());
            button(btns1, "固定到桌面", v -> {
                if (!ShortcutHelper.pin(this, e)) {
                    toast("当前桌面不支持固定快捷方式，请改用小组件");
                }
            });
            button(btns1, "测试动作", v -> runAction(e));

            LinearLayout btns2 = new LinearLayout(this);
            btns2.setOrientation(LinearLayout.HORIZONTAL);
            card.addView(btns2, matchWrap());
            button(btns2, "编辑", v -> showAddDialog(e));
            button(btns2, "通知栏", v -> bindToFreeSlot(e));
            Button del = button(btns2, "删除", v -> delete.run());
            del.setTextColor(Color.rgb(200, 40, 40));
        }
        if (list.isEmpty()) hint(llEntities, "还没有设备，点下面的「添加设备」。");
    }

    // ------------------------------------------------------------------ 通知栏磁贴

    /** 刷新 6 个槽位的文字：开关 N：设备名 / 未设置。 */
    private void renderTiles() {
        if (llRoot == null) return;
        for (int slot = 0; slot < HaTileService.SLOTS; slot++) {
            TextView tv = llRoot.findViewWithTag(slot);
            if (tv == null) continue;
            String id = prefs.tileBinding(slot);
            Prefs.Entity e = id == null ? null : prefs.findEntity(id);
            tv.setText("开关 " + (slot + 1) + "：" + (e == null ? "未设置" : e.name + "  (" + e.id + ")"));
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
                            HaTileService.requestRefresh(this, slot);
                            toast("已绑定。下拉通知栏 → 编辑 → 把「" + list.get(which).name + "」拖出来");
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 设备卡片「通知栏」按钮：自动占用第一个空闲槽位。 */
    private void bindToFreeSlot(Prefs.Entity e) {
        for (int slot = 0; slot < HaTileService.SLOTS; slot++) {
            if (prefs.tileBinding(slot) == null) {
                prefs.setTileBinding(slot, e.id);
                renderTiles();
                HaTileService.requestRefresh(this, slot);
                toast("已绑定到通知栏开关 " + (slot + 1) + "。下拉通知栏 → 编辑 → 把「" + e.name + "」拖出来");
                return;
            }
        }
        toast("6 个通知栏槽位都已占用，请先在下方「通知栏快捷开关」里清除一个");
    }

    private void runAction(Prefs.Entity e) {
        toast("正在执行 " + e.name + "…");
        android.content.Context appCtx = getApplicationContext();
        api.execute(() -> {
            HaApi.Result r = api.act(e);
            ui.post(() -> {
                if (!r.ok) {
                    toast(e.name + " 失败：" + r.message);
                } else if ("unavailable".equals(r.message)) {
                    toast("指令已发给 HA，但 HA 报告「" + e.name + "」不可用（设备离线），请到 HA 里确认该设备状态");
                } else {
                    toast(e.name + " 已执行，当前状态：" + (r.message.isEmpty() ? "已触发" : r.message));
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
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        form.setPadding(p, dp(8), p, 0);

        EditText etName = new EditText(this);
        etName.setHint("显示名称（如：客厅灯）");
        etName.setSingleLine();
        form.addView(etName, matchWrap());

        LinearLayout pickRow = new LinearLayout(this);
        pickRow.setOrientation(LinearLayout.HORIZONTAL);
        pickRow.setGravity(Gravity.CENTER_VERTICAL);
        form.addView(pickRow, matchWrap());
        TextView tvPick = new TextView(this);
        tvPick.setTextSize(12);
        tvPick.setTextColor(Color.rgb(110, 118, 130));
        tvPick.setPadding(0, dp(6), 0, 0);
        form.addView(tvPick, matchWrap());

        EditText etId = new EditText(this);
        etId.setHint("entity_id，如 switch.living_room_light");
        etId.setSingleLine();
        etId.setTextSize(14);
        LinearLayout.LayoutParams idLp = new LinearLayout.LayoutParams(0, -2, 1f);
        pickRow.addView(etId, idLp);
        Button pick = new Button(this);
        pick.setText("从 HA 选择");
        pick.setAllCaps(false);
        pickRow.addView(pick, new LinearLayout.LayoutParams(-2, -2));
        pick.setOnClickListener(v -> {
            if (!save(false)) {
                tvPick.setText("请先在主界面填写并保存服务器地址");
                return;
            }
            pick.setText("读取中…");
            pick.setEnabled(false);
            tvPick.setText("正在从 HA 读取实体列表…");
            api.execute(() -> {
                try {
                    List<HaApi.State> states = api.allStates();
                    Collections.sort(states, Comparator.comparing(HaApi.State::displayName,
                            String.CASE_INSENSITIVE_ORDER));
                    ui.post(() -> {
                        pick.setText("从 HA 选择");
                        pick.setEnabled(true);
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
                        tvPick.setText("读取失败：" + msg);
                        tvStatus.setText("读取实体列表失败：" + msg);
                        toast("读取实体列表失败，详见弹窗提示");
                    });
                }
            });
        });

        TextView lbl = new TextView(this);
        lbl.setText("点击时执行的动作");
        lbl.setTextSize(12);
        lbl.setPadding(0, dp(12), 0, dp(4));
        form.addView(lbl, matchWrap());
        Spinner spAction = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, ACTIONS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spAction.setAdapter(adapter);
        form.addView(spAction, matchWrap());

        LinearLayout customBox = new LinearLayout(this);
        customBox.setOrientation(LinearLayout.VERTICAL);
        form.addView(customBox, matchWrap());
        EditText etService = new EditText(this);
        etService.setHint("自定义服务，如 light.turn_on");
        etService.setSingleLine();
        customBox.addView(etService, matchWrap());
        EditText etData = new EditText(this);
        etData.setHint("参数 JSON（可空），如 {\"brightness\":120}");
        etData.setSingleLine();
        customBox.addView(etData, matchWrap());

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
                .setView(form)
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
        int p = dp(16);
        box.setPadding(p, dp(8), p, 0);
        EditText etFilter = new EditText(this);
        etFilter.setHint("搜索…");
        etFilter.setSingleLine();
        box.addView(etFilter, matchWrap());
        ListView lv = new ListView(this);
        box.addView(lv, new LinearLayout.LayoutParams(-1, dp(360)));
        List<HaApi.State> shown = new ArrayList<>(states);
        ArrayAdapter<HaApi.State> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_2,
                android.R.id.text1, shown) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                View v = convertView == null ? getLayoutInflater().inflate(android.R.layout.simple_list_item_2, parent, false) : convertView;
                HaApi.State s = shown.get(position);
                ((TextView) v.findViewById(android.R.id.text1)).setText(s.displayName());
                ((TextView) v.findViewById(android.R.id.text2)).setText(s.entityId + "  [" + s.state + "]");
                return v;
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
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).toggleSoftInput(InputMethodManager.SHOW_FORCED, 0);
    }

    private void hideKb(View v) {
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }
}
