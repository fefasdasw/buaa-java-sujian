# 同绘课堂 · 教学画布

北京航空航天大学《面向对象程序设计》大作业项目，基于 JHotDraw 7.6（Java / Swing）二次开发的局域网教学画布。

## 当前状态

已完成 JHotDraw 7.6 底座和 A 部分教学画布；B 部分网络与权限模块位于 `src/main/java/com/tonghui/net/`，C 部分主窗口与学生列表界面尚待接入。

## 快速体验

需要 JDK 17 或更高版本。

```powershell
java -jar "release/JHotDraw Draw.jar"
```

这是 JHotDraw 官方 Draw 示例，用于确认本地 Java 环境与画布能力，不是最终作品。

## 源码结构

- `src/main/java/org/jhotdraw/`：JHotDraw 框架源码
- `src/main/java/org/jhotdraw/samples/draw/`：Draw 示例入口 `Main`
- `src/main/resources/`：资源文件
- `src/documentation/`：JHotDraw 官方文档与许可证
- `lib/`：框架自带的本地依赖
- `build*.xml`、`pom.xml`：官方 Ant / Maven 构建配置
- `release/JHotDraw Draw.jar`：官方 Draw 示例可执行包

## 构建与开发

推荐使用 IntelliJ IDEA 打开本目录，将 `src/main/java` 标记为源码根，运行 `org.jhotdraw.samples.draw.Main`。项目自带 Ant 与 Maven 配置；当前机器需自行安装 Ant/Maven，或直接在 IDE 中构建。

课程要求 Java 17，请优先使用 JDK 17 进行开发与验收。

## A 画布底座

A 部分代码在 `src/main/java/com/tonghui/canvas/`，入口为 `TeachingCanvas`（同时是 `JPanel` 和 `CanvasService`）。已实现图形/直线/文本/图片、中文字体、选择/移动/八向缩放/旋转手柄/删除、图层置顶/上移/下移/置底、画布自适应、撤销重做、分页、`.thui` 工程保存、PNG 导出、只读模式和 `Operation` 同步；`CanvasNetBridge` 可直接完成与 B 的上下行接线。

```powershell
javac --release 17 -encoding UTF-8 -cp "release/JHotDraw Draw.jar" `
  -d out/classes (Get-ChildItem src/main/java/com/tonghui -Recurse -Filter *.java).FullName
java -cp "out/classes;release/JHotDraw Draw.jar" com.tonghui.canvas.TeachingCanvasApp
```

详细接口与自测见 `docs/A-画布底座.md`。

## 开源说明

JHotDraw 7.6 是第三方开源框架，版权归原作者所有，按 LGPL 或 CC-BY 3.0 许可使用。框架代码不计入课程工作量。详见 `NOTICE.md` 与 `src/documentation/license.html`。
