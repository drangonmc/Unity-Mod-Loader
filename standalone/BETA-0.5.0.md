# Unity 0.5.0 Beta

Unity 是 Minecraft Java 26.2 的独立模组加载器，运行需要 Java 25。解压 Standalone ZIP 后运行 `Start-Unity.cmd`。服务端模组放入 `standalone-instance/mods/`，Bukkit、Spigot 和 Paper 插件及其前置放入脚本旁的 `plugins/`。客户端先安装原版 26.2，再运行 `Install-Unity-Client.cmd`，在启动器中选择脚本提示的配置及游戏目录。

## Fabric

本版使用 Fabric API **0.161.0+26.2**。需要官方完整实现时，在服务端和客户端模组目录放入同一个作者原包。原包包含 44 个模块，SHA-256 为 `e5b858ceb13290c274e31cb888ff5a1a40cb91067e7ffab0b5b775aec51e216a`。升级整合包时，应同时核对单独安装的 Fabric 模块及重复的旧版本。[Fabric 官方 Maven](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.161.0%2B26.2/)

轻量模式内置配方同步。双方按已注册的配方序列化器协商，在进服和数据包重载后更新客户端配方列表；客户端可通过事件和 `FabricRecipeAccess.getSynchronizedRecipes()` 查询。轻量模式中的方块查询、物品与流体传输、战利品回调使用对应版本的四个官方模块。源码中的 `standalone/ecology-modules.json` 列出四个 JAR 的名称和散列。实测覆盖侧面查询、流体变体、事务回滚及提交，以及重载时再次收到战利品回调。

## 游戏事件与配置

| 场景 | 本版行为与验收 |
| --- | --- |
| 邻居通知 | Forge 和 NeoForge 共享一次邻居通知的取消状态和方向集合。六个方向上的测试方块记录实际传播，覆盖两参、带 Orientation 及排除方向的入口。取消可阻止整次更新，单侧过滤保留其余方向的原版顺序。原版邻居更新入口没有强制红石参数，此路径的 forceRedstoneUpdate 取 false。 |
| 配置 | 运行时 TOML 热重载按值及类型校验。修改注释空格、改写和删除注释均能加载；越界值保留上次有效配置。主动保存 COMMON 配置后没有额外 Reloading 回调，SERVER 自存后两个客户端都收到新值。 |
| Forge | 接通 FinalizeSpawn、BreakSpeed、LivingDeathEvent、LevelTickEvent.Pre/Post；四参 ModConfig、ModContainer.addConfig 及注册表键和条目视图可用于作者模组。实测在真实服务端拦截生成、取消死亡、核对挖掘坐标并从注册表读取木棍。 |
| NeoForge 实体与物品 | 支持多部件实体的跟踪、按 ID 和碰撞箱查找及移除；接通丢弃、拾取前后、效果应用、移除、到期和玩家容器开关。可取消、强制拾取及容器开关计数有专项记录。 |
| NeoForge 客户端 | 接入聊天及 Boss 血条覆盖层、粒子提供者、流体模型注册及 FluidTintSource，以及固定语料使用的 ClientHooks 提示组件方法。双客户端验证了聊天绘制、Boss 条取消、真实粒子提供者调用，并从实际烘焙的水模型读回 `ff3f76e4`。ClientLifecycleEvent 父类监听器能收到停机事件。 |
| 数据包 | 同一资源 ID 可关联多个已知原包内容散列。两份已知内容分别命中规则；高优先级包中的第三份内容保留。 |

## 两人联机与存档

完整模式使用两名图形客户端和同一个回环专服。专服清单包含 96 个上游 JAR，客户端各 104 个，含依赖与 API；另有 18 个上游插件。测试探针单独安装。双方合成并放置 Tom’s Simple Storage 电缆，Tiny Pipes 从源桶转运绿宝石，双方终端与服务端箱子的库存依次为 11、14、13。重启恢复 13 和两人背包。随后切断电缆，两端终端均显示 0，箱内仍有 13；接回电缆恢复库存。轻量模式另用 Forge Mouse Tweaks 原包验证两人滚轮取物，箱子首轮从 14 变为 12，重启读回 12 后取至 10。

独立 Evidence 归档包含两个模式的首轮与重启记录、原包散列、截图、原版客户端直连结果、固定语料扫描、独立构建散列、六个随包适配器的逐字节重编校验及发行 ZIP 解压复验。实机验收环境为 Windows 本机回环和离线测试账号。

## 固定语料对照

每个平台固定扫描 50 个原始 JAR。表中“清零”同时要求缺失符号与描述符错误为零。运行兼容范围以对应实机记录为准。

| 平台 | 0.4.6 → 0.5.0 静态清零 | 缺失引用数 |
| --- | ---: | ---: |
| Forge | 33 → 33 / 50 | 325 → 299 |
| NeoForge | 31 → 31 / 50 | 516 → 459 |
| Fabric | 30 → 33 / 50 | 674 → 654 |

Fabric 版 JEI 和 Puzzles Lib 的 Fabric API 最低版本约束已满足，固定语料仍列出 13 和 109 项缺失引用。完整模式按上游模块实际加载的 API 面可能与轻量静态结果不同。NeoForge 的 ClientHooks 覆盖本批语料所需的提示组件方法。WorldGuard 在本机回归中报告 SQLite 资料缓存使用内存回退；本版测试未覆盖 FAWE 原生写入和公网在线模式。

