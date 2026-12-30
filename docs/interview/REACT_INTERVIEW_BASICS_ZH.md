# React 基础与底层原理面试题：20 道高频问题

> 面向中高级与资深前端面试。题目按实际面试中的预估高频程度降序排列；星级及同星级内顺序属于经验判断，不是统计调查。本文聚焦 React 本身，不展开 Redux、React Router 等生态库。

## 版本与阅读口径

- **主口径：React / React DOM 19.2.x，默认未启用 React Compiler。** 实现细节固定参考 `facebook/react` 的 `v19.2.0` 源码标签；该标签用于机制研究，不是生产补丁版本推荐。[React 19.2 发布说明][release-192]
- **React Compiler 单独采用 1.0 口径。** 它是需要接入构建链的优化工具，不会因为升级 React 19 自动启用。[Compiler 1.0 发布说明][compiler]
- API 行为与私有实现分开理解：Fiber 字段、队列结构、调度策略是指定版本的实现，不应当作永久不变的公开 API。`react.dev` 是滚动文档，版本敏感结论结合固定源码核对。
- 文中的“渲染”通常指调用组件并计算下一棵树；“提交”指把已完成的结果应用到宿主环境；“绘制”指浏览器把结果显示到屏幕。**组件重新执行不等于 DOM 改变，也不等于浏览器立即绘制。**

| 历史节点 | 应如何理解 |
|---|---|
| React 16 | 引入 Fiber；不等于当时所有更新都已支持今天的并发行为。 |
| React 16.8 | 引入 Hooks；Class Component 并未因此被删除。 |
| React 17 | React DOM 的主要事件委托位置从 `document` 改为根容器，移除 Web 合成事件池。 |
| React 18 | 新根 API 下扩大自动批处理，提供 Transition，并改进 Suspense、流式 SSR 与选择性 Hydration。[官方说明][release-18] |
| React 19 | 增加 Actions、`useActionState`、`useOptimistic`、`use`，支持函数组件接收 `ref` prop 等。[官方说明][release-19] |
| React 19.2 | 增加 `useEffectEvent` 等能力；不要把这些写成所有 React 19.0 项目都已有。[官方说明][release-192] |

---

## 1. 什么是 Virtual DOM？React 的 Diff 如何工作，`key` 为什么重要？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **Virtual DOM 是 UI 的内存描述，不是真实 DOM 的完整副本。** React Element 描述类型、props、children 等；协调过程据此决定 Fiber 的复用、创建和删除。
- 它的价值在于支持声明式编程：开发者描述“目标 UI”，React 集中协调更新，并在 commit 阶段应用变化。减少无效 DOM 写入、把计算与提交分离，有利于优化；但**不保证比精心编写的直接 DOM 操作更快，也不保证得到全局最少的 DOM 操作**。
- 通用树编辑距离算法代价很高，经典算法可达到 `O(n³)`。React 采用启发式规则：不同类型通常重建；对子节点进行同一父节点下的比较；用稳定 `key` 识别兄弟节点。常见协调路径因此近似线性，而不是搜索跨层级的最优匹配。
- **复用依赖父节点作用域、`key` 与类型。** 同一个 `key` 换了组件类型，仍可能重建；跨父节点移动，不能只靠相同 `key` 保留原有身份。`key` 只需在兄弟节点之间唯一，也不是普通 prop。
- `v19.2.0` 的列表协调先尝试顺序匹配，再把剩余旧节点按 `key` 或位置放进 Map。`placeChild` 用旧索引和 `lastPlacedIndex` 判断是否需要标记移动；这不是保证最少移动次数的最长递增子序列算法。
- **index key 把身份绑定到位置，而不是数据。** 列表 `[A, B]` 在头部插入 X 后，旧位置 0 的 Fiber 可能被复用给 X，原来属于 A 的输入框值、局部 state、焦点等随之错位。随机 key 则让每次渲染都像新挂载。
- 对顺序固定、不会增删重排的静态列表，index 风险较低；可变列表应采用稳定的数据 ID。主动改变 key 也可以用于明确重置状态。

**追问：** 列表从 `[A, B, C]` 变成 `[C, A, B]`，稳定 key 能保证每项状态保留吗？能保证只执行一次 DOM 移动吗？

**来源：** [协调算法说明（历史文档）][diff]、[状态与 key][identity]、[`ReactChildFiber.js` 固定源码][child-src]。

## 2. `useState` / `setState` 为什么不能立即读到新值？更新队列如何工作？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **一次渲染中的 state 是快照。** `setCount` 请求下一次更新，不会修改当前函数调用中的局部变量 `count`。因此“setState 是异步的”只是粗略说法，关键是快照、排队与调度，不能把它理解成返回 Promise 的异步函数。
- 在指定实现中，state Hook 保存 `memoizedState`、`baseState`、`baseQueue` 和更新队列。普通待处理更新通过环形链表组织；dispatch 将更新及其 lane 入队，并让根获得待处理工作。
- 渲染时按更新顺序计算结果：普通值表示替换，函数式更新接收队列计算到该步骤的状态。不同优先级下，被跳过的更新会保留；必要时连同后续更新重新基于基础状态计算，避免高优先级更新先提交后破坏逻辑顺序。
- 下面三个普通更新都读取相同快照；三个函数式更新则逐步累加：

```jsx
// 假设当前 count === 0，以下两组分别执行。
setCount(count + 1);
setCount(count + 1);
setCount(count + 1); // 下一次结果：1

setCount(c => c + 1);
setCount(c => c + 1);
setCount(c => c + 1); // 下一次结果：3
```

- `Object.is` 相等时 React 通常可以跳过更新；特定路径还能提前计算 eager state 并 bailout。但这不是“组件函数绝不可能被调用”的保证，也不能靠原地修改对象后设置同一引用来更新 UI。
- **Class `setState` 的对象结果会浅合并；`useState` 会替换该 state 值。** Class 可以使用提交后的回调；函数组件通常在事件逻辑或 Effect 中处理后续工作，而不是等待 `setState`。

