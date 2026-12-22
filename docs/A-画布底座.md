# A 部分：画布底座

> 对应 P1：JHotDraw 改造与画布集成。代码位于 `src/main/java/com/tonghui/canvas/`，
> 依赖 B 冻结的 `com.tonghui.contract.CanvasService` / `Operation`。

## 一、交付内容

| 能力 | 实现 |
| --- | --- |
| 画布内核 | 复用 JHotDraw `DefaultDrawing` / `DefaultDrawingView` / `DefaultDrawingEditor`，课堂图形增加旋转属性 |
| 图形/直线/文本/图片 | `CreationTool`、`TextAreaCreationTool`、`ImageTool` + 直接 API |
| 选择/移动/缩放/旋转/删除 | `SelectionTool` 八向缩放手柄 + `RotateHandle`；矩形/椭圆/文本/图片绕中心真正旋转 |
| 文本与字体 | 自动选择系统可用中文字体（微软雅黑 / Noto Sans SC / 黑体），支持中文输入与显示；新建文本从空内容开始，默认不显示文字框，输入框初始为一行宽；选中后再次单击或双击即可编辑；工具栏“文字框”开关可切换外框显示 |
| 图层顺序 | 右侧图层面板显示当前页层级；支持置顶、上移、下移、置底，并与撤销/重做、远端同步 |
| 自适应画布 | 按可用区域自动缩放，窗口变化后重新铺满画布区域 |
| 滚轮缩放 | 鼠标滚轮以指针位置为中心缩放 20%–500%，放大后可用滚动条平移 |
| 撤销/重做 | `UndoRedoManager`；新增/删除/旋转显式注册 `UndoableEdit` |
| 多页 | 每页一个 `DefaultDrawing`，`newPage()` / `gotoPage()` |
| 多格式导出 | 将全部页面渲染为 16:9 静态图片并写入多页 `.pptx`、`.pdf` 或 `.docx`；PNG 导出当前页 |
| 只读 | `setEditable(false)` 禁用视图鼠标输入、全部编辑控件并阻止编辑 API |
| 操作同步 | 本地变更生成 `ADD` / `UPDATE` / `DELETE` / `CLEAR` Operation |

## 二、对外入口

`TeachingCanvas` 同时是 `JPanel` 和 `CanvasService`：

```java
TeachingCanvas canvas = new TeachingCanvas();
frame.add(canvas);

canvas.addListener(op -> net.send(op));   // B 接收本地操作
canvas.setEditable(false);                 // 只读
canvas.addImageFigure(file, 0);            // 题目图 / PPT 页
canvas.newPage();                          // 新建页
canvas.gotoPage(0);                        // 翻页
canvas.save(new File("lesson.pptx"));      // 导出多页 PPTX
canvas.save(new File("lesson.pdf"));       // 导出多页 PDF
canvas.save(new File("lesson.docx"));      // 导出多页 Word
canvas.save(new File("page.png"));         // 导出当前页 PNG
canvas.exportPng(new File("page.png"));    // 导出当前页
```

额外 API：`addRectangle`、`addEllipse`、`addLine`、`addText`、`deleteSelection`、
`undo`、`redo`、`rotateSelection`、`bringSelectionToFront`、`bringSelectionForward`、
`sendSelectionBackward`、`sendSelectionToBack`、`setTextBorderVisible`、`currentPage`。

如果 C 只想做最少的接线，可以直接复用 `CanvasNetBridge`：

```java
CanvasNetBridge bridge = CanvasNetBridge.connect(canvas, net);
// 本地操作 -> net.send；远端操作 -> canvas.applyRemote
// 成员列表、权限、翻页等事件仍由 C 自己注册 NetListener 处理
bridge.close(); // 停止转发
```

## 三、Operation 载荷

`Operation.json` 使用扁平 JSON，关键字段：

| 字段 | 含义 |
| --- | --- |
| `page` | 页码，从 0 开始 |
| `shape` | `rect` / `ellipse` / `line` / `text` / `image` |
| `x` `y` `w` `h` | 图形边界 |
| `x1` `y1` `x2` `y2` | 直线端点（直线专用） |
| `text` | 文本内容 |
| `stroke` / `fill` | `#AARRGGBB` 或 `none` |
| `sw` | 线宽 |
| `data` | 图片 Base64（仅新增或图片变化时携带） |
| `rot` | 旋转角度（度，逆时针为正；矩形/椭圆/文本/图片专用） |
| `order` | `Z_ORDER` 图层顺序，逗号分隔的图形 id，按“上层 → 下层”排列 |

类型：`ADD` 新增、`UPDATE` 更新、`DELETE` 删除、`CLEAR` 清空当前页、
`Z_ORDER` 调整当前页图层顺序。
B 只透传 `json`，不解析；C 通过 `net.addListener(...)` 的
`onRemoteOperation` 调用 `canvas.applyRemote(op)` 即可。

## 四、构建与自测

```powershell
# 编译 A + B + 契约
javac --release 17 -encoding UTF-8 -cp "release/JHotDraw Draw.jar" `
  -d out/classes (Get-ChildItem src/main/java/com/tonghui -Recurse -Filter *.java).FullName

# 运行 A 的独立界面
java -cp "out/classes;release/JHotDraw Draw.jar" com.tonghui.canvas.TeachingCanvasApp

# A 冒烟测试
javac --release 17 -encoding UTF-8 -cp "out/classes;release/JHotDraw Draw.jar" `
  -d out/test-classes (Get-ChildItem src/test/java/com/tonghui/canvas -Recurse -Filter *.java).FullName
java -cp "out/classes;out/test-classes;release/JHotDraw Draw.jar" com.tonghui.canvas.CanvasSmokeTest

# A+B 真实 Socket 端到端（教师画布 -> Socket -> 学生画布）
javac --release 17 -encoding UTF-8 -cp "out/classes;release/JHotDraw Draw.jar" `
  -d out/test-classes (Get-ChildItem src/test/java/com/tonghui -Recurse -Filter *.java).FullName
java -cp "out/classes;out/test-classes;release/JHotDraw Draw.jar" com.tonghui.canvas.CanvasNetE2ETest
```

当前验证结果：A 冒烟测试 `PASS`（含中文显示、旋转同步、图层顺序、只读拦截、
`CanvasNetBridge` 回声测试）；A+B 真实 Socket 端到端 `PASS`（新增/图层/旋转/删除）；
B 网络自测 `PASS=29 FAIL=0`。

## 五、已知边界

- 撤销栈按当前页维护，切页后该页撤销历史会清空；需要跨页撤销时再扩展。
- 矩形/椭圆/文本/图片的旋转以 `rot` 字段同步；直线直接同步两个端点，
  因此直线旋转无需额外字段。旋转后的选择框是外接矩形，八向缩放手柄仍可正常缩放。
- 图片同步使用 Base64，适合课堂小图；大图/PPT 页建议后续改为共享文件或分块传输。
- 保存与另存为按扩展名导出静态 `.pptx`、`.pdf`、`.docx` 或当前页 `.png`。多页文档每页是白板完整画面，不支持在程序中重新打开或编辑导出对象。
- 当前未提供“组合/取消组合”工具按钮；底层 JHotDraw 组合对象能力保留，
  如课堂流程需要可再补 `GROUP` / `UNGROUP` Operation。
