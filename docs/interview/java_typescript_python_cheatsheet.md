# LeetCode 常用语法对照表：Java / TypeScript / Python

> 目标：覆盖大多数 LeetCode 常见题型所需的语言表达。以 Java 为主线，对照 TypeScript 和 Python。
>
> 说明：这是算法刷题速查表，不是完整语言手册。不同语言的类型系统、标准库和边界行为并不完全等价；遇到负数、溢出、空值和可变对象时要特别留意。

## 目录

1. 基本类型、变量与常量
2. 数组、列表与字符串
3. 条件、循环与函数
4. 哈希表、集合与计数
5. 栈、队列与双端队列
6. 排序、二分查找与堆
7. 数学、整数与位运算
8. 常用数组技巧
9. 字符串处理
10. 链表、二叉树与图
11. 递归、回溯与 DFS/BFS
12. 常用标准库与算法模板
13. 语言陷阱与边界差异

---

## 1. 基本类型、变量与常量

| 场景 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 整数 | `int x = 3;` | `let x: number = 3;` | `x = 3` |
| 长整数 | `long x = 3L;` | `number`（安全整数范围内）或 `bigint` | `int`（任意精度） |
| 小数 | `double x = 1.5;` | `let x = 1.5;`（`number`） | `x = 1.5` |
| 布尔值 | `boolean ok = true;` | `let ok: boolean = true;` | `ok = True` |
| 字符 | `char c = 'a';` | 通常用 `string` 表示 | 通常用长度为 1 的 `str` |
| 字符串 | `String s = "abc";` | `let s: string = "abc";` | `s = "abc"` |
| 常量/不可重新赋值 | `final int x = 3;` | `const x = 3;` | `x = 3`（无内建常量声明） |
| 空值 | 引用类型可为 `null` | `null` / `undefined` | `None` |
| 类型转换为整数 | `(int) x` | `Math.trunc(x)` 或 `Math.floor(x)`，按语义选择 | `int(x)`（向 0 截断） |
| 字符串转整数 | `Integer.parseInt(s)` | `Number(s)` / `parseInt(s, 10)` | `int(s)` |
| 整数转字符串 | `String.valueOf(x)` | `String(x)` | `str(x)` |
| 获取类型/调试 | `System.out.println(x)` | `console.log(x)` | `print(x)` |

**注意：**

- Java 的 `int` 是 32 位有符号整数，`long` 是 64 位；整数运算可能溢出。
- TypeScript 的 `number` 是 IEEE 754 双精度浮点数；整数精确范围通常为 `-(2^53 - 1)` 到 `2^53 - 1`。
- Python 的 `int` 是任意精度整数。
- TypeScript 的 `const` 不能重新绑定变量，但数组和对象内部仍可修改。
- Python 没有语法层面的常量声明，通常用全大写变量名表达约定。

## 2. 数组、列表与字符串

### 2.1 创建与初始化

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 长度为 `n` 的整数数组，初始为 0 | `int[] a = new int[n];` | `const a = Array(n).fill(0);` | `a = [0] * n` |
| 初始化指定值 | `Arrays.fill(a, 7);` | `a.fill(7);` | `a = [7] * n` |
| 字面量 | `int[] a = {1, 2, 3};` | `const a = [1, 2, 3];` | `a = [1, 2, 3]` |
| 二维数组（`m × n`） | `int[][] a = new int[m][n];` | `Array.from({length: m}, () => Array(n).fill(0))` | `a = [[0] * n for _ in range(m)]` |
| 数组/列表长度 | `a.length` | `a.length` | `len(a)` |
| 访问第 `i` 项 | `a[i]` | `a[i]` | `a[i]` |
| 修改第 `i` 项 | `a[i] = x;` | `a[i] = x;` | `a[i] = x` |
| 最后一项 | `a[a.length - 1]` | `a[a.length - 1]` | `a[-1]` |
| 子数组/切片 | `Arrays.copyOfRange(a, l, r)`（右端不含） | `a.slice(l, r)`（右端不含） | `a[l:r]`（右端不含） |
| 复制数组 | `a.clone()` / `Arrays.copyOf(a, a.length)` | `[...a]` / `a.slice()` | `a.copy()` / `a[:]` |
| 排序 | `Arrays.sort(a)` | `a.sort((x, y) => x - y)`（数字升序） | `a.sort()` |
| 反转 | `reverse` 需手动或转列表 | `a.reverse()`（原地） | `a.reverse()`（原地） |
| 转为字符串 | `Arrays.toString(a)` | `a.join(",")` | `str(a)` |

**重要：二维数组不要共享同一个内层数组。**

```java
int[][] grid = new int[m][n];
```

