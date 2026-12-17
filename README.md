# Library Information Statistical System（图书馆信息统计系统 · 准实时）

本项目围绕图书馆馆藏流转场景，构建了一套端到端的**大数据准实时采集、清洗、分析与可视化统计系统**。系统通过 Java 随机数据生成器模拟馆藏借还事件，经由 Kafka、Flume、HDFS、Hive、Sqoop 完成准实时数据落盘、数仓清洗汇总与快照导出，再由 Spring Boot Web 应用读取 MySQL 汇总结果，结合 ECharts 呈现多维度交互式统计看板。

---

## 一、整体架构与数据链路

```text
Java Producer ──▶ Kafka (library) ──▶ Flume (过滤结束标记) ──▶ HDFS (dt/hour 分区)
                                                                       │
                                                                       ▼
Web 看板 (ECharts) ◀── Spring Boot REST API ◀── MySQL ◀── Sqoop ◀── Hive (ODS ORC → ADS 长表)
```

- **采集与计算解耦**：Web 层仅查询 MySQL 中的聚合快照表 `library_stats`，不直接访问 Kafka、HDFS 或 Hive，保证页面响应速度与系统稳定性。
- **准实时更新机制**：Producer 按批次推送数据，Flume 自动按批次/空闲时间滚动落盘 HDFS；Hive 清洗汇总生成新批次快照后，由 Sqoop 追加写入 MySQL；前端每 10 秒轮询检测最新 `stat_time`，新批次到达即自动刷新看板并展示与上一批次的环比变化。

---

## 二、核心技术栈

| 分层 | 核心技术 / 版本 | 主要职责 |
| --- | --- | --- |
| **数据采集** | Java 17、`kafka-clients`、Apache Kafka 3.4.0 | 模拟 7 列馆藏借还 TSV 记录，按批（250 条 + `__BATCH_END__`）推送至 `library` 主题 |
| **流式接入** | Apache Flume 1.11.0（Kafka Source + Regex Filter + Memory Channel + HDFS Sink） | 消费 Kafka 消息，正则过滤 `__BATCH_END__`，按 `dt=yyyy-MM-dd/hour=HH` 分区写入 HDFS |
| **分布式存储** | Apache Hadoop / HDFS 3.3.0、YARN 3.3.0 | 存放原始 TSV 分区数据、清洗后的 ORC 数仓数据及 ADS 导出文件 |
| **数仓与分析** | Apache Hive（TextFile + ORC） | 执行无效数据过滤清洗、分区元数据修复（`MSCK REPAIR`）与多指标汇总，输出四列长表 |
| **数据迁移** | Apache Sqoop 1.4.7 | 将 Hive `ads_library_stats` 整表按批次追加导出至 MySQL `library_stats` |
| **关系型存储** | MySQL 8 / InnoDB（`utf8mb4`） | 存储注册账号（`users`）与各批次统计快照（`library_stats`） |
| **后端服务** | Spring Boot 3.5.16、Spring MVC、Spring Security、Spring JDBC、Bean Validation | 提供 RESTful 统计查询接口、Session 认证、BCrypt 密码加密、CSRF 校验与统一异常处理 |
| **前端可视化** | HTML5、CSS3、原生 ES6 JavaScript、ECharts 5.6.0（本地 WebJar） | 实现登录/注册页与统计看板（卡片指标、饼图、水平条形图、环形图、检索分页） |
| **构建与测试** | Maven 3.9+、JUnit 5、Spring Boot Test、MockMvc、H2（测试库） | 自动化构建打包及 13 项接口、安全、数据生成单元测试 |

---

## 三、核心功能模块与统计口径

### 1. 数据采集模块（Producer + Kafka）
- **7 列原始字段**（Tab `\t` 拼接）：`user_id`（1～2000）、`book_id`（`B0001`～`B0020`）、`book_name`、`stock_qty`（库存量 ≥ 0）、`category`（7 大类别）、`rating`（`100 / 50 / 0`）、`status`（`B` 归还在库 / `A` 出借）。
- **批次协议**：默认每 1 秒发送 1 条，每批 250 条记录，批次末尾发送 `__BATCH_END__` 标记；支持幂等发送（`acks=all`、`enable.idempotence=true`）与离线 TSV 导出验证。

