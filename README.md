# 定位查询 APK（com.locator.app）v2.0 · 全网关联查询版

## 功能
- 输入 **11 位手机号** → 离线解析号段归属：省 / 市 / 运营商 / 邮编 / 区号
- 输入 **18 位身份证号** → 离线解析：户籍地（省市区，含历史区划）/ 出生日期 / 性别 / 年龄 / 校验码校验
- 上方填写**在线聚合接口地址**后，把号码 POST 到你的服务器，返回四类结果：
  1. **实时位置**（经纬度/地址，需你自己接合法数据源）
  2. **平台注册账户**（71 个国内外主流平台检测：微信/QQ/支付宝/淘宝/京东/拼多多/抖音/快手/小红书/微博/知乎/B站/美团/饿了么/滴滴/钉钉/Telegram/X/Facebook/Instagram/YouTube/LinkedIn/Reddit/TikTok/百度贴吧/豆瓣/虎扑/陌陌/GitHub…）
  3. **网络公开信息**（搜索引擎暴露面检索：官方公告、媒体报道、个人页面、论坛提及等）
  4. **暗网/泄露检测**（三层：公开网泄露提及检索 · 泄露库 API 通道槽 DeHashed/IntelX/HIBP · Tor 洋葱检测）

## 数据范围（离线，不联网）
- `assets/phone.dat`：手机号段库（4.6MB，UTF-8，`省|市|邮编|区号`+运营商）
- `assets/area.json`：行政区划码表（4695 条，GB2260 历史区划 + 现代区划合并）

## 准确度边界（重要）
- 号段归属 = **号码注册地省/市**，不是持有人当前位置。
- 身份证户籍地 = 签发时户籍，不是当前居住地。
- 实时位置必须由在线接口提供（移动信令、App 上报、运营商数据等，需合法授权）。
- 平台"注册状态"默认返回 `needs_channel`（占位）：要真实结果，需在各平台探测函数里接入你自己的授权通道/API。
- 公开信息与泄露检测 = 搜索引擎公网检索结果，**存在误报**，仅作线索，须自行核验。

## 在线接口协议
客户端 POST JSON:
```json
{"id": "手机号或身份证号", "type": "phone|idcard"}
```
服务端返回（完整字段）:
```json
{
  "ok": true,
  "lat": 31.2304, "lng": 121.4737, "address": "上海市黄浦区",
  "time": "2026-12-18 08:20",
  "accounts": [{"platform": "微信", "account": "1380013", "status": "needs_channel", "url": ""}],
  "public": [{"source": "必应·暴露面", "title": "…", "url": "https://…"}],
  "dark": {"scanned": true, "summary": "…", "items": [{"source": "…", "level": "hit|info|none", "title": "…", "url": ""}]},
  "msg": "说明"
}
```
服务端：`server.py`（Flask，内置真实联网的公开信息/泄露检索，平台探测为可插拔通道，双击即跑）：
```
pip install flask requests bs4 lxml   # 依赖
python3 server.py                     # 服务 0.0.0.0:8000
```

## 构建方式（在 arm64/任意机器重复构建）
```
aapt package -f -m -J gen -M AndroidManifest.xml -S res -I android.jar -A assets -F build/resources.apk
javac -source 8 -target 8 -cp android.jar -d classes $(find gen src -name "*.java")
d8 --release --min-api 21 --lib android.jar --output dex $(find classes -name "*.class")
cp build/resources.apk build/unsigned.apk && cd dex && zip -q ../build/unsigned.apk classes.dex && cd ..
zipalign -f 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks ks/locator.keystore --ks-key-alias locator --ks-pass pass:locator123 --key-pass pass:locator123 --out build/locator.apk build/aligned.apk
```





## v2.3（免责声明弹窗版）
- **启动即弹出「使用须知」对话框**：不可取消（setCancelable(false)）
- **点「确认」** → 同意，进入软件正常使用（所有功能可用）
- **点「不同意」** → 立即 `finish()` 关闭整个软件
- 同意状态不再需要长按复选框，首次启动即强制确认

## v2.3 新功能
- **结果页重构**：原来一个大段落的纯文本，改为按卡片分区（实时位置 / 平台账户按类别分组 / 网络公开信息 / 暗网泄露），每个条目可点击打开原链接
- **平台资料库（71 平台全覆盖）**：每条给出类别、账号格式、判定方式、官方查询入口与官网；状态中文显示「需授权通道」
- **复制结果**：工具栏「复制结果」，整份结果入剪贴板
- **导出文件**：「导出文件」弹系统文件选择器，保存为 `.txt`（无需存储权限）
- **身份证模糊查询**：`110105********002X`、`11010519491231****`、地区码前缀 `421022` / `4210` / `42`、17 位自动补校验位、15 位老证自动升级
- **免责声明与同意门控**：结果区「使用须知」卡 + 长按复选框；未同意时联网查询会被阻断，纯离线解析可用

