"""Offline regression using the actual pinned yt-dlp selector; no provider requests."""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "main/python"))
from extractor_runtime import VIDEO_FORMAT, combined_format, potential_combined_format, SingleVideoDL, Unsupported, single, options, Quiet, run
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


if __name__ == "__main__":
    unittest.main()
