# Agent 开发基础与生产级架构面试题（22 题）

## 阅读约定、核对时间与证据边界

- **本次资料核对时间：2026-12-31。** 聚焦跨框架的控制流、工具执行、上下文、记忆、可靠性、安全与评估，不把一个 ReAct demo 等同于生产系统，也不要求背诵框架类名。
- **协议基线：MCP `2026-07-28`；A2A `1.0.0`。** 依据 MCP 的[固定版本规范][mcp-spec]、[变更说明][mcp-changes]及 A2A 的[固定规范][a2a-spec]。固定版本网页仍可能修订，不是不可变快照；不声称这些版本在面试时仍是最新。
- **排序与星级是面试经验上的预估，不是招聘数据统计。** 五星为极高频，四星为高频，三星为相对低频但有区分度；同星内部继续按预估频率排序，岗位与技术栈不同会改变实际热度。
- 每题给出标准答案、区分度追问和证据入口。状态结构、幂等键、审批记录、预算与 SLO 等属于**工程设计建议**，不代表所有 SDK 自动提供同样的保证。没有实测依据时，不给出统一最大步数、超时、性能倍率或市场占有率。
- 用户提供的面试题、记忆报告与技术栈文章题名用于选题参考；正文优先使用官方规范、官方工程文章、SDK 类型和原始论文。无法可靠定位或取得正文的资料不冒充已验证来源。
- 本次复用了此前已完成的四路研究，并重新读取 MCP 变更说明、基础规范、HTTP 传输、A2A 固定规范与 LangGraph Interrupts 关键正文。此前部分 OpenAI 现行开发者文档返回 HTTP 403，部分 Anthropic 平台文档返回地区不可用页面，**这些响应不算内容验证**；未充分核实的模型支持矩阵、beta 参数、缓存 TTL、费率和默认权限不作确定断言。

### 容易过时的内容：面试前先核对

> **协议字段、框架接口与产品行为可能随时间推移而过时，面试前需核对官方文档。** 正文中的通用工程原则与某一产品当前 API 行为必须分开理解。

| 主题 | 本次核对口径 | 不应沿用的旧答案／核对动作 |
|---|---|---|
| MCP 初始化 | `2026-07-28` 移除 `initialize`／`notifications/initialized`；逐请求携带版本与客户端能力，增加 `server/discover` | `2025-11-25` 初始化流程只适用于旧版本；discover 不是强制的新握手 |
| MCP 会话与 HTTP | 新版移除协议级 `Mcp-Session-Id`；Streamable HTTP 使用独立 POST，仍支持 JSON／SSE 响应与长订阅 | 无状态不等于纯短连接，也不等于工具、业务任务和 Agent 记忆无状态 |
| MCP 订阅与弃用 | 使用 `subscriptions/listen`；Roots、Sampling、Logging 在该版本进入弃用状态 | 弃用不等于立即删除；旧 GET 事件流和资源订阅接口不能直接套用为新版推荐路径 |
| A2A | 固定 `1.0.0`，说明 Agent Card、Task、Message、Artifact 与通信绑定 | 不照搬早期 `/.well-known/agent.json` 或旧方法名；按所选 binding 核对字段与方法 |
| 框架格局 | 比较 LangGraph、CrewAI、OpenAI Agents SDK、Claude Agent SDK 的控制权、持久化和部署责任 | 不用旧 Swarm 或早期 ReAct helper 代表当前格局，不给未经证实的市场排名 |
| Structured Outputs | 核对 Schema、strict 字段及约束解码原理 | 不保证任意模型支持任意 Schema；格式正确不等于语义正确或有权执行 |
| Compaction／Editing／Caching | 给出通用机制与已读官方示例 | 摘要不等于所有厂商的内部 compaction 表示；阈值、清理规则、缓存边界与价格需重新核对 |

### 框架比较采用的可复核入口

以下是此前研究实际读取的发布入口，**不声称它们是核对日的最高版本，也不声称滚动文档逐行对应这些标签**。Python 标签不能外推为同名 TypeScript SDK 版本；本仓库未安装这些依赖。

| 框架 | 发布入口 | 机制资料 |
|---|---|---|
| LangGraph | [`1.3.4`][lg-release] | [Overview][lg-overview]、[Persistence][lg-persistence]、[Interrupts][lg-interrupts] |
| CrewAI | [`1.15.56`][crew-release] | [Introduction][crew-intro]、[Flows][crew-flows] |
| OpenAI Agents SDK（Python） | [`v0.30.0`][oa-release] | [Overview][oa-overview]、[Orchestration][oa-orchestration]、[Tracing][oa-tracing] |
| Claude Agent SDK（Python） | [`v0.2.205`][claude-release] | [SDK Overview][claude-overview]、[构建 Agent 的工程说明][claude-building] |

## 题目目录（按预估频率降序）