```typescript
const grid = Array.from({ length: m }, () => Array(n).fill(0));
```

```python
grid = [[0] * n for _ in range(m)]
```

Python 中不要写 `[[0] * n] * m` 来创建需要独立修改每一行的矩阵，因为每行会引用同一个列表。

### 2.2 增删元素

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 动态列表 | `List<Integer> a = new ArrayList<>();` | `const a: number[] = [];` | `a = []` |
| 末尾追加 | `a.add(x)` | `a.push(x)` | `a.append(x)` |
| 末尾删除并取值 | `a.remove(a.size() - 1)`（返回被删元素需先取值） | `a.pop()` | `a.pop()` |
| 插入到索引 `i` | `a.add(i, x)` | `a.splice(i, 0, x)` | `a.insert(i, x)` |
| 删除索引 `i` | `a.remove(i)`（`List<Integer>` 有重载陷阱） | `a.splice(i, 1)` | `a.pop(i)` |
| 清空 | `a.clear()` | `a.length = 0` | `a.clear()` |
| 是否包含值 | `a.contains(x)` | `a.includes(x)` | `x in a` |

Java 特别注意：`List<Integer>.remove(i)` 删除索引 `i`，而 `remove(Integer.valueOf(x))` 删除匹配的值。

### 2.3 遍历

| 目的 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 按索引遍历 | `for (int i = 0; i < a.length; i++)` | `for (let i = 0; i < a.length; i++)` | `for i in range(len(a)):` |
| 遍历值 | `for (int x : a)` | `for (const x of a)` | `for x in a:` |
| 索引和值 | 普通索引循环 | `a.forEach((x, i) => ...)` | `for i, x in enumerate(a):` |
| 倒序索引遍历 | `for (int i = n - 1; i >= 0; i--)` | `for (let i = n - 1; i >= 0; i--)` | `for i in range(len(a) - 1, -1, -1):` |

### 2.4 字符串常用操作

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 长度 | `s.length()` | `s.length` | `len(s)` |
| 取字符 | `s.charAt(i)` | `s[i]` | `s[i]` |
| 子串 `[l, r)` | `s.substring(l, r)` | `s.slice(l, r)` | `s[l:r]` |
| 转字符数组 | `s.toCharArray()` | `s.split("")`（Unicode 复杂字符需注意） | `list(s)` |
| 拼接 | `s1 + s2` / `StringBuilder` | `s1 + s2` / `join` | `s1 + s2` / `''.join(parts)` |
| 按分隔符拆分 | `s.split(",")` | `s.split(",")` | `s.split(",")` |
| 去首尾空白 | `s.trim()` | `s.trim()` | `s.strip()` |
| 转小写 | `s.toLowerCase()` | `s.toLowerCase()` | `s.lower()` |
| 判断前缀 | `s.startsWith("ab")` | `s.startsWith("ab")` | `s.startswith("ab")` |
| 判断包含 | `s.contains("ab")` | `s.includes("ab")` | `"ab" in s` |
| 字符转数字 | `c - '0'` | `Number(c)` 或 `c.charCodeAt(0) - 48` | `int(c)` |

Java 的 `String` 不可变；大量循环拼接字符串时优先使用 `StringBuilder`。Python 中大量拼接片段通常使用 `''.join(parts)`。

### 2.5 列表推导与生成器表达式（Python）

Python 用推导式代替 `map` / `filter` 的链式调用，通常比 `map()`、`filter()` 更地道。

**列表 / 数组**

| 目的 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 映射 | `stream().map(f)` | `arr.map(f)` | `[f(x) for x in arr]` |
| 筛选 | `stream().filter(p)` | `arr.filter(p)` | `[x for x in arr if p(x)]` |
| 组合 | `filter(p).map(f)` | `filter(p).map(f)` | `[f(x) for x in arr if p(x)]` |
| 索引 | `IntStream.range` | `map((x, i) =>)` | `enumerate(arr)` |
| 聚合 | `mapToInt().sum()` | `reduce(...)` | `sum(...)` |
| 计数 | `filter(p).count()` | `filter(p).length` | `sum(1 for x in arr if p(x))` |

**字典 / Map**

| 目的 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 遍历 | `entrySet()` | `[...map]` | `d.items()` |
| 取键 | `...getKey()` | `...([k]) => k` | `[k for k, v in d.items() if ...]` |
| 反转 | `toMap(v, k)` | `new Map(...)` | `{v: k for k, v in d.items()}` |

