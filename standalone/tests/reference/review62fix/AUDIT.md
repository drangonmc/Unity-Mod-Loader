# Unity 0.6.2 · Harvest 审查复核

审查针对 0.6.1 Harvest。修复从已验收的 0.6.2 源码包独立解压。MC 为 26.2，Forge 为 65.1.5，NeoForge 为 26.2.0.93，Fabric Loader 为 0.19.5。开发候选的完整 SHA-256 见 Evidence 内的 `verification.json`。下表中的目录名是 Evidence 相对路径。对照两端使用相同测试输入，作者原包另记 SHA-512。

| 编号 | 结论与实现 | 核验范围 |
|---|---|---|
| B01 | 隔离插件的构造、onLoad 和 onEnable 失败，清理它的注册并停用硬依赖方。 | `host/` 故意让两个插件在不同阶段抛异常，控制插件继续运行。 |
| B02 | 描述符按 JAR 处理，重名时保留按目录优先级和文件名先发现的一份，缺失前置和硬依赖环只影响相关插件。 | `host/` 同时投放重名、缺前置、循环依赖和正常插件。 |
| B03 | 注册表数据映射在资源重载阶段解析，完整快照准备好后切换。坏文件保留上一份可用快照，并记录包名、资源路径和异常。 | `data/` 将堆肥概率从 0.25 改成 0.75，再写入损坏文件，查询仍为 0.75；条件为 false 后该项消失。 |
| B04 | Forge 和 NeoForge 全局战利品修改器列表的 replace 缺省为 false，资源条件先于反序列化求值，异常条目单独报告。 | `data/` 两种列表均省略 replace，含被条件排除的条目与无效类型。服务端可启动并反复 reload。 |
| B05 | 可共享的库类逐字节核对，JarJar 按声明范围识别已内置的库。Fabric 同名非平台类的首个来源固定，差异会告警。 | `carry/` 原始 Carry On 跨过 MixinExtras 冲突。后续预检仍缺 AttachCapabilitiesEvent.Entities，玩法兼容未通过。 |
| B06 | Fabric 版本表达式交给随包的官方 0.19.5 谓词解析器。 | `meta/` 六个边界表达式与单独加载的上游 JAR 逐一对照。包括 ^0.2.0 接受 0.3.0、~1 拒绝 1.4.0。 |
| B07 | 启动时 TOML 解析失败，先备份原始字节，再重建默认配置，I/O 或路径错误仍上报。 | `data/` 从损坏 TOML 启动，检查默认值和备份内容。 |
| B08 | 将工具的初始破坏否决传入跨平台动作，轻量 Fabric 不会调用后续放行回调来覆盖否决。 | `break/` 原生 Knot、Unity 轻量和完整 Fabric 均验证创造持剑、监听器否决和成功破坏三条路径。 |
| B09 | 接入清单点名的 11 种事件，明确挂钩的玩法路径，启动后按插件汇报缺少游戏触发点的监听。 | `host/` 用同一插件对照 Paper 的流体和活塞伸出。`world/` 在 Unity 原版游戏路径验证火焰点燃、蔓延、烧毁、活塞缩回、悬挂实体放置和破坏、末影人放块、玩家丢物。EntityChangeBlockEvent 等有其他生产者，当前表仅列已接入的路径。 |
| B10 | 同名插件命令接管短名称，保留原版 minecraft: 命令和插件命名空间，停用插件时恢复原节点。 | `host/` 同时执行 say、reviewcontrol:say 和 minecraft:say，在 Paper 与 Unity 比对。双客户端世界准备显式选择原版命令。 |
| B11 | 增加 callSyncMethod 和 getMainThreadExecutor，Future 支持结果、异常和任务取消。 | `host/` 从异步任务取得主线程返回值，再通过执行器在主线程运行。`scheduler/` 检查关闭时未执行的 Future。 |
| B12 | 关闭时取消排队任务并给正在执行的调度任务最多 30 秒收尾，超时记录插件名和任务号后中断。 | `scheduler/` 在任务运行中直接 close，验证正常返回且排队 Future 被取消。`host/` 验证实际停服期间任务完成。 |
| B13 | 插件读取自己的非 class 资源时优先查本 JAR。 | `host/` 从插件读取与游戏资源同名的 pack.mcmeta 并比较原始内容。 |
| B14 | Adventure 组件经原生组件编解码器传递，sendRichMessage 先经 MiniMessage 解析。 | `transaction/` 在服务端实际构造的系统聊天包中核对红色 MiniMessage 和蓝色 Adventure 文本。本项使用包接收探针。 |
| B15 | 无注册键的直接伤害类型按 generic 暴露给 Bukkit，保留 CUSTOM 伤害原因。 | `transaction/` 直接 Holder 触发原生受伤，经 Bukkit 监听器查询类型。 |
| B16 | HorseInventoryMenu 单独映射为 CHEST，不调用无类型原版菜单的 getType。 | `transaction/` 打开原版马背包后由插件查询玩家当前 InventoryView。 |
| B17 | 放置事务捕获玩家背包、光标和同步创建于当前世界的实体。取消时恢复物品变化、丢弃新增实体并回滚方块。 | `transaction/` Bukkit 真实否决后核对方块为空、手持 3、其他槽 4、光标为空、遗留掉落实体数 0。事务范围是本次同步 useOn。 |
| B18 | 常规模组 ID 间的 Fabric breaks 命中时拒载，conflicts 命中时告警，版本区间不命中时允许启动。 | `meta/` 分别构造拒绝、警告和版本不命中组合。该组测试只使用真实 ID。 |
| B19 | 将死亡完成通知移到原版广播死亡状态之后，避开 die 的早退以及玩家调用父类造成的重复通知。 | `transaction/` 连续对同一头牛执行死亡处理，Fabric AFTER_DEATH 共收到一次。 |
| B20 | 无归属原版方块在 Forge 单平台采用 Forge 采矿语义，NeoForge 和混装采用 NeoForge 默认；显式来自 Forge 注册的方块保留其契约。 | `defaults-forge/`、`defaults-neo/` 比对两套上游和三种 Unity 组合。不同平台的刷怪笼精准采集经验不同。自定义 canHarvestBlock 放行而原版工具检查拒绝的控制组，在原生 Forge 给 0 经验，Unity 按既定混合契约给 9；该差异单列保留。 |
| B21 | 注解方法在注册时适配签名，热路径调用有固定类型的 invokeExact。 | scheduler/ 另用观察者、可取消谓词、监视器和解绑用例覆盖三种调用签名；未测量吞吐提升。 |
| B22 | 仅含其他命名空间 assets 的普通 JAR 也挂载；纯客户端资源覆盖不会单独变成强制联机依赖。 | `meta/` 检查外部命名空间资源包出现在启用列表；`matrix/` 客户端与专服资源集合不同且能握手。 |
| B23 | 当后置 Mixin 已完整替换目标调用时保留它的字节码，输出已追踪的方法。 | `boundaries/` 构造已替换方法并逐字节核对。此时原先调用点上的 Unity 扩展无法参与。 |
| B24 | 缺少路径、空值或紧跟另一个长选项时提示缺少哪个选项的参数。 | `meta/` 启动两个独立 JVM，分别省略 server-jar 和 runtime-dir 的值。 |
| B25 | 新实例采用标准空绑定地址、25565 端口、在线模式及当前版本 MOTD。已有配置保留。 | `boundaries/` 检查新目录实际生成的 server.properties。联机测试另行指定回环地址和临时端口。 |
| B26 | 当前 0.6.2 单 JAR 文件名与启动器一致。显式相对参数从调用者工作目录解析。 | `boundaries/` 从不同目录执行发行包同名 CMD、JAR 和 prepare-only。 |
| B27 | 启动日志、诊断和崩溃系统报告使用运行 JAR 的 SHA-256 前 16 位标识。 | `meta/` 核对诊断文件和完整 SHA，服务端原始日志含同一构建标识。 |
| B28 | 补录 AsyncPlayerPreLoginEvent 与 PlayerLoginEvent。 | game-events.tsv 有 61 条具体触发说明。transit/ 验证严格模式下两个登录事件、专服远程控制台命令和跨世界事件。strict/ 单独记录 LuckPerms 原包在严格模式下因 Paper AsyncTabCompleteEvent 被拒，常规模式下的两名玩家在 `matrix/` 首次及重启后均完成登录。 |
| B29 | 在模组入口、端侧入口和延迟注册回调处附上模组 ID 与 JAR，注册失败时写入独立诊断。 | `boundaries/` 主入口故意抛错，检查诊断的三层信息。原版启动处理此异常时进程可能返回 0，启动成功仍须以 ready 标记判断。 |
| E01 | 独立归档本候选验收的完整运行日志，记录每个交付文件的长度和 SHA-256。 | `verification.json` 及各测试目录，可逐文件复核。 |
| E02 | 依照项目约定，全部官方 API 行为验收通过才允许打标签。 | `sdk/sdk-coverage.json` 记录官方声明范围、未匹配量和关闭的标签资格。 |