## 模糊查询用例
| 输入 | 推断 |
|---|---|
| 110105********002X | 地区 110105 北京市朝阳区、性别 女 |
| 11010519491231**** | 地区 110105、出生 1949-12-31（76 岁） |
| 421022******** | 地区 421022 湖北省荆州市公安县 |
| 4210 | 11 个行政区划候选 |
| 42 | 138 个行政区划候选（截断 40） |
| 110105491231002 | 15 位升 18 位（+ 校验位 X） |
| 11010519491231002 | 17 位补校验位，完整号 11010519491231002X |

边界：模糊查询只推断编码规则内的信息（区划/出生/性别），无法反推完整号或具体个人；
同地区同生日的号码有大量重复可能。

## 聚合服务地址（v2.2 已内置默认值）
APK 里「聚合服务地址」默认已填好，不用手输：

```
http://127.0.0.1:8000/locate
```

- 服务端和 APK 跑在**同一部手机**上，所以用回环地址即可，无需局域网 IP
- 该地址是完整接口地址，客户端**不会**再自动补 `/locate`，换地址时要写全路径
- 服务端绑定 `0.0.0.0:8000`，同一 Wi-Fi 下其他设备可改用 `http://<手机IP>:8000/locate`
- 清空该输入框 = 纯离线模式（仅号段归属 / 身份证解析，不联网）

启动服务（手机重启后需要再跑一次）：
```
bash /sdcard/Download/DSH-Go/out/定位查询APK/start-server.sh
```

停止服务：`pkill -f locator-server.py`

## 查询超时（v2.2 已修复）
- 聚合查询要并发抓取多个搜索引擎与暗网通道，实测耗时 **20-30 秒**
- 旧版读超时 25 秒会误报 timeout；现已提高到 **90 秒**（连接超时 15 秒）
- 服务端同步做了并发优化：公开信息与暗网检测并行执行，暗网内部 4 次检索也并发，耗时从 30-40 秒降到 22 秒左右

## 兼容性修复（v2.1，重要）
小米/MIUI 等新系统报「该安装包与您的系统不兼容」，原因是打包结构不符合新版安装器校验。已修：
- `AndroidManifest.xml`、`resources.arsc`、`classes.dex` 三个关键条目改为 **STORED（不压缩）** 存储 —— 旧版是 Deflate 压缩，Android 11+ 及 MIUI 会判定不兼容
- `minSdkVersion` 21 → **16**（兼容 Android 4.1 及以上全部机型）
- `targetSdkVersion` 34 → **30**（避开 Android 12+ 安装期严格校验，同时保留 `android:exported` 声明）
- 显式声明 `supports-screens`（small/normal/large/xlarge + anyDensity），避免被判定屏幕不兼容
- 增加 `android:usesCleartextTraffic="true"`，否则 targetSdk≥28 默认禁止 http:// 接口，连不上自建服务器
- lambda 已 desugar 为合成方法，dex 内无 invoke-custom 指令（低版本系统可运行）

构建时关键一步（不要用 `zip` 直接塞 dex，会重新压缩）：
```
python3 - <<'PY'
import zipfile, os
STORED = {"AndroidManifest.xml", "resources.arsc", "classes.dex"}
zin = zipfile.ZipFile("base.apk"); zout = zipfile.ZipFile("unsigned.apk","w",zipfile.ZIP_DEFLATED,compresslevel=9)
for i in zin.infolist():
    if i.filename == "classes.dex": continue
    zout.writestr(i, zin.read(i.filename),
        compress_type=zipfile.ZIP_STORED if i.filename in STORED else zipfile.ZIP_DEFLATED)
zout.writestr("classes.dex", open("classes.dex","rb").read(), compress_type=zipfile.ZIP_STORED)
PY
zipalign -f -p 4 unsigned.apk aligned.apk
apksigner sign --ks ks/locator.keystore --ks-key-alias locator --ks-pass pass:locator123 --key-pass pass:locator123 --out 定位查询.apk aligned.apk
```

## 安装
- `adb install 定位查询.apk` 或传到手机点击安装，首次允许"安装未知来源应用"
- 签名：自签名 RSA2048（SHA256withRSA，v1+v2+v3）

## 源码
`src/com/locator/app/`：MainActivity（dsh-go 风格暗色 UI+查询）、PhoneDat（号段解析）、IdCard（身份证解析）、MiniJson（零依赖 JSON）