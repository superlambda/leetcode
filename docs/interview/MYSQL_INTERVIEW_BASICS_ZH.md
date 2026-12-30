# MySQL 基础与底层原理面试题（22 题）

## 阅读约定与版本口径

- **主体版本：MySQL 8.0.x，主要讨论 InnoDB；实现细节固定对照 `mysql/mysql-server` 的 `mysql-8.0.36` tag。** 这是可复核的实现快照，不代表当前最新补丁，也不是生产版本选型建议。见[8.0.36 发布说明][release36]与[固定源码入口][source-root]。
- 官方 `/doc/refman/8.0/` 手册会随 8.0 维护版本更新，**不等同于冻结的 8.0.36 手册**；涉及默认值、方法实现和小版本边界时，同时对照固定源码与明确的版本说明。5.7 历史源码固定到 `mysql-5.7.44`，不拿重定向到新版的旧手册页面证明历史行为。
- 未特别说明时，假设普通 InnoDB 表、默认 **REPEATABLE READ（RR）**、普通 B+ 树索引；空间索引、全文索引、非事务表等例外另述。锁范围还取决于实际访问路径、唯一性、是否命中及隔离级别，不能仅看 SQL 文本断言。
- **排序是面试经验上的预估频率，不是统计调查结果。** 五星为极高频，四星为高频，三星为相对低频但有区分度。同星内部仍按预估频率排序。
- 每题先给可复述的标准答案，再给区分度追问与证据入口。源码用于解释机制，不要求候选人背方法名。SQL 片段相互独立，不是一份可直接连续执行的迁移脚本；文末明确验证范围。

## 先纠正这些版本与概念边界

| 主题 | 本文口径 | 不应混淆的说法 |
|---|---|---|
| 数据字典 | 8.0 将分散的文件式元数据与旧字典体系改为集中、事务性的字典；`.frm` 不再是表定义的存储方式 | 不是简单地把 `.frm` 文件换个后缀，也不意味着用户可直接修改字典内部表 |
| Redo 文件架构 | **8.0.30** 引入动态 `innodb_redo_log_capacity` 与 `#innodb_redo/#ib_redo*` 文件组织；此前默认 `ib_logfile0/1` | **8.0.20 是 Doublewrite 存储迁到独立文件的重要分界**，不是这项 Redo 改造的分界 |
| 字符集 | 8.0 默认服务器字符集/排序规则为 `utf8mb4` / `utf8mb4_0900_ai_ci`；5.7 上游历史默认为 `latin1` / `latin1_swedish_ci` | 5.7 并非统一默认 `utf8mb3`；8.0.36 的 `utf8` 是 `utf8mb3` 的弃用别名，不是 `utf8mb4` |
| 新索引与统计能力 | 8.0 支持真实降序索引、不可见索引、列直方图；8.0.13 起支持函数索引键部分与 Skip Scan | 不可见索引仍维护；直方图不是索引；函数并非必然导致任何索引都不能使用 |
| 执行机制 | 8.0.18 引入 `EXPLAIN ANALYZE` 与 Hash Join；8.0.20 移除 Block Nested Loop 支持并扩展 Hash Join 用途；8.0 移除 Query Cache | `EXPLAIN ANALYZE` 会实际运行；8.0.36 不能照搬 5.7 的 Query Cache/BNL 执行流程 |
| 复制默认值 | 8.0.36 默认 `binlog_format=ROW`；8.0.27 起副本并行 worker 默认 4、调度默认 `LOGICAL_CLOCK`、保持提交顺序默认开启 | 不能把历史单线程重放当作全部 8.0 的默认；并行也不保证没有延迟 |
| 锁与一致性 | 无合适索引的锁定扫描可能锁住大量记录/间隙，但没有自动的“行锁升级成表 X 锁”；RR 要区分快照读与当前读 | “没索引就表锁”“RR 所有场景绝无幻读”都不准确 |
| 持久性与交付语义 | 内部 2PC 协调引擎与 Binlog；可靠持久化还依赖刷盘设置和存储系统 | 2PC 不保证客户端重试 exactly-once，也不能单独保证任意故障切换零丢失 |

版本入口见[8.0 新特性][new-features]、[Redo][redo]、[Doublewrite][doublewrite]、[函数索引][create-index]、[Hash Join][hash-join]与[复制配置][replica-options]；字符集默认值另对照[5.7 构建源码][charset57-source]和[8.0 构建源码][charset80-source]。

## 题目索引

