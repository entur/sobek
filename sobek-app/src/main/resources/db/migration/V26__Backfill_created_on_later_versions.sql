-- "created" is when an object was first saved, so every version of it has the same one. New versions were saved without
-- it, which left every version after the first with it null. Give them the created of the first version of the object.
-- It is done in every table that has netex_id, version and created (the tables are found rather than listed, as a list
-- would go stale when a table is dropped or renamed).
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
              AND (SELECT COUNT(*)
                   FROM information_schema.columns c2
                   WHERE c2.table_schema = c.table_schema
                     AND c2.table_name = c.table_name
                     AND c2.column_name IN ('netex_id', 'version')) = 2
            LOOP
                EXECUTE format('UPDATE %1$I.%2$I t SET created = first.created
                                FROM (SELECT DISTINCT ON (netex_id) netex_id, created
                                      FROM %1$I.%2$I
                                      WHERE created IS NOT NULL
                                      ORDER BY netex_id, version) first
                                WHERE t.created IS NULL AND t.netex_id = first.netex_id',
                               t.table_schema, t.table_name);
            END LOOP;
    END
$$;
