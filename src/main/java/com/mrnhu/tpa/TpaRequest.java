package com.mrnhu.tpa;

import java.util.UUID;

/** A single pending teleport request sent by {@code sender} to {@code target}. */
public record TpaRequest(UUID senderId, String senderName, UUID targetId, Type type, long createdAtTick) {
    public enum Type {
        TO_TARGET,
        TARGET_TO_SENDER
    }

    boolean isExpiredAt(long currentTick, long timeoutTicks) {
        return currentTick - createdAtTick > timeoutTicks;
    }
}
