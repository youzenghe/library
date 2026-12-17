SET hive.exec.dynamic.partition = true;
SET hive.exec.dynamic.partition.mode = nonstrict;



INSERT OVERWRITE TABLE library.ods_library
PARTITION (dt = '${biz_date}', hour)
SELECT
    user_id,
    book_id,
    book_name,
    stock_qty,
    category,
    rating,
    status,
    hour
FROM library.ods_library_raw
WHERE dt = '${biz_date}'
  AND hour <= '${closed_hour}'
  AND status IN ('A', 'B')
  AND user_id BETWEEN 1 AND 2000
  AND stock_qty >= 0
  AND rating IN (0, 50, 100);
