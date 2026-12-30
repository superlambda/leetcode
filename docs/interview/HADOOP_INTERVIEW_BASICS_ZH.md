# Hadoop 基础与底层原理面试：24 道 Principal / Staff 级问题

> 面向大数据后端、分布式存储与计算平台的 Principal / Staff 工程师。这里的“基础”是 HDFS、YARN 与 MapReduce 的协议、状态机和故障边界，不是架构图识记。合格回答应能沿着 **数据结构 → 正常路径 → 故障恢复 → 语义边界 → 技术取舍** 展开，不绑定业务项目，不扩展 Hive/HBase 等上层生态。

## 版本与核对口径

- **主要依据：Apache Hadoop 3.4.3；源码固定到 `rel/release-3.4.3`。** 官方指南使用 `/docs/r3.4.3/`，源码不指向持续变化的 `trunk`。发布信息见[官方发布页][release-343]。
- HDFS 未特别注明时指 **普通副本文件、默认副本放置策略**；EC 文件另有读写实现和操作限制，不能套用普通文件的 `hflush`/`hsync` 语义。
- MapReduce 指 **MRv2：由 MRAppMaster 在 YARN 上调度 TaskAttempt**。JobTracker/TaskTracker 属于历史 MRv1，不是本文当前架构。
- 本文所说“默认值”均指 **Apache 3.4.3 上游默认**，不是任意商业发行版、历史版本或生产集群的有效配置。实际值还受 `*-site.xml`、作业配置、队列配置与插件覆盖影响。
- 星级与同星级内顺序是面试经验上的**预估高频程度**，不是统计调查。偏存储基础设施的岗位会提高 EC、Federation、Snapshot 的权重。
- 标准答案按要点压缩，但不能只背结论；源码入口用于进一步追踪方法、状态转移和配置分支。**静态核对不等于已完成集群故障注入或性能验证**，验证范围见文末。

### 必须分开的版本事实

| 版本 / 范围 | 正确口径 |
|---|---|
| 0.23 系列 | Federation 在这一时期已存在；0.23.0 发布说明已列出 ViewFs 客户端挂载表。不是 Hadoop 3 才出现。历史依据分别见[0.23.11 Federation][federation-old]与[0.23.0 发布说明中的 HADOOP-7257][release-023]。 |
| Hadoop 2.x | HA/QJM 与 MRv2/YARN 在 2.x 已有；[2.10.2 QJM 指南][ha-210]可作历史锚点。非 HA 的 SecondaryNameNode 做 Checkpoint，**不是自动接管的 Standby**；启用 HA 后由 Standby 做 Checkpoint。 |
| Hadoop 3.0 正式版 | [3.0.0 概览][release-300]列出 HDFS EC 与超过两个 NameNode 的 HA 支持；同一个 namespace 仍只有一个 Active，多 Standby 不等于多 Active。 |
| 调度器默认值 | 已核对的 [2.10.2][yarn-default-210] 与 [3.4.3][yarn-default] `yarn-default.xml` 均使用 CapacityScheduler。不能编造统一的“上游默认 Fair → Capacity”切换；发行商选择另论。 |
| Hadoop 3.4.3 EC | `DFSStripedOutputStream.hflush()` / `hsync()` 是 no-op；普通 append/truncate 与复制文件不同，append 有 `NEW_BLOCK` 例外。详细边界见第 14 题。 |
| Hadoop 3.4.3 MR | `FileOutputCommitter` 源码默认算法为 v2；不能无条件沿用旧教材的 v1 默认。HTTP Shuffle 请求处理在 `ShuffleChannelHandler`，不能照搬旧内部类位置。 |
| Linux 隔离 | 本文固定源码的经典 CPU/内存 cgroups handler 使用 v1 接口。不能把后续版本或厂商的 cgroups v2 支持倒灌到 3.4.3；纯 unified v2 环境必须另核对。 |
| Amazon S3 对比 | 采用 AWS 现行官方一致性说明，不能继续概括为“对象存储一定最终一致”。Hadoop 3.4.3 S3A 的普通 rename 与 AWS 新增的特定桶 RenameObject API 也要分开。 |

## 目录：按预估面试频率排序

