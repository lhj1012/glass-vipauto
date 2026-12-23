#!/usr/bin/env bash
# 给梨VIP助手 本地构建脚本（Linux / proot Ubuntu on Android）
# 依赖：JDK 8+、Android SDK build-tools(34) 的 aapt2/d8/apksigner、android.jar、zipalign(可选)
# 用法：
#   cp signkey.properties.example signkey.properties   # 填 sign_key
#   export ANDROID_JAR=/path/android.jar BUILD_TOOLS=/path/build-tools/34.0.0
#   ./build.sh
set -e
cd "$(dirname "$0")"
: "${ANDROID_JAR:?请设置 ANDROID_JAR 指向 android-34/android.jar}"
: "${BUILD_TOOLS:?请设置 BUILD_TOOLS 指向 build-tools/34.0.0}"
[[ -f signkey.properties ]] || { echo "缺少 signkey.properties"; exit 1; }
# shellcheck disable=SC1091
source signkey.properties
[[ -n "$sign_key" ]] || { echo "sign_key 为空"; exit 1; }

OUT=build; rm -rf "$OUT"; mkdir -p "$OUT/src" "$OUT/classes" "$OUT/dex"
cp -r app/src/com "$OUT/src/"
sed -i "s/__SIGN_KEY__/${sign_key}/" "$OUT/src/com/glacc/vipbot/SignKey.java"

"$BUILD_TOOLS/aapt2" compile --dir app/res -o "$OUT/res.zip"
"$BUILD_TOOLS/aapt2" link -o "$OUT/base.apk" -I "$ANDROID_JAR" \
   --manifest app/AndroidManifest.xml "$OUT/res.zip" --java "$OUT" --auto-add-overlay

javac -source 8 -target 8 -encoding UTF-8 -cp "$ANDROID_JAR" \
   -d "$OUT/classes" -sourcepath "$OUT/src:$OUT" \
   $(find "$OUT/src" -name '*.java') $(find "$OUT" -name 'R.java')
find "$OUT/classes" -name '*.class' > "$OUT/classlist.txt"
"$BUILD_TOOLS/d8" --release --min-api 24 --lib "$ANDROID_JAR" --output "$OUT/dex" $(cat "$OUT/classlist.txt")

python3 - "$OUT" <<'PY'
import zipfile,sys
o=sys.argv[1]
zin=zipfile.ZipFile(o+"/base.apk"); zout=zipfile.ZipFile(o+"/unsigned.apk","w",zipfile.ZIP_DEFLATED)
for it in zin.infolist(): zout.writestr(it, zin.read(it.filename))
zout.write(o+"/dex/classes.dex","classes.dex"); zout.close()
PY

if command -v zipalign >/dev/null 2>&1; then
  zipalign -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
else
  python3 - "$OUT/unsigned.apk" "$OUT/aligned.apk" <<'PY'
# 无 zipalign 时的简易 4 字节对齐（仅给 stored 条目补 extra 字段）
import zipfile,sys,struct
src,dst=sys.argv[1],sys.argv[2]
zi=zipfile.ZipFile(src)
zo=zipfile.ZipFile(dst,"w")
out=bytearray(); central=[]; off=0
for it in zi.infolist():
    name=it.filename.encode(); raw=zi.read(it.filename)
    if it.compress_type == zipfile.ZIP_STORED:
        data=raw
        # 头 30 + name + extra 后数据起点需 4 对齐
        base=off+30+len(name); pad=(-base)%4
        extra=b"\0"*pad; comp=data; crc=it.CRC; csize=len(data); usize=len(data); method=0
    else:
        data=raw; extra=b""; comp=data; crc=it.CRC
        csize=it.compress_size; usize=it.file_size; method=it.compress_type
    lh=struct.pack("<IHHHHHIIIHH",0x04034b50,20,0,method,it.date_time[3],it.date_time[4],
                   it.date_time[5]//2, crc, csize, usize, len(name), len(extra))
    out+=lh+name+extra+comp
    central.append((name,extra,crc,csize,usize,method,off))
    off=len(out)
cd=bytearray(); cd_off=len(out)
for name,extra,crc,csize,usize,method,off in central:
    cd+=struct.pack("<IHHHHHHIIIHHHHHII",0x02014b50,20,20,0,method,0,0,
                    crc,csize,usize,len(name),len(extra),0,0,0,0,off)+name+extra
out+=cd
eocd=struct.pack("<IHHHHIIH",0x06054b50,0,0,len(central),len(central),len(cd),cd_off,0)
open(dst,"wb").write(out+eocd)
PY
fi

[[ -f keystore/release.jks ]] || { echo "缺少 keystore/release.jks（自签名证书）"; exit 1; }
"$BUILD_TOOLS/apksigner" sign --ks keystore/release.jks --ks-key-alias glvipbot \
   --ks-pass pass:"${ks_pass:-android}" --key-pass pass:"${key_pass:-android}" \
   --out "$OUT/GLVipBot.apk" "$OUT/aligned.apk"
ls -l "$OUT/GLVipBot.apk"
