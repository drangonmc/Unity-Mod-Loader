# 收获、经验与跨平台否决回归

MC 26.2，Java 25，Forge 65.1.5，NeoForge 26.2.0.93。复测使用本机已有的 Mojang 文件与获准的隔离实例 EULA。全部构建、实例、原始日志和存档放在 E 盘，作者 JAR 的下载位置、平台及 SHA-512 见 originals.json。

| 文件 | 检查 |
| --- | --- |
| HarvestContract.java.in、platform.py | 每个平台只编译一次夹具，原生与 Unity 运行相同字节。核对方块拒绝移除时的回调顺序与经验、工具在挖掘中替换方块时的回调接收方、带位置的光照、区块光源枚举、旋转、物品来源和原包矿石的收获。NeoForge 另外检验物品的附魔覆写与原版铁砧。 |
| Policy.java | 在 Bukkit、NeoForge、Forge 和 Fabric 否决后观察后续 Fabric 监听器的实际次数；每个位置同时执行次要方块查询和正常 game-mode 破坏。在完整与轻量 Fabric 模式分别执行，并核对跨维度 Bukkit 方块视图。隔离玩家使用可记录回包的网络监听器。 |
| mixed.py | 保留上一候选的全部 103 份服务端原包、111 份客户端原包及 18 个插件。两名真实客户端各在一种作者矿石上执行木镐、精准采集、时运 III 试验，读取自身背包与经验并向服务端核对；每格移除结果由两端确认。 |
| SavedHarvest.java | 在服务器关闭之后从玩家 .dat 读取两把附魔工具、木镐及掉落物，从区块文件读取矿点、地板与接收器。 |
| checkpoint.py | 比对上一候选和本候选的上游用例、作者原包、二进制与运行日志；从源 ZIP 冷构建，并打包本地候选与 Evidence。 |

原生对照以五个相同种子分别驱动作者的战利品表及平台经验查询。种子输出中的三项依次为时运掉落数量、时运工具查询的原始经验、精准工具查询的原始经验。真正挖掘时，世界随机源还服务于其他游戏逻辑；游戏内掉落与经验保留逐次观测值。NeoForge 在计算最终经验时应用工具附魔，直接查询的原始值可能大于零。

E 盘运行环境沿用相邻 mining61/README.md 的 TEMP、TMP、UNITY_BUILD_WORK、UNITY_BUILD_CACHE 与 PYTHONPYCACHEPREFIX 设置，将工作根目录换为 `E:\UnityQA\061-harvest`。原生对照参照 `platform.py --help`，双客户端参照 `mixed.py --help`；后者的 `--base` 指向上一候选的 `E:\UnityQA\061-mining\runs\matrix08`。每次使用新的输出目录。正式标签仍需两个平台全部官方 API 的行为验收。
