import argparse
import re
import sys

PRIMS = {
    'add', 'sub', 'mult', 'div', 'mod', 'neg',
    'lt', 'le', 'gt', 'ge', 'eq', 'ne',
    'and', 'or', 'not', 'putint', 'puteol',
    'id', 'succ', 'pred'
}


def parse(src):
    lines = []
    labels = {}
    for raw in src.strip().splitlines():
        t = raw.split(';')[0].strip()
        if not t:
            continue
        while True:
            m = re.match(r'^([A-Za-z_]\w*):\s*(.*)$', t)
            if m and m.group(1) not in ('LOADL',):
                labels[m.group(1)] = len(lines)
                t = m.group(2).strip()
                if not t:
                    break
            else:
                break
        if t:
            lines.append(t)

    prog = []
    for t in lines:
        m = re.match(r'^(\w+)(?:\((\w+)\))?\s*(.*)$', t)
        if not m:
            raise ValueError(f'Instrução inválida: {t}')
        op, n, rest = m.group(1), m.group(2), m.group(3).strip()
        d = None
        r = None
        if rest:
            mm = re.match(r'^(-?\w+)(?:\[(\w+)\])?$', rest)
            if not mm:
                raise ValueError(f'Operando inválido em "{t}": {rest}')
            d, r = mm.group(1), mm.group(2)
        prog.append((op, n, d, r))
    return prog, labels


def idiv(a, b):
    q = abs(a) // abs(b)
    return q if (a >= 0) == (b > 0) else -q


def prim(p, st, out):
    if p in ('add', 'sub', 'mult', 'div', 'mod', 'lt', 'le', 'gt', 'ge', 'and', 'or'):
        b = st.pop()
        a = st.pop()
        st.append({
            'add': lambda: a + b,
            'sub': lambda: a - b,
            'mult': lambda: a * b,
            'div': lambda: idiv(a, b),
            'mod': lambda: a - idiv(a, b) * b,
            'lt': lambda: int(a < b),
            'le': lambda: int(a <= b),
            'gt': lambda: int(a > b),
            'ge': lambda: int(a >= b),
            'and': lambda: int(a and b),
            'or': lambda: int(a or b),
        }[p]())
    elif p in ('eq', 'ne'):
        sz = st.pop()
        b = st.pop()
        a = st.pop()
        st.append(int((a == b) == (p == 'eq')))
    elif p == 'neg':
        st.append(-st.pop())
    elif p == 'not':
        st.append(1 - st.pop())
    elif p == 'succ':
        st.append(st.pop() + 1)
    elif p == 'pred':
        st.append(st.pop() - 1)
    elif p == 'id':
        pass
    elif p == 'putint':
        out.append(str(st.pop()))
    elif p == 'puteol':
        out.append('\n')
    else:
        raise ValueError(f'Primitiva desconhecida: {p}')


def run(src, trace=False, maxsteps=100000):
    prog, labels = parse(src)

    def val(x):
        if x is None:
            return 0
        if re.match(r'^-?\d+$', x):
            return int(x)
        return labels[x]

    st = []
    LB = 0
    CP = 0
    out = []
    steps = 0
    maxST = 0
    log = []

    def reg(r):
        if r in (None, 'SB', 'CB'):
            return 0
        if r == 'LB':
            return LB
        k = int(r[1:])
        b = LB
        for _ in range(k):
            b = st[b]
        return b

    while CP < len(prog):
        op, n, d, r = prog[CP]
        CP += 1
        steps += 1

        if op == 'HALT':
            break
        if op == 'LOADL':
            st.append(int(d))
        elif op == 'LOAD':
            a = val(d) + reg(r)
            st.extend(st[a:a + int(n)])
        elif op == 'LOADA':
            st.append(val(d) + reg(r))
        elif op == 'LOADI':
            a = st.pop()
            st.extend(st[a:a + int(n)])
        elif op == 'STORE':
            k = int(n)
            v = st[len(st) - k:]
            del st[len(st) - k:]
            a = val(d) + reg(r)
            st[a:a + k] = v
        elif op == 'STOREI':
            a = st.pop()
            k = int(n)
            v = st[len(st) - k:]
            del st[len(st) - k:]
            st[a:a + k] = v
        elif op == 'PUSH':
            st.extend([None] * int(d))
        elif op == 'POP':
            k = int(n)
            dd = int(d)
            top = st[len(st) - k:] if k else []
            del st[len(st) - k - dd:]
            st.extend(top)
        elif op == 'JUMP':
            CP = val(d)
        elif op == 'JUMPIF':
            v = st.pop()
            if v == int(n):
                CP = val(d)
        elif (op == 'CALL' and r == 'PB') or (op == 'CALL' and d in PRIMS):
            prim(d, st, out)
        elif op == 'CALL':
            sl = reg(n) if n else 0
            base = len(st)
            st.extend([sl, LB, CP])
            LB = base
            CP = val(d)
        elif op == 'RETURN':
            k = int(n)
            res = st[len(st) - k:] if k else []
            ra = st[LB + 2]
            dl = st[LB + 1]
            del st[LB - int(d):]
            LB = dl
            st.extend(res)
            CP = ra
        else:
            raise ValueError(f'Instrução desconhecida: {op}')

        maxST = max(maxST, len(st))
        if trace:
            log.append((steps, CP, LB, len(st), list(st)))
        if steps > maxsteps:
            raise RuntimeError(f'Limite de {maxsteps} passos excedido (possível loop infinito)')

    return dict(out=''.join(out), steps=steps, maxST=maxST, stack=st, log=log)


def run_file(path, trace=False, maxsteps=100000):
    with open(path, 'r', encoding='utf-8') as f:
        src = f.read()
    return run(src, trace=trace, maxsteps=maxsteps)


def main():
    parser = argparse.ArgumentParser(
        description='Interpretador da Triangle Abstract Machine (TAM)'
    )
    parser.add_argument('arquivo', help='Caminho para o arquivo com instruções TAM')
    parser.add_argument(
        '-t', '--trace',
        action='store_true',
        help='Exibe o passo a passo da execução (CP, LB e pilha)'
    )
    parser.add_argument(
        '-s', '--stats',
        action='store_true',
        help='Exibe estatísticas ao final (passos e pilha)'
    )
    parser.add_argument(
        '-m', '--maxsteps',
        type=int,
        default=100000,
        help='Limite máximo de passos (padrão: 100000)'
    )
    args = parser.parse_args()

    try:
        res = run_file(args.arquivo, trace=args.trace, maxsteps=args.maxsteps)
    except FileNotFoundError:
        print(f"Erro: arquivo '{args.arquivo}' não encontrado.", file=sys.stderr)
        sys.exit(1)
    except Exception as e:
        print(f'Erro durante a execução: {e}', file=sys.stderr)
        sys.exit(1)

    if res['out']:
        print(res['out'], end='' if res['out'].endswith('\n') else '\n')

    if args.trace:
        print('\n--- TRACE ---')
        for step, cp, lb, st_len, stack in res['log']:
            print(f'step={step:4d} | CP={cp:3d} | LB={lb:3d} | len={st_len:2d} | stack={stack}')

    if args.stats:
        print(f"\n--- STATS ---\nPassos: {res['steps']} | Pilha máxima: {res['maxST']} | Pilha final: {res['stack']}")


if __name__ == '__main__':
    main()