# 许愿机

> 把专注变成星光，把努力换成心愿。

许愿机是一款可爱手绘风格的 Android 专注与愿望激励应用。你可以记录每次学习，把专注时长积累到学习项目和愿望中，再用真正付出的时间兑换给自己的奖励。

当前版本：**1.3**

应用包名：`com.senshi.focus`

## 功能特点

### 专注计时

- 可选择倒计时或不设上限的正计时。
- 自定义本次学习任务与计时时长。
- 可将一次专注关联到已有学习项目。
- 通过前台服务在通知栏持续显示正计时或倒计时，支持点击返回、提前结束并保存记录。
- 自动保存每次专注的任务、项目、开始时间、实际时长与计划时长。

### 学习项目

- 可以创建多个学习项目，例如网课、阅读、刷题或语言学习。
- 项目可以随时编辑名称，已有专注记录仍通过原项目 ID 正确关联。
- 关联项目的专注时长会自动累计到对应项目。
- 项目累计总时长不受愿望兑换影响，始终保留完整努力记录。

### 愿望与兑换

- 创建多个愿望，目标支持小数小时并按分钟精确保存。
- 目标时长既可以拖动滑杆，也可以直接在输入框填写。
- 未兑换愿望可以修改标题、目标时长和关联项目；已兑换愿望保留原样。
- 一个愿望可以关联一个或多个学习项目。
- 愿望条以颜色和进度展示完成情况，达成后许愿机会弹出许愿券。
- 达成目标时显示应用内提示，并可在允许通知后发送系统提醒。
- 多项目愿望可以按分钟分别分配各项目用于兑换的时长。
- 只有分配总额刚好达到愿望目标，才能确认兑换。
- 兑换后减少可兑换时长，同时保留兑换时间、愿望和项目分配明细。

### 图鉴与统计

- 每累计专注 **168 小时（7 天）**，即可按顺序点亮一棵原创星愿树，共 10 棵。
- 星愿树用逐渐上色展示本棵进度，图鉴总览可查看全部点亮状态。
- 专注日历展示每日时长、月／年统计和当日任务明细。
- 可在“我的”中切换可爱手绘字体或正常系统字体。
- “我的”页面集中展示累计学习、可兑换时长、已兑换时长和兑换明细。

## 安装应用

### 环境要求

- 最低系统：Android 8.0（API 26）。
- 目标系统：Android 14（API 34）。
- 当前项目以 vivo X100s 的使用场景为主要目标，但尚未完成该机型及其他机型的真机兼容性验证。

### 安装步骤

1. 打开本仓库的 **Releases** 页面。
2. 下载最新发布中提供的 `WishMachine-v1.3.apk`。
3. 将 APK 保存到手机并点击安装。
4. 如果系统阻止安装，请为当前浏览器或文件管理器开启“安装未知应用”权限，然后重新安装。
5. 首次开始专注时，建议允许通知权限，并按需要允许应用后台运行。

### 从旧版升级

1. **不要先卸载旧版**，卸载可能会清除应用本地数据。
2. 直接下载并安装新版 APK，选择系统提供的更新或覆盖安装选项。
3. 安装完成后直接打开，原有专注记录、项目、愿望和兑换明细会继续保留，无需手动导入备份。

新版保持与旧版相同的应用包名和签名，并递增内部版本号。如果系统提示签名不一致，请先不要卸载旧版，以免丢失数据。

当前安装包属于**测试签名版**，适合下载体验与问题反馈，不是应用商店发布版。当前版本不包含锁机功能。

## 从源码构建

### 准备环境

- JDK 21（推荐）。
- Android SDK Platform 34。
- Android Build Tools 35.0.0。
- Android SDK Platform-Tools（连接设备调试时需要）。

项目已包含 Gradle Wrapper，无需单独安装 Gradle。使用 Android Studio 打开项目根目录即可自动同步，也可以通过命令行构建。

### Windows

在项目根目录执行：

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
```

### macOS / Linux

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

构建成功后，APK 位于：

```text
app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` 用于保存本机 Android SDK 路径，已由 `.gitignore` 排除，不应上传。

## 项目结构

```text
WishMachine/
├── app/
│   ├── build.gradle.kts                 # 应用模块、SDK 与依赖配置
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── java/com/senshi/focus/   # Kotlin 源码
│       │   ├── res/                     # 布局、图标、颜色与字体
│       │   └── AndroidManifest.xml
│       └── test/                        # JVM 单元测试
├── gradle/
│   ├── libs.versions.toml               # 依赖版本集中管理
│   └── wrapper/                         # Gradle Wrapper
├── .gitignore
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
└── README.md
```

## 数据与隐私

- 专注记录、学习项目、愿望和兑换明细默认保存在设备本地。
- 可导出 JSON 备份并传到其他设备，合并导入时按记录 ID 去重，不删除或覆盖已有数据。
- 应用无需注册账号，当前没有自建服务器。
- 应用本身不申请网络权限；作者 GitHub 与邮箱入口会交给外部浏览器或邮件应用处理。
- 卸载应用或清除应用数据可能会删除本地记录，操作前请自行备份重要数据。

## 权限说明

- `POST_NOTIFICATIONS`：在支持的系统上发送计时与愿望达成通知。
- `FOREGROUND_SERVICE`：保持专注计时服务运行。
- `FOREGROUND_SERVICE_SPECIAL_USE`：支持学习专注计时这一特定前台服务用途。

## 当前验证状态

- 已完成 Debug APK 编译、ZIP 对齐与签名检查。
- 已核对 1.0、1.1、1.2 到 1.3 的包名与签名一致、内部版本号递增，本地数据存储名称保持不变。
- 20 项 JVM 单元测试通过，覆盖倒计时与正计时、分钟级愿望兑换、十棵顺序图鉴、日历日期归属、月／年统计和备份合并去重等逻辑。
- 1.3 尚未完成 vivo X100s 真机覆盖安装与完整界面交互复测。

## 问题反馈

欢迎通过 GitHub Issues 提交问题、兼容性情况或功能建议。反馈问题时，可以附上手机型号、系统版本、复现步骤和截图。

## 作者

**mieanS**

- GitHub：[https://github.com/mieanS](https://github.com/mieanS)
- 邮箱：[gemyst@163.com](mailto:gemyst@163.com)

## 字体授权

应用使用站酷快乐体（ZCOOL KuaiLe），依据 SIL Open Font License 1.1 授权。完整授权文本见 [zcool_kuaile_ofl.txt](app/src/main/res/raw/zcool_kuaile_ofl.txt)。

应用代码及其他原创素材的许可证由作者另行明确。

## 维护者文档

- [首次上传到 GitHub 与发布 v1.0](docs/GITHUB_UPLOAD.md)
- [v1.0 Releases 发布说明](docs/releases/v1.0.md)
