package com.dsh.haswitch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ArrayAdapter;

import java.util.ArrayList;
import java.util.List;

/** 旧式「添加到桌面」入口（部分桌面通过 ACTION_CREATE_SHORTCUT 添加）。 */
public class CreateShortcutActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        List<Prefs.Entity> entities = new Prefs(this).entities();
        if (entities.isEmpty()) {
            setResult(RESULT_CANCELED);
            Toast("请先在「HA 开关」里添加设备");            finish();
            return;
        }
        List<String> labels = new ArrayList<>();
        for (Prefs.Entity e : entities) labels.add(e.name + " (" + e.id + ")");
        new AlertDialog.Builder(this)
                .setTitle("选择要放到桌面的开关")
                .setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels),
                        (d, which) -> {
                            Prefs.Entity e = entities.get(which);
                            Intent result = new Intent();
                            result.putExtra(Intent.EXTRA_SHORTCUT_INTENT, ShortcutHelper.toggleIntent(this, e));
                            result.putExtra(Intent.EXTRA_SHORTCUT_NAME, e.name);
                            result.putExtra(Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                                    Intent.ShortcutIconResource.fromContext(this, R.mipmap.ic_launcher));
                            setResult(RESULT_OK, result);
                            finish();
                        })
                .setOnCancelListener(d -> {
                    setResult(RESULT_CANCELED);
                    finish();
                })
                .show();
    }

    private void Toast(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show();
    }
}
