# 方块与物品扩展验收

MC 26.2，Forge 65.1.5，NeoForge 26.2.0.93，Java 25。生产实现与测试样本通过平台契约衔接。三个新增作者原包的 SHA-256、SHA-512 与发布地址在 originals.json。

| 测试 | 入口与观测 |
| --- | --- |
| 作者方法筛选 | review61/ExtensionUses.java、coverage.py 从官方 SDK 读取描述符，按原包声明的平台检查类的继承关系、覆写与常量池成员引用。二进制静态盘点在两版均解析 Unity 的共有父接口。 |
| 原生对照 | reference.py 针对原生 Forge 或 NeoForge 公共 API 编译各自的 AuthorReference.java.in，同一个编译结果及同一组作者原包依次用于该平台原生专服和 Unity。Forge 原生服务端来自该版本官方安装器，NeoForge 使用未改动的 26.2.0.93 发行版。 |
| 真实混装 | review55/mixed.py 的 --extension-original 参数可重复使用，和 --operational、--map-jar 一起恢复 99 模组、18 插件基线并添加三份原包。author_gameplay.py 驱动两个隐藏客户端，同时用原版指令检查世界和方块实体。 |
| 存档上的无线交互 | circuit.py 在完整服务端已经停服后，重新加载同一世界和两个玩家数据。两位玩家轮流切换发射器旁的拉杆，记录两人看到的远端接收器状态与服务端判定。 |
| 隔离边界 | NativeExtensions.java 验证可取消的丢弃、停止使用一次、非玩家耐久归属、模拟与实际世界中的红石回调和双向活塞黏连。 |
| 上游回归 | review61/forge_junit.py 与 upstream_junit.py 分别使用锁定的 40、175 个官方用例。reference.py 是另外的真实作者交互对照。 |

每轮使用独立的输出目录，传入真实服务端和客户端目录及本地测试 EULA。逐项参数见各脚本的 --help。验收后使用 review61/checkpoint.py --extensions 生成独立候选；基线参数指向上一份 0.6.1 候选的 evidence 目录。
