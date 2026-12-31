# 湖仓一体 / 数据血缘 / 数据治理基础与实现原理面试题（26 题）

## 阅读约定与版本口径

- **信息核对日期：2026-12-31。** 本文关注可复述的机制、生产设计取舍与故障边界，不是产品功能宣传或部署教程。
- **三节独立排序：湖仓一体 12 题，数据血缘 7 题，数据治理 7 题。** 星级是面试经验上的预估频率，不是统计调查结果；五星为极高频，四星为高频，三星为相对低频但有区分度。同星内部也按预估频率排序。
- 固定源码版本是可复核的研究快照，**不声称全部为当前最新版本，不构成生产选型建议**。表格式规范、库版本、计算引擎版本和托管产品版本是不同维度，不能只用一个版本号代表整条链路兼容性。
- 每题包含标准答案要点、区分度追问与来源。图模型、发布门禁、幂等账本等平台设计建议会明确说明；不把这些建议冒充 OpenLineage 或某个产品强制要求。

| 产品 / 规范 | 本文主要依据 | 版本边界 |
|---|---|---|
| Apache Iceberg | `apache-iceberg-1.10.0` 固定源码中的 Table Spec、REST OpenAPI 与实现；表格式主体解释 **v2**，单列 **v3**。[Spec][i-spec]、[REST][i-rest]、[发布入口][i-release] | `format-version=2/3` 不是 Iceberg 库版本；规范出现某项能力不等于所有 Spark/Flink/Trino 版本都支持。 |
| Apache Hudi | **1.2.1**；`release-1.2.1` 的表类型枚举，以及核对时标示 1.2.1 的官方文档。[固定枚举][h-type]、[表类型文档][h-tables] | 表类型仍为 COW/MOR；查询类型、记录合并模式不是新增表类型。特别标注 1.0 起 incremental/CDC completion-time 边界。 |
| Delta Lake | **4.0.0** 的 `PROTOCOL.md`、Spark 冲突检查与存储/维护文档。[协议][d-protocol]、[冲突检查][d-conflict] | 软件 4.0.0 不等于表的 reader/writer protocol；功能还受 Table Features、属性及客户端支持约束。 |
| OpenLineage | 核心 **Schema `2-0-2`**；列血缘 **`ColumnLineageDatasetFacet 1-2-0`**；源码固定发行版 **1.56.0**。[核心 Schema][ol-schema]、[列血缘 Facet][ol-column] | 发行版、核心事件 Schema 与各 Facet 独立版本化；官方未版本化文档为滚动说明，关键字段以固定 JSON Schema 为准。 |
| Atlas / DataHub | Atlas **2.0.0 Type System 历史页面**解释类型、实体和分类；DataHub 滚动文档解释 URN、Aspect、MCP/MCL。[Atlas 类型系统][atlas-types]、[DataHub 模型][dh-model]、[元数据事件][dh-events] | Atlas 引用不证明 2.3/2.4 行为；DataHub 历史文档中的主题保留时间不作为当前通用默认值。 |
| Ranger / Unity Catalog | Ranger 官方 **2016 年 Hive 插件行过滤/列掩码案例**；Databricks managed Unity Catalog 文档按核对日期限定；OSS Unity Catalog 单独参考 **v0.3.0**。[Ranger 案例][ranger-hive]、[托管 UC][uc-filter]、[OSS UC][uc-oss] | Hive 案例不代表所有 Spark/Flink 插件；Databricks 托管能力不能直接归于 OSS Unity Catalog。 |
| 质量 / 隐私 / 契约举例 | GX Checkpoint 页面核对时标 **1.25.0**；Evidently、Presidio 与 Confluent Schema Registry 使用滚动官方说明。[GX][gx]、[Evidently][drift]、[Presidio][pii-analyzer]、[Schema Registry][contract] | 均为某类实现代表，不是统一治理标准；本文契约 YAML 是自定义示例，不冒充标准格式。 |

## 先纠正容易背错的边界

1. **文件清单不单独提供 ACID。** 清单明确表状态；原子提交、冲突验证、快照可见性和可靠存储共同构成事务机制。
2. **COW 不必先有 Delta Log 再合并。** Hudi COW 更新受影响的 base files，生成新版本；MOR 才需要解释 base + log 的读时合并。
3. **Hudi 1.2.1 仍只有 COW/MOR 两种表类型。** Snapshot/read-optimized/incremental/CDC 和 event-time/commit-time/custom merge 是其他分类维度。
4. **Iceberg v3 的 Row Lineage 是表内行身份与修改序列，不是跨作业的数据血缘图。** v3 禁止新增 position delete 文件，但升级遗留文件仍有效。
5. **Delete File / Deletion Vector 不是身份相关的行级授权。** 它们表达数据删除；底层旧文件仍可能包含原值，不能代替权限控制或立即物理擦除。
6. **Hive Metastore 不必然是单点。** REST Catalog 标准化接口，也不自动保证所有引擎的读写、权限和新格式特性均互通。
7. **表格式单表提交与跨表事务不同。** 固定 Iceberg REST 规范包含多表原子提交接口，实际支持仍需具体 Catalog 与客户端配合；这更不等于 Kafka、BI 和外部数据库一起原子提交。
8. **血缘适合图模型，不等于必须图数据库；动态采集也不等于全覆盖。** 关系邻接表可实现多跳查询，监听器能看到什么取决于集成位置和执行路径。

## 题目索引

### 第一节：湖仓一体

