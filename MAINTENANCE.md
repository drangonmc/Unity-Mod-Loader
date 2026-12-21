# Unity 维护索引

## 1.0.0 · Minecraft 26.2

本次采用限定兼容范围的正式发布条件。要求固定混服、三平台轻量原包、双客户端、重启读盘、对照测试、源码完整性和运行包复验通过。全套官方 API 的行为验收仍未完成。发布记录与限制见[兼容清单](standalone/tests/reference/release100/AUDIT.md)。历史章节记录当时的发布条件。

### 从哪里开始排查

| 入口 | 职责 | 验证位置 |
| --- | --- | --- |
| `GameLoader`、`TransformPlan`、`GamePatches` | 管理会话、平台选择和有序改写。按方法、字段和描述符检查重复定义。校验覆盖专服 307 个类和客户端 387 个类 | `BootstrapVerify.py`、`BootstrapGate.java` |
| `ProcessorServices`、`net/neoforged/neoforgespi/transformation` | 只装配来自已选择 NeoForge 档案的标准处理器服务。拒绝重名、依赖环、生成模块和无法满足的访问转换顺序，元数据预读不触发最终回调 | `ProcessorCheck.py`、`ProcessorHarness.java`、`ProcessorProbe.java` |
| `AccessTransforms`、`BlockNotificationPatch`、`ChunkActivationPatch` | 缺失的访问规则仅在证明确无调用时跳过。保留方块通知、加载中区块和库存失效的原版执行顺序 | `BootstrapChecks.java`、`AuthorSessions.py` |
| `InteractionPatches`、`InteractionEvents`、`WorldEventsPatch` | 物品使用、经验、弓、投射物、区块、成长、战利品、装备、摔落和骑乘事件。区块读写直接复用原版的局部变量，避免破坏局部捕获 | `InteractionLive.java`、`WorldLive.java` |
| `PickedStack`、`ComponentSuppliers`、`PlatformInterfaces` | 保留带玩家的方块选取与原版选取签名，统一组件延迟引用和网络方向接口。ABI 扫描与运行时共用父接口映射 | `corpus/comparison.json`、`profiles/architecture/` |
| `StoragePatches`、`PlayNetwork`、`PayloadBuffers` | 注册表缓冲区沿用协议提供的包装器，保留同一连接上下文和写入上限。可选通道在协商前完成登记，重复登记按 Fabric 契约拒绝 | `FabricNetworkChecks.java`、`profiles/small/` |
| `FabricApiBundle`、`NestedArchives`、`fabric_slice.py` | 区分轻量与完整模块。轻量接口和对应 Mixin 取自固定官方模块，完整模式沿用原模块。不要把两个模式同时装到同一类上 | `LightTransfer.java`、`api/fabric-loader-comparison.json` |
| `CapabilityProvider`、`AttachedCapabilities`、`AttachmentHolder` | Forge 能力惰性初始化与失效，NeoForge 附加数据的字段存储、同步及条件序列化。原有未知数据保留机制继续生效 | `PlatformData.java`、`TransferAttachments.java` |
| `HopperPatches`、`HopperTransfers`、`PlainItemTransactions` | 同时保留原版、Forge 和 NeoForge 存取路径。提交前重查库存、拓扑及占用，核对拒绝时的实际数量与提交记录 | `session.py`、`MultiProbe.java`、`SavedMulti.java` |
| `ClientLayers`、`ForgeTessellation`、`ClientRenderState`、`client14` | 屏幕层、输入、工具提示、模型数据、实体和地图渲染状态。区块编译器保留原版调用点，模型渲染器内委托给带 ModelData 的重载 | `ClientApiCheck.py`、`ClientEventWitness.java`、`api/baking.json` |
| `BukkitGameplay`、`SurvivalHooks`、`EffectActions`、`WorldInteractions` | 插件事件、实体与物品状态、TNT、载具、拾取和方块操作。插件监听器返回后检查实体和手持物仍然有效 | `BukkitCheck.py`、`PublicEvents.java` |
| `PotionPatches`、`FishingPatches`、`PhysicalPatches` | 投掷药水的目标和强度、鱼竿状态、压力板、拴绳、滑翔与驯服。已接入的触发范围由 `src/plugin/resources/mc/unity/plugins/game-events.tsv` 描述 | `api/bukkit/`、`api/light/` |
| `ReleaseGate.py`、`delivery.py`、`tools/distribution.py` | 核对服务端、客户端、原包、观察程序和世界数据。仅打包可公开的证据、源码和可重新链接的运行目录 | `verification.json`、`clean-source.json`、`SHA256SUMS` |

以上测试脚本在 `standalone/tests/reference/release100/`，证据路径相对 Evidence ZIP。协议字段中保留了部分早期版本编号，用于与先前操作序列逐项比较。测试观察程序位于 `standalone/src/client-example/` 和对应参考测试目录，不进入正式运行包。

### 构建与复验

使用 JDK 25、Python 3.11 或更新版本。提供未经修改的 26.2 服务端包、安装完整的原版客户端目录和独立输出目录。以下示例从源码根目录执行，假定输入已准备好。构建工作区、缓存和 QA 输出应位于 E 盘。选择空目录，防止旧实例或证据混入新一轮。

```powershell
$env:UNITY_BUILD_WORK = 'E:/UnityQA/100/tmp'
$env:UNITY_BUILD_CACHE = 'E:/UnityQA/100/cache'
$env:TEMP = $env:UNITY_BUILD_WORK
$env:TMP = $env:UNITY_BUILD_WORK
New-Item -ItemType Directory -Force -Path $env:TEMP, $env:UNITY_BUILD_CACHE
java '-Dmc.unity.buildOutput=E:/UnityQA/100/rebuild' standalone/Build.java . E:/inputs/mojang-server-26.2.jar
python -B tools/distribution.py E:/UnityQA/100/rebuild/unity-loader-1.0.0.jar E:/UnityQA/100/rebuild-slim
```

架设游戏实例请用生成的完整运行目录。内部编译产物用于 API 测试和独立库拆分。需要观察程序时，在 Java 命令增加 `-Dmc.unity.buildClientWitness=true`，最后再传入原版客户端根目录。若调整客户端接口实现，用 `standalone/adapters/client14/build.py` 依次传入内部编译 JAR、客户端根目录和重编目标，再核对 `standalone/lib/SHA256SUMS` 和 `ClientParents.java` 的生成结果。

