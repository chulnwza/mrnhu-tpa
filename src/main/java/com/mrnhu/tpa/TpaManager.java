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
    private final Map<UUID, TpaRequest> pendingByTarget = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldownUntilBySender = new ConcurrentHashMap<>();
    private final Set<UUID> requestDisabledByTarget = ConcurrentHashMap.newKeySet();
    private final long requestTimeoutTicks;
    private final long cooldownTicks;

    public TpaManager(TpaConfig config) {
        this.requestTimeoutTicks = config.requestTimeoutTicks();
        this.cooldownTicks = config.cooldownTicks();
    }

    public enum SendResult {
        OK,
        SELF_TARGET,
        TARGET_NOT_ACCEPTING,
        COOLDOWN_ACTIVE
    }

    public SendResult sendRequest(MinecraftServer server, ServerPlayerEntity sender, ServerPlayerEntity target, long currentTick, boolean bypassCooldown) {
        return sendRequest(server, sender, target, TpaRequest.Type.TO_TARGET, currentTick, bypassCooldown);
    }

    public SendResult sendHereRequest(MinecraftServer server, ServerPlayerEntity sender, ServerPlayerEntity target, long currentTick, boolean bypassCooldown) {
        return sendRequest(server, sender, target, TpaRequest.Type.TARGET_TO_SENDER, currentTick, bypassCooldown);
    }

    private SendResult sendRequest(
            MinecraftServer server,
            ServerPlayerEntity sender,
            ServerPlayerEntity target,
            TpaRequest.Type type,
            long currentTick,
            boolean bypassCooldown
    ) {
        if (sender.getUuid().equals(target.getUuid())) {
            return SendResult.SELF_TARGET;
        }

        if (requestDisabledByTarget.contains(target.getUuid())) {
            return SendResult.TARGET_NOT_ACCEPTING;
        }

        if (!bypassCooldown && remainingCooldownTicks(sender, currentTick) > 0) {
            return SendResult.COOLDOWN_ACTIVE;
        }

        TpaRequest previous = pendingByTarget.put(
                target.getUuid(),
                new TpaRequest(sender.getUuid(), sender.getGameProfile().getName(), target.getUuid(), type, currentTick)
        );

        if (previous != null && !previous.isExpiredAt(currentTick, requestTimeoutTicks) && !previous.senderId().equals(sender.getUuid())) {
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
                Text.literal(sentMessage(type, target)).formatted(Formatting.GREEN),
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

        long timeoutSeconds = requestTimeoutTicks / 20;
        target.sendMessage(
                Text.literal(receivedMessage(type, sender)).formatted(Formatting.YELLOW)
                        .append(accept).append(Text.literal(" ")).append(deny)
                        .append(Text.literal(" or type /tpaccept or /tpdeny").formatted(Formatting.GRAY))
                        .append(Text.literal(" (expires in " + timeoutSeconds + "s)").formatted(Formatting.DARK_GRAY)),
                false
        );

        if (!bypassCooldown && cooldownTicks > 0) {
            cooldownUntilBySender.put(sender.getUuid(), currentTick + cooldownTicks);
        }

        return SendResult.OK;
    }

    public enum RespondResult {
        ACCEPTED,
        DENIED,
        NO_REQUEST,
        SENDER_OFFLINE
    }

    public enum CancelResult {
        CANCELLED,
        NO_REQUEST
    }

    public boolean toggleReceiving(MinecraftServer server, ServerPlayerEntity player) {
        UUID playerId = player.getUuid();
        if (!requestDisabledByTarget.add(playerId)) {
            requestDisabledByTarget.remove(playerId);
            return true;
        }

        TpaRequest cancelledRequest = pendingByTarget.remove(playerId);
        if (cancelledRequest != null) {
            ServerPlayerEntity sender = server.getPlayerManager().getPlayer(cancelledRequest.senderId());
            if (sender != null) {
                sender.sendMessage(
                        Text.literal(player.getGameProfile().getName() + " is no longer accepting teleport requests, yours was cancelled.")
                                .formatted(Formatting.GRAY),
                        false
                );
            }
        }
        return false;
    }

    public long remainingCooldownSeconds(ServerPlayerEntity sender, long currentTick) {
        long remainingTicks = remainingCooldownTicks(sender, currentTick);
        return remainingTicks <= 0 ? 0 : (remainingTicks + 19) / 20;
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

        switch (request.type()) {
            case TO_TARGET -> {
                teleportTo(sender, target);
                sender.sendMessage(Text.literal("Teleported to " + target.getGameProfile().getName() + ".").formatted(Formatting.GREEN), false);
                target.sendMessage(Text.literal(sender.getGameProfile().getName() + " teleported to you.").formatted(Formatting.GREEN), false);
            }
            case TARGET_TO_SENDER -> {
                teleportTo(target, sender);
                target.sendMessage(Text.literal("Teleported to " + sender.getGameProfile().getName() + ".").formatted(Formatting.GREEN), false);
                sender.sendMessage(Text.literal(target.getGameProfile().getName() + " teleported to you.").formatted(Formatting.GREEN), false);
            }
        }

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

    public CancelResult cancelLatestSentRequest(MinecraftServer server, ServerPlayerEntity sender, long currentTick) {
        TpaRequest latestRequest = null;
        UUID latestTargetId = null;

        Iterator<Map.Entry<UUID, TpaRequest>> it = pendingByTarget.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, TpaRequest> entry = it.next();
            TpaRequest request = entry.getValue();
            if (request.isExpiredAt(currentTick, requestTimeoutTicks)) {
                it.remove();
                continue;
            }

            if (request.senderId().equals(sender.getUuid())
                    && (latestRequest == null || request.createdAtTick() > latestRequest.createdAtTick())) {
                latestRequest = request;
                latestTargetId = entry.getKey();
            }
        }

        if (latestRequest == null || latestTargetId == null || !pendingByTarget.remove(latestTargetId, latestRequest)) {
            return CancelResult.NO_REQUEST;
        }

        ServerPlayerEntity target = server.getPlayerManager().getPlayer(latestRequest.targetId());
        sender.sendMessage(
                Text.literal("Cancelled your " + requestLabel(latestRequest.type()) + " to " + latestTargetName(target, latestRequest) + ".")
                        .formatted(Formatting.GRAY),
                false
        );
        if (target != null) {
            target.sendMessage(
                    Text.literal(sender.getGameProfile().getName() + " cancelled their " + requestLabel(latestRequest.type()) + ".")
                            .formatted(Formatting.GRAY),
                    false
            );
        }

        return CancelResult.CANCELLED;
    }

    private static String sentMessage(TpaRequest.Type type, ServerPlayerEntity target) {
        return switch (type) {
            case TO_TARGET -> "Teleport request sent to " + target.getGameProfile().getName() + ".";
            case TARGET_TO_SENDER -> "Teleport-here request sent to " + target.getGameProfile().getName() + ".";
        };
    }

    private static String receivedMessage(TpaRequest.Type type, ServerPlayerEntity sender) {
        return switch (type) {
            case TO_TARGET -> sender.getGameProfile().getName() + " wants to teleport to you. ";
            case TARGET_TO_SENDER -> sender.getGameProfile().getName() + " wants you to teleport to them. ";
        };
    }

    private static String requestLabel(TpaRequest.Type type) {
        return switch (type) {
            case TO_TARGET -> "teleport request";
            case TARGET_TO_SENDER -> "teleport-here request";
        };
    }

    private static String latestTargetName(ServerPlayerEntity target, TpaRequest request) {
        return target != null ? target.getGameProfile().getName() : request.targetId().toString();
    }

    private static void teleportTo(ServerPlayerEntity player, ServerPlayerEntity destination) {
        ServerWorld destWorld = destination.getServerWorld();
        player.teleport(
                destWorld,
                destination.getX(), destination.getY(), destination.getZ(),
                Set.<PositionFlag>of(),
                destination.getYaw(), destination.getPitch()
        );
    }

    private TpaRequest takeValidRequest(UUID targetId, long currentTick) {
        TpaRequest request = pendingByTarget.remove(targetId);
        if (request == null || request.isExpiredAt(currentTick, requestTimeoutTicks)) {
            return null;
        }
        return request;
    }

    private long remainingCooldownTicks(ServerPlayerEntity sender, long currentTick) {
        Long cooldownUntilTick = cooldownUntilBySender.get(sender.getUuid());
        if (cooldownUntilTick == null) {
            return 0;
        }

        long remainingTicks = cooldownUntilTick - currentTick;
        if (remainingTicks <= 0) {
            cooldownUntilBySender.remove(sender.getUuid(), cooldownUntilTick);
            return 0;
        }
        return remainingTicks;
    }

    /** Drops expired requests each tick so a target's inbox never holds a stale request forever. */
    public void sweepExpired(long currentTick) {
        Iterator<Map.Entry<UUID, TpaRequest>> it = pendingByTarget.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().isExpiredAt(currentTick, requestTimeoutTicks)) {
                it.remove();
            }
        }

        cooldownUntilBySender.entrySet().removeIf(entry -> entry.getValue() <= currentTick);
    }

    /** Clears any request pointing at this player, whether they were the sender or the target. */
    public void onPlayerDisconnect(UUID playerId) {
        pendingByTarget.remove(playerId);
        pendingByTarget.entrySet().removeIf(entry -> entry.getValue().senderId().equals(playerId));
        cooldownUntilBySender.remove(playerId);
        requestDisabledByTarget.remove(playerId);
    }
}
