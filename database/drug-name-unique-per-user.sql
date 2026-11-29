-- Drug names must be unique per user, not globally (MariaDB).
--
-- The production database (dump of 2025-11-25) already has the correct constraint
-- `unique_drug_per_user (name, user_name)`. Run this script on any other database
-- (e.g. medmanagementdb_dev) that was created while Drug.name was still
-- annotated with @Column(unique = true).

-- 1. Find a global unique index that covers only the `name` column.
--    Hibernate generated its name (e.g. `UK_...`), so it differs per database.
SELECT INDEX_NAME
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'drugs'
  AND NON_UNIQUE = 0
  AND INDEX_NAME <> 'PRIMARY'
GROUP BY INDEX_NAME
HAVING GROUP_CONCAT(COLUMN_NAME) = 'name';

-- 2. If step 1 returned an index, drop it (replace <index_name>):
-- ALTER TABLE drugs DROP INDEX <index_name>;

-- 3. Add the per-user constraint if it does not exist yet.
ALTER TABLE drugs ADD UNIQUE INDEX IF NOT EXISTS unique_drug_per_user (name, user_name);
