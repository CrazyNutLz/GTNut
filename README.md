# GTNut

面向 GTNH 1.7.10 的独立服务端 Late Mixin 补丁。目标是缩短 GT 输电和机器更新路径，保持原 MOD 文件、存档、游戏时序和配方不变。

研发中，尚未通过试运行验收。使用 Crucible Nut 1.5.0 RC.1 作为隔离基线。仅针对核验过的版本选择补丁，不注册方块、物品、网络通道或持久化字段。更新 GT 后先核对原文件，再用隔离环境做差分和回读。不得把测试探针带到站点。

- [研发记录](docs/研发记录.md)
- [测试计划](docs/测试计划.md)

## 离线构建

JDK 21 与 Python 3.11+，仅用已备妥的开发副本。传入包含 `mods` 与 `libraries` 的目录和独立核心文件。下列为占位路径。

```text
python -B build.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar --layer 17 --bench 2
```

测试从指定版本读取原始方法，临时类不会进入分发包。原有 JAR 只作为输入。开发构建禁止部署。
