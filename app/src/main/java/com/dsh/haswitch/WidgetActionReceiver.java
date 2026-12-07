package com.dsh.haswitch;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/** 处理小组件上的点击：切换设备 / 刷新状态。 */
public class WidgetActionReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        PendingResult pending = goAsync();
        HaApi api = HaApi.get(context);
        api.execute(() -> {
            try {
                if (HaWidgetProvider.ACTION_REFRESH.equals(action)) {
                    HaWidgetProvider.renderAll(context);
                    return;
                }
                String id = intent.getStringExtra(HaWidgetProvider.EXTRA_ENTITY_ID);
                Prefs.Entity e = new Prefs(context).findEntity(id);
                if (e == null) {
                    toast(context, "设备不存在：" + id);
                    return;
                }
                HaApi.Result r = api.act(e);
                if (!r.ok) toast(context, e.name + "：" + r.message);
                HaWidgetProvider.renderAll(context);
                HaTileService.requestRefreshForEntity(context, e.id);
            } finally {
                pending.finish();
            }
        });
    }

    static void toast(Context context, String text) {
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show());
    }
}
