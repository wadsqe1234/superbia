package com.superbia.research;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 单个玩家的研发进度（Attachment 数据）。
 *
 * <ul>
 *   <li>{@code started}：已手动开始研发的节点</li>
 *   <li>{@code stage}：每个节点当前所处阶段（0 开始）</li>
 *   <li>{@code counters}：节点 → 各阶段目标拍平后的计数数组</li>
 *   <li>{@code completed}：已完成（所有阶段都结束）的节点</li>
 * </ul>
 */
public final class ResearchProgress {
    private final Set<String> started;
    private final Map<String, Integer> stage;
    private final Map<String, List<Integer>> counters;
    private final Set<String> completed;

    public ResearchProgress() {
        this(new HashSet<>(), new HashMap<>(), new HashMap<>(), new HashSet<>());
    }

    public ResearchProgress(Set<String> started, Map<String, Integer> stage,
                            Map<String, List<Integer>> counters, Set<String> completed) {
        this.started = started;
        this.stage = stage;
        this.counters = counters;
        this.completed = completed;
    }

    public static final Codec<ResearchProgress> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(
            instance -> instance.group(
                    Codec.STRING.listOf().optionalFieldOf("started", List.of())
                            .forGetter(p -> new ArrayList<>(p.started)),
                    Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("stage", Map.of())
                            .forGetter(p -> p.stage),
                    Codec.unboundedMap(Codec.STRING, Codec.INT.listOf()).optionalFieldOf("counters", Map.of())
                            .forGetter(p -> p.counters),
                    Codec.STRING.listOf().optionalFieldOf("completed", List.of())
                            .forGetter(p -> new ArrayList<>(p.completed))
            ).apply(instance, (started, stage, counters, completed) -> new ResearchProgress(
                    new HashSet<>(started), new HashMap<>(stage),
                    new HashMap<>(counters), new HashSet<>(completed))));

    public static final StreamCodec<RegistryFriendlyByteBuf, ResearchProgress> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ResearchProgress decode(RegistryFriendlyByteBuf buf) {
                    Set<String> started = new HashSet<>();
                    int startedSize = buf.readVarInt();
                    for (int i = 0; i < startedSize; i++) {
                        started.add(ByteBufCodecs.STRING_UTF8.decode(buf));
                    }
                    int stageSize = buf.readVarInt();
                    Map<String, Integer> stage = new HashMap<>();
                    for (int i = 0; i < stageSize; i++) {
                        stage.put(ByteBufCodecs.STRING_UTF8.decode(buf), buf.readVarInt());
                    }
                    int counterSize = buf.readVarInt();
                    Map<String, List<Integer>> counters = new LinkedHashMap<>();
                    for (int i = 0; i < counterSize; i++) {
                        String id = ByteBufCodecs.STRING_UTF8.decode(buf);
                        int n = buf.readVarInt();
                        List<Integer> values = new ArrayList<>(n);
                        for (int j = 0; j < n; j++) {
                            values.add(buf.readVarInt());
                        }
                        counters.put(id, values);
                    }
                    Set<String> completed = new HashSet<>();
                    int completedSize = buf.readVarInt();
                    for (int i = 0; i < completedSize; i++) {
                        completed.add(ByteBufCodecs.STRING_UTF8.decode(buf));
                    }
                    return new ResearchProgress(started, stage, counters, completed);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ResearchProgress value) {
                    buf.writeVarInt(value.started.size());
                    for (String id : value.started) {
                        ByteBufCodecs.STRING_UTF8.encode(buf, id);
                    }
                    buf.writeVarInt(value.stage.size());
                    for (Map.Entry<String, Integer> entry : value.stage.entrySet()) {
                        ByteBufCodecs.STRING_UTF8.encode(buf, entry.getKey());
                        buf.writeVarInt(entry.getValue());
                    }
                    buf.writeVarInt(value.counters.size());
                    for (Map.Entry<String, List<Integer>> entry : value.counters.entrySet()) {
                        ByteBufCodecs.STRING_UTF8.encode(buf, entry.getKey());
                        buf.writeVarInt(entry.getValue().size());
                        for (int v : entry.getValue()) {
                            buf.writeVarInt(v);
                        }
                    }
                    buf.writeVarInt(value.completed.size());
                    for (String id : value.completed) {
                        ByteBufCodecs.STRING_UTF8.encode(buf, id);
                    }
                }
            };

    public Set<String> started() {
        return started;
    }

    public Map<String, Integer> stageMap() {
        return stage;
    }

    public Map<String, List<Integer>> counters() {
        return counters;
    }

    public Set<String> completed() {
        return completed;
    }

    public boolean isStarted(ResourceLocation id) {
        return started.contains(id.toString());
    }

    public boolean isStarted(String id) {
        return started.contains(id);
    }

    public void markStarted(String id) {
        started.add(id);
        stage.putIfAbsent(id, 0);
    }

    public int stageOf(String id) {
        return stage.getOrDefault(id, 0);
    }

    public void setStage(String id, int value) {
        stage.put(id, value);
    }

    public List<Integer> countersFor(String researchId, int objectiveCount) {
        List<Integer> list = counters.computeIfAbsent(researchId, k -> new ArrayList<>());
        while (list.size() < objectiveCount) {
            list.add(0);
        }
        return list;
    }

    public boolean isCompleted(ResourceLocation researchId) {
        return completed.contains(researchId.toString());
    }

    public boolean isCompleted(String researchId) {
        return completed.contains(researchId);
    }

    public void markCompleted(String researchId) {
        completed.add(researchId);
    }

    /** 重置单个节点（含已完成标记）。 */
    public void resetNode(String researchId) {
        started.remove(researchId);
        stage.remove(researchId);
        counters.remove(researchId);
        completed.remove(researchId);
    }

    /** 重置所有"已开始但未完成"的节点。 */
    public int resetStarted() {
        int count = 0;
        for (String id : new ArrayList<>(started)) {
            if (!completed.contains(id)) {
                resetNode(id);
                count++;
            }
        }
        return count;
    }

    /** 重置全部研发数据。 */
    public void resetAll() {
        started.clear();
        stage.clear();
        counters.clear();
        completed.clear();
    }
}
