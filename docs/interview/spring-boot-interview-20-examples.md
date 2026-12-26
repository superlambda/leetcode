# Spring Boot 面试：20 个经得起追问的代表性例子

> 面向有丰富工程经验、准备 staff/principal 级别面试、需要重新组织框架机制与表达方式的 Java/Spring 工程师。
> 主线是：**业务约束 → 写法对比 → 实现机制 → 追问 → 事故边界**，不是配置清单，也不是 Getting Started 教程。
>
> **全文完成：20 个六段式例子、64 个独立实验、80 组追问、65 个 Java 文件代码块。64 个实验全部编译，63 个测试通过、1 个因 Docker 不可用跳过；AOT 处理通过，Native Image 未实测。详细边界见文末校验说明。**

## 阅读约定

- **排序口径**：按 Spring Boot 后端面试的常见关注度分“高 → 较高 → 中”三档；同级顺序为经验判断，不是统计排名。例 01–07 为高，08–14 为较高，15–20 为中；测试策略即使列在中档，也不是工程上可省略的能力。
- **版本口径**：主基线锁定 **Spring Boot 4.2.1 / Spring Framework 7.1.1 / Java 17**。每个代码块首行注明工程最低 Boot/Java 版本及文件路径；“最低”指本文提供的工程与导入路径，不代表该框架特性首次出现的版本。旧版行为另行说明，尤其不把 Boot 3.x 的包名、Jackson 2 定制 API、测试依赖直接当成 4.x 默认写法。
- **运行口径**：每个 A/B/C/D 是一个独立实验工程，使用例 01 前的公共 Maven 底座，并添加该实验声明的依赖。Java 文件包含完整 imports、测试类及必要嵌套类型；不把不同实验的配置扫描进同一个应用。默认用 JUnit 测试驱动；标注“反例”的实验断言错误行为确实发生，测试通过不等于错误写法值得推荐。
- **文件口径**：例如 `ex01-a/src/test/java/Ex01ATest.java` 表示保存位置；未写 `package` 的测试位于默认包，但不会用默认包的 `@SpringBootApplication` 扫描整个 classpath。涉及应用配置时显式指定 `classes`、`@Import` 或扫描包。公共模板只定义一次，不重复计入独立实验。
- **代码口径**：Java 使用 Tab 缩进；YAML 使用语法要求的空格。依赖版本由 4.2.1 parent/BOM 统一管理，不随意混搭 Framework、Security、Data、Jackson 的版本。
- **性能口径**：性能结论用于解释正确性与资源边界，不是 benchmark。真实结论依赖压测、APM、Micrometer 指标、数据库执行计划及连接池/线程池观测。
- **事故口径**：使用可复现的故障模型，写清操作、配置/代码、现象、根因与修复；不编造公司、时间、亲历或“听说”来源。
- **验证口径**：区分“代码人工审阅”“已编译”“已运行断言”“原生二进制已运行”。H2 结果不证明 PostgreSQL/MySQL 的隔离语义；MockMvc 不证明真实网络链路；AOT 测试不等于 Native Image 已编译。
- **计数口径**：累计字数采用文件的非空白 Unicode 字符数，包含代码与 Markdown 标记；代码块数包含 Java、配置、依赖及命令。独立实验数仅统计 A/B/C/D，辅助代码块不凑数。

### 版本核对与迁移前提

