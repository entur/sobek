package org.rutebanken.sobek.model.vehicle;

/** The class of a ship. The value is what NeTEx has in the ShipClass key value. */
public enum ShipClassEnumeration {
    CLASS_A("Class A"),
    CLASS_B("Class B"),
    CLASS_C("Class C"),
    CLASS_D("Class D"),
    CLASS_1("Class 1"),
    CLASS_2("Class 2"),
    CLASS_3("Class 3");

    private final String value;

    ShipClassEnumeration(String v) {
        this.value = v;
    }

    public String value() {
        return this.value;
    }

    public static ShipClassEnumeration fromValue(String v) {
        for (ShipClassEnumeration c : values()) {
            if (c.value.equals(v)) {
                return c;
            }
        }

        throw new IllegalArgumentException(v);
    }
}
