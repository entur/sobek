package org.rutebanken.sobek.rest.graphql;

import org.hibernate.Hibernate;
import org.rutebanken.sobek.model.vehicle.CompoundTrain;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.model.vehicle.Fleet;
import org.rutebanken.sobek.model.vehicle.Vehicle;
import org.rutebanken.sobek.repository.FleetRepository;
import org.rutebanken.sobek.repository.VehicleTypeRepository;
import org.rutebanken.sobek.model.vehicle.Train;
import org.rutebanken.sobek.model.vehicle.TrainComponent;
import org.rutebanken.sobek.model.vehicle.TrainElement;
import org.rutebanken.sobek.model.vehicle.TrainElementTypeEnumeration;
import org.rutebanken.sobek.model.vehicle.TrainInCompoundTrain;
import org.rutebanken.sobek.model.vehicle.TrainSizeEnumeration;
import org.rutebanken.sobek.model.vehicle.VehicleType;
import java.util.List;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;
import org.rutebanken.sobek.rest.graphql.fetchers.*;
import org.rutebanken.sobek.model.DataManagedObjectStructure;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * GraphQL Query Controller for Sobek Vehicle Register
 */
@Controller
public class QueryController {

    private final VehicleFetcher vehicleFetcher;
    private final FleetFetcher fleetFetcher;
    private final FleetRepository fleetRepository;
    private final ImageTypeFetcher imageTypeFetcher;
    private final ImageFetcher imageFetcher;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final VehicleTypeFetcher vehicleTypeFetcher;
    private final DeckPlanFetcher deckPlanFetcher;
    private final OrganisationFetcher organisationFetcher;
    private final CodeValueFetcher codeValueFetcher;
    private final VehicleTypeDeckPlanFetcher vehicleTypeDeckPlanFetcher;
    private final AuthorizationService authorizationService;

    public QueryController(
        VehicleFetcher vehicleFetcher,
        FleetFetcher fleetFetcher,
        FleetRepository fleetRepository,
        ImageTypeFetcher imageTypeFetcher,
        ImageFetcher imageFetcher,
        VehicleTypeRepository vehicleTypeRepository,
        VehicleTypeFetcher vehicleTypeFetcher,
        DeckPlanFetcher deckPlanFetcher,
        OrganisationFetcher organisationFetcher, CodeValueFetcher codeValueFetcher,
        VehicleTypeDeckPlanFetcher vehicleTypeDeckPlanFetcher,
        AuthorizationService authorizationService) {
        this.vehicleFetcher = vehicleFetcher;
        this.fleetFetcher = fleetFetcher;
        this.fleetRepository = fleetRepository;
        this.imageTypeFetcher = imageTypeFetcher;
        this.imageFetcher = imageFetcher;
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.vehicleTypeFetcher = vehicleTypeFetcher;
        this.deckPlanFetcher = deckPlanFetcher;
        this.organisationFetcher = organisationFetcher;
        this.codeValueFetcher = codeValueFetcher;
        this.vehicleTypeDeckPlanFetcher = vehicleTypeDeckPlanFetcher;
        this.authorizationService = authorizationService;
    }

    // Query mappings
    @QueryMapping
    @Transactional(readOnly = true)  // Single transaction for entire query
    public Object vehicles(@Argument Map<String, Object> filter, @Argument Integer page, @Argument Integer size) throws Exception {
        graphql.schema.DataFetchingEnvironment env = createEnvironment(filter, page, size);
        return vehicleFetcher.get(env);
    }

    @QueryMapping
    @Transactional(readOnly = true)  // Single transaction for entire query
    public Object fleets(@Argument Map<String, Object> filter, @Argument Integer page, @Argument Integer size) {
        graphql.schema.DataFetchingEnvironment env = createEnvironment(filter, page, size);
        return fleetFetcher.get(env);
    }

    @QueryMapping
    @Transactional(readOnly = true)  // Single transaction for entire query
    public Object imageTypes(@Argument Map<String, Object> filter, @Argument Integer page, @Argument Integer size) {
        graphql.schema.DataFetchingEnvironment env = createEnvironment(filter, page, size);
        return imageTypeFetcher.get(env);
    }

