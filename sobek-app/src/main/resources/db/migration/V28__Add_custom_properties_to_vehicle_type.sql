-- Custom properties of a vehicle type: native in Sobek, key values in NeTEx. Trains, compound trains and train
-- elements are in the same table (single table inheritance).
ALTER TABLE vehicle_type
    ADD draft DECIMAL;

ALTER TABLE vehicle_type
    ADD navigation_area_class VARCHAR(255);

ALTER TABLE vehicle_type
    ADD truck_capacity INTEGER;

ALTER TABLE vehicle_type
    ADD small_vehicle_capacity INTEGER;

ALTER TABLE vehicle_type
    ADD bus_class VARCHAR(255);

ALTER TABLE vehicle_type
    ADD max_axle_load DECIMAL;

ALTER TABLE vehicle_type
    ADD max_cargo_weight DECIMAL;
