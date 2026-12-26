# C4 动作交接

[早期动作演示](C4.mp4) · [旧钳子草图](pliers.png) · [预览源码及示例皮肤](../../tests/preview/c4/)

这两份旧预览保留作对照。当前版本使用原版剪刀，从靠近操作者的右前角撬开完整盖板。分队实战中操作者始终使用第一人称，外部机位用于检查其他人看到的动作。

## 游戏客户端材质对照

![原版、安放完成、开裂与打开后的对照](client-comparison.png)

Minecraft 1.20.1 独立 Forge 客户端在标题界面用相同的投影、光照和视口，分别绘制原版方块、实际的 `ObjectiveDisplay.draw` 安放模型和两帧 `ActionRig.ground` 动作。1440×810、界面倍率 2 时前两栏中心区域逐像素比较，差异为 0。此结果只覆盖图示角度和默认资源，不覆盖世界光照、第三方光影或联机交互。

复测时仅向临时客户端构建添加 [RenderProbe.java](../../tests/preview/c4/forge/RenderProbe.java) 作为额外源码，使用独立工作目录，以 `-Dpixelstrike.captureC4=true` 启动。标题界面就绪后会输出 `compare.png` 和 `C4_PROBE closed block differences`，随后退出。常规模组不包含这个类。

## 材质差异

独立预览使用示例皮肤和程序生成的红色纹理，未复刻游戏贴图。视频用于看动作和时序。预览中的红色边框来自 `Preview.java` 的 `tint == -2` 分支，不能用来验收游戏内材质。

已核对 Minecraft 1.20.1 的方块状态、物品模型和方块模型。原版 `minecraft:block/redstone_block` 继承 `minecraft:block/cube_all`，六面共用同一张 16×16 贴图。本机启用的四个文件资源包和 36 个模组归档未发现对应资源路径的覆盖。仓库不分发原版贴图。

游戏中完整包体由原版方块渲染器绘制。开盖后 `ActionMesh.shell` 按 16×16 方块面切分上下部分的 UV，`ObjectiveHands.Mesh` 分别读取当前红石块模型六个方向的首个面贴图。没有对应面时回退到粒子贴图。每次绘制重新取图，支持资源重载。剪刀由物品渲染器绘制，不读取或修改玩家物品 NBT。

## 实现和检查

1. `ObjectiveAction` 读取服务端时钟。安放 64 tick，剪刀拆除 100 tick，徒手拆除 200 tick。徒手试撬两次后掀盖，剪刀一次撬开。AI 假拆只做起手，实拆从零计时。
2. TaCZ 会在处理趴下动作时清除 Forge 强制姿势。服务端在玩家姿势更新后维护蹲姿，客户端仅调整本 tick 的移动输入，不改按键状态。结束后由原版按手动潜行和剩余空间决定是否起身。
3. `ObjectiveHands` 负责第一人称双手和旁观模型，`ObjectiveDisplay` 负责地面包体，`ActionRig` 计算共用轨迹。手部目标按操作者与包体的相对位置计算，考虑朝向、玩家模型缩放与蹲姿偏移。远距离限制臂展，可能无法触及地面模型，交互判定保持原状。
4. `ObjectiveLockMixin` 管理背包和切换限制。回归测试覆盖工具与盖角、引信的接触和空壳位置。Forge GameTest 覆盖姿势、打断、保留手动潜行、切槽、换手、近战与 AI 假拆。

带 TaCZ 和 LR Tactical 的本地客户端已检查安放、剪刀与徒手拆除、松手复位和结算。后续联机检查可用两台客户端比对跟随视角、远距离斜向站位、网络延迟下的打断和恢复，再检查光影兼容。

## 复现演示

在项目根目录使用 JDK 17、JOML 1.10.5 和 FFmpeg。PowerShell 中将环境变量 `JOML_JAR` 指向本地 JOML jar。独立程序不加载游戏物品模型。可在启动 Java 时传入 `-Dpreview.shears=本地图片路径` 预览剪刀位置，省略时只看手部轨迹。示例皮肤仅用于演示，不会进入模组。

```powershell
$c = 'src/main/java/io/github/scsowo/pixelstrike/client'
$out = 'build/action-preview'
New-Item -ItemType Directory -Force $out | Out-Null
javac -encoding UTF-8 -cp $env:JOML_JAR -d $out "$c/ActionMesh.java" "$c/ActionRig.java" tests/preview/c4/Preview.java
java -cp "$env:JOML_JAR;$out" Preview tests/preview/c4/skin.png $out
java -cp "$env:JOML_JAR;$out" Preview tests/preview/c4/skin.png $out encode
```
