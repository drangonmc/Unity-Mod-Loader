# Unity 0.4.1 Beta

Minecraft Java 26.2，Java 25。解压 Standalone 后运行 `Start-Unity.cmd`。将作者发布的 Bukkit、Spigot 和 Paper 插件及其依赖放在脚本旁的 `plugins/`，服务端模组放在 `standalone-instance/mods/`。客户端先安装原版 26.2，再运行 `Install-Unity-Client.cmd`。两端均由 Unity 独立内核启动。

## Forge 原包实测

在同一台专服上保留 More Berry Uses、Macaw’s Windows、Macaw’s Fences、Advanced Furnace 和 Bedrock Crafter，以及 WorldEdit、WorldGuard、Residence、LuckPerms 等插件。按作者发布的端侧安装样本。两台真实客户端在隐藏窗口各完成首启和重启测试。

| 作者原包 | 双客户端观察 |
| --- | --- |
| Sound Physics Remastered 1.5.2 | 在相同声源和听者坐标播放同一音符。两端日志中的直达增益均随石墙降低。测量来自作者的声学处理日志，测试使用静音输出。 |
| Boat Item View 0.0.9 | 玩家实际划船时，白名单罗盘的手持渲染高度为 1，木棍为 0。重启后可再次骑乘相同标签的船。 |
| Prism 1.1.2 | 两端通过被作者 Mixin 扩展的游戏颜色解析器，读回带透明度的 `8012ab34`。 |
| BHMenu | 两端均打开作者的 PackConfigScreen，可见 5 个控件。 |
| Durability Tooltip | 普通提示模式下，损耗 37 点的钻石镐显示 `Durability: 1524 / 1561`。同时加载其前置 SuperMartijn642’s Config Lib。 |

两人的背包分别保有 7 和 8 个金锭，胸箱中有 11 个绿宝石。服务端与两个客户端均在重启后读回这些数量。独立测试通道通过两个真实连接完成服务端发送、客户端处理并回传、服务端主线程核对发送者与序号。

## 保护插件与运维

以免费 JustClaim 替换 Lands，并加入 GriefPrevention。WorldEdit 7.4.6 在两种真实领地内分别测试所有者和访客。方块、盔甲架与生物群系写入遵守领地规则，公共区域允许双方编辑；领地随存档重载。针对两个新插件验证了机器挖掘、放入、取出三种权限查询。原有完整存档另外以真实无人机复核 Residence 拒绝路径。标准 WorldEdit 是这轮验证范围，FAWE 和 Lands 尚待单独验证。

服务器内执行 `/unity doctor`，可以在实例中的 `unity-diagnostics.txt` 查看实际加载的模组、插件及首批缺失符号或保护查询告警。启动失败时使用 `Unity-Diagnostics.cmd` 生成离线报告，列出磁盘上的 JAR 与留存的启动诊断。

## 加载器改动与边界

- Forge 扩充模组路径与元数据、配置列表、显示兼容声明、公共初始化、物品提示和带判别号的 SimpleChannel。惰性能力映射跟随父对象失效，注册前的监听在能力实际注册时收到通知。两个空栈按不可堆叠处理，数量小于或等于零的复制返回空栈。
- NeoForge 增加模组文件、元数据、资源访问、客户端重载与调试条目、经验球拾取和方块实体渲染扩展的适配。Fabric 轻量模式扩充版本解析、元数据、输入、连接及资源重载。完整 Fabric API 继续使用匹配版本的官方模块。
- 修正 Paper 类型化物品工厂的 Consumer 重载、非法方块数据的异常类型，以及已废弃的单参数玩家显隐调用。Forge 的屏幕渲染事件保留传给原版的时间参数。Fabric 的实体加载许可回调在已有平台否决后跳过。
- 以同一套 88 个服务端原包、14 个插件、每客户端 86 个原包回测完整 Fabric API 和已有存档。另一次混装在这组作者模组上按端侧叠加六个新样本，专服共 90 个、每客户端 92 个，配合 17 个第三方插件验证同一套玩法与重启。以上计数单列官方 Fabric API，排除验收探针。联机环境为本地离线回环。TerraBlender 原包有不匹配 26.2 原版的方法访问转换规则，保留为未通过样本。

## 固定样本的静态扫描

每个平台使用同一批 50 个原始 JAR。表中“清零”表示扫描顶层 JAR 时，所有被检查的类、成员及元数据均通过。运行时依赖、分支语义和 Mixin 注入仍须通过游戏验证。

| 平台 | 静态清零的 JAR，0.4.0 → 0.4.1 | 按 JAR 去重的缺失符号合计 |
| --- | --- | --- |
| forge | 9/50 → 21/50 | 870 → 630 |
| neoforge | 8/50 → 20/50 | 1092 → 907 |
| fabric | 16/50 → 21/50 | 1024 → 941 |

逐符号的 Top 20 和受影响 JAR 名单收录在 Evidence 的 top20.json。覆盖面以此版本的实测组合为准。
