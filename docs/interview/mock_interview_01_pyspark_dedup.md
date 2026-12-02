# Booking.com Backend Engineer --- Mock Interview 01

## eBay PySpark Offline Deduplication Pipeline 复盘

> 本文整理本次 Mock Interview
> 中确认的项目事实、面试官问题、技术解析和英文回答。未确认的实现细节会明确标注，不把建议性方案写成已上线事实。

## 0. 项目背景与故事主线

### 项目是什么

你构建了一个基于 PySpark 的 metadata-driven offline deduplication
pipeline，运行在 BMS（基于 Airflow）上，面向 FESS 消费的
events。Pipeline 每天处理 100 多种 event，数据规模达到数十亿条。

不同 event 的数据量差异很大： - Sojourner：每天约 **2.4 billion
records**。 - OmsOrderConfirm、PurchaseOrderBuyComplete 等交易类
event：每天约 **4 million records**。

### 原来的问题

1.  不同团队分别维护自己的 Spark SQL 去重脚本，流程分散。
2.  缺少集中监控，通常需要检查 SQL 执行结果才能判断是否成功。
3.  缺少去重数量统计，无法清楚了解每种 event 的处理情况。
4.  FESS 消费 100 多种 event，但缺少清晰的覆盖情况视图。

### 你的解决方案

-   在 BMS 上构建统一的 PySpark Pipeline，每天执行离线去重。
-   收集每个 event 的执行状态和去重统计。
-   通过 email report 和 Kanban dashboard 提供可见性。
-   使用 metadata-driven 设计，避免为每种 event 单独维护硬编码配置。
-   目前覆盖 FESS 消费的全部相关 events。

### 一句话项目介绍

**中文：** 我构建了一个基于 PySpark 的 metadata-driven 离线去重
Pipeline，统一处理 FESS 消费的 100 多种
events。它每天处理数十亿条记录，并提供去重统计、执行监控和失败可见性，解决了原来各团队分散维护
SQL 脚本、缺少统一监控和数据统计的问题。

**English:**

> I built a metadata-driven PySpark offline deduplication pipeline to
> process more than 100 events consumed by FESS. It runs daily at a
> scale of billions of records and provides centralized execution
> statistics and monitoring. It replaced scattered, manually maintained
> Spark SQL scripts and gave us better visibility into event coverage,
> deduplication results, and failures.

------------------------------------------------------------------------

## 1. Project Overview

### Interviewer Question

**"Could you walk me through a project that you are particularly proud
of? What problem were you trying to solve, and what was your
contribution?"**

### 技术解析

推荐按四步回答：

1.  **Context**：项目是什么，服务谁。
2.  **Problem**：原有方案的具体问题。
3.  **Solution**：你做了什么。
4.  **Impact**：系统带来了什么改善。

重点不是"写了一个 Spark job"，而是把分散的 event 去重流程整合成统一的
metadata-driven 生产 Pipeline，并补齐统计和监控能力。

### 推荐英文回答

> I worked on a PySpark offline deduplication pipeline for events
> consumed by FESS.
>
> Previously, different teams maintained their own Spark SQL scripts for
> deduplication. The process was fragmented, and we didn't have
> centralized monitoring or a clear view of how many records were being
> deduplicated. We also lacked visibility into whether all the events
> consumed by FESS were covered.
>
> I built a centralized PySpark pipeline on BMS, which is based on
> Airflow. It runs daily, processes the events, collects deduplication
> statistics, and provides reports through email and a Kanban dashboard.
>
> I also made the pipeline metadata-driven, so it can retrieve event
> configurations centrally instead of requiring us to maintain separate
> processing logic for every event.
>
> As a result, the pipeline now covers all the events consumed by FESS
> and gives us much better visibility into execution status and
> deduplication results.

**表达提醒：** - `centralized pipeline`：集中式 Pipeline。 -
`metadata-driven`：由元数据驱动，而不是每种 event 都写一套固定逻辑。 -
`visibility`：可观测性、可见性。 - 说
`all the events consumed by FESS`，不要扩大成 eBay 的所有 events。

------------------------------------------------------------------------

## 2. Metadata-driven Architecture

### Interviewer Question

**"You mentioned that the pipeline is metadata-driven. Could you explain
how that works? What information do you store in the metadata, and how
does the pipeline use it?"**

### 技术解析

每个 event 有一条 metadata 配置，包含： - Raw event schema。 - Enriched
event schema。 - Enrichment logic（以 DSL 表达）。 - Consumer pool
configuration。 - Event name。 - Offline table name。 - 其他 event
处理所需配置。

