# Python / CPython 基础原理面试：20 道 Principal / Staff 级问题

> 面向 Principal / Staff 级后端工程师。这里的“基础”指语言与解释器的基础设施，不是语法入门。每题应能沿着 **语言语义 → CPython 数据结构与执行路径 → 边界条件 → 生产诊断或技术取舍** 展开，不涉及 Django、Flask 等应用框架。

## 版本与核对口径

- **主要依据：CPython 3.13 的常规、启用 GIL 的构建；实现细节以官方源码标签 `v3.13.0` 为锚点。** 本文源码链接不指向不断变化的 `main`。
- 官方 `/3.13/` 文档会随维护版本更新；若文档、PEP 的设计说明与具体实现有差异，优先核对目标构建和对应源码标签。**PEP 不是每个维护版本实现的逐行说明书。**
- 无特别说明时，“引用计数”“三代 GC”“pymalloc”“线程不能并行执行 Python 字节码”等描述都指上述常规 GIL 构建，不能直接套用到 free-threaded 构建或 PyPy。
- 标记为“语言保证”的内容适用于相应 Python 版本；标记为“实现细节”的内容不构成跨解释器、跨版本承诺。不要依赖具体对象地址、引用计数数值或字节码名称编写业务逻辑。
- 星级是对实际高级技术面试中出现频率的**经验性预估**，不是统计调查。同一星级内部也按预估频率排序；职位偏运行时、性能或平台基础设施时，后几题的权重会明显提高。
- 标准答案按要点压缩，但每题都包含不能仅靠背诵概念回答的实现机制和边界。正文短代码用于揭示语义，不是性能基准；验证范围见文末。

### 必须分开的版本事实

| 版本 / 构建 | 与本文相关的变化 |
|---|---|
| 3.2 起 | GIL 调度从旧的字节码计数式 check interval 改为基于时间间隔的切换请求，使用 `sys.setswitchinterval()`；**并非 3.11 才引入时间片**。时间间隔不是严格抢占期限。 |
| 3.4 起 | PEP 442 改善循环引用中的安全终结；不能继续笼统地说“带 `__del__` 的循环一定不能回收”。 |
| 3.6 / 3.7 | CPython 3.6 的紧凑 dict 保持插入顺序；**3.7 起插入顺序成为语言保证**，不再只是 CPython 实现细节。 |
| 3.11 起 | PEP 659 自适应特化解释器；帧实现显著重构；异常表机制减少正常路径上的异常处理设置成本；TaskGroup / ExceptionGroup 引入。 |
| 3.12 起 | PEP 684 提供每子解释器 GIL 的底层支持；PEP 683 引入永生对象机制；PEP 709 内联普通推导式；asyncio 可选 eager task factory 改变任务启动时机。 |
| 3.13 常规构建 | 本文主口径：仍有 GIL，循环 GC 使用 0 / 1 / 2 三代；默认不因“版本是 3.13”就自动启用 JIT。 |
| 3.13 free-threaded 构建 | PEP 703 对应的**实验性、可选构建**，不是把普通构建中的 GIL 开关随手关掉；对象布局、引用计数、容器同步与 GC 实现都有差异。 |
| 3.13 实验性 Tier 2 / JIT | 属于可选构建配置。Tier 1 字节码特化、Tier 2 微操作解释、JIT 机器码生成是不同层次。 |
| 3.14 的后续变化 | free-threaded 构建进入正式支持但仍可选；非 macOS Unix 的 multiprocessing 默认启动方式改为 forkserver，Windows / macOS 仍为 spawn。**这些不是本文 3.13 的默认行为。** |
| 3.14 GC 的维护版本差异 | 官方更新说明区分：3.14.0–3.14.4 使用年轻 / 老年代的增量 GC；3.14.5 起回退到 3.13 的分代 GC。因此不能只写“3.14 一律两代、threshold2 一律无效”；部署时还须区分构建类型。 |

核对入口：[3.2 调度变化][history32]、[3.13 更新说明][news313]、[3.14 更新说明][news314]。

## 目录：按预估面试频率排序

