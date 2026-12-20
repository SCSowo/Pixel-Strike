# 一起开发 Pixel Strike

使用自己的 GitHub 账号和开发环境。协作者接受邀请后运行以下命令，外部贡献者先 Fork，再克隆自己的副本。

```sh
git clone https://github.com/SCSowo/Pixel-Strike.git
cd Pixel-Strike
git switch -c codex/42-radar
```

在 Codex 打开仓库根目录，告诉它「先读 AGENTS.md 和 CONTRIBUTING.md，按 Issue #42 的验收条件工作」。将示例编号和分支名换成实际任务。后续任务先切回 main 并执行 `git pull --ff-only`，再建新分支。

## 开发与交接

1. 在 [Issues](https://github.com/SCSowo/Pixel-Strike/issues) 写明复现步骤、预期、负责人与涉及模块。共同修改 RoundDemo 或网络包时，先在评论中约定字段、调用方和合并顺序。
2. 使用 JDK 17 和仓库的 Gradle Wrapper。Windows PowerShell 运行 `.\gradlew.bat build regressionTest`，其他平台运行 `./gradlew build regressionTest`。首次构建需要下载 Forge 依赖。产物在 build/libs，双端使用同一份 jar，在独立测试世界验证。
3. 仅暂存任务文件。提交后运行 `git push -u origin HEAD`，向 main 开草稿 PR，填写 Closes #编号。需要另一方配合时在 PR 写清接口、示例和阻塞项，让对方的 Codex 读取该 PR。
4. 准备好后请求对方审查，修订推到原分支。合并前同步 main 并处理冲突。默认要求一人批准和 Forge 检查通过。作者不能自审。由维护者协调合并及版本号，发布标签为 v 加正式版本。

## 模块导航

[架构](docs/ARCHITECTURE.md) · [玩法](docs/GAMEPLAY.md) · [联机](docs/NETWORK.md) · [人机](docs/AI.md) · [界面](docs/UI.md) · [待验证项](docs/KNOWN_ISSUES.md) · [方向](docs/ROADMAP.md) · [变更](CHANGELOG.md)
