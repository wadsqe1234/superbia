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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
 * 匹配规则：pattern 四周的空行、空列只用于展示排版，匹配时忽略；
 * 其余材料围成的形状（宽高 ≤ 9）在 9x9 网格内任意平移都能匹配，形状之外及内部留空的位置必须为空。
 */
public class PrideCraftingTableRecipe implements Recipe<PrideCraftingTableRecipeInput> {
    public static final int GRID = 9;

    /** 展示用 pattern（保留 JSON 原始留白），每行一个字符串，空格 = 空槽。 */
    private final List<String> pattern;
    /** 参与匹配的形状：去掉 pattern 四周全空的行与列，内部空格保留。 */
    private final List<String> matchPattern;
    /** 字符 → 材料。 */
    private final Map<String, Ingredient> key;
    private final ItemStack result;
    /** 字符 → 显式返还物；未列出的消耗型原料沿用原版自身返还物。 */
    private final Map<String, ItemStack> remainders;
    /** 字符 → 消耗的耐久值；该原料不消耗，只损伤并保留在原格。 */
    private final Map<String, Integer> durabilityCosts;

    private final int matchWidth;
    private final int matchHeight;

    public PrideCraftingTableRecipe(List<String> pattern, Map<String, Ingredient> key, ItemStack result) {
        this(pattern, key, result, Map.of(), Map.of());
    }

    public PrideCraftingTableRecipe(List<String> pattern, Map<String, Ingredient> key, ItemStack result,
                                    Map<String, ItemStack> remainders,
                                    Map<String, Integer> durabilityCosts) {
        this.pattern = List.copyOf(pattern);
        this.key = Map.copyOf(key);
        this.result = result.copy();
        this.remainders = validateRemainders(this.pattern, this.key, remainders);
        this.durabilityCosts = validateDurabilityCosts(this.pattern, this.key, durabilityCosts, this.remainders);
        this.matchPattern = PridePattern.trimBlankBorder(this.pattern);
        this.matchHeight = matchPattern.size();
        this.matchWidth = matchPattern.stream().mapToInt(String::length).max().orElse(0);
    }

    /** 读 JSON 与网络同步都用它。 */
    public static final MapCodec<PrideCraftingTableRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Codec.STRING.listOf().fieldOf("pattern").forGetter(r -> r.pattern),
            Codec.unboundedMap(Codec.STRING, Ingredient.CODEC_NONEMPTY).fieldOf("key").forGetter(r -> r.key),
            ItemStack.CODEC.fieldOf("result").forGetter(r -> r.result),
            Codec.unboundedMap(Codec.STRING, ItemStack.CODEC)
                    .optionalFieldOf("remainders", Map.of()).forGetter(r -> r.remainders),
            Codec.unboundedMap(Codec.STRING, Codec.intRange(1, Integer.MAX_VALUE))
                    .optionalFieldOf("durability_cost", Map.of()).forGetter(r -> r.durabilityCosts)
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


    // ── 匹配 ────────────────────────────────────────────────────────────────

    private record Match(int ox, int oy) {}

    @Override
    public boolean matches(PrideCraftingTableRecipeInput input, Level level) {
        return findMatch(input).isPresent();
    }

    private Optional<Match> findMatch(PrideCraftingTableRecipeInput input) {
        if (matchWidth == 0 || matchHeight == 0 || matchWidth > GRID || matchHeight > GRID) {
            return Optional.empty();
        }
        for (int oy = 0; oy + matchHeight <= GRID; oy++) {
            for (int ox = 0; ox + matchWidth <= GRID; ox++) {
                if (matchesAt(input, ox, oy)) {
                    return Optional.of(new Match(ox, oy));
                }
            }
        }
        return Optional.empty();
    }

