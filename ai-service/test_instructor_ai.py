"""Unit tests for Instructor AI Copilot (FR-I53, FR-I54, FR-I55)."""

import os
import unittest

os.environ["AI_MOCK_ONLY"] = "1"

from instructor_ai import (  # noqa: E402
    ALLOWED_QUESTION_TYPES,
    suggest_quiz_questions,
    summarize_performance_trends,
)


class InstructorAiModuleTest(unittest.TestCase):
    def test_suggest_quiz_questions_generates_requested_count_and_all_types(self):
        transcript = (
            "Binary search divides a sorted array of 1024 elements in half at each step, "
            "requiring at most 10 comparisons in the worst case.\n\n"
            "Preconditions require the input array to be sorted in monotonic order before querying."
        )
        result = suggest_quiz_questions(
            transcript_text=transcript,
            video_id=None,
            lesson_title="Binary Search & Complexity",
            count=5,
            question_types=list(ALLOWED_QUESTION_TYPES),
            difficulty="MEDIUM",
        )

        self.assertEqual(result["label"], "AI-generated")
        self.assertEqual(result["mode"], "DETERMINISTIC_FALLBACK")
        questions = result["questions"]
        self.assertEqual(len(questions), 5)

        returned_types = [q["questionType"] for q in questions]
        self.assertEqual(returned_types, list(ALLOWED_QUESTION_TYPES))

        for q in questions:
            self.assertEqual(q["origin"], "AI_GENERATED")
            self.assertEqual(q["reviewStatus"], "DRAFT")
            self.assertTrue(q["questionText"])
            self.assertTrue(q["explanation"])

        numerical_q = next(q for q in questions if q["questionType"] == "NUMERICAL")
        self.assertIsNotNone(numerical_q["numericalTolerance"])
        self.assertTrue(numerical_q["correctAnswer"])

        descriptive_q = next(q for q in questions if q["questionType"] == "DESCRIPTIVE")
        self.assertTrue(descriptive_q["gradingRubric"])

    def test_summarize_performance_trends_returns_structured_ai_labeled_summary(self):
        metrics = {
            "overallCohortAccuracyPercentage": 64.5,
            "overallCohortWrongRatePercentage": 35.5,
            "totalEnrolledStudents": 40,
            "cohortPassRatePercentage": 72.0,
            "averageCourseCompletionPercentage": 58.0,
            "atRiskStudentCount": 7,
            "priorityReviewTopics": ["Dynamic Programming", "Graph Traversal"],
            "weakestTopics": [
                {"topic": "Dynamic Programming", "wrongRatePercentage": 62.5},
                {"topic": "Graph Traversal", "wrongRatePercentage": 48.0},
            ],
            "flaggedAmbiguousQuestionCount": 2,
        }
        summary = summarize_performance_trends("Algorithms 101", metrics)

        self.assertEqual(summary["label"], "AI-generated")
        self.assertTrue(len(summary["strengths"]) >= 1)
        self.assertTrue(len(summary["weakTopics"]) >= 2)
        self.assertIn("7 of 40", summary["atRiskSummary"])
        self.assertTrue(len(summary["recommendedActions"]) >= 2)

    def test_summarize_performance_trends_rejects_student_pii_keys(self):
        metrics_with_pii = {
            "overallCohortAccuracyPercentage": 75.0,
            "studentEmail": "alice@example.com",
        }
        with self.assertRaises(ValueError):
            summarize_performance_trends("Algorithms 101", metrics_with_pii)

    def test_summarize_performance_trends_rejects_embedded_email_in_values(self):
        metrics_with_embedded_email = {
            "overallCohortAccuracyPercentage": 75.0,
            "notes": "Contact bob.student@university.edu for details",
        }
        with self.assertRaises(ValueError):
            summarize_performance_trends("Algorithms 101", metrics_with_embedded_email)


class InstructorAiRoutesTest(unittest.TestCase):
    def setUp(self):
        try:
            from app import app  # noqa: E402
            self.client = app.test_client()
        except Exception as exc:
            self.skipTest(f"Flask app dependencies unavailable in this interpreter: {exc}")

    def test_suggest_questions_route(self):
        resp = self.client.post(
            "/instructor/suggest-questions",
            json={
                "lessonTitle": "REST API Design",
                "transcriptText": "Idempotent HTTP methods include GET, PUT, and DELETE.",
                "count": 3,
                "questionTypes": ["MULTIPLE_CHOICE", "TRUE_FALSE", "DESCRIPTIVE"],
                "difficulty": "EASY",
            },
        )
        self.assertEqual(resp.status_code, 200)
        payload = resp.get_json()
        self.assertEqual(len(payload["questions"]), 3)
        self.assertEqual(payload["questions"][0]["origin"], "AI_GENERATED")

    def test_performance_summary_route_and_pii_guard(self):
        ok_resp = self.client.post(
            "/instructor/performance-summary",
            json={
                "courseTitle": "System Design",
                "aggregatedMetrics": {
                    "overallCohortAccuracyPercentage": 78.2,
                    "overallCohortWrongRatePercentage": 21.8,
                    "totalEnrolledStudents": 50,
                    "cohortPassRatePercentage": 80.0,
                    "averageCourseCompletionPercentage": 66.5,
                    "atRiskStudentCount": 4,
                    "priorityReviewTopics": ["Sharding"],
                },
            },
        )
        self.assertEqual(ok_resp.status_code, 200)
        data = ok_resp.get_json()
        self.assertEqual(data["label"], "AI-generated")

        bad_resp = self.client.post(
            "/instructor/performance-summary",
            json={
                "courseTitle": "System Design",
                "aggregatedMetrics": {"studentName": "Alice", "overallCohortAccuracyPercentage": 80.0},
            },
        )
        self.assertEqual(bad_resp.status_code, 400)


if __name__ == "__main__":
    unittest.main()
