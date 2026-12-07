package com.dsh.haswitch;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 固定到桌面的快捷方式入口：透明Activity，执行切换后立即结束。 */
public class ToggleActivity extends Activity {

    public static final String EXTRA_ENTITY_ID = "entity_id";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String id = getIntent().getStringExtra(EXTRA_ENTITY_ID);
        Prefs prefs = new Prefs(this);
        Prefs.Entity e = id == null ? null : prefs.findEntity(id);
        if (e == null) {
            toast("设备不存在，请打开「HA 开关」重新设置");
            finish();
            return;
        }
        toast("正在切换 " + e.name + "…");
        HaApi.get(this).actAsync(e, result -> runOnUiThread(() -> {
            if (!result.ok) toast(e.name + " 失败：" + result.message);
            HaApi.get(this).execute(() -> HaWidgetProvider.renderAll(this));
            finish();
        }));
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