本次本地基线为 0.7.2 的 beta5，正式复验目录为 `E:/UnityQA/100` 下的 `game27`、`game27-slim`、`evidence/game27` 与 `runs/*-game27`。前面的试验目录只能用于定位失败原因。发布使用以下两种不同的 SHA-256 口径。

| 产物 | SHA-256 |
| --- | --- |
| 独立运行目录中的核心 JAR | `3a045d126ebaeeb5c288db6b64956979a68277ba0f39d7558b78dd8cb9857ef6` |
| 内部编译及 SDK 对照 JAR | `5cab4e1d91224aabca1eb57d0a394cc3a20501d1df312452b1142fe01988520b` |

1. `Verification.py` 依次运行 bootstrap、processors、sdk、contracts、purity、client、fabric、launcher、forge、neo、bukkit、machines、signals、reload。各进程在各自目录运行。用 `survey72.py` 对照上一版和本版，`upstream72.py` 对照上游，`originals72.py` 与 `AuthorBoundaries.py` 检查真实原包。
2. `session.py` 的 `--base` 指向原有 108 模组与 18 插件基线。先运行原组合，再加 `--expanded` 和固定语料目录，记录原始冲突。加 `--without-lithium` 测试 111 模组组合，或提供 `--config-input` 隔离配置目录测试 112 模组组合。配置内容见兼容清单。不要给生产加载器增加自动改写规则。
3. `light.py` 和 `AuthorSessions.py` 使用独立游戏目录。后者为 small、architecture、animation、lithium、sodium 分别传入 `--count 2 --restart`。`ChunkRestart.py` 使用轻量世界副本，在远端区块验证写入和重新加载。原版客户端复验使用 `review46/vanilla.py`，剪贴板和 SQLite 重启复验使用 `review61/plugins.py`。两者均使用本版独立运行核心。
4. `delivery.py` 用 `--build` 指定内部编译目录、`--run` 指定本版原组合、`--base_sdk` 指定上版 Evidence 的 sdk 目录，另需 `--metadata`、`--cache` 和新的 `--delivery` 目录。测试输入涉及第三方 SDK、游戏和模组原包，公开 Evidence 提供标识和散列，不附本机世界或测试原包。
5. 检查三个 ZIP、`SHA256SUMS` 和 Evidence 的逐文件清单。解压后跑 `--prepare-only`，在隔离副本修改库字节，确认完整性校验拒绝启动。公开后从无登录下载地址复核。公开标签在打包后创建，`tagCreatedAtBuild` 用于记录归档生成时的状态。

### 容易退化的地方

- 新增方法、事件和 SPI 必须有通用调用路径。预检、声明覆盖、成功启动、双端操作和离线世界数据分别计数。测试原包不能成为生产代码的分支条件。
- 原生 NeoForge 的命令事件在替换解析结果后仍沿用已取得的命令源。只设置异常而未取消时遵循固定上游的实测结果。
- 客户端渲染、可选网络通道和区块生命周期都可能有多个平台的 Mixin 同时处理。改写时保留原方法描述符和局部变量形状。独立原包启动通过后还要重跑旧组合。
- 进服和存档对照失败时保留失败目录。可选库、权限和领地功能均须在目标环境重新验证，具体限制见兼容清单。

## 0.7.2 Beta 本地候选

MC 26.2、JDK 25。基于 0.7.1 交付的 Source ZIP 复制新目录。构建与测试位于 E 盘 UnityQA 的 072 目录。当前验收输入为 beta5、beta5-slim、runs/release-beta5、runs/light-live-beta5、evidence/beta5。beta1 生成条件重定向冲突、beta2 滚轮局部变量冲突的失败日志保留在各自目录。不能把旧候选收据当成 beta5 的通过证据。

- 运行核心 SHA-256 为 `194ac49eb702ccf6b97986354cccd783a42b3a9c52a66149516df33b06d9d9f7`。
- 内部编译与 SDK 对照 JAR SHA-256 为 `f83bac8714f5e9f3cc6ed6bd71aecbb1e928bfccd2ee1e295873086b68f0a245`。
- 正式发布需要全部官方 API 行为验收。本轮只交付本地 ZIP，不替换旧版本。

| 位置 | 维护要点 |
| --- | --- |
| Gameplay72Patches、PlaySignals | 使用原版治疗、合成与熔炼结果槽、进度、维度、消息、活塞及生成判断。保留原版生成检查的两处调用供 Mixin 定位。显式否决在跨平台派发中保留。只在轻量模式派发 Fabric 消息，完整模式使用官方模块 |
| ClientInputPatches、ForgeFramePatches、ForgeClientEvents | 读取原有滚轮操作数，避免引入额外 Vector2i 破坏局部变量捕获。用同一个 ReloadState 和 Bakery 发布完成事件。对照实际 GPU 客户端日志中的 U72_MODELS |
| ForgeRegistries、LiveTags、ConditionCodec | 注册表视图按原版注册表查询，标签每次解析当前绑定，空标签与未定义标签分开处理。Forge 条件单独注册并从 ReloadTags 取当前快照 |
| DataMaps、DataMapHooks | 数据映射合并保留来源键，按替换与自定义 remover 处理。发布完整快照后再发更新事件。反向查询依赖快照变化 |
| ModFileDiscoveryAttributes、ModsFolderLocator | 实际父归档来自加载域。目录扫描忽略隐藏文件与已定位路径。只支持实现过的发现接口，未替换整个 FML 启动器 |
| review72/fabric_slice.py、ClientParents.java | 轻量模块从已锁定的 Fabric 0.161.0+26.2 原包提取，校验 SHA-256 并保留许可。生成客户端父类表要读取主 JAR 的 Fabric 导出索引，不能按模组 ID 例外放行 |
| verification.json、corpus/comparison.json | 静态扫描按原包、平台、描述符和 ABI 分开计数。Lite 的 274 个 API 类文件包括内部类。不可把 128/150 静态无缺失解释为运行兼容率 |

### 复验顺序