Pipeline 的处理过程：

1.  调用 Event Metadata API，获取需要处理的 events 的 metadata。
2.  从 metadata 中获取 offline table name。
3.  使用 Hive SQL `DESCRIBE TABLE` 获取离线表 schema。
4.  根据 metadata 和表 schema 执行对应 event 的处理。

**重要区分：** Enrichment DSL 是 event enrichment
的上游配置，不要把它说成离线 deduplication 逻辑本身。本次 Mock 没有确认
DSL 被 Pipeline 用来执行去重。

### 新 event 接入流程

1.  配置 raw event consumer。
2.  定义 enriched event schema。
3.  编写 enrichment DSL。
4.  在 Rheos portal（Kafka cluster management UI）配置 enriched event
    topic 和 schema。
5.  Dry run。
6.  Staging test。
7.  Production onboarding。

### 推荐英文回答

> Each event has its own metadata entry. It contains information such as
> the raw event schema, the enriched event schema, the enrichment logic
> expressed in a DSL, consumer pool configuration, the event name, and
> the offline table name.
>
> When the pipeline starts, it calls the Event Metadata API to retrieve
> the metadata for the events it needs to process. It gets the offline
> table name from the metadata and then uses a Hive `DESCRIBE TABLE`
> query to retrieve the table schema.
>
> This allows the pipeline to process different events through a common
> framework instead of maintaining separate hard-coded configurations
> for each event.
>
> For a new event, we configure its raw consumer, define the enriched
> schema and enrichment DSL, configure the enriched topic and schema in
> the Rheos portal, and then go through dry-run, staging, and production
> onboarding.

### 可能追问

**"What happens if the metadata is missing or invalid?"**

本次 Mock
没有确认当前系统对此的具体处理方式，不要编造实现。可以将回答明确表述为设计思路：

> I would validate the required metadata before processing an event. If
> the configuration is missing or invalid, I would fail that event with
> a clear error message and record the failure, rather than allowing an
> invalid configuration to affect the whole batch.

------------------------------------------------------------------------

## 3. Failure Isolation and Retry

### Interviewer Question

**"What happens if one event fails during processing? Does it affect the
other events in the same batch? How do you recover from failures?"**

### 技术解析

实际机制分为两个层次。

**Event-level failure isolation** - 某个 event
处理失败时，将失败信息写入 offline statistics table。 -
然后继续处理下一个 event。 - 单个 event 的失败不会直接阻断其他 event。

**Job-level retry** - 如果 Spark job 因其他原因整体失败，BMS scheduler
能检测 job failure 并触发 retry。

**当前 retry 机制的限制（必须准确表达）** - 每个 event 的执行结果，无论
SUCCESS 还是 FAILED，都会写入 statistics table。 - Retry 时，只要
statistics table 中已经存在该 event 的记录，就会跳过该 event。 -
因此，当前机制不会自动重新处理已经记录为 FAILED 的 event。 - 失败 event
需要调查原因后手动 retry。

### 推荐英文回答

> We handle failures at two levels.
>
> At the event level, if processing one event fails, we record the
> failure information in the offline statistics table and continue with
> the next event. This prevents one event failure from blocking the
> entire batch.
>
> At the job level, if the Spark job fails for some other reason, BMS
> can detect the job failure and trigger a retry.
>
> There is one limitation in our current retry mechanism. We write a
> statistics record for every event execution, whether it succeeds or
> fails. During a retry, if a record already exists for an event, we
> skip it. So failed events are not automatically reprocessed by the
> current mechanism. We investigate those failures and retry them
> manually when necessary.

------------------------------------------------------------------------

## 4. Improving the Retry Mechanism

### Interviewer Question

**"How would you redesign the retry mechanism so that successful events
are skipped, but failed events can be retried automatically?"**

### 技术解析

当前逻辑是：

``` text
Statistics record exists
        |
        v
      Skip
```

问题是没有区分 SUCCESS 和 FAILED。

建议的状态模型：

``` text
PENDING
   |
   v
 RUNNING
   |
   +------> SUCCESS
   |
   +------> FAILED
                |
                v
             RUNNING
```

新的 retry 判断： - SUCCESS：跳过。 - FAILED：允许重新处理。 -
RUNNING：需要考虑并发执行和任务超时恢复。 - PENDING：正常执行。

