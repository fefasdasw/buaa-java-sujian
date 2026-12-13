# 同绘课堂 · 教学画布

北京航空航天大学《面向对象程序设计》课程项目。基于 Java 17、Swing 和 JHotDraw 7.6，支持教师和学生在局域网内同步查看画布、作答和批注。

## 当前进度

| 模块 | 当前状态 |
| --- | --- |
| A · 教学画布 | 已提供绘图、文本编辑、多页、撤销与重做、工程保存和 PNG 导出等画布功能。 |
| B · 网络与权限 | 已提供局域网房间、画布操作广播与回放、成员管理和授权控制。 |
| C · 界面与教学整合 | 已完成 Swing 教师端和学生端的整合，支持题图发布、便签作答、点名限时授权、PPTX 同步翻页与分页面批注，以及独立帮助窗口。已修复编辑后立即切页时旧页更新漏发的问题。 |

## 主要功能

- **局域网课堂**：教师创建课堂并查看本机 IPv4 地址，学生通过 IP 和端口加入。教师可查看在线学生，新加入的学生会收到已有画布内容。
- **课堂权限**：学生默认只读。教师可点名限时授权、手动收回权限，或切换为全员可画。
- **题目与作答**：教师发布 PNG 或 JPEG 题图，学生在只读状态下也能提交文字答案。同一学生再次提交会更新原便签。
- **PPT 放映**：教师导入 `.pptx` 静态页并控制翻页，学生自动跟随，各页独立保存批注。
- **白板与文件**：支持绘图、文本、图层、撤销与重做，工程可保存为 `.thui` 并重新编辑，也可将当前页导出为 1280×720 PNG。
- **离线帮助**：从「帮助 → 使用说明」或按 `F1` 打开独立帮助窗口，按 `Esc` 关闭。

## 快速开始

使用 Windows PowerShell 和 JDK 17 或更高版本。在仓库根目录执行：

```powershell
$src = (Get-ChildItem src/main/java/com/tonghui -Recurse -Filter *.java).FullName
javac --release 17 -encoding UTF-8 -cp "release/JHotDraw Draw.jar" -d out/classes $src
java -cp "out/classes;release/JHotDraw Draw.jar" com.tonghui.ui.TonghuiApp
```

### 开始一堂课

1. 教师点击「创建课堂」，使用默认端口 `9527`，记下课堂窗口中显示的 IPv4 地址。
2. 学生点击「加入课堂」，输入昵称、教师 IP 和同一端口。跨电脑测试时，两端连接到允许设备互访的局域网。同一台电脑开多个窗口时，教师 IP 填 `127.0.0.1`。
3. 教师可发布题目、点名授权，或在底栏导入 PPT。教师端导入 PPT 时调用本机 PowerPoint，也会尝试 WPS。学生端查看课件无需安装 Office。
4. 课堂结束前，使用 `Ctrl+S` 保存工程，或使用 `Ctrl+E` 导出当前页。

### Windows 便携测试包

在装有 `jpackage` 的 JDK 环境下，从仓库根目录运行 `./tools/package-test.ps1`。脚本输出 `TonghuiTest.zip` 的路径。完整解压后双击 `TonghuiTest.exe`，测试包已包含 Java 运行时。

## 源码与文档

| 模块 | 位置 | 说明 |
| --- | --- | --- |
| A · 教学画布 | `src/main/java/com/tonghui/canvas/` | [画布底座](docs/A-画布底座.md) |
| B · 网络与权限 | `src/main/java/com/tonghui/net/` | [网络与权限](docs/B-网络与权限.md)、[协议与时序](docs/B-协议与时序.md) |
| C · 界面与教学整合 | `src/main/java/com/tonghui/ui/` | [开发交接与测试命令](docs/C-教学整合.md) |
| 公共接口 | `src/main/java/com/tonghui/contract/` | [B、C 对接示例](docs/B-C对接示例.md) |
| 上游绘图库 | `src/main/java/org/jhotdraw/` | JHotDraw 7.6 框架源码和示例 |

课堂操作和故障排查见[用户手册](docs/C-用户手册.md)。现场流程和跨机验收清单见[答辩演示](docs/C-答辩演示.md)。

## 开源说明

JHotDraw 7.6 是第三方开源框架，版权归原作者及贡献者所有。框架代码不计入课程工作量。许可详见 [第三方声明](NOTICE.md)与 [JHotDraw 许可证](src/documentation/license.html)。
