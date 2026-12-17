# 双开测试脚本

DSH 面板的「运行」按钮**同一项目只允许一个实例**，Gradle 也有项目级构建锁，
所以第二个客户端必须绕开 Gradle 直接起 java。这些脚本就是干这个的。

## 用法

1. 先在项目根目录构建一次（保证 `build/classes` 是新代码）：
   ```
   gradlew.bat build
   ```
2. 客户端 A（用户名 `Dev`，游戏目录 `run-dev`）：
   ```
   tools\start-client-a.bat
   ```
3. 客户端 B（用户名 `Dev2`，游戏目录 `run-dev2`）：
   ```
   tools\start-client-b.bat
   ```
   或一次开两个窗口：`tools\start-dual.bat`
4. 局域网联机：A 里进入存档 → `对局域网开放` → 记下端口；
   B 里 `多人游戏` → `直接连接` → `localhost:<端口>`。

脚本用 `Start-Process` 启动，**bat 窗口会立即关闭是正常的**，游戏窗口随后出现。
日志在 `run-dev/logs/latest.log` 与 `run-dev2/logs/latest.log`。

## 手搓启动必须注意的两点（都踩过）

Gradle 的 run 任务帮我们做了两件手工启动容易漏掉的事：

1. **`-cp` 运行时 classpath**
   `build/moddev/<run>LegacyClasspath.txt` 里**只有资源包和依赖 jar**，既没有 Minecraft 类，
   也没有项目输出。FML 的 `DevEnvUtils#findFileSystemRootOfFileOnClasspath` 会在这条 classpath 上
   找 `net/minecraft/server/MinecraftServer.class`，缺了就报
   `Failed to find ... on the classpath`。所以脚本额外拼上
   `build/moddev/artifacts/neoforge-<ver>.jar`、项目输出，以及该文件的全部条目。
   拼接后约 17KB，超过批处理变量 8191 的上限，因此改用 java `@argfile`。

2. **类与资源必须在同一个 mod 根**
   `build/classes/java/main` 与 `build/resources/main` 若作为两个 classpath 条目，
   FML 会把**资源目录**识别成 mod 根，Mixin 随后找不到 `com.superbia.mixin.*`，
   报 `InvalidMixinException: The specified mixin ... was not found`。
   脚本每次启动前把两者合并到 `build/devmod-<run>/`（每个客户端各自一份，例如
   `build/devmod-client`、`build/devmod-client2`），再用它当唯一的 mod 根。
   分开目录是为了双开：B 启动时重建自己的目录不会删掉 A 正在加载的类。

另外：`.bat` **只能写 ASCII 且必须是 CRLF 换行**，cmd 按系统 OEM 代码页解析批处理，
中文注释或 LF-only 会把命令行拆断。

## 参数来源

`build/moddev/` 下由 moddev 插件生成：

| 文件 | 内容 |
|---|---|
| `<run>RunVmArgs.txt` | JVM 参数（`-p` 模块路径、`--add-opens`、`-DlegacyClassPath.file` 等） |
| `<run>RunProgramArgs.txt` | 主类 + NeoForge 程序参数（用户名由脚本自己追加） |
| `<run>LegacyClasspath.txt` | 资源包 + 依赖 jar 清单（新行分隔） |

改了 `build.gradle` 的运行配置后，先用 Gradle 跑一次对应 run 任务重新生成。

## 环境相关

- 脚本里 java 写死为 `C:\SD\DSH\.tools\jdk21\jdk-21.0.13.1+2\bin\java.exe`（本机工具链 JDK），换机器要改。
- 外部模组放 `run-dev/mods`，`gradlew.bat syncTestMods` 可同步到 `run/mods` 与 `run-dev2/mods`。
- 想改成自动连专用服（`runServer`，25565），给 `run-dev-client.ps1` 传 `-QuickPlay localhost:25565`。


## 故障排查：start-client-b.bat 报 missing build\moddev\client2RunVmArgs.txt

`build\moddev\` 下的 `<run>RunVmArgs.txt` / `<run>RunProgramArgs.txt` / `<run>LegacyClasspath.txt`
只在 Gradle 运行 `prepare<Run>Run` 或对应的 `run<Run>` 任务时生成；运行过 `gradlew clean` 或清空了
`build/` 后这些文件会消失，此时 bat 会因为找不到 `client2RunVmArgs.txt` 直接退出。

现在脚本会自动检测缺失并代为执行对应的 `prepare` 任务（需要 `gradlew.bat` 可用；
如果此时有另一个 Gradle 任务在跑，会等锁释放）。也可以手动执行：

```
gradlew.bat prepareClient2Run     # 重新生成 client2 的三个文件
gradlew.bat prepareClientRun      # 若 client 也缺，一并补上
```

注意：**不要**在客户端 A 通过 Gradle `runClient` 正在运行时再执行 `gradlew` 生成任务——
Gradle 的项目锁会让它排队；可以等 A 启动完成后再补，或直接用上面两个 prepare 任务生成好。
