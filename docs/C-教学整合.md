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
| ui.QuestionPanel | 教师发布 QUESTION 后显示右侧聊天栏，学生按题号提交 ANSWER；教师看到全部回答，学生只看到自己的消息。 |
| net.TeachingServer、TeachingClient | 普通绘制需校验权限。文字答案只送教师处理，不赋予画布编辑权限。联调时同时更新两端。 |
| ui.SlideImport、FileImport、OfficeConvertWorker | 转换在后台线程执行。PDF 直接由 PDFBox 渲染；Word 和 PowerPoint 复用启动时后台预热的常驻 Office 进程，失败时切换 WPS。 |
| canvas.TeachingCanvas、PageLayers | 每页独立 Drawing，固定题图和课件背景，将全部页面导出为静态 PPTX/PDF/Word，或输出当前页 PNG。教师页码变化通过 sendPage 同步。 |

## 交接检查

2026 年 12 月 17 日，Windows 本机重新编译并运行相关回归测试，均通过。WorkspaceTest 覆盖导出格式入口、撤销重做和移除打开工程；OutputTest 覆盖多页 PPTX/PDF/Word、当前页 PNG 和写入中断；PageLayersTest 覆盖图层顺序与导出；RoomTest 使用两页课件完成一名教师、三名学生的本机 Socket 测试，覆盖只读作答、授权回收、同步翻页和批注。这不是四台电脑的联网结果。

- 与 A 核对图片、分页、图层和工程格式；与 B 核对 QUESTION、ANSWER、LAYERS 及当前成员列表格式。保留双方已有公共契约。
- 本机验证不覆盖真实 Wi-Fi、不同 DPI、另一台教师机的 Office 兼容性。WPS 回退路径单独验收。
- 已有局限：静态课件和导出的多页文档无动画，导出文件不能重新导入编辑；PNG 只保存当前页；断线后需手动重入。Windows 测试包不是安装程序。
- 合并前检查 `git status -sb`，只提交源码、测试和文档，构建输出留在 out。
