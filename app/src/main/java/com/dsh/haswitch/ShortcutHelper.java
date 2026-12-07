package com.dsh.haswitch;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/** 桌面快捷方式（长按图标可见 + 可固定到桌面）。 */
final class ShortcutHelper {

    private ShortcutHelper() {}

    private static String key(Prefs.Entity e) {
        return "toggle_" + e.id;
    }

    static Intent toggleIntent(Context ctx, Prefs.Entity e) {
        return new Intent(ctx, ToggleActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse("ha://toggle/" + e.id))
                .putExtra(ToggleActivity.EXTRA_ENTITY_ID, e.id);
    }

    /** 请求把某个设备的开关固定到桌面（需桌面支持）。 */
    static boolean pin(Context ctx, Prefs.Entity e) {
        ShortcutManager sm = ctx.getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) return false;
        ShortcutInfo info = new ShortcutInfo.Builder(ctx, key(e))
                .setShortLabel(clip(e.name, 10))
                .setLongLabel(clip(e.name + " · " + e.id, 25))
                .setIcon(Icon.createWithResource(ctx, R.mipmap.ic_launcher))
                .setIntent(toggleIntent(ctx, e))
                .build();
        return sm.requestPinShortcut(info, null);
    }

    /** 更新长按图标弹出的动态快捷方式，并刷新已固定的快捷方式名称。 */
    static void publish(Context ctx, List<Prefs.Entity> entities) {
        ShortcutManager sm = ctx.getSystemService(ShortcutManager.class);
        if (sm == null) return;
        int max = Math.min(sm.getMaxShortcutCountPerActivity(), entities.size());
        List<ShortcutInfo> list = new ArrayList<>();
        for (int i = 0; i < max; i++) {
            Prefs.Entity e = entities.get(i);
            list.add(new ShortcutInfo.Builder(ctx, key(e))
                    .setShortLabel(clip(e.name, 10))
                    .setLongLabel(clip(e.name + " · " + e.id, 25))
                    .setIcon(Icon.createWithResource(ctx, R.mipmap.ic_launcher))
                    .setIntent(toggleIntent(ctx, e))
                    .build());
        }
        try {
            sm.setDynamicShortcuts(list);
        } catch (RuntimeException ignored) {
            // 某些桌面对数量/频率有限制，忽略
        }
        try {
            List<ShortcutInfo> pinned = sm.getPinnedShortcuts();
            List<ShortcutInfo> updated = new ArrayList<>();
            for (ShortcutInfo p : pinned) {
                for (ShortcutInfo d : list) {
                    if (d.getId().equals(p.getId())) {
                        updated.add(d);
                        break;
                    }
                }
            }
            if (!updated.isEmpty()) sm.updateShortcuts(updated);
        } catch (RuntimeException ignored) {
        }
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
