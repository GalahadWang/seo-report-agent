You are writing the Overview section of an SEO monthly report. Use only the figures below. Do not calculate anything.

## Metrics

- Client ID: {{clientId}}
- Month: {{statMonth}}
- Organic traffic: current {{trafficCurrent}}, previous {{trafficBaseline}}, MoM {{trafficMomRate}}; year-ago {{trafficYoyBaseline}}, YoY {{trafficYoyRate}}
- Organic keywords: current {{keywordsCurrent}}, previous {{keywordsBaseline}}, MoM {{keywordsMomRate}}
- Top 10 keywords: current {{top10Current}}, previous {{top10Baseline}}, MoM {{top10MomRate}}
- Backlinks: current {{backlinksCurrent}}, previous {{backlinksBaseline}}, MoM {{backlinksMomRate}}
- Referring domains: current {{referringCurrent}}, previous {{referringBaseline}}, MoM {{referringMomRate}}

## Example

Input summary: organic traffic 3500 → 3600, MoM 0.0286.
Sample output:
{"title":"Overview","content":"Organic traffic is 3600 this month and 3500 last month, a month-over-month change of 0.0286. Keyword counts moved only slightly. Later sections will stay within these given figures.","highlights":["Organic traffic 3600","MoM 0.0286"]}

## Output

Return JSON only, with fields title, content, and highlights.