1. 按 JDK 25 运行 `java -Dmc.unity.buildClientWitness=true -Dmc.unity.buildOutput=<build> standalone/Build.java . <bundle> <client-home>`。设置 UNITY_BUILD_WORK、UNITY_BUILD_CACHE 和临时目录在 E 盘。用 `python -B tools/distribution.py <build内的JAR> <build>-slim` 组装独立运行目录。客户端适配器如有修改，用 `standalone/adapters/client14/build.py` 按已锁定 SDK 重编，并核对独立库清单及对应源码。
2. 使用 `standalone/tests/reference/review72` 下的 Verification.py 运行 bootstrap、sdk、reload、contracts、purity、client、fabric、launcher、forge、neo、bukkit、machines、signals。Bukkit 组包含 Placement72 版测试场景，沿用 Placement71 类名。用同目录 survey72.py 对照旧版内部 JAR 与本版内部 JAR、固定语料目录、缓存和输出目录。upstream72.py 输入本版内部 JAR、原生 SDK 目录、缓存和输出目录。originals72.py 输入运行核心、缓存、EULA、原包语料目录和输出目录。
3. session.py 与 light.py 的 --base 指向 071 的 runs/release-beta4，--build 指向独立目录，--sdk-build 指向内部编译目录。主组合复用上版的事务协议字段以保持断言可比性。Api72.java 只用于轻量模式独立测试。未向原包注入测试能力。18 个第三方插件的启用情况与功能证据分开。
4. delivery.py 必须核对两个角色两次进入的模型结果、两边聊天记录、相同测试源、原包散列、离线区块、背包、清洁源码重建和运行库。证据摘要与遗留问题见 [验收清单](standalone/tests/reference/review72/AUDIT.md)。未验证事件仍有 70 种。无法据此推断真实线上账号或原生 Linux 和 macOS 的运行情况。


## 0.7.1 Beta 开发候选

工作区以 0.7.0 的源码归档为基础。运行目录在 E 盘 UnityQA 的 071 目录，本次最终构建编号为 beta4。归档只取 `runs/release-beta4`、`runs/light-live-beta4`、`evidence/beta4`。此前的失败实验、快照和预演目录不参与交付。主程序 SHA-256 为 `43a5f2fa36da58af40feb3f2c4489d15069aea5475776d97457a24484c9816d8`。编译对照 JAR 为 `2a66ab527878886a65c8be5696b0d028cc01264e73bb6f2c2af740725654bd77`。两个散列对应不同布局。

| 维护入口 | 关键约束 |
| --- | --- |
| TransformPlan、GameLoader、UnityMixinService | 显式阶段与阶段内次序。JDK 25 生成通用树变换栈图。保留原始标记，移除硬填的交互分支帧。只在当前加载域复用 JAR。保留 ASM 树的部分形状改写、第三方 Mixin 和原帧模组注入。BootstrapGate 同时验证服务端与客户端 |
| LoginSync、PluginLoginPatches、ServerHooks | 分连接认领查询，确认注册表后再启动插件异步预登录。回调恢复与主线程轮询共享一次性标志。主机名来自握手包，插件属性在调用原版之前合入，认证 UUID 与姓名不变。不能假设其他登录 Mixin 总会重复调用验证方法 |
| Placement、LivingFlow、PlayerLife、PluginTasks | 实手与物品上下文分开。覆盖背包保留时同步决定实际掉落。启动期异步任务独立执行，取消和关闭时结算 Future |
| ForgeWriteJournal、BackingWrites、InventoryRoutes、Transaction | 可逆写入记账，可观察的一次性路线核对底层变化，无法保证回滚的终端操作分离。区块或相关库存失效时再次核对。禁止将不透明提供者当成无条件可回滚的物理库存 |
| ReloadTags、ConditionalData、DataMaps | 条件、数据映射与流体原料使用待绑定标签。更改配方或标签时运行 ReloadVerify。保留本来就无有效物品的原包解析错误，不维护模组列表 |
| FacadeBuild、BlockFacade、BlockViews、BukkitBlockStages | 生成 CraftBlock 和缺失抽象方法的显式失败分支，读取原生状态。世界、服务器和玩家外观保留接口默认方法。事件接线表在 src/plugin/resources/mc/unity/plugins/game-events.tsv，未验证注册见 sdk/traffic/report.json |
| distribution.py、package_single.py、review71/delivery.py | 从内部编译 JAR 生成独立运行目录。核对库清单、嵌套类哈希、归档源码和程序包。禁止将编译 JAR 单独交付，或用另一轮结果替换对应候选的收据 |

### 验收与复现

1. 使用 Java 25，自行提供版本锁定的 26.2 原版服务器与客户端。设置 `UNITY_BUILD_WORK`、`UNITY_BUILD_CACHE`、临时目录和 `-Dmc.unity.buildOutput` 至 E 盘。`java -Dmc.unity.buildClientWitness=true -Dmc.unity.buildOutput=<build> standalone/Build.java . <bundle> <client-home>`，再用 `python -B tools/distribution.py <build内的JAR> <build>-slim`。
2. 进入 `standalone/tests/reference/review71`。运行 `Verification.py --help` 核对固定输入，依次执行 bootstrap、contracts、purity、bukkit、sdk、forge、neo、client、reload、fabric、launcher、machines、signals。测试输出在 `evidence/<build>`。扩展的 Bukkit 测试另跑在 `evidence/<build>/placement`，带 Placement71，Paper 与 Unity 用同一个插件。用 `session.py` 与 `light.py` 指定 `--build` 为独立运行目录，`--sdk-build` 为内部编译目录。原版缓存和已同意的 EULA 由测试环境提供。
3. `delivery.py` 读取原包散列、批量事务、实时观察、离线区块和背包。运行 SchedulerCheck，重编探针，复扫 SDK，并从 Source ZIP 离线重建，再核对运行目录和 ZIP。静态热度统计只数顶层输入文件的直接引用，不展开反射和继承。见 [验收说明](standalone/tests/reference/review71/AUDIT.md) 与 [逐项表](standalone/tests/reference/review71/review-status.tsv)。
4. 本轮执行环境为 Windows、Git Bash、回环离线身份。Linux CI 已定义，未在 GitHub 上运行。候选没有通过完整 SDK 行为门槛。不要打标签。


## 0.7.0 Beta 开发候选

源码 `D:/测试/Unity-0.7.0`，构建与测试 `E:/UnityQA/070/`，主服 `runs/acceptance/`，轻量隔离服 `runs/light-live-beta1/`。候选 beta1 的 JAR SHA-256 为 `1b7de7b676c8218fff0ed858f485665b02dd1ae460446e571eaa2dd77f5f781a`。

