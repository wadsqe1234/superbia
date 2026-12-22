package com.superbia.entity;

import com.superbia.bomb.NukeConstants;
import com.superbia.bomb.NukeDetonationManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;

/**
 * 从天而降的不稳定星辰物质湮灭弹实体：从 Y=400 匀速下落 15 秒（300 tick），
 * 落到目标坐标最高方块上方后以 TNT 威力爆炸并消失。纯表现 + 服务端倒计时。
 */
public class FallingAnnihilationBomb extends Entity {
    /** 从出现到落地爆炸的时长：15 秒。 */
    public static final int FUSE_TICKS = NukeConstants.FUSE_TICKS;
    /** 初始高度：Y=400。 */
    public static final double START_Y = 400.0D;

    private int fuse;
    private double startY = START_Y;
    private double targetY;
    private boolean destroyBlocks;
    private long ticketKey;
    private boolean handedOff;

    public FallingAnnihilationBomb(EntityType<? extends FallingAnnihilationBomb> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
    }

    public FallingAnnihilationBomb(EntityType<? extends FallingAnnihilationBomb> type, Level level,
                                   double x, double startY, double z, double targetY,
                                   boolean destroyBlocks, long ticketKey) {
        this(type, level);
        this.setPos(x, startY, z);
        this.startY = startY;
        this.targetY = targetY;
        this.destroyBlocks = destroyBlocks;
        this.ticketKey = ticketKey;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.fuse = tag.getInt("Fuse");
        this.startY = tag.contains("StartY") ? tag.getDouble("StartY") : START_Y;
        this.targetY = tag.getDouble("TargetY");
        this.destroyBlocks = tag.getBoolean("DestroyBlocks");
        this.ticketKey = tag.getLong("TicketKey");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Fuse", this.fuse);
        tag.putDouble("StartY", this.startY);
        tag.putDouble("TargetY", this.targetY);
        tag.putBoolean("DestroyBlocks", this.destroyBlocks);
        tag.putLong("TicketKey", this.ticketKey);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            return;
        }
        this.fuse++;
        double progress = Math.min(1.0D, this.fuse / (double) FUSE_TICKS);
        double y = this.startY + (this.targetY - this.startY) * progress;
        this.setPos(this.getX(), y, this.getZ());
        if (this.fuse >= FUSE_TICKS) {
            if (level() instanceof ServerLevel serverLevel) {
                this.handedOff = true;
                NukeDetonationManager.start(serverLevel, this.getX(), this.targetY, this.getZ(),
                        this.destroyBlocks, this.ticketKey);
            }
            this.discard();
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        // 未正常落地就被移除（例如被指令清除）时释放发射阶段占用的区块票据。
        if (!this.handedOff && !level().isClientSide && this.ticketKey != 0L) {
            this.handedOff = true;
            if (level() instanceof ServerLevel serverLevel) {
                ChunkPos cp = new ChunkPos(Mth.floor(this.getX()) >> 4, Mth.floor(this.getZ()) >> 4);
                serverLevel.getChunkSource().removeRegionTicket(NukeConstants.TICKET, cp,
                        NukeConstants.CHUNK_TICKET_RADIUS, this.ticketKey, true);
            }
        }
        super.remove(reason);
    }
}
