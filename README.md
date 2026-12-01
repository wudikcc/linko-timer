# Linko Timer（临刻 · 部落冲突升级计时）

一个独立的 Android 应用，用于管理《部落冲突》（Clash of Clans）中的建筑/法术升级计时，并在升级完成时发送系统通知提醒。支持手机和平板。

当前版本：`0.1.0`（versionCode 1）。数据来源为游戏内导出的村庄 JSON。

## 功能特性

- **JSON 导入**：在游戏设置中复制村庄 JSON，App 内点导入按钮读取剪贴板，解析后清除旧记录并重建计时。
- **精确计时**：根据导出时刻 `timestamp` 和条目剩余秒数 `timer` 计算结束时间：`结束时间 = (timestamp + timer) × 1000`。
- **升级记录**：按账号管理计时任务，记录名称、分类、时长、结束时间、状态、提醒开关与提前提醒分钟数。
- **系统提醒**：基于 `AlarmManager` + `NotificationManager`；支持提前提醒、免打扰时间段、开机后自动重建闹钟，Android 12+ 会引导开启精确闹钟权限。
- **桌面小组件**：显示下一次完成的升级计时。
- **多账号**：可为不同游戏账号分别保存计时任务和村庄数据。
- **响应式界面**：代码构建 View + Material 组件，手机与平板分别适配导航布局。

## 技术栈

| 项目 | 选型 |
| --- | --- |
| 语言 | Kotlin |
| 构建 | Gradle 9.2.1（Gradle Kotlin DSL）、Android Gradle Plugin 9.0.1 |
| UI | 代码构建 View + Material Components、RecyclerView |
| 存储 | SharedPreferences（JSON 持久化） |
| 提醒 | AlarmManager、NotificationManager、BootReceiver |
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
├── branding/       # Logo 素材
├── gradle/         # Wrapper 与版本目录
└── village_export.json            # 村庄 JSON 示例
```

模块依赖关系：`app` 依赖 `:model`、`:jsonimport`、`:record`、`:reminder`。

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

> 注意：`release` 构建类型开启了代码压缩与资源缩减，但默认不设置签名配置，产出的是未签名包。正式发布需在 `gradle.properties` 中配置 `linkoReleaseStoreFile`、`linkoReleaseStorePassword`、`linkoReleaseKeyAlias`、`linkoReleaseKeyPassword` 四项，Gradle 会自动启用正式签名。

## 使用说明

1. 游戏中进入 **设置 → 以 JSON 格式导出村庄数据 → 复制**。
2. 打开 App，在计时页点右上角 **导入 JSON** 按钮，在弹窗中点 **读取剪贴板并导入**。
3. 解析后会自动清除当前账号已有的计时，并按导出时间重新计算结束时间与提醒。

导入会**清除当前账号已有的全部计时**并按新的村庄数据重新计算结束时间与提醒，请留意提示。可在 **设置 → 通知与提醒** 中配置提醒开关、提前提醒分钟数和免打扰时间段。