```python
nums = [1, -2, 3, -4]

[x * x for x in nums]                    # map: [1, 4, 9, 16]
[x for x in nums if x > 0]               # filter: [1, 3]
[x * x for x in nums if x > 0]           # map + filter: [1, 9]

count = {"a": 2, "b": 1, "c": 2}
[k for k, v in count.items() if v == 1]  # 从 dict 取满足条件的 key: ['b']
{v: k for k, v in count.items()}         # 反转键值（值唯一时）: {2: 'c', 1: 'b'}
sum(count.values())                      # 求和: 5

# 列表推导返回新 list；圆括号是生成器表达式，惰性求值
total = sum(x * x for x in nums)         # 推荐写法
```

**注意：**

- `[... for ...]` 是列表推导，立即生成完整列表；`(... for ...)` 是生成器表达式，惰性求值，适合直接传给 `sum()`、`max()`、`any()`、`all()`。
- 字典推导的键必须唯一且可哈希。
- 推导式里不要塞有副作用的复杂逻辑；可读性变差时改用普通循环。

## 3. 条件、循环与函数

### 3.1 条件和循环

| 场景 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 条件 | `if (x > 0) { ... }` | `if (x > 0) { ... }` | `if x > 0:` |
| 否则 | `else { ... }` | `else { ... }` | `else:` |
| 多分支 | `else if (...)` | `else if (...)` | `elif ...:` |
| 计数循环 | `for (int i = 0; i < n; i++)` | `for (let i = 0; i < n; i++)` | `for i in range(n):` |
| while | `while (condition)` | `while (condition)` | `while condition:` |
| 提前跳过本轮 | `continue;` | `continue;` | `continue` |
| 退出循环 | `break;` | `break;` | `break` |
| 三元表达式 | `cond ? a : b` | `cond ? a : b` | `a if cond else b` |
| 逻辑与/或/非 | `&&`, `\|\|`, `!` | `&&`, `\|\|`, `!` | `and`, `or`, `not` |
| 相等 | 基本类型 `==`；字符串用 `equals` | `===` 通常优于 `==` | `==` |
| 不等 | `!=` | `!==` | `!=` |

Python 的 `range(start, stop, step)` 不包含 `stop`。例如倒序循环 `range(n - 1, -1, -1)` 会遍历 `n-1` 到 `0`。

### 3.2 函数与返回值

| 场景 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 函数/方法签名 | `int sum(int a, int b)` | `function sum(a: number, b: number): number` | `def sum(a: int, b: int) -> int:` |
| 无返回值 | `void f()` | `function f(): void` | `def f() -> None:` |
| 返回 | `return x;` | `return x;` | `return x` |
| 多返回值 | 常用对象/数组/记录类型 | 可返回数组或 tuple 类型 | `return a, b` |
| 可选参数 | 重载或传入特殊值 | `x?: number` | `def f(x=None):` |
| 匿名函数 | Lambda | `(x) => x * 2` | `lambda x: x * 2` |

LeetCode 会给出指定的类名、方法签名或函数签名。提交时应遵循题目要求，不要随意改名。

### 3.3 最小值、最大值与排序比较器

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 最小值 | `Math.min(a, b)` | `Math.min(a, b)` | `min(a, b)` |
| 最大值 | `Math.max(a, b)` | `Math.max(a, b)` | `max(a, b)` |
| 排序数字升序 | `Arrays.sort(a)` | `a.sort((x, y) => x - y)` | `a.sort()` |
| 自定义排序 | `Arrays.sort(arr, comparator)` | `arr.sort((a, b) => ...)` | `arr.sort(key=...)` |
| 绝对值 | `Math.abs(x)` | `Math.abs(x)` | `abs(x)` |
| 幂运算 | `Math.pow(a, b)` | `a ** b` / `Math.pow(a, b)` | `a ** b` |

TypeScript 的默认 `Array.sort()` 按字符串顺序排序，不要对数字数组直接调用 `a.sort()`。例如 `[2, 10]` 可能被排成 `[10, 2]`。

## 4. 哈希表、集合与计数

### 4.1 哈希表 / Map / Dictionary

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 创建 | `Map<K, V> map = new HashMap<>();` | `const map = new Map<K, V>();` | `d = {}` 或 `d = dict()` |
| 写入 | `map.put(k, v)` | `map.set(k, v)` | `d[k] = v` |
| 读取 | `map.get(k)` | `map.get(k)` | `d[k]` |
| 不存在时默认值 | `map.getOrDefault(k, 0)` | `map.get(k) ?? 0` | `d.get(k, 0)` |
| 是否存在键 | `map.containsKey(k)` | `map.has(k)` | `k in d` |
| 删除键 | `map.remove(k)` | `map.delete(k)` | `d.pop(k, None)` |
| 键数量 | `map.size()` | `map.size` | `len(d)` |
| 遍历键值 | `for (var e : map.entrySet())` | `for (const [k, v] of map)` | `for k, v in d.items():` |

