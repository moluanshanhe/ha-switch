package com.dsh.haswitch;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 桌面快捷方式（长按图标可见 + 可固定到桌面）。 */
final class ShortcutHelper {

    private ShortcutHelper() {}

    private static String key(Prefs.Entity e) {
        return "toggle_" + e.id;
    }

    private static ShortcutInfo buildInfo(Context ctx, Prefs.Entity e, Intent intent) {
        String name = (e.name == null || e.name.trim().isEmpty()) ? e.id : e.name.trim();
        if (name == null || name.isEmpty()) name = "HA 开关";
        return new ShortcutInfo.Builder(ctx, key(e))
                .setShortLabel(clip(name, 10))
                .setLongLabel(clip(name + " · " + e.id, 25))
                .setIcon(Icon.createWithResource(ctx, R.mipmap.ic_launcher))
                .setIntent(intent)
                .build();
    }

    static Intent toggleIntent(Context ctx, Prefs.Entity e) {
        return toggleIntent(ctx, e, new Prefs(ctx).shortcutToken());
    }

    private static Intent toggleIntent(Context ctx, Prefs.Entity e, String token) {
        return new Intent(ctx, ToggleActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse("ha://toggle/" + e.id))
                .putExtra(ToggleActivity.EXTRA_ENTITY_ID, e.id)
                .putExtra(ToggleActivity.EXTRA_TOKEN, token);
    }

    /** 请求把某个设备的开关固定到桌面（需桌面支持）。 */
    static boolean pin(Context ctx, Prefs.Entity e) {
        try {
            ShortcutManager sm = ctx.getSystemService(ShortcutManager.class);
            if (sm == null || !sm.isRequestPinShortcutSupported()) return false;
            return sm.requestPinShortcut(buildInfo(ctx, e, toggleIntent(ctx, e)), null);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /** 更新长按图标弹出的动态快捷方式，并同步刷新/启用/禁用已固定的快捷方式。 */
    static void publish(Context ctx, List<Prefs.Entity> entities) {
        try {
            ShortcutManager sm = ctx.getSystemService(ShortcutManager.class);
            if (sm == null) return;
            String token = new Prefs(ctx).shortcutToken();
            List<ShortcutInfo> all = new ArrayList<>(entities.size());
            Map<String, ShortcutInfo> byId = new HashMap<>(entities.size());
            for (Prefs.Entity e : entities) {
                if (e == null || e.id == null || e.id.trim().isEmpty()) continue;
                ShortcutInfo info = buildInfo(ctx, e, toggleIntent(ctx, e, token));
                all.add(info);
                byId.put(info.getId(), info);
            }
            int max = Math.min(sm.getMaxShortcutCountPerActivity(), all.size());
            try {
                sm.setDynamicShortcuts(all.subList(0, max));
            } catch (RuntimeException ignored) {
                // 某些桌面对数量/频率有限制，忽略
            }
            List<ShortcutInfo> pinned = sm.getPinnedShortcuts();
            List<ShortcutInfo> toUpdate = new ArrayList<>();
            List<String> toEnable = new ArrayList<>();
            List<String> toDisable = new ArrayList<>();
            for (ShortcutInfo p : pinned) {
                String id = p.getId();
                ShortcutInfo current = byId.get(id);
                if (current != null) {
                    toUpdate.add(current);
                    if (!p.isEnabled()) toEnable.add(id);
                } else if (id.startsWith("toggle_") && p.isEnabled()) {
                    toDisable.add(id);
                }
            }
            if (!toEnable.isEmpty()) sm.enableShortcuts(toEnable);
            if (!toUpdate.isEmpty()) sm.updateShortcuts(toUpdate);
            if (!toDisable.isEmpty()) sm.disableShortcuts(toDisable, "该设备已从 HA 开关中移除");
        } catch (RuntimeException ignored) {
        }
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
