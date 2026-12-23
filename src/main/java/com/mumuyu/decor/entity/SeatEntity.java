package com.mumuyu.decor.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

/**
 * 临时座椅实体：玩家坐在 mmysit 骨骼上时挂载。
 * 只在该玩家骑乘期间存在，没人坐就自动消失，不持久、不追踪、不渲染。
 */
public class SeatEntity extends Entity {
    /** 座椅实体高度（与 EntityType 的 sized 保持一致） */
    public static final float HEIGHT = 0.5F;

    public SeatEntity(EntityType<?> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
        setSilent(true);
    }

    @Override protected void defineSynchedData() {}
    @Override protected void readAdditionalSaveData(CompoundTag t) {}
    @Override protected void addAdditionalSaveData(CompoundTag t) {}

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && !isVehicle()) discard();
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override protected boolean canAddPassenger(Entity e) { return true; }

    @Override protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (e instanceof Player p) p.setForcedPose(Pose.SITTING);
    }

    @Override protected void removePassenger(Entity e) {
        super.removePassenger(e);
        if (e instanceof Player p && p.getForcedPose() == Pose.SITTING) p.setForcedPose(null);
    }

    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
