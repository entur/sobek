package org.rutebanken.sobek.model;

public final class CustomKeyValueTypes {

    private CustomKeyValueTypes() {
        // Prevent instantiation
    }
    public static final String ORIGINAL_ID_KEY = "imported-id";
    public static final String MERGED_ID_KEY = "merged-id";

    /** The key of the key value that the contract number of a fleet is in, in NeTEx. */
    public static final String CONTRACT_NUMBER_KEY = "contract-number";

    /** The key of the key value that the kind (PHYSICAL or CONTRACTUAL) of a fleet is in, in NeTEx. */
    public static final String FLEET_KIND_KEY = "fleet-kind";

    /**
     * The keys that the environmental properties of a vehicle type have in the key list in NeTEx. In Sobek they are
     * columns of the vehicle type, and must never be key values: an export would then have the key twice.
     */
    public static final java.util.Set<String> ENVIRONMENTAL_KEYS = java.util.Set.of(
            "FormDragCoefficient", "RollResistanceCoefficient", "MaximumEngineEffectKW", "HybridCategory");

}
