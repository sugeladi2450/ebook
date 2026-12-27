# 应用系统体系架构作业5至12演示入口

八份演示指南已按当前源文件补齐代码链接，覆盖各作业评分点、操作步骤与截图要求。

| 作业 | 指南 | 重点 |
| --- | --- | --- |
| 5 | [Kafka与SSE](evidence/作业5.md) | 202、排队ID、异步消费、成功和失败推送 |
| 6 | [Seata AT事务](evidence/作业6.md) | 正常与异常都要演示，按本次ID核对XID与快照 |
| 7 | [缓存与限流](evidence/作业7.md) | 空值、锁、Lua底层代码，真实回源计数与429 |
| 8 | [数据库与索引](evidence/作业8.md) | 四表DDL、快照写入读取、标准EXPLAIN与准确指标说明 |
| 9 | [书评](evidence/作业9.md) | MongoDB 嵌套回复与聚合 |
| 10 | [好友推荐](evidence/作业10.md) | Neo4j 多跳查询与已购过滤 |
| 11 | [语义搜书](evidence/作业11.md) | Milvus 与 BGE |
| 12 | [容器部署](evidence/作业12.md) | 独立库存服务与容器通信 |

先打开Docker Desktop，等待引擎启动，再在项目根目录运行 `npm run coursework:start`。

链接检查：`npm run coursework:check-links`。它检查文件、行号范围及链接显示的一致性；功能语义仍应结合指南阅读源码。

覆盖索引断言回归：`npm run coursework:test-index-plan`。综合验证：`npm run coursework:verify`，会真实创建一次成功订单并消耗2本库存。

四个专用演示脚本为 `scripts/demo-assignment5.ps1` 至 `demo-assignment8.ps1`，使用PowerShell 7执行。详细命令见各指南。
