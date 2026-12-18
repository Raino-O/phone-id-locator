#!/bin/bash
# 聚合服务 · 一键启动（在手机 proot Ubuntu 里运行）
# 用法: bash /sdcard/Download/DSH-Go/out/定位查询APK/start-server.sh
set -u
DIR="$(cd "$(dirname "$0")" && pwd)"
PORT=8000
LOG=/tmp/locator-server.log

echo "[1/3] 检查依赖…"
python3 -c "import flask, requests, bs4, lxml" 2>/dev/null || {
  echo "  安装依赖（需联网）…"
  pip install -q flask requests bs4 lxml
}

echo "[2/3] 关闭旧实例…"
pkill -f "locator-server.py" 2>/dev/null
pkill -f "out/server/server.py" 2>/dev/null
sleep 1

echo "[3/3] 启动服务…"
cp "$DIR/server.py" /tmp/locator-server.py
cd /tmp
setsid nohup python3 /tmp/locator-server.py > "$LOG" 2>&1 < /dev/null &
sleep 3

if curl -s --max-time 8 -X POST "http://127.0.0.1:$PORT/locate" \
     -H "Content-Type: application/json" \
     -d '{"id":"13800138000","type":"phone"}' -o /tmp/locator-selftest.json 2>/dev/null; then
  python3 - <<'PY'
import json
try:
    d = json.load(open('/tmp/locator-selftest.json'))
    print("  自检通过: accounts=%d public=%d dark=%d" % (
        len(d.get('accounts', [])), len(d.get('public', [])),
        len(d.get('dark', {}).get('items', []))))
except Exception:
    print("  自检: 响应无法解析")
PY
  echo
  echo "服务已就绪，APK 里填:"
  echo "  http://127.0.0.1:$PORT/locate"
  echo
  echo "同一 Wi-Fi 下其他设备可用: http://<手机IP>:$PORT/locate"
  echo "日志: $LOG    停止: pkill -f locator-server.py"
else
  echo "启动失败，看日志: $LOG"
  tail -20 "$LOG"
fi
