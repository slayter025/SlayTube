# helper do silnika SlayTube
#   unpack <zip> <dir>   wypakowuje yt-dlp do folderu (wtedy python może zapisać .pyc)
#   warm <dir>           importuje co trzeba, żeby .pyc powstały od razu
#   serve <dir>          stały proces: JSON ze stdin, odpowiedź jedną linią
import sys
import os

MARK = '@@SLAY@@'


def _import_engine(path):
    sys.path.insert(0, path)
    import yt_dlp  # noqa: F401
    import yt_dlp.extractor.youtube  # noqa: F401
    return yt_dlp


def unpack(src, dst):
    import zipfile
    with zipfile.ZipFile(src) as z:
        z.extractall(dst)
    if not os.path.isfile(os.path.join(dst, '__main__.py')) or \
            not os.path.isfile(os.path.join(dst, 'yt_dlp', '__init__.py')):
        raise SystemExit('unpack: missing files')


def warm(path):
    _import_engine(path)
    try:
        import yt_dlp.postprocessor  # noqa: F401
        import yt_dlp.downloader  # noqa: F401
    except Exception:
        pass


_ies = None


def match(url):
    # czy jakiś ekstraktor (poza ogólnym) łapie ten link, bez łączenia z siecią
    global _ies
    if _ies is None:
        from yt_dlp.extractor import gen_extractor_classes
        _ies = [ie for ie in gen_extractor_classes() if ie.ie_key() != 'Generic']
    for ie in _ies:
        try:
            if ie.suitable(url):
                return ie.ie_key()
        except Exception:
            pass
    return None


def nettest(proxy):
    # skąd widzą nas serwisy (ip + kraj), przez proxy albo bez
    import yt_dlp
    opts = {'quiet': True, 'no_warnings': True, 'socket_timeout': 15}
    if proxy:
        opts['proxy'] = proxy
    with yt_dlp.YoutubeDL(opts) as ydl:
        txt = ydl.urlopen('https://www.cloudflare.com/cdn-cgi/trace').read().decode('utf-8', 'replace')
    d = dict(line.split('=', 1) for line in txt.splitlines() if '=' in line)
    return {'ip': d.get('ip'), 'loc': d.get('loc')}


def _sc_downloadable(item):
    # bez DRM, bez samych 30 s podglądu i bez blokady regionalnej
    if item.get('policy') in ('BLOCK', 'SNIP'):
        return False
    for t in (item.get('media') or {}).get('transcodings') or []:
        proto = ((t.get('format') or {}).get('protocol') or '')
        url = t.get('url') or ''
        if not url or proto.startswith(('ctr-', 'cbc-')) or proto == 'encrypted-hls' or '/encrypted-hls' in url:
            continue
        if t.get('snipped') or '/preview/' in url or (t.get('preset') or '').startswith('abr'):
            continue
        return True
    return False


def _sc_search(ydl, query, n):
    from yt_dlp.utils import update_url_query
    ie = ydl.get_info_extractor('SoundcloudSearch')
    ie.initialize()
    url = update_url_query(ie._API_V2_BASE + 'search/tracks', {
        'q': query, 'limit': 50, 'linked_partitioning': 1, 'offset': 0})
    out = []
    pages = 0
    while url and len(out) < n and pages < 5:
        pages += 1
        r = ie._call_api(url, query, 'page %d' % pages, headers=ie._HEADERS)
        for item in r.get('collection') or []:
            if not item or not item.get('permalink_url') or not _sc_downloadable(item):
                continue
            art = item.get('artwork_url') or (item.get('user') or {}).get('avatar_url')
            if art:
                art = art.replace('-large.', '-t500x500.')
            ms = item.get('full_duration') or item.get('duration')
            out.append({
                'id': str(item.get('id')),
                'url': item['permalink_url'],
                'title': item.get('title'),
                'channel': (item.get('user') or {}).get('username'),
                'duration': ms / 1000 if ms else None,
                'views': item.get('playback_count'),
                'thumbnail': art,
            })
        url = r.get('next_href')
    return out[:n]


