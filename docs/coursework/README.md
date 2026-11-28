# 应用系统体系架构作业5至8演示入口

四份演示指南已按当前源文件补齐代码链接，覆盖各作业评分点、操作步骤与截图要求。

| 作业 | 指南 | 重点 |
| --- | --- | --- |
| 5 | [Kafka与SSE](evidence/作业5演示指南.md) | 202、排队ID、异步消费、成功和失败推送 |
| 6 | [Seata AT事务](evidence/作业6演示指南.md) | 正常与异常都要演示，按本次ID核对XID与快照 |
| 7 | [缓存与限流](evidence/作业7演示指南.md) | 空值、锁、Lua底层代码，真实回源计数与429 |
| 8 | [数据库与索引](evidence/作业8演示指南.md) | 四表DDL、快照写入读取、标准EXPLAIN与准确指标说明 |

先打开Docker Desktop，等待引擎启动，再在项目根目录运行 `npm run coursework:start`。

链接检查：`npm run coursework:check-links`。它检查文件、行号范围及链接显示的一致性；功能语义仍应结合指南阅读源码。

覆盖索引断言回归：`npm run coursework:test-index-plan`。综合验证：`npm run coursework:verify`，会真实创建一次成功订单并消耗2本库存。

四个专用演示脚本为 `scripts/demo-assignment5.ps1` 至 `demo-assignment8.ps1`，使用PowerShell 7执行。详细命令见各指南。图文记录、原始输出、历史截图的日期说明见 [证据目录](evidence/README.md)。

当前未创建压缩包。后续整理提交材料时只选自编源码、配置、脚本和文档，不包含第三方Jar、node_modules、target、Docker数据卷和模型。