Python `dict` 读取不存在的键会抛出 `KeyError`；需要默认值时可用 `d.get(k, default)`。TypeScript `Map.get()` 可能返回 `undefined`，因此默认值处理很常见。

### 4.2 频率统计

**Java**

```java
Map<Integer, Integer> count = new HashMap<>();
for (int x : nums) {
    count.put(x, count.getOrDefault(x, 0) + 1);
}
```

**TypeScript**

```typescript
const count = new Map<number, number>();
for (const x of nums) {
    count.set(x, (count.get(x) ?? 0) + 1);
}
```

**Python**

```python
count = {}
for x in nums:
    count[x] = count.get(x, 0) + 1
```

Python 也可以使用 `collections.Counter(nums)`。

### 4.3 哈希集合 / Set

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 创建 | `Set<Integer> set = new HashSet<>();` | `const set = new Set<number>();` | `s = set()` |
| 添加 | `set.add(x)` | `set.add(x)` | `s.add(x)` |
| 是否存在 | `set.contains(x)` | `set.has(x)` | `x in s` |
| 删除 | `set.remove(x)` | `set.delete(x)` | `s.discard(x)` |
| 大小 | `set.size()` | `set.size` | `len(s)` |
| 去重 | `new HashSet<>(list)` | `[...new Set(arr)]` | `list(set(arr))` |

如果题目要求保留原有顺序，不要假设普通集合转回列表后仍符合题目要求。

## 5. 栈、队列与双端队列

### 5.1 栈 Stack（括号匹配、单调栈、DFS）

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 创建 | `Deque<Integer> st = new ArrayDeque<>();` | `const st: number[] = [];` | `st = []` |
| 入栈 | `st.push(x)` | `st.push(x)` | `st.append(x)` |
| 查看栈顶 | `st.peek()` | `st[st.length - 1]` | `st[-1]` |
| 出栈 | `st.pop()` | `st.pop()` | `st.pop()` |
| 判空 | `st.isEmpty()` | `st.length === 0` | `not st` |

Java 刷题通常优先用 `ArrayDeque` 实现栈，而不是旧的 `Stack` 类。

### 5.2 队列 Queue（BFS、层序遍历）

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 创建 | `Deque<Integer> q = new ArrayDeque<>();` | `const q: number[] = [];` | `from collections import deque` 后 `q = deque()` |
| 入队 | `q.offer(x)` | `q.push(x)` | `q.append(x)` |
| 查看队首 | `q.peek()` | `q[head]`（自行维护 head） | `q[0]` |
| 出队 | `q.poll()` | `head++`（推荐索引法） | `q.popleft()` |
| 判空 | `q.isEmpty()` | `head === q.length` | `not q` |

TypeScript 若反复使用 `Array.shift()`，可能产生额外移动成本；BFS 中通常用 `head` 指针模拟队列。Python 的 `collections.deque` 适合高效两端操作。

## 6. 排序、二分查找与堆

### 6.1 二分查找

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 查找精确值 | `Arrays.binarySearch(a, target)` | 自己实现 | `bisect_left(a, target)` 等 |
| 左边界 | 自己实现或 `lowerBound` 模板 | 自己实现 | `bisect.bisect_left(a, target)` |
| 右边界 | 自己实现或 `upperBound` 模板 | 自己实现 | `bisect.bisect_right(a, target)` |

Java 的 `Arrays.binarySearch` 在找不到目标时返回负数编码，不直接返回插入位置的普通索引；需要边界时，手写模板通常更清楚。

**通用左边界模板：查找第一个 `>= target` 的位置。**

Java：

```java
int left = 0, right = nums.length;
while (left < right) {
    int mid = left + (right - left) / 2;
    if (nums[mid] < target) left = mid + 1;
    else right = mid;
}
// left 是第一个 >= target 的位置，也可能等于 nums.length
```

TypeScript：

```typescript
let left = 0, right = nums.length;
while (left < right) {
    const mid = left + Math.floor((right - left) / 2);
    if (nums[mid] < target) left = mid + 1;
    else right = mid;
}
```

Python：

```python
left, right = 0, len(nums)
while left < right:
    mid = left + (right - left) // 2
    if nums[mid] < target:
        left = mid + 1
    else:
        right = mid
```

### 6.2 堆 / 优先队列

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 最小堆 | `PriorityQueue<Integer> pq = new PriorityQueue<>();` | LeetCode 通常需自己实现堆，或使用题目环境提供的库 | `heapq` |
| 插入 | `pq.offer(x)` | 取决于实现 | `heapq.heappush(h, x)` |
| 查看最小值 | `pq.peek()` | 取决于实现 | `h[0]` |
| 弹出最小值 | `pq.poll()` | 取决于实现 | `heapq.heappop(h)` |
| 最大堆 | `new PriorityQueue<>(Comparator.reverseOrder())` | 自行实现或反转比较逻辑 | 存负数，或按环境支持的 API |

