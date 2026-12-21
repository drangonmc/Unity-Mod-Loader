# Unity 维护索引

## 固定输入与原则

0.6.1 基于 MC 26.2、Java 25、Forge 65.1.5、NeoForge 26.2.0.93。上一版本源码 ZIP 的 SHA-256 为 a5bcc729ea8238670ad52ac70a16dc784694de8dca42bc9e3ea4e7ddd5abf6d6。平台公共 API 与对应的原版触发点在生产代码维护，作者模组及插件只出现在测试与兼容清单中。

## 文件职责

| 路径 | 职责 |
| --- | --- |
| standalone/Build.java、standalone/FacadeBuild.java | 编译单 JAR、校验依赖、按 Paper 接口生成 CraftBukkit 转发类及 JVM 描述符 |
| standalone/src/main/java/mc/unity/bootstrap | 构建类加载域及字节码转换。PlatformEvents60 处理命令与图集，GameplayHooks60 保留原版规则查询和第三方 Mixin 挂点 |
| standalone/src/main/java/mc/unity/adapter/common/FmlDescriptor.java | 解析 FML 描述符，核对 Maven 版本边界及依赖类型 |
| src/plugin/java/mc/unity/plugins | Bukkit 宿主、世界生命周期、原版对象视图。ServerFacade 和 Host 共同维护 CraftServer 的世界索引 |
| standalone/adapters | 固定上游 SDK 的适配器、模块来源与可复现构建 |
| standalone/tests/reference/review60、review61 | Paper 对照、原包、独立能力测试与重启验收。测试失败需保留原日志并追到首个异常 |
| tools/package_single.py、evidence、versions | 单 JAR 打包、对应运行证据与可交付版本 |

## 0.6.1 工作记录

针对输入中的三个审查问题、版本范围、WorldEdit 原生适配器与 Xaero 地图开展回归。检查公开 API 与实际引用、游戏触发点、两端原包行为、重启与干净重编译。发布前以对应散列的现场证据更新本记录。

WorldEdit 的实际调用链已在 26.2 核对。CraftServer.worlds 必须是声明在 CraftServer 自身的字段；CraftWorld 提供 ServerLevel，CraftBlockData 返回原版 BlockState。WorldEdit 随原包提供 26.2 适配器。ClipboardCheck 通过 EditSession 操作，Python 独立用原版指令核对目标方块和箱子 NBT。

NestedArchives 和 PlatformTwins 负责同一版本嵌套的 Forge/NeoForge 变体选择，要求公共类字节一致，并核查使用方对特有类的链接。固定 50 份原包的顶层扫描不包含嵌套前置库，须另跑双客户端。

发布决策（2026-12-05）：Forge、NeoForge 全部官方 API 完成行为验收才打正式标签。固定 3×50 模组的静态扫描和 99 模组双端验收只构成分项证据。在条件达成之前按候选保存源码、二进制与证据。

## 前一份 0.6.1 候选

- 本轮二进制的 SHA-256 为 `1ef4c13a66071b02f1d7963184372e6d40c99daaf0e8b4749e2a082c1f79d852`。标签条件尚未达成。本地 checkpoint 位于 `candidates/0.6.1/evidence/`。任何继续修改得到的新二进制都需要重新绑定证据。
- `standalone/tests/reference/review61/SdkInventory.java` 与 `sdk_coverage.py` 枚举固定 SDK 的公共及受保护类型、成员。证据中的 sdk-inputs.tsv 固定各输入散列，sdk-symbols.tsv 保存每个描述符的匹配结果，sdk-gap-by-package.tsv 按包归并。固定语料排名与官方声明盘点有不同分母。
- `PlatformEvents60` 在原版提取命令源之后派发，`Commands60` 处理异常反馈。`command_reference.py` 在官方 NeoForge 与 Unity 运行同一个测试模组。项目采用原生 NeoForge 的命令源和取消/异常语义。
- `CommonApiAccess` 在构建 SDK 与游戏运行时一致地开放原版栈组件比较策略。`CommerceApis` 在真实专服与客户端检验两侧库存、能量读写、配方匹配和 PLAY 往返。Forge SPI 类、NeoForge 资源接口以及对应许可证按真实来源归档。
- `ClientHooks.resourcesMounted` 在首次资源挂载后派发两平台的客户端 setup；`Platforms.clientSetup` 使用依赖顺序，区分注册回调与排队工作。`review55/mixed.py --operational --map-jar` 驱动 99 个专服模组、两个各 107 个模组的客户端和 18 个插件。`review61/map_disk.py` 在两次退出时读实际 region.xaero；截图额外检查地图地形、红色位置标记、坐标和罗盘。
- `review61/candidate.py` 核对候选、归集证据并记录 `tagCreated=false`。临时缓存、作者原包和世界存档都不写入源码 ZIP。

## 从此处继续

从 sdk-symbols.tsv 选出当前未匹配的声明，先核对真正的上游调用与原版补丁，再用独立模组和真实玩法回归。当前缺口集中在 Forge 客户端事件、两平台原版扩展接口、注册表和 NeoForge 网络载荷。已匹配的类也需要触发时机、线程、优先级、取消结果、作用域及存档读回的行为证据。端侧不可用时应给出实际加载边界。当前记录支持候选回归，正式标签仍取决于完整的行为验收。

命令契约决策（2026-12-05）：原生 NeoForge 26.2.0.93 的执行源捕获发生在事件之前，只设置异常时仍执行。用户明确采用原生结果。checkpoint2 的同模组对照已经通过，当前候选的独立记录见 commands-official-neoforge.json。

