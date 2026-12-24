package com.glacc.vipbot;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 自动领奖：任务中心（时长）+ 福利（活动中心）+ 心愿工坊打卡，按开关执行。 */
public class Bot {
    public interface Cb {
        void log(String s);
        void state(String s);
        boolean cancelled();
    }

    public static class Cfg {
        public boolean taskCenter = true;
        public boolean wSignin = true;
        public boolean wAd = true;
        public boolean wTimed = true;
        public boolean wCard = true;
        public boolean wGame = false;
        public boolean wish = true;
        public int gapMs = 1500;
    }

    public static class Result { public int total; public int ok; public int fail; public int coin; }

    private final ApiClient api;
    private final Cb cb;
    private final Cfg cfg;

    public Bot(ApiClient api, Cb cb, Cfg cfg) {
        this.api = api; this.cb = cb; this.cfg = cfg;
    }

    public Result runOneShot() {
        Result res = new Result();
        if (cfg.taskCenter) runTaskCenter(res);
        if (cfg.wSignin || cfg.wAd || cfg.wTimed || cfg.wCard) runWelfare(res);
        if (cfg.wish) runWish(res);
        return res;
    }

    // ---------- 任务中心（时长/VIP） ----------
    private void runTaskCenter(Result res) {
        try {
            cb.state("任务中心：拉取列表…");
            JSONObject list = api.getTaskList();
            if (list == null) { cb.log("任务中心: 拉取失败"); return; }
            if (list.optInt("code", -1) != 0) { cb.log("任务中心: " + list.optString("result")); return; }
            JSONObject data = list.optJSONObject("data");
            if (data == null) return;
            String snapshot = data.optString("snapshotId", "");
            long strategy = data.optLong("strategyId", 1);
            JSONArray masters = data.optJSONArray("list");
            if (masters == null) return;
            List<long[]> todo = new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (int i = 0; i < masters.length(); i++) {
                JSONObject m = masters.optJSONObject(i);
                if (m == null) continue;
                long master = m.optLong("masterTaskId");
                JSONArray details = m.optJSONArray("taskDetailList");
                if (details == null) continue;
                for (int j = 0; j < details.length(); j++) {
                    JSONObject t = details.optJSONObject(j);
                    if (t == null || t.optBoolean("finish", false) || !t.optBoolean("canWatch", false)) continue;
                    int cur = t.optInt("stageCurrent", 0), sum = t.optInt("stageSum", 0);
                    if (sum <= cur) continue;
                    todo.add(new long[]{master, t.optLong("taskId"), cur, sum});
                    names.add(t.optString("taskName", ""));
                }
            }
            cb.log("任务中心: 待做 " + todo.size() + " 个");
            for (int i = 0; i < todo.size(); i++) {
                if (cb.cancelled()) return;
                long master = todo.get(i)[0], task = todo.get(i)[1];
                int cur = (int) todo.get(i)[2], sum = (int) todo.get(i)[3];
                String nm = names.get(i);
                for (int st = cur + 1; st <= sum; st++) {
                    if (cb.cancelled()) return;
                    cb.state("任务中心: " + nm + " " + st + "/" + sum);
                    String rid = "tc-" + Long.toHexString(System.currentTimeMillis()) + "-" + st;
                    boolean ok = api.pushStage(master, task, snapshot, strategy, st, rid);
                    res.total++; if (ok) res.ok++; else res.fail++;
                    sleep(cfg.gapMs);
                }
            }
        } catch (Exception e) { cb.log("任务中心异常: " + e); }
    }

