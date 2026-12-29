# GTNut

[AENut](https://github.com/CrazyNutLz/AENut) 是配套的独立服务端 AE2 优化项目，按版本分别验证。

**配套核心**　[Crucible Nut](https://github.com/CrazyNutLz/Crucible) · [1.5.0 RC.1 核心说明](https://github.com/CrazyNutLz/Crucible/tree/nut/rc-1.5.0-1/nut/rc15) · [GTNut 开发分支](https://github.com/CrazyNutLz/GTNut/tree/dev/1.0)

Crucible Nut 负责服务端的世界调度和存档。GTNut 是可单独移除的服务端补丁，优化 GregTech 的供电需求判断、输电路径、机器库存访问和配方查询。二者在同一套 GTNH 隔离环境中验证。核心可以独立使用，GTNut 的兼容范围以本仓库的测试记录为准。

**推荐小范围试运行组合为 Crucible Nut 1.5.0 RC.1 和 GTNut 1.0.0-rc.5。** 使用核验过的 GregTech 5.09.54.265、UniMixins 0.3.1 和相同环境。先审核现场依赖、确认停机恢复点，再在同一维护窗口先放核心、后放补丁，中间无需启动。本次未部署。升级 GTNH 前先移除补丁并重新审查。

首次保留默认 `history` 和核心推荐监控。GTNut 只在启动完成时记一行，日常采用与 RC.2 逐字节相同的 19 个优化类。用离线工具合并核心刻窗口、慢刻和普通主线程栈。需要命中率和计时才在下一次维护时开启 `detail`。原路径 `compare` 对照仍须单独安排。

同核心的 256 维合成工业长测，正反两轮普通 MSPT 合计均值为无补丁 21.784 ms、RC.2 20.555 ms、RC.5 默认 20.112 ms。默认组比无补丁低约 7.7%。RC.2 和 RC.5 的相对快慢在两轮中反转，无法证明两者有稳定性能差异。现场承载量未知。AE 冷启动时序差异和旧 RC.4 采样开销详见报告。

- [统计口径、离线读取和可选对照](docs/性能统计.md)
- [试运行与回退](docs/试运行说明.md)
- [隔离测试、性能对照及风险](docs/验证报告.md)
- [整合包更新与兼容范围](docs/更新兼容.md)
- [研发记录](docs/研发记录.md)
- [测试计划](docs/测试计划.md)

本次隔离验证的服务端文件为 `GTNut-1.0.0-rc.5.jar`，SHA-256 为 `d6ca7ee5ba72d0f8599d9fd5a79828b3d710bdf75cf772537a6bea708eb3cf04`。仓库只提供源码和说明。试运行包在本地独立归档，不含原始 GTNH。

## 离线构建

JDK 21 与 Python 3.11+，仅用已备妥的开发副本。传入包含 `mods` 与 `libraries` 的目录和独立核心文件。下列为占位路径。

```text
python -B build.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar --path history --reference RC2.jar
python -B tools/test_report_history.py
python -B tools/test_report_stats.py
```

默认测试覆盖普通与详细两套实现、基础类与 Java 17 覆盖层、两种布局。可选 `--reference` 比较本地冻结的 RC.2 发行 JAR，要求编译出的 19 个热类及 Mixin 配置逐字节一致。复现实验使用 GraalVM JDK 21.0.9。探针变体只在编译期由 GTNut 自身源码生成。

输出位于 `build/`。在已经完成测试的干净 Git 工作树中，可以用 `python -B tools/package_rc.py --out ARCHIVES --tested-digest SHA256` 生成本地试运行包。传入已存在的独立输出目录和实际验证过的摘要。使用包内已写入摘要的清单比对工具，源码目录中的模板会拒绝直接放行。

测试从指定版本读取原始方法，临时类不会进入分发包。原有 JAR 只作为输入。未经验证的本地构建和研究分支不得用于试运行。发行包只有一个服务端 JAR，不含世界、原始 MOD、合成负载插件或自动部署程序。
