# SPDX-FileCopyrightText: 2026 Syris-EkzD
# SPDX-License-Identifier: GPL-3.0-or-later
"""Pinned yt-dlp API. No caller-defined options, paths, cookies or updater."""
import json
import os
import time
from urllib.parse import urlsplit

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


class SingleVideoDL(YoutubeDL):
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
             "--paths", "temp:" + output]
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
    stage = "VIDEO_INSPECTION"
    logger = Quiet()
    try:
        if __version__ != "2026.11.23":
            return "failed"
        host = urlsplit(url).hostname
        family = next((k for k, v in HOSTS.items() if host in v.split()), None)
        if family is None:
            return "unsupported"
        reporter.report(stage, -1)
        with SingleVideoDL(options(url, output, ["--flat-playlist", "--playlist-end", "2", "--simulate"], logger)) as ydl:
            info = ydl.extract_info(url, download=False)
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
            single(info, family)
            if info["id"] != expected_id or not potential_combined_format(info):
                return "unsupported"
        return "ok"
    except Unsupported:
        return "unsupported"
    except Exception:
        # Never transfer raw provider diagnostics, URLs or metadata to the UI.
        return "no_video" if stage == "VIDEO_INSPECTION" and logger.no_video else "failed"
