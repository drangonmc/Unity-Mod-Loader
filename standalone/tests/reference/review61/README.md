# 0.6.1 候选复测

运行目录为 Unity 项目根目录。需要 JDK 25、已安装的原版 MC 26.2、已接受 EULA 的本机测试副本，以及对应的官方 SDK。原作者模组和插件从外置输入目录加载。开发辅助命令使用独立的输出目录。

| 入口 | 输入与可复核结果 |
| --- | --- |
| `sdk_coverage.py` 与 `SdkInventory.java` | `--engine --sdk --spi --out`。SDK 版本和 JAR 散列写入 sdk-inputs.tsv。对基线和候选分别运行，可按类、签名和 static 属性比较增量。 |
| `GameLinkage.java` | 参数为原版客户端、专服及库的逐行类路径文件、TSV 输出文件、Forge 与 NeoForge 主 SDK JAR。结果给出每个无法从原版解析的成员及其上游调用方。 |
| `plugins.py`、`PluginCheck.java`、`ClipboardCheck.java` | `--engine --paper --plugins --cache --eula --out`。分别在新世界粘贴同一段楼梯和箱子、撤销、重做、完全停服、重启读取。每次操作后由原版服务端命令另行验证。 |
| `command_reference.py` | 使用 `--reference` 指定安装好的原生 NeoForge 26.2.0.93 专服根目录。两次启动使用同一测试 JAR，校验旧命令源、只给异常继续执行、取消并给异常阻止执行三种结果。 |
| `forge_metadata.py`、`VersionContract.java` | 用原始 ForgeSPI 编译测试模组，经过游戏加载读取依赖及元数据，另同 Maven 对 40 个范围与版本的组合交叉核对。 |
| `../review55/mixed.py --operational --map-jar` | 固定 98 模组基准加一份世界地图原包，两个隐藏图形客户端。启动该测试时同时运行 `map_disk.py <该测试实例目录> <证据目录>`。第一次停服的快照必须在客户端第二次地图绘制前采集。 |
| `../review54/native_client.py`、`CommerceApis.java` | 验证真实注册表、目标选择器的查询实体、生物踩踏、Forge PLAY 往返、物品与能量序列化等。 |
| `upstream_junit.py`、`forge_junit.py` | 对固定上游源文件各编译一次，相同测试字节码分别用官方 JAR 与候选 JAR 执行。逐用例名称和断言结果保存在 result.json，原始 XML 保存在各实现子目录。 |
| `method_coverage.py` | 独立使用 JaCoCo 0.8.14，统计这些上游用例触达的已声明方法。执行覆盖与行为断言分别归档。 |
| `checkpoint.py` | 核对同一候选的各阶段散列、从源码压缩包独立复建、检查实际截图和存档后，原子写入指定的本地候选目录。 |

当前案例中的世界地图快捷键为 F8。直接将现代按键字符串写入全新 options.txt 时，要同时写入 26.2 的配置数据版本；缺失版本会触发原版对旧整数按键格式的转换。硬件渲染和网络握手通过隔离的本机客户端验证，公用测试源码不会进入生产 JAR。

候选合格范围和正式标签条件都在仓库根目录的 MAINTENANCE.md。
