"""Disposable provider feasibility probe. No arbitrary options or output paths."""
import ipaddress
import json
import os
import socket
import ssl
import urllib.error
import urllib.parse
import urllib.request

from yt_dlp import YoutubeDL, parse_options

HOSTS = {
    "facebook": "facebook.com www.facebook.com m.facebook.com web.facebook.com mbasic.facebook.com fb.watch www.fb.watch",
    "instagram": "instagram.com www.instagram.com m.instagram.com instagr.am",
    "tiktok": "tiktok.com www.tiktok.com m.tiktok.com vm.tiktok.com vt.tiktok.com",
    "x": "x.com www.x.com twitter.com www.twitter.com mobile.twitter.com t.co",
}
VIDEO_FORMAT = "best[ext=mp4][vcodec!=?none][acodec!=?none]/best[vcodec!=?none][acodec!=?none]"
PREFIXES = {"facebook": "facebook", "instagram": "instagram", "tiktok": "tiktok", "x": "twitter"}


def validate(url):
    if not isinstance(url, str) or len(url) > 2048 or not url or any(c.isspace() or ord(c) < 32 or ord(c) == 127 for c in url):
        raise ValueError("invalid URL")
    p = urllib.parse.urlsplit(url)
    host = p.hostname
    family = next((k for k, v in HOSTS.items() if host in v.split()), None)
    if p.scheme != "https" or p.username is not None or p.password is not None or "#" in url or p.port not in (None, 443) or family is None:
        raise ValueError("unsupported HTTPS provider URL")
    addresses = socket.getaddrinfo(host, 443, type=socket.SOCK_STREAM)
    if not addresses or any(not ipaddress.ip_address(a[4][0]).is_global or ipaddress.ip_address(a[4][0]).is_multicast for a in addresses):
        raise ValueError("nonpublic host")
    return family


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def preflight(url):
    family = validate(url)
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())
    for _ in range(6):
        if validate(url) != family:
            raise ValueError("cross-provider redirect")
        req = urllib.request.Request(url, headers={"Range": "bytes=0-0"})
        try:
            with opener.open(req, timeout=10) as response:
                if 200 <= response.status < 300:
                    return url, family
                raise ValueError("preflight HTTP failure")
        except urllib.error.HTTPError as error:
            try:
                if not (300 <= error.code < 400 and error.headers.get("Location")):
                    raise ValueError("preflight HTTP failure") from None
                url = urllib.parse.urljoin(url, error.headers["Location"])
            finally:
                error.close()
    raise ValueError("redirect limit")


class Quiet:
    def debug(self, message):
        pass

    def warning(self, message):
        pass

    def error(self, message):
        pass


def options(url, extra):
    fixed = ["--ignore-config", "--no-playlist", "--socket-timeout", "20",
             "--retries", "1", "--no-cache-dir", "--quiet", "--no-warnings",
             "--proxy", "", "--no-js-runtimes", "--no-remote-components"]
    opts = parse_options(fixed + extra + [url]).ydl_opts
    opts["logger"] = Quiet()
    return opts


def single(info, family):
    if not isinstance(info, dict) or info.get("_type", "video") != "video" or "entries" in info:
        raise ValueError("not one video")
    if info.get("playlist_id") is not None or info.get("playlist") is not None:
        raise ValueError("playlist")
    if not info.get("id") or not (info.get("url") or info.get("formats")):
        raise ValueError("missing video")
    if not str(info.get("extractor_key", "")).lower().startswith(PREFIXES[family]):
        raise ValueError("unexpected extractor")


def combined_format(info):
    return all(isinstance(info.get(key), str) and info[key] and info[key] != "none"
               for key in ("vcodec", "acodec"))


def potential_combined_format(info):
    # Missing metadata is unknown, not proof that a track is absent.
    return all(info.get(key) != "none" for key in ("vcodec", "acodec"))


def run(url, output):
    # Output comes from the private Java worker, not the instrumentation caller.
    stage = "preflight"
    combined_count = None
    eligible_count = None
    try:
        url, family = preflight(url)
        stage = "metadata"
        with YoutubeDL(options(url, ["--flat-playlist", "--playlist-end", "2", "--simulate"])) as ydl:
            info = ydl.extract_info(url, download=False)
            single(info, family)
            if len(json.dumps(ydl.sanitize_info(info))) > 1_000_000:
                raise ValueError("metadata limit")
        stage = "format_selection"
        formats = info.get("formats") or [info]
        combined_count = sum(combined_format(item) for item in formats)
        eligible_count = sum(potential_combined_format(item) for item in formats)
        if eligible_count == 0:
            return json.dumps({"ok": False, "stage": stage,
                               "error": "NoCombinedVideoFormat", "combined_count": combined_count, "eligible_count": 0})
        stage = "transfer"
        with YoutubeDL(options(url, ["--break-match-filters", "!playlist_id",
                "--max-filesize", "100M", "--limit-rate", "2M", "--fragment-retries", "1",
                "-f", VIDEO_FORMAT, "-o", os.path.join(output, "video.%(ext)s")])) as ydl:
            info = ydl.extract_info(url, download=True)
            single(info, family)
            if not potential_combined_format(info):
                raise ValueError("selected format explicitly lacks video or audio")
        stage = "tls_evidence"
        return json.dumps({"ok": True, "provider": family, "combined_count": combined_count, "eligible_count": eligible_count, "openssl": ssl.OPENSSL_VERSION,
                           "ca_count": ssl.create_default_context().cert_store_stats()["x509_ca"]})
    except Exception as error:
        # Do not propagate private URL, response text, metadata, or tracebacks to reports.
        return json.dumps({"ok": False, "stage": stage, "error": type(error).__name__, "combined_count": combined_count, "eligible_count": eligible_count})