Python 最小堆示例：

```python
import heapq

h = []
heapq.heappush(h, 5)
heapq.heappush(h, 2)
smallest = h[0]            # 2
x = heapq.heappop(h)       # 2
```

Java 自定义优先级时，尽量使用 `Integer.compare(a, b)` 等安全比较方法，不要随意写 `a - b`，以免溢出。

## 7. 数学、整数与位运算

### 7.1 除法、取模、取整

| 目的 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 普通除法 | `a / b`（两整数时截断） | `a / b`（可能有小数） | `a / b`（产生浮点数） |
| 向 0 截断 | 整数除法本身 | `Math.trunc(a / b)` | `int(a / b)`（大数时不宜依赖浮点转换） |
| 向下取整 | 整数除法仅在正整数场景等同 floor | `Math.floor(a / b)` | `a // b` |
| 取模/余数 | `a % b` | `a % b` | `a % b`（负数语义可能不同） |
| 绝对值 | `Math.abs(a)` | `Math.abs(a)` | `abs(a)` |
| 最大公约数 | 自己实现或循环辗转相除 | 自己实现 | `math.gcd(a, b)` |
| 平方根 | `Math.sqrt(a)` | `Math.sqrt(a)` | `math.isqrt(a)`（整数平方根）或 `math.sqrt(a)` |
| 无穷大 | `Integer.MAX_VALUE` / `Long.MAX_VALUE` | `Infinity` / `Number.POSITIVE_INFINITY` | `float('inf')` |

**负数差异示例：**

- Java：`-3 / 2 == -1`，`-3 % 2 == -1`
- TypeScript：`Math.trunc(-3 / 2) == -1`，`-3 % 2 == -1`
- Python：`-3 // 2 == -2`，`-3 % 2 == 1`

### 7.2 位运算

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 按位与 | `a & b` | `a & b`（32 位有符号整数语义） | `a & b` |
| 按位或 | `a \| b` | `a \| b` | `a \| b` |
| 按位异或 | `a ^ b` | `a ^ b` | `a ^ b` |
| 按位取反 | `~a` | `~a`（32 位整数语义） | `~a` |
| 左移 | `a << n` | `a << n`（32 位整数语义） | `a << n` |
| 右移 | `a >> n` | `a >> n` | `a >> n` |
| 无符号右移 | `a >>> n` | `a >>> n` | 没有直接等价运算符 |

常见技巧：

```text
判断最低位是否为 1： (x & 1) != 0
判断是否为 2 的幂： x > 0 && (x & (x - 1)) == 0
去掉最低位的 1： x & (x - 1)
取出最低位的 1： x & -x
```

注意：TypeScript 的普通位运算会将数值转换为 32 位整数；Python 整数没有固定 32/64 位宽度；Java 则受 `int` / `long` 宽度限制。

## 8. 常用数组技巧

### 8.1 前缀和

定义 `prefix[i]` 为前 `i` 个元素之和，则区间 `[l, r]` 的和为 `prefix[r + 1] - prefix[l]`。

Java：

```java
int[] prefix = new int[nums.length + 1];
for (int i = 0; i < nums.length; i++) {
    prefix[i + 1] = prefix[i] + nums[i];
}
int sum = prefix[r + 1] - prefix[l];
```

TypeScript：

```typescript
const prefix = Array(nums.length + 1).fill(0);
for (let i = 0; i < nums.length; i++) {
    prefix[i + 1] = prefix[i] + nums[i];
}
const sum = prefix[r + 1] - prefix[l];
```

Python：

```python
prefix = [0] * (len(nums) + 1)
for i, x in enumerate(nums):
    prefix[i + 1] = prefix[i] + x
total = prefix[r + 1] - prefix[l]
```

### 8.2 滑动窗口

固定窗口大小为 `k` 的模板：

```text
先累加前 k 个元素；
每次向右移动时，加上新元素、减去离开的元素；
更新答案。
```

```java
int sum = 0;
for (int i = 0; i < k; i++) sum += nums[i];
int best = sum;
for (int i = k; i < nums.length; i++) {
    sum += nums[i] - nums[i - k];
    best = Math.max(best, sum);
}
```

TypeScript：

```typescript
let sum = 0;
for (let i = 0; i < k; i++) sum += nums[i];
let best = sum;
for (let i = k; i < nums.length; i++) {
    sum += nums[i] - nums[i - k];
    best = Math.max(best, sum);
}
```

