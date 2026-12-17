SET hive.exec.mode.local.auto = true;
SET hive.exec.mode.local.auto.input.files.max = 32;
SET mapreduce.task.io.sort.mb = 32;
SET hive.exec.compress.output = false;



INSERT OVERWRITE TABLE library.ads_library_stats
SELECT
    'overview' AS metric,
    'stock' AS biz_key,
    CAST(COALESCE(SUM(CASE WHEN status = 'B' THEN 1 ELSE 0 END), 0) AS DOUBLE) AS biz_value,
    '${batch_end_time}' AS stat_time
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
UNION ALL
SELECT
    'overview',
    'borrowed',
    CAST(COALESCE(SUM(CASE WHEN status = 'A' THEN 1 ELSE 0 END), 0) AS DOUBLE),
    '${batch_end_time}'
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
UNION ALL
SELECT
    'overview',
    'total',
    CAST(COUNT(*) AS DOUBLE),
    '${batch_end_time}'
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
UNION ALL
SELECT
    'overview',
    'book_count',
    CAST(COUNT(DISTINCT book_id) AS DOUBLE),
    '${batch_end_time}'
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
UNION ALL
SELECT
    'overview',
    'borrow_rate',
    CAST(
        CASE
            WHEN COUNT(*) = 0 THEN 0.0
            ELSE ROUND(SUM(CASE WHEN status = 'A' THEN 1 ELSE 0 END) * 100.0 / COUNT(*), 2)
        END AS DOUBLE
    ),
    '${batch_end_time}'
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
UNION ALL
SELECT
    'category',
    category,
    CAST(COUNT(*) AS DOUBLE),
    '${batch_end_time}'
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
GROUP BY category
UNION ALL
SELECT
    'book_info',
    CONCAT(book_id, '|', book_name, '|', category),
    CAST(MAX(stock_qty) AS DOUBLE),
    '${batch_end_time}'
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
GROUP BY book_id, book_name, category
UNION ALL
SELECT
    'book_total',
    book_id,
    CAST(COUNT(*) AS DOUBLE),
    '${batch_end_time}'
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
GROUP BY book_id
UNION ALL
SELECT
    'book_status',
    CONCAT(book_id, '_stock'),
    CAST(COALESCE(SUM(CASE WHEN status = 'B' THEN 1 ELSE 0 END), 0) AS DOUBLE),
    '${batch_end_time}'
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
GROUP BY book_id
UNION ALL
SELECT
    'book_status',
    CONCAT(book_id, '_borrowed'),
    CAST(COALESCE(SUM(CASE WHEN status = 'A' THEN 1 ELSE 0 END), 0) AS DOUBLE),
    '${batch_end_time}'
FROM (
    SELECT user_id, book_id, book_name, stock_qty, category, rating, status
    FROM library.ods_library
    WHERE dt = '${biz_date}'
      AND hour <= '${closed_hour}'
      AND user_id BETWEEN 1 AND 2000
      AND stock_qty >= 0
      AND rating IN (0, 50, 100)
      AND status IN ('A', 'B')
) cleaned
GROUP BY book_id;
