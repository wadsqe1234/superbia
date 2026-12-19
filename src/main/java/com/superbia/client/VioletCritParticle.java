package com.superbia.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** 暗物质强化弩的暴击拖尾粒子：沿用原版暴击星的运动与寿命，颜色为紫黑风格。 */
public class VioletCritParticle extends TextureSheetParticle {
    protected VioletCritParticle(ClientLevel level, double x, double y, double z,
                                 double vx, double vy, double vz, SpriteSet sprite) {
        super(level, x, y, z, 0.0D, 0.0D, 0.0D);
        this.friction = 0.7F;
        this.gravity = 0.5F;
        this.xd *= 0.1F;
        this.yd *= 0.1F;
        this.zd *= 0.1F;
        this.xd += vx * 0.4D;
        this.yd += vy * 0.4D;
        this.zd += vz * 0.4D;
        float f = (float) (Math.random() * 0.3F + 0.6F);
        this.rCol = f * 0.88F;
        this.gCol = f * 0.64F;
        this.bCol = f;
        this.quadSize *= 0.75F;
        this.lifetime = Math.max((int) (6.0D / (Math.random() * 0.8D + 0.6D)), 1);
        this.hasPhysics = false;
        this.pickSprite(sprite);
        this.tick();
    }

    @Override
    public float getQuadSize(float partialTick) {
        return this.quadSize * Mth.clamp(((float) this.age + partialTick) / (float) this.lifetime * 32.0F, 0.0F, 1.0F);
    }

    @Override
    public void tick() {
        super.tick();
        // 红/绿衰减更快、蓝色保留更多：拖尾从浅紫逐渐过渡到蓝紫。
        this.rCol *= 0.97F;
        this.gCol *= 0.96F;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprite;

        public Provider(SpriteSet sprite) {
            this.sprite = sprite;
        }

        @Override
        public VioletCritParticle createParticle(SimpleParticleType type, ClientLevel level,
                                                 double x, double y, double z, double vx, double vy, double vz) {
            return new VioletCritParticle(level, x, y, z, vx, vy, vz, this.sprite);
        }
    }
}
