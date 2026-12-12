package com.superbia.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import com.superbia.ModRecipes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 9x9 合成台的配方：有向（shaped）+ **允许子区域平移**。
 *
 * JSON 形态（data/superbia/recipe/ 下任意 .json）：
 * <pre>
 * {
 *   "type": "superbia:pride_crafting_table",
 *   "pattern": [" N ", "NDN", " N "],
 *   "key": { "N": { "item": "minecraft:netherite_ingot" },
 *            "D": { "item": "minecraft:diamond_block" } },
 *   "result": { "id": "superbia:superbia_ingot", "count": 1 }
 * }
 * </pre>
 *
 * 匹配规则：pattern 定义一个小矩形（宽高 ≤ 9），在 9x9 网格内**任意偏移**都能匹配；
 * 同时要求矩形**之外的所有格子为空**（否则玩家可以夹带用不上的材料）。
 */
public class PrideCraftingTableRecipe implements Recipe<PrideCraftingTableRecipeInput> {
    public static final int GRID = 9;

    /** pattern 每行一个字符串，空格 = 该格必须为空。 */
    private final List<String> pattern;
    /** 字符 → 材料。 */
    private final Map<String, Ingredient> key;
    private final ItemStack result;
    /** 研发锁组（空字符串 = 无需研发）。 */
    private final String unlock;

    private final int width;
    private final int height;

    public PrideCraftingTableRecipe(List<String> pattern, Map<String, Ingredient> key, ItemStack result,
                            String unlock) {
        this.pattern = pattern;
        this.key = key;
        this.result = result;
        this.unlock = unlock == null ? "" : unlock;
        this.height = pattern.size();
        this.width = pattern.stream().mapToInt(String::length).max().orElse(0);
    }

    /** 读 JSON 与网络同步都用它。 */
    public static final MapCodec<PrideCraftingTableRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Codec.STRING.listOf().fieldOf("pattern").forGetter(r -> r.pattern),
            Codec.unboundedMap(Codec.STRING, Ingredient.CODEC_NONEMPTY).fieldOf("key").forGetter(r -> r.key),
            ItemStack.CODEC.fieldOf("result").forGetter(r -> r.result),
            Codec.STRING.optionalFieldOf("unlock", "").forGetter(PrideCraftingTableRecipe::unlock)
    ).apply(inst, PrideCraftingTableRecipe::new));

    /**
     * 网络同步用的 stream codec。
     *
     * 逐字段手写 StreamCodec 对 9x9 + Map&lt;String, Ingredient&gt; 来说又长又容易漏，
     * 而且它只在玩家进服时跑一次；这里直接借 JSON 桥接（CODEC 编码 → utf 字符串），
     * 保证「客户端解出来的配方」与「服务端读到的」永远一致。
     *
     * 注意：用匿名类而不是 {@code StreamCodec.of(...)}，因为后者有两个函数式接口重载
     * （StreamEncoder / StreamMemberEncoder），参数顺序不同，lambda 会被推到歧义。
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, PrideCraftingTableRecipe> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public PrideCraftingTableRecipe decode(RegistryFriendlyByteBuf buf) {
                    JsonElement json = JsonParser.parseString(buf.readUtf());
                    // Codec#decode 返回 DataResult<Pair<T, JsonElement>>，取 first 才是配方本体
                    return CODEC.codec().decode(JsonOps.INSTANCE, json).getOrThrow().getFirst();
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, PrideCraftingTableRecipe recipe) {
                    JsonElement json = CODEC.codec().encodeStart(JsonOps.INSTANCE, recipe).getOrThrow();
                    buf.writeUtf(json.toString());
                }
            };

    /** 研发锁组（空字符串 = 无需研发）。 */
    public String unlock() {
        return unlock;
    }

    // ── 匹配 ────────────────────────────────────────────────────────────────

    @Override
    public boolean matches(PrideCraftingTableRecipeInput input, Level level) {
        if (width == 0 || height == 0 || width > GRID || height > GRID) {
            return false;
        }
        for (int oy = 0; oy + height <= GRID; oy++) {
            for (int ox = 0; ox + width <= GRID; ox++) {
                if (matchesAt(input, ox, oy)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean matchesAt(PrideCraftingTableRecipeInput input, int ox, int oy) {
        for (int y = 0; y < GRID; y++) {
            for (int x = 0; x < GRID; x++) {
                ItemStack stack = input.getItem(x + y * GRID);
                boolean inRegion = x >= ox && x < ox + width && y >= oy && y < oy + height;
                if (!inRegion) {
                    if (!stack.isEmpty()) {
                        return false; // 矩形之外必须空
                    }
                    continue;
                }
                char c = pattern.get(y - oy).charAt(x - ox);
                if (c == ' ') {
                    if (!stack.isEmpty()) {
                        return false;
                    }
                    continue;
                }
                Ingredient ing = key.get(String.valueOf(c));
                if (ing == null || !ing.test(stack)) {
                    return false;
                }
            }
        }
        return true;
    }

    // ── Recipe 接口 ─────────────────────────────────────────────────────────

    @Override
    public ItemStack assemble(PrideCraftingTableRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return w >= width && h >= height;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result.copy();
    }

    /** 图案行（每行 9 字符，空格代表空槽）。 */
    public List<String> pattern() {
        return pattern;
    }

    /** 字符 → 材料。 */
    public Map<String, Ingredient> keyMap() {
        return key;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        for (String row : pattern) {
            for (char c : row.toCharArray()) {
                if (c != ' ') {
                    Ingredient ing = key.get(String.valueOf(c));
                    if (ing != null) {
                        list.add(ing);
                    }
                }
            }
        }
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.PRIDE_CRAFTING_TABLE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.PRIDE_CRAFTING_TABLE_TYPE.get();
    }

    /** 调试用：见 /ih 之外的自检，也可在日志里打印。 */
    @Override
    public String toString() {
        return "PrideCraftingTableRecipe[" + width + "x" + height + " -> " + result + "]";
    }

    /** 供 GUI/调试：配方占用的矩形尺寸。 */
    public int[] footprint() {
        return new int[] {width, height};
    }

    /** 供数据生成/自检：把 pattern 展开成行列表的副本。 */
    public List<String> patternRows() {
        return new ArrayList<>(pattern);
    }

    /** 供 JEI 等外部展示：取某个字符对应的材料；未定义返回 null。 */
    public Ingredient ingredientFor(char key) {
        return this.key.get(String.valueOf(key));
    }

    /** 供 JEI 等外部展示：结果物品（副本）。 */
    public ItemStack resultStack() {
        return result.copy();
    }
}
