# ClassicBlocks｜经典俄罗斯方块

Android 原生 Kotlin 游戏，黑灰双色主题。

- applicationId：`com.classicblocks.game`
- 最低 Android 8.0（API 26）
- 10×20 棋盘、七种方块、移动/旋转/软降/硬降、消行计分
- 分数、等级、最高分本地保存；暂停、继续、重新开始
- 纯黑背景 + 灰色方块、文字和线框；不使用白色、彩色或渐变

## 构建
Android Studio 打开项目，等待 Gradle Sync 后执行 `:app:assembleDebug`。

## 安全
签名密钥不放入仓库。正式签名通过 GitHub Actions Secrets 注入，严禁提交 `.jks`、`.keystore` 或密码文件。

## 当前状态
开发基线已提交；仍需通过 CI 编译及 Android 真机测试后才可标记为正式发布。

## Build

The project uses Java 17 and Kotlin JVM target 17. GitHub Actions builds the debug APK on pushes to `main` and uploads it as the `ClassicBlocks-debug-apk` artifact.

## Game design

- Classic endless Tetris-style play: score and cleared lines are tracked, with no score-triggered automatic speed increase.
- Player-controlled fall speed (1–10), saved locally between launches.
- Inner display: classic handheld-console layout with board, next-piece preview, statistics, and controls.
- Cover display: dedicated compact layout with a tall centered board and separate control keys on the left and right.
- Responsive Canvas layout adapts to portrait, landscape, and compact cover displays; the activity is not locked to portrait.
- Monochrome black-and-gray retro handheld presentation and adaptive launcher icon.
- Minimum Android version: Android 8.0 (API 26).

