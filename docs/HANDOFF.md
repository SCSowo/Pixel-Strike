# Pixel Strike WIP 交接说明

> 分支 `codex/observer-loadouts`，提交 `8ecbb76`。
> **不是正式版本**：没有改 `mod_version`，没有打 tag，main 仍是 1.1.0。

## 接手方式

```bash
git clone -b codex/observer-loadouts https://github.com/SCSowo/Pixel-Strike.git
```

需要写权限时，由仓库所有者把开发者加为 collaborator，或 fork 后走 PR。
按 [AGENTS.md](../AGENTS.md)：从最新 main 建分支、不直接推 main、PR 写明验证与遗留风险。

## 构建环境

- Minecraft 1.20.1 · Forge 47.4.16 · JDK 17 · Gradle 8.8（wrapper 自带）
- 依赖：TaCZ 1.1.8（源码里用反射做可选集成，缺依赖会跳过对应商品）
- `./gradlew build` 构建；`./gradlew runClient` / `runServer` 本地跑
- 先用 `./gradlew compileJava` 确认改动可编译

## 本分支已完成

- 出战配枪（F6 房间界面入口 + PersonalScreen）与商店扩枪（26 把默认包枪 + `pixelstrike/guns/*.json` 数据包枪，缺枪包自动跳过）
- 战绩回顾（MatchArchive + PersonalScreen.records，最多 12 场）
- 队友高亮（AllyMixin，只让同队存活队友发光）
- 地面枪械 3D 渲染（GroundGunMixin）与爆炸冲击波推动（RoundLoot.impulse）
- 观战 HUD 重做（WatchView：玩家名、血量条、武器名、物品图标）
- 结算期禁止捡枪/换枪（RoundDemo.canTakeLoot、RoundLoot.touch）

## 尚未完成（交给下一位）

1. **双架**：未实现。需要改玩家碰撞/推挤、站头稳定、联机同步，风险高。
2. **下包后包图标错误**：现象待定位，可能位置：`ObjectiveDisplay` 五面数字、`TeamRadar` 炸弹点、红石块模型。
3. **枪械受后续道具影响**：目前只有爆炸冲击波推动地面枪；闪光/烟雾/燃烧瓶没有对地面枪的交互。
4. **观战 UI 的进一步反馈**（图 1）：图片未提供，待补充。
5. **战绩回顾的参考界面**（图 2）：图片未提供，当前实现见 `PersonalScreen`。
6. **对局详情清晰度**：还没改，待确认参考布局。

## 约束

- 协议号见 [NETWORK.md](NETWORK.md)（当前 15），双端必须同步更新。
- 玩家可见文案由 SCSowo 定稿；不要随意改 lang。
- 不提交 `build/`、`deploy-backups/`、个人配置、存档、玩家记录。
- 文档入口：[ARCHITECTURE.md](ARCHITECTURE.md)、[ROUND.md](ROUND.md)、[C4.md](../C4.md)、[UI.md](UI.md)。

## 已知问题 / 验证点

见 [KNOWN_ISSUES.md](KNOWN_ISSUES.md)。改动后至少跑 `./gradlew compileJava`，条件允许时再跑 `tests` 下的独立回归测试。
