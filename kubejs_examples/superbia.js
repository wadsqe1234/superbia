// Superbia × KubeJS 目标线示例（Minecraft 26.1.2 / NeoForge 26.1.2.130 / KubeJS 8.0.9-beta）
// 复制到整合包的 kubejs/server_scripts/superbia.js。示例只使用目标线已注册的物品。
//
// 目标线配方 JSON 使用：
//   pattern : 字符串数组，最多 9 行×9 列；空格表示该格必须为空
//   key     : 字符 -> 目标 Ingredient 字符串。物品写 "namespace:id"，标签写 "#namespace:path"
//   result  : { id: "namespace:id", count: n }
// 旧 1.21.1 的 key: { item: "..." } / { tag: "..." } 对象写法不再是本模组目标线 schema。
//
// 整份示例已在开发 runtime 用 KubeJS ServerEvents.recipes + event.custom 实测：
// 脚本 0 errors/0 warnings，Added 3 / failed 0，RecipeManager 1555→1558，JEI 工坊页 25→28。
// 示例脚本不会自动安装；只有复制到 kubejs/server_scripts 后才会生效。

ServerEvents.recipes(event => {
    // ① 新增配方：3×3 摆放，任意位置可平移匹配；物品原料 + 标签原料 + 新产物格式。
    event.custom({
        type: 'superbia:pride_crafting_table',
        pattern: [
            ' A ',
            'ABA',
            ' A '
        ],
        key: {
            A: 'minecraft:gold_ingot',
            B: '#c:ingots/iron'
        },
        result: { id: 'superbia:superbia_nugget', count: 3 }
    }).id('superbia:kubejs_example_nugget')

    // ② 大网格：5×5 十字，展示工坊能处理超过原版 3×3 的图案。
    event.custom({
        type: 'superbia:pride_crafting_table',
        pattern: [
            '  G  ',
            '  G  ',
            'GGEGG',
            '  G  ',
            '  G  '
        ],
        key: {
            G: 'minecraft:gold_block',
            E: 'minecraft:emerald_block'
        },
        result: { id: 'superbia:superbia_ingot', count: 1 }
    }).id('superbia:kubejs_example_ingot')

    // ③ 标签作为材料；产物使用目标线已注册的傲慢头盔。
    event.custom({
        type: 'superbia:pride_crafting_table',
        pattern: [
            'TTT',
            'TST',
            'TTT'
        ],
        key: {
            T: '#c:ingots/iron',
            S: 'minecraft:diamond'
        },
        result: { id: 'superbia:superbia_helmet', count: 1 }
    }).id('superbia:kubejs_example_helmet_tag')

    // ④ 按配方 id 删除本模组自带配方（按需取消注释）。
    // event.remove({ id: 'superbia:superbia_ingot' })

    // ⑤ 按产物与配方类型删除（按需取消注释）。
    // event.remove({ output: 'superbia:superbia_nugget', type: 'superbia:pride_crafting_table' })
})
