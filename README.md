# Unity 0.5.3 Beta.2

Minecraft Java 26.2，Java 25，Unity 独立内核。解压单 JAR 发行包，运行 `Start-Unity.cmd` 启动专服。模组放在 `standalone-instance/mods/`，Bukkit、Spigot、Paper 插件和前置放在 `plugins/`。客户端先安装原版 26.2，再运行 `Install-Unity-Client.cmd`。

## 插件加载与关服

插件字节码改写保留作者的 `StackMapTable`。资源跟踪和 Bukkit Material 兼容分别筛选需要改写的方法。测试夹具在同一方法中包含可选依赖类型的分支合并、Material 查询与定时器分配，并从运行时类路径移除可选类型。旧版在加载时报告无法解析类型，修订版通过 JDK 25 的 `-Xverify:all`。如果 JVM 验证原始类本身就需要一个缺失的父类或类型，这一限制仍然适用。

插件域强引用其创建的 Timer 和 ExecutorService，弱引用 Thread。关闭时取消 Timer、中断未完成的执行器任务，释放这些引用。测试中插件没有保存周期 Timer 和单线程执行器包装器。强制 GC 后，旧版关闭时定时线程和阻塞的工作线程仍存活；修订版两条线程均已退出。测试还覆盖父类构造器、long 参数、虚拟线程执行器和已终止池的回收。签名插件的原始类仍保留签名，跟踪范围是由 Unity 实际改写的插件类直接创建的资源。

## 标准语言服务

Unity 使用 NeoForge `IModLanguageLoader` 与 Java `ServiceLoader` 发现服务，按名字和版本范围选择提供者，传递文件元数据、注解扫描结果和目标模组的命名模块层。提供者返回的容器接收验证、构造和模组事件。相同模组文件内的多个容器共享该文件的模块；缺少服务、重复服务、版本不符与提供者主动报告错误，都在启动期给出诊断。

Kotlin for Forge **6.5.0** 使用作者原始 JAR；通过 Kotlin 编译器生成的测试模组由作者提供者构造，并收到专服 setup 事件。第二个独立提供者在同一个目标 JAR 中构造两个模组，均收到网络注册事件。验收使用独立的小型 Kotlin 测试模组，商业或大型 Kotlin 内容模组、其他 KFF 版本、复杂显式模块依赖图需要另行验证。

## 客户端与 Paper

- 眼部流体覆盖层先查询 NeoForge 扩展，再查询适用的 Forge 扩展。原版水保留原生水下绘制。两名真实客户端分别记录了原版水下方法、Forge 自定义流体提交的纹理，以及 NeoForge 自定义熔岩覆盖层的调用。
- 接入 NeoForge 的 `ComputeFovModifierEvent` 与 `RegisterRangeSelectItemModelPropertyEvent`。实测监听器修改的视野值由原版客户端返回，注册的模型属性可由原版分派编解码器解析。
- 对 50 个插件原包做静态扫描，4 个直接引用 `Chunk.getBlock(x,y,z)`，2 个直接引用 `Registry.ATTRIBUTE`。本版补齐这两个入口。用同一个测试插件在 Unity 与 Paper 26.2 build 121 检查负区块坐标、四项边界拒绝、默认最大生命值及属性的情感值与翻译键。两端输出收录于 Evidence。
- 两组真实客户端使用 JEI NeoForge 和 Fabric 30.42.0.236 原包，分别验证搜索、配方、合成转移和重启。服务端与两个客户端核对背包和箱子中的物品。

## 兼容范围

同一批 150 个作者 JAR 的静态扫描如下。清零要求平台引用与描述符检查均通过。

| 平台 | 清零 | 缺失引用，Beta.1 → Beta.2 |
| --- | ---: | ---: |
| Forge | 33 / 50 | 266 → 266 |
| NeoForge | 36 / 50 | 226 → 221 |
| Fabric | 42 / 50 | 192 → 192 |

其中 Puzzles Lib 与 Balm 各减少两个客户端事件缺口，Bookshelf 减少一个容器类型缺口。该统计只计静态缺失。Puzzles Lib 的其他平台接口、依赖第三方适配器的完整 WorldEdit 批量编辑、直接写区块或容器的机器领地规则，仍须按实际玩法验证。生产包继续递归检查作者专用代码指纹；作者模组和测试插件均不随运行包分发。

许可证和对应源码的位置见 `NOTICE.md`。

旧版 98 个服务端模组原样冷启动仍会在 Puzzles Lib 26.2.5 的预检处停止，报告了 21 种按类汇总的首项错误，其中包括数据生成接口。具体失败的类和错误列在 Evidence 的 `startup-boundaries.json`。