还要考虑： 1. **Unique key**：明确 event、业务日期和执行批次的唯一标识。
2. **Idempotent output**：重复处理不能产生重复结果。 3. **Concurrency
control**：避免多个 worker 同时 retry 同一个 FAILED event。 4. **Attempt
history**：保留每次执行的状态和错误信息。

### 推荐英文回答

> I would make the retry mechanism status-aware instead of simply
> checking whether a record exists.
>
> For example, I would distinguish between SUCCESS, FAILED, and RUNNING
> states. If an event has already succeeded, we skip it. If it failed,
> we allow it to be retried. When a retry starts, its status changes to
> RUNNING, and after processing, it becomes either SUCCESS or FAILED.
>
> I would also make sure the output write is idempotent and add some
> concurrency control, so that the same event is not processed by
> multiple retry workers at the same time.
>
> This would make the retry process more reliable and easier to operate.

**记忆要点：** Retry logic = status-aware + idempotent output +
concurrency control。

------------------------------------------------------------------------

## 5. Idempotency and Partial Failure

### Interviewer Question

**"Suppose Spark successfully writes the deduplicated output, but the
job fails before updating the statistics table to SUCCESS. When the job
retries, how would you prevent duplicate output?"**

### 技术解析

这是典型的 **partial failure / dual-write consistency** 问题：

``` text
Step 1: Write deduplicated output  SUCCESS
Step 2: Update statistics to SUCCESS  FAILED
```

重试时，系统看到的状态可能仍然是
FAILED，但输出实际上已经写成功。因此不能只依赖 statistics table
判断输出是否写入成功。

**你提供的实际业务特点：** - Pipeline 只处理前一天产生的 events。 -
数据按日期分区。 -
相同日期、相同输入和相同去重逻辑，重复执行会得到相同的去重结果。

这有利于实现幂等重跑，但必须区分：

-   **Deterministic computation**：相同输入和逻辑得到相同结果。
-   **Idempotent write**：重复执行写入操作不会造成额外副作用。

如果输出使用
append，即使计算结果一样，也可能产生重复数据。你没有确认实际写入模式，因此不要声称当前系统已经使用
partition overwrite。

### 常见幂等写入方案

-   Overwrite 对应日期分区。
-   MERGE / UPSERT（取决于存储格式和系统支持）。
-   Staging + commit。
-   其他具备原子性或幂等语义的写入机制。

### 推荐英文回答

> Our pipeline processes events from the previous day, and the output is
> organized by date partitions.
>
> Since the input data and deduplication logic are deterministic,
> rerunning the same date with the same logic should produce the same
> result.
>
> However, deterministic computation alone is not enough. The output
> write operation must also be idempotent. For example, we could
> overwrite the corresponding date partition instead of appending the
> same records again.
>
> This way, even if the output write succeeds but the statistics update
> fails, rerunning the job would not create duplicate output.

### 一句高级概念

**At-least-once execution + idempotent processing = exactly-once
effect**

意思是 job
可能执行多次，但重复执行不会产生额外业务副作用。从业务结果看，可以达到
exactly-once effect。不要说成 Spark 一定只执行一次。

------------------------------------------------------------------------

## 6. Spark Performance Tuning

### Interviewer Question

**"Your pipeline processes more than 100 events every day. How did you
ensure that the Spark jobs could handle this workload efficiently? Did
you encounter any performance bottlenecks, and what optimizations did
you apply?"**

### 技术解析

实际 workload：

  Event                        Daily records
  -------------------------- ---------------
  Sojourner                    \~2.4 billion
  OmsOrderConfirm                \~4 million
  PurchaseOrderBuyComplete       \~4 million

你们使用的 Spark 配置： - Adaptive Query Execution（AQE）。 - Broadcast
join threshold：2 GB。 - Dynamic Allocation：20 到 200 executors。 -
`spark.dynamicAllocation.minExecutors = 20` -
`spark.dynamicAllocation.maxExecutors = 200`

你还确认： - 调优不是一次完成的。 - 通过 Spark UI 检查 task execution 和
executor utilization。 - 逐批将 events 加入 batch。 - 根据实际 workload
和运行表现逐步调整配置。 - 没有确认某个具体 bottleneck
或量化性能提升，因此不要虚构。

### Dynamic Allocation 基本原理

Spark Dynamic Allocation 会根据任务积压等调度信号申请更多
executor；持续空闲的 executor 则可能被释放。

-   `minExecutors = 20`：executor 数量下限。
-   `maxExecutors = 200`：executor 数量上限。

