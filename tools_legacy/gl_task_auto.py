import json,hashlib,time,random,string,ssl,urllib.request,urllib.error
T="eyJhbGciOiJSUzI1NiIsImtpZCI6IjVlNDAzMGE0LTU2YzUtNDZiOC1iM2JjLTBjNGU3OTk2ZmI0YyJ9.eyJpc3MiOiJodHRwczovL3VzZXIuZ2VpbGlqaWFzdS5uZXQiLCJzdWIiOiI4ODgxOTciLCJhdWQiOiJhYmpJSE9CUk1rODlnT0tjIiwiZXhwIjoxNzk3ODYzMTI4LCJpYXQiOjE3OTc4NTU5MjgsImF0X2hhc2giOiJyLlkxVU1iQUp6U3N5djF5T3o0MnFkWEEiLCJzY29wZSI6InVzZXIgc3NvIHByb2ZpbGUgb2ZmbGluZSIsInByb2plY3RfaWQiOiIzNHFpaTBkNXF3bmU5cjA4YnQ0IiwibWV0YSI6eyJhIjoib3h2NWlIL3ZSNEViWWJNNWQ0bUh0WTNEYjF4b3E3eVVRbjNtNnVGd2dXST0ifX0.tKP2yhfQtKIiSqGb7irEhrkQtoLyH9hXva20CoMGlLJRvKAHS2Z_H8xE4tNTJgpAdSWOQiQnCNX4fz4trUN5mhEjIb5eJRsEthn-gHXaV6b-zU9Q2jVhLIpl_igQxmwWxxXMstetEmSA1WXjZLsrmukNQQPp_8Pwf2y477s2DKOOWFQhOlD-H1qVecSDuU2OY-SGN8b5q9W07C0P0J5GZYq-_x8aVyS5toJSUp0_j2aX4WZcUg-J1i7ep0I-3Ogll100pIN47-BdtdtJRfLAjM1jik2vT2AVUCY3GUhsziIyiVocxzjwij4QUX81qkQooFkbl8wRls_dFr3-rBKPYA"
KEY="07f21229eab0bb7d7c4"
UID="888197"
HOST="https://game-xacc.xunlei.com"
CTX=ssl.create_default_context(); CTX.check_hostname=False; CTX.verify_mode=ssl.CERT_NONE
def sign(f):
    d=dict(f); d["key"]=KEY
    return hashlib.md5("&".join(f"{k}={d[k]}" for k in sorted(d)).encode()).hexdigest()
def call(path, method="GET", body=None, query=None):
    url=HOST+path+("?"+"&".join(f"{k}={v}" for k,v in query.items()) if query else "")
    h={"Content-Type":"application/json","User-Agent":"okhttp/4.9.0","appid":"8","package-name":"glacc",
       "x-client-type":"glacc_android","user-id":UID,"Authorization":"Bearer "+T,"app-version":"3.0.0"}
    req=urllib.request.Request(url,data=json.dumps(body).encode() if body is not None else None,headers=h,method=method)
    try: return json.loads(urllib.request.urlopen(req,timeout=25,context=CTX).read())
    except urllib.error.HTTPError as e: return {"HTTP":e.code,"body":e.read().decode('utf-8','replace')[:300]}
    except Exception as e: return {"ERR":repr(e)[:200]}
lst=call("/xlppc.gacs/api/gxsdn/act/advert/mobileGLTaskList","GET",query={"appid":8,"taskCenterVersion":2})
if lst.get("code")!=0: print("list fail",json.dumps(lst,ensure_ascii=False)[:300]); raise SystemExit
data=lst["data"]; snap=data["snapshotId"]; strat=data["strategyId"]
print(f"[list] snapshot={snap} strategy={strat}")
done=[]; total_coin=0
for m in data["list"]:
    for t in m.get("taskDetailList") or []:
        if t.get("finish"): continue
        if not t.get("canWatch"): continue
        st=int(t.get("stageCurrent") or 0); stsum=int(t.get("stageSum") or 0)
        if stsum<=st: continue
        mid=m["masterTaskId"]; tid=t["taskId"]
        for s in range(st+1, stsum+1):
            ts=int(time.time()); base=f"tc-{int(time.time()*1000):x}-{''.join(random.choices(string.ascii_lowercase+string.digits,k=3))}"
            b={"masterTaskId":mid,"taskId":tid,"snapshotId":snap,"strategyId":strat,"timestamp":ts,
               "expectedStage":s,"requestId":f"{base}-{s}","extData":{}}
            b["sign"]=sign({"masterTaskId":mid,"taskId":tid,"timestamp":ts})
            r=call("/xlppc.gacs/api/gxsdn/act/advert/mobileGLTaskPush","POST",body=b,query={"taskCenterVersion":2})
            ok=r.get("code")==0 and (r.get("data") or {}).get("rewardStatus")=="success"
            amt=(r.get("data") or {}).get("rewardAmount") or 0
            print(f"[{mid}/{tid} {t.get('taskName')} {s}/{stsum}] ok={ok} +{amt}  {str(r.get('result') or r)[:60]}")
            if ok: total_coin+=amt; done.append((mid,tid,s,amt))
            else: print("   ",json.dumps(r,ensure_ascii=False)[:200])
            time.sleep(1.1)
print(f"TOTAL coin +{total_coin} (~{total_coin/80:.1f} 分钟), stages={len(done)}")
