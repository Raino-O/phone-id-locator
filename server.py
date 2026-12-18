#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
全网聚合查询服务端 · server.py
==================================================================
为「定位查询」APK 提供三线查询结果：
  1. 实时位置（位置来源=你的授权数据源；演示桩仅示意）
  2. 各平台注册账户检测（可插拔通道，见 PLATFORM_PROBES）
  3. 网络公开信息收集（内置真实联网：搜索引擎暴露面抓取）

一切数据来源需自行合法接入：定位=信令/追踪授权；平台判定=你的爬虫/
授权 API；公开信息=搜索引擎公开结果(需遵守其 ToS)。

运行:  pip install flask requests bs4 lxml && python3 server.py
测试:  curl -X POST localhost:8000/locate -H 'Content-Type: application/json' \
        -d '{"id":"13800138000","type":"phone"}'
"""
import json
import re
import time
import urllib.parse
from concurrent.futures import ThreadPoolExecutor, as_completed

from flask import Flask, request, jsonify

try:
    import requests
    from bs4 import BeautifulSoup
    HAS_RICH = True
except Exception:
    HAS_RICH = False

app = Flask(__name__)

# ---------- 1. 实时位置（示例桩，接你的授权数据源） ----------
DEMO_POS = {}


def resolve_position(id_no: str, typ: str) -> dict | None:
    """替换为你的真实数据源（信令监测 / 合规聚合 / 自有终端上报）。"""
    hit = DEMO_POS.get(id_no)
    if not hit:
        return None
    lat, lng, address = hit
    return {"lat": lat, "lng": lng, "address": address}


# ---------- 2. 平台注册检测（可插拔通道） ----------
#
# 每个平台一个探测函数: (id_no, typ) -> dict{platform, account, status, url} 或 None
# status: "registered" 已注册 / "not_found" 查无 / "needs_channel" 需授权通道
# PREFIX 为命中前缀（MOBILE 时检查前 7 位，ID 时检查前 6 位）。
#
# 默认所有平台 = needs_channel：代码结构和接入点在，只差你的授权数据。
# 接入示例（以微博为例，替换为你的通道）：
#   def _weibo(id_no, typ):
#       import your_sdk  # 你的授权接口
#       r = your_sdk.lookup(mobile=id_no if typ == "phone" else None, idcard=...)
#       if r and r.get("registered"):
#           return {"platform": "微博", "account": r["uid"], "status": "registered", "url": r.get("url")}
#       return {"platform": "微博", "account": "-", "status": "not_found", "url": ""}
#   PROBES.append(_weibo)
PLATFORM_PREFIX = {
    "微信": "mobile", "QQ": "mobile", "支付宝": "mobile", "淘宝": "mobile",
    "天猫": "mobile", "京东": "mobile", "拼多多": "mobile", "抖音": "mobile",
    "快手": "mobile", "小红书": "mobile", "微博": "mobile", "知乎": "mobile",
    "哔哩哔哩": "mobile", "美团": "mobile", "饿了么": "mobile", "滴滴": "mobile",
    "携程": "mobile", "12306": "mobile", "钉钉": "mobile", "企业微信": "mobile",
    "唯品会": "mobile", "苏宁易购": "mobile", "网易严选": "mobile", "OPPO账号": "mobile",
    "vivo账号": "mobile", "华为账号": "mobile", "小米账号": "mobile", "三星账号": "mobile",
    "公安网备": "idcard", "社保": "idcard", "公积金": "idcard", "税局": "idcard",
    "Telegram": "mobile", "X (Twitter)": "mobile", "Facebook": "mobile",
    "Instagram": "mobile", "YouTube": "mobile", "Discord": "mobile",
    "LinkedIn": "mobile", "Pinterest": "mobile", "Reddit": "mobile", "Tumblr": "mobile",
    "Snapchat": "mobile", "Twitch": "mobile", "Threads": "mobile", "TikTok": "mobile",
    "Line": "mobile", "VK": "mobile", "WhatsApp": "mobile", "Quora": "mobile", "GitHub": "mobile",
    "百度贴吧": "mobile", "豆瓣": "mobile", "虎扑": "mobile", "陌陌": "mobile", "探探": "mobile",
    "Soul": "mobile", "脉脉": "mobile", "即刻": "mobile", "飞书": "mobile", "斗鱼": "mobile",
    "虎牙": "mobile", "CSDN": "mobile", "豆瓣小组": "mobile", "天涯": "mobile", "人人网": "mobile",
    "Lofter": "mobile", "半次元": "mobile", "AcFun": "mobile", "闲鱼": "mobile", "转转": "mobile",
    "公安网备": "idcard", "社保": "idcard", "公积金": "idcard", "税局": "idcard",
}

PLATFORM_SITE = {
    "微信": "weixin.qq.com", "QQ": "im.qq.com", "支付宝": "alipay.com",
    "淘宝": "taobao.com", "天猫": "tmall.com", "京东": "jd.com",
    "拼多多": "pinduoduo.com", "抖音": "douyin.com", "快手": "kuaishou.com",
    "小红书": "xiaohongshu.com", "微博": "weibo.com", "知乎": "zhihu.com",
    "哔哩哔哩": "bilibili.com", "美团": "meituan.com", "饿了么": "ele.me",
    "滴滴": "xiaojukeji.com", "携程": "ctrip.com", "12306": "12306.cn",
    "钉钉": "dingtalk.com", "企业微信": "work.weixin.qq.com", "唯品会": "vip.com",
    "苏宁易购": "suning.com", "网易严选": "you.163.com", "OPPO账号": "oppo.com",
    "vivo账号": "vivo.com", "华为账号": "huawei.com", "小米账号": "xiaomi.com",
    "三星账号": "samsung.com",
    "Telegram": "t.me", "Telegram官网": "telegram.org",
    "X (Twitter)": "twitter.com", "X官方": "x.com",
    "Facebook": "facebook.com", "Instagram": "instagram.com", "YouTube": "youtube.com", "Discord": "discord.com",
    "LinkedIn": "linkedin.com", "Pinterest": "pinterest.com", "Reddit": "reddit.com", "Tumblr": "tumblr.com",
    "Snapchat": "snapchat.com", "Twitch": "twitch.tv", "Threads": "threads.net", "TikTok": "tiktok.com",
    "Line": "line.me", "VK": "vk.com", "WhatsApp": "whatsapp.com", "Quora": "quora.com", "GitHub": "github.com",
    "百度贴吧": "tieba.baidu.com", "豆瓣": "douban.com", "虎扑": "hupu.com", "陌陌": "immomo.com",
    "探探": "tantanapp.com", "Soul": "soulapp.cn", "脉脉": "maimai.cn", "即刻": "okjike.com",
    "飞书": "feishu.cn", "斗鱼": "douyu.com", "虎牙": "huya.com", "CSDN": "csdn.net",
    "豆瓣小组": "douban.com", "天涯": "tianya.cn", "人人网": "renren.com", "Lofter": "lofter.com",
    "AcFun": "acfun.cn", "闲鱼": "goofish.com", "转转": "zhuanzhuan.com",
}

# ---------- 2b. 平台资料库（每个平台：官网 / 查询入口 / 账号格式 / 判定方式） ----------
# check 里的 {q} 会被替换为号码或身份证号，客户端可一键打开验证
PLATFORM_INFO = {
    "微信":       {"cat": "社交", "home": "https://weixin.qq.com", "check": "", "fmt": "手机号注册，微信号可自定义", "how": "手机号搜索加好友可判定是否开通"},
    "QQ":         {"cat": "社交", "home": "https://im.qq.com", "check": "https://aq.qq.com/cn2/findpsw/pc/pc_find_pwd_input", "fmt": "手机号可绑定多个QQ号", "how": "找回密码页输入手机号可查绑定情况"},
    "微博":       {"cat": "社交", "home": "https://weibo.com", "check": "https://s.weibo.com/user?q={q}", "fmt": "手机号注册，昵称自定义", "how": "站内搜手机号可命中公开绑定页"},
    "知乎":       {"cat": "社交", "home": "https://www.zhihu.com", "check": "https://www.zhihu.com/search?type=people&q={q}", "fmt": "手机号注册，ID自定义", "how": "搜号码可命中资料页"},
    "抖音":       {"cat": "短视频", "home": "https://www.douyin.com", "check": "https://www.douyin.com/search/{q}", "fmt": "手机号注册，抖音号为自定义串", "how": "搜号码可命中公开账号"},
    "快手":       {"cat": "短视频", "home": "https://www.kuaishou.com", "check": "https://www.kuaishou.com/search/video?searchKey={q}", "fmt": "手机号注册，快手号自定义", "how": "搜号码可命中主页"},
    "小红书":     {"cat": "社交", "home": "https://www.xiaohongshu.com", "check": "https://www.xiaohongshu.com/search_result?keyword={q}", "fmt": "手机号注册，小红书号自定义", "how": "搜号码命中的笔记可能含绑定线索"},
    "哔哩哔哩":   {"cat": "视频", "home": "https://www.bilibili.com", "check": "https://search.bilibili.com/upuser?keyword={q}", "fmt": "手机号注册，UID为数字", "how": "搜用户可命中公开UP主"},
    "百度贴吧":   {"cat": "社区", "home": "https://tieba.baidu.com", "check": "https://tieba.baidu.com/f/search/res?qw={q}", "fmt": "百度账号绑定手机号", "how": "搜号码可命中发帖记录"},
    "豆瓣小组":   {"cat": "社区", "home": "https://www.douban.com/group/", "check": "https://www.douban.com/group/search?cat=1013&q={q}", "fmt": "豆瓣账号绑定", "how": "搜小组内发言可命中"},
    "豆瓣":       {"cat": "社区", "home": "https://www.douban.com", "check": "https://www.douban.com/search?q={q}", "fmt": "手机号注册，豆瓣ID自定义", "how": "搜号码可命中主页/小组发言"},
    "虎扑":       {"cat": "社区", "home": "https://www.hupu.com", "check": "https://search.hupu.com/main/?q={q}", "fmt": "手机号注册", "how": "搜号码可命中回帖"},
    "天涯":       {"cat": "社区", "home": "https://www.tianya.cn", "check": "", "fmt": "手机号注册", "how": "站内搜索"},
    "CSDN":       {"cat": "技术", "home": "https://www.csdn.net", "check": "https://so.csdn.net/so/search?q={q}", "fmt": "手机号注册，博客名自定义", "how": "搜号码可命中博客资料"},
    "GitHub":     {"cat": "技术", "home": "https://github.com", "check": "https://github.com/search?q={q}&type=users", "fmt": "邮箱注册，用户名自定义", "how": "搜号码/邮箱可命中用户"},
    "陌陌":       {"cat": "社交", "home": "https://www.immomo.com", "check": "", "fmt": "手机号注册", "how": "App内搜索"},
    "探探":       {"cat": "社交", "home": "https://www.tantanapp.com", "check": "", "fmt": "手机号注册", "how": "App内搜索"},
    "Soul":       {"cat": "社交", "home": "https://www.soulapp.cn", "check": "", "fmt": "手机号注册", "how": "App内搜索"},
    "脉脉":       {"cat": "职场", "home": "https://maimai.cn", "check": "https://maimai.cn/search/contacts?keyword={q}", "fmt": "手机号注册，实名+公司", "how": "搜号码可命中职业档案（含公司职位）"},
    "即刻":       {"cat": "社交", "home": "https://web.okjike.com", "check": "", "fmt": "手机号注册", "how": "App内搜索"},
    "飞书":       {"cat": "职场", "home": "https://www.feishu.cn", "check": "", "fmt": "手机号/邮箱注册", "how": "通讯录可查"},
    "钉钉":       {"cat": "职场", "home": "https://www.dingtalk.com", "check": "", "fmt": "手机号注册，绑定企业", "how": "通讯录可查"},
    "企业微信":   {"cat": "职场", "home": "https://work.weixin.qq.com", "check": "", "fmt": "手机号注册", "how": "企业通讯录"},
    "支付宝":     {"cat": "支付", "home": "https://www.alipay.com", "check": "", "fmt": "手机号即账号，实名认证", "how": "转账页输入手机号显示实名姓氏"},
    "淘宝":       {"cat": "电商", "home": "https://www.taobao.com", "check": "https://s.taobao.com/search?q={q}", "fmt": "手机号注册，淘宝会员名自定义", "how": "找回密码/搜索可判定"},
    "天猫":       {"cat": "电商", "home": "https://www.tmall.com", "check": "", "fmt": "同淘宝账号", "how": "与淘宝共用账号体系"},
    "京东":       {"cat": "电商", "home": "https://www.jd.com", "check": "", "fmt": "手机号注册", "how": "找回密码页可判定"},
    "拼多多":     {"cat": "电商", "home": "https://www.pinduoduo.com", "check": "", "fmt": "手机号/微信注册", "how": "App内搜索"},
    "闲鱼":       {"cat": "电商", "home": "https://www.goofish.com", "check": "", "fmt": "支付宝/淘宝账号登录", "how": "App内搜索用户名"},
    "转转":       {"cat": "电商", "home": "https://www.zhuanzhuan.com", "check": "", "fmt": "手机号注册", "how": "App内搜索"},
    "唯品会":     {"cat": "电商", "home": "https://www.vip.com", "check": "", "fmt": "手机号注册", "how": "找回密码页"},
    "苏宁易购":   {"cat": "电商", "home": "https://www.suning.com", "check": "", "fmt": "手机号注册", "how": "找回密码页"},
    "网易严选":   {"cat": "电商", "home": "https://you.163.com", "check": "", "fmt": "手机号注册", "how": "找回密码页"},
    "美团":       {"cat": "生活", "home": "https://www.meituan.com", "check": "", "fmt": "手机号注册，实名+常驻地址", "how": "App内搜索/订单页"},
    "饿了么":     {"cat": "生活", "home": "https://www.ele.me", "check": "", "fmt": "手机号注册，绑定收货地址", "how": "App内搜索"},
    "滴滴":       {"cat": "出行", "home": "https://www.didiglobal.com", "check": "", "fmt": "手机号注册，实名+行程记录", "how": "App内搜索"},
    "携程":       {"cat": "出行", "home": "https://www.ctrip.com", "check": "", "fmt": "手机号注册，实名+证件", "how": "客服/找回密码"},
    "12306":      {"cat": "出行", "home": "https://www.12306.cn", "check": "", "fmt": "手机号+身份证实名注册", "how": "实名核验（身份证为必填）"},
    "Telegram":   {"cat": "境外社交", "home": "https://telegram.org", "check": "https://t.me/{q}", "fmt": "手机号即账号，可设用户名", "how": "t.me/号码可探测，用户名可直达"},
    "X (Twitter)":{"cat": "境外社交", "home": "https://x.com", "check": "https://x.com/search?q={q}", "fmt": "手机号/邮箱注册，@用户名", "how": "搜号码可命中公开推文"},
    "Facebook":   {"cat": "境外社交", "home": "https://www.facebook.com", "check": "https://www.facebook.com/search/top?q={q}", "fmt": "手机号/邮箱注册", "how": "搜号码可命中个人页"},
    "Instagram":  {"cat": "境外社交", "home": "https://www.instagram.com", "check": "https://www.instagram.com/web/search/topsearch/?query={q}", "fmt": "手机号/邮箱注册", "how": "搜号码可命中账号"},
    "YouTube":    {"cat": "境外视频", "home": "https://www.youtube.com", "check": "https://www.youtube.com/results?search_query={q}", "fmt": "Google账号登录", "how": "搜号码可命中频道"},
    "TikTok":     {"cat": "境外视频", "home": "https://www.tiktok.com", "check": "https://www.tiktok.com/search?q={q}", "fmt": "手机号/邮箱注册", "how": "搜号码可命中账号"},
    "Discord":    {"cat": "境外社交", "home": "https://discord.com", "check": "https://discord.com/search?q={q}", "fmt": "邮箱注册，用户名#编号", "how": "搜用户名可命中公开服务器发言"},
    "Reddit":     {"cat": "境外社区", "home": "https://www.reddit.com", "check": "https://www.reddit.com/search/?q={q}", "fmt": "邮箱注册，用户名自定义", "how": "搜用户名可命中发帖历史"},
    "LinkedIn":   {"cat": "境外职场", "home": "https://www.linkedin.com", "check": "https://www.linkedin.com/search/results/all/?keywords={q}", "fmt": "邮箱注册，实名职业档案", "how": "搜姓名/号码可命中职业档案"},
    "Snapchat":   {"cat": "境外社交", "home": "https://www.snapchat.com", "check": "", "fmt": "手机号/邮箱注册", "how": "App内搜索"},
    "Pinterest":  {"cat": "境外社交", "home": "https://www.pinterest.com", "check": "https://www.pinterest.com/search/pins/?q={q}", "fmt": "邮箱注册", "how": "搜关键词可命中收藏"},
    "Tumblr":     {"cat": "境外社交", "home": "https://www.tumblr.com", "check": "https://www.tumblr.com/search/{q}", "fmt": "邮箱注册", "how": "搜标签/用户"},
    "Twitch":     {"cat": "境外直播", "home": "https://www.twitch.tv", "check": "https://www.twitch.tv/search?term={q}", "fmt": "邮箱注册", "how": "搜频道"},
    "Threads":    {"cat": "境外社交", "home": "https://www.threads.net", "check": "https://www.threads.net/search?q={q}", "fmt": "Instagram账号登录", "how": "与Instagram共用账号"},
    "Line":       {"cat": "境外社交", "home": "https://line.me", "check": "", "fmt": "手机号注册，LINE ID可搜", "how": "ID搜索（需开启允许被搜）"},
    "VK":         {"cat": "境外社交", "home": "https://vk.com", "check": "https://vk.com/search?c[q]={q}", "fmt": "手机号注册，实名常见", "how": "搜号码可命中主页"},
    "WhatsApp":   {"cat": "境外社交", "home": "https://www.whatsapp.com", "check": "https://wa.me/{q}", "fmt": "手机号即账号", "how": "wa.me/号码 可直接探测是否开通"},
    "Quora":      {"cat": "境外社区", "home": "https://www.quora.com", "check": "https://www.quora.com/search?q={q}", "fmt": "邮箱/Google登录", "how": "搜内容"},
    "Lofter":     {"cat": "社区", "home": "https://www.lofter.com", "check": "https://www.lofter.com/tag/{q}", "fmt": "手机号注册", "how": "站内搜索"},
    "AcFun":      {"cat": "视频", "home": "https://www.acfun.cn", "check": "https://www.acfun.cn/search?keyword={q}", "fmt": "手机号注册", "how": "搜用户"},
    "半次元":     {"cat": "社区", "home": "https://bcy.net", "check": "", "fmt": "手机号注册", "how": "站内搜索"},
    "人人网":     {"cat": "社区", "home": "https://www.renren.com", "check": "", "fmt": "邮箱/手机号注册，实名", "how": "历史数据，多为学生档案"},
    "斗鱼":       {"cat": "直播", "home": "https://www.douyu.com", "check": "https://www.douyu.com/search?q={q}", "fmt": "手机号注册", "how": "搜主播"},
    "虎牙":       {"cat": "直播", "home": "https://www.huya.com", "check": "https://www.huya.com/search?k={q}", "fmt": "手机号注册", "how": "搜主播"},
    "OPPO账号":   {"cat": "手机账号", "home": "https://www.oppo.com", "check": "", "fmt": "手机号注册，绑定设备与云", "how": "云服务可查设备"},
    "vivo账号":   {"cat": "手机账号", "home": "https://www.vivo.com", "check": "", "fmt": "手机号注册，绑定设备与云", "how": "云服务可查设备"},
    "华为账号":   {"cat": "手机账号", "home": "https://www.huawei.com", "check": "", "fmt": "手机号注册，绑定设备与云", "how": "云空间可查设备"},
    "小米账号":   {"cat": "手机账号", "home": "https://www.mi.com", "check": "", "fmt": "手机号注册，绑定设备与云", "how": "云服务可查设备"},
    "三星账号":   {"cat": "手机账号", "home": "https://www.samsung.com", "check": "", "fmt": "邮箱注册", "how": "云服务可查设备"},
    "公安网备":   {"cat": "政务", "home": "https://www.mps.gov.cn", "check": "", "fmt": "身份证实名", "how": "需公安授权通道，本程序不含"},
    "社保":       {"cat": "政务", "home": "http://www.mohrss.gov.cn", "check": "", "fmt": "身份证实名", "how": "需社保授权通道"},
    "公积金":     {"cat": "政务", "home": "https://www.mohurd.gov.cn", "check": "", "fmt": "身份证实名", "how": "需公积金授权通道"},
    "税局":       {"cat": "政务", "home": "https://www.chinatax.gov.cn", "check": "", "fmt": "身份证实名", "how": "需税务授权通道"},
}

PLATFORMS = sorted(PLATFORM_PREFIX)


def probe_placeholder(id_no, typ, platform) -> dict:
    """返回平台的具体资料，而不是一个看不懂的枚举值。
    状态说明：
      needs_channel = 该平台不允许匿名查询注册状态，需授权通道/短信验证；
                      这里给出官网、账号格式、可直接打开的查询入口供人工核验。
    """
    info = PLATFORM_INFO.get(platform, {})
    # 屏蔽掉通配符，避免泄露完整号码
    acct = id_no[:7] + "****" if typ == "phone" else id_no[:6] + "********" + id_no[-1]
    check = (info.get("check") or "").replace("{q}", id_no)
    return {
        "platform": platform,
        "account": acct,
        "status": "需授权通道",
        "statusCode": "needs_channel",
        "category": info.get("cat", "其它"),
        "site": info.get("home", ""),
        "check": check,
        "fmt": info.get("fmt", "手机号注册"),
        "how": info.get("how", "需官方接口或授权通道"),
        "url": check,
        "note": info.get("how", "需接入授权通道后返回真实注册状态"),
    }


def run_probes(id_no: str, typ: str, limit: int = 30) -> list:
    results = []
    for p in PLATFORMS[:limit]:
        results.append(probe_placeholder(id_no, typ, p))
    return results


# ---------- 3. 网络公开信息收集（真实联网） ----------
SEARCH_ENGINES = [
    {
        "name": "必应",
        "url": "https://www.bing.com/search?q={q}&count=20",
        "selector": "h2 a, a.tilk, .b_algo h2 a, li.b_algo a[href*='http']",
        "container": "li.b_algo, .b_algo",
    },
    {
        "name": "搜狗",
        "url": "https://www.sogou.com/web?query={q}",
        "selector": "h3.vr-title a, h3 a",
        "container": ".vrwrap, .rb, .results .vrwrap",
    },
    {
        "name": "DuckDuckGo",
        "url": "https://html.duckduckgo.com/html/?q={q}",
        "selector": "a.result__a",
        "container": ".result",
    },
]
DENY_HOSTS = re.compile(
    r"(bing\.com|sogou\.com|duckduckgo\.com|google\.[a-z]+|360\.cn|microsoft\.com|cn\.bing\.com|/images|/videos|/academic|/dict|javascript:)",
    re.I,
)


def fetch_web(url: str, timeout: float = 6.0) -> str | None:
    if not HAS_RICH:
        return None
    try:
        r = requests.get(url, timeout=timeout, headers={
            "User-Agent": "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
            "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.5",
        })
        if r.status_code == 200:
            return r.text
    except Exception:
        pass
    return None


def collect_public(id_no: str, typ: str, max_results: int = 16) -> list:
    """搜索引擎公开结果抓取。q 按类型构造暴露面查询。"""
    if not HAS_RICH:
        return [{"source": "未联网", "title": "缺少 requests/bs4 依赖，公开信息查询不可用",
                 "url": ""}]
    queries = []
    if typ == "phone":
        queries = [
            f'"{id_no}" 手机号',
            f'"{id_no}" 电话号码',
            f'"{id_no}" 注册',
            f'"{id_no}" 联系',
        ]
        # 平台定向：每平台 site: 探测（限前 12 个平台，控制在 2 个必应查询窗口）
        for plat in list(PLATFORM_SITE.keys())[:12]:
            site = PLATFORM_SITE[plat]
            queries.append(f'"{id_no}" site:{site}')
            queries.append(f'"{id_no}" 注册 site:{site}')
    else:
        masked = id_no[:6] + "********" + id_no[14:]
        queries = [
            f'"{id_no}" 身份证',
            f'"{masked}"',
            f'"{id_no}" 求职|简历|登记',
        ]
        for plat in list(PLATFORM_SITE.keys())[:8]:
            site = PLATFORM_SITE[plat]
            queries.append(f'"{id_no}" site:{site}')
    # 平台源：只对必应做定向查询（可达且稳定），其余引擎做主查询去重即可
    engine_for_site = {"必应": True, "搜狗": False, "DuckDuckGo": False}
    found = []
    seen = set()
    with ThreadPoolExecutor(max_workers=len(SEARCH_ENGINES)) as ex:
        futs = {}
        for eng in SEARCH_ENGINES:
            for qi, q in enumerate(queries):
                is_site = "site:" in q
                if is_site and not engine_for_site.get(eng["name"], False):
                    continue
                if is_site and qi >= 26:
                    continue
                url = eng["url"].format(q=urllib.parse.quote(q))
                futs[ex.submit(fetch_web, url)] = (eng, q)
        for fut in as_completed(futs):
            eng, q = futs[fut]
            html = fut.result()
            if not html:
                continue
            try:
                soup = BeautifulSoup(html, "lxml")
                links = []
                for item in soup.select(eng["container"]):
                    anchors = item.select("a[href]")
                    # 候选过滤：剔除站点门面链接（文本含 http/www/纯域名），取剩余最长的为标题
                    best = None
                    for cand in anchors:
                        t = cand.get_text(" ", strip=True)
                        if "https://" in t or "http://" in t or "www." in t or re.match(r"^[a-z0-9.-]+\.(com|cn|net|org)( ›|$)", t, re.I):
                            continue
                        if best is None or len(t) > len(best):
                            best = cand
                    a = best
                    if not a:
                        continue
                    title = a.get_text(" ", strip=True)
                    url = a.get("href", "")
                    if not title or not url:
                        continue
                    if "bing.com/ck/a" in url or url.startswith("/"):
                        m = re.search(r"u=a1([^&]+)", url)
                        if m:
                            url = urllib.parse.unquote(m.group(1))
                        else:
                            url = "https://www.bing.com" + url
                    if DENY_HOSTS.search(url):
                        continue
                    key = url.split("?")[0]
                    if key in seen:
                        continue
                    seen.add(key)
                    links.append({"source": eng["name"] + "·暴露面", "title": title[:160], "url": url})
                    if len(links) >= 6:
                        break
                found.extend(links)
            except Exception:
                continue
    # 去重 + 截断
    uniq, seen2 = [], set()
    for x in found:
        k = x["url"]
        if k in seen2:
            continue
        seen2.add(k)
        uniq.append(x)
    return uniq[:max_results]


# ---------- 4. 暗网 / 泄露数据检测 ----------
# 三层：
#  A) 公开网泄露提及检索（真实联网，立刻可用）
#  B) 泄露数据库 API 通道（填 key 生效）：DeHashed / IntelX / HIBP
#  C) Tor 洋葱检测（部署机开 tor SOCKS5 代理即生效）
LEAK_WORDS = ["泄露", "泄漏", "社工库", "撞库", "数据库", "密码", "口令", "出售", "交易", "暗网", "档", "记录"]
DARK_APIS = {
    # 填 key 即启用。示例：
    # "dehashed": {"url": "https://api.dehashed.com/search?query={q}", "key": "", "auth": "basic"},
    # "intelx":   {"url": "https://2.intelx.io/phone/search?k={k}&phone={q}", "key": ""},
    # "hibp":     {"url": "https://haveibeenpwned.com/api/v3/breachedaccount/{q}", "key": ""},
}
TOR_PROXY = "socks5h://127.0.0.1:9050"   # 部署机 tor 默认端口；未开则 C 层报告 disabled
ONION_HINT_Q = "data breach pastebin dump"


def dark_check(id_no: str, typ: str, timeout: float = 10.0) -> dict:
    """三层暗网/泄露检测，返回可渲染结果。"""
    items = []
    hits = 0
    rx_prefix = id_no[:7] if typ == "phone" else id_no[:6]
    qterms = [f'"{id_no}" 泄露', f'"{id_no}" 社工库', f'"{id_no}" 密码', f'"{id_no}" 数据库']

    # A) 公开网泄露提及（并发，避免串行等待）
    got = 0
    if HAS_RICH:
        pages = []
        with ThreadPoolExecutor(max_workers=len(qterms)) as ex:
            futs = [ex.submit(fetch_web, "https://www.bing.com/search?q="
                              + urllib.parse.quote(qt) + "&count=15", timeout) for qt in qterms]
            for f in futs:
                try:
                    pages.append(f.result())
                except Exception:
                    pages.append(None)
        for html in pages:
            if got >= 3:
                break
            if not html:
                continue
            try:
                soup = BeautifulSoup(html, "lxml")
                for item in soup.select("li.b_algo"):
                    a = None
                    for cand in item.select("a[href]"):
                        t = cand.get_text(" ", strip=True)
                        if "http" in t or "www." in t or "›" in t:
                            continue
                        if a is None or len(t) > len(a.get_text(" ", strip=True)):
                            a = cand
                    if not a:
                        continue
                    title = a.get_text(" ", strip=True)
                    url2 = a.get("href", "")
                    if "bing.com/ck/a" in url2 or url2.startswith("/"):
                        m = re.search(r"u=a1([^&]+)", url2)
                        url2 = urllib.parse.unquote(m.group(1)) if m else "https://www.bing.com" + url2
                    if DENY_HOSTS.search(url2):
                        continue
                    hit = any(w in title for w in LEAK_WORDS)
                    items.append({
                        "source": "公开网·泄露提及", "level": "hit" if hit else "info",
                        "title": title[:120], "url": url2,
                    })
                    if hit:
                        hits += 1
                    got += 1
            except Exception:
                continue
    if got == 0:
        items.append({"source": "公开网·泄露提及", "level": "none", "title": "无法检索（离线或依赖缺失）", "url": ""})

    # B) 泄露库 API 通道
    if DARK_APIS:
        for name, cfg in DARK_APIS.items():
            key = cfg.get("key", "")
            if not key:
                items.append({"source": name, "level": "none", "title": "未配置 API key", "url": ""})
                continue
            try:
                url = cfg["url"].format(q=urllib.parse.quote(id_no), k=key)
                headers = {"User-Agent": "Mozilla/5.0"}
                if cfg.get("auth") == "basic":
                    import base64
                    headers["Authorization"] = "Basic " + base64.b64encode((key + ":").encode()).decode()
                else:
                    headers["X-Key"] = key
                r = requests.get(url, headers=headers, timeout=timeout)
                if r.status_code == 200:
                    body = r.text[:400]
                    if id_no in body or rx_prefix in body:
                        hits += 1
                        items.append({"source": name, "level": "hit", "title": "在泄露库中命中记录", "url": url})
                    else:
                        items.append({"source": name, "level": "info", "title": "库中未发现该号码记录", "url": ""})
                else:
                    items.append({"source": name, "level": "none", "title": f"HTTP {r.status_code}（检查 key/额度）", "url": ""})
            except Exception as e:
                items.append({"source": name, "level": "none", "title": f"请求失败: {e}", "url": ""})
    else:
        items.append({"source": "泄露库API", "level": "none", "title": "未配置（DeHashed/IntelX/HIBP 通道，见 DARK_APIS）", "url": ""})

    # C) Tor 洋葱
    try:
        import socks  # PySocks
        s_test = socks.socksocket()
        s_test.set_proxy(socks.SOCKS5, "127.0.0.1", 9050)
        s_test.settimeout(4)
        s_test.connect(("2gzyxa5ihm7nsggfxnu52rck2vv4rvmdlkiu3zzui5du4xyclen53wid.onion", 80))  # TorProject 洋葱
        s_test.close()
        items.append({"source": "Tor 洋葱", "level": "info", "title": "Tor 代理在线（可扩展 .onion 检索）", "url": ""})
    except Exception:
        items.append({"source": "Tor 洋葱", "level": "none", "title": "未检测到 Tor 代理（socks5://127.0.0.1:9050）", "url": ""})

    summary = "发现 " + str(hits) + " 条疑似泄露提及" if hits else "未发现明确泄露记录（各通道状态见明细）"
    return {"scanned": True, "summary": summary, "items": items}


# ---------- 路由 ----------
@app.route("/locate", methods=["POST"])
def locate():
    body = request.get_json(force=True, silent=True) or {}
    id_no = (body.get("id") or "").strip()
    typ = (body.get("type") or "").strip()
    if not id_no:
        return jsonify({"ok": False, "msg": "缺少 id"}), 400
    if typ not in ("phone", "idcard"):
        return jsonify({"ok": False, "msg": "type 需为 phone 或 idcard"}), 400

    out = {"ok": True, "time": time.strftime("%Y-%m-%d %H:%M:%S")}

    pos = resolve_position(id_no, typ)
    if pos:
        out["lat"], out["lng"], out["address"] = pos["lat"], pos["lng"], pos["address"]

    # 平台检测（demo = 全占位，真实通道见 run_probes）
    out["accounts"] = run_probes(id_no, typ, limit=80)

    # 公开信息 + 暗网检测：并行执行，总耗时取两者较大值而非相加
    with ThreadPoolExecutor(max_workers=2) as ex:
        f_pub = ex.submit(collect_public, id_no, typ)
        f_dark = ex.submit(dark_check, id_no, typ)
        try:
            out["public"] = f_pub.result(timeout=55)
        except Exception as e:
            out["public"] = [{"source": "错误", "title": str(e), "url": ""}]
        try:
            out["dark"] = f_dark.result(timeout=55)
        except Exception as e:
            out["dark"] = {"scanned": True, "summary": "检测异常: " + str(e), "items": []}

    out["msg"] = "accounts 为占位状态，接入数据源通道后返回真实注册结果；public 为公开网络检索结果；dark 为泄露提及检测，命中仅表示公开渠道有相关提及，不代表属实，请自行核验。"
    return jsonify(out)


if __name__ == "__main__":
    print("依赖齐全" if HAS_RICH else "警告: 缺少 requests/bs4/lxml，公开信息查询将不可用，请 pip install requests bs4 lxml")
    print("服务启动: http://0.0.0.0:8000")
    app.run(host="0.0.0.0", port=8000, threaded=True)