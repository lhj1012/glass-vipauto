package com.glacc.vipbot;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.UUID;

/** 福利板块（活动中心 /xlppc.backends/activity-center）接口封装。 */
public class WelfareApi {
    public interface Log { void on(String s); }
    private final ApiClient http;
    private final Log log;

    public WelfareApi(ApiClient http, Log log) { this.http = http; this.log = log; }

    private void L(String s) { if (log != null) log.on(s); }

    private static final String BASE = "https://game-xacc.xunlei.com/xlppc.backends/activity-center";

    /** 简化：ApiClient 的 request 是 private，这里用反射或复制一份。
     *  为避免改动 original ApiClient，直接在此实现一个小的 JSON 请求。 */
    private String req(String path, String method, String body, boolean wishHeader) {
        return http.requestExt(BASE + path, method, body, wishHeader ? "makeup-v1" : null);
    }

    /** GET /tasks */
    public JSONObject getTasks() {
        try { return new JSONObject(req("/tasks", "GET", null, true)); }
        catch (Exception e) { return null; }
    }

    /** GET /overview */
    public JSONObject getOverview() {
        try { return new JSONObject(req("/overview", "GET", null, true)); }
        catch (Exception e) { return null; }
    }

    /** POST /tasks/{taskId}/complete 返回 data 或 null */
    public JSONObject completeTask(String userTaskId, String mode, String windowKey) {
        try {
            JSONObject b = new JSONObject();
            b.put("actionNo", UUID.randomUUID().toString());
            b.put("mode", mode);
            if (windowKey != null && windowKey.length() > 0) b.put("windowKey", windowKey);
            String s = req("/tasks/" + userTaskId + "/complete", "POST", b.toString(), true);
            JSONObject j = new JSONObject(s);
            if (j.optInt("code", -1) != 0) {
                L("福利任务 " + userTaskId + " 失败: " + j.optString("result"));
                return null;
            }
            JSONObject d = j.optJSONObject("data");
            if (d != null) {
                String coin = d.optString("coinAmount", "");
                if (coin.length() > 0) L("福利 +" + coin + " 金币");
            }
            return d;
        } catch (Exception e) { L("福利任务异常: " + e); return null; }
    }

    /** GET /challenges/current */
    public JSONObject getChallenge() {
        try { return new JSONObject(req("/challenges/current", "GET", null, true)); }
        catch (Exception e) { return null; }
    }

    /** GET /challenges/{id}/days */
    public JSONObject getChallengeDays(String challengeId) {
        try { return new JSONObject(req("/challenges/" + challengeId + "/days", "GET", null, true)); }
        catch (Exception e) { return null; }
    }

    /** POST /challenges/{id}/actions/complete */
    public JSONObject completeChallengeAction(String challengeId, int dayNo,
                                             String templateDetailId, String mode) {
        try {
            JSONObject b = new JSONObject();
            b.put("dayNo", dayNo);
            b.put("templateDetailId", templateDetailId);
            b.put("actionNo", UUID.randomUUID().toString());
            b.put("mode", mode);
            String s = req("/challenges/" + challengeId + "/actions/complete", "POST", b.toString(), true);
            JSONObject j = new JSONObject(s);
            if (j.optInt("code", -1) != 0) {
                L("心愿打卡失败: " + j.optString("result"));
                return null;
            }
            return j.optJSONObject("data");
        } catch (Exception e) { L("心愿打卡异常: " + e); return null; }
    }
}