    // ---------- 福利板块（活动中心） ----------
    private void runWelfare(Result res) {
        try {
            cb.state("福利：拉取任务…");
            WelfareApi w = new WelfareApi(api, cb::log);
            JSONObject root = w.getTasks();
            if (root == null) { cb.log("福利: 拉取失败"); return; }
            JSONObject data = root.optJSONObject("data");
            if (data == null) { cb.log("福利: " + root.optString("result")); return; }
            JSONArray list = data.optJSONArray("list");
            if (list == null) return;
            for (int i = 0; i < list.length(); i++) {
                if (cb.cancelled()) return;
                JSONObject it = list.optJSONObject(i);
                if (it == null) continue;
                JSONObject def = it.optJSONObject("definition");
                JSONObject task = it.optJSONObject("task");
                if (def == null || task == null) continue;
                String type = def.optString("taskType", "");
                String userTaskId = task.optString("id", "");
                String name = def.optString("name", "");
                int progress = task.optInt("progress", 0);
                int target = task.optInt("progressTarget", 0);
                int status = task.optInt("status", 0);
                if (status == 1 || (target > 0 && progress >= target)) continue;

                switch (type) {
                    case "signin":
                        if (!cfg.wSignin) continue;
                        cb.state("福利: " + name);
                        if (w.completeTask(userTaskId, "base", null) != null) res.ok++; else res.fail++;
                        res.total++; sleep(cfg.gapMs);
                        break;
                    case "ad":
                        if (!cfg.wAd) continue;
                        for (int k = progress; k < target; k++) {
                            if (cb.cancelled()) return;
                            cb.state("福利: " + name + " " + (k + 1) + "/" + target);
                            if (w.completeTask(userTaskId, "ad_reward", null) != null) res.ok++; else res.fail++;
                            res.total++; sleep(cfg.gapMs);
                        }
                        break;
                    case "timed_ad": {
                        // 判断是「补签卡任务」(has cardTask.windows[].windowKey) 还是「定时领奖励」(rule.windows[].key)
                        boolean card = it.optJSONObject("cardTask") != null;
                        boolean enabled = card ? cfg.wCard : cfg.wTimed;
                        if (!enabled) continue;
                        if (card) {
                            // 补签卡：每个窗口要 requiredAds 次广告才发 1 张卡
                            JSONArray ws = it.getJSONObject("cardTask").optJSONArray("windows");
                            if (ws != null) for (int wi = 0; wi < ws.length(); wi++) {
                                JSONObject w0 = ws.optJSONObject(wi);
                                if (w0 == null || !w0.optBoolean("canExecute", false)) continue;
                                String wk = w0.optString("windowKey", "");
                                int need = w0.optInt("requiredAds", 4) - w0.optInt("watchedAds", 0);
                                int done = w0.optInt("watchedAds", 0);
                                for (int k = 0; k < need; k++) {
                                    if (cb.cancelled()) return;
                                    cb.state("福利: " + name + " " + w0.optString("title", wk)
                                            + " " + (done + k + 1) + "/" + w0.optInt("requiredAds", 4));
                                    if (w.completeTask(userTaskId, "ad_reward", wk) != null) res.ok++; else res.fail++;
                                    res.total++; sleep(cfg.gapMs);
                                }
                            }
                        } else {
                            List<String> winKeys = timedWindowKeys(null, def.optJSONObject("rule"));
                            if (winKeys.isEmpty()) { cb.log("福利: " + name + " 无可用时段"); continue; }
                            for (String wk : winKeys) {
                                if (cb.cancelled()) return;
                                cb.state("福利: " + name + " 时段 " + wk);
                                if (w.completeTask(userTaskId, "ad_reward", wk) != null) res.ok++; else res.fail++;
                                res.total++; sleep(cfg.gapMs);
                            }
                        }
                        break;
                    }
                    case "mini_game":
                        if (!cfg.wGame) continue;
                        cb.log("福利: " + name + " (" + progress + "/" + target + ") — 需在给梨内真实登录游戏，接口无法完成，跳过");
                        continue;
                    default:
                        continue;
                }
            }
        } catch (Exception e) { cb.log("福利异常: " + e); }
    }

