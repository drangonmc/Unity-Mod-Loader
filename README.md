# Unity 0.5.3 Beta

Minecraft Java 26.2，Java 25。解压 Standalone ZIP 后运行 `Start-Unity.cmd`。服务端模组放在 `standalone-instance/mods/`，Bukkit、Spigot 和 Paper 插件及前置放在启动脚本旁的 `plugins/`。客户端先安装原版 26.2，再运行 `Install-Unity-Client.cmd`。

## 作者原包兼容清单

| 原包 | 0.5.3 实机验收 |
| --- | --- |
| JEI NeoForge 30.42.0.236 | 作者 JAR 和它内嵌的 Mezz Config 0.6.6 在独立 Unity 上启动。两个客户端分别在工作台搜索铁块、打开九格配方、点击 JEI 的转移按钮并拿取成品。服务端核对转移前后数量。 |
| JEI Fabric 30.42.0.236 | 同一份 Unity JAR，另一份世界副本，换用作者的 Fabric 版 JEI，重复同一套双人操作。两个版本各自占用模组 ID `jei`，分两轮验收。 |
| Architectury Fabric 21.2.14 | 在上述两组的专服和客户端初始化。探针调用作者实现的 `GameInstance.getServer()`，核对返回对象就是当前运行的专服。 |
| Jade NeoForge 26.2.10、Simple Voice Chat NeoForge 2.6.22+26.2 | 双端观察到 Jade 的世界内方块提示，打开作者配置页。两端收到语音密钥并完成本机鉴权，使用静默音频设备。 |

每组用两个隐藏窗口中的真实客户端连接本机专服。输入清单各含服务端 98 个模组 JAR、每个客户端 106 个，另有 18 个服务端插件，包括 WorldEdit、WorldGuard、Residence、Dominion、LuckPerms、Vault 和 EssentialsX。测试探针另行装载。数量统计表示共同加载的输入，本轮逐项验证的玩法见上表。

合成前每人背包 18 枚铁锭。转移后服务端数到合成格中 9 枚、背包中 9 枚。每人合成一个铁块，A 把铁块放进共享箱子，B 保留自己的铁块。重启后两名玩家重新进服，客户端和服务端核对双方背包与同一箱子，数量一致。

## 平台行为

- **NeoForge**。接入两类实体/区块追踪分发器和仅追踪实体的分发器、专服 setup 与延迟任务、客户端聊天、八个世界渲染阶段，以及 JEI 涉及的酿造、流体配方展示、堆肥数据、工具提示和物品扩展。分发测试包含同区块、离开追踪范围、实体自身和多个连续载荷。水桶查询返回 1,000 mB 水。
- **名牌与骑乘**。`CanRender` 支持强制显示、隐藏和替换文字。`DoRender` 只作用于主名牌，计分行保留原版位置。乘客的 `rideTick()` 在两端派发 Pre/Post，Pre 取消时跳过实际更新和 Post。这里采用 Unity 的明确行为。锁定的 NeoForge 26.2.0.93 补丁也会包裹计分行，并未包裹乘客的 `rideTick()`。[上游名牌补丁](https://github.com/neoforged/NeoForge/blob/b6c967adb1ed258f36639204cdea70800d198c0f/patches/net/minecraft/client/renderer/entity/EntityRenderer.java.patch) [上游服务端实体补丁](https://github.com/neoforged/NeoForge/blob/b6c967adb1ed258f36639204cdea70800d198c0f/patches/net/minecraft/server/level/ServerLevel.java.patch)
- **Forge**。斧、锹和锄的实际使用支持替换结果与取消，耕地践踏、传送门生成支持放行与拦截。完成 IMC 入队与处理、客户端流体外观接口和模型数据查询。回归使用工具交互、两条 IMC 消息和原版水纹理；大型渲染模组的完整行为仍需逐包验证。
- **Fabric**。Loader 兼容基线升至 0.19.5。对照官方 0.19.3 与 0.19.5，公开与受保护的类型和成员签名均为 207 项。补齐成员级 `@Environment` 处理，初次嵌套求解失败时也会考虑随包 Fabric API 模块。随包 Fabric API 为 0.161.0+26.2。[Fabric Loader 0.19.5 官方发行目录](https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.19.5/)
- **审查回归**。非法权限处理器标识会回退至默认实现并继续收集权限节点。NeoForge 的模组容器、逐文件扫描和整表扫描缓存随会话释放。登录时按服务端登记的配方序列化器逐项校验名称和数字 ID，允许客户端在末尾追加 JEI 展示用序列化器。

## 固定样本扫描

每个平台使用与 0.5.2 相同的 50 个原始 JAR。清零同时要求平台符号与模组描述符通过。JEI NeoForge 的 12 项缺失已清零，另外检查了它直接引用的 1,012 个 Minecraft/Mojang 成员。

| 平台 | 静态清零，0.5.2 → 0.5.3 | 缺失引用，0.5.2 → 0.5.3 |
| --- | ---: | ---: |
| Forge | 33 → 33 / 50 | 281 → 266 |
| NeoForge | 35 → 36 / 50 | 266 → 226 |
| Fabric | 41 → 42 / 50 | 193 → 192 |

三组均无未解释的新增缺失。Evidence 提供两版 JEI 的混装清单、游戏截图、重启前后实际数量、静态扫描与 Top 20、八个适配器从源码或锁定 SDK 重建的散列、四组无 Unity 客户端连接测试与发行 ZIP 解压复验。ForgeConfigAPIPort 的重名类限制、其他游戏版本、正版在线鉴权及公网语音质量均在本版验收范围之外。
