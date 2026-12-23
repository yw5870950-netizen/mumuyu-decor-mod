package com.mumuyu.decor.block;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * 装饰方块实体。
 *
 * 数据极简：模型 = 方块所属包 + 方块 id（从方块自身取），朝向 = 方块状态的 ROTATION。
 * 额外存两个「逐方块」的变换值（魔法法棍调整），只影响这一个方块：
 *   extraYaw — 额外水平旋转（度）
 *   scale    — 缩放（仅方块实体渲染的模型有效）
 */
public class DecorBlockEntity extends BlockEntity {
    public float extraYaw = 0f;
    public float scale = 1f;

    public DecorBlockEntity(BlockPos pos, BlockState state) {
        super(DecorRegistration.BE_TYPE, pos, state);
    }

    /** 服务端调用：设置并同步这个方块的变换。 */
    public void setTransform(float yaw, float newScale) {
        this.extraYaw = Mth.wrapDegrees(yaw);
        this.scale = Mth.clamp(newScale, 0.2f, 3.0f);
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putFloat("DecorYaw", extraYaw);
        tag.putFloat("DecorScale", scale);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        extraYaw = tag.getFloat("DecorYaw");
        scale = tag.contains("DecorScale") ? tag.getFloat("DecorScale") : 1f;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