| 位置 | 行为及维护要点 |
| --- | --- |
| BackingWrites、ForgeWriteJournal、PlainItemTransactions | 执行 Forge 写入时采集 ItemStackHandler 和容器包装器的实际槽位。失败时先恢复捕获的底层变化，再处理仍未恢复的公开槽位，复验数量与组件。单写入和多写入共用撤销流程。未知提供者仍需可观察、可逆的操作。 |
| InventoryRoutes、PlainItemTransactions.stage | 非 tick 端点起始监听其坐标与区块，在能力查询和模拟期间补入实际读取的下游坐标。跨维度或超过 2048 个位置时保守失效。本次同区块无关挖掘复测中直接访问了独立抽屉。 |
| Forge 的 fluids、common/util | 新增 FluidType 属性、方块和桶包装器、容器收纳等接口。收纳实写拒绝时按差量恢复流体；不支持反向恢复的处理器会报错。工具类独立对照 47 项，另有共用数据层的 17 项和 Unity 专项 40 项。 |
| NeoForgeRegistries、FluidIngredientCodecs、ConditionContext | 真实世界验证 3/6/9 类流体、配方类型和条件注册。流体配方通过同步的额外注册表按数字 ID 编解码。升级时核查待绑定标签内部字段及 500 单位流体往返。 |
| Fabric lookup/v1、BlockSupport、PlayerLookup | 轻量模式按会话维护 provider，BlockApiCache 复用方块能力失效通知。完整 Fabric API 使用官方模块。单独用 light.py 验证缓存从空到有、替换、移除与双客户端玩家查询。 |
| review70/session.py、MultiProbe.java、SavedMulti.java | 22 个首轮库存观测点和完整重启。停服后独立核对四个网络端点、两个抽屉、木桶、双方背包及三类物品总数。NeoApiWire 在真实服务端检查流体配方、条件及协商。 |
| review70/delivery.py | 复编观察插件并核对原包、证据、SDK 清单和源包。ForgeApiCompare.py、NeoApiCompare.py、FabricApiCheck.py 的实测结果分别位于 Evidence 的 api 子目录。 |

与 0.6.9 相同的 22134 项 SDK 声明中，Forge 新增匹配 23 个类型、173 个成员；NeoForge 新增 42 个类型、471 个成员。上版已匹配项无退化。静态匹配、独立上游对照和原包联机验收是三类证据。正式标签条件仍为全部官方 API 完成行为验收。

## 0.6.9 Beta 开发候选

源码位于 `D:/测试/Unity-0.6.9`，构建和双端实测在 `E:/UnityQA/069/`。候选 `beta1` 的实测加载器 SHA-256 为 `eaa866db8de75128bcb45fd755d10deab54cee34ee607513c68c2aea45c675df`。

| 文件 | 维护要点 |
| --- | --- |
| PlainItemTransactions.Batch、Reservation | 每条记录使用方块实体、面、平台和槽位定位。同槽同物品同向的操作合并；不同槽位及不同普通处理器可一起进入根事务。一次性预约可加入当前作用域，重叠的独立预约拒绝合并。 |
| ForgeWriteJournal、commitForge | 预检全部普通写入，执行前按当前端口重新模拟。记录实际变化的槽位和组件，包括自动路由槽；出现异常、短写或别名冲突时逆序恢复经核验的差量。第三方单向或不可见写入无法保证完整恢复。 |
| review69/MultiProbe.java、session.py、SavedMulti.java | 观察插件额外计入测试环境，两个客户端均有实测窗口记录。双控制器共三槽，测试 192 件、部分接收 135 件、撤销和只提交父层。停服后独立检查区域文件、两个玩家 NBT 和三种物品的总数。无网络发现足迹的独立端点仍沿用保守失效。 |
| review69/ForgeApiCompare.py、ForgeApiTanks.py、NeoApiCompare.py、FabricApiCheck.py | 官方 SDK 同一消费端差分。流体储罐比较两侧均使用 Unity FluidStack，不能据此推断 Forge 原生数据层完全一致。各结果与加载器散列及测试源码一并归档。 |
| review69/delivery.py、ExactContract.java | 打包前检查真实插件启用、观察代码重编译、部分接收及多写入故障撤销，并比较与 0.6.8 相同的 22134 个 SDK 声明。 |

Forge 新匹配 21 个类型、181 个成员，NeoForge 新匹配 61 个类型、451 个成员。上版已匹配声明没有退化。静态覆盖与实际行为分别记录。Forge 40/40、NeoForge 175/175 上游样本已通过。完整官方 API 行为验收仍未完成，本次保持本地候选。

## 0.6.8 Beta 开发候选

源码 `D:/测试/Unity-0.6.8`，构建、运行与验收 `E:/UnityQA/068`，候选 `rc2`。实际运行 JAR SHA-256 为 `3559245a3582eea00c174cd58b269da2abce2426ebb7d4b2a7620d61df605d33`。

| 位置 | 维护要点 |
| --- | --- |
| PlainItemTransactions.stage、Batch | 真实处理器模拟同槽累计请求，按本次增量返回。快照记录该层全部已暂存的变更，因此子事务撤销后父层原有数量仍可读取。仅普通 Forge 的同一端口与槽位、同方向、相同资源可以合并为一次最终写入。 |
| Change.apply、settleExact | 原生操作先登记可撤销日志。根提交前复查路由、端口、组件、数量和模拟结果；若普通处理器最后发生可逆短写，仅撤销可核对的准确差量。拒绝复原的非标准提供者会报错。 |
| Reservation.enlist | 由调用方将跨 tick 的一次性预约加入当前作用域，保留其自有参与者。等待玩家时原根事务已关闭，持有其他原生日志的事务不得拆成预约。 |
| review68/MixedProbe.java、session.py | 上游 move 和 moveStacking 收到真实非空的子事务。独立记录验证嵌套撤销、根回调次数和先取走物品后的冲突。混装服保留 108 个模组和原有 18 个插件，观察插件另计。 |
| review68/ExactContract.java、SavedBulk.java、delivery.py | 130 组短写返回值及可逆复原、72 组原有部分接收、离线读盘、插件字节复编、发行包冷重建与散列核验。实测和边界详见同目录 AUDIT.md。 |

