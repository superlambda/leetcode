# Rust 基础与底层原理面试：22 道 Principal / Staff 级问题

> 面向系统软件、基础设施与性能工程方向的 Principal / Staff 工程师。“基础”指类型与内存模型、编译器分析、标准库不变量和并发协议，不是语法识记。合格回答应能沿着 **编译期证明 → 数据表示 → 执行与释放路径 → 失效边界 → 工程取舍** 展开；不考 Actix、Tokio 等框架的应用层 API。

## 版本与核对口径

- **主要依据：Rust 1.85.0 + Edition 2024。** 这是本文固定的稳定版本基线，**不是“当前最新版”声明**。编译器和标准库源码链接固定到 `rust-lang/rust` 的 `1.85.0` 标签，官方版本化文档使用 `/1.85.0/`。发布信息见[1.85.0 官方说明][release-185]。
- Edition 是调用方 crate 选择的兼容性规则，不是另一套运行时，也不表示所有依赖必须使用同一 Edition。不要把“某版本稳定的功能”误写成“只有某 Edition 才能使用”。
- 本文分别标注 **【保证】**（版本化 Reference / 公共 API 契约）、**【实现】**（1.85.0 私有实现）、**【平台】**（target / OS / ABI 差异）与 **【实验】**（非稳定默认机制或未定型模型）。实现细节不能直接升级为跨版本布局、算法或性能承诺。
- Compiler Development Guide、Async Book、Miri README 是滚动资料：用于解释机制和工具限制；版本敏感结论仍回到固定源码或版本化文档。Rust 的完整别名语义尚未完全形式化，不把某个实验模型等同于语言规范。
- 星级与同星级内顺序是实际高级面试频率的**经验性估计**，不是统计调查。编译器、存储、嵌入式或运行时岗位可能明显提高后几题权重。
- 代码是独立的语义示例，不是性能基准。`rust,compile_fail` 围栏表示有意展示编译期拒绝；不提供可执行的 UB 演示。具体检查环境与限制见文末。

### 必须分开的版本事实

| 版本 / Edition | 正确口径 |
|---|---|
| Rust 1.31 / Edition 2018 | NLL 随 Rust 2018 引入；不能把当年的迁移模式当作本文现状。[历史说明][release-nll] |
| Rust 1.63 | 完成旧借用检查器迁移模式的移除；所有 Edition 默认使用 NLL，不是 2024 才有。[历史说明][release-nll] |
| Rust 1.39 | `async` / `.await` 稳定；标准库提供 `Future` 契约，不附带通用 I/O Executor。[发布说明][release-139] |
| Edition 2021 | 闭包可精确捕获所需字段；这不是 Edition 2024 新增。[捕获迁移指南][ed-closure] |
| Rust 1.65 | GAT 稳定，不等于所有涉及 `impl Trait` 的关联类型能力都已稳定。[发布说明][release-165] |
| Rust 1.75 | 原生 `async fn` / RPIT in traits 稳定；不代表方法可直接通过 `dyn` 分发，或返回 Future 自动 `Send`。[发布说明][release-175] |
| Rust 1.82 | RPIT 的 `use<...>` 精确捕获语法稳定，可用于旧 Edition。[发布说明][release-182] |
| Rust 1.84 | `addr`、`with_addr`、`map_addr` 等 strict-provenance API 稳定；不意味着已有完整形式化内存模型。[发布说明][release-184] |
| Rust 1.85 / Edition 2024 | RPIT 默认捕获、`if let` / 尾表达式临时值作用域、unsafe 外部块与属性等规则变化，应分别讨论。[发布说明][release-185] |
| Rust 1.85，所有 Edition | async closures 与 `AsyncFn` 家族稳定，是语言版本能力，不是“闭包分字段捕获”的另一种说法。[发布说明][release-185] |
| 本文的 1.85.0 基线 | Polonius 仍是非默认的实验检查路径；有 `-Zpolonius` 源码不等于 stable 已切换。本文不外推其后续稳定化进度。[固定选项源码][src-options] |

## 目录：按预估面试频率排序