**追问：** 低优先级的 `n => n + 1` 与高优先级的 `n => n * 10` 相继入队，高优先级先完成后，React 为什么不能简单丢弃已经处理过的队列项？

**来源：** [状态更新队列][state-queue]、[`ReactFiberHooks.js` 中的更新与 rebase 实现][hooks-src]。

## 3. Hooks 的状态存在哪里？为什么不能条件调用？闭包陷阱从何而来？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **普通有状态 Hooks 的状态保存在组件对应的 Fiber 上，不在函数局部变量或 Class 实例里。** `fiber.memoizedState` 指向 Hook 链表；Hook 节点通过 `next` 连接，不同 Hook 在 `memoizedState` 中保存不同内容。
- 初次渲染使用 mount dispatcher 创建节点；更新渲染使用 update dispatcher，沿当前 Hook 链表依次取出状态，并为正在构建的树复用或复制对应节点。React 靠调用顺序，而不是变量名，识别“这是哪个 Hook”。
- 如果一轮调用 `useState → useEffect → useState`，下一轮跳过中间 Hook，后面的调用就会读取错误槽位。因此普通 Hooks 不应放在条件、循环、嵌套回调或提前返回之后；自定义 Hook 展开后的顺序也必须稳定。
- **闭包捕获的是某次渲染中的绑定。** 定时器、订阅、Promise 回调不会自动换成下一轮渲染的 `count`；这不是 JavaScript 闭包失效，而是 React 的快照模型与长寿命回调相遇。

```jsx
useEffect(() => {
  const id = setInterval(() => {
    setCount(c => c + 1); // 不依赖建立定时器时的 count 快照
  }, 1000);
  return () => clearInterval(id);
}, []);
```

- 解法取决于需求：基于旧 state 推导新 state 时用函数式更新；需要随值变化重新同步时补全依赖；只需读取最新非响应式数据时谨慎使用 ref。不要用“空依赖数组”掩盖应当重新同步的逻辑。
- **【React 19】`use` 是重要例外。** `use(Promise)`、`use(Context)` 可以条件调用，但仍只能在组件或 Hook 中调用，不能放进 `try/catch`。因此不能把“所有名字像 Hook 的 API 都严格占据同一种链表槽位”当作完整事实。

**追问：** 为什么 `useCallback(fn, [])` 不能自动修复 fn 中的旧 state？为什么把值写进 ref 虽能读到新值，却不会让 UI 自动更新？

**来源：** [Hook 链表与 dispatcher 源码][hooks-src]、[`use` API][use]。

## 4. `useEffect` 与 `useLayoutEffect` 有什么区别？依赖数组和清理如何工作？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- 两者都用于**已提交组件与外部系统的同步**，不是 render 阶段执行的逻辑。被中断、丢弃且没有提交的渲染，不应该运行该次 Effect setup。
- Effect Hook 保存 setup、依赖和相关标记；组件的 effect 记录在指定实现中组织为环形链表。依赖变化时标记本次需要执行，而不是在 render 中直接执行 setup。
- 依赖逐项使用 **`Object.is`** 比较，不是深比较，也不是比较依赖数组对象本身。新对象、新函数引用可能触发重新执行；原地修改同一个对象的内部字段则不会被这种比较发现。
- 不传依赖：组件每次提交后重新同步；`[]`：通常在挂载时建立、卸载时清理；`[a, b]`：相关依赖变化时先用旧闭包清理，再用新闭包建立。`[]` 不是跨 StrictMode、卸载重挂载等场景的“全应用只执行一次”。
- `useLayoutEffect` 在 DOM 变更后、浏览器绘制前同步执行。适合测量与立即调整布局，但长时间执行会阻塞绘制。
- `useEffect` 是 passive effect，**通常不会阻塞绘制，但不保证总在绘制后运行**：交互引起的更新可能在绘制前运行；Layout Effect 中触发更新，也可能让剩余 Effects 提前刷新。不能简单等同于 `setTimeout`。
- cleanup 应撤销 setup 建立的资源：取消订阅、清除定时器、终止请求或忽略过期结果。Effect setup 不应直接声明为 `async`，因为 Promise 不是清理函数。两个 Effect 在 SSR 中都不会运行。
- **【React 19.2】`useEffectEvent`** 可让 Effect 内的非响应式回调读取最新 props/state；它不是省略真实依赖的通用逃生门。

**追问：** 为什么一个 Layout Effect 里的 `setState` 可能导致另一个组件的 passive effect 在绘制前运行？仅用 `useEffect` 能否保证用户一定先看到一帧 UI？

**来源：** [`useEffect`][effect]、[`useLayoutEffect`][layout]、[Effect 固定源码][hooks-src]、[React 19.2][release-192]。

## 5. 什么会触发 React 重渲染？为什么父组件更新时子组件通常也会执行？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- 常见入口是组件 state 更新、祖先重新渲染带来的新元素/props、所订阅 Context 的变化、根重新 render，以及通过 React 订阅机制接入的外部数据更新。单纯修改普通变量或 `ref.current` 不会调度渲染。
- **没有 memo/Compiler 等优化时，父组件重新执行，通常会重新创建子元素，React 继续协调并调用子组件。** 即使 props 的字段值看起来相同，也不代表框架默认做了完整的 props 相等性检查。
- 子组件并不必然全部执行：`memo` 的 props bailout、复用完全相同的 JSX 对象、没有相关待处理工作的子树等，都可能让 React 跳过部分工作。不要把“默认传播”说成绝无例外。
- `React.memo` 主要阻挡来自父组件的相同 props 更新；子组件自己的 state 或消费的 Context 变化仍可使其执行。
- React 重新执行组件是为了求出下一棵树；如果宿主节点的文本、属性和结构都没变，commit 可以没有对应 DOM 修改。并发渲染还可能执行一次最终未提交的计算。
- 性能分析应分清组件计算、协调、DOM 提交和浏览器布局绘制成本。render 中应保持纯净，否则“最终没有 DOM 更新”也无法撤回已经发送的请求或修改的全局数据。