| 编号 | 模块 | 预估流行度 | 题目 |
|---|---|---|---|
| 01 | HDFS | ⭐⭐⭐⭐⭐ | [Pipeline 写入、ACK 与失败恢复](#q01) |
| 02 | HDFS | ⭐⭐⭐⭐⭐ | [NameNode 元数据持久化与慢启动](#q02) |
| 03 | MapReduce | ⭐⭐⭐⭐⭐ | [Shuffle、Spill 与多路归并](#q03) |
| 04 | HDFS | ⭐⭐⭐⭐⭐ | [QJM、ZKFC 与 Fencing](#q04) |
| 05 | HDFS | ⭐⭐⭐⭐⭐ | [读路径、本地性与短路读取](#q05) |
| 06 | HDFS | ⭐⭐⭐⭐⭐ | [副本放置、Checksum 与静默损坏](#q06) |
| 07 | YARN | ⭐⭐⭐⭐⭐ | [从资源请求到 Container 运行](#q07) |
| 08 | YARN | ⭐⭐⭐⭐⭐ | [Capacity 与 Fair 的资源调度](#q08) |
| 09 | MapReduce | ⭐⭐⭐⭐ | [InputSplit、Block 与记录边界](#q09) |
| 10 | MapReduce | ⭐⭐⭐⭐ | [分区、分组、二次排序与 Combiner](#q10) |
| 11 | HDFS | ⭐⭐⭐⭐ | [小文件、HAR 与 SequenceFile](#q11) |
| 12 | MapReduce | ⭐⭐⭐⭐ | [重试、推测执行与输出提交](#q12) |
| 13 | HDFS | ⭐⭐⭐⭐ | [单写者、Lease 与块恢复](#q13) |
| 14 | HDFS | ⭐⭐⭐⭐ | [EC 的空间收益与故障成本](#q14) |
| 15 | YARN | ⭐⭐⭐⭐ | [AM 重试与状态恢复](#q15) |
| 16 | YARN | ⭐⭐⭐⭐ | [资源记账与 Cgroups 隔离](#q16) |
| 17 | HDFS | ⭐⭐⭐⭐ | [心跳、块报告与 Safe Mode](#q17) |
| 18 | YARN | ⭐⭐⭐⭐ | [延迟调度、Node Label 与资源碎片](#q18) |
| 19 | HDFS | ⭐⭐⭐ | [Federation、ViewFs 与 RBF](#q19) |
| 20 | HDFS | ⭐⭐⭐ | [均衡、退役与卷故障](#q20) |
| 21 | HDFS | ⭐⭐⭐ | [Snapshot 的差分与块回收](#q21) |
| 22 | MapReduce | ⭐⭐⭐ | [Shuffle 性能诊断与数据倾斜](#q22) |
| 23 | YARN | ⭐⭐⭐ | [RM HA 与 RM/NM 保工作重启](#q23) |
| 24 | HDFS / 对比 | ⭐⭐⭐ | [HDFS 与 S3 的一致性及元数据模型](#q24) |

---

<a id="q01"></a>
## 01. HDFS 的 Pipeline 写入如何工作？DataNode 失败后，哪些数据会重发、哪些保证会变化？

**预估流行度：⭐⭐⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **控制面与数据面分离。** 客户端先通过 NameNode 创建文件、取得 lease，并为 block 请求目标 DN、block token 等；实际数据不流经 NameNode。`DFSOutputStream` 按 checksum chunk 组织 packet，`DataStreamer` 维护待发 `dataQueue` 与已发未确认 `ackQueue`，多个 packet 可以在途。
- **不是 Client 分别写三份。** 普通 RF=3 的数据路径是 `Client → DN1 → DN2 → DN3`：各 DN 接收并向下游转发，形成流式复制。它不是客户端三路 fan-out，也不是每个完整 block 写完一份后才写下一份。
- **ACK 沿链反向传播。** 尾 DN 发 ACK，上游 `BlockReceiver.PacketResponder` 汇总本地与下游状态，形成带 sequence number 和各节点状态的 `PipelineAck`。客户端 `ResponseProcessor` 检查状态与序号后移除对应未确认 packet；不能把 TCP 发出成功当作 HDFS 写成功。
- **恢复需要重发未确认数据和更新块身份。** 识别坏 DN 后，将未确认 packet 回到待发队列，排除坏节点，向 NN 的 `updateBlockForPipeline` 申请新 generation stamp/token；剩余 DN 重建流，客户端再通过 `updatePipeline` 通知 NN 新节点、storage IDs 与块身份。重发可能遇到已收到的数据，DN 的长度、状态与 packet 处理必须参与协调。
- **补节点与后台重建不是一回事。** 是否在当前 pipeline 补 DN 受 replacement policy、写入状态、best-effort 等设置影响；补节点可能先传输已有块内容。故障后不保证立即恢复为三节点链，NN 后续低冗余重建属于另一条控制路径。
- **`hflush` 保可见，`hsync` 请求持久同步。** 前者等待当前有效 pipeline 确认，使 flush 的数据可被新读者读取，但不保证掉电持久；后者要求当前 block 的副本执行 POSIX fsync 等价操作，仍受设备缓存与硬件保证约束。`hsync(UPDATE_LENGTH)` 还要求 NN 更新末块长度；默认 `hsync()` 不等同于此标志。
- **跨 block 与 close 不能偷换语义。** `hsync` 源码明确只同步当前 block，需跨已结束 block 的持久同步时应核对创建时的 `CreateFlag.SYNC_BLOCK`。`close` 要等待数据确认并完成 NN 的文件完成流程，但不能无条件推导“所有设备物理落盘”；还要核对 SYNC_BLOCK、DN close-sync 配置和硬件。

**追问：** DN2 收到 packet 后断网，但客户端尚未收到 ACK。为什么重发不等于“追加一份重复内容”？若恢复链只剩两台 DN，成功返回能否仍称“三副本持久化”？

**源码 / 官方入口：** [DFSOutputStream：`flushOrSync`、`closeImpl`][src-output]；[DataStreamer：`ResponseProcessor`、`processDatanodeError`、pipeline recovery][src-streamer]；[BlockReceiver：ACK 与同步][src-receiver]。

<a id="q02"></a>
## 02. NameNode 如何管理和持久化元数据？为什么大量小文件或长 EditLog 会使重启很慢？

**预估流行度：⭐⭐⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **持久镜像不是在线数据库查询。** NN 的 namespace/inode、文件到 block 的关联与 BlockManager 结构主要常驻内存；FsImage 是命名空间的周期性持久快照，EditLog 是快照之后的可重放修改日志。正常 RPC 不会为每次路径查找读取 FsImage。
- **EditLog 的 WAL 语义落在成功确认与恢复上。** 修改带单调 transaction ID，`FSEditLog.logSync` 确保持久日志覆盖本次修改；缓冲、双缓冲和批量同步可以合并多个线程的同步。不能把“预写日志”解释为每个操作都必须先 fsync 再改任何内存：典型实现可能先在锁内改内存/记录 edit，再在返回成功前完成日志同步。
- **Checkpoint 限制重放成本。** 非 HA 的历史 SecondaryNameNode 会协调滚动 edits、获取镜像和日志、合并生成新镜像并交回；它不是自动热备。HA Standby 持续 tail/replay edits，并由 `StandbyCheckpointer` 保存、上传镜像；HA 不应另跑 SecondaryNameNode。
- **启动有两类重建。** `FSImage.loadFSImage` 加载 inode/文件 block 信息，再 `loadEdits` 重放后续事务。普通已完成 block 的实时 **block→DN 位置不存入 FsImage**，需要 DN 报告恢复；不要把 file→block 的持久关联与实时副本位置混为一谈。
- **慢启动不只是镜像文件大。** 它还包括镜像解码与对象分配、目录和 block 索引重建、日志重放、GC、磁盘/网络读取，以及等待 Safe Mode 条件。频繁 Checkpoint 能减少 edit 重放，但不能消除 inode 数量导致的堆与初始化成本。
- **小文件首先消耗对象数。** 同样的数据字节数，拆成千万个文件会增加 inode、名称、block 信息及管理关联；并放大 RPC/报告。不能拿旧教材“每个 inode 固定若干字节”当 3.4.3 容量保证，应以目标 JVM、功能和 heap 样本估算。

**追问：** 把 Checkpoint 周期缩短后，为什么仍可能花很久才能退出 Safe Mode？FsImage 中已有 block ID，为什么还要等 Block Report？

**源码 / 官方入口：** [HDFS Persistence][hdfs-design]；[FSImage][src-image]；[FSEditLog：`logSync`][src-edits]；[FsImage protobuf 格式][src-image-proto]；[StandbyCheckpointer][src-checkpoint]。

<a id="q03"></a>
## 03. MapReduce Shuffle 从 Map 输出到 Reducer 分组输入究竟经过哪些阶段？为什么通常很昂贵？

**预估流行度：⭐⭐⭐⭐⭐｜模块：MapReduce**

### 标准答案要点

- **Map 输出先进入共享环形空间。** 有 reducer 时，`MapTask.MapOutputBuffer` 在 `kvbuffer` 中存序列化数据，并用同一空间的 `kvmeta` 视图保存 partition、key/value 位置等元数据；不是“数据缓冲加一块完全独立的无限索引”。大量短记录也会很快消耗元数据空间。
- **软阈值触发后台 Spill。** `mapreduce.task.io.sort.mb` 上游默认 100 MiB，`mapreduce.map.sort.spill.percent` 默认 0.8。SpillThread 排序的是记录索引：先 partition，再 key 的 RawComparator；按 partition 写 IFile。阈值不是硬容量上限，后台尚未完成且空间耗尽时 collect 会阻塞；超大记录可走单记录直接 Spill 路径。
- **Spill 与最终归并都可能局部聚合。** 合适路径会运行 Combiner，但不能假设每条记录都执行；最终 `mergeParts` 按 partition 多路归并，达到相应条件时还可运行 Combiner。只有一个 spill 时可直接重命名，减少归并。
- **最终不是每个 reducer 一份独立 Map 文件。** 通常是一个按 partition 组织的数据文件和一个索引文件，记录各分区 offset、rawLength、partLength。3.4.3 实际名称常量是 `file.out` / `file.out.index`；某 reducer 拉取的是它对应的数据段。
- **Reduce 主动从 NM Shuffle 服务拉取。** Fetcher 经 HTTP 请求各成功 MapAttempt 的本地输出分区。3.4.3 请求处理在 `ShuffleChannelHandler`，用 job-token secret 校验请求 hash/响应 hash；认证不等于 TLS 加密。Map 中间结果在本地盘，不是自动三副本 HDFS 文件。
- **Shuffle 与 merge 重叠，用户 reduce 仍有阶段边界。** `MergeManagerImpl` 按大小和预算把输出放入内存或磁盘，后台持续归并。收齐所需 Map 输出并完成剩余 merge 后，`RawKeyValueIterator` 经 grouping comparator 形成逐组 values 流交给 Reducer；不是拉到第一份 Map 输出就调用用户 reduce。
- **昂贵来自数据放大与资源竞争。** 序列化、比较排序、反复 Spill/merge、压缩、网络传输、解压与 GC 都可能成为瓶颈；小输出也可能因 Map 数量多形成大量抓取连接。`numReduceTasks=0` 则走直接 RecordWriter，不经过这条经典 sort/shuffle 路径，也不自动保证输出有序。

**追问：** 增大 sort buffer 后为什么可能反而变慢？若 `SPILLED_RECORDS` 是输入记录的数倍，是否说明用户 Mapper 重复处理了数据？

**源码 / 官方入口：** [MapReduce Tutorial][mr-tutorial]；[MapTask][src-map-task]；[MapOutputFile][src-map-file]；[ShuffleChannelHandler][src-shuffle-handler]；[Fetcher][src-fetcher]；[MergeManagerImpl][src-merge]。

<a id="q04"></a>
## 04. QJM、ZKFC 与 Fencing 分别保护什么？为什么有多数派 JournalNode 仍要考虑脑裂？

**预估流行度：⭐⭐⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **QJM 是共享 edit journal，不是 NameNode 选主器。** Active 向多个 JN 并行发 journal RPC，成功提交需要多数派，而非所有节点；三个 JN 可在一台不可用时继续写。多 Standby 不增加 JN quorum 的容错预算，日志必须仍可取得多数。
- **epoch 隔离旧写者。** 新 writer 查询多数 JN 的 promised epoch，并用更高 epoch 发起新会话；JN 持久记录 promised/writer epoch，拒绝旧 epoch 的 journal 请求。多数派相交是关键，不能仅说“ZooKeeper 保证永远只有一个进程认为自己 Active”。
- **接管前恢复未封口日志。** 新 Active 必须恢复未 finalized segment：向多数 JN prepare recovery，依据恢复状态选择日志范围/来源，向多数 accept recovery、同步并 finalize，再开放新的写入。不能随便选“最长文件”，也不能只重放一个 JN 的日志就认定已安全接管。
- **Standby 不只待命。** 它 tail/replay edits，并接收 DN 报告，维护可接管的 namespace 和 block 状态；切换前要追上已提交事务。QJM 的 quorum/epoch/recovery 协议不应直接命名为“完整 Raft/Paxos”，JN 也不负责自动选 NN leader。
- **ZKFC 负责健康与选举协调。** 每个 NN 对应的 ZKFC 监测 NN 健康，借 `ActiveStandbyElector` 在 ZooKeeper 争抢 ephemeral lock，结合回调执行退出/接管。会话失效、NN 无响应与整台机器死亡不是同一故障，需要考虑监测、选举和接管的各自时间。
- **日志写隔离不等于所有服务已隔离。** 旧 Active 被更高 epoch 阻止提交 edits，但仍可能短暂提供陈旧读，直到写失败或自身退出。外部 fencing 用于进一步隔离旧服务：`sshfence` 可杀死相关进程，shell 可调用网络/电源隔离脚本；STONITH 是一种强隔离实践，不是 QJM 自动执行的电源操作。
- **配置成功不等于隔离有效。** `shell(/bin/true)` 只使 fencing 返回成功，不会杀进程或切断网络。直接 `transitionToActive` 也不等同于安全 failover。要按分区场景验证旧 Active 的写、读和对外服务路径，而不只检查新 Active 的状态。

**追问：** 旧 Active 与 ZooKeeper/JN 失联，但仍能访问客户端和 DN，新 Active 获得多数 JN。哪条机制阻止旧写提交？哪条机制处理旧读？

**源码 / 官方入口：** [QJM HA 指南][ha-qjm]；[QuorumJournalManager][src-qjm]；[Journal：epoch 与 recovery][src-journal]；[ZKFailoverController][src-zkfc]；[ActiveStandbyElector][src-elector]。

<a id="q05"></a>
## 05. HDFS 客户端如何选择读取副本？“数据本地性”和“短路读取”分别绕过了什么？

**预估流行度：⭐⭐⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **先取位置，再直读 DN。** 客户端通过 NN 获取 LocatedBlocks，每个 block 附 DN/storage 候选和访问 token；`DatanodeManager.sortLocatedBlocks` 根据服务状态、拓扑距离等排序，配置还可影响存储类型/负载排序。NN 不代理数据流。
- **普通读取挑一个候选，失败再换。** `DFSInputStream.chooseDataNode` 避开失败候选，读取时发现传输或 checksum 错误可重试其他副本、刷新位置信息。数据位置可能在 RPC 返回后变化，不能把位置列表视为锁定副本的事务。
- **拓扑不只是“同机房”。** 同节点、同机架和跨机架的网络成本不同。只有正确配置 rack mapping，NN 的排序和副本放置才能反映真实故障域；所有节点都落到 default rack 会破坏预期的跨架容错与本地性判断。
- **计算本地性还需要调度配合。** InputSplit 的 host 信息向 AM/调度器提供提示，节点本地优先于机架本地和 off-switch；Container 分到本地不意味着整个 split 每个字节都在本地，尤其 split 跨 block 或任务读额外文件时。
- **短路读取绕过 DN 的数据 TCP 服务，不绕过授权控制。** 本地客户端经 UNIX domain socket 请求数据与 metadata 文件描述符，`BlockReaderLocal` 直接读本地文件；需要对应配置、权限和 native 支持。它仍有连接协商、文件系统与磁盘开销，不是“数据凭空零拷贝进 JVM”。
- **校验与并发读要看实现分支。** 短路 reader 仍有 checksum 路径，也可因显式配置或受保护缓存机制优化/跳过校验，不能一概说天然不校验。Hedged positional read 可对慢副本追加并发读，但不是普通默认读取；线程池未启用时不会自动三路并发。

**追问：** Task 已被调度到拥有该 block 的机器，为什么仍可能观察到 DN TCP 流量？开启短路读取后如何验证它真正被使用？

**源码 / 官方入口：** [DFSInputStream][src-input]；[DatanodeManager：`sortLocatedBlocks`][src-dn-manager]；[Short-Circuit Local Reads][short-circuit]；[BlockReaderLocal][src-local-reader]。

<a id="q06"></a>
## 06. 默认副本放置为何通常使用两个机架？Checksum 与 Block Scanner 如何发现并修复静默损坏？

**预估流行度：⭐⭐⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **默认 RF=3 不是一份一个机架。** 写者是合格 DN 时优先本地一份，第二份在远端机架，第三份在该远端机架的另一台 DN；写者不是 DN、本地不适用或候选不足时按拓扑和选择分支回退。目标选择与最终 pipeline 顺序也不应混为一个固定过程。
- **两架分布是带宽与故障域折中。** 写流通常只跨架一次，又可承受单机架故障后仍有副本。增加 RF、机架不足、存储策略、退役和放置策略插件都会改变结果；不能承诺任意集群总是严格实现“两架三节点”。
- **Checksum 是 chunk 级损坏检测，不是全块纠错码。** Client 为数据 chunk 生成 checksum，DN 保存相应 metadata；3.4.3 上游默认 checksum 类型为 CRC32C。读路径由 reader 检查，错误后换副本并向 NN 报告；复制和写入也有校验，但不能声称每个中间 DN 对每个 packet 都必定计算一次，`shouldVerifyChecksum` 有优化分支。
- **CRC 能检测，不能凭空恢复。** 它不是抗恶意篡改的密码学哈希，也不证明数据符合业务语义。读取坏副本后只要仍有健康副本，就能重试；若全部副本都坏，三副本配置本身无法恢复原始字节。
- **后台扫描补足“从不被读取”的盲区。** `VolumeScanner` 按卷运行、限速扫描块，通过开启校验的 BlockSender 读数据，扫描异常经 handler/DataNode 坏块报告进入 NN。它是周期性 scrub，而不是每次打开文件就扫描整盘；扫描周期不构成固定检测 SLA。
- **修复由控制面安排。** NN 的 BlockManager 标记 corrupt/低冗余副本，从健康来源安排复制，校验并完成后更新位置，再处理坏副本。DN 不会只因本地 checksum 错就自主选择任意目标“补三份”；健康来源、剩余容量和机架条件都影响进度。

**追问：** 从未被读取的冷数据发生 Bit Rot，会靠什么发现？CRC 正常、但三个副本都保存了同一份错误业务内容，HDFS 会自动纠正吗？

**源码 / 官方入口：** [BlockPlacementPolicyDefault][src-placement]；[DataChecksum][src-checksum]；[BlockReceiver][src-receiver]；[VolumeScanner][src-scanner]；[BlockManager][src-block-manager]。

<a id="q07"></a>
## 07. YARN 的一次资源请求如何变成运行中的 Container？RM、AM、NM 的协议边界在哪里？

**预估流行度：⭐⭐⭐⭐⭐｜模块：YARN**

### 标准答案要点

- **RM 的两类职责要分开。** Scheduler 分配队列/应用的 Container 资源，不执行用户 Task；ApplicationsManager 接受应用，协调首个 AM 的启动，并处理 AM 失败重试。具体生命周期由 RMApp/RMAppAttempt 状态机承载，而不是一张静态角色图。
- **AM 向 RM 注册并反复 allocate。** 实际 Java 接口为 `ApplicationMasterProtocol.registerApplicationMaster/allocate/finishApplicationMaster`；常说的 AM-RM 通道不能误写成另一个固定类名。allocate 携带请求、释放、进度等，返回新增分配和完成状态；一次请求不保证即时满足。
- **重传有协议编号。** `ApplicationMasterService.allocate` 校验 responseId：落后一轮的重传可返回上次缓存响应，其他不匹配需重新同步或失败。网络超时不等于可以无条件重复累计 ResourceRequest，也不等于 RM 已经没有分配。
- **NM 的心跳是另一条协议。** `ResourceTrackerService.nodeHeartbeat` 接收健康、利用率及 Container 状态等，并返回清理/重同步等命令；AM allocate 与 NM nodeHeartbeat 的主体、用途和编号不同。传统分配受 NM 心跳机会驱动，Capacity 的可选异步调度又使“只能在心跳内调度”不成立。
- **拿到资源仍要由 AM 联系目标 NM。** AM 经 `ContainerManagementProtocol.startContainers` 发送启动上下文，NM 本地化资源、设置环境和隔离、启动进程；分配、获取、启动、运行、退出、清理是不同阶段。MR 的 AM 在这里把 TaskAttempt 与 Container 匹配，RM 不认识用户 Map 函数。
- **令牌不能混用。** Container token 授权具体 ContainerId、目标 NM 与资源；NMToken 认证某 application attempt 对某 NM 的 RPC；AMRMToken 用于 AM→RM。认证、启动授权、操作系统隔离与数据传输加密是不同安全层。

**追问：** RM 已返回 Container，但 AM 向 NM 的启动 RPC 超时。为什么不能立刻再申请一份并断言旧进程没有运行？

**源码 / 官方入口：** [YARN Architecture][yarn-architecture]；[ApplicationMasterProtocol][src-am-protocol]；[ApplicationMasterService][src-am-service]；[ResourceTrackerService][src-resource-tracker]；[MR ContainerLauncherImpl][src-container-launcher]。

<a id="q08"></a>
## 08. Capacity Scheduler 与 Fair Scheduler 的根本区别是什么？Elasticity 和 Preemption 为什么不是互斥概念？

**预估流行度：⭐⭐⭐⭐⭐｜模块：YARN**

### 标准答案要点

- **Capacity 的起点是层级资源保证。** 队列在父队列/partition 中有保证容量与最大容量；空闲资源可被有需求队列弹性借用，但受祖先、用户、应用和单 Container 约束。“借用”不是永久修改份额，也不保证保证容量随时可立即拿到。
- **Fair 的起点是竞争中的公平份额。** 层级队列的 weight 影响 fair share，minResources/maxResources 约束最低目标和上限，可选 FIFO、fair 或 DRF 等 policy。它也有层级队列和上下界，不是所有应用永远平均分内存。
- **两者都能抢占。** Capacity 的 `ProportionalCapacityPreemptionPolicy` 周期性比较使用量与目标，须启用 scheduler monitor 并核对队列禁抢占设置。Fair 有独立的 preemption 开关、利用率条件、min/fair-share 超时与阈值。借用是分配闲置资源，抢占是竞争恢复时回收资源，两者作用阶段不同。
- **抢占有成本和延迟。** 已运行 Container 不会因为另一个队列有需求就瞬时缩小；策略会经过监测、通知/等待及终止。丢失计算、AM/任务重试和资源释放延迟都要计入，保证份额不是硬实时 SLA。
- **DRF 必须解释资源向量。** 每个竞争者以其最大归一化资源占比作为 dominant share，再比较这些份额，不是把 CPU 和内存百分比平均。Capacity 默认 `DefaultResourceCalculator` 的比较以内存为主，可配置 DominantResourceCalculator；Fair 名称本身也不代表默认采用 DRF。
- **“谁是默认”必须绑定来源。** 已核对的上游 2.10.2、3.4.3 均默认 CapacityScheduler；生产发行版可能选 Fair。调度器做资源记账/分配，不自动证明 CPU、内存已被内核硬隔离。

**追问：** A 队列借满全群，B 队列突然恢复需求。B 有 40% 保证容量，为什么仍可能长时间 pending？应该查调度策略、抢占启用链还是 cgroups？

**源码 / 官方入口：** [Capacity Scheduler][capacity]；[Fair Scheduler][fair]；[ProportionalCapacityPreemptionPolicy][src-capacity-preemption]；[FSPreemptionThread][src-fair-preemption]；[上游默认配置][yarn-default]。

<a id="q09"></a>
## 09. InputSplit 为什么不是 HDFS Block？跨 split 的记录与压缩文件如何保证不重不漏？

**预估流行度：⭐⭐⭐⭐｜模块：MapReduce**

### 标准答案要点

- **Block 是存储单位，Split 是任务输入描述。** FileSplit 保存路径、start、length 与 location；生成 split 不复制 HDFS 数据。通常一个 split 对应一个逻辑 MapTask，但失败/推测可能产生多个 attempt，不能按进程数反推 split 数。
- **默认接近 block 大小，不是强制一一对应。** `FileInputFormat.computeSplitSize` 为 `max(minSize, min(maxSize, blockSize))`，并有尾部 slop 处理。minSize 可让 split 跨 block，maxSize 可让同一 block 分给多个 split；自定义 InputFormat 又可完全不同。Map 数由实际 split 数决定，不是设置 `mapreduce.job.maps` 就必定实现。
- **RecordReader 负责记录边界。** LineRecordReader 对非首 split 处理开头半条记录，让前一个 reader 可越过 split 末端读完一条完整行，并处理分隔符跨界。不能规定每个 Map 只能读取 split 的字节区间，否则跨界行会被拆碎或遗漏。
- **边界保证不是任意 reader 的天然属性。** 自定义分隔符、codec、超长行上限和损坏输入都可能改变行为；例如 `line.maxlength` 可导致超长行跳过。正确性要由 InputFormat/RecordReader 契约和测试证明。
- **压缩的可切分性决定文件内并行。** 普通 GzipCodec 不支持随机进入独立解码，因此单个 gzip 通常不可 split；BZip2Codec 实现 SplittableCompressionCodec，但需要 codec 调整压缩边界，不能把任意压缩偏移当记录起点。
- **合并 split 与合并文件是两件事。** CombineFileInputFormat 可按节点/机架和大小把多个文件范围装入一个 split，降低 Map 启动数；它不减少原 HDFS inode，也不会让不可切分的大 gzip 自动获得文件内并行。

**追问：** 一个大文本文件只有两个 block，能否生成十个 Map？若第一个 split 恰好在 CRLF 或一条超长行中间结束，记录归哪个 Map？

**源码 / 官方入口：** [FileInputFormat][src-file-input]；[LineRecordReader][src-line-reader]；[TextInputFormat][src-text-input]；[CombineFileInputFormat][src-combine-input]。

<a id="q10"></a>
## 10. Partitioner、SortComparator、GroupingComparator 与 Combiner 如何共同决定结果正确性？

**预估流行度：⭐⭐⭐⭐｜模块：MapReduce**

### 标准答案要点

- **三个“key 相同”不是同一判断。** Partitioner 决定去哪个 reducer；sort comparator 决定 partition 内顺序；grouping comparator 决定一次 reduce 调用的等价组。框架不自动检查三者是否相容。
- **二次排序依赖两条不变量。** 常用 `(主键, 次序字段)` 复合 key：按主键分区/分组，按整个 key 排序。grouping 等价的 key 必须进入同一 partition，且在排序中连续；否则同一逻辑组会被拆开。RawComparator 对序列化字节的比较还应与对象比较语义一致。
- **Sort 不是全局排序。** Map 输出在 partition 内排序，Reduce 输入是相应范围的有序分组流；多个 reducer 不天然组成全局有序文件，Reducer 的用户输出也不被框架再次排序。
- **Combiner 可执行零次或多次。** Spill 和满足条件的最终 merge 都可能调用；单 spill 重命名、超大记录直 Spill、map-only 等路径不同。它不是必经 mini-reducer，Reducer 必须同时正确接受原始记录与局部聚合结果。
- **局部聚合必须承受任意分解。** 通常需要结合性、交换性与中间类型闭包；均值应传 `(sum,count)`，不能求“局部均值的均值”。浮点加法即使业务上可聚合，也可能因重排产生不同舍入，不能承诺 bitwise 相同。
- **Combiner 不能随意改变分区归属。** 它在已选 partition 的 writer 中写结果，不会重新调用 Partitioner；修改 key 导致结果按规则本该去别的 reducer，会破坏正确性。局部聚合也不能代替跨 Map 的最终归并。

**追问：** 按用户分组、按时间排序，为什么只写 GroupingComparator 还不够？设计一个多次执行和完全不执行 Combiner 都正确的均值方案。

**源码 / 官方入口：** [SecondarySort 示例][src-secondary-sort]；[MapTask：`sortAndSpill`、`mergeParts`][src-map-task]；[Reducer 契约][reducer-api]；[ReduceContextImpl][src-reduce-context]。

<a id="q11"></a>
## 11. 为什么小文件同时伤害 NameNode 和 MapReduce？HAR、SequenceFile、CombineFileInputFormat 分别解决什么？

**预估流行度：⭐⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **存储瓶颈按对象数而不只按字节数增长。** 每个文件需要 inode、名称、权限和 block 元数据，DN 也要维护实际数据/checksum 文件。NN 堆、RPC、目录遍历、Block Report 与 DN 本地文件系统管理都可能先饱和。
- **小文件不占满一个逻辑块的物理空间。** 一个 1 KiB 文件通常形成短 block，RF=3 大致存三份实际内容，另有 checksum、文件系统分配等成本；128 MiB 这类 block 上限不是给每个小文件预占的盘区。
- **计算成本另有一层。** FileInputFormat 常为各小文件产生 split，导致大量 TaskAttempt、Container 启动和文件打开；字节少不代表执行快。减少 Map 数能降低调度成本，但不必然解决 NN 内存。
- **HAR 保留逻辑文件视图。** 内容装入 `part-*`，`_index` 记录路径及 part 内位置，`_masterindex` 辅助查找；归档内部文件不支持常规创建/删除/rename。真正删掉或迁走源文件后，底层文件数才下降；保留原件不会消除其 inode。
- **HAR 不自动合并所有任务输入。** 通过 HarFileSystem 仍能看到许多逻辑文件；InputFormat 如何生成 split 决定 Map 数。应分别衡量归档后的物理元数据规模与上层逻辑遍历成本。
- **SequenceFile 与 CombineFileInputFormat 的层次不同。** 前者把小文件内容编码为 key/value 记录，真正减少底层文件数，并利用 sync marker 支持切分；代价是独立文件操作、更新和随机访问模式改变。后者只把多个文件范围合成 split，减启动数但不减原 inode。选择不能只看“都能处理小文件”。

**追问：** 同时启用 HAR 与 CombineFileInputFormat 后，NN 堆没有明显下降，最先检查什么？归档是否已经删掉源文件、是否真正减少底层文件数？

**源码 / 官方入口：** [Hadoop Archives][har-guide]；[HarFileSystem][src-har]；[SequenceFileRecordReader][src-sequence-reader]；[CombineFileInputFormat][src-combine-input]。

<a id="q12"></a>
## 12. MapReduce 的重试与推测执行如何避免多个 attempt 同时提交？这是否意味着端到端 Exactly-Once？

**预估流行度：⭐⭐⭐⭐｜模块：MapReduce**

### 标准答案要点

- **Task 与 TaskAttempt 分开。** 一个逻辑 Map/Reduce Task 可因失败或推测拥有多个 attempt；TaskImpl 管理成功、失败、重试与竞争状态。Task attempt 上限和 AM application attempt 上限是两套预算。
- **推测执行比较的是预计完成时间。** DefaultSpeculator 根据进度/运行估计，比较原 attempt 预计完成与“现在再开一个”预计完成，并受阈值、已有推测和资源需求约束。它不证明慢节点就是原因；热点 key、倾斜和外部瓶颈可能被复制成两份同样慢的工作。
- **提交由 AM 内的 Task 状态机仲裁。** 需要提交的 attempt 先 commitPending，再经 TaskAttemptListener/canCommit 查询；TaskImpl 选择 commitAttempt，阻止竞争 attempt 同时获得提交许可。仲裁与输出暂存目录一起约束普通文件结果，不是用户每次 I/O 的分布式事务。
- **FileOutputCommitter v1/v2 的可见时点不同。** v1 的 task commit 把 attempt 临时目录移到 committed-task 目录，job commit 再归入最终输出；v2 在 task commit 时就 merge 到最终目录，job commit 主要清理/写成功标记。**3.4.3 源码默认为 v2**，可能在作业成功前暴露部分结果，v1 也不是通用多文件事务。
- **成功 Map 的本地输出仍可能失效。** DN/HDFS 持久性不能保护 Map 本地 shuffle 文件；节点丢失或达到 fetch-failure 判断阈值，可使成功 MapAttempt 被判无效并重算。一次 HTTP 抓取失败不等于立刻重算，需区分暂时故障和输出丢失。
- **外部副作用不由文件提交器回滚。** 用户代码写数据库、发消息或调用服务，失败/推测都可能重复执行；获胜 attempt 和 `_SUCCESS` 不会撤销失败 attempt 的外部写。端到端正确性需要幂等键、事务或明确 sink 协议，不能从框架重试推导 Exactly-Once。

**追问：** 一个 Mapper 先向外部系统扣减计数，再写 HDFS 输出。即使最终目录只保留一份记录，为什么计数仍可能被扣两次？

**源码 / 官方入口：** [DefaultSpeculator][src-speculator]；[TaskImpl][src-task-impl]；[TaskAttemptListenerImpl][src-attempt-listener]；[FileOutputCommitter][src-file-committer]；[JobImpl：fetch failure][src-job-impl]。

<a id="q13"></a>
## 13. HDFS 的“单写者”与一致性保证到底是什么？Lease Recovery 和 Pipeline Recovery 有何不同？

**预估流行度：⭐⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **单写者由 lease 约束，不是每个字节加分布式锁。** NN 为 under-construction 文件维护 lease holder，客户端续租；不支持多个独立写者同时任意修改文件。它是流式 create/append 模型，不是 POSIX 任意随机覆盖模型。
- **单写者不等于写入中不可读。** hflush 可使新 reader 读取已 flush 数据；“DN 已可读长度”“NN 的文件长度”“硬件持久化”是三个维度。UPDATE_LENGTH 与已有 reader 的视图刷新另论，不能把 getFileStatus 的长度当最新所有字节的证明。
- **Pipeline Recovery 通常由仍活着的客户端驱动。** 它排除坏 DN、重发未确认包并更新 GS/节点，目标是继续当前写入；Lease Recovery 处理原写者失联/失去租约后如何收敛末块、释放或关闭文件。
- **块恢复需要 DN 协调。** NN 为恢复安排新的 recovery ID/generation stamp，选定 DN 经 BlockRecoveryWorker 收集副本状态、长度和 GS；初始化 recovery、决定一致范围、更新参与副本，再调用 NN 的 `commitBlockSynchronization`。
- **不是无条件取所有副本最短。** FINALIZED、RBW、RWR 等状态对应不同规则；已 finalized 副本的长度一致性与正在写的副本不能混算。GS 用于恢复轮次和旧副本识别，不是应用内容版本号。
- **恢复有数据与可用性边界。** 未确认尾部不能保证保留；缺少有效副本、状态冲突或节点不响应会使恢复等待/重试。LeaseManager 的过期判断、客户端/管理员触发与恢复完成是不同阶段，不能承诺原进程死亡即刻关闭文件。

**追问：** 最后一个 block 在三台 DN 上长度不同。为什么“取最长最保险”和“永远取最短”都不够？需要先看哪些状态与恢复标识？

**源码 / 官方入口：** [LeaseManager][src-lease]；[FSNamesystem：`internalReleaseLease`、`commitBlockSynchronization`][src-namesystem]；[BlockRecoveryWorker][src-block-recovery]；[DFSOutputStream][src-output]。

<a id="q14"></a>
## 14. HDFS EC 如何用更少空间提供容错？为什么小文件、低延迟写与故障重建未必适合 EC？

**预估流行度：⭐⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **先分清四种单位。** 以 `RS-6-3-1024k` 为例，cell 为 1 MiB，一条完整 stripe 有六个 data cells 和三个 parity cells；block group 包含九个 internal blocks，可以装多条 stripe。不能把 cell、stripe、block 和 block group 混称。
- **完整条带是约 1.5×，不是任意文件固定 1.5×。** 6 MiB 数据加 3 MiB 校验，相比三副本节省空间；尾条带按实际内部块长度计算。尤其不足一个 cell 的非空短文件，三个 parity units 仍需对应长度，数据/校验字节可接近 4×，不含 checksum 等；也不是预占九个完整大 block。
- **读写不是三副本链。** DFSStripedOutputStream 协调多个 streamer 写数据/校验 internal blocks；正常读取按范围选择所需 data units，不必每次读九份。缺块时读取额外 surviving units 解码，增加远程读取、CPU 与尾延迟。
- **重建付出读与网络放大。** DN EC worker 从存活 internal blocks 取数据、解码并写重建目标；它不同于从一个健康完整副本直接复制。RS6-3 需足够 DN，机架故障能否容忍还看多个 internal blocks 的故障域分布，不能把“容忍三个 unit 丢失”直接等同“三个机架随便丢”。
- **操作限制决定适用范围。** 3.4.3 的 striped stream `hflush`/`hsync` 是 no-op，不能据此保证可见/持久；普通 append、truncate 不受支持，但关闭文件可用 append + NEW_BLOCK。concat 也不是全面禁用：同 policy 且满足其他约束才可，混合 EC/复制或不同 policy 不可；setReplication 对 EC 无效。
- **按访问模式而非存储价单独决策。** 大、较冷、顺序读写文件更容易摊薄编码和尾条带成本；小文件、频繁增量 append、要求同步持久日志或故障时低尾延迟的负载可能更适合复制。目录 EC policy 作用于新建文件，不会自动转换所有旧文件；需要复制语义时应明确创建复制文件并查询 StreamCapabilities。

**追问：** 1 KiB 文件放进 RS6-3 目录后，为什么空间开销可能比三副本还高？对 EC 文件成功调用 hsync，为什么不能视为日志已可靠提交？

**源码 / 官方入口：** [EC 官方指南及 Limitations][ec-guide]；[DFSStripedOutputStream][src-striped-output]；[DFSStripedInputStream][src-striped-input]；[StripedBlockUtil：空间与内部长度计算][src-striped-util]。

<a id="q15"></a>
## 15. ApplicationMaster 失败后，YARN 重试什么、保留什么？MRAppMaster 如何恢复已完成任务？

**预估流行度：⭐⭐⭐⭐｜模块：YARN**

### 标准答案要点

- **应用 ID 不变，attempt ID 变化。** RMApp 代表整个应用，RMAppAttempt 表示一次 AM 运行；managed AM 失败后，在预算和状态允许时新建 attempt、重新分配 AM Container。RM 不会自动恢复旧 AM 的 JVM 堆。
- **有效重试额度不是一条无条件 min 公式。** 3.4.3 RMAppImpl 读取应用 maxAppAttempts、`yarn.resourcemanager.am.max-attempts` 与 `yarn.resourcemanager.am.global.max-attempts`。应用值≤0 时采用 RM 默认；正值超过 global 时采用 global；未配置 global 时它回退到 RM 默认。须按实际分支核对，而非永远取“应用值与 RM 默认的最小值”。
- **额度通常包含初次尝试，但计费失败有例外。** 有效失败窗口及 preempted、某些节点/磁盘故障等“不计入失败”的退出状态会影响失败计数；总 attempt 数不总等于配置数。TaskAttempt 重试不会直接消耗一次 AM attempt。
- **运行 Container 可保留，但有条件。** `keepContainersAcrossApplicationAttempts` 配合 managed AM、后续 attempt 额度等路径可保留工作 Container，新 AM 必须接收并管理这些资源；开关不保存 AM 内存，也不证明原 task 的结果已提交。
- **MR 恢复依赖记录与 committer。** MRAppMaster 检查非首次尝试、job recovery 配置及 OutputCommitter 的恢复支持，再解析前一 attempt 的 job history，重建已记录任务完成信息和输出状态；不是全局内存 checkpoint。
- **可恢复不等于零重算。** history 不可读、committer 不支持、shuffle 本地文件失效或工作进程已死，都会限制恢复。必须分别回答“AM 重启成功”“任务进度恢复”“文件输出恢复”“外部副作用是否幂等”，不能统称自动容错。

**追问：** AM 重启后仍有原 Container 存活，为什么新 AM 不能直接把它们全部视为成功任务？需要恢复哪些身份、状态与提交证据？

**源码 / 官方入口：** [RMAppImpl][src-rm-app]；[RMAppAttemptImpl][src-rm-attempt]；[ApplicationSubmissionContext][src-submission]；[MRAppMaster：recovery 路径][src-mr-am]。

<a id="q16"></a>
## 16. 请求 4 vcores、8 GiB 的 YARN Container，是否就获得四个物理核和严格 8 GiB 内存上限？

**预估流行度：⭐⭐⭐⭐｜模块：YARN**

### 标准答案要点

- **资源向量先是调度记账。** vcores 是 YARN 的逻辑计量单位，不天然一一绑定物理核；memory request 也是分配预算。是否限制运行期使用，还取决于 NM executor、资源 handler、内核与配置。
- **CPU shares 与 quota 不是同一保证。** LinuxContainerExecutor 配合 cgroups CPU handler 可用 `cpu.shares` 表达竞争时相对权重，空闲时仍可借 CPU；strict-resource-usage 可用 CFS period/quota 限制用量，但 quota 也不是 CPU affinity 或独占物理核。
- **NM 轮询和内核 enforcement 不同。** 进程树监测发现 pmem/vmem 超限后可杀 Container，存在采样间隔；cgroups 内存限制由内核执行。上游的检查开关与 memory resource handler 开关不同，不能因“默认检查内存”就推导“默认启用了 cgroups”。
- **虚拟内存不是 Java 堆。** Procfs 的 vmem 含地址空间保留与映射，JVM/native 库可能预留大量空间；另一种资源计算器的计量又可能不同。应区分 heap、RSS、mapped/reserved、swap，不能机械地把 vmem 误报当 heap 泄漏。
- **Elastic memory 与逐 Container 硬封顶不同。** 弹性模式允许 Container 突发，达到节点级总限额后再按策略回收；与严格逐 Container enforcement 有配置约束。它不是调度器 Capacity 的“队列借用”同一个功能。
- **版本和部署条件必须落到接口。** 3.4.3 固定 handler 使用 `tasks`、shares/CFS、经典 memory controller 等 v1 接口；纯 cgroups v2 环境不能直接假定兼容。还需核对 LCE 本地权限、controller 挂载、swap accounting 与 OOM 行为，不应套用后续版本类名。

**追问：** Container 未超过 Xmx，却被 YARN 报 vmem 超限终止，怎么定位？启用 CPU shares 后，空闲节点上的任务使用超过 4 vcores 是否一定是隔离失效？

**源码 / 官方入口：** [NodeManager Cgroups][cgroups-guide]；[Cgroups Memory][cgroups-memory]；[CGroupsCpuResourceHandlerImpl][src-cgroups-cpu]；[CGroupsMemoryResourceHandlerImpl][src-cgroups-memory]；[ResourceHandlerModule][src-resource-handlers]。

<a id="q17"></a>
## 17. DataNode 心跳、全量/增量 Block Report 和 Safe Mode 为何都不可替代？副本修复由谁驱动？

**预估流行度：⭐⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **Heartbeat 解决活性与控制指令。** DN 报容量、卷状态等，NN 返回复制、删除等命令；full block report 枚举 storage 的块库存，incremental report 报 receiving/received/deleted 等变化。不是每次心跳都上传整个 block map。
- **报告重建的是易失的位置关联。** FsImage/EditLog 有文件→block 元数据，却没有普通完成块的实时 block→DN 副本位置；NN 重启或 DN 状态变化后要靠报告恢复。BPServiceActor 与 BlockManager 分别承担发送和处理。
- **Safe Mode 防止基于不完整信息做破坏性动作。** 启动阶段等安全块比例及 extension 等条件满足后才自动退出，期间限制 namespace 修改和常规重建等行为；安全块标准受配置影响，不应等同“每个块都达到文件目标 RF”。人工 safe mode 又有不同退出方式。
- **stale 与 dead 不同。** 判定基于最近更新时间、检查周期与超时，漏一次心跳不等于节点死亡；stale 节点可能仍能服务，只是在选择中被避让。对节点故障与网络分区的判断不能仅看单次 TCP 失败。
- **低冗余不只由机器死亡触发。** 坏块、卷故障、退役、机架布局不满足都可能让 BlockManager 安排复制/EC 重建；NN 选择来源和目标，DN 执行数据传输并报告结果，重建是带限流、优先级与重试的后台工作。
- **数量正确不代表位置可靠。** 三份都在同一机架可能满足副本数量但不满足故障域目标；所有健康副本丢失，或 EC 超过可恢复限度，调度器无法找回数据。强制退出 Safe Mode 只是解除限制，不是自动修复丢块。

**追问：** NN 重启后显示大量 missing blocks，是否立刻执行删除或强制退出 Safe Mode？如何区分“报告尚未到齐”和“数据确实丢失”？

**源码 / 官方入口：** [BPServiceActor][src-bp-actor]；[BlockManager][src-block-manager]；[BlockManagerSafeMode][src-safe-mode]；[DatanodeManager][src-dn-manager]。

<a id="q18"></a>
## 18. YARN 为什么会在全群仍有空闲资源时让应用等待？延迟调度与 Node Label 如何影响这一结果？

**预估流行度：⭐⭐⭐⭐｜模块：YARN**

### 标准答案要点

- **请求不是一个全群总量数字。** ResourceRequest 可包含 node、rack、ANY 的层级 locality，以及 priority、资源能力与计数等。通常允许 relaxLocality，但硬本地性约束会缩小候选集合；候选信息也不是数据已存在的证明。
- **延迟调度用等待换本地性。** 先等 node-local，再放宽到 rack-local、off-switch，以避免过早远程分配；Capacity 的 node-locality-delay 通常是 missed scheduling opportunities，不是毫秒。Fair 的相应阈值可按集群规模比例表达，不能套用同一单位。
- **等太久与放太快都可能损失吞吐。** 前者造成空闲、长尾与饥饿，后者增加跨架数据流。要同时看 local/rack/off-switch 分布、pending、资源利用率和网络瓶颈，不能只追求 100% local。
- **Node Label 增加 partition 资格约束。** 队列访问标签的资格、该 partition 的容量/最大容量和请求的 label expression 共同决定可分配性。ANY 请求上的 label expression 与 host locality 是不同维度，拥有标签访问权不等于已有额度。
- **标签不总是绝对独占。** exclusive 与 non-exclusive 的行为不同；后者可把闲置资源分享给默认 partition 请求。标签策略与队列树必须一起解释，不能泛称“有标签就完全隔离”。
- **资源碎片不可跨节点拼装。** 即使全群总空闲足够，一个 Container 的 memory/vcore 等资源仍需在合格单节点上同时满足；加上 partition、用户上限、本地性和队列上限后，空闲很多却没有一个可用目标是合理结果。

**追问：** 标签分区还有 100 GiB 空闲，32 GiB Container 长期 pending。怎样区分队列额度不足、本地性过严与单节点资源碎片？

**源码 / 官方入口：** [ResourceRequest][src-resource-request]；[RegularContainerAllocator][src-locality-allocator]；[Capacity 配置][capacity]；[Node Labels][node-labels]。

<a id="q19"></a>
## 19. Federation、ViewFs 和 Router-based Federation 各自扩展什么？统一路径为何不代表跨 namespace 原子操作？

**预估流行度：⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **Federation 拆的是命名空间管理。** 各 NN 独立管理 namespace 及对应 block pool，多个 namespace volume 共用 DN；DN 为多个 pool 提供存储。它不是把同一个 namespace 自动 shard 到多个同时 Active 的 NN，也不替代每个 nameservice 的 HA。
- **容量扩展仍需要划分方案。** 可分摊 inode/请求压力与故障影响，但单个 namespace 仍有自己的 NN 内存/吞吐瓶颈；路径分配、跨 namespace 数据迁移与管理成本不会自动消失。
- **ViewFs 在客户端拼挂载表。** 逻辑路径映射到不同底层文件系统/nameservice，减少应用对物理 namespace 的绑定。默认 rename 受挂载点限制；可配置同底层文件系统的跨挂载行为，所以“跨 mount”不必然等于“跨 namespace”。
- **RBF 把路由移到服务端。** Router 缓存 mount table/membership 并把元数据 RPC 转发到实际 NN，StateStore 管理路由状态；文件数据仍走 DN。Router 不是集中存储全部 HDFS block 的新 NN，也没有自动提供跨 NN 的 namespace 锁。
- **3.4.3 跨 namespace rename 要区分实现。** RBF 的 federation rename 选项默认 `NONE` 拒绝；配置 `DISTCP` 可基于 Federation Balance 复制迁移，但耗时更长、限制更多，不是一次跨 NN 原子元数据 rename，也不支持所有 snapshot/multi-destination 路径。
- **历史与当前能力分开。** Federation 在 0.23 系列已有，ViewFs 见 0.23.0 发布说明；RBF 是后来的服务端路由方案。统一入口解决寻址与管理，不意味着跨 namespace create/rename/delete 构成事务。

**追问：** 应用把两个 namespace 挂成 `/data/a`、`/data/b`，能否依靠 rename 原子发布数据？如果底层其实是同一 namespace，又有哪些配置和路径条件需要查？

**源码 / 官方入口：** [历史 Federation][federation-old]；[ViewFs][viewfs-guide]；[ViewFileSystem][src-viewfs]；[RBF Guide][rbf-guide]；[RouterClientProtocol：`rename2`][src-router-client]。

<a id="q20"></a>
## 20. 扩容、退役、维护和卷故障后，为什么不能都靠 Balancer 解决？

**预估流行度：⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **Balancer 与 DiskBalancer 的范围不同。** 前者在 DN 之间搬块以改善使用率，后者在同一 DN 的卷之间搬块；跨节点均衡不会自动修复单节点某卷偏满，卷内均衡也不能代替退役时的跨节点副本补足。
- **“空间均匀”不是所有可靠性目标。** 搬块仍需满足放置、存储类型与副本约束；均衡算法不保证所有热点文件均匀，也不等于自动平衡计算任务与磁盘 IOPS。
- **Decommission 面向长期移除。** NN 逐步确保所需副本/块在其他节点具备，满足条件后完成退役；直接关机只是故障路径，不是成功退役。多个节点一起退役可能争夺来源、目标容量与机架冗余。
- **Maintenance 面向短期下线。** 按维护要求确保其他节点的最低可存活冗余后进入有期限的维护，减少无意义的全量重复制；它不是“完全不补副本就随意关机”，也不意味着所有失效组合都安全。
- **卷故障影响 DN 是否继续服务。** FsDatasetImpl 处理卷失效，行为受 `dfs.datanode.failed.volumes.tolerated` 等设置控制；3.4.3 上游默认 0，不能默认认为多盘机器坏一盘一定继续运行。允许继续服务也会失去该卷副本并触发恢复。
- **复制、EC 重建和均衡争用前台资源。** 磁盘、网络、传输线程与恢复并发都有限；Balancer 带宽设置不是全体复制/EC 重建的总上限。退役或故障批次应按剩余容量、机架级容错与恢复吞吐评估，不能只看节点数。

**追问：** 新增一批空 DN 后，旧节点仍然偏满，该查放置约束还是等待正常写入？为什么同时退役一个机架内多台 DN 可能比逐台退役危险？

**源码 / 官方入口：** [HDFS User Guide / Balancer][hdfs-user]；[DiskBalancer][disk-balancer]；[DataNode Admin Guide][dn-admin]；[FsDatasetImpl][src-dataset]；[hdfs-default.xml][hdfs-default]。

<a id="q21"></a>
## 21. HDFS Snapshot 为什么不需要复制全部 block？删除文件或快照时，空间何时真正释放？

**预估流行度：⭐⭐⭐｜模块：HDFS**

### 标准答案要点

- **快照主要保存命名空间视图与差分。** 创建 snapshot 时不复制 DN 上全部 block；当前树与历史视图共享数据，随后修改通过 inode/file/directory diff 保留旧状态。不是给每个 block 再建一份物理副本。
- **创建便宜，持续变化并非免费。** 官方描述创建除 inode 查找外为 O(1)，额外内存随修改量增长；多快照、高 churn、大目录差分会增加 NN 元数据和管理成本。不能把 O(1) 扩大为“所有 snapshot 相关操作都恒定时间”。
- **旧引用阻止数据回收。** 删除当前路径后，只要某 snapshot 仍需要相应 block/旧文件长度，就不能回收这些数据；当前目录空间看似减少，不代表 DN 立即释放同量磁盘。
- **删除 snapshot 也不是清空整份数据。** SnapshotManager 与 DirectoryWithSnapshotFeature 清理或合并差分，识别不再被当前树/其他快照需要的 inode/block，再进入普通块删除流程。引用消失与 DN 实际完成删除之间仍可有延迟。
- **差分报告不等于备份。** snapshotDiff 提供路径变化信息，可用于复制/恢复流程，但它本身不包含独立的数据副本；快照与原数据共享集群和故障域，无法抵抗全部相关副本丢失或整个集群不可恢复。
- **一致视图也不等于应用级事务。** NN 的 namespace 快照不证明应用多步写入已在一致业务边界完成，更不自动保证所有 in-flight 数据掉电持久。应用发布、open-file 行为与持久语义需单独设计。

**追问：** 删除一个巨大目录后磁盘使用率不降，为什么删除最近一次 snapshot 也可能不降？怎样区分其他快照引用与异步块删除尚未完成？

**源码 / 官方入口：** [HDFS Snapshots][snapshot-guide]；[SnapshotManager][src-snapshots]；[DirectoryWithSnapshotFeature][src-snapshot-diffs]。

<a id="q22"></a>
## 22. 如何从源码路径和 counters 定位 MapReduce Shuffle 的长尾？哪些调优看似有效却会伤害作业？

**预估流行度：⭐⭐⭐｜模块：MapReduce**

### 标准答案要点

- **先把指标的量纲说对。** `SPILLED_RECORDS` 可含多次归并重写，不是唯一记录数或 Spill 次数；`MAP_OUTPUT_BYTES` 通常是序列化字节，不等于网卡流量；`MAP_OUTPUT_MATERIALIZED_BYTES` 是最终本地文件量，`REDUCE_SHUFFLE_BYTES` 主要统计成功抓取，不能覆盖全部失败重传。
- **识别瓶颈所在阶段。** 高 spilled records 配合本地 I/O/merge 时间查溢写；fetch failures 查网络、Shuffle 服务、坏盘及 Map 输出丢失；CPU/GC 高查序列化、比较器、codec 和对象分配。超大记录直 Spill 的某些计数还存在源码注明的压缩统计边界。
- **Map 缓冲不是越大越好。** sort.mb 增大可能减少 Spill，但挤占用户 Mapper heap；spill.percent 提高会延迟后台写，可能增加 collect 阻塞；sort.factor 增大可减少 merge 轮次，却增加同时打开的文件和资源压力。
- **Reduce 内存比例不是几个独立预算相加。** shuffle input buffer、merge threshold、单 Map 输出内存上限与 reduce 开始时保留比例作用在不同阶段/基数。Fetch 并发增大也会增加连接、内存和磁盘竞争；参数应结合 MergeManagerImpl 的 reserve/merge 路径理解。
- **长尾必须看各 attempt 的分布。** 少数 reducer 的输入字节/记录显著高于中位数往往是 skew，平均吞吐会掩盖它。一个 hot key 必须完整进入同一组，简单增加 reducer 数不能拆开；加盐或两阶段聚合要先证明聚合可分解，推测执行也不天然消除热点。
- **压缩和 slowstart 都是取舍。** Map 输出压缩可减磁盘/网络，却加 CPU；提前启动 Reduce 可重叠抓取，也可能抢占 Map 资源。没有通用最优组合，应按 codec、可压缩性、节点资源与倾斜情况压测，不承诺只改一个参数必然提速。

**追问：** 全群网络没有打满但 Shuffle 很慢，为什么仍可能是本地磁盘 merge 的问题？如何用 counters 与 attempt 日志区分数据倾斜和慢节点？

**源码 / 官方入口：** [MR 上游默认配置][mr-default]；[MapTask][src-map-task]；[IFile][src-ifile]；[MergeManagerImpl][src-merge]；[ShuffleSchedulerImpl][src-shuffle-scheduler]。

<a id="q23"></a>
## 23. RM HA、work-preserving RM restart 与 NM recovery 有何区别？为什么 RM 切换不一定重启所有 AM？

**预估流行度：⭐⭐⭐｜模块：YARN**

### 标准答案要点

- **角色切换与状态恢复是两层。** RM HA 的 Active/Standby 决定谁服务；RMStateStore 保存应用、attempt 与凭据等，保证新 Active 可恢复。没有有效持久状态，仅配置两个 RM 地址不等于可保工作切换。
- **YARN 不需要另跑 HDFS 式 ZKFC。** 开启 HA/自动切换和嵌入式选举时，RM 自身使用 ActiveStandbyElector。HA 通常结合可共享的 ZKRMStateStore，其安全写路径实施存储单写者 fencing；它不等于自动用 STONITH 杀死任何旧 RM。
- **Work-preserving RM restart 重建调度视图。** 从 store 恢复应用状态，NM 重报运行 Container，AM 重新同步注册/未满足请求，RM 重建资源分配而不是默认杀光再启动。恢复等待窗口用于避免节点尚未重报时错误调度；未保存的调度细节由协议重建。
- **非保工作路径与 AM 失败要分开。** 前者可能重新启动应用 attempt；后者是 AM 自身的失败和应用级恢复。RM 切换成功不能自动恢复一个已死 AM 的业务内存，AM 重试也不意味着 RM 必须失效过。
- **NM restart 依赖本地状态和监督设置。** 需 recovery.enabled、持久 recovery.dir、稳定地址，以及相关辅助服务的恢复支持；supervised 等设置影响退出时是否保留进程。RecoveredContainerLaunch 可读取 pid 信息，由 executor reacquire 已存在进程，不是再执行一次启动命令。
- **进程保留不等于跨故障复活。** NM JVM 重启与机器重启/本地盘损坏不同：原进程已死、pid/state 丢失或 Shuffle 服务无法恢复，就不能凭配置保证零重算。必须分别演练 RM 进程失败、ZK 会话失效、NM 重启和宿主机故障。

**追问：** RM 的 store 正常、AM 进程仍活着，但切换后大量 Container 不见了。首先核对哪条 NM/AM 重同步路径？为什么只查看 ZK 里的 ApplicationId 不够？

**源码 / 官方入口：** [ResourceManager HA][rm-ha]；[ResourceManager Restart][rm-restart]；[NodeManager Restart][nm-guide]；[ZKRMStateStore][src-rm-store]；[RecoveredContainerLaunch][src-recovered-launch]。

<a id="q24"></a>
## 24. HDFS 与 S3 的根本差异是什么？为什么 S3 强一致仍不能直接替代 HDFS 的 rename/提交语义？

**预估流行度：⭐⭐⭐｜模块：HDFS / 简短对比**

### 标准答案要点

- **元数据模型不同。** HDFS 是 NN 管理的目录树、inode 与 block 关联，数据通过 DN 存放；S3 普通对象模型以 bucket/key 为核心，目录常由前缀模拟，不提供同样的 NN inode/Block 位置视图。不能只说“一个磁盘，一个云”。
- **不要沿用 S3 最终一致旧说。** AWS 现行官方说明提供对象写入/覆盖/删除后的强读后写及强 LIST 一致性，单 key 更新具备原子性；这不等于跨 key 的原子事务，bucket 配置传播等行为也不能混为对象一致性。
- **HDFS rename 的优势有范围。** 同 namespace 的一次 namespace rename 在 NN 锁与 edit-log 路径中原子完成，目录 rename 可一次发布子树；但多次 create/rename/delete 并不是通用多文件事务，跨 namespace 又是另一边界。
- **Hadoop 3.4.3 S3A 的普通 rename 是 copy/delete。** 目录操作涉及多个对象，可能部分完成；强 LIST 不会把这个序列变成原子。现行 AWS `RenameObject` 有特定例外：只支持同一 directory bucket 的 S3 Express One Zone 对象；不能泛称 AWS 永无 rename，也不能据此假定 3.4.3 S3A 已采用它。
- **对象存储提交器不能照搬文件目录提交。** S3A staging/magic 等 committer 利用暂存和延迟完成 multipart upload，避免依赖昂贵非原子 rename；多个对象的完成仍不自动构成数据库式整体事务，读者发布协议与失败清理要另设计。
- **本地性和写语义也不同。** HDFS 能以 block host 调度本地计算，并提供普通复制流的 append/flush/sync 边界；S3A 主要远程对象访问，客户端缓存不等于 HDFS data locality。不能把任意 Hadoop FileSystem 的同名方法当作相同持久化、rename 和 append 保证，应查询实现能力。

**追问：** S3 已强一致，为什么 FileOutputCommitter 的目录 rename 路径仍可能慢且部分可见？要发布一个由多个对象组成的结果，读者应依赖什么明确边界？

**源码 / 官方入口：** [AWS 一致性模型][s3-consistency]；[S3A Guide][s3a-guide]；[S3A Committers 架构][s3a-committers]；[AWS RenameObject 限定][s3-rename]；[FSDirRenameOp][src-rename]。

---

## 面试官评分提示

- **概念合格：** 能给出主要流程和角色，但混淆 ACK/持久化、资源分配/进程执行、Task/Attempt、副本/EC。
- **高级工程师：** 能解释数据结构、RPC/数据通道、重试和恢复条件，指出默认值与配置覆盖。
- **Principal / Staff：** 能给出正确性不变量、分区/故障推演及不能保证的边界；能用具体源码路径、指标和验证方案定位问题，并解释性能、可靠性、恢复时间与运营成本的取舍。
- **明显扣分：** SecondaryNameNode 是热备；三副本必在三架；Client 分别写三份；ACK 必然掉电不丢；EC 固定所有文件 1.5×且支持普通 hsync；Fair 才能抢占；一 Block 必一 Map；Combiner 必调用；推测执行保证外部 Exactly-Once；S3 强一致等于多对象原子 rename。

## 核对与验证范围

- 已以 Apache 3.4.3 官方指南、固定 release 源码核对本文机制，重点区分概括性架构说明与具体方法/配置分支；历史版本仅用于明确标注的差异，AWS 来源是现行官方文档。
- 链接是阅读入口，不代表对所有调用链已完成形式化证明；硬件掉电保证、故障恢复的精确字节上界、真实集群 RTO/RPO 与调优收益不能由静态阅读推出。
- 本文不是运行实验报告：**未搭建 Hadoop 3.4.3 集群，未执行故障注入、cgroups 隔离测试、EC 重建压测或性能基准。** 部署前应取得有效配置、JVM/内核/挂载信息，并分别验证 NN/JN/ZK 分区、AM/RM/NM 失败、坏盘/坏块、短 EC 文件与输出提交。
- 文档验证关注题目数量与编号、星级降序、目录锚点、答案/追问、引用定义与链接可达性；不将 Markdown 检查称为 Hadoop 运行时正确性验证。

## 参考资料：版本化官方文档与固定源码

以下引用定义对应正文入口。Hadoop 源码 URL 固定为 `rel/release-3.4.3`；0.23.0 发布说明虽由 3.3.6 文档站承载，内容是明确的历史 release notes，不用于证明 3.4.3 行为。

[release-343]: https://hadoop.apache.org/release/3.4.3.html
[release-300]: https://hadoop.apache.org/docs/r3.0.0/index.html
[release-023]: https://hadoop.apache.org/docs/r3.3.6/hadoop-project-dist/hadoop-common/release/0.23.0/RELEASENOTES.0.23.0.html
[federation-old]: https://hadoop.apache.org/docs/r0.23.11/hadoop-project-dist/hadoop-hdfs/Federation.html
[ha-210]: https://hadoop.apache.org/docs/r2.10.2/hadoop-project-dist/hadoop-hdfs/HDFSHighAvailabilityWithQJM.html
[yarn-default-210]: https://raw.githubusercontent.com/apache/hadoop/rel/release-2.10.2/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-common/src/main/resources/yarn-default.xml
[hdfs-design]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs/HdfsDesign.html
[ha-qjm]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs/HDFSHighAvailabilityWithQJM.html
[short-circuit]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs/ShortCircuitLocalReads.html
[ec-guide]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs/HDFSErasureCoding.html
[har-guide]: https://hadoop.apache.org/docs/r3.4.3/hadoop-archives/HadoopArchives.html
[viewfs-guide]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs/ViewFs.html
[rbf-guide]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs-rbf/HDFSRouterFederation.html
[hdfs-user]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs/HdfsUserGuide.html
[disk-balancer]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs/HDFSDiskbalancer.html
[dn-admin]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs/HdfsDataNodeAdminGuide.html
[snapshot-guide]: https://hadoop.apache.org/docs/r3.4.3/hadoop-project-dist/hadoop-hdfs/HdfsSnapshots.html
[yarn-architecture]: https://hadoop.apache.org/docs/r3.4.3/hadoop-yarn/hadoop-yarn-site/YARN.html
[capacity]: https://hadoop.apache.org/docs/r3.4.3/hadoop-yarn/hadoop-yarn-site/CapacityScheduler.html
[fair]: https://hadoop.apache.org/docs/r3.4.3/hadoop-yarn/hadoop-yarn-site/FairScheduler.html
[cgroups-guide]: https://hadoop.apache.org/docs/r3.4.3/hadoop-yarn/hadoop-yarn-site/NodeManagerCgroups.html
[cgroups-memory]: https://hadoop.apache.org/docs/r3.4.3/hadoop-yarn/hadoop-yarn-site/NodeManagerCGroupsMemory.html
[node-labels]: https://hadoop.apache.org/docs/r3.4.3/hadoop-yarn/hadoop-yarn-site/NodeLabel.html
[rm-ha]: https://hadoop.apache.org/docs/r3.4.3/hadoop-yarn/hadoop-yarn-site/ResourceManagerHA.html
[rm-restart]: https://hadoop.apache.org/docs/r3.4.3/hadoop-yarn/hadoop-yarn-site/ResourceManagerRestart.html
[nm-guide]: https://hadoop.apache.org/docs/r3.4.3/hadoop-yarn/hadoop-yarn-site/NodeManager.html
[mr-tutorial]: https://hadoop.apache.org/docs/r3.4.3/hadoop-mapreduce-client/hadoop-mapreduce-client-core/MapReduceTutorial.html
[mr-default]: https://hadoop.apache.org/docs/r3.4.3/hadoop-mapreduce-client/hadoop-mapreduce-client-core/mapred-default.xml
[reducer-api]: https://hadoop.apache.org/docs/r3.4.3/api/org/apache/hadoop/mapreduce/Reducer.html
[s3-consistency]: https://docs.aws.amazon.com/AmazonS3/latest/userguide/Welcome.html#ConsistencyModel
[s3a-guide]: https://hadoop.apache.org/docs/r3.4.3/hadoop-aws/tools/hadoop-aws/index.html
[s3a-committers]: https://hadoop.apache.org/docs/r3.4.3/hadoop-aws/tools/hadoop-aws/committer_architecture.html
[s3-rename]: https://docs.aws.amazon.com/AmazonS3/latest/API/API_RenameObject.html

[src-output]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs-client/src/main/java/org/apache/hadoop/hdfs/DFSOutputStream.java
[src-streamer]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs-client/src/main/java/org/apache/hadoop/hdfs/DataStreamer.java
[src-receiver]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/datanode/BlockReceiver.java
[src-image]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/namenode/FSImage.java
[src-edits]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/namenode/FSEditLog.java
[src-image-proto]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/proto/fsimage.proto
[src-checkpoint]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/namenode/ha/StandbyCheckpointer.java
[src-qjm]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/qjournal/client/QuorumJournalManager.java
[src-journal]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/qjournal/server/Journal.java
[src-zkfc]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-common-project/hadoop-common/src/main/java/org/apache/hadoop/ha/ZKFailoverController.java
[src-elector]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-common-project/hadoop-common/src/main/java/org/apache/hadoop/ha/ActiveStandbyElector.java
[src-input]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs-client/src/main/java/org/apache/hadoop/hdfs/DFSInputStream.java
[src-dn-manager]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/blockmanagement/DatanodeManager.java
[src-local-reader]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs-client/src/main/java/org/apache/hadoop/hdfs/client/impl/BlockReaderLocal.java
[src-placement]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/blockmanagement/BlockPlacementPolicyDefault.java
[src-checksum]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-common-project/hadoop-common/src/main/java/org/apache/hadoop/util/DataChecksum.java
[src-scanner]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/datanode/VolumeScanner.java
[src-block-manager]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/blockmanagement/BlockManager.java
[src-lease]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/namenode/LeaseManager.java
[src-namesystem]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/namenode/FSNamesystem.java
[src-block-recovery]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/datanode/BlockRecoveryWorker.java
[src-striped-output]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs-client/src/main/java/org/apache/hadoop/hdfs/DFSStripedOutputStream.java
[src-striped-input]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs-client/src/main/java/org/apache/hadoop/hdfs/DFSStripedInputStream.java
[src-striped-util]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs-client/src/main/java/org/apache/hadoop/hdfs/util/StripedBlockUtil.java
[src-bp-actor]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/datanode/BPServiceActor.java
[src-safe-mode]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/blockmanagement/BlockManagerSafeMode.java
[src-har]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-common-project/hadoop-common/src/main/java/org/apache/hadoop/fs/HarFileSystem.java
[src-viewfs]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-common-project/hadoop-common/src/main/java/org/apache/hadoop/fs/viewfs/ViewFileSystem.java
[src-router-client]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs-rbf/src/main/java/org/apache/hadoop/hdfs/server/federation/router/RouterClientProtocol.java
[src-dataset]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/datanode/fsdataset/impl/FsDatasetImpl.java
[src-snapshots]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/namenode/snapshot/SnapshotManager.java
[src-snapshot-diffs]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/namenode/snapshot/DirectoryWithSnapshotFeature.java
[src-rename]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/java/org/apache/hadoop/hdfs/server/namenode/FSDirRenameOp.java
[hdfs-default]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-hdfs-project/hadoop-hdfs/src/main/resources/hdfs-default.xml

[src-am-protocol]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-api/src/main/java/org/apache/hadoop/yarn/api/ApplicationMasterProtocol.java
[src-am-service]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-resourcemanager/src/main/java/org/apache/hadoop/yarn/server/resourcemanager/ApplicationMasterService.java
[src-resource-tracker]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-resourcemanager/src/main/java/org/apache/hadoop/yarn/server/resourcemanager/ResourceTrackerService.java
[src-capacity-preemption]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-resourcemanager/src/main/java/org/apache/hadoop/yarn/server/resourcemanager/monitor/capacity/ProportionalCapacityPreemptionPolicy.java
[src-fair-preemption]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-resourcemanager/src/main/java/org/apache/hadoop/yarn/server/resourcemanager/scheduler/fair/FSPreemptionThread.java
[src-rm-app]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-resourcemanager/src/main/java/org/apache/hadoop/yarn/server/resourcemanager/rmapp/RMAppImpl.java
[src-rm-attempt]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-resourcemanager/src/main/java/org/apache/hadoop/yarn/server/resourcemanager/rmapp/attempt/RMAppAttemptImpl.java
[src-submission]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-api/src/main/java/org/apache/hadoop/yarn/api/records/ApplicationSubmissionContext.java
[src-cgroups-cpu]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-nodemanager/src/main/java/org/apache/hadoop/yarn/server/nodemanager/containermanager/linux/resources/CGroupsCpuResourceHandlerImpl.java
[src-cgroups-memory]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-nodemanager/src/main/java/org/apache/hadoop/yarn/server/nodemanager/containermanager/linux/resources/CGroupsMemoryResourceHandlerImpl.java
[src-resource-handlers]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-nodemanager/src/main/java/org/apache/hadoop/yarn/server/nodemanager/containermanager/linux/resources/ResourceHandlerModule.java
[src-resource-request]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-api/src/main/java/org/apache/hadoop/yarn/api/records/ResourceRequest.java
[src-locality-allocator]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-resourcemanager/src/main/java/org/apache/hadoop/yarn/server/resourcemanager/scheduler/capacity/allocator/RegularContainerAllocator.java
[src-rm-store]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-resourcemanager/src/main/java/org/apache/hadoop/yarn/server/resourcemanager/recovery/ZKRMStateStore.java
[src-recovered-launch]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-server/hadoop-yarn-server-nodemanager/src/main/java/org/apache/hadoop/yarn/server/nodemanager/containermanager/launcher/RecoveredContainerLaunch.java
[yarn-default]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-yarn-project/hadoop-yarn/hadoop-yarn-common/src/main/resources/yarn-default.xml

[src-map-task]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapred/MapTask.java
[src-map-file]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapred/MapOutputFile.java
[src-shuffle-handler]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-shuffle/src/main/java/org/apache/hadoop/mapred/ShuffleChannelHandler.java
[src-fetcher]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/task/reduce/Fetcher.java
[src-merge]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/task/reduce/MergeManagerImpl.java
[src-reduce-context]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/task/ReduceContextImpl.java
[src-file-input]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/lib/input/FileInputFormat.java
[src-line-reader]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/lib/input/LineRecordReader.java
[src-text-input]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/lib/input/TextInputFormat.java
[src-combine-input]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/lib/input/CombineFileInputFormat.java
[src-sequence-reader]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/lib/input/SequenceFileRecordReader.java
[src-secondary-sort]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-examples/src/main/java/org/apache/hadoop/examples/SecondarySort.java
[src-task-impl]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-app/src/main/java/org/apache/hadoop/mapreduce/v2/app/job/impl/TaskImpl.java
[src-mr-am]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-app/src/main/java/org/apache/hadoop/mapreduce/v2/app/MRAppMaster.java
[src-speculator]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-app/src/main/java/org/apache/hadoop/mapreduce/v2/app/speculate/DefaultSpeculator.java
[src-attempt-listener]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-app/src/main/java/org/apache/hadoop/mapred/TaskAttemptListenerImpl.java
[src-file-committer]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/lib/output/FileOutputCommitter.java
[src-job-impl]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-app/src/main/java/org/apache/hadoop/mapreduce/v2/app/job/impl/JobImpl.java
[src-container-launcher]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-app/src/main/java/org/apache/hadoop/mapreduce/v2/app/launcher/ContainerLauncherImpl.java
[src-ifile]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapred/IFile.java
[src-shuffle-scheduler]: https://raw.githubusercontent.com/apache/hadoop/rel/release-3.4.3/hadoop-mapreduce-project/hadoop-mapreduce-client/hadoop-mapreduce-client-core/src/main/java/org/apache/hadoop/mapreduce/task/reduce/ShuffleSchedulerImpl.java
