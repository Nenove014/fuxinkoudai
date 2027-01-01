<p align="center">
  <img src="docs/banner.svg" alt="福信口袋 · 校园生活聚合应用" width="100%">
</p>

> **非官方项目**：本项目由学生个人开发与维护，非福建信息职业技术学院官方产品，
> 未获学校授权、委托或背书，与学校及其相关部门无关。
>
> **开发说明**：本项目自 2026-11 起在本地迭代，2026-12 年末首次公开源码；因此提交历史不反映完整开发过程。

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.x-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Jetpack-Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Material-3-1E8E3E?style=flat-square" alt="Material 3">
  <img src="https://img.shields.io/badge/Language-简体中文-4E6EF2?style=flat-square" alt="语言">
  <img src="https://img.shields.io/badge/License-MIT-2EA44F?style=flat-square" alt="MIT">
  <img src="https://img.shields.io/badge/Backend-%E6%97%A0%E6%9C%8D%E5%8A%A1%E5%99%A8-1E8E3E?style=flat-square" alt="无服务器">
</p>

<p align="center"><strong>校园大小事，福信口袋搞定。</strong></p>

<p align="center">
  <img src="docs/screens/course.jpg" width="18%" alt="课程表">
  &nbsp;
  <img src="docs/screens/drawer.jpg" width="18%" alt="抽拉卡片">
  &nbsp;
  <img src="docs/screens/elec.jpg" width="18%" alt="电费">
  &nbsp;
  <img src="docs/screens/washer-top.jpg" width="18%" alt="洗衣机">
  &nbsp;
  <img src="docs/screens/profile-appearance.jpg" width="18%" alt="我的">
</p>

福信口袋是一款面向本校学生的校园生活聚合应用：查看课程表、汇总学习通通知与待办、给课程记笔记，还能查询宿舍电费、使用校园洗衣机（悠洗），并把取件码、无水印解析等高频工具收进同一个入口。

