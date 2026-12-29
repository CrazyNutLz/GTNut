# GTNut

可单独移除的 GregTech 服务端补丁，与 [Crucible Nut 1.6](https://github.com/CrazyNutLz/Crucible/tree/nut/rc-1.6.0-1/nut/rc16) 和 [AENut 1.0](https://github.com/CrazyNutLz/AENut) 配套。上一组为 [GTNut 1.0 RC.5](https://github.com/CrazyNutLz/GTNut/tree/v1.0.0-rc.5) 与 Crucible Nut 1.5 RC.1。仓库提供源码与验证方法，运行文件和退回包单独保存在本地。

## 1.1.0-rc.1

**仅建议在完成现场预检并准备可恢复的停服副本后小范围试用。** 混合待机组持续段普通 MSPT 降低 2.31%，全供料正反序合并增加 2.88%，固定三核降低 0.47%。结果针对三项联更，不能归为单项收益。 详见[联合验证](docs/验证报告.md)。

仅针对已识别的 GregTech 5.09.54.265 和 UniMixins 0.3.1。保留原有输电、即时需求、机器槽位、配方查询、大输入顺序及低开销历史模式。新增独立的 Tesla 读档保护。未把前后更新分派实验、跨调用电网缓存或异步机器更新合入候选。

原版在未绑定世界的线圈读档时可能先修改全局成员集合，随后在查询维度时抛出空指针。残留成员会让原本的首次 tick 注册直接返回。补丁只在一条限定的异常路径上把注册交还给 GT 原有的首次 tick。不代填维度、不接管路由与充放电、不修改 NBT。小线圈之间仍遵循原有 2/1 能力判断。

- [试运行及停用](docs/试运行说明.md) · [验证和剩余风险](docs/验证报告.md) · [更新兼容](docs/更新兼容.md)
- [历史、明细与配对统计](docs/性能统计.md) · [研发记录](docs/研发记录.md)

## 离线构建

JDK 21 与 Python 3.11+，仅用已备妥的开发副本。传入包含 `mods` 与 `libraries` 的目录和独立核心文件。下列为占位路径。

```text
python -B build.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar
python -B test_extensions.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar --path history --reference RC2.jar
python -B tools/test_report_history.py
python -B tools/test_report_stats.py
```

默认测试覆盖普通与详细两套实现、基础类与 Java 17 覆盖层、两种布局。可选 `--reference` 比较本地冻结的 RC.2 发行 JAR，要求编译出的 19 个热类及 Mixin 配置逐字节一致。本轮使用 GraalVM JDK 21.0.12。编译依赖固定为 1.5 RC.1 或同批 1.6 RC.1 对应摘要。探针变体只在编译期由 GTNut 自身源码生成。

输出位于 `build/`。在已经完成测试的干净 Git 工作树中，可以用 `python -B tools/package_rc.py --out ARCHIVES --tested-digest SHA256` 生成本地试运行包。传入已存在的独立输出目录和实际验证过的摘要。使用包内已写入摘要的清单比对工具，源码目录中的模板会拒绝直接放行。

测试从指定版本读取原始方法，临时类不会进入分发包。原有 JAR 只作为输入。未经验证的本地构建和研究分支不得用于试运行。发行包只有一个服务端 JAR，不含世界、原始 MOD、合成负载插件或自动部署程序。
