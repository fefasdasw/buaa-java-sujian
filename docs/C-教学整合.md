# C 模块交接：课堂界面与教学整合

对应代码 6402c76。范围为调整后方案 P4、P5，仅教学版。入口是 Swing JFrame，不是旧版 Draw 示例。课堂操作见 [用户手册](C-用户手册.md)，现场验收见 [演示稿](C-答辩演示.md)。

## 从仓库根目录运行

Windows PowerShell，JDK 17 或更新版本，编译目标 Java 17。保留仓库内 release/JHotDraw Draw.jar。命令逐行执行，编译报错先停止。

```powershell
$src = (Get-ChildItem src/main/java/com/tonghui -Recurse -Filter *.java).FullName
javac --release 17 -encoding UTF-8 -cp "release/JHotDraw Draw.jar" -d out/classes $src
$cp = "out/classes;release/JHotDraw Draw.jar"
java -cp $cp com.tonghui.ui.TonghuiApp
```

关闭窗口后，在同一终端测试。RoomTest 会创建本机临时监听端口与四个 Swing 实例。无参数运行跳过 PPT；完整测试需自备恰好两页的 .pptx，放在 out/课堂验收.pptx。该目录为本机构建输出，不随 Git 分发。

```powershell
$tests = (Get-ChildItem src/test/java/com/tonghui -Recurse -Filter *.java).FullName
javac --release 17 -encoding UTF-8 -cp $cp -d out/classes $tests
java -cp $cp com.tonghui.ui.WorkspaceTest
java -cp $cp com.tonghui.canvas.OutputTest
java -cp $cp com.tonghui.canvas.PageLayersTest
java -cp $cp com.tonghui.ui.RoomTest out/课堂验收.pptx
```

每个测试应打印 PASS 并正常退出。需要 Windows 便携版时，使用含 jpackage 的 JDK 执行 `./tools/package-test.ps1`，按输出路径取 TonghuiTest.zip。保持教师和学生包版本一致。

## 修改入口与边界

| 位置（com.tonghui 下） | 职责与排查路径 |
| --- | --- |
| ui.TonghuiApp、MainFrame、Workspace | 启动、菜单、图层显隐和工具栏。Workspace 依赖画布的 BorderLayout；调整画布布局后重跑小窗口测试。 |
| ui.RoomBar | 接入 B 的 SocketNetService，串行发送，网络回调切回 Swing EDT。课堂窗口使用自己的转发监听，不能再重复接 CanvasNetBridge。 |
| ui.QuestionPanel | 教师发布 QUESTION，学生按题号提交 ANSWER。教师按连接编号更新便签，前六张与题目同页，更多答案续页。 |
| net.TeachingServer、TeachingClient | 普通绘制需校验权限。文字答案只送教师处理，不赋予画布编辑权限。联调时同时更新两端。 |
| ui.SlideImport | SwingWorker 在后台调用 Windows PowerShell 和 Office，将静态页交给画布。当前不是立项书中计划的 LibreOffice / POI 路径。 |
| canvas.TeachingCanvas、PageLayers | 每页独立 Drawing，固定题图和课件背景，保存页面与图层，输出完整 PNG。教师页码变化通过 sendPage 同步。 |

## 交接检查

2026 年 12 月 13 日，Windows 本机重新编译并运行上述四项测试，均通过。WorkspaceTest 覆盖保存重开与撤销重做；OutputTest 覆盖整页 PNG 和写入中断；PageLayersTest 覆盖图层顺序与持久化；RoomTest 使用两页课件完成一名教师、三名学生的本机 Socket 测试，覆盖只读作答、授权回收、同步翻页、批注与重开。这不是四台电脑的联网结果。

- 与 A 核对图片、分页、图层和工程格式；与 B 核对 QUESTION、ANSWER、LAYERS 及当前成员列表格式。保留双方已有公共契约。
- 本机验证不覆盖真实 Wi-Fi、不同 DPI、另一台教师机的 Office 兼容性。WPS 回退路径单独验收。
- 已有局限：静态课件无动画；断线后手动重入；本地工程重开不恢复在线会话。Windows 测试包不是安装程序。
- 合并前检查 `git status -sb`，只提交源码、测试和文档，构建输出留在 out。
