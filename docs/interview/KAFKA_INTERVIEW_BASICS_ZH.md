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

# Kafka 基础与底层原理面试题（20 题）

> 面向 Kafka 基础与原理面试，不绑定任何具体业务项目。每题包含可直接组织面试回答的要点，以及用于区分“背过概念”和“理解机制”的追问。

## 阅读约定

- **排序口径**：按照通用技术面试中预估的高频程度从高到低排列，不按知识依赖顺序排列。星级是经验判断，不是基于公开题库抽样得到的统计结论；不同岗位、公司和面试官的偏好会有差异。
- **版本口径**：通用机制为主，源码核对基线为当前仓库 `gradle.properties` 中的 **`4.5.0-SNAPSHOT`**。这不是对最新稳定发行版的声明；涉及版本变化会单独说明，不把开发分支行为套用到所有历史版本。
- **消费者口径**：默认讨论普通 Consumer Group。经典组协议 `group.protocol=classic` 与新消费者组协议 `group.protocol=consumer` 会明确区分；不把 Share Group / Share Consumer 的共享消费语义套入普通消费组。
- **Offset 口径**：Offset 是分区内的逻辑位置，不是全局消息 ID，也不是文件字节位置。LEO、HW、事务 LSO 都作为边界值理解：例如 HW 为 101，表示复制提交边界之前的 Offset，即 `< 101` 的记录，满足相应的复制可见性条件。
- **术语口径**：本文 LSO 专指 **Last Stable Offset，事务稳定边界**；日志起始位置写作 `logStartOffset`，避免混淆。

## 题目索引

