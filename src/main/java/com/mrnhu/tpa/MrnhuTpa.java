package com.mrnhu.tpa;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MrnhuTpa implements ModInitializer {
    public static final String MOD_ID = "mrnhu_tpa";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final String TPA_PERMISSION = "mrnhu_tpa.command.tpa";
    public static final String TPACCEPT_PERMISSION = "mrnhu_tpa.command.tpaccept";
    public static final String TPDENY_PERMISSION = "mrnhu_tpa.command.tpdeny";

    private final TpaManager tpaManager = new TpaManager();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("tpa")
                    .requires(Permissions.require(TPA_PERMISSION, true))
                    .then(CommandManager.argument("target", EntityArgumentType.player())
                            .executes(this::runTpa)));

            dispatcher.register(CommandManager.literal("tpaccept")
                    .requires(Permissions.require(TPACCEPT_PERMISSION, true))
                    .executes(this::runAccept));

            dispatcher.register(CommandManager.literal("tpdeny")
                    .requires(Permissions.require(TPDENY_PERMISSION, true))
                    .executes(this::runDeny));
        });

        ServerTickEvents.END_SERVER_TICK.register(server ->
                tpaManager.sweepExpired(server.getTicks()));

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                tpaManager.onPlayerDisconnect(handler.getPlayer().getUuid()));

        LOGGER.info("[mrnhu-tpa] Ready: /tpa <player>, /tpaccept, /tpdeny");
    }

    private int runTpa(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity sender = ctx.getSource().getPlayerOrThrow();
        ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");

        TpaManager.SendResult result = tpaManager.sendRequest(
                ctx.getSource().getServer(), sender, target, ctx.getSource().getServer().getTicks());

        if (result == TpaManager.SendResult.SELF_TARGET) {
            ctx.getSource().sendError(Text.literal("You can't send a teleport request to yourself."));
        }
        return 1;
    }

    private int runAccept(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity target = ctx.getSource().getPlayerOrThrow();
        TpaManager.RespondResult result = tpaManager.accept(
                ctx.getSource().getServer(), target, ctx.getSource().getServer().getTicks());
        reportRespondResult(ctx, result);
        return 1;
    }

    private int runDeny(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity target = ctx.getSource().getPlayerOrThrow();
        TpaManager.RespondResult result = tpaManager.deny(
                ctx.getSource().getServer(), target, ctx.getSource().getServer().getTicks());
        reportRespondResult(ctx, result);
        return 1;
    }

    private void reportRespondResult(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx, TpaManager.RespondResult result) {
        switch (result) {
            case NO_REQUEST -> ctx.getSource().sendFeedback(
                    () -> Text.literal("You have no pending teleport request.").formatted(Formatting.GRAY), false);
            case SENDER_OFFLINE -> ctx.getSource().sendFeedback(
                    () -> Text.literal("That player is no longer online.").formatted(Formatting.GRAY), false);
            case ACCEPTED, DENIED -> {
                // Both players were already messaged directly inside TpaManager.
            }
        }
    }
}
