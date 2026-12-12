-- READ ONLY preflight for the unique assignment complaint index.
-- Run against the target database before any migration. Returns only duplicate complaint IDs/counts.
SELECT "ComplaintId", COUNT(*) AS assignment_count
FROM "Assignments"
GROUP BY "ComplaintId"
HAVING COUNT(*) > 1
ORDER BY "ComplaintId";

-- Expected safe result: zero rows. This script does not modify data.