Forge 40/40、NeoForge 175/175 上游样本在原生平台和候选通过。静态成员匹配 Forge 2883/8689、NeoForge 4772/10629。完整官方 API 行为门槛仍开放，本地候选未打标签。

## 0.6.7 Beta 开发候选

源码位于 `D:/测试/Unity-0.6.7`，生成物、服务端、客户端、测试存档和交付位于 `E:/UnityQA/067/`。实测加载器 SHA-256 为 `e1e2c4439c73b2e4ef16b65c539d584a9ea0c47c38e0badec55bdc93a1ffcc9c`。

| 文件 | 维护要点 |
| --- | --- |
| BulkItemTransfer、ResourceHandlerUtil | 处理标准根级 move/moveStacking 和跨 tick 批量预约。先模拟两端空间，再为 NeoForge 一侧准备可撤销的逐件状态；普通 Forge 接口一次实写，按供应者返回实收量结算，避免短收后盲目逆写。 |
| ItemTransfers、PlainItemTransactions | 同步 Forge 调用返回实际余量或提取结果。可单独结算的普通处理器可以一次传递一组。外部事务有其他参与者时保留原有提交与撤销契约。 |
| InventoryRoutePatches、InventoryRoutes、CapabilityChanges | 按网络发现时观察到的坐标和关联区块校验预约。运行保留原版 tick 调用及异常语义；监听位置采用弱引用的失效标记，世界关闭时释放。无可用足迹或超过 2048 个位置时保守失效。 |
| review67/session.py、BulkProbe.java、SavedBulk.java | 查证作者能力来源与双端窗口，核对 64 件整组、双向 7 件部分接收、满目标、同区块无关变动、拆线和抢取。离线读盘核对 121 件物品和两份玩家背包。 |
| review67/PrefixContract.java、RouteAnchors.java、delivery.py | 分别检查部分实收的结算、两个原版调用及异常处理优先级，并复编观察插件、重新计算作者散列、从源码包冷重建实测 JAR。 |

上游对照通过 Forge 40/40、NeoForge 175/175。全量官方 API 行为尚未验收通过，候选未打正式标签。

## 0.6.6 Beta 开发候选

开发目录 `D:/测试/Unity-0.6.6`。构建、服务器、隐藏客户端、存档、上游测试及归档均在 `E:/UnityQA/066/`，加载器 SHA-256 为 `27fe22410a26191ca406f4d8285cd0395abff063c497d0dd4691618b190000f9`。

| 文件 | 维护和验证要点 |
| --- | --- |
| PlainItemTransactions、ItemTransfers | 普通 Forge 网络处理器按真实端口做只读模拟，原生 NeoForge 写入先加入可撤销日志，最后提交单件 Forge 写入。重新解析可能更换包装对象的能力，并核对原数量、组件和世界拓扑版本。复合连接器可以转发至同一事务的最终 Forge 写入。 |
| PlainItemTransactions.Reservation | 跨玩家操作时通过 reserve(root, player) 暂存并关闭根事务；commit 重新验证当前玩家连接、拓扑及库存，close 放弃一次性预约。此 API 仅允许拆出完全由桥接层暂存的事务。 |
| CapabilityChanges、Platforms | 复用现有方块变化、能力失效与区块卸载通知递增维度版本。世界或会话关闭后释放版本记录。长时间等待时无关方块变化也可能使预约作废。 |
| Transaction、ItemStackHandler | 准备阶段保留原生事务，阻止递归关闭。失败逆序撤销，桥接脏标记延迟到成功提交后。稀疏物品 NBT 在临时槽列表解码，再替换原列表中的槽内容。 |
| review66/NetworkProbe.java、session.py | 探针只调用作者提供的能力。在两个真实客户端之间分别验证经过控制器和连接器的存取、实际拆线、会话断开、原版菜单先取走物品及重连。 |
| review66/SavedNetwork.java、delivery.py | 读取停服后的区块区段与两份玩家 .dat，核对所有原包 SHA-512、插件实际启用、运行探针与重编译字节，并由最终源码离线冷重建。 |

同一批上游用例在原生及 Unity 上均通过 Forge 40/40、NeoForge 175/175。静态成员匹配数仍为 Forge 2883/8689、NeoForge 4772/10629。官方全量行为门槛保持开放。

## 0.6.5 Beta 开发候选

源码在 `D:/测试/Unity-0.6.5`，运行、构建、隔离服、双客户端以及交付在 `E:/UnityQA/065`。实测加载器的 SHA-256 为 `1603a357c4160147e2e1de247ab94d24d20f7c0c29f0f44f442fef628700455d`。

| 文件 | 维护要点 |
| --- | --- |
| ItemTransfers、PlainItemTransactions | NeoForge 访问普通 Forge 处理器时保留面向及物品组件。副本来自方块实体类型和原生存档。内层快照记录副本及操作序列长度；外部修改原库存后拒绝提交。对需世界连接的外部仓库，不能从本轮推断可写。 |
| Transaction、neo-transfer/build.py | 根事务关闭时先进入准备阶段，处理完 Forge 写入后才结束其他 NeoForge 日志。运行包随附实际编译的 LGPL 源码。 |
| Content | 在配方序列化器注册阶段，先处理已有方块或物品的命名空间，再处理仅声明序列化器的组。同组沿用原来顺序；登录时仍逐个校验公共数字 ID 和名称。 |
| ExtendedMenus、GameplayEventPatches、TooltipBridge、ClientSurfacePatches、StorageClient | 对接 Forge 容器额外数据、堆叠和拾取事件，以及客户端 Tooltip 工厂、模型数据和可修改的烘焙模型。覆盖证据以本轮实际调用为限。 |
| review65/session.py、TransferProbe.java、SavedMachines.java、delivery.py | QA 插件只调用公开能力。两名玩家分别发起正、反向事务，两端读取菜单和抽屉更新。独立 NBT 读取器核对停服后的实际库存和两份玩家存档。 |

上游原生对照和 Unity 均通过 Forge 40/40、NeoForge 175/175。静态公共及受保护成员匹配为 Forge 2883/8689、NeoForge 4772/10629。全量行为验收尚未通过，本候选未打标签。混装启动中的 WorldEdit 属性与 Tiny Pipes 数据加载提示见 Evidence 的 startup-observations.json。

