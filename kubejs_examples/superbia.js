// Superbia × KubeJS 示例脚本
// 放到整合包的 kubejs/server_scripts/superbia.js 即可生效（需要安装 KubeJS）。
//
// 原理：KubeJS 的 `event.custom(JsonObject)` 把任意 JSON 写成一个配方，
// 只要 `type` 指向已注册的配方序列化器（本模组的 superbia:pride_crafting_table），
// 就会由我们的 PrideForgeRecipe 解析。字段与 data/superbia/recipe/*.json 完全一致：
//   pattern : 字符串数组，每行一个字符串，空格表示该格必须为空
//   key     : 字符 → 材料（支持 {"item": "..."} / {"tag": "..."} 等原版 Ingredient 写法）
//   result  : {"id": "...", "count": n}
// 匹配规则是"允许平移"：pattern 定义的小矩形在 9×9 网格里放到哪儿都能匹配，
// 但矩形之外的所有格子必须为空。

ServerEvents.recipes(event => {
    // ① 新增配方：3×3 摆放，任意位置都能合成
    event.custom({
        type: 'superbia:pride_crafting_table',
        pattern: [
            ' N ',
            'NDN',
            ' N '
        ],
        key: {
            N: { item: 'minecraft:netherite_ingot' },
            D: { item: 'minecraft:diamond_block' }
        },
        result: { id: 'superbia:superbia_ingot', count: 1 }
    }).id('superbia:kubejs_example_ingot')

    // ② 大网格配方：5×5 的"十字"占用，展示可以超过 3×3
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
            G: { item: 'minecraft:gold_block' },
            E: { item: 'minecraft:emerald_block' }
        },
        result: { id: 'superbia:superbia_sword', count: 1 }
    }).id('superbia:kubejs_example_sword')

    // ③ 用标签（tag）当材料，方便整合包统一替换
    event.custom({
        type: 'superbia:pride_crafting_table',
        pattern: [
            'TTT',
            'TST',
            'TTT'
        ],
        key: {
            T: { tag: 'c:ingots/iron' },
            S: { item: 'superbia:superbia_ingot' }
        },
        result: { id: 'superbia:superbia_helmet', count: 1 }
    }).id('superbia:kubejs_example_helmet_tag')

    // ④ 删除我们自带的配方（按配方 id）
    // event.remove({ id: 'superbia:superbia_ingot' })  // 示例默认不执行；复制后如需删除请取消注释

    // ⑤ 删除某个产物在本台子上的所有配方
    // event.remove({ output: 'superbia:superbia_sword', type: 'superbia:pride_crafting_table' })
})
