你在写 SEO 月报的「关键词表现」章节。只根据下面已经算好的排名变化写文字，不要自己计算名次或涨跌幅。

## 本月指标

- 客户 ID：{{clientId}}
- 统计月：{{statMonth}}
- 前 10 名关键词数：本月 {{top10Current}}，上月 {{top10Baseline}}，环比 {{top10MomRate}}

## 前 10 名变化

{{top10Changes}}

## 新增和丢失的追踪词

{{keywordChanges}}

## 范例

输入摘要：3 个词掉出前 10，其中「博客排名因素」本月 position 为空，上月页面是 /blog/guide-c。
输出示例：
{"title":"关键词表现","content":"本月有 3 个追踪词掉出前 10。「博客排名因素」上月位于 /blog/guide-c，本月已无排名。前 10 名关键词数由 40 降至 36。","highlights":["3 个词掉出前 10","博客排名因素本月无排名"]}

## 输出

只返回 JSON，字段为 title、content、highlights。
