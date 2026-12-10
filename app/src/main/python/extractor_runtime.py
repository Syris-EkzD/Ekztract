# SPDX-FileCopyrightText: 2026 Syris-EkzD
# SPDX-License-Identifier: GPL-3.0-or-later
"""Pinned yt-dlp API. No caller-defined options, paths, cookies or updater."""
import json
import os
import time
import ipaddress
import socket
import urllib.request
from contextlib import contextmanager
from threading import Lock
from urllib.parse import urlsplit, urljoin

from yt_dlp.networking._urllib import UrllibRH, RedirectHandler
from yt_dlp.networking.exceptions import RequestError
from yt_dlp.downloader import get_suitable_downloader
from yt_dlp.downloader.http import HttpFD
from yt_dlp.downloader.hls import HlsFD
from yt_dlp.downloader.dash import DashSegmentsFD
from yt_dlp.downloader.external import FFmpegFD
from yt_dlp.postprocessor.ffmpeg import FFmpegPostProcessor

from yt_dlp import YoutubeDL, parse_options
from yt_dlp.version import __version__

HOSTS = {
    "facebook": "facebook.com www.facebook.com m.facebook.com web.facebook.com mbasic.facebook.com fb.watch www.fb.watch",
    "instagram": "instagram.com www.instagram.com m.instagram.com instagr.am",
    "tiktok": "tiktok.com www.tiktok.com m.tiktok.com vm.tiktok.com vt.tiktok.com",
    "twitter": "x.com www.x.com twitter.com www.twitter.com mobile.twitter.com t.co",
}
VIDEO_FORMAT = "best[ext=mp4][vcodec!=?none][acodec!=?none]/best[vcodec!=?none][acodec!=?none]"


class Unsupported(ValueError):
    pass


class PolicyDenied(RequestError):
    pass


def public_address(value):
    address = ipaddress.ip_address(value)
    if isinstance(address, ipaddress.IPv6Address):
        if address.ipv4_mapped is not None:
            return public_address(str(address.ipv4_mapped))
        if address not in ipaddress.ip_network("2000::/3") or any(
                address in ipaddress.ip_network(network) for network in
                ("2001::/23", "2001:db8::/32", "2002::/16", "3fff::/16")):
            return False
    elif any(address in ipaddress.ip_network(network) for network in
             ("192.0.0.0/24", "192.88.99.0/24")):
        return False
    return address.is_global and not address.is_multicast and not address.is_reserved


class RequestPolicy:
    """Per-YoutubeDL latch; a swallowed policy error must not become success."""
    def __init__(self):
        self.denied = False

    def deny(self):
        self.denied = True
        raise PolicyDenied("Network policy denied a request")

    def require_url(self, url, *, resolve=True):
        try:
            if any(c.isspace() or ord(c) < 32 or ord(c) == 127 for c in url):
                self.deny()
            parts = urlsplit(url)
            if (parts.scheme.lower() != "https" or not parts.hostname
                    or parts.username is not None or parts.password is not None
                    or "%" in parts.hostname or "\\" in parts.netloc
                    or parts.port not in (None, 443)):
                self.deny()
            if resolve:
                addresses = socket.getaddrinfo(parts.hostname, parts.port or 443,
                                               type=socket.SOCK_STREAM)
                if not addresses or not all(public_address(item[4][0]) for item in addresses):
                    self.deny()
        except (ValueError, OSError, UnicodeError):
            self.deny()

    def require_clean(self):
        if self.denied:
            self.deny()


class RestrictedUrllibRH(UrllibRH):
    _SUPPORTED_URL_SCHEMES = ("https",)

    def __init__(self, *, policy, **kwargs):
        self.policy = policy
        super().__init__(**kwargs)

    def _get_proxies(self, request):
        if any(value for key, value in (request.proxies or self.proxies).items() if key != "no"):
            self.policy.deny()
        return {}

    def _validate(self, request):
        self.policy.require_url(request.url, resolve=False)
        self._get_proxies(request)
        super()._validate(request)

    def _create_instance(self, proxies, cookiejar, legacy_ssl_support=None):
        if proxies:
            self.policy.deny()
        opener = super()._create_instance({}, cookiejar, legacy_ssl_support)
        policy = self.policy

        class Gate(urllib.request.BaseHandler):
            # Before proxy/header processing and every actual opener dispatch.
            handler_order = 50

            def https_request(self, req):
                # yt-dlp's HTTPHandler also accepts an internal SOCKS
                # routing header independently of the proxy dictionary.
                if any(name.lower() == "ytdl-socks-proxy" for name, _ in req.header_items()):
                    policy.deny()
                policy.require_url(req.full_url)
                return req

            http_request = ftp_request = file_request = data_request = https_request

        class RedirectGate(RedirectHandler):
            # Check even schemes that CPython itself would reject before
            # redirect_request, so optional/handled errors still latch.
            handler_order = 499

            def http_error_302(self, req, fp, code, msg, headers):
                location = headers.get("location", headers.get("uri"))
                if location is not None:
                    try:
                        # Preserve upstream escaping of path/query spaces; the
                        # resolved opener request is validated before transport.
                        target = urljoin(req.full_url, location)
                        if (urlsplit(target).scheme.lower() != "https"
                                or urlsplit(target).port not in (None, 443)):
                            policy.deny()
                    except (ValueError, PolicyDenied):
                        fp.close()
                        policy.deny()
                return super().http_error_302(req, fp, code, msg, headers)

            http_error_301 = http_error_303 = http_error_307 = http_error_308 = http_error_302

        opener.add_handler(Gate())
        opener.add_handler(RedirectGate())
        return opener


