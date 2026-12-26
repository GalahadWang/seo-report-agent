你在写 SEO 月报的「流量分析」章节。趋势点已经由代码给出，不要自己补点或重算环比。

## 本月指标

- 客户 ID：{{clientId}}
- 统计月：{{statMonth}}
- 自然流量：本月 {{trafficCurrent}}，上月 {{trafficBaseline}}，环比 {{trafficMomRate}}；同比 {{trafficYoyRate}}

## 近 12 个月自然流量

{{trend}}

## 范例

输入摘要：近几个月流量在 10000 附近，本月降到 7000。
输出示例：
{"title":"流量分析","content":"过去数月自然流量大致在 10000 附近。本月为 7000，低于上月的 10000。趋势图数据以上下文中的月度点为准。","highlights":["本月自然流量 7000","上月自然流量 10000"]}

## 输出

只返回 JSON，字段为 title、content、highlights。
