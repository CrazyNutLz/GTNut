# GTNut

**配套核心**　[Crucible Nut](https://github.com/CrazyNutLz/Crucible) · [1.5.0 RC.1 核心说明](https://github.com/CrazyNutLz/Crucible/tree/nut/rc-1.5.0-1/nut/rc15) · [GTNut 开发分支](https://github.com/CrazyNutLz/GTNut/tree/dev/1.0)

Crucible Nut 负责服务端的世界调度和存档。GTNut 是可单独移除的服务端补丁，优化 GregTech 的供电需求判断、输电路径、机器库存访问和配方查询。二者在同一套 GTNH 隔离环境中验证。核心可以独立使用，GTNut 的兼容范围以本仓库的测试记录为准。

**1.0.0-rc.2 已完成隔离验证，建议有条件地小范围试运行。** 验证使用 Crucible Nut 1.5.0 RC.1、GregTech 5.09.54.265 和 UniMixins 0.3.1。本次未部署正式服。先单独验收目标核心，再核对依赖、停机恢复点和开关。原始 MOD 文件保持不变。升级 GTNH 前先移除补丁，再在独立副本中核查新版本并完成差分测试和停服回读。

两轮 256 维度合成工业对照中，持续生产普通刻平均耗时分别低 4.10% 和 7.31%。等量合并为 21.494 → 20.288 ms，P99 为 28.941 → 26.820 ms。最慢普通刻由 70.174 增至 106.537 ms。没有证明极端卡顿或实际玩家容量改善。AE 启动后的两处中间时序严格对照失败，逐网电量、物品和搬运途中撤回已独立核账。

- [试运行与回退](docs/试运行说明.md)
- [隔离测试、性能对照及风险](docs/验证报告.md)
- [整合包更新与兼容范围](docs/更新兼容.md)
- [研发记录](docs/研发记录.md)
- [测试计划](docs/测试计划.md)

本次隔离验证的服务端文件为 `GTNut-1.0.0-rc.2.jar`，SHA-256 为 `a228d59e4e102991774199287a68416183c08f1ada8d6f9c020694d214112c67`。仓库只提供源码和说明。试运行包在本地独立归档，不含原始 GTNH。

## 离线构建

JDK 21 与 Python 3.11+，仅用已备妥的开发副本。传入包含 `mods` 与 `libraries` 的目录和独立核心文件。下列为占位路径。

```text
python -B build.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar --layer 17 --bench 2
```

输出位于 `build/`。在已经完成测试的干净 Git 工作树中，可以用 `python -B tools/package_rc.py --out ARCHIVES --tested-digest SHA256` 生成本地试运行包。传入已存在的独立输出目录和实际验证过的摘要。使用包内已写入摘要的清单比对工具，源码目录中的模板会拒绝直接放行。

测试从指定版本读取原始方法，临时类不会进入分发包。原有 JAR 只作为输入。未经验证的本地构建和研究分支不得用于试运行。发行包只有一个服务端 JAR，不含世界、原始 MOD、探针或自动部署程序。
