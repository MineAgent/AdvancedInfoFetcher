# MC Advanced Info Fetch (AdvancedInfoFetcher)

Minecraft **26.2 / 26.3**（Fabric）客户端只读信息接口：把玩家状态用纯文本吐出来，方便脚本/命令行读取。
同一个 jar 同时支持这两代游戏。

这个模组是从 [mcctl](https://github.com/MineAgent/mcctl) 里拆出来的 `/info` 功能，
独立成一个模组，挂在 **MGHttpdProvider** 的共享 HTTP 服务（`127.0.0.1:3420`）的 `/aif` 前缀下，和 mcctl（`/ctl`）共用一个端口。

```
GET /aif/            使用说明
GET /aif/info        玩家信息：坐标/方位/生命值/饱食度/饱和度/状态效果/目标方块/光照
                     （别名 /aif/player、/aif/info.txt）
GET /aif/block       按坐标查询方块：ID/状态属性/光照（?x=<x>&y=<y>&z=<z>）
                     （别名 /aif/block.txt）
GET /aif/inventory   背包物品：主背包/副手/盔甲，以及打开中的熔炉/箱子
                     （别名 /aif/inv、/aif/inventory.txt）
GET /aif/world       世界信息：维度/时间/天数/游戏刻/天气
                     （别名 /aif/dimension、/aif/world.txt）
GET /aif/msg         聊天信息：自上次请求 /aif/msg 以来聊天栏出现的一切
                     （别名 /aif/chat、/aif/msg.txt）
GET /aif/sound       声音信息：字幕声音，不含背景声；默认最近 5 秒
                     （窗口 /aif/sound/5s、/10s、/30s；别名 /aif/sounds、/aif/sound.txt）
GET /aif/allsound    全部声音：同 /aif/sound，但包含背景声，与 /aif/sound 共用队列
                     （窗口 /aif/allsound/5s、/10s、/30s；别名 /aif/sound/all）
```

`GET http://127.0.0.1:3420/` 由 MGHttpdProvider 提供，列出当前挂载的所有 endpoint。

```bash
curl http://127.0.0.1:3420/aif/
curl http://127.0.0.1:3420/aif/info
curl 'http://127.0.0.1:3420/aif/block?x=10&y=64&z=-3'
curl http://127.0.0.1:3420/aif/inventory
curl http://127.0.0.1:3420/aif/world
curl http://127.0.0.1:3420/aif/msg
curl http://127.0.0.1:3420/aif/sound
curl http://127.0.0.1:3420/aif/sound/10s
curl http://127.0.0.1:3420/aif/allsound/30s
./aifetch info
./aifetch block 10 64 -3
./aifetch inventory
./aifetch world
./aifetch msg
./aifetch sound
./aifetch sound 10s
./aifetch allsound 30s
```

## 输出格式

`200 text/plain; charset=utf-8`，每行一条。

`GET /aif/info`：

```
玩家：Steve
坐标：-222.94 106.0 103.1
方块：-223 106 103
目标方块：minecraft:grass_block
光照：天空光 15（此方块不发光）
方位：west
yaw：-266.7
pitch：30.1
选中：3
生命值：20.0
饱食度：18
饱和度：5.0
效果：
minecraft:haste 2 95
minecraft:speed 1 无限
```

| 字段 | 说明 |
| --- | --- |
| `玩家` | 用户名 |
| `坐标` | 精确坐标，保留 2 位小数 |
| `方块` | 所在方块坐标（整数） |
| `目标方块` | 准星指向方块的命名空间 ID；指向天空/实体/空气时为 `未选中` |
| `光照` | 目标方块位置的原始光照，范围 0-15；方块光为 0 时输出 `光照：天空光 <n>（此方块不发光）`，方块光大于 0 时输出 `光照：<最大值> (方块光 <n> / 天空光 <n>)`；`未选中` 时没有这一行 |
| `方位` | `north` / `south` / `east` / `west` |
| `yaw` `pitch` | 朝向角度，保留 1 位小数 |
| `选中` | 快捷栏选中格，1-9 |
| `生命值` | 当前血量，保留 1 位小数（上限 20） |
| `饱食度` | 饥饿值，整数 0-20 |
| `饱和度` | 饱和度，保留 1 位小数 |
| `效果：` | **只有存在状态效果时才出现**，按效果 ID 排序 |
| 效果行 | `<效果ID> <等级> <剩余秒数>`，等级从 1 起；永久效果剩余秒数为 `无限` |

> 维度原本在 `/aif/info` 里，1.6.0 起移到 `/aif/world`（和时间、天气放在一起）。

`目标方块` 有两类光照输出：

```text
目标方块：minecraft:stone
光照：天空光 15（此方块不发光）

目标方块：minecraft:torch
光照：14 (方块光 14 / 天空光 0)
```

没有方块目标时只输出 `目标方块：未选中`，不再输出 `光照`：

```text
目标方块：未选中
```

* 光照取目标方块自身位置，读的是原始方块光/天空光，不做昼夜天空光衰减，也不是命中面相邻位置的光照。
* 准星命中实体、天空或空气时都算 `未选中`；目标方块被破坏后命中结果尚未刷新也按 `未选中` 处理。
* `/aif/info` 与 `/aif/player` 返回同一份内容；这是附加字段，旧字段顺序不变。

`GET /aif/block?x=10&y=64&z=-3`：

```text
坐标：10 64 -3
方块：minecraft:oak_stairs
属性：facing=east half=bottom shape=straight waterlogged=false
光照：天空光 15（此方块不发光）
```

| 字段 | 说明 |
| --- | --- |
| `坐标` | 查询的方块坐标（整数） |
| `方块` | 该位置方块状态的命名空间 ID |
| `属性` | 方块状态的全部属性，按属性名排序，以空格分隔；没有属性时整行省略 |
| `光照` | 该位置的原始方块光/天空光，格式和规则与 `/aif/info` 的目标方块相同 |

* `x`、`y`、`z` 必须各出现一次，且只能是十进制整数；缺失、重复、未知参数、小数、相对坐标或超出 `int` 范围都返回 `400`。
* 空气是已加载的真实方块状态，返回 `200` 和 `minecraft:air`。
* `y` 超出当前维度的建筑高度返回 `400`；所在区块未加载返回 `409`，正文会明确说明是区块未加载。
* 只读取客户端当前维度和已加载区块，**不会加载区块或发送数据包**，也不要求服务端安装本模组。未加载的区域因此无法查询。
* 只返回方块状态和光照，不包含方块实体内容或 NBT；客户端通常拿不到未打开容器的这些数据。
* 查询完全只读，不消费聊天或声音队列；同一坐标重复查询结果一致，除非世界本身已改变。

`GET /aif/inventory`（只有打开了容器界面时才追加对应段落，否则这两段完全不出现）：

```
背包：
minecraft:crafting_table 1
minecraft:stone 15
副手：
minecraft:torch 7
盔甲：
minecraft:diamond_helmet 1
熔炉：
类型：minecraft:furnace
原料：
minecraft:raw_iron 8
燃料：
minecraft:coal 4
产物：
空
燃烧：0.85
烧炼：0.45
```

打开箱子 / 大箱子时，同样的位置追加：

```
箱子：
类型：minecraft:generic_9x6
容量：54
1：
minecraft:stone 64
3：
minecraft:iron_ingot 16
40：
minecraft:diamond 3
```

| 字段 | 说明 |
| --- | --- |
| `背包：` | **主背包 + 快捷栏**合并，按命名空间 ID 聚合（同一物品跨格相加），按 ID 排序 |
| `副手：` | 只有副手有物品时才出现 |
| `盔甲：` | 只有盔甲栏有物品时才出现，按 头/胸/腿/脚 顺序，每个有东西的栏位一行 |
| `熔炉：` | **只有打开了熔炉界面时才出现**（熔炉 / 高炉 / 烟熏炉，共用同一个菜单） |
| `类型：`（熔炉） | `minecraft:furnace` / `minecraft:blast_furnace` / `minecraft:smoker` |
| `原料：` `燃料：` `产物：` | 三个槽位；空槽输出 `空`，否则输出 `<命名空间ID> <数量>` |
| `燃烧：` | 当前燃料剩余比例，`0.00`-`1.00`（刚点燃为 1.00） |
| `烧炼：` | 当前物品烧炼进度，`0.00`-`1.00` |
| `箱子：` | **只有打开了箱子界面时才出现**（箱子 / 陷阱箱 / 大箱子 / 木桶，都用 `ChestMenu`） |
| `类型：`（箱子） | 菜单 ID：`minecraft:generic_9x3`（27 格）/ `minecraft:generic_9x6`（54 格）等 |
| `容量：` | 箱子格数，小箱子/木桶 `27`，大箱子 `54` |
| `<槽位号>：` | 槽位从 **1** 开始；**空槽位直接跳过**，不输出任何行 |

* 不做"是不是盔甲"的判断——盔甲栏里有什么就输出什么（戴南瓜就输出 `minecraft:carved_pumpkin 1`）。
* 空栏不输出任何行；`副手：`/`盔甲：`/`效果：` 整段消失。
* 熔炉段 / 箱子段只在对应界面打开时输出；未打开任何容器时 `/inventory` 的输出与之前**完全一致**。
* 整个箱子为空时，`箱子：` 段只有 `类型：` 和 `容量：` 两行（因为空槽位全部跳过）。
* 客户端只有在容器界面打开时才知道容器内容，所以必须先右键打开；潜影盒用的是另一个菜单
  （`ShulkerBoxMenu`），当前不支持（与 craftcmd 一致）。
* 数据在客户端主线程（渲染线程）读取，拿到的是完整一致的快照。

`GET /aif/msg`：

```
[Baritone] Baritone settings file not found, resetting.
<Steve> 你好
已将游戏模式设置为 创造模式
未知或不完整的命令。错误见下
definitely_not_a_command<--[此处]
```

| 字段 | 说明 |
| --- | --- |
| 每行 | 聊天栏里一条消息的原文（`Component#getString()`，去掉样式，不加任何前缀） |
| 顺序 | 按进入聊天栏的先后顺序 |
| 范围 | **只包含上一次 `GET /msg` 之后新出现的消息**，读取即清空 |
| 内容 | 聊天栏里的一切：玩家聊天、指令输出、`[Baritone]` 等模组输出、报错、加入/退出与死亡提示 |
| 换行 | 消息自带的换行会被转义成字面量 `\n`，所以**每条消息严格占一行**，与客户端日志里的 `[CHAT]` 行为一致 |
| 空结果 | 没有新消息时返回 `200` + 空正文 |
| 溢出 | 缓存上限 16384 条；若一直没人读取导致溢出，最早的会被丢弃，下一次输出第一行是 `注意：消息过多，缓冲区已丢弃 <数量> 条早期消息` |

* 想只拿增量就定时轮询 `/msg`；两次 `GET /msg` 之间不会重复，也不会丢（除非溢出）。
* `HEAD /msg` 返回 `405`：`HEAD` 会先取走消息再丢弃正文，所以干脆拒绝。
* 只管聊天栏；隐藏式字幕（辅助功能里的声音字幕）、动作栏（overlay）提示与 `/title` 标题不在这里。
* 抓取点挂在 `ChatComponent#addMessage` 上（Mixin）：原版三个入口
  `addClientSystemMessage` / `addServerSystemMessage` / `addPlayerMessage` 都会汇聚到这里，
  所以指令反馈、模组输出、报错一个不漏，并且**只记一次**。

`GET /aif/sound`（默认最近 5 秒，同时过滤背景声）：

可选的时间窗口（两条声音路径都支持）：

| 路径 | 时间窗口 |
| --- | --- |
| `/aif/sound`、`/aif/sound/5s` | 最近 5 秒（默认） |
| `/aif/sound/10s` | 最近 10 秒 |
| `/aif/sound/30s` | 最近 30 秒 |
| `/aif/allsound`、`/aif/allsound/5s` | 最近 5 秒（默认） |
| `/aif/allsound/10s` | 最近 10 秒 |
| `/aif/allsound/30s` | 最近 30 秒 |

只接受 5s、10s、30s；例如 `/aif/sound/15s` 返回 `400`。

```
方块：被破坏 左 1.25
苦力怕：嘶~ 中 4.00
末影人：传送 右 0.10
```

| 字段 | 说明 |
| --- | --- |
| `<字幕文本>` | 原版隐藏式字幕为该声音显示的字幕文本，取自游戏当前语言的 `Component#getString()`，如 `方块：被破坏` |
| `<左\|中\|右>` | 播放开始时声音相对玩家的方位；`中` 对应原版不画箭头的情况 |
| `<秒数>` | 从播放开始到**本次读取**的间隔，单位秒，保留 2 位小数 |
| 顺序 | 按实际播放的先后顺序，每播放一次一行；相同字幕播放多次就是多行，不合并 |
| 范围 | 只包含上一次读取之后新开始播放、带非空字幕文本、年龄不超过所选窗口、且不是背景声的声音；任何一次读取都清空整队 |
| 空结果 | 没有新声音且没有其他提示时返回 `200` + 空正文 |
| 过期 | 年龄超过 30 秒的记录不输出；窗口小于 30 秒时，窗口外但尚未满 30 秒的记录也不输出，并随整队清空 |
| 历史不足 | 距上一次读取不足本次窗口时，开头提示 `注意：请求最近 <窗口> 秒，但自上次读取只过去 <秒数> 秒；更早的记录已被清空` |
| 溢出 | 缓存上限 16384 条；溢出时最早的会被丢弃，之后输出开头会多一行 `注意：声音过多，缓冲区已丢弃 <数量> 条早期声音` |

* **只记录字幕声音，但不要求打开字幕设置**：声音事件解析后带非空字幕文本才会进入队列；
  客户端选项里关闭隐藏式字幕，接口仍照常记录。
* 默认过滤以下**背景声**：脚步（路径以 `.step` 结尾）、音乐（`music.*`、`music_disc.*`）、
  环境音（`ambient.*`）、UI（`ui.*`）、天气（`weather.*`）。其余声音全部输出，不合并。
  过滤按声音事件的命名空间 ID 判断，即使它们带字幕也不出现在 `/aif/sound`。
* 每条记录在 30 秒内保持不变，不会因暂停或转动视角而消失或改写；读取时只输出年龄不超过
  所选窗口的记录，然后清空整个队列。30 秒仍是记录的最长保留期。
* 任何读取都会清空队列，包括没有输出的背景记录、窗口外记录和空结果读取。因此先读 5 秒后，
  5～30 秒的旧记录不会留给之后的 10/30 秒查询；想读更长窗口必须在这次直接指定。
* **历史不足提示**：只要之前真正读取过，且距上一次读取不足本次请求的窗口，输出开头就会多一行
  `注意：请求最近 30 秒，但自上次读取只过去 10.23 秒；更早的记录已被清空`。
  上一次读取走的是 `/sound` 还是 `/allsound`、窗口是多少都不影响。提示中的秒数向下截到
  2 位小数。空结果读取也算一次读取；第一次读取没有该基准。
  默认 5 秒同样适用：如果轮询间隔短于 5 秒，每次读取都会先出现这一行。
* 提示固定按“历史不足、超过 30 秒、缓冲区溢出、声音记录”的顺序输出。
  没有超过 30 秒的记录时不会出现过期提示；窗口本身小于 30 秒而被排除的记录不算过期。
* 秒数使用单调时钟计时，不受调整系统时间影响；从播放开始到读取之间的游戏暂停时间也计入。
* 方位在播放开始时确定，沿用原版字幕的算法：声音落在视线正前方（前向点乘大于 0.5）时
  原版不画箭头，记为 `中`；否则看右方向点乘，大于 0 为 `右`，小于 0 为 `左`，等于 0
  （例如正上方或就在玩家处）也记为 `中`。因此 `中` 包含原版不画箭头的前方扇区，
  不只是正中一条线。
* 字幕文本只输出纯文本，保留原字幕里的空格。解析时最后两个空白分隔字段分别是方位和秒数，
  其余部分都是字幕文本；字幕内的换行会转义成字面量 `\r` / `\n`，保证每条记录严格一行。
* 只记录声音引擎**真正开始播放**的音效（含 `STARTED_SILENTLY`）：没有字幕、未知音效、空音效、
  音频未加载完成，以及音量算出为 0 而最终被跳过的都不会出现。
* 抓取点挂在 `SoundEngine#play` 返回处（Mixin），从本次调用已经解析好的声音事件取字幕，
  不再次解析声音实例。`SoundManager#play`、延迟播放和 `tickInGameSound` 都经过这里。
* `HEAD /sound` 返回 `405`，理由和 `/msg` 一样。
* 旧的 `/aif/keysnd`、`/aif/keysnd.txt`、`/aif/keysounds` 已移除，请求它们返回 `404`；
  需要过滤后的声音用 `/aif/sound`，需要全部声音用 `/aif/allsound`。

`GET /aif/allsound`：

行格式、窗口选择、5/10/30 秒限制、历史不足提示、30 秒过期、16384 条上限、方位和计时规则
都和 `/aif/sound` 完全相同，区别只是**不过滤背景声**。例如：

```
方块：被破坏 左 10.25
脚步声 中 9.80
音乐 中 8.50
苦力怕：嘶~ 右 3.00
```

* 默认路径和别名是 `/aif/allsound`、`/aif/sound/all`、`/aif/allsounds`、`/aif/allsound.txt`、`/aif/soundall`，都读取 5 秒；
  更长的窗口用 `/aif/allsound/10s` 或 `/aif/allsound/30s`。
* **和 `/aif/sound` 共用同一个队列**：`/aif/sound` 读取时也会清空整个队列，包括被它过滤掉、
  没有输出的背景记录；反过来先读 `/aif/allsound` 后，`/aif/sound` 也读不到旧记录。
  要全部声音就只读 `/aif/allsound`，平时只读 `/aif/sound`，不要连续读两个。
* `HEAD /allsound` 同样返回 `405`。

`GET /aif/world`：

```
维度：minecraft:overworld
时间：6000
天数：12
游戏刻：295000
天气：clear
```

| 字段 | 说明 |
| --- | --- |
| `维度` | 维度命名空间 ID，例如 `minecraft:overworld`（1.6.0 起从 `/aif/info` 移到这里） |
| `时间` | 主世界时钟的时刻，`0`-`23999`；`0`=清晨、`6000`=正午、`12000`=黄昏、`18000`=午夜。**没有昼夜循环的维度（下界、末地）输出 `不可用`** |
| `天数` | 主世界时钟经过的整天数 |
| `游戏刻` | 世界创建以来的总 tick 数（`Level#getGameTime()`） |
| `天气` | `clear` / `rain` / `thunder` |

* Minecraft 用 world clock 体系取代了旧的 per-level `dayTime`；这里读的是**主世界时钟**
  （`Level#getOverworldClockTime()`），它才是驱动昼夜的那个。
* `天气` 取客户端**当前渲染状态**（`isRaining` / `isThundering` 基于雨/雷等级阈值），
  所以 `/weather rain|thunder|clear` 之后有约 5 秒的过渡，不会立刻翻转。
* 和 `/info`、`/inventory` 一样是**快照**（不是增量），每次请求都返回当前值。
* 在下界/末地：`时间` 输出 `不可用`，`天气` 恒为 `clear`；`天数`/`游戏刻` 仍是主世界的计数。

* 整个模组仍然**不依赖 Fabric API**，只用 Fabric Loader 自带的 Mixin（但**依赖 MGHttpdProvider**，见下）。

### 退出时不再写崩溃报告

已挪到 MGHttpdProvider：共享 HTTP 服务的 `HTTP-Dispatcher` 是非 daemon 线程；provider 的
`ClientExitWatcher` 守候渲染线程，线程结束后停掉自己的服务，`HTTP-Dispatcher` 随之消失。
它**不调用 `System.exit`**，JVM 在自己的非 daemon 线程都结束后自然退出，正常退出不会产生
`Client shutdown from post-main` 崩溃报告。

别的模组留下的非 daemon 线程（例如 Baritone 的 worker pool）会拖住 JVM，15 秒后原版看门狗
照实写报告并 `System.exit(-8)`；这是 provider 有意不替别人兜底，那类模组要自己收尾
（Baritone 有专门的 MGBaritoneCrashGuard）。
细节见 [MGHttpdProvider 的 README](https://github.com/MineAgent/HttpdProvider)——本模组不再自己起服务，
也就不再持有这段逻辑。

## 构建 / 安装

需要 JDK 25（Minecraft 26.2 / 26.3 要求）。26.1 起官方代码不再混淆，所以 Loom 不需要 mappings 配置。
构建仍以 26.3 为编译目标，生成的 jar 同时支持 26.2 和 26.3。
编译依赖 MGHttpdProvider 的 API jar（`libs/httpdprovider-1.0.jar`，已在仓库里）；重新生成它：在
[HttpdProvider 仓库](https://github.com/MineAgent/HttpdProvider) 跑 `./gradlew build`，把
`build/libs/httpdprovider-1.0.jar` 复制到本仓库的 `libs/`。它是 `compileOnly`，不会被打进本模组的 jar。

```bash
./gradlew build      # 产物: build/libs/advanced-info-fetch-1.8.2.jar
```

把 jar **和 MGHttpdProvider 的 jar（`httpdprovider-1.0.jar`，必需）**一起放进 `.minecraft/mods/`，
启动后日志里会有：

```
MGHttpdProvider listening on http://127.0.0.1:3420
registered /aif (AdvancedInfoFetcher — 只读状态 ...)
```

不需要 Fabric API，只要 Fabric Loader 0.19.5+（26.2 实例可用 0.19.5，26.3 实例用 0.20.1）；
`/msg` 和 `/sound` 的抓取用 Mixin，
Mixin 由 Fabric Loader 自带（`advanced-info-fetch.mixins.json`）。

## 目录

```
src/main/java/com/example/aif/
  AdvancedInfoFetchMod.java  Fabric 客户端入口, 把 /aif 注册到 MGHttpdProvider
  InfoEndpoint.java          /aif 前缀下的只读 endpoint (只接受 GET/HEAD)
  InfoProvider.java          数据来源抽象 (info / inventory / messages / sounds / world / block)
  BlockLookup.java           坐标方块查询结果: 找到 / 无世界 / 越界 / 区块未加载 / 失败 (无 Minecraft 依赖)
  PlayerInfoProvider.java    读取玩家坐标/方位/目标方块/光照/生命值/效果/背包/熔炉/箱子/世界状态/指定坐标方块 (Minecraft 相关代码都在这里)
  LineBuffer.java            有界线程安全行缓冲: push / 整体 drain, 溢出提示 (无 Minecraft 依赖)
  ChatLog.java               聊天记录缓冲: 抓取方 push, GET /msg drain
  SoundLog.java              字幕声音队列: 字幕/方位/开始时间, 读取时算年龄并清空 (无 Minecraft 依赖)
  SoundRecorder.java         从已解析的声音事件取字幕, 按原版算法判定左右/中
  Help.java                  GET /aif/ 返回的使用说明
src/main/java/com/example/aif/mixin/
  ChatComponentMixin.java    注入 ChatComponent#addMessage, 把每条聊天栏消息交给 ChatLog
  SoundEngineMixin.java      注入 SoundEngine#play, 把真正播放的字幕声音交给 SoundRecorder
src/main/resources/
  advanced-info-fetch.mixins.json  Mixin 配置
tools/VerifyServer.java      脱离游戏验证 HTTP 层 (假数据源)
tools/VerifySoundLog.java    脱离游戏验证声音队列、窗口选择、历史不足提示、过滤、读取计时、过期与溢出
aifetch                      命令行封装脚本
libs/httpdprovider-1.0.jar   MGHttpdProvider 的 API (编译用, compileOnly)
```

脱离游戏验证 HTTP 层：

```bash
LOG4J_API=$(find ~/.gradle/caches/modules-2/files-2.1/org.apache.logging.log4j/log4j-api \
  -name 'log4j-api-*.jar' | sort -V | tail -1)
javac --release 25 -encoding UTF-8 -d /tmp/aif-verify -cp "libs/httpdprovider-1.0.jar:$LOG4J_API" \
  src/main/java/com/example/aif/{InfoProvider,BlockLookup,InfoEndpoint,Help,LineBuffer,SoundLog}.java tools/VerifyServer.java
java -cp "/tmp/aif-verify:libs/httpdprovider-1.0.jar:$LOG4J_API" VerifyServer
curl http://127.0.0.1:3420/
curl http://127.0.0.1:3420/aif/info
curl 'http://127.0.0.1:3420/aif/block?x=10&y=64&z=-3'
curl http://127.0.0.1:3420/aif/inventory
curl http://127.0.0.1:3420/aif/world
curl http://127.0.0.1:3420/aif/msg
curl http://127.0.0.1:3420/aif/sound
curl http://127.0.0.1:3420/aif/allsound
curl http://127.0.0.1:3420/aif/sound/10s
curl http://127.0.0.1:3420/aif/allsound/30s
```

脱离游戏验证声音队列：

```bash
javac --release 25 -encoding UTF-8 -d /tmp/aif-sound-verify \
  src/main/java/com/example/aif/{SoundLog,LineBuffer}.java tools/VerifySoundLog.java
java -cp /tmp/aif-sound-verify com.example.aif.VerifySoundLog
```

26.3 上用 `advanced-info-fetch-1.8.0.jar` 实测过：`/aif/info`、`/aif/world`、
`/aif/inventory`、`/aif/msg` 返回正常，mixin（ChatComponent / SoundEngine）无注入错误；
`/aif/sound` 的字幕文本、左右/中方位、读取时秒数、30 秒内等待仍保留、读取后清空也已进游戏验证。

恢复双版本支持后，在与其余模组同装的隔离集成测试中，26.2 与 26.3 上 `/aif/info`、`/aif/inventory`、
`/aif/world`、`/aif/msg`、`/aif/sound`、`/aif/allsound` 均正常返回 200。

## 许可证

LGPL-3.0-only：完整文本见 [`LICENSE`](LICENSE)，其中引用的 GPL-3.0 见 [`LICENSE.GPL-3.0`](LICENSE.GPL-3.0)。
源码文件头部标有 `SPDX-License-Identifier: LGPL-3.0-only`。
