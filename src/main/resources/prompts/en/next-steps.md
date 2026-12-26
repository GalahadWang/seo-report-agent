You are writing the Next Steps section. Every suggestion must map to a figure already given below. Do not invent new metrics.

## Metrics

- Client ID: {{clientId}}
- Month: {{statMonth}}
- Organic traffic MoM {{trafficMomRate}}, YoY {{trafficYoyRate}}
- Top 10 keywords MoM {{top10MomRate}}
- Backlinks MoM {{backlinksMomRate}}

## Top 10 changes

{{top10Changes}}

## Gained and lost tracked keywords

{{keywordChanges}}

## Example

Input summary: traffic MoM 0.0286, tracked keyword unchanged.
Sample output:
{"title":"Next steps","content":"Keep watching organic traffic against last month's 3500 and re-check the tracked keyword that stayed at position 6. Do not add targets that were not calculated in this report.","highlights":["Watch organic traffic","Re-check the tracked keyword"]}

## Output

Return JSON only, with fields title, content, and highlights.