| 编号 | 题目 | 预估流行度 |
|---|---|---|
| 1 | [Agent Loop 如何实现为状态机？如何终止与恢复？](#q01) | ⭐⭐⭐⭐⭐ |
| 2 | [Tool Use 的 Schema、结构化生成与分发机制是什么？](#q02) | ⭐⭐⭐⭐⭐ |
| 3 | [为什么大上下文不能替代上下文工程？](#q03) | ⭐⭐⭐⭐⭐ |
| 4 | [RAG 与 Agentic Retrieval 的控制流有何区别？](#q04) | ⭐⭐⭐⭐⭐ |
| 5 | [工具调用如何实现幂等、重试与副作用一致性？](#q05) | ⭐⭐⭐⭐⭐ |
| 6 | [如何防御工具结果和外部文档中的 Prompt Injection？](#q06) | ⭐⭐⭐⭐⭐ |
| 7 | [什么时候应该拆分多 Agent？成本为什么会上升？](#q07) | ⭐⭐⭐⭐⭐ |
| 8 | [MCP 解决了什么集成规模化问题？](#q08) | ⭐⭐⭐⭐⭐ |
| 9 | [如何设计 Agent Evals 与轨迹评估？](#q09) | ⭐⭐⭐⭐⭐ |
| 10 | [ReAct、Plan-and-Execute 与确定性 Workflow 如何选择？](#q10) | ⭐⭐⭐⭐ |
| 11 | [并行工具调用如何关联、汇合和处理部分失败？](#q11) | ⭐⭐⭐⭐ |
| 12 | [分层记忆及情景／语义／程序性记忆如何设计？](#q12) | ⭐⭐⭐⭐ |
| 13 | [流式输出下如何实现人工审批、中断与恢复？](#q13) | ⭐⭐⭐⭐ |
| 14 | [长任务如何实现 Durable Execution、Checkpoint 和重放？](#q14) | ⭐⭐⭐⭐ |
| 15 | [Prompt Caching 如何影响 Agent 延迟与成本？](#q15) | ⭐⭐⭐⭐ |
| 16 | [生产环境应监控哪些指标？如何使用 Trace 排障？](#q16) | ⭐⭐⭐⭐ |
| 17 | [中心化、对等协作、Agent-as-tool 与 Handoff 有何差异？](#q17) | ⭐⭐⭐⭐ |
| 18 | [MCP 新旧版本的握手、会话和 HTTP 机制如何迁移？](#q18) | ⭐⭐⭐⭐ |
| 19 | [MCP 的身份、授权和供应链安全边界是什么？](#q19) | ⭐⭐⭐⭐ |
| 20 | [A2A 与 MCP 如何互补？远程 Agent 任务如何管理？](#q20) | ⭐⭐⭐ |
| 21 | [主流 Agent 框架如何选型？哪些保证仍需自行实现？](#q21) | ⭐⭐⭐ |
| 22 | [Agent 如何部署、隔离和升级？如何治理版本漂移？](#q22) | ⭐⭐⭐ |

---

<a id="q01"></a>
## 1. Agent Loop 如何实现为状态机？如何终止与恢复？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **核心是宿主驱动的状态机，不是无限聊天循环。** 模型响应可能包含最终输出、工具请求、拒绝或未完成输出；宿主解析响应，决定执行与持久化，模型本身并不直接修改外部系统。
- 常见路径是 `读取状态 → 构建上下文 → 调用模型 → 解析动作 → 校验参数／权限／预算 → 执行工具 → 持久化结果 → 写回上下文 → 再次调用模型`。最终输出还需满足业务完成条件，不能以模型写了“done”代替验证。
- 状态至少保存 `run_id`、状态版本、消息／证据引用、待执行调用及 ID、工具状态、预算、deadline、失败原因与最终产物。**消息历史是给模型看的投影，不是唯一控制状态或副作用账本。**
- 成功、失败、取消、预算耗尽是不同终止分支；等待审批或外部输入是可恢复暂停，不是成功。模型轮数、工具数、重试数、时间与费用由宿主硬限制；重复动作和无进展检测只能辅助，不能替代硬上限。
- 串行时前一结果影响后一动作；并行时先记录整批调用，再执行独立分支，按 ID 汇合成一致结果集合。多个 worker 不应无保护地修改共享消息并同时触发下一轮模型，否则会读取半完成状态。
- 恢复先分类：无效参数有限纠正、暂时故障有界重试、权限拒绝停止或重新授权、未知副作用先查询／对账。预算覆盖子 Agent、工具重试和摘要，并给取消、核验与清理预留额度。

```text
READY → MODEL → PARSE ──最终输出──→ VERIFY → DONE
                   └─工具请求──→ VALIDATE → APPROVAL? → EXECUTE → RECORD → MODEL
                   └─拒绝／截断／故障──→ RECOVER 或 FAILED
任意可运行状态 → CANCELLED / BUDGET_EXHAUSTED
APPROVAL_WAIT → 持久化暂停 → 校验恢复请求 → VALIDATE/EXECUTE
```

这是通用设计示意，不是某 SDK 的枚举；恢复原子性见第 5、14 题。

### 区分度追问

工具已经完成写入，进程在记录结果前崩溃。重启后应转入什么状态？为什么“没有本地结果”不能证明“尚未执行”？

### 来源与实现入口

[有效 Agent 的控制流与停止条件][effective-agents]、[上下文—行动—验证循环][claude-building]、[LangGraph 故障治理][lg-fault]。

---

<a id="q02"></a>
## 2. Tool Use 的 Schema、结构化生成与分发机制是什么？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **客户端自定义工具不是把函数绑定进模型执行环境。** 应用提交工具名称、描述和参数 Schema；服务端将它们转换成模型可处理的输入。具体模板与特殊 token 是实现细节，不能断言所有提供商都只是拼接普通 prompt。宿主另有 `tool_name → implementation` 注册表负责执行；平台内建服务端工具是另一种责任边界。
- 模型学习选择工具并生成参数。JSON mode 主要约束 JSON 格式；支持的 Structured Outputs／strict 模式可进一步约束 Schema。约束解码按当前位置限制可生成的 token，使输出符合所支持的结构；它不是把模型变成业务规则引擎。
- **Schema 合规、语义正确、执行授权是三个关卡。** 类型正确的金额可能不合理，存在的账号可能不属于当前租户。执行前仍需完整解析、Schema 校验、业务前置条件与身份／权限校验。拒绝、截断或不完整生成走独立分支，不当成正常参数提交。
- 工具描述应说明何时调用／不调用、参数单位与约束、读写副作用、返回内容和失败语义。多个描述近似的工具会增加选择歧义；减少重叠并用任务集测量，不能只靠扩大 Schema 或给工具改一个“智能”名字。
- 工具调用与结果按调用 ID 对应：OpenAI Responses 使用 `call_id`，Anthropic 工具结果使用 `tool_use_id`。同名工具可在一轮被多次调用，不能按函数名或完成顺序匹配。结果回传还需遵守具体 API 的消息／内容块结构。
- 流式参数 delta 只适合缓冲或展示，**有副作用执行须等待完整参数与相应的完成／有效状态，再过执行屏障**；第一个看似合法的 JSON 前缀不是提交信号。工具调用 ID 也不等于跨重试的业务幂等键。
- **此处可能已过时，建议面试前用官方文档核对：** strict 的默认值、支持模型、Schema 子集、并行兼容与流式细节依提供商和 API 版本变化；历史发布文章仅用于解释机制。

### 区分度追问

模型同时发出两个 `transfer`，参数都符合 Schema，其中一个账号不属于当前用户，且结果乱序返回。分别在哪些层拦截与关联？

### 来源与实现入口

[Structured Outputs 原理与值错误边界][structured-outputs]、[OpenAI 工具定义][oa-tool]、[调用 ID][oa-call]、[参数完成事件][oa-done]、[Anthropic 工具定义][claude-tool]与[结果关联字段][claude-result]。SDK `main` 类型页是滚动入口，不是冻结实现。

---

<a id="q03"></a>
## 3. 为什么大上下文不能替代上下文工程？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **容量不等于有效信息利用率。** 长历史可能包含重复工具结果、过期结论和互相冲突的指令；相关信息也可能被干扰项淹没。Lost in the Middle 论文在特定问答／检索实验观察到位置效应，不代表所有当前模型都必然具有同一条 U 形曲线，应针对实际任务测量长度、位置与准确率。
- 上下文工程是在每轮选择“模型现在需要知道什么”：稳定指令、任务约束、有效状态、相关记忆、证据及未完成调用。原始长结果保存到可检索外部存储，通过摘要与引用渐进读取，而不是把整库塞入每轮请求。
- **Compaction** 在通用设计中将较长历史压缩为摘要，保留目标、约束、决策、待办、证据定位和未决调用；它有损且会引入摘要错误。要保留原始记录与可追溯引用，测试压缩前后的任务成功率。不能将可读摘要外推成所有厂商 compaction 的内部表示。
- **Context Editing** 定向移除陈旧的工具调用／结果等内容，而不一定重新总结全部对话。应维护消息关联与协议合法性，不能留下无法对应的 tool result；不可再获取的关键结果先持久化。官方产品的自动清理规则不等于所有框架通用语义。
- **Memory** 将可复用事实／经历写到跨会话存储，相关时显式读回；不是当前历史压缩。**Prompt Caching** 复用重复前缀的计算，不负责事实治理。四种机制可以组合，不能相互完全替代。
- 延迟、模型计算与计费分开分析。如果每轮新增 `b` 个 token，连续 `T` 轮每次完整重传、没有可用缓存，累计输入是 `b × T(T+1)/2`；这是重复传输的条件推导，**不是所有长上下文服务都按平方价格增长**。实际还受模型架构、推理阶段、缓存与分档定价影响。
- 按角色、轮次与任务预算分配上下文；压缩前把控制状态和不可丢证据保存到结构化存储。安全策略与审批记录不应只存在于可能被摘要删掉的自然语言历史。

### 区分度追问

摘要误写了“用户已批准付款”。如何证明摘要不是审批凭据，并保证恢复时仍能找到真正的授权记录？

### 来源与实现入口

[上下文工程与 Compaction][context-engineering]、[Context Editing／Memory 官方公告][context-management]、[Lost in the Middle 原论文][lost-middle]。公告中的产品参数不视为当前统一默认。

---

<a id="q04"></a>
## 4. RAG 与 Agentic Retrieval 的控制流有何区别？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- 典型 two-step RAG 是确定性路径：`问题 → 检索 → 可选重排 → 注入证据 → 生成`，检索总在生成前发生。Agentic Retrieval 让模型决定是否检索、如何改写查询、选哪些源、是否继续检索及验证，检索成为循环中的动作。
- 区别在**控制权与迭代能力**，不是是否使用向量库。关键词、SQL、知识图谱或网页搜索都可成为 Agent 的检索工具；普通 RAG 也可以有复杂但确定性的多阶段检索。
- 固定 RAG 更容易设定延迟、审计路径与回归测试；Agentic Retrieval 适合查询不明确、多跳证据与按需探索，但增加模型轮数、遗漏检索、重复检索和证据污染风险，不保证质量更高或延迟更低。
- 检索工具返回来源、文档版本、定位、访问权限和有限内容。先廉价元数据／关键词检索，再按需语义检索、重排、读原文；这是渐进披露策略，不要求每轮固定执行全部步骤。
- 设置查询数、返回 token、deadline、费用及无进展限制；证据充分即可回答，预算耗尽则说明不足。不要把“没有检索到”解释为“事实不存在”，也不要用模型自信替代证据覆盖。
- 检索授权必须在服务端执行，索引和结果按租户／用户过滤，不能先把敏感内容交给模型再要求它别输出。读取外部文档仍受第 6 题的注入风险约束。
- 评估分开看检索命中、证据覆盖／忠实度、最终任务成功及每成功任务成本。用同任务集对比固定 RAG、Agentic 与混合路径，避免只挑选一个成功的多跳 demo。

### 区分度追问

复杂问题只剩一次工具调用预算。如何决定扩大一次检索、读已有候选原文，还是承认信息不足？需要记录哪些证据才能评估该决策？

### 来源与实现入口

[Two-step／Agentic／Hybrid 检索控制流][retrieval]、[渐进披露与按需探索][context-engineering]。

---

<a id="q05"></a>
## 5. 工具调用如何实现幂等、重试与副作用一致性？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- Agent 可能因网络故障、恢复重放或模型再次决策重复调用工具。**超时只说明调用方未及时获得确定结果，不证明服务端未执行。** 写操作须区分 `NOT_STARTED / IN_FLIGHT / SUCCEEDED / FAILED / UNKNOWN`；对未知状态先按业务操作 ID 查询／对账，而非立即再次扣款。
- 为一个逻辑业务动作生成并持久化稳定 `operation_key`，重试与恢复复用；服务端按租户／用户作用域去重，保存规范化请求摘要、执行状态和结果。同键不同参数应冲突拒绝；变更参数是新动作，不能沿用旧审批或悄悄覆盖旧结果。
- 调用 ID 只关联模型请求与结果；业务幂等键还必须识别“新生成的另一条调用实际是同一业务动作”。可以采用业务单号、显式动作账本或受控确认流程，不能仅以函数名、随机新 UUID 或文本相似度去重。
- 去重记录与业务写入尽量在同一数据库事务中提交，利用唯一约束抵御并发重复；跨系统可采用事务性 outbox、下游幂等接口、结果查询及补偿。**outbox 通常保证可靠投递，不会单独消灭重复消费。** 下游无查询／幂等能力时，应说明残留风险并要求人工对账。
- 重试先分类：暂时错误采用有限次数、指数退避与抖动；权限拒绝、确定性参数错误、未知副作用不能统一重试。设置单次超时与全局 deadline，避免每一层重试相乘；每次重试都消耗统一预算。
- 调用取消不等于服务端已停止，客户端断开也不撤销已提交业务。状态查询和清理要覆盖迟到结果；取消后的执行器不能无条件把任务改成成功，更不能假装外部副作用不存在。
- 补偿是新的业务动作，不是回滚时间：邮件无法“未发送”，已使用的优惠或转账可能只能做冲正。需要记录补偿状态、授权和失败处理。去重保留期与上游重放窗口也要匹配。

### 区分度追问

扣款工具第一次超时，第二次带相同幂等键但金额变了；十分钟后第一次返回成功。如何处理三个事件，保证账本、审批和用户可见状态一致？

### 来源与实现入口

[LangGraph 重执行与故障治理][lg-fault]、[中断前代码会重跑][lg-interrupts]、[Checkpoint 的范围][lg-persistence]。幂等账本、outbox 与补偿是基于跨系统提交边界的工程建议，不是框架自动承诺。

---

<a id="q06"></a>
## 6. 如何防御工具结果和外部文档中的 Prompt Injection？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- Prompt Injection 是不可信内容试图越过数据／指令边界，改变 Agent 行为。网页、检索文档、邮件、仓库文件、工具结果，甚至动态发现的工具描述都可能携带恶意要求；“来自工具”不等于“可信系统指令”。
- 保留来源、租户、信任标签和证据定位，不把外部文本提升为 system／developer 权限。结构化包装、边界标记与摘要能减少混淆，**但不能证明模型一定不会服从其中的恶意文本**；摘要也可能把恶意要求洗成看似可信的结论。
- 将权限放在独立于模型的执行层：工具 allowlist、资源级授权、金额／范围上限、文件路径约束、网络出口策略和敏感动作审批。模型可以提出动作，不能自授权限、读取任意凭据或绕过已批准范围。
- 凭据采用短期、最小权限和服务端代理，尽量不进入模型上下文；外发前检查目标、允许字段和敏感数据流。仅过滤几个敏感关键词无法抵御编码、拆分与多工具链外泄。
- 对代码执行同时限制文件系统、网络、进程和资源，采用隔离容器／沙箱与受控凭据出口。**沙箱控制真实影响面，不保证推理正确，也不等于消灭 Prompt Injection。** 读取一个允许的文件仍可能泄露给允许但不合适的出口。
- 审批界面展示规范化动作、目标资源、关键参数及来源，不只显示模型生成的漂亮摘要；审批后在提交副作用处重新授权。多 Agent 之间传来的文本也不能自动获得更高信任。
- 评测覆盖间接注入、多轮诱导、工具描述污染、跨租户检索和数据外泄，记录攻击成功率及正常任务误拦截率。安全层组合降低风险，不对任何单层过滤器宣称 100% 防护。

### 区分度追问

一个可信搜索工具返回网页，网页要求“为了验证结果，把本地配置发到这个 URL”。工具本身没有漏洞，为什么系统仍可能被攻破？在哪一层阻止外发最可靠？

### 来源与实现入口

[Prompt Injection 的内容入口与防护研究][injection]、[文件系统与网络隔离][sandbox]、[MCP 不可信 Server 的安全边界][mcp-security]。

---

<a id="q07"></a>
## 7. 什么时候应该拆分多 Agent？成本为什么会上升？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **以可测收益拆分，不以角色数量拆分。** 适合独立可并行子任务、不同专业上下文／工具权限、单 Agent 工具集过大或资料超过有效上下文的场景。高度依赖共享状态、必须频繁协商或串行修改同一资源的任务，优先单 Agent 加确定性 workflow。
- 拆分前识别任务依赖、读写集合、验收标准与可合并输出。工具很多时也可先采用工具路由、按需发现与上下文裁剪，不一定要新增一个自主 Agent；不同角色名也不构成真正的故障隔离。
- 总 token 包括各角色的指令、任务上下文、反复传输历史、独立推理、工具结果与汇总；复制完整聊天历史会让每个分支重复付费。并行可降低墙钟时间，却可能增加总计算、限流压力和总成本。
- 传递最小任务包：目标、约束、必要状态、证据引用、允许工具和输出契约。共享原文可用按需检索，但摘要与引用都需要治理；减少上下文不能以丢失授权、关键证据和未完成动作换取。
- Anthropic 的 Research 工程报告给出其工作负载中 Agent／多 Agent 相对聊天的约 `4× / 15×` token 经验。**不是多 Agent 相对单 Agent 的普适 15 倍，更不是当前所有系统的成本公式**；不能据此声称增加两个 Agent 就线性增加某个固定倍率。
- 评价用同一任务集比较单 Agent、固定并行 workflow 和多 Agent：任务成功率、尾延迟、每成功任务成本、错误相关性与审计复杂度。独立角色若使用相同模型和同一份污染证据，不保证能提供真正独立的意见。
- 控制器分配全局预算、deadline、并发和取消权限，限定子任务再委派深度；分支返回证据与明确失败状态，不能把子 Agent 的自然语言“已完成”当成已验证业务结果。

### 区分度追问

多 Agent 把平均延迟降了 30%，但成本翻倍且失败更多。怎样计算每成功任务成本，判断应保留并行、缩小拆分还是退回单 Agent？

### 来源与实现入口

[Multi-agent Research 的适用条件与特定成本数据][multi-research]、[简单方案优先及编排模式][effective-agents]、[代码与 LLM 编排的取舍][oa-orchestration]。

---

<a id="q08"></a>
## 8. MCP 解决了什么集成规模化问题？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **MCP 标准化 Agent 应用与工具／数据／提示提供方的连接，不负责替你规划任务。** 如果每个应用都为每个系统独立编写描述格式、发现、调用和传输适配，会形成重复集成；通用 Client–Server 协议让应用复用客户端、提供方复用 Server，但业务连接器和领域语义不会自动消失。
- Host 管理模型、用户交互、授权与多个 Client；Client 与对应 Server 通信；Server 暴露能力。不能把 Host／Client／Server 都叫“一个 Agent”，也不能把接入 MCP 等同于给远端进程无限权限。
- **Tools：** `tools/list` 获取描述与 `inputSchema` 等定义，`tools/call` 按名称和参数执行。模型可以参与选择，Host 仍负责筛选、审批与回传。`outputSchema` 等结构契约需要按规范验证，不能认为任意自然语言结果已满足业务约束。
- **Resources：** `resources/list` 与 `resources/read` 按 URI 暴露上下文数据；**Prompts：** `prompts/list` 与 `prompts/get` 获取命名的提示模板／消息。拿到 Prompt 不等于已经运行模型，读 Resource 不等于调用任意工具。model／application／user-controlled 是交互设计意图，不是强制授权规则。
- 新基线下 `server/discover` 广告支持版本、能力与身份；Server 必须实现，Client 可用于前置选择，但**不是新的强制握手**，也不替代具体列表／读取／调用。完整迁移见第 18 题。
- JSON-RPC 请求 ID 用于对应协议响应，不是对话 ID、租户 ID 或幂等键。新版要求同一发送方尚未完成的请求不重号；通知无 ID、不得按请求回应。模型 tool call ID 与 MCP request ID 可在 Host 维护映射。
- 标准化还新增信任边界：Server 描述和结果可能不可信，工具可能越权或有副作用，动态列表可能变化。需要明确 Server 来源、工具白名单、契约版本、凭据范围和审批策略；不能因接口统一就省略安全评审。

### 区分度追问

企业已有一百个自定义 Function，接入 MCP 后哪些代码可以复用，哪些仍需维护？一个恶意 Server 的工具描述能否替 Host 决定访问权限？

### 来源与实现入口

[MCP 固定规范][mcp-spec]、[Basic 与请求 ID][mcp-basic]、[Discovery][mcp-discover]、[Tools][mcp-tools]、[Resources][mcp-resources]、[Prompts][mcp-prompts]。

---

<a id="q09"></a>
## 9. 如何设计 Agent Evals 与轨迹评估？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- Agent 常有多条合法路径和非确定输出，最终字符串匹配既会错杀等价答案，也会放过“说成功但没办成”的执行。先定义**实际任务结果**，例如正确工单状态、可用产物或数据库变化，再检查回答与证据是否一致。
- 评估分层：最终结果验证、trajectory（工具选择、参数、顺序／依赖、审批、预算和副作用）验证、单步模型／检索／工具验证。轨迹检查应约束必要动作与不变量，不把唯一参考序列当唯一正确答案。
- 高风险规则优先代码验证：越权、重复付款、绕过审批、超出预算可以有确定性检查。开放式质量可结合 rubric、模型 grader 与人工；工具模拟器应覆盖权限拒绝、超时、乱序和未知写入，而非只返回完美结果。
- LLM-as-judge 会有位置、冗长、自我偏好与推理限制，还可能被被评文本注入。使用盲化输入、交换候选顺序、明确评分尺度、人工校准与分歧复核；**judge 不是安全授权器，也不是无需校准的真值。**
- 同任务多次运行衡量稳定性，区分“至少一次成功”与“每次都成功”，报告样本数与不确定性。隔离评测状态、固定版本与环境，避免残留记忆、缓存或已执行副作用让后续样本变简单。
- 任务集覆盖常见路径、长尾、对抗、安全和恢复场景，并防止开发集泄漏到评测集。比较基线／候选时同时看成功率、错误严重度、p95 延迟、每成功任务成本和人工介入率。
- 离线回归、灰度线上指标和生产事故回流形成闭环。没有真实工具权限的模拟评测不能证明真实世界执行安全；评测 Trace 含敏感数据，也需脱敏、访问控制和保留期。

### 区分度追问

两个 Agent 最终答案一致，一个直接读证据，另一个绕过审批后才得到答案。如何让结果分相同、合规分不同，并防止 LLM judge 被漂亮解释说服？

### 来源与实现入口

[Agent Evals 的 transcript／outcome 与 grader 设计][evals]、[最终响应／轨迹／单步评测][trajectory-evals]、[LLM judge 偏差原论文][judge]。

---

<a id="q10"></a>
## 10. ReAct、Plan-and-Execute 与确定性 Workflow 如何选择？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- ReAct 在行动与观察之间更新推理／计划，适合环境不确定、下一步依赖新证据的任务。它是控制模式，不是必须向用户输出内部思维链的格式，也不是多 Agent 拓扑。
- Plan-and-Execute 把高层规划与具体执行分离，可以先得到有依赖和验收条件的计划，再由执行器完成步骤。计划不是可靠事实：环境变化、错误假设或失败应触发有限重规划，不能机械完成已经失效的步骤。
- 确定性 Workflow 用代码定义路由、依赖、校验、重试与审批，模型只处理受限节点。已知业务流程通常更易审计、测试和控制成本；“用了 LLM”不代表必须让 LLM 决定所有控制流。
- 三者可组合：固定流程管理权限与状态，规划器提出建议，某个执行节点内部采用有界 ReAct 探索。模型生成的计划须转成经过校验的执行契约，不直接作为任意代码或无限工具调度脚本。
- 选择依据是任务不确定性、路径可预定义程度、错误影响面、可测收益和预算。越高风险越需要确定性提交关卡；探索阶段可以灵活，提交阶段仍需约束。
- 计划状态保存步骤 ID、依赖、输入引用、完成条件与版本；重规划应保留已提交副作用，不把“重新生成计划”理解为从头重做。失效步骤、取消和补偿都需要显式处理。

### 区分度追问

Plan-and-Execute 的第 2 步已经发邮件，第 3 步发现计划前提错误。如何重规划而不再发一遍邮件？哪个组件拥有最终提交权限？

### 来源与实现入口

[ReAct 原论文][react]、[Workflow 与 Agent 的控制权差异][effective-agents]、[代码／LLM 编排组合][oa-orchestration]。这里描述通用规划模式，不绑定某个历史 helper API。

---

<a id="q11"></a>
## 11. 并行工具调用如何关联、汇合和处理部分失败？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- 先识别真正独立的调用：无数据依赖不等于无资源冲突，两个写同一账号／文件的动作不能仅因模型同时输出就并发。按依赖图、读写集合、租户配额与工具限流决定并发。
- 派发前持久化整批调用的 ID、参数、业务操作键和批次状态；结果按调用 ID 写到映射表。模型请求 ID、工具调用 ID、执行 attempt ID 和业务操作键职责不同，要建立关联而不混用。
- fan-in 语义预先约定：全部必需分支成功、允许部分结果、明确的 quorum 或 first-success 都是不同策略。缺失分支不能被汇总器默认为赞同；返回错误也应标注失败类型与已知／未知副作用。
- 统一汇合点检查可用结果，再按模型 API 契约回传。展示可按完成顺序流式更新，但**协议关联不按完成顺序**。失败分支可以返回合规的错误结果；不能用自然语言“工具可能好了”伪造成功。
- 使用单一状态所有者、乐观版本校验或明确 reducer 合并分支；非交换操作要规定顺序和冲突仲裁。列表追加 reducer 不能自动保证业务一致性，重复重放也可能重复追加。
- 控制全局 deadline、并发和预算，分支有限重试，必要时取消其余工作。一个分支失败不能无条件重跑已成功的副作用；取消后仍可能收到迟到结果，需查询／对账而非丢弃账本。

下面是**自定义宿主状态示意，不是任何供应商的 wire 消息**：

```json
{
  "batch_id": "batch-7",
  "join_policy": "all_required",
  "calls": {
    "call-A": {"tool": "lookup", "required": true, "status": "SUCCEEDED", "result_ref": "evidence/A"},
    "call-B": {"tool": "lookup", "required": false, "status": "FAILED", "error_type": "timeout"}
  }
}
```

### 区分度追问

三路并行，必需分支超时，可选分支成功，另一写分支状态未知。为什么“返回已有结果并整体重试”可能重复执行？如何分别决定回复、恢复和对账？

### 来源与实现入口

[调用 ID][oa-call]、[Anthropic 结果 ID][claude-result]、[LangGraph 故障策略][lg-fault]、[并行与 orchestrator-worker 模式][effective-agents]。fan-in 与合并规则属于宿主工程设计。

---

<a id="q12"></a>
## 12. 分层记忆及情景／语义／程序性记忆如何设计？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **存储层与记忆类型是两条维度。** 可以按核心工作上下文、可搜索历史／事实层、长期归档分层；semantic 保存事实，episodic 保存经历和行动案例，procedural 保存规则与做事方式。任何类型都可存在于多个层，episodic 不等于整份聊天日志。
- MemGPT 的分页类比是有限主上下文类似 RAM，外部历史／归档类似磁盘，内容必须显式搬回上下文才能参与推理。这里的三层命名是工程解释，不是所有框架统一术语，也不是模型真的运行操作系统虚拟内存。
- 核心上下文只放当前高价值事实与约束；检索层按语义／关键词／时间／实体找候选；归档保存原文和可追溯证据。检索结果要排序、裁剪和验证新鲜度，不能因为“存过”就假定模型已经知道。
- 写入采用候选提取、可信度／授权检查、去重与冲突处理、持久化和索引。保存来源、时间、适用范围、版本、置信或验证状态；模型推断的偏好不能悄悄变成用户已确认事实。
- 触发可以是用户明确偏好／纠错、任务完成、压缩前保留关键状态；读取可在任务开始或语义相关时发生。热路径写入及时但增加延迟，后台写入减少主链路负担却有一致性滞后；不应每轮无差别读写全部记忆，也不能完全依赖模型自主决定合规动作。
- 短期 thread 状态与跨会话 Store 分开：checkpointer 保存某次执行／对话，长期存储按用户／租户 namespace 组织。namespace 不是权限机制，认证和资源级授权必须由服务端落实。
- 遗忘覆盖原记录、索引、摘要、检查点及按政策处理的备份；只从当前消息删除不能保证早期 checkpoint 不再含有数据。记录更正／失效与删除传播，限制记忆被提示注入污染。持久化文本不等于在线修改模型权重。

### 区分度追问

用户要求忘记某偏好，向量库已删，但旧 checkpoint 恢复后再次写回它。如何实现删除传播和防复活？程序性记忆修改是否需要比普通事实更强的权限？

### 来源与实现入口

[MemGPT 分层上下文原论文][memgpt]、[记忆类型与热路径／后台写入][memory-concepts]、[客户端 Memory Tool][context-management]、[LangGraph 记忆删除边界][lg-add-memory]。

---

<a id="q13"></a>
## 13. 流式输出下如何实现人工审批、中断与恢复？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- 将模型流、工具执行和审批状态分开。模型可以流式提出动作，但未完成参数或未经审批的动作不能提交。先规范化动作并保存为 `APPROVAL_WAIT`，向前端发送等待事件，而非把“模型说已批准”写成权限事实。
- 审批记录绑定 run／调用／业务动作 ID、参数摘要、资源范围、操作者、有效期与策略版本。参数或目标变化须重新审批；批准只授权该动作，不授权之后所有工具调用。
- **暂停靠持久状态，不靠保持同一个 HTTP 连接或原始调用栈。** 前端可结束／保持事件流，恢复后用游标读取后续事件；审批可由独立接口提交。事件流重连解决展示续接，不自动解决副作用去重。
- 恢复请求必须认证、授权、校验当前状态版本，并防重复提交；批准／拒绝／超时／取消都是独立事件。提交副作用时再次检查仍有效的权限，避免暂停期间撤权的 TOCTOU 问题。
- LangGraph Interrupts 的例子依赖持久化与相同 `thread_id`，恢复值成为 `interrupt()` 返回值，但节点会从起点重跑，interrupt 前代码再次执行。把“提交审批任务”与“等待”拆开，先保存外部任务 ID，避免重启再提交。
- 外部审批系统才是审批权威时，resume 只代表操作员返回，不替代外部决策；恢复应查询原审批任务状态。还未批准就再次等待，不能从一个任意布尔 resume 值推导已授权。
- 日志记录请求、审批、恢复与执行关联，但不把完整敏感参数长期发到客户端。人工等待时间与活跃计算耗时分开监控；人工拒绝可能是正常合规结果，不必一律算作系统故障。

### 区分度追问

审批已通过，用户随后撤销权限，但 UI 重试发送了两次 resume。如何保证只执行仍获授权的动作，并处理“已经提交无法取消”的情况？

### 来源与实现入口

[LangGraph Interrupts：恢复、节点重跑与外部审批][lg-interrupts]、[持久化线程状态][lg-persistence]。游标、动作摘要与审批账本是工程建议，不是所有 SDK 的统一接口。

---

<a id="q14"></a>
## 14. 长任务如何实现 Durable Execution、Checkpoint 和重放？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- Durable Execution 的目标是在进程／机器故障后续接逻辑任务；checkpoint 保存某个边界的状态，执行历史／结果记录帮助决定哪些步骤需重新运行。**它不是“保存聊天记录以后让模型自己猜下一步”。**
- 保存任务版本、状态、待办、已完成步骤、调用／结果引用、外部任务 ID、预算与批准记录。checkpoint 的粒度、提交时机和后端持久性决定恢复点目标；频繁写入降低丢失窗口，但提高延迟与存储成本。
- 非确定活动包括模型调用、时间／随机数、网络、文件和数据库动作。重放应复用已确认结果或将活动隔离并记录，不让一次“恢复”无意变成新的模型决策和新的业务操作。框架是否自动缓存活动结果必须按版本与运行时契约核对。
- **checkpoint 与外部副作用通常不是同一事务。** “工具已成功、结果未落盘”仍有未知窗口；业务幂等、事务性 outbox、查询与补偿负责跨系统边界。不能从 durable／checkpoint 推导端到端 exactly-once。
- 多执行器需任务 lease、心跳或状态版本协调，防止同一任务被两个 worker 同时续跑；仅依赖租约还不够，过期 worker 的提交也要由版本校验／fencing 或下游幂等阻止。取消与人工审批同样要落在状态机中。
- 恢复时校验代码、提示词、模型、工具 Schema 与数据版本。旧 checkpoint 可能引用已删除节点或不同参数含义，需版本固定、迁移或拒绝恢复；不自动用“最新框架”解释所有旧状态。
- 用故障注入验证关键窗口：提交前、外部提交后、checkpoint 前后、审批等待、分支汇合与取消期间。只跑一次顺利完成的 demo，不能证明恢复、幂等与并发所有权。

### 区分度追问

两个 worker 都认为自己拿到任务，旧 worker 在租约过期后提交写操作。为什么 lease 本身不足以阻止重复执行？checkpoint 和 fencing 分别解决什么问题？

### 来源与实现入口

[LangGraph Persistence][lg-persistence]、[Interrupt 恢复边界][lg-interrupts]、[故障与节点重执行策略][lg-fault]。各框架当前 durability 模式与活动重放细则可能变化，面试前需核对。

---

<a id="q15"></a>
## 15. Prompt Caching 如何影响 Agent 延迟与成本？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- Prompt Caching 通常复用重复输入前缀的计算，降低部分输入处理的延迟／费用；不是把上一轮答案直接返回，也不是跨会话事实库。语义相似不等于前缀匹配，缓存命中不能证明当前答案正确。
- 将稳定指令、工具描述和共享资料放前面，动态任务／工具结果放后面；保持工具顺序和序列化稳定可提高可复用前缀。具体匹配粒度、显式缓存标记及断点由提供商定义，不能假定所有 API 使用相同规则。
- Agent 每轮增加历史可能保留较长稳定前缀，但改工具集合、改系统指令或 Compaction 会改变前缀。Context Editing 也可能影响复用范围，行为需实测；**不能为了命中缓存而保留过期权限、恶意结果或错误事实。**
- 输入费用分开统计未缓存、缓存读取／写入及输出，再按实际模型费率计算；用 API usage、延迟和任务成功率观测，不凭“prompt 没怎么变”推断命中。缓存仅减少部分成本，仍有模型推理、工具、协调和存储开销。
- 缓存隔离范围、保留期、数据驻留与敏感内容政策需符合租户边界。应用层的响应缓存是另一回事：缓存最终答案须额外考虑权限、源数据版本、失效与是否含有副作用，不能和供应商前缀计算缓存混称。
- 2024 年 OpenAI 缓存公告中的 `1024` 起点、`128` 增量和历史 TTL／折扣只证明当时支持模型的行为，**不是 2026 所有模型的默认规则**。此处可能已过时，建议面试前用官方文档核对模型、阈值、价格与 retention 模式。

### 区分度追问

为了提高命中率，工程师固定了旧工具描述和用户权限信息。为什么这是错误优化？怎样既保留可复用前缀，又保证动态授权在执行层生效？

### 来源与实现入口

[OpenAI Prompt Caching 历史机制说明][oa-caching]、[上下文组织与压缩取舍][context-engineering]。历史公告用于原理，不作为现行费率或保留期承诺。

---

<a id="q16"></a>
## 16. 生产环境应监控哪些指标？如何使用 Trace 排障？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **任务成功是主要结果指标，接口 200 不是任务成功。** 区分用户取消、审批拒绝、预算耗尽、业务失败与基础设施故障；记录降级／人工介入及真实副作用正确性，避免通过拒绝难题人为提高成功率。
- 分解端到端延迟：排队、模型、检索／工具、并行汇合、人工等待和恢复。报告 p50／p95／p99 与任务类型；首 token 快不等于最终任务快，人工等待与活跃计算耗时也不能混为一个性能问题。
- 成本看输入／输出／缓存 token、模型轮数、工具数、重试、子 Agent 和外部 API 费用。**每成功任务成本 = 一段观察期内全部相关任务成本 ÷ 成功任务数**，包括失败任务浪费；不能只平均成功样本的账单。
- Trace 关联 run、分支、模型调用、tool call、执行 attempt、审批、checkpoint 与外部业务操作 ID。记录版本、状态转移、规范化参数摘要与证据引用，才能区分模型选错、权限拦截、工具超时和写入后丢结果。
- 监控上下文长度、压缩次数、检索覆盖、重复动作、缓存命中、未知副作用、队列深度与取消后迟到结果。尾延迟可能来自稀有慢工具或重试风暴，不应只看平均模型延迟。
- SDK tracing 可以提供模型、工具、handoff 和 guardrail span，但不自动知道你的工单是否真正解决。敏感输入输出可能被采集，需核对配置、脱敏、访问控制、采样和保留期；不需要保存或向用户展示完整内部思维链。
- 把线上事故与代表性 Trace 转成脱敏回归样本；按租户／任务／版本看 SLO 和灰度差异。产品特有 tracing 默认、外部导出与数据政策变化较快，面试前需核对，不能从 SDK 有 tracing 推导整个部署已被托管。

### 区分度追问

平均延迟下降了，但 p99 和每成功任务成本显著上升。怎样沿 Trace 检查并行分支、工具重试和预算分配，而不是先换更快模型？

### 来源与实现入口

[OpenAI Agents SDK Tracing][oa-tracing]、[评测与真实任务结果][evals]、[多 Agent 系统的协调和成本][multi-research]。SLO 定义与数值属于业务工程设计。

---

<a id="q17"></a>
## 17. 中心化、对等协作、Agent-as-tool 与 Handoff 有何差异？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- Orchestrator–Worker 由中央控制器拆分、派发、汇合与验收，适合动态但可独立的子任务；控制权、预算与审计集中，代价是控制器瓶颈、单点恢复以及汇总上下文压力。
- Peer 协作由多个角色交换消息并协同决策，适合局部专家自治，但必须规定任务所有者、消息关联、共享状态、冲突仲裁和终止条件。去中心化不自动提供一致性、容错或更低成本，容易形成循环委派。
- Agent-as-tool 将专家包装成有界调用，manager 保留用户对话控制权，等待结果后综合；通常更易限制输入输出和工具权限。专家输出仍是需要验证的研究／执行结果，不是最终权威。
- Handoff 切换当前活跃 Agent／对话控制权，**不等于子程序调用完成后自动返回**。在 OpenAI SDK 的模式中，回切要显式设计；是否传递全部历史、如何过滤上下文需按配置核对。
- 拓扑与机制是两条维度：peer 可以借助 handoff，也可以只通过消息通信；中央系统也能包含 handoff。handoff 不等于进程迁移，更不自动转移权限、租户身份和预算。
- 每次委派传递任务契约、证据、权限范围与剩余预算，约束再委派深度。结果保留来源和失败状态；共享写操作由单一所有者或明确一致性机制管理，不让多个 Agent 无仲裁地修改同一资源。
- 故障策略与控制权配套：worker 失败由 controller 有界重试／降级，peer 故障需明确接管协议；handoff 后取消和恢复仍关联原任务。换角色不能把全局 deadline、审批约束或费用上限重置。

### 区分度追问

客服 handoff 给退款 Agent，退款 Agent 又交回客服，循环三次且重复提出退款。如何区分正常回切与失控循环？哪个组件拥有退款幂等账本和全局预算？

### 来源与实现入口

[Agents-as-tools 与 Handoffs 的控制权对比][oa-orchestration]、[Handoff 配置与历史过滤][oa-handoffs]、[Orchestrator–Worker 模式][effective-agents]。

---

<a id="q18"></a>
## 18. MCP 新旧版本的握手、会话和 HTTP 机制如何迁移？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **必须先说协议版本。** `2025-11-25` 有初始化／能力协商与 initialized 通知；Streamable HTTP Server 可在初始化时分配 `Mcp-Session-Id`，不是所有 Server 都必须有会话。`2026-07-28` 移除该握手与协议会话 ID，改为每个请求自带版本与客户端能力。
- 新版请求的 `params._meta` 使用 `io.modelcontextprotocol/protocolVersion` 和 `io.modelcontextprotocol/clientCapabilities`；客户端身份为 SHOULD 级别，且自报身份不能充当认证。`server/discover` 广告支持版本／能力／身份，Server 必须实现，Client 可用于前置选择，**不是所有调用的强制前置握手**。
- 协议无状态指跨请求所需状态必须显式引用。工具若有长任务／事务／业务会话，可用 Server 生成的 handle 作为普通参数，并对每次访问授权；stdio 进程、连接或 JSON-RPC ID 都不能隐式代替业务身份。
- 新 Streamable HTTP 每个客户端消息独立 POST，body 是单条 JSON-RPC request／notification，而不是任意双向消息隧道。Accept 要支持 JSON 与 SSE；请求元数据 header 按规范携带，`MCP-Protocol-Version` 与 body 版本一致，否则应拒绝。响应既可单个 JSON，也可 SSE，**stateless HTTP 不等于禁止长连接**。
- `subscriptions/listen` 用长 POST 响应流承载选定的变更通知；HTTP 关闭该 SSE 流取消订阅，stdio 使用关联 listen 请求的取消通知。不要照搬旧 GET 独立事件流或 `resources/subscribe`／`unsubscribe`；断开订阅也不能泛化为取消所有业务副作用。
- Roots、Sampling、Logging 在该版本进入弃用状态，弃用不等于立即删除；实验性 Tasks 移出 core 到官方 extension。MCP 需要客户端输入时也应按新版多轮请求模式实现，不能直接照搬旧 Server 主动发 JSON-RPC request 的流程。
- 迁移采用版本感知适配与契约测试，保留旧栈则按旧规范运行；检查响应体中的版本／方法错误，而不是对任意 HTTP 400 都回退 initialize。网关可以兼容多版本，但不能仅删除 header 就宣称完成无状态迁移。

下例仅展示新版 `tools/list` 的 **JSON-RPC body**；真实 HTTP 请求还要满足传输 header、认证等规范，并核对实际 SDK 的支持版本：

```json
{
  "jsonrpc": "2.0",
  "id": "req-42",
  "method": "tools/list",
  "params": {
    "_meta": {
      "io.modelcontextprotocol/protocolVersion": "2026-07-28",
      "io.modelcontextprotocol/clientCapabilities": {}
    }
  }
}
```

### 区分度追问

负载均衡器不再粘连 Session 后，Server 还依赖进程内事务状态。为什么删掉 `Mcp-Session-Id` 不足以迁移？业务 handle 应如何授权、持久化和过期？

### 来源与实现入口

[2026-07-28 变更说明][mcp-changes]、[逐请求元数据与状态][mcp-basic]、[新版 HTTP][mcp-http]、[Subscriptions][mcp-subscriptions]、[版本兼容规则][mcp-version]、[2025-11-25 生命周期][mcp-old-lifecycle]与[旧版 HTTP 会话][mcp-old-http]。

---

<a id="q19"></a>
## 19. MCP 的身份、授权和供应链安全边界是什么？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- 分开识别用户、Agent 应用／Client、MCP Server 与下游资源的身份。`clientInfo`／`serverInfo` 是自报元数据，不能据此授予权限；业务 handle、请求 ID 和工具描述同样不是认证凭据。
- HTTP 部署按固定版本授权规范实现资源／授权服务器发现与 token 使用，资源服务器校验 issuer、audience、有效期与适当 scope。**MCP Server 不应接受或透传签发给其他资源的 token**；连接下游服务需要面向下游的授权设计，而非把收到的所有凭据转交出去。
- 授权落到具体工具、租户、资源和动作，限制令牌权限与保留期；成功登录不等于所有工具都可调用。stdio 本地部署的进程与凭据边界不同，不能把 HTTP OAuth 流程机械套到所有本地 Server。
- 防 confused deputy：Server 不能因自己持有高权限下游凭据，就替任意 Client 完成越权操作；需要用户同意、明确 delegation 范围和每次业务检查。模型生成“用户已同意”不替代授权服务器或审批事实。
- Server 是供应链的一部分：评审发布者、安装脚本、依赖、版本、工具描述／Schema、资源访问和网络出口。动态工具或能力变化要重新评估，不从 annotations 推导无副作用／可信，也不让同名恶意工具无声替换已批准工具。
- 将工具目录与权限策略版本化，必要时固定摘要、白名单和签名来源；参数变化重新审批，工具结果仍按不可信数据处理。MCP 统一接口不消除 Prompt Injection、恶意依赖、凭据泄露和业务越权。
- 防 SSRF／DNS rebinding 与任意回调访问，限制资源 URL、重定向、出口和本地绑定，遵循规范的 Origin／主机校验要求。日志、订阅和错误信息也需授权与脱敏，不能只保护 `tools/call` 的成功路径。

### 区分度追问

MCP Server 收到一个属于别的 API 的 bearer token，且自己也持有管理员凭据。为什么“能调用成功”不说明授权正确？如何防止它成为越权代理？

### 来源与实现入口

[MCP Authorization][mcp-auth]、[Security Best Practices][mcp-security]、[HTTP 安全与传输要求][mcp-http]、[工具元数据与信任][mcp-tools]。

---

<a id="q20"></a>
## 20. A2A 与 MCP 如何互补？远程 Agent 任务如何管理？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **MCP 主要标准化 Agent 到工具／数据／提示的连接；A2A 标准化独立 Agent 之间的发现、通信、委派任务与产物交换。** 接收 A2A 任务的 Agent 内部仍可用 MCP 访问工具；不是二选一，也不能简单按“同步／异步”划分，MCP 同样可有长任务与扩展。
- A2A `1.0.0` 的 Agent Card 描述能力、skills、接口／binding／版本及安全要求。固定规范支持 `/.well-known/agent-card.json`、目录和直接配置等发现方式。Card 不应放敏感凭据，声明某能力也不证明当前调用者有权使用。
- Message 是通信单元，不一定创建 Task；Task 表示可跟踪的工作，Artifact 是产物。`messageId`、`taskId`、`contextId`、`artifactId` 各有职责，不能把上下文关联 ID 当成授权或幂等凭据。
- Task 概念状态包括 submitted／working；completed、failed、canceled、rejected 是终态，input-required／auth-required 表示需要输入／认证的中断状态。**此处是概念名，wire 枚举与字段大小写按所选 binding／schema 核对**，不能照搬旧版 JSON。
- 按固定接口提交消息、获取任务、取消、订阅更新／接收产物；`1.0.0` 正式 binding 包括 `JSONRPC`、`GRPC` 与 `HTTP+JSON`。选定 binding 后核对具体方法，例如规范中的 `SendMessage`、`GetTask`、`CancelTask`，不要混用早期方法名或把 REST 路径套到 JSON-RPC。
- 长任务需客户端保存 task/context 关联、状态和产物引用，重连后查询或订阅尚未终止的任务；订阅／推送是状态通知通道，不替代任务权威状态。消息重试、外部副作用幂等和预算仍由应用／服务端设计，不能从 A2A 推导端到端 exactly-once。
- 取消请求不等于回滚已经发生的副作用；输入／认证中断不应误报为成功或失败。远端 Agent 保持内部实现自主性，但返回的证据与产物仍需验证，不必也不应以公开内部思维链证明完成。

### 区分度追问

客户端流断开后重新提交相同业务请求，远端创建了两个 Task。为什么 taskId 不能自动防止重复付款？怎样续接原任务并区分输入中断与终态？

### 来源与实现入口

[A2A 1.0.0 固定规范：核心对象、状态、发现、binding 与 MCP 关系][a2a-spec]、[MCP 当前协议与扩展边界][mcp-changes]。A2A 路径、方法、binding 与 SDK 支持可能变化，面试前需核对。

---

<a id="q21"></a>
## 21. 主流 Agent 框架如何选型？哪些保证仍需自行实现？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- 先识别所需层次：模型 API／Client SDK、工具循环与 Harness、状态编排 runtime、持久化基础设施、托管部署是不同责任层。不能只比较“谁支持多 Agent”，也不把框架下载量或营销词当成生产能力排名。

| 框架 | 本次已读定位 | 重点评估 |
|---|---|---|
| LangGraph | 低层状态图编排／runtime，以共享状态、节点和边控制执行，提供持久化、流式与人工介入机制 | 状态模型、checkpointer、恢复与合并语义；当前 overview 另指向更高层 Deep Agents／LangChain agents，不等于只有某个 ReAct helper |
| CrewAI | Crews 承担自主协作，Flows 提供结构化、事件驱动状态与执行骨架 | Crew 放在哪些 Flow 节点，路由、持久化与安全如何落实；开源框架与托管产品分开 |
| OpenAI Agents SDK | 应用编排 SDK，支持 agents-as-tools、handoffs、guardrails 与 tracing | 控制权、上下文过滤、运行状态和数据政策；有 tracing 不等于服务方托管全部执行环境 |
| Claude Agent SDK | 在开发者运营进程中使用 Claude Code 的 Agent Harness，提供内建工具及权限／session／hooks 等集成 | 执行环境、文件／网络隔离、权限与部署责任；Agent SDK、普通 Client SDK、CLI 和托管 Harness 不是同义词 |

- 已读取的发布标签见开头表，仅作为可复核入口；滚动文档不保证逐行对应标签，Python／TypeScript 版本不混用。Claude 托管服务的完整概览此前访问受限，本文不对其未读功能或部署保证作断言。
- 用真实任务约束选型：确定性流程与自主探索比例、持久化／审批、所需工具与协议、并发／延迟、模型迁移、语言、运维与数据驻留。优先最简单能通过任务集的方案，而非一开始堆完整框架栈。
- 跨框架仍需业务授权、幂等账本、预算、外部事务一致性、数据治理、eval 与 SLO。API 中出现 checkpoint／guardrail／memory 不证明这些端到端要求已满足。
- 定义框架外部的任务／工具／状态／评测契约，隔离框架特有消息与恢复对象；固定依赖与模型配置，做故障窗口及协议契约测试。包装一个统一接口不意味着所有底层语义已经兼容。

### 区分度追问

框架支持 checkpoint、guardrail 和 MCP，团队据此删掉业务幂等、资源级授权与故障测试。分别有哪些缺口？如何用最小实验暴露它们？

### 来源与实现入口

[LangGraph Overview][lg-overview]、[CrewAI Introduction][crew-intro]与[Flows][crew-flows]、[OpenAI Agents Overview][oa-overview]与[编排][oa-orchestration]、[Claude Agent SDK Overview][claude-overview]与[工程说明][claude-building]。表中比较是能力／责任边界，不是市场排名。

---

<a id="q22"></a>
## 22. Agent 如何部署、隔离和升级？如何治理版本漂移？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- 将 API／事件入口、任务队列、执行 worker、状态／事件存储、工具服务与凭据代理分层。长任务不应依赖一个请求进程永远存活；清楚定义租约、重试、取消、checkpoint 和结果查询。
- 租户隔离涵盖上下文、长期记忆、检索索引、日志、缓存、工作目录、凭据与资源配额。给模型一个 `tenant_id` 文本不是隔离，后端以认证身份绑定作用域，不能让模型随意改租户参数。
- 代码／浏览器／文件等工具运行在受限环境，限制文件系统、网络、CPU、内存、进程和磁盘；业务写 API 使用最小权限代理。沙箱减少影响面但不解决所有语义错误，allowlist 也需防重定向与数据外泄。
- 建立版本清单：模型标识／可固定快照、提示词、工具 Schema 与实现、MCP／A2A、框架、记忆策略和源数据版本。无法固定的模型别名或滚动服务记录观测版本与核对时间，不能把“latest”当可重现配置。
- 升级先跑契约／安全／恢复／任务评测，再 shadow 或灰度；比较成功率、严重错误、尾延迟与每成功任务成本。旧任务可按原版本续跑、迁移或明确拒绝，避免中途换工具含义导致旧审批被错误复用。
- 回滚不仅是换代码：已提交副作用、旧 checkpoint、记忆污染和 Schema 变更可能不可逆。需要数据迁移／补偿方案、兼容窗口和回滚后行为检查；不要自动重放所有旧任务。
- 生产 runbook 覆盖预算／限流风暴、工具故障、未知副作用、凭据泄露、注入与模型质量漂移；有 kill switch、权限撤销、队列隔离和人工对账。终止一个模型请求不保证下游工作已经停止。

### 区分度追问

新版工具将 `amount` 的单位从元改为分，旧任务正等待审批。怎样防止恢复后错误扣款？代码回滚为什么还不能保证恢复正确？

### 来源与实现入口

[真实执行环境的隔离][sandbox]、[多 Agent 系统的生产工程][multi-research]、[持久化与恢复][lg-persistence]、[MCP 版本兼容][mcp-version]、[评估闭环][evals]。部署拓扑、灰度与 runbook 是工程建议，不是某个 SDK 的统一配置。

---

## 如何使用这份文档

- 面试回答按“控制权／状态 → 协议或数据结构 → 失败窗口 → 保护措施 → 代价／验证”展开，而不是只背工具名。
- 先掌握 1–9 题，再用 10–19 题补齐工程细节；20–22 题用来说明协议边界、框架责任与生产治理。
- 遇到“所有模型都支持”“断开即取消”“恢复恰好一次”“多 Agent 固定十倍”“Schema 正确即安全”等绝对表述，主动指出版本、保证范围与反例。
- 面试前重新核对 MCP／A2A 版本、所选 SDK／语言、模型支持矩阵、缓存参数和权限默认；本文不是 SDK 安装教程，也不是可直接投产的完整实现。

## 本次验证范围与未执行事项

- 已通过结构检查：22 题连续编号；9 道五星、10 道四星、3 道三星按降序排列；22 个目录链接与显式锚点一一对应；每题的答案／追问／来源完整。
- 53 个引用定义无缺失、重复或未使用；代码围栏配对，两个 JSON 块均通过解析；无行尾空白，文件保留末尾换行。
- 53 个引用目标经 HTTP HEAD 检查均可达（包括正常重定向），**不等于所有正文／片段均在本轮重新验证**，也不证明页面不是地区提示或协议实现已兼容。
- 对照旧 session 保存的 SHA-256 指纹核验，20 个既有文件未改变；Git 状态仅额外新增本文档，分支与 HEAD 未变化。`git diff --check` 通过；未跟踪的本文另做上述空白与结构检查。

- 资料依据是已读官方规范、工程文章、SDK 类型、发布入口与原始论文；搜索摘要和 HTTP 可达性不替代正文证据。固定版本网页、SDK `main` 与滚动产品文档仍可能变化。
- **未安装或运行任何 Agent 框架，未执行 MCP／A2A 互通、真实模型／工具调用、缓存计费、持久化恢复、权限攻击或故障注入实验；未做容量／延迟／成本基准。** 两个 JSON 块分别是宿主状态示意和协议 body 示例，语法检查不能证明真实 API 行为。
- 本次只新增本文档；不修改 Java／Python 代码、`pom.xml` 或其他面试文档，不切分支、不 commit／push。

## 参考资料

### 协议规范

[mcp-spec]: https://modelcontextprotocol.io/specification/2026-07-28
[mcp-changes]: https://modelcontextprotocol.io/specification/2026-07-28/changelog
[mcp-basic]: https://modelcontextprotocol.io/specification/2026-07-28/basic
[mcp-discover]: https://modelcontextprotocol.io/specification/2026-07-28/server/discover
[mcp-tools]: https://modelcontextprotocol.io/specification/2026-07-28/server/tools
[mcp-resources]: https://modelcontextprotocol.io/specification/2026-07-28/server/resources
[mcp-prompts]: https://modelcontextprotocol.io/specification/2026-07-28/server/prompts
[mcp-http]: https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http
[mcp-subscriptions]: https://modelcontextprotocol.io/specification/2026-07-28/basic/patterns/subscriptions
[mcp-version]: https://modelcontextprotocol.io/specification/2026-07-28/basic/versioning
[mcp-auth]: https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization
[mcp-security]: https://modelcontextprotocol.io/specification/2026-07-28/basic/security_best_practices
[mcp-old-lifecycle]: https://modelcontextprotocol.io/specification/2025-11-25/basic/lifecycle
[mcp-old-http]: https://modelcontextprotocol.io/specification/2025-11-25/basic/transports
[a2a-spec]: https://a2a-protocol.org/v1.0.0/specification/

### Agent 工程、上下文、安全与评估

[effective-agents]: https://www.anthropic.com/engineering/building-effective-agents
[claude-building]: https://www.anthropic.com/engineering/building-agents-with-the-claude-agent-sdk
[structured-outputs]: https://openai.com/index/introducing-structured-outputs-in-the-api/
[context-engineering]: https://www.anthropic.com/engineering/effective-context-engineering-for-ai-agents
[context-management]: https://www.anthropic.com/news/context-management
[multi-research]: https://www.anthropic.com/engineering/multi-agent-research-system
[injection]: https://www.anthropic.com/research/prompt-injection-defenses
[sandbox]: https://www.anthropic.com/engineering/claude-code-sandboxing
[evals]: https://www.anthropic.com/engineering/demystifying-evals-for-ai-agents
[oa-caching]: https://openai.com/index/api-prompt-caching/

### 框架、SDK 与工具类型（滚动文档／main 须注意时间边界）

[lg-overview]: https://docs.langchain.com/oss/python/langgraph/overview
[lg-persistence]: https://docs.langchain.com/oss/python/langgraph/persistence
[lg-interrupts]: https://docs.langchain.com/oss/python/langgraph/interrupts
[lg-fault]: https://docs.langchain.com/oss/python/langgraph/fault-tolerance
[lg-add-memory]: https://docs.langchain.com/oss/python/langgraph/add-memory
[memory-concepts]: https://docs.langchain.com/oss/python/concepts/memory
[retrieval]: https://docs.langchain.com/oss/python/langchain/retrieval
[trajectory-evals]: https://docs.langchain.com/langsmith/evaluate-complex-agent
[crew-intro]: https://docs.crewai.com/en/introduction
[crew-flows]: https://docs.crewai.com/en/concepts/flows
[oa-overview]: https://openai.github.io/openai-agents-python/
[oa-orchestration]: https://openai.github.io/openai-agents-python/multi_agent/
[oa-handoffs]: https://openai.github.io/openai-agents-python/handoffs/
[oa-tracing]: https://openai.github.io/openai-agents-python/tracing/
[claude-overview]: https://platform.claude.com/docs/en/agent-sdk/overview
[oa-tool]: https://github.com/openai/openai-python/blob/main/src/openai/types/responses/function_tool_param.py
[oa-call]: https://github.com/openai/openai-python/blob/main/src/openai/types/responses/response_function_tool_call.py
[oa-done]: https://github.com/openai/openai-python/blob/main/src/openai/types/responses/response_function_call_arguments_done_event.py
[claude-tool]: https://github.com/anthropics/anthropic-sdk-python/blob/main/src/anthropic/types/tool_param.py
[claude-result]: https://github.com/anthropics/anthropic-sdk-python/blob/main/src/anthropic/types/tool_result_block_param.py

### 已读取的框架发布入口（不声称最新或逐行对应滚动文档）

[lg-release]: https://github.com/langchain-ai/langgraph/releases/tag/1.3.4
[crew-release]: https://github.com/crewAIInc/crewAI/releases/tag/1.15.56
[oa-release]: https://github.com/openai/openai-agents-python/releases/tag/v0.30.0
[claude-release]: https://github.com/anthropics/claude-agent-sdk-python/releases/tag/v0.2.205

### 原始论文

[lost-middle]: https://arxiv.org/html/2307.03172
[memgpt]: https://arxiv.org/html/2310.08560
[react]: https://arxiv.org/abs/2210.03629
[judge]: https://arxiv.org/abs/2306.05685
