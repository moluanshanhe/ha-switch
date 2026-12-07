package com.dsh.haswitch;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 配置存储：服务器信息、DNS、设备列表。 */
public final class Prefs {

    public static final String ACTION_TOGGLE = "toggle";
    public static final String ACTION_TURN_ON = "turn_on";
    public static final String ACTION_TURN_OFF = "turn_off";
    public static final String ACTION_CUSTOM = "custom";

    public static final class Entity {
        public String id = "";          // entity_id，例如 switch.living_room_light
        public String name = "";        // 显示名
        public String action = ACTION_TOGGLE;
        public String service = "";     // 自定义服务，例如 switch.turn_on
        public String serviceData = ""; // 自定义服务参数 JSON，可空

        public String domain() {
            int i = id.indexOf('.');
            return i > 0 ? id.substring(0, i) : "";
        }

        public String defaultService() {
            String d = domain();
            if (d.isEmpty()) return "homeassistant." + action;
            switch (d) {
                case "scene":
                    return "scene.turn_on";
                case "button":
                case "input_button":
                    return d + ".press";
                case "group":
                    return "homeassistant." + action;
                case "cover":
                    if (ACTION_TURN_ON.equals(action)) return "cover.open_cover";
                    if (ACTION_TURN_OFF.equals(action)) return "cover.close_cover";
                    return "cover.toggle";
                case "valve":
                    if (ACTION_TURN_ON.equals(action)) return "valve.open_valve";
                    if (ACTION_TURN_OFF.equals(action)) return "valve.close_valve";
                    return "valve.toggle";
                case "lock":
                    if (ACTION_TURN_ON.equals(action)) return "lock.unlock";
                    if (ACTION_TURN_OFF.equals(action)) return "lock.lock";
                    return "lock.toggle";
                case "vacuum":
                    if (ACTION_TURN_ON.equals(action)) return "vacuum.start";
                    if (ACTION_TURN_OFF.equals(action)) return "vacuum.return_to_base";
                    return "vacuum.toggle";
                default:
                    return d + "." + action;
            }
        }

        public String effectiveService() {
            return ACTION_CUSTOM.equals(action) && !service.trim().isEmpty()
                    ? service.trim() : defaultService();
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject()
                    .put("id", id)
                    .put("name", name)
                    .put("action", action)
                    .put("service", service)
                    .put("serviceData", serviceData);
        }

        static Entity fromJson(JSONObject o) {
            Entity e = new Entity();
            e.id = o.optString("id", "");
            e.name = o.optString("name", "");
            e.action = o.optString("action", ACTION_TOGGLE);
            e.service = o.optString("service", "");
            e.serviceData = o.optString("serviceData", "");
            if (e.name.isEmpty()) e.name = e.id;
            return e;
        }
    }

