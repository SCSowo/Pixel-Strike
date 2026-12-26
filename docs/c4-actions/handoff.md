# C4 动作交接

[第一与第三视角演示](C4.mp4) · [预览源码及示例皮肤](../../tests/preview/c4/)

![有钳拆包的动作预览](pliers.png)

## 材质差异

独立预览使用示例皮肤和程序生成的红色纹理，未复刻游戏贴图。视频用于看动作和时序。预览中的红色边框来自 `Preview.java` 的 `tint == -2` 分支，不能用来验收游戏内材质。

已核对 Minecraft 1.20.1 的方块状态、物品模型和方块模型。原版 `minecraft:block/redstone_block` 继承 `minecraft:block/cube_all`，六面共用同一张 16×16 贴图。本机启用的四个文件资源包和 36 个模组归档未发现对应资源路径的覆盖。仓库不分发原版贴图。

游戏中完整包体通过 `Blocks.REDSTONE_BLOCK` 调用原版方块渲染器。拆开后的壳片由 `ActionMesh.shell` 计算 UV，`ObjectiveHands.Mesh` 从当前红石块模型取得图集中的粒子贴图，按壳片 UV 采样。原版 `cube_all` 的粒子和六个面共用 `#all`，资源重载后会重新取图。顶面和侧面的黑底倒计时已经移除，保留顶部计时和环境脉冲光。

## 接续检查

1. 优先用游戏客户端录制完整红石块、落地、开裂、取出引信和空壳的对照。检查开裂瞬间的纹理方向与亮度。若资源包单独指定了粒子或不同面的贴图，需进一步按面读取模型。
2. 用真人和 AI 分别测试 64 tick 安放、100 tick 有钳拆除、200 tick 徒手拆除。检查远距离、斜向站位和不同身形的手部对齐。第三人称手部按固定臂展摆放，地面方块按真实位置绘制，距离较远时可能有间隙。
3. 双客户端验证本人、队友、旁观跟随的动作和中断复原。带 TaCZ 实测按住开火、切槽、交换副手、松手后反打，以及光影兼容。AI 假拆目前沿用原有起手声和停顿，未单独制作假拆动作。
4. `ObjectiveAction` 读取服务端真实时钟，`ObjectiveLockMixin` 管理背包和切换限制。客户端入口为 `ObjectiveHands`、`ObjectiveDisplay`，动作曲线在 `ActionRig`。不要把独立预览的纹理分支移入游戏。

已通过构建、55 组回归和 14 项 Forge GameTest。独立测试服未加载 TaCZ，尚未完成客户端实机验收。

## 复现演示

在项目根目录使用 JDK 17、JOML 1.10.5 和 FFmpeg。PowerShell 中将环境变量 `JOML_JAR` 指向本地 JOML jar。示例皮肤仅用于演示，不会进入模组。

```powershell
$c = 'src/main/java/io/github/scsowo/pixelstrike/client'
$out = 'build/action-preview'
New-Item -ItemType Directory -Force $out | Out-Null
javac -encoding UTF-8 -cp $env:JOML_JAR -d $out "$c/ActionMesh.java" "$c/ActionRig.java" tests/preview/c4/Preview.java
java -cp "$env:JOML_JAR;$out" Preview tests/preview/c4/skin.png $out
java -cp "$env:JOML_JAR;$out" Preview tests/preview/c4/skin.png $out encode
```
