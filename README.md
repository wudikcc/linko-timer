# Linko Timer（临刻 · 部落冲突升级计时）

**[⬇ 下载最新版 APK](https://github.com/wudikcc/linko-timer/releases/latest/download/linko-timer.apk)** — 链接固定不变，每次发版自动指向最新版本。

一个独立的 Android 应用，用于管理《部落冲突》（Clash of Clans）中的建筑/法术升级计时，并在升级完成时发送系统通知提醒。支持手机和平板。

数据来源为游戏内导出的村庄 JSON。

## 下载

固定链接，始终指向最新一版的 APK（每次发布自动更新，链接本身不用改）：

<https://github.com/wudikcc/linko-timer/releases/latest/download/linko-timer.apk>

点开即开始下载，文件名固定为 `linko-timer.apk`。

**关于「latest」**：它是 URL 里的一个关键字（GitHub 会把 `/releases/latest/download/<文件名>` 自动重定向到「最新正式版 release 里的同名文件」），所以**在 Releases 页面上不会看到名为 latest 的文件**。页面上每个版本会挂两个包：

| 文件 | 用途 |
| --- | --- |
| `linko-timer-<版本号>.apk` | 该版本的归档包，需要锁版本时下这个 |
| `linko-timer.apk` | 固定名，供上面的 latest 链接使用 |

两点行为：最新版按 release 的**创建时间**判定（不看版本号大小），且预发布 / 草稿版本会被跳过。

历史版本见 [Releases](https://github.com/wudikcc/linko-timer/releases)。

## 应用内更新

设置页提供「检查更新」，启动后也会每 24 小时最多静默检查一次；只有发现新版本时才在菜单行显示「有新版本」，不弹系统通知、不打断计时页。

- 检查地址固定为 `https://api.github.com/repos/wudikcc/linko-timer/releases/latest`，按 tag 换算 `versionCode` 判断是否升级，不按发布时间判断。
- 只下载 GitHub Release 里的 APK，下载完成后核对文件大小与 Release 提供的 SHA-256，再交给系统安装器；不会静默安装。
- Android 8 及以上首次更新时，需要用户允许临刻「安装未知应用」。
- 覆盖安装依赖同一签名密钥：后续发版必须继续使用当前 `LINKO_RELEASE_*` 签名配置，否则系统会拒绝安装，本地数据也无法继承。

## 功能特性

- **JSON 导入**：在游戏设置中复制村庄 JSON，App 内点导入按钮读取剪贴板；打开导入弹窗时会自动识别剪贴板里尚未导入过的导出。
- **合并导入**：可选「合并导入」或「清空重建」。合并只更新升级进度，保留自己写的备注、收藏和导出之后补录的计时。
- **精确计时**：根据导出时刻 `timestamp` 和条目剩余秒数 `timer` 计算结束时间：`结束时间 = (timestamp + timer) × 1000`。
- **加速折算**：用了建筑/研究/战宠药水时，在计时详情里一键按 10 倍、1 小时折算，结束时间与提醒一起提前；导出 JSON 不含加速结束时间，导入时会提示校正。
- **升级记录**：按账号管理计时任务，记录名称、分类、时长、结束时间、状态、提醒开关与提前提醒分钟数。
- **手动补录**：导出后才开工的升级可以手动补一条，选「从村庄数据选择」会按当前等级带出时长与费用。
- **备注、收藏与搜索**：每条计时可写备注、加星置顶，计时页支持按名称、兵种或备注搜索。
- **系统提醒**：每个「任务 × 提前量」在系统里排一个一次性精确闹钟（`setExactAndAllowWhileIdle`），到点由 `BroadcastReceiver` 直接发通知。不常驻后台、不留常驻通知、不持唤醒锁，只在到点那一刻唤醒几十毫秒；支持提前提醒、免打扰时间段，开机/改系统时间/应用升级后自动重排并补发错过的提醒。
- **空闲提醒与建议**：设置建筑工人数量后，有工人（或实验室）空着时每天提醒一次，并按离线升级数据给出下一项建议，点建议即可补录。
- **准时前提**：需要系统允许后台运行（国产 ROM 的「允许后台运行 / 自启动」白名单）。部分 ROM 在进程被冻结时会丢弃闹钟广播，加白名单后恢复正常。
- **活动日历**：本地推算赛季结算、部落竞赛、突袭周末与联赛窗口的倒计时；英雄完成时间落在联赛窗口内会给出警告。
- **桌面小组件**：两个组件——「下一个完成」显示最近完工时间，「工人看板」列出 4 项升级；设置页可一键请求系统放置。
- **分享进度卡片**：把当前账号的进度生成一张图片，直接发到部落群。
- **多账号**：可为不同游戏账号分别保存计时任务和村庄数据；账号列表显示每个账号的下次完工与空闲人数。
- **响应式界面**：代码构建 View + Material 组件，手机与平板分别适配导航布局。

## 技术栈

| 项目 | 选型 |
| --- | --- |
| 语言 | Kotlin |
| 构建 | Gradle 9.2.1（Gradle Kotlin DSL）、Android Gradle Plugin 9.0.1 |
| UI | 代码构建 View + Material Components、RecyclerView |
| 存储 | SharedPreferences（JSON 持久化） |
| 提醒 | AlarmManager（一次性精确闹钟）、NotificationManager、BroadcastReceiver |
| 异步 | Kotlin Coroutines |
| minSdk / targetSdk | 24 / 36 |
| 测试 | JUnit 4 |

依赖版本统一在 `gradle/libs.versions.toml` 中管理。

## 项目结构

```
.
├── app/            # 主应用：UI、导入弹窗、记录列表、桌面小组件、状态仓库
├── model/          # 数据模型与枚举（TimerRecord、RecordStatus、TimerCategory 等）
├── jsonimport/     # 解析游戏导出 JSON → 升级计时项，含图标与名称映射
├── record/         # 记录仓库与本地持久化
├── reminder/       # 系统通知提醒、免打扰策略、开机广播接收器
├── branding/       # Logo 素材与启动图标生成脚本（gen_icons.py → mipmap 各密度图标）
├── gradle/         # Wrapper 与版本目录
└── village_export.json            # 村庄 JSON 示例
```

模块依赖关系：`app` 依赖 `:model`、`:jsonimport`、`:record`、`:reminder`。

## 启动图标

图标由 `branding/gen_icons.py` 按 `临刻-logo.svg` 的几何比例（圆环 r=124 / 描边 22 / 缺口 41°）生成，输出 5 档密度：

| 文件 | 规格 | 用途 |
| --- | --- | --- |
| `ic_launcher.png` | 48dp 圆角方块 | 传统图标（API 24–25） |
| `ic_launcher_round.png` | 48dp 圆形 | 圆形启动器 |
| `ic_launcher_foreground.png` | 108dp 透明底 | 自适应图标前景层 |
| `ic_launcher_monochrome.png` | 108dp 纯白 | Android 13+ 主题图标 |

```bash
python branding/gen_icons.py --preview   # 重新生成全部图标并导出 branding/icon-preview.png
```

注意：自适应图标前景层必须是 **108dp 画布**，且内容收在中心约 66dp 内，否则会被启动器蒙版裁切。

## 构建与运行

环境要求：Android Studio（支持 AGP 9.x）、JDK 17 及以上、Android SDK 36。

```bash
# 构建 Debug APK
./gradlew assembleDebug

# 构建并安装到已连接设备
./gradlew installDebug

# 运行单元测试
./gradlew test
```

产物路径：`app/build/outputs/apk/debug/`。

版本号不需要手动维护：`app/build.gradle.kts` 默认取 git tag 里版本最高的一个（`vMAJOR.MINOR.PATCH`），`versionCode = MAJOR × 1000000 + MINOR × 1000 + PATCH`（与 `release.yml` 使用同一公式）；`release.yml` 构建 Release 时用 `LINKO_VERSION_NAME` / `LINKO_VERSION_CODE` 覆盖，没有 git 仓库时会回退到 `0.1.0`。

> 注意：`release` 构建类型开启了代码压缩与资源缩减，但默认不设置签名配置，产出的是未签名包。正式发布需配置四项签名参数，Gradle 会自动启用正式签名：
> - 本地构建：在 `gradle.properties` 中配置 `linkoReleaseStoreFile`、`linkoReleaseStorePassword`、`linkoReleaseKeyAlias`、`linkoReleaseKeyPassword`。
> - CI 发布：通过同名环境变量 `LINKO_RELEASE_STORE_FILE`、`LINKO_RELEASE_STORE_PASSWORD`、`LINKO_RELEASE_KEY_ALIAS`、`LINKO_RELEASE_KEY_PASSWORD` 注入。

## 使用说明

1. 游戏中进入 **设置 → 以 JSON 格式导出村庄数据 → 复制**。
2. 打开 App，在计时页点右上角 **导入 JSON** 按钮，在弹窗中点 **读取剪贴板并导入**。
3. 解析后会自动清除当前账号已有的计时，并按导出时间重新计算结束时间与提醒。

默认选「合并导入」会保留你写的备注、收藏和导出后补录的计时；选「清空重建」才会清除当前账号已有的全部计时。两种方式都会按新的村庄数据重新计算结束时间与提醒。

可在 **设置 → 通知与提醒** 中配置提醒开关、提前提醒分钟数、免打扰时间段，以及建筑工人数量与空闲提醒。计时页点任意一条可进入详情，修改备注、收藏或按药水折算剩余时间。

## 离线升级数据

世界页点击建筑、陷阱、兵种、法术、英雄、战宠、装备、助手等条目，会显示下一级的费用、时间与大本营/功能建筑门槛。数据来自 `app/src/main/assets/upgrade_catalog.json`，由 `tools/build_upgrade_catalog.py` 从 [ClashKingAssets](https://github.com/ClashKingInc/ClashKingAssets/tree/main/assets/static_data) 的客户端静态数据生成（当前对应 TH19，2026-11）。

```bash
python tools/build_upgrade_catalog.py            # 使用 tools/data 缓存，缺失时自动下载
python tools/build_upgrade_catalog.py --refresh  # 游戏更新后强制拉取最新数据
```

- **建筑/陷阱**：第 L 级记录的费用与时间是「升到 L 级」的条件。
- **兵种/法术/英雄/战宠/装备/守护者**：第 L 级记录的费用与时间是「L → L+1」的条件，门槛取目标等级。
- **助手**：升级消耗宝石、立即完成，费用记在目标等级。
- **障碍物与装饰**：没有等级，界面显示「无需升级」。
- 只有 1 级的功能建筑显示「无需升级」；尚未建造（`lvl: 0`）的建筑会显示建造费用。
- 尚未开放升级的新装备（护盾胸针、暴雪战斧）显示「尚未开放升级」，原因写在 JSON 的 `unavailable` 字段。

## 图标资源

`jsonimport/src/main/assets/icons/{dataId}_{level}.webp` 为 96px 高、透明裁边的 WebP。建筑与陷阱按等级出图，兵种/法术/英雄/战宠/装备/助手/守护者/装饰/障碍物为单张。

```bash
python tools/sync_icons.py            # 只补缺失的图标并更新 CocIcons 映射
python tools/sync_icons.py --refresh  # 重新拉取素材文件树
```

素材来自 [ClashKingAssets](https://github.com/ClashKingInc/ClashKingAssets)（客户端资源整理），脚本按静态数据里的英文名匹配素材目录，自动写入 `CocIcons.kt` 的 `levelsById`。夜世界基础障碍物（`8000041`~`8000064`）在官方静态数据里没有名称与素材对应关系，统一使用 `obstacle_unknown.webp` 占位图。
