"""See README. The Cloudflare calls with account access are made by the connector; this only prepares and uploads files."""
import base64, hashlib, json, os, shutil, subprocess, sys, tempfile
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = '/tmp/nightlisten-release'
TYPES = {'js': 'text/javascript', 'css': 'text/css', 'html': 'text/html', 'webmanifest': 'application/manifest+json', 'png': 'image/png', 'woff2': 'font/woff2', 'txt': 'text/plain'}
def files():
    m = {}
    for r, _, fs in os.walk(OUT):
        for f in sorted(fs):
            if f == '_headers': continue
            p = os.path.join(r, f); b = open(p, 'rb').read()
            h = hashlib.sha256(base64.b64encode(b) + f.rsplit('.', 1)[-1].encode()).hexdigest()[:32]
            m['/' + os.path.relpath(p, OUT)] = {'hash': h, 'size': len(b)}
    return m
if sys.argv[1] == 'stamp':
    shutil.rmtree(OUT, ignore_errors=True); shutil.copytree(HERE + '/public', OUT)
    p = OUT + '/sw.js'; s = open(p).read(); assert '__VERSION__' in s; open(p, 'w').write(s.replace('__VERSION__', sys.argv[2]))
    print(json.dumps(files(), separators=(',', ':')))
else:
    a = json.load(open(sys.argv[2])); by = {v['hash']: k for k, v in files().items()}; d = tempfile.mkdtemp(); token = None if a['buckets'] else a['jwt']
    for bucket in a['buckets']:
        args = []
        for h in bucket:
            f = os.path.join(d, h); open(f, 'w').write(base64.b64encode(open(OUT + by[h], 'rb').read()).decode())
            args += ['-F', f'{h}=@{f};filename={h};type={TYPES[by[h].rsplit(".", 1)[1]]}']
        r = json.loads(subprocess.run(['curl', '-sS', '-m', '60', '-X', 'POST', '-H', 'Authorization: Bearer ' + a['jwt'], *args, 'https://api.cloudflare.com/client/v4/accounts/' + a['account'] + '/workers/assets/upload?base64=true'], capture_output=True, text=True, check=True).stdout)
        assert r['success'], r; token = (r.get('result') or {}).get('jwt') or token
    print(token)