## 0.6.4 Beta 开发候选

工作目录 `D:/测试/Unity-0.6.4`，构建、运行、日志、存档与交付均在 `E:/UnityQA/064/`。本候选为 `beta10`，JAR SHA-256 为 `54cb7694ecdd847177ef0acbcbce04238703c9d7f391dcbc780d023574327574`。保留上一版交付物。正式标签条件仍为全部官方 API 行为验收通过。

| 实现 | 验证和边界 |
|---|---|
| BukkitPatches、DamageEvents、DamagePlan、LivingFlow | 先计算无副作用的修饰器供插件读取或编辑，再将选择应用于对应的扣血阶段。保留 Forge 和 NeoForge 的伤害钩子。同一插件的 12 组逐项差分见 comparison.json。 |
| HopperPatches、HopperTransfers、InventoryMoves | 漏斗查找容器完成后接入，先于实际转移提交。对 HopperBlockEntity 的插桩在 Mixin 之后，保留 Fabric 官方模块对原版局部变量的捕获。菜单 Slot 补入 getSlotIndex 等上游入口，Quiet Quarry 的原生菜单可显示输出。 |
| ItemTransfers、InventoryCaps、BlockCapability | 原生注册提供者优先。双向转换保留面、物品组件和嵌套事务。Forge 可恢复的槽位映射成 NeoForge 事务，未提供写回能力的普通 IItemHandler 只读。测试夹具在 Storage Delight 原包抽屉上公开真实槽位；Quiet Quarry 和 Tom’s Storage 使用各自原包的 NeoForge 注册。 |
| ProtectionHooks、PlayerLife、Attachments、AttachedCapabilities、CraftHumanEntity | 取消操作按来源退回，死亡按 keepInventory 和死亡事件处理待返还物品。实体 PDC 只写 BukkitValues，读取旧的 Unity 布局；ForgeCaps 按提供者替换当前值。登录前缓存的 Player 在连接确立后跟随真实重生对象。 |
| NestedArchives、Platforms、CommandSuggestions、ClientCommandTree | 修复别名与 breaks 的处理及静态订阅者的模组上下文。由 Full Fabric 管理的实际归档按来源去重。Paper 事件使用独立的发往客户端的命令树，运行时监听与注销不改原版命令树。 |
| review64/session.py、Machines.java、Behavior.java | Machines 夹具操作原包方块实体；session 驱动 Paper 与 107 模组/18 插件组合，两名实际客户端隐藏窗口运行，分别关闭并重新进入同一个存档。 |
| review64/SavedTransfer.java、delivery.py | 停服后仅使用原版 NBT 类读取 MCA 和双方 playerdata，同时核对普通 Inventory 与 26.2 的 equipment 字段。交付前冷重建源码 ZIP，复验 JAR 及 Evidence 内每个文件。 |

权威结果为 `runs/beta10-{paper,unity}/result.json`。机器测试以 9+4 颗绿宝石开始，停服后独立读回 6+6+1；耐久损伤为 17 的镐只在抽屉中出现一次。两套服务端的装备在重启前后分别相同；混装的 Keep But Penalty 死亡惩罚与裸 Paper 的最终装备损伤差异已在审查表记录。固定语料 3×50 分别为 Forge 35、NeoForge 39、Fabric 44 个静态清零，无未解释的新缺口。官方 Forge 40 项及 NeoForge 175 项参考 JUnit 对照独立于这些统计。

审查条目与各自证据范围见 [0.6.4 审查表](standalone/tests/reference/review64/AUDIT.md)。

## 0.6.3 Beta 开发候选

上一份交付源码为 0.6.2 Review。当前源码 `D:/测试/Unity-0.6.3`，构建与测试 `E:/UnityQA/063`。验收 JAR 的完整 SHA-256 为 `02219a9f906bee3b886cfe9f97200563400f7600b807a88bbc59a8dd14ae5757`。下表用于从源码和收据恢复工作。

| 子系统 | 主要入口 | 回归证据 |
|---|---|---|
| Paper 物品、物品栏、命令 | BlockViews.Stack、StackComponents、PluginRegistries、MenuViews、PluginChest、Host、CommandSuggestions、SocialPatches | host/ 对照同一插件，strict/ 单独检查作者原包 |
| 加载、注册、资源与条件 | NestedArchives、FabricAdapter、LoaderView、WorldRegistries、Content、Platforms、NeoBus、DataMaps、MaterialDataPatches | platform/、maps/ |
| 物品返还与跨版本数据 | WorldProtectionPatches、ProtectionHooks、Attachments、PersistentTags | refund/ 和 saves/ |
| Forge 能力与客户端 | CapabilityAttachmentPatches、AttachedCapabilities、InventoryCaps、ForgeCommands、HandRendering、client14 的 ForgeClientEvents | capability/ 官方双宿主对照与 matrix/ 实际原包 |
| 交付 | `standalone/tests/reference/review63/delivery.py` 校验每项结果、失败重试记录、原包、静态差异、对应源文件和归档散列。源码解压后在独立目录重建。 | clean-source.json、verification.json、SHA256SUMS |

固定 150 包静态清零数为 Forge 35/50、NeoForge 39/50、Fabric 44/50；未匹配引用分别为 127、72、42。Forge SDK 静态匹配 374/1162 个类型、2832/8689 个成员；NeoForge 匹配 748/1654 个类型、4772/10629 个成员。222 份去重原包的方块与物品扩展清单尚余 225 项。本轮主要增加能力挂载、事件与常见物品、容器行为，注册和静态匹配只算对应层的证据。

构建与验收均沿用独立内核。详细的 C01–C12 结果、分歧和未完成事项见 [0.6.3 审查表](standalone/tests/reference/review63/AUDIT.md)。

## 0.6.2 Harvest 审查修订

运行 JAR：`323414a6c528dfc00d1a94d628a6e59cf4fd7b25cb596ad32dd5c6a3244330cc`。源码工作目录为 `D:/测试/Unity-0.6.2-review`，构建、运行实例、证据和交付分别在 `E:/UnityQA/062-review/{rc10,runs,evidence,delivery}`。前一份 0.6.2 快照保存在 `E:/UnityQA/062/candidate`。

