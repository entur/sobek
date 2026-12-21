package org.rutebanken.sobek.model.vehicle;

import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The custom properties of a vehicle: native properties in Sobek (columns and GraphQL fields) that NeTEx has as key
 * values in the key list. A custom property is never stored as a key value in Sobek, as an export would then have the
 * key twice, which the NeTEx schema does not accept.
 * <p>
 * To add one: add the field to {@link Vehicle_VersionStructure}, a column, a GraphQL field, and an entry here.
 */
public final class VehicleCustomProperties {

    /**
     * @param key          the key in the NeTEx key list
     * @param toKeyValue   the value of the property as a key value, or null if the property is not set
     * @param fromKeyValue sets the property from a key value; null clears it
     */
    public record Property(
            String key,
            Function<Vehicle_VersionStructure, String> toKeyValue,
            BiConsumer<Vehicle_VersionStructure, String> fromKeyValue) {
    }

    public static final List<Property> ALL = List.of(
            new Property("LifecycleStatus",
                    v -> v.getLifecycleStatus() == null ? null : v.getLifecycleStatus().value(),
                    (v, value) -> v.setLifecycleStatus(value == null ? null : LifecycleStatusEnumeration.fromValue(value))),
            new Property("MMSI", Vehicle_VersionStructure::getMmsi, Vehicle_VersionStructure::setMmsi),
            new Property("Phone", Vehicle_VersionStructure::getPhone, Vehicle_VersionStructure::setPhone)
    );

    private static final Set<String> KEYS = ALL.stream().map(Property::key).collect(Collectors.toUnmodifiableSet());

    private VehicleCustomProperties() {
    }

    /** The NeTEx keys of all custom properties. */
    public static Set<String> keys() {
        return KEYS;
    }
}
