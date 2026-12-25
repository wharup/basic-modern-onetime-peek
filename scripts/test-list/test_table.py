"""테스트 목록 표를 만든다. lms-api-basic의 notice-test-summary.html을 만든 final_table.py를 여러 모듈에 쓸 수 있게 일반화한 것이다.

사용: python test_table.py <프로젝트 루트> <출력 html> <입력 txt> [<입력 txt> ...]
       python test_table.py --check <프로젝트 루트> <입력 txt> [...]     (표를 만들지 않고 입력만 검사)

입력 형식(줄 단위, 구분자는 |):
  #유스케이스|REST API|표 이름        표 이름이 같은 것끼리 표 하나가 된다. "A/B"로 쓰면 A가 제목, B가 소제목이다
  =묶음
  >구분|기능                          구분은 정상, 대안, 예외
  실제 테스트하는 내용|확인하는 경우|클래스.메소드;클래스.묶음.메소드;...   (테스트가 없으면 마지막 칸을 비운다)
빈 줄과 //로 시작하는 줄은 무시한다.
"""
import re, sys, glob, html, os, collections

check_only = sys.argv[1] == '--check'
if check_only:
    root, out, inputs = sys.argv[2], None, sys.argv[3:]
else:
    root, out, inputs = sys.argv[1], sys.argv[2], sys.argv[3:]

# ---------- 소스의 테스트 메소드 ----------
tests = collections.defaultdict(list)   # 클래스(.묶음) -> 메소드
files = {}
for f in glob.glob(os.path.join(root, 'src/test/java/**/*Test.java'), recursive=True):
    c = os.path.basename(f)[:-5]
    assert c not in files, f'테스트 클래스 이름이 겹친다: {c}'
    files[c] = f
    n = ''; t = False
    for l in open(f, encoding='utf-8'):
        m = re.match(r'    (?:static )?class (\w+)', l)
        if m: n = '.' + m[1]
        if re.match(r'    }\s*$', l): n = ''
        if re.search(r'@(Test|ParameterizedTest|RepeatedTest)\b', l): t = True
        m = re.match(r'\s+(?:public )?void (\w+)\(', l)
        if m and t: tests[c + n].append(m[1]); t = False
allt = {k + '.' + m for k, v in tests.items() for m in v}
print('tests in source', len(allt))

# ---------- 입력 ----------
data = []; used = set(); errors = []
BANNED = ['노출', '좁', '초안', '보낸', '보내', '에러', '거부']
for path in inputs:
    u = api = sec = g = None
    for no, l in enumerate(open(path, encoding='utf-8').read().split('\n'), 1):
        if not l.strip() or l.startswith('//'): continue
        where = f'{os.path.basename(path)}:{no}'
        try:
            if l[0] == '#': u, api, sec = l[1:].split('|'); g = None
            elif l[0] == '=': g = l[1:]
            elif l[0] == '>':
                k, f = l[1:].split('|')
                if k not in ('정상', '대안', '예외'): errors.append(f'{where} 구분은 정상, 대안, 예외 가운데 하나여야 한다: {k}')
                if u is None or g is None: errors.append(f'{where} # 또는 = 줄이 먼저 있어야 한다')
                data.append(([u, api, g, k, f, sec], []))
            else:
                a, b, c = l.split('|')
                ms = [x for x in c.split(';') if x]
                bad = sorted(set(ms) - allt)
                if bad: errors.append(f'{where} 소스에 없는 테스트: {bad}')
                used |= set(ms); data[-1][1].append(((a, b), ms))
        except ValueError:
            errors.append(f'{where} 칸 수가 맞지 않는다: {l[:80]}')
        for w in BANNED:
            if w in l.split('|')[0] or (l[0] not in '#=>' and w in l.split('|')[1]):
                errors.append(f'{where} 쓰지 않는 말 "{w}": {l[:80]}')
for r, outs in data:
    if not outs: errors.append(f'기능에 내용 줄이 없다: {r[0]} | {r[1]} | {r[4]}')
q = [tuple(a[:3]) + (a[5],) for a, _ in data]
q = [x for n, x in enumerate(q) if not n or q[n - 1] != x]
if len(q) != len(set(q)): errors.append('같은 유스케이스, API, 묶음이 떨어져 있다: ' + str([x for x in q if q.count(x) > 1][:3]))
if errors:
    print('\n'.join(errors)); sys.exit(1)

unused = sorted(allt - used)
print('unused', len(unused)); print(*('  ' + x for x in unused), sep='\n')
# 같은 표의 기능이 입력에서 떨어져 있어도 한 표로 모은다. 표의 순서는 처음 나온 순서이고 표 안의 순서는 입력의 순서이다
names = []
for r, _ in data:
    if r[5] not in names: names.append(r[5])
data.sort(key=lambda d: names.index(d[0][5]))
flat = [(r, i, o) for i, (r, outs) in enumerate(data) for o in outs]
print('features', len(data), 'rows', len(flat), 'tests used', len(used))
if check_only: sys.exit(0)

# ---------- 표 ----------
ORDER = []
for r, _, _ in flat:
    if r[5] not in ORDER: ORDER.append(r[5])
part = lambda r: r[5]
B = 'border:1px solid #999;vertical-align:top;'
def rank(c):
    for i, s in enumerate(['E2ETest', 'ServiceTest', 'MapperTest', 'ErrorResponseTest', 'ApiDocsTest']):
        if c.endswith(s): return i
    return 9
seen = []
for _, _, (_, ms) in flat:
    for m in ms:
        if m.split('.')[0] not in seen: seen.append(m.split('.')[0])
