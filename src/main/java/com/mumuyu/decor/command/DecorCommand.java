package com.mumuyu.decor.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mumuyu.decor.pack.DecorPack;
import com.mumuyu.decor.pack.PackRepo;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class DecorCommand {
    private DecorCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var list = Commands.literal("list").executes(DecorCommand::list);
        var info = Commands.literal("info").then(Commands.argument("pack", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                .executes(ctx -> info(ctx, net.minecraft.commands.arguments.ResourceLocationArgument.getId(ctx, "pack"))));
        for (String name : new String[]{ "mumuyu_decor", "mmyd" }) {
            dispatcher.register(Commands.literal(name).requires(s -> s.hasPermission(0)).then(list).then(info));
        }
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        List<DecorPack> packs = PackRepo.INSTANCE.packs();
        ctx.getSource().sendSuccess(() -> Component.literal("§a沐沐雨的装饰 §7— " + packs.size() + " 个包，共 " + PackRepo.INSTANCE.totalBlocks() + " 个方块"), false);
        for (DecorPack p : packs) {
            ctx.getSource().sendSuccess(() -> Component.literal(" §7- §f" + p.manifest.name + " §7(" + p.manifest.id + ") §8x" + p.blocks.size() + (p.errors.isEmpty() ? "" : " §c" + p.errors.size() + " 错误")), false);
            for (String err : p.errors) ctx.getSource().sendSuccess(() -> Component.literal("   §c✗ " + err), false);
        }
        return packs.size();
    }

    private static int info(CommandContext<CommandSourceStack> ctx, net.minecraft.resources.ResourceLocation id) {
        DecorPack p = PackRepo.INSTANCE.byId(id.getNamespace());
        if (p == null) { ctx.getSource().sendFailure(Component.literal("找不到包: " + id)); return 0; }
        ctx.getSource().sendSuccess(() -> Component.literal("§a" + p.manifest.name + " §7(id=" + p.manifest.id + ", ns=" + p.manifest.namespace + ", v" + p.manifest.version + ")"), false);
        for (var b : p.blocks) ctx.getSource().sendSuccess(() -> Component.literal(" §7- §f" + b.nameZh + " §7→ " + p.manifest.namespace + ":" + b.id + " §8" + b.size[0] + "x" + b.size[1] + "x" + b.size[2]), false);
        return 1;
    }
}