| 编号 | 题目 | 流行度 |
|---|---|---|
| [01](#q01) | MIR 借用检查、NLL 与保守性 | ⭐⭐⭐⭐⭐ |
| [02](#q02) | 生命周期、型变、HRTB 与 dropck | ⭐⭐⭐⭐⭐ |
| [03](#q03) | Box / Rc / Arc / Weak 的分配与释放 | ⭐⭐⭐⭐⭐ |
| [04](#q04) | Send / Sync 的推导与证明义务 | ⭐⭐⭐⭐⭐ |
| [05](#q05) | 单态化、trait object 与 dyn compatibility | ⭐⭐⭐⭐⭐ |
| [06](#q06) | UnsafeCell / Cell / RefCell 的内部可变性 | ⭐⭐⭐⭐⭐ |
| [07](#q07) | async 状态机、跨 await 借用与取消 | ⭐⭐⭐⭐⭐ |
| [08](#q08) | Pin / Unpin、自引用与结构化投影 | ⭐⭐⭐⭐⭐ |
| [09](#q09) | unsafe、安全封装与 UB 边界 | ⭐⭐⭐⭐⭐ |
| [10](#q10) | 布局、padding、enum niche 与 repr | ⭐⭐⭐⭐ |
| [11](#q11) | Mutex / RwLock、中毒与异步锁 | ⭐⭐⭐⭐ |
| [12](#q12) | 原子内存序、发布协议与 ABA | ⭐⭐⭐⭐ |
| [13](#q13) | Drop、部分移动、RAII 与泄漏 | ⭐⭐⭐⭐ |
| [14](#q14) | panic、unwind / abort 与异常安全 | ⭐⭐⭐⭐ |
| [15](#q15) | Vec / String、扩容与初始化不变量 | ⭐⭐⭐⭐ |
| [16](#q16) | Waker、Executor / Reactor 与丢失唤醒 | ⭐⭐⭐⭐ |
| [17](#q17) | Fn 家族、闭包捕获与 Edition 差异 | ⭐⭐⭐⭐ |
| [18](#q18) | 关联类型、GAT、RPIT 与 API 设计 | ⭐⭐⭐⭐ |
| [19](#q19) | FFI、ABI 与跨语言所有权 | ⭐⭐⭐ |
| [20](#q20) | HashMap / SwissTable 的性能边界 | ⭐⭐⭐ |
| [21](#q21) | MaybeUninit / ManuallyDrop 与有效值 | ⭐⭐⭐ |
| [22](#q22) | provenance、别名模型与 Miri | ⭐⭐⭐ |

---

<a id="q01"></a>
## 01. 所有权与借用检查器在 MIR 上到底检查什么？为什么 NLL 仍会拒绝部分安全程序？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **【实现】检查对象是 MIR 的 place 与控制流。** place 包括局部变量及字段、解引用等投影。检查未初始化使用、重复 move、借用期间 move，以及与活跃借用冲突的读写；它不是运行时引用计数，也不是在运行时跟踪引用是否过期。
- **【实现】分析分工不能混淆。** move / 初始化数据流决定哪些位置有有效值；MIR type-check 产生 region 关系；region inference 结合 liveness 与 outlives 约束，求出生命周期必须覆盖的控制流点，最后检查访问是否与在作用域中的 loan 冲突。
- **NLL 不是“遇到最后一行使用就删除引用”。** `'a: 'b` 等约束、分支合流、返回引用和析构时的潜在使用都会影响推断。region 可以不是简单连续的词法区间；借用结束也不意味着拥有者立即析构。
- **字段敏感与路径敏感都有边界。** 不同结构体字段经常能分别借用，但任意索引的数组元素不自动被证明互不重叠；可用 `split_at_mut` 等经过安全封装的 API 提供证明。返回借用的某个分支还可能使另一个分支的修改被保守拒绝，不能仅凭“运行时只会走一个分支”反驳检查器。
- **【实现】two-phase borrow 只适用于特定隐式可变借用。** reservation 到 activation 之间允许某些共享访问，因此 `v.push(v.len())` 可以成立；显式 `&mut` 不能无条件套用此机制，更不是允许两个同时活跃的独占借用。
- **【版本 / 实验】1.31、1.63 与 Polonius 是不同阶段。** 1.85.0 的默认 NLL 仍有保守性；Polonius 的 loan / region 分析演进可能接受更多程序，但不是运行时检查，也不是本文默认编译器的承诺。

**语义示例 S01：** 借用可在拥有者的词法作用域结束前结束；随后还可触发 two-phase borrow。

```rust
fn main() {
	let mut v = vec![10usize];
	let first = &v[0];
	assert_eq!(*first, 10);
	v.push(v.len());
	assert_eq!(v, [10, 1]);
}
```

**区分度追问：** 为什么 `v.push(v.len())` 与把 receiver 显式写成 `(&mut v).push(v.len())` 的检查结果可能不同？能否分别画出 reservation、activation 和 loan 冲突点？

**官方依据 / 源码入口：** [MIR borrow checker][dev-borrow]、[`rustc_borrowck`][src-borrow]、[region inference][src-region]、[two-phase borrow][dev-two-phase]、[NLL 历史][release-nll]。

---

<a id="q02"></a>
## 02. 生命周期参数的本质是什么？型变、HRTB 与 dropck 为什么会改变可接受的程序？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **【保证】生命周期参数表达类型关系，不延长对象寿命。** `'a` 是编译器验证引用有效性的参数；标注不会生成计时器、额外引用计数或运行时检查。`T: 'static` 表示 `T` 不含更短借用，不表示这个值必须活到进程退出；`'static` 引用也可指向泄漏的分配。
- **子类型关系来自 outlives。** 若 `'long: 'short`，长寿命引用常可缩短为短寿命引用；但是否允许嵌套类型这样替换取决于型变。生命周期子类型不是任意“具体类型之间可以互转”。
- **`&'a T` 对 `'a` 和 `T` 都协变；`&'a mut T` 对 `'a` 协变、对 `T` 不变。** 不变阻止把可写槽误看成能容纳更短寿命内容的槽：若允许替换，就可将局部引用写入要求静态引用的位置，随后制造悬垂引用。
- **型变会组合。** `fn(T) -> U` 输入逆变、输出协变；`UnsafeCell<T>` 与 `*mut T` 对 `T` 不变，`*const T` 协变。用户类型根据字段使用位置推导；`PhantomData` 还影响型变、auto traits 和 drop checking，不只是消除未使用参数警告。
- **HRTB 是全称量化。** `for<'a> Fn(&'a T)` 要求能处理任意适用的调用方生命周期；它不同于函数外层选定的某个 `'a`，也不能用 `'static` 替代。它常用于回调、借用输入而不把一次调用的借用固定进对象类型。
- **dropck 关心析构期间还能访问什么。** 借用的最后一次显式使用不一定是最后一次可能使用：析构器可读取被引用数据。`#[may_dangle]` 是不稳定的 unsafe 承诺，不是通用的生命周期逃生门。

**编译拒绝示例 S02：** 不允许向静态引用槽写入任意短借用；这是类型规则拒绝，不是可执行 UB 演示。

```rust,compile_fail
fn overwrite<'short>(slot: &mut &'static str, value: &'short str) {
	*slot = value;
}
```

**区分度追问：** `&mut T` 对 `T` 不变，为什么它自身的生命周期仍能缩短？添加 `PhantomData<&'a mut T>` 与 `PhantomData<fn(T)>` 分别会怎样影响型变？

**官方依据 / 源码入口：** [子类型与型变表][ref-variance]、[HRTB][ref-bounds]、[PhantomData][std-phantom]、[drop checking][nom-dropck]。

---

<a id="q03"></a>
## 03. Box、Rc、Arc 与 Weak 如何管理分配和释放？为什么“引用计数为 1”不等于可直接修改？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **【保证】`Box<T>` 是独占所有权，不是引用计数。** 默认分配器、`T: Sized` 时保证单指针表示；ZST 不必发生实际堆分配，但指针仍须非空且对齐。`Box<[T]>` 的长度属于 DST 元数据，不是 `Vec` 的容量。
- **【实现】控制块与 payload 共处一次分配。** `RcInner<T>` 包含 `Cell<usize>` 强弱计数和 `T`；`ArcInner<T>` 使用 `AtomicUsize` 强弱计数和 `T`。对 DST 还需计算尾部大小与对齐；这些私有字段的偏移不是稳定 ABI。
- **【实现】隐式 weak 是每个强引用群体一份，不是每个 strong 一份。** 最后一个强引用先销毁 payload，再释放这份隐式弱引用；只有全部 weak 也消失后，控制块分配才可回收。公开 weak count 不把隐式 weak 算成用户创建的 Weak。
- **【保证】Weak 保活的是分配，不是值。** strong 归零后 `upgrade()` 返回 `None`，不能复活已经析构的 payload。`Weak::new()` 不分配，内部非空指针也未必指向可解引用对象。
- **`get_mut` 与 `make_mut` 有不同协议。** `get_mut` 要求没有其他 strong 或 Weak。`make_mut`：其他 strong 存在则克隆值；只有当前 strong 且没有 Weak 则原地修改；只有 Weak 时可使旧 Weak 脱关联而不调用值的 `Clone`。不能用一次 `strong_count() == 1` 观察替代这些协议。
- **Arc 的原子代价与数据同步是两件事。** 计数更新可能争用缓存行；clone 不复制 payload，最后一次 drop 才可能执行昂贵析构。它不自动同步 `T` 的可变访问，也不能解决强引用环造成的泄漏。

**语义示例 S03：** 唯一 strong 遇到 Weak 时，`make_mut` 可使旧 Weak 失效。

```rust
use std::rc::Rc;

fn main() {
	let mut owner = Rc::new(String::from("a"));
	let weak = Rc::downgrade(&owner);
	Rc::make_mut(&mut owner).push('b');
	assert_eq!(&**owner, "ab");
	assert!(weak.upgrade().is_none());
}
```

**区分度追问：** payload 的析构器内部还持有指向自己的 Weak 时，隐式 weak 为什么重要？为什么 Arc 的 count 查询不能用来实现无锁唯一性判断？

**官方依据 / 源码入口：** [Box 布局][std-box]、[Rc][std-rc]、[Arc][std-arc]、[`alloc/rc.rs`][src-rc]、[`alloc/sync.rs`][src-arc]。

---

<a id="q04"></a>
## 04. Send 和 Sync 到底约束什么？为什么 Arc<Mutex<T>> 与 Arc<T> 的类型条件不同？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **【保证】它们是 unsafe auto traits，没有要调用的方法。** `Send` 表示值可安全转移线程；`Sync` 精确定义为 `&T: Send`。结构通常根据字段推导，标准类型的显式正 / 负实现也参与判断；它们不保证无死锁、无饥饿或无业务级竞态。
- **引用条件不对称。** `&T: Send` 需要 `T: Sync`，`&mut T: Send` 需要 `T: Send`；共享一个独占引用的引用不等于得到多个可写引用。`Send` 也不隐含 `'static`，启动线程 / 任务 API 的生命周期条件是另一层约束。
- **Rc 的计数可跨别名更新但不是原子的，因此 `!Send + !Sync`。** 不能因为当前 count 恰好为 1 就忽略类型契约；安全客户端还可以创建别名。`Cell` / `RefCell` 通常在 `T: Send` 时可 Send，但不是 Sync。
- **默认分配器的 `Arc<T>: Send + Sync` 需要 `T: Send + Sync`。** 同一 payload 可被不同线程共享；最后一个拥有者还可能在别的线程析构 `T`。`Arc<RefCell<T>>` 不会变为线程安全；支持指针原子的 target 才提供 Arc。
- **Mutex 与 RwLock 的 bounds 不同。** `Mutex<T>: Send + Sync` 只要求 `T: Send`，因它序列化对值的访问；`RwLock<T>: Sync` 要求 `T: Send + Sync`，因为多个读者可同时得到 `&T`。所以 `Arc<Mutex<T>>` 通常只需 `T: Send`。
- **`unsafe impl Send / Sync` 是全局证明义务。** 可用于拥有明确线程转移协议的原生资源包装；必须同时考虑 alias、并发调用、析构线程和依赖 API 的线程亲和性。裸指针默认不 Send / Sync 是防止不经审计地自动传播承诺，不等于所有裸指针包装都必然不安全。

**编译拒绝示例 S04：** 原子计数不能补上 RefCell 的非线程安全借用标记。

```rust,compile_fail
use std::{cell::RefCell, sync::Arc};

fn require_send_sync<T: Send + Sync>() {}

fn main() {
	require_send_sync::<Arc<RefCell<u32>>>();
}
```

**区分度追问：** 为什么 `Mutex<RefCell<u32>>` 可以 Sync，却不能把同样逻辑套到 `Arc<RefCell<u32>>`？一个资源“只能在创建线程析构”时，怎样设计其 Send 契约？

**官方依据 / 源码入口：** [Send][std-send]、[Sync][std-sync]、[Arc][std-arc]、[Mutex][std-mutex]、[RwLock][std-rwlock]、[Send / Sync 的 unsafe 义务][nom-send-sync]。

---

<a id="q05"></a>
## 05. 泛型单态化与 trait object 的真实成本是什么？为什么有些 trait 不能通过 dyn 分发？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **【实现】泛型通常按具体实例单态化。** 编译器收集需要的 mono items，再为具体类型生成代码；具体调用容易内联与传播常量，但可能增加代码体积、编译时间、链接压力及指令缓存占用。并非每个语法实例最终都保留独立机器码，优化 / 链接可以合并或删除。
- **【保证 / 实现】`dyn Trait` 是 DST，逻辑上通过数据地址与 vtable 元数据访问。** vtable 提供相应实现的方法入口；1.85 编译器还构造尺寸、对齐与析构信息。具体槽位、去重方式和跨 crate ABI 不是稳定承诺。
- **dyn 不必分配。** `&dyn Trait` 可引用栈上对象；堆分配来自 `Box` 等容器。间接调用有优化屏障和预测成本，但优化器也可能去虚化；不能把“动态分发必然很慢”当作结论。
- **dyn compatibility 是可生成统一调用接口的限制。** trait 本身不能要求 `Self: Sized`；可动态分派方法不能带类型参数、返回不透明 `impl Trait` / 原生 async 返回类型，或在允许位置之外依赖 `Self`。关联常量、泛型关联类型等也有限制。
- **不是“出现泛型方法整个 trait 就一定没救”。** 给仅静态使用的方法加 `where Self: Sized`，可以将其排除出动态分派接口；普通关联类型通常需在对象类型中指定，如 `dyn Iterator<Item = u8>`。
- **设计取舍应落实到边界。** 热循环内部常保留泛型，插件 / 异构集合 / 编译边界可以使用类型擦除；需同时评估分配、调用粒度、代码膨胀和 ABI。Rust vtable 不是可以直接公开给 C 的稳定插件 ABI。

**区分度追问：** 为什么动态方法的生命周期泛型与类型泛型受到不同限制？如果一个 API 把 `impl Trait` 换成 `Box<dyn Trait>`，改变了哪些所有权、分配和生命周期条件？

**官方依据 / 源码入口：** [Trait objects][ref-dyn]、[dyn compatibility][ref-traits]、[单态化指南][dev-mono]、[mono item 收集][src-mono]、[vtable 构造][src-vtable]。

---

<a id="q06"></a>
## 06. UnsafeCell、Cell 与 RefCell 如何实现内部可变性？运行时借用检查到底检查了什么？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **【保证】UnsafeCell 只豁免共享引用的内容不可变假设。** 它允许在 `&UnsafeCell<T>` 下受控修改内部数据；不豁免 `&mut` 的独占性、有效值要求或数据竞争规则，也不自动加锁。将普通 `&T` 强转后写入不能以“这是内部可变性”辩护。
- **Cell 通过值交换避免暴露无约束的内部引用。** `get` 对 Copy 值复制，`set` / `replace` 移入移出值；没有 RefCell 式借用计数。`Cell::from_mut` / 切片转换依靠其与内部类型的布局契约，不是任意容器都能这样转换。
- **【实现】RefCell 是 `Cell<BorrowFlag>` 加 `UnsafeCell<T>` 等字段。** 1.85 的 `BorrowFlag` 为 `isize`：0 无借用，正数计活跃 Ref，负数计活跃 RefMut；`borrow` / `borrow_mut` 冲突时 panic，`try_borrow*` 返回错误。计数还要处理溢出边界。
- **负数不只有 −1。** `RefMut::map_split` 可把一个独占借用分成指向不重叠部分的多个 guard；底层必须跟踪全部 guard。多个可变 guard 可成立的前提是合法分裂，不是允许多个别名化 `&mut T`。
- **guard 的 Drop 恢复标记，而不是 GC 回收引用。** forget / leak guard 可让后续借用一直失败；安全 Rust 允许这种泄漏。因此健全性不能建立在“用户一定会析构 guard”的假设上。
- **组合类型解决不同问题。** `Rc<RefCell<T>>` 适合单线程共享所有权加动态借用；`Arc<Mutex<T>>` 用线程同步控制访问。RefCell panic 与 Mutex poisoning 都不是同一个“借用检查器”。

**语义示例 S06：** 分裂出的两个可变 guard 分别访问互不重叠的元素。

```rust
use std::cell::{RefCell, RefMut};

fn main() {
	let cell = RefCell::new([1u32, 2]);
	let (mut left, mut right) = RefMut::map_split(cell.borrow_mut(), |a| {
		let (l, r) = a.split_at_mut(1);
		(&mut l[0], &mut r[0])
	});
	*left += 10;
	*right += 20;
	assert!(cell.try_borrow().is_err());
	drop((left, right));
	assert_eq!(*cell.borrow(), [11, 22]);
}
```

**区分度追问：** 为什么 `UnsafeCell<T>` 可与 `T` 具有相同布局，`Option<UnsafeCell<T>>` 却不一定与 `Option<T>` 同样大小？RefCell 为什么不能靠 Arc 包装变成 Sync？

**官方依据 / 源码入口：** [UnsafeCell][std-unsafe-cell]、[Cell][std-cell]、[RefCell][std-ref-cell]、[`core/cell.rs` 的 BorrowFlag 与 guard][src-cell]。

---

<a id="q07"></a>
## 07. async fn 如何转成 Future 状态机？跨 await 的借用、Send 与取消有哪些隐藏边界？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **【保证 / 实现】调用 async fn 构造 Future，不等于已经执行函数体。** 捕获参数、创建 Future 可能有求值成本；函数体在 poll 时推进。编译器将暂停点及跨暂停点存活的局部值降为 coroutine 状态机，MIR transform 决定各状态保存的数据和 drop 路径。
- **状态机不是固定的手写 enum ABI。** 常用“判别状态 + 保存的局部值”解释；编译器可复用互斥状态的存储。Future 大小取决于跨 await 的存活值、嵌套 Future、对齐及优化，不是源代码局部变量大小的简单总和。
- **`poll(Pin<&mut Self>, &mut Context) -> Poll<Output>` 是协作契约。** Pending 时必须安排就绪后唤醒；Ready 后不应再次 poll，具体实现可 panic 或采取其他行为，但安全调用不能由此成为 UB。poll 不应长时间阻塞线程。
- **跨 await 的引用可形成地址敏感关系。** 编译器生成的 Future 可能保存对自身字段的引用，所以常是 `!Unpin`；并非所有 Future 都自引用，Future trait 也不要求自引用。Pin 解决地址稳定契约，不解决访问同步。
- **Future 的 Send 取决于整个被保存的状态。** 非 Send 参数 / 捕获或跨暂停点保存的 guard 可能使 Future 非 Send；“代码看起来只在 await 前用过”不等于状态布局已经排除它。明确的词法块可帮助表达释放边界；还应检查初始未 poll 状态。
- **取消通常表现为丢弃仍未完成的 Future。** 会析构当前已初始化的字段，但 await 后的代码和异步清理不会自动运行；已发出的 I/O、外部副作用是否取消由具体协议决定。内存安全不等于事务回滚、消息不丢或业务取消安全。
- **async 不自动并行，也不自动产生 Reactor。** 单任务内大量 CPU 工作或阻塞调用会占住 poll 所在线程；调度公平性和工作窃取是 Executor 策略，不是语言的保证。

**区分度追问：** 一个 Future 在第一次 poll 前就被跨线程移动，为什么也要考虑参数的 Send？为什么 drop 一个写操作 Future 不能保证“对端完全没有收到数据”？

**官方依据 / 源码入口：** [Future 契约][std-future]、[coroutine MIR transform][src-coroutine]、[Pin][std-pin]、[async / await 稳定说明][release-139]。

---

<a id="q08"></a>
## 08. Pin / Unpin 到底承诺什么？为什么自引用、字段投影与 Drop 的组合容易不健全？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **【保证】Pin 固定的是被指向的值，不是指针句柄。** 移动 `Pin<Box<T>>` 本身不等于移动堆上的 `T`。Pin 是库级 unsafe 契约，不是编译器自动修复内部指针的魔法，也不必总伴随堆分配；可在满足条件的栈存储上 pin。
- **Unpin 是“本类型不依赖 pinning 不变量”的 auto trait。** `T: Unpin` 时可安全通过 Pin 获得通常的可变访问；`!Unpin` 不是“任何位置都不能 move”，而是在建立 pinning 契约之后不得破坏它。通常通过 `PhantomPinned` 阻止自动 Unpin。
- **自引用要先建立稳定位置，再创建指向内部的引用 / 指针关系。** 在普通可移动值里缓存字段地址，再把整个对象装入 Box，已经移动过一次；仅仅给最后得到的 Box 加 Pin 不会修复旧地址。
- **结构化投影是额外设计选择。** 若把 `Pin<&mut Struct>` 投影成 `Pin<&mut Field>`，必须保证父类型的 Unpin、移动 / 替换操作和 Drop 都维持该字段的 pinning；不能同时通过其他安全路径获得可搬出该字段的 `&mut Field`。
- **Drop guarantee 不只是“析构前地址不变”。** 被 pin 的地址敏感值在存储失效或复用之前须按契约析构。析构器不得移动结构化 pinned 字段；`Pin::set` 可先正确析构旧值再原位替换，因此“Pin 永远不能替换值”也不准确。泄漏而不复用内存与违规复用不是一回事。
- **unsafe 构造 / 投影要审计所有后续路径。** `Pin::new_unchecked`、`get_unchecked_mut`、`map_unchecked_mut` 不是“我现在没移动所以安全”；要覆盖用户能做的替换、析构、panic 和别名访问。

**语义示例 S08：** 移动 pinned Box 的句柄并不移动其指向的值；示例不构造自引用。

```rust
use std::marker::PhantomPinned;

struct AddressSensitive {
	_value: u32,
	_pin: PhantomPinned,
}

fn main() {
	let pinned = Box::pin(AddressSensitive { _value: 7, _pin: PhantomPinned });
	let before = pinned.as_ref().get_ref() as *const AddressSensitive;
	let moved_handle = pinned;
	let after = moved_handle.as_ref().get_ref() as *const AddressSensitive;
	assert_eq!(before, after);
}
```

**区分度追问：** 一个结构同时含 pinned 和 unpinned 字段，什么时候可以对后者做 `mem::replace`？为什么为父类型手写 Unpin 可能让先前的字段投影不健全？

**官方依据 / 源码入口：** [Pin 的库契约、投影与 Drop guarantee][std-pin]、[PhantomPinned][std-phantom-pinned]。

---

<a id="q09"></a>
## 09. unsafe 的真正边界是什么？为什么含 unsafe 的安全 API 必须对所有合法客户端负责？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **【保证】教材的五类额外能力是：** 解引用裸指针、调用 unsafe 函数 / 方法、访问或修改可变 static、实现 unsafe trait、访问 union 字段。它们是教学分类，不是“关闭五种检查”。创建裸指针本身通常不需要 unsafe。
- **unsafe 内仍检查类型、借用与生命周期。** 裸指针绕开了部分可静态验证的引用关系，但程序员必须证明其实际访问满足有效性、对齐、范围、别名与存活要求；编译器仍可利用这些承诺优化代码。
- **unsafe fn 声明调用前提；unsafe 块承担实现证明。** 安全封装必须让任意合法的 safe 客户端都无法触发 UB，包括 forget、panic、别名组合和并发调用。不能以“调用者不该那样用”为一个没有 unsafe 前提的 API 辩护。
- **UB 不限于 use-after-free。** 无效值、越界 / 不对齐访问、数据竞争、违规别名、错误 ABI 和不允许的展开等都有风险；具体清单不是完整形式化规范。`bool` 的非 0/1 位模式、无效 enum 判别值、无效引用可在产生值时已经 UB，不必等到解引用。
- **union 与 static 要看细粒度规则。** union 字段读取需要 unsafe，写入字段本身可以是安全操作；读取后的类型有效性仍要证明。可变 static 的共享全局访问要单独同步；Edition 2024 的 `static_mut_refs` 默认 deny，裸指针也不是数据竞争逃生门。
- **【Edition 2024】安全性义务更显式。** 外部声明块须为 `unsafe extern`，其中可以有被声明者承诺安全的 `safe fn`；`no_mangle` / `export_name` / `link_section` 要用 `#[unsafe(...)]`。`unsafe_op_in_unsafe_fn` 默认 warning，不是自动 hard error，也不取消调用者前提。

**区分度追问：** 为什么一个返回 `&mut T` 的安全包装必须审计用户随后执行 `mem::forget` 的路径？“写入 union 字段安全”为什么不能推出“以另一个字段类型读出来也安全”？

**官方依据 / 源码入口：** [Unsafe Rust][book-unsafe]、[UB Reference][ref-ub]、[unions][ref-union]、[unsafe 函数体 lint][ed-unsafe-fn]、[unsafe attributes][ed-unsafe-attrs]、[static mut 引用][ed-static-mut]、[外部块][ref-extern]。

---

<a id="q10"></a>
## 10. Rust 的结构体与枚举怎样布局？padding、niche 与 repr 为什么不能只靠 size_of 猜？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **【保证】默认 `repr(Rust)` 不保证声明顺序的字段偏移。** 保证适当对齐、字段不重叠等基本性质；实现可重排以优化空间。相同源代码在不同编译器 / target 下的偶然偏移不是可持久化格式或 FFI 契约。
- **`repr(C)` 固定的是目标 C ABI 下的布局规则。** 字段按声明顺序并插入 alignment padding，整体大小取整到对齐；它不把嵌套 `repr(Rust)` 字段自动变成 C 表示。`repr(transparent)` 对满足条件的单个非零大小、非平凡对齐字段提供表示委托。
- **enum 大小不等于最大 payload。** 还要考虑 tag、对齐、padding，以及能否用某变体的无效位模式作为其他变体的 niche。默认枚举的编码方式不稳定；带数据的 `repr(C)` / 整数 repr 需按各自规则解释。
- **NPO 有明确保证列表。** 对 `&U`、`&mut U`、默认分配器 `Box<U>`、`NonNull<U>` 的 Sized 情形，及 NonZero、相应函数指针与合规 transparent 包装，Option 文档给出大小 / 对齐 / 调用 ABI 保证；全零表示 None 另有适用条件。不能推广到任意裸指针、Rc / Arc、DST 或 Result 组合。
- **元数据与容器字段要区分。** `Vec` / `String` 有指针、长度、容量；Sized Box 没有三元组；切片指针逻辑上带长度，trait object 带 vtable。当前常见 target 的“两机器字”观察不是全部 DST 的通用 ABI 承诺。
- **相同布局不等于可任意 transmute。** padding 可能未初始化；`UnsafeCell` / `MaybeUninit` 会影响外层 niche 利用；`repr(packed)` 字段可能不对齐，构造普通引用仍有约束。序列化整个结构体的原始字节可能既不健全又泄漏 padding 内容。

**语义示例 S10：** 只断言文档明确保证的 Sized NPO / Box 表示，不猜字段偏移。

```rust
use std::{mem::size_of, num::NonZeroU64};

fn main() {
	assert_eq!(size_of::<Option<&u64>>(), size_of::<&u64>());
	assert_eq!(size_of::<Option<NonZeroU64>>(), size_of::<NonZeroU64>());
	assert_eq!(size_of::<Box<u64>>(), size_of::<usize>());
}
```

**区分度追问：** 为什么 `Option<NonNull<u8>>` 的优化不能直接推广到 `Option<UnsafeCell<NonNull<u8>>>`？为何给外层加 `repr(C)` 不能修复内层类型的 Rust 布局？

**官方依据 / 源码入口：** [类型布局与 repr][ref-layout]、[Option 表示保证][std-option]、[Box 布局][std-box]、[UnsafeCell 布局][std-unsafe-cell]。

---

<a id="q11"></a>
## 11. Mutex / RwLock 怎样同步与中毒？同步锁和异步锁各有什么死锁与恢复风险？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **锁提供互斥 / 共享访问和同步关系，guard 提供 RAII 解锁。** RwLock 允许多个读者或一个写者；“读多写少”不自动使它更快，读者元数据、缓存行争用及写者等待都可能是瓶颈。
- **【实现】std 锁后端按 target 选择。** 1.85.0 中 Linux、Android、普通 Windows 等有 std 自身的 futex 路径；Apple 的 Mutex 有 pthread 后备路径，RwLock 后备并非统一 `pthread_rwlock_t`。不要把某平台实现当作跨平台公平性保证。
- **中毒是异常安全提示，不是内存安全证明。** Mutex 持有独占 guard 期间发生 Rust unwinding panic，通常记录可能被破坏的数据不变量；RwLock 的读者 panic 不使锁中毒，写者可能使其中毒。`PoisonError` 可取回 guard，修复后可 `clear_poison`，不能不检查数据就机械清除。
- **【实现】poison flag 依赖 guard 创建 / 析构时的 panic 状态。** 这不是完整异常检测器，已在 panic 上下文、跨上下文保存 guard 等特殊路径不能套用简单口诀；abort 根本不提供普通 unwind 恢复。unsafe soundness 不能依赖“未中毒所以 payload 必然有效”。
- **【保证 / 平台】std guard 不可 Send。** `MutexGuard`、读 / 写 RwLock guard 的负实现是标准库契约；不能从某 OS 可跨线程 unlock 推导 std 允许。递归加锁、锁升级与读写公平性也不能假定跨平台可用。
- **同步 Mutex 的竞争会阻塞线程；异步 Mutex 的等待通常挂起任务并登记 Waker。** 在 executor 线程上持同步锁跨 await，可能使其他任务阻塞该线程而阻止持锁者恢复；即使当前无竞争也可能制造后续调度风险。短、无 await 的临界区不必一律换异步锁。
- **异步锁不消除依赖环。** 持异步锁等待另一个必须获取同一锁的任务仍会死锁；公平性、取消等待者和中毒策略由具体实现决定，不是 async 语言规则。缩短临界区、锁顺序与拆分状态比换一种 Mutex 名字更重要。

**区分度追问：** 为什么 RwLock 读 guard 的 panic 通常不应 poison？在单线程 Executor 上，即使锁类型可跨 await 持有，如何构造纯任务级死锁？

**官方依据 / 源码入口：** [Mutex][std-mutex]、[RwLock][std-rwlock]、[poison flag][src-poison]、[Mutex 后端选择][src-mutex-backend]、[RwLock 后端选择][src-rwlock-backend]。

---

<a id="q12"></a>
## 12. Relaxed / Acquire / Release / SeqCst 如何建立同步？为什么原子操作不等于正确的无锁协议？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **【保证】原子性、顺序与对象生命周期是不同问题。** Relaxed 保证该原子操作不可撕裂并参与该位置的修改顺序，不为其他数据建立发布关系；独立计数可用 Relaxed，读取指针指向的普通 payload 却还需要有效的同步及回收协议。
- **Release / Acquire 通过读到相应发布建立关系。** 发布前的操作可先于成功观察发布的消费者后续操作；不是“任意 Acquire 都看见所有 Release”，也不是把所有缓存强制刷入一个全局内存。release sequence 等细节还会影响 RMW 链。
- **RMW 的两半要分别分析。** Acquire 的 RMW 写入部分可是 Relaxed，Release 的读部分可是 Relaxed；AcqRel 同时提供两种约束。SeqCst 还为相应 SeqCst 操作提供全序，但不把任意非原子访问自动变成合法。
- **CAS 的失败路径是一次读取。** `compare_exchange` 的 failure 只能 Relaxed / Acquire / SeqCst，不能 Release / AcqRel；失败时是否要消费所读到对象决定需要的 ordering。weak CAS 可伪失败；成功 CAS 也不能证明期间没有 A→B→A。
- **【实现】Arc clone 用 Relaxed 强计数增量；drop 用 Release 减量。** 最后一个 strong 走 Acquire 同步后销毁值，普通构建使用相应 fence；这保证引用持有期间的使用与销毁协调。clone 不是发布任意用户数据的通用屏障。
- **ABA 与回收不是一个标签能彻底解决。** pointer 地址再次相等可能指向新对象；计数标签也要考虑溢出。hazard pointer、epoch、引用计数等方案分别需要证明读者保活、退休与复用边界，还要区分 lock-free、wait-free 和仅无显式 Mutex。

**语义示例 S12：** ready 发布数据；data 也使用原子，避免示例需要裸指针 / UnsafeCell。

```rust
use std::{sync::{Arc, atomic::{AtomicBool, AtomicUsize, Ordering}}, thread};

fn main() {
	let shared = Arc::new((AtomicUsize::new(0), AtomicBool::new(false)));
	let writer = Arc::clone(&shared);
	let handle = thread::spawn(move || {
		writer.0.store(42, Ordering::Relaxed);
		writer.1.store(true, Ordering::Release);
	});
	while !shared.1.load(Ordering::Acquire) {
		thread::yield_now(); // 仅为语义演示，不是生产等待策略或性能基准。
	}
	assert_eq!(shared.0.load(Ordering::Relaxed), 42);
	handle.join().unwrap();
}
```

**区分度追问：** 把 ready 的 Release / Acquire 换成 Relaxed，为什么原子 data 仍不会数据竞争，却失去“读到 ready 后必为 42”的协议保证？为什么在 x86 上跑通不够？

**官方依据 / 源码入口：** [Ordering][std-ordering]、[原子模块][std-atomic]、[CAS][std-cas]、[Arc 的计数 / fence 路径][src-arc]。

---

<a id="q13"></a>
## 13. Drop 如何处理部分移动与异常路径？RAII 为什么仍允许资源泄漏？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **【保证】move 转移责任，不运行源值析构器。** 没有用户 Drop 的聚合类型可部分移动，其余仍初始化的字段随后释放；实现 Drop 的类型不能随意直接搬出字段，因为 `drop(&mut self)` 要面对完整有效的 self。可用 Option::take、替换或精心设计的底层表示处理。
- **【实现】MIR drop elaboration 将抽象 drop 展开为具体控制流。** move / 初始化分析决定静态 drop、条件 drop 或字段拆解；运行时不确定时使用 drop flags。不是每个对象内部永久存放一个“已析构”字节。
- **【保证】析构顺序有具体规则。** 局部绑定通常逆声明顺序；结构体字段按声明顺序；若类型有 Drop，先执行用户 Drop，再析构字段。闭包按值捕获字段的析构顺序不能当作稳定接口；Vec 的元素析构顺序也不保证固定。
- **临时值作用域与 NLL 要区分。** 借用结束不直接使 guard / owner drop。Edition 2024 缩短部分 `if let` 与尾表达式临时值的存活，可能改变锁释放时机，不能把旧 Edition 的临时值口诀当作全版本事实。
- **RAII 保证正常释放路径，不保证绝无泄漏。** `Rc` 强环、`mem::forget`、泄漏 Box、进程 abort / exit 都可能不运行相关析构；泄漏本身不等于 UB。安全封装必须承受合法客户端忘记析构，不能靠 Drop 才消除已经暴露的悬垂风险。
- **Rust 与 GC 的取舍不是“有 / 无自动管理”。** Rust 把独占资源与释放责任纳入类型及局部作用域，降低 tracing GC 的停顿需求；共享环、缓存寿命、外部资源和背压仍需设计。GC 也不能替代文件 / 锁等资源协议；Rust 引用计数也不是通用 cycle collector。

**区分度追问：** 为什么 NLL 接受一个借用提前结束的程序，Mutex guard 却仍可能保持到作用域末尾？一个 unsafe 容器为什么不能假定用户一定析构迭代器？

**官方依据 / 源码入口：** [Destructors][ref-drop]、[Drop][std-drop]、[drop elaboration][dev-drop]、[MIR 实现][src-drop-elab]、[forget][std-forget]、[2024 if let][ed-iflet]、[2024 尾表达式][ed-tail]。

---

<a id="q14"></a>
## 14. panic 的 unwind 与 abort 如何影响释放和异常安全？catch_unwind 能保证什么？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **【保证 / 平台】panic 策略决定是否展开。** unwind 沿调用栈执行清理路径及已初始化对象的析构；abort 终止进程，不承诺这些 Rust Drop。展开的底层机制、异常表和代价依赖平台与工具链，不能把某个 ABI 当作所有 target 的实现。
- **展开并不等于事务回滚。** Drop 可释放内存和锁，但已修改的数据 / 外部副作用不自动复原。容器实现通常先维护内存安全所需的初始化状态，再讨论强异常安全或业务不变量。
- **unwinding 期间析构器再次 panic 通常导致 abort。** 析构器应避免失控失败；若明确在内部捕获，结果又要单独分析。不能许诺“发生 panic 后所有剩余资源一定释放”。
- **catch_unwind 只捕获 unwinding panic。** 不捕获 abort、进程退出等；panic hook 在捕获之前运行。Err 中的 payload 被析构也可能再次 panic，因此恢复路径自身还需要审计。
- **UnwindSafe 是异常安全提示，不是内存安全的 unsafe trait。** 它阻止某些跨捕获边界共享可变状态的无审计使用；`AssertUnwindSafe` 只是由开发者承担逻辑审查，不会修复被破坏的数据。
- **FFI unwind 与捕获互通是两层规则。** Rust panic 跨不允许 unwind 的 C 边界会 abort；`C-unwind` 允许相应展开，不保证 C++ catch 与 Rust payload 互通。经合适 ABI 进入 Rust 的 foreign exception，被 catch_unwind 捕获时是文档列出的两种未指定行为，而不是可靠的跨语言 catch。

**资料边界：** 1.85.0 的 catch_unwind Notes 指定 foreign exception 可能在执行析构后 abort，或返回 opaque Err；同版 Nomicon FFI 对这种捕获使用更笼统的 undefined 表述。本文采用更具体的 std API 合约，**不据此承诺可恢复的跨语言异常处理**。

**区分度追问：** 为什么 `Result` 适合预期错误，而 catch_unwind 不宜包装每个普通失败？在修改共享结构的一半时 panic，解锁成功为什么仍可能留下不可继续使用的状态？

**官方依据 / 源码入口：** [panic 策略][ref-panic]、[catch_unwind 与 Notes][std-catch]、[UnwindSafe][std-unwind-safe]、[FFI and unwinding][nom-ffi]。

---

<a id="q15"></a>
## 15. Vec / String 怎样分配和扩容？为什么容量、初始化与 UTF-8 是不同层的不变量？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **【保证】Vec 逻辑上是非空指针、长度、容量三元组，字段顺序不保证。** len 个元素已初始化，可析构；len..cap 是预留空间，不是可直接作为 T 读取的对象。空 Vec 不一定分配，容量非零的 ZST Vec 也不需要实际元素存储。
- **【实现 / 保证】RawVec 管分配，Vec 管已初始化元素。** 1.85 使用指针 / 容量 / 分配器等内部表示；ZST 的公开容量为 `usize::MAX`，指针仍需满足对齐和非空要求。地址相同不证明两个逻辑 ZST 元素是同一个可随意重借用的值。
- **扩容可能移动 allocation，旧元素指针因此失效。** 借用检查器阻止安全引用跨冲突的可变扩容；裸指针调用者必须自己维护此条件。`reserve` 是至少容纳需求，不保证增长比例；1.85 `grow_amortized` 通常选择倍增、需求和最小容量的最大值，只是实现。
- **`set_len` 的 unsafe 前提是新范围已初始化且不超容量。** 写入 spare capacity 后才更新 len；中途 panic 要避免重复析构或把未初始化槽当 T。`spare_capacity_mut` 暴露 MaybeUninit，不把预留字节自动变成有效元素。
- **String 的表示来自 Vec<u8>，语义还必须是 UTF-8。** len / capacity 是字节数，不是字符或 grapheme 数；`&str` 不可用任意整数位置安全切片。`as_mut_vec` 等底层通道需在重新暴露 String 时维持有效 UTF-8。
- **收缩与释放不保证进程 RSS 立即下降。** allocator 可缓存块，shrink 也不承诺精确回收；频繁复制 / 扩容、保留过大 capacity 及大量短 String 的 allocator 开销应通过测量定位，而不是只看 asymptotic complexity。

**区分度追问：** 一个批量初始化 Vec 的循环可能在第 k 个元素构造时 panic，如何维护 len / guard 使之前的元素恰好析构一次？为什么 `reserve_exact` 也不是“分配器必返精确字节数”？

**官方依据 / 源码入口：** [Vec guarantees][std-vec]、[String 表示与 UTF-8][std-string]、[`alloc/vec`][src-vec]、[`RawVec`][src-raw-vec]、[`alloc/string.rs`][src-string]。

---

<a id="q16"></a>
## 16. Waker、Executor 与 Reactor 如何协作？怎样避免丢失唤醒与忙等？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **【保证】Pending 是“尚未完成，已安排未来通知”，不是要求 Executor 一直重试。** Executor 保存任务状态并调用 poll；事件或同步对象通过 Waker 请求重新调度。一次 poll 可消费多个就绪事件，也可再次 Pending。
- **wake 不等于立即执行，也不要求与 poll 一一对应。** 多次 wake 可合并；任务只要尚未结束且 Executor 持续驱动，应得到后续 poll 机会。调度器还要处理“正在 poll 时被 wake”的状态转换，避免通知被错误清空。
- **最新的 Context 很重要。** Future 可能在不同任务上下文被 poll，不能永远保留第一次 Waker；需要更新 / 判断 `will_wake`，并避免额外引用循环或无限保留任务。
- **丢失唤醒来自检查与注册之间的竞态。** 典型方案是检查状态、注册 Waker、再检查；事件方先发布状态再 wake，二者使用配套同步。仅用原子布尔或仅保存一个 Waker 都不自动完成证明。
- **【保证】RawWaker 是 unsafe 所有权协议。** clone 建立新的可用所有权，wake 消耗所有权，wake_by_ref 不消耗，drop 释放；构造线程安全 Waker 时各操作须满足并发要求。能用 `Wake` 的 Arc 包装时不必手写裸指针 vtable。
- **Reactor 把外部事件转换成任务通知。** epoll / kqueue 常报告 readiness，收到可读后实际 read 仍可能 WouldBlock，需要非阻塞操作和重新登记；edge-triggered 等模式还要求正确排空和重装协议。
- **【平台】IOCP 主要报告 overlapped I/O completion，不是 Unix readiness 的同义词。** 已提交操作的 buffer / 资源寿命要覆盖完成；取消提交操作与丢弃 Future 不能混为一谈。Executor / Reactor 可组合在同一线程，也可分离，并非语言规定的固定拓扑。

**区分度追问：** 生产者在消费者检查 ready 后、保存 Waker 前完成操作，怎样保证消费者不永久 Pending？同一任务被多个事件同时 wake，队列怎样避免既漏入队又无限重复入队？

**官方依据 / 源码入口：** [Future][std-future]、[Waker][std-waker]、[RawWakerVTable][std-raw-waker]、[Wake][std-wake]、[Async Book 唤醒解释][async-wake]、[epoll][os-epoll]、[kqueue][os-kqueue]、[IOCP][os-iocp]。

---

<a id="q17"></a>
## 17. 闭包如何选择捕获方式并实现 Fn 家族？Edition 为什么会影响 Send 和析构时机？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **【保证 / 实现】闭包有匿名具体类型，捕获成为其环境字段。** 捕获可为共享借用、独特不可变借用、可变借用或按值；具体字段布局不是稳定 ABI。`move` 改变捕获方式，不直接决定调用 trait。
- **FnOnce 表示调用可消耗环境；FnMut 允许通过可变环境调用；Fn 可通过共享环境调用。** 按值捕获但只读取数据的 move closure 仍可实现 Fn；把捕获值搬出通常只实现 FnOnce。调用 trait 来自函数体如何使用环境，不来自有没有 `move` 关键字。
- **【Edition 2021 起】捕获可精确到 place 的字段。** 2018 及以前倾向整体捕获变量；2024 沿用 2021 规则。未捕获字段的可用性、闭包 Send / Sync 和部分析构时间都可能改变。
- **精确捕获并不无限深入。** packed 字段、某些解引用 / 索引和 Drop 相关限制会截断捕获精度；Box 有特殊捕获处理，不能把所有 Deref 智能指针都看成一样。要按 Reference 的 capture precision 规则分析。
- **闭包的生命周期与线程条件由环境决定。** `move` 捕获一个短寿命引用不会使其变 `'static`；捕获 Rc 也不会变 Send。不同 Edition 只捕获其中可 Send 字段时，才可能改变整体可传递性。
- **【版本】1.85 的 async closures 是另一项能力。** 它们可通过 AsyncFn 家族表达从环境借用的异步调用；异步闭包的 lending 情况影响其能否满足普通 FnMut / Fn 期待。不能把 `|| async { ... }` 与 `async || { ... }` 在全部借用场景视为相同。

**跨 Edition 示例 S17：** 2021 / 2024 可只捕获 `sendable`；2018 整体捕获含 Rc 的值，因此应编译失败。

```rust
use std::{rc::Rc, thread};

struct Pair {
	sendable: u32,
	local: Rc<()>,
}

fn main() {
	let pair = Pair { sendable: 7, local: Rc::new(()) };
	let task = thread::spawn(move || pair.sendable);
	assert_eq!(task.join().unwrap(), 7);
	drop(pair.local);
}
```

**区分度追问：** 一个 move closure 为什么还能 Fn？把它改成每次返回一个借用捕获字段的 Future，调用方需要怎样表达这个 Future 的生命周期？

**官方依据 / 源码入口：** [闭包捕获精度与调用 traits][ref-closure]、[Edition 2021 迁移][ed-closure]、[1.85 async closures][release-185]。

---

<a id="q18"></a>
## 18. 关联类型、泛型参数、GAT 与 RPIT 如何影响 API 表达能力和动态分发？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **关联类型通常由实现选择，泛型 trait 参数参与实现身份。** 同一 Self 可对不同 trait 参数有不同实现；普通关联类型则把输出类型绑定到选定实现。二者还受 coherence / orphan / overlap 规则约束，不是风格上随意互换。
- **GAT 表达带参数的关联类型族。** lending iterator 可让 `Item<'a>` 依赖本次 self 借用；普通 Iterator::Item 不随单次 next 的借用变化。1.65 稳定 GAT，不意味着包含 GAT 的接口自动 dyn compatible。
- **RPIT 是由定义者选择的单一隐藏类型，不是运行时任选一个实现。** 每个具体泛型实例有相应隐藏类型；分支返回不同具体类型通常要统一表示。参数位置 impl Trait 与返回位置 impl Trait 的选择权和约束也不同。
- **`use<...>` 控制隐藏类型允许依赖的参数。** “捕获生命周期”不等于“捕获引用值”，也不等于给结果增加 outlives bound；1.85 的 precise capture 还有必须列入相应 type / const 参数等限制。
- **【Edition 2024】没有 use bound 时，RPIT 隐式捕获全部作用域内泛型参数，包括生命周期。** 旧 Edition 的普通函数 RPIT 有较窄的生命周期捕获规则；trait 方法、async 等上下文不能直接套用同一旧口诀。过度捕获可能使调用方认为借用仍在继续。
- **原生 async fn in traits 稳定不等于可动态调用。** 隐藏 Future 不自动 Send；`Self: Send` 也不推出返回 Future: Send。需要明确跨线程契约时可暴露 `impl Future + Send`，需要 dyn 时另设 boxed pinned Future 等擦除接口，并说明分配与生命周期。

**跨 Edition 示例 S18：** 以下代码 2021 应通过、2024 应拒绝；将返回类型改为 `impl Sized + use<>`，两者都可通过。此处没有 type / const 参数，空捕获列表才适用。

```rust,compile_fail
fn count(_: &str) -> impl Sized {
	0usize
}

fn main() {
	let mut text = String::from("a");
	let result = count(&text);
	text.push('b');
	drop(result);
}
```

**区分度追问：** 为什么 `fn f<T>(...) -> impl Trait + use<>` 在 1.85 不能简单照抄上述无泛型示例？怎样给异步 trait 的返回 Future 提供可供下游依赖的 Send 承诺？

**官方依据 / 源码入口：** [关联 items][ref-associated]、[coherence][ref-impls]、[GAT 稳定][release-165]、[impl Trait / precise capture][ref-impl-trait]、[2024 RPIT][ed-rpit]、[1.82][release-182]、[1.75][release-175]。

---

<a id="q19"></a>
## 19. Rust 与 C 互操作时，ABI、布局和分配所有权必须怎样分别证明？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **ABI 是调用约定，repr 是数据表示；两者都要正确。** Rust 默认 ABI 不稳定；`extern "C"` 使用目标平台 C ABI，不自动赋予参数内部字段 C 布局。`repr(C)` 还需逐层审计嵌套字段与 alignment。
- **C 能产生的位模式不一定是有效 Rust 值。** Rust enum 不能接受任意 C 整数判别值；引用还要求非空、对齐、有效目标及正确别名。边界常先接收整数 / 裸指针，再验证并构造 Rust 类型。
- **字符串 / 切片不能直接凭名字传过去。** Vec、String、`&str` 和 Rust trait object 不是通用 C ABI 容器；可传显式 pointer + length 结构，并约定编码、可变性、寿命与释放函数。CString 的 NUL 契约不同于 String 的 UTF-8 契约。
- **分配与释放必须成对。** `Box::from_raw` 要求正确 allocation、layout 与唯一所有权；不能任意包装栈指针或 malloc 结果。`CString::into_raw` 应由匹配的 from_raw 路径回收，C 侧不能随意用 free；跨语言改写字符串长度还会破坏回收契约。
- **部分表示兼容是明确的窄保证。** Sized 的默认分配器 Box 与 C 指针、Option 的相应非空函数指针等有文档保证；这不表示任意智能指针 / enum 都 ABI 兼容，也不消除分配器和生命周期责任。
- **回调需审计线程、重入与上下文。** 外部库是否保留回调、在哪个线程调用、何时注销和释放 context，都影响 Send / Sync 与释放顺序。一个安全的注册函数不能把这些额外前提隐藏给安全客户端。
- **展开矩阵要分方向。** 普通 C 边界上 Rust panic 导致 abort，foreign exception 进入 Rust 属 UB；合适的 C-unwind 边界允许展开但不保证捕获互通。链接工具链、异常运行时与目标 ABI 仍需专项验证。

**区分度追问：** 一个 C API 返回 opaque handle，并允许任意线程销毁，包装器为何仍不一定能 unsafe impl Sync？为何“两边都用系统 allocator”不足以证明 Box::from_raw 合法？

**官方依据 / 源码入口：** [外部声明与 ABI][ref-extern]、[布局][ref-layout]、[Box][std-box]、[CString][std-cstring]、[Option 表示][std-option]、[FFI / unwind][nom-ffi]。

---

<a id="q20"></a>
## 20. HashMap 的 SwissTable 实现怎样工作？为什么平均 O(1) 不能解释生产性能？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **【实现】std 1.85 使用 hashbrown，但要区分依赖要求与锁定版本。** std manifest 声明 0.15 系列，`library/Cargo.lock` 锁定 0.15.2；不要从根锁文件里任意一条 hashbrown 记录推断标准库实现。
- **SwissTable 是开放寻址，不是每 bucket 一条链。** hash 分出定位信息与短指纹；控制字节记录占用 / empty / deleted 等状态。group 扫描先筛选指纹，再对候选 key 做 Eq，减少随机读取完整 key 的次数。
- **group 走目标相关的 SIMD / 字级路径。** 短指纹只是过滤，不是最终相等证明；probe sequence、group 宽度和 bucket 编排是私有实现，不是 HashMap API 的稳定承诺。
- **删除留下的状态影响探测。** 不能随意把 deleted 改为 empty，否则可能提前终止查找；积累 tombstone、扩容 / 重排和预留容量都会改变常数项。实际性能受负载、key 大小、Eq 成本与缓存局部性影响。
- **Hash / Eq 有逻辑契约。** 相等 key 必须 hash 相等；存入后改变决定 Hash / Eq 的状态是逻辑错误，可能导致错误结果、panic 等被封装的行为，但不能由 safe 客户端的逻辑错误直接产生 UB。
- **默认哈希策略与 hashbrown 默认值不是一回事。** std 使用随机种子的 RandomState；1.85 默认底层为 SipHash 1-3，算法不作永久保证。替换 hasher 可改善某些整数 key 场景，但需评估碰撞攻击、可信输入与实际测量。
- **优化从成本分解开始。** 分配 / rehash、hash 计算、Eq、缓存缺失和容量滞留都可能主导；稳定遍历顺序、持久化 hash 值或依赖私有 bucket 地址都不是可支持的设计。

**区分度追问：** 为什么 deleted 与 empty 不能完全等价？一个只改 value 的 map 操作与通过内部可变性改 key 的 hash 状态，在正确性契约上有什么不同？

**官方依据 / 源码入口：** [HashMap][std-hash-map]、[std manifest][src-std-manifest]、[library lockfile][src-library-lock]、[std HashMap 包装][src-hash-map]、[hashbrown 0.15.2 raw table][src-hashbrown]、[RandomState 实现][src-random-state]。

---

<a id="q21"></a>
## 21. MaybeUninit 与 ManuallyDrop 怎样支撑底层容器？初始化、有效值和析构为什么要分开？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **MaybeUninit<T> 允许暂时没有有效 T。** 与 T 具有相应大小 / 对齐 / ABI，但可保存未初始化存储；它不负责自动析构其中的 T。外层布局不一定保留 T 的 niche，因为 MaybeUninit 允许更多位模式。
- **`assume_init*` 是证明边界。** 必须已经写入完整有效的 T；不能先创建 `&mut T` 再说“以后会填好”。out pointer 常用裸指针写入对应字段，完成后才构造有效聚合值。
- **零字节不是任意类型的有效初始值。** 整数可以全零，但引用、NonZero 和部分 enum 不可以；MaybeUninit::zeroed 只产生容器，是否可 assume_init 仍取决于 T。未初始化整数 / 裸指针也不能作为普通值随便读取。
- **逐元素初始化需要异常清理协议。** 构造第 k 个元素失败时，前 k 个有效对象可能要释放，其余不能被 drop；初始化计数 / guard 与最终 len 的更新顺序是健全性核心。
- **ManuallyDrop<T> 保留 T 的有效值要求，只关闭自动 Drop。** 它不是 MaybeUninit；手动 drop 后不得再作为活的 T 暴露。1.85 文档明确把内含 Box 的值手动 drop 后再移动包装列为 UB，并说明该规则可能演进；公共泛型包装与会访问已析构字段的派生 trait 也必须审计。
- **unsafe 内存操作不能省掉所有权账本。** `ptr::read` 可复制位表示而不改变源槽初始化状态；调用者仍须防止双重释放。`ptr::write` 不析构旧值，覆盖已初始化资源可能泄漏；copy 字节也不自动使两个资源所有者都合法。

**语义示例 S21：** 先初始化，再越过 assume_init 的 unsafe 证明边界。

```rust
use std::mem::MaybeUninit;

fn main() {
	let mut slot = MaybeUninit::<u32>::uninit();
	slot.write(42);
	// SAFETY: write 已完整初始化一个有效 u32；此后取得其值。
	let value = unsafe { slot.assume_init() };
	assert_eq!(value, 42);
}
```

**区分度追问：** 为什么 `MaybeUninit<T>` 可包含未初始化字节，`ManuallyDrop<T>` 不可以？怎样用初始化 guard 处理构造过程中 panic，而不依赖所有槽都已有 T？

**官方依据 / 源码入口：** [MaybeUninit][std-maybe-uninit]、[ManuallyDrop][std-manually-drop]、[UB / 有效值][ref-ub]、[ptr 内存操作][std-ptr]。

---

<a id="q22"></a>
## 22. 指针 provenance 与别名规则有哪些边界？Miri、Stacked / Tree Borrows 能证明什么？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **指针不仅是数值地址。** 访问是否有效还依赖 allocation、范围、存活、对齐及 provenance；地址相同不代表拥有同一访问权限。悬垂 / 空 / 不对齐裸指针可以作为值存在，不代表可任意解引用。
- **【保证 / 版本】strict-provenance API 分离地址与来源。** `addr()` 提取地址而不走 exposed-provenance 通道；`with_addr` / `map_addr` 保留原指针 provenance 改变地址，访问仍须满足对象范围等条件。相关方法在 1.84 稳定，不是 1.85 新增全部能力。
- **整数往返不是任意指针修复术。** exposed-provenance 操作是另外的契约；不能仅凭整数看起来落在有效范围，就声称恢复了任意 allocation 的访问权限。地址标签还要在解引用前正确恢复，并维持原 allocation 的来源。
- **借用检查器不是 unsafe 别名规则的完整执行器。** 安全引用携带较强有效性 / 独占约束；违规使用裸指针制造别名后，优化器仍可利用这些约束。UnsafeCell 只改变共享引用的特定不可变假设，不能洗掉所有冲突。
- **【实验】Stacked Borrows / Tree Borrows 是研究和工具模型。** 可辅助推理 reborrow 与访问权限失效，但不能宣称它们就是完整 Rust 正式语义；LLVM noalias、Polonius 与这些模型也不是同一件事。
- **Miri 是动态检查，不是完整证明。** 能发现被执行路径上的多类无效值、越界、use-after-free、数据竞争及模型下的别名问题；没覆盖的输入 / 线程调度、FFI 和模型缺口不会因一次通过而消失。工具及模型会演进，当前接受不保证未来仍接受。
- **审计结论要附证据范围。** unsafe 代码的 Safety 注释应写 allocation / 初始化 / alias / 并发 / Drop 不变量；编译、Miri、sanitizer、stress 与性能测试各覆盖不同维度，任何一个都不是“所有 UB 已被证明不存在”的证书。

**区分度追问：** 缓存指针的整数地址并在 allocation 释放 / 复用后再转回指针，为什么“地址相等”仍不够？Miri 通过与借用检查通过分别证明了哪些、没证明哪些事情？

**官方依据 / 源码入口：** [ptr 的 provenance 契约][std-ptr]、[1.84 API 稳定][release-184]、[UB / aliasing 边界][ref-ub]、[UnsafeCell][std-unsafe-cell]、[Miri 工具与模型限制][miri]。

---

## 面试使用与验证范围

### 如何评价候选人

- **概念级：** 能给出名词定义，但将 Arc 等同于数据线程安全、Pin 等同于堆分配、unsafe 等同于关闭检查。
- **工程级：** 能分析正常路径、成本、panic / 取消与版本差异，知道何时查文档而不是依赖偶然行为。
- **Principal / Staff 级：** 能给出不变量与反例，区分类型保证、实现、平台和实验模型；面对 unsafe / 无锁 / FFI 边界能说明证明义务、验证盲区和可维护的 API 取舍。

### 本文验证范围

- 官方正文与固定源码核对覆盖版本表及每题关键机制；来源链接是追踪入口，不代表已经逐行证明编译器或标准库健全性。
- Markdown 检查通过：22 题连续编号、星级降序、22 个目录锚点、答案 / 追问 / 来源齐全、94 条引用定义无缺失或未使用、代码围栏与新增文件空白检查。
- 94 条引用目标通过 HTTP 可达性检查；只验证目标页面 / 文件可达，不验证全部片段锚点，也不代替正文内容核对。
- 11 个独立语义示例在本地 **rustc 1.98.0、aarch64-apple-darwin** 上共执行 16 项检查，全部符合预期：正常示例以 Edition 2024 编译运行；明确拒绝的示例检查编译失败；S17 / S18 另比较相应 Edition，并检查 S18 的 `use<>` 修正。有意被拒绝的代码未执行。
- **本地仅安装上述 stable 工具链，未在 rustc 1.85.0 上执行示例。** 1.85.0 的口径来自版本化文档与固定源码，不把 1.98.0 的编译结果冒充该版本实测。
- 未运行 Miri、Polonius、sanitizer、loom / 弱内存模型枚举、压力 / 性能测试、跨平台锁实验或真实 C / C++ 互操作。普通示例通过不证明无锁协议、所有 unsafe 路径或 ABI 都已验证。

## 官方资料与固定源码索引

[release-185]: https://blog.rust-lang.org/2025/02/20/Rust-1.85.0/
[release-nll]: https://blog.rust-lang.org/2022/08/05/nll-by-default/
[release-139]: https://blog.rust-lang.org/2019/11/07/Rust-1.39.0/
[release-165]: https://blog.rust-lang.org/2022/11/03/Rust-1.65.0/
[release-175]: https://blog.rust-lang.org/2023/12/28/Rust-1.75.0/
[release-182]: https://blog.rust-lang.org/2024/10/17/Rust-1.82.0/
[release-184]: https://blog.rust-lang.org/2025/01/09/Rust-1.84.0/
[dev-borrow]: https://rustc-dev-guide.rust-lang.org/borrow-check.html
[dev-two-phase]: https://rustc-dev-guide.rust-lang.org/borrow-check/two-phase-borrows.html
[dev-mono]: https://rustc-dev-guide.rust-lang.org/backend/monomorph.html
[dev-drop]: https://rustc-dev-guide.rust-lang.org/mir/drop-elaboration.html
[src-borrow]: https://github.com/rust-lang/rust/blob/1.85.0/compiler/rustc_borrowck/src/lib.rs
[src-region]: https://github.com/rust-lang/rust/blob/1.85.0/compiler/rustc_borrowck/src/region_infer/mod.rs
[src-options]: https://github.com/rust-lang/rust/blob/1.85.0/compiler/rustc_session/src/options.rs
[src-mono]: https://github.com/rust-lang/rust/blob/1.85.0/compiler/rustc_monomorphize/src/collector.rs
[src-vtable]: https://github.com/rust-lang/rust/blob/1.85.0/compiler/rustc_trait_selection/src/traits/vtable.rs
[src-coroutine]: https://github.com/rust-lang/rust/blob/1.85.0/compiler/rustc_mir_transform/src/coroutine.rs
[src-drop-elab]: https://github.com/rust-lang/rust/blob/1.85.0/compiler/rustc_mir_transform/src/elaborate_drops.rs
[ref-variance]: https://doc.rust-lang.org/1.85.0/reference/subtyping.html
[ref-bounds]: https://doc.rust-lang.org/1.85.0/reference/trait-bounds.html#higher-ranked-trait-bounds
[ref-dyn]: https://doc.rust-lang.org/1.85.0/reference/types/trait-object.html
[ref-traits]: https://doc.rust-lang.org/1.85.0/reference/items/traits.html#dyn-compatibility
[ref-ub]: https://doc.rust-lang.org/1.85.0/reference/behavior-considered-undefined.html
[ref-union]: https://doc.rust-lang.org/1.85.0/reference/items/unions.html
[ref-layout]: https://doc.rust-lang.org/1.85.0/reference/type-layout.html
[ref-drop]: https://doc.rust-lang.org/1.85.0/reference/destructors.html
[ref-panic]: https://doc.rust-lang.org/1.85.0/rustc/codegen-options/index.html#panic
[ref-extern]: https://doc.rust-lang.org/1.85.0/reference/items/external-blocks.html
[ref-closure]: https://doc.rust-lang.org/1.85.0/reference/types/closure.html
[ref-associated]: https://doc.rust-lang.org/1.85.0/reference/items/associated-items.html
[ref-impls]: https://doc.rust-lang.org/1.85.0/reference/items/implementations.html#trait-implementation-coherence
[ref-impl-trait]: https://doc.rust-lang.org/1.85.0/reference/types/impl-trait.html
[std-phantom]: https://doc.rust-lang.org/1.85.0/std/marker/struct.PhantomData.html
[std-phantom-pinned]: https://doc.rust-lang.org/1.85.0/std/marker/struct.PhantomPinned.html
[std-box]: https://doc.rust-lang.org/1.85.0/std/boxed/index.html#memory-layout
[std-rc]: https://doc.rust-lang.org/1.85.0/std/rc/struct.Rc.html
[std-arc]: https://doc.rust-lang.org/1.85.0/std/sync/struct.Arc.html
[std-send]: https://doc.rust-lang.org/1.85.0/std/marker/trait.Send.html
[std-sync]: https://doc.rust-lang.org/1.85.0/std/marker/trait.Sync.html
[std-mutex]: https://doc.rust-lang.org/1.85.0/std/sync/struct.Mutex.html
[std-rwlock]: https://doc.rust-lang.org/1.85.0/std/sync/struct.RwLock.html
[std-unsafe-cell]: https://doc.rust-lang.org/1.85.0/std/cell/struct.UnsafeCell.html
[std-cell]: https://doc.rust-lang.org/1.85.0/std/cell/struct.Cell.html
[std-ref-cell]: https://doc.rust-lang.org/1.85.0/std/cell/struct.RefCell.html
[std-future]: https://doc.rust-lang.org/1.85.0/std/future/trait.Future.html
[std-pin]: https://doc.rust-lang.org/1.85.0/std/pin/index.html
[std-option]: https://doc.rust-lang.org/1.85.0/std/option/index.html#representation
[std-ordering]: https://doc.rust-lang.org/1.85.0/std/sync/atomic/enum.Ordering.html
[std-atomic]: https://doc.rust-lang.org/1.85.0/std/sync/atomic/index.html
[std-cas]: https://doc.rust-lang.org/1.85.0/std/sync/atomic/struct.AtomicUsize.html#method.compare_exchange
[std-drop]: https://doc.rust-lang.org/1.85.0/std/ops/trait.Drop.html
[std-forget]: https://doc.rust-lang.org/1.85.0/std/mem/fn.forget.html
[std-catch]: https://doc.rust-lang.org/1.85.0/std/panic/fn.catch_unwind.html
[std-unwind-safe]: https://doc.rust-lang.org/1.85.0/std/panic/trait.UnwindSafe.html
[std-vec]: https://doc.rust-lang.org/1.85.0/std/vec/struct.Vec.html#guarantees
[std-string]: https://doc.rust-lang.org/1.85.0/std/string/struct.String.html
[std-waker]: https://doc.rust-lang.org/1.85.0/std/task/struct.Waker.html
[std-raw-waker]: https://doc.rust-lang.org/1.85.0/std/task/struct.RawWakerVTable.html
[std-wake]: https://doc.rust-lang.org/1.85.0/std/task/trait.Wake.html
[std-cstring]: https://doc.rust-lang.org/1.85.0/std/ffi/struct.CString.html
[std-hash-map]: https://doc.rust-lang.org/1.85.0/std/collections/struct.HashMap.html
[std-maybe-uninit]: https://doc.rust-lang.org/1.85.0/std/mem/union.MaybeUninit.html
[std-manually-drop]: https://doc.rust-lang.org/1.85.0/std/mem/struct.ManuallyDrop.html
[std-ptr]: https://doc.rust-lang.org/1.85.0/std/ptr/index.html
[src-rc]: https://github.com/rust-lang/rust/blob/1.85.0/library/alloc/src/rc.rs
[src-arc]: https://github.com/rust-lang/rust/blob/1.85.0/library/alloc/src/sync.rs
[src-cell]: https://github.com/rust-lang/rust/blob/1.85.0/library/core/src/cell.rs
[src-poison]: https://github.com/rust-lang/rust/blob/1.85.0/library/std/src/sync/poison.rs
[src-mutex-backend]: https://github.com/rust-lang/rust/blob/1.85.0/library/std/src/sys/sync/mutex/mod.rs
[src-rwlock-backend]: https://github.com/rust-lang/rust/blob/1.85.0/library/std/src/sys/sync/rwlock/mod.rs
[src-vec]: https://github.com/rust-lang/rust/blob/1.85.0/library/alloc/src/vec/mod.rs
[src-raw-vec]: https://github.com/rust-lang/rust/blob/1.85.0/library/alloc/src/raw_vec.rs
[src-string]: https://github.com/rust-lang/rust/blob/1.85.0/library/alloc/src/string.rs
[src-std-manifest]: https://github.com/rust-lang/rust/blob/1.85.0/library/std/Cargo.toml
[src-library-lock]: https://github.com/rust-lang/rust/blob/1.85.0/library/Cargo.lock
[src-hash-map]: https://github.com/rust-lang/rust/blob/1.85.0/library/std/src/collections/hash/map.rs
[src-hashbrown]: https://docs.rs/crate/hashbrown/0.15.2/source/src/raw/mod.rs
[src-random-state]: https://github.com/rust-lang/rust/blob/1.85.0/library/std/src/hash/random.rs
[nom-dropck]: https://doc.rust-lang.org/1.85.0/nomicon/dropck.html
[nom-send-sync]: https://doc.rust-lang.org/1.85.0/nomicon/send-and-sync.html
[nom-ffi]: https://doc.rust-lang.org/1.85.0/nomicon/ffi.html#ffi-and-unwinding
[book-unsafe]: https://doc.rust-lang.org/1.85.0/book/ch20-01-unsafe-rust.html
[ed-closure]: https://doc.rust-lang.org/1.85.0/edition-guide/rust-2021/disjoint-capture-in-closures.html
[ed-rpit]: https://doc.rust-lang.org/1.85.0/edition-guide/rust-2024/rpit-lifetime-capture.html
[ed-iflet]: https://doc.rust-lang.org/1.85.0/edition-guide/rust-2024/temporary-if-let-scope.html
[ed-tail]: https://doc.rust-lang.org/1.85.0/edition-guide/rust-2024/temporary-tail-expr-scope.html
[ed-unsafe-fn]: https://doc.rust-lang.org/1.85.0/edition-guide/rust-2024/unsafe-op-in-unsafe-fn.html
[ed-unsafe-attrs]: https://doc.rust-lang.org/1.85.0/edition-guide/rust-2024/unsafe-attributes.html
[ed-static-mut]: https://doc.rust-lang.org/1.85.0/edition-guide/rust-2024/static-mut-references.html
[async-wake]: https://rust-lang.github.io/async-book/02_execution/03_wakeups.html
[os-epoll]: https://man7.org/linux/man-pages/man7/epoll.7.html
[os-kqueue]: https://man.freebsd.org/cgi/man.cgi?query=kqueue&sektion=2
[os-iocp]: https://learn.microsoft.com/en-us/windows/win32/fileio/i-o-completion-ports
[miri]: https://github.com/rust-lang/miri