本次核对时间为 **2026-12-22**。Spring [官方发布公告](https://spring.io/blog/2026/12/17/spring-boot-4-2-1-available-now)与 [Maven Central 版本元数据](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/maven-metadata.xml)一致：最新 GA 为 **4.2.1，2026-12-17 发布**。该版本 [BOM](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.1/spring-boot-dependencies-4.2.1.pom)管理 Framework **7.1.1**、Tomcat **11.0.30**、Jetty **12.1.16**、Servlet API **6.1.0**。

- Java 最低 **17**；版本固定源码的系统要求声明兼容至 Java 27。不要把“Boot 可运行”扩展成所有第三方库都兼容。
- Boot 4 基于 **Jakarta EE 11 / Servlet 6.1**；MVC 默认内嵌 Tomcat，Jetty 是可选替代。Boot 4.0 移除了 Undertow 支持，不拿 3.x 的容器列表作当前结论。
- Boot 3.x 已使用 Jakarta 命名空间；`javax.* → jakarta.*` 不是 4.0 才首次发生。4.x 迁移的重要变化包括模块化、Boot 包结构和 starter 调整、过时 API 移除、Jackson 3 默认集成以及测试模块拆分。
- 官方建议先迁至最新 3.5.x、处理弃用，再升级 4.x。某些旧 starter 暂保留但已弃用，不等于原有源码、第三方自动配置与行为完全兼容；以具体迁移指南和锁定 BOM 核对。
- Native Image 的工具链基线为 **GraalVM 25+**，与普通 JVM 实验的 Java 17 基线不同。
- 不版本化的官方页面核对时仍展示 Boot 4.2.0；本文精确 patch 依赖采用 4.2.1 BOM，而不是从滚动页面推测。

### 如何还原独立实验

例 01 前给出公共 `pom.xml`。每个实验复制该底座，再放入本实验列出的文件和依赖；没有资源文件的实验不需要 `application.yml`。测试文件名全篇唯一，避免 `-Dtest=SolutionTest` 一类跨包误匹配。

```bash
# Spring Boot 4.2.1 / Java 17+ | commands/run-one-example.sh
cd ex01-a
mvn -Dtest=Ex01ATest test
```

## 目录与分批计划

未写条目暂不生成悬空链接；每批完成后更新成对应章节锚点。

### Part 1：高·1

1. [自动配置机制：条件匹配、imports、优先级与回退（高）](#example-01)
2. [IoC 与 Bean 生命周期：作用域、循环依赖、后处理器（高）](#example-02)
3. [AOP：JDK/CGLIB、方法分派与自调用（高）](#example-03)
4. [事务：传播矩阵、隔离、代理与只读边界（高）](#example-04)

### Part 2：高·2

5. [MVC 请求处理链：处理器选择、过滤器与拦截器（高）](#example-05)
6. [启动流程：准备环境、刷新上下文、事件与就绪（高）](#example-06)
7. [配置属性绑定：类型化配置、Profile 与宽松绑定（高）](#example-07)

### Part 3：较高·1

8. [Data JPA：仓储代理、N+1、懒加载与事务（较高）](#example-08)
9. [异步与调度：执行器、异常、拒绝与生命周期（较高）](#example-09)
10. [缓存：代理、失效时机、穿透与雪崩（较高）](#example-10)

### Part 4：较高·2

11. [可观测性：健康、指标与追踪（较高）](#example-11)
12. [Security：过滤器链、认证授权、CSRF/CORS（较高）](#example-12)
13. [事件与消息：同步事件、事务阶段与可靠交付（较高）](#example-13)

### Part 5：较高·3 + 中·1

14. [WebFlux：选型、线程模型与背压（较高）](#example-14)
15. [测试策略：全上下文、切片与 Testcontainers（中）](#example-15)
16. [校验与国际化：入口、分组、自定义约束与消息（中）](#example-16)

### Part 6：中·2

17. [序列化：Jackson、消息转换与内容协商（中）](#example-17)
18. [外部配置：加载优先级、Config Data 与配置中心（中）](#example-18)
19. [AOT / Native Image：闭世界、反射与代理（中）](#example-19)
20. [多上下文：父子容器、懒加载与启动优化（中）](#example-20)

### Part 7：收尾

- [最后的面试表达框架](#answer-framework)
- [参考资料与版本核对入口](#references)
- [校验说明](#verification)

---

## 独立实验的公共 Maven 底座

将下面保存为每个 `exNN-a/b/c/d` 目录的 `pom.xml`，替换 `artifactId` 为该目录名。只有本文明确要求的额外依赖才加入 `<dependencies>`；**不要把 MVC、WebFlux、JPA、Security 全部塞进每个实验**，否则会改变自动配置与测试切片的边界。Java 测试放在注释给出的路径下。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/pom.xml -->
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
	<modelVersion>4.0.0</modelVersion>
	<parent>
		<groupId>org.springframework.boot</groupId>
		<artifactId>spring-boot-starter-parent</artifactId>
		<version>4.2.1</version>
		<relativePath/>
	</parent>
	<groupId>interview.boot</groupId>
	<artifactId>replace-with-example-directory</artifactId>
	<version>1.0.0</version>
	<properties><java.version>17</java.version></properties>
	<dependencies>
		<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter</artifactId></dependency>
		<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-test</artifactId><scope>test</scope></dependency>
	</dependencies>
</project>
```

本文使用 `ApplicationContextRunner` 时显式选择配置：它是 Boot 测试工具，不会自动等价于启动整个 Boot 应用。使用原生 `AnnotationConfigApplicationContext` 或 `ProxyFactory` 的实验专门隔离 **Framework 核心机制**，不能据此推断 Boot 默认选了哪个容器、代理或事务管理器。

<a id="example-01"></a>
## 01. 自动配置：条件匹配、imports、优先级与回退（热度：高）

### 1. 标题与定位

考察如何设计“应用可以覆盖、依赖缺失时可以退让”的 starter，而不是背 `@SpringBootApplication` 的组成。本例限定为一个 `Port` 默认实现；配置源优先级的完整列表见例 18。

### 2. 典型代码示例

**写法 A：条件成立才注册默认 Bean。** 公共底座，无额外依赖。

```java
// Spring Boot 4.2.1 / Java 17+ | ex01-a/src/test/java/Ex01ATest.java
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex01ATest {
	record Port(String name) {}
	@AutoConfiguration
	static class Defaults {
		@Bean @ConditionalOnMissingBean(Port.class)
		@ConditionalOnProperty(name="acme.enabled", havingValue="true")
		Port port() { return new Port("default"); }
	}
	@Test void conditional() {
		var runner = new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(Defaults.class));
		runner.run(c -> assertThat(c).doesNotHaveBean(Port.class));
		runner.withPropertyValues("acme.enabled=true").run(c ->
			assertThat(c.getBean(Port.class).name()).isEqualTo("default"));
	}
}
```

**写法 B：用户提供同类型 Bean，默认实现回退。** 这不是开启同名 Bean 覆盖。

```java
// Spring Boot 4.2.1 / Java 17+ | ex01-b/src/test/java/Ex01BTest.java
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex01BTest {
	record Port(String name) {}
	@AutoConfiguration static class Defaults {
		@Bean @ConditionalOnMissingBean(Port.class) Port fallback() { return new Port("default"); }
	}
	@Configuration(proxyBeanMethods=false) static class User {
		@Bean Port custom() { return new Port("user"); }
	}
	@Test void backOff() {
		new ApplicationContextRunner().withUserConfiguration(User.class)
			.withConfiguration(AutoConfigurations.of(Defaults.class)).run(c -> {
				assertThat(c).hasSingleBean(Port.class);
				assertThat(c.getBean(Port.class).name()).isEqualTo("user");
			});
	}
}
```

**写法 C：多个自动配置互相回退，需要声明定义处理顺序。** 不靠文件名字母顺序猜结果。

```java
// Spring Boot 4.2.1 / Java 17+ | ex01-c/src/test/java/Ex01CTest.java
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex01CTest {
	record Port(String name) {}
	@AutoConfiguration static class Preferred {
		@Bean @ConditionalOnMissingBean(Port.class) Port preferred() { return new Port("preferred"); }
	}
	@AutoConfiguration(after=Preferred.class) static class Fallback {
		@Bean @ConditionalOnMissingBean(Port.class) Port fallback() { return new Port("fallback"); }
	}
	@Test void orderedDefinitions() {
		new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(Fallback.class, Preferred.class))
			.run(c -> assertThat(c.getBean(Port.class).name()).isEqualTo("preferred"));
	}
}
```

**写法 D：通过 imports 文件发现，而不是手动塞入 runner。** 同一个工程必须保存下面两个文件；该资源只出现在 `ex01-d`。

```java
// Spring Boot 4.2.1 / Java 17+ | ex01-d/src/test/java/Ex01DTest.java
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Bean;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex01DTest {
	public record Port(String name) {}
	@AutoConfiguration public static class Acme {
		@Bean Port port() { return new Port("imports"); }
	}
	@SpringBootConfiguration @EnableAutoConfiguration
	public static class App {}
	@Test void discovery() {
		try (var c = new SpringApplicationBuilder(App.class)
			.properties("spring.main.web-application-type=none", "spring.main.banner-mode=off").run()) {
			assertThat(c.getBean(Port.class).name()).isEqualTo("imports");
		}
	}
}
```

```text
# Spring Boot 4.2.1 / Java 17+ | ex01-d/src/test/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
Ex01DTest$Acme
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 属性和缺失 Bean 条件共同控制注册 | 启动期条件评估，不是每次调用判断 | 默认实现应可关闭 | 本工程 4.2.1 / 17 |
| B | 用户定义先让默认定义回退 | 避免创建无用默认实例 | 比允许同名覆盖稳定 | 本工程 4.2.1 / 17 |
| C | 排序影响 Bean 条件看到的定义 | 不等于实例化顺序或运行时优先级 | 对跨自动配置依赖显式声明 | 本工程 4.2.1 / 17 |
| D | 真正走候选发现与选择 | 全自动配置启动比局部 runner 重 | starter 集成测试必须覆盖资源打包 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. `@EnableAutoConfiguration` 使用延迟导入选择器收集候选，排除、过滤、排序后进入配置解析与定义注册。`@Conditional` 是 Framework 扩展点，Boot 的 `OnClassCondition`、`OnBeanCondition` 等是具体实现。
2. 条件不是全在同一时刻求值：类路径条件可早期过滤，Bean 条件依赖**当前已处理的定义**。不要把 `@ConditionalOnMissingBean` 放在任意用户配置里后，就宣称它能预见全部未来定义；优先用于自动配置。
3. `before/after` 控制自动配置的处理顺序，不控制 Bean 的实际创建顺序。实例化依赖仍由依赖图决定；`@Order` 也不是解决同名冲突的万能开关。
4. Boot 2.7 引入 `AutoConfiguration.imports`；Boot 3.0 起不再支持用 `spring.factories` 的 `EnableAutoConfiguration` 键注册自动配置。**`spring.factories` 并未整体消失**，不要把自动配置变化扩展到所有 SPI。4.x 模块拆分后需核对具体模块的 imports。
5. Bean 回退、同名覆盖、`@Primary` 和属性源优先级是四件事。`@Primary` 影响注入候选，不阻止默认 Bean 创建；属性覆盖不会自动覆盖 Bean。`ConditionEvaluationReport` 解释匹配结果，而不是业务正确性证明。

### 5. 常见追问与参考回答

**追问 1：为什么同一个条件在两个配置类里结果不同？**

回答：先看条件评估阶段及已注册定义，而不是说“Spring 随机”。用户配置与延迟自动配置的处理边界不同；两个自动配置互相依赖时用排序约束，并用 runner 对不同输入组合测试。

**追问 2：`@ConditionalOnClass` 能防止所有 `NoClassDefFoundError` 吗？**

回答：不能。方法返回类型、父类或静态初始化可能先触发类加载；把可选依赖隔离到带类条件的独立配置，避免主配置签名提前引用缺失类型。

**追问 3：用户覆盖默认实现，应该开启 Bean overriding 吗？**

回答：通常先设计类型回退条件或显式扩展接口。同名覆盖对注册顺序敏感；确需覆盖时限定范围并断言最终定义来源，而非全局放开来掩盖 starter 冲突。

**追问 4：怎么证明 starter 的打包入口正确？**

回答：既测 runner 的条件矩阵，也测真实候选发现；检查 jar 内 imports、依赖传递和模块包名。只用 `AutoConfigurations.of()` 会绕过缺失资源文件的问题。

### 6. 常见误区 / 生产事故坑点

**故障模型**：发布新 starter 时只移动 Java 类，没更新 imports 的全限定名；开发测试手动传配置类仍通过，服务启动却没有客户端 Bean。根因是测试绕过发现阶段。修复为更新资源、检查最终 jar，并加入 D 这种发现测试；不能用组件扫描整个 starter 包“救活”而破坏条件顺序。

<a id="example-02"></a>
## 02. IoC 与 Bean 生命周期：作用域、循环依赖、后处理器（热度：高）

### 1. 标题与定位

考察对象归属、依赖图和初始化阶段，不把“单例”误解为线程安全。本例不依赖 Web 请求作用域，专注普通容器中可确定复现的生命周期。

### 2. 典型代码示例

**写法 A：单例生命周期，静态注册后处理器。** 公共底座即可。

```java
// Spring Boot 4.2.1 / Java 17+ | ex02-a/src/test/java/Ex02ATest.java
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex02ATest {
	static final List<String> events = new ArrayList<>();
	static class Item implements InitializingBean, DisposableBean {
		public void afterPropertiesSet() { events.add("init"); }
		public void destroy() { events.add("destroy"); }
	}
	@Configuration(proxyBeanMethods=false) static class Config {
		@Bean Item item() { return new Item(); }
		@Bean static BeanPostProcessor processor() {
			return new BeanPostProcessor() {
				public Object postProcessBeforeInitialization(Object b, String n) {
					if (b instanceof Item) events.add("before"); return b;
				}
				public Object postProcessAfterInitialization(Object b, String n) {
					if (b instanceof Item) events.add("after"); return b;
				}
			};
		}
	}
	@Test void lifecycle() {
		events.clear();
		try (var c = new AnnotationConfigApplicationContext(Config.class)) {
			assertThat(c.getBean(Item.class)).isSameAs(c.getBean(Item.class));
			assertThat(events).containsExactly("before", "init", "after");
		}
		assertThat(events).containsExactly("before", "init", "after", "destroy");
	}
}
```

**写法 B：用 provider 按次取得 prototype，并由调用者管理释放。** 示例对象没有外部资源，断言只验证实例身份。

```java
// Spring Boot 4.2.1 / Java 17+ | ex02-b/src/test/java/Ex02BTest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex02BTest {
	static class Job {}
	static class Worker {
		final ObjectProvider<Job> jobs;
		Worker(ObjectProvider<Job> jobs) { this.jobs = jobs; }
		Job next() { return jobs.getObject(); }
	}
	@Configuration(proxyBeanMethods=false) static class Config {
		@Bean @Scope("prototype") Job job() { return new Job(); }
		@Bean Worker worker(ObjectProvider<Job> jobs) { return new Worker(jobs); }
	}
	@Test void perUse() {
		try (var c = new AnnotationConfigApplicationContext(Config.class)) {
			var worker = c.getBean(Worker.class);
			assertThat(worker.next()).isNotSameAs(worker.next());
			// 直接把 Job 注入单例，只会在创建 Worker 时解析一次。
		}
	}
}
```

**写法 C（反例）：构造器循环没有可提前暴露的实例。** 不把打开 circular references 当作架构修复。

```java
// Spring Boot 4.2.1 / Java 17+ | ex02-c/src/test/java/Ex02CTest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeansException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex02CTest {
	static class Left { Left(Right right) {} }
	static class Right { Right(Left left) {} }
	@Test void constructorCycleFails() {
		try (var c = new AnnotationConfigApplicationContext()) {
			c.register(Left.class, Right.class);
			assertThrows(BeansException.class, c::refresh);
			// 失败发生在依赖解析/实例创建，尚无完整 Left 可以注入 Right。
		}
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 容器单例，关闭时销毁 | 实例共享，业务状态仍需并发控制 | 默认选无状态服务 | 本工程 4.2.1 / 17 |
| B | 每次 provider 获取新 prototype | 分配和资源释放由使用频率决定 | 适合每次任务独有状态 | 本工程 4.2.1 / 17 |
| C | 构造器依赖图无法完成 | 启动失败比带半初始化对象运行更安全 | 拆职责或通过事件/中介解耦 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. 典型创建路径是定义解析、实例化、依赖填充、Aware 回调、初始化前处理、初始化回调、初始化后处理；具体 post-processor 会参与更早阶段，不应把它们都压成最后一个“加工步骤”。
2. `@PostConstruct` 通过后处理器参与初始化；其后是 `InitializingBean` 和自定义 init 方法。最终注入的对象可能是代理，不一定是构造器创建的原对象。
3. singleton 通常指**某个 BeanFactory 内某个定义的单实例**，不是 JVM 全局单例。prototype 完成初始化后，容器一般不跟踪其整个生命周期，尤其不自动调用销毁回调。
4. Framework 的早期单例暴露可帮助某些 setter/字段循环，且代理与提前引用必须协调；不保证所有循环可解。Boot 自 2.6 起默认禁止循环引用，3.x/4.x 延续；构造器循环不能靠该开关普遍修复。
5. BPP 是早期基础设施；过早创建的业务 Bean 可能无法经过所有后处理器。静态、无业务依赖的 BPP 工厂减少早期初始化副作用。不是“所有 BPP 本身也会被自动 AOP 增强”。

### 5. 常见追问与参考回答

**追问 1：单例 Bean 为什么不自动线程安全？**

回答：容器保证实例管理，不保证其业务字段访问协议。无状态服务可以共享；可变状态需线程封闭、不可变快照或并发控制，不能只看 `@Service`。

**追问 2：给 prototype Bean 加 `@PreDestroy` 就会释放连接吗？**

回答：一般不会自动触发。调用者应显式关闭资源，或用更合适的受管作用域。request/session 作用域另有销毁管理，不能混为 prototype。

**追问 3：`@Lazy` 能不能解决循环依赖？**

回答：它可能通过延迟解析代理打破创建时的环，但会推迟失败且可能在调用时递归。先问依赖是否应存在，再决定是否需要延迟边界，不把它当无条件修复。

**追问 4：BeanFactoryPostProcessor 与 BPP 有何不同？**

回答：前者操作定义/工厂元数据，后者操作实例及创建过程。前者不应为了改定义而提前取业务 Bean；注册新定义时还需区分 BeanDefinitionRegistryPostProcessor。

### 6. 常见误区 / 生产事故坑点

**故障模型**：单例报表服务直接注入 prototype 缓冲对象，两个请求同时修改同一个缓冲区，输出串单。根因是 prototype 在单例创建时只解析一次。修复为方法内局部对象或 provider 按任务创建；若对象持有资源，还要明确关闭责任，而非仅加 `@Scope`。

<a id="example-03"></a>
## 03. AOP：JDK/CGLIB、方法分派与自调用（热度：高）

### 1. 标题与定位

考察能否画出“调用者 → 代理 → 拦截器链 → 目标”的路径。本例直接使用 Framework 的 `ProxyFactory`，避免把 Boot 代理默认值误当代理机制本身；公共底座已传递提供 Spring AOP。

### 2. 典型代码示例

**写法 A：JDK 代理只对接口调用面提供代理身份。** final 目标实现不妨碍接口代理。

```java
// Spring Boot 4.2.1 / Java 17+ | ex03-a/src/test/java/Ex03ATest.java
import java.util.concurrent.atomic.AtomicInteger;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex03ATest {
	public interface Api { String run(); }
	public static final class Target implements Api { public String run() { return "ok"; } }
	@Test void interfaceProxy() {
		var hits = new AtomicInteger();
		var factory = new ProxyFactory(new Target());
		factory.setInterfaces(Api.class); factory.setProxyTargetClass(false);
		factory.addAdvice((MethodInterceptor) invocation -> { hits.incrementAndGet(); return invocation.proceed(); });
		Api proxy = (Api) factory.getProxy();
		assertThat(proxy.run()).isEqualTo("ok");
		assertThat(AopUtils.isJdkDynamicProxy(proxy)).isTrue();
		assertThat(proxy).isNotInstanceOf(Target.class);
		assertThat(hits.get()).isEqualTo(1);
	}
}
```

**写法 B：CGLIB 子类代理，final 方法不能被重写增强。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex03-b/src/test/java/Ex03BTest.java
import java.util.concurrent.atomic.AtomicInteger;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex03BTest {
	public static class Target {
		public String run() { return "ok"; }
		public final String fixed() { return "fixed"; }
	}
	@Test void subclassProxy() {
		var hits = new AtomicInteger(); var factory = new ProxyFactory(new Target());
		factory.setProxyTargetClass(true);
		factory.addAdvice((MethodInterceptor) invocation -> { hits.incrementAndGet(); return invocation.proceed(); });
		var proxy = (Target) factory.getProxy();
		assertThat(AopUtils.isCglibProxy(proxy)).isTrue();
		assertThat(proxy.run()).isEqualTo("ok"); assertThat(proxy.fixed()).isEqualTo("fixed");
		assertThat(hits.get()).isEqualTo(1); // fixed 没有经过 advice。
	}
}
```

**写法 C（反例）：同一目标对象内部调用绕过代理。** 断言直接复现切面计数失效。

```java
// Spring Boot 4.2.1 / Java 17+ | ex03-c/src/test/java/Ex03CTest.java
import java.util.concurrent.atomic.AtomicInteger;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex03CTest {
	public static class Work {
		public void outer() { inner(); }
		public void inner() {}
	}
	@Test void selfInvocation() {
		var hits = new AtomicInteger(); var factory = new ProxyFactory(new Work());
		factory.setProxyTargetClass(true);
		factory.addAdvice((MethodInterceptor) invocation -> {
			if (invocation.getMethod().getName().equals("inner")) hits.incrementAndGet();
			return invocation.proceed();
		});
		var proxy = (Work) factory.getProxy();
		proxy.outer(); assertThat(hits.get()).isZero();
		proxy.inner(); assertThat(hits.get()).isEqualTo(1); // 外部经过代理才增强。
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 接口代理，可代理 final 实现的接口调用 | 代理/拦截链开销需具体测量 | 契约清晰，不依赖实现类注入 | 本工程 4.2.1 / 17 |
| B | 子类代理，受 final/private/可见性限制 | 动态生成类，仍有链调用开销 | 避免为代理而强行造接口 | 本工程 4.2.1 / 17 |
| C | target 内部调用不穿过代理边界 | 少走拦截链却失去语义 | 拆成协作 Bean 优于隐藏自代理 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. AOP 代理根据 advisor/pointcut 匹配组装拦截器链；`@Aspect` 只是声明 advisor 的一种方式。事务、缓存等基础设施也可使用同一代理路径，不一定由 AspectJ aspect 声明。
2. Framework 常规代理选择在有接口时可用 JDK，无接口时用 CGLIB；Boot AOP 自动配置默认偏向类代理（`spring.aop.proxy-target-class=true`）。本例显式选择，不把两种默认混为一谈。
3. 目标内的 `this.inner()` 与“再调用代理的 inner”不同；即使代理本身是子类，Spring 的常规代理仍把方法委托给目标。换成 CGLIB 不自动修复自调用。
4. final 方法的限制针对子类代理；JDK 代理可拦截接口调用后调用 final 实现。不能简单说“所有 final 方法都不可能被 Spring AOP 增强”。private 方法不在常规可代理调用面内。
5. AspectJ 编译期/加载期织入可以改变自调用边界，但不是 Boot 默认 AOP，且有构建、agent、诊断成本。4.x 没有把常规代理自调用变成自动织入。

### 5. 常见追问与参考回答

**追问 1：为何同一个类按接口注入成功、按实现注入失败？**

回答：先确认实际代理类型，JDK 代理不是实现类子类。用接口契约注入，或在有明确需求时统一采用类代理，并核对 final 与模块可见性限制。

**追问 2：为什么不默认用 `AopContext.currentProxy()` 修复？**

回答：需要 exposeProxy，耦合代理机制，还依赖当前调用线程是否处在代理上下文。拆协作 Bean 更清晰；特殊基础设施场景才评估自代理或织入。

**追问 3：多个切面顺序如何决定？**

回答：使用明确的 advisor order，并区分进入和退出链的方向。要验证事务包住重试还是重试包住事务；不同顺序可能使每次重试共享已失败事务。

**追问 4：新线程里的调用会保留原事务切面上下文吗？**

回答：代理对象可以继续被调用，但线程绑定的事务不会自动搬过去。异步线程若通过代理进入事务方法，会形成自己的事务边界，不是延续原连接。

### 6. 常见误区 / 生产事故坑点

**故障模型**：下载接口外层方法调用同类标记限流/审计的 inner，压测时审计计数为零，限流也未执行。根因是 C 的自调用路径。修复为独立审计/限流协作 Bean，通过代理调用，并在测试中断言真实切面副作用；不能只测目标返回值。

<a id="example-04"></a>
## 04. 事务：传播矩阵、隔离、代理与只读边界（热度：高）

### 1. 标题与定位

考察事务边界、资源绑定和失败语义，而不是只会加 `@Transactional`。本例使用 H2 + `DataSourceTransactionManager` 的单数据源 JDBC 本地事务；不把它的 savepoint 结论推广到所有 JPA、JTA 或分布式事务。

### 2. 典型代码示例

A–D 在公共底座加入以下依赖；各实验自己创建内存数据源，无需配置文件。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex04-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-jdbc</artifactId></dependency>
	<dependency><groupId>com.h2database</groupId><artifactId>h2</artifactId><scope>test</scope></dependency>
</dependencies>
```

**写法 A（反例）：自调用插入不回滚；对照外部代理调用会回滚。** 测试方法自身没有测试事务，避免掩盖故障。

```java
// Spring Boot 4.2.1 / Java 17+ | ex04-a/src/test/java/Ex04ATest.java
import javax.sql.DataSource;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex04ATest {
	public static class Service {
		final JdbcTemplate db; Service(JdbcTemplate db) { this.db = db; }
		public void outer() { inner(); }
		@Transactional public void inner() { db.update("insert into orders values(1)"); throw new IllegalStateException("fail"); }
	}
	@Configuration(proxyBeanMethods=false) @EnableTransactionManagement(proxyTargetClass=true)
	static class Config {
		@Bean DataSource ds() { var d = new JdbcDataSource(); d.setURL("jdbc:h2:mem:ex04a;DB_CLOSE_DELAY=-1"); return d; }
		@Bean JdbcTemplate db(DataSource d) { return new JdbcTemplate(d); }
		@Bean DataSourceTransactionManager tx(DataSource d) { return new DataSourceTransactionManager(d); }
		@Bean Service service(JdbcTemplate db) { return new Service(db); }
	}
	@Test void selfCallVersusProxy() {
		try (var c = new AnnotationConfigApplicationContext(Config.class)) {
			var db = c.getBean(JdbcTemplate.class); db.execute("create table orders(id int)");
			var s = c.getBean(Service.class);
			assertThrows(IllegalStateException.class, s::outer);
			assertThat(db.queryForObject("select count(*) from orders", Integer.class)).isEqualTo(1);
			db.update("delete from orders"); assertThrows(IllegalStateException.class, s::inner);
			assertThat(db.queryForObject("select count(*) from orders", Integer.class)).isZero();
		}
	}
}
```

**写法 B：`REQUIRES_NEW` 审计独立提交，外层回滚不撤销它。** 用模板明确边界；等价注解写法需要不同 Bean 间的代理调用。

```java
// Spring Boot 4.2.1 / Java 17+ | ex04-b/src/test/java/Ex04BTest.java
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex04BTest {
	@Test void independentCommit() {
		var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:ex04b;DB_CLOSE_DELAY=-1");
		var db = new JdbcTemplate(ds); db.execute("create table audit(id int)");
		var tm = new DataSourceTransactionManager(ds);
		var outer = new TransactionTemplate(tm); var inner = new TransactionTemplate(tm);
		inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		assertThrows(IllegalStateException.class, () -> outer.executeWithoutResult(s -> {
			inner.executeWithoutResult(n -> db.update("insert into audit values(1)"));
			throw new IllegalStateException("outer failed");
		}));
		assertThat(db.queryForObject("select count(*) from audit", Integer.class)).isEqualTo(1);
	}
}
```

**写法 C：`NESTED` 使用 JDBC savepoint，只撤销内层写入。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex04-c/src/test/java/Ex04CTest.java
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex04CTest {
	@Test void savepoint() {
		var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:ex04c;DB_CLOSE_DELAY=-1");
		var db = new JdbcTemplate(ds); db.execute("create table items(id int)");
		var tm = new DataSourceTransactionManager(ds); var outer = new TransactionTemplate(tm);
		var nested = new TransactionTemplate(tm);
		nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
		outer.executeWithoutResult(s -> {
			db.update("insert into items values(1)");
			nested.executeWithoutResult(n -> { db.update("insert into items values(2)"); n.setRollbackOnly(); });
		});
		assertThat(db.queryForList("select id from items", Integer.class)).containsExactly(1);
	}
}
```

**写法 D（反例）：只读标记不是写入权限控制，同时观察隔离级别。** H2 接受这里的写入，不代表其他数据库都会接受。

```java
// Spring Boot 4.2.1 / Java 17+ | ex04-d/src/test/java/Ex04DTest.java
import java.sql.Connection;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex04DTest {
	@Test void readOnlyIsNotAuthorization() {
		var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:ex04d;DB_CLOSE_DELAY=-1");
		var db = new JdbcTemplate(ds); db.execute("create table writes(id int)");
		var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
		tx.setReadOnly(true); tx.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
		tx.executeWithoutResult(s -> {
			assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
			assertThat(db.execute((ConnectionCallback<Integer>) Connection::getTransactionIsolation)).isEqualTo(Connection.TRANSACTION_SERIALIZABLE);
			db.update("insert into writes values(1)"); // 默认 manager 不强制 SQL 层只读。
		});
		assertThat(db.queryForObject("select count(*) from writes", Integer.class)).isEqualTo(1);
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 自调用无事务；外部代理调用回滚 | 自动提交可能产生部分成功 | 测试必须观察数据库最终状态 | 本工程 4.2.1 / 17 |
| B | 独立物理事务 | 内层另占连接，外层连接仍保留 | 仅用于确需独立提交的边界 | 本工程 4.2.1 / 17 |
| C | 同一物理事务内的 savepoint | 不另开连接，仍持有外层锁/事务 | 需 manager/driver 支持 | 本工程 4.2.1 / 17 |
| D | 只读提示与隔离级别是不同维度 | 隔离升级可能增锁/冲突 | 权限用数据库授权或明确强制策略 | 本工程 4.2.1 / 17 |

**传播矩阵**（“已有”指当前 manager 管理、当前线程可见的事务）：

| 传播 | 无已有事务 | 有已有事务 | 关键失败/资源边界 |
| --- | --- | --- | --- |
| REQUIRED | 新建 | 加入 | 内层 rollback-only 可导致外层 UnexpectedRollbackException |
| REQUIRES_NEW | 新建 | 挂起外层，另建 | 独立提交；连接池容量与死锁风险 |
| NESTED | 通常新建 | savepoint | manager/driver 不支持则失败；非所有 JPA 场景可用 |
| SUPPORTS | 不建实际事务 | 加入 | 无实际事务仍可能存在同步作用域 |
| MANDATORY | 失败 | 加入 | 保证调用契约，不自动找其他 manager 的事务 |
| NOT_SUPPORTED | 非事务 | 挂起后非事务 | 自动提交的写入不可随外层回滚 |
| NEVER | 非事务 | 失败 | 检查的是所选 manager 的当前事务 |

### 4. 底层原理

1. 代理模式由事务 advisor 匹配方法元数据，`TransactionInterceptor` 调用 manager 的 get/commit/rollback。Boot 提供 manager 自动装配与启用支持；Framework 定义注解解析和拦截机制。A 显式启用，避免依赖默认猜测。
2. JDBC manager 把 `ConnectionHolder` 绑定到 `TransactionSynchronizationManager` 的线程上下文，`JdbcTemplate` 经 `DataSourceUtils` 复用连接。直接另取连接、换线程或换数据源都可能越过事务边界。
3. REQUIRED 的多个逻辑作用域可能共享一个物理事务。catch 异常不等于清除 rollback-only；REQUIRES_NEW 则独立，连接池要计入外层仍占用的连接。不要机械把“并发数 + 1”当通用容量公式，嵌套深度和业务并发也重要。
4. 新事务的隔离/readOnly/timeout 与加入已有事务不同；默认加入时不会凭内层注解重新改外层隔离。需要严格校验可考虑 manager 的 `validateExistingTransaction` 策略并测试。默认异常回滚针对 RuntimeException/Error；checked exception 需明确规则，Framework 6.2+ 的可配置全异常默认也不等于 Boot 自动替你开启。
5. `readOnly=true` 可影响连接提示、ORM flush 等，但不是统一的 SQL 防火墙。更强的强制只读需要 manager/数据库能力或只读账号；4.x 没有让它自动成为权限控制。Reactive 事务基于 Reactor Context，不能照搬线程绑定模型。

### 5. 常见追问与参考回答

**追问 1：内层 REQUIRED 抛异常被外层 catch，为什么提交还失败？**

回答：内层拦截器可能已把共享物理事务标为 rollback-only；外层正常返回后提交时发现不可提交，抛 UnexpectedRollbackException。应重新设计边界，不吞异常冒充成功。

**追问 2：什么时候选 NESTED 而不是 REQUIRES_NEW？**

回答：需要局部回滚且保留一个物理事务时，评估 savepoint；需要真正独立提交时才评估 REQUIRES_NEW。JPA persistence context 状态与 JDBC savepoint 不自动同步，不能只看传播枚举。

**追问 3：SERIALIZABLE 能解决重复支付吗？**

回答：不能替代幂等约束。先建立唯一键/业务状态机，再处理数据库的冲突、重试与外部支付调用；隔离级别也不能原子覆盖远程副作用。

**追问 4：只读事务里读后改对象为什么行为不一致？**

回答：区分 JDBC 写入、Hibernate dirty checking/flush、driver 提示与数据库强制。分别检查 ORM 与 manager 的实现和实际 SQL，不给出跨数据库的绝对结论。

### 6. 常见误区 / 生产事故坑点

**故障模型**：下单方法自调用带 `@Transactional` 的保存方法，保存后校验失败抛异常，订单行却已自动提交，重试又创建新订单。A 可直接复现根因。修复为外部调用独立事务服务或模板，并补唯一键/幂等；禁止给测试方法额外加事务来“验证回滚”，否则会掩盖生产边界。

<a id="example-05"></a>
## 05. MVC 请求处理链：处理器选择、过滤器与拦截器（热度：高）

### 1. 标题与定位

考察请求经过哪些边界、在哪里可以短路、异常由谁处理。本例使用 MockMvc 驱动真实 DispatcherServlet 处理逻辑，但不启动真实 Servlet 容器；安全授权应交给例 12 的 Security 链。

### 2. 典型代码示例

A–C 增加 MVC starter。这里使用 standalone MockMvc，不声称覆盖 Boot 全部 MVC 自动配置。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex05-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc</artifactId></dependency>
</dependencies>
```

**写法 A：观察 Filter、interceptor、controller 的进入与退出。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex05-a/src/test/java/Ex05ATest.java
import java.util.ArrayList;
import java.util.List;
import jakarta.servlet.Filter;
import jakarta.servlet.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex05ATest {
	@RestController static class Api {
		final List<String> trace; Api(List<String> trace) { this.trace = trace; }
		@GetMapping("/orders") String orders() { trace.add("controller"); return "ok"; }
	}
	@Test void order() throws Exception {
		var trace = new ArrayList<String>();
		Filter f = (req, res, chain) -> { trace.add("filter-in"); try { chain.doFilter(req,res); } finally { trace.add("filter-out"); } };
		var interceptor = new HandlerInterceptor() {
			public boolean preHandle(HttpServletRequest q,HttpServletResponse s,Object h) { trace.add("pre"); return true; }
			public void postHandle(HttpServletRequest q,HttpServletResponse s,Object h,ModelAndView m) { trace.add("post"); }
			public void afterCompletion(HttpServletRequest q,HttpServletResponse s,Object h,Exception e) { trace.add("after"); }
		};
		var mvc = MockMvcBuilders.standaloneSetup(new Api(trace)).addFilters(f).addInterceptors(interceptor).build();
		mvc.perform(get("/orders")).andExpect(status().isOk());
		assertThat(trace).containsExactly("filter-in","pre","controller","post","after","filter-out");
	}
}
```

**写法 B：preHandle 返回 false 会短路，短路者自己的 afterCompletion 不执行。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex05-b/src/test/java/Ex05BTest.java
import java.util.concurrent.atomic.AtomicInteger;
import jakarta.servlet.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex05BTest {
	@RestController static class Api { @GetMapping("/orders") String orders() { throw new AssertionError("must not run"); } }
	@Test void shortCircuit() throws Exception {
		var completions = new AtomicInteger();
		var reject = new HandlerInterceptor() {
			public boolean preHandle(HttpServletRequest q,HttpServletResponse s,Object h) { s.setStatus(401); return false; }
			public void afterCompletion(HttpServletRequest q,HttpServletResponse s,Object h,Exception e) { completions.incrementAndGet(); }
		};
		var mvc = MockMvcBuilders.standaloneSetup(new Api()).addInterceptors(reject).build();
		mvc.perform(get("/orders")).andExpect(status().isUnauthorized());
		assertThat(completions.get()).isZero(); // 先前成功进入的其他 interceptor 才会被回调。
	}
}
```

**写法 C：ControllerAdvice 处理 MVC 内异常，不能包住前置 Filter。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex05-c/src/test/java/Ex05CTest.java
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex05CTest {
	@RestController static class Api { @GetMapping("/orders") String orders() { throw new IllegalArgumentException("bad order"); } }
	@RestControllerAdvice static class Advice {
		@ExceptionHandler(IllegalArgumentException.class)
		ResponseEntity<String> bad(IllegalArgumentException e) { return ResponseEntity.badRequest().body(e.getMessage()); }
	}
	@Test void exceptionBoundary() throws Exception {
		var mvc = MockMvcBuilders.standaloneSetup(new Api()).setControllerAdvice(new Advice()).build();
		mvc.perform(get("/orders")).andExpect(status().isBadRequest()).andExpect(content().string("bad order"));
		Filter f = (q,s,chain) -> { throw new IllegalArgumentException("filter failure"); };
		var outside = MockMvcBuilders.standaloneSetup(new Api()).setControllerAdvice(new Advice()).addFilters(f).build();
		assertThrows(IllegalArgumentException.class, () -> outside.perform(get("/orders")));
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | Filter 在 Servlet 外层，interceptor 在 handler 链内 | 每请求固定链成本，勿放阻塞远程调用 | 统一关联 ID 与业务埋点分层 | 本工程 4.2.1 / 17 |
| B | MVC handler 执行前短路 | 节省后续执行，不等于安全全面覆盖 | 不把 interceptor 当统一安全链 | 本工程 4.2.1 / 17 |
| C | MVC resolver 与容器/filter 异常边界不同 | 异常映射也有序列化与日志成本 | 使用分层异常协议 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. Servlet 容器先执行 Filter 链，再进入 DispatcherServlet；HandlerMapping 选出 handler 和 interceptor 链，HandlerAdapter 执行相应 handler。不是每个 handler 都是 `@RequestMapping` 方法。
2. RequestMappingHandlerAdapter 负责参数解析、校验和返回值处理；`HttpMessageConverter` 参与请求/响应体处理。`HandlerExceptionResolver` 尝试把 MVC 内异常解析成响应，未解析异常还可能进入容器错误派发。
3. interceptor 的 pre 正序，post/after 通常逆序；post 不保证在抛异常时执行。afterCompletion 只回调已成功 preHandle 的部分；异步请求还会出现退出及重新派发，不能假定“一请求只回调一次”。
4. Filter 的顺序由注册顺序/order 和 dispatcher types 决定；`OncePerRequestFilter` 也有 async/error 派发相关策略。Boot 装配默认 MVC 组件，Framework 定义处理链；`@EnableWebMvc` 会影响 Boot MVC 自动配置，不能随手加。
5. 3.x/4.x 是 Jakarta Servlet；4.x MVC starter 与测试包已模块化。用旧 `javax.servlet` 的 Filter 不是当前 Servlet Filter；也不要把 interceptor 的路径匹配当 Security 全部授权覆盖。

### 5. 常见追问与参考回答

**追问 1：Filter 与 interceptor 如何分工？**

回答：前者适合 Servlet 边界上的编码、关联 ID、链级安全等；后者可看到选中的 handler，适合与 MVC handler 关联的处理。可见信息和覆盖路径不同，不单凭“谁更快”选。

**追问 2：为什么 afterCompletion 没清理 ThreadLocal？**

回答：检查 preHandle 是否成功、是否异步/异常派发、清理是否发生在同一线程。需要覆盖 Servlet 链的线程上下文应在 Filter 的 finally 里清理，并另外设计异步传播。

**追问 3：为什么接口返回 415 或 406？**

回答：415 多与请求 Content-Type 及可读转换器有关，406 多与 Accept、produces 及可写转换器有关；也检查自定义转换器是否覆盖了默认列表，见例 17。

**追问 4：MockMvc 通过能证明网关到容器都正常吗？**

回答：不能。它能测试 MVC 解析和模拟 Filter 链，不能证明连接、TLS、网关重写、容器线程与实际 Filter 注册；关键路径再做真实端口集成测试。

### 6. 常见误区 / 生产事故坑点

**故障模型**：Filter 解析租户头抛异常，团队只配置 ControllerAdvice，客户端得到容器默认错误页而非约定 JSON，且 ThreadLocal 未清理。C 复现异常边界。修复为 Filter 层明确异常响应与 finally 清理，再测试 ERROR/ASYNC 派发；不要让 Advice 承担它看不到的异常。

<a id="example-06"></a>
## 06. 启动流程：准备环境、刷新上下文、事件与就绪（热度：高）

### 1. 标题与定位

考察“创建对象”“容器刷新”“服务就绪”是否被混为一谈。本例是非 Web Boot 应用，事件顺序只断言重要子序列，不对所有第三方监听器的插入做绝对排序。

### 2. 典型代码示例

**写法 A：启动前注册监听器，捕获早期事件。** 公共底座即可。

```java
// Spring Boot 4.2.1 / Java 17+ | ex06-a/src/test/java/Ex06ATest.java
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.boot.*;
import org.springframework.context.*;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex06ATest {
	static final ArrayList<String> events = new ArrayList<>();
	@Configuration(proxyBeanMethods=false) static class App {
		@Bean ApplicationRunner runner() { return args -> events.add("runner"); }
	}
	@Test void startupSequence() {
		events.clear(); var app = new SpringApplication(App.class); app.setWebApplicationType(WebApplicationType.NONE);
		app.addListeners((ApplicationListener<ApplicationEvent>) e -> events.add(e.getClass().getSimpleName()));
		try (var c = app.run("--spring.main.banner-mode=off")) {
			assertThat(events).containsSubsequence("ApplicationStartingEvent","ApplicationEnvironmentPreparedEvent",
				"ApplicationContextInitializedEvent","ApplicationPreparedEvent","ContextRefreshedEvent",
				"ApplicationStartedEvent","runner","ApplicationReadyEvent");
		}
	}
}
```

**写法 B（反例）：runner 失败，不能继续宣布 ready。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex06-b/src/test/java/Ex06BTest.java
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.boot.*;
import org.springframework.context.*;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex06BTest {
	@Configuration(proxyBeanMethods=false) static class App {
		@Bean ApplicationRunner runner() { return args -> { throw new IllegalStateException("warmup failed"); }; }
	}
	@Test void failureBeforeReady() {
		var events = new ArrayList<String>(); var app = new SpringApplication(App.class);
		app.setWebApplicationType(WebApplicationType.NONE);
		app.addListeners((ApplicationListener<ApplicationEvent>) e -> events.add(e.getClass().getSimpleName()));
		assertThrows(IllegalStateException.class, () -> app.run("--spring.main.banner-mode=off"));
		assertThat(events).contains("ApplicationStartedEvent","ApplicationFailedEvent").doesNotContain("ApplicationReadyEvent");
	}
}
```

**写法 C：受管生命周期在刷新阶段启动，在关闭时停止。** 不用随手创建的后台线程冒充受管组件。

```java
// Spring Boot 4.2.1 / Java 17+ | ex06-c/src/test/java/Ex06CTest.java
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.boot.*;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex06CTest {
	static final ArrayList<String> events = new ArrayList<>();
	static class Consumer implements SmartLifecycle {
		boolean running;
		public void start() { running=true; events.add("start"); }
		public void stop() { running=false; events.add("stop"); }
		public boolean isRunning() { return running; }
	}
	@Configuration(proxyBeanMethods=false) static class App {
		@Bean Consumer consumer() { return new Consumer(); }
		@Bean ApplicationRunner runner() { return args -> events.add("runner"); }
	}
	@Test void managedLifecycle() {
		events.clear(); var app = new SpringApplication(App.class); app.setWebApplicationType(WebApplicationType.NONE);
		try (var c = app.run("--spring.main.banner-mode=off")) { assertThat(events).containsExactly("start","runner"); }
		assertThat(events).containsExactly("start","runner","stop");
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 监听器注册早于 context 创建 | 同步监听器会延长启动 | 用阶段信息诊断，不硬编码所有事件 | 本工程 4.2.1 / 17 |
| B | started 不等于 ready | 失败应退出，避免带病接流量 | runner 必须有失败和超时策略 | 本工程 4.2.1 / 17 |
| C | 生命周期参与启动/停止 | 关闭等待与 phase 影响停机时间 | 受管 consumer 优于裸线程 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. SpringApplication 准备 bootstrap/Environment，选择 ApplicationContext，执行 initializers、加载 sources，再 refresh。Config Data 在环境准备阶段处理；常规 `@PropertySource` 更晚，不适合控制所有早期启动属性。
2. refresh 包含工厂后处理、BPP 注册、单例预实例化及生命周期启动等。Framework 的 ContextRefreshedEvent 不等于 Boot ApplicationReadyEvent，也不是“所有懒 Bean 已初始化”。
3. Started 在刷新完成后、runner 前；Ready 在 runner 完成后。Liveness/Readiness 状态变化另有 availability 事件，监听者还需识别自己所属 context。
4. 早期事件不能只用应用 Bean 中的 `@EventListener` 捕获，因为当时 Bean 尚未创建。parent/child 的事件可能向上传播，监听器要防止把子上下文事件误当主服务生命周期。
5. Boot 4 延续这些分阶段契约；具体事件/扩展点以锁定源码核对，不把 bean 初始化日志的时间顺序当启动规范。Web server 可在 Ready 前已启动，是否接流量还取决于部署探针与路由。

### 5. 常见追问与参考回答

**追问 1：`@PostConstruct` 里做远程预热有什么问题？**

回答：它阻塞 Bean 创建、可能形成依赖死锁，而且不能等价于全应用就绪。选择 runner 或独立受管生命周期时仍需超时、失败策略和 readiness 门控。

**追问 2：runner 与 SmartLifecycle 怎么选？**

回答：一次性启动任务适合 runner；要协调启动、停止、phase 和长期运行状态的组件适合生命周期。两者都不是任务持久化或消息可靠性的替代。

**追问 3：Ready 后还能启动失败吗？**

回答：可以。懒初始化、首次请求加载、后台任务和外部依赖都可能后来失败；Ready 表示此阶段完成，不是永久健康保证。

**追问 4：怎么优化启动而不掩盖失败？**

回答：先用 ApplicationStartup/JFR 等定位扫描、类加载和 Bean 创建成本，再缩小扫描与依赖；只对允许首用延迟的 Bean 懒加载，并保留关键路径预热与 readiness。

### 6. 常见误区 / 生产事故坑点

**故障模型**：监听 ApplicationStartedEvent 就设置外部“可接单”标志，而 runner 还在加载风控规则；前几批订单进入空规则集。B 展示 started 后仍可失败。修复为 readiness 与部署探针协同，关键规则成功后才允许流量；不能把端口监听成功当业务就绪。

<a id="example-07"></a>
## 07. 配置属性绑定：类型化配置、Profile 与宽松绑定（热度：高）

### 1. 标题与定位

考察配置是否成为可验证的业务契约，及属性名称如何进入绑定器。本例不连接配置中心；动态刷新和加载顺序见例 18。

### 2. 典型代码示例

A–C 增加校验 starter；只有 A 使用 Bean Validation，但保留独立工程的统一依赖声明。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex07-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
</dependencies>
```

**写法 A：record + ConfigurationProperties，启动期拒绝无效值。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex07-a/src/test/java/Ex07ATest.java
import java.net.URI;
import jakarta.validation.constraints.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.*;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex07ATest {
	@Validated @ConfigurationProperties("billing")
	public record Props(@NotNull URI endpoint, @Min(1) int maxRetries) {}
	@Configuration(proxyBeanMethods=false) @EnableConfigurationProperties(Props.class) static class Config {}
	@Test void bindAndValidate() {
		var runner = new ApplicationContextRunner().withUserConfiguration(Config.class);
		runner.withPropertyValues("billing.endpoint=https://example.invalid","billing.max-retries=3")
			.run(c -> assertThat(c.getBean(Props.class).maxRetries()).isEqualTo(3));
		runner.withPropertyValues("billing.endpoint=https://example.invalid","billing.max-retries=0")
			.run(c -> assertThat(c).hasFailed());
	}
}
```

**写法 B：模拟系统环境变量，通过 Binder 观察命名转换。** 不修改宿主机环境。

```java
// Spring Boot 4.2.1 / Java 17+ | ex07-b/src/test/java/Ex07BTest.java
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.*;
import org.springframework.core.env.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex07BTest {
	public record Props(int maxRetries) {}
	@Test void environmentName() {
		var env = new StandardEnvironment();
		env.getPropertySources().addFirst(new SystemEnvironmentPropertySource("systemEnvironment", Map.of("BILLING_MAXRETRIES","4")));
		var props = Binder.get(env).bind("billing", Bindable.of(Props.class)).get();
		assertThat(props.maxRetries()).isEqualTo(4);
		// billing.max-retries -> BILLING_MAXRETRIES，横线是删除，不是变成下划线。
	}
}
```

**写法 C：Profile 控制 Bean 图，而不是任意字符串都自动成为 Profile。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex07-c/src/test/java/Ex07CTest.java
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex07CTest {
	record Route(String name) {}
	@Configuration(proxyBeanMethods=false) static class Config {
		@Bean @Profile("prod") Route production() { return new Route("prod"); }
		@Bean @Profile("!prod") Route local() { return new Route("local"); }
	}
	@Test void profiles() {
		var runner = new ApplicationContextRunner().withUserConfiguration(Config.class);
		runner.run(c -> assertThat(c.getBean(Route.class).name()).isEqualTo("local"));
		runner.withInitializer(c -> c.getEnvironment().setActiveProfiles("prod"))
			.run(c -> assertThat(c.getBean(Route.class).name()).isEqualTo("prod"));
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 类型转换与约束形成启动契约 | 绑定/校验主要在创建时 | 成组配置优于散落的 Value | 本工程 4.2.1 / 17 |
| B | Binder 对环境变量采用专门映射 | 查找/转换成本不应置于热循环 | 文档采用规范 kebab-case 名称 | 本工程 4.2.1 / 17 |
| C | Profile 改变定义集合 | 不同 Bean 图需分别测试 | 少量明确环境组合，避免组合爆炸 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. Environment 提供 PropertySource 查找；Boot Binder 在其上完成规范名称、宽松绑定、集合、类型转换与绑定处理。两者不是同一个 API；直接 `getProperty` 不等于对任意名字都完整宽松绑定。
2. ConfigurationProperties Bean 需通过 enable/scan 等注册；record 的构造器绑定不等于普通 Component 构造器自动从配置注入。Boot 3.x 起单一参数构造器通常可推断绑定，不照搬旧的类型级 ConstructorBinding 写法。
3. 属性缺失、空字符串、默认值和转换失败不同；`@Validated` 与 jakarta 约束把语义问题提前暴露。嵌套对象需核对 `@Valid` 和缺失对象的校验策略，不能只校验最外层。
4. Profile 在配置解析时影响 Bean 定义；多个 active Profile 的配置覆盖又属于 PropertySource/Config Data 顺序。改变 Environment 不会自动重建既有配置 Bean 或切换已创建的业务 Bean。
5. list 通常由高优先级来源替换，map 可按键合并；不要把标量覆盖规则泛化到所有集合。4.x 仍需区分绑定与动态刷新，配置中心客户端的刷新能力并不是 Boot 核心保证。

### 5. 常见追问与参考回答

**追问 1：什么时候用 Value，什么时候用 ConfigurationProperties？**

回答：少量局部值/表达式可用 Value；一组有领域意义、嵌套结构和约束的配置优先类型化绑定。Value 的表达式能力不等于更好的配置模型。

**追问 2：修改环境变量后 Bean 会实时变化吗？**

回答：不会自动如此。进程环境、PropertySource 更新、重新绑定和业务对象刷新是不同阶段；要选兼容版本的刷新组件，并设计一致性与失败回退。

**追问 3：为什么 YAML 的值存在却校验失败？**

回答：检查激活 Profile、来源优先级、键规范、对象是否注册及转换错误。通过脱敏的 origin/绑定诊断查来源，不把所有失败归因于 YAML 缩进。

**追问 4：配置里可以直接绑定第三方对象吗？**

回答：可在适当 Bean 方法上绑定可变属性，但要核对构造方式、setter 和校验。更稳妥的是绑定自有不可变配置，再显式构建第三方客户端。

### 6. 常见误区 / 生产事故坑点

**故障模型**：部署把 `billing.max-retries` 写成 `BILLING_MAX_RETRIES`，与预期规范映射不一致，程序使用零值并禁用重试；此前测试只验证 properties 文件。修复为按 B 的映射核对真实环境变量，并采用 A 的正数约束；不要无条件假定任意下划线位置都可等价宽松绑定。

<a id="example-08"></a>
## 08. Data JPA：仓储代理、N+1、懒加载与事务（热度：较高）

### 1. 标题与定位

考察查询形状、持久化上下文与业务事务边界，不把仓储代理当成自动性能优化器。本例限定 Hibernate + H2，显式统计 prepareStatement 次数；这不是线上 SQL 延迟 benchmark。

### 2. 典型代码示例

A–C 增加以下依赖。Boot 4 的 `DataJpaTest`、`EntityScan` 使用新模块包；示例使用有名包，防止实体/仓储扫描扩大到默认包。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex08-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa</artifactId></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa-test</artifactId><scope>test</scope></dependency>
	<dependency><groupId>com.h2database</groupId><artifactId>h2</artifactId><scope>test</scope></dependency>
</dependencies>
```

**写法 A（反例）：取列表再逐项读 LAZY 关联，构成 N+1。** 两条订单关联两个不同客户，避免一级缓存隐藏问题。

```java
// Spring Boot 4.2.1 / Java 17+ | ex08-a/src/test/java/interview/boot/ex08a/Ex08ATest.java
package interview.boot.ex08a;
import jakarta.persistence.*;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import static org.assertj.core.api.Assertions.assertThat;
@DataJpaTest(properties="spring.jpa.properties.hibernate.generate_statistics=true")
@ContextConfiguration(classes=Ex08ATest.App.class)
public class Ex08ATest {
	@Entity public static class Customer {
		@Id Long id; String name; protected Customer() {}
		Customer(long id,String name) { this.id=id; this.name=name; }
		public String getName() { return name; }
	}
	@Entity public static class Purchase {
		@Id Long id; @ManyToOne(fetch=FetchType.LAZY) Customer customer; protected Purchase() {}
		Purchase(long id,Customer c) { this.id=id; customer=c; }
		public Customer getCustomer() { return customer; }
	}
	public interface Repo extends JpaRepository<Purchase,Long> {}
	@SpringBootConfiguration @EnableAutoConfiguration @EntityScan(basePackageClasses=Ex08ATest.class)
	@EnableJpaRepositories(basePackageClasses=Ex08ATest.class,considerNestedRepositories=true) static class App {}
	@Autowired EntityManager em; @Autowired Repo repo;
	@Test void nPlusOne() {
		for (int i=1;i<=2;i++) { var c=new Customer(i,"c"+i); em.persist(c); em.persist(new Purchase(i,c)); }
		em.flush(); em.clear(); var stats=em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics(); stats.clear();
		var orders=repo.findAll(); orders.forEach(o -> assertThat(o.getCustomer().getName()).startsWith("c"));
		assertThat(stats.getPrepareStatementCount()).isEqualTo(3); // 列表 1 + 客户 2。
	}
}
```

**写法 B：EntityGraph 明确本次读取需要的关联。** 不全局把所有关联改成 EAGER。

```java
// Spring Boot 4.2.1 / Java 17+ | ex08-b/src/test/java/interview/boot/ex08b/Ex08BTest.java
package interview.boot.ex08b;
import java.util.List;
import jakarta.persistence.*;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import static org.assertj.core.api.Assertions.assertThat;
@DataJpaTest(properties="spring.jpa.properties.hibernate.generate_statistics=true")
@ContextConfiguration(classes=Ex08BTest.App.class)
public class Ex08BTest {
	@Entity public static class Customer {
		@Id Long id; String name; protected Customer() {}
		Customer(long id,String name) { this.id=id; this.name=name; } public String getName() { return name; }
	}
	@Entity public static class Purchase {
		@Id Long id; @ManyToOne(fetch=FetchType.LAZY) Customer customer; protected Purchase() {}
		Purchase(long id,Customer c) { this.id=id; customer=c; } public Customer getCustomer() { return customer; }
	}
	public interface Repo extends JpaRepository<Purchase,Long> { @org.springframework.data.jpa.repository.EntityGraph(attributePaths="customer") List<Purchase> findAll(); }
	@SpringBootConfiguration @EnableAutoConfiguration @EntityScan(basePackageClasses=Ex08BTest.class)
	@EnableJpaRepositories(basePackageClasses=Ex08BTest.class,considerNestedRepositories=true) static class App {}
	@Autowired EntityManager em; @Autowired Repo repo;
	@Test void plannedFetch() {
		for (int i=1;i<=2;i++) { var c=new Customer(i,"c"+i); em.persist(c); em.persist(new Purchase(i,c)); }
		em.flush(); em.clear(); var stats=em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics(); stats.clear();
		repo.findAll().forEach(o -> assertThat(o.getCustomer().getName()).startsWith("c"));
		assertThat(stats.getPrepareStatementCount()).isEqualTo(1); // 本例 to-one graph 的 Hibernate SQL。
	}
}
```

**写法 C（反例）：仓储方法事务结束后访问 LAZY 关联。** 关闭测试自身的事务，避免切片测试帮你“修好”事故。

```java
// Spring Boot 4.2.1 / Java 17+ | ex08-c/src/test/java/interview/boot/ex08c/Ex08CTest.java
package interview.boot.ex08c;
import jakarta.persistence.*;
import org.hibernate.LazyInitializationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.assertThrows;
@DataJpaTest @ContextConfiguration(classes=Ex08CTest.App.class)
public class Ex08CTest {
	@Entity public static class Customer {
		@Id Long id; String name; protected Customer() {} Customer(long id) { this.id=id; name="c"; }
		public String getName() { return name; }
	}
	@Entity public static class Purchase {
		@Id Long id; @ManyToOne(fetch=FetchType.LAZY) Customer customer; protected Purchase() {}
		Purchase(long id,Customer c) { this.id=id; customer=c; } public Customer getCustomer() { return customer; }
	}
	public interface Repo extends JpaRepository<Purchase,Long> {}
	@SpringBootConfiguration @EnableAutoConfiguration @EntityScan(basePackageClasses=Ex08CTest.class)
	@EnableJpaRepositories(basePackageClasses=Ex08CTest.class,considerNestedRepositories=true) static class App {}
	@Autowired EntityManager em; @Autowired Repo repo; @Autowired PlatformTransactionManager tm;
	@Test @Transactional(propagation=Propagation.NOT_SUPPORTED) void detachedRead() {
		new TransactionTemplate(tm).executeWithoutResult(s -> { var c=new Customer(1); em.persist(c); em.persist(new Purchase(1,c)); });
		var detached=repo.findAll().get(0);
		assertThrows(LazyInitializationException.class, () -> detached.getCustomer().getName());
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | LAZY 不是查询数量保证 | N 次往返与连接占用 | 列表接口要观察 SQL 形状 | 本工程 4.2.1 / 17 |
| B | 本次查询明确抓取 to-one 关联 | 可能增加行宽；to-many 会放大行数 | DTO/graph/fetch join 按场景选 | 本工程 4.2.1 / 17 |
| C | detached 对象无法再懒加载 | 不延长会话，但访问失败 | 事务内组装 DTO 优于外层序列化实体 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. RepositoryFactory 创建仓储代理，把基础 CRUD、查询方法及自定义 fragment 分派到不同执行路径；`SimpleJpaRepository` 的事务元数据不意味着所有自定义查询都有同样事务契约。
2. persistence context 管理实体身份、dirty checking 和延迟关联。一级缓存能减少重复客户查询，却不能消除不同客户的 N+1；测之前 flush/clear 是为了排除这个干扰。
3. LAZY 是关联加载策略，不是“永不查询”；EAGER 也不保证单 SQL。fetch graph/join、projection、batch fetch 各有边界；to-many fetch join + 分页可能产生重复、内存分页或异常。
4. Boot Web JPA 场景通常默认启用 OSIV；本文生产建议显式审视并常用 `spring.jpa.open-in-view=false`，不是声称框架已默认关闭。OSIV 允许序列化时懒加载，却可能把数据库访问带到服务事务之外。
5. Boot 4 使用 Jakarta Persistence 与新的测试/持久化模块包；Hibernate 升级的 SQL/类型变化需看 BOM 和迁移指南。H2 的这三个断言只覆盖本模型，不证明生产数据库的分页计划与锁行为。

### 5. 常见追问与参考回答

**追问 1：为什么一条 findAll 导致几百条 SQL？**

回答：检查后续 DTO 映射/序列化触发的关联加载及不同关联对象数量。按 SQL 和执行计划定位，不把 Java 方法调用次数当数据库查询次数。

**追问 2：为什么不全部 EAGER？**

回答：它把所有用例绑到大对象图，仍可能多 SQL，还会增加行宽和内存。对具体读模型选择 DTO projection 或受控抓取。

**追问 3：业务事务应放仓储还是 service？**

回答：单仓储操作可利用其事务；跨多次读写并要求一致性的业务边界通常放 service。远程调用是否在事务内，需要结合锁持有和超时另作判断。

**追问 4：DataJpaTest 通过为什么线上仍懒加载失败？**

回答：切片测试默认有事务且回滚，关联仍附着。像 C 一样关闭测试事务复现真实访问边界，再单独测试 DTO 在事务内完成。

### 6. 常见误区 / 生产事故坑点

**故障模型**：关闭 OSIV 后，控制器直接返回订单实体，Jackson 在 service 事务结束后读取客户名称，返回 500；打开 OSIV 又变成 N+1 和连接压力。根因是 API 读模型跨越持久化边界。修复为事务内受控查询并组装 DTO，而不是无限延长 session。

<a id="example-09"></a>
## 09. 异步与调度：执行器、异常、拒绝与生命周期（热度：较高）

### 1. 标题与定位

考察异步工作的归属、容量和失败可见性。本例使用受管平台线程执行器，不把异步等同可靠消息，也不把本地调度等同集群单次执行。

### 2. 典型代码示例

**写法 A：Future 错误由调用者观察，void 错误由明确 handler 接收。** 公共底座即可。

```java
// Spring Boot 4.2.1 / Java 17+ | ex09-a/src/test/java/Ex09ATest.java
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex09ATest {
	static CountDownLatch errors;
	public static class Work {
		@Async public CompletableFuture<String> failFuture() { throw new IllegalArgumentException("future"); }
		@Async public void failVoid() { throw new IllegalArgumentException("void"); }
	}
	@Configuration @EnableAsync static class Config implements AsyncConfigurer {
		@Bean ThreadPoolTaskExecutor taskExecutor() {
			var e=new ThreadPoolTaskExecutor(); e.setCorePoolSize(1); e.setMaxPoolSize(1); e.setQueueCapacity(4); e.setThreadNamePrefix("mail-"); return e;
		}
		public Executor getAsyncExecutor() { return taskExecutor(); }
		public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() { return (e,m,a) -> errors.countDown(); }
		@Bean Work work() { return new Work(); }
	}
	@Test void observeFailures() throws Exception {
		errors=new CountDownLatch(1);
		try (var c=new AnnotationConfigApplicationContext(Config.class)) {
			var work=c.getBean(Work.class); work.failVoid();
			assertThat(errors.await(2,TimeUnit.SECONDS)).isTrue();
			var future=work.failFuture();
			assertThat(org.junit.jupiter.api.Assertions.assertThrows(ExecutionException.class, () -> future.get(2,TimeUnit.SECONDS))).hasCauseInstanceOf(IllegalArgumentException.class);
		}
	}
}
```

**写法 B：有界容量 + 可观测拒绝，确定性复现饱和。** 反对静默 discard；finally 释放工作线程。

```java
// Spring Boot 4.2.1 / Java 17+ | ex09-b/src/test/java/Ex09BTest.java
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex09BTest {
	@Test void boundedRejection() throws Exception {
		var started=new CountDownLatch(1); var release=new CountDownLatch(1);
		var e=new ThreadPoolTaskExecutor(); e.setCorePoolSize(1); e.setMaxPoolSize(1); e.setQueueCapacity(0);
		e.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy()); e.initialize();
		try {
			e.execute(() -> { started.countDown(); try { release.await(); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } });
			assertThat(started.await(2,TimeUnit.SECONDS)).isTrue();
			assertThrows(TaskRejectedException.class, () -> e.execute(() -> {}));
		} finally { release.countDown(); e.shutdown(); }
	}
}
```

**写法 C：固定延迟调度 + 显式错误处理 + 受管关闭。** 首次失败后，本例 handler 不再抛出，后续触发继续。

```java
// Spring Boot 4.2.1 / Java 17+ | ex09-c/src/test/java/Ex09CTest.java
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex09CTest {
	static CountDownLatch ticks; static final AtomicInteger failures=new AtomicInteger();
	public static class Work {
		int calls;
		@Scheduled(fixedDelay=20) public void tick() { ticks.countDown(); if (++calls==1) throw new IllegalStateException("first tick"); }
	}
	@Configuration(proxyBeanMethods=false) @EnableScheduling static class Config {
		@Bean ThreadPoolTaskScheduler taskScheduler() { var s=new ThreadPoolTaskScheduler(); s.setPoolSize(1); s.setErrorHandler(e -> failures.incrementAndGet()); return s; }
		@Bean Work work() { return new Work(); }
	}
	@Test void continuingSchedule() throws Exception {
		ticks=new CountDownLatch(2); failures.set(0);
		try (var c=new AnnotationConfigApplicationContext(Config.class)) {
			assertThat(ticks.await(2,TimeUnit.SECONDS)).isTrue(); assertThat(failures.get()).isEqualTo(1);
		}
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | void 没有调用方 Future | 线程池/队列、上下文传播均有成本 | 明确谁收集失败、谁重试 | 本工程 4.2.1 / 17 |
| B | 饱和时拒绝，不静默丢弃 | 有界容量限制内存，却需背压策略 | 将拒绝转为业务失败或可靠补偿 | 本工程 4.2.1 / 17 |
| C | 本地周期执行、错误策略可定制 | 慢任务占调度线程；每实例都会执行 | 集群任务另需租约/幂等 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. `@Async` 的常规模式通过代理把调用提交给选定执行器；自调用仍可能直接执行。调用线程事务、MDC、租户信息不会自动完整传播，TaskDecorator 也不能转移 JDBC 连接事务。
2. void 失败通常只能由 AsyncUncaughtExceptionHandler 处理，默认日志不等于可靠告警；Future 失败要显式 get/join/回调观察。提交拒绝发生在另一边界，不能只靠异步方法内部 try/catch。
3. ThreadPoolExecutor 通常先用 core，再入队，队列满才扩至 max。无界队列可能使 max 很少发挥作用；CallerRuns 会让请求线程承担任务，不是无代价的“永不丢任务”。
4. ScheduledAnnotationBeanPostProcessor 注册定时任务；fixedDelay、fixedRate、cron 的时间语义不同，多 Bean/多实例均可能重复执行。调度器、ErrorHandler、任务耗时和时区都要纳入模型。
5. Boot 提供执行器/调度器自动配置，但存在自定义 Bean、AsyncConfigurer 和 MVC 等使用者的选择规则。Java 21+ 可启用 Boot 虚拟线程支持，不代表任务容量、下游连接池和限流问题消失；本文 Java 17 实验不启用它。

### 5. 常见追问与参考回答

**追问 1：为什么 Async 没换线程？**

回答：检查是否通过代理、是否启用 Async、方法是否可代理、执行器选择，以及是否 CallerRuns。不能只凭注解存在判断异步执行。

**追问 2：任务返回 Future 是否就不会丢？**

回答：不是。进程崩溃、拒绝、调用方不观察和取消都可能失去结果。业务可靠任务需要持久化队列/outbox、幂等与状态追踪。

**追问 3：线程池应该多少线程？**

回答：先看 CPU/阻塞、下游容量、SLO、到达率与排队时间，再压测；同时设置队列、超时、拒绝和指标，不能只给经验数字。

**追问 4：Scheduled 如何保证集群只执行一次？**

回答：本地注解不保证。可采用集中调度或带 fencing 的租约，并设计幂等；分布式锁过期与任务超时仍可能重叠。

### 6. 常见误区 / 生产事故坑点

**故障模型**：发票发送用了 void Async + 无界队列，请求迅速返回“成功”，邮件失败仅写日志；高峰队列积压至内存耗尽。修复为 A 的失败观测、B 的有界容量与拒绝指标，再把必须交付的工作转为可靠消息；不能靠增加 maxPoolSize 修复无界排队。

<a id="example-10"></a>
## 10. 缓存：代理、失效时机、穿透与雪崩（热度：较高）

### 1. 标题与定位

考察缓存一致性与失效域，而不是把 Cacheable 当成自动分布式缓存。本例使用本地缓存；集群同步、持久化和分布式锁属于具体 provider/业务协议。

### 2. 典型代码示例

A–C 添加 cache starter 与 Caffeine；A/C 刻意显式选简单 manager，B 才使用 Caffeine。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex10-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-cache</artifactId></dependency>
	<dependency><groupId>com.github.ben-manes.caffeine</groupId><artifactId>caffeine</artifactId></dependency>
</dependencies>
```

**写法 A（反例）：自调用未缓存，对照外部调用命中。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex10-a/src/test/java/Ex10ATest.java
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.*;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex10ATest {
	public static class Prices {
		int calls;
		public int outer(String sku) { return price(sku); }
		@Cacheable(cacheNames="prices",key="#p0",sync=true) public int price(String sku) { return ++calls; }
		public int calls() { return calls; }
	}
	@Configuration(proxyBeanMethods=false) @EnableCaching(proxyTargetClass=true) static class Config {
		@Bean CacheManager cacheManager() { return new ConcurrentMapCacheManager("prices"); }
		@Bean Prices prices() { return new Prices(); }
	}
	@Test void selfCallMisses() {
		try (var c=new AnnotationConfigApplicationContext(Config.class)) {
			var p=c.getBean(Prices.class);
			assertThat(p.outer("x")).isEqualTo(1); assertThat(p.outer("x")).isEqualTo(2);
			assertThat(p.price("x")).isEqualTo(3); assertThat(p.price("x")).isEqualTo(3);
			assertThat(p.calls()).isEqualTo(3);
		}
	}
}
```

**写法 B：有容量/TTL 的本地负缓存，虚拟 ticker 避免 sleep。** 缓存 null 与未命中不同；真实负缓存宜选短于正常值的 TTL。

```java
// Spring Boot 4.2.1 / Java 17+ | ex10-b/src/test/java/Ex10BTest.java
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.junit.jupiter.api.Test;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex10BTest {
	@Test void negativeEntryExpires() {
		var nanos=new AtomicLong(); var manager=new CaffeineCacheManager("prices");
		manager.setCaffeine(Caffeine.newBuilder().maximumSize(100).expireAfterWrite(Duration.ofSeconds(1)).ticker(nanos::get));
		var cache=manager.getCache("prices"); cache.put("missing",null);
		assertThat(cache.get("missing")).isNotNull(); assertThat(cache.get("missing").get()).isNull();
		nanos.set(Duration.ofSeconds(2).toNanos());
		assertThat(cache.get("missing")).isNull(); // 到期后重新查，不是永久不存在。
	}
}
```

**写法 C：失败更新时，默认 after-invocation 不逐出；before-invocation 会逐出。** 两种都不等价于数据库提交后逐出。

```java
// Spring Boot 4.2.1 / Java 17+ | ex10-c/src/test/java/Ex10CTest.java
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.*;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex10CTest {
	public static class Update {
		@CacheEvict(cacheNames="prices",key="#p0") public void after(String sku) { throw new IllegalStateException("write failed"); }
		@CacheEvict(cacheNames="prices",key="#p0",beforeInvocation=true) public void before(String sku) { throw new IllegalStateException("write failed"); }
	}
	@Configuration(proxyBeanMethods=false) @EnableCaching(proxyTargetClass=true) static class Config {
		@Bean CacheManager cacheManager() { return new ConcurrentMapCacheManager("prices"); }
		@Bean Update update() { return new Update(); }
	}
	@Test void evictionTiming() {
		try (var c=new AnnotationConfigApplicationContext(Config.class)) {
			var cache=c.getBean(CacheManager.class).getCache("prices"); var u=c.getBean(Update.class); cache.put("x","old");
			assertThrows(IllegalStateException.class, () -> u.after("x")); assertThat(cache.get("x").get()).isEqualTo("old");
			assertThrows(IllegalStateException.class, () -> u.before("x")); assertThat(cache.get("x")).isNull();
		}
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 代理外部调用可缓存，自调用失效 | sync 能否合并加载依赖 provider | 缓存读取单独建服务边界 | 本工程 4.2.1 / 17 |
| B | null 也可暂存，存在 TTL/容量 | 负缓存占空间，可能延迟新数据可见 | 防穿透要限制 key 空间 | 本工程 4.2.1 / 17 |
| C | 调用前/成功返回后失效不同 | 失效后回源流量上升 | 数据库提交与缓存失效另建协议 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. CacheInterceptor 解析操作、计算 key、查询 Cache、执行方法并更新/逐出；Boot 自动选择/创建 provider，Framework 定义注解契约。没有 provider-specific TTL 的统一 Cacheable 属性。
2. `condition` 控制是否参与，`unless` 可检查结果并否决缓存；把所有 null 排除可能放大穿透。默认 key、租户维度、参数可变性和版本字段需要工程设计。
3. `sync=true` 是对 provider 同步加载能力的提示/约束，不自动成为跨节点分布式锁，且有操作组合限制。雪崩应评估 TTL 抖动、预热、单飞、降级与下游限流，不只加注解。
4. after-invocation 指方法正常完成，不保证数据库已提交。可评估 transaction-aware manager 延迟部分操作，或可靠的提交后失效事件/outbox；仍要解决进程崩溃、重放与旧值回填竞态。
5. 3.x/4.x 常规代理自调用边界仍在；Framework 6.1+ 对 CompletableFuture/响应式返回值有缓存适配，但把 Flux 收集为集合的行为不等于无限流可安全缓存。不能把简单同步例子的语义无限推广。

### 5. 常见追问与参考回答

**追问 1：Cacheable 会防止同一 key 并发回源吗？**

回答：默认不应假定；sync 与 provider 能力可合并某个缓存域的加载，集群仍需另作控制，并考虑加载超时和失败缓存。

**追问 2：负缓存会不会缓存错误？**

回答：应区分真正不存在与超时/权限/临时故障。负缓存 key 必须含租户等维度，TTL 要短且有容量限制，不能把任意错误长期保存。

**追问 3：先删缓存再写库有什么问题？**

回答：写入失败或并发回源可能把旧值放回。先提交再删也有崩溃窗口；需要结合一致性目标选择 outbox、版本化 key 或受控重试，而非宣称一种顺序绝对安全。

**追问 4：本地缓存与 Redis 怎么选？**

回答：看一致性域、延迟、容量、故障隔离和共享成本。多级缓存还需失效传播与版本策略；Boot 抽象不替你实现这些协议。

### 6. 常见误区 / 生产事故坑点

**故障模型**：活动接口经同类 outer 调用 Cacheable 方法，高峰每请求都查价格库；随后统一长 TTL 的热点 key 同时到期，回源洪峰击穿连接池。A 复现代理失效。修复先保证代理路径，再用容量/TTL、抖动、局部单飞和回源限流；无法靠“换 Redis”自动修复自调用。

<a id="example-11"></a>
## 11. 可观测性：健康、指标与追踪（热度：较高）

### 1. 标题与定位

考察可观测信号能否支持运营决策，以及信号本身是否泄漏或耗尽资源。本例验证 health 的 HTTP 状态、低基数指标和 Observation；不假装已经接入远端 collector。

### 2. 典型代码示例

A–C 增加 actuator、MVC 与其测试模块。B/C 用纯 registry，不启动 Web；A 使用 Boot 自动配置。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex11-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-actuator</artifactId></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc</artifactId></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc-test</artifactId><scope>test</scope></dependency>
</dependencies>
```

**写法 A：失败健康贡献者使 health 返回 503，隐藏详情。** Health API 在 Boot 4 使用新的 health 模块包。

```java
// Spring Boot 4.2.1 / Java 17+ | ex11-a/src/test/java/Ex11ATest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.health.contributor.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(classes=Ex11ATest.App.class,properties={"management.endpoints.web.exposure.include=health","management.endpoint.health.show-details=never"})
@AutoConfigureMockMvc
public class Ex11ATest {
	@SpringBootConfiguration @EnableAutoConfiguration static class App {
		@Bean HealthIndicator dependency() { return () -> Health.down().withDetail("internal-host","private").build(); }
	}
	@Autowired MockMvc mvc;
	@Test void healthProtocol() throws Exception {
		mvc.perform(get("/actuator/health")).andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.status").value("DOWN")).andExpect(jsonPath("$.components").doesNotExist());
	}
}
```

**写法 B：固定枚举标签计数，拒绝用户 ID 型指标维度。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex11-b/src/test/java/Ex11BTest.java
import io.micrometer.core.instrument.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex11BTest {
	@Test void boundedDimensions() {
		var registry=new SimpleMeterRegistry();
		try {
			Counter.builder("orders.accepted").tag("outcome","success").register(registry).increment();
			assertThat(registry.get("orders.accepted").tag("outcome","success").counter().count()).isEqualTo(1);
			assertThat(registry.getMeters()).hasSize(1);
			// 不把 userId、订单号、原始 URI 当指标标签。
		} finally { registry.close(); }
	}
}
```

**写法 C：Observation 区分低/高基数属性，指标 handler 只采纳低基数。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex11-c/src/test/java/Ex11CTest.java
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex11CTest {
	@Test void observationDimensions() {
		var meters=new SimpleMeterRegistry();
		try {
			var observations=ObservationRegistry.create();
			observations.observationConfig().observationHandler(new DefaultMeterObservationHandler(meters));
			Observation.createNotStarted("order.place",observations).lowCardinalityKeyValue("outcome","ok")
				.highCardinalityKeyValue("request.id","r-123").observe(() -> {});
			var timer=meters.get("order.place").tag("outcome","ok").timer();
			assertThat(timer.count()).isEqualTo(1);
			assertThat(timer.getId().getTags()).noneMatch(t -> t.getKey().equals("request.id"));
		} finally { meters.close(); }
	}
}
```

C 的生产追踪接入另需 Boot 的 OpenTelemetry starter 与以下配置；这是**导出接入片段，不计作第四个独立实验**。本地 registry 测试不使用该 profile，也不验证 collector 收到了 span。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | integrations/tracing-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-opentelemetry</artifactId></dependency>
</dependencies>
```

```yaml
# Spring Boot 4.2.1 / Java 17+ | integrations/application-tracing.yml
management:
  tracing:
    sampling:
      probability: 0.1
  opentelemetry:
    tracing:
      export:
        otlp:
          endpoint: http://localhost:4318/v1/traces
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 聚合健康、HTTP 状态与详情披露分离 | 慢 health 检查可能拖累探针 | liveness 与外部依赖检查分组 | 本工程 4.2.1 / 17 |
| B | 固定标签形成可控时序数 | 标签组合乘法增长 | 用稳定 outcome/route 名称 | 本工程 4.2.1 / 17 |
| C | Observation 可驱动多类 handler | tracing 采样、导出队列也有成本 | 一个语义事件联通指标与追踪 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. Actuator 端点发现、访问权限、Web 暴露、Security 授权是不同层。`exposure.include=*` 不等于安全；某些不可访问端点也不是简单靠暴露配置就存在。
2. HealthContributor 聚合状态，health group 与 HTTP 映射决定探针看到的结果。把共享数据库放进 liveness 可能导致所有实例一起重启；readiness 的外部依赖选择也需评估级联摘流。
3. Micrometer 的 meter ID 含名称和 tags；高基数造成时序爆炸与应用 registry 内存增长。Timer 的分布、histogram 和 SLO 桶也是显式资源选择，不只看一次记录耗时。
4. Observation 的 handlers 可产生 metrics/tracing；有 Observation 不代表有真实 tracer/exporter。线程跳转、Reactor、异步执行与 HTTP client 的上下文传播需选受支持的 builder/传播工具，手工 new 客户端可能丢 trace。
5. Boot 3 用 Micrometer Tracing 取代旧 Sleuth 集成主线；Boot 4 模块化后需核对 health 包与 OTLP 属性。这里使用 4.x `management.opentelemetry.tracing.export.otlp.*`，不照搬旧 exporter 属性。

### 5. 常见追问与参考回答

**追问 1：健康检查为什么把正常实例都重启了？**

回答：检查 liveness 是否依赖共同外部服务。存活用于判断本实例是否应重启，就绪用于接流量；外部故障通常不应通过全体重启解决。

**追问 2：为什么 meter 数持续上涨？**

回答：先检查动态标签和组合数量，再查动态 meter 注册及强引用；低基数不是“每个标签值数量少”就够，还要看组合。

**追问 3：指标有记录，为什么没 trace？**

回答：检查 tracing bridge、采样、context 传播、exporter 与 collector。C 的纯 meter handler 只证明指标行为，不证明 span 导出。

**追问 4：高基数标签能放 trace 就完全没成本吗？**

回答：不是。trace 存储、索引、隐私和采样仍有成本；脱敏、限制长度与明确保留策略同样重要。

### 6. 常见误区 / 生产事故坑点

**故障模型**：为排障暴露所有 Actuator 端点且不鉴权，同时把订单号做 counter tag；接口泄露配置来源，registry 内存不断增长。修复为最小暴露、独立管理访问边界、敏感字段脱敏及固定指标维度；不能只依赖网络“内网”假设。

<a id="example-12"></a>
## 12. Security：过滤器链、认证授权、CSRF/CORS（热度：较高）

### 1. 标题与定位

考察安全边界覆盖是否完整，而不是复制一个 permitAll 配置。本例使用内存账号和 Basic 便于复现；`{noop}` 仅供测试，不是生产密码存储方案。

### 2. 典型代码示例

A–D 增加以下依赖；B 是方法安全单元实验，其余使用 Boot + MockMvc。使用当前 bean/lambda DSL，不使用已经移除的 WebSecurityConfigurerAdapter。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex12-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc</artifactId></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc-test</artifactId><scope>test</scope></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-security</artifactId></dependency>
	<dependency><groupId>org.springframework.security</groupId><artifactId>spring-security-test</artifactId><scope>test</scope></dependency>
</dependencies>
```

**写法 A：认证成功后才进入受保护资源。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex12-a/src/test/java/Ex12ATest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
@SpringBootTest(classes=Ex12ATest.App.class) @AutoConfigureMockMvc
public class Ex12ATest {
	@RestController static class Api { @GetMapping("/private") String privateData() { return "ok"; } }
	@SpringBootConfiguration @EnableAutoConfiguration static class App {
		@Bean Api api() { return new Api(); }
		@Bean UserDetailsService users() { return new InMemoryUserDetailsManager(User.withUsername("u").password("{noop}pw").roles("USER").build()); }
		@Bean SecurityFilterChain chain(HttpSecurity h) throws Exception { return h.authorizeHttpRequests(a -> a.anyRequest().authenticated()).httpBasic(Customizer.withDefaults()).build(); }
	}
	@Autowired MockMvc mvc;
	@Test void authentication() throws Exception {
		mvc.perform(get("/private")).andExpect(status().isUnauthorized());
		mvc.perform(get("/private").with(httpBasic("u","pw"))).andExpect(status().isOk());
	}
}
```

**写法 B（反例）：方法授权也受自调用边界限制。** 外部 write 被拒绝，outer 内部调用却通过。

```java
// Spring Boot 4.2.1 / Java 17+ | ex12-b/src/test/java/Ex12BTest.java
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex12BTest {
	public static class Invoice {
		public String outer() { return write(); }
		@PreAuthorize("hasAuthority('invoice:write')") public String write() { return "paid"; }
	}
	@Configuration(proxyBeanMethods=false) @EnableMethodSecurity static class Config { @Bean Invoice invoice() { return new Invoice(); } }
	@Test void authorizationBoundary() {
		try (var c=new AnnotationConfigApplicationContext(Config.class)) {
			SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("u","n",List.of(new SimpleGrantedAuthority("invoice:read"))));
			var invoice=c.getBean(Invoice.class); assertThrows(AccessDeniedException.class,invoice::write);
			assertThat(invoice.outer()).isEqualTo("paid");
		} finally { SecurityContextHolder.clearContext(); }
	}
}
```

**写法 C：保留 CSRF，认证不自动等价于允许状态修改。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex12-c/src/test/java/Ex12CTest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
@SpringBootTest(classes=Ex12CTest.App.class) @AutoConfigureMockMvc
public class Ex12CTest {
	@RestController static class Api { @PostMapping("/pay") String pay() { return "ok"; } }
	@SpringBootConfiguration @EnableAutoConfiguration static class App {
		@Bean Api api() { return new Api(); }
		@Bean UserDetailsService users() { return new InMemoryUserDetailsManager(User.withUsername("u").password("{noop}pw").roles("USER").build()); }
		@Bean SecurityFilterChain chain(HttpSecurity h) throws Exception { return h.authorizeHttpRequests(a -> a.anyRequest().authenticated()).httpBasic(Customizer.withDefaults()).build(); }
	}
	@Autowired MockMvc mvc;
	@Test void csrfBoundary() throws Exception {
		mvc.perform(post("/pay").with(httpBasic("u","pw"))).andExpect(status().isForbidden());
		mvc.perform(post("/pay").with(httpBasic("u","pw")).with(csrf())).andExpect(status().isOk());
	}
}
```

**写法 D：CORS 预检先处理，多个链配兜底 denyAll。** 只执行第一个匹配链，不合并所有链。

```java
// Spring Boot 4.2.1 / Java 17+ | ex12-d/src/test/java/Ex12DTest.java
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(classes=Ex12DTest.App.class) @AutoConfigureMockMvc
public class Ex12DTest {
	@SpringBootConfiguration @EnableAutoConfiguration static class App {
		@Bean CorsConfigurationSource corsConfigurationSource() {
			var c=new CorsConfiguration(); c.setAllowedOrigins(List.of("https://ui.example.invalid")); c.setAllowedMethods(List.of("GET")); c.setAllowedHeaders(List.of("Authorization"));
			var source=new UrlBasedCorsConfigurationSource(); source.registerCorsConfiguration("/api/**",c); return source;
		}
		@Bean @Order(1) SecurityFilterChain api(HttpSecurity h) throws Exception { return h.securityMatcher("/api/**").cors(Customizer.withDefaults()).authorizeHttpRequests(a -> a.anyRequest().authenticated()).httpBasic(Customizer.withDefaults()).build(); }
		@Bean @Order(2) SecurityFilterChain fallback(HttpSecurity h) throws Exception { return h.authorizeHttpRequests(a -> a.anyRequest().denyAll()).build(); }
	}
	@Autowired MockMvc mvc;
	@Test void preflightAndFallback() throws Exception {
		mvc.perform(options("/api/data").header("Origin","https://ui.example.invalid").header("Access-Control-Request-Method","GET"))
			.andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin","https://ui.example.invalid"));
		mvc.perform(get("/other")).andExpect(status().isForbidden());
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 认证建立身份，授权再判断访问 | 密码验证和身份查询有成本 | 明确 401/403 的入口策略 | 本工程 4.2.1 / 17 |
| B | 业务方法代理补充 Web 授权 | 每方法匹配与表达式求值 | 跨入口业务边界使用，避开自调用 | 本工程 4.2.1 / 17 |
| C | CSRF 与认证是不同威胁模型 | token 管理与客户端交互成本 | 根据浏览器自动凭据决定策略 | 本工程 4.2.1 / 17 |
| D | 链匹配与链内授权是两层 | 多链增加配置审阅面 | 明确兜底链，预检先于认证 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. DelegatingFilterProxy 把 Servlet 链委托给 Spring 管理的 FilterChainProxy，后者选**首个匹配**的 SecurityFilterChain。无匹配链可能意味着没有这层安全保护；`securityMatcher` 不等于链内 requestMatchers。
2. AuthenticationFilter/ProviderManager 等建立 Authentication；AuthorizationManager 在已确定身份与请求/方法约束上决策。SecurityContextHolder 默认线程策略不自动跨 Async，且要正确清理；认证成功并不等于所有操作有权限。
3. Method Security 是另一层 advisor，常规代理自调用仍有洞。接口规则不能替代对象级授权：修改 invoice 还需验证它属于当前租户/用户，防止只凭全局 role 放行。
4. CSRF 针对浏览器自动附带凭据的跨站状态修改；cookie/session 和浏览器缓存的 Basic 都要考虑。非浏览器、显式 Bearer header 的无状态 API 可有不同策略，但“REST”不是关闭 CSRF 的证明。CORS 是浏览器跨源访问协议，不是服务器认证或 CSRF 替代。
5. WebSecurityConfigurerAdapter 在 Security 6（Boot 3）已移除，不是 Boot 4 才首次变化；Security 7 使用当前 lambda DSL，并需核对 matcher/路径行为。自定义链使 Boot 默认 Web 安全装配回退，不能假定还有一个自动兜底链替你保护其余路径。

### 5. 常见追问与参考回答

**追问 1：API 有链，Actuator 为什么仍可能裸露？**

回答：链只匹配 `/api/**` 时，其余路径可能没有匹配链；独立管理端口/context 也需核对。明确写兜底和管理端点授权并测试真实路径。

**追问 2：认证成功为什么仍 403？**

回答：看授权、CSRF、CORS/firewall 和异常入口，不把所有 403 都归为密码错误。记录脱敏决策信息，区分认证与授权失败。

**追问 3：CORS 全开放是否更省事？**

回答：要限制可信 origin、方法和 headers；携带凭据时 wildcard 的规则更严格。预检不能依赖用户 cookie 身份，但实际请求仍需认证授权。

**追问 4：只有 Controller 上的权限注解够吗？**

回答：不够覆盖任务、消息、内部调用等入口；关键业务边界需要对象级授权和方法安全，并验证代理路径。异步传播身份还需显式受支持的机制。

### 6. 常见误区 / 生产事故坑点

**故障模型**：只写 `/api/**` 安全链，新增 `/internal/export` 后默认以为 Boot 会补保护，结果未进入任何安全链；方法层又经 outer 自调用授权方法。根因分别是链匹配缺口和 B 的代理缺口。修复为 D 的明确兜底、独立授权服务和路径矩阵测试，不能只验证一个已保护 URL。

<a id="example-13"></a>
## 13. 事件与消息：同步事件、事务阶段与可靠交付（热度：较高）

### 1. 标题与定位

考察“解耦调用”与“可靠交付”是否混淆。本例是 JVM 内事件及同库 outbox；不声称已经验证 Kafka/RabbitMQ 投递、消费或跨库原子性。

### 2. 典型代码示例

A–C 加 JDBC/H2；A 本身不使用数据库。B 显式提供 manager，避免把事件监听注册等同于自动获得事务。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex13-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-jdbc</artifactId></dependency>
	<dependency><groupId>com.h2database</groupId><artifactId>h2</artifactId><scope>test</scope></dependency>
</dependencies>
```

**写法 A：默认同步 EventListener，错误可返回到发布者。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex13-a/src/test/java/Ex13ATest.java
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.context.event.EventListener;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex13ATest {
	record Order(boolean fail) {}
	static class Listener {
		long thread;
		@EventListener public void receive(Order o) { thread=Thread.currentThread().getId(); if(o.fail()) throw new IllegalStateException("listener"); }
	}
	@Configuration(proxyBeanMethods=false) static class Config { @Bean Listener listener() { return new Listener(); } }
	@Test void synchronous() {
		try (var c=new AnnotationConfigApplicationContext(Config.class)) {
			c.publishEvent(new Order(false)); assertThat(c.getBean(Listener.class).thread).isEqualTo(Thread.currentThread().getId());
			assertThrows(IllegalStateException.class, () -> c.publishEvent(new Order(true)));
		}
	}
}
```

**写法 B：AFTER_COMMIT 只在提交后执行，无事务默认不执行。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex13-b/src/test/java/Ex13BTest.java
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex13BTest {
	record Order(long id) {}
	static class Listener { int committed; @TransactionalEventListener public void receive(Order o) { committed++; } }
	@Configuration(proxyBeanMethods=false) @EnableTransactionManagement static class Config {
		@Bean Listener listener() { return new Listener(); }
		@Bean DataSourceTransactionManager tx() { var d=new JdbcDataSource(); d.setURL("jdbc:h2:mem:ex13b"); return new DataSourceTransactionManager(d); }
	}
	@Test void transactionPhase() {
		try (var c=new AnnotationConfigApplicationContext(Config.class)) {
			var tx=new TransactionTemplate(c.getBean(DataSourceTransactionManager.class)); var l=c.getBean(Listener.class);
			c.publishEvent(new Order(1)); assertThat(l.committed).isZero();
			tx.executeWithoutResult(s -> c.publishEvent(new Order(2))); assertThat(l.committed).isEqualTo(1);
			tx.executeWithoutResult(s -> { c.publishEvent(new Order(3)); s.setRollbackOnly(); }); assertThat(l.committed).isEqualTo(1);
		}
	}
}
```

**写法 C：订单与 outbox 同库同事务保存，崩溃后仍可重放。** 此实验只验证原子保存，后续 poller/CDC 与消费幂等需另测。

```java
// Spring Boot 4.2.1 / Java 17+ | ex13-c/src/test/java/Ex13CTest.java
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex13CTest {
	@Test void atomicOutbox() {
		var d=new JdbcDataSource(); d.setURL("jdbc:h2:mem:ex13c;DB_CLOSE_DELAY=-1"); var db=new JdbcTemplate(d);
		db.execute("create table orders(id bigint primary key)"); db.execute("create table outbox(id bigint primary key, payload varchar(100))");
		var tx=new TransactionTemplate(new DataSourceTransactionManager(d));
		assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s -> {
			db.update("insert into orders values(1)"); db.update("insert into outbox values(1,'created')"); throw new IllegalStateException("fail");
		}));
		assertThat(db.queryForObject("select count(*) from outbox",Integer.class)).isZero();
		tx.executeWithoutResult(s -> { db.update("insert into orders values(2)"); db.update("insert into outbox values(2,'created')"); });
		assertThat(db.queryForObject("select count(*) from orders",Integer.class)).isEqualTo(1);
		assertThat(db.queryForObject("select count(*) from outbox",Integer.class)).isEqualTo(1);
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 同步解耦，监听器失败影响发布者 | 监听耗时加入调用延迟 | 适合进程内协作，不是消息持久化 | 本工程 4.2.1 / 17 |
| B | 提交后回调，回滚/无事务不触发 | 回调耗时和失败仍需观察 | 可做低可靠性要求的通知 | 本工程 4.2.1 / 17 |
| C | 同库原子持久化待投递记录 | 写放大、poller/CDC 与积压成本 | 必须交付的业务消息优先评估 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. ApplicationEventPublisher 是发布抽象；默认 SimpleApplicationEventMulticaster 常规监听同步执行。自定义 executor、ErrorHandler 或 Async 会改变行为，不能概括成“所有事件都是异步”。
2. EventListenerMethodProcessor 建立方法适配器；TransactionalEventListener 注册事务同步并按 BEFORE_COMMIT、AFTER_COMMIT、AFTER_ROLLBACK、AFTER_COMPLETION 等阶段执行。默认 AFTER_COMMIT 与 fallbackExecution=false 是不同开关。
3. AFTER_COMMIT/COMPLETION 时原资源可能仍绑定，但事务已结束；继续访问它不等于新写入会获得另一次提交。需要新事务时从代理边界进入 REQUIRES_NEW，或显式模板；失败也不能撤销已提交订单。
4. 提交后到发送之间有崩溃窗口；JVM 内事件没有持久化与重放协议。outbox 只解决本地保存原子性，投递通常仍至少一次，需要消费幂等、序号/版本、重试与毒消息隔离。
5. Framework 6.1+ 支持响应式事务相关事件，但事务 Context 不在传统线程局部变量里，需要按官方 TransactionalEventPublisher 模型传递；Boot 4 没有自动把普通事件变成跨线程、跨服务事务。

### 5. 常见追问与参考回答

**追问 1：AFTER_COMMIT 里异常能回滚原订单吗？**

回答：不能撤销已经提交的事务。还要检查具体同步阶段的异常传播/日志处理；业务必须交付时持久化待办并可重放，而非依赖回调抛异常。

**追问 2：无事务为什么监听器不执行？**

回答：默认事务监听器要求活动事务。明确评估 fallbackExecution 是否符合语义，不随手开启来掩盖上游事务失效。

**追问 3：Async + TransactionalEventListener 是否可靠？**

回答：异步改变线程和失败观察，不提供持久化。还需考虑阶段注册、事务 Context、提交后崩溃与任务拒绝，不能仅靠两注解组合。

**追问 4：outbox 能保证 exactly-once 吗？**

回答：不能单凭 outbox 声称端到端恰好一次。保存原子性、投递确认和消费副作用是不同边界；通常用至少一次投递加幂等实现业务等效一次。

### 6. 常见误区 / 生产事故坑点

**故障模型**：订单提交后由监听器直接发消息，进程在提交与发送之间被终止，下游永远没有订单事件。B 的阶段语义不解决这个窗口。修复为 C 的同库 outbox 与可恢复投递，同时建立消费唯一键和积压指标；不能把 AFTER_COMMIT 当可靠消息队列。

<a id="example-14"></a>
## 14. WebFlux：选型、线程模型与背压（热度：较高）

### 1. 标题与定位

考察端到端非阻塞链路和容量约束，不用“响应式更快”代替选型。本例隔离 Reactor 与 WebFlux，不同时添加 MVC starter；只返回有限数据流。

### 2. 典型代码示例

A–C 增加 WebFlux 与 Reactor 测试依赖。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex14-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webflux</artifactId></dependency>
	<dependency><groupId>io.projectreactor</groupId><artifactId>reactor-test</artifactId><scope>test</scope></dependency>
</dependencies>
```

**写法 A：订阅者分批 request，源只在需求内发送。** 不声称所有后续 operator 都保持这个请求粒度。

```java
// Spring Boot 4.2.1 / Java 17+ | ex14-a/src/test/java/Ex14ATest.java
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex14ATest {
	@Test void demand() {
		var requests=new ArrayList<Long>(); var source=Flux.range(1,10).doOnRequest(requests::add);
		StepVerifier.create(source,0).thenRequest(2).expectNext(1,2).thenRequest(1).expectNext(3).thenCancel().verify();
		assertThat(requests).containsExactly(2L,1L);
	}
}
```

**写法 B：阻塞源放在 boundedElastic，上下游线程切换显式。** Callable 中这里仅观察线程；真实 JDBC/SDK 阻塞调用应放在同一边界内，并另设超时/并发上限。

```java
// Spring Boot 4.2.1 / Java 17+ | ex14-b/src/test/java/Ex14BTest.java
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex14BTest {
	record Threads(String source,String downstream) {}
	@Test void blockingBridge() {
		var result=Mono.fromCallable(() -> Thread.currentThread().getName())
			.subscribeOn(Schedulers.boundedElastic()).publishOn(Schedulers.parallel())
			.map(source -> new Threads(source,Thread.currentThread().getName()));
		StepVerifier.create(result).assertNext(t -> {
			assertThat(t.source()).startsWith("boundedElastic-"); assertThat(t.downstream()).startsWith("parallel-");
		}).verifyComplete();
		// 不在 parallel/event-loop 中调用 block，也不全局 dispose 共享 scheduler。
	}
}
```

**写法 C：WebFlux 控制器返回有限 Flux，由 WebTestClient 驱动。** 不在业务方法里手动 subscribe。

```java
// Spring Boot 4.2.1 / Java 17+ | ex14-c/src/test/java/Ex14CTest.java
import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
public class Ex14CTest {
	@RestController static class Api { @GetMapping("/numbers") Flux<Integer> numbers() { return Flux.range(1,3); } }
	@Test void reactiveController() {
		WebTestClient.bindToController(new Api()).build().get().uri("/numbers").exchange().expectStatus().isOk()
			.expectBodyList(Integer.class).contains(1,2,3).hasSize(3);
		// 此处没有启动真实 Netty，也没有证明跨网络端到端背压。
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 演示 Reactive Streams demand/cancel | 请求、缓冲与 operator prefetch 共同决定容量 | 用 StepVerifier 观察需求 | 本工程 4.2.1 / 17 |
| B | 隔离阻塞源，不等于源变非阻塞 | 池/排队/连接池均可能成为瓶颈 | 迁移桥梁，需明确限额 | 本工程 4.2.1 / 17 |
| C | 框架管理订阅与响应生命周期 | JSON 集合、SSE 等编码成本不同 | 简单有限流不需要手动订阅 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. Reactive Streams 的 Subscriber 用 request(n) 表示需求，Publisher 不应超需求发 onNext；cancel 不是自动撤销所有已发生的远程副作用。热源/非背压源还需显式 drop/latest/buffer 等策略，并给 buffer 上限。
2. operator 会重塑需求：publishOn/flatMap 有 prefetch、并发和队列，buffer 会放大上游 request。A 的局部请求断言不等于从数据库到客户端每层都有同样限额。
3. subscribeOn 影响订阅/源执行的 scheduler，publishOn 改变其后的执行位置；Reactor 不会自动为每个 operator 创建线程。WebFlux 常规非阻塞服务器使用少量 event-loop，阻塞会拖累同线程的许多请求。
4. MVC 支持异步/响应式返回类型，但默认 Servlet 并发模型不因此变成 WebFlux；同时有两个 starter 时 Boot 通常选择 MVC，可显式选择但更应避免混搭。阻塞主导的 JPA 服务选 MVC/虚拟线程可能更合适，不要求为“高级”强行全链重写。
5. Reactive 事务用 Reactor Context，Security/MDC 等也有相应传播模型；ThreadLocal 不能直接当全链上下文。Boot 4 的版本升级不改变背压的层级边界，也不保证 TCP、broker、JDBC 自动遵守 Reactor demand。

### 5. 常见追问与参考回答

**追问 1：返回 Mono 为什么仍阻塞 event-loop？**

回答：如果在构造 Mono 前就执行阻塞调用，或 map 内直接阻塞，包装返回类型没有帮助。用延迟 Callable + 合适 scheduler 只做桥接，并限制并发。

**追问 2：onBackpressureBuffer 能解决过载吗？**

回答：无界缓冲只是把过载转为内存问题。先看源是否可减速，再明确缓冲上限、超限行为、业务丢弃容忍和观测。

**追问 3：为什么 flatMap 后顺序变了？**

回答：它允许并发内层发布者交错；需要顺序时评估 concatMap/flatMapSequential，并计入队列和吞吐代价，不只改一个 operator 名称。

**追问 4：MVC 与 WebFlux 如何做 staff 级选型？**

回答：先看阻塞依赖占比、链路并发与流式需求，再看团队维护能力、诊断和取消语义。用真实压测比较 SLO 与资源，而非只比较 hello-world。

### 6. 常见误区 / 生产事故坑点

**故障模型**：WebFlux 控制器在 map 里调用阻塞 JPA，少量慢 SQL 占住 event-loop，其他健康请求也大面积超时；随后加无界 buffer 导致内存增长。修复为选 MVC 或受控阻塞桥接/非阻塞数据访问，再限制 flatMap 并发和队列；不能只把返回类型改成 Mono。

<a id="example-15"></a>
## 15. 测试策略：全上下文、切片与 Testcontainers（热度：中）

### 1. 标题与定位

考察测试实际覆盖的边界，而不是谁的启动更快。DataJpaTest 的三种读模型测试已经在例 08 完整展示；本例比较全上下文、MVC 切片和真实数据库服务连接。

### 2. 典型代码示例

A–C 增加以下依赖。C 需要 Docker；`disabledWithoutDocker=true` 表示缺 Docker 时跳过，不是通过。Testcontainers 2 的模块名/容器包按 Boot 4 BOM 使用，不照搬 1.x imports。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex15-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc</artifactId></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc-test</artifactId><scope>test</scope></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-jdbc</artifactId></dependency>
	<dependency><groupId>com.h2database</groupId><artifactId>h2</artifactId><scope>test</scope></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-testcontainers</artifactId><scope>test</scope></dependency>
	<dependency><groupId>org.testcontainers</groupId><artifactId>testcontainers-junit-jupiter</artifactId><scope>test</scope></dependency>
	<dependency><groupId>org.testcontainers</groupId><artifactId>testcontainers-postgresql</artifactId><scope>test</scope></dependency>
	<dependency><groupId>org.postgresql</groupId><artifactId>postgresql</artifactId><scope>test</scope></dependency>
</dependencies>
```

**写法 A：SpringBootTest 使用真实 service，MockMvc 仍不是网络请求。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex15-a/src/test/java/Ex15ATest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
@SpringBootTest(classes=Ex15ATest.App.class) @AutoConfigureMockMvc
public class Ex15ATest {
	static class Service { String name() { return "real"; } }
	@RestController static class Api { final Service s; Api(Service s) { this.s=s; } @GetMapping("/name") String name() { return s.name(); } }
	@SpringBootConfiguration @EnableAutoConfiguration static class App {
		@Bean Service service() { return new Service(); } @Bean Api api(Service s) { return new Api(s); }
	}
	@Autowired MockMvc mvc;
	@Test void fullContext() throws Exception { mvc.perform(get("/name")).andExpect(content().string("real")); }
}
```

**写法 B：WebMvcTest + MockitoBean，验证 HTTP 契约而非 service 实现。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex15-b/src/test/java/Ex15BTest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
@WebMvcTest(controllers=Ex15BTest.Api.class) @ContextConfiguration(classes=Ex15BTest.App.class)
public class Ex15BTest {
	static class Service { String name() { return "real"; } }
	@RestController static class Api { final Service s; Api(Service s) { this.s=s; } @GetMapping("/name") String name() { return s.name(); } }
	@SpringBootConfiguration @Import(Api.class) static class App {}
	@MockitoBean Service service; @Autowired MockMvc mvc;
	@Test void slice() throws Exception {
		when(service.name()).thenReturn("mock"); mvc.perform(get("/name")).andExpect(content().string("mock")); verify(service).name();
	}
}
```

**写法 C：ServiceConnection 提供真实 PostgreSQL 连接详情。** 不使用固定宿主端口，也不拿 H2 证明 PostgreSQL 行为。

```java
// Spring Boot 4.2.1 / Java 17+ | ex15-c/src/test/java/Ex15CTest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.assertThat;
@SpringBootTest(classes=Ex15CTest.App.class,webEnvironment=SpringBootTest.WebEnvironment.NONE)
@Testcontainers(disabledWithoutDocker=true)
public class Ex15CTest {
	@Container @ServiceConnection static PostgreSQLContainer postgres=new PostgreSQLContainer("postgres:17.7");
	@SpringBootConfiguration @EnableAutoConfiguration static class App {}
	@Autowired JdbcTemplate db;
	@Test void realDatabase() {
		assertThat(db.queryForObject("select 1",Integer.class)).isEqualTo(1);
		assertThat(db.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName())).isEqualTo("PostgreSQL");
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 全上下文，真实 service，模拟 HTTP | 启动成本/缓存上下文占内存 | 少量关键集成边界 | 本工程 4.2.1 / 17 |
| B | MVC 切片，service 是 mock | 较轻，但遗漏跨层装配 | 大量 HTTP/错误契约测试 | 本工程 4.2.1 / 17 |
| C | 真实数据库协议与方言 | Docker/拉镜像/启动成本 | 数据库特有语义不可只靠 H2 | 本工程 4.2.1 / 17 |
| 例 08 | JPA 切片，通常测试事务回滚 | 快于全应用，仍有 ORM 启动 | SQL 形状与持久化边界 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. SpringBootTest 选择 Boot 引导和 WebEnvironment；MOCK、RANDOM_PORT、NONE 的边界不同。真实端口下请求在服务器线程执行，测试线程事务通常不会包住该请求。
2. 切片用类型排除过滤与有限自动配置构造上下文；显式 Import/Bean 定义可能穿透预期切片隔离。只有一个“测试能启动”断言不足以证明装配边界正确。
3. MockitoBean 是 Framework 的 Bean override 支持；Boot 3.4 已弃用 MockBean，4.x 应迁移到 MockitoBean 等当前 API，而不是继续引用旧测试包。
4. DataJpaTest 默认事务回滚与嵌入式数据库替换可能掩盖生产边界。需要观察提交后的异常/并发或使用真实数据库时显式改变配置，并隔离清理数据。
5. Testcontainers 连接详情通常覆盖普通连接属性，生命周期由测试框架/Boot 集成协调；它不等于生产拓扑。并行测试、共享容器、schema 初始化与清理都需协议，skip 必须单列。

### 5. 常见追问与参考回答

**追问 1：所有测试都用 SpringBootTest 是否更保险？**

回答：覆盖装配更广，但慢、定位差，还可能所有测试复用同一个错误 mock。按纯单元、切片、关键集成和端到端分层，不以启动范围代替断言质量。

**追问 2：为什么 RANDOM_PORT 测试加 Transactional 也没回滚服务器写入？**

回答：请求处理在其他线程，服务器事务不属于测试线程。显式清理、独立数据库/schema 或重建数据，不依赖测试注解跨线程回滚。

**追问 3：什么时候使用 DirtiesContext？**

回答：确实修改不可恢复的上下文状态时使用；大量使用会破坏缓存、增加时间。优先清理业务数据和隔离可变状态，避免测试之间污染。

**追问 4：容器测试能证明线上执行计划吗？**

回答：能接近方言/协议和数据库版本，但数据规模、统计信息、索引、参数和硬件仍不同。执行计划与压力测试要另外构造。

### 6. 常见误区 / 生产事故坑点

**故障模型**：MVC 切片把支付 service mock 成成功，JPA 切片又自动回滚，组合测试从没经历真实提交；线上唯一键冲突发生在提交阶段却没有错误映射。修复为保留切片契约测试，再补真实提交/数据库约束与异常路径集成测试，不能只扩大 context 而不改变断言。

<a id="example-16"></a>
## 16. 校验与国际化：入口、分组、自定义约束与消息（热度：中）

### 1. 标题与定位

考察校验在哪个边界生效、失败如何表达，而不是认为 Valid 覆盖所有业务规则。本例区分请求对象约束、校验组和自定义字段规则；唯一性仍由数据库约束保证。

### 2. 典型代码示例

A–C 添加 validation 与 MVC；B/C 不启动 Web。资源文件是 C 工程的一部分。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex16-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc</artifactId></dependency>
</dependencies>
```

**写法 A：Valid 触发请求体校验，错误请求返回 400。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex16-a/src/test/java/Ex16ATest.java
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
public class Ex16ATest {
	record Create(@NotBlank String name) {}
	@RestController static class Api { @PostMapping("/users") String create(@Valid @RequestBody Create in) { return in.name(); } }
	@Test void requestValidation() throws Exception {
		var mvc=MockMvcBuilders.standaloneSetup(new Api()).build();
		mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}")).andExpect(status().isBadRequest());
		mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Ada\"}")).andExpect(status().isOk());
	}
}
```

**写法 B：组是显式约束集合，不自动包含 Default。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex16-b/src/test/java/Ex16BTest.java
import jakarta.validation.Validation;
import jakarta.validation.constraints.*;
import jakarta.validation.groups.Default;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex16BTest {
	interface Create {} interface Update {}
	record User(@NotNull(groups=Update.class) Long id,
		@NotBlank(groups={Default.class,Create.class,Update.class}) String name) {}
	@Test void groups() {
		try (var factory=Validation.buildDefaultValidatorFactory()) {
			var v=factory.getValidator(); var u=new User(null,"Ada");
			assertThat(v.validate(u,Create.class)).isEmpty(); assertThat(v.validate(u,Update.class)).hasSize(1);
			assertThat(v.validate(new User(1L,""),Default.class)).hasSize(1);
		}
	}
}
```

**写法 C：ConstraintValidator + MessageSource，由当前 Locale 选择消息。** 自定义 validator 无共享可变业务状态。

```java
// Spring Boot 4.2.1 / Java 17+ | ex16-c/src/test/java/Ex16CTest.java
import java.lang.annotation.*;
import java.util.Locale;
import jakarta.validation.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex16CTest {
	@Target({ElementType.FIELD,ElementType.PARAMETER,ElementType.TYPE_USE}) @Retention(RetentionPolicy.RUNTIME)
	@Constraint(validatedBy=SkuValidator.class) public @interface ValidSku {
		String message() default "{sku.invalid}"; Class<?>[] groups() default {}; Class<? extends Payload>[] payload() default {};
	}
	public static class SkuValidator implements ConstraintValidator<ValidSku,String> {
		public boolean isValid(String value,ConstraintValidatorContext c) { return value==null || value.matches("[A-Z]{3}-[0-9]{3}"); }
	}
	record Item(@ValidSku String sku) {}
	@Test void localizedConstraint() {
		var messages=new ResourceBundleMessageSource(); messages.setBasename("validationmessages"); messages.setDefaultEncoding("UTF-8");
		var validator=new LocalValidatorFactoryBean(); validator.setValidationMessageSource(messages); validator.afterPropertiesSet();
		try {
			LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
			assertThat(validator.validate(new Item("bad"))).extracting(ConstraintViolation::getMessage).containsExactly("SKU 格式无效");
		} finally { LocaleContextHolder.resetLocaleContext(); validator.destroy(); }
	}
}
```

```properties
# Spring Boot 4.2.1 / Java 17+ | ex16-c/src/test/resources/validationmessages.properties
sku.invalid=Invalid SKU
```

```properties
# Spring Boot 4.2.1 / Java 17+ | ex16-c/src/test/resources/validationmessages_zh_CN.properties
sku.invalid=SKU 格式无效
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | MVC 参数解析触发对象校验 | 约束数量、正则与消息插值有成本 | 入参结构规则放入口 | 本工程 4.2.1 / 17 |
| B | 指定组改变约束集合 | 组序列可提前停止，非随意顺序 | 创建/更新可用，但避免巨大 DTO | 本工程 4.2.1 / 17 |
| C | 自定义字段语义与本地化 | validator 可能复用并发调用 | 无状态规则，消息不用敏感输入 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. Valid 主要标记级联校验，不是所有方法上的自动拦截开关；MVC 参数解析、方法校验代理、显式 Validator 调用是不同入口。Validated 可选组并参与方法校验配置。
2. Spring 的 `org.springframework.validation.Validator` 与 Jakarta Bean Validation 的 Validator/ConstraintValidator 不是同一接口；LocalValidatorFactoryBean 适配两套能力。复杂跨字段规则可用类级约束或 Spring Validator。
3. ConstraintValidator 可被 provider 缓存/复用，别把请求状态写进实例字段；空值策略应与 NotNull 组合，不能用格式校验隐含所有业务必填规则。
4. Framework 6.1+ 的 MVC 原生方法校验与基于类级 Validated 的 AOP 校验有不同异常类型/适用路径；处理 MethodArgumentNotValidException 与 HandlerMethodValidationException 时应明确场景。4.x 仍需核对入口，不统一归为某一个异常。
5. MessageSource、LocaleResolver/LocaleContextHolder、Bean Validation 插值各有职责；Boot 消息自动配置通常要求基础资源存在。Jakarta 校验包是 3.x 已有变化，4.x 不应再使用 javax.validation。

### 5. 常见追问与参考回答

**追问 1：Valid 能防止重复用户名吗？**

回答：不能替代数据库唯一键。预查有竞态；约束防并发重复，再把提交/SQL 异常映射成业务冲突。

**追问 2：为什么内部调用方法没有校验？**

回答：可能根本没配置方法校验，也可能常规代理被自调用绕过。区分 MVC 原生参数校验与 service 方法代理，并对真实入口断言。

**追问 3：组校验为什么漏掉普通 NotBlank？**

回答：指定组不自动执行 Default。明确 groups、继承或 GroupSequence；不凭 DTO 上“有注解”判断实际约束集合。

**追问 4：能否在 validator 里查远程黑名单？**

回答：技术上可集成，但会把延迟、超时、失败与重试隐藏进校验。外部可变业务规则通常更适合显式领域服务，保留可观测和降级边界。

### 6. 常见误区 / 生产事故坑点

**故障模型**：更新接口只执行 Update 组，原来的 NotBlank 仅属于 Default，空名称被接受；错误处理又把 rejectedValue 原样输出，泄漏输入内容。修复为 B 的明确组集合及组矩阵测试，并用稳定错误码/字段名、本地化消息和脱敏策略。

<a id="example-17"></a>
## 17. 序列化：Jackson、消息转换与内容协商（热度：中）

### 1. 标题与定位

考察 API 兼容与数据披露边界，不把“对象能转 JSON”当完整接口契约。本例使用 Boot 4 默认主线 Jackson 3；Jackson annotations 仍在 `com.fasterxml.jackson.annotation`。

### 2. 典型代码示例

A–C 增加 MVC 及测试模块。A 使用 Boot 自动配置的 mapper，B/C 分别隔离 Jackson 和 MVC 转换机制。

```xml
<!-- Spring Boot 4.2.1 / Java 17+ | templates/ex17-dependencies.xml -->
<dependencies>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc</artifactId></dependency>
	<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc-test</artifactId><scope>test</scope></dependency>
</dependencies>
```

**写法 A：JsonMapperBuilderCustomizer 定制 Boot mapper。** 不另建一个没人使用的 ObjectMapper。

```java
// Spring Boot 4.2.1 / Java 17+ | ex17-a/src/test/java/Ex17ATest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;
@SpringBootTest(classes=Ex17ATest.App.class,webEnvironment=SpringBootTest.WebEnvironment.NONE)
public class Ex17ATest {
	record User(String displayName) {}
	@SpringBootConfiguration @EnableAutoConfiguration static class App {
		@Bean JsonMapperBuilderCustomizer snakeCase() { return b -> b.propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE); }
	}
	@Autowired JsonMapper mapper;
	@Test void configuredMapper() { assertThat(mapper.writeValueAsString(new User("Ada"))).contains("\"display_name\":\"Ada\""); }
}
```

**写法 B：公开 DTO 排除 token，显式选择严格未知字段策略。** 避免拿数据库实体作为安全边界。

```java
// Spring Boot 4.2.1 / Java 17+ | ex17-b/src/test/java/Ex17BTest.java
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex17BTest {
	record PublicUser(String name,@JsonIgnore String token) {}
	record Input(String name) {}
	@Test void serializationBoundary() {
		var mapper=JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
		assertThat(mapper.writeValueAsString(new PublicUser("Ada","secret"))).contains("Ada").doesNotContain("secret","token");
		assertThrows(JacksonException.class, () -> mapper.readValue("{\"name\":\"Ada\",\"extra\":1}",Input.class));
	}
}
```

**写法 C：Accept 与 converter 决定响应，覆盖默认列表可导致 500。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex17-c/src/test/java/Ex17CTest.java
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
public class Ex17CTest {
	record User(String displayName) {}
	@RestController static class Api { @GetMapping(value="/user",produces=MediaType.APPLICATION_JSON_VALUE) User user() { return new User("Ada"); } }
	@Test void negotiation() throws Exception {
		var mvc=MockMvcBuilders.standaloneSetup(new Api()).build();
		mvc.perform(get("/user").accept(MediaType.APPLICATION_JSON)).andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Ada"));
		mvc.perform(get("/user").accept(MediaType.APPLICATION_XML)).andExpect(status().isNotAcceptable());
		var broken=MockMvcBuilders.standaloneSetup(new Api()).setMessageConverters(new StringHttpMessageConverter(StandardCharsets.UTF_8)).build();
		broken.perform(get("/user").accept(MediaType.APPLICATION_JSON)).andExpect(status().isInternalServerError());
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 定制 Boot 实际管理的 mapper | 元数据缓存与 mapper 复用 | 保持统一协议，评估命名变更兼容性 | 本工程 4.2.1 / 17 |
| B | DTO 披露与输入策略显式 | 大对象图/多态解析有成本和攻击面 | 按 API 版本选择严格/宽容 | 本工程 4.2.1 / 17 |
| C | handler 匹配与 converter 写出是不同阶段 | JSON 编码、缓冲、响应大小 | 保留需要的默认转换器 | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. 返回值处理器结合可接受 media types、produces、值类型与 converter 能力写出响应。转换不是简单调用某个全局 mapper；String 返回体也可能走不同转换路径。
2. Boot 装配 mapper、modules 和相应 converter，用户完全替换 Bean/列表可能使默认装配回退。优先 customizer 或扩展已有转换器，而非无条件覆盖整个列表。
3. Jackson 3 主包/group 迁到 `tools.jackson`，但 annotations 保持旧命名空间；Mapper 更强调 builder/不可变配置。Boot 4 的 JsonMapperBuilderCustomizer 不是旧 Jackson2ObjectMapperBuilderCustomizer 的同包同名替代。
4. 迁移要核对日期时间、空值、未知字段、modules 和异常类型。B 显式设置策略，避免把某版默认猜成永久规范。Jackson 2 兼容支持存在不等于默认两套 mapper 自动混用。
5. 实体序列化可触发懒加载、循环图和泄漏；default typing/任意多态类型加载要严控。Java Serializable、JSON DTO 与 Native Image 反射元数据不是一件事。

### 5. 常见追问与参考回答

**追问 1：定义了 ObjectMapper 为什么 HTTP JSON 没变化？**

回答：核对实际 converter 使用哪个 mapper、Jackson 主版本与回退条件。Boot 4 主线是 tools Jackson 3；旧版 mapper 可能属于另一套集成。

**追问 2：未知字段应该拒绝还是忽略？**

回答：取决于兼容与安全语义。严格适合发现误拼；宽容适合向前兼容读取，仍要验证关键字段，不绝对化。

**追问 3：String 与 DTO 为什么 Content-Type 不同？**

回答：返回值类型、converter 能力以及 produces/Accept 约束不同。不要手工拼 JSON 绕过统一 mapper 与错误协议。

**追问 4：JsonIgnore 足够防泄漏吗？**

回答：只覆盖当前模型。日志、其他 endpoint 和 projection 另有路径；公开 DTO、敏感数据最小化与契约测试更稳妥。

### 6. 常见误区 / 生产事故坑点

**故障模型**：迁移后仍注册 Jackson 2 customizer，脱敏未作用于默认 Jackson 3 converter；另一个修改覆盖 converter 列表，DTO 接口全部 500。修复为 A 的当前 customizer、B 的公开 DTO 与 C 的协议矩阵测试，而非只测试手工 new 的 mapper。

<a id="example-18"></a>
## 18. 外部配置：加载优先级、Config Data 与配置中心（热度：中）

### 1. 标题与定位

考察配置来源、可追溯性与启动契约。本例使用 Boot 自带 Config Data，配置中心仅讨论接入边界，不虚构未经兼容核对的 Spring Cloud release train。

### 2. 典型代码示例

**写法 A：命令行覆盖文件，文件覆盖 defaultProperties。** 公共底座即可。

```java
// Spring Boot 4.2.1 / Java 17+ | ex18-a/src/test/java/Ex18ATest.java
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.*;
import org.springframework.context.annotation.Configuration;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex18ATest {
	@Configuration(proxyBeanMethods=false) static class App {}
	SpringApplication app(boolean commandLine) {
		var a=new SpringApplication(App.class); a.setWebApplicationType(WebApplicationType.NONE);
		a.setDefaultProperties(Map.of("pricing.limit","1")); a.setAddCommandLineProperties(commandLine); return a;
	}
	@Test void sourcePrecedence() {
		try (var c=app(true).run("--pricing.limit=9","--spring.main.banner-mode=off")) { assertThat(c.getEnvironment().getProperty("pricing.limit")).isEqualTo("9"); }
		try (var c=app(false).run("--pricing.limit=9")) { assertThat(c.getEnvironment().getProperty("pricing.limit")).isEqualTo("2"); }
	}
}
```

```properties
# Spring Boot 4.2.1 / Java 17+ | ex18-a/src/test/resources/application.properties
pricing.limit=2
```

**写法 B：模拟系统属性覆盖环境变量，不污染宿主进程。** 此处只操作 Environment，不声称执行了 Config Data。

```java
// Spring Boot 4.2.1 / Java 17+ | ex18-b/src/test/java/Ex18BTest.java
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex18BTest {
	@Test void explicitPropertySources() {
		var env=new StandardEnvironment();
		env.getPropertySources().addFirst(new SystemEnvironmentPropertySource("simulated-env",Map.of("PRICING_LIMIT","3")));
		env.getPropertySources().addFirst(new MapPropertySource("simulated-system",Map.of("pricing.limit","4")));
		assertThat(env.getProperty("pricing.limit",Integer.class)).isEqualTo(4);
	}
}
```

**写法 C：imported 配置覆盖导入文档；必需位置缺失时 fail fast。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex18-c/src/test/java/Ex18CTest.java
import org.junit.jupiter.api.Test;
import org.springframework.boot.*;
import org.springframework.context.annotation.Configuration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex18CTest {
	@Configuration(proxyBeanMethods=false) static class App {}
	SpringApplication app() { var a=new SpringApplication(App.class); a.setWebApplicationType(WebApplicationType.NONE); return a; }
	@Test void importsAndRequiredLocation() {
		try (var c=app().run("--spring.main.banner-mode=off")) { assertThat(c.getEnvironment().getProperty("pricing.limit")).isEqualTo("7"); }
		assertThrows(Exception.class, () -> app().run("--spring.config.location=classpath:required-but-missing.properties"));
	}
}
```

```properties
# Spring Boot 4.2.1 / Java 17+ | ex18-c/src/test/resources/application.properties
pricing.limit=2
spring.config.import=classpath:pricing.properties
```

```properties
# Spring Boot 4.2.1 / Java 17+ | ex18-c/src/test/resources/pricing.properties
pricing.limit=7
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 命令行可盖过文件 | 启动解析，不是热更新 | 来源/启动参数纳入审计 | 本工程 4.2.1 / 17 |
| B | PropertySource 次序控制查找 | 热循环反复查配置有成本 | 测试不改 System.setProperty | 本工程 4.2.1 / 17 |
| C | import 与必需/optional 位置不同 | 远程加载增加启动延迟与依赖 | 关键配置 fail fast | 本工程 4.2.1 / 17 |

**生产常用来源由低到高**（后者覆盖前者，不是文件扫描时间顺序）：

| 层级 | 来源 | 注意点 |
| --- | --- | --- |
| 1 | SpringApplication defaultProperties | 兜底，不盖过文件 |
| 2 | 配置类 PropertySource | refresh 时加入，部分早期参数已处理 |
| 3 | Config Data 文件/import | 包内/包外、profile、location group 另有内部顺序 |
| 4 | RandomValuePropertySource | 仅 random.*，不用于持久稳定业务 ID |
| 5 | OS 环境变量 | 规范名称映射见例 07 |
| 6 | JVM system properties | 高于环境变量，检查启动器注入 |
| 7 | JNDI、ServletContext、ServletConfig 参数 | 只在相应环境存在，三者亦有先后 |
| 8 | SPRING_APPLICATION_JSON | null 通常不能盖掉低层值 |
| 9 | 命令行参数 | 可关闭命令行属性加入 |

测试注解、动态测试属性及 Devtools 还有专门优先级，不是生产配置策略。`@DynamicPropertySource` 与 `@TestPropertySource` 按 TestContext 契约核对，别凭方法调用时间推断。

### 4. 底层原理

1. Config Data EnvironmentPostProcessor 早期处理 location、profile 和 import，随后 Binder 绑定有效值。配置“加载了”与“生效了”不同，需检查 origin 及更高来源。
2. location 替换默认位置，additional-location 添加位置；import 通常优先于声明它的文档。多个位置组、profile 和多文档 YAML 会改变内部覆盖，不能缩成“最后一个文件获胜”。
3. Config Data 自 Boot 2.4 引入，3.x/4.x 延续；配置中心协议不是核心默认支持的任意 URL。`configserver:` 等需兼容客户端，旧 bootstrap 行为不当当前默认。
4. optional 允许特定加载缺失，不提供字段完整性、刷新或事务一致性。远程配置需超时、认证、脱敏、缓存与失败策略；关键安全配置缺失不能自动放开。
5. 更新来源不等于所有现有 Bean 自动重绑；不可变快照、客户端重建和全实例一致性需协议，且应有校验、灰度及回滚。

### 5. 常见追问与参考回答

**追问 1：改 application.yml 为什么无效？**

回答：查 Profile、包外文件、环境变量/JVM/命令行覆盖、location 替换与远程来源，再查绑定。先找最终 origin，不反复移动文件试运气。

**追问 2：PropertySource 能修改日志初始化参数吗？**

回答：配置类加入时可能已晚。使用正确早期来源/扩展点，并核对具体初始化时机；不是所有 Environment 值都能追溯改变已发生的阶段。

**追问 3：配置中心挂了应启动失败吗？**

回答：取决于重要性和已验证快照。安全规则/关键路由宜 fail closed；非关键可有明确兜底，不能把 optional 当无风险开关。

**追问 4：如何更新相互依赖的一组配置？**

回答：版本化不可变快照、先校验后原子替换，再协调客户端重建。逐字段更新会暴露非法中间状态。

### 6. 常见误区 / 生产事故坑点

**故障模型**：改包内连接池配置后重启，部署脚本仍用命令行注入旧值，高峰继续超限。A 复现优先级。修复为来源审计、脱敏 origin 与有效配置快照，并清理遗留高优先级参数；不能只检查 jar。

<a id="example-19"></a>
## 19. AOT / Native Image：闭世界、反射与代理（热度：中）

### 1. 标题与定位

考察闭世界约束与收益代价，不把原生编译等同“Java 更快”。A–C 在 JVM 验证 hints 与访问模型；D 是可供 AOT/native 构建的应用，原生编译需要额外 GraalVM 工具链。

### 2. 典型代码示例

**写法 A：声明自有反射构造器需求。** 公共底座提供 hints；谓词只验证元数据，不证明 native 运行。

```java
// Spring Boot 4.2.1 / Java 17+ | ex19-a/src/test/java/Ex19ATest.java
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.*;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex19ATest {
	public static class Payload { final String value; private Payload(String v) { value=v; } public String value() { return value; } }
	public static class Hints implements RuntimeHintsRegistrar {
		public void registerHints(RuntimeHints h,ClassLoader loader) { h.reflection().registerType(Payload.class,MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,MemberCategory.INVOKE_PUBLIC_METHODS); }
	}
	@Configuration(proxyBeanMethods=false) @ImportRuntimeHints(Hints.class) static class Config {}
	@Test void reflectionMetadata() throws Exception {
		var h=new RuntimeHints(); new Hints().registerHints(h,getClass().getClassLoader());
		assertThat(RuntimeHintsPredicates.reflection().onType(Payload.class).test(h)).isTrue();
		var constructor=Payload.class.getDeclaredConstructor(String.class); constructor.setAccessible(true);
		assertThat(constructor.newInstance("ok").value()).isEqualTo("ok");
	}
}
```

**写法 B：JDK 代理需要已知接口组合。** Spring AOP 代理可能还含 SpringProxy/Advised 等，不能照抄这里的组合。

```java
// Spring Boot 4.2.1 / Java 17+ | ex19-b/src/test/java/Ex19BTest.java
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex19BTest {
	public interface Api { String run(); }
	@Test void knownProxyShape() {
		var h=new RuntimeHints(); h.proxies().registerJdkProxy(Api.class);
		assertThat(RuntimeHintsPredicates.proxies().forInterfaces(Api.class).test(h)).isTrue();
		var p=(Api) Proxy.newProxyInstance(Api.class.getClassLoader(),new Class<?>[]{Api.class},(proxy,method,args) -> "ok");
		assertThat(p.run()).isEqualTo("ok");
	}
}
```

**写法 C：classpath 资源也属于可达性元数据。** 不用开发者绝对路径读取配置。

```java
// Spring Boot 4.2.1 / Java 17+ | ex19-c/src/test/java/Ex19CTest.java
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex19CTest {
	@Test void resourceMetadata() throws Exception {
		var h=new RuntimeHints(); h.resources().registerPattern("pricing/*.properties");
		assertThat(RuntimeHintsPredicates.resource().forResource("pricing/default.properties").test(h)).isTrue();
		try (var in=getClass().getClassLoader().getResourceAsStream("pricing/default.properties")) {
			assertThat(in).isNotNull(); var props=new Properties(); props.load(in); assertThat(props.getProperty("limit")).isEqualTo("7");
		}
	}
}
```

```properties
# Spring Boot 4.2.1 / Java 17+ | ex19-c/src/test/resources/pricing/default.properties
limit=7
```

**写法 D：可构建应用固定 AOT 的 prod Bean 图，普通 JVM 测试单列。** main、测试与插件配置属于同一个实验。

```java
// Spring Boot 4.2.1 / Java 17+（JVM）；Native 工具链 25+ | ex19-d/src/main/java/interview/boot/ex19d/Ex19DApp.java
package interview.boot.ex19d;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.*;
@SpringBootApplication
public class Ex19DApp {
	public record Gateway(String name) {}
	@Bean @Profile("prod") Gateway production() { return new Gateway("prod"); }
	@Bean @Profile("!prod") Gateway local() { return new Gateway("local"); }
	@Bean CommandLineRunner report(Gateway g) { return args -> System.out.println("gateway="+g.name()); }
	public static void main(String[] args) { SpringApplication.run(Ex19DApp.class,args); }
}
```

```java
// Spring Boot 4.2.1 / Java 17+ | ex19-d/src/test/java/interview/boot/ex19d/Ex19DTest.java
package interview.boot.ex19d;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.assertj.core.api.Assertions.assertThat;
@SpringBootTest(classes=Ex19DApp.class,webEnvironment=SpringBootTest.WebEnvironment.NONE,properties="spring.profiles.active=prod")
public class Ex19DTest {
	@Autowired Ex19DApp.Gateway gateway;
	@Test void jvmTopology() { assertThat(gateway.name()).isEqualTo("prod"); }
}
```

将 `<build>` 加入 D 的底座 POM。Boot parent 的 native profile 提供构建协作；`profiles` 是 process-aot 参数，没有对应的通用 `spring-boot.aot.profiles` 属性，不编造它。

```xml
<!-- Spring Boot 4.2.1 / Java 17+（JVM）；Native 工具链 25+ | ex19-d/pom-native.fragment.xml -->
<build>
	<plugins>
		<plugin>
			<groupId>org.springframework.boot</groupId><artifactId>spring-boot-maven-plugin</artifactId>
			<configuration><mainClass>interview.boot.ex19d.Ex19DApp</mainClass><profiles><profile>prod</profile></profiles></configuration>
		</plugin>
		<plugin><groupId>org.graalvm.buildtools</groupId><artifactId>native-maven-plugin</artifactId></plugin>
	</plugins>
</build>
```

```bash
# Spring Boot 4.2.1 / Java 25+（GraalVM） | commands/native-ex19-d.sh
cd ex19-d
mvn -DskipTests compile spring-boot:process-aot
mvn -Pnative -DskipTests native:compile
./target/ex19-d
# 期望 gateway=prod；Native 两步待具备工具链后实测。
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 声明反射成员可达性 | hints 过宽增加体积/攻击面 | 最小元数据，测真实访问 | 本工程 4.2.1 / 17 |
| B | 接口组合构建期可知 | 运行时新类型生成受限 | 插件协议需稳定 | 本工程 4.2.1 / 17 |
| C | 资源需包含于镜像 | 资源增加大小，勿打包秘密 | 最小 pattern 与相对路径 | 本工程 4.2.1 / 17 |
| D | Bean 拓扑由构建期条件决定 | 编译时间、峰值内存、平台制品成本 | 启动/驻留内存敏感时评估 | 4.2.1 / JVM 17，GraalVM 25+ |

### 4. 底层原理

1. Spring AOT 分析 Bean 定义，生成实例供应、注入与代理代码及 RuntimeHints；Native Image 再做闭世界分析与编译。这两步不是同一工具，也不是 JVM 测试的自动结果。
2. 反射、resources、JDK proxy、JNI 等需可知元数据；任意运行时 classpath 扫描/下载新字节码不符合普通闭世界模型。hints 描述受支持的访问，不能把所有不支持特性变成支持。
3. build-time 条件/Profile 固定 Bean 拓扑；运行时仍可读许多配置值，但换 active Profile 不会恢复构建时被排除的 Bean。动态租户数据与动态 Bean 类型须分开。
4. 构建期/运行期初始化影响随机数、时间、线程、连接与机器环境；带外部副作用的初始化不能随意提前。Tracing agent 仅收集走过路径，需裁剪测试框架噪音并补未走分支。
5. Boot 3 已有正式 AOT/native 主线；Boot 4 需更新 GraalVM 和第三方 reachability metadata。启动/内存可能获益，吞吐、构建及调试成本仍需测量，不宣称所有服务更快。

### 5. 常见追问与参考回答

**追问 1：JVM 测试通过为什么 native 反射失败？**

回答：JVM 元数据可用不代表镜像保留了成员。检查访问路径/hints，补最小元数据，再测原生制品。

**追问 2：AOT 后还能使用 CGLIB 吗？**

回答：受支持的 Spring 代理可在 AOT 生成/处理；任意运行时新类型生成是另一件事。区分框架已知代理与动态插件。

**追问 3：运行时能改数据库 URL 吗？**

回答：许多属性可运行时读取，但连接 Bean 拓扑/条件可能固定。值变化与恢复被排除 Bean 不同。

**追问 4：什么时候不值得 native？**

回答：长驻高吞吐且启动不敏感、动态扩展强、第三方适配复杂或平台构建成本高时，比较全生命周期成本，而非只看冷启动。

### 6. 常见误区 / 生产事故坑点

**故障模型**：local Profile 构建后部署设置 prod，期望出现 prod Gateway，镜像却没有定义；首次反射加载策略类又失败。根因分别是固定拓扑与缺 hints。按 D 固定构建条件、A/B/C 声明访问，并以原生制品覆盖关键路径，不能只做 JVM 测试。

<a id="example-20"></a>
## 20. 多上下文：父子容器、懒加载与启动优化（热度：中）

### 1. 标题与定位

考察共享域与隔离域，不把多模块打包、微服务、父子容器当同一概念。本例是 Framework 父子上下文；独立微服务/JVM 没有这种进程内父 Bean 可见性。

### 2. 典型代码示例

**写法 A：子可见父，父看不到子；关闭子不关闭父。** 公共底座即可。

```java
// Spring Boot 4.2.1 / Java 17+ | ex20-a/src/test/java/Ex20ATest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex20ATest {
	record Gateway(String name) {} record Feature(Gateway gateway) {}
	@Configuration(proxyBeanMethods=false) static class Shared { @Bean Gateway gateway() { return new Gateway("shared"); } }
	@Configuration(proxyBeanMethods=false) static class Local { @Bean Feature feature(Gateway g) { return new Feature(g); } }
	@Test void visibilityAndOwnership() {
		try (var parent=new AnnotationConfigApplicationContext(Shared.class)) {
			try (var child=new AnnotationConfigApplicationContext()) {
				child.setParent(parent); child.register(Local.class); child.refresh();
				assertThat(child.getBean(Feature.class).gateway()).isSameAs(parent.getBean(Gateway.class));
				assertThrows(NoSuchBeanDefinitionException.class, () -> parent.getBean(Feature.class));
			}
			assertThat(parent.isActive()).isTrue();
		}
	}
}
```

**写法 B：子定义遮蔽父同名 Bean，不是同容器 overriding。**

```java
// Spring Boot 4.2.1 / Java 17+ | ex20-b/src/test/java/Ex20BTest.java
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import static org.assertj.core.api.Assertions.assertThat;
public class Ex20BTest {
	@Test void shadowing() {
		try (var parent=new AnnotationConfigApplicationContext()) {
			parent.registerBean("region",String.class,() -> "parent"); parent.refresh();
			try (var child=new AnnotationConfigApplicationContext()) {
				child.setParent(parent); child.registerBean("region",String.class,() -> "child"); child.refresh();
				assertThat(child.getBean("region")).isEqualTo("child"); assertThat(parent.getBean("region")).isEqualTo("parent");
				assertThat(child.getBeansOfType(String.class)).containsOnlyKeys("region");
			}
		}
	}
}
```

**写法 C（反例）：Lazy 推迟失败，启动成功不证明首请求成功。** provider 避免提前解析。

```java
// Spring Boot 4.2.1 / Java 17+ | ex20-c/src/test/java/Ex20CTest.java
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.*;
import org.springframework.context.annotation.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
public class Ex20CTest {
	static class Critical {}
	record Front(ObjectProvider<Critical> critical) { void handle() { critical.getObject(); } }
	@Configuration(proxyBeanMethods=false) static class Config {
		@Bean @Lazy Critical critical() { throw new IllegalStateException("missing credentials"); }
		@Bean Front front(ObjectProvider<Critical> c) { return new Front(c); }
	}
	@Test void lateFailure() {
		try (var c=new AnnotationConfigApplicationContext(Config.class)) {
			assertThat(c.getBeanFactory().containsSingleton("critical")).isFalse();
			assertThrows(BeanCreationException.class,c.getBean(Front.class)::handle);
		}
	}
}
```

### 3. 对比分析表

| 写法 | 行为/边界差异 | 性能与资源代价 | 可读性与工程选择 | 最低 Boot/Java 要求 |
| --- | --- | --- | --- | --- |
| A | 父共享、子局部 | 共享实例需并发/生命周期协议 | 真正需要共享隔离才引入层次 | 本工程 4.2.1 / 17 |
| B | 子遮蔽父，类型枚举通常局部 | 重复基础设施可能双倍资源 | 命名/诊断标识 context | 本工程 4.2.1 / 17 |
| C | 首用才创建并失败 | 短启动换首用延迟/风险 | 关键路径预热，勿盲开 Lazy | 本工程 4.2.1 / 17 |

### 4. 底层原理

1. HierarchicalBeanFactory 查找可向父回退，父不反查子；本地类型枚举与 BeanFactoryUtils 祖先聚合不同。父子遮蔽与同一 factory 替换定义是不同边界。
2. BPP、工厂后处理器、自动代理器按所属 factory 工作，父里有一个不等于会处理子 Bean；父创建的业务 Bean 也不会被子新增切面追溯增强。
3. 子事件可向上传播，父监听器需识别来源；重复注册可能处理两次。关闭顺序与共享连接池归属要管理，不能子关闭就销毁父资源。
4. Maven 多模块仅是构建边界，一个扫描范围仍可进同一上下文；微服务通常是进程/部署隔离。Boot 独立管理端口的上下文安排是版本/部署相关实现，不等价于任意微服务父容器。
5. Lazy 改变时机，不消除依赖、类加载或失败；非懒依赖仍可提前创建它。先诊断依赖、扫描和初始化热点，4.x 模块化可缩依赖面但不自动优化所有应用。

### 5. 常见追问与参考回答

**追问 1：父切面为何不增强子 Bean？**

回答：自动代理器是所属 factory 的基础设施。确认子是否有配置；父能查到 Aspect Bean 不证明所有子都处理。

**追问 2：子再定义连接池会怎样？**

回答：可能遮蔽父池并产生第二套资源；不同名字还可能候选歧义。明确数据源/manager 身份与关闭归属，观察总连接数。

**追问 3：全局 Lazy 能降低内存吗？**

回答：推迟未使用对象创建，使用后仍有成本，并把失败/延迟推给首请求。需要使用分布与首用 SLO，不只看启动 RSS。

**追问 4：如何证明模块隔离？**

回答：测试本地定义、父回退、代理基础设施、事件与资源关闭；需要故障/安全隔离时还要看进程、classloader、网络及部署边界。

### 6. 常见误区 / 生产事故坑点

**故障模型**：数据源与事务自动代理只放父，子 service 的 Transactional 未增强；Lazy 又推迟到第一笔订单才暴露。修复为各 factory 明确基础设施与数据源/manager 归属，并对关键路径预热及真实副作用断言，不能只验证父子启动成功。

---

<a id="answer-framework"></a>
## 最后的面试表达框架

使用以下 **5 步**，把答案组织成可继续追问的工程决策，而不是一次报出所有类名。

1. **先给约束**：业务一致性目标、并发/吞吐、失败容忍、资源预算、同步/异步入口、部署与上下文边界。例如“单库 JDBC，本地事务；消息允许至少一次，但业务副作用必须幂等”。
2. **再比方案**：比较 2–3 个具体写法，讲清选择理由和弃选理由。区分实现机制与装配默认；不把 NESTED、REQUIRES_NEW、outbox 当成可以随意互换的“高级方案”。
3. **画机制路径**：给出调用/资源路径和失效点。例如“调用者 → 代理 → TransactionInterceptor → manager → 线程绑定连接 → commit”；说明自调用、换线程或换数据源在哪里越界。
4. **限定版本与证据**：说明 Boot 负责什么、Framework 负责什么，锁定版本/manager/provider/数据库。用最小实验说明可观察副作用；指出 MockMvc、H2、hints 测试没有证明什么。
5. **用事故收口**：给一个具体操作、错误配置、现象和根因，再给修复、回归断言与生产观测指标。回答到“如何确认修好”，而不是到“加一个注解”。

**事务题的表达样例**：

> 我先限定一个数据源的 JDBC 本地事务。用户请求必须原子写订单，审计是否允许独立提交需要业务确认。REQUIRED 共享物理事务，REQUIRES_NEW 挂起外层并额外占连接，NESTED 依赖 savepoint，不能推广到所有 JPA。注解必须经过代理，例 04-A 对比了自调用后残留行与外部调用后回滚。下游消息不能靠 AFTER_COMMIT 保证交付，必须交付时再评估 outbox、重放和消费幂等。上线关注连接池等待、回滚原因与 outbox 积压。

**回答前的四个自检问题**：

- 我是否把 Boot 默认值说成了 Framework 规范？
- 我是否把一个 manager/provider/数据库的结果推广成所有实现？
- 我是否能指出代理、线程、订阅、事务或上下文的实际边界？
- 我是否给出了失败后的数据状态、可复现断言与观测方式？

<a id="references"></a>
## 参考资料与版本核对入口

**核对时间：2026-12-22。** 本文没有使用未来推测版本。精确依赖采用 **Spring Boot 4.2.1 BOM**；滚动页面核对时仍显示 4.2.0，不能据此把最新 GA 或 patch 依赖倒退。旧版本差异为官方资料人工核对，未执行完整 3.x→4.x 升级工程。

### 版本、源码与迁移

- [Spring Boot 4.2.1 官方发布公告：2026-12-17](https://spring.io/blog/2026/12/17/spring-boot-4-2-1-available-now)。
- [Maven Central 版本元数据](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/maven-metadata.xml)与 [4.2.1 固定 BOM](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.1/spring-boot-dependencies-4.2.1.pom)：交叉核实 GA，并核实 Framework 7.1.1、Tomcat 11.0.30、Jetty 12.1.16、Servlet API 6.1.0。
- [4.2.1 固定源码的系统要求](https://github.com/spring-projects/spring-boot/blob/v4.2.1/documentation/spring-boot-docs/src/docs/antora/modules/ROOT/pages/system-requirements.adoc)与 [Boot 系统要求页面](https://docs.spring.io/spring-boot/system-requirements.html)：Java 17 基线、Servlet 容器、构建工具及 GraalVM 工具链。
- [Spring Boot 官方参考文档](https://docs.spring.io/spring-boot/index.html)、[Spring Framework 官方参考文档](https://docs.spring.io/spring-framework/reference/index.html)。
- [spring-projects/spring-boot：v4.2.1](https://github.com/spring-projects/spring-boot/tree/v4.2.1)、[Spring Framework：v7.1.1](https://github.com/spring-projects/spring-framework/tree/v7.1.1)：追踪类、条件、advisor 和生成代码时使用固定 tag。
- [Boot 4.0 官方迁移指南](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide)、[4.2 Release Notes](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.2-Release-Notes)：模块化、包名、starter、过时 API、Jackson 和后续小版本边界。wiki 可更新，引用时保留核对时间。
- [Jackson 3 迁移与主要变化](https://github.com/FasterXML/jackson/wiki/Jackson-Release-3.0)：注意 annotations 的命名空间例外。

### 机制核对

- [Boot 自动配置开发](https://docs.spring.io/spring-boot/reference/features/developing-auto-configuration.html)、[外部配置](https://docs.spring.io/spring-boot/reference/features/external-config.html)、[SpringApplication](https://docs.spring.io/spring-boot/reference/features/spring-application.html)。
- [Framework 容器扩展点](https://docs.spring.io/spring-framework/reference/core/beans/factory-extension.html)、[AOP 代理机制](https://docs.spring.io/spring-framework/reference/core/aop/proxying.html)、[事务传播](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/tx-propagation.html)、[事务事件](https://docs.spring.io/spring-framework/reference/data-access/transaction/event.html)。
- [DispatcherServlet](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-servlet.html)、[异步与调度](https://docs.spring.io/spring-framework/reference/integration/scheduling.html)、[缓存注解](https://docs.spring.io/spring-framework/reference/integration/cache/annotations.html)、[Bean Validation](https://docs.spring.io/spring-framework/reference/core/validation/beanvalidation.html)。
- [Spring Data JPA](https://docs.spring.io/spring-data/jpa/reference/)、[Boot 应用测试](https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html)、[Boot Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)。
- [Actuator 端点](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html)、[Micrometer Tracing 集成](https://docs.spring.io/spring-boot/reference/actuator/tracing.html)、[Micrometer 参考](https://docs.micrometer.io/micrometer/reference/)。
- [Security Servlet 架构](https://docs.spring.io/spring-security/reference/servlet/architecture.html)、[CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)、[方法安全](https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html)。
- [WebFlux 模型](https://docs.spring.io/spring-framework/reference/web/webflux/new-framework.html)、[Reactor 参考](https://projectreactor.io/docs/core/release/reference/)、[Reactive Streams JVM 规范](https://github.com/reactive-streams/reactive-streams-jvm#specification)。
- [Framework AOT](https://docs.spring.io/spring-framework/reference/core/aot.html)、[Boot Native Image 进阶](https://docs.spring.io/spring-boot/reference/packaging/native-image/advanced-topics.html)、[Maven AOT 参数](https://docs.spring.io/spring-boot/maven-plugin/aot.html)、[GraalVM 25 Native Image](https://www.graalvm.org/25/reference-manual/native-image/)。

<a id="verification"></a>
## 校验说明

### 完整度与结构

- **20 个例子，全部六段式；64 组 A/B/C/D 独立实验；80 组追问；20 个具体故障模型。** 例 01、04、12、19 各 4 组，其他每例 3 组。
- **65 个 Java 文件代码块**：64 个测试文件加例 19-D 的 main 应用。依赖、资源、集成配置、命令和下方提取工具另算，全文共 **92 个 fenced 代码块**；不以辅助片段凑独立实验数。
- 按批执行显式锚点/目录、路径冲突、围栏闭合、表格列数、六段式、问答数量与 Java 缩进检查；正文使用 Markdown-it 15.2.0 解析。重复的资源 basename 位于不同独立工程路径，不是文件冲突；Java 主文件名全篇唯一。

### 实际编译与断言

实际验证在 **Darwin arm64、Temurin Java 17.0.18、Maven 3.9.3** 上进行，使用独立临时 Maven reactor，未修改本仓库根 `pom.xml`。所有 Java 文件按 **release 17** 编译，依赖统一由 Boot 4.2.1 parent/BOM 管理。

| 范围 | 实验/测试数 | 实际结果 |
| --- | --- | --- |
| 例 01–04 | 14 | 全部编译，14 通过 |
| 例 05–07 | 9 | 全部编译，9 通过 |
| 例 08–10 | 9 | 全部编译，9 通过 |
| 例 11–13 | 10 | 全部编译，10 通过 |
| 例 14–16 | 9 | 全部编译，8 通过；15-C 因 Docker 不可用跳过 |
| 例 17–20 | 13 | 全部编译，13 通过；此处 19-D 是 JVM 测试 |
| 合计 | 64 | **63 通过、1 跳过、0 failure、0 error** |

- 已观察自动配置真实 imports 发现、Bean 回退与顺序；生命周期/构造循环；JDK/CGLIB 与自调用；H2 的回滚、独立提交、savepoint 和只读提示行为。
- 已观察 MockMvc 链/异常、Boot 启动事件、绑定/校验/Profile、JPA SQL 次数与 detached 懒加载、异步失败/拒绝/调度、缓存自调用/TTL/逐出时机。
- 已观察 Actuator HTTP 状态、meter/Observation 标签、Security 认证/方法授权自调用/CSRF/CORS、事务事件阶段、outbox 原子保存、Reactor demand/线程、切片测试、校验国际化、Jackson 3 与配置加载。
- **例 19-D 的 `compile spring-boot:process-aot` 实际通过**，使用 prod Profile，生成 31 个 Java 源、44 个 class 和 2 个资源文件。这只证明 AOT 处理，不等于已编译或运行 native 制品。
- 首轮实测修复了 EntityGraph 名称歧义、SimpleMeterRegistry 不支持 try-with-resources、CORS source 约定 Bean 名及原生容器缺少事务事件工厂配置的问题；相关 5 个实验复测通过，再执行全量 clean test。
- 文末 Python 提取器已实际运行，重新还原 64 个独立工程；65 个 Java 文件与前次实验逐文件内容一致，重新生成的工程再次执行 Maven test，结果仍为 63 通过、1 跳过、0 failure、0 error。
- 初始 PATH 的 Java 17.0.6 遇到公开仓库证书链错误，默认企业镜像又缺少 BOM。实际改用已安装的 Temurin 17.0.18、临时独立 settings 与临时本地仓库；**未关闭 TLS 校验，未改全局 Maven settings**。

### 未实测及已知边界

1. **PostgreSQL Testcontainers 15-C 只有编译，未运行数据库断言**：Docker daemon 不可用，JUnit 明确跳过。H2 的隔离/savepoint/只读与 SQL 次数不能替代生产数据库验证。
2. **Native Image 未编译、未运行**：环境 PATH 没有 native-image。19-A/B/C 的 hints 谓词和 JVM 访问、19-D 的 JVM/AOT 都不能代替 GraalVM 25+ 原生制品测试。
3. **11-C 的 OpenTelemetry starter/OTLP YAML 接入片段为官方资料人工审阅，未启动 collector、未验证导出**；纯 Observation 测试仅验证本地指标标签。配置中心客户端、broker/poller/CDC、OIDC 和真实多服务追踪也未接入。
4. 普通 MVC/安全测试采用 MockMvc，14-C 采用绑定控制器的 WebTestClient；未证明真实网络、网关、TLS、容器线程与实际 Filter 注册。所有性能判断均非 benchmark。
5. 3.x→4.x 差异、框架/Boot 默认与机制说明为官方资料和代码人工审阅；未逐个运行旧版本对照。Java 21 虚拟线程、Java 25/GraalVM 及其他 JDK 也未另做矩阵。
6. 为缩小片段，多数测试在默认包且显式指定配置，没有默认包 SpringBootApplication 全 classpath 扫描；JPA 和可构建应用采用有名包。生产工程应使用包边界和分离配置。表中的最低版本是锁定工程最低版本，不宣称机制在 4.2.1 才出现。
7. 并发实验用 latch/有限等待而非 sleep；极慢 CI 需调整等待预算。它们不是长期稳定性、资源泄漏或全部调度竞态证明。示例反例测试通过，仅表示错误行为被准确复现。

### 批量还原工具与复现方式

下方是辅助提取器，不计入 64 个实验。另存到临时工具目录的 `commands/materialize-examples.py`；输出目录必须是新目录，避免覆盖已有工程。它复用公共 POM、加入每例声明的依赖，并处理 19-D 的 build 片段；不向仓库源代码树写测试。

```python
# Spring Boot 4.2.1 / Java 17+（示例）；Python 3（提取器） | commands/materialize-examples.py
import re
import sys
from pathlib import Path

text = Path(sys.argv[1]).read_text(encoding="utf-8")
root = Path(sys.argv[2])
root.mkdir(parents=True, exist_ok=False)
blocks = {}
for match in re.finditer(r"```[^\n]*\n(.*?)\n```", text, re.S):
	body = match.group(1)
	name = body.splitlines()[0].split("|", 1)[1].strip()
	name = re.sub(r"-->\s*$", "", name).strip()
	blocks[name] = body
base = blocks["templates/pom.xml"]
dependencies = {}
for name, body in blocks.items():
	match = re.fullmatch(r"templates/(ex\d{2})-dependencies\.xml", name)
	if match:
		value = body.split("\n", 1)[1]
		value = re.sub(r"^<dependencies>\s*", "", value)
		dependencies[match.group(1)] = re.sub(r"\s*</dependencies>\s*$", "", value)
dirs = sorted({name.split("/", 1)[0] for name in blocks if re.match(r"ex\d{2}-[abcd]/", name)})
for directory in dirs:
	folder = root / directory
	folder.mkdir()
	pom = base.replace("replace-with-example-directory", directory)
	pom = pom.replace("</dependencies>", dependencies.get(directory[:4], "") + "\n</dependencies>")
	build = blocks.get(directory + "/pom-native.fragment.xml", "")
	if build:
		pom = pom.replace("</project>", build.split("\n", 1)[1] + "\n</project>")
	(folder / "pom.xml").write_text(pom + "\n", encoding="utf-8")
for name, body in blocks.items():
	if re.match(r"ex\d{2}-[abcd]/", name):
		if ".." in Path(name).parts:
			raise ValueError("unsafe relative path")
		file = root / name
		file.parent.mkdir(parents=True, exist_ok=True)
		file.write_text(body + "\n", encoding="utf-8")
modules = "".join("<module>" + name + "</module>" for name in dirs)
parent = '<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>interview.boot</groupId><artifactId>all-experiments</artifactId><version>1</version><packaging>pom</packaging><modules>' + modules + '</modules></project>'
(root / "pom.xml").write_text(parent + "\n", encoding="utf-8")
print("Materialized", len(dirs), "independent experiments in", root)
```

```bash
# Spring Boot 4.2.1 / Java 17+（AOT）；Native 需 GraalVM 25+ | commands/verify-examples.sh
WORK=$(mktemp -d)
python3 commands/materialize-examples.py docs/spring-boot-interview-20-examples.md "$WORK/examples"
mvn -f "$WORK/examples/pom.xml" clean test
mvn -f "$WORK/examples/ex19-d/pom.xml" -DskipTests compile spring-boot:process-aot
# Native 未实测；具备工具链后按例 19-D 命令另做验收。
```

需使用证书链正常、满足基线的 Java/Maven 环境；若使用企业镜像，先确认它完整同步该 BOM 与依赖。Docker 缺失时总结果中的 skipped 不应被报告成通过。批量提取不改变本仓库 Java 26 的根工程基线，也不要求运行原有 Maven 测试。
