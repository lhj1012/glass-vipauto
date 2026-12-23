package com.glacc.vipbot;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** 给梨加速器任务中心服务端接口封装（与 Hermes bundle 反编译逻辑一致）。 */
public class ApiClient {
    public static final String HOST = "https://game-xacc.xunlei.com";
    public static final String SIGN_KEY = SignKey.VALUE;
    public String userId = "888197";

    public String token = "";       // 不带 Bearer 前缀
    public String tokenRaw = "";    // 原始 access_token
    public String refreshToken = "";

    public interface Log { void on(String line); }
    private final Log log;
    public ApiClient(Log log) { this.log = log; }

    private void L(String s) { if (log != null) log.on(s); }

    public static String md5(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    /** sign = md5("masterTaskId=..&taskId=..&timestamp=..&key=..." ) 按 key 字典序 */
    public static String sign(long master, long task, long ts) {
        String plain = "key=" + SIGN_KEY
                + "&masterTaskId=" + master
                + "&taskId=" + task
                + "&timestamp=" + ts;
        return md5(plain);
    }

    private String request(String path, String method, String body, String query) {
        try {
            String url = HOST + path + (query != null ? "?" + query : "");
            URL u = new URL(url);
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(20000);
            c.setReadTimeout(25000);
            c.setRequestProperty("User-Agent", "okhttp/4.9.0");
            c.setRequestProperty("appid", "8");
            c.setRequestProperty("package-name", "glacc");
            c.setRequestProperty("x-client-type", "glacc_android");
            c.setRequestProperty("user-id", userId);
            c.setRequestProperty("app-version", "3.0.0");
            if (token != null && token.length() > 0)
                c.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                c.setRequestProperty("Content-Type", "application/json");
                c.setDoOutput(true);
                byte[] b = body.getBytes("UTF-8");
                OutputStream os = c.getOutputStream();
                os.write(b); os.flush(); os.close();
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            if (in != null) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
            }
            c.disconnect();
            String resp = new String(bo.toByteArray(), "UTF-8");
            if (code >= 400) L("HTTP " + code + " " + (resp.length() > 200 ? resp.substring(0, 200) : resp));
            return resp;
        } catch (Exception e) {
            L("请求异常: " + e);
            return null;
        }
    }

    /** 获取任务列表，返回 root JSON（失败 null） */
    public JSONObject getTaskList() {
        String s = request("/xlppc.gacs/api/gxsdn/act/advert/mobileGLTaskList",
                "GET", null, "appid=8&taskCenterVersion=2");
        if (s == null) return null;
        try { return new JSONObject(s); } catch (Exception e) { L("解析失败: " + e); return null; }
    }

    /** 上报一个 stage；返回 true=成功发奖 */
    public boolean pushStage(long master, long task, String snapshot, long strategy,
                             int stage, String requestId) {
        long ts = System.currentTimeMillis() / 1000L;
        try {
            JSONObject body = new JSONObject();
            body.put("masterTaskId", master);
            body.put("taskId", task);
            body.put("snapshotId", snapshot);
            body.put("strategyId", strategy);
            body.put("timestamp", ts);
            body.put("expectedStage", stage);
            body.put("requestId", requestId);
            body.put("extData", new JSONObject());
            body.put("sign", sign(master, task, ts));
            String q = "taskCenterVersion=2";
            String r = request("/xlppc.gacs/api/gxsdn/act/advert/mobileGLTaskPush",
                    "POST", body.toString(), q);
            if (r == null) return false;
            JSONObject j = new JSONObject(r);
            if (j.optInt("code", -1) != 0) {
                L("服务端: " + j.optString("result", r.substring(0, Math.min(200, r.length()))));
                return false;
            }
            JSONObject d = j.optJSONObject("data");
            String st = d != null ? d.optString("rewardStatus", "") : "";
            if ("success".equals(st)) {
                int amt = d != null ? d.optInt("rewardAmount", 0) : 0;
                L("+ " + amt + " 币 (stage " + stage + ")");
                return true;
            }
            L("未发奖: rewardStatus=" + st);
            return false;
        } catch (Exception e) { L("上报异常: " + e); return false; }
    }

    /** 扩展请求：可传完整 URL 与 X-Wish-Contract 头（福利/心愿接口用）。 */
    public String requestExt(String fullUrl, String method, String body, String wishContract) {
        try {
            URL u = new URL(fullUrl);
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(20000);
            c.setReadTimeout(25000);
            c.setRequestProperty("User-Agent", "okhttp/4.9.0");
            c.setRequestProperty("appid", "8");
            c.setRequestProperty("package-name", "glacc");
            c.setRequestProperty("x-client-type", "glacc_android");
            c.setRequestProperty("user-id", userId);
            c.setRequestProperty("app-version", "3.0.0");
            if (wishContract != null && wishContract.length() > 0)
                c.setRequestProperty("X-Wish-Contract", wishContract);
            if (token != null && token.length() > 0)
                c.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                c.setRequestProperty("Content-Type", "application/json");
                c.setDoOutput(true);
                OutputStream os = c.getOutputStream();
                os.write(body.getBytes("UTF-8")); os.flush(); os.close();
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            if (in != null) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
            }
            c.disconnect();
            String resp = new String(bo.toByteArray(), "UTF-8");
            if (code >= 400) L("HTTP " + code + " " + (resp.length() > 200 ? resp.substring(0, 200) : resp));
            return resp;
        } catch (Exception e) { L("请求异常: " + e); return null; }
    }

    public static JSONObject getWalletTxt(ApiClient c) {
        String s = c.request("/xlppc.gacs/api/gxsdn/gold/get_user_wallet", "GET", null, null);
        if (s == null) return null;
        try { return new JSONObject(s); } catch (Exception e) { return null; }
    }
}
