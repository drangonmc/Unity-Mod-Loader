# Unity 0.4.5 Beta

适用于 Minecraft Java 26.2 和 Java 25，保持 Unity 独立启动内核。解压 Standalone 后运行 `Start-Unity.cmd`。作者模组放入 `standalone-instance/mods/`，Bukkit、Spigot 和 Paper 插件及其前置放入脚本旁的 `plugins/`。在启动器中安装原版 26.2 后运行 `Install-Unity-Client.cmd` 即可添加客户端配置。管理命令 `/unity doctor` 会异步生成诊断文件。

## 新增原包兼容清单

| 原始发行包 | 本版验证 |
| --- | --- |
| Tom’s Simple Storage 26.2-2.11.3，NeoForge | 两名玩家各在工作台合成 6 根库存线缆，各放置 1 根，连接库存连接器和作者存储终端。两个隐藏窗口均实际渲染作者界面，收发作者网络包。 |
| Tiny Pipes 26.2-7.0.1，NeoForge | 物品管道在游戏 tick 中将源桶的 11 颗绿宝石转入网络旁的箱子。源桶清空，两个终端均显示 11。玩家 A 存入 3 颗、B 取出 1 颗，两端和服务端箱子依次为 14、13。 |
| Fabric API 0.152.1+26.2 | 完整模式在混装存档实际箱子上验证，轻量模式仅安装四个上游生态模块另测。两种模式均验证 BlockApiLookup、ItemStorage、ItemVariant 的事务回滚和提交，FluidVariant 的水类型、实际注册和执行的 Brigadier 参数类型，以及战利品重载回调。两次读取库存均为 13。 |
| 标准 WorldEdit、Residence、Dominion 及既有插件 | 完整矩阵沿用 18 个第三方插件、95 个服务端作者模组和每客户端 103 个作者模组。官方 Fabric API 整包和 QA 探针另计。本版用两个非 OP 客户端复测 Residence 与 Dominion 的六组实地放置。两位主人在自己领地及公共区成功放置，访客越界后方块和手中物品数量保持原值。上版记录另附。[0.4.4 兼容清单](https://github.com/drangonmc/Unity-Mod-Loader/releases/tag/0.4.4-Beta) |

完全关闭两个客户端和专服后重新启动，双方背包逐槽与服务端匹配。重启前两人各有 5 根剩余线缆，B 有 5 颗绿宝石，箱子有 13 颗。重启后拆除中间一段线缆，两个终端均降为 0，服务端箱子仍保留 13；接回线缆后两端重新显示 13。再次交替存取后，箱子仍有 13，A、B 分别持有 1、4 颗，三处合计始终为 18。Evidence 附四张原版客户端终端截图、作者 JAR 散列、实测库存和两轮日志散列。

Refined Storage 的公开 3.2.1 原包标注 MC 26.1.2，本版使用 Tom’s Storage 的库存线缆做 26.2 验收。Tiny Pipes 的专用 RS 电缆仍按其原始依赖条件加载。FAWE 2.16.3 Paper 和 2.16.1 Bukkit 两个原包在本版标准发行物上均触发原生适配器契约拒绝。标准 WorldEdit 适配器缺少 FAWE 的 `WorldNativeAccess.updateBlock` 签名。在另一个使用对应 SDK 编译适配器的隔离实例中，FAWE Bukkit 原包能够启用，两名玩家进服后，FAWE 在 Residence 主人首次写入时返回 `No allowed region`。测试保留了区域限制。FAWE 异步编辑和 Lands 本体尚未通过本版区域验收。

## 事件、资源重载和客户端回归

- 补充面向存储网络的区块能力缓存、方块实体载入回调、按持有者反序列化的附件、条件序列化注册表、缓冲区及作者菜单使用的界面布局方法。Tom’s 原包 262 个类的静态预检从 23 项缺口降至 0。
- 服务端验证 NeoForge 玩家 tick、登录和 `/reload` 数据同步。两个客户端均收到按类型选择的熔炉配方。一次未知条件只隔离相应资源，嵌套在 `not` 中也会跳过。变更数据包标签后，`tag_empty` 与反条件的两条配方交换生效，自定义条件的配方保留。
- Forge HUD 按原版绘制调用和条件分支定位。对两个原版 HUD 方法插入 23 处偏移后再次变换并通过 JVM 类文件验证。轻量 Fabric 混装实例另用两个客户端重测快捷栏、旁观者图层、界面取消、组合键持久化、客户端命令和箱子滚轮操作。
- 在两名客户端的真实终端画面中验证 NeoForge 提示元素收集、渲染前置、背景纹理、NeoForge 组件工厂和 Fabric 自定义提示组件。正常时两类组件都被实际绘制；取消收集后，后续事件与组件绘制均为零；取消渲染前置后，背景和组件绘制均为零。另验证 Fabric 方块染色工厂，轻量命令注册复用官方参数类型注册类与 Mixin 访问器。
- 对 Forge 和 NeoForge 的实际 Brigadier 复制入口分别检验共享子节点、命令重定向和根节点重定向。在Paper API 编译的原始探针插件中，验证 Biome/Fluid 排序与 ordinal 一致，同时启动四个有相互等待的异步任务，均正常完成。用 `javap -constants` 核对 Forge 65.1.5、Unity 0.4.4 和 0.4.5，三者的 `IGNORESERVERONLY` 均为 `SERVER_ONLY`。

## 固定样本复扫

每个平台固定 50 个作者 JAR。表中的清零数表示静态扫描未发现缺失符号或描述符问题，实际玩法覆盖见上方清单。完整差异和按影响 JAR 数排序的 Top 20 收录在 Evidence。

| 平台 | 0.4.4 → 0.4.5 清零数 | 缺失引用数 |
| --- | --- | --- |
| forge | 32/50 → 32/50 | 402 → 358 |
| neoforge | 31/50 → 31/50 | 616 → 537 |
| fabric | 30/50 → 30/50 | 713 → 686 |
