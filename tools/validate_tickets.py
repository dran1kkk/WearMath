"""Check every ticket before building the offline watch app."""
import json
from pathlib import Path

source = Path(__file__).resolve().parents[1] / 'app/src/main/assets/tickets.json'
tickets = json.loads(source.read_text(encoding='utf-8'))

def check(ok, where, reason):
    if not ok:
        raise SystemExit(f'{source.name} / {where}: {reason}')

def numbered(items, key, path):
    check(isinstance(items, list) and items, path, 'expected a nonempty array')
    seen = set()
    for i, item in enumerate(items):
        here = f'{path}[{i}]'
        check(isinstance(item, dict), here, 'expected an object')
        n = item.get(key)
        check(type(n) is int and n > 0 and n not in seen, here, f'check unique positive {key}')
        seen.add(n)
        yield item, here

questions = blocks = 0
for ticket, path in numbered(tickets, 'n', 'tickets'):
    for q, loc in numbered(ticket.get('questions'), 'num', path+'.questions'):
        questions += 1
        check(isinstance(q.get('title'), str) and q['title'].strip(), loc, 'missing title')
        values = q.get('blocks')
        check(isinstance(values, list) and values, loc, 'missing blocks')
        for index, block in enumerate(values):
            blocks += 1
            where = f'{loc}.blocks[{index}]'
            check(isinstance(block, list) and len(block) == 2, where, 'expected [type, text]')
            kind, text = block
            check(kind in ('p','b','h','s','f','m','ans'), where, 'unknown block type')
            check(isinstance(text, str) and text.strip(), where, 'missing text')
            if kind == 'm':
                rows = [row.split('|') for row in text.splitlines()]
                check(all(len(row)==3 for row in rows), where, 'matrix needs vertical bars')
                check(len({len(row[1].split()) for row in rows})==1, where, 'unequal matrix row widths')
print(f'OK: {len(tickets)} tickets, {questions} questions, {blocks} blocks')
