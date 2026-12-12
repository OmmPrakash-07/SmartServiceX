-- Read only inventory for Flyway baseline review. Run against the existing target database.
SELECT table_name, column_name, data_type, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = current_schema()
  AND table_name IN ('users', 'complaints', 'password_reset_tokens')
ORDER BY table_name, ordinal_position;

SELECT schemaname, tablename, indexname, indexdef
FROM pg_indexes
WHERE schemaname = current_schema()
  AND tablename IN ('users', 'complaints', 'password_reset_tokens')
ORDER BY tablename, indexname;
