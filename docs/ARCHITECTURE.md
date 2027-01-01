# 从哪里读代码

[多房间、准备与房主开赛、实例维度与测试命令](ROOMS.md)

入口位于 `src/main/java/io/github/scsowo/pixelstrike`。PixelStrike 注册 Forge 事件和网络通道。先定位服务端状态，再跟踪发包和客户端渲染。

|任务|服务端 demo|客户端 client|
|---|---|---|
|房间和回合|Rooms、RoomFlow、RoomMode、DefusalMode、Arena、SpawnPoints、RoundDemo、RoundClock|MenuPage、ArenaScreen、ManagementScreen、MapScreen、ZoneMap、ZonePreview、SpawnPanel、SpawnMarkers、RoundBanner|
|比赛移动与跳跃|MatchMovement、MovementGuard、TeamStack|ClientMovement、MovementRules、LocalMovementMixin、TravelMixin|
|战术雷达与选图预览|TeamRadar、RadarPreviews、RadarChunk、RadarFloor（两端共用）|RadarView、RadarWindow、MapRadar|
|安放与拆除|DemoC4、Defuse、HoldClock|DefusePanel、ObjectiveView|
|爆炸和恢复|ExplosionEngine、GlassRound|ClientFx、GlassFx|
|经济与物品|Shop、Wallet、RoundLoot、GunCatalog、MatchSupply|ShopScreen、PersonalScreen、GunAdminScreen、GunAdminList、GunEditor|
|匕首配置与近战|KnifeCatalog、KnifeLoadout、KnifeCombat、KnifeRules、RoundLoot|PersonalScreen、WeaponIcon|
|投掷物和辅助线|UtilityItem、ThrowPower、ThrowFlight、RoundUtility|ThrowInput、ThrowGuide、UtilityView|
|观战和战绩|WatchRules、MatchStats、DamageReport|WatchView、MatchView|

新规则尽量提取为可独立验证的 Java 类。tests 下以 Test.java 结尾的独立入口由 regressionTest 收集，依赖外部场景的测试需另行安排。
