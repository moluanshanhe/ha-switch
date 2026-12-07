package com.dsh.haswitch;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import okhttp3.ConnectionPool;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Home Assistant REST API 封装。每次请求都通过 FreshDns 现查 IP，连接池不复用旧连接。 */
public final class HaApi {

    public static final class Result {
        public final boolean ok;
        public final String message;

        Result(boolean ok, String message) {
            this.ok = ok;
            this.message = message;
        }

        static Result ok(String m) { return new Result(true, m); }
        static Result fail(String m) { return new Result(false, m); }
    }

    public static final class State {
        public final String entityId;
        public final String state;
        public final String friendlyName;

        State(String entityId, String state, String friendlyName) {
            this.entityId = entityId;
            this.state = state;
            this.friendlyName = friendlyName;
        }

        public String displayName() {
            return friendlyName == null || friendlyName.isEmpty() ? entityId : friendlyName;
        }
    }

    public interface Callback<T> {
        void onDone(T result);
    }

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static volatile HaApi instance;

    private final Prefs prefs;
    private final FreshDns dns = new FreshDns();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile OkHttpClient client;

    private HaApi(Context context) {
        prefs = new Prefs(context);
        dns.setListener((host, addresses, millis) -> {
            StringBuilder sb = new StringBuilder();
            for (InetAddress a : addresses) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(a.getHostAddress());
            }
            prefs.setLastResolve(host + " → " + sb + "  (" + millis + " ms)");
        });
        rebuild();
    }

    public static HaApi get(Context context) {
        HaApi a = instance;
        if (a == null) {
            synchronized (HaApi.class) {
                a = instance;
                if (a == null) a = instance = new HaApi(context.getApplicationContext());
            }
        }
        return a;
    }

    /** 配置变更后调用：重建 OkHttp 客户端并应用新的 DNS 服务器设置。 */
    public synchronized void rebuild() {
        dns.setServers(prefs.dnsServers());
        dns.setFallbackToSystem(prefs.dnsFallback());
        OkHttpClient.Builder b = new OkHttpClient.Builder()
                .dns(dns)
                .connectionPool(new ConnectionPool(0, 1, TimeUnit.SECONDS)) // 不复用连接，每次重新解析
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS);
        if (prefs.trustAllCerts()) applyTrustAll(b);
        client = b.build();
    }

    private static void applyTrustAll(OkHttpClient.Builder b) {
        try {
            TrustManager tm = new X509TrustManager() {
                @Override public void checkClientTrusted(X509Certificate[] c, String a) {}
                @Override public void checkServerTrusted(X509Certificate[] c, String a) {}
                @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            };
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[] {tm}, new SecureRandom());
            HostnameVerifier hv = (String host, SSLSession s) -> true;
            b.sslSocketFactory(ctx.getSocketFactory(), (X509TrustManager) tm);
            b.hostnameVerifier(hv);
        } catch (Exception ignored) {
        }
    }

    public ExecutorService executor() {
        return executor;
    }

    public void execute(Runnable r) {
        executor.execute(r);
    }

    public void postToUi(android.os.Handler handler, Runnable r) {
        handler.post(r);
    }

    // ------------------------------------------------------------------ API

    public Result test() {
        Result ping = quickPing();
        if (!ping.ok) return ping;
        try {
            JSONObject cfg = getJson("/api/config");
            return Result.ok("连接成功 ✓\nHome Assistant " + cfg.optString("version", "?")
                    + "\n" + prefs.baseUrl());
        } catch (IOException e) {
            return Result.fail(friendly(e));
        }
    }

    /** 只测 /api/ 是否可达，不做 DNS 预查，解析结果由监听器记录。 */
    private Result quickPing() {
        try {
            Request req = auth(new Request.Builder().url(prefs.baseUrl() + "/api/").get()).build();
            try (Response resp = client.newCall(req).execute()) {
                String body = resp.body() == null ? "" : resp.body().string();
                if (!resp.isSuccessful()) return Result.fail(httpError(resp.code(), body));
                return Result.ok(body);
            }
        } catch (IOException e) {
            return Result.fail(friendly(e));
        }
    }

    public List<State> allStates() throws IOException {
        JSONArray arr = getJsonArray("/api/states");
        List<State> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String fn = o.optJSONObject("attributes") == null
                    ? "" : o.optJSONObject("attributes").optString("friendly_name", "");
            out.add(new State(o.optString("entity_id", ""), o.optString("state", ""), fn));
        }
        return out;
    }

    /** 读取单个实体的状态（on / off / unavailable ...）。 */
    public String state(String entityId) throws IOException {
        return getJson("/api/states/" + entityId).optString("state", "unknown");
    }

    public Map<String, String> statesFor(List<Prefs.Entity> entities) {
        Map<String, String> out = new HashMap<>();
        for (Prefs.Entity e : entities) {
            try {
                JSONObject o = getJson("/api/states/" + e.id);
                out.put(e.id, o.optString("state", "unknown"));
            } catch (IOException ex) {
                out.put(e.id, "unavailable");
            }
        }
        return out;
    }

    /** 执行设备动作，返回新状态（scene/script 等无状态设备返回 null）。 */
    public Result act(Prefs.Entity e) {
        String service = e.effectiveService();
        String domain, action;
        int i = service.indexOf('.');
        if (i <= 0) {
            return Result.fail("服务名格式错误: " + service);
        }
        domain = service.substring(0, i);
        action = service.substring(i + 1);
        try {
            JSONObject data = new JSONObject();
            if (Prefs.ACTION_CUSTOM.equals(e.action) && !e.serviceData.trim().isEmpty()) {
                data = new JSONObject(e.serviceData);
            }
            if (!data.has("entity_id")) data.put("entity_id", e.id);
            // 服务调用的响应本身就是受影响实体的最新状态，优先用它，省一次请求
            JSONArray resp = getJsonArrayPost("/api/services/" + domain + "/" + action, data);
            String state = "";
            for (int k = 0; k < resp.length(); k++) {
                JSONObject o = resp.optJSONObject(k);
                if (o != null && e.id.equals(o.optString("entity_id"))) {
                    state = o.optString("state", "");
                }
            }
            if (state.isEmpty()) {
                try {
                    state = getJson("/api/states/" + e.id).optString("state", "");
                } catch (IOException ex) {
                    state = "";
                }
            }
            return Result.ok(state);
        } catch (IOException ex) {
            return Result.fail(friendly(ex));
        } catch (JSONException ex) {
            return Result.fail("参数不是合法 JSON: " + ex.getMessage());
        }
    }

    public void actAsync(Prefs.Entity e, Callback<Result> cb) {
        executor.execute(() -> cb.onDone(act(e)));
    }

    // ------------------------------------------------------------------ HTTP

    private Request.Builder auth(Request.Builder b) {
        String token = prefs.token();
        if (!token.isEmpty()) b.header("Authorization", "Bearer " + token);
        return b;
    }

    private JSONObject getJson(String path) throws IOException {
        try {
            return new JSONObject(getText(path));
        } catch (JSONException e) {
            throw new IOException("返回内容不是 JSON 对象: " + path, e);
        }
    }

    private JSONArray getJsonArray(String path) throws IOException {
        try {
            return new JSONArray(getText(path));
        } catch (JSONException e) {
            throw new IOException("返回内容不是 JSON 数组: " + path, e);
        }
    }

    private String getText(String path) throws IOException {
        Request req = auth(new Request.Builder().url(prefs.baseUrl() + path).get()).build();
        try (Response resp = client.newCall(req).execute()) {
            String body = resp.body() == null ? "" : resp.body().string();
            if (!resp.isSuccessful()) throw new HttpException(resp.code(), httpError(resp.code(), body));
            return body;
        }
    }

    private JSONArray getJsonArrayPost(String path, JSONObject body) throws IOException {
        Request req = auth(new Request.Builder()
                .url(prefs.baseUrl() + path)
                .post(RequestBody.create(body.toString(), JSON))).build();
        try (Response resp = client.newCall(req).execute()) {
            String text = resp.body() == null ? "" : resp.body().string();
            if (!resp.isSuccessful()) throw new HttpException(resp.code(), httpError(resp.code(), text));
            try {
                return new JSONArray(text);
            } catch (JSONException e) {
                return new JSONArray();
            }
        }
    }

    static String httpError(int code, String body) {
        String hint;
        switch (code) {
            case 401: hint = "令牌无效或未填写"; break;
            case 403: hint = "令牌没有权限"; break;
            case 404: hint = "地址不对（检查主机名/端口）"; break;
            case 405: hint = "接口不允许该操作"; break;
            case 502: case 503: hint = "服务端未就绪（HA 可能正在启动）"; break;
            default: hint = "HTTP " + code;
        }
        String b = body == null ? "" : body.trim();
        if (b.length() > 160) b = b.substring(0, 160) + "…";
        return hint + (b.isEmpty() ? "" : "\n" + b);
    }

    static String friendly(IOException e) {
        if (e instanceof HttpException) return e.getMessage();
        if (e instanceof UnknownHostException) {
            return "DNS 解析失败：" + e.getMessage()
                    + "\n请检查域名拼写、DNS 服务器是否可达，或开启「解析失败时回退系统 DNS」。";
        }
        if (e instanceof SSLHandshakeException) {
            return "证书校验失败：" + safeMessage(e)
                    + "\n若使用自签名证书，可开启「信任所有证书」。";
        }
        if (e instanceof SocketTimeoutException) {
            return "连接超时。请检查：端口是否正确、DDNS 是否指向当前 IP、防火墙是否放行。";
        }
        if (e instanceof ConnectException) {
            return "连接被拒绝。请检查端口（默认 8123）以及 HA 是否在该 IP 上监听。";
        }
        return "网络错误：" + safeMessage(e);
    }

    private static String safeMessage(Exception e) {
        String m = e.getMessage();
        return m == null ? e.getClass().getSimpleName() : m;
    }

    static final class HttpException extends IOException {
        HttpException(int code, String message) {
            super("HTTP " + code + "：" + message);
        }
    }
}
