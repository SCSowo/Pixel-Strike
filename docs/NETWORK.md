# 联机约定

PixelStrikeNetwork 的 main 通道当前要求两端协议 15。ObjectivePackets 负责目标交互，MatchBoard 同步战绩，ArenaPackets 处理房间、购买、雷达、音乐与观战。新增消息前搜索所有 registerMessage，避免 ID 冲突。

服务端根据实际发送者校验权限、阵营、时机和金额。雷达数据在服务端按接收者过滤。新增 NBT 字段定义缺省行为。修改二进制布局时同步编解码，评估协议号和 SemVer，并在 PR 列明旧客户端行为。
