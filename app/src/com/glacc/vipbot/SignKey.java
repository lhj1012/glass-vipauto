package com.glacc.vipbot;

/**
 * 任务中心上报接口的签名 key（从 App 客户端常量提取）。
 * 源码里留空；本地构建时在 app/signkey.properties 写 sign_key=... 再跑 build.sh，
 * 脚本会把真实值写入 build 目录下的临时副本，不会提交到仓库。
 */
public final class SignKey {
    public static final String VALUE = "__SIGN_KEY__";
    private SignKey() {}
}