GameLinkage.java 读取两个上游主 SDK 的字节码调用，并用 26.2 原版客户端、服务端和随游戏的库解析成员。upstream-to-vanilla.tsv 列出 Forge 259、NeoForge 439 个无法从原版解析的字段或方法与全部引用方。这份表指导原版补丁移植；其中部分调用已由 Unity 转换实现，不能将该数直接加到 Unity 的未匹配 API 数。

最新实机结论：同一探针 JAR 在原生 NeoForge 26.2.0.93 和本候选都取得 originalGold=true、replacementGold=false、exceptionExecuted=true。取消且附异常的命令未写方块，日志记录错误原因。此前相反的结果属于已替换的开发候选。

官方测试入口为 review61/upstream_junit.py 和 forge_junit.py。前者在原始 NeoForge 源码树抽取 11 个套件，后者使用 65.1.5 对应修订中的 3 个旧测试套件，每个 fixture 只编译一次。较早候选遗漏 EmptyResourceHandler、VoidingResourceHandler，以及 LazyOptional.ifPresent 遇到错误供应器的空值缓存；各自有官方失败用例，修复后 175 和 40 个用例与参照一致。

原版山羊和鹦鹉螺的 TargetingConditions.Selector 只接收目标。GriefSelectors 在这些选择器运行时传入 TargetingConditions.test 的查询实体，避免把被攻击者当作破坏方。真实专服已用两种原版选择器核对上报的实体身份，并用劫掠兽接触瓶子草核对准许与拒绝结果。

review61/method_coverage.py 对相同 JUnit 用例单独做 JaCoCo 方法覆盖，正式对照仍使用未插桩的两组运行结果。要继续扩大覆盖，先选 sdk-gap-by-package.tsv 中的一个包，再将新用例的 fixture 散列、参照与候选结果、方法签名和所需的原版挂点一并归档。

本机复测索引：正式的 0.6.0 产物位于相邻 Unity-0.6.0 目录。0.6.1 候选的完整运行工作目录将在本次归档后存于相邻 Unity-QA-Archive/Unity-0.6.1-candidate-work；其中 runtime-path.txt 指向原始隔离世界目录，verified61 保存当前二进制的输入指纹和监督器日志。新一轮改动请使用独立输出目录。


## 0.6.1 方块与物品扩展候选

当前候选为 `candidates/0.6.1-block-items/`，二进制 SHA-256 为 `1bbb0e6a97dd59c0719f79b0ddea41ef6abb4bfe156b5441234d459ec9cd4b90`。前一候选目录仍可作为输入散列基准。正式标签条件未满足。

| 文件 | 职责 |
| --- | --- |
| `mc/unity/core/Extensions.java` | 定义两平台签名相同的方块、状态、物品和栈方法。继承共用默认实现可以避免双默认方法冲突。 |
| `mc/unity/bootstrap/BlockItemPatches.java` | 校验 26.2 的活塞、红石、模拟信号、界面燃料、手持物与耐久挂点。保留作者 Mixin 可观察的原版调用，按钩子核对命中数。 |
| `mc/unity/adapter/common/BlockQueries.java`、`ItemUseExtensions.java`、`ItemDamageExtensions.java` | 上下文传递和动态调用。首次使用保留冒险模式约束、事件对物品的禁止、旁观者分支与成功统计。耐久重载保留非玩家实体归属以及实际破损回调。 |
| `mc/unity/adapter/forge/ForgeFuel.java`、`NeoFuelPatches.java` | 衔接原版表、两平台各自的重载、事件与熔炉/菜单；按方法声明方的适配平台区分旧两参签名。 |
| `standalone/tests/reference/extensions61/` | 原包来源、字节码引用扫描、上游专服对照、双客户端交互与已存盘无线连接。目录 README 给出各入口。 |
| `standalone/tests/reference/review61/SdkInventory.java` | 对基线及候选使用相同的内部继承解析。本轮八个目标接口的 53 个新增匹配中，Forge 28 个、NeoForge 25 个；类型的重复转发不能当成独立玩法计数。 |

固定 50 个原包的三组静态清零数仍为 Forge 34、NeoForge 39、Fabric 44。直接覆写原版类方法时，旧扫描即可能没有显式缺失平台符号，这一轮主要用原生控制组和实际游戏行为发现并验证变化。后续仍需处理 SDK 清单中未覆盖的渲染、实体、注册表及其余方块物品契约。

本轮依据 Forge 65.1.5 官方 userdev 补丁和对应发行源码，NeoForge 依据 26.2.0.93 源码与原生服务端。测试副本中的语音插件使用游戏端口的 UDP 与回环绑定，以便各测试服独立运行。曾出现 C 盘空间不足的失败运行，未作为成功证据。原始日志工作区归档位置为相邻的 `Unity-QA-Archive/Unity-0.6.1-block-items-work/`。 本轮完整测试实例另存在该目录下的 `runtime/ext-verified/`，其中 `extensions-run/instance/server/world/`、两名客户端目录和 `persisted-wire/` 可供存档及日志复查。

地图回归在两位玩家上都检查露天地形、罗盘和中心标记。初次重启时 VolumeB 位于高架试验场下方，截图显示地下切层；原图在 Evidence 的 `initial-underground-worldmap.png`。复测把两位玩家传送到同一块露天平台，保留相同像素门槛。无线回路驱动程序在点击前等待两个客户端都收到拉杆状态，随后以服务端原版条件命令及两个客户端分别读回远端状态。