| 编号 | 题目 | 预估流行度 |
|---|---|---|
| 1 | [表格式解决什么问题？Iceberg、Hudi、Delta 的核心取舍是什么？](#q01) | ⭐⭐⭐⭐⭐ |
| 2 | [Iceberg 的三层元数据与 Catalog 如何组织表状态？](#q02) | ⭐⭐⭐⭐⭐ |
| 3 | [ACID、快照隔离和并发提交如何实现？失败为什么不能总是直接重试？](#q03) | ⭐⭐⭐⭐⭐ |
| 4 | [Hudi 的 COW/MOR、File Group/File Slice 与 Timeline MVCC 如何协作？](#q04) | ⭐⭐⭐⭐⭐ |
| 5 | [Delta 的事务日志、OCC 与 Checkpoint 如何恢复表状态？](#q05) | ⭐⭐⭐⭐⭐ |
| 6 | [Schema 演进如何避免旧数据被错误解释？](#q06) | ⭐⭐⭐⭐ |
| 7 | [隐藏分区、Partition Spec 演进与分区裁剪如何实现？](#q07) | ⭐⭐⭐⭐ |
| 8 | [小文件为什么拖慢查询？Compaction、Bin-Pack 与排序重写如何取舍？](#q08) | ⭐⭐⭐⭐ |
| 9 | [CDC/Upsert 怎样处理主键定位、乱序、重复和端到端一致性？](#q09) | ⭐⭐⭐⭐ |
| 10 | [Hive Metastore 与 REST Catalog 的多引擎互操作边界是什么？](#q10) | ⭐⭐⭐⭐ |
| 11 | [Time Travel、回滚、快照清理和垃圾回收如何协作？](#q11) | ⭐⭐⭐⭐ |
| 12 | [Iceberg v2 删除文件与 v3 删除向量如何应用？](#q12) | ⭐⭐⭐ |

### 第二节：数据血缘

| 编号 | 题目 | 预估流行度 |
|---|---|---|
| 13 | [表级与列级血缘怎样建模？复杂 SQL 为什么容易断裂？](#q13) | ⭐⭐⭐⭐⭐ |
| 14 | [静态 AST 分析与动态执行采集如何实现、如何互补？](#q14) | ⭐⭐⭐⭐⭐ |
| 15 | [OpenLineage 的 Job/Run/Dataset、事件与 Facet 如何统一上报？](#q15) | ⭐⭐⭐⭐⭐ |
| 16 | [跨系统血缘怎样拼接？数据集命名和身份映射怎样设计？](#q16) | ⭐⭐⭐⭐ |
| 17 | [血缘图如何存储并支持 BFS 影响分析？](#q17) | ⭐⭐⭐⭐ |
| 18 | [重复、乱序、丢失和失败的血缘事件怎样处理？](#q18) | ⭐⭐⭐⭐ |
| 19 | [Schema/作业版本变化后，如何保留历史列血缘与证据？](#q19) | ⭐⭐⭐ |

### 第三节：数据治理

| 编号 | 题目 | 预估流行度 |
|---|---|---|
| 20 | [行列安全、动态脱敏与视图隔离怎样执行并防绕过？](#q20) | ⭐⭐⭐⭐⭐ |
| 21 | [Data Catalog 的 Pull/Push 采集怎样合并、对账和处理删除？](#q21) | ⭐⭐⭐⭐⭐ |
| 22 | [规则与统计异常检测如何组成数据质量框架？](#q22) | ⭐⭐⭐⭐⭐ |
| 23 | [PII 如何识别？静态、动态脱敏与 Tokenization 如何取舍？](#q23) | ⭐⭐⭐⭐ |
| 24 | [Data Contract 如何用 CI 阻止破坏性变更？](#q24) | ⭐⭐⭐⭐ |
| 25 | [术语、Owner、分类标签与审计如何建模并协作？](#q25) | ⭐⭐⭐⭐ |
| 26 | [Atlas、DataHub、Unity Catalog、Ranger 如何分工与组合？](#q26) | ⭐⭐⭐ |

---

## 第一节：湖仓一体（12 题）

<a id="q01"></a>
### 1. 表格式解决什么问题？Iceberg、Hudi、Delta 的核心取舍是什么？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **列式文件格式不等于表格式。** Parquet/ORC 定义单个文件中的编码、列块与统计，不定义一张表当前有哪些文件、一次写入何时可见、Schema 历史或并发修改如何协调。表格式在其上管理文件集合与版本，Catalog 再提供表身份与提交入口。
- **目录发现不是事务边界。** Hive 风格 `dt=...` 路径和 Metastore 分区可用于传统外部表发现，但逐目录列举会把已写出却未完成的文件混入结果；多文件增删没有天然原子性，目录命名与分区含义强耦合，分区变更也难表达历史混合布局。对象存储 LIST 更一致，不会自动修复这些多文件事务问题。
- **显式表状态使“已提交”可判定。** Iceberg 用 snapshot → manifest list → manifests 引用文件；Delta 重放 add/remove actions；Hudi 从 Timeline 和可见 file slices 推导状态。未被有效提交纳入的文件不是当前表数据；文件应按不可变版本组织，读者固定一个版本读取。
- **三者都能服务湖仓，但优先优化的路径不同。** Iceberg 强调开放规范、Schema/分区演进和多引擎集成；Hudi 把记录键定位、更新流与增量处理作为核心路径，COW/MOR 转移读写成本；Delta 以事务日志和引擎实现组织表状态，Spark 路径与 Table Features 是重要兼容维度。不能推断另外两者“不会 Upsert”或“没有事务”。
- **选型看负载和兼容矩阵。** 比较更新比例、扫描/点查、延迟、维护预算、引擎实际读写能力、Catalog/凭证和运维复杂度；统一文件格式不意味着统一事务协议，更不意味着一个引擎可以忽略另一个格式的删除与合并语义直接读 Parquet。

**区分度追问：** 两个 writer 各写出 100 个文件，其中一个宕机，读者怎样知道哪些文件属于有效表状态？谁清理失败写入？

**来源与实现入口：** [Iceberg Spec][i-spec]、[Hudi 概念与文件组织][h-concepts]、[Hudi 表/查询类型][h-tables]、[Delta 协议][d-protocol]。

<a id="q02"></a>
### 2. Iceberg 的三层元数据与 Catalog 如何组织表状态？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **Catalog 解析表身份并定位当前 metadata。** 典型 Metastore Catalog 保存当前 metadata 文件位置；metadata 文件本身是版本化、不可变的 JSON。不是原地覆盖一个固定的 `metadata.json`，也不是把所有数据文件路径塞进 Catalog 数据库。
- **第一层：表元数据。** JSON 包含 table UUID、schemas/字段 ID、partition-specs、sort-orders、current IDs、snapshots、snapshot refs、日志及 properties。Snapshot 记录 snapshot ID、父版本、sequence number、manifest-list 等；快照状态不需要从根目录重新发现。
- **第二层：Manifest List。** 某个 snapshot 的 Avro 清单列出其 manifests，记录路径、content、partition spec ID、sequence、文件计数和分区摘要，使 planner 能先跳过无关 manifest。
- **第三层：Manifest File。** Avro entries 记录文件 added/existing/deleted 状态，以及 data/delete file 的路径、大小、记录数、分区值、各列 null/value counts、lower/upper bounds 等。Planner 再裁剪文件，最终使用 Parquet/ORC 内部统计裁剪 row groups。
- **逻辑树、物理共享。** 同一个 manifest/data file 可以被多个快照复用，所以物理引用更像 DAG；一次提交只生成必要的新元数据，不要求重写所有清单。切换当前版本要经过原子提交，快照 ID 也不是文件 sequence number。

```text
Catalog：表标识 → 当前 metadata 文件位置
└─ vN-uuid.metadata.json
   ├─ schemas / partition-specs / sort-orders / refs
   └─ snapshot S：manifest-list → S.avro
      ├─ manifest-A.avro：分区摘要、计数、sequence
      │  ├─ data-file-1.parquet：partition、metrics
      │  └─ data-file-2.parquet
      └─ manifest-B.avro
         └─ delete-file：删除内容与适用信息
```

**区分度追问：** 查询只访问一天的数据，为什么可能只读取少量 manifests？哪些统计失效或缺失会让裁剪退化？

**来源与实现入口：** [Spec：Table Metadata、Snapshots、Manifest Lists、Manifests][i-spec]。

<a id="q03"></a>
### 3. ACID、快照隔离和并发提交如何实现？失败为什么不能总是直接重试？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **分清 ACID 四个字母的来源。** 原子性来自一次提交发布完整表状态；一致性包含格式/Schema/操作前置条件，业务主键或跨表约束未必由格式强制；隔离来自版本读取与写冲突校验；持久性依赖元数据、数据文件和提交存储的可靠落盘。Manifest 是其中的数据结构，不是全部保证。
- **Iceberg 的典型 CAS 流程。** 基于 metadata V 读 snapshot，写数据与新清单，生成 V'，请求 Catalog 在“当前仍为 V”的前提下切换指针。失败则刷新表状态、重新验证并重基；不可变文件/manifest 可复用，但合并后的 manifest list 和 metadata 可能需重建。
- **CAS 只解决提交竞争，不独自证明业务操作安全。** Append 通常可重基；DELETE/UPDATE/overwrite 必须检查基准后新增/删除文件是否与读谓词、目标文件或操作约束冲突。否则“我算完后你改了同一范围，我再覆盖”会丢更新。Iceberg 固定 `BaseRowDelta` 和 `SnapshotProducer` 有不同层次的校验/提交逻辑。
- **三种格式不是同一条提交协议。** Delta 需要版本号写入互斥、LogStore 或协调提交机制，再检验读谓词与 add/remove 冲突；Hudi 用 Timeline、文件组和配置的并发模式/锁协调。对象存储单次 PUT 的原子可见性不等于多个 writer 能安全独占同一个版本号。
- **快照隔离不自动等于 Serializable。** 固定 snapshot 使 reader 不见中途改写；避免写偏差/谓词冲突还取决于操作与隔离实现。Delta 固定源码对 Serializable、WriteSerializable、SnapshotIsolation 的新增文件检查不同；不把某个引擎默认隔离级别当行业事实。
- **提交成功但响应丢失属于“结果未知”。** 应按提交标识/状态回查，不能当普通失败直接重复外部副作用，也不能立刻删除可能已提交的文件。单表事务不自动覆盖 Kafka checkpoint、外部数据库、目录服务或 BI 发布；Iceberg REST 的多表事务接口也有实际实现前提。

**区分度追问：** A 根据“某分区没有记录”插入，B 同时写入该分区。只检查两个事务的输出文件是否相同，够不够？

**来源与实现入口：** [Iceberg 可靠性][i-reliability]、[SnapshotProducer][i-producer]、[BaseRowDelta][i-rowdelta]、[Delta ConflictChecker][d-conflict]、[Delta 存储约束][d-storage]、[协调提交代码][d-coordinated]、[Hudi 并发控制][h-concurrency]、[REST 多表提交][i-rest]。

<a id="q04"></a>
### 4. Hudi 的 COW/MOR、File Group/File Slice 与 Timeline MVCC 如何协作？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **先讲文件组织。** 分区中的 file group 以 file ID 标识，包含多个版本的 file slices；一个 slice 可包含 base file 和关联的 log files，MOR 也可暂时为 log-only。读者选择符合 Timeline 可见性的 slices，而不是把目录里的历史文件全部拼起来。
- **COW 把合并成本放在写入。** 对受影响的 base files 应用记录更新/删除，生成新版本，通常不写 MOR 式增量 logs；读时只读可见 base，读路径简单，零散更新可能导致较高写放大。不是每次全表重写。
- **MOR 把部分成本推迟到读取/维护。** 变更可写入独立 log blocks；snapshot 读合并 base + 已提交 logs，Compaction 再生成合并后的 base。MOR 不意味着任何写入都只能落 log，也不保证所有工作负载都优于 COW。
- **Timeline 管理动作而不只是时间戳。** requested → inflight → completed；动作包括 commit、deltacommit、compaction、replacecommit 等。Compaction 完成可映射为 commit，clustering 完成可映射为 replacecommit。requested instant 标识请求，completion time 表示完成；不能只按最大 requested 时间断定全部动作已完成。
- **查询新鲜度不同。** MOR snapshot 包含尚未 compact 的已提交更新；read-optimized 只读 base，可能落后。Incremental latest-state 返回区间内变化键的最新状态，不等于逐条变更历史；delete-aware CDC 另有日志、配置和引擎支持前提。
- **标注版本演进，别虚构第三种表类型。** 1.2.1 枚举仍为 COW/MOR；三种 record merge modes 是合并策略。官方 SQL 文档明确 **1.0 起 incremental/CDC 区间及相关 source checkpoint 使用 completion time**，从 0.x 迁移不能把旧 requested-time checkpoint 原样解释。

**区分度追问：** MOR 查询延迟越来越高，但 Compaction 已开启。你会检查 backlog、log/base 比例、合并策略、资源还是读模式？怎样证明问题在哪？

**来源与实现入口：** [固定表类型枚举][h-type]、[文件组织][h-concepts]、[表/查询类型][h-tables]、[Timeline][h-timeline]、[SQL 与 1.0 时间边界][h-sql]、[Record Merger][h-merger]。

<a id="q05"></a>
### 5. Delta 的事务日志、OCC 与 Checkpoint 如何恢复表状态？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **提交是按版本编号的 JSON Lines。** `_delta_log/000...n.json` 每行一个 action；一次完整版本从 n−1 原子构成 n。`add` 纳入文件，`remove` 移除并留下 tombstone，`metaData` 描述 Schema/分区/配置，`protocol` 声明能力要求，`txn` 保存应用事务进度。文件已存在不等于 add 已提交；remove 不等于即时物理删除。
- **OCC 不只比较 write set。** 事务记录起始 snapshot、read predicates/read files 和待提交 add/remove；检查后续获胜提交中新增文件是否落入读范围、删除是否命中 read files、双方是否删除同一文件，以及 metadata/protocol/应用事务等变化。同一 Parquet 的不同业务行也可能产生文件级冲突。
- **Blind append 有条件并行。** 不读目标表的追加通常容易重基，但遇到 Schema/protocol 变更仍可能冲突；固定 ConflictChecker 对不同隔离模式的新增文件检查不同。“两个 insert 永不冲突”或“冲突只看主键”都不准确。
- **Checkpoint 保存归并后的日志状态。** 读取可用 checkpoint 加后续 commits，无需从版本 0 全量重放；`_last_checkpoint` 是定位提示，不是独立事务提交或绝对最新版本保证。它压缩元数据状态，不会把业务小 Parquet 自动合并。
- **命名形式与内容规范是两个维度。** Classic `n.checkpoint.parquet` 也可遵循 V2；V2 有 checkpointMetadata，文件 actions 可全部内嵌或全部放 sidecars，其他 actions 在主 checkpoint。不能概括成“所有 checkpoint 都是一个 Parquet”或“V2 必有 sidecar”。
- **协议版本不是软件版本。** Reader 3 / Writer 7 的 Table Features 模型按 readerFeatures/writerFeatures 声明能力；例如 type widening、DV 还有对应属性和读写端实现要求。升级客户端不等于所有表自动启用所有特性。

下面只是一次重写中的两个文件 actions，不是完整的建表日志，也不是 JSON 数组：

```ndjson
{"remove":{"path":"part-000-old.parquet","deletionTimestamp":1798675200000,"dataChange":true}}
{"add":{"path":"part-000-new.parquet","partitionValues":{},"size":1024,"modificationTime":1798675200000,"dataChange":true}}
```

**区分度追问：** 一张十年历史的表 checkpoint 丢失了，是数据必然丢失还是恢复成本升高？答案为何取决于日志保留策略？

**来源与实现入口：** [Delta 4.0.0 协议][d-protocol]、[ConflictChecker][d-conflict]。

<a id="q06"></a>
### 6. Schema 演进如何避免旧数据被错误解释？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **稳定身份比列名/位置重要。** Iceberg 给嵌套字段分配稳定 field ID，Schema 保存历史版本；rename 保留 ID，drop 后再新增同名列要用新 ID。否则旧文件中的同名列会被误认为新业务字段，按位置映射也会在列重排后串列。
- **元数据演进不等于物理文件重写。** Reader 按当前投影和文件 Schema 的字段身份读取，旧文件缺列时使用规范规定的 null/default。Drop 通常先让当前 Schema 不再暴露列，旧文件、旧 snapshot 仍可能保留值；不是合规擦除证明。
- **类型变更必须有兼容规则。** Iceberg 支持规定的安全提升，而非任意 int→string 或所有嵌套变更；v3 另定义列默认值和新类型。读者必须按版本与转换规则解释旧物理类型，不能把“ALTER 成功”当成所有引擎和下游已兼容。
- **Delta/Hudi 不照搬同一种实现。** Delta column mapping 通过物理名称/ID 与逻辑名解耦，rename/drop 与老 reader、stream/CDF 仍有兼容边界；4.0 协议的 type widening 受 feature/属性和历史 typeChanges 约束。Hudi 依赖其 Schema 演进、合并与读引擎支持，不宜承诺任意 rename 都像 Iceberg 一样透明。
- **表内可读性与消费契约不同。** 数值单位、时区、枚举和 nullability 变化可能在格式层可读、业务层却不兼容。应做新旧 writer/reader、流 checkpoint、历史 snapshot 与列血缘的兼容测试；仅校验字段名列表远远不够。

**区分度追问：** 删掉 `amount` 后新增同名列，为什么不能复用旧字段 ID？怎样发现“分”改成“元”这种 Schema 检查漏掉的破坏？

**来源与实现入口：** [Iceberg 演进][i-evolution]、[Spec 字段 ID/默认值][i-spec]、[Delta Column Mapping/Type Widening][d-protocol]、[Hudi 合并与 Schema 解释][h-merger]。

<a id="q07"></a>
### 7. 隐藏分区、Partition Spec 演进与分区裁剪如何实现？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **分区是变换元数据，不只是目录字符串。** Iceberg partition field 记录 source field ID、partition field ID、transform、name，多个 Partition Specs 有独立 spec ID；例如 `days(ts)`、`bucket(16, user_id)`。用户查询业务列，不必额外手写目录分区字段谓词。
- **Planner 投影谓词。** 将 `ts` 的范围谓词投影为各 spec 对应的分区条件，用 manifest list 摘要、manifest 分区值和文件统计逐层裁剪；变换有信息损失，分区命中不代表所有行满足原条件，所以还要保留 residual predicate。
- **演进后新旧布局共存。** 从按天改为按小时，新文件使用新 spec，旧文件保留旧 spec，不要求立即全表重写。Planner 按每个 manifest 的 spec ID 分别投影，而不是把旧文件的 day 数值当 hour 数值。
- **隐藏分区不是自动最优选型。** 高基数 identity/过细时间分区会放大小文件；bucket 可缓解倾斜，但裁剪效率受查询形态影响。分区与排序/clustering 是不同维度，不能把排序键当成分区目录。
- **不要把 Iceberg 能力推广为三格式统一接口。** Delta 协议中的 partitionColumns/partitionValues 与客户端布局能力、Hudi 的 partition path/key generator 各有语义；多引擎支持的演进 DDL、读写边界必须逐格式、逐版本确认。

**区分度追问：** 改为小时分区后，过去两年的查询突然变慢。如何区分 spec 混合规划、统计缺失与小文件问题？

**来源与实现入口：** [Iceberg 演进][i-evolution]、[Spec：Partition Transforms/Filtering][i-spec]、[Delta 分区字段][d-protocol]、[Hudi 索引与分区身份][h-index]。

<a id="q08"></a>
### 8. 小文件为什么拖慢查询？Compaction、Bin-Pack 与排序重写如何取舍？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **小文件是批次、分区和并行度相乘的结果。** 流微批很小却分散到大量分区，每个 writer/task 再独立滚动文件；迟到数据、频繁更新和过细分区加剧碎片。不能只通过提高写并行度解决，否则可能更碎。
- **元数据与 I/O 都有成本。** 文件越多，manifest entries、日志 actions 或 Hudi file view 越大，planner/任务调度和对象 GET、footer/文件打开开销越高。Iceberg 显式清单减少目录发现，并不消除文件数量成本；也不能把所有开销都称为 Catalog 的目录列举。
- **Bin-Pack 偏重减少文件数量。** 按分区等合法边界把小文件打包到目标大小，重写成本相对可控，但不保证 min/max 变窄。Sort-based 重写额外 shuffle/sort，使常用过滤列聚集、改善数据跳过，代价是更多 CPU、网络与维护时间。
- **不同格式的“Compaction”不是同义词。** Iceberg rewrite data files 与 rewrite manifests 分别整理数据和清单；Hudi Compaction 把 MOR base+logs 合并，log compaction 整理 logs，clustering 重组 file groups/布局；Delta OPTIMIZE 重写数据文件，checkpoint/日志 compaction 则整理日志状态。
- **维护必须走事务与安全回收。** 重写发布新文件并移除旧引用，不能直接拼接/覆盖当前文件。Delta 布局维护的 `dataChange=false` 表示逻辑数据未变，不是关闭日志或 OCC；重写本身也会与更新/删除竞争，旧版本需留到安全窗口后回收。
- **以维护预算优化，不以固定文件大小背答案。** 根据查询收益、rewrite bytes、delete/log backlog、文件尺寸分布、partition skew 和长读者时间制定触发阈值；避免为“全部达到某 MB”反复重写热分区。

**区分度追问：** 文件数下降十倍却扫描字节没降，为什么？如何评估是否值得再做排序重写？

**来源与实现入口：** [Iceberg 维护][i-maint]、[Spark rewrite procedures][i-procedures]、[Hudi Compaction][h-comp]、[Clustering][h-cluster]、[Delta 优化][d-opt]、[dataChange 协议][d-protocol]。

<a id="q09"></a>
### 9. CDC/Upsert 怎样处理主键定位、乱序、重复和端到端一致性？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **先定义记录身份与变更顺序。** key、源版本/LSN、操作类型、事件时间、删除标记都应有明确含义。业务主键不是文件路径；处理时间最后到达者不一定是最新业务版本，删除后迟到的旧更新尤其容易“复活”数据。
- **Hudi 索引解决 writer 的记录定位。** 将记录键定位到 file group 等位置，避免 Upsert 全表查找；global/non-global 索引影响跨分区唯一性与迁移成本。非全局键通常要结合分区理解，不能宣称只靠 record key 天然全表唯一；1.1 起 partitioned record index 是另一项索引演进，不是第三种表类型。
- **合并规则要统一。** Hudi event-time/commit-time/custom merge modes 决定冲突版本选择；writer、MOR reader、compactor 必须使用一致规则。多个 ordering fields 要有确定比较与平局处理，不能误把“配置了主键”当成乱序自动解决。
- **Iceberg/Delta 的 MERGE 不等于独立主键索引约束。** 通过引擎匹配、文件裁剪与重写/deletes/DV 实现操作，唯一性与源批次同 key 去重仍需设计；格式可支持 Upsert，但是否高效取决于布局、扫描范围和引擎实现。
- **Exactly-once 是链路属性。** 用源 offset/事务标识和 sink 提交/应用进度协调，崩溃后识别已提交批次并幂等重放；Delta `txn` 可记录应用进度，但需客户端真正遵循。表内原子写入不自动让 Kafka checkpoint、外部告警和其他表一起 exactly-once。
- **区分最新状态增量与真正 CDC。** Hudi incremental latest-state 不完整表达删除/中间变更；CDC/CDF 还受启用、before/after 信息、保留期与读者支持约束。过期后可能需全量重建，不能承诺无限重放。

**区分度追问：** 同一主键同时换分区和更新，且旧消息晚到。你如何定义唯一性、排序、删除和重试规则？

**来源与实现入口：** [Hudi 索引][h-index]、[Record Merger][h-merger]、[增量/CDC 查询][h-sql]、[并发与重复风险][h-concurrency]、[Delta txn/协议][d-protocol]、[Delta CDF][d-cdf]。

<a id="q10"></a>
### 10. Hive Metastore 与 REST Catalog 的多引擎互操作边界是什么？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **HMS 是服务/API/存储模型，不必然单点。** 可部署多个 Metastore 服务并共享可靠后端；可用性瓶颈可能在数据库、连接池、锁和部署方式。其传统 Hive/Thrift、分区/SerDe 模型与客户端配置带来生态耦合，但 Hadoop 出身不等于不能服务对象存储。
- **Iceberg HMS Catalog 主要通过表属性保存 metadata 位置。** 具体提交实现要协调锁/状态；不是传统 Hive 的每个分区目录都必须注册为 Iceberg 分区。固定 HiveTableOperations 用于核查实现，而不是推断所有 Metastore 客户端默认行为。
- **REST Catalog 标准化控制面。** HTTP API 描述 config、namespace、table load/create、requirements/updates 提交，以及相应能力；客户端不必分别实现每个厂商的内部 Metastore 协议。表加载可提供元数据和受支持的配置/访问凭证，具体凭证下发、安全和刷新仍由服务及客户端配合。
- **互操作必须拆成三层。** Catalog/API 能连接；Table Spec/数据格式能正确解释；访问控制/凭证/事务操作能安全执行。Spark/Flink/Trino/Snowflake 的支持需按版本与操作检查，能 SELECT 不代表能写 v3、执行相同 DELETE 或继承同一策略。
- **跨表接口存在，但不能无条件承诺。** 固定 REST OpenAPI 有 `/v1/{prefix}/transactions/commit`，用于多表原子更新，提交包含各表 identifier、requirements、updates；能否调用与兑现由实际 Catalog/客户端实现决定。它不覆盖外部系统副作用，也不能用 Table Spec 单表原子性证明所有 Catalog 已支持。
- **目录服务演进还涉及运营责任。** 限流、缓存失效、审计、租户隔离、提交结果未知回查和凭证最小权限都需要设计；仅换成 HTTP 不会消除元数据服务瓶颈。

**区分度追问：** Spark 和 Trino 能读同一张表，但其中一个可绕过列掩码。你会说“已实现互操作”吗？怎样验收？

**来源与实现入口：** [Hive Metastore 管理][hive-admin]、[固定 HiveTableOperations][i-hms]、[Iceberg REST OpenAPI][i-rest]、[UC 受治理访问限制][uc-filter]。

<a id="q11"></a>
### 11. Time Travel、回滚、快照清理和垃圾回收如何协作？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **Time Travel 是解析历史表状态。** Iceberg 从 snapshot ID/时间定位对应 manifests；Delta 从历史版本日志/可用 checkpoint 重建；Hudi 从保留 Timeline 与历史 slices 读取。时间只负责定位版本，真正数据可读还需要文件存在、协议和 reader 兼容。
- **回滚通常是一次新的元数据提交。** Iceberg 将当前 ref 指回仍保留的旧 snapshot，而非任意原地覆盖/恢复旧 metadata 文件；Delta 恢复通过新提交表达相应文件集合变化。历史记录可追溯，但之前已发到 Kafka/报表/外部数据库的副作用不会自动撤回。
- **逻辑失效与物理回收分离。** 删除行、remove 文件或 expire snapshot 不应立即删除所有物理数据；同一文件可能仍被另一个 snapshot/ref/分支或长查询引用。先计算有效引用，再回收不再需要的文件，区分 Hudi cleaning 与 Timeline archival。
- **Orphan 清理不能只看“当前没引用”。** 正在写但未提交的文件暂时无引用，提交结果未知也可能被误删；安全间隔要覆盖最长写入、提交重试和传播延迟，并正确比较路径/URI。不能把孤儿扫描当成与并发 writer 无关的简单目录差集。
- **保留策略是恢复、成本与合规的联合决策。** snapshot/log/CDC 保留、长读者时间与备份要一致；旧版本还在但数据文件已被清除时，不可承诺 Time Travel。逻辑删除不是 PII 已彻底擦除，历史快照、备份与复制也要纳入治理。

**区分度追问：** 昨晚回收了旧文件，今早要回滚七天前的数据。你需要哪些元数据和物理证据才能判断可恢复？

**来源与实现入口：** [Iceberg 查询][i-queries]、[维护与 orphan 风险][i-maint]、[snapshot/rollback procedures][i-procedures]、[Delta checkpoint/日志保留][d-protocol]、[Hudi cleaning 概念][h-concepts]。

<a id="q12"></a>
### 12. Iceberg v2 删除文件与 v3 删除向量如何应用？

**预估流行度：⭐⭐⭐**

#### 标准答案要点

- **v2 Position Delete 指定路径与行位置。** 用 data file 的完整位置和从 0 起的 row position 标记删除，reader 在扫描时应用；Equality Delete 用 `equality_ids` 指定的字段值匹配，不要求这些字段就是业务主键。两者都可避免立即重写全部 data files。
- **年龄关系不能写反。** Position delete 适用于 data sequence **小于等于**其 delete sequence 的候选数据；Equality delete 要求 data sequence **严格小于** delete sequence，再满足对应 partition spec/分区匹配或 unpartitioned global equality delete 规则。同 sequence 的新增行不被 equality delete 误删。
- **比较 data sequence，不是文件名/墙钟/snapshot ID。** 它表达数据的逻辑年龄；file sequence 表达文件何时加入，重写时两者可能不同。新 entries 可从 manifest 继承 sequence，已存在 entries 要保留原值，commit retry 可复用 manifest 并重建 manifest list。
- **v3 DV 是单文件位置位图。** Puffin 中的 `deletion-vector-v1` blob 以 referenced data file、content offset/size 等元数据定位；一个 snapshot 对一个 data file 最多一个 DV，新增删除要合并既有 DV/position deletes，而不是无限附加互不关联的位图。
- **v3 禁止新增旧式 position delete 文件，升级遗留仍有效；equality deletes 仍可用。** Row Lineage 的 `_row_id`、`_last_updated_sequence_number` 与 next/first row ID 分配保存表内行身份/修改序列。它不自动产生上游 SQL、Kafka Topic 或 BI 依赖边。
- **区分规范能力、实现支持与安全意义。** v3 还扩展纳秒时间、variant/地理类型、defaults 等；固定 1.10 有核心与部分引擎实现，不表示全引擎支持。Delete/DV 只是逻辑数据语义，绕过格式读旧文件仍可能看到原值，不是 ACL 或立即物理擦除。

**区分度追问：** 同一次提交先按 key 删除旧记录再插入新记录，为什么 equality delete 的严格年龄比较很重要？

**来源与实现入口：** [Iceberg Spec：Sequence Numbers、Deletes、v3][i-spec]、[BaseDVFileWriter][i-dv]、[1.10.0 发布入口][i-release]。

---

## 第二节：数据血缘（7 题）

<a id="q13"></a>
### 13. 表级与列级血缘怎样建模？复杂 SQL 为什么容易断裂？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **表级关系描述 Dataset 依赖，列级关系描述表达式来源。** 表级 `A → B` 回答 B 读了 A；列级节点应带 dataset identity、field identity/version，记录输出表达式依赖哪些输入列。一个输出可依赖多个输入，不能用单个 source-column 字段覆盖多对多关系。
- **SQL 分析不仅是提取表名。** 需要 AST、作用域/alias/CTE 解析、目录 Schema 绑定及表达式递归；`SELECT *` 必须按分析时的 Schema 展开，缺 Schema 时应标记 unknown/部分覆盖，而非猜测每列对应关系。
- **UNION 按位置传播，窗口要区分值与控制依赖。** SQL UNION 各分支的对应输出位置共同贡献血缘；不能一律按列名 join。窗口值来自函数参数，而 PARTITION BY/ORDER BY 决定分组/排序；JOIN、WHERE、GROUP BY 也可能影响输出是否出现而不直接贡献输出值。
- **DIRECT/INDIRECT 是有用的分层。** `sum(amount)` 对 amount 是值依赖；`WHERE status='paid'` 对 status 是过滤依赖。保留二者有利于质量影响分析，但敏感标签是否沿控制依赖传播要由治理策略决定，不能把“参与计算”都等同于“原值被复制”。
- **UDF/动态结构需要诚实降级。** 看到 UDF 的输入列可给保守候选依赖，但不知道内部读取外部数据、条件分支或字段输出关系时，不能声称完整列血缘。可注册函数语义或使用运行时证据，仍应保存 opaque/unresolved 原因。

```sql
SELECT o.customer_id, SUM(o.amount) AS paid_total
FROM orders AS o
WHERE o.status = 'paid'
GROUP BY o.customer_id;
```

该例中 `paid_total` 对 `amount` 是聚合值依赖；`status` 影响整批输出的过滤，`customer_id` 影响分组且也是一个输出的直接来源。只保存 `orders → result` 无法精确回答哪列修改影响金额口径。

**区分度追问：** `COUNT(*)`、`ROW_NUMBER()` 与一个返回 struct 的 UDF，分别如何记录列血缘和不确定性？

**来源与实现入口：** [列血缘固定 Schema][ol-column]、[OpenLineage Spark 列血缘][ol-spark-column]、[Spark SQL 集合操作][spark-setops]、[星号展开][spark-star]。

<a id="q14"></a>
### 14. 静态 AST 分析与动态执行采集如何实现、如何互补？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **静态方式在运行前推导。** SQL 文本/编译产物 → 方言 parser → AST → 作用域、Schema、类型/函数绑定 → 依赖关系。无需执行作业，适合 CI、dbt 编译产物和历史 SQL 扫描；仅有 AST 而没有名称解析，复杂 SQL 的列级映射仍可能错误。
- **静态方式有“能看到的程序”边界。** 动态字符串、宏、临时表、多语句会话、运行时选路、外部 UDF 与配置拼接可能无法完整展开；即使解析成功，也不证明该分支真正执行或写入成功。
- **动态方式利用引擎执行上下文。** Spark listener/查询执行扩展捕获 resolved logical plan、执行状态和读写 Dataset；Flink 的集成结合 source/sink 与作业生命周期。计划解析后通常已有 alias、Schema 和表达式信息，但须分别集成 connector、引擎和版本。
- **“运行时采到”不等于所有实际 I/O 完美可见。** Listener 可能捕获声明/计划中的输入输出，UDF 自行访问外部系统、非受支持 sink 或特定 API 路径仍会漏；成功执行的 scan、实际读取分区与成功发布的 output 也是不同粒度。
- **融合证据比二选一更实用。** 静态关系用于预期/潜在影响，运行证据用于实际 run 与状态；以相同 Dataset identity 拼接，并保留采集方式、引擎版本、时间和覆盖范围。动态证据缺失不能自动删除静态边，也不能把静态预测冒充已成功执行。

**区分度追问：** Spark 作业生成动态 SQL，但 listener 没有上报某个外部 REST UDF。怎样补齐而不虚构已观察到的边？

**来源与实现入口：** [OpenLineage SQL 集成固定 README][ol-sql]、[Spark 集成][ol-spark]、[Flink 集成][ol-flink]、[Spark 列血缘][ol-spark-column]。

<a id="q15"></a>
### 15. OpenLineage 的 Job/Run/Dataset、事件与 Facet 如何统一上报？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **Job 是工作定义，Run 是一次执行，Dataset 是输入输出对象。** Job/Dataset 使用 namespace + name；Run 用全局唯一 runId 串联同次执行的事件。Job 名称相同而环境/namespace 不同不能直接合并，重试的新执行与原 run 的事件重送也不能混淆。
- **事件描述执行与静态元数据。** 核心 Schema 包含 RunEvent、JobEvent、DatasetEvent 等；RunEvent 带 eventTime、producer、schemaURL、run、job，可有 eventType、inputs/outputs。批作业常上报 START 与 COMPLETE/FAIL/ABORT；单条 Schema 校验不验证整段生命周期是否完整，RUNNING/流任务也不能硬套一次短批结束。
- **Facet 为不同粒度提供扩展。** Run/Job/Dataset facets 描述对应对象，inputFacets/outputFacets 描述某次读写相关信息；BaseFacet 要有 `_producer`、`_schemaURL`。Dataset Schema、版本、列血缘等可扩展，跨工具后端无需为每家重新定义事件骨架，但仍需要 connector 和语义规范化。
- **列血缘放在输出 Dataset 的 `facets.columnLineage`。** 1-2-0 的 `fields.<output>.inputFields` 指向源 namespace/name/field；每个 InputField 可带 `transformations` 数组，其元素有 type，可附 subtype/description/masking。旧 output 级 transformationType/Description 标记 deprecated，不作为当前推荐模型。
- **标准不是自动提取器或存储服务。** Spark/Airflow/dbt 等集成负责从自身信息生成事件，后端负责接收、去重、身份拼接和查询。标准不保证每个工具都能产出同等列粒度，更不提供事件 exactly-once 或完整影响图。

以下是聚合作业的一个 **COMPLETE 事件示例**；需与同 runId 的其他生命周期事件配合。名称为示例，不代表所有数据库的默认命名规则；Subtype/描述仍须按采集端语义验证。

```json
{
  "eventType": "COMPLETE",
  "eventTime": "2026-12-31T00:00:00Z",
  "producer": "https://example.org/lineage-exporter/1.0.0",
  "schemaURL": "https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/RunEvent",
  "run": {"runId": "a65cb7b5-7ad2-4f78-9a08-7f58ec6c0fc7"},
  "job": {"namespace": "airflow://scheduler.prod", "name": "daily_orders.aggregate"},
  "inputs": [
    {"namespace": "postgresql://warehouse.prod:5432", "name": "warehouse.public.orders"}
  ],
  "outputs": [
    {
      "namespace": "postgresql://warehouse.prod:5432",
      "name": "warehouse.analytics.order_totals",
      "facets": {
        "columnLineage": {
          "_producer": "https://example.org/lineage-exporter/1.0.0",
          "_schemaURL": "https://openlineage.io/spec/facets/1-2-0/ColumnLineageDatasetFacet.json#/$defs/ColumnLineageDatasetFacet",
          "fields": {
            "customer_id": {
              "inputFields": [
                {
                  "namespace": "postgresql://warehouse.prod:5432",
                  "name": "warehouse.public.orders",
                  "field": "customer_id",
                  "transformations": [{"type": "DIRECT", "subtype": "IDENTITY"}]
                }
              ]
            },
            "total": {
              "inputFields": [
                {
                  "namespace": "postgresql://warehouse.prod:5432",
                  "name": "warehouse.public.orders",
                  "field": "amount",
                  "transformations": [{"type": "DIRECT", "subtype": "AGGREGATION", "description": "SUM(amount)"}]
                }
              ]
            }
          },
          "dataset": [
            {
              "namespace": "postgresql://warehouse.prod:5432",
              "name": "warehouse.public.orders",
              "field": "customer_id",
              "transformations": [{"type": "INDIRECT", "subtype": "GROUP_BY"}]
            }
          ]
        }
      }
    }
  ]
}
```

**区分度追问：** Producer 已用了标准事件，为什么统一后端仍需要处理 Dataset 命名、未知 Facet、schema 版本与采集覆盖差异？

**来源与实现入口：** [对象模型][ol-model]、[固定核心 Schema][ol-schema]、[固定 ColumnLineage Facet][ol-column]、[Run Cycle][ol-cycle]。

<a id="q16"></a>
### 16. 跨系统血缘怎样拼接？数据集命名和身份映射怎样设计？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **链路不能只靠一个系统的日志。** Kafka 知道 Topic，Flink 知道 source/sink 和作业，Catalog 知道湖仓表，BI 知道语义模型/报表；各自内部 ID 和名称不能自动对齐。必须为每段提供采集器或显式声明，并把同一对象的多种地址统一。
- **以 namespace + name 为基础身份。** namespace 区分系统/集群/环境，name 识别其中对象；不能只用 `orders` 合并 prod/dev 和不同集群。按 OpenLineage naming guidance 与 connector 实际输出制定规则，明确大小写、引用标识符、URL/端口、数据库/schema、租户和环境。
- **维护别名与物理身份映射。** 表名、Catalog identifier、表 UUID、storage path、Topic UUID、BI internal ID 可能表示同一对象的不同面向；可用 Symlinks Facet 或平台映射表保留 canonical identity 和来源。URI 字符串相似不是安全合并依据，路径复用也不必然还是原来的表。
- **Rename/recreate 要有生命周期。** Rename 可保留稳定对象 ID 和历史别名；drop 后同名重建通常应生成新实体版本，避免把新表错误接到旧历史图。映射需要有效时间与证据，不应以一个全局 replace 规则改写所有旧事件。
- **把 dataset 与作业/消费层分开。** 链路可表达 Topic → Flink Run/Job → Iceberg Dataset → BI Model/Report，但中间是否保留 Job 节点是后端图模型选择。报表读取查询缓存/物化模型时，要保留相应依赖层，不假定 BI 都直接扫描原表。

**区分度追问：** 两个引擎把同一张 Iceberg 表分别上报为 Catalog 名称和 S3 路径，如何自动匹配，又怎样避免误合并？

**来源与实现入口：** [Naming][ol-naming]、[对象身份][ol-model]、[Symlinks 固定 Facet][ol-symlinks]、[Flink 集成][ol-flink]。

<a id="q17"></a>
### 17. 血缘图如何存储并支持 BFS 影响分析？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **图是逻辑模型，不限定数据库产品。** 可建 Dataset/Column/Job/Report 节点及有类型的边；图数据库便于变长路径，关系库也可用 `edges(src,dst,kind,run_id,valid_from,valid_to,evidence_id)` 邻接表。为 src/dst、租户、有效时间建立索引，原始事件与投影图分离保存。
- **先明确查询语义。** 下游走正向邻接，上游走反向；选择表/列粒度、DIRECT/INDIRECT 边类型、as-of 时间及是否包含潜在关系。若图只存表边，BFS 再快也无法给出精确列影响。
- **BFS 入队时标记 visited。** 避免环和重复扩展，记录最短跳数；每个节点只展开一次不等于只保留一条证据边。完整可达子图、最短路径和所有路径是三个不同问题，枚举所有路径可能指数增长。
- **必须承认大图截断。** maxDepth/maxNodes/maxEdges、分页、时间预算和取消信号防止高扇出爆炸；返回 truncated 与原因，不假装“全部下游”。局部遍历忽略数据库调用时约 O(Vr+Er)，实际延迟还受索引/批量邻接读取和网络影响。
- **环不必然错误。** 自更新、反馈流和递归任务会形成环；可用 SCC 压缩辅助展示，或用时态版本区分反馈。visited 防无限循环，但不会判断身份误合并，也不应无条件删除环边。

下例仅演示有界串行 BFS，不是图数据库查询实现；生产查询还要加入边类型、有效时间、分页与超时。起点计入 max_nodes，达到边界时明确返回截断。

```python
from collections import deque


def downstream(adj, start, max_depth=5, max_nodes=1000, max_edges=5000):
    if max_depth < 0 or max_nodes < 1 or max_edges < 1:
        raise ValueError("invalid traversal budget")
    queue = deque([(start, 0)])
    seen, found_edges = {start}, []
    truncated = False
    while queue:
        node, depth = queue.popleft()
        if depth >= max_depth:
            truncated = truncated or bool(adj.get(node, ()))
            continue
        for target in adj.get(node, ()):
            if len(found_edges) >= max_edges:
                return sorted(seen), found_edges, True
            if target not in seen and len(seen) >= max_nodes:
                return sorted(seen), found_edges, True
            found_edges.append((node, target))
            if target not in seen:
                seen.add(target)
                queue.append((target, depth + 1))
    return sorted(seen), found_edges, truncated
```

**区分度追问：** 一张表有十万个直接下游，你如何分页、限制成本并让用户知道结果不完整？

**来源与实现入口：** [OpenLineage 对象与 Dataset 版本模型][ol-model]、[列级关系结构][ol-column]。邻接表、BFS、SCC 与预算是平台设计建议，OpenLineage 不规定后端图存储或查询算法。

<a id="q18"></a>
### 18. 重复、乱序、丢失和失败的血缘事件怎样处理？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **采用至少一次输入假设，构建幂等投影。** 原始事件落 durable log，再异步更新 run 状态和图；采集端提供稳定 event ID 时用它，否则可在明确语义下使用 run identity、事件内容摘要等。只用 runId/eventType 去重会误丢多次 RUNNING、Facet 更新或更正事件。
- **把执行状态与事件到达顺序分开。** eventTime 是来源时间，receivedAt 是接收时间；迟到 START 不能把已 COMPLETE 的 run 简单改回运行中。状态机要处理重复终态、冲突证据、长跑任务、心跳超时和人工修正，并记录采用何种时间/权威策略。
- **输入依赖与已发布输出不等价。** START/FAIL 可证明尝试读写或计划依赖，但失败不证明目标 Dataset 的事务成功；可能有部分外部副作用。保留 observed/planned/committed 等平台状态或证据范围，必要时与 sink snapshot/commit version 对账。
- **边聚合要保留 run 证据。** 同一 Job 多次 run 的输入集合可能不同；不要因一次分支没访问某表就删除全部历史关系。可维护 current、历史 as-of 和潜在依赖视图，去重边但不丢失来源 run 和版本。
- **通过重放与对账修复，而非寄望协议 exactly-once。** Schema 校验、未知 Facet 容忍、死信、重试、采集覆盖率/延迟指标与 run reconciliation 都要设计。单条事件格式有效不能证明生命周期完整，更不能证明跨系统图已采全。

**区分度追问：** COMPLETE 比 START 先到，随后又收到带更多列血缘的 COMPLETE，你会覆盖、合并还是拒绝？依据是什么？

**来源与实现入口：** [核心 Schema][ol-schema]、[Run Cycle][ol-cycle]、[对象模型][ol-model]。幂等键、证据状态、落日志和对账策略属于平台实现，不是标准保证。

<a id="q19"></a>
### 19. Schema/作业版本变化后，如何保留历史列血缘与证据？

**预估流行度：⭐⭐⭐**

#### 标准答案要点

- **字段名不足以表达历史身份。** 表 rename、列 drop/recreate、表达式改写、UDF 升级都会改变关系。可关联 dataset version、schema version、稳定 column ID 和 job/code version；OpenLineage 列 Facet 的 field 名称本身不自动解决所有跨版本身份问题。
- **事件时间与知识时间可分开。** 保存“关系何时有效”以及“平台何时知道”，迟到更正才能同时支持业务 as-of 和审计回放。当前图是投影视图，不应覆盖掉所有历史边；原始事件与身份映射也要保留。
- **作业版本和数据版本不是同一个 ID。** 同一代码可读不同 Iceberg snapshots，同一 snapshot 可被多个作业读取。Dataset version Facet 可携带版本信息，具体与存储 snapshot/commit 的映射要由 connector/平台定义。
- **证据强度应显式可解释。** 区分 static-inferred、resolved-plan、runtime-observed、manual，以及 opaque/unresolved；置信度评分可自定义，但不冒充标准 Facet 的统一分数。一次没采到边不是确定无依赖，完整计划也不等于输出成功发布。
- **版本化查询要有成本约束。** 保留窗、实体合并/拆分历史、边压缩与快照索引共同控制体量；发布影响分析选择新版本的预期图，事故调查选择当时实际 run 的图，两者不能混用。

**区分度追问：** 同名列在两年前与现在含义完全不同，如何回答“当时哪些报表读过它”，而不污染当前图？

**来源与实现入口：** [对象模型与版本 Facet 说明][ol-model]、[列血缘固定 Schema][ol-column]、[Symlinks][ol-symlinks]。时态存储与证据评级是平台设计建议。

---

## 第三节：数据治理（7 题）

<a id="q20"></a>
### 20. 行列安全、动态脱敏与视图隔离怎样执行并防绕过？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **把策略管理与策略执行分开。** 策略可建模为 subject/role/attributes、resource、action、condition、row predicate/column mask，并有版本和审计；Catalog/Ranger Admin 保存策略不等于所有访问路径已经强制执行。真正的 enforcement point 必须可信、不可被普通用户跳过。
- **存储权限通常先控制对象/路径/密钥。** 同一个 Parquet 混有多个租户时，对象 ACL 不自然提供逐用户行过滤；可以物理拆分、隔离凭证或经过可信服务访问。Iceberg delete/DV 删除对所有合规 reader 生效，不按身份区分，不能称为 RLS 实现，也不能防止绕过格式读旧文件。
- **引擎层在可信查询路径执行。** 读取身份/策略，在分析或执行计划中加入行谓词与列掩码，并对 base-table access、UDF、缓存和写操作施加约束；可能影响谓词下推、向量化与计划缓存。Ranger 官方案例是 Hive 插件能力，不据此声称任意 Spark/Flink 都可安装相同通用插件。
- **视图层简单但容易被绕过。** 授权脱敏视图、撤销原表/底层路径访问，明确 invoker/definer 身份语义；否则用户可直接查询原表。大量人工视图有维护成本，Schema 演进也可能意外暴露列。缓存结果必须按权限边界隔离，不能把管理者结果复用于普通用户。
- **托管产品的边界要点名。** Databricks managed UC 行过滤/列掩码在受支持运行时和路径上执行；外部读取有专门兼容限制及受支持 cross-engine ABAC 路径，不是任何 REST 客户端都能直读并自动继承策略。OSS UC 与托管产品能力分别核对。
- **防绕过与故障策略是验收核心。** 不给普通用户可读全量底层文件的凭证，按角色最小权限、短期凭证和统一审计设计；评估策略缓存失效、服务不可用时 fail-closed/授权缓存的风险、过滤表达式安全与结果推断。Delete/脱敏都不是所有推断攻击的完整防线。

**区分度追问：** 用户在 SQL 中看不到 PII，却拿到 external bucket 凭证可以直接读 Parquet。哪个环节失守，怎样修复？

**来源与实现入口：** [Iceberg 删除语义][i-spec]、[Ranger Hive 官方历史案例][ranger-hive]、[UC 行列策略限制][uc-filter]、[Cross-engine ABAC][uc-cross]、[UC 最佳实践][uc-best]、[OSS v0.3.0][uc-oss]。

<a id="q21"></a>
### 21. Data Catalog 的 Pull/Push 采集怎样合并、对账和处理删除？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **先设计元数据对象与更新粒度。** 使用稳定 entity ID/URN，Schema、ownership、tags、lineage、status 等作为独立部分；更新带 source、source version/sequence、observed time、operation 和来源权限。DataHub 以 entity + aspects 建模，不必每次覆盖整份实体，也不能假定多 aspects 同时提交是全局事务。
- **Pull 适合快照和修复。** 定期抓取 HMS、数据库系统表、Catalog APIs，得到某来源范围内对象集合；实时性受周期影响，但耦合较低，适合初次导入和漏事件对账。抓取范围、权限和分页失败都要进入 checkpoint，部分结果不能当完整快照。
- **Push 适合增量低延迟。** 源系统发 create/update/delete，配合 outbox/可靠消息、幂等、序号和重放；更依赖生产者集成。DataHub MCP 表达变更提议，MCL 表达已发生的元数据变更，二者不等于“发消息后所有索引立即一致”。
- **合并不能只用平台收到时间做 last-write-wins。** 旧 Pull 快照可能晚于新 Push 到达；按源版本/完整快照边界处理，并为多个来源、人工字段与自动字段定义权威性。定期用一致边界的快照对账，搜索/图投影落后时显示 freshness 而不是伪称强一致。
- **删除需要范围和保护机制。** 只有完整、成功且范围可比的快照，才能将“上次有、本次没有”判为 stale；先 soft-delete/tombstone、保留来源与恢复路径。空结果、权限变更、连接失败或错误过滤不应批量删除目录；DataHub stateful ingestion 提供相应 checkpoint/stale 处理思路。
- **运营指标也是治理的一部分。** 采集覆盖率、source lag、重试/死信、对象数量突变、版本回退和索引延迟要可观测；Catalog 展示“已采集到什么、何时采集”，不能把未知状态当无数据。

**区分度追问：** 昨天抓到十万张表，今天因为权限故障只抓到一百张，你会怎样阻止灾难性 stale deletion？

**来源与实现入口：** [DataHub 元数据模型][dh-model]、[MCP/MCL][dh-events]、[Stateful Ingestion][dh-state]、[Atlas 类型/实体示例][atlas-types]。

<a id="q22"></a>
### 22. 规则与统计异常检测如何组成数据质量框架？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **规则要有机器可执行定义。** 绑定 dataset/version、字段、检查表达式、严重性、阈值、Owner 和失败动作；完整性用 null counts，唯一性用重复键计数，值域用边界/枚举，参照完整性用 anti-join。大表可用分区增量、近似统计或采样，但近似检查不能冒充精确唯一性证明。
- **统计检测回答“和平时是否不同”。** KS 比较连续分布的累计差异，PSI 比较分桶比例，均值/分位数/类别频率也可用于漂移。基线必须匹配业务周期、样本量与分群；PSI 可用 `sum((p-q)*ln(p/q))`，零桶需平滑。阈值要按业务与误报成本标定，不背一组数字当通用标准。
- **数据漂移不自动等于坏数据。** 大促、季节性和产品变化都可能改变分布；反之整体分布稳定也可能有少量关键主键错误。规则与统计互补，检验相关性、多重比较及新基线污染，避免一套“全字段统一阈值”。
- **阻断应发生在公共发布之前。** 写入隔离/staging 区或受控分支，验证候选版本，成功后通过受支持的提交/发布门禁让下游可见；失败隔离并保留可重放输入。若已经公开提交再告警，只能补救/回滚，不应称为阻止坏数据进入下游；多表发布需实际事务或协调设计。
- **旁路告警保持可用性，但接受传播风险。** 对非关键漂移可先记录质量结果并报警，关键合规/金额规则用 fail-closed 或暂停发布。像 Circuit Breaker 一样设计恢复、半开探测和人工豁免，但不要把“质量失败”简单等同于全平台停机。
- **框架执行与业务响应分层。** GX Checkpoint 组织验证及 Actions，Evidently 提供漂移指标；发布原子性、回滚、Owner 响应、SLO 与历史结果仍由平台负责。质量结果须关联实际数据版本，否则“今天通过”无法证明消费的是那一版。

**区分度追问：** 凌晨关键分区未通过质量检查，但下游有 7 点出报表 SLA。你如何决策、降级并避免无审计的人工跳过？

**来源与实现入口：** [GX Checkpoint 与 Actions][gx]、[Evidently Drift][drift]、[Iceberg refs][i-spec]、[REST 提交机制][i-rest]。规则编排、PSI 公式与发布门禁为平台设计说明，不是某个工具默认流程。

<a id="q23"></a>
### 23. PII 如何识别？静态、动态脱敏与 Tokenization 如何取舍？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **字段名只是弱信号，值检测也不是绝对真值。** 结合 Schema/术语/标签、正则、校验位、上下文和采样内容；规则对身份证/邮箱等结构化模式可解释、易控制，但跨语言/新格式维护成本高，普通数字误判与稀有 PII 漏检要评估。
- **分类器/NER 提高非结构化覆盖。** 可识别人名、地址或上下文实体，但依赖语言、训练数据和阈值；需要标注验证集、分类型 precision/recall、漂移监测与人工复核。规则与 ML 融合不是“ML 必然比规则准确”；样本中未检出也不证明整列不敏感。
- **静态脱敏在写入/复制前改写。** 测试数据、对外分发或不可回退的最小化场景适用；原始值若另存，访问与保留仍要治理。保留 joins、唯一性和业务约束时要选择确定性 token/映射，而不是简单把每个值都改成相同星号。
- **动态脱敏在查询时按身份返回不同结果。** 适合授权用户需看原值、其他角色只看部分值的共享数据；依赖可信引擎/视图与无绕过路径，增加执行、策略缓存和审计成本。落盘仍含原值，不解决底层文件泄露或历史物理擦除。
- **Tokenization/Hash/Encryption 不同。** Token vault 将代理标识映射到原值，vault 与密钥要隔离；无盐普通哈希可被字典攻击，确定性标识会泄露关联性，加密可逆且受密钥权限控制。伪匿名化不天然等于匿名化，日志、备份、缓存和训练样本也要处理。
- **工具与法律判断分开。** Presidio Analyzer 组合 recognizers，Anonymizer 提供变换；标签传播、角色授权、跨境与保留规则另由平台/合规体系定义。脱敏输出是否可取消 PII 标记要验证，不能因为执行了一次替换就自动去标签。

**区分度追问：** 脱敏后仍需跨表 join，但不能让低权限用户恢复原邮箱。你会如何设计 token、密钥/映射访问及误判复核？

**来源与实现入口：** [Presidio Analyzer][pii-analyzer]、[Presidio 范围与限制][pii-home]、[Anonymizer 官方说明][pii-anonymizer]、[UC 动态掩码][uc-filter]。

<a id="q24"></a>
### 24. Data Contract 如何用 CI 阻止破坏性变更？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **把协作约定变成可校验产物。** 契约绑定数据集、Owner、Schema、字段语义/单位、key/nullability、质量/SLO、分类和版本策略；与代码一同评审和版本化，CI 检查拟发布 Schema/转换/样本，而非依赖上游口头保证“不会影响你”。
- **兼容方向一定要说清。** Schema Registry 的 BACKWARD 指新消费者读旧数据，FORWARD 指旧消费者读新数据，FULL 同时满足；TRANSITIVE 对全部保留历史版本检查，不只是最近一个。具体兼容规则随 Avro/JSON Schema/Protobuf 不同；不能把“可加列”作为所有消费者都兼容的结论。
- **CI 不只做字段 diff。** 类型缩窄、required/nullability、drop/rename、枚举收缩、默认值和编码要检查；结合已登记消费者契约/血缘定位风险。单位、去重口径、时区和事件时间语义也要写入契约并测试，Schema 合法无法发现所有业务破坏。
- **发布门禁与运行时约束互补。** CI 阻止已知不兼容变更，运行时验证实际输入/输出、质量和 freshness；producer 绕过 CI 或数据语义漂移仍需监控。契约变更应有迁移期、双写/版本化输出、消费者升级与回滚计划，不是永久禁止演进。
- **契约工具不是唯一行业协议。** Schema Registry 是 Schema 兼容实现代表，并不涵盖完整数据治理契约；可采用正式契约标准或组织自定义格式，但要明确版本、执行器和失败行为。

下面是**组织自定义 YAML 草图**，不是 ODCS/OpenLineage/Schema Registry 的原生格式，也不是可直接执行的标准配置：

```yaml
contract_version: 1
id: orders-v1
dataset: catalog.prod.analytics.orders
owner: team-orders
schema:
  fields:
    order_id: {type: long, nullable: false}
    amount_cents: {type: long, nullable: false}
    currency: {type: string, nullable: false}
semantics:
  amount_cents: {unit: CNY_cent, minimum: 0}
  currency: {allowed_values: [CNY]}
quality:
  unique_key: [order_id]
  freshness_seconds: 900
compatibility:
  preserve_existing_consumer_contracts: true
publication:
  require_validation_before_publish: true
```

**区分度追问：** 上游把金额从分改为元但仍是 long，CI 的 Schema compatibility 通过了。契约还需要什么检查？

**来源与实现入口：** [Schema Registry 兼容方向/格式边界][contract]、[字段/语义元数据模型][dh-model]、[质量验证执行代表][gx]。契约结构与迁移门禁为平台建议。

<a id="q25"></a>
### 25. 术语、Owner、分类标签与审计如何建模并协作？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **先区分对象身份与业务解释。** 稳定 entity/column ID 连接技术对象；术语有独立 ID、定义、同义词与维护者；分类标签表达 PII、机密等属性，Owner/Steward 表示职责。不要用“表名字符串 + 一串标签”代替元数据模型，术语改名也不应切断关系。
- **用有类型、可版本化的元数据关联。** DataHub 以 URN/Aspect 表达 ownership、tags、glossary terms 等；Atlas Type System 区分 type、entity、classification。更新来源、权限、有效时间和人工确认状态要可追溯，自动抓取不应无条件覆盖人工业务定义。
- **血缘支持传播，但传播不是简单全下游复制。** 直接复制 PII 字段可传播标签，聚合/控制依赖可能需要不同规则；已验证不可逆脱敏输出可按政策改变分类。保留标签来源、传播路径、策略版本和 override，避免循环导致无限传播或无法解释的“全库 PII”。
- **分类与授权之间要有可信链路。** 基于标签的 ABAC 需要确认谁能修改标签、谁审批例外、何时同步到策略执行点；普通用户若能删除敏感标签来解除权限，治理控制即失效。目录展示标签不等于所有引擎已实施标签策略。
- **审计要覆盖元数据和数据访问。** 记录 actor、角色/身份上下文、resource、action、policy version、decision、run/query ID、时间和结果；保存治理改动与例外审批。审计日志最小化原始 PII、隔离访问并防篡改，别让“为了审计”成为新的泄露通道。
- **Owner 是闭环责任而非空字符串。** 检测失败、契约变更、血缘断裂和权限申请应能路由到负责人，有接管、升级和 SLA；平台用覆盖率/响应时间衡量治理，不只统计目录登记了多少张表。

**区分度追问：** 一列 PII 经 hash 后传播到一百张表，哪些标签该保留？谁能批准取消，如何审计？

**来源与实现入口：** [Atlas 历史类型系统][atlas-types]、[DataHub 模型][dh-model]、[MCP/MCL 变更][dh-events]、[UC 标签/行列治理路径][uc-filter]、[Ranger 策略案例][ranger-hive]。

<a id="q26"></a>
### 26. Atlas、DataHub、Unity Catalog、Ranger 如何分工与组合？

**预估流行度：⭐⭐⭐**

#### 标准答案要点

- **按职责选型，不按产品名背统一架构。** 通常需要技术元数据、业务术语、血缘、质量/契约、授权执行、隐私与审计；一个工具可能覆盖多个职责，但不能因为都叫 Catalog 就认为能相互替代。
- **Atlas/DataHub 是元数据与治理上下文代表。** Atlas 的类型/实体/分类可表达业务与技术对象；DataHub 的 entity/aspect、采集和事件模型支持目录/发现/血缘。它们登记了表，不自动阻止用户拿存储凭证直读文件。
- **Ranger 代表中心策略加服务插件执行。** 需要对应引擎、版本和访问路径的 plugin/集成；Hive 行过滤/列掩码案例不是全引擎承诺。策略中心的可用性、缓存、审核与访问审计需和 enforcement point 一起设计。
- **Unity Catalog 必须区分产品。** Databricks managed UC 结合受支持运行时、授权和凭证访问提供治理；OSS v0.3.0 是单独的开放实现快照，不能自动继承托管产品的 Runtime、ABAC/serverless 或全部外部引擎能力。
- **集成时明确权威性与一致性。** 表事务真相由格式/Catalog 管理，企业业务元数据可由统一目录管理，策略由授权系统执行，质量结果关联表版本。用稳定 ID、事件与对账连接，定义谁能改什么，避免双向覆盖循环和策略迟到。
- **验收看闭环，而非 UI 功能列表。** 是否覆盖关键 source/sink、支持历史事故查询、阻止绕过、拒绝不兼容发布、恢复采集故障，以及按 Owner 处理告警；没有真实演练就不声称已经具备生产级安全与恢复能力。

| 职责 | 示例实现代表 | 不能直接推断 |
|---|---|---|
| 表版本、文件集合、事务入口 | Iceberg/Hudi/Delta + 对应 Catalog/引擎 | 已有企业术语、完整血缘或跨系统事务 |
| 企业目录、类型/标签、发现、血缘上下文 | Atlas / DataHub | 所有文件访问都受强制行列授权 |
| 中心策略与引擎插件 | Ranger | 每种引擎/版本均有相同 enforcement 能力 |
| 托管目录与受治理计算/访问 | Databricks managed Unity Catalog | 同名 OSS 实现或任意 REST 客户端能力相同 |
| 质量、漂移、PII、Schema compatibility | GX / Evidently / Presidio / Schema Registry | 已自动完成发布门禁、合规判断和外部回滚 |

**区分度追问：** 公司已有 HMS、Ranger 和 DataHub，准备引入 Iceberg REST Catalog。哪些职责应保留，哪些接口需重新验证？

**来源与实现入口：** [Atlas 类型系统][atlas-types]、[DataHub 模型][dh-model]、[Ranger Hive 案例][ranger-hive]、[托管 UC][uc-filter]、[OSS UC][uc-oss]、[REST Catalog][i-rest]。

---

## 验证范围与使用建议

- 本文按固定规范/源码和注明日期的官方文档整理，星级为经验预估；建议复述时先讲数据结构与状态变化，再说明冲突、故障和版本边界。
- NDJSON、JSON、Python、YAML 与 SQL 都是局部示例，彼此独立。OpenLineage JSON 仅展示终态事件，不能据此证明整个生命周期完整；BFS 是内存算法示例，契约 YAML 是组织自定义结构。
- 已校验 26 题连续编号、三节 12/7/7 分布、节内星级降序、目录/锚点、答案/追问/来源及 56 条引用的完整性；JSON/NDJSON 解析、Python AST 与 6 项有界 BFS 局部检查、YAML 的 `Psych.safe_load` 及自定义结构检查通过。没有执行完整 OpenLineage JSON Schema 验证；局部字段检查也不证明完整协议语义。
- 56 条引用目标经 HTTP HEAD 检查可达，其中一个失效的 Spark 文档入口已替换为固定 v3.5.6 星号展开源码。可达性不等于逐句内容或片段行为验证；滚动页面与固定源码的边界仍按开头说明处理。
- **未部署 Iceberg/Hudi/Delta、Spark/Flink/Trino、Catalog、血缘后端或治理集群；未执行 SQL 引擎、并发提交、恢复、CDC、权限绕过、真实脱敏、容量/性能或互操作实验。** 文档校验、代码语法/局部算法验证和链接可达性不等于上述行为保证。
- 产品验收应补充版本兼容矩阵与代表性负载实验，特别覆盖结果未知提交、长读者与清理竞态、策略绕过、失序血缘事件和发布前质量门禁。

## 官方来源与固定实现入口

[i-spec]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/format/spec.md
[i-rest]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/open-api/rest-catalog-open-api.yaml
[i-release]: https://github.com/apache/iceberg/releases/tag/apache-iceberg-1.10.0
[i-evolution]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/docs/docs/evolution.md
[i-reliability]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/docs/docs/reliability.md
[i-producer]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/core/src/main/java/org/apache/iceberg/SnapshotProducer.java
[i-rowdelta]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/core/src/main/java/org/apache/iceberg/BaseRowDelta.java
[i-hms]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/hive-metastore/src/main/java/org/apache/iceberg/hive/HiveTableOperations.java
[hive-admin]: https://cwiki.apache.org/confluence/display/Hive/AdminManual+Metastore+Administration
[i-maint]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/docs/docs/maintenance.md
[i-queries]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/docs/docs/spark-queries.md
[i-procedures]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/docs/docs/spark-procedures.md
[i-dv]: https://raw.githubusercontent.com/apache/iceberg/apache-iceberg-1.10.0/core/src/main/java/org/apache/iceberg/deletes/BaseDVFileWriter.java
[h-type]: https://raw.githubusercontent.com/apache/hudi/release-1.2.1/hudi-common/src/main/java/org/apache/hudi/common/model/HoodieTableType.java
[h-concepts]: https://hudi.apache.org/docs/concepts/
[h-tables]: https://hudi.apache.org/docs/table_types/
[h-timeline]: https://hudi.apache.org/docs/timeline/
[h-sql]: https://hudi.apache.org/docs/sql_queries/
[h-index]: https://hudi.apache.org/docs/indexes/
[h-merger]: https://hudi.apache.org/docs/record_merger/
[h-comp]: https://hudi.apache.org/docs/compaction/
[h-cluster]: https://hudi.apache.org/docs/clustering/
[h-concurrency]: https://hudi.apache.org/docs/concurrency_control/
[d-protocol]: https://raw.githubusercontent.com/delta-io/delta/v4.0.0/PROTOCOL.md
[d-conflict]: https://raw.githubusercontent.com/delta-io/delta/v4.0.0/spark/src/main/scala/org/apache/spark/sql/delta/ConflictChecker.scala
[d-storage]: https://raw.githubusercontent.com/delta-io/delta/v4.0.0/docs/source/delta-storage.md
[d-coordinated]: https://raw.githubusercontent.com/delta-io/delta/v4.0.0/spark/src/main/scala/org/apache/spark/sql/delta/coordinatedcommits/CoordinatedCommitsUtils.scala
[d-opt]: https://raw.githubusercontent.com/delta-io/delta/v4.0.0/docs/source/optimizations-oss.md
[d-cdf]: https://raw.githubusercontent.com/delta-io/delta/v4.0.0/docs/source/delta-change-data-feed.md
[ol-model]: https://openlineage.io/docs/spec/object-model/
[ol-schema]: https://raw.githubusercontent.com/OpenLineage/OpenLineage/1.56.0/spec/OpenLineage.json
[ol-column]: https://raw.githubusercontent.com/OpenLineage/OpenLineage/1.56.0/spec/facets/ColumnLineageDatasetFacet.json
[ol-spark-column]: https://openlineage.io/docs/integrations/spark/spark_column_lineage/
[ol-spark]: https://openlineage.io/docs/integrations/spark/
[ol-flink]: https://openlineage.io/docs/integrations/flink/
[ol-sql]: https://raw.githubusercontent.com/OpenLineage/OpenLineage/1.56.0/integration/sql/README.md
[ol-cycle]: https://openlineage.io/docs/spec/run-cycle/
[ol-naming]: https://openlineage.io/docs/spec/naming/
[ol-symlinks]: https://raw.githubusercontent.com/OpenLineage/OpenLineage/1.56.0/spec/facets/SymlinksDatasetFacet.json
[spark-setops]: https://spark.apache.org/docs/3.5.6/sql-ref-syntax-qry-select-setops.html
[spark-star]: https://raw.githubusercontent.com/apache/spark/v3.5.6/sql/catalyst/src/main/scala/org/apache/spark/sql/catalyst/analysis/unresolved.scala
[atlas-types]: https://atlas.apache.org/2.0.0/TypeSystem.html
[dh-model]: https://docs.datahub.com/docs/metadata-modeling/metadata-model
[dh-events]: https://docs.datahub.com/docs/advanced/mcp-mcl
[dh-state]: https://docs.datahub.com/docs/metadata-ingestion/docs/dev_guides/stateful
[ranger-hive]: https://cwiki.apache.org/confluence/display/RANGER/Row-level+filtering+and+column-masking+using+Apache+Ranger+policies+in+Apache+Hive
[uc-filter]: https://docs.databricks.com/aws/en/data-governance/unity-catalog/filters-and-masks
[uc-cross]: https://docs.databricks.com/aws/en/external-access/cross-engine-abac
[uc-best]: https://docs.databricks.com/aws/en/data-governance/unity-catalog/best-practices
[uc-oss]: https://raw.githubusercontent.com/unitycatalog/unitycatalog/v0.3.0/README.md
[gx]: https://docs.greatexpectations.io/docs/core/trigger_actions_based_on_results/create_a_checkpoint_with_actions/
[drift]: https://docs.evidentlyai.com/metrics/explainer_drift
[contract]: https://docs.confluent.io/platform/current/schema-registry/fundamentals/schema-evolution.html
[pii-analyzer]: https://data-privacy-stack.github.io/presidio/analyzer/
[pii-home]: https://data-privacy-stack.github.io/presidio/
[pii-anonymizer]: https://raw.githubusercontent.com/microsoft/presidio/main/docs/anonymizer/index.md
