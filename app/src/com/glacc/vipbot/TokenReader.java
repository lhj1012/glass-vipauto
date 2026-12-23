package com.glacc.vipbot;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 通过 root (su) 从给梨加速器 App 的 auth_pref.xml 读取登录 token。 */
public class TokenReader {
    public static final String TARGET_PKG = "com.geilijiasu.glacc";
    public static final String PREFS = "auth_pref";
    static final String AUTH_XML = "/data/data/" + TARGET_PKG + "/shared_prefs/auth_pref.xml";

    public static class Cred {
        public String accessToken;
        public String refreshToken;
        public String sub;
    }

    public static volatile String lastError = "";

    /** 执行 su 命令，返回 [exitCode, stdout, stderr]。 */
    public static Object[] su(String cmd) {
        Object[] r = suRaw(new String[]{"/system/bin/su", "-c", cmd});
        if ((Integer) r[0] == 0 && ((String) r[1]).length() > 0) return r;
        // KernelSU: 用 -M 在全局挂载命名空间执行（应用自己的 mount ns 可能看不到别的 app 的 data）
        Object[] r2 = suRaw(new String[]{"/system/bin/su", "-M", "-c", cmd});
        if ((Integer) r2[0] == 0 && ((String) r2[1]).length() > 0) return r2;
        return r;
    }

    static Object[] suRaw(String[] argv) {
        try {
            Process p = Runtime.getRuntime().exec(argv);
            String out = read(p.getInputStream());
            String err = read(p.getErrorStream());
            int rc = p.waitFor();
            return new Object[]{rc, out == null ? "" : out, err == null ? "" : err};
        } catch (Throwable t) {
            return new Object[]{-1, "", "EX:" + t};
        }
    }

    static String read(InputStream is) {
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = br.readLine()) != null) sb.append(l).append('\n');
            br.close();
            return sb.toString();
        } catch (Throwable t) { return null; }
    }

    /** root 读 auth_pref.xml -> 解析 auth_pref 中的 credentials JSON */
    public static Cred readByRoot() {
        lastError = "";
        Object[] r = su("cat " + AUTH_XML);
        int rc = (Integer) r[0];
        String out = (String) r[1], err = (String) r[2];
        lastError = "rc=" + rc + " out=" + out.length() + " err=" + (err.length() > 120 ? err.substring(0, 120) : err);
        if (rc != 0 || out.length() < 20) return null;
        return parseAuthXml(out);
    }

    static Cred parseAuthXml(String xml) {
        try {
            String clean = xml.replace("&quot;", "\"").replace("&amp;", "&")
                    .replace("&lt;", "<").replace("&gt;", ">").replace("&apos;", "'");
            Matcher m = Pattern.compile("\\{[^{}]*\"access_token\"[^{}]*\\}", Pattern.DOTALL).matcher(clean);
            if (m.find()) {
                Cred c = parse(m.group());
                if (c != null) return c;
            }
        } catch (Throwable t) { }
        return null;
    }

    public static Cred parse(String json) {
        try {
            JSONObject j = new JSONObject(json);
            Cred c = new Cred();
            c.accessToken = j.optString("access_token", null);
            c.refreshToken = j.optString("refresh_token", null);
            c.sub = j.optString("sub", null);
            if (c.accessToken == null || c.accessToken.length() == 0) return null;
            return c;
        } catch (Throwable t) { return null; }
    }

    /** 解析 auth_pref 里的 expires_at（用于显示，可空） */
    public static String parseExpires(String json) {
        try { return new JSONObject(json).optString("expires_at", ""); } catch (Throwable t) { return ""; }
    }
}
