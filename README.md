# QCamera

Android 相机：打开就能拍，工作现场可以按组拍、整组发到微信 / QQ。

不做美颜、滤镜、水印，也不做 iOS / 跨端。

## 能做什么

- **拍照 / 录像**：前后摄像头切换，照片与视频两种模式
- **日常用法**：打开即拍，照片进当天「日常」组，不用起名、不用建组
- **工作分组**：右上角组名 → 新建一组（可改成「3号楼裂缝」）→ 拍的都进这一组
- **发送本组**：系统分享面板发给微信 / QQ，一次多图，方便对方只看这一批
- **压缩后发送**：把整组打成 zip 再分享（图很多或当文件存档时用）
- **保存路径**：设置里用系统文件夹选择器自选根目录；不选则用应用专属目录

## 怎么用

1. 打开 App，点快门拍照；底部切到「视频」再点快门开始/停止录像
2. 日常拍完，点右下角缩略图回看，或进「相册」
3. 现场干活：点右上角组名 → **新建一组** → 拍完 → **发送当前组** → 选微信
4. 一组超过约 9 张时，微信可能发不全，可再发一次或改用「压缩后发送」

## 技术栈

| 项 | 选用 |
|---|---|
| 语言 | Kotlin |
| UI | Jetpack Compose + Material 3 |
| 相机 | CameraX 1.4 |
| 异步 | Coroutines + Flow |
| 设置 | DataStore |
| 选目录 | SAF `OpenDocumentTree` |
| 分享 | FileProvider + 系统分享 |
| 压缩 | `ZipOutputStream` |

`minSdk 24`，`targetSdk 35`。

## 工程结构

```
app/src/main/java/com/qcamera/app/
  camera/          CameraX 封装
  data/            分组、保存路径、读写文件
  share/           多图分享、zip
  ui/camera        取景页
  ui/album         相册 / 组内网格
  ui/review        回看
  ui/settings      保存路径
```

## 运行

双击或在项目目录执行：

```bat
run.bat
```

脚本会：检测已连接真机/模拟器 → 没有则启动 `Medium_Phone_API_36.1` → `installDebug` → 打开 App。

需要：

- JDK 17（默认 `C:\Program Files\Microsoft\jdk-17.0.18.8-hotspot`）
- Android SDK（`%LOCALAPPDATA%\Android\Sdk` 或环境变量 `ANDROID_HOME`）
- 真机开 USB 调试，或已创建模拟器

只编译不安装：

```bat
gradlew.bat assembleDebug
```

首次安装后请授予**相机**权限；录像需要**麦克风**（拒绝则静音录像）。

## 存储说明

- 默认：`Android/data/com.qcamera.app/files/QCamera/<组名>/`
- 自选目录：根目录下每个组一个子文件夹
  - 日常：`日常_yyyy-MM-dd/`
  - 工作：`0812_1430/` 或你起的名字
- 文件名：`IMG_yyyyMMdd_HHmmss.jpg`、`VID_yyyyMMdd_HHmmss.mp4`

换保存路径只影响之后新拍的文件。
