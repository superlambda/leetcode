# HBase 基础与 LSM-Tree 底层原理面试题（22 题）

> 面向分布式存储、大数据基础设施与后端技术面试。本文的“基础”指数据结构、读写路径、持久化与恢复协议，而不是 Put/Get API 的使用方法。不绑定具体业务项目，不扩展 Phoenix 等上层 SQL 系统。

## 版本口径与阅读说明

- **主体版本：Apache HBase 2.6.x；实现细节固定到源码 tag `rel/2.6.7`。** 这是可复核的教学快照，不代表生产选型建议，也不把整个 2.x 的行为视为完全相同。核对日期：**2026-12-31**。当日官方发布索引列有 2.6.7 和 3.0.1；本文仍明确以 2.6.7 为主。[发布索引][release]、[固定构建文件][pom]。
- **默认讨论普通分布式部署、HDFS 存储、主 Region 的读写，以及普通用户表。** Standalone、本地文件系统、其他文件系统实现、Region replica 的时间线读、跨集群复制等不能直接套用这些默认结论。HDFS 文件副本与 HBase Region replica 是两套不同机制。
- **官方新分页面是滚动文档，不是冻结的 2.6.7 手册。** 旧 `/book.html` 在核对时标示 `4.0.0-alpha-1-SNAPSHOT` 并提示 legacy；涉及默认值、实现顺序和小版本边界，以固定 Java/XML 源码交叉核对，不从开发分支反推 2.6.7。[当前文档入口][docs]。
- **依赖版本必须区分三层：支持矩阵、构建依赖和部署的有效版本。** 固定 POM 的 Hadoop 2 构建版本为 2.10.2、Hadoop 3 为 3.4.3、ZooKeeper 为 3.8.6；这些数字不是“最低兼容版本”。当前官方矩阵的 HBase 2.6 行列出 Hadoop 2.10.2+、3.3.5+、3.4.0+，其中 Hadoop 3.4 支持注明从 HBase 2.6.2 起；矩阵未列出的任意更新大版本不能自动视为已支持。ZooKeeper 页面给出的 3.4.x 下限是与历史 `useMulti` 功能有关的总体说明，不是对 2.6.7 安全性、依赖冲突和生产可用性的完整认证。[依赖说明][prereq]、[固定 POM][pom]。
- **版本特性单独标注。** In-Memory Compaction 从 HBase 2.0 引入；MOB 的 Apache 初始 GA 实现按官方文档与 HBASE-11339 的 2.0.0 Fix Version 说明，不混同厂商回移植版本。2.6.7 默认客户端 Registry 与 3.0.1 的默认创建路径也不同，分别见第 10、20、22 题。
- **星级和同星内部顺序是面试经验上的预估频率，不是统计调查。** 全文整体降序排列：9 道五星、10 道四星、3 道三星。偏存储引擎岗位会提高文件格式、墓碑回收和恢复题的权重。
- 每题给出可复述的机制要点、区分度追问与证据入口。源码用于解释状态与分支，不要求背方法名。示意图省略认证、协处理器和部分错误分支；静态阅读不等于完成故障注入或性能验证，实际验证范围见文末。

## 高频题目目录