**追问：** 父组件更新时，作为 `children` 传入且保持引用不变的 JSX 为什么可能被复用？这和子组件自己有待处理 state 更新有什么关系？

**来源：** [`memo` 的优化与边界][memo]、[状态身份][identity]、[render/commit 固定源码][workloop-src]。

## 6. `React.memo`、`useMemo`、`useCallback` 分别缓存什么？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

| API | 缓存/优化层面 | 默认比较方式 |
|---|---|---|
| `React.memo(Component)` | 尝试跳过组件本身的重新渲染 | 对各个 props 做 `Object.is` 比较，也可自定义 comparator |
| `useMemo(calculate, deps)` | 缓存某次计算的结果 | 逐项比较依赖，使用 `Object.is` |
| `useCallback(fn, deps)` | 缓存返回的函数引用 | 逐项比较依赖，使用 `Object.is` |

- `useMemo`、`useCallback` 在指定实现的 Hook 节点中保存结果/函数与依赖。命中缓存时复用前一结果；未命中时更新缓存。
- **`useCallback` 不阻止当前组件渲染，也不阻止传入的箭头函数表达式被求值。** 其作用是必要时返回旧函数引用；只有下游依赖引用稳定性，例如 memo 子组件或 Effect，才可能产生实际收益。
- `useMemo` 不会缓存组件里的所有计算。用于普通轻量计算时，依赖比较、缓存管理和保留对象的成本可能超过收益，应先测量。
- 每轮新建 `{}`、`[]` 或函数作为依赖，会破坏引用稳定性；但漏写依赖会让缓存返回语义过期的结果。自定义 memo comparator 也必须正确比较函数，否则可能保留携带旧 props 的闭包。
- **记忆化是性能优化，不是业务正确性的存储机制。** 例如首次挂载期间 suspend，React 可以丢弃 `useMemo` 缓存；需要持久身份或状态，应选 state/ref，而不是假设缓存永不失效。
- **【Compiler 1.0】** 已编译代码可以自动记忆化，但不代表所有代码都被编译，也不代表需要立即删除所有手动 memo。

**追问：** 为什么 `memo(Child)` 配合 `onClick={() => doSomething(id)}` 经常无法跳过渲染？如果 comparator 忽略 `onClick`，可能引入什么正确性问题？

**来源：** [`memo`][memo]、[`useMemo`][use-memo]、[`useCallback`][use-callback]、[Compiler 1.0][compiler]。

## 7. 受控组件与非受控组件的本质区别是什么？

**预估流行度：⭐⭐⭐⭐⭐**

### 标准答案要点

- **受控输入的权威值来自 React state/props；非受控输入的当前值主要由 DOM 自己维护。** 两者不是“有没有 ref”的区别。
- 受控输入的循环是：用户输入 → React `onChange` → 同步请求更新 state → render → commit 把最新 `value`/`checked` 同步到 DOM。把每次输入值存进 state，通常意味着持有该状态的组件每次输入都会重新渲染。
- 浏览器先产生输入行为，React 随后确保 DOM 符合受控值；若不及时更新 state，输入可能被恢复到旧值。这也解释了为什么用于控制输入值的更新不能直接降级为 Transition。
- 非受控输入使用 `defaultValue`/`defaultChecked` 提供初始值，后续由浏览器更新 DOM 属性。没有每次输入的 state 更新时，不会仅因输入动作触发 React 渲染；但事件处理器或祖先仍可能额外调度更新。
- 提交时可以通过 ref 或 `FormData` 读取非受控值。`defaultValue` 不是持续控制值的替代品；改变默认值不能当作可靠的当前值更新方案。
- 受控适合即时校验、联动与统一状态管理；非受控降低输入与 React 渲染的耦合。受控并不意味着整页都要重算，可通过下移输入 state、隔离子树等缩小影响范围。
- 不要在生命周期中随意切换受控/非受控，例如 `value` 从 `undefined` 变成字符串。文件输入具有浏览器安全限制，不能像普通文本框一样任意控制已选择文件。

```jsx
function Example() {
  const [text, setText] = useState('');
  const inputRef = useRef(null);
  return (
    <>
      <input value={text} onChange={e => setText(e.target.value)} />
      <input defaultValue="初始值" ref={inputRef} />
    </>
  );
}
```

**追问：** 为什么把受控输入的 `setText` 放进 `startTransition` 不是正确的性能优化？该把哪部分更新降级？

**来源：** [React DOM `<input>`][input]、[`useTransition` 的输入限制][transition]。

## 8. Context 如何传播更新？为什么只读一个字段也可能重渲染？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- Context 让后代读取最近的对应 Provider 的值，减少逐层传递 props。普通 props 更显式，Context 更适合跨层共享；两者仍然遵循 React 的单向数据流。
- 在指定实现中，读取 Context 会在消费组件的 Fiber 上记录 context dependency。Provider 值变化时，React 识别相关消费者，标记它们及祖先路径上的待处理 lanes。
- Provider 的新旧 value 用 **`Object.is`** 判断。`value={{ theme, user }}` 每轮创建新对象，即使字段相同，也可能触发这条 Context 的消费者更新。
- **普通 `useContext` 订阅的是整个 Context 值，不会追踪“只读取了 theme 字段”。** 因而 user 变化并造成 value 引用变化时，只使用 theme 的消费者也需要更新；`memo` 不能屏蔽组件自身订阅的 Context 变化。
- 这不是“页面所有组件都必然重渲染”：直接受影响的是消费该 Context、处于相应 Provider 作用域中的组件；普通父子传播可能另外影响其他子树。
- 优化方式包括稳定 Provider value、拆分不同变化频率的 Context、分开 state 与 dispatch，以及用读取 Context 的薄组件把必要字段传给 memo 子组件。稳定引用只能减少无意义变化，不能取消真实变化。
- **【React 19】** 可写 `<SomeContext value={value}>`；旧版本通常使用 `<SomeContext.Provider>`。这项语法变化不代表 Context 自动获得字段级订阅。

