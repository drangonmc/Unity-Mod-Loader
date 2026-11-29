# Unity 0.4.0 Beta

Minecraft Java 26.2，Java 25，独立加载内核。解压 Standalone 后运行 `Start-Unity.cmd`。Bukkit、Spigot 和 Paper 插件原包及其作者前置放进启动脚本旁的 `plugins/`。服务端模组放入 `standalone-instance/mods/`。客户端先安装原版 26.2，再运行 `Install-Unity-Client.cmd` 创建 Unity 配置。主加载器自带 World Marker 与区域编辑桥接。

## 三平台新增兼容面

| 平台 | 本版行为 |
| --- | --- |
| Forge 65.1.5 | 按模组派发公共初始化事件，随后在对应模组上下文执行延后任务。支持可取消的实体加入、实体离开、玩家开始和结束跟踪；常见物品容器 CapabilityToken 查询、LazyOptional 延迟映射、堆叠插入与模拟；客户端键盘事件和原版界面提取前后的渲染事件。 |
| NeoForge 26.2.0.93 | 玩家开始和结束跟踪、实体离开世界接入 NeoBus。加入事件继承进入 NeoForge 前的取消状态。 |
| Fabric | 轻量模式新增实体加载许可、加载与卸载、装备变化，以及开始和结束跟踪回调。完整 Fabric API 模式继续交由匹配版本的官方模块派发。 |

Forge 原始内容包 Macaw’s Windows 2.4.2、Macaw’s Fences 1.2.1 和 More Berry Uses，与 NeoForge Advanced Furnace、Fabric Bedrock Crafter 同服验收。两个隐藏窗口的真实 26.2 客户端验证了新方块放置与重启读回。Forge 测试通过原版按键处理入口提交输入；同一开箱界面的一帧在 Pre 被取消后仍送达 Post。容器测试先模拟插入 10 个铁锭，再实际提交。原来的 60 个变为两槽 64 和 6。

## WorldEdit 写入与多插件

WorldEdit 的每个目标坐标均需得到当前启用的 WorldGuard 和 Residence 许可。覆盖放置、移除、替换、粘贴和历史操作。插件查询出错会记录一次警告并拒绝该次写入，后续坐标仍可处理。热停用 WorldGuard 后，Residence 会继续保护自己的区域。启用保护时，已离线玩家的编辑拒绝。系统或控制台编辑默认以 WorldGuard 非成员身份查询并尊重 Residence 领地；运营者可通过 JVM 参数 `-Dmc.unity.allowSystemEdits=true` 显式允许无玩家身份的系统写入，此开关适用于受信的系统调用者。

插件显隐覆盖按插件和玩家记录，恢复到默认状态会收回对应覆盖。玩家退出、插件卸载时清理记录。现代材质遍历与编译器用于 switch 的完整枚举表分别处理。验收使用 javac、Kotlin、Eclipse ECJ 三种编译产物，同时加载 KotlinPlugins、WorldEdit、WorldGuard、Residence、CMILib、LuckPerms、Vault 与 EssentialsX 原包。测试核对了双客户端可见性、Vault 经济服务的入账与原额退回、真实菜单开合以及跨维度传送。旧插件目录仍有 JAR 时，启动日志会给出迁移位置。

末地传送保留原版平台创建参数；插件取消或禁止创建时保持目标方块，插件将返回路径改回末地时，在新目标生成平台。`PotionMeta.setBasePotionData(null)` 会给出参数异常。

## 验收范围

实机账号运行于回环离线环境。单独以保留的 88 模组、14 插件存档验证了离线无人机的 Residence 拒绝路径。随后重启该完整 Fabric API 实例，两名真实客户端各加载 86 个作者模组原包，同时打开同一只箱子并与服务端核对 12 个绿宝石。已验证的人员、菜单、实体与机器路径见独立 Evidence 包。一次独立复现中，首次停服主世界的区块阶段耗时 52.906 秒，region 文件头出现 924 个新增区块条目。主线程多次停在原版 ChunkMap 等待区块存储同步的路径，同时 IO 工作线程在写入。0.3.4 原次记录只有总耗时，无法对其单次现场作相同精度的归因。完整 FML 服务、任意第三方 Capability Provider、全部渲染扩展、GriefPrevention 和 Lands 的专门策略仍待扩展。参阅同目录的 NOTICE.md 获取随包第三方组件说明。

## 静态样本对照

每个平台 50 个原包，每个顶层 JAR 内对缺失符号去重后再求和；扫描全部类和描述符。表内清零数字仅表示此扫描没有报告缺口。

| 平台 | 缺失符号合计，0.3.4 → 0.4.0 | 静态清零 JAR，0.3.4 → 0.4.0 |
| --- | --- | --- |
| forge | 914 → 870 | 7/50 → 9/50 |
| neoforge | 1100 → 1092 | 8/50 → 8/50 |
| fabric | 1047 → 1024 | 16/50 → 16/50 |

本轮首次停服主世界分项为世界数据 794 ms、区块 51439 ms、实体 77 ms。停服前后，主世界 region 文件头新增 925 个区块条目，已有条目变化 0 个。进程退出耗时 55.485 秒和 38.656 秒。独立证据包收录线程采样、时间与清单。
