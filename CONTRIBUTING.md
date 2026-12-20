# 一起开发 Pixel Strike

```sh
git clone https://github.com/SCSowo/Pixel-Strike.git
cd Pixel-Strike
git switch codex/observer-loadouts
```

改代码后：

```sh
git add -A
git commit -m "简述改动"
git push
```

如果对方已经推过，先 `git pull --rebase` 再提交。遇到冲突就保留双方改动，手动合并后提交。

需要合并到 main 时由 SCSowo 处理。版本号和发布也由 SCSowo 决定。

在 Codex 里打开仓库根目录，先让它读 `AGENTS.md` 和 `docs/` 下的模块文档。新增规则尽量写成可独立测试的 Java 类。

构建：JDK 17 + 仓库自带 Gradle Wrapper，Windows 用 `.\gradlew.bat build`，其他平台用 `./gradlew build`。
