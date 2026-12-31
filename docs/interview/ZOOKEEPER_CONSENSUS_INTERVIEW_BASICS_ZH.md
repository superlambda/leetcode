# ZooKeeper 与分布式一致性协议基础面试题（22 题）

## 阅读约定与版本口径

- **主体版本：Apache ZooKeeper 3.9.x；官方文档固定使用 `r3.9.4`，实现细节固定对照源码 tag `release-3.9.4`。** 这是便于复核的实现快照，不代表当前最新补丁，也不是生产版本选型建议。核对日期：**2026-12-31**。官方发布索引在核对时列出 stable 为 3.9.7、current 为 3.10.0；本文不把后续版本行为倒灌到 3.9.4。见[版本文档][zk-docs]、[固定源码][zk-source]与[发布索引][zk-release]。
- 默认讨论**普通全局 Session、投票参与者使用简单多数派、正常持久化配置、非拜占庭崩溃／恢复与网络分区模型**。Observer 不计入投票成员数；层次／加权 Quorum、显式只读降级等例外会单独说明。
- **ZAB 原始设计**依据 Junqueira、Reed、Serafini 的 DSN 2011 论文；**ZooKeeper 实现**依据本版源码及 Apache Zab1.0 说明。两者的阶段名称、Leader 选择条件和消息编码不能机械互换。[ZAB 原论文][zab-paper]与[实现协议说明][zab-wiki]分别引用。
- **Raft**依据 Ongaro、Ousterhout 的 **2014 扩展论文**，不是把 etcd 后续的 PreVote、CheckQuorum 等优化当成原论文定义；**Paxos**依据 Lamport 的 **Paxos Made Simple（2001）**，分别讨论 single-decree Paxos 与多实例复制状态机。[Raft 原论文][raft-paper]、[Paxos 原论文][paxos-paper]。
- 对比 etcd 使用 **v3.6 文档，相关实现固定 v3.6.0**；Redis 锁文档为滚动入口，涉及 Redis 8.4 的新命令另标；Eureka Wiki 用来说明设计取舍，不把历史默认时间当作所有部署的配置。
- **排序为面试经验上的预估频率，并非统计调查。** 按要求先列 11 道 ZooKeeper 实现题，再列 11 道通用协议题，**两个部分各自按预估频率降序**；同星内部也按经验排序。五星为极高频，四星为高频，三星为较少见但有区分度。
- 标准答案以协议交互、持久状态、提交与应用边界为重点；示意时序省略认证、重传、错误码等支线。文末说明核对范围，**静态源码阅读与论文核对不等于集群故障实验**。

## 先纠正这些版本与概念边界

| 常见简化说法 | 本文使用的准确口径 |
|---|---|
| 所有 Watch 都是一次性的 | **标准 Watch** 一次性；**3.6.0** 起有持久／持久递归 Watch，但仍不是可重放的可靠事件日志。 |
| 临时节点断连就删除 | TCP 断连不等于 Session 过期；普通临时节点在会话结束／过期后，由集群处理并删除。 |
| TTL 节点到点立即删除 | **3.5.3** 加入；默认关闭，满足未修改、无子节点等条件后成为异步删除候选；与 Session 不同。 |
| Reconfig 从 3.5 起支持，所以默认可调用 | **3.5.0** 引入；**3.5.3** 起默认禁用，需开启 `reconfigEnabled`，并满足权限、配置及 Quorum 条件。 |
| Observer 是新版本才有的只读 Follower | **3.3.0** 已引入核心功能；Observer 不投票，但能承接客户端读和转发写，不等于少数派只读模式。 |
| FLE 只按 zxid、myid 排序 | 3.9.4 的 `totalOrderPredicate()` 先比 **peerEpoch**，再比 **zxid**，最后比**候选者 ID**；选举轮次是另一字段。 |
| `sync()` 后读取必然线性一致 | 3.9.4 Internals 明确：`sync` **不是 Quorum 操作**，不能无条件保证最新数据。 |
| 奇数节点是协议正确性的必要条件 | 多数派交集才是核心；偶数规模也能工作，只是通常没有相对前一个奇数规模的额外容错收益。 |
| 多数派 ACK 就表示所有节点已应用 | ACK、提交、状态机应用、客户端收到成功响应是不同事件。 |
| 共识保证分布式锁保护的所有外部操作安全 | 共识保护协调状态；旧持有者的外部写入仍需资源端 **fencing／幂等**。 |

