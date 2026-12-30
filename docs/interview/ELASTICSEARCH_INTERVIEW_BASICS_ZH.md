# Elasticsearch 基础与底层原理面试题（22 题）

## 阅读约定与版本口径

- **主体版本：Elasticsearch 8.x；实现固定到 `elastic/elasticsearch` 的 `v8.19.0`，底层 Lucene 固定到 `releases/lucene/9.12.2`。** [8.19.0 发布说明][release819]明确列出 Lucene 9.12.2。固定快照便于复核，不代表当前最新补丁或生产版本推荐。
- 默认讨论自管理、有状态集群中的普通索引，以及常规全文、过滤、排序和聚合。不把 Serverless 默认值、向量检索、time-series/logsdb 等特殊模式无条件套入普通索引；特殊路径另标。
- `/reference/8.19/` 官方手册会随维护更新，**不是冻结的 8.19.0 手册**。涉及实现、默认值和历史变化时，结合固定源码；Lucene 库版本、ES Codec 名称、每字段 PostingsFormat 是三个不同层次。
- **排序与星级是面试经验上的预估频率，不是统计调查结果。** 五星是极高频，四星是高频，三星是相对低频但重要；同星内部仍按预估频率排序，不为了主题分组打乱顺序。
- 每题给出可复述的标准答案、区分度追问与证据入口。实现层细节用于理解机制，不要求背诵所有类名。JSON/NDJSON 示例相互独立，不是一份可连续执行的部署脚本；验证范围见文末。

## 先纠正这些版本与概念边界

| 版本 / 范围 | 正确口径 |
|---|---|
| Mapping Type | **6.x 新建索引已经只允许一个 Type**，部分 5.x 创建的多 Type 索引在 6.x 可继续使用；7.x 推进 typeless API，typed API 被废弃，`include_type_name` 默认 false；8.x 完全移除 Mapping Type。`/_doc/` 是 API 路径，不是恢复多 Type。见[历史移除过程][types717]、[8.x 说明][types819]。 |
| 默认主分片数 | **7.0 新建索引默认由 5 改为 1**，8.x 普通索引沿用 1；升级不改变既有索引的分片数，模板和显式配置可覆盖。见[7.0 迁移说明][migration70]与[索引设置][index-modules]。 |
| 集群协调 | 7.0 引入新协调子系统，取代旧 Zen Discovery 机制；不再要求用户配置 `discovery.zen.minimum_master_nodes`。多数派按 voting configuration 判定，不是简单按在线节点数判定。见第 13 题。 |
| 安全 | 基础安全能力在 6.8/7.1 起已有免费提供部分；**8.x 符合条件的首次启动会自动配置安全**，既有配置、升级和特定启动环境存在跳过条件。不能写成“8.x 才有认证”或“任何升级都自动完成 TLS”。见[历史公告][security-free]与[自动配置条件][security-auto]。 |
| NRT 与持久化 | ES Refresh、Lucene `IndexWriter` 缓冲区 flush、ES Flush、Translog `fsync` 不同；可搜索、已确认、Lucene 已提交不能互相替代。默认 `request` durability 可借 Translog 持久化，不必每文档都 Lucene commit。 |
| Lucene 与 ES postings | Lucene 9.12.2 的 `Lucene912PostingsFormat` 有两级交错 skipdata；**固定 ES 源码普通字段默认是 `ES812PostingsFormat`**，可被字段格式选择覆盖，不能将两级布局说成所有 ES 索引的默认。见第 1 题。 |
| Codec 与索引格式 | 固定正式非 snapshot 构建且未显式打开 ZSTD 功能开关时，`index.codec=default` 走 `LegacyPerFieldMapperCodec`；snapshot/显式开关有不同路径。每个 Segment 记录其格式，升级不会立即重写所有旧 Segment；兼容性应核对支持矩阵。见[CodecService][src-codec]、[FeatureFlag][src-feature]。 |
| 评分与缓存 | ES 默认 BM25 使用兼容包装，不能直接照搬原生 Lucene 的绝对分值；Filter 也不是必缓存，Query Context 更不是所有缓存都不能用。见第 9、14 题。 |

