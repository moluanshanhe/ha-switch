package com.dsh.haswitch;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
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

        Intent refresh = new Intent(context, WidgetActionReceiver.class)
                .setAction(ACTION_REFRESH);
        rv.setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(
                context, 1, refresh, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        rv.removeAllViews(R.id.widget_rows);
        if (entities.isEmpty()) {
            RemoteViews row = new RemoteViews(pkg, R.layout.widget_row);
            row.setTextViewText(R.id.widget_row_text, "还没有设备，点此打开设置");
            row.setOnClickPendingIntent(R.id.widget_row_text, openApp(context));
            rv.addView(R.id.widget_rows, row);
            rv.setTextViewText(R.id.widget_subtitle, "");
            return rv;
        }
        int count = Math.min(entities.size(), MAX_ROWS);
        for (int i = 0; i < count; i++) {
            Prefs.Entity e = entities.get(i);
            RemoteViews row = new RemoteViews(pkg, R.layout.widget_row);
            String state = states.get(e.id);
            String label = e.name == null || e.name.isEmpty() ? e.id : e.name;
            String suffix = state == null ? "" : "  ·  " + displayState(state);
            row.setTextViewText(R.id.widget_row_text, label + suffix);
            row.setTextColor(R.id.widget_row_text, stateColor(state));
            Intent intent = new Intent(context, WidgetActionReceiver.class)
                    .setAction(ACTION_TOGGLE)
                    .setData(Uri.parse("ha://toggle/" + e.id))
                    .putExtra(EXTRA_ENTITY_ID, e.id);
            row.setOnClickPendingIntent(R.id.widget_row_text, PendingIntent.getBroadcast(
                    context, e.id.hashCode(), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            rv.addView(R.id.widget_rows, row);
        }
        if (entities.size() > MAX_ROWS) {
            RemoteViews more = new RemoteViews(pkg, R.layout.widget_row);
            more.setTextViewText(R.id.widget_row_text, "…还有 " + (entities.size() - MAX_ROWS) + " 个，见应用");
            more.setOnClickPendingIntent(R.id.widget_row_text, openApp(context));
            rv.addView(R.id.widget_rows, more);
        }
        String last = new Prefs(context).lastResolve();
        rv.setTextViewText(R.id.widget_subtitle,
                last.isEmpty() ? "点按切换" : last + "  ·  点按切换");
        return rv;
    }

    static PendingIntent openApp(Context context) {
        Intent intent = new Intent(context, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static String displayState(String state) {
        switch (state) {
            case "on": return "开";
            case "off": return "关";
            case "unavailable": return "离线";
            case "unknown": return "未知";
            default: return state;
        }
    }

    static int stateColor(String state) {
        if ("on".equals(state)) return 0xFF6CD37A;
        if ("unavailable".equals(state)) return 0xFF9AA4B2;
        return 0xFFFFFFFF;
    }
}