**追问：** 为什么给 Provider 的 value 加 `useMemo`，仍无法阻止 user 变化时只读 theme 的消费者更新？拆分 Context 解决的是哪一层问题？

**来源：** [`useContext`][context]、[`ReactFiberNewContext.js` 固定源码][context-src]、[React 19][release-19]。

## 9. StrictMode 为什么会让组件或 Effect 看起来执行两次？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **这是开发环境中的诊断机制，不是生产环境固定付出的双倍渲染成本。** React 故意重放部分本应纯净或可撤销的工作，暴露隐蔽 bug。
- 组件函数、部分 state initializer/updater、memo 计算等可能被额外调用，用来发现 render 中的数组修改、全局写入等不纯逻辑。它不是把用户点击处理器自动执行两遍。
- Effect 会经历额外的 **setup → cleanup → setup** 检查，验证建立连接、订阅和定时器后能否正确撤销。缺少 cleanup 的逻辑会暴露重复连接、重复监听等问题。
- **【React 19】** ref 回调的额外建立/清理也用于发现资源泄漏。调试时应区分重复 render、重复 Effect setup 与真实卸载重挂载，不要只统计日志次数。
- **【19.2 口径】** 如果 StrictMode 只包住局部子树、没有在根启用，不会在初次挂载时额外重放那部分 Effects，因为“子 Effects 重放而父 Effects 不重放”并不对应可发生的生产行为。
- 不应使用“执行过一次”的 ref 标记跳过 setup 来掩盖错误；那可能破坏后续真实重挂载。正确方向是纯 render、对称清理，以及对外部操作设计合理的幂等性。

**追问：** `useEffect(() => connect(), [])` 在开发环境建立两个连接，是应该关闭 StrictMode，还是修复资源生命周期？如果 connect 返回的不是 cleanup 函数会怎样？

**来源：** [`StrictMode`][strict]、[React 19 的 StrictMode 改进][release-19]。

## 10. React 18 的自动批处理改变了什么？批处理有什么边界？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **批处理把一组状态更新合并到较少的渲染/提交中，并不把它们变成同一个更新，也不消除队列顺序。** 函数式更新仍依次计算。
- **【React 17 及以前的常见 React DOM 行为】** React 管理的事件处理函数处于框架的批处理边界中，多次更新会被合并；普通 Promise、`setTimeout` 和原生监听器回调通常不在这个边界，默认不会享有同样的批处理。另有手动批处理等例外。
- **【React 18】** 使用 `createRoot` 等新根 API 后，批处理范围扩展到 Promise、定时器、原生事件回调等来源。React 18 的旧 `ReactDOM.render` 入口保留兼容行为，不能只看依赖版本就断言新行为已启用。
- 实现上，更新先入队、标记 lanes，根调度负责安排与刷新工作。自动批处理是根调度和刷新边界的协调，不是简单给所有 setter 包一层固定毫秒数的 debounce。
- **“所有来源支持自动批处理”不等于“任意时间的所有更新都合成一次”。** 不同用户事件保持安全边界；跨 `await`、不同任务或不同优先级的更新，不能承诺只渲染一次。
- `flushSync` 可强制同步刷新相关工作，适合必须立即读取更新后的 DOM 等少数集成场景；它可能顺带刷新待处理工作/Effects，并增加性能成本，不是常规优化手段。

```jsx
// React 18+ 新根下，这个定时器回调中的两个更新可被自动批处理。
setTimeout(() => {
  setCount(c => c + 1);
  setEnabled(e => !e);
}, 0);
```

**追问：** `setA(1); await request(); setB(2);` 能否承诺只有一次渲染？为什么不同点击事件不能无条件合并？

**来源：** [React 18 官方说明][release-18]、[React 工作组的自动批处理说明][batching]。

## 11. `useRef` 为什么能跨渲染保存值，却不会触发更新？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- `useRef` 初次调用创建 `{ current: initialValue }`，将对象保存在对应 Hook 节点中；后续渲染返回同一个对象，而不是每次创建新的持久容器。
- **修改 `ref.current` 是普通对象写入，没有执行 state dispatch、更新入队或 lane 标记，所以不会自动调度渲染。** 它适合保存不直接决定 UI 的可变数据：DOM 节点、计时器 ID、外部实例、最新回调等。
- DOM ref 在 commit 中建立和清理，不在 render 中立刻指向新 DOM。需要读取布局时应选择适当的提交后时机。
- 不应把决定界面的值只放在 ref 中；否则 UI 可能直到其他更新发生才变化。通常也不要在 render 中随意读写 ref，因为并发渲染可能被放弃，且这会破坏纯计算模型。
- ref 与 memo 不同：ref 是可变容器，不会因为依赖变化自动重新计算；memo 是可丢弃的计算缓存。ref 与普通局部变量不同：普通变量每次调用重新建立，ref 对象关联于组件身份。
- **【React 19】** 函数组件可以直接接收 `ref` prop；此前通常需要 `forwardRef`。ref 回调还能返回 cleanup；不要使用意外返回赋值结果的简写回调。

**追问：** 用 ref 保存最新值解决了闭包读取问题后，为什么仍可能存在“读取到了从未提交的值”的风险？

**来源：** [`useRef`][ref]、[ref Hook 实现][hooks-src]、[React 19 ref 变化][release-19]。

## 12. Fiber 怎样实现可中断渲染、双缓冲和时间切片？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- 传统同步递归协调把进度留在 JavaScript 调用栈里，一旦递归开始，就难以在任意节点暂停并稍后恢复。Fiber 将组件/宿主节点对应的工作表示为显式的内存节点，使遍历进度可以脱离递归栈保存。
- **Fiber 是带链接的树，不是一条扁平链表。** `child` 指向第一个子节点，`sibling` 指向下一个兄弟，`return` 指向父节点；节点还保存类型、props、state、flags 和 lanes 等工作信息。

