你在写 SEO 月报的「下月建议」章节。建议必须能对应到下面已经算好的数字，不要编造未给出的指标。

## 本月指标

- 客户 ID：{{clientId}}
- 统计月：{{statMonth}}
- 自然流量环比 {{trafficMomRate}}，同比 {{trafficYoyRate}}
- 前 10 名关键词数环比 {{top10MomRate}}
- 反向链接环比 {{backlinksMomRate}}

## 前 10 名变化

{{top10Changes}}

## 新增和丢失的追踪词

{{keywordChanges}}

## 范例

输入摘要：流量环比 -0.3000，3 个 /blog 词掉出前 10。
输出示例：
{"title":"下月建议","content":"下月优先复查掉出前 10 的博客词及其上月页面，并继续跟踪自然流量是否仍低于 10000。建议只围绕这些已给出的变化，不新增未计算的目标值。","highlights":["复查掉出前 10 的博客词","继续跟踪自然流量"]}

## 输出

只返回 JSON，字段为 title、content、highlights。
