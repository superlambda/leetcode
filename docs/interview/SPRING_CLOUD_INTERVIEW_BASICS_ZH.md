# Spring Cloud 基础与分布式机制面试题（Principal / Staff）

> 本文只讨论多实例、跨进程、跨网络的协调机制，不重复 Spring Boot / Spring Framework 的自动配置、IoC、通用 AOP、事务、MVC、启动流程、属性绑定与基础可观测性。
>
> 共 **10 道题**，仅保留预估流行度为五星或四星的题目，按星级降序排列。星级是面试经验判断，不是统计排名；“基础”指分布式微服务的核心机制，不是注解使用教程。

## 版本与核对口径

- **Spring Boot：4.0.0；Spring Cloud Release Train：2025.1.0（Oakwood）。** 官方兼容表将 2025.1.x 对应到 Boot 4.0.x / 4.1.x；本文固定研究 2025.1.0 与 4.0.0，发布公告和该标签 BOM 均支持这一基线。不要将 Cloud 2025.0.x 随意配给 Boot 4.x，也不要将本文版本视为最新补丁或生产部署推荐。[兼容表][compat]、[GA 公告][release]、[固定 BOM][cloud-bom]。
- **组件版本：** Commons / LoadBalancer、Netflix、OpenFeign、CircuitBreaker、Gateway、Config、Bus 均固定 **5.0.0**。Cloud 组件版本不等于上游库版本：对应 BOM 管理 **Eureka 2.0.5、Feign 13.6、Resilience4j 2.3.0**；Boot BOM 管理 **Micrometer Tracing 1.6.0**，相关 Micrometer BOM 管理 **Context Propagation 1.2.0**。[Netflix BOM][netflix-bom]、[Feign BOM][feign-bom]、[CircuitBreaker BOM][cb-bom]、[Boot BOM][boot-bom]、[Micrometer BOM][micrometer-bom]。
- **历史演进单独标注：** Greenwich 时期的 Netflix 维护清单包含 Ribbon、Hystrix、Zuul 等，**明确不包含 Eureka**。本文使用 Spring Cloud LoadBalancer，以及 Spring Cloud CircuitBreaker + Resilience4j，不把 Ribbon / Hystrix 的默认策略当作当前事实。[历史维护清单][maintenance]。
- **Gateway 实现线：** Server WebFlux 与 Server Web MVC 是不同的实现线，不能概括成“Gateway 从 MVC 迁移到 WebFlux”，更不能混淆旧 Zuul 的 Servlet 模型。第 6、9 题明确采用 **Gateway Server WebFlux 5.0.0**。[固定版本 Gateway 文档][gateway-docs]。
- **追踪演进：** Sleuth 最后一个 minor 是 3.1，只支持到 Boot 2.x，不支持 Boot 3.x 及以后；当前采用 Micrometer Tracing，相关桥接与插桩还需实际依赖支持。[Sleuth 官方说明][sleuth]。
- **外部系统比较：** Nacos 对比单独固定 **2.0.4** 的机制，不意味着它是本基线依赖；接入需核对 Spring Cloud Alibaba 独立 BOM。Consul、Kubernetes 对比引用官方 API / 数据面契约，不宣称验证了某个具体部署版本。
- **验证边界：** 本文核对官方文档与固定标签源码，未搭建微服务集群，未执行网络分区、Redis 故障切换、刷新并发或容量实验；所有时间参数都是特定实现的配置或判定条件，不是端到端 SLA。

## 目录

