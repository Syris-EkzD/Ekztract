"""Offline regression using the actual pinned yt-dlp selector; no provider requests."""
import sys
import unittest
import tempfile
from concurrent.futures import ThreadPoolExecutor
import io
import socket
import ssl
import urllib.error
import urllib.response
from email.message import Message
from yt_dlp.networking import Request
from yt_dlp.networking._urllib import HTTPHandler
from yt_dlp.networking.exceptions import RequestError, CertificateVerifyError
from yt_dlp.postprocessor.ffmpeg import FFmpegPostProcessor
from yt_dlp.downloader.external import FFmpegFD
from yt_dlp.downloader.http import HttpFD
from yt_dlp.downloader.fragment import FragmentFD, HttpQuietDownloader
from yt_dlp.utils import DownloadError
from unittest.mock import patch
from yt_dlp.extractor.common import InfoExtractor
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "main/python"))
from extractor_runtime import VIDEO_FORMAT, combined_format, potential_combined_format, SingleVideoDL, Unsupported, single, options, Quiet, run
from extractor_runtime import PolicyDenied, public_address, RestrictedUrllibRH, without_ffmpeg
from yt_dlp import YoutubeDL
from yt_dlp.version import __version__


def fmt(identifier, ext, video, audio):
    return {"format_id": identifier, "ext": ext, "vcodec": video, "acodec": audio,
            "url": "https://example.invalid/fixture"}


class SelectionTest(unittest.TestCase):
    def select(self, formats, spec=VIDEO_FORMAT):
        self.assertEqual("2026.11.23", __version__)
        with YoutubeDL({"quiet": True, "check_formats": False}) as ydl:
            return ydl._select_formats(formats, ydl.build_format_selector(spec))

    def test_audio_only_fallback_reproduced_and_rejected(self):
        audio = fmt("audio", "mp3", "none", "mp3")
        self.assertEqual([audio], self.select([audio], "best[ext=mp4]/best"))
        self.assertEqual([], self.select([audio]))

    def test_video_only_and_separate_tracks_rejected(self):
        video = fmt("video", "mp4", "h264", "none")
        audio = fmt("audio", "m4a", "none", "aac")
        self.assertEqual([], self.select([video]))
        self.assertEqual([], self.select([video, audio]))

    def test_combined_mp4_preferred(self):
        mp4 = fmt("mp4", "mp4", "h264", "aac")
        webm = fmt("webm", "webm", "vp9", "opus")
        self.assertEqual([mp4], self.select([mp4, webm]))

    def test_combined_other_container_fallback(self):
        webm = fmt("webm", "webm", "vp9", "opus")
        self.assertEqual([webm], self.select([webm]))

    def test_facebook_like_unknown_codec_formats(self):
        # Shape reported by local QA: eight video-only, one audio-only,
        # two MP4 formats without either codec field. No real URLs or IDs.
        formats = [fmt(str(i), "mp4", "h264", "none") for i in range(8)]
        formats.append(fmt("audio", "m4a", "none", "aac"))
        unknown = [fmt("unknown1", "mp4", None, None),
                   fmt("unknown2", "mp4", None, None)]
        for item in unknown:
            del item["vcodec"], item["acodec"]
        formats.extend(unknown)
        self.assertEqual(0, sum(combined_format(f) for f in formats))
        self.assertEqual(2, sum(potential_combined_format(f) for f in formats))
        self.assertEqual([], self.select(formats, "best[ext=mp4][vcodec!=none][acodec!=none]/best[vcodec!=none][acodec!=none]"))
        self.assertEqual([unknown[-1]], self.select(formats))

    def test_partial_unknown_allowed_but_explicit_absence_rejected(self):
        unknown = fmt("unknown", "mp4", "h264", None)
        audio = fmt("audio", "mp4", "none", None)
        video = fmt("video", "mp4", None, "none")
        self.assertTrue(potential_combined_format(unknown))
        self.assertFalse(potential_combined_format(audio))
        self.assertFalse(potential_combined_format(video))
        self.assertEqual([unknown], self.select([unknown, audio, video]))
        self.assertEqual([], self.select([audio, video]))

    def test_missing_codec_not_confirmed(self):
        self.assertFalse(combined_format({"vcodec": "h264"}))
        self.assertFalse(combined_format({"vcodec": "none", "acodec": "mp3"}))
        self.assertTrue(combined_format(fmt("mp4", "mp4", "h264", "aac")))


