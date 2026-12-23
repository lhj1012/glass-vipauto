# glass-vipauto

给梨加速器 VIP 自动助手：Android App（包名 `com.glacc.vipbot`）+ 逆向接口说明。
App 通过 root 读取给梨登录态的 token，自动调用服务端接口领取 **任务中心 VIP 时长**、**福利板块金币**、**心愿工坊每日打卡**。

> 仅用于学习交流与个人设备研究，请遵守目标服务条款。

## 功能

- **任务中心**（VIP 时长）：`mobileGLTaskList` / `mobileGLTaskPush` 自动上报全部任务
- **福利 · 活动中心**（金币）：每日签到、看广告、定时领奖励（3 个时段）、补签卡任务
- **心愿工坊**：每日打卡任务
- 每个任务单独开关、可设执行间隔（默认 10000ms，快捷 1000/5000/10000/20000）
- 界面：iOS 液态玻璃悬浮底栏、MIUIX 风格卡片、两个 Tab（启动 / 设置）

## 界面

| 页面 | 内容 |
|---|---|
| 启动 | 登录状态卡（root 读取 token）、启动/停止按钮、运行日志 |
| 设置 | 执行间隔、任务开关、说明 |

## 构建

依赖：JDK 8+、Android SDK build-tools 34（`aapt2` `d8` `apksigner`）、`android-34/android.jar`。

```bash
cp signkey.properties.example signkey.properties   # 填 sign_key（任务中心签名 key，从客户端常量提取）
mkdir -p keystore && cp 你的签名.jks keystore/release.jks   # 或自己生成: keytool -genkeypair -keystore keystore/release.jks -alias glvipbot -keyalg RSA -keysize 2048
export ANDROID_JAR=/path/android-34/android.jar BUILD_TOOLS=/path/build-tools/34.0.0
./build.sh   # 产物 build/GLVipBot.apk
```

签名默认口令 `android`（可用 `ks_pass`/`key_pass` 环境变量覆盖）。
`signkey.properties` 与 keystore 已被 `.gitignore` 忽略，不会进仓库；`SignKey.java` 中 `__SIGN_KEY__` 在构建时由脚本替换。

## 安装

```bash
adb install -r app/apk/GLVipBot-v2.0.apk
```

需要 root（KernelSU/Magisk，并在 root 管理器中授权本 App）。首次打开点「用 Root 刷新 Token」。
Token 从 `/data/data/com.geilijiasu.glacc/shared_prefs/auth_pref.xml` 读取（`su -M` 全局挂载命名空间），约 2 小时过期，重开给梨即可刷新。

## 接口

Base：`https://game-xacc.xunlei.com`

公共请求头：`appid: 8`、`package-name: glacc`、`x-client-type: glacc_android`、`user-id: <sub>`、`app-version: 3.0.0`、`Authorization: Bearer <access_token>`。

### 任务中心
- `GET /xlppc.gacs/api/gxsdn/act/advert/mobileGLTaskList?appid=8&taskCenterVersion=2`
- `POST /xlppc.gacs/api/gxsdn/act/advert/mobileGLTaskPush?taskCenterVersion=2`
  body：`{masterTaskId, taskId, snapshotId, strategyId, timestamp, expectedStage, requestId, extData, sign}`
  `sign = md5("key=<SIGN_KEY>&masterTaskId=..&taskId=..&timestamp=..")`（字段按字典序）

### 福利（活动中心）
Base：`.../xlppc.backends/activity-center`，需额外头 `X-Wish-Contract: makeup-v1`
- `GET /tasks` — 任务列表（signin / ad / timed_ad / mini_game）
- `POST /tasks/{userTaskId}/complete` — body `{actionNo(uuid), mode: "base"|"ad_reward", windowKey?}`
- 定时领奖励 `windowKey` 1/2/3 = 7-11 / 12-15 / 17-23 点；补签卡 `Q1..Q5` 各需看 4 次广告
- mini_game 需真实游戏登录，App 内已跳过

### 心愿工坊
- `GET /challenges/current` → `id`
- `GET /challenges/{id}/days`
- `POST /challenges/{id}/actions/complete` — body `{dayNo, templateDetailId, actionNo(uuid), mode: "ad_reward"}`

## 目录

```
app/src/com/glacc/vipbot/   源码（MainActivity/ApiClient/WelfareApi/Bot/Store/TokenReader/SignKey）
app/res/                    图标与资源
app/apk/GLVipBot-v2.0.apk   已签名 APK
tools_legacy/               早期 Python 脚本
build.sh                    构建脚本
```

## 说明

- 使用了 FrameLayout 叠层实现「内容穿透到悬浮底栏后面」的视觉效果（无 RenderEffect，兼容旧系统）。
- 早期 LSPosed 模块方案因目标 App 有 SecNeo 加固、加载模块会崩溃，已废弃，现为纯 root 独立 App。
