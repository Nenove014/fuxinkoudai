<p align="center">
  <img src="docs/banner.svg" alt="福信通 · 福建信息职业技术学院校园生活聚合应用" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.x-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Jetpack-Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Material-3-1E8E3E?style=flat-square" alt="Material 3">
  <img src="https://img.shields.io/badge/Language-中文%20%2F%20EN%20%2F%20ไทย-4E6EF2?style=flat-square" alt="多语言">
  <img src="https://img.shields.io/badge/License-MIT-2EA44F?style=flat-square" alt="MIT">
</p>

<p align="center"><strong>福建信息职业技术学院校园生活，福信通搞定。</strong></p>

<p align="center">
  <img src="docs/screens/course.jpg" width="23%" alt="课程表">
  &nbsp;
  <img src="docs/screens/elec.jpg" width="23%" alt="电费">
  &nbsp;
  <img src="docs/screens/washer-top.jpg" width="23%" alt="洗衣机">
  &nbsp;
  <img src="docs/screens/profile-appearance.jpg" width="23%" alt="我的">
</p>

福信通是一款面向福建信息职业技术学院学生的校园生活聚合应用：查看课程表、汇总学习通通知与待办、给课程记笔记，还能查询宿舍电费、使用校园洗衣机，并把取件码、无水印解析等高频工具收进同一个入口。

