package com.mumuyu.decor.net;

import com.mumuyu.decor.block.DecorBlock;
import com.mumuyu.decor.block.DecorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 客户端 -> 服务端：设置某个装饰方块的变换。 */
public class C2SSetTransform {
    private final BlockPos pos;
    private final float yaw;
    private final float scale;

    public C2SSetTransform(BlockPos pos, float yaw, float scale) {
        this.pos = pos; this.yaw = yaw; this.scale = scale;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos); buf.writeFloat(yaw); buf.writeFloat(scale);
    }

    public static C2SSetTransform decode(FriendlyByteBuf buf) {
        return new C2SSetTransform(buf.readBlockPos(), buf.readFloat(), buf.readFloat());
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSup) {
        NetworkEvent.Context ctx = ctxSup.get();
        ServerPlayer sp = ctx.getSender();
        if (sp == null) return;
        // 基本校验：方块类型 / 距离
        if (!(sp.level().getBlockState(pos).getBlock() instanceof DecorBlock)) return;
        if (sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 100.0) return;
        BlockEntity be = sp.level().getBlockEntity(pos);
        if (be instanceof DecorBlockEntity dbe) dbe.setTransform(yaw, scale);
    }
}
