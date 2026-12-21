# MC 26.2 挖掘验收

使用 Java 25、Forge 65.1.5、NeoForge 26.2.0.93，保留原版作者 JAR。选择样本的数据保存在 `extensions-ranking.json`。它统计不同原包、字节码调用位置和类覆写，动态分派、反射以及玩家实际游玩次数需要另外测量。

## 文件与复测入口

| 文件 | 复测内容 |
| --- | --- |
| `coverage.py` 和 `../review61/ExtensionUses.java --calls` | 对上一候选剩余的 307 项逐签名排名，使用当前 SDK inventory 核对增量。 |
| `platform.py`、`MiningContract.java.in` | 各平台单独编译一份测试模组，使用同一 JAR 分别启动原生和 Unity 专服。控件检查位置敏感的挖掘速度、收获否决、进度重置、首次使用的实际统计计数和爆炸掉落。NeoForge 另核对创造/无耐久组件损耗回调与方块覆盖。 |
| `MiningPolicy.java` | 在隔离 Unity 专服检验模组直接请求破坏次要方块时 Bukkit 插件的否决。 |
| `mixed.py` | 从上一份已验收实例核对并复制 102 个服务端模组、每位玩家 110 个原包以及 18 个插件，另外安装调用目标接口的作者原包。用两名真实玩家的普通挖掘操作检查 3×3 区域、错误工具、物品掉落与耐久，再关闭重新启动。 |
| `checkpoint.py` | 核对上游、原生、作者、游戏与存档结果，离线重建并归集本地候选。 |

## E 盘运行

在项目根目录运行 PowerShell。以下路径对应本机；官方服务端、JDK 和以前的已验证输入可通过脚本参数替换。为每轮验收选择一个空输出目录。客户端和专服进程使用回环端口与隔离测试存档。

```powershell
$qa = 'E:\UnityQA\061-mining'
$env:TEMP = "$qa\tmp"
$env:TMP = $env:TEMP
$env:UNITY_BUILD_WORK = $env:TEMP
$env:UNITY_BUILD_CACHE = "$qa\cache\game"
$env:PYTHONPYCACHEPREFIX = "$qa\cache\python"
$env:JAVA_TOOL_OPTIONS = "-Djava.io.tmpdir=$env:TEMP -XX:-UsePerfData"
$cache = (Resolve-Path '../Unity/cache/0.2.4-Beta').Path
java "-Dmc.unity.buildOutput=$qa\build-local" '-Dmc.unity.buildClientWitness=true' standalone/Build.java . "$cache\mojang-server-26.2.jar" "$cache\client-home"
python -X utf8 standalone/tests/reference/mining61/mixed.py --out "$qa\runs\local" --build "$qa\build-local" --cache "$cache" --base '../Unity-QA-Archive/Unity-0.6.1-block-items-work/runtime/ext-verified/extensions-run' --eula '../Unity/instance/eula.txt' --author "$qa\authors\hammers-2.2-26.2-neoforge.jar"
```

`mixed.py` 逐文件验证基线并核对重启后的 JAR。证据内的候选摘要必须与实际运行的二进制一致。首次启动需使用该本机实例已接受的 EULA 副本。正式标签的条件仍为 Forge、NeoForge 全部官方 API 通过行为验收。
