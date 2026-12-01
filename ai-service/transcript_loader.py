"""
Fetches and formats timestamped YouTube video transcripts for course lectures.
Supports both youtube-transcript-api v1.x and v0.6.x.
"""

from typing import List, Dict, Optional
from youtube_transcript_api import YouTubeTranscriptApi


def format_timestamp(seconds: float) -> str:
    total = max(0, int(seconds))
    mins = total // 60
    secs = total % 60
    return f"{mins:02d}:{secs:02d}"


def fetch_youtube_transcript(
    video_id: str,
    lecture_title: str = "Course Lecture",
    languages: Optional[List[str]] = None,
) -> List[Dict]:
    if not video_id or not video_id.strip():
        return []

    langs = languages or ["en", "en-US", "en-IN"]
    vid = video_id.strip()

    try:
        if hasattr(YouTubeTranscriptApi, "get_transcript"):
            raw_entries = YouTubeTranscriptApi.get_transcript(vid, languages=langs)
        else:
            ytt_api = YouTubeTranscriptApi()
            raw_entries = ytt_api.fetch(vid, languages=langs).to_raw_data()

        chunks = []
        for entry in raw_entries:
            start_sec = float(entry.get("start", 0.0))
            text = (entry.get("text") or "").replace("\n", " ").strip()
            if text:
                chunks.append({
                    "lecture_title": lecture_title,
                    "video_id": vid,
                    "timestamp": format_timestamp(start_sec),
                    "start_seconds": int(start_sec),
                    "text": text,
                })
        return chunks
    except Exception as e:
        print(f"[Transcript Warning] Could not fetch transcript for {vid}: {e}")
        return []


def group_transcript_chunks(entries: List[Dict], window_size: int = 8) -> List[Dict]:
    """Groups short caption lines into coherent multi-sentence segments while keeping start timestamp."""
    if not entries:
        return []

    grouped = []
    for i in range(0, len(entries), window_size):
        batch = entries[i:i + window_size]
        grouped.append({
            "lecture_title": batch[0].get("lecture_title", "Course Lecture"),
            "video_id": batch[0].get("video_id", ""),
            "timestamp": batch[0].get("timestamp", "00:00"),
            "start_seconds": batch[0].get("start_seconds", 0),
            "text": " ".join(item["text"] for item in batch if item.get("text")),
        })
    return grouped