# 作业5至8验证证据

四份演示指南中的代码行号已按当前源文件核对。`verification.json` 和 `verification.txt` 是本轮综合验证记录，运行开始时间（UTC）为 **2026-11-27T14:17:50.375Z**，显示时按中国标准时间加8小时。`indexPlans` 为本轮按独立 Extra 标记解析的三条执行计划。

## 现场演示指南

- [作业5](作业5演示指南.md)
- [作业6](作业6演示指南.md)
- [作业7](作业7演示指南.md)
- [作业8](作业8演示指南.md)

## 本轮记录

- `demo-assignment5-success.txt`：本轮真实202与SSE成功回调。
- `demo-assignment5-failure.txt`：本轮真实202与SSE失败回调，失败数量1。
- `demo-assignment6.txt`：本轮异常数量3，前后快照与同一XID的回滚日志。
- `demo-assignment7.txt`：本轮业务回源计数、动态空值缓存键、逐条200/429。
- `demo-assignment8.txt`、`explain.txt`：本轮MySQL执行计划，包含列名和估算、实际执行信息。
- `assignment5.html` 至 `assignment8.html`：由本轮verification.json生成的浏览器验收页，可运行 `node scripts/serve-coursework-evidence.mjs` 预览。

## 历史截图

`assignment5.png` 至 `assignment8.png` 已从2026年11月20日的原交付目录恢复，均为当时浏览器对真实运行记录的截图，保留图中的原日期和数值。本轮截图工具启动失败，未将历史图片伪装成本轮截图。历史截图与本轮JSON、HTML中的ID、库存、耗时和统计数值可能不同，比较时请使用同一次运行的记录。

如需提交当前日期的截图，按四份指南现场运行并截图，或者打开本轮HTML验收页截图；不要将原始JSON当作截图。恢复图片的文件摘要见 `screenshot-provenance.json`。
