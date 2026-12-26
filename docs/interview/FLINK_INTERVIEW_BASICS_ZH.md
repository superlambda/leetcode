<!--
 Licensed to the Apache Software Foundation (ASF) under one or more
 contributor license agreements. See the NOTICE file distributed with
 this work for additional information regarding copyright ownership.
 The ASF licenses this file to You under the Apache License, Version 2.0
 (the "License"); you may not use this file except in compliance with
 the License. You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

 Unless required by applicable law or agreed to in writing, software
 distributed under the License is distributed on an "AS IS" BASIS,
 WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 See the License for the specific language governing permissions and
 limitations under the License.
-->

# Apache Flink 基础与底层原理面试题（20 题）

> 面向流处理、数据工程与分布式计算岗位，不绑定具体业务项目。重点回答“记录如何流动、状态如何组织、一致性切面如何建立、故障后从哪里恢复”，而不只是背诵 Exactly-Once、Watermark、RocksDB 等名词。

## 阅读约定

- **主体版本**：使用 **Flink 1.20.x 官方文档**，关键实现固定对照 **`release-1.20.3`** 源码。它是可复核的实现快照，**不代表当前最新稳定版本，也不是生产选型建议**。
- **跨版本口径**：Flink **2.0** 的 API 移除另行注明；历史 `SourceFunction`、`TwoPhaseCommitSinkFunction`、旧状态后端和 DataSet 只用于解释演进，不作为新代码的推荐入口。Connector 独立发版，其事务、重放和兼容能力必须查对应 Connector 版本。
- **Spark 对比**：以 **Spark 3.5.6** 官方文档为依据，区分传统 Spark Streaming、Structured Streaming 默认 Micro-batch 与受限的 Continuous Processing，避免“Spark 永远只能微批”的绝对表述。
- **排序口径**：按常见流处理技术面试中的预估出现频率降序排列；同星级内也按通常的考查顺序排列。星级是经验判断，**不是有统计样本支持的流行度排名**。
- **每题格式**：八条底层答案要点、一个追问，以及官方文档／源码引用。图表是答案的一部分；面试时可以先给一句话结论，再展开执行链路和正确性边界。
- **语义边界**：除特别注明外，讨论 Java DataStream 的 **STREAMING 执行模式**。BATCH 模式、Table/SQL 优化器和异步扩展不能无条件套用同一套执行细节。

### 先记住这些版本与概念边界

| 主题 | 本文 1.20.x 主体口径 | 容易混淆的边界 |
|---|---|---|
| Checkpoint | 要显式启用周期 Checkpoint；启用后默认一致性模式为 Exactly-Once | “支持 Checkpoint”不等于作业已经开启，也不等于任意 Sink 都获得端到端 Exactly-Once |
| Unaligned Checkpoint | `execution.checkpointing.unaligned.enabled` 在 1.20.3 默认 `false` | 2.0 核对的全局默认值也为 `false`；不能虚构一次普遍的“默认自动开启”变化 |
| 对齐超时 | `aligned-checkpoint-timeout` 默认 `0 ms`，只有启用 Unaligned 后才有相应意义 | `0` 不代表 Unaligned 已开启；启用后可从一开始使用 Unaligned，正超时可先尝试 Aligned |
| 状态后端 | `HashMapStateBackend`、`EmbeddedRocksDBStateBackend` 管理工作状态 | Checkpoint Storage 决定快照持久化位置；本地 RocksDB 目录不是可靠的远端 Checkpoint |
| 重启策略 | 开启 Checkpoint 且没有其他重启策略配置时，1.20 使用 Exponential Delay | 不照搬旧版本题库中“默认永远是 Fixed Delay”的结论 |
| State TTL | 1.20 DataStream State TTL 使用 Processing Time | 与事件时间窗口的 `allowedLateness`、Watermark 和业务数据保留期不是同一个机制 |
| Source/Sink | 推荐 FLIP-27 `Source` 与 SinkV2 | 2.0 移除了旧 `SourceFunction`、`SinkFunction`、Sink V1 的公开 API；内部保留类不是公开承诺 |
| DataSet | 1.20 已弃用，迁移到 DataStream 或 Table/SQL | 2.0 移除 DataSet 和 Scala DataStream/DataSet API；不是说 Flink 不再支持批处理 |
| State Processor | 1.20 推荐 DataStream 批执行下的 `SavepointReader`／`SavepointWriter` | 老的 DataSet／`Savepoint` 示例与新入口不能混用 |
| Savepoint | 用于显式状态管理；要区分普通触发和 stop-with-savepoint | 自 1.15 起，中间 Savepoint 不作为原运行作业的自动恢复点，也不提交外部副作用 |

依据：[Checkpoint 配置][ref-checkpointing]、[1.20.3 配置源码][ref-code-checkpoint-options]、[2.0 Checkpoint 文档][ref-checkpointing-2]、[状态后端][ref-state-backends]、[重启策略][ref-restart]、[2.0 发布说明][ref-release-2]。

## 题目索引

