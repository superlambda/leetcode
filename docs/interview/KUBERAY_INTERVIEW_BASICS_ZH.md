# KubeRay（Ray on Kubernetes）基础与底层原理面试题

## 阅读约定、版本口径与证据边界

- **Operator 主体固定为 KubeRay `v1.7.2`，Ray Core 主体固定为 `ray-2.57.0`。** 版本入口为 [KubeRay 1.7.2][kr-release-172] 与 [Ray 2.57.0][ray-release-257]；源码链接固定到各自 tag，不以 `master` 或 `HEAD` 证明基线行为。
- **这是一组学习与源码核验基线，不表示 KubeRay 与 Ray 存在唯一的一对一版本绑定，也不宣称它们是当前最新版。** Operator 镜像、CRD、Ray 镜像、Kubernetes、设备插件、Gateway Controller 等仍需分别核对兼容性；所有 Ray 容器的版本应保持一致。
- **核对日期：2026-12-31。** 本文依据官方发布说明、版本化文档和固定源码；少量滚动官方文档只用于补充新功能前提，明确标为“滚动补充”，不自动代表固定基线的全部实现。
- **题目按经验性面试频率降序排列：8 道五星、9 道四星、3 道三星。** 星级针对分布式计算/Kubernetes 平台岗位，不是招聘统计，同星级内优先排列经典问题。
- 标准答案按“职责 → 状态与调度链路 → 故障/资源边界”展开。所谓零停机、高可用和自动恢复均有前提，不等于已验证的 SLA，也不等于应用级 exactly-once。
- **没有部署 Kubernetes/Ray 集群，没有执行真实 Task/Actor、扩缩容、故障注入、升级或性能实验。** 文末列出静态检查与资料核对的范围；代码、配置和时序图用于解释机制，不是经过集成验收的生产模板。

### 面试前先记住这些版本与概念边界

| 内容 | 本文采用的准确口径 |
|---|---|
| GCS 全称与对象位置 | 当前全称为 **Global Control Service**，管理节点、Actor、Placement Group 等集群元数据；现代 Ray 对象元数据/位置发现涉及 **owner Core Worker**，不能把早期“全部对象位置统一存入 GCS”的架构图无条件套用。[GCS][ray-gcs-ft]、[对象目录][ray-obj-dir] |
| GCS 默认状态 | 默认内存存储，**创建 RayCluster 不等于启用 GCS 容错**。持久化的是控制面元数据，不是所有对象值、Actor 内存和运行中任务的业务进度。[GCS 容错][ray-gcs-ft] |
| 内嵌 RocksDB | KubeRay 1.7 新增支持；官方滚动指南要求 **KubeRay ≥1.7、Ray ≥2.57.0、Linux、可重挂载持久卷**。基线中仍为 alpha，`GCSFaultToleranceEmbeddedStorage` 默认关闭；不是默认取代 Redis。[发布说明][kr-release-170]、[gate][kr-features]、[前提][kr-rocks-ft-live] |
| Autoscaler V2 | Ray 2.10 是与 KubeRay 集成的 alpha 历史起点，不是默认启用起点。KubeRay ≥1.4 支持 `autoscalerOptions.version`；基线 API 注释说明未显式设置时，Ray ≥2.47 默认 V2，更早版本默认 V1。[API][kr-cluster-api]、[指南][ray-autoscale-guide] |
| Worker Group priority | KubeRay 1.7 暴露；仅 **Autoscaler V2 + Ray ≥2.56** 生效，默认 0，较大值表达扩容偏好；不是 Pod `priorityClassName`，也不是必然主导缩容的全局优先级。[API][kr-cluster-api]、[调度源码][ray-auto-sched] |
| RayService Incremental Upgrade | KubeRay 1.5 为 alpha，1.7 升为 beta，feature gate 默认启用；**默认启用能力不等于默认选择该升级策略**，仍需选择 `NewClusterWithIncrementalUpgrade` 并满足 Gateway 等前提。[发布说明][kr-release-170]、[gate][kr-features]、[API][kr-service-api] |
| RayJob 清理 | `RayJobDeletionPolicy` 在 1.6 升为 beta、默认开启；没有配置清理策略时，不应假设作业完成就一定删除集群。[1.6 发布][kr-release-160]、[gate][kr-features]、[控制器][kr-job-ctl] |
| RayCronJob | 1.6 起 alpha；1.7.2 的 `RayCronJob` feature gate 默认关闭。1.7 增加时区与确定命名防重；不是完整复制 Kubernetes CronJob 的所有策略字段。[1.7 发布][kr-release-170]、[gate][kr-features]、[API][kr-cron-api] |
| 固定 Ray 文档与 Operator 版本 | Ray 2.57 的部分 KubeRay 文档仍描述较早 Operator：例如增量升级页面仍称 alpha。**Operator 的成熟度与默认 gate 以 KubeRay 1.7 发布说明和 1.7.2 源码为准**；不直接照抄旧页面的成熟度或示例。[旧页面][ray-incr-guide]、[gate][kr-features] |

## 题目目录（按预估频率降序）

