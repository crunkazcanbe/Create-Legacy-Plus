#!/usr/bin/env python3
"""Guard for files that now come from Create (MIT-era 6cd9c9be, via tools/port_create_model.py).

tools/create_ported_manifest.txt lists them (asset path relative to src/main/resources + md5 at port time).
Our older art generators (gen_create_look.py, ...) call is_ported(path) and skip those files, so a rerun cannot
put our pre-Create art back.  CLI:  create_ported.py --verify   (list ported files that changed since the port)
                                   create_ported.py --restore  (git checkout those files)"""
import hashlib, os, subprocess, sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES = os.path.join(ROOT, 'src/main/resources')
MANIFEST = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'create_ported_manifest.txt')
_cache = None


def _load():
    global _cache
    if _cache is None:
        _cache = {}
        if os.path.exists(MANIFEST):
            for line in open(MANIFEST):
                if line.strip() and not line.startswith('#'):
                    rel, md5 = line.rsplit(' ', 1)
                    _cache[rel] = md5.strip()
    return _cache


def is_ported(path):
    """True if <path> (absolute or relative to src/main/resources) is a file ported from Create"""
    rel = os.path.relpath(os.path.abspath(path), os.path.abspath(RES))
    return rel in _load()


def md5(p):
    return hashlib.md5(open(p, 'rb').read()).hexdigest()


def rebuild(create_textures, base='4e37b9f'):
    """manifest = every asset changed since <base> (the pre-port commit) + every texture byte-identical to Create's"""
    real = set()
    for dp, _, fs in os.walk(create_textures):
        for f in fs: real.add(md5(os.path.join(dp, f)))
    git = lambda *a: subprocess.run(['git'] + list(a), cwd=ROOT, capture_output=True, text=True).stdout
    files = set(os.path.join(ROOT, f) for f in git('diff', '--name-only', base, '--', 'src/main/resources/assets').split())
    for line in git('status', '--porcelain', '-uall', 'src/main/resources/assets').splitlines():
        files.add(os.path.join(ROOT, line[3:]))
    for dp, _, fs in os.walk(os.path.join(RES, 'assets/create/textures')):
        for f in fs:
            if md5(os.path.join(dp, f)) in real: files.add(os.path.join(dp, f))
    rows = sorted({os.path.relpath(f, RES) + ' ' + md5(f) for f in files if os.path.isfile(f)})
    open(MANIFEST, 'w').write('# files ported from Create 6cd9c9be (MIT era); see tools/create_ported.py\n' + '\n'.join(rows) + '\n')
    print(len(rows), 'files in manifest')


if __name__ == '__main__':
    if '--rebuild' in sys.argv:
        rebuild(sys.argv[sys.argv.index('--rebuild') + 1]); sys.exit()
    drift = [r for r, h in _load().items() if not os.path.exists(os.path.join(RES, r)) or md5(os.path.join(RES, r)) != h]
    for r in drift: print('changed:', r)
    if '--restore' in sys.argv and drift:
        subprocess.call(['git', 'checkout', 'HEAD', '--'] + [os.path.join('src/main/resources', r) for r in drift], cwd=ROOT)
    print(len(_load()), 'ported files,', len(drift), 'changed')
