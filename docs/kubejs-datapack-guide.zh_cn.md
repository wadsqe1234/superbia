# 数据包与 KubeJS 指南（Superbia 26 线）

本指南只描述已迁移到 **Minecraft 26.1.2 / NeoForge 26.1.2.130 / Java 25** 的独立 `superbia-26.1.2` 工程。它不是旧 1.21.1 存档或旧脚本的直接兼容承诺。

## 1. 支持方式与边界

- Superbia 的核心 Java 代码不引用 KubeJS 类；KubeJS 是可选的开发/整合包脚本依赖，不装也能运行模组。
- JEI 同样可选；Superbia 最终 jar 不捆绑 JEI 或 KubeJS。
- 数据驱动内容通过服务端资源重载读取：配方、已迁机器规则、物品标签、图鉴 JSON 等。
- 代码注册的物品、方块、实体、自定义伤害类型、Menu/Screen 不能由脚本凭空补齐。旧线文档中尚未迁到目标的终端界面、炸弹、存储接口等也暂不承诺可用。

## 2. 目标版本格式

从目标产物 `version.json` 核对：Minecraft 26.1.2，`pack_version.data_major=101`、`data_minor=1`。数据包 `pack.mcmeta` 应按 26.1.2 的数据包格式声明；不要沿用旧 1.21.1 的 `pack_format=48`。

模型、物品定义、配方、标签和进度的目标 schema 可在本工程 `src/main/resources` 查看；资源回归测试会检查已迁数据不含旧对象型 Ingredient。

## 3. 傲慢工坊 9×9 配方

类型：`superbia:pride_crafting_table`。目标 codec 由 `pattern`、`key`、`result` 三字段组成：

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": [
    " A ",
    "ABA",
    " A "
  ],
  "key": {
    "A": "minecraft:gold_ingot",
    "B": "#c:ingots/iron"
  },
  "result": {
    "id": "superbia:superbia_nugget",
    "count": 3
  }
}
```

- `pattern`：最多 9 行，每行最多 9 字符；空格必须为空。非空形状可在 9×9 内平移匹配，形状之外必须为空。
- `key`：字符到 **目标 Ingredient 字符串** 的映射。物品是 `"namespace:id"`，标签是 `"#namespace:path"`。
- `result`：目标 `ItemStackTemplate` 格式 `{ "id": "...", "count": n }`。
- 旧 1.21.1 教程中的 `{ "item": "..." }` / `{ "tag": "..." }` 对象写法不用于本目标线示例；混合旧写法可能在配方解析时失败。

## 4. KubeJS 实测支持

开发 runtime 使用 KubeJS `26.1.2-8.0.9+neoforge` beta、Rhino `2101.2.8-build.91+Rhino-1.21` beta 与 `better-advanced-tooltips 2601.1.0-build.11`。开发依赖不进入 Superbia 发布 jar。

### 4.1 添加自定义工坊配方

把 [`kubejs_examples/superbia.js`](../kubejs_examples/superbia.js) 复制到实例的 `kubejs/server_scripts/`。核心写法：

```js
ServerEvents.recipes(event => {
    event.custom({
        type: 'superbia:pride_crafting_table',
        pattern: [' A ', 'ABA', ' A '],
        key: {
            A: 'minecraft:gold_ingot',
            B: '#c:ingots/iron'
        },
        result: { id: 'superbia:superbia_nugget', count: 3 }
    }).id('superbia:kubejs_example_nugget')
})
```

先以单条探针验证，再把**随库示例整份临时复制到开发实例**验证；两次脚本在验证后均已从 run 目录删除，不随模组自动加载。

单条探针日志：脚本 0 errors/0 warnings，`Added 1 ... 0 failed`，RecipeManager `Loaded 1556`（基线 1555），JEI 工坊 `registered pride_crafting_table=26`（原 25 + 新增 1）。

随库三条示例整份日志：

- `Loaded 2/2 KubeJS server scripts ... with 0 errors and 0 warnings`
- `Added 3 recipes, removed 0 recipes, modified 0 recipes, with 0 failed recipes`
- `RecipeManager Loaded 1558 recipes`（基线 1555 + 3）
- JEI `registered pride_crafting_table=28`（原 25 + 3）

因此目标线已实测：KubeJS 可以加入使用物品和标签原料的自定义序列化器配方；工坊定向同步会把新增配方发送到客户端，JEI 工坊真实页也全部收到。示例文件本身不会自动安装，需由整合包作者复制到 `kubejs/server_scripts/`。

### 4.2 删除与替换

- 按配方 id 删除在目标开发 runtime 验证过 `event.remove({ id: 'superbia:virtual_universe' })` 可移除自带配方且 failed 0。
- 旧线还验证过 `event.shaped` 加入带 `superbia:` 命名空间的原版类型配方。
- 示例注释给出按 `output` + `type` 删除的写法；目标线未对每种过滤组合逐项验收。
- 自动重载/替换后 GUI/JEI 刷新、移除客户端旧缓存等未完整实测。正式整合包建议改脚本后重启验证。

### 4.3 不能由本模组脚本改的部分

- KubeJS 通用能力可以增删原版/数据驱动配方、标签、语言等，但 Superbia 没有专属 KubeJS 插件 API。
- 机器速度、每份消耗与配置项来自服务端配置，不属于当前已迁 KubeJS 事件；旧线文档里的所有机器配置项也并非都已迁入目标。
- 未迁的傲慢之剑、高压锅、终端、存储服务、湮灭炸弹等没有可供目标脚本调用的已注册对象/界面，不能以示例脚本替代代码迁移。

## 5. 发布与排查

1. 玩家只需安装 Superbia；JEI、KubeJS 均不写入 jar 的依赖。
2. 若脚本无效，先看日志中 `KubeJS Server/Added ... failed recipes` 与 `KubeJS/server_scripts` 解析错误。
3. 旧示例中的对象型原料或未注册产物（例如尚未迁的 `superbia:superbia_sword`）应改写为目标字符串格式和已注册物品。
4. 数据包/KubeJS 属于额外扩展入口；它不是所有剩余玩法已完成迁移的证明。进度见仓库外交接文档与工程 README。