```text
父 Fiber
  └─ child → A ─ sibling → B
              ↑ return      ↑ return
              └────── 父 Fiber ──────┘

current Fiber ←── alternate ──→ workInProgress Fiber
```

- 工作循环通过 `performUnitOfWork`、begin/complete 等步骤推进，在单元之间检查是否让出。暂停时保留正在处理的 Fiber；恢复时继续，或因更紧急的更新重新构建相关工作。
- **双缓冲**中，current 表示已提交树，workInProgress 用于准备下一版本，通过 `alternate` 关联。render 阶段不应提前把未完成的宿主变化显示给用户；完成后 commit 应用变更，再更新根的 current 指针。
- “切换树”不是把两棵真实 DOM 树瞬间交换，也不是线程级事务。普通 DOM 更新的 commit 阶段通常同步、不可时间切片；避免展示未完成 UI 的关键是延迟宿主修改、集中提交以及浏览器的绘制时机。
- **时间切片是协作式让出，不是后台线程，也不是只在浏览器完全空闲时才运行。** Scheduler 使用宿主任务机制，如浏览器中的 `MessageChannel`，结合时间预算让主线程有机会处理输入和绘制；不能写成现代 React 默认依赖 `requestIdleCallback`。
- React 无法在组件函数内部任意打断 JavaScript。一个组件单次执行巨大同步循环，仍会阻塞；切片预算和分支也是实现策略，不能承诺固定“每 5ms 必然中断”。
- **【版本】** Fiber 始于 React 16；React 18 的并发能力建立在其上，但同步更新仍可能走同步工作循环。

**追问：** 为什么给一段很重的同步计算套 `startTransition`，仍可能卡住输入？Fiber 的让出点在哪里？

**来源：** [`ReactFiber.js`][fiber-src]、[`ReactFiberWorkLoop.js`][workloop-src]、[`Scheduler.js`][scheduler-src]。

## 13. React 合成事件如何实现？和原生 DOM 事件有什么区别？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- 合成事件提供统一的 React 事件接口，并把事件派发接入 React 的批处理、优先级与组件树语义。它不是“完全替代浏览器原生事件”；底层仍由原生事件触发。
- **多数事件通过委托实现。** 根容器注册原生监听器；事件到达后，React 定位相关 Fiber，收集对应的捕获/冒泡处理器，构建合成事件并派发。监听器不是简单地给每个 JSX 节点各装一份。
- **【React 17+】** React DOM 的主要委托位置从 `document` 改到根容器，Portal 容器也有相应处理。存在例外：某些非冒泡事件需要直接监听；`selectionchange` 等仍有特殊的 document 监听路径。
- `target` 是事件来源；`currentTarget` 是当前正在执行其处理器的节点。`nativeEvent` 可访问底层事件。不要假设合成事件和原生事件在所有类型、传播行为上都一一对应，例如 React 的 `onChange` 做了输入语义规范化。
- `preventDefault` 阻止默认行为；`stopPropagation` 阻止后续传播；返回 `false` 不自动等价于二者。混用原生监听器时，调用顺序还取决于捕获/冒泡阶段、监听位置与注册顺序，已经执行的监听器不会被“撤销”。
- Portal 的 React 事件可沿逻辑上的 React 祖先传播，而不仅看 DOM 父子关系。这说明派发语义不仅是对 DOM 冒泡的简单包装。
- **【React 17+ Web】** 不再使用旧事件池；不能把“异步读取事件前必须 `persist()`”当作当前 React DOM 的常规要求。也不要把 Web 结论无条件推广到其他 renderer。

**追问：** 为什么 Portal 渲染在另一个 DOM 容器里，点击仍能触发 React 父组件的处理器？混用 document 原生监听器时如何判断执行顺序？

**来源：** [React 17 事件变化][release-17]、[`DOMPluginEventSystem.js`][events-src]。

## 14. Class Component 与 Function Component + Hooks 的机制差异是什么？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- Class 有持久实例，通过 `this` 访问当前实例字段、props/state；函数组件每次 render 都是一次新调用，闭包捕获该次快照，持久状态由 Fiber 的 Hooks 保存。**不是“Class 有状态、Function 无状态”。**
- 两者都参与 Fiber 协调，都可能受到现代调度影响。Class 并不天然同步，函数组件也不天然启用所有并发特性。
- Class 的对象式 `setState` 浅合并，函数组件的 `useState` 替换对应值；自定义 Hook 更便于组合和复用状态逻辑，而不是通过继承复用组件生命周期。
- 常见 Class 顺序是：mount 时 `constructor → getDerivedStateFromProps（如定义）→ render → componentDidMount`；update 时可能经过 `getDerivedStateFromProps`、`shouldComponentUpdate`、`render`、`getSnapshotBeforeUpdate`、`componentDidUpdate`；卸载时执行 `componentWillUnmount`。条件跳过、错误及 StrictMode 等会影响简单流程图。
- `getSnapshotBeforeUpdate` 在 DOM 修改前读取快照，再交给 `componentDidUpdate`；render 阶段生命周期不能假定一定提交。旧 `componentWill*` 系列已被标记为不安全，不应在可重试的渲染阶段启动不可撤销副作用。
- **Effect 不是生命周期方法的一对一翻译。** 它按依赖变化建立/清理一项同步任务，把 setup 与 cleanup 放在一起。`useEffect` 通常适合同步外部系统；必须在绘制前做的工作更接近 `useLayoutEffect`。
- React 本身的错误边界仍常用 Class 的 `getDerivedStateFromError` 与 `componentDidCatch` 实现；普通函数组件中的 `try/catch` 不能包住 React 稍后执行的后代渲染。
- **【版本】** Hooks 自 16.8 引入；Class 仍受支持，官方通常推荐新代码使用函数组件。

**追问：** 把 `componentDidMount` 和 `componentDidUpdate` 的所有逻辑统一塞进一个无依赖数组的 Effect，为什么不一定是正确迁移？

