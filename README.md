# Superbia — Minecraft 26.1.2 / NeoForge

分立的 26 线开发工程。当前是 P0/P1 空壳：Minecraft 26.1.2、NeoForge 26.1.2.130、Java 25、ModDevGradle 2.0.147、Gradle 9.2.1。业务源码、资源与测试尚未迁入；`mod_version=0.1.0` 是脚手架占位，不是 26 线发行决定。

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
- `src/main/resources/META-INF/neoforge.mods.toml` — 26.x 形态（无 modLoader/loaderVersion，license 必填）
- `build.gradle` — moddev 2.0.147 + Java 25 toolchain，无映射配置块（官方 MDK 现状）
