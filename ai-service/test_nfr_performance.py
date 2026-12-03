"""NFR-04: AI learning assistant response latency tests (< 5s)."""

import time
import unittest
from app import app


class TestAiNfrPerformance(unittest.TestCase):

    def setUp(self):
        self.client = app.test_client()

    def test_nfr04_health_and_synthesize_respond_under_five_seconds(self):
        start = time.perf_counter()
        health_res = self.client.get("/health")
        self.assertEqual(health_res.status_code, 200)
        self.assertLess(time.perf_counter() - start, 5.0)

        payload = {
            "course": {
                "course_id": 1,
                "title": "Algorithms",
                "department_subject": "CS",
                "difficulty_level": "Undergraduate",
                "description": "Core algorithms",
                "learning_objectives": ["Sorting"],
                "syllabus_outline": ["Merge Sort"],
            },
            "trajectory": {
                "current_module": "Module 1",
                "current_section": "Section 1.1",
                "lesson_id": 1,
                "lesson_title": "Merge Sort",
                "lesson_index": 1,
                "total_lessons_in_course": 10,
                "estimated_duration_minutes": 30,
                "preceding_context": [],
                "succeeding_boundary": [],
            },
            "transcript_text": "00:01:00 - Divide and conquer O(n log n)",
            "extracted_notes_text": "# Merge Sort\n- O(n log n)",
            "question_count": 1,
            "include_flashcards": True,
        }

        start = time.perf_counter()
        synth_res = self.client.post("/synthesize", json=payload)
        elapsed = time.perf_counter() - start
        self.assertEqual(synth_res.status_code, 200)
        self.assertLess(elapsed, 5.0, f"/synthesize took {elapsed:.2f}s (NFR-04 limit: 5.0s)")


if __name__ == "__main__":
    unittest.main()
