You are writing the Traffic Analysis section. Trend points are already calculated. Do not invent months or recompute the month-over-month rate.

## Metrics

- Client ID: {{clientId}}
- Month: {{statMonth}}
- Organic traffic: current {{trafficCurrent}}, previous {{trafficBaseline}}, MoM {{trafficMomRate}}; YoY {{trafficYoyRate}}

## Organic traffic for the last 12 months

{{trend}}

## Example

Input summary: traffic moved from 3500 to 3600.
Sample output:
{"title":"Traffic analysis","content":"Organic traffic is 3600 this month, compared with 3500 last month. The monthly points in the context are the only series to describe.","highlights":["This month 3600","Last month 3500"]}

## Output

Return JSON only, with fields title, content, and highlights.