版本依据：[Programmer's Guide][zk-prog]、[Reconfig][zk-reconfig]、[3.3.0 历史变更][zk-33changes]、[FLE 源码][zk-fle]、[一致性说明][zk-internals]。

## 题目索引

| 编号 | 题目 | 预估流行度 |
|---|---|---|
| 1 | [一致性、旧读与 sync 的保证边界](#q01) | ⭐⭐⭐⭐⭐ |
| 2 | [ZAB 恢复、广播与 zxid](#q02) | ⭐⭐⭐⭐⭐ |
| 3 | [FastLeaderElection 的投票与激活](#q03) | ⭐⭐⭐⭐⭐ |
| 4 | [Watch 语义、漏变更与持久监听](#q04) | ⭐⭐⭐⭐⭐ |
| 5 | [Session、心跳与临时节点故障检测](#q05) | ⭐⭐⭐⭐⭐ |
| 6 | [奇数节点、Quorum 与脑裂](#q06) | ⭐⭐⭐⭐⭐ |
| 7 | [临时顺序节点锁与应用 Leader 选举](#q07) | ⭐⭐⭐⭐ |
| 8 | [ZNode、Stat、版本与 multi](#q08) | ⭐⭐⭐⭐ |
| 9 | [事务日志、快照与 DIFF／TRUNC／SNAP](#q09) | ⭐⭐⭐⭐ |
| 10 | [Leader、Follower 与 Observer 分工](#q10) | ⭐⭐⭐⭐ |
| 11 | [ZooKeeper Reconfig 的安全机制](#q11) | ⭐⭐⭐ |
| 12 | [ZAB 与 Raft 的本质区别](#q12) | ⭐⭐⭐⭐⭐ |
| 13 | [Paxos、Multi-Paxos 与复制状态机](#q13) | ⭐⭐⭐⭐⭐ |
| 14 | [Raft 任期、投票与选举安全](#q14) | ⭐⭐⭐⭐⭐ |
| 15 | [Raft 日志修复、提交与完整性](#q15) | ⭐⭐⭐⭐⭐ |
| 16 | [CAP、FLP、安全性与活性](#q16) | ⭐⭐⭐⭐ |
| 17 | [ZooKeeper、etcd 与 AP 注册中心取舍](#q17) | ⭐⭐⭐⭐ |
| 18 | [ZooKeeper 锁与 Redis 锁的可靠性](#q18) | ⭐⭐⭐⭐ |
| 19 | [线性一致读、ReadIndex 与租约读](#q19) | ⭐⭐⭐⭐ |
| 20 | [接收、持久化、选定、提交与应用](#q20) | ⭐⭐⭐ |
| 21 | [成员变更、联合共识与重配置](#q21) | ⭐⭐⭐ |
| 22 | [未知结果、重试与 exactly-once 边界](#q22) | ⭐⭐⭐ |

## 第一部分：ZooKeeper 自身的实现机制

<a id="q01"></a>
### 1. ZooKeeper 如何保证一致性？为什么普通读可能返回旧数据，`sync()` 能保证什么？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **先按操作类型回答，而不是只说“CP”。** 写操作由 Leader 排序，经过必要 Quorum 确认后有序提交，成功写具有线性一致性。普通 `getData/getChildren/exists` 不执行读 Quorum，可在连接的服务器本地状态机上完成，包括 Follower、Observer 或 Leader；**普通读不是线性一致读**。
- **顺序一致性不要求跨客户端的实时先后关系。** 普通读可嵌入一个尊重各客户端自身程序顺序的串行历史。同一 Session 的请求顺序、已观察进度与切换服务器时的视图约束，比“每次随机读一个副本”更强；但不等于不同客户端在同一物理时刻看到同一值。
- **典型旧读时序：** A 对 `/config` 写入 1 已成功，B 随后经另一 Follower 读取。B 的 Follower 可能已经接收／持久化提案，但尚未收到 COMMIT 或尚未应用，因而仍返回 0。A 成功不要求所有副本都追平；A、B 通过外部通信建立的实时顺序，也不是普通读自动保障的属性。
- **`sync(path)` 是同步进度的屏障，不是遍历该 path 子树。** Follower 将同步请求交给 Leader；`Leader.processSync()` 在尚有 outstanding proposal 时，把请求挂到相应提案进度的 `pendingSyncs`，待提交后回送 SYNC；没有待提交提案时可以直接回复。客户端应等待同步回调成功，再在同一会话中读，正常 Leader／连接条件下可降低连接副本落后的影响。
- **必须补上严格保证边界。** 3.9.4 Internals 明确说：`sync` 不是 Quorum 操作，`sync + read` 也不严格保证最新数据。旧 Leader 尚未发现失去领导权等极端窗口，可能响应过时的同步请求。不能说“每个 sync 都向多数派确认当前 Leader，因此天然等价于 Raft ReadIndex”。
- 若需要更强实时顺序，可按官方说明，在同一会话中**真正成功完成一次 Quorum 写操作后再读取**，让后续读尊重该写的顺序；仅发送写请求或写超时都不够。是否值得用无业务意义写入换强读，需要评估权限、额外日志与吞吐成本，不能把它当普通读的默认行为。

```text
A -> Leader: setData(/config, 1)
Leader -> Quorum: PROPOSAL -> durable ACK -> COMMIT
Leader -> A: success
B -> lagging Follower: getData(/config) -> 0   # 普通读允许旧值
B -> Follower -> Leader: sync; wait callback; then read
# 正常同步路径有帮助，但 sync 自身没有每次多数派确认领导权的保证。
```

#### 区分度追问

如果 A 成功写入后通过 HTTP 通知 B 读取，为什么不能用“客户端顺序一致性”证明 B 必须读到新值？候选人应区分**单客户端程序顺序、外部实时顺序、Quorum 同步与副本 apply 进度**。

#### 来源与实现入口

[Internals：Consistency Guarantees][zk-internals]、[Programmer's Guide：Consistency Guarantees][zk-prog]；源码 `Leader.processSync()/sendSync()` 见[Leader][zk-leader]，请求／提交顺序见[CommitProcessor][zk-commit]。

<a id="q02"></a>
### 2. ZAB 如何完成崩溃恢复与消息广播？Proposal → ACK → COMMIT 和 zxid 如何协作？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **面试可概括为“恢复／建立 Leader”和“正常广播”两个大阶段，但恢复不只是选票。** 选出候选者后，还要建立新的 epoch、协调历史并得到 NEWLEADER 的必要 Quorum 确认，才开始对外处理正常写。原始论文细分为 **Discovery、Synchronization、Broadcast**；不要把“FLE 返回 Leader”当成恢复完成。
- **zxid 是 64 位事务标识：高 32 位 epoch，低 32 位计数器。** 在同一 epoch 中由 Leader 递增分配，换 epoch 后高位推进；比较 `(epoch, counter)` 可得到全局事务顺序，并识别历史所属的领导周期。它不是每个 API 的独立序号：普通读不分配写事务 zxid，`multi` 内多个操作也不能简单理解为多个独立提交。
- **写入主线：** 客户端连接 Follower 时，由其请求处理链转发给 Leader；Leader 的 `PrepRequestProcessor` 做权限、版本、状态校验并构造事务，`ProposalRequestProcessor` 发起复制。Leader 将带 zxid 的 **PROPOSAL** 发给投票 Follower，并对本机提案走日志持久化支链。
- **ACK 的含义是接受并完成要求的日志同步，不是已经应用。** Follower 收到 PROPOSAL，经 `logRequest()` 交给 `SyncRequestProcessor`，在正常持久化配置下批量写日志并同步，再经 `SendAckRequestProcessor` 发 ACK。Leader 自身也在相应日志路径后贡献 ACK。批量 fsync 不改变每个提案的顺序要求。
- **Leader 收到必要 Quorum ACK 后有序提交。** `processAck()/tryToCommit()` 检查法定集合和前序提案，广播 **COMMIT**，将本地请求交给 `CommitProcessor`；Follower 收到 COMMIT 后匹配此前排队事务，再进入最终状态机应用。`FinalRequestProcessor` 调用事务处理更新 DataTree，并安排响应／Watch；**不是收到任意 ACK 就修改全部副本**。
- **安全性来自 epoch 围栏、Quorum 交集和历史恢复共同作用。** 旧 Leader 即使还自认有效，也不能在失去必要 Quorum 后持续提交新写；新 Leader 必须继承不能丢弃的已提交历史，不能仅以“计数器更大”覆盖其他节点。
- 外形类似“提议—确认—提交”的两阶段流程，**但不是跨资源事务 2PC**：ZAB 对同一日志做多数派复制，而不是等待所有独立资源管理器表决。也不应把“像 2PC”扩展为“Leader 崩溃后只能永久阻塞”。3.9.4 对低 32 位即将耗尽设置重选／新 epoch 防护，不让计数器静默回绕破坏顺序。

```text
                      +-> Leader 本机日志同步 -> ACK --+
客户端 -> Leader -----+                                +-> Quorum 满足
                      +-> Follower: PROPOSAL -> log -> ACK+
                                                        |
                   Leader/Follower: COMMIT -> ordered apply -> response
```

#### 区分度追问

提案已被多数派持久化，但 Leader 在发送 COMMIT 前宕机，能否直接把该提案删掉？正确回答应涉及**客户端结果未知、新 epoch 的历史选择**，而不是“没看到 COMMIT 的一律删除”。

#### 来源与实现入口

[ZAB 原论文 §§IV–V][zab-paper]、[Zab1.0 实现说明][zab-wiki]；[Leader.propose()/processAck()/tryToCommit()][zk-leader]、[Follower.processPacket()][zk-follower]、[SyncRequestProcessor][zk-sync]、[FinalRequestProcessor][zk-final]。

<a id="q03"></a>
### 3. FastLeaderElection 如何投票、比较候选者并确认 Leader？为什么选举成功还不等于恢复完成？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- 节点进入 **LOOKING** 后，`lookForLeader()` 推进本地 `logicalclock`，通常以自己为初始候选，向投票参与者发送 Notification。通知不只是三个数：包括 **候选 Leader ID、候选 zxid、electionEpoch、peerEpoch、发送者 sid、状态及协议版本**。`sid` 是投票者，不一定是候选者。
- **两个 epoch 必须分清。** `electionEpoch` 对应本次选举逻辑轮次：收到更高轮次通知，会调整轮次并重整票集；低轮次通知不能拿来凑本轮多数。`peerEpoch` 是参与比较的候选历史的 Leader epoch，参与者初始取持久化 `currentEpoch`；不能把它当“已进行了几轮投票”。
- 3.9.4 的 `totalOrderPredicate()` 排除无投票权候选者，然后按 **`peerEpoch` 更大 → zxid 更大 → 候选 ID 更大** 做字典序比较。只有在 peerEpoch 相同时，“zxid 大优先，zxid 相同再比 myid”才完整。候选 zxid 是最后已记录历史的标识，**不一定是最后已提交事务**。
- 收到同轮更优候选，节点更新自己的提案并重新广播，票不是业务层一次性“投完不能再改”。接收方按发送者 ID 保存最新通知，避免同一节点重复计票；`getVoteTracker()` 使用 `QuorumVerifier` 收集支持同一有效 Vote 的成员，`hasAllQuorums()` 判断法定集合。普通配置才可简化为超过半数。
- 达到法定支持后，还有 `finalizeWait` 检查是否出现更优提案；加入已存在的集群还需校验相应节点确实声明 LEADING。结束选举后进入 LEADING／FOLLOWING／OBSERVING，**之后才进行新 epoch 建立、历史同步与 NEWLEADER 确认**。
- **较新历史优先，是为了更容易构建安全的继承历史，而非偏爱大 ID。** 若只比 ID，选出的节点可能缺少更多事务，恢复工作和安全检查更复杂。也不能说“全世界 zxid 最大者必定当选”：暂时离线或不在选举 Quorum 内的节点可能有更长未提交尾部，协议必须处理它重连后的同步。

```text
# 仅表达候选排序；不替代轮次过滤、状态处理与 Quorum 判定。
better(candidate, current) =
    candidate.peerEpoch > current.peerEpoch
    or (peerEpoch 相同 and candidate.zxid > current.zxid)
    or (peerEpoch、zxid 均相同 and candidate.id > current.id)
```

#### 区分度追问

一个节点多次发来支持同一候选者的通知，能不能贡献多票？一个全局更长但未参加选举的日志，能不能迫使已激活 Leader 直接交出位置？应回答**按成员去重、配置法定集合与恢复合法性**。

#### 来源与实现入口

[FastLeaderElection.Notification、lookForLeader、totalOrderPredicate、getVoteTracker][zk-fle]、[QuorumPeer 状态机][zk-quorumpeer]、[Leader 激活过程][zk-leader]。

<a id="q04"></a>
### 4. Watch 的注册、触发与重注册语义是什么？为什么不能把它当作可靠事件流？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **标准 Watch 是一次性触发。** `getData/getChildren/exists` 可在服务端处理读取时注册相应监听；DataTree 应用变化后触发对应 Watch，通知通常包含事件类型、路径和连接状态，**不是完整的新值或可重放事务日志**。触发后移除；客户端要继续监听，需重新注册。
- `getData` 关注节点数据／删除，`getChildren` 关注子节点集合变化，`exists` 可关注尚不存在节点的创建；不能把监听父节点的数据变化当成递归监听整棵子树。连接状态事件还应与节点变更事件区别处理。
- **丢失的是逐次变更的观察能力，不一定是第一次触发通知本身。** 从事件触发、客户端收到事件到下一次注册之间，可能发生多次变更。客户端收到的是变化提示，随后读取可能已经是最后状态，而不是每个中间状态。不能简单说“服务端会把所有中间事件合并成最后一个完整快照”。
- 推荐模式是**“主动读取并在同一次 API 调用中安装 Watch → 收到事件后再读取并重装”**。这样避免自行拆成“先读后注册”的额外竞态，但仍不能消除一次性 Watch 的重新注册间隙。客户端事件线程上的长耗时回调会进一步延迟处理。
- **断连期间不接收 Watch，重连不是历史逐条回放。** 一个对尚不存在节点设置的 exists Watch，如果节点在断连期间创建又删除，可能漏掉整个变化。重连后要重读关心的状态；会话过期后重建会话、监听和临时节点，不能继续信任旧缓存。
- **版本差异：3.6.0 引入 `addWatch()` 持久及持久递归模式。** 持久 Watch 不因触发而移除；递归模式覆盖指定节点及后代，且不产生冗余的 `NodeChildrenChanged`。官方说其他触发语义／保证与标准 Watch 基本一致，不能据此声称可靠补齐断连历史。
- 锁和选举应把 Watch 当**唤醒／缓存失效信号**，每次被唤醒都重新确认当前子节点和自己的资格。要逐条处理不可遗漏的事件，应设计持久队列、事件日志或版本／游标补偿，而不是单靠 Watch。

#### 区分度追问

节点先从 A 改成 B，再改成 C，回调只收到一次 `NodeDataChanged`，这是否违反 ZooKeeper 的一致性？应区分**事务顺序保证与订阅者逐事件交付保证**。

#### 来源与实现入口

[Programmer's Guide：Watches、Persistent Recursive Watches、Things to Remember][zk-prog]；API 注册与客户端事件处理见[ZooKeeper][zk-api]、[ClientCnxn][zk-clientcnxn]。

<a id="q05"></a>
### 5. Session、心跳与临时节点如何实现故障检测？断连和会话过期有什么区别？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- 客户端库建立带 Session ID 的会话，维护连接、重连和心跳；**会话跨 TCP 连接存在**。切换连接服务器不必创建新会话，也不应只因一次 TCP 中断就认定所有临时节点已删除。
- Session Timeout 由客户端请求、服务端协商；默认最小值约为 `2 * tickTime`、最大值约为 `20 * tickTime`，可以配置上下界。客户端心跳与有效请求使会话保持活跃；Follower 通过 Learner 交互汇报会话 touch，普通全局会话的到期判定由集群／Leader 的会话跟踪逻辑管理，不是客户端本地定时器说了算。
- **心跳不必每次变成多数派写事务，但过期清理必须进入一致状态。** Leader 判定会话到期，产生 `closeSession` 处理；其事务经过复制提交和状态机应用，删除该会话拥有的临时节点，并触发监听。临时节点不能拥有子节点，且寿命绑定会话，而不是绑定创建它的某个业务线程。
- 用于服务发现时，服务进程建立 Session 并创建临时实例节点；会话结束后集群删除节点，发现端收到 Watch 提示后重读列表并更新缓存。**注册表变化、通知接收、客户端缓存更新不是同一个瞬间**，真实请求仍需超时与失效实例容错。
- Timeout 短则故障摘除快，但网络抖动、长 GC、调度暂停更容易误判；Timeout 长则抗抖动，但下线检测更慢。这是**不完美故障检测器**，不能凭超时证明进程已经停止。
- 网络隔离时，集群可能已使会话过期，而旧客户端尚未收到 Expired，因为它无法通信。新客户端可取得锁／领导资格，旧进程恢复后却仍可能执行外部任务。安全业务必须暂停失联期间的危险操作，并用资源端 fencing；“临时节点会自动删”不能自动停止旧线程。
- `ConnectionLoss`／请求超时还可能表示“事务已提交但响应丢失”。断连是可恢复连接状态，过期是旧会话失效，操作结果未知又是另一维度，不能混成统一的确定失败。

#### 区分度追问

客户端还没有收到 `Expired`，是否能证明自己仍拥有锁？应回答**集群判定先于失联客户端获知，节点资格与进程存活不同**。

#### 来源与实现入口

[Programmer's Guide：Sessions、Ephemeral Nodes][zk-prog]、[ClientCnxn][zk-clientcnxn]；[SessionTrackerImpl][zk-sessiontracker]、[PrepRequestProcessor 的 closeSession 处理][zk-prep]。

<a id="q06"></a>
### 6. 为什么通常部署奇数个投票节点？多数派机制如何避免脑裂？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- 简单多数派配置下，投票成员数为 N，法定数量为 **`floor(N / 2) + 1`**。两个集合若都超过 N 的一半，就不可能互不相交；至少有一个共同成员，能通过其持久化历史／epoch 约束连接前后两轮决策。
- 能容忍的投票节点故障数为 **`floor((N - 1) / 2)`**：3／4 个成员均容忍 1 个故障，5／6 个均容忍 2 个。偶数部署不是错误，但通常多付出一个节点成本却不增加容错；更多投票者还可能增加复制、网络和运维成本。
- 网络分区之后，只有拥有必要投票 Quorum 的一侧能完成合法 Leader 建立并持续提交新写；少数派不能靠“自己选一个 Leader”获得写权限。旧 Leader 失去法定支持后也不能持续提交。若所有分区都不满足 Quorum，则整个集群暂停正常写服务。
- **“不会脑裂”应指不会有两个互不相容的合法提交历史，而不是永远只有一个进程自认 Leader。** 故障检测存在延迟，旧 Leader 和新 Leader 可短暂同时自认有效；epoch 围栏与必要 Quorum 才限制旧 Leader 的写提交能力。
- Quorum 交集**本身不是完整证明**。交集成员还必须保留相关历史／承诺，恢复过程正确继承；若节点丢失磁盘却仍以原成员身份无条件投票，或人工改配置形成两个不同成员宇宙，数人数不能补救协议规则被破坏。
- **少数派服务例外：** 正常服务在不能建立 Leader 时不可用，但 3.9.4 可显式开启 `readonlymode.enabled` 的只读降级，并需客户端允许只读连接。此时本地数据可能陈旧，不能写，也不恢复正常强保证。不要把“少数派拒绝正常服务”写成“任何配置下都不可能读”。
- Observer 不计入 N，不增加投票 Quorum 容错。层次／加权 Quorum 应依据 `QuorumVerifier` 的规则分析，不直接套简单 `N/2 + 1`。

#### 区分度追问

5 个投票节点分成 2／2／1，为什么没有一侧可继续写？若再加入 10 个 Observer，会改变答案吗？应解释**投票资格而非总进程数**。

#### 来源与实现入口

[Internals：Quorums][zk-internals]、[QuorumPeer][zk-quorumpeer]、[ReadOnlyZooKeeperServer][zk-ro]。

<a id="q07"></a>
### 7. 如何通过临时顺序节点实现分布式锁和应用 Leader 选举？如何避免惊群与竞态？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- 在持久父路径下创建带唯一请求标识的 **EPHEMERAL_SEQUENTIAL** 节点，例如 `/locks/resource/<guid>-lock-0000000042`。列出竞争节点，按顺序后缀比较，最小序号者获得锁；解锁删除自己的节点，会话过期也会清理节点。公平性是**成功创建竞争节点的服务端排序**，不保证按客户端墙上时钟的调用时间公平。
- 不是最小者时，**只监听自己直接前驱的删除**，而不是所有竞争者监听父目录。一次释放通常只唤醒下一位，避免大规模惊群。应用 Leader 选举可采用相同原语，由最小节点代表应用主角色；它和 ZooKeeper 集群自身的 FLE 选举是两件事。
- **必须处理列举与监听之间的竞态。** 找到前驱后调用 `exists(predecessor, watcher)`：若返回 null，说明前驱已不存在，应立即重新列举竞争资格；若存在则等待通知。被唤醒仍重新读列表并判断，而不是直接认定自己已经持锁。
- 网络异常可能让顺序 create 已成功但客户端不知道路径。若盲目再 create 会留下多个竞争节点；可在名称中带 GUID，重连后查询已有节点，识别同一次请求，避免重复。重复候选的清理、会话过期后的重建也应纳入状态机。
- **临时节点保证资格清理，不保证外部资源互斥。** 持有者长暂停后会话过期，新持有者已获得资格，旧持有者恢复却仍可写数据库。资源端应验证单调 fencing token，持久保存已接受的最大值，拒绝旧 token；协调端随机 GUID 只用于身份／去重，不是单调 token。
- 不可无条件把任意顺序后缀当永久全局 fencing token：序号作用于父命名空间，存在有符号计数器边界，父路径重建也可能重置语义。需设计受控且不回退的序号来源、资源端比较规则和恢复流程；排序带不同 GUID 的名称时，也不能直接用整个字符串字典序代替序号比较。
- 配置中心可用持久节点存小配置并用版本检查修改、Watch 失效后重读；服务发现可用临时实例节点。共同点是**低频变更、小元数据、清晰资格和版本边界**，不是让协调集群承载所有业务数据。

```text
loop:
    children = list_children(parent)
    if own_node is lowest_sequence(children): return acquired
    predecessor = immediate_predecessor(own_node, children)
    if exists(predecessor, watch) is null: continue
    await notification_or_connection_state_change
    # 唤醒后回到 loop；事件本身不是授予锁的证明。
```

#### 区分度追问

前驱在 `getChildren()` 之后、`exists()` 之前已经被删除，为什么不会永远等不到通知？再追问：锁服务正确，旧进程为何仍可能破坏外部数据？

#### 来源与实现入口

[Recipes：Locks、Leader Election、Recoverable Errors][zk-recipes]、[WriteLock 示例实现][zk-locksource]、[Programmer's Guide：Sequential Nodes 与 Sessions][zk-prog]。资源端 fencing 为基于故障模型的工程推论，不是 Recipes 自动提供的保证。

<a id="q08"></a>
### 8. ZNode、Stat、版本号和 `multi()` 如何构成协调原语？为何不适合存储大量业务数据？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- 数据模型是**路径命名的 ZNode 树**，每个节点有数据、子节点信息、ACL 和 Stat；不是普通文件系统，也不是共享内存。持久节点不随会话结束删除；临时节点绑定会话且不能有子节点；顺序模式在创建路径后追加父命名空间中的计数后缀，可与持久／临时模式组合。
- Stat 中 **`czxid/mzxid/pzxid`** 分别表示创建、数据修改、子节点集合修改的事务位置；**`version/cversion/aversion`** 分别计数数据、子节点集合、ACL 的变化。`ephemeralOwner` 表示临时节点的 Session ID。父节点新增 child 不等于父节点数据 `version` 增加，也不能把本节点版本当全局 zxid。
- `setData/delete` 等可携带期望 version，Leader 在事务准备时校验，冲突返回 `BadVersion`；`-1` 表示不检查版本。**先 get 再无条件 set 不是原子 CAS**。版本检查适用于配置更新和乐观并发，但不替外部数据库完成事务。
- 原子写 **`multi()`** 把一组 create／setData／delete／check 等操作作为一个原子提交边界，全部成功或失败；可用 `check + 修改` 表达协调条件。不要扩展成任意 SQL 事务、跨外部资源原子提交，也不要把 `multiRead` 的读批处理混成原子写事务。
- **Container：3.5.3 加入。** 最后一个 child 删除后，父节点成为未来清理候选；客户端创建新 child 仍需处理父节点已清理的 `NoNode`，必要时重建。它不是永久保持存在的锁父目录。
- **TTL：3.5.3 加入，默认禁用。** 持久／持久顺序 TTL 节点在 TTL 内未修改、且没有 child 时成为服务端删除候选；开启扩展类型需按 Admin 配置，例如 `zookeeper.extendedTypesEnabled`。到期不是精确定时器，也不是临时节点的 Session 替代品。
- 节点数据设计为小元数据，默认大小约 1 MiB，实际还受 `jute.maxbuffer`、编码及请求约束影响。DataTree 在内存中维护，写集中经过 Leader 和日志复制，大节点、大量高频写、密集 Watch 会放大网络、内存、持久化和事件处理开销；ZooKeeper 更适合协调，不适合做高吞吐业务数据库或大对象存储。

#### 区分度追问

两个客户端都读到 version=7，分别执行 `setData(..., 7)`，为什么只有一个可成功？如果改为 `-1`，协议仍然有序，为什么业务层却可能丢失更新？

#### 来源与实现入口

[Programmer's Guide：Data Model、Stat、TTL、Container][zk-prog]、[Admin 配置][zk-admin]；[ZooKeeper API][zk-api]、[PrepRequestProcessor 校验与 multi 处理][zk-prep]。

<a id="q09"></a>
### 9. 事务日志、快照和 DIFF／TRUNC／SNAP 如何配合完成故障恢复？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **事务日志与内存状态机承担不同职责。** 日志记录有序事务，支持持久化和重启重放；DataTree 是服务请求的已应用状态。Follower 已写入日志不意味着客户端读已经看到该事务，重启本地重放也不意味着节点已完成和集群的历史对齐。
- **快照不是完全停机后的精确瞬时镜像。** ZooKeeper 采用 fuzzy snapshot：序列化期间仍可能有事务更新，快照内容可能混入不同时间的节点状态。快照起始事务位置与覆盖该位置之后的日志共同用于恢复，不能只保留文件名晚于快照的日志就认为一定安全。
- `FileTxnSnapLog.restore()` 加载可用快照，再由 `fastForwardFromEdits()` 重放必要事务，利用恢复逻辑处理重复／已反映状态。最终仍需向合法 Leader 同步；不能把“有 snapshot 文件”当作“已确认可提供正常服务”。自动清理应遵循保留快照和对应日志的规则，人工删除日志要特别谨慎。
- **DIFF** 用于有足够可用共同历史时补齐缺少的事务；**TRUNC** 用于截断需要丢弃的分叉／超前尾部，再同步选定历史；**SNAP** 用于日志覆盖不足等情形，通过状态传输恢复，然后接续同步期间排队的事务。选择还涉及内存提交日志、磁盘日志及新 epoch 边界，不是只比较两个 zxid 数值。
- **选举、epoch 确认与历史同步是一个安全整体。** Follower 报告历史和 epoch，Leader 检查其可继承性；遇到不符合建立条件的更高历史，不能无条件覆盖，可能放弃激活重新选举。同步与 NEWLEADER 的持久化／Quorum 确认结束后，UPTODATE 才允许 Learner 进入服务状态。
- **未提交尾部不是“重启后全部删除”。** 有的记录会被选入新 Leader 的初始历史，随后提交；有的分叉尾部会截断。安全要求是已经提交、或已经被客户端可靠观察的历史不能在合法恢复中消失。客户端没收到响应不代表日志一定能丢弃。
- 三种恢复动作不改变共识的持久性前提。磁盘损坏、错误备份恢复、手工建立两个相同名义配置的集群，不属于仅靠正常 Quorum 自动修复的普通节点重启；需要按运维恢复协议处理。

#### 区分度追问

如果快照不是某一瞬间的完整树，为什么还能恢复？再追问：一个 Follower 的 zxid 比 Leader 大，为什么既不能直接认定它应当接管，也不能直接把它的全部尾部删掉？

#### 来源与实现入口

[Internals：Logging 与 Leader Activation][zk-internals]、[FileTxnSnapLog.restore()/fastForwardFromEdits()][zk-snaplog]、[LearnerHandler.syncFollower()][zk-learnerhandler]、[Learner.syncWithLeader()][zk-learner]、[Leader 激活检查][zk-leader]。

<a id="q10"></a>
### 10. Leader、Follower、Observer 各自处理哪些请求？Observer 能提升哪些能力？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **Leader** 负责正常写的准备、排序、复制和提交协调，也可服务本地读；**Follower** 是投票参与者，参与选举及提案 ACK，承接本地读并把需要 Leader 处理的写转发；**Observer** 是非投票 Learner，学习提交历史并服务客户端，但不贡献选举和写提交票。
- Observer 收到的正常提交消息为 **INFORM**，包含已经提交的事务；它不按投票 Follower 的 PROPOSAL／ACK 流程给 Leader 凑多数。其持久化与应用仍需正确完成，但“存了日志”不让它自动成为投票者。
- 因此 Observer 可分担客户端连接、读与 Watch 等负载，也可把远端访问和投票关键路径隔离，避免把每个跨地域副本都加入多数派等待。增加 Observer **不会直接提高单 Leader 的写排序能力，也不会增加投票故障容忍数**。
- Observer 普通读仍可能落后；“读节点不投票”不等于“读之前自动确认多数派”。接受客户端写表示能转发写到 Leader，不表示允许它独立提交写。
- 扩容并非无成本：提交历史仍需传输，Observer 要维护状态、连接与监听，Leader／网络仍有复制和通知负担。ObserverMaster 等实现机制可改变转发拓扑，但不能取消必要的投票 Quorum。
- **版本与概念边界：3.3.0 已引入 Observer 核心功能。** Observer 是正常集群的非投票成员；少数派显式只读模式是失去正常 Quorum 后的降级状态，两者不能混称。将 Observer 改为 Participant 应通过安全成员变更，不能只在本地改一个角色字段。

#### 区分度追问

“3 个 Participant 加 10 个 Observer 可以容忍 6 个节点宕机”为什么没有意义？应进一步说明**哪些节点故障、是否还存在两个可连接的投票成员**。

#### 来源与实现入口

[Observers Guide][zk-observers]、[3.3.0 CHANGES：ZOOKEEPER-368][zk-33changes]、[Observer.processPacket()][zk-observer]、[SyncRequestProcessor 的 Observer 路径][zk-sync]。

<a id="q11"></a>
### 11. Reconfig 如何安全改变集群成员？为什么不能直接改配置就认为变更完成？

**预估流行度：⭐⭐⭐**

#### 标准答案要点

- **3.5.0 引入动态重配置；3.5.3 起默认禁用。** 需开启 `reconfigEnabled`，满足认证／配置 ACL 等要求。成员信息属于动态配置，静态参数仍有单独的配置生命周期；不是任意文件内容都能通过 Reconfig 热更新。
- 客户端可提出增量加入／移除，或提交完整新配置；配置包含成员地址、Participant／Observer 角色等。需要把变更作为有序协议事务处理，不能让不同节点各自加载不相关的新集合，否则前后两个“多数派”可能没有安全联系。
- **加入节点要先连接并追平。** 本版重配置要求新配置有足够与 Leader 连接、同步的成员满足其 Quorum；仅创建 Pod／进程不等于取得可计入新配置的有效票。
- 重配置提案以及其待定期间的有关后续提案，关联**旧、新两个 QuorumVerifier**，必须各自满足所需 Quorum。`hasAllQuorums()` 不是把两组成员取并集后算一个多数；重叠成员可在两个配置中分别计数，但不能替代任一配置自身的判定。
- Leader 在有序提交重配置时激活新配置；如果旧 Leader 仍是合格参与者可继续领导，否则可选指定新 Leader，通过 **COMMITANDACTIVATE／INFORMANDACTIVATE** 等机制交接。移除 Leader、改成 Observer 或改变关键地址，可能引起短暂不可用，不承诺零停机。
- **不是 Raft 原论文两条配置日志的同名实现。** 两者都需要解决前后配置的安全衔接，但 ZooKeeper 本版的提案关联、激活消息和 Leader handoff 有自己的机制；不能把 Raft `Cold,new → Cnew` 的规则逐行套过来。
- 配置变更后仍要处理发现信息、客户端连接列表与被移除节点的运维生命周期。服务端不再计它的票，不等于进程会被自动删除；对变更失败、结果未知和重试必须按当前配置版本确认。

#### 区分度追问

为什么“旧配置 3 个节点和新配置 3 个节点，加起来有 4 个 ACK”不能证明变更安全？应回答**两个配置各自的 Quorum、节点追平与有序激活**。

#### 来源与实现入口

[Dynamic Reconfiguration Guide][zk-reconfig]；[Leader.propose()/tryToCommit()/getDesignatedLeader()][zk-leader]、[LearnerHandler 与激活交互][zk-learnerhandler]。

## 第二部分：分布式一致性协议的通用原理

<a id="q12"></a>
### 12. ZAB 与 Raft 的共同点和本质区别是什么？选举、恢复与日志复制如何取舍？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- 共同点是**单个正常领导者组织有序复制、必要 Quorum 确认、恢复后保持已提交历史、按序应用状态变化**，都能在非拜占庭故障下构建复制状态机。仅有这些共同点，不能证明消息、选举和提交规则可以互换。
- **ZAB 原论文面向 primary-backup 的增量状态广播，特别定义 primary order。** Local primary order 保留同一 Primary 的广播顺序；global primary order 约束不同 epoch 的交付先后；primary integrity 要求新 Primary 在广播新状态变化前交付必须继承的旧历史。它不只是给消息加递增序号，也不等同于任意跨客户端因果广播。
- **ZAB 原始流程：** Leader oracle 给出候选者；Discovery 用 `CEPOCH → NEWEPOCH → ACK-E` 建立新 epoch，并从 Quorum 中按已确认 Leader epoch、再按最后 zxid 选择初始历史；Synchronization 用 `NEWLEADER` 及 Quorum ACK／提交使历史一致；之后 Broadcast 正常提议／确认／提交。**Oracle 指定候选者本身不足以建立领导权**。
- **ZooKeeper FLE 是具体实现，不是原论文 Oracle 的定义。** 本版按 peerEpoch、zxid、候选 ID 等规则投票，后接激活和同步。实现的 FOLLOWERINFO／LEADERINFO／ACKEPOCH 等消息与论文抽象名应分开标识。
- **Raft 原论文强调可理解性与强 Leader 的日志管理。** `RequestVote` 把任期和“候选日志是否至少一样新”结合起来，`AppendEntries` 用前序 index／term 检验前缀，提交有本任期条目限制；安全性明确分解为 Election Safety、Log Matching、Leader Completeness、State Machine Safety 等属性。
- ZooKeeper 采用 ZAB 很适合其长期运行的协调服务和小元数据架构，但这不意味着 Leader 永不缺席、ZAB 只能做协调服务、或 Raft 只适合业务数据库。etcd 等选择 Raft，可归因于协议描述清晰、实现生态、可审计性及产品工程选择，**不是证明 ZAB 已失效或一致性更弱**。

| 对比项 | ZAB 原始设计／ZooKeeper 实现 | Raft 2014 原论文 |
|---|---|---|
| 标识与持久状态 | zxid=`(epoch,counter)`；新 epoch 承诺及确认历史；FLE 另有 electionEpoch | term、votedFor、带 index／term 的日志 |
| 建立领导者 | 原论文 Oracle + Discovery + Synchronization；ZooKeeper 用 FLE + 激活 | RequestVote 本任期多数票 + 日志新旧限制 |
| 历史协调 | 新 Primary 先建立可继承初始历史，再广播 | Leader 只追加自身日志，Follower 按前缀匹配修复冲突 |
| 正常复制 | PROPOSAL／ACK／COMMIT 的有序广播 | AppendEntries／回复、matchIndex 与 commitIndex 推进 |
| 特别强调 | Primary 顺序与增量状态的继承 | 可理解性、日志匹配、领导者完整性 |
| 读语义 | ZooKeeper 普通读本地执行；sync 有明确边界 | 原论文为线性一致只读操作另加领导权确认等条件 |

#### 区分度追问

如果直接把 FLE 的“最新 zxid 优先”替换成 Raft 的“最后日志 term／index 比较”，保留其他消息不变，能否说安全？应回答**选举、持久承诺、历史继承和提交判定必须一起论证**。

#### 来源与实现入口

[ZAB 原论文 §§III–V][zab-paper]、[Raft 原论文 §§5–8][raft-paper]、[ZooKeeper FLE][zk-fle]、[Zab1.0 实现消息说明][zab-wiki]。

<a id="q13"></a>
### 13. Paxos 如何对单个值达成共识？Multi-Paxos 如何支持连续日志，与 ZAB／Raft 是什么关系？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- **Single-decree Paxos 解决一个实例选定一个值。** Proposer 提出带唯一、有序编号 n 的提案；Acceptor 保存承诺的编号及已接受的最高编号／值；Learner 获知已经被选定的值。可以出现不同编号选定同一个值，但不能在同一个实例选定两个不同值。
- **Phase 1：Prepare／Promise。** Proposer 发编号 n 的 prepare；Acceptor 承诺不再接受更小编号提案，并返回自己已有的最高编号 accepted 提案。Proposer 收到多数回复后，如果存在 accepted 值，**必须选择回复中编号最高的那一个值**；只有都没有时，才可以自由选新值。
- **Phase 2：Accept／Accepted。** Proposer 发 `(n,v)` 的 accept；Acceptor 在不违反更高承诺时持久接受并回复。多数接受同一提案意味着该值 **chosen**；是否已通知 Learner、是否已应用到业务状态机，是后续事件。Promise、accepted 编号和值需要在相关回复之前可靠保存，以应对崩溃恢复。
- **Quorum 交集为什么有用？** 若 A、B 已接受编号 1 的值 X，新 Proposer 的 prepare 向 B、C 收多数，B 会报告 X；新提案必须继承 X，而不能凭更大编号选 Y。关键是“交集成员保留并报告历史 + Proposer 遵守选择规则”，不是只数到两票。
- **Multi-Paxos 用多个实例／slot 排成日志。** 稳定 Leader 为有关实例完成 Phase 1 后，可在不被更高 ballot 抢占的范围内摊销准备成本，让后续 slot 主要走 Phase 2。所谓“只做一次 Prepare”必须说明它覆盖哪些实例及承诺；不能假定某个单 slot 的 Prepare 自动覆盖所有未来 slot。
- 不同 slot 可并行提议／选定，**应用必须等待连续前缀**。新 Leader 做恢复时要收集已有 accepted 值，不能随意重写已选定 slot；对确定可安全填充的空洞可选择 no-op，再继续应用。Lamport 原文就给出跨多实例准备及补洞的复制状态机说明。
- ZAB、Raft 与 Multi-Paxos 都可从“有序复制状态机”角度理解，Raft 论文也直接比较 single-decree 与 multi-instance Paxos。**工程上的共同思想不等于形式化的同一协议或简单删步骤的变体**；ZAB 的 primary order 和 Raft 的选举／提交规则需要各自证明。

```text
P -> Acceptors: PREPARE(n)
Quorum -> P: PROMISE(n, highest_accepted_ballot_and_value)
P: choose highest accepted value, or a fresh value if none
P -> Acceptors: ACCEPT(n, value)
Quorum -> Learner: ACCEPTED(n, value)  => chosen
```

#### 区分度追问

为什么 Phase 1 必须取“最高编号已接受值”，而不是“多数回复中出现次数最多的值”？再追问：slot 11 先选定，slot 10 还是空洞，状态机能否先应用 11？

#### 来源与实现入口

[Paxos Made Simple §§2–3][paxos-paper]、[Raft 原论文 §3][raft-paper]、[ZAB 原论文的协议比较][zab-paper]。Prepare／Promise 等大写名称为常见讲解写法，不表示统一的线上编码格式。

<a id="q14"></a>
### 14. Raft 如何通过 term、投票限制、日志新旧比较和随机超时选出 Leader？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- 节点为 Follower、Candidate、Leader。Follower 超过选举超时未收到合格 Leader 联系，转 Candidate，**递增 currentTerm、投给自己、持久保存 term／votedFor**，再请求其他成员投票；不是广播“我的 ID 最大”。
- 原论文 `RequestVote` 参数为 **term、candidateId、lastLogIndex、lastLogTerm**；回复包含 term 和 voteGranted。收到更高 term，节点更新任期并转 Follower；旧任期请求被拒绝。同一任期最多支持一个候选者，给同一候选者的幂等重传不算第二张独立票。
- 只有候选日志**至少和投票者一样新**才可投票：先比较最后条目的 term，term 相同再比较最后 index。更长但最后 term 更旧的日志，并不一定更新；它不是按所有日志内容逐条比较，也不是简单比较 Candidate 的 currentTerm。
- Candidate 获得当前配置所需多数票后成为 Leader，发送 `AppendEntries` 心跳以维持联系。持久化“每任期最多一票”加多数派交集，可保证**同一任期最多一个合法 Leader**；日志新旧条件再配合提交规则保障已提交历史被继承。
- **随机超时主要改善活性。** 相近超时可能产生平票并开启新任期；各节点从随机区间重新选择超时，降低反复冲突。在网络长期不能形成稳定多数或暂停无界时，随机超时不承诺固定时间内选主，也不是安全性的替代品。
- 跨任期可以短暂存在两个自认 Leader 的进程，旧 Leader 尚未获知新任期不等于它还能合法提交冲突历史。收到更高 term 后退位，写入和强读都需要相应的法定确认／领导权边界。
- **版本边界：** PreVote、CheckQuorum 等是具体实现可采用的增强，不是 2014 原论文 Figure 2 的全部定义。面试比较时先讲原协议，再标注实现优化，避免把 etcd 配置说成所有 Raft 必需条件。

#### 区分度追问

候选者最后日志为 `(term=4,index=8)`，投票者为 `(term=3,index=100)`，谁更新？为什么不能以“候选日志更短”直接拒绝？

#### 来源与实现入口

[Raft 扩展论文 Figure 2、§§5.2、5.4.1][raft-paper]。

<a id="q15"></a>
### 15. Raft 如何修复日志冲突并推进提交？日志匹配和领导者完整性如何保证？

**预估流行度：⭐⭐⭐⭐⭐**

#### 标准答案要点

- Leader 接收命令，在自己的日志尾部追加带当前 term 的条目，为每个 Follower 维护 `nextIndex/matchIndex`，通过 **AppendEntries(term, leaderId, prevLogIndex, prevLogTerm, entries, leaderCommit)** 复制。Follower 检查任期，以及前序位置是否存在且 term 匹配；不匹配则拒绝。
- Leader 根据失败回复回退／调整 `nextIndex`，直到找到共同前缀。Follower 在前缀匹配后，对新 entries 中**第一处 index 相同但 term 冲突**的位置截断该条及后缀，再追加新条目。不能因为一次空心跳就无条件清空尾部；Leader 自己不会因追随者冲突而改写已有日志。
- **Log Matching：** 两份日志若有相同 index、相同 term 的条目，则该条目命令相同，之前的全部前缀也相同。来源是 Leader 对同一 index／term 只创建一个条目，加上 AppendEntries 的前缀检查，不是仅凭网络消息 FIFO。
- 对简单多数派，Leader 可找满足多数 `matchIndex >= N` 的位置；但直接推进提交还要求 **`log[N].term == currentTerm`**。提交当前任期条目后，其所有前序条目才按前缀规则间接提交。Follower 通过 `leaderCommit` 更新自己的提交进度，不能超过本地可用日志范围。
- **不能单凭“前任期条目现在有多数副本”直接提交它。** Raft Figure 8 展示：旧条目多数复制后仍可能被更高最后日志 term 的候选者替换；所以安全提交依赖本任期条目规则，而不只依赖副本数量。
- **Leader Completeness** 保证后续任期 Leader 包含此前已提交的全部条目：已提交本任期条目的多数与后续选举多数交叉，日志新旧投票限制、日志匹配和领导者只追加共同排除缺失已提交前缀的合法 Leader。不能把证明简化为“交集那个节点一定永远当 Leader”。
- `commitIndex` 与 `lastApplied` 不同。状态机按 index 顺序应用已提交条目，客户端成功响应通常需等待相应应用结果；某条目已复制到磁盘、已提交、已响应，三者不是同义词。日志压缩快照还需保留其覆盖边界和相应恢复状态，不能删掉安全性所需信息。

| 5 节点反例的简化步骤 | 同一日志位置的变化 |
|---|---|
| S1 在 term 2 写 X，只有 S1、S2 保存 | 尚未多数提交 |
| S5 在 term 3 当选，写冲突 Y，但未多数提交 | Y 的最后条目 term 比 X 高 |
| S1 在 term 4 再当选，把旧 X 复制到 S3 | X 有 3 份，但它仍是 term 2 条目 |
| 若此时 S1 崩溃，S5 可凭更高最后日志 term 在 term 5 当选 | 可以覆盖尚未合法提交的 X |
| 若 S1 先使 term 4 的新条目达到多数并提交 | 旧 X 间接提交，缺失该前缀的候选者不能再合法当选 |

上述为原论文 Figure 8 规则的教学化反例，**不是执行过的故障实验**。

#### 区分度追问

“日志有多数副本，Quorum 必有交集，所以一定不能丢”漏掉了什么？应讲清**本任期提交限制、投票日志新旧规则与继承已提交前缀**。

#### 来源与实现入口

[Raft 扩展论文 Figure 2、Figure 8–9、§§5.3–5.4][raft-paper]。

<a id="q16"></a>
### 16. CAP、FLP、安全性与活性分别回答什么问题？为什么超时不能证明对方已经宕机？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **CAP 针对分区下的读写服务取舍。** C 指原子／线性一致的操作语义，A 指非故障节点收到请求后最终给出符合服务规格的响应，P 指允许网络消息丢失／分区。分区时，不能让互不通信的两侧同时保持该强一致语义和每一侧的请求可用性；不是日常运行时“任意挑两项”，也不是 SLA 月可用率的同义词。
- 允许少数派返回拒绝／超时，是在保留强提交历史时放弃其正常服务可用性，不等于系统错误；允许继续返回旧注册表，则是在服务新鲜度等保证上做取舍。**返回一个错误不能自动算满足 CAP 意义的成功操作可用性**。
- ZooKeeper 通常归类为 CP，主要表达其法定写提交和正常协调服务在分区时偏安全的选择。它的普通读不是线性一致读，且有显式只读模式，**CP 标签不能证明每个 API 都提供线性一致性**；必须落到第 1、6 题的操作和模式。
- **FLP 讨论完全异步、确定性共识协议的终止保证。** 即使只允许一个进程崩溃，也存在合法执行使协议无法保证终止；不表示安全共识不可能，也不表示每次运行都失败，更不是“共识只能用三个以上节点”的证明。
- 原因之一是慢节点、延迟消息与已崩溃节点不可被异步观察可靠区分。Timeout 是故障怀疑，不是死亡证明；将超时处理成更换 Leader 可改善进展，但必须继续遵守任期、持久投票、Quorum 和历史继承规则，不能凭怀疑绕过安全性。
- **Safety：不产生冲突的已提交／已应用历史；Liveness：合格请求最终取得进展。** Raft／ZAB 在既定持久状态和故障模型下维护安全，而进展需要能形成稳定 Quorum、通信和调度足够及时等条件。实践增加时序假设或采用随机化，不是宣布违反 FLP。
- ZAB、Raft、经典 Paxos 默认不是 BFT 协议。节点恶意伪造历史、双重投票、损坏稳定存储而不按恢复规则重入等，不能用“多数派已经过半”一概覆盖。

#### 区分度追问

一个节点 30 秒没心跳，为什么不能说它“已经宕机，所以旧任务肯定停止”？应连到**不完美故障检测、外部 fencing 和安全／活性分离**。

#### 来源与实现入口

Gilbert／Lynch 的作者综述 [Perspectives on the CAP Theorem][cap-perspectives]、[FLP 原论文][flp-paper]、[Raft 原论文的时序与可用性讨论][raft-paper]。

<a id="q17"></a>
### 17. ZooKeeper、etcd 与 AP 型注册中心如何取舍？为什么不能只背“CP／AP”？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- 先列需求：是否要原子资格／互斥、是否接受陈旧发现结果、是否需要按版本补事件、分区时哪一侧允许服务、写入和读取吞吐、故障检测时间、运维与生态。**协议选择只解释一部分行为，产品 API、缓存和租约同样重要**。
- ZooKeeper 的层次路径、临时节点、顺序节点、版本检查和 Watch 很适合协调原语；写经过 ZAB，普通读本地执行、可能陈旧，Watch 不是完整事件日志。不能把 `sync + getData` 无条件说成与 etcd 默认强读等价。
- **etcd v3.6 的 KV 操作提供严格可串行化保证，默认 Range 线性一致。** `serializable=true` 切为 member-local 读，不必联系其他成员，但可能落后于共识状态。事务、全局 revision、范围查询和租约构成不同于 ZNode 树的 API；KV Lease 与 Raft 领导权租约也不是同一概念。
- etcd Watch 可按 revision 组织和续接变更，在历史保留范围内恢复进度，但官方明确 Watch 本身不保证线性一致。压缩后的旧 revision 不能无限回放；仍需处理重连、压缩和快照重建，不能把“有 revision”理解为永不漏事件。
- **Eureka 类设计偏可用发现。** 客户端续租、服务端 peer 复制、客户端注册表缓存和服务端响应缓存共同决定视图。历史 Wiki 常见配置为约 30 秒续租／拉取、约 90 秒未续租触发过期判断，但自我保护、缓存和清理调度使它们不是端到端的硬上限。
- 自我保护可在大量心跳丢失时暂停实例剔除，避免网络故障把注册表清空；代价是旧实例可能继续被发现。显式注销也不保证所有消费者立即更新。业务请求需有超时、重试与失效实例容错，而不是相信“注册中心显示存在就必然可调用”。
- 若需要“同一资源只有一个有效资格”且不允许两侧独立授予，优先考虑具备法定提交的协调机制；若发现服务更重视继续返回可用候选、可接受短期旧结果，可考虑 AP 风格设计。**AP 也不意味着任何分区中所有 HTTP／注册请求都必成功**。

| 对比项 | ZooKeeper 3.9.4 | etcd v3.6 | Eureka Wiki 所述典型机制 |
|---|---|---|---|
| 数据／原语 | ZNode、临时／顺序、版本、multi | KV、revision、Txn、Lease | 实例租约、注册表与发现缓存 |
| 默认读重点 | 普通读本地、顺序一致但可旧 | Range 默认线性一致；可选本地读 | 可读缓存／注册表，可能陈旧 |
| 变更监听 | 标准／持久 Watch，非可重放日志 | revision Watch，受压缩与重连边界约束 | 拉取、缓存与复制传播 |
| 分区取舍 | 保留法定提交，少数派正常服务受限 | 保留法定提交，强读写依赖合格集群 | 偏可用发现，自我保护可保留旧实例 |

#### 区分度追问

如果业务只需要“尽量找到能调用的实例”，为什么未必需要每次发现都线性一致？如果它还承担“发号／授予独占资格”，为什么取舍又不同？

#### 来源与实现入口

[ZooKeeper Consistency][zk-internals]、[etcd v3.6 API Guarantees][etcd-guarantees]、[etcd v3.6 API Reference][etcd-api]、[Eureka 客户端通信][eureka-client]、[peer 通信][eureka-peer]、[Self Preservation][eureka-self]。

<a id="q18"></a>
### 18. ZooKeeper 锁与 Redis 锁的可靠性差异是什么？为什么二者都需要考虑 fencing？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- ZooKeeper 的典型锁是**会话绑定的临时顺序节点资格**，竞争队列由有序提交历史决定，失效会话节点由集群清理；Redis 单实例典型租约锁是 **`SET key random_token NX PX ttl`**，成功表示在该实例当时设置了有限期持有标记。二者都不是“持有线程永远不会暂停”。
- Redis 释放必须原子比较 token 后删除，防止自己的锁已过期、别人取得新锁后又被旧持有者误删。旧版常用 Lua 比较删除；**Redis 8.4 另提供 `DELEX key IFEQ token`，见独立[命令文档][redis-delex]**，不能把新命令说成所有历史版本都支持，也不能用非原子的 GET 后 DEL 替代。
- **异步复制切主有明确互斥风险。** A 在主实例获得锁，锁尚未复制主实例就宕机；从实例提升后 B 也能获得锁。Sentinel／自动切主带来可用性，不等于获得了 ZooKeeper 式法定复制提交；随机 token 不能防止这类重复授予。
- Redlock 是多个独立 Redis 实例上的多数租约获取，还要扣除获取耗时并满足剩余有效期、时钟／漂移等假设。它不是在多副本间复制同一份状态机日志，**“也用了多数”不能推出与 Raft／ZAB 相同的故障模型和安全证明**。是否适用应明确时间假设和故障代价。
- ZooKeeper 避免了上述普通异步切主的重复资格提交路径，但仍可能有“旧会话已过期，新会话持锁，旧线程恢复”的重叠执行。Redis TTL 过期／续租失败也有同类问题；续租成功、进程活着和外部任务仍有资格是不同断言。
- **Fencing 的执行点在资源端。** 每个新有效持有者取得单调 token，数据库／文件服务／下游持久记录最大已接受 token 并拒绝旧 token。随机释放 token 解决误删，不具备顺序性；只生成 fencing token 而下游不校验也无效。
- 对低代价重复、可幂等任务，Redis 租约可能具有简洁和性能优势；对严格资格协调，ZooKeeper／etcd 的法定状态更容易建立清晰保证。任何方案都需评估锁范围、续租、失联、请求重试、资源端 fencing 和幂等，而不是简单宣布某产品“百分百可靠”。

```text
旧持有者 A: token=41 -> 长暂停
锁资格失效；B: token=42 -> 资源端接受并记录 42
A 恢复: token=41 -> 资源端拒绝
# 这要求资源端真实执行比较；协调节点删除不能撤回 A 已发出的请求。
```

#### 区分度追问

随机 UUID 为什么足以防误删，却不能充当 fencing token？如果下游 API 完全不支持 token 检查，换成 ZooKeeper 是否就自动解决旧请求问题？

#### 来源与实现入口

[Redis 官方 Distributed Locks][redis-locks]、[DELEX 版本与条件删除][redis-delex]、[ZooKeeper Recipes：Locks][zk-recipes]、[Sessions][zk-prog]。关于资源端执行边界的结论是故障场景推理，不代表本文实测任一锁实现。

<a id="q19"></a>
### 19. 复制状态机如何提供线性一致读？ReadIndex、租约读和本地读分别依赖什么前提？

**预估流行度：⭐⭐⭐⭐**

#### 标准答案要点

- **日志有共识，不等于任意本地读都线性一致。** Follower 的状态机可能尚未应用最新提交，旧 Leader 也可能不知道自己被替代。直接读内存只能证明本机某一时刻的状态，不能证明满足客户端调用的实时顺序。
- 一种简单方法是把读／屏障纳入有序日志，经必要 Quorum 确认并应用到对应位置后再返回；容易建立顺序，但多了日志、复制和持久化成本。**只读操作并非理论上必须每次追加日志**。
- **Raft 2014 原论文 §8 给出的无日志强读条件：** 新 Leader 先提交本任期条目，通常是 no-op，以掌握已提交历史；处理只读请求前通过与多数成员联系确认未被罢免，再基于满足相应进度的状态机读取。单靠“我最近当选过”不够。
- 实现中常用 **ReadIndex** 表达安全读位置：Leader 记录合格的 commit index，并使用与这批读请求关联的新一轮多数派确认建立领导权屏障，返回 confirmed index；执行读取的节点等到 **`appliedIndex >= confirmedIndex`** 才读。不能复用任意过期 ACK，也不能把 commit index 直接当作已应用位置。
- Follower 强读也可以向 Leader 请求安全读位置，再等本地追平，并非一定把整个读取结果都交由 Leader 生成。etcd v3.6.0 的读路径有 confirmed index 与 applied index 的等待；`serializable` 本地读则选择另一条保证较弱的路径。
- **Lease Read 是有额外时间假设的优化。** 若协议能保证有效领导权租约内不会有新合格 Leader，可省每次网络确认；但必须验证时钟速率／漂移、暂停、租约与选举规则的互斥。无界时钟漂移可破坏安全，“配置 NTP”不是完整证明；也不要把它混同为 KV TTL Lease。
- ZooKeeper 3.9.4 的 `sync()` 不是上述每次 Quorum 确认的同义词。它用于同步进度，官方仍指出严格最新性缺口；`sync + read` 不能无条件替代 etcd 默认 Range 的强读契约。

```text
读请求到达 -> 已有本任期提交项
           -> 记录安全读 index，完成相关多数派领导权确认
           -> 执行节点等待 apply 到该 index
           -> 读取并返回
# “已收到心跳”或“磁盘里已有日志”都不能单独替代这些屏障。
```

#### 区分度追问

Leader 已得到多数心跳 ACK，但本地状态机还没应用到安全读 index，能否立即返回？应回答**领导权确认解决“谁有权读”，apply 屏障解决“从哪个状态读”**。

#### 来源与实现入口

[Raft 原论文 §8][raft-paper]、[etcd v3.6.0 v3_server.go][etcd-server]、[etcd Raft v3.6.0 的安全读／租约读选项][etcd-raft]、[ZooKeeper Leader.processSync()][zk-leader]、[ZooKeeper Internals][zk-internals]。

<a id="q20"></a>
### 20. 已接收、已持久化、已选定、已提交、已应用有什么区别？Leader 崩溃时哪些记录可以丢弃？

**预估流行度：⭐⭐⭐**

#### 标准答案要点

- 先给每个词规定协议语境，不能把 Paxos 的 chosen、Raft 的 commit index 和 ZooKeeper 的 COMMIT 消息当作同一个线上字段。它们都在区分**局部事实、不可再冲突的协议决定、状态机进度与客户端获知**。

| 状态 | 可以证明什么 | 不能单独证明什么 |
|---|---|---|
| 接收 | 某节点见到了请求／提案 | 已保存、达成共识、客户端必成功 |
| 持久化／accepted | 某节点按配置保存了记录 | 已获法定支持、已应用 |
| Paxos chosen | 同一实例的一个提案被多数接受 | Learner 已得知、状态机已执行 |
| Raft committed | 按选举及本任期提交规则确认安全前缀 | 每个 Follower 均已应用 |
| ZooKeeper COMMIT | 合格 Leader 宣布某事务有序提交 | 所有客户端均已收到结果 |
| applied | 本节点状态机按序执行到某位置 | 客户端响应已到达、外部系统已原子执行 |

- 已提交历史在协议容忍的故障和正确恢复条件下不能丢弃；客户端没收到成功却可能已有不可丢弃的决定。**响应丢失不是撤销提交的证据**，新 Leader 也不能为迁就重试任意清空历史。
- 尚未形成不可冲突决定的记录，恢复时可能继承、补齐并最终提交，也可能被合法截断。Paxos 新轮次可能必须选择某个尚未 chosen 的 accepted 值；ZooKeeper 会选择安全初始历史；Raft Follower 可能被新 Leader 修复尾部。不能写成“所有未提交必丢”或“所有已持久化永不丢”。
- 崩溃恢复要求重新加载 term／votedFor、promise／accepted 值、epoch／历史等持久状态。如果交集成员失忆后无条件重新投票，原来的安全论证前提已破坏；更换空磁盘的节点应按安全同步／重入流程处理，而不是仍以原身份随意参与。
- 快照压缩也不能压缩掉恢复所需的语义。Raft 保留快照覆盖的 `lastIncludedIndex/lastIncludedTerm` 和配置等信息；ZooKeeper 需要快照与覆盖相应位置的日志协同恢复。**日志文件数量减少，不等于共识历史可以任意重置**。
- 磁盘故障超出可容忍数量、关闭必要同步、备份恢复不当等，会改变耐久性假设。协议证明讨论的是明确故障模型和配置，不是对所有物理故障的无限担保。

#### 区分度追问

“客户端超时，所以没有成功，我们把记录删除再重试”会破坏哪两层保证？应回答**协议决定不可随意回滚、业务重试必须处理未知结果和重复执行**。

#### 来源与实现入口

[Paxos 原论文][paxos-paper]、[Raft 原论文的提交与快照][raft-paper]、[ZooKeeper SyncRequestProcessor][zk-sync]、[FileTxnSnapLog][zk-snaplog]。

<a id="q21"></a>
### 21. 为什么成员变更必须作为协议的一部分？Raft 联合共识与 ZooKeeper Reconfig 有何区别？

**预估流行度：⭐⭐⭐**

#### 标准答案要点

- 固定成员多数派的交集证明，只在**同一个成员宇宙**内直接成立。若旧、新配置不相关地切换，旧集合多数与新集合多数可能不相交，甚至各自建立 Leader／提交历史；“每边都过半”仍可能不安全。
- **Raft 2014 原论文使用联合共识。** 先复制配置 `Cold,new`，有关选举和提交决策需要同时满足旧配置多数与新配置多数；联合配置提交后，再提出 `Cnew`。不是在成员并集上取一个多数，也不是要求所有成员全票。
- **原论文一个重要细节：服务器使用自己日志中的最新配置做决定，不要求先等该配置条目提交才开始使用。** 因而 `Cold,new` 用它自身的双多数规则提交；其提交后，Leader 再记录 `Cnew`，按新配置规则提交，不能误说最终配置仍需双多数。`Cnew` 提交后旧配置在协议上安全退出；若旧 Leader 不在新配置中，它在提交最终配置期间不能把自己计入新多数，并在最终配置提交后退位。
- 在联合配置尚未提交的过渡阶段，可能有节点仍知道旧配置；原论文利用联合决策和日志／选举完整性规则衔接，不允许新配置单独先行作决定。不能只画一条“所有节点同时切换”的时间线，因为节点看到配置的时间不同。
- **ZooKeeper 本版 Reconfig 采用自己的有序重配置／激活机制。** 相关待定提案绑定旧、新 QuorumVerifier，需要各自达标；提交时激活配置，并可通过指定 Leader handoff 缩短切换。共同原则是安全桥接，不能声称它也必须逐条写同样的两种 Raft 配置记录。
- 新成员通常先作为非投票学习者追平，以免立刻扩大 Quorum 却不具备复制能力。etcd learner 文档描述追平和校验后提升的思路；其中还包含历史版本和未来提案，**不能把自动提升、读服务等所有设计项当作 v3.6 已交付功能**。
- 实现可以采用经证明的单成员变更、联合配置等不同策略，面试应明确论文／实现版本、允许的并发变更数量、配置提交规则、空盘重入及移除 Leader 行为。绕开协议手工切成员不属于安全优化。

#### 区分度追问

旧配置 `{A,B,C}`，新配置 `{D,E,F}`，为什么不能“新三台追平后立即独立选主，旧三台之后再关掉”？应指出**追平不等于旧配置失去提交权限，需要协议化激活与围栏**。

#### 来源与实现入口

[Raft 原论文 §6][raft-paper]、[ZooKeeper Reconfiguration][zk-reconfig]、[Leader 的双 Quorum 与激活处理][zk-leader]、[etcd v3.6 Learner 设计文档][etcd-learner]。

<a id="q22"></a>
### 22. 共识是否意味着端到端 exactly-once？超时、重试、去重和外部副作用如何处理？

**预估流行度：⭐⭐⭐**

#### 标准答案要点

- 共识使副本对命令历史和状态顺序取得一致，不自动让**一个客户端意图只执行一次**。一个日志位置可被正确应用，而同一次请求重试又形成另一个日志位置；复制协议正确，业务仍可能重复扣款。
- 典型窗口：事务已提交并应用，Leader 在回复前宕机，或响应在网络中丢失。客户端无法区分“未提交”和“提交但未收到”，所以超时／断连是 **unknown outcome**，不是确定失败，也不是可以回滚的证明。
- **客户端重试复用稳定 requestId。** 服务端在状态机／事务边界内记录请求标识、结果和业务变更，重复请求返回先前结果而非再次执行。Raft 原论文 §8 提出客户端序列号与已执行结果缓存；标识、并发请求处理、保留期限和快照恢复需要一起设计。
- 去重记录如果只在 Leader 的易失内存中，切主后可能重复；如果记录与业务变更不在同一可靠边界，可能出现“标记成功但业务未做”或“业务已做但未标记”。至少要明确**去重状态如何复制／持久化、怎样恢复、何时安全回收**，不能只说“加 UUID”。
- ZooKeeper 顺序 create 也有未知结果：可用 GUID 查找同次操作留下的节点，并结合会话与当前状态恢复，而不是盲目再创建。版本冲突、明确的校验失败和通信未知结果应分开处理；查询到状态也要按所需的一致性边界解释。
- **外部副作用不在共识状态机里就没有自动原子性。** 数据库、邮件、支付或第三方调用需要下游幂等键、可验证资格／fencing、事务性 outbox／inbox 或明确的事务协调。Outbox 通常提供可靠重试交付，仍需要消费者去重，不能仅凭名字宣布端到端 exactly-once。
- 可以对明确边界设计 effectively-once／exactly-once 的状态更新语义，但必须说明故障模型、去重窗口、外部系统合作条件。**日志顺序、任务交付、业务副作用三个层面的保证不能混为一句“用了 Raft 就 exactly-once”**。

```text
客户端: requestId=R -> Leader
Leader: 共识提交 {R 的去重结果 + 状态变化} -> apply
响应丢失
客户端: retry requestId=R
新 Leader: 查复制／恢复的去重状态 -> 返回已保存结果，不重复状态变化
# 若包含外部调用，还需独立解决外部幂等或事务边界。
```

#### 区分度追问

为什么“同一日志条目只应用一次”不能保证“同一扣款请求只扣一次”？若去重记录只保留 24 小时，第 25 小时重试还是否享有同样保证？

#### 来源与实现入口

[Raft 原论文 §8][raft-paper]、[Paxos 原论文的客户端／状态机交互][paxos-paper]、[etcd API Guarantees：Operation Completion][etcd-guarantees]、[ZooKeeper Recipes：Recoverable Errors][zk-recipes]。

## 面试官使用建议

- **基础筛选：** 第 1–6、12–15 题，要求能画出写入／选举交互，区分持久化、提交和应用；不能只接受“CP、过半、最新日志”三个词。
- **工程区分：** 第 7、9、11、18–22 题，加入断连、长暂停、响应丢失、配置变更反例，观察候选人是否解释保证的执行边界。
- **常见扣分点：** 把 FLE 当作 Raft RequestVote；把 sync 当每次 Quorum 强读；把 Watch 当可靠消息队列；认为失去 Session 等于旧线程停止；把 ACK 当 apply；把所有未提交记录一律删除；不说明 Raft 本任期提交限制；把两个配置的票合并计数；用随机 token 代替 fencing；用共识自动推导外部 exactly-once。
- **评估表达：** 优先奖励能说清默认条件与例外、能构造故障时序的回答。无需死记所有内部类名或消息数字编码，但给出的状态转换和消息含义必须互相一致。

## 核对范围与限制

- 本文依据固定 ZooKeeper 3.9.4 官方文档／源码、ZAB 2011、Raft 2014 扩展论文、Paxos 2001 原始正文，以及 FLP 原论文和 CAP 作者综述。论文 PDF 使用系统 PDFKit 提取文本后核对关键段落；这不是以搜索摘要、第三方转录或原始 PDF 字节索引替代正文。
- 原始论文与实现说明分别引用；etcd 固定 v3.6.0 的代码入口只支撑相应实现行为，Redis／Eureka 滚动文档和历史机制不代表所有部署的默认配置。
- 文中的消息时序、锁流程、fencing 和故障反例为教学示意，**不是已经运行的 Java API／集群示例或形式化证明**。有限集合的 Quorum 交集检查只能验证局部数学性质，不替代协议安全性证明。
- **未部署 ZooKeeper、etcd、Redis 或 Eureka；未执行真实多客户端读写、Watch／Session 断连、磁盘／网络故障、Leader 切换、重配置、锁续租／fencing、恢复或吞吐延迟实验。** 不声称验证了这些运行时行为或性能。
- 完成 22 题编号、两部分星级降序、目录／锚点、答案／追问／来源、引用定义、围栏及空白检查；43 个引用目标 HTTP HEAD 可达。对 N=1–9 的最小多数派做了有限集合交集检查，并局部检查第 15 题反例的最后日志投票比较；这些检查不代表执行了协议。HTTP 可达不代表正文论断正确，也不证明页面片段存在；生产使用仍应核对所用补丁、安全公告、参数、客户端和部署条件。

## 参考资料

### ZooKeeper 固定文档与源码

[zk-docs]: https://zookeeper.apache.org/doc/r3.9.4/index.html
[zk-source]: https://github.com/apache/zookeeper/tree/release-3.9.4
[zk-release]: https://zookeeper.apache.org/releases.html
[zk-prog]: https://zookeeper.apache.org/doc/r3.9.4/zookeeperProgrammers.html
[zk-internals]: https://zookeeper.apache.org/doc/r3.9.4/zookeeperInternals.html
[zk-admin]: https://zookeeper.apache.org/doc/r3.9.4/zookeeperAdmin.html
[zk-recipes]: https://zookeeper.apache.org/doc/r3.9.4/recipes.html
[zk-reconfig]: https://zookeeper.apache.org/doc/r3.9.4/zookeeperReconfig.html
[zk-observers]: https://zookeeper.apache.org/doc/r3.9.4/zookeeperObservers.html
[zk-33changes]: https://raw.githubusercontent.com/apache/zookeeper/release-3.3.0/CHANGES.txt
[zk-fle]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/quorum/FastLeaderElection.java
[zk-leader]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/quorum/Leader.java
[zk-follower]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/quorum/Follower.java
[zk-sync]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/SyncRequestProcessor.java
[zk-commit]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/quorum/CommitProcessor.java
[zk-final]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/FinalRequestProcessor.java
[zk-quorumpeer]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/quorum/QuorumPeer.java
[zk-ro]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/quorum/ReadOnlyZooKeeperServer.java
[zk-api]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/ZooKeeper.java
[zk-clientcnxn]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/ClientCnxn.java
[zk-sessiontracker]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/SessionTrackerImpl.java
[zk-prep]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/PrepRequestProcessor.java
[zk-locksource]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-recipes/zookeeper-recipes-lock/src/main/java/org/apache/zookeeper/recipes/lock/WriteLock.java
[zk-snaplog]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/persistence/FileTxnSnapLog.java
[zk-learnerhandler]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/quorum/LearnerHandler.java
[zk-learner]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/quorum/Learner.java
[zk-observer]: https://raw.githubusercontent.com/apache/zookeeper/release-3.9.4/zookeeper-server/src/main/java/org/apache/zookeeper/server/quorum/Observer.java

### 原始协议论文与作者资料

[zab-paper]: https://marcoserafini.github.io/assets/pdf/zab.pdf
[zab-wiki]: https://cwiki.apache.org/confluence/display/ZOOKEEPER/Zab1.0
[raft-paper]: https://raft.github.io/raft.pdf
[paxos-paper]: https://lamport.azurewebsites.net/pubs/paxos-simple.pdf
[flp-paper]: https://groups.csail.mit.edu/tds/papers/Lynch/jacm85.pdf
[cap-perspectives]: https://groups.csail.mit.edu/tds/papers/Gilbert/Brewer2.pdf

### 产品保证与应用模式对照

[etcd-guarantees]: https://etcd.io/docs/v3.6/learning/api_guarantees/
[etcd-api]: https://etcd.io/docs/v3.6/dev-guide/api_reference_v3/
[etcd-server]: https://raw.githubusercontent.com/etcd-io/etcd/v3.6.0/server/etcdserver/v3_server.go
[etcd-raft]: https://raw.githubusercontent.com/etcd-io/raft/v3.6.0/raft.go
[etcd-learner]: https://etcd.io/docs/v3.6/learning/design-learner/
[redis-locks]: https://redis.io/docs/latest/develop/clients/patterns/distributed-locks/
[redis-delex]: https://redis.io/docs/latest/commands/delex/
[eureka-client]: https://github.com/Netflix/eureka/wiki/Understanding-eureka-client-server-communication
[eureka-peer]: https://github.com/Netflix/eureka/wiki/Understanding-Eureka-Peer-to-Peer-Communication
[eureka-self]: https://github.com/Netflix/eureka/wiki/Server-Self-Preservation-Mode