class BoundaryTest(unittest.TestCase):
    def test_collection_never_traversed(self):
        with SingleVideoDL({"quiet": True, "check_formats": False}) as ydl:
            for info in ({"_type": "playlist", "entries": []},
                         {"_type": "multi_video", "entries": []},
                         {"_type": "video", "additional_urls": ["https://example.invalid"]}):
                with self.assertRaises(Unsupported):
                    ydl.process_ie_result(info, download=True)

    def test_single_provider_identity(self):
        info = {"id": "one", "url": "https://example.invalid", "extractor_key": "TikTok"}
        single(info, "tiktok")
        for extra in ({"playlist_id": "collection"}, {"entries": []},
                      {"extractor_key": "Generic"}, {"additional_entries": [{}]}):
            with self.assertRaises(Unsupported):
                single(dict(info, **extra), "tiktok")

    def test_fixed_transfer_options(self):
        opts = options("https://www.tiktok.com/video/1", "/tmp/fixture",
                       ["--max-filesize", "100M", "--limit-rate", "2M",
                        "-f", VIDEO_FORMAT], Quiet())
        self.assertTrue(opts["noplaylist"])
        self.assertEqual(100 * 1024 * 1024, opts["max_filesize"])
        self.assertEqual(2 * 1024 * 1024, opts["ratelimit"])
        self.assertEqual(VIDEO_FORMAT, opts["format"])
        self.assertEqual("/tmp/fixture", opts["paths"]["temp"])


class TransferBoundaryReached(BaseException):
    """Stops the synthetic control at the actual yt-dlp downloader boundary."""


class Reporter:
    def report(self, stage, percent):
        pass

    def validateMetadata(self, metadata):
        pass


class PipelineTest(unittest.TestCase):
    def exercise(self, changed, accepted):
        def video(identifier):
            return {"id": identifier, "title": "synthetic", "formats": [
                fmt("combined", "mp4", "h264", "aac")]}

        responses = iter([video("original"), changed(video)])
        calls = []
        downloads = []

        class TikTokFixtureIE(InfoExtractor):
            _VALID_URL = r"https://www\.tiktok\.com/video/(?P<id>\d+)$"

            def _real_extract(self, url):
                calls.append(url)
                return next(responses)

        original_init = SingleVideoDL.__init__

        def init(ydl, params=None, auto_init=True):
            original_init(ydl, params, auto_init=False)
            ydl.add_info_extractor(TikTokFixtureIE())

        def dl(fd, name, info, *args, **kwargs):
            downloads.append(info["id"])
            raise TransferBoundaryReached()

        with (
            tempfile.TemporaryDirectory() as output,
            patch.object(SingleVideoDL, "__init__", init),
            patch.object(HttpFD, "download", dl),
            patch.object(YoutubeDL, "urlopen", side_effect=AssertionError("network forbidden")),
        ):
            if accepted:
                with self.assertRaises(TransferBoundaryReached):
                    run("https://www.tiktok.com/video/1", output, Reporter())
            else:
                self.assertEqual("unsupported", run("https://www.tiktok.com/video/1", output, Reporter()))
            self.assertEqual([], list(Path(output).iterdir()))
        self.assertEqual(2, len(calls))
        self.assertEqual(["original"] if accepted else [], downloads)

    def test_changed_id_rejected_before_download(self):
        self.exercise(lambda video: video("different"), False)

    def test_collection_rejected_before_download(self):
        self.exercise(lambda video: {"_type": "playlist", "id": "collection",
                                    "entries": [video("original")]}, False)

    def test_additional_entries_rejected_before_download(self):
        self.exercise(lambda video: dict(video("original"),
                      additional_urls=["https://example.invalid/other"]), False)

    def test_matching_single_video_reaches_downloader(self):
        self.exercise(lambda video: video("original"), True)


class TransportPolicyTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.opts = options("https://www.tiktok.com/video/1", self.temp.name, [], Quiet())
        self.dns = patch("socket.getaddrinfo", return_value=[
            (socket.AF_INET, socket.SOCK_STREAM, 6, "", ("8.8.8.8", 443))])
        self.resolve = self.dns.start()
        self.addCleanup(self.dns.stop)
        self.attempts = []
        self.redirect = None
        self.fail_urls = set()

        def open_https(handler, req):
            self.attempts.append(req.full_url)
            self.assertEqual(ssl.CERT_REQUIRED, handler._context.verify_mode)
            self.assertTrue(handler._context.check_hostname)
            headers = Message()
            headers["Content-Length"] = "2"
            status = 404 if req.full_url in self.fail_urls else 200
            if self.redirect is not None:
                headers["Location"] = self.redirect
                self.redirect = None
                status = 302
            response = urllib.response.addinfourl(io.BytesIO(b"ok"), headers, req.full_url, status)
            response.msg = "fixture"
            return response

        self.transport = patch.object(HTTPHandler, "https_open", open_https)
        self.transport.start()
        self.addCleanup(self.transport.stop)
        for method in ("http_open",):
            guard = patch.object(HTTPHandler, method, side_effect=AssertionError("cleartext transport"))
            mock = guard.start()
            self.addCleanup(guard.stop)
            self.addCleanup(mock.assert_not_called)

    def test_only_restricted_handler_and_public_cdn_redirect(self):
        with SingleVideoDL(self.opts) as ydl:
            self.assertEqual([RestrictedUrllibRH], [type(h) for h in ydl._request_director.handlers.values()])
            self.redirect = "https://cdn.example.invalid/media"
            with ydl.urlopen("https://www.tiktok.com/video/1") as response:
                self.assertEqual(b"ok", response.read())
            self.assertEqual(["https://www.tiktok.com/video/1", "https://cdn.example.invalid/media"], self.attempts)
            ydl.policy.require_clean()

    def test_direct_and_redirect_denials_before_transport(self):
        for url in ("http://cdn.example.invalid/a", "ftp://cdn.example.invalid/a",
                    "file:///tmp/x", "data:text/plain,hello", "https://user@cdn.example.invalid/a"):
            with SingleVideoDL(self.opts) as ydl:
                self.attempts.clear()
                with self.assertRaises(RequestError):
                    ydl.urlopen(url)
                self.assertEqual([], self.attempts)
                self.assertTrue(ydl.policy.denied)
        for url in ("http://cdn.example.invalid/a", "ftp://cdn.example.invalid/a", "file:///tmp/x"):
            with SingleVideoDL(self.opts) as ydl:
                self.attempts.clear()
                self.redirect = url
                with self.assertRaises(RequestError):
                    ydl.urlopen("https://www.tiktok.com/video/1")
                self.assertEqual(["https://www.tiktok.com/video/1"], self.attempts)
                self.assertTrue(ydl.policy.denied)

    def test_mixed_addresses_denied(self):
        with SingleVideoDL(self.opts) as control:
            with control.urlopen("https://cdn.example.invalid/a") as response:
                self.assertEqual(b"ok", response.read())
        self.attempts.clear()
        public = self.resolve.return_value.copy()
        for value in ("::ffff:127.0.0.1", "::ffff:192.88.99.1"):
            self.resolve.return_value = public + [(socket.AF_INET6, socket.SOCK_STREAM, 6, "",
                                                   (value, 443, 0, 0))]
            with SingleVideoDL(self.opts) as ydl:
                with self.assertRaises(RequestError):
                    ydl.urlopen("https://cdn.example.invalid/a")
                self.assertTrue(ydl.policy.denied)
                self.assertEqual([], self.attempts)

    def test_proxy_denied_with_public_dns(self):
        with SingleVideoDL(self.opts) as control:
            with control.urlopen("https://cdn.example.invalid/a") as response:
                self.assertEqual(b"ok", response.read())
        self.attempts.clear()
        self.resolve.reset_mock()
        with SingleVideoDL(self.opts) as ydl:
            with self.assertRaises(RequestError):
                ydl.urlopen(Request("https://cdn.example.invalid/a", proxies={"https": "http://proxy.invalid:80"}))
            self.assertTrue(ydl.policy.denied)
            self.assertEqual([], self.attempts)
            self.resolve.assert_not_called()

    def test_nonstandard_ports_denied_before_dns(self):
        for port in (0, 80, 8443, 65536):
            target = f"https://cdn.example.invalid:{port}/media"
            self.resolve.reset_mock()
            with SingleVideoDL(self.opts) as ydl:
                with self.assertRaises(RequestError):
                    ydl.urlopen(target)
                self.assertTrue(ydl.policy.denied)
                self.resolve.assert_not_called()
                self.assertEqual([], self.attempts)
            with SingleVideoDL(self.opts) as ydl:
                self.redirect = target
                self.resolve.reset_mock()
                with self.assertRaises(RequestError):
                    ydl.urlopen("https://www.tiktok.com/video/1")
                self.assertTrue(ydl.policy.denied)
                self.assertEqual(1, self.resolve.call_count)
                self.assertEqual(["https://www.tiktok.com/video/1"], self.attempts)
                self.attempts.clear()
        with SingleVideoDL(self.opts) as ydl:
            with ydl.urlopen("https://cdn.example.invalid:443/media") as response:
                self.assertEqual(b"ok", response.read())

    def test_direct_handler_and_socks_header_denial(self):
        with SingleVideoDL(self.opts) as ydl:
            with self.assertRaises(RequestError):
                ydl._request_director.send(Request("http://cdn.example.invalid/a"))
            self.assertTrue(ydl.policy.denied)
            self.assertEqual([], self.attempts)
        with SingleVideoDL(self.opts) as ydl:
            with self.assertRaises(RequestError):
                ydl.urlopen(Request("https://cdn.example.invalid/a",
                                    headers={"Ytdl-socks-proxy": "socks5://proxy.invalid:1080"}))
            self.assertTrue(ydl.policy.denied)
            self.assertEqual([], self.attempts)

        with SingleVideoDL(self.opts) as ydl:
            with self.assertRaises(RequestError):
                ydl._request_director.send(Request("https://cdn.example.invalid/a",
                    headers={"Ytdl-socks-proxy": "socks5://proxy.invalid:1080"}))
            self.assertTrue(ydl.policy.denied)
            self.assertEqual([], self.attempts)

    def test_address_classes(self):
        for address in ("127.0.0.1", "10.0.0.1", "100.64.0.1", "192.0.2.1", "224.0.0.1",
                        "::ffff:127.0.0.1", "fc00::1", "fe80::1", "2001:db8::1", "ff02::1",
                        "192.88.99.1", "::ffff:192.88.99.1", "192.0.0.9", "192.0.0.10",
                        "2001:1::1", "2002::1", "3fff:ffff::1"):
            self.assertFalse(public_address(address), address)
        for address in ("8.8.8.8", "2606:4700::1111", "::ffff:8.8.8.8"):
            self.assertTrue(public_address(address), address)

    def test_certificate_errors_propagate(self):
        for message in ("certificate verify failed", "hostname mismatch"):
            with SingleVideoDL(self.opts) as ydl, patch.object(
                    HTTPHandler, "https_open", side_effect=urllib.error.URLError(
                        ssl.SSLCertVerificationError(1, message))):
                with self.assertRaises(CertificateVerifyError):
                    ydl.urlopen("https://cdn.example.invalid/a")

    def test_alternate_downloader_and_ffmpeg_disabled(self):
        with SingleVideoDL(self.opts) as ydl:
            self.assertFalse(FFmpegPostProcessor(ydl).available)
            self.assertFalse(ydl.params["skip_unavailable_fragments"])
            with self.assertRaises(PolicyDenied):
                ydl.dl("fixture", {"url": "https://cdn.example.invalid/a", "protocol": "rtmp"})
            self.assertEqual([], self.attempts)

    def test_native_probe_and_ordinary_failure_can_advance(self):
        first = dict(fmt("first", "mp4", "h264", "aac"), url="https://cdn.example.invalid/bad")
        second = dict(fmt("second", "mp4", "h264", "aac"), url="https://cdn.example.invalid/good")
        self.fail_urls.add(first["url"])
        with without_ffmpeg(), SingleVideoDL(self.opts) as ydl:
            self.assertEqual([second], list(ydl._check_formats([first, second])))
            self.assertFalse(first["__working"])
            self.assertTrue(second["__working"])
            ydl.policy.require_clean()
            self.assertEqual(0, ydl._download_retcode)
        self.assertEqual([first["url"], second["url"]], self.attempts)
        self.assertEqual([], list(Path(self.temp.name).iterdir()))

    def test_false_probe_result_is_not_a_policy_denial(self):
        first = fmt("first", "mp4", "h264", "aac")
        second = fmt("second", "mp4", "h264", "aac")
        with without_ffmpeg(), SingleVideoDL(self.opts) as ydl, patch.object(
                HttpFD, "download", side_effect=[(False, True), (True, True)]) as native:
            self.assertEqual([second], list(ydl._check_formats([first, second])))
            ydl.policy.require_clean()
            self.assertEqual(2, native.call_count)

    def test_probe_denial_is_task_fatal(self):
        bad = dict(fmt("bad", "mp4", "h264", "aac"), url="http://cdn.example.invalid/bad")
        with without_ffmpeg(), SingleVideoDL(self.opts) as ydl:
            with self.assertRaises(PolicyDenied):
                list(ydl._check_formats([bad]))
            self.assertTrue(ydl.policy.denied)
            self.assertEqual([], self.attempts)

    def test_actual_hls_probe_and_internal_fallback(self):
        # m3u8 (not m3u8_native) selects FFmpeg in upstream's reduced
        # probe params; the corrected actual dispatch uses native HLS.
        info = dict(fmt("hls", "mp4", "h264", "aac"), protocol="m3u8",
                    hls_media_playlist_data="#EXTM3U\n#EXTINF:1,\nhttps://cdn.example.invalid/segment\n#EXT-X-ENDLIST\n")
        with without_ffmpeg(), SingleVideoDL(self.opts) as ydl:
            self.assertEqual([info], list(ydl._check_formats([info])))
            ydl.policy.require_clean()
        self.assertEqual(["https://cdn.example.invalid/segment"], self.attempts)
        self.attempts.clear()
        bad = dict(fmt("bad-hls", "mp4", "h264", "aac"), protocol="m3u8",
                   hls_media_playlist_data="#EXTM3U\n#EXT-X-KEY:METHOD=SAMPLE-AES,URI=\"https://cdn.example.invalid/key\"\n#EXTINF:1,\nhttps://cdn.example.invalid/segment\n")
        with without_ffmpeg(), SingleVideoDL(self.opts) as ydl:
            with self.assertRaises(PolicyDenied):
                list(ydl._check_formats([bad]))
            self.assertTrue(ydl.policy.denied)
        self.assertEqual([], self.attempts)

    def test_ffmpeg_discovery_disabled_in_worker_threads_and_restored(self):
        original = FFmpegPostProcessor._determine_executables
        fallback = FFmpegFD.real_download
        original_class_entry = FFmpegFD.__dict__.get("real_download")
        with (
            patch("yt_dlp.postprocessor.ffmpeg._get_exe_version_output",
                  side_effect=AssertionError("external discovery")) as discovery,
            patch("yt_dlp.postprocessor.ffmpeg.Popen.run",
                  side_effect=AssertionError("external invocation")) as invoke,
        ):
            with without_ffmpeg(), SingleVideoDL(self.opts) as ydl:
                def check():
                    for pp in (FFmpegPostProcessor(), FFmpegPostProcessor(ydl)):
                        self.assertFalse(pp.available)
                        self.assertFalse(pp.probe_available)
                    self.assertFalse(FFmpegFD.available())
                with ThreadPoolExecutor(max_workers=1) as pool:
                    pool.submit(check).result()
                check()
            discovery.assert_not_called()
            invoke.assert_not_called()
        self.assertIs(original, FFmpegPostProcessor._determine_executables)
        self.assertIs(fallback, FFmpegFD.real_download)
        self.assertIs(original_class_entry, FFmpegFD.__dict__.get("real_download"))

    def test_fragment_and_key_requests_use_guard(self):
        with SingleVideoDL(self.opts) as ydl:
            fd = FragmentFD(ydl, self.opts)
            ctx = {"tmpfilename": str(Path(self.temp.name, "fragment.part")),
                   "fragment_index": 1, "dl": HttpQuietDownloader(ydl, self.opts)}
            with self.assertRaises((RequestError, DownloadError)):
                fd._download_fragment(ctx, "http://cdn.example.invalid/fragment", {})
            self.assertTrue(ydl.policy.denied)
            self.assertEqual([], self.attempts)
        with SingleVideoDL(self.opts) as ydl:
            fd = FragmentFD(ydl, self.opts)
            decrypt = fd.decrypter({"url": "https://cdn.example.invalid/manifest"})
            with self.assertRaises(RequestError):
                decrypt({"decrypt_info": {"METHOD": "AES-128",
                         "URI": "http://cdn.example.invalid/key"}, "media_sequence": 1}, b"partial")
            self.assertTrue(ydl.policy.denied)
            self.assertEqual([], self.attempts)

    def test_swallowed_transfer_denial_never_returns_ok(self):
        info = {"id": "one", "url": "https://cdn.example.invalid/a", "extractor_key": "TikTok",
                "vcodec": "h264", "acodec": "aac"}
        for denied in ("fragment", "key"):
            with self.subTest(denied=denied), tempfile.TemporaryDirectory() as output:
                self.attempts.clear()
                calls = []
                def extract(ydl, url, download=True):
                    calls.append(ydl)
                    if download:
                        fd = FragmentFD(ydl, ydl.params)
                        ctx = {"tmpfilename": str(Path(output, "fragment.part")),
                               "fragment_index": 1, "dl": HttpQuietDownloader(ydl, ydl.params)}
                        self.assertTrue(fd._download_fragment(ctx, "https://cdn.example.invalid/first", {}))
                        ctx["fragment_index"] = 2
                        try:
                            if denied == "fragment":
                                fd._download_fragment(ctx, "http://cdn.example.invalid/fragment", {})
                            else:
                                decrypt = fd.decrypter({"url": "https://cdn.example.invalid/manifest"})
                                decrypt({"decrypt_info": {"METHOD": "AES-128",
                                         "URI": "http://cdn.example.invalid/key"}, "media_sequence": 2}, b"partial")
                        except RequestError:
                            Path(output, "video.mp4").write_bytes(b"partial")
                    return info
                with patch.object(SingleVideoDL, "extract_info", extract):
                    self.assertNotEqual("ok", run("https://www.tiktok.com/video/1", output, Reporter()))
                self.assertEqual(2, len(calls))
                self.assertFalse(calls[0].policy.denied)
                self.assertTrue(calls[1].policy.denied)
                self.assertEqual(["https://cdn.example.invalid/first"], self.attempts)
                self.assertTrue(Path(output, "video.mp4").exists())


if __name__ == "__main__":
    unittest.main()