不要简单说它只根据 CPU 利用率自动扩容。Spark 的动态资源分配还涉及
scheduler backlog 和 executor idle timeout 等机制。

### 推荐英文回答

> One of the main challenges is that event sizes vary significantly. For
> example, the Sojourner event processes around 2.4 billion records per
> day, while some transaction events, such as OmsOrderConfirm and
> PurchaseOrderBuyComplete, process around 4 million records.
>
> To handle workloads of different scales, we tuned several Spark
> configurations. We enabled Adaptive Query Execution, adjusted the
> broadcast join threshold to 2 GB, and enabled Dynamic Allocation with
> a minimum of 20 and a maximum of 200 executors.
>
> This allows Spark to adjust the number of executors based on workload
> demand, rather than using a fixed resource allocation. We also tuned
> other configurations based on our workload characteristics.

------------------------------------------------------------------------

## 7. How Did You Determine the Spark Configuration?

### Interviewer Question

**"How did you determine that these configurations were appropriate? For
example, why did you choose a 2 GB broadcast join threshold, and how did
you know that increasing the number of executors actually improved
performance?"**

### 技术解析

你坦诚说明：你没有深入研究 Dynamic Allocation
内部的扩缩容算法。你的实际工作重点是监控 job 执行情况，并根据生产
workload 迭代调整参数。

实际提到的观察方式： - 使用 Spark UI 检查 task execution。 - 检查
executor utilization。 - 逐批增加 event。 -
根据实际执行表现逐步调整配置，而不是一开始就确定所有参数。

调优过程：

``` text
Add events incrementally
        |
        v
Run the batch
        |
        v
Inspect Spark UI
        |
        v
Observe task execution and executor utilization
        |
        v
Adjust configurations
        |
        v
Repeat until the workload is stable
```

### 推荐英文回答

> To be honest, I haven't looked deeply into the internal scaling
> algorithm of Spark Dynamic Allocation. My focus was more on monitoring
> the actual job execution and tuning the configuration based on
> production workloads.
>
> I regularly used Spark UI to monitor task execution, executor
> utilization, and job performance.
>
> The tuning process was incremental. We onboarded events into the batch
> gradually, monitored how the workload behaved, and adjusted the Spark
> configurations based on what we observed. We didn't try to determine
> all the optimal settings upfront.
>
> After several rounds of testing and tuning, we settled on the
> configuration, including dynamic allocation between 20 and 200
> executors.
>
> So our approach was mainly data-driven: monitor actual execution,
> identify potential bottlenecks, and tune the configuration
> iteratively.

### Spark UI 指标复习

  指标                         主要用途
  ---------------------------- -------------------------------------
  Stage duration               找出特别耗时的 stage
  Task duration distribution   观察是否少数 task 明显慢于其他 task
  Shuffle Read / Write         观察 shuffle 数据量和开销
  Executor activity            观察 executor 是否充分参与计算
  Failed tasks                 检查 task 是否反复失败

这些是可用于分析的指标；面试时只说自己实际观察过的指标。

------------------------------------------------------------------------

## 8. Data Skew and Deduplication Logic

### Interviewer Question

**"Since you mentioned that some events process billions of records
while others process only a few million, did you ever encounter data
skew or uneven task distribution? How would you identify and address
such a problem in Spark?"**

### 技术解析

你的实际回答： - 没有遇到严重的 data skew。 - 每种 event 都定义了自己的
dedupId。 - 例如 Sojourner 的 dedupId 由多个字段构成，其中包括 event
发生时的 timestamp。

**关键区别：dedupId 用于定义去重分组，不等于它本身就能解决 data skew。**

Data skew 指某些 key 对应的数据量远大于其他 key，导致少数 partition 或
task 需要处理更多数据。总数据量很大不代表一定有严重 skew；关键是 key
的分布。

### 你们的去重实现

你确认实际使用 **Spark SQL Window Function + ROW_NUMBER()**：

-   `PARTITION BY dedupId`
-   `ORDER BY event timestamp DESC`
-   保留 `ROW_NUMBER() = 1`

示意 SQL：

``` sql
SELECT *
FROM (
    SELECT *,
           ROW_NUMBER() OVER (
               PARTITION BY dedupId
               ORDER BY eventTimestamp DESC
           ) AS rn
    FROM events
) t
WHERE rn = 1;
```

### 执行过程

1.  按 dedupId 对记录分组。
2.  Spark 通常需要 shuffle，让相同 dedupId 的记录进入同一个物理
    partition。
