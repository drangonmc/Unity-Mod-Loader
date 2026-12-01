# Unity 0.4.6 Beta

Minecraft Java 26.2，Java 25，Unity 独立启动内核。解压 Standalone 后运行 `Start-Unity.cmd`。将作者模组放入 `standalone-instance/mods/`，将 Bukkit、Spigot、Paper 插件和作者前置放入启动脚本旁的 `plugins/`。需要模组内容的客户端先安装原版 26.2，再运行 `Install-Unity-Client.cmd`。

## 原版客户端直连

在本地离线回环服务器上使用 Mojang 原始配置、游戏 JAR 和库启动 `net.minecraft.client.main.Main`。Windows 私有桌面中运行的原版客户端分别进入空服、只装 DeathCoords 的插件服以及只装服务端配方监听模组的两组服务器。在每组中均收到重载前后的聊天标识。0.4.5 空服拒连可在同一原版客户端上复现；0.4.6 的必需内容对照服仍然拒绝缺少作者模组的客户端。

配方内容使用可选协商通道。在原版与 Unity 客户端同时在线的测试中，实际发包入口依次记录了下表的累计数。

| 操作 | 原版客户端 | Unity 客户端 |
| --- | ---: | ---: |
| 双方进服，监听器未请求配方 | 0 | 0 |
| 请求熔炉配方并重载 | 0 | 1 |
| 改回空集，再次重载 | 0 | 1 |

服务器在没有合格接收者时跳过配方列表构造。旧登录协议的 256 个可选名额优先供模组声明的通道使用；名额全部占满时省略内置配方服务的可选通告。

## 本版修复与实测

| 审查项 | 修改及验证 |
| --- | --- |
| 能力缓存 | 每 20 个服务端 tick 清理已入队的弱引用。替换同一位置的箱子方块实体、保持方块状态不变时，下次查询取得新实例；移除该实例再次触发失效。测试将专用监听引用入队，随后从真实 tick 验证坐标桶已回收。 |
| 轻量 Fabric 动态染色 | 原版区块渲染器使用 Fabric 动态工厂计算 tint index。两名真实客户端在首轮和重启后都绘出了绿色、品红色测试方块，渲染器返回值及截图像素均核对。完整 Fabric API 使用上游自己的染色钩子。 |
| Mixin 打包 | 主 JAR 保留实际启用的 rendering 提示组件 Mixin，已剔除 resource-loader 中引用缺失 PackTooltipComponent 的同名类。 |
| 自定义工具 | ItemStack 查询委托给 Item 实例，分别验证 Forge 和 NeoForge 的扳手覆写、剑的横扫能力、Forge 五种原版工具的挖掘动作，以及普通物品的反例。 |
| 数据条件 | 使用当前这次资源重载的注册表解析标签。对群系、附魔、伤害类型分别验证仅含缺失可选条目和含真实条目的标签，并在同服热重载后核对配方交换及重启结果。Tiny Pipes 原包仍有六条无条件可选配方和一个调试掉落表，保留了七条由资源 ID、原文件散列和产物注册状态限定的声明式规则。 |
| IMC 与邻居通知 | 两个独立 NeoForge 探针分别在 enqueue 阶段直接及延迟发送，process 阶段按发送者、过滤条件和单次消费核对。原版邻居更新进入 NeoBus，普通更新收到六个方向，排除西侧的更新收到五个方向，并验证该路径的取消。 |
| 公共 API | 对齐了 Forge、NeoForge 的公共 Tags，验证实际铁锭标签。验证 ModConfigSpec 写入、保存后重新启动读回、修正通知，查询本模组和跨平台模组的文件信息，并从 AddPackFindersEvent 提供的包读到真实配方。两名客户端的正常关闭均触发 ClientStoppingEvent。 |

## 作者原包与既有混装

Forge 版 Mouse Tweaks 26.2-2.31 的预检缺口从 5 降到 0。在轻量 Fabric 混装中换入作者 Forge 原包，两人打开同一箱子依次滚轮取走绿宝石。首轮 14 → 12，重启先读回 12，再操作至 10，并核对两人的背包。扩充的 Forge 屏幕接口覆盖 Closing、KeyPressed、MouseDragged 和 MouseScrolled。

在完整混装中保留 Tom’s Simple Storage、Tiny Pipes、原有模组和 18 个第三方插件。两人实际合成并放置库存线缆，Tiny Pipes 从源桶转运 11 颗绿宝石；双方终端和服务端箱子均经历 11 → 14 → 13。重启后读回管道、网络和双方背包，断开线缆时两个终端均显示 0、箱子保持 13，接回后均恢复为 13。

## 固定 150 个作者原包的复扫

每个平台沿用同一组 50 个顶层 JAR。清零表示扫描范围内没有发现缺失符号或描述符错误。玩法实测范围列在上文，单个项目的剩余符号和完整 Top 20 见 Evidence。

| 平台 | 0.4.5 → 0.4.6 静态清零数 | 缺失引用数 |
| --- | --- | --- |
| forge | 32/50 → 33/50 | 358 → 325 |
| neoforge | 31/50 → 31/50 | 537 → 516 |
| fabric | 30/50 → 30/50 | 686 → 674 |

| 指定原包 | 平台 | 0.4.5 → 0.4.6 缺失项 |
| --- | --- | --- |
| Mouse Tweaks 2.31 | forge | 5 → 0 |
| Collective 8.67 | forge | 31 → 24 |
| JEI | neoforge | 21 → 19 |
| Jade | neoforge | 14 → 12 |
| Balm | neoforge | 68 → 65 |
| Puzzles Lib | neoforge | 147 → 143 |

## 验收与后续里程碑

Evidence 提供原版客户端新旧对照、同服逐玩家发包计数、两组双端操作与重启记录、真实渲染截图、目标模组剩余符号以及发行 ZIP 解压验收。CI 入口为 `standalone/tests/reference/review46/vanilla_ci.py`。仓库工作流面向预置 Java 25、官方游戏资源、NeoForge SDK、测试插件与已同意 EULA 的 Windows 自托管测试机。

0.5.0 里程碑仍包括其余群系修饰器、粒子提供者、生物效果事件、多部件实体，以及 Spigot 命令发送接口、SQLite 驱动可见性和 FAWE / Residence 原生写入契约。FAWE 区域编辑仍待正式验收。
