package com.glacc.vipbot;

import android.content.Context;
import android.content.SharedPreferences;

/** 配置存储：间隔时间、各任务开关。 */
public class Store {
    private static final String P = "glvipbot2";
    public static final int DEFAULT_GAP = 10000;

    // 任务开关 key
    public static final String K_TC = "on_taskcenter";     // 任务中心(时长) 全部
    public static final String K_W_SIGNIN = "on_w_signin"; // 福利-签到
    public static final String K_W_AD = "on_w_ad";         // 福利-看广告
    public static final String K_W_TIMED = "on_w_timed";   // 福利-定时奖励
    public static final String K_W_CARD = "on_w_card";     // 福利-补签卡任务
    public static final String K_W_GAME = "on_w_game";     // 福利-玩小游戏
    public static final String K_WISH = "on_wish";         // 心愿工坊-每日打卡

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(P, Context.MODE_PRIVATE);
    }

    public static int getGap(Context c) { return sp(c).getInt("gap_ms", DEFAULT_GAP); }
    public static void setGap(Context c, int ms) { sp(c).edit().putInt("gap_ms", ms).apply(); }

    public static boolean on(Context c, String key, boolean def) { return sp(c).getBoolean(key, def); }
    public static void setOn(Context c, String key, boolean v) { sp(c).edit().putBoolean(key, v).apply(); }
}