| 编号 | 题目 | 预估流行度 |
|---|---|---|
| 1 | [InnoDB 为什么用 B+ 树，而不是 B 树或哈希索引？](#q01) | ⭐⭐⭐⭐⭐ |
| 2 | [聚簇索引、二级索引、回表与覆盖索引如何实现？主键怎么选？](#q02) | ⭐⭐⭐⭐⭐ |
| 3 | [联合索引为什么遵循最左前缀？范围、排序与 ICP 有什么边界？](#q03) | ⭐⭐⭐⭐⭐ |
| 4 | [四种隔离级别如何实现？RR 是否彻底解决幻读？](#q04) | ⭐⭐⭐⭐⭐ |
| 5 | [MVCC、Undo 版本链与 ReadView 的可见性算法是什么？](#q05) | ⭐⭐⭐⭐⭐ |
| 6 | [行锁、间隙锁、Next-Key Lock 与意向锁分别锁住什么？](#q06) | ⭐⭐⭐⭐⭐ |
| 7 | [Redo、Undo 与 Binlog 有什么区别？WAL 为什么有效？](#q07) | ⭐⭐⭐⭐⭐ |
| 8 | [内部两阶段提交、组提交与崩溃恢复如何协作？](#q08) | ⭐⭐⭐⭐⭐ |
| 9 | [如何解读 EXPLAIN？优化器怎样根据统计信息与成本选计划？](#q09) | ⭐⭐⭐⭐ |
| 10 | [为什么“有索引却没用上”？常见索引失效说法哪里不准确？](#q10) | ⭐⭐⭐⭐ |
| 11 | [InnoDB 如何实现 ACID？事务提交后到底保证了什么？](#q11) | ⭐⭐⭐⭐ |
| 12 | [InnoDB 如何检测死锁、选择牺牲事务？与锁等待超时有什么区别？](#q12) | ⭐⭐⭐⭐ |
| 13 | [如何从执行机制分析慢查询、深分页、排序与临时表？](#q13) | ⭐⭐⭐⭐ |
| 14 | [主从复制、半同步、并行复制与读写分离如何取舍？](#q14) | ⭐⭐⭐⭐ |
| 15 | [Buffer Pool、脏页、Checkpoint 与 Doublewrite 如何配合？](#q15) | ⭐⭐⭐⭐ |
| 16 | [InnoDB 与 MyISAM 的事务、锁、索引组织和恢复能力有什么区别？](#q16) | ⭐⭐⭐⭐ |
| 17 | [乐观锁与悲观锁如何落到 SQL 和 InnoDB 机制上？](#q17) | ⭐⭐⭐⭐ |
| 18 | [类型、字符集与排序规则怎样影响存储、索引和比较语义？](#q18) | ⭐⭐⭐⭐ |
| 19 | [一条 SQL 从客户端到结果返回经历什么？JOIN 如何执行？](#q19) | ⭐⭐⭐ |
| 20 | [分库分表有哪些路由和事务难题？与中间件/NewSQL 如何取舍？](#q20) | ⭐⭐⭐ |
| 21 | [事务性字典、原子 DDL、Online DDL 与 Instant DDL 有什么区别？](#q21) | ⭐⭐⭐ |
| 22 | [InnoDB 数据页与行格式如何组织？页分裂、行溢出与碎片为什么发生？](#q22) | ⭐⭐⭐ |

---

<a id="q01"></a>
## 1. InnoDB 为什么用 B+ 树，而不是 B 树或哈希索引？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **把一次 I/O 的单位与树节点对应起来。** InnoDB 普通索引按页组织，默认页大小为 16 KiB，可在实例初始化时配置。内部节点记录主要是分隔键、子页号及记录开销，不携带完整用户行；聚簇索引叶页存放行记录。因此每个内部页能放更多分隔项，单层扇出更大。
- **树高影响冷页查找的读页次数。** 若页可用空间为 `P`，内部项大小为 `K + 子页号 + 记录开销`，扇出约为二者之商；树高约为 `log_F(N)`。在同页大小、同键宽度下，B 树内部节点还携带数据载荷，通常降低扇出、提高树高。B+ 树因此常用少量层级索引大量记录；上层页又常驻 Buffer Pool，实际物理 I/O 不等于树高。
- **B+ 树把数据访问集中到叶层。** 等值查询沿根到叶定位，范围查询先找到起点，再按叶页前后链接及页内记录顺序扫描，避免为每条结果重新从根查找。叶页是逻辑索引顺序相邻，**不保证文件页号或磁盘块物理连续**；预读与缓存可进一步减少读取成本。
- **比较不是“B 树完全不能做范围查询”。** B 树也能按序遍历，但数据分散在多层，范围扫描的组织通常不如 B+ 树统一叶层及叶链直接；B 树有些命中可在内部层提前结束。选择取决于工作负载，不存在所有场景 B+ 树都更快的定理。
- **哈希不保留可比较的键序。** 哈希将键映射到桶，邻近键不保证落在邻近桶，通常适合等值定位；对 `k BETWEEN x AND y`、前缀查找、`ORDER BY k`，不能靠桶顺序确定连续区间，往往要检查大量桶或额外维护有序结构。冲突处理、扩容和内存局部性也有成本。
- **不要混淆 InnoDB 的自适应哈希索引（AHI）。** AHI 可基于热点 B+ 树访问建立内存哈希加速路径，不是用户用 `CREATE INDEX ... USING HASH` 给普通 InnoDB 表建一个替代 B+ 树的持久索引。空间索引是 R-tree，也不属于本题普通索引口径。

### 区分度追问

主键从 8 字节整数改为很长的字符串，为什么可能同时增加树高、缓存占用和写放大，而不是只增加主键索引空间？

### 来源与实现入口

[索引组织][index-types]；`btr_cur_search_to_nth_level` 等搜索路径见[btr0cur.cc][src-btr-cur]，页链接与分裂见[btr0btr.cc][src-btr-btr]；[AHI 官方说明][ahi]。

---

<a id="q02"></a>
## 2. 聚簇索引、二级索引、回表与覆盖索引如何实现？主键怎么选？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **InnoDB 的表数据就是聚簇索引叶层的行记录。** 行按聚簇键组织，叶记录包含普通列及事务隐藏字段，长列可能只保留页外引用；不是在叶节点存一个固定物理行地址，再去独立堆文件读取整行。
- **聚簇键有明确选择顺序。** 优先显式 `PRIMARY KEY`；没有时，选择第一个所有列均 `NOT NULL` 的 `UNIQUE` 索引；仍没有才创建 `GEN_CLUST_INDEX`，使用 6 字节隐藏 `DB_ROW_ID`。所以“没有主键就必定生成隐藏 ID”不成立，隐藏 ID 也不是用户可直接访问的自增列。
- **二级索引叶记录含二级键与聚簇键字段。** 通常说“存主键值而不是行指针”，更准确是存聚簇键；没有显式主键时也必须能定位聚簇记录。已存在于二级键中的聚簇键字段不必机械重复存储，内部索引构造会补齐所需字段。
- **回表是第二次树查找。** 用二级键找到候选项，提取聚簇键，再搜索聚簇树，取得非索引列或验证记录。不是从二级页保存的磁盘偏移直接跳到行。大量候选记录的随机回表，可能比顺序扫描聚簇索引更贵。
- **覆盖索引减少数据获取型回表，但不是绝对“零聚簇访问”。** 所需列都能由某个二级索引提供时可覆盖读取；然而二级记录没有聚簇记录那套完整 MVCC 隐藏字段/版本链。删除标记、页级可见性判断不确定等情况下，仍可能读取聚簇记录并重建旧版本，见 `row_search_mvcc` 的相关分支。
- **主键设计会传播到全部二级索引。** 短、稳定的键减少索引条目大小与缓存压力；单调增长键通常减少随机插入和分裂，但可能出现右端页热点。随机 UUID 不等于不能用，需评估编码长度、插入局部性与分布式生成要求；修改聚簇键还会影响行位置和二级定位信息。

```sql
-- 独立示例：表有 PRIMARY KEY(id)、INDEX idx_abc(a, b, c)。
SELECT id, a, b FROM t WHERE a = 1;      -- 有覆盖访问条件
SELECT payload FROM t WHERE a = 1;       -- payload 不在该索引中，通常需回表
```

### 区分度追问

为什么执行计划显示 `Using index`，在某些并发快照读取场景中仍可能访问聚簇索引？

### 来源与实现入口

[聚簇与二级索引][index-types]、[多版本实现][multi-versioning]；索引内部字段构造见[dict0dict.cc][src-dict]，二级到聚簇读取与历史版本判断见[row0sel.cc][src-row-select]。

---

<a id="q03"></a>
## 3. 联合索引为什么遵循最左前缀？范围、排序与 ICP 有什么边界？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **联合键按字典序比较。** 索引 `(a,b,c)` 先按 `a`、再按相同 `a` 内的 `b`、最后按相同 `(a,b)` 内的 `c` 排序。`a=1 AND b=2` 可定位连续区间；只给 `b=2` 时，匹配记录可能分散在每个 `a` 分组中，不能直接得到单个常规左前缀区间。
- **分别讨论定位、过滤与覆盖。** 对 `a=1 AND b>10 AND c=3`，前两列通常决定主要扫描区间；区间内不同 `b` 的 `c=3` 不是一个连续精确子区间。`c` 仍可用于索引侧过滤或覆盖，某些端点构造也可能利用后续键；“遇到范围条件后后面所有索引列都失效”过度简化。
- **ICP 把可用条件提前到回表之前。** InnoDB 的 Index Condition Pushdown 针对二级索引：存储引擎读取索引项后先检查可下推的条件，不满足就不取完整聚簇行，减少回表。它通常不能减少必须扫描的整个索引区间，不可下推条件仍留给 Server；`Using index condition` 与覆盖的 `Using index` 含义不同。
- **最左前缀不是优化器的绝对禁令。** 8.0.13 起的 Skip Scan 可在适用时枚举缺失前导列的不同值，对后续键分别做范围扫描。8.0.36 有单表、引用列须被索引覆盖、无 `GROUP BY`/`DISTINCT` 等限制，且受成本选择影响；前导列不同值很多时，枚举往往不划算。
- **排序要匹配有效扫描顺序。** 常量前缀可被消去，例如 `a=1 ORDER BY b,c` 有机会使用 `(a,b,c)` 的有序访问；跨多个 `a` 分组仅 `ORDER BY b` 通常不满足全局顺序。联合索引某列范围定位与后续排序也须共同分析，不能只看 WHERE 用了索引。
- **8.0 的降序/不可见索引是独立能力。** `(a ASC,b DESC)` 可支持对应混合方向的扫描，不只是历史反向扫描；不可见索引默认不供优化器选择，但仍占空间、参与写维护且唯一性仍检查，不能隐藏主键。隐藏用于评估删除影响，不等于已省下维护成本。

### 区分度追问

`WHERE a=1 AND b>10 AND c=3` 为什么即使不能靠 `c` 大幅缩小定位区间，把 `c` 留在索引中仍可能显著减少 I/O？

### 来源与实现入口

[联合索引][multiple-indexes]、[范围优化与 Skip Scan][range-optimization]、[ICP][icp]、[降序索引][descending]、[不可见索引][invisible]；Skip Scan 适用性检查见[index_skip_scan_plan.cc][src-skip-scan]。

---

<a id="q04"></a>
## 4. 四种隔离级别如何实现？RR 是否彻底解决幻读？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **隔离级别由版本可见性与锁策略组合实现，不只是锁多少。** 一致性非锁定读使用 MVCC；`SELECT ... FOR UPDATE/FOR SHARE` 与通常的 `UPDATE/DELETE` 面向当前记录状态并设置锁。非锁定不代表不需要 MDL、内部 latch，也不代表 DML 不加锁。

| 隔离级别 | 普通读取的主要机制 | 锁定读/DML 的关键差异 |
|---|---|---|
| READ UNCOMMITTED | 读取较新版本而不执行通常的快照可见性保护，可能脏读 | 写操作仍需锁，不是完全无锁模式 |
| READ COMMITTED | 每次一致性读采用新的语句级快照 | 通常禁用 Gap Lock，但外键检查和重复键检查等例外保留；不匹配记录的锁可提前释放 |
| REPEATABLE READ | 通常首次一致性读建立快照，事务内后续一致性读复用 | 范围锁定访问通常使用 Next-Key Lock；完整唯一键命中等值查找可只锁记录 |
| SERIALIZABLE | 普通 SELECT 在非自动提交/显式事务场景按规则转换为共享锁定读 | 独立自动提交只读 SELECT 可以一致性非锁定读；不能概括成所有 SELECT 无条件 `FOR SHARE` |

- **RR 的快照建立不一定发生在 BEGIN。** 普通 `START TRANSACTION` 后还未一致性读，快照可能尚未建立；RR 下 `START TRANSACTION WITH CONSISTENT SNAPSHOT` 是显式提前建立一致性快照的方式。RC 则每次一致性读取新的可见性边界。
- **快照读中的“没有新行”不靠锁住整张表。** 同一 RR ReadView 会排除他人在快照之后提交的插入，所以重复快照查询不出现这些新行；写事务仍可插入，读事务只是看不见。
- **当前读中的范围保护依赖 Next-Key。** 对扫描的记录与前方间隙加锁，阻止其他事务在受保护范围插入，从而保护后续锁定查询。保护范围由索引扫描决定，不等于任意业务谓词自动被完整表达。
- **混用读取模式仍有边界。** 当前读/DML 可看到或操作比旧快照更新的记录，自身修改又对本事务可见，后续快照读因此可能出现原先看不到但被自己修改的行。RR 也不等于所有并发历史都可串行化；例如未锁住相关谓词/约束时，跨多行决策仍可能出现写偏差。

### 区分度追问

事务 A 在 RR 下先做普通 SELECT，事务 B 插入并提交，A 再 `UPDATE` 相应范围，最后普通 SELECT：为什么不能直接用“快照固定，所以永远看不到新行”回答？

### 来源与实现入口

[隔离级别][isolation]、[一致性非锁定读及自身修改例外][consistent-read]、[锁定读][locking-reads]、[语句设置的锁][locks-set]；ReadView 生命周期见[read0read.cc][src-read]。

---

<a id="q05"></a>
## 5. MVCC、Undo 版本链与 ReadView 的可见性算法是什么？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **隐藏字段在聚簇记录中。** `DB_TRX_ID` 为 6 字节，记录最近插入/更新该版本的事务 ID；删除标记也按更新处理。`DB_ROLL_PTR` 为 7 字节，指向 Undo 记录，用于重建前一个版本，再继续沿旧版本的回滚指针查找。没有可用用户聚簇键时才另需 6 字节 `DB_ROW_ID`。
- **Undo 不是一串完整历史行副本。** Update Undo 保存恢复旧值所需的信息，读取路径把当前记录及 Undo 内容组合成旧版本，再逐版本判定可见性。二级索引没有这套完整隐藏字段和版本链，必要时转到聚簇索引判断。
- **ReadView 保存快照时活跃读写事务集合和边界。** 设 `L` 为最小活跃事务 ID，`H` 为当时下一可分配的事务 ID，`A` 为有序活跃 ID 集合，`C` 为快照创建者。集合排除创建者；集合为空时 `L=H`。这里只讨论事务 ID，可见性高水位不要和 purge 使用的事务序号边界混为一谈。

```text
对候选版本的 trx_id = T，按顺序判断：
1. T < L 或 T == C          => 可见
2. T >= H                  => 不可见
3. L <= T < H 且 T 不在 A   => 可见（快照创建前已经结束）
4. L <= T < H 且 T 在 A     => 不可见（快照创建时仍活跃）
不可见时沿 Undo 重建更旧版本继续判断；找不到则该行不可见。
```

- **源码命名反直觉。** 数值较小的 `L` 对应 `m_up_limit_id`，数值较大的 `H` 对应 `m_low_limit_id`；`ReadView::changes_visible` 在中间区间对 `m_ids` 二分查找，**不在集合中才可见**。不能照 `up/low` 的字面猜方向。
- **具体例子。** 若 `A={11,15}`、`L=11`、`H=18`、`C=14`，版本 10 可见，11/15 不可见，14 自身可见，16 可见，18 不可见。版本 16 可见不是因为它比创建者小，而是因为它在快照高水位之前且不属于当时活跃集合。
- **RR/RC 的核心差异是快照生命周期。** RR 复用事务的一致性快照；RC 每次一致性读取新的快照，已结束的他人事务会从新快照活跃集合中消失。实现可复用 ReadView 对象，但对象复用不等于语义上复用旧快照。
- **历史清理受最老快照约束。** Insert Undo 提交后无需给其他事务重建“插入之前的行”，可回收；Update Undo 同时服务回滚和 MVCC，必须等相关快照不再需要后才能 purge。长事务/长快照会拖延 Undo 历史与删除标记清理，增加空间和读取链成本。

### 区分度追问

事务已经提交，为什么其 Update Undo 不一定立刻删除？如果一个只读事务持续数小时，会影响哪些资源？

### 来源与实现入口

[多版本实现][multi-versioning]、[Undo][undo]；精确算法见[read0types.h：ReadView::changes_visible][src-readview]，生成与复用见[read0read.cc][src-read]，历史读取见[row0sel.cc][src-row-select]。

---

<a id="q06"></a>
## 6. 行锁、间隙锁、Next-Key Lock 与意向锁分别锁住什么？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **InnoDB 的记录锁施加在索引记录上，而非抽象业务行地址上。** 内部可按表空间/页号/记录 heap number 等信息管理记录锁，锁对象还带模式与记录位图；索引页分裂和记录移动时有锁维护。走二级索引的排他锁定访问也可能锁相应聚簇记录，不能认为只锁一个索引即可。
- **Record Lock 保护已有索引项。** S/S 兼容，S/X 与 X/X 冲突。即使没有用户索引，也存在 InnoDB 的聚簇组织；无合适搜索索引的锁定全扫描会扫描并可能锁住大量记录和范围，**不是自动升级成表 X 锁**。RC 的非匹配锁释放与 RR 的范围锁不能混为一谈。
- **Gap Lock 保护记录之间的空隙。** 目的主要是禁止在该间隙插入，不锁住一个不存在的“行”。纯 Gap S 与 Gap X 可以共存，名称不应套用普通记录 S/X 兼容矩阵；它们仍会阻塞插入。
- **Next-Key = 记录锁 + 前方间隙锁。** 例如相邻键为 10、20，对键 20 的 Next-Key 区间可表示为 `(10,20]`；还需考虑首尾及 supremum。RR 的范围锁定读常使用它防止受保护区间出现新记录。完整唯一键等值查询**命中已有记录**通常只需记录锁；未命中或只给复合唯一键部分列，不能照搬此例外。
- **插入意向锁是一类 Gap Lock。** 同一间隙中插入不同位置的事务可表达非冲突意图并并行，但仍会等待覆盖目标插入位置的阻塞间隙/Next-Key 锁；不是“插入意向永不等待”。RC 通常不使用普通范围 Gap Lock，但外键和重复键检查例外仍可能需要它。
- **IS/IX 是表级声明，避免逐条查行锁。** 获取记录 S/X 前声明相应 IS/IX，表级 S/X 请求据此判断能否与已有行级操作兼容。意向锁自身不锁具体行，也不使两个不同记录上的 X 锁互相冲突。

| 新请求与已有锁（对称理解） | IS | IX | 表 S | 表 X |
|---|---|---|---|---|
| IS | 兼容 | 兼容 | 兼容 | 冲突 |
| IX | 兼容 | 兼容 | 冲突 | 冲突 |
| 表 S | 兼容 | 冲突 | 兼容 | 冲突 |
| 表 X | 冲突 | 冲突 | 冲突 | 冲突 |

- **事务锁与 latch/MDL 要分开。** 记录锁通常随事务结束释放，某些 RC 非匹配锁可早释放；页 latch 保护短时间的内存结构操作，不按用户事务生命周期持有；Server 的 MDL 保护表定义，普通查询也会参与，可让 DDL 长时间等待。

### 区分度追问

两个事务能同时持有同一个间隙的 Gap Lock，为什么第三个事务仍无法向该间隙插入？

### 来源与实现入口

[锁类型与兼容性][locking]、[具体语句的锁][locks-set]、[锁定读][locking-reads]；记录锁与位图维护见[lock0lock.cc][src-lock]，等待处理见[lock0wait.cc][src-lock-wait]。

---

<a id="q07"></a>
## 7. Redo、Undo 与 Binlog 有什么区别？WAL 为什么有效？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

| 日志 | 层次与主要内容 | 核心职责 |
|---|---|---|
| Redo | InnoDB；定位到页及记录/页操作的物理逻辑重做信息 | 恢复尚未落到数据文件的修改，支撑持久性与恢复 |
| Undo | InnoDB；撤销操作及重建旧值所需信息 | 事务回滚的原子性、MVCC 历史版本 |
| Binlog | Server；语句事件或行变化事件及事务边界 | 复制、时间点恢复，与引擎提交协调 |

- **“Redo 物理、Undo 逻辑”只是入门分类。** Redo 不是重新执行 SQL，也不是每次把整个 16 KiB 页原样记录；存在插入记录、就地更新等操作类型，也有页级操作。Undo 不是可随意重放的反向 SQL 文本。Undo 页自身的持久化修改也需要 Redo 保护，三者不是彼此完全独立的文件堆。
- **WAL 的约束是日志先于对应数据页持久化。** 修改先发生在 Buffer Pool，Redo 进入日志缓冲；脏页写出前，必须确保覆盖该页修改 LSN 的 Redo 已持久化。这个约束并不要求对应 SQL 事务已经提交，未提交修改也可能随脏页落盘，随后由 Undo 回滚。
- **性能收益来自聚合与延迟数据写。** 把分散数据页修改先记录到顺序追加的日志，让多个事务/修改共享同步成本，再由后台合并刷新脏页；减少“每改一行立刻随机刷数据页”的压力。最终数据页随机写并没有消失，日志也不等于没有 `fsync` 延迟。
- **Redo 有 LSN 与循环容量约束。** 修改持续追加，checkpoint 推进后旧区域才可复用；脏页刷新跟不上会扩大 checkpoint age，逼近容量上限可迫使前台等待。LSN 表示日志位置，不是事务编号或 Binlog 位点。
- **mtr 不等于用户事务。** Mini-transaction 将底层页修改/Redo 记录组与 latch 释放组织起来；一个 SQL 事务可包含很多 mtr。Redo 恢复要处理完整记录组边界，不能把每个 mtr 结束当作业务 COMMIT。
- **版本与默认值必须标明。** 8.0.30 起可用 `innodb_redo_log_capacity` 动态调整容量，采用 `#innodb_redo/#ib_redo*`；之前默认两个 `ib_logfile` 循环文件。8.0.36 的 `innodb_flush_log_at_trx_commit=1` 是默认持久化策略，但还要结合 Binlog 与操作系统/设备兑现同步的能力，不能单靠“有 Redo”声称绝不丢数据。

### 区分度追问

为什么未提交事务的脏页可以落盘？如果随后崩溃，如何避免把这部分数据当作已经提交的数据？

### 来源与实现入口

[Redo][redo]、[Undo][undo]、[Binlog][binlog]；Redo 应用分派见[log0recv.cc][src-log-recv]，mtr 分组见[mtr0mtr.cc][src-mtr]，刷页前日志同步见[buf0flu.cc][src-buf-flush]。

---

<a id="q08"></a>
## 8. 内部两阶段提交、组提交与崩溃恢复如何协作？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **协调的是两种持久状态。** 开启 Binlog 的事务既要让引擎提交，也要留下可用于复制/恢复的完整 Binlog 事务。如果独立处理，可能产生“引擎提交而 Binlog 无记录”或“Binlog 有事务而引擎回滚”的不一致。内部事务协调器把 InnoDB prepare 状态与 Binlog 提交决策联系起来；这不是应用层跨多库 XA 的同义词。

```text
通常的事务路径（省略优化分支）：
修改行、生成 Undo/Redo
    -> InnoDB prepare（使事务可由恢复阶段决定提交或回滚）
    -> Binlog 组提交 FLUSH（事务缓存写入文件）
    -> Binlog SYNC（按 sync_binlog 策略同步）
    -> 引擎 COMMIT（组提交中的提交阶段）
    -> 向客户端返回结果
FLUSH、SYNC、引擎提交是不同阶段，不是每事务固定两次独立 fsync。
```

- **持久化顺序与组提交是实现重点。** 引擎 prepare、组阶段日志刷新协作，使恢复能够识别待决事务及协调器决策；多个事务可共享 Redo/Binlog 同步，既保留提交边界又摊薄磁盘同步成本。`ordered_commit` 有排队、阶段切换和提交顺序控制，不能只画一条不含并发的简化流程就声称完成了机制解释。
- **恢复必须识别完整事务，不是“看到任意 Binlog 片段就提交”。** 扫描有效 Binlog 事务边界与 `Xid_log_event` 等建立内部 XID 提交集合；对引擎 recovered prepared 事务，据协调器信息决定提交或回滚。尾部不完整记录、校验/边界错误要另处理，不能当作已提交事务。

| 崩溃位置（假设持久化策略可靠） | 恢复原则 |
|---|---|
| 事务尚未形成可提交决策 | 未提交修改由 Undo 撤销，不能因数据页已落盘就算提交 |
| 引擎已 prepare，但没有完整持久 Binlog 提交决策 | 待决事务通常回滚 |
| 完整 Binlog 决策已持久，引擎仍处于 prepare | 恢复时完成引擎提交 |
| 引擎已提交，客户端未收到响应 | 数据可能已提交，客户端处于结果未知状态 |

- **“双 1”是重要条件，不是无条件承诺。** `innodb_flush_log_at_trx_commit=1`、`sync_binlog=1` 配合可靠存储，是保证引擎与 Binlog 持久状态的重要配置；关闭相应同步会扩大故障窗口。硬件谎报同步成功、日志损坏等不在简单配置保证之外被自动解决。
- **重放不重复与请求不重复是两件事。** Redo 恢复结合页/日志 LSN 和完整记录组处理，协调器避免把同一个待决内部事务作互相矛盾的决策；但客户端超时后重新发送业务 SQL，是新事务，仍可能重复扣款/插入。需要业务幂等键或结果确认，内部 2PC 不提供端到端 exactly-once；它也不单独解决异步复制的切换丢失窗口。

### 区分度追问

如果 Binlog 已持久而 COMMIT 响应在网络中丢失，客户端应把它当作失败吗？为什么仅有 2PC 不能阻止一次重试执行第二遍？

### 来源与实现入口

[Binlog][binlog]、[持久性配置][innodb-parameters]；组提交见[binlog.cc：MYSQL_BIN_LOG::ordered_commit][src-binlog]，XID 恢复决策见[sql/binlog/recovery.cc][src-binlog-recovery]，引擎日志同步见[ha_innodb.cc][src-handler]。

---

<a id="q09"></a>
## 9. 如何解读 EXPLAIN？优化器怎样根据统计信息与成本选计划？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **`type` 是访问/连接方式，`key` 是实际选中的索引。** 常见 `const`、`eq_ref`、`ref`、`range`、`index`、`ALL` 分别描述常量定位、唯一等值连接、非唯一等值访问、范围、全索引扫描、全表扫描等。`possible_keys` 只是候选；`key` 非空不保证高效，`type=index` 可能扫描整个覆盖索引。不能把名称顺序当作脱离行数、宽度和缓存的绝对性能排名。
- **`rows`/`filtered` 揭示估算，不是实测。** InnoDB 的 `rows` 是预计检查行数，`filtered` 是表条件后的预计保留比例，约 `rows × filtered / 100` 条进入下一连接阶段；连接、聚合、LIMIT 又会改变结果量。`key_len` 可帮助判断用于访问的键长度，但不等于所有参与过滤的索引列长度，需考虑 NULL/变长编码。

| `Extra` 常见内容 | 应该如何解释 |
|---|---|
| `Using index` | 所需列可由该索引提供，即覆盖访问；仍注意 MVCC 的聚簇验证例外 |
| `Using index condition` | ICP 在引擎索引项上先过滤，再决定是否取完整行 |
| `Using where` | 存在需进一步应用的过滤条件，不自动等于“索引没用” |
| `Using filesort` | 需要额外排序，不代表必定写磁盘文件 |
| `Using temporary` | 需要内部临时表，不代表必定磁盘临时表 |

- **统计信息是选择性估计的输入。** InnoDB 持久索引统计通过抽样页、random dive 等估计基数；默认 `innodb_stats_persistent_sample_pages=20` 是 8.0.36 的口径，不是每次精确全表计数。采样误差、数据倾斜和统计陈旧会使估算偏离，持久化只表示可保存，不表示实时精确。
- **成本模型比较的是预计工作量。** 优化器考虑扫描行/页、CPU 比较、回表随机读取、缓存情况、连接顺序、排序/临时表等；低选择性二级索引要大量回表时，全扫描可能更便宜。可通过 `ANALYZE TABLE`、优化器 trace 与实测定位误估，索引 hint 应作为有证据的干预而非第一反应。
- **8.0 直方图补充列分布信息。** `singleton` 按单值、`equi-height` 按值范围描述分布，有助于非索引列等条件的选择性估计。它不是新的查找结构，也不能完整表达任意多列相关性；8.0.36 通常显式用 `ANALYZE TABLE ... UPDATE HISTOGRAM` 管理，不应认为普通 DML 后实时自动刷新。
- **`EXPLAIN ANALYZE` 自 8.0.18 起实际执行。** 它显示迭代器实际时间、行数和循环次数，适合核对估算偏差，但会消耗 CPU/I/O，可能等待锁；支持的多表 UPDATE/DELETE 尤其要审慎。不能把普通 EXPLAIN 的“只解释”性质套用到它。

```sql
-- 以下假设 t 有相应列与索引；这些命令不会在本文编写时执行。
EXPLAIN FORMAT=TREE SELECT id FROM t WHERE a = 1;
EXPLAIN ANALYZE SELECT id FROM t WHERE a = 1;  -- 会实际运行查询
ANALYZE TABLE t UPDATE HISTOGRAM ON c WITH 64 BUCKETS;
```

### 区分度追问

如果 `rows` 估计为 100，但实际读取 100 万，怎样区分统计陈旧、单列倾斜与多列相关性造成的误估？

### 来源与实现入口

[EXPLAIN 字段][explain-output]、[EXPLAIN ANALYZE][explain]、[持久索引统计][persistent-stats]、[成本模型][cost-model]、[直方图][histograms]、[优化器 trace][optimizer-trace]。

---

<a id="q10"></a>
## 10. 为什么“有索引却没用上”？常见索引失效说法哪里不准确？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **先区分三个问题。** ① 条件不能形成有效索引范围；② 有候选索引但成本模型没选；③ 实际使用了覆盖扫描/ICP，却没有想象中的等值定位。“索引失效”这个词容易把三者混在一起，应该结合 `type/key/rows/Extra` 与实际执行判断。
- **对索引列做不匹配的变换，通常破坏按原值排序的定位能力。** 普通索引 `created_at` 无法直接按 `DATE(created_at)` 的值序定位，常可改为半开时间范围。8.0.13 起可建立函数索引键部分，或使用受支持的生成列索引；查询表达式、类型和排序规则仍须匹配，不能说“出现函数就一定不用索引”。
- **隐式转换要看转换发生在哪一侧。** 字符串索引列与数字比较，例如 `str_col=1`，很多字符串可能转换为同一个数字，如 `'1'`、`' 1'`、`'1a'`，无法靠原字符串序做快速等值查找；反之对常量进行合适转换，并不必然损害索引。还要检查连接双方的类型、字符集与 collation 是否一致。
- **LIKE 的关键是可定位的前缀。** 合适排序规则下 `LIKE 'abc%'` 有机会提取范围，再验证条件；`LIKE '%abc'` 没有固定左前缀，普通 B+ 树通常无法缩小范围。后者仍可能选择覆盖索引扫描，“不能范围定位”不等于“不会读任何索引”。全文检索是不同检索语义，也不自动替代任意子串搜索。
- **OR、NULL、不等号都不是固定失效口诀。** OR 条件可能使用 Index Merge 或单个可用范围，也可能全扫描；索引可以存 NULL，`IS NULL` 不必然失效；`!=`/`NOT IN` 等要看结果比例与优化器能否构造范围。结果占比很大时，回表代价会让扫描更便宜，没有通用“超过某个百分比必不用索引”的常数。
- **联合索引和排序需看完整路径。** 缺失前导列可导致常规定位困难，但可能用 Skip Scan；范围后的列可过滤/覆盖；WHERE 和 ORDER BY 的索引需求也可能冲突。不可见索引默认不被选择，前缀索引则不保存完整列，不能当作任意完整字符串的覆盖/排序保证。

```sql
-- 假设 created_at 为 DATETIME，存在普通 created_at 索引。
-- 常见改写；边界应按实际时区和列类型确定。
SELECT * FROM events
WHERE created_at >= '2025-01-01 00:00:00'
  AND created_at <  '2025-01-02 00:00:00';

-- 独立示例，MySQL 8.0.13+ 的函数索引键部分：
CREATE INDEX idx_day ON events ((DATE(created_at)));
```

### 区分度追问

为什么 `VARCHAR` 索引列与数字 `1` 比较不能简单地把数字转换成字符串 `'1'` 后使用等值索引？这样会不会改变原查询的语义？

### 来源与实现入口

[索引使用][index-use]、[隐式类型转换][type-conversion]、[函数索引][create-index]、[范围优化][range-optimization]、[索引排序][order-by]、[不可见索引][invisible]。

---

<a id="q11"></a>
## 11. InnoDB 如何实现 ACID？事务提交后到底保证了什么？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **Atomicity：依靠 Undo 和事务状态管理。** 多条修改在事务回滚时按 Undo 撤销；崩溃后先恢复日志状态，再撤销未完成事务等。SQL 语句出错和整个事务失败不是同义词，尤其锁等待超时默认只回滚当前语句，应用必须确认剩余事务的状态。
- **Consistency：不是数据库自动理解业务规则。** 主键/唯一键、外键、受支持的 CHECK 约束与正确的事务逻辑共同维护约束。跨行余额总和等业务不变量，需要恰当的锁定、条件更新或更强隔离；MVCC 不会自动保证所有读后决策正确。8.0.16 起支持并默认实施 CHECK 约束（也可显式声明 `NOT ENFORCED`），不能拿早期仅解析忽略的行为套给 8.0.36。
- **Isolation：由锁、MVCC 与访问路径实现。** 一致性读减少读写冲突，写与锁定读仍依靠记录/范围锁；隔离越强通常阻塞和竞争越多。RR 不是无条件串行化，使用哪些索引、锁定哪些条件，直接影响业务正确性。
- **Durability：依靠 WAL、持久化策略和恢复协议。** 不要求提交时把所有数据页刷盘；先保证必要日志可靠，再异步落数据页。开启 Binlog 后还需协调其提交记录，内部 2PC 和组提交解决相应顺序与一致性问题。
- **区分写到日志缓冲、写到 OS 缓存、可靠同步。** 8.0.36 的 `innodb_flush_log_at_trx_commit=1` 表示提交相关日志写入并同步；`2` 通常提交时写入 OS 缓存、后台周期同步；`0` 主要由后台周期写入/同步。后台周期不是严格“至多丢一秒”的硬实时保证，还受调度与故障类型影响；Binlog 的 `sync_binlog` 又是另一条策略。
- **返回成功与调用方知道成功不是同一件事。** 服务器已经提交但响应丢失，会造成客户端结果未知；已提交状态在何处可读，还受到复制延迟与读事务快照影响。ACID 也不覆盖同事务之外的邮件、HTTP 调用等外部副作用。

### 区分度追问

为什么把隔离级别调成 RR、刷盘设成“双 1”，仍可能无法保证“先查总额再分别修改两行”的跨行业务约束？

### 来源与实现入口

[InnoDB 与 ACID][acid]、[日志配置][innodb-parameters]、[错误处理/回滚范围][error-handling]、[隔离级别][isolation]、[CHECK 约束版本说明][check-constraints]；默认值与引擎回调见[ha_innodb.cc][src-handler]。

---

<a id="q12"></a>
## 12. InnoDB 如何检测死锁、选择牺牲事务？与锁等待超时有什么区别？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **死锁是等待依赖形成环。** 例如 A 持有记录 1 的 X 锁并等待记录 2，B 持有记录 2 的 X 锁并等待记录 1，形成 `A -> B -> A`。等待本身不是死锁，大量请求都等同一个持锁者可能只是热点队列。
- **8.0.36 检测路径构造并分析等待图。** 收集等待事务与阻塞事务关系，找循环，再验证等待槽等状态未失效后处理，避免把并发变动的旧快照误当作真实死锁。`lock_wait_build_wait_for_graph`、`lock_wait_find_and_handle_deadlocks` 等体现该机制，不是只靠固定超时“猜死锁”。
- **牺牲者选择通常偏向较轻事务，但不是精确最小总代价。** `trx_weight_ge` 比较事务权重，`TRX_WEIGHT` 包含 Undo 修改数量相关值与锁对象链表长度；还考虑非事务表修改和高优先级事务等分支。它不是精确锁行数，也不是“总回滚 I/O 的全局最优算法”，更不能简单说总回滚最后来/最年轻的事务。
- **死锁回滚通常是整个牺牲事务。** 应用应重试完整业务事务，并有幂等、次数上限与退避。锁等待超时默认只回滚当前语句；8.0.36 的 `innodb_rollback_on_timeout=OFF`，设置为 ON 才改变该行为。不能把超时异常后继续 COMMIT 当作必定安全的通用做法。
- **检测可以有成本。** 高热点下大量等待关系会让检测开销显著；关闭 `innodb_deadlock_detect` 后 InnoDB 不再主动按该路径检测，通常依赖锁等待超时释放。它不是万能提速开关，应用回滚与超时配置必须配套，也不解决根本热点。
- **诊断要找锁和访问路径。** 用 `SHOW ENGINE INNODB STATUS` 查看最近死锁，用 `innodb_print_all_deadlocks` 辅助记录；8.0 用 `performance_schema.data_locks/data_lock_waits` 和 `INFORMATION_SCHEMA.INNODB_TRX` 观察等待。别把 5.7 的 `INNODB_LOCKS/INNODB_LOCK_WAITS` 当作 8.0.36 当前接口。
- **预防优先缩短和统一操作顺序。** 对同类资源以稳定顺序加锁、建立可缩小扫描范围的索引、缩短事务、避免持锁期间网络调用。记录锁、Gap/Next-Key、唯一键检查、外键等都可能参与死锁，不只是显式 `FOR UPDATE`。

### 区分度追问

如何证明系统遇到的是“等待图成环”，而不是上千事务排队等待一个尚未提交的热点事务？两者优化手段有什么不同？

### 来源与实现入口

等待图与牺牲者选择见[lock0wait.cc][src-lock-wait]，权重定义见[trx0trx.h][src-trx-weight]；[错误处理][error-handling]、[锁观察接口][lock-observation]、[死锁检测配置][deadlock-detection]。

---

<a id="q13"></a>
## 13. 如何从执行机制分析慢查询、深分页、排序与临时表？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **先分解耗时来源，再决定是否加索引。** 锁/MDL 等待、扫描与回表、排序/聚合、临时表、磁盘同步或读 I/O、结果传输，都能导致慢。结合慢日志中的扫描/返回量、等待信息、EXPLAIN 与受控的实际执行，不能把低 CPU 当作“SQL 不慢”的证据。
- **深 OFFSET 需要跳过前面大量候选。** `LIMIT 100000,20` 通常至少要从有序访问路径获取并丢弃约 100000 个满足条件的候选，再返回 20 个；若无法利用排序索引，还可能先读更多数据排序。不是 B+ 树自带一个可直接跳到任意第 N 条匹配结果的秩索引。
- **Keyset Pagination 用键值重新定位起点。** 固定过滤条件及稳定唯一排序后，用最后一条的排序键作为下页范围起点，避免重复扫描此前大量结果。复合排序要有唯一 tie-breaker，处理 NULL、方向与并发变化；它不直接支持随意跳到第 N 页。

```sql
-- 假设 a NOT NULL，id 为唯一键，存在 (a,id) 的合适索引。
-- 上一页最后一条为 (a=100,id=1000)，按升序取下一页。
SELECT id, a FROM t
WHERE a > 100 OR (a = 100 AND id > 1000)
ORDER BY a, id LIMIT 20;
```

- **延迟回表只是降低候选读取宽度。** 可先在窄的覆盖二级索引中完成过滤、排序和 OFFSET/LIMIT，得到最终主键后再取大行；减少对被丢弃候选的完整行访问。它仍扫描 OFFSET，不能和 Keyset 的起点定位收益混为一谈；若本来扫描的就是宽聚簇叶页，效果也不同。
- **Filesort 不等于一定磁盘排序。** 无法直接用索引输出所需顺序时，排序在内存完成或在内存不足时产生外部归并等工作；LIMIT 可能使用有界候选优化，但不保证无需读所有候选。增大排序缓冲不自动解决错误访问路径，也要考虑并发会话总内存。
- **临时表与聚合有独立成本。** DISTINCT、GROUP BY、派生表等可能需要临时结构，也可能被索引顺序或优化器改写避免；内部临时表可在内存或磁盘，实际阈值和 TempTable 实现随版本变化。不要背“Using temporary 必然落盘”或“GROUP BY 默认有序”的旧口诀。
- **优化后验证正确性。** 分页顺序须稳定、结果语义不改变；确认估算/实测扫描量、回表量及等待是否下降。跨页保持长 RR 快照虽然能稳定视图，却会拖延 purge，不能只从分页体验判断成本。

### 区分度追问

为什么“先查主键再回表”的深分页方案可能快很多，却仍然会随着 OFFSET 增长而变慢？

### 来源与实现入口

[LIMIT 优化][limit-optimization]、[ORDER BY 优化][order-by]、[内部临时表][internal-temp]、[EXPLAIN][explain-output]、[慢日志][slow-log]。

---

<a id="q14"></a>
## 14. 主从复制、半同步、并行复制与读写分离如何取舍？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **先画数据流与确认边界。** Source 产生 Binlog，由发送线程通过复制连接传输；Replica 接收线程写 Relay Log，协调/应用线程再执行并提交到本地引擎。源库提交、副本收到、副本日志持久、副本执行完成，是四个不同事件，不能用“同步了”一句话代替。

| Binlog 格式 | 一致性与成本权衡 |
|---|---|
| STATEMENT | 记录语句及必要上下文，批量修改时可能紧凑；非确定性行为、执行环境或数据差异带来重放风险，需要安全性规则 |
| ROW | 记录行变化，使副本不依赖重新求值同一 DML 的全部条件；批量修改/大字段可能日志量大，受 row image 等设置影响；DDL 仍可使用语句事件 |
| MIXED | 正常选择语句记录，对判断为不安全的语句切换行记录；不是自动消除所有复制环境和应用逻辑问题 |

- **8.0.36 默认 ROW，但格式不是持久性级别。** ROW 不会让异步复制变同步，也不自动消除延迟；较大的行事件会增加网络、Relay Log 和重放压力。Statement 较小也不保证副本执行更快，须比较重执行成本与行事件应用成本。
- **异步复制不等待副本确认。** 源库向客户端返回提交后，事件仍可能没到可用于切换的副本；此时源库故障会丢失这部分已确认事务。副本 SQL 重放追不上时，即使事件已经收到，读取仍可落后。
- **半同步 ACK 不是“副本已执行”。** 启用相应插件后，ACK 表示所需事务事件已写入并刷盘到副本 Relay Log。默认 `AFTER_SYNC` 等待点位于源 Binlog 同步后、引擎提交前；`AFTER_COMMIT` 则在引擎提交后等待，两者可见性窗口不同。超时可退回异步，副本追上后可恢复；ACK 数量、故障切换选哪个副本及存储可靠性共同决定可用保证，不能泛称零丢失。
- **并行复制扩大吞吐，但受依赖约束。** 8.0.27 起默认 worker 4、`LOGICAL_CLOCK`、保持提交顺序开启；历史默认另述。协调器依据源端提交/依赖信息调度，WRITESET 等信息可提高独立事务并行度；同一热点行、依赖链、提交顺序、巨大单事务仍限制并行，大事务不会因增加 worker 自动被拆成独立提交。
- **延迟要沿流水线定位。** 分开网络接收、Relay Log 写入、依赖队列、worker 执行、锁等待与刷盘；大事务、慢 DDL、资源不足都可能拖延。用复制状态与 Performance Schema worker 指标判断，不把一个 `Seconds_Behind_Source` 数字当作所有阶段的精确健康证明。
- **读写分离需要会话一致性策略。** 关键读留源库，或把写事务的目标 GTID 传给副本，等待 `WAIT_FOR_EXECUTED_GTID_SET` 成功，再建立合适的新读快照。仅收到 GTID 或日志事件不等于已应用；在旧 RR ReadView 内等待后继续读，也不自动得到新提交。还要处理事务黏着、路由故障、超时与副本选择。

### 区分度追问

客户端已收到半同步提交成功，立刻在 ACK 的副本上查询，为什么仍可能读不到刚写入的行？

### 来源与实现入口

[复制实现][replication-implementation]、[格式][replication-formats]、[半同步确认边界][semisync]、[副本配置及历史默认][replica-options]、[GTID][gtids]、[GTID 等待函数][gtid-functions]；8.0.36 配置默认值见[sys_vars.cc][src-sys-vars]。

---

<a id="q15"></a>
## 15. Buffer Pool、脏页、Checkpoint 与 Doublewrite 如何配合？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **Buffer Pool 缓存数据页和索引页，不是查询结果缓存。** 读页可命中缓存，修改先改变页内记录并使页变脏；Log Buffer 是 Redo 缓冲，二者职责不同。8.0 已移除 Query Cache，也不意味着不再缓存索引/数据页。
- **LRU 采用中点插入而不是朴素每读必晋升。** 新读页通常放到 old 子链表头，old/new 是同一缓冲池内的管理区域；结合 `innodb_old_blocks_time` 的延迟晋升，减轻一次大扫描淘汰热点页。不是完全防止缓存污染，也不保证扫描读取的页都不会晋升。
- **刷脏与淘汰有不同目标。** LRU 刷新为可用干净页/淘汰服务，flush list 按最早修改 LSN 等信息帮助推进持久化；后台自适应刷新结合脏页比例、Redo 压力与 I/O 能力。事务提交不要求刷完整个池，干净页才更容易直接淘汰。
- **Checkpoint 不是把日志删到“最后一次提交”。** 只有相关旧修改已安全落到数据文件等条件满足后，checkpoint LSN 才能推进，对应旧 Redo 空间才能复用。一个很老的未刷新修改就可能拖住边界；容量压力过大可把后台刷脏压力传给前台。
- **WAL 和 Doublewrite 解决不同问题。** 写数据页前先保证相应 Redo 持久；Doublewrite 则先写出可恢复的完整页副本，再写最终位置，处理掉电/异常中断产生的 torn page。仅有操作级 Redo 不保证能修复任意破损页基底；Doublewrite 也不能替代事务日志、备份或存储校验。
- **8.0.20 起 Doublewrite 使用独立文件。** 此前位于系统表空间；不能把这项变更与 8.0.30 Redo 动态容量改造混淆。顺序批量写副本使其成本不等于简单的“每页两次随机 I/O”。
- **Change Buffer 缓冲的是部分二级索引修改。** 对不在内存的普通非唯一二级索引页，可缓冲合格修改，后续读入或后台 merge 时合并，减少立即随机读；它不缓存任意 SQL/聚簇修改，唯一性检查与降序键等有适用限制。**8.0.36 默认 `all`**，不要从其他系列的 `none` 默认反推本文；merge 仍有 I/O，读负载也可能承担合并代价。
- **观察瓶颈要看增量指标。** 缓存未命中、dirty pages、flush/eviction、checkpoint age、日志等待与存储延迟应联合分析。高命中率不自动意味着写入健康，也没有适用于所有实例的固定内存百分比调优口诀。

### 区分度追问

Buffer Pool 命中率接近 100%，为什么写事务仍可能因为 Redo 容量和刷脏跟不上而停顿？

### 来源与实现入口

[Buffer Pool/LRU][buffer-pool]、[刷脏][buffer-flushing]、[Doublewrite][doublewrite]、[Change Buffer][change-buffer]、[降序键限制][descending]；WAL 约束见[buf0flu.cc][src-buf-flush]，8.0.36 默认见[ha_innodb.cc][src-handler]。

---

<a id="q16"></a>
## 16. InnoDB 与 MyISAM 的事务、锁、索引组织和恢复能力有什么区别？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

| 维度 | InnoDB | MyISAM |
|---|---|---|
| 事务 | 支持事务、提交/回滚、MVCC | 不支持事务与 MVCC；不能由 ROLLBACK 撤销已执行修改 |
| 并发锁 | 记录/范围锁、意向锁等，仍参与表级 MDL | 主要表级锁；并发插入等有特定优化条件 |
| 行组织 | 聚簇索引叶层保存行，二级项携带聚簇键 | 数据与索引分开，普通索引项定位到数据记录，不以主键聚簇整表 |
| 恢复 | Redo/Undo、checkpoint 等支持事务崩溃恢复 | 表检查/修复等机制不等价于事务崩溃恢复 |
| 外键 | 支持并实施外键约束 | 不提供 InnoDB 等价的外键实施能力 |

- **锁粒度会影响竞争，但不是唯一变量。** InnoDB 的可索引定位可缩小锁范围，MVCC 普通读减少读写阻塞；差的访问路径也能锁住大量范围。MyISAM 表锁适合某些简单负载，却使同表写竞争更容易互相阻塞。
- **索引定位的第二跳不同。** InnoDB 二级索引查出聚簇键再搜索聚簇树；MyISAM 索引定位数据文件中的记录。不能把两者都称为相同意义的“主键回表”，也不能说所有非 InnoDB 索引一定采用相同物理布局。
- **COUNT 的经典差异有前提。** 单表无过滤的 `COUNT(*)`，MyISAM 可利用维护的表行数；InnoDB 因不同事务可见行数不同，不能用一个全局精确计数回答，通常扫描合适的索引并应用可见性。存在 WHERE、JOIN 等时，MyISAM 也不能任意 O(1) 返回。
- **8.0 不要套旧功能对比。** InnoDB 早已支持全文索引，不能再以“只有 MyISAM 支持全文”作为当前选型理由；MyISAM 的 `.MYD/.MYI` 数据/索引组织也不意味着 8.0 仍用 `.frm` 存 Server 表定义。
- **选型不能简化为“读用 MyISAM，写用 InnoDB”。** 事务正确性、崩溃恢复、读写并发及运维风险通常使 InnoDB 成为默认选择；若考虑其他引擎，应基于明确能力需求和实际负载，而不是单个微基准。

### 区分度追问

为什么 InnoDB 不能简单维护一个总行数来加速所有事务的精确 `COUNT(*)`？

### 来源与实现入口

[存储引擎能力表][engines]、[MyISAM][myisam]、[聚簇索引][index-types]、[COUNT 的引擎差异][aggregate-count]、[多版本实现][multi-versioning]。

---

<a id="q17"></a>
## 17. 乐观锁与悲观锁如何落到 SQL 和 InnoDB 机制上？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **这是应用并发策略，不是两个互斥的 InnoDB 引擎模式。** 悲观策略先取得锁再完成决策；乐观策略先读、在写入时校验版本/原值。乐观条件 UPDATE 本身仍会获取 InnoDB 写锁，不是“不加锁地修改行”。
- **悲观锁要有跨语句事务边界。** `SELECT ... FOR UPDATE` 读取并锁住匹配记录/范围，后续操作在同一事务/连接内进行。若单条自动提交结束就释放锁，不能继续保护之后另一个语句的读后写；访问路径不佳还可能扩大锁范围。

```sql
-- 独立示例，假设 stock(id PRIMARY KEY, quantity, version)。
START TRANSACTION;
SELECT id, quantity FROM stock WHERE id = 1 FOR UPDATE;
UPDATE stock SET quantity = quantity - 1 WHERE id = 1 AND quantity > 0;
COMMIT;
```

- **乐观锁常用条件更新实现 CAS。** 将先前读到的版本放进 WHERE，在一次受引擎保护的写入中检查并递增版本。并发 UPDATE 等待后按适用规则检查较新记录，不能把 UPDATE 解释成只修改旧 RR 快照里的值。检查 affected rows，不要默认发出 SQL 就代表成功。

```sql
-- 假设先前读取到 version=7；每条写入路径都遵守版本更新协议。
UPDATE stock
SET quantity = quantity - 1, version = version + 1
WHERE id = 1 AND version = 7 AND quantity > 0;
```

- **0 行不总是版本冲突。** 可能记录不存在、版本变化或业务条件不满足；应区分失败原因与重试必要性。版本字段重置/绕过更新、多个写入口不遵守协议，会破坏校验；重试还要处理已提交但响应丢失，不能无条件重复业务效果。
- **热点下乐观重试也有成本。** 冲突越高，重复读取、计算和更新失败越多；悲观等待可减少重复工作，但增加锁占用与排队。选择要看冲突率、事务长度和失败代价，不是“乐观永远吞吐高”。单行扣减常可直接用带业务条件的原子 UPDATE，未必需要先 SELECT。
- **单行 CAS 不自动保护多行不变量。** 两行各自版本都未冲突，也可能共同违反一个跨行约束；需要锁住相关记录/谓词、统一协调记录或采用适合的隔离与事务设计。
- **NOWAIT/SKIP LOCKED 有使用边界。** 8.0 的锁定读可用它们处理行锁等待，SKIP LOCKED 返回的不是完整一致候选集，适合某些任务队列，不适合一般财务汇总；它们不保证跳过 MDL 等全部等待，也不天然保证公平性。

### 区分度追问

如果库存很热，乐观版本更新连续失败，为什么不是“没有锁所以应该更快”？怎样判断应改成条件更新或短悲观事务？

### 来源与实现入口

[锁定读与 NOWAIT/SKIP LOCKED][locking-reads]、[锁定 DML 的记录状态][locks-set]、[隔离级别][isolation]；实际锁管理见[lock0lock.cc][src-lock]。

---

<a id="q18"></a>
## 18. 类型、字符集与排序规则怎样影响存储、索引和比较语义？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **字符数不等于字节数。** `VARCHAR(100)` 上限是字符数，在 `utf8mb4` 下内容最多可占约 400 字节，再加长度信息、NULL 位图与记录开销；实际占用随内容变化。CHAR 是固定字符长度语义，但多字节字符集下的 InnoDB 物理编码不能简单当作“固定 N 字节”。类型越宽，索引页扇出与缓存密度通常越低。
- **主键宽度还传播到二级索引。** 字符串聚簇键会放大大量二级项，影响树高、缓存、排序比较与维护成本。`utf8mb4` 不一定比单字节字符集每个值都大四倍，也不能为了索引短就丢失字符表示能力。
- **charset 负责编码，collation 负责比较/排序。** `_ai_ci` 的不区分重音/大小写等规则会影响等值谓词、ORDER BY、分组和 UNIQUE 判重；不同字节串可能按该 collation 视为相等。索引按相应比较语义组织，不是统一按原始 UTF-8 字节排序，类型转换或 collation 不匹配会影响访问路径。
- **版本默认与层级要分开。** 8.0 服务器默认 `utf8mb4` / `utf8mb4_0900_ai_ci`；5.7 上游历史默认 `latin1` / `latin1_swedish_ci`，部署配置可覆盖。数据库、表、列有继承/显式声明，连接又有 `character_set_client/connection/results` 等设置；升级服务器默认不会自动转码已有列。
- **8.0.36 的 `utf8` 不是四字节 UTF-8。** 它是 `utf8mb3` 的弃用别名，不支持全部四字节字符；要完整字符覆盖通常明确使用 `utf8mb4`。名称展示/别名变化不等于数据已迁移，迁移还需检查索引长度、唯一键冲突与应用连接编码。
- **数值类型影响精度和比较。** 整数应按真实范围和 signed/unsigned 选择；DECIMAL 使用精确十进制表示，FLOAT/DOUBLE 为近似二进制浮点，不能用后者默认保证财务十进制精确相等。数字字符串与数字列/参数混用还可能触发非预期转换。
- **时间类型有转换语义。** TIMESTAMP 按会话时区与内部时间表示进行转换，DATETIME 不执行相同的 UTC/会话时区转换；范围、精度和时间含义都要确认。不要把“字符串形式看起来一样”当作跨类型、跨时区比较结果相同的依据。

### 区分度追问

把唯一字符串列从大小写敏感排序规则改成 `_ci`，为什么既可能触发唯一键冲突，也可能改变查询和索引行为？

### 来源与实现入口

[CHAR/VARCHAR][char-types]、[精确数值][decimal-types]、[时间类型][datetime-types]、[服务器字符集][charset-server]、[utf8/utf8mb3][charset-utf8]、[类型转换][type-conversion]；历史默认见[5.7][charset57-source]与[8.0][charset80-source]固定源码。

---

<a id="q19"></a>
## 19. 一条 SQL 从客户端到结果返回经历什么？JOIN 如何执行？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **连接协议先于 SQL 执行。** 建连时协商能力、认证、字符集等，必要时使用 TLS；之后服务端读取命令并分派。传统协议包头含 3 字节载荷长度与 1 字节序号，较大消息可拆包；TCP 是字节流，网络层必须处理分片/拼接，不能把一次 TCP read 当作一条 SQL。
- **区分文本查询和服务端预处理。** `COM_QUERY` 携带 SQL 文本；`COM_STMT_PREPARE` 创建服务端语句并返回 statement id/参数等元数据，`COM_STMT_EXECUTE` 用 id 与参数执行。客户端模拟预处理可能仍走文本查询。服务端预处理不是永久执行计划缓存，元数据变化等可触发重新准备。
- **Server 负责解析、语义与优化。** 词法/语法解析、名字/类型解析、权限与表元数据处理、逻辑改写、访问路径和连接顺序选择，再建立执行器；表打开与 MDL 贯穿相应阶段。8.0.36 不应在解析前再画一个 5.7 Query Cache 命中分支，它已在 8.0 移除。
- **执行器通过存储引擎接口取行。** 迭代器组织扫描、过滤、连接、排序/聚合等；handler 接口把索引定位与行读取交给 InnoDB，InnoDB 再进行 Buffer Pool 查页、MVCC/锁检查。Server 与引擎分工使同一 SQL 语义可使用不同存储引擎，但具体事务/锁能力仍依赖引擎。
- **Index Nested Loop 按外表结果驱动内表查找。** 每个外表候选用连接键定位内表合适索引；代价取决于外表数量、每次匹配数和回表成本。没有合适访问路径可能反复扫描，BKA 等批量访问优化也有适用条件；不能只背“小表驱动大表”而不看过滤后行数和索引。
- **Hash Join 常对等值连接构造哈希结构并探测。** 选择一侧构建、另一侧探测，非等值/剩余条件还需过滤；内存不足可产生分区/磁盘工作。8.0.18 引入，8.0.20 移除 BNL 并扩展 Hash Join 用途，**不是所有 JOIN 都改为哈希**，索引嵌套循环等仍重要。
- **结果返回也有成本和事务边界。** 元数据、行与完成状态通过协议传输，服务端/客户端缓冲与慢客户端会影响耗时；SELECT 不一定先把全部结果攒在内存再发送。大结果集、网络背压、显式事务迟迟不结束也能造成资源占用，不能把总响应时间全部归因于引擎查找。

### 区分度追问

外表过滤后只剩十行、内表连接键有高选择性索引，为什么不能因为内表很大就断言 Hash Join 比 Index Nested Loop 更好？

### 来源与实现入口

命令分派见[sql_parse.cc][src-sql-parse]，预处理路径见[sql_prepare.cc][src-sql-prepare]，包处理见[net_serv.cc][src-network]；[Hash Join][hash-join]、[8.0 新特性/Query Cache 移除][new-features]、[成本模型][cost-model]。

---

<a id="q20"></a>
## 20. 分库分表有哪些路由和事务难题？与中间件/NewSQL 如何取舍？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **先明确瓶颈与拆分目标。** 单机 CPU、存储容量、随机 I/O、写入竞争等瓶颈不同；读副本主要扩展可接受延迟的读，并不自动扩展单源写入。逻辑分表不等于物理跨实例扩容，分片也不是 MySQL 单机优化器的一项自动功能。
- **分片键决定路由局部性与负载。** 哈希分片通常均衡但范围访问跨片，范围分片利于局部查询但可能热点；大租户/热门键仍可偏斜。扩容需要重路由、数据迁移及切换期一致性，不能只“改 hash 取模”就保证旧数据可定位。
- **跨片 SQL 需要新的执行层。** JOIN、ORDER BY/LIMIT、DISTINCT 与聚合可能需要散发查询、部分聚合和全局合并；本地索引仅优化本片。`AVG` 需结合 SUM/COUNT 合并，DISTINCT 不能简单相加；多片快照不自动来自同一个 InnoDB ReadView，结果一致性另需设计。
- **唯一性与 ID 是全局问题。** 每个 MySQL 实例上的 UNIQUE 只保护它能检查的范围，不能自动约束别片；自增 ID 也不天然全局唯一。可设计包含分片键的唯一性、分布式 ID 或中心协调，但要评估生成、去重、冲突和路由成本。
- **跨库原子性不能靠几个本地 COMMIT 拼成。** MySQL XA 可作为分布式 2PC 的资源管理器接口；协调者管理各分支 prepare、最终提交/回滚与恢复。prepared 分支可能长期持锁，协调者故障须恢复既有决策，不能因等待超时就任意回滚已决定提交的分支；XA 也不自动提供统一全局读快照。
- **应用补偿是另一种语义。** Saga/TCC/Outbox 等可按需要协调业务效果，但必须定义幂等、可重试、补偿能力与中间状态；它们不是把强原子性免费保留下来的“更快 XA”。Outbox 的本地事务原子写也不等于外部消费者 exactly-once。
- **中间件与 NewSQL 不能按名称替代能力分析。** 中间件负责路由/改写/合并，有兼容性与跨片事务限制；分布式 SQL 系统可能结合复制共识、全局时间/事务协调和跨片执行器，但仍有跨地域 RTT、热点、重分片、存储放大及运维成本。须按具体产品核对一致性、隔离、SQL 兼容与故障行为，不泛称“强一致且无限扩展”。
- **与单机内部 2PC 区分。** 第 8 题协调引擎与本机 Binlog；这里协调多个独立资源管理器，网络故障、全局决策和恢复范围更大。8.0.30 修复过特定 XA 崩溃恢复的引擎/Binlog 一致性问题，不能据此声称整个 8.0 或 XA 永无故障窗口。

### 区分度追问

协调者在各片 prepare 成功后故障，为什么不能让每个分片独立“超时就回滚”？如何避免和已经持久化的全局提交决策冲突？

### 来源与实现入口

[MySQL XA][xa]、[XA 限制与 8.0.30 恢复修正][xa-restrictions]、[复制基础][replication-implementation]。路由、全局 ID 与具体 NewSQL 能力属于系统设计边界，不声称是 InnoDB 自动提供的特性。

---

<a id="q21"></a>
## 21. 事务性字典、原子 DDL、Online DDL 与 Instant DDL 有什么区别？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **8.0 的字典改造是元数据架构变化。** 旧版表定义文件、非事务系统表和引擎字典的分散体系，改为集中事务性数据字典，内部字典表由 InnoDB 事务机制管理，`.frm` 不再存表定义。字典还配合对象缓存与 SDI 等序列化信息，不等于所有辅助元数据文件消失；内部表不是供用户随意 DML 修改的普通接口。
- **Atomic DDL 是崩溃原子性。** 对支持的操作，把字典、存储引擎变更和 Binlog 等协调为要么完成、要么恢复撤销的结果；InnoDB DDL 日志等参与处理文件/引擎操作。它不是用户事务中的 transactional DDL，普通 DDL 通常隐式结束事务，用户不能用随后 `ROLLBACK` 撤销已完成 DDL。
- **Online 描述并发能力，不等于全程无锁。** 某些主要阶段允许并发 DML，但准备/提交阶段仍需 MDL 等协调；长事务持有旧表元数据锁可能阻塞 DDL。更改过程还可能有 online log、追赶修改与临时空间压力，不能保证“线上执行必无停顿”。
- **INPLACE 描述执行方式，不等于无重建。** 某些操作无需 Server 的传统 COPY 路径，但引擎内部仍重建整表/索引。是否重建、允许并发 DML、需要多少临时空间，要分别看具体操作支持表。
- **INSTANT 尽量只改元数据。** 不立即重写所有已有行，读取旧行时依据字典/行版本等信息解释新增或移除的列。8.0.12 引入部分 ADD COLUMN instant 能力，8.0.29 扩展到更多加/删列场景；不是任意 ALTER 都 instant，列类型修改、重排列等限制不同，累计 instant 变更也有限制。
- **使用显式算法/锁要求避免误判。** 在支持范围内用 `ALGORITHM=INSTANT/INPLACE`、`LOCK` 选项约束期望，不支持时应让操作报错或按已评估方案执行。不是所有算法都接受任意 LOCK 组合，也不能假定默认选择永远满足低成本/低阻塞目标。
- **把演进成本纳入容量规划。** 重建需要时间、I/O 和空间，复制也可能因 DDL 应用延迟；变更前确认表类型、操作与小版本，观察 MDL 等待和复制，再决定实施方式。原子性保证与性能保证是两个维度。

### 区分度追问

一个 `ALTER TABLE` 标明 INPLACE 且允许并发 DML，为什么仍可能重写大量数据并在开始/结束时等待很久？

### 来源与实现入口

[事务性数据字典][dictionary]、[文件式元数据移除][dictionary-file-removal]、[Atomic DDL][atomic-ddl]、[Online DDL 操作矩阵][online-ddl]、[Online DDL 限制][online-ddl-limitations]。

---

<a id="q22"></a>
## 22. InnoDB 数据页与行格式如何组织？页分裂、行溢出与碎片为什么发生？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **页是存储与缓存管理的重要单位。** 默认 16 KiB 的索引页包含文件/页头、记录区、空闲空间、页目录及尾部校验等；叶页保存索引记录，内部页保存分隔键和子页定位信息。同层页有前后链接，页内记录也有逻辑键序链接，但物理槽位不必紧挨键序。
- **页内查找不是对每行逐个全扫描。** 页目录按记录组维护槽位，每槽通常管理 4–8 条记录，首尾有例外；先在目录中定位组，再在组内沿记录链比较。目录是页内加速结构，不是又一棵用户可建的索引。
- **行记录包含不止用户列。** COMPACT/DYNAMIC 等格式有记录头、NULL 位图、变长长度信息；聚簇行还含 `DB_TRX_ID/DB_ROLL_PTR`，必要时隐藏行 ID。二级记录结构不同，所以不能拿“字段类型字节数相加”当作精确行/索引容量。
- **DYNAMIC 页外存储取决于整行能否容纳。** 长 VARCHAR/VARBINARY/BLOB/TEXT 可整个值放页外，聚簇记录留下 20 字节引用；选择取决于页大小与总行大小，通常逐步把较长列外移。不要照搬 COMPACT 的部分长列前缀策略，说 DYNAMIC 永远保留 768 字节，或某列一超过 768 字节必定溢出。
- **分裂是空间不足的结构调整，不是每次插入的固定动作。** 可先利用空闲空间/页重组；必要时分配页、移动记录并更新父节点，根可能提升树高。分裂点受插入方向与分布影响，不一定严格对半；单调主键减少随机中间插入，但仍可能申请新叶页和出现右端热点。
- **碎片有页内与页间层次。** 删除标记及旧版本先服务并发可见性，purge 后才能进一步回收相应记录；页内空洞可重用，页合并也有条件。释放记录空间不代表 `.ibd` 立刻缩小或 OS 立即回收文件容量，不能把逻辑删除、purge、页回收、文件收缩当作同一事件。
- **重建不是免费修复。** 合适的表/索引重建可改善布局、回收部分空间，但有 I/O、临时空间、MDL 与复制成本。8.0.36 的常见 16 KiB/DYNAMIC 表索引键长度上限为 3072 字节，仍需具体页大小/行格式条件，不能拿旧版 767 字节限制当作全部当前表的事实。

### 区分度追问

删除一半数据后，为什么文件可能几乎没变小，而后续插入又能复用一些空间？这两件事是否矛盾？

### 来源与实现入口

[行格式与页外存储][row-format]、[独立表空间][file-per-table]；页目录见[page0page.h][src-page]，分裂与树层次调整见[btr0btr.cc][src-btr-btr]及[btr0cur.cc][src-btr-cur]，历史清理见[多版本实现][multi-versioning]。

---

## 使用建议与验证边界

- **第一轮优先掌握 1–8 题。** 不只背关键词，应能画出索引定位、ReadView 判断、记录/间隙范围和 prepare/Binlog/commit 时间线；第二轮结合 EXPLAIN 和双会话并发实验深化 9–18 题。
- 本文按官方 8.0 手册与固定源码进行静态机制核对，四组研究结果合并后由主编统一表述；来源页面的 HTTP 可达性不等于正文、锚点或版本结论已经被实验验证。
- **已完成静态验收：**22 题连续编号、星级降序、22 个目录锚点、答案/追问/来源齐全；89 条引用定义无缺失、重复或未使用，代码围栏闭合，无行尾空白。89 个引用目标通过 HTTP 可达性检查（不校验片段锚点，也不替代内容或行为验证）。
- **未连接 MySQL 8.0.36 实例，未执行本文 SQL。** 当前编写环境未发现 `mysql` 客户端；未启动数据库、安装软件、跑并发锁实验、注入断电/网络故障或搭建复制/XA 集群。因此示例是机制说明，不声称已经复现实测计划、精确锁范围或延迟。
- 具体锁范围、优化器选择、DDL 能力和性能结论必须用目标版本、实际 schema/统计、配置与故障模型验证；硬件同步可靠性、客户端幂等与具体 NewSQL 的能力不由本机文档检查担保。

## 参考资料

以下链接在正文按主题引用。MySQL 源码固定到 `mysql-8.0.36`；明确标为历史的源码使用 `mysql-5.7.44`。官方 8.0 手册可能随维护版本更新，引用其历史默认值或小版本变化时需继续核对明确版本说明。

[release36]: https://dev.mysql.com/doc/relnotes/mysql/8.0/en/news-8-0-36.html
[source-root]: https://github.com/mysql/mysql-server/tree/mysql-8.0.36
[new-features]: https://dev.mysql.com/doc/refman/8.0/en/mysql-nutshell.html
[index-types]: https://dev.mysql.com/doc/refman/8.0/en/innodb-index-types.html
[src-btr-cur]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/btr/btr0cur.cc
[src-btr-btr]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/btr/btr0btr.cc
[src-page]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/include/page0page.h
[ahi]: https://dev.mysql.com/doc/refman/8.0/en/innodb-adaptive-hash.html
[src-dict]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/dict/dict0dict.cc
[src-row-select]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/row/row0sel.cc
[multi-versioning]: https://dev.mysql.com/doc/refman/8.0/en/innodb-multi-versioning.html
[multiple-indexes]: https://dev.mysql.com/doc/refman/8.0/en/multiple-column-indexes.html
[range-optimization]: https://dev.mysql.com/doc/refman/8.0/en/range-optimization.html
[icp]: https://dev.mysql.com/doc/refman/8.0/en/index-condition-pushdown-optimization.html
[src-skip-scan]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/sql/range_optimizer/index_skip_scan_plan.cc
[descending]: https://dev.mysql.com/doc/refman/8.0/en/descending-indexes.html
[invisible]: https://dev.mysql.com/doc/refman/8.0/en/invisible-indexes.html
[isolation]: https://dev.mysql.com/doc/refman/8.0/en/innodb-transaction-isolation-levels.html
[consistent-read]: https://dev.mysql.com/doc/refman/8.0/en/innodb-consistent-read.html
[locking-reads]: https://dev.mysql.com/doc/refman/8.0/en/innodb-locking-reads.html
[src-readview]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/include/read0types.h
[src-read]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/read/read0read.cc
[locking]: https://dev.mysql.com/doc/refman/8.0/en/innodb-locking.html
[locks-set]: https://dev.mysql.com/doc/refman/8.0/en/innodb-locks-set.html
[src-lock]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/lock/lock0lock.cc
[src-lock-wait]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/lock/lock0wait.cc
[src-trx-weight]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/include/trx0trx.h
[redo]: https://dev.mysql.com/doc/refman/8.0/en/innodb-redo-log.html
[undo]: https://dev.mysql.com/doc/refman/8.0/en/innodb-undo-logs.html
[binlog]: https://dev.mysql.com/doc/refman/8.0/en/binary-log.html
[src-log-recv]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/log/log0recv.cc
[src-mtr]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/mtr/mtr0mtr.cc
[src-buf-flush]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/buf/buf0flu.cc
[src-binlog]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/sql/binlog.cc
[src-binlog-recovery]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/sql/binlog/recovery.cc
[src-handler]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/storage/innobase/handler/ha_innodb.cc
[innodb-parameters]: https://dev.mysql.com/doc/refman/8.0/en/innodb-parameters.html
[explain-output]: https://dev.mysql.com/doc/refman/8.0/en/explain-output.html
[explain]: https://dev.mysql.com/doc/refman/8.0/en/explain.html
[persistent-stats]: https://dev.mysql.com/doc/refman/8.0/en/innodb-persistent-stats.html
[cost-model]: https://dev.mysql.com/doc/refman/8.0/en/cost-model.html
[histograms]: https://dev.mysql.com/doc/refman/8.0/en/optimizer-statistics.html
[optimizer-trace]: https://dev.mysql.com/doc/refman/8.0/en/optimizer-tracing.html
[index-use]: https://dev.mysql.com/doc/refman/8.0/en/mysql-indexes.html
[type-conversion]: https://dev.mysql.com/doc/refman/8.0/en/type-conversion.html
[create-index]: https://dev.mysql.com/doc/refman/8.0/en/create-index.html
[order-by]: https://dev.mysql.com/doc/refman/8.0/en/order-by-optimization.html
[acid]: https://dev.mysql.com/doc/refman/8.0/en/mysql-acid.html
[error-handling]: https://dev.mysql.com/doc/refman/8.0/en/innodb-error-handling.html
[check-constraints]: https://dev.mysql.com/doc/refman/8.0/en/create-table-check-constraints.html
[lock-observation]: https://dev.mysql.com/doc/refman/8.0/en/innodb-information-schema-transactions.html
[deadlock-detection]: https://dev.mysql.com/doc/refman/8.0/en/innodb-deadlock-detection.html
[limit-optimization]: https://dev.mysql.com/doc/refman/8.0/en/limit-optimization.html
[internal-temp]: https://dev.mysql.com/doc/refman/8.0/en/internal-temporary-tables.html
[slow-log]: https://dev.mysql.com/doc/refman/8.0/en/slow-query-log.html
[replication-implementation]: https://dev.mysql.com/doc/refman/8.0/en/replication-implementation.html
[replication-formats]: https://dev.mysql.com/doc/refman/8.0/en/replication-formats.html
[semisync]: https://dev.mysql.com/doc/refman/8.0/en/replication-semisync.html
[replica-options]: https://dev.mysql.com/doc/refman/8.0/en/replication-options-replica.html
[gtids]: https://dev.mysql.com/doc/refman/8.0/en/replication-gtids.html
[gtid-functions]: https://dev.mysql.com/doc/refman/8.0/en/gtid-functions.html
[src-sys-vars]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/sql/sys_vars.cc
[buffer-pool]: https://dev.mysql.com/doc/refman/8.0/en/innodb-buffer-pool.html
[buffer-flushing]: https://dev.mysql.com/doc/refman/8.0/en/innodb-buffer-pool-flushing.html
[doublewrite]: https://dev.mysql.com/doc/refman/8.0/en/innodb-doublewrite-buffer.html
[change-buffer]: https://dev.mysql.com/doc/refman/8.0/en/innodb-change-buffer.html
[engines]: https://dev.mysql.com/doc/refman/8.0/en/storage-engines.html
[myisam]: https://dev.mysql.com/doc/refman/8.0/en/myisam-storage-engine.html
[aggregate-count]: https://dev.mysql.com/doc/refman/8.0/en/aggregate-functions.html#function_count
[char-types]: https://dev.mysql.com/doc/refman/8.0/en/char.html
[decimal-types]: https://dev.mysql.com/doc/refman/8.0/en/fixed-point-types.html
[datetime-types]: https://dev.mysql.com/doc/refman/8.0/en/datetime.html
[charset-server]: https://dev.mysql.com/doc/refman/8.0/en/charset-server.html
[charset-utf8]: https://dev.mysql.com/doc/refman/8.0/en/charset-unicode-utf8.html
[charset57-source]: https://github.com/mysql/mysql-server/blob/mysql-5.7.44/cmake/character_sets.cmake
[charset80-source]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/cmake/character_sets.cmake
[src-sql-parse]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/sql/sql_parse.cc
[src-sql-prepare]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/sql/sql_prepare.cc
[src-network]: https://github.com/mysql/mysql-server/blob/mysql-8.0.36/sql-common/net_serv.cc
[hash-join]: https://dev.mysql.com/doc/refman/8.0/en/hash-joins.html
[xa]: https://dev.mysql.com/doc/refman/8.0/en/xa.html
[xa-restrictions]: https://dev.mysql.com/doc/refman/8.0/en/xa-restrictions.html
[dictionary]: https://dev.mysql.com/doc/refman/8.0/en/data-dictionary.html
[dictionary-file-removal]: https://dev.mysql.com/doc/refman/8.0/en/data-dictionary-file-removal.html
[atomic-ddl]: https://dev.mysql.com/doc/refman/8.0/en/atomic-ddl.html
[online-ddl]: https://dev.mysql.com/doc/refman/8.0/en/innodb-online-ddl-operations.html
[online-ddl-limitations]: https://dev.mysql.com/doc/refman/8.0/en/innodb-online-ddl-limitations.html
[row-format]: https://dev.mysql.com/doc/refman/8.0/en/innodb-row-format.html
[file-per-table]: https://dev.mysql.com/doc/refman/8.0/en/innodb-file-per-table-tablespaces.html
