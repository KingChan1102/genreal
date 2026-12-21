-- Hibernate assigns UUIDs before inserting new records. Existing IDs and defaults remain valid.
GRANT INSERT (id) ON customers TO genreal_app;
GRANT INSERT (id) ON accounts TO genreal_app;
GRANT INSERT (id) ON transactions TO genreal_app;