    private static final String SP_NAME = "ha_switch";
    private static final String K_HOST = "host";
    private static final String K_PORT = "port";
    private static final String K_HTTPS = "https";
    private static final String K_TOKEN = "token";
    private static final String K_DNS = "dns_servers";
    private static final String K_FALLBACK = "dns_fallback";
    private static final String K_TRUST_ALL = "trust_all_certs";
    private static final String K_ENTITIES = "entities";
    private static final String K_LAST_RESOLVE = "last_resolve";
    private static final String K_TILE_BINDINGS = "tile_bindings";
    private static final String K_SHORTCUT_TOKEN = "shortcut_token";

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(SP_NAME, Context.MODE_PRIVATE);
    }

    public String host() { return sp.getString(K_HOST, ""); }
    public void setHost(String v) { sp.edit().putString(K_HOST, v.trim()).apply(); }

    public int port() { return sp.getInt(K_PORT, 8123); }
    public void setPort(int v) { sp.edit().putInt(K_PORT, v).apply(); }

    public boolean https() { return sp.getBoolean(K_HTTPS, false); }
    public void setHttps(boolean v) { sp.edit().putBoolean(K_HTTPS, v).apply(); }

    public String token() { return sp.getString(K_TOKEN, ""); }
    public void setToken(String v) { sp.edit().putString(K_TOKEN, v.trim()).apply(); }

    public boolean trustAllCerts() { return sp.getBoolean(K_TRUST_ALL, false); }
    public void setTrustAllCerts(boolean v) { sp.edit().putBoolean(K_TRUST_ALL, v).apply(); }

    public boolean dnsFallback() { return sp.getBoolean(K_FALLBACK, false); }
    public void setDnsFallback(boolean v) { sp.edit().putBoolean(K_FALLBACK, v).apply(); }

    public List<String> dnsServers() {
        String raw = sp.getString(K_DNS, "");
        if (raw == null || raw.trim().isEmpty()) return FreshDns.DEFAULT_SERVERS;
        List<String> out = new ArrayList<>();
        for (String s : raw.split("[,，\\s]+")) {
            if (!s.trim().isEmpty()) out.add(s.trim());
        }
        return out.isEmpty() ? FreshDns.DEFAULT_SERVERS : out;
    }

    public String dnsServersText() {
        return sp.getString(K_DNS, "");
    }

    public void setDnsServersText(String v) { sp.edit().putString(K_DNS, v == null ? "" : v.trim()).apply(); }

    public String lastResolve() { return sp.getString(K_LAST_RESOLVE, ""); }
    public void setLastResolve(String v) { sp.edit().putString(K_LAST_RESOLVE, v).apply(); }

    public boolean hasShortcutToken() {
        return !sp.getString(K_SHORTCUT_TOKEN, "").isEmpty();
    }

    public synchronized String shortcutToken() {
        String token = sp.getString(K_SHORTCUT_TOKEN, "");
        if (token.isEmpty()) {
            token = java.util.UUID.randomUUID().toString();
            sp.edit().putString(K_SHORTCUT_TOKEN, token).apply();
        }
        return token;
    }

    public List<Entity> entities() {
        List<Entity> out = new ArrayList<>();
        String raw = sp.getString(K_ENTITIES, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                out.add(Entity.fromJson(arr.getJSONObject(i)));
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    public void saveEntities(List<Entity> list) {
        JSONArray arr = new JSONArray();
        for (Entity e : list) {
            try {
                arr.put(e.toJson());
            } catch (JSONException ignored) {
            }
        }
        sp.edit().putString(K_ENTITIES, arr.toString()).apply();
    }

    // ---- 通知栏（快捷设置）磁贴绑定：槽位序号 -> entity_id
    private JSONObject tileBindings() {
        try {
            return new JSONObject(sp.getString(K_TILE_BINDINGS, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    /** 返回绑定到该槽位的 entity_id，未绑定为 null。 */
    public String tileBinding(int slot) {
        return tileBindings().optString(String.valueOf(slot), null);
    }

    public void setTileBinding(int slot, String entityId) {
        JSONObject o = tileBindings();
        try {
            if (entityId == null || entityId.isEmpty()) o.remove(String.valueOf(slot));
            else o.put(String.valueOf(slot), entityId);
            sp.edit().putString(K_TILE_BINDINGS, o.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    /** 实体被删除或修改 entity_id 时同步更新磁贴绑定，返回受影响的槽位列表。 */
    public List<Integer> syncTileBindings(String oldEntityId, String newEntityId) {
        List<Integer> changed = new ArrayList<>();
        if (oldEntityId == null || oldEntityId.isEmpty()) return changed;
        JSONObject o = tileBindings();
        for (int slot = 0; slot < HaTileService.SLOTS; slot++) {
            String key = String.valueOf(slot);
            if (oldEntityId.equals(o.optString(key, null))) {
                try {
                    if (newEntityId == null || newEntityId.isEmpty()) o.remove(key);
                    else o.put(key, newEntityId);
                    changed.add(slot);
                } catch (JSONException ignored) {
                }
            }
        }
        if (!changed.isEmpty()) {
            sp.edit().putString(K_TILE_BINDINGS, o.toString()).apply();
        }
        return changed;
    }

    public Entity findEntity(String id) {
        for (Entity e : entities()) {
            if (e.id.equals(id)) return e;
        }
        return null;
    }

    public String scheme() { return https() ? "https" : "http"; }

    public String baseUrl() {
        String h = host();
        if (h.indexOf(':') >= 0 && !h.startsWith("[")) {
            h = "[" + h + "]";
        }
        boolean defaultPort = (!https() && port() == 80) || (https() && port() == 443);
        return scheme() + "://" + h + (defaultPort ? "" : ":" + port());
    }

    public static List<String> defaultDnsList() {
        return Arrays.asList("223.5.5.5", "119.29.29.29");
    }
}
