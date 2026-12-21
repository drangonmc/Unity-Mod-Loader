# Unity 0.5.4 Beta

Minecraft Java 26.2，Java 25，Unity 独立内核。解压 Standalone ZIP 后运行 `Start-Unity.cmd`。服务端模组放入 `standalone-instance/mods/`，Bukkit、Spigot 和 Paper 插件及前置放在启动脚本旁的 `plugins/`。客户端先安装原版 26.2，再运行 `Install-Unity-Client.cmd`。

## 本轮修复

标准 FML 语言服务可返回使用上游 EventBus 的模组容器。HUD 图层、客户端重载监听器和调试项这三个启动期事件现在考虑第三方语言容器。普通游戏事件仍沿用已有的监听器快速判断。渲染器注册统一经过容器的安全派发入口，允许纯数据容器返回空总线。同一文件声明多个模组时，文件的首个模组和模块名依据描述符顺序确定，初始化仍按依赖排序。

隔离测试只安装了一个标准语言提供者 JAR 和一个双模组目标 JAR。真实客户端进服后绘制了注册的 HUD 图层，从游戏注册表读回了调试项，第一次加载与手动重载各执行一次资源监听器。另一个容器返回空总线。测试使用的游戏运行包与发行包的 SHA-256 相同。

构建按许可证文本收录对应源码，兼容旧式 Minecraft Forge 文件头。发行检查将本地 LGPL 源文件、适配器 JAR 中的对应源码与主 JAR 的 `META-INF/unity-sources/` 逐字节核对。Beta.2 漏收的 `IModLanguageLoader.java` 已收录。

## 平台兼容清单

| 平台 | 新增能力与实测范围 |
| --- | --- |
| NeoForge | 在原版世界渲染状态提取阶段派发 `ExtractLevelRenderStateEvent`，提供当前世界、相机、视锥、帧计时和渲染状态。条件物品模型属性通过作者注册的编解码器解码。粒子组注册同时接入引擎的工厂和绘制顺序，测试粒子进入了自定义组并执行了渲染状态提取。 |
| Forge | `ExistingFileHelper` 支持从目录、ZIP 和已装模组读取资源，识别生成中的资源。实测重名资源按顺序覆盖，资源栈保留两个来源，显式关闭或会话结束时释放文件。补入 `ModList.applyForEachModContainer` 和客户端物品字体查询；实机验证选中物品名称绘制时使用 Forge 字体回调。本轮没有验收完整 Forge 数据生成器。 |
| Fabric | 当 Fabric 模组直接链接到轻量实现缺少、随包官方 Fabric API 实际提供的公开成员时，加载器可按需启用原始 Fabric API 0.161.0+26.2，覆盖未声明 API 依赖的模组。只出现类名字符串不会触发这条规则。原始 Lithium 0.25.3+mc26.2 的查找和物品存储两项静态缺口清零。无 API 依赖声明的测试模组通过 `ItemStorage.SIDED` 找到原版箱子，事务回滚后箱内为 0，提交 9 件再取出 4 件后实存 5 件。 |
| Paper | 补齐 `Chunk.getEntities()` 与 `isEntitiesLoaded()`，在服务端线程使用原版区块实体加载流程，按区块的实体 section 构造快照。测试在相邻两个区块的边界各保存一只盔甲架，重启后按 UUID 校验归属。取得 Chunk 后、调用 getEntities() 前，Paper 对照服已载入实体，Unity 当时尚未载入；调用完成后双方返回相同的区块成员。新增 `Registry.PARTICLE_TYPE` 的查询和枚举，返回 Bukkit Particle 枚举能表示的原版条目。BIOME、ENCHANTMENT 与 ATTRIBUTE 一并回归。 |

每个平台仍使用与 Beta.2 相同的 50 个原始 JAR 扫描。缺失符号和描述符错误均为零时记为静态清零。

| 平台 | 静态清零，Beta.2 → 0.5.4 | 缺失引用 |
| --- | ---: | ---: |
| Forge | 33 → 33 / 50 | 266 → 261 |
| NeoForge | 36 → 36 / 50 | 221 → 217 |
| Fabric | 42 → 43 / 50 | 192 → 190 |

Evidence 中的 `top20.json` 保留每个缺失符号对应的作者包，`paper-symbol-usage.tsv` 保留 50 个插件的入口引用统计。运行验收使用两个静默客户端、作者原包、旧存档重启和单独的 Paper 26.2 build 121 对照。旧版 98 个服务端模组原样混装时，当前仍在 Puzzles Lib 26.2.5 预检处停止，日志列出 20 种按类汇总的首项错误。旧整合包的冷启动边界见 `startup-boundaries.json`。机器直接修改世界时的领地保护、完整 WorldEdit 批量编辑及 Puzzles Lib 的其余平台依赖仍按既有边界处理。

发行包只含一个 Unity JAR 和启动、安装脚本等文件。测试模组和作者包由各自的作者发布。第三方组件声明见 `NOTICE.md`。

Lithium 原包与 JEI Fabric 在同一组双客户端测试中共同加载。搜索结果、配方、合成转移和重启后的箱子与背包数量均已核对。该验收覆盖此组合的玩法与存档，不提供性能提升百分比。
