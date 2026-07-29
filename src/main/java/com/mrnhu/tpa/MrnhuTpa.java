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
    public static final String TPAHERE_PERMISSION = "mrnhu_tpa.command.tpahere";
    public static final String TPACCEPT_PERMISSION = "mrnhu_tpa.command.tpaccept";
    public static final String TPDENY_PERMISSION = "mrnhu_tpa.command.tpdeny";
    public static final String TPACANCEL_PERMISSION = "mrnhu_tpa.command.tpacancel";
    public static final String TPTOGGLE_PERMISSION = "mrnhu_tpa.command.tptoggle";
    public static final String COOLDOWN_BYPASS_PERMISSION = "mrnhu_tpa.bypass.cooldown";

    private TpaConfig config;
    private TpaManager tpaManager;

    @Override
    public void onInitialize() {
        config = TpaConfig.load();
        tpaManager = new TpaManager(config);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("tpa")
                    .requires(Permissions.require(TPA_PERMISSION, true))
                    .then(CommandManager.argument("target", EntityArgumentType.player())
                            .executes(this::runTpa)));

            if (config.enableTpahere()) {
                dispatcher.register(CommandManager.literal("tpahere")
                        .requires(Permissions.require(TPAHERE_PERMISSION, true))
                        .then(CommandManager.argument("target", EntityArgumentType.player())
                                .executes(this::runTpahere)));
            }

            dispatcher.register(CommandManager.literal("tpaccept")
                    .requires(Permissions.require(TPACCEPT_PERMISSION, true))
                    .executes(this::runAccept));

            dispatcher.register(CommandManager.literal("tpdeny")
                    .requires(Permissions.require(TPDENY_PERMISSION, true))
                    .executes(this::runDeny));

            if (config.enableTpacancel()) {
                dispatcher.register(CommandManager.literal("tpacancel")
                        .requires(Permissions.require(TPACANCEL_PERMISSION, true))
                        .executes(this::runCancel));
            }

            if (config.enableTptoggle()) {
                dispatcher.register(CommandManager.literal("tptoggle")
                        .requires(Permissions.require(TPTOGGLE_PERMISSION, true))
                        .executes(this::runToggle));
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server ->
                tpaManager.sweepExpired(server.getTicks()));

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                tpaManager.onPlayerDisconnect(handler.getPlayer().getUuid()));

        LOGGER.info("[mrnhu-tpa] Ready: timeout={}s, cooldown={}s", config.requestTimeoutSeconds(), config.cooldownSeconds());
    }

    private int runTpa(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity sender = ctx.getSource().getPlayerOrThrow();
        ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");

        long currentTick = ctx.getSource().getServer().getTicks();
        TpaManager.SendResult result = tpaManager.sendRequest(
                ctx.getSource().getServer(), sender, target, currentTick, canBypassCooldown(ctx.getSource()));
        reportSendResult(ctx, result, sender, target, currentTick);
        return 1;
    }

    private int runTpahere(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity sender = ctx.getSource().getPlayerOrThrow();
        ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");

        long currentTick = ctx.getSource().getServer().getTicks();
        TpaManager.SendResult result = tpaManager.sendHereRequest(
                ctx.getSource().getServer(), sender, target, currentTick, canBypassCooldown(ctx.getSource()));
        reportSendResult(ctx, result, sender, target, currentTick);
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

    private int runCancel(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity sender = ctx.getSource().getPlayerOrThrow();
        TpaManager.CancelResult result = tpaManager.cancelLatestSentRequest(
                ctx.getSource().getServer(), sender, ctx.getSource().getServer().getTicks());
        if (result == TpaManager.CancelResult.NO_REQUEST) {
            ctx.getSource().sendFeedback(
                    () -> Text.literal("You have no outgoing teleport request.").formatted(Formatting.GRAY), false);
        }
        return 1;
    }

    private int runToggle(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        boolean acceptingRequests = tpaManager.toggleReceiving(ctx.getSource().getServer(), player);
        if (acceptingRequests) {
            ctx.getSource().sendFeedback(
                    () -> Text.literal("You are now accepting teleport requests.").formatted(Formatting.GREEN), false);
        } else {
            ctx.getSource().sendFeedback(
                    () -> Text.literal("You are no longer accepting teleport requests.").formatted(Formatting.GRAY), false);
        }
        return 1;
    }

    private void reportSendResult(
            com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx,
            TpaManager.SendResult result,
            ServerPlayerEntity sender,
            ServerPlayerEntity target,
            long currentTick
    ) {
        switch (result) {
            case OK -> {
                // Both players were already messaged directly inside TpaManager.
            }
            case SELF_TARGET -> ctx.getSource().sendError(Text.literal("You can't send a teleport request to yourself."));
            case TARGET_NOT_ACCEPTING -> ctx.getSource().sendFeedback(
                    () -> Text.literal(target.getGameProfile().getName() + " is not accepting teleport requests.")
                            .formatted(Formatting.GRAY),
                    false);
            case COOLDOWN_ACTIVE -> {
                long remainingSeconds = tpaManager.remainingCooldownSeconds(sender, currentTick);
                ctx.getSource().sendFeedback(
                        () -> Text.literal("Please wait " + remainingSeconds + "s before sending another teleport request.")
                                .formatted(Formatting.GRAY),
                        false);
            }
        }
    }

    private static boolean canBypassCooldown(ServerCommandSource source) {
        return Permissions.check(source, COOLDOWN_BYPASS_PERMISSION, false);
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