## 目录（按预估频率降序）

1. [倒排索引如何组织？Term Dictionary、FST 与 Posting List 如何配合？](#q01)
2. [分片、副本与文档路由如何工作？为什么不能直接修改主分片数？](#q02)
3. [为什么是近实时搜索？Refresh、Flush、Translog 有什么区别？](#q03)
4. [`text` 与 `keyword` 有什么区别？分词器和 Mapping 如何改变索引结构？](#q04)
5. [一次写入如何在主副本间同步？成功响应究竟保证了什么？](#q05)
6. [分布式搜索的 Query Then Fetch 如何执行？协调节点如何合并结果？](#q06)
7. [Query Context 与 Filter Context 有何区别？`bool` 查询如何执行？](#q07)
8. [Doc Values 与 Fielddata 为什么能支持排序、聚合？内存代价有何不同？](#q08)
9. [BM25 如何计算相关性？相比 TF-IDF 改进了什么？](#q09)
10. [Segment 为什么不可变？删除、后台合并与 `force_merge` 如何工作？](#q10)
11. [Bulk 为什么提高写入吞吐？缓冲区、Refresh、批次与并发如何调优？](#q11)
12. [Terms Aggregation 如何分布式执行？为什么存在计数误差？](#q12)
13. [Master 如何选举？新旧协调协议如何防止脑裂并发布 Cluster State？](#q13)
14. [有哪些缓存？缓存单位、准入条件与失效机制是什么？](#q14)
15. [更新与删除为什么不是原地修改？如何用序列号和 Primary Term 控制并发？](#q15)
16. [深分页为什么昂贵？`from/size`、`search_after`、PIT 与 Scroll 如何选择？](#q16)
17. [动态 Mapping 有什么风险？`object`、`nested` 与父子关系如何实现？](#q17)
18. [如何定位查询性能问题？Circuit Breaker 为什么不能完全防止 OOM？](#q18)
19. [ILM 与冷热数据层如何工作？Rollover、迁移与可搜索快照有什么关系？](#q19)
20. [与关系型数据库全文索引有何区别？一致性与事务边界是什么？](#q20)
21. [分片恢复与快照如何工作？副本为什么不能替代备份？](#q21)
22. [与 Solr 都基于 Lucene，架构与分布式能力有什么区别？](#q22)

---

<a id="q01"></a>
## 1. 倒排索引如何组织？Term Dictionary、FST 与 Posting List 如何配合？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **先把结构分成“查词”和“查文档”。** 每个 Lucene Segment、每个可检索字段都有自己的词项集合。分析后的 term 关联递增的 segment-local docID，还可关联词频、位置、offset/payload。不是一个全局 `Map<String, List<Integer>>`，docID 也不是 ES `_id`。
- **BlockTree 词典与词典索引是两层。** Lucene90 BlockTree 的 `.tim` 按共同前缀把词项组织为变长块，entry 是词项或子块引用，保存后缀、词项统计与 postings 元数据；`.tip` 的每字段 FST 将词项前缀映射到词典块导航信息，`.tmd` 保存相应元数据。不能说“.tim 全部就是 FST”或“FST 存放整个倒排列表”。
- **FST 压缩的是导航结构。** 它将字节输入序列映射到输出，利用共同前缀及可共享的等价后续状态/输出压缩表示，不只是普通 Trie。`seekExact/seekCeil` 可先经 FST 缩小到候选块，再在块中定位词项、读 postings 状态；前缀/自动机查询可枚举匹配词项，但匹配词很多时仍有展开与执行成本，不是任意通配符都 O(1)。
- **倒排列表按访问需要编码。** 递增 docID 可保存 d-gap，例如 `3,10,11` 的差分可理解为 `3,7,1`；块压缩进一步减少位宽。词频、位置等可在不同流中，普通布尔匹配不必读取短语查询需要的全部位置。常见 128 整数块、尾部 VInt 等布局必须注明具体 PostingsFormat，不能说每个 term 都有同样大小的文件或跳跃结构。
- **AND 通常用迭代器对齐，不先生成两个完整集合。** `ConjunctionDISI` 按估计 `cost()` 选 lead iterators，反复用 `advance(target)` 对齐候选 docID；一个迭代器越过候选，其他迭代器跟进。postings 的 skip 元数据帮助跳过不可能命中的块，避免逐项解码。另有 bitset/两阶段匹配路径，不能绝对说“永远按词频排序”。
- **关键版本区别：** 固定 ES 的 `PerFieldFormatSupplier` 默认返回基于 PFOR 的 `ES812PostingsFormat`，其 skip 使用多级结构，字段可覆盖格式。作为对照，原生 `Lucene912PostingsFormat` 每 128 项有 Level 0、每 32 块即 4096 项有 Level 1 的交错 skipdata；4096 是列表项数量，不是 docID 数值跨度。两者不可混写为 ES 默认布局。

### 区分度追问

一个 term 命中一千万文档，另一个只命中十个文档：为什么 `advance` 很重要？如果请求精确计数或全量聚合，为什么某些 top-score 跳过优化又不能直接使用？

### 来源与实现入口

[BlockTree 格式][lucene-blocktree]、[Lucene912 postings 格式][lucene-postings]；[ES 每字段格式选择][src-formats]、[ES812PostingsFormat][src-es812]、[ConjunctionDISI][src-conjunction]。评分上界跳过与 AND 求交不是同一件事，见[ScoreMode][lucene-scoremode]。

---

<a id="q02"></a>
## 2. 分片、副本与文档路由如何工作？为什么不能直接修改主分片数？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **一个分片是一份 Lucene 索引。** 每个复制组只有一个当前 Primary，Replica 保存相同逻辑文档并可服务搜索；主副本的内部 Segment、docID 不要求完全相同。同组主副本不能分配到同一节点，副本数可动态改变；副本通常改善冗余与读并发，不增加该组单主写入能力。
- **普通路由默认使用 `_id`，不是随机选节点。** 设主分片数为 `N`、`number_of_routing_shards=R`、`routing_factor=R/N`，普通路径可表示为 `floorMod(hash(routing), R) / routing_factor`，整数除法，routing 默认 `_id`。当 `R=N` 时才简化为常见的 `hash(routing) mod N`；负哈希不能直接套 Java `%`。
- **自定义 routing 减少查询扇出，但可能制造热点。** 指定 routing 的查询只查候选分片，未指定则通常查全部相关分片；get/update/delete 必须复用写入 routing。相同 `_id` 配不同 routing 可能落到不同分片，因此 routing 应与 ID 规则一起设计，不能假定索引内永远全局唯一。
- **分区路由是额外路径。** 普通 partitioned routing 在 routing 哈希上加入 `floorMod(hash(_id), partition_size)`，将同一 routing 分散到一组候选分片，换取更大查询扇出；要求 routing，也限制 join。time-series/routing-path 等模式有不同实现，本题公式不是所有索引模式的统一公式。
- **主分片数决定数据归属与恢复边界，不能只改数字。** 改 `N` 会改变哈希空间到复制组的映射，旧数据必须重新组织。`split/shrink` 创建新索引，利用链接/复制 Segment 及重新分配恢复，而不是在线改原索引的静态设置；split 受倍数与 routing space 限制，shrink 受因数、只读/健康、分片同节点和磁盘空间等约束，也可 reindex 后切 alias。
- **过度分片增加固定成本。** Cluster State 的路由与索引元数据、每分片引擎/Reader、每 Segment 每字段结构、恢复/任务管理都会增多；查询扇出和协调合并进一步放大成本。少量大分片又可能恢复慢，须按数据量、字段数、并发与故障恢复测量，不应机械使用“每 GB 一个分片”。

### 区分度追问

`N=5,R=30` 的索引为什么可 split 到 10、15、30，却不是任意整数？把大客户作为 routing 后，集群还有空闲节点为何仍可能出现热点？

### 来源与实现入口

[`_routing`][routing]、[split][split]、[shrink][shrink]、[分片容量规划][shard-sizing]；固定实现见[IndexRouting][src-routing]。普通索引当前默认值见[索引模块][index-modules]。

---

<a id="q03"></a>
## 3. 为什么是近实时搜索？Refresh、Flush、Translog 有什么区别？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **搜索读的是已打开的 Reader，不是每次直接读最新写入缓冲区。** 文档在分片上应用到 Lucene 写入状态，并记录 Translog，随后完成相应复制/持久化条件。返回成功不意味着现有搜索 Reader 已看到新文档；ES 默认 GET 的实时读取能力也不等于普通 Search 实时。
- **Refresh 负责搜索可见性。** 它使 Lucene 写出需要的缓冲内容并打开/刷新 NRT Reader，发布新的可搜索视图，**不要求 durable Lucene commit**。Segment 文件可先经文件系统缓存读到；“不需要 fsync”不等于“没有创建文件”或“永远不可能发生磁盘 I/O”。
- **Lucene writer flush 与 ES Flush 不同。** 前者把缓冲文档/删除写成 Segment，单独发生时不等于外部 Reader 已刷新，也不等于 commit。ES Flush 则推进 Lucene commit 与 Translog generation，使恢复不必从很早的日志开始；固定 `InternalEngine.flush` 中 roll generation 先于 `commitIndexWriter`，概念图不能冒充严格调用顺序。
- **Translog 补足两次 Lucene commit 之间的崩溃恢复。** 默认 `index.translog.durability=request` 在成功复制路径的主分片及已分配副本完成 Translog `fsync/commit` 后才报告成功；不是每次都把 Lucene 全索引 commit。`async` 默认每 5 秒同步日志，故崩溃时可能丢掉已确认的近期操作。
- **Flush 不等于无条件清空整个 Translog。** 可用 commit、检查点、安全提交和 reader/reference 决定哪些旧 generation 可回收；未引用且不再需要的文件才能删除。8.x 的复制历史还依赖 soft deletes/retention leases，不能用旧版“只靠保留 Translog”解释全部恢复。
- **NRT 是策略延迟，不是 1 秒 SLA。** 8.19 默认通常每秒刷新最近 30 秒有搜索的索引，search-idle、显式 refresh interval、负载等会影响行为。`refresh=true` 强制刷新会制造小段；`refresh=wait_for` 通常等待一次刷新使变更可见，监听器耗尽等有例外。关闭自动刷新后，`wait_for` 也不能凭空产生周期刷新。

| 操作 / 条件 | 主要解决的问题 | 不能推出的结论 |
|---|---|---|
| Lucene 缓冲区 flush | 写出 Segment、释放部分写入缓冲 | 已搜索可见或已 durable commit |
| ES Refresh | 发布可搜索 Reader 视图 | Lucene commit 已持久化 |
| Translog fsync/commit | 持久化近期操作记录 | 普通 Search 已可见 |
| ES Flush | Lucene commit、日志代际推进与回收 | 所有日志文件立即删除或磁盘永不故障 |

### 区分度追问

为什么可能出现“写入已确认，Search 查不到，GET 却查得到”？为什么 `refresh=true` 不能替代 `request` durability？

### 来源与实现入口

[NRT][nrt]、[Translog][translog]、[Refresh API][refresh-api]、[`refresh` 请求参数][refresh-param]、[实时 GET][get-api]；固定实现见[InternalEngine][src-engine]。

---

<a id="q04"></a>
## 4. `text` 与 `keyword` 有什么区别？分词器和 Mapping 如何改变索引结构？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **`text` 将输入分析为 term/token 流。** Analyzer 通常由零或多个 character filters、一个 tokenizer、零或多个 token filters 组成，分别处理字符、切分与 token 变换。普通默认分析器为 standard，可自定义索引/搜索分析器；二者需要语义兼容，但不必完全相同，例如搜索时同义词。
- **`keyword` 通常把整值作为单个 term。** 用于精确值、标签、标识及排序/聚合；normalizer 可做 lowercase 等单 token 归一化，所以“完全不分析、永远与 `_source` 字节一致”不准确。keyword 普通默认有 Doc Values、无 norms，而 text 默认没有 Doc Values、fielddata 默认关闭。
- **查询类型决定是否分析输入。** `match` 等全文查询走分析逻辑；`term` 等查询主要匹配已经索引的 term，不会对 text 输入执行完整全文分词。keyword 配置 normalizer 时相关查询还可归一化输入，不能把“term 不 tokenize”扩大为“任何字段都逐字节照搬输入”。短语查询额外依赖 token position，并受同义词、stopwords、slop 影响。
- **同一值可建立多种索引视图。** `title` 为 text、`title.raw` 为 keyword 是 multi-fields：全文匹配与整值排序分工；不是 text 自动拥有列值，也不是复制两份完整 `_source`。动态字符串映射常创建 `.keyword`，其 `ignore_above:256` 不应当成所有手工 keyword 字段的默认值。
- **字段类型决定结构和成本。** text 的 postings 可带 frequency/position、norms 支撑评分；keyword 多为整值词项及列值；数值/日期范围检索通常涉及 Lucene points/BKD，并可结合 Doc Values。不能把所有范围查询都解释为“在字符串 FST 上找区间”。`index:false` 与 `doc_values:false` 是不同控制项。
- **Mapping 不是任意可变 Schema。** 已有字段类型不能简单原地改，通常新建索引 reindex 后切换 alias；改变分析器不会自动重分析旧文档。`_source` 中有字段不代表它被索引，超 `ignore_above`、动态映射关闭等都可能造成“可取回但不能按预期搜索/聚合”。

独立 Mapping 示例（用于创建测试索引的请求体）：

```json
{
  "mappings": {
    "dynamic": "strict",
    "properties": {
      "title": {
        "type": "text",
        "fields": { "raw": { "type": "keyword", "ignore_above": 512 } }
      },
      "status": { "type": "keyword", "normalizer": "lowercase" },
      "price": { "type": "double" }
    }
  }
}
```

### 区分度追问

为什么 `_source.title` 有值，但按 `title.raw` 聚合缺了部分文档？更换 analyzer 后旧文档是否立刻按新规则被检索？

### 来源与实现入口

[text][text-type]、[keyword][keyword-type]、[Analyzer][analyzer]、[Normalizer][normalizer]、[multi-fields][multi-fields]、[数值字段][number-type]与[Lucene points 接口][lucene-points]。

---

<a id="q05"></a>
## 5. 一次写入如何在主副本间同步？成功响应究竟保证了什么？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **协调节点找到复制组，先由当前 Primary 执行。** 任一接收请求的节点可协调；根据路由找到 Primary，验证当前领导身份、映射及操作条件，执行本地变更并分配 shard-local sequence number，再把操作并行发送到相应 Replica。不是轮流串行写全部副本，也不是 Master 执行每条文档写入。
- **正确性核心是 in-sync 集合。** Master 维护复制组内被认为拥有全部已确认操作的 allocation IDs。Primary 必须使相关 in-sync 副本完成操作，或经 Master 确认把失败副本移出集合，才能成功完成该路径；不能简单说“固定配置的所有副本必须永远都在线”。初始化/迁移副本也可能收到操作，须与 in-sync 资格分开。
- **失败会改变复制组，而不是静默忽略。** 副本拒绝过时 Primary 或执行失败会触发失败/重试或摘除流程；旧 Primary 不能仅凭原身份一直继续写。Primary Term 与操作许可等帮助 fencing，Master 的协调任期和 shard Primary Term 是两个概念。
- **`wait_for_active_shards` 是执行前置条件。** 默认 1 只要求 Primary 活跃，可设数字或 all；它不是“写后只收这么多 ACK”的 quorum 参数，也不能保证这些副本之后都健康。执行中的 in-sync invariant 和 Translog durability 仍独立生效。
- **确认不等于多副本永不丢失。** 默认 request durability 约束主副本日志同步，保证还取决于成功路径与有效存储。只有 Primary 时可以写，但损失唯一物理副本就会丢数据；副本共故障、错误删除或不可靠底层存储也不是协议能消除的风险。
- **写超时不是确定未执行。** 客户端可能没收到已执行操作的响应；重试需考虑确定 `_id`、create/OCC、应用幂等语义。Bulk 是逐项结果，不是跨分片原子事务；不要用“至少多数副本 ACK”解释 ES 的整个文档复制模型。

### 区分度追问

配置两个 Replica，`wait_for_active_shards=all` 通过后有一个副本失败，为什么成功写入仍可能发生？客户端超时后重试自增脚本会有什么风险？

### 来源与实现入口

[读写复制模型][replication]、[Translog][translog]；[TransportReplicationAction][src-replication-action]负责路由、许可与传输，[ReplicationOperation][src-replication-op]负责活跃检查、复制及失败副本处理。

---

<a id="q06"></a>
## 6. 分布式搜索的 Query Then Fetch 如何执行？协调节点如何合并结果？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **Query 阶段散射到相关复制组的一份可用拷贝。** 常规搜索不把同一复制组的 Primary 与所有 Replica 都搜一遍；选择可用拷贝执行，routing、preference、自适应副本选择等影响路径。每个 shard 的 Reader 遍历相关 Segment，执行查询、收集局部 top hits 和聚合结果。
- **局部窗口不只是最终 page size。** 普通 `from/size` 搜索各分片须保留前 `from+size` 个候选，返回 docID、排序值/评分等 Query 结果；协调节点归并这些 TopDocs，跳过 from 再选最终 size。不是一开始就回传所有命中文档的完整 `_source`。
- **Fetch 阶段只取选中的文档。** 协调节点按 shard 把最终 docIDs 分组，请求 `_source`、stored fields、highlight 等所需内容，再装配响应。Fetch 也会有 I/O、解压和脚本等成本，不能将全部延迟归因于倒排检索。
- **默认评分统计来自执行搜索的 shard。** `query_then_fetch` 使用 shard-local term statistics；`dfs_query_then_fetch` 先增加统计收集阶段，在参与本次搜索的 shards 间汇总再评分。它改善分数可比性，不是永久全局词典，也不修复 Terms 聚合候选截断误差。
- **Top-score 与全量统计需求可能冲突。** 竞争性评分上界可跳过不会进入 top K 的块，但精确命中总数/某些聚合可能要求遍历全部匹配。`track_total_hits` 和排序/聚合结构影响执行方式，不能声称每次 Search 都扫描全部文档或都能跳过绝大多数文档。
- **协调节点也有资源边界。** 扇出、候选排序、聚合归并和 Fetch 响应占 CPU/内存；客户端高延迟可包含队列、网络和协调开销。部分 shard 失败的响应策略应显式检查，不能仅看 HTTP 成功就认定结果完整。

### 区分度追问

10 个分片执行 `from=100000,size=20`，为什么不是只保存 200 个候选？加一个 `size:0` 的聚合为何仍可能扫描大量命中文档？

### 来源与实现入口

[Search API][search-api]、[分页][pagination]；固定主线见[SearchQueryThenFetchAsyncAction][src-search-action]、[SearchPhaseController][src-search-controller]。本文普通 QTF 流程不覆盖可插入额外 RankFeaturePhase 的排名功能。

---

<a id="q07"></a>
## 7. Query Context 与 Filter Context 有何区别？`bool` 查询如何执行？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **Query Context 同时问“匹不匹配”和“相关多少”。** 子查询可计算 `_score`；Filter Context 只要求布尔匹配，忽略该子句对相关性评分的贡献。两者可使用相同底层 term/range 查询，不是两种完全独立的索引。
- **`bool` 的语义不要背错。** must 必须匹配并可贡献分数，filter 必须匹配但不贡献分数，must_not 排除匹配并处于过滤语境；should 可贡献分数。存在 should 且没有 must/filter 时，`minimum_should_match` 默认 1，否则默认 0；“should 永远必须至少命中一个”是错的。
- **省评分可省 norm、词频及打分工作，但不等于零成本。** Lucene 查询经 rewrite/Weight/Scorer 等生成匹配路径，Collector/ScoreMode 决定是否需要分数及是否必须完整枚举。高命中过滤、大范围扫描、高基数聚合仍可很贵；整个请求是否需要评分也不只由某一个 filter 子句决定。
- **过滤结果适合复用的是 docID 匹配集合。** 对不可变 Segment，同样过滤条件可重用 bitset/集合，不必重算评分；但缓存有准入条件、重复次数、段大小和内存限制。不是任何 `term` 放入 filter 都缓存，具体见第 14 题。
- **混合 Query 与 Filter 是常规用法。** 用全文子句排名，用 tenant/status/time 等约束候选；filter-only bool 通常得分 0，`constant_score` 可把过滤命中的分数统一为常数。不要为“缓存”把本来需要相关性排序的全文查询全部改成 filter。

独立搜索请求体：

```json
{
  "query": {
    "bool": {
      "must": [ { "match": { "title": "distributed search" } } ],
      "filter": [
        { "term": { "status": "published" } },
        { "range": { "price": { "lte": 100 } } }
      ]
    }
  }
}
```

### 区分度追问

把 should 加进已有 filter 的 bool，为什么有些文档即使不命中 should 仍返回？为什么 filter-only 请求仍可能消耗很多 CPU？

### 来源与实现入口

[Query/Filter Context][query-filter]、[`bool`][bool-query]、[Node Query Cache][query-cache]；底层收集需求见[Lucene ScoreMode][lucene-scoremode]。

---

<a id="q08"></a>
## 8. Doc Values 与 Fielddata 为什么能支持排序、聚合？内存代价有何不同？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **倒排方向和列值方向相反。** 倒排是 term → docIDs，适合按值找文档；排序/聚合需要对命中 docID 读取字段值。Doc Values 在索引时建立磁盘列式结构，按 Segment、字段组织，字符串可用词典+ordinal，数值可用专用压缩；不是每次反向扫描全部 postings。
- **Doc Values 不等于 `_source`。** `_source` 用于取回原 JSON，列值是类型化的检索视图，多值顺序/重复项等不应当成原 JSON 的保真副本。大多数支持字段默认有 Doc Values，但 text 不支持；部分只开列值、不建倒排的字段仍可慢速查询。
- **Fielddata 是 text 上的高风险替代路径。** 启用后从倒排构建 doc → 分析后 term 的访问结构并缓存于堆；`New York` 聚合的是分析后的词，不是自动恢复完整原字符串。通常应使用 keyword 子字段，而不是为一个报错就开启 text fielddata。
- **Global ordinals 是 shard 内跨段统一。** 各 Segment 的字符串 ordinal 互不一致，需要映射到 shard-global ordinal 才便于某些聚合。它可以建立在 keyword Doc Values 上，**不代表开启了 text fielddata**；“global”也不等于跨全 ES 集群统一。
- **磁盘列值不代表零堆成本。** 词典/ordinal 映射、bucket 状态、排序候选和 request 结构仍占内存；列值文件依赖页缓存及 I/O。高基数容易使首次聚合和新段可见后的 ordinal 重建变贵，仍可能碰到 breaker。
- **`eager_global_ordinals` 是成本迁移。** 通常惰性构建；开启 eager 后在 Refresh 期间、对搜索可见前构建，减少首次查询尖峰，却增加刷新/写入成本。只读单 Segment 的 shard 可省跨段映射，但不能据此建议写入索引反复 force merge。

### 区分度追问

keyword 已开启 Doc Values，为什么第一次 terms 聚合仍慢、刷新后又出现尖峰？改用 eager ordinals 后为什么写入可见性延迟可能增加？

### 来源与实现入口

[Doc Values][doc-values]、[text Fielddata][text-type]、[eager global ordinals][global-ordinals]；字符串聚合路径见[TermsAggregatorFactory][src-terms-factory]与[GlobalOrdinalsStringTermsAggregator][src-terms-global]。

---