| 编号 | 题目 | 预估流行度 |
| --- | --- | --- |
| 01 | [核心架构：Topic、Partition、Broker、Offset](#q01) | ⭐⭐⭐⭐⭐ |
| 02 | [如何避免消息丢失：acks 与 min.insync.replicas](#q02) | ⭐⭐⭐⭐⭐ |
| 03 | [为什么快：顺序 I/O、Page Cache 与零拷贝](#q03) | ⭐⭐⭐⭐⭐ |
| 04 | [如何保证消息顺序](#q04) | ⭐⭐⭐⭐⭐ |
| 05 | [消费者组与分区分配](#q05) | ⭐⭐⭐⭐⭐ |
| 06 | [重复消息与三种投递语义](#q06) | ⭐⭐⭐⭐⭐ |
| 07 | [副本一致性：ISR、LEO 与 HW](#q07) | ⭐⭐⭐⭐⭐ |
| 08 | [Rebalance：Eager 与 Cooperative Sticky](#q08) | ⭐⭐⭐⭐⭐ |
| 09 | [位移提交与 __consumer_offsets](#q09) | ⭐⭐⭐⭐ |
| 10 | [Producer 发送路径、分区与批处理](#q10) | ⭐⭐⭐⭐ |
| 11 | [日志段与稀疏索引](#q11) | ⭐⭐⭐⭐ |
| 12 | [幂等 Producer：PID、Epoch 与 Sequence](#q12) | ⭐⭐⭐⭐ |
| 13 | [事务、两阶段提交与 Exactly-once](#q13) | ⭐⭐⭐⭐ |
| 14 | [故障恢复、Leader 选举与 Unclean Election](#q14) | ⭐⭐⭐⭐ |
| 15 | [分区数量与扩容的代价](#q15) | ⭐⭐⭐⭐ |
| 16 | [Pull 模型、长轮询与 Fetch](#q16) | ⭐⭐⭐ |
| 17 | [ZooKeeper 与 KRaft 的架构区别](#q17) | ⭐⭐⭐ |
| 18 | [保留策略、Log Compaction 与 Tombstone](#q18) | ⭐⭐⭐ |
| 19 | [Kafka、RabbitMQ 与 Pulsar 的机制对比](#q19) | ⭐⭐⭐ |
| 20 | [RecordBatch、批级压缩与控制记录](#q20) | ⭐⭐⭐ |

---

<a id="q01"></a>

## 01. Kafka 的核心架构是什么？Topic、Partition、Broker、Offset 分别解决什么问题？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Kafka 的核心是分区化、可复制的追加日志**。Producer 向日志追加记录，Consumer 按位置拉取并独立推进消费进度。读取一般不删除记录，因此同一份日志可以被多个消费组独立重放。
- **Topic 是逻辑分类，Partition 是有序日志与并行扩展的基本单元**。一个 Topic 可以有多个分区；消息顺序只在单个分区的日志序列中成立，不存在默认的跨分区全局顺序。
- **Broker 承载分区副本并处理数据请求**。一个分区的多个副本通常分布在不同 Broker 上，其中一个担任 Leader，其他是 Follower。普通生产请求写 Leader；Follower 通过 Fetch 拉取并追加数据，而不是由 Producer 同时写所有副本。
- **Offset 是分区内的逻辑地址**。它由分区日志分配，不是整个集群统一递增的编号。同一 Offset 出现在不同分区完全正常；压缩清理、事务控制记录等因素也使业务看到的 Offset 不保证连续。
- **分区副本数与分区数解决不同问题**。增加分区主要增加可分配的工作单元；增加副本主要提高容错能力，并消耗存储和复制带宽。3 个分区、每分区 3 副本，意味着 9 份分区副本，而不是 9 个独立的业务分区。
- **控制面与数据面分工不同**。Controller 管理分区领导权、Broker 状态和集群元数据；Group Coordinator 管理消费组成员与位移等状态；Transaction Coordinator 管理事务。它们不是“所有请求都经过”的单一总入口。
- **客户端缓存元数据并直连目标 Broker**。`bootstrap.servers` 是发现入口，不是全量请求代理。客户端获取分区 Leader 等元数据后直接发送请求；遇到领导权变化等错误再刷新元数据。

**追问方向**：一个 Topic 有 6 个分区、每分区 3 副本，同一个普通消费组启动 10 个消费者，最多有几个消费者能同时获得分区？为什么副本不会把这个上限变成 18？

---

<a id="q02"></a>

## 02. Kafka 如何避免消息丢失？acks、复制因子和 min.insync.replicas 应如何配合？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **先分清“发送成功”“复制提交”“业务处理完成”**。Producer 的异步 `send()` 返回不代表 Broker 已确认；Broker 确认不代表外部数据库已更新；Consumer 提交位移也不代表业务一定成功。可靠性要沿生产、复制、消费三段分别分析。
- **`acks=0`：不等待 Produce 响应**。客户端无法通过响应得知服务端是否追加成功，不能依赖该模式提供基于 Broker 确认的可靠重试；消息可能在网络或服务端故障时丢失。
- **`acks=1`：Leader 本地追加后即可确认**。这里通常只是写入本机文件系统缓存，不是等待 Follower，更不是每条执行 `fsync`。若 Leader 在复制前失效，新 Leader 可能没有该记录，即使 Producer 已经收到成功响应。
- **`acks=all`，即 `-1`：等待复制提交条件**。在正常稳定的 ISR 中，需要该记录被当前 ISR 的副本复制，使 Leader 的 HW 越过本次写入的末尾边界；还要满足最小 ISR 条件。它不是等待所有“配置副本”，也不是只数够任意多数派确认；ISR 可能在请求进行中变化，详见第 07 题。
- **`min.insync.replicas` 约束复制写入的安全下限**。在常见的 `replication.factor=3`、`min.insync.replicas=2`、`acks=all` 配置下，ISR 为 3 时等待当前 ISR 的复制条件；ISR 缩为 2 后仍可写；只剩 1 时不能继续成功确认这样的写入。它不是“最多等 2 份”或“只复制 2 份”。
- **不足与超时都要考虑“不确定结果”**。ISR 不足可在追加前拒绝，也可能在追加后返回 `NOT_ENOUGH_REPLICAS_AFTER_APPEND`；请求超时也可能是数据已经写入但响应丢失。因而“报错等于完全没写入”不成立，重试应与幂等生产结合。
- **可靠性配置仍有故障边界**。采用合适副本数、`acks=all`、合理最小 ISR、幂等与重试、禁用不安全选主，并在消费完成后提交位移，可以显著降低丢失风险。但副本都位于同一故障域、所有副本存储不可恢复、多个宿主机同时丢失尚未刷盘的数据等，不能靠一个参数绝对避免。
- **版本细节不能照搬旧教程**。当前核对源码将有效最小 ISR 限制为 `min(配置值, 当前分区副本数)`，且 ISR 低于有效最小值时暂停 HW 推进。历史版本对 HW 的处理存在差异；不要由“`acks=1` 本地追加成功”推导出当前版本一定立即对消费者可见，也不要把 `min.insync.replicas` 当成每次写入强制刷盘的开关。

**追问方向**：副本数为 3、`acks=all`，但 `min.insync.replicas=1`。当 ISR 只剩 Leader 时，为什么仍可能确认写入？此时再失去这个副本会怎样？

---

<a id="q03"></a>

## 03. Kafka 为什么吞吐量高？顺序 I/O、Page Cache、零拷贝各起什么作用？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **分区日志以追加为主**。同一个活动日志段主要在文件尾追加，避免对每条消息进行随机位置修改。对机械盘，这显著减少寻道；对 SSD，也有利于合并写入和大块 I/O。但多个分区并发访问、清理和追赶读取仍会产生混合 I/O，不能说 Kafka 的所有磁盘访问都是顺序的。
- **Page Cache 是关键缓冲与读缓存**。日志写入通常先进入 OS Page Cache，内核再按脏页策略异步回写。消费者若读取刚生产的数据，常可直接命中同一批缓存页，而不用先等物理磁盘写完再读回来。
- **复制替代不了所有持久化问题，但避免了逐消息同步刷盘的成本**。Kafka 的常规高吞吐路径依赖复制与批量 I/O，不在每条消息后等待所有磁盘 `fsync`。因此进程崩溃、操作系统崩溃和全部副本断电，不是相同的故障模型。
- **零拷贝主要优化文件到网络的发送路径**。正常明文 Fetch 路径可以通过 `FileChannel.transferTo()` 利用操作系统的 `sendfile` 等能力，减少“内核文件缓存 → 用户态缓冲 → 内核 socket 缓冲”的往返。它减少用户态拷贝与 CPU 消耗，不是说网卡、内存之间完全没有任何数据搬运。
- **零拷贝有条件**。标准 TLS 路径需要读取明文并通过 `SSLEngine` 加密，不能直接把明文文件按普通 sendfile 路径发送；消息格式转换、重新压缩等也可能改变快路径。因此“Kafka 在任何协议与配置下都全程零拷贝”是错误结论。
- **批处理与批级压缩降低每条记录成本**。Producer 将同一分区的多条记录合成 RecordBatch，再将多个分区批次组合进发往同一 Broker 的请求，摊薄系统调用、协议头、网络 RTT 和持久化管理开销。批级压缩既减少传输与存储量，也能利用相邻记录之间的重复模式。
- **稀疏索引与分区并行进一步分摊成本**。索引不为每条消息建立大型随机更新结构；分区分布在多个 Broker 上，利用多块盘、多条网络链路和多个处理线程扩展吞吐。不要把全部性能归因于 `mmap`：索引可以使用内存映射，日志主体追加主要走文件通道。

**追问方向**：开启 TLS 后吞吐下降，就能断定是“磁盘性能变差”吗？你会怎样区分加密 CPU、批次大小、Page Cache 未命中与磁盘带宽瓶颈？

---

<a id="q04"></a>

## 04. Kafka 能保证消息顺序吗？重试、并发与扩容如何影响顺序？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **保证的对象是单分区追加顺序，不是跨分区时间顺序**。两个分区各自有 Offset 序列，但没有一个默认的全局比较器把所有消息排成统一顺序；时间戳也不能自动建立这种顺序。
- **相同 Key 通常路由到相同分区，但有前提**。使用确定性 Key 序列化、默认按 Key 哈希的分区逻辑、分区数不变，且未显式指定不同分区、未忽略 Key 时，同一 Key 才能稳定落在同一分区。自定义分区器可以改变这一行为。
- **多个 Producer 的业务先后关系不由 Kafka 自动推导**。同一分区的 Leader 按实际接受并追加的顺序分配 Offset；两个独立生产者即便都携带同一个 Key，也不会按它们本机的业务时间自动排序。
- **非幂等生产的重试可能导致乱序**。例如先发送批次 A，再发送批次 B；若允许多个未完成请求，A 失败重试，而 B 已经成功，最终可能先 B 后 A。把 `max.in.flight.requests.per.connection` 限制为 1 可以避免这种请求越过，但会限制并行度。
- **幂等生产以分区内 Sequence 校验配合重试维持顺序**。满足 `acks=all`、`retries>0`、`max.in.flight.requests.per.connection<=5` 等要求时，客户端与 Broker 的序列状态协作，避免把同一批次重复追加，并处理请求重试顺序；不是把每个 Key 都建立一个独立事务队列。
- **应用层并发仍可能打破处理顺序**。一个 Consumer 拉到有序记录后，若把同一分区的记录交给线程池任意并行执行，数据库更新完成顺序就可能颠倒。普通 Consumer Group 的独占分区分配，只约束分配关系，不会替应用序列化全部副作用。
- **增加分区可能改变 Key 映射**。从 `hash(key) % N` 变成 `% M` 后，同一 Key 的新记录可能进入新分区；旧记录仍留在原分区。要维持严格的迁移前后顺序，需要额外的停写、排空或路由迁移协议，不能只执行扩分区命令。

**追问方向**：同一 Key 已固定进入同一分区，但业务仍观察到更新顺序颠倒。请分别从生产端并发、重试配置和消费端线程池解释可能原因。

---

<a id="q05"></a>

## 05. 消费者组如何工作？为什么同组一个分区通常只能交给一个消费者？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **普通 Consumer Group 是共享进度命名空间与分区分配单元**。同一组的成员协作消费订阅的分区；不同组拥有独立位移，可以分别完整消费同一 Topic。本文讨论自动分配的普通消费组，不是 Share Group。
- **同组分区的排他所有权简化顺序与位移管理**。稳定分配时，一个分区最多分给组内一个成员，一个成员可以拥有多个分区。这样同一个组内不需要让多个成员协调“同一分区的哪个 Offset 已处理完”。
- **并行度主要受可分配分区数限制**。只有 6 个相关分区时，10 个同组成员最多有 6 个成员获得分区，其余可能空闲。副本提供容错，不是给同组额外提供三倍可独立分配的分区。
- **Group Coordinator 是负责该组的 Broker 角色**。客户端通过 `FindCoordinator` 发现它。组 ID 被映射到 `__consumer_offsets` 的某个分区，通常由该内部日志分区的 Leader 所在 Broker 承担组协调工作；当前源码映射为 `abs(groupId.hashCode()) % 分区数`。
- **经典协议里，Coordinator 与组内 Leader 不是一回事**。Coordinator 管理成员、心跳、Generation 与协议流程；`JoinGroup` 选出的消费组 Leader 根据协商的 Assignor 计算分配，再通过 `SyncGroup` 交由 Coordinator 分发。这里的组 Leader 是客户端成员，不是 Broker 的分区 Leader。
- **新消费者组协议改变了分配位置和协调方式**。`group.protocol=consumer` 使用服务端分配与成员状态协调，通过 `ConsumerGroupHeartbeat` 等机制逐步收敛，不再原样依赖经典协议的组内 Leader 计算分配。不能把两套协议的所有参数与流程混用。
- **“独占分配”不意味着业务代码永不并发重复执行**。旧成员失联时，进程或外部副作用未必已经停止；新成员可能接管后重放未提交记录。协议通过 Generation、Member Epoch 等机制拒绝过期成员的相关操作，但不会自动撤销旧进程已经发出的数据库请求。手动 `assign()` 也不参与自动组分配。

**追问方向**：Coordinator 宕机后，消费位移为什么不应全部丢失？`__consumer_offsets` 的复制和重放在恢复中起什么作用？

---

<a id="q06"></a>

## 06. 消息为什么重复？At-most-once、At-least-once、Exactly-once 有什么区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **At-most-once：最多一次，允许丢失，不保证重试补齐**。例如消费端先提交下一条位移，再处理当前记录；若提交成功后进程崩溃，该记录不会按原进度自动重放，业务处理可能缺失。
- **At-least-once：至少一次，允许重复**。例如处理成功后再提交位移；若业务完成但提交前崩溃，恢复后会重新拉取同一记录。生产侧在响应不确定时重试，如果没有幂等去重，也可能重复追加。
- **Exactly-once 必须指明边界**。Kafka 内部生产去重、Kafka 输入到 Kafka 输出的原子处理、外部数据库更新恰好一次，是不同承诺。不能只说“开启某个参数，整个系统永远不重不丢”。
- **重复通常源自“状态更新与确认不是同一次原子动作”**。Producer 不知道前一次追加是否成功，Consumer 不知道前一次处理和位移是否同时完成。故障就发生在“动作成功但确认丢失”或“两项状态只完成一项”的窗口。
- **生产幂等解决的是同一生产身份与序列下的重复追加**。它不根据消息内容去重。应用对同一业务事件调用两次 `send()`，得到两个新的 Sequence，即使内容相同也会被视为两次合法发送。
- **Kafka 到 Kafka 的 EOS 依赖事务与隔离读取**。将输出记录与输入组位移放进同一 Kafka 事务，下游使用 `read_committed`，可以让失败尝试的输出不作为已提交结果暴露。它不要求业务函数物理上只执行一次，而是约束提交后可见的结果。
- **外部副作用需要额外协议**。更新数据库、发送邮件等不自动加入 Kafka 事务。常见方案是业务唯一键加唯一约束、将处理结果与消费进度放入同一本地事务、Outbox 等；应分析原子边界，而不是把这些方案统称为 Kafka 自动提供的全局 Exactly-once。

**追问方向**：数据库更新成功，但消费位移提交失败。为什么幂等 Producer 无法解决这个重复更新问题？数据库唯一约束又必须覆盖什么身份？

---

<a id="q07"></a>

## 07. 分区副本如何保持一致？ISR、LEO、HW 是怎样推进的？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **LEO 是副本本地日志的下一追加位置**。若最后一条记录 Offset 为 100，则该副本 LEO 通常为 101。不同副本可能有不同 LEO；Leader 知道的是通过复制请求观察到的 Follower 进度，不是随时直接读取对方内存。
- **ISR 是被认为处于同步状态的副本集合，包含正常 Leader**。它不要求所有成员在任何瞬间 LEO 完全相等。Follower 长期未追上 Leader 的进度会被移出；判断涉及 `replica.lag.time.max.ms` 与追赶状态，不只是“是否定期发来一个 Fetch/心跳”。重新入组还需要满足追赶条件并完成 ISR 元数据更新。
- **HW 是复制提交边界，不是本机 LEO 的别名**。在稳定 ISR、忽略成员变更过渡细节时，可以把 Leader HW 理解为按 Leader 已知进度计算的 ISR 最小 LEO 所约束的边界。实际实现还处理待确认的 ISR 扩张、追赶中的合格副本以及不让边界倒退等条件，不能在所有状态下机械套一个瞬时 `min()`。
- **Follower 是主动拉取者**。它发送包含 Fetch Offset 的请求，收到记录后追加到本地；下一次 Fetch 携带的新 Offset，让 Leader 获知此前的数据已追加。因此 Leader 的复制进度确认通常不是靠 Follower 对每一条记录额外发送独立 ACK。
- **Follower HW 随 Leader 通知推进**。Fetch 响应携带 Leader 的 HW；Follower 只能把本地 HW 推进到不超过本地日志末尾的安全位置，不能因为“我已经收到这条记录”就自行宣布它已全局提交。
- **消费者也受复制与事务边界约束**。普通 `read_uncommitted` 不会因此任意读取 Leader LEO 之前的所有未复制数据，它受 HW 限制；`read_committed` 还受事务 LSO 限制，并排除已中止事务的记录。事务 LSO 与复制 HW 是两个维度。
- **`acks=all` 与 HW、最小 ISR 相连**。Leader 等待本次追加的末尾边界被 HW 覆盖，并校验最小 ISR 条件，再完成相应请求。当前核对源码在 ISR 低于有效最小 ISR 时不推进 HW；该行为不能不加版本说明地反套到旧实现。

**简化推进示例**：一个 Leader L、一个 Follower F，ISR 为 `{L, F}`，两者初始 LEO=100、HW=100；没有成员变化和其他并发写入。

```text
1. L 追加 Offset=100：L.LEO=101，但 L.HW 仍为 100。
2. F Fetch(offset=100)，收到记录并追加：F.LEO=101。
   如果本次响应里的 Leader HW 仍为 100，F.HW 也仍为 100。
3. F 再次 Fetch(offset=101)：L 获知 F 已复制完成，可推进 L.HW=101。
   满足其他条件时，对应 acks=all 请求现在可以完成。
4. F 从后续响应获知 Leader HW=101，推进本地 HW=101。
```

**追问方向**：Follower 已经把记录写入本地日志，为什么 Leader 可能仍不能立即确认这次 `acks=all` 请求？为什么 ISR 不等于“每时每刻所有副本都完全没有延迟”？

---

<a id="q08"></a>

## 08. 什么会触发 Rebalance？Eager 与 Cooperative Sticky 有什么区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **自动分配需要随成员与订阅变化重新协调所有权**。成员加入、退出、会话超时、订阅或相关分区集合变化等，可能触发重新分配。Coordinator 迁移也可能引发发现与恢复流程，但不是每个网络抖动都必然造成全量分区重分配。
- **经典协议通过 `JoinGroup` / `SyncGroup` 与 Generation 建立一致分配**。Coordinator 组织成员入组并校验代际；组内 Leader 使用协商的 Assignor 计算分配。旧代成员的提交等操作可能被拒绝，防止过期所有权继续被当成有效状态。
- **Eager 的关键是先整体撤销，再重新分配**。一次再平衡中，成员先放弃原分区，再接收新分配；即使最后很多分区仍回到原成员，也经历了撤销与重新建立状态的成本，容易产生组级处理停顿。
- **Sticky 与 Cooperative 是两个维度**。Sticky 指尽量保留原分配、减少移动；Cooperative 指增量撤销与交接协议。经典 `StickyAssignor` 的“粘性”本身不等于 Cooperative；`CooperativeStickyAssignor` 把两者结合。
- **Cooperative Sticky 只撤销需要移动的分区**。不受影响的分区可以保留处理状态。对需要转移的分区，必须先确认旧拥有者释放，再交给新拥有者，因此可能经历多轮协调，不能为了减少停顿而让同一普通组的分区同时合法分配给两人。
- **心跳存活与应用有进展不是同一个检查**。在经典客户端中，心跳可由后台机制维持，但长时间不调用 `poll()` 仍可能触发 `max.poll.interval.ms` 相关处理。`session.timeout.ms` 与 `max.poll.interval.ms` 的目的不同；静态成员 `group.instance.id` 能缓和某些短暂离线，但不会消灭所有 Rebalance。
- **新协议不能套用旧流程逐步解释**。`group.protocol=consumer` 将目标分配与逐成员协调放在服务端，利用 Group/Member/Assignment 等 Epoch 逐步收敛；心跳与会话参数也有服务端管理差异。它不是“把经典客户端 Assignor 类名换一下”。
- **应用必须正确处理所有权边界**。在撤销分区时处理该分区的未完成任务与可提交进度；不能提交越过尚未完成的记录。Cooperative 模式也不意味着可以忽略 revoke/lost 回调与外部副作用防重。

**追问方向**：为什么 Cooperative Sticky 可能需要两轮协调？如果第一轮直接把尚未释放的分区交给新成员，会破坏什么不变量？

---

<a id="q09"></a>

## 09. 消费位移如何管理？自动提交、手动提交与 __consumer_offsets 有什么关系？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **区分本地 Position、已提交位移与业务完成位置**。Position 反映客户端下一条读取/交付的位置；Committed Offset 是重启或重新分配后恢复进度的重要依据；业务真正完成到哪里，则由应用掌握。`poll()` 返回了记录，不代表记录对应的副作用已经完成。
- **提交的是下一条要消费的 Offset**。处理完 Offset=100 的记录，通常提交 101。若分区内并行处理，100、102 完成而 101 尚未完成，不能仅按“已完成的最大 Offset+1”提交，否则重启后会跳过 101。
- **位移存储在复制的内部日志 `__consumer_offsets`**。位移记录的逻辑 Key 包括 Group、Topic、Partition，Value 包含下一消费 Offset 以及元数据、时间、Leader Epoch 等相应版本字段。内部日志还承载消费组元数据或状态记录，不只是一个“分区到整数”的表。
- **Coordinator 通过日志持久化与重放恢复状态**。更新追加到相应内部 Topic 分区，再按复制提交要求完成响应。该 Topic 主要依赖 Log Compaction 保留同一 Key 的较新状态；过期状态可写入 Tombstone。不能理解成每次提交都原地覆盖一个数据库字段，也不能说所有历史记录永远保存。
- **自动提交不是处理完成检测器**。`enable.auto.commit=true` 与 `auto.commit.interval.ms` 控制自动提交机制，但客户端不知道线程池里的任务是否完成。调用 `poll()` 的节奏、已交付位置和客户端实现会影响提交时机；“独立后台线程每隔几秒准确提交业务已完成进度”是错误模型。
- **手动提交仍需设计失败行为**。`commitSync()` 等待结果并对部分可重试错误进行处理；`commitAsync()` 通过回调报告结果，应用不应把它当成自动可靠重试的事务。特别是自行重试较旧的异步提交时，要防止用旧进度覆盖新进度。
- **`auto.offset.reset` 不是每次启动都生效**。通常在没有有效提交位移，或指定位置已越过可用日志范围等情况下决定起点；已有合法提交位移时不会因为设置 `earliest` 就自动从头重放。事务性位移提交还有额外的事务可见性边界，见第 13 题。

**追问方向**：`poll()` 一次拿到 500 条，交给线程池后立刻提交 Position。进程在只处理完其中 100 条时退出，会产生什么语义？

---

<a id="q10"></a>

## 10. Producer 发送一条消息要经过哪些步骤？分区、batch.size、linger.ms 如何协作？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **调用线程完成准备工作**。典型路径包括拦截器、序列化、获取或等待必要元数据、决定分区，再把记录追加到 `RecordAccumulator`。`send()` 大体是异步 API，但等待元数据或缓冲内存时仍可能阻塞，并受 `max.block.ms` 等限制。
- **分区选择有明确优先级与版本差异**。显式指定 Partition 时使用该分区；否则可由自定义 Partitioner 决定。现代内置逻辑通常对非空 Key 的序列化字节哈希；没有 Key 时采用粘性/自适应策略以形成较好的批次，不应沿用“默认逐条严格轮询”的旧说法。
- **Accumulator 按 TopicPartition 聚合批次**。多个应用线程的记录可写入同一分区对应的批次队列，缓冲通常由内存池管理。一个 RecordBatch 不跨分区；对同一 Broker 的一个 Produce 请求则可以携带多个分区的批次。
- **`batch.size` 与 `linger.ms` 控制不同条件**。前者是构建分区批次的重要目标大小，不是整个 Producer 的总缓存，也不直接等于单条消息大小上限；后者是为形成更好批次而允许的等待。批次达到发送条件可以提前发送；`linger.ms=0` 也不代表永远一条一个请求，因为已有排队记录仍可自然合批。
- **默认值要带版本**。Kafka 4.0 把 Producer `linger.ms` 默认值由 0 改为 5 毫秒，当前核对源码也是 5。不要把历史默认值当成所有版本的事实；更不能把它理解成所有消息必定额外等待完整 5 毫秒。
- **后台 Sender 负责真正排队发包与处理响应**。它根据元数据、批次就绪状态、连接和在途请求限制，构建请求发往分区 Leader；响应回来后完成回调，或按错误类型刷新元数据、退避与重试。压缩通常发生在批次构建/关闭等相关流程中，不是对每条消息单独建立压缩流。
- **重试次数不是唯一时间边界**。`delivery.timeout.ms` 约束记录进入发送流程后的总交付时间范围，覆盖排队、重试等；`request.timeout.ms` 约束单次请求等待。较大的 `batch.size`、较长的 `linger.ms`、内存压力与 Broker 背压之间有取舍，调大一个参数不保证整体更快。

**追问方向**：为什么把 `batch.size` 从 16 KiB 调成 1 MiB 后，低流量、多分区场景的吞吐未必提高，内存和延迟反而可能变差？

---

<a id="q11"></a>

## 11. Kafka 消息如何落盘？日志段与稀疏索引怎样支持查找？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **一个分区副本不是一个无限增长的文件**。本地分区目录由多个 Log Segment 组成，通常只有活动段接受新追加；达到大小、时间或索引容量等滚动条件后创建新段。文件名通常采用该段 Base Offset 的零填充十进制表示。
- **主要文件各有职责**。`.log` 存储序列化记录批；`.index` 是 Offset 到日志文件物理位置的稀疏索引；`.timeindex` 是时间到逻辑 Offset 的稀疏索引；`.txnindex` 保存已中止事务等查询所需的辅助信息。目录还可能有 Producer 状态快照、Leader Epoch 检查点等，不能把三种索引当成全部状态。
- **Offset Index 的条目是固定长度结构**。当前实现每项 8 字节：4 字节相对 Offset，加 4 字节日志物理位置。相对 Offset 是相对段 Base Offset 的差值，节省空间，也带来段内可表达范围约束；它不是给每条记录都建立一棵 B+ 树。
- **索引是稀疏的**。写入过程中按累计数据量等条件选择性建项，`index.interval.bytes` 影响建项间隔，而不是“每隔固定条数必有一项”。实际索引项通常定位到适合开始扫描的批次位置；索引没有命中精确 Offset 不等于消息不存在。
- **按 Offset 查找是“选段 → 二分索引 → 顺序扫描”**。先找到 Base Offset 不大于目标的合适段；在索引中找到不大于目标的最近映射，再从该物理位置扫描 RecordBatch，定位包含目标的批次与记录。若目标 Offset 已因清理形成空洞，可能定位到后续仍存在的记录，而不是凭空恢复被删记录。
- **Time Index 是两级定位的入口**。每项 12 字节：8 字节时间戳加 4 字节相对 Offset。查询目标时间时先用时间索引缩小范围，再借助 Offset Index 和日志扫描找到满足条件的记录；生产时间不必严格单调，索引维护的是适于查找的时间边界信息，不是每条消息的完整时间有序表。
- **数据文件与索引的恢复成本不同**。日志批次具有长度、版本和校验信息，恢复可扫描并识别损坏或不完整尾部；部分辅助索引可据日志重建。索引可使用 `mmap`，但不意味着每条日志追加都通过内存映射完成，也不意味着读磁盘时无需任何 I/O。

**示意布局**：以下文件列表用于说明主要关系，并不表示每个段始终都有所有辅助文件。

```text
orders-0/
  00000000000000000000.log
  00000000000000000000.index
  00000000000000000000.timeindex
  00000000000001000000.log
  00000000000001000000.index
  00000000000001000000.timeindex
  ...
```

**追问方向**：为什么稀疏索引不能直接返回任意 Offset 对应的精确字节位置，却仍能高效查找？把索引间隔无限调小又会付出什么代价？

---

<a id="q12"></a>

## 12. 幂等 Producer 如何去重？PID、Producer Epoch、Sequence Number 各有什么作用？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **Producer 获取协议级身份**。通过 `InitProducerId` 等流程获得 Producer ID（PID）及 Producer Epoch；客户端在发送批次时携带这些字段。PID 不是由业务消息 Key 推导，也不是消息内容的哈希。
- **Sequence 按生产身份与分区维护**。同一 Producer 对不同 TopicPartition 有各自的序列进度；批次携带 Base Sequence，批内记录按偏移递增。它不是整个集群统一的 Sequence，也不是每个业务 Key 一个 Sequence。
- **Broker 维护分区内 Producer 状态**。校验 Epoch 和批次序列是否符合预期；对可识别的重复批次复用此前结果而不重复追加，对非法跳号、过期身份等拒绝或触发相应错误处理。去重依赖协议状态与有限的最近批次信息，不是保存全部历史消息做逐字比较。
- **Epoch 用于隔离旧实例或旧生产代际**。更高 Epoch 建立后，旧 Epoch 的请求不能继续作为当前有效写入接受。对于配置了稳定 `transactional.id` 的事务 Producer，这与重启后的旧实例 fencing 尤其相关；新版事务协议还可能在事务边界推进 Epoch，不能把它限定为“只在重启时变化”。
- **幂等依赖一组兼容配置**。需要 `acks=all`、`retries>0`、`max.in.flight.requests.per.connection<=5` 等条件。现代客户端在没有冲突配置时默认启用幂等；显式关闭、显式不兼容参数以及客户端版本会影响最终行为，不能仅因没有写配置项就判断开或关。
- **状态可以从日志恢复，但不是无限业务去重账本**。Producer 状态快照和日志中的 PID、Epoch、Sequence 等支持 Broker 重启或角色变更后的重建；状态过期、日志截断及协议版本都有恢复规则。因此不要把“同一 Producer 会话内可靠重试去重”夸大成任意新实例、任意长时间、任意重复业务事件都能自动去重。
- **相同内容再次发送仍可能是合法新记录**。同一条字符串调用两次 `send()` 会分配新的序列，不会因内容相同而消失；普通非事务 Producer 重启后也不能仅靠旧消息内容获得跨会话业务去重。稳定事务身份解决恢复与 fencing，不代替业务唯一键设计。

**追问方向**：同一 Producer 重试同一批次和应用重新构造一批相同内容再调用 `send()`，在 Sequence 与 Broker 判断上有什么区别？

---

<a id="q13"></a>

## 13. Kafka 事务如何实现 Exactly-once？两阶段提交、事务日志与 LSO 如何配合？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **先明确事务覆盖的状态**。配置 `transactional.id` 的 Producer 可以把多个 Kafka 分区的输出，以及经事务接口提交的消费组位移，纳入同一事务。它不是自动包含外部数据库的通用 XA 事务，也不要求所有业务代码只执行一次。
- **Transaction Coordinator 管理可恢复的事务状态机**。`transactional.id` 被映射到内部 Topic `__transaction_state` 的分区，由相应 Coordinator 记录 PID/Epoch、事务状态、参与分区、超时等元数据。该日志同样需要复制；Coordinator 故障后重放日志恢复，而不是只依赖 Producer 内存。
- **事务开始与数据追加不是同时全局提交**。`beginTransaction()` 在客户端开启事务；后续将参与分区登记到事务，记录以 transactional batch 追加到各分区。消费位移经 `sendOffsetsToTransaction()` 等接口走事务性位移路径，而不是另行普通 `commitSync()`。参与分区登记和请求形式会随事务协议版本优化，但必须保证 Coordinator 对参与关系知情。
- **第一阶段先持久化提交或中止决策**。Producer 请求 `EndTxn` 后，Coordinator 验证身份和状态，将 `PREPARE_COMMIT` 或 `PREPARE_ABORT` 等状态可靠写入事务日志。数据此前可能已复制，但尚不能因此被视为事务已稳定提交；Kafka 的准备阶段也不是让所有业务分区加上关系数据库式的行锁。
- **第二阶段把决策传播到参与分区**。Coordinator 通过 `WriteTxnMarkers` 等流程，让各参与分区追加 Commit/Abort 控制记录；相关 Marker 被复制后，相应事务状态才对读取或位移物化生效。Coordinator 在完成传播后写入 `COMPLETE_COMMIT` / `COMPLETE_ABORT` 等终态；中间失败可依据持久化决策恢复并重发 Marker。
- **提交响应不等于所有分区同一时刻全部可见**。当前核对实现允许在准备决策日志成功后响应 `EndTxn`，再继续传播 Marker；不同分区的 Marker 到达与复制进度可能不同。原子性约束的是统一的提交/中止结果及恢复规则，不是给任意跨分区多次读取提供一个同时刻数据库快照。
- **`read_committed` 依赖 HW、LSO 与中止事务过滤**。可把 LSO 理解为 `min(HW, 最早尚未稳定完成事务的起始 Offset)`；没有这样的事务时 LSO=HW。消费者只读取稳定边界前的数据，并根据中止事务信息丢弃 Abort 事务的数据；控制记录不作为普通业务消息返回。长时间未完成的事务会压住该分区后续记录的可见性，即使后续部分记录本身不是该事务写入的。
- **输入位移与输出共同决定 EOS 的恢复语义**。事务中止时，输出不会作为已提交记录交付，事务性输入位移也不会作为已提交进度生效，恢复后可重放输入；提交时两者遵从同一事务决策。要获得 Kafka 输入到 Kafka 输出的语义，还需正确配置下游 `isolation.level=read_committed`、关闭不合适的普通自动提交，并正确处理事务错误、超时与实例 fencing。

**典型状态流转**：这是帮助理解的简化状态机，省略身份初始化、并发校验与新版协议的额外状态。

```text
                    决策日志已可靠记录        Marker 传播并完成
ONGOING  ──提交──>  PREPARE_COMMIT  ───────>  COMPLETE_COMMIT
   └──────中止──>  PREPARE_ABORT   ───────>  COMPLETE_ABORT
```

**追问方向**：Commit 决策已写入 `__transaction_state`，但只给一部分业务分区写完 Marker，Coordinator 就宕机。为什么新 Coordinator 应继续完成提交，而不是随意改成中止？

---

<a id="q14"></a>

## 14. Broker 或 Leader 宕机后如何恢复？Unclean Leader Election 为什么可能丢数据？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **分区选主与 Controller 选主是两件事**。Controller 管理业务分区的领导权变更；KRaft Controller 自身由元数据 quorum 的一致性协议选出。不能说某个业务分区每次都自行运行一套 Raft 多数派选举。
- **干净选主优先保留已提交数据**。经典模型从存活且符合条件的 ISR 中选新 Leader，因为已确认的复制数据应在这些副本中。较新版本启用 ELR（Eligible Leader Replicas）时，还可能使用满足相应安全约束的合格副本；不能简单把“不在当前 ISR”一律等同于必须丢数据的不安全候选。
- **没有安全候选时要在可用性与数据完整性之间选择**。不允许 Unclean Election 时，分区可能保持不可用，等待合适副本恢复；允许时可以让落后的不安全副本成为 Leader，恢复服务但可能丢失此前已确认的数据。
- **Unclean Election 的损失会传播为新的日志事实**。旧 Leader 回归后不能把所有旧尾部无条件合并回来，而要与新 Leader 对齐；新日志谱系已经选择了另一个合法续写点，旧副本的分叉尾部可能被截断。相同 Offset 也不能在失去安全性后继续被当作永恒不变的业务身份。
- **Leader Epoch 用于辨认日志谱系**。领导权变更推进 Epoch；副本通过 `OffsetForLeaderEpoch` 等交互查找可对齐的历史边界，截断分叉后继续 Fetch。恢复不是“所有副本只看谁的 LEO 最大就选谁”，也不应把所有版本的截断规则简化为无条件截到旧 HW。
- **旧 Leader 要被隔离，客户端也要更新元数据**。Broker 注册/领导权等 Epoch 与请求校验使过期角色不能继续按旧领导权工作；客户端遇到 `NOT_LEADER_OR_FOLLOWER` 等错误后刷新元数据并按配置重试。短暂错误与不可用窗口仍可能出现。
- **高可用不等于异地容灾自动完成**。副本应分散到合适的故障域，可借助 Rack 信息安排；跨集群复制通常还有异步复制延迟、Offset 映射与切换协议问题，不能把它当成单集群 ISR 的零 RPO 替代物。

**追问方向**：ISR 中的副本全部暂时不可达，但有一个落后副本可用。为什么“谁活着就立即选谁”不是一个免费的高可用优化？

---

<a id="q15"></a>

## 15. 分区是不是越多越好？分区数如何影响并行度、顺序性和集群开销？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **分区提供独立的存储与分配单元**。更多分区可以把 Leader 和消费者工作分散到更多资源上，但真正吞吐取决于磁盘、网络、CPU、请求模式和消费处理能力，不是“分区翻倍吞吐必然翻倍”。
- **普通消费组的有效并行度受分区数限制**。增加超过可分配分区数量的成员不会让同一分区被合法拆给多名成员；若一个分区中的热点 Key 压住处理速度，只增加其他空闲分区也未必解决问题。
- **每个分区都有固定和随流量增长的开销**。副本日志段、索引、文件句柄、复制状态、元数据与恢复工作都要消耗资源。若有 P 个分区、副本因子为 R，集群承载的是约 P×R 份分区副本，而不是只付 P 份本地日志成本。
- **生产端批次可能被摊薄**。同样总流量分散到更多活跃分区，每个分区更难形成足够大的 RecordBatch，可能降低压缩率并增加批次与请求管理开销；Accumulator 内存需求也会受到活跃分区数影响。
- **元数据变更与故障恢复成本上升**。分区变多意味着更多领导权、分配与复制状态需要管理，Broker 重启、迁移副本和消费重分配的工作量也会增长。影响程度与 Kafka 版本和具体架构有关，不能仅用一个历史“单机分区上限”概括。
- **扩分区不等于重新均匀切开旧日志**。增加分区不会自动把原分区中的历史记录按新哈希重新分布；新消息的路由可能变化，带来同一 Key 跨新旧分区的顺序问题。普通 Topic 也不支持把已有分区数直接原地减少。
- **合理选择应看瓶颈与增长余量**。以目标吞吐、可接受延迟、消费并行度、热点分布、故障恢复时间和资源预算共同估算，再压测验证；不要仅凭消息总条数或 CPU 核数机械决定分区数。

**追问方向**：一个 Topic 的某个 Key 占了 60% 流量，消费者已被这个 Key 打满。把分区数从 12 增至 48，为什么仍可能没有明显改善？

---

<a id="q16"></a>

## 16. Kafka 为什么采用 Pull 模型？长轮询与 Fetch 参数怎样平衡延迟和吞吐？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **Pull 让消费者主导拉取进度与需求**。消费者携带分区与 Fetch Offset 请求数据，不同消费组可独立快慢、暂停和重放；Broker 不必为每条新记录主动决定向所有消费者推送多少。
- **Pull 不等于没有数据时高频空转**。Kafka 支持服务端延迟完成 Fetch：可用数据未达到相应条件时，等待新数据或超时再响应，即长轮询。网络请求挂起不意味着为每个等待请求长期独占一个业务线程。
- **`fetch.min.bytes` 与 `fetch.max.wait.ms` 构成批量与等待的取舍**。前者提高期望的最小返回数据量，后者限制为满足该条件在服务端等待的时间。较大的最小字节数可能提高低速流量的等待时间；达到条件时不必等满最大等待时间。
- **网络取数限制与应用交付限制不同**。`fetch.max.bytes`、`max.partition.fetch.bytes` 影响单次 Fetch 的总量或分区返回量；`max.poll.records` 主要限制一次 `poll()` 交付的记录数，不能把它当成底层绝不会多预取记录的网络上限。
- **部分大小限制不是简单的绝对硬截断**。为了避免某个较大的首个 RecordBatch 永远无法消费，Fetch 在相应条件下可返回超过设定目标的批次；Producer、Broker、Topic、Consumer 的消息/批次大小配置需要配套分析，不能只调一个 Fetch 参数。
- **本地缓存与增量 Fetch Session 降低反复开销**。客户端可以预取并缓存数据，再按 `poll()` 交付；增量 Fetch Session 让后续请求主要传递变化的分区状态，减少大量分区场景下重复发送完整状态的成本。默认读取 Leader，但配置支持的副本选择策略时也可能走 Follower Fetch 读取路径。
- **背压需要端到端配合**。`pause()` / `resume()` 可以控制分区继续获取，应用仍需维护正常轮询和组协议进展；如果处理速度长期小于写入速度，积压最终受保留策略与磁盘空间约束，不会因为采用 Pull 就自动消失。

**追问方向**：把 `max.poll.records` 调小，为什么可能减少单次应用处理压力，却没有按比例减少网络接收字节数？

---

<a id="q17"></a>

## 17. ZooKeeper 模式与 KRaft 模式有何本质区别？Controller 与元数据如何选主、复制和恢复？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **先交代版本事实**。ZooKeeper 模式属于历史架构；Kafka 4.0 起已经移除 ZooKeeper 模式。当前仓库不能被描述为“新建集群可以在 ZK 和 KRaft 中任意二选一”，但理解旧架构有助于迁移与原理面试。
- **旧模式把重要集群元数据放在 ZooKeeper**。Broker 注册、Controller 竞争以及 Topic/分区相关状态通过 ZNode、会话与 Watch 等机制维护；Kafka 的活动 Controller 根据事件更新自身缓存，并向 Broker 下发相关领导权和元数据更新。ZooKeeper 自身有一致性协议，不能把旧模式说成“元数据没有一致性”。
- **KRaft 把元数据变成 Kafka 内部复制日志**。专门的 Controller quorum 维护 `__cluster_metadata` 元数据日志，主题创建、分区变更、Broker 注册与配置等以元数据记录表达；重放日志得到状态，Snapshot 用于缩短恢复与追赶，不是另一份可以独立修改的元数据真相。
- **元数据日志 Leader 就是活动 Controller**。Controller 节点通过 Kafka 的 Raft 实现进行任期/投票和领导权管理，复制提交依赖 quorum 多数派及相应任期规则。失去多数派时，不能继续安全提交新的控制面变更；这与业务分区按 ISR 复制提交不是同一协议。
- **Broker 消费元数据日志并构建本地视图**。现代 KRaft 下，Broker 通过元数据日志获取与发布机制更新自己的状态，并向 Controller 注册和汇报心跳等；不应把数据路径理解成“每次 Produce 都同步查询 Controller 或外部 ZooKeeper”。
- **Controller 与 Broker 可以是不同进程角色**。`process.roles` 等配置决定角色；生产部署通常采用独立 Controller 以隔离控制面资源。并不是每个普通 Broker 都自动拥有 Controller 选举投票权，也不是业务分区 Leader 最多的 Broker 自动成为活动 Controller。
- **恢复依赖日志、Snapshot 与 Epoch/任期隔离**。新的 Controller 从已提交元数据历史恢复状态，旧领导者的未提交状态不能当成最终事实继续生效。若元数据 quorum 暂时不可用，已有稳定元数据的数据流可能在一定条件下继续，但创建 Topic、故障选主等控制面操作会受阻，不能说“立即全停”或“永久完全无影响”。
- **架构演进消除的是外部元数据依赖和双系统协调成本**。它不意味着消除了分布式一致性问题，也不意味着业务数据自动获得跨分区 Raft 全局事务。客户端仍通过 Broker 元数据发现分区 Leader，Producer 和 Consumer 的核心分区模型没有因此消失。

**追问方向**：元数据 Controller quorum 有 3 个投票节点，只剩 1 个可达时，为什么某些已有分区的数据请求暂时还能工作，而新的分区选主不能继续安全推进？

---

<a id="q18"></a>

## 18. 消息被消费后为什么不删除？Retention 与 Log Compaction 分别如何工作？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **消费进度与日志生命周期解耦**。不同组进度不同，Broker 不能因为其中一组读过就删除共享记录。日志主要按 Topic 的清理策略管理，而不是逐条按“所有消费者 ACK”立即删除。
- **`cleanup.policy=delete` 主要按段删除**。时间与容量保留条件使旧段成为删除候选，实际删除还受活动段、清理周期以及安全边界等约束。它不是每条记录时间一到就精确擦除，也不保证所有消费组来得及读完；保留容量通常按分区解释，不是整个 Topic 的统一磁盘配额。
- **Log Compaction 保留按 Key 恢复较新状态的能力**。Cleaner 在可清理区间建立 Key 到较新 Offset 的映射，扫描重写段，去掉已被更新值覆盖的旧记录，再替换旧段。它不在每次写入时原地更新旧值，也不是实时去重服务。
- **清理是异步且有滞后的**。脏数据比例、清理线程资源、最小/最大压缩滞后等影响候选与调度；活动段通常不会直接作为普通已关闭清理段处理。“同一 Key 永远只有一条”或“最新写入立刻删除所有旧值”都不成立。
- **Compaction 保留 Offset 的逻辑身份，不重新连续编号**。旧记录被移除后会留下 Offset 空洞；消费者可以从可用位置继续向前读取。日志大小变小与业务 Offset 最大值变大，可以同时发生。
- **Tombstone 是有 Key、Value 为 null 的删除标记**。它让重放者删除该 Key 的旧状态；不是空字符串，也不是没有 Key 的记录。Tombstone 在满足保留与清理条件后也会被移除，`delete.retention.ms` 用于提供删除标记可观察窗口相关保障，不是从生产时间起算、到点精确删除的通用 TTL。
- **`compact,delete` 可以组合，但含义不能遗漏**。既清理同 Key 旧版本，又允许按保留策略删旧段；因此不能无条件承诺“每个 Key 的最后一个值永久存在”。极慢或长时间离线的恢复者也不能假设永远有完整历史和全部删除标记可用。

**追问方向**：一个状态恢复消费者离线很久，期间 Tombstone 已经被清掉。它直接用自己很旧的本地状态继续增量追赶，为什么可能保留本应删除的 Key？

---

<a id="q19"></a>

## 19. Kafka 与 RabbitMQ、Pulsar 有什么区别？怎样从机制解释取舍？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **先统一比较对象**。Kafka、RabbitMQ、Pulsar 都在演进，复制、事务、流存储能力与部署方式不同。比较前应说明 RabbitMQ 是经典队列、Quorum Queue 还是 Streams，Pulsar 是何种持久化和订阅模式；不要把一个产品的全部能力压缩成一个年代久远的标签。
- **Kafka 的典型核心是分区日志加消费组位移**。业务数据通常由 Broker 所在存储承载，按分区复制；多组按各自 Offset 消费与回放，保留策略独立于普通消息消费确认。批处理和顺序日志适合高吞吐事件流，但单分区内也因此存在顺序与并行度的取舍。
- **RabbitMQ 传统队列偏重消息路由与逐消息确认模型**。Exchange、Binding、Queue 构成灵活路由；Consumer ACK 与 Prefetch 管理未确认投递，失败后可重新入队/投递。典型队列中的消息完成确认后可被移除，不同于 Kafka 普通 Topic 按多组位移保留共享日志的模型。
- **RabbitMQ 的复制方式取决于队列类型**。例如 Quorum Queue 使用 Raft 复制，不能笼统说 RabbitMQ 没有持久化或高可用；RabbitMQ Streams 也具有追加日志和回放能力。所谓“Kafka 永远吞吐更高”没有脱离消息大小、确认级别、批量与硬件的普适证明。
- **Pulsar 的典型架构把服务与持久化分离**。Broker 负责接入、调度与投递等，BookKeeper 的 Bookie/Managed Ledger 相关机制承担持久化，另有元数据服务。这样可以分别扩展服务与存储，但也增加了组件和数据路径的运维复杂度；不能把“分离”直接等同于任何场景都更省资源。
- **Pulsar 的订阅类型与逐消息状态会影响并行和顺序语义**。Exclusive、Failover、Shared、Key_Shared 等方式不是 Kafka 普通消费组分区独占模型的同名替换；Cursor、确认与重投递机制也需单独分析。Pulsar 有事务能力，Kafka 也不只支持 At-least-once。
- **从约束选机制，而不是背排名**。应比较需要何种顺序、按 Key 还是按分区并行、是否长期回放、路由复杂度、逐消息确认与延迟需求、复制与故障恢复、事务边界，以及团队维护多组件的成本。投递保证最终仍取决于端到端配置和应用协议，不是产品名称本身。

**追问方向**：把“RabbitMQ 消费后删除消息”和“Kafka 消费后不删除消息”直接作为产品优劣结论，遗漏了哪些消费模型与 RabbitMQ 队列类型差异？

---

<a id="q20"></a>

## 20. RecordBatch 的结构是什么？批级压缩、校验与控制记录有什么作用？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **现代消息格式以 RecordBatch 为关键单位**。Magic v2 批次把若干属于同一分区的 Record 放在一起；它与网络请求不是一一对应关系，一个 Produce 或 Fetch 响应可以涉及多个分区的多个批次。
- **批头同时服务存储、复制、幂等与事务**。关键字段包括 Base Offset、Batch Length、Partition Leader Epoch、Magic、CRC、Attributes、Last Offset Delta、Base/Max Timestamp、Producer ID、Producer Epoch、Base Sequence、Records Count。标准 v2 固定批头开销为 61 字节，记录区紧随其后。
- **Record 使用相对与变长编码降低开销**。批内记录包含长度、属性、Timestamp Delta、Offset Delta、Key、Value、Headers 等；Offset 和时间可以相对批次基准表示，长度等字段采用 Varint/相关变长编码。批头的 Last Offset Delta 也不应在日志清理后简单当成 `Records Count-1`。
- **CRC32C 是批级校验，不是加密认证**。当前 v2 格式的 CRC 覆盖 Attributes 开始到批次结尾的相应字节，不覆盖前面的 Base Offset 等所有字段；这也允许部分外层字段在相应流程中修改而不重算整批校验。校验可以发现损坏，但不能证明发送方身份或防恶意篡改。
- **压缩以批内记录区为主要单位**。Gzip、Snappy、LZ4、Zstd 等压缩可利用多条记录间的重复信息；批头保留必要的批级元数据。压缩率与批次大小、数据可压缩性、算法和级别相关，不是“开压缩永远省 CPU”。
- **Broker 并非永远完全不查看或不重写批次**。正常兼容路径可以复用压缩批，降低格式转换成本；但校验、时间戳策略、日志清理、压缩策略或格式处理可能要求检查、解压或重建。Consumer 也需要解压、解析后才能交付业务对象。
- **控制记录把事务边界写进分区日志**。Commit/Abort Marker 采用控制批次，Attributes 中也有事务/控制等标记；控制记录占用日志 Offset，但不会像普通业务消息一样交给用户。与已清理记录、被过滤的中止事务记录等一起，它们解释了业务看到的 Offset 为什么可能跳号。

**追问方向**：为什么 Last Offset Delta 不能始终由 Records Count 推导？如果批次里一部分记录经 Log Compaction 被清理，剩余记录的 Offset 是否应该重新编号？

---

## 面试官速查：最容易暴露概念混淆的十句话

| 常见说法 | 应纠正为 |
| --- | --- |
| `acks=all` 就是所有配置副本全部刷盘 | 等待当前复制提交与最小 ISR 等条件，不等于每副本逐条 `fsync` |
| `min.insync.replicas=2` 表示只等两个副本 | 它是成功复制写入的下限约束，不是把更大的 ISR 等待集合固定裁成 2 |
| ISR 中各副本 LEO 时刻完全相等 | ISR 允许受控复制延迟，维护依赖追赶状态与元数据变更 |
| `read_uncommitted` 可以任意读到 Leader 的所有未复制尾部 | 仍受 HW 约束，只是不做相同的事务提交隔离 |
| 幂等 Producer 能按消息内容去掉一切重复 | 按生产身份、Epoch 与分区 Sequence 识别协议重试，不做通用业务内容去重 |
| 开启事务，外部数据库和邮件就自动 Exactly-once | Kafka 事务不自动纳入外部副作用，必须明确原子性边界 |
| Sticky 就是 Cooperative，新旧组协议也完全一样 | 粘性分配与增量交接不同，经典协议与新消费者组协议也不同 |
| 提交的是刚处理完的最后一个 Offset | 通常提交下一条位置；并行处理还必须考虑未完成空洞 |
| Kafka 数据全部用 mmap 写，所有请求都零拷贝 | 索引映射与日志追加不同；文件发送快路径还受 TLS 等条件限制 |
| KRaft 使每个业务分区都变成 Raft 多数派提交 | KRaft 管元数据 quorum；业务分区复制仍需理解 ISR/HW 机制 |

## 对照源码继续阅读

以下链接指向当前仓库，用于理解实现入口；类与包路径可能随分支演进。它们是核对机制的线索，不表示只读一个类就覆盖了完整协议。

| 主题 | 源码入口 |
| --- | --- |
| 版本基线 | [`gradle.properties`](gradle.properties) |
| ISR、HW、复制写入条件 | [`Partition.scala`](core/src/main/scala/kafka/cluster/Partition.scala) |
| Producer 配置与默认值 | [`ProducerConfig.java`](clients/src/main/java/org/apache/kafka/clients/producer/ProducerConfig.java) |
| Producer 缓冲与批处理 | [`RecordAccumulator.java`](clients/src/main/java/org/apache/kafka/clients/producer/internals/RecordAccumulator.java) |
| 内置分区策略 | [`BuiltInPartitioner.java`](clients/src/main/java/org/apache/kafka/clients/producer/internals/BuiltInPartitioner.java) |
| 客户端事务与序列状态 | [`TransactionManager.java`](clients/src/main/java/org/apache/kafka/clients/producer/internals/TransactionManager.java) |
| Consumer 配置与协议选择 | [`ConsumerConfig.java`](clients/src/main/java/org/apache/kafka/clients/consumer/ConsumerConfig.java) |
| 消费组路由与协调入口 | [`GroupCoordinatorService.java`](group-coordinator/src/main/java/org/apache/kafka/coordinator/group/GroupCoordinatorService.java) |
| 组状态与分配管理 | [`GroupMetadataManager.java`](group-coordinator/src/main/java/org/apache/kafka/coordinator/group/GroupMetadataManager.java) |
| 位移状态与事务性位移 | [`OffsetMetadataManager.java`](group-coordinator/src/main/java/org/apache/kafka/coordinator/group/OffsetMetadataManager.java) |
| 日志段与追加 | [`LogSegment.java`](storage/src/main/java/org/apache/kafka/storage/internals/log/LogSegment.java) |
| Offset 稀疏索引 | [`OffsetIndex.java`](storage/src/main/java/org/apache/kafka/storage/internals/log/OffsetIndex.java) |
| 时间稀疏索引 | [`TimeIndex.java`](storage/src/main/java/org/apache/kafka/storage/internals/log/TimeIndex.java) |
| 事务稳定边界与日志整合 | [`UnifiedLog.java`](storage/src/main/java/org/apache/kafka/storage/internals/log/UnifiedLog.java) |
| Broker 端 Producer 状态 | [`ProducerStateManager.java`](storage/src/main/java/org/apache/kafka/storage/internals/log/ProducerStateManager.java)、[`ProducerAppendInfo.java`](storage/src/main/java/org/apache/kafka/storage/internals/log/ProducerAppendInfo.java) |
| 日志压缩清理 | [`LogCleaner.java`](storage/src/main/java/org/apache/kafka/storage/internals/log/LogCleaner.java) |
| 事务协调状态机 | [`TransactionCoordinator.scala`](core/src/main/scala/kafka/coordinator/transaction/TransactionCoordinator.scala) |
| RecordBatch 格式 | [`DefaultRecordBatch.java`](clients/src/main/java/org/apache/kafka/common/record/internal/DefaultRecordBatch.java) |
| 文件记录发送 | [`FileRecords.java`](clients/src/main/java/org/apache/kafka/common/record/internal/FileRecords.java) |
| 明文 transferTo 路径 | [`PlaintextTransportLayer.java`](clients/src/main/java/org/apache/kafka/common/network/PlaintextTransportLayer.java) |
| 标准 TLS 加密发送路径 | [`SslTransportLayer.java`](clients/src/main/java/org/apache/kafka/common/network/SslTransportLayer.java) |
| KRaft Controller | [`QuorumController.java`](metadata/src/main/java/org/apache/kafka/controller/QuorumController.java) |
| Kafka Raft 协议实现 | [`KafkaRaftClient.java`](raft/src/main/java/org/apache/kafka/raft/KafkaRaftClient.java) |
