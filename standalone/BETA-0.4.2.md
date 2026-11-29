# Unity 0.4.2 Beta

Minecraft Java 26.2，Java 25。解压 Standalone，运行 `Start-Unity.cmd`。Bukkit、Spigot 和 Paper 插件及作者前置放入启动脚本旁的 `plugins/`，服务端模组放入 `standalone-instance/mods/`。客户端先安装原版 26.2，再运行 `Install-Unity-Client.cmd`。两端使用 Unity 独立加载内核。服内管理员可用 `/unity doctor` 生成诊断；启动失败时可用 `Unity-Diagnostics.cmd` 查看磁盘清单和首批错误。

## 本版作者原包与实际行为

| 平台及原包 | 首启、重启后的两客户端验证 |
| --- | --- |
| Forge · Inventory HUD+ 3.4.34 | 服务端把非快捷栏中的钻石换为青金石，两个真实客户端均在作者的 InventoryOverlay 调用栈内向原版图形提取器提交了对应物品，替换后钻石绘制消失。 |
| NeoForge · Mouse Tweaks 2.31 | 两人同时打开同一只箱子，依次向原版鼠标处理器提交滚轮输入。每次从箱中转移一个绿宝石给操作人，另一客户端和服务端读回相同的数量。 |
| NeoForge · Controlling 26.2.4 和 Searchables 1.0.1 | 打开原版按键设置入口后出现作者的 NewKeyBindsScreen。实际 Searchables 输入框输入 inventory 后，列表收窄，保留匹配项。 |
| Fabric · Zoomify 2.17.0 和 YACL 3.9.7 | 通过客户端发送命令的正常入口执行 `/zoomify`，进入作者的 Zoomify 配置页。测试服安装的同名命令执行数为零，对照命令正常到达服务端。轻量模式使用内置的原版 Fabric 客户端命令模块，完整模式使用官方 Fabric API。 |
| Fabric · Jade 26.2.11 | 完整矩阵中两端分别执行 `/jadec config`，进入作者的配置页。创造标签页分页保留了原版获取标签列表的调用，Jade 的工具提示 Mixin 能命中。 |

完整矩阵的专服含 91 个作者模组、17 个第三方插件，两个客户端各含 99 个作者模组。官方 Fabric API、Unity 测试探针另计。轻量矩阵单独运行相同的 HUD、搜索、滚轮和 Zoomify 用例。每台客户端的图形设备、联机状态与窗口隐藏状态均在测试中确认。账号运行于本地离线回环环境。

首轮滚轮操作使箱内绿宝石从 14 变为 12。关闭进程并重启后，先对照双方背包和服务端箱子，再依次转移至 10。背包中的金锭、损耗 37 的钻石镐和非快捷栏测试物品逐槽核对。

## 客户端适配范围

- Forge HUD 保留原版绘制调用，支持在已接入的原版图层及自定义图层前后插入，设置可见条件或替换图层。已接入相机覆盖、准星、快捷栏整体、效果、Boss 栏、睡眠、演示提示、计分板、消息、标题、聊天和玩家列表。快捷栏内部逐项重排及任意 Forge HUD 扩展仍需独立验证。
- NeoForge 使用上游 ScreenEvent 类，桥接屏幕打开、关闭、初始化、渲染、背景、容器前景、鼠标、按键和字符输入。支持初始化时增删控件、取消按键 Pre、保留原版绘制时间。输入法预编辑和背包效果布局事件尚待接入。按键组合的跨重启保存与全部自定义冲突上下文尚待单独验证。
- Fabric 轻量客户端使用 command-api-v2 3.1.0 的上游回调、调度器及注入器。完整 Fabric API 继续使用整包中的官方实现。MixinExtras 升至 0.5.5，可解析现代 Redirect 的多注入点。默认访问扩展遵循 Fabric 按实际存在成员访问的行为，开发检查可开启 `-Dmc.unity.strictAccessWideners=true`。
- 继承 0.4.1 的 Paper 类型化物品工厂、非法方块数据异常、旧版玩家显隐、Forge 空栈处理及惰性能力失效传播。混装回归中同时执行原有游戏内检查，保留 GriefPrevention 与 JustClaim 的领地覆盖。WorldEdit 7.4.6 是实测编辑器。Lands 可选适配按官方 LandsAPI 7.25.4 核对了方法与权限标志，付费运行插件和 FAWE 均未纳入真机清单。

## 固定样本静态对照

沿用每个平台原有的 50 个作者 JAR，统计扫描中没有缺失符号或描述符问题的样本数。这个指标与上面的运行清单分别核对。Evidence 包的 top20.md 和 top20.json 按受影响 JAR 数列出前后排名及原文件名。

| 平台 | 0.4.1 → 0.4.2 静态清零 JAR | 按 JAR 去重的缺失符号合计 |
| --- | --- | --- |
| forge | 21/50 → 22/50 | 630 → 583 |
| neoforge | 20/50 → 22/50 | 907 → 743 |
| fabric | 21/50 → 21/50 | 941 → 926 |
