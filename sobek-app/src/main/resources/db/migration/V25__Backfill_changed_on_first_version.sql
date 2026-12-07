-- A first version now has "changed" set to the time it was created, as a new version always has had.
-- Backfill the versions that were saved before that, in every table that has both columns (the tables are found
-- rather than listed, as a list would go stale when a table is dropped or renamed).
DO
$$
    DECLARE
        t RECORD;
    BEGIN
        FOR t IN
            SELECT c.table_schema, c.table_name
            FROM information_schema.columns c
                     JOIN information_schema.tables tb
                          ON tb.table_schema = c.table_schema AND tb.table_name = c.table_name AND tb.table_type = 'BASE TABLE'
            WHERE c.table_schema = current_schema()
              AND c.column_name = 'created'
              AND EXISTS (SELECT 1
                          FROM information_schema.columns c2
                          WHERE c2.table_schema = c.table_schema
                            AND c2.table_name = c.table_name
                            AND c2.column_name = 'changed')
            LOOP
                EXECUTE format('UPDATE %I.%I SET changed = created WHERE changed IS NULL AND created IS NOT NULL',
                               t.table_schema, t.table_name);
            END LOOP;
    END
$$;
