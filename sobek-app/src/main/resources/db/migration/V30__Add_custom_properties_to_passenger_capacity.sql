-- Custom property of a passenger capacity: native in Sobek, key value in NeTEx.
ALTER TABLE passenger_capacity
    ADD maximum_capacity NUMERIC(38,0);
