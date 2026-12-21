# Unity 的第三方组件

Unity 自有代码使用根目录 `LICENSE` 中的 MIT 许可证。下表列出加载器及 Bukkit 插件域随附的主要上游实现。各组件保留其原作者的版权声明和许可证。

0.7.1 将主程序与独立运行库分开交付。构建器生成的合并文件仅供本地编译与 SDK 对照，请用 `tools/distribution.py` 生成运行目录。更换库后，使用对应源码、校验清单与构建脚本重新组装。库路径及 SHA-256 记录于主程序的 `META-INF/unity/runtime.sha256`。本目录的 `SBOM.cdx.json` 与 `class-origins.tsv` 可用于逐项核对。Paper API、NightConfig Core 与 TOML、Nashorn 的源码归档和下载散列见 `sources/`。Sisu 不随运行包分发。Mixin 保留运行类，剔除编译期工具和服务声明，由 Unity 选择运行服务。

其他随附的独立库包括 BungeeCord Chat（BSD 三条款）、JetBrains Annotations、javax.inject、Plexus Interpolation 与 Plexus Utils（Apache-2.0），以及 Adventure Option（MIT）。SQLite JDBC 保留原 JAR 的许可与本地库声明。Unity 对上游类所做的修改见对应源码包及 JAR 内的 `META-INF/unity-sources/`。

