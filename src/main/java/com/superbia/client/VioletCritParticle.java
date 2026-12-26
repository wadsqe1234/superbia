package com.superbia.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** Dark-matter crossbow crit trail in violet, ported to target SingleQuadParticle. */
public class VioletCritParticle extends SingleQuadParticle {
    protected VioletCritParticle(ClientLevel level, double x, double y, double z,
                                 double vx, double vy, double vz, TextureAtlasSprite sprite) {
        super(level, x, y, z, 0.0D, 0.0D, 0.0D, sprite);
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
        this.tick();
    }

    @Override
    public float getQuadSize(float partialTick) {
        return this.quadSize * Mth.clamp(((float) this.age + partialTick) / (float) this.lifetime * 32.0F, 0.0F, 1.0F);
    }

    @Override
    public void tick() {
        super.tick();
        // Faster red/green decay keeps blue longer, trailing from light violet toward blue-violet.
        this.rCol *= 0.97F;
        this.gCol *= 0.96F;
    }

    @Override
    public SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.OPAQUE;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprite;

        public Provider(SpriteSet sprite) {
            this.sprite = sprite;
        }

        @Override
        public VioletCritParticle createParticle(SimpleParticleType type, ClientLevel level,
                                                 double x, double y, double z, double vx, double vy, double vz,
                                                 RandomSource random) {
            return new VioletCritParticle(level, x, y, z, vx, vy, vz, this.sprite.get(random));
        }
    }
}
