package org.torpedoquery.jpa.it.model;

/**
 * Enum with constant-specific method body (non-final class in bytecode).
 * Verifies TorpedoQuery never attempts to ByteBuddy-subclass enums.
 */
public enum BookStatus {
    DRAFT {
        @Override
        public boolean isPublic() {
            return false;
        }
    },
    PUBLISHED {
        @Override
        public boolean isPublic() {
            return true;
        }
    },
    ARCHIVED {
        @Override
        public boolean isPublic() {
            return false;
        }
    };

    public abstract boolean isPublic();
}