**来源：** [Class Component 与生命周期][component]、[`useEffect`][effect]。

## 15. `startTransition` 与 `useDeferredValue` 如何让界面保持响应？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- **Transition 把更新标记为非紧急，并不是让回调本身异步执行。** `startTransition` 立即调用回调，回调内相应 state 更新进入 transition lanes；后续相关 render 可以被更紧急的输入打断或重做。
- `useTransition` 还提供 `isPending`；独立 `startTransition` 适合不需要读取 pending 状态的地方。二者不返回可供业务取消的任务对象，也不会取消网络请求。
- `useDeferredValue(value)` 不要求控制值的 setter。它先让当前更新使用旧的 deferred 值，再安排后台渲染追上新值；新输入可以打断旧后台结果。它不是固定延迟的 debounce，也不天然减少请求次数。
- 紧急输入值与昂贵派生视图应分开：

```jsx
function handleChange(e) {
  const next = e.target.value;
  setInput(next); // 用于控制输入的值：紧急更新
  startTransition(() => {
    setFilter(next); // 由 filter 驱动的较重视图：非紧急更新
  });
}
```

- 把昂贵计算直接写在 `startTransition` 回调里，仍会立即阻塞。要降级的是引发后续渲染的更新；单个组件内部的长计算也不能被 React 随意抢占。
- lanes 用于选择工作优先级，更新队列的保留与 rebase 让不同优先级先后提交仍能保持合理的状态计算。并发是可交错、可放弃的渲染，不是多线程同时修改 DOM。
- **【React 18】** 引入这些 API；**【React 19.2】** 支持异步 Actions，但 `await` 后的 state 更新仍需要额外的 `startTransition` 才能明确标为 Transition；定时器中的更新同样不能仅靠外层包裹继承标记。
- 原始异步 Transition 不自动保证网络结果顺序，应处理取消、过期结果或采用合适的 Action 队列机制。不能把“低优先级”当成并发正确性的万能解法。

**追问：** 为什么 `useDeferredValue` 通常还需要配合 memo/合适的组件边界，才能避免紧急渲染阶段重复执行昂贵子树？

**来源：** [`useTransition`][transition]、[`useDeferredValue`][deferred]、[更新队列源码][hooks-src]。

## 16. Suspense 怎样暂停与恢复渲染？它和 `lazy`、错误边界有什么关系？

**预估流行度：⭐⭐⭐⭐**

### 标准答案要点

- Suspense 是**渲染期间“所需资源暂不可用”的边界机制**，不是任意异步任务的 loading 管理器。常见来源是 `lazy` 加载组件、读取受支持的 Suspense 数据资源，以及 React 19 的 `use(Promise)`。
- 底层机制上，React 识别渲染中传播的挂起信号，并关联未就绪 thenable；最近的 Suspense 边界可以显示 fallback。资源就绪后触发 ping/retry，重新尝试渲染，而不是从原 JavaScript 调用栈的中间继续。
- 在指定实现中，`use` 等路径可能先抛出内部挂起信号，由 React 取回关联 thenable；因此“用户组件总是直接 throw 一个 Promise”不是覆盖所有实现路径的准确说法。
- 初次挂载前就 suspend 的渲染，其未提交状态不能当作已挂载状态保留；React 可能从头重试。已显示内容再次 suspend 时，普通更新可能显示 fallback；Transition/deferred 更新可在合适条件下保留已显示内容，等待新结果。
- 如果 React 隐藏已显示的内容，会清理其中的 Layout Effects，并在重新显示时建立，避免对隐藏内容做错误布局测量。
- **Effect 或事件处理器里的普通 fetch 不会自动触发 Suspense。** 需要在 render 期间接入资源读取机制；也不要把手写不稳定的 Promise 抛出协议当作长期公开的数据源 API。
- `lazy` 负责加载组件模块；Suspense 处理未就绪；Promise 拒绝或渲染错误交给错误边界。错误边界通常不捕获事件处理器里的异常、普通异步回调异常或自身错误。
- **【React 18】** 改进与并发、流式 SSR、选择性 Hydration 的整合；**【React 19】** 加入 `use` 与相关挂起路径改进，不能沿用早期版本的所有限制。

**追问：** 为什么在组件 render 中每次创建新 Promise，可能造成重复挂起？为什么 Effect 中 fetch 再 setState 不会自动让外层 Suspense 显示 fallback？

**来源：** [`Suspense`][suspense]、[`use`][use]、[工作循环中的挂起处理][workloop-src]。

## 17. CSR、SSR 与 Hydration 的区别是什么？为什么 SSR 不等于“不需要客户端 React”？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **CSR**：浏览器下载并执行 JavaScript，React 计算 UI 并创建 DOM。**SSR**：服务端先生成 HTML，浏览器可以先展示内容；交互通常还需要客户端代码。
- **Hydration** 让客户端 React 与已有服务端 DOM 对应起来，建立 Fiber、事件处理和后续更新能力，而不是无条件把全部 DOM 删除重建。`hydrateRoot` 与用于新建界面的 `createRoot` 不能随意互换。
- 服务端输出与客户端第一次渲染应匹配。随机数、当前时间、不一致的 locale、浏览器专属分支或不同数据快照可能造成 mismatch；React 可能报告错误并对相关内容改用客户端渲染，不能依赖它自动正确修补所有差异。
- SSR 主要改善初始内容交付，不自动消除下载、解析、执行 JavaScript 与 Hydration 成本，也不保证交互更快；需要分别考察首屏内容和可交互时间。
- 服务端不会执行 Effects，但 render 本身可能在服务端运行；不能在组件渲染时无保护地访问 `window`、DOM 等浏览器 API。
- **【React 18+】** `renderToPipeableStream` 等支持结合 Suspense 流式输出 shell 和后续内容；选择性 Hydration 能围绕边界、资源及交互优先处理，而不是必然等待整页一次性完成。
- **SSR 与 RSC 是不同维度。** SSR 输出 HTML；RSC 描述哪些组件在服务端执行并生成可供客户端组合的结果。Client Component 也可以参与 SSR，不能把“服务端执行过”直接等同于 Server Component。

