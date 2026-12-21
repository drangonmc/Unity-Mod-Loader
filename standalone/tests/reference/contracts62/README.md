# Unity 0.6.2 行为回归

输入为 MC 26.2、Java 25、Forge 65.1.5、NeoForge 26.2.0.93、Fabric Loader 0.19.5 和 Fabric API 0.161.0+26.2。目录中的模组与插件均为隔离测试输入。生产加载器的入口与类转换独立于这些测试。

| 入口 | 观测 |
| --- | --- |
| `compare.py`、`SurfaceContract.java.in` | 每个平台编译一次测试 JAR，依次运行原生服务器、轻量 Unity、带 Bukkit 监听器的 Unity 和完整 Fabric API 混装。核对真实书架提供的浮点加成与附魔费用、摩擦、火焰方向、熔炉查询与物品栈收缩顺序、装备槽过滤和附魔候选。NeoForge 对照另装原始 Puzzles Lib，通过该库的公共代理进入被测方法。 |
| `previous.py`、`Previous.java` | 同一 Fabric 方块、观察模组和 Bukkit 插件字节在上一候选和本候选重复运行。依次检查依赖 dropExperience 的回调、显式零值、直接发放经验和插件指定值。 |
| `fabric_server.py`、`FabricServerCheck.java` | 用固定官方启动配置启动原生 Fabric KnotServer。与 Unity 在相同三个 Fabric 原包或测试包下读取实际经验球及精准采集刷怪笼结果。 |
| `mixed.py` | 沿用熟悉的 105 个服务端作者模组、两个客户端各 113 个作者原包与 18 个插件。新增一份普通 Fabric 测试模组。玩家挖掘两个不同实现的方块，并在工作台合成、取得依赖物品组件的剩余物。服务端与双客户端的轮询每次都重新采样经验，以覆盖经验球在读取过程中到达的情况。 |
| `checkpoint.py`、`SavedSurfaces.java` | 核对二进制、原始日志、原包及上游用例散列。从退出后的玩家 NBT 和世界区块中读取经验、物品、附魔、矿点与工作台，从源 ZIP 冷重建候选，再生成本地 Evidence。 |

运行前将 TEMP、TMP、UNITY_BUILD_WORK、UNITY_BUILD_CACHE 与 PYTHONPYCACHEPREFIX 指向同一个 E 盘测试根下的各自子目录。用 `compare.py --help`、`mixed.py --help` 和 `checkpoint.py --help` 查看本地路径参数。Forge 原生启动目录需包含对应的 shim；Fabric 参照使用官方 server profile 中列出的依赖摘要。每次运行分配新目录，避免历史回执覆盖。