    @QueryMapping
    @Transactional(readOnly = true)  // Single transaction for entire query
    public Object images(@Argument Map<String, Object> filter, @Argument Integer page, @Argument Integer size) {
        graphql.schema.DataFetchingEnvironment env = createEnvironment(filter, page, size);
        return imageFetcher.get(env);
    }

    @QueryMapping
    @Transactional(readOnly = true)  // Single transaction for entire query
    public Image usedImage(@Argument String imageTypeRef, @Argument String dataOwnerRef) {
        return imageFetcher.usedImage(imageTypeRef, dataOwnerRef);
    }

    @QueryMapping
    @Transactional(readOnly = true)  // Single transaction for entire query
    public Object vehicleTypes(@Argument Map<String, Object> filter, @Argument Integer page, @Argument Integer size)  {
        graphql.schema.DataFetchingEnvironment env = createEnvironment(filter, page, size);
        return vehicleTypeFetcher.get(env);
    }

    @QueryMapping
    @Transactional(readOnly = true)  // Single transaction for entire query
    public Object deckPlans(@Argument Map<String, Object> filter, @Argument Integer page, @Argument Integer size) {
        graphql.schema.DataFetchingEnvironment env = createEnvironment(filter, page, size);
        return deckPlanFetcher.get(env);
    }

    @QueryMapping
    @Transactional(readOnly = true)  // Single transaction for entire query
    public Object organisations(@Argument Map<String, Object> filter, @Argument Integer page, @Argument Integer size)  {
        graphql.schema.DataFetchingEnvironment env = createEnvironment(filter, page, size);
        return organisationFetcher.get(env);
    }

    @QueryMapping
    @Transactional(readOnly = true)  // Single transaction for entire query
    public Object codeValues(@Argument Map<String, Object> filter, @Argument Integer page, @Argument Integer size)  {
        graphql.schema.DataFetchingEnvironment env = createEnvironment(filter, page, size);
        return codeValueFetcher.get(env);
    }

    @SchemaMapping(typeName = "VehicleType", field = "deckPlan")
    public Object vehicleTypeDeckPlan(Object source)  {
        graphql.schema.DataFetchingEnvironment env = createFieldEnvironment(source);
        return vehicleTypeDeckPlanFetcher.get(env);
    }

    // The fields of trains and compound trains. The source can be a lazy proxy, whose class does not say what it is.
    @SchemaMapping(typeName = "VehicleType", field = "subtype")
    public VehicleTypeSubtype vehicleTypeSubtype(VehicleType source) {
        return VehicleTypeSubtype.of(source);
    }

    @SchemaMapping(typeName = "VehicleType", field = "numberOfCars")
    public Integer vehicleTypeNumberOfCars(VehicleType source) {
        return Hibernate.unproxy(source) instanceof Train train ? train.getNumberOfCars() : null;
    }

    @SchemaMapping(typeName = "VehicleType", field = "trainSizeType")
    public TrainSizeEnumeration vehicleTypeTrainSizeType(VehicleType source) {
        return Hibernate.unproxy(source) instanceof Train train ? train.getTrainSizeType() : null;
    }

    @SchemaMapping(typeName = "VehicleType", field = "trainElementType")
    public TrainElementTypeEnumeration vehicleTypeTrainElementType(VehicleType source) {
        return Hibernate.unproxy(source) instanceof TrainElement element ? element.getTrainElementType() : null;
    }

    @SchemaMapping(typeName = "VehicleType", field = "trainComponents")
    public List<TrainComponent> vehicleTypeTrainComponents(VehicleType source) {
        return Hibernate.unproxy(source) instanceof Train train ? train.getComponents() : null;
    }

    @SchemaMapping(typeName = "VehicleType", field = "compoundTrainComponents")
    public List<TrainInCompoundTrain> vehicleTypeCompoundTrainComponents(VehicleType source) {
        return Hibernate.unproxy(source) instanceof CompoundTrain compoundTrain ? compoundTrain.getComponents() : null;
    }

