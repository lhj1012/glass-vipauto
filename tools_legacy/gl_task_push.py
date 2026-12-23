#!/usr/bin/env python3
"""
给梨加速器 · 任务中心「跳过广告领 VIP 时长」上报脚本

原理（来自 Hermes bundle 反编译）：
  任务中心 H5 点「观看广告」→ 原生 openTaskCenterAd →
  播放激励视频后，原生把每个阶段报给服务端：
    POST https://game-xacc.xunlei.com/xlppc.gacs/api/gxsdn/act/advert/mobileGLTaskPush?taskCenterVersion=2
    body = {masterTaskId, taskId, timestamp, requestId, expectedStage,
            snapshotId, strategyId, extData, sign}
    sign = md5(  "masterTaskId=..&taskId=..&timestamp=..&key=<KEY>"  )   # key 按字典序拼
  发奖判定完全在服务端。广告只是这个上报接口的触发器，所以直接构造 HTTP 请求即可跳过广告。

用法：
  python3 gl_task_push.py --token "<Authorization头>" --user-id <登录用户sub数字ID> --check
  python3 gl_task_push.py --token "..." --user-id 1234567890
  python3 gl_task_push.py --token "..." --user-id 1234567890 --master 2 --task 3 --times 2
  python3 gl_task_push.py --token "..." --user-id 1234567890 --dry-run    # 只打印要发的包

取 token：手机抓包看请求头 Authorization: Bearer <JWT>；user-id 是 JWT payload 的 sub（数字）。
"""
import argparse, os, hashlib, json, random, ssl, string, sys, time, urllib.request, urllib.error

HOST = "https://game-xacc.xunlei.com"
SIGN_KEY = os.environ.get("GL_SIGN_KEY", "")
CTX = ssl.create_default_context()
CTX.check_hostname = False
CTX.verify_mode = ssl.CERT_NONE

def make_sign(fields, key=SIGN_KEY):
    """fields: dict，拼 'k=v&...&key=<KEY>'（k 字典序），md5 小写"""
    d = dict(fields); d["key"] = key
    s = "&".join(f"{k}={d[k]}" for k in sorted(d))
    return hashlib.md5(s.encode()).hexdigest()

def http(args, path, method="POST", body=None, query=None):
    url = HOST + path
    if query:
        url += "?" + "&".join(f"{k}={v}" for k, v in query.items())
    data = json.dumps(body).encode() if body is not None else None
    h = {
        "Content-Type": "application/json",
        "User-Agent": "okhttp/4.9.0",
        "appid": "8",
        "package-name": "glacc",
        "x-client-type": "glacc_android",
        "user-id": str(args.user_id),
        "Authorization": args.token if args.token.startswith("Bearer") else "Bearer " + args.token,
        "app-version": "3.0.0",
    }
    if args.dry_run:
        print(f"[dry-run] {method} {url}")
        print(json.dumps(body, ensure_ascii=False) if body else "(no body)")
        return {"code": 0, "data": {}}
    req = urllib.request.Request(url, data=data, headers=h, method=method)
    try:
        raw = urllib.request.urlopen(req, timeout=25, context=CTX).read()
    except urllib.error.HTTPError as e:
        raw = e.read()
        print(f"[HTTP {e.code}] {raw[:300]!r}")
        return None
    try:
        return json.loads(raw)
    except Exception:
        print("[bad json]", raw[:300]); return None

def get_tasks(args):
    q = {"appid": 8, "taskCenterVersion": 2}
    r = http(args, "/xlppc.gacs/api/gxsdn/act/advert/mobileGLTaskList", "GET", query=q)
    return r

def find_cards(resp):
    """在 taskList 响应里递归找 cards / tasks 数组"""
    if not isinstance(resp, dict):
        return []
    data = resp.get("data", resp)
    if isinstance(data, dict):
        for k in ("cards", "tasks", "taskList", "list"):
            v = data.get(k)
            if isinstance(v, list) and v:
                return v
    if isinstance(data, list):
        return data
    return []

def push_stage(args, master, task, snapshot, strategy, stage, request_id):
    ts = int(time.time())
    body = {
        "masterTaskId": master, "taskId": task,
        "snapshotId": snapshot, "strategyId": strategy,
        "timestamp": ts, "expectedStage": stage,
        "requestId": request_id, "extData": {},
    }
    body["sign"] = make_sign({"masterTaskId": master, "taskId": task, "timestamp": ts})
    return http(args, "/xlppc.gacs/api/gxsdn/act/advert/mobileGLTaskPush",
                "POST", body=body, query={"taskCenterVersion": 2})

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--token", required=True)
    ap.add_argument("--user-id", required=True)
    ap.add_argument("--master", type=int, default=2)
    ap.add_argument("--task", type=int, default=0, help="0=自动处理该 masterTask 下所有可做任务")
    ap.add_argument("--times", type=int, default=0, help="每个任务上报几次（默认 stageTotal）")
    ap.add_argument("--snapshot", default="")
    ap.add_argument("--strategy", type=int, default=0)
    ap.add_argument("--check", action="store_true", help="只拉任务列表看状态")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    r = get_tasks(args)
    if args.check:
        print(json.dumps(r, ensure_ascii=False)[:4000]); return
    cards = find_cards(r)
    data = (r or {}).get("data", {}) if isinstance(r, dict) else {}
    snap = args.snapshot or (data.get("snapshotId") if isinstance(data, dict) else "") or ""
    strat = args.strategy or (data.get("strategyId") if isinstance(data, dict) else 0) or 0
    print(f"[list] code={r.get('code') if isinstance(r, dict) else '?'} cards={len(cards)} snapshot={snap} strategy={strat}")
    if not cards:
        print("[-] 没拿到任务卡片；先 --check 看响应结构，或用 --snapshot/--strategy 手动指定"); return
    for c in cards:
        if c.get("masterTaskId") != args.master:
            continue
        if args.task and c.get("taskId") != args.task:
            continue
        st = c.get("stageTotal", 0) or 0
        cur = c.get("stageCurrent", 0) or 0
        times = args.times or max(st - cur, 0) or 1
        if c.get("finished"):
            print(f"[skip] master={args.master} task={c.get('taskId')} 已完成"); continue
        csnap = c.get("snapshotId") or snap
        cstrat = c.get("strategyId") or strat
        if not csnap or not cstrat:
            print("[-] 该卡片缺 snapshotId/strategyId，响应里找一下或手动传"); continue
        base = f"tc-{int(time.time()*1000):x}-{''.join(random.choices(string.ascii_lowercase+string.digits, k=3))}"
        for i in range(times):
            stage = cur + i + 1
            rid = f"{base}-{i+1}"
            resp = push_stage(args, args.master, c.get("taskId"), csnap, cstrat, stage, rid)
            print(f"[{args.master}/{c.get('taskId')} stage {stage}] -> {json.dumps(resp, ensure_ascii=False)[:400]}")
            if not resp or resp.get("code") != 0:
                print("[-] 服务端未接受，停在这个任务"); break
            time.sleep(1.2)

if __name__ == "__main__":
    main()