| 随附组件 | 许可证与来源 |
| --- | --- |
| NeoForge 26.2.0.93 事件、FakePlayer 和传输 API | LGPL-2.1-only。主 JAR 中的 `META-INF/unity-sources/` 提供对应源码，`META-INF/licenses/unity-neo-transfer-26.2.0.93.jar/` 保留许可与声明。[NeoForge 源码](https://github.com/neoforged/NeoForge) |
| Paper API 26.2 build 121、Bukkit/Spigot 继承部分 | Paper 声明项目继承 GPL v3，部分贡献者另行提供 MIT 授权。按来源保留适用条款。[Paper 项目许可证](https://github.com/PaperMC/Paper/blob/main/LICENSE.md) |
| Adventure API 与文本序列化器 5.2.0 | MIT。[Adventure 项目](https://github.com/PaperMC/adventure) |
| Apache Maven 3.9.6、Maven Resolver 1.9.18、HttpComponents、Commons Codec 1.16.0 | Apache License 2.0。各 Maven 组件的原包保留在插件域中，包括组件自带的 LICENSE 与 NOTICE。[Maven Resolver](https://maven.apache.org/resolver/) |
| JSON.simple 1.1.1、SnakeYAML 2.2、JCL over SLF4J 1.7.36 | 此处发布的三个构件的内嵌 POM 均列出 Apache License 2.0。 |
| Fabric API、SpongePowered Mixin、MixinExtras | Fabric API 使用 Apache License 2.0，Mixin 与 MixinExtras 使用 MIT 各自的授权。随包第三方授权见主 JAR 的 `META-INF/licenses/`。[Fabric API](https://github.com/FabricMC/fabric) · [Mixin](https://github.com/SpongePowered/Mixin) · [MixinExtras](https://github.com/LlamaLad7/MixinExtras) |

Bukkit 插件宿主按原包加载 `libraries/bukkit/` 中的库。构件清单与 SHA-256 位于主 JAR 的 `META-INF/unity/bukkit/index`。源码与重建入口见 [Unity 源码仓库](https://github.com/drangonmc/Unity-Mod-Loader)。验收使用的机器模组、事件模组和第三方插件的下载标识、版本与散列记录在对应的测试清单中。

随 Bukkit 插件域分发的 Apache Commons Lang 2.6 采用 Apache License 2.0。原版 JAR 保留随附许可证及 NOTICE，其散列与本版 Paper 对照服随包清单一致。

Fabric Loader 0.20.1 的版本比较与解析类使用原版字节码，Apache-2.0 许可随主 JAR 的 `META-INF/licenses/unity-fabric-version-0.20.1.jar/` 提供。

Fabric 客户端命令适配使用 Fabric API 0.161.0+26.2 发行的 command-api-v2 3.1.0 客户端类与访问器。许可位于主 JAR 的 `META-INF/licenses/unity-fabric-client-command-26.2.jar/`。MixinExtras Common 0.5.5 使用上游发行构件，适用于多注入点的 Redirect。[Fabric API](https://github.com/FabricMC/fabric) · [MixinExtras](https://github.com/LlamaLad7/MixinExtras)

Forge 65.1.5 与 ForgeSPI 8.0.0 的权限、客户端命令、事件和扫描元数据中包含 LGPL-2.1-only 上游实现。主 JAR 在 `META-INF/licenses/forge-65.1.5/` 保留许可，`META-INF/unity-sources/` 提供随包的对应 Java 源码。Fabric 轻量屏幕、HUD 模块来自 Fabric API 0.161.0+26.2，适用许可保存在 `META-INF/licenses/unity-fabric-client-surface-26.2.jar/`。

本版使用 OpenJDK Nashorn Core 15.7 读取 Forge METHOD 脚本，按 GPLv2 with Classpath Exception 分发。许可位于主 JAR 的 `META-INF/licenses/nashorn-core-15.7.jar/LICENSE`。[OpenJDK 15.7 源码](https://github.com/openjdk/nashorn/tree/release-15.7)。Xaero、Tiny Pipes、Tiny Redstone、Residence 和 Dominion 的作者 JAR 只用于本机验收，各自的原始散列见 Evidence。

官方 Fabric API 0.161.0+26.2 在 0.7.1 中位于 `libraries/baseline/fabric-api.jar`，保留其原始模块、签名及 Apache-2.0 许可。Fabric Loader 0.19.5 的 EntrypointException 原始类和许可证随客户端接口适配器保留。

0.5.2 使用 FancyModLoader 11.0.16 的扫描记录与 ASM 访问器、Forge 65.1.5 的配置构建器，以及 NeoForge 26.2.0.93 的群系修改器、构建器、事件与权限接口。对应的 LGPL-2.1-only 源码随加载器保存在 `META-INF/unity-sources/`。[FancyModLoader 11.0.16 源码](https://maven.neoforged.net/releases/net/neoforged/fancymodloader/loader/11.0.16/loader-11.0.16-sources.jar)

OW2 ASM 9.10.1 的 BSD 三条款许可位于 `META-INF/licenses/ASM-LICENSE.txt`。NightConfig 3.9.0 的上游 LGPLv3 许可文本位于 `META-INF/licenses/NightConfig-LGPL-3.0.txt`。NeoForge 公共标签的声明位于 `META-INF/licenses/NeoForge-COMMON-TAGS-LICENSE.txt`。[NightConfig 3.9.0 许可证](https://github.com/TheElectronWill/night-config/blob/v3.9.0/LICENSE)

Tom’s Simple Storage、JEI Fabric 30.42.0.236（内嵌 Mezz Config 0.6.6）、Simple Voice Chat 和 Jade 的作者发布文件用于本机测试。发行 ZIP 和 Evidence 中仅提供 Unity 运行包与测试结果；作者模组需通过各自发布渠道获取。

NightConfig 所用 LGPLv3 引用的 GPLv3 完整条款位于 `META-INF/licenses/GPL-3.0.txt`。本机另核对了 JEI NeoForge 30.42.0.236、Architectury Fabric 21.2.14 与 ForgeConfigAPIPort 26.2.1（Fabric 和 NeoForge 原包）。0.5.3 的 Fabric Loader 接口与版本比较组件取自 0.19.5，Forge 客户端流体扩展来自 Forge 65.1.5；源码和许可证分别见主 JAR 内 `META-INF/unity-sources/`、`META-INF/licenses/`。

0.5.3-Beta.2 使用 FancyModLoader 11.0.16 的语言 SPI、加载问题记录和版本查询，使用 NeoForge Bus 8.0.5 的事件总线构建器及实现，适用 LGPL-2.1-only。Unity 在共享类加载域中编译这些实现，对跨包密封声明作了调整。对应源码随主 JAR 保存在 `META-INF/unity-sources/net/neoforged/`。[FML 源码包](https://maven.neoforged.net/releases/net/neoforged/fancymodloader/loader/11.0.16/loader-11.0.16-sources.jar) [Bus 源码包](https://maven.neoforged.net/releases/net/neoforged/bus/8.0.5/bus-8.0.5-sources.jar)

Bus 使用 TypeTools 0.6.3 解析泛型监听器，适用 Apache License 2.0，完整条款见主 JAR 的 `META-INF/licenses/Apache-2.0.txt`。对应源码与原版权声明随主 JAR 保存在 `META-INF/unity-sources/net/jodah/typetools/`。[TypeTools 源码包](https://repo.maven.apache.org/maven2/net/jodah/typetools/0.6.3/typetools-0.6.3-sources.jar)

0.5.4 随包提供的 Forge 65.1.5 资源文件查询类，以及 NeoForge 26.2.0.93 的渲染提取、条件模型属性和粒子组事件，均附有对应的 Java 源码。原有 FML 11.0.16 的 `IModLanguageLoader.java` 旧式 LGPL 声明也已归档。主 JAR 内的位置为 `META-INF/unity-sources/`，证据包的 `corresponding-source.json` 记录了接口的源码 SHA-256。

0.5.5 纳入 NeoForge 26.2.0.93 的配置界面、配置规格、注册表、数据生成、模型与事件契约，以及 Fabric Loader 0.19.5 的版本谓词实现。对应许可证位于主 JAR 的 `META-INF/licenses/`。NeoForge 对应 Java 源码位于 `META-INF/unity-sources/`。原始 Block Runner 和 Puzzles Lib 由各自作者分发。


0.6.0 使用 Fabric Loader 0.19.5 的 ObjectShare、依赖元数据及版本谓词实现，NeoForge 26.2.0.93 的 CommandEvent 和 TextureAtlasStitchedEvent，以及 Forge 65.1.5 的流体属性与声音动作契约。Forge 与 NeoForge 的对应源码在主 JAR 的 `META-INF/unity-sources/` 中。

插件域包含 Paper 26.2 build 121 使用的 xerial sqlite-jdbc 3.49.1.0 原始 JAR。该依赖在主 JAR 的 `META-INF/unity/bukkit/` 内，原版权与许可文件位于该依赖内部的 `META-INF/maven/org.xerial/sqlite-jdbc/LICENSE` 与 `LICENSE.zentus`。驱动与 Paper 内清单的 SHA-256 相同。

0.6.1 开发候选补入 ForgeSPI 8.0.0 的元数据、特性与 Maven 版本契约，FancyModLoader 11.0.16 的 JAR 资源访问包，以及 Forge 65.1.5 / NeoForge 26.2.0.93 的物品处理器、能量存储和实用类。对应的 LGPL Java 源码及版权声明见主 JAR 的 `META-INF/unity-sources/`，授权文本见 `META-INF/licenses/`。WorldEdit、Xaero 地图及两种前置库提供包均为验收输入，由作者独立分发。

本轮使用 Forge 65.1.5 的熔炉燃料事件，原始版权声明和 LGPL-2.1-only 源码随主 JAR 保存在 `META-INF/unity-sources/net/minecraftforge/event/furnace/FurnaceFuelBurnTimeEvent.java`。Macaw’s Windows、Ranged Wireless Redstone 与 TC Redstone 由各作者发行，本地验收所用文件的下载地址与散列记在源码的 `standalone/tests/reference/extensions61/originals.json`。

本轮挖掘与掉落接入使用 Forge 65.1.5 的 HarvestCheck、NeoForge 26.2.0.93 的收获与爆炸掉落扩展，以及 FancyModLoader 11.0.16 的 SidedThreadGroup 和 SidedThreadGroups。对应的 LGPL-2.1-only 源码保存在主 JAR 的 `META-INF/unity-sources/`。Hammers 3x3!、Simple Hammers 和 Tiny Redstone 为各自作者发布的测试输入。

本轮方块经验候选的 Forge、NeoForge 接口及创建者查询沿用各自固定 SDK 的 LGPL-2.1-only 源码，保留署名和许可证。随附源文位于主 JAR 的 `META-INF/unity-sources/`。用于验证的 Skniro’s Nether & End Ores 与 Ore Variants 原包由作者分发，其下载地址与 SHA-512 列在 `standalone/tests/reference/harvest61/originals.json`。

0.6.2 的合成余料、附魔、装备和方块属性接口依据固定的 Forge 65.1.5 与 NeoForge 26.2.0.93 SDK 实现。包含上游代码的源文件及 LGPL-2.1-only 通知随主 JAR 的 `META-INF/unity-sources/` 与 `META-INF/licenses/` 提供。Puzzles Lib、原生加载器和本轮专项夹具均作为本机对照输入。

0.6.7 保留了对 NeoForge `transfer/transaction/Transaction.java` 的事务准备、递归关闭检查、日志归属检查和逆序回滚，并在 `transfer/ResourceHandlerUtil.java` 接入同步跨平台批量移动。主 JAR 的 `META-INF/unity-sources/net/neoforged/neoforge/` 随附这两份实际编译的修改源码。

0.7.0 继续使用 Forge 65.1.5 与 NeoForge 26.2.0.93 的 LGPL-2.1-only 源码，相关修改源随主 JAR 的 `META-INF/unity-sources/` 归档。轻量查询 API 依据 Fabric API 0.161.0+26.2 的 lookup 模块适配，修改文件保留 Apache-2.0 声明，源码包包含实现与变更说明。

## 0.7.2 组件变动

Forge 65.1.5、NeoForge 26.2.0.93 与 FancyModLoader 的新增事件、条件、数据映射及 SPI 采用对应的上游源码并按共享加载域调整。署名和实际编译源码随核心的 `META-INF/unity-sources/` 保留，独立的客户端 API 适配器来源在 Source ZIP 的 `standalone/adapters/client14/`。本版新增 Fabric 轻量公共接口的字节码直接选自官方 0.161.0+26.2 模块。每个模块的 Apache-2.0 许可保存在核心 `META-INF/licenses/unity-fabric-common-26.2.jar/`。选择脚本在 `standalone/tests/reference/review72/fabric_slice.py`。对照使用的第三方模组原包、完整上游开发 SDK 和原版游戏不在运行包中。

## 1.0.0 组件变动

本版继续采用 Forge 65.1.5、NeoForge 26.2.0.93 和 FancyModLoader 11.0.16 的相应源码与接口。新增的类处理器、能力提供者、附加数据、事件和客户端接口保留上游版权声明。SimpleTransformationContext 保留 ModLauncher 的 LGPLv3 声明，完整条款见 `META-INF/licenses/NightConfig-LGPL-3.0.txt` 与 `META-INF/licenses/GPL-3.0.txt`。运行包与 Source ZIP 一并提供，保留 `libraries/` 和 `sources/` 以便按许可重新组装。

Fabric 轻量模式按 `standalone/tests/reference/release100/fabric_slice.py` 从官方 0.161.0+26.2 模块提取选定的公共 API、依赖实现和 Mixin。对应 Apache-2.0 许可保留在 `META-INF/licenses/unity-fabric-common-26.2.jar/`。版本谓词使用 Fabric Loader 0.20.1，Source ZIP 内保留上一版的 0.19.5 输入以供公开类逐字节对照。完整 Fabric API 的官方归档保持原样。用于启动和行为检查的作者模组及插件仅作为外部测试输入。