    private List<String> timedWindowKeys(JSONObject cardTask, JSONObject rule) {
        List<String> out = new ArrayList<>();
        try {
            if (cardTask != null) {
                JSONArray ws = cardTask.optJSONArray("windows");
                if (ws != null) for (int i = 0; i < ws.length(); i++) {
                    JSONObject w = ws.optJSONObject(i);
                    if (w != null && w.optBoolean("canExecute", false))
                        out.add(w.optString("windowKey", ""));
                }
            } else if (rule != null) {
                JSONArray ws = rule.optJSONArray("windows");
                if (ws != null) for (int i = 0; i < ws.length(); i++) {
                    JSONObject w = ws.optJSONObject(i);
                    if (w == null) continue;
                    if (currentInWindow(w.optString("start"), w.optString("end")))
                        out.add(w.optString("key", ""));
                }
            }
        } catch (Exception ignore) {}
        return out;
    }

    private boolean currentInWindow(String start, String end) {
        try {
            java.util.Calendar c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
            int mins = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE);
            int s = parseHm(start), e = parseHm(end);
            if (s < 0 || e < 0) return true;
            return mins >= s && mins < e;
        } catch (Exception ex) { return true; }
    }

    private int parseHm(String s) {
        try { String[] p = s.split(":"); return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]); }
        catch (Exception e) { return -1; }
    }

    // ---------- 心愿工坊打卡 ----------
    private void runWish(Result res) {
        try {
            cb.state("心愿：检查今日打卡…");
            WelfareApi w = new WelfareApi(api, cb::log);
            JSONObject cur = w.getChallenge();
            if (cur == null) { cb.log("心愿: 拉取失败"); return; }
            JSONObject data = cur.optJSONObject("data");
            if (data == null) { cb.log("心愿: " + cur.optString("result")); return; }
            String challengeId = data.optString("id", "");
            if (challengeId.length() == 0) { cb.log("心愿: 无进行中挑战"); return; }
            JSONObject daysRoot = w.getChallengeDays(challengeId);
            JSONObject dd = daysRoot != null ? daysRoot.optJSONObject("data") : null;
            if (dd == null) { cb.log("心愿: 取每日任务失败"); return; }
            JSONArray days = dd.optJSONArray("days");
            if (days == null) return;
            for (int i = 0; i < days.length(); i++) {
                JSONObject day = days.optJSONObject(i);
                if (day == null) continue;
                if (day.optInt("status", 0) == 1) continue; // 已签到
                if (!day.optBoolean("canExecute", false)) continue;
                int dayNo = day.optInt("dayNo", 0);
                JSONArray tasks = day.optJSONArray("tasks");
                if (tasks == null) continue;
                boolean allOk = true;
                for (int j = 0; j < tasks.length(); j++) {
                    if (cb.cancelled()) return;
                    JSONObject t = tasks.optJSONObject(j);
                    if (t == null) continue;
                    if (t.optInt("status", 0) == 1) continue;
                    String tplId = t.optString("templateDetailId", "");
                    String ttype = t.optString("taskType", "");
                    int prog = t.optInt("progress", 0), tgt = t.optInt("target", 0);
                    String mode = "signin".equals(ttype) ? "base" : "ad_reward";
                    for (int k = prog; k < tgt; k++) {
                        if (cb.cancelled()) return;
                        cb.state("心愿: 第" + dayNo + "天 " + t.optString("name", "") + " " + (k + 1) + "/" + tgt);
                        if (w.completeChallengeAction(challengeId, dayNo, tplId, mode) == null) {
                            res.fail++; allOk = false; break;
                        }
                        res.ok++; res.total++;
                        sleep(cfg.gapMs);
                    }
                    if (!allOk) break;
                }
                if (allOk) cb.log("心愿: 第" + dayNo + "天打卡完成");
            }
        } catch (Exception e) { cb.log("心愿异常: " + e); }
    }

    private void sleep(int ms) {
        try { Thread.sleep(Math.max(0, ms)); } catch (InterruptedException ignored) {}
    }
}