**追问：** 首屏 HTML 已经出现但按钮暂时不可点击，可能卡在哪些阶段？为什么 RSC 并不能自动消除所有 Hydration 工作？

**来源：** [`hydrateRoot`][hydrate]、[流式 SSR][ssr]、[Server Components][rsc]。

## 18. Server Component 与 Client Component 的边界是什么？为什么不能直接 import 服务端能力？

**预估流行度：⭐⭐⭐**

### 标准答案要点

| 维度 | Server Component | Client Component |
|---|---|---|
| 组件代码执行 | 构建期或服务端请求处理等服务器环境 | 浏览器中执行，也可能参与初始 SSR |
| 交付形式 | 组件渲染结果进入 RSC 序列化载荷，不把该组件实现发送给浏览器 | 客户端模块/引用及运行所需代码，必要时还有 SSR HTML |
| state / Effect / 事件交互 | 不能使用客户端交互型 state、Effect、DOM 事件处理能力 | 可以使用 state、Effect、事件处理器等 |
| 主要作用 | 在服务端读取数据、减少需要发送的组件代码 | 承担交互、浏览器能力与客户端更新 |

- **Server Component 不一定只渲染一次。** 它可以在构建期运行，也可以随请求或重新获取服务端结果再次运行。输出也不只是普通 JSON 或最终 HTML，而是可包含元素结构、可序列化值、客户端模块引用等的 RSC 载荷。
- **`'use client'` 定义的是模块依赖图边界，不是 JSX 渲染树边界。** 一个 client 模块及其传递依赖进入客户端代码子树；没有写该指令的共享纯组件，被 client 模块 import 后也可能作为 Client Component 使用。
- 因此“Client Component 绝不能 import 任何叫 ServerComponent 的文件”过于粗糙。真正的问题是：**client import 不能让该依赖继续以服务端专属身份执行，也不能把数据库、密钥等仅服务端能力带到浏览器。** 兼容的构建/宿主系统应检查这类边界。
- 可以由 Server Component import 并渲染服务端内容，再把结果通过 `children` 等 prop 传给 Client Component；客户端组件只组合结果，不 import 该服务端实现：

```jsx
// ServerPage.jsx：服务端模块
import ClientPanel from './ClientPanel.jsx';
import ServerSummary from './ServerSummary.jsx';

export default function ServerPage() {
  return <ClientPanel><ServerSummary /></ClientPanel>;
}
```

```jsx
// ClientPanel.jsx：单独的客户端模块
'use client';
export default function ClientPanel({ children }) {
  return <section>{children}</section>;
}
```

- 跨边界传递的值必须满足 React 支持的序列化规则；普通函数闭包不能随意传递，受支持的 Server Function 引用则是另一个专门机制。不能把 RSC 序列化简单等同于 `JSON.stringify`。
- **【React 19】** RSC 的组件能力稳定，但用于实现 RSC bundler/framework 的底层集成接口不都遵守普通 minor 版本稳定性承诺。RSC 需要兼容的宿主/构建支持，单独安装 React 并写指令不会自动获得完整部署链路。

**追问：** ClientPanel 的本地 state 更新时，作为 children 传入的 ServerSummary 为什么不会因此直接在浏览器执行其服务端代码？

**来源：** [Server Components][rsc]、[`'use client'` 与模块边界][use-client]、[React 19 的 RSC 稳定性说明][release-19]。

## 19. React 19 的 Actions 与 `use` 解决什么问题？底层边界在哪里？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **Actions 将异步操作与 Transition、pending 状态及相关 UI 更新关联起来。** 它们不是所有 async 函数的自动包装，更不等于服务端事务。客户端 Action 与需宿主支持的 Server Function 也不是同一个概念。
- `useActionState(action, initialState)` 返回状态、dispatch 与 pending 信息。action 接收前一个 Action 状态和 payload，返回下一状态；在固定实现中，相应 action queue 将同一 Hook 的已派发 Actions 串行处理，并把前一结果传给后一项。它不保证跨组件、跨队列或所有网络请求的全局顺序。
- `<form action={fn}>` 可以把提交的 `FormData` 交给 Action，结合相关 Hooks 管理 pending、返回结果和表单流程。用普通事件方式 dispatch 时，应确保处于合适的 Action/Transition 上下文。
- `useOptimistic(base, reducer)` 在操作进行时提供临时的乐观视图。固定实现的更新含有恢复相关的 lane，并围绕基础值重新计算；操作结束后以新的权威基础值为准。它不自动持久化服务器数据，也不自动解决重复提交和冲突。
- **`use(Promise)` 在 render 中读取资源。** 未完成时挂起到 Suspense，成功后返回值，拒绝时进入错误边界；`use(Context)` 则读取上下文，不能把两种资源都解释成异步请求。
- Promise 应有稳定身份，不能在客户端 render 中无条件重新 fetch 并创建新 Promise。可从 Server Component 传入受支持的 Promise，或使用正确缓存的资源机制；Suspense 负责等待，不负责替应用设计所有缓存与失效策略。
- `use` 可以放在条件或循环中，但必须在组件/Hook 内，不能用 `try/catch` 捕获其挂起。需要显示错误时使用错误边界，或在资源层明确处理 Promise 拒绝。
- **【19.2 边界】** 异步 Action 的 `await` 后 state 更新仍需注意 Transition 标记；仅使用原始 `startTransition(async () => ...)` 不自动解决结果乱序、请求取消、服务器幂等性等问题。

**追问：** 同一 `useActionState` 队列的顺序保证，与两个独立 `startTransition` 发出的请求顺序有什么区别？乐观结果何时应被权威状态替换？

**来源：** [React 19 Actions][release-19]、[`useActionState`][action-state]、[`useOptimistic`][optimistic]、[`use`][use]、[固定 Hook/Action 队列源码][hooks-src]。