1. [服务发现：实例上下线后，调用方为什么不能立即感知？](#q1)
2. [客户端负载均衡：如何面对不断变化的实例列表？](#q2)
3. [OpenFeign：一次接口调用究竟经过哪些层？](#q3)
4. [熔断器：如何判断依赖故障，并决定何时恢复？](#q4)
5. [容错组合：超时、重试、熔断和隔离如何避免放大故障？](#q5)
6. [API 网关：如何匹配路由并执行响应式过滤器链？](#q6)
7. [配置中心：如何提供可追溯、可恢复的远程配置？](#q7)
8. [配置热更新：一次变更如何在不重启的情况下跨实例生效？](#q8)
9. [分布式限流：为什么每个实例都限流，集群仍突破总额度？](#q9)
10. [分布式追踪：上下文如何跨 HTTP、线程池和 Reactor 传播？](#q10)

---

<a id="q1"></a>
## 1. 服务发现：实例上下线后，调用方为什么不能立即感知？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **注册与续租不同于业务健康检查。** Eureka `DiscoveryClient.register()` 注册实例；`renew()` 续租，服务端更新 `Lease`。默认续租间隔 30 秒、租约 duration 配置 90 秒、剔除扫描间隔 60 秒。心跳成功仅说明注册通道可达，不证明业务接口、数据库或下游依赖正常。
- **90 秒不是精确摘除时限。** 固定上游 Eureka 2.0.5 的 `Lease.renew()` 保留历史行为：将 `lastUpdateTimestamp` 设为 `now + duration`，过期判断再加一次 duration；已续租实例约在最后续租后 `2 × duration` 才满足基础过期条件。随后还受扫描、调度补偿、自我保护和缓存传播影响，不能回答“漏三次心跳，90 秒必然剔除”。正常停机可通过显式 cancel 注销；强杀、断网通常依赖过期路径。
- **注册表变化要穿过多层缓存。** 服务端 `ResponseCacheImpl` 有读写响应缓存及默认启用的只读缓存；注册 / cancel 使相关读写缓存失效，但只读缓存默认每 30 秒同步。调用方还有本地注册表，默认每 30 秒刷新：首次或必要时取全量，常态应用 delta；校验不一致时回退全量。注册表已改变，不代表某次查询响应和消费者视图已改变。
- **自我保护是对故障检测不确定性的取舍。** `PeerAwareInstanceRegistryImpl` 比较最近一分钟收到的续租数与预期阈值，默认比例 0.85；不是“85% 的实例被主动探活”。大面积续租减少可能来自注册网络分区，而业务节点仍可被消费者访问，因此暂停过期剔除，避免误删大量可用实例。代价是保留失效地址，消费者必须设置超时、隔离和有预算的重试；单轮剔除还有数量上限，关闭自我保护也不等于无限量删除。
- **发现可用性优先不等于调用成功保证。** Eureka peer 复制不是多数派提交，消费者在刷新失败时仍能使用旧表。正常网络恢复后可收敛，但分区期间没有固定收敛时限；显式 cancel 成功也不能让所有消费者立即停止调用旧地址。
- **Consul 的 Raft 写入不等于所有发现读都强一致。** `consistent` 读额外向多数派确认领导权；`stale` 可由任意 server 返回旧视图，即使无 leader 也可读，但牺牲新鲜度；默认 leader 读在换主时仍有旧读窗口。blocking query 用索引等待变化或超时，不是主动推送，也不保证每次返回都有内容变化。
- **Nacos 要按实例类型和版本比较。** Nacos 2.0.4 的临时实例走 Distro 异步同步，持久实例走 CP / Raft 写入路径，不能把整个 Nacos 笼统归为 CP；临时 / 持久也不能机械套用 Eureka 的租约时限。这里是单独的机制比较，不是声称可将该版本客户端直接配入本文 BOM。

### 区分度追问

**注册中心看不到心跳，但消费者还能访问业务节点，此时关闭自我保护会怎样？你如何让发布下线更可控？**

应能区分注册通道与业务通道，讨论误删、显式注销 / 摘流、消费者缓存窗口、在途请求与 drain，而不是只缩短心跳间隔。

**核对入口：** [Eureka Lease][eureka-lease]、[服务端 Registry / ResponseCache / PeerAware][eureka-server]、[DiscoveryClient][eureka-client]、[Consul blocking query][consul-blocking]、[Consul 读一致性][consul-consistency]、[Nacos 2.0.4 源码][nacos2]。

---

<a id="q2"></a>
## 2. 客户端负载均衡：如何面对不断变化的实例列表？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **选实例发生在调用方进程。** Spring Cloud LoadBalancer 从 `ServiceInstanceListSupplier` 获得某个 serviceId 的候选列表，`ReactorServiceInstanceLoadBalancer` 在发送请求前选择一个实例，再由 HTTP 客户端调用实际地址。服务发现提供候选拓扑，负载均衡决定本次选择，两者不是同一个刷新机制。
- **供应链通常由发现、缓存、筛选等环节组合。** `DiscoveryClientServiceInstanceListSupplier` 向发现客户端取实例；如果发现客户端是 Eureka，取到的往往已经是其本地缓存。该 supplier 默认 30 秒是“获取实例列表的超时”，不是后台刷新周期；获取失败可返回空列表，无实例时 LB 返回空选择，后续错误形式由 Feign / Gateway 等上层决定。
- **LB 缓存不是另一个注册中心。** 启用缓存时，`CachingServiceInstanceListSupplier` 按 serviceId 缓存列表，默认写后 TTL 35 秒；缓存缺失 / 空列表时再获取，不靠自身定时任务发现拓扑。Eureka 已有缓存，官方建议关闭 LB 缓存避免双缓存；自定义 Caffeine spec 还可能覆盖默认 TTL。“30 + 35 秒”不能被当作固定可见性 SLA。
- **默认策略与动态反馈分开讲。** 默认是 `RoundRobinLoadBalancer`，用原子位置计数在当前列表上轮询；另有随机实现。显式启用 `WeightedServiceInstanceListSupplier` 后，默认读取实例 `metadata.weight`，未配置按 1 处理，**不是默认响应时间加权**。响应时间加权需要自定义反馈 / `WeightFunction` 等机制，还要考虑采样平滑、冷启动、探测流量与反馈滞后。
- **陈旧拓扑会造成错误选择，而非自动绕开故障。** 已下线地址可能继续被选中，新实例可能暂时拿不到流量；轮询只是对当前视图公平，不保证对真实拓扑公平，也不会因为某个实例失败就默认永久摘除它。健康检查、重试换实例、区域 / hint / sticky 策略均是另外的配置或实现，应分别核对。
- **与服务端 LB 的区别是决策位置和信息来源。** Nginx 由代理选择后端，调用方只知道入口；客户端 LB 则需要掌握实例拓扑和选择策略。K8s Service 可通过内核规则等数据面将 VIP 流量送到后端，不一定增加用户态代理进程；TCP 长连接上的多个 HTTP 调用也不等于每次业务调用重新选实例。两种 LB 可以叠加，但要明确各层的选择粒度、连接复用和故障检测责任。

### 区分度追问

**扩容后新实例迟迟没有流量，你如何区分注册延迟、客户端缓存、LB 缓存、权重配置和连接复用？**

应能按调用链逐层查看实际实例列表、缓存配置、所选地址与连接，而不是只调整轮询算法。

**核对入口：** [LoadBalancer 固定文档][lb-doc]、[供应链与策略源码][lb-core]、[K8s VIP 与 Service 数据面][k8s-vip]。

---

<a id="q3"></a>
## 3. OpenFeign：一次接口调用究竟经过哪些层？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **代理创建阶段解析契约，调用阶段填充请求。** `ReflectiveFeign.newInstance()` 通过 Contract 解析接口，建立 `Method → MethodHandler` 映射，再创建 JDK 接口代理。Spring Cloud 默认的 `SpringMvcContract` 将映射、参数等注解解析成 `MethodMetadata`；不是每次请求重新解析全部注解，也不是让远端执行 Java 方法。
- **模板不是最终网络请求。** 每次进入 `SynchronousMethodHandler`，模板工厂复制方法模板，展开路径 / 查询参数，应用 header、编码 body；随后应用 `RequestInterceptor` 和 Target，形成 Request，再交给 `Client.execute()`。响应通过 ResponseHandler / Decoder / ErrorDecoder 处理，异常分类会影响后续重试和熔断统计。
- **启用 Cloud CircuitBreaker 后，关键嵌套关系如下：**

  ```text
  Feign 接口代理
    → FeignCircuitBreakerInvocationHandler：可选的外层熔断与 fallback
      → 方法处理器：参数展开、编码与 Feign Retryer 循环
        → FeignBlockingLoadBalancerClient / 可选 Retryable 版本
          → 实际 HTTP transport
        ← 响应解码 / 错误处理
  ```

  熔断包装需要相应工厂并启用 `spring.cloud.openfeign.circuitbreaker.enabled=true`；有依赖或写了 fallback 不等于一定启用。TimeLimiter、Bulkhead、Capability 等还能增加包装，不能将上图误说成所有应用唯一完整顺序。
- **服务名和显式 URL 是不同路径。** 未指定 URL 时，以服务名选实例并重建 URI；指定注解 / 属性 URL 时，`FeignClientFactoryBean` 可解包 LB Client，直接使用 transport。绕过 LB 不等于绕过熔断，也不等于关闭 HTTP 库自身重试。
- **“默认不重试”必须注明是哪一层。** Spring Cloud 默认 `Retryer.NEVER_RETRY` 关闭的是 Feign 方法处理器的 RetryableException 重试；LB 的 retryable client、transport、调用方或网关仍可能重试。LB 重试还取决于 Spring Retry 等依赖、工厂和属性条件，不能只看到一个 enabled 属性就断言存在。
- **OpenFeign 这条路径是同步阻塞调用。** 声明式接口没有把 I/O 自动变成响应式；不能将它直接放到 Gateway 的事件循环中阻塞执行，也不能把 HTTP 超时当作远端业务取消的保证。

### 区分度追问

**配置了 `Retryer.NEVER_RETRY`，下游却收到两次请求，你会检查哪些包装层？**

应能还原实际 Client 类型、LB / transport / 网关重试，以及超时后远端是否已经执行，而不是认为“Feign 配置失效”。

**核对入口：** [Feign 13.6 core][feign-core]、[SpringMvcContract][feign-contract]、[FeignCircuitBreakerInvocationHandler][feign-cb]、[FeignClientFactoryBean][feign-factory]、[LB Client 与装配条件][feign-lb]。

---

<a id="q4"></a>
## 4. 熔断器：如何判断依赖故障，并决定何时恢复？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **Closed 中先执行，再按结果更新窗口。** Resilience4j 支持最近 N 个记录结果的计数窗口，以及最近 N 秒分桶的时间窗口。聚合计数在窗口淘汰时扣减旧贡献，即 subtract-on-evict，取统计快照不必重新遍历所有请求；时间窗口不是保存该时段的每个调用对象。
- **样本门槛与阈值是两道条件。** 达到 `minimumNumberOfCalls` 后，失败率或慢调用率任一达到阈值可进入 Open；成功但耗时过长也能算慢调用。`recordException` / `ignoreException` 等改变统计口径，不能把所有业务 4xx 一律当依赖故障。被熔断拒绝的请求未实际执行，不应算进已执行调用的失败率分母。
- **Open 拒绝执行，不是让请求排队等待恢复。** 通常抛 `CallNotPermittedException`，交由上层处理。默认等待期过去后，新的许可申请触发 Half-Open；只有开启自动转换选项，才由调度任务推动转换。实例无流量时，不能仅凭经过等待时间就认为已经恢复 Closed。
- **Half-Open 发放有限探测许可，并重新统计。** `permittedNumberOfCallsInHalfOpenState` 控制探测名额，用完后新请求被拒绝；不是普通“请求完成就不断归还”的并发信号量。该阶段用计数窗口，有效 minimum 为配置 minimum 与探测窗口大小的较小值；样本足够后，失败 / 慢调用率达到阈值则回 Open，否则回 Closed。因此不一定等到所有探测结束才决定，更不是“必须全部成功”。
- **窗口大小不是并发上限。** Closed 的统计并不将业务执行锁在窗口容量内；大量并发可能在首批结果触发熔断前已进入依赖。并发限制靠 Bulkhead，执行时间限制靠 transport timeout / TimeLimiter，CB 的慢调用统计也不会主动中止慢请求。
- **状态默认是进程内、按熔断器名称隔离。** 多个调用方实例可能同时处于不同状态，探测额度也不是全局共享。需要明确按服务、方法还是资源分组，避免一个故障接口切断全部接口，或粒度过细导致每个窗口长期样本不足。

### 区分度追问

**Half-Open 允许 10 次探测，minimum 配成 3；前三个记录结果有两个失败、阈值 50%，还会继续等待第十个结果吗？**

在本文固定版本中，样本已足够且失败率达阈值，可以提前回 Open；应解释许可窗口、有效样本与并发在途结果的区别。

**核对入口：** [CircuitBreakerStateMachine][cb-state]、[CircuitBreakerMetrics][cb-metrics]、[滑动窗口实现][cb-window]。

---

<a id="q5"></a>
## 5. 容错组合：超时、重试、熔断和隔离如何避免放大故障？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **先定义端到端预算，再分配各阶段超时。** 连接建立、连接获取等待、读 / 响应、每次尝试和整个业务调用是不同时间范围；应使排队、所有尝试及退避之和受调用方总预算约束。`TimeLimiter` 限制等待 Future 的时间，不替代 HTTP transport 的连接 / 读取超时，也不保证响应体读取各阶段都受同一个总时限约束。
- **超时、取消和远端回滚不是同义词。** Resilience4j 的 Future TimeLimiter 可尝试 `cancel(true)`，这是中断请求，不证明底层 I/O 停止，更不证明远端没有提交。写操作需要贯穿重试的幂等键 / 去重协议，不能在超时后换一个新业务请求标识再提交。
- **嵌套重试会乘法放大流量。** 若网关、Feign、LB 的最大尝试次数分别为 3、3、2，且每层都满足重试条件，最坏可产生 18 次下游尝试；这些数字包含首次调用，不是“额外重试次数”。集中重试责任，限制次数和预算，指数退避加抖动；不要对参数错误、永久失败或明确熔断拒绝继续盲目重试。
- **包装顺序会改变统计和资源占用。** `Retry(CB(call))` 可以让 CB 看到各次尝试；`CB(Retry(call))` 通常看到重试后的整体结果与时长。第 3 题的 Cloud Feign CB 在方法处理器外，不能未经核对就说它统计每次内部 HTTP 失败。固定同步 Cloud Resilience4j 在有 executor / Bulkhead provider 的分支可形成“CB → Bulkhead → TimeLimiter 等待 Future → supplier”，无 provider 或禁用相关功能时不同；不存在跨框架统一默认顺序。
- **隔离保护的是有限资源。** Semaphore Bulkhead 限制同时进入的调用，不自行换线程；ThreadPool Bulkhead 用有界线程 / 队列隔离执行，须控制排队时间。它们都不是 HTTP 连接池。仅看到 Cloud CB factory 有 executor，不能认定所有执行与排队已经有界；响应式路径也不能照搬同步 thread-pool 装饰器。
- **熔断、限流、隔离各管一件事。** 熔断根据依赖历史结果快速拒绝；限流控制时间内许可；隔离限制并发 / 排队；超时限制等待。只配熔断无法防止突发并发耗尽资源，只配限流无法判断依赖已经故障。
- **fallback 必须保持业务语义。** 可返回明确标注陈旧的缓存、部分结果或不可用状态；支付 / 库存写操作不能伪造成功。错误恢复不代表原调用成功，调用方看到降级成功时，CB 仍可能已记录原始失败；要区分超时、熔断拒绝、隔离拒绝等原因。

### 区分度追问

**依赖实际耗时 5 秒，上层 1 秒超时后立刻重试；为什么线程、连接和下游负载仍可能持续增长？**

应解释取消不能保证终止、重复在途请求、无界排队及重试放大，并给出预算、幂等、并发上限和传输层超时的组合。

**核对入口：** [Cloud Resilience4j 包装实现][cb-cloud]、[TimeLimiter 源码][timelimiter]、[Feign LB 重试路径][feign-lb]。

---

<a id="q6"></a>
## 6. API 网关：如何匹配路由并执行响应式过滤器链？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **路由按顺序取首个匹配，不是“路径最具体自动获胜”。** `CachingRouteLocator` 对路由排序，较小 order 在前；`RoutePredicateHandlerMapping.lookupRoute()` 对有序路由执行异步 Predicate 筛选并取 `.next()`。重叠路由须显式规划优先级；异步不代表“哪个 Predicate 最快完成就选哪个”，同 order 的隐含先后也不应作为业务契约。
- **GlobalFilter 和 GatewayFilter 合并后统一排序。** `FilteringWebHandler` 不保证“所有全局过滤器都先于所有路由过滤器”。`DefaultGatewayFilterChain` 用 `Mono.defer` 在订阅时进入下一层；典型 Pre 按 order 递增，使用 `chain.filter(exchange).then(...)` 的正常 Post 按嵌套关系反向退栈。
- **Post 不是无条件 finally。** 下游错误会跳过 `then` 的成功逻辑，取消也不等于正常完成；错误恢复与全信号资源清理要分别使用合适的响应式操作符，例如 `onErrorResume`、`doFinally`。响应已提交后不能任意改写状态或安全重试。
- **解析目标与代理发送分工明确。** `ReactiveLoadBalancerClientFilter` 将 `lb://serviceId` 选为具体实例并重建 URI；`NettyRoutingFilter` 才用 Reactor Netty HttpClient 转发 HTTP 请求，后续写回过滤器处理响应。路由匹配、实例选择、连接获取与上游请求是不同的失败位置。
- **网关的资源边界不会因响应式自动消失。** 少量事件循环线程不能被 `block()`、同步 Feign、阻塞 JDBC、sleep 或重 CPU 操作占住。背压主要协调流上的需求，不是跨请求的全局准入控制；body 聚合 / 改写 / 带 body 的重试会缓存 DataBuffer，内存风险随 body 大小与并发增长。固定版本的固定连接池分支仍使用 `pendingAcquireMaxCount(-1)`，不能从“有连接池”推导排队有界。
- **Gateway 与 Nginx / Ingress 不是互斥替代。** Gateway 便于承载服务发现路由与应用级身份、限流、协议适配等政策；Nginx / Ingress controller 常承担边缘代理、TLS 与入口路由，能力可以重叠。Ingress 是需要 controller 实现的 Kubernetes API，不是一个具体代理；分层部署时要避免重复重试、冲突超时、重复改写身份头和责任不清的故障处理。

### 区分度追问

**一个自定义过滤器调用阻塞接口，并在 Post 中无条件记录“成功”；高并发和下游超时下分别有什么问题？**

应解释事件循环饥饿、连接 / 缓冲资源压力，以及响应式错误、取消与成功完成的不同信号。

**核对入口：** [RoutePredicateHandlerMapping][gateway-mapping]、[FilteringWebHandler][gateway-filters]、[NettyRoutingFilter][gateway-netty]、[HttpClientFactory][gateway-http]、[Ingress 官方契约][k8s-ingress]。

---

<a id="q7"></a>
## 7. 配置中心：如何提供可追溯、可恢复的远程配置？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **Config Server 返回的是按选择维度组织的属性源。** `/{application}/{profile}/{label}` 转入 `EnvironmentRepository.findOne()`；Git label 可指定分支、tag 或 commit。返回的 Environment 含有序 propertySources 及 version 等信息，不是“一台服务对应一个配置文件”，也不是客户端向 Git 直接发请求。
- **Git 后端通常读取本地工作副本。** `JGitEnvironmentRepository` 首次 clone 或打开已有仓库，按刷新条件 fetch / checkout，随后解析工作副本中的配置；不是每个 HTTP 请求重新 clone。`refreshRate` 默认 0 表示每次请求尝试刷新，正值限制拉取频率，它不是后台定时广播任务。Config Server 多副本的本地副本新鲜度可能不同，固定 commit label 更便于复现和回滚。
- **Vault 与 composite 不能套用 Git 版本语义。** Vault 通过受认证的秘密后端取值，KV API 版本不等于统一发布版本。Composite 按仓库顺序合并属性源，但多个后端没有天然统一的 version / 原子快照；一个后端失败是否令整体失败还取决于 `failOnCompositeError` 等策略，不能只比较返回字段名字。
- **客户端通过 Config Data 导入远程属性源。** `spring.config.import=configserver:…` 是当前路径，旧 bootstrap 方式须另标注。加载可能先获取 default profile，再获取激活后的 profiles，出现多次请求并不必然是重试；这只是远程导入背景，不展开 Boot 启动流程。
- **远程配置不可得时，要选择可用性还是正确性。** `optional:configserver:…` 允许部分取不到配置的场景继续启动，但不是重试开关。在 5.0.0 加载器中，`failFast || !optional` 会要求未取到配置时失败退出；不要认为 optional 永远覆盖显式 fail-fast。容许启动时应审计本地默认值是否安全，尤其是访问控制、租户路由与资金规则。
- **发现优先会增加启动依赖。** 直接配置 Server 地址更简单；启用 discovery-first 可动态定位服务，但多一次定位及对注册系统的依赖。若注册凭据又仅存在于远程配置中，还要避免依赖环。配置中心高可用、客户端重试及配置版本一致性是三件不同的事。

### 区分度追问

**两个 Config Server 副本返回不同 Git commit，客户端都成功启动，能否认为配置发布已经成功？**

应讨论实际应用版本、工作副本刷新、固定 label、发布水位与跨实例验证，而不是只检查 HTTP 200。

**核对入口：** [Config Server repositories][config-repositories]、[JGitEnvironmentRepository][config-git]、[Config Client 固定文档][config-client-doc]、[ConfigServerConfigDataLoader][config-loader]。

---

<a id="q8"></a>
## 8. 配置热更新：一次变更如何在不重启的情况下跨实例生效？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **Environment 更新与对象状态更新是两步。** `ContextRefresher.refresh()` 先重新加载 Environment、计算变化键并发布 `EnvironmentChangeEvent`，再调用 `RefreshScope.refreshAll()`。普通 singleton 不会只因属性源改变就自动替换已保存的字段；配置重绑定与 refresh-scoped 目标重建是不同机制，不可混写成“框架修改所有 Bean 字段”。
- **`@RefreshScope` 的关键是目标缓存失效。** 代理委托给 scope 中缓存的目标；`GenericScope` 用 `BeanLifecycleWrapper` 管理目标创建与销毁。刷新移除缓存并执行相应销毁流程，下一次通过代理调用时再由对象工厂创建新目标，代理本身通常保持不变。这里不是就地修改旧实例的所有字段，也不是刷新瞬间所有目标必然已重建。
- **局部线程安全不等于业务原子切换。** scope 有目标与锁管理，但多个属性源、多个对象、多个实例不共享一个刷新事务；重新绑定与目标失效还有不同阶段。在途调用、资源关闭、直接保存旧目标的引用需要单独评审。相关联的配置宜作为一个经过校验的快照使用，不能靠多个可变字段逐个刷新保证一致性。
- **Bus 广播的是“请刷新”的事件。** 授权并暴露 `POST /actuator/busrefresh` 后，`RefreshBusEndpoint` 发布 `RefreshRemoteApplicationEvent`，经 Stream binder / broker 广播。接收端按 destination 匹配目标，按 origin 过滤自身回环，再由 `RefreshListener` 调用本地 ContextRefresher。各实例重新获取配置，而不是收到完整配置快照；Git push 本身也不等于已经触发了这一流程。
- **避免手工逐实例调用，不等于全实例原子成功。** 刷新事件没有固定配置快照，各节点可能读到不同 HEAD，部分节点失败也不会让其他节点回滚。origin 过滤不是持久化事件去重，Bus ACK 也不是业务 exactly-once 或“所有节点已应用”的证明；需要唯一 Bus ID、幂等刷新、重试 / 对账及应用版本验证。
- **强一致发布需要额外协议。** 可引入显式配置 release-id、固定版本拉取、校验 / readiness 确认与分阶段激活；严格切换可采用蓝绿部署或业务级版本闸门。仅靠 Bus 不提供 prepare / commit。删除键也不能被当作可靠的动态重置协议，宜使用显式值 / 开关并验证绑定方式；默认不可刷新名单中的 HikariDataSource 等资源不能想当然地热改。

### 区分度追问

**刷新期间，同一业务规则的两个参数在不同实例出现新旧混用，你如何定位并设计安全发布？**

应能区分属性源版本、对象快照、Bus 交付与应用完成状态，并说明为何重新广播不等于原子切换。

**核对入口：** [ContextRefresher][context-refresher]、[GenericScope / RefreshScope][refresh-scope]、[RefreshScope 固定文档][refresh-doc]、[Bus 事件与消费实现][bus-core]。

---

<a id="q9"></a>
## 9. 分布式限流：为什么每个实例都限流，集群仍突破总额度？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **本地限流额度不会自动共享。** 普通 Resilience4j RateLimiter 的许可状态在进程内；N 个副本各限 Q，集群可允许的量可能接近 N × Q。需要先定义按实例、身份、租户、路由还是整个集群限流，不能把“有 RateLimiter”当成全局配额。
- **Gateway 的共享桶由 KeyResolver 和 Redis 状态共同定义。** `RequestRateLimiterGatewayFilterFactory` 解析身份 key 后调用 RateLimiter；RedisRateLimiter 默认 key 同时含 routeId 与身份，因此是每路由、每身份共享桶，不天然等于跨路由整站总额度。身份应来自已验证主体，不能直接信任客户端可随意更换的 user-id header。
- **令牌桶参数有不同单位。** `replenishRate` 是每秒补充 token 数，`burstCapacity` 是容量，`requestedTokens` 是单次成本，默认 1。固定版本 Java 调用传空时间参数，Lua 使用 Redis TIME，以经过时间补充、封顶，足额时扣减；不能把三个参数都解释为“每秒请求数”。
- **原子性来自 Redis Lua，不来自各网关本地锁。** 脚本读取 token / timestamp，判断并写回；同一桶两个 key 使用共同 hash-tag，落到 Redis Cluster 同一 slot。多个网关对同一桶的判断由 Redis 原子执行，避免并发超发；不同 Redis 集群或不同 key 命名则不是同一个额度域。
- **拒绝与故障策略要按真实路径说明。** 默认空 key 被拒绝为 403，额度不足为 429；空 key 设置允许时会直接继续。5.0.0 RedisRateLimiter 对脚本执行错误的恢复结果是允许、剩余量未知，即该路径默认 fail-open；初始化 / 配置等另有错误路径，不能概括成“所有异常都放行”。严格配额业务需显式实现并验证 fail-closed / 降级额度，不能假定框架默认如此。
- **共享状态有可用性和热点代价。** 热门桶集中在一个 slot，增加网关副本不会摊薄该 hot key；Redis 延迟、故障切换和放行降级都会影响额度。拆桶 / 本地预分配可提高吞吐，但需明确配额偏差与回收协议；共享 Lua 原子执行也不等于故障切换期间业务级额度绝不丢失。

### 区分度追问

**Redis 断连时如何维持资金接口的硬额度？在 Gateway 外捕获错误并返回 429 是否一定有效？**

应指出脚本错误可能已被 RedisRateLimiter 转为允许，外层未必收到异常；需要替换 / 定制实际策略，并验证热点、延迟和故障路径。

**核对入口：** [RequestRateLimiterGatewayFilterFactory][gateway-rate-factory]、[RedisRateLimiter][gateway-redis]、[令牌桶 Lua][gateway-lua]、[Resilience4j RateLimiter 固定源码][local-ratelimiter]。

---

<a id="q10"></a>
## 10. 分布式追踪：上下文如何跨 HTTP、线程池和 Reactor 传播？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **跨进程传的是因果上下文，不是 ThreadLocal 对象。** 发送端 instrumentation 创建 / 使用 CLIENT span，将上下文注入 HTTP Header；接收端提取父上下文并创建 SERVER span。W3C `traceparent` 含 trace-id、parent-id、flags，`tracestate` 为厂商状态；正常子 span 模型中各跳共享 TraceId，但有不同 SpanId。没有有效上下文则新建 trace，不能机械地让全链路复用一个 SpanId。
- **传播格式需要跨服务约定。** Boot 4.0.0 的默认 consume 接受 W3C、B3、B3_MULTI，produce 默认 W3C，可用 `management.tracing.propagation.consume/produce` 显式调整。旧 Sleuth / B3 的 shared-span 或 join 行为不能泛化到当前 W3C 模型；迁移时应核对桥接库、上下游格式及采样标志。
- **线程切换不会自动复制 ThreadLocal。** Micrometer Context Propagation 经已注册 `ThreadLocalAccessor` 捕获上下文，`ContextSnapshot` 在目标线程建立 Scope，任务结束必须 close / finally 恢复原值，防止线程池污染。它只处理已登记 key，不是复制所有业务 ThreadLocal；传播当前上下文也不意味着每换线程就新建 span。
- **Reactor Context 与当前线程上下文不是同一存储。** 前者随订阅链传播；需要在受支持位置将其恢复为 tracing / observation 所用的 ThreadLocal。默认 limited 模式只在指定操作符等位置恢复；Boot 4.0.0 可用 `spring.reactor.context-propagation=auto` 启用自动传播，但仍需相应 SPI / accessor，且 hook 面向之后的新订阅。自动传播不能凭空生成入口缺失的上下文。
- **HTTP 插桩与 executor 传播各自核对。** 使用有追踪支持的客户端及 Boot 提供的 builders；手工 new 客户端、替换过滤器或使用第三方 transport 不能推定自动插桩。普通线程池 / 异步任务需 snapshot 包装或 `ContextPropagatingTaskDecorator` 等支持，不能期待 Reactor hook 覆盖所有 executor，尤其要检查容错层另建的线程池。
- **采样、日志关联与信任边界不同。** 采样决定是否记录 / 导出，不决定是否传递 TraceId；未采样不等于没有因果身份。baggage 不是 tracestate，也不能充当授权或可信租户身份；应限制传播字段、大小及日志关联，避免将秘密和个人信息跨服务传播。

### 区分度追问

**同步 HTTP 链路正常，但进入线程池后日志丢失 TraceId；手工把 TraceId 放进 MDC 能否修复完整追踪？**

应解释 MDC 字符串不等于 tracing context：需要捕获 / 恢复有效 span 上下文、保证 HTTP 注入与父子关系，并清理线程局部状态，不能只补日志字段。

**核对入口：** [W3C Trace Context][w3c]、[Boot TracingProperties][tracing-properties]、[Micrometer tracing handlers][tracing-handlers]、[ContextSnapshot 实现][context-snapshot]、[Reactor 3.8.0 传播文档][reactor-context]、[Boot 固定追踪文档][boot-tracing-doc]。

---

## 使用与验证说明

- 每题按“本次调用 / 更新经过哪些状态 → 哪些视图可能陈旧 → 如何检测或隔离失败 → 哪些保证框架没有提供”组织回答。
- 第 4 / 5 题分别考熔断状态机与容错组合；第 7 / 8 题分别考远程配置读取与跨实例热更新；第 6 / 9 题分别考网关执行链与共享额度，不作为重复题目凑数。
- 本文没有给出未经验证的吞吐、p99、固定收敛时限或故障恢复时间。生产验证应基于实际依赖、配置、broker / Redis 拓扑和故障形态，而不是将默认参数相加。
- 已检查题目编号、星级排序、目录锚点、答案 / 追问 / 来源、引用定义与空白；53 个引用目标的 HTTP HEAD 可达性检查通过。可达性不替代来源内容或片段锚点验证，更不等于微服务实验通过。

## 参考资料

以下源码链接固定到本文所述标签；兼容表及外部平台官方契约可能随时间更新。

[compat]: https://github.com/spring-cloud/spring-cloud-release/wiki/Supported-Versions
[release]: https://spring.io/blog/2025/11/25/spring-cloud-2025-1-0-aka-oakwood-has-been-released
[cloud-bom]: https://github.com/spring-cloud/spring-cloud-release/blob/v2025.1.0/spring-cloud-dependencies/pom.xml
[netflix-bom]: https://github.com/spring-cloud/spring-cloud-netflix/blob/v5.0.0/spring-cloud-netflix-dependencies/pom.xml
[feign-bom]: https://github.com/spring-cloud/spring-cloud-openfeign/blob/v5.0.0/spring-cloud-openfeign-dependencies/pom.xml
[cb-bom]: https://github.com/spring-cloud/spring-cloud-circuitbreaker/blob/v5.0.0/spring-cloud-circuitbreaker-dependencies/pom.xml
[boot-bom]: https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/4.0.0/spring-boot-dependencies-4.0.0.pom
[micrometer-bom]: https://repo.maven.apache.org/maven2/io/micrometer/micrometer-bom/1.16.0/micrometer-bom-1.16.0.pom
[maintenance]: https://cloud.spring.io/spring-cloud-netflix/multi/multi__modules_in_maintenance_mode.html
[gateway-docs]: https://github.com/spring-cloud/spring-cloud-gateway/tree/v5.0.0/docs/modules/ROOT/pages
[sleuth]: https://docs.spring.io/spring-cloud-sleuth/docs/current/reference/html/
[eureka-lease]: https://github.com/Netflix/eureka/blob/v2.0.5/eureka-core/src/main/java/com/netflix/eureka/lease/Lease.java
[eureka-server]: https://github.com/Netflix/eureka/tree/v2.0.5/eureka-core/src/main/java/com/netflix/eureka/registry
[eureka-client]: https://github.com/Netflix/eureka/blob/v2.0.5/eureka-client/src/main/java/com/netflix/discovery/DiscoveryClient.java
[consul-blocking]: https://developer.hashicorp.com/consul/api-docs/features/blocking
[consul-consistency]: https://developer.hashicorp.com/consul/api-docs/features/consistency
[nacos2]: https://github.com/alibaba/nacos/tree/2.0.4
[lb-doc]: https://github.com/spring-cloud/spring-cloud-commons/blob/v5.0.0/docs/modules/ROOT/pages/spring-cloud-commons/loadbalancer.adoc
[lb-core]: https://github.com/spring-cloud/spring-cloud-commons/tree/v5.0.0/spring-cloud-loadbalancer/src/main/java/org/springframework/cloud/loadbalancer/core
[k8s-vip]: https://kubernetes.io/docs/reference/networking/virtual-ips/
[feign-core]: https://github.com/OpenFeign/feign/tree/13.6/core/src/main/java/feign
[feign-contract]: https://github.com/spring-cloud/spring-cloud-openfeign/blob/v5.0.0/spring-cloud-openfeign-core/src/main/java/org/springframework/cloud/openfeign/support/SpringMvcContract.java
[feign-cb]: https://github.com/spring-cloud/spring-cloud-openfeign/blob/v5.0.0/spring-cloud-openfeign-core/src/main/java/org/springframework/cloud/openfeign/FeignCircuitBreakerInvocationHandler.java
[feign-factory]: https://github.com/spring-cloud/spring-cloud-openfeign/blob/v5.0.0/spring-cloud-openfeign-core/src/main/java/org/springframework/cloud/openfeign/FeignClientFactoryBean.java
[feign-lb]: https://github.com/spring-cloud/spring-cloud-openfeign/tree/v5.0.0/spring-cloud-openfeign-core/src/main/java/org/springframework/cloud/openfeign/loadbalancer
[cb-state]: https://github.com/resilience4j/resilience4j/blob/v2.3.0/resilience4j-circuitbreaker/src/main/java/io/github/resilience4j/circuitbreaker/internal/CircuitBreakerStateMachine.java
[cb-metrics]: https://github.com/resilience4j/resilience4j/blob/v2.3.0/resilience4j-circuitbreaker/src/main/java/io/github/resilience4j/circuitbreaker/internal/CircuitBreakerMetrics.java
[cb-window]: https://github.com/resilience4j/resilience4j/tree/v2.3.0/resilience4j-core/src/main/java/io/github/resilience4j/core/metrics
[cb-cloud]: https://github.com/spring-cloud/spring-cloud-circuitbreaker/tree/v5.0.0/spring-cloud-circuitbreaker-resilience4j/src/main/java/org/springframework/cloud/circuitbreaker/resilience4j
[timelimiter]: https://github.com/resilience4j/resilience4j/tree/v2.3.0/resilience4j-timelimiter/src/main/java/io/github/resilience4j/timelimiter
[gateway-mapping]: https://github.com/spring-cloud/spring-cloud-gateway/blob/v5.0.0/spring-cloud-gateway-server-webflux/src/main/java/org/springframework/cloud/gateway/handler/RoutePredicateHandlerMapping.java
[gateway-filters]: https://github.com/spring-cloud/spring-cloud-gateway/blob/v5.0.0/spring-cloud-gateway-server-webflux/src/main/java/org/springframework/cloud/gateway/handler/FilteringWebHandler.java
[gateway-netty]: https://github.com/spring-cloud/spring-cloud-gateway/blob/v5.0.0/spring-cloud-gateway-server-webflux/src/main/java/org/springframework/cloud/gateway/filter/NettyRoutingFilter.java
[gateway-http]: https://github.com/spring-cloud/spring-cloud-gateway/blob/v5.0.0/spring-cloud-gateway-server-webflux/src/main/java/org/springframework/cloud/gateway/config/HttpClientFactory.java
[k8s-ingress]: https://kubernetes.io/docs/concepts/services-networking/ingress/
[config-repositories]: https://github.com/spring-cloud/spring-cloud-config/tree/v5.0.0/spring-cloud-config-server/src/main/java/org/springframework/cloud/config/server/environment
[config-git]: https://github.com/spring-cloud/spring-cloud-config/blob/v5.0.0/spring-cloud-config-server/src/main/java/org/springframework/cloud/config/server/environment/JGitEnvironmentRepository.java
[config-client-doc]: https://github.com/spring-cloud/spring-cloud-config/blob/v5.0.0/docs/modules/ROOT/pages/client.adoc
[config-loader]: https://github.com/spring-cloud/spring-cloud-config/blob/v5.0.0/spring-cloud-config-client/src/main/java/org/springframework/cloud/config/client/ConfigServerConfigDataLoader.java
[context-refresher]: https://github.com/spring-cloud/spring-cloud-commons/blob/v5.0.0/spring-cloud-context/src/main/java/org/springframework/cloud/context/refresh/ContextRefresher.java
[refresh-scope]: https://github.com/spring-cloud/spring-cloud-commons/tree/v5.0.0/spring-cloud-context/src/main/java/org/springframework/cloud/context/scope
[refresh-doc]: https://github.com/spring-cloud/spring-cloud-commons/blob/v5.0.0/docs/modules/ROOT/pages/spring-cloud-commons/application-context-services.adoc
[bus-core]: https://github.com/spring-cloud/spring-cloud-bus/tree/v5.0.0/spring-cloud-bus/src/main/java/org/springframework/cloud/bus
[gateway-rate-factory]: https://github.com/spring-cloud/spring-cloud-gateway/blob/v5.0.0/spring-cloud-gateway-server-webflux/src/main/java/org/springframework/cloud/gateway/filter/factory/RequestRateLimiterGatewayFilterFactory.java
[gateway-redis]: https://github.com/spring-cloud/spring-cloud-gateway/blob/v5.0.0/spring-cloud-gateway-server-webflux/src/main/java/org/springframework/cloud/gateway/filter/ratelimit/RedisRateLimiter.java
[gateway-lua]: https://github.com/spring-cloud/spring-cloud-gateway/blob/v5.0.0/spring-cloud-gateway-server-webflux/src/main/resources/META-INF/scripts/request_rate_limiter.lua
[local-ratelimiter]: https://github.com/resilience4j/resilience4j/tree/v2.3.0/resilience4j-ratelimiter/src/main/java/io/github/resilience4j/ratelimiter
[w3c]: https://www.w3.org/TR/2021/REC-trace-context-1-20211123/
[tracing-properties]: https://github.com/spring-projects/spring-boot/blob/v4.0.0/module/spring-boot-micrometer-tracing/src/main/java/org/springframework/boot/micrometer/tracing/autoconfigure/TracingProperties.java
[tracing-handlers]: https://github.com/micrometer-metrics/tracing/tree/v1.6.0/micrometer-tracing/src/main/java/io/micrometer/tracing/handler
[context-snapshot]: https://github.com/micrometer-metrics/context-propagation/blob/v1.2.0/context-propagation/src/main/java/io/micrometer/context/DefaultContextSnapshot.java
[reactor-context]: https://github.com/reactor/reactor-core/blob/v3.8.0/docs/modules/ROOT/pages/advanced-contextPropagation.adoc
[boot-tracing-doc]: https://github.com/spring-projects/spring-boot/blob/v4.0.0/documentation/spring-boot-docs/src/docs/antora/modules/reference/pages/actuator/tracing.adoc
