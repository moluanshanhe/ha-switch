package com.dsh.haswitch;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;

import java.util.List;
import java.util.Map;

/** 桌面小组件：每个设备一行，点击即切换。 */
public class HaWidgetProvider extends AppWidgetProvider {

    static final String ACTION_TOGGLE = "com.dsh.haswitch.TOGGLE";
    static final String ACTION_REFRESH = "com.dsh.haswitch.REFRESH";
    static final String EXTRA_ENTITY_ID = "entity_id";
    private static final int MAX_ROWS = 8;

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        PendingResult pending = goAsync();
        HaApi.get(context).execute(() -> {
            try {
                renderAll(context);
            } finally {
                pending.finish();
            }
        });
    }

    @Override
    public void onEnabled(Context context) {
        PendingResult pending = goAsync();
        HaApi.get(context).execute(() -> {
            try {
                renderAll(context);
            } finally {
                pending.finish();
            }
        });
    }

    /** 拉取所有设备状态并刷新全部小组件。 */
    static void renderAll(Context context) {
        Prefs prefs = new Prefs(context);
        List<Prefs.Entity> entities = prefs.entities();
        Map<String, String> states = entities.isEmpty()
                ? java.util.Collections.emptyMap()
                : HaApi.get(context).statesFor(entities);
        RemoteViews views = build(context, entities, states);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, HaWidgetProvider.class));
        for (int id : ids) manager.updateAppWidget(id, views);
    }

    static RemoteViews build(Context context, List<Prefs.Entity> entities, Map<String, String> states) {
        String pkg = context.getPackageName();
        RemoteViews rv = new RemoteViews(pkg, R.layout.widget_ha);
        rv.setTextViewText(R.id.widget_title, context.getString(R.string.app_name));
        rv.setOnClickPendingIntent(R.id.widget_header_click, openApp(context));

        Intent refresh = new Intent(context, WidgetActionReceiver.class)
                .setAction(ACTION_REFRESH);
        rv.setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(
                context, 1, refresh, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        rv.removeAllViews(R.id.widget_rows);
        if (entities.isEmpty()) {
            RemoteViews row = new RemoteViews(pkg, R.layout.widget_row);
            row.setViewVisibility(R.id.widget_row_dot, View.GONE);
            row.setViewVisibility(R.id.widget_row_state, View.GONE);
            row.setTextViewText(R.id.widget_row_text, "还没有设备，点此打开设置");
            row.setOnClickPendingIntent(R.id.widget_row_root, openApp(context));
            rv.addView(R.id.widget_rows, row);
            rv.setTextViewText(R.id.widget_subtitle, "点击此处或上方进入应用配置");
            return rv;
        }
        int count = Math.min(entities.size(), MAX_ROWS);
        for (int i = 0; i < count; i++) {
            Prefs.Entity e = entities.get(i);
            RemoteViews row = new RemoteViews(pkg, R.layout.widget_row);
            String state = states.get(e.id);
            String label = e.name == null || e.name.isEmpty() ? e.id : e.name;
            row.setTextViewText(R.id.widget_row_text, label);
            row.setViewVisibility(R.id.widget_row_dot, View.VISIBLE);
            row.setViewVisibility(R.id.widget_row_state, View.VISIBLE);

            boolean offline = state == null || "unavailable".equals(state) || "unknown".equals(state);
            boolean active = !offline && HaTileService.isActiveState(state);
            if (offline) {
                row.setInt(R.id.widget_row_root, "setBackgroundResource", R.drawable.widget_row_bg_offline);
                row.setImageViewResource(R.id.widget_row_dot, R.drawable.widget_dot_offline);
                row.setInt(R.id.widget_row_state, "setBackgroundResource", R.drawable.widget_badge_offline);
                row.setTextColor(R.id.widget_row_text, 0xFF94A3B8);
                row.setTextColor(R.id.widget_row_state,
                        "unavailable".equals(state) ? 0xFFFCA5A5 : 0xFF94A3B8);
            } else if (active) {
                row.setInt(R.id.widget_row_root, "setBackgroundResource", R.drawable.widget_row_bg_active);
                row.setImageViewResource(R.id.widget_row_dot, R.drawable.widget_dot_on);
                row.setInt(R.id.widget_row_state, "setBackgroundResource", R.drawable.widget_badge_on);
                row.setTextColor(R.id.widget_row_text, 0xFFFFFFFF);
                row.setTextColor(R.id.widget_row_state, 0xFF6EE7B7);
            } else {
                row.setInt(R.id.widget_row_root, "setBackgroundResource", R.drawable.widget_row_bg);
                row.setImageViewResource(R.id.widget_row_dot, R.drawable.widget_dot_off);
                row.setInt(R.id.widget_row_state, "setBackgroundResource", R.drawable.widget_badge_off);
                row.setTextColor(R.id.widget_row_text, 0xFFE2E8F0);
                row.setTextColor(R.id.widget_row_state, 0xFFCBD5E1);
            }
            row.setTextViewText(R.id.widget_row_state, displayState(state == null ? "unknown" : state));

            Intent intent = new Intent(context, WidgetActionReceiver.class)
                    .setAction(ACTION_TOGGLE)
                    .setData(Uri.parse("ha://toggle/" + e.id))
                    .putExtra(EXTRA_ENTITY_ID, e.id);
            row.setOnClickPendingIntent(R.id.widget_row_root, PendingIntent.getBroadcast(
                    context, e.id.hashCode(), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            rv.addView(R.id.widget_rows, row);
        }
        if (entities.size() > MAX_ROWS) {
            RemoteViews more = new RemoteViews(pkg, R.layout.widget_row);
            more.setViewVisibility(R.id.widget_row_dot, View.GONE);
            more.setViewVisibility(R.id.widget_row_state, View.GONE);
            more.setTextViewText(R.id.widget_row_text, "…还有 " + (entities.size() - MAX_ROWS) + " 个设备，点击查看");
            more.setTextColor(R.id.widget_row_text, 0xFF94A3B8);
            more.setOnClickPendingIntent(R.id.widget_row_root, openApp(context));
            rv.addView(R.id.widget_rows, more);
        }
        String last = new Prefs(context).lastResolve();
        rv.setTextViewText(R.id.widget_subtitle,
                last.isEmpty() ? "点按设备即可切换" : last + "  ·  点按切换");
        return rv;
    }

    static PendingIntent openApp(Context context) {
        Intent intent = new Intent(context, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static String displayState(String state) {
        if (state == null || state.isEmpty()) return "未知";
        switch (state) {
            case "on": return "开启";
            case "off": return "关闭";
            case "unavailable": return "离线";
            case "unknown": return "未知";
            case "open": return "已开";
            case "closed": return "已关";
            case "opening": return "开启中";
            case "closing": return "关闭中";
            case "locked": return "已锁";
            case "unlocked": return "未锁";
            case "unlocking": return "开锁中";
            case "cleaning": return "清扫中";
            case "docked": return "回充";
            case "returning": return "回充中";
            case "playing": return "播放中";
            case "paused": return "已暂停";
            case "idle": return "空闲";
            case "standby": return "待机";
            case "home": return "在家";
            case "not_home": return "离家";
            case "heat":
            case "heating": return "制热";
            case "cool":
            case "cooling": return "制冷";
            case "auto":
            case "heat_cool": return "自动";
            case "drying": return "除湿";
            case "fan_only": return "送风";
            default: return state;
        }
    }
}