Python：

```python
window_sum = sum(nums[:k])
best = window_sum
for i in range(k, len(nums)):
    window_sum += nums[i] - nums[i - k]
    best = max(best, window_sum)
```

### 8.3 双指针常见形式

```text
左右指针：left = 0, right = n - 1
快慢指针：slow = 0, fast = 0
读写指针：write = 0，read 从左到右扫描
```

这些是算法模式，不是某一种语言专属语法。

### 8.4 二维网格方向数组

Java：

```java
int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
```

TypeScript：

```typescript
const dirs: number[][] = [[1, 0], [-1, 0], [0, 1], [0, -1]];
```

Python：

```python
dirs = [(1, 0), (-1, 0), (0, 1), (0, -1)]
```

检查网格边界：

```text
0 <= nr < rows && 0 <= nc < cols
```

Python 对应：

```python
0 <= nr < rows and 0 <= nc < cols
```

## 9. 字符串处理

### 9.1 字符与字符编码

| 操作 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 字符转数字（`'7'` → `7`） | `c - '0'` | `Number(c)` | `int(c)` |
| 字母转小写 | `Character.toLowerCase(c)` | `c.toLowerCase()` | `c.lower()` |
| 是否为数字 | `Character.isDigit(c)` | `/[0-9]/.test(c)`（ASCII 数字） | `c.isdigit()` |
| 是否为字母 | `Character.isLetter(c)` | `/[a-z]/i.test(c)`（ASCII 范围） | `c.isalpha()` |
| ASCII/字符码 | `(int) c` | `c.charCodeAt(0)` | `ord(c)` |
| 字符码转字符 | `(char) code` | `String.fromCharCode(code)` | `chr(code)` |

Java 的 `char` 和 JavaScript/TypeScript 字符串索引基于 UTF-16 代码单元；Python 字符串迭代更接近 Unicode 码点。对普通英文算法题通常没有影响，处理复杂 Unicode 文本时要格外小心。

### 9.2 回文、字母计数、字符映射

回文双指针通常用 `left`、`right` 两个指针从两端向中间移动。字符频率统计可以用长度为 26 的数组（仅限小写英文字母）或哈希表。

Java：

```java
int[] freq = new int[26];
for (char c : s.toCharArray()) freq[c - 'a']++;
```

TypeScript：

```typescript
const freq = Array(26).fill(0);
for (const c of s) freq[c.charCodeAt(0) - 97]++;
```

Python：

```python
freq = [0] * 26
for c in s:
    freq[ord(c) - ord('a')] += 1
```

如果输入可能包含大写字母、标点或非英文字符，不能直接假设 `c - 'a'` 或固定长度 26 的数组适用。

## 10. 链表、二叉树与图

LeetCode 通常会提供节点定义。你需要熟悉如何访问、修改指针以及判断空节点。

### 10.1 链表节点

Java：

```java
class ListNode {
    int val;
    ListNode next;
    ListNode() {}
    ListNode(int val) { this.val = val; }
    ListNode(int val, ListNode next) {
        this.val = val;
        this.next = next;
    }
}
```

TypeScript：

```typescript
class ListNode {
    val: number;
    next: ListNode | null;
    constructor(val = 0, next: ListNode | null = null) {
        this.val = val;
        this.next = next;
    }
}
```

Python：

```python
class ListNode:
    def __init__(self, val=0, next=None):
        self.val = val
        self.next = next
```

常见写法：

- 判断空节点：Java `node == null`；TypeScript `node === null`；Python `node is None`
- 访问值：`node.val`
- 访问下一个节点：`node.next`
- 虚拟头节点（dummy node）可简化链表头部的插入、删除和反转操作。

### 10.2 二叉树节点

Java：

```java
class TreeNode {
    int val;
    TreeNode left;
    TreeNode right;
    TreeNode() {}
    TreeNode(int val) { this.val = val; }
    TreeNode(int val, TreeNode left, TreeNode right) {
        this.val = val;
        this.left = left;
        this.right = right;
    }
}
```

TypeScript：

```typescript
class TreeNode {
    val: number;
    left: TreeNode | null;
    right: TreeNode | null;
    constructor(
        val = 0,
        left: TreeNode | null = null,
        right: TreeNode | null = null
    ) {
        this.val = val;
        this.left = left;
        this.right = right;
    }
}
```

Python：

```python
class TreeNode:
    def __init__(self, val=0, left=None, right=None):
        self.val = val
        self.left = left
        self.right = right
```

递归遍历骨架：

```text
if node is empty: return
处理 node
递归左子树
递归右子树
```

### 10.3 图的邻接表

假设节点编号是 `0` 到 `n - 1`。

Java：

