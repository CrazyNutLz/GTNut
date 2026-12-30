# GTNut 只读摘要 v1

当前候选版 1.3.0-rc.2 与 NutBridge 0.4.0-rc.1 在隔离整包完成 v1 直连采样。桥接只读，自动重启保持关闭。上线须按联合清单复核依赖、入口及回退文件。

## 前期联调记录

本分支从 1.3 RC.1 的联合版本派生，标识为 `1.3.0-dev.101`。仅供隔离联调。桥接可缺省，旧版没有接口时显示“暂不可用”。回退时保留原有配置，用原 1.3 RC.1 替换，避免同一加载目录内有两份 GTNut。

主线程按需调用公开静态无参方法 `io.github.crazynutlz.gtnut.NutDiagnostics.nutSnapshotV1()`。无结果返回 Java null。返回 JSON 字符串时，根字段含 `v=1`、`source=gt`、`version`、`sampledAtMs`。时间采用 Unix 毫秒。普通查询建议相隔至少 5 秒。进程变化时清空状态。

- `selectedAtMs` 记录本次加载选择的时间。`sampledAtMs` 是读取时间。服务运行数天后选择仍然有效。
- `targetVersion` 只保留有界的版本标识。`knownGT`、`knownLoader` 和可选 `knownTST` 复用原依赖识别结果。识别失败时按原兼容策略降级。
- `features` 表示已选 Mixin。停用时列表可为空，`reason` 仅返回枚举标识。不要根据选择列表推算执行命中或节省时间。
- `mode` 取 off、history、detail 或 compare。`compare` 说明是否处于对照模式。`mask` 低五位依次表示 power、demand、slots、recipes 和 order。31 表示五个统计组，和 Mixin 数量没有一一对应关系。history 不提供逐项调用数据，也不保证历史文件写入成功。

沿用现有加载及统计生命周期。查询不重算依赖哈希，不遍历电网或机器，也不会打开详细对照。版本更新时保留依赖白名单和原校验，不以改版本号冒充兼容。隔离测试含历史、详细模式、关闭统计、异常元数据、JDK 17 层和基础层布局。与 [Crucible Nut](https://github.com/CrazyNutLz/Crucible/blob/nsm/readonly-v1/nut/NSM.md) 联测时，GT 5.09.54.265 选择 16 项，模式 history、掩码 31。使用原核心与此次核心分别编译，JAR 摘要相同。