    @SchemaMapping(typeName = "VehicleType", field = "changedBy")
    public String vehicleTypeChangedBy(Object source) {
        return getChangedBy(source);
    }

    // Field mappings for Vehicle
    @SchemaMapping(typeName = "Vehicle", field = "changedBy")
    public String vehicleChangedBy(Object source) {
        return getChangedBy(source);
    }

    // Field mappings for VehicleTypeVehicle
    @SchemaMapping(typeName = "VehicleTypeVehicle", field = "changedBy")
    public String vehicleTypeVehicleChangedBy(Object source) {
        return getChangedBy(source);
    }

    // The fleets of a vehicle and of a vehicle type. They are read after the query that found the parent has ended,
    // so they have a transaction of their own. A fleet has the data owner of its vehicles and vehicle types, but the
    // parent can be seen through a shared fleet, so the fleets are limited to the ones that the user may see.
    @SchemaMapping(typeName = "Vehicle", field = "fleets")
    @Transactional(readOnly = true)
    public List<Fleet> vehicleFleets(Vehicle source) {
        return visibleFleets(fleetRepository.findCurrentWithMember(source.getNetexId()));
    }

    @SchemaMapping(typeName = "VehicleType", field = "fleets")
    @Transactional(readOnly = true)
    public List<Fleet> vehicleTypeFleets(VehicleType source) {
        return visibleFleets(fleetRepository.findCurrentWithTransportType(source.getNetexId()));
    }

    /**
     * A vehicle or a vehicle type of another organisation can be seen because a fleet of it is shared, and its other fleets
     * are not: only the fleets that the user may see are given.
     */
    private List<Fleet> visibleFleets(List<Fleet> fleets) {
        return fleets.stream().filter(authorizationService::canViewFleet).toList();
    }

    // The vehicles of a vehicle type, whichever way the type was reached: from the vehicle types query, from a vehicle, or from
    // a fleet that is shared (where the type is the owner's, and its other vehicles must not be seen). They are the ones in use
    // now that the user may see: the vehicles of the user's organisations, and the ones in a fleet that is shared with them.
    @SchemaMapping(typeName = "VehicleType", field = "vehicles")
    @Transactional(readOnly = true)
    public List<Vehicle> vehicleTypeVehicles(VehicleType source) {
        return vehicleTypeRepository.findCurrentVehiclesVisibleTo(source.getId(), authorizationService.getOrganisationRefsUserCanView());
    }

    // Field mappings for Fleet
    @SchemaMapping(typeName = "Fleet", field = "changedBy")
    public String fleetChangedBy(Object source) {
        return getChangedBy(source);
    }

    // Field mappings for ImageType and Image
    @SchemaMapping(typeName = "ImageType", field = "changedBy")
    public String imageTypeChangedBy(Object source) {
        return getChangedBy(source);
    }

    @SchemaMapping(typeName = "Image", field = "changedBy")
    public String imageChangedBy(Object source) {
        return getChangedBy(source);
    }

    // Field mappings for DeckPlan
    @SchemaMapping(typeName = "DeckPlan", field = "changedBy")
    public String deckPlanChangedBy(Object source) {
        return getChangedBy(source);
    }

    private String getChangedBy(Object source) {
        if (source instanceof DataManagedObjectStructure dmo && !authorizationService.isGuest()) {
            return dmo.getChangedBy();
        }
        return null;
    }

    private graphql.schema.DataFetchingEnvironment createEnvironment(
            Map<String, Object> filter,
            Integer page,
            Integer size) {
        Map<String, Object> arguments = new java.util.HashMap<>();
        if (filter != null) {
            arguments.put("filter", filter);
        }
        if (page != null) {
            arguments.put("page", page);
        }
        if (size != null) {
            arguments.put("size", size);
        }

        return graphql.schema.DataFetchingEnvironmentImpl.newDataFetchingEnvironment()
                .arguments(arguments)
                .build();
    }

    private graphql.schema.DataFetchingEnvironment createFieldEnvironment(Object source) {
        return graphql.schema.DataFetchingEnvironmentImpl.newDataFetchingEnvironment()
                .source(source)
                .build();
    }
}