> [!NOTE]
> Android 8.0+ / arm64-v8a，**无服务器**，凭据只存本机。**当前版本不含微信支付功能**，使用前请看[使用须知](#使用须知)。

> 本项目遵循 MIT 协议，详见 [LICENSE](LICENSE)。
> 截图均为真机实拍；为保护隐私，姓名、头像、教师、教室、宿舍、设备与电量等均已替换为示例信息，状态栏已裁掉。

---

### 📋 项目摘要

| 项目 | 说明 |
| --- | --- |
| 类型 | 校园生活聚合客户端（Android 原生，Kotlin + Jetpack Compose） |
| 后端 | **无**。本项目不运营任何服务器，所有请求由设备直连各官方服务域名 |
| 需登录的官方服务 | 智慧教务、学习通、悠洗、完美校园 |
| 凭据存储 | 仅本机加密存储（Android Keystore AES-256-GCM），不上传至任何作者可控端点 |
| 许可证 | 公开部分 MIT；`app/libs/closed.aar` 为二进制分发，不适用 MIT |
| 风险 | 第三方接口逆向，存在账号风控 / 封禁概率；详见[使用须知](#使用须知) |

---

## ✨ 功能亮点

### 🗓 课程表 · 手账便签卡

- 账号密码直连学校智慧教务自动同步，显示课程时间、教师、教室与下一节课倒计时；支持按周查看与手动补录。
- 四套课程卡片样式可选，默认「手账便签卡」；课程名、教师、教室在卡片内分层展示。
- **课程表洞察**：课程异动对比、课表统计、学期进度与学费回本换算。
- 首页头像支持圆角自定义、实时旋转预览与逐帧旋转动画。

<img src="docs/screens/course.jpg" width="320" alt="课程表">

### ⚡ 电费 & 悠洗

- **电费**：查询宿舍剩余电量与近 7 / 30 天用量统计（充值入口仅满血版开放）；剩余电量低于 5 度自动提醒；7 天 / 30 天用量极简苹果风开关切换。
- **悠洗**：登录悠生活账户，按楼栋楼层查看设备与价目，一键下单，启动后顶部显示洗涤倒计时，洗完发通知。

<table>
  <tr>
    <td align="center" width="34%"><img src="docs/screens/washer-scroll.gif" width="240" alt="悠洗页真机滑动"><br><sub>悠洗页 · 真机上下滑动</sub></td>
    <td align="center" width="22%"><img src="docs/screens/washer-modes.jpg" width="200" alt="洗衣模式"><br><sub>模式与价目</sub></td>
    <td align="center" width="22%"><img src="docs/screens/elec.jpg" width="200" alt="电费"><br><sub>电费 · 用量统计</sub></td>
  </tr>
</table>

### 👤 「我的」· 个人主页

- 顶部为自定义封面（支持图片 / 实况照片 / 视频）与可旋转头像；下方展示名称、独立个性签名、性别图标与 IP 属地。
- 「外观 / 校园服务 / 其他」三个竖排 Tab；右上角三点菜单从底部弹出「编辑资料 / 更换头像背景 / 移除头像背景」。
- 个性签名与课程首页「名称下方文案」互不冲突；首页文案支持天气 / 自定义 / 毕业倒计时 / 生日倒计时。

<table>
  <tr>
    <td align="center" width="34%"><img src="docs/screens/profile-tabs.gif" width="240" alt="我的页三 Tab 切换"><br><sub>外观 / 校园服务 / 其他 · 真机切换</sub></td>
    <td align="center" width="22%"><img src="docs/screens/profile-sheet.jpg" width="200" alt="右上角菜单"><br><sub>右上角更多菜单</sub></td>
    <td align="center" width="22%"><img src="docs/screens/edit-profile.jpg" width="200" alt="编辑资料"><br><sub>编辑资料 · 首页个人信息</sub></td>
  </tr>
</table>

### 🎨 主题与个性化

- 液态玻璃底栏与悬浮卡片，页面切换使用整页滑动过渡；在高刷新率设备上按屏幕支持的最高刷新率运行（省电模式或低电量时自动回落）。
- 「我的 → 外观 → 主题」：首页个人信息、界面外观（跟随系统 / 浅色 / 深色）、页面背景、课程卡片样式、开屏启动图、预测性返回手势。
- 课程 / 电费 / 悠洗页面内置奶龙预设背景，抽拉卡片内置小兔预设背景；页面背景与头像封面支持自定义图片、实况照片或视频，移除后回退预设。
- 抽拉卡片背景入口并入「页面背景」，不再单独占用一个选项。

<img src="docs/screens/theme.jpg" width="300" alt="主题设置">

### 🧰 效率工具

- **豆包无水印 / 抖音无水印**：粘贴分享链接即可解析无水印原图 / 视频 / 图文 / 实况并保存到相册，全程在手机上完成；入口位于「我的 → 其他」与抽屉。
- **取件身份码**：淘宝、拼多多统一为「驿站亮码取件」，使用对应平台图标与三语文案。
- **导出日志**：「我的 → 其他 → 关于」一键导出当天错误日志到公共 `Download` 文件夹，方便反馈问题。
- **学习通通知**：自动抓取作业、签到与课程公告，归并为待办、课表异动与通知原文，支持后台提醒与搜索。
- **课程笔记**：在课程详情里记作业、笔记与考点，支持图片与定时提醒，到点发系统通知。

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/screens/doubao.jpg" width="200" alt="豆包无水印"><br><sub>豆包无水印</sub></td>
    <td align="center" width="25%"><img src="docs/screens/douyin.jpg" width="200" alt="抖音无水印"><br><sub>抖音无水印</sub></td>
    <td align="center" width="25%"><img src="docs/screens/profile-other.jpg" width="200" alt="其他页"><br><sub>我的 → 其他</sub></td>
  </tr>
</table>

### 📦 桌面组件

- **下一节课**（2×2 / 4×2）、**今日概览**（4×2）：正在上课 / 即将上课 / 下一节课 / 已下课 / 今日无课 / 假期六态。
- **我的德育分**（2×1）：分数、排名与学期；**课程表洞察**（2×2）：时段分布圆环（一周总节数）+ 学期进度追踪 + 课程坐牢指数。
- **洗衣机**（2×1）：设备编号 + 当前无订单/当前订单类型 + 立即支付/结束倒计时。
- **抖音无水印 / 豆包无水印**（2×1 快捷入口）、**拼多多取件码**（2×1）、**剩余电费**（2×2）、**毕业倒计时 / 生日倒计时**（2×1）。

<table>
  <tr>
    <td align="center" width="33%"><img src="app/src/main/res/drawable-nodpi/widget_preview_2x2.png" width="150" alt="下一节课"><br><sub>下一节课 · 2×2</sub></td>
    <td align="center" width="34%"><img src="app/src/main/res/drawable-nodpi/widget_preview_4x2.png" width="280" alt="今日概览"><br><sub>今日概览 · 4×2</sub></td>
    <td align="center" width="33%"><img src="app/src/main/res/drawable-nodpi/widget_preview_insight_2x2.png" width="150" alt="课程表洞察"><br><sub>课程表洞察 · 2×2</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="app/src/main/res/drawable-nodpi/widget_preview_moral_2x1.png" width="200" alt="我的德育分"><br><sub>我的德育分 · 2×1</sub></td>
    <td align="center"><img src="app/src/main/res/drawable-nodpi/widget_preview_washer_2x1.png" width="200" alt="洗衣机"><br><sub>洗衣机 · 2×1</sub></td>
    <td align="center"><img src="app/src/main/res/drawable-nodpi/widget_preview_elec_2x2.png" width="150" alt="剩余电费"><br><sub>剩余电费 · 2×2</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="app/src/main/res/drawable-nodpi/widget_preview_douyin_2x1.png" width="200" alt="抖音无水印"><br><sub>抖音无水印 · 2×1</sub></td>
    <td align="center"><img src="app/src/main/res/drawable-nodpi/widget_preview_doubao_2x1.png" width="200" alt="豆包无水印"><br><sub>豆包无水印 · 2×1</sub></td>
    <td align="center"><img src="app/src/main/res/drawable-nodpi/widget_preview_pickup_2x1.png" width="200" alt="拼多多取件码"><br><sub>拼多多取件码 · 2×1</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="app/src/main/res/drawable-nodpi/widget_preview_graduation_2x1.png" width="200" alt="毕业倒计时"><br><sub>毕业倒计时 · 2×1</sub></td>
    <td align="center"><img src="app/src/main/res/drawable-nodpi/widget_preview_birthday_2x1.png" width="200" alt="生日倒计时"><br><sub>生日倒计时 · 2×1</sub></td>
    <td></td>
  </tr>
</table>

### 🌐 语言

仅提供简体中文（为减小安装包体积，已移除英文 / 泰语语言包与内置离线翻译模型）。

---

## 📥 下载

前往 [Releases](https://github.com/Nenove014/fuxinkoudai/releases) 下载 `fuxinkoudai-v0.0.3.apk`（Android 8.0+ / arm64-v8a）。

### 这个版本能做什么

| 功能 | 残血版（当前 Release） | 满血版（自行编译） |
| --- | --- | --- |
| 课程表 · 教务同步 | ✅ | ✅ |
| 电费查询（查看剩余电量） | ✅ | ✅ |
| 电费充值 | ❌ | ✅ |
| 悠洗查询和倒计时 | ✅ | ✅ |
| 悠洗支付 | ✅（仅支付宝） | ✅ 微信 + 支付宝 + 钱包 |
| 学习通通知 · 课程笔记 | ✅ | ✅ |
| 报修 | ✅ | ✅ |
| 成绩查询 | ✅ | ✅ |
| 德育分查询 | ✅ | ✅ |
| 考勤记录 | ✅ | ✅ |
| 抖音无水印 / 豆包无水印 | ✅ | ✅ |
| 淘宝 / 拼多多取件码 | ✅ | ✅ |
| 桌面组件 | ✅ | ✅ |

> [!NOTE]
> 未上架应用商店，首次安装需在系统设置中允许「安装未知应用」；Release 构建仅包含 `arm64-v8a`，适用于 64 位 ARM 设备。

## 📡 无服务器：请求目标一览

本项目**不运营任何服务器**：没有自建 API、没有中转、没有数据沉淀。App 只把请求直接发往下列第三方官方域名；下表可由任意抓包工具或 APK 反查核对。

| 功能 | 请求目标（官方域名） | 传输内容 | 经作者服务器 |
| --- | --- | --- | --- |
| 课表同步 | `jw-api.fjpit.com`（学校智慧教务 API，`m.fjpit.com` 仅作 Origin / Referer；地址可在设置中自定义） | 学号、密码、课表数据 | 否 |
| 学习通通知 | `passport2.chaoxing.com`、`i.chaoxing.com`、`mooc1.chaoxing.com`、`mooc2-ans.chaoxing.com`、`notice.chaoxing.com` | 手机号、密码、Cookie、通知数据 | 否 |
| 电费查询 | `app.17wanxiao.com`（完美校园） | 账户信息、电量数据 | 否 |
| 电费充值（仅自行编译的满血版） | `cloudpaygateway.59wanmei.com:8087`、`wapnew.17wanxiao.com`（完美校园支付网关） | 账户信息、订单号、金额 | 否 |
| 悠洗 | `api.ulife.group`（悠生活） | 手机号、图形码、短信验证码、订单、设备状态 | 否 |
| 豆包无水印 | `www.doubao.com` | 分享链接、页面 HTML | 否 |
| 抖音无水印 | `v.douyin.com`、`www.iesdouyin.com`、`aweme.snssdk.com` | 分享链接、页面 HTML、媒体流 | 否 |
| 取件码 | `pages-fast.m.taobao.com`、`m.pinduoduo.net`（仅拉起官方 H5，登录态在淘宝 / 拼多多 App 内） | 无账号数据 | 否 |
| 天气 / IP 属地 | `api.open-meteo.com`、`whois.pconline.com.cn`、`ipwho.is`、`ipinfo.io`、`api.ip.sb` | 经纬度或出口 IP（无账号） | 否 |
| 检查更新 | `api.github.com`、`github.com`（读本仓库 Release） | 当前版本号 | 否 |
| 支付宝支付（仅悠洗） | 支付宝 SDK 自带域名：`m.alipay.com`、`mobilegw.alipay.com`、`wappaygw.alipay.com`、`mcgw.alipay.com`、`mclient.alipay.com`、`loggw-exsdk.alipay.com`、`mobilegwpre.alipay.com` | 订单号、金额 | 否 |

补充说明（避免误读）：

- 全文出现的「服务端」均指**上述第三方官方服务**（完美校园 / 悠生活 / 学习通 / 教务），不是本项目。
- 另有支付宝 SDK 自带的 `h5.m.taobao.com`（SDK 内部 H5 兜底页）与若干静态文档 / 报错链接（`developer.android.com`、`issuetracker.google.com`、`youtrack.jetbrains.com`、`schemas.android.com`、`goo.gle`、示例占位 `jwxt.xxx.edu.cn`），只是库内字符串，不主动发起请求。

**本应用不包含任何自建 API 端点、统计 SDK、崩溃上报 SDK 或广告 SDK；不存在作者可读取的日志与中转。**

## ✅ 自证清单

以下命令任何人都能跑，用来核对上面的话（`fuxinkoudai-v0.0.3.apk` 换成你下载的实际文件名）：

```bash
# 1. 看 APK 到底会连哪些域名（只依赖 unzip + grep）
unzip -o fuxinkoudai-v0.0.3.apk 'classes*.dex' -d x \
  && grep -aoE 'https?://[a-zA-Z0-9._-]+' x/*.dex | sort -u

# 2. 核对闭源库没有被偷换（期望值见下方「许可」）
sha256sum app/libs/closed.aar
# 期望 SHA-256（172,418 字节）: 8d81eb62afb2517278f53cff87ef4e337dc56673e6381b53f0d18a5e8a3f2260

# 3. 核对下载到的 APK 与 Release 资产一致（期望值见 docs/RELEASE_NOTES.md「校验值」）
sha256sum fuxinkoudai-v0.0.3.apk
# 期望 SHA-256（4,961,951 字节）: 050710c1d3aca2e30ca1bd93b40e887984658efd79af673daa8c2dd158b46f41
# 期望 MD5: dd9ac756aa487950d93b34c478ccf8d2

# 4. 核对签名证书（作者正式签名）
keytool -printcert -jarfile fuxinkoudai-v0.0.3.apk
# 期望 SHA256: 22:F6:00:98:90:59:F2:A6:AE:25:A0:07:B4:20:8D:68:60:6C:36:18:C6:1C:42:1F:D2:E5:B2:0B:12:E8:0B:55
# 期望 SHA256(hex): 22f600989059f2a6ae25a007b4208d68606c3618c61c421fd2e5b20b12e80b55

# 5. 抓包观察（Charles / mitmproxy / PCAPdroid 任选）
# 预期：仅出现上表域名，无陌生 host、无统计或崩溃上报
```

若你抓到任何不在上表白名单内的域名，请直接开 [Issue](https://github.com/Nenove014/fuxinkoudai/issues)，我会优先处理。

## 使用

运行环境为 Android 8.0（API 26）及以上。当前 Release 构建仅包含 `arm64-v8a`，适用于 64 位 ARM 设备。

### 初次设置

首次打开会引导你完成三步：

1. **连接教务**：输入学校智慧教务的学号与密码（仅保存在本机）。
2. **连接校园服务**（可跳过）：按需登录悠洗与学习通账户。
3. **权限说明**：逐项说明用途，点哪项才申请哪项。

所有账号凭据仅加密保存在本机，App 不含任何内置账号。

### 各服务账户

| 服务 | 登录方式 | 主要用途 |
| --- | --- | --- |
| 教务系统 | 学号 + 密码 | 同步课程表、读取专业班级用于学费换算 |
| 悠洗 | 手机号 + 图形码 + 短信验证码 | 查看可用设备、下单、启动与倒计时 |
| 学习通 | 手机号 + 密码 | 抓取作业、签到与课程通知 |
| 电费 | 完美校园账户 | 查询宿舍电量 |

各服务账户相互独立，可在「我的 → 校园服务」分别登录或退出。

## ❓ 常见问题

**账号密码会泄露吗？** 所有凭据仅加密保存在本机（Android Keystore），App 不含任何内置账号，登录凭证不随源码公开。

**为什么有闭源模块？** 电费、悠洗、学习通、教务等协议适配实现放在 `app/libs/closed.aar`（闭源二进制）：只做协议适配（登录态维持、表单字段构造、接口签名）与启动签名校验，不含网络上报、不含统计、不含远程配置；界面、状态管理、本地加密、桌面组件等全部源码公开。闭源 AAR 不适用 MIT，仅授权配合本仓库使用，禁止单独提取分发。

**悠洗倒计时为什么对不上？** 付费模式我们以第三方服务端（悠生活）下发的进度为准，本地 60 秒校准一次，到点仍询问服务端一次是否已结束，还在运行即继续等，确认结束/待启动才结束并发通知；桶自洁服务端一直返回剩余一分钟，所以我们本地按 3 分钟计时，到点再探测，服务端仍报运行不会发假通知；不过如果服务端把设备状态错报成可用，我们只能以服务端状态为准，这不是我们软件问题。

**支持哪些设备？** Android 8.0（API 26）及以上，当前 Release 仅提供 `arm64-v8a`。

**抖音无水印**：拿你刷到的视频或图文举例，点击收藏下方的「分享」键，找到「复制链接」，点击复制链接后回到我们的软件点「粘贴」，再点「解析无水印」即可。

**豆包无水印**：找到你让豆包生成的图片，点击豆包生成图片的那段话下方的分享键（就像你平常把豆包消息转发给好友那样），点击「复制链接」，回到我们的软件粘贴即可。

**为什么会有 bug？** 公测就是用来发现问题、收集反馈的版本，功能未定型、稳定性有待调整；遇到问题请提交截图和日志到 [Issues](https://github.com/Nenove014/fuxinkoudai/issues)，你报的每一个问题都在完善这个软件。

## 使用须知

> [!IMPORTANT]
> **学习交流** —— 本项目基于个人经验整理，仅供学习经验交流，不用于商业分发、不代收任何款项；如涉及隐私或合规问题，请通过 [Issues](https://github.com/Nenove014/fuxinkoudai/issues) 或私信联系，会第一时间处理。
>
> **无广告、不收费** —— 本项目不加入任何广告、不设任何付费入口、不代收款项；**未经授权请勿用于商业用途**。
>
> **支付风险（具体化）** —— 悠洗第三方支付存在账号风控风险；作者仅在自有账号上验证，样本量为 1，未做规模测试；已知触发条件不明；如介意请只使用查询功能，不使用下单。
>
> **未知项** —— 第三方接口随时可能变更导致功能失效，这些属于已知但未解决的问题。

## 🔒 隐私说明

独立文档见 [PRIVACY.md](PRIVACY.md)，摘要如下：

- **存了什么**：教务学号与密码、学习通手机号与密码 / Cookie、悠洗手机号与登录 token、完美校园账户与电费读数、课程笔记与设置项；无通讯录、无短信、无相册全量扫描（仅保存你主动选的头像 / 背景图）。
- **怎么加密**：Android Keystore 里的 AES-256-GCM 密钥（alias `timetable_master_key`），密文存 DataStore / SharedPreferences；`allowBackup=false`，不参与系统云备份。
- **怎么删**：系统设置「清除数据」或卸载即彻底删除（密钥随 Keystore 条目一并销毁，密文不可再解）；也可在「我的 → 校园服务」逐个退出登录，退出时会移除对应账号凭据。
- **日志边界**：导出日志（「我的 → 其他 → 关于」）只在本机生成并写入公共 `Download` 文件夹，需你手动分享才会离开设备；导出时自动脱敏 password / token / 授权头 / Cookie，仍建议分享前自行检查。
- **是否共享**：不向任何第三方共享、不出售、不上传至作者可控端点；App 内无统计 / 崩溃上报 / 广告 SDK。

## 构建

```bash
# 需要 JDK 17+、Android SDK Platform 36、Build-Tools 36.0.0
./gradlew assembleDebug
```

发布构建需在项目根放 `keystore.properties`（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`），
否则产出未签名包。详见 `BUILD.md`。

## 关于「闭源」

本仓库的公开源码只覆盖界面与本地逻辑；与第三方官方服务的通信细节（登录态维持、表单字段构造、接口签名）封装在 `app/libs/closed.aar` 内。这样取舍的原因：这些适配代码与具体账号体系强耦合，公开后既容易随服务端改版快速失效，也更容易被用于仿冒；闭源并不代表隐藏了数据流向——所有请求目标都在上表列出，且可用抓包工具逐条核对。闭源模块当前只包含协议适配与启动时的签名证书校验（校验不符仅弹窗提示，不退出、不杀进程）。

## 许可

公开部分源码遵循 MIT 协议，详见 [LICENSE](LICENSE)。

| 范围 | 内容 | 许可 |
| --- | --- | --- |
| 公开源码 | 界面、状态管理、本地加密、桌面组件、日志导出等 | MIT |
| `app/libs/closed.aar` | 仅协议适配（登录态维持、表单字段构造、接口签名）与启动签名校验，不含网络上报 / 统计 / 远程配置 | 二进制分发，**不适用 MIT**；仅授权配合本仓库使用，禁止单独提取分发 |

`closed.aar` 公示哈希（SHA-256，172,418 字节）：

```text
8d81eb62afb2517278f53cff87ef4e337dc56673e6381b53f0d18a5e8a3f2260  app/libs/closed.aar
```

任何版本更新都会在 Release Notes 中更新该值；第三方组件许可见 App 内「我的 → 关于 → 开源许可」。