# RuntimeWorker admits one task per one-shot process. Scope the pinned
# class hooks to that task, not a ContextVar (which new threads don't inherit).
# Restore on every exit; the lock also serializes accidental concurrent runs.
_ffmpeg_lock = Lock()


@contextmanager
def without_ffmpeg():
    with _ffmpeg_lock:
        original_paths = FFmpegPostProcessor._determine_executables
        # real_download is inherited in the pinned version; restore the
        # original class dictionary, not a new shadowing attribute.
        original_download = FFmpegFD.__dict__.get("real_download")

        def deny_external(fd, filename, info):
            fd.ydl.policy.deny()

        try:
            FFmpegPostProcessor._determine_executables = lambda self: {}
            FFmpegFD.real_download = deny_external
            yield
        finally:
            if original_download is None:
                del FFmpegFD.real_download
            else:
                FFmpegFD.real_download = original_download
            FFmpegPostProcessor._determine_executables = original_paths


class SingleVideoDL(YoutubeDL):
    def __init__(self, params=None, auto_init=True):
        self.policy = RequestPolicy()
        super().__init__(params, auto_init=auto_init)

    def build_request_director(self, handlers, preferences=None):
        # No registered optional handler can become a fallback.
        from functools import partial
        return super().build_request_director(
            [partial(RestrictedUrllibRH, policy=self.policy)])

    def urlopen(self, req):
        # Validate before YoutubeDL strips userinfo or normalizes the URL.
        url = req if isinstance(req, str) else (
            req.full_url if isinstance(req, urllib.request.Request) else req.url)
        self.policy.require_url(url, resolve=False)
        if not isinstance(req, str) and any(
                key.lower() in ("ytdl-socks-proxy", "ytdl-request-proxy")
                for key in req.headers):
            self.policy.deny()
        return super().urlopen(req)

    def dl(self, name, info, subtitle=False, test=False):
        # Pinned YoutubeDL.dl reduces params for probes. Select and execute
        # exactly one admitted class with the same effective params, including
        # the native restriction omitted by upstream's reduced probe dict.
        self.policy.require_url(info.get("url", ""), resolve=False)
        if test:
            verbose = self.params.get("verbose")
            quiet = self.params.get("quiet") or not verbose
            params = {
                "test": True, "quiet": quiet, "verbose": verbose,
                "noprogress": quiet, "nopart": True, "skip_unavailable_fragments": False,
                "keep_fragments": False, "overwrites": True, "_no_ytdl_file": True,
                "external_downloader": "native",
                "ffmpeg_location": self.params.get("ffmpeg_location"),
            }
        else:
            params = self.params
        downloader = get_suitable_downloader(info, params, to_stdout=(name == "-"))
        if downloader not in (HttpFD, HlsFD, DashSegmentsFD):
            self.policy.deny()
        fd = downloader(self, params)
        if not test:
            for hook in self._progress_hooks:
                fd.add_progress_hook(hook)
        new_info = self._copy_infodict(info)
        if new_info.get("http_headers") is None:
            new_info["http_headers"] = self._calc_headers(new_info)
        result = fd.download(name, new_info, subtitle)
        self.policy.require_clean()
        # An ordinary failed probe may be skipped by _check_formats.
        # A failed transfer may not produce success.
        if not test and not result[0]:
            self.policy.deny()
        return result

    def process_ie_result(self, ie_result, download=True, extra_info=None):
        # Reject collection envelopes before yt-dlp can traverse entries.
        if (ie_result.get("_type", "video") not in ("video", "url", "url_transparent")
                or "entries" in ie_result or ie_result.get("additional_urls")):
            raise Unsupported("collection")
        return super().process_ie_result(ie_result, download, extra_info)


