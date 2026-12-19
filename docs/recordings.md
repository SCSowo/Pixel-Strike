# Pixel Strike 真人行为记录 v1

每个玩家自行输入 /psrecord 查看说明，用 /psrecord on 开启，用 /psrecord off 停止。无需 OP。开关保存在本世界的玩家数据中。关闭后保留历史记录，重新开启会分配新编号。没有开启记录的参赛者时不会创建文件。

文件保存在服务端存档内的 pixelstrike/records 目录，每场使用随机文件名，以 gzip 压缩 JSON Lines。仅限本地分析和人机训练。编号仅在本场有效，不写入玩家名、账号 UUID、聊天、屏幕或原始输入。轨迹及对局时间仍有可能与其他日志关联，请限制文件访问。无自动清理，服主可在比赛结束并完成写入后删除不需要的文件。

## 读取和校验

在项目根目录运行 python -X utf8 balance/recordings.py 即可汇总本服记录，也可以在末尾指定文件或目录。最后一行应为 end 且 skipped 为 0。异常中断、写入失败或队列溢出时，排除不完整记录。系统不会自动上传或训练。

## 数据约定

- header 包含 version、地图槽 slot、单测标志 solo。地图改造后应分批存放。
- frame 每服务端 tick 一条。按文件、player 和 round 分组，tick 是相对本场开始的游戏刻。READY 为准备阶段，LIVE 为正式阶段，PLANTED 为下包后。left 是阶段剩余 tick，比分按当前阵营记录。暂停、死亡后、观战、回合结算均不采样。
- pos 依次为 X、Y、Z。yaw 和 pitch 单位为度，水平转角以最短角差求值。位移使用相邻帧位置差。不要跨回合、阶段、暂停缺帧或传送计算速度。服务端每秒名义 20 tick，卡顿时不等于实际时间。
- ground、sprint、sneak、hp、cash、armor、helmet 记录移动及经济状态。slot 在帧内指快捷栏的 1 至 9。item 为手持物品或枪械标识。ammo 包含膛内弹，reserve 为备弹。c4、planting、defusing 为目标状态。
- seen 列出视锥与遮挡检测通过的已参与记录玩家及人机。relative 为相对脚部坐标，id 为场内编号，ally 和 bot 区分阵营及人机。未开启记录的真人不出现在列表中，空列表不代表没有其他人。此字段不代表眼动、真实屏幕画面或玩家注意力。
- jump、fire、buy、pickup、drop、hurt、death、planted、defused 为事件。fire 对应 TaCZ 服务端开火事件，drop 对应主动丢弃。hurt 单位为游戏生命值。result 记录回合结果。中途停止比赛可能没有最后一条 result。