| 子系统 | 修改和回归入口 |
|---|---|
| 插件加载、命令、调度与消息 | PluginFile、Host、PluginTasks、BukkitViews、MenuViews、DamageEvents。检查 review62fix/host.py、transaction.py 和 DrainProbe.java。 |
| 动作与世界保护 | Actions、Placement、ActionPatches、WorldProtectionPatches、ProtectionHooks、BukkitProtection。新挂点和原有 ProtectionPatches 分开，避免两次注册同名转换。game-events.tsv 记录实际触发位置。 |
| 注册、资源和配置 | Content、Platforms、DataMaps、LootModifiers、ModConfig、FabricVersions、FabricAdapter、GameLoader 和 NestedArchives。review62fix/data.py 验证上次有效快照，metadata.py 验证加载结果和官方谓词。 |
| 平台扩展 | RecipeSync 转发 Forge 的上游数据包事件；MiningPatches 和 ItemDamageExtensions 转发 NeoForge 的经验修补与物品耐久查询；轻量 Fabric 的破坏事件经 Events 的会话信号收束；完整 Fabric 使用官方模块。platform.py 和 fabric.py 的参考运行复用同一份测试模组。 |
| 混装与存档 | review62fix/matrix.py 复用 contracts62 的原断言，世界准备显式使用 minecraft:tp、minecraft:clear、minecraft:gamemode、minecraft:item。原版与插件同名命令由 host.py 独立对照。 |
| 发布 | 交付包使用源码重建、Evidence 逐文件散列、分平台 JUnit 与 SDK 静态清单。SDK 符号存在仅证明二进制签名，运行结果最多证明对应场景。全部官方行为验收通过后才能打标签。 |

审查 29 项、两条流程意见、各项用例及边界见 [AUDIT.md](standalone/tests/reference/review62fix/AUDIT.md)。Carry On 的 MixinExtras 重复类问题已解除，它随后命中 Forge 实体能力挂载事件缺口。专服和客户端的原包哈希在 Evidence 的 matrix/result.json。项目运行时代码继续使用通用接口。

普通模式和严格模式的接受范围不同。LuckPerms 5.5.71 可在常规组合启用；严格模式仍缺 Paper AsyncTabCompleteEvent；常规模式另报告 AsyncPlayerSendCommandsEvent 缺少触发点。两种登录事件、维度完成通知与控制台命令均有单独测试。WorldGuard 的生物生成监听还会查询 Bukkit Tameable；动物与马分别通过原版 isTame 和 isTamed 读取状态，world/ 验证已驯服的马和未驯服的狼。

本轮重扫 3×50 固定作者包与 222 份去重扩展样本，方块/物品扩展剩余 225/372。Evidence 的 corpus/top20.json、ranking/extensions-ranking.json 和 sdk/sdk-symbols.tsv 分别回答语料高频缺口、扩展成员调用位置、全 SDK 静态匹配。完整性未知的反射路径请用实际模组行为单独举证。

## 0.6.2 首轮候选恢复点

本轮 JAR `9e49d562ce363bb99c40c644eeb219d465d54593673cbbc45a692f575a5b0c7b`，源码在 D 盘版本目录，构建、测试和交付在 `E:/UnityQA/062/`。当前归档目录为 `candidate/`。两个平台的官方全量行为门槛仍未满足。

| 实现与脚本 | 维护注意点 |
| --- | --- |
| `UnityBlockExperience`、`Actions`、`GameplayEvents` | 区分由 getExpDrop 计算的经验、由原生 spawnAfterBreak 发放的经验和插件显式指定的经验。只读 Bukkit 监听器保留“没有覆盖”的状态，显式写 0 仍然可以抑制经验。按真实世界、位置及 canHarvestBlock 采样。 |
| `ForgeRegistry`、`RegisterEvent`、`RegistryObject` | 所有 Forge 方块注册入口在原版注册成功后记录归属。直接注册测试采用原版 DropExperienceBlock 实例，普通工具返回固定 6；精准时确认底层提供器没有被调用。刷怪笼的精准采集单独用原版注册实例验证。 |
| `InteractionExtensions62`、`WorldExtensions` | 负责栈相关的余料、书架分数累加、主要附魔和装备槽判断。Forge 与 NeoForge 在消耗非末个燃料时的查询次数不同。保留官方 Fabric API 用于工作台、熔炉和附魔台的 Mixin 调用点。完整模式的书架取整按实际平台提供方选择，并由 5 × 2.75 的用例约束。 |
| `FireExtensions62`、`Extensions.BlockBehavior/StateBehavior` | 挂接定向燃烧概率、火势传播、熔岩、打火石发射器及方块摩擦。方向从邻块观察，东西南北上下均要与调用方相反。 |
| `CommonHooks`、`SurfaceQueries.supportsDefault` | 物品创建者 ID 的 NeoForge 路径及默认附魔支持现在各有一个计算入口。 |
| `standalone/tests/reference/contracts62/` | compare 和 fabric_server 驱动原生对照；previous 固定上一版本的失败样本；mixed 重跑 105 模组和 18 插件并检验 Fabric 回调和合成余料；checkpoint 做关闭存档核验、源 ZIP 冷重建和证据归集。 |

E 盘运行索引：`runs/old-negative2` 与 `runs/positive62v` 使用相同的三份夹具；`runs/forge62final`、`runs/neo62final` 和 `runs/fabric62v` 为原生平台对照；`runs/matrix62v/instance` 含完整游戏存档。官方测试与逐符号结果在 `evidence/*9e49d562*/`。中断前的另一个候选及未通过的早期试验存放在不同目录，没有并入本次通过清单。

