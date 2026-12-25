# 隐私说明

福信通是本地优先的 Android 客户端：**本项目不运营任何服务器**，没有自建 API、没有中转、没有数据沉淀。你的账号凭据只保存在本机，只会在你使用对应功能时直连该功能的官方服务域名（完整清单见 [README · 无服务器：请求目标一览](README.md#-无服务器请求目标一览)）。

## 存了什么

| 数据 | 存在哪里 | 加密 |
| --- | --- | --- |
| 教务学号、密码、登录 token | DataStore `timetable_settings` | 密码与 token 为 AES-256-GCM 密文，学号明文 |
| 学习通手机号、密码、Cookie、通知缓存 | SharedPreferences `xuexitong_account` | 密码、Cookie、通知为 AES-256-GCM 密文，手机号明文 |
| 洗衣机手机号、登录 token、设备 / 订单状态 | SharedPreferences `washer_account` | token 为 AES-256-GCM 密文，手机号与订单号为明文 |
| 完美校园手机号、登录 token、房间与电量记录 | SharedPreferences `elec_account`、`elec_usage` | token 与电量记录为 AES-256-GCM 密文，手机号明文 |
| 数字福信登录 token | SharedPreferences `dorm_account` | AES-256-GCM 密文（`id_token`） |
| 归寝打卡设备标识 | SharedPreferences `dorm_device` | 明文（本机） |
| 课程笔记、课程表缓存、主题与设置项 | 应用内部存储（DataStore / 文件） | 本机存储，不联网上传 |
| 你主动选择的头像 / 封面 / 背景图 | 应用内部存储 | 本机存储，不联网上传 |

不收集：通讯录、短信、通话记录、已安装应用列表、相册全量扫描（仅读取你主动选择的那一张图片 / 视频）、设备标识符上报。

> 说明：各服务的手机号 / 学号只用于本机登录与界面展示，同样只存在本机，不会上传到任何作者可控端点；只有你使用该服务时才会随登录请求发给对应的官方服务。

## 怎么加密

- 实现见公开源码 `app/src/main/java/com/fengshao/school/data/local/Crypto.kt`。
- 密钥由 **Android Keystore** 生成并保管（AES-256，alias `timetable_master_key`，`AES/GCM/NoPadding`，随机 IV），明文不落盘，密钥无法导出。
- 密文以 Base64（`NO_WRAP`，IV + 密文 + GCM tag）形式写入 DataStore / SharedPreferences。
- `AndroidManifest.xml` 中 `android:allowBackup="false"`：应用数据不参与系统云备份 / 设备迁移。

## 怎么彻底删除

| 方式 | 效果 |
| --- | --- |
| 系统设置 → 应用 → 福信通 → 存储 → **清除数据** | 清空 DataStore / SharedPreferences / 内部文件；Keystore 条目随应用数据一并销毁，旧密文不可再解 |
| **卸载应用** | 同上，应用数据目录与 Keystore 条目一起删除 |
| 应用内「我的 → 校园服务」→ 退出登录 | 移除对应服务的账号凭据（教务 / 学习通 / 洗衣机 / 电费 / 数字福信各自独立） |

导出的日志文件（见下）保存在公共 `Download` 文件夹，**不在应用数据目录内**，卸载不会删除，需要你自行在文件管理里删除。

## 日志与导出边界

- 日志只写在本机：`files/logs/yyyy-MM-dd.log` 与系统 logcat（本应用进程）。
- 「我的 → 其他 → 关于 → 导出日志」会把当天日志写入公共 `Download` 文件夹，**不会自动上传**，需要你手动分享才会离开设备。
- 导出时对 `password` / `token` / `authorization` / `cookie` / 验证码等字段做自动脱敏（规则见公开源码 `data/log/LogExporter.kt`），但日志仍可能包含设备型号、系统版本、网络类型、页面路径等信息，分享前请自行检查。

## 是否与第三方共享

- 不向任何第三方共享、不出售、不转让你的数据。
- 不包含统计 SDK、崩溃上报 SDK、广告 SDK、推送 SDK（依赖清单见 `app/build.gradle.kts`）。
- 唯一的对外网络请求是直连各功能对应的官方服务域名，以及检查更新时读取本仓库 GitHub Release；清单与自证命令见 README。
- 第三方官方服务（学校智慧教务、学习通、悠生活、完美校园、数字福信、支付宝等）自身的数据处理规则由各服务方决定，与本项目无关。

## 权限用途

| 权限 | 用途 |
| --- | --- |
| `INTERNET` / `ACCESS_NETWORK_STATE` | 访问上述官方服务与检查更新 |
| `POST_NOTIFICATIONS` | 下一节课、电费不足、洗衣机洗完、课程笔记提醒 |
| `RECEIVE_BOOT_COMPLETED` / `SCHEDULE_EXACT_ALARM` | 重启后恢复提醒与桌面组件 |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 可选：避免后台倒计时 / 提醒被系统杀掉 |
| `BLUETOOTH*` / `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | 归寝打卡的蓝牙信标扫描（内测）与洗衣机蓝牙能力 |
| `CAMERA` | 归寝打卡人脸采集（内测，仅在数字福信官方接口内提交） |
| `WRITE_EXTERNAL_STORAGE`（仅 Android 9 及以下） | 导出日志到 `Download` 文件夹 |

权限逐项申请，拒绝不影响其他功能。

## 联系

发现隐私问题请开 [Issue](https://github.com/Nenove014/fuxintong/issues) 或私信 [@Nenove014](https://github.com/Nenove014)。
