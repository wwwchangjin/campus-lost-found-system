package edu.campus.lostfound.identity;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Built from current database grants once per request. Scopes must come from server-side records. */
public record Principal(UUID userId, String displayName, List<String> roles, String authMode) {
    public Principal {
        roles = List.copyOf(roles);
    }

    /** An owner match alone is insufficient after the publisher role has been revoked. */
    public boolean canMaintainLostPost(UUID publisherId) {
        return roles.contains("R2") && owns(publisherId);
    }

    public boolean owns(UUID ownerId) {
        return userId.equals(ownerId);
    }

    public boolean staffs(UUID location, Set<UUID> authorizedLocations) {
        return roles.contains("R3") && location != null && authorizedLocations != null
                && authorizedLocations.contains(location);
    }
}
