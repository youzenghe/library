CREATE DATABASE IF NOT EXISTS library;



-- Flume 无法直接生成 ORC，因此先以 TextFile 格式写入原始暂存表。
CREATE EXTERNAL TABLE IF NOT EXISTS library.ods_library_raw (
    user_id INT,
    book_id STRING,
    book_name STRING,
    stock_qty INT,
    category STRING,
    rating INT,
    status STRING
)
PARTITIONED BY (dt STRING, hour STRING)
ROW FORMAT DELIMITED
FIELDS TERMINATED BY '\t'
STORED AS TEXTFILE
LOCATION '/user/hive/warehouse/library.db/ods_library_raw';

-- 清洗后的正式 ODS 表，保持约定路径 /user/hive/warehouse/library.db/ods_library。
CREATE EXTERNAL TABLE IF NOT EXISTS library.ods_library (
    user_id INT,
    book_id STRING,
    book_name STRING,
    stock_qty INT,
    category STRING,
    rating INT,
    status STRING
)
PARTITIONED BY (dt STRING, hour STRING)
STORED AS ORC
LOCATION '/user/hive/warehouse/library.db/ods_library';

-- 四列长表：metric / biz_key / biz_value / stat_time，供 Sqoop 导出到 MySQL。
CREATE TABLE IF NOT EXISTS library.ads_library_stats (
    metric STRING,
    biz_key STRING,
    biz_value DOUBLE,
    stat_time STRING
)
ROW FORMAT DELIMITED
FIELDS TERMINATED BY '\t'
STORED AS TEXTFILE;
