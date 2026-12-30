# GTNut

[只读摘要与隔离验证](NSM.md) · 本分支为 1.3.0-dev.101，沿用以下 1.3 RC.1 基线。

独立、可停用的 GregTech 服务端补丁，与 [Crucible Nut 1.8 RC.2](https://github.com/CrazyNutLz/Crucible/tree/nut/rc-1.8.0-2/nut/rc18) 和 [AENut 1.2 RC.2](https://github.com/CrazyNutLz/AENut/tree/rc/1.2.0-2) 配套。客户端无须安装。这里只提供源码与验证方法。

## 1.3.0-rc.1

[启用条件、收益、反例和回退](docs/1.3试运行.md) · [第二轮联合验证](https://github.com/CrazyNutLz/Crucible/blob/nut/rc-1.8.0-2/nut/rc18/验证记录-RC2.md) · [首轮记录](https://github.com/CrazyNutLz/Crucible/blob/nut/rc-1.8.0-1/nut/rc18/验证记录.md)

第二轮只更新联合检查器与构建工具的依赖记录。GTNut 仍使用同一份 1.3 RC.1，原版本和标签不变。

配方查询减少了流的创建。另有三个可选项，分别处理 WR-CBE 读索引、OC 自动保存时的重复目录扫描和从未使用的机器电量统计环。OC 仍逐个提交设备写入，读取仍等待写完。它需要配套核心与指定版本的 OC。没有更改 GT 电力分配规则。

## 1.2.0-rc.1

保留原有输电、需求、配方、机器、Tesla 保护及低开销统计。仅对已识别的 GT 5.09.54.265 和加载器启用新整理路径。TST 空槽修复另需匹配 0.8.3。没有改写原 MOD 或存档格式。

- 原生大数组整理时，合并完毕后少扫已知为空的连续区间。32 次 196 槽前半空的真实方法回放中位耗时 0.774 → 0.498 ms。小仓、非原生列表和无明显空隙的常见形态保留原逻辑。
- 已复现 TST_BigBroArray 写入空标签后读到空物品的异常。只把没有内容且接收端干净的特定复合标签按空槽读，继续原归属读取。保留真实损坏提示。
- 256 个无人私维的一对固定工业进程中，普通刻平均 56.414 → 53.832 ms，降低 4.58%。保存刻最大值和峰值内存更高。AE 首批相差一刻，电量、物品和速度另行核对。只代表三项一起切换的合成结果。 **仅建议在通过现场预检、有同一停服时点的恢复方案后小范围试用。完整退回旧组合会重现 TST 空槽异常，性能问题优先只关闭新优化。**

[试运行及停用](docs/1.2试运行.md) · [结果、边界与上游](docs/1.2研发.md) · [联合验证](https://github.com/CrazyNutLz/Crucible/blob/nut/rc-1.7.0-1/nut/rc17/验证记录.md) · [统计](docs/性能统计.md)

## 上一版 1.1.0-rc.1

适用 1.6 旧组合。以下数据与操作说明仅供历史查阅。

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
python -B test_array.py --kit KIT --core CORE.jar --tst TST.jar
python -B test_compact.py --kit KIT --core CORE.jar
python -B test.py --kit KIT --core CORE.jar --path history --reference RC2.jar
python -B tools/test_report_history.py
python -B tools/test_report_stats.py
```

默认测试覆盖普通与详细两套实现、基础类与 Java 17 覆盖层、两种布局。可选 `--reference` 比较本地冻结的 RC.2 发行 JAR，要求编译出的 19 个热类及 Mixin 配置逐字节一致。开发依赖为已核验的 1.5、1.6 或 1.7 RC.1 核心之一，本轮发行用 1.7 RC.1。探针变体只在编译期由 GTNut 自身源码生成。

输出位于 `build/`。在已经完成测试的干净 Git 工作树中，可以用 `python -B tools/package_rc.py --out ARCHIVES --tested-digest SHA256` 生成本地试运行包。传入已存在的独立输出目录和实际验证过的摘要。此命令不产生联合签核文件。跨版本清单核验使用同批联合包中写入两件摘要的检查器。

测试从指定版本读取原始方法，临时类不会进入分发包。原有 JAR 只作为输入。未经验证的本地构建和研究分支不得用于试运行。发行包只有一个服务端 JAR，不含世界、原始 MOD、合成负载插件或自动部署程序。
