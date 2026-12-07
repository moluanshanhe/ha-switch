package com.dsh.haswitch;

import android.content.ComponentName;
import android.content.Intent;
import android.os.Build;
import android.app.PendingIntent;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import com.dsh.haswitch.tiles.Tile1;
import com.dsh.haswitch.tiles.Tile2;
import com.dsh.haswitch.tiles.Tile3;
import com.dsh.haswitch.tiles.Tile4;
import com.dsh.haswitch.tiles.Tile5;
import com.dsh.haswitch.tiles.Tile6;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 通知栏（快捷设置）磁贴：每个槽位绑定一个设备，点一下即切换，磁贴亮/灭跟随设备状态。
 * 槽位由 tiles/Tile1..Tile6 静态声明，绑定关系在应用里设置。
 */
public abstract class HaTileService extends TileService {

    public static final int SLOTS = 6;
    private static final List<Class<? extends HaTileService>> TILE_CLASSES =
            Arrays.asList(Tile1.class, Tile2.class, Tile3.class, Tile4.class, Tile5.class, Tile6.class);
    private static final Set<String> ACTIVE_STATES = new HashSet<>(Arrays.asList(
            "on", "open", "opening", "running", "unlocked", "unlocking",
            "playing", "heat", "cool", "heating", "cooling", "drying",
            "fan_only", "heat_cool", "auto", "home", "cleaning"));

    private final Handler main = new Handler(Looper.getMainLooper());

    /** 当前槽位序号（0 起）。 */
    protected abstract int slot();

    public static Class<? extends HaTileService> tileClass(int slot) {
        return TILE_CLASSES.get(slot);
    }

    /** 绑定关系变化后让系统重新回调 onStartListening，刷新磁贴。 */
    public static void requestRefresh(android.content.Context context, int slot) {
        try {
            requestListeningState(context, new ComponentName(context, tileClass(slot)));
        } catch (RuntimeException ignored) {
        }
    }

    static boolean isActiveState(String state) {
        return state != null && ACTIVE_STATES.contains(state);
    }

    /** 刷新所有绑定了指定 entity_id 的通知栏磁贴。 */
    public static void requestRefreshForEntity(android.content.Context context, String entityId) {
        if (entityId == null || entityId.isEmpty()) return;
        Prefs prefs = new Prefs(context);
        for (int slot = 0; slot < SLOTS; slot++) {
            if (entityId.equals(prefs.tileBinding(slot))) {
                requestRefresh(context, slot);
            }
        }
    }

    private Prefs.Entity bound() {
        Prefs prefs = new Prefs(this);
        String id = prefs.tileBinding(slot());
        return id == null ? null : prefs.findEntity(id);
    }

    @Override
    public void onTileAdded() {
        requestRefresh(this, slot());
    }

    @Override
    public void onStartListening() {
        refresh();
    }

    @Override
    public void onClick() {
        Prefs.Entity e = bound();
        if (e == null) {
            openApp();
            return;
        }
        HaApi api = HaApi.get(this);
        api.execute(() -> {
            HaApi.Result r = api.act(e);
            if (!r.ok) WidgetActionReceiver.toast(this, e.name + "：" + r.message);
            HaWidgetProvider.renderAll(this);
            main.post(() -> {
                refresh();
                requestRefresh(this, slot());
            });
        });
    }

    private void refresh() {
        Tile tile = getQsTile();
        if (tile == null) return;
        Prefs.Entity e = bound();
        if (e == null) {
            tile.setLabel(getString(R.string.tile_unbound, slot() + 1));
            tile.setState(Tile.STATE_INACTIVE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.setSubtitle(null);
            tile.updateTile();
            return;
        }
        tile.setLabel(e.name);
        tile.setContentDescription("HA " + e.name);
        tile.setState(Tile.STATE_INACTIVE);
        tile.updateTile();

        String id = e.id;
        HaApi.get(this).execute(() -> {
            String state;
            try {
                state = HaApi.get(this).state(id);
            } catch (IOException ex) {
                state = "unavailable";
            }
            String st = state;
            main.post(() -> {
                Tile t = getQsTile();
                if (t == null) return;
                t.setState("unavailable".equals(st) ? Tile.STATE_UNAVAILABLE
                        : isActiveState(st) ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    t.setSubtitle(HaWidgetProvider.displayState(st));
                }
                t.updateTile();
            });
        });
    }

    private void openApp() {
        Intent intent = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE));
        } else {
            startActivityAndCollapse(intent);
        }
    }
}
