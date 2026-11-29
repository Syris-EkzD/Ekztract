"""Offline synthetic probe: no real URLs, credentials, or media."""
import json
import ssl
import sys
import time
from yt_dlp.version import __version__


def probe():
    return json.dumps({
        "python": sys.version.split()[0],
        "openssl": ssl.OPENSSL_VERSION,
        "yt_dlp": __version__,
        "metadata": {"id": "synthetic", "title": "Fixture", "_type": "video"},
    }, separators=(",", ":"))


def hold():
    # Bounded deliberately blocking Python work to exercise process cancellation.
    time.sleep(20)
    return "finished"