3.  对组内记录按 event timestamp 倒序排序。
4.  通过 ROW_NUMBER 给记录编号。
5.  保留编号为 1 的记录，也就是 timestamp 最大的记录。

### 为什么可能发生 skew？

如果某一个 dedupId 对应的数据量特别大，它所在的物理 partition
可能特别大，造成某个 task 远慢于其他 task。

Window 操作涉及 shuffle 和排序，因此需要关注热点 key。

### 如何排查？

通过 Spark UI 观察： - Task duration 是否差异明显。 - 少量 task
是否耗时远高于中位数。 - Shuffle Read 是否在少数 task 上特别大。

如果发现少数 task 明显慢于其他 task，再进一步检查是否存在高频 dedupId。

### 推荐英文回答

> Actually, we didn't encounter any serious data skew in this pipeline.
>
> For deduplication, we use Spark SQL window functions with
> ROW_NUMBER(), partitioned by dedupId.
>
> The dedupId is defined based on the business characteristics of each
> event. For example, the Sojourner event uses several fields, including
> the event timestamp, to construct its dedupId.
>
> Within each group, we order records by event timestamp in descending
> order and keep the latest record.
>
> This operation involves shuffling and sorting, so data skew is
> something we need to be aware of. However, we didn't encounter any
> serious skew-related performance issues in our production workload.
>
> If I needed to investigate a potential issue, I would check the task
> duration distribution and shuffle metrics in Spark UI. If a small
> number of tasks took significantly longer than others, I would
> investigate whether certain deduplication keys had unusually high
> frequencies.

### 追问：为什么用 ROW_NUMBER，而不是 dropDuplicates？

-   `dropDuplicates()` 适合只要求保留任意一条记录的场景。
-   `ROW_NUMBER()` 可以通过排序明确指定保留哪条记录。
-   你们的规则是保留 event timestamp 最新的一条记录。

推荐英文回答：

> We use ROW_NUMBER() because we need control over which record to keep.
> In our case, we want to retain the record with the latest event
> timestamp for each dedupId.
>
> `dropDuplicates()` would be simpler if we only needed to keep an
> arbitrary record, but it doesn't express this ordering requirement as
> clearly.

**确定性提醒：** 如果同一个 dedupId 下有多条记录的 event timestamp
完全相同，单靠 timestamp
排序不能保证每次选择同一条记录。若业务要求确定性，可以增加稳定的次级排序字段，例如唯一
event ID，但前提是该字段真实存在且业务允许这样排序。

------------------------------------------------------------------------

## 9. 本次 Mock 核心知识清单

  ----------------------------------------------------------------------------------
  主题                                必须掌握的要点
  ----------------------------------- ----------------------------------------------
  Metadata-driven design              统一配置、Event Metadata API、Hive DESCRIBE
                                      TABLE

  Event onboarding                    Raw consumer、enriched schema、DSL、Rheos、dry
                                      run、staging、production

  Failure isolation                   单 event 失败记录状态并继续处理其他 event

  Job retry                           BMS 检测整体 job 失败并 retry

  Retry limitation                    当前有任何 event 记录就跳过，包括 FAILED；失败
                                      event 需人工 retry

  Retry redesign                      SUCCESS / FAILED / RUNNING 状态管理

  Idempotency                         相同输入和逻辑产生相同结果；写操作也必须幂等

  Spark AQE                           Adaptive Query Execution

  Dynamic Allocation                  minExecutors=20，maxExecutors=200

  Performance tuning                  Spark UI、task execution、executor
                                      utilization、渐进式调优

  Data skew                           热点 key、task duration 差异、shuffle metrics

  Window function                     PARTITION BY dedupId，ORDER BY event timestamp
                                      DESC，保留 rn=1
  ----------------------------------------------------------------------------------

------------------------------------------------------------------------

## 10. 英语表达：值得记住的句型

这些句型比背整篇答案更有用，可以在不同项目问题中复用。

### 介绍问题

-   "The main problem we were trying to solve was..."
-   "Previously, different teams maintained their own..."
-   "We didn't have centralized monitoring or visibility into..."

### 介绍设计

-   "The pipeline is metadata-driven."
-   "Instead of maintaining separate hard-coded configurations..."
-   "The pipeline retrieves the metadata through..."
-   "This allows us to process different events through a common
    framework."

### 解释故障处理

-   "We handle failures at two levels."
-   "A failure in one event doesn't block the entire batch."
-   "There is one limitation in our current retry mechanism..."
-   "Failed events need to be investigated and retried manually."

