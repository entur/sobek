-- Custom properties of a vehicle: native in Sobek, key values in NeTEx.
ALTER TABLE vehicle
    ADD lifecycle_status VARCHAR(255);

ALTER TABLE vehicle
    ADD mmsi VARCHAR(255);

ALTER TABLE vehicle
    ADD phone VARCHAR(255);
