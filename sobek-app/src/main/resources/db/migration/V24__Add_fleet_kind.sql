ALTER TABLE fleet
    ADD fleet_kind VARCHAR(255);

-- Until now a fleet could only be made of physical vehicle types, so all existing fleets are physical
UPDATE fleet
SET fleet_kind = 'PHYSICAL';

ALTER TABLE fleet
    ALTER COLUMN fleet_kind SET NOT NULL;
