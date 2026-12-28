# GTNut

**配套核心**　[Crucible Nut](https://github.com/CrazyNutLz/Crucible) · [1.5.0 RC.1 核心说明](https://github.com/CrazyNutLz/Crucible/tree/nut/rc-1.5.0-1/nut/rc15) · [GTNut 开发分支](https://github.com/CrazyNutLz/GTNut/tree/dev/1.0)

Crucible Nut 负责服务端的世界调度和存档。GTNut 是可单独移除的服务端补丁，优化 GregTech 的供电需求判断、输电路径、机器库存访问和配方查询。二者在同一套 GTNH 隔离环境中验证。核心可以独立使用，GTNut 的兼容范围以本仓库的测试记录为准。

**1.0.0-rc.4 适用于与 Crucible Nut 1.5.0 RC.1 同一次维护的小范围试运行。** 使用已核验的 GregTech 5.09.54.265、UniMixins 0.3.1 及相同环境。先审核现场依赖，确认停机恢复点，再按说明分步核对清单，中间无需启动。本次未部署正式服。升级 GTNH 前先移除补丁并重新验证。

RC.4 增加五组优化的限量采样和本地统计。首次建议只开被动采样，原路径配对对照默认关闭。独立进程中，关统计与被动组的普通刻均值为 19.908 和 21.223 ms，不能保证没有性能代价。实际差值含进程波动。未证明玩家容量提高。RC.2 的 5.61% 长测收益仅为历史数据。AE 冷启动时序差异、归因限制与同一进程验证见报告。

- [统计口径、离线读取和可选对照](docs/性能统计.md)
- [试运行与回退](docs/试运行说明.md)
- [隔离测试、性能对照及风险](docs/验证报告.md)
- [整合包更新与兼容范围](docs/更新兼容.md)
- [研发记录](docs/研发记录.md)
- [测试计划](docs/测试计划.md)

本次隔离验证的服务端文件为 `GTNut-1.0.0-rc.4.jar`，SHA-256 为 `9d79533f45160c4506d1dbbdfc6c7c99e272c751a6a27c6a03992eb0ff537a13`。仓库只提供源码和说明。试运行包在本地独立归档，不含原始 GTNH。

## 离线构建

JDK 21 与 Python 3.11+，仅用已备妥的开发副本。传入包含 `mods` 与 `libraries` 的目录和独立核心文件。下列为占位路径。

```text
python -B build.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar --layer 17 --bench 2
python -B tools/test_report_stats.py
```

输出位于 `build/`。在已经完成测试的干净 Git 工作树中，可以用 `python -B tools/package_rc.py --out ARCHIVES --tested-digest SHA256` 生成本地试运行包。传入已存在的独立输出目录和实际验证过的摘要。使用包内已写入摘要的清单比对工具，源码目录中的模板会拒绝直接放行。

测试从指定版本读取原始方法，临时类不会进入分发包。原有 JAR 只作为输入。未经验证的本地构建和研究分支不得用于试运行。发行包只有一个服务端 JAR，不含世界、原始 MOD、探针或自动部署程序。
