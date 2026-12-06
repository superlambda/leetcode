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

# Docker、Kubernetes 与 AWS 基础及底层原理面试题（30 题）

> 面向云原生、基础设施与平台工程面试，不绑定具体业务项目。重点回答“隔离由谁实现、状态存在哪里、请求经过什么路径、故障时哪些保证仍然成立”，而不只解释产品名称。

## 阅读约定

- **题目分配**：Docker 8 题、Kubernetes 12 题、AWS 10 题。每题包含 8 条标准答案要点、1 个追问方向与资料入口；表格和流程图也是答案的一部分。
- **排序口径**：各章按通用技术面试中的预估高频程度降序排列，同星级内按常见考查顺序排列。星级是经验判断，不是基于公开题库抽样得到的统计结论。
- **回答方式**：先给一句话结论，再按“对象／内核机制 → 控制或数据路径 → 故障与版本边界”展开。不要把“通常如此”回答成“所有版本、所有部署都如此”。
- **容器口径**：主体讨论 Linux 容器，以 cgroup v2 为主，并说明 v1 的对应机制。Docker Desktop 上的 Linux 容器运行在 Linux 虚拟机内；Windows 容器的内核与隔离模式需要另行讨论。
- **Kubernetes 口径**：区分 API 对象、控制器和节点运行时；启用的特性、CNI、CSI、代理模式与托管平台决定实际行为。IPVS 的弃用起点是 Kubernetes 1.35，不代表本文宣称 1.35 是最新版本。
- **AWS 口径**：只解释 AWS 公开的资源模型和服务保证，不臆测未公开的内部算法。可用性、配额、服务支持和新特性必须核对实际 Region、资源类型与配置。
- **资料口径**：官方资料核对日期为 2026-12-04。动态文档及 `main`／`master` 源码入口会更新；它们是复核导航，不是所有版本共享相同默认值或代码行号的保证。

### 先记住这些版本与范围边界

| 主题 | 基础题常用模型 | 不应省略的边界 |
|---|---|---|
| Docker 镜像存储 | OverlayFS 的只读层、可写层与 copy-up | Engine 29.0 起的新安装默认使用 containerd image store；升级实例可继续使用经典 `overlay2`，snapshotter 不等同于经典 graph driver |
| 容器运行时 | Docker → containerd → shim／runc | kubelet 通过 CRI 调用兼容运行时；Kubernetes 1.24 移除内置 dockershim，不等于不能运行 Docker 构建的镜像 |
| Service 转发 | kube-proxy 配置内核数据平面 | Linux 上有 iptables、nftables 和历史 IPVS 模式；IPVS 自 1.35 弃用，部分 CNI 以 eBPF 等实现替代 kube-proxy |
| Pod 终止 | 计时开始 → preStop → 终止信号 → 超时强杀 | EndpointSlice 更新与节点退出并行；原生 sidecar 有专门的退出顺序，不能假定所有容器严格按声明顺序终止 |
| NAT Gateway | 公有子网中的 Zonal NAT → IGW | AWS 另有 Regional NAT Gateway，不能把“必须指定一个子网、必须每 AZ 单独创建”当成所有模式的定义 |
| Lambda | 默认计算类型的 Firecracker 执行环境 | 默认类型单个环境同时最多处理一次调用；Managed Instances 使用 EC2 Nitro／容器及多并发模型，不能套用同一结论 |
| EBS | 常规卷位于一个 AZ，实例同 AZ 挂载 | Multi-Attach 不是跨 AZ 复制；另有专门的 EBS Multi-AZ 卷，需要单独核对复制、切换、区域和卷型限制 |
| S3 一致性 | 对象 PUT／DELETE 及后续 GET／LIST 强一致 | 不等于多对象事务，不等于缓存立即刷新，也不等于跨区域复制同步完成 |

## 题目索引