| 编号 | 题目 | 流行度 |
|---|---|---|
| [01](#q01) | GIL：保护范围、切换时机与线程安全 | ⭐⭐⭐⭐⭐ |
| [02](#q02) | 引用计数、循环 GC、终结器与对象复活 | ⭐⭐⭐⭐⭐ |
| [03](#q03) | threading / multiprocessing / asyncio 的成本模型 | ⭐⭐⭐⭐⭐ |
| [04](#q04) | dict 的紧凑布局、哈希探测与退化边界 | ⭐⭐⭐⭐⭐ |
| [05](#q05) | 生成器帧、协程、Task / Future 与取消 | ⭐⭐⭐⭐ |
| [06](#q06) | 对象布局、身份、缓存、驻留与 `__slots__` | ⭐⭐⭐⭐ |
| [07](#q07) | 描述符、属性查找与特殊方法查找 | ⭐⭐⭐⭐ |
| [08](#q08) | 闭包的 cell、晚绑定与装饰器的生命周期 | ⭐⭐⭐⭐ |
| [09](#q09) | 进程启动、pickle、共享内存与多线程 fork | ⭐⭐⭐⭐ |
| [10](#q10) | pymalloc、RSS、GC 调优与 `gc.freeze()` | ⭐⭐⭐⭐ |
| [11](#q11) | 浅拷贝 / 深拷贝的对象图语义 | ⭐⭐⭐ |
| [12](#q12) | C3 MRO、`super()` 与元类创建流程 | ⭐⭐⭐ |
| [13](#q13) | vectorcall、参数绑定与 `*args/**kwargs` | ⭐⭐⭐ |
| [14](#q14) | 异常、traceback、上下文管理与资源释放 | ⭐⭐⭐ |
| [15](#q15) | 迭代器、遍历时修改与惰性执行 | ⭐⭐⭐ |
| [16](#q16) | ceval、自适应特化、失效与 Tier 2 / JIT | ⭐⭐⭐ |
| [17](#q17) | C 扩展释放 GIL、引用所有权与线程状态 | ⭐⭐⭐ |
| [18](#q18) | PEP 703 无 GIL 构建的内部变化与扩展迁移 | ⭐⭐⭐ |
| [19](#q19) | 每子解释器 GIL 的隔离和兼容性边界 | ⭐⭐ |
| [20](#q20) | CPython / PyPy 差异与基于证据的性能选择 | ⭐⭐ |

---

<a id="q01"></a>
## 01. GIL 到底保护什么？为什么它既限制并行，又不能保证业务线程安全？

**预估流行度：⭐⭐⭐⭐⭐**

**问题：** 一个纯 Python CPU 密集任务从 1 个线程改成 8 个线程，吞吐下降。与此同时，服务中的共享字典仍然发生竞态。请解释这两件事为什么不矛盾，并说明什么时候线程能真正并行。

### 标准答案要点

- **GIL 是解释器内部状态的同步机制，不是业务事务锁。** 常规 CPython 中，持有 GIL 的线程才能执行通常要求 GIL 的 Python / C API 操作。它保护普通对象引用计数更新，以及依赖这种串行执行约束的对象和运行时状态；不是“给每个 Python 对象各加一把锁”，也不是把一段用户函数变成原子操作。
- **同一解释器的纯 Python 字节码不能由多个线程同时执行。** Python 栈帧、局部变量和线程状态仍各自存在，但执行权受 GIL 串行化。线程在不同 CPU 核之间迁移，并不意味着字节码获得了多核并行。
- **切换请求基于等待时间，但交接发生在解释器能够响应的安全点。** `ceval_gil.c` 中等待方通过条件变量等待，超出 interval 后请求持有方交出 GIL；持有方处理 eval breaker 等信号。默认间隔通常为 5 ms，可由 `sys.setswitchinterval()` 调整。现代字节码的检查点位置会变化，例如恢复执行、循环回边和部分调用路径；不能声称“每条字节码结束都必定切换”或“到 5 ms 必定抢占”。
- **历史口径要正确。** 基于时间的 GIL 调度自 3.2 引入；更早的 check interval 与字节码计数有关。3.11 的主要相关变化是解释器执行路径与特化等，不是时间间隔调度的起点。长时间不释放 GIL 的 C 调用可能让等待线程远超目标间隔。
- **释放 GIL 的典型场景：** CPython 封装的许多阻塞 I/O、等待锁 / 条件变量、部分压缩或数值计算，以及 C 扩展显式进入 allow-threads 区域。释放期间可与其他线程重叠；但不应把“在 C 中执行”理解为“自动释放 GIL”。
- **线程安全与字节码数量不能画等号。** `if key not in d: d[key] = build()` 是复合操作；自定义 `__hash__`、`__eq__`、属性访问或析构也可能执行 Python 代码、发生重入或让出执行权。某个内置操作在某版本的某条快速路径上不被打断，不构成可移植的业务原子性保证。
- **增加 CPU 密集线程可能变慢：** 锁竞争、唤醒和上下文切换增加；线程迁移和并发原生访问带来缓存局部性损失；工作没有并行化，调度成本却增加。不能把所有下降都归因于 GIL，要同时测 CPU 使用率、任务粒度、原生库线程数和调度开销。
- **真正的并行边界：** 释放 GIL 的原生计算、多进程、合适配置的每子解释器 GIL，以及 3.13 可选 free-threaded 构建。它们各有数据共享、兼容性和同步成本，不是无条件替换品。

**区分度追问：** 把 `sys.setswitchinterval()` 调到 1 μs 能解决问题吗？

**优秀回答信号：** 不会让字节码并行，也不能强制抢占一个持有 GIL 的长 C 调用；可能提高交接开销。需要先判断瓶颈与延迟目标，再选择并行边界，而不是把调度参数当加速开关。

**核对入口：** [GIL 源码][gil-src]、[线程状态与 GIL 的 C API][thread-api]、[历史调度变化][history32]。

<a id="q02"></a>
## 02. 引用计数与循环 GC 如何协作？终结器、对象复活和 C 扩展如何改变回收结果？

**预估流行度：⭐⭐⭐⭐⭐**

**问题：** 一个对象已离开作用域但没有释放；它参与循环引用并定义了 `__del__`。如何沿引用关系解释它的生命周期，而不是直接认定为“Python 内存泄漏”？

### 标准答案要点

- **引用计数跟踪强引用所有权，不是变量名数量。** 普通对象头中的 `ob_refcnt` 随新强引用的创建和销毁，通过 `Py_INCREF` / `Py_DECREF` 等操作变化；容器元素、帧局部变量、闭包和缓存都可持有强引用。“把对象传给函数就必定加一”过于粗糙：借用、所有权转移、临时引用和解释器优化会改变具体路径。
- **计数归零通常沿 `tp_dealloc` 路径释放对象。** 析构一个容器会对其元素 DECREF，可能形成级联释放；但终结器可能执行任意代码甚至复活对象，释放还涉及类型专属清理、弱引用和内存分配器。PEP 683 的永生对象，以及 free-threaded 的计数方案，都是“每次 INCREF 都修改同一个整数”模型的例外。
- **引用计数无法单独识别循环垃圾。** A 和 B 互相持有强引用，即便外部引用都消失，其计数仍非零。循环 GC 主要处理被追踪的容器，借助 C 类型的 `tp_traverse` 枚举强引用边；纯整数等不需要这种追踪，并非所有对象都在 GC 链表上。
- **核心算法是扣除候选集合内部引用。** 常规 GC 先把真实引用计数复制到临时 `gc_refs`，再遍历候选对象减去内部入边。仍有外部引用的对象及其可达对象被保留；剩余循环孤岛才是可回收候选。跨候选集合的引用按外部引用处理，这与“扫全进程内存找没用的地址”不同。
- **3.13 常规构建采用 0 / 1 / 2 三代。** 新追踪对象进入 0 代；在相应代的回收中存活后晋升，最老代继续留在 2 代。回收某代会覆盖它及更年轻代；“代龄”是回收经历，不是对象活了多少秒。
- **自动触发并非单一对象数量上限。** 0 代主要按 GC 相关分配与释放的净计数和 threshold0 判断；高代计数与低代回收次数相关。**本文 `v3.13.0` 的默认初始化是 `(2000, 10, 10)`**，不能直接沿用旧口径的 `(700, 10, 10)`；应以[固定标签的初始化源码][gc-init-src]及实际构建的 `gc.get_threshold()` 为准。源码还对 2 代使用 long-lived 对象比例限制，不能简单说“每 100 次 0 代就必定全量回收”。显式 `gc.collect(n)` 不依赖自动触发阈值。
- **PEP 442 自 3.4 改善循环终结。** 处理循环孤岛时包含弱引用处理、调用终结器、重新检查复活是否已打破孤岛的隔离，以及最终断开引用。不能把旧版本“有 `__del__` 的循环常进入不可回收垃圾”的结论套用到现代 Python。某些扩展的旧式 `tp_del` 和错误的 GC 协议实现仍是例外。
- **诊断要区分不同保留原因。** 可达的缓存、保存的 traceback、闭包和复活对象不是循环 GC 能随意回收的垃圾；C 扩展遗漏 DECREF 或漏报 `tp_traverse` 边可能是真泄漏。`gc.DEBUG_SAVEALL` 会故意把不可达对象留在 `gc.garbage`，此时 garbage 非空也不是“GC 坏了”的证据。

**版本边界：** 上述三代策略不能直接套用到 3.13 free-threaded 的非分代循环收集器；3.14 还需区分维护版本，见文首表格。

**区分度追问：** `__del__` 把 `self` 放回全局变量后，再次变成不可达，是否会再次调用 `__del__`？

**优秀回答信号：** 先区分 GC-tracked 类型、finalized 标记和释放路径；对常见 GC-tracked Python 实例，CPython 通常保留已终结标记，不再次终结。不能承诺所有扩展类型、所有解释器都相同，也不应靠复活管理资源。

**核对入口：** [常规 GC 源码][gc-src]、[gc 接口][gc-api]、[PEP 442][pep442]、[PEP 683][pep683]。

<a id="q03"></a>
## 03. threading、multiprocessing、asyncio 的真实并行边界与成本模型是什么？

**预估流行度：⭐⭐⭐⭐⭐**

**问题：** 如何为 I/O 密集、纯 Python CPU 密集、原生数值计算三类任务选择并发模型？为什么仅说“I/O 用线程、CPU 用进程”不足以做 Staff 级决策？

### 标准答案要点

- **先把工作分段：** Python 字节码计算、持有 GIL 的 C 计算、释放 GIL 的 C 计算、阻塞等待、序列化与内存复制。业务标签“CPU 密集”不能说明时间究竟花在哪个执行域。
- **threading：** 共享地址空间，传递对象通常无需 pickle，但共享可变对象需要同步。可重叠释放 GIL 的阻塞 I/O，也能并行执行释放 GIL 的原生计算；常规构建中的纯 Python CPU 段仍受串行限制。大量线程还消耗线程栈、调度资源和连接数。
- **multiprocessing：** 每个进程有独立解释器和 GIL，可并行 Python 计算；代价是启动、IPC、序列化、复制和独立堆。任务过小会被派发成本吞没；应评估批处理、长寿命 worker 和数据驻留，而不只是进程数。
- **asyncio：** 一个事件循环线程在 awaitable 挂起时调度其他任务，利用非阻塞 I/O 事件或异步完成通知管理大量等待。它不自动把同步函数变成异步，也不让同一循环中的 CPU 段并行；一个长循环或阻塞调用会拖慢所有任务的尾延迟。
- **调度器只是边界的一部分。** 把阻塞 I/O 放入 `asyncio.to_thread()` 可以避免堵塞循环，但纯 Python CPU 任务在线程池中仍受 GIL 限制；进程池能并行，却要支付传输成本。原生库释放 GIL 时，线程池反而可能更便宜。
- **容量和反压比“多开 worker”更重要。** 有界队列 / semaphore、超时、取消、连接池和任务粒度决定内存峰值与排队时间。创建十万个 Task 不意味着可以同时持有十万个数据库连接或大型结果对象。
- **警惕嵌套并行。** 外层多个进程或线程乘以内层 BLAS / OpenMP 原生线程，可能导致超额订阅、缓存争用和内存带宽饱和。关闭 GIL 也不会消除这些限制。
- **用吞吐和尾延迟共同验证。** 固定 CPU 配额、数据规模、序列化量和原生线程配置，测 wall time、process CPU time、RSS / PSS、排队时间和 p95 / p99。架构选择往往是“asyncio 管 I/O + 有界计算池”，不是三选一。

**区分度追问：** 一个释放 GIL 的大矩阵运算用 8 个进程，为什么比 8 个线程慢？

**优秀回答信号：** 能同时考虑数据复制 / pickle、每进程原生线程池、工作集大小、内存带宽，以及线程共享只读输入的优势；不会只重复“CPU 用进程”。

**核对入口：** [multiprocessing][mp-api]、[asyncio Task 接口][asyncio-api]、[GIL 与线程状态][thread-api]。

<a id="q04"></a>
## 04. dict 为什么通常快？紧凑布局、共享键、哈希探测和删除有什么边界？

**预估流行度：⭐⭐⭐⭐⭐**

**问题：** 为什么一个平均 O(1) 的字典会出现性能退化、内存偏大，甚至在查找期间发生重入？“字典有序”究竟保证什么？

### 标准答案要点

- **哈希表不直接等于一组满尺寸键值槽。** 现代紧凑 dict 的 `PyDictKeysObject` 包含索引区和 entries；索引区指向较紧凑的条目区。通常 entries 保留插入顺序，而哈希索引负责快速定位。索引宽度会随表大小变化，布局是实现细节。
- **combined 与 split table 有不同用途。** 普通字典通常在 entries 中保存键值；某些实例属性字典可共享键表、各自保存值，降低大量同类实例的重复开销。3.13 还使用 managed dict / inline values 等优化；不能假定每个实例刚创建就分配一张独立完整哈希表。共享键场景仍需维护每个实例自己的插入顺序。
- **查找采用开放寻址与 perturb 探测。** 首次位置由 hash 和表掩码确定，冲突后结合 perturb 位继续探测；不是 Java HashMap 的链表 / 红黑树桶模型。表需保留空槽才能终止查找，常见可用负载上限约为 2/3，扩容和重建按当前布局规则进行。
- **删除不能直接把探测位置变成从未使用的空槽。** 常规 combined table 会留下 dummy 等状态，避免截断后续冲突链；条目也可能留下空洞。大量删除后表不保证马上缩小，重新插入可能触发重建。因此 `len(d)` 很小不代表底层分配也小。
- **平均 O(1) 有前提。** 哈希分布、比较成本和负载正常时成立；恶意同 hash 键、自定义昂贵 `__eq__`、扩容及频繁 churn 都可放大成本。str / bytes 的哈希随机化和字符串哈希缓存有帮助，但不会自动修复自定义类返回常量 hash 的问题。
- **键的相等与哈希必须一致且稳定。** 相等对象应有相同 hash；键入表后若影响 hash / equality 的状态改变，可能再也无法按正常查找找到它。`True == 1` 且 hash 相同，所以它们会定位同一逻辑键；重新赋值通常替换值而保留原键对象。
- **查找可能调用用户代码。** 自定义 hash / equality 会执行 Python，甚至修改字典或发生重入。CPython 的相关路径需要持有合适引用并检查表变化；“查找只读，因此无需考虑副作用”是错误假设。
- **有序性的准确边界：** 3.7 起保证插入顺序；更新已有键不改变顺序，删除后重新插入移动到末尾。顺序不等于排序；普通 dict 的相等比较不要求插入顺序相同；set 不因此拥有同样的有序语言保证。

```python
d = {1: "int"}
d[True] = "bool"
assert len(d) == 1
assert list(d.items()) == [(1, "bool")]
```

**区分度追问：** 把一个巨大 dict 删除到只剩 10 项，为什么 RSS 没降？

**优秀回答信号：** 先解释字典容量、dummy / entries 空洞，再区分对象释放、分配器保留和进程 RSS；不能承诺删除必然缩容，更不能用 `gc.collect()` 当哈希表压缩器。

**核对入口：** [dictobject.c][dict-src]、[内置类型与 dict 语言保证][stdtypes-api]。

<a id="q05"></a>
## 05. 生成器与协程如何保存执行状态？Task、Future、取消和事件循环如何协作？

**预估流行度：⭐⭐⭐⭐**

**问题：** 一个协程执行到 `await` 后究竟保存了什么？为什么某些 `await` 不会让其他任务运行，CPU 循环又为什么无法被 asyncio 自动抢占？

### 标准答案要点

- **生成器拥有可挂起的执行状态。** 调用生成器函数先得到生成器对象；其状态包括指令位置、局部变量 / cell、求值栈和异常相关状态。`yield` 返回控制权但不销毁这些状态；`send()`、`throw()`、`close()` 走不同的恢复或异常注入路径。
- **3.11+ 要区分内部帧和可见帧对象。** `_PyInterpreterFrame` 是执行记录；生成器 / 协程的内部帧由相应堆对象持有，能够跨挂起存活。`PyFrameObject` 是用于反射、调试等的 Python 可见包装，可按需物化。不能沿用“每次调用都立刻分配一个完整 PyFrameObject”的旧模型，也不能说 yield 把整个 C 调用栈搬到了堆上。
- **原生协程、生成器和异步生成器不是同一种协议。** 原生协程使用 await；普通生成器使用迭代与 send；异步生成器通过 `__aiter__` / `__anext__` 返回异步迭代结果。`async def` 若含 yield，则生成的是异步生成器，不是普通 coroutine。
- **await 通过 awaitable 协议推进。** 对一般 awaitable，`__await__()` 返回迭代器；解释器沿 await 链推进或暂停。asyncio Future 的等待迭代器会在未完成时 yield 给 Task，并建立等待关系；“await 直接启动一个新线程”不成立。
- **Task 驱动协程，Future 表示完成状态。** Task 类似一个管理协程的 Future，通过 `send(None)` 或 `throw(exc)` 推进一步；若等待未完成 Future，则挂起推进并注册完成回调；Future 完成后把结果或异常送回协程。源码中的 `_fut_waiter`、step / wakeup 路径比只背“pending / done”更能说明控制流。CPython 通常使用 `_asyncio` C 加速实现，Lib 中有可读的对应逻辑。
- **单线程循环靠协作让出，不保证每个 await 都切换。** 等待已完成 Future、或一个不发生挂起的 await 链，可以继续执行当前协程。I/O 等待在 POSIX 常由 selector 多路复用，Windows 常使用 proactor 完成通知；“所有平台都用 epoll”不正确。
- **取消是异常注入请求，不是强制杀死。** `Task.cancel()` 会安排在后续推进时注入 `CancelledError`，也可能取消当前等待对象；协程可延迟处理或吞掉它。CPU 循环不挂起时，循环线程没有机会处理其他任务的取消请求。`CancelledError` 自 3.8 起继承 BaseException，清理应放 finally，并通常重新传播取消。
- **挂起帧会保留数据。** 大局部变量、异常、闭包或一直未完成的 Future 可让协程对象持有大量内存。TaskGroup 提供结构化生命周期和失败传播，但不能抢占 CPU，也不能替代有界并发与资源清理。

下面只展示“已完成的 Future 不必让出执行权”，使用默认、非 eager 的任务工厂：

```python
import asyncio

async def main():
    loop = asyncio.get_running_loop()
    loop.set_task_factory(None)
    future = loop.create_future()
    future.set_result(42)
    events = []

    async def other():
        events.append("other")

    task = asyncio.create_task(other())
    assert await future == 42
    assert events == []
    await task
    assert events == ["other"]

asyncio.run(main())
```

**版本边界：** 3.12 引入的可选 eager task factory 可在创建 Task 时同步推进协程，因此不能无条件断言“create_task 后，任务一定到下一轮循环才开始”。

**区分度追问：** `await slow()` 中的 `slow()` 是 async 函数，但里面只做 10 秒纯 Python 计算，会发生什么？

**优秀回答信号：** async 语法不等于真正挂起；循环被阻塞，其他任务、定时器与取消都受影响。应把计算移到合适的执行域，或在允许的任务粒度上主动让出，而不是给同步计算随手套 async。

**核对入口：** [帧布局][frames-src]、[生成器实现][gen-src]、[Task][tasks-src]、[Future][futures-src]、[C 加速实现][async-c-src]、[asyncio 接口][asyncio-api]。

<a id="q06"></a>
## 06. Python 对象到底占多少内存？身份、缓存、驻留和 `__slots__` 如何影响判断？

**预估流行度：⭐⭐⭐⭐**

**问题：** 为什么小整数的 `is` 经常为 True，大整数有时也为 True？为什么两个字段的实例可能比预期大很多？请从对象布局解释，不要只说“Python 一切皆对象”。

### 标准答案要点

- **常规对象头的核心是引用计数与类型指针。** `PyObject` 的典型字段是 `ob_refcnt` 和 `ob_type`；很多变长类型还有额外大小信息与载荷。常见 64 位常规构建中核心头部约 16 字节，但 debug / ABI / 类型布局会改变实际大小，free-threaded 头部也不同；头部大小不等于完整对象大小。
- **容器常存放对象指针，不是内联值。** list 的元素数组是指针数组，整数本身是独立 PyLong 对象；还要考虑容器头、容量冗余、GC 前缀、对齐和分配器粒度。`sys.getsizeof()` 主要测对象自身，不递归累计所有引用对象，也不能直接等同于 RSS 增量。
- **小整数缓存是 CPython 实现细节。** 本文构建预分配通常为 -5 到 256（含端点）的整数对象；多次构造可能得到同一对象。不是语言要求，也不能推广到任意整数或所有解释器。整数是不可变且任意精度的，超过机器字大小后还要存储额外数位。
- **大整数的身份结果也不能武断预测。** 同一代码对象的常量复用、编译器折叠、同一个原对象的传播，都可能让两个“大整数”引用相同对象。REPL 分开编译与同一模块编译也可能不同。`is` 比较对象身份，`==` 调用值相等协议；值比较不能用 is 替代。
- **字符串驻留让相同内容复用规范对象。** 标识符或某些编译期字符串可能被驻留，`sys.intern()` 可显式请求；不是所有运行时字符串都自动驻留。应保留返回值作为后续使用对象；不能把 intern 当作有容量上限的业务缓存。是否永生及表的所有权还需区分版本与构建。
- **PEP 683 引入永生对象，打破朴素计数直觉。** 一些长寿命核心对象的 INCREF / DECREF 不再按普通可回收对象修改计数，减少共享热点写入等成本。`sys.getrefcount()` 自己也会产生临时引用；其结果不能当作外部强引用数量的精确业务指标。
- **`__slots__` 为命名属性配置固定存储位置和 member descriptor。** 在没有继承来的 dict、没有显式加入 `__dict__` 的情况下，可省去动态实例属性字典；属性通过描述符访问固定偏移。节省的是属性容器 / 存储布局，不会把每个 slot 引用的 Python 值变成内联 C 整数，也不会消除对象头或 GC 成本。
- **slots 的继承边界很重要。** 基类已有实例 dict 时，子类加 slots 不能把它删掉；子类未声明 slots 可能重新获得 dict；需要弱引用时通常需安排 `__weakref__`；某些多基类非空 slot 布局冲突。基类和子类重复 slot 名也不是推荐用法。

**区分度追问：** 一百万个二字段对象，如何估算 slots 能省多少，而不是背一个固定百分比？

**优秀回答信号：** 固定目标版本和构建，区分共享键 / inline values、字段引用对象、GC 与 allocator 开销；比较批量分配前后 tracemalloc 和 RSS / PSS，避免重复计算共享值，也不只测一个刚创建的实例。

**核对入口：** [对象头][obj-header]、[小整数缓存][smallint-src]、[数据模型与 slots][datamodel-api]、[sys.intern][sys-api]、[PEP 683][pep683]。

<a id="q07"></a>
## 07. 属性查找到底经过哪些步骤？描述符与特殊方法查找为何不能混为一谈？

**预估流行度：⭐⭐⭐⭐**

**问题：** 给实例字典写入一个与 property 同名的属性，为什么读取时仍得到 property 的结果？为什么给实例设置 `__len__`，`len(instance)` 可能仍不调用它？

### 标准答案要点

- **默认实例读取入口是 `object.__getattribute__` 对应路径。** CPython 常规通用实现位于 `PyObject_GenericGetAttr` / `_PyObject_GenericGetAttrWithDict`。先沿类型 MRO 找到同名类属性，再结合描述符类别与实例存储决定返回值；不是先遍历所有类的所有描述符。
- **读取优先级应精确表述：** MRO 中找到的、具有 getter 的数据描述符 → 实例属性存储 → 非数据描述符的 `__get__` → 普通类属性；全部失败时产生 AttributeError，外层属性访问机制才可能调用 `__getattr__`。`__getattr__` 不是默认查找的第一步。
- **数据描述符的判定不能只背“有 get 和 set”。** CPython 用描述符类型的 `tp_descr_set` 判断数据描述符，对应实现 `__set__` 或 `__delete__`。读取时还要有 `tp_descr_get` 才能走优先 getter 路径；一个只定义 setter、没有 getter 的对象，其读取行为不能套用简化口诀。
- **优先级是为了让描述符控制字段不变量。** property 即使没有用户 setter，也仍是数据描述符，写入时可拒绝赋值；实例 dict 中的同名值不能正常遮蔽它。slot 的 member descriptor 也是这种机制，而不是另起一套无关的属性访问规则。
- **普通函数是非数据描述符。** 通过实例访问时绑定 self，通常产生 bound method；通过类访问时返回函数。直接的 `obj.method()` 可能被解释器优化为分离 callable 与 self，避免物化临时 bound method，但语义不变。
- **property / classmethod / staticmethod 都基于描述符。** property 管理 getter / setter；classmethod 把实际访问的类绑定为首参数；staticmethod 不自动绑定实例或类。它们在存储、查找和绑定行为上不同，不能都概括为“装饰器把函数改了”。
- **特殊方法的隐式调用往往从类型槽查找。** `len(obj)`、算术和迭代等操作通常通过类型的相应 slot，而非普通 `obj.__getattribute__('__len__')`；给实例单独写同名方法通常不会影响隐式操作，也可能绕过自定义实例 getattribute。
- **覆盖查找入口会改变协议。** 自定义 `__getattribute__` 若不委托 `super().__getattribute__`，可能绕开描述符逻辑，且读 self 的属性容易递归。类对象的属性访问还涉及元类的数据描述符等规则，不能直接套用实例读取顺序。

```python
class NonData:
    def __get__(self, instance, owner):
        return "non-data"

class Data:
    def __get__(self, instance, owner):
        return "data"

    def __set__(self, instance, value):
        raise AttributeError("read-only")

class Example:
    loose = NonData()
    strict = Data()

obj = Example()
obj.__dict__.update(loose="instance", strict="instance")
assert obj.loose == "instance"
assert obj.strict == "data"
```

**区分度追问：** `cached_property` 为什么通常能被实例属性覆盖，而普通只读 property 不行？

**优秀回答信号：** 前者通常是非数据描述符，缓存结果写入实例 dict 后可遮蔽它；后者仍有数据描述符 setter slot。还应指出需要实例存储、slots 和并发边界：3.12 起 cached_property 移除了早期的 per-property 锁，竞争下 getter 可能执行不止一次，需要幂等计算或自行同步，不能继续承诺“每实例只算一次”。

**核对入口：** [通用属性查找][obj-src]、[类型槽][type-src]、[描述符与特殊方法][datamodel-api]、[cached_property 版本差异][functools-api]。

<a id="q08"></a>
## 08. 闭包究竟捕获什么？cell、默认参数与装饰器如何造成晚绑定和内存保留？

**预估流行度：⭐⭐⭐⭐**

**问题：** 为什么循环里生成的多个函数返回同一个最终值？把值改成默认参数为什么有效？一个只包了一层的装饰器，又为什么可能延长大对象的生命周期？

### 标准答案要点

- **作用域分类主要在编译阶段决定。** 编译器符号表判断 local、global、free、cell 等；函数内赋值通常使名称成为局部，哪怕读取发生在赋值之前，也不会自动回退到外层，可能产生 UnboundLocalError。`global` / `nonlocal` 会改变编译结果，不是运行时搜索提示。
- **被内层引用的外层局部提升为 cell。** 外层 code 的 `co_cellvars`、内层的 `co_freevars` 记录布局；内层函数的 `__closure__` 是 cell 元组。cell 持有当前绑定对象，而非在函数定义时复制其值；`LOAD_DEREF` / `STORE_DEREF` 等路径访问这个间接层。
- **同一次外层调用中的多个闭包可共享同一 cell。** for 迭代通常反复更新同一局部绑定，因此闭包晚些执行时看到最终值。不同外层调用通常创建不同的 cell 组。若 lambda 定义在模块级循环，它可能读的是 global，不能把所有晚绑定示例都解释成 closure cell。
- **默认参数表达式在函数创建时求值。** `lambda i=i: i` 把当时引用放入默认参数，函数体读取自己的局部参数，而非原循环 cell。它保存的是引用，不是深拷贝；默认值是可变对象时，后续原地修改仍可见，默认可变参数也会跨调用共享。
- **装饰器是函数对象上的组合与替换。** 函数对象创建后按由内向外的次序应用装饰器，名称最终绑定到返回对象；wrapper 若闭包捕获原函数、配置或大缓存，就延长其生命周期。模块级装饰通常发生在模块执行期间，class 装饰在类创建之后应用。
- **`functools.wraps` 修复的是部分元数据和 introspection 链。** `__wrapped__` 帮助工具解包，但不会删除 wrapper 调用层、自动保留原生 coroutine / generator 的执行协议，或让包装开销消失。签名看起来相同也不代表底层参数转发零成本。
- **工程风险是对象图而非语法本身。** 缓存 bound method 会持有实例，闭包会持有 cell 中的数据，递归 wrapper 或注册回调可形成循环；引用计数与 GC 能处理一部分不可达图，但仍可达的注册表和缓存必须显式解除。

```python
def make_late():
    functions = []
    for i in range(3):
        functions.append(lambda: i)
    return functions

def make_fixed():
    return [lambda i=i: i for i in range(3)]

late = make_late()
assert [f() for f in late] == [2, 2, 2]
assert late[0].__closure__[0] is late[1].__closure__[0]
assert [f() for f in make_fixed()] == [0, 1, 2]
```

**版本边界：** 3.12 的推导式内联改变部分帧和字节码结构，但不意味着推导式中的闭包变成按值捕获，也不破坏循环变量的作用域隔离。

**区分度追问：** 默认参数改成 `items=items` 后，原列表 append 一个元素，闭包还会看到吗？

**优秀回答信号：** 会，保存的是同一列表引用；若需要快照应明确浅 / 深复制语义。重新绑定外层名称与原地修改同一对象是两种不同操作。

**核对入口：** [符号表][symbols-src]、[cell 相关字节码][bytecodes-src]、[函数与作用域的数据模型][datamodel-api]、[PEP 709][pep709]。

<a id="q09"></a>
## 09. fork、spawn、forkserver 有何本质区别？pickle、共享内存和多线程 fork 的风险在哪里？

**预估流行度：⭐⭐⭐⭐**

**问题：** 父进程加载了 4 GB 数据后启动 worker。为什么换启动方式会改变内存和启动耗时？为什么 fork 后未修改数据，PSS 仍可能增长？

### 标准答案要点

- **fork 是地址空间快照与 COW，不是 Python 对象的持续共享。** 子进程继承父进程内存映射，初始物理页可共享；任一进程写页后分离。父进程后续新增 / 修改对象不会自动出现在子进程里；独立堆也不能靠普通 list 实现跨进程实时通信。
- **“只读 Python 数据”仍可能导致写页。** 引用计数增减、GC 元数据写入、分配器活动都会触碰包含对象的页面，而不仅是业务字段赋值。PEP 683 永生对象和 `gc.freeze()` 可减少部分写入，但不会把任意对象图变成完全 COW 友好。
- **spawn 启动新解释器并重建必要状态。** 启动较慢，没有直接继承父进程大型堆的 COW 优势；目标函数和参数通常需要 pickle，并要求可在子进程导入 / 重建。模块顶层副作用可能再次执行，需正确使用 `if __name__ == '__main__':`；局部函数和 lambda 通常不能被标准 pickle 按导入名称重建。
- **forkserver 从专门服务器 fork。** 请求进程把启动信息发送给服务器，子进程继承的是服务器的地址空间，**不是调用方任意时刻的全部堆**。预加载模块可帮助共享，但其导入副作用若启动线程，会影响服务器安全性；不能无条件说服务器永远只有一个线程。
- **多线程进程 fork 的危险来自消失的线程。** 子进程通常只保留调用 fork 的线程，却继承了其他线程可能持有的 mutex、malloc / stdio / 原生库锁。锁的持有者不再存在，可导致死锁。CPython 会重置部分自身状态，但无法自动修复所有扩展和外部库；at-fork 钩子也不是万能补丁。
- **pickle 要求不只取决于启动方式。** fork 直接启动 Process 的初始 target / 状态可能通过继承获得；但 Pool 派发任务、Queue / Pipe 传递普通对象通常仍会序列化。`multiprocessing.Queue` 还可能用后台 feeder thread，put 返回不等于对象已完成序列化和送达。
- **共享内存共享的是字节，不是通用 PyObject 图。** `SharedMemory` 可用来承载有明确布局的数组或缓冲区；不能把 Python 对象指针、引用计数或任意内部地址当成可跨进程共享的结构。布局、同步、close / unlink 与异常退出清理需要设计；Manager 则是服务进程代理 RPC，不是零拷贝共享堆。
- **默认方式必须报平台与版本。** 3.13：Windows / macOS 默认 spawn，其他支持平台上的 POSIX 通常默认 fork；3.12 起可检测的多线程 fork 会有弃用警告。3.14 非 macOS Unix 默认改为 forkserver；库应接收或选择 context，不应擅自改变全程序全局启动方式。

**区分度追问：** 用 forkserver 后，为什么主进程先加载的大对象不再低成本出现在 worker 中？

**优秀回答信号：** 能明确区分服务器堆与请求方堆，并讨论服务器预加载、worker 数据驻留或共享缓冲区，而不是只说“forkserver 也是 fork，因此一定共享父对象”。

**核对入口：** [启动方式与 IPC][mp-api]、[SharedMemory][shm-api]、[freeze][gc-api]、[3.14 默认方式变化][news314]。

<a id="q10"></a>
## 10. 对象已释放，RSS 为什么不降？pymalloc、碎片、GC 调优与 freeze 如何解释？

**预估流行度：⭐⭐⭐⭐**

**问题：** 服务短时处理大量请求后 Python 对象数下降，但 RSS 维持高位。是否应该每次请求调用 `gc.collect()`，或直接禁用 GC？

### 标准答案要点

- **先分清三个生命周期。** 对象不可达 / 被析构、其内存块归还 Python 分配器、底层页归还操作系统是不同事件。Python 对象数量下降不保证 RSS 同步下降；长寿命对象、碎片、类型 freelist 和 libc allocator 都可能保留内存。
- **常规 pymalloc 优化小块请求。** 通常处理不超过 512 字节的分配，按 size class 将 block 组织在 pool 中，再由 arena 提供空间；较大请求走底层分配路径。官方文档的常见 arena 大小是 64 位 1 MiB、32 位 256 KiB，不要把旧实现中某个 pool / arena 尺寸当作全版本事实。
- **碎片可能把大量页钉住。** 一个 arena 中仍有少量存活块，就不一定能整体归还；freelist 和系统分配器也会影响回收。GC 即使释放了循环对象，也不负责强制压缩全部对象或搬迁常规 CPython 堆。
- **GC 调优应证明收益。** 高分配吞吐服务可能频繁扫描大量可达容器；提高 threshold0 或高代阈值可降低扫描频率，但增加循环垃圾滞留和峰值内存。使用 `gc.callbacks`、`gc.get_stats()`、暂停时长、循环垃圾量及 p99 验证，不能只看一次微基准。
- **禁用自动 GC 不等于禁用引用计数。** `gc.disable()` 后普通计数归零仍会释放，但不可达循环可能持续堆积；可在受控空闲阶段显式回收。`gc.set_threshold(0, ...)` 禁用自动收集；没有“把某个高代阈值设为 0 就单独禁用该代”的通用语义，高代零阈值反而可能使触发更积极。
- **每请求全量 collect 常常适得其反。** 强制扫描长寿命图并清理部分 freelist，会增加延迟和之后的重新分配成本；若根因是可达缓存或原生缓冲区，它还没有针对性。应建立泄漏 / 高水位 / 碎片的证据链。
- **freeze 的 fork 模式有具体顺序。** 官方建议父进程较早 `gc.disable()`，在 fork 前 `gc.freeze()`，子进程较早 `gc.enable()`；冻结对象进入永久代，未来循环扫描忽略它们，减少 GC 修改老对象元数据引起的 COW，并配合减少父进程内存页上的空洞。
- **freeze 不是永生或万能共享。** 普通引用计数归零仍可释放冻结对象；冻结的循环若之后不可达，循环 GC 不会继续扫描它，可能长期保留直到解除冻结。引用计数和用户 / 扩展写入仍会触发 COW。它适合经过控制的长寿命对象图，不宜把不断变化的请求对象全部冻结。
- **工具也有观测边界。** tracemalloc 适合比较被追踪的 Python 分配快照，不覆盖所有原生库内存；RSS 包含共享页，用多进程场景的 PSS 更有解释力。必要时结合 Memray 原生分配追踪、操作系统映射与 allocator 诊断。3.13 free-threaded 使用 mimalloc 等不同机制，不能直接套用 pymalloc 几何解释。

**区分度追问：** tracemalloc 几乎稳定而 RSS 持续线性增长，接下来查哪里？

**优秀回答信号：** 不立刻断言是 C 扩展泄漏；先核对 tracer 覆盖范围、共享映射、线程栈、原生缓存和 allocator 保留，再通过原生分配堆栈与映射变化定位。

**核对入口：** [内存分配器][mem-api]、[gc / freeze 接口][gc-api]、[常规 GC][gc-src]、[free-threaded GC][gc-free-src]。

<a id="q11"></a>
## 11. 浅拷贝与深拷贝如何处理对象图？别名、循环、memo 和外部资源有哪些陷阱？

**预估流行度：⭐⭐⭐**

**问题：** 深拷贝后，两个原先共享的子列表会不会变成两个独立列表？为什么深拷贝不等于“彻底复制所有资源并得到线程安全快照”？

### 标准答案要点

- **赋值不复制对象。** 名称绑定另一个引用；浅拷贝通常新建外层容器并复用内部对象引用。因此修改外层成员与原地修改共享子对象会产生不同结果。
- **deepcopy 遍历的是对象图，不是假定无共享的树。** `memo` 按原对象身份记录已经复制的对象；再次遇到同一原对象时返回同一副本，既处理循环，也保留同一次复制中的别名关系。把每条路径都独立复制会破坏图语义并可能无限递归。
- **容器复制需及早登记。** 例如列表先创建空副本并放入 memo，再递归复制元素，自引用才能指回新列表。tuple 等不可变容器有专门路径，若元素无需替换，可能直接复用原 tuple；不可变不等于其整个可达图不可变。
- **不是每种对象都产生新对象。** 函数、类及一些原子不可变值通常复用原对象；模块、文件、socket、锁等外部资源不能指望自动得到独立可用副本。进程 / 线程安全需要协议，而不是 deepcopy 魔法。
- **用户钩子改变结果。** `__copy__`、`__deepcopy__(memo)`、reduction / reconstruction 协议可控制复制。自定义 deepcopy 必须正确处理 memo 与子对象；可以有意保留共享服务或连接，但要清楚这是语义选择。
- **成本取决于唯一对象和边，不只顶层长度。** 大图、深递归、昂贵钩子会带来分配、时间和递归深度风险。两个独立的 deepcopy 调用通常使用不同 memo，不会自动保留跨调用共享。
- **复制不是一致性快照。** 遍历可能调用用户代码，而源图在多个步骤之间被其他线程修改；即使有 GIL，也不构成多对象事务。需要锁、不可变结构、版本化快照或明确的序列化协议。

```python
import copy

shared = []
original = [shared, shared]
clone = copy.deepcopy(original)
assert clone[0] is clone[1]
assert clone[0] is not shared

cycle = []
cycle.append(cycle)
cloned_cycle = copy.deepcopy(cycle)
assert cloned_cycle[0] is cloned_cycle
```

**区分度追问：** 为什么自行实现 `return [deepcopy(x) for x in items]` 可能破坏共享关系？

**优秀回答信号：** 每个子调用默认新建 memo，原先跨元素共享的对象可能被复制多次；应在一次图复制中传递同一 memo，同时正确登记外层容器。

**核对入口：** [copy.py 的 dispatch、memo 和 reconstruction][copy-src]。

<a id="q12"></a>
## 12. C3 MRO、`super()` 与元类如何协作？多重继承和类创建的失败边界是什么？

**预估流行度：⭐⭐⭐**

**问题：** 菱形继承中的 `super()` 为什么不是“调用我的直接父类”？两个单独合法的继承层次组合后，又为什么可能无法创建类？

### 标准答案要点

- **C3 保留局部优先顺序与单调性。** 对类 C，MRO 可概括为 `C + merge(MRO(B1), ..., MRO(Bn), [B1, ..., Bn])`。merge 选择不出现在任何其他候选列表尾部的头；若没有合法头，就说明顺序约束冲突，类创建报错。它不是简单 DFS 或 BFS。
- **顺序冲突与内存布局冲突不同。** 某些 bases 会提出互相矛盾的先后顺序；另一些多重继承即使 MRO 可线性化，仍可能因不兼容的实例布局 / 非空 slots 失败。解决方案不能都叫“调整继承顺序”。
- **`super(T, obj)` 从实际对象类型的 MRO 中 T 之后开始。** 下一站可能是兄弟分支，而非 T 的某个直接 base。零参数 super 使用编译器提供的 `__class__` cell 和当前首参数；它没有把固定父类地址硬编码到调用里。
- **协作式多重继承要求每一环配合。** 每个参与方法应按协议消费自己的参数、把剩余参数传下去并调用 super；硬编码 `Base.method(self)` 可绕过下一环或重复执行公共基类，不能与协作链随意混用。
- **元类是创建类对象的类型。** 先解析 bases（包括必要时的 `__mro_entries__`），选择兼容的最派生元类，再经 `__prepare__` 准备命名空间，执行类体，调用元类创建 / 初始化类；type 创建过程中建立布局 / MRO 并触发 `__set_name__`、`__init_subclass__` 等钩子。类装饰器在创建完成后应用。
- **元类冲突有严格兼容条件。** 候选元类必须兼容各基类的元类，通常要求为其子类；不是“最左边的元类赢”。只有确实需要控制类创建时才用元类，普通登记 / 校验往往可用 `__init_subclass__` 或描述符。
- **不能丢失编译器的 class cell。** 类体使用零参数 super 或 `__class__` 时，命名空间可能有 `__classcell__`；自定义元类修改命名空间并调用 type.__new__ 时，必须正确传递它，否则会破坏闭包绑定并报错。
- **运行时查找依赖 MRO 与缓存失效。** 类型存有 `tp_mro` 等信息，类型属性变更会影响相应查找缓存 / version tag。随意动态修改基类不是只改一个 Python 列表，需要检查布局并更新派生类相关状态。

```python
class A:
    def route(self):
        return "A"

class B(A):
    def route(self):
        return "B>" + super().route()

class C(A):
    def route(self):
        return "C>" + super().route()

class D(B, C):
    pass

assert D().route() == "B>C>A"
assert D.__mro__ == (D, B, C, A, object)
```

**区分度追问：** 为什么 B 中的 super 在 `B()` 和 `D()` 上可能走不同的下一站？

**优秀回答信号：** 编译时确定的是起点 B，运行时查的是首参数实际类型的 MRO；B 实例下一站 A，D 实例下一站 C。

**核对入口：** [C3 推导][mro-api]、[typeobject.c][type-src]、[类创建协议][datamodel-api]。

<a id="q13"></a>
## 13. Python 函数调用为何昂贵？vectorcall、参数绑定与 `*args/**kwargs` 如何影响成本？

**预估流行度：⭐⭐⭐**

**问题：** 为什么普通 `f(a, b)` 不一定创建参数 tuple / dict，而把它包成 `wrapper(*args, **kwargs)` 却仍有额外成本？请区分调用方、协议层和被调用函数。

### 标准答案要点

- **传统 tp_call 协议以 tuple 和 dict 传参。** 构造临时容器再拆开会增加分配和指针处理。PEP 590 的 vectorcall 用连续参数指针数组、位置参数数量及关键字名 tuple 描述调用；关键字值跟在数组里，常见快速路径无需先造 kwargs dict。
- **vectorcall 是传输协议，不是“调用没有成本”。** 仍需定位 callable、处理绑定、检查参数、建立执行记录并解释函数体；不是所有 callable 都支持同一快路径。内置 C 函数的 METH_FASTCALL 等约定也与减少打包相关，但不能推断所有 C 函数都支持任意关键字。
- **Python 函数绑定由解释器执行。** `_PyFunction_Vectorcall` 进入 `_PyEval_Vector` 等路径，按 code 元数据填充位置参数、keyword-only 参数和默认值，检测遗漏、重复和未知关键字，再准备局部变量 / cell。不是把 kwargs 直接作为普通局部字典逐次查找。
- **被调用函数声明 `*args` / `**kwargs` 会要求剩余参数容器。** 多余位置参数需要 tuple，额外关键字需要 dict，空 tuple 可能复用。普通具名参数调用走 vectorcall 并不意味着声明了任意参数收集的 wrapper 也零分配。
- **调用方的展开是另一层成本。** `f(*sequence, **mapping)` 要处理迭代 / 映射协议、物化所需参数、检查关键字类型和重复项，可能调用用户代码；不同字节码与输入类型有不同优化。不能说它只是把原 sequence / mapping 两个指针传给 f。
- **位置专用参数有重要边界。** `/` 前的名称不作为普通关键字参数绑定；若函数还收集 `**kwargs`，同名关键字可合法进入 kwargs。重复参数错误需要按照真实签名判断，不能只看到同名字符串就认定重复绑定。
- **3.11+ 减少 Python-to-Python 调用开销。** 内部帧栈与部分调用路径避免了旧式每调用一次都递归进入完整 C 求值函数的成本；Python 可见帧也可惰性物化。执行记录、局部槽位和逻辑调用深度仍存在，不能等同于任意函数全被内联。
- **优化应针对热路径。** 小函数的多层 wrapper、动态参数展开、反射和绑定对象物化可能占显著比例；但删除必要抽象前，要用剖析证明调用开销大于实际业务计算，并固定特化热身状态。

```python
def collect(x, /, *args, y=0, **kwargs):
    return x, args, y, kwargs

assert collect(1, 2, y=3, x=4) == (1, (2,), 3, {"x": 4})
```

**区分度追问：** `functools.wraps` 后签名看起来未变，是否说明 wrapper 与原函数具有相同调用成本？

**优秀回答信号：** introspection 可沿 `__wrapped__` 展示原签名；实际 wrapper 帧、任意参数收集和重新转发仍会发生，除非具体实现有其他优化。

**核对入口：** [PEP 590][pep590]、[call.c][call-src]、[参数绑定与帧求值][ceval-src]。

<a id="q14"></a>
## 14. 异常、traceback 与上下文管理如何影响资源释放、对象存活和取消？

**预估流行度：⭐⭐⭐**

**问题：** 服务把异常对象存进一个全局列表后，为什么大请求对象迟迟不释放？`with`、finally 和 `__del__` 的清理能力是否等价？

### 标准答案要点

- **异常会保留执行上下文。** traceback 引用帧，帧引用局部对象；保存 exception、traceback 或 exc_info 元组可能保留整段请求对象图。异常的 `__context__` / `__cause__` 链也可能继续引用其他异常。这通常是仍可达的保留，不是 GC 不会处理循环。
- **except 绑定有专门清理语义。** `except ... as e` 块结束时会清除对应绑定，帮助打破 exception → traceback → frame → locals 的循环；若自己把 e 保存到缓存，清理局部名称并不会解除缓存引用。诊断时可按需要清理 traceback 帧或只保留格式化摘要，但要权衡排障信息。
- **3.11+ 的异常表优化的是正常路径。** 不再沿用每个 try 都设置传统异常块的执行方式，正常进入 try 的设置成本更低；实际抛出、回溯、构造异常、链式传播仍然昂贵。不能把“zero-cost exceptions”解释为“频繁抛异常没有成本”。
- **上下文管理器提供显式控制流清理。** 成功进入 `__enter__` 后，退出路径调用 `__exit__(exc_type, exc, tb)`；真值返回可抑制异常。若 enter 自身失败，该上下文的 exit 通常不被调用，所以部分初始化资源也需在 enter 内部处理。异步上下文管理器的 enter / exit 自身可以挂起。
- **finally 通常执行，但不是进程级保证。** return、异常传播、正常离开都可触发它；其中的 return 会覆盖待返回值或吞掉异常，清理期间的新异常也可能替换原控制流。`os._exit`、SIGKILL、崩溃等不会给 Python 正常清理机会。
- **`__del__` 不应管理关键资源时限。** 回收时间受循环、复活、解释器退出和其他引用影响，终结器异常不能正常作为调用返回错误传播，通常走 unraisable 处理。使用 with / 显式 close 管理文件、锁和连接，不能依赖“CPython 引用计数通常马上释放”。
- **生成器式 context manager 也走异常协议。** `contextlib.contextmanager` 在 yield 点注入 with 块的异常，使生成器内的 try / finally 处理；吞掉它会改变外部语义。未完成生成器的 close 会注入 GeneratorExit，但长期被引用、未关闭的生成器仍可保留资源。
- **取消也是清理协议的一部分。** asyncio 的 CancelledError 属于 BaseException，普通 `except Exception` 通常捕不到；TaskGroup / timeout 等依赖取消传播。清理应处理自身挂起和再次取消的边界，不要为了“避免报错”吞掉取消。ExceptionGroup 要通过 `except*` 等按子异常处理，不等于一条普通异常链。

**区分度追问：** 为了保留排障信息，如何存异常又避免留住完整请求图？

**优秀回答信号：** 明确需要的是结构化字段 / 格式化堆栈还是活对象；限制保留数量，必要时剥离 traceback / 清理帧，并评估链式异常引用。不能认为把异常放进 bounded deque 就完全没有内存风险。

**核对入口：** [帧与异常执行][ceval-src]、[生成器 throw / close][gen-src]、[数据模型][datamodel-api]、[Task 取消][asyncio-api]、[3.11 帧与异常处理变化][news311]。

<a id="q15"></a>
## 15. 迭代器、遍历时修改与惰性执行有哪些实现差异？

**预估流行度：⭐⭐⭐**

**问题：** 为什么遍历 list 时删除元素可能漏项，而遍历 dict 时增加键通常报错？生成器节省内存，是否就意味着总能改善吞吐？

### 标准答案要点

- **迭代协议不是“必须有一个 list”。** `iter(obj)` 通常走类型的 `tp_iter`，`next()` 走 `tp_iternext`；Python 层对应 `__iter__` / `__next__`。没有现代迭代接口的对象还可能通过按整数索引的序列协议适配，直到 IndexError 结束。
- **迭代器与可迭代容器的生命周期不同。** 迭代器通常保存当前位置并持有源对象；其 `__iter__` 通常返回自己，耗尽后不会自动重置。容器通常能创建多个独立迭代器；把同一 iterator 交给两个消费者会共享消费进度。
- **list iterator 主要按当前索引取当前数组内容。** 删除使后续元素左移，而迭代器索引继续前进，可能跳过元素；追加可能被后续迭代看到，甚至使循环无法结束。它通常不提供 dict 式的结构变更 fail-fast 检查，但这不等于修改安全。
- **dict / set iterator 有结构变化检测。** 修改键集合或大小可能导致 RuntimeError；替换已有 dict 键对应的值通常不改变键集合。删除后插入导致最终大小相同也不能当安全技巧，另有变化检测或结果边界；若要快照，应显式构造并考虑其内存成本。
- **生成器把开销从一次性物化转成逐步推进。** 可降低峰值内存、支持反压和提前停止，但每次 next / send 的恢复、边界检查和 Python 执行仍有成本。底层 C 批量操作有时比逐项 Python generator 更快，惰性不等于 CPU 更省。
- **惰性不等于不保留输入。** 迭代器 / 生成器可持有整个源容器、局部变量、文件或上游 iterator；消费者停止但对象仍被保留时，资源可能一直存在。生成器表达式的最左侧 iterable 也会在创建时求值，并非所有动作都延迟到第一次 next。
- **StopIteration 的边界不能混淆。** 正常生成器 return 会表示迭代结束，其返回值可进入 StopIteration.value；生成器体内意外冒出的 StopIteration 按 PEP 479（3.7 起默认全面启用）转换为 RuntimeError，不能用显式 raise StopIteration 替代 return。异步迭代使用 StopAsyncIteration。
- **推导式与生成器表达式不是同一个优化对象。** 普通 list / dict / set 推导式物化结果，3.12 PEP 709 将其内联，减少独立帧开销并保持变量隔离；生成器表达式仍需可挂起状态。比较性能时应固定版本和完整消费方式。

```python
items = [1, 2, 3]
for value in items:
    if value < 3:
        items.remove(value)
assert items == [2, 3]  # 删除 1 后，2 左移；迭代索引已前进。
```

**区分度追问：** `sum(x * x for x in values)` 为什么可能比某个物化或原生向量版本慢，却仍值得使用？

**优秀回答信号：** 分开评估峰值内存、逐项 Python 调度、原生批处理和提前消费需求；不能把较少分配直接等同于更高吞吐。

**核对入口：** [list iterator][list-src]、[dict iterator][dict-src]、[生成器][gen-src]、[数据模型][datamodel-api]、[PEP 479][pep479]、[PEP 709][pep709]。

<a id="q16"></a>
## 16. ceval 与自适应特化如何工作？热身、失效和 Tier 2 / JIT 有何区别？

**预估流行度：⭐⭐⭐**

**问题：** 同一小函数第一次运行比热身后慢，是不是说明 CPython 已像 PyPy 一样把所有 Python 代码 JIT 成机器码？对象类型一变，快路径如何保持正确？

### 标准答案要点

- **解释器执行 code object 中的指令并维护帧状态。** 核心求值入口是 `_PyEval_EvalFrameDefault` 等，读取 opcode / oparg，操作求值栈、局部槽位与控制流，并在指定点处理 pending calls、信号、GC 和 GIL 请求。dispatch 方式与构建配置有关，不宜把某一段 switch 源码当作所有构建的全部执行模型。
- **3.13 的字节码定义与生成代码分离。** `Python/bytecodes.c` 描述指令行为，通过生成器产生执行 case 等文件；读源码应同时看定义、生成结果、specialization 与调用路径。语言语义不等于固定 opcode 序列，字节码不是稳定公共 ABI。
- **PEP 659 自 3.11 引入运行时特化。** 通用操作有监测 / 计数与 inline cache，观察到稳定类型、对象形状或查找状态后，可走整数运算、实例属性、全局查找、调用等更直接的特化路径，减少重复通用分派与查找。
- **guard 保证语义，而非猜一次就永远相信。** 快路径检查类型、版本或其他缓存条件；不满足时执行通用逻辑、计数调整或退特化 / 重特化。改变类属性、操作数类型或命名空间结构可能使相关 guard 失效；具体条件取决于该指令家族，不能说所有 dict 写入都让所有缓存一起失效。
- **热身后的优势不是无限制机器码编译。** 特化字节码仍可由解释器执行，只是每次做更少工作；还要区分 OS 缓存、导入、分配器和 CPU 缓存热身。类型高度多态的热路径可能反复失配，甚至不值得稳定特化。
- **可用 dis 观察，但不能依赖显示形式。** `dis.dis(..., adaptive=True, show_caches=True)` 可显示运行时特化及 cache；普通 `co_code` 或默认反汇编视图不一定直接反映当前执行的完整内部形式。3.11、3.12、3.13 的指令名、cache 布局和热身计数会变化。
- **3.13 Tier 2 在 Tier 1 之上。** 实验性管线可把热点转换为微操作 trace 并优化；Tier 2 interpreter 仍解释微操作，JIT 模式进一步通过 copy-and-patch 等机制生成机器码。机器码仍需 guard、退出 / 回退和 Python 语义支持，不会消灭对象模型成本。
- **JIT 是明确的可选构建能力。** 3.13 需 `--enable-experimental-jit` 等配置，`interpreter` 配置与真正启用 JIT 不同；不能因运行 3.13 就假定开启。更不能混淆 PEP 703 free-threaded 与 JIT，它们解决的维度不同。

下列代码只用于观察，不应断言某个版本一定打印某条特化 opcode：

```python
import dis

def add(x, y):
    return x + y

for _ in range(10_000):
    add(1, 2)

dis.dis(add, adaptive=True, show_caches=True)
```

**区分度追问：** 热路径在 int、float 和自定义数值对象之间交替，为什么特化收益可能下降？

**优秀回答信号：** 讨论 guard 命中率、回退与重特化成本、自定义协议调用，以及实际类型分布；不会只说“解释器会自动优化所有热代码”。

**核对入口：** [PEP 659][pep659]、[ceval.c][ceval-src]、[bytecodes.c][bytecodes-src]、[PEP 744][pep744]、[3.13 JIT 配置][news313]。

<a id="q17"></a>
## 17. C 扩展如何释放 GIL？引用所有权、线程状态和回调为何容易导致崩溃？

**预估流行度：⭐⭐⭐**

**问题：** 团队准备把热点移到 C / Cython，并标记为 nogil。需要证明哪些条件，才能真正安全地并行，而不是把 Python 竞态变成 use-after-free？

### 标准答案要点

- **进入 C 不会自动释放 GIL。** 常规 Python 调用扩展时通常仍持有它；扩展需要在适当区域显式释放。`Py_BEGIN_ALLOW_THREADS` / `Py_END_ALLOW_THREADS` 大致包住 `PyEval_SaveThread()` / `PyEval_RestoreThread()`：保存 / 分离线程状态、释放 GIL，再恢复。
- **释放区域不能随便访问 Python API。** 普通 INCREF / DECREF、容器操作、创建异常、调用 Python 回调等通常要求合适的线程状态与 GIL；DECREF 可能触发析构并执行 Python。应先验证与获取数据、进入纯原生计算，再恢复 GIL 后构造结果或报告异常。
- **原生指针的存活与并发可变性是两件事。** 持有 owner 强引用能防止其销毁，但不保证另一个线程不会改变底层可变缓冲区。需要正确的 buffer export、长度 / 布局约束以及应用同步；“指针在释放 GIL 前取到了”不能证明并行读取安全。
- **new / borrowed / stolen reference 是所有权协议。** new reference 由调用方负责 DECREF，borrowed 依赖 owner 生命周期，某些 API 会接管传入引用。对借用引用做错误 DECREF、漏释放新引用或在 owner 可变后仍使用裸指针，分别可造成崩溃、泄漏和悬空访问。
- **回调需重新进入正确解释器环境。** 原生 worker 调用 Python 要获取合适线程状态与 GIL；`PyGILState_Ensure()` 常见用法默认关联主解释器，不能未经设计就混用于子解释器。解释器正在 finalization 时进入 Python 还有版本相关限制。
- **Cython 的 nogil 标注不是自动调度器。** 声明函数可在 nogil 环境调用，不等于调用时自动释放；实际进入 `with nogil` 等区域才改变执行边界。Python 对象操作仍需要 GIL；数值循环、typed memoryview、原生线程 / prange 还需验证无竞态和并行后端配置。
- **释放 GIL 只移除一个串行瓶颈。** 原生库内部锁、共享缓存、NUMA / 内存带宽和 OpenMP 超额订阅仍可能限制速度；粗粒度计算通常比每个元素来回释放 / 获取更划算。
- **扩展参与对象图时还要实现 GC 协议。** 含 Python 引用的扩展类型需考虑 `tp_traverse`、`tp_clear`、终结与释放顺序。只看引用计数平衡不足以保证循环对象能回收，也不能证明模块支持子解释器或 free-threaded。

**区分度追问：** 释放 GIL 后，为什么对一个普通 Python 对象 `Py_DECREF` 不安全，即使它看起来“只是减个整数”？

**优秀回答信号：** 常规计数更新依赖 GIL，而且归零可调用析构、weakref callback、用户终结器并修改解释器状态；应在重新进入受支持的 Python 执行环境后处理所有权。

**核对入口：** [线程状态与 allow-threads][thread-api]、[对象头与引用计数][obj-header]、[GC 协议相关实现][gc-src]、[free-threaded 扩展指南][free-ext-api]。

<a id="q18"></a>
## 18. PEP 703 改变了哪些内部机制？为什么无 GIL 不等于自动安全或线性加速？

**预估流行度：⭐⭐⭐**

**问题：** 3.13 free-threaded 能并行 Python 代码，为什么不能直接把旧扩展原样装上，并认为所有共享容器都已经线程安全？

### 标准答案要点

- **3.13 是实验性的可选构建，且构建能力与运行状态不同。** free-threaded 构建支持无 GIL 执行，也可在运行时启用 GIL；普通构建不因设置一个环境变量就具备完整无 GIL 能力。应核对 ABI、构建配置以及 `sys._is_gil_enabled()` 等目标版本接口。
- **对象头与计数不再是单一非原子 refcnt 模型。** PEP 703 使用 biased reference counting：区分 owner 线程的局部计数与共享计数，使常见本线程操作便宜；跨线程计数需要原子协调与合并。部分 deferred reference counting 和 immortalization 进一步减少热点写入，因此析构时机可能不同于朴素立即归零模型。
- **共享容器需要内部同步。** list / dict 等通过对象级锁和部分乐观读取保持内部一致性；锁会增加成本，读路径还需要处理并发释放与内存复用。内部结构不损坏不等于 check-then-act、跨对象转账或多个操作组成的事务原子。
- **锁不能简单永久嵌套。** Python 协议调用会重入其他容器或阻塞；critical sections 机制在必要时挂起 / 恢复内部锁以减少死锁风险。它不替代业务锁顺序，也不能让任意用户回调天然无竞态。
- **借用引用成为更明显的迁移风险。** 从可变容器借出元素后再 INCREF，中间可能被其他线程删除并销毁，存在竞态；应使用适当的新强引用 API，例如 `PyList_GetItemRef` / `PyDict_GetItemRef`，或正确 critical section。即使已 INCREF，也只保证存活，不保证内容一致。
- **3.13 free-threaded 的循环 GC 是不同实现。** 使用非分代收集并需要 stop-the-world 阶段，协调线程栈与 deferred / biased 引用信息；终结器不能任意在所有线程暂停且可能持锁时调用。不能照搬常规构建的三代暂停和阈值模型。
- **分配器与 ABI 也影响迁移。** free-threaded 使用 mimalloc 等机制配合并发内存访问安全；扩展不能偷读旧对象布局或跨域错误分配 / 释放。构建 wheel、全局 C 状态、静态缓存和第三方原生库都要审核。
- **导入扩展可能重新启用 GIL。** 未明确声明支持 free-threading 的扩展可能触发警告并启用 GIL；声明如 `Py_mod_gil` 的兼容能力不是免测证书。旧模块即使“能 import”也不能证明无 GIL 安全。
- **并行收益有真实上限。** 共享引用计数、容器锁、分配器、GC 停顿、内存带宽和串行应用部分都会限制扩展性；单线程性能也可能付出代价。按实际工作负载测 1 / 2 / 4 / 8 线程，核对是否真的关闭 GIL，并做数据竞争与稳定性测试。

**版本边界：** “实验性”描述针对 3.13；3.14 free-threaded 已正式支持但仍可选。3.13 为避免计数竞争而永生化的一些对象及内存保留限制也有后续调整，不能把 3.13 的所有限制当永久属性。

**区分度追问：** 一个新强引用 API 返回元素后，是否可以不加锁完成“读余额、减钱、写余额”？

**优秀回答信号：** 不能。强引用解决生命周期，不解决复合读改写、多个账户一致性和用户代码重入；内部容器锁也不会覆盖整个业务事务。

**核对入口：** [PEP 703][pep703]、[3.13 free-threading 指南][free-api]、[扩展迁移][free-ext-api]、[free-threaded GC][gc-free-src]、[3.14 支持状态][news314]。

<a id="q19"></a>
## 19. PEP 684 每子解释器 GIL 能否替代多进程？隔离边界与扩展兼容性是什么？

**预估流行度：⭐⭐**

**问题：** 同一进程里创建多个解释器，每个有自己的 GIL，就能任意共享 Python 对象并同时规避进程通信成本吗？

### 标准答案要点

- **PEP 684 自 3.12 提供底层 own-GIL 子解释器能力。** 使用适当的 `PyInterpreterConfig` / `Py_NewInterpreterFromConfig` 配置，多个解释器可分别持有 GIL，在不同线程上并行执行各自 Python 代码。不能把所有既有子解释器 API 的默认行为都说成独立 GIL。
- **每解释器 GIL 与 PEP 703 不同。** 前者保留解释器内部串行执行、通过多个相互隔离的解释器并行；后者允许同一解释器中更多共享对象的线程并行，需要对象级同步。
- **隔离的核心是解释器状态和对象所有权。** 各有模块导入状态、sys / builtins、线程状态及常规 Python 堆对象；不能把一个解释器的普通可变 PyObject 指针当作另一个的合法通用输入。少量明确支持的共享 / 永生对象不代表任意对象都可共享。
- **同一地址空间仍共享进程级风险。** C 全局变量、原生库状态、文件描述符和进程环境等可能共享；一个扩展越界写或崩溃可以杀死整个进程。它不是多进程的故障隔离 / 安全沙箱替代。
- **扩展兼容性是关键门槛。** 旧式静态全局 Python 对象、跨解释器类型缓存、假设只有一个 GIL 的锁策略会失效。多阶段初始化、per-module state 和 `Py_mod_multiple_interpreters` 能力声明是审核方向，但声明或采用多阶段初始化本身都不证明所有依赖安全。
- **并发线程必须关联正确解释器。** 使用正确 PyThreadState 与获取对应 GIL；常见 PyGILState API 的主解释器假设不能直接套用。对象释放、回调和解释器销毁也必须满足所属环境的生命周期要求。
- **数据传输仍需要协议。** 使用目标版本支持的跨解释器数据机制、序列化或明确约束的共享缓冲区，并处理同步和所有权；避免部分进程启动成本不代表通用对象传输免费。重复导入和独立对象图还会消耗内存。
- **3.13 不应虚构后来才有的高级标准库接口。** 本题依据底层 C API 与 PEP 684，不假定 3.13 已有后续版本的 InterpreterPoolExecutor。部署可用性要看扩展生态和实际接口，而不只是语言版本号。

**区分度追问：** 一个扩展已经支持 free-threaded，能否据此认定它支持每子解释器 GIL？

**优秀回答信号：** 不能。线程并发安全与解释器状态隔离是不同维度；一个加锁的进程全局 Python 对象仍可能属于错误解释器，独立 GIL 也可能绕开原先单 GIL 的串行约束。

**核对入口：** [PEP 684][pep684]、[解释器配置与线程状态][thread-api]、[扩展能力声明][free-ext-api]。

<a id="q20"></a>
## 20. CPython 与 PyPy 的性能差异来自哪里？如何用证据选择解释器？

**预估流行度：⭐⭐**

**问题：** 一个纯 Python 循环在 PyPy 很快，换成大量 NumPy / C 扩展调用却不一定更快。如何解释，并设计足以支持技术决策的测量？

### 标准答案要点

- **先分清执行引擎。** 本文常规 CPython 3.13 主要是带特化的字节码解释器，JIT 需另行启用；PyPy 通常有 tracing JIT，对热点路径生成机器码，并用 guard 与退出保持动态语义。两者不能简单描述成“解释型与编译型”的二分。
- **JIT 擅长稳定的热路径，不保证冷启动或所有动态代码。** PyPy 可在合适 trace 中内联调用、消除部分临时对象和冗余操作；类型 / 控制流多变、短命进程或大量跨扩展边界会减弱收益。热身、编译时间和生成码占用也属于成本。
- **GC 与对象身份模型不同。** PyPy 通常使用 tracing GC，而不是 CPython 的普通引用计数加循环 GC，常见实现有分代、增量和移动等机制。对象不可达后不保证立即终结，不能依赖 refcount 式文件关闭时机；对象身份也不能被等同于永久不动的真实内存地址。
- **C 扩展兼容层有代价。** CPython C API 暴露的引用计数和对象布局假设与 PyPy 内部模型不同，cpyext 等兼容机制可能带来额外开销。主要耗时已经在优化原生库里时，JIT 很难进一步加速那段 C 计算，跨边界成本还可能上升。
- **PyPy 不等于自动无 GIL。** 常见 PyPy 构建仍有 GIL 与线程边界，不能以“有 JIT”推导纯 Python 多线程必然线性扩展；CPython free-threaded 也不能以“无 GIL”推导单线程一定更快。
- **先定位瓶颈，再决定优化层。** cProfile 适合调用层次和累计开销，但插桩会影响运行；py-spy 等采样器适合低扰动看热点栈，原生栈能力依环境而定。结合 wall / CPU time、线程等待、分配追踪和系统指标，区分 Python CPU、原生 CPU、I/O、锁与内存带宽。
- **性能实验要固定可复现条件。** 固定实现 / 精确版本、GIL / JIT 配置、优化构建、依赖 wheel、CPU 配额、原生线程数、数据规模与结果正确性；分开测冷启动、热身后稳态、吞吐、尾延迟与峰值内存。使用 pyperf 等多轮基准方法，不用单次 timeit 输出下架构结论。
- **可选优化路径应逐层比较。** 算法 / 数据结构、减少对象分配与调用、批量原生操作、Cython / C 扩展、进程 / 子解释器 / free-threaded、PyPy，各自改变不同瓶颈与兼容边界。Principal 级答案应给出迁移、观测、验证和回滚方案，而不是一种实现的信仰。

**区分度追问：** CPU 满载时如何证明热点真的受 GIL 限制，而不是内存带宽或原生库内部锁？

**优秀回答信号：** 能联合看每线程 CPU、Python / native 栈、等待、硬件 / 系统指标与工作负载分解，并做受控替换实验；“CPU 100%”本身不能证明 GIL 是根因。

**核对入口：** [PyPy 官方差异说明][pypy-api]、[PEP 659][pep659]、[CPython JIT][pep744]、[线程状态][thread-api]。

---

## 面试官使用建议

- 不要求候选人背 C 函数名或结构字段偏移；要求其能解释字段 / 路径的职责，并知道结论依赖的版本、构建与执行条件。
- 对前 10 题，可先让候选人给 2–3 分钟主线答案，再使用追问检查：**能否区分语言保证与实现细节、生命周期与一致性、自动调度与真正并行、对象释放与物理内存释放。**
- 中级回答通常止于术语；Senior 回答能识别常见陷阱；Staff / Principal 回答应补齐失败模型、观测证据、容量取舍和迁移风险，且会指出自己需要查源码确认的版本边界。
- 不以“是否读过某份源码文件”代替能力评价。优秀候选人可以不记住实现名，但应能推导重入、共享对象、异常清理或 GC 暂停的后果，并给出可验证实验。
- 切勿把本题库中某一条快速路径当成业务并发保证；面试题中的实现分析应服务于正确设计，而不是鼓励依赖未承诺的原子性。

## 核对来源与复习路径

1. **版本事实：** [3.2][history32]、[3.13][news313]、[3.14][news314] 的官方更新说明；优先核对精确维护版本和构建类型。
2. **语言协议：** [数据模型][datamodel-api]、[内置类型][stdtypes-api]、[C3 MRO][mro-api]；用来划清语言保证与 CPython 优化。
3. **解释器执行：** [ceval][ceval-src] → [字节码定义][bytecodes-src] → [帧布局][frames-src] → [GIL][gil-src]；再读 [PEP 659][pep659] / [PEP 744][pep744]。
4. **对象与内存：** [对象头][obj-header] → [属性查找][obj-src] / [类型][type-src] / [dict][dict-src] → [常规 GC][gc-src] / [PEP 442][pep442] → [allocator][mem-api]。
5. **并发迁移：** [Task][tasks-src] / [Future][futures-src] / [C 加速][async-c-src]、[multiprocessing][mp-api]、[PEP 684][pep684]、[PEP 703][pep703] 与 [free-threaded 扩展指南][free-ext-api]。

## 验证范围

- 题目中的实现与版本说明依据上述官方文档、PEP 及固定源码标签核对；不是在所有 CPython 维护版本、平台和构建上完成了行为矩阵测试。
- Python 代码块共 9 个，均在本地 **CPython 3.14.7（Anaconda，GIL 开启、JIT 运行时关闭；构建具备 JIT 能力）** 中独立执行通过。除反汇编观察示例外，使用 assert 表达预期语义；反汇编不固定输出，因为特化 opcode 与缓存布局会变动。**没有实际运行 CPython 3.13，也未在 free-threaded 或启用 JIT 的配置下验证；3.14.7 的示例结果不替代 3.13 源码核对。**
- 已检查 20 题连续编号、星级降序、目录锚点、标准答案 / 追问完整性、代码围栏闭合和引用定义；这不是对所有外部 URL 的逐条可达性测试。
- 不以这些小示例证明 GIL 并行收益、GC 调优收益、COW 节省或 JIT 性能。这些结论必须在目标生产构建和代表性工作负载上另行测量。
- C 扩展、Cython、free-threaded 与子解释器章节是实现 / API 分析，不包含已编译运行的扩展样例，也不宣称完成并发安全审计。

[history32]: https://docs.python.org/3.13/whatsnew/3.2.html#multi-threading
[news313]: https://docs.python.org/3.13/whatsnew/3.13.html
[news314]: https://docs.python.org/3.14/whatsnew/3.14.html
[gil-src]: https://github.com/python/cpython/blob/v3.13.0/Python/ceval_gil.c
[gc-src]: https://github.com/python/cpython/blob/v3.13.0/Python/gc.c
[gc-free-src]: https://github.com/python/cpython/blob/v3.13.0/Python/gc_free_threading.c
[gc-api]: https://docs.python.org/3.13/library/gc.html
[pep442]: https://peps.python.org/pep-0442/
[pep683]: https://peps.python.org/pep-0683/
[dict-src]: https://github.com/python/cpython/blob/v3.13.0/Objects/dictobject.c
[obj-src]: https://github.com/python/cpython/blob/v3.13.0/Objects/object.c
[obj-header]: https://github.com/python/cpython/blob/v3.13.0/Include/object.h
[type-src]: https://github.com/python/cpython/blob/v3.13.0/Objects/typeobject.c
[smallint-src]: https://github.com/python/cpython/blob/v3.13.0/Include/internal/pycore_global_objects.h
[mem-api]: https://docs.python.org/3.13/c-api/memory.html
[datamodel-api]: https://docs.python.org/3.13/reference/datamodel.html
[stdtypes-api]: https://docs.python.org/3.13/library/stdtypes.html
[sys-api]: https://docs.python.org/3.13/library/sys.html
[frames-src]: https://github.com/python/cpython/blob/v3.13.0/Objects/frame_layout.md
[gen-src]: https://github.com/python/cpython/blob/v3.13.0/Objects/genobject.c
[bytecodes-src]: https://github.com/python/cpython/blob/v3.13.0/Python/bytecodes.c
[ceval-src]: https://github.com/python/cpython/blob/v3.13.0/Python/ceval.c
[tasks-src]: https://github.com/python/cpython/blob/v3.13.0/Lib/asyncio/tasks.py
[futures-src]: https://github.com/python/cpython/blob/v3.13.0/Lib/asyncio/futures.py
[async-c-src]: https://github.com/python/cpython/blob/v3.13.0/Modules/_asynciomodule.c
[asyncio-api]: https://docs.python.org/3.13/library/asyncio-task.html
[mp-api]: https://docs.python.org/3.13/library/multiprocessing.html
[shm-api]: https://docs.python.org/3.13/library/multiprocessing.shared_memory.html
[copy-src]: https://github.com/python/cpython/blob/v3.13.0/Lib/copy.py
[mro-api]: https://docs.python.org/3.13/howto/mro.html
[call-src]: https://github.com/python/cpython/blob/v3.13.0/Objects/call.c
[pep590]: https://peps.python.org/pep-0590/
[symbols-src]: https://github.com/python/cpython/blob/v3.13.0/Python/symtable.c
[list-src]: https://github.com/python/cpython/blob/v3.13.0/Objects/listobject.c
[pep659]: https://peps.python.org/pep-0659/
[pep744]: https://peps.python.org/pep-0744/
[pep703]: https://peps.python.org/pep-0703/
[free-api]: https://docs.python.org/3.13/howto/free-threading-python.html
[free-ext-api]: https://docs.python.org/3.13/howto/free-threading-extensions.html
[thread-api]: https://docs.python.org/3.13/c-api/init.html
[pep684]: https://peps.python.org/pep-0684/
[pypy-api]: https://doc.pypy.org/en/latest/cpython_differences.html
[gc-init-src]: https://github.com/python/cpython/blob/v3.13.0/Include/internal/pycore_runtime_init.h
[functools-api]: https://docs.python.org/3.13/library/functools.html
[news311]: https://docs.python.org/3.13/whatsnew/3.11.html
[pep479]: https://peps.python.org/pep-0479/
[pep709]: https://peps.python.org/pep-0709/
