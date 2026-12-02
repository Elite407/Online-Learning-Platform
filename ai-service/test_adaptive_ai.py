import unittest
from unittest.mock import patch

from app import app
from embeddings_rag import cosine_similarity, semantic_search_chunks
from adaptive_ai import compute_tag_cooccurrence


class TestAdaptiveAiAndEmbeddings(unittest.TestCase):

    def setUp(self):
        self.client = app.test_client()

    def test_cosine_similarity(self):
        self.assertAlmostEqual(cosine_similarity([1.0, 0.0], [1.0, 0.0]), 1.0)
        self.assertAlmostEqual(cosine_similarity([1.0, 0.0], [0.0, 1.0]), 0.0)

    def test_semantic_search_fallback_orders_relevant_chunk_first(self):
        chunks = [
            {"lecture_title": "L1", "timestamp": "01:00", "text": "HTML tables and semantic markup."},
            {"lecture_title": "L2", "timestamp": "03:45", "text": "Dynamic memory allocation with malloc returns NULL on failure."},
        ]
        with patch.dict("os.environ", {"AI_MOCK_ONLY": "1"}):
            results = semantic_search_chunks("malloc returns NULL memory", chunks, top_k=1)
        self.assertEqual(len(results), 1)
        self.assertEqual(results[0]["timestamp"], "03:45")
        self.assertEqual(results[0]["retrieval_mode"], "KEYWORD_FALLBACK")

    def test_compute_tag_cooccurrence_orders_ids_and_scores(self):
        tag_sets = [[1, 2], [1, 2, 3], [2, 3], [4]]
        pairs = compute_tag_cooccurrence(tag_sets)
        self.assertTrue(len(pairs) >= 2)
        for p in pairs:
            self.assertLess(p["subtopic_a_id"], p["subtopic_b_id"])
            self.assertGreaterEqual(p["score"], 0.0)

    def test_adaptive_endpoints(self):
        with patch.dict("os.environ", {"AI_MOCK_ONLY": "1"}):
            res_tag = self.client.post("/adaptive/auto-tag", json={
                "questionText": "Write a recursive tree traversal.",
                "availableSubtopics": ["Recursion", "Tree Traversal", "Sorting"],
            })
            self.assertEqual(res_tag.status_code, 200)
            self.assertEqual(res_tag.get_json()["suggestions"][0]["source"], "AI_SUGGESTED")

            res_exp = self.client.post("/adaptive/explain-mistake", json={
                "questionText": "What does malloc return on failure?",
                "submittedAnswer": "0",
                "correctAnswer": "NULL",
                "transcriptText": "malloc returns NULL when memory fails.",
                "lectureTitle": "Pointers",
            })
            self.assertEqual(res_exp.status_code, 200)
            self.assertIn("NULL", res_exp.get_json()["explanation"])

            res_gen = self.client.post("/adaptive/generate-question", json={
                "targetSubtopics": ["Recursion"],
                "courseTitle": "Algorithms",
                "difficulty": "HARD",
            })
            self.assertEqual(res_gen.status_code, 200)
            self.assertEqual(res_gen.get_json()["origin"], "AI_GENERATED")


if __name__ == "__main__":
    unittest.main()