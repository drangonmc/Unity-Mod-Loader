# Unity Mod Loader 1.0.0

**Minecraft Java 版 26.2 · JDK 25 · Forge、NeoForge、Fabric 和 Bukkit/Paper 混装**

Unity 使用自己的启动入口、模组发现与加载流程。它提供三套模组平台的兼容接口和服务端插件桥接。1.0.0 的目标是让经过验证的轻量模组和插件在同一个世界运行。完整 SDK 行为、任意整合包和所有插件事件仍有缺口。

[下载完整运行包](https://github.com/drangonmc/Unity-Mod-Loader/releases/download/1.0.0/Unity-1.0.0-Standalone.zip) · [校验文件](https://github.com/drangonmc/Unity-Mod-Loader/releases/download/1.0.0/SHA256SUMS) · [源码](https://github.com/drangonmc/Unity-Mod-Loader/releases/download/1.0.0/Unity-1.0.0-Source.zip) · [验收证据](https://github.com/drangonmc/Unity-Mod-Loader/releases/download/1.0.0/Unity-1.0.0-Evidence.zip)

## 如何开始

1. 确认 `java -version` 显示 Java 25。把 Standalone ZIP 完整解压到独立目录，保留主程序、`libraries/`、`sources/` 和启动脚本。首次使用请新建测试世界，迁移前先备份原存档。
2. Windows 运行 `Start-Unity.cmd`。使用 Shell 时运行 `sh Start-Unity.sh`。首次启动会准备官方 26.2 服务端文件，按屏幕提示阅读和处理 Minecraft EULA。已有官方服务端包时可传入 `--server-jar` 和文件路径。
3. 把适用于服务端的原包和依赖放在 `standalone-instance/mods/`，把 Bukkit/Paper 插件放在解压根目录的 `plugins/`。只在客户端使用的渲染模组请留在客户端。保留作者的原始文件，检查所需的依赖版本和运行端。
4. 客户端先用启动器安装官方 26.2，再运行 `Install-Unity-Client.cmd` 或 `sh Install-Unity-Client.sh`。可把启动器根目录作为第一个参数。新建一个使用 `unity-standalone-1.0.0-26.2` 的配置，指定独立游戏目录，例如 `standalone-client/`，把客户端模组放入该目录的 `mods/`。
5. 如果启动失败，先看控制台首个加载错误和 `logs/latest.log`，或运行 `Unity-Diagnostics.cmd`、`sh Unity-Diagnostics.sh`。请保留错误中的方法签名和原包版本，分享日志前移除个人路径及账号信息。

普通开服和客户端安装只需 JDK。可选的示例与 Fabric API 安装脚本还需要 Python 3。官方游戏、测试用第三方模组、插件和验收存档由各自的持有者提供，不随运行包分发。

## 本版实测

| 组合 | 服务端模组 | 每客户端模组 | 第三方插件 | 结果 |
| --- | ---: | ---: | ---: | --- |
| 固定混服 | 108 | 116 | 18 | 两个客户端完成存取、回滚、拆线、抢取和重启读盘 |
| 加入三个平台的轻量原包与客户端渲染模组 | 111 | 121 | 18 | 相同操作与存档核对通过 |
| 再加入 Lithium | 112 | 122 | 18 | 默认碰撞改写冲突，使用下方公开配置后通过 |

每个混服组合还使用一个测试观察插件和每端一个客户端观察程序。它们不提供机器能力。测试结束后，独立读取存档得到 96 枚紫水晶碎片、137 个青金石、72 枚金粒，与初始总量一致。测试覆盖本机 Windows 回环连接、离线测试身份和真实 GPU 客户端。

**已知冲突**　Lithium 0.25.3 与本组合的 Mob Collision Off 都会改写实体碰撞路径。两者同时保留时，本次在服务端和两个客户端各自的 `config/lithium.properties` 使用了 `mixin.entity.collisions.movement=false`。这会关闭该项优化。Unity 不会自动写入此设置。Sodium 与 Sodium Extra 对照使用官方 Fabric API 0.161.0+26.2，服务端及客户端保持对应模块一致。

## 覆盖范围

- 固定的三个 Top 50 列表共 150 个样本位置，135 个静态检查无缺失引用，较 0.7.2 增加 7 个。缺失引用从 145 降至 83。三个列表有重复原包，静态结果不等于成功启动数量。
- Forge 65.1.5 的 40 项、NeoForge 26.2.0.93 的 175 项选定上游测试，分别在参考实现与 Unity 通过。Fabric 轻量模式覆盖物品与流体变体、容器、事务、消息和部分游戏事件。
- Bukkit 桥接表列出 124 条事件路径。固定混服还有 23 种订阅事件未验证，例如生物转化、结构生长、踢出玩家和创造模式物品栏。领地、经济和存档类插件需按实际玩法另行验收。
- WorldEdit 7.4.6 的楼梯朝向、箱子物品、复制粘贴、撤销重做和重启读回已与 Paper 对照。WorldGuard 7.0.19 的 SQLite 档案缓存已做停服重启检查。

查阅[兼容清单和明确边界](standalone/tests/reference/release100/AUDIT.md)、[维护与复验](MAINTENANCE.md)、[第三方组件](NOTICE.md)和[历史版本](https://github.com/drangonmc/Unity-Mod-Loader/blob/main/archive/README.md)。遇到声明冲突或缺少必要接口时，Unity 会给出诊断。生产代码不按第三方模组或插件名称放行。

## 0.7.2 Beta 历史候选

Minecraft 26.2 · Java 25 · 本地测试候选

本版扩充 Forge 和 NeoForge 的游戏事件、注册表、条件和数据映射，以及 Fabric 轻量模式的消息、事务和存储接口。固定 150 个原包中的静态无缺失样本由 118 个增加到 128 个。运行前请备份世界。

将 Standalone ZIP 完整解压。保留 `libraries/` 和 `sources/`。在 Windows 运行 `Start-Unity.cmd`，Shell 环境使用 `Start-Unity.sh`。服务端模组放 `standalone-instance/mods/`，插件放根目录 `plugins/`。客户端安装脚本要求已有 MC 26.2 原版环境。首次启动须自行处理 Minecraft EULA。核心 JAR 不能单独运行。

[兼容清单与已知问题](standalone/tests/reference/review72/AUDIT.md) · [测试范围](standalone/tests/reference/review72/review-status.tsv) · [维护索引](MAINTENANCE.md) · [第三方组件](NOTICE.md)

108 模组和 18 插件的两轮双客户端测试已通过，独立读盘数量守恒。Lithium NeoForge 的旧访问规则仍会阻断启动，Sodium Extra 还有加载器版本限制。本版支持已验证的子集，未打正式标签。

## 0.7.1 Beta 历史候选

Minecraft 26.2，Java 25。支持经过验证的 Forge、NeoForge、Fabric 和 Bukkit/Paper 子集。此候选用于隔离测试，请先备份世界。完整官方 API 尚未通过行为验收，未创建正式标签。

将 Standalone ZIP 整体解压。保留主程序旁的 `libraries/`、`sources/` 和脚本。Windows 运行 `Start-Unity.cmd`，其他系统可从 `Start-Unity.sh` 开始。默认实例目录为 `standalone-instance/`，服务端原包放 `standalone-instance/mods/`，插件放发行包根目录的 `plugins/`。首次开服需按提示处理 Minecraft 的 EULA。客户端使用 `Install-Unity-Client` 脚本并保留本地 26.2 原版环境。独立运行库不能只复制核心 JAR。

本版主要改动包括库存写入与回滚、跨平台取消、插件预登录、重载标签、类变换校验和独立依赖分发。两个隐藏客户端、108 个服务端模组及 18 个原插件通过本地事务与重启用例。仍有 70 类未验证的插件事件和一条 Tiny Pipes 调试物品战利品表错误。

[本版验收与边界](standalone/tests/reference/review71/AUDIT.md) · [审查处置表](standalone/tests/reference/review71/review-status.tsv) · [维护索引](MAINTENANCE.md)

## 0.7.0 Beta 历史候选

Minecraft 26.2，Java 25。新增 Forge 流体容器和通用工具、NeoForge 流体配方与条件、网络编解码及 Fabric 轻量查询接口。可观测的单向物品处理器能在跨机器事务失败时直接恢复实际槽位。常规服务器插件使用 `plugins/` 目录。

两台真实客户端在 108 个服务端模组和 18 个原有插件的组合中验证了三槽 192 件传输、双向部分接收 135 件、内外层回滚、拆线和玩家抢取。两轮启动和离线读盘的数量一致。完整官方 API 行为验收仍在进行，本地候选位于 `E:/UnityQA/070/delivery/`。

[兼容清单及边界](standalone/tests/reference/review70/AUDIT.md) · [维护索引](MAINTENANCE.md)

## 0.6.9 历史记录

Minecraft 26.2，Java 25。调用方的同一份 NeoForge 事务可以操作多个普通 Forge 物品处理器及多个槽位。对可逆、可观察的库存，提交前重新核对整批操作，提交期间冲突则按相反顺序复原已写入的物品差量。处理器必须正确模拟并支持相应的反向操作。

Storage Drawers 与 Tom’s Storage 作者原包在 108 个服务端模组、18 个原有插件和两个真实客户端的组合中验证了三槽共 192 件转移、双向部分接收 135 件、嵌套回滚、拆线、竞争取物及重启读盘。Forge、NeoForge 物品和流体接口及 Fabric Loader、网络与事件入口已扩展。

[0.6.9 实测范围](standalone/tests/reference/review69/AUDIT.md) · [维护索引](MAINTENANCE.md)

## 0.6.8 历史记录

Minecraft 26.2，Java 25。调用方持有 NeoForge 混合事务时，普通 Forge `IItemHandler` 在同槽、同向、相同物品及组件下可以累计一个物品栈。内层提交合并至父作用域，最外层提交才写入普通 Forge 库存。调用方须处理未接收的余量。

Storage Drawers 与 Tom’s Storage 作者原包已在 108 模组、18 插件组合完成双客户端整组、容量限制、内外层回滚、拆线、竞争取物和重启验证。正式标签须等全部官方 API 行为验收通过。

[实测清单与限制](standalone/tests/reference/review68/AUDIT.md) · [维护索引](MAINTENANCE.md)

## 0.6.7 历史记录

Minecraft 26.2，Java 25。普通 Forge 物品处理器与 NeoForge 网络库存在已验证的同步入口及批量预约中支持整组存取。Storage Drawers 和 Tom’s Storage 作者原包在 108 模组、18 插件环境通过双真实客户端测试。两种目标各剩 7 件空间时，64 件请求均只移动 7 件。无关的同区块挖掘保留预约；实际拆线和玩家先取走物品会拒绝旧预约。

本地交付位于 `E:/UnityQA/067/delivery/`。调用方自管的混合事务仍有普通 Forge 单件限制。正式标签以全部官方 API 行为验收为条件。

[兼容清单与实测范围](standalone/tests/reference/review67/AUDIT.md) · [维护索引](MAINTENANCE.md)

## 0.6.6 历史记录

Minecraft 26.2，Java 25。两个作者原包 Storage Drawers Forge 26.2.0.1 和 Tom’s Storage NeoForge 2.11.3 已在 108 模组、18 插件的混装服完成跨方块网络库存验证。两名玩家分别发起存取，实测拆线、断开游戏连接，以及另一名玩家通过木桶界面抢先取走物品。重启后独立核对抽屉、网络端点、木桶与双方背包。

普通 Forge 处理器每个根事务最多接受一次单件写入，批量调用方须处理返回的余量。正式标签以全部官方 API 通过行为验收为条件。

[兼容清单与本轮证据说明](standalone/tests/reference/review66/AUDIT.md) · [维护索引](MAINTENANCE.md)

## 0.6.5 历史记录

Minecraft 26.2，Java 25。Bukkit/Paper 插件放入服务器的 `plugins/` 目录。

Storage Drawers Forge 26.2.0.1 的普通物品处理器和 Tom’s Storage NeoForge 2.11.3 已完成双向存取实测。108 个服务端模组、两个各运行 116 个模组的真实客户端及原有 18 个插件参与。两个方向均验证了带损耗物品的提交与回滚、取消漏斗拉取后的数量，以及完整重启后机器和双方背包的存档。

本地候选、源码与 Evidence 位于 `E:/UnityQA/065/delivery/`。全部官方 API 行为验收通过后才打标签。

[本次测试与兼容范围](standalone/tests/reference/review65/AUDIT.md) · [维护索引](MAINTENANCE.md)

## 0.6.4 历史记录

MC 26.2 · Java 25 · Forge 65.1.5 · NeoForge 26.2.0.93 · Fabric Loader 0.19.5。Bukkit/Paper 插件放在服务器的 `plugins/` 目录。

本版补充生物伤害修饰器及漏斗推拉事件。同一插件在 Paper 和 Unity 上完成 12 组伤害对照。服务端与两个真实客户端共同核对了生命值、取消后的容器内容以及重启后的背包和机器存档。

Forge 可读取并调用 NeoForge 的有面向限制的物品处理器；NeoForge 事务可向提供 IItemHandlerModifiable 的 Forge 容器写入、提取并回滚。运行代码按能力接口处理，作者原包保持原始字节。混装基线为 107 个服务端模组、每客户端 115 个模组、18 个插件；验收另加一个双 API 测试模组和一个与 Paper 共用的观察插件。

本地 JAR 的 SHA-256 为 `54cb7694ecdd847177ef0acbcbce04238703c9d7f391dcbc780d023574327574`。单 JAR、可重建源码、Evidence 和散列清单位于 `E:/UnityQA/064/delivery/`。正式标签须等全部官方 API 通过行为验收。

[本次兼容清单和审查复核](standalone/tests/reference/review64/AUDIT.md) · [维护索引](MAINTENANCE.md)

## 0.6.3 历史记录

适配 Minecraft 26.2、Forge 65.1.5、NeoForge 26.2.0.93 和 Fabric Loader 0.19.5。Java 25。运行 JAR SHA-256 为 `02219a9f906bee3b886cfe9f97200563400f7600b807a88bbc59a8dd14ae5757`。

- Forge 的实体能力可挂载、写入 ForgeCaps、回读和失效。Carry On 2.11.2 原包已在混装服经真实按键、右键验证搬起并放下装有 7 颗绿宝石的木桶，两个客户端在重启后仍看到相同的方块朝向。
- Paper 插件可以使用动态命令、物品附魔与 PDC、常见数据组件、插件箱子及双箱。LuckPerms 5.5.71 已在严格事件模式中启用。异步补全及发送命令树的两次事件均用同一测试插件对照 Paper 验证。
- 完整 Fabric API 模式下，三平台数据驱动注册表可以共存；资源来源与重载监听器有独立测试。NeoForge 数据包能指定燃料、打蜡、氧化和剥皮行为。

把插件放入服务器 `plugins/` 目录。启动器和构建工具均指向 0.6.3。单 JAR、源码 ZIP、Evidence ZIP 与散列清单位于 `E:/UnityQA/063/delivery/`。正式标签要求全部官方 API 通过行为验收。

[本次逐项复核](standalone/tests/reference/review63/AUDIT.md) · [维护索引](MAINTENANCE.md)

## 0.6.2 验收记录

## 方块经验

| 相同 Fabric 测试方块与监听器 | 0.6.1 | 本候选 |
| --- | ---: | ---: |
| 回调仅在 dropExperience 为 true 时给 5 点经验，无插件 | 0 | 5 |
| 同一回调，插件只读取经验 | 0 | 5 |
| 回调直接给 5 点经验，插件只读取经验 | 0 | 5 |
| 插件显式指定 0 / 3 点 | 0 / 3 | 0 / 3 |

三个原版 dropResources 重载都保留了普通 Fabric 方块的回调。采样现在使用方块实际的 canHarvestBlock 结果；通过 IForgeRegistry 直接注册的普通 DropExperienceBlock 在混装世界保留 Forge 归属。对无附魔工具，注册测试矿给 6 点经验；用精准采集时经验为 0，Forge 经验提供器被采样 0 次。

原版刷怪笼在原生 Fabric 及仅 Forge 的配置中保留 15–43 的随机经验范围，原生 NeoForge 及混装时按 NeoForge 解析的原版刷怪笼为 0。另有一处有意采用的混装语义：当方块覆写允许收获而玩家普通工具判定拒绝时，本候选跟随方块的收获决定发放 9 点；固定的原生 Forge 对照为 0，原生 NeoForge 为 9。该差异有对应的实际经验球记录。

## 高频方块及物品接口

上轮剩余 267 项中新增 35 个匹配；8 个目标接口现匹配 140/372 项，剩余 232 项。排名按 222 份不同原包的静态调用和覆写计数。

- 合成余料走堆栈入口。工作台使用带自定义名称的原料，取走产物后得到依赖原料组件的剩余物；熔炉在原料数量发生变化前处理对应平台的剩余物查询。
- 附魔台计入方块返回的浮点书架加成，并验证传递空间。测试使用 5 个各提供 2.75 的方块；按两侧 FML 的取整结果 13，三档费用均与对应原生专服一致。本轮另验证附魔候选列表与头部、足部装备槽的实际判定。
- 摩擦查询携带实际位置与实体；普通运动、物品、经验球、缰绳和船只的挂点按 26.2 字节码校验。定向火焰分别验证允许面与拒绝面、燃尽和相邻火势查询。原始 Puzzles Lib 26.2.5 的公共代理在原生 NeoForge 与 Unity 上实际返回 2.75 书架加成、精准采集主附魔资格与头部槽位准许。
- 固定的 Forge 40 例与 NeoForge 175 例上游用例，在原生与本次候选上全部通过。具体静态声明和行为验收分别保存在 extensions-ranking.json 和各平台日志中。

## 双客户端与存档

实际同服沿用 105 个作者模组和 18 个插件，另放入一份 Fabric 行为测试模组。服务端共 106 个模组；两个隐藏的真实客户端各加载 114 个。VolumeA、VolumeB 挖掘两种经验方块后均增加 5 点，随后通过正常工作台操作取得绿宝石与钻石剩余物。重启重新登录后两人分别为 16 和 26 点经验。离线检查覆盖玩家文件中的经验、背包、工具磨损和附魔，以及区块文件中的矿点和工作台。

维护入口、版本差异及复测目录见 MAINTENANCE.md。作者正式发行的模组、测试模组和观察插件均从外部加载。

## 先前 0.6.1 候选记录

Minecraft Java 26.2，Java 25，独立加载器。此目录用于对照和复测。正式标签需要 Forge 和 NeoForge 每项官方 API 都有行为验证。当前两个平台均有明确的实现与验证缺口。上一次通过本地发行流程的版本为 0.6.0 Beta。

## 本轮方块破坏、经验与取消传播
 
 本地候选 SHA-256 为 `b1d329307d2f16bae27ea40ee77a306fd25893526147455ac5df02a1fc98a6fb`。对上一候选剩余的 291 个声明逐项按受影响原包数、调用指令数、覆写数排序。新增 24 项匹配，Forge 11 项、NeoForge 13 项。八个目标接口现匹配 105/372，剩余 267 项。原包调用记录与运行行为分别归档。
 
 在 103 模组、18 插件基线上增加 Skniro’s Nether & End Ores（Forge）与 Ore Variants（NeoForge），共 105 个服务端模组，两名真实客户端各 113 个模组。下表列出本轮真实挖掘得到的时运 III 结果。
 
 | 玩家 | 作者矿石 | 挖掘次数 | 钻石数 | 经验点数 | 镐损耗 |
 | --- | --- | ---: | ---: | ---: | ---: |
 | VolumeA | `nether_ores_reborn:diamond_ore` | 4 | 8 | 11 | 4 |
| VolumeB | `orevariants:andesite_diamond_ore` | 4 | 7 | 16 | 4 |
 
 两种矿石使用木镐均无掉落、无经验，精准采集均掉落一个原矿、零经验，每次损耗 1 点耐久。每个矿点破坏后由服务端和两个客户端确认。重启时双方背包、经验与世界状态一致。源码包、单 JAR、Evidence 和校验清单位于 `E:/UnityQA/061-harvest/candidate/`。
 
 Forge 破坏回调按原生 65.1.5 顺序调用；在隔离夹具中，自定义方块拒绝移除时，合格工具仍可得到事件指定的 7 点经验。NeoForge 在同场景给 0 点。两份作者矿包使用原版经验矿石实现，主动覆写破坏、拒绝移除和自定义经验的路径另用隔离夹具验证。每个平台的候选与原生参照在五组固定种子的掉落数量和原始经验上一致。
 
 轻量与完整 Fabric API 均通过普通破坏及次要方块的否决检查。Bukkit、Forge、NeoForge 已否决的位置没有调用后续 Fabric BEFORE；Fabric 首个监听器拒绝后第二个没有执行；允许操作两者都执行。另核对了跨维度请求使用的 Bukkit 方块世界、双方客户端的 Forge 与 NeoForge 显示状态查询、位置光照、旋转、物品来源、附魔支持与铁砧。
 
 正式标签仍须全部官方 API 完成行为验收。完整 SDK 的静态盘点包含内部包；本轮 Forge 类型/成员匹配 364/1162、2755/8689，NeoForge 为 747/1654、4743/10629。Forge 40 例、NeoForge 175 例上游测试来源和用例名与上一候选相同。
 
## 前一候选的挖掘、工具与掉落
 
 Minecraft 26.2，Forge 65.1.5，NeoForge 26.2.0.93。本地候选 JAR 的 SHA-256 为 `363a6276506b93cb44b48782e912c9573fb751f676d2c301309cee24b10ace62`。8 个方块、方块状态、物品及物品栈接口共 372 项声明，本轮从 65 个匹配增至 81 个，剩余 291 项。按相同 SDK 口径，Forge 与 NeoForge 本轮各新增 8 项。这些数字统计签名匹配；游戏行为见下表。
 
 | 实际输入 | 验收结果 |
 | --- | --- |
 | Hammers 3x3! 2.2，NeoForge | 普通石面每 tick 挖掘进度 0.10，相邻一格为铁块时 0.03。真实玩家挖开 3×3，获得 8 个圆石、1 个铁块。完整组合保留 Deepslate Tweaks，深板岩在该组合上的实测进度是 0.10；独立原生 NeoForge 与 Unity 专服均测得深板岩对照为 0.05。 |
 | Simple Hammers 1.0.6，Forge | 木镐挖开钻石矿后没有钻石掉落，作者铁锤可收获 1 颗钻石。服务端对照另核对作者铁锤对矿石的工具资格及挖掘进度。 |
 | Tiny Redstone 8.0.1，NeoForge | 同一份隔离模组在原生及 Unity 专服监听收获事件。普通石头遵守否决，作者面板通过自身的方块覆写允许收获。 |
 
 完整同服使用 103 个作者模组、18 个插件，两名本机回环玩家分别加载 111 个作者模组。服务器与两个真实渲染客户端分别核对区域清空、背包数量与磨损，完整停服重启后再次读回。上游 Forge 40 例、NeoForge 175 例在各自原生 SDK 和本候选上通过。首次使用的六种返回值对应统计增量为 1、1、1、1、0、0。NeoForge 创造模式和无耐久组件用例都先收到损耗回调，最终耐久保持不变。
 
 其余 291 项可在 Evidence 的 `extensions-ranking.json` 逐条查看。静态排序按受影响的原包数、调用指令数及覆写数统计。原生平台仍有其他未经行为验收的 API，当前只交付本地候选。
 
## 前一候选的方块与物品扩展

本轮候选 JAR 的 SHA-256 为 `1bbb0e6a97dd59c0719f79b0ddea41ef6abb4bfe156b5441234d459ec9cd4b90`。源码、候选 JAR、Evidence 与 SHA256SUMS 归档于 `candidates/0.6.1-block-items/`。

| 接口系列 | 直接声明的 SDK 方法数 | 对上一候选重测 → 本次匹配 |
| --- | ---: | ---: |
| Forge 方块 / 方块状态 | 52 / 49 | 2 / 0 → 10 / 7 |
| Forge 物品 / 物品栈 | 38 / 30 | 2 / 0 → 8 / 7 |
| NeoForge 方块 / 方块状态 | 64 / 61 | 2 / 1 → 10 / 8 |
| NeoForge 物品 / 物品栈 | 47 / 31 | 2 / 3 → 7 / 8 |

八个接口共新增 53 个方法匹配，同一行为可在两个平台及各自的状态或栈接口出现。基线和候选都在新扫描器下复查，包含从 Unity 内部公共父接口继承的方法。

- 方块。接入活塞推反应、黏连双方的判定、红石线平面和上下台阶连接、弱供电条件、直接邻块和穿过导体的模拟信号通知。保留普通红石和活塞的原版谓词调用点。原版实体碰撞中的其他弹跳语义尚需单独验证。
- 物品。接入普通方块交互之前的首次使用、双手潜行绕过规则、物品丢弃否决、停止使用和持有者感知的耐久修改。保留原版耐久与 Fabric Mixin 使用的调用点。Forge 两参燃料扩展和事件使用真实配方类型，原版燃料表兜底；NeoForge 使用三参扩展。原包中来自另一平台的历史重载不会被误当作该平台的燃料声明。
- 隔离实机。独立测试物品否决丢弃后仍在手中，停止使用只触发一次。非玩家持有者被正确传递，测试物品将 5 点磨损改为 3 点。自定义方块同时收到水平、垂直模拟信号通知，活塞只拖走双方同意黏连的方块。

### 作者原包与重启

在上一轮 99 个服务端模组和 18 个插件的完整输入上添加三个原始 JAR。服务端共 102 个模组，两名真实客户端各 110 个。每个输入都在复制前及重启后校验 SHA-512。三份原包的发布来源、文件散列及覆写签名见 `block-item-coverage.json`。

| 作者原包 | 在游戏里验证的结果 |
| --- | --- |
| Macaw’s Windows 2.4.2，Forge | 玩家用拉杆启动活塞，作者的橡木窗被销毁，目的格仍为空。该窗作为燃料返回 300 tick，炉内烧出一个铁锭。原生 Forge 65.1.5 和 Unity 对销毁计划、燃料扩展、煤炭回退给出相同结果。 |
| Ranged Wireless Redstone 7.0.0，NeoForge | 玩家放置红石粉。两名客户端看到线路向东侧发射器与北侧中继器连接，南、西均不连接。原生专服和 Unity 均测得发射器直接供电 15、弱供电 0。 |
| TC Redstone 3.2.6，NeoForge | 玩家用作者的连接工具依次右击接收器、发射器。连接写入方块实体，工具损耗 1。重启后世界读回同一目标，双方轮流开关拉杆并从各自界面核对远端接收器，服务端独立核对同一状态。 |

这一轮沿用相同的 40 个 Forge 和 175 个 NeoForge 上游测试，各自在原生 SDK 与本候选执行。两边均全部通过。102 模组验收同时覆盖上一轮地图、背包和箱子，已有插件组保持 18 份原包。新增声明和实际行为证据分别保存在 `block-item-coverage.json`、`extension-platform-reference.json`、`mixed-102.json` 和 `wireless-saved-link.json`。

## 前一候选的原包组合

服务端沿用原先的 98 个作者模组和 18 个插件，增加 Xaero’s World Map NeoForge 1.47.2。两名玩家各用 107 个模组和隐藏的真实渲染客户端登录。测试把地图键设为 F8，避开 M 与 Simple Voice Chat 静音键冲突。首次启动和重启均通过游戏按键打开地图，在截图中核对地形、玩家箭头、坐标和罗盘。两名玩家各有 4 个 region.xaero 分区在两次退出时散列相同。服务器重启后两人仍分别持有 6 和 7 颗钻石，箱内保留 13 颗绿宝石。证据保存原包散列、地图分区散列和服务器存档检查结果。游戏使用本机回环和离线测试账号。

WorldEdit 7.4.6 的原生 26.2 适配器在 Unity 与 Paper 上都能读取楼梯的 facing、half、shape、waterlogged。相同测试插件通过作者的 EditSession 复制东向楼梯及第 4 号槽中有 17 颗钻石的箱子。撤销恢复目标原有的西向楼梯和 3 颗绿宝石，重做恢复东向与 17 颗钻石。专服用原版命令读取世界状态逐步核实，重启后重新验证。WorldGuard 的 SQLite 缓存同轮读回相同的测试 UUID。此项证据对应普通楼梯、单箱及该编辑调用路径。

## 平台行为

- **CraftBukkit**。CraftServer 声明真实的 worlds 字段，世界加载和卸载维护同一名称索引。名称、UUID 与命名空间查询使用同一组世界对象。CraftBlockData 能往返原版 BlockState，楼梯和箱子等类型保留各自接口。
- **Forge、NeoForge**。资源包挂载完成后，客户端按模组依赖顺序派发初始化，随后执行排队任务。嵌套的平台变体按模组 ID、版本、共同类的字节和使用方的符号引用核对，再选择实现。原始归档维持作者发布的字节。
- **命令**。正式验收采用原生 NeoForge 26.2.0.93 的语义。监听器替换解析结果后，执行链沿用原先捕获的命令源。只设置异常时命令继续执行；取消并设置异常时阻止执行，并通过原调用方反馈。对照服务端运行同一测试 JAR，通过读取实际世界的方块判定结果。
- **事件**。保留原版 `MOB_GRIEFING` 调用，在对应的 37 个类、40 个读取位置串接监听结果。该数字来自原版字节码检查。专服另测瓶子草在拒绝与放行时的方块结果，并核对山羊和鹦鹉螺目标选择器上报查询方而非受击者。增加玩家克隆、生物转换后和游戏退出的事件接入。
- **通用 API**。接入两侧物品处理器、能量存储和组合配方匹配。真实服务端中，在模拟插入、提交、提取和序列化读回后，两侧库存均为 7、能量均为 26。Forge SimpleChannel 的链式 PLAY 接口在真实客户端和服务端完成 61 → 62 双向消息。FML 资源访问器遍历实际模组文件，Forge 版本与元数据来自平台信息及描述符。
- **Fabric**。批量入口异常带有 EntrypointException 类型、入口键和原始原因。Forge/NeoForge 的依赖范围使用 Maven ComparableVersion，Fabric 使用自己的版本比较规则。对截图中的范围 `[26.2-,26.3)`，26.2 和 26.2.1 匹配，26.3 超出范围；Biomes O’ Plenty 声明的 TerraBlender 前置仍需独立满足。

## 兼容性清单

| 平台 | 固定 50 个原包缺失引用，0.6.0 → 本候选 | 静态清零 |
| --- | ---: | ---: |
| Forge | 146 → 135 | 33 → 34 / 50 |
| NeoForge | 79 → 73 | 38 → 39 / 50 |
| Fabric | 46 → 43 | 44 → 44 / 50 |

新增静态清零样本为 FallingTree Forge 和 fzzy_config NeoForge。地图、背包、箱子和两端通信另有实际运行证据。

| SDK 声明盘点 | 匹配类型 / 检查类型 | 匹配成员 / 检查成员 | 待匹配类型 / 成员 |
| --- | ---: | ---: | ---: |
| Forge | 362 / 1,162 | 2,725 / 8,689 | 800 / 5,964 |
| NeoForge | 744 / 1,654 | 4,714 / 10,629 | 910 / 5,915 |

上一候选按相同继承口径重测，Forge 匹配 2,690 个成员，NeoForge 匹配 4,689 个。本次全 SDK 分别增加 35 与 25 个成员匹配。

盘点从固定 SDK 的两个平台命名空间读取 public/protected JVM 声明，含内部实现包。类与成员在两个不同维度统计，成员所在类缺失时其成员也计入缺失。未计入的分发组件、官方对原版类的注入、泛型和运行时语义还需另外核查。逐符号清单可用来排定下一批开发与验收。

文件职责、固定输入、已知语义差异与复测入口见 MAINTENANCE.md。

本轮还对官方 SDK 引用的原版类成员进行了独立排查。Forge、NeoForge 的主 SDK 分别有 259、439 个符号需要原版以外的补丁或扩展。详细调用方保存在 upstream-to-vanilla.tsv；Unity 已实现的扩展也会出现在这份原版对照中。

## 上游测试对照

同一份测试字节码分别加载原生 SDK 和本候选。NeoForge 11 组未修改的 JUnit 套件共 175 例，两端全部通过，涵盖事务、资源处理器、集合、编解码与资源包。Forge 固定修订 c3289120741132293b2b924155e95f43cb0227b0 的 test_old 源集中，所选 3 个仍可对 65.1.5 编译的套件共 40 例，两端全部通过，涵盖 LazyOptional、可变链式映射和文本表。源码散列、每条用例名称、结果和执行引擎保存在 Evidence 中。这 215 个用例只覆盖所选套件。

独立的 JaCoCo 运行保留了方法级记录。在这些 JUnit 套件中，原生 Forge 与 Unity 各触达 30 个被盘点的公共或受保护方法；原生 NeoForge 为 111 个，Unity 为 109 个，两边共同触达 109 个。该计数不含另外的客户端、专服与插件验收。逐方法记录见 Evidence 中的两个 executed-methods.tsv。
