# 0.6.0 实机回归

在项目根目录运行。使用 Java 25、本机合法安装的 MC 26.2 客户端与官方专服包。所有 `--out` 均应指向尚不存在的新目录，`--eula` 使用测试实例已接受的本地文件。各服务器串行运行。

| 测试入口 | 实际检验 |
| --- | --- |
| `review54/native_client.py` | 真实客户端进服。服务端新建带一个非空标签的注册表、冻结两次并验证双向成员关系，再执行原版服务端挖矿、劫掠兽踩踏作物和命令取消/替换。客户端在图集上传完成和资源重载后读取精灵。 |
| `review55/mixed.py --operational` | 从上一轮原包矩阵的 `inputs.json` 恢复同一批模组、插件和配置。用两名玩家重新测量位移、背包和箱子，另测授权、回家、聊天过滤、个人静音和命令拦截。 |
| `review60/plugins.py` | 两个上游插件、同一个测试插件，分别在 Unity 和 Paper 写入 WorldGuard 的测试 UUID、离线查询 SQLite、重启从插件读回。检查 WorldEdit 实际加载的适配器，失败时另记录对应版本构造器的异常链。 |
| `review54/fabric_transfer.py` | 无显式 Fabric API 依赖的测试入口、原始 Lithium、两者同服三种配置。测试对象共享、入口回调、依赖范围及事务存取。 |
| `review40/corpus_delta.py` | 对相同的 3 × 50 个原包比较前后版本，保存每个 JAR 的缺失引用与散列。 |
| `review60/Anchors.java` | 在 MC 26.2 服务端 JAR 中核对 23 个类的 25 处原版规则读取与下游事件调用。用 JDK 25 编译后，按 `mc.unity.bootstrap.Anchors <server-26.2.jar>` 启动，类路径包含加载器 JAR、原版服务端类及其库。 |

Python 测试的输入参数可用 `--help` 查看。客户端见证 JAR 由 `java -Dmc.unity.buildClientWitness=true standalone/Build.java <项目目录> <Mojang专服bundle> <已安装客户端目录>` 生成。正式发行 JAR 不包含见证模组。源码归档使用 `review60/source.py`；`clean_rebuild.py` 从实际生成的 ZIP 独立重编译并核对二进制。