| 方向 | 编号 | 预估流行度 | 题目 |
|---|---|---|---|
| Docker | 01 | ⭐⭐⭐⭐⭐ | [容器与虚拟机有什么区别？Namespace、Cgroups 与共享内核分别解决什么问题？](#q01) |
| Docker | 02 | ⭐⭐⭐⭐⭐ | [Docker 镜像如何分层？OverlayFS、Copy-on-Write 与构建缓存怎样工作？](#q02) |
| Docker | 03 | ⭐⭐⭐⭐⭐ | [bridge、host、none、overlay 网络有什么区别？端口映射如何转发数据包？](#q03) |
| Docker | 04 | ⭐⭐⭐⭐⭐ | [CMD 与 ENTRYPOINT 有什么区别？为什么 PID 1、exec 形式和信号转发很重要？](#q04) |
| Docker | 05 | ⭐⭐⭐⭐ | [容器可写层、Volume、Bind Mount 和 tmpfs 有什么区别？数据何时会丢失？](#q05) |
| Docker | 06 | ⭐⭐⭐⭐ | [Docker 如何限制 CPU 和内存？CPU throttling、OOM Kill 与宿主机 OOM 有何区别？](#q06) |
| Docker | 07 | ⭐⭐⭐⭐ | [执行 docker run 后发生了什么？dockerd、containerd、shim、runc 如何协作？](#q07) |
| Docker | 08 | ⭐⭐⭐ | [容器里的 root 等于宿主机 root 吗？Capabilities、seccomp、User Namespace 与 Rootless 如何降低风险？](#q08) |
| Kubernetes | 09 | ⭐⭐⭐⭐⭐ | [Kubernetes 的核心组件如何协作？为什么 Pod 而不是容器是最小调度单元？](#q09) |
| Kubernetes | 10 | ⭐⭐⭐⭐⭐ | [Pod 从创建到终止经历什么？CRI、三类探针与优雅退出如何协作？](#q10) |
| Kubernetes | 11 | ⭐⭐⭐⭐⭐ | [ClusterIP、NodePort、LoadBalancer 如何实现？iptables、IPVS、nftables 有何区别？](#q11) |
| Kubernetes | 12 | ⭐⭐⭐⭐⭐ | [Deployment 如何实现滚动更新和回滚？ReplicaSet、maxSurge、maxUnavailable 如何配合？](#q12) |
| Kubernetes | 13 | ⭐⭐⭐⭐⭐ | [kube-scheduler 如何调度 Pod？Filter、Score、污点容忍和亲和性如何匹配？](#q13) |
| Kubernetes | 14 | ⭐⭐⭐⭐ | [requests 与 limits 有什么区别？QoS、CPU 限流、OOMKilled 和 Eviction 如何关联？](#q14) |
| Kubernetes | 15 | ⭐⭐⭐⭐ | [Pod 网络如何互通？CNI、跨节点转发、CoreDNS 与 NetworkPolicy 各负责什么？](#q15) |
| Kubernetes | 16 | ⭐⭐⭐⭐ | [PV、PVC、StorageClass 和 CSI 如何协作？动态供给、绑定与挂载经过哪些步骤？](#q16) |
| Kubernetes | 17 | ⭐⭐⭐⭐ | [ConfigMap 与 Secret 如何注入和更新？为什么环境变量不会自动刷新，Base64 也不等于加密？](#q17) |
| Kubernetes | 18 | ⭐⭐⭐⭐ | [控制器模式如何工作？List-Watch、Reflector、Informer、本地缓存与 Reconcile 有何关系？](#q18) |
| Kubernetes | 19 | ⭐⭐⭐⭐ | [Kubernetes 如何进行认证、RBAC 鉴权与准入控制？RoleBinding 的命名空间边界是什么？](#q19) |
| Kubernetes | 20 | ⭐⭐⭐ | [etcd 如何通过 Raft 保证一致性？多数派、读写一致性与控制平面高可用有什么关系？](#q20) |
| AWS | 21 | ⭐⭐⭐⭐⭐ | [IAM User、Role、Policy 有什么区别？AssumeRole、STS 临时凭证与权限评估如何工作？](#q21) |
| AWS | 22 | ⭐⭐⭐⭐⭐ | [VPC、公有／私有子网与路由表如何工作？IGW 和 NAT Gateway 的流量路径有什么区别？](#q22) |
| AWS | 23 | ⭐⭐⭐⭐⭐ | [Security Group 与 NACL 有什么区别？有状态、无状态、返回流量和规则优先级如何判断？](#q23) |
| AWS | 24 | ⭐⭐⭐⭐⭐ | [EC2、ECS、EKS、Lambda 如何选择？虚拟机、容器编排、Fargate 与 Firecracker 的资源模型有何不同？](#q24) |
| AWS | 25 | ⭐⭐⭐⭐⭐ | [S3、EBS、EFS 有什么区别？对象、块、文件存储的访问方式与可用区边界是什么？](#q25) |
| AWS | 26 | ⭐⭐⭐⭐ | [ALB、NLB、CLB 有什么区别？L4／L7、TLS 终止、健康检查与后端连接如何工作？](#q26) |
| AWS | 27 | ⭐⭐⭐⭐ | [Multi-AZ 与 Multi-Region 有什么区别？如何理解故障域、RTO、RPO 和数据复制？](#q27) |
| AWS | 28 | ⭐⭐⭐⭐ | [EC2 Auto Scaling 如何扩缩容？指标、目标跟踪、实例预热、健康检查与生命周期钩子如何协作？](#q28) |
| AWS | 29 | ⭐⭐⭐⭐ | [S3 的一致性到底保证什么？强一致性、单对象原子性、版本控制与跨区域复制有什么边界？](#q29) |
| AWS | 30 | ⭐⭐⭐ | [Route 53 如何实现 DNS 路由与故障切换？TTL、缓存、Alias 与健康检查为什么影响切换时间？](#q30) |

---

## 一、Docker（8 题）

<a id="q01"></a>
### 01. 容器与虚拟机有什么区别？Namespace、Cgroups 与共享内核分别解决什么问题？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **容器首先是一组受约束的普通进程。** Linux 内核仍然负责这些进程的系统调用、调度、内存和设备访问。镜像提供用户态文件与依赖，不给每个容器附带一套独立内核；在容器中安装另一个发行版，不会替换宿主机内核。
- **虚拟机通常有自己的客体内核。** Hypervisor 向客体提供虚拟化硬件，客体内核再管理进程；容器直接使用所在 Linux 主机的内核。因此二者的隔离边界、启动成本和操作系统兼容范围不同，也可以组合成“虚拟机内运行容器”。
- **Namespace 改变进程看到的资源视图。** 运行时通过 `clone`／`unshare` 创建命名空间，通过 `setns` 加入已有命名空间。不同进程可以看见不同的 PID、网卡、挂载点与主机名，不是靠在命令输出中隐藏几行记录实现隔离。
- **PID Namespace 是分层的，不是彼此完全不可观察。** 宿主机所在的祖先命名空间能看见容器进程，同一进程在不同命名空间中可有不同 PID。容器中的 PID 1 是该命名空间的 init，承担孤儿进程回收等责任。
- **User Namespace 处理身份映射，而非创建另一套用户数据库就完成隔离。** 容器内 UID 0 可以映射成宿主机的普通 UID；权限检查还要结合 User Namespace、Capabilities、文件归属与挂载配置。没有启用映射时，不能假定容器 root 已变成宿主机普通用户。
- **Cgroups 控制资源用量，不负责 PID 可见性。** 内核把进程归入控制组，由 CPU、memory、IO、pids 等控制器执行配额、权重、回收和进程数限制。cgroup v2 使用统一层级；Cgroup Namespace 主要虚拟化路径视图，不会自动设置资源上限。
- **根文件系统隔离与镜像分层是另一层机制。** Mount Namespace 隔离挂载视图，运行时准备 rootfs 并调整进程根目录；OverlayFS 等负责合并文件系统层。`chroot` 本身不提供完整容器隔离，Union FS 也不负责 CPU 或网络隔离。
- **共享内核意味着必须额外收紧攻击面。** 默认 Capabilities、seccomp、LSM、只读挂载与最小权限共同限制进程；容器不是天然等同于虚拟机的安全边界。`--privileged`、宿主机命名空间和敏感挂载可能显著削弱隔离。

| Namespace | 主要隔离对象 | 不负责什么 |
|---|---|---|
| PID | 进程编号与进程视图 | CPU 配额 |
| NET | 网卡、路由、端口与网络协议栈 | 镜像分层 |
| MNT | 挂载点及挂载传播视图 | 内存上限 |
| UTS | 主机名与域名 | DNS 服务本身 |
| IPC | System V IPC、POSIX 消息队列等 | 所有形式的跨进程通信 |
| USER | UID／GID 映射及相应权限边界 | 自动消除共享内核风险 |

**追问方向**：为什么宿主机能看到容器进程，而容器通常看不到所有宿主机进程？设置 `--memory` 会改变这种可见性吗？

**资料**：[Linux namespaces][linux-namespaces]、[cgroup v2][linux-cgroup]、[Docker Rootless][docker-rootless]。

---

<a id="q02"></a>
### 02. Docker 镜像如何分层？OverlayFS、Copy-on-Write 与构建缓存怎样工作？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **镜像是元数据和文件系统差量层的组合。** Manifest 引用配置与有序 layer blob，内容摘要支持校验和复用；容器再拥有独立可写层。Tag 可以被重新指向其他镜像，按 digest 引用才固定具体内容，不能把“标签没变”当成“内容没变”。
- **经典 OverlayFS 模型把多个目录呈现为一个目录树。** `lowerdir` 提供只读镜像内容，`upperdir` 保存容器变更，`workdir` 用于内部操作，`merged` 是进程看到的统一视图。读操作优先命中上层，再查下层。
- **首次修改下层文件通常触发 copy-up。** 在常见 `overlay2` 配置下，文件被复制到可写上层，再修改上层副本；不是把共享只读层原地改掉，也不是必须复制整个镜像。文件级 copy-up 与块存储的块级写时复制不能混为一谈。
- **删除往往表示“遮挡”，不表示擦掉底层数据。** 上层通过 whiteout 隐藏下层文件，通过 opaque directory 等表达目录遮挡。后一条 `RUN rm` 无法删除先前镜像层中已经存在的内容；把密钥先 COPY 再删除，仍可能把密钥留在历史层里。
- **不是每条 Dockerfile 指令都增加一个文件系统数据层。** `RUN`、`COPY` 等可产生文件差量，`CMD`、`ENTRYPOINT`、`ENV` 等主要修改镜像配置。现代 BuildKit 按构建依赖图复用结果，而不是只能理解成一条不可分支的线性指令链。
- **缓存匹配依赖指令及其输入，不仅看命令文字。** 基础镜像、依赖结果、COPY／ADD 输入、挂载和参数都可能影响缓存键；文件的 `mtime` 单独变化不使 COPY 校验缓存失效。某个构建节点变化会影响依赖它的节点，但不必使独立 stage 全部重建。
- **缓存命中不等于依赖一定是最新或可重现。** `RUN apt-get update` 不会仅因远端仓库变化自动失效。应先复制依赖清单并安装，再复制经常变化的源码；固定版本、使用多阶段构建和合适的 cache／secret mount，而不是盲目关闭所有缓存。
- **存储后端必须说明版本。** Engine 29.0 起的新安装默认使用 containerd image store，以 snapshotter 管理快照；升级安装可继续使用经典 graph driver。OverlayFS 的合并原理仍有解释价值，但不能把经典 `overlay2` 的目录结构当成所有后端的实现。

```text
共享镜像内容（只读 lower layers）
                    + 容器 A 的 upper／work → merged A
                    + 容器 B 的 upper／work → merged B
修改 A 的文件，不会原地改写 B 所使用的只读层
```

```dockerfile
# 示意：依赖清单变化才使依赖安装步骤失去复用机会
FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY . ./
```

**追问方向**：为什么“把一个大文件 COPY 到镜像，再在下一条 RUN 中删除”通常不能减小最终镜像的历史层体积？

**资料**：[OverlayFS][docker-overlayfs]、[构建缓存失效][docker-cache]、[containerd image store][docker-image-store]、[Dockerfile][dockerfile]。

---

<a id="q03"></a>
### 03. bridge、host、none、overlay 网络有什么区别？端口映射如何转发数据包？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **网络隔离先由 Network Namespace 提供。** 容器通常有自己的网卡、路由表、端口空间和协议栈；运行时和网络驱动再把这套协议栈接入外部网络。容器有 IP，不代表外部网络已经知道如何路由到这个 IP。
- **bridge 通常通过 veth pair 连接容器与 Linux bridge。** veth 一端在容器命名空间，另一端接宿主机网桥；同一桥接网络中的容器可通过二层转发通信。宿主机再结合路由、IP forwarding 与防火墙处理外部流量。
- **host 模式共享宿主机网络命名空间。** 不再拥有独立的容器端口空间，进程直接绑定主机端口，因此会发生真实端口冲突。Linux host 模式下不能把 `-p` 当成额外一层必要映射；Docker Desktop 的支持与限制另看平台配置。
- **none 模式不自动提供外部连接。** 通常只保留自己的 loopback 接口；它不是把进程从所有 IPC、挂载或共享内核能力中完全隔离。应用也可能经共享文件、Unix socket 等其他通道通信。
- **overlay 通过隧道把跨主机通信接到逻辑网络中。** Docker 的 overlay 网络通常基于 VXLAN，在底层 IP 网络上封装容器帧。它需要节点间可达、正确端口与 MTU；跨主机连通不等于底层网络没有成本，也不等于默认已经加密。
- **端口发布是数据平面的地址转换或代理，不是 EXPOSE 指令。** 常见 Linux bridge 路径由宿主机规则将 `HostIP:HostPort` DNAT 到 `ContainerIP:Port`，回包依赖连接跟踪及相应转换；部分场景还涉及 userland proxy。Rootless、Docker Desktop 和代理后端的细节可能不同。
- **端口发布的监听范围决定暴露范围。** `EXPOSE` 是镜像元信息；`-p 8080:80` 才请求发布。未指定主机地址时通常对主机所有接口发布，不能当成仅本机可见；应结合绑定地址、Docker 防火墙规则与外围安全控制判断。
- **DNS、出网 NAT 和跨节点服务发现是不同功能。** 用户自定义 bridge 提供容器名称解析等能力；默认 bridge 的行为不同。容器出网通常使用源地址转换，overlay 的服务发现又依赖相应控制面，不能把它们全部归为“一个虚拟网卡自动完成”。

| 模式 | 网络命名空间 | 典型用途与代价 |
|---|---|---|
| bridge | 独立 | 单机容器互通；外部访问通常需要路由或端口发布 |
| host | 共享主机 | 减少一层网络虚拟化；端口及隔离边界与主机耦合 |
| none | 独立但无自动外部接入 | 自定义网络或主动禁止常规网络连接 |
| overlay | 独立，连接逻辑跨主机网络 | 跨节点通信；额外封装、MTU 与控制面要求 |

```text
外部客户端 → 主机发布端口 → DNAT／代理 → bridge → veth → 容器端口
容器出网   → veth → bridge → 主机转发／SNAT → 外部网络
```

**追问方向**：为什么容器内监听 `127.0.0.1:80`，即使设置了 `-p 8080:80`，也可能无法从宿主机发布端口访问？

**资料**：[bridge 网络][docker-bridge]、[overlay 网络][docker-overlay-network]、[防火墙与端口发布][docker-firewall]、[Dockerfile EXPOSE][dockerfile]。

---

<a id="q04"></a>
### 04. CMD 与 ENTRYPOINT 有什么区别？为什么 PID 1、exec 形式和信号转发很重要？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **ENTRYPOINT 定义主要启动程序，CMD 提供默认命令或默认参数。** 常见 exec 组合是 `ENTRYPOINT ["app"]` 加 `CMD ["--port", "8080"]`，最终形成程序与参数向量；只有 CMD 时，它本身可以作为默认启动命令。
- **运行时参数通常替换 CMD，不自动替换 ENTRYPOINT。** 对上述镜像执行 `docker run image --port 9090`，通常运行 `app --port 9090`；显式 `--entrypoint` 才覆盖入口程序。Shell 形式的 ENTRYPOINT 不应按同样的参数拼接规则推断。
- **exec 形式直接传递参数数组，不自动启动 shell。** 它不会自动展开 `$VAR`、管道或重定向。需要这些能力时应显式使用 shell，或者让应用读取环境变量；不能把 JSON 数组中的字符串想象成一条完整 shell 命令。
- **shell 形式引入 `/bin/sh -c` 等中间进程。** 若 shell 没有用 `exec` 替换自身，它可能成为 PID 1，而应用是子进程；终止信号不一定按预期转发。包装脚本最后使用 `exec "$@"` 可以让应用接替该进程位置。
- **PID 1 有特殊的信号与回收责任。** Linux 对命名空间 init 的默认信号处理不同于普通进程；没有安装处理器时，不能假定 SIGTERM 一定有效。它还需要回收被收养的孤儿子进程，否则可能留下 zombie；`--init` 等小型 init 可帮助管理这些问题。
- **docker stop 先请求正常退出，再在超时后强制终止。** 默认停止信号通常是 SIGTERM，可由 STOPSIGNAL 等配置改变；若在停止期限内没有退出，最终使用 SIGKILL。SIGKILL 无法被应用捕获，不能指望它触发 flush 或清理回调。
- **容器生命周期主要围绕其 init／主进程。** 它退出后，运行时记录退出状态并结束容器的这一轮运行；“另一个后台子进程还在”不是正确的容器存活管理策略。是否重启另由 Docker restart policy 或上层编排策略决定。
- **优雅退出是应用协议，不是一个 Dockerfile 参数就能保证。** 应先停止接新请求，再排空在途请求、提交或回滚状态、释放资源，并在期限内退出。包装脚本、信号处理、客户端超时与编排器的退出期限必须配合。

```dockerfile
# 示意：app 必须自行实现终止信号处理
ENTRYPOINT ["app"]
CMD ["--port", "8080"]
```

```sh
#!/bin/sh
set -e
# 完成必要初始化后，用真正的程序替换 shell
exec "$@"
```

**追问方向**：为什么 `sh -c 'app &'` 可能导致容器很快退出，而“把停止超时调大”仍然解决不了信号没有转发的问题？

**资料**：[CMD／ENTRYPOINT 与 STOPSIGNAL][dockerfile]、[Docker 概览][docker-overview]。

---

<a id="q05"></a>
### 05. 容器可写层、Volume、Bind Mount 和 tmpfs 有什么区别？数据何时会丢失？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **可写层属于某个具体容器，不属于镜像。** 普通 stop／start 不会自动清空它，但删除容器后不能依赖这层保存数据；从同一镜像重新创建的容器不会自动继承旧可写层。镜像本身也不会因应用写文件而更新。
- **挂载点替换进程在该路径看到的内容。** Volume 或 Bind Mount 挂到已有目录后，原 rootfs 内容通常被遮挡，不是被逐个删除。容器看到的是挂载来源的文件系统，其持久性由那个来源决定。
- **Volume 是 Docker 管理的存储对象。** 命名卷可在容器删除后继续存在；匿名卷的回收取决于 `--rm`、`-v` 等使用方式。卷可使用本地或外部驱动，不能把所有 Volume 都等同于宿主机某个固定目录。
- **Bind Mount 直接把指定主机路径接入容器。** 它适合开发源码或明确的主机文件，但依赖路径、权限和主机布局；默认可写挂载可能让容器修改主机文件。远程 Docker daemon 使用的是 daemon 所在机器的路径，不是 CLI 所在机器的路径。
- **tmpfs 提供内存支持的临时文件系统。** 卸载或容器停止后内容不再按普通磁盘卷方式保留，适合临时文件；容量受 size 和内存限制影响。Linux tmpfs 页面可能被换出到 swap，所以“tmpfs 数据绝不落盘”不是无条件保证。
- **写入挂载卷通常绕过容器镜像层的 copy-up。** 应用直接访问挂载文件系统，避免首次修改镜像大文件的文件级复制；但底层磁盘、网络文件系统或云存储仍可能有自己的快照和写时复制机制，也不保证一定更快。
- **空 Volume 的初次挂载可能复制镜像目录的既有内容。** Docker 可以把目标目录内容初始化到空卷，`volume-nocopy` 可禁止这种复制；Bind Mount 则主要是遮挡。排查“挂载后文件为什么消失或突然出现”，要先区分挂载类型与卷是否为空。
- **持久化、共享与备份是三件不同的事。** 卷不随容器删除不等于跨主机可用，不等于具有数据库一致性备份；多容器同时写同一目录也不自动具有事务或分布式锁。应结合应用 flush、快照、恢复和实际存储故障域设计。

| 存储方式 | 来源与生命周期 | 跨容器／跨主机边界 |
|---|---|---|
| 容器可写层 | 具体容器的文件差量 | 不应作为长期业务数据恢复来源 |
| Volume | Docker 管理的卷，独立回收 | 同机可共享；跨主机依赖驱动与存储系统 |
| Bind Mount | 主机指定路径 | 主机路径耦合；不自动复制到其他节点 |
| tmpfs | 内存支持的临时挂载 | 不作为持久存储；还需考虑 swap 与容量 |

**追问方向**：为什么把数据库目录放在 Volume 中，仍不能直接把“复制卷目录”当成任意时刻都可恢复的一致性备份？

**资料**：[Docker Volumes][docker-volumes]、[Bind Mount][docker-bind-mounts]、[tmpfs][docker-tmpfs]、[OverlayFS][docker-overlayfs]、[资源限制与 swap][docker-resources]。

---

<a id="q06"></a>
### 06. Docker 如何限制 CPU 和内存？CPU throttling、OOM Kill 与宿主机 OOM 有何区别？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **Docker 把资源配置交给 Linux cgroup 控制器执行。** `--cpus`、`--memory` 等不是 Docker 在用户态定时暂停应用的模拟器；内核在调度、页分配和回收路径中实施约束，进程不能靠 fork 一批子进程自然绕过同组额度。
- **CPU quota 限制的是一段周期内的累计运行时间。** cgroup v2 的 `cpu.max` 采用“额度 周期”；例如 `50000 100000` 表示每 100ms 最多消耗 50ms CPU 时间。多个线程可在多个核上同时消耗额度，所以 0.5 CPU 不等于固定占据某个核的一半。
- **CPU throttling 与 CPU 争抢不是同一件事。** 额度耗尽后，受该带宽限制的任务要等待额度补充，即使主机还有空闲核也可能被限流；而 CPU weight／shares 主要影响竞争时的相对份额。cpuset 决定允许在哪些 CPU 上运行，是另一项约束。
- **内存限制通常是回收后仍无法满足分配时的硬边界。** cgroup v2 的 `memory.max` 约束组内内存，超出压力下先尝试回收，必要时触发 memcg OOM；`memory.high` 则主要施加回收与节流压力。不能把内存限制理解成“到点就像 CPU 一样等下个周期”。
- **计费对象不只是语言运行时的 heap。** 页面缓存、匿名页、tmpfs 和相关内核内存等也可能进入控制组记账。JVM `-Xmx` 小于容器 limit 仍可能 OOM，因为线程栈、直接内存、代码缓存与其他进程也要占空间。
- **memory 与 swap 的配置必须分别核对。** Docker 的 `--memory-swap` 在适用配置中表示内存加 swap 的总额度，不是单独的 swap 大小；实际是否可换出还受主机 swap、cgroup 版本与运行时配置影响。不能只看容器内部 `free` 就推断控制组可用额度。
- **memcg OOM、主机全局 OOM 与外部强杀要区分。** memcg OOM 的选杀范围限制在相应组内，`memory.oom.group` 等决定是否按组处理；主机全局 OOM 可在更大范围选择进程。退出码 137 只说明通常被 SIGKILL 终止，不能单凭它认定是 OOM。
- **诊断要同时看限制、实际使用和内核事件。** 用 `docker inspect`／`docker stats` 理解容器状态与配额，结合 `cpu.stat` 的 throttling 指标、`memory.events`、运行时事件和内核日志区分原因。若是 CPU quota 导致尾延迟，增加线程数反而可能更快耗尽额度。

```text
CPU 超过带宽额度 → throttled → 等待补充额度
内存分配受限     → 回收／分配失败 → 必要时 memcg OOM
主机整体缺内存   → 全局回收／OOM → 可能影响多个工作负载
```

**追问方向**：容器只配置 1 CPU，但有 8 个繁忙线程，为什么可能在一个周期前半段跑得很快、后半段整体停顿？

**资料**：[Docker 资源限制][docker-resources]、[cgroup v2 CPU／Memory 控制器][linux-cgroup]。

---

<a id="q07"></a>
### 07. 执行 docker run 后发生了什么？dockerd、containerd、shim、runc 如何协作？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **CLI 是 API 客户端，不是直接执行应用的运行时。** `docker run` 向 Docker daemon 发送创建与启动请求；CLI 和 daemon 可位于不同机器。下载镜像、管理网络和启动进程主要发生在 daemon 所在的运行环境。
- **dockerd 管理 Docker 语义与资源配置。** 它处理容器元数据、镜像获取、网络、卷、restart policy 等，并与 containerd 等组件协作；构建还可能交给 BuildKit。不是所有职责都由一个常驻进程亲自实现。
- **镜像可用后准备容器 rootfs 和配置。** 按镜像层与可写快照形成文件系统，组合用户、环境变量、命令、挂载、网络和资源限制。经典 graph driver 与 containerd image store 下，镜像及快照管理的责任分配有所不同。
- **containerd 管理容器任务与运行时交互。** 它将任务操作交给已配置的 runtime，Runtime v2 通常通过 shim 接口处理进程生命周期。容器元数据、文件系统快照与正在运行的 task 是相关但不同的对象。
- **shim 是管理层与容器进程之间的生命周期桥梁。** 它负责运行时协议、I/O、退出事件和子进程回收等，使任务管理不必绑定在一次 runc 命令调用上；不同 runtime 可有不同分组策略，不应断言所有场景严格“一进程一个 shim”。
- **runc 等低层 runtime 根据 OCI 配置建立隔离并启动进程。** 典型工作包括 namespaces、cgroups、rootfs、Capabilities 和 seccomp 等；创建／启动操作完成后，runc 命令本身可以退出。应用不是始终在一个常驻“runc 虚拟机进程”里执行。
- **进程退出与管理进程重启有独立恢复语义。** shim／containerd 记录和传播退出状态，上层再决定重启；管理 daemon 重启不必然等于所有容器立刻退出，但是否保持运行还取决于 live restore、runtime 与配置，不能一概保证。
- **Docker 调用链不是 Kubernetes 的必经调用链。** kubelet 经 CRI 与 containerd、CRI-O 等兼容运行时交互，再由它们调用低层 runtime。Kubernetes 1.24 移除内置 dockershim，不影响标准容器镜像继续被兼容运行时运行。

```text
Docker CLI → Docker API／dockerd
                     ├─ Docker 网络、卷及容器配置
                     └─ containerd → runtime shim → OCI runtime（如 runc）
                                                        └─ 容器 init／应用进程
```

**追问方向**：为什么执行 `ps` 时经常看见 containerd-shim，却看不到一个永久驻留、与每个容器绑定的 runc 进程？

**资料**：[Docker 概览][docker-overview]、[containerd Runtime v2][containerd-runtime]、[runc][runc]、[Kubernetes CRI][kubernetes-cri]。

---

<a id="q08"></a>
### 08. 容器里的 root 等于宿主机 root 吗？Capabilities、seccomp、User Namespace 与 Rootless 如何降低风险？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **先区分 UID 数字与它在哪个 User Namespace 中解释。** 未启用用户映射时，容器 UID 0 通常对应宿主机 UID 0，但仍受其他隔离和权限机制约束；启用映射后，容器 root 可对应宿主机普通 UID。不能仅凭 `whoami` 的结果判断权限边界。
- **Capabilities 把传统 root 权限拆成较细的能力。** 例如网络管理、信号操作和系统管理有不同 capability；Docker 默认不会给容器全部能力。尤其 `CAP_SYS_ADMIN` 范围很宽，授予一个能力也可能显著扩展攻击面，不能只数 capability 的数量。
- **seccomp 约束允许进入内核的系统调用。** 过滤器可检查调用编号与参数并拒绝调用；它与“进程是否拥有某个 capability”是不同维度。一个操作可能被 capability 检查拒绝，也可能在到达该操作前就被 seccomp 拦截。
- **LSM 和文件系统权限约束对象访问。** AppArmor／SELinux 等按规则或标签控制访问，传统 UID／GID、只读挂载和设备权限也继续生效。只读 rootfs 不代表没有任何可写路径，因为卷和 tmpfs 可以另行挂载。
- **User Namespace remapping 与 Rootless 不是同义词。** 前者可以只映射容器身份，而 Docker daemon 本身仍以 root 运行；Rootless 则让 daemon 与容器都在非特权用户及相应 User Namespace 中运行，网络、存储和 cgroup 管理也因此有额外条件。
- **privileged 会放宽多重安全约束，但不自动等于“共享所有主机命名空间”。** 它通常授予广泛 capabilities、设备访问并放宽安全配置；`--pid=host`、`--network=host`、主机目录挂载又是额外的边界选择。必须分析组合，不用单个标志替代完整权限模型。
- **管理接口与敏感挂载可能比容器内 UID 更危险。** 将具有高权限的 Docker socket 暴露给应用，可能让应用请求创建高权限容器或挂载主机路径；挂载凭证目录、设备和可写主机根路径也会改变风险边界。不要因为应用以非 root 运行就忽略这些入口。
- **最小权限应分层实施。** 使用非 root 用户、按需保留 capabilities、默认或更严格的 seccomp／LSM、只读系统路径和最少挂载，配合镜像依赖治理与宿主机补丁。Rootless 降低权限后果，但仍共享内核，不是“不可能逃逸”的保证。

| 机制 | 主要控制对象 | 不能替代什么 |
|---|---|---|
| User Namespace | 身份映射与相应权限作用域 | 内核漏洞修复 |
| Capabilities | 特权操作类别 | 系统调用过滤 |
| seccomp | 系统调用入口及参数 | 文件对象授权的全部规则 |
| AppArmor／SELinux | 对象访问策略 | 资源配额 |
| Rootless | daemon／容器的宿主机特权范围 | 所有其他安全层 |

**追问方向**：一个非 root 容器挂载了高权限 Docker socket，为什么仍可能拥有远超其 Linux UID 的管理能力？

**资料**：[Docker seccomp][docker-seccomp]、[Docker Rootless][docker-rootless]、[Linux namespaces][linux-namespaces]。

---

## 二、Kubernetes（12 题）

<a id="q09"></a>
### 09. Kubernetes 的核心组件如何协作？为什么 Pod 而不是容器是最小调度单元？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Kubernetes 是围绕期望状态工作的控制系统。** 用户提交 API 对象描述期望结果，控制器持续比较期望与现实并推动收敛；不是收到 YAML 后只执行一次远程启动脚本。对象已经创建，也不代表容器已启动或业务已就绪。
- **kube-apiserver 是控制面的统一 API 入口。** 它承担请求认证、授权、准入、对象校验及存储访问，并提供 List／Watch 等接口。控制器通常通过 API 读写对象，而不是各自直接修改 etcd 的内部键。
- **etcd 保存集群控制状态，不保存全部业务数据。** Pod／Deployment 等对象及其状态需要持久化，但容器内文件、应用数据库和所有监控指标并不天然存进 etcd。etcd 是 Kubernetes 控制状态的权威持久存储，不是整个系统唯一的数据存储。
- **controller-manager 中的控制循环管理不同对象关系。** Deployment 控制器管理 ReplicaSet，ReplicaSet 再确保 Pod 数量；其他控制器处理节点、Job 等对象。事件驱动与周期重试共同维持收敛，组件可失败后根据持久对象恢复工作。
- **scheduler 为尚未绑定节点的 Pod 选择节点。** 它依据资源、约束和拓扑执行筛选与评分，再完成绑定；不直接调用容器启动命令。调度成功后仍可能遇到镜像、网络、挂载或应用启动失败。
- **kubelet 管理节点上分配给自己的 Pod。** 它通过 CRI 调用兼容运行时，管理容器生命周期、探针与状态报告；运行时和网络组件建立 sandbox 与网络。kubelet 不是控制整个集群副本数的 Deployment 控制器。
- **Pod 是一起调度、一起管理的应用协作单元。** 同一 Pod 的容器共享网络命名空间、IP 与端口空间，可通过 localhost 通信，也可共享显式声明的卷；默认并不共享根文件系统，也不是默认共享 PID Namespace。紧密协作的容器因此应作为整体放置。
- **网络控制与流量转发另有组件分工。** CNI 等实现 Pod 网络，CoreDNS 提供集群 DNS，kube-proxy 或替代方案实现 Service 数据平面。控制面高可用还需要 API 副本、控制器选主和 etcd 多数派，不能只多起几个 API server 就完成。

```text
kubectl／控制器 → kube-apiserver ↔ etcd（控制状态）
                         ├─ Watch → 控制器 → 调整对象
                         ├─ Watch → scheduler → 绑定节点
                         └─ Watch → kubelet → CRI runtime／网络 → Pod
业务数据包 → Pod 网络／Service 数据平面（不逐包经过 API server）
```

**追问方向**：创建 Deployment 后，究竟是谁创建 ReplicaSet、谁创建 Pod、谁选择 Node、谁启动容器？为什么这些步骤不能混成“scheduler 创建容器”？

**资料**：[控制器模式][kubernetes-controllers]、[CRI][kubernetes-cri]、[etcd 保证][etcd-guarantees]。

---

<a id="q10"></a>
### 10. Pod 从创建到终止经历什么？CRI、三类探针与优雅退出如何协作？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **先区分 Pod phase、容器 state 与显示原因。** Pod phase 包括 Pending、Running、Succeeded、Failed、Unknown；容器可处于 Waiting、Running、Terminated。`CrashLoopBackOff` 是常见等待原因，`Terminating` 是删除过程的显示状态，都不是额外的 Pod phase。
- **绑定节点后，kubelet 通过 CRI 推动实际运行。** 典型步骤包括准备 Pod sandbox、网络与卷、拉取镜像、创建和启动容器；CNI 调用通常由运行时的网络集成路径完成。Sandbox 常用基础设施容器维持共享网络，但不同 runtime 不必使用同一实现。
- **普通 init container 先于普通应用容器完成。** 普通 init 按顺序运行并成功退出后才进入后续阶段；应用容器之间不能默认依赖声明顺序启动。原生 sidecar 是有特殊 restartPolicy 的 init container，需要与传统 init 和普通容器区分。
- **三类探针分别判断启动、存活与就绪。** startupProbe 在成功前抑制对应容器的 liveness／readiness 检查；liveness 连续失败达到阈值会触发终止与相应重启处理；readiness 失败主要改变就绪与流量资格，不直接重启容器。检查过深的外部依赖可能把局部故障放大。
- **重启容器与替换 Pod 不是同一件事。** kubelet 按实际 restartPolicy 和退避规则在同一节点、同一 Pod 中重建容器；节点故障或副本恢复通常由控制器创建具有新 UID 的 Pod。一个已绑定的 Pod 不会像进程迁移一样被原地搬到另一个节点。
- **开始删除时，API 与节点通过异步链路协调。** API 对象记录删除时间及宽限期，kubelet 观察到后启动本地退出流程。强制删除 API 对象不等于已经证明失联节点上的进程停止，有状态工作负载尤其需要防止旧实例继续产生副作用。
- **preStop 消耗同一份退出期限，并在终止信号之前运行。** 通常先开始宽限计时，再执行 preStop，然后由 runtime 向容器 init 发送终止信号，默认通常为 SIGTERM；到期仍未退出会进入强制终止。超时 hook 的小额一次性延期不能替代正确配置；原生 sidecar 通常在主容器退出后按逆序终止。
- **摘流与进程退出没有全局严格先后屏障。** EndpointSlice 更新与 kubelet 退出流程并行，终止 endpoint 通常标记 terminating 且 ready 为 false，serving 可表达排空期间状态。外部 LB、代理和长连接可能滞后，因此要让应用停止接新请求并排空，而不是假定删除 Pod 后立刻没有流量。

| 探针 | 主要问题 | 失败的典型后果 |
|---|---|---|
| startup | 是否完成启动？ | 达到失败阈值后触发终止／重启处理；成功前阻止另外两类检查 |
| liveness | 是否已无法继续正常运行？ | 终止该容器，是否重启看有效策略 |
| readiness | 现在是否适合接收服务流量？ | 就绪状态变差；不等于关闭所有既有连接 |

```text
API：标记删除 ─┬─ EndpointSlice／代理／外部 LB 异步更新流量资格
              └─ kubelet 开始宽限计时 → preStop → 终止信号
                                             → 应用排空 → 退出
                                             → 到期未退出：强制终止
```

**追问方向**：为什么不能把 `sleep 30` 的 preStop 与 30 秒宽限期组合，当成“应用收到 SIGTERM 后还有完整 30 秒处理时间”？

**资料**：[Pod 生命周期][kubernetes-pod-lifecycle]、[探针][kubernetes-probes]、[Pod 终止][kubernetes-termination]、[生命周期 Hook][kubernetes-hooks]。

---

<a id="q11"></a>
### 11. ClusterIP、NodePort、LoadBalancer 如何实现？iptables、IPVS、nftables 有何区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Service 为一组后端提供稳定的发现与访问抽象。** Selector 等机制把匹配 Pod 组织成 EndpointSlice；ClusterIP 通常是虚拟服务地址，不是某个 Pod 的真实网卡地址，也不是必须有用户进程在这个地址上监听。
- **kube-proxy 主要维护规则，不逐包充当用户态代理。** 它观察 Service／EndpointSlice 并配置内核转发规则；实际流量常由内核 netfilter 等处理。部分 CNI 以 eBPF 等替代 Service 实现，因此“没有 kube-proxy 就绝不可能有 Service”是错误的。
- **ClusterIP 的典型路径是选择后端并转换目的地址。** 连接到 Service IP／port 后，规则选中 Pod IP／targetPort，连接跟踪保持该连接的转发关系；不是对每个 TCP 包重新随机选择后端。HTTP keep-alive／HTTP2 长连接也不会自动变成逐请求平均分配。
- **NodePort 在可用节点地址和指定端口提供入口。** 流量经节点数据平面到后端，后端可以在其他节点；它通常同时具有 ClusterIP。具体监听地址、跨节点转发和防火墙行为要看配置，不能只凭 `ss` 是否看见普通监听 socket 判断规则是否存在。
- **LoadBalancer 通常触发云或平台控制器创建外部入口。** 经典路径是外部 LB → NodePort → Pod，但也可以由受支持的实现直接使用 Pod 等目标；这种配置可不分配 NodePort。Service 类型本身不保证任何环境都能自动获得公网 LB。
- **三种 Linux 代理后端的核心差别在规则与查询结构。** iptables 使用规则链及 netfilter，IPVS 使用内核虚拟服务与哈希结构并仍结合 iptables，nftables 使用相应规则、集合和映射能力。IPVS 自 1.35 弃用，不应因“哈希快”就将它当成所有新集群的首选答案。
- **流量策略影响源地址、额外跳转与可用后端。** `externalTrafficPolicy: Local` 限制外部流量使用本节点后端，常用于保留源地址和避免二次跳转，但无本地后端的节点不能照常承担流量。`Cluster` 可使用集群后端；源地址仍须结合云 LB、CNI 和 SNAT 路径分析。
- **Headless、Ingress 与网络插件不是同一个层级。** `clusterIP: None` 的 headless Service 不提供普通 ClusterIP VIP，常通过 DNS 返回后端；Ingress／Gateway 处理相应入口路由，而 CNI 负责 Pod 网络基础。它们可以协作，不能互相替代定义。

| 入口 | 常见数据路径 | 重要边界 |
|---|---|---|
| ClusterIP | 集群客户端 → Service VIP → 后端 Pod | 稳定 VIP 不等于永久固定的后端 |
| NodePort | 节点 IP:port → 数据平面 → Pod | Local／Cluster 策略影响路径 |
| LoadBalancer | 外部 LB → 节点或直接后端 | 取决于控制器与 target 类型 |
| Headless | DNS 等发现 → 后端 IP | 没有普通 ClusterIP 负载均衡 VIP |

**追问方向**：为什么一个 HTTP2 客户端长期保持一条连接，可能导致某个 Pod 很忙，而扩容后新增 Pod 几乎没有流量？

**资料**：[Service 代理与虚拟 IP][kubernetes-proxy]、[Pod 网络模型][kubernetes-network]、[集群 DNS][kubernetes-dns]。

---

<a id="q12"></a>
### 12. Deployment 如何实现滚动更新和回滚？ReplicaSet、maxSurge、maxUnavailable 如何配合？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Deployment 管理发布状态，ReplicaSet 管理一批同模板 Pod 的副本数。** Deployment 控制器调整新旧 ReplicaSet，ReplicaSet 再创建或删除 Pod；scheduler 和 kubelet分别负责放置与运行。这是多个控制循环的协作，不是一个发布脚本串行操作全部容器。
- **Pod template 变化才触发相应的新发布修订。** 镜像、环境变量等模板变化通常对应新的 ReplicaSet，模板哈希参与区分；仅修改 Deployment 自身的普通元数据不等于必须替换所有 Pod。滚动更新还需要保留对旧 ReplicaSet 的状态判断。
- **maxSurge 和 maxUnavailable 控制增加量与可用性下限。** 百分比的 surge 向上取整，unavailable 向下取整；两者不能同时为零。它们约束发布过程的副本安排，而不是给每个请求提供一个成功率保证。
- **可用副本不仅取决于进程已经启动。** readiness 与 `minReadySeconds` 影响可用性判断，新 Pod 必须满足要求后才能进一步安全缩减旧副本。镜像拉取、调度资源不足、探针失败都可能让 rollout 停住。
- **终止中的 Pod 会暂时继续消耗资源。** 它们不按普通 availableReplica 计算，但在宽限期内进程和资源还可能存在；因此实际同时存在的 Pod 和资源消耗可能超过 `replicas + maxSurge`。容量规划必须考虑排空时间，而不只看目标副本数。
- **发布失败不会由原生 Deployment 默认自动回滚。** `progressDeadlineSeconds` 可使进度失败被报告为 `ProgressDeadlineExceeded` 等状态，但自动回滚需要额外发布系统或人工操作。`kubectl rollout status` 发现失败不等于数据库与代码已经自动恢复。
- **回滚主要回滚 Pod template，不回滚业务副作用。** 使用保留的修订恢复镜像／环境等模板，并重新调整 ReplicaSet；数据库迁移、外部消息和卷内数据不会被自动撤销。`revisionHistoryLimit` 又影响可用历史，不能把回滚等同于整套系统的时间机器。
- **发布策略与其他中断保护各有职责。** Recreate 与 RollingUpdate 的新旧副本重叠方式不同；PDB 主要约束经 Eviction API 的自愿中断，不替代 Deployment 自己的滚动策略。需要稳定身份／存储语义时，还要考虑 StatefulSet，而不是仅修改 Deployment 名字。

| 示例：replicas=10 | 计算 | 发布约束的含义 |
|---|---|---|
| maxSurge=25% | 向上取整为 3 | 可增加至多 3 个常规额外副本；终止中的 Pod 另需考虑 |
| maxUnavailable=25% | 向下取整为 2 | 控制更新期间的可用副本下限为 8 |
| minReadySeconds=20 | 连续就绪达到要求 | 新副本不能只因瞬间 readiness 成功就算稳定可用 |

**追问方向**：新版本容器都 Running，但 readiness 一直失败，为什么旧副本可能不继续缩减？达到 progress deadline 后会自动回滚吗？

**资料**：[Deployment 更新、状态与回滚][kubernetes-deployment]、[Pod 探针][kubernetes-probes]。

---

<a id="q13"></a>
### 13. kube-scheduler 如何调度 Pod？Filter、Score、污点容忍和亲和性如何匹配？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **调度对象是尚未绑定节点的 Pod。** scheduler 从 API 事件及本地缓存维护调度队列和节点状态；决定的是 Pod 放在哪里，不是用命令启动容器。节点已有资源请求、Pod overhead、init／sidecar 的有效需求也可能影响资源计算。
- **Filter 是硬约束筛选，不是先挑最空闲的机器。** PreFilter 等准备状态后，插件检查资源可容纳性、节点选择、端口、污点和存储拓扑等；不能满足的节点排除。大集群可在找到足够可行节点后停止搜索，不一定每次完整扫描所有节点。
- **Score 在可行节点中评价偏好。** 各插件输出分数，必要时归一化，再按权重组合选择节点；节点空闲量、资源分布和亲和偏好都可能参与。一个软偏好得分再高，也不能把已被 Filter 拒绝的节点救回来。
- **Node affinity 要区分 required 与 preferred。** required 是硬筛选，preferred 是评分偏好；`IgnoredDuringExecution` 不表示标签变化后必须驱逐已运行 Pod。多个 `nodeSelectorTerms` 之间是 OR，同一 term 内表达式是 AND；同时有 nodeSelector 与 nodeAffinity 时要共同满足。
- **Pod affinity／anti-affinity 匹配的是其他 Pod 及拓扑域。** 根据 labelSelector、命名空间范围和 `topologyKey` 判断哪些已存在 Pod 应靠近或远离；它不等于“节点名字相同”。`kubernetes.io/hostname` 与 zone 标签代表不同粒度的故障域。
- **Taint 排斥，toleration 解除相应排斥，但不主动吸引。** 匹配要看 key、effect、operator 及 value；NoSchedule 阻止新的不匹配调度，PreferNoSchedule 是软回避，NoExecute 还可驱逐已有不容忍 Pod。容忍期限可影响 NoExecute 驱逐时间，容忍并不覆盖其他硬约束。
- **选择节点后还有预留和绑定阶段。** Reserve／Permit／PreBind 等扩展点可协调资源、等待批准和存储操作，Bind 将节点分配写回 API；失败时要回滚相应预留。调度 cycle 与 binding cycle 分开，不能把评分完成当成所有外部操作已完成。
- **抢占是尝试腾出资源，不是任意 Pending 的万能解法。** PostFilter 等路径可寻找可抢占的低优先级 Pod，但抢占需要时间，也不能修复硬亲和性冲突或不可访问的卷。诊断 Pending 应先看调度事件与失败约束，不能一律增加副本或删掉其他 Pod。

```text
队列 → PreFilter → Filter → 可行节点
                         → PreScore／Score／Normalize → 选中节点
                         → Reserve／Permit → PreBind → Bind
                                      失败：回滚预留并重试
```

| 机制 | 硬／软性质 | 常见误解 |
|---|---|---|
| nodeSelector／required affinity | 硬约束 | 不能被高分软偏好覆盖 |
| preferred affinity | 软偏好 | 不保证一定选中偏好的节点 |
| toleration | 消除匹配污点的限制 | 不表示节点一定适合，也不表示必须调度过去 |
| Pod anti-affinity | 按 Pod 与拓扑匹配 | 不只是简单的节点标签过滤 |

**追问方向**：Pod 已容忍 GPU 节点的污点，为什么仍可能不被调度到 GPU 节点？需要专门吸引过去时还要配置什么？

**资料**：[Scheduling Framework][kubernetes-scheduler]、[节点与 Pod 亲和性][kubernetes-affinity]、[污点与容忍][kubernetes-taints]。

---

<a id="q14"></a>
### 14. requests 与 limits 有什么区别？QoS、CPU 限流、OOMKilled 和 Eviction 如何关联？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **requests 首先是调度与资源份额的输入。** scheduler 根据请求及节点可分配资源判断能否放置；它不是实时 CPU／内存使用预测。CPU request 通常还影响争用权重，但不自动为 Pod 独占一个物理核；独占 CPU 要结合 CPU Manager 等另行配置。
- **limits 是运行时约束，不能替代 requests 的放置语义。** CPU limit 通常变成 cgroup 带宽额度，memory limit 通常变成内存限制。若只指定 limit 而没有 request，且准入没有另行默认，Kubernetes 可把 limit 复制为 request；应看最终 API 对象而非原始 YAML。
- **CPU 与内存的超限后果不同。** CPU 是可按时间份额限制的资源，额度耗尽可能 throttling；内存分配压力会导致回收、分配失败或 OOM。节点空闲时容器可使用超过 request 的资源，但仍受有效 limit、父 cgroup 和主机压力约束。
- **资源单位与记账范围很容易造成误判。** `1000m` CPU 表示 1 CPU，`Mi` 和 `M` 分别是二进制与十进制容量；memory 的 `400m` 不是 400Mi。内存还包括 heap 以外的内容，不能把进程 RSS、容器记账和节点可用内存当作同一个数。
- **QoS 的旧口诀要注明容器级前提。** 传统 Guaranteed 要求每个容器都有非零 CPU／memory request 和 limit，且分别相等；无 CPU／memory 请求与限制通常为 BestEffort，其他为 Burstable。使用受支持的 Pod-level resources 时还有 Pod 级判定，不能机械只检查每个容器。
- **OOMKilled 通常来自运行时观察到的 OOM 终止。** 容器达到 memcg 边界与主机全局 OOM 是不同触发路径；退出码 137 单独不是充分证据。OOM 后可能按 restartPolicy 在原 Pod 中重启，不能假定 scheduler 自动把这个 Pod 搬到更大的节点。
- **Eviction 是 kubelet 为缓解节点压力而终止 Pod 的控制动作。** 内存、磁盘或 inode 等压力可触发驱逐，控制器再决定补建副本；它不同于内核选杀一个进程。内存相关选择会结合是否超过 request、Priority 和相对超用量，不是只按三个 QoS 名字机械排序。
- **Guaranteed 不表示永不驱逐、永不 OOM。** 资源请求改善放置与保护语义，但节点故障、全局压力和真实超限仍会影响工作负载。设合理 request／limit、运行时内存余量和监控，结合 LimitRange／ResourceQuota 管理命名空间预算，而非把所有 limit 都无限调大。

| 资源配置 | 放置／运行时作用 | 典型故障信号 |
|---|---|---|
| CPU request | 调度容量与竞争份额 | 无可容纳节点时 Pending |
| CPU limit | 周期内累计 CPU 带宽上限 | throttling、尾延迟升高 |
| Memory request | 放置预算及压力判断输入 | 节点资源不足、驱逐选择变化 |
| Memory limit | 控制组内存边界 | 回收、分配失败、OOMKilled |

**追问方向**：一个 Guaranteed Pod 的 memory request=limit=1Gi，为什么仍可能被 OOM Kill？为什么节点压力驱逐又是另一条路径？

**资料**：[资源请求与限制][kubernetes-resources]、[Pod QoS][kubernetes-qos]、[节点压力驱逐][kubernetes-eviction]、[cgroup v2][linux-cgroup]。

---

<a id="q15"></a>
### 15. Pod 网络如何互通？CNI、跨节点转发、CoreDNS 与 NetworkPolicy 各负责什么？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **Kubernetes 网络模型要求 Pod 具备可路由的通信身份。** 同一 Pod 内容器通常共享 IP 和端口空间，不同 Pod 的互通由网络实现提供，并受策略限制。典型 Pod-to-Pod 模型不要求应用显式做端口映射；这不等于任何外部网络都知道 Pod CIDR 的路由。
- **CNI 是网络配置接口体系，不是唯一固定的数据平面。** 运行时等调用插件为 sandbox 添加或删除接口、分配地址、配置路由；IPAM 可独立承担地址管理。插件可以选不同连通与策略实现，不能把 CNI、kube-proxy 和 CoreDNS 当成一个程序。
- **同节点通信可使用 veth、网桥、路由或 eBPF 路径。** 同一 Pod 的 localhost 通信与不同 Pod 的通信路径不同；不同 Pod 即使在同一节点，也仍需要正确的接口、转发和策略配置。共享节点不意味着共享所有端口空间。
- **跨节点既可以隧道封装，也可以原生路由。** VXLAN／Geneve overlay 在底层网络封装报文，BGP 路由或云 VPC 原生 Pod IP 则可能避免这层封装。MTU、路由规模、云地址配额和安全策略决定取舍；Kubernetes 不规定所有 CNI 必须使用 VXLAN。
- **CoreDNS 负责发现名称，不负责建立每条业务连接。** 普通 Service 名通常解析为 ClusterIP，headless Service 可返回后端记录，ExternalName 有不同 DNS 行为；常见域名形如 `service.namespace.svc.cluster.local`，集群域可配置。DNS 成功不代表目标健康、路由正确或策略允许。
- **NetworkPolicy 按方向选择被隔离的 Pod 与允许流量。** 未被相关策略选中的 Pod 在该方向通常不受 NetworkPolicy 隔离；被选中后，允许规则按相应策略的并集计算。一次连接若同时涉及源 egress 和目标 ingress 隔离，必须两边都允许，且网络实现要支持策略执行。
- **选择器组合与流量类别必须仔细看。** 同一个 peer 中的 namespaceSelector 与 podSelector 是组合匹配，不同 peer 条目表示可选允许来源。标准 NetworkPolicy 不是通用 HTTP 路径授权或动态域名防火墙；hostNetwork、NAT 前后地址及扩展 L7 策略还取决于实现。
- **排查要沿 DNS、发现、策略和数据平面分层。** 先确认 Service／EndpointSlice 和 Pod readiness，再确认 DNS 返回、Pod／Service 路径、路由、MTU和策略。能访问 Pod IP 但不能访问 ClusterIP，优先怀疑 Service 路径；大包失败而小包成功则应考虑 MTU 等问题。

```text
名称发现：应用 → CoreDNS → Service／后端地址
数据通信：源 Pod → 本机接口／策略 → 路由或隧道 → 目标节点 → 目标 Pod
Service：在上述可达网络之上，加入服务地址到后端的转发选择
```

**追问方向**：DNS 解析正确、直接访问 Pod IP 成功，但 ClusterIP 超时，为什么不应首先把问题归咎于 CoreDNS？

**资料**：[Kubernetes 网络模型][kubernetes-network]、[集群 DNS][kubernetes-dns]、[NetworkPolicy][kubernetes-network-policy]。

---

<a id="q16"></a>
### 16. PV、PVC、StorageClass 和 CSI 如何协作？动态供给、绑定与挂载经过哪些步骤？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **PV 描述持久存储资源，PVC 描述使用者的申请。** PV 是集群级对象，PVC 属于命名空间；常规 Pod 引用本命名空间的 PVC。二者绑定通常是一对一关系，不是每个 Pod 都需要独占一个新 PV，也不是 PVC 已存在就一定有可用存储。
- **StorageClass 声明供给方法及参数。** 它关联 provisioner、存储类型、回收策略、绑定时机等；动态供给控制器根据 PVC 请求调用相应存储实现创建卷，再形成并绑定 PV。StorageClass 自身不存放业务文件。
- **CSI 把编排接口与具体存储驱动分开。** 外部 provisioner／attacher 等组件与驱动的 Controller 服务协作，节点插件执行 NodeStage／NodePublish 等操作；具体是否需要 attach、stage 或文件系统挂载取决于驱动能力，不是每种 CSI 卷都执行完全相同的链路。
- **供给与调度的先后要看 volumeBindingMode。** Immediate 可在 PVC 创建后就供给／绑定；WaitForFirstConsumer 则结合使用该 PVC 的 Pod 的节点与拓扑约束再决定存储位置。PVC 暂时 Pending 在后者模型下可能是正常等待，不是一定发生故障。
- **存储拓扑可能成为硬调度约束。** 卷的 zone、nodeAffinity 与可挂载范围必须与 Pod 节点兼容；只增加 CPU 不能修复“卷在另一个不可访问的 AZ”。需要让 scheduler 与 provisioner 协同，而非先任意造卷再希望所有节点都能挂载。
- **访问模式不是应用层并发一致性保证。** ReadWriteOnce 通常表示单节点读写，同节点多个 Pod 仍可能访问；ReadWriteOncePod 才针对受支持 CSI 卷约束单 Pod 使用。ReadWriteMany 允许多节点挂载，也不自动给数据库提供分布式锁或事务。
- **PVC 删除、PV 回收与物理数据删除有独立策略。** Retain 通常保留底层资产等待人工处理，Delete 可由驱动删除资产；使用中保护和 finalizer 又影响实际删除时间。容器或 Pod 被删除不自动等于 PVC 与云盘一起删除，StatefulSet 等还有专门保留策略。
- **持久卷不等于备份、跨 AZ 复制或灾难恢复。** 扩容、snapshot、clone 与复制依赖驱动和存储能力；一致性 snapshot 还需考虑应用写入状态。应测试 Pod 替换后的重挂载与备份恢复，而不是只验证第一次 mount 成功。

```text
PVC + StorageClass
  Immediate：供给／绑定 PV → scheduler 选择可访问该卷的节点
  WaitForFirstConsumer：结合 Pod 选择节点／拓扑 → 供给／绑定 PV
                                            → 按驱动需要 attach
                                            → 节点 stage／publish → 容器使用
```

| 对象／接口 | 管理范围 | 核心职责 |
|---|---|---|
| PVC | 命名空间 | 申请容量、访问模式与存储类别 |
| PV | 集群 | 描述实际卷及绑定、拓扑、回收属性 |
| StorageClass | 集群 | 选择供给器、参数与绑定策略 |
| CSI | 驱动接口 | 对接存储服务的供给与节点访问能力 |

**追问方向**：两个位于同一节点的 Pod 同时挂载一个 RWO 卷，为什么不一定违反 RWO？要限制单 Pod 使用时该看什么模式？

**资料**：[PV／PVC][kubernetes-volumes]、[StorageClass][kubernetes-storage-class]、[调度框架][kubernetes-scheduler]。

---

<a id="q17"></a>
### 17. ConfigMap 与 Secret 如何注入和更新？为什么环境变量不会自动刷新，Base64 也不等于加密？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **ConfigMap 用于非敏感配置，Secret 用于需要更严格处理的内容。** 二者是 API 对象，不是专门的大文件数据库；通常与使用它们的 Pod 位于同一命名空间。对象名称相同也不代表不同命名空间共享同一份配置。
- **环境变量是在容器创建时形成的进程输入。** kubelet／runtime 根据对象解析 env／envFrom 等配置；之后修改 API 对象不会自动改写运行中进程的环境。若应用只从环境变量读取，通常要创建新的容器／Pod 才能获得新值。
- **目录卷投影具有异步更新机制。** kubelet 根据 Watch／缓存与同步循环获取变化，再更新节点上的投影；延迟受同步与缓存策略影响，不是 API 写入完成后所有节点立刻同时切换。Secret 卷的节点处理还需考虑敏感内容暴露范围。
- **AtomicWriter 常用目录与符号链接切换发布新投影。** 实际文件位于隐藏的版本目录，用户可见路径经 `..data` 等链接指向当前版本；切换链接避免逐文件覆盖暴露半写内容。已打开的文件描述符仍可能读取旧 inode，应用多次读取也不是自动获得跨文件事务快照。
- **subPath 挂载不能按普通目录投影的热更新来推断。** 它通常固定绑定某个路径／文件版本，因此 ConfigMap／Secret 的相关更新不会像普通投影目录那样自动呈现。应用是否重新打开文件、监听何种事件及是否支持 reload 也会影响最终生效。
- **Base64 仅为编码，知道内容的人可以直接解码。** Secret 的 `data` 使用 Base64 表达二进制，`stringData` 方便提交文本；静态加密要看实际 EncryptionConfiguration、KMS 或托管配置。TLS 保护传输链路，也不等于 etcd 中必然已加密。
- **读取 API 权限与在工作负载中获得密钥的能力要一起评估。** 能创建使用某 ServiceAccount 或挂载某 Secret 的 Pod，可能间接获得敏感内容，即使没有单独的 get Secret 权限。最小 RBAC、准入限制、短期凭证与避免日志泄露同样重要。
- **配置发布应有显式版本与回滚策略。** 不变对象、内容哈希／版本化名称及 Pod template 变化可把配置更新变成可追踪 rollout；外部 Secret 系统又有独立刷新机制。不要把“ConfigMap 更新成功”当成“所有应用已使用新配置”的证据。

| 注入方式 | 修改对象后的常见行为 | 应用侧仍需做什么 |
|---|---|---|
| env／envFrom | 运行中进程环境不自动改变 | 重建容器／Pod，或改用其他配置通道 |
| 普通投影目录 | kubelet 异步更新可见文件版本 | 正确重新读取／reload |
| subPath 文件挂载 | 不按普通投影机制接收更新 | 重建挂载或选择其他发布方式 |
| 应用直接访问 API | 按应用请求／Watch 策略获取 | 处理权限、重试、缓存与一致性 |

**追问方向**：为什么容器中 `cat` 配置文件已经是新内容，而应用仍使用旧值？如果它长期持有文件描述符，又会发生什么？

**资料**：[ConfigMap][kubernetes-configmap]、[Secret][kubernetes-secret]、[AtomicWriter 源码][kubernetes-atomic-writer]。

---

<a id="q18"></a>
### 18. 控制器模式如何工作？List-Watch、Reflector、Informer、本地缓存与 Reconcile 有何关系？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **控制器持续推动现状向期望状态收敛。** 读取对象当前状态，计算差异并通过 API 或外部系统执行动作，再在后续循环确认结果。它更像持续反馈系统，而不是每个事件只执行一次且永不重试的事件处理器。
- **经典 List-Watch 用快照加增量建立状态视图。** List 获得对象集合及 resourceVersion，再从适当版本 Watch 后续变化；断线、历史过期和 API 错误需要恢复。resourceVersion 是协议中的不透明版本令牌，客户端不应当作时间戳或随意做数值比较。
- **Reflector 负责把远端变化接入本地 Store。** 它处理列表／Watch、续接位置、错误重试等；传统路径配合 DeltaFIFO 等结构供 Informer 消费。较新 client-go 可使用 WatchList／流式初始事件，不能断言所有版本都先做一条独立 List 请求。
- **Informer 管理共享缓存与事件分发。** Indexer 为查询建立索引，Lister 读取本地视图，事件处理器把待处理对象键入队；多个控制器可以共享 Informer 减少 API 流量。缓存是可能滞后的副本，不具有“读取时一定和 etcd 完全同步”的保证。
- **Workqueue 解耦事件到达与实际处理。** 通常按 namespace/name 等 key 去重并串行化同一对象的在途处理，配合限速重试和 backoff；事件回调应尽量轻量。队列处理次数不等于 API 事件次数，多个事件可能合并为一次当前状态检查。
- **Reconcile 应以当前状态为准，而非依赖每个历史事件都被业务代码逐个执行。** 再次读取对象、判断仍需哪些动作，设计幂等、可重入操作；外部 API 的重试可能产生重复副作用，需要业务幂等键或状态确认，而非宣称控制器天然 exactly-once。
- **写入 API 还要处理并发与所有权。** 乐观并发冲突后应重新获取状态再判断；OwnerReference／finalizer 等表达对象关系和清理责任，不是应用事务锁。控制器不能把缓存对象原地随意改掉，也不能长期持有锁等待外部系统。
- **resync 是重新处理本地对象，不等于强制重新拉取所有远端数据。** Relist／Watch 恢复、缓存同步完成和周期 resync 是不同概念；启动处理前通常等待相关 cache sync。持久对象使控制器重启后可恢复收敛，但已发生的外部副作用仍需自行确认。

```text
API List／Watch（或流式初始化）
              → Reflector → Store／DeltaFIFO → Informer／Indexer
                                            → 事件处理器 → key 入队
                                                            → Worker
                                                            → Reconcile
                                                            → API 更新／外部动作
                                                                  ↘ 下一轮观察
```

**追问方向**：为什么收到三次 Update 事件，控制器却只 reconcile 一次，也仍可能是正确实现？resync 又为什么不等于每次重发 List？

**资料**：[控制器概念][kubernetes-controllers]、[sample-controller][kubernetes-sample-controller]、[Reflector 源码][kubernetes-reflector]。

---

<a id="q19"></a>
### 19. Kubernetes 如何进行认证、RBAC 鉴权与准入控制？RoleBinding 的命名空间边界是什么？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **认证回答“请求者是谁”。** API server 可用客户端证书、Bearer token、OIDC 或其他已配置认证方式，形成用户名、组和相关身份信息；ServiceAccount 是工作负载身份，不是给每个 Pod 创建一个普通 Linux 用户。
- **授权回答“该身份能否进行这个操作”。** 请求属性包含 verb、API group、resource／subresource、namespace 和 name 等；RBAC 是常见授权器，此外还可能有 Node、Webhook 等机制。认证成功不是获得集群管理员权限。
- **RBAC 规则是允许权限的组合，没有 IAM 式显式 Deny 条目。** 按 Role／ClusterRole 与绑定累加允许规则；未得到相应允许则不能通过该 RBAC 判断。整个授权链的其他模块有自己的决定语义，不能把 AWS Policy 评估公式照搬到 Kubernetes RBAC。
- **Role 是命名空间内权限定义，ClusterRole 可复用或包含集群级权限。** ClusterRole 不只用于 Node 等集群资源，它也可以定义 namespaced 资源权限；定义的范围与最终通过什么 Binding 授予，是两层问题。
- **RoleBinding 的授予范围是它所在的命名空间。** 它可引用同命名空间 Role 或一个 ClusterRole；引用 ClusterRole 不自动升级成全局权限。Subject 可以是另一个命名空间的 ServiceAccount，但获得的是 Binding 所在命名空间内的相应权限。
- **ClusterRoleBinding 在集群范围授予 ClusterRole。** 集群级资源或跨命名空间范围需要相应授予方式；Binding 的 roleRef 不可任意原地换成另一角色，通常要重建。不要把 RoleBinding 所在 namespace 与 Subject 的 namespace 混为一谈。
- **准入控制检查或修改将进入系统的对象。** 创建、修改、删除及某些连接请求可经过 mutating／validating 准入模块或 webhook；它可默认资源、限制高权限 Pod 或拒绝不合规配置。普通读取不会因“准入会检查对象”就自动经过相同流程，授权允许也不保证准入允许。
- **权限边界还包括可提权的操作链。** create Pod、pods/exec、Secret 访问、绑定高权限角色、escalate／bind／impersonate 等都需审慎授权。托管平台的云身份接入、节点身份和 K8s RBAC 是相关但独立的层，不能只看一份云 IAM policy。

```text
请求 → 身份认证 → 授权（如 RBAC）
               → 适用的准入变更／校验 → 对象校验／持久化
允许读取对象，不等于允许修改；允许修改，也不等于准入一定通过
```

| 对象 | 定义或授予范围 | 示例边界 |
|---|---|---|
| Role | 一个 namespace | 允许读取该 namespace 的 Pod |
| ClusterRole | 集群级定义，可包含不同范围规则 | 可复用的 Pod 读取规则，或 Node 读取规则 |
| RoleBinding | Binding 所在 namespace | 引用 ClusterRole 也不自动授予全局权限 |
| ClusterRoleBinding | 集群范围 | 用 ClusterRole 授予相应集群／跨 namespace 权限 |

**追问方向**：在 namespace A 中建立 RoleBinding，Subject 是 namespace B 的 ServiceAccount，引用 ClusterRole view，它获得 A、B 还是全部 namespace 的读取权限？

**资料**：[API 访问控制链路][kubernetes-access]、[RBAC][kubernetes-rbac]。

---

<a id="q20"></a>
### 20. etcd 如何通过 Raft 保证一致性？多数派、读写一致性与控制平面高可用有什么关系？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **etcd 用 Raft 将更新组织为复制日志和确定性状态机。** 一个任期内由 leader 协调日志复制，成员按提交顺序应用状态变化；不是多个节点各自写一份最终再随意合并。任期、投票与日志规则共同避免已提交状态被合法新 leader 丢弃。
- **多数派决定在故障下是否还能推进一致性操作。** N 个投票成员需要超过 N/2 的多数，3 个成员可容忍 1 个故障，5 个可容忍 2 个；4 个相对 3 个不增加同等意义的故障容忍数。网络分区中不是每个分区都能独立接受成功写入。
- **客户端成功响应意味着操作已按共识规则提交。** 写请求经 leader 与多数派复制、持久化和状态机处理后返回；少数派不能用“本机磁盘已经写了”冒充全局提交。客户端超时则存在结果不确定性，不能一律当作操作没有发生。
- **线性一致读与本地旧读有不同代价。** 默认 KV 读保证相应线性一致性，需要确认可见的提交状态，常通过 ReadIndex 等机制协调；不是每次读都必须追加一条新日志。serializable 读可利用本地已应用状态，延迟更低但允许相对于多数派过时。
- **事务与 revision 支持原子条件操作，但不扩展成任意外部事务。** etcd 可比较版本并在一次事务中更新相关键；Kubernetes API 的资源版本与更新冲突又是上层协议。它不会让“更新 Pod 对象并同时提交外部数据库”自动成为一笔事务，重试仍需处理不确定结果。
- **Watch 有顺序与历史窗口保证，但不具有默认 KV 读的同一线性一致保证。** 事件按 revision 推进，可在可用历史内续接；旧历史被 compact 后要重新建立当前视图。Informer 缓存与 Watch 消费延迟因此不能被描述成“所有控制器同时看到最新状态”。
- **控制面高可用要同时满足 API、选主与存储多数派。** 多个 API server 可接请求，scheduler／controller-manager 的活跃实例由相应选主机制协调，etcd 保证控制状态。控制面失去写入能力时，已有数据面和进程可能继续工作，但新的调度与状态收敛会受影响。
- **复制不是备份，成员多也不意味着性能无限增长。** 错误删除会复制到其他成员，仍需要经过验证的 snapshot／恢复流程；日志持久化、磁盘延迟、网络 RTT 和对象／Watch 负载会影响控制面。把成员分散到高延迟远端，还可能损害写延迟和可用性。

| 场景：3 个投票成员 | 能否形成多数派 | 典型结果 |
|---|---|---|
| 1 个成员故障，另 2 个互通 | 能 | 可继续推进共识操作 |
| 分区为 2 + 1 | 仅 2 成员一侧能 | 少数派不独立承诺成功写入 |
| 2 个成员故障 | 不能 | 一致性写入等无法正常推进 |
| controller 本地缓存仍可读 | 不代表有多数派 | 只能说明有本地视图，不能证明新写成功 |

**追问方向**：为什么 etcd 的 KV 操作强一致，控制器读 Informer 缓存却仍可能拿到旧状态？为什么一次写请求超时后还要确认是否已经提交？

**资料**：[etcd 3.6 API 保证][etcd-guarantees]、[控制器模式][kubernetes-controllers]、[Reflector][kubernetes-reflector]。

---

## 三、AWS（10 题）

<a id="q21"></a>
### 21. IAM User、Role、Policy 有什么区别？AssumeRole、STS 临时凭证与权限评估如何工作？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **User 是身份，Role 是可承担的身份，Policy 是权限规则。** IAM User 可有长期凭证，Role 通常通过被承担形成临时 session；Group 用于组织 User 的权限，不是可承担的运行身份。AWS 账号 root 又是另一种身份，不等同于一个叫 root 的 IAM User。
- **Role 的 trust policy 与 permissions policy 回答不同问题。** Trust policy 是角色的资源策略，决定哪些主体在什么条件下可承担角色；角色的权限策略决定相应身份允许调用哪些资源动作。信任某账号不表示该账号自动获得角色全部能力，仍需具体调用链授权。
- **AssumeRole 是向 STS 请求临时身份的 API。** 跨账号常需调用方具有相应 `sts:AssumeRole` 授权、目标角色 trust policy 接受调用方，并满足 MFA／ExternalId 等条件；同账号直接信任主体时规则有细节差异。不能把“知道 Role ARN”当成获得权限。
- **STS 返回 access key ID、secret access key、session token 与有效期。** SDK 用它们签署后续请求，服务按 session 身份进行权限判断；凭证过期后要刷新。临时凭证不是创建了另一个长期 IAM User，也不是只带 access key 和 secret 就一定足够。
- **Session policy 主要进一步收窄角色的 identity-based 授权。** 这一路权限按角色策略与 session policy 取交集，不能靠 session policy 自己扩大角色 identity policy 的允许范围；权限边界和适用的组织策略又可能继续约束。会话标签也可参与条件评估。
- **权限评估首先看适用规则，再区分 Allow、显式 Deny 和缺少授权。** Action、Resource、Principal 与 Condition 等决定语句是否匹配；适用的显式 Deny 优先，未获得相应允许默认拒绝。Permissions boundary／SCP 等是约束，不是仅添加它们就自动授予 API 权限。
- **Identity 与 resource policy 不能写成一条无条件统一集合公式。** 同账号场景常有允许权限合并，边界和 SCP 等对相应主体施加约束；直接授权 User ARN、Role ARN 或 Role Session ARN 的隐式拒绝处理有区别。跨账号和 KMS 等服务还需自己的评估规则，显式 Deny 的核心原则不变。
- **最小权限要同时限制“谁能取得身份”和“取得后能做什么”。** 使用短期凭证、合理的资源 ARN 与条件，避免到处使用 `*`；ExternalId 可缓解第三方承担角色的混淆代理问题，不是秘密口令。记录 session、审计承担链路和自动刷新，比在代码里放长期密钥更稳妥。

```text
已有身份 → 签署 STS AssumeRole 请求
         → 调用授权 + 目标 trust／条件检查
         → 临时 Role Session 凭证
         → 签署服务 API 请求 → 评估该操作的权限 → Allow／Deny
```

| 策略／机制 | 主要问题 | 不应混淆为 |
|---|---|---|
| Trust policy | 谁能承担角色？ | 角色可调用哪些业务 API |
| Identity policy | 身份获准哪些动作？ | 所有情形下的唯一授权来源 |
| Resource policy | 资源允许哪些主体访问？ | 自动绕过所有显式 Deny |
| Session policy | 进一步限制会话授权 | 自动授予任意新权限 |
| Boundary／SCP | 约束适用权限上限 | 单独授予权限的普通 Allow policy |

**追问方向**：角色 trust policy 已允许你所在账号，为什么 AssumeRole 仍可能失败？AssumeRole 成功后，为什么访问某个 S3 对象仍可能被拒绝？

**资料**：[IAM 评估逻辑][aws-iam-evaluation]、[AssumeRole][aws-assume-role]、[Permissions boundaries][aws-iam-boundaries]。

---

<a id="q22"></a>
### 22. VPC、公有／私有子网与路由表如何工作？IGW 和 NAT Gateway 的流量路径有什么区别？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **VPC 是逻辑隔离的网络空间，普通子网属于一个 AZ。** 地址范围、路由、安全控制和网络接口共同组成通信环境；子网名字里写 public／private 不会自动改变流量路径。路由表按目的前缀等规则选择下一跳，路由存在也不代表防火墙或应用允许访问。
- **公有子网通常指具有通往 IGW 的直接路由。** 对 IPv4 实例，要直接通过 IGW 与互联网通信，还需要适当公网 IPv4／EIP 和安全规则；只有 `0.0.0.0/0 → IGW` 不会为所有私有地址自动提供公网身份。私有子网可通过 NAT 或其他私有连接访问外部。
- **IGW 连接 VPC 与互联网，而不是一台由你管理的 NAT 实例。** 它提供相应路由能力，并在普通公有 IPv4 场景处理公网地址与私有地址的一对一映射；实例内操作系统常仍只看见私有地址。IGW 不自动让未获授权的任意入站包到达应用。
- **经典 Public Zonal NAT Gateway 用于私有地址的主动出网。** 它位于公有子网并关联 EIP，私有子网默认路由指向 NAT，NAT 所在路径再到 IGW；外部看到 NAT 的公网地址及转换后的连接。它不提供任意互联网客户端主动连接私有实例的入站服务。
- **NAT 类型决定是否能接互联网。** Public NAT 经 IGW 使用其公网地址；Private NAT 面向其他 VPC／本地网络等私有路径，没有 EIP，不能仅接一个 IGW 就变成公网 NAT。NAT 主要处理地址／端口及流状态，不等同于终止 HTTP／TLS 的应用代理。
- **访问 AWS 服务不必一律经过公网 NAT。** 支持的 VPC Endpoint 可提供相应私有路径，例如 S3／DynamoDB 的 Gateway Endpoint 与采用 ENI 的 Interface Endpoint；服务支持、DNS 和 endpoint policy 都要检查。路由可达与 IAM／资源策略授权仍是两层判断。
- **IPv6 不要硬套 IPv4 的地址转换口诀。** IPv6 互联网路径通常采用可路由地址与 IGW，限制主动出网场景可看 egress-only IGW；IPv6 到 IPv4 则可能涉及 DNS64／NAT64。是否需要转换取决于双方地址族，而不是“所有私有子网都一定做同一种 NAT”。
- **NAT 的故障域与新模式必须区分。** 经典 Zonal 设计通常按 AZ 就近部署，避免把全部 AZ 出网依赖在一个 AZ；Regional NAT Gateway 另有自动或手动跨 AZ 管理模式，自动扩展也不是瞬时完成。先明确模式和私有／公有连接能力，再判断可用性、路径和费用。

```text
公有 IPv4 实例：实例私有地址 ↔ IGW／公网地址映射 ↔ 互联网
私有 IPv4 实例：私有子网 → Public NAT → IGW → 互联网
                               ↑ 返回流量经已建立的转换关系回来
私有服务访问：实例 → 受支持的 VPC Endpoint → 对应服务
```

| 场景 | 路由与身份要求 | 常见误解 |
|---|---|---|
| 公有实例直接上网 | 去 IGW 的路由 + 公网 IPv4／EIP 等 | 子网有 IGW 路由就自动给实例公网 IP |
| 私有实例经 Public NAT | 私有子网到 NAT，NAT 到 IGW | NAT 能接受任意公网主动入站 |
| Private NAT | 去私有网络的相应路由 | 关联 IGW 后就能公网出网 |
| Regional NAT | 结合实际 availability mode | 所有 NAT 都必须绑定一个指定子网 |

**追问方向**：实例被分配了公网 IPv4，但所在子网默认路由指向 NAT，为什么外部观察到的出网地址仍可能是 NAT 的地址？

**资料**：[Internet Gateway][aws-igw]、[NAT Gateway][aws-nat]、[Regional NAT Gateway][aws-regional-nat]。

---

<a id="q23"></a>
### 23. Security Group 与 NACL 有什么区别？有状态、无状态、返回流量和规则优先级如何判断？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **Security Group 通常附着于 ENI 等资源的网络边界，NACL 作用于子网边界。** 一个网络接口可以关联多个安全组，一个子网关联相应网络 ACL；二者处于不同层次，可以同时影响同一条路径，不是二选一的同名防火墙。
- **SG 是有状态的允许规则集合。** 受跟踪的连接若被某方向规则允许，相应返回流量可自动获准，不必机械再写一条反向端口规则。状态有超时和跟踪边界，并不表示来自同一个 IP 的所有新连接都自动通过。
- **多个 SG 的允许规则通常按组合结果判断，没有显式 Deny 条目。** 不按规则序号采用“第一条匹配”；也不能添加另一个更窄 SG 来撤销已有 SG 已允许的访问。要收紧权限，应调整真正提供允许的规则与其他边界。
- **NACL 是无状态、带 Allow／Deny 的有序规则。** 入站和出站各自按规则号从小到大检查，第一条匹配决定结果，最后有默认拒绝。较小编号的广泛 Allow 可能使后面的 Deny 永远不被命中。
- **无状态要求显式允许返回包对应的临时端口。** 客户端 `53000 → 服务端 443` 的回包是 `服务端 443 → 客户端 53000`；服务端子网出站规则要允许相应客户端端口，客户端子网入站也要考虑它。临时端口范围应按实际 OS／设备配置，而不是永远只放行 443。
- **SG 引用另一个 SG 是身份／关联匹配，不是继承它的规则。** 它可避免只按变动 IP 列白名单，但负载均衡、NAT、跨网络或中间设备可能改变可判断的来源。IPv4／IPv6 CIDR 和安全组引用又有各自语义，不能一条 IPv4 规则管住全部 IPv6。
- **默认资源与新建自定义资源的初始规则可能不同。** 默认 SG、自定义 SG、默认 NACL、自定义 NACL 不应统一背成“默认都允许”或“默认都拒绝”。修改 SG 规则对已经被跟踪的连接也不等于立即强制断开，应结合连接状态分析。
- **网络允许不等于应用或身份授权成功。** 正确路由、SG、NACL、应用监听、TLS 与 IAM／应用权限都要各自成立；SG／NACL 不理解普通 HTTP URL 业务授权。排查连接超时先看整条双向路径，排查 403 等则还要看上层权限。

| 维度 | Security Group | NACL |
|---|---|---|
| 常见作用范围 | ENI／关联资源 | 子网边界 |
| 规则类型 | Allow | Allow 与 Deny |
| 评估方式 | 组合相应允许规则 | 按编号，第一条匹配 |
| 返回流量 | 对受跟踪连接有状态处理 | 需显式允许对应返回包 |
| 常见误区 | 加一个更窄 SG 能覆盖广泛 Allow | 双向只放行服务端端口即可 |

**追问方向**：NACL 入站允许 TCP 443、出站也只允许目的端口 443，为什么 HTTPS 服务仍可能无法正常把响应返回给普通客户端？

**资料**：[SG 与 NACL 对比][aws-network-security]、[NACL][aws-nacl]。

---

<a id="q24"></a>
### 24. EC2、ECS、EKS、Lambda 如何选择？虚拟机、容器编排、Fargate 与 Firecracker 的资源模型有何不同？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **EC2 主要提供可选规格的计算实例。** 常见实例由 Nitro 等基础设施提供虚拟化和隔离，用户管理客体 OS 与应用；也有裸金属等类型，不能说所有 EC2 都是完全相同的虚拟机。资源、设备、内核与长期进程控制权通常更直接，但操作系统维护责任也更大。
- **ECS 是 AWS 的容器编排控制面，不是一个固定的虚拟机类型。** Task Definition 描述容器及资源，Service 管理持续运行和扩缩容等行为；Task 可以使用 EC2 等容量，也可采用 Fargate。选择 ECS 不等于自动不再管理任何底层实例。
- **EKS 提供托管 Kubernetes 控制面。** 用户使用 Pod、Deployment、Service 和 Kubernetes 生态；工作负载容量可来自节点组、受支持的 Fargate 等方式。托管 API／控制面不等于所有 CNI、CSI、应用容量与权限治理都自动由 AWS 代为解决。
- **Fargate 是计算承载方式，不是第三套独立编排 API。** 与 ECS／EKS 的受支持场景组合后，用户以 Task／Pod 等资源需求请求容量，而不直接管理承载它的主机 OS。可用设备、网络、特权和运行能力有约束，不能仅以“serverless”推断能替代任意 EC2 工作负载。
- **Lambda 默认计算类型以调用和执行环境为核心。** 公开模型使用 Firecracker microVM 在共享基础设施上提供执行环境隔离；默认单个环境同时最多处理一次 invocation，扩并发通常需要更多环境。CPU 等资源与所选内存配置相关；环境复用可保留初始化状态和临时内容，但不保证永远复用。
- **冷启动包含环境准备和运行时／应用初始化。** 代码加载、运行时启动、依赖初始化与连接建立都可能贡献延迟；它不等于每次调用都创建一台 EC2，也不等于每次 VPC 调用必定新建 ENI。应用的静态初始化、包体积和外部依赖因此会影响启动成本。
- **并发上限与预初始化是不同能力。** Reserved Concurrency 主要预留并限制函数并发，不等于预热；Provisioned Concurrency 准备一定数量的初始化环境，超出容量仍可能遇到冷启动。SnapStart 等通过受支持运行时的初始化快照减少成本，但连接、唯一值与恢复行为需正确处理。
- **不能把默认 Lambda 模型套到所有 Lambda 计算类型。** Managed Instances 使用用户账号内的 EC2／Nitro 隔离和容器，单个执行环境可多并发处理调用，并采用不同容量与伸缩模型。选择产品应看进程寿命、启动延迟、设备／OS 控制、编排生态与运维责任，而非只记一张年代久远的表。

| 选择 | 主要控制抽象 | 计算与管理边界 |
|---|---|---|
| EC2 | 实例／OS／进程 | 用户管理客体 OS 和容量；规格与类型有差别 |
| ECS on EC2 | Task／Service | ECS 编排，用户仍需治理 EC2 容量与 OS |
| EKS on nodes | Kubernetes 对象 | AWS 托管控制面；节点及集群组件责任看配置 |
| Fargate | ECS Task／受支持 EKS Pod | 不直接管理承载主机；能力与组合有范围限制 |
| Lambda 默认类型 | Invocation／Execution environment | Firecracker 隔离；单环境同一时刻最多一次调用 |
| Lambda Managed Instances | Invocation／Capacity provider 等 | EC2 Nitro／容器及多并发；不是默认 Lambda 同一模型 |

**追问方向**：为什么把函数的 Reserved Concurrency 设为 100，不代表始终有 100 个已经完成初始化的环境？为什么共享全局变量的并发风险还要区分 Lambda 计算类型？

**资料**：[ECS][aws-ecs]、[EKS][aws-eks]、[Lambda 隔离][aws-lambda-isolation]、[执行环境生命周期][aws-lambda-lifecycle]、[Managed Instances][aws-lambda-managed]、[Firecracker 公开说明][aws-firecracker]。

---

<a id="q25"></a>
### 25. S3、EBS、EFS 有什么区别？对象、块、文件存储的访问方式与可用区边界是什么？

**预估流行度**：⭐⭐⭐⭐⭐

**标准答案要点**

- **S3 提供对象 API，核心身份是 bucket 与 key。** 应用通常经 HTTP／SDK PUT／GET 对象，不是拿到一个裸磁盘块设备。即便通过文件式适配层使用，也不能无条件假定具有完整 POSIX 的原地修改、目录重命名和事务语义；不同 bucket 类型还可能有专门能力。
- **EBS 提供持久块设备，文件系统语义主要由客体 OS 和应用实现。** 实例看到逻辑块设备，可格式化文件系统或交给数据库使用；性能还受卷配置、实例 EBS 带宽和访问模式影响。是否随实例终止删除看具体附件属性，不是所有卷统一自动消失。
- **EFS 提供托管网络文件系统。** 客户端按 NFSv4 等协议使用共享目录和文件，适合多客户端文件访问；身份、权限、缓存和应用锁仍需正确配置。服务管理文件存储基础设施，不表示它自动成为任意数据库的理想存储引擎。
- **访问接口不同，不能直接用一个“哪个更快”概括。** EBS 关注块 I/O 延迟、IOPS 和吞吐，EFS 还涉及网络文件操作及元数据，S3 关注对象请求、并发和传输模式。小随机写、共享文件与大对象分发的工作负载并不具有同一个比较基准。
- **常规 EBS 卷有 AZ 附件边界，文件／对象产品则要看类型。** 普通 EBS 由同 AZ 实例使用；通过 snapshot 在另一 AZ 新建卷不等于把原卷直接跨 AZ 挂载。EFS 有 Regional 与 One Zone，S3 的区域冗余范围也取决于 storage class／bucket 类型。
- **Multi-Attach 不等于跨 AZ 复制。** 它在受支持的卷型、实例和配置下允许多个实例访问相应卷，仍需遵守其 AZ 范围和写入协调要求。普通文件系统不因云盘可以多附加就自动变成安全的集群文件系统。
- **专门的 EBS Multi-AZ 卷要按独立模型理解。** 它有 active／standby AZ 副本，正常同步复制时确认写覆盖两边，standby 在切换前不提供常规 active I/O。若进入 out-of-sync 仍可能在 active 上继续写，此时不能机械承诺始终零 RPO；附件、切换与 catch-up 状态需核对。
- **可持久、冗余与可恢复依然不是同义词。** 误删或应用写坏数据可能被正常复制；备份／版本／快照还要有独立恢复流程。S3 的单对象强一致也不使多个对象形成数据库事务，EFS 的共享目录也不自动提供应用层分布式事务。

| 服务 | 主要接口 | 常见共享与故障域边界 |
|---|---|---|
| S3 | 对象 API | 不是通用 POSIX；冗余范围看存储类型 |
| 常规 EBS | 块设备 | 普通附件同 AZ；快照恢复是新资源操作 |
| EFS | 网络文件系统 | Regional／One Zone 需区分；并发协调仍需应用设计 |
| EBS Multi-Attach | 受支持卷的多附件 | 不等于跨 AZ；不自动保证多写者文件系统安全 |
| EBS Multi-AZ | active／standby 块存储 | 同步／失同步、切换与附件状态决定实际保证 |

**追问方向**：为什么“把 EBS 打开 Multi-Attach”既不自动实现跨 AZ 容灾，也不保证两个数据库实例同时写同一文件系统是安全的？

**资料**：[S3][aws-s3]、[EBS][aws-ebs]、[EFS][aws-efs]、[EBS Multi-Attach][aws-ebs-multi-attach]、[EBS Multi-AZ][aws-ebs-multi-az]。

---

<a id="q26"></a>
### 26. ALB、NLB、CLB 有什么区别？L4／L7、TLS 终止、健康检查与后端连接如何工作？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **ALB 面向应用层请求路由。** 它理解受支持的 HTTP／HTTPS 等语义，可按 Host、Path 等规则选择 target group；客户端连接与后端连接是不同连接。不要把 ALB 想成只修改目的 IP、完全不处理请求的简单路由器。
- **NLB 主要面向传输层连接／流。** 常见监听支持 TCP、UDP、TLS 等场景，按相应流选择目标，不提供与 ALB 相同的 HTTP Host／Path 路由。L4 不等于“不可能解密 TLS”：NLB 的 TLS listener 可以终止 TLS，TCP listener 则可转发加密字节。
- **CLB 是历史一代产品，不能简单归类为只支持 L4。** 它具有相应 TCP／SSL 与 HTTP／HTTPS 能力，但规则、target group 和现代协议能力与 ALB／NLB 不同。新需求通常按 ALB 或 NLB 能力选择，迁移时仍需核对旧系统实际配置。
- **TLS 终止位置决定连接边界。** 在 ALB／NLB TLS listener 终止客户端 TLS 后，后端可以再使用独立加密连接，也可以使用受控的明文网络；这不是一条端到端不被中间层解密的原连接。证书、协议、身份认证和后端加密应分别说明。
- **入口 IP 与源地址行为不能一概而论。** NLB 可提供相应 AZ 的静态地址与受支持的 EIP 配置；ALB 通常应使用其 DNS 名，不硬编码解析出的某个 IP。后端是否直接看到客户端 IP 取决于产品、目标类型与配置；ALB 常用转发头表达来源，不能盲目信任任意客户端自带的头。
- **Target group 定义目标及健康检查，注册不等于立即可服务。** 检查协议、路径、端口、超时与阈值影响目标状态；健康只代表满足该检查，不证明所有业务依赖都正确。过浅检查可能放入坏目标，过深检查则可能把共享依赖故障放大成全部后端不健康。
- **全部不健康不一定等于彻底停止发流量。** ALB 在 target group 的所有已注册目标都不健康等场景会 fail open，继续按算法向它们路由；这与没有注册目标是不同状态。不能用“配了 health check”就保证坏目标永远收不到请求。
- **排空、连接寿命与跨 AZ 配置影响实际可用性。** Deregistration／draining 给在途工作退出窗口，但不保证任意长连接立即迁移；跨区分配和后端容量又取决于产品及配置。负载均衡不自动复制会话数据，也不保证请求被严格平均分配。

| 产品 | 常见路由粒度 | TLS 与典型边界 |
|---|---|---|
| ALB | HTTP 等请求、Host／Path 规则 | 可终止 TLS；前后端是独立连接 |
| NLB | TCP／UDP 等连接或流 | TLS listener 可终止；TCP 可透传 TLS |
| CLB | 历史 L4／L7 监听能力 | 不应套用现代 ALB／NLB 全部功能 |

```text
ALB HTTPS：客户端 TLS → ALB 解密／请求路由 → 独立后端连接
NLB TCP：  客户端连接／加密字节 → 按流转发 → 后端
NLB TLS：  客户端 TLS → NLB 终止 → 按配置建立后端连接
```

**追问方向**：为什么“NLB 属于 L4”不能推导出“NLB 永远不终止 TLS”？为什么所有目标健康检查失败时也可能继续收到流量？

**资料**：[ELB 产品类型][aws-elb]、[ALB][aws-alb]、[NLB][aws-nlb]、[ALB target health 与 fail-open][aws-alb-health]。

---

<a id="q27"></a>
### 27. Multi-AZ 与 Multi-Region 有什么区别？如何理解故障域、RTO、RPO 和数据复制？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **AZ 与 Region 是不同层次的故障域。** 一个 Region 包含多个 AZ，AZ 由相应隔离基础设施构成；同 Region 多 AZ 主要应对区域内局部故障。Multi-Region 才进一步覆盖相应区域级事件，但不意味着所有依赖都随之独立。
- **RTO 是恢复服务所允许的时间目标，RPO 是可接受的数据恢复点差距。** RTO 要包括检测、决策、切流、容量和应用恢复；RPO 要看已经确认的写入在恢复站点还保留多少。它们是设计与验证目标，不是仅添加一个 Multi-AZ 标签就得到的 SLA。
- **跨 AZ 部署计算，不自动复制状态。** 多个 EC2／Pod 可以分散在不同 AZ，但单 AZ 卷、某个 NAT 路径、主数据库、密钥或集中配置仍可能构成依赖。每种存储产品的复制与附件范围要独立核对，不从副本数量猜测数据故障域。
- **同步与异步复制交换不同的延迟和可用性成本。** 同步确认可在其正常保证条件下降低已确认数据丢失，但增加跨站点 RTT 并依赖相应副本／多数派；异步复制可保持本地写入，却在灾难时存在尚未复制的窗口。失同步降级状态也必须进入 RPO 分析。
- **主备切换还需要防止旧主继续写。** DNS 或 LB 切流不会自动撤销旧站点的写权限；网络分区下可能发生 split-brain。需要合适的选主、租约／fencing、写入口控制与数据确认，而不是只把所有 Region 的入口都设为可访问。
- **Multi-Region 恢复方案有不同容量与控制面依赖。** Backup／restore、pilot light、warm standby、hot standby／active-active 在预部署程度上不同；灾难时再创建实例或扩大 ASG 会依赖相关控制面。预置可承载容量提高静态稳定性，但成本也更高。
- **全链路依赖和一致性必须跨站点设计。** 镜像、凭证、KMS、网络、证书、配额、服务端点与权限均可能影响第二 Region；多活写入还需冲突、顺序、幂等与合并策略。不能假定跨区域复制存在就已经完成全部数据与安全治理。
- **容灾必须验证恢复与回切，而非只验证第二站点能启动。** 定期测量端到端 RTO／RPO，检查备份可读性、容量、复制落后和故障注入后的业务状态；回切也要处理新写与数据收敛。复制会正常传播误删或坏数据，因此不能替代独立备份。

| 方案 | 预部署程度 | 主要恢复动作／代价 |
|---|---|---|
| Backup／restore | 保存备份与恢复材料 | 重建资源并恢复数据；需要验证耗时 |
| Pilot light | 保留核心系统／数据 | 启动或补建其他组件，再扩容 |
| Warm standby | 缩小但可工作的完整系统 | 主要扩大容量；仍有扩容依赖 |
| Hot standby／active-active | 足量待命或同时服务 | 降低容量恢复等待；成本和一致性复杂度更高 |

**追问方向**：两个 Region 都部署了应用、S3 也配置跨区域复制，为什么仍不能据此声称 RPO=0 且任何 Region 故障都能立即恢复？

**资料**：[AZ 故障隔离][aws-az-isolation]、[AWS 灾难恢复方案][aws-disaster-recovery]、[S3 一致性范围][aws-s3]。

---

<a id="q28"></a>
### 28. EC2 Auto Scaling 如何扩缩容？指标、目标跟踪、实例预热、健康检查与生命周期钩子如何协作？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **ASG 持续维护所需容量，而不是只在 CPU 高时加机器。** Min／Max／Desired 描述容量边界与目标，容量可按实例数或受支持的容量单位表达；不健康实例替换、AZ 分布和手动变更也会触发活动。EC2 ASG 的区域内扩缩容不是自动跨 Region 灾备。
- **Launch Template 等决定实例能否真正启动并入组。** AMI、实例类型、网络、IAM、磁盘与初始化影响新容量；配额、子网地址或启动失败可使目标容量无法兑现。实例显示 InService，也不自动证明应用已接入 LB 且完成业务预热。
- **Target tracking 调整容量以接近选定负载目标。** 平均 CPU、每目标请求数或合适的每工作者积压指标可表达单位容量利用率；仅用总请求数可能不满足比例关系。它不是“每超一次阈值固定加一台”；step、simple、scheduled 和 predictive scaling 又有不同输入与规则。
- **多个目标跟踪策略通常优先保障可用性。** 不同指标的任一策略需要扩容即可推动 scale-out，scale-in 则需所有启用缩容部分的目标跟踪策略都同意。应避免指标与实际瓶颈脱节，例如数据库已饱和时增加应用实例可能只增加数据库连接压力。
- **Warmup 防止未稳定实例扭曲动态伸缩判断。** 配置默认预热后，新实例到达 InService 的一段时间内可暂不参与相关聚合指标，动态缩容也会受保护。Warmup、simple scaling 的 cooldown、健康检查 grace period 是不同概念，不能假定都共享一个固定默认秒数。
- **健康检查与替换独立于负载扩容。** ASG 可以结合 EC2 与已启用的 ELB 等检查替换不健康实例，即使 Desired 不变；health check grace period 给初始化窗口，但不是应用最终健康保证。排查反复替换要看启动、检查及活动记录，而不只看 CPU 曲线。
- **Lifecycle hook 为初始化和退出提供受控等待点。** Pending:Wait 等可等待配置完成，Terminating:Wait 等可协同退出清理；程序通过 heartbeat／完成操作推进流程，超时按配置处理。它不是无限期暂停器，失败动作和外部通知也要有幂等及重试设计。
- **缩容安全要结合应用与编排器。** 处理目标 deregistration／排空、在途任务和数据持久化，并理解 scale-in protection 不等于免于所有健康替换。EKS 节点 ASG 扩容、Pod HPA 与节点 drain 属于协作的不同控制环，节点增加不会自动创建更多业务 Pod。

| 时间／机制 | 主要作用 | 不应替代为 |
|---|---|---|
| Instance warmup | 稳定相关指标与动态伸缩判断 | 应用健康检查的全部逻辑 |
| Cooldown | 相应简单伸缩策略的等待／抑制 | 所有策略统一启动计时器 |
| Health check grace period | 避免初始化期间过早健康替换 | 永久忽略真实故障 |
| Lifecycle hook | 为初始化／退出设置等待与完成协议 | 自动完成业务排空或无限等待 |

```text
指标／计划／健康变化 → 更新或维护目标容量
                    → 启动实例 → 初始化／hook → InService／warmup
                    → 健康与负载持续观察 → 替换或安全缩容
```

**追问方向**：为什么刚启动实例的 CPU 很高，不应立即把它当作稳定容量的负载样本？为什么增加 EKS 节点数不等于增加 Deployment 的副本数？

**资料**：[EC2 Auto Scaling][aws-autoscaling]、[目标跟踪][aws-target-tracking]、[默认实例预热][aws-asg-warmup]、[Lifecycle hooks][aws-asg-hooks]。

---

<a id="q29"></a>
### 29. S3 的一致性到底保证什么？强一致性、单对象原子性、版本控制与跨区域复制有什么边界？

**预估流行度**：⭐⭐⭐⭐

**标准答案要点**

- **S3 对对象 PUT／DELETE 及相应后续读取提供强一致性。** 包括新对象、覆盖与删除，成功响应后发起的相关 GET／HEAD／LIST 可观察已提交结果；不能继续背诵“覆盖和删除只有最终一致”。这里讨论源 bucket 的对象操作，读取指定历史版本又是另一种明确请求。
- **单 key 更新是原子的，不暴露半个新对象。** 并发读取可以看到旧对象或完整新对象，但不应看到拼接的半写内容；在成功写响应后发起且没有后续覆盖时，读取应符合已提交新状态。这不要求客户端拿到存储内部的复制实现细节。
- **单对象保证不会自动扩展成多个 key 的事务。** 先写 A 再写 B 的过程中，读者可以合法看到新 A 和旧 B；多页 LIST 遍历也不是跨所有页面锁住整个 bucket 的事务快照。需要业务提交标记、manifest 或其他事务设计表达一组对象的完整性。
- **并发读改写仍需条件与冲突处理。** 不带条件的多个写者不能靠“读强一致”防止覆盖竞争；`If-None-Match` 可在适用场景限制只创建不存在的当前对象，`If-Match` 可检查当前 ETag 再写。冲突和请求超时要确认结果，不能直接假定第一次写没有生效。
- **Versioning 提供版本保留，不提供跨 key 事务。** 启用后可保留不同 VersionId，普通删除通常增加 delete marker；指定旧版本读取与永久删除版本是不同操作。生命周期或显式版本删除仍能移除历史，版本控制也不等于所有误操作永远可恢复。
- **Multipart 与 ETag 不应按普通文件直觉推断。** Multipart upload 的各 part 上传不等于最终对象已整体发布，完成后才形成相应对象；ETag 在分段上传、加密等配置下不能无条件当作整个对象的 MD5，也不是永远唯一的业务版本编号。
- **跨区域复制与源站强一致是不同时间线。** CRR 等复制通常异步，源 bucket 写成功不等于目标 Region 已完成复制；目标可见性还要看复制状态、规则与权限。强一致不自动给灾备站点零 RPO，也不保证所有事件消费者已经处理该对象。
- **缓存和其他控制状态具有各自的保证。** CloudFront／代理缓存、客户端缓存、DNS、IAM 或 bucket 配置传播不因对象强一致就被立即刷新；事件投递也不因此变成 exactly-once。应明确是在读源对象、读副本、读缓存还是读事件处理结果，才能讨论一致性。

```text
初始：A=0，B=0
写者：PUT A=1 成功 →（间隔）→ PUT B=1 成功
读者在间隔读取：A=1、B=0 —— 两个对象都强一致，但没有跨对象事务

源 bucket PUT 成功 → 源站后续读取可见
                  └─ 异步复制 → 目标 Region 稍后形成对应版本
```

**追问方向**：如果两个进程同时 GET 一个计数对象、加一后 PUT，为什么 S3 强一致仍不能保证最终增加两次？如何用条件写或更合适的状态系统处理？

**资料**：[S3 一致性模型][aws-s3]、[S3 条件写][aws-s3-conditional]。

---

<a id="q30"></a>
### 30. Route 53 如何实现 DNS 路由与故障切换？TTL、缓存、Alias 与健康检查为什么影响切换时间？

**预估流行度**：⭐⭐⭐

**标准答案要点**

- **Route 53 在这里是权威 DNS 决策系统，不是逐请求反向代理。** 它回答域名查询，客户端获得地址后直接连接对应服务；递归解析器、OS 与应用可能缓存答案。Route 53 改变后续 DNS 选择，不会自动接管已经建立的业务连接。
- **路由策略影响答案选择，不保证业务请求精确分配比例。** Simple、Weighted、Latency、Failover、Geolocation 等有不同输入；Weighted 针对 DNS 选择而非每个 HTTP 请求，Latency 不是测量每个后端当前 CPU。解析器位置、缓存和连接复用都会影响用户实际流量。
- **健康判断独立运行，不是每次 DNS 查询都现场探测。** Endpoint health check、CloudWatch alarm 等可提供状态；Alias 的 Evaluate Target Health 可在受支持目标上使用对应资源健康。直接公网探测与私网健康监控的方式不同，要选择可达的检查路径。
- **Failover 要理解全部不健康时的具体规则。** 通常主健康时返回主，主不健康且备健康时返回备；在官方所述主备都配置健康检查的 failover 场景，两者都不健康时仍返回主。不能假定“不健康就永远不返回地址”或自动变成 NXDOMAIN。
- **Alias 是 Route 53 扩展，不是普通 CNAME 的同义词。** 受支持 Alias 可用于 zone apex，并返回目标对应地址；普通 CNAME 受 apex 已有 SOA／NS 等规则限制。Alias 目标范围、记录类型与健康评估有约束，不是任意外部域名都能照搬同一种配置。
- **TTL 控制愿意遵守它的缓存保留答案多久。** 降低 TTL 可缩短部分旧答案保留，但增加查询与处理开销，不会强制清除所有客户端缓存；Alias 的 TTL 通常取自相应目标而非自由填写。长连接和应用自有缓存也可以让旧站点继续被使用。
- **切换时间是端到端链路，不只是一个 TTL 数值。** 故障检测间隔／阈值、健康状态选择、解析器缓存、客户端重新解析与连接重试、备用容量都贡献时间。DNS 没有一个对所有客户端同时生效的全局瞬时切换屏障。
- **故障切换还要确认目标真正能承担业务。** 备用 Region 的数据、证书、权限、网络和容量必须就绪；TCP 健康可能不足以证明业务可写。DNS 切流不能替代旧主 fencing、数据一致性或回切设计，监控应观察实际用户请求和业务状态。

```text
应用 → 递归 DNS／缓存 → Route 53 权威选择 → 返回地址
应用 ──────────────────────────────────→ 目标服务
                                            ↑
新 DNS 答案不会自动把旧的长期连接迁移到这里
```

| 因素 | 对切换的影响 | 不具备的保证 |
|---|---|---|
| Health check | 决定何时判断故障 | 不等于所有业务依赖均健康 |
| DNS routing policy | 决定后续答案选择 | 不精确调度每个业务请求 |
| TTL／缓存 | 决定部分旧答案保留 | 不强制所有客户端立刻重新解析 |
| 连接重试与备用容量 | 决定用户是否恢复成功 | 不是单靠 DNS 能完成 |

**追问方向**：把 TTL 设为 10 秒，为什么仍不能保证故障后所有用户在 10 秒内切到备用 Region？如果主备健康检查都失败，又应期待什么行为？

**资料**：[Route 53 路由策略][aws-route53-routing]、[DNS 故障切换][aws-route53-health]、[Alias 与普通记录][aws-route53-alias]、[健康状态下的记录选择][aws-route53-selection]。

---

## 四、常见错误说法速查

下面的错误说法用于检查回答边界，不是对任何具体部署的漏洞报告；正确口径仍应结合本文开头的版本和运行范围。

| 编号 | 常见错误说法 | 正确口径 | 对应题 |
|---|---|---|---|
| 01 | 容器镜像包含独立 Linux 内核，所以与虚拟机隔离完全相同 | Linux 容器使用所在主机内核；Namespace／Cgroups 分别提供视图隔离和资源约束 | [01](#q01) |
| 02 | 在下一层删除文件，就能擦掉先前镜像层中的数据 | 通常用上层遮挡下层；历史层仍可能保留数据，不能据此处理密钥 | [02](#q02) |
| 03 | Dockerfile 写 EXPOSE 就自动开放宿主机端口 | EXPOSE 是元信息；发布端口、路由及防火墙另行配置 | [03](#q03) |
| 04 | shell 形式启动时 SIGTERM 一定自动到达应用 | shell 可能成为 PID 1；需要正确 exec、信号处理和子进程回收 | [04](#q04) |
| 05 | 数据放进 Volume 就同时拥有备份、跨节点和事务保证 | 卷生命周期独立不等于这些能力；还要看驱动、故障域及应用协议 | [05](#q05) |
| 06 | 退出码 137 一定是 OOM；CPU limit 会把进程固定在某个核 | 137 通常只表达 SIGKILL；带宽配额、CPU affinity 和 OOM 需分别判断 | [06](#q06) |
| 07 | 每个容器一直运行在一个常驻 runc 进程中 | runc 创建／启动操作后可以退出；shim／管理层继续处理生命周期 | [07](#q07) |
| 08 | 非 root 容器即使挂载高权限 Docker socket 也天然安全 | 管理 API、敏感挂载与 capability 组合可能带来更高权限 | [08](#q08) |
| 09 | scheduler 创建和启动所有容器 | 控制器创建对象，scheduler 选择节点，kubelet／runtime 才运行容器 | [09](#q09) |
| 10 | preStop 结束后才开始完整的 Pod 退出宽限计时 | preStop 消耗同一份期限；摘流和节点退出还存在异步传播 | [10](#q10) |
| 11 | LoadBalancer 必定经 NodePort，Service 数据包必定经 kube-proxy 用户进程 | 可有直达后端模式；kube-proxy 主要配置内核规则，也可被替代 | [11](#q11) |
| 12 | Deployment 超过 progress deadline 就自动回滚业务与数据 | 原生机制主要报告进度失败；回滚模板也不撤销外部副作用 | [12](#q12) |
| 13 | 有 toleration 就一定被调度到带该 taint 的节点 | 容忍只是解除匹配排斥；资源、亲和性和其他约束仍需满足 | [13](#q13) |
| 14 | Guaranteed Pod 永不 OOM、永不驱逐 | QoS 影响资源与保护语义，但不免于真实超限、节点故障或压力 | [14](#q14) |
| 15 | DNS 成功就证明 CNI、Service 和 NetworkPolicy 全部正确 | 名称解析、目标发现、路由、策略和健康是独立层次 | [15](#q15) |
| 16 | ReadWriteOnce 表示只能有一个 Pod 访问 | 常规 RWO 是单节点范围；受支持 CSI 的 RWOP 才限制单 Pod | [16](#q16) |
| 17 | Secret 的 Base64 就是加密，更新后环境变量会热刷新 | Base64 可逆；静态加密需实际配置，进程环境不会被 API 自动改写 | [17](#q17) |
| 18 | resync 必定重发 List，每个事件又只会被处理一次 | resync 可重新处理本地缓存；事件可合并，reconcile 必须幂等 | [18](#q18) |
| 19 | RoleBinding 引用 ClusterRole 就给 Subject 全集群权限 | 授予范围仍是 RoleBinding 所在 namespace | [19](#q19) |
| 20 | etcd 强一致，所以所有 Informer 在任何时刻都读到最新值 | KV 保证与 Watch／缓存延迟不同；历史窗口和恢复也需处理 | [20](#q20) |
| 21 | Permissions boundary 或 SCP 中的 Allow 单独就授予调用权限 | 它们主要约束适用授权；还要有实际允许来源并无适用显式 Deny | [21](#q21) |
| 22 | 所有 NAT Gateway 都必须在一个指定子网里，也能接受公网主动入站 | 先区分 Zonal／Regional 与 Public／Private；普通出网 NAT 不是入站服务 | [22](#q22) |
| 23 | NACL 双向都允许目的端口 443 就足以返回 HTTPS 响应 | 返回包目的端口通常是客户端临时端口，无状态 ACL 要显式允许 | [23](#q23) |
| 24 | 所有 Lambda 都是一个 Firecracker 环境同时一次调用 | 这是默认计算类型模型；Managed Instances 的隔离和多并发不同 | [24](#q24) |
| 25 | EBS Multi-Attach 等于跨 AZ 复制和安全多写者文件系统 | Multi-Attach 与专门 Multi-AZ 卷不同；并发协调仍需应用／文件系统 | [25](#q25) |
| 26 | NLB 属于 L4，所以永远不终止 TLS | TLS listener 可以终止 TLS；TCP listener 可透传加密字节 | [26](#q26) |
| 27 | 有两个 Region 和复制配置，就自动获得零 RPO 和瞬时恢复 | 复制模式、容量、依赖、切流与旧主隔离共同决定 RPO／RTO | [27](#q27) |
| 28 | Warmup、cooldown 和 health grace 是同一个计时器 | 它们服务不同控制阶段；Lifecycle hook 也不自动完成应用退出协议 | [28](#q28) |
| 29 | S3 强一致意味着多对象事务和跨区域副本同步确认 | 单对象读写保证不扩展为跨 key 事务、同步 CRR 或无缓存延迟 | [29](#q29) |
| 30 | TTL=10 秒保证故障后所有用户 10 秒切换 | 检测、缓存、长连接、重试与备用容量都可能扩大恢复时间 | [30](#q30) |

## 五、官方资料与源码导航

### Docker、Linux 与容器运行时

| 复核主题 | 入口 | 阅读重点 |
|---|---|---|
| Namespace 与资源隔离 | [Linux namespaces][linux-namespaces]、[cgroup v2][linux-cgroup] | `clone`／`setns`、PID 视图、`cpu.max`、`memory.max`、`memory.oom.group` |
| 镜像及写时复制 | [OverlayFS][docker-overlayfs]、[containerd image store][docker-image-store] | lower／upper、copy-up、whiteout、graph driver 与 snapshotter 区别 |
| 构建缓存与入口 | [缓存失效][docker-cache]、[Dockerfile][dockerfile] | COPY 校验、mtime、多阶段依赖、CMD／ENTRYPOINT、STOPSIGNAL |
| 网络及端口发布 | [bridge][docker-bridge]、[overlay][docker-overlay-network]、[防火墙][docker-firewall] | veth／bridge、隧道封装、DNAT／SNAT、iptables／nftables 后端 |
| 数据挂载 | [Volume][docker-volumes]、[Bind Mount][docker-bind-mounts]、[tmpfs][docker-tmpfs] | 回收、空卷初始化、目录遮挡、主机路径、内存与 swap |
| 运行时资源限制 | [Docker resources][docker-resources] | CPU quota、shares／weight、memory／swap、OOM 诊断 |
| 进程启动链 | [Docker 概览][docker-overview]、[containerd Runtime v2][containerd-runtime]、[runc][runc] | API／daemon、task、shim、OCI 配置、退出传播 |
| 权限边界 | [seccomp][docker-seccomp]、[Rootless][docker-rootless] | 系统调用、身份映射、daemon 特权与额外运行条件 |

### Kubernetes 控制面、节点与网络存储

| 复核主题 | 入口 | 阅读重点 |
|---|---|---|
| 控制器与运行时 | [Controller][kubernetes-controllers]、[CRI][kubernetes-cri] | 期望状态、API 更新、节点 sandbox 与容器生命周期分工 |
| Pod 状态和终止 | [Lifecycle][kubernetes-pod-lifecycle]、[Probes][kubernetes-probes]、[Termination][kubernetes-termination]、[Hooks][kubernetes-hooks] | phase／state／reason、重启、preStop、宽限计时、sidecar 顺序 |
| Service 与网络 | [Service][kubernetes-service]、[虚拟 IP 与代理][kubernetes-proxy]、[网络模型][kubernetes-network] | EndpointSlice、连接跟踪、代理模式、Local／Cluster 与直达目标 |
| DNS 与隔离策略 | [DNS][kubernetes-dns]、[NetworkPolicy][kubernetes-network-policy] | 服务域名、headless、ingress／egress、选择器与插件支持 |
| 发布控制 | [Deployment][kubernetes-deployment] | 新旧 ReplicaSet、可用性、取整规则、终止资源与回滚边界 |
| 调度约束 | [Framework][kubernetes-scheduler]、[Affinity][kubernetes-affinity]、[Taints][kubernetes-taints] | Filter／Score、Reserve／Bind、required／preferred、OR／AND 与容忍 |
| 资源及节点压力 | [Resources][kubernetes-resources]、[QoS][kubernetes-qos]、[Eviction][kubernetes-eviction] | request／limit、Pod 级资源、OOM 与驱逐排序 |
| 持久卷供给 | [PV／PVC][kubernetes-volumes]、[StorageClass][kubernetes-storage-class] | Immediate／WaitForFirstConsumer、CSI、访问模式、拓扑与回收 |
| 配置投影 | [ConfigMap][kubernetes-configmap]、[Secret][kubernetes-secret]、[AtomicWriter][kubernetes-atomic-writer] | 环境变量、异步目录更新、`..data` 链接、subPath、静态加密 |
| 控制器客户端源码 | [sample-controller][kubernetes-sample-controller]、[Reflector][kubernetes-reflector] | cache sync、Lister／Indexer、Workqueue、WatchList／重试、幂等 |
| 访问控制 | [Access control][kubernetes-access]、[RBAC][kubernetes-rbac] | 认证、授权、准入、RoleBinding／ClusterRoleBinding 范围 |
| 存储一致性 | [etcd 3.6 guarantees][etcd-guarantees] | 线性一致、serializable、revision、事务、Watch 与历史窗口 |

### AWS 资源模型与服务保证

| 复核主题 | 入口 | 阅读重点 |
|---|---|---|
| 身份及权限 | [IAM evaluation][aws-iam-evaluation]、[STS AssumeRole][aws-assume-role]、[Boundaries][aws-iam-boundaries] | trust、session、显式 Deny、条件、允许来源与约束边界 |
| VPC 出入路径 | [IGW][aws-igw]、[NAT][aws-nat]、[Regional NAT][aws-regional-nat] | 公网地址、出网转换、Public／Private、availability mode |
| 网络访问控制 | [SG／NACL 对比][aws-network-security]、[NACL][aws-nacl] | 有状态／无状态、规则顺序、返回临时端口 |
| 容器与函数计算 | [ECS][aws-ecs]、[EKS][aws-eks]、[Lambda isolation][aws-lambda-isolation]、[Lifecycle][aws-lambda-lifecycle]、[Managed Instances][aws-lambda-managed]、[Firecracker][aws-firecracker] | 编排与承载分离、默认 Lambda 和 Managed Instances 资源／并发模型 |
| 对象、块、文件存储 | [S3][aws-s3]、[EBS][aws-ebs]、[EFS][aws-efs]、[Multi-Attach][aws-ebs-multi-attach]、[Multi-AZ][aws-ebs-multi-az] | 接口、AZ、共享写入、active／standby 与失同步状态 |
| 负载均衡 | [ELB types][aws-elb]、[ALB][aws-alb]、[NLB][aws-nlb]、[Target health][aws-alb-health] | 请求／流路由、TLS 终止、来源地址、draining、fail-open |
| 可用性与灾备 | [AZ boundaries][aws-az-isolation]、[Disaster recovery][aws-disaster-recovery] | 故障域、RTO／RPO、预置容量、复制与控制面依赖 |
| 伸缩反馈 | [Auto Scaling][aws-autoscaling]、[Target tracking][aws-target-tracking]、[Warmup][aws-asg-warmup]、[Hooks][aws-asg-hooks] | 单位容量负荷、多策略、健康替换、等待与完成协议 |
| 对象写入正确性 | [S3 consistency][aws-s3]、[Conditional writes][aws-s3-conditional] | 单 key 原子性、If-Match／If-None-Match、版本、CRR 与事务边界 |
| DNS 故障切换 | [Routing][aws-route53-routing]、[Health][aws-route53-health]、[Alias][aws-route53-alias]、[Record selection][aws-route53-selection] | 权威答案、缓存、目标健康、全部不健康时的选择及切换时间 |

> 代码与流程图为机制示意，不是已经执行并验证的运行实验。源码链接使用当前维护分支，复核某个具体部署时应切换到相应 tag／版本；AWS 特性还需确认 Region、配额和具体资源支持。

[linux-namespaces]: https://man7.org/linux/man-pages/man7/namespaces.7.html
[linux-cgroup]: https://www.kernel.org/doc/html/latest/admin-guide/cgroup-v2.html
[docker-overview]: https://docs.docker.com/engine/docker-overview/
[dockerfile]: https://docs.docker.com/reference/dockerfile/
[docker-image-store]: https://docs.docker.com/engine/storage/containerd/
[docker-overlayfs]: https://docs.docker.com/engine/storage/drivers/overlayfs-driver/
[docker-cache]: https://docs.docker.com/build/cache/invalidation/
[docker-bridge]: https://docs.docker.com/engine/network/drivers/bridge/
[docker-overlay-network]: https://docs.docker.com/engine/network/drivers/overlay/
[docker-firewall]: https://docs.docker.com/engine/network/packet-filtering-firewalls/
[docker-volumes]: https://docs.docker.com/engine/storage/volumes/
[docker-bind-mounts]: https://docs.docker.com/engine/storage/bind-mounts/
[docker-tmpfs]: https://docs.docker.com/engine/storage/tmpfs/
[docker-resources]: https://docs.docker.com/engine/containers/resource_constraints/
[docker-seccomp]: https://docs.docker.com/engine/security/seccomp/
[docker-rootless]: https://docs.docker.com/engine/security/rootless/
[containerd-runtime]: https://raw.githubusercontent.com/containerd/containerd/main/docs/runtime-v2.md
[runc]: https://raw.githubusercontent.com/opencontainers/runc/main/README.md

[kubernetes-controllers]: https://kubernetes.io/docs/concepts/architecture/controller/
[kubernetes-cri]: https://kubernetes.io/docs/concepts/containers/cri/
[kubernetes-pod-lifecycle]: https://kubernetes.io/docs/concepts/workloads/pods/pod-lifecycle/
[kubernetes-probes]: https://kubernetes.io/docs/concepts/configuration/liveness-readiness-startup-probes/
[kubernetes-termination]: https://kubernetes.io/docs/concepts/workloads/pods/pod-termination/
[kubernetes-hooks]: https://kubernetes.io/docs/concepts/containers/container-lifecycle-hooks/
[kubernetes-service]: https://kubernetes.io/docs/concepts/services-networking/service/
[kubernetes-proxy]: https://kubernetes.io/docs/reference/networking/virtual-ips/
[kubernetes-network]: https://kubernetes.io/docs/concepts/cluster-administration/networking/
[kubernetes-dns]: https://kubernetes.io/docs/concepts/services-networking/dns-pod-service/
[kubernetes-network-policy]: https://kubernetes.io/docs/concepts/services-networking/network-policies/
[kubernetes-deployment]: https://kubernetes.io/docs/concepts/workloads/controllers/deployment/
[kubernetes-scheduler]: https://kubernetes.io/docs/concepts/scheduling-eviction/scheduling-framework/
[kubernetes-affinity]: https://kubernetes.io/docs/concepts/scheduling-eviction/assign-pod-node/
[kubernetes-taints]: https://kubernetes.io/docs/concepts/scheduling-eviction/taint-and-toleration/
[kubernetes-resources]: https://kubernetes.io/docs/concepts/configuration/manage-resources-containers/
[kubernetes-qos]: https://kubernetes.io/docs/concepts/workloads/pods/pod-qos/
[kubernetes-eviction]: https://kubernetes.io/docs/concepts/scheduling-eviction/node-pressure-eviction/
[kubernetes-volumes]: https://kubernetes.io/docs/concepts/storage/persistent-volumes/
[kubernetes-storage-class]: https://kubernetes.io/docs/concepts/storage/storage-classes/
[kubernetes-configmap]: https://kubernetes.io/docs/concepts/configuration/configmap/
[kubernetes-secret]: https://kubernetes.io/docs/concepts/configuration/secret/
[kubernetes-atomic-writer]: https://raw.githubusercontent.com/kubernetes/kubernetes/master/pkg/volume/util/atomic_writer.go
[kubernetes-sample-controller]: https://raw.githubusercontent.com/kubernetes/sample-controller/master/controller.go
[kubernetes-reflector]: https://raw.githubusercontent.com/kubernetes/client-go/master/tools/cache/reflector.go
[kubernetes-access]: https://kubernetes.io/docs/concepts/security/controlling-access/
[kubernetes-rbac]: https://kubernetes.io/docs/reference/access-authn-authz/rbac/
[etcd-guarantees]: https://etcd.io/docs/v3.6/learning/api_guarantees/

[aws-iam-evaluation]: https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_policies_evaluation-logic.html
[aws-assume-role]: https://docs.aws.amazon.com/STS/latest/APIReference/API_AssumeRole.html
[aws-iam-boundaries]: https://docs.aws.amazon.com/IAM/latest/UserGuide/access_policies_boundaries.html
[aws-igw]: https://docs.aws.amazon.com/vpc/latest/userguide/VPC_Internet_Gateway.html
[aws-nat]: https://docs.aws.amazon.com/vpc/latest/userguide/vpc-nat-gateway.html
[aws-regional-nat]: https://docs.aws.amazon.com/vpc/latest/userguide/nat-gateways-regional.html
[aws-network-security]: https://docs.aws.amazon.com/vpc/latest/userguide/infrastructure-security.html
[aws-nacl]: https://docs.aws.amazon.com/vpc/latest/userguide/vpc-network-acls.html
[aws-ecs]: https://docs.aws.amazon.com/AmazonECS/latest/developerguide/Welcome.html
[aws-eks]: https://docs.aws.amazon.com/eks/latest/userguide/what-is-eks.html
[aws-lambda-isolation]: https://docs.aws.amazon.com/whitepapers/latest/security-overview-aws-lambda/lambda-isolation.html
[aws-lambda-lifecycle]: https://docs.aws.amazon.com/lambda/latest/dg/lambda-runtime-environment.html
[aws-lambda-managed]: https://docs.aws.amazon.com/lambda/latest/dg/lambda-managed-instances.html
[aws-firecracker]: https://aws.amazon.com/blogs/aws/firecracker-lightweight-virtualization-for-serverless-computing/
[aws-s3]: https://docs.aws.amazon.com/AmazonS3/latest/userguide/Welcome.html
[aws-ebs]: https://docs.aws.amazon.com/ebs/latest/userguide/ebs-volumes.html
[aws-efs]: https://docs.aws.amazon.com/efs/latest/ug/whatisefs.html
[aws-ebs-multi-attach]: https://docs.aws.amazon.com/ebs/latest/userguide/ebs-volumes-multi.html
[aws-ebs-multi-az]: https://docs.aws.amazon.com/ebs/latest/userguide/ebs-multi-az-volumes.html
[aws-elb]: https://docs.aws.amazon.com/elasticloadbalancing/latest/userguide/what-is-load-balancing.html
[aws-alb]: https://docs.aws.amazon.com/elasticloadbalancing/latest/application/introduction.html
[aws-nlb]: https://docs.aws.amazon.com/elasticloadbalancing/latest/network/introduction.html
[aws-alb-health]: https://docs.aws.amazon.com/elasticloadbalancing/latest/application/target-group-health-checks.html
[aws-az-isolation]: https://docs.aws.amazon.com/whitepapers/latest/aws-fault-isolation-boundaries/availability-zones.html
[aws-disaster-recovery]: https://docs.aws.amazon.com/whitepapers/latest/disaster-recovery-workloads-on-aws/disaster-recovery-options-in-the-cloud.html
[aws-autoscaling]: https://docs.aws.amazon.com/autoscaling/ec2/userguide/auto-scaling-benefits.html
[aws-target-tracking]: https://docs.aws.amazon.com/autoscaling/ec2/userguide/as-scaling-target-tracking.html
[aws-asg-warmup]: https://docs.aws.amazon.com/autoscaling/ec2/userguide/ec2-auto-scaling-default-instance-warmup.html
[aws-asg-hooks]: https://docs.aws.amazon.com/autoscaling/ec2/userguide/lifecycle-hooks.html
[aws-s3-conditional]: https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html
[aws-route53-routing]: https://docs.aws.amazon.com/Route53/latest/DeveloperGuide/routing-policy.html
[aws-route53-health]: https://docs.aws.amazon.com/Route53/latest/DeveloperGuide/dns-failover.html
[aws-route53-alias]: https://docs.aws.amazon.com/Route53/latest/DeveloperGuide/resource-record-sets-choosing-alias-non-alias.html
[aws-route53-selection]: https://docs.aws.amazon.com/Route53/latest/DeveloperGuide/health-checks-how-route-53-chooses-records.html