## 本轮通用平台 API

- Forge 采用上游 OnDatapackSyncEvent 和 ICapabilitySerializable。前者在真实资源重载时派发，原生 Forge 与 Unity 使用同一份 SDK 编译测试模组。后者提供上游可序列化能力接口，独立的实体能力挂载事件仍列为缺口。
- NeoForge 物品和物品栈的 getXpRepairRatio 已接入原版经验球修补。物品的 getMaxDamage、getDamage、setDamage、isDamaged 支持覆写；isDamageable 以 SDK 默认方式查询组件。原生 NeoForge 与 Unity 均用同一工具检查自定义上限、损伤和修补。4 点经验把工具损伤从 40 降为 24。
- 轻量 Fabric 的 PlayerBlockBreakEvents.AFTER、CANCELED 与 BEFORE 形成完整的服务端玩家破坏回调序列。检查使用原方块和原方块实体，完整 Fabric 模式使用上游自己的事件。


## 覆盖数字的口径

固定语料每个平台各 50 份作者 JAR，和上一份 0.6.2 使用相同输入。Forge 静态清零 34/50、剩余引用 132，上一轮为 134。NeoForge 为 39/50 与 72，Fabric 为 44/50 与 42。三组均无未解释的新增静态缺口。更大的方块与物品扩展排名使用 222 份去重原包；372 项声明中，本轮新增匹配 7 项，剩余 225 项。上述数量不表示对应模组已实机可玩。

Forge 与 NeoForge 的未修改上游 JUnit 对照分别覆盖 40 和 175 个测试方法。装备修补、数据包同步、取消、资源重载、双端世界与存档使用另外的游戏进程验证。完整 SDK 的静态扫描含内部实现命名空间；其中 Forge 366/1162 个类型、2779/8689 个成员匹配，NeoForge 748/1654 个类型、4770/10629 个成员匹配。

首次开服的仓库校验使用 106 份服务端模组文件、每客户端 114 份，以及 18 个插件。不同时段的原生 JAR 运行日志位于同名测试目录；同一场景的两份结果通过 SHA-256 绑定具体测试模组与候选二进制。