| 编号 | 题目 | 预估流行度 |
| --- | --- | --- |
| 1 | [LSM-Tree 为什么适合写密集场景？与 B+ 树如何权衡三种放大？](#q01) | ⭐⭐⭐⭐⭐ |
| 2 | [HBase 的架构角色与 HDFS、ZooKeeper 如何协作？](#q02) | ⭐⭐⭐⭐⭐ |
| 3 | [一次 Put 的 WAL、MemStore、MVCC 与 Flush 路径是什么？](#q03) | ⭐⭐⭐⭐⭐ |
| 4 | [Get／Scan 如何合并 MemStore 与多个 HFile？](#q04) | ⭐⭐⭐⭐⭐ |
| 5 | [Minor／Major Compaction 与墓碑安全回收有什么区别？](#q05) | ⭐⭐⭐⭐⭐ |
| 6 | [RowKey 如何影响排序、热点与预分区？](#q06) | ⭐⭐⭐⭐⭐ |
| 7 | [Region 如何分裂、分配和负载均衡？](#q07) | ⭐⭐⭐⭐⭐ |
| 8 | [HFile 的 Data Block、索引与 Bloom Filter 如何工作？](#q08) | ⭐⭐⭐⭐⭐ |
| 9 | [单行强一致如何实现？跨行与 Scan 的事务边界是什么？](#q09) | ⭐⭐⭐⭐⭐ |
| 10 | [客户端如何通过 Registry 与 hbase:meta 定位 Region？](#q10) | ⭐⭐⭐⭐ |
| 11 | [WAL 的持久性由什么保证？两类副本有何区别？](#q11) | ⭐⭐⭐⭐ |
| 12 | [MemStore 内存、Flush 与写入背压如何关联？](#q12) | ⭐⭐⭐⭐ |
| 13 | [多版本、TTL 与四类 Delete 如何决定可见性？](#q13) | ⭐⭐⭐⭐ |
| 14 | [BlockCache、Bloom 与索引分别减少哪些读成本？](#q14) | ⭐⭐⭐⭐ |
| 15 | [默认策略、Date-Tiered 与 Stripe 如何权衡 Compaction？](#q15) | ⭐⭐⭐⭐ |
| 16 | [RegionServer 宕机后如何拆分 WAL、重放并接管 Region？](#q16) | ⭐⭐⭐⭐ |
| 17 | [HBase 与 Cassandra 的架构和一致性哲学有何区别？](#q17) | ⭐⭐⭐⭐ |
| 18 | [HBase 宽列模型与关系型数据库的适用边界是什么？](#q18) | ⭐⭐⭐⭐ |
| 19 | [Bulk Load 为什么能绕过普通 Put？还有哪些约束？](#q19) | ⭐⭐⭐⭐ |
| 20 | [In-Memory Compaction 如何把 LSM 思想用于 MemStore？](#q20) | ⭐⭐⭐ |
| 21 | [Snapshot、Reference 与 HFileLink 为什么影响空间回收？](#q21) | ⭐⭐⭐ |
| 22 | [MOB 为什么分离较大 Value？如何改变读写与清理路径？](#q22) | ⭐⭐⭐ |

---

<a id="q01"></a>
## 1. LSM-Tree 为什么适合写密集场景？与 B+ 树如何权衡三种放大？

**预估流行度：⭐⭐⭐⭐⭐**

**标准答案（要点）：**

- **核心不是“没有随机写”，而是延迟并批量组织更新。** HBase 将 mutation 编码为 WAL 顺序追加，把 Cell 插入内存中的有序 MemStore；Flush 按 Key 顺序输出不可变 HFile，而不是每次 Put 都去寻找并改写已有文件中的目标页。之后 Compaction 合并有序文件，整理版本和删除状态。
- **随机逻辑更新转成追加与批量输出，减少每次更新的独立寻址与页维护成本。** 多条写可共享 WAL 同步，内存排序吸收离散 Key，刷盘一次写出一批记录，磁盘与网络带宽更容易被充分利用。但 WAL 和 HFile 是不同输出流，HDFS 有副本流水线，后台任务也会争用设备；“顺序写优化”不保证所有物理 I/O 永远顺序。
- **与 B+ 树的根本差别是更新组织方式。** B+ 树需要定位目标叶页、维护页内有序结构，必要时分裂页；脏页随后写回。LSM 不原地更新已有 HFile，而是产生新版本，再通过合并回收旧版本。B+ 树同样可以有 WAL、Buffer Pool、延迟刷页与批量优化，不能用“B+ 树每次更新都立刻随机写盘”的稻草人比较。
- **写放大**是实际重写／持久化的数据量相对逻辑写入量：WAL、Flush、Compaction 会让一条逻辑数据被写多次。HDFS 副本还增加底层字节成本，但分析时应明确是否把副本倍数算入同一个指标。LSM 不是“每条数据只写一次”。
- **读放大**来自一次逻辑查询可能检查多份有序数据、索引和版本；**空间放大**来自旧版本、墓碑、重复 Key、合并期间新旧文件共存，以及快照保留。更积极的 Compaction 通常增加写放大，以换取更低的读放大与空间放大；延缓合并则可能暂时降低重写成本，增加另外两者。不存在三个指标都无代价最优的通用配置。
- **场景取舍必须包含访问方式与硬件。** 写密集、批量摄入和有序范围访问适合考察 LSM；严格点查尾延迟、更新频率低且索引页容易缓存的负载可能偏向 B+ 树。但 SSD、缓存、Bloom、合并策略和数据分布都会改变结果，不能只根据“读多／写多”给出绝对结论。

**追问方向：** 如果关闭 Compaction，短期写吞吐可能上升，为什么一段时间后反而出现写阻塞？应联系 StoreFile 数量、读放大、Flush 调度和背压，而不是只答“磁盘满了”。

**来源：** [HRegion 写入与刷盘][hregion]、[HStore 文件组织][hstore]、[Compactor][compactor]、[默认合并策略][exploring]、[InnoDB 索引页组织对比][innodbstructure]。

---

<a id="q02"></a>
## 2. HBase 的架构角色与 HDFS、ZooKeeper 如何协作？

**预估流行度：⭐⭐⭐⭐⭐**

**标准答案（要点）：**

- **Table 按 RowKey 有序范围切分为 Region。** 普通用户 Region 表示一个左闭右开的键区间，包含多个 Store；一个 Store 对应这个 Region 的一个 Column Family，持有自己的 MemStore 和 StoreFiles。文件在这个粒度组织，不能理解成“整个表一个 MemStore”。
- **HMaster 是控制面。** 负责 Region assignment、表／列族 DDL、负载均衡与 RegionServer 失效后的恢复协调；这些工作涉及可持久恢复的 Procedure 状态。常规用户 Put/Get 由客户端直接发给持有目标 Region 的 RegionServer，不先经 HMaster 转发。控制面高可用不是靠在每次数据请求中参与仲裁。
- **RegionServer 是数据服务面。** 持有多个已打开 Region，执行行锁、MVCC、WAL 写入、内存读写、Flush、Compaction 和扫描。它保存运行时内存与缓存，但普通分布式部署的持久数据不只在其进程或本地盘中。
- **HDFS 提供共享持久文件与块副本。** HFile、WAL 和有关文件状态通常放在配置的 HDFS 路径；新 RegionServer 能访问同一批持久文件，并恢复尚未 Flush 的日志。RegionServer 与 DataNode 可以同机以改善 locality，但逻辑角色不同，HDFS 的块放置也不等于每个文件永久位于该 RegionServer 的本地盘。
- **ZooKeeper 承担协调与部分 bootstrap 信息。** 包含 active Master、RegionServer 存活注册、meta 位置等相关 znode；Session 失效可触发服务失效处理。完整用户 Region 区间目录主要在 `hbase:meta`，不是把所有 RowKey 路由存进 ZooKeeper。客户端获取 bootstrap 信息的 Registry 有版本和配置差异，见第 10 题。
- **单主服务与共享存储降低了接管的数据迁移成本。** 主 Region 的正常写入只由其当前所有者协调，文件冗余由 HDFS 承担；故障后不必先把整个 Region 从失效主机复制出来。但接管仍需失效检测、旧写入隔离／WAL lease 恢复、日志拆分重放、打开文件与缓存预热，不能保证“宕机后瞬时恢复”。

```text
Client -- cached region location / meta lookup --> RegionServer
                                                    |
                                      Region [startKey, endKey)
                                                    |
                                      Store per Column Family
                                        /                 \
                                  MemStore              HFiles
                                      \                   /
                                       WAL / shared HDFS

HMaster + ZooKeeper: assignment, liveness, recovery coordination
（图只表示逻辑职责；WAL 不是 HFile 的读取索引。）
```

**追问方向：** HMaster 短暂不可用时，为什么部分已有客户端还能读写，但新建表、失效 Region 恢复或重新定位可能受影响？不要回答“Master 不走数据面，所以永远没有影响”。

**来源：** [Region／Store 架构][regions]、[ServerCrashProcedure][servercrash]、[固定 ZK Registry][zkregistry]、[HRegion][hregion]。

---

<a id="q03"></a>
## 3. 一次 Put 的 WAL、MemStore、MVCC 与 Flush 路径是什么？

**预估流行度：⭐⭐⭐⭐⭐**

**标准答案（要点）：**

- **入口先确认路由、服务状态与资源。** RegionServer 将 RPC 交给目标 HRegion，校验行范围、列族、mutation 和内存限制；普通批量路径组织 mini-batch，取得相关行锁并准备时间戳。mini-batch 是执行／日志组织单位，不是对外承诺的跨行事务。
- **固定 2.6.7 普通 Put mini-batch 的关键顺序是：构造 WALEdit → append WAL 并按有效 Durability 处理同步 → 写入 MemStore → 完成 MVCC → 正常成功返回。** `HRegion.doMiniBatchMutate` 的第 4 步调用 `doWALAppend`，其内部 `wal.appendData` 后调用 `sync(txid, durability)`；第 5 步才调用 `writeMiniBatchOperationsToMemStore`，之后完成 mini-batch 的 MVCC。不要把其他历史实现的时序直接套进本版。
- **WAL 记录可重放的变更，不是缓存完整表。** WALKey 带 Region 身份和有关序号，WALEdit 含 Cell；日志文件一般可包含多个 Region 的 edit。append 是交给日志流／实现的追加步骤，不等于已达到所需持久级别；有效 Durability 决定是否等待同步，具体区别见第 11 题。
- **为什么要写 ahead？** 在正常同步持久性路径中，不能先发布并确认一个只有易失内存副本、却没有可恢复记录的 mutation。若 WAL 已达到所需恢复保证但还没更新 MemStore，崩溃后可重放；若响应在成功后丢失，客户端看到的超时仍可能是结果未知。`SKIP_WAL`／`ASYNC_WAL` 主动放宽保证，不能继续承诺同样的崩溃持久性。
- **MemStore 有序保存 Cell，但“放进内存”不等于“读可见”。** 普通 active segment 的 CellSet 以 ConcurrentSkipListMap 配合 CellComparator 组织 Key，支持并发有序插入，而不是无序 HashMap；DefaultMemStore 还有供 Flush 使用的 snapshot，启用 In-Memory Compaction 时另有 immutable segment pipeline。Cell 的内部 sequenceId／MVCC write number 用于过滤未完成写，不能与用户 timestamp 混为一谈。
- **MVCC 发布完成前缀，避免暴露同行 mutation 的中间状态。** `completeAndWait` 不仅标记自己的 WriteEntry 完成，还等待 Region read point 至少到自己的 write number；同行冲突与条件更新另由行锁等协调。只有正常成功路径完成后才可响应成功，异常路径的资源释放不等于 mutation 成功。
- **Flush 是异步持久化另一阶段。** 达到相关阈值后，刷盘把需要持久化的内存状态转成 snapshot，新写继续进入新的 active；按列族输出排序 HFile，提交文件并更新 Store 状态后才能清 snapshot。WAL 中的 Flush 标记与序号协调恢复、日志回收。一次 Put 成功不要求立即 Flush 成 HFile。

```text
普通同步 Put（2.6.7，省略协处理器等分支）
校验 / 行锁 / mini-batch
  -> WALEdit + WALKey
  -> WAL append -> 按有效 Durability 同步
  -> MemStore 更新（暂受 MVCC read point 限制）
  -> MVCC completeAndWait
  -> 成功响应

之后：snapshot -> HFile 写出与提交 -> 清 snapshot / 更新恢复边界
```

**追问方向：** WAL 已同步但 RPC 响应丢失，重试 Put 和重试 Increment 是否都有天然 exactly-once 保证？应区分日志恢复、固定 timestamp 的覆盖语义、nonce 机制与业务重试。

**来源：** [HRegion：doMiniBatchMutate／doWALAppend][hregion]、[MVCC][mvcc]、[DefaultMemStore][memstore]、[CellSet 并发跳表][cellset]、[WAL 接口][wal]。

---

<a id="q04"></a>
## 4. Get／Scan 如何合并 MemStore 与多个 HFile？

**预估流行度：⭐⭐⭐⭐⭐**

**标准答案（要点）：**

- **先定位 Region，再按目标列族取得 scanners。** Region 层组织行返回；每个 Store 的读来源包括 active MemStore、snapshot，启用内存合并时还包括相应 segments，以及当前 StoreFiles。Get 可理解为受单行范围等约束的读取路径，但不要断言每种 API 都执行完全相同的预筛选。
- **各来源有序，不需要把全部文件读入内存后全局排序。** StoreScanner 通过 scanner heap 做多路归并；每个 scanner seek 到查询起点，当前较小 Key 的来源推进。StoreFileScanner、HFile reader 和块索引负责文件内定位，文件范围、时间范围、Bloom 与 lazy seek 可减少实际打开／读取成本。
- **Cell 的逻辑排序决定合并顺序。** 对普通用户表，row、family、qualifier 按字节序升序，timestamp 降序，type 在同 timestamp 下按相应降序比较；完整比较在 Key 相等时还可用内部 sequenceId 破平局。`hbase:meta` 的 row 比较有特殊处理，不能拿用户表规则解释所有内部表。
- **合并出的 Cell 还需经过可见性匹配器。** 先受 scanner read point 约束，再由 query matcher 处理行／列范围、timestamp 时间范围、DeleteTracker、TTL、版本计数、过滤器等，最终决定 INCLUDE、SKIP 或 seek 到下一列／下一行。不是“找到 timestamp 最大的任意记录就直接返回”。
- **墓碑可能在一个来源，旧 Put 在另一个来源。** 删除标记必须参与合并和跟踪，屏蔽它覆盖的 Put；跨文件的版本与 tombstone 解释了为什么读路径比单次内存插入更复杂。版本选择以用户 timestamp 等语义为主，内部 sequenceId 管理可见性／恢复，二者不是一个“最新”的定义。
- **读放大不是简单的 HFile 个数等式。** 文件越多，潜在 scanner、seek、索引检查与归并成本越高；实际磁盘 I/O 还受文件键范围重叠、Bloom、缓存、列投影和时间范围影响。Compaction 可以减少重叠与历史冗余，但合并自身争用 CPU/I/O，不能只追求最少文件。
- **Scan 需要跨行乃至跨 Region 继续推进。** 客户端按返回位置获取后续 Region 的 scanner；Region split、move 或 scanner lease 失效可能导致重新定位和恢复扫描。一次长扫描不等于获得整个表在某个全局提交时刻的事务快照。

**追问方向：** MemStore 中有 Delete(t=20)，HFile 中有 Put(t=10)，为什么不能只查磁盘命中就返回？如果文件 Bloom 表示“目标 qualifier 不存在”，又为什么仍可能需要考虑 family-level Delete？

**来源：** [HStore scanner 组合][hstore]、[StoreScanner][storescanner]、[StoreFileScanner][filescanner]、[CellComparatorImpl][comparator]、[用户 query matcher][usermatcher]、[StoreFileReader 的 Bloom 预筛选][filereader]。

---

<a id="q05"></a>
## 5. Minor／Major Compaction 与墓碑安全回收有什么区别？

**预估流行度：⭐⭐⭐⭐⭐**

**标准答案（要点）：**

- **Compaction 以 Store 为基本粒度。** 即一个 Region 内的一个 Column Family。它选择现有 StoreFiles，进行有序归并与语义过滤，写出新的不可变文件，成功提交／替换后才将旧文件退出活动集合。不能描述为“一次把整个 Region 所有列族的数据混成一个 HFile”。
- **Minor 通常只选择部分文件，主要减少文件数量与重叠。** 它也可能去除 TTL 过期、超出版本限制或已被删除的 Put；固定 2.6.7 的 Minor matcher 还检查冗余 DeleteColumn／DeleteFamily。因此“Minor 完全不清理过期数据、绝不删任何墓碑”不准确。
- **但 Minor 不能一般性丢弃仍需屏蔽未入选文件的墓碑。** 例如 F1 中有 Put(t=10)，F2 中有 DeleteColumn(t=20)；只合并 F2/F3 时若直接丢墓碑，F1 的旧值会在后续读取中复活。安全回收的核心是证明相关旧数据被覆盖、已不可见或已经一起处理，而不是只看 tombstone 的年龄。
- **Major／all-files 合并提供更完整的回收范围，但不是无条件擦除所有历史。** 默认 StoreEngine 的完整合并可处理该 Store 选择时的完整文件集合，清理满足条件的墓碑、被删 Put 和无效版本；并发 Flush 仍可产生新文件。实际过滤受最小活动读点、KEEP_DELETED_CELLS、版本／TTL 保留、purge 时间窗口以及 NEW_VERSION_BEHAVIOR 分支约束，不能仅以“命令叫 major”断言一切被删数据都消失。
- **逻辑回收与物理空间归还是两步。** 合并会同时占用输入与输出空间，旧文件还可能被 scanner、Snapshot、Reference 或 HFileLink 保留，之后由清理机制决定是否删除。Major 后仍占空间不一定是合并失败，见第 21 题。
- **普通默认合并常写出一个结果文件，但不是所有策略都如此。** Date-Tiered 可按时间窗口输出多文件，Stripe 可按键范围输出；因此“Major 永远将 Region 变成一个文件”在粒度与输出数量上都错。
- **低峰调度是成本控制，不是默认事实。** 固定 2.6.7 的 `hbase.hregion.majorcompaction` 为 604800000 ms（7 天），jitter 为 0.50；自动时间触发并非关闭。生产可以按 I/O 预算、业务低峰与回收需求调度；设为 0 只关闭 time-based 自动 Major，用户请求和某些 size-based／all-files 路径仍可能发生，不能等同于禁掉所有 Major 或所有 Compaction。

**追问方向：** 已经过 TTL 的墓碑能否独立删除？请构造“旧 Put 在未合并文件中”的反例，再说明并发 reader 的 read point、历史保留配置和文件引用分别限制哪一步。

**来源：** [Compactor][compactor]、[Compaction matcher][compactionmatcher]、[2.6.7 Minor 的冗余墓碑过滤][minormatcher]、[Major matcher][majormatcher]、[固定默认配置][defaults]、[Date-Tiered writer][datewriter]。

---

<a id="q06"></a>
## 6. RowKey 如何影响排序、热点与预分区？

**预估流行度：⭐⭐⭐⭐⭐**

**标准答案（要点）：**

- **RowKey 是数据主访问路径，也是分片范围依据。** 普通用户表按字节序有序组织；Region 是连续键区间，Get 按键定位，Scan 按 start/stop row 推进。数字的字符串表示、变长编码与二进制编码排序可能不同，不能假定字符 `"10"` 一定排在 `"2"` 后。
- **单调递增前缀会把新写集中在尾部 Region。** 时间戳／递增序号为键的主要排序前缀时，同一时段的大多数新写进入同一尾部范围。分裂后新的最大键仍落到其中一个子 Region，热点可以继续跟随右侧，而不是自动平均分给所有 RegionServer。
- **预分区必须与真实 Key 分布匹配。** 建表时指定内部 split keys，提前建立多个 Region；只有写入确实覆盖这些范围，才可能并行承载负载。给单调键预分许多冷区间，或 split keys 与实际编码不一致，不能解决尾部热点；实际 placement 还依赖 assignment/balancer。
- **可用确定性散列／盐前缀打散写入，再保留原逻辑键。** 类似 `bucket|logicalKey` 把相同逻辑键稳定映射到一个桶，避免重试写到不同位置。代价是原来的逻辑范围被拆为多段，需要多个 Scan 与归并；按键 Get 也需能重新计算桶。随机前缀、过多桶和毫无边界设计的 hash 不是免费优化。
- **反转时间戳或数字并不普遍等价于消除热点。** 反转时间用于每个前缀内部的最新优先访问，若所有行仍共享同一低基数前缀，仍可能集中写入。应同时评估前缀基数、单行／单桶写入率、查询局部性、键长度和预分区边界。
- **同一热行不能靠 Region split 横向拆散。** 一行不能跨两个 Region；极热 RowKey 的同行锁与单主服务可成为瓶颈，超大单行也可能妨碍有效 split。Region 数多不等于有效并行度高。

下面只是四桶的字节序示意；散列函数、桶数和查询代价必须由真实负载评估，不是通用生产模板：

```python
from hashlib import sha256


def salted_rowkey(logical_key: bytes, buckets: int = 4) -> bytes:
    if not 1 <= buckets <= 16:
        raise ValueError("buckets must be in [1, 16]")
    digest = int.from_bytes(sha256(logical_key).digest()[:8], "big")
    prefix = f"{digest % buckets:02x}|".encode("ascii")
    return prefix + logical_key
```

对应四个盐前缀 `00|`、`01|`、`02|`、`03|` 的 HBase Shell 建表示意：

```ruby
create 't', 'f', {SPLITS => ['01|', '02|', '03|']}
```

**追问方向：** 加盐后查询一段逻辑键范围需要几个 scanner？如何处理分页、全局顺序和新增桶数？如果桶算法改变，旧数据的位置为什么不能直接按新算法推导？

**来源：** [RowKey／RegionServer 设计讨论][sizing]、[Region 范围与 split][regions]、[Cell 比较器][comparator]、[SplitTableRegionProcedure][splitproc]。

---

<a id="q07"></a>
## 7. Region 如何分裂、分配和负载均衡？

**预估流行度：⭐⭐⭐⭐⭐**

**标准答案（要点）：**

- **Split 改键范围，balance 改服务位置。** 父 Region `[a,z)` 在合法 split key `m` 处分为 `[a,m)` 与 `[m,z)`；move/balance 不改变这个键范围，只改变 Region→RegionServer 的归属。多 Region 可分配到多节点，但是否更均衡还取决于负载和访问模式。
- **触发策略不是一个永恒固定的大小阈值。** 2.6.7 默认 RegionSplitPolicy 为 SteppingSplitPolicy，会结合该表在当前 RegionServer 上的 Region 数等条件选择目标；固定配置的 `hbase.hregion.max.filesize` 为 10 GiB，`hbase.hregion.split.overallfiles=false`，默认判断可能由某个 Store 大小触发，而不是简单求整个 Region 所有文件总量达到 10 GiB。
- **需要可用的合法切分点。** 自动 split point 从能够提供候选的 Store 中选择，常与最大 Store 有关；不是 RowKey 的算术中点，也不保证记录数、字节数和请求流量都一半一半。超大单行、仍有 Reference、系统 Region、前缀策略或禁用 split 等会带来限制。
- **2.6.7 由持久 Procedure 协调。** SplitTableRegionProcedure 检查并锁定父 Region，关闭／unassign 父 Region，建立 daughter Region 文件状态与序号边界，更新 `hbase:meta`，再 assign/open 子 Region。达到关键 meta 提交状态后，不是任意阶段都可一般性 rollback；恢复通常要根据持久状态重试并向前完成。
- **子 Region 初期可复用父 HFile 的半区间 Reference。** Reference 存 split key 和 top/bottom 范围，reader 在原文件上限制读取；不需要立即把全部父文件复制两份。后续 Compaction 可物化子 Region 自己的 HFile，并解除引用，但 split 仍有父 Region 关闭、元数据更新、客户端重定位和后续 I/O 成本。
- **Balancer 优化 placement，不承诺完美均衡。** 默认 StochasticLoadBalancer 评估多种成本和候选移动计划，而不只是让 Region 数相等；资源预算、locality、系统表和负载观测都会影响选择。移动一个热 Region 可迁移热点，却无法让这个 Region 同时由多个主写节点承载。

**追问方向：** 自动分裂完成后客户端仍向父 Region 发送请求会怎样？为什么 `hbase:meta` 的更新、父子 Region 开关顺序和客户端缓存失效必须协调，而不是直接改两个 start/end key？

**来源：** [RegionSplitPolicy][splitpolicy]、[SteppingSplitPolicy][stepping]、[SplitTableRegionProcedure][splitproc]、[HRegionFileSystem 的 Reference 创建][regionfs]、[StochasticLoadBalancer][balancer]、[默认参数][defaults]。

---

<a id="q08"></a>
## 8. HFile 的 Data Block、索引与 Bloom Filter 如何工作？

**预估流行度：⭐⭐⭐⭐⭐**

**标准答案（要点）：**

- **HFile 是不可变、有序且分块的 StoreFile 格式，不是每个 Cell 一个文件。** Cell 按 Key 排序写入 Data Blocks；还包含数据块索引、有关元信息、Bloom 数据与固定 trailer。HFile block 是引擎读取／缓存单位，HDFS block 是文件系统存储单位，两者的大小与职责不能混用。
- **打开文件先获得定位所需元信息。** trailer 等信息帮助 reader 找到 file-info、根索引及必要的 load-on-open 结构；索引条目记录 Key 与下层块的 offset、on-disk size。大文件可有根／中间／叶子多级索引，小文件可能只需单级，不是所有文件固定三层。
- **查找过程类似层次化页索引，但不能称为在线更新的 B+ 树。** 用索引 Key 定位目标下层块，必要时加载非根索引，再读取／缓存 Data Block 并在块内 seek。非根索引中的 entryOffsets 支持变长条目的二分查找。Put 不对已有 HFile 做页分裂或原地插入，Flush／Compaction 会写出新的文件及索引。
- **Bloom 是概率型存在性预筛选，不是定位索引。** 对集合成员没有设计上的假阴性；返回“不可能存在”时可安全跳过相应候选，返回“可能存在”仍要查真实 Key。复合 Bloom 可分块，减少为一个大文件整体常驻完整 Bloom 的压力；损坏或不可用时必须保守处理，不能据此遗漏真实数据。
- **过滤内容取决于类型。** ROW 跟踪 RowKey，ROWCOL 跟踪 row+qualifier 的逻辑组合，ROWPREFIX_FIXED_LENGTH 跟踪固定长度前缀。文件本身已经属于一个列族。ROWCOL 必须保留／检查 family-level Delete 的相关存在性，不能因为目标 qualifier 的 Put 不在文件里就漏掉会遮蔽它的墓碑。
- **假阳性率与空间开销存在明确权衡。** 若 m 为位数、n 为插入的不同 Bloom Key 数、k 为哈希次数，理想模型下 `p ≈ (1 - exp(-kn/m))^k`，最优 `k ≈ (m/n) ln 2`；目标 p=1% 时约需 9.6 bit/key、k≈7。实际还受分块、对齐、元信息、哈希和 Key 分布影响，不应把理论数字当作文件实测大小。
- **版本边界：HFile v2 引入多级索引与 compound Bloom 等结构，v3 增加 tags／安全相关格式支持。** 2.6.7 新写文件默认格式为 3；v3 不意味着所有 Cell 都有非空 tags。当前 HFileReaderImpl 统一处理相关格式，不应按旧资料虚构本版的独立 V2/V3 主 reader。

**追问方向：** Bloom 的假阳性率降到千分之一，为什么不一定使 Get 更快？应比较额外 Bloom 空间／缓存占用、计算成本、文件数、已有缓存命中率和真实缺失查询比例。

**来源：** [HFile 格式正文][hfileformat]、[HFileBlockIndex][hfileindex]、[HFileReaderImpl][hfilereader]、[StoreFileReader][filereader]、[BloomFilterFactory][bloomfactory]、[BloomFilterUtil][bloomutil]、[默认文件格式][defaults]。

---

<a id="q09"></a>
## 9. 单行强一致如何实现？跨行与 Scan 的事务边界是什么？

**预估流行度：⭐⭐⭐⭐⭐**

**标准答案（要点）：**

- **默认主 Region 为单行操作提供明确的原子性与已提交可见性。** 一次有原子边界的行 mutation 可以跨 Column Families 一起生效；同行条件检查与更新可通过 CheckAndMutate 等行级 API 协调。多次独立 Put 不是自动一个事务，客户端 batch 也不是跨行事务封装。
- **单主写入是基础，但不足以独自证明原子性。** 一个主 Region 正常只有当前拥有它的 RegionServer 负责写入，避免多主并发写冲突；仍需同行锁、MVCC、正确的日志／内存顺序以及故障期间的所有权协调，才能避免暴露同行多列更新的中间状态。
- **Region 内的 MVCC 使用 writePoint、readPoint 与 WriteEntry 队列。** `begin()` 分配 write number 并入队；`complete()` 标记完成，只推进队首连续已完成的前缀，不能越过尚未完成的先前 entry；`completeAndWait()` 等到 read point 达到自己的 write number。后开始、先执行完的写可能等待前面的写，不是直接把读点设成所有已完成写的最大序号。
- **read point 是内部可见性边界，不是用户 timestamp。** Cell 可以带显式过去／未来 timestamp；它影响版本选择和 TTL，但不代表提交时刻。WAL append 的 txid、Region MVCC write number、Cell timestamp 也不能互相替代，更不能跨 Region 比大小来构造全局事务序。
- **“单行 ACID”必须说明范围。** 原子性与隔离体现在特定行操作及读取已提交行状态；持久性依赖有效 Durability 和存储契约，数据库并不因此获得通用外键、跨行约束与分布式事务。官方语义页明确 HBase 不是通用 ACID-compliant 数据库，但提供特定保证。
- **跨行／跨表默认没有全有全无事务保证。** 即使两个 RowKey 落在同一个 Region，或一次 mini-batch 共用某个日志组织过程，也不能推出它们是对外承诺的原子事务。网络超时可能留下部分行已成功、部分失败或结果未知，需要应用选择补偿／幂等／外部事务机制。
- **Scan 不提供整表 snapshot isolation。** 返回的完整行应对应存在过的行状态，但不同的行可对应不同提交时刻，跨 Region 没有公共 read point；长扫描还可能看到部分随后提交的 mutation。默认 strong read 与 `Consistency.TIMELINE` 的 secondary Region replica read 不同，后者允许陈旧状态；跨集群复制也不能自动视为同步强一致。

```text
MVCC 示意：write number 5 尚未完成，6 已完成
complete(6) -> 6 标记完成，但 read point 不能越过 5
complete(5) -> 已完成前缀连续，read point 可推进到 6
（这是单 Region 内部可见性机制，不是跨 Region 的事务提交协议。）
```

**追问方向：** 为什么一个客户端指定更大的 Cell timestamp，不会让尚未完成的写绕过 MVCC？为什么“同 Region 内两行”仍不是默认事务？

**来源：** [MVCC 的队列与完成前缀][mvcc]、[HRegion 行操作][hregion]、[官方 ACID 语义][acid]、[HStore scanner read point][hstore]。

---

<a id="q10"></a>
## 10. 客户端如何通过 Registry 与 hbase:meta 定位 Region？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **先查客户端位置缓存，而不是每次都问 Master／ZooKeeper。** Connection 维护按表和 RowKey 区间组织的 Region location cache；命中有效位置后直接向目标 RegionServer 发 RPC。Connection 是有缓存与连接资源的对象，频繁创建会浪费 bootstrap、定位与建连成本。
- **无可用缓存时先取得 meta 的 bootstrap 信息。** 固定 2.6.7 的 ConnectionRegistryFactory 默认类为 ZKConnectionRegistry，通过配置 `hbase.client.registry.impl` 可改变；默认 Registry 从相关 znode 获取 cluster ID、Master／meta Region 位置信息。ZooKeeper 不保存全部用户 Region 的完整目录。
- **再查 `hbase:meta`，得到目标用户 Region。** meta 记录 RegionInfo、起止键、服务节点等；客户端根据表和 RowKey 找到覆盖该键的 Region，核验范围及 split/offline 等状态，再缓存并直连数据 RegionServer。同步 ConnectionImplementation 包含针对 meta 的反向 Scan 查边界实现，不是从头扫描整张 meta 表。
- **缓存失效是正常协议的一部分。** split、move、宕机可能造成 NotServingRegion、RegionMoved 等位置反馈；客户端按异常类型／服务器位置更新或清理缓存，在重试预算内重新定位。缓存既不是永远正确，也不意味着一次失败后无界重试就必定安全。
- **meta 本身也是需要服务和恢复的表。** meta Region 位置可变，meta replicas 与 hedged lookup 有单独行为；定位得到较旧位置时，用户 Region 的 RPC 仍需要验证并重新定位。已有缓存有时可让部分请求避开短暂的 bootstrap 故障，但新连接／失效位置仍可能暴露控制面依赖。
- **跨版本默认值必须单列。** 2.6.7 存在可选 RpcConnectionRegistry，可用 `hbase.client.bootstrap.servers` 提供 bootstrap 联系点；存在性不等于默认性。固定 3.0.1 的无 connection URI、仅 Configuration 创建路径默认改为 RpcConnectionRegistry，另有 URI scheme 选择路径。因此不能说所有版本客户端都必须直接读 ZooKeeper，也不能说 3.0.1 无条件只选 RPC。
- **RPC Registry 只改变 bootstrap 获取方式。** 它不让常规用户数据经 Master／bootstrap 节点中转，也不等于整套 HBase 协调系统不再需要 ZooKeeper。

**追问方向：** 客户端已有目标 Region 缓存，ZooKeeper 短暂失联是否一定导致当前 Get 失败？为什么不能由这个例子推出“ZooKeeper 故障永远不影响读写”？

**来源：** [2.6.7 RegistryFactory][registry2]、[ZKConnectionRegistry][zkregistry]、[ConnectionImplementation][connection]、[3.0.1 RegistryFactory][registry3]。

---

<a id="q11"></a>
## 11. WAL 的持久性由什么保证？两类副本有何区别？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **WAL 的作用是保存未完全落入 HFile 的可重放变更。** 同一 WAL 流可以容纳多个 Region 的 edit；文件滚动与按需拆分恢复不是“每个 Region 永远独占一个日志文件”。MultiWAL／region grouping 可提供多流并行，但会增加管理与恢复复杂度，不改变单行事务边界。
- **Durability 是明确的语义开关。** 普通用户表的 `SKIP_WAL` 不写该 mutation 的 WAL edit；`ASYNC_WAL` 追加但不等待本次 sync；`SYNC_WAL` 等待 `wal.sync(txid,false)`；`FSYNC_WAL` 使用 `wal.sync(txid,true)`。不能因为“调用了 WAL”就承诺相同的机器故障或断电保证。
- **USE_DEFAULT 要解析配置，而不是固定等于某个枚举。** mutation 可继承表的有效 Durability；表也采用默认时再取全局默认。2.6.7 的 `hbase.wal.hsync` 默认 false，此种默认解析对应 SYNC_WAL，设为 true 对应 FSYNC_WAL；显式 SYNC_WAL 并不会因此被强制升级。meta Region 的同步实现有单独分支，不能当普通用户表通用路径。
- **同步级别要下探到 writer／文件系统。** 固定标准 ProtobufLogWriter 在 sync 中先 flush 输出，再根据 forceSync 调用 HDFS 的 hflush 或 hsync。hflush 使已输出数据对新 reader 可见，但不等于设备介质 fsync；hsync 提供更强的同步到设备契约，仍受硬件缓存与文件系统实现限制。正常 RegionServer 崩溃可恢复与整个数据中心断电绝不丢数据不是同一句话。
- **异步 provider 不等于所有 mutation 都异步确认。** AsyncFSWAL／异步 writer 可以异步组织 I/O，调用方的 SYNC／FSYNC 仍等待相应完成；有效 DataNode pipeline 的 ACK 与 requested sync level 参与这个保证。不能把 Java `flush()`、网络发送完成、WAL sync 完成和 HFile 已落盘混为一谈。
- **HDFS 副本与 Region replica 解决不同问题。** 前者是同一个 WAL/HFile 的文件系统块冗余，副本数与 placement 可配置；后者是额外 Region 服务实例，可用于不同读取一致性／可用性机制。三份 HDFS 块不表示三个 RegionServer 同时主写，也不是客户端逐行执行三份 HBase 写入 quorum。
- **日志不是无限保留。** 当相关 Store 的 edit 已有安全持久化边界，日志可具备归档条件；某个未 Flush 的 Store 可能钉住旧 WAL，复制与清理策略也可能继续保留归档文件。WAL roll 不等于这些 edit 已 Flush，更不等于旧文件立刻可删。

| 普通用户 mutation | WAL 行为 | 主要边界 |
| --- | --- | --- |
| SKIP_WAL | 不写逐条 edit | 尚未持久化到 HFile 的数据不可依靠 WAL 恢复 |
| ASYNC_WAL | append，不等本次 sync | 未同步尾部可能在故障中丢失 |
| SYNC_WAL | 等 sync，标准 writer 走 hflush | 不等于介质强制 fsync／机房断电无损 |
| FSYNC_WAL | forceSync，标准 writer 走 hsync | 仍依赖底层存储和硬件契约 |
| USE_DEFAULT | 解析表与全局配置 | 必须看有效值，不能只看 API 未设置 |

**追问方向：** 三个 DataNode 都 ACK 了 hflush，为什么仍不能不加条件承诺全机房断电零丢失？切换 FSYNC_WAL 的收益与代价分别是什么？

**来源：** [HRegion 的 Durability 解析与 sync][hregion]、[WAL 接口][wal]、[ProtobufLogWriter][walwriter]、[AsyncFSWAL][asyncwal]、[SequenceIdAccounting][seqaccounting]、[Hadoop Syncable 契约][syncable]、[ACID 持久性脚注][acid]。

---

<a id="q12"></a>
## 12. MemStore 内存、Flush 与写入背压如何关联？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **内存控制同时存在 Store、Region 和 RegionServer 层次。** Store 保存一个列族的内存数据，Region 汇总相关资源，RegionServer 对多个 Region 的全局 MemStore 使用量执行限制。Cell payload、对象／索引开销和堆外分配不是同一个指标，不能把业务 Value 大小直接当作全部 Java heap 占用。
- **普通 MemStore snapshot 支持边刷边写。** 把当前 active 转成不可变 snapshot，重新建立 active 接收后续写；Flush 从 snapshot 有序写出 HFile。snapshot 对读仍有意义，只有文件提交并更新 Store 的 scanner 可见状态后才能安全清理；刷盘失败不能直接丢弃 snapshot 当作释放内存。
- **Flush 的触发不只有单 Region 到阈值。** 固定 `hbase.hregion.memstore.flush.size` 为 128 MiB；全局高／低水位、WAL 保留压力、周期／显式请求等也会触发或推动 Flush。FlushPolicy 可选择相关 Store，2.x 不能无条件套用“每次刷盘都把所有列族一起刷成一组同序号文件”的历史简化。
- **达到更高阈值要背压，而不是无限扩容内存。** 默认 Region block multiplier 为 4；全局 MemStore 有效默认高水位约占相应堆预算的 0.4，低水位比例为高水位的 0.95。达到阻塞条件时 MemStoreFlusher 会推动回收并使写线程等待，局部限制也可产生忙／资源不足反馈。实际数值受堆外模式、配置覆盖与运行状态影响。
- **Flush 释放内存同时制造 StoreFiles。** 如果文件生成速度长期高于 Compaction 消化速度，小文件与 scanner 增多；达到 StoreFile 数量相关限制后，Flush 调度和写入也受影响。这是 LSM 系统把空间／I/O 压力反馈给前台的机制，不能只提高内存阈值而忽略合并带宽。
- **调优需联合内存、磁盘与恢复成本。** 较大的 MemStore 可减少小 Flush 文件，但增加未刷数据、恢复工作量和大 Flush 突发；较小阈值加快回收，却可能增加文件数及重写。Region 太多、列族冷热不均、宽行和 WAL 日志钉住也会改变平衡。
- **MemStore 与 BlockCache 不是可随意互换的缓存。** 前者保存当前写状态，后者加速已有 HFile 的块读取；提高某一预算可能压缩另一预算或加重 GC。出现写延迟应同时看 Flush queue、blocked writes、StoreFile count、Compaction backlog、WAL sync latency 与堆／堆外占用。

**追问方向：** 某个冷列族很少写入，为何也可能影响 WAL 回收？如果每次仅 Flush 热列族，恢复时为什么必须保留 per-store sequenceId 边界？

**来源：** [DefaultMemStore snapshot][memstore]、[HRegion Flush 协调][hregion]、[HStore Flush 状态][hstore]、[MemStoreFlusher][flusher]、[MemorySizeUtil][heapmemory]、[默认阈值][defaults]。

---

<a id="q13"></a>
## 13. 多版本、TTL 与四类 Delete 如何决定可见性？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **版本按 Cell 而非整行组织。** row/family/qualifier 相同、timestamp 不同的 Put 可形成多个版本；列族 MAX_VERSIONS 与请求的版本上限影响返回／保留，默认列族最多保留 1 个版本。timestamp 可由用户指定，不是数据库的全局提交时间，也不保证客户端时钟单调。
- **Delete 是写入删除标记，不立即在所有历史文件中原地擦除。** 读取遇到墓碑后由 tracker 屏蔽其覆盖的 Put；删除旧文件内字节通常留给后续 Compaction。API 的 Delete 对象可展开为多个不同类型 Cell，不能把对象名与单版本 `KeyValue.Type.Delete` 混同。
- **四类核心墓碑的覆盖范围不同。** 同 timestamp 时相关 type 比较让删除标记先于需要屏蔽的 Put 被处理；family-level 标记还覆盖同一行列族下多个 qualifier。省略 timestamp 时 API／服务端会解析 latest 等语义，不能断言最终标记一律带 `Long.MAX_VALUE`。
- **TTL 首先影响逻辑可见性，物理空间回收可以滞后。** 列族 TTL 与 Cell timestamp／当前时间形成过期判断，版本计数、MIN_VERSIONS 与查询时间范围共同决定普通版本保留；Cell 自带 TTL tags 有额外分支，不能声称 MIN_VERSIONS 对所有 TTL 都能兜底保留。TTL 不等于后台在某个精确时刻逐行发送 Delete RPC。
- **KEEP_DELETED_CELLS 影响历史保留，不是关闭删除。** FALSE、TRUE、TTL 模式影响 Compaction 对标记／被删历史数据的保留；在相应保留配置和历史时间范围下可观察不同结果。普通当前 Get 不能据此一概忽略墓碑，RAW scan 也只是另一读取模式，不能恢复已被物理清除的记录。
- **旧默认 timestamp 语义与 NEW_VERSION_BEHAVIOR 必须区分。** 默认情况下先写 DeleteColumn(t=20)、后写 Put(t=10)，后者仍可能被覆盖，不能仅以 sequenceId 较大认定可见。启用新版本行为后，NewVersionBehaviorTracker 还结合内部 MVCC 区间跟踪删除／版本关系；这不是跨行事务，也不应在已有数据上未经评估就切换语义。
- **读过滤与 Compaction 过滤须保持安全一致。** 版本／过期数据在不同来源归并时判定；合并还考虑最小活动 read point，不能删除仍为旧 scanner 所需的状态。删除标记是否可从输出中省略，还取决于参与文件范围和保留策略，见第 5 题。

| Cell 类型 | 默认 timestamp 语义下的主要范围 |
| --- | --- |
| Delete | 当前 row/family/qualifier 的指定 timestamp 版本 |
| DeleteColumn | 当前 row/family/qualifier 中 timestamp ≤ 标记时间的版本 |
| DeleteFamily | 当前 row/family 内所有 qualifier 中 timestamp ≤ 标记时间的版本 |
| DeleteFamilyVersion | 当前 row/family 内各 qualifier 在指定 timestamp 的版本，不包含全部更早版本 |

```text
同一 row/family/qualifier：
Put(t=10), Put(t=20), DeleteColumn(t=15)
普通默认语义：t=10 被屏蔽，t=20 不因这个墓碑而被屏蔽。

Delete(t=20) 与 DeleteColumn(t=20) 不同：
前者针对 t=20 单版本；后者覆盖 t<=20 的相关版本。
（还需叠加 TTL、请求时间范围、MAX_VERSIONS 与 read point。）
```

**追问方向：** “未来 timestamp”会如何影响版本选择和 TTL？为何用户时间戳、MVCC 和墓碑作用范围必须分别解释？

**来源：** [CellComparatorImpl][comparator]、[ScanDeleteTracker][deletetracker]、[NormalUserScanQueryMatcher][usermatcher]、[NewVersionBehaviorTracker][newtracker]、[ColumnFamilyDescriptorBuilder][cfbuilder]、[Compaction matcher][compactionmatcher]。

---

<a id="q14"></a>
## 14. BlockCache、Bloom 与索引分别减少哪些读成本？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **索引负责定位，Bloom 负责排除候选，BlockCache 负责复用已读块。** 三者互补，不是相互替代。Bloom 返回“可能存在”不提供 offset；索引定位到块后若缓存命中可避免再次读 HDFS；没有磁盘 I/O 仍可能有多路归并、版本判断和过滤器 CPU 成本。
- **Bloom 的整文件预筛选有查询形状前提。** ROW 的 row 检查主要用于 Get／单行扫描，不能因 startRow 不存在就跳过普通范围 Scan。ROWCOL 可在单行单列或逐列 requestSeek 中排除不含相关键的候选，但必须兼顾 family 删除。多列或任意范围查询不能简单套用点查公式。
- **固定前缀 Bloom 也并非所有 prefix scan 都受益。** ROWPREFIX_FIXED_LENGTH 在 Get 时检查相应前缀；非 Get 路径还要求 startRow 与 stopRow 的公共前缀达到配置长度。常见“前缀 + 字节序上界”构造未必满足这个条件，不可仅看 API 名称宣称一定跳文件。
- **LruBlockCache 与 BucketCache 的角色不同。** LruBlockCache 通常位于 Java heap；BucketCache 可使用堆外或文件等存储。CombinedBlockCache 常把 index／Bloom 等重要元数据块留在较快的缓存层，把 data blocks 放到 BucketCache，但具体启用方式与分工看配置／工厂实现，不是所有集群都部署两级缓存。
- **避免大 Scan 污染缓存需要看具体开关。** Scan 的 cacheBlocks 可减少数据块进入缓存；这不等于所有索引／Bloom 元信息都不缓存，更不等于绕过整个缓存读取。扫描已有热点块、冷文件或宽列投影的行为不同，不能只凭“Scan 很大”决定统一策略。
- **缓存优化不能消除 LSM 的文件重叠。** StoreFiles 多时即使命中缓存，也可能保留较多 scanners、索引检查与版本比较；Compaction 整理布局，缓存利用局部性。缓存丢失／冷启动通常主要影响延迟，不应导致已持久化的表数据丢失；BucketCache 不是 WAL 的替代品。
- **指标必须区分分母。** 单个缓存 hit ratio、data/meta 命中、Bloom negative、实际 HDFS bytes、seek 次数与 p99 延迟不一一对应。提高 hit ratio 也可能只是更多低成本请求被计入，不能替代对真实 I/O 与尾延迟的观察。

**追问方向：** 一个不存在的 RowKey Get 和一个很宽的范围 Scan，分别最可能从 Bloom、块索引与缓存中的哪一项获益？为什么 ROWCOL 不能漏掉 DeleteFamily？

**来源：** [StoreFileReader 的 Bloom 条件][filereader]、[StoreFileScanner lazy seek][filescanner]、[HFileReaderImpl 块读取][hfilereader]、[BlockCacheFactory][cachefactory]、[CombinedBlockCache][combinedcache]、[LruBlockCache][lrucache]、[BucketCache][bucketcache]。

---

<a id="q15"></a>
## 15. 默认策略、Date-Tiered 与 Stripe 如何权衡 Compaction？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **先区分策略、执行器与引擎。** CompactionPolicy 选择文件／合并范围，Compactor 读取并写出结果，StoreEngine 将 policy、flusher、compactor 与文件管理组合。替换一个策略类并不保证所有配套 writer、文件管理与恢复流程仍可任意混搭。
- **固定 2.6.7 DefaultStoreEngine 的具体默认类是 ExploringCompactionPolicy。** 它继承 ratio-based 家族，可通过 `hbase.hstore.defaultengine.compactionpolicy.class` 替换；不能无版本地称“默认就是经典 Size-Tiered”或直接把具体类写成 RatioBasedCompactionPolicy。
- **Exploring 选择受约束的连续候选文件区间。** 考虑最小／最大合并文件数、文件大小、ratio、已有合并与阻塞风险；对达到最小合并大小的候选检查某个文件相对其他文件总量是否过大，再比较候选收益，通常优先更多文件、同数量时更小字节数，并有防止无法缓解阻塞的兜底。不是每次都任意拿最小的三个文件。
- **Size-Tiered 是理解取舍的思想，不是套用名称即得到行为。** 合并相近规模文件倾向于减少反复重写大文件，但可能保留多个重叠有序 runs，读与空间成本会上升；更强的范围／层级整理可降低某些查询的重叠，代价是更多数据搬运。不能把 RocksDB 的 levels、L0 或固定放大公式直接当作 HBase 默认实现。
- **Date-Tiered 按时间窗口组织输出。** 对时间局部性强、追加和过期清理占主导的负载，可把近期与历史数据的合并成本分离；DateTieredMultiFileWriter 按 Cell timestamp 和窗口边界选择 writer，Major 也可能跨窗口输出多个文件。用户时间戳、迟到数据、未来 timestamp 与跨窗口查询会改变效果，不等于按文件创建时间简单分组。
- **Stripe 按 RowKey 范围组织合并。** 它区分相关文件范围与 L0，完整覆盖某个范围时可以建立该范围的 major 回收条件；未覆盖相关 L0／文件时不能随意丢墓碑。范围整理有利于部分访问布局，但增加边界、文件管理与选择复杂度，不是所有工作负载都优于默认策略。
- **最终选择是持续吞吐与前台延迟的联合预算。** 输入字节、合并 fan-in、并发／吞吐控制、可用临时空间和 StoreFile 阻塞阈值共同决定收益；只把合并线程开大可能放大磁盘竞争。应根据写入生成速度、读范围重叠、过期比例与恢复／回收需求验证，而不是拿理论名称承诺性能倍数。

**追问方向：** 时间窗口策略遇到大量迟到写入为什么可能失去优势？为何一次 Date-Tiered Major 输出多个 HFile 不意味着 Major 失败？

**来源：** [DefaultStoreEngine][storeengine]、[ExploringCompactionPolicy][exploring]、[RatioBasedCompactionPolicy][ratio]、[DateTieredCompactionPolicy][datepolicy]、[DateTieredMultiFileWriter][datewriter]、[StripeCompactionPolicy][stripepolicy]。

---

<a id="q16"></a>
## 16. RegionServer 宕机后如何拆分 WAL、重放并接管 Region？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **故障恢复先是所有权与协调问题，再是文件读取问题。** ZooKeeper 注册／Session 状态、Master 的失效处理与 Region 状态共同驱动 ServerCrashProcedure；失效旧进程不等于已经物理停止。不能仅凭“Session 过期”证明所有旧写线程自动消失，还需 RegionServer abort、assignment 和有关文件写入隔离机制。
- **持久 Procedure 记录恢复进度。** HMaster 协调受影响 Region、必要的 meta 优先恢复、WAL splitting 和重新 assignment；失败或 Master 切换可根据持久状态重试，而不是把一次内存回调当成全部恢复协议。2.6.7 有 SplitWALProcedure 路径，旧 ZooKeeper split-log 队列不能无条件描述为所有 2.x 的唯一实现。
- **WAL lease 恢复与尾部处理建立可读日志边界。** 新恢复流程不能任意与旧 writer 同时追加同一日志；HDFS lease recovery 等文件系统机制参与隔离／结束旧写流。只有实际已形成可恢复记录的 edit 能被重放，未同步尾部与 SKIP_WAL 数据不存在凭空补回的保证。
- **WALSplitter 按 Region 组织恢复输出。** 同一服务器／WAL 流中包含多个 Region，拆分产生相应 recovered edits，并可根据已刷序号跳过不再需要的部分。日志中还含 Flush／Compaction 等元事件，不是每个 entry 都作为普通 Put 重新执行一遍。
- **打开 Region 时按 Store 的持久化边界重放。** HRegion 读取各 StoreFile 的 max sequenceId，构建每列族边界；对相关 edit 按有效 replay sequenceId 判断是否已覆盖，必要时恢复到 MemStore 并完成后续持久化／序号建立。列族可分别 Flush，因此不能拿整个 Region 最大序号过滤所有列族。
- **一个反例说明 per-store 边界的重要性。** Store A 已持久化到 seq=100，Store B 只到 seq=50；B 的 seq=60 edit 仍需恢复。若全局以 100 为界丢掉它，就会漏数据。Cell timestamp 不是这个去重／恢复序号，origLogSeqNum 等重放信息也有独立用途。
- **共享 HDFS 避免搬运完整 Region，但仍有恢复成本。** 新节点可直接打开现有 HFile，主要工作包含失效检测、WAL 恢复、assignment/open、文件校验与缓存预热；大量未刷日志、HDFS 缺副本／远程读取或控制面阻塞会拉长恢复时间。不能给出不带前提的“几秒接管”承诺。
- **客户端超时与日志重放不是 exactly-once 协议。** 正常写已成功但响应丢失时，重试可能遇到同一 Cell 的覆盖、新 timestamp 版本或 Increment/Append 的非幂等效果；nonce／重试预算有特定机制与边界。恢复配置中跳过错误也可能牺牲完整性，不应包装成无损优化。

**追问方向：** 为什么一个 Region 已经有 HFile，仍不能在新 RegionServer 上直接打开就立即宣布恢复完成？把旧 writer、未刷 edit、meta 位置和客户端重试分别解释。

**来源：** [ServerCrashProcedure][servercrash]、[SplitWALProcedure][splitwalproc]、[WALSplitter][walsplitter]、[HRegion recovered edits 重放][hregion]、[SequenceIdAccounting][seqaccounting]、[Region 文件状态][regionfs]。

---

<a id="q17"></a>
## 17. HBase 与 Cassandra 的架构和一致性哲学有何区别？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **对比口径是 HBase 2.6.7 与 Cassandra 5.0 官方文档。** 前者有 HMaster 控制面、按 RowKey 范围服务的 RegionServer 和常见共享 HDFS 持久层；后者的数据服务节点是 peer，接收请求的 coordinator 联系相应数据 replicas。没有专用 HMaster 不代表每次请求没有协调者。
- **定位方式与数据布局不同。** HBase 用连续 RowKey 区间、meta 目录与客户端缓存；Cassandra 以 partition key 映射 token range／副本策略，分区内用 clustering 顺序组织数据。Cassandra 的 token 全局顺序不是业务键范围顺序，HBase 的连续范围也不自动避免热点。
- **副本不是同一层。** HBase 的普通 HDFS 部署主要以文件系统块副本提供持久文件冗余，主 Region 正常单点协调写；Cassandra 的 replication factor 决定持有数据的 Cassandra 节点，常规读写由 coordinator 与这些 replicas 交互。不要把 HDFS 的 3 副本与 Cassandra RF=3 当成同一种行级写协议。
- **Cassandra consistency level 主要决定等待多少应答。** 写入会发送给有关 replicas，而非“CL=ONE 只写一个副本”；读取与写入按配置的应答要求完成。Gossip 传播成员／endpoint 状态与故障检测有关信息，seed 是 bootstrap 联系点，不是数据 Master。本题不声称 Cassandra 5.0 的全部拓扑／内部元数据协议都只由 Gossip 完成。
- **可调一致性不是只能最终一致。** 对同一副本集合，`R + W > RF` 给出读写集合交集；RF=3、读写均 QUORUM 时各需 2 个应答。但集合交集本身不能证明并发更新下任意普通操作具有线性一致性，更不能证明跨分区事务；时间戳冲突处理、并发与故障场景仍重要。LOCAL_QUORUM 的范围还按数据中心限定。
- **更强条件更新走额外协议。** Cassandra LWT 用 Paxos 提供 CAS／条件更新的线性一致语义，并有 SERIAL／LOCAL_SERIAL 相关边界，代价是更多协调轮次。HBase 的同行 CheckAndMutate 由单主、行锁和 MVCC 等协调；两者都不能直接推广为任意跨行／跨分区 ACID。
- **两者都使用 LSM 风格存储，但分布式取舍不同。** 不能只因都有 WAL／内存结构／不可变文件／Compaction，就认为客户端定位、写入冲突、复制恢复和可用性边界一致。也不能把“HBase 强一致”推广到 timeline replica read、全表 Scan 快照或默认异步跨集群复制。

| 维度 | HBase 主口径 | Cassandra 5.0 口径 |
| --- | --- | --- |
| 控制／数据服务 | Master 控制面 + RegionServer 数据面 | peer 数据节点 + 每请求 coordinator |
| 分区 | RowKey 连续区间 | partition key 的 token／replication strategy |
| 常规写入协调 | 当前主 Region 的所有者 | coordinator 联系数据 replicas |
| 文件冗余 | 通常由 HDFS 块副本承担 | 多个 Cassandra 数据 replicas |
| 更强条件更新 | 单行 CheckAndMutate 等 | LWT／Paxos |
| 范围访问 | 有序 RowKey 范围 Scan | 受 partition/clustering 设计约束 |

**追问方向：** 为什么“读写都 QUORUM”与“使用 LWT”不是同一个承诺？为什么“有 Master／无 Master”不能独自决定系统可用性？

**来源：** [HBase Region 架构][regions]、[HBase ACID 边界][acid]、[Cassandra 5.0 Dynamo／复制与一致性][cassdynamo]、[Cassandra 5.0 guarantees][cassguarantees]。

---

<a id="q18"></a>
## 18. HBase 宽列模型与关系型数据库的适用边界是什么？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **宽列模型不是分析型列存的同义词。** HBase 以 RowKey 定位行，以 Column Family 划分 Store，qualifier 可稀疏／动态出现，Value 通常由应用编码为字节；数据文件内部仍按 Cell Key 有序组织。它不是把所有行的一个属性连续压成一个用于向量化聚合的 SQL 列文件。
- **Schema 约束有不同层次。** Column Family 需要预定义并配置 TTL、版本、压缩等；qualifier 不必逐一预建，但缺少关系型数据库那种默认类型、外键和任意跨行约束系统。不能把“qualifier 动态”简化成完全无 schema，也不能把单行原子性当成关系完整性检查。
- **列族就是物理成本边界。** 增加列族会增加 Store、MemStore、文件与 Compaction 管理成本；冷热、TTL 和访问模式不同的数据分开有理由，但不是每个业务字段建一个列族。大量短 Value 的键、timestamp、type 与 tags 开销也可能很显著，数据块编码与压缩只能缓解其中部分成本。
- **原生主要访问路径是 RowKey／范围／列投影。** HBase 不默认提供关系型优化器、任意 Join 和自动维护的通用二级索引；filter 通常不意味着已经避免扫描全部候选数据。把任意属性搜索写成 server-side filter，不能得到 B+ 树二级索引同等级别的定位成本。
- **适用性取决于访问路径和事务边界。** 大规模可分片键值／宽行数据、写密集摄入、有序范围访问、按行原子变更可考虑 HBase；复杂关联、任意条件索引查询、强跨行约束与事务需求通常更适合具备对应能力的关系型系统。规模大不是唯一理由，低延迟也不是无条件承诺。
- **关系型模型与 B+ 树不是逻辑等号。** InnoDB 等常见引擎以 B-tree 索引页组织数据，但关系型数据库可以采用不同存储引擎；LSM 也能承载关系型接口。比较时应分开数据模型／查询能力、事务协议和物理存储结构，不用“NoSQL 一定快、SQL 一定慢”替代分析。
- **HBase 的容量优势需要运营成本支撑。** Region 数、热点、列族数、WAL／Flush／Compaction、缓存与 HDFS 冗余共同影响成本；共享存储和水平扩展不自动使每种查询都线性提速。原生系统边界应说清，不靠引入 Phoenix 来绕开本题。

**追问方向：** 如何区分“稀疏宽列存储”与“分析型列式存储”？一个非 RowKey 属性 filter 为什么可能仍然是昂贵 Scan？

**来源：** [Region／Store 模型][regions]、[ColumnFamilyDescriptorBuilder][cfbuilder]、[StoreScanner 过滤路径][storescanner]、[HBase ACID 边界][acid]、[InnoDB 索引物理结构对比][innodbstructure]。

---

<a id="q19"></a>
## 19. Bulk Load 为什么能绕过普通 Put？还有哪些约束？

**预估流行度：⭐⭐⭐⭐**

**标准答案（要点）：**

- **先在导入侧生成符合 HBase 格式与 Cell Key 顺序的 HFile。** 文件按目标列族组织，常配合 Region 边界分区；排序、编码、压缩与 file metadata 都有格式要求。把任意二进制文件复制到表目录不是合法 Bulk Load。
- **工具按当前 Region 范围重新分组。** 固定 2.6.7 的 BulkLoadHFiles 工具链维护待加载文件项，检查 first/last row 与 Region start/end keys；文件跨范围时可拆成适合目标 Region 的新 HFile。导入期间 split／move 会使旧分组过期，需要重新定位、拆分与重试。
- **RegionServer 经 RPC／安全 staging 验证并安装 StoreFiles。** HRegion 核验列族、文件范围与有关资源，准备文件并加入目标 Store 的正常读集合，建立相应文件与序号状态；权限、路径、文件系统移动／复制和文件数量仍有成本。
- **收益来自不逐 Cell 执行 Put、WAL edit 与 MemStore 更新。** 排序文件直接成为 LSM 的磁盘有序 runs，可减少逐条写路径的日志／内存开销。但数据文件本身仍要生成并写入 HDFS，过多小 HFile 仍会造成读放大和后续 Compaction。
- **绕过逐条 WAL 不等于完全零 WAL。** 固定 HRegion 加载文件后构建 BulkLoadDescriptor，并调用 `WALUtil.writeBulkLoadMarkerAndSync` 记录加载事件；部分文件已经安装、相关日志事件失败时存在 abort RegionServer 的保护分支。不能把“没逐行写日志”推导成“加载无恢复状态”。
- **不承诺全表多 Region 的原子事务。** 加载按 Region 分组，部分成功／边界变化／失败重试需要按工具与服务协议处理；不能让外部脚本无条件重复整个输入并声称 exactly-once。已有数据与文件 Key／版本的重叠也要按正常读取语义解释。
- **跨集群复制是有条件支持，不是必然或永远不支持。** 2.6.7 的导入事件与工具含 replicate／clusterIds 相关信息，可请求／禁用相应复制意图；环境还需 peer、列族 scope、bulk-load replication 配置与源文件可访问等条件。工具参数存在不能证明任意集群自动完成复制。

**追问方向：** Bulk Load 避免了 MemStore，为什么导入后仍可能读慢或触发 Compaction 压力？为什么 WAL 中的 bulk-load marker 和逐条 Put edit 不是同一种数据恢复内容？

**来源：** [BulkLoadHFiles API][bulkapi]、[LoadIncrementalHFiles 分组／拆分][bulktool]、[HRegion bulkLoadHFiles][hregion]、[WALUtil 加载事件][walutil]。

---

<a id="q20"></a>
## 20. In-Memory Compaction 如何把 LSM 思想用于 MemStore？

**预估流行度：⭐⭐⭐**

**标准答案（要点）：**

- **版本与默认值先说明。** In-Memory Compaction（Accordion）从 HBase 2.0 引入；固定 2.6.7 普通默认配置不启用这种内存段合并方案，HStore 根据列族／相关配置选择 NONE、BASIC、EAGER 或 ADAPTIVE 路径。不能把“2.0 有这个功能”写成“2.x 所有写入默认去重”。
- **在内存里再应用一次多段有序数据组织。** CompactingMemStore 有 active MutableSegment 与 immutable segment pipeline；内存 flush 将 active 推入 pipeline 并重建 active，新写继续进行。flatten／merge／compact 对 pipeline 的视图与版本进行协调，不是直接阻塞所有写后重建整个表。
- **BASIC 主要优化结构，EAGER 才走更强的数据过滤。** BASIC 可 flatten 单段索引或合并段索引，减少结构开销；不能据此保证清理重复版本。EAGER 通过 MemStoreCompactor／scanner 做数据 compaction，可能去除无用版本／过期或被删 Cell，仍受 query matcher 与 read point 的安全语义约束。
- **ADAPTIVE 是反馈式选择，不是无代价最优算法。** 根据估计 uniques fraction 与概率决定是否做数据 compact，或仅 merge／flatten，并按收益更新选择；CPU、内存结构与写入 churn 共同影响效果。全部是独特新 Key 时，额外扫描可能没有足够去重收益。
- **内存合并不是内存 Major Compaction。** MemStoreCompactor 的扫描使用 retain-deletes 类型并考虑 Store 的最小读点；不能宣称 EAGER 把所有墓碑清空。普通磁盘 Compaction、内存 flush 与最终写 HFile 的 Flush 是不同阶段。
- **WAL 仍然参与持久性与安全回收。** pipeline 的最小未刷 sequenceId 会更新 WAL 的 Store 边界；即使内存中的旧版本已减少，进程宕机仍会失去这部分易失状态，恢复依赖有效 WAL。In-Memory Compaction 不是 SKIP_WAL 的补救机制。
- **收益是可能减少结构／冗余与后续磁盘压力，不是固定倍数。** 高频覆盖／多版本 churn 可减少实际 Flush 输出及 Compaction 压力；代价是前后台 CPU 与内存扫描。选择时需比较 heap／off-heap、Flush bytes、WAL retention、Compaction bytes 和延迟，本文没有运行收益基准。

| 策略 | 主要机制 | 不应推导的结论 |
| --- | --- | --- |
| NONE | 普通 MemStore 路径 | 不是没有任何内存排序 |
| BASIC | flatten／merge 索引和段结构 | 不保证做版本／TTL 去重 |
| EAGER | 扫描并进行数据 compaction | 不是无条件丢所有墓碑 |
| ADAPTIVE | 根据估计收益选择动作 | 不是所有负载自动最优 |

HBase Shell 列族配置示意，不代表已测得适合实际负载：

```ruby
create 'imc_t', {NAME => 'f', IN_MEMORY_COMPACTION => 'EAGER'}
```

**追问方向：** 为什么 BASIC 可能减少内存，却未减少有效 Cell 数？EAGER 扫描的 read point 为什么仍是必要输入？

**来源：** [官方 In-Memory Compaction 概览][imcdoc]、[HStore 选择 MemStore][hstore]、[CompactingMemStore][compactingmemstore]、[BASIC strategy][basicstrategy]、[EAGER strategy][eagerstrategy]、[ADAPTIVE strategy][adaptivestrategy]、[MemStoreCompactor][memstorecompactor]。

---

<a id="q21"></a>
## 21. Snapshot、Reference 与 HFileLink 为什么影响空间回收？

**预估流行度：⭐⭐⭐**

**标准答案（要点）：**

- **不可变 HFile 允许低成本共享历史文件。** Snapshot manifest 记录表描述、Region／列族与 StoreFile 身份，复用已存在文件；并不在同集群创建时全量复制表。不同 snapshot 类型／Flush 行为决定是否把当前内存状态持久化纳入，不能从“引用文件”推导成零 I/O、瞬时操作或全表 ACID 快照事务。
- **Compaction 退出活动集合，不等于文件立即可删。** 新 HFile 成功替换旧文件后，旧文件可归档；SnapshotHFileCleaner 检查仍被 manifest 引用的文件并保留。TTL 逻辑过期、Delete 生效、Major 完成都不直接证明快照引用消失。
- **Reference 表达父文件的半区间。** 它保存 split key 与 top/bottom Range，HalfStoreFileReader 限制原文件的 seek/scan 范围，帮助 daughter Region 延后物化完整文件。Reference 不是缓存，也不是可在线更新的子文件副本。
- **HFileLink 表达文件身份／位置共享。** 常用于 clone／restore 后引用原始 HFile，reader 可在 origin、archive 等候选位置解析；原文件归档不必破坏链接。HFileLink 不是 POSIX 硬链接，也不同于 top/bottom Reference，两种机制可以组合出现。
- **back-reference 与 cleaner 防止删除仍被 clone 依赖的目标。** 删除归档 link 小文件与删除目标 HFile 是不同判断；检查 snapshot／forward-link／back-reference 失败时必须保守处理。不要手工删除 archive 来“修好空间未回收”。
- **最终空间释放要经过多项条件。** 活动 Store 不再需要 → 归档 → snapshot／clone／split 等相关依赖解除 → cleaner 保留策略允许 → 文件系统删除与空间归还。删一个 Snapshot 仅解除一类引用，其他快照、克隆表、Reference 与清理周期仍可保留文件。
- **同集群 Snapshot 不是独立故障域备份。** 它与原数据共享持久文件和存储系统；导出到独立位置是另一操作，可能实际复制数据。创建大量快照虽然初始复制成本低，却可能长期保留 Compaction 产生的旧 HFile，放大容量成本。

**追问方向：** clone 表仍在使用某个 HFile，原表 Major 后删除旧文件会发生什么风险？为何“归档文件总量”与“当前表 live 数据量”不能直接相减作为泄漏指标？

**来源：** [SnapshotManifest][snapshotmanifest]、[SnapshotHFileCleaner][snapshotcleaner]、[Reference][reference]、[HalfStoreFileReader][halfreader]、[HFileLink][hfilelink]、[HFileLinkCleaner][linkcleaner]。

---

<a id="q22"></a>
## 22. MOB 为什么分离较大 Value？如何改变读写与清理路径？

**预估流行度：⭐⭐⭐**

**标准答案（要点）：**

- **先限定 Apache 版本证据。** 当前官方 MOB 正文称 HBase 2 增加该特殊处理，初始 GA 项目 HBASE-11339 的 Fix Version 指向 2.0.0。本文采用这个 Apache GA 口径；“Apache 1.1.0 首次加入”的说法没有得到本轮官方资料支持，不能把厂商发行版／回移植与上游 GA 混同。无结果或某个旧源码路径 404，也不足以证明所有早期原型均不存在。
- **MOB 是 Value 分离，而非另一个客户端数据库。** 针对较大 Cell，把大 Value 写到专门 MOB HFile，在普通 StoreFile 中保留带原 Key、长度／文件名信息及 reference tags 的小引用 Cell。这样常规文件整理有机会只重写引用，而非反复搬运整个大 Value；建议对象尺度不是严格的全部合法范围。
- **按 Column Family 显式启用，且需有关 HFile v3／tags 能力。** 固定默认 IS_MOB=false、MOB_THRESHOLD=102400 bytes（100 KiB）；分流条件是 Value 长度大于阈值，不是所有大对象天然自动走 MOB，也不是等于阈值必然分流。阈值应考虑读取局部性、引用开销与重写成本。
- **普通 Put 仍经过 WAL 与 MemStore。** Value 分离主要发生在后续 Flush／Compaction 等文件生成阶段，不能宣称大 Value 从写入口就不进日志／内存。故而 WAL bandwidth、内存压力和行／Cell 大小限制仍需评估；大对象写放大只是减少部分，不是消失。
- **普通读透明地解析引用。** Store 读到引用 Cell 后，由 HMobStore resolve 目标 MOB 文件并返回原 Value；文件缓存与已打开 reader 可减少实际 I/O。“二跳”是逻辑访问路径，不等于客户端固定发送两个网络 RPC，也不等于所有读取都能靠普通数据块缓存完成。
- **MOB 合并与清理有独立安全机制。** 2.6.7 的 DefaultMobStoreCompactor 根据 all-files／用户请求和 I/O 优化等分支决定是否重写有关 MOB payload；不是每次自动 Major 都重写全部 MOB 文件。重写时更新引用，普通 HFile metadata 记录所引用的 MOB 文件集合。
- **清理不能只按大文件年龄删除。** Master 侧 MobFileCleanerChore 协调 expired／obsolete 清理，MobFileCleanupUtil 收集相关 StoreFile 的引用集合，并结合安全年龄等条件归档无引用文件；不完整的引用扫描须重试／保守处理。归档也不等于即时释放全部空间，丢失 MOB 文件不能默认静默返回空值当作正常成功。
- **历史实现与本版机制不可混用。** 官方升级说明区分早期日期分区式 MOB Compaction／专用 `_del` 文件与后来分布式维护、file-level references 的方案；2.6.7 依据固定 Compactor／Cleaner 实现说明。schema 里仍有旧 policy 常量，不足以证明本版正常维护必须使用旧 `_del` 流程；升级遗留文件与缺失引用 metadata 要按专门指南处理。

```ruby
create 'mob_t', {NAME => 'f', IS_MOB => true, MOB_THRESHOLD => 102400}
```

上述只是 Shell schema 示例，未执行创建／读写。MOB 是同一 HBase 存储体系中的文件与引用机制，不是把 blob 变成外部 URL，也不是数据加密、权限隔离或异地备份机制。

**追问方向：** 如果新 MOB 文件已经写出、引用它的普通 HFile 尚未完成发布，为什么 cleaner 必须有安全年龄／完整引用检查？MOB 为什么降低部分 Compaction 写放大，却可能增加缺缓存读的成本？

**来源：** [官方 MOB 架构／升级说明][mobdoc]、[Apache 初始 GA 项目][mobjira]、[列族默认值][cfbuilder]、[HMobStore][mobstore]、[MobUtils 引用 Cell][mobutils]、[DefaultMobStoreCompactor][mobcompactor]、[MobFileCleanupUtil][mobcleanup]、[MobFileCleanerChore][mobchore]。

---

## 版本与常见误区速查

| 主题 | 本文口径 | 不应直接套用的结论 |
| --- | --- | --- |
| 主实现版本 | HBase 2.6.7 固定 tag | 滚动 3.x／4.x 文档的所有默认值都属于 2.x |
| Put 时序 | 普通 mini-batch 中 WAL append／按 Durability sync 后写 MemStore，再发布 MVCC | 不区分版本、Durability 或异常分支的统一时序 |
| In-Memory Compaction | 2.0 引入；2.6.7 普通默认 NONE，BASIC 与 EAGER 动作不同 | 2.x 默认清全部重复 Cell／墓碑，或能替代 WAL |
| MOB 加入 | Apache 官方初始 GA 证据指向 2.0.0 | 把未证实的 1.1.0 或厂商回移植当上游事实 |
| MOB 维护 | 2.6.7 按固定分布式 Compactor／文件引用 Cleaner 说明 | 看到旧常量就宣布默认必须用日期 policy／`_del` |
| Client Registry | 2.6.7 配置默认 ZK；3.0.1 无 URI 配置创建路径默认 RPC，另有 URI 路径 | 所有版本客户端直接依赖 ZK，或 3.x 整个集群不再需要 ZK |
| HFile | 本版默认新写 v3，读实现支持有关格式；索引随不可变文件生成 | 所有 Cell 必有非空 tags；索引是支持原地更新的 B+ 树 |
| Compaction 粒度 | Store＝一个 Region 的一个 Column Family | 整个 Region 的所有列族混成一个文件 |
| Minor 清理 | 可滤过期／冗余版本；2.6.7 可滤冗余墓碑，但不能一般性丢必要标记 | Minor 从不清任何墓碑，Major 必定清一切历史 |
| 默认策略／触发 | Exploring；时间型 Major 默认 7 天／0.50 jitter | 默认通用 leveled LSM；关闭 timer 就禁掉所有 Major |
| Region split | 默认 Stepping，Store 大小／有效切点等条件共同参与 | 总大小到某数必分裂、自动流量均分、零停顿 |
| Hadoop／ZK | 支持矩阵、POM 构建版本与实际部署值分开核对 | 构建 ZK 3.8.6 就代表最小要求，或历史 3.4.x 下限等于安全认证 |
| 一致性 | 主 Region 行操作有特定原子／可见性保证，Durability 与 timeline 读另论 | 单主等于通用跨行 ACID，或 Scan 是全局事务快照 |

## 面试官评分建议

- **基本合格：** 能串起 Client 定位、主 Region 写入、WAL／MemStore／Flush／HFile 与读合并；说清 Store 粒度、墓碑、单行与跨行边界。
- **有底层理解：** 能分开 append／sync／ACK、timestamp／sequenceId、Bloom／块索引／缓存、Minor／all-files 的安全范围；能够构造旧 Put 复活、per-store 恢复遗漏、单调 RowKey 热点等反例。
- **有工程判断：** 不拿历史默认值或理论公式承诺性能；会讨论 I/O 预算、读点、临时空间、引用保留、未知结果重试与故障域。知道“有该特性”与“默认启用”、“归档”与“空间释放”是不同事实。
- 不以背配置数字或类名代替推理；候选人只答“WAL 防丢、Bloom 加速、Major 删墓碑”，还不足以证明理解机制。

## 核对与验证范围

- **结构检查：** 22 题连续编号、9／10／3 的星级分布及整体降序、22 个目录锚点、逐题答案／追问／来源、84 个引用定义、代码围栏和空白检查通过；引用无缺失、重复或未使用定义。
- **示例检查：** 1 个 Python 片段通过 AST 解析，RowKey 纯函数完成 20 个确定性／范围／非法参数局部检查；3 个 Shell 片段通过 Ruby Ripper 语法检查，未在 HBase Shell 执行。Bloom 理论参数数值与 3 个 timestamp 删除范围示意的局部判断也已检查，不是 Bloom 实现或 HBase 删除行为实验。
- **链接检查：** 84 个引用目标经 HTTP HEAD 检查可达，部分官方入口发生正常重定向。此项不验证每个页面片段或产品行为；自动请求被拒绝的 MySQL 文档入口已换为 Oracle 官方同页，并重新读取正文核对。
- **工作区检查：** 写入前清单中的 588 个既有文件内容 SHA-256 均未改变，Git 状态只额外新增本文；分支与 HEAD 未变，`git diff --check` 通过。文档保持未提交。

- 本文没有部署 HBase、HDFS、ZooKeeper 或 Cassandra，也没有执行真实 Put/Get、Shell 建表、Bulk Load、Region split／move、WAL 恢复、MOB 清理或 Snapshot／Clone 实验。
- 没有运行并发事务、断电、磁盘／网络故障、Session 失效隔离、跨版本升级、权限绕过、容量或性能基准。时序／集合反例与纯函数检查不是协议正确性证明，也不提供吞吐倍数或恢复时延实测结论。
- HTTP 可达性不等于正文／片段正确，更不等于产品行为验证；引用证据优先使用实际核对过的官方正文与固定源码。未知或缺乏直接证据的历史说法已限定，不以搜索摘要或 404 推论补齐。

## 参考资料

> Java/XML 源码链接均固定到 `rel/2.6.7`，仅 3.x Registry 比较另固定 `rel/3.0.1`；Apache 文档页面是滚动入口。Cassandra 对比固定 5.0 文档，Hadoop Syncable 使用 3.3.6 API 契约作语义说明，不声称运行了这个组合。

[release]: https://hbase.apache.org/downloads.html
[docs]: https://hbase.apache.org/docs/
[pom]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/pom.xml
[prereq]: https://hbase.apache.org/docs/configuration/basic-prerequisites
[acid]: https://hbase.apache.org/acid-semantics.html
[regions]: https://hbase.apache.org/docs/architecture/regions
[sizing]: https://hbase.apache.org/docs/regionserver-sizing
[hregion]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/HRegion.java
[hstore]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/HStore.java
[mvcc]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/MultiVersionConcurrencyControl.java
[memstore]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/DefaultMemStore.java
[cellset]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/CellSet.java
[flusher]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/MemStoreFlusher.java
[heapmemory]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/util/MemorySizeUtil.java
[defaults]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-common/src/main/resources/hbase-default.xml
[wal]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/wal/WAL.java
[walwriter]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/wal/ProtobufLogWriter.java
[asyncwal]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/wal/AsyncFSWAL.java
[seqaccounting]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/wal/SequenceIdAccounting.java
[syncable]: https://hadoop.apache.org/docs/r3.3.6/api/org/apache/hadoop/fs/Syncable.html
[comparator]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-common/src/main/java/org/apache/hadoop/hbase/CellComparatorImpl.java
[storescanner]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/StoreScanner.java
[filescanner]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/StoreFileScanner.java
[usermatcher]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/querymatcher/NormalUserScanQueryMatcher.java
[deletetracker]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/querymatcher/ScanDeleteTracker.java
[newtracker]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/querymatcher/NewVersionBehaviorTracker.java
[cfbuilder]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-client/src/main/java/org/apache/hadoop/hbase/client/ColumnFamilyDescriptorBuilder.java
[compactor]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/compactions/Compactor.java
[compactionmatcher]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/querymatcher/CompactionScanQueryMatcher.java
[minormatcher]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/querymatcher/MinorCompactionScanQueryMatcher.java
[majormatcher]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/querymatcher/MajorCompactionScanQueryMatcher.java
[storeengine]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/DefaultStoreEngine.java
[exploring]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/compactions/ExploringCompactionPolicy.java
[ratio]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/compactions/RatioBasedCompactionPolicy.java
[datepolicy]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/compactions/DateTieredCompactionPolicy.java
[datewriter]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/DateTieredMultiFileWriter.java
[stripepolicy]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/compactions/StripeCompactionPolicy.java
[hfileformat]: https://hbase.apache.org/docs/hfile-format
[hfileindex]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/hfile/HFileBlockIndex.java
[hfilereader]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/hfile/HFileReaderImpl.java
[filereader]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/StoreFileReader.java
[bloomfactory]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/util/BloomFilterFactory.java
[bloomutil]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/util/BloomFilterUtil.java
[cachefactory]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/hfile/BlockCacheFactory.java
[combinedcache]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/hfile/CombinedBlockCache.java
[lrucache]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/hfile/LruBlockCache.java
[bucketcache]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/hfile/bucket/BucketCache.java
[registry2]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-client/src/main/java/org/apache/hadoop/hbase/client/ConnectionRegistryFactory.java
[registry3]: https://raw.githubusercontent.com/apache/hbase/rel/3.0.1/hbase-client/src/main/java/org/apache/hadoop/hbase/client/ConnectionRegistryFactory.java
[zkregistry]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-client/src/main/java/org/apache/hadoop/hbase/client/ZKConnectionRegistry.java
[connection]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-client/src/main/java/org/apache/hadoop/hbase/client/ConnectionImplementation.java
[splitproc]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/master/assignment/SplitTableRegionProcedure.java
[splitpolicy]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/RegionSplitPolicy.java
[stepping]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/SteppingSplitPolicy.java
[regionfs]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/HRegionFileSystem.java
[balancer]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/master/balancer/StochasticLoadBalancer.java
[servercrash]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/master/procedure/ServerCrashProcedure.java
[splitwalproc]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/master/procedure/SplitWALProcedure.java
[walsplitter]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/wal/WALSplitter.java
[cassdynamo]: https://cassandra.apache.org/doc/5.0/cassandra/architecture/dynamo.html
[cassguarantees]: https://cassandra.apache.org/doc/5.0/cassandra/architecture/guarantees.html
[innodbstructure]: https://docs.oracle.com/cd/E17952_01/mysql-8.0-en/innodb-physical-structure.html
[bulkapi]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/tool/BulkLoadHFiles.java
[bulktool]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/tool/LoadIncrementalHFiles.java
[walutil]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/wal/WALUtil.java
[imcdoc]: https://hbase.apache.org/docs/inmemory-compaction
[compactingmemstore]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/CompactingMemStore.java
[basicstrategy]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/BasicMemStoreCompactionStrategy.java
[eagerstrategy]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/EagerMemStoreCompactionStrategy.java
[adaptivestrategy]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/AdaptiveMemStoreCompactionStrategy.java
[memstorecompactor]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/MemStoreCompactor.java
[snapshotmanifest]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/snapshot/SnapshotManifest.java
[snapshotcleaner]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/master/snapshot/SnapshotHFileCleaner.java
[reference]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/Reference.java
[halfreader]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/HalfStoreFileReader.java
[hfilelink]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/io/HFileLink.java
[linkcleaner]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/master/cleaner/HFileLinkCleaner.java
[mobdoc]: https://hbase.apache.org/docs/architecture/hbase-mob
[mobjira]: https://issues.apache.org/jira/browse/HBASE-11339
[mobstore]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/regionserver/HMobStore.java
[mobutils]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/mob/MobUtils.java
[mobcompactor]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/mob/DefaultMobStoreCompactor.java
[mobcleanup]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/mob/MobFileCleanupUtil.java
[mobchore]: https://raw.githubusercontent.com/apache/hbase/rel/2.6.7/hbase-server/src/main/java/org/apache/hadoop/hbase/mob/MobFileCleanerChore.java
