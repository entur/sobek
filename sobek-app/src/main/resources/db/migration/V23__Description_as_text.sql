-- A description is free text and was limited to 255 (some to 4000) characters. TEXT has no limit and, in PostgreSQL,
-- the same storage as varchar, so this changes the column definition only and does not rewrite the tables.
ALTER TABLE deck ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE deck_level ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE deck_plan ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE deck_space ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE equipment ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE fleet ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE locatable_spot ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE passenger_entrance ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE spot_affinity ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE train_component ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE train_in_compound_train ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE vehicle ALTER COLUMN description_value TYPE TEXT;
ALTER TABLE vehicle_type ALTER COLUMN description_value TYPE TEXT;
