# GTNut

**配套核心**　[Crucible Nut](https://github.com/CrazyNutLz/Crucible) · [1.5.0 RC.1 核心说明](https://github.com/CrazyNutLz/Crucible/tree/nut/rc-1.5.0-1/nut/rc15) · [GTNut 开发分支](https://github.com/CrazyNutLz/GTNut/tree/dev/1.0)

Crucible Nut 负责服务端的世界调度和存档。GTNut 是可单独移除的服务端补丁，专注于 GregTech 输电和机器更新。二者在同一套 GTNH 隔离环境中验证。核心可以独立使用，GTNut 的兼容范围以本仓库的测试记录为准。

**研发中，尚未通过试运行验收。** 当前以 Crucible Nut 1.5.0 RC.1、GregTech 5.09.54.265 和 UniMixins 0.3.1 为测试基线。原始 MOD 文件保持不变。升级 GTNH 前先移除补丁，再在独立副本中核查新版本并完成差分测试和停服回读。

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