## 20. React Compiler 如何自动记忆化？为什么不能认为“React 19 不再需要优化”？

**预估流行度：⭐⭐⭐**

### 标准答案要点

- **React Compiler 是构建期优化，不是运行时给所有函数加一层全局缓存。** 它分析组件和 Hooks 中的数据流、依赖与可安全复用的计算，生成带缓存槽、依赖判断和结果复用的代码。
- 可以把它理解为自动生成类似 memo 的保护：输入未变化时复用计算结果、函数或 JSX，减少无意义子树工作。真实生成代码更细粒度，不能把它简单等同于“自动给每个组件包 `React.memo`”。
- 编译器优化依赖 render 纯净、正确使用 Hooks、避免不可分析的可变数据等规则；不符合条件的区域可能跳过优化或需要修复。它不会改变 React 的状态快照和更新语义。
- memo 不阻止真实 state/Context 变化，Compiler 也不能消除必要更新；它不自动解决网络瀑布、无限 Effect、错误 key、巨大 DOM、首轮重计算或长时间同步代码。
- 手动 `useMemo`/`useCallback` 仍可用于精确控制。已有代码不要无验证地批量删除 memo，因为依赖引用、Effect 频率与编译结果可能受到影响；业务正确性也不应依赖某次缓存策略永远存在。
- **【Compiler 1.0】** 已稳定，但需要接入构建链；支持 React 17+，旧 React 目标需要相应配置和 `react-compiler-runtime`。它不是 React 19 独占特性，也不是所有 React 19 应用默认启用。
- 优化评估仍需要代表性场景和 Profiler 等测量：区分减少了组件计算还是改善了真正的交互瓶颈，不能只看 render 日志次数。

**追问：** 编译器已经缓存了函数引用，为什么错误的 Effect 依赖、原地修改 Context 对象或一个巨大的同步循环仍会出问题？

**来源：** [React Compiler 1.0 官方说明][compiler]、[缓存相关的 React API][use-memo]。

---

## 面试作答建议

1. 先讲公开行为，再讲 Fiber/队列/调度等实现，不把源码细节当永久 API。
2. 说清 **身份、快照、引用、优先级和提交时机**，多数 React 基础题都能回到这些核心概念。
3. 区分“可能优化”与“语义保证”：最少 DOM 操作、固定切片时长、Effect 必在绘制后、memo 永不失效都不是可靠的无条件结论。
4. 跨版本题主动指出具体入口和环境：旧 root / 新 root、开发 / 生产、客户端 / SSR / RSC、是否启用 Compiler。

## 核对与示例说明

本文依据官方文档与固定源码进行机制核对。20 道题的编号、星级排序、答案/追问/来源及引用检查通过；7 段 JSX 示例通过 Bun 语法转换检查，36 个来源链接 HTTP 可达。后两项分别只是语法检查与可达性检查，不代替 React 行为验证或来源内容核对。

代码为局部语义示例，省略的 React imports、外部状态和组件由上下文说明；RSC 示例中的两个模块应分文件保存。**没有在真实 React 应用中执行这些示例，也没有执行浏览器时序、SSR/RSC 集成或 React Compiler 构建实验。**

## 官方资料与固定源码

[release-192]: https://react.dev/blog/2025/10/01/react-19-2
[release-18]: https://react.dev/blog/2022/03/29/react-v18
[release-19]: https://react.dev/blog/2024/12/05/react-19
[release-17]: https://legacy.reactjs.org/blog/2020/08/10/react-v17-rc.html
[compiler]: https://react.dev/blog/2025/10/07/react-compiler-1
[diff]: https://legacy.reactjs.org/docs/reconciliation.html
[identity]: https://react.dev/learn/preserving-and-resetting-state
[state-queue]: https://react.dev/learn/queueing-a-series-of-state-updates
[hooks-src]: https://github.com/facebook/react/blob/v19.2.0/packages/react-reconciler/src/ReactFiberHooks.js
[child-src]: https://github.com/facebook/react/blob/v19.2.0/packages/react-reconciler/src/ReactChildFiber.js
[fiber-src]: https://github.com/facebook/react/blob/v19.2.0/packages/react-reconciler/src/ReactFiber.js
[workloop-src]: https://github.com/facebook/react/blob/v19.2.0/packages/react-reconciler/src/ReactFiberWorkLoop.js
[scheduler-src]: https://github.com/facebook/react/blob/v19.2.0/packages/scheduler/src/forks/Scheduler.js
[context-src]: https://github.com/facebook/react/blob/v19.2.0/packages/react-reconciler/src/ReactFiberNewContext.js
[events-src]: https://github.com/facebook/react/blob/v19.2.0/packages/react-dom-bindings/src/events/DOMPluginEventSystem.js
[memo]: https://react.dev/reference/react/memo
[use-memo]: https://react.dev/reference/react/useMemo
[use-callback]: https://react.dev/reference/react/useCallback
[ref]: https://react.dev/reference/react/useRef
[input]: https://react.dev/reference/react-dom/components/input
[context]: https://react.dev/reference/react/useContext
[strict]: https://react.dev/reference/react/StrictMode
[effect]: https://react.dev/reference/react/useEffect
[layout]: https://react.dev/reference/react/useLayoutEffect
[batching]: https://github.com/reactwg/react-18/discussions/21
[component]: https://react.dev/reference/react/Component
[transition]: https://react.dev/reference/react/useTransition
[deferred]: https://react.dev/reference/react/useDeferredValue
[suspense]: https://react.dev/reference/react/Suspense
[hydrate]: https://react.dev/reference/react-dom/client/hydrateRoot
[ssr]: https://react.dev/reference/react-dom/server/renderToPipeableStream
[rsc]: https://react.dev/reference/rsc/server-components
[use-client]: https://react.dev/reference/rsc/use-client
[use]: https://react.dev/reference/react/use
[action-state]: https://react.dev/reference/react/useActionState
[optimistic]: https://react.dev/reference/react/useOptimistic
