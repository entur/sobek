package org.rutebanken.sobek.model.vehicle;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The custom properties of a vehicle type: native properties in Sobek (columns and GraphQL fields) that NeTEx has as
 * key values in the key list. A custom property is never stored as a key value in Sobek, as an export would then have
 * the key twice, which the NeTEx schema does not accept.
 * <p>
 * To add one: add the field to {@link VehicleType_VersionStructure}, a column, a GraphQL field, and an entry here.
 */
public final class VehicleTypeCustomProperties {

    /**
     * @param key          the key in the NeTEx key list
     * @param toKeyValue   the value of the property as a key value, or null if the property is not set
     * @param fromKeyValue sets the property from a key value; null clears it
     */
    public record Property(
            String key,
            Function<VehicleType_VersionStructure, String> toKeyValue,
            BiConsumer<VehicleType_VersionStructure, String> fromKeyValue) {
    }

    public static final List<Property> ALL = List.of(
            decimal("FormDragCoefficient", VehicleType_VersionStructure::getFormDragCoefficient, VehicleType_VersionStructure::setFormDragCoefficient),
            decimal("RollResistanceCoefficient", VehicleType_VersionStructure::getRollResistanceCoefficient, VehicleType_VersionStructure::setRollResistanceCoefficient),
            decimal("MaximumEngineEffectKW", VehicleType_VersionStructure::getMaximumEngineEffectKW, VehicleType_VersionStructure::setMaximumEngineEffectKW),
            new Property("HybridCategory",
                    vt -> vt.getHybridCategory() == null ? null : vt.getHybridCategory().value(),
                    (vt, v) -> vt.setHybridCategory(v == null ? null : HybridCategoryEnumeration.fromValue(v))),
            decimal("Draft", VehicleType_VersionStructure::getDraft, VehicleType_VersionStructure::setDraft),
            new Property("ShipClass",
                    vt -> vt.getShipClass() == null ? null : vt.getShipClass().value(),
                    (vt, v) -> vt.setShipClass(v == null ? null : ShipClassEnumeration.fromValue(v))),
            integer("TruckCapacity", VehicleType_VersionStructure::getTruckCapacity, VehicleType_VersionStructure::setTruckCapacity),
            integer("SmallVehicleCapacity", VehicleType_VersionStructure::getSmallVehicleCapacity, VehicleType_VersionStructure::setSmallVehicleCapacity),
            new Property("BusClass",
                    vt -> vt.getBusClass() == null ? null : vt.getBusClass().value(),
                    (vt, v) -> vt.setBusClass(v == null ? null : BusClassEnumeration.fromValue(v))),
            decimal("MaxAxleLoad", VehicleType_VersionStructure::getMaxAxleLoad, VehicleType_VersionStructure::setMaxAxleLoad),
            decimal("MaxCargoWeight", VehicleType_VersionStructure::getMaxCargoWeight, VehicleType_VersionStructure::setMaxCargoWeight)
    );

    private static final Set<String> KEYS = ALL.stream().map(Property::key).collect(Collectors.toUnmodifiableSet());

    private VehicleTypeCustomProperties() {
    }

    /** The NeTEx keys of all custom properties. */
    public static Set<String> keys() {
        return KEYS;
    }

    private static Property integer(String key, Function<VehicleType_VersionStructure, Integer> getter, BiConsumer<VehicleType_VersionStructure, Integer> setter) {
        return new Property(key,
                vt -> getter.apply(vt) == null ? null : String.valueOf(getter.apply(vt)),
                (vt, v) -> setter.accept(vt, v == null ? null : Integer.valueOf(v)));
    }

    private static Property decimal(String key, Function<VehicleType_VersionStructure, BigDecimal> getter, BiConsumer<VehicleType_VersionStructure, BigDecimal> setter) {
        return new Property(key,
                vt -> getter.apply(vt) == null ? null : getter.apply(vt).toPlainString(),
                (vt, v) -> setter.accept(vt, v == null ? null : new BigDecimal(v)));
    }
}
