#!/usr/bin/env python3
"""Create: Engine Engineer (R-unic, MIT) ships its engine simulation as plain Java 17 with no Minecraft imports.
This rewrites that source for Java 8: records -> final classes (fields, canonical ctor, accessors, equals/hashCode).
usage: port_engine_sim.py <dir with the copied sim/*.java>   (edits in place; the few other Java 9+ bits are fixed by hand)"""
import os, re, sys

HEAD = re.compile(r'^(\s*)((?:public |private |static |final )*)record (\w+)\s*\(', re.M)

def split_params(s):
    out, depth, cur = [], 0, ''
    for ch in s:
        if ch in '<(': depth += 1
        if ch in '>)': depth -= 1
        if ch == ',' and depth == 0: out.append(cur.strip()); cur = ''
        else: cur += ch
    if cur.strip(): out.append(cur.strip())
    return out

def match_close(src, i, o, c):
    depth = 0
    while True:
        if src[i] == o: depth += 1
        elif src[i] == c:
            depth -= 1
            if depth == 0: return i
        i += 1

def convert(src):
    while True:
        m = HEAD.search(src)
        if not m: return src
        ind, mods, name = m.group(1), m.group(2), m.group(3)
        p0 = m.end() - 1; p1 = match_close(src, p0, '(', ')')
        params = [re.sub(r'\s+', ' ', p) for p in split_params(src[p0 + 1:p1])]
        b0 = src.index('{', p1); b1 = match_close(src, b0, '{', '}')
        impl = src[p1 + 1:b0].strip()
        body = src[b0 + 1:b1]
        pairs = [(p.rsplit(' ', 1)[0].replace('@Nullable ', ''), p.rsplit(' ', 1)[1], '@Nullable ' in p) for p in params]
        t = ind + '\t'
        compact = re.search(r'^\s*(?:public )?' + name + r'\s*\{', body, re.M)
        cbody = ''
        if compact:
            c0 = body.index('{', compact.start()); c1 = match_close(body, c0, '{', '}')
            cbody = body[c0 + 1:c1]
            body = body[:compact.start()] + body[c1 + 1:]
        gen = ''.join(f'{t}private final {ty} {n};\n' for ty, n, _ in pairs)
        gen += f'{t}public {name}(' + ', '.join(f'{ty} {n}' for ty, n, _ in pairs) + ') {' + cbody.rstrip() + '\n'
        gen += ''.join(f'{t}\tthis.{n} = {n};\n' for _, n, _ in pairs) + f'{t}}}\n'
        for ty, n, _ in pairs:
            if not re.search(r'\b' + re.escape(ty.split('<')[0]) + r'(<[^>]*>)?(\[\])? ' + n + r'\(\)', body):
                gen += f'{t}public {ty} {n}() {{ return {n}; }}\n'
        if 'boolean equals(' not in body:
            arr = lambda ty: ty.endswith('[]')
            gen += f'{t}@Override public boolean equals(Object o) {{\n{t}\tif (!(o instanceof {name})) return false;\n{t}\t{name} that = ({name}) o;\n{t}\treturn ' + \
                (' && '.join((f'java.util.Arrays.equals({n}, that.{n})' if arr(ty) else f'java.util.Objects.equals({n}, that.{n})') for ty, n, _ in pairs) or 'true') + f';\n{t}}}\n'
            gen += f'{t}@Override public int hashCode() {{ return java.util.Arrays.deepHashCode(new Object[] {{' + ', '.join(n for _, n, _ in pairs) + f'}}); }}\n'
        nested = ind != ''
        cls = f'{ind}{mods}{"static " if nested and "static" not in mods else ""}final class {name} {impl} {{\n{gen}{body}}}'
        src = src[:m.start()] + cls + src[b1 + 1:]

for f in sorted(os.listdir(sys.argv[1])):
    if not f.endswith('.java'): continue
    p = os.path.join(sys.argv[1], f); s = open(p).read()
    n = convert(s)
    n = n.replace('import org.jetbrains.annotations.Nullable;', 'import javax.annotation.Nullable;')
    n = re.sub(r'(\w+)\.@Nullable (\w+)', r'@Nullable \1.\2', n)
    if n != s: open(p, 'w').write(n)
