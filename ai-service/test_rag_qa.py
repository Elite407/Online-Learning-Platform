import io
import unittest
from unittest.mock import patch
from pypdf import PdfWriter

from app import app
from gemini_rotator import GeminiKeyRotator
from transcript_loader import format_timestamp, group_transcript_chunks
from rag_service import search_relevant_chunks


class TestRagQa(unittest.TestCase):

    def setUp(self):
        self.client = app.test_client()

    def test_format_timestamp(self):
        self.assertEqual(format_timestamp(0), "00:00")
        self.assertEqual(format_timestamp(135), "02:15")

    def test_group_transcript_chunks(self):
        entries = [
            {"lecture_title": "L1", "video_id": "abc", "timestamp": f"00:0{i}", "start_seconds": i, "text": f"word{i}"}
            for i in range(5)
        ]
        grouped = group_transcript_chunks(entries, window_size=3)
        self.assertEqual(len(grouped), 2)
        self.assertEqual(grouped[0]["timestamp"], "00:00")
        self.assertIn("word2", grouped[0]["text"])

    def test_search_relevant_chunks_prefers_matching_keywords(self):
        chunks = [
            {"lecture_title": "L1", "timestamp": "01:00", "text": "Introduction to HTML forms and tables."},
            {"lecture_title": "L2", "timestamp": "04:20", "text": "When malloc returns NULL, dereferencing causes segmentation fault."},
        ]
        results = search_relevant_chunks("Why segfault after malloc?", "", chunks, top_k=1)
        self.assertEqual(len(results), 1)
        self.assertEqual(results[0]["timestamp"], "04:20")

    def test_rotator_requires_keys_to_call_api(self):
        rotator = GeminiKeyRotator(api_keys=[])
        self.assertFalse(rotator.is_configured())
        with self.assertRaises(ValueError):
            rotator.generate_content("hello")

    def test_ask_with_pdf_endpoint_requires_question(self):
        response = self.client.post("/assistant/ask-with-pdf", data={})
        self.assertEqual(response.status_code, 400)

    def test_ask_with_pdf_endpoint_with_file_and_transcript(self):
        writer = PdfWriter()
        writer.add_blank_page(width=72, height=72)
        buf = io.BytesIO()
        writer.write(buf)
        buf.seek(0)

        with patch.dict("os.environ", {"AI_MOCK_ONLY": "1"}):
            response = self.client.post(
                "/assistant/ask-with-pdf",
                data={
                    "question": "Why does malloc segfault?",
                    "courseTitle": "Systems Programming",
                    "lectureTitle": "Lecture 4: Pointers",
                    "transcriptText": "[02:15] Always check if malloc returns NULL before dereferencing.",
                    "file": (buf, "notes.pdf"),
                },
                content_type="multipart/form-data",
            )
        self.assertEqual(response.status_code, 200)
        data = response.get_json()
        self.assertEqual(data["question"], "Why does malloc segfault?")
        self.assertTrue(len(data["citations"]) >= 1)
        self.assertEqual(data["citations"][0]["timestamp"], "02:15")


if __name__ == "__main__":
    unittest.main()