```java
List<List<Integer>> graph = new ArrayList<>();
for (int i = 0; i < n; i++) graph.add(new ArrayList<>());
graph.get(u).add(v);
graph.get(v).add(u); // 无向图
```

TypeScript：

```typescript
const graph: number[][] = Array.from({ length: n }, () => []);
graph[u].push(v);
graph[v].push(u); // 无向图
```

Python：

```python
graph = [[] for _ in range(n)]
graph[u].append(v)
graph[v].append(u)  # 无向图
```

有向图通常只添加 `u -> v`；无向图需要双向添加。题目可能使用从 1 开始的节点编号，需要确认是否开辟 `n + 1` 个位置。

## 11. 递归、回溯与 DFS/BFS

### 11.1 DFS 模板

```text
DFS(node):
    如果 node 不合法或已访问：返回
    标记已访问
    遍历相邻节点并递归
```

Java：

```java
void dfs(int u, List<List<Integer>> graph, boolean[] visited) {
    if (visited[u]) return;
    visited[u] = true;
    for (int v : graph.get(u)) {
        if (!visited[v]) dfs(v, graph, visited);
    }
}
```

TypeScript：

```typescript
function dfs(u: number, graph: number[][], visited: boolean[]): void {
    if (visited[u]) return;
    visited[u] = true;
    for (const v of graph[u]) {
        if (!visited[v]) dfs(v, graph, visited);
    }
}
```

Python：

```python
def dfs(u, graph, visited):
    if visited[u]:
        return
    visited[u] = True
    for v in graph[u]:
        if not visited[v]:
            dfs(v, graph, visited)
```

### 11.2 BFS 模板

```text
将起点入队并标记访问
while 队列不空：
    取出队首
    遍历邻居
    对未访问邻居标记并入队
```

BFS 用于无权图最短路径、层序遍历等场景。通常应在**入队时**标记已访问，避免同一个节点被重复加入队列。

### 11.3 回溯模板

Java：

```java
void backtrack(...) {
    if (满足结束条件) {
        // 保存当前路径的副本
        return;
    }
    for (...) {
        // 选择
        // 递归
        // 撤销选择
    }
}
```

TypeScript：

```typescript
function backtrack(...): void {
    if (满足结束条件) {
        // result.push([...path])
        return;
    }
    for (...) {
        // 选择
        // 递归
        // 撤销选择
    }
}
```

Python：

```python
def backtrack(...):
    if 满足结束条件:
        result.append(path.copy())
        return
    for ...:
        # 选择
        # 递归
        # 撤销选择
```

保存结果时，通常要保存路径的副本：

- Java：`new ArrayList<>(path)`
- TypeScript：`[...path]`
- Python：`path.copy()` 或 `path[:]`

否则结果可能引用同一个会不断变化的路径对象。

## 12. 常用标准库与算法模板

### 12.1 常用导入

Java：

```java
import java.util.*;
```

TypeScript：

```typescript
// Array、Map、Set、Math 等通常无需导入。
// LeetCode 运行环境一般不支持随意安装 npm 包。
```

Python：

```python
from collections import deque, Counter, defaultdict
import heapq
import bisect
import math
```

### 12.2 Python 的高频工具

| 目的 | Python |
| --- | --- |
| 频率统计 | `Counter(nums)` |
| 默认值字典 | `defaultdict(list)`、`defaultdict(int)` |
| 双端队列 | `deque()` |
| 最小堆 | `heapq.heappush()` / `heapq.heappop()` |
| 二分边界 | `bisect_left()` / `bisect_right()` |
| 所有元素求和 | `sum(nums)` |
| 映射 | `[f(x) for x in nums]` |
| 条件筛选 | `[x for x in nums if condition]` |
| 带条件计数 | `sum(1 for x in nums if condition)` |
| 字典按条件取键 | `[k for k, v in d.items() if condition]` |
| 排序后返回新列表 | `sorted(nums)` |
| 原地排序 | `nums.sort()` |
| 枚举索引和值 | `enumerate(nums)` |
| 同时遍历多个序列 | `zip(a, b)` |
| 任意元素满足条件 | `any(...)` |
| 所有元素满足条件 | `all(...)` |

### 12.3 Java 的高频工具

| 目的 | Java |
| --- | --- |
| 排序基本类型数组 | `Arrays.sort(nums)` |
| 排序集合 | `list.sort(comparator)` |
| 数组转字符串 | `Arrays.toString(nums)` |
| 填充数组 | `Arrays.fill(nums, value)` |
| 数组复制 | `Arrays.copyOf(nums, newLength)` |
| 哈希映射 | `HashMap<K, V>` |
| 哈希集合 | `HashSet<T>` |
| 栈/队列/双端队列 | `ArrayDeque<T>` |
| 优先队列 | `PriorityQueue<T>` |
| 字符串高效拼接 | `StringBuilder` |
| 比较两个整数 | `Integer.compare(a, b)` |
| 比较两个长整数 | `Long.compare(a, b)` |