### 2. 数据接入与数仓分析模块（Flume + Hive）
- **表分层设计**：
  - `library.ods_library_raw`（外部表、TextFile、`dt/hour` 分区）：接收 Flume 实时写入的原始 TSV，规避 Flume HDFS Sink 无法直接生成 ORC 的兼容性限制。
  - `library.ods_library`（外部表、ORC、`dt/hour` 分区）：由 Hive 清洗过滤后动态分区写入。
  - `library.ads_library_stats`（TextFile、Tab 分隔）：四列长表（`metric`, `biz_key`, `biz_value`, `stat_time`），供 Sqoop 导出。
- **数据清洗规则**：仅保留 `status IN ('A', 'B')`、`user_id BETWEEN 1 AND 2000`、`stock_qty >= 0`、`rating IN (0, 50, 100)` 的有效记录；每次分析前自动执行 `MSCK REPAIR TABLE` 刷新分区。
- **ADS 指标映射**：

| `metric` | `biz_key` | 统计口径 |
| --- | --- | --- |
| `overview` | `stock` / `borrowed` / `total` / `book_count` / `borrow_rate` | 在库记录数（`B`）、出借记录数（`A`）、有效总记录数、去重书目数、出借率（`A ÷ total × 100%`） |
| `category` | 类别名称 | 按类别分组统计有效记录数（输出全量类别，由 Web 聚合前 5 类与“其他”并展示类别总数） |
| `book_info` | `book_id\|book_name\|category` | 书目基础信息与库存量（`MAX(stock_qty)`） |
| `book_total` | `book_id` | 单本书有效记录总数 |
| `book_status` | `${book_id}_stock` / `${book_id}_borrowed` | 单本书在库记录数与出借记录数 |

### 3. Web 可视化与认证模块
- **账号系统**：支持注册、登录、退出登录；账号持久化于 MySQL `users` 表，密码经 BCrypt 哈希存储，匿名访问页面重定向至登录页、匿名访问 API 返回 `401`。
- **顶部快照状态栏**：展示当前最新批次的**数据截止时间（`stat_time`）**、**累计批次数**，并支持 10 秒自动轮询刷新与手动「立即刷新」。
- **五大看板视图**：
  1. **首页总览**：在库数、出借数、出借率（含较上一批变化）、总记录数、图书种数指标卡 + 在库/出借构成饼图。
  2. **热门图书 Top 3**：展示出借次数最高的前 3 本图书及出借次数。
  3. **借阅排行 Top 5**：ECharts 水平条形图展示出借最多的前 5 本书、具体次数及全部图书平均出借参考线。
  4. **类别结构分析**：ECharts 环形图展示前 5 类与其余合并类别的记录占比，同步展示类别总数、记录总数与类别均值。
  5. **图书检索**：支持按书籍号、书名、类别模糊搜索与分页，表格展示库存量、在库记录、出借记录及当前状态徽章，并显示搜索命中总数。

---