CLS = sorted(seen, key=lambda c: (rank(c), seen.index(c)))
head = ['유스케이스', 'REST API', '묶음', '구분', '기능', '실제 테스트하는 내용', '확인하는 경우']
W = [150, 230, 220, 50, 260, 300, 300]
key = [lambda r, i: (r[5], r[0]), lambda r, i: (r[5], r[0], r[1]), lambda r, i: (r[5], r[0], r[1], r[2]), lambda r, i: (i,), lambda r, i: (i,)]
BR = '<br style="mso-data-placement:same-cell">'
def split(ms):
    cells = [[] for _ in CLS]
    for m in ms: cells[CLS.index(m.split('.')[0])].append(m)
    return [tuple(sorted(c)) for c in cells]
CELL = [split(ms) for _, _, (_, ms) in flat]
merged = [0]
def cover(n, cols):
    # 같은 유스케이스와 API 안에서 바로 이어지는 행의 테스트가 같으면 셀 하나로 합친다. X는 행마다 둔다
    same = lambda x, y, i: CELL[x][i] and CELL[x][i] == CELL[y][i] and flat[x][0][:2] == flat[y][0][:2] and part(flat[x][0]) == part(flat[y][0])
    o = ''
    for i in cols:
        c = CELL[n][i]
        if n and same(n - 1, n, i): continue
        if not c: o += f'<td style="{B}color:#999;text-align:center">X</td>'; continue
        s = 1
        while n + s < len(flat) and same(n, n + s, i): s += 1
        merged[0] += s > 1; rs = f' rowspan="{s}"' if s > 1 else ''
        o += f'<td{rs} style="{B}background:#E2EFDA">{BR.join(html.escape(m.split(".")[-1]) for m in c)}</td>'
    return o
summary = []
def table(id, name):
    ns = [n for n, (r, _, _) in enumerate(flat) if part(r) == name]
    assert ns == list(range(ns[0], ns[-1] + 1)), f'표 "{name}"의 줄이 떨어져 있다'
    cols = [i for i in range(len(CLS)) if any(CELL[n][i] for n in ns)]     # 이 표에 테스트가 있는 클래스만 열로 둔다
    w = W + [270] * len(cols)
    h = [f'<table id="{id}" style="width:{sum(w)}px;border-collapse:collapse;font-family:\'맑은 고딕\',sans-serif;font-size:10pt">'] + [f'<col width="{x}" style="width:{x}px">' for x in w]
    h.append('<tr>' + ''.join(f'<th style="{B}background:#D9E1F2">{x}</th>' for x in head + [CLS[i] for i in cols]) + '</tr>')
    for n in ns:
        r, i, (t, ms) = flat[n]; h.append('<tr>')
        for c in range(5):
            k = key[c](r, i)
            if n and key[c](*flat[n - 1][:2]) == k: continue
            s = 1
            while n + s < len(flat) and key[c](*flat[n + s][:2]) == k: s += 1
            rs = f' rowspan="{s}"' if s > 1 else ''
            h.append(f'<td{rs} style="{B}text-align:{"center" if c == 3 else "left"}">{html.escape(r[c])}</td>')
        h.append(f'<td style="{B}">{html.escape(t[0])}</td><td style="{B}mso-number-format:\\@">{html.escape(t[1])}</td>{cover(n, cols)}</tr>')
    h.append('</table>')
    summary.append((name, len(ns), len({flat[n][1] for n in ns}), [CLS[i] for i in cols]))
    a, _, b = name.partition('/')
    first = not any(s[0].partition('/')[0] == a for s in summary[:-1])
    return (f'<h2>{html.escape(a)}</h2>\n' if first else '') + (f'<h3>{html.escape(b)}</h3>\n' if b else '') + f'<button onclick="copyTable(\'{id}\',this)">표 복사</button>\n' + '\n'.join(h)
body = '\n'.join(table(f't{k}', x) for k, x in enumerate(ORDER, 1))
toc = '<p>' + ' · '.join(f'<a href="#t{k}">{html.escape(x)}</a>' for k, x in enumerate(ORDER, 1)) + '</p>\n'
page = '''<!DOCTYPE html>
<html lang="ko"><head><meta charset="utf-8"><title>테스트 내용</title>
<style>table{table-layout:fixed}td,th{padding:3px 6px;overflow-wrap:anywhere}body{font-family:'맑은 고딕',sans-serif;margin:24px;background:#fff;color:#111}h2{font-size:16px;margin:28px 0 8px}button{font:inherit;padding:6px 14px;margin:0 8px 8px 0;cursor:pointer}h2{font-size:22px;margin-top:36px}h3{font-size:16px}</style></head><body>
@@TOC@@@@BODY@@
<script>
// 표를 선택해 복사한다. 엑셀은 클립보드의 HTML에서 병합을 읽는다.
function copyTable(id, button) {
  const range = document.createRange();
  range.selectNode(document.getElementById(id));
  const selection = getSelection();
  selection.removeAllRanges();
  selection.addRange(range);
  const ok = document.execCommand('copy');
  if (ok) selection.removeAllRanges();
  button.textContent = ok ? '복사했습니다' : 'Ctrl+C를 눌러 주세요';
  setTimeout(() => button.textContent = '표 복사', 2500);
}
</script></body></html>'''.replace('@@TOC@@', toc if len(ORDER) > 3 else '').replace('@@BODY@@', body)
os.makedirs(os.path.dirname(out), exist_ok=True)
open(out, 'w', encoding='utf-8').write(page)
for s in summary: print('table', s[0], 'rows', s[1], 'features', s[2], s[3])
print('tables', len(summary), 'merged cells', merged[0], '->', out)
