package com.kasper.regionblockacl.common.acl;

import java.util.UUID;

/**
 * Immutable snapshot of player, region-membership, and interaction metadata for pure-Java ACL evaluation.
 */
public record AccessContext(
        UUID playerId,
        boolean adminBypass,
        boolean regionOwner,
        boolean regionMember,
        boolean foreignHigherPriorityRegion,
        boolean sneakingRightClick,
        boolean lecternBookTake,
        boolean protectLecternBooks
) {

    public boolean isMemberOrOwner() {
        return regionOwner || regionMember;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private UUID playerId;
        private boolean adminBypass;
        private boolean regionOwner;
        private boolean regionMember;
        private boolean foreignHigherPriorityRegion;
        private boolean sneakingRightClick;
        private boolean lecternBookTake;
        private boolean protectLecternBooks = true;

        public Builder playerId(UUID playerId) {
            this.playerId = playerId;
            return this;
        }

        public Builder adminBypass(boolean adminBypass) {
            this.adminBypass = adminBypass;
            return this;
        }

        public Builder regionOwner(boolean regionOwner) {
            this.regionOwner = regionOwner;
            return this;
        }

        public Builder regionMember(boolean regionMember) {
            this.regionMember = regionMember;
            return this;
        }

        public Builder foreignHigherPriorityRegion(boolean foreignHigherPriorityRegion) {
            this.foreignHigherPriorityRegion = foreignHigherPriorityRegion;
            return this;
        }

        public Builder sneakingRightClick(boolean sneakingRightClick) {
            this.sneakingRightClick = sneakingRightClick;
            return this;
        }

        public Builder lecternBookTake(boolean lecternBookTake) {
            this.lecternBookTake = lecternBookTake;
            return this;
        }

        public Builder protectLecternBooks(boolean protectLecternBooks) {
            this.protectLecternBooks = protectLecternBooks;
            return this;
        }

        public AccessContext build() {
            return new AccessContext(
                    playerId,
                    adminBypass,
                    regionOwner,
                    regionMember,
                    foreignHigherPriorityRegion,
                    sneakingRightClick,
                    lecternBookTake,
                    protectLecternBooks
            );
        }
    }
}
