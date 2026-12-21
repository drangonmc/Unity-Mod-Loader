# 0.6.5 Beta 物品传输验收

Minecraft 26.2，Forge 65.1.5，NeoForge 26.2.0.93。服务器以 0.6.4 的 107 个模组为基线，另加 Storage Drawers。Tom’s Storage 已在基线内。两个客户端各加载 116 个模组，服务器同时启用原有 18 个插件及一个用于驱动和记录测试的 Bukkit 插件。

| 操作 | Forge 抽屉 | NeoForge 文件柜 | 从哪里读数 |
| --- | ---: | ---: | --- |
| 起始 | 1 | 0 | 作者原包提供的物品处理器 |
| VolumeA 从抽屉转入文件柜，回滚 | 1 | 0 | 双客户端抽屉方块实体、文件柜菜单及服务端 |
| VolumeA 从抽屉转入文件柜，提交 | 0 | 1 | 同上 |
| VolumeB 从文件柜转回抽屉，回滚 | 0 | 1 | 同上 |
| VolumeB 从文件柜转回抽屉，提交 | 1 | 0 | 同上 |
| 插件取消漏斗从抽屉拉取 | 1 | 0 | 双客户端打开漏斗均为 0，服务端漏斗为 0 |
| 完整停服、重新启动及双客户端重连 | 1 | 0 | 双客户端与服务端重新读取，并独立解析关服后的区域文件和两份玩家文件 |

物品为损耗 17 的钻石镐。两位玩家从客户端分别发起正向和反向事务。测试驱动在实际服务端线程调用两种能力 API，服务器原生漏斗按 tick 发起拉取。世界重载后，VolumeA 的背包为 3 个金锭，VolumeB 为 3 个铁锭。

**原包与能力来源**

- Storage Drawers Forge 26.2.0.1。作者的抽屉方块实体和运行时物品处理器来源相同。处理器实现 `IItemHandler`，不实现 `IItemHandlerModifiable`。服务端与两端的原包均按作者 SHA-512 核对。 [作者发行页](https://modrinth.com/mod/storagedrawers/version/UpPXA68t)
- Tom’s Storage NeoForge 26.2-2.11.3。测试使用文件柜自带的 NeoForge 物品能力。三个实例的 SHA-512 均与作者发行元数据一致，详见 `authors/toms-storage.json`。 [作者发行页](https://modrinth.com/mod/toms-storage/version/3n9VMENQ)
- 观察插件额外登记的内容只有测试命令与 Bukkit 事件监听器。上一版挂载测试能力的 `machines.jar` 未安装。插件代码及双客户端步骤在 Evidence 的 `protocol/` 中。
- 在内层事务提交之后回滚外层，两个容器均恢复原数量。单独撤销内层事务时，外层立即可读到原数量。模拟有外部操作取走物品时，根事务拒绝提交，同时撤销文件柜写入并保留外部取走的结果。

**实现边界**

普通 Forge 处理器可以通过其所属方块实体的存档往返重建时，Unity 在独立副本上暂存操作，按容器归并各面和多次查询。根事务提交前先校验原方块实体、能力和存档状态，再通过作者处理器执行，并核对物品及组件。依赖实世界、远端网络或不可持久化状态的处理器仍需独立验收。Forge 和 NeoForge 官方 API 全量行为门槛仍开放。

混装启动日志中，WorldEdit 7.4.6 报告一种 `IntegerSetProperty` 属性尚未适配，Tiny Pipes 报告 `debug_energy_cell` 战利品表引用未注册物品。两项原始日志均随 Evidence 保留。此次兼容结论限于表中已实测的物品传输操作。

**复验**

`session.py` 校验基线 SHA-512 并启动两套隐藏窗口的 Minecraft 客户端，`SavedMachines.java` 在停服后从磁盘读取方块实体与玩家文件，`delivery.py` 将实测 JAR、磁盘读数及冷重建结果绑定到同一份 Evidence。上游对照本轮通过 Forge 40 项、NeoForge 175 项，官方和 Unity 使用相同断言。
