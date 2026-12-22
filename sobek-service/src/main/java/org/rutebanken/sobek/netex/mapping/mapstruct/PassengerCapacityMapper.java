package org.rutebanken.sobek.netex.mapping.mapstruct;

import org.mapstruct.*;
import org.rutebanken.sobek.model.vehicle.PassengerCapacityCustomProperties;
import org.rutebanken.sobek.netex.mapping.NetexMappingException;
import org.rutebanken.sobek.netex.mapping.config.SobekMapperConfig;
import org.rutebanken.sobek.netex.mapping.context.MappingContext;
import org.rutebanken.sobek.netex.util.KeyValuesHelper;

import java.util.function.Function;

/**
 * MapStruct mapper for SchematicMap.
 * Handles mapping between NeTEx SchematicMap and Sobek SchematicMap entity.
 */
@Mapper(
        config = SobekMapperConfig.class,
        uses = { DataManagedObjectStructureMapper.class, EntityInVersionMapper.class}
)
public interface PassengerCapacityMapper {
    /**
     * Maps from NeTEx to Sobek entity.
     */
    @DataManagedObjectStructureMapper.ToSobekMappings
    org.rutebanken.sobek.model.vehicle.PassengerCapacity mapPassengerCapacityToSobek(
            org.entur.netex2.model.PassengerCapacityStructure source,
            @Context MappingContext context
    );

    /**
     * Maps from Sobek entity back to NeTEx SchematicMap.
     */
    @DataManagedObjectStructureMapper.ToNetexMappings
    org.entur.netex2.model.PassengerCapacityStructure mapPassengerCapacityToNetex(
            org.rutebanken.sobek.model.vehicle.PassengerCapacity source,
            @Context MappingContext context
    );

    /**
     * Updates an existing Sobek entity from NeTEx structure.
     */
    @DataManagedObjectStructureMapper.ToSobekMappings
    void updateSobekFromNetex(
            org.entur.netex2.model.PassengerCapacityStructure source,
            @MappingTarget org.rutebanken.sobek.model.vehicle.PassengerCapacity target,
            @Context MappingContext context
    );

    /**
     * After mapping from NeTEx to Sobek: the custom properties are key values in NeTEx and fields in Sobek.
     */
    @AfterMapping
    default void afterMapToSobek(
            org.entur.netex2.model.PassengerCapacityStructure source,
            @MappingTarget org.rutebanken.sobek.model.vehicle.PassengerCapacity target,
            @Context MappingContext context
    ) {
        for (var property : PassengerCapacityCustomProperties.ALL) {
            KeyValuesHelper.SetFromKeyValues(property.key(), source.getKeyList(), Function.identity(), value -> {
                try {
                    property.fromKeyValue().accept(target, value);
                } catch (RuntimeException e) {
                    throw new NetexMappingException("The key value " + property.key() + " of passenger capacity " + source.getId() + " is not valid: '" + value + "'", e);
                }
            });
        }
    }

    /**
     * After mapping from Sobek to NeTEx: the custom properties are written as key values.
     */
    @AfterMapping
    default void afterMapToNetex(
            org.rutebanken.sobek.model.vehicle.PassengerCapacity source,
            @MappingTarget org.entur.netex2.model.PassengerCapacityStructure target,
            @Context MappingContext context
    ) {
        for (var property : PassengerCapacityCustomProperties.ALL) {
            KeyValuesHelper.SetToKeyValues(target, property.key(), property.toKeyValue().apply(source));
        }
    }
}