    private boolean matchesAt(PrideCraftingTableRecipeInput input, int ox, int oy) {
        for (int y = 0; y < GRID; y++) {
            for (int x = 0; x < GRID; x++) {
                ItemStack stack = input.getItem(x + y * GRID);
                boolean inRegion = x >= ox && x < ox + matchWidth && y >= oy && y < oy + matchHeight;
                if (!inRegion) {
                    if (!stack.isEmpty()) {
                        return false; // 矩形之外必须空
                    }
                    continue;
                }
                char c = matchPattern.get(y - oy).charAt(x - ox);
                if (c == ' ') {
                    if (!stack.isEmpty()) {
                        return false;
                    }
                    continue;
                }
                String keyChar = String.valueOf(c);
                Ingredient ing = key.get(keyChar);
                if (ing == null || !ing.test(stack)) {
                    return false;
                }
                Integer cost = durabilityCosts.get(keyChar);
                if (cost != null && !acceptsDurabilityCost(stack, cost)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Builds the per-slot consumption/damage plan for the current matched position. */
    public Optional<PrideCraftingPlan> plan(PrideCraftingTableRecipeInput input) {
        Optional<Match> found = findMatch(input);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Match match = found.get();
        List<PrideCraftingPlan.SlotUse> uses = new ArrayList<>();
        for (int y = 0; y < matchHeight; y++) {
            String row = matchPattern.get(y);
            for (int x = 0; x < matchWidth; x++) {
                char c = row.charAt(x);
                if (c == ' ') {
                    continue;
                }
                int slot = (match.ox() + x) + (match.oy() + y) * GRID;
                uses.add(useFor(slot, input.getItem(slot), String.valueOf(c)));
            }
        }
        return Optional.of(new PrideCraftingPlan(result, uses));
    }

    private PrideCraftingPlan.SlotUse useFor(int slot, ItemStack stack, String keyChar) {
        Integer cost = durabilityCosts.get(keyChar);
        if (cost != null) {
            return PrideCraftingPlan.SlotUse.durability(slot, cost);
        }
        ItemStack remainder = remainders.get(keyChar);
        if (remainder == null) {
            remainder = stack.hasCraftingRemainingItem()
                    ? stack.getCraftingRemainingItem().copy() : ItemStack.EMPTY;
        }
        return PrideCraftingPlan.SlotUse.consumed(slot, remainder);
    }

    /** A durability-costed input must be damageable and still have at least one usable point left. */
    static boolean acceptsDurabilityCost(ItemStack stack, int cost) {
        return cost > 0 && stack.isDamageableItem()
                && stack.getDamageValue() < stack.getMaxDamage();
    }

    private static Map<String, ItemStack> validateRemainders(List<String> pattern, Map<String, Ingredient> key,
                                                             Map<String, ItemStack> remainders) {
        if (remainders == null || remainders.isEmpty()) {
            return Map.of();
        }
        Map<String, ItemStack> copy = new HashMap<>();
        for (Map.Entry<String, ItemStack> entry : remainders.entrySet()) {
            String keyChar = entry.getKey();
            if (keyChar == null || keyChar.length() != 1 || !key.containsKey(keyChar)
                    || !patternUses(pattern, keyChar.charAt(0))) {
                throw new IllegalArgumentException("remainders key must be a single pattern key character: " + keyChar);
            }
            ItemStack remainder = entry.getValue();
            if (remainder == null || remainder.isEmpty() || remainder.getCount() <= 0) {
                throw new IllegalArgumentException("remainder for '" + keyChar + "' must be a non-empty item stack");
            }
            copy.put(keyChar, remainder.copy());
        }
        return Map.copyOf(copy);
    }

    private static Map<String, Integer> validateDurabilityCosts(List<String> pattern, Map<String, Ingredient> key,
                                                                Map<String, Integer> costs,
                                                                Map<String, ItemStack> remainders) {
        if (costs == null || costs.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> copy = new HashMap<>();
        for (Map.Entry<String, Integer> entry : costs.entrySet()) {
            String keyChar = entry.getKey();
            Integer cost = entry.getValue();
            if (keyChar == null || keyChar.length() != 1 || !key.containsKey(keyChar)
                    || !patternUses(pattern, keyChar.charAt(0))) {
                throw new IllegalArgumentException("durability_cost key must be a single pattern key character: " + keyChar);
            }
            if (cost == null || cost <= 0) {
                throw new IllegalArgumentException("durability_cost for '" + keyChar + "' must be positive");
            }
            if (remainders.containsKey(keyChar)) {
                throw new IllegalArgumentException("input '" + keyChar + "' cannot both return a remainder and cost durability");
            }
            copy.put(keyChar, cost);
        }
        return Map.copyOf(copy);
    }

    private static boolean patternUses(List<String> pattern, char c) {
        for (String row : pattern) {
            if (row.indexOf(c) >= 0) {
                return true;
            }
        }
        return false;
    }

    // ── Recipe 接口 ─────────────────────────────────────────────────────────

    @Override
    public ItemStack assemble(PrideCraftingTableRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(PrideCraftingTableRecipeInput input) {
        return plan(input)
                .map(craftPlan -> craftPlan.remainingItems(input))
                .orElseGet(() -> NonNullList.withSize(input.size(), ItemStack.EMPTY));
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return matchWidth > 0 && matchHeight > 0 && w >= matchWidth && h >= matchHeight;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result.copy();
    }

    /** 展示用图案行（保留设计时的留白布局）。 */
    public List<String> pattern() {
        return pattern;
    }

    /**
     * Display-only 9x9 preview rows: the trimmed material footprint centred in the grid. JEI uses
     * this instead of the raw {@link #pattern()} padding; matching still uses the trimmed shape
     * with free translation and is unaffected.
     */
    public List<String> centeredPattern() {
        return PridePattern.centerInGrid(matchPattern, GRID);
    }

    /** 字符 → 材料。 */
    public Map<String, Ingredient> keyMap() {
        return key;
    }

    /** Durability cost for a pattern key, or 0 when it is consumed normally. */
    public int durabilityCost(char keyChar) {
        return durabilityCosts.getOrDefault(String.valueOf(keyChar), 0);
    }

    /** Explicit remainder for a pattern key; empty when the recipe uses automatic vanilla remainders. */
    public ItemStack explicitRemainder(char keyChar) {
        ItemStack remainder = remainders.get(String.valueOf(keyChar));
        return remainder == null ? ItemStack.EMPTY : remainder.copy();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        for (String row : matchPattern) {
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
        return "PrideCraftingTableRecipe[" + matchWidth + "x" + matchHeight + " -> " + result + "]";
    }

    /** 供 GUI/调试：参与匹配的形状尺寸。 */
    public int[] footprint() {
        return new int[] {matchWidth, matchHeight};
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
