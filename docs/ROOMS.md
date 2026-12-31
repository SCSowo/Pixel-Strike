# 多房间与地图副本

## 测试入口

当前用命令测试，F6 暂时沿用原布局。玩家进入服务器默认在 1 号公共房间，未入座的人不参与准备和投票。2 至 4 号按需创建，房间、座位、投票和比赛只存在于本次服务器进程。停服重启后回到公共房间。

先在主世界用 OP 设置 T 家、CT 家、A、B 和地图边界，确认双方出生点脚下有支撑且头部空间足够。只有通过 Arena.ready 并有边界的地图参与正式开局。0 号槽仍保留 OP 空房原地调试入口。不要用生产世界做调试。

| 命令 | 用途 |
| --- | --- |
| `/psroom list` | 查看房间号、阶段、双方人数 |
| `/psroom create` | 创建并进入房间，创建者成为房主 |
| `/psroom join 2` | 加入 2 号房 |
| `/psroom t`、`/psroom ct` | 入座或换队，也可使用原 F6 座位 |
| `/psroom competitive`、`/psroom casual` | 房主或 OP 设置竞技 5v5 或休闲 10v10 |
| `/psroom bot 6`、`/psroom remove 6` | 房主或 OP 在第 6 座添加或移除 AI。T 为 1–5、11–15，CT 为 6–10、16–20 |
| `/psroom ready`、`/psroom unready` | 准备、取消准备。投票、复制、倒计时期间也能取消 |
| `/psroom vote 3` | 选择地图槽位 3，截止前可改票 |
| `/psroom watch 2` | 公共房间未入座玩家或本房未入座成员进入 2 号房的观战视角 |
| `/psroom leave` | 退出观战，或在等待期离开自建房并回公共房间。公共房间内为退座 |
| `/psroom stop 2` | OP 终止 2 号房比赛或取消本轮准备 |

单人测试正式流程可依次执行 create、t、bot 6、ready。多人测试先让所有人入座，再各自准备。阵容、人数或模式预设变化后需重新准备。房主退出后按加入顺序交接。AI 不参与投票，至少需要一名真人、双方各有一席。全员准备后若只有一张可用地图就直接复制，否则投票 20 秒，所有真人投完可提前结束。最高票并列时在并列地图中随机，无票时在整个候选池随机。完成复制后倒计时 5 秒再检查出生空间并开赛，常规比赛结束保留原座位和 AI，清除准备状态。

## 服务端边界

- Rooms 负责成员归属和维度租用。RoomFlow 负责准备、投票、复制及倒计时阶段。DEFUSAL 是当前唯一玩法，竞技和休闲共用它。新模式需定义人数条件、地图要求和启动函数，回合执行仍由 RoundDemo 驱动。
- 服务器事件、命令、网络任务以及每个房间 tick 必须在对应的 Rooms.Binding 内同步执行。新回调使用 try-with-resources 和 Rooms.bind(player) 或 Rooms.bindLevel(level)。禁止把作用域跨线程传递。全服枪械目录、玩家偏好和战绩仍共用，比分、C4、AI、钱包、烟雾、雷达、掉落和爆炸还原队列按房间隔离。
- 数据包预注册 pixelstrike:match_1 至 match_4。每个房间使用同号空白维度，保持模板坐标。ArenaCopy 先分批清除该维度上次记录的区域，再按水平边界复制主世界整个高度。结束时清理玩家及战斗实体，方块留到下次复用时清理。不可把这些维度用作常驻建筑世界。
- 仅复制方块状态、告示牌与旗帜数据。实体、容器内容、自定义方块实体数据、命令方块和传送门等不随图复制。地图应使用静态建筑。复制期间不要改动模板方块，几何数据按 tick 读取。大图在读取未加载区块时可能超过单 tick 预算。
- 正式比赛与观战进入前保存返回位置，重生、重连先判断所属房间。比赛结束或再次登录时再归还，恢复逻辑依赖玩家持久化数据。维度文件属于存档，移除模组前先停赛并备份。

## UI 对接

保持通道协议 16。Menu 中的 rooms 是房间摘要列表，包含 id、modeId、phase、count、capacity、casual、map。当前房间提供 roomId、roomOwner、roomPhase、modeId、ready、ready0 至 ready19。VOTING 时投票者还能获得 voteTime、voteMine、votes1 至 votes32。voteNeed 兼容原页面，表示投票人数上限。旧界面的过半提示不再代表服务端规则。

通过 ArenaPackets.Request 的 action 传 create、join、roomLeave、roomWatch、ready、unready、vote。join 和 roomWatch 的 slot 是房间号，vote 的 slot 是地图号。旧 voteStart 继续读取 value 中的地图号。管理权限以服务端为准。测试命令的简短反馈和 UI 文案均留待 SCSowo 定稿。

## 验证

StartVoteTest 验证非参赛者拒绝、改票、超时、单图、取消准备与房间状态隔离。RoomInstanceGameTest 在独立 Forge 测试世界验证同图双副本、旧区域清理、四名模拟参赛者并行开赛、观战进出、终止一场后另一场保持进行以及背包恢复。模拟客户端仅模拟维度切换，不覆盖真人连接、区块同步及 TaCZ 枪械画面。