### 12.4 TypeScript 的高频工具

| 目的 | TypeScript |
| --- | --- |
| 数组映射 | `arr.map(x => ...)` |
| 条件筛选 | `arr.filter(x => ...)` |
| 是否至少一个满足 | `arr.some(x => ...)` |
| 是否全部满足 | `arr.every(x => ...)` |
| 累积计算 | `arr.reduce((acc, x) => ..., initial)` |
| 是否包含 | `arr.includes(x)` |
| 查找元素 | `arr.find(x => ...)` |
| 查找索引 | `arr.findIndex(x => ...)` |
| 哈希映射 | `Map<K, V>` |
| 集合 | `Set<T>` |
| 数字排序 | `arr.sort((a, b) => a - b)` |
| 数组复制 | `[...arr]` |
| 删除/插入 | `arr.splice(index, deleteCount, ...items)` |
| 转字符串 | `arr.join("")` |

## 13. 语言陷阱与边界差异

### 13.1 数组初始化与引用

- Java：`new int[n]` 自动填 0。
- TypeScript：`Array(n)` 产生稀疏数组；数值累加数组通常写 `Array(n).fill(0)`。
- Python：`[0] * n` 对整数安全，但对可变对象（例如列表）会重复引用同一对象。

### 13.2 整数除法

- Java：两个整数相除，结果向 0 截断。
- TypeScript：`number / number` 返回数值，可能包含小数。
- Python：`/` 返回浮点数，`//` 向负无穷取整。

如果题目要求"向下取整"，不能不加判断地把三种语言的除法直接互换。

### 13.3 相等与对象比较

- Java：字符串比较内容用 `s1.equals(s2)`，不要用 `==` 比较字符串内容。
- TypeScript：优先使用 `===`；对象/数组用 `===` 比较的是引用，不是深层内容。
- Python：`==` 通常比较值；`is` 用于判断是否为同一个对象，常见于 `x is None`。

### 13.4 空值

| 含义 | Java | TypeScript | Python |
| --- | --- | --- | --- |
| 空值 | `null` | `null` / `undefined` | `None` |
| 空值判断 | `x == null`（依类型与规范使用） | `x == null` 可同时匹配 null/undefined；严格场景分别判断 | `x is None` |
| 空集合判断 | `list.isEmpty()` | `arr.length === 0` | `not arr` |

TypeScript 中可选属性或 `Map.get()` 结果可能为 `undefined`。LeetCode 节点指针通常用 `TreeNode | null` 或 `ListNode | null` 表达。

### 13.5 溢出与数值精度

- Java：累加总和时检查是否应使用 `long`。
- TypeScript：大整数运算可能超出 `Number.MAX_SAFE_INTEGER` 的精确范围；`bigint` 与 `number` 不能直接混算。
- Python：整数不会按固定 32/64 位溢出，但仍可能受时间和内存限制。

### 13.6 排序行为

- Java：`Arrays.sort(int[])` 为数值升序。
- TypeScript：数字数组需要 `sort((a, b) => a - b)`。
- Python：`list.sort()` 默认数值升序；`sorted()` 返回新列表。

### 13.7 逻辑真值

- Java 和 TypeScript 的 `if` 条件必须是布尔值。
- Python 允许用空列表、0、空字符串等作为假值，例如 `if not stack:`。
- TypeScript 中 `if (!accumulated)` 是合法的逻辑非判断；如果变量是布尔值，就是判断其为 `false`。

### 13.8 循环边界

常见区间有两种：

- 闭区间 `[l, r]`：包含 `r`。
- 左闭右开区间 `[l, r)`：包含 `l`，不包含 `r`。

数组切片、`substring`、Python `range` 的结束位置通常不包含右端点。二分查找尤其需要明确区间定义，避免越界或漏掉答案。

### 13.9 修改集合时遍历

直接遍历集合时同时删除元素，可能导致异常或漏项。应考虑：

- 用迭代器安全删除；
- 遍历副本；
- 使用过滤生成新集合/数组；
- 或改用索引/原地写指针。

### 13.10 递归深度

树、图 DFS 在极深输入下可能栈溢出或触发递归深度限制：

- Java/TypeScript：可能发生调用栈溢出。
- Python：可能触发 `RecursionError`。

必要时改用显式栈实现迭代 DFS。

**核心原则：算法思想只学一遍；语言语法通过对照和重复使用逐渐内化。**
