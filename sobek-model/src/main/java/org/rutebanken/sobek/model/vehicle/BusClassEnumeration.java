package org.rutebanken.sobek.model.vehicle;

/** The class of a bus. The value is what NeTEx has in the BusClass key value. */
public enum BusClassEnumeration {
    CLASS_A("A"),
    CLASS_B("B"),
    CLASS_1("1"),
    CLASS_2("2"),
    CLASS_3("3");

    private final String value;

    BusClassEnumeration(String v) {
        this.value = v;
    }

    public String value() {
        return this.value;
    }

    public static BusClassEnumeration fromValue(String v) {
        for (BusClassEnumeration c : values()) {
            if (c.value.equals(v)) {
                return c;
            }
        }

        throw new IllegalArgumentException(v);
    }
}