> [!NOTE]
> Android 8.0+ / arm64-v8a，凭据只存本机。**当前版本不含微信支付功能**，使用前请看[使用须知](#使用须知)。

> 本项目遵循 MIT 协议，详见 [LICENSE](LICENSE)。
> 截图均为真机实拍；为保护隐私，姓名、头像、教师、教室、宿舍、设备与电量等均已替换为示例信息，状态栏已裁掉。

---

## ✨ 功能亮点

### 🗓 课程表 · 手账便签卡

- 账号密码直连学校智慧教务自动同步，显示课程时间、教师、教室与下一节课倒计时；支持按周查看与手动补录。
- 四套课程卡片样式可选，默认「手账便签卡」；课程名、教师、教室在卡片内分层展示。
- **课程表洞察**：课程异动对比、课表统计、学期进度与学费回本换算。
- 首页头像支持圆角自定义、实时旋转预览与逐帧旋转动画。

<img src="docs/screens/course.jpg" width="320" alt="课程表">

### ⚡ 电费 & 洗衣机

- **电费**：查询宿舍剩余电量与近 7 / 30 天用量统计（充值入口仅满血版开放）；剩余电量低于 5 度自动提醒；7 天 / 30 天用量极简苹果风开关切换。
- **洗衣机**：登录悠生活账户，按楼栋楼层查看设备与价目，一键下单，启动后顶部显示洗涤倒计时，洗完发通知。

<table>
  <tr>
    <td align="center" width="34%"><img src="docs/screens/washer-scroll.gif" width="240" alt="洗衣机页真机滑动"><br><sub>洗衣机页 · 真机上下滑动</sub></td>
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
- 课程 / 电费 / 洗衣机页面内置奶龙预设背景，抽拉卡片内置小兔预设背景；页面背景与头像封面支持自定义图片、实况照片或视频，移除后回退预设。
- 抽拉卡片背景入口并入「页面背景」，不再单独占用一个选项。

<img src="docs/screens/theme.jpg" width="300" alt="主题设置">

### 🧰 效率工具

- **豆包无水印 / 抖音无水印**：粘贴分享链接即可解析无水印原图 / 视频 / 图文 / 实况并保存到相册，全程在手机上完成；入口位于「我的 → 其他」与抽屉。
- **取件身份码**：淘宝、拼多多统一为「驿站亮码取件」，使用对应平台图标与三语文案。
- **归寝打卡（内测）**：已接入打卡页面与蓝牙信标扫描逻辑；WebView 登录与 BLE / 相机链路仍需现场真机验证。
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

「下一节课」（2×2 / 4×2）、「今日课程」（4×2）、「电费电量 / 剩余电费」（2×2）、「今日电费」（2×2）、「毕业倒计时」（2×2）、「生日倒计时」（2×2）、「归寝打卡」（2×1）、「拼多多取件码」快捷入口（2×1）。

### 🌐 多语言

支持简体中文 / English / ไทย，可在首次引导页顶部或「我的 → 其他 → 语言」切换；课程名、学习通通知等动态中文用随包内置的离线翻译模型翻译，无需联网、不含任何 API key。

---

## 使用

运行环境为 Android 8.0（API 26）及以上。当前 Release 构建仅包含 `arm64-v8a`，适用于 64 位 ARM 设备。

### 初次设置

首次打开会引导你完成三步：

1. **连接教务**：输入学校智慧教务的学号与密码（仅保存在本机）。
2. **连接校园服务**（可跳过）：按需登录洗衣机（悠生活）与学习通账户。
3. **权限说明**：逐项说明用途，点哪项才申请哪项。

所有账号凭据仅加密保存在本机，App 不含任何内置账号。

### 各服务账户

| 服务 | 登录方式 | 主要用途 |
| --- | --- | --- |
| 教务系统 | 学号 + 密码 | 同步课程表、读取专业班级用于学费换算 |
| 洗衣机 | 手机号 + 图形码 + 短信验证码 | 查看可用设备、下单、启动与倒计时 |
| 学习通 | 手机号 + 密码 | 抓取作业、签到与课程通知 |
| 电费 | 完美校园账户 | 查询宿舍电量 |
| 数字福信 | 手机号 + 短信验证码 | 晚归寝打卡 |

各服务账户相互独立，可在「我的 → 校园服务」分别登录或退出。

### 电费 / 洗衣机支付说明（残血版 / 满血版）

- **残血版（公开 Release）**：剔除了微信支付，除支付外其他功能全正常；洗衣机主按钮为支付宝支付（服务端签名，不校验调用方包名），微信支付 / 钱包支付为灰色不可点，电费充值显示「充值电费（暂不可用）」。
- **满血版（作者设备）**：保留完整支付能力（洗衣机微信 / 支付宝直付与余额支付、电费充值电费、归寝打卡）。
- 支付因微信版本不同、微信多开等等问题会导致包名不一致，签名校验失败，钱扣了也可能不入账，因此残血版直接去掉；需要满血版的可以自行编译，在源码配置里填入**你自己的**微信 token 与 AppID（不同商户号与应用的登记信息不同，适配需按你自己的账号配置，不提供教程）。
- 防篡改：官方 release 包校验签名与 DEX 完整性清单；其他签名的自编译包允许运行（PENDING 或自带有效清单），但满血版微信支付 /电费充值仅对官方签名 + 作者设备开放。

## 使用须知

> [!IMPORTANT]
> **学习交流** —— 本项目基于个人经验整理，仅供学习经验交流；如涉及隐私或合规问题，请通过 [Issues](https://github.com/Nenove014/fuxintong/issues) 或私信联系，会第一时间处理。
>
> **公益无广告** —— 本项目纯公益，不加入任何广告；**未经授权请勿用于商业用途**。
>
> **支付风险** —— 悠洗（洗衣机）对第三方支付存在触发账号封禁的概率，请自行理性决策。

## 构建

```bash
# 需要 JDK 17+、Android SDK Platform 36、Build-Tools 36.0.0
./gradlew assembleDebug
```

发布构建需在项目根放 `keystore.properties`（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`），
否则产出未签名包。详见 `BUILD.md`。

## 许可

- 公开部分源码遵循 MIT 协议，详见 [LICENSE](LICENSE)。
- 本仓库为半开源形态：电费、洗衣机、学习通、教务的协议适配实现位于闭源模块（仅以编译好的 `app/libs/closed.aar` 随仓库提供），其余界面与通用逻辑源码公开。
- 第三方组件许可见 App 内「我的 → 关于 → 开源许可」。