在方块允许收获、普通工具资格拒绝的用例中，Forge 65.1.5 原生服的预采样为 0；Unity 采用本次修复要求的方块判定，发放 9 点。其余已对照的 0.6.2 行为按各自平台记载。固定 SDK 的 232 项剩余声明可从 Evidence 继续排序。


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
 
 ## 0.6.1 挖掘扩展候选
 
 二进制 `363a6276506b93cb44b48782e912c9573fb751f676d2c301309cee24b10ace62`，本地交付目录 `E:/UnityQA/061-mining/candidate/`。源码保留在 D 盘项目。构建中间文件、JVM 和 Python 临时目录、专服、客户端、存档和验收证据位于 E 盘。工程的上一个二进制仍可在 `candidates/0.6.1-block-items/` 对照。正式标签条件仍未满足。
 
 | 入口 | 行为及维护注意点 |
 | --- | --- |
 | `bootstrap/MiningPatches.java`、`adapter/common/Mining.java` | 挖掘进度由玩家的工具查询决定，最终掉落由方块及状态的收获扩展决定。服务端保留挖掘前栈快照，在移除方块实体前发起收获判定、结算磨损。客户端保留 Fabric 原来的比较调用，再按物品来源处理 Forge/NeoForge 的磨损进度重置差异。 |
 | `SpawnHooks`、两平台的 `EventHooks` / `ForgeEventFactory` | 传递原版坐标、速度和 HarvestCheck。两平台的原生测试对同一把探针工具分别给出 Forge 重置、NeoForge 继续的结果。 |
 | `WorldActionPatches`、`WorldActions`、`CommonHooks` | 爆炸掉落同时遵守 Bukkit 的 yield 和方块覆写。同一爆炸测试在原生及 Unity 上先否决、再放行，分别收到 0 和 1 个煤炭。模组显式请求次要方块破坏时，Unity 专服也派发共享破坏事件，隔离 Bukkit 插件验证了取消。 |
 | `MachineRenderPatches`、`OutlineStatePatches`、客户端适配器 `MachineModels` | 每份提取的轮廓状态保留自己的回调列表，在对应帧逐个提交；任一回调要求抑制时跳过原版轮廓。保留原有构造签名、记录组件及比较语义。 |
 | `ItemUseExtensions.first`、Forge `ModList.ModDependency` | 成功使用统计检查 wasItemInteraction。跨平台元数据优先读取显式 mandatory，再按 NeoForge type 判断。测试涵盖 required、optional、incompatible、discouraged 和相互冲突的显式布尔值。 |
 | `standalone/tests/reference/mining61/` | 作者原包来源、独立原生对照、完整 102+1 模组双客户端、源码重建和证据归集。复测命令见该目录 README。 |
 
 固定输入的独立原生结果保存在 `runs/forge08/` 和 `runs/neo08/`。真实联机及存档位于 `runs/matrix08/instance/`。扫描输入、全部 307 项排名以及实际成功的 16 项在 `evidence/sdk-363a6276/`。把排名中的“调用指令数”当作静态指标使用；调用指令的个数无法测出玩家实际触发频次。Carry On 原始 Forge JAR 的另一个启动试验在内嵌 MixinExtras 重复类预检处终止，其结果未计入兼容清单。
 
 历史 C 盘临时目录本次经归属和散列复核后转存到 `previous-C/`；共 79 个目录、29,048 个文件、8,691,400,685 字节。两份逐项清单保存在 E 盘 `evidence/c-drive-migration.jsonl` 与 `c-drive-cleaned.jsonl`。复测时为每轮构建选择独立输出目录，避免在 Windows 上替换仍由测试 JVM 使用的 JAR。
 
 ## 0.6.1 方块经验候选
 
 MC 26.2，二进制 `b1d329307d2f16bae27ea40ee77a306fd25893526147455ac5df02a1fc98a6fb`。交付物位于 `E:/UnityQA/061-harvest/candidate/`，原生对照和真实联机分别在 `runs/forge8/`、`runs/neo8/`、`runs/matrix8b/`。平台对照使用同一夹具和原包。Forge、NeoForge 的移除时机及原始经验契约不同；后续修改要按对应原生基线回归。
 
 | 代码位置 | 职责与复测要点 |
 | --- | --- |
 | `bootstrap/HarvestPatches.java`、`bootstrap/MiningPatches.java`、`adapter/common/Mining.java` | 前置补丁保留普通破坏调用点，Mixin 完成后沿原方法和同类方法句柄追到实际调用，保留第三方包裹方法及 Fabric BEFORE 的位置。Forge 路径先处理工具，再从世界读取当前方块并调用其移除回调；只有实际移除的方块接收 destroy。NeoForge 路径保留原版前置回调并传入磨损前的工具副本。 |
 | `UnityBlockExperience.java`、`Actions.java`、Forge/NeoForge 的 Block 与 BlockState 扩展 | 六个经验方块族使用 26.2 的原始经验来源。Forge 传入指定 RandomSource、时运和精准等级；NeoForge 查询保留方块实体、破坏者、物品栈，并对最终经验应用附魔。原版额外掉落仍经 spawnAfterBreak 调用，避免重复经验。 |
 | `PlayerBlockBreakEvents.java`、`CommonHooks.java`、`GameplayEvents.java` | 轻量 Fabric 回调只可增加否决，完整 Fabric 的普通破坏沿原生 Mixin 触发，显式次要方块单独查询一次。Bukkit 的方块视图与经验采样使用动作传入的世界。 |
 | `SurfacePatches.java`、`SurfaceQueries.java`、`core/Extensions.java` | 位置敏感的光照查询接入方块、区块枚举、光照引擎及客户端；原版 Block/BlockState 的具体外观方法解决 NeoForge 和官方 Fabric API 的同签名默认方法冲突。Forge 客户端 BlockAndTintGetter 描述符在专服上按侧隔离。附魔支持串接命令、铁砧及随机战利品附魔。 |
 | `standalone/tests/reference/harvest61/` | 原包散列、上游对照、保护插件/跨维度、两名玩家的装备与经验、截图、MCA/NBT 离线核验。入口和输出字段见目录 README。 |
 
 新候选的剩余 267 项列于 `extensions-ranking.json`。现有语料的旋转直接覆写来自 Ranged Wireless Redstone、Tiny Pipes 和 Tiny Redstone，本次另用接收器从朝北到朝东的返回状态作双客户端检查。原包中直接引用显示外观或创建者查询的方法很多；仅以可观察的已测路径登记兼容范围。
 
 试验中还遇到 ExpOre 原包声明的 AT 文件缺失、另一些候选依赖或数据生成 API 不足。LiteMiner/前置库组合的版本范围与 JANOEO/前置库组合的数据生成依赖也未通过独立启动，因此没有将它们计为已运行。排名中的静态调用可来自尚不能完整启动的原包。两组专服和完整模组包的经验对照、关闭后的玩家数据、附魔和区块结果都随 Evidence 保留。上一个已验证候选仍位于 `E:/UnityQA/061-mining/candidate/`。本轮未创建正式标签。
 