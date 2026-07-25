package com.mrnhu.tpa;

import java.util.UUID;

/** A single pending teleport request: {@code sender} wants to teleport to {@code target}. */
public record TpaRequest(UUID senderId, String senderName, UUID targetId, long createdAtTick) {
    boolean isExpiredAt(long currentTick) {
        return currentTick - createdAtTick > TpaManager.REQUEST_TIMEOUT_TICKS;
    }
}
