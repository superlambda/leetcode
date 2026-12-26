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

# Apache Airflow 基础与底层原理面试题（20 题）

> 面向数据工程、数据平台与工作流编排岗位，不绑定具体业务项目。重点回答“系统如何做出调度决策、状态如何落盘、任务如何真正运行、失败后为什么仍需要幂等”，而不只背诵名词。

## 阅读约定

- **排序口径**：按常见数据工程技术面试中的预估出现频率降序排列。同星级内也按通常的考查顺序排列；这是经验判断，不是有样本支撑的流行度统计。
- **版本口径**：主体使用 **Airflow 2.10.5** 的官方文档和对应 Git tag 源码核对；它是便于复核的实现快照，**不是对当前最新稳定版或生产选型版本的声明**。Provider 独立发版，执行器和 XCom 扩展另标核对版本。
- **3.x 口径**：迁移差异以 **3.0.0 迁移文档、3.1.0 Deadline Alerts 文档及 Task SDK 1.1.5 文档**为依据。不将 2.x 的导入路径、数据库字段、默认值和运行架构无条件套用于所有 3.x 版本。
- **回答方式**：先用一句话给结论，再按“定义／状态模型 → 调度或执行链路 → 故障与资源边界”展开。表格是答案的一部分，不要求把所有参数默认值背下来。
- **任务语义**：除非另行说明，讨论普通任务；动态映射、Setup/Teardown 等机制可能对依赖计算和状态归约增加专门规则。

### 先记住这些版本边界

| 主题 | 本文 2.10.5 主体口径 | 需要区分的变化 |
|---|---|---|
| DAG 解析 | 可由 Scheduler 管理解析进程，也可独立部署 DAG processor | 3.0 要独立启动 `airflow dag-processor` |
| 任务访问状态 | 典型 2.x 架构中的任务运行时会访问 Metadata Database | 3.x 通过 Task SDK／Task Execution API 解耦，不能继续假定任务代码可直接查询内部 ORM |
| 日期语义 | `execution_date` 是历史名称；自 2.2 起通常称 `logical_date` | 3.0 移除了任务上下文中的旧 `execution_date` 等键；不要机械照搬旧模板 |
| Cron 默认行为 | 默认配置下，Cron 字符串通常使用数据区间式 Timetable | 3.0 的 `create_cron_data_intervals` 默认改为 `False`；必须确认实际 Timetable |
| 自动追赶 | 2.10.5 的 `catchup_by_default` 默认为 `True`，DAG 可覆盖 | 3.0 将其默认值改为 `False`；部署配置也可以覆盖版本默认值 |
| SequentialExecutor | 可以用于解释单机串行执行机制 | 3.0 已移除；不要把它列为 3.x 可选执行器 |
| Smart Sensor | 早期历史方案，不属于 2.10.5 的现行能力 | 已在 2.4 移除；新方案讨论 Deferrable Operator／Triggerer |
| SLA | 旧 `sla`、`sla_miss_callback` 机制 | 3.0 移除旧 SLA；3.1 引入实验性 Deadline Alerts，不能原样等同替换 |

## 题目索引

