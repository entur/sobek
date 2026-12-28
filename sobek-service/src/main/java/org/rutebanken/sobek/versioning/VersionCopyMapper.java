package org.rutebanken.sobek.versioning;

import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import org.mapstruct.SubclassMapping;
import org.rutebanken.sobek.model.DataManagedObjectStructure;
import org.rutebanken.sobek.model.ValidBetween;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.model.image.ImageType;
import org.rutebanken.sobek.model.vehicle.CompoundTrain;
import org.rutebanken.sobek.model.vehicle.DeckPlan;
import org.rutebanken.sobek.model.vehicle.Fleet;
import org.rutebanken.sobek.model.vehicle.PassengerCapacity;
import org.rutebanken.sobek.model.vehicle.Train;
import org.rutebanken.sobek.model.vehicle.TrainElement;
import org.rutebanken.sobek.model.vehicle.TrainComponent;
import org.rutebanken.sobek.model.vehicle.TrainInCompoundTrain;
import org.rutebanken.sobek.model.vehicle.Vehicle;
import org.rutebanken.sobek.model.vehicle.VehicleType;
import org.rutebanken.sobek.netex.mapping.config.SobekMapperConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Mapper(
        config = SobekMapperConfig.class)
public interface VersionCopyMapper {

    /** The transport type is not copied: the copy keeps referring to the same (possibly Train or CompoundTrain) row. */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "transportType", ignore = true)
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    Vehicle copy(Vehicle source);

    /**
     * Copies the vehicle type as the same subtype as the source. Without the subclass mappings, a Train or
     * CompoundTrain would be sliced into a plain VehicleType and lose its components.
     */
    @SubclassMapping(source = Train.class, target = Train.class)
    @SubclassMapping(source = CompoundTrain.class, target = CompoundTrain.class)
    @SubclassMapping(source = TrainElement.class, target = TrainElement.class)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    VehicleType copy(VehicleType source);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "vehicles", ignore = true)
    @Mapping(target = "components", qualifiedByName = "copyTrainComponents")
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    Train copy(Train source);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "vehicles", ignore = true)
    @Mapping(target = "components", qualifiedByName = "copyTrainInCompoundTrains")
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    CompoundTrain copy(CompoundTrain source);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "vehicles", ignore = true)
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    TrainElement copy(TrainElement source);

    /** A copied component places the same train element as the original: only the owner is versioned. */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "trainElement", qualifiedByName = "sameTrainElement")
    TrainComponent copy(TrainComponent source);

    /** A copied component points at the same train as the original: only the owner is versioned. */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "train", qualifiedByName = "sameTrain")
    TrainInCompoundTrain copy(TrainInCompoundTrain source);

    /**
     * MapStruct copies a list of an unchanged element type as a list of the same elements. The components belong to
     * one version of their owner, so each version needs its own component rows.
     */
    @Named("copyTrainComponents")
    default List<TrainComponent> copyTrainComponents(List<TrainComponent> components) {
        return components == null ? null : components.stream().map(this::copy).collect(Collectors.toCollection(ArrayList::new));
    }

    @Named("copyTrainInCompoundTrains")
    default List<TrainInCompoundTrain> copyTrainInCompoundTrains(List<TrainInCompoundTrain> components) {
        return components == null ? null : components.stream().map(this::copy).collect(Collectors.toCollection(ArrayList::new));
    }

    @Named("sameTrainElement")
    default TrainElement sameTrainElement(TrainElement trainElement) {
        return trainElement;
    }

    @Named("sameTrain")
    default Train sameTrain(Train train) {
        return train;
    }

    /**
     * A new version of a fleet has the same members and transport types as the previous one: the references are to the
     * same rows, and the vehicles and vehicle types are not copied. The lists are new, as each version has its own rows
     * in the join tables.
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    @Mapping(target = "sharingChanged", ignore = true)
    @Mapping(target = "members", qualifiedByName = "sameVehicles")
    @Mapping(target = "transportTypes", qualifiedByName = "sameVehicleTypes")
    Fleet copy(Fleet source);

    /**
     * What a version must not share with the previous one. The key values are rows of their own, one per version of the
     * object (the join table has a unique key value), so every object that has them gets copies, not the same rows.
     */
    @AfterMapping
    default void copyKeyValues(DataManagedObjectStructure source, @MappingTarget DataManagedObjectStructure target) {
        target.clearKeyValues();
        source.getKeyValues().forEach(keyValue -> target.addKeyValue(keyValue.getKey(), keyValue.getValue()));
    }

    /**
     * The validity is changed in place when the previous version is terminated, so a shared one would terminate the new
     * version too.
     */
    @AfterMapping
    default void copyValidity(Fleet source, @MappingTarget Fleet target) {
        if (source.getValidBetween() != null) {
            target.setValidBetween(new ValidBetween(source.getValidBetween().getFromDate(), source.getValidBetween().getToDate()));
        }
    }

    @Named("sameVehicles")
    default List<Vehicle> sameVehicles(List<Vehicle> vehicles) {
        return vehicles == null ? new ArrayList<>() : new ArrayList<>(vehicles);
    }

    @Named("sameVehicleTypes")
    default List<VehicleType> sameVehicleTypes(List<VehicleType> vehicleTypes) {
        return vehicleTypes == null ? new ArrayList<>() : new ArrayList<>(vehicleTypes);
    }

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    DeckPlan copy(DeckPlan source);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    ImageType copy(ImageType source);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    Image copy(Image source);

    @AfterMapping
    default void copyValidity(ImageType source, @MappingTarget ImageType target) {
        copyValidityOf(source, target);
    }

    @AfterMapping
    default void copyValidity(Image source, @MappingTarget Image target) {
        copyValidityOf(source, target);
    }

    private void copyValidityOf(org.rutebanken.sobek.model.EntityInVersionStructure source, org.rutebanken.sobek.model.EntityInVersionStructure target) {
        if (source.getValidBetween() != null) {
            target.setValidBetween(new ValidBetween(source.getValidBetween().getFromDate(), source.getValidBetween().getToDate()));
        }
    }

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "keyValues", ignore = true) // Copied in @AfterMapping: a key value belongs to one version
    PassengerCapacity copy(PassengerCapacity source);
}
