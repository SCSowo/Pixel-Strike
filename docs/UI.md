# 界面约定

F6 房间看 ArenaScreen，购买看 ShopScreen，TAB 排版看 BoardLayout 和 MatchView，雷达看 RadarView。保持全图和局部雷达共用左上角位置，避免额外提示遮挡准星。保留既有血条样式。

检查低分辨率、不同 GUI 缩放、长名称和旁观视角。核对准备期上回合报告、下包动画仅触发一次，以及开启和关闭光影时的可读性。

观战卡由 `WatchView` 显示头像、当前武器和生命值。`UtilityView` 在世界渲染时绘制投掷物和烟雾，`FogVolume` 按主视轴从远到近绘制 33 层，保留场景深度测试。验证时检查烟内视角、斜角穿烟和多团重叠。

F6 战绩回顾使用 `PersonalScreen` 和 `ReviewStats`。新记录由 `MatchArchive` 在每回合评完 MVP 后保存累计值，点选底部回合图标时按相邻两次累计值计算当回合数据。第 13 回合起，比分和队伍按换边后的阵营展示。旧记录缺少 `history` 时隐藏逐回合选择，缺少 `half` 时仅显示全场。
