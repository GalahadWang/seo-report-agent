你在写 SEO 月报的「总体概览」章节。只根据下面已经算好的数字写文字，不要自己计算。

## 本月指标

- 客户 ID：{{clientId}}
- 统计月：{{statMonth}}
- 自然流量：本月 {{trafficCurrent}}，上月 {{trafficBaseline}}，环比 {{trafficMomRate}}；去年同月 {{trafficYoyBaseline}}，同比 {{trafficYoyRate}}
- 关键词数：本月 {{keywordsCurrent}}，上月 {{keywordsBaseline}}，环比 {{keywordsMomRate}}
- 前 10 名关键词数：本月 {{top10Current}}，上月 {{top10Baseline}}，环比 {{top10MomRate}}
- 反向链接：本月 {{backlinksCurrent}}，上月 {{backlinksBaseline}}，环比 {{backlinksMomRate}}
- 引用域名：本月 {{referringCurrent}}，上月 {{referringBaseline}}，环比 {{referringMomRate}}

## 范例

输入摘要：自然流量 10000 → 7000，环比 -0.3000。
输出示例：
{"title":"总体概览","content":"本月自然流量为 7000，上月为 10000，环比下降 30%。关键词数和前 10 名关键词数同步走弱。下面各章只解释这些已计算的数字，不补充未给出的原因。","highlights":["自然流量 7000","环比 -0.3000"]}

## 输出

只返回 JSON，字段为 title、content、highlights。
