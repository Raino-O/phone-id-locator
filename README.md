# 定位查询 APK · 全网关联查询工具

一个 Android 应用：输入手机号或身份证号，离线解析号段归属 / 户籍地，并可配合自建聚合服务查询各平台注册账户、网络公开信息与暗网泄露线索。dsh-go 深色 UI 风格。

> 当前版本：v2.3（UI 优化 + 免责声明弹窗版）
> 包名：`com.locator.app` · 签名：自签名 RSA2048（v1+v2+v3）

---

## 目录

- [功能总览](#功能总览)
- [截图](#截图)
- [快速开始](#快速开始)
- [功能详解](#功能详解)
- [在线接口协议](#在线接口协议)
- [项目结构](#项目结构)
- [从源码构建](#从源码构建)
- [准确度与能力边界](#准确度与能力边界)
- [兼容性修复记录](#兼容性修复记录)
- [许可](#许可)

---

## 功能总览

| 功能 | 说明 | 是否联网 |
|------|------|----------|
| 手机号段解析 | 输入 11 位手机号 → 省份 / 城市 / 运营商 / 邮编 / 区号 | 离线 |
| 身份证解析 | 输入 18 位身份证 → 户籍地 / 出生 / 性别 / 年龄 / GB11643 校验 | 离线 |
| 身份证模糊查询 | 通配符、地区码前缀、17 位补校验位、15 位升 18 位 | 离线 |
| 全网关联查询 | 71 个国内外平台账户探测 + 网络公开信息 + 暗网泄露检测 | 需自建服务 |
| 结果展示 | 按类别分卡，彩色状态芯片，条目可点击打开原链接 | — |
| 复制 / 导出 | 一键复制全部结果、导出为 .txt | — |
| 免责声明 | 启动强制弹出，确认才能用，不同意关闭软件 | — |

---

## 截图

> 应用截图（可在此处放入 `screenshots/` 目录下的图片）：
>
> - `screenshots/home.png` —— 主界面：输入框、查询按钮、使用说明
> - `screenshots/result.png` —— 查询结果：分卡展示的 71 平台账户
> - `screenshots/disclaimer.png` —— 启动时的免责声明弹窗
> - `screenshots/fuzzy.png` —— 身份证模糊查询结果

Markdown 引用示例：

```markdown
![主界面](screenshots/home.png)
![查询结果](screenshots/result.png)
```

---

## 快速开始

### 1. 安装 APK

把 `定位查询.apk` 传到手机，点击安装（首次需允许「安装未知来源应用」）。
同签名覆盖安装不会丢失数据。

### 2. 启动与免责声明

首次打开会弹出「使用须知」对话框：

- 点 **「确认」** → 同意并进入软件
- 点 **「不同意」** → 立即关闭软件

### 3. 离线查询（无需服务）

- 手机号：在输入框输入 `13800138000`，点「全网查询」→ 显示号段归属
- 身份证：输入 `11010519491231002X` → 显示户籍地、出生、性别、年龄
- 模糊查询：输入 `110105********002X` 或 `421022` → 显示推断结果与候选地区

### 4. 联网查询（需自建服务）

在手机上启动聚合服务：

```bash
bash /sdcard/Download/DSH-Go/out/定位查询APK/start-server.sh
```

APK 里「聚合服务地址」默认已填 `http://127.0.0.1:8000/locate`，无需手输。
清空该输入框即为纯离线模式。

> 联网查询耗时约 20–30 秒（并发抓取多源），请耐心等待。

---

## 功能详解

### 手机号段解析（离线）

- 数据源：`assets/phone.dat`（4.6MB 二进制号段库，二分查找）
- 返回：省份、城市、运营商、邮编、区号
- 注意：号段归属 = 号码注册地，不等于持有人当前位置

### 身份证解析（离线）

- 数据源：`assets/area.json`（4695 条行政区划码，GB2260 历史 + 现代区划合并）
- 返回：户籍地（省/市/区）、出生日期、性别、年龄
- 校验：GB11643-1999 第 18 位校验码算法

### 身份证模糊查询（离线）

支持这些输入形式：

| 输入 | 说明 | 推断结果示例 |
|------|------|--------------|
| `110105********002X` | 通配符 | 地区 110105 北京市朝阳区、性别 女 |
| `11010519491231****` | 部分日期 + 通配 | 地区、出生 1949-12-31（76 岁） |
| `421022` | 地区码前缀 | 湖北省荆州市公安县 |
| `4210` | 短前缀 | 11 个行政区划候选 |
| `42` | 省级前缀 | 138 个候选（列表截断前 40） |
| `110105491231002` | 15 位老证 | 自动升 18 位 + 校验位 X |
| `11010519491231002` | 17 位缺校验位 | 补全为 `...002X` |

边界：只推断编码规则内的信息（区划、出生、性别），无法反推完整号码或具体个人；同地区同生日的号码有大量重复可能。

### 全网关联查询（需自建服务）

服务端 `server.py`（Flask）提供四类结果：

1. **平台账户**：71 个国内外主流平台（微信 / QQ / 支付宝 / 淘宝 / 京东 / 拼多多 / 抖音 / 快手 / 小红书 / 微博 / 知乎 / B站 / 美团 / 饿了么 / 滴滴 / 钉钉 / Telegram / X / Facebook / Instagram / YouTube / LinkedIn / Reddit / TikTok / GitHub …）
   - 默认状态「需授权通道」：平台不允许匿名查询注册状态
   - 每条给出：分类、账号格式、判定方式、官网、可直接打开的查询入口
2. **网络公开信息**：搜索引擎暴露面检索，可能误报，点条目打开原文核验
3. **暗网 / 泄露检测**：公开网泄露提及检索 + 泄露库 API 通道槽（DeHashed / IntelX / HIBP）+ Tor 检测
4. **实时位置**（可选）：需接入你自己的合法数据源

### 结果展示

- 按类别分卡（实时位置 / 平台账户 18 类 / 网络公开信息 / 暗网泄露 / 说明）
- 每个分类用不同强调色（dsh-go 配色）
- 平台行带状态芯片：需授权=红、已注册=绿、其它=青
- 条目可点击打开原链接（高德地图、平台搜索页等）
- 一键「复制结果」/「导出文件」

---

## 在线接口协议

客户端 POST JSON：

```json
{"id": "13800138000", "type": "phone"}
```

`type` 取值为 `phone` 或 `idcard`。

服务端返回：

```json
{
  "ok": true,
  "lat": 31.2304,
  "lng": 121.4737,
  "address": "上海市黄浦区",
  "time": "2026-12-18 08:20",
  "accounts": [
    {
      "platform": "抖音",
      "account": "1380013****",
      "status": "需授权通道",
      "statusCode": "needs_channel",
      "category": "短视频",
      "site": "https://www.douyin.com",
      "check": "https://www.douyin.com/search/13800138000",
      "fmt": "手机号注册，抖音号为自定义串",
      "how": "搜号码可命中公开账号",
      "url": ""
    }
  ],
  "public": [
    {"source": "必应·暴露面", "title": "…", "url": "https://…"}
  ],
  "dark": {
    "scanned": true,
    "summary": "…",
    "items": [
      {"source": "…", "level": "hit|info|none", "title": "…", "url": ""}
    ]
  },
  "msg": "说明"
}
```

启动服务端：

```bash
pip install flask requests bs4 lxml
python3 server.py          # 监听 0.0.0.0:8000
```

服务端绑定 `0.0.0.0:8000`，同一 Wi-Fi 下其他设备可改用：
`http://<手机IP>:8000/locate`

---

## 项目结构

```
.
├── 定位查询.apk                 # v2.3 UI 优化版（可直接安装）
├── 定位查询-v2.0-旧版备份.apk    # 旧版备份
├── AndroidManifest.xml          # 应用清单
├── README.md                    # 本文档
├── server.py                    # 聚合服务端（Flask，含 71 平台资料库）
├── start-server.sh              # 手机端服务启动脚本
├── assets/                      # （构建时用）离线数据
│   ├── phone.dat                # 号段库 4.6MB
│   └── area.json                # 行政区划码 4695 条
├── res/drawable/                # 桌面图标（多尺寸）
├── src/com/locator/app/
│   ├── MainActivity.java        # 主界面 + 查询逻辑 + 结果渲染
│   ├── PhoneDat.java            # 号段二分查找
│   ├── IdCard.java              # 身份证解析 + GB11643 校验
│   ├── FuzzyId.java             # 身份证模糊查询引擎
│   ├── MiniJson.java            # 零依赖 JSON 解析/构造
│   ├── SelfTest.java            # 自测
│   └── SelfTest2.java           # 自测
├── gen/com/locator/app/R.java   # 自动生成的资源索引
└── ks/locator.keystore          # 签名密钥库（注意保管）
```

---

## 从源码构建

需要：JDK 17、Android SDK build-tools（aapt / d8 / zipalign / apksigner）、android.jar。

```bash
# 1. 资源打包
aapt package -f -m -J gen -M AndroidManifest.xml -S res \
  -I android.jar -A assets -F build/resources.apk

# 2. 编译 Java
javac -source 8 -target 8 -cp android.jar -d classes \
  $(find gen src -name "*.java")

# 3. 生成 dex
d8 --release --min-api 16 --lib android.jar \
  --output dex $(find classes -name "*.class")

# 4. 组包（关键：manifest/arsc/dex 必须 ZIP_STORED）
python3 - <<'PY'
import zipfile, os
STORED = {"AndroidManifest.xml", "resources.arsc", "classes.dex"}
zout = zipfile.ZipFile("unsigned.apk", "w", zipfile.ZIP_DEFLATED, compresslevel=9)
for i in zipfile.ZipFile("resources.apk").infolist():
    if i.filename == "classes.dex": continue
    zout.writestr(i, i.filename,
        compress_type=zipfile.ZIP_STORED if i.filename in STORED else zipfile.ZIP_DEFLATED)
zout.writestr("classes.dex", open("dex/classes.dex","rb").read(),
              compress_type=zipfile.ZIP_STORED)
zout.close()
PY

# 5. 对齐 + 签名
zipalign -f -p 4 unsigned.apk aligned.apk
apksigner sign --ks ks/locator.keystore --ks-key-alias locator \
  --ks-pass pass:locator123 --key-pass pass:locator123 \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out 定位查询.apk aligned.apk
```

> 关键点：`AndroidManifest.xml`、`resources.arsc`、`classes.dex` 三个条目必须 **STORED（不压缩）**，否则 MIUI / Android 11+ 会报「安装包与系统不兼容」。

---

## 准确度与能力边界

- **号段归属** = 号码注册地省 / 市，不是持有人当前位置
- **身份证户籍地** = 签发时户籍，不是当前居住地
- **实时位置** 必须由在线接口提供（信令 / App 上报 / 运营商数据，需合法授权）
- **平台注册状态** 默认「需授权通道」：平台不允许匿名查询，需官方接口或授权通道；本程序不内置任何公安 / 政府接口，也不绕过任何授权
- **公开信息与泄露检测** 来自搜索引擎公网检索，存在误报与遗漏，仅作线索，须自行核验
- **模糊查询** 只推断编码规则内的信息，无法反推完整号码或具体个人

本程序仅限合法用途（自我核验、本人数据分析）。

---

## 兼容性修复记录

| 问题 | 修复 |
|------|------|
| MIUI / Android 11+ 报「不兼容」 | manifest/arsc/dex 改为 STORED 不压缩 |
| targetSdk 34 安装期严格校验 | 降到 30，保留 `android:exported` 声明 |
| targetSdk≥28 禁止 http 明文 | 加 `android:usesCleartextTraffic="true"` |
| 屏幕不兼容判定 | 显式声明 supports-screens（四种尺寸） |
| 低版本系统 invoke-custom 指令 | lambda desugar 为合成方法 |
| 联网查询超时误报 | 读超时提高到 90 秒，服务端并发优化到 ~22 秒 |

---

## 许可

本项目仅供学习与个人合法使用。使用即表示你已阅读并同意应用内「使用须知」。