### 解释性能调优

-   "Event sizes vary significantly."
-   "We tuned the configuration based on actual production workloads."
-   "The tuning process was incremental."
-   "We monitored the workload and adjusted the configuration
    iteratively."

### 诚实处理不熟悉的问题

-   "I haven't looked deeply into the internal implementation."
-   "My focus was more on..."
-   "Based on what I observed in production..."
-   "I would investigate this by looking at..."

------------------------------------------------------------------------

## 11. 面试复盘：下一步应该改进什么

你在本次 Mock 中展示了扎实的项目经验，但真实 Coding Interview
后的反馈说明：**技术实现能力和技术表达能力是两个独立的面试维度。**

你反馈的 Coding Interview 情况： - 最后完成了算法题。 -
题目是普通暴力求解思路，加上酒店预订业务背景。 -
花了不少时间理解业务。 - 一开始比较紧张。 -
面试官反馈表达不够清楚，甚至中文表达也不够清楚。

因此，下一阶段不能只继续刷题，还要刻意练习问题理解和思路表达。

### A. Coding Interview：先澄清业务，再讲算法

1.  **Restate**：用自己的话复述问题。
2.  **Clarify**：确认输入、输出、约束和边界条件。
3.  **Example**：用一个小例子确认理解一致。
4.  **Approach**：先讲最直接、正确的解法。
5.  **Complexity**：说明时间和空间复杂度。
6.  **Implement**：边写边解释关键步骤。
7.  **Test**：用正常案例和 edge cases 验证。

酒店预订类业务题尤其要先弄清楚：业务实体、预订规则、时间区间、冲突条件和返回结果。不要急着猜算法。

### B. 技术项目面试：结论先行

建议采用：

**Conclusion → Reasoning → Example → Trade-off**

例如 data skew： - Conclusion：We didn't encounter serious data skew. -
Reasoning：We use event-specific deduplication keys. -
Example：Sojourner's dedupId is composed of several business fields. -
Investigation：I would inspect task duration and shuffle metrics if skew
appeared.

### C. 先把中文讲清楚，再转换成英文

如果中文都讲不清楚，直接背英文答案不能从根本上解决问题。

先用中文在 30 秒内讲清楚： - 问题是什么？ - 为什么这样设计？ -
核心机制是什么？ - 有什么限制？

然后再转换成英文。

### D. 控制回答长度

-   项目概览：1--2 分钟。
-   技术细节：45--90 秒。
-   简单追问：20--40 秒。
-   不熟悉的问题：先讲确定的事实，再说明推断或设计思路。

------------------------------------------------------------------------

## 12. 项目故事主线速记

``` text
Fragmented Spark SQL scripts
          |
          v
Lack of centralized monitoring
and deduplication visibility
          |
          v
Build a metadata-driven
PySpark pipeline on BMS
          |
          v
Process 100+ events daily
with event-specific metadata
          |
          v
ROW_NUMBER() over dedupId
ordered by event timestamp DESC
          |
          v
Collect statistics and isolate
event-level failures
          |
          v
Monitor through email reports
and Kanban dashboard
          |
          v
Iteratively tune Spark workload
using Spark UI and configurations
```

**这个项目最有价值的工程故事：**

我能够把一个分散、缺乏可观测性的生产数据处理流程，整合成一个统一、可配置、可监控，并能持续运行和迭代优化的
Pipeline。

------------------------------------------------------------------------

## 13. 最重要的事实校准（面试前再看一遍）

以下细节不要说错：

1.  当前 retry 逻辑：statistics table 只要有记录就跳过，FAILED
    也会跳过；失败 event 需要人工调查和 retry。
2.  Partial failure 的讨论中，partition overwrite
    是建议方案，不是已确认的当前实现。
3.  Event metadata 中的 enrichment DSL 是上游 enrichment 配置，不要说成
    deduplication DSL。
4.  Dynamic Allocation 的范围是 20--200 executors，分别对应 minExecutors
    和 maxExecutors。
5.  没有遇到严重 data skew，不要声称做过 key salting 或 skew
    remediation。
6.  去重逻辑是
    `ROW_NUMBER() OVER (PARTITION BY dedupId ORDER BY eventTimestamp DESC)`，保留最新
    timestamp 的记录。
7.  相同 timestamp 的 tie-breaking 规则尚未确认。
8.  没有确认具体性能瓶颈和量化优化收益，不要编造百分比或 benchmark。
