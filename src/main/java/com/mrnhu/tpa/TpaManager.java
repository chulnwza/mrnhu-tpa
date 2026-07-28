package com.mrnhu.tpa;

import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks one pending teleport request per target player. A new request always replaces
 * whatever was pending for that target, so /tpaccept and /tpdeny act on the most recent
 * request only.
 */
public final class TpaManager {
    static final long REQUEST_TIMEOUT_TICKS = 20L * 60; // 60 seconds

    private final Map<UUID, TpaRequest> pendingByTarget = new ConcurrentHashMap<>();

    public enum SendResult {
        OK,
        SELF_TARGET
    }

    public SendResult sendRequest(MinecraftServer server, ServerPlayerEntity sender, ServerPlayerEntity target, long currentTick) {
        if (sender.getUuid().equals(target.getUuid())) {
            return SendResult.SELF_TARGET;
        }

        TpaRequest previous = pendingByTarget.put(
                target.getUuid(),
                new TpaRequest(sender.getUuid(), sender.getGameProfile().getName(), target.getUuid(), currentTick)
        );

        if (previous != null && !previous.isExpiredAt(currentTick) && !previous.senderId().equals(sender.getUuid())) {
            ServerPlayerEntity previousSender = server.getPlayerManager().getPlayer(previous.senderId());
            if (previousSender != null) {
                previousSender.sendMessage(
                        Text.literal(target.getGameProfile().getName() + " received a newer teleport request, yours was replaced.")
                                .formatted(Formatting.GRAY),
                        false
                );
            }
        }

        sender.sendMessage(
                Text.literal("Teleport request sent to " + target.getGameProfile().getName() + ".").formatted(Formatting.GREEN),
                false
        );

        MutableText accept = Text.literal("[Accept]").formatted(Formatting.GREEN, Formatting.BOLD)
                .styled(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tpaccept"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Click to accept"))));
        MutableText deny = Text.literal("[Deny]").formatted(Formatting.RED, Formatting.BOLD)
                .styled(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tpdeny"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Click to deny"))));

        long timeoutSeconds = REQUEST_TIMEOUT_TICKS / 20;
        target.sendMessage(
                Text.literal(sender.getGameProfile().getName() + " wants to teleport to you. ").formatted(Formatting.YELLOW)
                        .append(accept).append(Text.literal(" ")).append(deny)
                        .append(Text.literal(" or type /tpaccept or /tpdeny").formatted(Formatting.GRAY))
                        .append(Text.literal(" (expires in " + timeoutSeconds + "s)").formatted(Formatting.DARK_GRAY)),
                false
        );

        return SendResult.OK;
    }

    public enum RespondResult {
        ACCEPTED,
        DENIED,
        NO_REQUEST,
        SENDER_OFFLINE
    }

    public RespondResult accept(MinecraftServer server, ServerPlayerEntity target, long currentTick) {
        TpaRequest request = takeValidRequest(target.getUuid(), currentTick);
        if (request == null) {
            return RespondResult.NO_REQUEST;
        }

        ServerPlayerEntity sender = server.getPlayerManager().getPlayer(request.senderId());
        if (sender == null) {
            return RespondResult.SENDER_OFFLINE;
        }

        ServerWorld destWorld = target.getServerWorld();
        sender.teleport(
                destWorld,
                target.getX(), target.getY(), target.getZ(),
                Set.<PositionFlag>of(),
                target.getYaw(), target.getPitch()
        );

        sender.sendMessage(Text.literal("Teleported to " + target.getGameProfile().getName() + ".").formatted(Formatting.GREEN), false);
        target.sendMessage(Text.literal(sender.getGameProfile().getName() + " teleported to you.").formatted(Formatting.GREEN), false);

        return RespondResult.ACCEPTED;
    }

    public RespondResult deny(MinecraftServer server, ServerPlayerEntity target, long currentTick) {
        TpaRequest request = takeValidRequest(target.getUuid(), currentTick);
        if (request == null) {
            return RespondResult.NO_REQUEST;
        }

        ServerPlayerEntity sender = server.getPlayerManager().getPlayer(request.senderId());
        if (sender != null) {
            sender.sendMessage(Text.literal(target.getGameProfile().getName() + " denied your teleport request.").formatted(Formatting.RED), false);
        }
        target.sendMessage(Text.literal("Denied the teleport request from " + request.senderName() + ".").formatted(Formatting.GRAY), false);

        return RespondResult.DENIED;
    }

    private TpaRequest takeValidRequest(UUID targetId, long currentTick) {
        TpaRequest request = pendingByTarget.remove(targetId);
        if (request == null || request.isExpiredAt(currentTick)) {
            return null;
        }
        return request;
    }

    /** Drops expired requests each tick so a target's inbox never holds a stale request forever. */
    public void sweepExpired(long currentTick) {
        Iterator<Map.Entry<UUID, TpaRequest>> it = pendingByTarget.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().isExpiredAt(currentTick)) {
                it.remove();
            }
        }
    }

    /** Clears any request pointing at this player, whether they were the sender or the target. */
    public void onPlayerDisconnect(UUID playerId) {
        pendingByTarget.remove(playerId);
        pendingByTarget.entrySet().removeIf(entry -> entry.getValue().senderId().equals(playerId));
    }
}