class Quiet:
    def __init__(self):
        self.no_video = False

    def debug(self, message):
        pass

    def warning(self, message):
        pass

    def error(self, message):
        if "no video could be found in this tweet" in message.lower():
            self.no_video = True


def options(url, output, extra, logger):
    fixed = ["--ignore-config", "--no-playlist", "--socket-timeout", "20",
             "--retries", "1", "--no-cache-dir", "--quiet", "--no-warnings",
             "--proxy", "", "--no-js-runtimes", "--no-remote-components",
             "--downloader", "native", "--abort-on-unavailable-fragments",
             "--abort-on-error", "--ffmpeg-location", os.path.join(output, ".disabled-ffmpeg"),
             "--paths", "temp:" + output]
    # The task directory is private and initially empty. Never search PATH
    # for ffmpeg, including HlsFD's internal fallback.
    if os.path.lexists(os.path.join(output, ".disabled-ffmpeg")):
        raise Unsupported("unexpected executable path")
    opts = parse_options(fixed + extra + [url]).ydl_opts
    opts["logger"] = logger
    return opts


def single(info, family):
    if (not isinstance(info, dict) or info.get("_type", "video") != "video"
            or "entries" in info or info.get("additional_urls") or info.get("additional_entries")
            or info.get("playlist_id") is not None or info.get("playlist") is not None
            or not info.get("id") or not (info.get("url") or info.get("formats"))
            or not str(info.get("extractor_key", "")).lower().startswith(family)):
        raise Unsupported("not one provider video")


def combined_format(info):
    return all(isinstance(info.get(key), str) and info[key] and info[key] != "none"
               for key in ("vcodec", "acodec"))


def potential_combined_format(info):
    return all(info.get(key) != "none" for key in ("vcodec", "acodec"))


def run(url, output, reporter):
    with without_ffmpeg():
        return _run(url, output, reporter)


def _run(url, output, reporter):
    stage = "VIDEO_INSPECTION"
    logger = Quiet()
    try:
        if __version__ != "2026.11.23":
            return "failed"
        RequestPolicy().require_url(url, resolve=False)
        host = urlsplit(url).hostname
        family = next((k for k, v in HOSTS.items() if host in v.split()), None)
        if family is None:
            return "unsupported"
        reporter.report(stage, -1)
        with SingleVideoDL(options(url, output, ["--flat-playlist", "--playlist-end", "2", "--simulate"], logger)) as ydl:
            info = ydl.extract_info(url, download=False)
            ydl.policy.require_clean()
            single(info, family)
            metadata = json.dumps(ydl.sanitize_info(info))
            if len(metadata) > 1_000_000:
                return "unsupported"
            reporter.validateMetadata(metadata)
        if not any(potential_combined_format(item) for item in (info.get("formats") or [info])):
            return "unsupported"
        expected_id = info["id"]

        def match(info, *, incomplete=False):
            if info.get("playlist_id") is not None or info.get("playlist") is not None:
                raise Unsupported("playlist")
            if not incomplete:
                single(info, family)
                if info["id"] != expected_id or not potential_combined_format(info):
                    raise Unsupported("selection changed")
            return None

        last_progress = 0.0

        def progress(event):
            nonlocal last_progress
            now = time.monotonic()
            if now - last_progress < 0.5:
                return
            last_progress = now
            total = event.get("total_bytes") or event.get("total_bytes_estimate")
            downloaded = event.get("downloaded_bytes")
            percent = min(100, max(0, int(100 * downloaded / total))) if total and downloaded is not None else -1
            reporter.report("MEDIA_TRANSFER", percent)

        stage = "MEDIA_TRANSFER"
        reporter.report(stage, -1)
        opts = options(url, output, ["--max-filesize", "100M", "--limit-rate", "2M",
                "--fragment-retries", "1", "-f", VIDEO_FORMAT,
                "-o", os.path.join(output, "video.%(ext)s")], logger)
        opts["match_filter"] = match
        opts["progress_hooks"] = [progress]
        with SingleVideoDL(opts) as ydl:
            info = ydl.extract_info(url, download=True)
            ydl.policy.require_clean()
            if ydl._download_retcode:
                return "failed"
            single(info, family)
            if info["id"] != expected_id or not potential_combined_format(info):
                return "unsupported"
        return "ok"
    except (Unsupported, PolicyDenied):
        return "unsupported"
    except Exception:
        # Never transfer raw provider diagnostics, URLs or metadata to the UI.
        return "no_video" if stage == "VIDEO_INSPECTION" and logger.no_video else "failed"