## 四、核心 REST API 概览

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/api/auth/csrf` | 获取会话级 CSRF Token |
| `POST` | `/api/auth/register` | 用户注册（校验用户名规则与 72 字节 UTF-8 密码上限） |
| `POST` | `/api/auth/login` | 表单登录，创建服务端 HttpSession |
| `GET` | `/api/auth/me` | 查询当前登录用户名 |
| `POST` | `/api/auth/logout` | 退出登录并销毁 Session |
| `GET` | `/api/statistics/meta` | 返回最新批次快照元数据（`ready`、`batchNumber`、`statTime`） |
| `GET` | `/api/statistics/overview` | 返回总览指标及与上一批次出借率的差值 |
| `GET` | `/api/statistics/ranking?limit=5` | 返回出借排行 Top N 与馆藏平均出借次数 |
| `GET` | `/api/statistics/categories` | 返回前 5 类别、其他类别数/记录数及总计 |
| `GET` | `/api/books?q=&page=0&size=10` | 按书号/书名/类别检索图书并分页返回 |

---

## 五、工程目录结构

```text
library/
├── pom.xml                           # Maven 构建配置（Spring Boot 3.5.16 / Java 17 / ECharts WebJar）
├── flume/
│   └── library-kafka-hdfs.conf       # Flume Agent 配置（Kafka Source -> HDFS Sink）
├── hive/
│   ├── 01-create-tables.sql          # Hive DDL（ods_library_raw / ods_library / ads_library_stats）
│   ├── 02-load-ods.sql               # 原始数据清洗并动态分区写入 ORC 表
│   └── 03-analysis.sql               # 生成四列长表统计指标
├── sql/
│   ├── mysql-schema.sql              # MySQL 建库建表（users / library_stats）
│   └── reset-library-stats.sql       # 清空统计快照脚本（保留 users）
├── scripts/
│   ├── create-kafka-topic.sh         # 幂等创建 Kafka library 主题
│   ├── producer-demo.ps1             # Windows 端一键启动数据生成器脚本
│   ├── run-analysis.sh               # Hive 建表、修复分区、清洗与 ADS 汇总脚本
│   ├── sqoop-export.sh               # Sqoop 追加导出至 MySQL 脚本
│   └── realtime-sync.sh              # HDFS 新落盘自动巡检触发 Hive + Sqoop 准实时同步脚本
├── src/main/java/com/yzh1019/library/
│   ├── auth/                         # 注册、CSRF、当前用户信息接口
│   ├── config/                       # Spring Security、Session、CSP 与认证配置
│   ├── producer/                     # 书目目录、随机记录生成器与 Kafka Producer
│   ├── statistics/                   # 统计长表查询、快照聚合与 REST 控制器
│   └── web/                          # 全局异常兜底处理（不泄露连接信息与堆栈）
├── src/main/resources/
│   ├── application.properties        # Spring Boot 配置（密码由环境变量注入）
│   └── static/                       # 登录页、注册页、统计看板 HTML/CSS/JS
├── src/test/                         # 13 项自动化测试（认证/CSRF/统计口径/检索/Producer）
└── docs/
    └── guide.md                      # 个人运行启动、问题排查与答辩速查手册
```

---

## 六、安全与工程质量保障

- **零硬编码密钥**：MySQL 密码不在任何源码、配置或脚本中落盘，Web 端通过环境变量 `LIBRARY_DB_PASSWORD` 注入，Sqoop 默认使用 `-P` 交互式输入。
- **Web 安全加固**：全站启用 Spring Security Session 认证、CSRF 校验、BCrypt 哈希、参数化 SQL（杜绝 SQL 注入）、严格内容安全策略（CSP 禁止内联脚本与外部 CDN，前端统一使用 `textContent` 防 XSS）。
- **自动化测试验证**：通过 `mvn -B -ntp test` 覆盖 13 项核心测试用例，完整验证匿名拦截、注册登录退出、CSRF 防护、空库降级、多批次环比、类别统计拆分、特殊字符检索与 Producer 批次格式。

---

## 七、快速构建与运行

1. **初始化与启动大数据服务**：在大数据节点启动 MySQL、HDFS、YARN、ZooKeeper、Kafka，执行 `sql/mysql-schema.sql` 建表并运行 `scripts/create-kafka-topic.sh`。
2. **采集与分析**：启动 Flume（`flume/library-kafka-hdfs.conf`）→ Windows 运行 `.\scripts\producer-demo.ps1` 发送数据 → 执行 `scripts/run-analysis.sh` 与 `scripts/sqoop-export.sh`（或常驻 `scripts/realtime-sync.sh` 自动同步）。
3. **本机构建并启动 Web**：
   ```powershell
   mvn -B -ntp package
   $env:LIBRARY_DB_PASSWORD = Read-Host "请输入 MySQL 密码"
   java -jar .\target\library-1.0.0.jar
   ```
4. **访问看板**：浏览器打开 `http://127.0.0.1:8080/`，注册并登录后即可实时查看最新统计快照。

> 详细的开机逐项命令、常见故障排查与操作速查见 [docs/guide.md](docs/guide.md)。
