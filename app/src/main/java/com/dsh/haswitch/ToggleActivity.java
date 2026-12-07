package com.dsh.haswitch;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.widget.Toast;

/** 固定到桌面的快捷方式入口：透明 Activity，校验后投递后台任务并立即结束，避免阻塞桌面触控。 */
public class ToggleActivity extends Activity {

    public static final String EXTRA_ENTITY_ID = "entity_id";
    public static final String EXTRA_TOKEN = "shortcut_token";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Context appCtx = getApplicationContext();
        Prefs prefs = new Prefs(appCtx);
        String incomingToken = getIntent().getStringExtra(EXTRA_TOKEN);
        if (!prefs.hasShortcutToken()) {
            prefs.shortcutToken();
            ShortcutHelper.publish(appCtx, prefs.entities());
        } else if (!prefs.shortcutToken().equals(incomingToken)) {
            toast("快捷方式凭证无效，请在「HA 开关」重新固定快捷方式");
            finish();
            return;
        }
        String id = getIntent().getStringExtra(EXTRA_ENTITY_ID);
        Prefs.Entity e = id == null ? null : prefs.findEntity(id);
        if (e == null) {
            toast("设备不存在，请打开「HA 开关」重新设置");
            finish();
            return;
        }
        toast("正在执行 " + e.name + "…");
        HaApi api = HaApi.get(appCtx);
        api.execute(() -> {
            HaApi.Result result = api.act(e);
            if (!result.ok) {
                WidgetActionReceiver.toast(appCtx, e.name + " 失败：" + result.message);
            } else if ("unavailable".equals(result.message)) {
                WidgetActionReceiver.toast(appCtx, e.name + " 离线（不可用）");
            }
            HaWidgetProvider.renderAll(appCtx);
            HaTileService.requestRefreshForEntity(appCtx, e.id);
        });
        finish();
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
