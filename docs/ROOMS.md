# 多房间与地图副本

## 测试入口

默认进入 1 号公共房间，第一位入座的真人成为房主。自建房从 2 号起顺序分配编号，创建者担任房主。空房在下一次服务器更新时回收。公共房主退座后由仍在座的真人接任，自建房房主离房后按加入顺序交接。房间、座位和准备状态只保留到服务器停服。

先在主世界用 OP 设置 T 家、CT 家、A、B 和地图边界，确认双方出生点脚下有支撑且头部空间足够。只有通过 Arena.ready 并有边界的地图参与正式开局。0 号槽仍保留 OP 空房原地调试入口。不要用生产世界做调试。

| 命令 | 用途 |
| --- | --- |
| `/psroom list` | 查看房间号、阶段、双方人数 |
| `/psroom create` | 创建并进入房间，创建者成为房主 |
| `/psroom join 2` | 加入 2 号房 |
| `/psroom t`、`/psroom ct` | 入座或换队，也可使用原 F6 座位 |
| `/psroom competitive`、`/psroom casual` | 房主或 OP 设置竞技 5v5 或休闲 10v10 |
| `/psroom bot 6`、`/psroom remove 6` | 房主或 OP 在第 6 座添加或移除 AI。T 为 1–5、11–15，CT 为 6–10、16–20 |
| `/psroom ready`、`/psroom unready` | 准备、取消准备。选图、复制和倒计时期间也能取消 |
| `/psroom start 3 competitive` | 全员准备后由房主指定地图槽位 3 并按竞技预设开赛。可改用 `casual`，省略预设则沿用房间设置 |
| `/psroom watch 2` | 公共房间未入座玩家或本房未入座成员进入 2 号房的观战视角 |
| `/psroom leave` | 退出观战，或在等待期离开自建房并回公共房间。公共房间内为退座 |
| `/psroom stop 2` | OP 终止 2 号房比赛或取消本轮准备 |

单人测试正式流程可依次执行 `/psroom create`、`/psroom t`、`/psroom bot 6`、`/psroom ready`，再用 F6 选图开赛。双方各需至少一席，至少一名真人参赛。所有入座真人（含参赛房主）都要准备。AI 默认就绪，未入座者无需准备。调整阵容或提前修改房间容量后需重新准备。

全员就绪后进入 SELECTING，只有房主可在 F6 同一面板选择地图和预设，点击开赛后一起提交。即使只有一张图也会等待房主确认。任一队超过 5 人时只能选休闲。服务端复核权限、阵容、地图和人数后复制地图，复制完成后倒计时 5 秒，检查出生空间并开赛。开赛前取消准备可中止流程。常规比赛结束保留座位和 AI，清除准备状态。

## 服务端边界

- Rooms 负责成员归属和维度租用。RoomFlow 负责准备、房主选图、复制及倒计时阶段。RoomMode 提供玩法标识、预设、参赛和地图条件、开赛与运行回调。RoomFlow 只接收当前阵容允许的预设编号集合。DefusalMode 是当前唯一实现，竞技和休闲共用它。实际座位、队伍、观战和重赛仍依赖 RoundDemo 和 MatchSeats 的双队模型。
- 服务器事件、命令、网络任务以及每个房间 tick 必须在对应的 Rooms.Binding 内同步执行。新回调使用 try-with-resources 和 Rooms.bind(player) 或 Rooms.bindLevel(level)。禁止把作用域跨线程传递。全服枪械目录、玩家偏好和战绩仍共用，比分、C4、AI、钱包、烟雾、雷达、掉落和爆炸还原队列按房间隔离。
- 数据包预注册 pixelstrike:match_1 至 match_4。等待房间不占用维度。开赛时从已加载的比赛维度中租用一个无人且未被占用的实例，保持模板坐标。扩容时可在数据包中添加 `pixelstrike:match_5` 等以正整数编号的空白维度。默认最多同时运行四场实例比赛，全部占用时保留准备状态，房主可稍后重试。取消、启动失败或比赛结束后归还实例。ArenaCopy 先分批清除该维度上次记录的区域，再按水平边界复制主世界整个高度。结束时清理玩家及战斗实体，方块留到下次复用时清理。不可把这些维度用作常驻建筑世界。
- 仅复制方块状态、告示牌与旗帜数据。实体、容器内容、自定义方块实体数据、命令方块和传送门等不随图复制。地图应使用静态建筑。复制期间不要改动模板方块，几何数据按 tick 读取。大图在读取未加载区块时可能超过单 tick 预算。
- 正式比赛与观战进入前保存返回位置，重生、重连先判断所属房间。比赛结束或再次登录时再归还，恢复逻辑依赖玩家持久化数据。维度文件属于存档，移除模组前先停赛并备份。

## UI 对接

保持通道协议 16。Menu 中的 rooms 是房间摘要列表，包含 id、modeId、phase、count、capacity、preset、casual、map。当前房间通过 preset 标明当前或已提交的预设。房主可开赛时收到 presets 列表，每项包含 id、t、ct、enabled。当前房间提供 roomId、roomOwner、ownerId（有房主时）、roomPhase、modeId、ready、ready0 至 ready19、canStart 和 matchMap。canStart 只对有权开赛的房主为真，此时 maps 仅包含可用于正式比赛的地图。

ArenaPackets.Request 的 action 支持 create、join、roomLeave、roomWatch、ready、unready、hostStart。join 和 roomWatch 的 slot 是房间号。hostStart 的 slot 是地图号，value 为房间号和预设，例如 `2:competitive` 或 `2:casual`。服务端拒绝跨房间请求。测试命令的简短反馈和 UI 文案留待 SCSowo 定稿。

## 验证

RoomFlowTest 验证全员就绪后等待确认、重复开赛、人数上限、取消准备、阵容变化和房间隔离。RoomInstanceGameTest 在独立 Forge 世界验证公共房主交接、越权和失效请求、超过四个房间时使用 9001 号地图、同图双副本、旧区域清理、不同预设并行开赛、观战进出、独立停赛和背包恢复。模拟客户端不覆盖真人连接、区块同步及 TaCZ 枪械画面。