| 编号 | 题目 | 预估流行度 |
|---|---|---|
| [01](#q01) | Ray 核心架构：GCS、Raylet、Core Worker 与 Plasma 如何协作？ | ⭐⭐⭐⭐⭐ |
| [02](#q02) | Task/Actor 从提交到执行，经历哪些调度与协调步骤？ | ⭐⭐⭐⭐⭐ |
| [03](#q03) | Operator 如何通过 Reconcile Loop 将 RayCluster 调谐为实际资源？ | ⭐⭐⭐⭐⭐ |
| [04](#q04) | RayCluster、RayJob、RayService 分别管理哪一层生命周期？ | ⭐⭐⭐⭐⭐ |
| [05](#q05) | Ray Autoscaler、HPA 与 Kubernetes Cluster Autoscaler 如何协作？ | ⭐⭐⭐⭐⭐ |
| [06](#q06) | Ray 逻辑资源与 Kubernetes requests/limits 有何区别？GPU 如何分配？ | ⭐⭐⭐⭐⭐ |
| [07](#q07) | Head/GCS 故障如何恢复？Redis 与 RocksDB 容错的边界是什么？ | ⭐⭐⭐⭐⭐ |
| [08](#q08) | RayService 如何实现蓝绿式零停机升级？ | ⭐⭐⭐⭐⭐ |
| [09](#q09) | RayJob 如何创建集群、提交作业、跟踪状态并清理资源？ | ⭐⭐⭐⭐ |
| [10](#q10) | Placement Group 如何原子预留资源？四种策略如何选择？ | ⭐⭐⭐⭐ |
| [11](#q11) | ObjectRef、Plasma、跨节点拉取与 spilling 如何管理对象生命周期？ | ⭐⭐⭐⭐ |
| [12](#q12) | Worker、Task、Actor 与对象故障分别如何恢复？ | ⭐⭐⭐⭐ |
| [13](#q13) | Autoscaler V2 相比 V1 改变了什么？优先级与安全缩容如何实现？ | ⭐⭐⭐⭐ |
| [14](#q14) | Ray 控制面与数据面如何通信？为什么对 Pod 网络更敏感？ | ⭐⭐⭐⭐ |
| [15](#q15) | 为什么不直接用 Kubernetes Deployment 运行分布式程序？ | ⭐⭐⭐⭐ |
| [16](#q16) | Ray Serve 副本伸缩与 Ray 集群伸缩如何形成两级反馈循环？ | ⭐⭐⭐⭐ |
| [17](#q17) | 如何区分 Ray 资源不可满足、Pod Pending、未注册与内存不足？ | ⭐⭐⭐⭐ |
| [18](#q18) | Incremental Upgrade 如何渐进迁移容量和流量？如何回滚？ | ⭐⭐⭐ |
| [19](#q19) | 配置更新、Pod 重启与 Recreate 升级为什么不是同一件事？ | ⭐⭐⭐ |
| [20](#q20) | RayCronJob 如何定时创建 RayJob？防重与清理边界是什么？ | ⭐⭐⭐ |

---

<a id="q01"></a>
## 1. Ray 核心架构：GCS、Raylet、Core Worker 与 Plasma 如何协作？

**预估流行度：⭐⭐⭐⭐⭐（极高频）**

### 标准答案要点

- **GCS 是集群级协调中心，不是执行所有函数的“总调度器”。** 当前全称 Global Control Service，负责节点注册/存活信息、Actor 生命周期、Placement Group 等元数据和集群级操作；默认将其状态放在内存。GCS 进程通常位于 Head 节点，实际存储后端与持久化需要另行配置。
- **每个 Ray 节点有 Raylet。** Head 也有 Raylet，不是只有 Worker 才有。Raylet 管理本节点资源、worker 进程与 worker lease，参与本地任务调度和跨节点资源协调；本地放不下的请求可重定向到其他 Raylet。GCS 提供的集群视图不保证永远没有传播延迟，调度仍需节点侧验证。
- **Core Worker 是运行在 driver/worker 进程中的运行时组件。** 它封装任务提交、依赖解析、远端调用、对象引用与执行通信。普通任务通常先获取 Raylet 分配的 worker lease，再直接 RPC 到执行 worker；任务正文不必经 GCS 转发。
- **Plasma 是每个节点的共享内存对象存储。** 多个本机进程可映射同一对象缓冲区；NumPy 等支持该序列化表示的数据可零拷贝读取。普通 Python 对象可能仍需反序列化；跨节点没有共享同一物理内存，仍需传输。对象不可变，“共享”不表示多个 worker 可以随意原地修改。
- **不要混淆对象的 owner、生产者与存放节点。** 调用 `.remote()` 得到原始 ObjectRef 的进程通常是 owner，计算结果的 worker 可以是另一进程；现代对象位置订阅向 owning Core Worker 获取信息，GCS 的节点状态仍参与有效性过滤。不能把“所有对象位置的权威索引都在 GCS”作为此基线的事实。
- **Head 上附加组件是有条件的。** 通常承载 GCS、Dashboard 与 Head Raylet；启用 KubeRay 自动伸缩时才注入 Autoscaler sidecar，使用 Ray Serve 时才讨论 Serve Controller actor。Head 默认可以参与计算，生产中可用 Ray 逻辑资源声明减少普通工作落到 Head，但这不等于禁止所有控制面 actor 运行。

```text
Kubernetes：KubeRay Operator ──创建/调谐──> Head / Worker Pods
Ray 控制面：GCS <──节点、Actor、PG、资源状态──> 各节点 Raylet
任务执行：提交者 Core Worker ──lease / direct RPC──> 执行 Core Worker
对象数据：本机 Plasma 映射；远端需要时由对象传输路径拉取
```

### 区分度追问

“Driver 在 Head 上创建了一个返回大数组的远端任务，Worker 计算完成后 Head 死亡：为什么‘数组还在另一个节点’不一定保证后续读取成功？”应能说明 owner 生命周期、GCS 持久化和对象值是三件不同的事。

### 来源与实现入口

[GCS 容错与职责][ray-gcs-ft]、[Cluster concepts][ray-cluster-concepts]；`NormalTaskSubmitter` [源码][ray-task-submit]、`OwnershipBasedObjectDirectory` [源码][ray-obj-dir]、[序列化/共享内存][ray-serialize]。

---

<a id="q02"></a>
## 2. Task/Actor 从提交到执行，经历哪些调度与协调步骤？

**预估流行度：⭐⭐⭐⭐⭐（极高频）**

### 标准答案要点

- **提交不等于立即获得 CPU。** `.remote()` 创建任务描述和结果引用，Core Worker 处理依赖与运行环境，按调度类别、依赖等组织请求。逻辑资源是否可行、当前是否可用、依赖对象是否可取、worker 是否准备好，都影响启动时间。
- **普通 Task 的典型路径是 worker lease + direct worker RPC。** `NormalTaskSubmitter::RequestNewWorkerIfNeeded` 选择 Raylet 发 `RequestWorkerLease`；取得 worker 地址与资源映射后，`PushNormalTask` 向 Core Worker 发送任务。空闲 leased worker 可复用，不是每次函数调用都重新走完整的全局分配流程。
- **Raylet 负责节点侧资源与 worker 管理。** 如果选中节点不能承接，可返回 `retry_at_raylet_address`，让提交者转向另一 Raylet；这叫调度 spillback，不是将运行中函数连同内存迁移，也不是对象 spilling。集群资源视图有时差，候选节点仍可能拒绝请求。
- **默认 Task 调度还考虑数据本地性。** 对大对象参数，优先考虑已经持有更多输入字节的可用节点，减少数据传输；显式调度策略可覆盖此偏好。本地性不是硬约束，也不能把总资源足够推导为任意节点都能执行同一任务。
- **Actor 创建有集群级生命周期协调。** `GcsActorScheduler` 协调选择节点/worker 并提交 Actor 创建任务，Raylet 落实节点侧资源与 worker；Actor 方法通常发往已经定位的同一 Actor 进程，而不是每次调用都像普通 Task 一样自由重新放置。
- **Actor 的状态与并发是额外约束。** 单线程同步 Actor 通常串行执行方法；异步/并发 Actor 可采用不同并发模型，不能把串行与所有调用者之间的全局顺序等同。资源、方法并发、请求积压是不同维度，Actor 空闲也不意味着可随便释放其生命周期资源。

```text
普通 Task：依赖解析 → 选择 Raylet → 获取/复用 worker lease
          → direct RPC 到 worker → 执行 → 产生结果 ObjectRef 对应对象
Actor：创建/定位 Actor → 获得固定进程与生命周期资源 → 方法 RPC
```

### 区分度追问

“集群总共有 16 CPU，但每个节点只有 4 CPU，一个 `num_cpus=8` 的 Task 为什么可能一直 Pending？”应回答资源是单节点可行性约束，不会自动把一个函数拆到两台机器。

### 来源与实现入口

[普通任务提交源码][ray-task-submit]：`RequestNewWorkerIfNeeded`、`PushNormalTask`；[Actor 创建调度源码][ray-actor-sched]：`Schedule`、`CreateActorOnWorker`；[调度策略与本地性][ray-sched]、[资源语义][ray-resources]。

---

<a id="q03"></a>
## 3. Operator 如何通过 Reconcile Loop 将 RayCluster 调谐为实际资源？

**预估流行度：⭐⭐⭐⭐⭐（极高频）**

### 标准答案要点

- **CRD 是期望状态，Operator 是最终一致的控制器。** API Server 保存 RayCluster spec；控制器读取 CR 与相关资源，比较目标和现状，通过创建、更新或删除资源逐步收敛，再更新 status。一次 Reconcile 可能只走完部分步骤，重试不是把整个部署当作原子事务重新执行。
- **基线正常协调顺序先准备依赖再处理 Pod。** `rayClusterReconcile` 的资源链包括 Autoscaler ServiceAccount/Role/RoleBinding、Ingress/Auth Secret、Head/Headless/Serve Service、GCS Storage PVC，最后 `reconcilePods`；条件不满足的步骤可为空操作，某步出错会中断资源链。不能概括成“永远先创建 Head Pod，再创建 Service”。
- **Watch、owner reference、status 和 requeue 各有职责。** 控制器关注 CR 变化及所拥有的 Pod/Service/Secret/PVC 等事件；controller owner reference 支持事件关联与 Kubernetes GC。status 表达观察结果，不替代 spec。稳定路径也会定时 requeue，不能假设所有进展只由 CR generation 变化驱动。
- **Head 与 Worker 模板分工不同。** Head 启动集群控制面，Worker 加入既有集群；Operator 为 Worker 默认补入 Head Service 的 FQDN 与 GCS 端口，最终形成 `ray start --address=<head-service>.<namespace>.svc.<domain>:<gcs-port>`。它不是连接 Dashboard 的 HTTP 端口；用户已显式配置的 address 也不能假设一定被覆盖。
- **Kubernetes 放置 Pod，Ray 注册和调度工作。** Worker Pod 被 kube-scheduler 放到节点后，Raylet 通过 Head/GCS 地址注册；Pod Running 不等于已加入 Ray 资源视图，Ready 也要看实际探针。Operator 通常直接管理 Ray Pods，而不是将每个 Worker Group 简单转换成 Deployment。
- **扩缩容比较期望数量与实际 Pod。** `replicas` 配合 min/max 约束，`workersToDelete` 提供定向删除名单；若只指定删除而不降低期望数，控制器可能补回 Pod。scale expectation 防止缓存尚未观察到创建/删除结果时重复操作。
- **版本细节：多主机 Worker Group 不要数错。** 默认 `numOfHosts=1` 时 replicas 可近似理解为 Pod 数；多主机路径实际目标 Pod 数为副本组数乘以 `numOfHosts`，部分 status 字段虽叫 replicas，实际统计 Pod。本文普通例子均按单 host group 解释。

### 区分度追问

“Operator 创建 Pod 成功，但 informer 缓存暂时还没看到它，下一轮如何避免再创建一个？”应说明 API 写入、缓存观察、幂等协调与 scale expectation，而不只回答‘会自动重试’。

### 来源与实现入口

[RayCluster 控制器][kr-cluster-ctl]：`rayClusterReconcile`、`SetupWithManager`、`reconcilePods`；[Pod 构造][kr-pod]、[数量/FQDN 工具函数][kr-util]、[RayCluster API][kr-cluster-api]。

---

<a id="q04"></a>
## 4. RayCluster、RayJob、RayService 分别管理哪一层生命周期？

**预估流行度：⭐⭐⭐⭐⭐（极高频）**

### 标准答案要点

- **RayCluster 管基础计算集群。** 声明 Head、Worker Group、Ray 启动参数、资源与自动伸缩等；它保证资源向目标收敛，但不自动定义某个业务作业何时提交、成功后是否删除，也不自动部署 Serve 应用。
- **RayJob 管一次作业及所需资源的生命周期。** 可依据 `rayClusterSpec` 创建专属 RayCluster，等待就绪后提交入口程序、跟踪 Ray Job 状态，再执行显式清理策略；也可通过 `clusterSelector` 复用已有集群。专属与复用模式的资源归属和删除责任不同。
- **RayService 管长期 Serve 应用与服务集群。** 在 RayCluster 内部署声明式 Serve 配置，观察应用状态，维护稳定访问入口；当需要换集群时协调 active/pending 两代集群、健康判断及切流。Serve Controller 则在 Ray 内管理应用/replica actor，不能与 Kubernetes Operator 合并为同一个控制器。
- **RayCronJob 管“何时创建 RayJob”，不是替代执行层。** 按 schedule 创建子 RayJob，子作业再管理集群、提交与清理；与前三者形成分层所有权。此基线的 Cron 能力是 alpha，具体字段与并发/防重边界见第 20 题。
- **所有权决定清理边界。** RayJob/RayService 所拥有的 RayCluster，及 RayCluster 所拥有的 Pods/Service/PVC，可通过控制器与 GC 清理；复用的外部 RayCluster 不应被当作某个 RayJob 的临时资源直接删除。finalizer 用于额外停止/存储清理，不是所有资源的通用原子删除协议。
- **场景比较要落到状态机。** 长期共享交互式计算通常选 RayCluster；一次性入口程序和自动生命周期选 RayJob；持续在线 Serve 与升级选 RayService；周期性产生作业选 RayCronJob。不是按“训练/推理”业务名强行划分，RayJob 也可以运行多种分布式计算程序。

| CRD | 核心控制目标 | 不应误认为 |
|---|---|---|
| RayCluster | 集群资源与节点生命周期 | 自带作业成功/失败清理策略 |
| RayJob | 作业提交、状态与专属资源清理 | 每次都必须创建新集群 |
| RayService | Serve 应用健康、稳定入口与集群升级 | 自动迁移任意 Job/Actor 会话 |
| RayCronJob | 按计划创建 RayJob | 已实现 Kubernetes CronJob 全部策略 |

### 区分度追问

“同一个共享 RayCluster 上运行多个 RayJob，其中一个失败，为什么不能无条件执行 DeleteCluster？”应理解归属、租户影响、selector 复用模式和集群级故障域。

### 来源与实现入口

[RayCluster API][kr-cluster-api]、[RayJob API][kr-job-api]/[控制器][kr-job-ctl]、[RayService API][kr-service-api]/[控制器][kr-service-ctl]、[RayCronJob API][kr-cron-api]。

---

<a id="q05"></a>
## 5. Ray Autoscaler、HPA 与 Kubernetes Cluster Autoscaler 如何协作？

**预估流行度：⭐⭐⭐⭐⭐（极高频）**

### 标准答案要点

- **Ray Autoscaler 规划 Ray 集群容量，不负责实际执行函数。** 启用 `enableInTreeAutoscaling` 后，KubeRay 在 Head Pod 注入 sidecar。它读取节点资源和 pending Task/Actor/Placement Group 的逻辑资源需求，结合 worker 类型、min/max 和资源形状进行容量规划，而不是仅看物理 CPU/GPU 利用率。
- **扩容通过 CR 间接落实。** KubeRay provider 将新增容量转成 RayCluster Worker Group 的 replicas 等字段变化；Operator 观察 spec 并创建 Pod。Autoscaler 不是绕过 API Server 直接调用 kube-scheduler，也不是自己创建云主机。
- **缩容需要 Ray 层安全判断和 Kubernetes 层删除。** Autoscaler 判断 idle/drain 与容量约束，在缩减期望数的同时提供 `workersToDelete` 等信息；Operator 删除相应 Pod。两个控制循环异步协同，Pod 数变化、Ray 节点退出和状态刷新不是同一时刻。
- **kube-scheduler 决定新 Pod 放到哪台 Kubernetes Node。** 若已有节点没有满足 requests、GPU、污点/亲和性等条件的空间，Pod Pending。Cluster Autoscaler 根据可通过扩容解决的不可调度 Pod 与节点组模板添加底层 Node；新 Node 就绪后再由调度器放置 Pod。
- **HPA 通常依据指标伸缩有 scale 子资源的工作负载。** CPU 利用率等指标无法直接表达 PG 原子资源需求、Actor 生命周期资源或 Ray worker idle。不要让 HPA 与 Ray Autoscaler 同时独立改同一批 worker 的目标容量；RayService/RayCluster 也不是一个可以照抄 Deployment HPA 的等价对象。
- **无法满足的需求不保证触发无限扩容。** 某 Actor 需要单节点 8 GPU，而所有 Worker Group 都只有 4 GPU，增添更多 4 GPU Pod 仍无法满足；同时受 maxReplicas、配额、可用 GPU 节点组和云容量限制。CA 能扩 Node 也不等于 Ray 资源声明正确。

```text
Ray pending 逻辑资源需求
  → Ray Autoscaler 选择 Worker Group / 容量
  → PATCH RayCluster spec
  → KubeRay Operator 创建 Worker Pod
  → kube-scheduler 尝试放置
  → 若可通过扩节点解决 Pending：Cluster Autoscaler 扩 Kubernetes Node
  → Pod 启动、Raylet 注册 → Ray 调度器获得新容量
```

### 区分度追问

“CPU 利用率只有 5%，为什么 Ray 仍可能扩容？反过来 CPU 100% 为什么不一定扩？”应说明 pending 逻辑资源需求、资源声明和节点类型，而不是把两级 autoscaler 都当 CPU 阈值控制器。

### 来源与实现入口

[固定自动伸缩指南][ray-autoscale-guide]、[Ray 与 Kubernetes autoscaler 分工][ray-autoscale-k8s]；[KubeRay provider][ray-auto-provider]、[Pod sidecar 注入][kr-pod]、[Worker Pod 协调][kr-cluster-ctl]。

---

<a id="q06"></a>
## 6. Ray 逻辑资源与 Kubernetes requests/limits 有何区别？GPU 如何分配？

**预估流行度：⭐⭐⭐⭐⭐（极高频）**

### 标准答案要点

- **这是两层 admission/scheduling 约束。** Kubernetes requests 用于 Pod 到 Node 的调度，CPU/memory limits 与设备分配影响容器运行；Ray `num_cpus`、`num_gpus`、自定义资源用于 Pod 内 Ray 节点到 Task/Actor 的调度。Kubernetes 不知道每个 Ray Actor，Ray 逻辑 CPU 也不等于 Linux CPU 核的硬绑定。
- **资源向量必须在单节点可行。** Raylet 依据资源容量与剩余逻辑资源安排 worker；普通 Task 执行期间占用所声明的资源，显式声明的 Actor 资源通常在生命周期内保留。自定义资源是调度标签/数量约束，不会凭空创建物理设备或实现硬件隔离。
- **默认 CPU 是必须说准的历史兼容点。** 本基线普通 Task 默认 1 CPU；Actor 默认在调度时要求 1 CPU，运行时占用 0 CPU。因而不能用默认 Actor 数量推断 CPU admission 限制；官方建议显式设置 Actor `num_cpus`。
- **CPU 声明不自动限制线程数或真实用量。** 函数仍可能开很多线程；Ray 逻辑资源过量声明、原生库线程数、容器 CPU throttling 都可能改变吞吐。性能治理要同时看逻辑配置、容器限制与 BLAS/框架线程参数。
- **GPU 先由 Kubernetes 提供可见设备，再由 Ray 分配逻辑资源。** 节点需驱动与 device plugin，Pod 请求如 `nvidia.com/gpu`；KubeRay/Ray 的启动资源信息应与实际可见 GPU 一致。Task/Actor 声明 `num_gpus` 后，Ray 分配设备 ID 并通过 `CUDA_VISIBLE_DEVICES` 等机制设置可见性；这不等于为每个 Actor 分配独立显存配额。
- **Fractional GPU 不是显存隔离。** `num_gpus=0.5` 允许逻辑共享同一设备，两个进程仍可能抢显存或计算。MIG、time-slicing、MPS 的隔离和共享语义来自设备/驱动配置，不能仅凭 Ray 的小数资源声明保证。单个多 GPU Actor 也不会自动变成跨节点分布式训练。
- **版本差异：Autoscaler 的资源推导随 Ray 变化。** Ray ≥2.41 可读取 Ray container requests；更早口径主要依赖 `rayStartParams` 或 limits。KubeRay ≥1.4 虽允许省略 `rayStartParams`，自动伸缩镜像还需 Ray ≥2.45 才支持相应省略路径；不要只看 CRD 是否接受字段。

```python
import ray

@ray.remote(num_cpus=2, num_gpus=1)
class GPUWorker:
    def run(self):
        return "work requiring one visible GPU"
```

该例只表示资源声明，不证明环境已安装 GPU 库或具备可用设备。

### 区分度追问

“给 Pod 申请 4 GPU，再启动 8 个 `num_gpus=0.5` Actor，是否保证每个 Actor 能使用半张卡的显存？”正确答案是否定的，并应区分逻辑共享、设备可见性与硬件隔离。

### 来源与实现入口

[Ray Resources][ray-resources]、[自动伸缩资源读取边界][ray-autoscale-guide]；[KubeRay Pod 构造][kr-pod]、[资源配置解析源码][ray-auto-config]。

---

<a id="q07"></a>
## 7. Head/GCS 故障如何恢复？Redis 与 RocksDB 容错的边界是什么？

**预估流行度：⭐⭐⭐⭐⭐（极高频）**

### 标准答案要点

- **默认不具备 GCS 状态持久化。** GCS 将集群元数据放在内存，Head/GCS 丢失后，新进程不能凭空重建全部原有 Actor/PG/节点视图。Kubernetes 重建 Head Pod 只恢复进程/容器，不自动恢复原来的 Ray 控制面状态。
- **历史成熟路径是外部 Redis 后端。** 启用 GCS FT 并指向 Redis，GCS 将需要恢复的元数据写到外部存储；Head 重启后读取数据，恢复集群级协调。Redis 本身必须存活、可达并有适当 HA/持久化配置，单个无持久化 Redis 只是把故障点搬走。
- **新路径是 GCS 内嵌 RocksDB + 持久卷。** KubeRay 1.7.2 API 支持 `backend: rocksdb`；Ray 2.57 的 `GcsServer` 已有 Linux 下 RocksDB 存储分支，分别使用 `tables`/`kv` 子目录。其状态落在 Head 挂载的持久目录，而非 Head 临时文件系统；Head 重建后必须重挂同一个存活的卷才能恢复。
- **RocksDB 为 alpha、默认关闭，不是 Redis 默认替代品。** Operator 需打开 `GCSFaultToleranceEmbeddedStorage`；官方滚动指南要求 KubeRay ≥1.7、Ray ≥2.57、Linux 和可重挂载 durable PV。API 中 backend 的兼容默认为 redis，也不表示所有未配置的 RayCluster 自动启用 Redis FT；既有集群的 backend 不可任意切换。
- **重连依赖地址、重启与等待窗口。** Worker Raylet 在 GCS 恢复后重连并恢复集群视图；若 Head IP 变化，应使用稳定可重新解析的服务地址。Ray 2.57 通用文档给出 `RAY_gcs_rpc_server_reconnect_timeout_s` 默认 60 秒，KubeRay FT 路径会为 Worker 配置更长窗口，应核对最终 Pod 注入值；该阈值不是恢复 SLA。
- **恢复期间不是所有功能都照常运行。** 存活 Worker 上已经运行的 Task/Actor 和已有对象可以继续存活；但 Actor/PG 创建、删除、重建，节点注册、资源管理和 worker 进程创建等依赖 GCS 的操作会暂停或不可用。Head 内一起死亡的 driver/actor、对象 owner 或业务内存仍需分别处理。
- **恢复的是元数据，不是应用快照。** 不会自动保存函数执行到哪一行、Actor 内存、任意本地文件和外部副作用；Task/Actor 重试、对象 lineage、应用 checkpoint 是另一些机制。固定 Ray 2.57 文档对 Redis GCS FT 的官方支持范围明确限定为 KubeRay 下 Ray Serve 容错；其他普通 Task/Actor 应用不能据此声称端到端官方 HA。
- **PVC 生命周期与单 writer 是重要限制。** Operator-managed PVC 默认跟随 RayCluster；`Retain` 可保留，但不是备份。新 RayService 蓝绿集群默认取得新 PVC，不自动继承旧元数据；同时运行两个 Head 共享同一个 RocksDB 路径违反单 writer 前提，RWX 卷不提供 GCS 主从选举。

```yaml
# 仅为 RayCluster spec 片段；还需 Operator feature gate、StorageClass 等前提。
gcsFaultToleranceOptions:
  backend: rocksdb
  storage:
    size: 1Gi
    deletionPolicy: Retain
```

**版本边界补充：** Ray 2.57 的固定 GCS 文档仍主要讲 Redis，但固定源码已经存在 RocksDB；不能据旧文档缺少介绍否定源码支持，也不能反过来把 alpha 描述成 GA。源码还保留错挂旧卷/权威 cluster ID 防护的后续工作注释，不应宣称所有 stale-data 情况都已 fail-fast。

### 区分度追问

“Head 挂了，Worker Actor 没退出，为什么创建新 Actor 仍可能失败？给 GCS 配 PVC 是否能恢复该 Actor 刚处理到一半的业务请求？”应同时解释控制面恢复窗口和业务状态持久化边界。

### 来源与实现入口

[固定 GCS 容错说明][ray-gcs-ft]、[GCS 后端源码][ray-gcs-impl]；[RocksDB 前提（滚动补充）][kr-rocks-ft-live]、[Feature gates][kr-features]、[存储 API][kr-cluster-api]、`reconcileGCSStoragePVC` [源码][kr-cluster-ctl]、[Pod FT 参数注入][kr-pod]。

---

<a id="q08"></a>
## 8. RayService 如何实现蓝绿式零停机升级？

**预估流行度：⭐⭐⭐⭐⭐（极高频）**

### 标准答案要点

- **先区分 Serve 配置更新与换集群。** 只修改 `serveConfigV2` 通常向现有集群重交配置；改变会触发集群升级的 RayCluster 模板时，Operator 准备 pending RayCluster，同时让 active 继续服务。不是每次修改 spec 都复制整个集群，伸缩等字段还被升级 hash 排除。
- **新集群要真正具备服务能力，不能只看 Pod Running。** 控制器等待 Head 就绪、通过 Dashboard 提交 Serve 配置并轮询应用状态；普通提升路径要求应用非空、所有应用为 `RUNNING`。总体 Ready 还观察 ready 的 Serve EndpointSlice 端点，这与 Head 就绪、业务吞吐验收是不同层次。
- **流量入口必须分清。** 稳定 `<rayservice>-head-svc` 指向当前 Head，用于 Dashboard/Jobs/Ray Client 等访问；推理通常走稳定 `<rayservice>-serve-svc`。普通蓝绿升级会更新两类 Service 的目标，但不能把切 Head Service 说成所有推理流量唯一的切换机制。
- **提升是状态与资源共同收敛。** `reconcileServicesToReadyCluster` 使稳定入口指向就绪集群，控制器确认 Head/Serve Service 指向一致后，将 pending 提升为 active、清空 pending 状态。外部 LB、EndpointSlice 与连接转发表仍有各自收敛过程，不是 CR status 一写就原子迁移全部请求。
- **旧集群延迟删除，但不是自动回滚。** 基线默认延迟 60 秒，可由 `rayClusterDeletionDelaySeconds` 覆盖；控制器对已不再是 active/pending 的关联集群记录清理时间，再执行删除。延迟从控制器的清理判断计时，不是精确从最后一个业务请求结束计时；删除 RayService 本身时也不沿用正常升级保留窗口。
- **“零停机”是先准备后切流的设计目标。** 不自动迁移已建立 TCP 连接、长流式响应、任意 Ray Job/Actor/对象会话；客户端重试、排空、模型冷启动、服务容量和业务兼容性仍需验收。保留旧集群 60 秒并不意味着控制器会根据 5xx 自动切回。
- **资源与状态成本要明确。** 普通蓝绿通常短时需要两套完整工作负载容量；持久化业务状态要放在可跨集群访问的外部系统，不能把两个独立 GCS/对象存储视为同一集群。增量策略可降低额外容量，但多了 Gateway 与权重状态机，详见第 18 题。

```text
旧 active 持续服务
  → 创建新 pending → Head 就绪 → 部署 Serve → 应用/端点就绪
  → 更新稳定入口 → pending 提升为 active
  → 旧集群进入延迟清理 → 删除
```

### 区分度追问

“客户端正在进行两分钟的流式推理，Service selector 切换后是否会自动把该连接迁移到新集群？”应回答不会凭 selector 实现会话迁移，并讨论排空、超时、客户端重试与 SLO 验收。

### 来源与实现入口

[RayService 控制器][kr-service-ctl]：`reconcileServicesToReadyCluster`、`reconcilePromotionAndServingStatus`、`cleanUpRayClusterInstance`；[Service 构造][kr-service-build]、[API][kr-service-api]、[固定 RayService 指南][ray-service-guide]、[Serve 原地更新][ray-serve-updates]。

---

<a id="q09"></a>
## 9. RayJob 如何创建集群、提交作业、跟踪状态并清理资源？

**预估流行度：⭐⭐⭐⭐（高频）**

### 标准答案要点

- **无 selector 时创建专属 RayCluster。** Operator 根据 `rayClusterSpec` 构造并设置 RayJob owner，记录 jobId/clusterName，等待集群与提交接口就绪，再提交入口程序。这样把“申请集群 → 提交 → 监控 → 清理”变成声明式状态机，省去用户手工追踪临时集群和遗留 Pod。
- **复用模式不是临时集群模式。** `clusterSelector` 用于选择已有集群，本基线控制器按约定的集群名键查找，不应扩展成任意标签自动匹配多个集群。找不到会报错；清理路径对 selector 模式跳过集群删除，避免误删共享计算环境。
- **提交器和分布式应用是不同对象。** 默认 `K8sJobMode` 创建 Kubernetes Job 执行提交 CLI；还有 Operator 发 Jobs API 的 `HTTPMode`、等待外部提交的 `InteractiveMode`、在 Head 注入提交容器的 `SidecarMode`。K8s submitter Job 不是所有 Ray worker 的执行容器，SidecarMode 也不是单独的 Kubernetes Job。
- **跟踪两套状态。** `JobStatus` 来自 Ray，表示 PENDING/RUNNING/SUCCEEDED/FAILED/STOPPED 等；`JobDeploymentStatus` 表示 Operator 的初始化、提交、重试、暂停、完成等管理阶段。Ray Job 进入终态不保证同一轮控制器就已完成资源清理。
- **失败重试分两层。** RayJob `backoffLimit` 默认 0，控制整个 RayJob 的重试；`submitterConfig.backoffLimit` 作用于提交器。Deadline 等特定失败并非一律重试；整个作业重试可能重新执行外部副作用，需要应用幂等，不能从 submission ID 或 Kubernetes Job 推导 exactly-once。
- **没有配置就不应假设自动删除。** 旧式 `shutdownAfterJobFinishes` 缺省 false；开启后按 `status.endTime + ttlSecondsAfterFinished` 清理专属集群，TTL 缺省 0。基线常规路径保留完成的 submitter Job 便于查日志，不自动删除 RayJob；这是 KubeRay 管理逻辑，不是 Kubernetes Job 原生 TTL 的同义字段。
- **新式 deletionStrategy 提供更细清理。** 支持 DeleteWorkers、DeleteCluster、DeleteSelf、DeleteNone；DeleteWorkers 在本实现中通过 suspend Worker Group 交给 RayCluster 控制器落实。可按成功/失败或 `deletionRules` 的状态条件与 TTL 选择；旧 onSuccess/onFailure 与新 rules 等表达不能随意混用。多条到期规则按影响程度选一个动作，不是依 YAML 顺序全部执行。
- **删除还有 best-effort 停作业与最终清理。** RayJob stop finalizer 尝试停止未终结的远端 Job，但不能声称一定等待远端 STOPPED 才解除；RayCluster 的 GCS 存储清理 finalizer 又是另一条链。API 删除、远端停止与 GC 完成不是同一时刻。

**版本边界：** `RayJobDeletionPolicy` 在 KubeRay 1.6 升 beta、默认开启，但策略仍需显式配置。1.7 的 `SidecarSubmitterRestart` 是独立 alpha gate、默认关闭，源码注明额外 Kubernetes 版本/ContainerRestartRules 前提；不要把支持 SidecarMode 等同于已支持受控 sidecar 重启。

### 区分度追问

“Submitter Job 成功退出，是否必然代表所有 Ray 分布式工作成功且集群已删除？”应区分提交参数/等待行为、Ray Job 状态、Operator deployment 状态与清理策略。

### 来源与实现入口

[RayJob 控制器][kr-job-ctl]：`constructRayClusterForRayJob`、`handleShutdownAfterJobFinishes`、`handleDeletionRules`、`executeDeletionPolicy`；[API][kr-job-api]、[CRD schema][kr-job-crd]、[Feature gates][kr-features]、[固定 quickstart][ray-job-guide]。固定 quickstart 的 TTL 文案部分不一致，清理细节以上述 1.7.2 控制器为准。

---

<a id="q10"></a>
## 10. Placement Group 如何原子预留资源？四种策略如何选择？

**预估流行度：⭐⭐⭐⭐（高频）**

### 标准答案要点

- **PG 是一组资源 bundle 的协调预留。** 每个 bundle 是必须能在单节点容纳的资源向量，例如 `{CPU: 2, GPU: 1}`。GCS 协调 PG 放置，节点 Raylet 落实预留；整组无法满足时保持 Pending，不把部分预留当作已就绪的可用 PG 暴露给应用。
- **资源预留与任务调度是两步。** 创建 PG 并等待 `pg.ready()` 只证明预留成功；Task/Actor 仍需通过 `PlacementGroupSchedulingStrategy` 指定使用该 PG，必要时绑定 bundle index。单个任务不能把多个 bundle 合并成一个跨节点地址空间。
- **PACK/SPREAD 是软偏好。** PACK 尽量把 bundles 放到较少节点，SPREAD 尽量分散；无法满足偏好时仍可采用其他可行分布。STRICT_PACK 要求全部 bundles 位于同一节点；STRICT_SPREAD 要求每个 bundle 位于不同节点，不能为了尽快运行而违反硬约束。
- **PG 避免的是分布式协同任务的资源碎片和部分抢占。** 多 Actor 协作前先获得整组资源，减少只启动部分成员后互相等待的风险。原子性属于资源预留，不保证用户函数同时启动/完成、不提供业务事务提交或模型同步协议。
- **全局总量够不等于放得下。** STRICT_PACK 要求某一个节点承接总 bundle 资源；STRICT_SPREAD 需要足够多的不同节点；资源类型、GPU 形状和其他 PG 预留也会导致不可满足。Autoscaler 可根据 PG demand 规划节点，但只有可满足的 Worker Group 才有用。
- **生命周期和子任务配置也要考虑。** 长期存在的 PG 会占用预留资源；移除 PG 后使用它的任务/Actor 会受到影响。子任务是否继承 PG 取决于明确配置，不能假定调用树天然都使用同一组资源。高阶拓扑策略的 alpha 能力不与这四种基本策略混为一个成熟度结论。

```python
import ray
from ray.util.placement_group import placement_group
from ray.util.scheduling_strategies import PlacementGroupSchedulingStrategy

ray.init(address="auto")
pg = placement_group([{"CPU": 2, "GPU": 1}] * 2, strategy="STRICT_SPREAD")
ray.get(pg.ready())

@ray.remote(num_cpus=2, num_gpus=1)
class TrainWorker:
    def __init__(self, rank):
        self.rank = rank

workers = [
    TrainWorker.options(
        scheduling_strategy=PlacementGroupSchedulingStrategy(
            placement_group=pg,
            placement_group_bundle_index=rank,
        )
    ).remote(rank)
    for rank in range(2)
]
```

例子要求至少两个能各容纳一个 bundle 的 Ray 节点；仅展示资源协同，不包含真实训练、集合通信或 checkpoint。

### 区分度追问

“8 GPU 分布在两个 4 GPU 节点，两个各需 4 GPU 的 bundle 用 STRICT_PACK 能成功吗？”应回答不能，并能解释改 PACK 或 STRICT_SPREAD 后的放置与通信取舍。

### 来源与实现入口

[Placement Groups][ray-pg]、[调度策略][ray-sched]；[GCS 集群级 PG 职责][ray-gcs-ft]、[Autoscaler PG 需求规划源码][ray-auto-sched]。

---

<a id="q11"></a>
## 11. ObjectRef、Plasma、跨节点拉取与 spilling 如何管理对象生命周期？

**预估流行度：⭐⭐⭐⭐（高频）**

### 标准答案要点

- **ObjectRef 是结果标识与依赖，不是对象值或永久存储凭证。** 大型共享对象可存入节点 Plasma；提交者创建原始引用并成为 owner，执行者产生值，存储节点提供实际字节。这三者可以不同，不能拿“对象在哪”代替“谁管理元数据和生命周期”。
- **对象不可变，依赖传递驱动获取。** 顶层 ObjectRef 参数可在任务执行前解析/取到值，嵌套引用的解引用方式不同；同机 worker 可映射共享缓冲区，跨节点需要根据位置目录拉取对象。Ray 不会把每个对象值自动广播到所有节点。
- **本机零拷贝是有条件的。** NumPy 等共享缓冲区可直接读取，通常只读；普通 Python 对象可能仍要反序列化分配，跨节点有网络传输。持有零拷贝数组也可能延长底层缓冲区存活，不能只 `del ObjectRef` 就认定对象存储已释放。
- **分布式引用计数覆盖远端与嵌套引用。** 本地 Python 变量、任务依赖、传给其他进程的引用，以及对象内部嵌套的 ObjectRef 都影响释放。owner 协调这些信息；删除一个局部变量不是全局删除事务，外部显式序列化引用也可能导致长期 pinning。
- **spilling 解决内存容量，不解决全部容错。** 对象存储压力下，可将对象写入配置目录，需要时恢复；默认本地 session 文件系统会随节点/磁盘故障丢失。要考虑容量、IOPS、恢复延迟和引用保留，不能把 spill 文件当成业务 checkpoint 或 GCS 备份。
- **数据丢失与 owner 丢失是不同故障。** 先尝试其他副本，无副本时可依赖任务 lineage 重执行生产任务；要求 owner、依赖和 lineage 等条件成立。`ray.put` 没有生产任务 lineage 可重执行；owner 死亡不在同一自动恢复保证内，即使残余字节还在也可能得到 `OwnerDiedError`。
- **资源排障要分堆内存与对象存储。** Python heap、Plasma、tmpfs `/dev/shm`、spill 磁盘、容器 memory limit 是不同但相互影响的预算。减少无界 pending 引用、控制批次与使用背压，通常比简单扩大 Pod 内存更根本。

### 区分度追问

“对象已经 spill 到磁盘，为什么 owner 死亡后仍不能保证 `ray.get()` 成功？”应说明 spilling 保存字节，owner 负责引用与对象元数据，二者不是同一恢复协议。

### 来源与实现入口

[Objects/分布式引用计数][ray-objects]、[Serialization][ray-serialize]、[Object Spilling][ray-spill]、[对象故障恢复][ray-object-ft]；`OwnershipBasedObjectDirectory::SubscribeObjectLocations` [源码][ray-obj-dir]。

---

<a id="q12"></a>
## 12. Worker、Task、Actor 与对象故障分别如何恢复？

**预估流行度：⭐⭐⭐⭐（高频）**

### 标准答案要点

- **先区分四层恢复。** Kubernetes/Operator 重建 Pod，Ray 处理节点与 worker 失效，Task/Actor 按框架配置重试或重启，应用再恢复业务状态。新 Pod Running 不能证明原来的任务进度或对象 owner 已恢复。
- **普通 Task 的系统故障重试与用户异常不同。** Ray 2.57 默认因 worker/节点意外失败最多重试 3 次，`max_retries=0` 禁用、`-1` 无限；用户函数抛异常是否重试由 `retry_exceptions` 等配置决定。重复执行可能重复写外部系统，返回错误也不证明外部副作用未发生。
- **Actor 重启和方法重试是两个开关。** `max_restarts` 默认 0，控制 Actor 重建；`max_task_retries` 默认 0，控制方法失败后的重试。启用方法重试会出现 at-least-once 风险，Actor 可在处理完请求、回复前故障；不能宣称自动重试就是 exactly-once。
- **Actor 重建不自动还原内存。** 新进程重新运行构造函数，应用需读取 checkpoint，重建模型/连接等状态。非 detached Actor 与 owner 的命运绑定，owner 死亡可能阻止其恢复；detached 解除这类创建者绑定，但不解决自身状态持久化或整个集群生命周期问题。
- **对象恢复可能重新执行已完成 Task。** 无可用对象副本时，Ray 可沿 lineage 重新执行生产任务及依赖；`ray.put`、owner 死亡、lineage 缺失和不可重执行工作都构成边界。因此“Task 已成功一次”不是其计算永远不会再次运行的保证。
- **Head 故障不只是另一台 Worker 故障。** 它可能同时失去 GCS、driver、Serve 控制面或对象 owner。GCS FT 恢复集群元数据，不能一并恢复 Head 进程里未持久化的业务状态；存活 Worker 继续运行也不等于后续新调度与结果读取一定成功。
- **设计可恢复业务要选明确的提交边界。** checkpoint 需包含可恢复状态与版本，外部写入可用幂等键/去重/事务，恢复后重新验证与上次成功处理位置的关系。批处理、长 Actor、流式服务可以有不同恢复策略，但不要用框架重试代替业务一致性设计。

**版本口径：** 上述默认重试值来自 Ray 2.57 的 Task/Actor 故障文档；不是所有上层库、用户包装器和历史版本的统一默认值。

### 区分度追问

“Actor 向数据库插入成功后、返回响应前崩溃，客户端重试会发生什么？”应讨论去重与幂等，并说明失败响应不是事务未提交的证据。

### 来源与实现入口

[Task fault tolerance][ray-task-ft]、[Actor fault tolerance][ray-actor-ft]、[Object fault tolerance][ray-object-ft]、[GCS fault tolerance][ray-gcs-ft]；[Operator Pod 调谐][kr-cluster-ctl]。

---

<a id="q13"></a>
## 13. Autoscaler V2 相比 V1 改变了什么？优先级与安全缩容如何实现？

**预估流行度：⭐⭐⭐⭐（高频）**

### 标准答案要点

- **两代都以资源需求规划容量，不是 CPU HPA。** V2 将 GCS 集群资源/需求快照、资源需求调度器、Instance Manager、Reconciler 和 provider 的副作用分开。实例状态转换与每个 worker 的 activity/idle 信息更易观察，实际 Task 放置仍由 Ray 调度机制完成。
- **V2 使用 GCS 资源状态与实例协调。** 资源规划器模拟已有/待启动节点的容量、任务和 PG demand，结合 min/max 与用户容量约束决定扩缩；Instance Manager/Reconciler 跟踪实例从请求、启动、运行到终止的状态，再由 KubeRay provider 修改 CR。不能把一次规划快照说成与 Kubernetes Pod 状态原子同步。
- **优先级是扩容候选偏好，不是绝对统治权。** KubeRay 1.7 提供 Worker Group `priority`，Ray ≥2.56 且 V2 才使用，默认 0、较大值更优。固定 scheduler 的候选排序还先考虑资源适配 score、可恢复资源可用性，再比较 priority 等因素；不能无视 GPU 形状、min/max 或无法满足的 bundle。
- **它不是 Kubernetes Pod Priority。** Worker Group priority 影响 Ray 选择哪类容量，`priorityClassName` 影响 kube-scheduler 的 Pod 级优先与抢占。也不能由扩容偏好推导“缩容必然先删除最低 priority”；终止排序、idle 时间、需求保护和容量约束另有路径。
- **idle 不等于物理 CPU 0%。** 活跃 Task/Actor、被引用对象、资源预留/需求及节点状态都会影响缩容；固定指南讨论内存与 spill 对象的引用。V2 观察 `idle_duration_ms` 并避免删掉 pending demand 仍需要的节点，具体细则不能简化成固定利用率阈值。
- **安全缩容重在状态与 drain 协调。** V1 曾有终止处理中节点重新活跃的竞态；V2 使用 graceful draining 减少这类损失。但 V1 源码也存在 `drain_nodes_via_gcs`，不能说只有 V2 会发 drain。drain 不是状态迁移协议，强制终止、截止时间和底层故障仍可能中断工作。
- **默认版本要分 Ray 与 KubeRay 两个轴。** KubeRay ≥1.4 可用 `autoscalerOptions.version: v2` 显式选择；基线 API 注释说明 Ray ≥2.47 未指定时默认 V2。Ray 2.10 的 alpha 起点、1.7 的 priority 字段、2.56 的 priority 支持不是同一个版本分界。

**证据边界：** 固定 Autoscaler V2 设计文档正文仍自述解释 Ray 2.48，不用它证明所有 2.57 细节；priority 与终止逻辑以固定 scheduler 为准。本文不声称所有远端引用永久阻止缩容，也不声称 V2 完全忽略对象引用。

### 区分度追问

“高 priority 的 GPU Group 存在，为什么 V2 仍可能先扩另一个 Group？缩容时又为什么不能简单倒序删除？”应分别解释候选适配排序与终止协调，而非背诵‘高优先级先用’。

### 来源与实现入口

[API 版本/priority 注释][kr-cluster-api]、[V2 设计][ray-auto-v2-design]、[V2 scheduler][ray-auto-sched]、[KubeRay provider][ray-auto-provider]、[固定自动伸缩指南][ray-autoscale-guide]、[V1 drain 源码][ray-auto-v1]。

---

<a id="q14"></a>
## 14. Ray 控制面与数据面如何通信？为什么对 Pod 网络更敏感？

**预估流行度：⭐⭐⭐⭐（高频）**

### 标准答案要点

- **逻辑上区分元数据协调、任务 RPC 与对象字节传输。** GCS/Raylet/Core Worker 之间有 gRPC/RPC 控制与执行通信；对象位置订阅与对象拉取负责结果字节。数据面也可以使用 RPC 机制，不能把“控制/数据分离”误解为必须两套物理网络，或只有控制面使用 RPC。
- **Head Service 解决发现，不代理所有节点通信。** Worker 用它定位 GCS 加入集群，后续 worker lease、Actor 方法和对象传输会访问具体 worker/Raylet/对象端点。只验证 Dashboard 或 GCS 端口可达，不证明所有 Pod 间调用与数据传输可达。
- **端口范围比一般单端口 Web 服务更复杂。** Ray 2.57 文档默认 GCS 6379、Ray Client 10001、Dashboard 8265；另有 node manager、object manager、agent 和 worker RPC 端口，部分可随机，worker 默认范围 10002–19999，可显式配置列表/范围。最终以生成的 Pod 命令和实际配置为准，不能把文档默认等同于所有 KubeRay 模板。
- **任务粒度和对象体积放大网络代价。** 大量短任务会放大 RPC 延迟与调度开销，大对象跨节点传输消耗带宽与内存，Actor 同步和分布式集合通信受尾延迟影响。本地性/PG 只能改善放置取舍，不保证没有跨节点通信。
- **网络故障可能表现为调度、依赖或恢复问题。** Pod IP 不可达、DNS/Service 解析失败、NetworkPolicy 拦截、MTU/连接跟踪问题，都可能造成节点注册失败、Actor 调用超时、对象拉取积压或 GCS 重连失败；不能全部归为 Ray 调度器慢。
- **应用还可能有自己的传输协议。** NCCL、训练 rendezvous、存储下载或外部数据库端口并不由“放通 Ray gRPC”一并覆盖。安全策略需分别核对集群内通信、Operator 到 Dashboard、Gateway 到 Serve、DNS 与外部依赖，不应直接对公网开放内部控制端口。
- **版本边界：KubeRay 1.7 的原生 NetworkPolicy 能力仍为 alpha、默认关闭。** 即使启用，也要检查实际生成策略及外部入口；不能宣称所有外围依赖自动放行，或把某 CNI 下的连通结果推广到所有平台。

### 区分度追问

“Worker 已在 Dashboard 显示 Alive，但 `ray.get()` 拉取远端大对象一直等待，下一步检查什么？”应分离控制面注册与对象数据路径，检查具体 Pod/端口、位置、带宽、磁盘与内存，而非只重启 Head。

### 来源与实现入口

[Ray 端口配置][ray-ports]、[任务 RPC 源码][ray-task-submit]、[对象位置/传输协调][ray-obj-dir]；[KubeRay Pod 构造][kr-pod]、[NetworkPolicy gate][kr-features]、[1.7 发布说明][kr-release-170]。

---

<a id="q15"></a>
## 15. 为什么不直接用 Kubernetes Deployment 运行分布式程序？

**预估流行度：⭐⭐⭐⭐（高频）**

### 标准答案要点

- **Deployment 的核心是维护一组 Pod 副本与 rollout，不理解 Ray 运行时。** 它不知道 Actor 状态、worker lease、ObjectRef 依赖、PG 资源预留或 GCS 元数据；Pod 健康与副本数相等不证明分布式任务的资源/依赖已满足。
- **手工运行 Ray 是可能的，但需要自己补齐控制逻辑。** 可以用 Pod/Deployment/Service 启动 Head 和 Worker，再加入同一 Ray 集群；仍需处理 Head 单实例、服务发现、启动参数、资源一致性、失败替换、autoscaler 的 Kubernetes provider 与生命周期清理。KubeRay 不替代 Ray，而是提供这些 Kubernetes-native 调谐能力。
- **Head 不能靠普通多副本 rollout 变成 HA。** 两个独立 GCS 不是自动形成共识复制组，同一路径 RocksDB 也不能并发写；普通 Deployment 的 surge 机制可能与单 Head/单 writer 假设冲突。正确 HA 需要明确 GCS 存储、重启、重连与故障域设计。
- **两层调度各解决一层问题。** kube-scheduler 把 Pod 放到 Node，Ray 在 Ray 节点内/之间放置 Task/Actor；Ray PG 的资源原子预留不等于 Kubernetes Pod gang scheduling。需要 Pod 级队列/配额/gang 时，要另行设计 Kueue、Volcano 等集成，不能默认 PG 自动保证所有 Worker Pod 同时得到 Node。
- **KubeRay 为上层工作提供专门状态机。** RayJob 接管临时集群、提交与清理，RayService 接管应用健康与切流；手工 Deployment 必须另写脚本/控制器才能获得类似语义。相比之下，长期共享 RayCluster 可减少启动成本，但要额外治理作业干扰、资源预算与清理责任。
- **Operator 也不提供所有生产保证。** 正确 CRD 不保证网络/GPU/存储可用，不代替 checkpoint、外部幂等、业务回滚或多租户隔离。应把“更少自建控制逻辑”作为优势，而不是说有 KubeRay 就不会发生分布式故障。

### 区分度追问

“给 Head Deployment 设置 replicas=2，再共享 Redis，是否自动得到双活 GCS？”应否定，并区分元数据存储、控制面唯一实例与协调/选主协议。

### 来源与实现入口

[RayCluster 资源协调][kr-cluster-ctl]、[Pod/Head Service 构造][kr-pod]、[Cluster concepts][ray-cluster-concepts]、[GCS 单实例与恢复（滚动补充）][ray-gcs-live]；[RayJob][kr-job-ctl]、[RayService][kr-service-ctl]。

---

<a id="q16"></a>
## 16. Ray Serve 副本伸缩与 Ray 集群伸缩如何形成两级反馈循环？

**预估流行度：⭐⭐⭐⭐（高频）**

### 标准答案要点

- **Serve autoscaler 决定 deployment replica 数，不直接决定 Pod/Node 数。** Serve replica 是 Ray Actor；控制器观察请求队列与 ongoing requests 等指标，依据每 replica 的目标负载、min/max、扩缩延迟和增长/缩小因子计算期望副本，再创建/移除 Actor。
- **请求指标与 CPU 指标不同。** 基线策略汇总 handle 排队请求与运行请求，默认队列策略根据总请求与每 replica 目标 ongoing requests 估算容量。请求数不能直接等同于 GPU 利用率或 QPS；批处理、请求时长和模型执行方式都会影响适当阈值。
- **Actor 创建把应用需求转成 Ray 资源需求。** 新 Serve replica 声明 CPU/GPU/PG 等资源，现有 Ray 节点放不下时出现 pending demand；Ray Autoscaler 再选择 Worker Group 并修改 RayCluster，Operator 创建 Pod，必要时由 Cluster Autoscaler 扩 Kubernetes Node。
- **缩容也分层进行。** Serve 先减少 replica actor，按其生命周期与请求排空机制释放逻辑资源；Ray Autoscaler 再判断节点是否真正 idle 并安全终止。一个 replica 被删除不保证某个 Pod 立刻空闲，其他 Task/Actor/对象引用仍可能保留节点。
- **两层开关和边界独立。** Serve deployment 开启 autoscaling 不表示 RayCluster 自动伸缩已启用；反之，RayCluster 扩 Pod 不保证 Serve replica 数会变化。各层 min/max、资源形状、启动时间和配额共同决定上限；不能把 RayService 当 HPA 自动复制对象。
- **反馈有延迟，容易出现“副本目标已增加但吞吐没增加”。** 指标采集 → actor 资源申请 → Pod 调度 → Node 加入 → 环境/模型初始化 → replica Ready 各有时间成本。应联合观察 Serve deployment 状态、Ray pending demand、Pod events 与 Node 供给，而非只调高 maxReplicas。
- **跨集群升级还多一层容量协调。** 增量升级通过 Serve `target_capacity` 调节 active/pending 的容量上下界，各集群有自己的 Ray Autoscaler；Gateway 再迁移流量。它不是一个天然合并两集群请求队列的全局 Serve autoscaler。

```text
请求队列/ongoing requests
  → Serve autoscaler：期望 replica Actors
  → Ray Autoscaler：所需 Ray worker 容量
  → KubeRay：Worker Pods
  → Kubernetes scheduler / Cluster Autoscaler：承载 Pods 的 Nodes
```

### 区分度追问

“Serve 的期望副本已从 2 变 10，实际一直 2 个，按什么顺序排查？”应先看 Actor/PG 是否可满足，再看 Ray 扩容、Pod Pending、GPU 节点供给和模型启动，而不是直接给 RayService 配 CPU HPA。

### 来源与实现入口

[Serve Controller][ray-serve-ctl]、[AutoscalingState][ray-serve-state]、[Serve autoscaling policy][ray-serve-policy]；[Ray autoscaler 分层说明][ray-autoscale-k8s]、[RayService 容量协调][kr-service-ctl]。

---

<a id="q17"></a>
## 17. 如何区分 Ray 资源不可满足、Pod Pending、未注册与内存不足？

**预估流行度：⭐⭐⭐⭐（高频）**

### 标准答案要点

- **从现象所在层开始，不先重启整个集群。** Kubernetes Pod Pending 是 Node 放置/容器启动问题，Ray Task/Actor Pending 是 Ray 调度/依赖/worker 等问题，Serve 不 Ready 又是上层应用状态；三者可相关，但不等价。
- **先判断逻辑资源可行性，再判断当前可用性。** 用 `ray status`/Dashboard 看节点总资源、pending demand 和 PG；比对单 Task/Actor/bundle 的向量与任一 Worker Group 的容量。超过所有单节点形状的请求不会因增加小节点自动满足；看 PG 硬策略、现有 Actor 生命周期资源与 maxReplicas。
- **Pod Pending 查 Kubernetes 调度事实。** 检查 Pod events、requests/limits、GPU device plugin、Node 标签/污点/亲和性、PVC、配额以及可扩节点组；确认 Cluster Autoscaler 是否认为扩容可解决。扩大 Ray 的 maxReplicas 不能修复不存在的 GPU 节点类型或不可挂载卷。
- **Pod Running 但 Ray 不见节点，查加入路径。** 核对 Ray 启动命令、Head Service DNS/GCS 端口、版本一致性、Pod IP 双向可达、进程日志与注册/重连状态。Dashboard HTTP 可达不能证明 worker RPC/对象端口可达；不要误把地址配置成 Dashboard 或 Ray Client 端口。
- **对象/内存问题分预算。** 看 Python heap、Plasma 使用和 pinning、`/dev/shm`、spill 磁盘容量/IOPS、内存监控与容器 OOMKilled。对象拉取或 spill IO 等待可能看起来像任务未运行；保留大量 ObjectRef、零拷贝数组和无界并发会阻止释放。
- **Serve/升级问题再向上定位。** 查应用/deployment 状态、ready EndpointSlice、active/pending 名称、HTTPRoute 权重、Gateway controller 与 target capacity 是否对齐。非零端点不等于足够吞吐，Head Ready 不等于应用 Ready。
- **结合控制器 status、events 和日志交叉验证。** RayCluster 的 desired/available/ready、RayJob 两套状态、RayService conditions 都表达不同事实。用固定版本解释字段，先识别失败环节，再决定调资源、修网络、恢复存储还是重试应用。

| 现象 | 优先检查 | 常见误判 |
|---|---|---|
| Ray demand 无任何单节点可满足 | 资源形状、GPU、PG 策略 | “再加几个小 Pod 即可” |
| Worker Pod Pending | Pod events、Node/PVC/配额、CA | “Ray 调度器没扩容” |
| Pod Running、Ray 节点缺失 | Raylet/GCS 注册与网络 | “Dashboard 能打开就没问题” |
| Object store 压力/拉取积压 | 引用、共享内存、spill IO | “全部是 Python heap 不够” |
| pending 集群不接流量 | Serve Ready、HTTPRoute、容量 | “Pod Ready 就该切流” |

### 区分度追问

“有空闲 CPU，任务仍 Pending，至少列出三种非 CPU 利用率原因。”应能举出 GPU/自定义资源、PG 硬约束、依赖对象、runtime environment/worker、网络等并说明验证路径。

### 来源与实现入口

[固定 KubeRay troubleshooting][ray-debug]、[资源语义][ray-resources]、[自动伸缩指南][ray-autoscale-guide]、[对象存储/引用][ray-objects]；[RayCluster status][kr-cluster-api]、[RayService 协调][kr-service-ctl]。

---

<a id="q18"></a>
## 18. Incremental Upgrade 如何渐进迁移容量和流量？如何回滚？

**预估流行度：⭐⭐⭐（进阶但重要）**

### 标准答案要点

- **目标是降低普通蓝绿的完整双份容量需求。** 选择 `NewClusterWithIncrementalUpgrade` 后，active/pending 两个独立 RayCluster 仍存在，但新集群不必一开始达到 100% 原容量。它不是在同一个 GCS 下滚动替换节点，也不是跨集群迁移 Actor 内存。
- **能力与默认策略分开。** KubeRay 1.5 引入 alpha，1.7 升 beta、`RayServiceIncrementalUpgrade` gate 默认启用；仍需显式选择策略。Ray 2.57 固定指南中 alpha/回滚相关文字反映较早 Operator，基线成熟度与回滚以 KubeRay 1.7.2 为准。
- **Gateway API 是关键依赖。** 需 Gateway/HTTPRoute CRD、实际 Gateway Controller、GatewayClass，以及 `clusterUpgradeOptions.gatewayClassName` 等配置；安装 CRD 不等于已经有流量数据面。HTTPRoute backendRefs 指向两集群各自的 Serve Service，只有经过 Gateway 的入口才受跨集群权重控制。
- **容量先行，流量追随，再收缩旧容量。** Operator 向 Serve 提交顶层 `target_capacity`。总目标容量为 100 时先增加 pending；应用就绪后按 `intervalSeconds`/`stepSizePercent` 调整流量，pending 权重不超过其目标容量；容量与流量未对齐时暂停下一轮容量调整，对齐后再降低 active，循环至新集群容量和流量 100、旧集群归零。
- **Surge 与实际资源粒度不能混同。** `maxSurgePercent` 基线默认 100，`stepSizePercent` 不应大于它；小 surge 仍需容纳新 Head、Serve 控制/代理与至少能启动的 replica/PG。目标百分比经副本取整与 autoscaling 上下界转成 Actor 数，不能当成精确 GPU 利用率、实时请求比例或任意小资源预算都可行的证明。
- **支持范围是受管声明式 Serve 路径。** `serveConfigV2` 多应用配置、固定/自动 replica 都有容量处理路径；Ray 内部根据容量与应用名集合推导方向，应用名一致不等于代码/图/模型语义兼容。HTTPRoute 是集群级权重，不是按每个应用独立灰度，也不能据此承诺绕过 Gateway 的直接调用或 GRPCRoute 具有同一能力。
- **回滚是升级中的状态机，不是自动质量判断。** 在旧 active 仍存在的增量升级期间，将目标模板改回旧版本，控制器可恢复旧容量、分步迁回流量并清理 pending。第三份新模板会先安全回旧集群再准备下一次升级；不是看到 5xx 就自动回滚。新集群已提升、旧集群进入清理后，重新应用旧模板可能是另一次升级，不能称为同一次 in-progress rollback。
- **业务验收与持久化仍需独立设计。** 故障、新应用名、长连接/流式请求、模型冷启动、低容量与 Gateway 行为要实测；两集群不共享 Actor/对象/GCS 内存。默认 managed RocksDB PVC 也不跨集群升级继承，不能让双 Head 并发写同一目录来“解决状态迁移”。

```text
增加 pending target_capacity → pending 应用 Ready
  → HTTPRoute 逐步增加 pending weight（不超过其容量）
  → 容量/流量对齐 → 减少 active 容量
  → 重复 → pending 100% / active 0% → 提升与延迟清理
```

**示例陷阱：** Ray 2.57 的增量指南某示例同时设置整数 `num_replicas` 和非空 `autoscaling_config`，不能照抄。该基线 Serve schema 明确不允许这种组合；使用自动副本时应采用 `num_replicas: "auto"` 或符合 schema 的省略方式。

### 区分度追问

“新集群只有 20% 目标容量，能否把 Gateway 权重直接调到 80%？为什么回滚不能只把权重改回去？”应解释容量/健康门槛、旧容量恢复与异步资源供给。

### 来源与实现入口

[KubeRay 1.7 发布][kr-release-170]、[Gate][kr-features]、[升级 API][kr-service-api]；`calculateTrafficRoutedPercent`、`reconcileRollbackState`、`shouldCompleteIncrementalRollback` [源码][kr-service-ctl]、[Service 构造][kr-service-build]；[固定增量指南（注意旧成熟度/示例）][ray-incr-guide]、[Serve Controller][ray-serve-ctl]、[Serve schema][ray-serve-schema]。

---

<a id="q19"></a>
## 19. 配置更新、Pod 重启与 Recreate 升级为什么不是同一件事？

**预估流行度：⭐⭐⭐（进阶但重要）**

### 标准答案要点

- **API Server 接受新 spec，不等于已存在 Pod 全部替换。** Operator 要按字段和策略决定修改何种资源；replicas 改动属于伸缩，Pod 模板变化涉及不可变字段与重建，Serve 配置变化还可由 Ray 内部处理。不能说“改镜像字段就天然无损滚动升级”。
- **Recreate 是显式集群 Pod 重建策略。** KubeRay 1.6 引入 `upgradeStrategy`，本基线支持 None/Recreate；省略策略不意味着默认执行 Recreate。控制器比较有效模板 hash，触发后先删除所有 Ray Pods、清理 scale expectation，再由后续协调创建；不是逐节点维持应用容量的 rolling update。
- **Hash 不包含所有 spec 字段。** worker replicas/min/max、workersToDelete 等伸缩信息被排除，相关 helper 还排除部分调度/策略字段；任意 spec 修改不必触发全量重建。反之，不触发重建也不证明字段已立即传播到运行中的 Pod，应核对具体更新路径。
- **Pod/container restart 与 Ray 恢复另行判断。** restartPolicy、健康探针、Pod 替换决定进程是否重启；GCS FT、Actor restart、Task retry 和业务 checkpoint 决定旧状态能否恢复。Recreate 会同时影响 Head/Worker，不能用 GCS 元数据持久化推导运行中计算无损。
- **Serve 原地更新也有不同粒度。** `user_config` 可交给 replica `reconfigure()`，部分轻量配置不重建 Actor；`ray_actor_options`/PG 变化可能重启 deployment replicas，`import_path`/`runtime_env` 变化可能重启应用 deployments。Operator 不换 RayCluster，仍不等于 Serve 完全无 actor 重启。
- **版本升级应分组件与恢复验证。** Operator/CRD、Ray 镜像、应用代码和 Kubernetes 插件不是同一个升级动作；Ray容器保持版本一致，存储后端/旧卷和应用 checkpoint 的兼容性需单独验证。需要在线容量切换时优先考虑 RayService 的受管升级，而不是给 RayCluster 的 Recreate 加上“零停机”标签。

### 区分度追问

“只调 Worker Group replicas 为什么不应触发全量重建？Recreate 开启且 GCS 有 PVC，是否就能保证正在运行的 Task 不重执行？”应分别解释 hash 与业务恢复语义。

### 来源与实现入口

[1.6 发布说明][kr-release-160]、[RayCluster upgradeStrategy API][kr-cluster-api]；`shouldRecreatePodsForUpgrade` [源码][kr-cluster-ctl]、[hash 工具函数][kr-util]、[Serve 原地更新][ray-serve-updates]、[Task/Actor 恢复][ray-task-ft]。

---

<a id="q20"></a>
## 20. RayCronJob 如何定时创建 RayJob？防重与清理边界是什么？

**预估流行度：⭐⭐⭐（较新 CRD，版本辨析重要）**

### 标准答案要点

- **Cron 控制器只负责产生 RayJob。** 本基线 `RayCronJobSpec` 顶层包含 `jobTemplate`、`schedule`、`timeZone`、`suspend`；按模板创建子 RayJob，子作业再创建/复用 RayCluster、提交应用和清理。它不是直接维护一个按时开关的长期 RayCluster。
- **调度靠时间状态与 requeue，而不是在控制器进程里永久注册一个业务线程。** 控制器依据 creationTimestamp 或 lastScheduleTime 计算 `schedule.Next`；未来 tick 返回对应 RequeueAfter，到期 tick 创建 RayJob并推进 lastScheduleTime。控制器重启/观察延迟时需从持久状态重新计算，不应凭 CRD 名称假设不存在迟到或补调度。
- **1.7 的确定命名提供创建幂等。** 子 RayJob 名称由计划时间生成，重复创建返回 AlreadyExists 也视为该 tick 已调度，再推进状态。它降低控制器重试重复创建的风险，不保证用户应用 exactly-once；提交器重试、业务重执行及外部写入仍需幂等。
- **时区与暂停有明确边界。** `timeZone` 未指定时使用 Operator 本地时区，应显式设置避免环境差异；暂停阻止产生新 RayJob，不停止已经创建的子作业。不能将 suspend 等同于递归取消所有正在运行的任务。
- **不能照搬 Kubernetes CronJob 的策略字段。** v1.7.2 没有顶层 `concurrencyPolicy`、`startingDeadlineSeconds`、`successfulJobsHistoryLimit`、`failedJobsHistoryLimit`。不要编造 Forbid/Replace 或 3/1 历史默认；需防重叠时使用应用锁/外部协调，需控制迟到行为时明确设计，不把不存在的字段写入 YAML。
- **历史清理由子 RayJob 与所有权方案负责。** 子 RayJob owner 指向 RayCronJob，但控制器没有照搬成功/失败历史列表自动裁剪；可显式配置 RayJob deletion rules/DeleteSelf 等，删除整个 Cron CR 时还要理解 GC 与 finalizer。完成作业不自动等于删除其所有日志和历史。
- **版本与启用条件单列。** KubeRay 1.6 引入 alpha，1.7.2 的 `RayCronJob` gate 仍 alpha、默认关闭；要确认 CRD 已安装且 Operator 已启用该控制器。1.7 加入 timeZone 与确定命名防重，不意味着升级为 GA 或具备 Kubernetes CronJob 全部能力。

### 区分度追问

“上次周期作业运行超过一个周期，下一次到期如何避免重叠？在 1.7.2 能否直接写 `concurrencyPolicy: Forbid`？”应指出该字段不存在，并提出明确的应用/外部协调与清理方案。

### 来源与实现入口

[RayCronJob API][kr-cron-api]、[CRD schema][kr-cron-crd]；`getRayJobName`、`constructRayJob`、schedule/AlreadyExists 分支 [源码][kr-cron-ctl]；[Feature gates][kr-features]、[1.7 发布说明][kr-release-170]、[RayJob 清理][kr-job-ctl]。

---

## 面试收尾：六组不要混淆的边界

1. **Pod Running/Ready ≠ Raylet 已注册 ≠ Serve 应用 Ready ≠ 业务 SLO 达标。**
2. **Kubernetes requests/limits ≠ Ray 逻辑资源 ≠ 函数实际 CPU/GPU 用量。**
3. **Ray Autoscaler 扩 Worker Pods ≠ Cluster Autoscaler 扩 Nodes ≠ Serve 扩 replica Actors。**
4. **GCS 元数据恢复 ≠ 对象 owner 恢复 ≠ Actor 内存 checkpoint ≠ Task 进度恢复。**
5. **PG 原子资源预留 ≠ Pod gang scheduling ≠ 应用事务/同步启动。**
6. **蓝绿/增量升级设计 ≠ 任意连接无损迁移 ≠ 自动业务回滚 ≠ exactly-once。**

## 核对与验证范围

- 资料研究覆盖 Ray Core 调度/对象/故障、KubeRay 调谐/作业/Cron、GCS 与伸缩、RayService 升级四个方向；关键版本边界对照固定 tag 源码、官方发布说明与正文。
- 静态验收通过：20 题连续编号，星级按 8 道五星/9 道四星/3 道三星降序排列，20 个目录锚点，答案/追问/来源齐全，52 个引用定义无缺失、重复或未使用，代码围栏与行尾空白检查通过。
- 两个 Python 片段通过 `python3` 的 AST 语法检查；一个 YAML 片段通过 Ruby `Psych.safe_load` 解析。**这些不是 Ray API 行为、Kubernetes CRD schema 或 GPU 集成测试**，没有安装依赖来运行示例。
- 52 个引用目标在检查时均通过 HTTP HEAD 可达性检查；这只证明目标能响应，**不替代正文、片段、版本和行为验证**。源码入口中的具体符号是核对定位辅助，不声称已逐行审核整套 Ray/KubeRay 实现。
- **未运行真实 Ray/Kubernetes、GPU、RayJob/RayService/RayCronJob、GCS 崩溃恢复、Gateway 权重切换或 autoscaler 实验。** 尤其没有验证任意 CNI/Gateway 的长连接排空、模型冷启动、恢复 RPO/RTO、备份一致性或跨版本持久数据兼容。
- 实际上线需按选定 Kubernetes/CNI/Gateway/存储/设备插件组合补充：连通性、不可满足资源、Head/Worker 故障、对象 owner 故障、低容量升级、升级中回滚、长流式请求、周期作业重叠和清理策略验收。

## 参考资料与固定源码入口

以下定义供正文引用；Operator 实现固定 `v1.7.2`，Ray 实现及版本文档固定 `ray-2.57.0` / `releases-2.57.0`。名称含“滚动补充”的入口仅用于相应明确标注的结论。

[kr-release-172]: https://github.com/kuberay-project/kuberay/releases/tag/v1.7.2
[kr-release-170]: https://github.com/kuberay-project/kuberay/releases/tag/v1.7.0
[kr-release-160]: https://github.com/kuberay-project/kuberay/releases/tag/v1.6.0
[ray-release-257]: https://github.com/ray-project/ray/releases/tag/ray-2.57.0
[kr-features]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/pkg/features/features.go
[kr-cluster-api]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/apis/ray/v1/raycluster_types.go
[kr-job-api]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/apis/ray/v1/rayjob_types.go
[kr-service-api]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/apis/ray/v1/rayservice_types.go
[kr-cron-api]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/apis/ray/v1/raycronjob_types.go
[kr-cluster-ctl]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/controllers/ray/raycluster_controller.go
[kr-job-ctl]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/controllers/ray/rayjob_controller.go
[kr-service-ctl]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/controllers/ray/rayservice_controller.go
[kr-cron-ctl]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/controllers/ray/raycronjob_controller.go
[kr-pod]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/controllers/ray/common/pod.go
[kr-service-build]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/controllers/ray/common/service.go
[kr-util]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/controllers/ray/utils/util.go
[kr-job-crd]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/config/crd/bases/ray.io_rayjobs.yaml
[kr-cron-crd]: https://raw.githubusercontent.com/kuberay-project/kuberay/v1.7.2/ray-operator/config/crd/bases/ray.io_raycronjobs.yaml
[ray-cluster-concepts]: https://docs.ray.io/en/releases-2.57.0/cluster/key-concepts.html
[ray-task-submit]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/src/ray/core_worker/task_submission/normal_task_submitter.cc
[ray-actor-sched]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/src/ray/gcs/actor/gcs_actor_scheduler.cc
[ray-obj-dir]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/src/ray/object_manager/ownership_object_directory.cc
[ray-resources]: https://docs.ray.io/en/releases-2.57.0/ray-core/scheduling/resources.html
[ray-sched]: https://docs.ray.io/en/releases-2.57.0/ray-core/scheduling/index.html
[ray-pg]: https://docs.ray.io/en/releases-2.57.0/ray-core/scheduling/placement-group.html
[ray-serialize]: https://docs.ray.io/en/releases-2.57.0/ray-core/objects/serialization.html
[ray-objects]: https://docs.ray.io/en/releases-2.57.0/ray-core/objects.html
[ray-spill]: https://docs.ray.io/en/releases-2.57.0/ray-core/objects/object-spilling.html
[ray-object-ft]: https://docs.ray.io/en/releases-2.57.0/ray-core/fault_tolerance/objects.html
[ray-task-ft]: https://docs.ray.io/en/releases-2.57.0/ray-core/fault_tolerance/tasks.html
[ray-actor-ft]: https://docs.ray.io/en/releases-2.57.0/ray-core/fault_tolerance/actors.html
[ray-ports]: https://docs.ray.io/en/releases-2.57.0/ray-core/configure.html
[ray-gcs-ft]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/doc/source/ray-core/fault_tolerance/gcs.rst
[ray-gcs-impl]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/src/ray/gcs/gcs_server.cc
[ray-gcs-live]: https://docs.ray.io/en/latest/ray-core/fault_tolerance/gcs.html
[kr-rocks-ft-live]: https://docs.ray.io/en/latest/kuberay/user-guides/gcs-rocksdb-ft.html
[ray-autoscale-guide]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/doc/source/cluster/kubernetes/user-guides/configuring-autoscaling.md
[ray-autoscale-k8s]: https://docs.ray.io/en/releases-2.57.0/cluster/kubernetes/user-guides/k8s-autoscaler.html
[ray-auto-v2-design]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/doc/source/ray-core/internals/autoscaler-v2.rst
[ray-auto-config]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/python/ray/autoscaler/_private/kuberay/autoscaling_config.py
[ray-auto-sched]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/python/ray/autoscaler/v2/scheduler.py
[ray-auto-provider]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/python/ray/autoscaler/v2/instance_manager/cloud_providers/kuberay/cloud_provider.py
[ray-auto-v1]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/python/ray/autoscaler/_private/autoscaler.py
[ray-service-guide]: https://docs.ray.io/en/releases-2.57.0/cluster/kubernetes/user-guides/rayservice.html
[ray-incr-guide]: https://docs.ray.io/en/releases-2.57.0/cluster/kubernetes/user-guides/rayservice-incremental-upgrade.html
[ray-serve-updates]: https://docs.ray.io/en/releases-2.57.0/serve/advanced-guides/inplace-updates.html
[ray-serve-ctl]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/python/ray/serve/_private/controller.py
[ray-serve-state]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/python/ray/serve/_private/autoscaling_state.py
[ray-serve-schema]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/python/ray/serve/schema.py
[ray-serve-policy]: https://raw.githubusercontent.com/ray-project/ray/ray-2.57.0/python/ray/serve/autoscaling_policy.py
[ray-job-guide]: https://docs.ray.io/en/releases-2.57.0/cluster/kubernetes/getting-started/rayjob-quick-start.html
[ray-debug]: https://docs.ray.io/en/releases-2.57.0/cluster/kubernetes/troubleshooting/troubleshooting.html