def _cda_search(ydl, query, n):
    import re
    import html
    from urllib.parse import quote
    from yt_dlp.networking import Request
    page = ydl.urlopen(Request('https://www.cda.pl/info/' + quote(query), headers={
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36',
        'Accept-Language': 'pl-PL,pl;q=0.9',
    })).read().decode('utf-8', 'replace')
    out = []
    seen = set()
    for block in page.split('<div class="video-clip"')[1:]:
        block = block[:4000]
        m = re.search(r'class="link-title-visit"\s+href="([^"]*/video/([0-9a-z]+)[^"]*)"[^>]*>(.*?)</a>', block, re.S)
        if not m or m.group(2) in seen:
            continue
        vid = m.group(2)
        seen.add(vid)
        img = re.search(r'<img[^>]+src="([^"]+)"', block)
        dur = re.search(r'class="timeElem">\s*([0-9:]+)\s*<', block)
        secs = None
        if dur:
            secs = 0
            for part in dur.group(1).split(':'):
                secs = secs * 60 + int(part)
        thumb = img.group(1) if img else None
        if thumb and thumb.startswith('//'):
            thumb = 'https:' + thumb
        out.append({
            'id': vid,
            'url': 'https://www.cda.pl/video/' + vid,
            'title': html.unescape(re.sub(r'<[^>]+>', '', m.group(3))).strip(),
            'channel': 'CDA Premium' if 'flag-video-premium' in block else 'CDA',
            'duration': secs,
            'thumbnail': thumb,
        })
        if len(out) >= n:
            break
    return out


def site_search(source, query, n, args):
    # wyszukiwanie poza YouTube; args to te same opcje co przy zwykłych komendach (proxy, cookies, cache)
    import yt_dlp
    opts = yt_dlp.parse_options(list(args or [])).ydl_opts
    opts.update({'quiet': True, 'no_warnings': True, 'noprogress': True})
    with yt_dlp.YoutubeDL(opts) as ydl:
        if source == 'soundcloud':
            return _sc_search(ydl, query, n)
        if source == 'cda':
            return _cda_search(ydl, query, n)
    raise ValueError('unknown source ' + str(source))


def serve(path):
    import io
    import json
    import time
    import contextlib
    import traceback

    # odpowiedzi idą osobnym fd, a zwykłe stdout przekierowane na stderr,
    # żeby śmieci np. z procesów pomocniczych nie rozwaliły protokołu
    proto = os.fdopen(os.dup(1), 'w', encoding='utf-8', buffering=1)
    os.dup2(2, 1)
    sys.stdout = io.TextIOWrapper(os.fdopen(1, 'wb', buffering=0), encoding='utf-8', write_through=True)

    def send(obj):
        proto.write(MARK + json.dumps(obj) + '\n')
        proto.flush()

    try:
        yt_dlp = _import_engine(path)
        version = getattr(getattr(yt_dlp, 'version', None), '__version__', None)
    except BaseException as e:
        send({'ready': False, 'error': repr(e)})
        return
    send({'ready': True, 'version': version})

    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            req = json.loads(line)
        except ValueError:
            continue
        if req.get('cmd') == 'exit':
            break
        if req.get('cmd') == 'nettest':
            try:
                r = nettest(req.get('proxy'))
                send({'id': req.get('id'), 'ok': True, 'ip': r.get('ip'), 'loc': r.get('loc')})
            except BaseException as e:
                send({'id': req.get('id'), 'ok': False, 'error': str(e)})
            continue
        if req.get('cmd') == 'search':
            try:
                with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
                    items = site_search(req.get('source'), req.get('query') or '', int(req.get('n') or 25), req.get('args'))
                send({'id': req.get('id'), 'ok': True, 'items': items})
            except BaseException as e:
                send({'id': req.get('id'), 'ok': False, 'error': str(e)})
            continue
        if req.get('cmd') == 'match':
            try:
                send({'id': req.get('id'), 'match': match(req.get('url') or '')})
            except BaseException as e:
                send({'id': req.get('id'), 'match': None, 'error': repr(e)})
            continue
        out, err = io.StringIO(), io.StringIO()
        code = 0
        t0 = time.time()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            try:
                yt_dlp.main(list(req.get('args') or []))
            except SystemExit as ex:
                c = ex.code
                if c is None:
                    code = 0
                elif isinstance(c, int):
                    code = c
                else:
                    err.write(str(c))
                    code = 1
            except BaseException:
                traceback.print_exc()
                code = 1
        send({
            'id': req.get('id'),
            'code': code,
            'out': out.getvalue(),
            'err': err.getvalue(),
            'ms': int((time.time() - t0) * 1000),
        })


def main():
    if len(sys.argv) < 3:
        raise SystemExit(2)
    cmd = sys.argv[1]
    if cmd == 'unpack':
        unpack(sys.argv[2], sys.argv[3])
    elif cmd == 'warm':
        warm(sys.argv[2])
    elif cmd == 'serve':
        serve(sys.argv[2])
    else:
        raise SystemExit(2)


if __name__ == '__main__':
    main()
