# Superbia — Minecraft 26.1.2 / NeoForge

分立的 26 线开发工程。当前完成 P0–P2：Minecraft 26.1.2、NeoForge 26.1.2.130、Java 25、ModDevGradle 2.0.147、Gradle 9.2.1。已迁入纯 JDK 的存储核心、账本写入/搜索扩展点、配方图案裁剪和 10 个测试类（88 项）。玩法、注册、资源、客户端渲染等尚未迁移；`mod_version=0.1.0` 是脚手架占位，不是 26 线发行决定。

## Build

```sh
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```

产物位于 `build/libs/`。本机专用工具链、Gradle home、临时目录与 JDK ZipFS 兼容回退由 Windows wrapper 提供，详情见仓库外交接文档；其它机器可让 wrapper 使用正常的 `JAVA_HOME` / Gradle 配置。

## Notes

- 26 线不承诺读取 1.21.1 旧存档；启动期 ASM watchdog 首版暂不迁入，常规护甲防护与 Mixin/事件层继续迁移。
- JEI 与 KubeJS 仍属目标功能，需按 26.1.2 对应版本重新接入，禁止沿用 1.21.1 依赖。

## Layout

- `src/main/java/com/superbia/Superbia.java` — `@Mod` 主类 + mod bus / game bus 注册点
- `src/main/java/com/superbia/storage/core/` — 无 Minecraft 依赖的账本、规则、编解码与限额
- `src/test/java/` — 当前 10 个纯 JVM 测试类；构建不通过不等于玩法通过
- `src/main/resources/META-INF/neoforge.mods.toml` — 26.x 形态（无 modLoader/loaderVersion，license 必填）
- `build.gradle` — moddev 2.0.147 + Java 25 toolchain，无映射配置块（官方 MDK 现状）
