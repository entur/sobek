package org.rutebanken.sobek.model.vehicle;

/** The lifecycle status of a vehicle. The value is what NeTEx has in the LifecycleStatus key value. */
public enum LifecycleStatusEnumeration {
    ACTIVE("Active"),
    INACTIVE("Inactive"),
    DESTROYED("Destroyed");

    private final String value;

    LifecycleStatusEnumeration(String v) {
        this.value = v;
    }

    public String value() {
        return this.value;
    }

    public static LifecycleStatusEnumeration fromValue(String v) {
        for (LifecycleStatusEnumeration c : values()) {
            if (c.value.equals(v)) {
                return c;
            }
        }

        throw new IllegalArgumentException(v);
    }
}