| 编号 | 预估流行度 | 题目 |
|---|---|---|
| 01 | ⭐⭐⭐⭐⭐ | [Airflow 解决什么问题？核心架构是什么？与 Cron 有何本质区别？](#q01) |
| 02 | ⭐⭐⭐⭐⭐ | [DAG、Task、DagRun、TaskInstance 有什么区别和对应关系？](#q02) |
| 03 | ⭐⭐⭐⭐⭐ | [Scheduler 如何从 DAG 文件解析走到任务派发？心跳起什么作用？](#q03) |
| 04 | ⭐⭐⭐⭐⭐ | [execution_date、logical_date、data_interval、start_date 分别代表什么？](#q04) |
| 05 | ⭐⭐⭐⭐⭐ | [Sequential、Local、Celery、Kubernetes Executor 底层如何执行任务？](#q05) |
| 06 | ⭐⭐⭐⭐⭐ | [catchup、backfill、手工触发和 clear 重跑有什么区别？](#q06) |
| 07 | ⭐⭐⭐⭐⭐ | [XCom 如何存储和序列化？为什么不适合传递大数据？](#q07) |
| 08 | ⭐⭐⭐⭐⭐ | [为什么任务必须强调幂等？重试为什么不等于 Exactly Once？](#q08) |
| 09 | ⭐⭐⭐⭐⭐ | [Sensor 的 poke、reschedule、Deferrable 模式有什么底层区别？](#q09) |
| 10 | ⭐⭐⭐⭐⭐ | [Scheduler 如何判定依赖满足？Trigger Rule 如何计算？](#q10) |
| 11 | ⭐⭐⭐⭐ | [Branching 如何跳过分支？为什么汇合任务可能被意外跳过？](#q11) |
| 12 | ⭐⭐⭐⭐ | [parallelism、DAG/Task 并发限制、pool、queue 如何共同生效？](#q12) |
| 13 | ⭐⭐⭐⭐ | [Metadata Database 保存什么？为什么容易成为系统瓶颈？](#q13) |
| 14 | ⭐⭐⭐⭐ | [多 Scheduler 如何实现高可用并避免重复调度？](#q14) |
| 15 | ⭐⭐⭐⭐ | [Operator、Sensor、Hook、TaskFlow 分别负责什么？](#q15) |
| 16 | ⭐⭐⭐⭐ | [如何监控任务？SLA、timeout、失败回调分别解决什么问题？](#q16) |
| 17 | ⭐⭐⭐ | [如何实现跨 DAG 依赖？ExternalTaskSensor 与 Dataset/Asset 调度如何取舍？](#q17) |
| 18 | ⭐⭐⭐ | [动态生成 DAG、Dynamic Task Mapping、TaskGroup 有什么区别？](#q18) |
| 19 | ⭐⭐⭐ | [为什么 DAG 解析慢会拖垮调度？如何定位调度延迟和数据库压力？](#q19) |
| 20 | ⭐⭐⭐ | [Airflow 与 Argo Workflows、Prefect 的架构和适用边界有什么区别？](#q20) |

---

<a id="q01"></a>
## 01. Airflow 解决什么问题？核心架构是什么？与 Cron 有何本质区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Airflow 是有状态的工作流编排器，不是数据计算引擎。** 它负责确定何时创建工作流运行、哪些任务满足依赖、由什么资源执行、失败如何恢复。SQL、Spark、容器或 Python 代码才承担具体计算；把任务交给外部系统不代表 Airflow 本身处理了数据流。
- **DAG 是代码描述的依赖图，调度对象却是具体运行实例。** 同一个 DAG 可以同时有多个历史日期的 DagRun，每个 DagRun 中又有自己的 TaskInstance。Scheduler 不能只问“任务 B 是否依赖 A”，还必须问“哪一次运行中的 A 处于什么状态”。
- **控制面与执行面分离。** DAG processor 导入 Python 文件、收集并序列化 DAG；Scheduler 根据图和状态选择可执行实例；Executor 把调度决定翻译为进程、Celery 消息或 Kubernetes Pod；任务运行时真正调用 Operator 的执行逻辑。
- **Metadata Database 是状态中心。** DAG 元信息、DagRun、TaskInstance、重试状态、Pool 和默认 XCom 等保存在关系型数据库中。Webserver 展示和操作这些状态，而不是靠“某个 Worker 还记得上次执行结果”维持工作流。
- **Cron 主要回答“某个时间启动什么命令”，Airflow 还管理依赖和恢复。** 通过 Cron 加脚本也能实现锁、重试和补数，但这些需要自行搭建；Airflow 把实例化、状态机、依赖检查、历史追踪和资源配额纳入统一模型。不是说 Cron 绝对做不到复杂编排，而是维护责任不同。
- **调度成功不等于业务操作只发生一次。** 数据库状态、消息投递、子进程执行和外部系统提交不是一笔统一事务。Airflow 提供故障恢复能力，但业务副作用仍需要幂等、事务或去重机制。
- **它适合有明确运行边界的工作流。** 周期批处理、事件触发的有界处理、外部作业编排都是典型场景。Dataset/Asset 事件触发也不使 Airflow 变成逐条记录处理的 Kafka Streams／Flink 引擎。
- **3.x 要修正架构图。** API server 不只是旧 Webserver 换个名字；Task Execution API 承担运行时交互，任务通过 Task SDK 获取资源和更新状态。不能继续把“所有 Worker 中的任务代码都直接读写 Airflow 内部表”当成跨版本架构不变量。

**2.x 典型控制链路示意**：

```text
DAG Python 文件
    │ 导入、收集 DAG、序列化
    ▼
DAG processor ───────────────► Metadata Database ◄────► Webserver
                                      ▲
                                      │ 读取图与状态、推进实例状态
                                  Scheduler
                                      │
                              Executor（执行适配层）
                      ┌───────────────┼─────────────────┐
                      ▼               ▼                 ▼
                  本机进程       Celery Broker     Kubernetes API
                                      │                 │
                                      ▼                 ▼
                                 Celery Worker       Task Pod
```

**追问方向**：如果 Worker 执行完 SQL 并提交后，来不及回写成功状态就宕机，Airflow 能否判断 SQL 一定没有提交？为什么？

**官方资料**：[Executor 总览][ref-executors]、[Task SDK 架构边界][ref-sdk]。

---

<a id="q02"></a>
## 02. DAG、Task、DagRun、TaskInstance 有什么区别和对应关系？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **DAG 是工作流定义，不是一次执行。** 它包含任务节点、依赖边、调度规则及其他参数。`dag_id` 标识工作流；`dag` 表保存的是其持久化元信息，不是把一个活的 Python DAG 对象放进数据库。
- **Task 是 DAG 中的节点。** 在普通 Operator 写法中，实例化一个 Operator 通常就创建了一个 Task；“Operator 是实现类型，Task 是图中的具体节点”比把它们说成完全无关的对象更准确。Task 的 `task_id` 在所属 DAG 内唯一。
- **DagRun 是一次工作流运行。** 自动调度、手工触发、补数和数据事件都可能产生 DagRun；同一个 DAG 的不同运行可以同时存在。运行身份应结合 `dag_id` 与 `run_id`，不能仅凭 UI 上显示的日期判断。
- **TaskInstance 是 Task 在某次 DagRun 中的实例。** 2.10.5 中其复合主键为 `(dag_id, task_id, run_id, map_index)`。普通非映射任务的 `map_index=-1`；动态映射会让同一 Task、同一 DagRun 对应多个 TaskInstance。
- **一次重试通常不是新建一个 DagRun。** 同一 TaskInstance 会经历执行尝试和重试计数变化；`try_number` 不是上述复合主键的一部分。clear 也主要是重置实例状态和相关尝试信息，使其重新进入调度，而不是修改工作流定义。
- **TaskInstance 有持久化状态机。** 常见主路径是 `None → scheduled → queued → running → success`；失败可能进入 `up_for_retry` 或 `failed`，依赖失败可能变成 `upstream_failed`，未执行的分支可能变成 `skipped`。`queued` 只说明已进入执行分发阶段，不说明 Worker 已开始执行。
- **DagRun 状态不是所有 Task 状态的简单逻辑与。** 普通 DAG 主要根据叶子任务的终态归约：叶子全为 `success/skipped` 可判成功，叶子出现 `failed/upstream_failed` 可判失败。若最后一个 `all_done` 清理任务成功，可能掩盖中间失败，见第 11 题。
- **定义和运行必须分开理解。** 修改 DAG 文件不等于清除历史执行结果；老版本中已创建实例如何反映定义变化也受版本与任务变更影响。需要可复现运行时，应管理 DAG 代码、依赖包、输入快照和参数版本，而不是只保留一行 DagRun。

```text
一个 DAG 定义
 ├─ DagRun R1
 │   ├─ Task A 的 TaskInstance
 │   └─ Task B 的 TaskInstance
 └─ DagRun R2
     ├─ Task A 的 TaskInstance
     └─ Task B 的 TaskInstance

若 Task B 被映射展开，R2 中可有 B[0]、B[1]、B[2] 等多个实例。
```

**追问方向**：一个 DAG 有 3 个 Task，某个 Task 被映射成 10 个实例。如果同时存在两个这样的 DagRun，TaskInstance 数量为什么不一定是 `3 × 2`？

**官方资料**：[DAG Runs][ref-dagrun-doc]、[TaskInstance 源码][ref-ti-source]、[DagRun 源码][ref-dagrun-source]。

---

<a id="q03"></a>
## 03. Scheduler 如何从 DAG 文件解析走到任务派发？心跳起什么作用？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **先发现文件，再解析定义。** 2.10.5 的 DAG 文件处理管理器维护待解析队列，在子进程中导入文件、收集 DAG、校验依赖并产生解析结果。导入会执行顶层 Python 代码，因此顶层查询数据库、请求网络或执行大量计算会反复拖慢解析。
- **“解析”和“调度”是分离的工作。** DAG processor 将图及可序列化字段写入 `serialized_dag`，更新 DAG 元信息；Scheduler 使用序列化表示和运行状态做调度决定。它不是每决定运行一个 Task 就重新执行一遍整个 DAG 文件。
- **发现频率、解析频率和序列化落盘频率不同。** 2.10.5 中 `[scheduler] dag_dir_list_interval` 控制文件列表刷新，`min_file_process_interval` 控制重复解析的最小间隔，`parsing_processes` 控制解析并行度；`[core] min_serialized_dag_update_interval` 又限制序列化更新频率。实际可见延迟还受队列积压、文件修改检测和解析耗时影响，不是一个固定轮询常数。
- **DagRun 由 Timetable 给出候选时序。** Scheduler 根据下一次数据区间、`run_after`、catchup、暂停状态和活动运行限制，判断是否应创建新的 DagRun。典型数据区间式日调度在区间结束后才具备触发条件，不能把 logical date 当作真实启动时间。
- **随后推进 DagRun 中的 TaskInstance。** 调度器检查上游终态、Trigger Rule、重试等待、跨运行依赖等条件，选出可调度实例；再结合 Pool、DAG/Task 并发和 Executor 容量，推进到执行队列。依赖满足与资源有空位是两类条件。
- **Executor 心跳负责执行侧协调。** Executor 维护本地待派发／运行集合，周期性提交任务并同步执行结果；Scheduler 消费其事件并与数据库状态核对。Executor 不替代调度器计算完整 DAG 的业务依赖。
- **Scheduler heartbeat 是存活与故障检测信号，不是精确触发时钟。** Scheduler 周期性更新 `job` 记录的心跳，健康检查和其他调度器据此识别失活进程。2.10.5 的 `scheduler_heartbeat_sec` 默认是 5 秒，但调度主循环、空闲休眠、DAG 解析、Executor 同步和任务进程心跳各有节奏，不能推导出“所有任务只能每 5 秒调度一次”。
- **故障恢复需要状态对账。** 失活 Scheduler 遗留的排队任务可能被其他 Scheduler 与支持接管的 Executor 接管或重置；任务进程心跳超时可能被判为 zombie 并失败／重试。心跳不能证明外部副作用是否已提交，误判、网络分区和恢复重执行仍要求任务幂等。3.0 起 DAG processor 需独立启动，但解析到调度再到执行的职责划分仍然重要。

**追问方向**：新 DAG 文件在目录里已经存在，但 UI 长时间看不到。为什么只调小 `scheduler_heartbeat_sec` 往往没有效果？

**官方资料**：[Scheduler 文档][ref-scheduler]、[Scheduler 源码][ref-scheduler-source]、[解析管理器源码][ref-manager-source]、[配置参考][ref-config]。

---

<a id="q04"></a>
## 04. execution_date、logical_date、data_interval、start_date 分别代表什么？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **`execution_date` 是历史命名，通常不表示真实执行时间。** 自 2.2 起文档更倾向使用 `logical_date`：它标识该次运行对应的逻辑时间。在数据区间式调度中，通常是数据区间起点；其他 Timetable、手工运行或事件运行不能一概套用这一关系。
- **`data_interval_start/end` 表示本次应处理的数据窗口。** 对常见时间分区处理，应使用半开区间 `[start, end)`，既避免相邻运行重复覆盖边界，也避免依赖“减一秒”这种受精度影响的写法。它们比只精确到日的 `ds` 更适合定义输入边界。
- **`start_date` 是调度时间线的下界，不是立即启动指令。** 调度器还需按 Timetable 对齐合法区间并等待相应触发条件。它也不同于某个 TaskInstance 真正开始执行时记录的 `start_date` 字段；同名参数与运行记录字段要看上下文。
- **典型数据区间式调度要等窗口闭合。** 例如显式使用 `CronDataIntervalTimetable`，按 UTC 每日调度，区间 `[2026-01-01 00:00, 2026-01-02 00:00)` 对应的 logical date 为 1 月 1 日，最早在 1 月 2 日零点之后创建／调度。解析、资源或依赖延迟可以让实际启动更晚，但不会把输入窗口自动改成启动当天。
- **Timetable 决定语义，Cron 字符串本身不能解释一切。** `CronDataIntervalTimetable` 计算相邻 Cron 边界之间的数据窗口；`CronTriggerTimetable` 以触发时刻为中心，可另配静态 interval。Cron 和 `timedelta` 调度的对齐方式、时区及 DST 行为也不能假定相同。
- **手工触发不等于自动取得“今天完整一天”。** 手工运行的数据区间由对应 Timetable 的推断逻辑等决定；传入 logical date 也不意味着真实执行发生在该时刻。依赖数据窗口的任务应明确使用并验证上下文中的 interval 或显式参数。
- **固定、带时区的调度定义更可复现。** 不要用不断变化的 `datetime.now()` 充当 DAG 的起始边界。Airflow 内部通常按 UTC 存储时间，但 Cron 语义可以使用其他时区；夏令时、UI 显示时区和业务分区时区必须区分。
- **3.0 有两个直接相关的兼容边界。** 一是任务上下文不再提供旧 `execution_date` 等键，应迁移到支持的上下文接口；二是 `create_cron_data_intervals=False` 成为默认值，不能无条件把所有 3.x Cron 调度讲成“昨天的区间今天才执行”。若题目要求经典错位逻辑，先明确采用数据区间式 Timetable。

| 概念 | 上述 UTC 日区间示例 |
|---|---|
| DAG 调度起始边界 | `2026-01-01 00:00 UTC` |
| 本次 logical date | `2026-01-01 00:00 UTC` |
| 本次 data interval | `[2026-01-01 00:00, 2026-01-02 00:00)` |
| 最早可调度时间 | `2026-01-02 00:00 UTC` 之后 |
| 实际任务开始时间 | 例如 `2026-01-02 00:03 UTC`，不保证与触发边界相等 |

**追问方向**：同一历史区间的任务今天重跑，如果 SQL 使用 `CURRENT_DATE` 而不是数据区间参数，会破坏什么语义？

**官方资料**：[数据区间与逻辑日期][ref-dagrun-doc]、[区间式 Timetable 源码][ref-interval-source]、[3.0 Timetable 对比][ref-timetable3]、[3.0 迁移说明][ref-upgrade3]。

---

<a id="q05"></a>
## 05. Sequential、Local、Celery、Kubernetes Executor 底层如何执行任务？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Executor 是执行适配接口，不是 Operator。** Scheduler 决定某个 TaskInstance 可以执行后，把带实例身份的执行请求交给 Executor；Executor 维护排队和运行集合、消耗可用容量，并同步执行状态。普通单执行器配置中它运行于 Scheduler 进程内；2.10 也支持多执行器配置，不能把“一套部署永远只能有一种 Executor”当作定律。
- **SequentialExecutor 串行运行子进程。** 它按顺序启动任务执行命令并等待结束，一次只执行一个任务，适合解释最简模型或历史本地实验环境；不能横向增加 Worker 来提高其并行度。**3.0 已移除它**。
- **LocalExecutor 使用本机多进程和进程间队列。** Scheduler 所在机器上的本地执行进程领取命令，并启动相应任务执行过程，不需要 Redis/RabbitMQ。其扩展边界首先是单机 CPU、内存、进程数和 I/O，而不是远程 Worker 数量。
- **CeleryExecutor 把执行命令封装成 Celery 消息。** 请求通过 Broker 路由到指定 queue；常驻 Worker 的 consumer 从所订阅队列接收消息，再交给工作进程执行 Airflow 任务命令。Worker 不是去扫描 `task_instance` 表，自己挑一个 `scheduled` 任务抢跑。
- **“Celery 拉任务”不能机械理解为固定一种网络模型。** RabbitMQ 等 AMQP Broker 通常通过消费者订阅、投递与 prefetch 控制在途消息；Redis transport 则可使用阻塞取消息等实现。ack、prefetch、可见性超时及 Worker 崩溃重投递共同影响吞吐、公平性和重复执行风险；这不是原子 Exactly Once 通道。
- **Celery 的 Broker、Result Backend、Airflow Metadata DB 各司其职。** Broker 传递待执行命令，Result Backend 保存 Celery 命令执行状态，Metadata DB 保存工作流状态；三者可能共用部分基础设施，但不是同一逻辑角色。Celery Result Backend 也不是 XCom Backend。
- **KubernetesExecutor 通过 Kubernetes API 创建和观察任务 Pod。** 典型模式是一条 TaskInstance 对应一个任务 Pod，Pod 中运行 Airflow 任务运行时；Executor 观察 Pod 事件／状态并回传执行结果。它不依赖一组常驻 Celery Worker，但受镜像拉取、Pod 启动、集群配额和 API Server 吞吐限制。`KubernetesPodOperator` 是另一层概念：它是可在不同 Executor 上运行的 Operator。
- **执行后端不替代代码与资源治理。** 2.x 分布式执行要求 Worker/Pod 能获取一致的 DAG 代码、依赖、连接配置和日志存储；本机临时路径不一定能被下游机器访问。3.x 还要满足 Task Execution API 的可达性和认证要求，不能只检查 Broker 或 Kubernetes 集群是否正常。

| Executor | 分发路径 | 主要并行／扩展边界 | 典型代价 |
|---|---|---|---|
| Sequential | Scheduler → 单个子进程，顺序执行 | 单任务串行 | 低吞吐；3.0 已移除 |
| Local | Scheduler → 本机队列／多进程 | 单机资源、本地进程容量 | 大任务可能挤压调度所在主机 |
| Celery | Scheduler → Broker → Worker 进程池 | Worker 副本、并发、队列及 Broker/Backend | 常驻集群、投递与状态对账成本 |
| Kubernetes | Scheduler → Kubernetes API → Task Pod | 集群资源、Pod 配额、API 吞吐 | 冷启动、镜像和 Pod 生命周期成本 |

**追问方向**：Celery 场景中任务一直是 `queued`，但还有空闲 Worker。你会如何区分队列订阅错误、Broker 故障、prefetch 不均和任务运行时启动失败？

**官方资料**：[Executor 接口][ref-executors]、[BaseExecutor 源码][ref-executor-source]、[Celery Provider 3.10.0][ref-celery]、[Kubernetes Provider 10.1.0][ref-kubernetes]。

---

<a id="q06"></a>
## 06. catchup、backfill、手工触发和 clear 重跑有什么区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **catchup 是调度器对历史调度区间的自动追赶策略。** 启用后，Scheduler 按起始边界、Timetable、当前时间和已有运行，逐步为应有但缺失的区间创建自动调度 DagRun。它不意味着一次性无上限启动所有历史任务，还受活动运行数和任务资源限制。
- **`catchup=False` 不是禁止任何历史处理。** 对典型数据区间式调度，它通常只为最近应处理的完整区间创建自动运行，而不自动铺开全部历史欠账。手工触发、显式 backfill 和已存在运行的 clear 不因此被统一禁止。
- **catchup 不等于自动修复失败任务。** 一个区间已有失败的 DagRun，与“这个区间从未创建运行”是不同事实。不要指望打开 catchup 就自动把所有历史失败 TaskInstance 重新执行一遍。
- **backfill 是显式指定逻辑日期范围的历史运行管理。** 它用于可控地补建或重处理一段调度历史，应明确起止范围、已存在运行如何处理、并发和资源预算；不是执行一次“取今天日期”的手工任务就自动覆盖历史。
- **手工触发创建独立的运行实例。** 它可以携带参数，但数据区间如何推断仍要看 Timetable 和接口，不保证与自动调度或同一天的已有运行完全等价。补数逻辑不能只凭 `run_type=manual` 就推断需要读取哪个分区。
- **clear 主要让已有实例重新进入调度。** 常见做法是重置指定 TaskInstance 的状态，必要时将已结束的 DagRun 重新激活；可选择向上游／下游扩展范围。它不是删除目标系统已经产生的结果，也不自动撤销之前执行的外部副作用。
- **补数应使用确定性输入和受控提交。** 使用 interval、参数和输入快照定位数据；先试跑一个区间，再逐步扩大范围；给回补工作单独的 Pool 或预算，避免挤占正常周期任务。修改数据处理代码后还应记录代码／依赖版本，确认下游是否需要同步失效重算。
- **命令与默认值必须分版本。** 2.10.5 使用 `airflow dags backfill`；3.0 有 `airflow backfill create`，并显式提供 `none/failed/completed` 等重处理策略，不能照搬旧参数。3.0 backfill 自己的 `max_active_runs` 独立于 DAG 的同名限制，回补仍会共享 Pool 和执行资源，因此要分别预算。另外 3.0 将默认 catchup 改为 `False`，所以回答前先确认 DAG 参数与部署配置。

```bash
# Airflow 2.10.5：示例范围按该 DAG 的逻辑调度日期解释。
airflow dags backfill example_dag \
  --start-date 2026-01-01 \
  --end-date 2026-01-03

# Airflow 3.0.0：使用新版 backfill 命令与明确的重处理策略。
airflow backfill create \
  --dag-id example_dag \
  --start-date 2026-01-01 \
  --end-date 2026-01-03 \
  --reprocessing-behavior failed \
  --max-active-runs 2
```

**追问方向**：某天的上游任务成功、下游任务失败。只 clear 下游和重新 backfill 整个日期，分别可能对已提交结果造成什么影响？

**官方资料**：[catchup、backfill 与重跑][ref-dagrun-doc]、[clear 实现][ref-ti-source]、[3.0 Backfill][ref-backfill3]。

---

<a id="q07"></a>
## 07. XCom 如何存储和序列化？为什么不适合传递大数据？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **XCom 是任务实例间传递小型控制信息的机制。** 常见值包括对象存储 URI、分区范围、外部作业 ID、少量统计结果；不是为了让 Scheduler 或 Metadata DB 成为 DataFrame、文件和大结果集的中转站。
- **默认 Backend 把数据保存到 Metadata DB 的 `xcom` 表。** 2.10.5 的核心结构见下表。不要使用只有 `dag_id/task_id/execution_date/key` 的早期简化描述代替当前指定版本的真实结构。
- **复合主键决定一个值属于哪次实例。** 2.10.5 的主键是 `(dag_run_id, task_id, map_index, key)`；同时保存 `dag_id/run_id` 等字段，并通过 `(dag_id, task_id, run_id, map_index)` 关联 TaskInstance。它不是集群中所有任务共享的无作用域字典。
- **序列化路径有严格边界。** 2.10.5 默认走 `json.dumps(..., cls=XComEncoder)` 并编码为 UTF-8 字节；不是任意 Python 对象都可直接写入。Airflow 支持的自定义序列化不等于“任何对象都支持”。旧 `enable_xcom_pickling` 开关允许另一条 Pickle 路径，但有安全、兼容性与升级成本，不应为传大对象而随意开启。
- **自动返回值也会进入这条链路。** 许多 Operator 在允许自动 push 时把返回值写到 `return_value`，TaskFlow 的输出通常也通过 XCom 实现。`XComArg` 是解析时的数据引用，真正的值在任务运行时解析，不是构建 DAG 时就完成了上游调用。
- **大值会放大多个系统成本。** 序列化和反序列化消耗 Worker CPU/内存；数据库产生网络传输、事务日志、索引和清理负担；下游读取、映射展开或 UI 展示还可能反复触发查询与反序列化。把数据库列做大，并不能消除这些开销。
- **不要背一个跨版本统一的“48 KB 硬上限”。** 某些历史常量、数据库类型、Operator 或自定义 Backend 有自己的限制；2.10.5 默认通用序列化路径并不统一按 48 KB 截断所有值。工程结论应是“小型控制消息”，而不是“没超过某个魔法数字就适合传”。
- **正确的扩展是把载荷放到数据存储。** 上游先原子提交文件／表／manifest，再通过 XCom 返回可被其他 Worker 访问的引用。Object Storage XCom Backend 也可按阈值将载荷放到对象存储、在数据库保存引用；这改变存储路径，不保证下游读取巨大对象就变得便宜。XCom 的覆盖与重试清理行为也不适合作为业务事务账本。

**2.10.5 默认 `BaseXCom` 关键字段**：

| 字段 | 实现／用途 |
|---|---|
| `dag_run_id` | 整型 DagRun 内部标识，复合主键的一部分 |
| `task_id` | 产生值的 Task 标识，复合主键的一部分 |
| `map_index` | 映射索引；普通任务通常为 `-1`，复合主键的一部分 |
| `key` | 值的逻辑名称，例如 `return_value`，复合主键的一部分 |
| `dag_id`、`run_id` | 工作流与运行作用域，也用于实例关联和检索 |
| `value` | `LargeBinary`，MySQL 使用 `LONGBLOB` 变体 |
| `timestamp` | 写入时间；不是本次处理的数据窗口 |

**追问方向**：把 500 MB 的 DataFrame 存进对象存储型 XCom Backend 后，下游立刻把它整体反序列化到内存，解决了哪些瓶颈，又留下了哪些瓶颈？

**官方资料**：[XCom 文档][ref-xcom-doc]、[2.10.5 XCom 源码][ref-xcom-source]、[Common IO Provider 1.5.0 对象存储 Backend][ref-xcom-object]。

---

<a id="q08"></a>
## 08. 为什么任务必须强调幂等？重试为什么不等于 Exactly Once？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **幂等指重复执行不会重复改变预期结果。** 它不要求代码只被调用一次，而要求同一逻辑输入被执行多次时，目标系统最终状态与一次成功执行一致。对于不支持天然幂等的操作，需要额外的去重、事务或提交协议。
- **任务存在“外部已成功、编排状态未知”的窗口。** 例如 SQL 提交成功后 Worker 被杀，Metadata DB 仍显示 `running`；或消息已发送，但应答丢失。恢复时调度器无法仅凭本地状态证明外部操作没有完成，重新执行就可能产生重复副作用。
- **重试是同一逻辑实例的再次尝试。** 失败后，满足重试策略的实例进入 `up_for_retry`，等待 `retry_delay` 或指数退避等条件后再执行。`retries` 通常指首次尝试之外允许的重试次数；它不会把已经写入外部系统的数据自动回滚。
- **心跳、Broker ack 和数据库锁都解决不了完整端到端原子性。** 心跳用于检测存活；ack 约束消息投递；行锁保护调度事务。它们都不能把 Airflow 状态提交和任意外部 API、文件系统或数据仓库的提交合并成同一笔事务。
- **幂等键应绑定逻辑工作，而非尝试编号。** 常见维度包括数据区间、目标对象、输入版本和处理版本。只用 `try_number` 会让每次重试看成新操作；只用 `run_id` 虽能约束同一运行内的重试，却未必防止不同手工运行／回补运行重复处理同一逻辑输出。
- **输入需要可重复读取，输出需要有界提交。** 使用 `data_interval_start/end` 或显式快照，不使用会漂移的当前日期；文件可先写临时位置再发布 manifest／完成标记；表可用事务、唯一约束、MERGE/UPSERT 或受控分区替换，具体原子性取决于目标系统能力。
- **外部副作用也要设计重入协议。** 调用支持幂等键的 API、用稳定作业标识查询已提交任务、或采用 outbox 等事务模式，均比“失败就再发一次”可靠。若一次任务分多个阶段提交，应显式记录阶段完成事实并验证，而不是靠上次 Worker 内存判断。
- **重跑范围与下游一致性同样重要。** 上游覆盖了结果而下游保持旧结果，可能比简单重复更隐蔽。clear/backfill 前应确定代码和输入版本、已发布结果的替换策略、下游失效范围及并发写保护；幂等也不等于不同版本可以无序并发覆盖。

```text
外部系统提交成功 ──► Worker 宕机 ──► Airflow 未记录 success
                                           │
                                           ▼
                                    故障恢复后再次尝试
                                           │
                            有幂等／去重协议，才能避免重复副作用
```

**追问方向**：一个任务先更新数据库，再调用不支持幂等键的 HTTP 接口。为什么“把重试次数设置为 0”仍不能从系统层面保证只调用一次？

**官方资料**：[任务生命周期与故障恢复][ref-tasks]、[TaskInstance 失败与重试处理][ref-ti-source]。

---

<a id="q09"></a>
## 09. Sensor 的 poke、reschedule、Deferrable 模式有什么底层区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Sensor 是等待条件成立的任务，不是没有成本的布尔判断。** 它可能等待文件、外部任务或其他系统的状态；在默认阻塞式执行中，即使大部分时间只是等待，也仍占用任务执行资源。
- **poke 模式在同一次执行里循环检查。** `BaseSensorOperator.execute()` 调用 `poke()`，条件不满足时休眠再检查。等待期间 TaskInstance 通常保持 `running`，占用 Worker 执行槽和 Pool 配额；100 个等待中的 Sensor 足以占满 100 个 Worker slot，即使 CPU 几乎空闲。
- **reschedule 模式把等待期交还调度器。** 一次检查未满足时抛出 `AirflowRescheduleException`，运行时写入 `task_reschedule`，实例进入 `up_for_reschedule`，释放执行资源；到 `reschedule_date` 后再由调度系统安排一次检查。这不是失败重试，但大量短间隔唤醒仍会增加数据库和调度开销。
- **Deferrable Operator 显式挂起并持久化恢复点。** Operator 调用 `self.defer()`，运行时保存 Trigger 的类路径、可序列化参数，以及 TaskInstance 的 `trigger_id`、`next_method/next_kwargs` 等恢复信息，使任务进入 `deferred`，释放 Worker。保存的是可恢复描述，不是 Python 调用栈和整个对象内存。
- **Triggerer 用 asyncio event loop 复用大量等待。** 每个 Trigger 通常是一个异步协程，使用非阻塞 `await` 轮询或等待外部事件；条件满足后产生 `TriggerEvent`。Triggerer 将事件反馈到持久化状态，调度器再使任务进入可执行阶段，由 Worker 调用约定的恢复方法。
- **异步并不等于零资源或任意代码自动异步化。** 在 Trigger 中执行阻塞网络调用、`time.sleep()` 或重 CPU 计算会阻塞事件循环。普通 Operator/TaskFlow 任务也不会因随意增加 `deferrable=True` 就自动获得挂起恢复能力，必须有相应实现。部分 2.10 特性还允许直接从 Trigger 开始或结束任务，普通恢复链路不是唯一特例。
- **Worker slot 与 Pool slot 是两个维度。** deferred 等待期不占 Worker，默认也不占 Pool，但 Pool 可配置将 deferred 实例计入配额，用来限制真实外部并发。reschedule 也释放等待期占用；不能把“释放 Worker”直接等同于“永远不占任何业务配额”。
- **Smart Sensor 是不同年代、不同实现的历史方案。** 它曾把等待上下文写入 `sensor_instance`，由内置的分片 DAG/批处理进程集中检查大量 `sensing` 实例，减少一 Sensor 一进程的成本；它不是 Triggerer 的旧名字，已在 2.4 移除。现行方案优先讨论 Deferrable Operator，同时部署并监控 Triggerer。

| 模式 | 等待时典型状态 | 等待期 Worker slot | 等待与恢复机制 |
|---|---|---|---|
| poke | `running` | 占用 | 同一执行过程 `poke → sleep → poke` |
| reschedule | `up_for_reschedule` | 释放 | 保存下次检查时间，调度器定时重新安排 |
| deferrable | `deferred` | 释放 | Triggerer 异步等待事件，再恢复指定方法 |

**追问方向**：将 5,000 个 Sensor 改成 reschedule，检查间隔仍设为 1 秒，为什么系统可能只是从“Worker 不够”变成“Scheduler/数据库扛不住”？

**官方资料**：[BaseSensorOperator 源码][ref-sensor-source]、[Deferrable Operators][ref-deferring]、[Triggerer 源码][ref-triggerer-source]、[Smart Sensor 历史说明][ref-smart-history]。

---

<a id="q10"></a>
## 10. Scheduler 如何判定依赖满足？Trigger Rule 如何计算？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **依赖边存的是先后约束，不是运行中的线程等待。** `a >> b` 在定义图时记录上下游关系；调度器针对 B 的某个实例，查询同一运行中相关上游实例的状态，再由依赖检查组件判断是否满足执行条件。
- **Trigger Rule 是依赖检查中的状态归约规则。** 2.10.5 的核心实现位于 `TriggerRuleDep`：统计相关上游的 success、failed、upstream_failed、skipped 等数量，再结合规则决定通过、继续等待或推进到不可执行终态。它不是只检查“上游数量是否等于已结束数量”。
- **大部分规则隐含需要上游都结束，但不是所有规则。** `one_success`、`one_failed` 可以在满足“至少一个”后提前通过，不必等待其他分支结束；而 `none_failed` 不表示“此刻暂时没有失败就能运行”，正常情况下还要等上游结束。
- **`failed` 和 `upstream_failed` 都可能参与失败计数。** 前者通常是任务自身执行失败，后者可能是由于依赖失败而根本没有执行。对 `all_failed/one_failed/none_failed` 等规则，不能只统计实际跑过并抛异常的任务。
- **不满足规则不一定永远停在等待。** 已确定不可能满足时，依赖检查可将实例标为 `skipped` 或 `upstream_failed`。例如默认 `all_success` 遇到被跳过的分支可能传播 skip；遇到失败上游则可能传播 upstream failure。
- **Trigger Rule 只解决一部分可执行性条件。** 即使 `always` 不要求上游状态，也不能绕过 Pool、并发配额、运行限制、任务有效性等所有调度条件。`depends_on_past` 检查同一任务前一次运行；`wait_for_downstream` 增加对前一运行下游的约束，和当前图中的直接上游规则不是同一件事。
- **动态映射不能机械统计图上节点数。** 一个上游 Task 可能展开为多个 TaskInstance；实际依赖还需要结合相关映射索引、展开状态，以及 `removed` 等特殊状态。Setup/Teardown 也有专门规则，面试中应先说明普通任务的基本模型，再讲扩展。
- **无上游的根任务不应被空集合公式误伤。** 实现会对根任务等情况做专门处理。下表为“有普通、已明确实例化的直接上游”时的简化判定模型，而不是逐行照抄调度器全部代码。

设直接上游数为 `N`，成功数为 `S`，执行失败数为 `F`，依赖失败数为 `U`，跳过数为 `K`；在不含映射移除等特例时，终态数 `D=S+F+U+K`。

| Trigger Rule | 简化通过条件 | 是否必须等全部上游结束 |
|---|---|---|
| `all_success`，默认 | `S=N` | 是 |
| `all_failed` | `F+U=N` | 是；skip 不算失败 |
| `all_done` | `D=N` | 是；不要求成功 |
| `one_success` | `S≥1` | 否 |
| `one_failed` | `F+U≥1` | 否 |
| `none_failed` | `D=N` 且 `F+U=0` | 是；允许全部 skipped |
| `none_failed_min_one_success` | `D=N`、`F+U=0` 且 `S≥1` | 是；适合常见分支汇合 |
| `none_skipped` | `D=N` 且 `K=0` | 是；允许 failed/upstream_failed |
| `all_skipped` | `K=N` | 是 |
| `always` | 不约束上游状态 | 否；不代表绕过其他调度限制 |

**追问方向**：A 已成功，B 仍在运行时，`one_success` 与 `none_failed_min_one_success` 哪个可以通过？若 B 随后失败，各自意味着什么？

**官方资料**：[DAG 与 Trigger Rules][ref-dags]、[TriggerRuleDep 源码][ref-trigger-rule-source]。

---

<a id="q11"></a>
## 11. Branching 如何跳过分支？为什么汇合任务可能被意外跳过？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **BranchPythonOperator 的输出是要跟随的分支标识。** 通常返回下游 `task_id` 或其列表；也要区分指定版本支持的 TaskGroup 标识。返回 `None` 可表示不跟随任何分支。它做出控制流选择，不是在分支函数里代替执行所有下游任务。
- **未选中分支是 `skipped`，不是 `failed`。** 分支实现经 `SkipMixin` 更新相关下游实例状态，从而让调度器后续按正常依赖规则继续推进。不能因为“该分支没有运行”就把它当作执行错误。
- **skip 不是把所有未返回的后代一刀切。** 实现会考虑从被选中分支可达的节点，保护应继续运行的公共下游；普通后代的跳过传播又受各自 Trigger Rule 影响。因此要结合图拓扑和规则，而不是只看函数返回了几个字符串。
- **最经典问题是默认汇合规则太严格。** 若 A 成功、B 被跳过，汇合节点的 `all_success` 不成立，可能被跳过。通常希望“所有上游都结束、没有失败、至少一条实际成功”，应使用 `none_failed_min_one_success`。
- **`none_failed`、`one_success` 与上述规则不完全等价。** `none_failed` 允许所有上游都 skipped；`one_success` 可能在其他上游尚未完成时就放行。选错规则可能造成无有效数据也运行，或过早读取尚未完成的输出。
- **分支选择会影响 clear 的语义。** SkipMixin 会保存用于恢复判断的选择信息；`NotPreviouslySkippedDep` 等检查可避免被明确跳过的任务仅因 clear 就意外跑起来。重跑未选中分支时，需要理解是否也要重跑分支决策，不能认为 clear 自动推翻原控制流。
- **清理节点与工作流失败判定要一起设计。** 一个 `all_done` 的最终清理任务可能在上游失败后成功，若它成为唯一叶子，DagRun 仍可能被归约为成功。需要保留能表达失败的终端路径，或使用版本支持的 Setup/Teardown 等机制并理解其状态规则。
- **分支函数也要可复现。** 如果它依赖当前时间、随机数或变化中的外部状态，历史重跑可能走另一条路径。对需要审计或补数的流程，应把决策输入参数化、版本化或保存下来，并明确重跑是否允许重新决策。

```text
              ┌─ path_a ─┐
choose_branch ┤          ├─ join
              └─ path_b ─┘

选择 path_a：path_a=success，path_b=skipped。
join 使用 all_success：可能被跳过。
join 使用 none_failed_min_one_success：在上游全部结束且无失败后可执行。
```

**追问方向**：如果两个分支都被跳过，为什么 `none_failed` 与 `none_failed_min_one_success` 的汇合结果不同？

**官方资料**：[Branching 与 Trigger Rules][ref-dags]、[SkipMixin 源码][ref-skip-source]、[DagRun 叶子状态归约][ref-dagrun-doc]。

---

<a id="q12"></a>
## 12. parallelism、DAG/Task 并发限制、pool、queue 如何共同生效？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **实际并发是多层约束共同作用的结果。** 依赖通过后，还可能被活动 DagRun 数、DAG/Task 实例限额、Pool、Executor 容量、Worker 并发和基础设施资源挡住。增大某一个参数不会自动突破其他层的瓶颈。
- **不要把 `parallelism` 不加限定地说成集群唯一全局上限。** 2.10.5 文档将其定义为每个 Scheduler 的任务并发预算；多 Scheduler 部署中总体量可能随 Scheduler 数增加，但共享 Pool、Worker、数据库与外部资源仍会限制实际执行。它不是“每个 Celery Worker 可以跑多少任务”。
- **运行数、DAG 内任务数和某个 Task 的实例数不同。** `max_active_runs` 限制活动工作流运行；`max_active_tasks` 限制同一 DAG 跨运行的活动任务实例；`max_active_tis_per_dag` 进一步限制同一个 Task 跨 DagRun 的并行实例数，不能互相替代。
- **Pool 是对共享稀缺资源的逻辑配额。** 任务声明 `pool` 和 `pool_slots`，调度器以数据库中的 Pool 配额决定是否可以排队执行。一个任务可消耗多个 slot，适合粗粒度权重；Pool 不会自动知道任务实际打开了多少数据库连接或启动了多少外部作业。
- **queue 是路由，不是并发上限。** 在 Celery 中任务被发到指定队列，只有订阅该队列的 Worker 才能领取。配置了 queue 却没有 Worker 消费会造成 queued 堆积；Pool 则可跨不同队列共同限制某一类资源。
- **优先级决定候选顺序，不保证绝对先执行。** `priority_weight` 及权重策略影响可运行任务排序，但批次选择、不同 Pool 的剩余 slot、不同 Executor 和在途任务都会影响结果。高优先级任务也不能抢占一个已经运行的低优先级任务所持有的全部资源。
- **状态可以帮助定位约束层。** 长时间 `scheduled` 应重点看资源配额和派发条件；长时间 `queued` 应进一步查 Executor、队列路由、Worker/Pod 启动及状态回传。还要查看依赖未满足原因，不能只根据单个状态下结论。
- **限流应约束真正稀缺的对象。** 如果任务提交异步外部作业后立即成功，Worker slot 已释放，但外部作业可能仍在运行；仅限制 Worker 并发不能限制外部并发。需要等待完成、使用可计入配额的 deferred 状态，或在外部系统实施更精确的限额。

| 参数／机制 | 主要作用域 | 要避免的混淆 |
|---|---|---|
| `[core] parallelism` | 每个 Scheduler 的执行并发预算 | 不等于每个 Worker 并发，也不是所有部署下的唯一集群总上限 |
| DAG `max_active_runs` | 同一 DAG 的活动 DagRun | 运行数不等于任务数 |
| DAG `max_active_tasks` | 同一 DAG 跨运行的活动任务实例 | 历史 `concurrency` 等名称需按版本迁移 |
| Task `max_active_tis_per_dag` | 同一 Task 跨 DagRun 的实例 | 映射实例也会消耗容量 |
| Task `max_active_tis_per_dagrun` | 同一 Task 在一个 DagRun 内的实例 | 对动态映射尤其重要 |
| `pool` + `pool_slots` | 共享 Metadata DB 中的逻辑资源配额 | deferred 是否计入可配置；不是 CPU 自动测量 |
| Task `queue` | Executor 支持的路由，典型为 Celery 队列 | 不自动产生消费者，也不自身定义并发数 |
| Worker 并发／Kubernetes 资源 | 真正执行进程或 Pod 的容量 | 只有物理资源空闲，不代表上层配额允许调度 |

**追问方向**：有 20 个空闲 Worker slot，但任务所属 Pool 只有 2 个 slot，每个任务申请 2 个 slot，为什么最多只能并发一个这样的任务？

**官方资料**：[并发配置参考][ref-config]、[Pool 源码][ref-pool-source]、[Scheduler 配额检查][ref-scheduler-source]。

---

<a id="q13"></a>
## 13. Metadata Database 保存什么？为什么容易成为系统瓶颈？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **它保存编排状态，不是只供 UI 查询的辅助数据库。** 定义元信息、运行实例、任务实例、重试和等待恢复信息等都需要持久化；Scheduler 重启后能继续工作，依赖的就是数据库状态与执行系统的对账，而非某台进程的内存完整保留。
- **核心表要能说出对象与身份。** `dag` 对应 DAG 元信息，`dag_run` 对应运行，`task_instance` 对应具体任务实例，`serialized_dag` 对应序列化定义。2.10.5 的部分表仍使用历史字段名 `execution_date`，不能因为术语改成 logical date 就假定物理列名已经全部同步改名。
- **典型 2.x 组件通过数据库协调。** Scheduler 查询并推进状态，Webserver 展示／修改运行，任务运行时记录执行与 XCom，DAG processor 写入定义；Triggerer 也需领取 Trigger 并反馈事件。Celery Broker 或 Kubernetes API 另有执行侧职责，不能取代这些持久化状态。
- **数据库不是大数据载荷或所有日志正文的归宿。** 完整任务日志通常在本地／远端日志系统；`log` 表主要用于事件等元信息，不能理解成 stdout 的无限文本仓库。大结果集和文件也不应通过默认 XCom 大量写入。
- **瓶颈来自读写放大与事务竞争。** 任务越碎、映射越多、Sensor 唤醒越频繁、调度器越多，状态查询和更新越密集；大 XCom、历史膨胀、连接数不足、慢 SQL、长事务和锁冲突会进一步放大排队时间。增加 Worker 不能治疗一个已经过载的状态数据库。
- **一致性与性能都依赖数据库能力。** 多 Scheduler 需要受支持的事务及行级锁语义；生产应使用满足兼容矩阵的 PostgreSQL/MySQL 等后端，而不是把 SQLite 本地实验配置直接用于高并发 HA。
- **“逻辑关键依赖”不等于“只能部署一个无备份数据库进程”。** 可通过受支持的主备／托管数据库实现数据库高可用，并治理连接池、备份、容量和历史清理；但一致性写入路径和关键调度事务仍可能成为扩展瓶颈，不会因加了副本就自然无限横向扩展。
- **3.x 改变访问边界，不消灭状态数据库。** Task SDK／Task Execution API 隔离了任务运行时与内部表结构；任务代码不应继续随意访问内部 ORM。平台侧依然需要持久化和一致性协调，所以数据库容量、API 可用性和状态回传延迟仍然需要监控。

**2.10.5 常见表及用途**：

| 表 | 核心作用 |
|---|---|
| `dag` | DAG 状态与调度元信息，如暂停、下一次调度相关字段 |
| `serialized_dag` | 可供调度／展示读取的序列化图，不是任务 Python 函数的完整运行镜像 |
| `dag_run` | 一次工作流运行的身份、类型、逻辑时间、数据区间与状态 |
| `task_instance` | 实例状态、尝试信息、执行时间、Pool/queue、映射索引等 |
| `xcom` | 默认 Backend 下的小型任务间消息 |
| `slot_pool` | Pool 容量及相关设置，也是调度临界区的重要锁定对象 |
| `job` | Scheduler 等 Job 的状态、心跳与身份 |
| `task_reschedule` | Sensor reschedule 的检查与下次恢复记录 |
| `trigger` | deferred 任务等待的 Trigger 描述及分配信息 |
| `connection`、`variable` | 数据库型连接／变量存储；也可能被 Secrets Backend、环境配置等替代 |
| `dataset`、`dataset_event`、`dataset_dag_run_queue` | 数据集身份、更新事件与待触发消费关系 |

**追问方向**：为什么把 Worker 数量从 20 翻到 100，有时反而让调度延迟更大？你会看哪些数据库和任务粒度指标？

**官方资料**：[Scheduler 的数据库要求][ref-scheduler]、[TaskInstance 源码][ref-ti-source]、[DagRun 源码][ref-dagrun-source]、[3.x 运行时边界][ref-sdk]。

---

<a id="q14"></a>
## 14. 多 Scheduler 如何实现高可用并避免重复调度？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **多 Scheduler 不是必须先选出唯一长期 Leader。** Airflow 的 HA Scheduler 利用已有 Metadata DB 协调，多个 Scheduler 可以并行处理调度工作；其基本方案不是在 Scheduler 之间运行 Raft/Paxos，也不要求额外用 ZooKeeper 完成调度领导者选举。
- **创建运行与领取已有运行都有并发保护。** 创建新 DagRun 时需协调候选 DAG 元信息，数据库约束也限制重复身份；处理已有 DagRun 和 TaskInstance 时，会通过事务、状态条件和行锁限制并发修改。不能把“锁一个还不存在的 DagRun 行”当作全部创建算法。
- **Pool 配额检查是短临界区。** 调度器需要把 Pool 可用量、各类并发占用和候选任务一起计算，随后将合格实例从 scheduled 推进到 queued。如果两个 Scheduler 同时依据过期的“还有 1 个 slot”各派一个任务，就会突破配额，因此这里必须互斥。
- **2.10.5 通过 Pool 行锁实现关键保护。** `Pool.slots_stats(lock_rows=True)` 对所有 Pool 行申请写锁，支持的数据库上使用 `FOR UPDATE NOWAIT` 一类非阻塞语义；拿不到锁的 Scheduler 不在这里长期等待。PostgreSQL 路径还先尝试 `pg_try_advisory_xact_lock` 优化同一临界区的竞争，这不是所有数据库通用的独立一致性协议。
- **`SKIP LOCKED` 与 `NOWAIT` 不能混为一谈。** 候选 TaskInstance 查询中可使用 `FOR UPDATE ... SKIP LOCKED` 跳过其他事务锁住的实例；Pool 临界区的 `NOWAIT` 则是在冲突时快速失败。具体查询和方言有差异，不能声称“所有防重都靠对整个库执行一次 SKIP LOCKED”。
- **锁的作用域是数据库事务。** 调度事务完成、回滚或连接终止后，相关锁会释放；它们不是靠一个心跳时间戳手动解锁。事务必须尽量短，不能在持锁期间运行耗时业务代码；数据库能力和隔离行为必须在受支持的配置内使用。
- **防止同时领取不等于保证外部恰好执行一次。** 外部消息投递、Pod 创建、进程执行与状态提交不构成一笔任意跨系统事务。Scheduler 失活后的孤儿任务接管／重置、Executor 结果对账和任务幂等仍不可省略；不同 Executor 的接管能力也不同。
- **平台 HA 还要覆盖其他关键依赖。** 多 Scheduler 之外，还要考虑数据库、API/Webserver、DAG 代码分发、日志、Celery Broker/Backend 或 Kubernetes 控制面，以及 Triggerer 的容量与恢复。只把 Scheduler deployment 副本改成 2，不等于整套系统没有单点。

**锁语义示意，非可直接执行的完整 SQL**：

```sql
-- Pool 配额临界区：竞争时快速失败，避免并发计算突破同一份配额。
SELECT pool, slots FROM slot_pool FOR UPDATE NOWAIT;

-- 候选任务领取：示意跳过其他事务已锁定的任务实例。
SELECT ... FROM task_instance ...
WHERE task_instance.state = 'scheduled'
FOR UPDATE OF task_instance SKIP LOCKED;
```

**追问方向**：如果把 `[scheduler] use_row_level_locking` 关闭后同时启动两个 Scheduler，为什么“数据库有主键约束”仍不足以保证 Pool 不超发？

**官方资料**：[多 Scheduler 与数据库要求][ref-scheduler]、[调度临界区源码][ref-scheduler-source]、[Pool 行锁源码][ref-pool-source]。

---

<a id="q15"></a>
## 15. Operator、Sensor、Hook、TaskFlow 分别负责什么？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **Operator 提供一种任务实现。** 定义 DAG 时实例化 Operator，主要是在创建节点、保存参数和依赖；真正的业务操作通常在运行阶段由任务运行时调用其执行方法。把数据库查询写进 `__init__`，会把工作留到反复解析 DAG 的阶段。
- **Sensor 是强调等待语义的 Operator。** 它遵循任务状态、超时和依赖机制，只是执行逻辑围绕条件检查与等待组织。是否占 Worker 要看 poke、reschedule 或 deferrable 实现，而不是因为类名含 Sensor 就自动不占资源。
- **Hook 封装外部系统访问，不独立成为调度节点。** 它负责连接、认证和 API／客户端调用等公共逻辑，通常由 Operator 或任务函数在运行时使用。调用一个 Hook 方法不会自动产生单独的 TaskInstance、重试边界和任务日志页。
- **Connection 与凭据是 Hook 的配置来源之一。** 任务常用 `conn_id` 查询连接信息，实际来源可能是 Secrets Backend、环境配置或数据库；不能断言所有密码都明文保存在 `connection` 表。应使用适当的加密和凭据管理，避免把密钥硬编码进 DAG 或通过 XCom 传播。
- **TaskFlow 是作者接口，不是新的执行集群。** `@task` 把 Python 函数包装成任务；在 DAG 构建时调用被装饰的函数，通常返回 `XComArg` 并建立节点，而不是当场执行函数体。`b(a())` 可根据输出引用建立依赖，但运行仍走 Scheduler、Executor 和任务运行时。
- **TaskFlow 自动传值不等于取消序列化边界。** 返回对象仍要遵循 XCom Backend 的能力和大小治理；下游也不是拿到了上游进程内的原始对象指针。需要大数据传输时，应返回稳定的数据引用。
- **模板只渲染声明过的字段。** Operator 的 `template_fields` 决定哪些属性在任务执行上下文中进行 Jinja 渲染，并非所有字符串都自动展开。`ds` 是日期字符串；需要精确窗口应使用 interval，是否保留原生对象还受模板渲染设置影响，SQL 值也应按目标客户端规范参数化。
- **职责拆分决定复用与故障边界。** 连接与 API 细节放 Hook，调度参数、模板和运行协议放 Operator，条件等待放 Sensor/Trigger，纯函数处理可放 TaskFlow。不要为了抽象复用把一个巨大 Operator 内部藏成几十步不可观察、不可单独恢复的流程。

| 概念 | 是否构成普通调度节点 | 主要职责 |
|---|---|---|
| Operator 实例 | 是 | 一种可调度任务的实现与参数 |
| Sensor | 是 | 等待条件成立，可采用不同等待机制 |
| Hook | 否 | 封装外部系统连接与调用 |
| TaskFlow `@task` | 构造任务节点 | 以函数式作者接口定义任务及输出依赖 |

**追问方向**：为什么在 DAG 文件顶层调用 Hook 去查询“今天有哪些表要处理”，会同时影响解析性能、可复现性和任务重跑语义？

**官方资料**：[TaskFlow 教程][ref-taskflow]、[Connections][ref-connections]、[DAG 解析管理器][ref-manager-source]、[3.x 公共接口][ref-public3]。

---

<a id="q16"></a>
## 16. 如何监控任务？SLA、timeout、失败回调分别解决什么问题？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **监控应覆盖整条生命周期，而不只看 failed 数量。** 至少区分 DAG 解析失败、DagRun 创建延迟、任务等待依赖／配额的时间、queued 到真正开始的时间、运行耗时、重试／zombie、Triggerer 积压，以及数据库和执行基础设施健康。任务一直没有被创建，不会产生一个可供失败回调通知的 failed 实例。
- **`execution_timeout` 是单次执行的运行超时。** 超过后通常抛出 `AirflowTaskTimeout`，进入相应失败／重试处理；它不是“从逻辑日期起一直等待到现在”的总时长。Sensor reschedule 等场景中，每次实际执行与整体等待要分开约束。
- **Sensor `timeout` 约束等待条件的整体期限。** 对 reschedule，等待期也计入整体计时；超过后通常触发 `AirflowSensorTimeout`，默认不是靠普通 retries 无限重置等待。`soft_fail` 等选项还可能将结果改为 skipped，需看具体实现与异常路径。
- **旧 SLA 是预期完成期限告警，不是强制中止机制。** 2.10.5 的检查沿 DAG 调度时间线判断未按期完成的任务，记录 `sla_miss` 并发送通知／调用 `sla_miss_callback`；Scheduler 发起相关检查请求，DAG 处理路径执行检查逻辑。不能将其等同于在每个任务进程里启动一个超时 kill 定时器；手工触发任务和事件驱动 DAG 也不适用同一旧 SLA 检查。
- **失败与重试回调是不同事件。** `on_retry_callback` 对应进入重试等待，`on_failure_callback` 对应进入失败处理路径，常见于重试耗尽或不可重试错误。DAG 级与 Task 级回调的上下文和触发对象也不同，某个 Task 失败不意味着 DAG 会立刻以同样状态结束。
- **回调不是所有数据库状态变化的通用监听器。** 通过 UI/CLI 人工标记状态通常不会像正常执行路径那样触发回调；因 Branch/Trigger Rule 未执行而被跳过，也不等同于执行中抛 `AirflowSkipException` 触发的 `on_skipped_callback`。2.10.5 中回调错误还可能出现在 Scheduler 日志，而非你正在看的任务日志。
- **告警动作本身也要可靠。** 通知应携带 `dag_id/run_id/task_id/map_index`、尝试与日志入口，并考虑去重、节流和通知失败；回调不是带完整独立重试语义的普通任务。应同时用外部监控观察 Scheduler heartbeat、解析和执行积压，避免“调度器已经停了，等它自己发失败告警”。
- **3.x 不要继续推荐旧 `sla=` 机制。** 3.0 已移除旧 SLA；3.1 的 Deadline Alerts 是实验性、以 DagRun 的参考时刻加区间定义期限并触发响应的新机制。参考点、作用对象和回调模型需要重新设计，不应把旧 Task 级 SLA 代码原样改个名字就认为迁移完成。

| 机制 | 主要回答的问题 | 到期／触发后的典型结果 |
|---|---|---|
| `execution_timeout` | 这一次实际执行能运行多久？ | 抛超时异常，按执行失败策略处理 |
| Sensor `timeout` | 等待条件总共能等多久？ | Sensor 整体等待超时，可能失败或按配置 skip |
| 旧 SLA，2.x | 是否错过预期完成期限？ | 记录 SLA miss、告警，不直接取消任务 |
| `on_failure_callback` | 执行失败处理路径发生后如何通知／响应？ | 调用回调，不是通用状态变更订阅 |
| Deadline Alerts，3.1 | DagRun 相对某个参考点是否超过期限？ | 按新机制执行响应；该版本为实验性 |

**追问方向**：一个任务没有报错，但在 `queued` 停了两个小时。为什么仅配置 `execution_timeout` 与 `on_failure_callback` 可能仍不能及时发现问题？

**官方资料**：[Timeouts、SLA 与 Zombie][ref-tasks]、[Callbacks][ref-callbacks]、[旧 SLA 检查源码][ref-processor-source]、[3.1 Deadline Alerts][ref-deadlines31]。

---

<a id="q17"></a>
## 17. 如何实现跨 DAG 依赖？ExternalTaskSensor 与 Dataset/Asset 调度如何取舍？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **先区分三种意图。** “等另一个运行完成”“主动触发另一个工作流”“数据发布后触发消费者”是不同语义，可分别考虑 ExternalTaskSensor、TriggerDagRunOperator 和 Dataset/Asset。不能因为都能串起两份 DAG 就认为恢复与日期语义相同。
- **ExternalTaskSensor 主要观察元数据状态。** 它查询目标 DAG 或 Task 在相应逻辑时间的运行状态；默认日期对齐和 `execution_delta/execution_date_fn` 等映射需要明确。两个 DAG 的启动时刻接近，不代表它们的 logical date 或数据区间就匹配。
- **日期映射错误比“上游没成功”更常见。** 一个 DAG 每小时、另一个每天，或二者使用不同 Timetable、时区、手工运行方式时，需要显式定义目标实例集合。等待永远不存在的目标日期会一直耗到超时；可按需求使用存在性检查。
- **失败和跳过策略要显式配置。** 仅指定成功为允许状态，并不总会让目标一失败就立即使 Sensor 失败；还应理解 `failed_states/skipped_states/soft_fail` 等配置。目标是整个 DagRun 还是某个 Task，也决定合法状态集合。
- **Dataset 表达的是逻辑数据更新事件，不是文件监听器。** 2.10.5 中，任务成功发布 outlets 时记录数据集更新；任务失败或跳过不会因此产生成功更新。URI 标识 Dataset，Airflow 不会仅凭 URI 自动证明对应文件完整、表已原子提交或数据质量合格。
- **消费者由事件条件驱动，不是简单按相同日期 join。** 多 Dataset 列表默认要求消费依赖自上次运行以来都至少更新过；同一 Dataset 在其他依赖就绪前更新多次，不保证一事件一消费运行。需要完整事件消费、分区对齐或精确一次处理时，必须额外设计事件载荷与业务协议。
- **跨 DAG 边不能自动获得单 DAG 的全部性质。** 单个 DAG 无环，不代表多个 DAG 的互相等待没有环；清理和回补也不会天然传播到所有外部消费者。ExternalTaskMarker 等可帮助表达递归 clear 关系，但仍需谨慎控制范围。
- **选型按耦合程度和语义决定。** 同一小流程、共享生命周期时优先考虑单 DAG／TaskGroup；需要按特定运行状态对齐时用显式等待；希望围绕数据发布解耦时用 Dataset。3.x 将相关作者概念发展为 Asset，并扩展事件能力，但它仍不等同于自动发现所有物理数据变化。

**追问方向**：两个上游 Dataset 中，A 连续更新了 10 次，B 只更新 1 次。为什么不能据此断言消费者必定产生 10 次 DagRun？

**官方资料**：[Cross-DAG Dependencies][ref-external]、[2.10.5 Data-aware Scheduling][ref-datasets]、[3.x 公共作者接口][ref-public3]。

---

<a id="q18"></a>
## 18. 动态生成 DAG、Dynamic Task Mapping、TaskGroup 有什么区别？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **解析期动态构图发生在导入 DAG 文件时。** 用循环或配置创建多个 DAG／Task，得到的仍是这次解析确定的图。生成所依据的配置和排序应稳定，否则任务标识、图展示和历史运行对应关系会随重复解析漂移。
- **Dynamic Task Mapping 解决运行期数量才确定的问题。** `.expand()` 等把列表／字典或上游输出声明为映射输入；当运行中映射信息就绪后，由调度系统展开对应 TaskInstance，而不是要求解析器先执行上游函数取到列表。
- **映射通过实例索引表达并行。** 展开后的实例共享 DAG、Task 和 DagRun 身份，以不同 `map_index` 区分；数据库中会形成多条 TaskInstance，而不是自动新建同等数量的 DAG 或 DagRun。映射长度等信息与 XCom、`task_map` 等元数据有关。
- **空映射、非法输入和过量映射都有运行后果。** 空输入通常使映射任务跳过；输入必须符合该版本支持的可展开类型。映射规模受 `max_map_length` 等保护，执行并发还受 Task、DAG、Pool 和 Executor 限制，不是得到一百万个元素就应该立刻创建一百万个并发进程。
- **TaskGroup 主要是组织与命名空间机制。** 它把同一 DAG 内的 Task 分组展示，通常给 Task ID 加组前缀；不会因此多出一个独立调度进程、专属 Executor 或独立 DagRun。组上的依赖最终仍落实到组内任务依赖。
- **Mapped TaskGroup 仍然要落到任务实例。** 它可以将一组相关任务按输入展开，但不等于“一个组占一个 Worker slot”。容量估算要看组内任务数量、展开数量和各节点依赖。
- **TaskGroup 不是旧 SubDAG 的运行机制替身。** 历史 SubDAG 引入嵌套运行与调度复杂性，容易出现父子执行资源争用等问题；TaskGroup 保留在同一 DAG 中组织任务。3.0 已移除 SubDAG，不应将它作为新设计的推荐解法。
- **动态不等于无限制或不可治理。** 少量静态配置适合解析期生成；依赖运行数据的扇出适合 Mapping；只是可读性问题用 TaskGroup。三者都不应成为在导入期扫描海量数据、制造不稳定 Task ID 或把微小操作拆成数百万调度节点的理由。

| 机制 | 何时决定结构／数量 | 是否自动形成独立 DagRun | 核心用途 |
|---|---|---|---|
| 解析期生成 DAG/Task | Python 导入、解析时 | 只有生成了独立 DAG 才有各自运行 | 配置驱动的稳定图 |
| Dynamic Task Mapping | 运行中映射信息可用后 | 否，展开同一运行内的实例 | 数据依赖的扇出 |
| TaskGroup | 通常在解析期定义组织结构 | 否 | 分组、命名空间与可读性 |

**追问方向**：为什么 `for item in upstream_task()` 不能像普通 Python 一样在解析期直接迭代真实任务输出，而 `.expand()` 可以在运行期完成展开？

**官方资料**：[Dynamic Task Mapping][ref-mapping]、[TaskGroup 与 DAG 组织][ref-dags]、[3.0 移除 SubDAG][ref-upgrade3]。

---

<a id="q19"></a>
## 19. 为什么 DAG 解析慢会拖垮调度？如何定位调度延迟和数据库压力？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **先把延迟拆成阶段。** 文件出现到解析成功、解析到序列化可见、应创建到实际创建 DagRun、依赖就绪到 scheduled/queued、queued 到开始、开始到完成，各自有不同瓶颈。笼统说“Airflow 很慢”无法判断应扩解析器、改图、加 Worker 还是优化数据库。
- **解析会反复运行顶层代码。** 重型 import、顶层 `Variable.get()`、Hook 查询、网络请求、扫描大目录和大规模构图都会乘上解析频率与文件数。把不影响图定义的工作移入任务执行阶段，或使用适当的运行时模板／配置方式，比单纯增大机器更有效。
- **目录刷新、解析进程和最小解析间隔要分别调。** 2.10.5 中关注 `dag_dir_list_interval`、`parsing_processes`、`min_file_process_interval` 及解析超时。盲目缩短所有间隔会增加 CPU、数据库和文件系统压力；盲目增加解析进程也可能争抢同一主机与数据库资源。
- **DAG Serialization 减少重复解析，不消灭部署一致性问题。** Webserver 和 Scheduler 可使用数据库中的序列化图，但 2.x Worker 仍需要匹配的执行代码与依赖；序列化写入还受更新间隔限制。不能用“UI 看到了最新图”证明所有 Worker 已拿到同一版本代码。
- **海量小任务会把执行问题变成编排问题。** 每个 TaskInstance 都有依赖检查、状态变更、日志、重试和可能的 XCom；Mapping 只自动化展开，不消除每实例成本。应在可观察性与调度开销之间选择合理任务粒度，对高频 reschedule 和大 XCom 特别警惕。
- **数据库诊断必须看连接和事务。** 检查活跃／等待连接、连接池耗尽、慢 SQL、锁等待、长事务、CPU/I/O、表与索引膨胀及历史数据保留。使用受支持的清理流程与备份策略，不要为了“解卡”随意删除活跃运行、锁相关状态或外键关联记录。
- **执行侧要与状态侧对照。** Celery 查队列积压、订阅、prefetch 和 Worker 并发；Kubernetes 查 Pending 原因、配额、镜像拉取和 API 限流；deferrable 查 Triggerer 容量、心跳和阻塞协程。状态显示 running 还要结合进程／Pod 与心跳确认是否 zombie。
- **扩容要针对约束层，并验证副作用。** 多 Scheduler 可提高吞吐和容错，但也增加数据库访问与锁竞争；多 Worker 只扩执行容量；多解析进程只改善可并行的解析工作。应以分阶段延迟、吞吐和资源数据验证，而不是一次性把所有并发参数翻倍。

**追问方向**：如果 CPU 还有余量，但数据库连接已满、Pool 锁竞争严重，你会优先增加 Scheduler 副本，还是先定位事务与连接的来源？为什么？

**官方资料**：[Scheduler 性能调优][ref-scheduler]、[DAG Serialization][ref-serialization]、[解析管理器源码][ref-manager-source]、[配置参考][ref-config]。

---

<a id="q20"></a>
## 20. Airflow 与 Argo Workflows、Prefect 的架构和适用边界有什么区别？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **先比较状态模型和执行模型，不比较一句宣传语。** 三者都能组织依赖、重试和运行状态，区别更多在作者接口、调度／运行语义、状态控制面、执行基础设施与生态集成。不能把其中某一个简单描述为“没有依赖”“不能重试”或“只支持静态流程”。
- **Airflow 以 DAG、DagRun、TaskInstance 和时间／数据依赖为核心。** Metadata DB 保存持久化状态，Scheduler 推进实例，Executor 对接多种执行后端。周期性数据处理、历史补数、丰富 Provider 与明确的运行审计是常见优势，但需治理解析、数据库和大量任务实例的成本。
- **Argo Workflows 是 Kubernetes 原生的工作流控制器。** Workflow 是 Kubernetes 自定义资源，既描述流程，也承载运行状态；Controller 根据资源期望与实际状态持续协调，典型计算步骤以 Pod/容器运行。它还支持 DAG/Steps、参数、Artifact 与重试，不只是“按顺序跑几个容器”。
- **Argo 的状态和基础设施边界不同。** Kubernetes API/etcd 承担资源状态路径；归档、节点状态卸载等功能又可以使用外部数据库，Artifact 通常放对象存储等后端。因此不能说它“完全不需要持久化”或“一定不使用任何数据库”。使用 Airflow KubernetesExecutor 也不等于把 Airflow 的 DAG/DB 模型变成了 Argo 的 CRD/Controller 模型。
- **Prefect 以 Python Flow/Task 运行和编排 API 为核心。** Python 控制流可以参与运行时流程组织，运行状态由服务端编排 API 管理。典型 hybrid/pull Work Pool 中，Worker 轮询可执行 Flow Run，并在匹配的基础设施上提交运行；不同类型对应进程、容器或云资源等环境。
- **不要把所有 Prefect 部署都说成必须有常驻 Worker。** Push/托管等 Work Pool 可以走不同提交路径；也不要因为强调动态 Python 就断言 Airflow 完全不支持运行期动态性，Airflow 的 Mapping、Branching 和数据感知调度已经覆盖部分动态需求，只是模型不同。
- **选型看主要约束。** 强调时间区间、可控回补与数据平台生态时，重点评估 Airflow；已有成熟 Kubernetes 平台、重视容器级工作流和资源隔离时，重点评估 Argo；更重视 Python 原生动态编排与 Flow 部署体验时，可重点评估 Prefect。还要比较团队运维、权限、可观察性、版本兼容和故障恢复要求，而不是用一条绝对规则选型。
- **编排器不等于流处理引擎。** 三者都可以启动或监督外部流作业，也可以因事件触发工作流；但逐条数据状态、事件时间、Watermark、Checkpoint 和记录级 Exactly Once，应由相应计算与存储系统实现，不应从“能事件触发”直接推导出来。

| 维度 | Airflow，本文主体 2.10.5 | Argo Workflows，架构快照 3.6 | Prefect 3，概念文档 |
|---|---|---|---|
| 主要作者模型 | Python DAG、Operator、TaskFlow | Kubernetes Workflow／Template、DAG/Steps | Python Flow/Task 与运行时控制流 |
| 主要实例与状态路径 | DagRun/TaskInstance → Metadata DB | Workflow 资源与 Controller → Kubernetes 状态路径 | Flow/Task Run → 编排 API／持久化服务 |
| 执行适配 | Local/Celery/Kubernetes 等 Executor | 典型为 Kubernetes Pod/容器 | 进程、容器、云资源等；取决于部署／Work Pool |
| 常见关注点 | 时间与数据窗口、回补、Provider 生态 | Kubernetes 原生资源与容器工作流 | Python 动态流程、部署与运行基础设施衔接 |
| 不能忽略的成本 | 解析、状态数据库、细粒度任务开销 | Kubernetes 控制面、Pod 生命周期、状态规模 | 编排服务、Worker/部署模型、运行环境治理 |

**追问方向**：为什么“已经用了 Kubernetes”不是必须把 Airflow 换成 Argo 的充分理由？你会先确认哪几类实际约束？

**官方资料**：[Airflow Executor 模型][ref-executors]、[Argo 架构][ref-argo-architecture]、[Argo Workflow 资源][ref-argo-concepts]、[Prefect Workers][ref-prefect-workers]、[Prefect Work Pools][ref-prefect-pools]。

---

## 附录 A：高频易错说法速查

| 容易说错的答案 | 更准确的表述 |
|---|---|
| execution_date 就是任务启动时间 | 它是历史逻辑日期命名；实际开始时间、数据区间和最早触发时间要分开 |
| 所有 Cron 调度都一定是昨天的数据今天跑 | 经典错位适用于数据区间式 Timetable；需确认实际版本和 Timetable |
| catchup=False 就不能补历史数据 | 它主要控制自动追赶；显式 backfill、手工运行和 clear 另有语义 |
| 开启 catchup 自动重跑所有失败任务 | 已存在但失败与根本缺失的运行不是一回事 |
| 多 Scheduler 能保证业务只执行一次 | 事务锁避免并发调度冲突，不提供任意外部副作用的端到端原子性 |
| 幂等键用每次 try_number 就行 | 尝试编号每次改变；幂等键应绑定逻辑工作与目标输出 |
| Worker 直接扫 TI 表挑任务执行 | Celery/Kubernetes 等通过各自执行协议领取／启动任务，不自行抢 Scheduler 的决策职责 |
| XCom 就是任意 Python 对象共享内存 | 默认是数据库持久化加受限序列化；进程、机器和版本边界都存在 |
| 所有 XCom 都有固定 48 KB 硬限制 | 需看具体版本、Backend、数据库和调用路径；小型控制消息才是工程原则 |
| Sensor 不计算，所以不占 Worker | poke 等待仍占执行槽；reschedule 与 deferrable 才改变等待资源模型 |
| Smart Sensor 就是 Triggerer | 前者是已移除的集中批量检查方案，后者是 asyncio Trigger 执行组件 |
| none_failed 表示现在没有失败就可运行 | 普通模型下还要等上游结束；它也允许全部 skipped |
| one_success 是所有上游结束后至少成功一个 | 它可以提前放行；常见分支汇合更适合 none_failed_min_one_success |
| queue 和 Pool 都是任务队列 | queue 主要路由，Pool 管共享逻辑资源配额 |
| parallelism 永远是集群唯一全局上限 | 2.10.5 文档按每 Scheduler 定义，实际还受共享配额和执行资源约束 |
| SLA 超时会自动 kill 任务 | 旧 SLA 主要记录并告警；执行超时是另一条异常路径 |
| UI 标记 failed 必定触发失败回调 | 人工修改状态通常不走正常执行回调路径 |
| TaskGroup 就是一个小 DAG、占一个执行槽 | 它是同一 DAG 内的组织方式，最终仍由内部 TaskInstance 执行 |
| metadata database 只能是没有主备的单进程 | 它是逻辑关键依赖，可做数据库 HA，但仍有一致性与写路径瓶颈 |
| Dataset URI 存在就能自动监听物理数据变化 | Dataset/Asset 表达显式更新与调度依赖，不自动提供完整性和事务保证 |

## 附录 B：官方文档与源码导航

> 链接固定到核对快照，以便复查机制。旧版本快照和比较对象的文档不是生产升级／安全维护建议；实际部署需另查当前受支持版本及 Provider 兼容矩阵。

### 调度、执行与运行状态

- [2.10.5 Scheduler：调度循环、HA、数据库要求与性能调优][ref-scheduler]。
- [2.10.5 DAG Runs：逻辑时间、数据区间、catchup/backfill、叶子状态][ref-dagrun-doc]。
- [2.10.5 Tasks：生命周期、超时、旧 SLA、Zombie/Undead][ref-tasks]。
- [2.10.5 DAGs：Branching、Trigger Rules、TaskGroup][ref-dags]。
- [2.10.5 Executor：接口与多执行器配置][ref-executors]。
- [Celery Provider 3.10.0：Broker、Result Backend 与 Worker 架构][ref-celery]。
- [Kubernetes Provider 10.1.0：Pod 分发与执行机制][ref-kubernetes]。
- [2.10.5 Configuration Reference：并发、心跳、解析配置][ref-config]。
- [2.10.5 DAG Serialization][ref-serialization]。

### 通信、等待、跨 DAG 与作者接口

- [2.10.5 XComs][ref-xcom-doc]、[Common IO Provider 1.5.0 Object Storage XCom Backend][ref-xcom-object]。
- [2.10.5 Deferrable Operators & Triggers][ref-deferring]。
- [2.2.4 Smart Sensor 历史说明与移除预告][ref-smart-history]。
- [2.10.5 Callbacks][ref-callbacks]。
- [2.10.5 Data-aware Scheduling / Dataset][ref-datasets]。
- [2.10.5 Cross-DAG Dependencies][ref-external]。
- [2.10.5 Dynamic Task Mapping][ref-mapping]。
- [2.10.5 TaskFlow 教程][ref-taskflow]、[Connections][ref-connections]。

### 源码入口，统一为 Apache Airflow Git tag `2.10.5`

| 源码 | 优先阅读内容 |
|---|---|
| [`scheduler_job_runner.py`][ref-scheduler-source] | 调度主循环、配额临界区、`SKIP LOCKED`、Executor 事件、孤儿与 Zombie 处理 |
| [`dag_processing/manager.py`][ref-manager-source] | DAG 文件队列、重复解析间隔与进程管理 |
| [`dag_processing/processor.py`][ref-processor-source] | 文件处理、回调请求、旧 SLA 检查 |
| [`executors/base_executor.py`][ref-executor-source] | queued/running 集合、heartbeat、派发与结果缓冲 |
| [`models/taskinstance.py`][ref-ti-source] | 实例身份、执行、重试、clear、reschedule/defer 状态 |
| [`models/dagrun.py`][ref-dagrun-source] | 运行状态推进、实例调度与状态归约 |
| [`models/xcom.py`][ref-xcom-source] | 字段、主键、序列化、set/get/clear |
| [`models/pool.py`][ref-pool-source] | slot 统计、deferred 配额、非阻塞行锁 |
| [`ti_deps/deps/trigger_rule_dep.py`][ref-trigger-rule-source] | 上游状态计数与不同 Trigger Rule 的判定 |
| [`models/skipmixin.py`][ref-skip-source] | 分支跟随、跳过状态与公共下游保护 |
| [`sensors/base.py`][ref-sensor-source] | poke/reschedule、整体等待超时与异常 |
| [`jobs/triggerer_job_runner.py`][ref-triggerer-source] | asyncio Trigger 执行、事件与容量管理 |
| [`timetables/interval.py`][ref-interval-source] | Cron/Delta 数据区间与下一次运行时间 |

### 3.x 与比较对象

- [Airflow 3.0.0 迁移：移除项、DAG processor、Cron/catchup 默认值变化][ref-upgrade3]。
- [Airflow 3.0.0 公共接口][ref-public3]、[Task SDK 1.1.5 运行时隔离与 Execution API][ref-sdk]。
- [Airflow 3.0.0 Timetable 对比][ref-timetable3]、[Backfill 新接口][ref-backfill3]。
- [Airflow 3.1.0 Deadline Alerts，实验性][ref-deadlines31]。
- [Argo Workflows 3.6 架构][ref-argo-architecture]、[Workflow 资源概念][ref-argo-concepts]。
- [Prefect 3 Workers][ref-prefect-workers]、[Work Pools][ref-prefect-pools]。

[ref-scheduler]: https://airflow.apache.org/docs/apache-airflow/2.10.5/administration-and-deployment/scheduler.html
[ref-scheduler-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/jobs/scheduler_job_runner.py
[ref-dagrun-doc]: https://airflow.apache.org/docs/apache-airflow/2.10.5/core-concepts/dag-run.html
[ref-tasks]: https://airflow.apache.org/docs/apache-airflow/2.10.5/core-concepts/tasks.html
[ref-dags]: https://airflow.apache.org/docs/apache-airflow/2.10.5/core-concepts/dags.html
[ref-executors]: https://airflow.apache.org/docs/apache-airflow/2.10.5/core-concepts/executor/index.html
[ref-executor-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/executors/base_executor.py
[ref-celery]: https://airflow.apache.org/docs/apache-airflow-providers-celery/3.10.0/celery_executor.html
[ref-kubernetes]: https://airflow.apache.org/docs/apache-airflow-providers-cncf-kubernetes/10.1.0/kubernetes_executor.html
[ref-config]: https://airflow.apache.org/docs/apache-airflow/2.10.5/configurations-ref.html
[ref-serialization]: https://airflow.apache.org/docs/apache-airflow/2.10.5/administration-and-deployment/dag-serialization.html
[ref-manager-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/dag_processing/manager.py
[ref-processor-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/dag_processing/processor.py
[ref-ti-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/models/taskinstance.py
[ref-dagrun-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/models/dagrun.py
[ref-xcom-doc]: https://airflow.apache.org/docs/apache-airflow/2.10.5/core-concepts/xcoms.html
[ref-xcom-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/models/xcom.py
[ref-xcom-object]: https://airflow.apache.org/docs/apache-airflow-providers-common-io/1.5.0/xcom_backend.html
[ref-deferring]: https://airflow.apache.org/docs/apache-airflow/2.10.5/authoring-and-scheduling/deferring.html
[ref-triggerer-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/jobs/triggerer_job_runner.py
[ref-smart-history]: https://airflow.apache.org/docs/apache-airflow/2.2.4/concepts/smart-sensors.html
[ref-trigger-rule-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/ti_deps/deps/trigger_rule_dep.py
[ref-skip-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/models/skipmixin.py
[ref-sensor-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/sensors/base.py
[ref-pool-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/models/pool.py
[ref-interval-source]: https://github.com/apache/airflow/blob/2.10.5/airflow/timetables/interval.py
[ref-taskflow]: https://airflow.apache.org/docs/apache-airflow/2.10.5/tutorial/taskflow.html
[ref-connections]: https://airflow.apache.org/docs/apache-airflow/2.10.5/howto/connection.html
[ref-callbacks]: https://airflow.apache.org/docs/apache-airflow/2.10.5/administration-and-deployment/logging-monitoring/callbacks.html
[ref-datasets]: https://airflow.apache.org/docs/apache-airflow/2.10.5/authoring-and-scheduling/datasets.html
[ref-external]: https://airflow.apache.org/docs/apache-airflow/2.10.5/howto/operator/external_task_sensor.html
[ref-mapping]: https://airflow.apache.org/docs/apache-airflow/2.10.5/authoring-and-scheduling/dynamic-task-mapping.html
[ref-upgrade3]: https://airflow.apache.org/docs/apache-airflow/3.0.0/installation/upgrading_to_airflow3.html
[ref-public3]: https://airflow.apache.org/docs/apache-airflow/3.0.0/public-airflow-interface.html
[ref-sdk]: https://airflow.apache.org/docs/task-sdk/1.1.5/
[ref-timetable3]: https://airflow.apache.org/docs/apache-airflow/3.0.0/authoring-and-scheduling/timetable.html
[ref-backfill3]: https://airflow.apache.org/docs/apache-airflow/3.0.0/core-concepts/backfill.html
[ref-deadlines31]: https://airflow.apache.org/docs/apache-airflow/3.1.0/howto/deadline-alerts.html
[ref-argo-architecture]: https://argo-workflows.readthedocs.io/en/release-3.6/architecture/
[ref-argo-concepts]: https://argo-workflows.readthedocs.io/en/release-3.6/workflow-concepts/
[ref-prefect-workers]: https://www.prefect.io/docs/v3/concepts/workers
[ref-prefect-pools]: https://www.prefect.io/docs/v3/concepts/work-pools