| 编号 | 预估流行度 | 题目 |
|---|---|---|
| 01 | ⭐⭐⭐⭐⭐ | [Checkpoint 如何实现分布式一致性快照？Aligned 与 Unaligned 有什么区别？](#q01) |
| 02 | ⭐⭐⭐⭐⭐ | [Flink 的 Exactly-Once 究竟保证什么？如何实现端到端一致性？](#q02) |
| 03 | ⭐⭐⭐⭐⭐ | [时间语义与 Watermark 如何工作？为什么多输入要取最小值？](#q03) |
| 04 | ⭐⭐⭐⭐⭐ | [窗口如何分配、触发与清理？Trigger、Evictor、迟到数据分别走什么路径？](#q04) |
| 05 | ⭐⭐⭐⭐⭐ | [Keyed State 与 Operator State 的存储、访问和恢复有什么区别？](#q05) |
| 06 | ⭐⭐⭐⭐⭐ | [HashMap 与 EmbeddedRocksDBStateBackend 的读写路径、快照代价有何本质区别？](#q06) |
| 07 | ⭐⭐⭐⭐⭐ | [Flink 与 Spark Streaming／Structured Streaming 的执行模型有什么根本区别？](#q07) |
| 08 | ⭐⭐⭐⭐ | [JobManager、TaskManager、Dispatcher、ResourceManager 如何分工？](#q08) |
| 09 | ⭐⭐⭐⭐ | [Checkpoint 与 Savepoint 有哪些区别？为什么恢复和升级不能只看文件格式？](#q09) |
| 10 | ⭐⭐⭐⭐ | [Flink 网络栈如何通过 Buffer 与 Credit-based Flow Control 传导反压？](#q10) |
| 11 | ⭐⭐⭐⭐ | [JobGraph 如何变成 ExecutionGraph？Slot、Slot Sharing、Operator Chain 如何协作？](#q11) |
| 12 | ⭐⭐⭐⭐ | [keyBy、rebalance、rescale、broadcast 如何分区？为什么会发生数据倾斜？](#q12) |
| 13 | ⭐⭐⭐⭐ | [KeyGroup 如何映射到并行实例？调整并行度时状态怎样重新分配？](#q13) |
| 14 | ⭐⭐⭐ | [任务失败后如何恢复？Failover、Restart Strategy 与 JobManager HA 有什么区别？](#q14) |
| 15 | ⭐⭐⭐ | [FLIP-27 Source 如何通过 SplitEnumerator、SourceReader 管理分片与恢复进度？](#q15) |
| 16 | ⭐⭐⭐ | [SinkV2 的 Writer、Committable、Committer 如何协作？提交失败怎样处理？](#q16) |
| 17 | ⭐⭐⭐ | [ProcessFunction、事件时间／处理时间 Timer 与 Mailbox 执行模型如何工作？](#q17) |
| 18 | ⭐⭐⭐ | [State TTL 如何清理状态？序列化与 Schema 变化为什么会影响恢复？](#q18) |
| 19 | ⭐⭐⭐ | [Standalone、YARN、Kubernetes 与 Session、Per-Job、Application 模式如何区分？](#q19) |
| 20 | ⭐⭐ | [Flink 如何实现流批统一？DataSet 退役与 State Processor API 演进有哪些边界？](#q20) |

---

<a id="q01"></a>

## 01. Checkpoint 如何实现分布式一致性快照？Aligned 与 Unaligned 有什么区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Checkpoint 是输入进度、算子状态及必要通道状态的同一一致性切面。** 不是“每台机器各自定时备份一份内存”：如果 Source 已记录读取到位置 100，而下游只保存了处理到 90 的状态，恢复后可能跳过 91–100。快照必须让输入位置与状态相互匹配，并在需要时保存两者之间尚未被处理的数据。
- **Flink 借用了 Chandy–Lamport 的 Marker／一致性切面思想，并针对数据流实现了 Barrier。** 带 Checkpoint ID 的 Barrier 沿记录使用的数据通道传播，把流划为快照前和快照后两部分。Aligned 通过阻塞已收到 Barrier 的通道建立切面，避免保存通道中的记录；Unaligned 则把必要的 in-flight 数据也保存。不能把二者都说成原始算法的逐字实现。
- **触发者是 JobMaster 管理的 `CheckpointCoordinator`，不是每个 TaskManager 自行决定。** 协调器分配 ID、建立 Pending Checkpoint、触发 Source 和相关协调器快照，并收集各执行实例的确认。Source 的可恢复位置、FLIP-27 Enumerator 的状态、各算子的状态句柄需要属于同一次 Checkpoint；普通下游 Task 随 Barrier 推进快照。
- **Aligned 的关键是“收到一个 Barrier 后，只暂停对应输入通道”。** 多输入算子继续消费其他尚未到达 Barrier 的通道；已对齐通道上的快照后记录不能先进入算子状态。所有需要参与的通道到齐后，算子建立状态快照、向下游转发 Barrier，再恢复这些通道。单输入或算子链内部没有同样的多通道等待成本。
- **状态切面建立与持久化上传是两个阶段。** 主执行线程完成必要的同步快照准备，使后续更新不会污染这次视图；后端可异步序列化和上传。上传成功后 Task 报告状态句柄，协调器在全部必要确认到齐、完成快照元数据持久化后把 Pending Checkpoint 变为 Completed Checkpoint。中途失败或超时的快照不能当作正常恢复点。
- **反压会把 Aligned 的等待放大，Unaligned 改变的是需要保存的内容。** 当某通道的 Barrier 被积压记录拖慢，其他输入的阻塞时间可能很长。Unaligned 不等待所有通道对齐才推进切面，而是保存算子状态以及恢复该切面所需的输入／输出缓冲数据；恢复时先重建通道状态并继续处理。它把一部分等待成本换成快照体积、存储 I/O 和恢复成本，不会让慢 Sink 或远端存储突然变快。
- **1.20.3 不能把 Unaligned 说成默认开启。** `unaligned.enabled=false`；`aligned-checkpoint-timeout=0 ms` 只有开启 Unaligned 后才有意义。可配置从开始使用 Unaligned，或先尝试 Aligned、达到配置阈值后切换。1.20 文档还要求 Unaligned 使用 Exactly-Once 模式且最大并发 Checkpoint 为 1；实际可用性要结合配置和执行拓扑核对。
- **要拆开观察快照耗时，而不是只盯一个总 Duration。** 触发到首个 Barrier 的延迟、对齐时间、同步快照准备、异步持久化、通道状态大小、超时与失败计数分别指向不同瓶颈。对齐慢时才可能从 Unaligned 获益；状态上传已经耗尽磁盘或对象存储带宽时，把更多通道数据加入快照反而可能更贵。

**简化时序**：

```text
CheckpointCoordinator：创建 checkpoint N，触发可快照的 Source／协调器
        │
        ▼
Source：保存可恢复输入位置，将 Barrier N 放入数据流
        │
        ├─ 输入 A：a1 → a2 → Barrier N → a3 → a4
        └─ 输入 B：b1 → b2 → b3 → Barrier N → b4
                           │
Aligned 算子：A 的 Barrier 先到 → 暂停 A → 继续消费 B 的快照前记录
             B 的 Barrier 到达 → 建立状态切面 → 转发 Barrier → 解除 A 阻塞
                           │
后端异步持久化 → 各 Task ACK 状态句柄 → 协调器完成 Checkpoint N
                           │
完成通知／恢复逻辑 → 事务型 Sink 提交与 N 对应的预提交事务
```

| 对比项 | Aligned | Unaligned |
|---|---|---|
| 多输入切面建立 | 等待相关输入 Barrier 对齐 | 保存必要通道状态，避免同样的对齐等待 |
| 保存内容 | 算子／协调器状态、输入位置等 | 前述状态加必要的 in-flight 通道数据 |
| 反压下典型成本 | Barrier 传播和输入对齐可能变慢 | 增加上传字节和恢复工作量 |
| 是否消除用户代码／存储瓶颈 | 否 | 否 |
| 内部一致性目标 | 可提供 Exactly-Once 状态恢复 | 可提供 Exactly-Once 状态恢复 |

**追问**：如果对齐时间很低，但异步快照耗时和上传字节数持续升高，开启 Unaligned 为什么未必能解决问题？

**核对资料**：[Checkpoint 文档][ref-checkpointing]、[反压下的 Checkpoint][ref-checkpoint-backpressure]、[`CheckpointCoordinator`][ref-code-checkpoint-coordinator]、[`SingleCheckpointBarrierHandler`][ref-code-barrier-handler]、[Checkpoint 配置源码][ref-code-checkpoint-options]。

---

<a id="q02"></a>

## 02. Flink 的 Exactly-Once 究竟保证什么？如何实现端到端一致性？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **内部 Exactly-Once 是恢复语义，不是每条记录物理上只运行一次。** 故障后，快照之后的记录可能再次进入算子；算子状态先回滚到一致性切面，因此重放不会把前一次未提交的状态更新再叠加一遍。日志打印、HTTP 调用和普通数据库 INSERT 不会自动随 Flink 状态一起回滚。
- **Source 必须能恢复与 Checkpoint 匹配的输入位置，并保留可重放的数据。** Kafka Offset、文件 Split 与读取位置等通常是 Source 状态的一部分。Source 读进不可恢复的内存队列、外部数据过早删除、或快照保存了尚未真正发出的记录之后的位置，都可能破坏端到端保证；Kafka Consumer Group 的提交 Offset 也不能代替 Flink 的状态快照。
- **Checkpoint 只协调其掌握的状态，外部系统需要额外的提交协议。** 普通 Sink 在处理记录时立即使结果对外可见，故障重放就可能造成重复。事务型 Sink 把某个 Checkpoint 周期内的写入放入外部事务或暂存文件，先准备提交，等快照完成后再正式提交，才把恢复边界与外部可见性对齐。
- **两阶段提交的顺序不能倒置。** 快照 N 的准备阶段先 flush 并预提交与 N 对应的事务，把事务句柄／Committable 写入可恢复状态，再转入后续周期。只有协调器确认 N 已完成之后，才提交 N 对应的结果；如果在 N 完成前就提交，故障恢复到更早快照时会重放已经可见的数据，Flink 无法替外部系统撤销它们。
- **“快照完成、外部提交还没完成”的窗口要求可恢复且幂等的提交。** 完成通知可能延迟，进程也可能在提交后、确认前崩溃。恢复逻辑必须能对已经准备好的事务继续提交，并识别“已经提交”的情况，而不是重复创建另一笔事务。事务超时、外部系统对事务恢复的限制和输入保留期都是保证的一部分。
- **SinkV2 的接口只提供协议框架，不会凭空赋予外部系统事务能力。** `Writer`、`Committable`、`Committer` 可以承载两阶段提交，但也可以用于其他交付语义。要检查具体 Connector 的 Delivery Guarantee、事务 ID／暂存路径、恢复与重试实现；历史 `TwoPhaseCommitSinkFunction` 能帮助理解协议，但 1.20 已弃用，2.0 不再提供旧 SinkFunction 的公开 API。
- **幂等写入也是一种端到端路径，但必须有稳定的去重身份与覆盖规则。** 使用业务事件 ID、确定性的主键、版本号或原子去重表，可让重放的物理写入只产生一次逻辑效果。不能把“用了 upsert”直接等同于 Exactly-Once：非确定性主键、旧事件覆盖新版本、非原子读后写，以及旁路的其他副作用都会留下漏洞。
- **Exactly-Once 不等于所有外部系统的全局原子事务。** 多个并行 Sink 事务、不同 Kafka 分区或多个不同 Sink 的结果，未必同时对观察者可见。Kafka 事务型结果通常还要求下游使用 `read_committed`；若同时写 Kafka 和数据库，需要明确跨系统一致性协议，不能靠一个 Flink Checkpoint 宣称两者原子提交。

| 故障位置 | Flink 侧应有的恢复状态 | 外部结果应如何处理 |
|---|---|---|
| 快照 N 尚未完成 | 恢复此前的 Completed Checkpoint | 不让 N 的未完成事务作为最终结果可见，重放必要输入 |
| N 完成，外部事务尚未提交 | 能恢复 N 的状态与待提交句柄 | 恢复后继续提交或确认提交状态 |
| 外部事务已提交，但确认丢失 | 可能再次尝试同一提交 | 幂等提交或识别 Already Committed |
| 非事务 Sink 已提前写出 | Flink 状态可回滚，外部写入不能自动回滚 | 必须另外提供幂等／去重，否则可能重复 |

**追问**：如果 Kafka Sink 已提交事务，但 TaskManager 在收到成功响应前宕机，恢复时怎样避免把这次结果丢掉或再写一份？

**核对资料**：[状态与一致性][ref-stateful-processing]、[容错教程][ref-fault-tolerance]、[SinkV2 接口文档][ref-sinks]、[`CommittingSinkWriter`][ref-code-committing-writer]、[`Committer`][ref-code-committer]、[历史两阶段 Sink][ref-code-two-phase-sink]。

---

<a id="q03"></a>

## 03. 时间语义与 Watermark 如何工作？为什么多输入要取最小值？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Event Time 来自事件，Processing Time 来自运行机器，Ingestion Time 是进入系统时赋予的时间。** Event Time 用于按照业务发生时间计算，能在重放时保持相同时间归属；Processing Time 用当前机器时钟触发，延迟与故障恢复会改变结果。Ingestion Time 是历史教材常见分类，1.20 新代码应通过时间戳和 `WatermarkStrategy` 明确实现所需策略，不照搬旧的全局 TimeCharacteristic 设置入口。
- **Watermark 是对事件时间进度的声明，不是“系统时间已过某个点”。** 时间戳为 t 的 Watermark 表示该输入按其策略认为不应再有正常的、时间戳不大于 t 的事件。迟到事件仍然可能到达；框架不会向业务数据源证明这个判断一定正确。乱序边界、源端时间戳质量与时钟偏差需要应用或 Connector 负责。
- **生成器先观察记录，再按策略输出进度。** 在 `BoundedOutOfOrdernessWatermarks` 的 1.20.3 实现中，周期输出使用 `maxObservedTimestamp - outOfOrdernessMillis - 1`。它依赖已经观察到的最大事件时间，而不是每隔一个周期把 Watermark 加上固定毫秒数；持续有数据但时间戳不前进，Watermark 也不会自然前进。
- **一个并行算子的输入进度取相关活跃输入的最小值。** 各物理输入通道、Source Split 输出以及多输入算子的进度需要合并；只有最慢的相关输入也推进了，算子才有理由认定这一段事件时间完整。若直接取最大值，快输入会让窗口先关闭，慢输入稍后到达的合法记录会被误判为迟到。
- **Watermark 只能单调推进，Idle 输入需要被显式识别。** 一个暂时没有数据的分区可能把最小值长期卡住；`withIdleness` 可在符合策略时把该输入标成 Idle，从活跃输入的最小值计算中排除。Idle 分区恢复后，其旧记录仍可能相对当前下游 Watermark 迟到；Idleness 是进度取舍，不是“保证该分区永远不会再来旧数据”。
- **Watermark 通过时间服务触发事件时间 Timer，再驱动窗口等算子。** 数据记录负责更新状态，Watermark 负责推进事件时间；到达某个 Timer 的阈值时执行回调。Processing Time Timer 使用机器时钟，不能用 Watermark 解释；一个 Processing Time 窗口也不因为源 Watermark 停滞而停止时间推进。
- **“记录时间戳小于 Watermark”不必然等于立刻丢弃。** 窗口还要看分配到哪个 Window、其清理线和 `allowedLateness`；窗口状态保留期间可继续产生迟到更新。过了清理线的记录可按窗口配置进入侧输出，或者被丢弃。普通 `ProcessFunction` 也不会因为时间戳较旧就被框架自动禁止处理。
- **Watermark Alignment 与 Checkpoint Barrier Alignment 完全不同。** 前者用于限制不同 Source／Split 事件时间进度差，减轻快速输入导致的下游状态膨胀，依赖 Source／Connector 支持。后者为快照建立一致性切面。一个约束事件时间推进，另一个约束快照前后记录的处理顺序，不能共用“开启对齐就不会迟到”的解释。

**多输入示例**：

```text
输入 A 当前 Watermark = 12:00:20
输入 B 当前 Watermark = 12:00:05
算子可推进到的 Watermark = 12:00:05，而不是 12:00:20

B 被正确标记为 Idle 后：暂不参与最小值，A 可推动算子继续前进
B 恢复并发送 11:59:58 的事件：该事件可能走窗口的迟到处理路径
```

| 机制 | 驱动来源 | 主要解决的问题 |
|---|---|---|
| Event Time | 记录中的业务时间戳 | 乱序与重放下的时间归属 |
| Processing Time | TaskManager 运行时钟 | 不等待事件时间完整性的实时定时逻辑 |
| Watermark | Source／生成器的事件时间进度声明 | 何时触发事件时间计算 |
| Idleness | 某输入长时间没有记录的检测策略 | 防止无数据输入永久拖住最小 Watermark |
| Watermark Alignment | 多个源进度差控制 | 限制快慢源差距与状态膨胀 |
| Barrier Alignment | Checkpoint Barrier 的到达情况 | 建立快照一致性切面 |

**追问**：一个 Kafka Topic 的某个分区连续十分钟没有消息，为什么其他分区仍有吞吐但事件时间窗口迟迟不输出？开启 Idleness 后又要接受什么正确性边界？

**核对资料**：[Watermark 生成与传播][ref-watermarks]、[状态流处理概念][ref-stateful-processing]、[`BoundedOutOfOrdernessWatermarks`][ref-code-bounded-watermarks]、[ProcessFunction 与 Timer][ref-process-function]。

---

<a id="q04"></a>

## 04. 窗口如何分配、触发与清理？Trigger、Evictor、迟到数据分别走什么路径？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **WindowAssigner 先回答“这条记录属于哪些窗口”，不是“何时计算结果”。** Tumbling 是不重叠固定窗口，Sliding 可能让一条记录进入多个重叠窗口，Session 按间隔合并活动区间，GlobalWindow 把记录放入一个逻辑窗口并需要自行定义触发／清理策略。时间窗口通常为 `[start, end)`，最大有效时间戳是 `end - 1`。
- **窗口内容通常按 Key 与 Window Namespace 组织成状态。** `keyBy` 后每个 Key 的窗口独立；`ReduceFunction`／`AggregateFunction` 可以增量更新小型 accumulator，而单独使用 `ProcessWindowFunction` 通常需要保留该窗口的元素。把两者组合可以同时获得增量聚合与窗口元信息，不能把所有窗口都解释成“把所有原始记录缓存到结束”。
- **Trigger 决定何时触发，Watermark 只是事件时间 Trigger 的输入。** `EventTimeTrigger` 为 `window.maxTimestamp()` 注册 Timer；Watermark 到达该时间后返回 FIRE。自定义 Trigger 还可以按计数或 Processing Time 提前触发。GlobalWindow 没有一个自然可用的普通结束时间，默认行为不会替你自动完成业务输出。
- **`FIRE`、`PURGE`、完整窗口清理必须分开。** FIRE 计算／发出结果，但不自动删除所有窗口状态；PURGE 清空窗口内容，不等于窗口生命周期和所有元信息结束。完整清理还需清除窗口内容、Trigger 状态、相关 Timer 及窗口函数的 per-window 状态等；不能因为使用了 PurgingTrigger 就假定没有任何残留状态。
- **`allowedLateness` 延长的是事件时间窗口的保留期，不是首次触发时间。** 1.20 默认值为 0；配置为正值时，窗口仍可在结束处首次 FIRE，但状态保留到 `window.maxTimestamp() + allowedLateness` 的清理线。默认 EventTimeTrigger 对清理前到达的迟到元素可再次 FIRE，结果因此可能是更新而不是一次性最终输出，Sink 必须理解这种语义。
- **迟到路径要看具体窗口是否仍能接纳记录。** `WindowOperator` 为记录分配 Window，跳过已经达到清理线的窗口；如果还能进入有效窗口，就更新内容并调用 Trigger。相关窗口均无法接纳时，再按配置处理迟到侧输出或丢弃。Sliding Window 中，一条记录可能对某个窗口太晚、对另一个窗口仍有效，不能用一条全局时间比较替代窗口级判断。
- **Evictor 决定在计算前后移除哪些已缓存元素，不等于 Trigger 或 TTL。** Evictor 需要看到窗口元素，因此配置它会阻止常规预聚合，增加缓存与扫描成本。即使输出平均值只需要 sum/count，加入按元素淘汰规则后也可能不能继续保持同样的常数大小 accumulator 路径。
- **Session 的合并同时涉及窗口、状态和 Trigger，而不仅是修改起止时间。** 新事件可能连接两个旧 Session，需要通过 MergingWindowAssigner 合并 Namespace／accumulator，并调用支持合并的 Trigger 逻辑，调整 Timer 和清理时间。自定义 Trigger 若不正确实现合并，可能留下旧 Timer、重复输出或漏掉最终结果。

**事件时间窗口示例**：窗口 `[0, 10000)`，`allowedLateness=5000 ms`，最大时间戳 `9999`，清理线 `14999`。

| 时间进度／事件 | 默认 EventTimeTrigger 的典型行为 |
|---|---|
| Watermark 仍小于 `9999` | 正常更新窗口状态，尚未按结束 Timer 触发 |
| Watermark 到达 `9999` | 首次 FIRE；因为仍在保留期内，不完整清理窗口 |
| Watermark 已为 `10000`，收到事件时间 `9500` 的记录 | 仍可进入该窗口，更新状态并再次 FIRE |
| Watermark 到达 `14999` | 执行窗口清理 |
| 清理后再收到事件时间 `9000` 的记录 | 该窗口已不能接纳，按迟到侧输出／丢弃策略处理 |

> 上表讨论默认事件时间 Trigger 与这一具体窗口；自定义 Trigger、合并窗口和多个窗口归属可以改变细节。`allowedLateness=0` 时，首次结束触发与清理可能在同一个事件时间 Timer 回调中完成。

**追问**：为什么允许迟到五秒后，同一个窗口可能输出两次？如果下游只是追加 INSERT，怎样避免把更新结果重复计入？

**核对资料**：[窗口文档][ref-windows]、[`WindowOperator`][ref-code-window-operator]、[`EventTimeTrigger`][ref-code-event-trigger]、[状态访问][ref-state]。

---

<a id="q05"></a>

## 05. Keyed State 与 Operator State 的存储、访问和恢复有什么区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Keyed State 的隔离单位是 Key，Operator State 的分配单位是算子并行实例及其状态分片。** `keyBy` 让同一 Key 的记录到同一个负责它的 Subtask，状态 API 在 current key 上访问数据；Operator State 常用于非 Key 维度的分片清单、可恢复句柄等。Operator State 不是“全局所有算子共享的一块内存”。
- **Keyed State 实际还包含 State Name 和 Namespace。** 普通 ValueState 可以理解为某个状态名下的 `key → value`；窗口再加入 Window Namespace，Timer 也需要相应的 Key／Namespace。Heap 后端用状态表／映射组织它们，RocksDB 后端使用带 KeyGroup、Key、Namespace 等信息的序列化访问路径；不同后端实现同一逻辑状态接口。
- **State 对象是上下文相关的访问句柄，不是一份固定 Key 的值。** Runtime 在处理记录或 Timer 时设置 current key；同一个 ValueState 句柄对不同 Key 会读写不同数据。用户自己创建的普通 HashMap、静态变量或后台线程缓存，不会因为“放在算子里”就自动纳入 Managed Keyed State 的快照与重分配。
- **ValueState、ListState、MapState 等描述的是单个 Key 下的数据结构。** Keyed MapState 是“当前 Key 下的一张 Map”，不是所有 Key 的全局表；ReducingState／AggregatingState 使用增量归约保存结果，避免保留全部事件。State Descriptor 的名字、类型与 Serializer 是恢复协议的一部分，不只是 Java 变量名。
- **Keyed State 通过 KeyGroup 支持重新分配，而不是逐条 Key 做独立路由元数据。** `maxParallelism` 定义 KeyGroup 数，同一个 Key 稳定映射到同一个 KeyGroup，再由 KeyGroup 映射到当前并行实例。恢复或调并行度时，目标 Subtask 接收自己的 KeyGroup 范围；算法与持久化结构在第 13 题展开。
- **Operator ListState 必须明确 redistribution 语义。** 普通 ListState 的各元素可以在恢复到新并行度时重新分发；Union ListState 把所有旧并行实例的元素联合后提供给每个新实例，再由用户或 Connector 正确选择归属。Union 不是自动去重，也不是免费扩大容量：完整复制会放大内存与恢复开销。
- **Broadcast State 是复制的配置状态，不是普通 ListState 的别名。** `KeyedBroadcastProcessFunction` 等模式把规则流广播到各实例，通过 Broadcast State 保存规则，再在普通 Keyed 输入上应用。不同实例的多来源记录交错顺序可能不同，规则更新应具有确定性；广播副本本身不提供外部数据库式的全局并发事务。
- **Managed State、Raw State 与后端选择是不同维度。** Managed State 由 Flink 理解其 Serializer 和重分配结构，Raw State 则要求用户更自行负责二进制格式等。选择 EmbeddedRocksDBStateBackend 主要改变 Keyed State 的工作存储；不能据此声称所有 Operator State、普通 Java 变量和 Source Enumerator 状态都存进同一个 RocksDB 数据库。

| 状态类型 | 逻辑归属 | 改变并行度时的典型处理 | 常见误解 |
|---|---|---|---|
| Keyed Value/List/Map State | Key ＋ State Name ＋ Namespace | 按 KeyGroup 分配给目标 Subtask | 把 Keyed MapState 当成全局 Map |
| Operator ListState | 算子状态中的列表分片 | 列表元素重新分发 | 以为每个新实例都获得全部旧列表 |
| Operator Union ListState | 算子列表的联合视图 | 每个新实例得到联合列表，再正确选择归属 | 以为 Union 会自动处理重复或所有权 |
| Broadcast State | 每个实例上的规则／配置副本 | 恢复复制状态，并保持更新逻辑确定性 | 以为它是带全局事务的共享数据库 |
| 普通字段／静态变量 | 某个进程中的应用对象 | 不自动成为 Managed State | 以为 Java 对象会被自动快照和迁移 |

**追问**：把 Kafka 分区清单放进 Union ListState 后，扩容时为什么不能让每个新 Subtask 直接消费得到的全部清单？

**核对资料**：[Keyed／Operator／Broadcast State][ref-state]、[状态流处理概念][ref-stateful-processing]、[`KeyGroupRangeAssignment`][ref-code-key-groups]、[广播状态模式][ref-broadcast-state]。

---

<a id="q06"></a>

## 06. HashMap 与 EmbeddedRocksDBStateBackend 的读写路径、快照代价有何本质区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **先区分 State Backend 和 Checkpoint Storage。** State Backend 决定运行中的状态放在哪里、如何读写和建立快照；Checkpoint Storage 决定快照字节与元数据保存到哪里。HashMap 与 RocksDB 都可以把 Checkpoint 写到可靠文件系统或对象存储。配置本地 RocksDB 目录并不会自动得到跨机器容错，单个 TaskManager 的磁盘丢失后仍需远端恢复点。
- **HashMap 的 Keyed State 工作集在 JVM Heap 中，访问通常是对象级状态表读写。** 它避免每次常规读写都通过 JNI 和完整 Key／Value 序列化路径，适合能够放进内存、低延迟访问频繁的状态。代价是对象开销、GC 与堆容量边界；“序列化后状态只有几 GB”不意味着其 Java 对象工作集也只占同样大小。
- **HashMap 的全量 Checkpoint 不等于主线程同步把全部状态上传完。** 1.20.3 的 Heap 后端使用支持异步快照的 Copy-on-write 状态结构；同步阶段准备一致性视图，后续异步阶段序列化快照并写入 Checkpoint Storage。快照期间的更新可能触发复制和额外内存／CPU 开销，且每次仍需物化全量 Keyed State，不能把“异步”理解为“没有成本”。
- **EmbeddedRocksDB 的 Keyed State 经过序列化、JNI 和本地 LSM-Tree。** Key 编码包含 KeyGroup、当前 Key 与 Namespace 等信息，状态按相应 Column Family 等结构存放；读写涉及 MemTable、SST、Block Cache 和 Compaction。它能把大量工作状态放到本地磁盘与 Native Memory 中，但每次访问的序列化、JNI、磁盘／缓存开销与 Heap 路径不同。
- **本地 WAL 与 Flink Checkpoint 不是同一条恢复链。** 1.20.3 的 RocksDB 资源配置默认关闭 WAL，Flink 依靠一致性快照和 Source 重放恢复作业，而不是把 RocksDB WAL 当成端到端事件日志。Managed Memory 可帮助约束 RocksDB 的缓存和写缓冲；本地磁盘带宽、Compaction 与 Native Memory 压力仍然需要单独监控。
- **增量 Checkpoint 的关键是不可变 SST 与共享状态句柄复用，不宜笼统称为“SST 内容哈希去重”。** `RocksIncrementalSnapshotStrategy` 基于 RocksDB 本地快照资源，识别可以从已确认快照复用的 SST 文件／状态句柄，上传不能复用的文件以及必要的元数据。第一次快照或 Compaction 产生大量新 SST 时，上传量可能很大；这是文件级复用，不是把用户写入记录逐条做内容去重。
- **“这次只上传增量”不代表恢复时只读这些增量字节。** 一个快照包含恢复其完整状态所需的共享／私有文件句柄；恢复可能下载许多先前上传的 SST，而不是仅取最近一次新增文件。共享文件由引用关系和生命周期管理保护，不能随意删除某个看似旧的文件。恢复到新并行度还可能需要对 KeyGroup 范围重新组织，成本不等于简单拷贝最后一次增量。
- **选后端要同时看访问延迟、工作集、快照与恢复，而非只看状态总量。** Heap 常在小／中等工作集上读写快，但全量快照和 GC 可能成为瓶颈；RocksDB 更能承载大状态，但有序列化、缓存、Compaction 和本地磁盘成本。Operator State 不因为选择 RocksDB Keyed Backend 就全部进入 RocksDB；Native／Canonical Savepoint 的迁移边界也要另行检查。

| 维度 | HashMapStateBackend | EmbeddedRocksDBStateBackend |
|---|---|---|
| Keyed State 工作存储 | JVM Heap 对象与状态表 | Native Memory ＋ 本地 RocksDB 文件 |
| 常规读写路径 | 对象级状态访问 | 序列化／JNI／LSM-Tree 访问 |
| 容量主要边界 | Heap、对象开销与 GC | Native Memory、本地磁盘及 I/O |
| 常见 Checkpoint 物化 | 全量；可异步序列化和上传 | 全量或启用文件级增量复用 |
| 增量成本波动 | 不是同一 SST 复用路径 | Compaction／新 SST 会改变上传量 |
| 远端容错状态 | 仍依赖可靠 Checkpoint Storage | 同样依赖可靠 Checkpoint Storage |
| 不能由此推断的结论 | “全程同步上传” | “所有状态都在磁盘／每次增量都很小” |

**追问**：RocksDB 某次 Checkpoint 的新增上传量很小，为什么这个快照在新机器上的恢复仍可能很慢？

**核对资料**：[状态后端][ref-state-backends]、[Checkpoint 存储][ref-checkpoint-storage]、[`HeapSnapshotStrategy`][ref-code-heap-snapshot]、[`CopyOnWriteStateTable`][ref-code-cow-state]、[`RocksIncrementalSnapshotStrategy`][ref-code-rocks-incremental]、[`RocksDBResourceContainer`][ref-code-rocks-resources]、[`RocksDBValueState`][ref-code-rocks-value]。

---

<a id="q07"></a>

## 07. Flink 与 Spark Streaming／Structured Streaming 的执行模型有什么根本区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Flink 的 STREAMING 模式是长期运行的连续数据流。** 算子 Task 持续存在，记录到达后推进用户计算和状态；不是为每个时间片重新提交一次普通批 Job。网络传输仍会使用 Buffer 和批量发送，用户也可能做批量 Sink 写入，但这些局部缓冲不等于全图按 Micro-batch 组织执行。
- **传统 Spark Streaming 的 DStream 本质上是一串按时间区间划分的 RDD。** 每个 RDD 包含某个批次的数据，DStream 转换落实为对应 RDD 的转换，再由 Spark 调度执行。延迟因此受到批次形成、任务调度和批次完成时间影响；不是只把 Flink 的 Task 换成另一种名字。
- **Structured Streaming 是基于增量表的高级模型，默认执行仍是 Micro-batch。** 引擎按 Trigger 确定某次输入 Offset 范围，生成并执行这一批的增量计算，维护状态和输出提交记录。Dataset／DataFrame 与 SQL 模型不自动说明执行粒度；逻辑上“流式查询”与物理上“逐条连续处理”是不同维度。
- **不能说 Spark 3.5.6 完全没有连续处理。** Structured Streaming 提供 Continuous Processing，但该模式的操作、Source 和 Sink 支持范围有限，例如不能直接套用普通流聚合的全部能力，且其容错语义是 At-Least-Once。面试比较时必须先声明讨论默认 Micro-batch，不能把一个受限执行模式当成默认模式或全部能力的替代。
- **两者的低延迟／高吞吐权衡来自不同执行与提交边界。** Flink 可以在不等整个微批完成的情况下推进记录与 Timer；Micro-batch 可摊薄某些批计算成本，并依托 Spark 批引擎优化。反压、窗口等待、远端 Sink、快照和状态访问仍会主导实际性能，不能给出脱离负载的“Flink 一定更快”或“Spark 一定吞吐更高”。
- **状态管理不能简单区分成“Flink 有状态，Spark 无状态”。** Flink 用 Keyed State、Operator State 和一致性快照；Structured Streaming 的聚合、去重、Join 等维护版本化 State Store，并通过查询 Checkpoint 恢复进度。Spark 3.5.6 也可配置 RocksDB State Store，不能把 RocksDB 说成 Flink 独有能力。
- **两者的端到端语义都受 Source／Sink 约束。** Flink 将输入位置、状态和事务型 Sink 提交与 Checkpoint 协调；Structured Streaming Micro-batch 跟踪 Offset／批次进度，并要求输出能正确处理重放。自定义 `foreachBatch` 等外部写入仍需按稳定批次身份做幂等／去重；仅开启引擎 Checkpoint 都不能让任意 HTTP 请求变成 Exactly-Once。
- **流批统一是 API 与执行策略的组合，不是只有一种运行方式。** Flink DataStream 可对有界输入采用 BATCH 模式与不同的调度／恢复优化；Spark 在统一 Dataset／SQL 模型下支持批与增量查询。应比较同类查询、时间语义、状态规模、Connector、容错配置与操作复杂度，而不是仅按“流式品牌”和“批式品牌”分类。

| 维度 | Flink DataStream STREAMING | Spark Streaming DStream | Structured Streaming 默认模式 |
|---|---|---|---|
| 主要执行粒度 | 持续运行的 Task，记录驱动 | 按时间片组织的 RDD 批次 | Trigger 驱动的 Micro-batch |
| 主要编程抽象 | DataStream、Keyed State、Timer | DStream／RDD 转换 | 增量表、Dataset／DataFrame／SQL |
| 状态管理 | Managed State ＋ Checkpoint | 状态转换与相应恢复机制 | State Store ＋ Offset／提交进度 |
| 事件时间处理 | Watermark、窗口、事件时间 Timer | 需区分旧 API 能力与应用实现 | Watermark 与受支持的状态操作 |
| 外部一致性 | 取决于重放与 Sink 协议 | 取决于输入和输出实现 | 同样取决于重放与 Sink 实现 |
| 必须补充的版本边界 | 另有 BATCH 执行模式 | 传统 API，不与 Structured Streaming 混用 | 3.5.6 另有受限 Continuous Processing |

**追问**：为什么不能从“Structured Streaming 默认微批”推出“它不支持大状态、RocksDB 或端到端 Exactly-Once”？

**核对资料**：[Flink 状态流处理][ref-stateful-processing]、[Flink 执行模式][ref-execution-mode]、[Spark 3.5.6 DStream 文档][ref-spark-streaming]、[Spark 3.5.6 Structured Streaming 文档][ref-spark-structured]。

---

<a id="q08"></a>

## 08. JobManager、TaskManager、Dispatcher、ResourceManager 如何分工？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **JobManager 是控制面角色集合，不应机械理解成一个只负责调度的 Java 对象。** 典型部署中包括 Dispatcher、ResourceManager 和每个 Job 的 JobMaster 等组件，具体进程与生命周期由部署模式决定。Session 集群中的多个 Job 可以各有 JobMaster；“只有一个 JobManager 进程”不等于“只有一个 Job”。
- **Dispatcher 接收提交并管理作业生命周期入口。** 客户端通常准备用户程序／JobGraph，通过集群入口提交；Dispatcher 为作业启动对应 JobMaster，并与 REST／Web 展示等协作。在 Application 模式中，用户 `main` 的执行位置改变，不能把所有 JobGraph 生成都断言为发生在用户笔记本。
- **JobMaster 负责一份 Job 的执行协调。** 它管理 ExecutionGraph、调度与失败恢复，向 SlotPool 等资源协作组件获取可执行资源，并持有该 Job 的 CheckpointCoordinator。多个 Job 的状态快照不是由一个全局 Checkpoint ID 自动组成跨作业事务。
- **ResourceManager 管理集群资源和 TaskManager 注册，不执行每条业务记录。** 它协调可用 Slot／资源请求；在 YARN 或 Native Kubernetes 等主动资源管理模式下，可与资源提供方协作申请／释放 TaskManager。Standalone 则依赖预先启动的 TaskManager，不能默认认为 ResourceManager 能凭空新增机器。
- **TaskManager 的运行时组件通常称 TaskExecutor，承载真正的数据面 Task。** 它向控制面注册、报告资源，运行用户函数与算子链，维护本地状态和网络输入／输出。一个 TaskManager 可有多个 Slot、多个 Task 及网络／快照等辅助线程；TaskManager、Slot、Task、Operator 不是一一对应关系。
- **正常记录主要在 TaskManager 之间或算子链内部流动，不经过 JobMaster 中转。** 数据跨机器交换经网络 Result Partition／Input Channel，链内调用可直接完成。控制面的 RPC、心跳、Checkpoint 确认和 Source Coordinator 事件，与逐条业务数据的传输路径不同。
- **Source／Sink 的协调工作可能跨控制面与数据面。** FLIP-27 SplitEnumerator 通常由 Source Coordinator 在 JobManager 侧管理，SourceReader 在 Task 中取数；Sink Writer／Committer 承担输出协议。把所有 Source 行为都放到 TaskManager 或所有 Connector 状态都放到 JobManager，都无法解释分片协调与恢复。
- **高可用不只是给 JobManager 多起一个进程。** 要有 Leader Election、可恢复的作业／快照元数据和可靠状态存储，恢复后重新建立执行实例与资源关系；旧 Leader 的消息还需通过 fencing 等机制失效。Kubernetes 能重启 Pod，不代表自动恢复了一份正确的 Flink 作业状态。

**典型控制面／数据面示意**：

```text
客户端／Application main
          │ 提交作业
          ▼
     Dispatcher ───────────── ResourceManager ─── 资源提供方
          │                         │               YARN／K8s／预置资源
          ▼                         │ 注册、Slot 协调
  JobMaster（每个 Job）               ▼
    ├─ ExecutionGraph        TaskManager A  ⇄  TaskManager B
    ├─ 调度／恢复              Task／状态         Task／状态
    └─ CheckpointCoordinator       数据通道（不是经 JobMaster 中转）
```

**追问**：一个 Session 集群里同时有三个作业，Dispatcher、JobMaster 和 TaskManager 的数量与对应关系应怎样解释？

**核对资料**：[Flink 架构][ref-architecture]、[部署模式总览][ref-deployment]、[Source API][ref-sources]、[HA 总览][ref-ha]。

---

<a id="q09"></a>

## 09. Checkpoint 与 Savepoint 有哪些区别？为什么恢复和升级不能只看文件格式？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **两者都能保存一致性状态，但管理目的与生命周期不同。** 周期 Checkpoint 主要服务自动故障恢复，由运行时保留／清理策略管理；Savepoint 主要服务显式停止、升级、迁移、调并行度和状态加工，由操作者管理。外部化 Checkpoint 可以保留并用于手动恢复，因此“Checkpoint 一定不能迁移、Savepoint 才能恢复”也不准确。
- **Savepoint 不是用户在各机器随意拷贝的一组文件。** 它同样需要作业运行时建立一致性切面和状态快照；常规 Savepoint 使用对齐的快照语义，不能直接把“开启了 Unaligned Checkpoint”推断为任意 Savepoint 也会采用同样通道快照路径。触发和持久化仍可能受输入／状态大小和存储性能影响。
- **Canonical 与 Native 格式回答的是状态表示与成本，不回答所有兼容问题。** Canonical 提供较统一的状态表示，有利于支持范围内的跨后端迁移；Native 可利用后端原生快照格式改善成本。实际恢复还要核对后端、版本、状态类型与 Serializer，不能认为任意 Native 文件可被另一种后端无条件读取。
- **Operator UID 是把旧状态匹配到新图的重要身份。** 在需要长期维护有状态作业时，为关键算子设置稳定 UID，避免仅依赖可能随拓扑变化的自动生成 ID。State Name、Key 类型、Namespace 和 Serializer 也必须匹配；`allowNonRestoredState` 允许丢弃未匹配状态，不是自动转换错误 Schema 的工具。
- **调并行度与改 `maxParallelism` 不是同一件事。** 在保持 KeyGroup 布局兼容的前提下，可以把已有 KeyGroup 分配给新的并行实例；随意改 Keyed Operator 的 `maxParallelism` 则改变 Key→KeyGroup 映射和恢复契约。涉及重新编码或 Schema 变化时，应显式设计并验证状态迁移，而非只修改启动参数。
- **普通中间 Savepoint 与 stop-with-savepoint 的完成语义不同。** 自 1.15 起，继续运行时触发的中间 Savepoint 不作为原作业的自动恢复点，也不提交外部副作用；它仍可用于显式启动／恢复其他运行，但可能形成有外部事务风险的分叉。不能把“文件创建成功”当成原作业 Sink 已提交到同一业务边界。
- **停止时是否 drain 会改变事件时间语义。** stop-with-savepoint 可用于一致性停止；启用 drain 时，推进到 MAX_WATERMARK 可触发并结束尚未完成的事件时间窗口／Timer。升级后还要处理后续输入，因而 drain 不是无害的清理开关；需要评估已经输出／清空的窗口状态和新运行的时间范围。
- **恢复文件的所有权与完整引用关系必须保留。** CLAIM／NO_CLAIM 等恢复模式影响谁能接管／删除恢复文件以及后续快照是否能复用共享状态；NO_CLAIM 下尤其要考虑重新物化成本。备份时必须保留元数据引用的实际状态文件，不能只复制一个 `_metadata`，也不能未经所有权分析就删除“旧”的 SST 或目录。

| 对比项 | 周期 Checkpoint | Savepoint |
|---|---|---|
| 主要用途 | 自动故障恢复 | 显式状态管理、停止／升级／迁移 |
| 触发与管理 | 运行时周期触发，按保留策略管理 | 操作者显式触发并管理生命周期 |
| 是否可以手动恢复 | 保留且满足恢复条件时可以 | 满足兼容条件时可以 |
| 常见成本优化 | 可使用增量、Unaligned 等受支持路径 | 区分 Canonical／Native 与停止语义 |
| 外部副作用 | Completed Checkpoint 可驱动对应提交协议 | 中间 Savepoint 不等于一次外部提交通知 |
| 兼容关键 | Operator 身份、状态结构、后端、版本 | 同样需要这些条件，不由文件名保证 |

**追问**：升级时只改了一个 `map` 的位置，却发现状态无法映射；为什么一个完整 Savepoint 文件仍不能保证恢复成功？

**核对资料**：[Savepoint 文档][ref-savepoints]、[1.20.3 Savepoint 原始文档及警告][ref-code-savepoint-doc]、[Checkpoint／Savepoint 对比][ref-checkpoint-vs-savepoint]、[Schema 演进][ref-schema-evolution]、[State Processor API][ref-state-processor]。

---

<a id="q10"></a>

## 10. Flink 网络栈如何通过 Buffer 与 Credit-based Flow Control 传导反压？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **跨 Task 的交换由 Result Partition／Subpartition 与 Input Channel 连接。** 上游写出序列化记录，下游消费其输入通道；跨 TaskManager 通常通过 Netty，位于同一 TaskManager 的不同 Task 可走本地输入通道，算子链内部则可直接调用。不能把每个 Operator 边都当成一次 TCP 传输。
- **网络内存是有限 Buffer 资源，不是无限消息队列。** 全局 NetworkBufferPool 提供内存段，各任务／分区使用自己的 Buffer Pool；记录被序列化并填入 Buffer，缓冲满或按刷新策略发送。大记录可能跨多个 Buffer，低流量时还要考虑 Buffer Timeout 等延迟／吞吐权衡。
- **Credit 反映下游能接收数据 Buffer 的能力，而不是机器 CPU 的额度。** 接收端 RemoteInputChannel／BufferManager 管理其可用 Buffer，包括通道独占和可申请的浮动资源，向发送端报告可用 Credit。发送端的对应 Reader 用 Credit 判断能否继续发送数据 Buffer；不是每收到一个应用 ACK 才处理下一条记录。
- **下游消费并回收 Buffer 后，Credit 才能继续补充。** 当下游计算、状态访问或 Sink 很慢，Buffer 长期不能回收，上游可发送 Credit 被耗尽，待发送数据积压在有限输出缓冲中。输出 Buffer 耗尽后，上游 Task 无法持续写出，又减少对自己输入的消费，压力因此逐级传回 Source。
- **反压主要是限制速率，不是主动把正常记录丢掉。** Credit-based Flow Control 避免发送端持续淹没没有接收能力的下游；它不能代替容错，节点崩溃后仍依赖可重放 Source 与一致性状态恢复。用户自行丢弃、外部输入保留期耗尽、内存错误或未纳入恢复的队列，仍可能造成数据损失。
- **流控、交换模式与分区规则属于不同层。** Credit 约束通道发送能力；`keyBy`／`rebalance` 等选择记录去哪个下游；`StreamExchangeMode` 及结果分区类型决定流水消费还是阶段性／阻塞交换。BATCH 可通过可复用的中间结果拆阶段，不能把某个 Exchange Mode 枚举解释为“关闭反压”或“固定网络 Buffer 配额”。
- **Barrier／事件与数据 Buffer 的处理有专门规则，不能用普通记录模型概括。** Aligned 的 Barrier 传播仍可能受积压和任务忙碌影响；Unaligned 使用优先 Barrier／通道状态等机制减少相关等待。Credit 通常约束数据 Buffer，不等于所有控制事件都必须消耗同一种额度；也不意味着控制事件绕过全部用户代码和同步快照瓶颈。
- **定位时从有压力的上游追到真正忙碌的下游，并看每个 Subtask。** `backPressuredTimeMsPerSecond` 表示因输出 Buffer 不可用而反压的时间，`busyTimeMsPerSecond` 与 `idleTimeMsPerSecond` 帮助区分忙计算和等输入。平均值会掩盖单 Key 倾斜；还应看 Sink 延迟、状态读写、GC、磁盘／网络和 Checkpoint 各阶段，不能把上游标红直接当成上游 CPU 不够。

**传导链示意**：

```text
Sink 写入慢
    → 下游消费输入 Buffer 慢
    → 回收 Buffer／补充 Credit 慢
    → 上游通道不能继续发送足量数据 Buffer
    → 上游输出 Buffer 不足，Task 被反压
    → 上游减少消费自己的输入
    → 压力继续向 Source 方向传播
```

| 观测组合 | 可能的解释 | 还应检查什么 |
|---|---|---|
| 上游反压高，下游 Busy 高 | 下游计算或同步调用耗时 | 用户函数、状态访问、Sink 延迟 |
| 仅少数 Subtask Busy／反压高 | 分区不均或热点 Key | 各分区吞吐、Key 分布、慢分区 |
| 异步快照时间与磁盘压力高 | 快照／Compaction／存储争用 | 上传量、本地 I/O、共享资源 |
| 下游 Idle 高，Source 吞吐低 | 上游输入不足或 Source 受限 | 源端限流、分片数量、读取状态 |

**追问**：为什么给已经反压的上游增加并行度，可能既不能提高吞吐，还会增加网络 Buffer 和下游压力？

**核对资料**：[网络栈设计文章（历史背景）][ref-network-blog]、[1.20 反压监控][ref-backpressure-monitoring]、[`RemoteInputChannel`][ref-code-remote-input]、[`BufferManager`][ref-code-buffer-manager]、[`CreditBasedSequenceNumberingViewReader`][ref-code-credit-reader]、[`StreamExchangeMode`][ref-code-exchange-mode]。

---

<a id="q11"></a>

## 11. JobGraph 如何变成 ExecutionGraph？Slot、Slot Sharing、Operator Chain 如何协作？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **图的不同阶段回答不同问题。** 用户 DataStream Transformation 构成逻辑处理关系，生成 StreamGraph；`StreamingJobGraphGenerator` 决定算子链等细节并形成 JobGraph。JobGraph 描述待调度的 JobVertex 与数据交换关系，不是已经在各机器上运行的 Task 列表。
- **ExecutionGraph 把作业顶点展开为并行执行实例与尝试。** 一个 JobVertex 可以对应一条 Operator Chain；按 Parallelism 展开后形成相应 ExecutionVertex，每个实际运行尝试由 Execution 表示。故障后的新 Attempt 不等于新业务 Key 或新 Operator；图还描述中间结果、消费关系与调度所需状态。
- **Operator Chain 将满足条件的相邻算子放入同一个 Task。** 记录在链内可通过直接调用推进，减少线程切换、序列化和网络缓冲边界；通常由该 Task 的主执行线程／Mailbox 驱动多个算子。逻辑上保留各算子的身份和状态，不代表它们的 State Descriptor 或恢复身份被合并成一份无名状态。
- **可链条件不只是“两个算子都在同一台机器”。** 并行度匹配、Forward 连接、上下游 Chaining Strategy 和 Slot Sharing Group 等是重要条件；`keyBy` 的重分区、不同并行度、显式 `disableChaining`／`startNewChain` 等会形成边界。实现还有其他输入与链策略检查，列举几个条件不能当作完整充分条件。
- **Slot 是调度资源单位，不是固定的一条线程或一颗 CPU。** 一个 TaskManager 通常提供多个 Slot；Task 运行用户算子链，同时还可能有网络、异步 I/O、快照等辅助线程。Slot 的 CPU 资源声明用于资源匹配与调度，不提供操作系统级的每 Slot CPU 硬隔离；需要硬隔离时应看进程／容器的实际资源边界。
- **Slot Sharing 允许同一个 Job 的不同 Task 共用一个 Slot。** 例如 Source／Map 链与聚合／Sink 链可以属于同一个 Slot Sharing Group，填入同一物理 Slot 的不同逻辑使用位置。它减少资源碎片，不等于多个 Job 可以任意共享同一个 Job 的 Slot，也不等于把这些 Task 自动链成同一个线程。
- **典型资源估算按各 Slot Sharing Group 的最大并行度考虑，而不是把所有算子 Parallelism 相加。** 在常见固定并行度调度中，一组各阶段可以共享 Slot，通常按组内最大并行度估算；不同组分别需要资源。实际需求仍受调度器、资源 Profile、拓扑和部署配置影响，不能把这条估算当作适用于所有自适应／批调度的恒等式。
- **链和共享提高效率，也改变定位与隔离边界。** 链中一个阻塞用户调用会拖慢同 Task 的其他算子；同 TaskManager 的 Task 会争用 CPU、GC、磁盘和网络。拆链能改善独立观测或执行边界，却增加序列化／缓冲／调度成本；拆 Slot Sharing Group 也不等于获得独立机器。

**条件允许时的示例**：

```text
StreamGraph：Source(p=2) → Map(p=2) ─keyBy→ Aggregate(p=4) → Sink(p=4)

JobGraph：  Vertex A = [Source, Map]，p=2
                    │ HASH／网络交换边界
            Vertex B = [Aggregate, Sink]，p=4

ExecutionGraph：A 的 2 个并行实例 + B 的 4 个并行实例，以及各自 Execution Attempt

若两组 Task 属于同一 Slot Sharing Group：典型可按 4 个 Slot 估算
若使用不同 Slot Sharing Group：典型需分别考虑 2 + 4 个 Slot
```

> 示例假设链策略、输入结构、资源与调度条件均允许相应 Chaining／Sharing，不是仅凭这行 API 就能保证物理图完全相同。

**追问**：为什么一个并行度为 4 的作业可能只需要 4 个 Slot，却包含远多于 4 个逻辑 Operator 和线程？

**核对资料**：[架构、Slot 与算子链][ref-architecture]、[算子与 Chaining 控制][ref-operators]、[`StreamingJobGraphGenerator`][ref-code-job-graph]、[部署总览][ref-deployment]。

---

<a id="q12"></a>

## 12. keyBy、rebalance、rescale、broadcast 如何分区？为什么会发生数据倾斜？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **分区函数决定某条记录从哪个上游实例进入哪些下游实例。** 它影响网络连接、负载分布和状态归属，不直接决定状态后端、快照格式或资源申请。下游与上游同机、跨机、是否链起来，是进一步的物理执行选择。
- **`keyBy` 通过 KeyGroup 进行确定性 Key 分区。** 相同 Key 在同一并行度与兼容布局下落到负责同一 KeyGroup 的下游实例，因此可以维护隔离的 Keyed State。它不是对序列化字节做任意内容去重，也不是经典一致性哈希环；Hash 与 KeyGroup 分配算法见第 13 题。
- **`rebalance` 在每个上游到所有下游的范围内做轮询分发。** 可改善记录数量不均，但不会自动平衡每条记录的处理耗时或状态大小；它也不保留同一业务 Key 的归属。如果后面仍要按 Key 聚合，随后的 `keyBy` 会重新把该 Key 汇到同一负责实例。
- **`rescale` 采用局部连接范围的轮询，减少全连接交换。** 下游实例按点对点拓扑分组到相关上游，例如 2 个上游到 4 个下游时，每个上游可轮询发送到自己负责的两个下游。它是一种分区 API，不是“在线把作业 Parallelism 改掉”的控制命令；也不为业务 Key 提供 Keyed State 的同 Key 归属保证。
- **`broadcast` 把记录复制到所有相关下游实例。** 适合规模受控的规则／配置输入，通常配合 Broadcast State；网络与状态副本随下游数量增长。复制不是全局事务，多源输入的交错顺序也不必相同，应使用确定性的更新逻辑，而非假定所有实例看到完全相同的全局时间线。
- **`forward`、`shuffle`、`global` 也有不同边界。** Forward 是对应实例间传递，适用于匹配并行度的连接；Shuffle 随机选择下游；Global 汇到一个下游实例，天然存在单点吞吐边界。不能因为都可以在图中画成一根箭头，就认为它们的网络连接数和状态语义相同。
- **热点 Key 的负载不能靠给同一个 keyed 算子盲目扩容拆开。** 同一 Key 必须保持归属，某个 Key 占据大部分计算时仍可能集中在一个 Subtask。可考虑预聚合、业务可接受的分层／加盐聚合或拆分昂贵逻辑；但加盐会改变 Key 与状态模型，非结合／非交换计算以及顺序敏感逻辑不能随意拆解。
- **倾斜不仅是记录数倾斜。** 某些 Key 状态很大、某个输入分区非常慢、特定记录触发昂贵 RPC，都会形成 Subtask 级瓶颈。按实例查看输入速率、Busy／Backpressure、状态大小与处理延迟，再区分源分片不足、Key 热点、计算成本差异和网络／资源问题；STREAMING 下多输入交错也不提供全局记录顺序。

| 分区方式 | 记录去向 | 同业务 Key 固定归属 | 常见用途／代价 |
|---|---|---|---|
| `keyBy` | Key → KeyGroup → 负责实例 | 是，按相应布局 | Keyed State／聚合；可能有热点 Key |
| `rebalance` | 每个上游轮询全部下游 | 否 | 重平衡记录数，通常是全连接交换 |
| `rescale` | 每个上游轮询其局部下游集合 | 否 | 减少交换连接，受局部输入分布影响 |
| `broadcast` | 所有下游 | 每个实例收到副本 | 配置流；复制成本随并行度增长 |
| `shuffle` | 随机下游 | 否 | 随机分散，无 Keyed 归属保证 |
| `global` | 单个下游实例 | 全部集中 | 全局单点计算，吞吐受单实例限制 |

**追问**：一个 Key 占 80% 的事件，先加 `rebalance` 再做原来的 `keyBy`，为什么仍可能把 80% 的聚合工作放到同一个实例？

**核对资料**：[分区与算子文档][ref-operators]、[架构中的数据交换][ref-architecture]、[Broadcast State][ref-broadcast-state]、[`KeyGroupRangeAssignment`][ref-code-key-groups]。

---

<a id="q13"></a>

## 13. KeyGroup 如何映射到并行实例？调整并行度时状态怎样重新分配？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **KeyGroup 是 Keyed State 分配和恢复的稳定中间单位。** 设 KeyGroup 总数为 G，通常由对应 Keyed Operator 的 `maxParallelism` 决定；当前运行并行度为 P。把 Key 先映射到 G 个组、再分配给 P 个实例，避免为每个 Key 保存一个独立分区迁移表。
- **1.20.3 的 Key→KeyGroup 不是直接 `key.hashCode() % P`。** `KeyGroupRangeAssignment` 使用 `MathUtils.murmurHash(key.hashCode()) % G`；该混洗函数处理为适于分配的非负值。Key 类型的 hashCode／equals 和序列化语义要稳定，不能用会随进程变化的对象身份 Hash 作为长期 Key 的可靠定义。
- **KeyGroup→Subtask 的映射依赖当前 P，而不是重新改变 G。** 对 KeyGroup k，目标实例可写成 `floor(k * P / G)`；每个实例得到连续 KeyGroup 范围。因为先固定 Key→KeyGroup，调 P 时变化的是某组由谁负责，不是某个 Key 必须重新定义自己的分组身份。
- **可直接计算每个实例的范围。** 对实例 i，起始组为 `ceil(i * G / P)`，结束组为 `ceil((i + 1) * G / P) - 1`，实现使用等价的整数运算。前提是合法的 G／P 配置，且 P 不超过相应 Max Parallelism；组数分配均匀不代表 Key 数、状态量或计算成本均匀。
- **快照句柄记录 KeyGroup 相关范围或索引，恢复按目标范围选择状态。** Heap 快照可组织带 KeyGroup 边界的数据；RocksDB 使用包含 KeyGroup 编码的键空间及相应快照句柄。Runtime 根据新并行度把源状态分配给目标实例，再由后端读取／重建其负责范围，不是让所有实例都无限复制全量 Keyed State。
- **Timer 等 Keyed 运行时数据也要随对应 KeyGroup 恢复。** Keyed State 与按 Key 的 Timer 若分到不同实例，就无法继续正确触发逻辑。新的 Source／网络分区也必须把后续同 Key 的记录送到恢复该组的实例，状态迁移与记录路由不能分别采用两套不一致的 Hash 规则。
- **普通 rescale 保持 G，随意改 G 通常会破坏常规有状态恢复契约。** 同一个 Key 的分组可能变化，旧快照布局不再能按原规则直接解释。需要改变 Max Parallelism 或状态结构时，应研究支持范围内的显式状态迁移／State Processor 方案并验证结果；允许忽略未恢复状态不是无损迁移。
- **KeyGroup 迁移不是无停顿、零 I/O 的承诺。** 常见操作是生成兼容恢复点后以新的 Parallelism 启动／恢复；特定自适应调度模式另有支持。RocksDB SST 可能涉及多个目标范围、下载与重建／压缩，Heap 需要读取和重建对象；缩放时还要估算 Source 分片、网络连接、Slot 和恢复时间。

**示例：G 固定为 8，P 从 2 调整到 4**。

| KeyGroup | P=2 时负责实例 | P=4 时负责实例 |
|---|---|---|
| 0、1 | Subtask 0 | Subtask 0 |
| 2、3 | Subtask 0 | Subtask 1 |
| 4、5 | Subtask 1 | Subtask 2 |
| 6、7 | Subtask 1 | Subtask 3 |

```text
同一 Key 的 hashCode → Murmur 混洗 → KeyGroup 5

调并行度前：G=8、P=2，KeyGroup 5 属于 Subtask 1
调并行度后：G=8、P=4，KeyGroup 5 属于 Subtask 2
Key 的分组身份没有变化，变化的是该组的负责实例
```

**追问**：为什么把 Parallelism 从 4 改到 8 往往可以恢复，而把带 Keyed State 的 Max Parallelism 也从 128 改到 256 就不能简单保证恢复？

**核对资料**：[`KeyGroupRangeAssignment`][ref-code-key-groups]、[状态与重新分配][ref-state]、[Savepoint 恢复边界][ref-savepoints]、[State Processor API][ref-state-processor]。

---

<a id="q14"></a>

## 14. 任务失败后如何恢复？Failover、Restart Strategy 与 JobManager HA 有什么区别？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **先区分失败检测、重启范围、等待策略和状态恢复。** 用户异常、TaskManager 心跳丢失、结果分区不可用等让 Runtime 确认某次执行失败；Failover 决定哪些执行实例需要重新启动，Restart Strategy 决定是否重试／等待多久，状态恢复决定从哪里继续。一个参数不包办全部问题。
- **Pipelined Region Failover 关注互相依赖的流水任务。** 通过流水分区连接、必须一起运行的 Task 会形成相应区域；区域中故障可能要求区域内任务一起重启。可持久化的 Blocking 中间结果可能允许不同阶段分别恢复；若所需结果本身丢失，恢复范围还可能向上游扩大，不是只重启抛异常的那一个函数。
- **流式状态恢复通常选择最新可用的 Completed Checkpoint。** 重建状态后端、Operator／Coordinator 状态、Source 可恢复位置和 Timer；Unaligned 还需要重建相应通道状态。Pending／失败 Checkpoint 不能混作恢复点。Local Recovery 等可优化可用本地状态的读取，但不能取代可靠远端状态与一致性协议。
- **恢复后允许重放，不等于直接接着故障前的内存继续。** 快照之后的更新被丢弃并重算，因此状态内部可以保持 Exactly-Once；外部结果仍依赖事务／幂等提交。没有有效恢复点时，重启往往只能按初始 Source／状态配置重新初始化，不能宣称一定无损地从原来那条记录续跑。
- **Restart Strategy 处理重试节奏和放弃条件。** Fixed Delay、Failure Rate、Exponential Delay 等针对短暂异常与连续故障有不同的等待／限制规则。1.20 开启 Checkpoint 且没有其他策略配置时默认选择 Exponential Delay；配置可覆盖版本默认，不照搬旧题库的 Fixed Delay 默认结论。
- **重试策略不是业务错误修复器。** 确定性的坏记录、错误 Schema、无效凭证或容量长期不足，会在恢复后再次失败。指数退避可以减小外部系统雪崩压力，但真正解决仍需修正输入处理、权限、资源或业务逻辑；Exactly-Once 也不意味着一个永远失败的作业能取得进展。
- **JobManager HA 负责控制面的 Leader 与元数据恢复。** HA Service 持久化必要作业／快照元信息并进行 Leader Election，新的 JobMaster／控制组件根据这些信息恢复协调。实际状态字节仍要在可访问的可靠存储中；ZooKeeper／Kubernetes 等选主机制不等于替用户快照了所有 Task 内存。
- **容器重启、Task Failover 与端到端一致性是三层能力。** Kubernetes／YARN 可恢复进程或资源，Flink HA 与调度恢复运行图，Checkpoint 与 Connector 协议恢复计算和外部可见性。旧 Leader 的消息需要 fencing 防止过期协调，外部事务则还需 Connector 正确处理；单纯设置 Pod RestartPolicy 不能构成全链路 Exactly-Once。

| 机制 | 主要回答的问题 | 不自动保证什么 |
|---|---|---|
| 失败检测 | 某个执行实例／资源是否失效 | 业务事件已正确处理 |
| Failover Strategy | 哪些 Task／区域要重启 | 重试间隔与输出去重 |
| Restart Strategy | 是否重试、何时重试、何时放弃 | 坏记录自动修复 |
| Checkpoint 恢复 | 输入位置与状态从哪里重建 | 任意外部副作用回滚 |
| JobManager HA | 控制面 Leader 和元数据如何恢复 | 本地磁盘永不丢失 |
| 资源平台恢复 | 容器／进程／资源如何重建 | Flink 作业状态自动完整 |

**追问**：给 JobManager 配了 Kubernetes HA，也开启了指数退避，为什么普通数据库 INSERT Sink 仍可能在 TaskManager 故障后出现重复记录？

**核对资料**：[Task Failure Recovery／重启与 Failover][ref-restart]、[HA 总览][ref-ha]、[Checkpoint 文档][ref-checkpointing]、[执行模式与阶段恢复][ref-execution-mode]。

---

<a id="q15"></a>

## 15. FLIP-27 Source 如何通过 SplitEnumerator、SourceReader 管理分片与恢复进度？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **FLIP-27 将“发现／分配工作”与“真正取数”拆开。** `Source` 连接 Split、SplitEnumerator 和 SourceReader；Split 表示文件范围、日志分区或其他可分配输入单元。它统一支持有界与无界数据，不再把全部发现、线程管理与读取逻辑塞进一个旧 SourceFunction。
- **SplitEnumerator 通常由 JobManager 侧 Source Coordinator 管理。** Enumerator 发现输入分片、维护未分配或可重新分配的工作、响应 Reader 注册／请求，并协调分配。它不是逐条业务记录的中转器；实际大数据读取发生在 Reader 所在 Task。
- **SourceReader 在 TaskManager 的 SourceOperator 中消费分片。** Runtime 调用 `pollNext(ReaderOutput)`；返回 `MORE_AVAILABLE`、`NOTHING_AVAILABLE`、`END_OF_INPUT` 等状态来协作调度，`isAvailable` 等可用性机制帮助避免空转。pollNext 不应长时间阻塞主 Task，否则会拖住 Mailbox、Checkpoint 和其他运行时动作。
- **阻塞外部读取可以放到 Fetcher／SplitReader 线程，但要正确交接。** `SourceReaderBase` 提供常见的后台取数、队列、Split 状态与主线程协调框架；主执行路径再发出记录并更新可恢复进度。后台“已经取到”的位置与主线程“已经发给下游”的位置可能不同，不能随便快照预取队列末端 Offset。
- **Checkpoint 同时涉及 Enumerator 与 Reader 的状态。** Enumerator 快照记录其协调／分配所需信息，Reader 快照记录正在消费的 Split 与可恢复位置；同一次快照要把分片归属和已处理进度协调起来。分片状态、Enumerator 状态的 Serializer 也属于兼容协议，重启时并非只读取一个 Consumer Group Offset。
- **失败后的分片重新分配必须防止遗漏和错误重复。** Runtime／Enumerator 可把失败 Reader 的相关工作交回或重新分配，恢复 Reader 则从匹配快照的 Split 进度继续。具体已完成／已分配信息由 Connector 实现，不是所有分片清单简单广播给全部 Reader；重放仍由下游状态／Sink 协议保持语义。
- **Watermark、Split 完成与可用并行度也在 Source API 中协作。** Reader／Split 输出可以提供时间戳和 Watermark，结束或 Idle 的 Split 影响进度合并；Watermark Alignment 需要相应 Connector 能力。Source 并行度大于实际可并行分片数量时，某些 Reader 没有工作，不会自动把一个不可拆 Split 平均分成任意多份。
- **旧入口与新入口要按版本区分。** 1.20 的新代码通常使用 `env.fromSource(source, watermarkStrategy, name)`；旧 SourceFunction 已弃用，2.0 移除其公开 API。一个 Connector 是否支持 Exactly-Once、动态分片发现、分片级对齐或 Batch，仍要核对独立 Connector 版本和实现，不能只看它实现了 `Source` 接口。

**协调与读取示意**：

```text
JobManager：Source Coordinator → SplitEnumerator
                 │ 发现／分配 Split、协调快照
                 ├───────────────┐
                 ▼               ▼
TaskManager：SourceReader 0     SourceReader 1
               │                 │
          Fetcher／队列      Fetcher／队列
               │                 │
          pollNext 发出记录   pollNext 发出记录
               │                 │
        Reader Split 进度与 Enumerator 状态纳入匹配的 Checkpoint
```

**追问**：Fetcher 已预读到 Offset 1000，但主线程只发出到 900，为什么把 1000 直接写入恢复状态可能导致数据丢失？

**核对资料**：[FLIP-27 Source 文档][ref-sources]、[`SourceCoordinator`][ref-code-source-coordinator]、[`SourceReaderBase`][ref-code-source-reader]、[Watermark 与 Source 协作][ref-watermarks]、[2.0 API 移除][ref-release-2]。

---

<a id="q16"></a>

## 16. SinkV2 的 Writer、Committable、Committer 如何协作？提交失败怎样处理？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **SinkV2 将写入、可恢复状态和提交协议分成明确职责。** Writer 接收记录并写入缓冲、事务或暂存文件；StatefulSinkWriter 保存需要恢复的 Writer 状态；支持提交的 Writer 生成 Committable，由 Committer 完成外部提交。并非所有 Sink 都需要全部组件，也并非实现 Committer 就自动获得 Exactly-Once。
- **Committable 是“怎样完成提交”的可恢复描述，不必是全部原始输出记录。** 它可以是事务句柄、待发布文件的恢复信息或其他提交令牌；其 Serializer 必须能跨失败／恢复解释这些信息。Writer State 与 Committable 分别承载不同恢复责任，不能只留一个进程内对象引用就认为提交可以恢复。
- **1.20.3 的准备顺序是 `flush → prepareCommit → snapshotState`。** `CommittingSinkWriter` 明确要求 prepareCommit 在 flush 之后、StatefulSinkWriter.snapshotState 之前调用；SinkWriterOperator 在快照前处理这些动作并发出相应 Committable。flush 把缓冲推进到可准备阶段，不应被误写成“Checkpoint 前已经让外部事务正式可见”。
- **流式提交需要与对应 Checkpoint 的完成边界协调。** Committable 的消息携带 Checkpoint／Subtask 等归属信息，运行时收集相应提交集合；`CommitterOperator.notifyCheckpointComplete` 推进已完成边界并尝试提交。它可以覆盖先前尚未完成提交的结果，不能假定只有一次即时通知或按某个固定顺序收到全部消息。
- **提交要承受超时、部分成功和成功响应丢失。** CommitRequest 提供重试、更新后重试、已提交或失败等表达方式；Connector 必须让同一提交身份可被安全重试或核实。网络异常后盲目创建一份新的外部事务可能重复，直接吞掉异常当成功则可能丢结果，正确性取决于外部系统可提供的恢复协议。
- **Writer 与 Committer 的恢复职责必须闭合。** 恢复时不仅要还原输入／算子状态，还要处理与完成快照相对应的待提交事务，以及后续未完成周期的资源清理。事务 ID、文件路径或提交令牌要保持可识别；长期停机超过外部事务保留／超时范围，也可能使设计的恢复路径无法完成。
- **有界结束输入与流式周期 Checkpoint 是不同提交边界。** Unified Sink 可在 BATCH／End-of-Input 路径完成受支持的提交，不应依赖一个批模式不会发生的周期 CheckpointListener 回调。必须核对具体 Connector 的有界提交支持；把旧 Checkpoint 驱动 Sink 原封不动放入 BATCH 不能保证结果会正确发布。
- **新框架不取消端到端协议和多系统一致性边界。** Kafka 事务、文件发布、数据库幂等 Upsert 的原子性／可见性各不相同；不同并行 Writer 的提交也未必构成全局瞬时原子事务。1.20 推荐 SinkV2，旧 TwoPhaseCommitSinkFunction 只作为历史协议参考，2.0 的旧 SinkFunction／Sink V1 公开 API 移除需单独处理。

**流式事务型实现的逻辑时序**：

```text
Writer 接收记录 → 写当前周期事务／暂存数据
Checkpoint N 到来
    → flush
    → prepareCommit：形成可恢复 Committable
    → snapshotState：保存 Writer 所需恢复状态
    → Committable／提交状态与 N 的恢复边界协调
Checkpoint N 完成
    → Committer 提交 N 及需要补交的相应结果
响应丢失／进程失败
    → 恢复同一提交身份 → 安全重试／识别已经提交
```

**追问**：为什么 `prepareCommit()` 可以成功，但结果还不能被当作已提交？如果 Committer 只知道“RPC 超时”，应该如何区分需要重试与已经提交？

**核对资料**：[SinkV2 接口文档][ref-sinks]、[`SinkWriterOperator`][ref-code-sink-writer-operator]、[`CommittingSinkWriter`][ref-code-committing-writer]、[`StatefulSinkWriter`][ref-code-stateful-writer]、[`SupportsCommitter`][ref-code-supports-committer]、[`CommitterOperator`][ref-code-committer-operator]、[`Committer`][ref-code-committer]。

---

<a id="q17"></a>

## 17. ProcessFunction、事件时间／处理时间 Timer 与 Mailbox 执行模型如何工作？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **ProcessFunction 提供比普通 Map 更直接的运行时上下文。** 可以访问记录时间戳、当前 Watermark、侧输出以及受支持的状态／时间服务；按 Key 的 Timer 和 Keyed State 通常通过 KeyedProcessFunction／KeyedCoProcessFunction 使用。普通非 Keyed ProcessFunction 不能被当成自动拥有相同的按 Key 状态和定时器语义。
- **事件时间 Timer 由输入 Watermark 驱动，不靠机器时钟等待。** 注册时间戳 t 后，内部 Timer Service 在 Watermark 推进到对应阈值时触发回调；如果某输入拖住最小 Watermark，Timer 也可能迟迟不触发。它表达“事件时间进度已满足条件”，不是精确的现实时间闹钟。
- **处理时间 Timer 使用运行机器的 Processing Time Service。** 它适合不等待事件完整性的超时／早期反馈，但运行延迟、机器时钟与故障恢复会影响触发时刻。已过期的处理时间 Timer 在恢复启动后可能很快触发，不能用它承诺重放时得到完全相同的业务时间结果。
- **Timer 身份包含 Key、Namespace、时间戳及相应时间域。** 相同 Key／Namespace／时间戳的同类注册会去重，不是每次 register 都创建无限多个相同回调。触发前 Runtime 设定相应 current key，使 onTimer 能访问该 Key 的状态；窗口 Namespace 与普通 Keyed Process 的 Namespace 也应区分。
- **Timer 与 Keyed State 一起参与可恢复运行时状态。** 恢复时不仅重建用户计数器，也要重建尚未触发的 Timer 及其 KeyGroup 归属。Timer 的后端／优先队列实现可以因配置不同而变化；不能把 Timer 想成只存在于一个不可恢复的 ScheduledExecutor 里。
- **Mailbox 把记录处理与运行时动作协作到 Task 主执行路径。** 主线程执行默认数据处理动作，并处理队列中的控制／回调工作，使 Checkpoint、异步事件和定时动作与用户状态访问按运行时规则交接。网络和 Fetcher 线程可以准备输入，但不应绕过这套交接直接并发修改用户 Keyed State。
- **Mailbox 不意味着没有辅助线程，也不能拯救永不返回的用户函数。** 长时间同步 HTTP／数据库调用、阻塞 pollNext 或无限循环，会延迟主线程处理后续记录和运行时动作。Async I/O 等受支持机制可改善等待，但仍需正确完成回调／状态交接，不能随意在自己的线程中持有 current-key 句柄更新状态。
- **大量 Timer 本身会形成容量和触发尖峰。** 每 Key 一个毫秒级精细 Timer 可能带来大队列与快照成本；Watermark 大幅跳跃或恢复后处理过期 Timer 会形成批量回调压力。可按业务允许的粒度合并定时点、删除不再需要的 Timer，并让回调与副作用可恢复／幂等；合并时间戳也意味着接受更粗的时间语义。

| 对比项 | Event Time Timer | Processing Time Timer |
|---|---|---|
| STREAMING 中的驱动 | 输入 Watermark | 运行机器时钟／时间服务 |
| 无数据或最小 Watermark 不前进 | 可能不触发 | 时钟仍可推进 |
| 恢复边界 | 恢复 Timer 与事件时间处理状态 | 恢复 Timer，过期项可能很快触发 |
| 重放的时间语义 | 配合确定性时间戳／进度策略 | 不保证现实触发时间重现 |
| 是否等于外部副作用只发生一次 | 否 | 否 |

> 本题表格按 STREAMING 讨论。1.20 BATCH 中，事件时间和处理时间 Timer 的行为围绕有界输入结束，不能直接套用上述现实时间驱动解释；见第 20 题。

**追问**：为什么所有记录都已进入 Kafka，但事件时间 Timer 仍可能不触发？为什么一个已经注册的处理时间 Timer 会在恢复后立即形成回调尖峰？

**核对资料**：[ProcessFunction／Timer][ref-process-function]、[`InternalTimerServiceImpl`][ref-code-timer-service]、[`MailboxProcessor`][ref-code-mailbox]、[BATCH／STREAMING 时间边界][ref-execution-mode]。

---

<a id="q18"></a>

## 18. State TTL 如何清理状态？序列化与 Schema 变化为什么会影响恢复？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **TTL 是状态访问与清理策略，不是精确的业务删除定时器。** 1.20 DataStream State TTL 使用 Processing Time，在值／条目旁保存更新时间等信息，访问时根据策略判断过期。它与 Watermark、窗口 allowedLateness、Kafka 保留期和数据库合规删除承诺不同，不能拿来替代准确的事件时间到期逻辑。
- **更新策略与可见性策略决定实际语义。** 只在创建／写入时刷新 TTL，与读操作也刷新 TTL，会让频繁查询的状态存活时间不同；“过期后不返回”与“未实际清理前仍可返回”也有不同边界。读时续期还可能增加状态写入成本，不能只把 TTL 当成一个毫秒参数。
- **逻辑过期不等于字节当场从磁盘消失。** 访问时清理、Heap 的可配置增量清理、RocksDB Compaction Filter 等以不同节奏回收；完整快照清理可以排除过期项，但不会同样作用于所有增量快照路径，也不等于立刻清空在线工作状态。故障恢复与空闲状态还可能改变物理清理节奏。
- **TTL 自身有存储和 CPU 成本，并存在版本恢复限制。** 时间元信息增加 Heap 对象／序列化大小；1.20 文档明确常规恢复中无 TTL→有 TTL 或反向切换可产生兼容错误。TTL 配置本身不是 Checkpoint／Savepoint 的配置存档，恢复作业仍使用新运行中的配置；不能把“有完整快照”理解为任意切换 TTL 都安全。
- **缩短或拉长 TTL 可能改变数据意义，而不只是资源用量。** 先前按短 TTL 逻辑过期但尚未物理删除的数据，在改成长 TTL 后可能出现不期望的状态可见性；改短也可能提前丢掉计算所需历史。调整前要评估源端重放范围、业务状态保留窗口与迁移策略，而不是只观察快照能否反序列化。
- **恢复读取的是序列化协议，不是重新运行 Java 字段初始化。** State Descriptor、Key／Namespace 类型、Serializer 与 TypeSerializerSnapshot 等元信息帮助解释旧字节。改 State Name、Java 类结构或 Key 的语义，都可能使旧状态不再匹配；普通代码成功编译不代表历史状态可以恢复。
- **Serializer 兼容结果可能是直接兼容、需要迁移、使用重新配置的 Serializer 或不兼容。** 具体 POJO／Avro 及自定义 Serializer 的 Schema 演进有支持边界，后端也需要支持相应迁移路径。不能笼统宣称“加字段都没问题”“数字类型自动扩大一定能恢复”，或把 Kryo 对象图当成稳定的长期状态协议。
- **状态升级应是可验证的迁移流程。** 固定 Operator UID 与状态名字，保留代表性恢复点，验证新 Serializer／TTL／Key 规则及业务结果；不兼容时使用受支持的显式转换／State Processor 方案。恢复成功后还要核对 Timer、源进度与外部结果，不能只以“Job 已 Running”作为状态正确性的证据。

| 机制 | 主要控制对象 | 不能直接替代的机制 |
|---|---|---|
| State TTL | 状态条目过期／可见性／回收 | 事件时间窗口结束、精确外部删除 |
| allowedLateness | 事件时间窗口清理前的迟到接纳范围 | 所有 Keyed State 的统一 TTL |
| Watermark | 事件时间进度 | Processing Time TTL 时钟 |
| Serializer Snapshot | 旧状态字节的兼容／迁移判断 | 业务语义正确性检查 |
| Operator UID／State Name | 恢复身份匹配 | 自动 Schema 转换／数据补全 |

**追问**：把状态 TTL 从一天改成七天后，即使作业能启动，为什么仍可能出现不期望的旧状态？为什么给 POJO 加字段也不能跳过恢复测试？

**核对资料**：[State TTL 与限制][ref-state]、[Schema 演进][ref-schema-evolution]、[自定义序列化][ref-custom-serialization]、[State Processor API][ref-state-processor]。

---

<a id="q19"></a>

## 19. Standalone、YARN、Kubernetes 与 Session、Per-Job、Application 模式如何区分？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **资源提供方与部署模式是两条轴，STREAMING／BATCH 又是第三条轴。** Standalone／YARN／Kubernetes 主要描述进程与资源由谁部署／管理；Session／Per-Job／Application 描述集群生命周期、共享边界和 main 的执行位置。State Backend 是另外的状态轴，不应把“RocksDB Application Mode”当成一个唯一运行架构。
- **Standalone 通常依赖预先部署的 JobManager／TaskManager。** 外部脚本、服务管理或容器编排可以管理进程，但 Flink 自己的 Standalone ResourceManager 不默认拥有向一个集群资源平台申请任意新机器的能力。把 Flink 放进 Kubernetes 容器，也不必然等于使用 Native Kubernetes 资源管理。
- **YARN 将 Flink 资源生命周期与 Application／Container 协作。** Flink 的 YARN ResourceManager 与 Hadoop YARN 的同名 ResourceManager 属于不同系统层次；前者代表 Flink 协调需求，后者管理资源平台。JobManager、TaskManager 的资源启动与失败恢复仍需结合 Flink HA／Checkpoint，而不是只靠 YARN 重启 Container。
- **Native Kubernetes 让 Flink 与 Kubernetes API 协作管理相应资源。** 可通过原生部署模式管理 JobManager／TaskManager 及相关 Service／配置等，申请 TaskManager Pod 需要正确权限和资源配置；Flink Kubernetes Operator 则是在其上提供另一层应用生命周期／升级管理，不是所有 Native 部署都自动安装了 Operator。
- **Session 集群共享资源，生命周期独立于某个 Job。** 多个应用／作业提交到已运行集群，启动开销较低，但会共享 TaskManager、CPU、GC、磁盘与网络故障域；不同 Job 的 Slot 隔离不等于独立进程。典型 main 在客户端执行，产生 JobGraph 后提交，不与 Application Mode 的 main 位置混用。
- **Per-Job 表示专用作业集群，但在 1.20 已是历史／弃用模式。** 1.20 部署总览明确它仅由 YARN 支持，并已在 1.15 弃用，建议迁移到 Application Mode。不能把三种模式都列成所有资源提供方的无差别选项，尤其不能给 Native Kubernetes 编造同样的 Per-Job 支持矩阵。
- **Application Mode 在集群的 JobManager 侧执行用户 main，以应用为共享边界。** 一个 main 可以产生多个 Job，所以并非严格“一应用集群只能一个 Job”；该应用的 Job 共享应用集群生命周期。用户 jar／依赖和 main 会读取的文件路径／环境必须在集群侧可用，不能只在提交机器上存在。
- **隔离与伸缩要看实际资源边界和完整恢复链。** Application 可改善不同应用之间的故障隔离，但同应用任务仍可共享进程和磁盘；Parallelism、Slot 数、CPU／内存 Profile、KeyGroup 和 Source 分片需要共同估算。Kubernetes Pod 自动重建不等于 Flink 状态／事务已经恢复，升级则仍要设计 UID、Savepoint、HA 和兼容检查。

| 模式 | main 的典型执行位置 | 共享与生命周期 | 1.20 必须说明的边界 |
|---|---|---|---|
| Session | 客户端 | 预先运行集群，多个应用／Job 共享 | 作业隔离不等于独立 TaskManager |
| Per-Job | 客户端 | 一份 Job 的专用集群，随 Job 结束释放 | 仅 YARN，已弃用，不作为新部署推荐 |
| Application | 集群 JobManager 侧 | 一个应用中的 Job 共享专用应用集群 | main 可产生多个 Job，依赖需集群侧可用 |

**追问**：为什么从 YARN Session 切到 Kubernetes Application 后，用户 main 中读取提交机本地配置文件的代码可能失效？

**核对资料**：[部署模式总览][ref-deployment]、[YARN 文档][ref-yarn]、[Native Kubernetes][ref-native-kubernetes]、[HA 总览][ref-ha]、[架构与资源边界][ref-architecture]。

---

<a id="q20"></a>

## 20. Flink 如何实现流批统一？DataSet 退役与 State Processor API 演进有哪些边界？

**预估流行度**：⭐⭐

**标准答案要点**

- **统一 API 不意味着所有输入都使用同一执行策略。** DataStream 支持有界与无界数据，可配置 STREAMING、BATCH 或按有界性选择的 AUTOMATIC 等运行模式。只有结束边界已知的输入才能采用相应 BATCH 优化；一个有界文件输入也可以选择 STREAMING，不应仅凭 Source 名称推断运行模式。
- **BATCH 可以利用 Blocking／可复用中间结果与分阶段调度。** 不必像无界流水一样让所有相关阶段长期共同运行；某些失败可追溯到仍有有效中间结果的阶段，减少重算范围。实际调度器、结果分区和优化要看配置，不能认为只把 API 名字改成 DataStream 就自动使用连续流式执行。
- **1.20 BATCH 的 Keyed State 路径利用按 Key 分组／排序。** 按 Key 依次处理相关有界输入，一次可只保留当前 Key 所需状态，转到下一个 Key 后释放；配置的常规 Streaming State Backend 在该模式下被忽略。因而不能用 STREAMING RocksDB 工作集模型解释所有批状态，也不能假定所有记录按事件时间顺序到达。
- **事件时间与 Timer 的批执行语义围绕输入完成。** BATCH 不需要依靠持续的 WatermarkGenerator 猜测无界输入完整性；Key 的输入或非 Keyed 输入结束时可推进到 MAX_WATERMARK，用户 WatermarkAssigner／Generator 被忽略。1.20 文档也允许请求 Processing Time／注册相应 Timer，但它们同样在输入结束边界触发，不能当成实时作业中每过五秒的闹钟。
- **BATCH 故障恢复不采用常规流式周期 Checkpoint。** 它可重用有效中间结果并重算必要阶段，仍可使用相应 State API，但不依赖普通周期 CheckpointListener。需要输出提交时应检查 Unified Sink 的有界支持，不能把依赖流式 Checkpoint 的旧事务 Sink 配置机械搬过来。
- **DataSet 退役不等于批处理能力退役。** 1.20 已弃用 DataSet，推荐按查询／操作迁移到 DataStream 或 Table/SQL；2.0 移除 DataSet、Scala DataStream/DataSet 及旧 SourceFunction／SinkFunction／Sink V1 的公开 API。Java DataStream 与 Table/SQL 仍提供相应批／流能力，内部兼容类不能当成旧公开 API 继续使用。
- **State Processor API 是离线读取／构造／改写状态的工具，不是实时查询服务。** 1.20 推荐在 DataStream 的 BATCH 环境中使用 SavepointReader／SavepointWriter；老 `Savepoint`／DataSet 入口已弃用。它可用于初始化或迁移受支持状态，但还必须正确配置 Operator 身份、Key／Serializer、Max Parallelism 和输出恢复点，不能让代码自行猜测业务语义。
- **流批统一仍需检查顺序、时间、状态和提交边界。** BATCH 的多输入顺序与按 Key 完整处理可能不同于 STREAMING 的到达交错，Processing Time 也不可当作可重放业务时间。用 State Processor 修改一个 Savepoint 不能自动更新外部事务、补齐源端数据或证明新业务口径正确；应验证输入、状态、Timer 和外部结果的整体一致性。

| 维度 | STREAMING | 1.20 BATCH |
|---|---|---|
| 输入边界 | 可处理无界，也可处理有界输入 | 要求适用的有界输入 |
| 常见执行 | 长期流水、记录到达推进 | 可按阶段／Key 组织并利用完整输入 |
| Keyed State | 使用配置的 Streaming State Backend | 利用按 Key 分组／排序，忽略该常规后端配置 |
| Watermark | 生成器声明无界事件时间进度 | 以输入结束／Key 完成推进，忽略用户生成器 |
| Timer | Event Time 跟 Watermark，Processing Time 跟时钟 | 围绕输入结束触发，不复制实时等待语义 |
| 主要容错边界 | 一致性 Checkpoint 与输入重放 | 有效中间结果复用与必要阶段重算 |
| 输出提交 | 核对流式 Checkpoint 协议 | 核对 Unified Sink／End-of-Input 支持 |

**追问**：为什么用同一份 KeyedProcessFunction 跑 BATCH，不能期待它像 STREAMING 一样每五秒输出一次处理时间心跳？为什么升级到 Flink 2.0 后仍然可以做批处理？

**核对资料**：[执行模式与具体语义][ref-execution-mode]、[DataSet 迁移][ref-dataset-migration]、[2.0 发布说明][ref-release-2]、[State Processor 文档][ref-state-processor]、[`SavepointReader`][ref-code-savepoint-reader]、[`SavepointWriter`][ref-code-savepoint-writer]、[旧 `Savepoint` 入口][ref-code-savepoint-legacy]。

---

## 附录 A：20 条高频易错说法

| 编号 | 易错说法 | 更准确的表述 |
|---|---|---|
| 01 | Exactly-Once 就是每条记录只执行一次 | 故障后允许重放；一致状态回滚与外部提交协议让逻辑结果不重复 |
| 02 | 开启 Checkpoint 就让所有外部写入 Exactly-Once | 还需要可重放 Source、事务／幂等 Sink 和正确恢复协议 |
| 03 | Aligned 会暂停整个作业直到所有 Barrier 到齐 | 对齐发生在相关算子输入通道；已到 Barrier 的通道暂停，其他通道继续推进 |
| 04 | Unaligned 默认开启，且能消除所有反压 | 1.20.3 默认关闭；它用通道快照交换对齐等待，不消除慢 Sink／存储瓶颈 |
| 05 | HashMap 的快照全过程都同步阻塞上传 | 同步准备一致视图，后续可异步序列化／上传；仍有全量与 Copy-on-write 成本 |
| 06 | RocksDB 增量就是对 SST 内容做 Hash 去重 | 1.20.3 核心是不可变 SST 与共享状态句柄复用，不泛化为内容寻址存储 |
| 07 | 只上传 1 GB 增量，所以恢复也只读 1 GB | 恢复要取得完整状态所需的所有相关共享／私有文件 |
| 08 | 本地 RocksDB 磁盘就是持久化容错备份 | 工作状态与可靠远端 Checkpoint Storage 不同，本地磁盘丢失仍需恢复点 |
| 09 | Watermark 是当前系统时间 | 它是输入对事件时间进度的声明，依赖数据与生成策略 |
| 10 | 多输入 Watermark 取最大值会更快且更正确 | 要取相关活跃输入的最小进度，否则会错误地越过慢输入 |
| 11 | Idleness 保证恢复输入不会迟到 | 它解除无数据输入对最小进度的阻塞，恢复的旧事件仍可能迟到 |
| 12 | allowedLateness 是把首次窗口输出延后 | 它延长清理前接纳迟到记录的范围，首次触发仍可在窗口结束处发生 |
| 13 | FIRE 或 PURGE 都意味着彻底删除窗口 | FIRE、窗口内容 PURGE、完整状态／Timer／Trigger 清理是不同操作 |
| 14 | 选 RocksDB 后所有状态和普通字段都进入 RocksDB | 主要改变 Keyed State 路径，其他状态与普通对象各有管理边界 |
| 15 | 一个 Slot 就是一颗隔离 CPU 或一个线程 | Slot 是资源调度单位，不提供每 Slot 的操作系统级 CPU 硬隔离 |
| 16 | 给热点 Key 的算子加并行度会自动拆开这个 Key | 相同 Key 仍由一个负责实例处理；拆分需要改变可接受的计算／状态模型 |
| 17 | Parallelism 和 Max Parallelism 可以随意一起改 | 前者重新分配既有 KeyGroup，后者会改变 Key→KeyGroup 的恢复契约 |
| 18 | Savepoint 创建成功就代表外部事务已提交 | 中间 Savepoint 不代替原作业的自动恢复／外部提交通知；要区分停止语义 |
| 19 | Spark 不支持大状态、RocksDB 或连续处理 | Structured Streaming 有状态存储与可选 RocksDB；Continuous 有明确能力和语义限制 |
| 20 | DataSet 被移除意味着 Flink 不能处理批数据 | DataStream BATCH／Table/SQL 仍可处理有界数据，API 与执行语义需要分别迁移 |

## 附录 B：官方文档与源码阅读导航

> 源码入口均固定到 `release-1.20.3`；先读接口契约，再读运行时调用方，最后读后端资源与恢复路径。不要只凭一个方法名或旧博客推断当前默认值。

| 主题 | 推荐入口 | 阅读时应寻找的链路 |
|---|---|---|
| Checkpoint 触发／完成 | [Checkpoint 文档][ref-checkpointing]、[`CheckpointCoordinator`][ref-code-checkpoint-coordinator] | Pending → Task／Coordinator 快照 → ACK → Completed → 完成通知 |
| Barrier／Unaligned | [反压快照文档][ref-checkpoint-backpressure]、[`SingleCheckpointBarrierHandler`][ref-code-barrier-handler]、[配置源码][ref-code-checkpoint-options] | Barrier 到达、输入阻塞／恢复、通道状态、开关与限制 |
| Heap 状态快照 | [`HashMapStateBackend`][ref-code-hashmap-backend]、[`HeapKeyedStateBackendBuilder`][ref-code-heap-builder]、[`CopyOnWriteStateTable`][ref-code-cow-state]、[`HeapSnapshotStrategy`][ref-code-heap-snapshot] | 后端构建、异步快照选择、Copy-on-write 视图、持久化 |
| RocksDB 读写／快照 | [`RocksDBValueState`][ref-code-rocks-value]、[`RocksDBResourceContainer`][ref-code-rocks-resources]、[`RocksIncrementalSnapshotStrategy`][ref-code-rocks-incremental] | Key 序列化、JNI／WriteOptions、快照资源、SST 复用与句柄 |
| Watermark／窗口 | [Watermark 文档][ref-watermarks]、[`BoundedOutOfOrdernessWatermarks`][ref-code-bounded-watermarks]、[`WindowOperator`][ref-code-window-operator]、[`EventTimeTrigger`][ref-code-event-trigger] | 最大事件时间、进度推进、TriggerResult、迟到判断、清理 Timer |
| KeyGroup | [`KeyGroupRangeAssignment`][ref-code-key-groups]、[状态文档][ref-state] | Key Hash → KeyGroup → Subtask 范围，以及恢复分配 |
| 图／算子链 | [`StreamingJobGraphGenerator`][ref-code-job-graph]、[架构][ref-architecture]、[算子控制][ref-operators] | Chaining 条件、JobVertex 边界、Slot Sharing 与执行实例 |
| 网络／Credit | [`RemoteInputChannel`][ref-code-remote-input]、[`BufferManager`][ref-code-buffer-manager]、[`CreditBasedSequenceNumberingViewReader`][ref-code-credit-reader] | Buffer 可用性、Credit 通知／消费、下游回收与上游发送 |
| Source 分片恢复 | [Source 文档][ref-sources]、[`SourceCoordinator`][ref-code-source-coordinator]、[`SourceReaderBase`][ref-code-source-reader] | Enumerator、分配交接、Reader 发出进度与快照 |
| Sink 提交 | [`CommittingSinkWriter`][ref-code-committing-writer]、[`SinkWriterOperator`][ref-code-sink-writer-operator]、[`CommitterOperator`][ref-code-committer-operator]、[`Committer`][ref-code-committer] | flush → prepareCommit → snapshotState，完成通知、重试与恢复 |
| Timer／Mailbox | [ProcessFunction 文档][ref-process-function]、[`InternalTimerServiceImpl`][ref-code-timer-service]、[`MailboxProcessor`][ref-code-mailbox] | Key／Namespace Timer、Watermark／时钟推进、主线程交接 |
| 版本与状态迁移 | [2.0 说明][ref-release-2]、[Schema 演进][ref-schema-evolution]、[State Processor][ref-state-processor]、[`SavepointReader`][ref-code-savepoint-reader]、[`SavepointWriter`][ref-code-savepoint-writer] | 公开 API 边界、Serializer 兼容、离线状态转换与恢复 |

## 附录 C：面试回答的最小闭环

1. **先给结论和版本**：例如“按 Flink 1.20.3 解释，Unaligned 默认关闭”。
2. **沿记录路径讲机制**：从 Source 可恢复位置，经过分区／算子状态，到 Sink 提交。
3. **说清快照切面与可见性边界**：哪些字节或句柄由 Flink 保存，哪些结果由外部系统保证。
4. **插入一个故障窗口**：例如提交成功但响应丢失、预取进度领先已发出记录、KeyGroup 归属改变。
5. **给出验证与代价**：看哪些 Subtask／Checkpoint 指标，如何做恢复测试，改参数会增加哪些成本。

> 本文依据官方文档与源码核对，不是运行基准或生产验收报告；未在本仓库启动 Flink／Spark 集群进行故障注入或性能实验。示意图和资源数量例子用于解释机制，实际行为需结合完整配置、Connector 版本与物理执行图。

## 引用链接

### Flink 官方文档

[ref-checkpointing]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/fault-tolerance/checkpointing/
[ref-checkpointing-2]: https://nightlies.apache.org/flink/flink-docs-release-2.0/docs/dev/datastream/fault-tolerance/checkpointing/
[ref-checkpoint-backpressure]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/ops/state/checkpointing_under_backpressure/
[ref-stateful-processing]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/concepts/stateful-stream-processing/
[ref-fault-tolerance]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/learn-flink/fault_tolerance/
[ref-state]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/fault-tolerance/state/
[ref-broadcast-state]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/fault-tolerance/broadcast_state/
[ref-state-backends]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/ops/state/state_backends/
[ref-checkpoint-storage]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/ops/state/checkpoints/
[ref-watermarks]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/event-time/generating_watermarks/
[ref-windows]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/operators/windows/
[ref-process-function]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/operators/process_function/
[ref-architecture]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/concepts/flink-architecture/
[ref-operators]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/operators/overview/
[ref-backpressure-monitoring]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/ops/monitoring/back_pressure/
[ref-savepoints]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/ops/state/savepoints/
[ref-checkpoint-vs-savepoint]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/ops/state/checkpoints_vs_savepoints/
[ref-schema-evolution]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/fault-tolerance/serialization/schema_evolution/
[ref-custom-serialization]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/fault-tolerance/serialization/custom_serialization/
[ref-restart]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/ops/state/task_failure_recovery/
[ref-ha]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/deployment/ha/overview/
[ref-deployment]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/deployment/overview/
[ref-yarn]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/deployment/resource-providers/yarn/
[ref-native-kubernetes]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/deployment/resource-providers/native_kubernetes/
[ref-sources]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/sources/
[ref-sinks]: https://nightlies.apache.org/flink/flink-docs-release-1.20/api/java/org/apache/flink/api/connector/sink2/Sink.html
[ref-execution-mode]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/execution_mode/
[ref-dataset-migration]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/dev/datastream/dataset_migration/
[ref-state-processor]: https://nightlies.apache.org/flink/flink-docs-release-1.20/docs/libs/state_processor_api/
[ref-release-2]: https://nightlies.apache.org/flink/flink-docs-release-2.0/release-notes/flink-2.0/
[ref-network-blog]: https://flink.apache.org/2019/06/05/a-deep-dive-into-flinks-network-stack/

### 固定到 release-1.20.3 的源码

[ref-code-checkpoint-options]: https://github.com/apache/flink/blob/release-1.20.3/flink-core/src/main/java/org/apache/flink/configuration/CheckpointingOptions.java
[ref-code-checkpoint-coordinator]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/checkpoint/CheckpointCoordinator.java
[ref-code-barrier-handler]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/runtime/io/checkpointing/SingleCheckpointBarrierHandler.java
[ref-code-hashmap-backend]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/state/hashmap/HashMapStateBackend.java
[ref-code-heap-builder]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/state/heap/HeapKeyedStateBackendBuilder.java
[ref-code-heap-snapshot]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/state/heap/HeapSnapshotStrategy.java
[ref-code-cow-state]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/state/heap/CopyOnWriteStateTable.java
[ref-code-rocks-incremental]: https://github.com/apache/flink/blob/release-1.20.3/flink-state-backends/flink-statebackend-rocksdb/src/main/java/org/apache/flink/contrib/streaming/state/snapshot/RocksIncrementalSnapshotStrategy.java
[ref-code-rocks-resources]: https://github.com/apache/flink/blob/release-1.20.3/flink-state-backends/flink-statebackend-rocksdb/src/main/java/org/apache/flink/contrib/streaming/state/RocksDBResourceContainer.java
[ref-code-rocks-value]: https://github.com/apache/flink/blob/release-1.20.3/flink-state-backends/flink-statebackend-rocksdb/src/main/java/org/apache/flink/contrib/streaming/state/RocksDBValueState.java
[ref-code-bounded-watermarks]: https://github.com/apache/flink/blob/release-1.20.3/flink-core/src/main/java/org/apache/flink/api/common/eventtime/BoundedOutOfOrdernessWatermarks.java
[ref-code-window-operator]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/runtime/operators/windowing/WindowOperator.java
[ref-code-event-trigger]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/api/windowing/triggers/EventTimeTrigger.java
[ref-code-key-groups]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/state/KeyGroupRangeAssignment.java
[ref-code-job-graph]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/api/graph/StreamingJobGraphGenerator.java
[ref-code-remote-input]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/io/network/partition/consumer/RemoteInputChannel.java
[ref-code-buffer-manager]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/io/network/partition/consumer/BufferManager.java
[ref-code-credit-reader]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/io/network/netty/CreditBasedSequenceNumberingViewReader.java
[ref-code-exchange-mode]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/api/transformations/StreamExchangeMode.java
[ref-code-source-coordinator]: https://github.com/apache/flink/blob/release-1.20.3/flink-runtime/src/main/java/org/apache/flink/runtime/source/coordinator/SourceCoordinator.java
[ref-code-source-reader]: https://github.com/apache/flink/blob/release-1.20.3/flink-connectors/flink-connector-base/src/main/java/org/apache/flink/connector/base/source/reader/SourceReaderBase.java
[ref-code-committing-writer]: https://github.com/apache/flink/blob/release-1.20.3/flink-core/src/main/java/org/apache/flink/api/connector/sink2/CommittingSinkWriter.java
[ref-code-stateful-writer]: https://github.com/apache/flink/blob/release-1.20.3/flink-core/src/main/java/org/apache/flink/api/connector/sink2/StatefulSinkWriter.java
[ref-code-supports-committer]: https://github.com/apache/flink/blob/release-1.20.3/flink-core/src/main/java/org/apache/flink/api/connector/sink2/SupportsCommitter.java
[ref-code-committer]: https://github.com/apache/flink/blob/release-1.20.3/flink-core/src/main/java/org/apache/flink/api/connector/sink2/Committer.java
[ref-code-sink-writer-operator]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/runtime/operators/sink/SinkWriterOperator.java
[ref-code-committer-operator]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/runtime/operators/sink/CommitterOperator.java
[ref-code-two-phase-sink]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/api/functions/sink/TwoPhaseCommitSinkFunction.java
[ref-code-timer-service]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/api/operators/InternalTimerServiceImpl.java
[ref-code-mailbox]: https://github.com/apache/flink/blob/release-1.20.3/flink-streaming-java/src/main/java/org/apache/flink/streaming/runtime/tasks/mailbox/MailboxProcessor.java
[ref-code-savepoint-reader]: https://github.com/apache/flink/blob/release-1.20.3/flink-libraries/flink-state-processing-api/src/main/java/org/apache/flink/state/api/SavepointReader.java
[ref-code-savepoint-writer]: https://github.com/apache/flink/blob/release-1.20.3/flink-libraries/flink-state-processing-api/src/main/java/org/apache/flink/state/api/SavepointWriter.java
[ref-code-savepoint-legacy]: https://github.com/apache/flink/blob/release-1.20.3/flink-libraries/flink-state-processing-api/src/main/java/org/apache/flink/state/api/Savepoint.java
[ref-code-savepoint-doc]: https://github.com/apache/flink/blob/release-1.20.3/docs/content/docs/ops/state/savepoints.md

### Spark 对比依据

[ref-spark-streaming]: https://spark.apache.org/docs/3.5.6/streaming-programming-guide.html
[ref-spark-structured]: https://spark.apache.org/docs/3.5.6/structured-streaming-programming-guide.html
